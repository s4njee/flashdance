package dev.flashdance.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints

/** How much too tall a card's content is, which its pictures give up if that is enough. */
internal class Squeeze {
    /** Set by who lays out the card, before the pictures are measured. */
    var excess by mutableIntStateOf(0)
}

/**
 * Gives up its share of the excess, but only down to half its height: else it stays whole, and the card
 * scrolls.
 */
internal fun Modifier.squeezed(
    squeeze: Squeeze?,
    pictures: Int,
): Modifier = if (squeeze == null) this else then(Squeezed(squeeze, pictures))

/** Tells others its whole height, or the excess would depend on what it already gave up. */
private data class Squeezed(
    private val squeeze: Squeeze,
    private val pictures: Int,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ) = measurable.measure(squeezed(measurable, constraints)).let {
        layout(it.width, it.height) { it.place(0, 0) }
    }

    private fun squeezed(
        measurable: Measurable,
        constraints: Constraints,
    ): Constraints {
        // Rounded up, so that no line is left over.
        val share = (squeeze.excess + pictures - 1) / pictures
        if (share <= 0) return constraints
        val whole = measurable.maxIntrinsicHeight(constraints.maxWidth)
        val left = whole - share
        return if (left * 2 < whole) constraints else constraints.copy(minHeight = 0, maxHeight = left)
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ) = measurable.maxIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ) = measurable.minIntrinsicHeight(width)
}
