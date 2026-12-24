package dev.flashdance.io

import dev.flashdance.core.CardId
import dev.flashdance.core.Change
import dev.flashdance.core.Clock
import dev.flashdance.core.CollectionStore
import dev.flashdance.core.Command
import dev.flashdance.core.Deck
import dev.flashdance.core.DeckId
import dev.flashdance.core.DeckOptions
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaKind
import dev.flashdance.core.Note
import dev.flashdance.core.NoteId
import dev.flashdance.core.NoteKind
import dev.flashdance.core.ReviewId
import dev.flashdance.core.Stamp
import dev.flashdance.core.StudySettings
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.MediaStore
import dev.flashdance.data.Outcome
import dev.flashdance.data.problemOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import kotlin.uuid.Uuid

/** What an Anki package brings, and what of it cannot come along. */
data class AnkiReport(
    /** Notes that are added. */
    val added: Int = 0,
    val cards: Int = 0,
    val reviews: Int = 0,
    /** The names of the decks they go to, and how many notes to each. */
    val decks: Map<String, Int> = emptyMap(),
    /** Notes that were imported before, and stay as they are now. */
    val there: Int = 0,
    /** Of those, the ones that had no pictures and sounds, and get the package's. */
    val illustrated: Int = 0,
    /** Notes left out: too long, or with nothing to ask or to answer. */
    val empty: Int = 0,
    val pictures: Int = 0,
    val sounds: Int = 0,
    /** What these pictures and sounds take together. */
    val mediaBytes: Long = 0,
    /**
     * Pictures and sounds left out: they are not in the package, or nothing that Flashdance shows or plays.
     */
    val media: Int = 0,
    /** Notes whose formulas are there as their source. */
    val formulas: Int = 0,
    /** Clozes in which several gaps were one card, and are now one each. */
    val split: Int = 0,
    /** Cards left out of the notes that are added: pictures and sounds aside, they ask or answer nothing. */
    val otherCards: Int = 0,
    /** Notes with words in fields that no card shows, which are left out. */
    val hidden: Int = 0,
    /** Kinds of cards that say the same on both sides, for the person to choose what they ask. */
    val sameSides: List<AnkiSameSides> = emptyList(),
) {
    /** An import would change something. */
    val isNew: Boolean get() = added > 0 || illustrated > 0
}

/**
 * Imports `.apkg` files. A note keeps the same id however often its package is imported, so a second time
 * adds only what is new, and never touches what was changed here since.
 */
class AnkiImport(
    private val files: FileSystem,
    /** A folder for the unpacked database, which is removed again. */
    private val scratch: Path,
    private val media: MediaStore,
    private val clock: Clock = Clock.System,
    private val limits: AnkiLimits = AnkiLimits(),
    private val newId: () -> Uuid = Uuid::generateV7,
) {
    /** Does all of the import but the writing. [sides] are what [AnkiReport.sameSides] asked for. */
    suspend fun look(
        file: Path,
        collection: FlashdanceCollection,
        withSchedule: Boolean = true,
        sides: Map<AnkiCardKind, AnkiSides> = emptyMap(),
        progress: (Float) -> Unit = {},
    ): ImportOutcome<AnkiReport> =
        run(file, withSchedule, sides, null, progress) { conversion ->
            collection.reading { conversion.run(this) {} }
        }

    /** In one transaction, which the person can undo. A backup beforehand is the caller's to make. */
    suspend fun import(
        file: Path,
        collection: FlashdanceCollection,
        withSchedule: Boolean = true,
        sides: Map<AnkiCardKind, AnkiSides> = emptyMap(),
        progress: (Float) -> Unit = {},
    ): ImportOutcome<AnkiReport> =
        run(file, withSchedule, sides, media, progress) { conversion ->
            collection.merge(conversion::undo) { take -> conversion.run(this, take) }
        }

    private suspend fun run(
        file: Path,
        withSchedule: Boolean,
        sides: Map<AnkiCardKind, AnkiSides>,
        store: MediaStore?,
        progress: (Float) -> Unit,
        block: suspend (Conversion) -> Outcome<Unit>,
    ): ImportOutcome<AnkiReport> =
        withContext(Dispatchers.Default) {
            try {
                AnkiFile.open(files, file, scratch, limits) { unpacked ->
                    val conversion = Conversion(unpacked, withSchedule, sides, store, progress)
                    val outcome = block(conversion)
                    conversion.bad?.let { throw it }
                    when (outcome) {
                        is Outcome.Success -> ImportOutcome.Done(conversion.report)
                        is Outcome.Failure -> ImportOutcome.Failed(outcome.problem)
                        is Outcome.No -> error("A merge is never refused")
                    }
                }
            } catch (e: BadPackage) {
                when (e.reason) {
                    BadPackage.Reason.UNREADABLE -> ImportOutcome.Unreadable
                    BadPackage.Reason.TOO_LARGE -> ImportOutcome.TooLarge
                }
            } catch (e: okio.IOException) {
                ImportOutcome.Failed(problemOf(e))
            }
        }

    private inner class Conversion(
        private val source: AnkiFile,
        private val withSchedule: Boolean,
        private val sides: Map<AnkiCardKind, AnkiSides>,
        store: MediaStore?,
        private val progress: (Float) -> Unit,
    ) {
        var report = AnkiReport()
            private set

        /** The storage takes every error for its own, so this one is kept to be told apart. */
        var bad: BadPackage? = null
            private set

        private val attachments = Attachments(source.media, store, limits)
        private val notes = mutableListOf<NoteId>()

        /** Notes that got pictures and sounds, as they were. */
        private val illustrated = mutableListOf<Note>()
        private val decks = mutableListOf<DeckId>()

        fun undo(): Command? =
            if (notes.isEmpty() && illustrated.isEmpty()) {
                null
            } else {
                Command.Several(
                    listOfNotNull(
                        Command.SetNotesDeleted(notes, true).takeIf { notes.isNotEmpty() },
                        Command.SetDecksDeleted(decks, true).takeIf { decks.isNotEmpty() },
                    ) + illustrated.map { Command.EditNote(it.id, it.content) },
                )
            }

        suspend fun run(
            store: CollectionStore,
            take: suspend (List<Change>) -> Unit,
        ) = try {
            all(store, take)
        } catch (e: BadPackage) {
            bad = e
            throw e
        }

        private suspend fun all(
            store: CollectionStore,
            take: suspend (List<Change>) -> Unit,
        ) {
            val stamp = store.clock().next(clock.now())
            val settings = StudySettings.fromRows(store.settings().associate { it.key to it.value })
            val schedule =
                AnkiSchedule(
                    source.created,
                    settings,
                    settings.days.moment(clock),
                    clock.zone(),
                    stamp,
                ) { time, name -> ReviewId(id(time, name)) }
            val written = fieldsWithText()
            val types = source.types()
            val layouts = types.mapValues { (id, type) -> AnkiLayout(type) { it in written[id].orEmpty() } }
            val kinds = LinkedHashMap<AnkiCardKind, SameSides>()
            // Of the package only: one that was chosen for another file does not fit.
            val chosen =
                sides
                    .filter { (kind, it) ->
                        val fields = types[kind.type]?.fields?.indices ?: IntRange.EMPTY
                        it.question in fields && it.answer in fields
                    }.entries
                    .groupBy({ it.key.type }, { it.key.ord to it.value })
                    .mapValues { (_, all) -> all.toMap() }
            val places = Places(source.decks(), store.decks(), stamp)
            var done = 0
            pages { page ->
                val cards = source.cards(page)
                val reviews = if (withSchedule) source.reviews(cards.values.flatten()) else emptyMap()
                val converted =
                    page.map { note ->
                        val made =
                            layouts[note.type]?.let {
                                note.convert(
                                    it,
                                    cards[note.id].orEmpty(),
                                    limits,
                                    chosen[note.type].orEmpty(),
                                    attachments::find,
                                )
                            }
                        made?.sameSides?.forEach { (ord, isSame) ->
                            val kind = AnkiCardKind(note.type, ord)
                            kinds
                                .getOrPut(kind) { SameSides(kind, types.getValue(note.type)) }
                                .count(isSame) { made.texts }
                        }
                        note to made.takeIf { note.id in cards }
                    }
                store.expect(
                    converted.flatMap { (note, made) ->
                        made?.notes.orEmpty().map { note.idOf(it) }
                    },
                )
                val changes = mutableListOf<Change>()
                converted.forEach { (note, made) ->
                    val own = cards[note.id].orEmpty()
                    val (there, new) =
                        made?.notes.orEmpty().partition { store.note(note.idOf(it))?.deleted == false }
                    report =
                        report.copy(
                            there = report.there + there.size,
                            empty = report.empty + if (made?.notes.isNullOrEmpty()) 1 else 0,
                        )
                    there.forEach { part ->
                        val note = store.note(note.idOf(part)) ?: return@forEach
                        if (note.content.media.isNotEmpty() || part.media.isEmpty()) return@forEach
                        // From before Flashdance had pictures and sounds. The words may have been changed
                        // since.
                        illustrated += note
                        changes +=
                            Change.OfNote(
                                note.copy(content = note.content.copy(media = part.media), changed = stamp),
                            )
                        report = report.with(part.media).copy(illustrated = report.illustrated + 1)
                    }
                    new.forEach { part ->
                        val id = note.idOf(part)
                        val home = own.find { it.ord in part.ords } ?: own.first()
                        val deck = places.of(home.deck, changes)
                        changes +=
                            Change.OfNote(Note(id, part.inDeck(deck, note.tags), deleted = false, stamp))
                        changes += cards(id, part, own, reviews, schedule, stamp)
                        notes += id
                        count(part, places.name(deck))
                    }
                    if (made != null && new.isNotEmpty()) count(made, own)
                }
                take(changes)
                done += page.size
                progress(done.toFloat() / maxOf(1, source.noteCount))
            }
            report = report.copy(sameSides = kinds.values.mapNotNull { it.found() })
        }

        /** Goes through all notes, some at a time. */
        private suspend fun pages(block: suspend (List<AnkiNote>) -> Unit) {
            var last = Long.MIN_VALUE
            while (true) {
                currentCoroutineContext().ensureActive()
                val page = source.notes(last, TOGETHER)
                if (page.isEmpty()) break
                // In a damaged index the same ones could come again and again.
                val ids = page.map { it.id }
                if (ids.first() <= last || ids.zipWithNext().any { (a, b) -> a >= b }) {
                    throw BadPackage(BadPackage.Reason.UNREADABLE)
                }
                last = ids.last()
                block(page)
            }
        }

        /** For each note type, the fields that hold more than pictures and sounds in any of its notes. */
        private suspend fun fieldsWithText(): Map<Long, Set<Int>> {
            val found = HashMap<Long, MutableSet<Int>>()
            pages { page ->
                page.forEach { note ->
                    val known = found.getOrPut(note.type) { HashSet() }
                    note.fields.forEachIndexed { n, field ->
                        if (n !in known &&
                            field.isNotEmpty() &&
                            plainText(field).text.isNotEmpty()
                        ) {
                            known += n
                        }
                    }
                }
            }
            return found
        }

        /** Further cards that are notes of their own here have ids of their own. */
        private fun AnkiNote.idOf(part: ConvertedNote): NoteId {
            val ord = part.ords.first()
            val isMain = part.kind == NoteKind.CLOZE || ord == 0
            return NoteId(id(id, if (isMain) guid else "$guid/$ord"))
        }

        private fun count(
            note: ConvertedNote,
            deck: String,
        ) {
            report =
                report.with(note.media).copy(
                    added = report.added + 1,
                    cards = report.cards + note.ords.size,
                    decks = report.decks + (deck to (report.decks[deck] ?: 0) + 1),
                    split = report.split + if (note.isSplit) 1 else 0,
                )
        }

        private val counted = HashSet<MediaId>()

        /** Each file once, however many notes have it. */
        private fun AnkiReport.with(media: List<Media>): AnkiReport {
            val new = media.filter { counted.add(it.id) }
            return copy(
                pictures = pictures + new.count { it.type.kind == MediaKind.PICTURE },
                sounds = sounds + new.count { it.type.kind == MediaKind.SOUND },
                mediaBytes = mediaBytes + new.sumOf { it.bytes.toLong() },
            )
        }

        private fun count(
            made: Conversions,
            cards: List<AnkiCard>,
        ) {
            val used = made.notes.flatMap { it.ords }.toSet()
            report =
                report.copy(
                    media = report.media + made.media,
                    formulas = report.formulas + if (made.hasFormulas) 1 else 0,
                    otherCards = report.otherCards + cards.count { it.ord !in used },
                    hidden = report.hidden + if (made.hasHidden) 1 else 0,
                )
        }

        private fun cards(
            note: NoteId,
            converted: ConvertedNote,
            cards: List<AnkiCard>,
            reviews: Map<Long, List<AnkiReview>>,
            schedule: AnkiSchedule,
            stamp: Stamp,
        ): List<Change> {
            val byOrd = cards.associateBy { it.ord }
            val used = HashSet<Int>()
            return converted.ords.flatMapIndexed { place, ord ->
                val id = CardId(note, place)
                val card = byOrd[ord]
                when {
                    // Deleted in Anki, while the other direction stayed.
                    card == null && converted.kind == NoteKind.REVERSED ->
                        listOf(Change.OfFlags(id, suspended = false, removed = true, position = 0, stamp))
                    card == null -> emptyList()
                    else -> {
                        val isSuspended = withSchedule && card.queue == SUSPENDED
                        val position =
                            if (card.type ==
                                0
                            ) {
                                card.due.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
                            } else {
                                0
                            }
                        val flags =
                            Change
                                .OfFlags(id, isSuspended, removed = false, position, stamp)
                                .takeIf { isSuspended || position != 0 }
                        // Of gaps that shared a card the first has its past; all of them have its schedule.
                        val past = if (used.add(ord)) reviews[card.id].orEmpty() else emptyList()
                        val log = if (withSchedule) schedule.of(card, id, past) else emptyList()
                        report = report.copy(reviews = report.reviews + log.count { it.counts })
                        listOfNotNull(flags) + log.map(Change::OfReview)
                    }
                }
            }
        }

        /** Finds or makes the decks. */
        private inner class Places(
            private val names: Map<Long, List<String>>,
            present: List<Deck>,
            private val stamp: Stamp,
        ) {
            private val live = present.filter { !it.deleted }.toMutableList()
            private val found = HashMap<Long, DeckId>()
            private var position = (present.maxOfOrNull { it.position } ?: -1) + 1

            fun of(
                deck: Long,
                changes: MutableList<Change>,
            ): DeckId =
                found.getOrPut(deck) {
                    val path = names[deck].orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
                    val top = named(path.firstOrNull() ?: UNNAMED, null, changes)
                    // Decks go one level deep here.
                    if (path.size < 2) top else named(path.drop(1).joinToString(" — "), top, changes)
                }

            private fun named(
                name: String,
                parent: DeckId?,
                changes: MutableList<Change>,
            ): DeckId {
                live.find { it.name == name && it.parent == parent }?.let { return it.id }
                val deck =
                    Deck(DeckId(newId()), parent, name, position++, DeckOptions(), deleted = false, stamp)
                live += deck
                decks += deck.id
                changes += Change.OfDeck(deck)
                return deck.id
            }

            fun name(deck: DeckId): String {
                val here = live.first { it.id == deck }
                val parent = live.find { it.id == here.parent }
                return listOfNotNull(parent?.name, here.name).joinToString(" / ")
            }
        }
    }

    private companion object {
        /** Notes read and converted together. */
        const val TOGETHER = 100
        const val SUSPENDED = -1
        const val UNNAMED = "Anki"
        const val TIME = 0xffff_ffff_ffffL
        const val VERSION = 0x7000L
        const val TIME_SHIFT = 16
        const val RANDOM_BITS = 0xfffL

        /** The id for something of Anki's: always the same, and in the order of [time] like any other. */
        fun id(
            time: Long,
            name: String,
        ): Uuid {
            val hash = "anki/$time/$name".encodeUtf8().sha256().toByteArray()

            fun eight(from: Int) =
                (0..7).fold(0L) { all, n ->
                    (all shl Byte.SIZE_BITS) or
                        (hash[from + n].toLong() and 0xff)
                }
            val high = ((time and TIME) shl TIME_SHIFT) or VERSION or (eight(0) and RANDOM_BITS)
            return Uuid.fromLongs(high, (eight(8) ushr 2) or Long.MIN_VALUE)
        }
    }
}
