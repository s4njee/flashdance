package dev.flashdance.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Whether controls are sized for a pointer (desktop) or for fingers (phone and tablet). */
enum class Density { POINTER, TOUCH }

/** Which of the designs is drawn. */
enum class Layout {
    PHONE,

    /** The tablet held upright. */
    TABLET_TALL,
    TABLET,
    DESKTOP,
    ;

    val isTablet: Boolean get() = this == TABLET || this == TABLET_TALL

    companion object {
        private val MEDIUM = 600.dp
        private val EXPANDED = 840.dp

        /** A phone on its side is as wide as a tablet, and far too short for the tablet's design. */
        private val TALL_ENOUGH = 480.dp

        /** By the window's size. A desktop window squeezed narrower than its minimum gets the phone's. */
        fun of(
            width: Dp,
            height: Dp,
            density: Density,
        ): Layout =
            when {
                width < MEDIUM -> PHONE
                density == Density.POINTER -> DESKTOP
                height < TALL_ENOUGH -> PHONE
                width < EXPANDED -> TABLET_TALL
                else -> TABLET
            }
    }
}
