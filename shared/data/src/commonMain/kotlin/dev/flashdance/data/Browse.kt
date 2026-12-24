package dev.flashdance.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import dev.flashdance.core.Card
import dev.flashdance.core.CardFace
import dev.flashdance.core.CardId
import dev.flashdance.core.CardStatus
import dev.flashdance.core.DeckId
import dev.flashdance.core.DeckTree
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteId
import dev.flashdance.core.SearchText
import kotlin.uuid.Uuid

enum class BrowseSort { FRONT, DECK, STATUS, DUE, INTERVAL }

data class BrowseQuery(
    val text: String = "",
    /** Null for all. */
    val status: CardStatus? = null,
    val sort: BrowseSort = BrowseSort.DUE,
    val descending: Boolean = false,
)

/** A card with everything a list, a sheet or an edit form shows of it. */
data class CardDetails(
    val card: Card,
    val note: NoteContent,
    val deckName: String,
) {
    val label: String get() = CardFace.label(note, card.id.ord)

    val face: CardFace? get() = CardFace.of(note, card.id.ord)
}

/**
 * The cards a query found, in order. Only their row numbers are held, eight bytes a card, so any page
 * of it is quick to read and neither searching nor sorting is done again while scrolling.
 */
class BrowseResult internal constructor(
    private val rows: LongArray,
    /** Cards in the collection. */
    val all: Int,
    private val read: suspend (List<Long>) -> Map<Long, CardDetails>,
    private val identify: suspend (List<Long>) -> Map<Long, Mark>,
) {
    val size: Int get() = rows.size

    /** Cards [from] and after it, at most [count]. One deleted since the query is left out. */
    suspend fun page(
        from: Int,
        count: Int,
    ): Outcome<List<CardDetails>> =
        attempt {
            val wanted = rows.asList().subList(from.coerceIn(0, size), (from + count).coerceIn(0, size))
            val found = if (wanted.isEmpty()) emptyMap() else read(wanted)
            wanted.mapNotNull(found::get)
        }

    /** The cards at [places], in order, for selecting many at once without reading what they say. */
    suspend fun marks(places: IntRange): Outcome<List<Mark>> =
        attempt {
            val within = maxOf(0, places.first)..minOf(size - 1, places.last)
            rows.slice(within).chunked(AT_ONCE).flatMap { wanted ->
                val found = identify(wanted)
                wanted.mapNotNull(found::get)
            }
        }

    internal fun placeOf(row: Long): Int? = rows.indexOf(row).takeIf { it >= 0 }
}

/** A note that is already there, found by its front. */
data class Twin(
    val note: NoteId,
    val content: NoteContent,
)

/** A card that is selected. */
data class Mark(
    val card: CardId,
    val suspended: Boolean,
)

internal fun MarkRow.mark() = Mark(CardId(NoteId(noteId), ord), suspended)

/** Values bound in one statement. SQLite takes some 32,000. */
internal const val AT_ONCE = 5_000

data class NumberedCardRow(
    @ColumnInfo(name = "card_number") val number: Long,
    @Embedded val card: CardRow,
)

internal class Browser(
    private val database: FlashdanceDatabase,
    /** For the pages, which are read long after the query. */
    private val doorway: Doorway,
) {
    suspend fun find(
        query: BrowseQuery,
        tree: DeckTree,
        all: Int,
    ): BrowseResult {
        val sql = Sql(query, tree)
        val rows =
            database.useReaderConnection { reader ->
                reader.usePrepared(sql.text) { statement ->
                    sql.bind(statement)
                    var found = LongArray(minOf(all, FIRST_GUESS))
                    var size = 0
                    while (statement.step()) {
                        if (size == found.size) found = found.copyOf(size * 2 + 1)
                        found[size++] = statement.getLong(0)
                    }
                    found.copyOf(size)
                }
            }
        return BrowseResult(
            rows,
            all,
            read = { numbers -> doorway.pass { read(numbers, tree) } },
            identify = { numbers ->
                doorway.pass { database.queries().marks(numbers).associate { it.number to it.mark() } }
            },
        )
    }

    private suspend fun read(
        numbers: List<Long>,
        tree: DeckTree,
    ): Map<Long, CardDetails> {
        val cards = database.queries().cards(numbers)
        val notes =
            database
                .queries()
                .notes(cards.map { it.card.noteId }.distinct())
                .associateBy { it.id }
        return cards
            .mapNotNull { (number, row) ->
                val note = notes[row.noteId] ?: return@mapNotNull null
                number to CardDetails(row.card(), note.content(), tree[DeckId(row.deckId)]?.name.orEmpty())
            }.toMap()
    }

    suspend fun numberOf(card: CardId): Long? = database.queries().numberOf(card.note.value, card.ord)

    private companion object {
        const val FIRST_GUESS = 1_024
    }
}

/** The query as SQL, with its values in the order they are bound. */
private class Sql(
    query: BrowseQuery,
    tree: DeckTree,
) {
    private val values = mutableListOf<Any>()
    val text: String

    init {
        val direction = if (query.descending) " DESC" else ""
        text =
            buildString {
                val byDeck = query.sort == BrowseSort.DECK && tree.ordered.isNotEmpty()
                if (byDeck) {
                    val names =
                        tree.ordered.sortedWith(
                            compareBy({ SearchText.fold(it.name) }, { it.id.value }),
                        )
                    append("WITH d(id, place) AS (VALUES ")
                    names.forEachIndexed { place, deck ->
                        append(if (place == 0) "(?, $place)" else ", (?, $place)")
                        values += deck.id.value
                    }
                    append(") ")
                }
                append("SELECT c.rowid FROM ")
                val words = SearchText.fold(query.text.trim())
                // The notes come first when there is something to look for: reading through them is quick,
                // and looking up each card's note is not.
                append(if (words.isEmpty()) "cards c " else "notes n CROSS JOIN cards c ON c.note_id = n.id ")
                if (byDeck) append("JOIN d ON d.id = c.deck_id ")
                // The plus keeps SQLite from using an index on these when it should look cards up by note.
                val plain = if (words.isEmpty()) "" else "+"
                append("WHERE ${plain}c.live = 1 ")
                query.status?.let { append("AND ${plain}c.status = ${it.code} ") }
                if (words.isNotEmpty()) search(words, tree)
                // Equal cards stay in the order they were added. By their ids it would be the same order, and
                // comparing those takes three times as long as all the rest.
                append("ORDER BY ${key(query.sort, byDeck)}$direction, c.rowid$direction")
            }
    }

    /** A deck whose name matches brings all its cards. */
    private fun StringBuilder.search(
        words: String,
        tree: DeckTree,
    ) {
        append("AND (instr(n.search_text, ?) > 0")
        values += words
        val decks = tree.ordered.filter { words in SearchText.fold(it.name) }
        if (decks.isNotEmpty()) {
            append(" OR n.deck_id IN (${decks.joinToString { "?" }})")
            values.addAll(decks.map { it.id.value })
        }
        append(") ")
    }

    /** Learning first, then new, then reviews by date, and suspended last. */
    private fun key(
        sort: BrowseSort,
        byDeck: Boolean,
    ) = when (sort) {
        BrowseSort.FRONT -> "c.sort_text"
        BrowseSort.DECK -> if (byDeck) "d.place" else "c.deck_id"
        BrowseSort.STATUS -> "c.status"
        BrowseSort.DUE ->
            "CASE c.status WHEN 0 THEN -2147483648 WHEN 1 THEN -2147483647 " +
                "WHEN 2 THEN c.due_date ELSE 2147483647 END"
        BrowseSort.INTERVAL -> "c.interval_days"
    }

    fun bind(statement: SQLiteStatement) =
        values.forEachIndexed { index, value ->
            when (value) {
                is Uuid -> statement.bindBlob(index + 1, value.toByteArray())
                else -> statement.bindText(index + 1, value.toString())
            }
        }
}
