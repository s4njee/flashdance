package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import kotlin.test.Test

/** What opens over the Decks view, held to the stored images. */
class SheetScreensTest {
    /** Forms, menus, messages and the end of a session. */
    private fun rest(device: Device) =
        appTest(device) {
            press("New deck…")
            see("Create")
            shoot("new-deck")
            key(Key.Escape)
            gone("Create")
            button("Study Anatomy").performTouchInput { longClick() }
            see("Rename…")
            shoot("menu")
            press("Deck options…")
            see("Save")
            shoot("options")
            press("Cancel")
            gone("Save")
            button("Study Anatomy").performTouchInput { longClick() }
            press("Delete…")
            press("Delete")
            see("Deck deleted")
            shoot("message")
        }

    @Test
    fun phoneRest() = rest(Device.PHONE)

    @Test
    fun tabletRest() = rest(Device.TABLET)

    @Test
    fun desktopRest() = rest(Device.DESKTOP)
}
