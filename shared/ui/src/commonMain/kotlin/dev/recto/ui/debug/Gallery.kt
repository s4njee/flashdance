package dev.recto.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.recto.core.CardStatus
import dev.recto.core.HeatWeek
import dev.recto.core.Heatmap
import dev.recto.core.Wording
import dev.recto.ui.decks.HeatmapSection
import dev.recto.ui.kit.ButtonKind
import dev.recto.ui.kit.Chip
import dev.recto.ui.kit.Field
import dev.recto.ui.kit.FloatingMessage
import dev.recto.ui.kit.Heading
import dev.recto.ui.kit.IconButton
import dev.recto.ui.kit.Label
import dev.recto.ui.kit.MeterBar
import dev.recto.ui.kit.ProgressLine
import dev.recto.ui.kit.RectoButton
import dev.recto.ui.kit.Segments
import dev.recto.ui.kit.StackedBar
import dev.recto.ui.kit.StackedButton
import dev.recto.ui.kit.Tally
import dev.recto.ui.kit.Title
import dev.recto.ui.res.Res
import dev.recto.ui.res.icon_close
import dev.recto.ui.theme.LocalSafeArea
import dev.recto.ui.theme.Metrics
import dev.recto.ui.theme.RectoTheme
import dev.recto.ui.theme.Space
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Every part the interface is made of, in every state it has at rest. */
@Composable
fun Gallery() {
    val safe = LocalSafeArea.current
    Column(
        Modifier
            .fillMaxSize()
            .background(RectoTheme.colors.bgApp)
            .verticalScroll(rememberScrollState())
            .padding(top = safe.top, bottom = safe.bottom)
            .padding(RectoTheme.metrics.page)
            .widthIn(max = Metrics.readable),
        verticalArrangement = Arrangement.spacedBy(Space.xl),
    ) {
        Title("Title")
        Words()
        Buttons()
        Fields()
        Choices()
        Marks()
        HeatmapSection(remember { history() })
        FloatingMessage("A message", {}, Modifier.fillMaxWidth())
        FloatingMessage("A message without a way back", null, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Section(
    name: String,
    content: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
    Heading(name)
    content()
}

@Composable
private fun Flow(content: @Composable () -> Unit) =
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) { content() }

@Composable
private fun Words() =
    Section("Text") {
        val metrics = RectoTheme.metrics
        Label("A row", size = metrics.row, color = RectoTheme.colors.textPrimary)
        Label("A paragraph that is long enough to be broken into lines.", size = metrics.paragraph, lines = 3)
        Label("Body")
        Label("Caption", size = metrics.caption, color = RectoTheme.colors.textFaint)
    }

@Composable
private fun Buttons() =
    Section("Buttons") {
        Flow {
            ButtonKind.entries.forEach { RectoButton(it.name.lowercase(), {}, kind = it) }
            IconButton(Res.drawable.icon_close, "Close", {})
        }
        Flow {
            RectoButton("disabled", {}, enabled = false)
            RectoButton("with a key", {}, hint = "1")
            StackedButton("Good", "10 minutes", {}, kind = ButtonKind.GOOD)
        }
    }

@Composable
private fun Fields() =
    Section("Fields") {
        Field(rememberTextFieldState(), "Empty", Modifier.fillMaxWidth(), placeholder = "Empty")
        Field(rememberTextFieldState("Filled"), "Filled", Modifier.fillMaxWidth())
        Field(rememberTextFieldState("An area\nof lines"), "Area", Modifier.fillMaxWidth(), rows = 3)
    }

@Composable
private fun Choices() =
    Section("Choices") {
        var chosen by remember { mutableStateOf("One") }
        val options = listOf("One", "Two", "Three")
        Segments(options, chosen, { chosen = it }) { it }
        Flow { options.forEach { Chip(it, it == chosen, { chosen = it }) } }
    }

@Composable
private fun Marks() =
    Section("Marks") {
        val colors = RectoTheme.colors
        Flow { CardStatus.entries.forEach { Tally(it, Wording.status(it), it.ordinal) } }
        StackedBar(listOf(5 to colors.stateNew, 3 to colors.stateLearning, 9 to colors.stateReview))
        MeterBar(SHARE, colors.stateReview)
        ProgressLine((SHARE * PERCENT).toInt(), "Progress", Space.xs)
    }

/** Half a year of days as different as a real history has them, and always the same. */
private fun history(): List<HeatWeek> {
    val today = LocalDate(2026, 12, 21)
    val reviews =
        (0 until HISTORY).associate { ago ->
            today.minus(ago, DateTimeUnit.DAY) to maxOf(0, ago * STEP % MOST - DAYS_OFF)
        }
    return Heatmap.of(reviews, today, HISTORY_WEEKS)
}

private const val HISTORY = 170
private const val HISTORY_WEEKS = 26
private const val STEP = 31
private const val MOST = 47
private const val DAYS_OFF = 6
private const val SHARE = 0.6f
private const val PERCENT = 100
