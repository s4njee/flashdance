package dev.flashdance.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.then
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.TextSize

/** A field to type in: one line, or an area that starts [rows] lines tall and grows. */
@Composable
fun Field(
    state: TextFieldState,
    name: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    rows: Int = 1,
    keyboard: KeyboardOptions =
        KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (rows == 1) ImeAction.Done else ImeAction.Default,
        ),
    input: InputTransformation? = null,
    onDone: (() -> Unit)? = null,
    height: Dp = FlashdanceTheme.metrics.control,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val source = remember { MutableInteractionSource() }
    val size = if (rows == 1) metrics.row else metrics.paragraph
    val style = FlashdanceTheme.text(size).copy(color = colors.textPrimary)
    val once = remember { OnlyOnce() }
    BasicTextField(
        state = state,
        modifier =
            modifier
                .focusRing(source, Metrics.radius)
                .onFocusChanged { once.hasFocus = it.isFocused }
                .semantics { contentDescription = name },
        textStyle = style,
        keyboardOptions = keyboard,
        inputTransformation = if (input == null) once else once.then(input),
        onKeyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } },
        lineLimits = if (rows == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(rows),
        interactionSource = source,
        cursorBrush = SolidColor(colors.textPrimary),
        decorator = { inner ->
            FieldBox(state, placeholder, size, height, rows == 1, inner)
        },
    )
}

/**
 * On iOS, leaving a field in the middle of a conversion, as one types Japanese or Chinese, put the words in
 * twice: Compose keeps them, and then the system inserts them into the field that was left. Try without it
 * when Compose is updated: type "ka" on the Japanese keyboard and tap another field.
 */
internal class OnlyOnce : InputTransformation {
    var hasFocus = false

    override fun TextFieldBuffer.transformInput() {
        if (!hasFocus && repeats(originalText, asCharSequence())) revertAllChanges()
    }
}

/** [after] is [before] with something inserted that stands right in front of it already. */
internal fun repeats(
    before: CharSequence,
    after: CharSequence,
): Boolean {
    val more = after.length - before.length
    if (more <= 0) return false
    val at = before.commonPrefixWith(after).length
    return at >= more &&
        after.regionMatches(at, before, at - more, more) &&
        after.regionMatches(at + more, before, at, before.length - at)
}

/** What a field looks like around what is typed in it. */
@Composable
private fun FieldBox(
    state: TextFieldState,
    placeholder: String,
    size: TextSize,
    height: Dp,
    isLine: Boolean,
    inner: @Composable () -> Unit,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val shape = RoundedCornerShape(Metrics.radius)
    Box(
        Modifier
            .background(colors.bgControl, shape)
            .border(FlashdanceTheme.hairline, colors.borderControl, shape)
            .heightIn(min = height)
            .padding(metrics.fieldPadding, if (isLine) Space.hair else metrics.paragraphPadding),
        contentAlignment = if (isLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (state.text.isEmpty()) Label(placeholder, size = size)
        inner()
    }
}

/** A field for a password, which is not shown, copied or learnt by the keyboard. */
@Composable
internal fun SecretField(
    state: TextFieldState,
    name: String,
    modifier: Modifier = Modifier,
    onDone: () -> Unit,
) {
    val colors = FlashdanceTheme.colors
    val metrics = FlashdanceTheme.metrics
    val source = remember { MutableInteractionSource() }
    BasicSecureTextField(
        state = state,
        modifier =
            modifier.focusRing(source, Metrics.radius).semantics {
                contentDescription = name
                // On iOS a screen reader, or whatever else reads the screen, would be told the password.
                editableText = AnnotatedString("•".repeat(state.text.length))
            },
        textStyle = FlashdanceTheme.text(metrics.row).copy(color = colors.textPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        onKeyboardAction = { onDone() },
        interactionSource = source,
        cursorBrush = SolidColor(colors.textPrimary),
        decorator = { inner ->
            FieldBox(state, "", metrics.row, metrics.control, isLine = true, inner = inner)
        },
    )
}
