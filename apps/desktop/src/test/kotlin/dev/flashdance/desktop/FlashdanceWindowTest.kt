package dev.flashdance.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import dev.flashdance.data.WindowPlace
import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlashdanceWindowTest {
    private val laptop = Rectangle(0, 0, 1920, 1200)
    private val beside = Rectangle(1920, 0, 2560, 1440)
    private val place = WindowPlace(2000, 100, 1300, 900, maximised = false)

    @Test
    fun comesBackWhereItWas() {
        val state = windowState(place, 1f, listOf(laptop, beside))
        assertEquals(WindowPosition(2000.dp, 100.dp), state.position)
        assertEquals(DpSize(1300.dp, 900.dp), state.size)
        assertEquals(place, state.place(null))
    }

    @Test
    fun comesToTheMiddleWhenItsScreenIsGone() {
        val state = windowState(place, 1f, listOf(laptop))
        assertFalse(state.position.isSpecified)
        assertEquals(DpSize(1300.dp, 900.dp), state.size)
    }

    @Test
    fun aMaximisedWindowKeepsThePlaceItHadBefore() {
        val state = windowState(place, 1f, listOf(laptop, beside))
        state.placement = WindowPlacement.Maximized
        state.position = WindowPosition(1920.dp, 0.dp)
        val saved = state.place(place)
        assertEquals(place.copy(maximised = true), saved)
        assertTrue(windowState(saved, 1f, listOf(laptop, beside)).placement == WindowPlacement.Maximized)
    }

    @Test
    fun isNeverSmallerThanItsContentAllows() {
        val state = windowState(place.copy(width = 100, height = 50), 1f, listOf(beside))
        assertEquals(DpSize(MIN_WIDTH.dp, MIN_HEIGHT.dp), state.size)
    }

    @Test
    fun followsAScreenThatIsEnlarged() {
        val large = windowState(null, 1.5f, listOf(Rectangle(0, 0, 3840, 2160)))
        assertEquals(DpSize(1836.dp, 1147.5.dp), large.size)
        assertEquals(
            DpSize(1800.dp, 1000.dp),
            windowState(null, 1.5f, listOf(Rectangle(0, 0, 1800, 1000))).size,
        )
        assertEquals(DpSize(1300.dp, 900.dp), windowState(place, 1.5f, listOf(beside)).size)
        assertEquals(DpSize(1640.dp, 1120.dp), windowState(place, 2f, listOf(beside)).size)
    }

    @Test
    fun knowsHowMuchTheScreenEnlarges() {
        val told = "Xcursor.size:\t36\nXft.dpi:\t144\nXft.rgba:\trgb"
        assertEquals(1.5f, Desktop.enlargement(told, 1f))
        assertEquals(1f, Desktop.enlargement(told.replace("144", "192"), 2f), "Java did it")
        assertEquals(1f, Desktop.enlargement("", 1f))
        assertEquals(1f, Desktop.enlargement("Xft.dpi:\tmany", 1f))
        assertEquals(1f, Desktop.enlargement("Xft.dpi:\t72", 1f))
        assertEquals(4f, Desktop.enlargement("Xft.dpi:\t9600", 1f))
    }

    @Test
    fun knowsWherePlasmaNeedsHelp() {
        val plasma = mapOf("WAYLAND_DISPLAY" to "wayland-1", "XDG_CURRENT_DESKTOP" to "KDE")
        assertTrue(PlasmaWindows.isNeeded(plasma))
        assertFalse(PlasmaWindows.isNeeded(plasma - "WAYLAND_DISPLAY"))
        assertFalse(PlasmaWindows.isNeeded(plasma + ("XDG_CURRENT_DESKTOP" to "GNOME")))
        assertFalse(PlasmaWindows.isNeeded(plasma + ("_JAVA_AWT_WM_NONREPARENTING" to "1")))
    }
}
