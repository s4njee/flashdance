package dev.flashdance.ui.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.DeckOptions
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import dev.flashdance.data.DeckListing
import dev.flashdance.data.DecksToday
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Field
import dev.flashdance.ui.kit.Fills
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Menu
import dev.flashdance.ui.kit.MenuItem
import dev.flashdance.ui.kit.Sheet
import dev.flashdance.ui.kit.digitsUpTo
import dev.flashdance.ui.kit.pressable
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.cancel
import dev.flashdance.ui.res.create
import dev.flashdance.ui.res.deck_created
import dev.flashdance.ui.res.deck_deleted
import dev.flashdance.ui.res.deck_menu
import dev.flashdance.ui.res.deck_moved
import dev.flashdance.ui.res.deck_name
import dev.flashdance.ui.res.deck_options
import dev.flashdance.ui.res.deck_options_saved
import dev.flashdance.ui.res.deck_renamed
import dev.flashdance.ui.res.delete
import dev.flashdance.ui.res.delete_action
import dev.flashdance.ui.res.delete_empty_text
import dev.flashdance.ui.res.delete_family_text
import dev.flashdance.ui.res.delete_text
import dev.flashdance.ui.res.delete_title
import dev.flashdance.ui.res.move_title
import dev.flashdance.ui.res.move_to
import dev.flashdance.ui.res.move_top
import dev.flashdance.ui.res.new_per_day
import dev.flashdance.ui.res.new_sub_deck
import dev.flashdance.ui.res.new_sub_deck_title
import dev.flashdance.ui.res.options_help
import dev.flashdance.ui.res.options_title
import dev.flashdance.ui.res.rename
import dev.flashdance.ui.res.rename_action
import dev.flashdance.ui.res.rename_title
import dev.flashdance.ui.res.reviews_limit
import dev.flashdance.ui.res.save
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.Uuid

/** What the deck menu goes on to ask. */
internal data class DeckQuestion(
    val kind: Kind,
    val deck: DeckId,
) {
    enum class Kind { SUB_DECK, RENAME, MOVE, OPTIONS, DELETE }

    companion object {
        val saver: Saver<DeckQuestion?, Any> =
            listSaver(
                { question -> question?.let { listOf(it.kind.name, it.deck.value.toString()) }.orEmpty() },
                { DeckQuestion(Kind.valueOf(it[0]), DeckId(Uuid.parse(it[1]))) },
            )
    }
}

/** The decks [deck] could go into; null stands for the top level. Decks go one level deep. */
private fun placesFor(
    deck: DeckListing,
    today: DecksToday,
): List<DeckListing?> {
    val hasDecks = today.decks.any { it.parent == deck.deck.id }
    val others =
        if (hasDecks) {
            emptyList()
        } else {
            today.decks.filter { !it.isInside && it.deck.id != deck.deck.id && it.deck.id != deck.parent }
        }
    return listOf(null).filter { deck.isInside } + others
}

@Composable
internal fun DeckMenu(
    deck: DeckListing,
    today: DecksToday,
    at: Offset,
    onAsk: (DeckQuestion) -> Unit,
    onClose: () -> Unit,
) {
    fun ask(kind: DeckQuestion.Kind) = { onAsk(DeckQuestion(kind, deck.deck.id)) }
    val subDeck =
        MenuItem(stringResource(Res.string.new_sub_deck), onChoose = ask(DeckQuestion.Kind.SUB_DECK))
    val rename = MenuItem(stringResource(Res.string.rename), onChoose = ask(DeckQuestion.Kind.RENAME))
    val move = MenuItem(stringResource(Res.string.move_to), onChoose = ask(DeckQuestion.Kind.MOVE))
    val options = MenuItem(stringResource(Res.string.deck_options), onChoose = ask(DeckQuestion.Kind.OPTIONS))
    val delete =
        MenuItem(stringResource(Res.string.delete), danger = true, onChoose = ask(DeckQuestion.Kind.DELETE))
    val items =
        listOfNotNull(
            subDeck.takeIf { !deck.isInside },
            rename,
            move.takeIf { placesFor(deck, today).isNotEmpty() },
            options,
            delete,
        )
    Menu(stringResource(Res.string.deck_menu), at, items, onClose)
}

@Composable
internal fun DeckSheet(
    question: DeckQuestion,
    deck: DeckListing,
    today: DecksToday,
    model: FlashdanceModel,
    onClose: () -> Unit,
) {
    val id = deck.deck.id
    val name = deck.deck.name

    fun close(change: () -> Unit) {
        onClose()
        change()
    }
    when (question.kind) {
        DeckQuestion.Kind.SUB_DECK ->
            NameSheet(
                stringResource(Res.string.new_sub_deck_title, name),
                "",
                stringResource(Res.string.create),
                onClose,
            ) { close { model.run(Command.CreateDeck(it, id), Res.string.deck_created) } }
        DeckQuestion.Kind.RENAME ->
            NameSheet(
                stringResource(Res.string.rename_title, name),
                name,
                stringResource(Res.string.rename_action),
                onClose,
            ) { close { model.run(Command.RenameDeck(id, it), Res.string.deck_renamed) } }
        DeckQuestion.Kind.MOVE ->
            MoveSheet(stringResource(Res.string.move_title, name), placesFor(deck, today), onClose) {
                close { model.run(Command.MoveDeck(id, it?.deck?.id), Res.string.deck_moved) }
            }
        DeckQuestion.Kind.OPTIONS ->
            OptionsSheet(deck, today, model, onClose) {
                close { model.run(Command.SetDeckOptions(id, it), Res.string.deck_options_saved) }
            }
        DeckQuestion.Kind.DELETE ->
            DeleteSheet(deck, today, onClose) {
                close { model.run(Command.DeleteDeck(id), Res.string.deck_deleted) }
            }
    }
}

@Composable
private fun NameSheet(
    title: String,
    start: String,
    action: String,
    onClose: () -> Unit,
    onDone: (String) -> Unit,
) {
    val name = rememberTextFieldState(start, TextRange(0, start.length))

    fun done() {
        if (name.text.isNotBlank()) onDone(name.text.toString())
    }
    Sheet(
        title,
        onClose,
        buttons = {
            FlashdanceButton(stringResource(Res.string.cancel), onClose)
            FlashdanceButton(action, ::done, kind = ButtonKind.PRIMARY, enabled = name.text.isNotBlank())
        },
    ) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        val label = stringResource(Res.string.deck_name)
        val whole = Modifier.fillMaxWidth().focusRequester(focus)
        Field(name, label, whole, placeholder = label, onDone = ::done)
    }
}

/** The decks something could go into. */
@Composable
internal fun MoveSheet(
    title: String,
    places: List<DeckListing?>,
    onClose: () -> Unit,
    onMove: (DeckListing?) -> Unit,
) = Sheet(
    title,
    onClose,
    buttons = { FlashdanceButton(stringResource(Res.string.cancel), onClose) },
) {
    val colors = FlashdanceTheme.colors
    Column {
        places.forEach { place ->
            val source = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(source) { onMove(place) }
                    .background(
                        Fills(colors.washHover.copy(alpha = 0f), colors.washHover).of(source),
                        RoundedCornerShape(Metrics.radius),
                    ).heightIn(min = FlashdanceTheme.metrics.menuRow)
                    .padding(horizontal = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(
                    place?.deck?.name ?: stringResource(Res.string.move_top),
                    size = FlashdanceTheme.metrics.row,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

private val digits = digitsUpTo(StudySettings.MAX_PER_DAY)

@Composable
private fun OptionsSheet(
    deck: DeckListing,
    today: DecksToday,
    model: FlashdanceModel,
    onClose: () -> Unit,
    onSave: (DeckOptions) -> Unit,
) {
    val own = deck.deck.options
    val new = rememberTextFieldState(own.newPerDay?.toString().orEmpty())
    val reviews = rememberTextFieldState(own.reviewsPerDay?.toString().orEmpty())
    // What an empty field means: the parent's limit, or else the collection's.
    val settings by remember(model) { model.collection.settings() }.collectAsState(null)
    val parent =
        today.decks
            .find { it.deck.id == deck.parent }
            ?.deck
            ?.options
    val usualNew = parent?.newPerDay ?: settings?.newPerDay
    val usualReviews = parent?.reviewsPerDay ?: settings?.reviewsPerDay

    fun save() = onSave(DeckOptions(new.number(), reviews.number()))
    Sheet(
        stringResource(Res.string.options_title, deck.deck.name),
        onClose,
        buttons = {
            FlashdanceButton(stringResource(Res.string.cancel), onClose)
            FlashdanceButton(stringResource(Res.string.save), ::save, kind = ButtonKind.PRIMARY)
        },
    ) {
        Limit(stringResource(Res.string.new_per_day), new, usualNew, ::save)
        Limit(stringResource(Res.string.reviews_limit), reviews, usualReviews, ::save)
        Label(
            stringResource(Res.string.options_help),
            size = FlashdanceTheme.metrics.caption,
            lines = Int.MAX_VALUE,
        )
    }
}

private fun TextFieldState.number(): Int? = text.toString().toIntOrNull()

@Composable
private fun Limit(
    name: String,
    state: TextFieldState,
    usual: Int?,
    onDone: () -> Unit,
) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Space.m),
    verticalAlignment = Alignment.CenterVertically,
) {
    Label(name, Modifier.weight(1f), color = FlashdanceTheme.colors.textSecondary, lines = 2)
    Field(
        state,
        name,
        Modifier.width(Metrics.numberField),
        placeholder = usual?.toString().orEmpty(),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        input = digits,
        onDone = onDone,
    )
}

@Composable
private fun DeleteSheet(
    deck: DeckListing,
    today: DecksToday,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) = Sheet(
    stringResource(Res.string.delete_title, deck.deck.name),
    onClose,
    buttons = {
        FlashdanceButton(stringResource(Res.string.cancel), onClose)
        FlashdanceButton(stringResource(Res.string.delete_action), onDelete, kind = ButtonKind.DANGER)
    },
) {
    val cards = Wording.cards(deck.cards)
    val text =
        when {
            today.decks.any { it.parent == deck.deck.id } ->
                stringResource(
                    Res.string.delete_family_text,
                    cards,
                )
            deck.cards > 0 -> stringResource(Res.string.delete_text, cards)
            else -> stringResource(Res.string.delete_empty_text)
        }
    Label(text, lines = Int.MAX_VALUE)
}
