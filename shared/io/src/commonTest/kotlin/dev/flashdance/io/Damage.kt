package dev.flashdance.io

import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.FlashdanceCollection
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.GzipSink
import okio.Path
import okio.buffer
import okio.use
import kotlin.random.Random
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Something is wrong with it, as after a bad download or on purpose. */
fun ByteArray.damaged(random: Random): ByteArray {
    if (isEmpty()) return this
    val at = random.nextInt(size)
    val end = minOf(size, at + 1 + random.nextInt(LONGEST_DAMAGE))
    return when (random.nextInt(6)) {
        0 -> copyOf(at)
        1 -> copyOfRange(0, at) + copyOfRange(end, size)
        2 -> copyOfRange(0, end) + copyOfRange(at, size)
        3 -> copyOf().also { random.nextBytes(it, at, end) }
        4 -> copyOf().also { it.fill(EXTREMES.random(random), at, minOf(size, at + 4)) }
        else ->
            copyOf().also { all ->
                repeat(1 + random.nextInt(8)) {
                    all[random.nextInt(size)] =
                        random.nextInt().toByte()
                }
            }
    }
}

private const val LONGEST_DAMAGE = 200
private val EXTREMES = listOf<Byte>(0, -1, 0x7f, -128)

/** What importing damaged files came to. */
data class Damaged(
    val taken: Int,
    val refused: Int,
)

/**
 * Imports [rounds] damaged files of every kind into one collection. Each has to end in an answer, soon, and
 * leave a collection that works.
 */
suspend fun TestDevices.importDamaged(
    seed: Long,
    rounds: Int,
): Map<FileKind, Damaged> {
    val collection = device(1)
    val anki = AnkiImport(system, root / "scratch", media, clock)
    val archive = Archive(system, media)
    val packages =
        Package.Layout.entries
            .map { full().write(system, root, it) }
            .map { bytes(it) }
    // A zip notices most damage by itself, so some of it is done to what is inside.
    val database = full().database(system, root, isSplit = true)
    val rows = archiveRows()
    val table =
        "Front,Back,Note\n\"Vienna, on the\nDanube\",\u5316\u5b66,\"a \"\"b\"\"\"\nParis;Seine\t\n"
            .repeat(
                20,
            ).encodeToByteArray()
    val deck = collection.run(Command.CreateDeck("Mine")).value().deck!!
    collection.run(Command.AddNote(NoteContent(deck, NoteKind.BASIC, "mine", "stays"))).value()
    return FileKind.entries.associateWith { kind ->
        var taken = 0
        repeat(rounds) { round ->
            val random = Random(seed * 1_000_003 + round * 31L + kind.ordinal)
            val file = root / "damaged"
            val content =
                when (kind) {
                    FileKind.ANKI ->
                        if (random.nextBoolean()) {
                            packages.random(random).damaged(random)
                        } else {
                            Package.zip(
                                listOf(
                                    "collection.anki21b" to Package.packed(database.damaged(random)),
                                ),
                            )
                        }
                    FileKind.ARCHIVE -> gzip(rows.damaged(random))
                    FileKind.TABLE -> table.damaged(random)
                }
            system.write(file) { write(content) }
            val outcome =
                try {
                    withTimeout(TIME_TO_ANSWER) {
                        when (kind) {
                            FileKind.ANKI -> anki.import(file, collection)
                            FileKind.ARCHIVE -> archive.import(file, collection)
                            FileKind.TABLE -> {
                                val plan = Table.parse(content).plan(collection, TableChoice(deck)).value()
                                plan.command?.let { collection.run(it).value() }
                                ImportOutcome.Done(Unit)
                            }
                        }
                    }
                } catch (e: Exception) {
                    throw AssertionError("$kind, seed $seed, round $round", e)
                }
            if (outcome is ImportOutcome.Done<*>) taken++
        }
        works(collection)
        Damaged(taken, rounds - taken)
    }
}

/** Everything in it can still be read, changed and written out. */
private suspend fun TestDevices.works(collection: FlashdanceCollection) {
    val rows = collection.browse(BrowseQuery()).value()
    val cards = rows.page(0, rows.size).value()
    val mine = cards.single { it.note.front == "mine" }
    collection.run(Command.Answer(mine.card.id, Grade.GOOD, 1_000)).value()
    collection.undo().value()
    val file = root / "after.flashdance"
    Archive(system, media).export(collection, file).value()
    val read = Archive(system, media).look(file)
    assertTrue(read is ImportOutcome.Done<Contents>, "$read")
}

private fun TestDevices.bytes(file: Path) = system.read(file) { readByteArray() }

private fun gzip(content: ByteArray): ByteArray {
    val out = Buffer()
    GzipSink(out).buffer().use { it.write(content) }
    return out.readByteArray()
}

/** The text of an archive with a card of every kind, a review and a deck in a deck. */
private suspend fun TestDevices.archiveRows(): ByteArray {
    val other = device(2)
    val outer = other.run(Command.CreateDeck("Outer")).value().deck!!
    val inner = other.run(Command.CreateDeck("Inner", outer)).value().deck!!
    NoteKind.entries.forEach { kind ->
        val front = if (kind == NoteKind.CLOZE) "the [[gap]] and [[another]]" else "front $kind"
        val back = if (kind == NoteKind.CLOZE) "" else "\u732b\n\"x\""
        val note = NoteContent(inner, kind, front, back, hint = "hint", tags = "a b")
        val (card) = other.run(Command.AddNote(note)).value().cards
        other.run(Command.Answer(card, Grade.GOOD, 900)).value()
    }
    val file = root / "whole.flashdance"
    Archive(system, media).export(other, file).value()
    return okio.GzipSource(system.source(file)).buffer().use { it.readByteArray() }
}

private fun full() =
    Package().apply {
        decks += mapOf(2L to "Languages::French", 3L to "Rivers")
        types += listOf(Package.REVERSED, Package.CLOZE)
        note(
            1_700_000_000_001,
            "aller<br><b>to</b>",
            "to go",
            tags = " verb ",
            cards = listOf(card(deck = 2)),
        )
        note(1_700_000_000_002, "un", "one", "y", type = 200, cards = listOf(card(0, 2), card(1, 2)))
        note(
            1_700_000_000_004,
            "The {{c2::Danube::river}} meets {{c1::Vienna}}",
            "Long",
            type = 300,
            cards = listOf(card(0, 3), card(1, 3, type = 2, due = 300, ivl = 20, factor = 2_500, reps = 3)),
        )
        note(1_700_000_000_005, "<img src=\"flag.png\">", "[sound:a.mp3]", cards = listOf(card(deck = 3)))
        media["flag.png"] = "\u0089PNG and so on".encodeToByteArray()
        media["a.mp3"] = "ID3 and so on".encodeToByteArray()
        reviews += "1700000000500, 17000000000041, 3, 20, 8, 2500, 4000, 1"
    }

private val TIME_TO_ANSWER = 20.seconds
