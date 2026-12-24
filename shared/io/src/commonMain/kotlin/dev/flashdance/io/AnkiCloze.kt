package dev.flashdance.io

/** An Anki cloze as Flashdance writes one. */
internal class AnkiCloze(
    val text: String,
    /** For each gap in reading order, the `ord` its card has in Anki: `c1` is 0. */
    val ords: List<Int>,
    val hints: List<String>,
)

private class Gap(
    /** Null for the text around all gaps. */
    val ord: Int?,
    val text: StringBuilder = StringBuilder(),
)

private const val LONGEST_NUMBER = 3

/** Where what follows `{{c12::` begins, and the 12; null when that is not what is at [at]. */
private fun opening(
    text: String,
    at: Int,
): Pair<Int, Int>? {
    if (!text.startsWith("{{c", at)) return null
    val digits =
        text.substring(at + 3, minOf(text.length, at + 3 + LONGEST_NUMBER)).takeWhile {
            it in
                '0'..'9'
        }
    val end = at + 3 + digits.length
    val number = digits.toIntOrNull()?.takeIf { it > 0 } ?: return null
    return if (text.startsWith("::", end)) end + 2 to number - 1 else null
}

/** `{{c1::text::hint}}` becomes `[[text]]`. A gap inside another becomes part of the outer one. */
internal fun ankiCloze(source: String): AnkiCloze {
    // Brackets of its own must not turn into gaps.
    val text = source.replace("[[", "[ [").replace("]]", "] ]")
    val open = mutableListOf(Gap(null))
    val ords = mutableListOf<Int>()
    val hints = mutableListOf<String>()
    var at = 0
    while (at < text.length) {
        val opening = opening(text, at)
        if (opening != null) {
            open += Gap(opening.second)
            at = opening.first
        } else if (open.size > 1 && text.startsWith("}}", at)) {
            close(open, ords, hints)
            at += 2
        } else {
            open.last().text.append(text[at])
            at++
        }
    }
    // One that is never closed is only text.
    while (open.size > 1) open.removeAt(open.lastIndex).let { open.last().text.append(it.text) }
    return AnkiCloze(open.single().text.toString(), ords, hints)
}

private fun close(
    open: MutableList<Gap>,
    ords: MutableList<Int>,
    hints: MutableList<String>,
) {
    val gap = open.removeAt(open.lastIndex)
    val whole = gap.text.toString()
    val answer = whole.substringBefore("::").trim('[', ']')
    val hint = whole.substringAfter("::", "").trim()
    if (hint.isNotEmpty()) hints += hint
    if (open.size > 1 || answer.isBlank()) {
        open.last().text.append(answer)
    } else {
        ords += gap.ord!!
        open
            .last()
            .text
            .append("[[")
            .append(answer)
            .append("]]")
    }
}
