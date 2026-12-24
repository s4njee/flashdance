package dev.flashdance.data

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import dev.flashdance.core.CardPhase
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Command
import dev.flashdance.core.Editor
import dev.flashdance.core.Grade
import dev.flashdance.core.MemoryStorage
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Refusal
import dev.flashdance.core.Sm2
import dev.flashdance.core.assertStamped
import dev.flashdance.core.assertWhole
import dev.flashdance.core.countingIds
import dev.flashdance.core.randomCommand
import dev.flashdance.core.run
import dev.flashdance.core.sample.loadSample
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes

class StorageTest {
    @Test
    fun commitsAreFlushedToTheDisk() =
        storageTest {
            val database = open().database

            suspend fun pragma(name: String) =
                database.useWriterConnection { writer ->
                    writer.usePrepared("PRAGMA $name") {
                        it.step()
                        it.getText(0)
                    }
                }
            assertEquals("wal", pragma("journal_mode"))
            assertEquals("2", pragma("synchronous"), "2 is FULL")
            database.useReaderConnection { }
            assertEquals("2", pragma("synchronous"), "still FULL once readers have opened")
        }

    /** The whole of `core`'s behaviour, on the real tables. */
    @Test
    fun theDatabaseDoesWhatMemoryDoes() =
        storageTest(fuzz = true) {
            repeat(4) { seed ->
                val random = Random(seed)
                val room = open()
                val memory = MemoryStorage(device = seed + 1L)
                val ids = countingIds(1_000_000L * (seed + 1))
                val editor = Editor(clock, ids) { Sm2(it) }
                val real = Editor(clock, countingIds(1_000_000L * (seed + 1))) { Sm2(it) }
                // Read and written in groups of any size, it must come to the same.
                val storage = RoomStorage(room.database, together = listOf(1, 2, 5, 1_000)[seed])

                suspend fun both(command: Command) =
                    memory
                        .run(
                            editor,
                            command,
                        ).also { assertEquals(it, storage.run(real, command), "$command") }
                loadSample(at()) { both(it) }
                val undos = mutableListOf<Command>()
                repeat(60) {
                    clock.forward(random.nextInt(-20, 90).minutes)
                    val undo = undos.lastOrNull()?.takeIf { random.nextInt(4) == 0 }
                    if (undo != null) undos.removeAt(undos.lastIndex)
                    val command = undo ?: memory.rows.randomCommand(random)
                    val before = memory.rows
                    val done = both(command)
                    if (undo == null) done.undo?.let(undos::add)
                    val rows = room.database.everything()
                    assertEquals(memory.rows, rows, "seed $seed, $command")
                    rows.assertStamped(before, command)
                    rows.assertWhole(command)
                }
                close()
                platform.files.deleteRecursively(folder.root)
            }
        }

    @Test
    fun undoGoesBackThroughEveryChange() =
        storageTest {
            val sample = sample()
            val collection = sample.collection
            val before = collection.database.everything().cards
            sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1_000))
            sample.run(Command.SetSuspended(sample.cards.take(3), true))
            assertEquals(Command.SetSuspended(sample.cards.take(3), true), collection.undo().value()?.command)
            assertIs<Command.Answer>(collection.undo().value()?.command)
            assertEquals(
                before.mapValues { it.value.state to it.value.suspended },
                collection.database
                    .everything()
                    .cards
                    .mapValues { it.value.state to it.value.suspended },
            )
        }

    @Test
    fun aRefusedCommandChangesNothing() =
        storageTest {
            val sample = sample()
            val before = sample.collection.database.everything()
            val revision = sample.collection.revision.value
            val half =
                Command.Several(
                    listOf(
                        Command.RenameDeck(sample.decks.getValue("rs"), "Half"),
                        Command.CreateDeck(" "),
                    ),
                )
            assertEquals(Outcome.No(Refusal.INCOMPLETE), sample.collection.run(half))
            assertEquals(before, sample.collection.database.everything())
            assertEquals(revision, sample.collection.revision.value)
        }

    /** These numbers are in people's files. */
    @Test
    fun codesNeverChange() {
        assertEquals(listOf(0, 1, 2), CardPhase.entries.map { it.code })
        assertEquals(listOf(0, 1, 2, 3), CardStatus.entries.map { it.code })
        assertEquals(
            listOf(0, 1, 2),
            listOf(NoteKind.BASIC, NoteKind.REVERSED, NoteKind.CLOZE).map { it.code },
        )
        assertEquals(listOf(0, 1, 2, 3), Grade.entries.map { it.code })
        assertEquals(20_808, at20261221)
    }

    private val at20261221 = kotlinx.datetime.LocalDate(2026, 12, 21).code
}
