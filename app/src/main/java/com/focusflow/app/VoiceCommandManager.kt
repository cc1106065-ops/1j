package com.focusflow.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream

/**
 * 强词表约束版内置离线中文语音引擎（Vosk Grammar Mode）：
 * 通过把解码词表强行限定在专注口令词库 + [unk]，大幅提升低声/含糊发音时的识别准确率，
 * 并使用 VOICE_COMMUNICATION 音频源开启系统硬件回声消除，降低外放白噪音对收音的干扰。
 */
class VoiceCommandManager(
    private val context: Context,
    private val onCommandText: (String) -> Boolean
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var enabled = false

    @Volatile
    private var workerThread: Thread? = null

    @Volatile
    private var model: Model? = null

    private var lastTriggerMs = 0L

    private val _status = MutableStateFlow("已关闭")
    val status: StateFlow<String> = _status.asStateFlow()

    companion object {
        // 精准口令词表（Vosk 仅在这些词与 [unk] 之间解码，抗噪和低音识别率大幅提升）
        private val GRAMMAR_PHRASES = listOf(
            // 播放 / 暂停 / 切换声音
            "播放", "继续", "继续 播放", "打开 声音",
            "暂停", "停止", "关闭 声音", "静音",
            "下一个", "下一首", "换 声音",
            // 常用脑波与白噪音
            "阿尔法", "阿尔法 波", "棕 噪音", "暗 噪音", "白 噪音",
            "雨声", "伽马 波", "贝塔 波", "西塔 波", "助眠",
            // 钟表滴答声
            "打开 滴滴", "关闭 滴滴", "换 滴滴", "打开 滴答", "关闭 滴答", "换 滴答",
            // 日程 / 任务 / 记分板
            "日程", "今日 日程", "看 日程", "全部 日程", "今日 安排",
            "任务", "今日 任务", "全部 任务", "待办",
            "日程 和 任务", "关闭 日程",
            "记分板", "深度 工作",
            // 界面 / 背景 / 返回
            "下一页", "下一套", "换 规格", "下一个 规格", "换 界面", "换 菜单",
            "切换 背景", "换 背景", "纯黑", "黑 背景", "白 背景",
            "返回", "回 主页",
            // 亮度 / 同步 / 底栏
            "提亮", "亮 一点", "同步 日历", "隐藏 底栏", "显示 底栏",
            "[unk]"
        )

        private fun buildGrammarJson(): String {
            val arr = JSONArray()
            GRAMMAR_PHRASES.forEach { arr.put(it) }
            return arr.toString()
        }
    }

    fun setEnabled(enable: Boolean) {
        if (enable == enabled) return
        enabled = enable
        if (enabled) {
            startOfflineLoop()
        } else {
            stopOfflineLoop()
        }
    }

    fun release() {
        stopOfflineLoop()
        try {
            model?.close()
        } catch (_: Exception) {
        }
        model = null
    }

    private fun startOfflineLoop() {
        val t = Thread({ runVoskEngine() }, "VoskOfflineVoice")
        workerThread = t
        t.start()
    }

    private fun stopOfflineLoop() {
        enabled = false
        try {
            workerThread?.interrupt()
        } catch (_: Exception) {
        }
        workerThread = null
        _status.value = "已关闭"
    }

    private fun ensureModelReady(): File {
        val targetDir = File(context.filesDir, "vosk-model-cn")
        val doneMarker = File(targetDir, ".ready_v1")
        if (doneMarker.exists()) return targetDir

        _status.value = "首次启动：正在解压内置离线中文语音模型…"
        targetDir.deleteRecursively()
        targetDir.mkdirs()
        copyAssetFolder("model-cn", targetDir)
        doneMarker.writeText("ok")
        return targetDir
    }

    private fun copyAssetFolder(assetPath: String, destDir: File) {
        val entries = context.assets.list(assetPath) ?: return
        if (entries.isEmpty()) {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            destDir.mkdirs()
            for (name in entries) {
                val childAsset = "$assetPath/$name"
                val childDest = File(destDir, name)
                val sub = context.assets.list(childAsset)
                if (sub != null && sub.isNotEmpty()) {
                    copyAssetFolder(childAsset, childDest)
                } else {
                    context.assets.open(childAsset).use { input ->
                        FileOutputStream(childDest).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(sampleRate: Int, bufBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            try {
                val r = AudioRecord(
                    src,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufBytes
                )
                if (r.state == AudioRecord.STATE_INITIALIZED) return r
                r.release()
            } catch (_: Exception) {
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun runVoskEngine() {
        var recorder: AudioRecord? = null
        var recognizer: Recognizer? = null
        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            if (model == null) {
                val modelDir = ensureModelReady()
                if (!enabled) return
                _status.value = "正在加载高精度口令引擎…"
                model = Model(modelDir.absolutePath)
            }
            if (!enabled) return

            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            recorder = createAudioRecord(sampleRate, minBuf * 2)
            if (recorder == null) {
                _status.value = "麦克风初始化失败，请检查录音权限"
                enabled = false
                return
            }

            // 优先使用精准词表约束模式（识别率远高于自由听写），不支持时自动回退
            recognizer = try {
                Recognizer(model, sampleRate.toFloat(), buildGrammarJson())
            } catch (_: Exception) {
                Recognizer(model, sampleRate.toFloat())
            }

            recorder.startRecording()
            _status.value = "高敏离线口令就绪 · 轻声说口令即可"

            val buf = ShortArray(2048)
            while (enabled) {
                val read = recorder.read(buf, 0, buf.size)
                if (read > 0) {
                    // 软件轻度增益放大 1.8x，照顾低声说话时的灵敏度
                    for (i in 0 until read) {
                        val boosted = (buf[i] * 1.8f).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buf[i] = boosted.toShort()
                    }
                    val isFinal = recognizer.acceptWaveForm(buf, read)
                    val jsonStr = if (isFinal) recognizer.result else recognizer.partialResult
                    val field = if (isFinal) "text" else "partial"
                    val rawText = try {
                        JSONObject(jsonStr).optString(field, "").replace(" ", "").replace("[unk]", "")
                    } catch (_: Exception) {
                        ""
                    }
                    if (rawText.isNotEmpty()) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTriggerMs >= 1300L) {
                            dispatchText(rawText)
                            if (!isFinal) {
                                recognizer.reset()
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (enabled) {
                _status.value = "离线语音异常：${e.message ?: "请重新开启"}"
                enabled = false
            }
        } finally {
            try {
                recorder?.stop()
                recorder?.release()
            } catch (_: Exception) {
            }
            try {
                recognizer?.close()
            } catch (_: Exception) {
            }
            if (!enabled && _status.value.contains("就绪")) {
                _status.value = "已关闭"
            }
        }
    }

    private fun dispatchText(text: String) {
        val now = SystemClock.elapsedRealtime()
        mainHandler.post {
            if (SystemClock.elapsedRealtime() - lastTriggerMs < 1300L) return@post
            if (onCommandText(text)) {
                lastTriggerMs = now
                _status.value = "已命中口令：「$text」"
            }
        }
    }
}
