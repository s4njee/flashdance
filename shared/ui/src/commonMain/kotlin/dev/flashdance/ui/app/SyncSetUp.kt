package dev.flashdance.ui.app

import dev.flashdance.sync.Connecting
import dev.flashdance.sync.Connection
import dev.flashdance.sync.Joining
import dev.flashdance.sync.SyncProblem
import dev.flashdance.sync.Syncing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How far setting up has come. */
sealed interface SyncStep {
    data object Resting : SyncStep

    data class Typing(
        val problem: SyncProblem? = null,
    ) : SyncStep

    data object Trying : SyncStep

    /** Both sides have cards. */
    data class Asking(
        val connection: Connection,
    ) : SyncStep
}

/** From the address of a server to syncing with it. */
class SyncSetUp internal constructor(
    private val syncing: Syncing,
    private val scope: CoroutineScope,
) {
    private val steps = MutableStateFlow<SyncStep>(SyncStep.Resting)
    val step: StateFlow<SyncStep> = steps.asStateFlow()

    private var device = ""

    fun open() {
        steps.value = SyncStep.Typing()
    }

    /** What is under way by then is left to end by itself, and leads nowhere. */
    fun close() {
        steps.value = SyncStep.Resting
    }

    fun connect(
        address: String,
        user: String,
        password: String,
        device: String,
    ) {
        this.device = device.trim()
        trying {
            when (val outcome = syncing.connect(address, user, password)) {
                is Connecting.Failed -> SyncStep.Typing(outcome.problem)
                is Connecting.Done ->
                    if (outcome.connection.isQuestion) {
                        SyncStep.Asking(outcome.connection)
                    } else {
                        begin(outcome.connection, Joining.MERGE)
                    }
            }
        }
    }

    fun choose(joining: Joining) {
        val connection = (steps.value as? SyncStep.Asking)?.connection ?: return
        trying { begin(connection, joining) }
    }

    private suspend fun begin(
        connection: Connection,
        joining: Joining,
    ): SyncStep {
        // Closed meanwhile: nothing has been changed yet, and nothing is.
        if (steps.value != SyncStep.Trying) return SyncStep.Resting
        val problem = syncing.begin(connection, device, joining)
        return if (problem == null) SyncStep.Resting else SyncStep.Typing(problem)
    }

    private fun trying(next: suspend () -> SyncStep) {
        steps.value = SyncStep.Trying
        scope.launch {
            val step = next()
            steps.compareAndSet(SyncStep.Trying, step)
        }
    }
}
