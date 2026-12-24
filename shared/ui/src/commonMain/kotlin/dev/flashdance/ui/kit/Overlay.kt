package dev.flashdance.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What lies over the whole window: menus and sheets, the last one on top. */
@Stable
class Overlays {
    internal class Layer(
        val content: @Composable () -> Unit,
    )

    internal val layers = mutableStateListOf<Layer>()

    val isEmpty: Boolean get() = layers.isEmpty()
}

val LocalOverlays = staticCompositionLocalOf<Overlays> { error("No OverlayHost") }

/** Draws [content], and over it what [Overlay] is given anywhere inside. */
@Composable
fun OverlayHost(
    overlays: Overlays,
    content: @Composable () -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val below = if (overlays.isEmpty) Modifier else Modifier.semantics { hideFromAccessibility() }
    Box(Modifier.fillMaxSize().then(below)) { content() }
    overlays.layers.forEach { layer -> key(layer) { layer.content() } }
}

/** Shows [content] over the whole window for as long as this is part of the screen. */
@Composable
fun Overlay(content: @Composable () -> Unit) {
    val overlays = LocalOverlays.current
    val latest by rememberUpdatedState(content)
    DisposableEffect(overlays) {
        val layer = Overlays.Layer { latest() }
        overlays.layers += layer
        onDispose { overlays.layers -= layer }
    }
}

/** Runs [onBack] for the system's back, a back swipe and Escape. */
@Composable
internal fun OnBack(
    isEnabled: Boolean = true,
    onBack: () -> Unit,
) = NavigationBackHandler(
    rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = isEnabled,
    onBackCompleted = onBack,
)

/** A click beside the menu or sheet closes it. Screen readers and keys have their own way back. */
private fun Modifier.closes(onClose: () -> Unit) = pointerInput(onClose) { detectTapGestures { onClose() } }

/** Keeps the Tab key inside, and starts there. */
@Composable
private fun Modifier.holdsFocus(): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    return focusRequester(focus)
        .focusProperties { onExit = { cancelFocusChange() } }
        .focusGroup()
}

@Composable
internal fun Modifier.floats(shape: Shape): Modifier =
    dropShadow(
        shape,
        Shadow(radius = Space.l, color = FlashdanceTheme.colors.shadow, offset = DpOffset(0.dp, Space.s)),
    )

/** A question or a small form: a sheet from the bottom on the phone, a panel in the middle elsewhere. */
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    /** Beside the title, for a sheet that has no buttons of its own to close it. */
    closeName: String? = null,
    /**
     * What ends it. They stay in sight below the rest, which scrolls when the keyboard leaves little room.
     */
    buttons: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Overlay {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val safe = LocalSafeArea.current
    OnBack(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.scrim)
            .closes(onClose)
            .padding(top = safe.top),
        contentAlignment = if (phone) Alignment.BottomCenter else Alignment.Center,
    ) {
        val corner = Metrics.panelRadius
        val shape = if (phone) RoundedCornerShape(corner, corner) else RoundedCornerShape(corner)
        val size =
            if (phone) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .widthIn(
                        max = metrics.dialog,
                    ).fillMaxWidth()
            }
        Column(
            size
                .then(if (phone) Modifier.closesBySwipe(onClose) else Modifier)
                .floats(shape)
                .panel(shape = shape)
                // A click on the sheet itself is not one beside it.
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { paneTitle = title }
                .holdsFocus(),
        ) {
            val end = if (phone) maxOf(metrics.page, safe.bottom) else metrics.page
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.page)
                    .padding(top = if (closeName == null) metrics.page else Space.s)
                    .padding(bottom = if (buttons == null) end else Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.l),
            ) {
                if (closeName == null) {
                    Heading(title, size = metrics.row)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Heading(title, Modifier.weight(1f).padding(start = Space.xs), metrics.row)
                        FlashdanceButton(
                            closeName,
                            onClose,
                            kind = ButtonKind.LINK,
                            size = metrics.row,
                            padding = Space.m,
                        )
                    }
                }
                content()
            }
            if (buttons != null) SheetButtons(end, buttons)
        }
    }
}

/** Pulling a sheet down closes it; let go early it springs back. Its content scrolls first. */
@Composable
private fun Modifier.closesBySwipe(onClose: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val pulled = remember { Animatable(0f) }
    val close by rememberUpdatedState(onClose)
    val farEnough = with(LocalDensity.current) { Metrics.swipeCloses.toPx() }
    val swipe =
        remember(farEnough) {
            object : NestedScrollConnection {
                fun pull(by: Float) = scope.launch { pulled.snapTo(maxOf(0f, pulled.value + by)) }

                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y >= 0 || pulled.value == 0f) return Offset.Zero
                    val back = maxOf(available.y, -pulled.value)
                    pull(back)
                    return Offset(0f, back)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                    pull(available.y)
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (pulled.value == 0f) return Velocity.Zero
                    if (pulled.value > farEnough || available.y > farEnough * FLICK) {
                        close()
                    } else {
                        pulled.animateTo(0f)
                    }
                    return available
                }
            }
        }
    return offset { IntOffset(0, pulled.value.roundToInt()) }.nestedScroll(swipe)
}

/** In distances to close by per second. */
private const val FLICK = 8

/** The buttons that end a sheet, [end] above its lower edge. */
@Composable
private fun SheetButtons(
    end: Dp,
    content: @Composable () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        // A pull that begins here moves the sheet too.
        .verticalScroll(rememberScrollState())
        .padding(horizontal = FlashdanceTheme.metrics.page)
        .padding(top = Space.l - Space.s, bottom = end),
    horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
) { content() }

class MenuItem(
    val name: String,
    val danger: Boolean = false,
    /** What holds now, in a menu that chooses between values. It opens in sight. */
    val isChosen: Boolean = false,
    /** Belongs to the one above it, as a deck does to the deck it is in. */
    val isInside: Boolean = false,
    val onChoose: () -> Unit,
)

/** A menu whose corner is at [at], or as near to it as the window has room. */
@Composable
fun Menu(
    title: String,
    at: Offset,
    items: List<MenuItem>,
    onClose: () -> Unit,
) = Overlay {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val shape = RoundedCornerShape(Metrics.panelRadius)
    val safe = LocalSafeArea.current
    OnBack(onBack = onClose)
    Box(Modifier.fillMaxSize().closes(onClose)) {
        Column(
            Modifier
                .layout { measurable, constraints ->
                    val edge = Space.s.roundToPx()
                    val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    val right = constraints.maxWidth - menu.width - edge
                    val bottom = constraints.maxHeight - menu.height - edge - safe.bottom.roundToPx()
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        menu.place(
                            at.x.roundToInt().coerceIn(edge, maxOf(edge, right)),
                            at.y.roundToInt().coerceIn(edge, maxOf(edge, bottom)),
                        )
                    }
                }.floats(shape)
                .panel(fill = colors.bgTrack, line = colors.borderControl)
                .semantics { paneTitle = title }
                .holdsFocus()
                .verticalScroll(rememberScrollState())
                .width(IntrinsicSize.Max)
                .padding(Space.xs),
        ) {
            items.forEach { item -> MenuRow(item, metrics.menuRow, onClose) }
        }
    }
}

@Composable
private fun MenuRow(
    item: MenuItem,
    height: Dp,
    onClose: () -> Unit,
) {
    val colors = FlashdanceTheme.colors
    val source = remember { MutableInteractionSource() }
    val sight = remember { BringIntoViewRequester() }
    if (item.isChosen) LaunchedEffect(sight) { sight.bringIntoView() }
    Row(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(sight)
            .semantics { if (item.isChosen) selected = true }
            .pressable(source) {
                onClose()
                item.onChoose()
            }.background(
                Fills(
                    if (item.isChosen) colors.bgControlSelected else colors.bgTrack.copy(alpha = 0f),
                    colors.bgControlSelected,
                    colors.borderControl,
                ).of(source),
                RoundedCornerShape(Metrics.radius),
            ).heightIn(min = height)
            .padding(horizontal = FlashdanceTheme.metrics.controlPadding)
            .padding(start = if (item.isInside) Space.l else Space.none),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(item.name, color = if (item.danger) colors.danger else colors.textPrimary)
    }
}

/**
 * Opens a menu for the thing this is on, where the finger or pointer is: a long press, the right button,
 * the menu key or Shift+F10, or a screen reader's action called [name].
 */
@Composable
fun Modifier.opensMenu(
    name: String,
    onOpen: (Offset) -> Unit,
): Modifier {
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val open by rememberUpdatedState(onOpen)
    val haptics = LocalHapticFeedback.current

    fun openAt(local: Offset) = place?.takeIf { it.isAttached }?.let { open(it.localToRoot(local)) }

    fun openBelow() = place?.let { openAt(Offset(0f, it.size.height.toFloat())) }
    return onGloballyPositioned { place = it }
        .onKeyEvent {
            val asked = it.key == Key.Menu || (it.key == Key.F10 && it.isShiftPressed)
            if (asked && it.type == KeyEventType.KeyDown) openBelow()
            asked
        }.semantics {
            customActions =
                listOf(
                    CustomAccessibilityAction(name) {
                        openBelow()
                        true
                    },
                )
        }.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type != PointerEventType.Press || !event.buttons.isSecondaryPressed) continue
                    event.changes.forEach { it.consume() }
                    openAt(event.changes.first().position)
                }
            }
        }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type == PointerType.Mouse) return@awaitEachGesture
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForEnd(down) }
                } catch (_: PointerEventTimeoutCancellationException) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    openAt(down.position)
                    // The finger is still down; lifting it must not also press what it is on.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        }
}

/** Until the finger is lifted, moves away, or turns out to be scrolling. */
private suspend fun AwaitPointerEventScope.waitForEnd(down: PointerInputChange) {
    while (true) {
        val finger = awaitPointerEvent(PointerEventPass.Final).changes.find { it.id == down.id } ?: return
        val moved = (finger.position - down.position).getDistance() > viewConfiguration.touchSlop
        // What the finger is on also uses up its coming down, which does not end anything.
        val scrolls = finger.isConsumed && finger.previousPressed
        if (!finger.pressed || moved || scrolls) return
    }
}
