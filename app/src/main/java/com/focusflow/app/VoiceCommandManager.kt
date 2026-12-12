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
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream

/**
 * 完全内置的离线中文语音识别引擎（基于 Vosk，不依赖手机自带语音服务、无需联网）：
 * 首次开启时自动将内置中文模型解压到应用私有目录，之后直接通过 AudioRecord 16kHz 实时离线识别中文口令。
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
    private fun runVoskEngine() {
        var recorder: AudioRecord? = null
        var recognizer: Recognizer? = null
        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            if (model == null) {
                val modelDir = ensureModelReady()
                if (!enabled) return
                _status.value = "正在加载内置离线语音引擎…"
                model = Model(modelDir.absolutePath)
            }
            if (!enabled) return

            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                _status.value = "麦克风初始化失败，请检查录音权限"
                enabled = false
                return
            }

            recognizer = Recognizer(model, sampleRate.toFloat())
            recorder.startRecording()
            _status.value = "内置离线语音就绪 · 请直接说中文口令"

            val buf = ShortArray(2048)
            while (enabled) {
                val read = recorder.read(buf, 0, buf.size)
                if (read > 0) {
                    val isFinal = recognizer.acceptWaveForm(buf, read)
                    val jsonStr = if (isFinal) recognizer.result else recognizer.partialResult
                    val field = if (isFinal) "text" else "partial"
                    val rawText = try {
                        JSONObject(jsonStr).optString(field, "").replace(" ", "")
                    } catch (_: Exception) {
                        ""
                    }
                    if (rawText.isNotEmpty()) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTriggerMs >= 1500L) {
                            dispatchText(rawText)
                            if (!isFinal) {
                                // 命中后清空当前识别缓冲，防止同一句话重复触发
                                if (now - lastTriggerMs < 100L) {
                                    recognizer.reset()
                                }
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
            if (!enabled && _status.value.startsWith("内置")) {
                _status.value = "已关闭"
            }
        }
    }

    private fun dispatchText(text: String) {
        val now = SystemClock.elapsedRealtime()
        mainHandler.post {
            if (SystemClock.elapsedRealtime() - lastTriggerMs < 1500L) return@post
            if (onCommandText(text)) {
                lastTriggerMs = now
                _status.value = "离线识别：「$text」"
            }
        }
    }
}
