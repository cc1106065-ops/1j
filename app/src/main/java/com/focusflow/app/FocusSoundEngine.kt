package com.focusflow.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

enum class FocusSoundPreset(
    val displayName: String,
    val category: String,
    val benefit: String
) {
    WHITE_NOISE("白噪音", "噪音系", "全频均匀遮蔽环境突兀杂音"),
    PINK_NOISE("粉红噪音", "噪音系", "高频柔和护耳，适合久坐刷题背书"),
    BROWN_NOISE("棕噪音（暗噪音）", "噪音系", "低沉浑厚，强力压制脑内杂念与焦躁"),
    RAIN_DARK("深雨暗噪", "噪音系", "夜间细雨微风质感，沉浸式自习氛围"),
    GREEN_NOISE("绿噪音", "噪音系", "中频自然溪流声，缓解用眼用脑疲劳"),
    ALPHA_10HZ("阿尔法波 (10Hz)", "脑波系", "清醒且放松，适合阅读理解与背诵记忆"),
    SMR_14HZ("SMR 节律波 (14Hz)", "脑波系", "安定神经减少小动作，适合长时间静坐"),
    LOW_BETA_16HZ("低贝塔波 (16Hz)", "脑波系", "提升警觉与逻辑推理，适合数学/理科解题"),
    GAMMA_40HZ("伽马冲刺波 (40Hz)", "脑波系", "高频微振促信息整合，适合短时冲刺刷题"),
    THETA_6HZ("西塔冥想波 (6Hz)", "脑波系", "深度放松与灵感联想，适合课间脑力恢复")
}

object FocusSoundEngine {
    private const val SAMPLE_RATE = 44100

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPreset = MutableStateFlow(FocusSoundPreset.ALPHA_10HZ)
    val currentPreset: StateFlow<FocusSoundPreset> = _currentPreset.asStateFlow()

    @Volatile
    private var volume: Float = 0.65f

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var activePreset: FocusSoundPreset = FocusSoundPreset.ALPHA_10HZ

    private var workerThread: Thread? = null

    fun setVolume(v: Float) {
        volume = v.coerceIn(0.05f, 1.0f)
    }

    fun selectPreset(preset: FocusSoundPreset, autoPlay: Boolean = false) {
        activePreset = preset
        _currentPreset.value = preset
        if (autoPlay && !running) {
            start(preset)
        }
    }

    fun start(preset: FocusSoundPreset = activePreset) {
        activePreset = preset
        _currentPreset.value = preset
        if (running) return
        running = true
        _isPlaying.value = true
        val t = Thread({ runAudioLoop() }, "FocusSoundEngine")
        t.priority = Thread.MAX_PRIORITY
        workerThread = t
        t.start()
    }

    fun stop() {
        running = false
        _isPlaying.value = false
        try {
            workerThread?.interrupt()
        } catch (_: Exception) {
        }
        workerThread = null
    }

    fun toggle(preset: FocusSoundPreset = activePreset): Boolean {
        return if (running && activePreset == preset) {
            stop()
            false
        } else {
            start(preset)
            true
        }
    }

    fun playSoftChime() {
        Thread({
            var track: AudioTrack? = null
            try {
                val durationSamples = (SAMPLE_RATE * 0.65).toInt()
                val buf = ShortArray(durationSamples * 2)
                for (i in 0 until durationSamples) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = Math.exp(-t * 5.2) * (1.0 - Math.exp(-t * 90.0))
                    val wave = (sin(2.0 * PI * 528.0 * t) * 0.65 +
                        sin(2.0 * PI * 792.0 * t) * 0.25 +
                        sin(2.0 * PI * 1056.0 * t) * 0.10) * env * 0.55 * volume
                    val s = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    buf[i * 2] = s
                    buf[i * 2 + 1] = s
                }
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                track = AudioTrack(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                    minBuf.coerceAtLeast(buf.size * 2),
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                track.write(buf, 0, buf.size)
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
        }, "FocusChime").start()
    }

    private fun runAudioLoop() {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(8192)
            val bufferBytes = minBuf * 2
            track = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
                bufferBytes,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )
            track.play()

            val framesPerChunk = 1024
            val pcm = ShortArray(framesPerChunk * 2)
            val rng = Random()

            // Filter states
            var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0
            var brown = 0.0
            var greenLp = 0.0
            var greenHp = 0.0
            var rainLp = 0.0
            var rainEnvPhase = 0.0

            // Brainwave oscillator phases
            var phaseL = 0.0
            var phaseR = 0.0
            var pulsePhase = 0.0

            val twoPi = 2.0 * PI

            while (running) {
                val preset = activePreset
                val vol = volume.toDouble()

                for (i in 0 until framesPerChunk) {
                    val white = rng.nextDouble() * 2.0 - 1.0

                    // Paul Kellet pink noise filter
                    b0 = 0.99886 * b0 + white * 0.0555179
                    b1 = 0.99332 * b1 + white * 0.0750759
                    b2 = 0.96900 * b2 + white * 0.1538520
                    b3 = 0.86650 * b3 + white * 0.3104856
                    b4 = 0.55000 * b4 + white * 0.5329522
                    b5 = -0.7616 * b5 - white * 0.0168980
                    val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
                    b6 = white * 0.115926

                    // Brown / dark noise leaky integrator
                    brown = (brown + 0.02 * white) / 1.02
                    val brownOut = (brown * 3.2).coerceIn(-1.0, 1.0)

                    var left: Double
                    var right: Double

                    when (preset) {
                        FocusSoundPreset.WHITE_NOISE -> {
                            val s = white * 0.22
                            left = s
                            right = s
                        }
                        FocusSoundPreset.PINK_NOISE -> {
                            val s = pink * 0.65
                            left = s
                            right = s
                        }
                        FocusSoundPreset.BROWN_NOISE -> {
                            val s = brownOut * 0.72
                            left = s
                            right = s
                        }
                        FocusSoundPreset.RAIN_DARK -> {
                            rainLp += 0.065 * (pink - rainLp)
                            rainEnvPhase += twoPi * 0.11 / SAMPLE_RATE
                            if (rainEnvPhase > twoPi) rainEnvPhase -= twoPi
                            val swell = 0.82 + 0.18 * sin(rainEnvPhase)
                            val drop = if (rng.nextDouble() < 0.0008) (rng.nextDouble() - 0.5) * 0.35 else 0.0
                            val s = (rainLp * 0.95 + brownOut * 0.25 + drop) * swell * 0.65
                            left = s
                            right = s
                        }
                        FocusSoundPreset.GREEN_NOISE -> {
                            // Mid-band focused (~500Hz) soothing nature bed
                            greenLp += 0.10 * (white - greenLp)
                            greenHp += 0.018 * (greenLp - greenHp)
                            val s = (greenLp - greenHp) * 1.15
                            left = s
                            right = s
                        }
                        FocusSoundPreset.ALPHA_10HZ,
                        FocusSoundPreset.SMR_14HZ,
                        FocusSoundPreset.LOW_BETA_16HZ,
                        FocusSoundPreset.GAMMA_40HZ,
                        FocusSoundPreset.THETA_6HZ -> {
                            val (carrierHz, beatHz) = when (preset) {
                                FocusSoundPreset.ALPHA_10HZ -> 210.0 to 10.0
                                FocusSoundPreset.SMR_14HZ -> 220.0 to 14.0
                                FocusSoundPreset.LOW_BETA_16HZ -> 240.0 to 16.0
                                FocusSoundPreset.GAMMA_40HZ -> 260.0 to 40.0
                                else -> 174.0 to 6.0
                            }
                            phaseL += twoPi * carrierHz / SAMPLE_RATE
                            phaseR += twoPi * (carrierHz + beatHz) / SAMPLE_RATE
                            pulsePhase += twoPi * beatHz / SAMPLE_RATE
                            if (phaseL > twoPi) phaseL -= twoPi
                            if (phaseR > twoPi) phaseR -= twoPi
                            if (pulsePhase > twoPi) pulsePhase -= twoPi

                            // Stereo binaural + gentle isochronic AM so both headphones and stand speaker work
                            val isoEnv = 0.72 + 0.28 * sin(pulsePhase)
                            val bed = (brownOut * 0.32 + pink * 0.22)
                            left = bed + sin(phaseL) * 0.20 * isoEnv
                            right = bed + sin(phaseR) * 0.20 * isoEnv
                        }
                    }

                    val sL = (left * vol * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    val sR = (right * vol * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    pcm[i * 2] = sL
                    pcm[i * 2 + 1] = sR
                }

                if (running) {
                    track.write(pcm, 0, pcm.size)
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
            _isPlaying.value = false
        }
    }
}
