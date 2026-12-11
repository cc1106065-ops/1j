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

object TimerRepository {
    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    internal fun update(state: TimerState) {
        _state.value = state
    }
}

class FocusTimerService : Service() {

    companion object {
        const val ACTION_START = "com.focusflow.START"
        const val ACTION_PAUSE = "com.focusflow.PAUSE"
        const val ACTION_RESUME = "com.focusflow.RESUME"
        const val ACTION_STOP = "com.focusflow.STOP"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SECONDS = "seconds"
        private const val CHANNEL_ID = "focus_timer_channel"
        private const val NOTIF_ID = 1001

        fun startFocus(context: Context, title: String, seconds: Int) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SECONDS, seconds)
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
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "专注任务"
                val seconds = intent.getIntExtra(EXTRA_SECONDS, 1500).coerceAtLeast(1)
                TimerRepository.update(
                    TimerState(
                        taskTitle = title,
                        totalSeconds = seconds,
                        remainingSeconds = seconds,
                        isRunning = true,
                        isFinished = false
                    )
                )
                endElapsedRealtime = SystemClock.elapsedRealtime() + seconds * 1000L
                startForeground(NOTIF_ID, buildNotification(title, seconds, true))
                startTickLoop()
            }
            ACTION_PAUSE -> {
                tickJob?.cancel()
                val cur = TimerRepository.state.value
                TimerRepository.update(cur.copy(isRunning = false))
                updateNotification(cur.taskTitle, cur.remainingSeconds, false)
            }
            ACTION_RESUME -> {
                val cur = TimerRepository.state.value
                if (cur.remainingSeconds > 0) {
                    TimerRepository.update(cur.copy(isRunning = true, isFinished = false))
                    endElapsedRealtime = SystemClock.elapsedRealtime() + cur.remainingSeconds * 1000L
                    startForeground(NOTIF_ID, buildNotification(cur.taskTitle, cur.remainingSeconds, true))
                    startTickLoop()
                }
            }
            ACTION_STOP -> {
                tickJob?.cancel()
                TimerRepository.update(TimerState())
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
                    TimerRepository.update(
                        cur.copy(remainingSeconds = 0, isRunning = false, isFinished = true)
                    )
                    triggerFinishVibration()
                    updateNotification("${cur.taskTitle} · 已完成", 0, false)
                    stopForeground(STOP_FOREGROUND_DETACH)
                    stopSelf()
                    break
                } else {
                    if (leftSec != cur.remainingSeconds) {
                        TimerRepository.update(cur.copy(remainingSeconds = leftSec))
                        updateNotification(cur.taskTitle, leftSec, true)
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
                VibrationEffect.createWaveform(longArrayOf(0, 350, 200, 350), -1)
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

    private fun buildNotification(title: String, seconds: Int, running: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val mm = seconds / 60
        val ss = seconds % 60
        val timeText = String.format("%02d:%02d", mm, ss)
        val statusText = if (running) "剩余 $timeText" else if (seconds == 0) "专注已完成" else "已暂停 · $timeText"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title.ifBlank { "专注中" })
            .setContentText(statusText)
            .setOngoing(running)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(title: String, seconds: Int, running: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(title, seconds, running))
    }

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
