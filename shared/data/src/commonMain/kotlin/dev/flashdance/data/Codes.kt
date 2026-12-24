package dev.flashdance.data

import dev.flashdance.core.Card
import dev.flashdance.core.CardId
import dev.flashdance.core.CardPhase
import dev.flashdance.core.CardState
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Deck
import dev.flashdance.core.DeckId
import dev.flashdance.core.DeckOptions
import dev.flashdance.core.Grade
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.Note
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteId
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Pile
import dev.flashdance.core.Review
import dev.flashdance.core.ReviewId
import dev.flashdance.core.SearchText
import dev.flashdance.core.Setting
import dev.flashdance.core.Stamp
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/*
 * Between `core`'s model and the rows. The numbers are written in people's files and in SQL: they
 * never change meaning.
 */

val CardPhase.code: Int
    get() =
        when (this) {
            CardPhase.NEW -> 0
            CardPhase.LEARNING -> 1
            CardPhase.REVIEW -> 2
        }

/** In the order Browse sorts them. */
internal val CardStatus.code: Int
    get() =
        when (this) {
            CardStatus.LEARNING -> 0
            CardStatus.NEW -> 1
            CardStatus.REVIEW -> 2
            CardStatus.SUSPENDED -> 3
        }

val NoteKind.code: Int
    get() =
        when (this) {
            NoteKind.BASIC -> 0
            NoteKind.REVERSED -> 1
            NoteKind.CLOZE -> 2
        }

val Grade.code: Int
    get() =
        when (this) {
            Grade.AGAIN -> 0
            Grade.HARD -> 1
            Grade.GOOD -> 2
            Grade.EASY -> 3
        }

val MediaSide.code: Int
    get() =
        when (this) {
            MediaSide.FRONT -> 0
            MediaSide.BACK -> 1
            MediaSide.HINT -> 2
        }

val MediaType.code: Int
    get() =
        when (this) {
            MediaType.JPEG -> 0
            MediaType.PNG -> 1
            MediaType.GIF -> 2
            MediaType.WEBP -> 3
            MediaType.MP3 -> 4
            MediaType.AAC -> 5
            MediaType.WAV -> 6
            MediaType.FLAC -> 7
            MediaType.OGG -> 8
        }

private val mediaSides = MediaSide.entries.associateBy { it.code }
private val mediaTypes = MediaType.entries.associateBy { it.code }
private val phases = CardPhase.entries.associateBy { it.code }
private val statuses = CardStatus.entries.associateBy { it.code }
private val kinds = NoteKind.entries.associateBy { it.code }
private val grades = Grade.entries.associateBy { it.code }

/** A code this version does not know means the file is damaged, or was written by a newer Flashdance. */
private fun <T> Map<Int, T>.decode(code: Int): T = this[code] ?: throw UnreadableRow("Unknown code $code")

internal class UnreadableRow(
    message: String,
) : Exception(message)

internal fun statusOf(code: Int): CardStatus = statuses.decode(code)

/** The files that sync exchanges hold the same numbers. */
fun phaseOf(code: Int): CardPhase = phases.decode(code)

fun kindOf(code: Int): NoteKind = kinds.decode(code)

fun gradeOf(code: Int): Grade = grades.decode(code)

fun mediaSideOf(code: Int): MediaSide = mediaSides.decode(code)

fun mediaTypeOf(code: Int): MediaType = mediaTypes.decode(code)

internal val Pile.code: Int
    get() =
        when (this) {
            Pile.OUTGOING -> 0
            Pile.WAITING -> 1
        }

val LocalDate.code: Int get() = toEpochDays().toInt()

fun dayOf(code: Int): LocalDate = LocalDate.fromEpochDays(code)

internal fun Stamp.columns() = StampColumns(time, device)

internal fun StampColumns.stamp() = Stamp(stamp, by)

internal fun CardState.columns() =
    ScheduleColumns(
        phase = phase.code,
        step = step,
        intervalDays = intervalDays,
        dueDate = dueDate?.code,
        dueAt = dueAt?.epochSeconds,
        ease = ease,
        lapses = lapses,
        reps = reps,
    )

internal fun ScheduleColumns.state() =
    CardState(
        phase = phases.decode(phase),
        step = step,
        intervalDays = intervalDays,
        dueDate = dueDate?.let(::dayOf),
        dueAt = dueAt?.let(Instant::fromEpochSeconds),
        ease = ease,
        lapses = lapses,
        reps = reps,
    )

internal fun Deck.row() =
    DeckRow(
        id = id.value,
        parentId = parent?.value,
        name = name,
        position = position,
        newPerDay = options.newPerDay,
        reviewsPerDay = options.reviewsPerDay,
        deleted = deleted,
        changed = changed.columns(),
    )

internal fun DeckRow.deck() =
    Deck(
        id = DeckId(id),
        parent = parentId?.let(::DeckId),
        name = name,
        position = position,
        options = DeckOptions(newPerDay, reviewsPerDay),
        deleted = deleted,
        changed = changed.stamp(),
    )

internal fun Note.row() =
    NoteRow(
        id = id.value,
        deckId = content.deck.value,
        kind = content.kind.code,
        front = content.front,
        back = content.back,
        hint = content.hint,
        tags = content.tags,
        searchText = SearchText.of(content),
        deleted = deleted,
        changed = changed.columns(),
        media = content.media.lines(),
    )

/** A line each: side, type, length and id. */
private fun List<Media>.lines() =
    joinToString("\n") { "${it.side.code} ${it.type.code} ${it.bytes} ${it.id.value}" }

/** Reads the column `media` of a note. */
internal fun mediaOf(lines: String): List<Media> =
    if (lines.isEmpty()) {
        emptyList()
    } else {
        lines.split('\n').map { line ->
            val parts = line.split(' ')
            val id = parts.getOrNull(3)?.takeIf(MediaId::isId) ?: throw UnreadableRow("Unknown media")
            Media(
                side = mediaSideOf(parts[0].toIntOrNull() ?: -1),
                type = mediaTypeOf(parts[1].toIntOrNull() ?: -1),
                id = MediaId(id),
                bytes = parts[2].toIntOrNull() ?: throw UnreadableRow("Unknown length"),
            )
        }
    }

internal fun NoteRow.content() =
    NoteContent(
        deck = DeckId(deckId),
        kind = kinds.decode(kind),
        front = front,
        back = back,
        hint = hint,
        tags = tags,
        media = mediaOf(media),
    )

internal fun NoteRow.note() = Note(NoteId(id), content(), deleted, changed.stamp())

internal fun Card.row() =
    CardRow(
        noteId = id.note.value,
        ord = id.ord,
        deckId = deck.value,
        schedule = state.columns(),
        suspended = suspended,
        removed = removed,
        position = position,
        flagsChanged = flagsChanged.columns(),
        live = live,
        status = status.code,
        sortText = sortText,
    )

internal fun CardRow.card() =
    Card(
        id = CardId(NoteId(noteId), ord),
        deck = DeckId(deckId),
        state = schedule.state(),
        suspended = suspended,
        removed = removed,
        position = position,
        live = live,
        sortText = sortText,
        flagsChanged = flagsChanged.stamp(),
    )

internal fun Review.row() =
    ReviewRow(
        id = id.value,
        noteId = card.note.value,
        ord = card.ord,
        grade = grade?.code,
        phaseBefore = phaseBefore.code,
        intervalBefore = intervalBefore,
        after = after.columns(),
        tookMs = tookMs,
        day = day.code,
        undone = undone,
        answered = answered.columns(),
        changed = changed.columns(),
    )

internal fun ReviewRow.review() =
    Review(
        id = ReviewId(id),
        card = CardId(NoteId(noteId), ord),
        grade = grade?.let { grades.decode(it) },
        phaseBefore = phases.decode(phaseBefore),
        intervalBefore = intervalBefore,
        after = after.state(),
        tookMs = tookMs,
        day = dayOf(day),
        undone = undone,
        answered = answered.stamp(),
        changed = changed.stamp(),
    )

internal fun Setting.row() = SettingRow(key, value, changed.columns())

internal fun SettingRow.setting() = Setting(key, value, changed.stamp())
