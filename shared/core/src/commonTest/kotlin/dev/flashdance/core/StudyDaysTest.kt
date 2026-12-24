package dev.flashdance.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class StudyDaysTest {
    private val days = StudyDays(4)
    private val chicago = TimeZoneContext.System.get("America/Chicago")

    @Test
    fun aDayEndsAtFourInTheMorning() {
        fun day(time: String) = days.dayOf(Instant.parse(time), TimeZone.UTC).toString()
        assertEquals("2026-12-20", day("2026-12-21T03:59:59Z"))
        assertEquals("2026-12-21", day("2026-12-21T04:00:00Z"))
        assertEquals("2026-12-21", day("2026-12-22T03:59:59Z"))
    }

    @Test
    fun daysAreAnHourLongerOrShorterWhenTheClocksChange() {
        fun length(day: String): Any {
            val date = LocalDate.parse(day)
            return days.startOf(date.plus(1, DateTimeUnit.DAY), chicago) - days.startOf(date, chicago)
        }
        assertEquals(24.hours, length("2026-03-06"))
        assertEquals(23.hours, length("2026-03-07"))
        assertEquals(25.hours, length("2026-10-31"))
    }

    @Test
    fun noDayIsSkippedOrMetTwiceInAnyZoneAndWithAnyStart() {
        val zones =
            listOf("America/Chicago", "Europe/Berlin", "Australia/Lord_Howe", "America/Havana", "Asia/Tokyo")
                .map(TimeZoneContext.System::get)
        for (zone in zones) {
            for (start in 0..5) {
                val days = StudyDays(start)
                var day = LocalDate(2026, 1, 1)
                repeat(366) {
                    val begins = days.startOf(day, zone)
                    assertEquals(day, days.dayOf(begins, zone), "$zone from $start")
                    assertEquals(day.minus(1, DateTimeUnit.DAY), days.dayOf(begins - 1.seconds, zone))
                    day = day.plus(1, DateTimeUnit.DAY)
                }
                var now = Instant.parse("2026-01-01T12:00:00Z")
                var last = days.dayOf(now, zone)
                repeat(366 * 48) {
                    now += 30.minutes
                    val next = days.dayOf(now, zone)
                    val ahead = next.toEpochDays() - last.toEpochDays()
                    assertTrue(ahead in 0..1, "$zone from $start: $last then $next at $now")
                    last = next
                }
            }
        }
    }

    @Test
    fun travellingKeepsDueDates() {
        // Nine in the morning on the 22nd in Tokyo is still the 21st in Chicago.
        val clock = TestClock(Instant.parse("2026-12-22T00:00:00Z"), TimeZoneContext.System.get("Asia/Tokyo"))
        assertEquals("2026-12-22", days.moment(clock).day.toString())
        clock.zone = chicago
        assertEquals("2026-12-21", days.moment(clock).day.toString())
        assertEquals(Instant.parse("2026-12-22T10:00:00Z"), days.moment(clock).dayEnds)
    }
}
