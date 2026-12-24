package dev.flashdance.data

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlin.uuid.Uuid

@Database(
    entities = [
        DeckRow::class,
        NoteRow::class,
        CardRow::class,
        ReviewRow::class,
        ReviewDayRow::class,
        SettingRow::class,
        MetaRow::class,
        SyncStateRow::class,
        UnsentRow::class,
        SyncFactRow::class,
        HeldRow::class,
    ],
    version = FlashdanceDatabase.VERSION,
    autoMigrations = [
        // 2 adds the three tables that sync keeps.
        AutoMigration(from = 1, to = 2),
        // 3 adds the pictures and sounds of notes.
        AutoMigration(from = 2, to = 3),
    ],
)
@ConstructedBy(FlashdanceDatabaseConstructor::class)
@ColumnTypeConverters(UuidConverter::class)
abstract class FlashdanceDatabase : RoomDatabase() {
    abstract fun rows(): RowsDao

    abstract fun queries(): QueriesDao

    abstract fun sync(): SyncDao

    companion object {
        const val VERSION = 3
    }
}

// Room's compiler writes the `actual` side.
@Suppress("KotlinNoActualForExpect")
expect object FlashdanceDatabaseConstructor : RoomDatabaseConstructor<FlashdanceDatabase> {
    override fun initialize(): FlashdanceDatabase
}

/** Ids are stored as 16 bytes, not as text of 36. */
class UuidConverter {
    @ColumnTypeConverter
    fun toBytes(id: Uuid): ByteArray = id.toByteArray()

    @ColumnTypeConverter
    fun fromBytes(bytes: ByteArray): Uuid = Uuid.fromByteArray(bytes)
}

/** Finishes a platform's builder with the settings every platform shares. */
internal fun RoomDatabase.Builder<FlashdanceDatabase>.finish(): FlashdanceDatabase =
    setDriver(BundledSQLiteDriver())
        .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        .addCallback(FullSync)
        .build()

/**
 * Room sets `synchronous = NORMAL` with a write-ahead log, which may lose the last commits when the
 * power fails. An answer that was accepted must survive that.
 */
private object FullSync : RoomDatabase.Callback() {
    override suspend fun onOpen(connection: SQLiteConnection) =
        connection.execSQL("PRAGMA synchronous = FULL")
}
