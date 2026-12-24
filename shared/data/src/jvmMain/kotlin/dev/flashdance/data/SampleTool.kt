package dev.flashdance.data

import androidx.room3.executeSQL
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import dev.flashdance.core.Card
import dev.flashdance.core.CardId
import dev.flashdance.core.CardPhase
import dev.flashdance.core.CardState
import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Grade
import dev.flashdance.core.Note
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteId
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Review
import dev.flashdance.core.ReviewId
import dev.flashdance.core.SearchText
import dev.flashdance.core.Sm2
import dev.flashdance.core.Stamp
import dev.flashdance.core.StudyMoment
import dev.flashdance.core.StudySettings
import dev.flashdance.core.sample.loadSample
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import java.io.File
import kotlin.random.Random
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

private const val USAGE =
    "Usage: SampleTool <file.db> [--cards N]\n" +
        "Writes the prototypes' 6 decks and 27 cards, or N made-up cards with a year of reviews."

/** Writes a collection to look at or to measure with. It never touches a file that exists. */
fun main(args: Array<String>) {
    val file = args.firstOrNull()?.let(::File)?.absoluteFile
    val count = if (args.size == 3 && args[1] == "--cards") args[2].toIntOrNull() else null
    if (file == null || (args.size > 1 && (count == null || count < 1))) {
        System.err.println(USAGE)
        exitProcess(2)
    }
    if (file.exists()) {
        System.err.println("$file exists; remove it or choose another name.")
        exitProcess(1)
    }
    file.parentFile.mkdirs()
    runBlocking {
        val database = writeSample(file, count)
        println(
            "$file: ${database.queries().cardCount()} cards, ${database.queries().reviewCount()} reviews, " +
                "${file.length() / 1024} KB",
        )
        database.close()
    }
}

private suspend fun writeSample(
    file: File,
    count: Int?,
): FlashdanceDatabase {
    val clock = Clock.System
    val at = StudySettings().days.moment(clock)
    val database =
        DataPlatform
            .desktop()
            .database(with(okio.Path) { file.path.toPath() })
            .finish()
    database.rows().put(MetaRow(MetaRow.COLLECTION_ID, Uuid.generateV7().toString()))
    database.rows().put(MetaRow(MetaRow.CREATED_AT, clock.now().toString()))
    database.rows().put(SyncStateRow(SyncStateRow.DEVICE, Random.nextLong(1, Long.MAX_VALUE)))
    val collection = FlashdanceCollection(database, clock)

    suspend fun run(command: Command) =
        checkNotNull(collection.run(command).getOrNull()) { "$command failed" }
    if (count == null) {
        loadSample(at, ::run)
    } else {
        val decks = ArrayList<DeckId>()
        repeat(DECKS) { index ->
            val parent = if (index % FAMILY == 0) null else decks[index - index % FAMILY]
            decks += run(Command.CreateDeck("Deck ${index + 1}", parent)).deck!!
        }
        database.addMadeUpCards(count, decks, at)
    }
    // One file to copy to a phone: no write-ahead log left beside it.
    database.useWriterConnection { it.executeSQL("PRAGMA wal_checkpoint(TRUNCATE)") }
    return database
}

private val words =
    (
        "heart muscle nerve vessel atom river mountain capital language memory light sound forest promise " +
            "weather library station bridge winter summer 図書館 約束 天気 森 海 語 急ぐ 懐かしい 新聞 電車 学校 友達"
    ).split(" ")

private const val DECKS = 40
private const val FAMILY = 4
private const val CHUNK = 2_000
private const val YEAR = 365
private const val DEVICE = 1L
private const val TEN = 10
private const val HUNDRED = 100

/**
 * The same cards every time for the same [count] and day, apart from their ids. Written directly and
 * not as commands, which would take many minutes.
 */
private suspend fun FlashdanceDatabase.addMadeUpCards(
    count: Int,
    decks: List<DeckId>,
    at: StudyMoment,
) {
    val random = Random(count)
    val scheduler = Sm2(StudySettings())
    val yearAgo = Stamp.at(at.now - YEAR.days, DEVICE)
    val perDay = HashMap<LocalDate, Int>()

    fun phrase(length: Int) = List(length) { words.random(random) }.joinToString(" ")
    (0 until count).chunked(CHUNK).forEach { chunk ->
        val notes =
            chunk.map {
                val content =
                    NoteContent(
                        decks.random(random),
                        NoteKind.BASIC,
                        phrase(6) + " $it",
                        phrase(3),
                        phrase(4),
                        "made-up",
                    )
                Note(NoteId(Uuid.generateV7()), content, false, yearAgo)
            }
        val reviews = mutableListOf<Review>()
        val cards =
            notes.map { note ->
                val id = CardId(note.id, 0)
                var state = CardState.NEW
                // One card in ten is new; the others were first seen some day in the last year.
                var ago = if (random.nextInt(TEN) == 0) 0 else random.nextInt(1, YEAR)
                while (ago > 0) {
                    val then = at.now - ago.days + random.nextInt(60_000).milliseconds
                    val day = at.day.minus(ago, DateTimeUnit.DAY)
                    val learnt = state.phase == CardPhase.REVIEW
                    val grade = if (!learnt || random.nextInt(TEN) > 0) Grade.GOOD else Grade.AGAIN
                    val after = scheduler.next(state, grade, StudyMoment(then, day, then), id.seed)
                    val stamp = Stamp.at(then, DEVICE)
                    reviews +=
                        Review(
                            id = ReviewId(Uuid.generateV7()),
                            card = id,
                            grade = grade,
                            phaseBefore = state.phase,
                            intervalBefore = state.intervalDays,
                            after = after,
                            tookMs = random.nextInt(1_000, 20_000),
                            day = day,
                            undone = false,
                            answered = stamp,
                            changed = stamp,
                        )
                    perDay[day] = (perDay[day] ?: 0) + 1
                    state = after
                    ago -= if (after.phase == CardPhase.REVIEW) after.intervalDays else 1
                }
                Card(
                    id = id,
                    deck = note.content.deck,
                    state = state,
                    suspended = random.nextInt(HUNDRED) == 0,
                    live = true,
                    sortText = SearchText.sortText(note.content, 0),
                    flagsChanged = yearAgo,
                )
            }
        useWriterConnection { writer ->
            writer.immediateTransaction {
                rows().addNotes(notes.map { it.row() })
                rows().addCards(cards.map { it.row() })
                rows().addReviews(reviews.map { it.row() })
            }
        }
    }
    rows().putDays(perDay.map { (day, reviews) -> ReviewDayRow(day.code, reviews) })
}
