package com.focusflow.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

enum class PokeDirection(val label: String) {
    UP("从下往上戳"),
    DOWN("从上往下戳"),
    CENTER("戳正面 / 边框"),
    DOUBLE_UP("向上连戳两下")
}

enum class StandMotionState(val label: String) {
    DISABLED("已关闭"),
    TOUCH_PAUSED("触屏操作中 · 已暂停感应"),
    SETTLING("等待支架完全静止…"),
    ARMED("已静止就绪 · 可上下戳触发"),
    COOLDOWN("已触发 · 等待支架回稳…")
}

/**
 * 全局防自振屏蔽守卫：手机自身马达振动提醒时自动屏蔽支架轻碰感应，防止自己震自己误触发。
 */
object StandMotionGuard {
    @Volatile
    private var suppressUntilElapsedMs: Long = 0L

    fun suppressFor(durationMs: Long) {
        val target = SystemClock.elapsedRealtime() + durationMs.coerceAtLeast(300L)
        if (target > suppressUntilElapsedMs) {
            suppressUntilElapsedMs = target
        }
    }

    fun isSuppressed(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Boolean {
        return nowElapsedMs < suppressUntilElapsedMs
    }
}

/**
 * 专为软支架横屏/竖屏设计的【上下方向识别 + 触屏自动暂停 + 防回弹/防卡死】传感器监测器：
 * 1. 修复重力基线锁死 Bug：无论调整支架角度还是触屏移动，重力向量都会平滑收敛到新姿态，绝不卡死在黄灯。
 * 2. 修复老旧手机陀螺仪零漂 Bug：使用陀螺仪变化量 + 平滑运动能量 EMA 判定静止，避免单帧毛刺打断回稳计时。
 * 3. 修复触屏红灯卡死 Bug：弹窗或系统手势吞掉 ACTION_UP 时，超过 2.5 秒无新触控自动释放回稳。
 * 4. 屏蔽手机自身马达振动：任务结束/开始提醒振动期间自动静默冷却，绝不误触发。
 */
class StandMotionDetector(
    context: Context,
    private val onTriggered: (PokeDirection) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _state = MutableStateFlow(StandMotionState.DISABLED)
    val state: StateFlow<StandMotionState> = _state.asStateFlow()

    @Volatile
    private var enabled = false

    @Volatile
    private var screenTouching = false

    @Volatile
    private var lastTouchActivityMs = 0L

    private var sensitivity = 1 // 0=低, 1=中, 2=高
    @Volatile
    private var doubleUpEnabled = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingFirstUpMs = 0L
    private var pendingFirstUpPeak = 0f
    private var pendingSingleUpRunnable: Runnable? = null
    private var pendingCenterPokeRunnable: Runnable? = null

    private var internalState = StandMotionState.DISABLED
    private var stillSinceMs = 0L
    private var cooldownUntilMs = 0L

    // 重力基线（持续低通跟踪，绝不因角度改变而锁死）
    private var hasGravity = false
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f

    // 陀螺仪零漂基线（自动校准老机型静态零偏）
    private var hasGyroBase = false
    private var bgx = 0f
    private var bgy = 0f
    private var bgz = 0f
    private var gyroDeltaMag = 0f

    // 平滑运动能量（抗单帧传感器毛刺）
    private var accelMotionEma = 0f
    private var gyroMotionEma = 0f

    companion object {
        private const val SETTLE_REQUIRED_MS = 2000L
        private const val COOLDOWN_MS = 1400L
        private const val TOUCH_RELEASE_COOLDOWN_MS = 900L
        private const val TOUCH_STUCK_TIMEOUT_MS = 2500L
        // 只对「戳屏幕/正面(CENTER)」延迟 0.2 秒确认：若期间检测到真实触屏点击（如点「收拾屋子」），立刻取消不误触发；上戳/下戳不延迟
        private const val CENTER_POKE_DELAY_MS = 200L
    }

    fun updateConfig(isEnabled: Boolean, sensitivityLevel: Int, isDoubleUpEnabled: Boolean = false) {
        sensitivity = sensitivityLevel.coerceIn(0, 2)
        doubleUpEnabled = isDoubleUpEnabled
        if (!doubleUpEnabled) {
            clearPendingDoubleUp()
        }
        if (isEnabled == enabled) return
        enabled = isEnabled
        if (enabled) {
            startListening()
        } else {
            stopListening()
        }
    }

    /**
     * 屏幕触摸时立刻暂停戳动感应，松手后自动冷却回稳恢复
     */
    fun onScreenTouchActive(touching: Boolean) {
        val now = SystemClock.elapsedRealtime()
        lastTouchActivityMs = now
        screenTouching = touching
        // 只要检测到真实触屏（按下或松手），立刻取消等待中的 0.2 秒「戳屏幕」延迟判定，防止点击按钮被误判成戳屏幕
        clearPendingCenterPoke()
        if (!enabled) return
        if (touching) {
            clearPendingDoubleUp()
            stillSinceMs = 0L
            setState(StandMotionState.TOUCH_PAUSED)
        } else {
            cooldownUntilMs = now + TOUCH_RELEASE_COOLDOWN_MS
            stillSinceMs = 0L
            // 松手后重置重力基线收敛速度，适应可能被微调过的支架角度
            setState(StandMotionState.COOLDOWN)
        }
    }

    /**
     * 触摸滑动过程中续期心跳，防止长按/滑动被超时误释放
     */
    fun onScreenTouchMove() {
        if (screenTouching) {
            lastTouchActivityMs = SystemClock.elapsedRealtime()
            clearPendingCenterPoke()
        }
    }

    private fun startListening() {
        hasGravity = false
        hasGyroBase = false
        gyroDeltaMag = 0f
        accelMotionEma = 0f
        gyroMotionEma = 0f
        stillSinceMs = 0L
        cooldownUntilMs = 0L
        setState(if (screenTouching) StandMotionState.TOUCH_PAUSED else StandMotionState.SETTLING)

        gyroSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        accelSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun clearPendingDoubleUp() {
        pendingSingleUpRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSingleUpRunnable = null
        pendingFirstUpMs = 0L
        pendingFirstUpPeak = 0f
    }

    private fun clearPendingCenterPoke() {
        pendingCenterPokeRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingCenterPokeRunnable = null
    }

    fun stopListening() {
        enabled = false
        clearPendingDoubleUp()
        clearPendingCenterPoke()
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) {
        }
        setState(StandMotionState.DISABLED)
    }

    private fun setState(next: StandMotionState) {
        if (internalState != next) {
            internalState = next
            _state.value = next
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled) return
        val now = SystemClock.elapsedRealtime()

        // 1. 陀螺仪采样（自动消除老机型静态零漂）
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            if (!hasGyroBase) {
                bgx = x; bgy = y; bgz = z
                hasGyroBase = true
                gyroDeltaMag = 0f
                return
            }
            val dx = x - bgx
            val dy = y - bgy
            val dz = z - bgz
            gyroDeltaMag = sqrt(dx * dx + dy * dy + dz * dz)
            gyroMotionEma = 0.78f * gyroMotionEma + 0.22f * gyroDeltaMag
            // 静态时缓慢跟踪零漂基线
            if (gyroDeltaMag < 0.25f) {
                val a = 0.96f
                bgx = a * bgx + (1f - a) * x
                bgy = a * bgy + (1f - a) * y
                bgz = a * bgz + (1f - a) * z
            }
            return
        }

        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        if (!hasGravity) {
            gx = x; gy = y; gz = z
            hasGravity = true
            return
        }

        // 先基于当前重力基线计算瞬时线性加速度和垂直向上投影
        val lx = x - gx
        val ly = y - gy
        val lz = z - gz
        val accelMag = sqrt(lx * lx + ly * ly + lz * lz)

        val gNorm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1f)
        val ux = gx / gNorm
        val uy = gy / gNorm
        val uz = gz / gNorm
        val aUp = lx * ux + ly * uy + lz * uz

        // 计算与重力向量严格正交的屏幕法向（前后戳方向），彻底消除斜放支架时的重力串扰
        val nxRaw = -uz * ux
        val nyRaw = -uz * uy
        val nzRaw = 1f - uz * uz
        val nNorm = sqrt(nxRaw * nxRaw + nyRaw * nyRaw + nzRaw * nzRaw)
        val aFront = if (nNorm > 0.15f) {
            (lx * nxRaw + ly * nyRaw + lz * nzRaw) / nNorm
        } else {
            lz
        }

        // 始终更新重力基线（非 ARMED 状态或触屏时更快收敛到新支架角度，彻底防止卡死黄灯！）
        val alpha = when {
            screenTouching -> 0.72f
            internalState == StandMotionState.ARMED -> 0.94f
            else -> 0.84f
        }
        gx = alpha * gx + (1f - alpha) * x
        gy = alpha * gy + (1f - alpha) * y
        gz = alpha * gz + (1f - alpha) * z

        accelMotionEma = 0.75f * accelMotionEma + 0.25f * accelMag

        // 触屏超时保护：如果弹窗/系统手势吞掉了 ACTION_UP，2.5 秒无新触控自动退出红灯
        if (screenTouching) {
            if (now - lastTouchActivityMs > TOUCH_STUCK_TIMEOUT_MS) {
                screenTouching = false
                cooldownUntilMs = now + TOUCH_RELEASE_COOLDOWN_MS
                stillSinceMs = 0L
                setState(StandMotionState.COOLDOWN)
            } else {
                setState(StandMotionState.TOUCH_PAUSED)
                return
            }
        }

        // 手机自身马达振动期间自动冷却屏蔽，防止自己震自己误触发
        if (StandMotionGuard.isSuppressed(now)) {
            stillSinceMs = 0L
            cooldownUntilMs = maxOf(cooldownUntilMs, now + 600L)
            setState(StandMotionState.COOLDOWN)
            return
        }

        // 静止判定（基于平滑 EMA 能量，抗单帧毛刺且兼容老旧传感器）
        val isQuiet = accelMotionEma < 0.32f && gyroMotionEma < 0.15f

        val verticalTrigger = when (sensitivity) {
            2 -> 0.62f // 高灵敏（轻点）
            1 -> 1.05f // 中灵敏（推荐）
            else -> 1.65f // 低灵敏（防误触）
        }

        // 防回弹「向上连戳两下」二次捕获窗：
        // 跳过 220ms 支架弹性回弹死区；在 220~680ms 黄金节奏窗内，若捕捉到能量重新冲高的同向 UP 主脉冲，立刻判定为双击！
        if (doubleUpEnabled && pendingFirstUpMs > 0L) {
            val dt = now - pendingFirstUpMs
            if (dt > 700L) {
                clearPendingDoubleUp()
            } else if (dt >= 220L && aUp >= maxOf(verticalTrigger * 0.95f, pendingFirstUpPeak * 0.55f) && abs(aUp) >= abs(aFront) * 0.85f) {
                clearPendingDoubleUp()
                cooldownUntilMs = now + COOLDOWN_MS
                stillSinceMs = 0L
                accelMotionEma = 1.6f
                setState(StandMotionState.COOLDOWN)
                onTriggered(PokeDirection.DOUBLE_UP)
                return
            }
        }

        when (internalState) {
            StandMotionState.TOUCH_PAUSED,
            StandMotionState.COOLDOWN -> {
                if (now >= cooldownUntilMs) {
                    stillSinceMs = 0L
                    setState(StandMotionState.SETTLING)
                }
            }
            StandMotionState.SETTLING -> {
                if (isQuiet) {
                    if (stillSinceMs == 0L) {
                        stillSinceMs = now
                    } else if (now - stillSinceMs >= SETTLE_REQUIRED_MS) {
                        setState(StandMotionState.ARMED)
                    }
                } else {
                    stillSinceMs = 0L
                }
            }
            StandMotionState.ARMED -> {
                // 结合陀螺仪角速度突变做双重确认，大幅提升老机型精准度、过滤桌面微振
                val gyroConfirmed = !hasGyroBase || gyroDeltaMag > 0.08f
                val frontTrigger = verticalTrigger * 1.15f
                val isFrontPoke = abs(aFront) >= frontTrigger &&
                    abs(aFront) > abs(aUp) * 1.25f &&
                    (gyroConfirmed || abs(aFront) >= frontTrigger * 1.25f)
                val isVerticalPoke = abs(aUp) >= verticalTrigger &&
                    abs(aUp) >= abs(aFront) * 0.90f &&
                    (gyroConfirmed || abs(aUp) >= verticalTrigger * 1.25f)
                if (isFrontPoke) {
                    clearPendingCenterPoke()
                    cooldownUntilMs = now + COOLDOWN_MS
                    stillSinceMs = 0L
                    accelMotionEma = 1.5f
                    setState(StandMotionState.COOLDOWN)
                    val triggerAtMs = now
                    val r = Runnable {
                        pendingCenterPokeRunnable = null
                        val checkNow = SystemClock.elapsedRealtime()
                        // 0.2 秒窗口内如果发生了真实触屏点击（例如点击「收拾屋子」），直接放弃触发
                        if (!enabled || screenTouching || (checkNow - lastTouchActivityMs) < 350L || lastTouchActivityMs >= triggerAtMs - 80L) {
                            return@Runnable
                        }
                        onTriggered(PokeDirection.CENTER)
                    }
                    pendingCenterPokeRunnable = r
                    mainHandler.postDelayed(r, CENTER_POKE_DELAY_MS)
                } else if (isVerticalPoke) {
                    val dir = if (aUp > 0f) PokeDirection.UP else PokeDirection.DOWN
                    if (dir == PokeDirection.UP && doubleUpEnabled) {
                        clearPendingDoubleUp()
                        pendingFirstUpMs = now
                        pendingFirstUpPeak = aUp
                        cooldownUntilMs = now + COOLDOWN_MS
                        stillSinceMs = 0L
                        accelMotionEma = 1.5f
                        setState(StandMotionState.COOLDOWN)
                        val r = Runnable {
                            if (pendingFirstUpMs > 0L) {
                                pendingFirstUpMs = 0L
                                pendingFirstUpPeak = 0f
                                pendingSingleUpRunnable = null
                                onTriggered(PokeDirection.UP)
                            }
                        }
                        pendingSingleUpRunnable = r
                        mainHandler.postDelayed(r, 480L)
                    } else {
                        cooldownUntilMs = now + COOLDOWN_MS
                        stillSinceMs = 0L
                        accelMotionEma = 1.5f
                        setState(StandMotionState.COOLDOWN)
                        onTriggered(dir)
                    }
                }
            }
            StandMotionState.DISABLED -> Unit
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
