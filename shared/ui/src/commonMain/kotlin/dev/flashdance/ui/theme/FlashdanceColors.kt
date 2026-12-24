package dev.flashdance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.flashdance.core.CardStatus

/** The palette in `design/flashdance-tokens.json`; `DesignTokensTest` fails when the two differ. */
@Immutable
data class FlashdanceColors(
    val accent: Color = FlashdanceAccent.RED.color,
) {
    val bgCanvas = Color(0xFF040303)
    val bgApp = Color(0xFF0C0909)
    val bgGhostFar = Color(0xFF0E0B0B)
    val bgGhostNear = Color(0xFF110E0E)
    val bgControl = Color(0xFF161414)
    val heatEmpty = Color(0xFF1A1717)
    val bgControlHover = Color(0xFF242222)
    val borderRow = Color(0xFF262323)
    val bgTrack = Color(0xFF282626)
    val borderGhostNear = Color(0xFF2B2828)
    val bgControlSelected = Color(0xFF2E2C2C)
    val borderDefault = Color(0xFF2F2C2C)
    val borderControl = Color(0xFF383636)
    val chartBaseline = Color(0xFF454545)
    val textPrimary = Color(0xFFFAFAFA)
    val textSecondary = Color(0xFFDBDBDB)
    val textMuted = Color(0xFFAEAEAE)
    val textFaint = Color(0xFF808080)
    val textDisabled = Color(0xFF5C5C5C)
    val goodSubtext = Color(0xFF3A3636)
    val link = Color(0xFFF29B96)
    val danger = Color(0xFFF17471)
    val stateNew = Color(0xFF9E99F7)
    val stateLearning = Color(0xFFF2CF76)
    val stateReview = Color(0xFF65D9EB)

    /**
     * The primary button: the accent darkened so that white text on it stays readable. The design's share is
     * enough for all accents but green.
     */
    val accentFill: Color =
        generateSequence(ACCENT_FILL_SHARE) { it - DARKER }
            .map { accent.copy(alpha = it).compositeOver(Color.Black) }
            .first { contrast(Color.White, it) >= READABLE }

    // Washes over whatever is below, as the designs' rows and sheets have them.

    val washHover = Color.White.copy(alpha = 0.06f)
    val washSelected = Color.White.copy(alpha = 0.10f)
    val washTableRow = Color.White.copy(alpha = 0.04f)
    val scrim = Color.Black.copy(alpha = 0.6f)
    val shadow = Color.Black.copy(alpha = 0.3f)
    val onAccent = Color.White

    /** 0 for a day without reviews, then 1 to 4. */
    fun heat(level: Int): Color =
        if (level == 0) heatEmpty else textMuted.copy(alpha = HEAT_SHARES[level - 1]).compositeOver(bgApp)

    fun status(status: CardStatus): Color =
        when (status) {
            CardStatus.NEW -> stateNew
            CardStatus.LEARNING -> stateLearning
            CardStatus.REVIEW -> stateReview
            CardStatus.SUSPENDED -> textFaint
        }

    /** Every token by its name in the JSON file. */
    val named: Map<String, Color>
        get() =
            mapOf(
                "bgCanvas" to bgCanvas,
                "bgApp" to bgApp,
                "bgGhostFar" to bgGhostFar,
                "bgGhostNear" to bgGhostNear,
                "bgControl" to bgControl,
                "heatEmpty" to heatEmpty,
                "bgControlHover" to bgControlHover,
                "borderRow" to borderRow,
                "bgTrack" to bgTrack,
                "borderGhostNear" to borderGhostNear,
                "bgControlSelected" to bgControlSelected,
                "borderDefault" to borderDefault,
                "borderControl" to borderControl,
                "chartBaseline" to chartBaseline,
                "textPrimary" to textPrimary,
                "textSecondary" to textSecondary,
                "textMuted" to textMuted,
                "textFaint" to textFaint,
                "textDisabled" to textDisabled,
                "goodSubtext" to goodSubtext,
                "link" to link,
                "danger" to danger,
                "stateNew" to stateNew,
                "stateLearning" to stateLearning,
                "stateReview" to stateReview,
            )

    companion object {
        const val ACCENT_FILL_SHARE = 0.88f
        private const val DARKER = 0.01f

        /** Between text and what is behind it, as WCAG 2 asks for text of any size. */
        const val READABLE = 4.5f
        val HEAT_SHARES = listOf(0.16f, 0.34f, 0.58f, 0.92f)
    }
}

/** How far apart two opaque colours are, from 1 to 21, as WCAG 2 counts it. */
fun contrast(
    one: Color,
    other: Color,
): Float {
    val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
    return (light + GLARE) / (dark + GLARE)
}

private const val GLARE = 0.05f

/** The accents the design offers. */
enum class FlashdanceAccent(
    val color: Color,
) {
    RED(Color(0xFFE5484D)),
    BLUE(Color(0xFF3B5CF6)),
    PURPLE(Color(0xFF9B59D0)),
    GREEN(Color(0xFF3FA94F)),
}
