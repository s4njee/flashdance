package dev.recto.ui.kit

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
import dev.recto.ui.res.Res
import dev.recto.ui.res.undo
import dev.recto.ui.theme.Layout
import dev.recto.ui.theme.Metrics
import dev.recto.ui.theme.RectoTheme
import dev.recto.ui.theme.Space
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
            .panel(RectoTheme.colors.bgTrack, RectoTheme.colors.bgTrack, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .heightIn(min = Metrics.touch + Space.xs)
            .padding(start = Space.l, end = if (onUndo == null) Space.l else Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            text,
            Modifier.weight(1f, fill = RectoTheme.layout == Layout.PHONE).padding(vertical = Space.s),
            color = RectoTheme.colors.textPrimary,
            lines = Int.MAX_VALUE,
        )
        if (onUndo != null) {
            RectoButton(
                stringResource(Res.string.undo),
                onUndo,
                kind = ButtonKind.LINK,
                height = Metrics.touch,
                padding = Space.m,
            )
        }
    }
}
