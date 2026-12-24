package dev.flashdance.sync

import dev.flashdance.core.Command
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.StudyScope
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.desktop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The runner over real files and databases, with a storage in memory between them. */
class SyncingTest {
    private val root = createTempDirectory("flashdance-syncing")
    private val storage = TestStorage()

    /** What the server accepts. */
    private var password = "secret"

    /** While set, the server takes its time to answer. */
    private var frozen: CompletableDeferred<Unit>? = null

    private inner class Device(
        val name: String,
        timing: Syncing.Timing = Syncing.Timing(20.milliseconds, 40.milliseconds),
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        private val folder = DataFolder(root.resolve(name).toOkioPath())
        val files = CollectionFiles(DataPlatform.desktop(), folder)
        val collection: FlashdanceCollection = runBlocking { files.open().value() }
        val settings = DeviceSettings(folder)
        var kept: String? = null
        val mayMoveMedia = MutableStateFlow(true)
        val secrets =
            object : Secrets {
                override suspend fun get() = kept

                override suspend fun put(secret: String) {
                    kept = secret
                }

                override suspend fun remove() {
                    kept = null
                }
            }
        val syncing =
            Syncing(
                collection,
                files,
                settings,
                secrets,
                "Test",
                scope,
                timing = timing,
                mayMoveMedia = mayMoveMedia,
            ) { _, _, given ->
                object : SyncStorage by storage {
                    override suspend fun list(folder: String): List<String> {
                        frozen?.await()
                        if (given != password) throw StorageTrouble(Trouble.SIGNED_OUT)
                        return storage.list(folder)
                    }
                }
            }

        suspend fun add(front: String) {
            val deck = collection.run(Command.CreateDeck("Deck $front")).value().deck!!
            collection.run(Command.AddNote(NoteContent(deck, NoteKind.BASIC, front, "back"))).value()
        }

        /** A note with a sound of [bytes]. */
        suspend fun addSound(
            front: String,
            bytes: Int = 100,
        ): Media {
            val content = "ID3 $front".encodeToByteArray().copyOf(bytes)
            val sound = Media(MediaSide.FRONT, MediaType.MP3, files.media.put(content), bytes)
            val deck = collection.run(Command.CreateDeck("Deck $front")).value().deck!!
            val note = NoteContent(deck, NoteKind.BASIC, front, "back", media = listOf(sound))
            collection.run(Command.AddNote(note)).value()
            return sound
        }

        suspend fun connect(joining: Joining = Joining.MERGE): Connection {
            val connection =
                assertIs<Connecting.Done>(
                    syncing.connect("a.example", "me", password),
                ).connection
            assertNull(syncing.begin(connection, name, joining))
            return connection
        }

        suspend fun cards() = collection.decks().first().cards

        suspend fun waitForCards(count: Int) =
            withTimeout(10.seconds) {
                collection.decks().first {
                    it.cards ==
                        count
                }
            }

        suspend fun close() {
            scope.cancel()
            collection.close()
        }
    }

    private val devices = mutableListOf<Device>()

    private fun device(
        name: String,
        timing: Syncing.Timing = Syncing.Timing(20.milliseconds, 40.milliseconds),
    ) = Device(name, timing).also { devices += it }

    @AfterTest
    fun clean() {
        runBlocking { devices.forEach { it.close() } }
        root.toFile().deleteRecursively()
    }

    private fun <T> Outcome<T>.value(): T = assertIs<Outcome.Success<T>>(this).value

    @Test
    fun soundsFollowTheirNotes() =
        runBlocking {
            val phone = device("Phone")
            val sounds =
                listOf(phone.addSound("a"), phone.addSound("b", 3_000_000), phone.addSound("c", 3_000_000))
            phone.mayMoveMedia.value = false
            phone.connect()
            assertEquals(MediaWaiting(filesToSend = 3, bytesToSend = 6_000_100), phone.syncing.media.value)
            assertFalse(phone.syncing.isBehind(), "what may not go now is nothing to stay awake for")
            val desktop = device("Desktop")
            desktop.connect()
            assertEquals(3, desktop.cards(), "the notes are there without them")
            assertFalse(sounds.any(desktop.files.media::has))

            // By itself, once there is a network for them.
            phone.syncing.resumed()
            withTimeout(10.seconds) { while (phone.syncing.isBusy.value) delay(10.milliseconds) }
            phone.mayMoveMedia.value = true
            withTimeout(10.seconds) { phone.syncing.media.first { it.isNone } }
            phone.syncing.pass()
            assertFalse(phone.syncing.isBehind())
            assertTrue(phone.syncing.media.value.isNone)
            assertEquals(4, storage.names.count { "/media/" in it }, "two packs with a list each")
            assertTrue(desktop.syncing.pass())
            assertTrue(sounds.all(desktop.files.media::has))

            // One that came to harm on the way is sent again by whoever has it.
            val third = device("Tablet")
            val pack = storage.names.first { it.endsWith(".rcm") }
            storage.overwrite(pack, ByteArray(5))
            third.connect()
            assertFalse(sounds.all(third.files.media::has))
            // Not the phone: for an hour it goes by what it sent itself.
            desktop.syncing.pass()
            third.syncing.pass()
            assertTrue(sounds.all(third.files.media::has))
        }

    @Test
    fun aChangeReachesTheOtherDeviceByItself() =
        runBlocking {
            val phone = device("Phone")
            phone.add("a")
            assertFalse(phone.connect().isQuestion)
            assertNotNull(phone.syncing.place.first { it?.last != null })
            val desktop =
                device("Desktop", Syncing.Timing(20.milliseconds, 40.milliseconds, every = 50.milliseconds))
            desktop.connect()
            assertEquals(1, desktop.cards())
            phone.syncing.resumed()
            desktop.syncing.resumed()
            phone.add("b")
            desktop.waitForCards(2)
            desktop.add("c")
            delay(200)
            phone.syncing.soon()
            phone.waitForCards(3)
            assertFalse(phone.syncing.isBehind())
            assertEquals(
                listOf("Phone", "Desktop"),
                phone.syncing
                    .devices()!!
                    .map { it.face.name },
            )
        }

    @Test
    fun itTriesAgainUntilTheNetworkIsBack() =
        runBlocking {
            val phone = device("Phone")
            phone.connect()
            storage.failsAfter = 0
            phone.add("a")
            assertFalse(phone.syncing.pass())
            assertEquals(SyncProblem.OFFLINE, phone.syncing.problem.value)
            assertTrue(phone.syncing.isBehind())
            storage.failsAfter = null
            withTimeout(10.seconds) { phone.syncing.problem.first { it == null } }
            assertFalse(phone.syncing.isBehind())
        }

    @Test
    fun theBackgroundWaitsForThePassUnderWayAndSaysHowItWent() =
        runBlocking {
            val phone = device("Phone", Syncing.Timing(firstRetry = 1.hours))
            phone.connect()
            phone.add("a")
            val answer = CompletableDeferred<Unit>()
            frozen = answer
            phone.syncing.soon()
            withTimeout(10.seconds) { phone.syncing.isBusy.first { it } }
            val background = async { phone.syncing.finish() }
            delay(100)
            assertFalse(background.isCompleted, "it is not done while another pass is")
            storage.failsAfter = 0
            answer.complete(Unit)
            assertFalse(withTimeout(10.seconds) { background.await() }, "it has to be run again")
            storage.failsAfter = null
            assertTrue(phone.syncing.finish())
            assertFalse(phone.syncing.isBehind())
        }

    @Test
    fun aPassAskedForWhileTheDevicesAreReadIsMadeAfterwards() =
        runBlocking {
            val phone = device("Phone", Syncing.Timing(firstRetry = 1.hours))
            phone.connect()
            phone.add("a")
            val answer = CompletableDeferred<Unit>()
            frozen = answer
            val devices = async { phone.syncing.devices() }
            delay(100)
            phone.syncing.pass()
            assertTrue(phone.syncing.isBehind())
            answer.complete(Unit)
            assertNotNull(devices.await())
            withTimeout(10.seconds) { while (phone.syncing.isBehind()) delay(10) }
        }

    @Test
    fun aPasswordThatNoLongerHoldsIsAskedForOnce() =
        runBlocking {
            val phone = device("Phone")
            phone.connect()
            password = "new"
            phone.add("a")
            assertFalse(phone.syncing.pass())
            assertEquals(SyncProblem.SIGNED_OUT, phone.syncing.problem.value)
            assertEquals(SyncProblem.SIGNED_OUT, phone.syncing.signIn("wrong"))
            assertEquals("secret", phone.kept)
            assertNull(phone.syncing.signIn("new"))
            assertNull(phone.syncing.problem.value)
            assertFalse(phone.syncing.isBehind())
        }

    @Test
    fun pausedItSendsNothingAndForgetsNothing() =
        runBlocking {
            val phone = device("Phone")
            phone.connect()
            phone.syncing.pause(true)
            phone.syncing.place.first { it!!.isPaused }
            val before = storage.names
            phone.add("a")
            assertTrue(phone.syncing.pass())
            assertEquals(before, storage.names)
            phone.syncing.pause(false)
            withTimeout(10.seconds) { while (storage.names == before) delay(10) }
        }

    @Test
    fun disconnectingKeepsTheCards() =
        runBlocking {
            val phone = device("Phone")
            phone.add("a")
            phone.connect()
            phone.syncing.disconnect()
            assertNull(phone.settings.sync.first())
            assertNull(phone.kept)
            assertEquals(1, phone.cards())
            val desktop = device("Desktop")
            desktop.add("b")
            val connection = desktop.connect()
            assertTrue(connection.isQuestion)
            assertEquals(1, connection.cardsHere)
            assertEquals(2, desktop.cards())
            assertEquals(1, desktop.files.backups().size)
        }

    @Test
    fun disconnectingForgetsThePasswordFirstAndEndsWithoutWhoeverAsked() =
        runBlocking {
            val phone = device("Phone")
            phone.connect()
            val answer = CompletableDeferred<Unit>()
            frozen = answer
            val leaving = async { phone.syncing.disconnect() }
            withTimeout(10.seconds) { while (phone.kept != null) delay(10) }
            withTimeout(10.seconds) { phone.settings.sync.first { it == null } }
            assertFalse(leaving.isCompleted)
            assertTrue(storage.names.any { "/devices/" in it })
            leaving.cancel()
            answer.complete(Unit)
            withTimeout(10.seconds) { while (storage.names.any { "/devices/" in it }) delay(10) }
        }

    @Test
    fun aStudySessionTakesInWhatArrives() =
        runBlocking {
            val phone = device("Phone")
            phone.add("a")
            phone.connect()
            val desktop = device("Desktop")
            desktop.connect()
            val now =
                desktop.collection.session(
                    StudyScope.All,
                    dev.flashdance.core.Clock.System
                        .now(),
                )
            assertEquals(
                1,
                now
                    .value()
                    .queue.counts.total,
            )
            phone.add("b")
            phone.syncing.pass()
            desktop.syncing.pass()
            val then =
                desktop.collection.session(
                    StudyScope.All,
                    dev.flashdance.core.Clock.System
                        .now(),
                )
            assertEquals(
                2,
                then
                    .value()
                    .queue.counts.total,
            )
        }
}
