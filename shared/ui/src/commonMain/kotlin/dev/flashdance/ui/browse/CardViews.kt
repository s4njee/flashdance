package dev.flashdance.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.flashdance.core.NoteId
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Tags
import dev.flashdance.core.Wording
import dev.flashdance.data.CardDetails
import dev.flashdance.data.DecksToday
import dev.flashdance.ui.add.forCards
import dev.flashdance.ui.add.tagKeyboard
import dev.flashdance.ui.card.CardPanel
import dev.flashdance.ui.card.StillCard
import dev.flashdance.ui.decks.MoveSheet
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Field
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Sheet
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.add_tag
import dev.flashdance.ui.res.add_tag_action
import dev.flashdance.ui.res.add_tag_title
import dev.flashdance.ui.res.cancel
import dev.flashdance.ui.res.card
import dev.flashdance.ui.res.clear_selection
import dev.flashdance.ui.res.delete_card
import dev.flashdance.ui.res.done
import dev.flashdance.ui.res.edit
import dev.flashdance.ui.res.fact_ease
import dev.flashdance.ui.res.fact_lapses
import dev.flashdance.ui.res.field_tags
import dev.flashdance.ui.res.move_cards_title
import dev.flashdance.ui.res.move_to_deck
import dev.flashdance.ui.res.suspend
import dev.flashdance.ui.res.unsuspend
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.layout.Layout as Arrange

/** What several cards at once can be asked about. */
enum class BrowseQuestion { MOVE, TAG }

/** Beside the list: the card at hand, or what can be done with the selected ones. */
@Composable
internal fun DetailPane(
    model: BrowseModel,
    card: CardDetails,
    onEdit: (NoteId) -> Unit,
    modifier: Modifier = Modifier,
    /** Under the list instead: low and wide, so the card has the rest beside it. */
    isBelow: Boolean = false,
) = BoxWithConstraints(modifier) {
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val edge = if (desktop) Space.l else Space.xxl
    if (model.marks.isNotEmpty()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(edge),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            Heading(Wording.selected(model.count), size = FlashdanceTheme.metrics.row)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) { SeveralActions(model) }
            FlashdanceButton(
                stringResource(Res.string.clear_selection),
                model::clearMarks,
                kind = ButtonKind.QUIET,
                padding = if (desktop) Space.s else Space.m,
            )
        }
        return@BoxWithConstraints
    }
    val height = maxHeight
    // Another card starts at the top of its text.
    key(card.card.id) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (desktop) {
                val panel = @Composable { modifier: Modifier ->
                    val face = card.face
                    if (face != null) CardPanel(face, StillCard.DESKTOP_BROWSE, modifier)
                }
                val rest = @Composable {
                    Facts(card, model)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        verticalArrangement = Arrangement.spacedBy(Space.s),
                    ) { CardButtons(model, card, onEdit, Modifier) }
                }
                if (isBelow) {
                    Row(Modifier.padding(edge), horizontalArrangement = Arrangement.spacedBy(Space.l)) {
                        panel(Modifier.weight(1f))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.l)) {
                            rest()
                        }
                    }
                } else {
                    Column(Modifier.padding(edge), verticalArrangement = Arrangement.spacedBy(Space.l)) {
                        panel(Modifier)
                        rest()
                    }
                }
            } else {
                FilledTo(height - edge * 2, Space.xxl, Modifier.padding(edge), {
                    CardPanel(card.face ?: return@FilledTo, StillCard.TABLET_BROWSE)
                }) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xxl)) {
                        Facts(card, model)
                        CardActions { CardButtons(model, card, onEdit, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** [above] is as high as [height] leaves it over [below], or higher when it needs to be. */
@Composable
private fun FilledTo(
    height: Dp,
    gap: Dp,
    modifier: Modifier,
    above: @Composable () -> Unit,
    below: @Composable () -> Unit,
) = Arrange(
    content = {
        Box(propagateMinConstraints = true) { above() }
        Box(propagateMinConstraints = true) { below() }
    },
    modifier = modifier,
) { (first, second), constraints ->
    val foot = second.measure(constraints.copy(minHeight = 0))
    val start = height.roundToPx() - foot.height - gap.roundToPx()
    val head = first.measure(constraints.copy(minHeight = maxOf(0, start)))
    val under = head.height + gap.roundToPx()
    layout(constraints.maxWidth, under + foot.height) {
        head.place(0, 0)
        foot.place(0, under)
    }
}

/** The phone's card, over the list it came from. */
@Composable
internal fun CardSheet(
    model: BrowseModel,
    card: CardDetails,
    onEdit: (NoteId) -> Unit,
) = Sheet(stringResource(Res.string.card), model::close, closeName = stringResource(Res.string.done)) {
    CardPanel(card.face ?: return@Sheet, StillCard.PHONE_SHEET)
    Facts(card, model, Modifier.padding(horizontal = Space.xs))
    CardActions { CardButtons(model, card, onEdit, Modifier.weight(1f), Metrics.bigButton) }
}

@Composable
private fun CardActions(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s), content = content)

@Composable
private fun CardButtons(
    model: BrowseModel,
    card: CardDetails,
    onEdit: (NoteId) -> Unit,
    modifier: Modifier,
    height: Dp = FlashdanceTheme.metrics.control,
) {
    val padding = if (FlashdanceTheme.layout == Layout.DESKTOP) Space.m else Space.s
    FlashdanceButton(
        stringResource(Res.string.edit),
        { onEdit(card.card.id.note) },
        modifier,
        height = height,
        padding = padding,
    )
    FlashdanceButton(suspendName(model), model::suspendOrNot, modifier, height = height, padding = padding)
    FlashdanceButton(
        stringResource(Res.string.delete_card),
        model::delete,
        modifier,
        kind = ButtonKind.DANGER,
        height = height,
        padding = padding,
    )
}

@Composable
private fun suspendName(model: BrowseModel) =
    stringResource(if (model.suspends) Res.string.suspend else Res.string.unsuspend)

/** What can be done with all selected cards. */
@Composable
internal fun SeveralActions(model: BrowseModel) {
    FlashdanceButton(suspendName(model), model::suspendOrNot)
    FlashdanceButton(stringResource(Res.string.move_to_deck), { model.question = BrowseQuestion.MOVE })
    FlashdanceButton(stringResource(Res.string.add_tag), { model.question = BrowseQuestion.TAG })
    FlashdanceButton(stringResource(Res.string.delete_card), model::delete, kind = ButtonKind.DANGER)
}

@Composable
private fun Facts(
    card: CardDetails,
    model: BrowseModel,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val settings by model.settings.collectAsState()
    Fact(stringResource(Res.string.field_tags), card.note.tags.ifEmpty { Wording.NOTHING })
    Fact(stringResource(Res.string.fact_ease), Wording.ease(card.card.state.ease))
    Fact(
        stringResource(Res.string.fact_lapses),
        Wording.lapses(card.card.state, settings ?: StudySettings()),
    )
}

@Composable
private fun Fact(
    name: String,
    value: String,
) = Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Space.s)) {
    val colors = FlashdanceTheme.colors
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    Label(name, Modifier.width(Metrics.factName), color = if (desktop) colors.textFaint else colors.textMuted)
    Label(value, Modifier.weight(1f), color = colors.textPrimary, lines = Int.MAX_VALUE)
}

// --- questions about several cards

@Composable
internal fun BrowseSheet(
    question: BrowseQuestion,
    model: BrowseModel,
    decks: DecksToday,
) {
    val close = { model.question = null }
    val cards = Wording.cards(model.count)
    when (question) {
        BrowseQuestion.MOVE ->
            MoveSheet(
                stringResource(Res.string.move_cards_title, cards),
                decks.forCards(null),
                close,
            ) { deck ->
                close()
                if (deck != null) model.moveTo(deck.deck.id, deck.deck.name)
            }
        BrowseQuestion.TAG ->
            TagSheet(stringResource(Res.string.add_tag_title, cards), model, close) {
                close()
                model.addTag(it)
            }
    }
}

@Composable
private fun TagSheet(
    title: String,
    model: BrowseModel,
    onClose: () -> Unit,
    onDone: (String) -> Unit,
) {
    val tag = rememberTextFieldState()
    val isOne = Tags.split(tag.text.toString()).isNotEmpty()

    fun done() {
        if (isOne) onDone(tag.text.toString())
    }
    Sheet(
        title,
        onClose,
        buttons = {
            FlashdanceButton(stringResource(Res.string.cancel), onClose)
            FlashdanceButton(
                stringResource(Res.string.add_tag_action),
                ::done,
                kind = ButtonKind.PRIMARY,
                enabled = isOne,
            )
        },
    ) {
        val focus = remember { FocusRequester() }
        var known by remember { mutableStateOf<List<String>>(emptyList()) }
        LaunchedEffect(Unit) {
            focus.requestFocus()
            known = model.tags()
        }
        val name = stringResource(Res.string.field_tags)
        val whole = Modifier.fillMaxWidth().focusRequester(focus)
        Field(tag, name, whole, keyboard = tagKeyboard, onDone = ::done)
        val completions = Tags.completions(tag.text.toString(), known, COMPLETIONS)
        if (completions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                completions.forEach {
                    FlashdanceButton(it, {
                        tag.setTextAndPlaceCursorAtEnd(Tags.complete(tag.text.toString(), it))
                        focus.requestFocus()
                    }, padding = Space.m)
                }
            }
        }
    }
}

private const val COMPLETIONS = 5
