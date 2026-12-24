package dev.flashdance.io

/** What a CSV or TSV file holds: rows of cells. Rows may differ in length; empty ones are left out. */
data class Table(
    val rows: List<List<String>>,
    val separator: Char,
) {
    /** The most cells a row has. */
    val width: Int get() = rows.maxOfOrNull { it.size } ?: 0

    companion object {
        private const val QUOTE = '"'
        private val SEPARATORS = listOf(',', '\t', ';')
        private const val LOOKED_AT = 50

        /** Finds out by itself what the cells are separated by. */
        fun parse(content: ByteArray): Table {
            val text = decode(content)
            val separator = SEPARATORS.maxBy { fit(rows(text, it, LOOKED_AT)) }
            return Table(rows(text, separator, Int.MAX_VALUE), separator)
        }

        /** How many rows are split into as many cells as most rows are; none when nothing is split. */
        private fun fit(rows: List<List<String>>): Int =
            rows
                .groupingBy { it.size }
                .eachCount()
                .filterKeys { it > 1 }
                .values
                .maxOrNull() ?: 0

        private fun rows(
            text: String,
            separator: Char,
            most: Int,
        ): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            var row = mutableListOf<String>()
            val cell = StringBuilder()
            var at = 0

            fun endRow() {
                row += cell.toString()
                cell.clear()
                if (row.any { it.isNotBlank() }) rows += row
                row = mutableListOf()
            }
            while (at < text.length && rows.size < most) {
                val char = text[at]
                val quoted = if (char == QUOTE && cell.isBlank()) quotedAt(text, at) else null
                when {
                    quoted != null -> {
                        cell.clear()
                        cell.append(quoted.text)
                        at = quoted.end
                    }
                    char == separator -> {
                        row += cell.toString()
                        cell.clear()
                        at++
                    }
                    char == '\n' || char == '\r' -> {
                        endRow()
                        at += if (text.startsWith("\r\n", at)) 2 else 1
                    }
                    else -> {
                        cell.append(char)
                        at++
                    }
                }
            }
            if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
            return rows
        }

        private class Quoted(
            val text: String,
            val end: Int,
        )

        /** Null when the quote is never closed: then it is just a character. */
        private fun quotedAt(
            text: String,
            start: Int,
        ): Quoted? {
            val inside = StringBuilder()
            var at = start + 1
            while (true) {
                val quote = text.indexOf(QUOTE, at)
                if (quote < 0) return null
                inside.append(text, at, quote)
                if (text.getOrNull(quote + 1) != QUOTE) return Quoted(inside.toString(), quote + 1)
                inside.append(QUOTE)
                at = quote + 2
            }
        }

        /** A line of a file; cells are quoted where they have to be. */
        fun line(
            cells: List<String>,
            separator: Char,
        ): String =
            cells.joinToString(separator.toString(), postfix = "\r\n") { cell ->
                val plain =
                    cell.none { it == separator || it == QUOTE || it == '\n' || it == '\r' } &&
                        cell == cell.trim()
                if (plain) cell else QUOTE + cell.replace("\"", "\"\"") + QUOTE
            }
    }
}
