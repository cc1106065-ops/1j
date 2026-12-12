package com.focusflow.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.CalendarContract
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimerRepository {
    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private val _events = MutableStateFlow<List<CalendarTask>>(emptyList())
    val events: StateFlow<List<CalendarTask>> = _events.asStateFlow()

    internal fun updateState(state: TimerState) {
        _state.value = state
    }

    internal fun updateEvents(events: List<CalendarTask>) {
        _events.value = events
    }
}

class FocusTimerService : Service() {

    companion object {
        const val ACTION_START_AUTO_PILOT = "com.focusflow.START_AUTO_PILOT"
        const val ACTION_REFRESH_CALENDAR = "com.focusflow.REFRESH_CALENDAR"
        const val ACTION_START_MANUAL = "com.focusflow.START_MANUAL"
        const val ACTION_PAUSE_MANUAL = "com.focusflow.PAUSE_MANUAL"
        const val ACTION_RESUME_MANUAL = "com.focusflow.RESUME_MANUAL"
        const val ACTION_RETURN_AUTO = "com.focusflow.RETURN_AUTO"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_RANGE = "range"
        const val EXTRA_ID = "id"
        private const val CHANNEL_ID = "focus_timer_channel"
        private const val NOTIF_ID = 1001

        fun startAutoPilot(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_AUTO_PILOT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun requestRefresh(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_REFRESH_CALENDAR
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                startAutoPilot(context)
            }
        }

        fun startManualFocus(
            context: Context,
            title: String,
            seconds: Int,
            timeRange: String? = null,
            taskId: String? = null
        ) {
            val safeSec = seconds.coerceAtLeast(1)
            val rangeStr = timeRange ?: run {
                val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                val now = System.currentTimeMillis()
                "${fmt.format(Date(now))} - ${fmt.format(Date(now + safeSec * 1000L))}"
            }
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_MANUAL
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SECONDS, safeSec)
                putExtra(EXTRA_RANGE, rangeStr)
                putExtra(EXTRA_ID, taskId ?: "manual_${System.currentTimeMillis()}")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                this.action = action
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var engineJob: Job? = null
    private var calendarObserver: ContentObserver? = null

    private var cachedQueue: List<QueuedTask> = emptyList()
    private var forceReloadCalendar: Boolean = true

    // 手动临时专注状态（仅用户主动点“新建任务”或提前开始某个非当前时刻任务时生效）
    private var manualMode: Boolean = false
    private var manualPaused: Boolean = false
    private var manualId: String = ""
    private var manualTitle: String = ""
    private var manualRange: String = ""
    private var manualTotalSec: Int = 0
    private var manualRemainSec: Int = 0
    private var manualEndElapsed: Long = 0L
    private var manualEndEpochMs: Long = 0L

    private var lastNotifTitle: String = ""
    private var lastNotifText: String = ""
    private var lastRunningTaskId: String = ""
    private var hasInitializedTick: Boolean = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        registerCalendarObservers()
    }

    private fun registerCalendarObservers() {
        calendarObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                forceReloadCalendar = true
            }
        }
        try {
            contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI,
                true,
                calendarObserver!!
            )
            contentResolver.registerContentObserver(
                CalendarContract.Instances.CONTENT_URI,
                true,
                calendarObserver!!
            )
        } catch (_: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_AUTO_PILOT -> {
                forceReloadCalendar = true
                CalendarHelper.requestSystemSync(applicationContext)
                startForeground(NOTIF_ID, buildNotification("专注实时托管中", "正在读取今日谷歌日历..."))
                ensureEngineRunning()
            }
            ACTION_REFRESH_CALENDAR -> {
                forceReloadCalendar = true
                CalendarHelper.requestSystemSync(applicationContext)
                ensureEngineRunning()
            }
            ACTION_START_MANUAL -> {
                manualMode = true
                manualPaused = false
                manualId = intent.getStringExtra(EXTRA_ID) ?: "manual_${System.currentTimeMillis()}"
                manualTitle = intent.getStringExtra(EXTRA_TITLE) ?: "专注任务"
                manualRange = intent.getStringExtra(EXTRA_RANGE) ?: ""
                manualTotalSec = intent.getIntExtra(EXTRA_SECONDS, 60).coerceAtLeast(1)
                manualRemainSec = manualTotalSec
                val nowEpochSecFloor = (System.currentTimeMillis() / 1000L) * 1000L
                manualEndEpochMs = nowEpochSecFloor + manualTotalSec * 1000L
                manualEndElapsed = SystemClock.elapsedRealtime() + (manualEndEpochMs - System.currentTimeMillis()).coerceAtLeast(1000L)
                startForeground(NOTIF_ID, buildNotification(manualTitle, "$manualRange · 剩余 ${formatSec(manualRemainSec)}"))
                ensureEngineRunning()
            }
            ACTION_PAUSE_MANUAL -> {
                if (manualMode) {
                    manualPaused = true
                }
            }
            ACTION_RESUME_MANUAL -> {
                if (manualMode && manualPaused && manualRemainSec > 0) {
                    manualPaused = false
                    val nowEpochSecFloor = (System.currentTimeMillis() / 1000L) * 1000L
                    manualEndEpochMs = nowEpochSecFloor + manualRemainSec * 1000L
                    manualEndElapsed = SystemClock.elapsedRealtime() + (manualEndEpochMs - System.currentTimeMillis()).coerceAtLeast(1000L)
                }
            }
            ACTION_RETURN_AUTO -> {
                manualMode = false
                manualPaused = false
                forceReloadCalendar = true
            }
            else -> {
                startForeground(NOTIF_ID, buildNotification("专注实时托管中", "正在读取今日谷歌日历..."))
                ensureEngineRunning()
            }
        }
        return START_STICKY
    }

    private fun ensureEngineRunning() {
        if (engineJob?.isActive == true) return
        engineJob = scope.launch {
            var tick = 0L
            while (true) {
                try {
                    // 每 2 秒自动重读一次本地日历数据库，或收到 ContentObserver 变更立即重读
                    if (forceReloadCalendar || tick % 2L == 0L) {
                        forceReloadCalendar = false
                        val freshEvents = withContext(Dispatchers.IO) {
                            CalendarHelper.loadTodayEvents(applicationContext)
                        }
                        TimerRepository.updateEvents(freshEvents)
                        cachedQueue = CalendarHelper.toQueuedTasks(freshEvents)
                    }

                    // 每 45 秒主动请求一次系统谷歌日历同步（避免 10 秒高频触发 Google 5 分钟退避限流）
                    if (tick % 45L == 0L) {
                        withContext(Dispatchers.IO) {
                            CalendarHelper.requestSystemSync(applicationContext)
                        }
                    }

                    val now = System.currentTimeMillis()
                    val runningId = evaluateTick(now)
                    handleTaskTransitionVibration(runningId)
                } catch (_: Exception) {
                }

                tick++
                val alignWaitMs = (1000L - (System.currentTimeMillis() % 1000L)).coerceIn(20L, 1000L)
                delay(alignWaitMs)
            }
        }
    }

    private fun handleTaskTransitionVibration(currentRunningId: String) {
        if (!hasInitializedTick) {
            hasInitializedTick = true
            lastRunningTaskId = currentRunningId
            return
        }
        if (currentRunningId == lastRunningTaskId) return

        val prevEnded = lastRunningTaskId.isNotEmpty()
        val nextStarted = currentRunningId.isNotEmpty()
        lastRunningTaskId = currentRunningId

        if (prevEnded && nextStarted) {
            VibrationHelper.triggerTaskEvent(applicationContext, isFinish = true)
            val waitMs = VibrationHelper.estimateTotalDurationMs(applicationContext) + 450L
            scope.launch {
                delay(waitMs)
                VibrationHelper.triggerTaskEvent(applicationContext, isFinish = false)
            }
        } else if (prevEnded) {
            VibrationHelper.triggerTaskEvent(applicationContext, isFinish = true)
        } else if (nextStarted) {
            VibrationHelper.triggerTaskEvent(applicationContext, isFinish = false)
        }
    }

    private fun evaluateTick(now: Long): String {
        if (manualMode) {
            if (!manualPaused) {
                val leftMs = manualEndElapsed - SystemClock.elapsedRealtime()
                manualRemainSec = ((leftMs + 999L) / 1000L).toInt().coerceAtLeast(0)
            }
            val overtimeEnabled = getSharedPreferences("focus_flow_prefs", MODE_PRIVATE)
                .getBoolean("set_overtime_on", true)
            if (manualRemainSec <= 0 && !overtimeEnabled) {
                manualMode = false
                manualPaused = false
            } else if (manualRemainSec <= 0 && overtimeEnabled) {
                val overSec = if (!manualPaused) {
                    ((SystemClock.elapsedRealtime() - manualEndElapsed) / 1000L).toInt().coerceAtLeast(1)
                } else {
                    1
                }
                val matchedIdx = cachedQueue.indexOfFirst { it.id == manualId }
                TimerRepository.updateState(
                    TimerState(
                        isManualMode = true,
                        isAutoPilotOn = true,
                        taskId = manualId,
                        taskTitle = manualTitle,
                        timeRange = manualRange,
                        totalSeconds = manualTotalSec,
                        remainingSeconds = 0,
                        isRunning = !manualPaused,
                        isWaitingUpcoming = false,
                        secondsUntilUpcoming = 0,
                        queue = cachedQueue,
                        currentIndex = matchedIdx,
                        isOvertime = true,
                        overtimeSeconds = overSec,
                        targetEndEpochMs = manualEndEpochMs
                    )
                )
                updateNotificationIfChanged(manualTitle, "已超额专注 +${formatSec(overSec)}")
                return if (!manualPaused) manualId else ""
            } else {
                val matchedIdx = cachedQueue.indexOfFirst { it.id == manualId }
                TimerRepository.updateState(
                    TimerState(
                        isManualMode = true,
                        isAutoPilotOn = true,
                        taskId = manualId,
                        taskTitle = manualTitle,
                        timeRange = manualRange,
                        totalSeconds = manualTotalSec,
                        remainingSeconds = manualRemainSec,
                        isRunning = !manualPaused,
                        isWaitingUpcoming = false,
                        secondsUntilUpcoming = 0,
                        queue = cachedQueue,
                        currentIndex = matchedIdx,
                        targetEndEpochMs = manualEndEpochMs
                    )
                )
                val status = if (manualPaused) "已暂停 · ${formatSec(manualRemainSec)}" else "剩余 ${formatSec(manualRemainSec)}"
                updateNotificationIfChanged(manualTitle, if (manualRange.isNotBlank()) "$manualRange · $status" else status)
                return if (!manualPaused) manualId else ""
            }
        }

        // 实时日历托管模式：现在是几点，就自动执行几点的任务（重叠时优先最近开始的短日程）
        val activeIdx = cachedQueue.indexOfLast { now >= it.startMillis && now < it.endMillis }
        if (activeIdx in cachedQueue.indices) {
            val active = cachedQueue[activeIdx]
            val totalSec = ((active.endMillis - active.startMillis) / 1000L).toInt().coerceAtLeast(1)
            val remainSec = ((active.endMillis - now + 999L) / 1000L).toInt().coerceIn(1, totalSec)

            TimerRepository.updateState(
                TimerState(
                    isManualMode = false,
                    isAutoPilotOn = true,
                    taskId = active.id,
                    taskTitle = active.title,
                    timeRange = active.timeRange,
                    totalSeconds = totalSec,
                    remainingSeconds = remainSec,
                    isRunning = true,
                    isWaitingUpcoming = false,
                    secondsUntilUpcoming = 0,
                    queue = cachedQueue,
                    currentIndex = activeIdx,
                    targetEndEpochMs = active.endMillis
                )
            )
            updateNotificationIfChanged(
                active.title,
                "${active.timeRange} · 剩余 ${formatSec(remainSec)}"
            )
            return active.id
        }

        // 当前时刻没有进行中的日程：自动查找下一个即将开始的日程并提前准备好
        val upcomingIdx = cachedQueue.indexOfFirst { it.startMillis > now }
        if (upcomingIdx in cachedQueue.indices) {
            val next = cachedQueue[upcomingIdx]
            val waitSec = ((next.startMillis - now + 999L) / 1000L).toInt().coerceAtLeast(1)
            TimerRepository.updateState(
                TimerState(
                    isManualMode = false,
                    isAutoPilotOn = true,
                    taskId = next.id,
                    taskTitle = next.title,
                    timeRange = next.timeRange,
                    totalSeconds = next.durationSeconds,
                    remainingSeconds = next.durationSeconds,
                    isRunning = false,
                    isWaitingUpcoming = true,
                    secondsUntilUpcoming = waitSec,
                    queue = cachedQueue,
                    currentIndex = upcomingIdx,
                    upcomingStartEpochMs = next.startMillis
                )
            )
            updateNotificationIfChanged(
                "即将开始：${next.title}",
                "${next.timeRange} · 还有 ${formatSec(waitSec)}"
            )
        } else {
            // 今日暂无后续任务，回归默认状态
            TimerRepository.updateState(
                TimerState(
                    isManualMode = false,
                    isAutoPilotOn = true,
                    taskId = "",
                    taskTitle = "",
                    timeRange = "",
                    totalSeconds = 0,
                    remainingSeconds = 0,
                    isRunning = false,
                    isWaitingUpcoming = false,
                    secondsUntilUpcoming = 0,
                    queue = cachedQueue,
                    currentIndex = -1
                )
            )
            updateNotificationIfChanged("专注实时监听中", "当前无日程，谷歌日历新增后将自动执行")
        }
        return ""
    }

    private fun formatSec(sec: Int): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", m, s)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "专注实时托管",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotificationIfChanged(title: String, text: String) {
        if (title == lastNotifTitle && text == lastNotifText) return
        lastNotifTitle = title
        lastNotifText = text
        val nm = (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        nm.notify(NOTIF_ID, buildNotification(title, text))
    }

    override fun onDestroy() {
        engineJob?.cancel()
        scope.cancel()
        calendarObserver?.let { contentResolver.unregisterContentObserver(it) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
