package dev.flashdance.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.undo
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** What just happened, floating over a phone's or tablet's view, and the way back from it. */
@Composable
fun FloatingMessage(
    text: String,
    onUndo: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Metrics.panelRadius)
    Row(
        modifier
            .floats(shape)
            .panel(FlashdanceTheme.colors.bgTrack, FlashdanceTheme.colors.bgTrack, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .heightIn(min = Metrics.touch + Space.xs)
            .padding(start = Space.l, end = if (onUndo == null) Space.l else Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            text,
            Modifier.weight(1f, fill = FlashdanceTheme.layout == Layout.PHONE).padding(vertical = Space.s),
            color = FlashdanceTheme.colors.textPrimary,
            lines = Int.MAX_VALUE,
        )
        if (onUndo != null) {
            FlashdanceButton(
                stringResource(Res.string.undo),
                onUndo,
                kind = ButtonKind.LINK,
                height = Metrics.touch,
                padding = Space.m,
            )
        }
    }
}
