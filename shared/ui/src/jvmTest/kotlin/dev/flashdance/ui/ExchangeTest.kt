package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsNotEnabled
import dev.flashdance.core.Command
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Wording
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.MediaStore
import dev.flashdance.io.Archive
import dev.flashdance.io.Contents
import dev.flashdance.io.ImportOutcome
import dev.flashdance.io.Package
import dev.flashdance.ui.app.ExchangeStep
import dev.flashdance.ui.app.FileWindows
import dev.flashdance.ui.app.IncomingFile
import dev.flashdance.ui.app.Saving
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A system in which the person always chooses [next]. */
class FakeWindows : FileWindows {
    val folder = createTempDirectory("flashdance-files").toOkioPath()
    var next: Path? = null
    var onChosen: (IncomingFile) -> Unit = {}
    var saving = Saving.DONE
    val saved = mutableListOf<Path>()

    fun file(
        name: String,
        content: ByteArray,
    ) = (folder / name).also { path ->
        FileSystem.SYSTEM.write(path) { write(content) }
        next = path
    }

    override fun choose(): Boolean {
        next?.let { from -> onChosen(IncomingFile(from.name) { FileSystem.SYSTEM.copy(from, it) }) }
        return true
    }

    override suspend fun save(
        file: Path,
        type: String,
    ): Saving {
        if (saving == Saving.DONE) {
            FileSystem.SYSTEM.copy(file, folder / file.name)
            saved += folder / file.name
        }
        return saving
    }
}

class ExchangeTest {
    private val windows = FakeWindows()

    @AfterTest
    fun clean() {
        windows.folder.toFile().deleteRecursively()
    }

    private fun anki() =
        Package()
            .apply {
                decks += mapOf(2L to "Languages::French::Verbs", 3L to "Rivers")
                types += listOf(Package.REVERSED, Package.CLOZE)
                note(
                    1_001,
                    "aller",
                    "to go",
                    cards = listOf(card(deck = 2, type = 2, due = 370, ivl = 30, factor = 2300)),
                )
                note(
                    1_002,
                    "un <img src=\"1.png\">",
                    "one",
                    "y",
                    type = 200,
                    cards = listOf(card(0, 2), card(1, 2)),
                )
                note(1_003, "The {{c1::Danube}}", "", type = 300, cards = listOf(card(deck = 3)))
                note(1_004, "[sound:x.mp3]", "a bird", cards = listOf(card(deck = 3)))
                reviews += "1797595200000, 10010, 3, 30, 12, 2300, 4000, 1"
            }.write(FileSystem.SYSTEM, windows.folder, Package.Layout.NEWER)
            .also { windows.next = it }

    private fun AppTest.cards() =
        runBlocking {
            collection
                .browse(BrowseQuery())
                .value()
                .page(0, 1_000)
                .value()
        }

    private fun AppTest.settings() {
        press("Settings")
        see("Import…")
    }

    private val table =
        "word,meaning,,topic\nhola,hello,,greeting\nadiós,goodbye,\nnada,\n"
            .encodeToByteArray()

    private fun screens(device: Device) {
        appTest(device, sample = false, windows = windows) {
            see("Import…")
            shoot("decks-empty-import")
        }
        appTest(device, windows = windows) {
            settings()
            press("Backups…")
            see("There are none yet.")
            press("Back up now")
            see("Made by you", isPart = true)
            shoot("backups")
            press("Options for the backup of Mon 21 Dec")
            press("Restore…")
            see("Restore the backup of Mon 21 Dec?")
            shoot("restore")
            press("Cancel")
            press("Close")
            shoot("settings-data")
            press("Export…")
            shoot("export")
            press("Export…")
            see("Exported")
            windows.next = windows.saved.single()
            press("Import…")
            see("Reviews")
            shoot("import-archive")
            press("Cancel")
            anki()
            press("Import…")
            see("Rivers")
            shoot("import-anki")
            press("Cancel")
            windows.file("Spanish.csv", table)
            press("Import…")
            see("The first card")
            press("First row: A card")
            press("Headings")
            see("2 to add")
            shoot("import-table")
            press("Cancel")
            windows.file("holiday.jpg", ByteArray(5_000))
            press("Import…")
            see("Can't import holiday.jpg")
            shoot("import-refused")
        }
    }

    @Test
    fun phoneScreens() = screens(Device.PHONE)

    @Test
    fun tabletScreens() = screens(Device.TABLET)

    @Test
    fun desktopScreens() = screens(Device.DESKTOP)

    @Test
    fun largeTextScreens() = screens(Device.PHONE_LARGE_TEXT)

    @Test
    fun anAnkiDeckIsImportedAndTakenBack() =
        appTest(Device.PHONE, sample = false, windows = windows) {
            anki()
            press("Import…")
            see("4")
            press("Import")
            see("4 cards imported")
            see("French — Verbs")
        }

    /** Someone who had the deck before Flashdance had pictures gets them by importing it again. */
    @Test
    fun aDeckImportedBeforeCanStillBringItsPictures() =
        appTest(Device.PHONE, sample = false, windows = windows) {
            val made = Package().apply { note(1_001, "un <img src=\"1.gif\">", "one") }

            fun choose() {
                windows.next = made.write(FileSystem.SYSTEM, windows.folder, Package.Layout.NEWER)
            }
            choose()
            press("Import…")
            press("Import")
            see("1 card imported")
            made.media["1.gif"] = "GIF89a".encodeToByteArray() + byteArrayOf(1, 0, 1, 0)
            choose()
            settings()
            press("Import…")
            see("You have these cards already.", isPart = true)
            press("Import")
            see("1 entry updated")
        }

    @Test
    fun aTableMakesItsDeckAndUndoTakesBothBack() =
        appTest(Device.DESKTOP, sample = false, windows = windows) {
            windows.file("Spanish.csv", table)
            press("Import…")
            see("New deck: Spanish")
            press("First row: A card")
            press("Headings")
            see("2 to add")
            see("Row 4 is left out: something is missing in it.")
            press("Import")
            see("2 cards imported")
            assertEquals(setOf("Spanish"), cards().map { it.deckName }.toSet())
            press("Undo")
            see("No decks yet")
            assertEquals(emptyList(), cards())
            // Before the import a backup was made.
            assertEquals(1, copies().count { "before-import" in it.name })
        }

    @Test
    fun anExportedTableIsKnownAgain() =
        appTest(Device.DESKTOP, windows = windows) {
            settings()
            press("Export…")
            press("Format: Archive")
            press("Table (CSV)")
            press("Export…")
            see("Exported")
            val file = windows.saved.single()
            assertEquals("Flashdance 2026-12-21.csv", file.name)
            assertTrue(FileSystem.SYSTEM.read(file) { readUtf8() }.startsWith("Front,Back,Note,Tags,Deck"))
            windows.next = file
            press("Import…")
            // Every front is there already, and the first row is no card.
            see("skipped", isPart = true)
            button("Import").assertIsNotEnabled()
        }

    private fun foundScreens(device: Device) =
        appTest(device, windows = windows) {
            press("Browse")
            type("Search cards", "capital")
            wait("it is found") { (model.browse.view?.size ?: 0) in 1..<cards().size }
            if (device != Device.DESKTOP) press("Decks")
            settings()
            press("Export…")
            press("Cards: All")
            press(Wording.foundInBrowse(model.browse.view!!.size))
            see("holds only the cards found", isPart = true)
            shoot("export-found")
        }

    @Test
    fun phoneFound() = foundScreens(Device.PHONE)

    @Test
    fun desktopFound() = foundScreens(Device.DESKTOP)

    @Test
    fun largeTextFound() = foundScreens(Device.PHONE_LARGE_TEXT)

    @Test
    fun onlyWhatBrowseFoundIsExported() =
        appTest(Device.DESKTOP, windows = windows) {
            val all = cards()
            press("Browse")
            type("Search cards", "capital")
            wait("it is found") { (model.browse.view?.size ?: 0) in 1..<all.size }
            val query = BrowseQuery("capital")
            val found =
                runBlocking {
                    collection
                        .browse(query)
                        .value()
                        .page(0, 1_000)
                        .value()
                }
            val notes = found.map { it.card.id.note }.toSet()
            settings()
            press("Export…")
            press("Cards: All")
            press(Wording.foundInBrowse(model.browse.view!!.size))
            press("Export…")
            wait("it is saved") { windows.saved.size == 1 }
            val archive = windows.saved.last()
            assertEquals("Flashdance found cards 2026-12-21.flashdance", archive.name)
            val contents = runBlocking { archives().look(archive) }
            assertEquals(
                all.count { it.card.id.note in notes },
                assertIs<ImportOutcome.Done<Contents>>(contents).value.cards,
            )

            wait("the sheet is gone") { model.exchange?.step?.value == ExchangeStep.Resting }
            press("Export…")
            press("Cards: All")
            press(Wording.foundInBrowse(model.browse.view!!.size))
            press("Format: Archive")
            press("Table (CSV)")
            see("The text of the cards found", isPart = true)
            press("Export…")
            wait("it is saved") { windows.saved.size == 2 }
            val table = windows.saved.last()
            assertEquals("Flashdance found cards 2026-12-21.csv", table.name)
            assertEquals(
                notes.size + 1,
                FileSystem.SYSTEM
                    .read(table) { readUtf8() }
                    .trim()
                    .lines()
                    .size,
            )

            // With nothing looked for there is nothing to choose.
            press("Browse")
            type("Search cards", "")
            settings()
            press("Export…")
            button("Format: Archive")
            assertEquals(ExchangeStep.Exporting(), model.exchange?.step?.value)
        }

    @Test
    fun aBackupIsRestored() =
        appTest(Device.DESKTOP, windows = windows) {
            val before = cards().size
            settings()
            press("Backups…")
            press("Back up now")
            see("Made by you", isPart = true)
            press("Close")
            val deck = decks.values.first()
            runBlocking {
                collection.run(Command.AddNote(NoteContent(deck, NoteKind.BASIC, "since", "then"))).value()
            }
            assertEquals(before + 1, cards().size)
            press("Backups…")
            press("Options for the backup of Mon 21 Dec")
            press("Restore…")
            press("Restore")
            see("Restored the backup of Mon 21 Dec")
            see("Study all")
            assertEquals(before, cards().size)
            // What it replaced is a backup too, and takes its place again.
            settings()
            press("Backups…")
            see("Before restoring", isPart = true)
        }

    @Test
    fun aBackupIsExportedAsAnArchive() =
        appTest(Device.DESKTOP, windows = windows) {
            settings()
            press("Backups…")
            press("Back up now")
            see("Made by you", isPart = true)
            press("Options for the backup of Mon 21 Dec")
            press("Export…")
            see("Exported")
            val found = runBlocking { archives().look(windows.saved.single()) }
            assertEquals(cards().size, assertIs<ImportOutcome.Done<Contents>>(found).value.cards)
        }

    /** Without the lists of pictures and sounds that lie beside them. */
    private fun AppTest.copies() = FileSystem.SYSTEM.list(folder.backups).filter { it.name.endsWith(".zst") }

    @Test
    fun aDamagedBackupLeavesEverythingAsItWas() =
        appTest(Device.DESKTOP, windows = windows) {
            val before = cards().size
            settings()
            press("Backups…")
            press("Back up now")
            see("Made by you", isPart = true)
            val backup = copies().single()
            FileSystem.SYSTEM.write(backup) { writeUtf8("nothing of the kind") }
            press("Options for the backup of Mon 21 Dec")
            press("Restore…")
            press("Restore")
            see("The backup was not restored.", isPart = true)
            assertEquals(before, cards().size)
        }

    @Test
    fun restoringEndsSyncing() {
        val server = FakeServer()
        appTest(Device.DESKTOP, server = server, windows = windows) {
            settings()
            press("Set up sync…")
            type("WebDAV address", "cloud.example/dav")
            type("User name", "me")
            type("Password", "secret")
            press("Connect")
            wait("it syncs") {
                model.syncing
                    ?.place
                    ?.value
                    ?.last != null
            }
            press("Backups…")
            press("Back up now")
            see("Made by you", isPart = true)
            press("Options for the backup of Mon 21 Dec")
            press("Restore…")
            see("This device stops syncing.", isPart = true)
            press("Restore")
            see("Restored the backup of Mon 21 Dec")
            wait("it no longer syncs") { model.syncing?.place?.value == null }
            assertNotNull(model.syncing)
        }
    }

    @Test
    fun closingThePreviewLeavesNothingBehind() =
        appTest(Device.PHONE, sample = false, windows = windows) {
            anki()
            press("Import…")
            see("Rivers")
            key(Key.Escape)
            gone("Rivers")
            wait("the copy is gone") {
                val left = FileSystem.SYSTEM.listRecursively(folder.root / "scratch").toList()
                left.none { FileSystem.SYSTEM.metadata(it).isRegularFile }
            }
            assertEquals(emptyList(), cards())
        }

    /** Looking changes nothing, so it does not matter where it would keep files. */
    private fun archives() = Archive(FileSystem.SYSTEM, MediaStore(FileSystem.SYSTEM, "/nowhere".toPath()))
}
