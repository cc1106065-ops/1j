package com.focusflow.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * 刘海/听筒红外距离传感器「手掌/手指虚晃一下」监测器：
 * - 功耗近乎为 0（无需开摄像头），关灯摸黑同样可用。
 * - 手掌靠近遮挡 50ms ~ 1400ms 后移开即触发，过滤瞬时杂波与长期遮挡（如装袋/扣放）。
 */
class ProximityWaveDetector(
    context: Context,
    private val onTriggered: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var enabled = false
    private var isNear = false
    private var nearStartMs = 0L
    private var cooldownUntilMs = 0L

    fun isSupported(): Boolean = proximitySensor != null

    fun setEnabled(enable: Boolean) {
        if (enable == enabled) return
        enabled = enable
        isNear = false
        nearStartMs = 0L
        if (enable && proximitySensor != null) {
            sensorManager?.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sensorManager?.unregisterListener(this)
        }
    }

    fun release() {
        enabled = false
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled || event.sensor.type != Sensor.TYPE_PROXIMITY) return
        val maxRange = (proximitySensor?.maximumRange ?: 5f).coerceAtLeast(1f)
        val nearThreshold = minOf(maxRange * 0.6f, 4.5f)
        val dist = event.values.firstOrNull() ?: return
        val now = SystemClock.elapsedRealtime()
        val nowNear = dist < nearThreshold

        if (nowNear && !isNear) {
            isNear = true
            nearStartMs = now
        } else if (!nowNear && isNear) {
            isNear = false
            val heldMs = now - nearStartMs
            if (heldMs in 50L..1400L && now >= cooldownUntilMs) {
                cooldownUntilMs = now + 1200L
                mainHandler.post { onTriggered() }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/**
 * 桌面共振「指节轻敲桌面两下」监测器（支持 4 档灵敏度：0=低 / 1=中 / 2=高 / 3=极高）：
 * - 优先使用线性加速度传感器（无重力分量），老机型自动回退加速度计高通滤波。
 * - 自动在触屏操作与手机马达振动期间屏蔽，并校验两次清脆共振的节奏窗口（160ms ~ 580ms）。
 */
class DeskDoubleTapDetector(
    context: Context,
    private val onTriggered: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val linearSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val fallbackAccel: Sensor? = if (linearSensor == null) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    } else null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var enabled = false
    @Volatile
    private var screenTouching = false
    @Volatile
    private var sensitivity = 1 // 0=低, 1=中, 2=高, 3=极高

    private var hasGravity = false
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f

    private var firstTapMs = 0L
    private var firstTapMag = 0f
    private var cooldownUntilMs = 0L

    fun updateConfig(isEnabled: Boolean, sens: Int) {
        sensitivity = sens.coerceIn(0, 3)
        if (isEnabled == enabled) return
        enabled = isEnabled
        firstTapMs = 0L
        firstTapMag = 0f
        hasGravity = false
        val targetSensor = linearSensor ?: fallbackAccel
        if (isEnabled && targetSensor != null) {
            sensorManager?.registerListener(this, targetSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            sensorManager?.unregisterListener(this)
        }
    }

    fun setScreenTouching(touching: Boolean) {
        screenTouching = touching
        if (touching) {
            firstTapMs = 0L
            cooldownUntilMs = SystemClock.elapsedRealtime() + 450L
        }
    }

    fun release() {
        enabled = false
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled) return
        val now = SystemClock.elapsedRealtime()
        if (screenTouching || StandMotionGuard.isSuppressed(now) || now < cooldownUntilMs) {
            firstTapMs = 0L
            return
        }

        val lx: Float
        val ly: Float
        val lz: Float
        if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
            lx = event.values[0]
            ly = event.values[1]
            lz = event.values[2]
        } else {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            if (!hasGravity) {
                gx = x; gy = y; gz = z
                hasGravity = true
                return
            }
            gx = 0.85f * gx + 0.15f * x
            gy = 0.85f * gy + 0.15f * y
            gz = 0.85f * gz + 0.15f * z
            lx = x - gx
            ly = y - gy
            lz = z - gz
        }

        val mag = sqrt(lx * lx + ly * ly + lz * lz)

        // 4 档灵敏度阈值（m/s²）
        val threshold = when (sensitivity) {
            3 -> 0.30f // 极高（极轻指节敲桌面）
            2 -> 0.50f // 高（轻敲）
            1 -> 0.85f // 中（推荐）
            else -> 1.35f // 低（强防误触）
        }

        // 过滤极大晃动（那是拿取或重戳支架，不是轻敲桌面）
        if (mag > 8.5f) {
            firstTapMs = 0L
            cooldownUntilMs = now + 700L
            return
        }

        if (firstTapMs > 0L && now - firstTapMs > 600L) {
            firstTapMs = 0L
        }

        if (mag >= threshold) {
            if (firstTapMs == 0L) {
                firstTapMs = now
                firstTapMag = mag
            } else {
                val dt = now - firstTapMs
                // 160ms 死区过滤第一下余震，160~580ms 内捕捉第二下清脆共振
                if (dt in 160L..580L && mag >= threshold * 0.85f && mag <= firstTapMag * 2.5f) {
                    firstTapMs = 0L
                    cooldownUntilMs = now + 1500L
                    mainHandler.post { onTriggered() }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
