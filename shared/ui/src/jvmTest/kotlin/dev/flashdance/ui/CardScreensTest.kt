package dev.flashdance.ui

import kotlin.test.Test

/** Browse and the card's form, held to the stored images. */
class CardScreensTest {
    private fun cards(device: Device) =
        appTest(device) {
            press("Browse")
            wait("the list is read") { model.browse.view != null }
            shoot("browse")
            press("Add card")
            see("Deck")
            shoot("add")
            press("Vocabulary")
            type("Front", "猫")
            type("Back", "cat")
            type("Note", "ねこ")
            type("Tags", "noun")
            see("Duplicate: Vocabulary already has a card with this text.")
            shoot("add-basic")
            press("Cloze")
            press("Anatomy")
            type("Text", "The [[mitochondria]] make most of the cell’s ATP.")
            // Before the form scrolls on, or it ends a pixel away.
            wait("it is new") { model.form(dev.flashdance.ui.app.Place.Add).duplicate == null }
            type("Note", "Chapter 4")
            type("Tags", "cell")
            shoot("add-cloze")
        }

    @Test
    fun phone() = cards(Device.PHONE)

    @Test
    fun phoneLargeText() = cards(Device.PHONE_LARGE_TEXT)

    @Test
    fun phoneOnItsSide() = cards(Device.PHONE_ON_ITS_SIDE)

    @Test
    fun tablet() = cards(Device.TABLET)

    @Test
    fun tabletTall() = cards(Device.TABLET_TALL)

    @Test
    fun desktop() = cards(Device.DESKTOP)

    @Test
    fun desktopSmallest() = cards(Device.DESKTOP_SMALLEST)

    @Test
    fun phoneSheet() =
        appTest(Device.PHONE) {
            press("Browse")
            wait("the list is read") { model.browse.view != null }
            ui.runOnIdle { model.browse.choose(0) }
            see("Lapses")
            shoot("card")
        }
}
