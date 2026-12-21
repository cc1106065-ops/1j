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

data class FinishExtendPrompt(
    val eventId: Long,
    val taskId: String,
    val taskTitle: String,
    val isFromPomodoroWork: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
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
    NEXT_STYLE("切换下一套界面规格", "20 套桌面时钟规格循环切换"),
    PEEK_BRIGHTNESS("夜间轻碰提亮 8 秒", "晚上极暗时亮起 8 秒再自动恢复"),
    SYNC_CALENDAR("立即同步谷歌日历", "强制拉取最新日程"),
    TOGGLE_DOCK("显示 / 隐藏底部栏", "呼出或隐藏底部 Dock"),
    PLAY_CHIME("播放清脆专注提示音", "发出一声柔和冥想钵叮咚声"),
    TOGGLE_VOICE("开关离线语音控制", "开启/关闭内置离线中文语音监听"),
    SHOW_SCHEDULE_20S("查看今日全部日程（可调时长）", "弹出今日全部日程并可打勾联动记分板"),
    TOGGLE_TICK("开关钟表滴滴声", "开启/关闭当前所选单音调秒针滴滴声"),
    SHOW_TASKS_PEEK("查看今日任务（待办清单）", "弹出拿快递/退货等今日任务浮层，可勾选与新增"),
    SHOW_SCHEDULE_AND_TASKS("查看今日日程与任务（同屏）", "同时展示今日日程与今日任务，横屏左右双栏一目了然"),
    OPEN_REWARD_STORE("打开专注奖励兑换表", "一键打开/关闭专注奖励兑换页，按已完成专注块挑奖励")
}

data class FocusSettings(
    val soundPresetIndex: Int = 0, // 默认第1名：深度朗读思考波 (32Hz+10Hz)
    val soundVolume: Float = 0.65f,
    val motionEnabled: Boolean = true,
    val motionSensitivity: Int = 1, // 0=低, 1=中(推荐), 2=高
    val pokeUpActionIndex: Int = 10, // 默认从下往上戳：开关离线语音控制
    val pokeDownActionIndex: Int = 11, // 默认从上往下戳：查看今日全部日程
    val pokeCenterActionIndex: Int = 0,
    val rewardPokeUpActionIndex: Int = TouchAction.SHOW_TASKS_PEEK.ordinal,
    val rewardPokeDownActionIndex: Int = TouchAction.SHOW_SCHEDULE_20S.ordinal,
    val proximityWaveEnabled: Boolean = true, // 刘海红外距离传感器：手掌虚晃一下
    val proximityWaveActionIndex: Int = TouchAction.SHOW_SCHEDULE_20S.ordinal, // 默认打开今日日程表
    val deskDoubleTapEnabled: Boolean = true, // 指节轻敲桌面两下（桌面共振双击）
    val deskDoubleTapSensitivity: Int = 1, // 4档灵敏度：0=低, 1=中, 2=高, 3=极高
    val deskDoubleTapActionIndex: Int = TouchAction.SHOW_SCHEDULE_20S.ordinal, // 默认打开今日日程表
    val pokeDoubleUpEnabled: Boolean = true, // 向上连戳两下（防支架回弹双击）
    val pokeDoubleUpActionIndex: Int = TouchAction.SHOW_TASKS_PEEK.ordinal, // 默认打开今日任务表 // 默认戳屏幕中间/灵动岛：开关当前专注声音
    val pokeFeedbackBeep: Boolean = true, // 轻碰触发时发出一声滴滴声
    val pokeFeedbackVibrate: Boolean = true, // 轻碰触发时短促震动一下
    val schedulePeekDurationSec: Int = 20, // 0=不自动关闭, 10/20/30/40/60/300/600
    val showMotionStatusLight: Boolean = true, // 右上角红/黄/绿感应状态灯开关
    val autoBrightnessEnabled: Boolean = true,
    val brightHighHour: Int = 8, // 早上几点自动最高亮度 (0..23)
    val brightLowHour: Int = 21, // 晚上几点开始光线监测/低亮 (0..23)
    val lightSensorNightEnabled: Boolean = true, // 晚上 21:00-23:00 光线传感器监测：关灯才降到最低亮度，开灯保持不变
    val lightSensorEndHour: Int = 23, // 光线监测结束时间（默认 23:00 之后统一最低护眼亮度）
    val darkAutoSleepWaveEnabled: Boolean = true, // 晚上关灯自动播放德尔塔助眠波(2.5Hz)，开灯自动切回之前选的波
    val idleMicroStyleIndex: Int = 0, // 空档喝水/微行动界面预设配色（0..9 共10套，默认 0=极简纯白）
    val idleMicroLayoutIndex: Int = 0, // 空档喝水界面布局规格（0..4 共5种精致规格）
    val idleFingerCameraEnabled: Boolean = false, // 喝水界面专属摄像头手指识别（比 1–5 自动打卡）
    val clockEyeCareEnabled: Boolean = true, // 时间界面专属前置摄像头久坐 20 分钟护眼红屏提醒（离开 3 分钟才解除）
    val idleCustomColorEnabled: Boolean = false, // 喝水界面自定义手调色开关
    val idleCustomBgHue: Float = 210f, // 自定义背景色相 (0..360)
    val idleCustomBgLightness: Float = 0.96f, // 自定义背景明暗 (0.06..0.98)
    val idleCustomAccentHue: Float = 215f, // 自定义强调色相 (0..360)
    val rootChargeLimit90Enabled: Boolean = true, // Root 90% 充电保护（充到 90% 暂停充电防鼓包）
    val voiceEnabled: Boolean = false, // 语音控制开关
    val useChinaMirror: Boolean = true,
    val autoCheckUpdateEnabled: Boolean = true, // 每 10 秒自动检测新版本并自动下载安装
    // 振动提醒自定义参数
    val vibrateOnFinish: Boolean = true, // 倒计时/任务结束时振动
    val vibrateOnStart: Boolean = true, // 下一个任务开始时振动
    val vibrateDurationMs: Int = 220, // 单次振动时长 (50..1000ms)
    val vibrateGapMs: Int = 160, // 振动间隔/频率控制 (50..1000ms)
    val vibrateCount: Int = 2, // 连续振动次数 (1..6)
    val vibrateAmplitude: Int = 85, // 振动强度百分比 (20..100%)
    // 钟表滴答声设置
    val tickSoundEnabled: Boolean = false,
    val tickSoundIndex: Int = 0,
    val tickSoundVolume: Float = 0.55f,
    // Root 权限自动化（OPPO A3 静默自动更新 + 每分钟强制同步谷歌日历）
    val rootEnabled: Boolean = true,
    val rootSilentUpdateEnabled: Boolean = true,
    val rootCalendarSyncEveryMin: Boolean = true,
    // 多轨白噪音混音（叠音1 & 叠音2，-1 表示关闭）
    val mixLayer1PresetIndex: Int = -1,
    val mixLayer1Volume: Float = 0.40f,
    val mixLayer2PresetIndex: Int = -1,
    val mixLayer2Volume: Float = 0.30f,
    // 倒计时结束自动转入超额正计时 (Overtime)
    val overtimeEnabled: Boolean = true,
    // OTA 自动检测间隔（秒：10 / 60 / 300 / 900）
    val otaIntervalSeconds: Int = 60,
    // 前置摄像头隔空挥手感应（3 个方向独立自定义动作）
    val airWaveEnabled: Boolean = false,
    val airWaveSensitivity: Int = 1, // 0=低, 1=中(推荐), 2=高
    val airWaveRightToLeftActionIndex: Int = 11, // 默认从右往左挥：查看今日全部日程
    val airWaveLeftToRightActionIndex: Int = 5, // 默认从左往右挥：切换下一套界面规格
    val airWaveBottomToTopActionIndex: Int = 0, // 默认从下往上挥：开关当前专注声音
    val airWaveFlipHorizontal: Boolean = false, // 左右方向镜像反转（适配特殊前摄安装方向）
    val airWaveProximityGuard: Boolean = false, // 红外近距防误触双保险
    // 专注结束「+10 分钟续杯」浮层显示时长（0=关闭，默认 15 秒，可选 10/15/20/30 秒）
    val finishExtendBannerSec: Int = 15,
    // 番茄钟「干活 + 休息自动循环」默认参数
    val pomodoroWorkMinutes: Int = 45,
    val pomodoroBreakMinutes: Int = 10,
    val pomodoroTotalRounds: Int = 4, // 0=无限循环
    // 多机实时同步（方案一：AES-256 加密 MQTT 0.5~2秒秒推 + 方案二：Supabase 免费云数据库永久备份）
    val syncMqttEnabled: Boolean = true,
    val syncPassphrase: String = CloudSyncManager.DEFAULT_SYNC_PASSPHRASE,
    val syncMqttHost: String = "broker.emqx.io",
    val syncMqttPort: Int = 1883,
    val syncSupabaseEnabled: Boolean = false,
    val syncSupabaseUrl: String = "",
    val syncSupabaseKey: String = "",
    val syncIncludeGestures: Boolean = true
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
    val currentIndex: Int = -1,
    val isOvertime: Boolean = false,
    val overtimeSeconds: Int = 0,
    val targetEndEpochMs: Long = 0L,
    val upcomingStartEpochMs: Long = 0L,
    val isPomodoro: Boolean = false,
    val isPomodoroBreak: Boolean = false,
    val pomodoroRound: Int = 0,
    val pomodoroTotalRounds: Int = 0,
    val pomodoroWorkMinutes: Int = 45,
    val pomodoroBreakMinutes: Int = 10,
    val activeRewardRecordId: String? = null
) {
    val progress: Float
        get() = if (totalSeconds > 0 && isRunning) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
