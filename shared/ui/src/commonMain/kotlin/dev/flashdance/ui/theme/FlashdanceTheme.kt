package dev.flashdance.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.xcalibur_inter_medium
import dev.flashdance.ui.res.xcalibur_inter_regular
import dev.flashdance.ui.res.xcalibur_inter_semibold
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.unit.Density as ScreenDensity

private val LocalColors = staticCompositionLocalOf { FlashdanceColors() }
private val LocalLayout = staticCompositionLocalOf { Layout.PHONE }
private val LocalMetrics = staticCompositionLocalOf { Metrics.of(Layout.PHONE) }
private val LocalFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
private val LocalFullSize = staticCompositionLocalOf<ScreenDensity?> { null }
private val LocalReducedMotion = staticCompositionLocalOf { false }

object FlashdanceTheme {
    /** The desktop design draws the interface at 85 %; the study card stays at 100 %. */
    const val POINTER_SCALE = 0.85f

    val colors: FlashdanceColors
        @Composable get() = LocalColors.current
    val layout: Layout
        @Composable get() = LocalLayout.current
    val metrics: Metrics
        @Composable get() = LocalMetrics.current

    /** The person asked their system for less movement. */
    val reducedMotion: Boolean
        @Composable get() = LocalReducedMotion.current

    /** One pixel of the design, which the desktop does not scale down. */
    val hairline: Dp
        @Composable get() = if (LocalLayout.current == Layout.DESKTOP) (1 / POINTER_SCALE).dp else 1.dp

    /** Text in the interface font with tabular figures. Sizes are the design's at 100 %. */
    @Composable
    fun text(
        size: Float,
        line: Float = size * NORMAL_LINE,
        weight: FontWeight = FontWeight.Normal,
    ): TextStyle =
        TextStyle(
            // Arabic and Hebrew run from right to left, whatever the language of the screen.
            textDirection = TextDirection.Content,
            fontFamily = LocalFamily.current,
            fontSize = size.sp,
            lineHeight = line.sp,
            fontWeight = weight,
            fontFeatureSettings = "tnum",
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )

    @Composable
    fun text(
        size: TextSize,
        weight: FontWeight = FontWeight.Normal,
    ): TextStyle = text(size.size, size.line, weight)

    private const val NORMAL_LINE = 1.5f
}

/** Draws [content] as [layout] has it. Inside, every size is the design's at 100 %. */
@Composable
fun FlashdanceTheme(
    layout: Layout,
    accent: FlashdanceAccent = FlashdanceAccent.RED,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val family =
        FontFamily(
            Font(Res.font.xcalibur_inter_regular, FontWeight.Normal),
            Font(Res.font.xcalibur_inter_medium, FontWeight.Medium),
            Font(Res.font.xcalibur_inter_semibold, FontWeight.SemiBold),
        )
    val full = LocalDensity.current
    val scale = if (layout == Layout.DESKTOP) FlashdanceTheme.POINTER_SCALE else 1f
    CompositionLocalProvider(
        LocalColors provides FlashdanceColors(accent.color),
        LocalLayout provides layout,
        LocalMetrics provides Metrics.of(layout),
        LocalFamily provides family,
        LocalReducedMotion provides reducedMotion,
        LocalFullSize provides full,
        LocalDensity provides ScreenDensity(full.density * scale, full.fontScale),
        content = content,
    )
}

/** For the study card, which the desktop draws at 100 % inside an interface at 85 %. */
@Composable
fun FullSize(content: @Composable () -> Unit) =
    CompositionLocalProvider(
        LocalDensity provides (LocalFullSize.current ?: LocalDensity.current),
        content = content,
    )
