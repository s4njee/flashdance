package dev.flashdance.core

/** Tags are words, kept in one string with single spaces between them. */
object Tags {
    fun split(tags: String): List<String> =
        // Not a regular expression: `\s` leaves out the full-width space on some platforms.
        tags
            .map { if (it.isWhitespace()) ' ' else it }
            .joinToString("")
            .split(' ')
            .map { it.trimStart('#') }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

    /** One space between tags, no `#`, and each tag once whatever its capitals. */
    fun normalise(tags: String): String = split(tags).joinToString(" ")

    /** The tag being typed at the end of [tags]; empty after a space. */
    fun unfinished(tags: String): String = tags.takeLastWhile { !it.isWhitespace() }.trimStart('#')

    /** Those of [known] that the tag being typed could become, and that are not there yet. */
    fun completions(
        tags: String,
        known: List<String>,
        most: Int,
    ): List<String> {
        val start = unfinished(tags).lowercase()
        if (start.isEmpty()) return emptyList()
        val there = split(tags.dropLast(start.length)).map { it.lowercase() }
        return known
            .filter { it.lowercase().let { tag -> tag.startsWith(start) && tag != start && tag !in there } }
            .take(most)
    }

    /** [tags] with the one being typed made into [tag], ready for the next. */
    fun complete(
        tags: String,
        tag: String,
    ): String = tags.dropLast(tags.takeLastWhile { !it.isWhitespace() }.length) + tag + " "

    fun add(
        tags: String,
        tag: String,
    ): String = normalise("$tags $tag")
}
