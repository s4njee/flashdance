package dev.flashdance.ui

import dev.flashdance.core.Command
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.BrowseSort
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Texts that few people write, and that neither break a screen nor lose a letter (S13.8). */
class OddTextsTest {
    private class Odd(
        val name: String,
        val front: String,
        val back: String,
    )

    private val odd =
        listOf(
            Odd(
                "arabic",
                "\u0645\u0627 \u0647\u0648 \u0639\u0627\u0635\u0645\u0629 \u0645\u0635\u0631 (Egypt)\u061f",
                "\u0627\u0644\u0642\u0627\u0647\u0631\u0629 \u2013 Cairo, 30\u00b0",
            ),
            Odd(
                "emoji",
                "\ud83d\udc69\u200d\ud83d\udd2c \ud83c\uddef\ud83c\uddf5 \ud83d\udc4d\ud83c\udffd",
                "scientist, Japan, thumbs up \ud83d\udc68\u200d\ud83d\udc69\u200d\ud83d\udc67\u200d\ud83d\udc66",
            ),
            Odd(
                "long-word",
                "Donaudampfschifffahrtselektrizit\u00e4tenhauptbetriebswerkbauunterbeamtengesellschaft",
                "https://example.org/" + "a/very/long/path".repeat(12),
            ),
            Odd(
                "combining",
                "Z\u0351\u036b\u0343\u036a\u0302\u036b\u033d\u034f\u0334\u0319\u0324a\u0300\u0301\u0302\u0303\u0304\u0305\u0306\u0307l\u0327\u0328\u0329\u032ag\u033f\u0346\u0342o",
                "e\u0301 = \u00e9, \u0915\u094d\u0937\u093f, \u0e01\u0e33",
            ),
            Odd("thousand-lines", "How many lines?", (1..1_000).joinToString("\n") { "Line $it" }),
        )

    private fun oddTexts(device: Device) =
        appTest(device, sample = false) {
            runBlocking {
                val deck = collection.run(Command.CreateDeck("Odd")).value().deck!!
                odd.forEach {
                    val note = NoteContent(deck, NoteKind.BASIC, it.front, it.back, it.back.take(200), "x")
                    collection.run(Command.AddNote(note)).value()
                }
            }
            press("Study Odd")
            odd.forEach {
                see("Show answer")
                press("Show answer")
                see("Good")
                shoot("odd-${it.name}", tolerated = SYSTEM_FONTS)
                press("Good")
            }
            if (device.isPhone) press("Close")
            press("Browse")
            wait("the list is read") { model.browse.view != null }
            shoot("odd-browse")
            val stored =
                runBlocking {
                    collection
                        .browse(BrowseQuery(sort = BrowseSort.FRONT))
                        .value()
                        .page(0, 10)
                        .value()
                }
            assertEquals(
                odd.map { it.front to it.back }.toSet(),
                stored.map { it.note.front to it.note.back }.toSet(),
            )
        }

    private companion object {
        /**
         * The app brings no fonts for most of these scripts, and the system's are drawn a little differently
         * in each version.
         */
        const val SYSTEM_FONTS = 0.003
    }

    @Test
    fun phone() = oddTexts(Device.PHONE)

    @Test
    fun desktop() = oddTexts(Device.DESKTOP_SMALLEST)
}
