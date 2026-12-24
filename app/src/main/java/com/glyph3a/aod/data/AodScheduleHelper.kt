package com.glyph3a.aod.data

import java.util.Calendar

object AodScheduleHelper {
    /**
     * Returns true when [nowMs] falls inside the user's [startHour:startMinute] .. [endHour:endMinute]
     * quiet/auto-off window. Supports both same-day windows (e.g. 13:00 -> 15:00) and
     * overnight wrap-around windows (e.g. 23:00 -> 07:00).
     */
    fun isWithinQuietWindow(
        nowMs: Long,
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Boolean {
        if (!enabled) return false
        val startMins = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endMins = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        if (startMins == endMins) return false

        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        return if (startMins < endMins) {
            nowMins in startMins until endMins
        } else {
            nowMins >= startMins || nowMins < endMins
        }
    }

    fun isWithinQuietWindow(nowMs: Long, settings: AppSettings): Boolean = isWithinQuietWindow(
        nowMs = nowMs,
        enabled = settings.aodScheduleOffEnabled,
        startHour = settings.aodOffStartHour,
        startMinute = settings.aodOffStartMinute,
        endHour = settings.aodOffEndHour,
        endMinute = settings.aodOffEndMinute
    )

    fun nextOccurrenceMs(nowMs: Long, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
