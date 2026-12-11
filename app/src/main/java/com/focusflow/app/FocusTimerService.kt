package com.focusflow.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimerRepository {
    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    internal fun update(state: TimerState) {
        _state.value = state
    }

    internal fun setPendingQueue(queue: List<QueuedTask>, startIndex: Int) {
        val cur = _state.value
        val safeIndex = startIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        val target = queue.getOrNull(safeIndex) ?: return
        _state.value = cur.copy(
            taskId = target.id,
            taskTitle = target.title,
            timeRange = target.timeRange,
            totalSeconds = target.durationSeconds.coerceAtLeast(1),
            remainingSeconds = target.durationSeconds.coerceAtLeast(1),
            isRunning = true,
            isFinished = false,
            queue = queue,
            currentIndex = safeIndex
        )
    }

    fun setAutoAdvance(enabled: Boolean) {
        _state.value = _state.value.copy(autoAdvance = enabled)
    }
}

class FocusTimerService : Service() {

    companion object {
        const val ACTION_START_QUEUE = "com.focusflow.START_QUEUE"
        const val ACTION_PAUSE = "com.focusflow.PAUSE"
        const val ACTION_RESUME = "com.focusflow.RESUME"
        const val ACTION_NEXT = "com.focusflow.NEXT"
        const val ACTION_STOP = "com.focusflow.STOP"
        private const val CHANNEL_ID = "focus_timer_channel"
        private const val NOTIF_ID = 1001

        fun startQueue(context: Context, queue: List<QueuedTask>, startIndex: Int) {
            if (queue.isEmpty()) return
            TimerRepository.setPendingQueue(queue, startIndex)
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_QUEUE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startFocus(context: Context, title: String, seconds: Int, timeRange: String? = null) {
            val safeSec = seconds.coerceAtLeast(1)
            val rangeStr = timeRange ?: run {
                val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                val now = System.currentTimeMillis()
                "${fmt.format(Date(now))} - ${fmt.format(Date(now + safeSec * 1000L))}"
            }
            val single = QueuedTask(
                id = "manual_${System.currentTimeMillis()}",
                title = title,
                timeRange = rangeStr,
                durationSeconds = safeSec
            )
            startQueue(context, listOf(single), 0)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickJob: Job? = null
    private var endElapsedRealtime: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_QUEUE -> {
                val cur = TimerRepository.state.value
                if (cur.totalSeconds > 0) {
                    endElapsedRealtime = SystemClock.elapsedRealtime() + cur.remainingSeconds * 1000L
                    startForeground(
                        NOTIF_ID,
                        buildNotification(cur.taskTitle, cur.timeRange, cur.remainingSeconds, true)
                    )
                    startTickLoop()
                }
            }
            ACTION_PAUSE -> {
                tickJob?.cancel()
                val cur = TimerRepository.state.value
                TimerRepository.update(cur.copy(isRunning = false))
                updateNotification(cur.taskTitle, cur.timeRange, cur.remainingSeconds, false)
            }
            ACTION_RESUME -> {
                val cur = TimerRepository.state.value
                if (cur.remainingSeconds > 0) {
                    TimerRepository.update(cur.copy(isRunning = true, isFinished = false))
                    endElapsedRealtime = SystemClock.elapsedRealtime() + cur.remainingSeconds * 1000L
                    startForeground(
                        NOTIF_ID,
                        buildNotification(cur.taskTitle, cur.timeRange, cur.remainingSeconds, true)
                    )
                    startTickLoop()
                }
            }
            ACTION_NEXT -> {
                val cur = TimerRepository.state.value
                val nextIdx = cur.currentIndex + 1
                if (nextIdx in cur.queue.indices) {
                    val next = cur.queue[nextIdx]
                    val sec = next.durationSeconds.coerceAtLeast(1)
                    TimerRepository.update(
                        cur.copy(
                            taskId = next.id,
                            taskTitle = next.title,
                            timeRange = next.timeRange,
                            totalSeconds = sec,
                            remainingSeconds = sec,
                            isRunning = true,
                            isFinished = false,
                            currentIndex = nextIdx
                        )
                    )
                    endElapsedRealtime = SystemClock.elapsedRealtime() + sec * 1000L
                    startForeground(
                        NOTIF_ID,
                        buildNotification(next.title, next.timeRange, sec, true)
                    )
                    startTickLoop()
                }
            }
            ACTION_STOP -> {
                tickJob?.cancel()
                val autoAdv = TimerRepository.state.value.autoAdvance
                TimerRepository.update(TimerState(autoAdvance = autoAdv))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (true) {
                val leftMs = endElapsedRealtime - SystemClock.elapsedRealtime()
                val leftSec = ((leftMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                val cur = TimerRepository.state.value
                if (leftSec <= 0) {
                    triggerFinishVibration()
                    val nextIdx = cur.currentIndex + 1
                    if (cur.autoAdvance && nextIdx in cur.queue.indices) {
                        val next = cur.queue[nextIdx]
                        val sec = next.durationSeconds.coerceAtLeast(1)
                        TimerRepository.update(
                            cur.copy(
                                taskId = next.id,
                                taskTitle = next.title,
                                timeRange = next.timeRange,
                                totalSeconds = sec,
                                remainingSeconds = sec,
                                isRunning = true,
                                isFinished = false,
                                currentIndex = nextIdx
                            )
                        )
                        endElapsedRealtime = SystemClock.elapsedRealtime() + sec * 1000L
                        updateNotification(next.title, next.timeRange, sec, true)
                    } else {
                        TimerRepository.update(
                            cur.copy(remainingSeconds = 0, isRunning = false, isFinished = true)
                        )
                        updateNotification("${cur.taskTitle} · 已完成", cur.timeRange, 0, false)
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                        break
                    }
                } else {
                    if (leftSec != cur.remainingSeconds) {
                        TimerRepository.update(cur.copy(remainingSeconds = leftSec))
                        updateNotification(cur.taskTitle, cur.timeRange, leftSec, true)
                    }
                }
                delay(250L)
            }
        }
    }

    private fun triggerFinishVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 350, 180, 350), -1)
            )
        } catch (_: Exception) {
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "专注倒计时",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        title: String,
        timeRange: String,
        seconds: Int,
        running: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val mm = seconds / 60
        val ss = seconds % 60
        val timeText = String.format(Locale.getDefault(), "%02d:%02d", mm, ss)
        val rangePrefix = if (timeRange.isNotBlank()) "$timeRange · " else ""
        val statusText = when {
            running -> "${rangePrefix}剩余 $timeText"
            seconds == 0 -> "${rangePrefix}专注已完成"
            else -> "${rangePrefix}已暂停 · $timeText"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title.ifBlank { "专注中" })
            .setContentText(statusText)
            .setOngoing(running)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(
        title: String,
        timeRange: String,
        seconds: Int,
        running: Boolean
    ) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(title, timeRange, seconds, running))
    }

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
