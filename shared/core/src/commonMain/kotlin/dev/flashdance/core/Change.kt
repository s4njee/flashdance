package dev.flashdance.core

/** One changed row, as one device tells another of it. What follows from it is not said. */
sealed interface Change {
    /** Of two changes to one row, the one with the later stamp holds. */
    val stamp: Stamp

    data class OfDeck(
        val deck: Deck,
    ) : Change {
        override val stamp get() = deck.changed
    }

    data class OfNote(
        val note: Note,
    ) : Change {
        override val stamp get() = note.changed
    }

    /** What a card has of its own. Its schedule is in the reviews and its words in the note. */
    data class OfFlags(
        val card: CardId,
        val suspended: Boolean,
        val removed: Boolean,
        val position: Int,
        override val stamp: Stamp,
    ) : Change

    data class OfReview(
        val review: Review,
    ) : Change {
        override val stamp get() = review.changed
    }

    data class OfSetting(
        val setting: Setting,
    ) : Change {
        override val stamp get() = setting.changed
    }
}

/** Null for a card nobody has changed, which every device makes for itself. */
fun Card.flags(): Change.OfFlags? =
    if (flagsChanged.time == 0L) null else Change.OfFlags(id, suspended, removed, position, flagsChanged)

/**
 * Puts another device's changes into a collection. The result is the same in whatever order they come
 * and however often.
 */
class Merger(
    private val store: CollectionStore,
) {
    private val rows = Rows(store)

    suspend fun apply(changes: List<Change>) {
        if (changes.isEmpty()) return
        decks(changes.latest<Change.OfDeck> { it.deck.id })
        settings(changes.latest<Change.OfSetting> { it.setting.key })
        val notes = changes.latest<Change.OfNote> { it.note.id }
        val flags = changes.latest<Change.OfFlags> { it.card }
        store.expect((notes.map { it.note.id } + flags.map { it.card.note }).distinct())
        notes.forEach { if (it wins store.note(it.note.id)?.let(Change::OfNote)) rows.put(it.note) }
        flags.forEach { change ->
            val card = store.cardsOf(change.card.note).find { it.id == change.card }
            if (change wins card?.flags()) rows.put(change)
        }
        reviews(changes.latest<Change.OfReview> { it.review.id })
        // What is changed here from now on is later than all of these.
        val clock = store.clock()
        val seen = changes.fold(clock) { at, change -> at.seen(change.stamp) }
        if (seen != clock) store.putClock(seen)
    }

    private suspend fun decks(changes: List<Change.OfDeck>) {
        if (changes.isEmpty()) return
        val present = store.decks().associateBy { it.id }
        changes.forEach { if (it wins present[it.deck.id]?.let(Change::OfDeck)) store.putDeck(it.deck) }
    }

    private suspend fun settings(changes: List<Change.OfSetting>) {
        if (changes.isEmpty()) return
        val present = store.settings().associateBy { it.key }
        changes.forEach {
            if (it wins present[it.setting.key]?.let(Change::OfSetting)) store.putSetting(it.setting)
        }
    }

    private suspend fun reviews(changes: List<Change.OfReview>) {
        if (changes.isEmpty()) return
        val present = store.reviews(changes.map { it.review.id }).associateBy { it.id }
        val later = changes.filter { it wins present[it.review.id]?.let(Change::OfReview) }
        rows.put(later.map { it.review })
    }

    private inline fun <reified T : Change> List<Change>.latest(key: (T) -> Any): List<T> {
        val latest = LinkedHashMap<Any, T>()
        filterIsInstance<T>().forEach { if (it wins latest[key(it)]) latest[key(it)] = it }
        return latest.values.toList()
    }

    /**
     * Two installs that share a device id for a moment, after a copy, could give two changes one stamp.
     * Then what they say decides, so that every device decides alike.
     */
    private infix fun Change.wins(present: Change?): Boolean =
        when {
            present == null -> true
            stamp != present.stamp -> stamp > present.stamp
            else -> this != present && toString() > present.toString()
        }
}
