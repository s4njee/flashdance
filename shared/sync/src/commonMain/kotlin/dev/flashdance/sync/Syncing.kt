package dev.flashdance.sync

import dev.flashdance.core.Clock
import dev.flashdance.data.Backup
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.Problem
import dev.flashdance.data.SyncPlace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** What stands in the way of sync, and what to tell the person. */
enum class SyncProblem(
    val title: String,
    /** What to do about it. */
    val advice: String,
    /** Flashdance tries again by itself, and nobody has to do anything. */
    val passes: Boolean = false,
) {
    OFFLINE("Can't reach the synced copy", "Flashdance will try again.", passes = true),
    SIGNED_OUT("The server doesn't accept your password", "Check it, or enter the new one."),
    FORBIDDEN(
        "The server doesn't let Flashdance write there",
        "Check what your account may do, or use another folder.",
    ),
    FULL("There is no room left where you sync", "Free some space there, then sync again."),
    UNTRUSTED("The server's certificate can't be trusted", "Ask whoever runs the server to renew it."),
    NOT_STORAGE("This address doesn't offer WebDAV", "Check the address with whoever runs the server."),
    NO_ADDRESS("This is not an address Flashdance can use", "It has to begin with https://."),
    UPDATE_NEEDED(
        "Another device has a newer Flashdance",
        "Update Flashdance on this device to go on syncing.",
    ),
    GONE("The synced copy is gone", "It was deleted or replaced. Your cards are still here. Connect again."),
    DAMAGED("Part of the synced copy can't be read", "Flashdance will try again.", passes = true),
    COLLECTION("Flashdance can't write to your collection", "Close Flashdance and open it again."),
}

internal fun syncProblem(error: Exception): SyncProblem =
    when (error) {
        is StorageTrouble ->
            when (error.trouble) {
                Trouble.OFFLINE -> SyncProblem.OFFLINE
                Trouble.SIGNED_OUT -> SyncProblem.SIGNED_OUT
                Trouble.FORBIDDEN -> SyncProblem.FORBIDDEN
                Trouble.FULL -> SyncProblem.FULL
                Trouble.UNTRUSTED -> SyncProblem.UNTRUSTED
                Trouble.NOT_STORAGE -> SyncProblem.NOT_STORAGE
            }
        is NewerFormat -> SyncProblem.UPDATE_NEEDED
        is SyncedCopyGone -> SyncProblem.GONE
        is DamagedFile -> SyncProblem.DAMAGED
        else -> SyncProblem.COLLECTION
    }

/** What a server has that was tried: enough to ask the person what to do. */
class Connection internal constructor(
    internal val address: String,
    internal val user: String,
    internal val password: String,
    /** Null when nothing is synced there yet. */
    val found: Found?,
    /** Null when this device has no cards. */
    val cardsHere: Int?,
) {
    /** Both sides have cards, and only the person knows what is to become of them. */
    val isQuestion: Boolean get() = found != null && cardsHere != null
}

sealed interface Connecting {
    data class Done(
        val connection: Connection,
    ) : Connecting

    data class Failed(
        val problem: SyncProblem,
    ) : Connecting
}

/** Keeps an open collection in step with the person's other devices, once they have chosen a place. */
class Syncing(
    private val collection: FlashdanceCollection,
    private val files: CollectionFiles,
    private val device: DeviceSettings,
    private val secrets: Secrets,
    private val platform: String,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val timing: Timing = Timing(),
    /**
     * Whether pictures and sounds may go over the network there is now: says so at once. Notes always may.
     */
    val mayMoveMedia: Flow<Boolean> = flowOf(true),
    /** The storage at an address, for a user and a password. */
    private val storageAt: (String, String, String) -> SyncStorage = ::WebDavStorage,
) {
    data class Timing(
        /** Several changes soon after each other go together. */
        val afterChange: Duration = 5.seconds,
        /** After the first failure; each further one doubles it. */
        val firstRetry: Duration = 30.seconds,
        val lastRetry: Duration = 1.hours,
        /** While a desktop's window is open. Null where the app is seldom open for long. */
        val every: Duration? = null,
    )

    /** Where it syncs, and when it last did. Null while the person has not chosen that. */
    val place: StateFlow<SyncPlace?> = device.sync.stateIn(scope, SharingStarted.Eagerly, null)

    private val busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = busy.asStateFlow()

    private val problems = MutableStateFlow<SyncProblem?>(null)

    /** Why the last attempt did not succeed. */
    val problem: StateFlow<SyncProblem?> = problems.asStateFlow()

    private val waiting = MutableStateFlow(MediaWaiting())

    /** Pictures and sounds on their way, or waiting for a network they may use. */
    val media: StateFlow<MediaWaiting> = waiting.asStateFlow()

    private val oneAtATime = Mutex()
    private var retry: Job? = null
    private var failures = 0

    private fun engine(
        storage: SyncStorage,
        name: String,
    ) = SyncEngine(
        local = collection.synced,
        storage = storage,
        clock = clock,
        face = { DeviceFace(name, platform) },
        backUp = {
            val made = files.backUp(Backup.Reason.BEFORE_SYNC)
            // Without the copy nothing is merged.
            if (made is Outcome.Failure) throw NoBackup(made.problem)
        },
    )

    private class NoBackup(
        problem: Problem,
    ) : Exception(problem.name)

    private suspend fun storage(place: SyncPlace): SyncStorage {
        val password = secrets.get() ?: throw StorageTrouble(Trouble.SIGNED_OUT)
        return storageAt(place.address, place.user, password)
    }

    private suspend fun engine(place: SyncPlace) = engine(storage(place), place.name)

    private fun mediaSync(storage: SyncStorage) = MediaSync(collection.synced, files.media, storage, clock)

    // --- setting up

    /** Tries the server, and changes nothing yet. */
    suspend fun connect(
        address: String,
        user: String,
        password: String,
    ): Connecting {
        val at = WebDavStorage.address(address) ?: return Connecting.Failed(SyncProblem.NO_ADDRESS)
        val tried =
            attempt {
                val storage = storageAt(at, user.trim(), password)
                (storage as? WebDavStorage)?.check()
                val engine = engine(storage, "")
                Connection(at, user.trim(), password, engine.look(), engine.cardsHere())
            }
        return tried.value?.let(Connecting::Done)
            ?: Connecting.Failed(tried.problem ?: SyncProblem.COLLECTION)
    }

    /** Begins to sync with [connection], on which this device is called [name]. Null when all went well. */
    suspend fun begin(
        connection: Connection,
        name: String,
        joining: Joining = Joining.MERGE,
    ): SyncProblem? {
        val problem =
            attempt {
                val storage = storageAt(connection.address, connection.user, connection.password)
                val id = engine(storage, name).start(connection.found, joining)
                secrets.put(connection.password)
                device.setSync(
                    SyncPlace(connection.address, connection.user, name, id, isPaused = false, last = null),
                )
            }.problem
        if (problem == null) {
            // The place reaches those who follow it a moment later.
            place.first { it != null }
            failures = 0
            pass()
        }
        return problem
    }

    /** Only the password changes, as after it was changed on the server. */
    suspend fun signIn(password: String): SyncProblem? = toTheEnd { signInWith(password) }

    private suspend fun signInWith(password: String): SyncProblem? {
        val at = device.sync.first() ?: return null
        val problem = attempt { storageAt(at.address, at.user, password).list(Names.ROOT) }.problem
        if (problem == null) {
            secrets.put(password)
            pass()
        }
        return problem
    }

    /** Leaves the synced copy to the others. The cards here stay. */
    suspend fun disconnect() = toTheEnd { leave() }

    private suspend fun leave() {
        val at = device.sync.first() ?: return
        attempt {
            val engine = tried { engine(at) }.value
            // First of all, since the server may take its time and the app may be closed meanwhile.
            secrets.remove()
            device.setSync(null)
            collection.synced.sync { turn(false) }
            // On a server that cannot be reached, the device stays in the others' lists until it is removed.
            attemptQuietly { engine?.stop() }
        }
        failures = 0
        retry?.cancel()
        problems.value = null
        waiting.value = MediaWaiting()
    }

    fun pause(isPaused: Boolean) {
        scope.launch {
            device.sync.first()?.let { device.setSync(it.copy(isPaused = isPaused)) }
            if (!isPaused) pass()
        }
    }

    /** Null when they cannot be asked for now. */
    suspend fun devices(): List<SyncDevice>? =
        device.sync.first()?.let { at -> attempt { engine(at).devices() }.value }

    suspend fun remove(gone: SyncDevice): SyncProblem? {
        val at = device.sync.first() ?: return null
        return toTheEnd { attempt { engine(at).remove(gone.id) }.problem }
    }

    // --- when

    private var following: Job? = null

    /** To be called when the app comes to the front. */
    fun resumed() {
        failures = 0
        // Before the pass, which has what was changed until now. Listening begins a moment later.
        val known = collection.changedHere.value
        soon()
        following?.cancel()
        following =
            scope.launch {
                launch {
                    collection.changedHere.dropWhile { it == known }.collectLatest {
                        delay(timing.afterChange)
                        soon()
                    }
                }
                launch {
                    // What had to wait goes once there is a network for it.
                    mayMoveMedia
                        .distinctUntilChanged()
                        .drop(1)
                        .filter { it }
                        .collect { soon() }
                }
                timing.every?.let { every ->
                    while (true) {
                        delay(every)
                        soon()
                    }
                }
            }
    }

    /** To be called when it leaves the screen. What the system still allows is used to send what is new. */
    fun paused() {
        following?.cancel()
        soon()
    }

    /** At the end of a session, or because the person asked. */
    fun soon() {
        scope.launch { pass() }
    }

    /** There is something the others do not have yet. */
    suspend fun isBehind(): Boolean =
        device.sync.first()?.isPaused == false &&
            tried { collection.synced.look { isBehind() } || isMediaBehind() }.value == true

    private suspend fun isMediaBehind() =
        mayMoveMedia.first() && MediaSync.isBehind(collection.synced, files.media)

    /**
     * Syncs once, or gives back at once when that is off, paused or under way. True when there is nothing
     * left to try again for.
     */
    suspend fun pass(): Boolean {
        if (!oneAtATime.tryLock()) {
            // What it was called for may have come too late for the pass under way, or this is no pass but
            // a look at the devices. Whoever is at it sees to it afterwards, unless that was just now.
            isWantedAgain = true
            if (!oneAtATime.tryLock()) return true
        }
        return passAndUnlock()
    }

    /**
     * For whoever keeps the app alive meanwhile: waits for what is under way, and sends what that has left.
     * True when there is nothing more to send.
     */
    suspend fun finish(): Boolean {
        oneAtATime.lock()
        return passAndUnlock { isBehind() }
    }

    private suspend fun passAndUnlock(isNeeded: suspend () -> Boolean = { true }): Boolean {
        val done =
            try {
                isWantedAgain = false
                val at = device.sync.first()
                if (at == null || at.isPaused || !isNeeded()) return true
                busy.value = true
                retry?.cancel()
                do {
                    isWantedAgain = false
                    val problem = passOnce(at)
                    // Someone may have left meanwhile, whose problems are over too.
                    problems.value = problem.takeIf { device.sync.first() != null }
                } while (isWantedAgain && problem == null)
                if (problems.value != null) isWantedAgain = false
                problems.value
            } finally {
                busy.value = false
                oneAtATime.unlock()
                passIfWanted()
            }
        if (done?.passes == true) retryLater() else failures = 0
        return done == null
    }

    @Volatile
    private var isWantedAgain = false

    /** After letting others at it: a pass that was asked for meanwhile has not been made. */
    private fun passIfWanted() {
        if (isWantedAgain) soon()
    }

    private suspend fun passOnce(at: SyncPlace): SyncProblem? {
        val outcome = tried { engine(at).pass(at.collection) }
        if (outcome.problem != null) return outcome.problem
        device.changeSync { it?.takeIf { now -> now.collection == at.collection }?.copy(last = clock.now()) }
        if (outcome.value != true) return SyncProblem.DAMAGED
        // Notes come first, also those that change while this goes on.
        return tried {
            val goesOn: suspend () -> Boolean = { !isWantedAgain && mayMoveMedia.first() }
            waiting.value = mediaSync(storage(at)).pass(at.collection, goesOn) { waiting.value = it }
        }.problem
    }

    private fun retryLater() {
        val wait = minOf(timing.firstRetry * (1 shl minOf(failures, MOST_DOUBLED)), timing.lastRetry)
        failures++
        retry?.cancel()
        retry =
            scope.launch {
                delay(wait)
                // Of its own, or the pass would cancel itself.
                soon()
            }
    }

    // --- failing

    private class Tried<T>(
        val value: T?,
        val problem: SyncProblem?,
    )

    /** Goes on when whoever asked is gone, as a view is that shows only while this device syncs. */
    private suspend fun <T> toTheEnd(block: suspend () -> T): T = scope.async { block() }.await()

    private suspend fun <T> attempt(block: suspend () -> T): Tried<T> =
        oneAtATime.withLock { tried(block) }.also { passIfWanted() }

    private suspend fun <T> tried(block: suspend () -> T): Tried<T> =
        withContext(Dispatchers.Default) {
            try {
                Tried(block(), null)
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                Tried(null, syncProblem(e))
            }
        }

    private suspend fun attemptQuietly(block: suspend () -> Unit) {
        tried(block)
    }

    private companion object {
        const val MOST_DOUBLED = 10
    }
}
