package com.focusflow.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 语音指令持续监听管理器（基于系统 SpeechRecognizer，无需第三方 SDK）：
 * 支持中文口令：播放 / 暂停 / 下一个 / 阿尔法波 / 棕噪音 / 白噪音 / 伽马波 / 切换背景 / 下一套界面 / 提亮 / 同步日历
 */
class VoiceCommandManager(
    private val context: Context,
    private val onCommandText: (String) -> Boolean
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var enabled = false
    private var lastTriggerMs = 0L

    private val _status = MutableStateFlow("已关闭")
    val status: StateFlow<String> = _status.asStateFlow()

    private val restartRunnable = Runnable {
        if (enabled) {
            startListeningInternal()
        }
    }

    fun setEnabled(enable: Boolean) {
        if (enable == enabled) return
        enabled = enable
        mainHandler.removeCallbacks(restartRunnable)
        if (enabled) {
            mainHandler.post { initAndStart() }
        } else {
            mainHandler.post { stopInternal() }
        }
    }

    fun release() {
        enabled = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post { stopInternal() }
    }

    private fun initAndStart() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _status.value = "本机缺少语音引擎（请安装谷歌/讯飞语音服务）"
            enabled = false
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _status.value = "正在聆听中文口令…"
                    }

                    override fun onBeginningOfSpeech() {
                        _status.value = "检测到说话…"
                    }

                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit

                    override fun onError(error: Int) {
                        if (!enabled) return
                        val delayMs = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 400L
                            SpeechRecognizer.ERROR_AUDIO,
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                _status.value = "录音权限未就绪"
                                enabled = false
                                return
                            }
                            else -> 1200L
                        }
                        _status.value = "待命聆听中…"
                        scheduleRestart(delayMs)
                    }

                    override fun onResults(results: Bundle?) {
                        handleBundle(results)
                        if (enabled) scheduleRestart(500L)
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        handleBundle(partialResults)
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
            startListeningInternal()
        } catch (e: Exception) {
            _status.value = "语音启动失败：${e.message ?: "未知错误"}"
            enabled = false
        }
    }

    private fun handleBundle(bundle: Bundle?) {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerMs < 1400L) return
        for (text in list) {
            if (text.isNotBlank() && onCommandText(text)) {
                lastTriggerMs = now
                _status.value = "已识别：「$text」"
                break
            }
        }
    }

    private fun startListeningInternal() {
        if (!enabled) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            scheduleRestart(1500L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun stopInternal() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        _status.value = "已关闭"
    }
}
