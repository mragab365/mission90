package com.mission90.tracker.water

import java.time.LocalDateTime

/** Pure time maths for water reminders (no Android code, so it is unit-tested). */
object WaterTime {
    /** start == end means "all day". Window can cross midnight (e.g. 22:00 -> 02:00). */
    fun inWindow(minuteOfDay: Int, start: Int, end: Int): Boolean = when {
        start == end -> true
        start < end -> minuteOfDay in start until end
        else -> minuteOfDay >= start || minuteOfDay < end
    }

    fun next(now: LocalDateTime, intervalMin: Int, start: Int, end: Int): LocalDateTime {
        val t = now.withSecond(0).withNano(0).plusMinutes(intervalMin.toLong())
        if (inWindow(t.hour * 60 + t.minute, start, end)) return t
        var s = t.toLocalDate().atTime(start / 60, start % 60)
        if (!s.isAfter(t)) s = s.plusDays(1)
        return s
    }
}
