package dev.flashdance.desktop

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import dev.flashdance.data.WindowPlace
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import kotlin.math.roundToInt

internal const val MIN_WIDTH = 820
internal const val MIN_HEIGHT = 560
private const val WIDTH = 1224
private const val HEIGHT = 765

/** So much of the title bar has to be on a screen that the window can be moved. */
private const val GRIP = 80

/** Where the window was when it was last closed, unless that screen is gone. For [enlarged] see [Desktop]. */
internal fun windowState(
    place: WindowPlace?,
    enlarged: Float = 1f,
    screens: List<Rectangle> = screens(),
): WindowState {
    if (place == null) {
        val screen = screens.firstOrNull()
        val size =
            DpSize(
                minOf(WIDTH * enlarged, screen?.width?.toFloat() ?: Float.MAX_VALUE).dp,
                minOf(HEIGHT * enlarged, screen?.height?.toFloat() ?: Float.MAX_VALUE).dp,
            )
        return WindowState(size = size, position = WindowPosition(Alignment.Center))
    }
    val least = smallest(enlarged)
    val bar = Rectangle(place.x, place.y, place.width, GRIP)
    val reachable =
        screens.any { screen ->
            val seen = screen.intersection(bar)
            seen.width >= GRIP && seen.height >= GRIP / 2
        }
    return WindowState(
        placement = if (place.maximised) WindowPlacement.Maximized else WindowPlacement.Floating,
        position =
            if (reachable) {
                WindowPosition(
                    place.x.dp,
                    place.y.dp,
                )
            } else {
                WindowPosition(Alignment.Center)
            },
        size = DpSize(maxOf(place.width, least.width).dp, maxOf(place.height, least.height).dp),
    )
}

internal fun smallest(enlarged: Float) =
    Dimension((MIN_WIDTH * enlarged).roundToInt(), (MIN_HEIGHT * enlarged).roundToInt())

/**
 * On Linux, Java guesses how thick the window's frame is until the system tells it. Without this the
 * window would open a few pixels smaller or larger each time.
 */
internal suspend fun WindowState.keepSizeWhileOpening() {
    if (placement != WindowPlacement.Floating) return
    val wanted = size
    withTimeoutOrNull(OPENING_MS) { snapshotFlow { size }.first { it != wanted } } ?: return
    size = wanted
}

private const val OPENING_MS = 1_000L

private fun screens(): List<Rectangle> =
    GraphicsEnvironment
        .getLocalGraphicsEnvironment()
        .screenDevices
        .map { it.defaultConfiguration.bounds }

/** [last] is the place of a window that is not maximised, to go back to. */
internal fun WindowState.place(last: WindowPlace?): WindowPlace? {
    // A Mac's full screen is a place of its own, which it does not start in.
    if (placement == WindowPlacement.Fullscreen) return last
    if (placement != WindowPlacement.Floating) return last?.copy(maximised = true)
    val at = position.takeIf { it.isSpecified } ?: return last
    return WindowPlace(
        at.x.value.roundToInt(),
        at.y.value.roundToInt(),
        size.width.value.roundToInt(),
        size.height.value.roundToInt(),
        maximised = false,
    )
}
