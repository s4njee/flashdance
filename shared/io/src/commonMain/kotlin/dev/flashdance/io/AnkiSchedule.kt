package dev.flashdance.io

import dev.flashdance.core.CardId
import dev.flashdance.core.CardPhase
import dev.flashdance.core.CardState
import dev.flashdance.core.Grade
import dev.flashdance.core.Review
import dev.flashdance.core.ReviewId
import dev.flashdance.core.Sm2
import dev.flashdance.core.Stamp
import dev.flashdance.core.StudyMoment
import dev.flashdance.core.StudySettings
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Turns what Anki knows of a card's past and future into Flashdance's review log. */
internal class AnkiSchedule(
    created: Long,
    private val settings: StudySettings,
    private val at: StudyMoment,
    private val zone: TimeZone,
    /** That of the import. */
    private val stamp: Stamp,
    private val newId: (Long, String) -> ReviewId,
) {
    private val earliest = Instant.fromEpochSeconds(0)

    /**
     * Anki counts days from the early morning on which the collection was made, at the hour and in the zone
     * of then. The middle of that day has the same date in most zones a person may be in now.
     */
    private val firstDay = seconds(created).plus(TO_NOON).toLocalDateTime(zone).date

    private fun seconds(value: Long) =
        Instant.fromEpochSeconds(
            value.coerceIn(
                0,
                at.now.epochSeconds + CENTURY,
            ),
        )

    private fun daysAfter(
        day: LocalDate,
        days: Long,
    ) = day.plus(days.coerceIn(-MAX_DAYS, MAX_DAYS).toInt(), DateTimeUnit.DAY)

    private fun interval(days: Long) = days.coerceIn(1, Sm2.MAX_INTERVAL.toLong()).toInt()

    /** The ease of a card FSRS schedules is none, and what the log then has in its place is far smaller. */
    private fun ease(factor: Int) =
        if (factor >= Sm2.MIN_EASE) minOf(factor, MOST_EASE) else CardState.START_EASE

    /**
     * The rows for [card]: one for each review that can have been, and a last one that sets where the card
     * stands. A card that was never studied has none.
     */
    fun of(
        card: AnkiCard,
        id: CardId,
        reviews: List<AnkiReview>,
    ): List<Review> {
        val past = past(card, id, reviews)
        if (card.type == NEW && past.isEmpty()) return emptyList()
        val now = state(card)
        return past +
            Review(
                id = newId(at.now.toEpochMilliseconds(), "${card.id}/${id.ord}/state"),
                card = id,
                grade = null,
                phaseBefore = past.lastOrNull()?.after?.phase ?: CardPhase.NEW,
                intervalBefore = past.lastOrNull()?.after?.intervalDays ?: 0,
                after = now,
                tookMs = 0,
                day = at.day,
                undone = false,
                answered = stamp,
                changed = stamp,
            )
    }

    private fun state(card: AnkiCard): CardState {
        val base =
            CardState.NEW.copy(
                ease = if (card.hasFsrs) CardState.START_EASE else ease(card.ease),
                lapses = card.lapses.coerceIn(0, MOST_REPS),
                reps = card.reps.coerceIn(0, MOST_REPS),
            )
        return when (card.type) {
            REVIEW ->
                base.copy(
                    phase = CardPhase.REVIEW,
                    intervalDays = interval(card.interval),
                    dueDate = daysAfter(firstDay, card.due),
                )
            LEARNING, RELEARNING -> {
                val steps = settings.learningSteps
                val left = (card.left % THOUSAND).coerceIn(1, steps.size)
                base.copy(
                    phase = CardPhase.LEARNING,
                    step = if (card.type == RELEARNING) steps.lastIndex else steps.size - left,
                    intervalDays = if (card.type == RELEARNING) interval(card.interval) else 0,
                    dueAt =
                        if (card.queue == IN_DAYS || card.due < DAYS_NOT_SECONDS) {
                            Instant.fromEpochSeconds(
                                settings.days.startOf(daysAfter(firstDay, card.due), zone).epochSeconds,
                            )
                        } else {
                            seconds(card.due)
                        },
                )
            }
            else -> CardState.NEW
        }
    }

    private fun past(
        card: AnkiCard,
        id: CardId,
        reviews: List<AnkiReview>,
    ): List<Review> {
        var before = CardState.NEW
        return reviews.mapNotNull { row ->
            val time = Instant.fromEpochMilliseconds(row.id)
            val grade = Grade.entries.getOrNull(row.ease - 1)
            // Zero is a schedule set by hand: what it led to is in the rows after it, or in the last.
            if (grade == null || time <= earliest || time > at.now) return@mapNotNull null
            val after = after(row, grade, before, time)
            val given = Stamp.at(time, stamp.device)
            Review(
                id = newId(row.id, "${card.id}/${row.id}"),
                card = id,
                grade = grade,
                phaseBefore = phase(row, before),
                intervalBefore = row.lastInterval.coerceIn(0, Sm2.MAX_INTERVAL.toLong()).toInt(),
                after = after,
                tookMs = row.tookMs.coerceIn(0, MOST_TIME).toInt(),
                day = settings.days.dayOf(time, zone),
                undone = false,
                answered = given,
                changed = given,
            ).also { before = after }
        }
    }

    private fun phase(
        row: AnkiReview,
        before: CardState,
    ): CardPhase =
        when {
            before.reps == 0 && row.type == LOG_LEARN -> CardPhase.NEW
            row.type == LOG_REVIEW || (row.type == LOG_FILTERED && row.lastInterval > 0) -> CardPhase.REVIEW
            else -> CardPhase.LEARNING
        }

    /** Days when above zero, else seconds. */
    private fun after(
        row: AnkiReview,
        grade: Grade,
        before: CardState,
        time: Instant,
    ): CardState {
        val base =
            CardState.NEW.copy(
                ease = ease(row.factor),
                lapses = before.lapses + if (row.type == LOG_REVIEW && grade == Grade.AGAIN) 1 else 0,
                reps = before.reps + 1,
            )
        return if (row.interval > 0) {
            val days = interval(row.interval)
            base.copy(
                phase = CardPhase.REVIEW,
                intervalDays = days,
                dueDate = daysAfter(settings.days.dayOf(time, zone), days.toLong()),
            )
        } else {
            val seconds = (-row.interval).coerceIn(0, MAX_DAYS * DAY)
            base.copy(
                phase = CardPhase.LEARNING,
                dueAt = Instant.fromEpochSeconds(time.epochSeconds + seconds),
            )
        }
    }

    private companion object {
        // cards.type
        const val NEW = 0
        const val LEARNING = 1
        const val REVIEW = 2
        const val RELEARNING = 3

        /** cards.queue: a learning card whose next step is on another day. */
        const val IN_DAYS = 3

        // revlog.type
        const val LOG_LEARN = 0
        const val LOG_REVIEW = 1
        const val LOG_FILTERED = 3

        val TO_NOON = 8.hours
        const val DAY = 86_400L
        const val MAX_DAYS = 36_500L
        const val CENTURY = MAX_DAYS * DAY
        const val DAYS_NOT_SECONDS = 1_000_000L
        const val THOUSAND = 1_000
        const val MOST_EASE = 9_999
        const val MOST_REPS = 1_000_000
        const val MOST_TIME = 3_600_000L
    }
}
