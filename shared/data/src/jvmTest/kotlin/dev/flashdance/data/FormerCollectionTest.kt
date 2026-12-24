package dev.flashdance.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.flashdance.core.Command
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import kotlinx.coroutines.flow.first
import okio.ByteString
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Sink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What Recto, as the app was called, left on a desktop comes over at the first start. */
class FormerCollectionTest {
    private val picture = "a picture".encodeToByteArray()

    private val TestFiles.old get() = DataFolder(folder.root / "Recto")
    private val TestFiles.new get() = DataFolder(folder.root / "Flashdance")

    /** Recto's folder with the sample, a picture, a backup from before the last change, and settings. */
    private suspend fun TestFiles.recto() {
        val there = CollectionFiles(platform, old, clock, newDevice = { OLD_DEVICE })
        val collection = there.open().value()
        val deck = collection.run(Command.CreateDeck("Japanese")).value().deck!!
        val media = Media(MediaSide.FRONT, MediaType.PNG, there.media.put(picture), picture.size)
        val note = NoteContent(deck, NoteKind.BASIC, "f", "b", media = listOf(media))
        collection.run(Command.AddNote(note)).value()
        there.backUpDaily().value()
        collection.run(Command.CreateDeck("After the backup")).value()
        collection.close()
        platform.files.atomicMove(old.collection, old.root / "recto.db")
        platform.files.list(old.backups).forEach {
            platform.files.atomicMove(it, it.parent!! / it.name.replace("flashdance", "recto"))
        }
        platform.files.write(old.deviceSettings) { writeUtf8("settings") }
    }

    private fun TestFiles.everyFile(root: Path): Map<Path, ByteString> =
        platform.files
            .listRecursively(root)
            .filter { platform.files.metadata(it).isRegularFile }
            .associate { it.relativeTo(root) to platform.files.read(it) { readByteString() } }

    private fun TestFiles.flashdance(
        files: FileSystem = platform.files,
        hold: () -> AutoCloseable? = { AutoCloseable { } },
        alsoCopy: suspend () -> Unit = {},
    ) = CollectionFiles(
        DataPlatform(files, platform.database, machine = null),
        new,
        clock,
        newDevice = { NEW_DEVICE },
        former = FormerCollection(old, hold, alsoCopy),
    )

    private suspend fun CollectionFiles.decks(): Set<String> {
        val collection = open().value()
        val names =
            collection
                .decks()
                .first()
                .decks
                .map { it.deck.name }
        assertEquals("ok", collection.integrity())
        collection.close()
        return names.toSet()
    }

    private val all = setOf("Japanese", "After the backup")

    private fun Outcome<*>.problem() = (this as? Outcome.Failure)?.problem

    @Test
    fun everythingComesOverAndNothingChangesThere() =
        storageTest {
            recto()
            val before = everyFile(old.root)
            var held = 0
            var passwords = 0
            val files =
                flashdance(hold = {
                    held++
                    AutoCloseable { held-- }
                }) { passwords++ }
            assertEquals(all, files.decks())
            assertEquals(before, everyFile(old.root))
            assertEquals(0, held, "Recto may be opened again")
            assertEquals(1, passwords)
            val after = everyFile(new.root)
            before.keys.filter { "recto.db" !in it.name }.forEach {
                assertEquals(
                    before[it],
                    after[it],
                    "$it",
                )
            }
            assertEquals(
                listOf("Japanese"),
                files
                    .reading(files.backups().single(), new.root / "look") { there ->
                        Outcome.Success(
                            there
                                .decks()
                                .first()
                                .decks
                                .map { it.deck.name },
                        )
                    }.value(),
            )
            assertTrue(platform.files.list(new.root).none { it.name == "arriving" })
        }

    /** Both may go on syncing, so they must not have the same id. */
    @Test
    fun theCopyIsADeviceOfItsOwn() =
        storageTest {
            recto()
            val collection = flashdance().open().value()
            val device = collection.synced.look { clock().device }
            collection.close()
            assertEquals(NEW_DEVICE, device)
        }

    @Test
    fun aCollectionThatIsThereStays() =
        storageTest {
            recto()
            val own = CollectionFiles(platform, new, clock).open().value()
            own.run(Command.CreateDeck("Own")).value()
            own.close()
            val files = flashdance(hold = { error("Nobody has to look at Recto's") })
            assertEquals(setOf("Own"), files.decks())
            assertTrue(!platform.files.exists(new.deviceSettings))
        }

    @Test
    fun itComesOverOnce() =
        storageTest {
            recto()
            assertEquals(all, flashdance().decks())
            val again = CollectionFiles(platform, DataFolder(old.root), clock)
            platform.files.copy(old.root / "recto.db", old.collection)
            again.open().value().let {
                it.run(Command.CreateDeck("Later in Recto")).value()
                it.close()
            }
            platform.files.atomicMove(old.collection, old.root / "recto.db")
            assertEquals(all, flashdance().decks())
        }

    @Test
    fun withoutRectoItBeginsEmpty() =
        storageTest {
            assertEquals(emptySet(), flashdance().decks())
            assertTrue(!platform.files.exists(old.root))
        }

    @Test
    fun rectoHasToBeClosedFirst() =
        storageTest {
            recto()
            assertEquals(Problem.FORMER_OPEN, flashdance(hold = { null }).open().problem())
            assertTrue(!platform.files.exists(new.collection))
            assertEquals(all, flashdance().decks())
        }

    /** Whatever step it ends at, the next start brings everything. */
    @Test
    fun anInterruptedMoveGoesOn() =
        storageTest {
            recto()
            val before = everyFile(old.root)
            var steps = 0
            while (true) {
                platform.files.deleteRecursively(new.root)
                val ending = EndsAfter(platform.files, steps++)
                val opened = flashdance(ending).open()
                (opened as? Outcome.Success)?.value?.close()
                assertEquals(before, everyFile(old.root), "after $steps steps")
                assertEquals(all, flashdance().decks(), "after $steps steps")
                assertEquals(1, flashdance().backups().size)
                if (!ending.hasEnded) break
            }
            assertTrue(steps > 15, "$steps")
        }

    @Test
    fun whatIsOnlyInTheLogComesToo() =
        storageTest {
            recto()
            // As after Recto was killed: its last change is in the log, which nobody has put away.
            val writing = BundledSQLiteDriver().open((old.root / "recto.db").toString())
            writing.execSQL("PRAGMA journal_mode = WAL")
            writing.execSQL("PRAGMA wal_autocheckpoint = 0")
            writing.execSQL("UPDATE decks SET name = 'In the log' WHERE name = 'After the backup'")
            val killed = platform.files.list(old.root).filter { it.name.startsWith("recto.db") }
            val kept = killed.associateWith { platform.files.read(it) { readByteString() } }
            writing.close()
            kept.filterKeys { !it.name.endsWith("-shm") }.forEach { (file, content) ->
                platform.files.write(file) { write(content) }
            }
            val before = everyFile(old.root)
            assertEquals(setOf("Japanese", "In the log"), flashdance().decks())
            assertEquals(before, everyFile(old.root))
        }

    @Test
    fun aRestoreThatRectoHadBegunIsFinished() =
        storageTest {
            recto()
            val backup = CollectionFiles(platform, old, clock).backups().single()
            val other = CollectionFiles(platform, DataFolder(folder.root / "other"), clock)
            other.open().value().close()
            val waiting = other.restore(backup).value()
            waiting.close()
            platform.files.copy(folder.root / "other" / "flashdance.db", old.root / "recto.db.incoming")
            val files = flashdance()
            assertEquals(setOf("Japanese"), files.decks())
            val replaced = files.backups().single { it.reason == Backup.Reason.REPLACED }
            val names =
                files.reading(replaced, new.root / "look") { there ->
                    Outcome.Success(
                        there
                            .decks()
                            .first()
                            .decks
                            .map { it.deck.name }
                            .toSet(),
                    )
                }
            assertEquals(all, names.value())
        }

    @Test
    fun aDamagedOneLeavesItsBackups() =
        storageTest {
            recto()
            platform.files.write(old.root / "recto.db") { writeUtf8("no collection") }
            val before = everyFile(old.root)
            val files = flashdance()
            assertEquals(Problem.UNREADABLE, files.open().problem())
            files.restore(files.backups().first()).value().close()
            assertEquals(setOf("Japanese"), files.decks())
            assertEquals(before, everyFile(old.root))
        }

    @Test
    fun everyOlderVersionComesOver() =
        schemas.forEach { (version, schema) ->
            storageTest {
                platform.files.createDirectories(old.root)
                BundledSQLiteDriver().open((old.root / "recto.db").toString()).apply {
                    create(schema)
                    execSQL("INSERT INTO meta VALUES ('collection_id', 'kept')")
                    execSQL(
                        "INSERT INTO decks (id, name, position, deleted, stamp, stamp_by) " +
                            "VALUES (x'00112233445566778899aabbccddeeff', 'Old', 0, 0, 1, 1)",
                    )
                    execSQL("PRAGMA user_version = $version")
                    close()
                }
                val before = everyFile(old.root)
                assertEquals(setOf("Old"), flashdance().decks())
                assertEquals(before, everyFile(old.root))
            }
        }

    @Test
    fun aNewerOneIsLeftAlone() =
        storageTest {
            recto()
            BundledSQLiteDriver().open((old.root / "recto.db").toString()).apply {
                execSQL("PRAGMA user_version = 99")
                close()
            }
            assertEquals(Problem.NEWER, flashdance().open().problem())
            assertTrue(!platform.files.exists(new.collection))
        }

    @Test
    fun settingsComeOnlyToAFolderWithoutAny() =
        storageTest {
            recto()
            val former = FormerCollection(old, { null })
            platform.files.createDirectories(new.root)
            platform.files.write(new.deviceSettings) { writeUtf8("own") }
            former.copySettings(platform.files, new)
            assertEquals("own", platform.files.read(new.deviceSettings) { readUtf8() })
            platform.files.delete(new.deviceSettings)
            former.copySettings(platform.files, new)
            assertEquals("settings", platform.files.read(new.deviceSettings) { readUtf8() })
            assertNotEquals(old.root, new.root)
        }

    @Test
    fun rectosPlacesAreKnown() {
        fun root(system: String) = DataFolder.formerDesktop(system, "/home/me") { null }.root.toString()
        assertEquals("/home/me/.local/share/recto", root("Linux"))
        assertEquals("/home/me/Library/Application Support/Recto", root("Mac OS X"))
    }

    /** Like a process that is killed: after so many changes to the disk, nothing more happens. */
    private class EndsAfter(
        files: FileSystem,
        private var left: Int,
    ) : ForwardingFileSystem(files) {
        var hasEnded = false

        private fun step() {
            if (left-- <= 0) {
                hasEnded = true
                throw IOException("ended")
            }
        }

        override fun sink(
            file: Path,
            mustCreate: Boolean,
        ): Sink {
            step()
            return super.sink(file, mustCreate)
        }

        override fun atomicMove(
            source: Path,
            target: Path,
        ) {
            step()
            super.atomicMove(source, target)
        }

        override fun delete(
            path: Path,
            mustExist: Boolean,
        ) {
            step()
            super.delete(path, mustExist)
        }

        override fun createDirectory(
            dir: Path,
            mustCreate: Boolean,
        ) {
            step()
            super.createDirectory(dir, mustCreate)
        }
    }

    private companion object {
        const val OLD_DEVICE = 77L
        const val NEW_DEVICE = 78L
    }
}
