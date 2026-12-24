package dev.flashdance.ui.kit

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.TextSize

/** Text of the interface. One line, cut with an ellipsis, unless [lines] says otherwise. */
@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    size: TextSize = FlashdanceTheme.metrics.body,
    color: Color = FlashdanceTheme.colors.textMuted,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Unspecified,
    lines: Int = 1,
) {
    val style: TextStyle = FlashdanceTheme.text(size, weight).copy(color = color, textAlign = align)
    BasicText(
        text = text,
        modifier = modifier,
        style = style,
        maxLines = lines,
        softWrap = lines > 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A view's title. */
@Composable
fun Title(
    text: String,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Unspecified,
) = Label(
    text = text,
    modifier = modifier.semantics { heading() },
    size = FlashdanceTheme.metrics.title,
    color = FlashdanceTheme.colors.textPrimary,
    weight = FontWeight.SemiBold,
    align = align,
    lines = Int.MAX_VALUE,
)

/** The name of a section or of a panel. */
@Composable
fun Heading(
    text: String,
    modifier: Modifier = Modifier,
    size: TextSize = FlashdanceTheme.metrics.body,
    lines: Int = 1,
) = Label(
    text = text,
    modifier = modifier.semantics { heading() },
    size = size,
    color = FlashdanceTheme.colors.textPrimary,
    weight = FontWeight.Medium,
    lines = lines,
)
