package dev.flashdance.io

import kotlin.test.Test

/**
 * Many more damaged files than `check` tries, each run of them with a seed of its own:
 * `./gradlew :shared:io:jvmTest --tests "*ManyDamagedTest*" -Pdamaged=100`. It does nothing without a number.
 */
class ManyDamagedTest {
    @Test
    fun nothingCrashesOrHarms() {
        val runs = System.getProperty("flashdance.damaged").toIntOrNull() ?: return
        val seeds = (1L..runs).toList()
        seeds.parallelStream().forEach { seed ->
            devicesTest { println("$seed: ${importDamaged(seed, ROUNDS)}") }
        }
    }

    private companion object {
        const val ROUNDS = 100
    }
}
