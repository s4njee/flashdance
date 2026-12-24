package dev.flashdance.core

import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class EditorTest {
    @Test
    fun addsEditsAndDeletes() =
        runTest {
            val c = SampleCollection().load()
            val deck = c.decks.getValue("rs")
            val added =
                c.run(
                    Command.AddNote(NoteContent(deck, NoteKind.CLOZE, " [[a]] [[b]] ", "x", tags = "t t")),
                )
            assertEquals(2, added.cards.size)
            val note = added.cards.first().note
            val content =
                c.rows.notes
                    .getValue(note)
                    .content
            assertEquals(NoteContent(deck, NoteKind.CLOZE, "[[a]] [[b]]", "", "", "t"), content)

            // One gap less puts its card away with its schedule; the gap's return brings both back.
            c.run(Command.Answer(added.cards[1], Grade.EASY, 1))
            c.run(Command.EditNote(note, content.copy(front = "[[a]]")))
            assertEquals(
                listOf(added.cards[0]),
                c.rows
                    .liveCards()
                    .map { it.id }
                    .filter { it.note == note },
            )
            c.run(Command.EditNote(note, content.copy(front = "[[a]] and [[c]]")))
            assertEquals(
                4,
                c.rows.cards
                    .getValue(added.cards[1])
                    .state.intervalDays,
            )

            // One card goes alone; the last takes the note with it.
            c.run(Command.DeleteCards(listOf(added.cards[0])))
            assertEquals(
                false,
                c.rows.notes
                    .getValue(note)
                    .deleted,
            )
            c.run(Command.DeleteCards(listOf(added.cards[1])))
            assertEquals(
                true,
                c.rows.notes
                    .getValue(note)
                    .deleted,
            )
        }

    @Test
    fun editingNeverLeavesANoteWithoutCards() =
        runTest {
            val c = SampleCollection().load()
            val content = NoteContent(c.decks.getValue("rs"), NoteKind.REVERSED, "a", "b")
            val (forward, back) = c.run(Command.AddNote(content)).cards
            c.run(Command.DeleteCards(listOf(forward)))
            val before = c.rows.view()
            val edit = c.run(Command.EditNote(forward.note, content.copy(kind = NoteKind.BASIC)))
            assertEquals(listOf(forward), edit.cards)
            c.run(edit.undo!!)
            assertEquals(before, c.rows.view())
            assertTrue(
                c.rows.cards
                    .getValue(back)
                    .live,
            )
        }

    @Test
    fun undoingAnAnswerLeavesALaterOneStanding() =
        runTest {
            val c = SampleCollection().load()
            val card = c.cards[0]
            val first = c.run(Command.Answer(card, Grade.AGAIN, 1))
            val second = c.run(Command.Answer(card, Grade.EASY, 1))
            c.run(first.undo!!)
            assertEquals(
                second.review!!.after,
                c.rows.cards
                    .getValue(card)
                    .state,
            )
            c.run(second.undo!!)
            assertEquals(
                12,
                c.rows.cards
                    .getValue(card)
                    .state.intervalDays,
            )
        }

    @Test
    fun refusesWhatCannotBeDoneAndChangesNothing() =
        runTest {
            val c = SampleCollection().load()
            val ja = c.decks.getValue("ja")
            val jv = c.decks.getValue("jv")
            val rs = c.decks.getValue("rs")
            val gone = CardId(NoteId(countingIds(99_999)()), 0)
            val before = c.rows
            mapOf(
                Command.AddNote(NoteContent(rs, NoteKind.BASIC, "a", " ")) to Refusal.INCOMPLETE,
                Command.AddNote(NoteContent(DeckId(gone.note.value), NoteKind.BASIC, "a", "b")) to
                    Refusal.GONE,
                Command.CreateDeck("  ") to Refusal.INCOMPLETE,
                Command.CreateDeck("x", jv) to Refusal.TOO_DEEP,
                Command.MoveDeck(ja, rs) to Refusal.TOO_DEEP,
                Command.MoveDeck(rs, rs) to Refusal.TOO_DEEP,
                Command.Answer(gone, Grade.GOOD, 1) to Refusal.GONE,
                Command.DeleteCards(listOf(c.cards[0], gone)) to Refusal.GONE,
                Command.SetDeckOptions(rs, DeckOptions(newPerDay = -1)) to Refusal.OUT_OF_RANGE,
                Command.ChangeSettings(StudySettings(learningSteps = emptyList())) to Refusal.OUT_OF_RANGE,
                Command.ChangeSettings(StudySettings(dayStartHour = 24)) to Refusal.OUT_OF_RANGE,
                Command.Several(listOf(Command.RenameDeck(rs, "x"), Command.CreateDeck(""))) to
                    Refusal.INCOMPLETE,
            ).forEach { (command, reason) ->
                assertEquals(
                    reason,
                    assertFailsWith<Refused>("$command") { c.run(command) }.reason,
                    "$command",
                )
                assertEquals(before, c.rows)
            }
        }

    @Test
    fun undoneCommandsLeaveNoTrace() {
        runTest {
            repeat(RUNS) { seed ->
                val random = Random(seed)
                val c = SampleCollection(fuzz = true).load()
                val views = mutableListOf(c.rows.view())
                val undos = mutableListOf<Command>()
                repeat(COMMANDS) {
                    val before = c.rows
                    c.clock.forward(random.nextInt(-20, 90).minutes)
                    if (random.nextInt(10) == 0) c.clock.forward(20.hours)
                    val command = c.rows.randomCommand(random)
                    val done = c.run(command)
                    c.rows.assertStamped(before, command)
                    c.rows.assertWhole(command)
                    done.undo?.let {
                        undos += it
                        views += c.rows.view()
                    }
                    if (done.undo == null) assertEquals(views.last(), c.rows.view(), "$command")
                }
                while (undos.isNotEmpty()) {
                    val before = c.rows
                    val undo = undos.removeAt(undos.lastIndex)
                    views.removeAt(views.lastIndex)
                    c.run(undo)
                    c.rows.assertStamped(before, undo)
                    c.rows.assertWhole(undo)
                    assertEquals(views.last(), c.rows.view(), "seed $seed, $undo")
                }
            }
        }
    }

    private companion object {
        const val RUNS = 60
        const val COMMANDS = 40
    }

    @Test
    fun addsATagToWhatIsThere() =
        runTest {
            val c = SampleCollection().load()
            val notes = c.cards.take(2).map { it.note }

            fun tags() =
                notes.map {
                    c.rows.notes
                        .getValue(it)
                        .content.tags
                }
            assertEquals(listOf("adjective", "noun place"), tags())
            val done = c.run(Command.AddTag(notes, "#Noun "))
            assertEquals(listOf("adjective Noun", "noun place"), tags())
            assertEquals(1, done.cards.size)
            c.run(done.undo!!)
            assertEquals(listOf("adjective", "noun place"), tags())
            assertFailsWith<Refused> { c.run(Command.AddTag(notes, " # ")) }
        }
}
