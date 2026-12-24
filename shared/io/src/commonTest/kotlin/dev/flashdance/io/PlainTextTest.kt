package dev.flashdance.io

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class PlainTextTest {
    private fun text(html: String) = plainText(html).text

    @Test
    fun breaksStayAndTagsGo() {
        assertEquals("a\nb", text("a<br>b"))
        assertEquals("a\nb\nc", text("<div>a</div><div>b</div>c"))
        assertEquals("a\n\nb", text("a<div><br></div><div>b</div>"))
        assertEquals("bold and more", text("<b class=\"x\">bold</b> and\n   <i>more</i>"))
        assertEquals("a\n\nb", text("a<br><br><br><br>b"))
        assertEquals("漢字(かんじ)", text("<ruby>漢字<rp>(</rp><rt>かんじ</rt><rp>)</rp></ruby>"))
        assertEquals("ab", text("a<!-- no --><style>x { y }</style><script>1 < 2</script>b"))
    }

    @Test
    fun furiganaAreWrittenAsRuby() {
        val both = furigana("でも 僕[ぼく]は 目[め]を", Reading.BOTH)
        assertEquals("でも僕(ぼく)は目(め)を", both)
        assertEquals("でも僕は目を", furigana("でも 僕[ぼく]は 目[め]を", Reading.KANJI))
        assertEquals("でもぼくはめを", furigana("でも 僕[ぼく]は 目[め]を", Reading.KANA))
        assertEquals("迷(めい)惑(わく)", furigana(" 迷[めい] 惑[わく]", Reading.BOTH))
        assertEquals("<b>目(め)</b>", furigana("<b>目[め]</b>", Reading.BOTH))
        listOf("[a]", "a[]", "a[b", "a [b]", "a]b", "", "a[sound:x.mp3]").forEach {
            assertEquals(it, furigana(it, Reading.BOTH))
        }
        listOf("a[".repeat(100_000), "a".repeat(200_000), "a[]".repeat(60_000)).forEach {
            val time = measureTime { furigana(it, Reading.BOTH) }
            assertTrue(time < 5.seconds, "$time")
        }
    }

    @Test
    fun entitiesAreRead() {
        assertEquals("a < b & c > \"d\" é 𝄞", text("a &lt; b &amp; c &gt; &quot;d&quot; &#233; &#x1D11E;"))
        assertEquals("a b", text("a&nbsp;&nbsp;b"))
        assertEquals("&what; & &#0; &#99999999; AT&T", text("&what; & &#0; &#99999999; AT&T"))
        assertEquals("1 < 2 and 3 > 2", text("1 < 2 and 3 > 2"))
    }

    @Test
    fun whatCannotBeKeptIsCounted() {
        val read = plainText("see <img src=\"a.png\"> hear [sound:a.mp3] [latex]x^2[/latex] \\(y\\) [$]z[/$]")
        assertEquals("see hear x^2 y z", read.text)
        assertEquals(2, read.media.size)
        assertEquals(3, read.formulas)
        assertEquals("[sound: never closed", text("[sound: never closed"))
    }

    /** Searching the rest of the text again at each of these would take minutes. */
    @Test
    fun noTextTakesLong() {
        val time =
            measureTime {
                listOf(
                    "<a ",
                    "<!--",
                    "[sound:",
                    "&amp",
                    "[latex]",
                    "{{c1::",
                    "<style>",
                    "<",
                    "\\(",
                    "}}",
                ).forEach {
                    plainText(it.repeat(200_000 / it.length))
                    ankiCloze(it.repeat(200_000 / it.length))
                }
                ankiCloze("{{c1::".repeat(30_000) + "}}".repeat(30_000))
            }
        assertTrue(time < 10.seconds, "$time")
    }

    private fun cloze(
        source: String,
        text: String,
        ords: List<Int>,
        vararg hints: String,
    ) = ankiCloze(source).let {
        assertEquals(text, it.text)
        assertEquals(ords, it.ords)
        assertEquals(hints.toList(), it.hints)
    }

    @Test
    fun gapsTakeOurForm() {
        cloze(
            "The {{c1::Danube::river}} in {{c2::Vienna}}",
            "The [[Danube]] in [[Vienna]]",
            listOf(0, 1),
            "river",
        )
        cloze("{{c2::a}} {{c1::b}} {{c2::c}}", "[[a]] [[b]] [[c]]", listOf(1, 0, 1))
        cloze("{{c1::one {{c2::two}} three}}", "[[one two three]]", listOf(0))
        cloze("{{c1::}} {{c0::x}} {{c::y}} {{Front}}", " {{c0::x}} {{c::y}} {{Front}}", emptyList())
        cloze("{{c1::never closed", "never closed", emptyList())
        cloze("a [[b]] {{c1::[[c]]}}", "a [ [b] ] [[ [c] ]]".replace("[[ [c] ]]", "[[ [c] ]]"), listOf(0))
    }
}
