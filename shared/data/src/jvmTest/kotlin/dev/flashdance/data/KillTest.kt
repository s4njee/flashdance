package dev.flashdance.data

import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.Editor
import dev.flashdance.core.Grade
import dev.flashdance.core.assertWhole
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Kills a process that is changing the collection, and looks at what it left. */
class KillTest {
    private fun start(
        files: TestFiles,
        mode: String,
        out: File,
    ): Process =
        ProcessBuilder(
            File(System.getProperty("java.home"), "bin/java").path,
            "-Xshare:auto",
            "-XX:TieredStopAtLevel=1",
            "-cp",
            System.getProperty("java.class.path"),
            "dev.flashdance.data.KillTestKt",
            files.folder.root.toString(),
            mode,
        ).redirectOutput(out)
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()

    private fun waitFor(condition: () -> Boolean) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(120)
        while (!condition()) {
            check(System.nanoTime() < until) { "The writer did nothing" }
            Thread.sleep(5)
        }
    }

    /** Windows holds the files of a killed process for a moment longer. */
    private fun waitUntilFree(file: String) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (true) {
            try {
                BundledSQLiteDriver().open(file).use { it.execSQL("BEGIN IMMEDIATE") }
                return
            } catch (e: SQLiteException) {
                if (System.nanoTime() > until) throw e
                Thread.sleep(50)
            }
        }
    }

    @Test
    fun aKillAtAnyMomentLosesNothingThatWasReported() =
        storageTest {
            sample()
            close()
            val out = File(folder.root.toString(), "out.txt")
            repeat(6) { round ->
                val process = start(this, "answer", out)
                waitFor { out.length() > 0 || !process.isAlive }
                Thread.sleep(Random.nextLong(150))
                assertTrue(process.isAlive, "the writer ended by itself")
                process.destroyForcibly().waitFor(10, TimeUnit.SECONDS)
                // A last line cut short was still being printed; the ones before it had been committed.
                val reported =
                    out
                        .readText()
                        .substringBeforeLast('\n')
                        .lines()
                        .last { it.isNotEmpty() }
                        .toInt()
                waitUntilFree(folder.collection.toString())
                val collection = open()
                assertEquals("ok", collection.integrity(), "round $round")
                val rows = collection.database.everything()
                rows.assertWhole(Command.CreateDeck("round $round"))
                val logged = rows.reviews.values.count { it.grade != null }
                assertTrue(
                    logged in reported..reported + 1,
                    "round $round: $reported reported, $logged there",
                )
                close()
            }
        }

    @Test
    fun aKillInsideAChangeUndoesIt() =
        storageTest {
            val before = sample().collection.database.everything()
            close()
            val process = start(this, "halt", File(folder.root.toString(), "out.txt"))
            assertTrue(process.waitFor(120, TimeUnit.SECONDS))
            assertEquals(HALTED, process.exitValue())
            val collection = open()
            assertEquals("ok", collection.integrity())
            assertEquals(before, collection.database.everything())
        }
}

private const val HALTED = 77

/** The process that is killed: it answers cards for ever, or dies in the middle of deleting a deck. */
fun main(args: Array<String>): Unit =
    runBlocking {
        val folder = DataFolder(args[0].toPath())
        val collection = CollectionFiles(DataPlatform.desktop(), folder).open().value()
        val rows = collection.database.everything()
        if (args[1] == "halt") {
            val largest = rows.decks.values.first { it.name == "Rust" }
            // Each row at once, so that the change is half in the files.
            RoomStorage(collection.database, together = 1).write {
                Editor(Clock.System).run(this, Command.DeleteDeck(largest.id))
                Runtime.getRuntime().halt(HALTED)
            }
        }
        var answers = rows.reviews.values.count { it.grade != null }
        val cards = rows.cards.keys.toList()
        while (true) {
            collection.run(Command.Answer(cards.random(), Grade.entries.random(), 1)).value()
            println(++answers)
        }
    }
