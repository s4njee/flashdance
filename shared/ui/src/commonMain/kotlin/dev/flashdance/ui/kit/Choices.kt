package dev.flashdance.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space

@Composable
private fun Choice(
    name: String,
    chosen: Boolean,
    onChoose: () -> Unit,
    rest: Color,
    height: Dp,
    padding: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = FlashdanceTheme.colors
    val source = remember { MutableInteractionSource() }
    val fills = if (chosen) Fills(colors.bgControlSelected) else Fills(rest, colors.bgControlHover)
    Row(
        modifier
            .semantics { selected = chosen }
            .pressable(source, role = Role.RadioButton, onClick = onChoose)
            .background(fills.of(source), RoundedCornerShape(Metrics.radius))
            .heightIn(min = height)
            .padding(horizontal = padding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(name, color = if (chosen) colors.textPrimary else colors.textMuted)
    }
}

/** A few choices side by side in one box, of which one holds. On touch they share the width. */
@Composable
fun <T> Segments(
    options: List<T>,
    chosen: T,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
    padding: Dp = FlashdanceTheme.metrics.controlPadding,
    name: @Composable (T) -> String,
) {
    val touch = FlashdanceTheme.layout != Layout.DESKTOP
    Row(
        modifier
            .selectableGroup()
            .background(FlashdanceTheme.colors.bgControl, RoundedCornerShape(Metrics.radius + Space.hair))
            .padding(Space.hair),
        horizontalArrangement = Arrangement.spacedBy(Space.hair),
    ) {
        options.forEach {
            Choice(
                name(it),
                it == chosen,
                { onChoose(it) },
                Color.Transparent,
                FlashdanceTheme.metrics.rowControl,
                padding,
                if (touch) Modifier.weight(1f) else Modifier,
            )
        }
    }
}

/** One of several choices that stand apart, such as the decks of the form. */
@Composable
fun Chip(
    name: String,
    chosen: Boolean,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Without a fill of its own until it is chosen. */
    isBare: Boolean = false,
    padding: Dp = if (FlashdanceTheme.layout == Layout.DESKTOP) Space.m else Metrics.chipPadding,
) = Choice(
    name,
    chosen,
    onChoose,
    if (isBare) Color.Transparent else FlashdanceTheme.colors.bgControl,
    FlashdanceTheme.metrics.control,
    padding,
    modifier,
)
