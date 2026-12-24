package dev.flashdance.data

import dev.flashdance.core.CardId
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Command
import dev.flashdance.core.DeckOptions
import dev.flashdance.core.Grade
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteId
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Prototype
import dev.flashdance.core.Statistics
import dev.flashdance.core.StudyScope
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import dev.flashdance.core.countingIds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ViewsTest {
    @Test
    fun decksAreThePrototypes() =
        storageTest {
            val sample = sample()
            val decks = sample.collection.decks().first()
            assertEquals(
                Prototype.decks,
                decks.decks.map {
                    with(
                        it.counts,
                    ) { "${it.deck.name}|$new|$learning|$review|${it.cards}|${Wording.deckDue(this)}" }
                },
            )
            assertEquals(listOf(15, 27, 0), listOf(decks.total.total, decks.cards, decks.reviewedToday))

            sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1_000))
            sample.run(Command.SetDeckOptions(sample.decks.getValue("rs"), DeckOptions(reviewsPerDay = 1)))
            val after = sample.collection.decks().first()
            assertEquals(listOf(13, 1), listOf(after.total.total, after.reviewedToday))
        }

    @Test
    fun statisticsAreThePrototypes() =
        storageTest {
            val sample = sample()
            val figures = sample.collection.statistics(14).first()
            assertEquals(Prototype.forecast, figures.forecast.map { it.reviews })
            assertEquals(
                Prototype.hardest,
                figures.hardest.map { "${it.label}|${it.lapses}|${Wording.ease(it.ease)}" },
            )
            assertEquals(
                listOf<Any?>(15, 0, 10, "240%"),
                listOf(
                    figures.toStudy,
                    figures.reviewedToday,
                    figures.mature,
                    Wording.averageEase(figures.averageEase),
                ),
            )
            assertEquals(listOf(2, 5, 20, 0), CardStatus.entries.map { figures.byStatus.getValue(it) })
        }

    /** Checked against the cards themselves, deck by deck. */
    @Test
    fun statisticsOfOneDeckAreOfItsCards() =
        storageTest {
            val sample = sample()
            sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1_000))
            val listed =
                sample.collection
                    .decks()
                    .first()
                    .decks
            val rows =
                sample.collection.database
                    .queries()
                    .allCards()
                    .filter { it.live }
            val all = sample.collection.statistics(14).first()
            val shown =
                listed.associateWith {
                    sample.collection
                        .statistics(
                            14,
                            StudyScope.One(it.deck.id),
                        ).first()
                }
            shown.forEach { (deck, figures) ->
                val family =
                    listed
                        .filter {
                            it.deck.id == deck.deck.id || it.parent == deck.deck.id
                        }.map { it.deck.id.value }
                val cards = rows.filter { it.deckId in family }
                val reviews = cards.filter { it.status == CardStatus.REVIEW.code }
                assertEquals(deck.counts.total, figures.toStudy)
                assertEquals(cards.size, figures.byStatus.values.sum())
                assertEquals(reviews.size, figures.byStatus[CardStatus.REVIEW])
                assertEquals(
                    reviews.count { it.schedule.intervalDays >= Statistics.MATURE_DAYS },
                    figures.mature,
                )
                assertEquals(
                    Statistics.averageEase(reviews.sumOf { it.schedule.ease.toLong() }, reviews.size),
                    figures.averageEase,
                )
                assertEquals(
                    reviews.map { it.schedule.ease }.sorted().take(Statistics.HARDEST),
                    figures.hardest.map { it.ease },
                )
                val last =
                    figures.forecast
                        .last()
                        .day.code
                assertEquals(
                    reviews.count { it.schedule.dueDate!! <= last },
                    figures.forecast.sumOf { it.reviews },
                )
            }
            // The top-level decks together are the whole collection.
            val tops = shown.filterKeys { it.parent == null }.values
            assertEquals(1, all.reviewedToday)
            assertEquals(all.reviewedToday, tops.sumOf { it.reviewedToday })
            assertEquals(all.toStudy, tops.sumOf { it.toStudy })
            assertEquals(
                all.forecast.map { it.reviews },
                all.forecast.indices.map { day ->
                    tops.sumOf { it.forecast[day].reviews }
                },
            )
            // A deck that is not there any more counts as all of them.
            val gone =
                listed.first {
                    it.parent == null &&
                        listed.none { inside -> inside.parent == it.deck.id }
                }
            sample.run(Command.DeleteDeck(gone.deck.id))
            assertEquals(
                sample.collection.statistics(14).first(),
                sample.collection.statistics(14, StudyScope.One(gone.deck.id)).first(),
            )
        }

    /** For reminders, which are planned before their day comes. */
    @Test
    fun theOutlookIsWhatThoseDaysWillShow() =
        storageTest {
            val sample = sample()
            val moments = List(4) { clock.now() + it.days }
            val foreseen = sample.collection.outlook(moments).value()
            val seen =
                moments.map {
                    sample.collection
                        .decks()
                        .first()
                        .total.total
                        .also { clock.forward(1.days) }
                }
            assertEquals(seen, foreseen)
            assertEquals(15, foreseen.first())
            assertTrue(foreseen.last() > 15)
        }

    @Test
    fun anEmptyCollectionHasFiguresToo() =
        storageTest {
            val collection = open()
            assertEquals(emptyList(), collection.decks().first().decks)
            assertEquals(null, collection.statistics(7).first().averageEase)
            BrowseSort.entries.forEach {
                assertEquals(
                    0,
                    collection.browse(BrowseQuery(sort = it)).value().size,
                )
            }
        }

    @Test
    fun theHeatmapFollowsAnswersAndUndo() =
        storageTest {
            val sample = sample()

            suspend fun today() =
                sample.collection
                    .heatmap(18)
                    .first()
                    .last()
                    .days
                    .last()
            repeat(3) { sample.run(Command.Answer(sample.cards[it], Grade.GOOD, 1_000)) }
            assertEquals(3, today().reviews)
            sample.collection.undo()
            assertEquals(2, today().reviews)
            clock.forward(1.days)
            assertEquals(0, today().reviews)
            assertEquals(
                2,
                sample.collection
                    .heatmap(18)
                    .first()
                    .flatMap { it.days }
                    .sumOf { it.reviews },
            )
        }

    private suspend fun Sample.found(query: BrowseQuery): List<Int> {
        val result = collection.browse(query).value()
        return result.page(0, 100).value().map { cards.indexOf(it.card.id) }
    }

    @Test
    fun browseSortsAsThePrototypesDo() =
        storageTest {
            val sample = sample()
            mapOf(
                "front" to BrowseSort.FRONT,
                "deck" to BrowseSort.DECK,
                "state" to BrowseSort.STATUS,
                "due" to BrowseSort.DUE,
                "ivl" to BrowseSort.INTERVAL,
            ).forEach { (key, sort) ->
                val expected = Prototype.sorted.getValue(key)
                assertEquals(expected, sample.found(BrowseQuery(sort = sort)), key)
                assertEquals(
                    expected.reversed(),
                    sample.found(BrowseQuery(sort = sort, descending = true)),
                    key,
                )
            }
            val rows =
                sample.collection
                    .browse(BrowseQuery())
                    .value()
                    .page(0, 100)
                    .value()
            assertEquals(
                Prototype.rows,
                rows.map {
                    listOf(
                        it.label,
                        it.deckName,
                        Wording.status(it.card.status),
                        Wording.due(it.card, at().day),
                        Wording.interval(it.card.state),
                    )
                },
            )
        }

    @Test
    fun searchLooksEverywhereAndTakesTextAsItIs() =
        storageTest {
            val sample = sample()

            suspend fun search(
                text: String,
                status: CardStatus? = null,
            ) = sample.found(BrowseQuery(text, status)).sorted()
            assertEquals(listOf(1), search("図書館"))
            assertEquals(listOf(22), search("  THIMPHU "))
            assertEquals(listOf(21, 22), search("asia"), "tags")
            assertEquals(listOf(12), search("exactly when"), "the note")
            assertEquals(listOf(14), search("one mutable reference"), "a gap reads as its text")
            assertEquals(listOf(6, 7, 8, 9, 10), search("kanji"), "the deck's name")
            assertEquals(listOf(9, 10), search("kanji", CardStatus.NEW))
            assertEquals(listOf(13), search("Arc<T>:"))
            listOf("%", "_", "' OR 1=1 --", "\"").forEach { assertEquals(emptyList(), search(it), it) }
        }

    @Test
    fun aResultKeepsItsOrderWhileTheCardsChange() =
        storageTest {
            val sample = sample()
            val result = sample.collection.browse(BrowseQuery(sort = BrowseSort.FRONT)).value()
            assertEquals(27, result.size)
            val order = Prototype.sorted.getValue("front")
            assertEquals(5, sample.collection.placeIn(result, sample.cards[order[5]]).value())
            sample.run(Command.DeleteCards(listOf(sample.cards[order[4]])))
            assertEquals(
                listOf(order[3], order[5]),
                result.page(3, 3).value().map { sample.cards.indexOf(it.card.id) },
            )
            assertEquals(null, sample.collection.placeIn(result, sample.cards[order[4]]).value())
            assertEquals(emptyList(), result.page(500, 10).value())
        }

    @Test
    fun duplicatesAndTags() =
        storageTest {
            val sample = sample()
            val c = sample.collection
            assertEquals("Vocabulary", c.duplicateOf(" 猫 ").value())
            assertEquals(null, c.duplicateOf("猫", except = sample.cards[2].note).value())
            assertEquals("World capitals", c.duplicateOf("what is the CAPITAL of Bhutan?").value())
            assertEquals(null, c.duplicateOf("What is the capital of").value())
            assertEquals(
                "Anatomy",
                c.duplicateOf("Insulin is made by the [[beta cells]] of the pancreas.").value(),
            )
            assertEquals(null, c.duplicateOf(" ").value())
            assertTrue(c.tags().value().containsAll(listOf("animal", "noun", "place")))
            assertEquals(null, c.card(CardId(NoteId(countingIds(77_777)()), 0)).value())
        }

    @Test
    fun aDeckWithManyNotesCanBeDeletedAndBroughtBack() =
        storageTest {
            val sample = sample()
            val deck = sample.decks.getValue("rs")
            val random = Random(1)
            sample.run(
                Command.Several(
                    List(
                        300,
                    ) {
                        Command.AddNote(
                            NoteContent(deck, NoteKind.REVERSED, "f$it ${random.nextInt()}", "b"),
                        )
                    },
                ),
            )
            val before = sample.collection.decks().first()
            assertEquals(5 + 600, before.decks.single { it.deck.id == deck }.cards)
            sample.run(Command.DeleteDeck(deck))
            assertEquals(
                5,
                sample.collection
                    .decks()
                    .first()
                    .decks.size,
            )
            sample.collection.undo().value()
            assertEquals(
                before.copy(decks = emptyList()),
                sample.collection
                    .decks()
                    .first()
                    .copy(decks = emptyList()),
            )
        }

    @Test
    fun settingsApplyAtOnce() =
        storageTest {
            val sample = sample()
            assertEquals(StudySettings(), sample.collection.settings().first())
            sample.run(Command.ChangeSettings(StudySettings(newPerDay = 0)))
            assertEquals(
                10,
                sample.collection
                    .decks()
                    .first()
                    .total.total,
            )
            sample.collection.undo()
            assertEquals(StudySettings(), sample.collection.settings().first())
        }

    @Test
    fun viewsFollowChangesAndTheNewDay() =
        storageTest {
            val sample = sample()
            // Close to its end, because a view looks at the clock only once a minute until then.
            clock.time = at().dayEnds - 500.milliseconds
            coroutineScope {
                val seen = Channel<DecksToday>(Channel.UNLIMITED)
                val watching = launch { sample.collection.decks().collect(seen::send) }

                suspend fun until(total: Int) =
                    withTimeout(30.seconds) { seen.receiveAsFlow().first { it.total.total == total } }
                until(15)
                sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1))
                until(14)
                sample.run(Command.SetSuspended(listOf(sample.cards[1]), true))
                until(13)
                // Three cards more are due the next day.
                clock.forward(1.seconds)
                until(16)
                watching.cancel()
            }
        }

    @Test
    fun marksManyCardsWithoutReadingThem() =
        storageTest {
            val sample = sample()
            sample.run(Command.SetSuspended(listOf(sample.cards[2]), true))
            val result = sample.collection.browse(BrowseQuery(sort = BrowseSort.DECK)).value()
            val shown = result.page(3, 5).value().map { it.card.id }
            assertEquals(shown, result.marks(3..7).value().map { it.card })
            assertEquals(27, result.marks(-4..99).value().size)
            sample.run(Command.DeleteCards(listOf(sample.cards[1])))
            assertEquals(
                setOf(Mark(sample.cards[0], false), Mark(sample.cards[2], true)),
                sample.collection
                    .marks(sample.cards.take(3))
                    .value()
                    .toSet(),
            )
        }

    @Test
    fun knowsWhichStudiedCardsAnEditLoses() =
        storageTest {
            val sample = sample()
            val text = NoteContent(sample.decks.getValue("rs"), NoteKind.CLOZE, "[[a]] [[b]] [[c]]")
            val cards = sample.run(Command.AddNote(text)).cards
            sample.run(Command.Answer(cards[2], Grade.GOOD, 1))
            val note = sample.collection.note(cards[0].note).value()!!
            assertEquals(3, note.cards.size)
            assertEquals(emptyList(), note.studiedCardsLost(text.copy(front = "[[a]] [[b]] [[d]]")))
            assertEquals(listOf(cards[2]), note.studiedCardsLost(text.copy(front = "[[a]]")).map { it.id })
            sample.run(Command.DeleteCards(cards))
            assertEquals(null, sample.collection.note(cards[0].note).value())
        }
}
