package dev.flashdance.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import dev.flashdance.core.Turn
import dev.flashdance.core.Wording
import dev.flashdance.data.StudyState
import dev.flashdance.ui.app.Around
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.card.BalancedText
import dev.flashdance.ui.card.rises
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.add_card
import dev.flashdance.ui.res.back_to_decks
import dev.flashdance.ui.res.waiting_text
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A session without a card to show: a few words in the middle, and the way back. */
@Composable
private fun Ending(
    title: String,
    text: String,
    onBack: () -> Unit,
    more: @Composable () -> Unit = {},
) = Box(
    Modifier.fillMaxSize().padding(bottom = LocalSafeArea.current.bottom),
    contentAlignment = Alignment.Center,
) {
    val metrics = FlashdanceTheme.metrics
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val back = stringResource(Res.string.back_to_decks)
    Column(
        Modifier
            .widthIn(max = Metrics.readable)
            .verticalScroll(rememberScrollState())
            .padding(Space.l)
            .rises(),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BalancedText(
            AnnotatedString(title),
            FlashdanceTheme
                .text(
                    metrics.title,
                    FontWeight.SemiBold,
                ).copy(color = FlashdanceTheme.colors.textPrimary),
            Modifier.fillMaxWidth().semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Label(text, size = metrics.paragraph, align = TextAlign.Center, lines = Int.MAX_VALUE)
        if (phone) {
            FlashdanceButton(
                back,
                onBack,
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                height = Metrics.bigButton,
                size = metrics.row,
                weight = FontWeight.Medium,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                FlashdanceButton(back, onBack, kind = ButtonKind.PRIMARY)
                more()
            }
        }
    }
}

@Composable
internal fun Done(
    state: StudyState,
    deck: String,
    around: Around,
    onBack: () -> Unit,
) = Ending(
    if (around.isStudyingAll) Wording.ALL_DONE else Wording.doneTitle(deck),
    Wording.doneText(state.nextDue, state.today),
    onBack,
) {
    if (FlashdanceTheme.layout == Layout.DESKTOP) {
        FlashdanceButton(stringResource(Res.string.add_card), { around.onGo(Place.Add) })
    }
}

/** Only cards that are being learned are left, and none may be shown yet. Goes on by itself. */
@Composable
internal fun Waiting(
    model: StudyModel,
    turn: Turn.Wait,
    onBack: () -> Unit,
) {
    var now by remember(turn) { mutableStateOf(model.now) }
    LaunchedEffect(turn) {
        while (true) {
            now = model.now
            val left = turn.until - now
            if (left.isPositive()) {
                // Wakes when the number of minutes changes, and when the card is due.
                delay(maxOf(1.seconds, (left.inWholeSeconds % 1.minutes.inWholeSeconds).seconds))
            } else {
                model.refresh()
                delay(1.seconds)
            }
        }
    }
    Ending(Wording.nextCard(turn.until, now), stringResource(Res.string.waiting_text), onBack)
}
