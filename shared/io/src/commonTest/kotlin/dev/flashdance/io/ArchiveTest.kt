package dev.flashdance.io

import dev.flashdance.core.CardId
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Grade
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.StudySettings
import dev.flashdance.core.sample.loadSample
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import kotlinx.coroutines.CancellationException
import okio.Buffer
import okio.GzipSink
import okio.GzipSource
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.openZip
import okio.use
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ArchiveTest {
    private class Filled(
        val decks: Map<String, DeckId>,
        val cards: List<CardId>,
    )

    /** The sample, with something of every kind done to it. */
    private suspend fun TestDevices.fill(collection: FlashdanceCollection): Filled {
        val at = StudySettings().days.moment(clock)
        val (decks, cards) = loadSample(at) { collection.run(it).value() }
        listOf(
            Command.Answer(cards[0], Grade.GOOD, 1_200),
            Command.Answer(cards[1], Grade.AGAIN, 800),
            Command.SetSuspended(listOf(cards[2]), true),
            Command.DeleteCards(listOf(cards[3])),
        ).forEach { collection.run(it).value() }
        collection.run(Command.Answer(cards[4], Grade.EASY, 500)).value()
        collection.undo().value()
        return Filled(decks, cards)
    }

    private fun TestDevices.text(file: Path) = GzipSource(system.source(file)).buffer().use { it.readUtf8() }

    private suspend fun TestDevices.exported(
        collection: FlashdanceCollection,
        name: String,
    ): Path = (root / name).also { Archive(system, media).export(collection, it).value() }

    @Test
    fun anEmptyCollectionBecomesTheOneExported() =
        devicesTest {
            val first = device(1)
            val filled = fill(first)
            val file = exported(first, "a.flashdance")
            val second = device(2)
            val read = assertIs<ImportOutcome.Done<Contents>>(Archive(system, media).import(file, second))
            assertEquals(filled.decks.size, read.value.decks)
            assertTrue(read.value.cards > 0 && read.value.reviews >= 2)
            assertEquals(text(file), text(exported(second, "b.flashdance")))
            filled.cards.forEach { assertEquals(first.card(it).value(), second.card(it).value()) }
            // Once more changes nothing.
            Archive(system, media).import(file, second)
            assertEquals(text(file), text(exported(second, "c.flashdance")))
        }

    @Test
    fun aPartHoldsTheNotesAskedForAndNothingElse() =
        devicesTest {
            val first = device(1)
            val filled = fill(first)
            val outer = first.run(Command.CreateDeck("Outer")).value().deck!!
            val inner = first.run(Command.CreateDeck("Inner", outer)).value().deck!!

            suspend fun add(
                front: String,
                kind: NoteKind = NoteKind.BASIC,
            ) = first
                .run(Command.AddNote(NoteContent(inner, kind, front, "back")))
                .value()
                .cards
            val both = add("both ways", NoteKind.REVERSED)
            val gone = add("thought better of")
            first.run(Command.Answer(both[0], Grade.GOOD, 900)).value()
            first.run(Command.DeleteCards(gone)).value()
            first.run(Command.ChangeSettings(StudySettings(newPerDay = 7))).value()

            val file = root / "part.flashdance"
            Archive(system, media).export(first, file, only = setOf(both[0].note, gone[0].note)).value()
            val text = text(file)
            listOf("thought better of", "new_per_day").forEach { assertFalse(it in text, it) }
            assertEquals(
                Contents(decks = 2, cards = 2, reviews = 1),
                assertIs<ImportOutcome.Done<Contents>>(Archive(system, media).look(file)).value,
            )
            val second = device(2)
            assertIs<ImportOutcome.Done<Contents>>(Archive(system, media).import(file, second))
            both.forEach { assertEquals(first.card(it).value(), second.card(it).value()) }
            assertEquals(null, second.card(filled.cards[0]).value())
            // Where all of it is already, it changes nothing.
            val before = text(exported(first, "before.flashdance"))
            Archive(system, media).import(file, first)
            assertEquals(before, text(exported(first, "after.flashdance")))
        }

    private fun sound(n: Int) = "ID3 $n".encodeToByteArray()

    private suspend fun TestDevices.addWith(
        collection: FlashdanceCollection,
        deck: DeckId,
        n: Int,
    ): Media {
        val media = Media(MediaSide.FRONT, MediaType.MP3, media.put(sound(n)), sound(n).size)
        collection
            .run(
                Command.AddNote(NoteContent(deck, NoteKind.BASIC, "", "$n", media = listOf(media))),
            ).value()
        return media
    }

    @Test
    fun picturesAndSoundsAreInTheArchive() =
        devicesTest {
            val first = device(1)
            val deck = first.run(Command.CreateDeck("Sounds")).value().deck!!
            val (one, two, gone) = List(3) { addWith(first, deck, it) }
            system.delete(media.path(gone.id))
            val file = root / "media.flashdance"
            Archive(system, media).export(first, file).value()
            assertEquals(FileKind.ARCHIVE, Intake(files(1), clock).kind(file))
            val again = root / "again.flashdance"
            Archive(system, media).export(first, again).value()
            assertEquals(system.read(file) { readByteString() }, system.read(again) { readByteString() })

            val second = device(2)
            val there = files(2).media
            val archive = Archive(system, there)
            val contents =
                Contents(
                    decks = 1,
                    cards = 3,
                    media = 2,
                    mediaBytes =
                        one.bytes + two.bytes.toLong(),
                )
            assertEquals(contents, assertIs<ImportOutcome.Done<Contents>>(archive.look(file)).value)
            assertFalse(there.has(one))
            assertEquals(contents, assertIs<ImportOutcome.Done<Contents>>(archive.import(file, second)).value)
            assertEquals(listOf(true, true, false), listOf(one, two, gone).map(there::has))
            assertContentEquals(sound(1), there.read(two))
            // What is missing is still named, and comes with another archive or from another device.
            assertEquals(3, second.synced.look { media() }.size)
            media.put(sound(2))
            Archive(system, media).export(first, file).value()
            archive.import(file, second)
            assertTrue(there.has(gone))
            assertEquals(emptyList(), system.list(root).filter { ".part" in it.name })
        }

    @Test
    fun picturesAndSoundsCanStayBehind() =
        devicesTest {
            val first = device(1)
            val deck = first.run(Command.CreateDeck("Sounds")).value().deck!!
            val kept = addWith(first, deck, 1)
            val file = root / "words.flashdance"
            Archive(system, media).export(first, file, withMedia = false).value()
            val second = device(2)
            val read =
                assertIs<ImportOutcome.Done<Contents>>(Archive(system, files(2).media).import(file, second))
            assertEquals(Contents(decks = 1, cards = 1), read.value)
            // The note still says what belongs to it, so the file can come later.
            assertEquals(listOf(kept.id), second.synced.look { media() }.map { it.id })
        }

    @Test
    fun aZipFromAnywhereIsNotTrusted() =
        devicesTest {
            val first = device(1)
            val deck = first.run(Command.CreateDeck("Sounds")).value().deck!!
            val (one, two) = List(2) { addWith(first, deck, it) }
            val file = root / "media.flashdance"
            Archive(system, media).export(first, file).value()
            val rows = system.openZip(file).read("/${Archive.ROWS}".toPath()) { readByteArray() }
            system.write(file) {
                val zip = ZipWriter(this)
                zip.add(Archive.ROWS, rows)
                zip.add(Archive.FOLDER + one.id.value, "something else".encodeToByteArray())
                zip.add("../../evil", sound(1))
                zip.add(Archive.FOLDER + "../../evil", sound(1))
                zip.finish()
            }
            val second = device(2)
            val there = files(2).media
            assertIs<ImportOutcome.Done<Contents>>(Archive(system, there).import(file, second))
            assertFalse(there.has(one) || there.has(two))
            assertTrue(system.listRecursively(root).none { "evil" in it.name })
            system.write(file) { ZipWriter(this).finish() }
            assertEquals(ImportOutcome.Unreadable, Archive(system, there).import(file, second))
        }

    @Test
    fun aZipMayHaveMoreFilesThanFitItsOldFormat() =
        devicesTest {
            val file = root / "many.zip"
            val count = 70_000
            system.write(file) {
                val zip = ZipWriter(this)
                repeat(count) { zip.add("$it", "$it".encodeToByteArray()) }
                zip.finish()
            }
            val zip = system.openZip(file)
            assertEquals(count, zip.list("/".toPath()).size)
            assertEquals("69999", zip.read("/69999".toPath()) { readUtf8() })
        }

    /** Were this to differ between two platforms, so would what they export. */
    @Test
    fun everyPlatformWritesTheSame() =
        devicesTest {
            val first = device(1)
            fill(first)
            val text = text(exported(first, "a.flashdance"))
            assertEquals(
                "48d7f76bbbe1db982ba693cad7c1de67116889f52e9d7fae8880295d10bf1846",
                Buffer().writeUtf8(text).sha256().hex(),
            )
        }

    @Test
    fun theLaterVersionOfARowStays() =
        devicesTest {
            val first = device(1)
            val deck = first.run(Command.CreateDeck("Rivers")).value().deck!!
            val kept = NoteContent(deck, NoteKind.BASIC, "Vienna", "Danube")
            val note =
                first
                    .run(Command.AddNote(kept))
                    .value()
                    .cards
                    .single()
                    .note
            val gone =
                first
                    .run(Command.AddNote(kept.copy(front = "Paris", back = "Seine")))
                    .value()
                    .cards
            val old = exported(first, "old.flashdance")
            val second = device(2)
            Archive(system, media).import(old, second)
            val own = second.run(Command.CreateDeck("Lakes")).value().deck!!
            second.run(Command.AddNote(kept.copy(deck = own, front = "Geneva"))).value()
            second.run(Command.EditNote(note, kept.copy(back = "The Danube"))).value()
            second.run(Command.DeleteCards(gone)).value()

            Archive(system, media).import(old, second)
            assertEquals(
                "The Danube",
                second
                    .note(note)
                    .value()!!
                    .content.back,
            )
            assertEquals(null, second.note(gone.single().note).value())

            // And the other way round, the first learns all of it, though its own was there before.
            Archive(system, media).import(exported(second, "new.flashdance"), first)
            assertEquals(
                "The Danube",
                first
                    .note(note)
                    .value()!!
                    .content.back,
            )
            assertEquals(null, first.note(gone.single().note).value())
            assertEquals(text(exported(second, "2.flashdance")), text(exported(first, "1.flashdance")))
        }

    @Test
    fun aBadFileChangesNothing() =
        devicesTest {
            val first = device(1)
            fill(first)
            val file = exported(first, "a.flashdance")
            val whole = system.read(file) { readByteArray() }
            val second = device(2)
            second.run(Command.CreateDeck("Mine")).value()
            val before = text(exported(second, "before.flashdance"))

            suspend fun import(content: ByteArray): ImportOutcome<Contents> {
                system.write(root / "bad.flashdance") { write(content) }
                return Archive(system, media).import(root / "bad.flashdance", second)
            }
            assertEquals(ImportOutcome.Unreadable, import(whole.copyOf(whole.size / 2)))
            assertEquals(ImportOutcome.Unreadable, import(whole.copyOf(whole.size - 1)))
            assertEquals(ImportOutcome.Unreadable, import("no archive".encodeToByteArray()))
            assertEquals(ImportOutcome.Unreadable, import(ByteArray(0)))
            val newer = Buffer()
            GzipSink(newer).buffer().use { it.writeUtf8("{\"recto\":3}\n{\"what\":{}}\n") }
            assertEquals(ImportOutcome.Newer, import(newer.readByteArray()))
            assertEquals(ImportOutcome.Unreadable, Archive(system, media).look(root / "nothing"))
            assertEquals(before, text(exported(second, "after.flashdance")))
        }

    @Test
    fun aMergeThatStopsHalfwayChangesNothing() =
        devicesTest {
            val first = device(1)
            fill(first)
            val second = device(2)
            val before = text(exported(second, "before.flashdance"))
            assertFailsWith<CancellationException> {
                second.merge { take ->
                    first.reading { everything { take(it) } }.value()
                    throw CancellationException("the person thought better of it")
                }
            }
            assertEquals(before, text(exported(second, "after.flashdance")))
        }

    @Test
    fun theOtherDevicesAreToldOfWhatWasImported() =
        devicesTest {
            val first = device(1)
            fill(first)
            val file = exported(first, "a.flashdance")
            val second = device(2)
            second.synced.sync { turn(true) }
            val changes = second.changedHere.value
            Archive(system, media).import(file, second)
            assertNotEquals(changes, second.changedHere.value)
            val told = second.synced.sync { takeUnsent(1_000) }.toSet()
            val all = buildSet { second.synced.look { everything { addAll(it) } } }
            assertEquals(all, told)
        }

    @Test
    fun anExportThatFailsLeavesTheOldFile() =
        devicesTest {
            val first = device(1)
            fill(first)
            val file = exported(first, "a.flashdance")
            val before = system.read(file) { readByteString() }
            system.createDirectories(root / "folder.flashdance" / "in-use")
            assertIs<Outcome.Failure>(Archive(system, media).export(first, root / "folder.flashdance"))
            assertIs<Outcome.Failure>(Archive(system, media).export(first, root / "nowhere" / "a.flashdance"))
            assertEquals(before, system.read(file) { readByteString() })
            assertEquals(emptyList(), system.list(root).filter { it.name.endsWith(".part") })
        }
}
