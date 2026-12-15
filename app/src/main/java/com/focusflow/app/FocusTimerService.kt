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
import java.util.TimeZone
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.content.ContentValues
import android.content.ContentUris
import android.Manifest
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

    private val _finishPrompt = MutableStateFlow<FinishExtendPrompt?>(null)
    val finishPrompt: StateFlow<FinishExtendPrompt?> = _finishPrompt.asStateFlow()

    internal fun updateState(state: TimerState) {
        _state.value = state
    }

    internal fun updateEvents(events: List<CalendarTask>) {
        _events.value = events
    }

    internal fun emitFinishPrompt(prompt: FinishExtendPrompt) {
        _finishPrompt.value = prompt
    }

    fun dismissFinishPrompt() {
        _finishPrompt.value = null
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
        const val ACTION_CANCEL_REWARD_PLAN = "com.focusflow.CANCEL_REWARD_PLAN"
        const val ACTION_EXTEND_10_MIN = "com.focusflow.EXTEND_10_MIN"
        const val ACTION_DELAY_TASK = "com.focusflow.DELAY_TASK"
        const val ACTION_START_POMODORO = "com.focusflow.START_POMODORO"
        const val ACTION_SKIP_POMODORO_BREAK = "com.focusflow.SKIP_POMODORO_BREAK"

        const val EXTRA_TITLE = "title"
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_RANGE = "range"
        const val EXTRA_ID = "id"
        const val EXTRA_WORK_MIN = "work_min"
        const val EXTRA_BREAK_MIN = "break_min"
        const val EXTRA_ROUNDS = "rounds"
        const val EXTRA_EXTEND_MIN = "extend_min"
        const val EXTRA_AUTO_FINISH = "auto_finish"
        const val EXTRA_REWARD_RECORD_ID = "reward_record_id"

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

        fun cancelRewardPlan(context: Context) {
            sendAction(context, ACTION_CANCEL_REWARD_PLAN)
        }

        fun startManualFocus(
            context: Context,
            title: String,
            seconds: Int,
            timeRange: String? = null,
            taskId: String? = null,
            autoFinishNoOvertime: Boolean = false,
            rewardRecordId: String? = null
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
                putExtra(EXTRA_AUTO_FINISH, autoFinishNoOvertime)
                if (!rewardRecordId.isNullOrBlank()) putExtra(EXTRA_REWARD_RECORD_ID, rewardRecordId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startPomodoro(
            context: Context,
            title: String,
            workMinutes: Int,
            breakMinutes: Int,
            totalRounds: Int
        ) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_POMODORO
                putExtra(EXTRA_TITLE, title.ifBlank { "深度番茄专注" })
                putExtra(EXTRA_WORK_MIN, workMinutes.coerceIn(5, 180))
                putExtra(EXTRA_BREAK_MIN, breakMinutes.coerceIn(1, 60))
                putExtra(EXTRA_ROUNDS, totalRounds.coerceIn(0, 20))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun extendMinutes(context: Context, title: String, taskId: String, minutes: Int = 10) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_EXTEND_10_MIN
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ID, taskId)
                putExtra(EXTRA_EXTEND_MIN, minutes.coerceIn(1, 120))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun delayTask(context: Context, taskId: String, minutes: Int = 5) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_DELAY_TASK
                putExtra(EXTRA_ID, taskId)
                putExtra(EXTRA_EXTEND_MIN, minutes.coerceIn(1, 120))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun skipPomodoroBreak(context: Context) {
            sendAction(context, ACTION_SKIP_POMODORO_BREAK)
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

    private var rawCachedEvents: List<CalendarTask> = emptyList()
    private var lastShiftedEvents: List<CalendarTask> = emptyList()
    private var cachedQueue: List<QueuedTask> = emptyList()
    private var forceReloadCalendar: Boolean = true

    // 当日「连续任务顺延」偏移表（仅顺延相邻 <= 5 分钟的连续日程，绝不影响下午等隔段日程；跨天自动清零）
    private var shiftDateKey: String = ""
    private val eventShiftMsMap: MutableMap<String, Long> = mutableMapOf()
    private var manualIsCalendarExtend: Boolean = false
    private var manualAutoFinishNoOvertime: Boolean = false
    private var manualRewardRecordId: String? = null
    private var manualCalendarEventId: Long = -1L

    // 手动临时专注 / 番茄循环状态
    private var manualMode: Boolean = false
    private var manualPaused: Boolean = false
    private var manualId: String = ""
    private var manualTitle: String = ""
    private var manualRange: String = ""
    private var manualTotalSec: Int = 0
    private var manualRemainSec: Int = 0
    private var manualOvertimeSec: Int = 0
    private var manualEndElapsed: Long = 0L
    private var manualEndEpochMs: Long = 0L
    private var manualFinishedPrompted: Boolean = false

    // 番茄自动循环状态（完全独立，绝不干扰谷歌日历）
    private var pomodoroActive: Boolean = false
    private var pomodoroIsBreak: Boolean = false
    private var pomodoroRound: Int = 0
    private var pomodoroTotalRounds: Int = 4
    private var pomodoroWorkMin: Int = 45
    private var pomodoroBreakMin: Int = 10
    private var pomodoroBaseTitle: String = "深度番茄专注"

    // 用于精确捕捉「日历日程自然到期」弹出续杯小条
    private var lastActiveCalId: String = ""
    private var lastActiveCalTitle: String = ""
    private var lastActiveCalEndMs: Long = 0L
    private var lastPromptedCalId: String = ""

    private var lastNotifTitle: String = ""
    private var lastNotifText: String = ""
    private var lastRunningTaskId: String = ""
    private var hasInitializedTick: Boolean = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        loadTodayShifts()
        registerCalendarObservers()
        restoreActiveRewardPlanIfAny()
    }

    private fun tryInsertCalendarEvent(title: String, startMs: Long, endMs: Long): Long {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return -1L
        }
        return try {
            var targetCalId = -1L
            val proj = arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.IS_PRIMARY,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
            )
            contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.getLong(0)
                    val isPrimary = cur.getInt(1) == 1
                    val access = cur.getInt(2)
                    if (access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                        if (targetCalId == -1L || isPrimary) {
                            targetCalId = id
                            if (isPrimary) break
                        }
                    }
                }
            }
            if (targetCalId <= 0L) return -1L
            val cv = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, targetCalId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, "专注奖励自由时长兑换计划")
                put(CalendarContract.Events.DTSTART, startMs)
                put(CalendarContract.Events.DTEND, endMs)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }
            val uri = contentResolver.insert(CalendarContract.Events.CONTENT_URI, cv)
            uri?.lastPathSegment?.toLongOrNull() ?: -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun tryDeleteCalendarEvent(eventId: Long) {
        if (eventId <= 0L) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            contentResolver.delete(uri, null, null)
        } catch (_: Throwable) {
        }
    }

    private fun saveActiveRewardPlan(
        title: String,
        range: String,
        totalSec: Int,
        endEpochMs: Long,
        recordId: String,
        calEventId: Long
    ) {
        getSharedPreferences("focus_flow_active_plan", MODE_PRIVATE).edit()
            .putString("title", title)
            .putString("range", range)
            .putInt("total_sec", totalSec)
            .putLong("end_epoch_ms", endEpochMs)
            .putString("record_id", recordId)
            .putLong("cal_event_id", calEventId)
            .apply()
    }

    private fun clearActiveRewardPlan(deleteCalendarEvent: Boolean) {
        val prefs = getSharedPreferences("focus_flow_active_plan", MODE_PRIVATE)
        val savedCalId = prefs.getLong("cal_event_id", -1L)
        val targetCalId = if (manualCalendarEventId > 0L) manualCalendarEventId else savedCalId
        if (deleteCalendarEvent && targetCalId > 0L) {
            tryDeleteCalendarEvent(targetCalId)
        }
        manualRewardRecordId = null
        manualCalendarEventId = -1L
        prefs.edit().clear().apply()
    }

    private fun restoreActiveRewardPlanIfAny() {
        val prefs = getSharedPreferences("focus_flow_active_plan", MODE_PRIVATE)
        val endMs = prefs.getLong("end_epoch_ms", 0L)
        val recordId = prefs.getString("record_id", null)
        if (endMs <= 0L || recordId.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        val remainSec = ((endMs - now) / 1000L).toInt()
        if (remainSec <= 0) {
            prefs.edit().clear().apply()
            return
        }
        manualMode = true
        manualPaused = false
        manualFinishedPrompted = false
        manualIsCalendarExtend = false
        manualAutoFinishNoOvertime = true
        manualRewardRecordId = recordId
        manualCalendarEventId = prefs.getLong("cal_event_id", -1L)
        manualId = "reward_$recordId"
        manualTitle = prefs.getString("title", "自由看书") ?: "自由看书"
        manualRange = prefs.getString("range", "") ?: ""
        manualTotalSec = prefs.getInt("total_sec", remainSec).coerceAtLeast(remainSec)
        manualRemainSec = remainSec
        manualOvertimeSec = 0
        manualEndEpochMs = endMs
        manualEndElapsed = SystemClock.elapsedRealtime() + remainSec * 1000L
    }

    private fun currentDayKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    private fun loadTodayShifts() {
        val today = currentDayKey()
        val prefs = getSharedPreferences("focus_flow_schedule_shifts", MODE_PRIVATE)
        val savedDay = prefs.getString("date_key", "") ?: ""
        eventShiftMsMap.clear()
        shiftDateKey = today
        if (savedDay != today) {
            prefs.edit().clear().putString("date_key", today).apply()
            return
        }
        val raw = prefs.getString("shifts", "") ?: ""
        if (raw.isNotBlank()) {
            raw.split(";").forEach { entry ->
                val idx = entry.lastIndexOf('=')
                if (idx > 0) {
                    val id = entry.substring(0, idx)
                    val ms = entry.substring(idx + 1).toLongOrNull() ?: 0L
                    if (id.isNotBlank() && ms > 0L) {
                        eventShiftMsMap[id] = ms
                    }
                }
            }
        }
    }

    private fun saveTodayShifts() {
        val today = currentDayKey()
        if (shiftDateKey != today) {
            shiftDateKey = today
            eventShiftMsMap.clear()
        }
        val serialized = eventShiftMsMap.entries
            .filter { it.value > 0L }
            .joinToString(";") { "${it.key}=${it.value}" }
        getSharedPreferences("focus_flow_schedule_shifts", MODE_PRIVATE)
            .edit()
            .putString("date_key", today)
            .putString("shifts", serialized)
            .apply()
    }

    private fun applyTodayShifts(rawEvents: List<CalendarTask>): List<CalendarTask> {
        val today = currentDayKey()
        if (shiftDateKey != today) {
            shiftDateKey = today
            eventShiftMsMap.clear()
            saveTodayShifts()
        }
        if (eventShiftMsMap.isEmpty()) return rawEvents
        return rawEvents.map { ev ->
            val shiftMs = eventShiftMsMap[ev.id] ?: 0L
            if (shiftMs > 0L) {
                ev.copy(
                    startMillis = ev.startMillis + shiftMs,
                    endMillis = ev.endMillis + shiftMs
                )
            } else {
                ev
            }
        }.sortedBy { it.startMillis }
    }

    /**
     * 延迟当前任务时，仅把紧接着的「连续任务」（相邻空档 <= 5 分钟）依次顺延 extendMin 分钟；
     * 一旦遇到超过 5 分钟的空档（例如上午结束到下午开始），立即停止顺延，完全不影响下午等后续独立时段日程。
     */
    private fun rippleShiftContiguousTasks(sourceTaskId: String?, extendMin: Int, nowMs: Long): Int {
        val today = currentDayKey()
        if (shiftDateKey != today) {
            shiftDateKey = today
            eventShiftMsMap.clear()
        }
        val extendMs = extendMin * 60_000L
        val contiguousGapMs = 5 * 60_000L
        val currentList = lastShiftedEvents.sortedBy { it.startMillis }
        if (currentList.isEmpty()) return 0

        val sourceEv = if (!sourceTaskId.isNullOrBlank()) currentList.firstOrNull { it.id == sourceTaskId } else null
        var chainEndMs = if (sourceEv != null) maxOf(sourceEv.endMillis, nowMs) else nowMs
        var shiftedCount = 0

        for (ev in currentList) {
            if (ev.id == sourceTaskId) continue
            if (ev.endMillis <= nowMs) continue
            // 仅顺延衔接在当前连续块内（间隔 <= 5 分钟）的后续任务
            if (ev.startMillis <= chainEndMs + contiguousGapMs) {
                val prevShift = eventShiftMsMap[ev.id] ?: 0L
                eventShiftMsMap[ev.id] = prevShift + extendMs
                chainEndMs = maxOf(chainEndMs, ev.endMillis)
                shiftedCount++
            } else {
                // 遇到非连续大空档（如午休/下午日程），立即终止顺延
                break
            }
        }

        if (shiftedCount > 0) {
            saveTodayShifts()
            val updated = applyTodayShifts(rawCachedEvents)
            lastShiftedEvents = updated
            TimerRepository.updateEvents(updated)
            cachedQueue = CalendarHelper.toQueuedTasks(updated)
        }
        return shiftedCount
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

    private fun setManualCountdownAligned(durationSec: Int) {
        val safeSec = durationSec.coerceAtLeast(1)
        val nowMs = System.currentTimeMillis()
        val nowEpochSecFloor = (nowMs / 1000L) * 1000L
        manualTotalSec = safeSec
        manualRemainSec = safeSec
        manualOvertimeSec = 0
        manualEndEpochMs = nowEpochSecFloor + safeSec * 1000L
        manualEndElapsed = SystemClock.elapsedRealtime() + (manualEndEpochMs - nowMs).coerceAtLeast(1000L)
    }

    private fun buildPomodoroRangeLabel(): String {
        val roundPart = if (pomodoroTotalRounds > 0) {
            "番茄第 $pomodoroRound/$pomodoroTotalRounds 轮"
        } else {
            "番茄第 $pomodoroRound 轮"
        }
        return if (pomodoroIsBreak) {
            "第 $pomodoroRound 轮已完成 · 休息 ${pomodoroBreakMin} 分钟"
        } else {
            "$roundPart · 专注 ${pomodoroWorkMin} 分钟"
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
                TimerRepository.dismissFinishPrompt()
                pomodoroActive = false
                pomodoroIsBreak = false
                pomodoroRound = 0
                manualMode = true
                manualPaused = false
                manualFinishedPrompted = false
                manualIsCalendarExtend = false
                manualAutoFinishNoOvertime = intent.getBooleanExtra(EXTRA_AUTO_FINISH, false)
                manualId = intent.getStringExtra(EXTRA_ID) ?: "manual_${System.currentTimeMillis()}"
                manualTitle = intent.getStringExtra(EXTRA_TITLE) ?: "专注任务"
                manualRange = intent.getStringExtra(EXTRA_RANGE) ?: ""
                val sec = intent.getIntExtra(EXTRA_SECONDS, 60).coerceAtLeast(1)
                val rewardRecId = intent.getStringExtra(EXTRA_REWARD_RECORD_ID)
                clearActiveRewardPlan(deleteCalendarEvent = false)
                setManualCountdownAligned(sec)
                if (!rewardRecId.isNullOrBlank()) {
                    manualRewardRecordId = rewardRecId
                    val startMs = System.currentTimeMillis()
                    val calId = tryInsertCalendarEvent(manualTitle, startMs, manualEndEpochMs)
                    manualCalendarEventId = calId
                    saveActiveRewardPlan(
                        title = manualTitle,
                        range = manualRange,
                        totalSec = manualTotalSec,
                        endEpochMs = manualEndEpochMs,
                        recordId = rewardRecId,
                        calEventId = calId
                    )
                }
                startForeground(NOTIF_ID, buildNotification(manualTitle, "$manualRange · 剩余 ${formatSec(manualRemainSec)}"))
                ensureEngineRunning()
            }
            ACTION_START_POMODORO -> {
                TimerRepository.dismissFinishPrompt()
                pomodoroActive = true
                pomodoroIsBreak = false
                pomodoroRound = 1
                pomodoroWorkMin = intent.getIntExtra(EXTRA_WORK_MIN, 45).coerceIn(5, 180)
                pomodoroBreakMin = intent.getIntExtra(EXTRA_BREAK_MIN, 10).coerceIn(1, 60)
                pomodoroTotalRounds = intent.getIntExtra(EXTRA_ROUNDS, 4).coerceIn(0, 20)
                pomodoroBaseTitle = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "深度番茄专注"

                manualMode = true
                manualPaused = false
                manualFinishedPrompted = false
                manualId = "pomo_${System.currentTimeMillis()}_r1"
                manualTitle = pomodoroBaseTitle
                manualRange = buildPomodoroRangeLabel()
                setManualCountdownAligned(pomodoroWorkMin * 60)
                startForeground(NOTIF_ID, buildNotification(manualTitle, "$manualRange · 剩余 ${formatSec(manualRemainSec)}"))
                ensureEngineRunning()
            }
            ACTION_SKIP_POMODORO_BREAK -> {
                if (manualMode && pomodoroActive && pomodoroIsBreak) {
                    TimerRepository.dismissFinishPrompt()
                    pomodoroIsBreak = false
                    pomodoroRound += 1
                    manualPaused = false
                    manualFinishedPrompted = false
                    manualId = "pomo_${System.currentTimeMillis()}_r$pomodoroRound"
                    manualTitle = pomodoroBaseTitle
                    manualRange = buildPomodoroRangeLabel()
                    setManualCountdownAligned(pomodoroWorkMin * 60)
                    VibrationHelper.triggerTaskEvent(applicationContext, isFinish = false)
                }
            }
            ACTION_EXTEND_10_MIN -> {
                TimerRepository.dismissFinishPrompt()
                val reqTitle = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
                val reqId = intent.getStringExtra(EXTRA_ID)?.takeIf { it.isNotBlank() }
                val extendMin = intent.getIntExtra(EXTRA_EXTEND_MIN, 10).coerceIn(1, 120)
                val extendSec = extendMin * 60
                val nowMs = System.currentTimeMillis()
                val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                val rangeNow = "${fmt.format(Date(nowMs))} - ${fmt.format(Date(nowMs + extendSec * 1000L))}"

                if (manualMode && pomodoroActive && pomodoroIsBreak) {
                    pomodoroIsBreak = false
                    manualPaused = false
                    manualFinishedPrompted = false
                    manualIsCalendarExtend = false
                    manualId = reqId ?: "pomo_ext_${nowMs}_r$pomodoroRound"
                    manualTitle = pomodoroBaseTitle
                    manualRange = "第 $pomodoroRound 轮 · 延迟 ${extendMin} 分钟"
                    setManualCountdownAligned(extendSec)
                } else if (manualMode) {
                    rippleShiftContiguousTasks(reqId ?: manualId, extendMin, nowMs)
                    if (manualRemainSec <= 0) {
                        manualPaused = false
                        manualFinishedPrompted = false
                        manualRange = "$rangeNow · 延迟 ${extendMin} 分钟"
                        setManualCountdownAligned(extendSec)
                    } else {
                        manualTotalSec += extendSec
                        manualRemainSec += extendSec
                        manualEndEpochMs += extendSec * 1000L
                        manualEndElapsed += extendSec * 1000L
                        manualFinishedPrompted = false
                    }
                } else {
                    rippleShiftContiguousTasks(reqId, extendMin, nowMs)
                    pomodoroActive = false
                    pomodoroIsBreak = false
                    pomodoroRound = 0
                    manualMode = true
                    manualIsCalendarExtend = true
                    manualPaused = false
                    manualFinishedPrompted = false
                    manualId = reqId ?: "extend_$nowMs"
                    manualTitle = reqTitle ?: "专注延迟"
                    manualRange = "$rangeNow · 延迟 ${extendMin} 分钟"
                    setManualCountdownAligned(extendSec)
                }
                startForeground(NOTIF_ID, buildNotification(manualTitle, "$manualRange · 剩余 ${formatSec(manualRemainSec)}"))
                ensureEngineRunning()
            }
            ACTION_PAUSE_MANUAL -> {
                if (manualMode) {
                    manualPaused = true
                }
            }
            ACTION_RESUME_MANUAL -> {
                if (manualMode && manualPaused) {
                    manualPaused = false
                    val nowMs = System.currentTimeMillis()
                    val nowEpochSecFloor = (nowMs / 1000L) * 1000L
                    if (manualRemainSec > 0) {
                        manualEndEpochMs = nowEpochSecFloor + manualRemainSec * 1000L
                        manualEndElapsed = SystemClock.elapsedRealtime() + (manualEndEpochMs - nowMs).coerceAtLeast(1000L)
                    } else if (manualOvertimeSec > 0) {
                        manualEndEpochMs = nowEpochSecFloor - manualOvertimeSec * 1000L
                        manualEndElapsed = SystemClock.elapsedRealtime() - manualOvertimeSec * 1000L
                    }
                }
            }
            ACTION_CANCEL_REWARD_PLAN -> {
                TimerRepository.dismissFinishPrompt()
                clearActiveRewardPlan(deleteCalendarEvent = true)
                manualMode = false
                manualIsCalendarExtend = false
                manualAutoFinishNoOvertime = false
                manualPaused = false
                manualFinishedPrompted = false
                pomodoroActive = false
                pomodoroIsBreak = false
                pomodoroRound = 0
                forceReloadCalendar = true
            }
            ACTION_DELAY_TASK -> {
                val now = System.currentTimeMillis()
                val reqTaskId = intent?.getStringExtra(EXTRA_ID).orEmpty()
                val delayMin = (intent?.getIntExtra(EXTRA_EXTEND_MIN, 5) ?: 5).coerceIn(1, 120)
                val today = currentDayKey()
                if (shiftDateKey != today) {
                    shiftDateKey = today
                    eventShiftMsMap.clear()
                }
                val currentList = lastShiftedEvents.sortedBy { it.startMillis }
                val targetEv = if (reqTaskId.isNotBlank()) {
                    currentList.firstOrNull { it.id == reqTaskId }
                } else {
                    currentList.lastOrNull { now >= it.startMillis && now < it.endMillis }
                }
                if (targetEv != null) {
                    val desiredStartMs = now + delayMin * 60_000L
                    val deltaMs = (desiredStartMs - targetEv.startMillis).coerceAtLeast(delayMin * 60_000L)
                    eventShiftMsMap[targetEv.id] = (eventShiftMsMap[targetEv.id] ?: 0L) + deltaMs
                    saveTodayShifts()
                    if (lastActiveCalId == targetEv.id) {
                        lastActiveCalId = ""
                        lastActiveCalTitle = ""
                        lastActiveCalEndMs = 0L
                    }
                    TimerRepository.dismissFinishPrompt()
                    val updated = applyTodayShifts(rawCachedEvents)
                    lastShiftedEvents = updated
                    TimerRepository.updateEvents(updated)
                    cachedQueue = CalendarHelper.toQueuedTasks(updated)
                    evaluateTick(now)
                }
                forceReloadCalendar = true
            }
            ACTION_RETURN_AUTO -> {
                TimerRepository.dismissFinishPrompt()
                clearActiveRewardPlan(deleteCalendarEvent = false)
                manualMode = false
                manualIsCalendarExtend = false
                manualAutoFinishNoOvertime = false
                manualPaused = false
                manualFinishedPrompted = false
                pomodoroActive = false
                pomodoroIsBreak = false
                pomodoroRound = 0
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
                        rawCachedEvents = freshEvents
                        val shiftedEvents = applyTodayShifts(freshEvents)
                        lastShiftedEvents = shiftedEvents
                        TimerRepository.updateEvents(shiftedEvents)
                        cachedQueue = CalendarHelper.toQueuedTasks(shiftedEvents)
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

            // 1) 番茄钟自动循环分支：干活 <-> 休息 自动切换
            if (pomodoroActive) {
                if (manualRemainSec <= 0 && !manualPaused) {
                    if (!pomodoroIsBreak) {
                        // 本轮干活到点
                        VibrationHelper.triggerTaskEvent(applicationContext, isFinish = true)
                        val finishedAll = pomodoroTotalRounds > 0 && pomodoroRound >= pomodoroTotalRounds
                        if (finishedAll) {
                            TimerRepository.emitFinishPrompt(
                                FinishExtendPrompt(
                                    eventId = now,
                                    taskId = manualId,
                                    taskTitle = pomodoroBaseTitle,
                                    isFromPomodoroWork = false
                                )
                            )
                            pomodoroActive = false
                            pomodoroIsBreak = false
                            pomodoroRound = 0
                            manualMode = false
                            manualPaused = false
                            // 退出后自然走下面的日历/纯时间逻辑
                        } else {
                            // 自动切入柔和绿色休息界面，同时弹 15 秒小条允许「还没写完 +10分钟」
                            TimerRepository.emitFinishPrompt(
                                FinishExtendPrompt(
                                    eventId = now,
                                    taskId = manualId,
                                    taskTitle = pomodoroBaseTitle,
                                    isFromPomodoroWork = true
                                )
                            )
                            pomodoroIsBreak = true
                            manualId = "pomo_break_${now}_r$pomodoroRound"
                            manualTitle = "休息一下 · 喝水远眺"
                            manualRange = buildPomodoroRangeLabel()
                            setManualCountdownAligned(pomodoroBreakMin * 60)
                        }
                    } else {
                        // 休息到点，自动进入下一轮干活
                        TimerRepository.dismissFinishPrompt()
                        VibrationHelper.triggerTaskEvent(applicationContext, isFinish = false)
                        pomodoroIsBreak = false
                        pomodoroRound += 1
                        manualFinishedPrompted = false
                        manualId = "pomo_${now}_r$pomodoroRound"
                        manualTitle = pomodoroBaseTitle
                        manualRange = buildPomodoroRangeLabel()
                        setManualCountdownAligned(pomodoroWorkMin * 60)
                    }
                }

                if (pomodoroActive && manualMode) {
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
                            currentIndex = -1,
                            isOvertime = false,
                            overtimeSeconds = 0,
                            targetEndEpochMs = manualEndEpochMs,
                            isPomodoro = true,
                            isPomodoroBreak = pomodoroIsBreak,
                            pomodoroRound = pomodoroRound,
                            pomodoroTotalRounds = pomodoroTotalRounds,
                            pomodoroWorkMinutes = pomodoroWorkMin,
                            pomodoroBreakMinutes = pomodoroBreakMin
                        )
                    )
                    val phaseLabel = if (pomodoroIsBreak) "休息中" else "专注中"
                    val status = if (manualPaused) "已暂停 · ${formatSec(manualRemainSec)}" else "$phaseLabel · 剩余 ${formatSec(manualRemainSec)}"
                    updateNotificationIfChanged(manualTitle, "$manualRange · $status")
                    return if (!manualPaused) manualId else ""
                }
            }

            // 2) 普通手动专注 / 提前开始日程 / 续杯专注分支
            if (manualMode) {
                val overtimeEnabled = getSharedPreferences("focus_flow_prefs", MODE_PRIVATE)
                    .getBoolean("set_overtime_on", true)

                // 微行动（喝水/洗手/拉伸等）与娱乐自由时长倒计时：归零直接结束并回喝水/空档界面，绝不弹“+5分钟”也不进入“超额专注”
                if (manualRemainSec <= 0 && manualAutoFinishNoOvertime) {
                    VibrationHelper.triggerTaskEvent(applicationContext, isFinish = true)
                    TimerRepository.dismissFinishPrompt()
                    clearActiveRewardPlan(deleteCalendarEvent = false)
                    manualMode = false
                    manualIsCalendarExtend = false
                    manualAutoFinishNoOvertime = false
                    manualPaused = false
                    manualFinishedPrompted = false
                } else if (manualRemainSec <= 0 && !manualFinishedPrompted) {
                    manualFinishedPrompted = true
                    VibrationHelper.triggerTaskEvent(applicationContext, isFinish = true)
                    TimerRepository.emitFinishPrompt(
                        FinishExtendPrompt(
                            eventId = now,
                            taskId = manualId,
                            taskTitle = manualTitle,
                            isFromPomodoroWork = false
                        )
                    )
                }

                if (manualMode && manualRemainSec <= 0 && (manualIsCalendarExtend || !overtimeEnabled)) {
                    manualMode = false
                    manualIsCalendarExtend = false
                    manualAutoFinishNoOvertime = false
                    manualPaused = false
                    manualFinishedPrompted = false
                } else if (manualMode && manualRemainSec <= 0 && overtimeEnabled) {
                    if (!manualPaused) {
                        manualOvertimeSec = ((SystemClock.elapsedRealtime() - manualEndElapsed) / 1000L).toInt().coerceAtLeast(1)
                    }
                    val overSec = manualOvertimeSec.coerceAtLeast(1)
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
                } else if (manualMode) {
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
                            targetEndEpochMs = manualEndEpochMs,
                            activeRewardRecordId = manualRewardRecordId
                        )
                    )
                    val status = if (manualPaused) "已暂停 · ${formatSec(manualRemainSec)}" else "剩余 ${formatSec(manualRemainSec)}"
                    updateNotificationIfChanged(manualTitle, if (manualRange.isNotBlank()) "$manualRange · $status" else status)
                    return if (!manualPaused) manualId else ""
                }
            }
        }

        // 3) 实时日历托管模式：先检查上一秒正在执行的日历任务是否刚好自然到点
        if (lastActiveCalId.isNotEmpty() && now >= lastActiveCalEndMs && lastActiveCalId != lastPromptedCalId) {
            lastPromptedCalId = lastActiveCalId
            TimerRepository.emitFinishPrompt(
                FinishExtendPrompt(
                    eventId = now,
                    taskId = lastActiveCalId,
                    taskTitle = lastActiveCalTitle,
                    isFromPomodoroWork = false
                )
            )
            lastActiveCalId = ""
            lastActiveCalTitle = ""
            lastActiveCalEndMs = 0L
        }

        // 现在是几点，就自动执行几点的任务（重叠时优先最近开始的短日程）
        val activeIdx = cachedQueue.indexOfLast { now >= it.startMillis && now < it.endMillis }
        if (activeIdx in cachedQueue.indices) {
            val active = cachedQueue[activeIdx]
            lastActiveCalId = active.id
            lastActiveCalTitle = active.title
            lastActiveCalEndMs = active.endMillis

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
