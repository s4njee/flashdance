package dev.flashdance.core

import kotlinx.datetime.LocalDate

/**
 * The rows of a collection inside one transaction. It holds no rules: they are all in [Editor], so
 * the database and the in-memory store cannot come to differ.
 */
interface CollectionStore {
    /** Every deck row, deleted ones too. */
    suspend fun decks(): List<Deck>

    suspend fun putDeck(deck: Deck)

    /**
     * Says that these notes and their cards will be asked for, about in this order. A store may then read
     * many at once; what it answers stays the same.
     */
    fun expect(notes: List<NoteId>) = Unit

    suspend fun note(id: NoteId): Note?

    suspend fun putNote(note: Note)

    /** The notes of [deck] that are not deleted. */
    suspend fun notesIn(deck: DeckId): List<NoteId>

    /** Every card row of [note], those put away too. */
    suspend fun cardsOf(note: NoteId): List<Card>

    suspend fun putCard(card: Card)

    suspend fun review(id: ReviewId): Review?

    /** The last given of the card's reviews that are not undone. */
    suspend fun latestReview(card: CardId): Review?

    suspend fun putReview(review: Review)

    /** Those of [ids] that there are. This and [putReviews] are for many at once. */
    suspend fun reviews(ids: List<ReviewId>): List<Review> = ids.mapNotNull { review(it) }

    suspend fun putReviews(reviews: List<Review>) = reviews.forEach { putReview(it) }

    /** Changes the running total of reviews on [day]. */
    suspend fun addToDay(
        day: LocalDate,
        reviews: Int,
    )

    suspend fun settings(): List<Setting>

    suspend fun putSetting(setting: Setting)

    /** The last stamp this device gave or saw. */
    suspend fun clock(): Stamp

    suspend fun putClock(stamp: Stamp)
}

/** Something that holds a collection and changes it in transactions. */
interface CollectionStorage {
    /** Runs [block] as one transaction. When it throws, nothing it did is kept. */
    suspend fun <T> write(block: suspend CollectionStore.() -> T): T
}
