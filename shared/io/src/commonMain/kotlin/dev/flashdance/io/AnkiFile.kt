package dev.flashdance.io

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.execSQL
import com.squareup.zstd.okio.zstdDecompress
import dev.flashdance.data.MediaStore
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.openZip
import okio.use
import kotlin.random.Random

/** The package cannot be used, for a reason that is its own fault. */
internal class BadPackage(
    val reason: Reason,
    cause: Throwable? = null,
) : Exception(reason.name, cause) {
    enum class Reason { UNREADABLE, TOO_LARGE }
}

/** What a package may take. They are far above what people have, and well below what harms a phone. */
class AnkiLimits(
    /** The database inside, unpacked. */
    val database: Long = 1L shl 30,
    /** The zip's list of files, which is held in memory. */
    val directory: Long = 64L shl 20,
    /** The fields of one note. */
    val note: Int = 200_000,
    /** Descriptions of all decks or note types, in the older formats. */
    val description: Int = 32 shl 20,
    /** Reviews of the cards that are read together, some hundreds. */
    val reviews: Int = 200_000,
    /** Gaps in one cloze. */
    val gaps: Int = 500,
    /** One picture or sound. */
    val file: Int = MediaStore.LARGEST,
    /** All of them together, unpacked. */
    val files: Long = 4L shl 30,
    /** Pictures and sounds of one note. */
    val filesInNote: Int = 50,
)

/** How a card of some type is asked. */
internal class AnkiTemplate(
    val name: String,
    val question: String,
    val answer: String,
)

internal class AnkiType(
    val fields: List<String>,
    val templates: List<AnkiTemplate>,
    val isCloze: Boolean,
)

internal class AnkiNote(
    val id: Long,
    val guid: String,
    val type: Long,
    val tags: String,
    val fields: List<String>,
)

internal class AnkiCard(
    val id: Long,
    val note: Long,
    val ord: Int,
    val deck: Long,
    val type: Int,
    val queue: Int,
    val due: Long,
    val interval: Long,
    val ease: Int,
    val reps: Int,
    val lapses: Int,
    val left: Int,
    val hasFsrs: Boolean,
)

internal class AnkiReview(
    /** When, in milliseconds. */
    val id: Long,
    val card: Long,
    val ease: Int,
    val interval: Long,
    val lastInterval: Long,
    val factor: Int,
    val tookMs: Long,
    val type: Int,
)

/**
 * The database of an `.apkg` from anywhere, and so not to be trusted. Only three names are looked for in the
 * zip, and what is found is written to a file named here: no name in the package is ever used as a path. The
 * database is only read, and only plain tables of it, since a view or a computed column could do work.
 */
internal class AnkiFile private constructor(
    private val connection: SQLiteConnection,
    private val limits: AnkiLimits,
    val media: AnkiMedia,
) {
    private val isSplit = "notetypes" in tables("notetypes", "templates", "fields", "decks")

    init {
        if (tables("notes", "cards", "revlog", "col").size < 4) throw BadPackage(BadPackage.Reason.UNREADABLE)
    }

    /** Which of [names] there are. */
    private fun tables(vararg names: String): Set<String> =
        rows(
            "SELECT name, type, substr(sql, 1, 10000) FROM sqlite_master " +
                "WHERE lower(name) IN (${names.joinToString { "'$it'" }})",
        ) { row ->
            val sql = row.getText(2)
            if (row.getText(1) != "table" ||
                !PLAIN_TABLE.containsMatchIn(sql) ||
                COMPUTED.containsMatchIn(sql)
            ) {
                throw BadPackage(BadPackage.Reason.UNREADABLE)
            }
            row.getText(0).lowercase()
        }.toSet()

    /** The day its counting begins, in seconds. */
    val created: Long = rows("SELECT crt FROM col LIMIT 1") { it.getLong(0) }.firstOrNull() ?: 0

    val noteCount: Int = rows("SELECT count(*) FROM notes") { it.getLong(0) }.single().toInt()

    /** The path of each deck, outermost first. */
    fun decks(): Map<Long, List<String>> =
        if (isSplit) {
            // Nothing may compare or sort these names: they have a collation only Anki knows.
            rows("SELECT id, substr(name, 1, $NAME) FROM decks LIMIT $PARTS") {
                it.getLong(0) to
                    it.getText(1).split('\u001f')
            }
        } else {
            described("decks")
            rows(
                "SELECT j.key, substr(json_extract(j.value, '$.name'), 1, $NAME) " +
                    "FROM col, json_each(col.decks) j",
            ) { it.getText(0).toLong() to it.getText(1).split("::") }
        }.toMap()

    fun types(): Map<Long, AnkiType> = if (isSplit) splitTypes() else describedTypes()

    private fun splitTypes(): Map<Long, AnkiType> {
        listOf(
            "templates",
            "notetypes",
        ).forEach {
            atMost(limits.description, "sum(length(config)) FROM (SELECT config FROM $it LIMIT $PARTS)")
        }
        val fields =
            rows("SELECT ntid, ord, substr(name, 1, $NAME) FROM fields LIMIT $PARTS") {
                Triple(it.getLong(0), it.getLong(1), it.getText(2))
            }.groupBy { it.first }
        val templates =
            rows("SELECT ntid, ord, config, substr(name, 1, $NAME) FROM templates LIMIT $PARTS") {
                val config = Protobuf(it.getBlob(2))
                Triple(
                    it.getLong(0),
                    it.getLong(1),
                    AnkiTemplate(it.getText(3), config.text(1), config.text(2)),
                )
            }.groupBy { it.first }
        return rows("SELECT id, config FROM notetypes LIMIT $PARTS") { row ->
            val id = row.getLong(0)
            id to
                AnkiType(
                    fields[id].orEmpty().sortedBy { it.second }.map { it.third },
                    templates[id].orEmpty().sortedBy { it.second }.map { it.third },
                    Protobuf(row.getBlob(1)).number(1) == 1L,
                )
        }.toMap()
    }

    private fun describedTypes(): Map<Long, AnkiType> {
        described("models")

        fun parts(
            list: String,
            vararg names: String,
        ) = rows(
            "SELECT m.key, coalesce(json_extract(p.value, '$.ord'), p.key), " +
                names.joinToString { "coalesce(json_extract(p.value, '$.$it'), '')" } +
                " FROM col, json_each(col.models) m, json_each(m.value, '$.$list') p",
        ) { row ->
            Triple(
                row.getText(0).toLong(),
                row.getLong(1),
                names.indices.map { row.getText(it + 2) },
            )
        }.groupBy({ it.first }, { it.second to it.third })
            .mapValues { (_, all) -> all.sortedBy { it.first }.map { it.second } }

        val fields = parts("flds", "name")
        val templates = parts("tmpls", "name", "qfmt", "afmt")
        return rows("SELECT m.key, json_extract(m.value, '$.type') FROM col, json_each(col.models) m") {
            val id = it.getText(0).toLong()
            id to
                AnkiType(
                    fields[id].orEmpty().map { (name) -> name },
                    templates[id].orEmpty().map { (name, question, answer) ->
                        AnkiTemplate(name.take(NAME), question, answer)
                    },
                    !it.isNull(1) && it.getLong(1) == 1L,
                )
        }.toMap()
    }

    private fun described(column: String) = atMost(limits.description, "length($column) FROM col LIMIT 1")

    private fun atMost(
        most: Int,
        what: String,
    ) {
        val length = rows("SELECT $what") { it.getLong(0) }.firstOrNull() ?: 0
        if (length > most) throw BadPackage(BadPackage.Reason.TOO_LARGE)
    }

    /** The next notes after the one with the number [after]. One that is too long has no fields. */
    fun notes(
        after: Long,
        most: Int,
    ): List<AnkiNote> =
        rows(
            "SELECT id, substr(guid, 1, $NAME), mid, substr(tags, 1, ${limits.note}), " +
                "CASE WHEN length(flds) <= ${limits.note} THEN flds END " +
                "FROM notes WHERE id > $after ORDER BY id LIMIT $most",
        ) {
            val fields = if (it.isNull(4)) emptyList() else it.getText(4).split('\u001f')
            AnkiNote(it.getLong(0), it.getText(1), it.getLong(2), it.getText(3), fields)
        }

    /** A card in a filtered deck is given as it was at home. */
    fun cards(notes: List<AnkiNote>): Map<Long, List<AnkiCard>> =
        rows(
            "SELECT id, nid, ord, CASE WHEN odid != 0 THEN odid ELSE did END, type, queue, " +
                "CASE WHEN odid != 0 AND odue != 0 THEN odue ELSE due END, ivl, factor, reps, " +
                "lapses, left, substr(data, 1, $NAME) FROM cards WHERE nid IN (${notes.joinToString {
                    "${it.id}"
                }}) " +
                "ORDER BY nid, ord LIMIT ${notes.size.toLong() * limits.gaps}",
        ) {
            AnkiCard(
                id = it.getLong(0),
                note = it.getLong(1),
                ord = it.int(2),
                deck = it.getLong(3),
                type = it.int(4),
                queue = it.int(5),
                due = it.getLong(6),
                interval = it.getLong(7),
                ease = it.int(8),
                reps = it.int(9),
                lapses = it.int(10),
                left = it.int(11),
                hasFsrs = !it.isNull(12) && FSRS.containsMatchIn(it.getText(12)),
            )
        }.groupBy { it.note }

    /** The reviews of each of [cards], in the order they were given. */
    fun reviews(cards: List<AnkiCard>): Map<Long, List<AnkiReview>> =
        cards.chunked(IN_ONE_QUERY).fold(HashMap<Long, MutableList<AnkiReview>>()) { all, some ->
            rows(
                "SELECT id, cid, ease, ivl, lastIvl, factor, time, type FROM revlog " +
                    "WHERE cid IN (${some.joinToString {
                        "${it.id}"
                    }}) ORDER BY cid, id LIMIT ${limits.reviews}",
            ) {
                AnkiReview(
                    id = it.getLong(0),
                    card = it.getLong(1),
                    ease = it.int(2),
                    interval = it.getLong(3),
                    lastInterval = it.getLong(4),
                    factor = it.int(5),
                    tookMs = it.getLong(6),
                    type = it.int(7),
                )
            }.also { if (it.size >= limits.reviews) throw BadPackage(BadPackage.Reason.TOO_LARGE) }
                .groupByTo(all) { it.card }
            all
        }

    private fun SQLiteStatement.int(column: Int) =
        getLong(column).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

    private fun <T> rows(
        sql: String,
        read: (SQLiteStatement) -> T,
    ): List<T> =
        reading {
            connection.prepare(sql).use { statement ->
                buildList { while (statement.step()) add(read(statement)) }
            }
        }

    companion object {
        /** Newest first: a package may hold an older file that only says "please update Anki". */
        private val COLLECTIONS = listOf("collection.anki21b", "collection.anki21", "collection.anki2")
        private val PLAIN_TABLE = Regex("^\\s*CREATE\\s+TABLE\\s", RegexOption.IGNORE_CASE)
        private val COMPUTED = Regex("\\bAS\\s*\\(", RegexOption.IGNORE_CASE)
        private val FSRS = Regex("\"[sd]\"\\s*:")
        private val WHOLE = listOf("col", "notes", "cards", "revlog")
        private const val NAME = 1_000
        private const val IN_ONE_QUERY = 500

        /** Decks, and fields of all note types. */
        private const val PARTS = 100_000

        /** Unpacks [file] into a new file in [scratch], which is gone again when [block] is done. */
        suspend fun <T> open(
            files: FileSystem,
            file: Path,
            scratch: Path,
            limits: AnkiLimits,
            block: suspend (AnkiFile) -> T,
        ): T {
            files.createDirectories(scratch)
            val database = scratch / "anki-${Random.nextLong().toULong()}.db"
            try {
                val media = unpack(files, file, database, limits)
                val connection =
                    reading { BundledSQLiteDriver().open(database.toString(), SQLITE_OPEN_READONLY) }
                try {
                    reading { connection.execSQL("PRAGMA trusted_schema = OFF") }
                    connection.check()
                    return block(AnkiFile(connection, limits, media))
                } finally {
                    connection.close()
                }
            } finally {
                files.delete(database, mustExist = false)
            }
        }

        /**
         * Pages that point to one another in circles, or thousands of times to the same one, could keep even
         * a count busy for ever. This visits each page once and says so.
         *
         * SQLite's messages quote the names in a file. Android ends an app that is given a message with
         * broken characters, at least in debug builds, so a file has to have plain names, as all of Anki's
         * are. With a schema that may be written, though this file is not, SQLite quotes nothing until that
         * is known.
         */
        private fun SQLiteConnection.check() {
            val isPlain =
                reading {
                    execSQL("PRAGMA writable_schema = ON")
                    val plain =
                        prepare("SELECT type, name, tbl_name, sql FROM sqlite_master").use { row ->
                            generateSequence { row.step().takeIf { it } }.all {
                                (0 until row.getColumnCount()).all { at ->
                                    row.isNull(at) || row.getBlob(at).all { it >= 0 }
                                }
                            }
                        }
                    execSQL("PRAGMA writable_schema = OFF")
                    plain
                }
            if (!isPlain) throw BadPackage(BadPackage.Reason.UNREADABLE)
            // One by one, and not the others: those have an index in an order that only Anki knows, over
            // which SQLite would give up. Of those, nothing is read without a limit.
            WHOLE.forEach { table ->
                val verdict =
                    reading {
                        prepare("PRAGMA quick_check($table)").use { if (it.step()) it.getText(0) else "" }
                    }
                if (verdict != "ok") throw BadPackage(BadPackage.Reason.UNREADABLE)
            }
        }

        private fun unpack(
            files: FileSystem,
            file: Path,
            to: Path,
            limits: AnkiLimits,
        ): AnkiMedia {
            if (reading { directoryBytes(files, file) } > limits.directory) {
                throw BadPackage(BadPackage.Reason.TOO_LARGE)
            }
            val zip = reading { files.openZip(file) }
            val root = "/".toPath()
            val name =
                COLLECTIONS.find { zip.exists(root / it) } ?: throw BadPackage(BadPackage.Reason.UNREADABLE)
            reading { zip.source(root / name) }.use { packed ->
                (if (name.endsWith("b")) packed.zstdDecompress() else packed).use { plain ->
                    // What goes wrong with writing is this device's trouble, and not the package's.
                    files.sink(to).buffer().use { sink ->
                        copy(plain, limits.database) { sink.write(it, it.size) }
                    }
                }
            }
            return AnkiMedia(zip, isPacked = name.endsWith("b"), limits)
        }

        private fun copy(
            from: Source,
            most: Long,
            write: (Buffer) -> Unit,
        ) {
            val some = Buffer()
            var written = 0L
            while (true) {
                val read = reading { from.read(some, PIECE) }
                if (read < 0) return
                written += read
                if (written > most) throw BadPackage(BadPackage.Reason.TOO_LARGE)
                write(some)
            }
        }

        private const val PIECE = 64L * 1024
    }
}
