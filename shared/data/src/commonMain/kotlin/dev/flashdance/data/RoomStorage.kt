package dev.flashdance.data

import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.room3.withReadTransaction
import dev.flashdance.core.Card
import dev.flashdance.core.CardId
import dev.flashdance.core.Change
import dev.flashdance.core.CollectionStorage
import dev.flashdance.core.CollectionStore
import dev.flashdance.core.Deck
import dev.flashdance.core.DeckId
import dev.flashdance.core.Held
import dev.flashdance.core.Media
import dev.flashdance.core.Note
import dev.flashdance.core.NoteId
import dev.flashdance.core.Pile
import dev.flashdance.core.Review
import dev.flashdance.core.ReviewId
import dev.flashdance.core.Setting
import dev.flashdance.core.Stamp
import dev.flashdance.core.SyncStore
import dev.flashdance.core.flags
import kotlinx.datetime.LocalDate
import kotlin.uuid.Uuid

/** The database as `core`'s storage. It only turns rows into the model and back. */
internal class RoomStorage(
    private val database: FlashdanceDatabase,
    /** How many notes are read and written together. */
    private val together: Int = 1_000,
) : CollectionStorage {
    override suspend fun <T> write(block: suspend CollectionStore.() -> T): T =
        change(RoomStore(database, together, isOwn = true)) { block() }

    /** What sync did, and whether that changed anything a person could see. */
    class Synced<T>(
        val value: T,
        val changed: Boolean,
        val cleared: Boolean,
    )

    suspend fun <T> sync(block: suspend SyncStore.() -> T): Synced<T> {
        val store = RoomStore(database, together, isOwn = false)
        val value = change(store) { block() }
        return Synced(value, store.isChanged, store.isCleared)
    }

    suspend fun <T> look(block: suspend SyncStore.() -> T): T =
        database.withReadTransaction { RoomStore(database, together, isOwn = false).block() }

    private suspend fun <T> change(
        store: RoomStore,
        block: suspend RoomStore.() -> T,
    ): T =
        database.useWriterConnection { writer ->
            writer.immediateTransaction { store.block().also { store.flush() } }
        }
}

/**
 * One transaction: Room's DAOs join the one their coroutine is in.
 *
 * A change of thousands of cards asks for them one by one. A query for each takes a minute on a phone, so
 * this reads the notes that are expected next in one go, and collects what is put until it is worth
 * writing or has to be seen by a query.
 */
private class RoomStore(
    private val database: FlashdanceDatabase,
    private val together: Int,
    /** The changes are this device's own, for others to be told of. */
    private val isOwn: Boolean,
) : SyncStore {
    private val rows = database.rows()
    private val sync = database.sync()
    private var syncs: Boolean? = null

    var isChanged = false
        private set
    var isCleared = false
        private set

    private suspend fun changed(
        kind: Int,
        id: Uuid,
        ord: Int = 0,
    ) = changed { UnsentRow(kind, id.toByteArray(), ord) }

    private suspend fun changed(row: () -> UnsentRow) {
        isChanged = true
        if (!isOwn) return
        val tell = syncs ?: isOn().also { syncs = it }
        if (tell) sync.put(listOf(row()))
    }

    private var expected = emptyList<NoteId>()
    private var places = emptyMap<NoteId, Int>()

    // What the tables hold for a stretch of the expected notes, with what was put since.
    private val notes =
        Ahead<Note?> { ids ->
            val found = rows.notes(ids.map { it.value }).associate { NoteId(it.id) to it.note() }
            ids.associateWith { found[it] }
        }
    private val cards =
        Ahead<List<Card>> { ids ->
            val found = rows.cardsOf(ids.map { it.value }).map { it.card() }.groupBy { it.id.note }
            ids.associateWith { found[it].orEmpty() }
        }

    private val newNotes = LinkedHashMap<NoteId, Note>()
    private val changedNotes = LinkedHashMap<NoteId, Note>()
    private val newCards = LinkedHashMap<CardId, Card>()
    private val changedCards = LinkedHashMap<CardId, Card>()

    private inner class Ahead<T>(
        private val read: suspend (List<NoteId>) -> Map<NoteId, T>,
    ) {
        private var held = emptyMap<NoteId, T>()
        private val put = HashMap<NoteId, T>()

        suspend fun get(id: NoteId): T {
            if (id !in put && id !in held) {
                flush()
                val from = places[id]
                val ids =
                    if (from ==
                        null
                    ) {
                        listOf(id)
                    } else {
                        expected.subList(from, minOf(from + together, expected.size))
                    }
                put.clear()
                held = read(ids)
            }
            @Suppress("UNCHECKED_CAST")
            return (if (id in put) put[id] else held[id]) as T
        }

        operator fun set(
            id: NoteId,
            value: T,
        ) {
            put[id] = value
        }

        fun forget() {
            put.clear()
            held = emptyMap()
        }
    }

    suspend fun flush() {
        if (newNotes.isNotEmpty()) rows.addNotes(newNotes.values.map { it.row() })
        if (changedNotes.isNotEmpty()) rows.changeNotes(changedNotes.values.map { it.row() })
        if (newCards.isNotEmpty()) rows.addCards(newCards.values.map { it.row() })
        if (changedCards.isNotEmpty()) rows.changeCards(changedCards.values.map { it.row() })
        listOf(newNotes, changedNotes, newCards, changedCards).forEach { it.clear() }
    }

    private suspend fun flushIfMany() {
        val waiting = newNotes.size + changedNotes.size + newCards.size + changedCards.size
        if (waiting >= together) flush()
    }

    override fun expect(notes: List<NoteId>) {
        expected = notes.distinct()
        places = expected.withIndex().associate { it.value to it.index }
    }

    override suspend fun decks() = rows.decks().map { it.deck() }

    override suspend fun putDeck(deck: Deck) {
        rows.put(deck.row())
        changed(UnsentRow.DECK, deck.id.value)
    }

    override suspend fun note(id: NoteId) = notes.get(id)

    override suspend fun putNote(note: Note) {
        val isNew = note.id in newNotes || notes.get(note.id) == null
        (if (isNew) newNotes else changedNotes)[note.id] = note
        notes[note.id] = note
        changed(UnsentRow.NOTE, note.id.value)
        flushIfMany()
    }

    override suspend fun notesIn(deck: DeckId): List<NoteId> {
        flush()
        return rows.notesIn(deck.value).map(::NoteId)
    }

    override suspend fun cardsOf(note: NoteId) = cards.get(note)

    override suspend fun putCard(card: Card) {
        val present = cards.get(card.id.note)
        val before = present.find { it.id == card.id }
        val isNew = card.id in newCards || before == null
        (if (isNew) newCards else changedCards)[card.id] = card
        cards[card.id.note] = present.filter { it.id != card.id } + card
        isChanged = true
        // The rest of the row follows from the note and the reviews, on every device alike.
        if (card.flags() != before?.flags()) changed(UnsentRow.FLAGS, card.id.note.value, card.id.ord)
        flushIfMany()
    }

    override suspend fun review(id: ReviewId) = rows.review(id.value)?.review()

    override suspend fun latestReview(card: CardId) = rows.latestReview(card.note.value, card.ord)?.review()

    override suspend fun putReview(review: Review) {
        rows.put(review.row())
        changed(UnsentRow.REVIEW, review.id.value)
    }

    override suspend fun reviews(ids: List<ReviewId>) =
        ids.chunked(together).flatMap { some -> sync.reviews(some.map { it.value }) }.map { it.review() }

    override suspend fun putReviews(reviews: List<Review>) {
        sync.putReviews(reviews.map { it.row() })
        reviews.forEach { changed(UnsentRow.REVIEW, it.id.value) }
    }

    override suspend fun addToDay(
        day: LocalDate,
        reviews: Int,
    ) = rows.addToDay(day.code, reviews)

    override suspend fun settings() = rows.settings().map { it.setting() }

    override suspend fun putSetting(setting: Setting) {
        rows.put(setting.row())
        changed { UnsentRow(UnsentRow.SETTING, setting.key.encodeToByteArray()) }
    }

    override suspend fun clock(): Stamp {
        val state = rows.syncState().associate { it.key to it.value }
        val device = state[SyncStateRow.DEVICE] ?: throw UnreadableRow("No device id")
        return Stamp(state[SyncStateRow.CLOCK] ?: 0, device)
    }

    override suspend fun putClock(stamp: Stamp) = rows.put(SyncStateRow(SyncStateRow.CLOCK, stamp.time))

    // --- for sync

    override suspend fun collectionId() =
        rows.meta(MetaRow.COLLECTION_ID) ?: throw UnreadableRow("No collection id")

    override suspend fun putCollectionId(id: String) = rows.put(MetaRow(MetaRow.COLLECTION_ID, id))

    override suspend fun putDevice(device: Long) = rows.put(SyncStateRow(SyncStateRow.DEVICE, device))

    override suspend fun isOn() = rows.syncState().any { it.key == SyncStateRow.SYNCS && it.value == 1L }

    override suspend fun turn(on: Boolean) {
        sync.forgetUnsent()
        sync.forgetFacts()
        sync.dropAll()
        rows.put(SyncStateRow(SyncStateRow.SYNCS, if (on) 1 else 0))
    }

    override suspend fun isBehind() = sync.unsent(1).isNotEmpty() || held(Pile.OUTGOING) != null

    override suspend fun takeUnsent(most: Int): List<Change> {
        flush()
        val taken = sync.unsent(minOf(most, together))
        taken.forEach { sync.forget(it.kind, it.id, it.ord) }

        fun ids(kind: Int) = taken.filter { it.kind == kind }.map { Uuid.fromByteArray(it.id) }.distinct()

        val names = taken.filter { it.kind == UnsentRow.SETTING }.map { it.id.decodeToString() }
        val decks = ids(UnsentRow.DECK)
        val cards =
            taken
                .filter { it.kind == UnsentRow.FLAGS }
                .map { CardId(NoteId(Uuid.fromByteArray(it.id)), it.ord) }
                .toSet()
        return buildList {
            if (decks.isNotEmpty()) {
                rows.decks().filter { it.id in decks }.mapTo(this) { Change.OfDeck(it.deck()) }
            }
            if (names.isNotEmpty()) {
                rows.settings().filter { it.key in names }.mapTo(this) { Change.OfSetting(it.setting()) }
            }
            rows.notes(ids(UnsentRow.NOTE)).mapTo(this) { Change.OfNote(it.note()) }
            rows
                .cardsOf(ids(UnsentRow.FLAGS))
                .map { it.card() }
                .filter { it.id in cards }
                .mapNotNullTo(this) { it.flags() }
            sync.reviews(ids(UnsentRow.REVIEW)).mapTo(this) { Change.OfReview(it.review()) }
        }
    }

    override suspend fun everything(each: suspend (List<Change>) -> Unit) {
        each(rows.decks().sortedBy { it.id }.map { Change.OfDeck(it.deck()) })
        each(rows.settings().sortedBy { it.key }.map { Change.OfSetting(it.setting()) })
        inParts({ sync.notesAfter(it, together) }, { it.id }) { notes ->
            each(notes.map { Change.OfNote(it.note()) })
        }
        inParts({ sync.notesWithCards(it, together) }, { it }) { notes ->
            each(sync.flagsOf(notes).mapNotNull { it.card().flags() })
        }
        // A card may have been studied for years.
        inParts({ sync.notesWithReviews(it, maxOf(1, together / MANY_REVIEWS)) }, { it }) { notes ->
            each(sync.reviewsOf(notes).map { Change.OfReview(it.review()) })
        }
    }

    private suspend fun <T> inParts(
        after: suspend (Uuid) -> List<T>,
        id: (T) -> Uuid,
        each: suspend (List<T>) -> Unit,
    ) {
        var part = after(Uuid.NIL)
        while (part.isNotEmpty()) {
            each(part)
            part = after(id(part.last()))
        }
    }

    override suspend fun media(deletedSince: Stamp?): List<Media> {
        flush()
        return sync.media(deletedSince?.time ?: Long.MAX_VALUE).flatMap(::mediaOf).distinctBy { it.id }
    }

    override suspend fun size(): Int {
        flush()
        return database.queries().cardCount()
    }

    override suspend fun isEmpty(): Boolean {
        flush()
        return !sync.hasAnything()
    }

    override suspend fun clear() {
        flush()
        notes.forget()
        cards.forget()
        sync.clearDecks()
        sync.clearNotes()
        sync.clearCards()
        sync.clearReviews()
        sync.clearDays()
        sync.clearSettings()
        isChanged = true
        isCleared = true
    }

    override suspend fun fact(name: String) = sync.fact(name)

    override suspend fun putFact(
        name: String,
        value: String,
    ) = sync.put(SyncFactRow(name, value))

    override suspend fun held(
        pile: Pile,
        after: Long,
    ): Held? = sync.held(pile.code, after)?.let { Held(it.number, it.content) }

    override suspend fun hold(
        pile: Pile,
        content: ByteArray,
    ) = sync.hold(HeldRow(pile = pile.code, content = content))

    override suspend fun drop(held: Held) = sync.drop(held.number)

    private companion object {
        const val MANY_REVIEWS = 20
    }
}
