package dev.flashdance.data

import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import dev.flashdance.core.Command
import dev.flashdance.core.Editor
import dev.flashdance.core.Grade
import dev.flashdance.core.assertWhole
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What a killed process leaves is what its files hold at that moment, so these tests copy the files
 * while the collection is in use and open the copy. `KillTest`, on the JVM, kills real processes.
 */
class CrashTest {
    private suspend fun TestFiles.afterACrash(check: suspend (FlashdanceCollection) -> Unit) {
        val left = DataFolder(folder.root / "left")
        platform.files.createDirectories(left.root)
        listOf("", "-wal", "-shm").forEach { ending ->
            val name = folder.collection.name + ending
            val file = folder.root / name
            // The shared memory is not kept by a crash of the system, so try without it too.
            if (ending != "-shm" && platform.files.exists(file)) platform.files.copy(file, left.root / name)
        }
        // It stands for the same install, and not for one that was copied: see CopiedInstallTest.
        val same = DataPlatform(platform.files, platform.database)
        val collection = CollectionFiles(same, left, clock).open().value()
        assertEquals("ok", collection.integrity())
        check(collection)
        collection.close()
        platform.files.deleteRecursively(left.root)
    }

    @Test
    fun aKillBetweenChangesLosesNone() =
        storageTest {
            val sample = sample()
            repeat(20) {
                sample.run(Command.Answer(sample.cards[it], Grade.entries[it % 4], 1))
                val now = sample.collection.database.everything()
                afterACrash { left -> assertEquals(now, left.database.everything()) }
            }
        }

    @Test
    fun aKillDuringAChangeLosesOnlyThatOne() =
        storageTest {
            val sample = sample()
            val before = sample.collection.database.everything()
            val database = sample.collection.database
            val store = RoomStorage(database)
            database.useWriterConnection { writer ->
                writer.immediateTransaction {
                    val command = Command.DeleteDeck(sample.decks.getValue("ja"))
                    // The transaction stays open around the write: everything is written, nothing committed.
                    store.write { Editor(clock).run(this, command) }
                    afterACrash { left ->
                        val rows = left.database.everything()
                        assertEquals(before, rows)
                        rows.assertWhole(command)
                    }
                }
            }
        }
}

internal suspend fun FlashdanceCollection.integrity(): String =
    database.useWriterConnection { writer ->
        writer.usePrepared("PRAGMA integrity_check") {
            it.step()
            it.getText(0)
        }
    }
