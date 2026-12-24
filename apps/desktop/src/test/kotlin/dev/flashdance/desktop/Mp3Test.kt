package dev.flashdance.desktop

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class Mp3Test {
    /** Two seconds of 440 Hz. */
    private val tone = checkNotNull(javaClass.getResourceAsStream("/tone.mp3")).use { it.readBytes() }

    private fun samples(content: ByteArray): List<Short> =
        buildList {
            Mp3.decode(content) { pcm ->
                assertEquals(22_050 to 1, pcm.rate to pcm.channels)
                addAll(pcm.samples.take(pcm.size))
                true
            }
        }

    @Test
    fun aToneIsDecoded() {
        val samples = samples(tone)
        assertTrue(abs(samples.size / 22_050.0 - 2) < 0.15, "${samples.size} samples")
        val middle = samples.subList(11_025, 33_075)
        assertTrue(middle.max() > 2_000)
        val ups = middle.zipWithNext().count { (a, b) -> a < 0 && b >= 0 }
        assertTrue(ups in 438..442, "$ups Hz")
    }

    @Test
    fun itEndsWhenNobodyListens() {
        var frames = 0
        Mp3.decode(tone) { ++frames < 3 }
        assertEquals(3, frames)
    }

    /** JLayer would make room for all that the tag claims. */
    @Test
    fun aTagThatClaimsTooMuchIsNoSound() {
        val claims = "ID3".toByteArray() + byteArrayOf(4, 0, 0, 127, 127, 127, 127) + tone
        assertEquals(0, Mp3.decode(claims) { true })
        val tagged = "ID3".toByteArray() + byteArrayOf(4, 0, 0, 0, 0, 0, 2, 1, 1) + tone
        assertEquals(samples(tone).size, samples(tagged).size)
    }

    @Test
    fun damagedFilesNeitherThrowNorHang() {
        val random = Random(1)
        val took =
            measureTime {
                repeat(2_000) { n ->
                    val bad = tone.copyOf(if (n % 3 == 0) random.nextInt(tone.size) else tone.size)
                    repeat(random.nextInt(1, 200)) {
                        if (bad.isNotEmpty()) bad[random.nextInt(bad.size)] = random.nextInt().toByte()
                    }
                    Mp3.decode(bad) { true }
                }
                repeat(500) { Mp3.decode(random.nextBytes(random.nextInt(20_000))) { true } }
                Mp3.decode(ByteArray(0)) { true }
                Mp3.decode(ByteArray(1_000_000) { -1 }) { true }
            }
        assertTrue(took < 120.seconds, "$took")
    }
}
