package dev.flashdance.core

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SortTest {
    @Test
    fun sortTextPutsCardsInThePrototypesOrder() =
        runTest {
            val sample = SampleCollection().load()
            val sorted = sample.rows.liveCards().sortedWith(compareBy({ it.sortText }, { it.id }))
            assertEquals(Prototype.sorted["front"], sorted.map { sample.cards.indexOf(it.id) })
            val byStatus = sample.rows.liveCards().sortedWith(compareBy({ it.status }, { it.id }))
            assertEquals(Prototype.sorted["state"], byStatus.map { sample.cards.indexOf(it.id) })
        }
}
