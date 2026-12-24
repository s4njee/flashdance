package dev.flashdance.io

/** What is left of HTML as text, and what could not be kept. */
internal class PlainText(
    val text: String,
    /** The names of its pictures, sounds and films, each empty where it is no file of its own. */
    val media: List<String>,
    /** Formulas, of which the source is kept. */
    val formulas: Int,
)

/**
 * Reads the HTML of an Anki field. Tags go, but for the breaks they make. The time it takes grows with the
 * length of [html] and no faster, whatever is in it.
 */
internal fun plainText(html: String): PlainText = HtmlReader(html).read()

private class HtmlReader(
    private val html: String,
) {
    private val out = StringBuilder()
    private var at = 0
    private val media = mutableListOf<String>()
    private var formulas = 0

    /** Where each of these was last found, or that there is none any more, so nothing is searched twice. */
    private val found = HashMap<String, Int>()

    private fun next(
        what: String,
        from: Int,
    ): Int {
        val known = found[what]
        if (known != null && (known < 0 || known >= from)) return known
        return html.indexOf(what, from, ignoreCase = true).also { found[what] = it }
    }

    fun read(): PlainText {
        while (at < html.length) {
            val char = html[at]
            val done =
                when (char) {
                    '<' -> tag()
                    '&' -> entity()
                    '[' -> bracket()
                    '\\' -> mathMark()
                    else -> false
                }
            if (!done) {
                if (char.isWhitespace()) space() else out.append(char)
                at++
            }
        }
        val lines = out.toString().lines().map { it.trim() }
        val text = lines.filterIndexed { n, line -> line.isNotEmpty() || lines.getOrNull(n - 1) != "" }
        return PlainText(text.joinToString("\n").trim(), media, formulas)
    }

    private fun space() {
        if (out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
    }

    private fun newLine() {
        if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
    }

    private fun tag(): Boolean {
        val first = html.getOrNull(at + 1) ?: return false
        if (html.startsWith("<!--", at)) {
            val end = next("-->", at)
            at = if (end < 0) html.length else end + "-->".length
            return true
        }
        if (!first.isLetter() && first != '/' && first != '!') return false
        val end = next(">", at)
        if (end < 0) return false
        val isEnd = first == '/'
        val from = if (isEnd) at + 2 else at + 1
        val name =
            html
                .substring(from, minOf(end, from + LONGEST_NAME))
                .takeWhile {
                    it.isLetterOrDigit()
                }.lowercase()
        val tag = at
        at = end + 1
        when (name) {
            "br" -> out.append('\n')
            in BLOCKS -> newLine()
            "td", "th" -> space()
            "rt" -> out.append(if (isEnd) ')' else '(')
            in MEDIA -> if (!isEnd) media += source(tag, end).orEmpty()
            // These may say it inside, with a tag for each format.
            "audio", "video", "source" -> if (!isEnd) source(tag, end)?.let { media += it }
            in UNSEEN -> if (!isEnd) skipTo("</$name")
        }
        return true
    }

    /** What a tag names as its file. */
    private fun source(
        from: Int,
        to: Int,
    ): String? {
        val named = SOURCE.find(html.substring(from, to))?.groupValues ?: return null
        val name = named.drop(1).first { it.isNotEmpty() }
        return if ('&' in name) plainText(name.replace("<", "&lt;")).text else name
    }

    private fun skipTo(closing: String) {
        val end = next(closing, at)
        at = if (end < 0) html.length else end
    }

    private fun entity(): Boolean {
        val end = html.substring(at, minOf(html.length, at + LONGEST_NAME)).indexOf(';')
        if (end < 0) return false
        val name = html.substring(at + 1, at + end)
        val code =
            when {
                name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(HEX)
                name.startsWith("#") -> name.drop(1).toIntOrNull()
                else -> ENTITIES[name]?.code
            } ?: return false
        when {
            code == NO_BREAK_SPACE -> space()
            code in 1..Char.MAX_VALUE.code ->
                code.toChar().let {
                    if (it.isWhitespace()) {
                        space()
                    } else {
                        out
                            .append(
                                it,
                            )
                    }
                }
            code in SURROGATES_FROM..LAST_CODE -> {
                val high = (code - SURROGATES_FROM shr TEN_BITS) + Char.MIN_HIGH_SURROGATE.code
                val low = (code and LOW_TEN) + Char.MIN_LOW_SURROGATE.code
                out.append(high.toChar()).append(low.toChar())
            }
            else -> return false
        }
        at += end + 1
        return true
    }

    /** A sound goes, and of a formula in LaTeX only the marks around it. */
    private fun bracket(): Boolean {
        if (html.startsWith("[sound:", at, ignoreCase = true)) {
            val end = next("]", at)
            if (end < 0) return false
            media += html.substring(at + "[sound:".length, end).trim()
            at = end + 1
            return true
        }
        val mark = FORMULAS.find { html.startsWith(it, at, ignoreCase = true) } ?: return false
        if (!mark.startsWith("[/")) formulas++
        at += mark.length
        return true
    }

    /** The marks of MathJax: a backslash and a bracket. */
    private fun mathMark(): Boolean {
        val next = html.getOrNull(at + 1) ?: return false
        if (next !in "()[]") return false
        if (next in "([") formulas++
        at += 2
        return true
    }

    private companion object {
        const val LONGEST_NAME = 12
        const val HEX = 16
        const val NO_BREAK_SPACE = 0xa0
        const val SURROGATES_FROM = 0x10000
        const val LAST_CODE = 0x10ffff
        const val TEN_BITS = 10
        const val LOW_TEN = 0x3ff
        val BLOCKS =
            setOf("div", "p", "li", "ul", "ol", "tr", "table", "hr", "blockquote", "pre") +
                (1..6).map { "h$it" }
        val MEDIA = setOf("img", "object", "embed", "iframe", "svg")
        val SOURCE = Regex("\\ssrc\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s\"']+))", RegexOption.IGNORE_CASE)
        val UNSEEN = setOf("style", "script", "rp", "head", "title")
        val FORMULAS = listOf("[latex]", "[/latex]", "[$$]", "[/$$]", "[$]", "[/$]")
        val ENTITIES =
            mapOf(
                "amp" to '&',
                "lt" to '<',
                "gt" to '>',
                "quot" to '"',
                "apos" to '\'',
                "nbsp" to '\u00a0',
                "ensp" to ' ',
                "emsp" to ' ',
                "thinsp" to ' ',
                "hellip" to '…',
                "mdash" to '—',
                "ndash" to '–',
                "lsquo" to '‘',
                "rsquo" to '’',
                "ldquo" to '“',
                "rdquo" to '”',
                "laquo" to '«',
                "raquo" to '»',
                "bull" to '•',
                "middot" to '·',
                "times" to '×',
                "divide" to '÷',
                "plusmn" to '±',
                "deg" to '°',
                "rarr" to '→',
                "larr" to '←',
                "harr" to '↔',
                "le" to '≤',
                "ge" to '≥',
                "ne" to '≠',
                "euro" to '€',
                "pound" to '£',
                "copy" to '©',
                "reg" to '®',
                "sect" to '§',
                "para" to '¶',
            )
    }
}
