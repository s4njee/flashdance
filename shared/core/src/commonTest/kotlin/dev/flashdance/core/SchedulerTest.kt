package dev.flashdance.core

import dev.flashdance.core.sample.sampleCards
import dev.flashdance.core.sample.state
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class SchedulerTest {
    private val clock = TestClock()
    private val at = StudySettings().days.moment(clock)
    private val plain = Sm2(StudySettings(), fuzz = false)
    private val fuzzed = Sm2(StudySettings())

    @Test
    fun isThePrototypesForEverySampleCardAndGrade() {
        val ours =
            sampleCards.map { sample ->
                Grade.entries.map { grade ->
                    val next = plain.next(sample.state(at), grade, at, 0)
                    val minutes = next.dueAt?.let { (it - at.now).inWholeMinutes } ?: 0
                    with(next) {
                        "${phase.name.lowercase()} $step $minutes $intervalDays $ease $lapses"
                    }
                }
            }
        assertEquals(Prototype.schedules, ours)
    }

    @Test
    fun reviewsFallDueAfterTheirInterval() {
        val next = plain.next(sampleCards.first().state(at), Grade.GOOD, at, 0)
        assertEquals("2027-01-18", next.dueDate.toString())
        assertEquals(null, next.dueAt)
    }

    private fun randomReview(random: Random) =
        CardState(
            CardPhase.REVIEW,
            step = 0,
            intervalDays =
                if (random.nextBoolean()) {
                    random.nextInt(1, 60)
                } else {
                    random.nextInt(
                        1,
                        Sm2.MAX_INTERVAL + 1,
                    )
                },
            dueDate = at.day,
            dueAt = null,
            ease = random.nextInt(Sm2.MIN_EASE, 4000),
            lapses = random.nextInt(20),
            reps = random.nextInt(1000),
        )

    @Test
    fun keepsItsPromisesForAnyReviewCard() {
        val random = Random(1)
        repeat(50_000) {
            val card = randomReview(random)
            val (again, hard, good, easy) =
                Grade.entries.map { grade -> fuzzed.next(card, grade, at, 7L * it) }
            listOf(hard, good, easy).forEach {
                assertTrue(it.intervalDays >= card.intervalDays, "$card shrank to $it")
                assertTrue(it.intervalDays <= Sm2.MAX_INTERVAL)
                assertEquals(card.lapses, it.lapses)
            }
            assertTrue(
                hard.intervalDays <= good.intervalDays && good.intervalDays <= easy.intervalDays,
                "$card",
            )
            assertEquals(card.lapses + 1, again.lapses)
            assertEquals(CardPhase.LEARNING, again.phase)
            assertTrue(
                listOf(again, hard, good, easy).all {
                    it.ease >= Sm2.MIN_EASE &&
                        it.reps == card.reps + 1
                },
            )
        }
    }

    @Test
    fun fuzzIsSmallSpreadAndTheSameEverywhere() {
        val card = randomReview(Random(2)).copy(intervalDays = 100, ease = 2500, reps = 4)
        val exact = plain.next(card, Grade.GOOD, at, 0).intervalDays
        val spread =
            (1L..500).map { seed ->
                val days = fuzzed.next(card, Grade.GOOD, at, seed).intervalDays
                assertEquals(days, fuzzed.next(card, Grade.GOOD, at, seed).intervalDays)
                assertTrue(abs(days - exact) <= exact * 5 / 100 + 1, "$days for $exact")
                days
            }
        assertTrue(spread.distinct().size > 15, "spread over ${spread.distinct().size} days")
        // Fixed for ever: another device, or a later version, must give the same day.
        assertEquals(listOf(261, 238, 242, 238, 239), spread.take(5))
    }

    @Test
    fun aCardCanBeAnsweredEasyForACentury() {
        var card = CardState.NEW
        repeat(200) { card = fuzzed.next(card, Grade.EASY, at, 3) }
        assertEquals(Sm2.MAX_INTERVAL, card.intervalDays)
    }

    @Test
    fun followsOtherLearningSteps() {
        val three = Sm2(StudySettings(learningSteps = listOf(1, 10, 60)), fuzz = false)

        fun CardState.minutes() = dueAt!! - at.now
        var card = three.next(CardState.NEW, Grade.GOOD, at, 0)
        assertEquals(1 to 10.minutes, card.step to card.minutes())
        card = three.next(card, Grade.GOOD, at, 0)
        assertEquals(2 to 60.minutes, card.step to card.minutes())
        // The steps are shortened while the card is on the third.
        assertEquals(CardPhase.REVIEW, plain.next(card, Grade.GOOD, at, 0).phase)

        val one = Sm2(StudySettings(learningSteps = listOf(5)), fuzz = false)
        assertEquals(CardPhase.REVIEW, one.next(CardState.NEW, Grade.GOOD, at, 0).phase)
        assertEquals(5.minutes, one.next(CardState.NEW, Grade.HARD, at, 0).minutes())
    }

    @Test
    fun marksLeeches() {
        val leeches = listOf(7, 8).map { StudySettings().isLeech(CardState.NEW.copy(lapses = it)) }
        assertEquals(listOf(false, true), leeches)
    }
}
