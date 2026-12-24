package dev.flashdance.core

import dev.flashdance.core.sample.sampleCards
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class SampleCardsTest {
    @Test
    fun sampleCardsAreTheArtboards() {
        val artboard = File(System.getProperty("flashdance.root"), "design/artboards/Main.dc.html").readText()
        assertEquals(27, sampleCards.size)
        sampleCards.forEach { card ->
            val ease = (card.ease / 1000.0).toString().removeSuffix(".0")
            assertContains(
                artboard,
                "['${card.deck}', '${card.front}', '${card.back}', '${card.note}', '${card.state}', " +
                    "${card.intervalDays}, ${card.due}, $ease, ${card.lapses}, '${card.tags}']",
            )
        }
    }
}
