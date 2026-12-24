package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeysDown
import dev.flashdance.data.AccentChoice
import dev.flashdance.data.Problem
import dev.flashdance.ui.app.Opening
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals

/** Getting about, keys, and what is shown when there is no collection to show. */
class ShellTest {
    @Test
    fun goesAboutWithKeys() =
        appTest(Device.DESKTOP) {
            key(Key.Two, Key.CtrlLeft)
            see("27 cards")
            key(Key.One, Key.CtrlLeft)
            see("15 cards to study today")
            key(Key.Three, Key.CtrlLeft)
            see("Average ease")
            key(Key.One, Key.CtrlLeft)
            key(Key.N, Key.CtrlLeft)
            see("Card type")
            key(Key.Escape)
            see("15 cards to study today")
        }

    /** As with Ctrl+Cmd+F, which is the full screen on a Mac. */
    @Test
    fun leavesTheSystemsKeysAlone() =
        appTest(Device.DESKTOP) {
            ui.onAllNodes(isRoot())[0].performKeyInput {
                withKeysDown(listOf(Key.CtrlLeft, Key.MetaLeft)) { pressKey(Key.Two) }
            }
            ui.waitForIdle()
            see("15 cards to study today")
        }

    @Test
    fun goesAboutWithTheTabBar() =
        appTest(Device.PHONE) {
            press("Statistics")
            see("Average ease")
            press("Decks")
            see("15 cards to study today")
        }

    @Test
    fun aKeyThatIsTypedIsNoShortcut() =
        appTest(Device.DESKTOP) {
            press("New deck…")
            ui.onNode(hasSetTextAction()).performTextInput("2 ")
            see(hasSetTextAction())
            see("15 cards to study today")
        }

    /** The field that had the focus is gone, and the keys must not go with it. */
    @Test
    fun keysWorkAfterAFormHasClosed() =
        appTest(Device.DESKTOP) {
            press("New deck…")
            ui.onNode(hasSetTextAction()).performTextInput("French")
            key(Key.Enter)
            see("Deck created")
            key(Key.Two, Key.CtrlLeft)
            see("27 cards")
        }

    @Test
    fun zoomsAndRemembersIt() =
        appTest(Device.DESKTOP) {
            key(Key.Equals, Key.CtrlLeft)
            wait("it is larger") { graph.zoom.value == 110 }
            key(Key.Minus, Key.CtrlLeft)
            key(Key.Minus, Key.CtrlLeft)
            wait("it is smaller") { graph.zoom.value == 90 }
            key(Key.Zero, Key.CtrlLeft)
            wait("it is as before") { graph.zoom.value == 100 }
        }

    @Test
    fun debugMenuChangesTheLayout() =
        appTest(Device.DESKTOP, sample = false) {
            ui.onAllNodes(isRoot())[0].performKeyInput {
                withKeysDown(listOf(Key.CtrlLeft, Key.ShiftLeft)) {
                    keyDown(Key.D)
                    keyUp(Key.D)
                }
            }
            press("blue")
            wait("it is blue") { graph.accent.value == AccentChoice.BLUE }
            press("tablet tall")
            press("Add sample cards")
            press("Close")
            see("15 cards to study today")
            gone("Close")
        }

    /** A click beside a sheet closes it and does nothing else. */
    @Test
    fun aClickBesideASheetClosesIt() =
        appTest(Device.PHONE) {
            button("Study Rust").performTouchInput { longClick() }
            press("Rename…")
            see("Rename Rust")
            ui.onAllNodes(isRoot())[0].performTouchInput { click(topCenter) }
            gone("Rename Rust")
            see("15 cards to study today")
        }

    @Test
    fun offersTheBackupOfADamagedCollection() =
        appTest(Device.PHONE, spoil = { it.write(ByteArray(it.length().toInt()) { 7 }) }) {
            see("Flashdance can't read your collection")
            assertEquals(Problem.UNREADABLE, (graph.opening.value as Opening.Failed).problem)
            shoot("damaged")
            press("Restore the backup of Mon 21 Dec")
            see("15 cards to study today")
        }

    /** Where SQLite keeps the number that Flashdance uses for its version. */
    private fun makeNewer(file: RandomAccessFile) {
        file.seek(60)
        file.writeInt(1_000)
    }

    @Test
    fun saysWhenTheCollectionIsNewer() =
        appTest(Device.DESKTOP, spoil = ::makeNewer) {
            see("Your collection is from a newer Flashdance")
            shoot("newer")
            ui.onNode(hasText("Restore", substring = true)).assertDoesNotExist()
        }
}
