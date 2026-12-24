package dev.flashdance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The steps between things. Every distance in the designs that is not a control's own is one of these. */
object Space {
    val none = 0.dp
    val hair = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

/** A size of text and the height of its lines, in the design's pixels at 100 %. */
@Immutable
data class TextSize(
    val size: Float,
    val line: Float,
)

/** What has a different size in each design, at 100 %. The theme draws the desktop's at 85 %. */
@Immutable
data class Metrics(
    val body: TextSize,
    /** Rows, fields and the desktop's paragraphs. */
    val row: TextSize,
    val paragraph: TextSize,
    val heading: TextSize,
    val title: TextSize,
    val caption: TextSize,
    /** A line that explains the choice above it. */
    val help: TextSize,
    val label: TextSize,
    val wordmark: TextSize,
    /** Buttons and fields. */
    val control: Dp,
    /** A button inside a table's row. */
    val rowControl: Dp,
    val controlPadding: Dp,
    val fieldPadding: Dp,
    /** The one-line fields of the card's form. */
    val formField: Dp,
    /** Above and below the text of a field with several lines. */
    val paragraphPadding: Dp,
    val navRow: Dp,
    val navIcon: Dp,
    val navGap: Dp,
    val wordmarkIcon: Dp,
    val deckRow: Dp,
    val tableHeader: Dp,
    /** A card in Browse, at the usual size of text. */
    val cardRow: Dp,
    /** Rows of a menu or a list of choices. */
    val menuRow: Dp,
    /** The circle of an accent to choose. */
    val swatch: Dp,
    val indent: Dp,
    val dot: Dp,
    val bar: Dp,
    val heatCell: Dp,
    val heatLabel: Dp,
    val heatText: TextSize,
    val sidebar: Dp,
    val header: Dp,
    /** Around a view's content. */
    val page: Dp,
    val pageTop: Dp,
    val section: Dp,
    /** The width of a dialog, which a phone shows as a sheet. */
    val dialog: Dp,
) {
    companion object {
        /** Corners. */
        val radius = 6.dp
        val panelRadius = 10.dp
        val heatRadius = 3.dp
        val heatGap = 3.dp
        val focusRing = 2.dp
        val focusOffset = 1.dp

        /** The least a finger can hit. */
        val touch = 44.dp

        /** The phone's list of decks, which wider views fall back to. */
        val listRow = 52.dp
        val listStart = 14.dp
        val listIndent = 18.dp

        /** How far down a sheet is pulled before letting go closes it. */
        val swipeCloses = 96.dp

        /** The narrowest a table of decks can be. */
        val table = 480.dp
        val tableButton = 80.dp
        val nameField = 240.dp
        val numberField = 96.dp
        val stepsField = 128.dp

        /** The widest a setting is, so its name and what changes it stay near each other. */
        val settings = 560.dp
        val onOrOff = 144.dp
        val bigButton = 50.dp

        val chipPadding = 14.dp

        /** The round button that plays a sound, and the height of what stands for a missing picture. */
        val soundButton = 44.dp
        val missingPicture = 90.dp

        /** The desktop's Browse: the least its table is wide, the list beside the card, and the card. */
        val cardTable = 620.dp
        val cardList = 480.dp
        val cardPane = 320.dp
        val searchField = 240.dp
        val factName = 96.dp
        val emptyList = 48.dp

        /** The desktop's form and its preview, when there is just room for both beside each other. */
        val formWidth = 400.dp
        val previewWidth = 340.dp

        /** A number of the statistics with its caption, and the least a table beside another is wide. */
        val tile = 160.dp
        val halfSection = 380.dp

        /** The most text and controls spread on a wide window. */
        val readable = 480.dp

        private val phone =
            Metrics(
                body = TextSize(15f, 20f),
                row = TextSize(17f, 24f),
                paragraph = TextSize(17f, 24f),
                heading = TextSize(17f, 24f),
                title = TextSize(28f, 34f),
                caption = TextSize(12f, 16f),
                help = TextSize(13f, 18f),
                label = TextSize(12f, 16f),
                wordmark = TextSize(20f, 24f),
                control = 44.dp,
                rowControl = 44.dp,
                controlPadding = 16.dp,
                fieldPadding = 12.dp,
                formField = 44.dp,
                paragraphPadding = 10.dp,
                navRow = 48.dp,
                navIcon = 22.dp,
                navGap = 2.dp,
                wordmarkIcon = 22.dp,
                deckRow = listRow,
                tableHeader = 32.dp,
                cardRow = 64.dp,
                menuRow = 44.dp,
                swatch = 28.dp,
                indent = 18.dp,
                dot = 8.dp,
                bar = 8.dp,
                heatCell = 16.dp,
                heatLabel = 16.dp,
                heatText = TextSize(12f, 14f),
                sidebar = 0.dp,
                header = 44.dp,
                page = 16.dp,
                pageTop = 16.dp,
                section = 24.dp,
                dialog = 400.dp,
            )

        private val tablet =
            phone.copy(
                title = TextSize(28f, 36f),
                caption = TextSize(13f, 18f),
                label = TextSize(15f, 20f),
                navRow = 44.dp,
                navIcon = 20.dp,
                navGap = 12.dp,
                deckRow = 56.dp,
                cardRow = 60.dp,
                indent = 20.dp,
                heatCell = 14.dp,
                sidebar = 248.dp,
                header = 60.dp,
                page = 24.dp,
                pageTop = 24.dp,
            )

        private val desktop =
            Metrics(
                body = TextSize(13f, 20f),
                row = TextSize(13f, 20f),
                paragraph = TextSize(16f, 24f),
                heading = TextSize(13f, 20f),
                title = TextSize(28f, 36f),
                caption = TextSize(13f, 20f),
                help = TextSize(13f, 20f),
                label = TextSize(13f, 16f),
                wordmark = TextSize(13f, 16f),
                control = 28.dp,
                rowControl = 24.dp,
                controlPadding = 12.dp,
                fieldPadding = 8.dp,
                formField = 32.dp,
                paragraphPadding = 8.dp,
                navRow = 28.dp,
                navIcon = 16.dp,
                navGap = 8.dp,
                wordmarkIcon = 16.dp,
                deckRow = 36.dp,
                tableHeader = 36.dp,
                cardRow = 32.dp,
                menuRow = 28.dp,
                swatch = 20.dp,
                indent = 20.dp,
                dot = 8.dp,
                bar = 8.dp,
                heatCell = 14.dp,
                heatLabel = 16.dp,
                heatText = TextSize(13f, 14f),
                sidebar = 226.dp,
                header = 48.dp,
                page = 24.dp,
                pageTop = 32.dp,
                section = 32.dp,
                dialog = 400.dp,
            )

        fun of(layout: Layout): Metrics =
            when (layout) {
                Layout.PHONE -> phone
                Layout.TABLET_TALL, Layout.TABLET -> tablet
                Layout.DESKTOP -> desktop
            }
    }
}

/** The sizes of the Statistics view. */
@Immutable
data class StatisticsMetrics(
    val section: Dp,
    val headingGap: Dp,
    /** The forecast with its words. It is higher where these are larger. */
    val chart: Dp,
    /** The longest bar of the forecast, the most it is wide, and what is between two. */
    val bar: Dp,
    val barWidth: Dp,
    val barGap: Dp,
    val count: TextSize,
    val day: TextSize,
    val stateName: Dp,
    val stateCount: Dp,
    val stateGap: Dp,
    val hardRow: Dp,
    /** Under the heading of the hardest cards. */
    val hardGap: Dp,
    val hardColumn: Dp,
    val hardEnd: Dp,
) {
    companion object {
        val value = TextSize(28f, 36f)
        val valueWeight = FontWeight.SemiBold

        private val phone =
            StatisticsMetrics(
                section = 28.dp,
                headingGap = 12.dp,
                chart = 190.dp,
                bar = 140.dp,
                barWidth = Dp.Infinity,
                barGap = 8.dp,
                count = TextSize(13f, 20f),
                day = TextSize(12f, 20f),
                stateName = 88.dp,
                stateCount = 24.dp,
                stateGap = 12.dp,
                hardRow = 44.dp,
                hardGap = 4.dp,
                hardColumn = 0.dp,
                hardEnd = 0.dp,
            )
        private val tablet =
            phone.copy(
                section = 40.dp,
                headingGap = 16.dp,
                chart = 210.dp,
                barWidth = 40.dp,
                barGap = 6.dp,
                stateName = 96.dp,
                stateCount = 32.dp,
                stateGap = 16.dp,
                hardRow = 48.dp,
                hardColumn = 88.dp,
            )
        private val desktop =
            StatisticsMetrics(
                section = 40.dp,
                headingGap = 16.dp,
                chart = 200.dp,
                bar = 165.dp,
                barWidth = 40.dp,
                barGap = 8.dp,
                count = TextSize(13f, 20f),
                day = TextSize(13f, 20f),
                stateName = 88.dp,
                stateCount = 32.dp,
                stateGap = 12.dp,
                hardRow = 36.dp,
                hardGap = 8.dp,
                hardColumn = 104.dp,
                hardEnd = 8.dp,
            )

        fun of(layout: Layout): StatisticsMetrics =
            when (layout) {
                Layout.PHONE -> phone
                Layout.TABLET_TALL, Layout.TABLET -> tablet
                Layout.DESKTOP -> desktop
            }
    }
}

/** The sizes of the Study view around its card. */
@Immutable
data class StudyMetrics(
    val progress: Dp,
    /** A grade, and "Show answer" along the foot. */
    val button: Dp,
    /** Between grades. */
    val between: Dp,
    /** Between a grade's name and what it would give. */
    val detailGap: Dp,
    val name: TextSize,
    val detail: TextSize,
    /** Around the card and the grades, and between the two. */
    val gap: Dp,
    /** At the sides of a wide screen, where the thumbs are. */
    val rail: Dp,
    val railButton: Dp,
    /** How far above the screen's lower edge a message floats, so that it hides no grade. */
    val message: Dp,
) {
    companion object {
        /** The desktop's card, the first at 85 % like the interface and the second at 100 % like the card. */
        val cardWidth = 680.dp
        val cardHeight = 380.dp
        val desktopButton = 200.dp

        private val phone =
            StudyMetrics(
                progress = 6.dp,
                button = 64.dp,
                between = 8.dp,
                detailGap = 2.dp,
                name = TextSize(17f, 24f),
                detail = TextSize(12f, 16f),
                gap = 16.dp,
                rail = 104.dp,
                railButton = 64.dp,
                message = 78.dp,
            )
        private val tablet =
            StudyMetrics(
                progress = 3.dp,
                button = 80.dp,
                between = 12.dp,
                detailGap = 4.dp,
                name = TextSize(20f, 26f),
                detail = TextSize(13f, 19f),
                gap = 24.dp,
                rail = 132.dp,
                railButton = 96.dp,
                message = 136.dp,
            )
        private val desktop =
            StudyMetrics(
                progress = 2.dp,
                button = 32.dp,
                between = 8.dp,
                detailGap = 6.dp,
                name = TextSize(13f, 20f),
                detail = TextSize(13f, 20f),
                gap = 24.dp,
                rail = 0.dp,
                railButton = 0.dp,
                message = 0.dp,
            )

        fun of(layout: Layout): StudyMetrics =
            when (layout) {
                Layout.PHONE -> phone
                Layout.TABLET_TALL, Layout.TABLET -> tablet
                Layout.DESKTOP -> desktop
            }
    }
}
