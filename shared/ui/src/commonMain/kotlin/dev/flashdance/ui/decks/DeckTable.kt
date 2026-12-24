package dev.flashdance.ui.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Wording
import dev.flashdance.data.DeckListing
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Field
import dev.flashdance.ui.kit.Fills
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Icon
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.OnBack
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.opensMenu
import dev.flashdance.ui.kit.panel
import dev.flashdance.ui.kit.pressable
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.cancel
import dev.flashdance.ui.res.column_cards
import dev.flashdance.ui.res.column_deck
import dev.flashdance.ui.res.create
import dev.flashdance.ui.res.deck_menu
import dev.flashdance.ui.res.deck_name
import dev.flashdance.ui.res.icon_next
import dev.flashdance.ui.res.new_deck
import dev.flashdance.ui.res.state_learning
import dev.flashdance.ui.res.state_new
import dev.flashdance.ui.res.state_review
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** The columns' shares of the width. Cards has none on a tablet. */
private class Columns(
    val deck: Float,
    val new: Float,
    val learning: Float,
    val review: Float,
    val cards: Float?,
    val action: Float,
)

private val desktopColumns = Columns(44f, 11f, 11f, 11f, 11f, 12f)
private val tabletColumns = Columns(42f, 11f, 13f, 12f, null, 22f)

/** What a browser makes of the tablet's shares where they are too narrow for the headings. */
private val tallColumns = Columns(36f, 12f, 17f, 13f, null, 22f)

@Composable
private fun columns() =
    when (FlashdanceTheme.layout) {
        Layout.DESKTOP -> desktopColumns
        Layout.TABLET_TALL -> tallColumns
        else -> tabletColumns
    }

/** The decks with their numbers, on the tablet and the desktop. */
@Composable
internal fun DeckTable(
    decks: List<DeckListing>,
    naming: Boolean,
    actions: DeckActions,
) = Column {
    val columns = columns()
    val faint = FlashdanceTheme.colors.textFaint
    Row(
        Modifier.fillMaxWidth().heightIn(min = FlashdanceTheme.metrics.tableHeader),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            stringResource(Res.string.column_deck),
            Modifier.weight(columns.deck).padding(horizontal = Space.s),
            color = faint,
        )
        Number(stringResource(Res.string.state_new), columns.new, faint)
        Number(stringResource(Res.string.state_learning), columns.learning, faint)
        Number(stringResource(Res.string.state_review), columns.review, faint)
        columns.cards?.let { Number(stringResource(Res.string.column_cards), it, faint) }
        Box(Modifier.weight(columns.action))
    }
    decks.forEach { deck ->
        Rule()
        DeckTableRow(deck, columns, actions)
    }
    if (naming) {
        NewDeckForm(actions, Modifier.padding(start = Space.s, top = Space.m, end = Space.s))
    }
}

@Composable
private fun RowScope.Number(
    text: String,
    share: Float,
    color: Color,
) = Label(
    text,
    Modifier.weight(share).padding(horizontal = Space.s),
    color = color,
    align = TextAlign.End,
)

@Composable
private fun DeckTableRow(
    deck: DeckListing,
    columns: Columns,
    actions: DeckActions,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()

    fun ink(count: Int) = if (count == 0) colors.textFaint else colors.textPrimary
    Row(
        Modifier
            .fillMaxWidth()
            .hoverable(source)
            .opensMenu(stringResource(Res.string.deck_menu)) { actions.onMenu(deck.deck.id, it) }
            .background(if (hovered) colors.washTableRow else colors.washTableRow.copy(alpha = 0f))
            .heightIn(min = metrics.deckRow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            deck.deck.name,
            Modifier
                .weight(columns.deck)
                .padding(start = Space.s + if (deck.isInside) metrics.indent else 0.dp, end = Space.s),
            size = metrics.row,
            color = colors.textPrimary,
            lines = 2,
        )
        Number(deck.counts.new.toString(), columns.new, ink(deck.counts.new))
        Number(deck.counts.learning.toString(), columns.learning, ink(deck.counts.learning))
        Number(deck.counts.review.toString(), columns.review, ink(deck.counts.review))
        columns.cards?.let { Number(deck.cards.toString(), it, colors.textFaint) }
        Box(
            Modifier.weight(columns.action).padding(horizontal = Space.s),
            contentAlignment = Alignment.CenterEnd,
        ) {
            FlashdanceButton(
                Wording.deckAction(deck.counts),
                { actions.onStudy(StudyScope.One(deck.deck.id)) },
                if (FlashdanceTheme.layout ==
                    Layout.DESKTOP
                ) {
                    Modifier
                } else {
                    Modifier.widthIn(min = Metrics.tableButton)
                },
                enabled = deck.counts.total > 0,
                height = metrics.rowControl,
                spoken = Wording.deckActionSpoken(deck.counts, deck.deck.name),
            )
        }
    }
}

/** The decks as one list, on the phone and wherever the table has no room. A tap studies. */
@Composable
internal fun DeckList(
    decks: List<DeckListing>,
    naming: Boolean,
    actions: DeckActions,
) = Column(Modifier.fillMaxWidth().panel()) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    decks.forEach { deck ->
        val source = remember { MutableInteractionSource() }
        val spoken = Wording.deckActionSpoken(deck.counts, deck.deck.name)
        Row(
            Modifier
                .fillMaxWidth()
                .opensMenu(stringResource(Res.string.deck_menu)) { actions.onMenu(deck.deck.id, it) }
                .semantics { contentDescription = spoken }
                .pressable(source, radius = 0.dp) { actions.onStudy(StudyScope.One(deck.deck.id)) }
                .background(Fills(colors.washHover.copy(alpha = 0f), colors.washHover).of(source))
                .heightIn(min = Metrics.listRow - FlashdanceTheme.hairline)
                .padding(
                    start = Metrics.listStart + if (deck.isInside) Metrics.listIndent else 0.dp,
                    end = Space.m,
                ),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(deck.deck.name, Modifier.weight(1f), metrics.row, colors.textPrimary, lines = 2)
            Label(
                Wording.deckDue(deck.counts),
                color = if (deck.counts.total > 0) colors.textMuted else colors.textFaint,
            )
            Icon(Res.drawable.icon_next, Space.l, colors.textFaint)
        }
        Rule()
    }
    if (naming) NewDeckForm(actions, Modifier.padding(Space.s)) else NewDeckRow(actions.onOpenForm)
}

@Composable
private fun NewDeckRow(onOpen: () -> Unit) {
    val colors = FlashdanceTheme.colors
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(source, radius = 0.dp, onClick = onOpen)
            .background(Fills(colors.washHover.copy(alpha = 0f), colors.washHover).of(source))
            .heightIn(min = Metrics.listRow)
            .padding(horizontal = Metrics.listStart),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(stringResource(Res.string.new_deck), size = FlashdanceTheme.metrics.row, color = colors.link)
    }
}

/** The name of a new deck, typed where the deck will stand. */
@Composable
internal fun NewDeckForm(
    actions: DeckActions,
    modifier: Modifier = Modifier,
) = Row(
    Modifier.staysAboveKeyboard().then(modifier).fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Space.s),
    verticalAlignment = Alignment.CenterVertically,
) {
    val name = rememberTextFieldState()
    val label = stringResource(Res.string.deck_name)
    val layout = FlashdanceTheme.layout
    val desktop = layout == Layout.DESKTOP
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OnBack(onBack = actions.onCloseForm)

    fun create() {
        if (name.text.isNotBlank()) actions.onCreate(name.text.toString())
    }
    if (desktop) Label(label, color = FlashdanceTheme.colors.textSecondary)
    Field(
        name,
        label,
        (if (desktop) Modifier.width(Metrics.nameField) else Modifier.weight(1f)).focusRequester(focus),
        placeholder = if (desktop) "" else label,
        onDone = ::create,
    )
    FlashdanceButton(stringResource(Res.string.create), ::create, kind = ButtonKind.PRIMARY)
    // The phone has no room for it: back closes the form.
    if (layout != Layout.PHONE) FlashdanceButton(stringResource(Res.string.cancel), actions.onCloseForm)
}

/** The system only keeps the text itself in sight, and not the rest of the form it stands in. */
@Composable
internal fun Modifier.staysAboveKeyboard(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(keyboard) { requester.bringIntoView() }
    return bringIntoViewRequester(requester)
}
