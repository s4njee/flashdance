package dev.flashdance.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.window.MenuBarScope
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import dev.flashdance.ui.app.Asked
import dev.flashdance.ui.app.FlashdanceGraph
import java.awt.EventQueue
import java.awt.KeyboardFocusManager
import java.awt.event.InputEvent
import java.awt.event.KeyEvent

/**
 * The menus a Mac expects at the top of its screen, over what Flashdance does anyway. macOS itself adds the
 * one with the app's name; what Flashdance does in that one is in [MacApp].
 *
 * A key reaches the interface first, and only one it has no use for comes here.
 */
@Composable
internal fun MenuBarScope.MacMenu(
    graph: FlashdanceGraph,
    state: WindowState,
    onClose: (() -> Unit)?,
) {
    Menu("File") {
        Item("New Card", shortcut = command(Key.N)) { graph.ask(Asked.ADD) }
        Separator()
        Item("Import…", onClick = graph::import)
        Item("Export…", onClick = graph::export)
        Item("Backups…", onClick = graph::showBackups)
        Separator()
        // Without a window of Flashdance's in front there is none to close.
        Item("Close Window", enabled = onClose != null, shortcut = command(Key.W)) { onClose?.invoke() }
    }
    Menu("Edit") {
        Item("Undo", shortcut = command(Key.Z)) { unlessKey { press(KeyEvent.VK_Z) } }
        Separator()
        Typing("Cut", Key.X, KeyEvent.VK_X)
        Typing("Copy", Key.C, KeyEvent.VK_C)
        Typing("Paste", Key.V, KeyEvent.VK_V)
        Typing("Select All", Key.A, KeyEvent.VK_A)
        Separator()
        Item("Find", shortcut = command(Key.F)) { graph.ask(Asked.FIND) }
    }
    Menu("View") {
        Item("Decks", shortcut = command(Key.One)) { graph.ask(Asked.DECKS) }
        Item("Browse", shortcut = command(Key.Two)) { graph.ask(Asked.BROWSE) }
        Item("Statistics", shortcut = command(Key.Three)) { graph.ask(Asked.STATISTICS) }
        Separator()
        Item("Zoom In", shortcut = command(Key.Equals)) { graph.zoomBy(1) }
        Item("Zoom Out", shortcut = command(Key.Minus)) { graph.zoomBy(-1) }
        Item("Actual Size", shortcut = command(Key.Zero)) { graph.resetZoom() }
        Separator()
        val isFull = state.placement == WindowPlacement.Fullscreen
        Item(
            if (isFull) "Exit Full Screen" else "Enter Full Screen",
            shortcut = KeyShortcut(Key.F, meta = true, ctrl = true),
        ) { state.placement = if (isFull) WindowPlacement.Floating else WindowPlacement.Fullscreen }
    }
    Menu("Window") {
        Item("Minimize", shortcut = command(Key.M)) { state.isMinimized = true }
        Item("Zoom") {
            state.placement =
                if (state.placement == WindowPlacement.Maximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
        }
    }
}

private fun command(key: Key) = KeyShortcut(key, meta = true)

/** What a text field does with a key. */
@Composable
private fun MenuScope.Typing(
    text: String,
    key: Key,
    code: Int,
) = Item(text, shortcut = command(key)) { unlessKey { press(code) } }

/** A key that comes here was of no use to the interface, which must not be given it again. */
private fun unlessKey(act: () -> Unit) {
    if (EventQueue.getCurrentEvent() !is KeyEvent) act()
}

/** As if the person had pressed Cmd and the key with the [code]. */
private fun press(code: Int) {
    val focused = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: return
    listOf(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED).forEach { kind ->
        val letter = code.toChar().lowercaseChar()
        val at = System.currentTimeMillis()
        focused.dispatchEvent(KeyEvent(focused, kind, at, InputEvent.META_DOWN_MASK, code, letter))
    }
}
