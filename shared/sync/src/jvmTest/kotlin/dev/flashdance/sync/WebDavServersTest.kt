package dev.flashdance.sync

import dev.flashdance.core.Command
import dev.flashdance.core.Editor
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.MemoryStorage
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.TestClock
import dev.flashdance.core.run
import dev.flashdance.core.view
import dev.flashdance.data.MediaStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

/** Against a real server, when one is named with -Pwebdav: see AGENTS.md. It is left as it was. */
class WebDavServersTest {
    private val server = System.getProperty("flashdance.webdav").split(',')

    private fun storage(password: String? = null): WebDavStorage {
        assumeTrue("no server named", server.size == 3)
        return WebDavStorage(server[0], server[1], password ?: server[2])
    }

    @Test
    fun aFileThatIsThereStays() =
        runBlocking {
            val storage = storage()
            storage.check()
            val folder = "recto/test-${Random.nextLong().toULong()}"
            assertEquals(emptyList(), storage.list("$folder/"))
            assertNull(storage.get("$folder/a"))
            val large = Random(1).nextBytes(3_000_000)
            assertEquals(true, storage.put("$folder/large", large))
            assertContentEquals(large, storage.get("$folder/large"))
            repeat(5) { round ->
                val won =
                    (1..12)
                        .map { n -> async { putIfNotBusy(storage, "$folder/$round", n) } }
                        .awaitAll()
                        .count { it }
                // Apache looks first and writes then, so of those at the very same moment several may be told
                // that they were first. Sync does not depend on it: the names have the device's id in them.
                assertTrue(won >= 1, "round $round")
                val content = storage.get("$folder/$round")
                assertFalse(storage.put("$folder/$round", byteArrayOf(100)), "once it is there, it stays")
                assertContentEquals(content, storage.get("$folder/$round"))
            }
            assertEquals(6, storage.list("$folder/").size)
            storage.list("$folder/").forEach { storage.delete(it) }
            assertEquals(emptyList(), storage.list("$folder/"))
        }

    /** Nextcloud turns away some of those that come together, and sync tries again later. */
    private suspend fun putIfNotBusy(
        storage: WebDavStorage,
        name: String,
        n: Int,
    ): Boolean =
        try {
            storage.put(name, byteArrayOf(n.toByte()))
        } catch (e: StorageTrouble) {
            if (e.trouble.passes) false else throw e
        }

    @Test
    fun aWrongPasswordIsNamed() {
        val wrong = storage("wrong")
        assertEquals(
            Trouble.SIGNED_OUT,
            assertFailsWith<StorageTrouble> { runBlocking { wrong.check() } }.trouble,
        )
    }

    @Test
    fun devicesShareACollection() =
        runBlocking {
            val storage = storage()
            val clock = TestClock()
            val limits = SyncLimits(batchesWithoutSnapshot = 3, tidyEvery = Duration.ZERO)
            val locals = List(3) { MemoryStorage(it + 1L) }
            val engines =
                locals.mapIndexed { n, local ->
                    SyncEngine(
                        local,
                        storage,
                        clock,
                        { DeviceFace("Device $n", "Test") },
                        {},
                        limits = limits,
                    )
                }
            assertNull(engines[0].look(), "the server already has a collection")
            val collection = engines[0].start(null)
            try {
                engines[0].pass(collection)
                engines.drop(1).forEach { it.start(it.look()) }
                repeat(4) { round ->
                    locals.forEachIndexed { n, local ->
                        val editor = Editor(clock)
                        val deck = local.run(editor, Command.CreateDeck("Deck $round $n")).deck!!
                        val note = NoteContent(deck, NoteKind.BASIC, "Front ü $round $n", "Back")
                        local.run(editor, Command.AddNote(note))
                        engines[n].pass(collection)
                    }
                }
                engines.forEach { it.pass(collection) }
                assertEquals(12, locals[0].rows.notes.size)
                assertEquals(1, locals.map { it.rows.view() }.toSet().size)
                assertEquals(3, engines[0].devices().size)
                assertFalse(storage.list("recto/$collection/snapshots/").isEmpty())
                // Sounds of half a megabyte: more than one pack.
                val count = 2 * System.getProperty("flashdance.media").toInt()
                val sounds = List(count) { Random(it).nextBytes(500_000) }
                val stores = List(3) { MemoryMedia() }
                val editor = Editor(clock)
                val deck = locals[0].run(editor, Command.CreateDeck("Sounds")).deck!!
                sounds.forEach {
                    val id = MediaStore.idOf(it)
                    stores[0].put(id, it)
                    val media = listOf(Media(MediaSide.FRONT, MediaType.MP3, id, it.size))
                    locals[0].run(
                        editor,
                        Command.AddNote(NoteContent(deck, NoteKind.BASIC, "", "b", media = media)),
                    )
                }
                engines.forEach { it.pass(collection) }
                locals.zip(stores).forEach { (local, store) ->
                    assertTrue(MediaSync(local, store, storage, clock).pass(collection).isNone)
                    assertTrue(local.look { media() }.let { all -> all.size == count && all.all(store::has) })
                }
                assertTrue(storage.list("recto/$collection/media/").size >= count / 5)
            } finally {
                storage.list("recto/$collection/").forEach { storage.delete(it) }
            }
        }
}
