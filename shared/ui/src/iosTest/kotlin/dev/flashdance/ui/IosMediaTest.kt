package dev.flashdance.ui

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntSize
import dev.flashdance.core.MediaType
import dev.flashdance.ui.media.decodePicture
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosMediaTest {
    @Test
    fun aPictureIsTurnedAndNoLargerThanWanted() {
        val whole = checkNotNull(decodePicture(TURNED_PICTURE, IntSize(500, 500)))
        assertEquals(20 to 40, whole.width to whole.height)
        val pixels = whole.toPixelMap()
        assertTrue(pixels[10, 5].blue > 0.8f && pixels[10, 5].red < 0.3f, "${pixels[10, 5]}")
        assertTrue(pixels[10, 35].red > 0.8f && pixels[10, 35].blue < 0.3f, "${pixels[10, 35]}")
        val small = checkNotNull(decodePicture(TURNED_PICTURE, IntSize(500, 10)))
        assertEquals(5 to 10, small.width to small.height)
    }

    @Test
    fun aDamagedPictureIsNone() {
        assertNull(decodePicture(ByteArray(0), IntSize(10, 10)))
        assertNull(decodePicture("no picture".encodeToByteArray(), IntSize(10, 10)))
        repeat(TURNED_PICTURE.size) { decodePicture(TURNED_PICTURE.copyOf(it), IntSize(10, 10)) }
    }

    @Test
    fun aDamagedSoundCannotBePlayed() {
        val file: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "flashdance-bad-sound"
        FileSystem.SYSTEM.write(file) { writeUtf8("no sound") }
        try {
            listOf(MediaType.MP3, MediaType.WAV, MediaType.OGG).forEach {
                assertEquals(false, runBlocking { IosSounds().play(file, it, isAsked = false) }, "$it")
            }
        } finally {
            FileSystem.SYSTEM.delete(file)
        }
        assertEquals(false, runBlocking { IosSounds().play(file, MediaType.MP3, isAsked = true) })
    }
}
