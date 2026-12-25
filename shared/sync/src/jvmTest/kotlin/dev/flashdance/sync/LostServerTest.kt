package dev.flashdance.sync

import dev.flashdance.core.Change
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/**
 * The server loses the synced copy, or gets an old one back (S16.5). Three devices with real files and databases,
 * which do only what a person can do in Settings. In memory, or with -Pwebdav through a real server whose folder is
 * empty: see AGENTS.md.
 */
class LostServerTest {
    private val root = createTempDirectory("flashdance-lost")
    private val server = System.getProperty("flashdance.webdav").split(',').takeIf { it.size == 3 }
    private val memory = TestStorage()
    private val storage: SyncStorage =
        server?.let { (address, user, password) -> WebDavStorage(address, user, password) } ?: memory
    private val devices = mutableListOf<Device>()

    private inner class Device(
        val name: String,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        private val folder = DataFolder(root.resolve(name).toOkioPath())
        val files = CollectionFiles(DataPlatform.desktop(), folder)
        val collection: FlashdanceCollection = runBlocking { files.open().value() }
        private var kept: String? = null
        private val secrets =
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
                DeviceSettings(folder),
                secrets,
                "Test",
                scope,
                // Only when the test says so.
                timing = Syncing.Timing(1.hours, 1.hours),
            ) { _, _, _ -> storage }

        init {
            devices += this
        }

        /** Adds a note with a sound, and answers its card. */
        suspend fun study(front: String) {
            val content = "ID3 $front".encodeToByteArray().copyOf(5_000)
            val sound = Media(MediaSide.FRONT, MediaType.MP3, files.media.put(content), content.size)
            val deck = collection.run(Command.CreateDeck("Deck $front")).value().deck!!
            val note = NoteContent(deck, NoteKind.BASIC, front, "back", media = listOf(sound))
            collection.run(Command.AddNote(note)).value()
            val card =
                collection
                    .session(StudyScope.One(deck), Clock.System.now())
                    .value()
                    .queue.new
                    .single()
            collection.run(Command.Answer(card.id, Grade.EASY, 1_000)).value()
        }

        suspend fun connect() {
            val connected = syncing.connect(server?.first() ?: "a.example", "me", "secret")
            val connection = assertIs<Connecting.Done>(connected).connection
            assertNull(syncing.begin(connection, name, Joining.MERGE))
        }

        suspend fun sync() {
            assertTrue(syncing.pass(), "$name: ${syncing.problem.value}")
        }

        suspend fun changes(): Set<Change> {
            val all = HashSet<Change>()
            collection.reading { everything { all += it } }.value()
            return all
        }

        suspend fun reviews() = changes().count { it is Change.OfReview }

        suspend fun missingSounds() = collection.synced.look { media() }.count { !files.media.has(it) }
    }

    @AfterTest
    fun clean() =
        runBlocking {
            devices.forEach { it.collection.close() }
            if (server != null) replaceWith(emptyMap())
            root.toFile().deleteRecursively()
            Unit
        }

    /** What someone sees who copies the folder on the server. */
    private suspend fun copy(): Map<String, ByteArray> =
        storage.list(Names.ROOT).associateWith { storage.get(it)!! }

    private suspend fun replaceWith(files: Map<String, ByteArray>) {
        storage.list(Names.ROOT).forEach { storage.delete(it) }
        files.forEach { (name, content) -> assertTrue(storage.put(name, content)) }
    }

    private suspend fun allHave(reviews: Int) {
        val first = devices.first().changes()
        devices.forEach {
            assertEquals(reviews, it.reviews(), it.name)
            assertEquals(first, it.changes(), "${it.name} has other rows")
            assertEquals(0, it.missingSounds(), "${it.name} misses sounds")
        }
    }

    private suspend fun threeInStep(): List<Device> {
        val all = listOf("Phone", "Mac", "Linux").map { Device(it) }
        all.forEach { it.study("first of ${it.name}") }
        all.forEach { it.connect() }
        repeat(2) { all.forEach { it.sync() } }
        allHave(reviews = 3)
        return all
    }

    /** What the user guide says to do: on each device, disconnect and connect again, and merge. */
    private suspend fun connectAllAgain() {
        devices.forEach { it.syncing.disconnect() }
        devices.forEach { it.connect() }
        repeat(2) { devices.forEach { it.sync() } }
    }

    @Test
    fun aDeletedFolderIsMadeAgainFromTheDevices() =
        runBlocking {
            val (phone, mac, linux) = threeInStep()
            replaceWith(emptyMap())
            // Each studies on, and says that the copy is gone.
            listOf(phone, mac, linux).forEach {
                it.study("later on ${it.name}")
                it.syncing.pass()
                assertEquals(SyncProblem.GONE, it.syncing.problem.value)
            }
            connectAllAgain()
            allHave(reviews = 6)
        }

    /** The plan warns of this. Should it one day not happen any more (S16.8), the guide can be shorter. */
    @Test
    fun anOldFolderHidesReviewsUntilTheDevicesConnectAgain() =
        runBlocking {
            val (phone, mac, linux) = threeInStep()
            val old = copy()
            // The phone's review reaches the server, and the Mac, before Linux is next on.
            phone.study("after the copy")
            phone.sync()
            mac.sync()
            replaceWith(old)
            linux.study("while it was old")
            repeat(3) { devices.forEach { it.sync() } }
            assertEquals(5, phone.reviews())
            assertEquals(4, linux.reviews(), "Linux finds out about the phone's review")

            connectAllAgain()
            allHave(reviews = 5)
        }

    @Test
    fun anOldFolderMakesNoTrouble() =
        runBlocking {
            val (phone, mac) = threeInStep()
            phone.study("one")
            phone.sync()
            val old = copy()
            mac.study("two")
            mac.sync()
            replaceWith(old)
            phone.study("three")
            mac.study("four")
            repeat(3) { devices.forEach { it.sync() } }
            connectAllAgain()
            allHave(reviews = 7)
        }

    private fun <T> Outcome<T>.value(): T = (this as? Outcome.Success ?: error("Not a success: $this")).value
}
