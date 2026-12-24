package dev.flashdance.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import dev.flashdance.ui.debug.Gallery
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import kotlin.test.Test

/** How the views look on each device, held to the stored images. */
class ScreensTest {
    /** The artboards study Japanese on the phone and the tablet, and Rust on the desktop. */
    private fun decksAndStudy(
        device: Device,
        deck: String = "Japanese",
    ) = appTest(device) {
        see("Vocabulary")
        shoot("decks")
        press("Study $deck")
        see("Show answer")
        shoot("question")
        press("Show answer")
        see("Good")
        shoot("answer")
    }

    @Test
    fun phone() = decksAndStudy(Device.PHONE)

    @Test
    fun phoneLargeText() = decksAndStudy(Device.PHONE_LARGE_TEXT)

    @Test
    fun phoneOnItsSide() = decksAndStudy(Device.PHONE_ON_ITS_SIDE)

    @Test
    fun tablet() = decksAndStudy(Device.TABLET)

    @Test
    fun tabletTall() = decksAndStudy(Device.TABLET_TALL)

    @Test
    fun desktop() = decksAndStudy(Device.DESKTOP, "Rust")

    @Test
    fun desktopSmallest() = decksAndStudy(Device.DESKTOP_SMALLEST, "Rust")

    @Test
    fun firstRun() =
        appTest(Device.PHONE, sample = false) {
            see("No decks yet")
            shoot("first-run")
        }

    @Test
    fun firstRunDesktop() =
        appTest(Device.DESKTOP, sample = false) {
            see("No decks yet")
            shoot("first-run")
        }

    @Test
    fun gallery() =
        Layout.entries.filter { it != Layout.TABLET_TALL }.forEach { layout ->
            val name = layout.name.lowercase()
            draw("gallery/$name", 560, 1500) { FlashdanceTheme(layout) { Gallery() } }
        }

    private fun draw(
        name: String,
        width: Int,
        height: Int,
        content: @Composable () -> Unit,
    ) = runDesktopComposeUiTest(width, height) {
        setContent(content)
        waitForIdle()
        Screenshots.check(name, captureToImage().toAwtImage())
    }
}
