package dev.flashdance.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

interface Scheduler {
    /** What [grade] makes of [card]. [seed] is the card's own number; it settles the fuzz. */
    fun next(
        card: CardState,
        grade: Grade,
        at: StudyMoment,
        seed: Long,
    ): CardState
}

/**
 * The prototypes' `schedule()`, an SM-2 with learning steps, plus fuzz and a cap. The table is in the
 * plan's section 3.6. Everything is whole numbers, so every device gets the same answer.
 */
class Sm2(
    settings: StudySettings,
    /** Off, it is exactly the prototypes'. */
    private val fuzz: Boolean = true,
) : Scheduler {
    private val steps = settings.learningSteps

    override fun next(
        card: CardState,
        grade: Grade,
        at: StudyMoment,
        seed: Long,
    ): CardState {
        val after =
            if (card.phase == CardPhase.REVIEW) reviewed(card, grade, at, seed) else learned(card, grade, at)
        return after.copy(reps = card.reps + 1)
    }

    private fun learned(
        card: CardState,
        grade: Grade,
        at: StudyMoment,
    ): CardState {
        // The steps may have been shortened since the card was last seen.
        val step = card.step.coerceIn(steps.indices)
        return when (grade) {
            Grade.AGAIN -> card.learning(0, steps.first(), at)
            Grade.HARD -> card.learning(step, hardMinutes, at)
            Grade.GOOD ->
                if (step < steps.lastIndex) {
                    card.learning(step + 1, steps[step + 1], at)
                } else {
                    card.review(maxOf(1, card.intervalDays), at)
                }
            Grade.EASY -> card.review(maxOf(EASY_START, card.intervalDays + 1), at)
        }
    }

    /** Between the first step and the last: 6 minutes for the standard 1 and 10. */
    private val hardMinutes = (steps.first() + steps.last() + 1) / 2

    private fun reviewed(
        card: CardState,
        grade: Grade,
        at: StudyMoment,
        seed: Long,
    ): CardState {
        val days = card.intervalDays.toLong()
        if (grade == Grade.AGAIN) {
            return card
                .learning(steps.lastIndex, steps.last(), at)
                .copy(
                    intervalDays = maxOf(1, days.times(LAPSE_KEEPS).per(HUNDRED)).toInt(),
                    ease = maxOf(MIN_EASE, card.ease - EASE_LOST_ON_LAPSE),
                    lapses = card.lapses + 1,
                )
        }
        // One nudge for all three, so they keep their order and Hard never shrinks the interval.
        val nudge = if (fuzz) nudge(seed, card.reps) else 0
        val hard = maxOf(days + 1, (days * HARD_GROWTH).per(HUNDRED).nudged(nudge))
        val good = maxOf(hard + 1, (days * card.ease).per(THOUSAND).nudged(nudge))
        val easy = maxOf(good + 1, (days * card.ease * EASY_BONUS).per(THOUSAND * HUNDRED).nudged(nudge))
        return when (grade) {
            Grade.HARD -> card.review(hard, at).copy(ease = maxOf(MIN_EASE, card.ease - EASE_STEP))
            Grade.GOOD -> card.review(good, at)
            else -> card.review(easy, at).copy(ease = card.ease + EASE_STEP)
        }
    }

    private fun CardState.learning(
        step: Int,
        minutes: Int,
        at: StudyMoment,
    ) = copy(
        phase = CardPhase.LEARNING,
        step = step,
        dueDate = null,
        dueAt = Instant.fromEpochSeconds((at.now + minutes.minutes).epochSeconds),
    )

    private fun CardState.review(
        days: Number,
        at: StudyMoment,
    ): CardState {
        val interval = minOf(days.toLong(), MAX_INTERVAL.toLong()).toInt()
        return copy(
            phase = CardPhase.REVIEW,
            step = 0,
            intervalDays = interval,
            dueDate = at.day.plus(interval, DateTimeUnit.DAY),
            dueAt = null,
        )
    }

    /** Divides, rounding halves up, as `Math.round` does. */
    private fun Long.per(divisor: Long): Long = (this + divisor / 2) / divisor

    private fun Long.nudged(perMille: Int): Long {
        if (this < FUZZ_FROM) return this
        val by = this * perMille
        return this + (if (by < 0) -(-by).per(THOUSAND) else by.per(THOUSAND))
    }

    /** From -50 to 50 thousandths, the same on every device for the same card and number of answers. */
    private fun nudge(
        seed: Long,
        reps: Int,
    ): Int = (scramble(seed + reps * GOLDEN).ushr(1) % (2 * MAX_NUDGE + 1)).toInt() - MAX_NUDGE

    /** SplitMix64's finisher: neighbouring numbers in, unrelated numbers out. */
    private fun scramble(value: Long): Long {
        var z = value + GOLDEN
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    companion object {
        const val MIN_EASE = 1300

        /** A hundred years. */
        const val MAX_INTERVAL = 36_500
        const val FUZZ_FROM = 3
        private const val EASY_START = 4
        private const val LAPSE_KEEPS = 20L
        private const val HARD_GROWTH = 120L
        private const val EASY_BONUS = 130L
        private const val EASE_LOST_ON_LAPSE = 200
        private const val EASE_STEP = 150
        private const val MAX_NUDGE = 50
        private const val HUNDRED = 100L
        private const val THOUSAND = 1000L
        private const val GOLDEN = -0x61c8864680b583ebL
    }
}
