package dev.flashdance.io

import dev.flashdance.core.NoteId
import dev.flashdance.data.BrowseResult
import dev.flashdance.data.CardDetails
import dev.flashdance.data.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.BufferedSink

private const val PAGE = 500

/**
 * Writes the notes of the cards a search found, each once and in the order found: front, back, note, tags
 * and deck. [names] are the words for these columns. Reading the file again with [Columns.of] gives the
 * same notes. Returns how many there were.
 */
suspend fun BrowseResult.writeTable(
    to: BufferedSink,
    names: List<String>,
    separator: Char = ',',
): Outcome<Int> =
    withContext(Dispatchers.Default) {
        val written = HashSet<NoteId>()
        to.writeUtf8(Table.line(names, separator))
        var from = 0
        while (from < size) {
            currentCoroutineContext().ensureActive()
            when (val page = page(from, PAGE)) {
                is Outcome.Success ->
                    page.value
                        .filter { written.add(it.card.id.note) }
                        .forEach { to.writeUtf8(Table.line(it.cells(), separator)) }
                is Outcome.Failure -> return@withContext page
                is Outcome.No -> return@withContext page
            }
            from += PAGE
        }
        Outcome.Success(written.size)
    }

private fun CardDetails.cells() = listOf(note.front, note.back, note.hint, note.tags, deckName)
