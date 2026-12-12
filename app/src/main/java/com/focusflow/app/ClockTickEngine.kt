package com.focusflow.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * 独立钟表“滴滴”单音节拍合成引擎：
 * 每整秒精准触发同一音调的均匀“滴、滴、滴”单音（非高低交替滴答），
 * 共 14 种从低频到高频的独立音调，可单独开启，也可与 20 种学习声景叠加混音播放。
 */
object ClockTickEngine {
    private const val SAMPLE_RATE = 44100

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    @Volatile
    private var currentPreset: ClockTickPreset = ClockTickPreset.STUDY_CLOCK_920

    @Volatile
    private var volume: Float = 0.55f

    @Volatile
    private var running = false

    @Volatile
    private var tickThread: Thread? = null

    fun setVolume(vol: Float) {
        volume = vol.coerceIn(0.05f, 1.0f)
    }

    fun selectPreset(preset: ClockTickPreset) {
        currentPreset = preset
    }

    fun start(preset: ClockTickPreset = currentPreset) {
        currentPreset = preset
        if (running) return
        running = true
        _isRunning.value = true
        val t = Thread({ runLoop() }, "ClockTickEngine")
        tickThread = t
        t.start()
    }

    fun stop() {
        running = false
        _isRunning.value = false
        try {
            tickThread?.interrupt()
        } catch (_: Exception) {
        }
        tickThread = null
    }

    fun setEnabled(enable: Boolean, preset: ClockTickPreset = currentPreset) {
        currentPreset = preset
        if (enable) start(preset) else stop()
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

                track = createAudioTrack(merged.size * 2)
                track.play()
                track.write(merged, 0, merged.size)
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

    private fun createAudioTrack(bufferBytes: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val size = bufferBytes.coerceAtLeast(minBuf)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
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
                .setBufferSizeInBytes(size)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                size,
                AudioTrack.MODE_STREAM
            )
        }
    }

    private fun runLoop() {
        var track: AudioTrack? = null
        try {
            val chunkSamples = SAMPLE_RATE / 10
            track = createAudioTrack(chunkSamples * 4)
            track.play()

            val silence = ShortArray(2048)
            var lastSec = -1L

            while (running) {
                val nowMs = System.currentTimeMillis()
                val sec = nowMs / 1000L
                if (sec != lastSec) {
                    lastSec = sec
                    // 每一秒都是完全统一的同音调“滴”
                    val pcm = synthesizeBeep(currentPreset)
                    track.write(pcm, 0, pcm.size)
                } else {
                    val waitMs = (1000L - (nowMs % 1000L)).coerceIn(10L, 120L)
                    try {
                        Thread.sleep(waitMs)
                    } catch (_: InterruptedException) {
                        if (!running) break
                    }
                    if (waitMs >= 100L) {
                        track.write(silence, 0, 256)
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
            running = false
            _isRunning.value = false
        }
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
