package dev.flashdance.ui.app

import dev.flashdance.core.Clock
import dev.flashdance.core.Reminder
import dev.flashdance.data.DeviceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalTime
import kotlin.time.Instant

/** The notifications of a phone or tablet. The desktop has none in 1.0. */
interface Reminders {
    /** The system lets Flashdance show notifications. */
    suspend fun isAllowed(): Boolean

    /** Asks the person, if the system still lets Flashdance ask. Gives back whether they may be shown now. */
    suspend fun ask(): Boolean

    /** Where the person can allow them after having refused. */
    fun openSystemSettings()

    /**
     * Replaces what was planned with a notification at each of [moments]. A platform that cannot count when
     * the time comes writes what [outlook] says into them now.
     */
    suspend fun plan(
        moments: List<Instant>,
        outlook: suspend () -> List<Int>,
    )
}

/** The daily reminder: what the person chose, and keeping the system's plan in step with it. */
class Reminding internal constructor(
    private val device: DeviceSettings,
    private val system: Reminders,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** How much there will be to study at those times; null while there is no collection to ask. */
    private val outlook: suspend (List<Instant>) -> List<Int>?,
) {
    val reminder: StateFlow<Reminder> = device.reminder.stateIn(scope, SharingStarted.Eagerly, Reminder())

    private val refusals = MutableStateFlow(false)

    /** The reminder is wanted, and the system does not show Flashdance's notifications. */
    val isRefused: StateFlow<Boolean> = refusals.asStateFlow()

    private val oneAtATime = Mutex()

    fun turn(on: Boolean) {
        scope.launch {
            val allowed = !on || system.isAllowed() || system.ask()
            refusals.value = !allowed
            if (allowed) set { it.copy(isOn = on) }
        }
    }

    fun setTime(time: LocalTime) {
        scope.launch { set { it.copy(time = time) } }
    }

    private suspend fun set(change: (Reminder) -> Reminder) {
        device.setReminder(change(device.reminder.first()))
        plan()
    }

    fun openSystemSettings() = system.openSystemSettings()

    /** To be called when the app comes and goes, when cards or the system's settings may have changed. */
    internal fun refresh() {
        scope.launch {
            val allowed = system.isAllowed()
            refusals.value = !allowed && (refusals.value || device.reminder.first().isOn)
            plan()
        }
    }

    /** Also for a system that forgets what was planned when it starts again. */
    suspend fun plan() =
        oneAtATime.withLock {
            val moments = device.reminder.first().next(clock, AHEAD)
            system.plan(moments) { outlook(moments) ?: List(moments.size) { 0 } }
        }

    /** What there is to study now, for a system that asks when the time has come. */
    suspend fun count(): Int = outlook(listOf(clock.now()))?.single() ?: 0

    private companion object {
        /** Days. Whoever does not open Flashdance for so long is left alone. */
        const val AHEAD = 14
    }
}
