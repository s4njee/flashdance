package dev.flashdance.ui.decks

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import dev.flashdance.core.HeatDay
import dev.flashdance.core.HeatWeek
import dev.flashdance.core.Wording
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.heatmap_spoken
import dev.flashdance.ui.res.reviews_per_day
import dev.flashdance.ui.theme.FlashdanceColors
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

private const val WEEKS_PHONE = 18
private const val WEEKS = 36
private const val DAYS = 7

@Composable
internal fun Heatmap(
    model: FlashdanceModel,
    modifier: Modifier = Modifier,
) {
    val count = if (FlashdanceTheme.layout == Layout.PHONE) WEEKS_PHONE else WEEKS
    val weeks by remember(model, count) { model.heatmap(count) }.collectAsState()
    HeatmapSection(weeks.orEmpty(), modifier)
}

/** Reviews per day, a column a week. The day under the pointer, or the last one tapped, is told above it. */
@Composable
internal fun HeatmapSection(
    weeks: List<HeatWeek>,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.m)) {
    var chosen by remember { mutableStateOf<HeatDay?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Heading(stringResource(Res.string.reviews_per_day), Modifier.weight(1f))
        chosen?.let {
            Label(
                Wording.heatDay(it.reviews, it.day),
                size = FlashdanceTheme.metrics.caption,
                color = FlashdanceTheme.colors.textFaint,
            )
        }
    }
    Grid(weeks, chosen) { chosen = it }
}

/** Where everything stands, from the size of the whole. */
private class Cells(
    size: Size,
    private val columns: Int,
    private val gap: Float,
    private val label: Float,
) {
    val width = if (columns == 0) 0f else (size.width - gap * (columns - 1)) / columns
    val height = (size.height - label - gap * DAYS) / DAYS

    fun left(week: Int) = week * (width + gap)

    fun top(day: Int) = label + gap + day * (height + gap)

    fun at(point: Offset): Pair<Int, Int> =
        (point.x / (width + gap)).toInt().coerceIn(0, maxOf(0, columns - 1)) to
            ((point.y - label - gap / 2) / (height + gap)).toInt()
}

@Composable
private fun Grid(
    weeks: List<HeatWeek>,
    chosen: HeatDay?,
    onChoose: (HeatDay?) -> Unit,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val line = FlashdanceTheme.hairline
    val style = FlashdanceTheme.text(metrics.heatText).copy(color = colors.textFaint)
    val measurer = rememberTextMeasurer()
    val days = weeks.flatMap { it.days }
    val spoken =
        stringResource(Res.string.heatmap_spoken, weeks.size, Wording.reviews(days.sumOf { it.reviews }))

    fun find(
        point: Offset,
        size: IntSize,
        cells: (Size) -> Cells,
    ): HeatDay? {
        val (week, day) = cells(Size(size.width.toFloat(), size.height.toFloat())).at(point)
        return weeks.getOrNull(week)?.days?.getOrNull(day)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(metrics.heatLabel + (metrics.heatCell + Metrics.heatGap) * DAYS)
            .semantics { if (weeks.isNotEmpty()) contentDescription = spoken }
            .pointerInput(weeks) {
                val cells = { size: Size ->
                    Cells(size, weeks.size, Metrics.heatGap.toPx(), metrics.heatLabel.toPx())
                }
                detectTapGestures { onChoose(find(it, size, cells)) }
            }.pointerInput(weeks) {
                val cells = { size: Size ->
                    Cells(size, weeks.size, Metrics.heatGap.toPx(), metrics.heatLabel.toPx())
                }
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.first()
                        if (pointer.type != PointerType.Mouse) continue
                        when (event.type) {
                            PointerEventType.Exit -> onChoose(null)
                            PointerEventType.Move, PointerEventType.Enter ->
                                onChoose(find(pointer.position, size, cells))
                        }
                    }
                }
            }.drawBehind {
                val cells = Cells(size, weeks.size, Metrics.heatGap.toPx(), metrics.heatLabel.toPx())
                weeks.forEachIndexed { week, column ->
                    column.month?.let { month ->
                        drawMonth(
                            measurer,
                            style,
                            Wording.month(month),
                            cells.left(week),
                            metrics.heatLabel.toPx(),
                        )
                    }
                    column.days.forEachIndexed { day, heat ->
                        drawDay(heat, heat == chosen, colors, cells, week, day, line.toPx())
                    }
                }
            },
    ) { Spacer(Modifier) }
}

private fun DrawScope.drawMonth(
    measurer: TextMeasurer,
    style: TextStyle,
    name: String,
    left: Float,
    height: Float,
) {
    val text = measurer.measure(name, style, maxLines = 1, softWrap = false)
    // One in the last weeks may be wider than what is left of the row.
    if (left + text.size.width <= size.width) {
        drawText(text, topLeft = Offset(left, (height - text.size.height) / 2))
    }
}

private fun DrawScope.drawDay(
    heat: HeatDay,
    chosen: Boolean,
    colors: FlashdanceColors,
    cells: Cells,
    week: Int,
    day: Int,
    line: Float,
) {
    val radius = Metrics.heatRadius.toPx()
    val at = Offset(cells.left(week), cells.top(day))
    drawRoundRect(colors.heat(heat.level), at, Size(cells.width, cells.height), CornerRadius(radius))
    val ring =
        when {
            heat.isToday -> colors.accent
            chosen -> colors.textPrimary
            else -> return
        }
    drawRoundRect(
        color = ring,
        topLeft = at + Offset(line / 2, line / 2),
        size = Size(cells.width - line, cells.height - line),
        cornerRadius = CornerRadius(radius - line / 2),
        style = Stroke(line),
    )
}
