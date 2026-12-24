package dev.flashdance.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.flashdance.data.AccentChoice
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.Opening
import dev.flashdance.ui.kit.Chip
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.panel
import dev.flashdance.ui.theme.Density
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space

/** What the debug menu has changed. Null leaves it to the window and the device. */
data class DebugChoices(
    val open: Boolean = false,
    val gallery: Boolean = false,
    val layout: Layout? = null,
    val density: Density? = null,
)

/**
 * Shows any layout on any device, the parts the interface is made of, and cards to try it with. Its
 * words are for whoever builds Flashdance, so they are not among the app's.
 */
@Composable
internal fun BoxScope.DebugMenu(
    graph: FlashdanceGraph,
    choices: DebugChoices,
    onChange: (DebugChoices) -> Unit,
) {
    val accent by graph.accent.collectAsState()
    val opening by graph.opening.collectAsState()
    if (choices.gallery) Box(Modifier.matchParentSize()) { Gallery() }
    Column(
        Modifier
            .align(Alignment.BottomStart)
            .padding(bottom = LocalSafeArea.current.bottom)
            .padding(Space.l)
            .widthIn(max = Metrics.readable)
            .panel(fill = FlashdanceTheme.colors.bgTrack, line = FlashdanceTheme.colors.borderControl)
            .padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Options(listOf(null) + Layout.entries, choices.layout) { onChange(choices.copy(layout = it)) }
        Options(listOf(null) + Density.entries, choices.density) { onChange(choices.copy(density = it)) }
        Options(AccentChoice.entries, accent) { it?.let(graph::setAccent) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            val model = (opening as? Opening.Ready)?.model
            FlashdanceButton("Add sample cards", { model?.addSample() }, enabled = model != null)
            FlashdanceButton("Components", { onChange(choices.copy(gallery = !choices.gallery)) })
            FlashdanceButton("Close", { onChange(choices.copy(open = false, gallery = false)) })
        }
    }
}

@Composable
private fun <T : Enum<T>> Options(
    options: List<T?>,
    chosen: T?,
    onChoose: (T?) -> Unit,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Space.s),
    verticalArrangement = Arrangement.spacedBy(Space.s),
) {
    options.forEach { option ->
        val name = option?.name ?: "Automatic"
        Chip(name.lowercase().replace('_', ' '), option == chosen, { onChoose(option) })
    }
}
