package dev.flashdance.desktop

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopFilesTest {
    private val folder = Files.createTempDirectory("flashdance").toFile()

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    private fun saved(name: String) = withEnding(File(folder, name), "Flashdance 2026-12-23.flashdance").name

    @Test
    fun aFileKeepsTheEndingThatSaysWhatItIs() {
        assertEquals("mine.flashdance", saved("mine.flashdance"))
        assertEquals("mine.FLASHDANCE", saved("mine.FLASHDANCE"))
        assertEquals("mine.flashdance", saved("mine"))
        assertEquals("v1.2.flashdance", saved("v1.2"))
    }

    @Test
    fun anotherFileIsNotReplaced() {
        File(folder, "mine.flashdance").writeText("other")
        assertEquals("mine 2.flashdance", saved("mine"))
        // About this one the dialog has asked.
        assertEquals("mine.flashdance", saved("mine.flashdance"))
    }
}
