package dev.flashdance.core

import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ReminderTest {
    private val evening = Reminder(isOn = true, LocalTime(19, 0))

    private fun Reminder.after(
        time: String,
        zone: String = "UTC",
    ) = next(TestClock(Instant.parse(time), TimeZoneContext.System.get(zone)), 2).map { it.toString() }

    @Test
    fun comesOnceADay() {
        val days = listOf("2026-12-21T19:00:00Z", "2026-12-22T19:00:00Z", "2026-12-23T19:00:00Z")
        assertEquals(days.take(2), evening.after("2026-12-21T18:59:59Z"))
        // The one that is being shown now does not come again.
        assertEquals(days.drop(1), evening.after(days[0]))
        assertEquals(emptyList(), evening.copy(isOn = false).after(days[0]))
    }

    /** On 2026-03-08 the clocks go from 02:00 to 03:00 in Chicago, and on 2026-11-01 back. */
    @Test
    fun comesOnceWhenTheClocksChange() {
        val night = evening.copy(time = LocalTime(2, 30))
        assertEquals(
            listOf("2026-03-08T08:00:00Z", "2026-03-09T07:30:00Z"),
            night.after("2026-03-07T12:00:00Z", "America/Chicago"),
        )
        assertEquals(
            listOf("2026-11-01T06:30:00Z", "2026-11-02T07:30:00Z"),
            evening.copy(time = LocalTime(1, 30)).after("2026-10-31T12:00:00Z", "America/Chicago"),
        )
    }
}
