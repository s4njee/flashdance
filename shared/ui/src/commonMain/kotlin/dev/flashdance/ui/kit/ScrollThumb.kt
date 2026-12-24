package dev.flashdance.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/** The list measured in pixels. [height] is that of the track the thumb runs in. */
private class Track(
    list: LazyListState,
    height: Int,
    least: Float,
) {
    private val info = list.layoutInfo
    private val row = info.visibleItemsInfo.firstOrNull()?.size ?: 0
    private val window =
        (info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding)
            .toFloat()
    private val whole = row.toFloat() * info.totalItemsCount
    private val hidden = whole - window

    val length =
        if (whole >
            0
        ) {
            (height * window / whole).coerceIn(minOf(least, height.toFloat()), height.toFloat())
        } else {
            0f
        }
    val room = height - length
    val top =
        if (hidden > 0) {
            val scrolled = list.firstVisibleItemIndex.toFloat() * row + list.firstVisibleItemScrollOffset
            (scrolled / hidden).coerceIn(0f, 1f) * room
        } else {
            0f
        }

    fun isLongerThan(windows: Float) = row > 0 && whole > window * windows

    fun goTo(
        list: LazyListState,
        top: Float,
    ) {
        if (room <= 0 || row == 0) return
        val to = top / room * hidden
        list.requestScrollToItem((to / row).toInt(), (to % row).roundToInt())
    }
}

/**
 * Where the window is in a long list whose rows are all equally high, and a way to pull it through. The
 * desktop always shows it; on touch it comes with scrolling and goes a moment later. Screen readers and
 * keys move the list itself.
 */
@Composable
fun ScrollThumb(
    list: LazyListState,
    modifier: Modifier = Modifier,
) {
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    // On touch a short list is quicker to swipe than to grab.
    val isLong by remember(list, desktop) {
        derivedStateOf { Track(list, 0, 0f).isLongerThan(if (desktop) 1f else LONG) }
    }
    if (!isLong) return
    val source = remember { MutableInteractionSource() }
    val dragged by source.collectIsDraggedAsState()
    val hovered by source.collectIsHoveredAsState()
    var shown by remember { mutableStateOf(desktop) }
    LaunchedEffect(list.isScrollInProgress, dragged, desktop) {
        if (desktop || list.isScrollInProgress || dragged) {
            shown = true
        } else {
            delay(STAYS)
            shown = false
        }
    }
    val alpha = animateFloatAsState(if (shown) 1f else 0f, tween(FADE_MS))
    val isGone by remember { derivedStateOf { alpha.value == 0f } }
    if (!shown && isGone) return
    val least = with(LocalDensity.current) { Metrics.touch.toPx() }
    var height by remember { mutableIntStateOf(0) }
    var pulled by remember { mutableFloatStateOf(0f) }
    val state =
        rememberDraggableState { by ->
            val track = Track(list, height, least)
            pulled = (pulled + by).coerceIn(0f, track.room)
            track.goTo(list, pulled)
        }
    val colors = FlashdanceTheme.colors
    Box(
        modifier
            .fillMaxHeight()
            .width(if (desktop) Space.m else Space.xxl)
            .onSizeChanged { height = it.height },
    ) {
        Box(
            Modifier
                // Read here and not above, so that scrolling only moves it.
                .layout { measurable, constraints ->
                    val track = Track(list, constraints.maxHeight, least)
                    val size = track.length.roundToInt()
                    val thumb = measurable.measure(constraints.copy(minHeight = size, maxHeight = size))
                    layout(thumb.width, constraints.maxHeight) {
                        thumb.place(0, (if (dragged) pulled else track.top).roundToInt())
                    }
                }.fillMaxWidth()
                .hoverable(source)
                .draggable(
                    state,
                    Orientation.Vertical,
                    interactionSource = source,
                    startDragImmediately = true,
                    onDragStarted = { pulled = Track(list, height, least).top },
                ).graphicsLayer { this.alpha = alpha.value }
                .padding(start = if (desktop) Space.xs else Space.l, end = Space.xs)
                .padding(vertical = Space.hair)
                .background(
                    if (dragged ||
                        hovered
                    ) {
                        colors.textDisabled
                    } else {
                        colors.borderControl
                    },
                    CircleShape,
                ),
        )
    }
}

/** In heights of the window. */
private const val LONG = 4f
private const val FADE_MS = 150
private val STAYS = 1.seconds
