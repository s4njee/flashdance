package dev.flashdance.data

import dev.flashdance.core.Change
import dev.flashdance.core.Editor
import dev.flashdance.core.Held
import dev.flashdance.core.MemoryRows
import dev.flashdance.core.MemoryStorage
import dev.flashdance.core.MemorySync
import dev.flashdance.core.Merger
import dev.flashdance.core.Pile
import dev.flashdance.core.Sm2
import dev.flashdance.core.SyncStore
import dev.flashdance.core.SyncedStorage
import dev.flashdance.core.assertStamped
import dev.flashdance.core.countingIds
import dev.flashdance.core.flags
import dev.flashdance.core.randomCommand
import dev.flashdance.core.run
import dev.flashdance.core.view
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** What sync asks of the database: the simulation runs on memory, so the two must not differ. */
class SyncStoreTest {
    private suspend fun SyncedStorage.taken(most: Int): Set<Change> =
        buildSet {
            while (true) addAll(sync { takeUnsent(most) }.ifEmpty { break })
        }

    private suspend fun SyncedStorage.all(): List<Change> = look { buildList { everything { addAll(it) } } }

    private fun MemoryRows.withoutSync() = copy(sync = MemorySync())

    @Test
    fun theDatabaseRemembersAndMergesAsMemoryDoes() =
        storageTest(fuzz = true) {
            repeat(3) { seed ->
                val random = Random(seed)
                val room = open()
                val storage = RoomStorage(room.database, together = listOf(1, 3, 1_000)[seed])
                val real =
                    object : SyncedStorage {
                        override suspend fun <T> sync(block: suspend SyncStore.() -> T) =
                            storage.sync(block).value

                        override suspend fun <T> look(block: suspend SyncStore.() -> T) = storage.look(block)
                    }
                val memory = MemoryStorage(device = seed + 1L)
                val far = MemoryStorage(device = 99)
                val here = Editor(clock, countingIds(1_000_000L * (seed + 1))) { Sm2(it) }
                val alike = Editor(clock, countingIds(1_000_000L * (seed + 1))) { Sm2(it) }
                val there = Editor(clock, countingIds(50_000_000L * (seed + 1))) { Sm2(it) }
                listOf(real, memory, far).forEach { it.sync { turn(true) } }
                repeat(60) { round ->
                    clock.forward(random.nextInt(-20, 90).minutes)
                    val before = memory.rows
                    val command = before.randomCommand(random)
                    val done = memory.run(here, command)
                    assertEquals(done, storage.run(alike, command))
                    memory.rows.assertStamped(before, command)
                    clock.forward(random.nextInt(-20, 90).minutes)
                    far.run(there, far.rows.randomCommand(random))
                    if (random.nextInt(5) == 0) {
                        val fromFar = far.taken(100).shuffled(random)
                        // Taken before they arrive, and after: those that arrive are not to be sent on.
                        val sent = memory.taken(7)
                        assertEquals(sent, real.taken(1 + random.nextInt(20)), "seed $seed, round $round")
                        memory.sync { Merger(this).apply(fromFar) }
                        real.sync { Merger(this).apply(fromFar) }
                        assertEquals(emptySet(), real.taken(10))
                        far.sync { Merger(this).apply(sent.toList()) }
                    }
                    assertEquals(memory.rows.withoutSync(), room.database.everything(), "seed $seed")
                }
                assertEquals(memory.all().toSet(), real.all().toSet())
                assertEquals(real.all().size, real.all().toSet().size)
                assertEquals(memory.look { size() }, real.look { size() })

                // A device that only reads what the others wrote shows the same.
                far.taken(100)
                val changes = real.all().shuffled(random)
                val fresh = MemoryStorage(device = 100)
                changes.chunked(9).forEach { some -> fresh.sync { Merger(this).apply(some) } }
                assertEquals(memory.rows.view(), fresh.rows.view())

                real.sync { clear() }
                assertTrue(real.look { isEmpty() })
                assertEquals(emptyList(), real.all())
                close()
                platform.files.deleteRecursively(folder.root)
            }
        }

    @Test
    fun nothingIsRememberedWhileSyncIsOff() =
        storageTest {
            val synced = sample().collection.synced
            assertEquals(emptySet(), synced.taken(100))
            assertFalse(synced.look { isOn() })
        }

    @Test
    fun factsAndFilesStayUntilSyncIsTurnedOff() =
        storageTest {
            suspend fun SyncedStorage.next(after: Held? = null) =
                look { held(Pile.OUTGOING, after?.number ?: 0) }

            open().synced.sync {
                turn(true)
                putFact("a", "1")
                putFact("a", "2")
                hold(Pile.OUTGOING, byteArrayOf(1))
                hold(Pile.WAITING, byteArrayOf(9))
                hold(Pile.OUTGOING, byteArrayOf(2))
            }
            close()
            val synced = open().synced
            assertTrue(synced.look { isOn() })
            assertEquals("2", synced.look { fact("a") })
            val first = synced.next()!!
            assertContentEquals(byteArrayOf(1), first.content)
            assertContentEquals(byteArrayOf(2), synced.next(first)!!.content)
            synced.sync { drop(first) }
            assertContentEquals(byteArrayOf(2), synced.next()!!.content)
            synced.sync { turn(false) }
            assertNull(synced.next())
            assertNull(synced.look { fact("a") })
        }

    @Test
    fun aFailedMergeChangesNothing() =
        storageTest {
            val collection = sample().collection
            val before = collection.database.everything()
            val revision = collection.revision.value
            val problem =
                attempt {
                    collection.synced.sync {
                        clear()
                        error("the app is closed here")
                    }
                }
            assertEquals(Outcome.Failure(Problem.OTHER), problem)
            assertEquals(before, collection.database.everything())
            assertEquals(revision, collection.revision.value)
        }

    @Test
    fun flagsMayComeBeforeTheirNote() =
        storageTest {
            val sample = sample()
            val from = sample.collection.database.everything()
            val note = from.notes.values.first()
            val card = from.cards.values.first { it.id.note == note.id }
            val flags =
                card
                    .copy(suspended = true, flagsChanged = from.clock.copy(device = 50))
                    .flags()!!
            sample.collection.synced.sync {
                clear()
                Merger(this).apply(listOf(flags))
                assertEquals(0, size())
                Merger(this).apply(listOf(Change.OfNote(note)))
                assertEquals(from.cards.values.count { it.id.note == note.id }, size())
            }
            assertTrue(
                sample.collection
                    .card(card.id)
                    .value()!!
                    .card.suspended,
            )
        }
}
