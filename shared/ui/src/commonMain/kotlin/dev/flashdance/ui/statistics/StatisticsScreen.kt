package dev.flashdance.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import dev.flashdance.core.CardId
import dev.flashdance.core.CardStatus
import dev.flashdance.core.DeckId
import dev.flashdance.core.HardCard
import dev.flashdance.core.Statistics
import dev.flashdance.core.StudyScope
import dev.flashdance.core.Wording
import dev.flashdance.data.DeckListing
import dev.flashdance.ui.app.Around
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.app.Page
import dev.flashdance.ui.app.Place
import dev.flashdance.ui.browse.oneLine
import dev.flashdance.ui.decks.isInside
import dev.flashdance.ui.kit.ChoiceButton
import dev.flashdance.ui.kit.Fills
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.MeterBar
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.pressable
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.cards_by_state
import dev.flashdance.ui.res.column_deck
import dev.flashdance.ui.res.column_front
import dev.flashdance.ui.res.fact_ease
import dev.flashdance.ui.res.fact_lapses
import dev.flashdance.ui.res.hard_card_spoken
import dev.flashdance.ui.res.hardest_cards
import dev.flashdance.ui.res.hardest_none
import dev.flashdance.ui.res.statistics
import dev.flashdance.ui.res.tile_ease
import dev.flashdance.ui.res.tile_ease_help
import dev.flashdance.ui.res.tile_mature
import dev.flashdance.ui.res.tile_mature_help
import dev.flashdance.ui.res.tile_reviewed
import dev.flashdance.ui.res.tile_reviewed_help
import dev.flashdance.ui.res.tile_to_study
import dev.flashdance.ui.res.tile_to_study_help
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.StatisticsMetrics
import dev.flashdance.ui.theme.TextSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.Uuid

private const val DAYS_PHONE = 7

/** How the collection stands, and what is coming. */
@Composable
internal fun StatisticsScreen(around: Around) {
    val figures =
        around.model.statistics
            .collectAsState()
            .value ?: return
    val layout = FlashdanceTheme.layout
    val sizes = StatisticsMetrics.of(layout)
    KeepsScope(around.model)
    val decks =
        around.model.decks
            .collectAsState()
            .value
            ?.decks
            .orEmpty()
    // With a single deck there is nothing to choose.
    val picker =
        if (decks.size > 1) {
            @Composable {
                DeckPicker(around.model, decks)
            }
        } else {
            null
        }
    Page(stringResource(Res.string.statistics), sizes.section, control = picker) {
        Tiles(figures)
        val phone = layout == Layout.PHONE
        ForecastChart(if (phone) figures.forecast.take(DAYS_PHONE) else figures.forecast)
        val states = @Composable { modifier: Modifier -> States(figures, sizes, modifier) }
        val hardest = @Composable { modifier: Modifier ->
            HardestCards(figures.hardest, sizes, modifier) {
                around.model.browse.show(it)
                around.onOpen(Place.Browse)
            }
        }
        BoxWithConstraints {
            if (layout == Layout.DESKTOP && maxWidth >= Metrics.halfSection * 2 + sizes.section) {
                Row(horizontalArrangement = Arrangement.spacedBy(sizes.section)) {
                    states(Modifier.weight(1f))
                    hardest(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(sizes.section)) {
                    states(Modifier)
                    hardest(Modifier)
                }
            }
        }
    }
}

// --- the deck

/** The deck all figures are about, with those inside it. Not in the design; see `design/README.md`. */
@Composable
private fun DeckPicker(
    model: FlashdanceModel,
    decks: List<DeckListing>,
) {
    val scope by model.statisticsScope.collectAsState()
    val chosen = decks.find { StudyScope.One(it.deck.id) == scope }
    ChoiceButton(
        stringResource(Res.string.column_deck),
        listOf<DeckListing?>(null) + decks,
        chosen,
        { it?.deck?.name ?: Wording.ALL_DECKS },
        isInside = { it?.isInside == true },
    ) { model.statisticsScope.value = it?.let { deck -> StudyScope.One(deck.deck.id) } ?: StudyScope.All }
}

/** The deck comes back after the system ended the app. */
@Composable
private fun KeepsScope(model: FlashdanceModel) {
    val saver =
        remember(model) {
            Saver<FlashdanceModel, String>(
                {
                    (it.statisticsScope.value as? StudyScope.One)
                        ?.deck
                        ?.value
                        ?.toString()
                        .orEmpty()
                },
                { kept ->
                    model.apply {
                        if (kept.isNotEmpty() && statisticsScope.value == StudyScope.All) {
                            statisticsScope.value = StudyScope.One(DeckId(Uuid.parse(kept)))
                        }
                    }
                },
            )
        }
    rememberSaveable(saver = saver) { model }
}

// --- the four numbers

private class Tile(
    val name: StringResource,
    val value: String,
    val help: StringResource,
)

@Composable
private fun Tiles(figures: Statistics) {
    val tiles =
        listOf(
            Tile(Res.string.tile_to_study, figures.toStudy.toString(), Res.string.tile_to_study_help),
            Tile(Res.string.tile_reviewed, figures.reviewedToday.toString(), Res.string.tile_reviewed_help),
            Tile(Res.string.tile_mature, figures.mature.toString(), Res.string.tile_mature_help),
            Tile(Res.string.tile_ease, Wording.averageEase(figures.averageEase), Res.string.tile_ease_help),
        )
    val phone = FlashdanceTheme.layout == Layout.PHONE
    val gap = if (phone) Space.l else Space.xxl
    BoxWithConstraints {
        val room = (maxWidth + gap) / LocalDensity.current.fontScale
        val columns = if (room >= (Metrics.tile + gap) * tiles.size) tiles.size else tiles.size / 2
        Column(verticalArrangement = Arrangement.spacedBy(if (phone) Space.xl else Space.xxl)) {
            tiles.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { TileView(it, !phone, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TileView(
    tile: Tile,
    explained: Boolean,
    modifier: Modifier,
) = Column(
    modifier.semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(if (explained) Space.xs else Space.none),
) {
    Label(stringResource(tile.name), lines = 2)
    Label(
        tile.value,
        size = StatisticsMetrics.value,
        color = FlashdanceTheme.colors.textPrimary,
        weight = StatisticsMetrics.valueWeight,
    )
    if (explained) {
        Label(
            stringResource(tile.help),
            size = FlashdanceTheme.metrics.help,
            color = FlashdanceTheme.colors.textFaint,
            lines = Int.MAX_VALUE,
        )
    }
}

// --- cards by state

private val stateOrder = listOf(CardStatus.NEW, CardStatus.LEARNING, CardStatus.REVIEW, CardStatus.SUSPENDED)

@Composable
private fun States(
    figures: Statistics,
    sizes: StatisticsMetrics,
    modifier: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(sizes.stateGap)) {
    val counts = stateOrder.map { figures.byStatus[it] ?: 0 }
    val most = maxOf(1, counts.max())
    val names = max(sizes.stateName, widest(stateOrder.map(Wording::status)))
    val numbers = max(sizes.stateCount, widest(counts.map { it.toString() }))
    Heading(
        stringResource(Res.string.cards_by_state),
        Modifier.padding(
            bottom =
                sizes.headingGap - sizes.stateGap,
        ),
    )
    stateOrder.zip(counts).forEach { (status, count) ->
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(Wording.status(status), Modifier.width(names))
            MeterBar(count.toFloat() / most, FlashdanceTheme.colors.status(status), Modifier.weight(1f))
            Label(
                count.toString(),
                Modifier.width(numbers),
                color = FlashdanceTheme.colors.textPrimary,
                align = TextAlign.End,
            )
        }
    }
}

/** Columns that line up are as wide as their longest text. */
@Composable
private fun widest(
    texts: List<String>,
    size: TextSize = FlashdanceTheme.metrics.body,
): Dp {
    val measurer = rememberTextMeasurer()
    val style = FlashdanceTheme.text(size)
    val density = LocalDensity.current
    return remember(texts, style, density) {
        // A pixel more, or rounding could cut the text that was measured.
        with(
            density,
        ) { (texts.maxOf { measurer.measure(it, style, softWrap = false).size.width } + 1).toDp() }
    }
}

// --- the hardest cards

@Composable
private fun HardestCards(
    cards: List<HardCard>,
    sizes: StatisticsMetrics,
    modifier: Modifier,
    onOpen: (CardId) -> Unit,
) = Column(modifier) {
    Heading(stringResource(Res.string.hardest_cards), Modifier.padding(bottom = sizes.hardGap))
    if (cards.isEmpty()) {
        Label(
            stringResource(Res.string.hardest_none),
            color = FlashdanceTheme.colors.textFaint,
            lines = Int.MAX_VALUE,
        )
        return@Column
    }
    val desktop = FlashdanceTheme.layout == Layout.DESKTOP
    val lapsesName = stringResource(Res.string.fact_lapses)
    val easeName = stringResource(Res.string.fact_ease)
    val lapses = cards.map { if (desktop) it.lapses.toString() else Wording.count(it.lapses, "lapse") }
    val eases = cards.map { if (desktop) Wording.ease(it.ease) else Wording.easeNamed(it.ease) }
    val columns =
        listOfNotNull(
            Figures(lapsesName, lapses).takeIf { FlashdanceTheme.layout != Layout.PHONE },
            Figures(easeName, eases),
        ).map { it to max(sizes.hardColumn, widest(it.texts + it.name)) }
    if (desktop) {
        val faint = FlashdanceTheme.colors.textFaint
        HardRow(
            stringResource(Res.string.column_front),
            columns.map {
                it.first.name to it.second
            },
            sizes,
            faint,
            faint,
            Modifier.heightIn(min = FlashdanceTheme.metrics.control),
        )
        Rule()
    }
    cards.forEachIndexed { place, card ->
        val source = remember { MutableInteractionSource() }
        val fills = Fills(Color.Transparent, FlashdanceTheme.colors.washTableRow)
        val front = oneLine(card.label)
        val spoken =
            stringResource(
                Res.string.hard_card_spoken,
                front,
                Wording.count(card.lapses, "lapse"),
                Wording.easeNamed(card.ease),
            )
        HardRow(
            front,
            columns.map { (column, width) -> column.texts[place] to width },
            sizes,
            FlashdanceTheme.colors.textPrimary,
            FlashdanceTheme.colors.textMuted,
            Modifier
                .semantics { contentDescription = spoken }
                .pressable(source) { onOpen(card.id) }
                .background(fills.of(source))
                .heightIn(min = sizes.hardRow),
        )
        // The desktop's table ends without a line, the lists with one.
        if (!desktop || place < cards.lastIndex) Rule()
    }
}

private class Figures(
    val name: String,
    val texts: List<String>,
)

@Composable
private fun HardRow(
    front: String,
    values: List<Pair<String, Dp>>,
    sizes: StatisticsMetrics,
    frontColor: Color,
    valueColor: Color,
    modifier: Modifier,
) = Row(
    modifier.fillMaxWidth().padding(end = sizes.hardEnd),
    horizontalArrangement = Arrangement.spacedBy(Space.l),
    verticalAlignment = Alignment.CenterVertically,
) {
    Label(front, Modifier.weight(1f), color = frontColor)
    values.forEach { (text, width) ->
        Label(text, Modifier.width(width), color = valueColor, align = TextAlign.End)
    }
}
