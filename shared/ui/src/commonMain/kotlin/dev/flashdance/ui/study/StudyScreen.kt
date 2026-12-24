package dev.flashdance.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Turn
import dev.flashdance.core.Wording
import dev.flashdance.ui.app.Around
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.card.CardLayout
import dev.flashdance.ui.card.StudyCard
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.IconButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.ProgressLine
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.browse
import dev.flashdance.ui.res.close
import dev.flashdance.ui.res.decks
import dev.flashdance.ui.res.edit
import dev.flashdance.ui.res.icon_back
import dev.flashdance.ui.res.icon_close
import dev.flashdance.ui.res.progress
import dev.flashdance.ui.res.show_in_browse
import dev.flashdance.ui.res.suspend
import dev.flashdance.ui.res.undo
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.FullSize
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.StudyMetrics
import org.jetbrains.compose.resources.stringResource

/** One card after the other, until none is left for today. */
@Composable
internal fun StudyScreen(
    model: StudyModel,
    around: Around,
) {
    val view by model.view.collectAsState()
    KeepsRevealed(model, view)
    val shown = view?.takeIf { it.state.card != null }
    LaunchedEffect(model, shown?.turn, shown?.revealed) {
        if (shown != null) model.cameUp(shown.turn, shown.revealed)
    }
    val decks by around.model.decks.collectAsState()
    val deck =
        when (val scope = model.place.scope) {
            StudyScope.All -> Wording.ALL_DECKS
            is StudyScope.One -> {
                val found = decks?.decks?.find { it.deck.id == scope.deck }
                // Deleted in the meantime, here or on another device.
                LaunchedEffect(found, decks) {
                    if (decks != null && found == null) around.onGo(Place.Decks)
                }
                found?.deck?.name.orEmpty()
            }
        }
    val onBack = { around.onGo(Place.Decks) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On its side the phone is too short for a bar under the card, and for buttons on it.
        val onItsSide = FlashdanceTheme.layout == Layout.PHONE && maxWidth > maxHeight
        Session(model, view, deck, around, onBack, onItsSide)
    }
}

@Composable
private fun Session(
    model: StudyModel,
    view: StudyView?,
    deck: String,
    around: Around,
    onBack: () -> Unit,
    onItsSide: Boolean,
) = Column(Modifier.fillMaxSize()) {
    if (FlashdanceTheme.layout == Layout.PHONE) {
        PhoneHeader(model, view, onItsSide, onBack, around.onOpen)
    } else {
        WideHeader(model, view, deck, onBack, around.onOpen)
    }
    val shown = view
    Box(Modifier.weight(1f).fillMaxWidth()) {
        when (val turn = shown?.state?.turn) {
            null -> {}
            is Turn.Show -> CardAndGrades(model, shown, onItsSide, around.onOpen)
            is Turn.Wait -> Waiting(model, turn, onBack)
            Turn.Done -> Done(shown.state, deck, around, onBack)
        }
    }
}

/** When the system ends the app and brings it back, an answer that was showing still shows. */
@Composable
private fun KeepsRevealed(
    model: StudyModel,
    view: StudyView?,
) {
    var kept by rememberSaveable { mutableStateOf<String?>(null) }
    remember(model) { kept?.let(model::restoreRevealed) }
    if (view == null) return
    val now =
        view.state.card
            ?.card
            ?.id
            ?.toString()
            .takeIf { view.revealed }
    SideEffect { kept = now }
}

@Composable
private fun PhoneHeader(
    model: StudyModel,
    view: StudyView?,
    withActions: Boolean,
    onBack: () -> Unit,
    onOpen: (Place) -> Unit,
) {
    val safe = LocalSafeArea.current
    Row(
        Modifier.padding(start = safe.left + Space.s, top = safe.top + Space.s, end = safe.right + Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Res.drawable.icon_close, stringResource(Res.string.close), onBack)
        ProgressLine(
            view?.state?.progress ?: 0,
            stringResource(Res.string.progress),
            StudyMetrics.of(Layout.PHONE).progress,
            Modifier.weight(1f),
            rounded = true,
            track = FlashdanceTheme.colors.bgTrack,
        )
        Action(stringResource(Res.string.undo), model::undo, enabled = view?.canUndo == true)
        if (withActions && view?.state?.card != null) CardActions(model, onOpen)
    }
}

/** The tablet's and the desktop's, which differ in how they show the way back. */
@Composable
private fun WideHeader(
    model: StudyModel,
    view: StudyView?,
    deck: String,
    onBack: () -> Unit,
    onOpen: (Place) -> Unit,
) {
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val metrics = FlashdanceTheme.metrics
    Row(
        Modifier.fillMaxWidth().heightIn(min = metrics.header).padding(horizontal = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Action(stringResource(Res.string.decks), onBack, back = !desktop)
        if (desktop) {
            Label(CRUMB, Modifier.clearAndSetSemantics {}, color = FlashdanceTheme.colors.textFaint)
        }
        Heading(
            deck,
            Modifier.weight(1f).padding(start = if (desktop) Space.xs else 0.dp),
            if (desktop) metrics.body else metrics.row,
        )
        Action(stringResource(Res.string.undo), model::undo, enabled = view?.canUndo == true)
        if (view?.state?.card != null) CardActions(model, onOpen)
    }
    ProgressLine(
        view?.state?.progress ?: 0,
        stringResource(Res.string.progress),
        StudyMetrics.of(FlashdanceTheme.layout).progress,
    )
}

private const val CRUMB = "›"

@Composable
private fun CardActions(
    model: StudyModel,
    onOpen: (Place) -> Unit,
) {
    Action(stringResource(Res.string.edit), { model.note?.let { onOpen(Place.Edit(it)) } })
    Action(stringResource(Res.string.suspend), model::suspendCard)
    val whole = stringResource(Res.string.show_in_browse)
    // Three names have to fit a narrow phone.
    val name = if (FlashdanceTheme.layout == Layout.PHONE) stringResource(Res.string.browse) else whole
    Action(name, {
        model.chooseInBrowse()
        onOpen(Place.Browse)
    }, spoken = whole)
}

@Composable
private fun Action(
    name: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    back: Boolean = false,
    spoken: String? = null,
) = FlashdanceButton(
    name,
    onClick,
    kind = ButtonKind.QUIET,
    enabled = enabled,
    padding = if (FlashdanceTheme.layout == Layout.DESKTOP) Space.s else Space.m,
    icon = if (back) Res.drawable.icon_back else null,
    spoken = spoken,
)

@Composable
private fun CardAndGrades(
    model: StudyModel,
    view: StudyView,
    onItsSide: Boolean,
    onOpen: (Place) -> Unit,
) = when (FlashdanceTheme.layout) {
    Layout.DESKTOP -> OnDesktop(model, view)
    Layout.TABLET -> WithRails(model, view, CardLayout.TABLET)
    Layout.TABLET_TALL -> WithBar(model, view, CardLayout.TABLET, onOpen)
    Layout.PHONE ->
        if (onItsSide) {
            WithRails(model, view, CardLayout.PHONE)
        } else {
            WithBar(model, view, CardLayout.PHONE, onOpen)
        }
}

@Composable
private fun OnDesktop(
    model: StudyModel,
    view: StudyView,
) {
    val sizes = StudyMetrics.of(Layout.DESKTOP)
    Box(
        Modifier.fillMaxSize().padding(horizontal = Space.l, vertical = Space.xxxl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = StudyMetrics.cardWidth),
            verticalArrangement = Arrangement.spacedBy(sizes.gap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f, fill = false)) {
                FullSize {
                    Card(model, view, CardLayout.DESKTOP, Modifier.heightIn(min = StudyMetrics.cardHeight))
                }
            }
            if (view.revealed) DesktopGrades(model, view) else DesktopShowAnswer(model)
        }
    }
}

/** The grades under the card, which is as tall as the screen allows. */
@Composable
private fun WithBar(
    model: StudyModel,
    view: StudyView,
    card: CardLayout,
    onOpen: (Place) -> Unit,
) {
    val sizes = StudyMetrics.of(FlashdanceTheme.layout)
    val phone = card == CardLayout.PHONE
    val safe = LocalSafeArea.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(
                start = sizes.gap,
                top = if (phone) Space.s else sizes.gap,
                end = sizes.gap,
                bottom = if (phone) maxOf(safe.bottom, sizes.gap) else sizes.gap,
            ),
        verticalArrangement = Arrangement.spacedBy(sizes.gap),
    ) {
        Card(model, view, card, Modifier.weight(1f).fillMaxWidth(), onOpen.takeIf { phone })
        if (view.revealed) GradeBar(model, view) else ShowAnswer(model, Modifier.fillMaxWidth(), sizes.button)
    }
}

/** The grades at both sides, where the thumbs are. */
@Composable
private fun WithRails(
    model: StudyModel,
    view: StudyView,
    card: CardLayout,
) {
    val sizes = StudyMetrics.of(FlashdanceTheme.layout)
    val phone = card == CardLayout.PHONE
    val safe = LocalSafeArea.current
    Row(
        Modifier
            .fillMaxSize()
            .padding(
                start = sizes.gap + if (phone) safe.left else 0.dp,
                top = if (phone) Space.s else sizes.gap,
                end = sizes.gap + if (phone) safe.right else 0.dp,
                bottom = if (phone) maxOf(safe.bottom, Space.s) else sizes.gap,
            ),
        horizontalArrangement = Arrangement.spacedBy(sizes.gap),
        verticalAlignment = Alignment.Bottom,
    ) {
        LeftRail(model, view)
        Card(model, view, card, Modifier.weight(1f).align(Alignment.CenterVertically).fillMaxSize())
        RightRail(model, view)
    }
}

@Composable
private fun Card(
    model: StudyModel,
    view: StudyView,
    layout: CardLayout,
    modifier: Modifier,
    /** Where its own actions lead; without it, they stand somewhere else. */
    onOpen: ((Place) -> Unit)? = null,
) {
    val shown = view.state.card ?: return
    val foot: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
        ) { onOpen?.let { CardActions(model, it) } }
    }
    StudyCard(
        face = shown.face ?: return,
        status = shown.card.status,
        deck = shown.deckName,
        layout = layout,
        revealed = view.revealed,
        waiting = view.state.left.total - 1,
        turn = view.turn,
        modifier = modifier,
        foot = foot.takeIf { onOpen != null },
    )
}
