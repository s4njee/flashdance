package dev.flashdance.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** What the system's bars, the cut-out and the home indicator cover at each edge. */
@Immutable
data class SafeArea(
    val left: Dp = 0.dp,
    val top: Dp = 0.dp,
    val right: Dp = 0.dp,
    val bottom: Dp = 0.dp,
)

val LocalSafeArea = staticCompositionLocalOf { SafeArea() }

@Composable
internal fun WindowInsets.toSafeArea(): SafeArea =
    with(LocalDensity.current) {
        val direction: LayoutDirection = LocalLayoutDirection.current
        SafeArea(
            getLeft(this, direction).toDp(),
            getTop(this).toDp(),
            getRight(this, direction).toDp(),
            getBottom(this).toDp(),
        )
    }
