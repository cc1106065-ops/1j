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
import kotlin.math.sqrt

enum class StandMotionState(val label: String) {
    DISABLED("已关闭"),
    SETTLING("等待支架完全静止…"),
    ARMED("已静止就绪 · 轻碰触发"),
    COOLDOWN("已触发 · 等待支架回稳…")
}

/**
 * 专为软弹/悬臂手机支架设计的防抖陀螺仪 + 加速度计监测器：
 * 1. 放上支架后，必须连续 2.5 秒完全静止（波动低于静音阈值）才进入 ARMED 就绪状态；
 * 2. 就绪后一旦轻碰手机，立即触发动作并进入 1.5 秒硬冷却，随后重新等待 2.5 秒完全静止，
 *    彻底杜绝软支架反复晃动导致的多次误触发。
 * 3. 若老旧安卓 5.0 机型没有物理陀螺仪，自动由加速度计高通滤波接管。
 */
class StandMotionDetector(
    context: Context,
    private val onTriggered: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _state = MutableStateFlow(StandMotionState.DISABLED)
    val state: StateFlow<StandMotionState> = _state.asStateFlow()

    private var enabled = false
    private var sensitivity = 1 // 0=低, 1=中, 2=高

    private var internalState = StandMotionState.DISABLED
    private var stillSinceMs = 0L
    private var cooldownUntilMs = 0L

    // High-pass gravity estimator for accelerometer fallback
    private var hasGravity = false
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f

    private var lastGyroMag = 0f
    private var lastAccelDelta = 0f

    companion object {
        private const val SETTLE_REQUIRED_MS = 2500L
        private const val COOLDOWN_MS = 1500L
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

    private fun startListening() {
        hasGravity = false
        lastGyroMag = 0f
        lastAccelDelta = 0f
        stillSinceMs = 0L
        cooldownUntilMs = 0L
        setState(StandMotionState.SETTLING)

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
        val now = SystemClock.elapsedRealtime()

        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                lastGyroMag = sqrt(x * x + y * y + z * z)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                if (!hasGravity) {
                    gx = x; gy = y; gz = z
                    hasGravity = true
                    lastAccelDelta = 0f
                    return
                }
                val alpha = 0.85f
                gx = alpha * gx + (1f - alpha) * x
                gy = alpha * gy + (1f - alpha) * y
                gz = alpha * gz + (1f - alpha) * z
                val lx = x - gx
                val ly = y - gy
                val lz = z - gz
                lastAccelDelta = sqrt(lx * lx + ly * ly + lz * lz)
            }
            else -> return
        }

        // Quiet thresholds (must stay below both to be considered completely still)
        val quietGyro = 0.08f
        val quietAccel = 0.22f
        val isQuiet = lastGyroMag < quietGyro && lastAccelDelta < quietAccel

        // Trigger thresholds by sensitivity: 0=低, 1=中(推荐), 2=高
        val triggerGyro = when (sensitivity) {
            2 -> 0.22f
            1 -> 0.42f
            else -> 0.75f
        }
        val triggerAccel = when (sensitivity) {
            2 -> 0.55f
            1 -> 0.95f
            else -> 1.65f
        }
        val isTriggered = (gyroSensor != null && lastGyroMag >= triggerGyro) ||
            (lastAccelDelta >= triggerAccel)

        when (internalState) {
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
                if (isTriggered) {
                    cooldownUntilMs = now + COOLDOWN_MS
                    stillSinceMs = 0L
                    setState(StandMotionState.COOLDOWN)
                    onTriggered()
                }
            }
            StandMotionState.DISABLED -> Unit
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
