package dev.flashdance.sync

import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Editor
import dev.flashdance.core.MemoryStorage
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Sm2
import dev.flashdance.core.TestClock
import dev.flashdance.core.countingIds
import dev.flashdance.core.run
import dev.flashdance.core.view
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class SyncEngineTest {
    private val clock = TestClock()
    private val storage = TestStorage()
    private val ids = countingIds()
    private var deviceIds = 0L

    private inner class Device(
        val name: String,
        limits: SyncLimits = SyncLimits(),
    ) {
        val local = MemoryStorage(++deviceIds)
        var backups = 0
        val engine =
            SyncEngine(
                local,
                storage,
                clock,
                { DeviceFace(name, "Test") },
                { backups++ },
                ids,
                { ++deviceIds },
                limits,
            )
        private val editor = Editor(clock, ids) { Sm2(it) }
        lateinit var collection: String

        suspend fun run(command: Command) = local.run(editor, command)

        suspend fun add(vararg fronts: String): Device {
            val deck =
                local.rows.decks.values
                    .find { !it.deleted }
                    ?.id ?: run(Command.CreateDeck("Deck of $name")).deck!!
            fronts.forEach { run(Command.AddNote(note(deck, it))) }
            return this
        }

        private fun note(
            deck: DeckId,
            front: String,
        ) = NoteContent(deck, NoteKind.BASIC, front, "back")

        suspend fun start(joining: Joining = Joining.MERGE): Device {
            collection = engine.start(engine.look(), joining)
            return sync()
        }

        suspend fun sync(): Device {
            assertTrue(engine.pass(collection))
            return this
        }

        val fronts: List<String>
            get() =
                local.rows.notes.values
                    .filter { !it.deleted }
                    .map { it.content.front }
                    .sorted()
    }

    @Test
    fun aSecondDeviceGetsTheCollectionAndBothStayAlike() =
        runTest {
            val phone = Device("Phone").add("a", "b").start()
            val desktop = Device("Desktop")
            val found = desktop.engine.look()!!
            assertEquals(2, found.cards)
            assertEquals(listOf("Phone"), found.devices.map { it.face.name })
            assertNull(desktop.engine.cardsHere())
            desktop.start()
            assertEquals(0, desktop.backups, "there was nothing to keep")
            assertEquals(phone.local.rows.view(), desktop.local.rows.view())
            desktop.add("c").sync()
            phone.sync()
            assertEquals(3, Device("Tablet").engine.look()!!.cards, "as many as there are by now")
            assertEquals(listOf("a", "b", "c"), phone.fronts)
            assertEquals(listOf("Phone", "Desktop"), phone.engine.devices().map { it.face.name })
        }

    @Test
    fun aQuietPassWritesNothing() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val before = storage.names
            phone.sync()
            assertEquals(before, storage.names)
        }

    @Test
    fun whoeverSyncedIsSeenThenEvenWithNothingNew() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val desktop = Device("Desktop").start()

            suspend fun seen() =
                desktop.engine
                    .devices()
                    .first { !it.isThis }
                    .seen
            val files = storage.names.size
            repeat(3) {
                clock.forward(10.minutes)
                phone.sync()
                assertEquals(clock.now(), seen())
                assertEquals(files, storage.names.size, "the older ones are gone")
            }
            clock.forward(20.seconds)
            val before = storage.names
            phone.sync()
            assertEquals(before, storage.names, "a pass soon after the last writes nothing")
        }

    @Test
    fun mergingKeepsTheCardsOfBothSides() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val desktop = Device("Desktop").add("b").start(Joining.MERGE)
            phone.sync()
            assertEquals(1, desktop.backups)
            assertEquals(listOf("a", "b"), desktop.fronts)
            assertEquals(phone.local.rows.view(), desktop.local.rows.view())
        }

    @Test
    fun takingTheSyncedCollectionReplacesTheCardsHere() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val desktop = Device("Desktop").add("b").start(Joining.TAKE_SYNCED)
            phone.sync()
            assertEquals(1, desktop.backups)
            assertEquals(listOf("a"), desktop.fronts)
            assertEquals(listOf("a"), phone.fronts)
        }

    @Test
    fun theCardsHereStayUntilThoseThatReplaceThemHaveArrived() =
        runTest {
            Device("Phone").add("a").start()
            val desktop = Device("Desktop").add("b")
            val found = desktop.engine.look()
            storage.failsAfter = 2
            assertFailsWith<StorageTrouble> { desktop.engine.start(found, Joining.TAKE_SYNCED) }
            assertEquals(listOf("b"), desktop.fronts)
        }

    @Test
    fun replacingTheSyncedCollectionTellsTheOthers() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val old = phone.collection
            val desktop = Device("Desktop").add("b").start(Joining.REPLACE_SYNCED)
            assertNotEquals(old, desktop.collection)
            assertEquals(emptyList(), storage.names.filter { old in it })
            assertFailsWith<SyncedCopyGone> { phone.sync() }
            assertEquals(listOf("a"), phone.fronts, "it keeps its cards")
            assertEquals(listOf("b"), Device("Tablet").start().fronts)
        }

    @Test
    fun replacingGoesOnAfterItWasInterrupted() =
        runTest {
            val old = Device("Phone").add("a").start().collection
            val desktop = Device("Desktop").add("b")
            desktop.collection = desktop.engine.start(desktop.engine.look(), Joining.REPLACE_SYNCED)
            repeat(12) { calls ->
                storage.failsAfter = calls
                try {
                    desktop.sync()
                } catch (_: StorageTrouble) {
                    // As when the network goes.
                }
            }
            storage.failsAfter = null
            desktop.sync()
            assertEquals(emptyList(), storage.names.filter { old in it })
            assertEquals(listOf("b"), Device("Tablet").start().fronts)
        }

    @Test
    fun aNewerFormatStopsEverything() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val format = storage.names.single { it.endsWith("format.json") }
            storage.overwrite(format, """{"format":3,"more":"unknown"}""".encodeToByteArray())
            phone.add("b")
            val before = storage.names
            assertFailsWith<NewerFormat> { phone.sync() }
            assertFailsWith<NewerFormat> { Device("Desktop").engine.look() }
            assertEquals(before, storage.names)
        }

    @Test
    fun aDamagedBatchHoldsUpNothingElse() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val desktop = Device("Desktop").start()
            phone.add("b").sync()
            val damaged = storage.names.last { "/changes/" in it }
            val whole = storage.get(damaged)!!
            storage.overwrite(damaged, whole.copyOf(whole.size / 2))
            phone.add("c").sync()
            assertFalse(desktop.engine.pass(desktop.collection))
            assertEquals(listOf("a", "c"), desktop.fronts)
            storage.overwrite(damaged, whole)
            assertEquals(listOf("a", "b", "c"), desktop.sync().fronts)
        }

    @Test
    fun anUploadThatBrokeOffIsDoneAgain() =
        runTest {
            val phone = Device("Phone").add("a").start()
            phone.add("b").sync()
            val last = storage.names.last { "/changes/" in it }
            val next = last.replace("00000002", "00000003")
            storage.overwrite(next, storage.get(last)!!.copyOf(20))
            phone.add("c").sync()
            assertEquals(listOf("a", "b", "c"), Device("Desktop").start().fronts)
        }

    /** Copied where Flashdance could not see it: the storage shows it all the same. */
    @Test
    fun twoInstallsWithOneIdPart() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val copy = Device("Copy")
            copy.collection = phone.collection
            copy.local.restore(phone.local.rows)
            phone.add("b").sync()
            copy.add("c").sync()
            phone.sync()
            assertNotEquals(phone.local.rows.clock.device, copy.local.rows.clock.device)
            assertEquals(listOf("a", "b", "c"), phone.fronts)
            assertEquals(phone.local.rows.view(), copy.local.rows.view())
        }

    @Test
    fun aBackupFromBeforeSyncJoinsAgain() =
        runTest {
            val phone = Device("Phone").add("a")
            val backup = phone.local.rows
            phone.start().add("b").sync()
            phone.local.restore(backup)
            phone.sync()
            assertEquals(listOf("a", "b"), phone.fronts)
        }

    @Test
    fun manyBatchesBecomeOneSnapshot() =
        runTest {
            val limits = SyncLimits(batchesWithoutSnapshot = 5, tidyEvery = Duration.ZERO)
            val phone = Device("Phone", limits).add("0").start()
            val desktop = Device("Desktop", limits).start()
            repeat(8) {
                phone.add("p$it").sync()
                desktop.sync()
                clock.forward(1.days)
            }
            repeat(3) {
                phone.sync()
                desktop.sync()
                clock.forward(1.days)
            }
            assertTrue(storage.names.count { "/changes/" in it } < 5, storage.names.joinToString("\n"))
            assertTrue(storage.names.any { "/snapshots/" in it })
            val tablet = Device("Tablet", limits).start()
            assertEquals(phone.local.rows.view(), tablet.local.rows.view())
        }

    @Test
    fun batchesWaitForADeviceThatIsAwayButNotForever() =
        runTest {
            val limits = SyncLimits(batchesWithoutSnapshot = 3, tidyEvery = Duration.ZERO)
            val phone = Device("Phone", limits).add("0").start()
            val tablet = Device("Tablet", limits).start()

            suspend fun use(days: Int) =
                repeat(days / 10) {
                    phone.add("$days-$it").sync()
                    clock.forward(10.days)
                }

            fun batches() = storage.names.count { "/changes/" in it }
            use(60)
            assertEquals(6, batches(), "the tablet may still come for them")
            use(100)
            phone.sync()
            assertTrue(batches() < 6)
            tablet.add("from the tablet").sync()
            phone.sync()
            assertEquals(phone.local.rows.view(), tablet.local.rows.view())
            assertTrue("from the tablet" in phone.fronts)
        }

    @Test
    fun changesFromTheFutureWait() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val desktop = Device("Desktop").start()
            clock.forward(3.days)
            phone.add("early").sync()
            clock.forward((-3).days)
            desktop.sync()
            assertEquals(listOf("a"), desktop.fronts)
            clock.forward(3.days)
            assertEquals(listOf("a", "early"), desktop.sync().fronts)
        }

    @Test
    fun leavingKeepsTheCardsAndComingBackMergesThem() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val desktop = Device("Desktop").start()
            desktop.engine.stop()
            assertEquals(listOf("Phone"), phone.engine.devices().map { it.face.name })
            desktop.add("b")
            phone.add("c").sync()
            assertEquals(listOf("a", "b"), desktop.fronts)
            desktop.start()
            phone.sync()
            assertEquals(listOf("a", "b", "c"), phone.fronts)
            assertEquals(phone.local.rows.view(), desktop.local.rows.view())
        }

    @Test
    fun aRemovedDeviceThatComesBackIsThereAgain() =
        runTest {
            val phone = Device("Phone").add("a").start()
            val tablet = Device("Tablet").start()
            phone.engine.remove(tablet.local.rows.clock.device)
            assertEquals(listOf("Phone"), phone.engine.devices().map { it.face.name })
            clock.forward(2.days)
            tablet.add("b").sync()
            assertEquals(2, phone.engine.devices().size)
            assertEquals(listOf("a", "b"), phone.sync().fronts)
        }
}
