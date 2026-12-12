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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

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
    RAIN_DARK("自然雨声", "噪音系", "真实多层次户外细雨与微风雨滴，自然不刺耳"),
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
    DELTA_2_5HZ("德尔塔助眠波 (2.5Hz)", "脑波系", "极慢低频节律，学完晚上配纯黑背景伴眠"),
    ROOF_RAIN("屋顶雨声", "噪音系", "真实屋檐瓦片雨点敲击 + 室内温暖雨幕与檐沟滴水声")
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
            // 专为手机小扬声器（低音弱/高频易刺耳）优化的级联滤波器状态
            var rainLp = 0.0
            var rainLp2 = 0.0
            var rainHp = 0.0
            var rainHp2 = 0.0
            var rainWarmLp = 0.0
            var rainWarmHp = 0.0
            var rainMistLp = 0.0
            var rainMistHp = 0.0

            var roofBedLp1 = 0.0
            var roofBedLp2 = 0.0
            var roofBedHp1 = 0.0
            var roofBedHp2 = 0.0
            var roofWarmLp = 0.0
            var roofWarmHp = 0.0
            var roofClickLp = 0.0

            var swellPhase = 0.0
            var swellPhase2 = 0.0
            var oceanLp = 0.0
            var deltaBedLp = 0.0

            // 真实自然雨滴（4 路：叶片/地面湿润滴落，聚焦 850–2500Hz 小扬声器清晰频段）
            val natDropEnv = DoubleArray(4)
            val natDropPhase = DoubleArray(4)
            val natDropFreq = DoubleArray(4) { 1200.0 }
            val natDropDecay = DoubleArray(4) { 0.995 }
            val natDropPan = DoubleArray(4) { 0.5 }
            val natDropGlide = DoubleArray(4) { 1.0 }

            // 真实屋顶雨点敲击（5 路：瓦片/雨棚中低频木质敲击 420–980Hz + 泛音，手机外放立体感强不发闷）
            val roofDropEnv = DoubleArray(5)
            val roofDropPhase = DoubleArray(5)
            val roofDropFreq = DoubleArray(5) { 560.0 }
            val roofDropDecay = DoubleArray(5) { 0.995 }
            val roofDropPan = DoubleArray(5) { 0.5 }
            val roofClickEnv = DoubleArray(5)

            // 檐沟滴水声（580–980Hz 清脆上滑水泡共振，手机小喇叭清晰可闻）
            var eaveEnv = 0.0
            var eavePhase = 0.0
            var eaveFreq = 600.0
            var eavePan = 0.5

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
                            // 手机小扬声器专项优化「真实自然雨声」：
                            // 1) 双级高通切除 <280Hz 手机放不出的无效超低频，避免破音与发闷
                            // 2) 双级低通削平 >4.5kHz 廉价喇叭刺耳电流沙沙声，保留湿润丝滑雨幕
                            // 3) 400–900Hz 心理声学暖中低频补偿 + 4路多层次自然雨滴
                            rainLp += 0.34 * (pink - rainLp)
                            rainLp2 += 0.28 * (rainLp - rainLp2)
                            rainHp += 0.042 * (rainLp2 - rainHp)
                            val rainBand = rainLp2 - rainHp
                            rainHp2 += 0.032 * (rainBand - rainHp2)
                            val cleanCurtain = rainBand - rainHp2

                            // 400–850Hz 温暖主体补偿（让小扬声器听出雨声厚实感）
                            rainWarmLp += 0.11 * (pink - rainWarmLp)
                            rainWarmHp += 0.045 * (rainWarmLp - rainWarmHp)
                            val warmBody = rainWarmLp - rainWarmHp

                            // 1.5–4.2kHz 细密雨丝质感（柔和不刺耳）
                            rainMistLp += 0.38 * (white * 0.16 - rainMistLp)
                            rainMistHp += 0.16 * (rainMistLp - rainMistHp)
                            val fineMist = rainMistLp - rainMistHp

                            swellPhase += twoPi * 0.072 / SAMPLE_RATE
                            swellPhase2 += twoPi * 0.163 / SAMPLE_RATE
                            if (swellPhase > twoPi) swellPhase -= twoPi
                            if (swellPhase2 > twoPi) swellPhase2 -= twoPi
                            val swell = 0.84 + 0.11 * sin(swellPhase) + 0.05 * sin(swellPhase2)

                            var dropsL = 0.0
                            var dropsR = 0.0
                            for (d in 0 until 4) {
                                if (natDropEnv[d] < 0.002 && rng.nextDouble() < 0.0017) {
                                    natDropEnv[d] = 0.10 + rng.nextDouble() * 0.22
                                    natDropFreq[d] = 860.0 + rng.nextDouble() * 1650.0
                                    natDropDecay[d] = 0.9915 + rng.nextDouble() * 0.0048
                                    natDropPan[d] = 0.25 + rng.nextDouble() * 0.50
                                    natDropGlide[d] = if (rng.nextDouble() < 0.45) 1.00025 else 0.99978
                                    natDropPhase[d] = 0.0
                                }
                                if (natDropEnv[d] >= 0.001) {
                                    natDropPhase[d] += twoPi * natDropFreq[d] / SAMPLE_RATE
                                    val sig = (sin(natDropPhase[d]) * 0.82 + sin(natDropPhase[d] * 1.97) * 0.18) * natDropEnv[d]
                                    dropsL += sig * (1.0 - natDropPan[d] * 0.4)
                                    dropsR += sig * (0.6 + natDropPan[d] * 0.4)
                                    natDropEnv[d] *= natDropDecay[d]
                                    natDropFreq[d] = (natDropFreq[d] * natDropGlide[d]).coerceIn(520.0, 3200.0)
                                }
                            }

                            val baseRain = (cleanCurtain * 1.45 + warmBody * 1.15 + fineMist * 0.55) * swell
                            left = tanh((baseRain + dropsL * 0.82) * 0.92) * 0.86
                            right = tanh((baseRain + dropsR * 0.82) * 0.92) * 0.86
                        }
                        FocusSoundPreset.ROOF_RAIN -> {
                            // 手机小扬声器专项优化「真实屋顶雨声」：
                            // 1) 屋内温暖屋顶隔音雨幕（320Hz–2.1kHz 带通，避开小喇叭无低音区和刺耳高频区）
                            // 2) 5路真实瓦片/雨棚雨点敲击（420–980Hz 基频 + 2.15倍木质泛音 + 短促水花瞬态）
                            // 3) 偶尔清脆檐沟滴水声（580→980Hz 气泡共振），在 OPPO A3 外放也能听出满满包裹感
                            val roofSrc = pink * 0.92 + brownOut * 0.22
                            roofBedLp1 += 0.20 * (roofSrc - roofBedLp1)
                            roofBedLp2 += 0.16 * (roofBedLp1 - roofBedLp2)
                            roofBedHp1 += 0.045 * (roofBedLp2 - roofBedHp1)
                            val bedBand = roofBedLp2 - roofBedHp1
                            roofBedHp2 += 0.036 * (bedBand - roofBedHp2)
                            val shelterBed = bedBand - roofBedHp2

                            // 380–780Hz 屋顶共鸣暖声腔体（补偿小扬声器缺失的厚实底气）
                            roofWarmLp += 0.095 * (pink - roofWarmLp)
                            roofWarmHp += 0.048 * (roofWarmLp - roofWarmHp)
                            val cavityWarm = roofWarmLp - roofWarmHp

                            swellPhase += twoPi * 0.058 / SAMPLE_RATE
                            swellPhase2 += twoPi * 0.127 / SAMPLE_RATE
                            if (swellPhase > twoPi) swellPhase -= twoPi
                            if (swellPhase2 > twoPi) swellPhase2 -= twoPi
                            val swell = 0.85 + 0.10 * sin(swellPhase) + 0.05 * cos(swellPhase2)

                            // 柔化瞬态水花噪声，防止小喇叭尖锐爆音
                            roofClickLp += 0.35 * (white - roofClickLp)

                            var roofL = 0.0
                            var roofR = 0.0
                            for (d in 0 until 5) {
                                if (roofDropEnv[d] < 0.002 && rng.nextDouble() < 0.0024) {
                                    val heavy = rng.nextDouble() < 0.28
                                    roofDropEnv[d] = if (heavy) (0.24 + rng.nextDouble() * 0.20) else (0.11 + rng.nextDouble() * 0.16)
                                    roofClickEnv[d] = if (heavy) (0.13 + rng.nextDouble() * 0.08) else (0.06 + rng.nextDouble() * 0.07)
                                    // 精准落在手机扬声器发声最饱满的 420–980Hz 瓦片敲击频段
                                    roofDropFreq[d] = if (heavy) (420.0 + rng.nextDouble() * 210.0) else (560.0 + rng.nextDouble() * 420.0)
                                    roofDropDecay[d] = if (heavy) (0.9952 + rng.nextDouble() * 0.0020) else (0.9928 + rng.nextDouble() * 0.0032)
                                    roofDropPan[d] = 0.22 + rng.nextDouble() * 0.56
                                    roofDropPhase[d] = 0.0
                                }
                                if (roofDropEnv[d] >= 0.001) {
                                    roofDropPhase[d] += twoPi * roofDropFreq[d] / SAMPLE_RATE
                                    val body = (sin(roofDropPhase[d]) * 0.72 +
                                        sin(roofDropPhase[d] * 2.15) * 0.21 +
                                        sin(roofDropPhase[d] * 3.08) * 0.07) * roofDropEnv[d]
                                    val splash = roofClickLp * roofClickEnv[d]
                                    val hit = body + splash
                                    roofL += hit * (1.0 - roofDropPan[d] * 0.35)
                                    roofR += hit * (0.65 + roofDropPan[d] * 0.35)
                                    roofDropEnv[d] *= roofDropDecay[d]
                                    roofClickEnv[d] *= 0.968
                                    roofDropFreq[d] = (roofDropFreq[d] * 0.99965).coerceAtLeast(340.0)
                                }
                            }

                            // 檐沟偶尔一滴清脆水滴（580–980Hz 上滑水泡声）
                            var eaveL = 0.0
                            var eaveR = 0.0
                            if (eaveEnv < 0.001 && rng.nextDouble() < 0.00022) {
                                eaveEnv = 0.16 + rng.nextDouble() * 0.11
                                eaveFreq = 580.0 + rng.nextDouble() * 140.0
                                eavePan = 0.25 + rng.nextDouble() * 0.50
                                eavePhase = 0.0
                            }
                            if (eaveEnv >= 0.001) {
                                eavePhase += twoPi * eaveFreq / SAMPLE_RATE
                                val eSig = sin(eavePhase) * eaveEnv
                                eaveL = eSig * (1.0 - eavePan * 0.35)
                                eaveR = eSig * (0.65 + eavePan * 0.35)
                                eaveEnv *= 0.9958
                                eaveFreq = (eaveFreq * 1.00055).coerceAtMost(1080.0)
                            }

                            val baseRoof = (shelterBed * 1.55 + cavityWarm * 1.35) * swell
                            left = tanh((baseRoof + roofL * 0.88 + eaveL * 0.85) * 0.94) * 0.88
                            right = tanh((baseRoof + roofR * 0.88 + eaveR * 0.85) * 0.94) * 0.88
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
                        FocusSoundPreset.DELTA_2_5HZ -> {
                            // 德尔塔助眠波 (2.5Hz) 小扬声器轻度优化：
                            // 保留原味 2.5Hz 慢波节律，载波微调至 216Hz 并叠加极轻 18% 二次温润泛音（432Hz 心理低频补偿），
                            // 搭配柔和低通暖底噪，让 OPPO A3 小喇叭外放温润清晰不发虚、不刺耳
                            phaseL += twoPi * 216.0 / SAMPLE_RATE
                            phaseR += twoPi * (216.0 + 2.5) / SAMPLE_RATE
                            pulsePhase += twoPi * 2.5 / SAMPLE_RATE
                            if (phaseL > twoPi) phaseL -= twoPi
                            if (phaseR > twoPi) phaseR -= twoPi
                            if (pulsePhase > twoPi) pulsePhase -= twoPi

                            val isoEnv = 0.72 + 0.28 * sin(pulsePhase)
                            val rawBed = brownOut * 0.24 + pink * 0.22
                            deltaBedLp += 0.14 * (rawBed - deltaBedLp)
                            val toneL = (sin(phaseL) * 0.84 + sin(phaseL * 2.0) * 0.16) * 0.23 * isoEnv
                            val toneR = (sin(phaseR) * 0.84 + sin(phaseR * 2.0) * 0.16) * 0.23 * isoEnv
                            left = tanh((deltaBedLp * 0.92 + toneL) * 0.95) * 0.92
                            right = tanh((deltaBedLp * 0.92 + toneR) * 0.95) * 0.92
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
                            FocusSoundPreset.ROOF_RAIN -> (roofBedLp2 * 1.15 + pink * 0.25) * 0.68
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
                            FocusSoundPreset.ROOF_RAIN -> (roofBedLp2 * 1.15 + pink * 0.25) * 0.68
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
