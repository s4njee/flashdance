package dev.flashdance.io

import kotlin.test.Test
import kotlin.test.assertEquals

class TableTest {
    private fun rows(text: String) = Table.parse(text.encodeToByteArray()).rows

    @Test
    fun theSeparatorIsFoundOut() {
        assertEquals(',', Table.parse("a,b\nc,d".encodeToByteArray()).separator)
        assertEquals('\t', Table.parse("one, two\tb\nthree\td, e, f".encodeToByteArray()).separator)
        assertEquals(';', Table.parse("1,5;b\n2,5;d\n3;e".encodeToByteArray()).separator)
        assertEquals(listOf(listOf("only")), rows("only"))
    }

    @Test
    fun quotedCellsHoldAnything() {
        val row = listOf("a, b", "say \"yes\"", "two\nlines", " spaces ", "", "Größe 漢字")
        listOf(',', ';', '\t').forEach { separator ->
            val file = Table.line(row, separator) + Table.line(List(6) { "x$it" }, separator)
            assertEquals(listOf(row, List(6) { "x$it" }), rows(file))
        }
    }

    @Test
    fun oddFilesAreReadAsFarAsTheyGo() {
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), rows("a,b\r\n\r\nc,d\r\n,\r\n"))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), rows("a,b\rc,d"))
        // A quote that is never closed, or stands inside a word.
        assertEquals(listOf(listOf("\"a", "b"), listOf("c", "d")), rows("\"a,b\nc,d"))
        assertEquals(listOf(listOf("5\" disk", "b")), rows("5\" disk,b"))
        assertEquals(emptyList(), rows(""))
        assertEquals(emptyList(), rows("\n\n"))
    }

    @Test
    fun otherEncodingsAreRead() {
        val text = "Größe,€\nä,b"
        val wanted = listOf(listOf("Größe", "€"), listOf("ä", "b"))
        val little = text.flatMap { listOf(it.code.toByte(), (it.code shr 8).toByte()) }
        assertEquals(wanted, Table.parse(byteArrayOf(-1, -2) + little).rows)
        val big = text.flatMap { listOf((it.code shr 8).toByte(), it.code.toByte()) }
        assertEquals(wanted, Table.parse(byteArrayOf(-2, -1) + big).rows)
        assertEquals(wanted, rows("\uFEFF$text"))
        val western = text.map { if (it == '€') 0x80.toByte() else it.code.toByte() }.toByteArray()
        assertEquals(wanted, Table.parse(western).rows)
    }
}
