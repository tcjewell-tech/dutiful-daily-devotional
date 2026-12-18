package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.data.content.DevotionalProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class CurrentDateAndMidnightTest {
    private val zone = ZoneId.of("America/Los_Angeles")

    private fun midnightAfter(now: ZonedDateTime): ZonedDateTime =
        Instant.ofEpochMilli(DevotionalProvider.nextMidnightEpochMillis(now)).atZone(now.zone)

    @Test fun ordinaryDayAdvancesEvenWhenAlreadyAtMidnight() {
        val start = LocalDate.of(2026, 6, 5).atStartOfDay(zone)
        val expected = LocalDate.of(2026, 6, 6).atStartOfDay(zone)
        assertEquals(expected, midnightAfter(start))
        assertEquals(expected, midnightAfter(start.plusHours(14)))
        assertEquals(expected, midnightAfter(expected.minusNanos(1)))
    }

    @Test fun leapDayAndYearBoundary() {
        val leapDay = LocalDate.of(2028, 2, 29).atStartOfDay(zone)
        assertEquals(leapDay, midnightAfter(LocalDate.of(2028, 2, 28).atStartOfDay(zone)))
        assertEquals(LocalDate.of(2028, 3, 1).atStartOfDay(zone), midnightAfter(leapDay))
        assertEquals(
            LocalDate.of(2027, 1, 1).atStartOfDay(zone),
            midnightAfter(LocalDate.of(2026, 12, 31).atStartOfDay(zone)),
        )
    }

    @Test fun springForwardHas23Hours() {
        val start = LocalDate.of(2026, 3, 8).atStartOfDay(zone)
        assertEquals(Duration.ofHours(23), Duration.between(start, midnightAfter(start)))
    }

    @Test fun fallBackHas25HoursAndBothOccurrencesOfOneAmShareTheSameDeadline() {
        val start = LocalDate.of(2026, 11, 1).atStartOfDay(zone)
        val next = midnightAfter(start)
        assertEquals(Duration.ofHours(25), Duration.between(start, next))
        assertEquals(next, midnightAfter(start.plusHours(1)))
        assertEquals(next, midnightAfter(start.plusHours(2)))
    }

    // Simulate the observer's wake and resume times. The actual lifecycle is exercised on device.
    @Test fun currentDateAfterLateWakeAndResumeUsesTheCurrentLocalClock() {
        var now = LocalDate.of(2026, 3, 7).atTime(23, 59).atZone(zone)
        fun wake() {
            now = midnightAfter(now).plusNanos(50_000_000)
        }
        wake()
        assertEquals(LocalDate.of(2026, 3, 8), now.toLocalDate())
        wake()
        assertEquals(LocalDate.of(2026, 3, 9), now.toLocalDate())
        now = now.withZoneSameInstant(ZoneId.of("Pacific/Honolulu"))
        assertEquals(LocalDate.of(2026, 3, 8), now.toLocalDate())
        wake()
        assertEquals(LocalDate.of(2026, 3, 9), now.toLocalDate())
    }
}
