package dev.flashdance.data

import dev.flashdance.core.Reminder
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceSettingsTest {
    @Test
    fun keepsTheAccentBesideTheCollection() =
        storageTest {
            val settings = DeviceSettings(folder)
            assertEquals(AccentChoice.RED, settings.accent.first())
            settings.setAccent(AccentChoice.GREEN).value()
            assertEquals(AccentChoice.GREEN, settings.accent.first())
            assertTrue(platform.files.exists(folder.deviceSettings))
        }

    @Test
    fun keepsTheWindowAndTheZoom() =
        storageTest {
            val settings = DeviceSettings(folder)
            assertNull(settings.window.first())
            assertEquals(DeviceSettings.NO_ZOOM, settings.zoom.first())
            val place = WindowPlace(-8, 20, 1224, 765, maximised = true)
            settings.setWindow(place).value()
            settings.setZoom(125).value()
            assertEquals(place, settings.window.first())
            assertEquals(125, settings.zoom.first())
            // A size no version of Flashdance offers.
            settings.setZoom(7).value()
            assertEquals(DeviceSettings.NO_ZOOM, settings.zoom.first())
        }

    @Test
    fun keepsTheReminder() =
        storageTest {
            val settings = DeviceSettings(folder)
            assertEquals(Reminder(isOn = false, LocalTime(19, 0)), settings.reminder.first())
            settings.setReminder(Reminder(isOn = true, LocalTime(7, 5))).value()
            assertEquals(Reminder(isOn = true, LocalTime(7, 5)), settings.reminder.first())
        }

    @Test
    fun zoomsInSteps() =
        storageTest {
            val settings = DeviceSettings(folder)
            coroutineScope { repeat(2) { launch { settings.zoomBy(-1).value() } } }
            assertEquals(80, settings.zoom.first())
            settings.zoomBy(-99).value()
            assertEquals(50, settings.zoom.first())
            settings.setZoom(7).value()
            settings.zoomBy(1).value()
            assertEquals(110, settings.zoom.first())
        }
}
