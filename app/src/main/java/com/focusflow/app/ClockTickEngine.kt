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
    MECHANICAL_WALL("经典机械挂钟", "温润木腔“滴-答”高低音交替，经典书房感"),
    SWISS_WATCH("清脆瑞士腕表", "高频细密金属擒纵声，清脆克制不吵耳"),
    VINTAGE_POCKET("复古怀表秒针", "清亮金属轻响带微弱余韵，节奏利落"),
    GRANDFATHER_PENDULUM("厚重座钟摆锤", "低沉稳重、深邃木箱共鸣，压阵定神"),
    WOODBLOCK_ZEN("禅意木鱼节拍", "柔和空灵木质轻敲，适合深度阅读与背诵"),
    QUARTZ_MINIMAL("极简石英脉冲", "极短微弱电子滴答，几乎不干扰思考"),
    RETRO_ALARM("老式机械闹钟", "干脆利落双音敲击，增强时间紧迫感"),
    WATER_DROP("柔和雨滴水钟", "轻柔水滴落石声，舒缓又有明确时间流逝感")
}

/**
 * 独立钟表“滴答”声合成引擎：
 * 每整秒精准触发一次“滴 / 答”交替音效，可单独开启，也可与 20 种学习白噪音/脑波叠加混音播放。
 */
object ClockTickEngine {
    private const val SAMPLE_RATE = 44100

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    @Volatile
    private var currentPreset: ClockTickPreset = ClockTickPreset.MECHANICAL_WALL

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
     * 立即试听一声“滴-答”
     */
    fun previewOnce(preset: ClockTickPreset) {
        Thread({
            var track: AudioTrack? = null
            try {
                val tickPcm = synthesizeTick(preset, isTick = true)
                val tockPcm = synthesizeTick(preset, isTick = false)
                val gapSamples = (SAMPLE_RATE * 0.35).toInt()
                val total = tickPcm.size + gapSamples + tockPcm.size
                val merged = ShortArray(total)
                System.arraycopy(tickPcm, 0, merged, 0, tickPcm.size)
                System.arraycopy(tockPcm, 0, merged, tickPcm.size + gapSamples, tockPcm.size)

                track = createAudioTrack(merged.size * 2)
                track.play()
                track.write(merged, 0, merged.size)
                Thread.sleep(750L)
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
            val chunkSamples = SAMPLE_RATE / 10 // 100ms 缓冲
            track = createAudioTrack(chunkSamples * 4)
            track.play()

            val silence = ShortArray(2048)
            var lastSec = -1L

            while (running) {
                val nowMs = System.currentTimeMillis()
                val sec = nowMs / 1000L
                if (sec != lastSec) {
                    lastSec = sec
                    val isTick = (sec % 2L == 0L)
                    val pcm = synthesizeTick(currentPreset, isTick)
                    track.write(pcm, 0, pcm.size)
                } else {
                    val waitMs = (1000L - (nowMs % 1000L)).coerceIn(10L, 120L)
                    try {
                        Thread.sleep(waitMs)
                    } catch (_: InterruptedException) {
                        if (!running) break
                    }
                    // 极小静音维持流活跃，避免部分老旧设备每次启停出现爆音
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

    private fun synthesizeTick(preset: ClockTickPreset, isTick: Boolean): ShortArray {
        val durSec = when (preset) {
            ClockTickPreset.GRANDFATHER_PENDULUM -> 0.14
            ClockTickPreset.WOODBLOCK_ZEN -> 0.13
            ClockTickPreset.WATER_DROP -> 0.12
            ClockTickPreset.QUARTZ_MINIMAL -> 0.035
            else -> 0.065
        }
        val n = (SAMPLE_RATE * durSec).toInt()
        val out = ShortArray(n)
        val vol = volume
        val rnd = Random(if (isTick) 101 else 202)

        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val sample = when (preset) {
                ClockTickPreset.MECHANICAL_WALL -> {
                    val f1 = if (isTick) 1280.0 else 960.0
                    val f2 = if (isTick) 2650.0 else 2100.0
                    val body = sin(2.0 * PI * f1 * t) * exp(-t * 95.0)
                    val click = sin(2.0 * PI * f2 * t) * exp(-t * 210.0) * 0.6
                    val transient = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 420.0) * 0.45
                    (body * 0.75 + click + transient) * 0.9
                }
                ClockTickPreset.SWISS_WATCH -> {
                    val f = if (isTick) 4200.0 else 3650.0
                    val click = sin(2.0 * PI * f * t) * exp(-t * 280.0)
                    val snap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 600.0) * 0.55
                    (click * 0.7 + snap) * 0.75
                }
                ClockTickPreset.VINTAGE_POCKET -> {
                    val f1 = if (isTick) 2950.0 else 2450.0
                    val f2 = if (isTick) 5100.0 else 4400.0
                    val ring = sin(2.0 * PI * f1 * t) * exp(-t * 120.0) * 0.65
                    val metal = sin(2.0 * PI * f2 * t) * exp(-t * 170.0) * 0.4
                    val tap = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 480.0) * 0.35
                    (ring + metal + tap) * 0.85
                }
                ClockTickPreset.GRANDFATHER_PENDULUM -> {
                    val f1 = if (isTick) 420.0 else 330.0
                    val f2 = if (isTick) 880.0 else 710.0
                    val low = sin(2.0 * PI * f1 * t) * exp(-t * 36.0)
                    val wood = sin(2.0 * PI * f2 * t) * exp(-t * 75.0) * 0.45
                    val hit = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 300.0) * 0.25
                    (low * 0.85 + wood + hit) * 0.95
                }
                ClockTickPreset.WOODBLOCK_ZEN -> {
                    val f1 = if (isTick) 690.0 else 560.0
                    val f2 = f1 * 1.48
                    val tone = sin(2.0 * PI * f1 * t) * exp(-t * 38.0)
                    val over = sin(2.0 * PI * f2 * t) * exp(-t * 80.0) * 0.35
                    (tone * 0.8 + over) * 0.85
                }
                ClockTickPreset.QUARTZ_MINIMAL -> {
                    val f = if (isTick) 1900.0 else 1600.0
                    sin(2.0 * PI * f * t) * exp(-t * 320.0) * 0.65
                }
                ClockTickPreset.RETRO_ALARM -> {
                    val f1 = if (isTick) 1750.0 else 1350.0
                    val f2 = if (isTick) 3400.0 else 2800.0
                    val a = sin(2.0 * PI * f1 * t) * exp(-t * 140.0)
                    val b = sin(2.0 * PI * f2 * t) * exp(-t * 190.0) * 0.6
                    val c = (rnd.nextDouble() * 2.0 - 1.0) * exp(-t * 500.0) * 0.5
                    (a * 0.7 + b + c) * 0.95
                }
                ClockTickPreset.WATER_DROP -> {
                    val base = if (isTick) 640.0 else 520.0
                    val freq = base + 950.0 * (1.0 - exp(-t * 28.0))
                    sin(2.0 * PI * freq * t) * exp(-t * 42.0) * 0.85
                }
            }
            val scaled = (sample * vol * 28000.0).coerceIn(-32767.0, 32767.0)
            out[i] = scaled.toInt().toShort()
        }
        return out
    }
}
