package dev.flashdance.core

import dev.flashdance.core.sample.loadSample
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** A clock that stands still until it is moved. */
class TestClock(
    var time: Instant = Instant.parse("2026-12-21T12:00:00Z"),
    var zone: TimeZone = TimeZone.UTC,
) : Clock {
    override fun now() = time

    override fun zone() = zone

    fun forward(by: Duration) {
        time += by
    }
}

/** Ids in the order they are asked for. */
fun countingIds(from: Long = 1): () -> Uuid {
    var next = from
    return { Uuid.fromLongs(0, next++) }
}

/** The prototypes' collection in memory. */
class SampleCollection(
    val clock: TestClock = TestClock(),
    fuzz: Boolean = false,
) {
    val storage = MemoryStorage(device = 1)
    val editor = Editor(clock, countingIds()) { Sm2(it, fuzz) }
    lateinit var decks: Map<String, DeckId>
    lateinit var cards: List<CardId>
    val rows get() = storage.rows

    suspend fun load(): SampleCollection {
        val (decks, cards) = loadSample(at()) { run(it) }
        this.decks = decks
        this.cards = cards
        return this
    }

    fun settings() = StudySettings.fromRows(rows.settings.mapValues { it.value.value })

    fun at() = settings().days.moment(clock)

    suspend fun run(command: Command): Done = storage.run(editor, command)

    fun scope(key: String) = if (key == "all") StudyScope.All else StudyScope.One(decks.getValue(key))
}

fun MemoryRows.liveCards() = cards.values.filter { it.live }.sortedBy { it.id }

fun MemoryRows.tree() = DeckTree(decks.values, liveCards().map { it.deck }.toSet())

/** The cards that could be studied on [day], by deck, before any limit. */
fun MemoryRows.waiting(day: LocalDate): Map<DeckId, DeckCounts> =
    liveCards()
        .filter { !it.suspended && it.state.dueDate.let { due -> due == null || due <= day } }
        .groupBy { it.deck }
        .mapValues { (_, cards) ->
            fun count(phase: CardPhase) = cards.count { it.state.phase == phase }
            DeckCounts(count(CardPhase.NEW), count(CardPhase.LEARNING), count(CardPhase.REVIEW))
        }

fun MemoryRows.limits(
    settings: StudySettings,
    day: LocalDate,
): DailyLimits {
    val answered =
        reviews.values
            .filter { it.counts && it.day == day }
            .groupBy { cards.getValue(it.card).deck }
            .mapValues { (_, reviews) ->
                DeckCounts(
                    new = reviews.count { it.phaseBefore == CardPhase.NEW },
                    review = reviews.count { it.phaseBefore == CardPhase.REVIEW },
                )
            }
    return DailyLimits(tree(), settings, answered)
}

fun MemoryRows.queue(
    scope: StudyScope,
    settings: StudySettings,
    day: LocalDate,
): StudyQueue {
    val covered = tree().covered(scope)
    val cards = liveCards().filter { !it.suspended && it.deck in covered }

    fun of(phase: CardPhase) = cards.filter { it.state.phase == phase }

    fun List<Card>.queued() = map { QueuedCard(it.id, it.deck, it.state.dueAt) }
    return StudyQueue.of(
        of(CardPhase.LEARNING).queued(),
        of(CardPhase.REVIEW).filter { it.state.dueDate!! <= day }.sortedBy { it.state.dueDate }.queued(),
        of(CardPhase.NEW).sortedBy { it.position }.queued(),
        limits(settings, day),
    )
}
