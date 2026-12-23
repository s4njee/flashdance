package dev.recto.sync

import dev.recto.core.CardId
import dev.recto.core.CardState
import dev.recto.core.Change
import dev.recto.core.Deck
import dev.recto.core.DeckId
import dev.recto.core.DeckOptions
import dev.recto.core.Media
import dev.recto.core.MediaId
import dev.recto.core.Note
import dev.recto.core.NoteContent
import dev.recto.core.NoteId
import dev.recto.core.Review
import dev.recto.core.ReviewId
import dev.recto.core.Setting
import dev.recto.core.Stamp
import dev.recto.data.code
import dev.recto.data.dayOf
import dev.recto.data.gradeOf
import dev.recto.data.kindOf
import dev.recto.data.mediaSideOf
import dev.recto.data.mediaTypeOf
import dev.recto.data.phaseOf
import kotlinx.serialization.Serializable
import kotlin.time.Instant
import kotlin.uuid.Uuid

/*
 * Changes as they are written in files. Files outlive versions: a name or a number here never changes its
 * meaning, and whatever an older Recto must not overlook needs a higher ChangeFile.FORMAT.
 */

/** One line of a file; one of its parts is there. */
@Serializable
internal class Line(
    val deck: WireDeck? = null,
    val note: WireNote? = null,
    val flags: WireFlags? = null,
    val review: WireReview? = null,
    val setting: WireSetting? = null,
)

@Serializable
internal class WireDeck(
    val id: String,
    val parent: String? = null,
    val name: String,
    val position: Int = 0,
    val new: Int? = null,
    val reviews: Int? = null,
    val deleted: Boolean = false,
    val at: Long,
    val by: Long,
)

@Serializable
internal class WireNote(
    val id: String,
    val deck: String,
    val kind: Int = 0,
    val front: String,
    val back: String = "",
    val hint: String = "",
    val tags: String = "",
    val media: List<WireMedia> = emptyList(),
    val deleted: Boolean = false,
    val at: Long,
    val by: Long,
)

@Serializable
internal class WireMedia(
    val side: Int = 0,
    val type: Int,
    val id: String,
    val bytes: Int,
)

@Serializable
internal class WireFlags(
    val note: String,
    val ord: Int = 0,
    val suspended: Boolean = false,
    val removed: Boolean = false,
    val position: Int = 0,
    val at: Long,
    val by: Long,
)

@Serializable
internal class WireReview(
    val id: String,
    val note: String,
    val ord: Int = 0,
    val grade: Int? = null,
    val phase: Int = 0,
    val interval: Int = 0,
    val after: WireState,
    val took: Int = 0,
    val day: Int,
    val undone: Boolean = false,
    /** When it was given; the time of its last change is only written when that is another. */
    val at: Long,
    val by: Long,
    val changedAt: Long? = null,
    val changedBy: Long? = null,
)

@Serializable
internal class WireState(
    val phase: Int = 0,
    val step: Int = 0,
    val interval: Int = 0,
    val date: Int? = null,
    val time: Long? = null,
    val ease: Int = CardState.START_EASE,
    val lapses: Int = 0,
    val reps: Int = 0,
)

@Serializable
internal class WireSetting(
    val key: String,
    val value: String? = null,
    val at: Long,
    val by: Long,
)

private fun Uuid.text() = toHexString()

private fun String.uuid() = Uuid.parseHex(this)

internal fun Change.line(): Line =
    when (this) {
        is Change.OfDeck -> Line(deck = deck.wire())
        is Change.OfNote -> Line(note = note.wire())
        is Change.OfFlags ->
            Line(
                flags =
                    WireFlags(
                        card.note.value.text(),
                        card.ord,
                        suspended,
                        removed,
                        position,
                        stamp.time,
                        stamp.device,
                    ),
            )
        is Change.OfReview -> Line(review = review.wire())
        is Change.OfSetting ->
            Line(setting = WireSetting(setting.key, setting.value, stamp.time, stamp.device))
    }

/** Null for something this version does not know. */
internal fun Line.change(): Change? =
    when {
        deck != null -> Change.OfDeck(deck.deck())
        note != null -> Change.OfNote(note.note())
        flags != null ->
            with(flags) {
                Change.OfFlags(
                    CardId(NoteId(note.uuid()), ord),
                    suspended,
                    removed,
                    position,
                    Stamp(at, by),
                )
            }
        review != null -> Change.OfReview(review.review())
        setting != null -> with(setting) { Change.OfSetting(Setting(key, value, Stamp(at, by))) }
        else -> null
    }

private fun Deck.wire() =
    WireDeck(
        id = id.value.text(),
        parent = parent?.value?.text(),
        name = name,
        position = position,
        new = options.newPerDay,
        reviews = options.reviewsPerDay,
        deleted = deleted,
        at = changed.time,
        by = changed.device,
    )

private fun WireDeck.deck() =
    Deck(
        id = DeckId(id.uuid()),
        parent = parent?.let { DeckId(it.uuid()) },
        name = name,
        position = position,
        options = DeckOptions(new, reviews),
        deleted = deleted,
        changed = Stamp(at, by),
    )

private fun Note.wire() =
    WireNote(
        id = id.value.text(),
        deck = content.deck.value.text(),
        kind = content.kind.code,
        front = content.front,
        back = content.back,
        hint = content.hint,
        tags = content.tags,
        media = content.media.map { WireMedia(it.side.code, it.type.code, it.id.value, it.bytes) },
        deleted = deleted,
        at = changed.time,
        by = changed.device,
    )

private fun WireNote.note() =
    Note(
        id = NoteId(id.uuid()),
        content =
            NoteContent(
                DeckId(deck.uuid()),
                kindOf(kind),
                front,
                back,
                hint,
                tags,
                media.map { Media(mediaSideOf(it.side), mediaTypeOf(it.type), MediaId(it.id), it.bytes) },
            ),
        deleted = deleted,
        changed = Stamp(at, by),
    )

private fun Review.wire() =
    WireReview(
        id = id.value.text(),
        note = card.note.value.text(),
        ord = card.ord,
        grade = grade?.code,
        phase = phaseBefore.code,
        interval = intervalBefore,
        after = after.wire(),
        took = tookMs,
        day = day.code,
        undone = undone,
        at = answered.time,
        by = answered.device,
        changedAt = changed.time.takeIf { changed != answered },
        changedBy = changed.device.takeIf { changed != answered },
    )

private fun WireReview.review(): Review {
    val answered = Stamp(at, by)
    return Review(
        id = ReviewId(id.uuid()),
        card = CardId(NoteId(note.uuid()), ord),
        grade = grade?.let(::gradeOf),
        phaseBefore = phaseOf(phase),
        intervalBefore = interval,
        after = after.state(),
        tookMs = took,
        day = dayOf(day),
        undone = undone,
        answered = answered,
        changed = if (changedAt != null && changedBy != null) Stamp(changedAt, changedBy) else answered,
    )
}

private fun CardState.wire() =
    WireState(phase.code, step, intervalDays, dueDate?.code, dueAt?.epochSeconds, ease, lapses, reps)

private fun WireState.state() =
    CardState(
        phase = phaseOf(phase),
        step = step,
        intervalDays = interval,
        dueDate = date?.let(::dayOf),
        dueAt = time?.let(Instant::fromEpochSeconds),
        ease = ease,
        lapses = lapses,
        reps = reps,
    )
