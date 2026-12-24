package dev.flashdance.core

import dev.flashdance.core.sample.sampleCards
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class StudyQueueTest {
    private val settings = StudySettings()

    @Test
    fun deckRowsAreThePrototypes() =
        runTest {
            val sample = SampleCollection().load()
            val rows = sample.rows
            val waiting = rows.waiting(sample.at().day)
            val limits = rows.limits(settings, sample.at().day)
            val counts = limits.counts(waiting)
            val tree = rows.tree()
            assertEquals(
                Prototype.decks,
                tree.ordered.map { deck ->
                    val c = counts.getValue(deck.id)
                    val all = rows.liveCards().count { it.deck in tree.family(deck.id) }
                    "${deck.name}|${c.new}|${c.learning}|${c.review}|$all|${Wording.deckDue(c)}"
                },
            )
            assertEquals(15, limits.total(waiting).total)
        }

    @Test
    fun sessionsAreThePrototypes() =
        runTest {
            val sample = SampleCollection().load()
            val today = sample.at().day
            Prototype.sessions.forEach { (key, expected) ->
                val (words, order) = expected
                val scope = sample.scope(key)
                val queue = sample.rows.queue(scope, settings, today)
                val ids = (queue.learning + queue.reviews + queue.new).map { it.id }
                assertEquals(order.map { sample.cards[it] }, ids, key)
                val name =
                    (scope as? StudyScope.One)?.let { sample.rows.decks[it.deck]!!.name } ?: Wording.ALL_DECKS
                val covered = sample.rows.tree().covered(scope)
                val next =
                    sample.rows
                        .liveCards()
                        .filter { it.deck in covered }
                        .mapNotNull { it.state.dueDate }
                        .filter { it > today }
                        .minOrNull()
                assertEquals(
                    words,
                    listOf(
                        Wording.doneTitle(name),
                        Wording.doneText(next, today),
                        Wording.sessionStatus(queue.counts),
                    ),
                )
            }
        }

    /** Studies everything there is, moving the clock when there is nothing to do but wait. */
    private suspend fun SampleCollection.studyToTheEnd(grade: (card: Int, answer: Int) -> Grade): StudyQueue {
        var queue = rows.queue(StudyScope.All, settings, at().day)
        val answers = HashMap<CardId, Int>()
        var progress = 0
        repeat(500) {
            when (val turn = queue.next(clock.now(), settings.learnAhead)) {
                is Turn.Show -> {
                    val nth = (answers[turn.card] ?: 0) + 1
                    answers[turn.card] = nth
                    val done = run(Command.Answer(turn.card, grade(cards.indexOf(turn.card) + 1, nth), 3_000))
                    queue = queue.answered(turn.card, done.review!!.after, at().dayEnds)
                    clock.forward(1.minutes)
                    assertTrue(queue.progress >= progress)
                    progress = queue.progress
                }
                is Turn.Wait -> clock.time = turn.until
                Turn.Done -> return queue
            }
        }
        error("no end")
    }

    private fun SampleCollection.ends(): List<String> {
        val today = at().day.toEpochDays()
        return cards.map {
            with(rows.cards.getValue(it).state) {
                "${phase.name.lowercase()} $intervalDays ${dueDate!!.toEpochDays() - today} $ease $lapses"
            }
        }
    }

    @Test
    fun studyingToTheEndGivesThePrototypesIntervals() =
        runTest {
            val good = SampleCollection().load()
            val end = good.studyToTheEnd { _, _ -> Grade.GOOD }
            assertEquals(Prototype.allGood, good.ends())
            assertEquals(15, end.done)
            assertEquals(100, end.progress)

            val mixed = SampleCollection().load()
            mixed.studyToTheEnd { card, nth ->
                if (nth > 4) Grade.GOOD else Grade.entries[(card * 7 + nth * 3) % 4]
            }
            assertEquals(Prototype.mixed, mixed.ends())
            // Made again from the rows, there is nothing left either.
            assertEquals(0, mixed.rows.queue(StudyScope.All, settings, mixed.at().day).left)
        }

    private fun card(n: Int) = CardId(NoteId(countingIds(n.toLong())()), 0)

    private val deck = DeckId(countingIds(900)())

    @Test
    fun learningCardsComeBackWhenDueOrALittleEarly() {
        val now = TestClock().now()
        val dayEnds = now + (16 * 60).minutes

        fun learning(minutes: Int) =
            CardState.NEW.copy(phase = CardPhase.LEARNING, dueAt = now + minutes.minutes)
        var queue =
            StudyQueue(emptyList(), listOf(QueuedCard(card(1), deck)), listOf(QueuedCard(card(2), deck)))
        queue = queue.answered(card(1), learning(10), dayEnds)
        assertEquals(DeckCounts(new = 1, learning = 1), queue.counts)
        assertEquals(0, queue.progress)
        // Not due yet, so the new card goes first; due, it goes before the new card.
        assertEquals(Turn.Show(card(2)), queue.next(now, 20.minutes))
        assertEquals(Turn.Show(card(1)), queue.next(now + 10.minutes, 20.minutes))
        assertEquals(Turn.Show(card(2)), queue.copy(pinned = card(2)).next(now + 10.minutes, 20.minutes))

        val alone = queue.without(card(2))
        assertEquals(Turn.Show(card(1)), alone.next(now, 20.minutes))
        assertEquals(Turn.Wait(now + 5.minutes), alone.next(now, 5.minutes))
        assertEquals(Turn.Done, alone.without(card(1)).next(now, 20.minutes))

        // A step that ends after the study day does not hold the session open.
        val tomorrow = queue.answered(card(1), learning(24 * 60), dayEnds)
        assertEquals(DeckCounts(new = 1), tomorrow.counts)
        assertEquals(50, tomorrow.progress)
    }

    @Test
    fun theLongestOverdueComesFirst() =
        runTest {
            val sample = SampleCollection().load()
            // Card 20 falls due tomorrow and card 5 in three days.
            val today = sample.at().day.plus(3, DateTimeUnit.DAY)
            val queue = sample.rows.queue(StudyScope.All, settings, today)
            assertEquals(sampleCards.count { it.state == "review" && it.due <= 3 }, queue.reviews.size)
            val due =
                queue.reviews.map {
                    sample.rows.cards[it.id]!!
                        .state.dueDate!!
                }
            assertEquals(due.sorted(), due)
        }

    @Test
    fun limitsFollowDeckThenParentThenCollection() =
        runTest {
            val sample = SampleCollection().load()
            val today = sample.at().day

            suspend fun new(vararg options: Pair<String, DeckOptions>): List<Int> {
                val undo =
                    options.map { (key, o) ->
                        sample.run(Command.SetDeckOptions(sample.decks[key]!!, o)).undo!!
                    }
                val limits = sample.rows.limits(settings.copy(newPerDay = 1), today)
                val counts = limits.counts(sample.rows.waiting(today))
                undo.forEach { sample.run(it) }
                return listOf("ja", "jv", "jk", "rs").map { counts.getValue(sample.decks.getValue(it)).new }
            }
            // Vocabulary has one new card, Kanji two, Rust one.
            assertEquals(listOf(2, 1, 1, 1), new())
            assertEquals(listOf(3, 1, 2, 1), new("jk" to DeckOptions(newPerDay = 5)))
            assertEquals(listOf(2, 1, 2, 1), new("ja" to DeckOptions(newPerDay = 2)))
            assertEquals(listOf(1, 1, 0, 1), new("ja" to DeckOptions(newPerDay = 1), "jk" to DeckOptions(0)))
        }

    @Test
    fun todaysAnswersUseUpTheLimitAndUndoGivesItBack() =
        runTest {
            val sample = SampleCollection().load()
            val two = settings.copy(reviewsPerDay = 2)
            val world = sample.scope("wc")

            fun left() =
                sample.rows
                    .queue(world, two, sample.at().day)
                    .reviews.size
            assertEquals(2, left())
            val done = sample.run(Command.Answer(sample.cards[21], Grade.GOOD, 1_000))
            assertEquals(1, left())
            sample.run(done.undo!!)
            assertEquals(2, left())
            // The same card twice is one new card: the second answer is to a learning card.
            sample.run(Command.Answer(sample.cards[5], Grade.AGAIN, 1_000))
            sample.run(Command.Answer(sample.cards[5], Grade.AGAIN, 1_000))
            val vocabulary = sample.rows.limits(settings, sample.at().day).left(sample.decks.getValue("jv"))
            assertEquals(19, vocabulary.new)
        }

    @Test
    fun whatIsCountedIsWhatIsQueued() {
        val random = Random(4)
        repeat(2_000) {
            val ids = List(6) { DeckId(countingIds(100L + it)()) }
            val decks =
                ids.mapIndexed { index, id ->
                    fun limit() = if (random.nextInt(3) == 0) random.nextInt(6) else null
                    val parent = ids[index % 2].takeIf { index > 1 && random.nextBoolean() }
                    Deck(id, parent, "$index", index, DeckOptions(limit(), limit()), false, Stamp(1, 1))
                }
            val tree = DeckTree(decks, emptySet())
            val answered = ids.associateWith { DeckCounts(random.nextInt(3), 0, random.nextInt(3)) }
            val limits = DailyLimits(tree, settings.copy(newPerDay = 3, reviewsPerDay = 4), answered)
            val cards = List(40) { QueuedCard(card(it), ids.random(random)) }
            val waiting = cards.groupBy { it.deck }.mapValues { DeckCounts(new = it.value.size) }
            val counts = limits.counts(waiting)
            (tree.ordered.map { StudyScope.One(it.id) } + StudyScope.All).forEach { scope ->
                val covered = tree.covered(scope)
                val queued = limits.allowed(cards.filter { it.deck in covered }, new = true) { it.deck }
                val counted =
                    if (scope is StudyScope.One) {
                        counts.getValue(
                            scope.deck,
                        )
                    } else {
                        limits.total(waiting)
                    }
                assertEquals(counted.new, queued.size)
            }
        }
    }
}
