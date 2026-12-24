package dev.flashdance.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

class ModelTest {
    private val deck = DeckId(countingIds()())

    private fun note(
        kind: NoteKind,
        front: String,
        back: String = "",
    ) = NoteContent(deck, kind, front, back)

    @Test
    fun tagsHaveOneForm() {
        assertEquals("noun Place été", Tags.normalise("  noun\tPlace　noun #été PLACE # "))
        assertEquals("", Tags.normalise(" \n"))
        assertEquals("a b c", Tags.add("a b", "c"))
        assertEquals("a b", Tags.add("a b", "B"))
    }

    @Test
    fun learningStepsAreReadAsTheyAreTyped() {
        assertEquals(listOf(1, 10, 60), StudySettings.steps(" 1, 10  60 "))
        assertEquals(StudySettings().learningSteps, StudySettings.steps(StudySettings().stepsText))
        listOf("", "0", "1 x", "1 -5", "99999", "1 ".repeat(11)).forEach {
            assertEquals(null, StudySettings.steps(it), it)
        }
    }

    @Test
    fun notesMakeCards() {
        assertEquals(0..0, note(NoteKind.BASIC, "a [[b]]", "c").places)
        assertEquals(0..1, note(NoteKind.REVERSED, "a", "b").places)
        assertEquals(0..2, note(NoteKind.CLOZE, "[[a]] [[b]] [[c]]").places)
        assertTrue(note(NoteKind.CLOZE, "none").places.isEmpty())
    }

    @Test
    fun aNoteIsCompleteWhenItsCardsWouldBe() {
        assertTrue(note(NoteKind.BASIC, "a", "b").isComplete)
        assertFalse(note(NoteKind.BASIC, "a", " ").isComplete)
        assertFalse(note(NoteKind.REVERSED, " ", "b").isComplete)
        assertTrue(note(NoteKind.CLOZE, "a [[b]]").isComplete)
        assertFalse(note(NoteKind.CLOZE, "a [[ ]]", "b").isComplete)
    }

    @Test
    fun facesOfEachKind() {
        val reversed = note(NoteKind.REVERSED, "sea", "海").copy(hint = "うみ")
        assertEquals(CardFace.Basic("sea", "海", "うみ"), CardFace.of(reversed, 0))
        assertEquals(CardFace.Basic("海", "sea", "うみ"), CardFace.of(reversed, 1))
        assertEquals(null, CardFace.of(reversed, 2))
        assertEquals("海", CardFace.label(reversed, 1))

        val cloze = note(NoteKind.CLOZE, "The [[heart]] has [[four]] chambers.")
        assertEquals(CardFace.Gap("The ", "heart", " has four chambers.", ""), CardFace.of(cloze, 0))
        assertEquals(CardFace.Gap("The heart has ", "four", " chambers.", ""), CardFace.of(cloze, 1))
        assertEquals("The heart has four chambers.", CardFace.label(cloze, 1))
        assertTrue("heart has four" in SearchText.of(cloze))
    }

    @Test
    fun stampsOnlyGoForward() {
        val now = TestClock().now()
        val first = Stamp(0, 7).next(now)
        assertEquals(now, first.instant)
        val second = first.next(now)
        val clockSetBack = second.next(now - 5.hours)
        assertTrue(first < second && second < clockSetBack)
        // After seeing a device whose clock is ahead, this one's next change is still the later one.
        val ahead = Stamp.at(now + 1.hours, 3)
        assertTrue(ahead < clockSetBack.seen(ahead).next(now + 1.milliseconds))
        assertTrue(Stamp(5, 1) < Stamp(5, 2))
    }

    @Test
    fun settingsSurviveRowsThatMakeNoSense() {
        val mine = StudySettings(5, 50, listOf(2, 15, 600), 0, 30, 4)
        assertEquals(mine, StudySettings.fromRows(mine.toRows()))
        assertEquals(StudySettings(), StudySettings.fromRows(emptyMap()))
        val broken =
            mine.toRows() +
                mapOf(
                    "new_per_day" to "-1",
                    "learning_steps" to "1 x",
                    "day_start_hour" to "24",
                    "later" to "?",
                )
        assertEquals(
            mine.copy(newPerDay = 20, learningSteps = listOf(1, 10), dayStartHour = 4),
            StudySettings.fromRows(broken),
        )
        listOf("", "0", " ").forEach {
            assertEquals(listOf(1, 10), StudySettings.fromRows(mapOf("learning_steps" to it)).learningSteps)
        }
    }

    @Test
    fun decksNestOneLevelWhateverTheRowsSay() {
        val ids = List(5) { DeckId(countingIds(10L + it)()) }

        fun row(
            index: Int,
            parent: Int?,
            deleted: Boolean = false,
        ) = Deck(ids[index], parent?.let(ids::get), "$index", index, DeckOptions(), deleted, Stamp(1, 1))
        // 0 and 1 were moved into each other on two devices; 3 is deleted but 4, inside it, holds cards.
        val tree =
            DeckTree(
                listOf(row(0, 1), row(1, 0), row(2, 0), row(3, null, true), row(4, 3, true)),
                setOf(ids[4]),
            )
        assertEquals(listOf("0", "1", "2", "3", "4"), tree.ordered.map { it.name })
        assertEquals(listOf(null, null, null, null, ids[3]), ids.map(tree::parentOf))
        assertEquals(listOf(ids[3], ids[4]), tree.covered(StudyScope.One(ids[3])))
        assertEquals(null, DeckTree(listOf(row(3, null, true)), emptySet())[ids[3]])
    }

    @Test
    fun completesTags() {
        val known = listOf("nature", "noun", "Number", "verb")
        assertEquals(listOf("nature", "noun"), Tags.completions("verb n", known, 2))
        assertEquals(listOf("nature", "Number"), Tags.completions("noun N", known, 9))
        assertEquals(emptyList(), Tags.completions("noun", known, 9))
        assertEquals(emptyList(), Tags.completions("noun ", known, 9))
        assertEquals("verb noun ", Tags.complete("verb n", "noun"))
        assertEquals("noun ", Tags.complete("#no", "noun"))
    }
}
