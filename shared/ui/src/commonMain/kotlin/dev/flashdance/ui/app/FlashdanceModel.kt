package dev.flashdance.ui.app

import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Done
import dev.flashdance.core.HeatWeek
import dev.flashdance.core.Refusal
import dev.flashdance.core.Statistics
import dev.flashdance.core.StudyScope
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import dev.flashdance.core.sample.loadSample
import dev.flashdance.data.DecksToday
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.Problem
import dev.flashdance.data.getOrNull
import dev.flashdance.sync.Syncing
import dev.flashdance.ui.add.FormModel
import dev.flashdance.ui.browse.BrowseModel
import dev.flashdance.ui.media.CardMedia
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.changing
import dev.flashdance.ui.res.refused_gone
import dev.flashdance.ui.res.refused_incomplete
import dev.flashdance.ui.res.refused_range
import dev.flashdance.ui.res.refused_too_deep
import dev.flashdance.ui.study.StudyModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.seconds

/** What the person is told after a change, or when one failed. */
data class Message(
    val text: String,
    /** Offers to take the last change back. */
    val undo: Boolean,
    /** Until it is taken away, and not only for a while. */
    val stays: Boolean = false,
)

/** An open collection as the views use it: what they show, and what they can do. */
class FlashdanceModel(
    val collection: FlashdanceCollection,
    val clock: Clock,
    private val scope: CoroutineScope,
    /** Null where nothing can be synced. */
    val syncing: Syncing? = null,
    /** Files in and out, given what says how that went. Null where no file can be chosen. */
    exchange: ((say: (Message) -> Unit) -> Exchange)? = null,
    /** The pictures and sounds of its cards, in the same way. */
    media: ((say: (Message) -> Unit) -> CardMedia)? = null,
) {
    /** Kept a little while without a viewer, so turning a phone does not read everything again. */
    private val whileShown = SharingStarted.WhileSubscribed(KEEP.inWholeMilliseconds)

    /** Null until first read. */
    val decks: StateFlow<DecksToday?> = collection.decks().stateIn(scope, whileShown, null)

    private val heatmaps = HashMap<Int, StateFlow<List<HeatWeek>?>>()

    fun heatmap(weeks: Int): StateFlow<List<HeatWeek>?> =
        heatmaps.getOrPut(weeks) { collection.heatmap(weeks).stateIn(scope, whileShown, null) }

    /** How the collection is studied. */
    val settings: StateFlow<StudySettings?> = collection.settings().stateIn(scope, whileShown, null)

    /**
     * What Statistics is about. It stays while other views are shown, and falls back to all if it is deleted.
     */
    val statisticsScope = MutableStateFlow<StudyScope>(StudyScope.All)

    @OptIn(ExperimentalCoroutinesApi::class)
    val statistics: StateFlow<Statistics?> =
        statisticsScope
            .flatMapLatest { collection.statistics(FORECAST_DAYS, it) }
            .stateIn(scope, whileShown, null)

    /** Set while something of the collection cannot be read. */
    val problem: StateFlow<Problem?> get() = collection.problem

    // --- messages

    private val messages = MutableStateFlow<Message?>(null)
    val message: StateFlow<Message?> = messages.asStateFlow()

    fun say(message: Message?) {
        messages.value = message
    }

    val exchange: Exchange? = exchange?.invoke(::say)
    val media: CardMedia? = media?.invoke(::say)

    /** Setting up sync. It goes on when the view it was begun in is gone. */
    val syncSetUp: SyncSetUp? = syncing?.let { SyncSetUp(it, scope) }

    init {
        if (syncing != null) {
            scope.launch {
                syncing.problem.filterNotNull().filterNot { it.passes }.collect {
                    // While it is being set up, the sheet says it.
                    if (syncSetUp?.step?.value is SyncStep.Resting) {
                        say(Message("${it.title}. ${it.advice}", undo = false))
                    }
                }
            }
        }
    }

    /** Does [work], and says that it is under way when it takes long: a change of very many cards does. */
    private suspend fun <T> tellingWhenSlow(work: suspend () -> T): T =
        coroutineScope {
            val notice = Message(getString(Res.string.changing), undo = false, stays = true)
            val teller =
                launch {
                    delay(SLOW)
                    say(notice)
                }
            try {
                work()
            } finally {
                teller.cancel()
                if (message.value == notice) say(null)
            }
        }

    /** Says why something was not done. Gives back whether it was. */
    internal suspend fun report(outcome: Outcome<*>): Boolean {
        when (outcome) {
            is Outcome.Success -> return true
            is Outcome.Failure -> say(Message(outcome.problem.afterChange, undo = false))
            is Outcome.No -> say(Message(getString(words(outcome.reason)), undo = false))
        }
        return false
    }

    private fun words(refusal: Refusal): StringResource =
        when (refusal) {
            Refusal.GONE -> Res.string.refused_gone
            Refusal.INCOMPLETE -> Res.string.refused_incomplete
            Refusal.TOO_DEEP -> Res.string.refused_too_deep
            Refusal.OUT_OF_RANGE -> Res.string.refused_range
        }

    private val oneSetting = Mutex()

    /** Changes the settings as they are by then, so that two quick changes both hold. */
    fun changeSettings(
        done: StringResource,
        change: StudySettings.() -> StudySettings,
    ) {
        scope.launch {
            oneSetting.withLock {
                val outcome = collection.run(Command.ChangeSettings(collection.settings().first().change()))
                if (report(outcome) && outcome.getOrNull()?.undo != null) {
                    say(Message(getString(done), undo = true))
                }
            }
        }
    }

    /** For a number that was typed and cannot be. */
    fun refuseNumber() {
        scope.launch { report(Outcome.No(Refusal.OUT_OF_RANGE)) }
    }

    // --- changes

    /** Carries out [command] and says [done], with the way back. */
    fun run(
        command: Command,
        done: StringResource,
    ) = run(command) { getString(done) }

    /** The same, with words that depend on what was [done]. */
    fun run(
        command: Command,
        done: suspend (Done) -> String,
    ) {
        scope.launch {
            val outcome = tellingWhenSlow { collection.run(command) }
            if (report(outcome)) {
                // A change that changed nothing has nothing to take back.
                say(outcome.getOrNull()?.takeIf { it.undo != null }?.let { Message(done(it), undo = true) })
            }
        }
    }

    /** Takes back the last change, whatever it was. While studying, [StudyModel.undo] does it. */
    fun undo() {
        scope.launch {
            say(null)
            val outcome = tellingWhenSlow { collection.undo() }
            if (report(outcome)) {
                say(outcome.getOrNull()?.let { Message(Wording.undone(it.command), undo = false) })
            }
        }
    }

    // --- studying

    private var session: StudyModel? = null

    /** What is being studied, or was last. */
    val place: Place.Study? get() = session?.place

    /** The session for [place]: the one under way when it is the same, so nothing is lost on the way. */
    fun study(place: Place.Study): StudyModel =
        session?.takeIf { it.place == place } ?: StudyModel(this, place, scope).also {
            session?.close()
            session = it
        }

    // --- the other views

    /** Every card. What was searched for and selected stays while other views are shown. */
    val browse = BrowseModel(this, scope)

    /** The deck the last card was added to, which the next form begins with. */
    var lastDeck: DeckId? = null

    private var form: FormModel? = null

    /** The form at [place], with what has been typed in it. Leaving it is [closeForm]. */
    fun form(place: Place): FormModel =
        form?.takeIf { it.place == place } ?: FormModel(this, place, scope).also {
            closeForm()
            form = it
        }

    /** Something typed would be lost. */
    val hasDraft: Boolean get() = form?.isDirty == true

    fun closeForm() {
        form?.close()
        form = null
    }

    fun resumed() = session?.refresh() ?: Unit

    /** For the debug menu: the prototypes' decks, to have something to look at. */
    fun addSample() {
        scope.launch {
            val at = StudySettings().days.moment(clock)
            val (_, _) = loadSample(at) { checkNotNull(collection.run(it).getOrNull()) { "$it failed" } }
        }
    }

    private companion object {
        val KEEP = 5.seconds

        /** The most any layout shows. */
        const val FORECAST_DAYS = 14
        val SLOW = 0.5.seconds
    }
}
