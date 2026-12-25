package dev.flashdance.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

class DesktopTest {
    @Test
    fun `the computer's name comes from the system, without waiting for a network`() {
        val (name, time) = measureTimedValue { Desktop.computerName() }
        assertTrue(name.isNotBlank())
        assertEquals(name.trim().substringBefore('.'), name)
        assertTrue(time < 5.seconds, "It took $time")
    }
}
