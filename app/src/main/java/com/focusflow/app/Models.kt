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
