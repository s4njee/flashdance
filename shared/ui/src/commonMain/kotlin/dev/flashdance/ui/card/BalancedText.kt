package dev.flashdance.ui.card

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Marks the ranges of a text that are drawn as a rounded chip. */
internal const val CHIP = "chip"

/**
 * Centred text whose lines come out about equally long, as the design's `text-wrap: balance` does:
 * the narrowest width that needs no more lines than the full width does. Not [balanced], it fills its
 * lines as text usually does.
 */
@Composable
internal fun BalancedText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    chipColor: Color = Color.Unspecified,
    balanced: Boolean = true,
) {
    val measurer = rememberTextMeasurer()
    val centred = remember(style) { style.copy(textAlign = TextAlign.Center) }
    val layout = remember { mutableStateOf<TextLayoutResult?>(null) }
    val policy =
        remember(text, centred, LocalDensity.current, balanced) {
            Balanced { full -> if (balanced) balancedWidth(measurer, text, centred, full) else full }
        }
    Layout(
        content = {
            BasicText(
                text = text,
                style = centred,
                onTextLayout = { layout.value = it },
                modifier = Modifier.drawBehind { layout.value?.let { drawChips(it, chipColor) } },
            )
        },
        modifier = modifier,
        measurePolicy = policy,
    )
}

/** Centres the text in the width that [widthIn] finds for the one there is. */
private class Balanced(
    private val widthIn: (Int) -> Int,
) : MeasurePolicy {
    private var full = -1
    private var width = 0

    private fun width(full: Int): Int {
        if (full != this.full) {
            width = widthIn(full)
            this.full = full
        }
        return width
    }

    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val text =
            measurables.single().measure(
                constraints.copy(minWidth = 0, maxWidth = width(constraints.maxWidth)),
            )
        val whole = constraints.constrainWidth(text.width)
        return layout(whole, text.height) { text.place(((whole - text.width) / 2f).roundToInt(), 0) }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ) = measurables.single().maxIntrinsicHeight(width(width))

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ) = measurables.single().minIntrinsicHeight(width(width))
}

internal fun balancedWidth(
    measurer: TextMeasurer,
    text: AnnotatedString,
    style: TextStyle,
    full: Int,
): Int {
    fun lines(width: Int) =
        measurer.measure(text, style, constraints = Constraints(maxWidth = width)).lineCount
    val target = lines(full)
    // Beyond a few lines balancing no longer shows, and browsers stop there too.
    if (target !in 2..BALANCE_UP_TO) return full
    var tooNarrow = full / (target + 1)
    var enough = full
    while (enough - tooNarrow > 1) {
        val middle = (tooNarrow + enough) / 2
        if (lines(middle) <= target) enough = middle else tooNarrow = middle
    }
    return enough
}

/** One rounded box per line that a chip covers, so a long gap may wrap. */
private fun DrawScope.drawChips(
    layout: TextLayoutResult,
    color: Color,
) {
    val text = layout.layoutInput.text
    val radius = CornerRadius(CHIP_RADIUS.dp.toPx())
    val inset = CHIP_INSET.dp.toPx()
    text.getStringAnnotations(CHIP, 0, text.length).forEach { chip ->
        val last = chip.end - 1
        for (line in layout.getLineForOffset(chip.start)..layout.getLineForOffset(last)) {
            val from = maxOf(chip.start, layout.getLineStart(line))
            val to = minOf(last, layout.getLineEnd(line, visibleEnd = true) - 1)
            if (to < from) continue
            val first = layout.getBoundingBox(from)
            val end = layout.getBoundingBox(to)
            drawRoundRect(
                color = color,
                topLeft = Offset(first.left, first.top + inset),
                size = Size(end.right - first.left, first.height - 2 * inset),
                cornerRadius = radius,
            )
        }
    }
}

private const val BALANCE_UP_TO = 6
private const val CHIP_RADIUS = 6
private const val CHIP_INSET = 2
