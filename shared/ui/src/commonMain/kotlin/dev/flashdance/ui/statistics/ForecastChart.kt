package dev.flashdance.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import dev.flashdance.core.ForecastDay
import dev.flashdance.core.Wording
import dev.flashdance.ui.app.LargestText
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.forecast
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.StatisticsMetrics
import org.jetbrains.compose.resources.stringResource

/** Reviews due on each of the next days. The day under the pointer, or the last one tapped, is told above. */
@Composable
internal fun ForecastChart(days: List<ForecastDay>) {
    val sizes = StatisticsMetrics.of(FlashdanceTheme.layout)
    var chosen by remember { mutableStateOf<ForecastDay?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(sizes.headingGap)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Heading(stringResource(Res.string.forecast, days.size), Modifier.weight(1f), lines = 2)
            chosen?.takeIf { it in days }?.let {
                Label(
                    Wording.forecastTip(it),
                    size = FlashdanceTheme.metrics.caption,
                    color = FlashdanceTheme.colors.textFaint,
                )
            }
        }
        val most = maxOf(1, days.maxOf { it.reviews })
        // Two weeks share the width, so the words under the bars cannot grow as far as others do.
        LargestText(LABEL_TEXT) {
            Row(
                Modifier.heightIn(min = sizes.chart),
                horizontalArrangement = Arrangement.spacedBy(sizes.barGap),
                verticalAlignment = Alignment.Bottom,
            ) {
                days.forEach { day ->
                    Bar(day, days.first(), day.reviews.toFloat() / most, sizes, Modifier.weight(1f)) {
                        chosen = it
                    }
                }
            }
        }
    }
}

private const val LABEL_TEXT = 1.2f

@Composable
private fun Bar(
    day: ForecastDay,
    today: ForecastDay,
    share: Float,
    sizes: StatisticsMetrics,
    modifier: Modifier,
    onChoose: (ForecastDay?) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val isHovered by source.collectIsHoveredAsState()
    var wasHovered by remember { mutableStateOf(false) }
    LaunchedEffect(isHovered) {
        if (isHovered) {
            onChoose(day)
        } else if (wasHovered) {
            onChoose(null)
        }
        wasHovered = isHovered
    }
    val told = Wording.forecastTip(day)
    Column(
        modifier
            .hoverable(source)
            .pointerInput(day) { detectTapGestures { onChoose(day) } }
            .clearAndSetSemantics { contentDescription = told },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val colors = FlashdanceTheme.colors
        // A number may be wider than its bar; it then stands over the gaps beside it.
        Label(
            if (day.reviews == 0) "" else day.reviews.toString(),
            Modifier.wrapContentWidth(unbounded = true).padding(bottom = Space.xs),
            size = sizes.count,
            color = colors.textPrimary,
        )
        Box(
            Modifier
                .widthIn(max = sizes.barWidth)
                .fillMaxWidth()
                .height(sizes.bar * share)
                .background(colors.textMuted, RoundedCornerShape(topStart = Space.xs, topEnd = Space.xs)),
        )
        Rule(color = colors.chartBaseline)
        Label(
            Wording.forecastDay(day.day, today.day),
            Modifier.wrapContentWidth(unbounded = true).padding(top = Space.xs),
            size = sizes.day,
            color = colors.textFaint,
        )
    }
}
