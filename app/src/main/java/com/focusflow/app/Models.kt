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
    val durationSeconds: Int,
    val accentColor: Int = 0xFF9B8AFB.toInt()
)

data class TimerState(
    val taskId: String = "",
    val taskTitle: String = "",
    val timeRange: String = "",
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val autoAdvance: Boolean = true,
    val queue: List<QueuedTask> = emptyList(),
    val currentIndex: Int = -1
) {
    val progress: Float
        get() = if (totalSeconds > 0) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val nextTask: QueuedTask?
        get() = if (currentIndex >= 0 && currentIndex + 1 < queue.size) {
            queue[currentIndex + 1]
        } else {
            null
        }
}
