package dev.flashdance.spike.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimulationTest {
    @Test
    fun settledRulesHold() {
        assertEquals(emptyMap(), problems(Rules()))
    }

    /** If the simulator cannot see these fail, its silence above means nothing. */
    @Test
    fun everyRuleIsNeeded() {
        val all = Rules()
        listOf(
            all.copy(scheduleFromLog = false),
            all.copy(cardIsNoteAndPlace = false),
            all.copy(outbox = false),
            all.copy(rememberEachBatch = false),
            all.copy(newIdAfterRestore = false),
            all.copy(laterStampWins = false),
        ).forEach { assertTrue(problems(it).isNotEmpty(), "$it") }
    }

    private fun problems(rules: Rules) =
        (0L until 3_000).mapNotNull { seed -> simulate(seed, rules)?.let { seed to it } }.toMap()
}
