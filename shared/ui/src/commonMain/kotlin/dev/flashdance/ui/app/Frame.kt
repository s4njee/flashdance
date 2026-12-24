package dev.flashdance.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.flashdance.core.Clock
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Wording
import dev.flashdance.data.DeckListing
import dev.flashdance.sync.Syncing
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Fills
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Icon
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.panel
import dev.flashdance.ui.kit.pressable
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.add_card
import dev.flashdance.ui.res.app_name
import dev.flashdance.ui.res.browse
import dev.flashdance.ui.res.decks
import dev.flashdance.ui.res.icon_add
import dev.flashdance.ui.res.icon_browse
import dev.flashdance.ui.res.icon_decks
import dev.flashdance.ui.res.icon_settings
import dev.flashdance.ui.res.icon_statistics
import dev.flashdance.ui.res.icon_wordmark
import dev.flashdance.ui.res.main
import dev.flashdance.ui.res.settings
import dev.flashdance.ui.res.statistics
import dev.flashdance.ui.res.study_list
import dev.flashdance.ui.res.undo
import dev.flashdance.ui.settings.syncState
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private class Destination(
    val place: Place,
    val name: StringResource,
    val icon: DrawableResource,
)

private val destinations =
    listOf(
        Destination(Place.Decks, Res.string.decks, Res.drawable.icon_decks),
        Destination(Place.Browse, Res.string.browse, Res.drawable.icon_browse),
        Destination(Place.Statistics, Res.string.statistics, Res.drawable.icon_statistics),
        Destination(Place.Add, Res.string.add_card, Res.drawable.icon_add),
    )

/** What the frames around a view need. */
class Around(
    val model: FlashdanceModel,
    val here: Place,
    val onGo: (Place) -> Unit,
    /** Shows a place on top of this one, which going back returns to. */
    val onOpen: (Place) -> Unit,
    /** Closes what was opened, after asking when something typed would be lost. */
    val onBack: () -> Unit,
    /** The form has done its work. What was said about it stays. */
    val onFinished: () -> Unit,
    val onStudy: (StudyScope) -> Unit,
    /** The debug menu, behind a long press; null in a release. */
    val onDebug: (() -> Unit)?,
) {
    val isStudyingAll: Boolean get() = (here as? Place.Study)?.scope == StudyScope.All

    fun at(place: Place) = Around(model, place, onGo, onOpen, onBack, onFinished, onStudy, onDebug)
}

/**
 * A phone's or tablet's view with what the design has around it. The desktop's sidebar stays while views
 * change, so it is not here but in [DesktopFrame]. [content] keeps its state when the layout changes.
 */
@Composable
fun TouchFrame(
    around: Around,
    /** Study and Add have the whole screen on a phone; Study also on a tablet. */
    fullScreen: Boolean,
    content: @Composable () -> Unit,
) {
    val layout = FlashdanceTheme.layout
    val safe = LocalSafeArea.current
    val tablet = layout.isTablet
    val edge = if (tablet) Space.s else 0.dp
    Column(
        Modifier
            .fillMaxSize()
            .background(FlashdanceTheme.colors.bgCanvas)
            .padding(
                // The phone's views reach the edges and keep their own words clear of them.
                start = if (tablet) safe.left + edge else edge,
                top = if (tablet) safe.top + edge else edge,
                end = if (tablet) safe.right + edge else edge,
                bottom = if (tablet) maxOf(safe.bottom, edge) else edge,
            ),
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(edge)) {
            if (tablet && !fullScreen) Sidebar(around)
            Box((if (tablet) Modifier.panel() else Modifier).weight(1f).fillMaxHeight()) {
                content()
                // What is scrolled up does not show behind the system's clock.
                if (!tablet) {
                    Box(Modifier.fillMaxWidth().height(safe.top).background(FlashdanceTheme.colors.bgCanvas))
                }
            }
        }
        if (layout == Layout.PHONE && !fullScreen && !isKeyboardUp()) TabBar(around)
    }
}

/** The on-screen keyboard is showing, and there is no room to spare. */
@Composable
internal fun isKeyboardUp(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

/** The desktop's sidebar, and the panel with its status bar around whatever view is shown. */
@Composable
fun DesktopFrame(
    around: Around?,
    status: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    // The same tree with and without the sidebar, so a window made narrow and wide again loses nothing.
    val desktop = around != null
    val edge = if (desktop) Space.s else 0.dp
    Row(
        Modifier
            .fillMaxSize()
            .background(FlashdanceTheme.colors.bgCanvas)
            .padding(start = edge / 2, top = edge, end = edge, bottom = edge),
        horizontalArrangement = Arrangement.spacedBy(edge),
    ) {
        if (around != null) Sidebar(around)
        Column((if (desktop) Modifier.panel() else Modifier).weight(1f).fillMaxHeight()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            if (desktop) status()
        }
    }
}

@Composable
private fun Sidebar(around: Around) {
    val metrics = FlashdanceTheme.metrics
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val name = stringResource(Res.string.main)
    val edge = if (desktop) Space.xs else Space.s
    Column(
        Modifier
            .width(metrics.sidebar)
            .fillMaxHeight()
            .semantics { paneTitle = name }
            .padding(horizontal = if (desktop) 0.dp else Space.xs)
            .padding(bottom = edge),
    ) {
        Destinations(
            around,
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = edge),
        )
        around.model.syncing?.let { SyncLine(it, around.model.clock) }
        NavRow(
            name = stringResource(Res.string.settings),
            chosen = around.here.isAside,
            onClick = { around.onGo(Place.Settings) },
            icon = Res.drawable.icon_settings,
        )
    }
}

/** How sync stands, quietly. On a phone Settings says it. */
@Composable
private fun SyncLine(
    syncing: Syncing,
    clock: Clock,
) {
    val state = syncState(syncing, clock) ?: return
    Label(
        state.text,
        Modifier.padding(
            horizontal = if (FlashdanceTheme.layout == Layout.DESKTOP) Space.s else Space.m,
            vertical = Space.xs,
        ),
        size = FlashdanceTheme.metrics.caption,
        color =
            if (state.needsPerson) {
                FlashdanceTheme.colors.stateLearning
            } else {
                FlashdanceTheme.colors.textFaint
            },
        lines = 2,
    )
}

/** The views, and the decks to study. */
@Composable
private fun Destinations(
    around: Around,
    modifier: Modifier,
) {
    val metrics = FlashdanceTheme.metrics
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val decks by around.model.decks.collectAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (desktop) Space.hair else Space.xl)) {
        Wordmark(around.onDebug)
        Column(verticalArrangement = Arrangement.spacedBy(Space.hair)) {
            destinations.forEach { place ->
                NavRow(
                    name = stringResource(place.name),
                    chosen = around.here == place.place,
                    onClick = { around.onGo(place.place) },
                    icon = place.icon,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.hair)) {
            val rows = decks?.decks.orEmpty()
            if (rows.isNotEmpty()) {
                Label(
                    stringResource(Res.string.study_list),
                    Modifier.padding(
                        start = if (desktop) Space.s else Space.m,
                        top = if (desktop) Space.l else 0.dp,
                        bottom = Space.xs,
                    ),
                    size = metrics.label,
                    weight = FontWeight.Medium,
                )
            }
            rows.forEach { deck -> DeckNavRow(deck, around) }
        }
    }
}

@Composable
private fun DeckNavRow(
    deck: DeckListing,
    around: Around,
) {
    val scope = StudyScope.One(deck.deck.id)
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    NavRow(
        name = deck.deck.name,
        chosen = (around.here as? Place.Study)?.scope == scope,
        onClick = { around.onStudy(scope) },
        start =
            when {
                deck.parent == null -> if (desktop) Space.s else Space.m + Space.hair
                desktop -> Space.xxl
                else -> Space.xxxl
            },
        end = deck.counts.total.toString(),
        spoken = Wording.deckActionSpoken(deck.counts, deck.deck.name),
    )
}

@Composable
private fun NavRow(
    name: String,
    chosen: Boolean,
    onClick: () -> Unit,
    icon: DrawableResource? = null,
    start: Dp = if (FlashdanceTheme.layout == Layout.DESKTOP) Space.s else Space.m,
    end: String? = null,
    spoken: String? = null,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val source = remember { MutableInteractionSource() }
    val text = if (chosen) colors.textPrimary else colors.textMuted
    val size = if (FlashdanceTheme.layout == Layout.DESKTOP) metrics.label else metrics.body
    val rest = if (chosen) colors.washSelected else colors.washSelected.copy(alpha = 0f)
    Row(
        Modifier
            .fillMaxWidth()
            .semantics {
                selected = chosen
                if (spoken != null) contentDescription = spoken
            }.pressable(source, role = Role.Tab, onClick = onClick)
            .background(
                Fills(rest, if (chosen) rest else colors.washHover).of(source),
                RoundedCornerShape(Metrics.radius),
            ).heightIn(min = metrics.navRow)
            .padding(start = start, end = if (FlashdanceTheme.layout == Layout.DESKTOP) Space.s else Space.m),
        horizontalArrangement = Arrangement.spacedBy(metrics.navGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, metrics.navIcon, text)
        Label(name, Modifier.weight(1f), size, text)
        if (end != null) Label(end, size = size, color = if (chosen) colors.textMuted else colors.textFaint)
    }
}

@Composable
private fun Wordmark(onDebug: (() -> Unit)?) {
    val metrics = FlashdanceTheme.metrics
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val color = FlashdanceTheme.colors.textPrimary
    Row(
        Modifier
            .then(onDebug?.let { Modifier.onLongPress(it) } ?: Modifier)
            .heightIn(min = if (desktop) metrics.deckRow else metrics.control - Space.m)
            .padding(horizontal = if (desktop) Space.s else Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Res.drawable.icon_wordmark, metrics.wordmarkIcon, color)
        Label(
            stringResource(Res.string.app_name),
            size = if (desktop) metrics.label else metrics.wordmark,
            color = color,
            weight = FontWeight.SemiBold,
        )
    }
}

/** For the debug menu, which nothing on the screen shows the way to. */
@Composable
internal fun Modifier.onLongPress(action: () -> Unit): Modifier =
    combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onLongClick = action,
        onClick = {},
    )

@Composable
private fun TabBar(around: Around) = LargestText(TAB_TEXT) { TabBarContent(around) }

/** Beyond this the names of the tabs no longer fit beside each other. */
private const val TAB_TEXT = 1.3f

@Composable
internal fun LargestText(
    scale: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, minOf(density.fontScale, scale)),
        content = content,
    )
}

@Composable
private fun TabBarContent(around: Around) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val safe = LocalSafeArea.current
    Column(Modifier.background(colors.bgCanvas)) {
        Rule(color = colors.borderDefault)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = safe.left + Space.s, end = safe.right + Space.s)
                // The home indicator has its own space, which the design overlaps a little.
                .padding(top = Metrics.radius, bottom = maxOf(Metrics.radius, safe.bottom - Space.xs)),
        ) {
            destinations.forEach { place ->
                val chosen = around.here == place.place
                val color = if (chosen) colors.textPrimary else colors.textMuted
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .weight(1f)
                        .semantics { selected = chosen }
                        .pressable(source, role = Role.Tab) { around.onGo(place.place) }
                        .heightIn(min = metrics.navRow),
                    verticalArrangement = Arrangement.spacedBy(metrics.navGap, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(place.icon, metrics.navIcon, color)
                    Label(stringResource(place.name), size = metrics.label, color = color)
                }
            }
        }
    }
}

/** The line at the foot of the desktop's panel: how things stand, and what just happened. */
@Composable
fun StatusBar(
    status: String,
    message: Message?,
    onUndo: () -> Unit,
) {
    val colors = FlashdanceTheme.colors
    Rule(color = colors.borderDefault)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FlashdanceTheme.metrics.control)
            .padding(horizontal = Space.l),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(status, color = colors.textFaint)
        if (message != null) {
            Label(
                message.text,
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.textPrimary,
                align = TextAlign.End,
                lines = 2,
            )
            if (message.undo) {
                FlashdanceButton(
                    stringResource(Res.string.undo),
                    onUndo,
                    kind = ButtonKind.LINK,
                    height = FlashdanceTheme.metrics.rowControl - Space.xs,
                    padding = Space.xs,
                )
            }
        }
    }
}
