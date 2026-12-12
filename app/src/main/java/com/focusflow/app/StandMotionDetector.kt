package com.focusflow.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

enum class PokeDirection(val label: String) {
    UP("从下往上戳"),
    DOWN("从上往下戳")
}

enum class StandMotionState(val label: String) {
    DISABLED("已关闭"),
    TOUCH_PAUSED("触屏操作中 · 已暂停感应"),
    SETTLING("等待支架完全静止…"),
    ARMED("已静止就绪 · 可上下戳触发"),
    COOLDOWN("已触发 · 等待支架回稳…")
}

/**
 * 专为支架横屏/竖屏设计的【上下方向识别 + 触屏自动暂停 + 防回弹抖动】传感器监测器：
 * - 手指触摸屏幕期间自动暂停检测（红灯），松手后进入 1.2 秒冷却 + 2.5 秒静止回稳才恢复绿灯就绪，彻底杜绝点屏幕误触！
 * - 自动通过静态重力向量确定真实世界的「向上」单位方向 u = g / |g|（无论刘海在左、在右还是竖屏均自动适配）。
 * - 就绪后瞬间捕获第一波垂直线性加速度投影 aUp = a_linear · u：
 *     aUp > +阈值 -> 从下往上戳 (PokeDirection.UP)
 *     aUp < -阈值 -> 从上往下戳 (PokeDirection.DOWN)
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

    private var sensitivity = 1 // 0=低, 1=中, 2=高

    private var internalState = StandMotionState.DISABLED
    private var stillSinceMs = 0L
    private var cooldownUntilMs = 0L

    private var hasGravity = false
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f

    private var lastGyroMag = 0f
    private var lastAccelMag = 0f

    companion object {
        private const val SETTLE_REQUIRED_MS = 2500L
        private const val COOLDOWN_MS = 1500L
        private const val TOUCH_RELEASE_COOLDOWN_MS = 1200L
    }

    fun updateConfig(isEnabled: Boolean, sensitivityLevel: Int) {
        sensitivity = sensitivityLevel.coerceIn(0, 2)
        if (isEnabled == enabled) return
        enabled = isEnabled
        if (enabled) {
            startListening()
        } else {
            stopListening()
        }
    }

    /**
     * 屏幕触摸时立刻暂停戳动感应，松手后自动回稳恢复
     */
    fun onScreenTouchActive(touching: Boolean) {
        screenTouching = touching
        if (!enabled) return
        val now = SystemClock.elapsedRealtime()
        if (touching) {
            stillSinceMs = 0L
            setState(StandMotionState.TOUCH_PAUSED)
        } else {
            cooldownUntilMs = now + TOUCH_RELEASE_COOLDOWN_MS
            stillSinceMs = 0L
            setState(StandMotionState.COOLDOWN)
        }
    }

    private fun startListening() {
        hasGravity = false
        lastGyroMag = 0f
        lastAccelMag = 0f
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

    fun stopListening() {
        enabled = false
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
        if (screenTouching) {
            setState(StandMotionState.TOUCH_PAUSED)
            return
        }
        val now = SystemClock.elapsedRealtime()

        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            lastGyroMag = sqrt(x * x + y * y + z * z)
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

        val lx = x - gx
        val ly = y - gy
        val lz = z - gz
        lastAccelMag = sqrt(lx * lx + ly * ly + lz * lz)

        val gNorm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1f)
        val aUp = (lx * gx + ly * gy + lz * gz) / gNorm

        if (lastAccelMag < 1.2f) {
            val alpha = 0.90f
            gx = alpha * gx + (1f - alpha) * x
            gy = alpha * gy + (1f - alpha) * y
            gz = alpha * gz + (1f - alpha) * z
        }

        val quietGyro = 0.09f
        val quietAccel = 0.25f
        val isQuiet = lastGyroMag < quietGyro && lastAccelMag < quietAccel

        val verticalTrigger = when (sensitivity) {
            2 -> 0.55f
            1 -> 0.95f
            else -> 1.55f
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
                if (abs(aUp) >= verticalTrigger) {
                    val dir = if (aUp > 0f) PokeDirection.UP else PokeDirection.DOWN
                    cooldownUntilMs = now + COOLDOWN_MS
                    stillSinceMs = 0L
                    setState(StandMotionState.COOLDOWN)
                    onTriggered(dir)
                }
            }
            StandMotionState.DISABLED -> Unit
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
