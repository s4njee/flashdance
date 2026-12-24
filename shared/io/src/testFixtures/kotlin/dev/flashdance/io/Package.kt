package dev.flashdance.io

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.squareup.zstd.okio.zstdCompress
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/** A package made up for a test, to the layout Anki writes. */
class Package {
    class Type(
        val id: Long,
        val name: String,
        val fields: List<String>,
        val templates: List<Pair<String, String>>,
        val isCloze: Boolean = false,
    )

    class Made(
        val id: Long,
        val type: Long,
        val fields: List<String>,
        val tags: String = "",
        val cards: List<String>,
        val guid: String = "guid$id",
    )

    /** Of a card: ord, did, type, queue, due, ivl, factor, reps, lapses, left, odue, odid, data. */
    fun card(
        ord: Int = 0,
        deck: Long = 1,
        type: Int = 0,
        queue: Int = type,
        due: Long = 0,
        ivl: Long = 0,
        factor: Int = 0,
        reps: Int = 0,
        lapses: Int = 0,
        left: Int = 0,
        odue: Long = 0,
        odid: Long = 0,
        data: String = "",
    ) = "$ord, $deck, $type, $queue, $due, $ivl, $factor, $reps, $lapses, $left, $odue, $odid, '$data'"

    val decks = linkedMapOf(1L to "Default")
    val types = mutableListOf(BASIC)
    val notes = mutableListOf<Made>()

    /** Id, card, ease, ivl, lastIvl, factor, time, type. */
    val reviews = mutableListOf<String>()
    var created = 1_766_275_200L // 2025-12-21T00:00:00Z

    /** Pictures and sounds, under the names that notes use. */
    val media = linkedMapOf<String, ByteArray>()

    /** Run last, to make something wrong. */
    val damage = mutableListOf<String>()

    fun note(
        id: Long,
        vararg fields: String,
        type: Long = BASIC.id,
        tags: String = "",
        cards: List<String> = listOf(card()),
    ) {
        notes += Made(id, type, fields.toList(), tags, cards)
    }

    private fun text(value: String) = "'" + value.replace("'", "''") + "'"

    private fun json(value: String) =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

    fun database(
        files: FileSystem,
        folder: Path,
        isSplit: Boolean,
    ): ByteArray {
        val file = folder / "making.db"
        files.delete(file)
        val connection = BundledSQLiteDriver().open(file.toString())
        try {
            connection.fill(isSplit)
        } finally {
            connection.close()
        }
        return files.read(file) { readByteArray() }.also { files.delete(file) }
    }

    private fun SQLiteConnection.fill(isSplit: Boolean) {
        execSQL(
            "CREATE TABLE col (id integer PRIMARY KEY, crt integer, mod integer, scm integer, ver integer, " +
                "dty integer, usn integer, ls integer, conf text, models text, decks text, dconf text, " +
                "tags text)",
        )
        execSQL(
            "CREATE TABLE notes (id integer PRIMARY KEY, guid text, mid integer, mod integer, " +
                "usn integer, tags text, flds text, sfld integer, csum integer, flags integer, data text)",
        )
        execSQL(
            "CREATE TABLE cards (id integer PRIMARY KEY, nid integer, did integer, ord integer, " +
                "mod integer, usn integer, type integer, queue integer, due integer, ivl integer, " +
                "factor integer, reps integer, lapses integer, left integer, odue integer, odid integer, " +
                "flags integer, data text)",
        )
        execSQL(
            "CREATE TABLE revlog (id integer PRIMARY KEY, cid integer, usn integer, ease integer, " +
                "ivl integer, lastIvl integer, factor integer, time integer, type integer)",
        )
        var models = ""
        var described = ""
        if (isSplit) {
            splitTables()
        } else {
            models = types.joinToString(",", "{", "}") { "\"${it.id}\":${it.json()}" }
            described =
                decks.entries.joinToString(",", "{", "}") { (id, name) ->
                    "\"$id\":{\"id\":$id,\"name\":${json(name)}}"
                }
        }
        execSQL(
            "INSERT INTO col (id, crt, ver, models, decks) VALUES (1, $created, 11, ${text(models)}, " +
                "${text(described)})",
        )
        execSQL("BEGIN")
        notes.forEach { note ->
            val fields = text(note.fields.joinToString("\u001f"))
            execSQL(
                "INSERT INTO notes (id, guid, mid, tags, flds) VALUES " +
                    "(${note.id}, ${text(note.guid)}, ${note.type}, ${text(note.tags)}, $fields)",
            )
            note.cards.forEachIndexed { n, card ->
                execSQL(
                    "INSERT INTO cards (id, nid, ord, did, type, queue, due, ivl, factor, reps, " +
                        "lapses, left, odue, odid, data) VALUES (${note.id * 10 + n}, ${note.id}, $card)",
                )
            }
        }
        reviews.forEach {
            execSQL("INSERT INTO revlog (id, cid, ease, ivl, lastIvl, factor, time, type) VALUES ($it)")
        }
        execSQL("COMMIT")
        damage.forEach { execSQL(it) }
    }

    private fun Type.json(): String {
        val fields =
            fields.withIndex().joinToString(",") { (n, name) -> "{\"name\":${json(name)},\"ord\":$n}" }
        val templates =
            templates.withIndex().joinToString(",") { (n, it) ->
                "{\"name\":\"Card\",\"ord\":$n,\"qfmt\":${json(it.first)},\"afmt\":${json(it.second)}}"
            }
        return "{\"id\":$id,\"name\":${json(name)},\"type\":${if (isCloze) 1 else 0}," +
            "\"flds\":[$fields],\"tmpls\":[$templates]}"
    }

    private fun SQLiteConnection.splitTables() {
        execSQL("CREATE TABLE decks (id integer PRIMARY KEY, name text, common blob)")
        execSQL("CREATE TABLE notetypes (id integer PRIMARY KEY, name text, config blob)")
        execSQL(
            "CREATE TABLE fields (ntid integer, ord integer, name text, config blob, " +
                "PRIMARY KEY (ntid, ord)) WITHOUT ROWID",
        )
        execSQL(
            "CREATE TABLE templates (ntid integer, ord integer, name text, config blob, " +
                "PRIMARY KEY (ntid, ord)) WITHOUT ROWID",
        )
        decks.forEach { (id, name) ->
            execSQL("INSERT INTO decks (id, name) VALUES ($id, ${text(name)} )".replace("::", "\u001f"))
        }
        types.forEach { type ->
            val kind = if (type.isCloze) "X'0801'" else "X'1a0161'"
            execSQL("INSERT INTO notetypes VALUES (${type.id}, ${text(type.name)}, $kind)")
            type.fields.forEachIndexed { n, name ->
                execSQL("INSERT INTO fields VALUES (${type.id}, $n, ${text(name)}, X'')")
            }
            type.templates.forEachIndexed { n, (question, answer) ->
                val config = message(1, question) + message(2, answer)
                execSQL("INSERT INTO templates VALUES (${type.id}, $n, 'Card', X'${config.toHexString()}')")
            }
        }
        // Over these SQLite gives up, once their order is Anki's.
        execSQL("CREATE UNIQUE INDEX idx_decks_name ON decks (name)")
        execSQL("CREATE UNIQUE INDEX idx_notetypes_name ON notetypes (name)")
        execSQL("CREATE UNIQUE INDEX idx_fields_name_ntid ON fields (name, ntid)")
        execSQL("CREATE INDEX idx_templates_name_ntid ON templates (name, ntid)")
        // Anki's own way to compare names, which nobody else has. It can only be named behind SQLite's back.
        execSQL("PRAGMA writable_schema = ON")
        execSQL(
            "UPDATE sqlite_master SET sql = " +
                "replace(sql, 'name text', 'name text NOT NULL COLLATE unicase') WHERE name IN ('decks', 'notetypes', 'fields', 'templates')",
        )
        execSQL("PRAGMA writable_schema = OFF")
    }

    private fun message(
        field: Int,
        value: String,
    ) = message(field, value.encodeToByteArray())

    private fun message(
        field: Int,
        content: ByteArray,
    ): ByteArray {
        val length = mutableListOf<Byte>()
        var left = content.size
        while (left > 0x7f) {
            length += (left and 0x7f or 0x80).toByte()
            left = left ushr 7
        }
        length += left.toByte()
        return byteArrayOf((field * 8 + 2).toByte()) + length + content
    }

    /** The three layouts there have been. */
    enum class Layout { OLDEST, OLDER, NEWER }

    fun write(
        files: FileSystem,
        folder: Path,
        layout: Layout,
    ): Path {
        val database = database(files, folder, isSplit = layout == Layout.NEWER)
        val update = Package().apply { note(1, "Please update to the latest Anki version", "x") }
        val entries =
            when (layout) {
                Layout.OLDEST -> listOf("collection.anki2" to database)
                Layout.OLDER ->
                    listOf(
                        "collection.anki2" to update.database(files, folder, false),
                        "collection.anki21" to database,
                    )
                Layout.NEWER ->
                    listOf(
                        "collection.anki2" to update.database(files, folder, false),
                        "collection.anki21b" to packed(database),
                    )
            }
        return (folder / "${layout.name}.apkg").also { path ->
            files.write(path) { write(zip(entries + files(isPacked = layout == Layout.NEWER))) }
        }
    }

    private fun files(isPacked: Boolean): List<Pair<String, ByteArray>> {
        val names = media.keys.withIndex()
        val list =
            if (isPacked) {
                names.fold(ByteArray(0)) { all, (_, name) -> all + message(1, message(1, name)) }
            } else {
                names.joinToString(",", "{", "}") { (n, name) -> "\"$n\":${json(name)}" }.encodeToByteArray()
            }
        val all = listOf("media" to list) + media.values.withIndex().map { (n, it) -> "$n" to it }
        return if (isPacked) all.map { (name, content) -> name to packed(content) } else all
    }

    companion object {
        val BASIC =
            Type(
                100,
                "Basic",
                listOf("Front", "Back"),
                listOf(
                    "{{Front}}" to "{{FrontSide}}<hr>{{Back}}",
                ),
            )
        val REVERSED =
            Type(
                200,
                "Basic (optional reversed card)",
                listOf("Front", "Back", "Add Reverse"),
                listOf(
                    "{{Front}}" to "{{FrontSide}}<hr>{{Back}}",
                    "{{#Add Reverse}}{{Back}}{{/Add Reverse}}" to "{{FrontSide}}<hr>{{Front}}",
                ),
            )
        val CLOZE =
            Type(
                300,
                "Cloze",
                listOf("Text", "Back Extra"),
                listOf("{{cloze:Text}}" to "{{cloze:Text}}<br>{{Back Extra}}"),
                isCloze = true,
            )

        fun packed(content: ByteArray): ByteArray {
            val out = Buffer()
            (out as okio.Sink).zstdCompress().buffer().use { it.write(content) }
            return out.readByteArray()
        }

        /** Entries as they are, without compression. */
        fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
            val out = Buffer()
            val list = Buffer()
            entries.forEach { (name, content) ->
                val at = out.size.toInt()
                val path = name.encodeToByteArray()

                fun Buffer.common() {
                    writeShortLe(10).writeShortLe(0x800).writeShortLe(0).writeIntLe(0x210000)
                    writeIntLe(crc(content)).writeIntLe(content.size).writeIntLe(content.size)
                    writeShortLe(path.size).writeShortLe(0)
                }
                out
                    .writeIntLe(0x04034b50)
                    .apply { common() }
                    .write(path)
                    .write(content)
                list.writeIntLe(0x02014b50).writeShortLe(10).apply { common() }
                list
                    .writeShortLe(0)
                    .writeShortLe(0)
                    .writeShortLe(0)
                    .writeIntLe(0)
                    .writeIntLe(at)
                    .write(path)
            }
            val at = out.size.toInt()
            val length = list.size.toInt()
            out.writeAll(list)
            out.writeIntLe(0x06054b50).writeShortLe(0).writeShortLe(0)
            out
                .writeShortLe(
                    entries.size,
                ).writeShortLe(entries.size)
                .writeIntLe(length)
                .writeIntLe(at)
                .writeShortLe(0)
            return out.readByteArray()
        }

        private val CRCS =
            IntArray(256) { n ->
                (0..7).fold(n) { c, _ ->
                    if (c and 1 !=
                        0
                    ) {
                        (c ushr 1) xor -0x12477ce0
                    } else {
                        c ushr 1
                    }
                }
            }

        private fun crc(content: ByteArray) =
            content.fold(-1) { c, byte -> CRCS[(c xor byte.toInt()) and 0xff] xor (c ushr 8) }.inv()
    }
}
