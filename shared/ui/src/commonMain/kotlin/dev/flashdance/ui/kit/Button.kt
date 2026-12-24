package dev.flashdance.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.flashdance.ui.theme.FlashdanceColors
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.TextSize
import org.jetbrains.compose.resources.DrawableResource

enum class ButtonKind {
    PLAIN,

    /** The one thing to do here, in the accent. */
    PRIMARY,

    /** The grade most answers get: white. */
    GOOD,

    /** Destroys something, or says so: red words. */
    DANGER,

    /** Words alone until the pointer is on them. */
    QUIET,

    /** Quiet, in the colour of a link. */
    LINK,

    /** The head of the column a table is sorted by, and those of the others. */
    BARE,
    FAINT,
}

@Immutable
internal class ButtonColors(
    val fills: Fills,
    val text: Color,
    val detail: Color,
    val outline: Color?,
)

private const val BRIGHTER = 0.1f

@Composable
internal fun buttonColors(
    kind: ButtonKind,
    enabled: Boolean,
): ButtonColors {
    val colors = FlashdanceTheme.colors
    val words =
        when (kind) {
            ButtonKind.QUIET -> colors.textMuted
            ButtonKind.LINK -> colors.link
            ButtonKind.BARE -> colors.textPrimary
            ButtonKind.FAINT -> colors.textFaint
            else -> null
        }
    return if (!enabled) {
        val fill = if (words != null) Color.Transparent else colors.bgGhostFar
        ButtonColors(Fills(fill), colors.textDisabled, colors.textDisabled, null)
    } else if (words != null) {
        ButtonColors(
            Fills(Color.Transparent, colors.washHover, colors.washSelected),
            words,
            colors.textMuted,
            null,
        )
    } else {
        solidColors(kind, colors)
    }
}

private fun solidColors(
    kind: ButtonKind,
    colors: FlashdanceColors,
): ButtonColors {
    val plain = Fills(colors.bgControl, colors.bgControlHover, colors.bgControlSelected)
    return when (kind) {
        ButtonKind.PRIMARY -> {
            val hover = Color.White.copy(alpha = BRIGHTER).compositeOver(colors.accentFill)
            ButtonColors(Fills(colors.accentFill, hover), colors.onAccent, colors.onAccent, null)
        }
        ButtonKind.GOOD -> ButtonColors(Fills(colors.textPrimary), colors.bgApp, colors.goodSubtext, null)
        ButtonKind.DANGER -> ButtonColors(plain, colors.danger, colors.textMuted, colors.borderControl)
        else -> ButtonColors(plain, colors.textPrimary, colors.textMuted, colors.borderControl)
    }
}

/** The surface every button shares. [spoken] replaces its words for a screen reader. */
@Composable
internal fun ButtonSurface(
    kind: ButtonKind,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    radius: Dp,
    spoken: String?,
    content: @Composable RowScope.(ButtonColors) -> Unit,
) {
    val colors = buttonColors(kind, enabled)
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(radius)
    val outline = colors.outline?.let { Modifier.border(FlashdanceTheme.hairline, it, shape) } ?: Modifier
    val name = spoken?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
    Row(
        modifier
            .then(name)
            .pressable(source, enabled, radius = radius, onClick = onClick)
            .background(colors.fills.of(source), shape)
            .then(outline),
        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = { content(colors) },
    )
}

/**
 * A button. [hint] is a second, quieter word such as its key; [icon] stands before the label. It grows
 * with the text rather than cutting it.
 */
@Composable
fun FlashdanceButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PLAIN,
    enabled: Boolean = true,
    height: Dp = FlashdanceTheme.metrics.control,
    size: TextSize = FlashdanceTheme.metrics.body,
    weight: FontWeight = FontWeight.Normal,
    padding: Dp = FlashdanceTheme.metrics.controlPadding,
    radius: Dp = Metrics.radius,
    hint: String? = null,
    icon: DrawableResource? = null,
    spoken: String? = null,
    lines: Int = 1,
) = ButtonSurface(kind, onClick, modifier.heightIn(min = height), enabled, radius, spoken) { colors ->
    if (icon != null) {
        Icon(icon, FlashdanceTheme.metrics.navIcon, colors.text, Modifier.padding(start = padding))
    }
    val start = if (icon == null) Modifier.padding(start = padding) else Modifier
    val end = if (hint == null) Modifier.padding(end = padding) else Modifier
    Label(
        label,
        start.then(end).weight(1f, fill = false),
        size,
        colors.text,
        weight,
        TextAlign.Center,
        lines,
    )
    if (hint != null) Label(hint, Modifier.padding(end = padding), size, colors.text)
}

/** A button with only an icon. */
@Composable
fun IconButton(
    icon: DrawableResource,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = ButtonSurface(
    ButtonKind.QUIET,
    onClick,
    modifier.width(FlashdanceTheme.metrics.control).heightIn(min = FlashdanceTheme.metrics.control),
    enabled,
    Metrics.radius,
    name,
) {
    Icon(icon, Space.xl, FlashdanceTheme.colors.textPrimary)
}

/** A big button with a line of detail under its name: a grade and what it would give. */
@Composable
fun StackedButton(
    label: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PLAIN,
    size: TextSize = FlashdanceTheme.metrics.row,
    detailSize: TextSize = FlashdanceTheme.metrics.caption,
    gap: Dp = Space.hair,
    spoken: String? = null,
) = ButtonSurface(kind, onClick, modifier, true, Metrics.panelRadius, spoken) { colors ->
    Column(
        Modifier.weight(1f, fill = false).padding(vertical = Space.xs),
        verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(label, size = size, color = colors.text, weight = FontWeight.Medium)
        Label(detail, size = detailSize, color = colors.detail)
    }
}
