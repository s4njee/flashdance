package dev.flashdance.data

import androidx.room3.RoomDatabase
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.squareup.zstd.okio.zstdCompress
import com.squareup.zstd.okio.zstdDecompress
import dev.flashdance.core.Clock
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.Scheduler
import dev.flashdance.core.Sm2
import dev.flashdance.core.Stamp
import dev.flashdance.core.StudySettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.ByteString
import okio.FileSystem
import okio.HashingSink
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.Sink
import okio.blackholeSink
import okio.buffer
import okio.use
import kotlin.random.Random
import kotlin.uuid.Uuid

/** Where Flashdance keeps its files on this device. Every platform has one of these. */
data class DataFolder(
    val root: Path,
) {
    val collection: Path get() = root / "flashdance.db"
    val backups: Path get() = root / "backups"
    val media: Path get() = root / "media"
    val logs: Path get() = root / "logs"

    /** What belongs to this device and not to the collection. */
    val deviceSettings: Path get() = root / "device.preferences_pb"

    companion object
}

/** What differs between the platforms in opening a file. */
class DataPlatform(
    internal val files: FileSystem,
    internal val database: (Path) -> RoomDatabase.Builder<FlashdanceDatabase>,
    /**
     * Something that is the same on every start and different on any other machine. Null when the system
     * tells nothing of the kind.
     */
    internal val machine: String? = null,
    /** The same machine with another folder is another install too. */
    internal val countsFolder: Boolean = true,
) {
    companion object
}

/** Opens the collection, and keeps copies of it: one thing at a time, and off the caller's thread. */
class CollectionFiles(
    private val platform: DataPlatform,
    val folder: DataFolder,
    private val clock: Clock = Clock.System,
    private val newId: () -> Uuid = Uuid::generateV7,
    private val newDevice: () -> Long = { Random.nextLong(1, Long.MAX_VALUE) },
    private val former: FormerCollection? = null,
    private val scheduler: (StudySettings) -> Scheduler = { Sm2(it) },
) {
    /** For whoever reads and writes other files on this device. */
    val files: FileSystem get() = platform.files

    /** The pictures and sounds of all notes, and of the notes in the backups. */
    val media = MediaStore(platform.files, folder.media)
    private val driver = BundledSQLiteDriver()
    private val oneAtATime = Mutex()

    /** The copy a restore prepares, complete and on the disk before it takes the collection's name. */
    private val incoming = folder.root / "flashdance.db.incoming"

    /**
     * Opens the collection, making it when there is none. A file from a newer Flashdance, a damaged one or
     * one that cannot be written is left exactly as it is.
     */
    suspend fun open(): Outcome<FlashdanceCollection> = alone { openNow() }

    private suspend fun <T> alone(block: suspend () -> T): Outcome<T> =
        oneAtATime.withLock { withContext(Dispatchers.Default) { attempt(block) } }

    private suspend fun openNow(): FlashdanceCollection {
        files.createDirectories(folder.root)
        finishRestore()
        if (!files.exists(folder.collection)) former?.let { takeOver(it) }
        if (files.exists(folder.collection)) prepare()
        val database = platform.database(folder.collection).finish()
        try {
            database.introduce()
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            database.close()
            throw e
        }
        return FlashdanceCollection(database, clock, newId, scheduler)
    }

    /** Refuses a newer file, and copies an older one before it is changed. */
    private fun prepare() {
        val version = raw(folder.collection) { it.number("PRAGMA user_version") }
        if (version > FlashdanceDatabase.VERSION) throw NewerCollection()
        raw(folder.collection) { it.refuseBrokenNames() }
        if (version in 1 until FlashdanceDatabase.VERSION) copy(Backup.Reason.BEFORE_UPDATE)
    }

    /** Gives a new collection its id, and this device its own. */
    private suspend fun FlashdanceDatabase.introduce() =
        useWriterConnection { writer ->
            writer.immediateTransaction {
                if (rows().meta(MetaRow.COLLECTION_ID) == null) {
                    rows().put(MetaRow(MetaRow.COLLECTION_ID, newId().toString()))
                    rows().put(MetaRow(MetaRow.CREATED_AT, clock.now().toString()))
                }
                val state = rows().syncState().associate { it.key to it.value }
                val install = install()
                val before = state[SyncStateRow.INSTALL]
                // The one this was copied from, or restored from, goes on using the old id.
                val isCopy = install != null && before != null && before != install
                if (isCopy || SyncStateRow.DEVICE !in state) {
                    rows().put(SyncStateRow(SyncStateRow.DEVICE, newDevice()))
                }
                if (install != null && before != install) {
                    rows().put(SyncStateRow(SyncStateRow.INSTALL, install))
                }
            }
        }

    /** The same number on every start: FNV-1a. */
    private fun install(): Long? =
        platform.machine?.let { machine ->
            val place = if (platform.countsFolder) folder.root.toString() else ""
            "$machine $place".encodeToByteArray().fold(FNV_START) { hash, byte ->
                (hash xor (byte.toLong() and 0xff)) * FNV_PRIME
            }
        }

    // --- backups

    /** Newest first. */
    fun backups(): List<Backup> =
        files
            .listOrNull(folder.backups)
            .orEmpty()
            .mapNotNull { Backup.parse(it, files.metadataOrNull(it)?.size ?: 0) }
            .sortedWith(compareByDescending<Backup> { it.day }.thenByDescending { it.path })

    /** To be called at each start and when the app comes back: copies the collection once a day. */
    suspend fun backUpDaily(): Outcome<Backup?> =
        alone {
            val today = today()
            if (backups().any { it.day == today && it.reason == Backup.Reason.DAILY }) {
                null
            } else {
                copy(Backup.Reason.DAILY).also { tidy() }
            }
        }

    /** Copies the collection now. It may be open and in use. */
    suspend fun backUp(reason: Backup.Reason): Outcome<Backup> = alone { copy(reason).also { tidy() } }

    private fun tidy() =
        Backup.outdated(backups()).forEach { backup ->
            (LOGS + Backup.USES + "").forEach { files.delete(folder.backups / (backup.path.name + it)) }
        }

    private fun today() = StudySettings().days.moment(clock).day

    private fun freeName(reason: Backup.Reason): Path =
        generateSequence(1) { it + 1 }
            .map { folder.backups / Backup.name(today(), reason, it) }
            .first { !files.exists(it) && !files.exists(it.packed()) }

    private fun Path.packed() = parent!! / (name + Backup.PACKED)

    /**
     * SQLite writes the copy from one moment of the collection, whatever is being changed meanwhile. It is
     * packed, and gets its name only once that has been read back, is the same and on the disk.
     */
    private fun copy(reason: Backup.Reason): Backup {
        files.createDirectories(folder.backups)
        val unfinished = folder.backups / UNFINISHED
        val packed = unfinished.packed()
        files.delete(unfinished)
        files.delete(packed)
        try {
            raw(folder.collection) { it.copyInto(unfinished) }
            checkSound(unfinished)
            val content = pack(unfinished, packed)
            if (unpack(packed, blackholeSink()) != content) throw IOException("The packed copy differs")
            files.flush(packed)
            val name = freeName(reason).packed()
            files.write(folder.backups / (name.name + Backup.USES)) {
                mediaIn(unfinished).forEach { writeUtf8(it.id.value).writeUtf8("\n") }
            }
            files.atomicMove(packed, name)
            return Backup(name, today(), reason, files.metadata(name).size ?: 0)
        } finally {
            files.delete(unfinished)
            files.delete(packed)
        }
    }

    /** Gives the hash of what is in [file]. */
    private fun pack(
        file: Path,
        to: Path,
    ): ByteString {
        val content = HashingSource.sha256(files.source(file))
        files
            .sink(to)
            .zstdCompress()
            .buffer()
            .use { out -> content.use { out.writeAll(it) } }
        return content.hash
    }

    private fun unpack(
        file: Path,
        to: Sink,
    ): ByteString {
        val content = HashingSink.sha256(to)
        content.buffer().use { out -> files.source(file).zstdDecompress().use { out.writeAll(it) } }
        return content.hash
    }

    /** Puts what is in [backup] in a file of its own, and leaves the backup alone. */
    private fun take(
        backup: Backup,
        to: Path,
    ) {
        if (backup.isPacked) {
            try {
                unpack(backup.path, files.sink(to))
            } catch (e: IOException) {
                // Either there is no room for it, or it is damaged: then it cannot be read into nothing
                // either.
                if (isReadable(backup.path)) throw e else throw UnreadableRow("the backup is damaged")
            }
        } else {
            raw(backup.path) { it.copyInto(to) }
        }
        checkSound(to)
    }

    private fun isReadable(packed: Path): Boolean =
        try {
            unpack(packed, blackholeSink())
            true
        } catch (_: IOException) {
            false
        }

    /**
     * Opens a copy of [backup] in [scratch], a folder that is not there yet and goes again, and hands it to
     * [block]. The backup itself stays as it is, whatever version made it.
     */
    suspend fun <T> reading(
        backup: Backup,
        scratch: Path,
        block: suspend (FlashdanceCollection) -> Outcome<T>,
    ): Outcome<T> {
        val there =
            CollectionFiles(platform, DataFolder(scratch), clock, newId, newDevice, scheduler = scheduler)
        try {
            val copied =
                alone {
                    files.createDirectories(scratch)
                    take(backup, there.folder.collection)
                }
            if (copied is Outcome.Failure) return copied
            return when (val opened = there.open()) {
                is Outcome.Success ->
                    try {
                        block(opened.value)
                    } finally {
                        withContext(NonCancellable) { opened.value.close() }
                    }
                is Outcome.Failure -> opened
                is Outcome.No -> opened
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Default) { files.deleteRecursively(scratch) }
        }
    }

    // --- pictures and sounds

    /**
     * Removes the files that neither [collection] uses nor any backup. A deleted note keeps its files as long
     * as another device might bring it back. Does nothing when a backup cannot be read, since it might need
     * them. Gives how many files went.
     */
    suspend fun cleanMedia(collection: FlashdanceCollection): Outcome<Int> {
        val now = clock.now()
        val used = collection.reading { media(deletedSince = Stamp.at(now - UnusedMedia.KEPT, 0)) }
        if (used !is Outcome.Success) return Outcome.Success(0)
        return alone {
            if (files.exists(folder.media)) {
                val inBackups = backups().flatMap { mediaOf(it) }
                media.clean(used.value.map { it.id }.toSet() + inBackups, now)
            } else {
                0
            }
        }
    }

    private fun mediaOf(backup: Backup): List<MediaId> {
        if (!backup.isPacked) return mediaIn(backup.path).map { it.id }
        val list = folder.backups / (backup.path.name + Backup.USES)
        if (files.exists(list)) {
            return files.read(list) {
                generateSequence { readUtf8Line() }.map(::MediaId).toList()
            }
        }
        val unfinished = folder.backups / UNFINISHED
        try {
            take(backup, unfinished)
            return mediaIn(unfinished).map { it.id }
        } finally {
            files.delete(unfinished)
        }
    }

    private fun mediaIn(file: Path): List<Media> =
        raw(file) { connection ->
            val hasMedia =
                connection.number("SELECT count(*) FROM pragma_table_info('notes') WHERE name = 'media'") > 0
            if (!hasMedia) return@raw emptyList()
            connection.prepare("SELECT media FROM notes WHERE media != ''").use { rows ->
                buildList { while (rows.step()) addAll(mediaOf(rows.getText(0))) }
            }
        }

    // --- restoring

    /**
     * Puts [backup] in the collection's place, which must be closed first, and opens it. The file it
     * replaces is kept among the backups. Interrupted at any point, the next [open] finds either the old
     * collection or the restored one.
     */
    suspend fun restore(backup: Backup): Outcome<FlashdanceCollection> =
        alone {
            files.delete(incoming)
            val unfinished = folder.root / "flashdance.db.unfinished"
            files.delete(unfinished)
            take(backup, unfinished)
            val version = raw(unfinished) { it.number("PRAGMA user_version") }
            if (version > FlashdanceDatabase.VERSION) throw NewerCollection()
            raw(unfinished) { becomeAnotherDevice(it) }
            files.flush(unfinished)
            // From here on the restore will happen, now or at the next start.
            files.atomicMove(unfinished, incoming)
            openNow()
        }

    /**
     * Its old id has already been used for what was done since the backup, so this copy must not use it
     * again. See the plan's section 3.7.
     */
    private fun becomeAnotherDevice(connection: SQLiteConnection) {
        connection.prepare("INSERT OR REPLACE INTO sync_state (key, value) VALUES (?, ?)").use {
            it.bindText(1, SyncStateRow.DEVICE)
            it.bindLong(2, newDevice())
            it.step()
        }
    }

    private fun finishRestore() {
        if (!files.exists(incoming)) return
        if (files.exists(folder.collection)) {
            files.createDirectories(folder.backups)
            val kept = freeName(Backup.Reason.REPLACED)
            // The log goes first: with it, the old file is whole; without it, it would lose changes.
            LOGS.forEach { ending ->
                val log = folder.root / (folder.collection.name + ending)
                if (files.exists(log)) files.atomicMove(log, folder.backups / (kept.name + ending))
            }
            files.atomicMove(folder.collection, kept)
        }
        files.atomicMove(incoming, folder.collection)
    }

    // --- from when the app was called Recto

    /**
     * Copies what is in [former]'s folder to this one, and changes nothing there. The collection comes last
     * and gets its name when it is whole, so after an interruption the next [open] begins again, and goes
     * past the files that have arrived.
     */
    private suspend fun takeOver(former: FormerCollection) {
        if (!former.exists(files)) return
        val hold = former.hold() ?: throw FormerIsOpen()
        val workshop = folder.root / "arriving"
        val copies = CheckedCopies(files, workshop)
        try {
            files.deleteRecursively(workshop)
            files.createDirectories(workshop)
            former.copySettings(files, folder)
            copies.folder(former.folder.media, folder.media)
            // They come before the collection is looked at: if it is damaged, one of them can replace it.
            copies.folder(former.folder.backups, folder.backups)
            val hasRestored = files.exists(former.incoming)
            if (hasRestored && files.exists(former.collection)) {
                val replaced = arrived(former.collection, copies, workshop / "replaced.db")
                files.atomicMove(replaced, freeName(Backup.Reason.REPLACED))
            }
            val source = if (hasRestored) former.incoming else former.collection
            val whole = arrived(source, copies, workshop / "collection.db")
            // Recto may be opened again, and then two would sync under one id.
            raw(whole) { becomeAnotherDevice(it) }
            former.alsoCopy()
            files.flush(whole)
            files.atomicMove(whole, folder.collection)
        } finally {
            hold.close()
            files.deleteRecursively(workshop)
        }
    }

    /** What is in the collection [from], with its log, as one sound file at [to]. */
    private fun arrived(
        from: Path,
        copies: CheckedCopies,
        to: Path,
    ): Path {
        val copy = to.parent!! / "${to.name}.copy"
        // SQLite would write beside the original, so it only gets to see a copy.
        copies.file(from, copy)
        val log = from.parent!! / "${from.name}-wal"
        if (files.exists(log)) copies.file(log, copy.parent!! / "${copy.name}-wal")
        val version = raw(copy) { it.number("PRAGMA user_version") }
        if (version > FlashdanceDatabase.VERSION) throw NewerCollection()
        checkSound(copy)
        raw(copy) { it.copyInto(to) }
        checkSound(to)
        return to
    }

    // --- files

    private fun checkSound(file: Path) {
        val verdict =
            raw(file) { connection ->
                // So that SQLite's message quotes no broken names, over which Android could end the app.
                connection.execSQL("PRAGMA writable_schema = ON")
                val tables =
                    connection.number(
                        "SELECT count(*) FROM sqlite_master WHERE name IN ('cards', 'revlog')",
                    )
                if (tables == 2) connection.text("PRAGMA quick_check(1)") else "not a collection"
            }
        if (verdict != "ok") throw UnreadableRow(verdict)
    }

    private fun <T> raw(
        file: Path,
        block: (SQLiteConnection) -> T,
    ): T {
        val connection = driver.open(file.toString())
        return try {
            connection.execSQL("PRAGMA busy_timeout = 5000")
            block(connection)
        } finally {
            connection.close()
        }
    }

    private companion object {
        val LOGS = listOf("-wal", "-shm")
        const val UNFINISHED = "unfinished.tmp"
        const val FNV_START = -3750763034362895579L
        const val FNV_PRIME = 1099511628211L
    }
}

/** The file's schema is one this version does not know. */
internal class NewerCollection : Exception("The collection is from a newer version")

/**
 * SQLite's messages quote the names in a file, and Android ends an app that is given one with broken
 * characters, at least in debug builds. While the schema may be written, SQLite quotes nothing. Flashdance's
 * own names are plain. What was read of the schema this way is forgotten again, since SQLite forgives more in
 * it.
 */
private fun SQLiteConnection.refuseBrokenNames() {
    execSQL("PRAGMA writable_schema = ON")
    val isPlain =
        prepare("SELECT type, name, tbl_name, sql FROM sqlite_master").use { row ->
            generateSequence { row.step().takeIf { it } }.all {
                (0 until row.getColumnCount()).all { at ->
                    row.isNull(at) || row.getBlob(at).all { it >= 0 }
                }
            }
        }
    execSQL("PRAGMA writable_schema = RESET")
    if (!isPlain) throw UnreadableRow("the names of the tables are damaged")
}

/** Whatever is still in the source's write-ahead log is in the copy; the copy has no log of its own. */
private fun SQLiteConnection.copyInto(file: Path) =
    prepare("VACUUM INTO ?").use {
        it.bindText(1, file.toString())
        it.step()
    }

private fun SQLiteConnection.text(sql: String): String =
    prepare(sql).use {
        it.step()
        it.getText(0)
    }

private fun SQLiteConnection.number(sql: String): Int =
    prepare(sql).use {
        it.step()
        it.getLong(0).toInt()
    }

/** Waits until [file] is on the disk and not only in the system's memory. */
private fun FileSystem.flush(file: Path) = openReadWrite(file, mustExist = true).use { it.flush() }
