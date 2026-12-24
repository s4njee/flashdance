package dev.flashdance.core

/** A piece of a cloze text: plain words, or a gap the reader has to fill. */
sealed interface ClozeSegment {
    val text: String

    data class Plain(
        override val text: String,
    ) : ClozeSegment

    data class Gap(
        override val text: String,
        /** Counts gaps from 0 in reading order; the card for this gap has the same `ord`. */
        val index: Int,
    ) : ClozeSegment
}

/** Reads and writes the `[[gap]]` syntax. */
object Cloze {
    private const val OPEN = "[["
    private const val CLOSE = "]]"

    /**
     * Splits [text] into segments. Brackets that do not form a gap (unclosed, empty or blank) stay
     * as plain text, so [format] always gives back exactly what was parsed.
     */
    fun parse(text: String): List<ClozeSegment> {
        val segments = mutableListOf<ClozeSegment>()
        val plain = StringBuilder()
        var gaps = 0
        var at = 0
        while (at < text.length) {
            val gap = if (text.startsWith(OPEN, at)) gapAt(text, at) else null
            if (gap == null) {
                plain.append(text[at])
                at++
            } else {
                if (plain.isNotEmpty()) segments += ClozeSegment.Plain(plain.toString())
                plain.clear()
                segments += ClozeSegment.Gap(gap, gaps++)
                at += OPEN.length + gap.length + CLOSE.length
            }
        }
        if (plain.isNotEmpty()) segments += ClozeSegment.Plain(plain.toString())
        return segments
    }

    fun format(segments: List<ClozeSegment>): String =
        segments.joinToString("") {
            when (it) {
                is ClozeSegment.Plain -> it.text
                is ClozeSegment.Gap -> OPEN + it.text + CLOSE
            }
        }

    fun hasGap(text: String): Boolean = parse(text).any { it is ClozeSegment.Gap }

    /** What [wrap] makes: the text, and the part of it to select then. */
    data class Wrapped(
        val text: String,
        val start: Int,
        val end: Int,
    )

    /**
     * Makes a gap of what is selected from [start] to [end], without the spaces around it. With nothing
     * selected it opens an empty gap to type in. Gaps inside the selection become part of the new one,
     * since gaps do not go inside each other.
     */
    fun wrap(
        text: String,
        start: Int,
        end: Int,
    ): Wrapped {
        val picked = text.substring(start, end)
        val words = picked.replace(OPEN, "").replace(CLOSE, "").trim()
        if (words.isEmpty()) {
            val inside = end + OPEN.length
            return Wrapped(text.take(end) + OPEN + CLOSE + text.drop(end), inside, inside)
        }
        val before = text.take(start) + picked.takeWhile { it.isWhitespace() } + OPEN
        val after = CLOSE + picked.takeLastWhile { it.isWhitespace() } + text.drop(end)
        val behind = before.length + words.length + CLOSE.length
        return Wrapped(before + words + after, behind, behind)
    }

    /** The text inside the gap that opens at [at], or null when what follows is not a gap. */
    private fun gapAt(
        text: String,
        at: Int,
    ): String? {
        val start = at + OPEN.length
        val end = text.indexOf(CLOSE, start)
        if (end < 0) return null
        return text.substring(start, end).takeIf { it.isNotBlank() && OPEN !in it }
    }
}
