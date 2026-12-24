package dev.flashdance.io

import kotlin.test.Test
import kotlin.test.assertTrue

class DamageTest {
    /** `ManyDamagedTest` does many more, on the desktop. */
    @Test
    fun damagedFilesNeitherCrashNorHarm() =
        devicesTest {
            val all = importDamaged(seed = 1, rounds = 40)
            // Otherwise the damage is too small or too great to try anything.
            all.forEach { (kind, it) -> assertTrue(it.taken > 0, "$kind: $it") }
        }
}
