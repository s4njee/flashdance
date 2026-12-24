package dev.flashdance.core

import kotlinx.datetime.LocalDate
import kotlin.jvm.JvmInline
import kotlin.time.Instant
import kotlin.uuid.Uuid

@JvmInline
value class DeckId(
    val value: Uuid,
)

@JvmInline
value class NoteId(
    val value: Uuid,
)

@JvmInline
value class ReviewId(
    val value: Uuid,
)

/**
 * A card is its note and its place in it: 0 forward and 1 reverse, or the gap's index. It has no id of
 * its own, so two devices that make the same card make one card.
 */
data class CardId(
    val note: NoteId,
    val ord: Int,
) : Comparable<CardId> {
    /** The same number on every device, for choices that must not differ between them. */
    val seed: Long get() = note.value.toLongs { high, low -> high xor low } xor ord.toLong()

    /** Ids carry the time they were made, so this is the order the cards were made in. */
    override fun compareTo(other: CardId): Int =
        note.value.compareTo(other.note.value).takeIf { it != 0 } ?: ord.compareTo(other.ord)
}

/** Limits a deck sets for itself; null leaves it to its parent, then to the collection. */
data class DeckOptions(
    val newPerDay: Int? = null,
    val reviewsPerDay: Int? = null,
)

data class Deck(
    val id: DeckId,
    val parent: DeckId?,
    val name: String,
    val position: Int,
    val options: DeckOptions,
    val deleted: Boolean,
    val changed: Stamp,
)

enum class NoteKind { BASIC, REVERSED, CLOZE }

/** What a person types. */
data class NoteContent(
    val deck: DeckId,
    val kind: NoteKind,
    val front: String,
    val back: String = "",
    /** The muted line under the answer. */
    val hint: String = "",
    val tags: String = "",
    /** In the order they are shown and played. */
    val media: List<Media> = emptyList(),
) {
    /** The Add and Save rule. A picture or a sound can be asked and answered without a word. */
    val isComplete: Boolean
        get() =
            if (kind == NoteKind.CLOZE) {
                Cloze.hasGap(front)
            } else {
                has(front, MediaSide.FRONT) && has(back, MediaSide.BACK)
            }

    private fun has(
        text: String,
        side: MediaSide,
    ) = text.isNotBlank() || media.any { it.side == side }

    /** As it is kept: trimmed, tags in one form, and no answer beside a cloze. */
    fun tidied(): NoteContent =
        copy(
            front = front.trim(),
            back = if (kind == NoteKind.CLOZE) "" else back.trim(),
            hint = hint.trim(),
            tags = Tags.normalise(tags),
            media = media.distinct(),
        )

    /** The places of the cards this note makes. */
    val places: IntRange
        get() =
            when (kind) {
                NoteKind.BASIC -> 0..0
                NoteKind.REVERSED -> 0..1
                NoteKind.CLOZE -> 0 until Cloze.parse(front).count { it is ClozeSegment.Gap }
            }
}

data class Note(
    val id: NoteId,
    val content: NoteContent,
    val deleted: Boolean,
    val changed: Stamp,
)

enum class CardPhase { NEW, LEARNING, REVIEW }

/** What the scheduler works on: a card without its words. */
data class CardState(
    val phase: CardPhase,
    /** Which learning step the card is on. */
    val step: Int,
    val intervalDays: Int,
    /** For a review: a calendar date, so it means the same day on every device. */
    val dueDate: LocalDate?,
    /** For a learning card. Whole seconds. */
    val dueAt: Instant?,
    /** In thousandths: 2500 is 250 %. */
    val ease: Int,
    val lapses: Int,
    val reps: Int,
) {
    companion object {
        const val START_EASE = 2500
        val NEW = CardState(CardPhase.NEW, 0, 0, null, null, START_EASE, 0, 0)
    }
}

/** The state a person sees. Suspended hides the others. In the order Browse sorts them. */
enum class CardStatus { LEARNING, NEW, REVIEW, SUSPENDED }

data class Card(
    val id: CardId,
    /** Follows the note. */
    val deck: DeckId,
    /** A copy of what the latest live review led to. */
    val state: CardState,
    val suspended: Boolean = false,
    /** Deleted on its own, while its note keeps other cards. */
    val removed: Boolean = false,
    /** Which new cards come first; equal ones come in the order they were made. */
    val position: Int = 0,
    /** Follows the note: false when the note is deleted or no longer makes this card. */
    val live: Boolean,
    /** What Browse sorts by. Follows the note. */
    val sortText: String,
    /** The last change to [suspended], [removed] or [position]. */
    val flagsChanged: Stamp,
) {
    val status: CardStatus
        get() =
            when {
                suspended -> CardStatus.SUSPENDED
                state.phase == CardPhase.NEW -> CardStatus.NEW
                state.phase == CardPhase.LEARNING -> CardStatus.LEARNING
                else -> CardStatus.REVIEW
            }
}

enum class Grade { AGAIN, HARD, GOOD, EASY }

/**
 * A row of the review log. A card's state is what its latest row that is not undone led to, so rows
 * are never removed and only [undone] ever changes.
 */
data class Review(
    val id: ReviewId,
    val card: CardId,
    /** Null for a schedule that was set, by an import or a reset, and not earned by an answer. */
    val grade: Grade?,
    val phaseBefore: CardPhase,
    val intervalBefore: Int,
    val after: CardState,
    val tookMs: Int,
    /** The study day the person was in, which no later change of time zone moves. */
    val day: LocalDate,
    val undone: Boolean,
    val answered: Stamp,
    val changed: Stamp,
) {
    /** Whether it is one of the "reviews per day". */
    val counts: Boolean get() = grade != null && !undone
}

/** One of the collection's settings. A null value is the default. */
data class Setting(
    val key: String,
    val value: String?,
    val changed: Stamp,
)
