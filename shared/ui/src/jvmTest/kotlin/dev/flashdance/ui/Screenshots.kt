package dev.flashdance.ui

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.fail

/**
 * Compares what a test drew with the image stored in `src/jvmTest/screenshots`.
 * `FLASHDANCE_UPDATE_SCREENSHOTS=1` stores what was drawn instead; look at it before committing it.
 */
object Screenshots {
    private val stored = File(System.getProperty("flashdance.root"), "shared/ui/src/jvmTest/screenshots")
    private val failures = File(System.getProperty("flashdance.root"), "shared/ui/build/screenshots")
    private val update = System.getenv("FLASHDANCE_UPDATE_SCREENSHOTS") == "1"

    /** Text edges differ by a shade between machines; a moved or missing glyph differs by far more. */
    private const val CHANNEL_TOLERANCE = 24
    const val PIXEL_SHARE = 0.001

    fun check(
        name: String,
        drawn: BufferedImage,
        tolerated: Double = PIXEL_SHARE,
    ) {
        val file = stored.resolve("$name.png")
        if (update) {
            file.parentFile.mkdirs()
            ImageIO.write(drawn, "png", file)
            return
        }
        if (!file.exists()) fail("No stored screenshot $file. Run with FLASHDANCE_UPDATE_SCREENSHOTS=1.")
        val share = difference(ImageIO.read(file), drawn)
        if (share > tolerated) {
            val actual = failures.resolve("$name.png")
            actual.parentFile.mkdirs()
            ImageIO.write(drawn, "png", actual)
            fail("$name: %.2f %% of pixels differ. Drawn: $actual".format(share * 100))
        }
    }

    private fun difference(
        expected: BufferedImage,
        actual: BufferedImage,
    ): Double {
        if (expected.width != actual.width || expected.height != actual.height) return 1.0
        var different = 0
        for (y in 0 until actual.height) {
            for (x in 0 until actual.width) {
                val a = expected.getRGB(x, y)
                val b = actual.getRGB(x, y)
                if (a != b &&
                    CHANNELS.any { abs((a shr it and 0xFF) - (b shr it and 0xFF)) > CHANNEL_TOLERANCE }
                ) {
                    different++
                }
            }
        }
        return different.toDouble() / (actual.width * actual.height)
    }

    private val CHANNELS = listOf(0, 8, 16)
}
