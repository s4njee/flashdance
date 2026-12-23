package dev.recto.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import dev.recto.ui.app.RectoGraph
import dev.recto.ui.theme.RectoColors
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.UIManager
import javax.swing.plaf.ColorUIResource
import javax.swing.plaf.FontUIResource
import javax.swing.plaf.metal.MetalLookAndFeel
import kotlin.math.roundToInt

/** At the top of the screen on macOS, which expects more in it, and of the window elsewhere. */
@Composable
internal fun FrameWindowScope.RectoMenu(
    graph: RectoGraph,
    onClose: () -> Unit,
) = MenuBar {
    Menu("File", mnemonic = 'F') {
        Item("Import…", mnemonic = 'I', onClick = graph::import)
        Item("Export…", mnemonic = 'E', onClick = graph::export)
        Item("Backups…", mnemonic = 'B', onClick = graph::showBackups)
    }
    if (Desktop.isMac) {
        Menu("Window") {
            Item("Zoom In", shortcut = KeyShortcut(Key.Equals, meta = true)) { graph.zoomBy(1) }
            Item("Zoom Out", shortcut = KeyShortcut(Key.Minus, meta = true)) { graph.zoomBy(-1) }
            Item("Actual Size", shortcut = KeyShortcut(Key.Zero, meta = true)) { graph.resetZoom() }
            Separator()
            Item("Close", shortcut = KeyShortcut(Key.W, meta = true), onClick = onClose)
        }
    }
}

private const val TEXT = 13
private const val HIGH = 5
private const val WIDE = 10

/** Java draws the menus on Linux and Windows. This gives them Recto's colours, and the size of the rest. */
internal fun styleMenus(enlarged: Float) {
    // The desktop's own look takes no colours.
    UIManager.setLookAndFeel(MetalLookAndFeel())
    val colors = RectoColors()

    fun color(of: androidx.compose.ui.graphics.Color) = ColorUIResource(of.toArgb())
    val font = FontUIResource(Font.SANS_SERIF, Font.PLAIN, (TEXT * enlarged).roundToInt())
    val high = (HIGH * enlarged).roundToInt()
    val wide = (WIDE * enlarged).roundToInt()
    val room = BorderFactory.createEmptyBorder(high, wide, high, wide)
    listOf("Menu", "MenuItem").forEach {
        UIManager.put("$it.background", color(if (it == "Menu") colors.bgCanvas else colors.bgTrack))
        UIManager.put("$it.foreground", color(colors.textPrimary))
        UIManager.put("$it.selectionBackground", color(colors.bgControlSelected))
        UIManager.put("$it.selectionForeground", color(colors.textPrimary))
        UIManager.put("$it.font", font)
        UIManager.put("$it.border", room)
        UIManager.put("$it.borderPainted", false)
        UIManager.put("$it.opaque", true)
    }
    UIManager.put("MenuBar.background", color(colors.bgCanvas))
    // This look always draws a gradient, here from one colour to the same.
    val bar = color(colors.bgCanvas)
    UIManager.put("MenuBar.gradient", listOf(0f, 0f, bar, bar, bar))
    UIManager.put("MenuBar.border", BorderFactory.createEmptyBorder())
    UIManager.put("PopupMenu.background", color(colors.bgTrack))
    UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(color(colors.borderControl)))
}
