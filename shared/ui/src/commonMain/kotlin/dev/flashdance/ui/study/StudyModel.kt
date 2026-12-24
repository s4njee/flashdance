package dev.flashdance.ui.study

import dev.flashdance.core.Grade
import dev.flashdance.core.Media
import dev.flashdance.core.MediaKind
import dev.flashdance.core.NoteId
import dev.flashdance.core.StudyScope
import dev.flashdance.data.Outcome
import dev.flashdance.data.StudySession
import dev.flashdance.data.StudyState
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.app.Message
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.card_suspended
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** What the Study view shows. */
data class StudyView(
    val state: StudyState,
    val revealed: Boolean,
    val canUndo: Boolean,
    /** Goes up with every card that comes up, also when it is the same one again. */
    val turn: Int,
)

/** One session as the Study view uses it. A second answer waits until the first is on the disk. */
class StudyModel(
    private val app: FlashdanceModel,
    val place: Place.Study,
    private val scope: CoroutineScope,
) {
    private val session = StudySession(app.collection, place.scope, place.since)

    /** Undo here takes back what was done in this session and nothing older. */
    private val before = app.collection.lastChange

    private val views = MutableStateFlow<StudyView?>(null)

    /** Null until the session has been made. */
    val view: StateFlow<StudyView?> = views.asStateFlow()

    private var acting = false
    private var lastUndoable = 0L
    private var shownAt = TimeSource.Monotonic.markNow()

    /** The card whose answer was showing when the system ended the app. */
    private var toReveal: String? = null

    private val jobs =
        listOf(
            scope.launch {
                session.state.filterNotNull().collect { state -> if (!acting) show(state) }
            },
            scope.launch { session.follow() },
            scope.launch {
                app.collection.undoable.collect { last ->
                    val number = last?.number ?: 0
                    lastUndoable = number
                    views.update { it?.copy(canUndo = number > before) }
                }
            },
        )

    /** A change from outside: the card on screen stays as it is unless it is another one now. */
    private suspend fun show(state: StudyState) {
        prepare(state)
        views.update { old ->
            val same =
                old != null &&
                    old.state.card
                        ?.card
                        ?.id == state.card?.card?.id
            if (same) old.copy(state = state) else fresh(old, state)
        }
    }

    /** So that a card comes up with its pictures, and does not move when they are there. */
    private suspend fun prepare(state: StudyState) {
        state.card?.face?.let { app.media?.pictures?.prepare(it) }
    }

    private fun fresh(
        old: StudyView?,
        state: StudyState,
        revealed: Boolean = false,
    ): StudyView {
        val card = state.card?.card?.id
        shownAt = TimeSource.Monotonic.markNow()
        val again = card != null && card.toString() == toReveal
        toReveal = null
        return StudyView(state, revealed || again, lastUndoable > before, (old?.turn ?: 0) + 1)
    }

    /** One thing at a time; whatever is pressed meanwhile is not meant for the next card. */
    private fun act(action: suspend () -> Unit) {
        if (acting) return
        acting = true
        scope.launch {
            try {
                action()
            } finally {
                acting = false
            }
        }
    }

    private suspend fun next(revealed: Boolean = false) {
        val state = session.state.value ?: return
        prepare(state)
        views.update { fresh(it, state, revealed && state.card != null) }
    }

    fun restoreRevealed(card: String) {
        if (views.value == null) toReveal = card
    }

    fun reveal() {
        if (!acting) views.update { if (it?.state?.card == null) it else it.copy(revealed = true) }
    }

    /** The turn whose sounds were played, and whether its answer showed. */
    private var heard: Pair<Int, Boolean>? = null

    /**
     * To be called when a side of a card has come up. Its sounds play once, also if the view is made again.
     */
    suspend fun cameUp(
        turn: Int,
        revealed: Boolean,
    ) {
        if (heard == turn to revealed) return
        heard = turn to revealed
        val media = app.media ?: return
        val face =
            views.value
                ?.state
                ?.card
                ?.face ?: return
        val sounds = (if (revealed) face.answered else face.asked).sounds()
        // Those of the question may still play when the answer has none.
        if (sounds.isNotEmpty() && media.playsByItself()) media.sounds?.play(sounds, isAsked = false)
    }

    /** Plays the sounds of the side that shows again, or the question's when the answer has none. */
    fun playAgain() {
        val view = views.value ?: return
        val face = view.state.card?.face ?: return
        val sounds = face.answered.sounds().takeIf { view.revealed && it.isNotEmpty() } ?: face.asked.sounds()
        if (sounds.isNotEmpty()) app.media?.sounds?.play(sounds, isAsked = true)
    }

    private fun List<Media>.sounds() = filter { it.type.kind == MediaKind.SOUND }

    fun answer(grade: Grade) {
        val view = views.value
        if (view == null || !view.revealed || view.state.card == null) return
        val took = minOf(shownAt.elapsedNow(), LONGEST).inWholeMilliseconds.toInt()
        act {
            app.say(null)
            val outcome = session.answer(grade, took)
            // After a failure the same card waits, its answer still showing, for another try.
            if (app.report(outcome) || outcome is Outcome.No) next()
        }
    }

    fun suspendCard() {
        if (views.value?.state?.card == null) return
        act {
            app.say(null)
            val outcome = session.suspendCard()
            if (app.report(outcome)) app.say(Message(getString(Res.string.card_suspended), undo = true))
            if (outcome !is Outcome.Failure) next()
        }
    }

    /** Goes back to the card the last change was about, with its answer showing. */
    fun undo() {
        if (views.value?.canUndo != true) return
        act {
            app.say(null)
            if (app.report(session.undo())) next(revealed = true)
        }
    }

    /** After a wait or a pause: another card may be due, or another day may have begun. */
    fun refresh() =
        act {
            app.report(session.refresh())
            session.state.value?.let { show(it) }
        }

    /** The note behind the card on screen, for changing it. */
    val note: NoteId? get() =
        views.value
            ?.state
            ?.card
            ?.card
            ?.id
            ?.note

    /** Looks at the card on screen in the list of all cards. */
    fun chooseInBrowse() {
        views.value
            ?.state
            ?.card
            ?.let { app.browse.show(it.card.id) }
    }

    val now get() = app.clock.now()

    val deck: StudyScope get() = place.scope

    fun close() = jobs.forEach { it.cancel() }

    private companion object {
        /** Time beyond this was not spent on the card. */
        val LONGEST = 5.minutes
    }
}
