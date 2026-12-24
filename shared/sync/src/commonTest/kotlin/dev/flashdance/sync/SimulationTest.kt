package dev.flashdance.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertNull

/** A few runs on every platform. ManyRunsTest does the rest on the JVM. */
class SimulationTest {
    @Test
    fun devicesAgreeAndNothingIsLost() =
        runTest {
            for (seed in 1L..150L) assertNull(Simulation(seed).run(), "seed $seed")
        }
}
