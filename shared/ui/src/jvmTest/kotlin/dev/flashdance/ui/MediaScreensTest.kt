package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.TestClock
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.MediaStore
import dev.flashdance.io.Package
import dev.flashdance.ui.app.ExchangeStep
import dev.flashdance.ui.media.SoundPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Notes what it is given, and plays each until it is told that it has ended. */
class FakePlayer : SoundPlayer {
    val heard = mutableListOf<Pair<String, Boolean>>()
    var stopped = 0
    var works = true
    private var end = CompletableDeferred<Unit>()

    override suspend fun play(
        file: Path,
        type: MediaType,
        isAsked: Boolean,
    ): Boolean {
        heard += FileSystem.SYSTEM.read(file) { readUtf8() }.removePrefix("ID3 ") to isAsked
        if (!works) return false
        end = CompletableDeferred()
        try {
            end.await()
        } finally {
            if (!end.isCompleted) stopped++
        }
        return true
    }

    fun finish() = end.complete(Unit)
}

class MediaScreensTest {
    private val player = FakePlayer()
    private val windows = FakeWindows()

    @AfterTest
    fun clean() {
        windows.folder.toFile().deleteRecursively()
    }

    private fun sound(name: String) = "ID3 $name".encodeToByteArray()

    private fun picture(
        width: Int,
        height: Int,
        from: Color = Color(0x2A, 0x4B, 0x7C),
    ): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        with(image.createGraphics()) {
            paint = GradientPaint(0f, 0f, from, 0f, height.toFloat(), Color(0xE8, 0xB0, 0x6A))
            fillRect(0, 0, width, height)
            // At the very edge, to show that nothing is cut off.
            color = Color.WHITE
            drawRect(0, 0, width - 1, height - 1)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    private val scene = picture(400, 225)
    private val tall = picture(90, 900, Color(0x6A, 0x2A, 0x4B))

    private fun ByteArray.on(
        side: MediaSide,
        type: MediaType = MediaType.MP3,
    ) = Media(side, type, MediaStore.idOf(this), size)

    private val notes =
        listOf(
            NoteContent(
                DECK,
                NoteKind.BASIC,
                "neko ga neru yo",
                "Look, the cat is asleep.",
                "猫 が 寝る よ · to sleep",
                media =
                    listOf(
                        scene.on(MediaSide.FRONT, MediaType.PNG),
                        sound("question").on(MediaSide.FRONT),
                    ),
            ),
            NoteContent(
                DECK,
                NoteKind.BASIC,
                "駅 で 傘 を 買う",
                "えき で かさ を かう",
                media =
                    listOf(
                        tall.on(MediaSide.BACK, MediaType.PNG),
                        sound("answer").on(MediaSide.BACK),
                        sound("slowly").on(MediaSide.BACK),
                    ),
            ),
            NoteContent(
                DECK,
                NoteKind.BASIC,
                "",
                "Only heard",
                media = listOf(sound("only").on(MediaSide.FRONT)),
            ),
        )

    private val fill: suspend (FlashdanceCollection, Map<String, DeckId>, TestClock) -> Unit = {
        collection,
        _,
        _,
        ->
        val deck =
            checkNotNull(collection.run(Command.CreateDeck("Listening")).value().deck)
        notes.forEach { collection.run(Command.AddNote(it.copy(deck = deck))).value() }
    }

    private fun AppTest.arrive() {
        listOf(scene, tall, sound("question"), sound("answer"), sound("slowly"), sound("only"))
            .forEach { media.put(it) }
    }

    private fun AppTest.inView(text: String) =
        runCatching {
            ui.onNodeWithText(text, substring = true, useUnmergedTree = true).assertIsDisplayed()
        }.isSuccess

    private fun filled(
        device: Device,
        test: AppTest.() -> Unit,
    ) = appTest(device, sample = false, windows = windows, player = player, prepare = fill, test = test)

    private fun screens(device: Device) =
        filled(device) {
            arrive()
            press("Study all")
            see(hasContentDescription("Picture"))
            shoot("media-question")
            press("Show answer")
            // It does not lie below the edge, not even on a phone on its side.
            wait("the answer is in view") { inView("Look, the cat is asleep.") }
            shoot("media-answer")
            key(Key.Three)
            see("駅 で 傘 を 買う")
            press("Show answer")
            see(hasContentDescription("Picture"))
            wait("the answer is in view") { inView("えき で かさ を かう") }
            shoot("media-answer-tall")
        }

    @Test
    fun phone() = screens(Device.PHONE)

    @Test
    fun phoneOnItsSide() = screens(Device.PHONE_ON_ITS_SIDE)

    @Test
    fun tablet() = screens(Device.TABLET)

    @Test
    fun tabletTall() = screens(Device.TABLET_TALL)

    @Test
    fun desktop() = screens(Device.DESKTOP)

    @Test
    fun soundsPlayOnceForEachSide() =
        filled(Device.DESKTOP) {
            arrive()
            press("Study all")
            wait("the question is heard") { player.heard == listOf("question" to false) }
            // The answer has none, so the question's goes on, and R plays that.
            key(Key.Spacebar)
            see("Look, the cat is asleep.")
            recreate()
            see("Look, the cat is asleep.")
            assertEquals(1, player.heard.size, "not again because the view was made again")
            key(Key.R)
            wait("the question is heard again") {
                player.heard.size == 2 &&
                    player.heard[1] == "question" to true
            }

            player.heard.clear()
            key(Key.Three)
            see("駅 で 傘 を 買う")
            assertTrue(player.stopped > 0, "it stops when its card goes")
            assertEquals(emptyList(), player.heard, "a sound on the answer would give it away")
            key(Key.Spacebar)
            wait("the first is heard") { player.heard == listOf("answer" to false) }
            player.finish()
            wait("and then the other") { player.heard == listOf("answer" to false, "slowly" to false) }
            press("Decks")
            wait("it stops when the view goes") {
                model.media
                    ?.sounds
                    ?.current
                    ?.value == null
            }
        }

    @Test
    fun aPressedSoundLeavesTheKeysToTheCard() =
        filled(Device.DESKTOP) {
            arrive()
            press("Study all")
            wait("it is heard") { player.heard.size == 1 }
            press("Play sound")
            wait("it is heard again") { player.heard.size == 2 }
            key(Key.Spacebar)
            see("Look, the cat is asleep.")
            assertEquals(2, player.heard.size)
        }

    @Test
    fun soundsWaitToBePressedIfWanted() =
        filled(Device.PHONE) {
            arrive()
            press("Settings")
            press("Play sounds: By themselves")
            press("When pressed")
            see("When pressed")
            shoot("settings-sounds")
            key(Key.Escape)
            press("Study all")
            see("neko ga neru yo")
            ui.waitForIdle()
            assertEquals(emptyList(), player.heard)
            press("Play sound")
            wait("it is heard") { player.heard == listOf("question" to true) }
        }

    @Test
    fun whatCannotBePlayedIsSaid() =
        filled(Device.PHONE) {
            arrive()
            player.works = false
            press("Study all")
            see("neko ga neru yo")
            wait("it was tried") { player.heard.size == 1 }
            assertEquals(null, model.message.value, "nobody asked for it")
            press("Play sound")
            see("This sound can't be played here.")
        }

    @Test
    fun filesThatAreNotHereYet() =
        filled(Device.PHONE) {
            press("Study all")
            see(hasContentDescription("Picture that isn't on this device yet"))
            button("Sound that isn't on this device yet").assertIsNotEnabled()
            assertEquals(emptyList(), player.heard)
            shoot("media-missing")
            key(Key.R)
            assertEquals(emptyList(), player.heard)
        }

    private fun browsed(device: Device) =
        filled(device) {
            arrive()
            press("Browse")
            // A question without words is still something in the list.
            see("Sound")
            press("neko ga neru yo")
            see(hasContentDescription("Picture"))
            shoot("media-card")
            assertEquals(emptyList(), player.heard, "nothing plays by itself here")
            press("Play sound")
            wait("it is heard") { player.heard == listOf("question" to true) }
            press("Edit")
            see("1 picture, 1 sound")
            type("Note", "to sleep")
            shoot("media-edit")
            press("Save")
            wait("it is saved") { content("neko ga neru yo").hint == "to sleep" }
            assertEquals(notes[0].media, content("neko ga neru yo").media)
        }

    private fun AppTest.content(front: String) =
        runBlocking {
            val found = collection.browse(dev.flashdance.data.BrowseQuery()).value()
            found
                .page(0, 10)
                .value()
                .first { it.note.front == front }
                .note
        }

    @Test
    fun phoneBrowse() = browsed(Device.PHONE)

    @Test
    fun tabletBrowse() = browsed(Device.TABLET)

    @Test
    fun desktopBrowse() = browsed(Device.DESKTOP)

    @Test
    fun aNoteThatIsOnlyHeardCanBeSaved() =
        filled(Device.DESKTOP) {
            arrive()
            press("Browse")
            press("Sound")
            press("Edit")
            see("1 sound")
            type("Back", "Only heard, still")
            press("Save")
            wait("it is saved") { content("").back == "Only heard, still" }
        }

    // --- files

    private fun spoken() =
        Package().apply {
            decks += mapOf(2L to "Course::Listen", 3L to "Course::Read")
            types +=
                Package.Type(
                    600,
                    "Scene",
                    listOf("Sound", "Picture", "Spaced", "Kana", "Meaning", "Romaji", "Again"),
                    listOf(
                        "{{Sound}}{{Picture}}{{Romaji}}" to "{{Meaning}}",
                        "{{Sound}}{{Picture}}{{Romaji}}" to "{{Again}}",
                    ),
                )
            media["a.mp3"] = sound("a")
            media["a.png"] = scene
            listOf(
                listOf("駅 で 傘 を 買う", "えき で かさ を かう", "An umbrella", "eki de kasa o kau"),
                listOf("犬 が 来る", "いぬ が くる", "The dog comes", "inu ga kuru"),
            ).forEachIndexed { n, words ->
                note(
                    3_000L + n,
                    "[sound:a.mp3]",
                    "<img src=a.png>",
                    *words.toTypedArray(),
                    words.last(),
                    type = 600,
                    cards = listOf(card(0, 2), card(1, 3)),
                )
            }
            note(3_010, "[sound:gone.mp3]a bird", "un oiseau", cards = listOf(card(0, 2)))
        }

    private fun reading(device: Device) =
        appTest(device, sample = false, windows = windows, player = player) {
            windows.next = spoken().write(FileSystem.SYSTEM, windows.folder, Package.Layout.NEWER)
            press("Import…")
            see("2 cards show the same words on both sides.")
            button("Question: Spaced: 駅 で 傘 を 買う")
            button("Answer: Kana: えき で かさ を かう")
            see("1 picture, 1 sound")
            shoot("import-reading")
            press("Question: Spaced: 駅 で 傘 を 買う")
            press("Leave these cards out")
            wait("they are left out") {
                (model.exchange?.step?.value as? ExchangeStep.OfAnki)?.report?.cards ==
                    3
            }
            press("Question: Leave these cards out")
            press("Meaning: An umbrella")
            press("Answer: Kana: えき で かさ を かう")
            press("Spaced: 駅 で 傘 を 買う")
            wait("they are back") {
                val step = model.exchange?.step?.value as? ExchangeStep.OfAnki
                step?.isLooking == false && step.report.cards == 5
            }
            press("Import")
            see("5 cards imported")
            val read = content("An umbrella")
            assertEquals("駅 で 傘 を 買う" to "eki de kasa o kau", read.back to read.hint)
            assertEquals(listOf(MediaSide.BACK, MediaSide.BACK), read.media.map { it.side })
            assertTrue(read.media.all(media::has))
        }

    @Test
    fun phoneReading() = reading(Device.PHONE)

    @Test
    fun tabletReading() = reading(Device.TABLET)

    @Test
    fun desktopReading() = reading(Device.DESKTOP)

    @Test
    fun anArchiveCanDoWithoutPicturesAndSounds() =
        filled(Device.DESKTOP) {
            arrive()
            press("Settings")
            press("Export…")
            see("6 pictures and sounds", isPart = true)
            shoot("export-media")
            press("Export…")
            see("Exported")
            val whole = FileSystem.SYSTEM.metadata(windows.saved.single()).size!!
            press("Export…")
            see("6 pictures and sounds", isPart = true)
            press("Off")
            assertEquals(false, assertIs<ExchangeStep.Exporting>(model.exchange?.step?.value).withMedia)
            press("Export…")
            wait("the other is there") { windows.saved.size == 2 }
            assertNotEquals(whole, FileSystem.SYSTEM.metadata(windows.saved.last()).size!!)
            // A table never has any.
            press("Export…")
            press("Format: Archive")
            press("Table (CSV)")
            gone("Pictures and sounds")
        }

    // --- syncing

    @Test
    fun picturesAndSoundsWaitForWiFiUnlessToldOtherwise() {
        val network = MutableStateFlow(false)
        val server = FakeServer()
        appTest(
            Device.PHONE,
            sample = false,
            server = server,
            player = player,
            freeNetwork = network,
            prepare = fill,
        ) {
            arrive()
            press("Settings")
            press("Set up sync…")
            type("WebDAV address", "cloud.example/dav")
            type("User name", "me")
            type("Password", "secret")
            press("Connect")
            see("6 pictures and sounds wait for Wi-Fi", isPart = true)
            assertEquals(0, server.media)
            shoot("settings-mobile")
            press("On")
            wait("they are sent") { server.media > 0 }
            wait("nothing waits") {
                model.syncing
                    ?.media
                    ?.value
                    ?.filesToSend == 0
            }
        }
    }

    private companion object {
        /** Stands for the deck until there is one. */
        val DECK = DeckId(kotlin.uuid.Uuid.fromLongs(0, 1))
    }
}
