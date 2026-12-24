package dev.flashdance.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** A collection in memory, for tests and simulated devices. */
class MemoryStorage(
    device: Long,
) : CollectionStorage,
    SyncedStorage {
    private val lock = Mutex()

    var rows = MemoryRows(clock = Stamp(0, device))
        private set

    override suspend fun <T> write(block: suspend CollectionStore.() -> T): T = change(isOwn = true, block)

    override suspend fun <T> sync(block: suspend SyncStore.() -> T): T = change(isOwn = false, block)

    override suspend fun <T> look(block: suspend SyncStore.() -> T): T = MemoryStore(rows, false).block()

    private suspend fun <T> change(
        isOwn: Boolean,
        block: suspend MemoryStore.() -> T,
    ): T =
        lock.withLock {
            val draft = MemoryStore(rows, isOwn)
            draft.block().also { rows = draft.rows }
        }

    /** Puts back what [rows] once was, as from a backup or in a copy of the device's files. */
    fun restore(old: MemoryRows) {
        rows = old
    }
}

data class MemoryRows(
    val decks: Map<DeckId, Deck> = emptyMap(),
    val notes: Map<NoteId, Note> = emptyMap(),
    val cards: Map<CardId, Card> = emptyMap(),
    val reviews: Map<ReviewId, Review> = emptyMap(),
    val days: Map<LocalDate, Int> = emptyMap(),
    val settings: Map<String, Setting> = emptyMap(),
    val clock: Stamp,
    val sync: MemorySync = MemorySync(),
)

/** What sync keeps beside the rows. */
data class MemorySync(
    val collection: String = "",
    val isOn: Boolean = false,
    /** The ids of rows changed here. */
    val unsent: Set<Any> = emptySet(),
    val facts: Map<String, String> = emptyMap(),
    val held: List<Pair<Pile, Held>> = emptyList(),
)

private class MemoryStore(
    var rows: MemoryRows,
    /** The changes are this device's own, for others to be told of. */
    private val isOwn: Boolean,
) : SyncStore {
    private fun changedHere(id: Any) {
        if (isOwn && rows.sync.isOn) keep { copy(unsent = unsent + id) }
    }

    private fun keep(change: MemorySync.() -> MemorySync) {
        rows = rows.copy(sync = rows.sync.change())
    }

    override suspend fun decks() = rows.decks.values.toList()

    override suspend fun putDeck(deck: Deck) {
        rows = rows.copy(decks = rows.decks + (deck.id to deck))
        changedHere(deck.id)
    }

    override suspend fun note(id: NoteId) = rows.notes[id]

    override suspend fun putNote(note: Note) {
        rows = rows.copy(notes = rows.notes + (note.id to note))
        changedHere(note.id)
    }

    override suspend fun notesIn(deck: DeckId) =
        rows.notes.values
            .filter { it.content.deck == deck && !it.deleted }
            .map { it.id }

    override suspend fun cardsOf(note: NoteId) = rows.cards.values.filter { it.id.note == note }

    override suspend fun putCard(card: Card) {
        val before = rows.cards[card.id]
        rows = rows.copy(cards = rows.cards + (card.id to card))
        if (card.flags() != before?.flags()) changedHere(card.id)
    }

    override suspend fun review(id: ReviewId) = rows.reviews[id]

    override suspend fun latestReview(card: CardId) =
        rows.reviews.values
            .filter { it.card == card && !it.undone }
            .maxByOrNull { it.answered }

    override suspend fun putReview(review: Review) {
        rows = rows.copy(reviews = rows.reviews + (review.id to review))
        changedHere(review.id)
    }

    override suspend fun addToDay(
        day: LocalDate,
        reviews: Int,
    ) {
        val total = (rows.days[day] ?: 0) + reviews
        rows = rows.copy(days = if (total == 0) rows.days - day else rows.days + (day to total))
    }

    override suspend fun settings() = rows.settings.values.toList()

    override suspend fun putSetting(setting: Setting) {
        rows = rows.copy(settings = rows.settings + (setting.key to setting))
        changedHere(setting.key)
    }

    override suspend fun clock() = rows.clock

    override suspend fun putClock(stamp: Stamp) {
        rows = rows.copy(clock = stamp)
    }

    // --- for sync

    override suspend fun collectionId() = rows.sync.collection

    override suspend fun putCollectionId(id: String) = keep { copy(collection = id) }

    override suspend fun putDevice(device: Long) {
        rows = rows.copy(clock = rows.clock.copy(device = device))
    }

    override suspend fun isOn() = rows.sync.isOn

    override suspend fun turn(on: Boolean) = keep { MemorySync(collection, on) }

    override suspend fun isBehind() = rows.sync.unsent.isNotEmpty() || held(Pile.OUTGOING) != null

    override suspend fun takeUnsent(most: Int): List<Change> {
        val taken = rows.sync.unsent.take(most)
        keep { copy(unsent = unsent - taken.toSet()) }
        return taken.mapNotNull { id ->
            when (id) {
                is DeckId -> rows.decks[id]?.let(Change::OfDeck)
                is NoteId -> rows.notes[id]?.let(Change::OfNote)
                is CardId -> rows.cards[id]?.flags()
                is ReviewId -> rows.reviews[id]?.let(Change::OfReview)
                else -> rows.settings[id]?.let(Change::OfSetting)
            }
        }
    }

    override suspend fun everything(each: suspend (List<Change>) -> Unit) {
        each(rows.decks.values.map(Change::OfDeck))
        each(rows.settings.values.map(Change::OfSetting))
        each(rows.notes.values.map(Change::OfNote))
        each(rows.cards.values.mapNotNull { it.flags() })
        each(rows.reviews.values.map(Change::OfReview))
    }

    override suspend fun media(deletedSince: Stamp?) =
        rows.notes.values
            .filter { !it.deleted || deletedSince != null && it.changed >= deletedSince }
            .flatMap { it.content.media }
            .distinctBy { it.id }

    override suspend fun size() = rows.cards.values.count { it.live }

    override suspend fun isEmpty() =
        rows.decks.values.all { it.deleted } && rows.notes.values.all { it.deleted }

    override suspend fun clear() {
        rows = MemoryRows(clock = rows.clock, sync = rows.sync)
    }

    override suspend fun fact(name: String) = rows.sync.facts[name]

    override suspend fun putFact(
        name: String,
        value: String,
    ) = keep { copy(facts = facts + (name to value)) }

    override suspend fun held(
        pile: Pile,
        after: Long,
    ): Held? =
        rows.sync.held
            .find { (of, held) -> of == pile && held.number > after }
            ?.second

    override suspend fun hold(
        pile: Pile,
        content: ByteArray,
    ) = keep {
        val number = (held.maxOfOrNull { it.second.number } ?: 0) + 1
        copy(held = held + (pile to Held(number, content)))
    }

    override suspend fun drop(held: Held) =
        keep { copy(held = this.held.filter { it.second.number != held.number }) }
}
