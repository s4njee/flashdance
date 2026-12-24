package dev.flashdance.data

import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

class BackupTest {
    @Test
    fun oneCopyADayWhileTheCollectionIsOpen() =
        storageTest {
            val sample = sample()
            val first = files.backUpDaily().value()!!
            assertEquals("flashdance-2026-12-21-daily.db.zst", first.path.name)
            assertEquals(null, files.backUpDaily().value())
            clock.forward(1.days)
            assertEquals(
                "flashdance-2026-12-22-daily.db.zst",
                files
                    .backUpDaily()
                    .value()!!
                    .path.name,
            )
            repeat(2) { files.backUp(Backup.Reason.BEFORE_IMPORT).value() }
            assertEquals(
                listOf(
                    "flashdance-2026-12-22-daily.db.zst",
                    "flashdance-2026-12-22-before-import.db.zst",
                    "flashdance-2026-12-22-before-import-2.db.zst",
                    "flashdance-2026-12-21-daily.db.zst",
                ).sorted(),
                files.backups().map { it.path.name }.sorted(),
            )
            sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1))
        }

    @Test
    fun aBackupTakesLessRoomAndGivesBackTheSame() =
        storageTest {
            val sample = sample()
            val sound = "ID3 sound".encodeToByteArray()
            val media = Media(MediaSide.BACK, MediaType.MP3, files.media.put(sound), sound.size)
            val content =
                NoteContent(sample.decks.getValue("ja"), NoteKind.BASIC, "f", "b", media = listOf(media))
            val note = sample.run(Command.AddNote(content)).cards
            val backup = files.backUp(Backup.Reason.ASKED_FOR).value()
            val names = platform.files.list(folder.backups).map { it.name }
            assertEquals(
                listOf(backup.path.name, backup.path.name + Backup.USES),
                names.sorted(),
                "nothing is left over",
            )
            // Plain, as a file of its own.
            val plain = folder.root / "plain"
            val bytes =
                files.reading(backup, plain) {
                    Outcome.Success(platform.files.metadata(plain / "flashdance.db").size!!)
                }
            assertTrue(backup.bytes * 2 < bytes.value(), "${backup.bytes} of $bytes")

            // Only the backup uses it now. With the list of its files or without, that is seen.
            sample.run(Command.DeleteCards(note))
            repeat(2) {
                clock.forward(100.days)
                assertEquals(0, files.cleanMedia(sample.collection).value())
                platform.files.delete(folder.backups / (backup.path.name + Backup.USES))
            }
            assertTrue(files.media.has(media))
            close()
            val restored = files.restore(backup).value()
            assertEquals(1, restored.reading { media(deletedSince = null) }.value().size)
            restored.close()
        }

    /** As Flashdance made them before they were packed. */
    @Test
    fun aPlainBackupCanStillBeRestored() =
        storageTest {
            val sample = sample()
            val before = sample.collection.database.everything()
            close()
            platform.files.createDirectories(folder.backups)
            platform.files.copy(folder.collection, folder.backups / "flashdance-2026-12-20-daily.db")
            open().run(Command.CreateDeck("Since")).value()
            close()
            assertEquals(
                "flashdance-2026-12-20-daily.db",
                files
                    .backups()
                    .single()
                    .path.name,
            )
            val restored = files.restore(files.backups().single()).value()
            assertEquals(before.cards, restored.database.everything().cards)
            assertEquals(before.decks, restored.database.everything().decks)
            restored.close()
        }

    @Test
    fun restoringBringsBackTheCardsAsAnotherDevice() =
        storageTest {
            val sample = sample()
            val id = sample.collection.id().value()
            val before = sample.collection.database.everything()
            val backup = files.backUp(Backup.Reason.ASKED_FOR).value()
            sample.run(Command.DeleteDeck(sample.decks.getValue("ja")))
            close()

            val restored = files.restore(backup).value()
            val after = restored.database.everything()
            assertEquals(id, restored.id().value())
            assertEquals(before.copy(clock = after.clock), after)
            assertNotEquals(before.clock.device, after.clock.device)
            assertEquals(before.clock.time, after.clock.time)
            restored.run(Command.CreateDeck("After")).value()
            restored.close()

            // What it replaced is kept, and can be restored in turn.
            val replaced = files.backups().single { it.reason == Backup.Reason.REPLACED }
            val again = files.restore(replaced).value()
            assertEquals(
                16,
                again
                    .decks()
                    .first()
                    .cards,
            )
            again.close()
        }

    /** Stops at the nth change to a file name, as a crash would. */
    private class Crashing(
        files: okio.FileSystem,
        private var movesLeft: Int,
    ) : ForwardingFileSystem(files) {
        override fun atomicMove(
            source: Path,
            target: Path,
        ) {
            if (movesLeft-- == 0) throw IOException("crash")
            super.atomicMove(source, target)
        }
    }

    @Test
    fun aRestoreCutShortLeavesOneOfTheTwo() =
        storageTest {
            val sample = sample()
            val backup = files.backUp(Backup.Reason.ASKED_FOR).value()
            sample.run(Command.DeleteDeck(sample.decks.getValue("ja")))
            close()
            var finished = 0
            for (moves in 0..2) {
                val crashing = DataPlatform(Crashing(platform.files, moves), platform.database)
                val outcome = CollectionFiles(crashing, folder, clock).restore(backup)
                assertEquals(Outcome.Failure(Problem.OTHER), outcome, "after $moves moves")
                val collection = files.open().value()
                val cards = collection.decks().first().cards
                assertTrue(cards == 16 || cards == 27)
                if (cards == 27) finished++
                // Before the prepared copy has its name nothing has happened; after, the restore is certain.
                assertEquals(if (moves == 0) 16 else 27, cards)
                collection.close()
            }
            assertEquals(2, finished)
        }

    @Test
    fun closingWaitsForWhoIsReading() =
        storageTest {
            val collection = sample().collection
            val begun = CompletableDeferred<Unit>()
            val goOn = CompletableDeferred<Unit>()
            coroutineScope {
                val reader =
                    async {
                        collection.reading {
                            begun.complete(Unit)
                            goOn.await()
                            clock().device
                        }
                    }
                begun.await()
                val closing = launch { collection.close() }
                assertNull(withTimeoutOrNull(100.milliseconds) { closing.join() }, "someone is reading")
                goOn.complete(Unit)
                assertIs<Outcome.Success<*>>(reader.await())
                closing.join()
            }
            // Asked too late: it ends like something cancelled, and the app lives.
            assertFailsWith<CancellationException> { collection.outlook(listOf(clock.now())) }
        }

    @Test
    fun aDamagedBackupIsNotRestored() =
        storageTest {
            sample()
            val backup = files.backUp(Backup.Reason.ASKED_FOR).value()
            close()
            val whole = platform.files.read(backup.path) { readByteArray() }
            val text = "not a database, though long enough to be read as one".repeat(99).encodeToByteArray()
            listOf(text, ByteArray(0), whole.copyOf(whole.size / 2), whole.copyOf(whole.size - 1)).forEach {
                platform.files.write(backup.path) { write(it) }
                assertEquals(Outcome.Failure(Problem.UNREADABLE), files.restore(backup), "${it.size} bytes")
            }
            assertEquals(27, open().decks().first().cards)
        }

    private fun backup(
        day: LocalDate,
        reason: Backup.Reason = Backup.Reason.DAILY,
    ) = Backup(Backup.name(day, reason, 1).toPath(), day, reason, 1)

    @Test
    fun keepsSevenDaysAndFourWeeks() {
        val today = LocalDate(2026, 12, 21)
        val daily = List(60) { backup(today.minus(it, DateTimeUnit.DAY)) }
        val kept = daily - Backup.outdated(daily).toSet()
        assertEquals(
            // Monday the 21st back to Tuesday the 15th; then the last day held of each week before.
            List(7) { today.minus(it, DateTimeUnit.DAY) } +
                listOf("2026-12-14", "2026-12-13", "2026-12-06", "2026-11-29").map(LocalDate::parse),
            kept.map { it.day },
        )
        // Run every day for a year, there is always one from about a month ago.
        var backups = emptyList<Backup>()
        repeat(365) {
            backups = backups + backup(today.minus(364 - it, DateTimeUnit.DAY))
            backups = backups - Backup.outdated(backups).toSet()
        }
        assertEquals(11, backups.size)
        assertTrue(backups.minOf { it.day } <= today.minus(21, DateTimeUnit.DAY))

        val others = List(9) { backup(today.minus(it, DateTimeUnit.DAY), Backup.Reason.BEFORE_IMPORT) }
        assertEquals(others.drop(5), Backup.outdated(others))
    }

    @Test
    fun otherFilesAreNotTakenForBackups() {
        val names =
            listOf(
                "flashdance-2026-13-01-daily.db",
                "flashdance-2026-12-21-weekly.db",
                "notes.db",
                "unfinished.tmp",
            )
        names.forEach { assertEquals(null, Backup.parse(it.toPath(), 1), it) }
        assertEquals(
            Backup.Reason.BEFORE_IMPORT,
            Backup.parse("flashdance-2026-12-21-before-import-12.db".toPath(), 1)?.reason,
        )
    }
}
