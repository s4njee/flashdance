package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import kotlin.test.Test

/** Every view on devices that the design does not show, held to the stored images. */
class DesignSizesTest {
    private fun views(device: Device) =
        appTest(device) {
            see("Vocabulary")
            shoot("decks")
            press("Study Japanese")
            press("Show answer")
            see("Good")
            shoot("answer")
            key(Key.Escape)
            press("Statistics")
            see("Average ease")
            shoot("statistics")
            press("Browse")
            wait("the list is read") { model.browse.view != null }
            shoot("browse")
            press("Add card")
            see("Deck")
            shoot("add")
            key(Key.Comma, Key.CtrlLeft)
            see("Learning steps")
            shoot("settings")
        }

    @Test
    fun smallPhone() = views(Device.PHONE_SMALL)

    @Test
    fun largePhone() = views(Device.PHONE_LARGE)

    @Test
    fun androidTablet() = views(Device.TABLET_WIDE)
}
