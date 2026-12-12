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
import kotlin.math.max

data class AmbientLightState(
    val hasSensor: Boolean = false,
    val currentLux: Float = -1f,
    val litBaselineLux: Float = 0f,
    val isRoomDark: Boolean = false
)

/**
 * 夜间开灯/关灯智能光线监测器（基于 Android 光线传感器 Sensor.TYPE_LIGHT）
 * - 持续学习开灯时的环境光基线（litBaselineLux）
 * - 即使关灯后旁边有手机屏幕或手电筒余光（5~10 lux），只要相对开灯基线骤降 >= 82% 或进入绝对暗室（<= 5 lux）
 *   且持续 3.5 秒（防挥手/人影短暂遮挡误触），才确认「已关灯」并通知主界面将亮度压到最低。
 * - 若监测时段内重新开灯（持续 2.5 秒恢复明亮），自动切回正常高亮。
 */
class AmbientLightMonitor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val _state = MutableStateFlow(AmbientLightState(hasSensor = lightSensor != null))
    val state: StateFlow<AmbientLightState> = _state.asStateFlow()

    private var registered = false
    private var emaLux = -1f
    private var litBaselineLux = 0f
    private var isRoomDark = false
    private var darkCandidateSinceMs = 0L
    private var litCandidateSinceMs = 0L

    companion object {
        private const val DARK_HOLD_MS = 3500L          // 连续暗 3.5 秒才确认关灯，过滤挥手遮挡
        private const val LIT_HOLD_MS = 2500L           // 连续亮 2.5 秒才确认重新开灯
        private const val ABSOLUTE_DARK_LUX = 5.5f      // 无基线时的绝对关灯阈值（允许微弱手机光）
        private const val DROP_MAX_DARK_LUX = 12f       // 有开灯基线时，骤降后允许的余光上限（如手电筒/另一台手机余光）
        private const val DROP_RATIO_THRESHOLD = 0.18f  // 相对开灯基线跌到 18% 以下（即骤降 >= 82%）
        private const val MIN_LIT_BASELINE = 22f        // 认为是正常开灯环境的最低照度
        private const val RECOVER_MIN_LIT_LUX = 20f     // 重新判定为开灯的最低照度
    }

    fun start() {
        if (registered || lightSensor == null) return
        try {
            registered = sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
        } catch (_: Exception) {
            registered = false
        }
    }

    fun stop() {
        if (!registered) return
        try {
            sensorManager.unregisterListener(this)
        } catch (_: Exception) {
        }
        registered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_LIGHT) return
        val rawLux = event.values.firstOrNull()?.coerceAtLeast(0f) ?: return
        val nowMs = SystemClock.elapsedRealtime()

        // 一阶指数平滑，消除单帧抖动
        emaLux = if (emaLux < 0f) rawLux else (emaLux * 0.65f + rawLux * 0.35f)

        // 当处于开灯状态且照度足够时，缓慢更新开灯环境基线
        if (!isRoomDark && emaLux >= MIN_LIT_BASELINE) {
            litBaselineLux = if (litBaselineLux < MIN_LIT_BASELINE) {
                emaLux
            } else {
                (litBaselineLux * 0.96f + emaLux * 0.04f).coerceIn(MIN_LIT_BASELINE, 600f)
            }
        }

        // 计算当前的「关灯」判定阈值：
        // 1) 若之前记录过开灯基线（例如 90 lux），跌到基线 18% 以下且 <= 12 lux（骤降极大）即视为关灯候选
        // 2) 若一开始就是暗室，<= 5.5 lux 即视为关灯候选
        val dropDarkCutoff = if (litBaselineLux >= MIN_LIT_BASELINE) {
            (litBaselineLux * DROP_RATIO_THRESHOLD).coerceIn(ABSOLUTE_DARK_LUX, DROP_MAX_DARK_LUX)
        } else {
            ABSOLUTE_DARK_LUX
        }
        val looksDarkNow = emaLux <= dropDarkCutoff

        // 计算「重新开灯」的恢复阈值（带回滞防来回闪烁）
        val recoverLitCutoff = if (litBaselineLux >= MIN_LIT_BASELINE) {
            max(RECOVER_MIN_LIT_LUX, (litBaselineLux * 0.45f).coerceAtMost(40f))
        } else {
            RECOVER_MIN_LIT_LUX
        }
        val looksLitNow = emaLux >= recoverLitCutoff

        if (!isRoomDark) {
            litCandidateSinceMs = 0L
            if (looksDarkNow) {
                if (darkCandidateSinceMs == 0L) {
                    darkCandidateSinceMs = nowMs
                } else if (nowMs - darkCandidateSinceMs >= DARK_HOLD_MS) {
                    isRoomDark = true
                    darkCandidateSinceMs = 0L
                }
            } else {
                darkCandidateSinceMs = 0L
            }
        } else {
            darkCandidateSinceMs = 0L
            if (looksLitNow) {
                if (litCandidateSinceMs == 0L) {
                    litCandidateSinceMs = nowMs
                } else if (nowMs - litCandidateSinceMs >= LIT_HOLD_MS) {
                    isRoomDark = false
                    litCandidateSinceMs = 0L
                    if (emaLux >= MIN_LIT_BASELINE && litBaselineLux < MIN_LIT_BASELINE) {
                        litBaselineLux = emaLux
                    }
                }
            } else {
                litCandidateSinceMs = 0L
            }
        }

        _state.value = AmbientLightState(
            hasSensor = true,
            currentLux = emaLux,
            litBaselineLux = litBaselineLux,
            isRoomDark = isRoomDark
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // no-op
    }
}
