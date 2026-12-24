package dev.flashdance.desktop

import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnlyCopyTest {
    private val folder = Files.createTempDirectory("flashdance").toFile()

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    @Test
    fun aSecondCopyCallsTheFirstAndEnds() {
        val called = Semaphore(0)
        val first = assertNotNull(OnlyCopy.claim(folder, "") { called.release() })
        repeat(2) {
            assertNull(OnlyCopy.claim(folder, "") { })
            assertTrue(called.tryAcquire(10, TimeUnit.SECONDS))
        }
        first.close()
        assertNotNull(OnlyCopy.claim(folder, "") { }).close()
    }

    @Test
    fun whatAKilledCopyLeftIsNoObstacle() {
        folder.resolve("flashdance.lock").writeText("")
        folder.resolve("flashdance.sock").writeText("")
        val called = Semaphore(0)
        assertNotNull(OnlyCopy.claim(folder, "") { called.release() }).use {
            assertNull(OnlyCopy.claim(folder, "") { })
            assertTrue(called.tryAcquire(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun aSecondCopyHandsOverItsFile() {
        val heard = LinkedBlockingQueue<String>()
        assertNotNull(OnlyCopy.claim(folder, "") { heard += it }).use {
            listOf("/home/me/Français.apkg", "").forEach { file ->
                assertNull(OnlyCopy.claim(folder, file) { })
                assertEquals(file, heard.poll(10, TimeUnit.SECONDS))
            }
        }
    }

    @Test
    fun anotherFolderIsAnotherCollection() {
        assertNotNull(OnlyCopy.claim(folder.resolve("a"), "") { }).use {
            assertNotNull(OnlyCopy.claim(folder.resolve("b"), "") { }).close()
        }
    }

    @Test
    fun rectoIsHeldOnlyWhileItIsClosed() {
        // It has never run there.
        assertNotNull(OnlyCopy.holdFormer(folder.resolve("none"))).close()
        val file = folder.resolve("recto.lock").also { it.writeText("") }
        assertNotNull(OnlyCopy.holdFormer(folder)).use { assertNull(OnlyCopy.holdFormer(folder)) }
        RandomAccessFile(file, "rw").use { recto ->
            recto.channel.lock().use { assertNull(OnlyCopy.holdFormer(folder)) }
            assertNotNull(OnlyCopy.holdFormer(folder)).close()
        }
    }
}
