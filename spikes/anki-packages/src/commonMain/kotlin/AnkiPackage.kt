package dev.flashdance.spike.anki

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import com.squareup.zstd.okio.zstdDecompress
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.openZip
import okio.use

class AnkiPackage(
    val format: String,
    val decks: Map<Long, String>,
    val fieldNames: Map<Long, List<String>>,
    val notes: Int,
    val cards: Int,
    val reviews: Int,
    val sample: List<String>,
)

/** Newest first: a package may hold an older file that only says "please update Anki". */
private val collections = listOf("collection.anki21b", "collection.anki21", "collection.anki2")

/** Reads an `.apkg` in shared code. [scratch] is a folder the unpacked collection may be written to. */
fun readAnkiPackage(
    files: FileSystem,
    file: Path,
    scratch: Path,
): AnkiPackage {
    val zip = files.openZip(file)
    val name = collections.first { zip.exists("/".toPath() / it) }
    files.createDirectories(scratch)
    val database = scratch / "collection.db"
    zip.source("/".toPath() / name).use { packed ->
        val plain = if (name.endsWith("b")) packed.zstdDecompress() else packed
        files.sink(database).buffer().use { it.writeAll(plain) }
    }
    val connection = BundledSQLiteDriver().open(database.toString(), SQLITE_OPEN_READONLY)
    try {
        return connection.read(name)
    } finally {
        connection.close()
        files.delete(database)
    }
}

private fun SQLiteConnection.read(format: String): AnkiPackage {
    val split =
        rows("SELECT count(*) FROM sqlite_master WHERE name = 'notetypes'") { it.getLong(0) }.single() > 0
    val decks: Map<Long, String>
    val fields: Map<Long, List<String>>
    if (split) {
        // No ORDER BY or comparison on `name`: it has a collation, `unicase`, that only Anki knows.
        decks =
            rows(
                "SELECT id, name FROM decks",
            ) { it.getLong(0) to it.getText(1).replace("\u001f", "::") }.toMap()
        fields =
            rows("SELECT ntid, ord, name FROM fields") { Triple(it.getLong(0), it.getLong(1), it.getText(2)) }
                .groupBy { it.first }
                .mapValues { (_, all) -> all.sortedBy { it.second }.map { it.third } }
    } else {
        decks =
            rows("SELECT j.key, json_extract(j.value, '$.name') FROM col, json_each(col.decks) j") {
                it.getText(0).toLong() to it.getText(1)
            }.toMap()
        fields =
            rows(
                "SELECT m.key, json_extract(f.value, '$.name') " +
                    "FROM col, json_each(col.models) m, json_each(m.value, '$.flds') f",
            ) { it.getText(0).toLong() to it.getText(1) }.groupBy({ it.first }, { it.second })
    }

    fun count(table: String) = rows("SELECT count(*) FROM $table") { it.getLong(0).toInt() }.single()
    return AnkiPackage(
        format,
        decks,
        fields,
        count("notes"),
        count("cards"),
        count("revlog"),
        rows(
            "SELECT n.flds, c.ord, c.type, c.ivl, c.factor FROM notes n JOIN cards c ON c.nid = n.id ORDER BY n.id, c.ord LIMIT 6",
        ) {
            it.getText(0).split("\u001f").joinToString(" | ") +
                "  [ord ${it.getLong(1)}, type ${it.getLong(2)}, ivl ${it.getLong(3)}, ease ${it.getLong(4)}]"
        },
    )
}

private fun <T> SQLiteConnection.rows(
    sql: String,
    read: (SQLiteStatement) -> T,
): List<T> {
    val statement = prepare(sql)
    try {
        return buildList { while (statement.step()) add(read(statement)) }
    } finally {
        statement.close()
    }
}
