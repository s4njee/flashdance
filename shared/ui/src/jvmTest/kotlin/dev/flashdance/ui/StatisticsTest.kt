package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.data.BrowseQuery
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class StatisticsTest {
    @Test
    fun aBarSaysItsDayWhenTapped() =
        appTest(Device.PHONE) {
            press("Statistics")
            see("Reviews due, next 7 days")
            ui.onNode(hasText("8 reviews, 21 Dec")).assertDoesNotExist()
            ui.onNode(hasContentDescription("8 reviews, 21 Dec")).performTouchInput { click() }
            see("8 reviews, 21 Dec")
        }

    @Test
    fun aBarSaysItsDayUnderThePointer() =
        appTest(Device.DESKTOP) {
            press("Statistics")
            see("Reviews due, next 14 days")
            ui.onNode(hasContentDescription("3 reviews, 22 Dec")).performMouseInput { moveTo(center) }
            see("3 reviews, 22 Dec")
            ui.onNode(hasText("To study")).performMouseInput { moveTo(center) }
            gone("3 reviews, 22 Dec")
        }

    @Test
    fun aHardCardOpensInBrowseAndBackLeadsHere() =
        listOf(Device.PHONE, Device.DESKTOP).forEach { device ->
            appTest(device) {
                press("Statistics")
                press("What is the capital of Kazakhstan?, 4 lapses, 180% ease")
                wait("the card is shown") {
                    model.browse.chosen?.label == "What is the capital of Kazakhstan?"
                }
                see("Astana")
                if (device == Device.PHONE) press("Done")
                key(Key.Escape)
                see("Average ease")
            }
        }

    @Test
    fun followsWhatWasStudied() =
        appTest(Device.TABLET) {
            press("Statistics")
            see("Average ease")
            runBlocking {
                val first =
                    collection
                        .browse(BrowseQuery())
                        .value()
                        .page(0, 1)
                        .value()
                        .first()
                collection.run(Command.Answer(first.card.id, Grade.GOOD, 1_000)).value()
            }
            wait("it is counted") { model.statistics.value?.reviewedToday == 1 }
        }

    @Test
    fun aDeckLimitsEveryFigure() =
        listOf(Device.PHONE, Device.TABLET, Device.DESKTOP).forEach { device ->
            appTest(device) {
                press("Statistics")
                press("Deck: All decks")
                shoot("statistics-decks")
                press("Kanji")
                see(hasContentDescription("Deck: Kanji"))
                wait("only its cards count") { model.statistics.value?.toStudy == 3 }
                gone("What is the capital of Kazakhstan?")
                shoot("statistics-one-deck")
                // It stays while other views are shown, and when the system ends the app.
                press("Decks")
                press("Statistics")
                see(hasContentDescription("Deck: Kanji"))
                recreate()
                see(hasContentDescription("Deck: Kanji"))
                restart()
                see(hasContentDescription("Deck: Kanji"))
                wait("only its cards count") { model.statistics.value?.toStudy == 3 }
            }
        }

    @Test
    fun aDeletedDeckGivesWayToAll() =
        appTest(Device.DESKTOP) {
            press("Statistics")
            press("Deck: All decks")
            press("Rust")
            see(hasContentDescription("Deck: Rust"))
            runBlocking { collection.run(Command.DeleteDeck(decks.getValue("rs"))).value() }
            see(hasContentDescription("Deck: All decks"))
            wait("all cards count") { model.statistics.value?.toStudy == 11 }
            runBlocking { collection.undo().value() }
            see(hasContentDescription("Deck: Rust"))
        }

    @Test
    fun oneDeckLeavesNothingToChoose() =
        appTest(Device.PHONE, sample = false, prepare = { collection, _, _ ->
            collection.run(Command.CreateDeck("Only")).value()
        }) {
            press("Statistics")
            see("Average ease")
            wait("the decks are read") { model.decks.value != null }
            ui.onNode(hasContentDescription("Deck: All decks")).assertDoesNotExist()
        }

    @Test
    fun hasNothingToShowAtFirst() =
        appTest(Device.PHONE, sample = false) {
            press("Statistics")
            see("The cards you forget most will be listed here.")
            assertEquals(null, model.statistics.value?.averageEase)
        }

    private fun picture(device: Device) =
        appTest(device) {
            press("Statistics")
            see("Average ease")
            shoot("statistics")
        }

    @Test
    fun phone() = picture(Device.PHONE)

    @Test
    fun phoneLargeText() = picture(Device.PHONE_LARGE_TEXT)

    @Test
    fun phoneOnItsSide() = picture(Device.PHONE_ON_ITS_SIDE)

    @Test
    fun tablet() = picture(Device.TABLET)

    @Test
    fun tabletTall() = picture(Device.TABLET_TALL)

    @Test
    fun desktop() = picture(Device.DESKTOP)

    @Test
    fun desktopSmallest() = picture(Device.DESKTOP_SMALLEST)
}
