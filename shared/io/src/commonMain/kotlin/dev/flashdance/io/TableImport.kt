package dev.flashdance.io

import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.SearchText
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.Twin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which column is what, counted from 0. Null for what the file does not have. */
data class Columns(
    val front: Int = 0,
    val back: Int? = 1,
    val hint: Int? = null,
    val tags: Int? = null,
) {
    companion object {
        /** The first four columns as Flashdance itself writes them, as far as there are that many. */
        fun of(table: Table): Columns {
            fun column(n: Int) = n.takeIf { it < table.width }
            return Columns(0, column(1), column(2), column(3))
        }
    }
}

/** What to do with a row whose front is on a note already. */
enum class Duplicates { SKIP, UPDATE }

data class TableChoice(
    val deck: DeckId,
    val kind: NoteKind = NoteKind.BASIC,
    val columns: Columns = Columns(),
    /** The first row names the columns. */
    val hasNames: Boolean = false,
    val duplicates: Duplicates = Duplicates.SKIP,
)

/** What an import would do, for the preview, and the one command that does it. */
data class TablePlan(
    val added: List<NoteContent>,
    val updated: List<Pair<Twin, NoteContent>>,
    /** Rows whose front is there already, and that are left out or would change nothing. */
    val skipped: Int,
    /** The numbers, from 1 and as the file has them, of rows without a front, an answer or a gap. */
    val incomplete: List<Int>,
) {
    /** Null when there is nothing to do. Undoing it takes back the whole import. */
    val command: Command.Import?
        get() =
            (added.map(Command::AddNote) + updated.map { (twin, to) -> Command.EditNote(twin.note, to) })
                .takeIf { it.isNotEmpty() }
                ?.let(Command::Import)
}

/** Works out what [choice] makes of this table. It changes nothing. */
suspend fun Table.plan(
    collection: FlashdanceCollection,
    choice: TableChoice,
): Outcome<TablePlan> =
    withContext(Dispatchers.Default) {
        val rows = rows.withIndex().drop(if (choice.hasNames) 1 else 0)
        val contents = rows.map { (n, cells) -> n + 1 to choice.content(cells) }
        when (val twins = collection.twins(contents.map { it.second.front }.filter { it.isNotEmpty() })) {
            is Outcome.Success -> Outcome.Success(planned(contents, twins.value, choice))
            is Outcome.Failure -> twins
            is Outcome.No -> twins
        }
    }

private fun TableChoice.content(cells: List<String>): NoteContent {
    fun cell(column: Int?) = column?.let(cells::getOrNull).orEmpty()
    return NoteContent(
        deck = deck,
        kind = kind,
        front = cell(columns.front),
        back = cell(columns.back),
        hint = cell(columns.hint),
        tags = cell(columns.tags),
    ).tidied()
}

private fun planned(
    rows: List<Pair<Int, NoteContent>>,
    twins: Map<String, Twin>,
    choice: TableChoice,
): TablePlan {
    val added = LinkedHashMap<String, NoteContent>()
    val updated = LinkedHashMap<Twin, NoteContent>()
    val incomplete = mutableListOf<Int>()
    var skipped = 0
    rows.forEach { (number, content) ->
        val twin = twins[content.front]
        val there = twin?.let { updated[it] ?: it.content } ?: added[SearchText.fold(content.front)]
        val wanted = if (there == null) content else choice.update(there, content)
        when {
            there != null && (choice.duplicates == Duplicates.SKIP || wanted == there) -> skipped++
            !wanted.isComplete -> incomplete += number
            twin != null -> updated[twin] = wanted
            else -> added[SearchText.fold(content.front)] = wanted
        }
    }
    return TablePlan(added.values.toList(), updated.toList(), skipped, incomplete)
}

/** The note keeps its deck, its kind and whatever the file has no column for. */
private fun TableChoice.update(
    there: NoteContent,
    row: NoteContent,
): NoteContent =
    there
        .copy(
            back = if (columns.back == null) there.back else row.back,
            hint = if (columns.hint == null) there.hint else row.hint,
            tags = if (columns.tags == null) there.tags else row.tags,
        ).tidied()
