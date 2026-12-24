package dev.flashdance.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The only way time enters. The zone is asked for each time, because a phone travels. */
interface Clock {
    fun now(): Instant

    fun zone(): TimeZone

    object System : Clock {
        override fun now(): Instant =
            kotlin.time.Clock.System
                .now()

        override fun zone(): TimeZone = TimeZoneContext.System.currentTimeZone()
    }
}

/**
 * Study days begin at [startHour] on the wall clock, so what is due "today" stays due until then the
 * next morning. A day on which the clocks change is an hour shorter or longer; no day is skipped or
 * met twice. After travelling west the day may be one that was already begun: due dates are calendar
 * dates and stay as they are.
 */
class StudyDays(
    private val startHour: Int,
) {
    init {
        require(startHour in 0..LAST_START_HOUR) { "A day cannot start at $startHour" }
    }

    fun dayOf(
        instant: Instant,
        zone: TimeZone,
    ): LocalDate {
        val local = instant.toLocalDateTime(zone)
        return if (local.hour < startHour) local.date.minus(1, DateTimeUnit.DAY) else local.date
    }

    fun startOf(
        day: LocalDate,
        zone: TimeZone,
    ): Instant =
        day.atTime(LocalTime(startHour, 0)).toInstant(zone, TransitionHandler.FIND_EARLIEST_VALID_TIME)

    fun moment(clock: Clock): StudyMoment = momentAt(clock.now(), clock.zone())

    fun momentAt(
        now: Instant,
        zone: TimeZone,
    ): StudyMoment {
        val day = dayOf(now, zone)
        return StudyMoment(now, day, startOf(day.plus(1, DateTimeUnit.DAY), zone))
    }

    companion object {
        const val LAST_START_HOUR = 23
    }
}

/** An instant, the study day it falls in, and when that day ends. */
data class StudyMoment(
    val now: Instant,
    val day: LocalDate,
    val dayEnds: Instant,
)
