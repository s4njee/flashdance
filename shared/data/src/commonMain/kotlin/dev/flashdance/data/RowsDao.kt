package dev.flashdance.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import androidx.room3.Upsert
import kotlin.uuid.Uuid

/** The rows that commands read and write. Each runs inside the transaction of the command that calls it. */
@Dao
interface RowsDao {
    @Query("SELECT * FROM decks")
    suspend fun decks(): List<DeckRow>

    @Upsert suspend fun put(deck: DeckRow)

    @Query("SELECT * FROM notes WHERE id IN (:ids)")
    suspend fun notes(ids: List<Uuid>): List<NoteRow>

    @Query("SELECT id FROM notes WHERE deck_id = :deck AND deleted = 0")
    suspend fun notesIn(deck: Uuid): List<Uuid>

    @Query("SELECT * FROM cards WHERE note_id IN (:notes)")
    suspend fun cardsOf(notes: List<Uuid>): List<CardRow>

    @Query("SELECT * FROM revlog WHERE id = :id")
    suspend fun review(id: Uuid): ReviewRow?

    @Query(
        "SELECT * FROM revlog WHERE note_id = :note AND ord = :ord AND undone = 0 " +
            "ORDER BY stamp DESC, stamp_by DESC LIMIT 1",
    )
    suspend fun latestReview(
        note: Uuid,
        ord: Int,
    ): ReviewRow?

    @Upsert suspend fun put(review: ReviewRow)

    @Query(
        "INSERT INTO review_days (day, reviews) VALUES (:day, :reviews) " +
            "ON CONFLICT (day) DO UPDATE SET reviews = reviews + excluded.reviews",
    )
    suspend fun addToDay(
        day: Int,
        reviews: Int,
    )

    @Query("SELECT * FROM settings")
    suspend fun settings(): List<SettingRow>

    @Upsert suspend fun put(setting: SettingRow)

    @Query("SELECT value FROM meta WHERE key = :key")
    suspend fun meta(key: String): String?

    @Upsert suspend fun put(meta: MetaRow)

    @Query("SELECT * FROM sync_state")
    suspend fun syncState(): List<SyncStateRow>

    @Upsert suspend fun put(state: SyncStateRow)

    // --- many at once

    @Insert suspend fun addNotes(rows: List<NoteRow>)

    @Insert suspend fun addCards(rows: List<CardRow>)

    @Update suspend fun changeNotes(rows: List<NoteRow>)

    @Update suspend fun changeCards(rows: List<CardRow>)

    // --- the same, for made-up collections

    @Insert suspend fun addReviews(rows: List<ReviewRow>)

    @Upsert suspend fun putDays(rows: List<ReviewDayRow>)
}
