package dev.flashdance.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.flashdance.core.Grade
import dev.flashdance.ui.browse.BrowseModel
import dev.flashdance.ui.study.StudyModel

/**
 * The keys of the whole window, on the desktop and on a tablet with a keyboard. A field or a button that
 * has the focus takes the keys it knows first, so none of these fire while someone types.
 */
internal class Shortcuts(
    private val platform: FlashdancePlatform,
    private val study: StudyModel?,
    private val browse: BrowseModel?,
    private val onGo: (Place) -> Unit,
    private val onOpen: (Place) -> Unit,
    private val onSearch: () -> Unit,
    private val onUndo: () -> Unit,
    private val onZoom: (Int) -> Unit,
    private val onDebug: () -> Unit,
) {
    fun handle(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) {
            held.remove(event.key)
            return false
        }
        // A key held down repeats. An answer has to be given on purpose.
        val repeated = !held.add(event.key)
        // With both, it is one of the system's, such as a Mac's Ctrl+Cmd+F for the full screen.
        val command =
            if (platform.usesCommandKey) {
                event.isMetaPressed && !event.isCtrlPressed
            } else {
                event.isCtrlPressed && !event.isMetaPressed
            }
        return when {
            event.isAltPressed -> false
            command -> withCommand(event)
            event.isCtrlPressed || event.isMetaPressed -> false
            study != null -> studying(study, event.key, repeated)
            browse != null -> browsing(browse, event, repeated)
            else -> false
        }
    }

    private fun withCommand(event: KeyEvent): Boolean {
        when (event.key) {
            Key.One -> onGo(Place.Decks)
            Key.Two -> onGo(Place.Browse)
            Key.F -> onSearch()
            Key.A -> if (browse != null) browse.markAll() else return false
            Key.Three -> onGo(Place.Statistics)
            Key.Comma -> onGo(Place.Settings)
            Key.Four, Key.N -> onGo(Place.Add)
            Key.Z -> if (event.isShiftPressed) return false else onUndo()
            Key.Equals, Key.Plus, Key.NumPadAdd -> if (platform.zooms) onZoom(1)
            Key.Minus, Key.NumPadSubtract -> if (platform.zooms) onZoom(-1)
            Key.Zero, Key.NumPad0 -> if (platform.zooms) onZoom(0)
            Key.D -> if (platform.debug && event.isShiftPressed) onDebug() else return false
            else -> return false
        }
        return true
    }

    private fun studying(
        study: StudyModel,
        key: Key,
        repeated: Boolean,
    ): Boolean {
        val grade =
            when (key) {
                Key.One, Key.NumPad1 -> Grade.AGAIN
                Key.Two, Key.NumPad2 -> Grade.HARD
                Key.Three, Key.NumPad3 -> Grade.GOOD
                Key.Four, Key.NumPad4 -> Grade.EASY
                else -> null
            }
        when {
            grade != null -> if (!repeated) study.answer(grade)
            key == Key.Spacebar || key == Key.Enter || key == Key.NumPadEnter ->
                if (!repeated) {
                    if (study.view.value?.revealed == true) study.answer(Grade.GOOD) else study.reveal()
                }
            key == Key.S -> if (!repeated) study.suspendCard()
            key == Key.R -> if (!repeated) study.playAgain()
            key == Key.E -> study.note?.let { onOpen(Place.Edit(it)) }
            else -> return false
        }
        return true
    }

    private fun browsing(
        browse: BrowseModel,
        event: KeyEvent,
        repeated: Boolean,
    ): Boolean {
        val shift = event.isShiftPressed
        // The desktop offers the key of a letter to the field and then, though it was typed there, to us.
        if (browse.isTyping && (event.key == Key.E || event.key == Key.S)) return false
        when (event.key) {
            Key.DirectionUp -> browse.move(-1, shift)
            Key.DirectionDown -> browse.move(1, shift)
            Key.PageUp -> browse.move(-browse.wholeRows, shift)
            Key.PageDown -> browse.move(browse.wholeRows, shift)
            Key.MoveHome -> browse.move(-Int.MAX_VALUE, shift)
            Key.MoveEnd -> browse.move(Int.MAX_VALUE, shift)
            Key.Enter, Key.NumPadEnter, Key.E ->
                browse.chosen?.takeIf { !repeated && browse.marks.isEmpty() }?.let {
                    onOpen(Place.Edit(it.card.id.note))
                }
            Key.Delete -> if (!repeated) browse.delete()
            // The key a Mac's keyboard calls delete.
            Key.Backspace -> if (platform.usesCommandKey && !repeated) browse.delete() else return false
            Key.S -> if (!repeated) browse.suspendOrNot()
            else -> return false
        }
        return true
    }

    private companion object {
        /** Outlives one set of shortcuts, which are made again whenever the view changes. */
        val held = mutableSetOf<Key>()
    }
}

/** Escape goes back wherever the system's own back gesture would, and does nothing where that would leave. */
internal class EscapeKey : NavigationEventInput() {
    private var somewhereToGo = false

    override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
        somewhereToGo = hasEnabledHandlers
    }

    fun handle(event: KeyEvent): Boolean {
        val pressed = event.key == Key.Escape && event.type == KeyEventType.KeyDown && somewhereToGo
        if (pressed) dispatchOnBackCompleted()
        return pressed
    }
}

@Composable
internal fun rememberEscapeKey(): EscapeKey {
    val escape = remember { EscapeKey() }
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    DisposableEffect(dispatcher) {
        dispatcher?.addInput(escape)
        onDispose { dispatcher?.removeInput(escape) }
    }
    return escape
}
