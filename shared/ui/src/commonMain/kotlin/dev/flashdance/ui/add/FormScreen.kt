package dev.flashdance.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import dev.flashdance.core.CardFace
import dev.flashdance.core.MediaSide
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Wording
import dev.flashdance.data.DecksToday
import dev.flashdance.ui.app.Around
import dev.flashdance.ui.app.Notice
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.card.CardPanel
import dev.flashdance.ui.card.StillCard
import dev.flashdance.ui.decks.staysAboveKeyboard
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Chip
import dev.flashdance.ui.kit.Field
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.LocalOverlays
import dev.flashdance.ui.kit.OnBack
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.Segments
import dev.flashdance.ui.kit.Sheet
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.add
import dev.flashdance.ui.res.add_card
import dev.flashdance.ui.res.add_needs_deck_text
import dev.flashdance.ui.res.add_needs_deck_title
import dev.flashdance.ui.res.back_to_decks
import dev.flashdance.ui.res.cancel
import dev.flashdance.ui.res.card_type
import dev.flashdance.ui.res.close
import dev.flashdance.ui.res.column_deck
import dev.flashdance.ui.res.edit_card
import dev.flashdance.ui.res.field_back
import dev.flashdance.ui.res.field_front
import dev.flashdance.ui.res.field_media
import dev.flashdance.ui.res.field_note
import dev.flashdance.ui.res.field_tags
import dev.flashdance.ui.res.field_text
import dev.flashdance.ui.res.gap_button
import dev.flashdance.ui.res.gap_spoken
import dev.flashdance.ui.res.help_basic
import dev.flashdance.ui.res.help_cloze
import dev.flashdance.ui.res.help_reversed
import dev.flashdance.ui.res.next
import dev.flashdance.ui.res.nothing_hidden
import dev.flashdance.ui.res.preview
import dev.flashdance.ui.res.save
import dev.flashdance.ui.res.save_losing_title
import dev.flashdance.ui.res.type_basic
import dev.flashdance.ui.res.type_cloze
import dev.flashdance.ui.res.type_reversed
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.layout.Layout as Arrange

/** The fields in the order the keyboard goes through them. */
private enum class Part { FRONT, BACK, NOTE, TAGS }

/** Where typing goes, so that keys and the bar over the keyboard can move it. */
private class Writing(
    val form: FormModel,
) {
    private val places = Part.entries.associateWith { FocusRequester() }
    var here by mutableStateOf<Part?>(null)

    val parts: List<Part> get() = Part.entries.filter { it != Part.BACK || form.kind != NoteKind.CLOZE }

    fun place(part: Part): Modifier =
        Modifier
            .focusRequester(places.getValue(part))
            .onFocusChanged {
                if (it.isFocused) {
                    here = part
                } else if (here == part) {
                    here = null
                }
            }

    fun goTo(part: Part) = places.getValue(part).requestFocus()

    val next: Part? get() = here?.let { parts.getOrNull(parts.indexOf(it) + 1) }
}

/** Makes cards, or changes the note behind them. */
@Composable
internal fun FormScreen(around: Around) {
    val form = remember(around.model, around.here) { around.model.form(around.here) }
    KeepsDraft(form)
    val decks by around.model.decks.collectAsState()
    LaunchedEffect(form.isFinished) { if (form.isFinished) around.onFinished() }
    val today = decks ?: return
    LaunchedEffect(form, today, form.isReady) { form.settleOn(today) }
    OnBack(form.isDirty, around.onBack)
    if (today.decks.isEmpty()) {
        Notice(
            stringResource(Res.string.add_needs_deck_title),
            stringResource(Res.string.add_needs_deck_text),
        ) {
            FlashdanceButton(
                stringResource(Res.string.back_to_decks),
                { around.onGo(Place.Decks) },
                kind = ButtonKind.PRIMARY,
            )
        }
        return
    }
    val writing = remember(form) { Writing(form) }
    KeepsFocus(writing)
    val focus = LocalFocusManager.current
    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            event.type == KeyEventType.KeyDown &&
                keys(event, form, around.model::undo) {
                    focus.moveFocus(
                        if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next,
                    )
                }
        },
    ) {
        Header(form, around)
        Box(Modifier.weight(1f)) { if (form.isReady) Body(form, today, writing) }
        KeyboardBar(writing)
    }
    if (form.losing > 0) LosingSheet(form)
}

/** What the fields would otherwise take for themselves. */
private fun keys(
    event: KeyEvent,
    form: FormModel,
    onUndo: () -> Unit,
    onTab: () -> Unit,
): Boolean {
    val command = event.isCtrlPressed || event.isMetaPressed
    when {
        event.key == Key.Tab && !command -> onTab()
        !command -> return false
        event.key == Key.Enter || event.key == Key.NumPadEnter -> form.save()
        event.key == Key.C && event.isShiftPressed && form.kind == NoteKind.CLOZE -> form.hideSelection()
        event.key == Key.Z && !event.isShiftPressed && !form.canUndoTyping -> onUndo()
        else -> return false
    }
    return true
}

/** What was typed comes back after the system ended the app. */
@Composable
private fun KeepsDraft(form: FormModel) {
    val saver =
        remember(form) { Saver<FormModel, List<String>>({ form.draft() }, { form.apply { restore(it) } }) }
    rememberSaveable(saver = saver) { form }
}

@Composable
private fun KeepsFocus(writing: Writing) {
    val form = writing.form
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val overlays = LocalOverlays.current
    var last by remember { mutableStateOf<Part?>(null) }
    LaunchedEffect(writing.here) { writing.here?.let { last = it } }
    // On touch, opening the form does not bring up the keyboard over it.
    LaunchedEffect(form.isReady) { if (form.isReady && desktop) writing.goTo(Part.FRONT) }
    LaunchedEffect(form.added) { if (form.added > 0) writing.goTo(Part.FRONT) }
    // After a question the cursor is back where it was.
    LaunchedEffect(overlays.isEmpty) {
        if (overlays.isEmpty) last?.takeIf { it in writing.parts }?.let(writing::goTo)
    }
}

@Composable
private fun Header(
    form: FormModel,
    around: Around,
) {
    val metrics = FlashdanceTheme.metrics
    val title = stringResource(if (form.isEditing) Res.string.edit_card else Res.string.add_card)
    val close = @Composable { FlashdanceButton(stringResource(Res.string.close), around.onBack) }
    val save = @Composable {
        FlashdanceButton(
            stringResource(if (form.isEditing) Res.string.save else Res.string.add),
            form::save,
            kind = ButtonKind.PRIMARY,
            enabled = form.canSave,
        )
    }
    if (FlashdanceTheme.layout == Layout.PHONE) {
        val safe = LocalSafeArea.current
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = safe.left + Space.l, top = safe.top + Space.s, end = safe.right + Space.l)
                .padding(bottom = Space.s),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            close()
            Heading(title, Modifier.weight(1f, fill = false).padding(horizontal = Space.s), metrics.row)
            save()
        }
        return
    }
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    Row(
        Modifier.fillMaxWidth().heightIn(min = metrics.header).padding(horizontal = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Heading(
            title,
            Modifier.weight(1f).padding(start = if (desktop) Space.xs else Space.m),
            if (desktop) metrics.body else metrics.row,
        )
        close()
        save()
    }
    Rule(color = FlashdanceTheme.colors.borderDefault)
}

@Composable
private fun Body(
    form: FormModel,
    decks: DecksToday,
    writing: Writing,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val metrics = FlashdanceTheme.metrics
    val height = maxHeight
    val scrolls = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
    when (FlashdanceTheme.layout) {
        Layout.PHONE ->
            Column(scrolls.padding(top = Space.m, bottom = Space.xxxl + Space.l)) {
                Fields(form, decks, writing)
            }
        Layout.TABLET, Layout.TABLET_TALL ->
            FormAndPreview(
                scrolls.padding(Space.xxl),
                beside = FlashdanceTheme.layout == Layout.TABLET,
                extra = 0.dp,
                gap = Space.xxl,
                fill = height - Space.xxl * 2,
                form = { Fields(form, decks, writing) },
                preview = { Preview(form, StillCard.TABLET_PREVIEW) },
            )
        Layout.DESKTOP -> {
            val gap = Space.xxxl
            FormAndPreview(
                scrolls.padding(metrics.page),
                beside = maxWidth - metrics.page * 2 >= Metrics.formWidth + gap + Metrics.previewWidth,
                extra = Metrics.formWidth - Metrics.previewWidth,
                gap = gap,
                fill = null,
                form = { Fields(form, decks, writing) },
                preview = {
                    Column(verticalArrangement = Arrangement.spacedBy(Metrics.radius)) {
                        FieldName(stringResource(Res.string.preview))
                        Preview(form, StillCard.DESKTOP_PREVIEW)
                    }
                },
            )
        }
    }
}

/**
 * The two beside each other, the form wider by [extra], or one under the other. With [fill], the preview
 * takes what the form leaves of that height.
 */
@Composable
private fun FormAndPreview(
    modifier: Modifier,
    beside: Boolean,
    extra: Dp,
    gap: Dp,
    fill: Dp?,
    form: @Composable () -> Unit,
    preview: @Composable () -> Unit,
) = Arrange(
    content = {
        Box { form() }
        Box(propagateMinConstraints = true) { preview() }
    },
    modifier = modifier,
) { (first, second), constraints ->
    val between = gap.roundToPx()
    val width = constraints.maxWidth
    val half = if (beside) (width - between - extra.roundToPx()) / 2 else width
    val rest = if (beside) width - between - half else width
    val left = first.measure(constraints.copy(minWidth = rest, maxWidth = rest, minHeight = 0))
    val most = fill?.roundToPx() ?: 0
    val least = if (beside && fill != null) maxOf(most, left.height) else most - left.height - between
    val right =
        second.measure(
            constraints.copy(minWidth = half, maxWidth = half, minHeight = maxOf(0, least)),
        )
    val top = if (beside) 0 else left.height + between
    // At the top, also where the window is higher than both.
    layout(width, constraints.constrainHeight(maxOf(left.height, top + right.height))) {
        left.place(0, 0)
        right.place(if (beside) width - half else 0, top)
    }
}

@Composable
private fun Preview(
    form: FormModel,
    place: StillCard,
) {
    val muted = FlashdanceTheme.colors.textMuted
    val front = form.front.text.toString()
    val back = form.back.text.toString()
    val hint = form.hint.text.toString()
    val isCloze = form.kind == NoteKind.CLOZE
    val deck = form.deck
    val gap =
        if (isCloze && deck != null) {
            CardFace.of(NoteContent(deck, NoteKind.CLOZE, front, hint = hint, media = form.media).tidied(), 0)
        } else {
            null
        }
    val name = stringResource(Res.string.preview)
    val modifier = Modifier.semantics { contentDescription = name }
    if (gap != null) {
        CardPanel(gap, place, modifier)
        return
    }
    val question = stringResource(if (isCloze) Res.string.field_text else Res.string.field_front)
    val answer = stringResource(if (isCloze) Res.string.nothing_hidden else Res.string.field_back)
    val (asked, answered) = form.media.partition { it.side == MediaSide.FRONT }
    // A picture or a sound does without words, and then nothing is missing.
    val noQuestion = front.isBlank() && asked.isEmpty()
    val noAnswer = isCloze || (back.isBlank() && answered.isEmpty())
    CardPanel(
        CardFace.Basic(
            if (noQuestion) question else front.trim(),
            if (noAnswer) answer else back.trim(),
            hint,
            asked,
            answered,
        ),
        place,
        modifier,
        front = if (noQuestion) muted else FlashdanceTheme.colors.textPrimary,
        back = if (noAnswer) muted else FlashdanceTheme.colors.textPrimary,
    )
}

// --- the fields

@Composable
private fun Fields(
    form: FormModel,
    decks: DecksToday,
    writing: Writing,
) {
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    Column(verticalArrangement = Arrangement.spacedBy(Space.xl)) {
        TypeChoice(form)
        DeckChoice(form, decks)
        val isCloze = form.kind == NoteKind.CLOZE
        val front = stringResource(if (isCloze) Res.string.field_text else Res.string.field_front)
        Part(front) {
            Field(
                form.front,
                front,
                writing.place(Part.FRONT).fillMaxWidth(),
                rows = if (desktop) DESKTOP_FRONT_ROWS else ROWS,
            )
            form.duplicate?.let {
                Label(
                    Wording.duplicate(it),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    size = FlashdanceTheme.metrics.help,
                    color = FlashdanceTheme.colors.stateLearning,
                    lines = Int.MAX_VALUE,
                )
            }
        }
        if (!isCloze) {
            val back = stringResource(Res.string.field_back)
            Part(back) { Field(form.back, back, writing.place(Part.BACK).fillMaxWidth(), rows = ROWS) }
        }
        if (FlashdanceTheme.layout == Layout.PHONE) {
            NoteField(form, writing)
            TagsField(form, writing)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Box(Modifier.weight(2f)) { NoteField(form, writing) }
                Box(Modifier.weight(1f)) { TagsField(form, writing) }
            }
        }
        if (form.media.isNotEmpty()) {
            Part(stringResource(Res.string.field_media)) { Label(Wording.media(form.media)) }
        }
    }
}

private const val ROWS = 3
private const val DESKTOP_FRONT_ROWS = 4

/** On the phone a row of chips reaches the screen's edges, so each part keeps its own distance to them. */
@Composable
private fun side(): Modifier {
    if (FlashdanceTheme.layout != Layout.PHONE) return Modifier
    val safe = LocalSafeArea.current
    val page = FlashdanceTheme.metrics.page
    return Modifier.padding(start = safe.left + page, end = safe.right + page)
}

@Composable
private fun Part(
    name: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier.then(side()), verticalArrangement = Arrangement.spacedBy(Metrics.radius)) {
    FieldName(name)
    content()
}

@Composable
private fun FieldName(
    name: String,
    modifier: Modifier = Modifier,
) = Label(name, modifier, color = FlashdanceTheme.colors.textSecondary, weight = FontWeight.Medium)

@Composable
private fun TypeChoice(form: FormModel) =
    Column(side(), verticalArrangement = Arrangement.spacedBy(Metrics.radius)) {
        val name = stringResource(Res.string.card_type)
        val desktop = FlashdanceTheme.layout == Layout.DESKTOP
        if (desktop) FieldName(name)
        Segments(
            form.kinds,
            form.kind,
            { form.kind = it },
            Modifier.semantics { contentDescription = name }.then(
                if (desktop) Modifier else Modifier.fillMaxWidth(),
            ),
        ) {
            stringResource(
                when (it) {
                    NoteKind.BASIC -> Res.string.type_basic
                    NoteKind.REVERSED -> Res.string.type_reversed
                    NoteKind.CLOZE -> Res.string.type_cloze
                },
            )
        }
        val help =
            when (form.kind) {
                NoteKind.BASIC -> Res.string.help_basic
                NoteKind.REVERSED -> Res.string.help_reversed
                NoteKind.CLOZE -> Res.string.help_cloze
            }
        Label(stringResource(help), size = FlashdanceTheme.metrics.help, lines = Int.MAX_VALUE)
    }

@Composable
private fun DeckChoice(
    form: FormModel,
    decks: DecksToday,
) = Column(verticalArrangement = Arrangement.spacedBy(Metrics.radius)) {
    val layout = FlashdanceTheme.layout
    val gap = if (layout == Layout.DESKTOP) Space.xs else Metrics.radius
    val chips = @Composable {
        decks.forCards(form.deck).forEach { deck ->
            val id = deck.deck.id
            Chip(deck.deck.name, id == form.deck, { form.choose(id) }, Modifier.inSightIf(id == form.deck))
        }
    }
    FieldName(stringResource(Res.string.column_deck), side())
    if (layout == Layout.PHONE) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).then(side()),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) { chips() }
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) { chips() }
    }
}

/** The deck chosen may be far along the row when the form opens. */
@Composable
private fun Modifier.inSightIf(chosen: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(chosen) { if (chosen) requester.bringIntoView() }
    return bringIntoViewRequester(requester)
}

@Composable
private fun NoteField(
    form: FormModel,
    writing: Writing,
) {
    val name = stringResource(Res.string.field_note)
    Part(name) {
        LineField(
            form.hint,
            name,
            writing.place(Part.NOTE),
            KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        ) { writing.goTo(Part.TAGS) }
    }
}

@Composable
private fun TagsField(
    form: FormModel,
    writing: Writing,
) {
    val name = stringResource(Res.string.field_tags)
    var inside by remember { mutableStateOf(false) }
    val completions = if (inside) form.completions else emptyList()
    val above = if (completions.isEmpty()) Modifier else Modifier.staysAboveKeyboard()
    Part(name, above.onFocusChanged { inside = it.hasFocus }) {
        LineField(form.tags, name, writing.place(Part.TAGS), tagKeyboard, onDone = null)
        if (completions.isNotEmpty()) {
            FlowRow(
                Modifier.padding(bottom = Space.s),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                completions.forEach { tag ->
                    FlashdanceButton(tag, {
                        form.complete(tag)
                        writing.goTo(Part.TAGS)
                    }, padding = Space.m)
                }
            }
        }
    }
}

/** Tags are words of their own: nothing corrects them or gives them a capital. */
internal val tagKeyboard =
    KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done)

@Composable
private fun LineField(
    state: TextFieldState,
    name: String,
    modifier: Modifier,
    keyboard: KeyboardOptions,
    onDone: (() -> Unit)?,
) = Field(
    state,
    name,
    modifier.fillMaxWidth(),
    keyboard = keyboard,
    onDone = onDone,
    height = FlashdanceTheme.metrics.formField,
)

/**
 * Over the on-screen keyboard: the gap for a cloze, and the way to the next field, since Enter starts a
 * new line in the long ones.
 */
@Composable
private fun KeyboardBar(writing: Writing) {
    val here = writing.here
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    if (keyboard == 0 || here == null) return
    val next = writing.next
    val hides = here == Part.FRONT && writing.form.kind == NoteKind.CLOZE
    if (next == null && !hides) return
    val safe = LocalSafeArea.current
    Column(Modifier.background(FlashdanceTheme.colors.bgCanvas)) {
        Rule(color = FlashdanceTheme.colors.borderDefault)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = Space.xs,
                ).padding(start = safe.left, end = safe.right),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hides) {
                FlashdanceButton(
                    stringResource(Res.string.gap_button),
                    writing.form::hideSelection,
                    kind = ButtonKind.QUIET,
                    size = FlashdanceTheme.metrics.row,
                    spoken = stringResource(Res.string.gap_spoken),
                )
            }
            Spacer(Modifier.weight(1f))
            if (next != null) {
                FlashdanceButton(
                    stringResource(Res.string.next),
                    { writing.goTo(next) },
                    kind = ButtonKind.LINK,
                )
            }
        }
    }
}

@Composable
private fun LosingSheet(form: FormModel) =
    Sheet(
        stringResource(Res.string.save_losing_title),
        form::keepCards,
        buttons = {
            FlashdanceButton(stringResource(Res.string.cancel), form::keepCards)
            FlashdanceButton(
                stringResource(Res.string.save),
                { form.save(confirmed = true) },
                kind = ButtonKind.PRIMARY,
            )
        },
    ) {
        Label(Wording.studiedCardsLost(form.losing), lines = Int.MAX_VALUE)
    }
