package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import dev.flashdance.core.Reminder
import dev.flashdance.core.StudyScope
import dev.flashdance.core.StudySettings
import dev.flashdance.data.AccentChoice
import dev.flashdance.ui.settings.paragraphs
import dev.flashdance.ui.settings.readNotices
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalTime
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsTest {
    private fun AppTest.settings(expected: StudySettings.() -> StudySettings) =
        wait("the settings are ${StudySettings().expected()}") {
            model.settings.value == StudySettings().expected()
        }

    @Test
    fun aNumberHoldsOnceItIsTyped() =
        appTest(Device.DESKTOP) {
            key(Key.Comma, Key.CtrlLeft)
            type("New cards per day", "3")
            assertEquals(20, model.settings.value?.newPerDay)
            key(Key.Enter)
            see("New cards per day changed")
            settings { copy(newPerDay = 3) }
            press("Undo")
            see("Undone: changed setting")
            settings { this }
            see(hasText("20"))
        }

    @Test
    fun leavingIsEnough() =
        appTest(Device.PHONE) {
            press("Settings")
            type("Learning steps", "5, 30 120")
            press("Back")
            // First what goes away again: waiting for anything else lets the test's time run on.
            see("Learning steps changed")
            settings { copy(learningSteps = listOf(5, 30, 120)) }
        }

    @Test
    fun whatCannotBeIsNotTaken() =
        appTest(Device.DESKTOP) {
            press("Settings")
            type("Learning steps", "ten")
            key(Key.Enter)
            see("That number is not possible")
            see("1 10")
            type("Leech limit", "0")
            key(Key.Enter)
            see("8")
            settings { this }
        }

    @Test
    fun theDayStartsWhenChosen() =
        appTest(Device.PHONE) {
            press("Settings")
            press("Start of the day: 04:00")
            press("00:00")
            see("Start of the day changed")
            settings { copy(dayStartHour = 0) }
        }

    @Test
    fun theAccentHoldsAtOnce() =
        appTest(Device.TABLET) {
            press("Settings")
            press("Green")
            wait("it is green") { graph.accent.value == AccentChoice.GREEN }
        }

    @Test
    fun aLeechIsNamedInBrowse() =
        appTest(Device.DESKTOP) {
            press("Settings")
            type("Leech limit", "4")
            press("Statistics")
            press("What is the capital of Kazakhstan?, 4 lapses, 180% ease")
            see("4 · leech")
        }

    // --- reminders

    @Test
    fun theDesktopHasNoReminders() =
        appTest(Device.DESKTOP) {
            press("Settings")
            see("Licences")
            ui.onNode(hasText("Daily reminder")).assertDoesNotExist()
        }

    @Test
    fun remindsOnceADayWithWhatThereWillBe() =
        appTest(Device.PHONE) {
            assertEquals(0, reminders.asked)
            press("Settings")
            press("On")
            wait("it is planned") { reminders.planned.size == 14 }
            assertEquals(1, reminders.asked)
            assertEquals("2026-12-21T19:00:00Z" to 15, reminders.planned.first())
            assertTrue(reminders.planned.last().second > 15)
            press("Hour: 19")
            press("07")
            wait("it is planned anew") { reminders.planned.first().first == "2026-12-22T07:00:00Z" }
            press("Minute: 00")
            press("30")
            wait("it is planned anew") { reminders.planned.first().first == "2026-12-22T07:30:00Z" }
            restart()
            wait("it is remembered") {
                graph.reminding?.reminder?.value == Reminder(isOn = true, LocalTime(7, 30))
            }
            // Pressing what is chosen does nothing, and "Off" is until the choice has been read.
            see(hasContentDescription("Hour: 07"))
            // The section above it comes when the collection's settings have been read, and moves it down.
            field("New cards per day")
            press("Off")
            wait("nothing is planned") { reminders.planned.isEmpty() }
        }

    @Test
    fun staysOffWhenRefused() =
        appTest(Device.PHONE) {
            reminders.saysYes = false
            press("Settings")
            press("On")
            see("Notifications are turned off for Flashdance on this device.")
            assertEquals(
                false,
                graph.reminding
                    ?.reminder
                    ?.value
                    ?.isOn,
            )
            shoot("settings-refused")
            press("Open system settings")
            assertTrue(reminders.openedSettings)
            reminders.allows = true
            recreate()
            gone("Notifications are turned off for Flashdance on this device.")
        }

    @Test
    fun aTappedReminderStudiesEverything() =
        appTest(Device.PHONE) {
            press("Add card")
            type("Front", "half a thought")
            ui.runOnIdle { graph.studyAll() }
            see("Discard this card?")
            press("Discard")
            see("Show answer")
            assertEquals<StudyScope?>(StudyScope.All, model.place?.scope)
        }

    // --- licences

    @Test
    fun namesWhatItIsMadeWith() =
        appTest(Device.PHONE) {
            press("Settings")
            press("Licences")
            see("MIT License")
            see("Flashdance")
            val list = ui.onNode(hasScrollToNodeAction())
            list.performScrollToNode(hasText("Apache License 2.0"))
            list.performScrollToNode(hasText("Okio"))
            repeat(2) { ui.onAllNodes(isRoot())[0].performTouchInput { swipeUp() } }
            press("Back")
            see("Version")
        }

    @Test
    fun itsOwnLicenceIsThatOfTheSource() =
        runBlocking {
            val own = readNotices().first()
            assertEquals("MIT License", own.licence)
            assertEquals(paragraphs(File("../../LICENSE").readText()), own.paragraphs)
        }

    @Test
    fun brokenLinesAreJoined() {
        val long = "Redistribution and use in source and binary forms, with or without"
        assertEquals(
            listOf("Copyright A\nCopyright B", "$long modification", "a\nb"),
            paragraphs("\n Copyright A\nCopyright B\n\n$long\n  modification\n \n\na\nb\n"),
        )
    }

    private fun picture(device: Device) =
        appTest(device, server = FakeServer()) {
            press("Settings")
            see("Learning steps")
            wait("it is at rest") { model.settings.value != null }
            shoot("settings")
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
