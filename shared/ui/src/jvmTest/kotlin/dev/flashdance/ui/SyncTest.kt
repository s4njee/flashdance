package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import dev.flashdance.core.Command
import dev.flashdance.core.Editor
import dev.flashdance.core.MemoryStorage
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.TestClock
import dev.flashdance.core.run
import dev.flashdance.sync.DeviceFace
import dev.flashdance.sync.Secrets
import dev.flashdance.sync.StorageTrouble
import dev.flashdance.sync.SyncEngine
import dev.flashdance.sync.SyncStorage
import dev.flashdance.sync.Trouble
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class FakeSecrets : Secrets {
    private var kept: String? = null

    override suspend fun get() = kept

    override suspend fun put(secret: String) {
        kept = secret
    }

    override suspend fun remove() {
        kept = null
    }
}

/** A server in memory, which another device may already sync with. */
class FakeServer(
    private var password: String = "secret",
) {
    private val files = ConcurrentHashMap<String, ByteArray>()

    /** How long it takes to answer. */
    @Volatile
    var takes = Duration.ZERO

    /** How many devices say that they sync here. */
    val devices get() = files.keys.count { "/devices/" in it }

    /** How many packs of pictures and sounds there are. */
    val media get() = files.keys.count { it.endsWith(".rcm") }

    fun changePassword(to: String) {
        password = to
    }

    fun at(
        address: String,
        user: String,
        given: String,
    ): SyncStorage =
        object : SyncStorage {
            private suspend fun enter() {
                delay(takes)
                check(address.isNotEmpty() && user.isNotEmpty())
                if (given != password) throw StorageTrouble(Trouble.SIGNED_OUT)
            }

            override suspend fun list(folder: String): List<String> {
                enter()
                return files.keys.filter { it.startsWith(folder) }
            }

            override suspend fun get(name: String): ByteArray? {
                enter()
                return files[name]
            }

            override suspend fun put(
                name: String,
                content: ByteArray,
            ): Boolean {
                enter()
                return files.putIfAbsent(name, content) == null
            }

            override suspend fun delete(name: String) {
                enter()
                files.remove(name)
            }
        }

    /** Another device that synced [notes] cards here. */
    fun withPhone(notes: Int = 2) =
        apply {
            runBlocking {
                val clock = TestClock()
                val local = MemoryStorage(77L)
                val editor = Editor(clock)
                val deck = local.run(editor, Command.CreateDeck("From the phone")).deck!!
                repeat(notes) {
                    val note = NoteContent(deck, NoteKind.BASIC, "Phone front $it", "back")
                    local.run(editor, Command.AddNote(note))
                }
                val storage = at("a", "me", password)
                val engine = SyncEngine(local, storage, clock, { DeviceFace("Pixel", "Android") }, {})
                engine.pass(engine.start(null))
            }
        }
}

class SyncTest {
    @Test
    fun thePasswordIsNotReadOut() =
        appTest(Device.PHONE, server = FakeServer()) {
            press("Settings")
            press("Set up sync…")
            type("Password", "secret")
            val told = field("Password").fetchSemanticsNode().config[SemanticsProperties.EditableText]
            assertEquals("••••••", told.text)
        }

    private fun AppTest.fill(password: String = "secret") {
        type("WebDAV address", "cloud.example/dav")
        type("User name", "me")
        type("Password", password)
        press("Connect")
    }

    private fun AppTest.setUp() {
        press("Settings")
        press("Set up sync…")
        fill()
    }

    private fun AppTest.cards(count: Int) =
        wait("there are $count cards") { model.decks.value?.cards == count }

    @Test
    fun withoutAServerInReachThereIsNoSync() =
        appTest(Device.DESKTOP) {
            press("Settings")
            see("Licences")
            ui.onNode(hasText("Set up sync…")).assertDoesNotExist()
        }

    @Test
    fun aNewDeviceBeginsWithTheSyncedCards() =
        appTest(Device.PHONE, sample = false, server = FakeServer().withPhone()) {
            press("Sync with another device…")
            shoot("sync-set-up")
            fill()
            see("From the phone")
            cards(2)
            press("Settings")
            see("Synced just now")
            ui.onNode(hasText("Remove")).performScrollTo()
            shoot("settings-synced")
        }

    @Test
    fun disconnectingTakesTheDeviceOffTheServer() {
        val server = FakeServer()
        appTest(Device.PHONE, server = server) {
            setUp()
            see("Synced just now")
            assertEquals(1, server.devices)
            press("Disconnect…")
            server.takes = 300.milliseconds
            press("Disconnect")
            see("Set up sync…")
            wait("the server has forgotten this device") { server.devices == 0 }
        }
    }

    @Test
    fun enterConnectsToo() =
        appTest(Device.DESKTOP, server = FakeServer()) {
            press("Settings")
            press("Set up sync…")
            type("WebDAV address", "cloud.example/dav")
            type("User name", "me")
            type("Password", "secret")
            type("Name of this device", "Laptop")
            field("Name of this device").performKeyInput { pressKey(Key.Enter) }
            see("Synced just now")
        }

    @Test
    fun cardsOnBothSidesAreAQuestion() =
        appTest(Device.DESKTOP, server = FakeServer().withPhone()) {
            see("Vocabulary")
            val before = assertNotNull(model.decks.value).cards
            setUp()
            see("Both sides have cards")
            shoot("sync-both")
            press("Merge both")
            cards(before + 2)
            see("Synced just now")
            shoot("settings-synced")
            press("Disconnect…")
            press("Disconnect")
            see("Set up sync…")
            assertEquals(before + 2, model.decks.value?.cards)
        }

    @Test
    fun theSyncedCardsCanTakeThePlaceOfThoseHere() =
        appTest(Device.TABLET, server = FakeServer().withPhone()) {
            setUp()
            press("Use the synced cards")
            cards(2)
        }

    @Test
    fun closingTheQuestionChangesNothing() =
        appTest(Device.DESKTOP, server = FakeServer().withPhone()) {
            see("Vocabulary")
            val before = assertNotNull(model.decks.value).cards
            setUp()
            see("Both sides have cards")
            press("Cancel")
            gone("Both sides have cards")
            assertEquals(before, model.decks.value?.cards)
            assertNull(model.syncing?.place?.value)
        }

    @Test
    fun aWrongPasswordIsSaidInTheSheet() =
        appTest(Device.PHONE, server = FakeServer()) {
            press("Settings")
            press("Set up sync…")
            fill("wrong")
            see(hasText("The server doesn't accept your password", substring = true))
            shoot("sync-refused")
            fill()
            see("Synced just now")
        }

    @Test
    fun theButtonsStayAboveTheKeyboardWithAProblemToo() =
        appTest(Device.PHONE_TYPING, server = FakeServer()) {
            press("Settings")
            press("Set up sync…")
            fill("wrong")
            val refused = hasText("The server doesn't accept your password", substring = true)
            see(refused)
            ui.waitForIdle()
            (listOf("Cancel", "Connect").map(::button) + ui.onNode(refused)).forEach {
                val node = it.fetchSemanticsNode()
                assertEquals(node.size.height.toFloat(), node.boundsInRoot.height, "it is seen whole")
            }
            shoot("sync-refused")
        }

    @Test
    fun thisDeviceWasSeenWhenItLastSynced() {
        val server = FakeServer()
        appTest(Device.DESKTOP, server = server) {
            setUp()
            see("Linux, seen just now")
            clock.forward(40.seconds)
            press("Sync now")
            clock.forward(30.seconds)
            press("Decks")
            press("Settings")
            see("Synced just now")
            see("Linux, seen just now")
        }
    }

    @Test
    fun aPasswordChangedOnTheServerIsAskedForAgain() {
        val server = FakeServer()
        appTest(Device.DESKTOP, server = server) {
            setUp()
            see("Synced just now")
            server.changePassword("new")
            press("Sync now")
            see(hasText("Check it, or enter the new one.", substring = true))
            shoot("settings-signed-out")
            press("Enter the password…")
            type("Password", "new")
            press("Connect")
            see("Synced just now")
            gone("Enter the password…")
        }
    }

    @Test
    fun aNoteChangedElsewhereIsSaidOnSave() =
        appTest(Device.DESKTOP) {
            press("Browse")
            press("Edit")
            val field = "Front"
            field(field)
            val id =
                assertNotNull(
                    model.browse.view
                        ?.rows
                        ?.firstOrNull(),
                ).card.id.note
            runBlocking {
                val note = collection.note(id).value()!!.content
                collection.run(Command.EditNote(id, note.copy(back = "changed elsewhere")))
            }
            type(field, "typed here")
            press("Save")
            see("Saved over a change from another device")
        }
}
