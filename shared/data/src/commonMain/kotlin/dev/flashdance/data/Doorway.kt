package dev.flashdance.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Everything that uses the database goes in and out here. SQLite takes the whole app down when a file is
 * closed while a statement runs on it, so closing waits until nobody is inside.
 */
internal class Doorway {
    private data class State(
        val inside: Int = 0,
        val isClosed: Boolean = false,
    )

    private val state = MutableStateFlow(State())

    /** On a thread of its own choice, so that whoever waits in [close] never keeps [block] from ending. */
    suspend fun <T> pass(block: suspend () -> T): T =
        withContext(Dispatchers.Default) {
            state.update {
                // What was begun may go on, and pass here again.
                if (it.isClosed && it.inside == 0) throw ClosedCollection()
                it.copy(inside = it.inside + 1)
            }
            try {
                block()
            } finally {
                state.update { it.copy(inside = it.inside - 1) }
            }
        }

    /** When this returns nobody is inside, and nobody comes in any more. */
    suspend fun close() {
        state.update { it.copy(isClosed = true) }
        state.first { it.inside == 0 }
    }
}

/** Whoever still asks a closed collection for something has nobody left to tell: it just ends. */
internal class ClosedCollection : CancellationException("The collection is closed")
