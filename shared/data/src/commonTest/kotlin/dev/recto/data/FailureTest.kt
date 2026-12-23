package dev.recto.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.recto.core.Command
import dev.recto.core.Grade
import dev.recto.core.NoteContent
import dev.recto.core.NoteKind
import kotlinx.coroutines.flow.first
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What each kind of trouble with the file becomes. None may lose what was already saved. */
class FailureTest {
    @Test
    fun aNewerCollectionIsLeftAlone() =
        storageTest {
            sample()
            close()
            val driver = BundledSQLiteDriver()
            driver.open(folder.collection.toString()).apply {
                execSQL("PRAGMA user_version = ${RectoDatabase.VERSION + 1}")
                close()
            }
            val before = platform.files.read(folder.collection) { readByteString().sha256() }
            assertEquals(Outcome.Failure(Problem.NEWER), files.open())
            assertEquals(before, platform.files.read(folder.collection) { readByteString().sha256() })
        }

    @Test
    fun aFileThatIsNoDatabaseIsLeftAlone() =
        storageTest {
            platform.files.createDirectories(folder.root)
            val text = "this is not a database ".repeat(500)
            platform.files.write(folder.collection) { writeUtf8(text) }
            assertEquals(Outcome.Failure(Problem.UNREADABLE), files.open())
            assertEquals(text, platform.files.read(folder.collection) { readUtf8() })
        }

    @Test
    fun aDamagedCollectionIsReportedAndTheBackupHelps() =
        storageTest {
            val sample = sample()
            val backup = files.backUpDaily().value()!!
            sample.collection.database.useWriterConnection {
                it.executeSQL(
                    "PRAGMA wal_checkpoint(TRUNCATE)",
                )
            }
            close()
            val size = platform.files.metadata(folder.collection).size!!
            platform.files.openReadWrite(folder.collection, mustExist = true).apply {
                // Everything after the first two pages, which name the tables.
                var at = 8_192L
                val noise = ByteArray(4_096) { (it * 31).toByte() }
                while (at < size) {
                    write(at, noise, 0, minOf(noise.size.toLong(), size - at).toInt())
                    at += noise.size
                }
                close()
            }
            val problem =
                when (val opened = files.open()) {
                    is Outcome.Failure -> opened.problem
                    is Outcome.Success ->
                        (
                            opened.value.browse(
                                BrowseQuery(),
                            ) as Outcome.Failure
                        ).problem.also { opened.value.close() }
                    is Outcome.No -> null
                }
            assertEquals(Problem.UNREADABLE, problem)
            val restored = files.restore(backup).value()
            assertEquals(27, restored.decks().first().cards)
            restored.close()
        }

    @Test
    fun aFullDiskLosesOnlyTheChangeThatDidNotFit() =
        storageTest {
            val sample = sample()
            val collection = sample.collection
            // SQLite refuses to grow the file, with the same error as when the disk has no room.
            collection.database.useWriterConnection { it.executeSQL("PRAGMA max_page_count = 1") }
            val deck = sample.decks.getValue("rs")
            val before = collection.database.everything()
            val large = Command.AddNote(NoteContent(deck, NoteKind.BASIC, "x".repeat(200_000), "y"))
            assertEquals(Outcome.Failure(Problem.DISK_FULL), collection.run(large))
            assertEquals(before, collection.database.everything())

            collection.database.useWriterConnection { it.executeSQL("PRAGMA max_page_count = 1000000") }
            assertEquals(
                1,
                collection
                    .run(large)
                    .value()
                    .cards.size,
            )
            close()
            assertEquals(28, open().decks().first().cards)
        }

    @Test
    fun undoWaitsForRoomOnTheDisk() =
        storageTest {
            val sample = sample()
            val collection = sample.collection
            sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1))
            collection.database.useWriterConnection { it.executeSQL("PRAGMA query_only = 1") }
            assertEquals(Outcome.Failure(Problem.READ_ONLY), collection.undo())
            collection.database.useWriterConnection { it.executeSQL("PRAGMA query_only = 0") }
            assertTrue(collection.undo().value()?.command is Command.Answer)
        }

    @Test
    fun everyProblemSaysWhatHappenedAndWhatToDo() =
        Problem.entries.forEach {
            assertTrue(it.title.isNotBlank() && it.advice.endsWith("."), "$it")
        }
}
