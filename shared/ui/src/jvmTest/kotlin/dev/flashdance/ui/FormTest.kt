package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.withKeysDown
import androidx.compose.ui.text.TextRange
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.CardDetails
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Adding cards and changing them. */
class FormTest {
    private fun AppTest.found(text: String): List<CardDetails> =
        runBlocking {
            val result = collection.browse(BrowseQuery(text)).value()
            result.page(0, 100).value()
        }

    private fun AppTest.withKeys(
        keys: List<Key>,
        key: Key,
    ) {
        ui.onAllNodes(isRoot())[0].performKeyInput {
            withKeysDown(keys) {
                keyDown(key)
                keyUp(key)
            }
        }
        ui.waitForIdle()
    }

    private fun AppTest.saves(name: String) = button(name)

    @Test
    fun addsOneAfterAnother() =
        appTest(Device.PHONE) {
            press("Add card")
            saves("Add").assertIsNotEnabled()
            press("Reversed")
            press("Kanji")
            type("Front", "山")
            type("Back", "mountain")
            type("Note", "やま")
            type("Tags", "noun  #nature noun")
            press("Add")
            see("2 cards added to Kanji")
            // The next card begins with the same type, deck and tags.
            field("Front").assertTextContains("").assertIsFocused()
            field("Tags").assertTextContains("noun nature")
            see("Two cards, one in each direction.")
            assertEquals(
                listOf("Kanji/山/mountain/やま/noun nature"),
                found("mountain")
                    .map { with(it) { "$deckName/${note.front}/${note.back}/${note.hint}/${note.tags}" } }
                    .distinct(),
            )
            press("Undo")
            wait("they are gone") { found("mountain").isEmpty() }
            // Nothing typed is left, so nothing is asked.
            press("Close")
            see("15 cards to study today")
        }

    @Test
    fun addsByKeyboardAlone() =
        appTest(Device.DESKTOP) {
            key(Key.N, Key.CtrlLeft)
            field("Front").assertIsFocused()
            type("Front", "Hauptstadt")
            key(Key.Tab)
            field("Back").assertIsFocused()
            type("Back", "capital")
            key(Key.Tab, Key.ShiftLeft)
            field("Front").assertIsFocused()
            withKeys(listOf(Key.CtrlLeft), Key.Enter)
            see("1 card added to Vocabulary")
            field("Front").assertIsFocused()
            // With nothing typed there is nothing to undo in the fields, so it is the card that goes.
            withKeys(listOf(Key.CtrlLeft), Key.Z)
            wait("it is gone") { found("Hauptstadt").isEmpty() }
        }

    @Test
    fun hidesTheSelectedWords() =
        appTest(Device.DESKTOP) {
            press("Add card")
            press("Cloze")
            see("Nothing hidden yet")
            type("Text", "The heart pumps blood")
            saves("Add").assertIsNotEnabled()
            field("Text").performTextInputSelection(TextRange(4, 9))
            withKeys(listOf(Key.CtrlLeft, Key.ShiftLeft), Key.C)
            field("Text").assertTextContains("The [[heart]] pumps blood")
            gone("Nothing hidden yet")
            field("Text").performTextInputSelection(TextRange(20, 25))
            withKeys(listOf(Key.CtrlLeft, Key.ShiftLeft), Key.C)
            field("Text").assertTextContains("The [[heart]] pumps [[blood]]")
            press("Add")
            see("2 cards added to Vocabulary")
        }

    @Test
    fun warnsOfADuplicateAndCompletesTags() =
        appTest(Device.TABLET) {
            press("Add card")
            type("Front", "What is the capital of Canada?")
            see("Duplicate: World capitals already has a card with this text.")
            type("Front", "What is the capital of Canada")
            gone("Duplicate: World capitals already has a card with this text.")
            type("Tags", "am")
            press("americas")
            field("Tags").assertTextContains("americas ").assertIsFocused()
        }

    @Test
    fun asksOnceBeforeLosingWhatWasTyped() =
        appTest(Device.TABLET) {
            press("Add card")
            type("Front", "half a card")
            key(Key.Escape)
            see("Discard this card?")
            press("Keep editing")
            gone("Discard this card?")
            field("Front").assertTextContains("half a card").assertIsFocused()
            press("Statistics")
            see("Discard this card?")
            press("Discard")
            see("Average ease")
            press("Add card")
            field("Front").assertTextContains("")
        }

    @Test
    fun asksBeforeTheWindowCloses() =
        appTest(Device.DESKTOP) {
            var closed = false
            press("Add card")
            type("Back", "half")
            ui.runOnIdle { graph.close { closed = true } }
            press("Keep editing")
            assertEquals(false, closed)
            type("Back", "")
            ui.runOnIdle { graph.close { closed = true } }
            assertEquals(true, closed)
        }

    @Test
    fun keepsWhatWasTyped() =
        appTest(Device.PHONE) {
            press("Add card")
            press("Cloze")
            press("Anatomy")
            type("Text", "a [[draft]]")
            type("Tags", "x")
            recreate()
            field("Text").assertTextContains("a [[draft]]")
            restart()
            field("Text").assertTextContains("a [[draft]]")
            field("Tags").assertTextContains("x")
            press("Add")
            see("1 card added to Anatomy")
        }

    @Test
    fun needsADeck() =
        appTest(Device.PHONE, sample = false) {
            press("Add card")
            see("No deck to add to")
            press("Back to decks")
            see("No decks yet")
        }

    @Test
    fun anEditReturnsToTheCardBeingStudied() =
        appTest(Device.DESKTOP) {
            press("Study World capitals")
            see("Show answer")
            press("Show answer")
            see("Good")
            val front =
                model
                    .study(model.place!!)
                    .view.value!!
                    .state.card!!
                    .note.front
            key(Key.E)
            see("Edit card")
            // A basic note cannot become one in both directions.
            ui
                .onNode(
                    hasSetTextAction() and
                        androidx.compose.ui.test
                            .hasText(front),
                ).assertIsFocused()
            ui
                .onNode(
                    androidx.compose.ui.test
                        .hasText("Reversed"),
                ).assertDoesNotExist()
            type("Back", "a better answer")
            press("Save")
            see("Card saved")
            see("a better answer")
            see("Good")
            press("Undo")
            gone("a better answer")
        }

    @Test
    fun asksBeforeAStudiedCardGoes() {
        val text = "[[one]] [[two]]"
        appTest(Device.DESKTOP, prepare = { collection, decks, _ ->
            val note = NoteContent(decks.getValue("rs"), NoteKind.CLOZE, text)
            val cards = collection.run(Command.AddNote(note)).value().cards
            collection.run(Command.Answer(cards[1], Grade.EASY, 1)).value()
        }) {
            key(Key.F, Key.CtrlLeft)
            type("Search cards", "one two")
            see("2 cards of 29")
            press("Edit")
            type("Text", "[[one]] two")
            press("Save")
            see("One of its cards goes away, and you have already studied it. You can undo this.")
            press("Cancel")
            assertEquals(2, found("one two").size)
            press("Save")
            ui.waitForIdle()
            see("Save this change?")
            press("Save")
            see("Card saved")
            wait("one is left") { found("one two").size == 1 }
            press("Undo")
            wait("both are back") { found("one two").size == 2 }
        }
    }
}
