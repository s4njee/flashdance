package dev.flashdance.spike.database

import dev.flashdance.core.CardStatus
import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.StudyScope
import dev.flashdance.data.Backup
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.BrowseSort
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.StudySession
import kotlinx.coroutines.flow.first
import kotlin.random.Random
import kotlin.time.measureTimedValue

private fun <T> Outcome<T>.value(): T = (this as? Outcome.Success ?: error("$this")).value

suspend fun CollectionFiles.collection(): FlashdanceCollection = open().value()

/** Compiled into both the desktop and the Android harness, so the numbers are of the same code. */
suspend fun bench(
    files: CollectionFiles,
    report: (String) -> Unit,
) {
    suspend fun <T> time(
        what: String,
        runs: Int = 7,
        block: suspend () -> T,
    ): T {
        var result: T? = null
        val ms =
            List(runs) {
                val timed = measureTimedValue { block() }
                result = timed.value
                timed.duration.inWholeMicroseconds / 1000.0
            }
        val line = "%-34s first %7.1f  median %7.1f  worst %7.1f ms"
        report(line.format(what, ms.first(), ms.sorted()[runs / 2], ms.max()))
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    val opened = measureTimedValue { files.collection().let { it to it.decks().first() } }
    val (collection, decks) = opened.value
    report(
        "open and first decks ${opened.duration.inWholeMilliseconds} ms; ${decks.cards} cards, ${decks.total}",
    )
    time("decks") { collection.decks().first() }
    time("statistics") { collection.statistics(14).first() }
    time("heatmap, 36 weeks") { collection.heatmap(36).first() }
    BrowseSort.entries.forEach { sort ->
        time("browse by ${sort.name.lowercase()}, first page") {
            collection.browse(BrowseQuery(sort = sort)).value().also { it.page(0, 100).value() }
        }
    }
    time("browse by front, reviews only") {
        collection.browse(BrowseQuery(status = CardStatus.REVIEW, sort = BrowseSort.FRONT)).value()
    }
    val all = collection.browse(BrowseQuery()).value()
    time("a page anywhere") { all.page(Random.nextInt(all.size), 100).value() }

    suspend fun search(
        what: String,
        text: String,
        status: CardStatus? = null,
    ) {
        val found =
            time("search, $what") {
                collection.browse(BrowseQuery(text, status)).value().also { it.page(0, 100).value() }
            }
        report("  ${found.size} found")
    }
    search("a common word", "heart")
    search("nothing", "99 made-up-nothing")
    search("two Japanese characters", "友達")
    search("nothing, new cards only", "99 made-up-nothing", CardStatus.NEW)
    time("duplicate check") { collection.duplicateOf("heart muscle nerve").value() }

    val session = StudySession(collection, StudyScope.All, Clock.System.now())
    time("make a session of all decks") { session.refresh().value() }
    time("answer, to the next card", 100) { session.answer(Grade.GOOD, 1_000).value() }
    time("undo an answer", 9) { session.undo().value() }
    val deck =
        decks.decks
            .first { it.parent != null }
            .deck.id
    time("add a note", 9) {
        collection
            .run(
                Command.AddNote(NoteContent(deck, NoteKind.BASIC, "front ${Random.nextInt()}", "back")),
            ).value()
    }
    val size = decks.decks.first { it.deck.id == deck }.cards
    time("delete a deck of $size", 1) { collection.run(Command.DeleteDeck(deck)).value() }
    time("bring it back", 1) { collection.undo().value() }
    time("back up", 1) { files.backUp(Backup.Reason.ASKED_FOR).value() }
    collection.close()
}

/** Answers cards as fast as it can, until it is killed. */
suspend fun answerForever(
    files: CollectionFiles,
    report: (Int) -> Unit,
) {
    val collection = files.collection()
    val cards =
        collection
            .browse(BrowseQuery())
            .value()
            .page(0, 100)
            .value()
            .map { it.card.id }
    var answers = collection.decks().first().reviewedToday
    while (true) {
        collection.run(Command.Answer(cards.random(), Grade.entries.random(), 1)).value()
        report(++answers)
    }
}

/** The answers of today that are in the file. That opening and copying work shows that it is sound. */
suspend fun check(files: CollectionFiles): Int {
    val collection = files.collection()
    val answers = collection.decks().first().reviewedToday
    // A backup reads the whole file and checks it.
    files.backUp(Backup.Reason.ASKED_FOR).value()
    collection.close()
    return answers
}
