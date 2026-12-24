package dev.flashdance.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Done
import dev.flashdance.core.Sm2
import dev.flashdance.core.StudySettings
import dev.flashdance.core.TestClock
import dev.flashdance.core.countingIds
import dev.flashdance.core.sample.loadSample
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.MediaStore
import dev.flashdance.data.Outcome
import dev.flashdance.data.desktop
import dev.flashdance.ui.app.FlashdanceApp
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.app.FlashdancePlatform
import dev.flashdance.ui.app.Opening
import dev.flashdance.ui.app.Reminders
import dev.flashdance.ui.app.Syncs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import dev.flashdance.ui.theme.Density as InputDensity

/** The devices of the four artboards, and a few that are harder to fit on. */
enum class Device(
    val width: Int,
    val height: Int,
    val density: InputDensity = InputDensity.TOUCH,
    val insets: WindowInsets = WindowInsets(),
    val fontScale: Float = 1f,
) {
    PHONE(390, 844, insets = WindowInsets(top = 47, bottom = 34)),
    PHONE_LARGE_TEXT(390, 844, insets = WindowInsets(top = 47, bottom = 34), fontScale = 2f),
    PHONE_SMALL(360, 640, insets = WindowInsets(top = 24, bottom = 48)),
    PHONE_LARGE(440, 956, insets = WindowInsets(top = 62, bottom = 34)),

    /** What a phone's keyboard leaves of it. */
    PHONE_TYPING(390, 460, insets = WindowInsets(top = 47)),
    PHONE_ON_ITS_SIDE(844, 390, insets = WindowInsets(left = 47, right = 47, bottom = 21)),
    TABLET(1194, 834, insets = WindowInsets(top = 24, bottom = 20)),
    TABLET_WIDE(1280, 800, insets = WindowInsets(top = 24, bottom = 24)),
    TABLET_TALL(834, 1194, insets = WindowInsets(top = 24, bottom = 20)),
    DESKTOP(1440, 900, InputDensity.POINTER),
    DESKTOP_SMALLEST(820, 560, InputDensity.POINTER),
    ;

    /** Tablets are tested with a keyboard too. */
    val isPhone = name.startsWith("PHONE")

    val file = name.lowercase().replace('_', '-')
}

/** The whole app over a real database in a folder of its own, at a time that stands still. */
class AppTest(
    val ui: DesktopComposeUiTest,
    val device: Device,
    val clock: TestClock,
    val folder: DataFolder,
    /** The sample's decks by their short names. */
    val decks: Map<String, DeckId>,
    val server: FakeServer? = null,
    private val windows: FakeWindows? = null,
    private val player: FakePlayer? = null,
    private val freeNetwork: Flow<Boolean>? = null,
) {
    /** Where the app keeps its pictures and sounds. */
    val media = MediaStore(FileSystem.SYSTEM, folder.media)

    lateinit var graph: FlashdanceGraph
    val reminders = FakeReminders()
    val model: FlashdanceModel get() = (graph.opening.value as Opening.Ready).model
    val collection: FlashdanceCollection get() = model.collection

    private var shown by mutableStateOf(true)
    private var process by mutableStateOf(0)

    /** Everything the process does, which ends with it. */
    private lateinit var work: CoroutineScope
    private var restoration = StateRestoration()

    /** The interface goes and comes back with its saved state, as when Android makes an activity again. */
    fun recreate() {
        ui.runOnIdle {
            restoration = restoration.saved()
            shown = false
        }
        ui.runOnIdle { shown = true }
        ui.waitForIdle()
    }

    /** The process ended too: only the files and the saved state are left. */
    fun restart() {
        ui.runOnIdle {
            restoration = restoration.saved()
            shown = false
        }
        ui.runOnIdle {
            work.cancel()
            runBlocking { collection.close() }
            process++
        }
        ui.runOnIdle { shown = true }
        wait("the collection is open") { graph.opening.value is Opening.Ready }
    }

    /** One for the folder, as there is one process at a time. */
    private val settings = DeviceSettings(folder)

    fun start() {
        ui.setContent {
            val all = rememberCoroutineScope()
            val scope =
                remember(process) {
                    CoroutineScope(all.coroutineContext + SupervisorJob(all.coroutineContext[Job])).also {
                        work =
                            it
                    }
                }
            val input = LocalInputModeManager.current
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalDensity provides Density(density, device.fontScale),
                LocalInputModeManager provides if (device.isPhone) Fingers else input,
            ) {
                graph =
                    remember(process) {
                        FlashdanceGraph(
                            files(folder, clock),
                            settings,
                            FlashdancePlatform(
                                device.density,
                                zooms = true,
                                version = "1.2.3",
                                reminders = reminders.takeIf { device.density == InputDensity.TOUCH },
                                syncs =
                                    server?.let {
                                        Syncs(
                                            FakeSecrets(),
                                            "Desk",
                                            "Linux",
                                            storageAt = it::at,
                                            freeNetwork = freeNetwork,
                                        )
                                    },
                                files = windows,
                                sounds = player,
                                debug = true,
                            ),
                            clock,
                            scope,
                        ).also { made -> windows?.onChosen = made::receive }
                    }
                if (shown) restoration.Provide { FlashdanceApp(graph, device.insets) }
            }
        }
        wait("the collection is open") { graph.opening.value != Opening.Underway }
    }

    /** The database works on threads of its own, so everything takes a moment. */
    fun wait(
        what: String,
        patience: Duration = 10.seconds,
        condition: () -> Boolean,
    ) = ui.waitUntil(what, timeoutMillis = patience.inWholeMilliseconds, condition)

    fun see(matcher: SemanticsMatcher) =
        wait("there is ${matcher.description}") { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    fun see(
        text: String,
        isPart: Boolean = false,
    ) = see(hasText(text, substring = isPart))

    fun gone(
        text: String,
        patience: Duration = 10.seconds,
    ) = wait("\"$text\" is gone", patience) { ui.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    /** What is pressed by its words, or by what a screen reader calls it. */
    fun button(name: String): SemanticsNodeInteraction {
        val matcher = (hasText(name) or hasContentDescription(name)) and hasClickAction()
        see(matcher)
        // The desktop's sidebar has some of the same buttons; the view's come after it.
        return ui.onAllNodes(matcher).onLast()
    }

    fun press(name: String) {
        val button = button(name)
        // What is scrolled out of sight cannot be pressed, and not everything can be scrolled to.
        try {
            button.performScrollTo()
        } catch (_: AssertionError) {
        }
        if (device.density ==
            InputDensity.TOUCH
        ) {
            button.performTouchInput { click() }
        } else {
            button.performClick()
        }
        ui.waitForIdle()
    }

    /** A text field by its name. */
    fun field(name: String): SemanticsNodeInteraction {
        val matcher = hasSetTextAction() and hasContentDescription(name)
        see(matcher)
        return ui.onNode(matcher)
    }

    fun type(
        name: String,
        text: String,
    ) {
        field(name).performTextReplacement(text)
        ui.waitForIdle()
    }

    fun key(
        key: Key,
        with: Key? = null,
    ) {
        ui.onAllNodes(isRoot())[0].performKeyInput {
            if (with == null) pressKey(key) else withKeyDown(with) { pressKey(key) }
        }
        ui.waitForIdle()
    }

    fun shoot(
        name: String,
        tolerated: Double = Screenshots.PIXEL_SHARE,
    ) {
        ui.waitForIdle()
        // The heatmap is read apart from the decks and may come later.
        if (ui.onAllNodes(hasText("Reviews per day") and isHeading()).fetchSemanticsNodes().isNotEmpty()) {
            see(hasContentDescription("Reviews per day over", substring = true))
        }
        Screenshots.check("${device.file}/$name", ui.captureToImage().toAwtImage(), tolerated)
    }
}

/** A phone's screen. The test would otherwise be a desktop, which may ring what was pressed. */
private object Fingers : InputModeManager {
    override val inputMode = InputMode.Touch

    override fun requestInputMode(inputMode: InputMode) = inputMode == InputMode.Touch
}

/** A system that shows notifications if the person says so. */
class FakeReminders : Reminders {
    var allows = false
    var saysYes = true
    var asked = 0
    var openedSettings = false

    /** Each moment, and how many cards there will be. */
    var planned: List<Pair<String, Int>> = emptyList()

    override suspend fun isAllowed() = allows

    override suspend fun ask(): Boolean {
        asked++
        allows = saysYes
        return allows
    }

    override fun openSystemSettings() {
        openedSettings = true
    }

    override suspend fun plan(
        moments: List<Instant>,
        outlook: suspend () -> List<Int>,
    ) {
        planned = if (moments.isEmpty()) emptyList() else moments.map { it.toString() }.zip(outlook())
    }
}

/** Hands what one interface saved to the next, through the types the system can store. */
private class StateRestoration(
    values: Map<String, List<Any?>> = emptyMap(),
) {
    private val registry = SaveableStateRegistry(values) { it.isStorable() }

    fun saved() = StateRestoration(registry.performSave())

    @Composable
    fun Provide(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry, content = content)

    private fun Any?.isStorable(): Boolean =
        when (this) {
            null, is String, is Number, is Boolean -> true
            is Map<*, *> -> (keys + values).all { it.isStorable() }
            is List<*> -> all { it.isStorable() }
            is MutableState<*> -> value.isStorable()
            else -> false
        }
}

private fun files(
    folder: DataFolder,
    clock: TestClock,
) = CollectionFiles(DataPlatform.desktop(), folder, clock, countingIds(IDS_AFTER_SAMPLE), {
    1
}) { Sm2(it, false) }

private const val IDS_AFTER_SAMPLE = 1_000_000L

fun <T> Outcome<T>.value(): T = (this as? Outcome.Success ?: error("Not a success: $this")).value

fun appTest(
    device: Device,
    sample: Boolean = true,
    server: FakeServer? = null,
    windows: FakeWindows? = null,
    player: FakePlayer? = null,
    freeNetwork: Flow<Boolean>? = null,
    prepare: suspend (FlashdanceCollection, Map<String, DeckId>, TestClock) -> Unit = { _, _, _ -> },
    /** Does something to the collection's file, of which there is a backup, before the app opens it. */
    spoil: ((RandomAccessFile) -> Unit)? = null,
    test: AppTest.() -> Unit,
) {
    val root = createTempDirectory("flashdance-ui-test").toFile()
    try {
        val clock = TestClock()
        val folder = DataFolder(root.toOkioPath())
        val decks =
            runBlocking {
                val files =
                    CollectionFiles(
                        DataPlatform.desktop(),
                        folder,
                        clock,
                        countingIds(),
                        { 1 },
                    ) { Sm2(it, false) }
                val collection = files.open().value()
                val run: suspend (Command) -> Done = { collection.run(it).value() }
                val at = StudySettings().days.moment(clock)
                val decks = if (sample) loadSample(at, run).first else emptyMap()
                prepare(collection, decks, clock)
                if (spoil != null) files.backUpDaily().value()
                collection.close()
                spoil?.let { RandomAccessFile(folder.collection.toFile(), "rw").use(it) }
                decks
            }
        runDesktopComposeUiTest(device.width, device.height) {
            AppTest(this, device, clock, folder, decks, server, windows, player, freeNetwork).apply {
                start()
                test()
            }
        }
    } finally {
        root.deleteRecursively()
    }
}
