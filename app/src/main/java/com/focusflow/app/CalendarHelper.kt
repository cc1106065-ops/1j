package com.focusflow.app

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.os.Bundle
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object CalendarHelper {

    fun requestSystemSync() {
        try {
            val extras = Bundle().apply {
                putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
            }
            ContentResolver.requestSync(null, CalendarContract.AUTHORITY, extras)
        } catch (_: Exception) {
        }
    }

    fun loadTodayEvents(context: Context): List<CalendarTask> {
        val result = mutableListOf<CalendarTask>()
        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startCal.timeInMillis)
        ContentUris.appendId(builder, endCal.timeInMillis)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.DISPLAY_COLOR
        )

        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC, ${CalendarContract.Instances.END} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val idxCalName = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                val idxColor = cursor.getColumnIndex(CalendarContract.Instances.DISPLAY_COLOR)

                while (cursor.moveToNext()) {
                    val allDay = if (idxAllDay >= 0) cursor.getInt(idxAllDay) == 1 else false
                    if (allDay) continue
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle) ?: "未命名日程" else "未命名日程"
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else begin + 1800_000L
                    if (end <= begin) continue
                    val id = if (idxId >= 0) "${cursor.getLong(idxId)}_$begin" else "$begin"
                    val calName = if (idxCalName >= 0) cursor.getString(idxCalName) ?: "日历" else "日历"
                    val color = if (idxColor >= 0) cursor.getInt(idxColor) else 0xFF9B8AFB.toInt()
                    result.add(CalendarTask(id, title, begin, end, calName, color))
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    fun toQueuedTasks(events: List<CalendarTask>): List<QueuedTask> {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return events.map { ev ->
            val range = "${fmt.format(Date(ev.startMillis))} - ${fmt.format(Date(ev.endMillis))}"
            val sec = ((ev.endMillis - ev.startMillis) / 1000L).toInt().coerceAtLeast(1)
            QueuedTask(
                id = ev.id,
                title = ev.title,
                timeRange = range,
                startMillis = ev.startMillis,
                endMillis = ev.endMillis,
                durationSeconds = sec,
                accentColor = ev.color
            )
        }
    }
}
