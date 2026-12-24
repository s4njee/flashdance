package dev.flashdance.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlin.uuid.Uuid

/*
 * What sync keeps on this device: schema version 2. None of it syncs itself.
 */

/** A row that was changed here and is not yet in a batch. */
@Entity(tableName = "unsent", primaryKeys = ["kind", "id", "ord"])
data class UnsentRow(
    val kind: Int,
    /** A UUID's bytes, or a setting's name. */
    val id: ByteArray,
    /** For a card's flags: its place in its note. */
    val ord: Int = 0,
) {
    companion object {
        const val DECK = 0
        const val NOTE = 1
        const val FLAGS = 2
        const val REVIEW = 3
        const val SETTING = 4
    }
}

@Entity(tableName = "sync_facts")
data class SyncFactRow(
    @PrimaryKey val name: String,
    val value: String,
)

/** Files that wait: batches to send, and changes from too far in the future. */
@Entity(tableName = "sync_held")
data class HeldRow(
    @PrimaryKey(autoGenerate = true) val number: Long = 0,
    val pile: Int,
    val content: ByteArray,
)

@Dao
interface SyncDao {
    @Upsert suspend fun put(unsent: List<UnsentRow>)

    @Query("SELECT * FROM unsent ORDER BY kind, id, ord LIMIT :most")
    suspend fun unsent(most: Int): List<UnsentRow>

    @Query("DELETE FROM unsent WHERE kind = :kind AND id = :id AND ord = :ord")
    suspend fun forget(
        kind: Int,
        id: ByteArray,
        ord: Int,
    )

    @Query("SELECT value FROM sync_facts WHERE name = :name")
    suspend fun fact(name: String): String?

    @Upsert suspend fun put(fact: SyncFactRow)

    @Query("SELECT * FROM sync_held WHERE pile = :pile AND number > :after ORDER BY number LIMIT 1")
    suspend fun held(
        pile: Int,
        after: Long,
    ): HeldRow?

    @Insert suspend fun hold(row: HeldRow)

    @Query("DELETE FROM sync_held WHERE number = :number")
    suspend fun drop(number: Long)

    @Query("DELETE FROM unsent")
    suspend fun forgetUnsent()

    @Query("DELETE FROM sync_facts")
    suspend fun forgetFacts()

    @Query("DELETE FROM sync_held")
    suspend fun dropAll()

    // --- everything, a part at a time

    @Query("SELECT * FROM notes WHERE id > :after ORDER BY id LIMIT :most")
    suspend fun notesAfter(
        after: Uuid,
        most: Int,
    ): List<NoteRow>

    /** The cards of these notes that somebody changed. */
    @Query("SELECT * FROM cards WHERE note_id IN (:notes) AND flags_stamp > 0 ORDER BY note_id, ord")
    suspend fun flagsOf(notes: List<Uuid>): List<CardRow>

    /** Cards and reviews may be there before their note, so each is gone through by itself. */
    @Query("SELECT DISTINCT note_id FROM cards WHERE note_id > :after ORDER BY note_id LIMIT :most")
    suspend fun notesWithCards(
        after: Uuid,
        most: Int,
    ): List<Uuid>

    @Query("SELECT DISTINCT note_id FROM revlog WHERE note_id > :after ORDER BY note_id LIMIT :most")
    suspend fun notesWithReviews(
        after: Uuid,
        most: Int,
    ): List<Uuid>

    @Query("SELECT * FROM revlog WHERE note_id IN (:notes) ORDER BY id")
    suspend fun reviewsOf(notes: List<Uuid>): List<ReviewRow>

    @Query("SELECT * FROM revlog WHERE id IN (:ids)")
    suspend fun reviews(ids: List<Uuid>): List<ReviewRow>

    @Upsert suspend fun putReviews(rows: List<ReviewRow>)

    @Query(
        "SELECT EXISTS (SELECT 1 FROM decks WHERE deleted = 0) " +
            "OR EXISTS (SELECT 1 FROM notes WHERE deleted = 0)",
    )
    suspend fun hasAnything(): Boolean

    /** With those deleted since, of whom the stamp says when. */
    @Query("SELECT media FROM notes WHERE media != '' AND (deleted = 0 OR stamp >= :deletedSince)")
    suspend fun media(deletedSince: Long): List<String>

    // --- making room for another collection

    @Query("DELETE FROM decks")
    suspend fun clearDecks()

    @Query("DELETE FROM notes")
    suspend fun clearNotes()

    @Query("DELETE FROM cards")
    suspend fun clearCards()

    @Query("DELETE FROM revlog")
    suspend fun clearReviews()

    @Query("DELETE FROM review_days")
    suspend fun clearDays()

    @Query("DELETE FROM settings")
    suspend fun clearSettings()
}
