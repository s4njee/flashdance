package dev.recto.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import dev.recto.core.Wording
import dev.recto.ui.kit.ButtonKind
import dev.recto.ui.kit.Label
import dev.recto.ui.kit.RectoButton
import dev.recto.ui.kit.Sheet
import dev.recto.ui.kit.Title
import dev.recto.ui.res.Res
import dev.recto.ui.res.discard
import dev.recto.ui.res.discard_edit_text
import dev.recto.ui.res.discard_edit_title
import dev.recto.ui.res.discard_new_text
import dev.recto.ui.res.discard_new_title
import dev.recto.ui.res.keep_editing
import dev.recto.ui.res.restore_backup
import dev.recto.ui.res.try_again
import dev.recto.ui.theme.LocalSafeArea
import dev.recto.ui.theme.Metrics
import dev.recto.ui.theme.RectoTheme
import dev.recto.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** A few words in the middle of the view, and what can be done about them. */
@Composable
fun Notice(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    val safe = LocalSafeArea.current
    Box(
        modifier.fillMaxSize().padding(top = safe.top, bottom = safe.bottom),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = Metrics.readable)
                .verticalScroll(rememberScrollState())
                .padding(RectoTheme.metrics.page),
            verticalArrangement = Arrangement.spacedBy(Space.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Title(title, align = TextAlign.Center)
            Label(text, size = RectoTheme.metrics.paragraph, align = TextAlign.Center, lines = Int.MAX_VALUE)
            actions()
        }
    }
}

/** Before what was typed in a form is lost. */
@Composable
internal fun DiscardSheet(
    isEdit: Boolean,
    onClose: () -> Unit,
    onDiscard: () -> Unit,
) = Sheet(
    stringResource(if (isEdit) Res.string.discard_edit_title else Res.string.discard_new_title),
    onClose,
    buttons = {
        RectoButton(stringResource(Res.string.keep_editing), onClose)
        RectoButton(stringResource(Res.string.discard), onDiscard, kind = ButtonKind.DANGER)
    },
) {
    Label(
        stringResource(if (isEdit) Res.string.discard_edit_text else Res.string.discard_new_text),
        lines = Int.MAX_VALUE,
    )
}

/** The collection could not be opened, so there is nothing else to show. */
@Composable
internal fun FailureScreen(
    failed: Opening.Failed,
    graph: RectoGraph,
) = Notice(failed.problem.title, failed.problem.advice) {
    val backup = failed.backup
    if (backup != null) {
        RectoButton(
            stringResource(Res.string.restore_backup, Wording.date(backup.day)),
            { graph.restore(backup) },
            kind = ButtonKind.PRIMARY,
            lines = 2,
        )
    }
    RectoButton(
        stringResource(Res.string.try_again),
        graph::open,
        kind = if (backup == null) ButtonKind.PRIMARY else ButtonKind.PLAIN,
    )
}
