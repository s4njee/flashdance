package dev.flashdance.data

import dev.flashdance.core.CardId
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.Prototype
import dev.flashdance.core.Refusal
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Turn
import dev.flashdance.core.Wording
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class StudySessionTest {
    private suspend fun TestFiles.start(
        sample: Sample,
        key: String = "all",
    ) = StudySession(sample.collection, sample.scope(key), clock.now()).also { it.refresh().value() }

    /** M1's exit: the prototypes' cards, studied until none is left, with the prototypes' intervals. */
    private fun studiesToTheEnd(
        expected: List<String>,
        restarting: Boolean,
        grade: (card: Int, answer: Int) -> Grade,
    ) = storageTest {
        var sample = sample()
        var session = start(sample)
        val answers = HashMap<CardId, Int>()
        while (true) {
            val state = session.state.value!!
            when (val turn = state.turn) {
                Turn.Done -> break
                is Turn.Wait -> {
                    clock.time = turn.until
                    session.refresh().value()
                }
                is Turn.Show -> {
                    val nth = (answers[turn.card] ?: 0) + 1
                    answers[turn.card] = nth
                    val given = grade(sample.cards.indexOf(turn.card) + 1, nth)
                    session.answer(given, 3_000).value()
                    val now = sample.collection.card(turn.card).value()!!
                    // As the button said; a learning card's time counts from the answer, not from its
                    // showing.
                    val shown = state.choices.getValue(given)
                    assertEquals(shown.copy(dueAt = null), now.card.state.copy(dueAt = null))
                    clock.forward(1.minutes)
                }
            }
            if (restarting) {
                // As if the system had ended the app and it was opened again.
                val left = session.state.value!!
                close()
                sample = Sample(open(), sample.decks, sample.cards)
                session = StudySession(sample.collection, StudyScope.All, session.since)
                session.refresh().value()
                val again = session.state.value!!
                assertEquals(left.left to left.progress, again.left to again.progress)
            }
        }
        val today = at().day
        val ends =
            sample.cards.map { id ->
                with(
                    sample.collection
                        .card(id)
                        .value()!!
                        .card.state,
                ) {
                    val inDays = dueDate!!.toEpochDays() - today.toEpochDays()
                    "${phase.name.lowercase()} $intervalDays $inDays $ease $lapses"
                }
            }
        assertEquals(expected, ends)
        assertEquals(100, session.state.value!!.progress)
        assertEquals("The next review is tomorrow.", Wording.doneText(session.state.value!!.nextDue, today))
    }

    @Test
    fun studyingWithGoodEndsAsThePrototypes() =
        studiesToTheEnd(Prototype.allGood, false) { _, _ -> Grade.GOOD }

    @Test
    fun studyingWithEveryGradeEndsAsThePrototypes() =
        studiesToTheEnd(Prototype.mixed, false) { card, nth ->
            if (nth > 4) Grade.GOOD else Grade.entries[(card * 7 + nth * 3) % 4]
        }

    @Test
    fun aSessionCanBeTakenUpAfterEveryAnswer() =
        studiesToTheEnd(Prototype.mixed, true) { card, nth ->
            if (nth > 4) Grade.GOOD else Grade.entries[(card * 7 + nth * 3) % 4]
        }

    @Test
    fun undoReturnsToTheCard() =
        storageTest {
            val sample = sample()
            val session = start(sample, "wc")
            val first = session.state.value!!
            session.answer(Grade.GOOD, 1).value()
            val second = session.state.value!!
            assertNotEquals(first.turn, second.turn)
            assertEquals(50, second.progress)
            session.undo().value()
            assertEquals(first, session.state.value)

            // The card is the same but for the stamp of its last change.
            session.suspendCard().value()
            assertEquals(second.turn, session.state.value!!.turn)
            session.undo().value()
            val again = session.state.value!!
            assertEquals(first.turn, again.turn)
            assertEquals(first.left to first.choices, again.left to again.choices)
            assertEquals(false, again.card!!.card.suspended)
        }

    @Test
    fun aCardDeletedElsewhereIsPassedOver() =
        storageTest {
            val sample = sample()
            val session = start(sample, "wc")
            val shown = (session.state.value!!.turn as Turn.Show).card
            sample.run(Command.DeleteCards(listOf(shown)))
            assertEquals(Outcome.No(Refusal.GONE), session.answer(Grade.GOOD, 1))
            assertEquals(
                1,
                session.state.value!!
                    .left.total,
            )
        }

    @Test
    fun aChangeElsewhereKeepsTheCardOnScreen() =
        storageTest {
            val sample = sample()
            val session = start(sample, "wc")
            val shown = session.state.value!!.turn
            // A card of this deck comes back sooner than the one on screen.
            sample.run(Command.Answer(sample.cards[23], Grade.AGAIN, 1))
            clock.forward(11.minutes)
            session.refresh().value()
            assertEquals(shown, session.state.value!!.turn)
            assertEquals(
                3,
                session.state.value!!
                    .left.total,
            )
            session.answer(Grade.GOOD, 1).value()
            assertEquals(Turn.Show(sample.cards[23]), session.state.value!!.turn)
        }

    @Test
    fun aNewDayMakesTheQueueAgain() =
        storageTest {
            val sample = sample()
            val session = start(sample, "wc")
            clock.forward(24.hours)
            session.answer(Grade.EASY, 1).value()
            // Burkina Faso fell due while the card was on screen.
            assertEquals(
                2,
                session.state.value!!
                    .left.total,
            )
        }
}
