package dev.flashdance.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.flashdance.core.Command
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The schema of every version there has been. */
internal val schemas =
    File(System.getProperty("flashdance.root"), "shared/data/schemas/dev.flashdance.data.FlashdanceDatabase")
        .listFiles()!!
        .filter { it.extension == "json" }
        .associate { it.nameWithoutExtension.toInt() to Json.parseToJsonElement(it.readText()) }
        .toSortedMap()

private fun JsonElement.at(key: String) = jsonObject.getValue(key)

private fun JsonElement.text(key: String) = at(key).jsonPrimitive.content

/** The tables of [schema], empty. */
internal fun SQLiteConnection.create(schema: JsonElement) {
    val database = schema.at("database")
    database.at("entities").jsonArray.forEach { table ->
        fun sql(from: JsonElement) = from.text("createSql").replace("\${TABLE_NAME}", table.text("tableName"))
        execSQL(sql(table))
        table.jsonObject["indices"]?.jsonArray?.forEach { execSQL(sql(it)) }
    }
    database.at("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
}

/**
 * Makes a collection from every exported schema, as the version of Flashdance that had it would have, and
 * opens it with this one. A new schema version is covered as soon as its file is there.
 */
class MigrationTest {
    @Test
    fun everyVersionHasItsSchema() =
        assertEquals((1..FlashdanceDatabase.VERSION).toList(), schemas.keys.toList())

    @Test
    fun everyVersionOpens() =
        schemas.forEach { (version, schema) ->
            storageTest {
                platform.files.createDirectories(folder.root)
                BundledSQLiteDriver().open(folder.collection.toString()).apply {
                    create(schema)
                    // Columns that every version has had. A later one adds its own rows here.
                    execSQL("INSERT INTO meta VALUES ('collection_id', 'kept')")
                    execSQL(
                        "INSERT INTO decks (id, name, position, deleted, stamp, stamp_by) " +
                            "VALUES (x'00112233445566778899aabbccddeeff', 'Old', 0, 0, 1, 1)",
                    )
                    execSQL("PRAGMA user_version = $version")
                    close()
                }
                val collection = open()
                assertEquals("kept", collection.id().value())
                assertEquals(
                    listOf("Old"),
                    collection
                        .decks()
                        .first()
                        .decks
                        .map { it.deck.name },
                )
                collection.run(Command.CreateDeck("New")).value()
                val copies = files.backups().filter { it.reason == Backup.Reason.BEFORE_UPDATE }
                assertEquals(if (version < FlashdanceDatabase.VERSION) 1 else 0, copies.size)
                assertTrue(collection.integrity() == "ok")
            }
        }
}
