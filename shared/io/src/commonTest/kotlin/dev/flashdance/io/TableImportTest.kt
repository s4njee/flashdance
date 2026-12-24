package dev.flashdance.io

import dev.flashdance.core.Command
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.BrowseSort
import dev.flashdance.data.FlashdanceCollection
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TableImportTest {
    private val names = listOf("Front", "Back", "Note", "Tags", "Deck")

    private suspend fun FlashdanceCollection.found() = browse(BrowseQuery(sort = BrowseSort.FRONT)).value()

    private suspend fun FlashdanceCollection.notes() =
        found()
            .page(0, 100)
            .value()
            .map { it.note }
            .distinct()

    private suspend fun FlashdanceCollection.exported(): ByteArray =
        Buffer().also { found().writeTable(it, names).value() }.readByteArray()

    private fun table(text: String) = Table.parse(text.trimIndent().encodeToByteArray())

    @Test
    fun rowsBecomeNotesInOneStep() =
        devicesTest {
            val collection = device(1)
            val deck = collection.run(Command.CreateDeck("Rivers")).value().deck!!
            val plan =
                table(
                    """
                    Question,Answer,More,Labels
                    Vienna,Danube,"In Austria, too",#city  europe
                    Paris,Seine
                    ,Thames
                    Rome,
                    VIENNA,Danube again
                    """,
                ).plan(collection, TableChoice(deck, columns = Columns(0, 1, 2, 3), hasNames = true)).value()
            assertEquals(listOf(4, 5), plan.incomplete)
            // The plan alone changes nothing.
            assertEquals(emptyList(), collection.notes())
            collection.run(plan.command!!).value()
            val basic = NoteContent(deck, NoteKind.BASIC, "Paris", "Seine")
            val vienna =
                basic.copy(
                    front = "Vienna",
                    back = "Danube",
                    hint = "In Austria, too",
                    tags = "city europe",
                )
            assertEquals(listOf(basic, vienna), collection.notes())
            assertEquals(1, plan.skipped)
            collection.undo().value()
            assertEquals(emptyList(), collection.notes())
        }

    @Test
    fun notesThatAreThereAreSkippedOrUpdated() =
        devicesTest {
            val collection = device(1)
            val deck = collection.run(Command.CreateDeck("Rivers")).value().deck!!
            val other = collection.run(Command.CreateDeck("Other")).value().deck!!
            val vienna = NoteContent(other, NoteKind.REVERSED, "Vienna", "?", hint = "mine", tags = "city")
            collection.run(Command.AddNote(vienna)).value()
            val table = table("vienna,Danube\nParis,Seine\nvienna,The Danube")

            val skipping = table.plan(collection, TableChoice(deck)).value()
            assertEquals(listOf("Paris"), skipping.added.map { it.front })
            assertEquals(2, skipping.skipped)

            val updating = TableChoice(deck, duplicates = Duplicates.UPDATE)
            collection.run(table.plan(collection, updating).value().command!!).value()
            // The last row holds; what the file has no column for stays, and so does the deck.
            val paris = NoteContent(deck, NoteKind.BASIC, "Paris", "Seine")
            assertEquals(listOf(paris, vienna.copy(back = "The Danube")), collection.notes())
            val again = table("vienna,The Danube\nParis,Seine").plan(collection, updating).value()
            assertNull(again.command)
            assertEquals(2, again.skipped)
        }

    @Test
    fun aClozeNeedsAGapAndNoAnswer() =
        devicesTest {
            val collection = device(1)
            val deck = collection.run(Command.CreateDeck("Rivers")).value().deck!!
            val choice = TableChoice(deck, NoteKind.CLOZE, Columns(0, null))
            val plan = table("The [[Danube]] flows\nThe Seine flows").plan(collection, choice).value()
            assertEquals(listOf("The [[Danube]] flows"), plan.added.map { it.front })
            assertEquals(listOf(2), plan.incomplete)
        }

    @Test
    fun whatIsExportedIsReadBackTheSame() =
        devicesTest {
            val first = device(1)
            val deck = first.run(Command.CreateDeck("Rivers")).value().deck!!
            val notes =
                listOf(
                    NoteContent(deck, NoteKind.REVERSED, "a \"quoted\", word", "two\nlines", "=1+1", "x y"),
                    NoteContent(deck, NoteKind.REVERSED, "Ärger; und\ttab", "漢字"),
                )
            notes.forEach { first.run(Command.AddNote(it)).value() }
            val file = first.exported()
            // Two cards each, one line each.
            assertEquals(3, Table.parse(file).rows.size)
            val second = device(2)
            val there = second.run(Command.CreateDeck("There")).value().deck!!
            val table = Table.parse(file)
            val choice = TableChoice(there, NoteKind.REVERSED, Columns.of(table), hasNames = true)
            second.run(table.plan(second, choice).value().command!!).value()
            assertEquals(notes.map { it.copy(deck = there) }.toSet(), second.notes().toSet())
        }
}
