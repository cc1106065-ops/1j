package com.focusflow.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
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
import kotlin.math.sqrt

/**
 * 抗白噪音增强版内置离线中文语音引擎（Vosk Grammar Mode + 硬件 AEC/NS + 高通滤波 + 智能闪避）：
 * 1. 显式挂载系统硬件 AcousticEchoCanceler (回声消除) 与 NoiseSuppressor (稳态降噪)
 * 2. 300Hz 一阶高通滤波直接滤除暗噪音/棕噪音低频能量 + 防削波自适应增益（不再暴力 1.8x 削波失真）
 * 3. 白噪音播放期间检测到人声突增时自动将外放音量短暂闪避到 15%（1.4 秒后自动平滑恢复），让人声清晰入麦
 * 4. 白噪音持续播放时每 2.2 秒自动清空 Vosk 解码器残留噪声状态，防止连续噪声把识别器堵死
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
        // 精准口令词表（扩充高频近音词，提升嘈杂环境下「暂停/停止」命中率）
        private val GRAMMAR_PHRASES = listOf(
            // 播放 / 暂停 / 切换声音
            "播放", "继续", "继续 播放", "打开 声音",
            "暂停", "停止", "停", "关闭 声音", "关 声音", "关掉", "静音", "闭嘴",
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
        FocusSoundEngine.setVoiceDucking(false)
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
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        var agc: AutomaticGainControl? = null

        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            if (model == null) {
                val modelDir = ensureModelReady()
                if (!enabled) return
                _status.value = "正在加载抗噪口令引擎…"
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

            // 显式挂载硬件回声消除（AEC）+ 稳态降噪（NS）+ 自动增益（AGC）
            val sessionId = recorder.audioSessionId
            try {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(sessionId)?.apply { setEnabled(true) }
                }
            } catch (_: Exception) {
            }
            try {
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(sessionId)?.apply { setEnabled(true) }
                }
            } catch (_: Exception) {
            }
            try {
                if (AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(sessionId)?.apply { setEnabled(true) }
                }
            } catch (_: Exception) {
            }

            recognizer = try {
                Recognizer(model, sampleRate.toFloat(), buildGrammarJson())
            } catch (_: Exception) {
                Recognizer(model, sampleRate.toFloat())
            }

            recorder.startRecording()
            _status.value = "抗噪离线口令就绪（已启用回声消除与智能闪避）"

            // 1024 采样 ≈ 64ms 一帧，语音触发延迟更低
            val buf = ShortArray(1024)
            // 一阶 300Hz 高通滤波器状态（直接削掉 80%+ 暗噪音/棕噪音低频能量）
            var hpPrevX = 0f
            var hpPrevY = 0f
            val hpAlpha = 0.89f

            // 自适应噪声底噪追踪（用于白噪音播放期间检测到人声突增时自动闪避音量）
            var noiseFloorRms = 450f
            var duckUntilMs = 0L
            var lastResetMs = SystemClock.elapsedRealtime()
            var lastValidPartialMs = 0L

            while (enabled) {
                val read = recorder.read(buf, 0, buf.size)
                if (read > 0) {
                    val now = SystemClock.elapsedRealtime()
                    val soundPlaying = FocusSoundEngine.isPlaying.value

                    // 1. 高通滤波（滤掉棕/暗噪音低频）并计算中高频人声段 RMS
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val x = buf[i].toFloat()
                        val y = hpAlpha * (hpPrevY + x - hpPrevX)
                        hpPrevX = x
                        hpPrevY = y
                        val outVal = if (soundPlaying) y else (x * 0.45f + y * 0.55f)
                        buf[i] = outVal.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        sumSq += (outVal * outVal).toDouble()
                    }
                    val rms = sqrt(sumSq / read.toDouble()).toFloat()

                    // 2. 智能人声闪避：白噪音播放中若检测到明显人声突增，立刻将白噪音降到 15% 持续 1.4 秒
                    if (soundPlaying) {
                        if (now >= duckUntilMs) {
                            // 仅在未闪避时追踪稳态白噪音底噪
                            if (rms < noiseFloorRms * 1.35f) {
                                noiseFloorRms = noiseFloorRms * 0.94f + rms * 0.06f
                            }
                            if (rms > (noiseFloorRms * 1.55f).coerceAtLeast(650f)) {
                                duckUntilMs = now + 1450L
                                FocusSoundEngine.setVoiceDucking(true)
                                // 闪避瞬间清一次解码器，让接下来 1.4 秒的人声干干净净进入 Vosk
                                recognizer.reset()
                                lastResetMs = now
                            }
                        } else {
                            // 若闪避期间持续说话，适当延长最多 400ms
                            if (rms > 900f && duckUntilMs - now < 350L) {
                                duckUntilMs = now + 400L
                            }
                        }
                    } else {
                        noiseFloorRms = noiseFloorRms * 0.95f + rms.coerceIn(150f, 900f) * 0.05f
                        if (duckUntilMs != 0L) {
                            duckUntilMs = 0L
                            FocusSoundEngine.setVoiceDucking(false)
                        }
                    }

                    if (duckUntilMs > 0L && now >= duckUntilMs) {
                        duckUntilMs = 0L
                        FocusSoundEngine.setVoiceDucking(false)
                    }

                    // 3. 防削波自适应增益（安静时轻声放大到 ~2.2x，嘈杂时自动限幅不爆音）
                    val targetRms = 3400f
                    val gain = if (rms > 60f) (targetRms / rms).coerceIn(0.65f, 2.2f) else 1.5f
                    for (i in 0 until read) {
                        val scaled = (buf[i] * gain).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buf[i] = scaled.toShort()
                    }

                    // 4. 送入 Vosk 解码
                    val isFinal = recognizer.acceptWaveForm(buf, read)
                    val jsonStr = if (isFinal) recognizer.result else recognizer.partialResult
                    val field = if (isFinal) "text" else "partial"
                    val rawText = try {
                        JSONObject(jsonStr).optString(field, "").replace(" ", "").replace("[unk]", "")
                    } catch (_: Exception) {
                        ""
                    }

                    if (rawText.isNotEmpty()) {
                        lastValidPartialMs = now
                        if (now - lastTriggerMs >= 1100L) {
                            dispatchText(rawText)
                            if (!isFinal) {
                                recognizer.reset()
                                lastResetMs = now
                            }
                        }
                    } else if (soundPlaying && now >= duckUntilMs && now - lastResetMs >= 2200L && now - lastValidPartialMs >= 1500L) {
                        // 防止持续白噪音把 Vosk 内部 VAD 长期堵死在 [unk] 状态
                        recognizer.reset()
                        lastResetMs = now
                    }
                }
            }
        } catch (e: Exception) {
            if (enabled) {
                _status.value = "离线语音异常：${e.message ?: "请重新开启"}"
                enabled = false
            }
        } finally {
            FocusSoundEngine.setVoiceDucking(false)
            try { aec?.release() } catch (_: Exception) {}
            try { ns?.release() } catch (_: Exception) {}
            try { agc?.release() } catch (_: Exception) {}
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
            if (SystemClock.elapsedRealtime() - lastTriggerMs < 1100L) return@post
            if (onCommandText(text)) {
                lastTriggerMs = now
                FocusSoundEngine.setVoiceDucking(false)
                _status.value = "已命中口令：「$text」"
            }
        }
    }
}
