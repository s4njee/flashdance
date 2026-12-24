package dev.flashdance.data

import dev.flashdance.core.CardId
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Done
import dev.flashdance.core.MemoryRows
import dev.flashdance.core.Sm2
import dev.flashdance.core.Stamp
import dev.flashdance.core.StudyScope
import dev.flashdance.core.StudySettings
import dev.flashdance.core.TestClock
import dev.flashdance.core.countingIds
import dev.flashdance.core.sample.loadSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.FileSystem
import kotlin.random.Random

/** Files and database of the platform the tests run on. */
expect fun testPlatform(): DataPlatform

/** A folder of its own for each test, removed afterwards. */
class TestFiles(
    val clock: TestClock = TestClock(),
    fuzz: Boolean = false,
) {
    val platform = testPlatform()
    val folder =
        DataFolder(FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "flashdance-test-${Random.nextLong().toULong()}")
    private var devices = 0L
    private val ids = countingIds()
    private val open = mutableListOf<FlashdanceCollection>()
    val files = CollectionFiles(platform, folder, clock, ids, { ++devices }) { Sm2(it, fuzz) }

    suspend fun open(): FlashdanceCollection = files.open().value().also { open += it }

    /** What a new process would do: another opening of the same files. */
    suspend fun close() {
        open.forEach { it.close() }
        open.clear()
    }

    suspend fun clean() {
        close()
        platform.files.deleteRecursively(folder.root)
    }

    fun at() = StudySettings().days.moment(clock)
}

/** In real time: the database works on threads of its own. */
fun storageTest(
    fuzz: Boolean = false,
    block: suspend TestFiles.() -> Unit,
) = runTest {
    onRealThreads {
        val files = TestFiles(fuzz = fuzz)
        try {
            files.block()
        } finally {
            files.clean()
        }
    }
}

@Suppress("UnusedReceiverParameter")
private suspend fun TestScope.onRealThreads(block: suspend () -> Unit) =
    withContext(Dispatchers.Default) { block() }

fun <T> Outcome<T>.value(): T = (this as? Outcome.Success ?: error("Not a success: $this")).value

/** The prototypes' cards in a database. */
class Sample(
    val collection: FlashdanceCollection,
    val decks: Map<String, DeckId>,
    val cards: List<CardId>,
) {
    suspend fun run(command: Command): Done = collection.run(command).value()

    fun scope(key: String) = if (key == "all") StudyScope.All else StudyScope.One(decks.getValue(key))
}

suspend fun TestFiles.sample(): Sample {
    val collection = open()
    val (decks, cards) = loadSample(at()) { collection.run(it).value() }
    return Sample(collection, decks, cards)
}

/** Everything in the database, as the in-memory store holds it. */
internal suspend fun FlashdanceDatabase.everything(): MemoryRows {
    val state = rows().syncState().associate { it.key to it.value }
    return MemoryRows(
        decks = rows().decks().map { it.deck() }.associateBy { it.id },
        notes = queries().allNotes().map { it.note() }.associateBy { it.id },
        cards = queries().allCards().map { it.card() }.associateBy { it.id },
        reviews = queries().allReviews().map { it.review() }.associateBy { it.id },
        days =
            queries()
                .reviewDays(0)
                .associate { dayOf(it.day) to it.reviews },
        settings = rows().settings().map { it.setting() }.associateBy { it.key },
        clock = Stamp(state[SyncStateRow.CLOCK] ?: 0, state.getValue(SyncStateRow.DEVICE)),
    )
}
