package dev.flashdance.data

import dev.flashdance.core.CardId
import dev.flashdance.core.CardState
import dev.flashdance.core.Command
import dev.flashdance.core.DeckCounts
import dev.flashdance.core.Grade
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Turn
import dev.flashdance.core.UndoStack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

data class StudyState(
    val turn: Turn,
    /** The card to show, when it is a card's turn. */
    val card: CardDetails?,
    /** What each grade would make of it, for the buttons. */
    val choices: Map<Grade, CardState>,
    val left: DeckCounts,
    /** Out of a hundred. */
    val progress: Int,
    /** Once done: the first day with another review. */
    val nextDue: LocalDate?,
    val now: Instant,
    /** The study day. */
    val today: LocalDate,
)

/**
 * Studying [scope] from start to finish. All of it can be made again from the collection, given the
 * same [since], so the system may end the app at any time. What is on screen beyond this, whether the
 * answer is shown, belongs to the view.
 */
class StudySession(
    private val collection: FlashdanceCollection,
    private val scope: StudyScope,
    /** When the session began; keep it to take the session up again. */
    val since: Instant,
) {
    private val oneAtATime = Mutex()
    private lateinit var session: Session

    /** The collection's revision that [session] is in step with. */
    private var seen = -1L

    private val states = MutableStateFlow<StudyState?>(null)

    /** Null until [refresh] has first run. */
    val state: StateFlow<StudyState?> = states.asStateFlow()

    /** Makes the queue again, keeping the card on screen if it is still to be studied. */
    suspend fun refresh(): Outcome<Unit> =
        oneAtATime.withLock {
            rebuild(
                states.value
                    ?.card
                    ?.card
                    ?.id,
            )
        }

    /** Runs for as long as the session is shown, and takes in what other views and devices change. */
    suspend fun follow() {
        collection.revision.collect { revision ->
            oneAtATime.withLock {
                if (revision > seen) {
                    rebuild(
                        states.value
                            ?.card
                            ?.card
                            ?.id,
                    )
                }
            }
        }
    }

    /** When this returns success the answer is on the disk and [state] shows the next card. */
    suspend fun answer(
        grade: Grade,
        tookMs: Int,
    ): Outcome<Unit> =
        oneAtATime.withLock {
            val card =
                states.value
                    ?.card
                    ?.card
                    ?.id ?: return@withLock Outcome.Success(Unit)
            when (val outcome = collection.run(Command.Answer(card, grade, tookMs))) {
                is Outcome.Success -> {
                    val after = outcome.value.review!!.after
                    if (collection.clock.now() >= session.at.dayEnds ||
                        collection.revision.value != seen + 1
                    ) {
                        rebuild(null)
                    } else {
                        seen++
                        session =
                            session.copy(queue = session.queue.answered(card, after, session.at.dayEnds))
                        show()
                    }
                }
                is Outcome.Failure -> outcome
                // Deleted meanwhile, by another view or device: go on without it.
                is Outcome.No -> rebuild(null).then(outcome)
            }
        }

    suspend fun suspendCard(): Outcome<Unit> =
        oneAtATime.withLock {
            val card =
                states.value
                    ?.card
                    ?.card
                    ?.id ?: return@withLock Outcome.Success(Unit)
            when (val outcome = collection.run(Command.SetSuspended(listOf(card), true))) {
                is Outcome.Success -> rebuild(null)
                is Outcome.Failure -> outcome
                is Outcome.No -> rebuild(null).then(outcome)
            }
        }

    /** Takes back the last change and returns to its card. Gives what was taken back, if anything. */
    suspend fun undo(): Outcome<UndoStack.Entry?> =
        oneAtATime.withLock {
            val outcome = collection.undo()
            val pinned =
                when (val command = outcome.getOrNull()?.command) {
                    is Command.Answer -> command.card
                    is Command.SetSuspended -> command.cards.singleOrNull()
                    else ->
                        states.value
                            ?.card
                            ?.card
                            ?.id
                }
            val rebuilt = rebuild(pinned)
            if (rebuilt is Outcome.Failure) rebuilt else outcome
        }

    private suspend fun rebuild(pinned: CardId?): Outcome<Unit> {
        // Read first: a change that lands meanwhile makes the queue again once more, which is harmless.
        val revision = collection.revision.value
        return when (val outcome = collection.session(scope, since)) {
            is Outcome.Success -> {
                val queue = outcome.value.queue.copy(pinned = pinned)
                session = outcome.value.copy(queue = queue)
                seen = revision
                show()
            }
            is Outcome.Failure -> outcome
            is Outcome.No -> outcome
        }
    }

    private suspend fun show(): Outcome<Unit> {
        val at = session.settings.days.moment(collection.clock)
        val turn = session.queue.next(at.now, session.settings.learnAhead)
        val card =
            if (turn is Turn.Show) {
                when (val outcome = collection.card(turn.card)) {
                    is Outcome.Success -> outcome.value
                    is Outcome.Failure -> return outcome
                    is Outcome.No -> return outcome
                }
            } else {
                null
            }
        val scheduler = collection.scheduler(session.settings)
        states.value =
            StudyState(
                turn = turn,
                card = card,
                choices =
                    if (card == null) {
                        emptyMap()
                    } else {
                        Grade.entries.associateWith {
                            scheduler.next(card.card.state, it, at, card.card.id.seed)
                        }
                    },
                left = session.queue.counts,
                progress = session.queue.progress,
                nextDue = if (turn == Turn.Done) collection.nextDue(scope).getOrNull() else null,
                now = at.now,
                today = at.day,
            )
        return Outcome.Success(Unit)
    }
}

private fun Outcome<Unit>.then(reason: Outcome<Unit>): Outcome<Unit> =
    if (this is Outcome.Failure) this else reason
