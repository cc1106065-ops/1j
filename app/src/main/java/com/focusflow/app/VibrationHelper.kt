package com.focusflow.app

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 可自定义参数的高精度振动提醒工具：
 * 支持单次时长、振动间隔（频率）、振动次数、振动强度（振幅），兼容 Android 5.0 ~ 14+。
 */
object VibrationHelper {

    private fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 按自定义参数触发振动
     * @param durationMs 单次脉冲时长 (50..1000 ms)
     * @param gapMs 两次脉冲间隔时长 (50..1000 ms)，越小频率越急促
     * @param count 连续振动次数 (1..6)
     * @param amplitudePercent 振动强度百分比 (20..100)，API 26+ 支持调节振幅
     */
    fun vibrateCustom(
        context: Context,
        durationMs: Int,
        gapMs: Int,
        count: Int,
        amplitudePercent: Int
    ) {
        val vib = getVibrator(context) ?: return
        if (!vib.hasVibrator()) return

        val safeDur = durationMs.coerceIn(50, 1000).toLong()
        val safeGap = gapMs.coerceIn(50, 1000).toLong()
        val safeCount = count.coerceIn(1, 6)
        val safeAmp = ((amplitudePercent.coerceIn(20, 100) / 100f) * 255f).toInt().coerceIn(20, 255)

        // 通知支架防抖守卫：手机自身马达振动期间屏蔽轻碰感应，防止自振误触
        val totalMs = safeCount * safeDur + (safeCount - 1).coerceAtLeast(0) * safeGap
        StandMotionGuard.suppressFor(totalMs + 500L)

        // 构造波形：[初始延迟 0, 震, 停, 震, 停, ...]
        val timings = LongArray(safeCount * 2)
        val amplitudes = IntArray(safeCount * 2)
        for (i in 0 until safeCount) {
            timings[i * 2] = if (i == 0) 0L else safeGap
            amplitudes[i * 2] = 0
            timings[i * 2 + 1] = safeDur
            amplitudes[i * 2 + 1] = safeAmp
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vib.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, -1)
            }
        } catch (_: Exception) {
        }
    }

    /**
     * 读取已保存的设置并按事件类型（任务结束 / 下一任务开始）触发振动
     */
    fun triggerTaskEvent(context: Context, isFinish: Boolean) {
        val p = context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
        val enabled = if (isFinish) {
            p.getBoolean("set_vib_finish", true)
        } else {
            p.getBoolean("set_vib_start", true)
        }
        if (!enabled) return

        val dur = p.getInt("set_vib_dur", 220).coerceIn(50, 1000)
        val gap = p.getInt("set_vib_gap", 160).coerceIn(50, 1000)
        val count = p.getInt("set_vib_count", 2).coerceIn(1, 6)
        val amp = p.getInt("set_vib_amp", 85).coerceIn(20, 100)
        vibrateCustom(context, dur, gap, count, amp)
    }

    /**
     * 计算一次完整自定义振动大约持续的毫秒数（用于无缝衔接任务时错开结束震与开始震）
     */
    fun estimateTotalDurationMs(context: Context): Long {
        val p = context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
        val dur = p.getInt("set_vib_dur", 220).coerceIn(50, 1000).toLong()
        val gap = p.getInt("set_vib_gap", 160).coerceIn(50, 1000).toLong()
        val count = p.getInt("set_vib_count", 2).coerceIn(1, 6)
        return count * dur + (count - 1).coerceAtLeast(0) * gap
    }
}
