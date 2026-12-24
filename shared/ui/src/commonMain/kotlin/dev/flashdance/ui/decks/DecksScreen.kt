package dev.flashdance.ui.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Command
import dev.flashdance.core.DeckCounts
import dev.flashdance.core.DeckId
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Wording
import dev.flashdance.data.DeckListing
import dev.flashdance.data.DecksToday
import dev.flashdance.ui.app.Around
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.app.onLongPress
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Fills
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.Icon
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.StackedBar
import dev.flashdance.ui.kit.Tally
import dev.flashdance.ui.kit.Title
import dev.flashdance.ui.kit.panel
import dev.flashdance.ui.kit.pressable
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.deck_created
import dev.flashdance.ui.res.decks
import dev.flashdance.ui.res.icon_next
import dev.flashdance.ui.res.import_action
import dev.flashdance.ui.res.new_deck
import dev.flashdance.ui.res.no_decks_text
import dev.flashdance.ui.res.no_decks_title
import dev.flashdance.ui.res.settings
import dev.flashdance.ui.res.state_learning
import dev.flashdance.ui.res.state_new
import dev.flashdance.ui.res.state_review
import dev.flashdance.ui.res.study_all
import dev.flashdance.ui.res.sync_first_run
import dev.flashdance.ui.settings.SyncSetUpSheet
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** What the parts of the Decks view can ask for. */
internal class DeckActions(
    val onStudy: (StudyScope) -> Unit,
    val onOpenForm: () -> Unit,
    val onCloseForm: () -> Unit,
    val onCreate: (String) -> Unit,
    val onMenu: (DeckId, Offset) -> Unit,
)

private class OpenMenu(
    val deck: DeckId,
    val at: Offset,
)

/** What there is to study today, deck by deck, and what was done before. */
@Composable
internal fun DecksScreen(
    around: Around,
    graph: FlashdanceGraph,
) {
    val model = around.model
    val today = model.decks.collectAsState().value ?: return
    var naming by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf<OpenMenu?>(null) }
    var asking by rememberSaveable(stateSaver = DeckQuestion.saver) { mutableStateOf(null) }
    val actions =
        DeckActions(
            onStudy = around.onStudy,
            onOpenForm = { naming = true },
            onCloseForm = { naming = false },
            onCreate = {
                naming = false
                model.run(Command.CreateDeck(it), Res.string.deck_created)
            },
            onMenu = { deck, at -> menu = OpenMenu(deck, at) },
        )
    Column(Modifier.fillMaxSize()) {
        if (FlashdanceTheme.layout == Layout.DESKTOP) DesktopHeader(today, actions)
        Content(around, today, naming, actions)
    }

    model.syncSetUp?.let {
        val place =
            model.syncing
                ?.place
                ?.collectAsState()
                ?.value
        if (today.decks.isEmpty()) SyncSetUpSheet(it, place, graph)
    }

    fun find(deck: DeckId) = today.decks.find { it.deck.id == deck }
    menu?.let { open ->
        find(open.deck)?.let { deck ->
            DeckMenu(deck, today, open.at, onAsk = { asking = it }, onClose = { menu = null })
        }
    }
    asking?.let { question ->
        find(question.deck)?.let { DeckSheet(question, it, today, model) { asking = null } }
    }
}

@Composable
private fun Content(
    around: Around,
    today: DecksToday,
    naming: Boolean,
    actions: DeckActions,
) {
    val metrics = FlashdanceTheme.metrics
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val safe = LocalSafeArea.current
    val side = Modifier.padding(horizontal = if (phone) Space.xs else 0.dp)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = metrics.page + if (phone) safe.left else 0.dp,
                top = metrics.pageTop + if (phone) safe.top else 0.dp,
                end = metrics.page + if (phone) safe.right else 0.dp,
                bottom = maxOf(metrics.pageTop, Space.xxl),
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.section),
    ) {
        if (today.decks.isEmpty()) {
            FirstRun(naming, actions, around.model, around.onDebug, side)
            if (phone) SettingsRow(around)
            return@Column
        }
        Today(today, actions, around.onDebug, side)
        BoxWithConstraints {
            // The table needs room for its columns, more of it when the text is larger.
            val wide = maxWidth / LocalDensity.current.fontScale >= Metrics.table
            Column {
                if (phone ||
                    !wide
                ) {
                    DeckList(today.decks, naming, actions)
                } else {
                    DeckTable(today.decks, naming, actions)
                }
            }
        }
        Heatmap(around.model, side)
        if (phone) SettingsRow(around)
    }
}

/** Where there is no sidebar, the settings are found under everything else. */
@Composable
private fun SettingsRow(around: Around) {
    val source = remember { MutableInteractionSource() }
    val colors = FlashdanceTheme.colors
    Row(
        Modifier
            .panel()
            .fillMaxWidth()
            .pressable(source, radius = Metrics.panelRadius) { around.onGo(Place.Settings) }
            .background(Fills(Color.Transparent, colors.washHover).of(source))
            .heightIn(min = Metrics.listRow)
            .padding(horizontal = Metrics.listStart),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            stringResource(Res.string.settings),
            Modifier.weight(1f),
            FlashdanceTheme.metrics.row,
            colors.textPrimary,
        )
        Icon(Res.drawable.icon_next, Space.l, colors.textFaint)
    }
}

@Composable
private fun DesktopHeader(
    today: DecksToday,
    actions: DeckActions,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FlashdanceTheme.metrics.header)
            .padding(horizontal = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Heading(stringResource(Res.string.decks), Modifier.weight(1f).padding(start = Space.xs))
        if (today.decks.isNotEmpty()) HeaderButtons(today, actions)
    }
    Rule(color = FlashdanceTheme.colors.borderDefault)
}

@Composable
private fun HeaderButtons(
    today: DecksToday,
    actions: DeckActions,
) {
    FlashdanceButton(stringResource(Res.string.new_deck), actions.onOpenForm)
    FlashdanceButton(
        stringResource(Res.string.study_all),
        { actions.onStudy(StudyScope.All) },
        kind = ButtonKind.PRIMARY,
        enabled = today.total.total > 0,
    )
}

/** How much there is to study, and of what. */
@Composable
private fun Today(
    today: DecksToday,
    actions: DeckActions,
    onDebug: (() -> Unit)?,
    modifier: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.l)) {
    val layout = FlashdanceTheme.layout
    val headline = Wording.headline(today.total.total)
    val secret = if (layout == Layout.PHONE && onDebug != null) Modifier.onLongPress(onDebug) else Modifier
    if (layout.isTablet) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Title(headline, Modifier.weight(1f))
            HeaderButtons(today, actions)
        }
    } else {
        Title(headline, secret)
    }
    Counts(today.total)
    if (layout == Layout.PHONE) {
        FlashdanceButton(
            stringResource(Res.string.study_all),
            { actions.onStudy(StudyScope.All) },
            Modifier.fillMaxWidth(),
            kind = ButtonKind.PRIMARY,
            enabled = today.total.total > 0,
            height = Metrics.bigButton,
            size = FlashdanceTheme.metrics.row,
            weight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Counts(counts: DeckCounts) {
    val colors = FlashdanceTheme.colors
    StackedBar(
        listOf(
            counts.new to colors.stateNew,
            counts.learning to colors.stateLearning,
            counts.review to colors.stateReview,
        ),
    )
    FlowRow(
        horizontalArrangement =
            Arrangement.spacedBy(
                if (FlashdanceTheme.layout ==
                    Layout.PHONE
                ) {
                    Space.xl
                } else {
                    Space.xxl
                },
            ),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Tally(CardStatus.NEW, stringResource(Res.string.state_new), counts.new)
        Tally(CardStatus.LEARNING, stringResource(Res.string.state_learning), counts.learning)
        Tally(CardStatus.REVIEW, stringResource(Res.string.state_review), counts.review)
    }
}

/** Before there is a deck. */
@Composable
private fun FirstRun(
    naming: Boolean,
    actions: DeckActions,
    model: FlashdanceModel,
    onDebug: (() -> Unit)?,
    modifier: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.l)) {
    Title(stringResource(Res.string.no_decks_title), onDebug?.let { Modifier.onLongPress(it) } ?: Modifier)
    Label(
        stringResource(Res.string.no_decks_text),
        size = FlashdanceTheme.metrics.paragraph,
        lines = Int.MAX_VALUE,
    )
    if (naming) {
        NewDeckForm(actions)
    } else {
        FlashdanceButton(stringResource(Res.string.new_deck), actions.onOpenForm, kind = ButtonKind.PRIMARY)
    }
    model.exchange?.let { FlashdanceButton(stringResource(Res.string.import_action), it::choose) }
    model.syncSetUp?.let { FlashdanceButton(stringResource(Res.string.sync_first_run), it::open) }
}

internal val DeckListing.isInside: Boolean get() = parent != null
