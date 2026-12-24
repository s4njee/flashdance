package dev.flashdance.ui.browse

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import dev.flashdance.core.CardId
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.NoteId
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.BrowseResult
import dev.flashdance.data.BrowseSort
import dev.flashdance.data.CardDetails
import dev.flashdance.data.getOrNull
import dev.flashdance.ui.app.FlashdanceModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

/** What a query found, with the rows around those on screen. The other rows are blank until read. */
class BrowseView internal constructor(
    val query: BrowseQuery,
    /** The collection as it was when this was read. */
    internal val revision: Long,
    internal val result: BrowseResult,
    internal val from: Int,
    internal val rows: List<CardDetails>,
    val today: LocalDate,
) {
    val size: Int get() = result.size
    val all: Int get() = result.all

    fun row(place: Int): CardDetails? = rows.getOrNull(place - from)

    /** Whether every row of [places] is there. */
    internal fun covers(places: IntRange): Boolean =
        places.first >= from && minOf(places.last, size - 1) < from + rows.size

    internal fun with(
        from: Int,
        rows: List<CardDetails>,
    ) = BrowseView(query, revision, result, from, rows, today)
}

/** The list of all cards: what is searched for, where one is in it, and what is selected. */
class BrowseModel(
    private val app: FlashdanceModel,
    private val scope: CoroutineScope,
) {
    /** For what counts as a leech. */
    val settings: StateFlow<StudySettings?> get() = app.settings

    // --- what is looked for

    val search = TextFieldState()
    var status by mutableStateOf<CardStatus?>(null)
    var sort by mutableStateOf(BrowseSort.DUE)
        private set
    var isDescending by mutableStateOf(false)
        private set

    private val query: BrowseQuery
        get() = BrowseQuery(search.text.trim().toString(), status, sort, isDescending)

    /** What is looked for, when that is not simply everything. */
    val narrowed: BrowseQuery? get() = query.takeIf { it.text.isNotEmpty() || it.status != null }

    /** The same column again turns the order around. */
    fun sortBy(column: BrowseSort) {
        isDescending = column == sort && !isDescending
        sort = column
    }

    /** Set when a key asked for the search field, until it has the focus. */
    var wantsSearch by mutableStateOf(false)

    /** While the search field has the focus, letters are text. */
    var isTyping = false

    // --- what is there

    val list = LazyListState()

    /** Null until first read. */
    var view by mutableStateOf<BrowseView?>(null)
        private set

    /** Reads what [query] finds, again whenever it or the collection changes, and the rows in sight. */
    suspend fun follow() =
        coroutineScope {
            launch {
                val changes = combine(app.collection.revision, app.collection.today(), ::Pair)
                combine(snapshotFlow { query }, changes, ::Pair).collectLatest { (query, change) ->
                    val old = view
                    val (revision, today) = change
                    val isSame = old?.query == query && old.revision == revision && old.today == today
                    if (isSame && target == null) return@collectLatest
                    if (old != null && old.query.text != query.text) delay(TYPING)
                    load(query, revision, today)
                }
            }
            launch {
                snapshotFlow { view to inSight() }.collectLatest { (view, places) ->
                    if (view != null && !view.covers(places)) fill(view, places)
                }
            }
            Unit
        }

    private fun inSight(): IntRange {
        val shown = list.layoutInfo.visibleItemsInfo
        return if (shown.isEmpty()) 0..0 else shown.first().index..shown.last().index
    }

    private suspend fun fill(
        view: BrowseView,
        places: IntRange,
    ) {
        val from = maxOf(0, places.first - AROUND)
        val rows = view.result.page(from, places.last - from + AROUND)
        if (app.report(rows)) rows.getOrNull()?.let { this.view = view.with(from, it) }
    }

    /** Everything is read before anything is shown, so the list never stands empty in between. */
    private suspend fun load(
        query: BrowseQuery,
        revision: Long,
        today: LocalDate,
    ) {
        val outcome = app.collection.browse(query)
        if (!app.report(outcome)) return
        val result = outcome.getOrNull() ?: return
        val old = view
        val wanted = target
        val found = (wanted ?: chosen?.card?.id)?.let { app.collection.placeIn(result, it).getOrNull() }
        val isSameQuery = old == null || old.query == query
        // The card at hand went: the one that took its place comes next. Another query starts at the top.
        val place = found ?: if (isSameQuery) minOf(at ?: 0, result.size - 1) else 0
        val top =
            when {
                wanted != null && found != null -> maxOf(0, found - LINES_ABOVE)
                isSameQuery -> list.firstVisibleItemIndex.coerceIn(0, maxOf(0, result.size - 1))
                else -> 0
            }
        val from = maxOf(0, top - AROUND)
        val rows = result.page(from, inSight().count() + AROUND * 2).getOrNull().orEmpty()
        val now = BrowseView(query, revision, result, from, rows, today)
        val card = if (result.size == 0) null else now.row(place) ?: read(result, place)
        val left = if (isSameQuery && marks.isNotEmpty()) app.collection.marks(marks.keys) else null
        Snapshot.withMutableSnapshot {
            view = now
            at = place.takeIf { card != null }
            anchor = maxOf(0, place)
            // On a phone the sheet must not go on to a card that nobody asked for.
            if (found == null) isOpen = false
            chosen = card
            marks = left?.getOrNull().orEmpty().associate { it.card to it.suspended }
            if (!isSameQuery || (wanted != null && found != null)) list.requestScrollToItem(top)
            if (target == wanted) target = null
        }
    }

    private suspend fun read(
        result: BrowseResult,
        place: Int,
    ): CardDetails? = result.page(place, 1).getOrNull()?.firstOrNull()

    // --- the card at hand

    /** Its row, which has it even while [chosen] is still being read. */
    var at by mutableStateOf<Int?>(null)
        private set
    var chosen by mutableStateOf<CardDetails?>(null)
        private set

    /** Someone picked it, so a phone shows its sheet; wider views show the first card unasked. */
    var isOpen by mutableStateOf(false)
        private set

    /** A card to go to as soon as the list is read. */
    private var target by mutableStateOf<CardId?>(null)

    /** Where a range begins. */
    private var anchor = 0
    private var reading: Job? = null

    fun choose(place: Int) {
        val size = view?.size ?: return
        if (size == 0) return
        val to = place.coerceIn(0, size - 1)
        marks = emptyMap()
        anchor = to
        isOpen = true
        goTo(to)
    }

    private fun goTo(place: Int) {
        val view = view ?: return
        at = place
        reading?.cancel()
        val row = view.row(place)
        if (row != null) {
            chosen = row
        } else {
            reading = scope.launch { read(view.result, place)?.let { chosen = it } }
        }
    }

    fun close() {
        isOpen = false
    }

    /** Looks at one card, wherever the list was. */
    fun show(card: CardId) {
        search.setTextAndPlaceCursorAtEnd("")
        status = null
        prefer(card)
        isOpen = true
    }

    /** Makes [card] the one at hand when the list is shown next, if it is in it. */
    fun prefer(card: CardId) {
        target = card
        marks = emptyMap()
        isOpen = false
    }

    // --- several cards

    /** The cards selected together, and whether each is suspended. Empty while there is just the one. */
    var marks by mutableStateOf<Map<CardId, Boolean>>(emptyMap())
        private set

    /** Adds or takes away one card. With a pointer a selection of one is simply the card at hand. */
    fun toggle(
        place: Int,
        card: CardDetails,
        byTouch: Boolean,
    ) {
        val before =
            if (marks.isEmpty() && !byTouch) listOfNotNull(chosen).associate { it.mark } else marks
        val id = card.card.id
        val after = if (id in before) before - id else before + card.mark
        marks = if (after.size == 1 && !byTouch) emptyMap() else after
        anchor = place
        isOpen = !byTouch
        if (marks.isNotEmpty() || !byTouch) goTo(place)
    }

    private val CardDetails.mark get() = card.id to card.suspended

    /** Selects from where the selection began up to [place]. */
    fun extendTo(place: Int) {
        val view = view ?: return
        val to = place.coerceIn(0, maxOf(0, view.size - 1))
        goTo(to)
        mark(view, minOf(anchor, to)..maxOf(anchor, to))
    }

    fun markAll() {
        val view = view ?: return
        mark(view, 0..<view.size)
    }

    private var marking: Job? = null

    private fun mark(
        view: BrowseView,
        places: IntRange,
    ) {
        marking?.cancel()
        marking =
            scope.launch {
                val found = view.result.marks(places)
                if (app.report(found)) {
                    val all = found.getOrNull().orEmpty()
                    marks = if (all.size < 2) emptyMap() else all.associate { it.card to it.suspended }
                }
            }
    }

    /** What is being asked about them. */
    var question by mutableStateOf<BrowseQuestion?>(null)

    fun clearMarks() {
        marking?.cancel()
        question = null
        marks = emptyMap()
    }

    // --- by keyboard

    /** Moves by [rows], or as far as the list goes. */
    fun move(
        rows: Int,
        extending: Boolean,
    ) {
        val view = view ?: return
        if (view.size == 0) return
        val to = ((at ?: 0) + rows.toLong()).coerceIn(0, view.size - 1L).toInt()
        if (extending) extendTo(to) else choose(to)
        val shown = list.layoutInfo.visibleItemsInfo
        if (shown.isEmpty()) return
        val whole = wholeRows
        when {
            to <= shown.first().index -> list.requestScrollToItem(to)
            to > shown.first().index + whole - 1 -> list.requestScrollToItem(maxOf(0, to - whole + 1))
        }
    }

    /** The rows that fit the list, for going a page at a time. */
    val wholeRows: Int
        get() =
            list.layoutInfo.let { info ->
                val row = info.visibleItemsInfo.firstOrNull()?.size ?: return 1
                val window = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
                maxOf(1, window / row)
            }

    // --- changes

    /** What a change is about: the cards selected together, or else the one at hand. */
    private val targets: Map<CardId, Boolean> get() =
        marks.ifEmpty {
            listOfNotNull(chosen).associate { it.mark }
        }
    val count: Int get() = targets.size

    /** Some of them are not suspended, so suspending is what is offered. */
    val suspends: Boolean get() = targets.values.any { !it }

    private val notes: List<NoteId> get() = targets.keys.map { it.note }.distinct()

    fun suspendOrNot() {
        val suspend = suspends
        change(Command.SetSuspended(targets.keys.toList(), suspend)) { Wording.cardsSuspended(it, suspend) }
    }

    fun delete() = change(Command.DeleteCards(targets.keys.toList()), Wording::cardsDeleted)

    fun moveTo(
        deck: DeckId,
        name: String,
    ) = change(Command.MoveNotes(notes, deck)) { Wording.cardsMoved(it, name) }

    fun addTag(tag: String) = change(Command.AddTag(notes, tag)) { Wording.cardsTagged(it, tag.trim()) }

    private fun change(
        command: Command,
        done: (Int) -> String,
    ) {
        if (targets.isEmpty()) return
        isOpen = false
        clearMarks()
        app.run(command) { done(it.cards.size) }
    }

    suspend fun tags(): List<String> =
        app.collection
            .tags()
            .getOrNull()
            .orEmpty()

    // --- kept by the system while the app is away

    internal fun kept(): List<String> =
        listOf(
            search.text.toString(),
            status?.name.orEmpty(),
            sort.name,
            isDescending.toString(),
            isOpen.toString(),
            chosen
                ?.card
                ?.id
                ?.let { "${it.note.value} ${it.ord}" }
                .orEmpty(),
        )

    internal fun restore(kept: List<String>) {
        // Only the interface was made again.
        if (view != null || target != null) return
        search.setTextAndPlaceCursorAtEnd(kept[0])
        status = kept[1].takeIf { it.isNotEmpty() }?.let(CardStatus::valueOf)
        sort = BrowseSort.valueOf(kept[2])
        isDescending = kept[3].toBoolean()
        if (kept[5].isNotEmpty()) {
            val (note, ord) = kept[5].split(' ')
            target = CardId(NoteId(Uuid.parse(note)), ord.toInt())
            isOpen = kept[4].toBoolean()
        }
    }

    private companion object {
        /** After the last letter, before looking. */
        val TYPING = 120.milliseconds

        /** Rows read above and below those in sight. */
        const val AROUND = 60

        /** Shown above a card that the list goes to. */
        const val LINES_ABOVE = 3
    }
}
