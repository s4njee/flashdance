package dev.flashdance.core

/** Every change to a collection. [Editor] carries one out and says which command takes it back. */
sealed interface Command {
    data class Answer(
        val card: CardId,
        val grade: Grade,
        val tookMs: Int,
    ) : Command

    data class AddNote(
        val content: NoteContent,
    ) : Command

    /** Changing the kind or the gaps adds cards, or puts away those the note no longer makes. */
    data class EditNote(
        val note: NoteId,
        val content: NoteContent,
    ) : Command

    data class MoveNotes(
        val notes: List<NoteId>,
        val deck: DeckId,
    ) : Command

    data class SetTags(
        val tags: Map<NoteId, String>,
    ) : Command

    /** Puts [tag] behind the tags each note has. */
    data class AddTag(
        val notes: List<NoteId>,
        val tag: String,
    ) : Command

    /** Deletes each card, and its note with it when that was the last one. */
    data class DeleteCards(
        val cards: List<CardId>,
    ) : Command

    data class SetSuspended(
        val cards: List<CardId>,
        val suspended: Boolean,
    ) : Command

    /** Gives cards a schedule without an answer: an import, or starting them again. */
    data class SetSchedules(
        val schedules: Map<CardId, CardState>,
    ) : Command

    data class CreateDeck(
        val name: String,
        val parent: DeckId? = null,
        /** Chosen beforehand when notes are added to it in the same command. */
        val id: DeckId? = null,
    ) : Command

    data class RenameDeck(
        val deck: DeckId,
        val name: String,
    ) : Command

    data class MoveDeck(
        val deck: DeckId,
        val parent: DeckId?,
    ) : Command

    data class SetDeckOptions(
        val deck: DeckId,
        val options: DeckOptions,
    ) : Command

    /** Deletes the deck, those inside it, and all their notes. */
    data class DeleteDeck(
        val deck: DeckId,
    ) : Command

    data class ChangeSettings(
        val settings: StudySettings,
    ) : Command

    /** All of them, in order, or none. */
    data class Several(
        val commands: List<Command>,
    ) : Command

    /** The same, for what came out of a file. */
    data class Import(
        val commands: List<Command>,
    ) : Command

    // The rest exist to take others back.

    data class SetUndone(
        val reviews: List<ReviewId>,
        val undone: Boolean,
    ) : Command

    data class SetNotesDeleted(
        val notes: List<NoteId>,
        val deleted: Boolean,
    ) : Command

    data class SetCardsRemoved(
        val cards: List<CardId>,
        val removed: Boolean,
    ) : Command

    data class SetDecksDeleted(
        val decks: List<DeckId>,
        val deleted: Boolean,
    ) : Command

    data class PutSettings(
        val rows: Map<String, String?>,
    ) : Command
}

/** Why a command was not carried out. The collection is as it was. */
enum class Refusal {
    /** What it was about is not there, perhaps because another device deleted it. */
    GONE,

    /** The note lacks a front, an answer or a gap, or a deck or tag its name. */
    INCOMPLETE,

    /** Decks go one level deep. */
    TOO_DEEP,

    /** A setting is outside what it can be. */
    OUT_OF_RANGE,
}

class Refused(
    val reason: Refusal,
) : Exception(reason.name)

/** What a command did. */
data class Done(
    /** Takes it back; null when nothing changed. */
    val undo: Command?,
    /** The cards it made, changed or deleted, for the message and the selection. */
    val cards: List<CardId> = emptyList(),
    /** For an answer: what was logged. */
    val review: Review? = null,
    /** For a new deck. */
    val deck: DeckId? = null,
)

/** The commands that take back the last changes, newest last. It lives only as long as the app. */
data class UndoStack(
    private val entries: List<Entry> = emptyList(),
    /** How many changes were ever made. It never goes down, so a number belongs to one change. */
    val made: Long = 0,
) {
    data class Entry(
        /** What was done, so the message can name it. */
        val command: Command,
        val undo: Command,
        /** Higher than that of every change before it. */
        val number: Long,
    )

    val last: Entry? get() = entries.lastOrNull()

    fun push(
        command: Command,
        undo: Command,
    ) = UndoStack((entries + Entry(command, undo, made + 1)).takeLast(DEPTH), made + 1)

    fun pop() = UndoStack(entries.dropLast(1), made)

    /** After another collection has taken this one's place. */
    fun cleared() = UndoStack(emptyList(), made)

    companion object {
        const val DEPTH = 50
    }
}
