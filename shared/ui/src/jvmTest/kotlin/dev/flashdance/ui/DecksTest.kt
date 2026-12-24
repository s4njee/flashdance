package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import dev.flashdance.core.DeckOptions
import dev.flashdance.data.DeckListing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Making and changing decks in the whole app, over a real database. */
class DecksTest {
    private fun AppTest.decks(): List<DeckListing> = runBlocking { collection.decks().first().decks }

    private fun AppTest.deck(name: String) = decks().single { it.deck.name == name }

    private fun AppTest.type(text: String) {
        see(hasSetTextAction())
        ui.onNode(hasSetTextAction()).performTextReplacement(text)
    }

    private fun AppTest.menu(
        deck: String,
        item: String,
    ) {
        button("Study $deck").performMouseInput { rightClick() }
        press(item)
    }

    @Test
    fun makesTheFirstDeck() =
        appTest(Device.PHONE, sample = false) {
            press("New deck…")
            type("French")
            key(Key.Enter)
            see("Deck created")
            see("Nothing left to study today")
            assertEquals(listOf("French"), decks().map { it.deck.name })
            press("Undo")
            see("No decks yet")
        }

    @Test
    fun aDeckNeedsAName() =
        appTest(Device.TABLET) {
            press("New deck…")
            type("  ")
            press("Create")
            assertEquals(6, decks().size)
            press("Cancel")
            gone("Create")
        }

    @Test
    fun makesADeckInsideAnother() =
        appTest(Device.DESKTOP) {
            menu("Rust", "New sub-deck…")
            type("Ownership")
            key(Key.Enter)
            see("Deck created")
            assertEquals(decks.getValue("rs"), deck("Ownership").parent)
        }

    @Test
    fun renames() =
        appTest(Device.DESKTOP) {
            menu("Rust", "Rename…")
            type("Rust 2024")
            press("Rename")
            see("Deck renamed")
            assertEquals(decks.getValue("rs"), deck("Rust 2024").deck.id)
            key(Key.Z, Key.CtrlLeft)
            gone("Rust 2024")
        }

    @Test
    fun moves() =
        appTest(Device.DESKTOP) {
            menu("Kanji", "Move to…")
            press("Top level")
            see("Deck moved")
            assertEquals(null, deck("Kanji").parent)
            menu("Kanji", "Move to…")
            ui.onNode(hasText("Move Kanji")).assertExists()
            key(Key.Escape)
            gone("Move Kanji")
        }

    /** Japanese has decks inside it, and those go no deeper than one level. */
    @Test
    fun offersOnlyMovesThatArePossible() =
        appTest(Device.DESKTOP) {
            button("Study Japanese").performMouseInput { rightClick() }
            see("Rename…")
            ui.onNode(hasText("Move to…")).assertDoesNotExist()
        }

    @Test
    fun limitsADeck() =
        appTest(Device.TABLET) {
            button("Study Rust").performTouchInput { longClick() }
            press("Deck options…")
            see("Save")
            ui.onAllNodes(hasSetTextAction())[0].performTextInput("0")
            ui.onAllNodes(hasSetTextAction())[1].performTextInput("x1")
            press("Save")
            see("Deck options saved")
            assertEquals(DeckOptions(newPerDay = 0, reviewsPerDay = null), deck("Rust").deck.options)
            see("14 cards to study today")
        }

    @Test
    fun deletesAndBringsBack() =
        appTest(Device.PHONE) {
            button("Study Japanese").performTouchInput { longClick() }
            press("Delete…")
            see("The decks inside it and 11 cards will be deleted too. You can undo this.")
            shoot("delete")
            press("Delete")
            see("Deck deleted")
            assertEquals(3, decks().size)
            press("Undo")
            see("Vocabulary")
            assertEquals(6, decks().size)
        }
}
