package dev.flashdance.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Whether and when a phone or tablet says each day how much there is to study. */
data class Reminder(
    val isOn: Boolean = false,
    val time: LocalTime = LocalTime(DEFAULT_HOUR, 0),
) {
    /** The next [count] moments after now, a day apart on the wall clock. None while it is off. */
    fun next(
        clock: Clock,
        count: Int,
    ): List<Instant> {
        if (!isOn) return emptyList()
        val now = clock.now()
        val zone = clock.zone()
        val today = now.toLocalDateTime(zone).date
        return generateSequence(today) { it.plus(1, DateTimeUnit.DAY) }
            .map { it.atTime(time).toInstant(zone, TransitionHandler.FIND_EARLIEST_VALID_TIME) }
            .filter { it > now }
            .take(count)
            .toList()
    }

    private companion object {
        const val DEFAULT_HOUR = 19
    }
}
