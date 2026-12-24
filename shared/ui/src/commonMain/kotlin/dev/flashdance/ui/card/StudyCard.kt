package dev.flashdance.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import dev.flashdance.core.CardFace
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Wording
import dev.flashdance.ui.kit.panel
import dev.flashdance.ui.media.Squeeze
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.TextSize

/** The sizes of the study card, which differ between the three designs. */
enum class CardLayout(
    internal val text: FaceSizes,
    internal val label: TextSize,
    internal val side: Dp,
    internal val top: Dp,
    internal val bottom: Dp,
    /** How much narrower on each side a card behind is, and how much lower. */
    internal val ghostSide: Dp,
    internal val ghostStep: Dp,
) {
    PHONE(
        FaceSizes(
            FrontSizes(72f, 28f, 20f, STUDY_LINE),
            // It fills its lines; the others' are balanced.
            cloze = TextSize(24f, 37.2f),
            balancedCloze = false,
            back = TextSize(20f, 28f),
            note = TextSize(17f, 24f),
            gap = 24.dp,
            noteGap = 8.dp,
        ),
        TextSize(13f, 20f),
        side = 20.dp,
        top = 16.dp,
        bottom = 4.dp,
        ghostSide = 10.dp,
        ghostStep = 8.dp,
    ),
    TABLET(
        FaceSizes(
            FrontSizes(120f, 28f, 28f, STUDY_LINE),
            cloze = TextSize(28f, 44.8f),
            balancedCloze = true,
            back = TextSize(28f, 36f),
            note = TextSize(20f, 28f),
            gap = 32.dp,
            noteGap = 12.dp,
        ),
        TextSize(15f, 20f),
        side = 40.dp,
        top = 24.dp,
        bottom = 32.dp,
        ghostSide = 14.dp,
        ghostStep = 8.dp,
    ),
    DESKTOP(
        FaceSizes(
            FrontSizes(72f, 28f, 20f, STUDY_LINE),
            cloze = TextSize(24f, 38.4f),
            balancedCloze = true,
            back = TextSize(20f, 28f),
            note = TextSize(16f, 24f),
            gap = 24.dp,
            noteGap = 8.dp,
        ),
        TextSize(12f, 18f),
        side = 32.dp,
        top = 20.dp,
        bottom = 32.dp,
        ghostSide = 10.dp,
        ghostStep = 7.dp,
    ),
}

private const val STUDY_LINE = 1.3f

/**
 * The card as it is studied, with up to two more waiting behind it. It is as tall as its text needs,
 * within what [modifier] allows; text that needs more scrolls. [foot] stands at its lower edge.
 */
@Composable
fun StudyCard(
    face: CardFace,
    status: CardStatus,
    deck: String,
    layout: CardLayout,
    revealed: Boolean,
    waiting: Int,
    /** Another number for another card, so that each starts at the top of its text. */
    turn: Int,
    modifier: Modifier = Modifier,
    foot: (@Composable () -> Unit)? = null,
) {
    val colors = FlashdanceTheme.colors
    BoxWithConstraints(modifier, propagateMinConstraints = true) {
        val pictures = maxHeight * PICTURE_SHARE
        val squeeze = remember { Squeeze() }
        if (waiting > 1) {
            Ghost(colors.bgGhostFar, colors.borderRow, side = layout.ghostSide * 2, bottom = 0.dp)
        }
        if (waiting > 0) {
            Ghost(
                colors.bgGhostNear,
                colors.borderGhostNear,
                side = layout.ghostSide,
                bottom = layout.ghostStep,
            )
        }
        Stacked(
            Modifier
                .padding(bottom = layout.ghostStep * 2)
                .panel(fill = colors.bgControl)
                .padding(start = layout.side, top = layout.top, end = layout.side, bottom = layout.bottom),
            onExcess = { squeeze.excess = it },
            top = { Labels(status, deck, layout) },
            body = {
                key(turn) {
                    val scroll = rememberScrollState()
                    var answer by remember { mutableIntStateOf(0) }
                    val still = FlashdanceTheme.reducedMotion
                    LaunchedEffect(revealed) {
                        if (!revealed) return@LaunchedEffect
                        // Laid out by then. As much of the question stays as the answer leaves room for.
                        withFrameNanos { }
                        val to = minOf(answer, scroll.maxValue)
                        if (still) scroll.scrollTo(to) else scroll.animateScrollTo(to)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(scroll)
                            .padding(vertical = Space.m)
                            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    ) {
                        FaceText(
                            face,
                            layout.text,
                            revealed,
                            rises = true,
                            pictures = pictures,
                            soundsTakeFocus = false,
                            onAnswer = { answer = it },
                            squeeze = squeeze,
                        )
                    }
                }
            },
            foot = { foot?.invoke() },
        )
    }
}

@Composable
private fun BoxScope.Ghost(
    fill: Color,
    line: Color,
    side: Dp,
    bottom: Dp,
) = Box(
    Modifier
        .matchParentSize()
        .padding(start = side, end = side, top = Space.l, bottom = bottom)
        .panel(fill, line),
)

/** Keeps [top] and [foot] at the edges and [body] in the middle of what is left; the body gives way. */
@Composable
private fun Stacked(
    modifier: Modifier,
    /** Told by how much the body is too tall, before it is measured. */
    onExcess: (Int) -> Unit,
    top: @Composable () -> Unit,
    body: @Composable () -> Unit,
    foot: @Composable () -> Unit,
) = Layout(
    content = {
        Box { top() }
        Box { body() }
        Box { foot() }
    },
    modifier = modifier,
) { (above, middle, below), constraints ->
    val loose = constraints.copy(minHeight = 0)
    val first = above.measure(loose)
    val last = below.measure(loose)
    val room = maxOf(0, constraints.maxHeight - first.height - last.height)
    onExcess(maxOf(0, middle.maxIntrinsicHeight(constraints.maxWidth) - room))
    val text = middle.measure(loose.copy(maxHeight = room))
    val height = constraints.constrainHeight(first.height + text.height + last.height)
    layout(constraints.maxWidth, height) {
        first.place(0, 0)
        text.place(0, first.height + (height - first.height - last.height - text.height) / 2)
        last.place(0, height - last.height)
    }
}

@Composable
private fun Labels(
    status: CardStatus,
    deck: String,
    layout: CardLayout,
) {
    val style = FlashdanceTheme.text(layout.label).copy(color = FlashdanceTheme.colors.textMuted)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(Space.s).background(FlashdanceTheme.colors.status(status), CircleShape))
            BasicText(Wording.status(status), style = style)
        }
        BasicText(deck, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
