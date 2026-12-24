package dev.flashdance.ui.add

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import dev.flashdance.core.Cloze
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Media
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Refusal
import dev.flashdance.core.Tags
import dev.flashdance.core.Wording
import dev.flashdance.data.DecksToday
import dev.flashdance.data.NoteDetails
import dev.flashdance.data.Outcome
import dev.flashdance.data.getOrNull
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.app.Message
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.card_saved
import dev.flashdance.ui.res.card_saved_over
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

/** The form for a new card, or for the note that [place] names. */
class FormModel(
    private val app: FlashdanceModel,
    val place: Place,
    private val scope: CoroutineScope,
) {
    private val note = (place as? Place.Edit)?.note
    val isEditing: Boolean get() = note != null

    val front = TextFieldState()
    val back = TextFieldState()
    val hint = TextFieldState()
    val tags = TextFieldState()

    var kind by mutableStateOf(NoteKind.BASIC)

    var deck by mutableStateOf(app.lastDeck)
        private set

    /** What is being edited, as it was; null for a new card. */
    private var original by mutableStateOf<NoteDetails?>(null)

    /** The tags that stayed in the form after the last card, which leaving it does not lose. */
    private var keptTags by mutableStateOf("")

    /** False until the note to edit has been read. */
    var isReady by mutableStateOf(!isEditing)
        private set

    /** The deck that already holds a card with this front. */
    var duplicate by mutableStateOf<String?>(null)
        private set

    /** How many studied cards a save would lose; above 0 while the person is asked about them. */
    var losing by mutableStateOf(0)
        private set

    /** Goes up when a card has been added and the form is ready for the next. */
    var added by mutableStateOf(0)
        private set

    /** The edit is saved, or its note is gone: there is nothing left to do here. */
    var isFinished by mutableStateOf(false)
        private set

    var knownTags by mutableStateOf<List<String>>(emptyList())
        private set

    private var isSaving = false

    /** The system ended the app and brought back what had been typed. */
    private var isRestored = false

    private val fields = listOf(front, back, hint, tags)

    private val jobs =
        listOf(
            scope.launch { load() },
            scope.launch { knownTags = app.collection.tags().getOrNull() ?: emptyList() },
            scope.launch { watchForDuplicates() },
        )

    private suspend fun load() {
        val id = note ?: return
        val outcome = app.collection.note(id)
        val found = outcome.getOrNull()
        if (found == null) {
            app.report(if (outcome is Outcome.Success) Outcome.No(Refusal.GONE) else outcome)
            isFinished = true
            return
        }
        original = found
        if (!isRestored) fill(found.content)
        isReady = true
    }

    private fun fill(content: NoteContent) {
        kind = content.kind
        deck = content.deck
        front.setTextAndPlaceCursorAtEnd(content.front)
        back.setTextAndPlaceCursorAtEnd(content.back)
        hint.setTextAndPlaceCursorAtEnd(content.hint)
        tags.setTextAndPlaceCursorAtEnd(content.tags)
        forgetTyping()
    }

    private suspend fun watchForDuplicates() =
        snapshotFlow { front.text.toString() }.collectLatest { text ->
            if (text.isBlank()) {
                duplicate = null
            } else {
                delay(TYPING)
                duplicate = app.collection.duplicateOf(text, note).getOrNull()
            }
        }

    /** Reversed is a way to make two cards at once: for new ones, and for a note that was made with it. */
    val kinds: List<NoteKind>
        get() =
            NoteKind.entries.filter {
                it != NoteKind.REVERSED || !isEditing || original?.content?.kind == NoteKind.REVERSED
            }

    /** The note's pictures and sounds, which the form only names, and must not lose. */
    val media: List<Media> get() = original?.content?.media.orEmpty()

    private val content: NoteContent?
        get() =
            deck?.let {
                NoteContent(
                    deck = it,
                    kind = kind,
                    front = front.text.toString(),
                    back = back.text.toString(),
                    hint = hint.text.toString(),
                    tags = tags.text.toString(),
                    media = media,
                )
            }

    val canSave: Boolean get() = isReady && content?.isComplete == true

    /** Something would be lost by leaving. */
    val isDirty: Boolean
        get() {
            if (!isReady || isFinished) return false
            val old = original ?: return typed.any { it.text.isNotBlank() } || !Tags.same(tags, keptTags)
            return content?.tidied() != old.content.tidied()
        }

    private val typed get() = listOf(front, back, hint)

    private fun Tags.same(
        field: TextFieldState,
        text: String,
    ) = normalise(field.text.toString()) == normalise(text)

    fun choose(deck: DeckId) {
        this.deck = deck
    }

    /** The deck chosen may have gone meanwhile, and at first there is none. */
    fun settleOn(decks: DecksToday) {
        if (isReady &&
            decks.decks.none { it.deck.id == deck }
        ) {
            deck =
                decks
                    .forCards(null)
                    .firstOrNull()
                    ?.deck
                    ?.id
        }
    }

    fun hideSelection() =
        front.edit {
            val made = Cloze.wrap(toString(), selection.min, selection.max)
            replace(0, length, made.text)
            selection = TextRange(made.start, made.end)
        }

    val completions: List<String>
        get() = Tags.completions(tags.text.toString(), knownTags, COMPLETIONS)

    fun complete(tag: String) = tags.setTextAndPlaceCursorAtEnd(Tags.complete(tags.text.toString(), tag))

    /** Adds the card, or saves the note. Losing cards that have been studied has to be [confirmed]. */
    fun save(confirmed: Boolean = false) {
        val content = content?.takeIf { canSave } ?: return
        if (isSaving || isFinished) return
        isSaving = true
        losing = 0
        scope.launch {
            try {
                if (isEditing) saveNote(content, confirmed) else add(content)
            } finally {
                isSaving = false
            }
        }
    }

    fun keepCards() {
        losing = 0
    }

    private suspend fun saveNote(
        content: NoteContent,
        confirmed: Boolean,
    ) {
        val id = note ?: return
        // Read again: its cards may have been studied since the form was opened.
        val now = app.collection.note(id).getOrNull()
        val lost = now?.studiedCardsLost(content).orEmpty()
        if (lost.isNotEmpty() && !confirmed) {
            losing = lost.size
            return
        }
        val outcome = app.collection.run(Command.EditNote(id, content))
        if (app.report(outcome)) {
            isFinished = true
            // Another device may have changed it since. What was typed here holds, and undo brings that back.
            val isOver = now != null && now.content != original?.content && now.content != content.tidied()
            val said = if (isOver) Res.string.card_saved_over else Res.string.card_saved
            app.say(outcome.getOrNull()?.undo?.let { Message(getString(said), undo = true) })
        }
    }

    private suspend fun add(content: NoteContent) {
        val outcome = app.collection.run(Command.AddNote(content))
        if (!app.report(outcome)) return
        val cards = outcome.getOrNull()?.cards.orEmpty()
        val name =
            app.decks.value
                ?.decks
                ?.find { it.deck.id == content.deck }
                ?.deck
                ?.name
                .orEmpty()
        app.lastDeck = content.deck
        cards.firstOrNull()?.let(app.browse::prefer)
        typed.forEach { it.setTextAndPlaceCursorAtEnd("") }
        keptTags = content.tidied().tags
        tags.setTextAndPlaceCursorAtEnd(keptTags)
        forgetTyping()
        app.say(Message(Wording.cardsAdded(cards.size, name), undo = true))
        added++
        knownTags = app.collection.tags().getOrNull() ?: knownTags
    }

    /** Undoing in a field goes no further back than this; beyond it, undo takes back the last change. */
    @OptIn(ExperimentalFoundationApi::class)
    private fun forgetTyping() = fields.forEach { it.undoState.clearHistory() }

    @OptIn(ExperimentalFoundationApi::class)
    val canUndoTyping: Boolean get() = fields.any { it.undoState.canUndo }

    // --- kept by the system while the app is away

    internal fun draft(): List<String>? =
        if (isReady) {
            listOf(kind.name, deck?.value?.toString().orEmpty(), keptTags) + fields.map { it.text.toString() }
        } else {
            null
        }

    internal fun restore(draft: List<String>) {
        // Only the interface was made again, and what is here is as new.
        if (isRestored || original != null || typed.any { it.text.isNotEmpty() }) return
        isRestored = true
        kind = NoteKind.valueOf(draft[0])
        deck = draft[1].takeIf { it.isNotEmpty() }?.let { DeckId(Uuid.parse(it)) }
        keptTags = draft[2]
        fields.zip(draft.drop(KEPT)).forEach { (field, text) -> field.setTextAndPlaceCursorAtEnd(text) }
        forgetTyping()
    }

    fun close() = jobs.forEach { it.cancel() }

    private companion object {
        val TYPING = 250.milliseconds
        const val COMPLETIONS = 5

        /** What a draft holds before the text of the fields. */
        const val KEPT = 3
    }
}

/** The decks cards are put in: those without decks inside them, and [current] whatever it is. */
internal fun DecksToday.forCards(current: DeckId?) =
    decks.filter { deck -> deck.deck.id == current || decks.none { it.parent == deck.deck.id } }
