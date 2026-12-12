package com.focusflow.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class ClockTickPreset(
    val displayName: String,
    val desc: String
) {
    DEEP_SOFT_360("极简低频柔和滴 (360Hz)", "极低沉温润单音，不刺耳，适合深夜沉浸"),
    WARM_WOOD_520("温暖木质低音滴 (520Hz)", "像轻敲实木节拍器，稳重压阵定神"),
    ZEN_WOOD_680("禅意木鱼中低滴 (680Hz)", "空灵温润单音，节奏清晰，适合阅读背诵"),
    WATER_DROP_760("柔和雨滴单音滴 (760Hz)", "轻柔圆润水滴单音，舒缓又有时间流逝感"),
    STUDY_CLOCK_920("书房挂钟中音滴 (920Hz)", "经典沉稳钟表秒针同音，耐听不烦"),
    SOFT_PIP_1000("柔和电子短哔声 (1000Hz)", "干净柔和的纯正弦短促“滴”单音"),
    METRONOME_1150("标准节拍器中音滴 (1150Hz)", "干脆利落标准单音，专注节奏感强"),
    MECHANICAL_1380("经典机械中音滴 (1380Hz)", "清脆有机械质感，不吵不闷"),
    RETRO_CRISP_1500("老式机械重敲滴 (1500Hz)", "清晰有力单音，增强刷题紧迫感"),
    QUARTZ_LIGHT_1680("轻盈石英表滴 (1680Hz)", "极短微弱脉冲单音，几乎零干扰"),
    VINTAGE_CLEAR_2050("清亮复古秒针滴 (2050Hz)", "明亮通透单音，清晰提醒每一秒"),
    SWISS_METAL_2550("瑞士金属高音滴 (2550Hz)", "细密清脆金属擒纵单音，克制高级"),
    CRYSTAL_HIGH_3100("水晶清脆高音滴 (3100Hz)", "晶莹清透高频单音，提神醒脑"),
    ULTRA_FINE_3800("极细高频针尖滴 (3800Hz)", "极细微高频轻点单音，轻巧不打扰思考")
}

/**
 * 专业级低延迟连续流秒针“滴滴”单音引擎：
 * 使用 MODE_STREAM + PERFORMANCE_MODE_LOW_LATENCY 保持音频通道常热（空闲写静音，触发瞬间在 5ms 内注入单音），
 * 彻底消除 Android AudioFlinger 每秒休眠重启带来的 60~180ms 随机延迟与音画漂移。
 */
object ClockTickEngine {
    private const val SAMPLE_RATE = 44100
    private const val CHUNK_SAMPLES = 220 // 约 5ms 一帧，极低注入延迟

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    @Volatile
    private var currentPreset: ClockTickPreset = ClockTickPreset.STUDY_CLOCK_920

    @Volatile
    private var volume: Float = 0.55f

    @Volatile
    private var enabled = false

    @Volatile
    private var needsRebuild = true

    private val triggerPending = AtomicBoolean(false)

    @Volatile
    private var workerThread: Thread? = null

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0.05f, 1.0f)
        if (clamped != volume) {
            volume = clamped
            needsRebuild = true
        }
    }

    fun selectPreset(preset: ClockTickPreset) {
        if (preset != currentPreset) {
            currentPreset = preset
            needsRebuild = true
        }
    }

    fun setEnabled(enable: Boolean, preset: ClockTickPreset = currentPreset) {
        if (preset != currentPreset) {
            currentPreset = preset
            needsRebuild = true
        }
        enabled = enable
        _isRunning.value = enable
        if (enable) {
            ensureWorkerRunning()
        } else {
            stop()
        }
    }

    /**
     * 由主时钟在整秒前补偿音频管道延迟时精准触发，实现屏幕时钟秒数、倒计时秒数与“滴”声三者毫秒级合一
     */
    fun triggerExactSecondTick() {
        if (!enabled) return
        ensureWorkerRunning()
        triggerPending.set(true)
    }

    fun stop() {
        enabled = false
        _isRunning.value = false
        triggerPending.set(false)
        try {
            workerThread?.interrupt()
        } catch (_: Exception) {
        }
        workerThread = null
    }

    private fun ensureWorkerRunning() {
        val t = workerThread
        if (t != null && t.isAlive) return
        val next = Thread({ runStreamWorker() }, "ClockTickLowLatencyWorker")
        workerThread = next
        next.start()
    }

    private fun buildStreamTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_SAMPLES * 4)
        // 控制在最小缓冲，防止 AudioTrack 内部队列积压带来额外延迟
        val bufBytes = minBuf.coerceAtLeast(CHUNK_SAMPLES * 4)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufBytes,
                AudioTrack.MODE_STREAM
            )
        }
    }

    private fun runStreamWorker() {
        var track: AudioTrack? = null
        try {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            } catch (_: Exception) {
            }

            track = buildStreamTrack()
            track.play()

            var beepPcm = synthesizeBeep(currentPreset)
            needsRebuild = false
            var beepPos = -1
            val chunk = ShortArray(CHUNK_SAMPLES)

            while (enabled && !Thread.currentThread().isInterrupted) {
                if (needsRebuild) {
                    beepPcm = synthesizeBeep(currentPreset)
                    needsRebuild = false
                    beepPos = -1
                }

                if (triggerPending.getAndSet(false)) {
                    beepPos = 0
                }

                if (beepPos >= 0) {
                    val remaining = beepPcm.size - beepPos
                    val copyLen = remaining.coerceAtMost(CHUNK_SAMPLES)
                    System.arraycopy(beepPcm, beepPos, chunk, 0, copyLen)
                    if (copyLen < CHUNK_SAMPLES) {
                        chunk.fill(0, copyLen, CHUNK_SAMPLES)
                        beepPos = -1
                    } else {
                        beepPos += copyLen
                        if (beepPos >= beepPcm.size) beepPos = -1
                    }
                } else {
                    chunk.fill(0)
                }

                val written = track.write(chunk, 0, CHUNK_SAMPLES)
                if (written < 0) {
                    break
                }
            }
        } catch (_: InterruptedException) {
        } catch (_: Exception) {
        } finally {
            try {
                track?.stop()
            } catch (_: Exception) {
            }
            try {
                track?.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun buildStaticPreviewTrack(pcm: ShortArray): AudioTrack {
        val byteLen = (pcm.size * 2).coerceAtLeast(1024)
        val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                byteLen,
                AudioTrack.MODE_STATIC
            )
        }
        track.write(pcm, 0, pcm.size)
        return track
    }

    /**
     * 立即试听两声同音调的“滴 - 滴”
     */
    fun previewOnce(preset: ClockTickPreset) {
        Thread({
            var track: AudioTrack? = null
            try {
                val beepPcm = synthesizeBeep(preset)
                val gapSamples = (SAMPLE_RATE * 0.35).toInt()
                val total = beepPcm.size * 2 + gapSamples
                val merged = ShortArray(total)
                System.arraycopy(beepPcm, 0, merged, 0, beepPcm.size)
                System.arraycopy(beepPcm, 0, merged, beepPcm.size + gapSamples, beepPcm.size)

                track = buildStaticPreviewTrack(merged)
                track.play()
                Thread.sleep(720L)
            } catch (_: Exception) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }, "ClockTickPreview").start()
    }

    private fun synthesizeBeep(preset: ClockTickPreset): ShortArray {
        val durSec = when (preset) {
            ClockTickPreset.DEEP_SOFT_360,
            ClockTickPreset.WARM_WOOD_520,
            ClockTickPreset.ZEN_WOOD_680,
            ClockTickPreset.WATER_DROP_760 -> 0.11
            ClockTickPreset.QUARTZ_LIGHT_1680,
            ClockTickPreset.ULTRA_FINE_3800 -> 0.035
            else -> 0.06
        }
        val n = (SAMPLE_RATE * durSec).toInt()
        val out = ShortArray(n)
        val vol = volume
        val rnd = Random(101)

        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val sample = when (preset) {
                ClockTickPreset.DEEP_SOFT_360 -> {
                    val body = sin(2.0 * PI * 360.0 * t) * exp(-t * 42.0)
                    val over = sin(2.0 * PI * 720.0 * t) * exp(-t * 90.0) * 0.35
                    (body * 0.85 + over) * 0.92
                }
                ClockTickPreset.WARM_WOOD_520 -> {
                    val body = sin(2.0 * PI * 520.0 * t) * exp(-t * 50.0)
                    val wood = sin(2.0 * PI * 1040.0 * t) * exp(-t * 110.0) * 0.4
                    val tap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 360.0) * 0.25
                    (body * 0.8 + wood + tap) * 0.9
                }
                ClockTickPreset.ZEN_WOOD_680 -> {
                    val tone = sin(2.0 * PI * 680.0 * t) * exp(-t * 38.0)
                    val over = sin(2.0 * PI * 1005.0 * t) * exp(-t * 80.0) * 0.35
                    (tone * 0.8 + over) * 0.85
                }
                ClockTickPreset.WATER_DROP_760 -> {
                    val freq = 620.0 + 820.0 * (1.0 - exp(-t * 28.0))
                    sin(2.0 * PI * freq * t) * exp(-t * 44.0) * 0.85
                }
                ClockTickPreset.STUDY_CLOCK_920 -> {
                    val f1 = sin(2.0 * PI * 920.0 * t) * exp(-t * 95.0)
                    val f2 = sin(2.0 * PI * 1950.0 * t) * exp(-t * 210.0) * 0.55
                    val click = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 420.0) * 0.35
                    (f1 * 0.75 + f2 + click) * 0.88
                }
                ClockTickPreset.SOFT_PIP_1000 -> {
                    val env = if (t < 0.004) t / 0.004 else exp(-(t - 0.004) * 75.0)
                    sin(2.0 * PI * 1000.0 * t) * env * 0.72
                }
                ClockTickPreset.METRONOME_1150 -> {
                    val a = sin(2.0 * PI * 1150.0 * t) * exp(-t * 120.0)
                    val b = sin(2.0 * PI * 2300.0 * t) * exp(-t * 220.0) * 0.5
                    (a * 0.8 + b) * 0.9
                }
                ClockTickPreset.MECHANICAL_1380 -> {
                    val a = sin(2.0 * PI * 1380.0 * t) * exp(-t * 115.0)
                    val b = sin(2.0 * PI * 2800.0 * t) * exp(-t * 230.0) * 0.55
                    val snap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 450.0) * 0.4
                    (a * 0.72 + b + snap) * 0.9
                }
                ClockTickPreset.RETRO_CRISP_1500 -> {
                    val a = sin(2.0 * PI * 1500.0 * t) * exp(-t * 130.0)
                    val b = sin(2.0 * PI * 3100.0 * t) * exp(-t * 200.0) * 0.65
                    val hit = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 480.0) * 0.5
                    (a * 0.7 + b + hit) * 0.95
                }
                ClockTickPreset.QUARTZ_LIGHT_1680 -> {
                    sin(2.0 * PI * 1680.0 * t) * exp(-t * 300.0) * 0.68
                }
                ClockTickPreset.VINTAGE_CLEAR_2050 -> {
                    val a = sin(2.0 * PI * 2050.0 * t) * exp(-t * 130.0) * 0.72
                    val b = sin(2.0 * PI * 4100.0 * t) * exp(-t * 210.0) * 0.42
                    val tap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 500.0) * 0.35
                    (a + b + tap) * 0.85
                }
                ClockTickPreset.SWISS_METAL_2550 -> {
                    val a = sin(2.0 * PI * 2550.0 * t) * exp(-t * 180.0) * 0.72
                    val snap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 550.0) * 0.45
                    (a + snap) * 0.8
                }
                ClockTickPreset.CRYSTAL_HIGH_3100 -> {
                    val a = sin(2.0 * PI * 3100.0 * t) * exp(-t * 145.0) * 0.7
                    val b = sin(2.0 * PI * 4650.0 * t) * exp(-t * 220.0) * 0.35
                    (a + b) * 0.78
                }
                ClockTickPreset.ULTRA_FINE_3800 -> {
                    val a = sin(2.0 * PI * 3800.0 * t) * exp(-t * 310.0) * 0.68
                    val snap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 650.0) * 0.38
                    (a + snap) * 0.72
                }
            }
            val scaled = (sample * vol * 28000.0).coerceIn(-32767.0, 32767.0)
            out[i] = scaled.toInt().toShort()
        }
        return out
    }
}
