package dev.flashdance.ui.app

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Wording
import dev.flashdance.data.DeviceSettings
import dev.flashdance.ui.add.FormScreen
import dev.flashdance.ui.browse.BrowseModel
import dev.flashdance.ui.browse.BrowseScreen
import dev.flashdance.ui.card.PICTURE_SHARE
import dev.flashdance.ui.debug.DebugChoices
import dev.flashdance.ui.debug.DebugMenu
import dev.flashdance.ui.decks.DecksScreen
import dev.flashdance.ui.kit.FloatingMessage
import dev.flashdance.ui.kit.LocalOverlays
import dev.flashdance.ui.kit.OverlayHost
import dev.flashdance.ui.kit.Overlays
import dev.flashdance.ui.media.LocalCardMedia
import dev.flashdance.ui.settings.ExchangeSheets
import dev.flashdance.ui.settings.LicencesScreen
import dev.flashdance.ui.settings.SettingsScreen
import dev.flashdance.ui.statistics.StatisticsScreen
import dev.flashdance.ui.study.StudyScreen
import dev.flashdance.ui.study.StudyView
import dev.flashdance.ui.theme.FlashdanceAccent
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.StudyMetrics
import dev.flashdance.ui.theme.toSafeArea
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/** All of Flashdance. [insets] are the edges the system covers; the keyboard is dealt with here. */
@Composable
fun FlashdanceApp(
    graph: FlashdanceGraph,
    insets: WindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
) {
    LaunchedEffect(graph) { graph.start() }
    val opening by graph.opening.collectAsState()
    LifecycleResumeEffect(opening) {
        graph.resumed()
        onPauseOrDispose { graph.paused() }
    }
    val chosenAccent by graph.accent.collectAsState()
    val zoom by graph.zoom.collectAsState()
    val navigator = rememberNavigator()
    var debug by remember { mutableStateOf(DebugChoices()) }
    Zoomed(zoom) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Measured without the keyboard, or it would turn a tablet into a phone.
            val layout =
                debug.layout ?: Layout.of(maxWidth, maxHeight, debug.density ?: graph.platform.density)
            FlashdanceTheme(
                layout,
                FlashdanceAccent.valueOf(chosenAccent.name),
                graph.platform.reducedMotion,
            ) {
                val overlays = remember { Overlays() }
                CompositionLocalProvider(
                    // Up here, for sheets are drawn beside the views and show cards too.
                    LocalCardMedia provides (opening as? Opening.Ready)?.model?.media,
                    LocalOverlays provides overlays,
                    LocalSafeArea provides insets.toSafeArea(),
                ) {
                    val escape = rememberEscapeKey()
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(FlashdanceTheme.colors.bgCanvas)
                            .imePadding()
                            .onKeyEvent(escape::handle),
                    ) {
                        OverlayHost(overlays) {
                            Opened(opening, graph, navigator, overlays) {
                                debug = debug.copy(open = !debug.open)
                            }
                        }
                        if (debug.open) DebugMenu(graph, debug) { debug = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun Zoomed(
    percent: Int,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val factor = percent.toFloat() / DeviceSettings.NO_ZOOM
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * factor, density.fontScale),
        content = content,
    )
}

@Composable
private fun Opened(
    opening: Opening,
    graph: FlashdanceGraph,
    navigator: Navigator,
    overlays: Overlays,
    onDebug: () -> Unit,
) = when (opening) {
    Opening.Underway -> {}
    is Opening.Failed -> FailureScreen(opening, graph)
    is Opening.Ready ->
        Views(opening.model, graph, navigator, overlays, onDebug)
}

@Composable
private fun Views(
    model: FlashdanceModel,
    graph: FlashdanceGraph,
    navigator: Navigator,
    overlays: Overlays,
    onDebug: () -> Unit,
) {
    val window = LocalWindowInfo.current.containerSize
    // As much as the largest card could give to one.
    SideEffect {
        model.media?.pictures?.most =
            IntSize(
                window.width,
                (window.height * PICTURE_SHARE).toInt(),
            )
    }
    val here = navigator.here
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val study = (here as? Place.Study)?.let(model::study)
    val turn = study?.view?.collectAsState()?.value

    val browse = model.browse.takeIf { here == Place.Browse }
    val form = if (here.isForm) model.form(here) else null
    LaunchedEffect(here) { if (!here.isForm) model.closeForm() }

    // Leaving a form with something typed in it asks first, whichever way it is left.
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun leave(to: () -> Unit) {
        val leave = {
            model.say(null)
            to()
        }
        if (form?.isDirty == true) leaving = leave else leave()
    }

    val closing by graph.closing.collectAsState()
    LaunchedEffect(closing) {
        closing?.let { quit ->
            graph.closingSeen()
            leave(quit)
        }
    }

    fun go(place: Place) {
        if (place != here) leave { navigator.go(place) }
    }

    val wantsStudy by graph.wantsStudy.collectAsState()
    LaunchedEffect(wantsStudy) {
        if (!wantsStudy) return@LaunchedEffect
        graph.studyAllSeen()
        val isStudyingAll = (here as? Place.Study)?.scope == StudyScope.All
        if (!isStudyingAll) go(Place.Study(StudyScope.All, graph.clock.now()))
    }

    fun open(place: Place) = leave { navigator.open(place) }

    fun undo() = study?.undo() ?: model.undo()

    fun search() {
        model.browse.wantsSearch = true
        go(Place.Browse)
    }

    val answer by rememberUpdatedState { asked: Asked ->
        // A sheet has to be answered first, as with the keys.
        if (overlays.isEmpty) {
            when (asked) {
                Asked.DECKS -> go(Place.Decks)
                Asked.BROWSE -> go(Place.Browse)
                Asked.STATISTICS -> go(Place.Statistics)
                Asked.SETTINGS -> go(Place.Settings)
                Asked.ADD -> go(Place.Add)
                Asked.FIND -> search()
            }
        }
    }
    LaunchedEffect(graph) { graph.asked.collect { answer(it) } }

    val shortcuts =
        Shortcuts(
            platform = graph.platform,
            study = study,
            browse = browse,
            onGo = ::go,
            onOpen = ::open,
            onSearch = ::search,
            onUndo = ::undo,
            onZoom = { if (it == 0) graph.resetZoom() else graph.zoomBy(it) },
            onDebug = onDebug,
        )
    // Keys go to whatever has the focus and then up to here. After something with the focus has gone,
    // they would go nowhere, and Space would press again what was pressed last.
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(here, overlays.isEmpty, turn?.turn, turn?.revealed) {
        if (overlays.isEmpty && !here.isForm) focus.requestFocus()
    }
    LaunchedEffect(hasFocus, overlays.isEmpty) {
        if (!hasFocus && overlays.isEmpty) focus.requestFocus()
    }
    val around =
        Around(
            model = model,
            here = here,
            onGo = ::go,
            onOpen = ::open,
            onBack = { leave { navigator.back() } },
            onFinished = { navigator.back() },
            onStudy = { go(Place.Study(it, graph.clock.now())) },
            onDebug = onDebug.takeIf { graph.platform.debug },
        )
    Box(
        Modifier
            .fillMaxSize()
            .onKeyEvent(shortcuts::handle)
            .onFocusChanged { hasFocus = it.hasFocus }
            .focusRequester(focus)
            .focusable(),
    ) {
        DesktopFrame(around.takeIf { desktop }, status = { Status(model, turn, browse, ::undo) }) {
            Places(navigator, around, graph)
        }
        if (!desktop) TouchMessage(model, here, ::undo)
    }
    ExchangeSheets(model) { backup ->
        leave {
            // What is open may not be in the backup.
            navigator.go(Place.Decks)
            graph.restore(backup)
        }
    }
    leaving?.let { leave ->
        DiscardSheet(isEdit = here is Place.Edit, onClose = { leaving = null }) {
            leaving = null
            model.closeForm()
            leave()
        }
    }
}

@Composable
private fun Places(
    navigator: Navigator,
    around: Around,
    graph: FlashdanceGraph,
) {
    val still = EnterTransition.None togetherWith ExitTransition.None
    NavDisplay(
        backStack = navigator.places,
        onBack = {
            around.model.say(null)
            navigator.back()
        },
        // The design changes views at once. A back gesture is the exception: it follows the finger.
        transitionSpec = { still },
        popTransitionSpec = { still },
        entryProvider = { place ->
            NavEntry(place, place.toString()) {
                // On the way out of a view, the one below already has its own frame around it.
                Framed(around.at(place), graph)
            }
        },
    )
}

@Composable
private fun Framed(
    around: Around,
    graph: FlashdanceGraph,
) {
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val place = around.here
    val fullScreen = place is Place.Study || (phone && (place.isForm || place.isAside))
    val view: @Composable () -> Unit = {
        when (place) {
            Place.Decks -> DecksScreen(around, graph)
            is Place.Study -> StudyScreen(around.model.study(place), around)
            Place.Browse -> BrowseScreen(around)
            Place.Statistics -> StatisticsScreen(around)
            Place.Settings -> SettingsScreen(around, graph)
            Place.Licences -> LicencesScreen(around)
            Place.Add, is Place.Edit -> FormScreen(around)
        }
    }
    if (FlashdanceTheme.layout == Layout.DESKTOP) view() else TouchFrame(around, fullScreen, view)
}

@Composable
private fun Status(
    model: FlashdanceModel,
    turn: StudyView?,
    browse: BrowseModel?,
    onUndo: () -> Unit,
) {
    val decks by model.decks.collectAsState()
    val message by model.message.collectAsState()
    val problem by model.problem.collectAsState()
    val status =
        when {
            turn?.state?.card != null -> Wording.sessionStatus(turn.state.left)
            browse?.marks?.isNotEmpty() == true -> Wording.selected(browse.count)
            browse?.view != null -> browse.view?.let { Wording.browseStatus(it.size, it.all) }.orEmpty()
            else -> decks?.let { Wording.collectionStatus(it.cards, it.reviewedToday) }.orEmpty()
        }
    StatusBar(status, message ?: problem?.let { Message(it.title, undo = false) }, onUndo)
}

/** Above the tab bar on a phone, and above the grades while studying; at the lower right on a tablet. */
@Composable
private fun BoxScope.TouchMessage(
    model: FlashdanceModel,
    here: Place,
    onUndo: () -> Unit,
) {
    val said by model.message.collectAsState()
    val problem by model.problem.collectAsState()
    val message = said ?: problem?.let { Message(it.title, undo = false) } ?: return
    LaunchedEffect(said) {
        if (said?.stays == false) {
            delay(MESSAGE_STAYS)
            model.say(null)
        }
    }
    val safe = LocalSafeArea.current
    val metrics = FlashdanceTheme.metrics
    // A form has a bar of its own over the on-screen keyboard.
    val bar = if (here.isForm && isKeyboardUp()) metrics.control else 0.dp
    val place =
        if (FlashdanceTheme.layout == Layout.PHONE) {
            val below =
                when (here) {
                    is Place.Study ->
                        maxOf(safe.bottom, Space.l) +
                            StudyMetrics.of(FlashdanceTheme.layout).message
                    Place.Settings, Place.Licences -> maxOf(safe.bottom, Space.l)
                    Place.Add, is Place.Edit -> bar + if (bar > 0.dp) Space.s else maxOf(safe.bottom, Space.l)
                    else -> maxOf(safe.bottom, Space.s) + metrics.navRow + Space.l
                }
            Modifier
                .align(
                    Alignment.BottomCenter,
                ).fillMaxWidth()
                .padding(horizontal = Space.l)
                .padding(bottom = below)
        } else {
            val right = safe.right + Space.xxl
            if (here is Place.Study) {
                Modifier.align(Alignment.BottomCenter).padding(
                    bottom =
                        safe.bottom + StudyMetrics.of(FlashdanceTheme.layout).message,
                )
            } else {
                Modifier.align(Alignment.BottomEnd).padding(
                    end = right,
                    bottom =
                        maxOf(safe.bottom, Space.s) + Space.l + bar,
                )
            }
        }
    FloatingMessage(message.text, onUndo.takeIf { message.undo }, place)
}

private val MESSAGE_STAYS = 10.seconds
