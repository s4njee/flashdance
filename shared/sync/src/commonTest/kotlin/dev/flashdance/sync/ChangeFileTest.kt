package dev.flashdance.sync

import dev.flashdance.core.Change
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.SampleCollection
import dev.flashdance.core.randomCommand
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.GzipSink
import okio.buffer
import okio.use
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChangeFileTest {
    private fun packed(text: String): ByteArray {
        val file = Buffer()
        GzipSink(file).buffer().use { it.writeUtf8(text) }
        return file.readByteArray()
    }

    @Test
    fun everythingComesBackAsItWas() =
        runTest {
            val sample = SampleCollection(fuzz = true).load()
            val random = Random(1)
            repeat(200) { sample.run(sample.rows.randomCommand(random)) }
            val changes = sample.rows.changes()
            assertEquals(changes, ChangeFile.read(ChangeFile.of(changes.toList())).toSet())
            assertEquals(emptyList(), ChangeFile.read(ChangeFile.of(emptyList())))
        }

    /** Files that are already in people's storage. What this reads must never change. */
    @Test
    fun theFormatStaysReadable() =
        runTest {
            val id = "0".repeat(31)
            val lines =
                """
                {"recto":1}
                {"deck":{"id":"${id}1","name":"Rust","position":2,"new":5,"at":11,"by":7}}
                {"note":{"id":"${id}2","deck":"${id}1","kind":2,"front":"[[a]]","tags":"t","at":12,"by":7}}
                {"flags":{"note":"${id}2","suspended":true,"at":13,"by":7}}
                {"review":{"id":"${id}3","note":"${id}2","grade":2,"after":{"phase":2,"interval":4,"date":20808,"reps":1},"took":900,"day":20804,"undone":true,"at":14,"by":7,"changedAt":15,"changedBy":8}}
                {"setting":{"key":"new_per_day","value":"9","at":16,"by":7}}
                """.trimIndent() + "\n"
            val changes = ChangeFile.read(packed(lines))
            assertEquals(
                "[OfDeck(deck=Deck(id=DeckId(value=00000000-0000-0000-0000-000000000001), parent=null, " +
                    "name=Rust, position=2, options=DeckOptions(newPerDay=5, reviewsPerDay=null), " +
                    "deleted=false, changed=Stamp(time=11, device=7))), " +
                    "OfNote(note=Note(id=NoteId(value=00000000-0000-0000-0000-000000000002), " +
                    "content=NoteContent(deck=DeckId(value=00000000-0000-0000-0000-000000000001), " +
                    "kind=CLOZE, front=[[a]], back=, hint=, tags=t, media=[]), deleted=false, " +
                    "changed=Stamp(time=12, device=7))), " +
                    "OfFlags(card=CardId(note=NoteId(value=00000000-0000-0000-0000-000000000002), ord=0), " +
                    "suspended=true, removed=false, position=0, stamp=Stamp(time=13, device=7)), " +
                    "OfReview(review=Review(id=ReviewId(value=00000000-0000-0000-0000-000000000003), " +
                    "card=CardId(note=NoteId(value=00000000-0000-0000-0000-000000000002), ord=0), " +
                    "grade=GOOD, phaseBefore=NEW, intervalBefore=0, after=CardState(phase=REVIEW, step=0, " +
                    "intervalDays=4, dueDate=2026-12-21, dueAt=null, ease=2500, lapses=0, reps=1), " +
                    "tookMs=900, day=2026-12-17, undone=true, answered=Stamp(time=14, device=7), " +
                    "changed=Stamp(time=15, device=8))), " +
                    "OfSetting(setting=Setting(key=new_per_day, value=9, changed=Stamp(time=16, device=7)))]",
                changes.toString(),
            )
            // And it is written the same way, apart from what is left out.
            val text = okio.GzipSource(Buffer().write(ChangeFile.of(changes))).buffer().readUtf8()
            assertEquals(lines.replaceFirst("1", "2"), text)
        }

    /** Format 2 has the pictures and sounds of notes. */
    @Test
    fun theFormatWithMediaStaysReadable() =
        runTest {
            val id = "0".repeat(31)
            val file = "0123456789abcdef".repeat(4)
            val lines =
                """
                {"recto":2}
                {"note":{"id":"${id}2","deck":"${id}1","front":"a","back":"b","media":[{"type":0,"id":"$file","bytes":9},{"side":1,"type":4,"id":"$file","bytes":9}],"at":12,"by":7}}
                """.trimIndent() + "\n"
            val changes = ChangeFile.read(packed(lines))
            assertEquals(
                listOf(
                    Media(MediaSide.FRONT, MediaType.JPEG, MediaId(file), 9),
                    Media(MediaSide.BACK, MediaType.MP3, MediaId(file), 9),
                ),
                (changes.single() as Change.OfNote).note.content.media,
            )
            val text = okio.GzipSource(Buffer().write(ChangeFile.of(changes))).buffer().readUtf8()
            assertEquals(lines, text)
            // A name that is no hash could be a path.
            assertFailsWith<DamagedFile> { ChangeFile.read(packed(lines.replaceFirst(file, "../../x"))) }
        }

    @Test
    fun whatIsNotAFileOfChangesIsDamaged() =
        runTest {
            val whole =
                ChangeFile.of(
                    SampleCollection()
                        .load()
                        .rows
                        .changes()
                        .toList(),
                )
            val broken =
                listOf(
                    ByteArray(0),
                    "<html>".encodeToByteArray(),
                    whole.copyOf(whole.size / 2),
                    whole.copyOf(whole.size - 1),
                    packed("no header\n"),
                    packed("{\"recto\":1}\n{\"unknown\":{}}\n"),
                    packed("{\"recto\":1}\n{\"setting\":{\"key\":\"k\"}}\n"),
                )
            broken.forEachIndexed { n, file ->
                assertFailsWith<DamagedFile>("$n") { ChangeFile.read(file) }
            }
            assertFailsWith<NewerFormat> { ChangeFile.read(packed("{\"recto\":3}\n{\"unknown\":{}}\n")) }
        }

    @Test
    fun namesAreReadAsTheyAreWritten() {
        val names = Names("c")
        val batch = Batch(77, 12)
        assertEquals("recto/c/changes/77/00000012.rcz", names.batch(batch))
        assertEquals(batch, names.batch(names.batch(batch)))
        assertEquals(batch, names.device(names.device(77, 12)))
        assertEquals("c", Names.collection(names.format))
        val foreign =
            listOf("recto/c/changes/x/1.rcz", "recto/c/changes/77/", "recto/c/changes/77/1.rcz.part")
        foreign.forEach { assertEquals(null, names.batch(it), it) }
    }

    @Test
    fun appliedBatchesAreCountedOneByOne() {
        val some = Applied() + Batch(1, 1) + Batch(1, 3) + Batch(2, 1)
        assertEquals(listOf(true, false, true), (1..3).map { Batch(1, it) in some })
        assertEquals(2, some.next(1))
        val all = some + Batch(1, 2)
        assertEquals(4, all.next(1))
        assertEquals(listOf(Batch(1, 2)), all - some)
        assertEquals(emptyList(), some - all)
        assertEquals(all, json.decodeFromString<Applied>(json.encodeToString(all)))
    }
}
