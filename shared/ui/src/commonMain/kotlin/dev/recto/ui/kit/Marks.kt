package dev.recto.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.recto.core.CardStatus
import dev.recto.ui.theme.Metrics
import dev.recto.ui.theme.RectoTheme
import dev.recto.ui.theme.Space

/** The colour of a card's state. It always stands beside the state's name. */
@Composable
fun StateDot(
    status: CardStatus,
    modifier: Modifier = Modifier,
) = Box(
    modifier.size(RectoTheme.metrics.dot).background(RectoTheme.colors.status(status), CircleShape),
)

/** How far the session is; it eases to a new value. */
@Composable
fun ProgressLine(
    percent: Int,
    name: String,
    height: Dp,
    modifier: Modifier = Modifier,
    rounded: Boolean = false,
    track: Color = RectoTheme.colors.borderDefault,
) {
    val share by animateFloatAsState(
        targetValue = percent / FULL,
        animationSpec = if (RectoTheme.reducedMotion) snap() else tween(PROGRESS_MS),
        label = name,
    )
    val shape: Shape = if (rounded) CircleShape else RectangleShape
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(track)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(percent.toFloat(), 0f..FULL)
            },
    ) {
        Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(RectoTheme.colors.accent, shape))
    }
}

private const val FULL = 100f
private const val PROGRESS_MS = 200

/** Parts of a whole in their colours, with a sliver between them. The numbers stand beside it. */
@Composable
fun StackedBar(
    parts: List<Pair<Int, Color>>,
    modifier: Modifier = Modifier,
) = Row(
    modifier
        .fillMaxWidth()
        .height(RectoTheme.metrics.bar)
        .clip(CircleShape)
        .background(RectoTheme.colors.bgTrack),
    horizontalArrangement = Arrangement.spacedBy(Space.hair),
) {
    parts.filter { it.first > 0 }.forEach { (count, color) ->
        Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(color))
    }
}

/** One number against the largest of its kind. */
@Composable
fun MeterBar(
    share: Float,
    color: Color,
    modifier: Modifier = Modifier,
) = Box(
    modifier
        .fillMaxWidth()
        .height(RectoTheme.metrics.bar)
        .background(RectoTheme.colors.bgTrack, CircleShape),
) {
    Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(color, CircleShape))
}

/** The panels' and cards' outline. */
@Composable
fun Modifier.panel(
    fill: Color = RectoTheme.colors.bgApp,
    line: Color = RectoTheme.colors.borderDefault,
    shape: Shape = RoundedCornerShape(Metrics.panelRadius),
): Modifier = clip(shape).background(fill).border(RectoTheme.hairline, line, shape)

/** A line between rows, or under a header. */
@Composable
fun Rule(
    modifier: Modifier = Modifier,
    color: Color = RectoTheme.colors.borderRow,
) = Box(modifier.fillMaxWidth().height(RectoTheme.hairline).background(color))

/** "New 5" beside its dot. */
@Composable
fun Tally(
    status: CardStatus,
    name: String,
    count: Int,
) = Row(
    Modifier.semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(Space.s),
    verticalAlignment = Alignment.CenterVertically,
) {
    StateDot(status)
    Label(name)
    Label(count.toString(), color = RectoTheme.colors.textPrimary)
}
