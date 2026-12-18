package com.example.dutifuldailydevotional.data.content

import com.example.dutifuldailydevotional.model.Devotional
import java.time.LocalDate
import java.time.ZonedDateTime

/** Same rule as iOS (spec §5), so both platforms show the same entry on the same date. */
object DevotionalProvider {
    fun index(dayOfYear: Int, count: Int): Int = if (count > 0) maxOf(dayOfYear - 1, 0) % count else 0

    /** `entries` must be sorted by day, as `DevotionalParser` returns them. */
    fun devotional(entries: List<Devotional>, date: LocalDate): Devotional? =
        entries.getOrNull(index(date.dayOfYear, entries.size))

    /** Jan 1 of `through`'s year through `through`. */
    fun datesThisYear(through: LocalDate): List<LocalDate> =
        generateSequence(through.withDayOfYear(1)) { it.plusDays(1) }.takeWhile { !it.isAfter(through) }.toList()

    fun nextMidnightEpochMillis(now: ZonedDateTime = ZonedDateTime.now()): Long =
        now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
}
