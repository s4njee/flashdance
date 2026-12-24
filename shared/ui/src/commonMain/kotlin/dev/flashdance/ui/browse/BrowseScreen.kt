package dev.flashdance.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.flashdance.core.CardStatus
import dev.flashdance.core.NoteId
import dev.flashdance.core.Wording
import dev.flashdance.ui.app.Around
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Chip
import dev.flashdance.ui.kit.Field
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.IconButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.Menu
import dev.flashdance.ui.kit.MenuItem
import dev.flashdance.ui.kit.OnBack
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.Segments
import dev.flashdance.ui.kit.Title
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.add_card
import dev.flashdance.ui.res.browse
import dev.flashdance.ui.res.card_state
import dev.flashdance.ui.res.clear_selection
import dev.flashdance.ui.res.icon_close
import dev.flashdance.ui.res.icon_sort
import dev.flashdance.ui.res.no_cards
import dev.flashdance.ui.res.no_match
import dev.flashdance.ui.res.search_hint
import dev.flashdance.ui.res.search_name
import dev.flashdance.ui.res.select_all
import dev.flashdance.ui.res.sort_menu
import dev.flashdance.ui.res.state_all
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** Every card, to look for one or to change several. */
@Composable
internal fun BrowseScreen(around: Around) {
    val model = around.model.browse
    KeepsPlace(model)
    LaunchedEffect(model) { model.follow() }
    val view = model.view ?: return
    OnBack(model.marks.isNotEmpty(), model::clearMarks)
    val onEdit = { note: NoteId -> around.onOpen(Place.Edit(note)) }
    val empty = @Composable { NoRows(view) { around.onOpen(Place.Add) } }
    when (FlashdanceTheme.layout) {
        Layout.PHONE -> OnPhone(model, view, empty)
        Layout.TABLET, Layout.TABLET_TALL -> OnTablet(model, view, onEdit, empty)
        Layout.DESKTOP -> OnDesktop(model, view, onEdit, empty)
    }
    val card = model.chosen
    if (FlashdanceTheme.layout == Layout.PHONE && model.isOpen && model.marks.isEmpty() && card != null) {
        CardSheet(model, card, onEdit)
    }
    val decks by around.model.decks.collectAsState()
    model.question?.let { question -> decks?.let { BrowseSheet(question, model, it) } }
}

/** What was looked for comes back after the system ended the app. */
@Composable
private fun KeepsPlace(model: BrowseModel) {
    val saver =
        remember(model) { Saver<BrowseModel, List<String>>({ it.kept() }, { model.apply { restore(it) } }) }
    rememberSaveable(saver = saver) { model }
}

@Composable
private fun NoRows(
    view: BrowseView,
    onAdd: () -> Unit,
) {
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Metrics.emptyList),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val none = view.all == 0
        Label(
            stringResource(if (none) Res.string.no_cards else Res.string.no_match),
            size = if (desktop) FlashdanceTheme.metrics.row else FlashdanceTheme.metrics.body,
            align = TextAlign.Center,
            lines = Int.MAX_VALUE,
        )
        if (none) FlashdanceButton(stringResource(Res.string.add_card), onAdd)
    }
}

// --- the three layouts

@Composable
private fun OnPhone(
    model: BrowseModel,
    view: BrowseView,
    empty: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val safe = LocalSafeArea.current
    val page = FlashdanceTheme.metrics.page
    // On its side the phone has room for one line above the list and not for three.
    val onItsSide = maxWidth > maxHeight
    val sides = Modifier.padding(start = safe.left + page, end = safe.right + page)
    Column {
        Column(
            Modifier.padding(top = safe.top + if (onItsSide) Space.s else page, bottom = Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            when {
                model.marks.isNotEmpty() -> SeveralHeader(model, sides, onItsSide)
                onItsSide ->
                    Row(sides, Arrangement.spacedBy(Space.m)) {
                        SearchField(model, Modifier.weight(1f))
                        Filters(model, 0.dp, 0.dp, Modifier.weight(1f))
                    }
                else -> {
                    Title(stringResource(Res.string.browse), sides.padding(horizontal = Space.xs))
                    SearchField(model, sides.fillMaxWidth())
                    Filters(model, safe.left + page, safe.right + page - Space.s, Modifier)
                }
            }
        }
        Box(Modifier.weight(1f)) { if (view.size == 0) empty() else TouchRows(model, view) }
    }
}

/** While several cards are selected: how many, and what can be done with them. */
@Composable
private fun SeveralHeader(
    model: BrowseModel,
    sides: Modifier,
    onItsSide: Boolean,
) {
    val title = @Composable { modifier: Modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            IconButton(Res.drawable.icon_close, stringResource(Res.string.clear_selection), model::clearMarks)
            Heading(
                Wording.selected(model.count),
                Modifier.weight(1f).padding(start = Space.s),
                FlashdanceTheme.metrics.row,
            )
            FlashdanceButton(stringResource(Res.string.select_all), model::markAll, kind = ButtonKind.LINK)
        }
    }
    val actions = @Composable { modifier: Modifier ->
        // As wide as its buttons: a row that scrolls has no width of its own to share out.
        Row(modifier.width(IntrinsicSize.Max), Arrangement.spacedBy(Metrics.radius)) { SeveralActions(model) }
    }
    if (onItsSide) {
        Row(sides, Arrangement.spacedBy(Space.m)) {
            title(Modifier.weight(1f))
            actions(Modifier.weight(1f).horizontalScroll(rememberScrollState()))
        }
    } else {
        title(sides)
        actions(Modifier.horizontalScroll(rememberScrollState()).then(sides))
    }
}

@Composable
private fun OnTablet(
    model: BrowseModel,
    view: BrowseView,
    onEdit: (NoteId) -> Unit,
    empty: @Composable () -> Unit,
) = Row(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f)) {
        Column(
            Modifier.padding(start = Space.m, top = Space.m, end = Space.m, bottom = Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            SearchField(model, Modifier.fillMaxWidth())
            Filters(model, 0.dp, 0.dp, Modifier)
        }
        Rule(color = FlashdanceTheme.colors.borderDefault)
        Box(Modifier.weight(1f)) { if (view.size == 0) empty() else TouchRows(model, view) }
    }
    val card = model.chosen ?: return@Row
    Upright()
    DetailPane(model, card, onEdit, Modifier.weight(1f).fillMaxHeight())
}

@Composable
private fun OnDesktop(
    model: BrowseModel,
    view: BrowseView,
    onEdit: (NoteId) -> Unit,
    empty: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= Metrics.cardList + Metrics.cardPane
    val narrowHeader = maxWidth < Metrics.cardList + Metrics.searchField
    Column {
        DesktopHeader(model, narrowHeader)
        val card = model.chosen
        if (wide) {
            Row {
                Box(Modifier.weight(1f)) { CardTable(model, view, empty) }
                if (card != null) {
                    Upright()
                    DetailPane(model, card, onEdit, Modifier.width(Metrics.cardPane).fillMaxHeight())
                }
            }
        } else {
            Box(Modifier.weight(1f)) { CardTable(model, view, empty) }
            if (card != null) {
                Rule(color = FlashdanceTheme.colors.borderDefault)
                DetailPane(model, card, onEdit, Modifier.weight(1f).fillMaxWidth(), isBelow = true)
            }
        }
    }
}

@Composable
private fun Upright() =
    Spacer(
        Modifier
            .fillMaxHeight()
            .width(
                FlashdanceTheme.hairline,
            ).background(FlashdanceTheme.colors.borderDefault),
    )

@Composable
private fun DesktopHeader(
    model: BrowseModel,
    narrow: Boolean,
) {
    val filters = @Composable {
        val name = stringResource(Res.string.card_state)
        Segments(
            states,
            model.status,
            { model.status = it },
            Modifier.semantics { contentDescription = name },
            padding = Space.s,
        ) { stateName(it) }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FlashdanceTheme.metrics.header)
            .padding(horizontal = Space.m, vertical = Space.s),
        Arrangement.spacedBy(Space.s, Alignment.CenterVertically),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Heading(stringResource(Res.string.browse), Modifier.weight(1f).padding(start = Space.xs))
            if (!narrow) filters()
            SearchField(model, Modifier.width(Metrics.searchField))
        }
        if (narrow) filters()
    }
    Rule(color = FlashdanceTheme.colors.borderDefault)
}

// --- search, filter and order

@Composable
private fun SearchField(
    model: BrowseModel,
    modifier: Modifier,
) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(model.wantsSearch) {
        if (model.wantsSearch) {
            requester.requestFocus()
            model.wantsSearch = false
        }
    }
    DisposableEffect(model) { onDispose { model.isTyping = false } }
    Field(
        model.search,
        stringResource(Res.string.search_name),
        modifier
            .focusRequester(
                requester,
            ).onFocusChanged { model.isTyping = it.isFocused }
            .onPreviewKeyEvent { event ->
                when (event.key) {
                    // From the field straight into what it found.
                    Key.DirectionDown ->
                        true.also {
                            if (event.type ==
                                KeyEventType.KeyDown
                            ) {
                                focus.clearFocus()
                            }
                        }
                    Key.Escape ->
                        model.search.text.isNotEmpty().also {
                            if (it && event.type == KeyEventType.KeyDown) model.search.clearText()
                        }
                    else -> false
                }
            },
        placeholder = stringResource(Res.string.search_hint),
        keyboard =
            KeyboardOptions(
                KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search,
            ),
        onDone = { focus.clearFocus() },
    )
}

/** Null is every state. */
private val states: List<CardStatus?> =
    listOf(null, CardStatus.NEW, CardStatus.LEARNING, CardStatus.REVIEW, CardStatus.SUSPENDED)

@Composable
private fun stateName(status: CardStatus?): String =
    status?.let(Wording::status) ?: stringResource(Res.string.state_all)

/** The states as chips that scroll sideways between [start] and [end], and beside them the order. */
@Composable
private fun Filters(
    model: BrowseModel,
    start: Dp,
    end: Dp,
    modifier: Modifier,
) {
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val name = stringResource(Res.string.card_state)
    Row(modifier.padding(end = end), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .semantics { contentDescription = name }
                .horizontalScroll(rememberScrollState())
                .padding(start = start, end = Space.s),
            horizontalArrangement = Arrangement.spacedBy(if (phone) Metrics.radius else Space.hair),
        ) {
            states.forEach { state ->
                Chip(
                    stateName(state),
                    state == model.status,
                    { model.status = state },
                    isBare = !phone,
                    padding = if (phone) Metrics.chipPadding else Space.m,
                )
            }
        }
        SortButton(model)
    }
}

/** On touch there are no column heads to press. */
@Composable
private fun SortButton(model: BrowseModel) {
    var below by remember { mutableStateOf(Offset.Zero) }
    var open by remember { mutableStateOf(false) }
    val name = stringResource(Res.string.sort_menu)
    IconButton(
        Res.drawable.icon_sort,
        name,
        { open = true },
        Modifier.onGloballyPositioned { below = it.boundsInRoot().bottomLeft },
    )
    if (!open) return
    val items =
        CardColumn.entries.map { column ->
            MenuItem(sortName(model, column, stringResource(column.title))) { model.sortBy(column.sort) }
        }
    Menu(name, below, items) { open = false }
}
