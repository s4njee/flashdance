package dev.flashdance.core

/** How large a card's front is set, from what it says. Each layout maps this to its own sizes. */
enum class FrontSize {
    /** A few Japanese characters: the character itself is the question. */
    GLYPH,
    NORMAL,
    LONG,
    ;

    companion object {
        private const val GLYPH_LIMIT = 8
        private const val LONG_FROM = 90
        private val JAPANESE = '\u3040'..'\u9fff'

        fun of(front: String): FrontSize =
            when {
                front.length < GLYPH_LIMIT && front.any { it in JAPANESE } -> GLYPH
                front.length > LONG_FROM -> LONG
                else -> NORMAL
            }
    }
}
