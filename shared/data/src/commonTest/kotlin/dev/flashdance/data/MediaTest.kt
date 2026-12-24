package dev.flashdance.data

import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import okio.Buffer
import okio.ByteString.Companion.decodeHex
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class MediaTest {
    private fun media(content: ByteArray) =
        Media(MediaSide.FRONT, MediaType.PNG, MediaStore.idOf(content), content.size)

    @Test
    fun nothingButAHashNamesAFile() {
        val good = "0123456789abcdef".repeat(4)
        assertEquals(good, MediaId(good).value)
        listOf("", "../../../etc/passwd", good.uppercase(), good.drop(1), "$good/", good.replace('0', '/'))
            .forEach { name -> assertFailsWith<IllegalArgumentException>(name) { MediaId(name) } }
    }

    @Test
    fun aFileIsKeptOnceAndOnlyWhole() =
        storageTest {
            val store = files.media
            val content = "a picture".encodeToByteArray()
            val id = store.put(content)
            assertEquals(MediaStore.idOf(content), id)
            store.put(content)
            assertTrue(store.has(media(content)))
            assertContentEquals(content, store.read(media(content)))
            assertFalse(store.put(id, "something else".encodeToByteArray()))
            val all =
                platform.files
                    .listRecursively(folder.media)
                    .filter { !it.isFolder() }
                    .toList()
            assertEquals(listOf(store.path(id)), all, "nothing half-written stays")

            // As a power failure may leave it: shorter, or of the right length with other bytes.
            platform.files.write(store.path(id)) { writeUtf8("a pic") }
            assertFalse(store.has(media(content)))
            assertNull(store.read(media(content)))
            platform.files.write(store.path(id)) { write(ByteArray(content.size)) }
            assertNull(store.read(media(content)))
            assertTrue(store.put(id, content), "and it can come again")
            assertContentEquals(content, store.read(media(content)))
        }

    private fun okio.Path.isFolder() =
        okio.FileSystem.SYSTEM
            .metadata(this)
            .isDirectory

    @Test
    fun whatNobodyUsesGoesAfterAWhile() =
        storageTest {
            val store = files.media
            val (used, unused) = List(2) { store.put("file $it".encodeToByteArray()) }
            val now =
                Clock.System
                    .now()
            assertEquals(0, store.clean(setOf(used), now), "it may be about to be used")
            assertEquals(0, store.clean(setOf(used), now + 29.days))
            assertEquals(0, store.clean(setOf(used, unused), now + 40.days), "used again")
            assertEquals(0, store.clean(setOf(used), now + 41.days), "and counted from the start")
            assertEquals(1, store.clean(setOf(used), now + 71.days))
            assertTrue(platform.files.exists(store.path(used)))
            assertFalse(platform.files.exists(store.path(unused)))
        }

    private fun probe(hex: String) = Probed.of(Buffer().write(hex.replace(" ", "").decodeHex()))

    private fun assertPicture(
        type: MediaType,
        width: Int,
        height: Int,
        hex: String,
    ) = probe(hex).let { assertEquals(Triple(type, width, height), Triple(it?.type, it?.width, it?.height)) }

    @Test
    fun picturesAreToldFromTheirContent() {
        val frame = "ffc0 0011 08 00b4 0140 03"
        assertPicture(MediaType.JPEG, 320, 180, "ffd8 ffe0 0004 1234 $frame")
        assertPicture(MediaType.JPEG, 320, 180, "ffd8 ffe1 0003 11 ffffc4 0002 $frame")
        assertPicture(MediaType.PNG, 640, 480, "89504e470d0a1a0a 0000000d 49484452 00000280 000001e0")
        assertPicture(MediaType.GIF, 5, 6, "474946383961 0500 0600")
        assertPicture(
            MediaType.WEBP,
            3,
            4,
            "52494646 00000000 57454250 56503858 0a000000 00000000 020000 030000",
        )
        assertTrue(probe("89504e470d0a1a0a 0000000d 49484452 00007530 00007530")!!.isTooLarge)
        assertTrue(probe("89504e470d0a1a0a 0000000d 49484452 ffffffff 00000001")!!.isTooLarge)
        assertTrue(probe("89504e470d0a1a0a 0000000d 49484452 00000000 00000001")!!.isTooLarge)
    }

    @Test
    fun soundsAreToldFromTheirContent() {
        assertEquals(MediaType.MP3, probe("49443304 0000 0000")?.type)
        assertEquals(MediaType.MP3, probe("fffb9004")?.type)
        assertEquals(MediaType.WAV, probe("52494646 00000000 57415645")?.type)
        assertEquals(MediaType.FLAC, probe("664c6143 00")?.type)
        assertEquals(MediaType.AAC, probe("00000020 66747970 4d344120")?.type)
        assertEquals(MediaType.OGG, probe("4f676753" + "00".repeat(24) + "4f70757348656164")?.type)
    }

    @Test
    fun nothingElseIsTaken() {
        listOf(
            "",
            "ff",
            "ffd8ff",
            "ffd8 ffe0 0000",
            "ffd8 ffe0 ffff 00",
            "89504e470d0a1a0a",
            "474946383961 05",
            "52494646 00000000 57454250 56503858",
            // A film in MP4, one in Ogg, HTML, SVG, and an MPEG frame that cannot be.
            "00000020 66747970 69736f6d",
            "4f676753" + "00".repeat(24) + "807468656f726100",
            "3c68746d6c3e",
            "3c73766720786d6c6e733d",
            "fffff0ff",
        ).forEach { assertNull(probe(it), it) }
    }
}
