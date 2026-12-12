package com.focusflow.app

data class CalendarTask(
    val id: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val calendarName: String,
    val color: Int
) {
    val durationMinutes: Int
        get() = ((endMillis - startMillis) / 60000L).toInt().coerceAtLeast(1)
}

data class TodoItem(
    val id: String,
    val title: String,
    val minutes: Int,
    val done: Boolean = false
)

data class QueuedTask(
    val id: String,
    val title: String,
    val timeRange: String,
    val startMillis: Long,
    val endMillis: Long,
    val durationSeconds: Int,
    val accentColor: Int = 0xFF9B8AFB.toInt()
)

data class ElementStyleConfig(
    val scalePercent: Int = 100,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val colorIndex: Int = 0
)

data class FocusCustomConfig(
    val bgColorIndex: Int = 0,
    val clock: ElementStyleConfig = ElementStyleConfig(),
    val countdown: ElementStyleConfig = ElementStyleConfig(),
    val progressBar: ElementStyleConfig = ElementStyleConfig(),
    val timeRange: ElementStyleConfig = ElementStyleConfig(),
    val title: ElementStyleConfig = ElementStyleConfig()
)

enum class TouchAction(val title: String, val desc: String) {
    TOGGLE_SOUND("开关当前专注声音", "触发播放所选声音，再触发停止"),
    NEXT_SOUND("切换下一种专注声音", "依次循环切换 20 种学习声景并播放"),
    TOGGLE_ALPHA("一键阿尔法波 (10Hz)", "直接开启/关闭标准阿尔法学习波"),
    TOGGLE_BROWN("一键棕噪音 / 暗噪音", "开启/关闭低沉暗噪音压杂念"),
    TOGGLE_NIGHT_BG("切换纯黑夜间 / 默认背景", "夜间秒切纯黑，白天切回浅色"),
    NEXT_STYLE("切换下一套界面规格", "13 套桌面时钟规格循环切换"),
    PEEK_BRIGHTNESS("夜间轻碰提亮 8 秒", "晚上极暗时亮起 8 秒再自动恢复"),
    SYNC_CALENDAR("立即同步谷歌日历", "强制拉取最新日程"),
    TOGGLE_DOCK("显示 / 隐藏底部栏", "呼出或隐藏底部 Dock"),
    PLAY_CHIME("播放清脆专注提示音", "发出一声柔和冥想钵叮咚声"),
    TOGGLE_VOICE("开关离线语音控制", "开启/关闭内置离线中文语音监听"),
    SHOW_SCHEDULE_20S("查看今日全部日程（20秒）", "弹出今天所有日程，20 秒后自动恢复时钟")
}

data class FocusSettings(
    val soundPresetIndex: Int = 9, // 默认标准阿尔法波 10Hz
    val soundVolume: Float = 0.65f,
    val motionEnabled: Boolean = true,
    val motionSensitivity: Int = 1, // 0=低, 1=中(推荐), 2=高
    val pokeUpActionIndex: Int = 10, // 默认从下往上戳：开关离线语音控制
    val pokeDownActionIndex: Int = 11, // 默认从上往下戳：查看今日全部日程（20秒）
    val autoBrightnessEnabled: Boolean = true,
    val brightHighHour: Int = 8, // 早上几点自动最高亮度 (0..23)
    val brightLowHour: Int = 21, // 晚上几点自动最低亮度 (0..23)
    val voiceEnabled: Boolean = false, // 语音控制开关
    val useChinaMirror: Boolean = true
)

data class TimerState(
    val isManualMode: Boolean = false,
    val isAutoPilotOn: Boolean = true,
    val taskId: String = "",
    val taskTitle: String = "",
    val timeRange: String = "",
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val isRunning: Boolean = false,
    val isWaitingUpcoming: Boolean = false,
    val secondsUntilUpcoming: Int = 0,
    val queue: List<QueuedTask> = emptyList(),
    val currentIndex: Int = -1
) {
    val progress: Float
        get() = if (totalSeconds > 0 && isRunning) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
