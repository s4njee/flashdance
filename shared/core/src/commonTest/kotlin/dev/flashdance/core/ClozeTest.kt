package dev.flashdance.core

import io.kotest.common.ExperimentalKotest
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ClozeTest {
    @Test
    fun splitsAroundAGap() {
        assertEquals(
            listOf(
                ClozeSegment.Plain("Insulin is made by the "),
                ClozeSegment.Gap("beta cells", 0),
                ClozeSegment.Plain(" of the pancreas."),
            ),
            Cloze.parse("Insulin is made by the [[beta cells]] of the pancreas."),
        )
    }

    @Test
    fun numbersSeveralGaps() {
        val gaps = Cloze.parse("[[a]] and [[b]]").filterIsInstance<ClozeSegment.Gap>()
        assertEquals(listOf(ClozeSegment.Gap("a", 0), ClozeSegment.Gap("b", 1)), gaps)
    }

    @Test
    fun leavesBrokenBracketsAsText() {
        listOf("", "[[", "]]", "[[]]", "[[ ]]", "[[open", "a]] b", "[a]").forEach {
            assertFalse(Cloze.hasGap(it), it)
        }
    }

    @OptIn(ExperimentalKotest::class)
    @Test
    fun formatUndoesParse() =
        runTest {
            val pieces = Arb.element("[", "]", "[[", "]]", "a", " ", "\n", "語", "👩‍🔬", "é")
            checkAll(
                PropTestConfig(iterations = 5_000),
                Arb.list(pieces, 0..14).map { it.joinToString("") },
            ) {
                assertEquals(it, Cloze.format(Cloze.parse(it)))
            }
        }

    /** The selection is between the bars, before and after. */
    private fun wrap(marked: String): String {
        val start = marked.indexOf('|')
        val end = marked.lastIndexOf('|') - if (marked.count { it == '|' } == 2) 1 else 0
        val made = Cloze.wrap(marked.replace("|", ""), start, end)
        return made.text.replaceRange(made.start, made.end, "|" + made.text.substring(made.start, made.end))
    }

    @Test
    fun wrapsTheSelection() {
        assertEquals("made by [[beta cells]]| here", wrap("made by |beta cells| here"))
        assertEquals("by  [[beta]]|  cells", wrap("by | beta | cells"))
        assertEquals("a [[|]] b", wrap("a | b"))
        assertEquals("[[one two]]|", wrap("|[[one]] two|"))
        assertEquals("[[|]]", wrap("|"))
    }
}
