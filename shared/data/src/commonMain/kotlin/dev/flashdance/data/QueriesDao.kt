package dev.flashdance.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Query
import kotlin.uuid.Uuid

data class DeckStatusCount(
    @ColumnInfo(name = "deck_id") val deckId: Uuid,
    val status: Int,
    val total: Int,
    /** How many of them could be studied now, before the daily limits. */
    val due: Int,
)

data class AnsweredCount(
    @ColumnInfo(name = "deck_id") val deckId: Uuid,
    @ColumnInfo(name = "phase_before") val phaseBefore: Int,
    val answers: Int,
)

data class QueuedRow(
    @ColumnInfo(name = "note_id") val noteId: Uuid,
    val ord: Int,
    @ColumnInfo(name = "deck_id") val deckId: Uuid,
    @ColumnInfo(name = "due_date") val dueDate: Int?,
    @ColumnInfo(name = "due_at") val dueAt: Long?,
    val position: Int,
)

data class DueCount(
    @ColumnInfo(name = "due_date") val day: Int,
    val reviews: Int,
)

data class EaseSummary(
    val cards: Int,
    val mature: Int,
    @ColumnInfo(name = "ease_sum") val easeSum: Long,
)

data class HardRow(
    @ColumnInfo(name = "note_id") val noteId: Uuid,
    val ord: Int,
    val lapses: Int,
    val ease: Int,
)

/** As much of a card as selecting it needs. */
data class MarkRow(
    @ColumnInfo(name = "card_number") val number: Long,
    @ColumnInfo(name = "note_id") val noteId: Uuid,
    val ord: Int,
    val suspended: Boolean,
)

/** Reading, for the views. In `status` 0 is learning, 1 new, 2 review and 3 suspended. */
@Dao
interface QueriesDao {
    @Query(
        "SELECT deck_id, status, count(*) AS total, " +
            "sum(CASE status WHEN 0 THEN due_at IS NULL OR due_at < :dayEnds WHEN 1 THEN 1 " +
            "WHEN 2 THEN due_date <= :today ELSE 0 END) AS due " +
            "FROM cards WHERE live = 1 GROUP BY deck_id, status",
    )
    suspend fun deckCounts(
        today: Int,
        dayEnds: Long,
    ): List<DeckStatusCount>

    /** The answers of a study day that count against its limits. */
    @Query(
        "SELECT c.deck_id, r.phase_before, count(*) AS answers FROM revlog r " +
            "JOIN cards c ON c.note_id = r.note_id AND c.ord = r.ord " +
            "WHERE r.day = :day AND r.undone = 0 AND r.grade IS NOT NULL GROUP BY c.deck_id, r.phase_before",
    )
    suspend fun answered(day: Int): List<AnsweredCount>

    @Query(
        "SELECT note_id, ord, deck_id, due_date, due_at, position FROM cards " +
            "WHERE live = 1 AND deck_id IN (:decks) AND status = 0 AND (due_at IS NULL OR due_at < :dayEnds)",
    )
    suspend fun learning(
        decks: List<Uuid>,
        dayEnds: Long,
    ): List<QueuedRow>

    @Query(
        "SELECT note_id, ord, deck_id, due_date, due_at, position FROM cards " +
            "WHERE live = 1 AND deck_id = :deck AND status = 2 AND due_date <= :today " +
            "ORDER BY due_date, note_id, ord LIMIT :limit",
    )
    suspend fun dueReviews(
        deck: Uuid,
        today: Int,
        limit: Int,
    ): List<QueuedRow>

    @Query(
        "SELECT note_id, ord, deck_id, due_date, due_at, position FROM cards " +
            "WHERE live = 1 AND deck_id = :deck AND status = 1 ORDER BY position, note_id, ord LIMIT :limit",
    )
    suspend fun newCards(
        deck: Uuid,
        limit: Int,
    ): List<QueuedRow>

    /** Cards that left the session's queue by an answer since it began. */
    @Query(
        "SELECT count(*) FROM revlog r JOIN cards c ON c.note_id = r.note_id AND c.ord = r.ord " +
            "WHERE r.day >= :day AND r.stamp >= :since AND r.undone = 0 AND r.grade IS NOT NULL " +
            "AND (r.after_phase = 2 OR r.after_due_at >= :dayEnds) AND c.deck_id IN (:decks)",
    )
    suspend fun finished(
        decks: List<Uuid>,
        day: Int,
        since: Long,
        dayEnds: Long,
    ): Int

    @Query(
        "SELECT min(due_date) FROM cards " +
            "WHERE live = 1 AND deck_id IN (:decks) AND status = 2 AND due_date > :today",
    )
    suspend fun nextDue(
        decks: List<Uuid>,
        today: Int,
    ): Int?

    @Query("SELECT due_date, count(*) AS reviews FROM cards WHERE live = 1 AND status = 2 GROUP BY due_date")
    suspend fun dueByDay(): List<DueCount>

    @Query(
        "SELECT count(*) AS cards, coalesce(sum(interval_days >= :matureDays), 0) AS mature, " +
            "coalesce(sum(ease), 0) AS ease_sum FROM cards WHERE live = 1 AND status = 2",
    )
    suspend fun ease(matureDays: Int): EaseSummary

    @Query(
        "SELECT note_id, ord, lapses, ease FROM cards WHERE live = 1 AND status = 2 " +
            "ORDER BY ease, note_id, ord LIMIT :limit",
    )
    suspend fun hardest(limit: Int): List<HardRow>

    /** This and the next two are for some decks only: naming every deck would lose the index. */
    @Query(
        "SELECT due_date, count(*) AS reviews FROM cards " +
            "WHERE live = 1 AND deck_id IN (:decks) AND status = 2 GROUP BY due_date",
    )
    suspend fun dueByDayIn(decks: List<Uuid>): List<DueCount>

    @Query(
        "SELECT count(*) AS cards, coalesce(sum(interval_days >= :matureDays), 0) AS mature, " +
            "coalesce(sum(ease), 0) AS ease_sum FROM cards " +
            "WHERE live = 1 AND deck_id IN (:decks) AND status = 2",
    )
    suspend fun easeIn(
        decks: List<Uuid>,
        matureDays: Int,
    ): EaseSummary

    @Query(
        "SELECT note_id, ord, lapses, ease FROM cards " +
            "WHERE live = 1 AND deck_id IN (:decks) AND status = 2 " +
            "ORDER BY ease, note_id, ord LIMIT :limit",
    )
    suspend fun hardestIn(
        decks: List<Uuid>,
        limit: Int,
    ): List<HardRow>

    @Query("SELECT * FROM review_days WHERE day >= :from AND reviews > 0")
    suspend fun reviewDays(from: Int): List<ReviewDayRow>

    /** Notes whose first card starts like this one; the caller compares the whole text. */
    @Query(
        "SELECT n.* FROM cards c JOIN notes n ON n.id = c.note_id " +
            "WHERE c.sort_text = :start AND c.ord = 0 AND c.live = 1",
    )
    suspend fun notesStarting(start: String): List<NoteRow>

    @Query("SELECT DISTINCT tags FROM notes WHERE deleted = 0 AND tags <> ''")
    suspend fun tags(): List<String>

    @Query("SELECT count(*) FROM revlog")
    suspend fun reviewCount(): Int

    @Query("SELECT rowid AS card_number, * FROM cards WHERE rowid IN (:numbers) AND live = 1")
    suspend fun cards(numbers: List<Long>): List<NumberedCardRow>

    @Query("SELECT * FROM notes WHERE id IN (:ids)")
    suspend fun notes(ids: List<Uuid>): List<NoteRow>

    @Query("SELECT rowid FROM cards WHERE note_id = :note AND ord = :ord AND live = 1")
    suspend fun numberOf(
        note: Uuid,
        ord: Int,
    ): Long?

    @Query(
        "SELECT rowid AS card_number, note_id, ord, suspended FROM cards " +
            "WHERE rowid IN (:numbers) AND live = 1",
    )
    suspend fun marks(numbers: List<Long>): List<MarkRow>

    @Query(
        "SELECT rowid AS card_number, note_id, ord, suspended FROM cards " +
            "WHERE note_id IN (:notes) AND live = 1",
    )
    suspend fun marksOfNotes(notes: List<Uuid>): List<MarkRow>

    @Query("SELECT DISTINCT deck_id FROM cards WHERE live = 1")
    suspend fun decksInUse(): List<Uuid>

    @Query("SELECT count(*) FROM cards WHERE live = 1")
    suspend fun cardCount(): Int

    // --- everything, for tests and later for snapshots

    @Query("SELECT * FROM notes")
    suspend fun allNotes(): List<NoteRow>

    @Query("SELECT * FROM cards")
    suspend fun allCards(): List<CardRow>

    @Query("SELECT * FROM revlog")
    suspend fun allReviews(): List<ReviewRow>
}
