package dev.flashdance.ui.kit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Metrics

/** The fill a control has at rest, under the pointer and held down. */
internal class Fills(
    val rest: Color,
    val hover: Color = rest,
    val pressed: Color = hover,
) {
    @Composable
    fun of(source: InteractionSource): Color {
        val isPressed by source.collectIsPressedAsState()
        val isHovered by source.collectIsHoveredAsState()
        return when {
            isPressed -> pressed
            isHovered -> hover
            else -> rest
        }
    }
}

/** Something to press: a hand under the pointer, and a ring when the keyboard is on it. */
@Composable
internal fun Modifier.pressable(
    source: MutableInteractionSource,
    enabled: Boolean = true,
    role: Role = Role.Button,
    radius: Dp = Metrics.radius,
    onClick: () -> Unit,
): Modifier =
    focusRing(source, radius)
        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
        .clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)

/** Drawn outside the control, over its neighbours, as the design has it. */
@Composable
internal fun Modifier.focusRing(
    source: InteractionSource,
    radius: Dp,
): Modifier {
    val focused by source.collectIsFocusedAsState()
    val byKeyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    if (!focused || !byKeyboard) return this
    val color = FlashdanceTheme.colors.link
    return drawWithContent {
        drawContent()
        val width = Metrics.focusRing.toPx()
        val out = Metrics.focusOffset.toPx() + width / 2
        drawRoundRect(
            color = color,
            topLeft = Offset(-out, -out),
            size = Size(size.width + 2 * out, size.height + 2 * out),
            cornerRadius = CornerRadius(radius.toPx() + out),
            style = Stroke(width),
        )
    }
}
