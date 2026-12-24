package dev.flashdance.core

import dev.flashdance.core.sample.sampleCards
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class WordingTest {
    @Test
    fun gradeButtonsSayWhatThePrototypesDo() =
        runTest {
            val sample = SampleCollection().load()
            val at = sample.at()
            val ours =
                sample.cards.map { id ->
                    Grade.entries.map { grade ->
                        val next =
                            Sm2(
                                StudySettings(),
                                fuzz = false,
                            ).next(sample.rows.cards[id]!!.state, grade, at, 0)
                        Wording.after(next, at.now) + "|" + Wording.afterShort(next, at.now)
                    }
                }
            assertEquals(Prototype.grades, ours)
        }

    @Test
    fun spansAreThePrototypes() =
        assertEquals(Prototype.spans, Prototype.spans.mapValues { Wording.span(it.key) })

    @Test
    fun browseRowsAreThePrototypes() =
        runTest {
            val sample = SampleCollection().load()
            val today = sample.at().day
            val byId = sample.rows.cards
            val ours =
                Prototype.sorted.getValue("due").map { place ->
                    val card = byId.getValue(sample.cards[place])
                    listOf(
                        CardFace.label(sample.rows.notes[card.id.note]!!.content, card.id.ord),
                        sample.rows.decks[card.deck]!!.name,
                        Wording.status(card.status),
                        Wording.due(card, today),
                        Wording.interval(card.state),
                    )
                }
            assertEquals(Prototype.rows, ours)
            val suspended = byId.getValue(sample.cards[0]).copy(suspended = true)
            assertEquals("—", Wording.due(suspended, today))
        }

    @Test
    fun learningTimesAreInHoursAndDaysWhenLong() {
        val now = TestClock().now()

        fun after(minutes: Int) =
            CardState.NEW.copy(phase = CardPhase.LEARNING, dueAt = now + minutes.minutes).let {
                Wording.after(it, now + 400.milliseconds) + "|" + Wording.afterShort(it, now)
            }
        assertEquals(
            listOf(
                "1 minute|1 min",
                "59 minutes|59 min",
                "1 hour|1 hour",
                "1.5 hours|1.5 hours",
                "2 days|2 days",
            ),
            listOf(1, 59, 60, 90, 2 * 24 * 60).map(::after),
        )
        assertEquals("Next card in 6 minutes", Wording.nextCard(now + 6.minutes, now))
        assertEquals("Next card in 1 minute", Wording.nextCard(now, now + 1.hours))
    }

    @Test
    fun decksAndMessages() {
        assertEquals("15 cards to study today", Wording.headline(15))
        assertEquals("1 card to study today", Wording.headline(1))
        assertEquals("Nothing left to study today", Wording.headline(0))
        assertEquals("2 cards added to Vocabulary", Wording.cardsAdded(2, "Vocabulary"))
        assertEquals("Duplicate: Kanji already has a card with this text.", Wording.duplicate("Kanji"))
        assertEquals("5 cards of 27", Wording.browseStatus(5, 27))
        assertEquals("27 cards", Wording.browseStatus(27, 27))
        assertEquals("27 cards · 0 reviews today", Wording.collectionStatus(sampleCards.size, 0))
        assertEquals("180%", Wording.ease(1800))
        assertEquals("—", Wording.averageEase(null))
        assertEquals("Again Hard Good Easy", Grade.entries.joinToString(" ", transform = Wording::grade))
        assertEquals("Nothing due in Rust", Wording.deckActionSpoken(DeckCounts(), "Rust"))
        assertEquals("Study Rust", Wording.deckActionSpoken(DeckCounts(1), "Rust"))
    }

    @Test
    fun doneScreen() {
        val today = LocalDate(2026, 12, 21)
        assertEquals("Rust is done for today", Wording.doneTitle("Rust"))
        assertEquals("There are no reviews scheduled.", Wording.doneText(null, today))
        assertEquals(
            listOf("The next review is tomorrow.", "The next review is in 5 days."),
            listOf(1, 5).map { Wording.doneText(today.plus(it, DateTimeUnit.DAY), today) },
        )
    }

    @Test
    fun datesReadAsTheBrowserWritesThem() {
        val days = (1..12).map { LocalDate(2027, it, it + 2) }
        assertEquals("0 reviews, Sun 3 Jan", Wording.heatDay(0, days.first()))
        assertEquals("1 review, 11 Sept", Wording.forecastTip(ForecastDay(days[8], 1)))
        assertEquals("Today", Wording.forecastDay(days[0], days[0]))
        assertEquals("Thu", Wording.forecastDay(days[1], days[0]))
        assertEquals(
            "Sun 3 Jan,Thu 4 Feb,Fri 5 Mar,Tue 6 Apr,Fri 7 May,Tue 8 Jun,Fri 9 Jul,Tue 10 Aug,Sat 11 Sept," +
                "Tue 12 Oct,Sat 13 Nov,Tue 14 Dec",
            days.joinToString(",") { "${Wording.weekday(it)} ${it.day} ${Wording.month(it.month)}" },
        )
    }

    @Test
    fun changesToCards() {
        assertEquals("Card deleted", Wording.cardsDeleted(1))
        assertEquals("3 cards unsuspended", Wording.cardsSuspended(3, false))
        assertEquals("1 card moved to Kanji", Wording.cardsMoved(1, "Kanji"))
        assertEquals("2 cards tagged verb", Wording.cardsTagged(2, "verb"))
    }

    @Test
    fun sayWhatWasUndone() {
        val card = CardId(NoteId(countingIds()()), 0)
        val suspend = Command.SetSuspended(listOf(card), true)
        assertEquals("Undone: suspended card", Wording.undone(suspend))
        assertEquals("Undone: deleted cards", Wording.undone(Command.DeleteCards(listOf(card, card))))
        assertEquals("Undone: suspended card", Wording.undone(Command.Several(listOf(suspend))))
        assertEquals("Undone: changed setting", Wording.undone(Command.ChangeSettings(StudySettings())))
    }

    @Test
    fun leechesAreNamed() {
        val lapses = listOf(7, 8).map { Wording.lapses(CardState.NEW.copy(lapses = it), StudySettings()) }
        assertEquals(listOf("7", "8 · leech"), lapses)
    }

    @Test
    fun timesHaveTwoDigits() = assertEquals("04:05", Wording.time(4, 5))
}
