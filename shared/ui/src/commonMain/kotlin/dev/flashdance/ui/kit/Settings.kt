package dev.flashdance.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.icon_check
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space

/** A name, a line about it, and at the right what changes it. */
@Composable
internal fun SettingRow(
    name: String,
    help: String? = null,
    /** What changes it may be long, and then the two share the width. */
    isShared: Boolean = false,
    control: @Composable () -> Unit,
) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Space.l),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.hair)) {
        Label(name, color = FlashdanceTheme.colors.textSecondary, lines = if (isShared) Int.MAX_VALUE else 2)
        if (help != null) {
            Label(
                help,
                size = FlashdanceTheme.metrics.help,
                color = FlashdanceTheme.colors.textFaint,
                lines = Int.MAX_VALUE,
            )
        }
    }
    if (isShared) {
        Box(Modifier.weight(CONTROL_SHARE), contentAlignment = Alignment.CenterEnd) { control() }
    } else {
        control()
    }
}

/** To one of the name. */
private const val CONTROL_SHARE = 1.5f

/** Lets nothing but digits into a field, and no more than the largest number has. */
internal fun digitsUpTo(most: Int): InputTransformation =
    InputTransformation.maxLengthReject(most.toString().length).then(
        InputTransformation { if (asCharSequence().any { !it.isDigit() }) revertAllChanges() },
    )

/**
 * A setting that is typed. It is handed over once the person is done with it: with Enter, by going
 * elsewhere, or by leaving the view or the app. [onDone] says whether it can be that; if not, the field
 * shows again what holds.
 */
@Composable
internal fun SettingField(
    name: String,
    value: String,
    onDone: (String) -> Boolean,
    width: Dp = Metrics.numberField,
    input: InputTransformation? = null,
) {
    val state = rememberTextFieldState(value)
    val now by rememberUpdatedState(value)
    val done by rememberUpdatedState(onDone)
    var isFocused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    // Saving takes a moment, in which the field may lose the focus or the view may go.
    var handedOver by remember { mutableStateOf<String?>(null) }

    fun finish() {
        val typed = state.text.toString().trim()
        if (typed == now || typed == handedOver) return
        if (typed.isNotEmpty() && done(typed)) {
            handedOver = typed
        } else {
            state.setTextAndPlaceCursorAtEnd(now)
        }
    }
    // Another setting taken back, or another device, may change it while the field is there.
    LaunchedEffect(value) {
        handedOver = null
        if (!isFocused) state.setTextAndPlaceCursorAtEnd(value)
    }
    LifecycleResumeEffect(state) { onPauseOrDispose { finish() } }
    Field(
        state,
        name,
        Modifier.width(width).onFocusChanged {
            if (isFocused && !it.isFocused) finish()
            if (!isFocused && it.isFocused) handedOver = null
            isFocused = it.isFocused
        },
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        input = input,
        onDone = {
            finish()
            focus.clearFocus()
        },
    )
}

/** Opens a menu of what can be done with the thing beside it. */
@Composable
internal fun MenuButton(
    name: String,
    items: List<MenuItem>,
    /** What a screen reader calls the menu. */
    title: String = name,
    spoken: String = name,
    enabled: Boolean = true,
) {
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var openAt by remember { mutableStateOf<Offset?>(null) }
    FlashdanceButton(
        name,
        { openAt = place?.takeIf { it.isAttached }?.localToRoot(Offset.Zero) },
        Modifier.onGloballyPositioned { place = it },
        spoken = spoken,
        enabled = enabled,
    )
    openAt?.let { at -> Menu(title, at, items) { openAt = null } }
}

/** Shows what is chosen and opens a menu of everything that could be. */
@Composable
internal fun <T> ChoiceButton(
    name: String,
    options: List<T>,
    chosen: T,
    text: (T) -> String,
    isInside: (T) -> Boolean = { false },
    onChoose: (T) -> Unit,
) {
    val items =
        options.map { MenuItem(text(it), isChosen = it == chosen, isInside = isInside(it)) { onChoose(it) } }
    MenuButton(text(chosen), items, name, spoken = "$name: ${text(chosen)}")
}

/** One of a few colours, with a check on the one that holds. */
@Composable
internal fun Swatch(
    name: String,
    color: Color,
    isChosen: Boolean,
    onChoose: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(FlashdanceTheme.metrics.control)
            .semantics {
                contentDescription = name
                selected = isChosen
            }.pressable(source, role = Role.RadioButton, onClick = onChoose),
        contentAlignment = Alignment.Center,
    ) {
        val onIt = FlashdanceTheme.colors.onAccent
        val ring = if (isChosen) Modifier.border(Metrics.focusRing, onIt, CircleShape) else Modifier
        Box(
            Modifier.size(FlashdanceTheme.metrics.swatch).then(ring).background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (isChosen) Icon(Res.drawable.icon_check, FlashdanceTheme.metrics.swatch / 2, onIt) }
    }
}
