package dev.flashdance.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlin.uuid.Uuid

/*
 * The tables of the plan's section 3.5; those only sync uses are in SyncDao.kt. A change here needs a new
 * version, a migration and the exported schema beside the old ones.
 *
 * There are no foreign keys: another device's changes arrive in any order, a note before its deck.
 * Rows that sync are never deleted, only marked. Codes are in Codes.kt.
 */

/** When and where a row last changed: `core`'s Stamp. */
data class StampColumns(
    val stamp: Long,
    @ColumnInfo(name = "stamp_by") val by: Long,
)

@Entity(tableName = "decks")
data class DeckRow(
    @PrimaryKey val id: Uuid,
    @ColumnInfo(name = "parent_id") val parentId: Uuid?,
    val name: String,
    val position: Int,
    @ColumnInfo(name = "new_per_day") val newPerDay: Int?,
    @ColumnInfo(name = "reviews_per_day") val reviewsPerDay: Int?,
    val deleted: Boolean,
    @Embedded val changed: StampColumns,
)

@Entity(tableName = "notes", indices = [Index("deck_id", "deleted")])
data class NoteRow(
    @PrimaryKey val id: Uuid,
    @ColumnInfo(name = "deck_id") val deckId: Uuid,
    val kind: Int,
    val front: String,
    val back: String,
    val hint: String,
    val tags: String,
    /** Derived: what Browse searches. */
    @ColumnInfo(name = "search_text") val searchText: String,
    val deleted: Boolean,
    @Embedded val changed: StampColumns,
    /** A line for each picture and sound: see `mediaOf`. */
    @ColumnInfo(defaultValue = "") val media: String,
)

/** A card is its note and its place in it, so two devices that make the same card make one card. */
@Entity(
    tableName = "cards",
    primaryKeys = ["note_id", "ord"],
    indices = [
        // Holds every column that counting and queueing test, so neither reads the table.
        Index("live", "deck_id", "status", "due_date", "due_at"),
        // The same for the ease figures and the hardest cards.
        Index("live", "status", "ease", "interval_days"),
        Index("live", "sort_text", "status"),
    ],
)
data class CardRow(
    @ColumnInfo(name = "note_id") val noteId: Uuid,
    val ord: Int,
    /** Derived from the note, so the queue and the deck counts need no join. */
    @ColumnInfo(name = "deck_id") val deckId: Uuid,
    /** Derived from the latest live row of `revlog`. */
    @Embedded val schedule: ScheduleColumns,
    val suspended: Boolean,
    /** Deleted on its own, while its note keeps other cards. */
    val removed: Boolean,
    val position: Int,
    @Embedded(prefix = "flags_") val flagsChanged: StampColumns,
    /** Derived: the note exists and still makes this card, and it is not removed. */
    val live: Boolean,
    /** Derived from the phase and `suspended`. */
    val status: Int,
    /** Derived from the note: the start of the question, in lower case. */
    @ColumnInfo(name = "sort_text") val sortText: String,
)

/** What the scheduler works on: `core`'s CardState. */
data class ScheduleColumns(
    val phase: Int,
    val step: Int,
    @ColumnInfo(name = "interval_days") val intervalDays: Int,
    /** For a review: the day it is due, counted from 1970-01-01. */
    @ColumnInfo(name = "due_date") val dueDate: Int?,
    /** For a learning card: the second it is due. */
    @ColumnInfo(name = "due_at") val dueAt: Long?,
    /** In thousandths. */
    val ease: Int,
    val lapses: Int,
    val reps: Int,
)

/** One answer, or a schedule that was set, with the whole schedule it led to. */
@Entity(
    tableName = "revlog",
    indices = [
        Index("note_id", "ord", "undone", "stamp", "stamp_by"),
        Index("day", "undone"),
    ],
)
data class ReviewRow(
    @PrimaryKey val id: Uuid,
    @ColumnInfo(name = "note_id") val noteId: Uuid,
    val ord: Int,
    /** Null for a schedule that was set by an import or a reset. */
    val grade: Int?,
    @ColumnInfo(name = "phase_before") val phaseBefore: Int,
    @ColumnInfo(name = "interval_before") val intervalBefore: Int,
    @Embedded(prefix = "after_") val after: ScheduleColumns,
    @ColumnInfo(name = "took_ms") val tookMs: Int,
    /** The study day it was given in. */
    val day: Int,
    val undone: Boolean,
    /** Doubles as the time of the answer. */
    @Embedded val answered: StampColumns,
    @Embedded(prefix = "changed_") val changed: StampColumns,
)

/** Derived from `revlog`: counting a year of it takes too long to do each time. */
@Entity(tableName = "review_days")
data class ReviewDayRow(
    @PrimaryKey val day: Int,
    val reviews: Int,
)

@Entity(tableName = "settings")
data class SettingRow(
    @PrimaryKey val key: String,
    /** Null for the default. */
    val value: String?,
    @Embedded val changed: StampColumns,
)

/** Facts about the collection that all its devices share. */
@Entity(tableName = "meta")
data class MetaRow(
    @PrimaryKey val key: String,
    val value: String,
) {
    companion object {
        const val COLLECTION_ID = "collection_id"
        const val CREATED_AT = "created_at"
    }
}

/** What only this device knows. It never syncs, and a restored backup gets a new [DEVICE]. */
@Entity(tableName = "sync_state")
data class SyncStateRow(
    @PrimaryKey val key: String,
    val value: Long,
) {
    companion object {
        const val DEVICE = "device"

        /** 1 while changes made here are remembered for other devices. */
        const val SYNCS = "syncs"

        /** Stands for the machine this file was last opened on: another one means that it was copied. */
        const val INSTALL = "install"

        /** The last stamp given or seen. */
        const val CLOCK = "clock"
    }
}
