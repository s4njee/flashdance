package dev.flashdance.ui.app

import dev.flashdance.core.Clock
import dev.flashdance.core.Wording
import dev.flashdance.data.AccentChoice
import dev.flashdance.data.Backup
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.Problem
import dev.flashdance.data.getOrNull
import dev.flashdance.io.Intake
import dev.flashdance.sync.Secrets
import dev.flashdance.sync.SyncStorage
import dev.flashdance.sync.Syncing
import dev.flashdance.sync.WebDavStorage
import dev.flashdance.ui.media.CardMedia
import dev.flashdance.ui.media.Pictures
import dev.flashdance.ui.media.SoundPlayer
import dev.flashdance.ui.media.Sounds
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.not_restored
import dev.flashdance.ui.res.restored
import dev.flashdance.ui.res.sound_unplayable
import dev.flashdance.ui.theme.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What the interface has to know about the machine it runs on. */
data class FlashdancePlatform(
    val density: Density,
    /** Shortcuts use Cmd and not Ctrl. */
    val usesCommandKey: Boolean = false,
    /** The window can be zoomed from the keyboard. Elsewhere the system's text size does that. */
    val zooms: Boolean = false,
    val reducedMotion: Boolean = false,
    val version: String = "",
    /** Null where there are no daily reminders. */
    val reminders: Reminders? = null,
    /** Null where nothing can be synced, as in most tests. */
    val syncs: Syncs? = null,
    /** Null where no file can be chosen, as in most tests. */
    val files: FileWindows? = null,
    /** Null where nothing can be heard, as in most tests. */
    val sounds: SoundPlayer? = null,
    /** Offers the debug menu. */
    val debug: Boolean = false,
)

/** What syncing needs of the machine. */
class Syncs(
    val secrets: Secrets,
    /** What the person or the system calls this device, for them to change. */
    val deviceName: String,
    /** "Android", "iOS" or the desktop's system. */
    val system: String,
    val timing: Syncing.Timing = Syncing.Timing(),
    /** The storage at an address, for a user and a password. */
    val storageAt: (String, String, String) -> SyncStorage = ::WebDavStorage,
    /**
     * Whether the network there is now costs nothing extra. Pictures and sounds wait for such a one unless
     * the person says otherwise. Null where no network costs anything, and nobody has to be asked.
     */
    val freeNetwork: Flow<Boolean>? = null,
    /** Tells the system that there is something to send once the app is no longer open. */
    val onLeave: () -> Unit = {},
)

/** What a menu outside the interface can ask it for. */
enum class Asked { DECKS, BROWSE, STATISTICS, SETTINGS, ADD, FIND }

/** How far opening the collection has come. */
sealed interface Opening {
    data object Underway : Opening

    data class Ready(
        val model: FlashdanceModel,
    ) : Opening

    data class Failed(
        val problem: Problem,
        /** The newest one, when restoring it could help. */
        val backup: Backup?,
    ) : Opening
}

/**
 * Everything one running Flashdance holds. There is one for each process, so turning a phone, which makes its
 * screens again, loses nothing. What must also survive the end of the process is in the collection, in
 * [device] or in the screens' saved state.
 */
class FlashdanceGraph(
    private val files: CollectionFiles,
    val device: DeviceSettings,
    val platform: FlashdancePlatform,
    val clock: Clock = Clock.System,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
) {
    private val openings = MutableStateFlow<Opening>(Opening.Underway)
    val opening: StateFlow<Opening> = openings.asStateFlow()

    val accent: StateFlow<AccentChoice> =
        device.accent.stateIn(scope, SharingStarted.Eagerly, AccentChoice.RED)
    val playsSounds: StateFlow<Boolean> = device.playsSounds.stateIn(scope, SharingStarted.Eagerly, true)
    val mediaOnMobile: StateFlow<Boolean> = device.mediaOnMobile.stateIn(scope, SharingStarted.Eagerly, false)
    val zoom: StateFlow<Int> =
        device.zoom.stateIn(scope, SharingStarted.Eagerly, DeviceSettings.NO_ZOOM)

    /** Null where there are no daily reminders. */
    val reminding: Reminding? =
        platform.reminders?.let { system -> Reminding(device, system, clock, scope, ::outlook) }

    /** Opens the collection if nothing has yet: a reminder may come while the app is not on the screen. */
    private suspend fun outlook(moments: List<Instant>): List<Int>? {
        start()
        val opened = opening.first { it != Opening.Underway } as? Opening.Ready
        return opened
            ?.model
            ?.collection
            ?.outlook(moments)
            ?.getOrNull()
    }

    private val studyWanted = MutableStateFlow(false)

    /** Set while the person has asked, from outside the app, to study what is due. */
    internal val wantsStudy: StateFlow<Boolean> = studyWanted.asStateFlow()

    /** For a reminder that was tapped. */
    fun studyAll() {
        studyWanted.value = true
    }

    internal fun studyAllSeen() {
        studyWanted.value = false
    }

    private val asks = MutableSharedFlow<Asked>(extraBufferCapacity = 1)
    internal val asked: SharedFlow<Asked> = asks.asSharedFlow()

    /** For the menus of a Mac. Nobody hears it before the collection is open. */
    fun ask(what: Asked) {
        asks.tryEmit(what)
    }

    private var started = false

    /** To be called whenever the interface appears; only the first call opens the collection. */
    fun start() {
        if (started) return
        started = true
        openings.value = Opening.Underway
        scope.launch {
            intake.clear()
            opened(files.open())
        }
    }

    fun open() {
        openings.value = Opening.Underway
        scope.launch { opened(files.open()) }
    }

    /**
     * Puts [backup] in the place of the collection, open or not. Syncing ends with it: the other devices
     * would bring back at once what was changed since. Whoever connects again is asked which cards to keep.
     */
    fun restore(backup: Backup) {
        val before = openings.value as? Opening.Ready
        openings.value = Opening.Underway
        scope.launch {
            before?.let { close(it.model) }
            val place = device.sync.first()
            device.setSync(null)
            val restored = files.restore(backup)
            if (restored is Outcome.Success) {
                platform.syncs?.secrets?.remove()
                restored.value.synced.sync { turn(false) }
                opened(restored)
                say(getString(Res.string.restored, Wording.date(backup.day)))
            } else {
                device.setSync(place)
                // One that was open is as good as it was.
                opened(if (before == null) restored else files.open())
                val problem = (restored as? Outcome.Failure)?.problem ?: Problem.OTHER
                say("${getString(Res.string.not_restored)} ${problem.title}.")
            }
        }
    }

    private fun say(text: String) =
        (openings.value as? Opening.Ready)?.model?.say(Message(text, undo = false))

    /** For the desktop's File menu. It waits while a sheet asks something about files. */
    fun import() = exchange()?.choose() ?: Unit

    fun export() {
        val model = (openings.value as? Opening.Ready)?.model ?: return
        exchange()?.openExport(model.browse.narrowed)
    }

    fun showBackups() = exchange()?.openBackups() ?: Unit

    private fun exchange(): Exchange? =
        (openings.value as? Opening.Ready)?.model?.exchange?.takeIf { it.step.value == ExchangeStep.Resting }

    /** Whatever goes on with the collection ends before its file is closed. */
    private suspend fun close(model: FlashdanceModel) {
        modelWork?.cancelAndJoin()
        model.collection.close()
    }

    /** All that the open collection's model does. */
    private var modelWork: Job? = null

    private fun opened(outcome: Outcome<FlashdanceCollection>) {
        openings.value =
            when (outcome) {
                is Outcome.Success -> Opening.Ready(model(outcome.value))
                is Outcome.Failure ->
                    Opening.Failed(
                        outcome.problem,
                        files.backups().firstOrNull().takeIf { outcome.problem == Problem.UNREADABLE },
                    )
                is Outcome.No -> Opening.Failed(Problem.OTHER, null)
            }
    }

    private fun model(collection: FlashdanceCollection): FlashdanceModel {
        val work = SupervisorJob(scope.coroutineContext[Job]).also { modelWork = it }
        val scope = CoroutineScope(scope.coroutineContext + work)
        val syncing =
            platform.syncs?.let {
                Syncing(
                    collection,
                    files,
                    device,
                    it.secrets,
                    it.system,
                    scope,
                    clock,
                    it.timing,
                    mayMoveMedia =
                        it.freeNetwork?.combine(device.mediaOnMobile) { isFree, isAllowed ->
                            isFree ||
                                isAllowed
                        }
                            ?: flowOf(true),
                    storageAt = it.storageAt,
                )
            }
        val exchange =
            platform.files?.let { windows ->
                { say: (Message) -> Unit ->
                    Exchange(collection, files, intake, windows, clock, scope, say)
                }
            }
        val media = { say: (Message) -> Unit ->
            val sounds =
                platform.sounds?.let { player ->
                    Sounds(files.media, player, scope) {
                        scope.launch { say(Message(getString(Res.string.sound_unplayable), undo = false)) }
                    }
                }
            CardMedia(
                files.media,
                Pictures(files.media),
                sounds,
                device.playsSounds,
                syncing?.media ?: MutableStateFlow(null),
            )
        }
        return FlashdanceModel(collection, clock, scope, syncing, exchange, media)
    }

    private val intake = Intake(files, clock)

    /**
     * For a file the person chose, or opened with Flashdance from elsewhere. It is shown before it is
     * imported.
     */
    fun receive(file: IncomingFile) {
        start()
        scope.launch {
            val opened = opening.first { it != Opening.Underway } as? Opening.Ready
            opened?.model?.exchange?.receive(file)
        }
    }

    /** For the system, when it gives time to an app that is not on the screen. True when all is sent. */
    suspend fun syncInBackground(): Boolean {
        start()
        val opened = opening.first { it != Opening.Underway } as? Opening.Ready
        return opened?.model?.syncing?.finish() ?: true
    }

    private val closings = MutableStateFlow<(() -> Unit)?>(null)

    /** Set while the window is about to close and the interface may still ask about it. */
    internal val closing: StateFlow<(() -> Unit)?> = closings.asStateFlow()

    /** A form holds something that is not saved. */
    val hasDraft: Boolean get() = (opening.value as? Opening.Ready)?.model?.hasDraft == true

    /** For the desktop's window: runs [quit], after asking when a form would lose what was typed in it. */
    fun close(quit: () -> Unit) {
        if (hasDraft) closings.value = quit else quit()
    }

    internal fun closingSeen() {
        closings.value = null
    }

    /** To be called whenever the app leaves the screen. */
    fun paused() {
        reminding?.refresh()
        val model = (openings.value as? Opening.Ready)?.model ?: return
        model.media?.sounds?.stop()
        val syncing = model.syncing ?: return
        syncing.paused()
        platform.syncs?.onLeave?.invoke()
    }

    /** To be called whenever the app comes to the front. */
    fun resumed() {
        reminding?.refresh()
        val model = (openings.value as? Opening.Ready)?.model ?: return
        model.resumed()
        model.syncing?.resumed()
        scope.launch {
            // Whatever the person came to do goes first.
            delay(BACKUP_AFTER)
            val made = files.backUpDaily()
            // Once a day, and after what is there now has been copied.
            if ((made as? Outcome.Success)?.value != null) files.cleanMedia(model.collection)
        }
    }

    fun zoomBy(steps: Int) {
        scope.launch { device.zoomBy(steps) }
    }

    fun resetZoom() {
        scope.launch { device.setZoom(DeviceSettings.NO_ZOOM) }
    }

    fun setPlaysSounds(isOn: Boolean) {
        scope.launch { device.setPlaysSounds(isOn) }
    }

    fun setMediaOnMobile(isOn: Boolean) {
        scope.launch { device.setMediaOnMobile(isOn) }
    }

    fun setAccent(accent: AccentChoice) {
        scope.launch { device.setAccent(accent) }
    }

    private companion object {
        val BACKUP_AFTER = 3.seconds
    }
}
