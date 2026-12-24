package dev.flashdance.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.flashdance.ui.theme.FlashdanceAccent
import dev.flashdance.ui.theme.FlashdanceColors
import dev.flashdance.ui.theme.contrast
import kotlin.test.Test
import kotlin.test.assertTrue

/** Text can be read on whatever it stands on (S13.4). Disabled text is let off, as WCAG 2 has it. */
class ContrastTest {
    private val colors = FlashdanceColors()

    private fun Color.over(ground: Color) = compositeOver(ground)

    private val grounds =
        listOf(colors.bgCanvas, colors.bgApp, colors.bgGhostFar, colors.bgGhostNear, colors.bgControl)

    private fun check(
        texts: List<Color>,
        grounds: List<Color>,
    ) = texts.forEach { text ->
        grounds.forEach { ground ->
            val found = contrast(text, ground)
            assertTrue(found >= FlashdanceColors.READABLE, "$text on $ground: $found")
        }
    }

    @Test
    fun textOnTheAppsGrounds() =
        with(colors) {
            check(listOf(textFaint, stateNew, stateLearning, stateReview, link, danger), grounds)
        }

    @Test
    fun textOnWhatIsChosenOrUnderThePointer() =
        with(colors) {
            val lighter =
                listOf(bgControlHover, bgControlSelected, bgTrack) +
                    grounds.flatMap { listOf(washSelected.over(it), washHover.over(it)) }
            val texts =
                listOf(
                    textPrimary,
                    textSecondary,
                    textMuted,
                    stateNew,
                    stateLearning,
                    stateReview,
                    link,
                    danger,
                )
            check(texts, lighter)
        }

    @Test
    fun buttons() {
        FlashdanceAccent.entries.forEach { accent ->
            val fill = FlashdanceColors(accent.color).accentFill
            check(listOf(colors.onAccent), listOf(fill))
        }
        check(listOf(colors.goodSubtext, colors.bgApp), listOf(colors.textPrimary))
    }
}
