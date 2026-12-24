package dev.flashdance.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.theme.FlashdanceColors
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.UIManager
import javax.swing.plaf.ColorUIResource
import javax.swing.plaf.FontUIResource
import javax.swing.plaf.metal.MetalLookAndFeel
import kotlin.math.roundToInt

/** At the top of the window on Linux and Windows. A Mac has [MacMenu]. */
@Composable
internal fun FrameWindowScope.FlashdanceMenu(graph: FlashdanceGraph) =
    MenuBar {
        Menu("File", mnemonic = 'F') {
            Item("Import…", mnemonic = 'I', onClick = graph::import)
            Item("Export…", mnemonic = 'E', onClick = graph::export)
            Item("Backups…", mnemonic = 'B', onClick = graph::showBackups)
        }
    }

private const val TEXT = 13
private const val HIGH = 5
private const val WIDE = 10

/**
 * Java draws the menus on Linux and Windows. This gives them Flashdance's colours, and the size of the rest.
 */
internal fun styleMenus(enlarged: Float) {
    // The desktop's own look takes no colours.
    UIManager.setLookAndFeel(MetalLookAndFeel())
    val colors = FlashdanceColors()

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
