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
            // 播放/开启声音
            "播放", "开始 播放", "播放 声音", "打开 声音", "开启 声音", "开始 声音",
            "放 声音", "放 音乐", "打开 白噪音", "开始 专注声", "来点 声音", "继续 播放", "继续",
            // 暂停/停止声音
            "暂停", "暂停 播放", "停止", "停止 播放", "关闭 声音", "关 声音", "关掉 声音",
            "静音", "别 放 了", "停 一下", "安静",
            // 切换声音
            "下一个", "下一首", "换 一个", "换 声音", "换 一首", "切换 声音",
            "下一个 声音", "下个 声音", "换 白噪音", "换个 声音",
            // 脑波与白噪音直达
            "阿尔法", "阿尔法 波", "阿法", "放松 波", "学习 波",
            "棕 噪音", "暗 噪音", "褐 噪音", "低频 噪音", "深 噪音",
            "白 噪音", "经典 白噪", "粉红 噪音", "粉 噪音", "绿 噪音", "自然 噪音",
            "雨声", "深雨", "下雨", "听雨",
            "伽马", "伽马 波", "高频 专注", "灵感 波",
            "贝塔", "贝塔 波", "清醒 波", "提神 波",
            "西塔", "西塔 波", "冥想 波", "记忆 波",
            "德尔塔", "德尔塔 波", "助眠", "助眠 波", "睡觉 波",
            // 钟表滴答声
            "打开 滴答", "开启 滴答", "滴答", "滴答 声", "钟表 声", "秒针 声",
            "关闭 滴答", "关 滴答", "停止 滴答", "换 滴答", "下一个 滴答", "切换 滴答",
            // 背景与黑夜模式
            "切换 背景", "换 背景", "纯黑", "黑 背景", "黑色 背景",
            "夜间 模式", "暗黑 模式", "黑夜 模式", "关灯",
            "白 背景", "白色 背景", "白天 模式", "亮色 背景",
            // 切换界面规格/页面/菜单
            "下一套", "下一套 界面", "下一页", "下 一页", "换 界面", "换 规格",
            "下一个 规格", "下个 规格", "换 样式", "下一个 样式", "下个 样式",
            "换 主题", "换 皮肤", "换 菜单", "切换 界面", "切换 规格", "切换 样式",
            "换 一个 界面", "换 一个 风格", "换 风格",
            // 查看今日日程/任务（超多同义说法）
            "日程", "今日 日程", "今天 日程", "看 日程", "查看 日程", "全部 日程", "所有 日程",
            "任务", "今日 任务", "今天 任务", "今日 所有 任务", "今天 所有 任务",
            "所有 任务", "全部 任务", "看 任务", "查看 任务",
            "安排", "今日 安排", "今天 安排", "计划", "今日 计划", "今天 计划",
            "日程表", "课表", "关闭 日程",
            // 深度工作记分板
            "记分板", "积分板", "周 记分板", "深度 工作", "看 记分板", "打开 记分板",
            "打卡 表", "打分板", "统计表", "成绩单",
            // 返回专注时钟主页
            "回 主页", "返回 时钟", "回到 时钟", "专注 页面", "看 时间", "返回", "关闭",
            // 亮度
            "提亮", "亮 一点", "调亮", "屏幕 亮 一点", "开灯", "太暗 了",
            // 日历同步
            "同步", "同步 日历", "刷新 日历", "更新 日历", "同步 谷歌 日历", "刷新 日程",
            // 底栏显示/隐藏
            "隐藏 底栏", "收起 底栏", "全屏", "显示 底栏", "打开 底栏", "呼出 底栏", "菜单",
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
