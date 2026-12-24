package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import dev.flashdance.core.CardId
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Studying in the whole app, over a real database. */
class StudyTest {
    private fun AppTest.view() = model.study(place()).view.value

    private fun AppTest.place() = checkNotNull(model.place) { "Not studying" }

    private fun AppTest.card(): CardId? =
        view()
            ?.state
            ?.card
            ?.card
            ?.id

    private fun AppTest.reviews() = runBlocking { collection.decks().first().reviewedToday }

    /** Does [action], which ends in another card or the end. */
    private fun AppTest.answering(action: () -> Unit) {
        val turn = view()!!.turn
        action()
        wait("the next card") { view()!!.turn > turn }
        ui.waitForIdle()
    }

    @Test
    fun studiesEveryDeckToTheEndWithFingers() =
        appTest(Device.PHONE) {
            press("Study all")
            var answers = 0
            see("Show answer")
            while (card() != null) {
                press("Show answer")
                answering { press("Good, ${goodWait()}") }
                answers++
            }
            see("All decks are done for today")
            see("The next review is tomorrow.")
            shoot("done")
            assertEquals(answers, reviews())
            press("Back to decks")
            see("Nothing left to study today")
            shoot("nothing-left")
            button("Study all").assertIsNotEnabled()
        }

    private fun AppTest.goodWait() =
        with(view()!!.state) {
            Wording.after(choices.getValue(Grade.GOOD), now)
        }

    @Test
    fun studiesADeckToTheEndWithKeys() =
        appTest(Device.DESKTOP) {
            press("Study World capitals")
            see("Show answer")
            key(Key.Spacebar)
            see("Good")
            answering { key(Key.Spacebar) }
            key(Key.Enter)
            answering { key(Key.Four) }
            see("World capitals is done for today")
            shoot("done")
            assertEquals(2, reviews())
            key(Key.Escape)
            see("13 cards to study today")
        }

    /** A grade is no answer to a question that still hides its own. */
    @Test
    fun gradesOnlyWhatWasSeen() =
        appTest(Device.DESKTOP) {
            press("Study World capitals")
            see("Show answer")
            key(Key.Three)
            see("Show answer")
            assertEquals(0, reviews())
        }

    @Test
    fun twoPressesAreOneAnswer() =
        appTest(Device.TABLET) {
            press("Study World capitals")
            press("Show answer")
            see("Good")
            answering {
                ui.runOnUiThread {
                    val study = model.study(place())
                    study.answer(Grade.GOOD)
                    study.answer(Grade.GOOD)
                }
            }
            assertEquals(1, reviews())
            see("Show answer")
        }

    @Test
    fun undoReturnsToTheCardAndItsAnswer() =
        appTest(Device.DESKTOP) {
            press("Study World capitals")
            button("Undo").assertIsNotEnabled()
            val first = card()
            press("Show answer")
            answering { key(Key.One) }
            button("Undo").assertIsEnabled()
            answering { key(Key.Z, Key.CtrlLeft) }
            assertEquals(first, card())
            see("Good")
            assertEquals(0, reviews())
            button("Undo").assertIsNotEnabled()
        }

    @Test
    fun suspendsACardAndBringsItBack() =
        appTest(Device.PHONE) {
            press("Study World capitals")
            see("Show answer")
            val first = card()
            answering { press("Suspend") }
            see("Card suspended")
            shoot("suspended")
            assertTrue(first != card())
            answering { press("Undo") }
            assertEquals(first, card())
            gone("Card suspended")
        }

    @Test
    fun waitsForACardAndGoesOnByItself() =
        appTest(
            Device.PHONE,
            prepare = { collection, _, _ ->
                val patient = StudySettings(learnAheadMinutes = 0)
                collection.run(Command.ChangeSettings(patient)).value()
            },
        ) {
            press("Study Vocabulary")
            press("Show answer")
            while (view()?.state?.card != null) {
                answering { key(Key.Three) }
                if (view()?.state?.card != null) key(Key.Spacebar)
            }
            see("Next card in 10 minutes")
            shoot("waiting")
            clock.forward(4.minutes)
            ui.mainClock.advanceTimeBy(1.minutes.inWholeMilliseconds)
            see("Next card in 6 minutes")
            clock.forward(7.minutes)
            ui.mainClock.advanceTimeBy(1.minutes.inWholeMilliseconds)
            see("Show answer")
        }

    /** As when Android ends the activity, or a phone is turned. */
    @Test
    fun keepsTheCardAndItsAnswerWhenTheInterfaceIsMadeAgain() =
        appTest(Device.PHONE) {
            press("Study Rust")
            press("Show answer")
            val before = card()
            see("Good")
            recreate()
            see("Good")
            assertEquals(before, card())
        }

    /** The system ended the process: only what was saved is left. */
    @Test
    fun takesUpTheSessionInANewProcess() =
        appTest(Device.PHONE) {
            press("Study World capitals")
            press("Show answer")
            answering { key(Key.Three) }
            press("Show answer")
            val before = card()
            see("Good")
            restart()
            see("Good")
            assertEquals(before, card())
            assertEquals(50, view()!!.state.progress)
        }

    @Test
    fun keepsTheSessionWhenAnotherDeckChanges() =
        appTest(Device.DESKTOP) {
            press("Study Rust")
            press("Show answer")
            val before = card()
            runBlocking { collection.run(Command.DeleteDeck(decks.getValue("an"))).value() }
            gone("Anatomy")
            see("Good")
            assertEquals(before, card())
        }

    @Test
    fun leavesADeckThatIsDeletedMeanwhile() =
        appTest(Device.TABLET) {
            press("Study Rust")
            see("Show answer")
            runBlocking { collection.run(Command.DeleteDeck(decks.getValue("rs"))).value() }
            see("11 cards to study today")
        }

    /** The app was left open, and is looked at again on the next day. */
    @Test
    fun hasNewCardsToStudyOnTheNextDay() =
        appTest(Device.PHONE) {
            press("Study all")
            while (card() != null) {
                press("Show answer")
                answering { key(Key.Three) }
            }
            see("The next review is tomorrow.")
            clock.forward(24.hours)
            ui.runOnIdle { graph.resumed() }
            see("Show answer")
            assertEquals(0, reviews())
            press("Close")
            see(hasText("to study today", substring = true))
            // An open list of decks looks at the clock once a minute.
            gone("Nothing left to study today", 70.seconds)
        }
}
