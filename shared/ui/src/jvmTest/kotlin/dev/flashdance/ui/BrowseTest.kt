package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.withKeyDown
import dev.flashdance.core.CardStatus
import dev.flashdance.ui.browse.BrowseModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Finding cards, going through them and changing several. */
class BrowseTest {
    private val AppTest.browse: BrowseModel get() = model.browse
    private val AppTest.front get() = browse.chosen?.label

    private fun row(text: String): SemanticsMatcher = hasText(text, substring = true) and hasClickAction()

    private fun AppTest.open() {
        press("Browse")
        wait("the list is read") { browse.view != null }
        ui.waitForIdle()
    }

    private fun AppTest.labels(): List<String> =
        browse.view!!.let { view ->
            (0..<view.size).mapNotNull {
                view.row(it)?.label
            }
        }

    private fun AppTest.clickWith(
        key: Key,
        text: String,
    ) {
        val node = ui.onAllNodes(row(text)).onFirst()
        ui.onAllNodes(isRoot())[0].performKeyInput { keyDown(key) }
        node.performClick()
        ui.onAllNodes(isRoot())[0].performKeyInput { keyUp(key) }
        ui.waitForIdle()
    }

    @Test
    fun findsAndFilters() =
        appTest(Device.DESKTOP) {
            open()
            see("27 cards")
            val first = front
            type("Search cards", "capital")
            see("6 cards of 27")
            assertTrue(front != first && "capital" in front!!, front)
            press("New")
            see("No cards match. Try fewer words or another state.")
            assertNull(browse.chosen)
            type("Search cards", "")
            wait("only new ones") { browse.view!!.size > 0 }
            assertTrue(
                (0..<browse.view!!.size).all {
                    browse.view!!
                        .row(it)!!
                        .card.status == CardStatus.NEW
                },
            )
        }

    @Test
    fun sortsByItsColumns() =
        appTest(Device.DESKTOP) {
            open()
            press("Front")
            wait("it is sorted") { labels().let { it.isNotEmpty() && it == it.sortedBy(String::lowercase) } }
            press("Front, ascending")
            wait("it is turned around") { labels().let { it == it.sortedByDescending(String::lowercase) } }
        }

    @Test
    fun sortsByMenuOnTouch() =
        appTest(Device.PHONE) {
            open()
            press("Sort cards")
            press("Due ↑")
            wait("it is turned around") { browse.view!!.query.descending }
        }

    @Test
    fun goesThroughTheListWithKeys() =
        appTest(Device.DESKTOP) {
            open()
            val all = labels()
            key(Key.DirectionDown)
            wait("the second") { front == all[1] }
            key(Key.MoveEnd)
            wait("the last") { front == all.last() }
            ui.onNode(isSelected() and row(all.last())).assertExists()
            key(Key.MoveHome)
            wait("the first") { front == all.first() }
            key(Key.Enter)
            see("Edit card")
            key(Key.Escape)
            see("27 cards")
            assertEquals(all.first(), front)
            key(Key.F, Key.CtrlLeft)
            field("Search cards").assertIsFocused()
            // From the field the arrows go on in the list.
            key(Key.DirectionDown)
            key(Key.DirectionDown)
            wait("the second again") { front == all[1] }
        }

    @Test
    fun deletesAndSuspends() =
        appTest(Device.DESKTOP) {
            open()
            val all = labels()
            key(Key.DirectionDown)
            key(Key.Delete)
            see("Card deleted")
            see("26 cards")
            // The next one took its place.
            wait("the next") { front == all[2] }
            press("Undo")
            see("27 cards")
            press("Suspend")
            see("Card suspended")
            see("Unsuspend")
        }

    @Test
    fun selectsSeveralWithAPointer() =
        appTest(Device.DESKTOP) {
            open()
            val all = labels()
            ui.onAllNodes(row(all[1])).onFirst().performClick()
            clickWith(Key.ShiftLeft, all[4])
            see("4 selected")
            clickWith(Key.CtrlLeft, all[2])
            see("3 selected")
            press("Move to deck…")
            press("Rust")
            // One of the three was there already.
            see("2 cards moved to Rust")
            gone("3 selected")
            key(Key.A, Key.CtrlLeft)
            see("27 selected")
            press("Add tag…")
            type("Tags", "everything")
            press("Add tag")
            see("27 cards tagged everything")
            key(Key.A, Key.CtrlLeft)
            see("27 selected")
            key(Key.Escape)
            see("27 cards")
            ui.onAllNodes(isRoot())[0].performKeyInput {
                withKeyDown(Key.ShiftLeft) {
                    keyDown(Key.DirectionDown)
                    keyUp(Key.DirectionDown)
                }
            }
            see("2 selected")
            key(Key.Delete)
            see("2 cards deleted")
            see("25 cards")
        }

    @Test
    fun selectsSeveralByTouch() =
        appTest(Device.PHONE) {
            open()
            val all = labels()
            ui.onAllNodes(row(all[0])).onFirst().performTouchInput { longClick() }
            see("1 selected")
            ui.onAllNodes(row(all[1])).onFirst().performTouchInput { click() }
            see("2 selected")
            shoot("browse-several")
            ui.onAllNodes(row(all[0])).onFirst().assertIsSelected()
            press("Suspend")
            see("2 cards suspended")
            see("Browse")
            // Without a selection a tap shows the card again.
            ui.onAllNodes(row(all[2])).onFirst().performTouchInput { click() }
            see("Lapses")
        }

    @Test
    fun theSheetClosesInEveryWay() =
        appTest(Device.PHONE) {
            open()
            val card = labels()[1]

            fun open() {
                ui.onAllNodes(row(card)).onFirst().performTouchInput { click() }
                see("Lapses")
            }
            open()
            press("Done")
            gone("Lapses")
            open()
            key(Key.Escape)
            gone("Lapses")
            open()
            ui.onNode(hasText("Lapses")).performTouchInput { swipeDown(0f, 600f, 100) }
            gone("Lapses")
            open()
            press("Edit")
            see("Edit card")
            press("Close")
            // The edit began at the sheet.
            see("Lapses")
        }

    @Test
    fun staysWhereItWas() =
        appTest(Device.TABLET) {
            open()
            type("Search cards", "a")
            wait("it is found") { browse.view!!.query.text == "a" }
            val card = labels()[3]
            ui.onAllNodes(row(card)).onFirst().performTouchInput { click() }
            press("Decks")
            press("Browse")
            wait("the card is there") { front == card }
            restart()
            wait("the card is still there") { front == card }
            assertEquals("a", browse.view?.query?.text)
        }

    @Test
    fun showsTheCardBeingStudied() =
        appTest(Device.PHONE) {
            press("Study World capitals")
            see("Show answer")
            press("Show in Browse")
            see("Lapses")
            val card =
                assertNotNull(
                    model
                        .study(model.place!!)
                        .view.value
                        ?.state
                        ?.card,
                )
            assertEquals(card.card.id, browse.chosen?.card?.id)
            press("Done")
            key(Key.Escape)
            see("Show answer")
        }

    @Test
    fun aCardJustAddedIsAtHand() =
        appTest(Device.DESKTOP) {
            press("Add card")
            type("Front", "zebra")
            type("Back", "an animal")
            press("Add")
            see("1 card added to Vocabulary")
            press("Browse")
            wait("it is at hand") { front == "zebra" }
        }

    /** On the desktop a key that types a letter is still offered to everything around the field. */
    @Test
    fun lettersTypedIntoTheSearchAreNoShortcuts() =
        appTest(Device.DESKTOP) {
            press("Browse")
            wait("a card is chosen") { model.browse.chosen != null }
            val before = model.browse.chosen!!.card
            field("Search cards").performClick()
            field("Search cards").assertIsFocused()
            key(Key.S)
            key(Key.E)
            ui.waitForIdle()
            field("Search cards").assertIsFocused()
            assertEquals(before, runBlocking { collection.card(before.id).value() }?.card)
            // Out of the field they are.
            key(Key.DirectionDown)
            key(Key.S)
            wait("it is suspended") {
                runBlocking { collection.card(before.id).value() }?.card?.suspended ==
                    true
            }
        }
}
