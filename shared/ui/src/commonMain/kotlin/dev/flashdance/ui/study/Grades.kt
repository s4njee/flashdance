package dev.flashdance.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import dev.flashdance.core.Grade
import dev.flashdance.core.Wording
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.StackedButton
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.key_space
import dev.flashdance.ui.res.show_answer
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.StudyMetrics
import org.jetbrains.compose.resources.stringResource

private fun kindOf(grade: Grade): ButtonKind =
    when (grade) {
        Grade.AGAIN -> ButtonKind.DANGER
        Grade.GOOD -> ButtonKind.GOOD
        Grade.HARD, Grade.EASY -> ButtonKind.PLAIN
    }

/** "10 minutes", or "10 min" where there is less room. */
private fun wait(
    view: StudyView,
    grade: Grade,
    short: Boolean,
): String {
    val next = view.state.choices.getValue(grade)
    return if (short) Wording.afterShort(next, view.state.now) else Wording.after(next, view.state.now)
}

private fun spoken(
    view: StudyView,
    grade: Grade,
) = "${Wording.grade(grade)}, ${wait(view, grade, short = false)}"

@Composable
internal fun ShowAnswer(
    model: StudyModel,
    modifier: Modifier,
    height: Dp,
) {
    val sizes = StudyMetrics.of(FlashdanceTheme.layout)
    FlashdanceButton(
        stringResource(Res.string.show_answer),
        model::reveal,
        modifier,
        kind = ButtonKind.PRIMARY,
        height = height,
        size = sizes.name,
        weight = FontWeight.Medium,
        radius = Metrics.panelRadius,
        lines = 2,
    )
}

@Composable
private fun GradeButton(
    model: StudyModel,
    view: StudyView,
    grade: Grade,
    height: Dp,
    modifier: Modifier,
) {
    val sizes = StudyMetrics.of(FlashdanceTheme.layout)
    val haptics = LocalHapticFeedback.current
    StackedButton(
        Wording.grade(grade),
        wait(view, grade, short = FlashdanceTheme.layout == Layout.PHONE),
        {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            model.answer(grade)
        },
        modifier.heightIn(min = height),
        kind = kindOf(grade),
        size = sizes.name,
        detailSize = sizes.detail,
        gap = sizes.detailGap,
        spoken = spoken(view, grade),
    )
}

/** Text larger than this leaves no room for four grades side by side on a phone. */
private const val LARGE_TEXT = 1.3f

@Composable
internal fun GradeBar(
    model: StudyModel,
    view: StudyView,
) {
    val sizes = StudyMetrics.of(FlashdanceTheme.layout)
    val pairs = FlashdanceTheme.layout == Layout.PHONE && LocalDensity.current.fontScale > LARGE_TEXT
    val rows = if (pairs) Grade.entries.chunked(2) else listOf(Grade.entries)
    Column(verticalArrangement = Arrangement.spacedBy(sizes.between)) {
        rows.forEach { grades ->
            Row(horizontalArrangement = Arrangement.spacedBy(sizes.between)) {
                grades.forEach { GradeButton(model, view, it, sizes.button, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Rail(content: @Composable (StudyMetrics) -> Unit) {
    val sizes = StudyMetrics.of(FlashdanceTheme.layout)
    Column(
        // The cards behind show below the first one, and the grades end where that one ends.
        Modifier.width(sizes.rail).padding(bottom = Space.l),
        verticalArrangement = Arrangement.spacedBy(sizes.between),
    ) { content(sizes) }
}

@Composable
internal fun LeftRail(
    model: StudyModel,
    view: StudyView,
) = Rail { sizes ->
    if (view.revealed) {
        listOf(Grade.AGAIN, Grade.HARD).forEach {
            GradeButton(model, view, it, sizes.railButton, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun RightRail(
    model: StudyModel,
    view: StudyView,
) = Rail { sizes ->
    if (view.revealed) {
        listOf(Grade.GOOD, Grade.EASY).forEach {
            GradeButton(model, view, it, sizes.railButton, Modifier.fillMaxWidth())
        }
    } else {
        ShowAnswer(model, Modifier.fillMaxWidth(), sizes.railButton * 2 + sizes.between)
    }
}

@Composable
internal fun DesktopShowAnswer(model: StudyModel) =
    FlashdanceButton(
        stringResource(Res.string.show_answer),
        model::reveal,
        Modifier.widthIn(min = StudyMetrics.desktopButton),
        kind = ButtonKind.PRIMARY,
        height = StudyMetrics.of(Layout.DESKTOP).button,
        hint = stringResource(Res.string.key_space),
    )

/** With their keys, and the waits written under them. */
@Composable
internal fun DesktopGrades(
    model: StudyModel,
    view: StudyView,
) {
    val sizes = StudyMetrics.of(Layout.DESKTOP)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sizes.between)) {
        Grade.entries.forEach { grade ->
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(sizes.detailGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FlashdanceButton(
                    Wording.grade(grade),
                    { model.answer(grade) },
                    Modifier.fillMaxWidth(),
                    kind = kindOf(grade),
                    height = sizes.button,
                    hint = (grade.ordinal + 1).toString(),
                    spoken = spoken(view, grade),
                )
                Label(wait(view, grade, short = false), size = sizes.detail)
            }
        }
    }
}
