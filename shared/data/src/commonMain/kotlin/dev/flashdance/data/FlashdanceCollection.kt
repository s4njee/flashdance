package dev.flashdance.data

import androidx.room3.withReadTransaction
import dev.flashdance.core.Card
import dev.flashdance.core.CardId
import dev.flashdance.core.CardPhase
import dev.flashdance.core.CardState
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Change
import dev.flashdance.core.Clock
import dev.flashdance.core.CollectionStore
import dev.flashdance.core.Command
import dev.flashdance.core.DailyLimits
import dev.flashdance.core.Deck
import dev.flashdance.core.DeckCounts
import dev.flashdance.core.DeckId
import dev.flashdance.core.DeckTree
import dev.flashdance.core.Done
import dev.flashdance.core.Editor
import dev.flashdance.core.HardCard
import dev.flashdance.core.HeatWeek
import dev.flashdance.core.Heatmap
import dev.flashdance.core.Merger
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteId
import dev.flashdance.core.QueuedCard
import dev.flashdance.core.Scheduler
import dev.flashdance.core.SearchText
import dev.flashdance.core.Sm2
import dev.flashdance.core.Stamp
import dev.flashdance.core.Statistics
import dev.flashdance.core.StudyMoment
import dev.flashdance.core.StudyQueue
import dev.flashdance.core.StudyScope
import dev.flashdance.core.StudySettings
import dev.flashdance.core.SyncStore
import dev.flashdance.core.SyncedStorage
import dev.flashdance.core.Tags
import dev.flashdance.core.UndoStack
import dev.flashdance.core.Wording
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

data class DeckListing(
    val deck: Deck,
    /** Shown indented under this deck. */
    val parent: DeckId?,
    /** To study today, with the decks inside it. */
    val counts: DeckCounts,
    /** All its cards, with the decks inside it. */
    val cards: Int,
)

data class DecksToday(
    val decks: List<DeckListing>,
    val total: DeckCounts,
    val cards: Int,
    val reviewedToday: Int,
)

/** A note with its cards, for the form that edits it. */
data class NoteDetails(
    val id: NoteId,
    val content: NoteContent,
    val cards: List<Card>,
) {
    /** The cards that have been studied and that the note would not make any more if it said [content]. */
    fun studiedCardsLost(content: NoteContent): List<Card> {
        val places = content.tidied().places
        return cards.filter { it.id.ord !in places && it.state != CardState.NEW }
    }
}

/** A study queue made from the collection as it is now. */
data class Session(
    val queue: StudyQueue,
    val at: StudyMoment,
    val settings: StudySettings,
)

/**
 * The person's cards: what the apps use. Every change goes through [run]; everything shown comes from a
 * [Flow] that gives the new state after each change and when a new day begins. It is the only writer of
 * its file.
 */
class FlashdanceCollection internal constructor(
    internal val database: FlashdanceDatabase,
    internal val clock: Clock,
    newId: () -> Uuid = Uuid::generateV7,
    internal val scheduler: (StudySettings) -> Scheduler = { Sm2(it) },
) {
    private val editor = Editor(clock, newId, scheduler)
    private val storage = RoomStorage(database)
    private val queries = database.queries()
    private val doorway = Doorway()
    private val browser = Browser(database, doorway)

    private suspend fun <T> access(block: suspend () -> T): Outcome<T> = attempt { doorway.pass(block) }

    /** Goes up with every change, whoever made it. */
    private val revisions = MutableStateFlow(0L)
    val revision: StateFlow<Long> = revisions.asStateFlow()

    // --- changing

    private val oneAtATime = Mutex()
    private val undos = MutableStateFlow(UndoStack())

    /** What [undo] would take back, for the button and its message. */
    val undoable: Flow<UndoStack.Entry?> = undos.mapNullable { it.last }

    /** The number of the last change that was made; see [UndoStack.Entry.number]. */
    val lastChange: Long get() = undos.value.made

    /** Carries out [command] in one transaction. When this returns [Outcome.Success] it is on the disk. */
    suspend fun run(command: Command): Outcome<Done> =
        oneAtATime.withLock {
            commit(command).also { outcome ->
                outcome.getOrNull()?.undo?.let { undo -> undos.update { it.push(command, undo) } }
            }
        }

    /** Takes back the last change. Null when there is none, or when it cannot be taken back any more. */
    suspend fun undo(): Outcome<UndoStack.Entry?> =
        oneAtATime.withLock {
            val entry = undos.value.last ?: return@withLock Outcome.Success(null)
            when (val outcome = commit(entry.undo)) {
                is Outcome.Success -> {
                    undos.update { it.pop() }
                    Outcome.Success(entry)
                }
                is Outcome.No -> {
                    undos.update { it.pop() }
                    outcome
                }
                // Still possible once the disk has room again.
                is Outcome.Failure -> outcome
            }
        }

    private suspend fun commit(command: Command): Outcome<Done> =
        access { storage.write { editor.run(this, command) } }.also {
            if (it is Outcome.Success) changedByUs()
        }

    // --- exporting and importing

    /** Lets [block] see one moment of the whole collection, which others may go on changing. */
    suspend fun <T> reading(block: suspend SyncStore.() -> T): Outcome<T> = access { storage.look(block) }

    /**
     * Puts in what [changes] hands over, in one transaction: when it throws or is cancelled, nothing was
     * changed. Of two versions of a row the later one stays. Devices this one syncs with are told. What
     * [undo] then gives, if anything, takes it back.
     */
    suspend fun merge(
        undo: () -> Command? = { null },
        changes: suspend CollectionStore.(take: suspend (List<Change>) -> Unit) -> Unit,
    ): Outcome<Unit> =
        oneAtATime.withLock {
            access {
                storage.write {
                    val merger = Merger(this)
                    changes { merger.apply(it) }
                }
            }.also {
                if (it is Outcome.Success) {
                    undo()?.let { back -> undos.update { it.push(Command.Import(emptyList()), back) } }
                    changedByUs()
                }
            }
        }

    private fun changedByUs() {
        changed()
        changesHere.update { it + 1 }
    }

    private val changesHere = MutableStateFlow(0L)

    /** Goes up with every change made on this device, which others are then to be told of. */
    val changedHere: StateFlow<Long> = changesHere.asStateFlow()

    /**
     * For sync only, which unlike everything else here is told of failures by exceptions. It never comes
     * between a change and its commit.
     */
    val synced: SyncedStorage =
        object : SyncedStorage {
            override suspend fun <T> sync(block: suspend SyncStore.() -> T): T =
                oneAtATime.withLock {
                    val done = doorway.pass { storage.sync(block) }
                    if (done.cleared) undos.update { it.cleared() }
                    if (done.changed) changed()
                    done.value
                }

            override suspend fun <T> look(block: suspend SyncStore.() -> T): T =
                doorway.pass { storage.look(block) }
        }

    private fun changed() = revisions.update { it + 1 }

    // --- reading

    private val problems = MutableStateFlow<Problem?>(null)

    /** Set when something could not be read; the flows then keep what they last gave. */
    val problem: StateFlow<Problem?> = problems.asStateFlow()

    private fun <T : Any> live(read: suspend () -> T): Flow<T> =
        combine(revisions, days()) { _, _ -> }
            .conflate()
            .mapNotNull {
                when (val outcome = access { database.withReadTransaction { read() } }) {
                    is Outcome.Success -> outcome.value.also { problems.value = null }
                    is Outcome.Failure -> null.also { problems.value = outcome.problem }
                    is Outcome.No -> null
                }
            }.distinctUntilChanged()

    /**
     * The study day, again whenever it changes. It looks at the clock every minute, because a long wait
     * does not count the time a device sleeps and the person may change the time zone.
     */
    private fun days() =
        flow {
            while (true) {
                val at = moment()
                emit(at.day)
                delay((at.dayEnds - at.now).coerceIn(1.seconds, 1.minutes))
            }
        }.distinctUntilChanged()

    private suspend fun moment(): StudyMoment = readSettings().days.moment(clock)

    private suspend fun readSettings(): StudySettings =
        access { database.rows().settings() }.getOrNull().orEmpty().let { rows ->
            StudySettings.fromRows(rows.associate { it.key to it.value })
        }

    fun settings(): Flow<StudySettings> = live { readSettings() }

    /** The study day, which begins some hours after midnight. */
    fun today(): Flow<LocalDate> = live { moment().day }

    fun decks(): Flow<DecksToday> = live { readDecks(moment()) }

    private class Counted(
        val tree: DeckTree,
        val limits: DailyLimits,
        val waiting: Map<DeckId, DeckCounts>,
        val sizes: Map<DeckId, Int>,
        /** In all decks, or in [decks] only. */
        val byStatus: (decks: Set<DeckId>?) -> Map<CardStatus, Int>,
    )

    private suspend fun count(
        at: StudyMoment,
        settings: StudySettings,
    ): Counted {
        val rows = queries.deckCounts(at.day.code, at.dayEnds.epochSeconds)
        val byDeck = rows.groupBy { DeckId(it.deckId) }
        val tree = DeckTree(database.rows().decks().map { it.deck() }, byDeck.keys)
        return Counted(
            tree = tree,
            limits = DailyLimits(tree, settings, answered(at)),
            waiting =
                byDeck.mapValues { (_, counts) ->
                    fun due(status: CardStatus) = counts.find { it.status == status.code }?.due ?: 0
                    DeckCounts(due(CardStatus.NEW), due(CardStatus.LEARNING), due(CardStatus.REVIEW))
                },
            sizes = byDeck.mapValues { (_, counts) -> counts.sumOf { it.total } },
            byStatus = { decks ->
                val counts = if (decks == null) rows else rows.filter { DeckId(it.deckId) in decks }
                CardStatus.entries.associateWith { status ->
                    counts.filter { it.status == status.code }.sumOf { it.total }
                }
            },
        )
    }

    private suspend fun answered(at: StudyMoment): Map<DeckId, DeckCounts> =
        queries.answered(at.day.code).groupBy { DeckId(it.deckId) }.mapValues { (_, rows) ->
            fun before(phase: CardPhase) = rows.find { it.phaseBefore == phase.code }?.answers ?: 0
            DeckCounts(new = before(CardPhase.NEW), review = before(CardPhase.REVIEW))
        }

    private suspend fun readDecks(at: StudyMoment): DecksToday {
        val counted = count(at, readSettings())
        val counts = counted.limits.counts(counted.waiting)
        return DecksToday(
            decks =
                counted.tree.ordered.map { deck ->
                    DeckListing(
                        deck = deck,
                        parent = counted.tree.parentOf(deck.id),
                        counts = counts.getValue(deck.id),
                        cards = counted.tree.family(deck.id).sumOf { counted.sizes[it] ?: 0 },
                    )
                },
            total = counted.limits.total(counted.waiting),
            cards = counted.sizes.values.sum(),
            reviewedToday = reviewedOn(at),
        )
    }

    private suspend fun reviewedOn(at: StudyMoment): Int =
        queries.reviewDays(at.day.code).find { it.day == at.day.code }?.reviews ?: 0

    /** The figures of [scope]: a deck counts with those inside it, and one that is gone as all decks. */
    fun statistics(
        forecastDays: Int,
        scope: StudyScope = StudyScope.All,
    ): Flow<Statistics> =
        live {
            val at = moment()
            val counted = count(at, readSettings())
            val one = (scope as? StudyScope.One)?.deck?.takeIf { counted.tree[it] != null }
            val decks = one?.let { counted.tree.family(it).toSet() }
            val ids = decks?.map { it.value }
            val mature = Statistics.MATURE_DAYS
            val ease = if (ids == null) queries.ease(mature) else queries.easeIn(ids, mature)
            val most = Statistics.HARDEST
            val hardest = if (ids == null) queries.hardest(most) else queries.hardestIn(ids, most)
            val due = if (ids == null) queries.dueByDay() else queries.dueByDayIn(ids)
            val notes = queries.notes(hardest.map { it.noteId }.distinct()).associateBy { it.id }
            Statistics(
                toStudy =
                    if (one == null) {
                        counted.limits.total(counted.waiting).total
                    } else {
                        counted.limits
                            .counts(counted.waiting)
                            .getValue(one)
                            .total
                    },
                reviewedToday =
                    if (ids == null) {
                        reviewedOn(at)
                    } else {
                        queries.answered(at.day.code).filter { it.deckId in ids }.sumOf { it.answers }
                    },
                mature = ease.mature,
                averageEase = Statistics.averageEase(ease.easeSum, ease.cards),
                forecast =
                    Statistics.forecast(
                        due.associate { dayOf(it.day) to it.reviews },
                        at.day,
                        forecastDays,
                    ),
                byStatus = counted.byStatus(decks),
                hardest =
                    hardest.mapNotNull { row ->
                        notes[row.noteId]?.let {
                            HardCard(
                                CardId(NoteId(row.noteId), row.ord),
                                Wording.listed(it.content(), row.ord),
                                row.lapses,
                                row.ease,
                            )
                        }
                    },
            )
        }

    /** How many cards there will be to study at each of [moments] if none is studied before then. */
    suspend fun outlook(moments: List<Instant>): Outcome<List<Int>> =
        access {
            database.withReadTransaction {
                val settings = readSettings()
                moments.map {
                    val at = settings.days.momentAt(it, clock.zone())
                    val counted = count(at, settings)
                    counted.limits.total(counted.waiting).total
                }
            }
        }

    fun heatmap(weeks: Int): Flow<List<HeatWeek>> =
        live {
            val today = moment().day
            val days = queries.reviewDays(Heatmap.firstDay(today, weeks).code)
            Heatmap.of(days.associate { dayOf(it.day) to it.reviews }, today, weeks)
        }

    // --- studying

    /**
     * What is left to study in [scope]. [since] is when the session began: cards finished after it count
     * towards its progress, so a session the system ended can be taken up where it was.
     */
    suspend fun session(
        scope: StudyScope,
        since: Instant,
    ): Outcome<Session> =
        access {
            database.withReadTransaction {
                val settings = readSettings()
                val at = settings.days.moment(clock)
                val dayEnds = at.dayEnds.epochSeconds
                val tree = readTree()
                val limits = DailyLimits(tree, settings, answered(at))
                val decks = tree.covered(scope)
                val ids = decks.map { it.value }
                val reviews =
                    decks.flatMap {
                        queries.dueReviews(
                            it.value,
                            at.day.code,
                            limits.left(it).review,
                        )
                    }
                val new = decks.flatMap { queries.newCards(it.value, limits.left(it).new) }
                val queue =
                    StudyQueue.of(
                        learning = queries.learning(ids, dayEnds).map { it.queued() },
                        reviews =
                            reviews
                                .sortedWith(compareBy({ it.dueDate }, { it.queued().id }))
                                .map { it.queued() },
                        new =
                            new
                                .sortedWith(
                                    compareBy({ it.position }, { it.queued().id }),
                                ).map { it.queued() },
                        limits = limits,
                    )
                val from = settings.days.dayOf(since, clock.zone())
                val done = queries.finished(ids, from.code, Stamp.at(since, 0).time, dayEnds)
                Session(queue.copy(done = done), at, settings)
            }
        }

    /** The first day after today with a review in [scope]. */
    suspend fun nextDue(scope: StudyScope): Outcome<LocalDate?> =
        access {
            val decks = readTree().covered(scope).map { it.value }
            queries.nextDue(decks, moment().day.code)?.let(::dayOf)
        }

    private suspend fun readTree(): DeckTree =
        DeckTree(database.rows().decks().map { it.deck() }, queries.decksInUse().map(::DeckId).toSet())

    // --- single cards

    /** Null when the card has been deleted. */
    suspend fun card(id: CardId): Outcome<CardDetails?> =
        access {
            database.withReadTransaction {
                val card = database.rows().cardsOf(listOf(id.note.value)).find { it.ord == id.ord && it.live }
                val note = card?.let { database.rows().notes(listOf(it.noteId)).firstOrNull() }
                val deck = database.rows().decks().find { it.id == card?.deckId }
                if (note == null) null else CardDetails(card.card(), note.content(), deck?.name.orEmpty())
            }
        }

    /** Null when the note has been deleted. */
    suspend fun note(id: NoteId): Outcome<NoteDetails?> =
        access {
            database.withReadTransaction {
                val note =
                    database
                        .rows()
                        .notes(listOf(id.value))
                        .firstOrNull()
                        ?.takeIf { !it.deleted }
                val cards =
                    database
                        .rows()
                        .cardsOf(listOf(id.value))
                        .filter { it.live }
                        .map { it.card() }
                note?.let { NoteDetails(id, it.content(), cards) }
            }
        }

    /** Those of [cards] that are still there, as they are now. */
    suspend fun marks(cards: Collection<CardId>): Outcome<List<Mark>> =
        access {
            val wanted = cards.toSet()
            wanted
                .map { it.note.value }
                .distinct()
                .chunked(AT_ONCE)
                .flatMap { notes -> queries.marksOfNotes(notes).map { it.mark() } }
                .filter { it.card in wanted }
        }

    /** The name of the deck that already holds a note with this front, apart from [except]. */
    suspend fun duplicateOf(
        front: String,
        except: NoteId? = null,
    ): Outcome<String?> =
        access {
            val twin = twin(front, except) ?: return@access null
            database
                .rows()
                .decks()
                .find { it.id == twin.deckId }
                ?.name
        }

    /** The notes that already have one of [fronts], by that front. */
    suspend fun twins(fronts: Collection<String>): Outcome<Map<String, Twin>> =
        access {
            database.withReadTransaction {
                buildMap {
                    fronts.distinct().forEach { front ->
                        twin(front, null)?.let { put(front, Twin(NoteId(it.id), it.content())) }
                    }
                }
            }
        }

    private suspend fun twin(
        front: String,
        except: NoteId?,
    ): NoteRow? {
        val text = SearchText.fold(front.trim())
        if (text.isEmpty()) return null
        val label = SearchText.fold(front.trim().replace("[[", "").replace("]]", ""))
        return listOf(text, label)
            .map { it.take(SearchText.SORTED) }
            .distinct()
            .flatMap { queries.notesStarting(it) }
            .find { it.id != except?.value && SearchText.fold(it.front) == text }
    }

    /** Every tag in use, for completion. */
    suspend fun tags(): Outcome<List<String>> =
        access { Tags.split(queries.tags().joinToString(" ")).sortedBy { it.lowercase() } }

    // --- browsing

    suspend fun browse(query: BrowseQuery): Outcome<BrowseResult> =
        access { database.withReadTransaction { browser.find(query, readTree(), queries.cardCount()) } }

    /** Where [card] stands in [result], to keep it selected when the query changes. */
    suspend fun placeIn(
        result: BrowseResult,
        card: CardId,
    ): Outcome<Int?> = access { browser.numberOf(card)?.let(result::placeOf) }

    // --- the file

    /** Names the collection itself; every device that syncs it has the same. */
    suspend fun id(): Outcome<String> =
        access { database.rows().meta(MetaRow.COLLECTION_ID) ?: throw UnreadableRow("No collection id") }

    /** Waits for whatever is being read or written, and lets nothing begin any more. */
    suspend fun close() {
        doorway.close()
        database.close()
    }
}

private fun QueuedRow.queued() =
    QueuedCard(CardId(NoteId(noteId), ord), DeckId(deckId), dueAt?.let(Instant::fromEpochSeconds))

private fun <T, R> StateFlow<T>.mapNullable(transform: (T) -> R): Flow<R> =
    flow { collect { emit(transform(it)) } }.distinctUntilChanged()
