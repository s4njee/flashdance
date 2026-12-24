package dev.flashdance.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import dev.flashdance.core.Wording
import dev.flashdance.data.BrowseSort
import dev.flashdance.data.CardDetails
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Fills
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Icon
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.ScrollThumb
import dev.flashdance.ui.kit.StateDot
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.column_deck
import dev.flashdance.ui.res.column_due
import dev.flashdance.ui.res.column_front
import dev.flashdance.ui.res.column_interval
import dev.flashdance.ui.res.column_state
import dev.flashdance.ui.res.icon_check
import dev.flashdance.ui.res.select
import dev.flashdance.ui.res.sorted_down
import dev.flashdance.ui.res.sorted_up
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Larger text needs higher rows; all of them are equally high, so any place is found by counting. */
@Composable
private fun Dp.withText(): Dp = this * maxOf(1f, LocalDensity.current.fontScale)

/** A row to press: alone it picks its card, with a key or a long press it selects several. */
@Composable
private fun Modifier.picks(
    model: BrowseModel,
    place: Int,
    card: CardDetails?,
    source: MutableInteractionSource,
): Modifier {
    if (card == null) return this
    val byTouch = FlashdanceTheme.layout != Layout.DESKTOP
    val keys = remember { HeldKeys() }
    val chosen = isPicked(model, place, card)
    return semantics { selected = chosen }
        // The arrow keys go through the list from anywhere, and a ring on one row would be in their way.
        .focusProperties { canFocus = false }
        .pointerHoverIcon(PointerIcon.Hand)
        .pointerInput(keys) {
            awaitPointerEventScope {
                while (true) keys.now = awaitPointerEvent(PointerEventPass.Initial).keyboardModifiers
            }
        }.combinedClickable(
            interactionSource = source,
            indication = null,
            role = Role.Button,
            onLongClickLabel = stringResource(Res.string.select).takeIf { byTouch },
            onLongClick = { model.toggle(place, card, byTouch = true) }.takeIf { byTouch },
            onClick = {
                when {
                    keys.now?.isShiftPressed == true -> model.extendTo(place)
                    keys.now?.isCtrlPressed == true || keys.now?.isMetaPressed == true ->
                        model.toggle(
                            place,
                            card,
                            byTouch = false,
                        )
                    byTouch && model.marks.isNotEmpty() -> model.toggle(place, card, byTouch = true)
                    else -> model.choose(place)
                }
            },
        )
}

/** The keys that were down when the pointer last did something. */
private class HeldKeys {
    var now: PointerKeyboardModifiers? = null
}

private fun isPicked(
    model: BrowseModel,
    place: Int,
    card: CardDetails?,
): Boolean = if (model.marks.isEmpty()) place == model.at else card?.card?.id in model.marks

// --- phone and tablet

/** The list on touch: a panel that scrolls on a phone, plain rows beside the card on a tablet. */
@Composable
internal fun BoxScope.TouchRows(
    model: BrowseModel,
    view: BrowseView,
) {
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val metrics = FlashdanceTheme.metrics
    val safe = LocalSafeArea.current
    val padding =
        if (phone) {
            PaddingValues(safe.left + metrics.page, Space.hair / 2, safe.right + metrics.page, Space.xxl)
        } else {
            PaddingValues(Space.s)
        }
    val height = metrics.cardRow.withText()
    LazyColumn(Modifier.fillMaxSize(), model.list, padding) {
        items(view.size, key = { it }) { place ->
            val card = view.row(place)
            TouchRow(
                model,
                view,
                place,
                card,
                if (phone) Modifier.pieceOfPanel(place == 0, place == view.size - 1) else Modifier,
                height,
            )
        }
    }
    ScrollThumb(model.list, Modifier.align(Alignment.CenterEnd))
}

@Composable
private fun TouchRow(
    model: BrowseModel,
    view: BrowseView,
    place: Int,
    card: CardDetails?,
    modifier: Modifier,
    height: Dp,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val marked = card != null && card.card.id in model.marks
    // The phone shows the card at hand in a sheet and so has none in the list.
    val chosen = marked || (FlashdanceTheme.layout != Layout.PHONE && isPicked(model, place, card))
    val source = remember { MutableInteractionSource() }
    val fills = if (chosen) Fills(colors.bgControlHover) else Fills(Color.Transparent, colors.washHover)
    val shape =
        if (FlashdanceTheme.layout ==
            Layout.PHONE
        ) {
            RectangleShape
        } else {
            RoundedCornerShape(Metrics.radius)
        }
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .picks(model, place, card, source)
            .background(fills.of(source), shape)
            .padding(horizontal = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (card == null) return@Row
        if (marked) {
            Box(Modifier.size(metrics.dot).wrapContentSize(unbounded = true)) {
                Icon(Res.drawable.icon_check, Space.l, colors.textPrimary)
            }
        } else {
            StateDot(card.card.status)
        }
        Column(Modifier.weight(1f)) {
            Label(
                oneLine(Wording.listed(card.note, card.card.id.ord)),
                size = metrics.row,
                color = colors.textPrimary,
            )
            Label("${Wording.status(card.card.status)} · ${card.deckName}", size = metrics.help)
        }
        Label(Wording.due(card.card, view.today), size = metrics.help)
    }
}

/** One row of a bordered panel whose rows are made one by one: the corners are at the first and last. */
@Composable
private fun Modifier.pieceOfPanel(
    isFirst: Boolean,
    isLast: Boolean,
): Modifier {
    val colors = FlashdanceTheme.colors
    val line = FlashdanceTheme.hairline
    return clipToBounds().drawBehind {
        val width = line.toPx()
        val corner = Metrics.panelRadius.toPx()
        // Beyond the row's own edge, where it is cut off, the panel goes on.
        val above = if (isFirst) 0f else corner * 2
        val below = if (isLast) 0f else corner * 2
        val at = Offset(width / 2, width / 2 - above)
        val whole = Size(size.width - width, size.height - width + above + below)
        drawRoundRect(colors.bgApp, at, whole, CornerRadius(corner))
        drawRoundRect(colors.borderDefault, at, whole, CornerRadius(corner), Stroke(width))
        if (!isLast) {
            drawRect(
                colors.borderRow,
                Offset(width, size.height - width),
                Size(size.width - 2 * width, width),
            )
        }
    }
}

/** A card's text may have several lines; in a list they follow each other. */

internal fun oneLine(text: String): String = text.lineSequence().joinToString(" ") { it.trim() }

// --- desktop

/** The columns with their share of the width, in the order of the design. */
internal enum class CardColumn(
    val title: StringResource,
    val sort: BrowseSort,
    val share: Float,
) {
    FRONT(Res.string.column_front, BrowseSort.FRONT, 40f),
    DECK(Res.string.column_deck, BrowseSort.DECK, 17f),
    STATE(Res.string.column_state, BrowseSort.STATUS, 14f),
    DUE(Res.string.column_due, BrowseSort.DUE, 14f),
    INTERVAL(Res.string.column_interval, BrowseSort.INTERVAL, 15f),
}

/** The desktop's table. Its header stays, and it scrolls sideways when the window is narrow. */
@Composable
internal fun CardTable(
    model: BrowseModel,
    view: BrowseView,
    empty: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxOf(maxWidth, Metrics.cardTable)
    val height = FlashdanceTheme.metrics.cardRow.withText()
    Box(Modifier.horizontalScroll(rememberScrollState())) {
        Column(Modifier.width(width).padding(horizontal = Space.s)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = FlashdanceTheme.metrics.tableHeader),
                verticalAlignment = Alignment.CenterVertically,
            ) { CardColumn.entries.forEach { ColumnHead(model, it, Modifier.weight(it.share)) } }
            Rule()
            if (view.size == 0) {
                empty()
            } else {
                LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(bottom = Space.s)) {
                    items(view.size, key = { it }) { place -> TableRow(model, view, place, height) }
                }
            }
        }
    }
    if (view.size > 0) {
        ScrollThumb(
            model.list,
            Modifier.align(Alignment.CenterEnd).padding(top = FlashdanceTheme.metrics.tableHeader),
        )
    }
}

@Composable
private fun ColumnHead(
    model: BrowseModel,
    column: CardColumn,
    modifier: Modifier,
) {
    val chosen = model.sort == column.sort
    val name = stringResource(column.title)
    val spoken =
        when {
            !chosen -> null
            model.isDescending -> stringResource(Res.string.sorted_down, name)
            else -> stringResource(Res.string.sorted_up, name)
        }
    Box(modifier) {
        FlashdanceButton(
            sortName(model, column, name),
            { model.sortBy(column.sort) },
            kind = if (chosen) ButtonKind.BARE else ButtonKind.FAINT,
            weight = if (chosen) FontWeight.Medium else FontWeight.Normal,
            padding = Space.s,
            spoken = spoken,
        )
    }
}

/** The name of a column, with an arrow at the one that sorts. */
internal fun sortName(
    model: BrowseModel,
    column: CardColumn,
    name: String,
): String =
    when {
        model.sort != column.sort -> name
        model.isDescending -> "$name ↓"
        else -> "$name ↑"
    }

@Composable
private fun TableRow(
    model: BrowseModel,
    view: BrowseView,
    place: Int,
    height: Dp,
) {
    val card = view.row(place)
    val colors = FlashdanceTheme.colors
    val chosen = isPicked(model, place, card)
    val source = remember { MutableInteractionSource() }
    // Faint text is hard to read on the lighter ground of the chosen row.
    val faint = if (chosen) colors.textMuted else colors.textFaint
    val fills = if (chosen) Fills(colors.bgControlHover) else Fills(Color.Transparent, colors.washTableRow)
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .picks(model, place, card, source)
            .background(fills.of(source), RoundedCornerShape(Metrics.radius)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (card == null) return@Row
        val front = if (chosen) colors.textPrimary else colors.textMuted
        val cell = Modifier.padding(horizontal = Space.s)
        Label(
            oneLine(Wording.listed(card.note, card.card.id.ord)),
            cell.weight(CardColumn.FRONT.share),
            color = front,
        )
        Label(card.deckName, cell.weight(CardColumn.DECK.share), color = faint)
        Row(
            cell.weight(CardColumn.STATE.share),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StateDot(card.card.status)
            Label(Wording.status(card.card.status))
        }
        Label(Wording.due(card.card, view.today), cell.weight(CardColumn.DUE.share), color = faint)
        Label(
            Wording.interval(card.card.state),
            cell.weight(CardColumn.INTERVAL.share),
            color = faint,
        )
    }
}
