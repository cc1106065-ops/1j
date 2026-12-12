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
    // 专属定制第一名：深度朗读思考拉满波
    DEEP_READ_THINK("深度朗读思考波 (32Hz+10Hz)", "定制主力", "排第一名：32Hz工作记忆串联 + 10Hz阿尔法稳态，柔和不抢人声，专为逐字朗读与深度思考定制"),

    // 噪音与自然声景系（8 种）
    WHITE_NOISE("白噪音", "噪音系", "全频均匀遮蔽突兀环境杂音"),
    PINK_NOISE("粉红噪音", "噪音系", "高频柔和护耳，适合久坐刷题背书"),
    BROWN_NOISE("棕噪音（暗噪音）", "噪音系", "低沉浑厚，强力压制脑内杂念与焦躁"),
    RAIN_DARK("深雨暗噪", "噪音系", "夜间细雨微风质感，沉浸式自习氛围"),
    GREEN_NOISE("绿噪音", "噪音系", "中频自然溪流声，缓解用眼用脑疲劳"),
    BLUE_NOISE("蓝噪音（提神清噪）", "噪音系", "偏高频清爽声场，驱散午后犯困倦意"),
    VIOLET_NOISE("紫噪音（高频屏蔽）", "噪音系", "高频集中，专门盖过空调/车流低频嗡鸣"),
    DEEP_OCEAN("深海图书馆暗噪", "噪音系", "极低频温暖包裹感，模拟安静机舱/自习室"),

    // 学习专用脑波系（12 种）
    ALPHA_8HZ("舒曼阿尔法波 (8Hz)", "脑波系", "7.83–8Hz 舒曼频段，平复考试焦虑紧张"),
    ALPHA_10HZ("标准阿尔法波 (10Hz)", "脑波系", "黄金学习波：清醒且放松，阅读理解与背诵"),
    ALPHA_12HZ("高阿尔法波 (12Hz)", "脑波系", "由放松平滑进入专注，适合刚坐下启动学习"),
    SMR_14HZ("SMR 节律波 (14Hz)", "脑波系", "安定神经减少小动作，适合长时间静坐"),
    LOW_BETA_16HZ("低贝塔波 (16Hz)", "脑波系", "逻辑思维波：适合数学/物理/编程解题"),
    MID_BETA_20HZ("中贝塔波 (20Hz)", "脑波系", "高效刷题波：反应敏捷，适合限时模考"),
    HIGH_BETA_24HZ("高贝塔波 (24Hz)", "脑波系", "抗困提神波：强警觉驱困（建议短时使用）"),
    LOW_GAMMA_32HZ("低伽马波 (32Hz)", "脑波系", "记忆整合波：促进知识点串讲与工作记忆"),
    GAMMA_40HZ("标准伽马波 (40Hz)", "脑波系", "峰值专注波：高强度信息整合与冲刺刷题"),
    THETA_7HZ("高西塔波 (7Hz)", "脑波系", "灵感构思波：发散思维，适合作文与写作"),
    THETA_5HZ("深西塔波 (5Hz)", "脑波系", "课间恢复波：闭目养神 10 分钟快速回血"),
    DELTA_2_5HZ("德尔塔助眠波 (2.5Hz)", "脑波系", "极慢低频节律，学完晚上配纯黑背景伴眠")
}

object FocusSoundEngine {
    private const val SAMPLE_RATE = 44100

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPreset = MutableStateFlow(FocusSoundPreset.DEEP_READ_THINK)
    val currentPreset: StateFlow<FocusSoundPreset> = _currentPreset.asStateFlow()

    @Volatile
    private var volume: Float = 0.65f

    @Volatile
    private var voiceDuckTarget: Float = 1.0f

    fun setVoiceDucking(duck: Boolean) {
        voiceDuckTarget = if (duck) 0.14f else 1.0f
    }

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var activePreset: FocusSoundPreset = FocusSoundPreset.DEEP_READ_THINK

    private var workerThread: Thread? = null

    @Volatile private var mix1Preset: FocusSoundPreset? = null
    @Volatile private var mix1Volume: Float = 0.40f
    @Volatile private var mix2Preset: FocusSoundPreset? = null
    @Volatile private var mix2Volume: Float = 0.30f

    fun setVolume(v: Float) {
        volume = v.coerceIn(0.05f, 1.0f)
    }

    fun setMixLayers(
        p1: FocusSoundPreset?,
        v1: Float,
        p2: FocusSoundPreset?,
        v2: Float
    ) {
        mix1Preset = p1
        mix1Volume = v1.coerceIn(0.05f, 1.0f)
        mix2Preset = p2
        mix2Volume = v2.coerceIn(0.05f, 1.0f)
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
                    val s = (wave * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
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
            var prevWhite = 0.0
            var prevDiff = 0.0
            var greenLp = 0.0
            var greenHp = 0.0
            var rainLp = 0.0
            var oceanLp = 0.0
            var swellPhase = 0.0

            // Brainwave oscillator phases (carrier >= 210Hz so even 2018 OPPO A3 speaker plays clearly)
            var phaseL = 0.0
            var phaseR = 0.0
            var pulsePhase = 0.0
            var alphaSubPhase = 0.0

            val twoPi = 2.0 * PI
            var smoothDuck = 1.0

            while (running) {
                val preset = activePreset
                val targetDuck = voiceDuckTarget.toDouble()
                smoothDuck += (targetDuck - smoothDuck) * 0.45
                val vol = volume.toDouble() * smoothDuck

                for (i in 0 until framesPerChunk) {
                    val white = rng.nextDouble() * 2.0 - 1.0

                    // Pink noise
                    b0 = 0.99886 * b0 + white * 0.0555179
                    b1 = 0.99332 * b1 + white * 0.0750759
                    b2 = 0.96900 * b2 + white * 0.1538520
                    b3 = 0.86650 * b3 + white * 0.3104856
                    b4 = 0.55000 * b4 + white * 0.5329522
                    b5 = -0.7616 * b5 - white * 0.0168980
                    val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
                    b6 = white * 0.115926

                    // Brown / dark noise
                    brown = (brown + 0.02 * white) / 1.02
                    val brownOut = (brown * 3.2).coerceIn(-1.0, 1.0)

                    // Blue & Violet noise (differentiated white)
                    val diff1 = white - prevWhite
                    val diff2 = diff1 - prevDiff
                    prevWhite = white
                    prevDiff = diff1

                    var left: Double
                    var right: Double

                    when (preset) {
                        FocusSoundPreset.DEEP_READ_THINK -> {
                            // 专属 #1：248Hz 温润载波 + 32Hz 低伽马工作记忆差频 + 10Hz 阿尔法稳态包络 + 极轻暖底噪（不抢朗读人声）
                            phaseL += twoPi * 248.0 / SAMPLE_RATE
                            phaseR += twoPi * (248.0 + 32.0) / SAMPLE_RATE
                            pulsePhase += twoPi * 32.0 / SAMPLE_RATE
                            alphaSubPhase += twoPi * 10.0 / SAMPLE_RATE
                            if (phaseL > twoPi) phaseL -= twoPi
                            if (phaseR > twoPi) phaseR -= twoPi
                            if (pulsePhase > twoPi) pulsePhase -= twoPi
                            if (alphaSubPhase > twoPi) alphaSubPhase -= twoPi

                            val gammaEnv = 0.78 + 0.22 * sin(pulsePhase)
                            val alphaEnv = 0.84 + 0.16 * sin(alphaSubPhase)
                            val softBed = brownOut * 0.18 + pink * 0.14
                            left = softBed + sin(phaseL) * 0.21 * gammaEnv * alphaEnv
                            right = softBed + sin(phaseR) * 0.21 * gammaEnv * alphaEnv
                        }
                        FocusSoundPreset.WHITE_NOISE -> {
                            val s = white * 0.22
                            left = s; right = s
                        }
                        FocusSoundPreset.PINK_NOISE -> {
                            val s = pink * 0.65
                            left = s; right = s
                        }
                        FocusSoundPreset.BROWN_NOISE -> {
                            val s = brownOut * 0.72
                            left = s; right = s
                        }
                        FocusSoundPreset.RAIN_DARK -> {
                            rainLp += 0.065 * (pink - rainLp)
                            swellPhase += twoPi * 0.11 / SAMPLE_RATE
                            if (swellPhase > twoPi) swellPhase -= twoPi
                            val swell = 0.82 + 0.18 * sin(swellPhase)
                            val drop = if (rng.nextDouble() < 0.0008) (rng.nextDouble() - 0.5) * 0.35 else 0.0
                            val s = (rainLp * 0.95 + brownOut * 0.25 + drop) * swell * 0.65
                            left = s; right = s
                        }
                        FocusSoundPreset.GREEN_NOISE -> {
                            greenLp += 0.10 * (white - greenLp)
                            greenHp += 0.018 * (greenLp - greenHp)
                            val s = (greenLp - greenHp) * 1.15
                            left = s; right = s
                        }
                        FocusSoundPreset.BLUE_NOISE -> {
                            val s = (diff1 * 0.14).coerceIn(-1.0, 1.0)
                            left = s; right = s
                        }
                        FocusSoundPreset.VIOLET_NOISE -> {
                            val s = (diff2 * 0.09).coerceIn(-1.0, 1.0)
                            left = s; right = s
                        }
                        FocusSoundPreset.DEEP_OCEAN -> {
                            oceanLp += 0.012 * (brownOut - oceanLp)
                            swellPhase += twoPi * 0.07 / SAMPLE_RATE
                            if (swellPhase > twoPi) swellPhase -= twoPi
                            val swell = 0.78 + 0.22 * sin(swellPhase)
                            val s = (oceanLp * 1.45) * swell
                            left = s; right = s
                        }
                        else -> {
                            // 12 种学习专用脑波：载波 220Hz–320Hz（适配手机外放扬声器与耳机）+ 双耳差频 + 等时脉冲调幅
                            val (carrierHz, beatHz) = when (preset) {
                                FocusSoundPreset.ALPHA_8HZ -> 216.0 to 8.0
                                FocusSoundPreset.ALPHA_10HZ -> 224.0 to 10.0
                                FocusSoundPreset.ALPHA_12HZ -> 232.0 to 12.0
                                FocusSoundPreset.SMR_14HZ -> 240.0 to 14.0
                                FocusSoundPreset.LOW_BETA_16HZ -> 252.0 to 16.0
                                FocusSoundPreset.MID_BETA_20HZ -> 264.0 to 20.0
                                FocusSoundPreset.HIGH_BETA_24HZ -> 280.0 to 24.0
                                FocusSoundPreset.LOW_GAMMA_32HZ -> 296.0 to 32.0
                                FocusSoundPreset.GAMMA_40HZ -> 312.0 to 40.0
                                FocusSoundPreset.THETA_7HZ -> 208.0 to 7.0
                                FocusSoundPreset.THETA_5HZ -> 200.0 to 5.0
                                FocusSoundPreset.DELTA_2_5HZ -> 196.0 to 2.5
                                else -> 224.0 to 10.0
                            }
                            phaseL += twoPi * carrierHz / SAMPLE_RATE
                            phaseR += twoPi * (carrierHz + beatHz) / SAMPLE_RATE
                            pulsePhase += twoPi * beatHz / SAMPLE_RATE
                            if (phaseL > twoPi) phaseL -= twoPi
                            if (phaseR > twoPi) phaseR -= twoPi
                            if (pulsePhase > twoPi) pulsePhase -= twoPi

                            val isoEnv = 0.68 + 0.32 * sin(pulsePhase)
                            val bed = (brownOut * 0.30 + pink * 0.20)
                            left = bed + sin(phaseL) * 0.22 * isoEnv
                            right = bed + sin(phaseR) * 0.22 * isoEnv
                        }
                    }

                    var outL = left * vol
                    var outR = right * vol

                    val m1 = mix1Preset
                    if (m1 != null && m1 != preset) {
                        val m1v = mix1Volume.toDouble() * 0.85
                        val m1s = when (m1) {
                            FocusSoundPreset.WHITE_NOISE -> white * 0.22
                            FocusSoundPreset.PINK_NOISE -> pink * 0.65
                            FocusSoundPreset.BROWN_NOISE -> brownOut * 0.72
                            FocusSoundPreset.RAIN_DARK -> (rainLp * 0.95 + brownOut * 0.25) * 0.65
                            FocusSoundPreset.GREEN_NOISE -> (greenLp - greenHp) * 1.15
                            FocusSoundPreset.BLUE_NOISE -> (diff1 * 0.14).coerceIn(-1.0, 1.0)
                            FocusSoundPreset.VIOLET_NOISE -> (diff2 * 0.09).coerceIn(-1.0, 1.0)
                            FocusSoundPreset.DEEP_OCEAN -> oceanLp * 1.35
                            else -> (brownOut * 0.28 + pink * 0.22 + sin(phaseL) * 0.20)
                        }
                        outL += m1s * m1v
                        outR += m1s * m1v
                    }

                    val m2 = mix2Preset
                    if (m2 != null && m2 != preset && m2 != m1) {
                        val m2v = mix2Volume.toDouble() * 0.85
                        val m2s = when (m2) {
                            FocusSoundPreset.WHITE_NOISE -> white * 0.22
                            FocusSoundPreset.PINK_NOISE -> pink * 0.65
                            FocusSoundPreset.BROWN_NOISE -> brownOut * 0.72
                            FocusSoundPreset.RAIN_DARK -> (rainLp * 0.95 + brownOut * 0.25) * 0.65
                            FocusSoundPreset.GREEN_NOISE -> (greenLp - greenHp) * 1.15
                            FocusSoundPreset.BLUE_NOISE -> (diff1 * 0.14).coerceIn(-1.0, 1.0)
                            FocusSoundPreset.VIOLET_NOISE -> (diff2 * 0.09).coerceIn(-1.0, 1.0)
                            FocusSoundPreset.DEEP_OCEAN -> oceanLp * 1.35
                            else -> (brownOut * 0.25 + pink * 0.20 + sin(phaseR) * 0.18)
                        }
                        outL += m2s * m2v
                        outR += m2s * m2v
                    }

                    // 软限幅防止多轨叠加削波失真
                    val sL = (outL.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    val sR = (outR.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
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
