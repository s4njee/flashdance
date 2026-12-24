package dev.recto.desktop

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopFilesTest {
    private val folder = Files.createTempDirectory("recto").toFile()

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    private fun saved(name: String) = withEnding(File(folder, name), "Recto 2026-12-23.recto").name

    @Test
    fun aFileKeepsTheEndingThatSaysWhatItIs() {
        assertEquals("mine.recto", saved("mine.recto"))
        assertEquals("mine.RECTO", saved("mine.RECTO"))
        assertEquals("mine.recto", saved("mine"))
        assertEquals("v1.2.recto", saved("v1.2"))
    }

    @Test
    fun anotherFileIsNotReplaced() {
        File(folder, "mine.recto").writeText("other")
        assertEquals("mine 2.recto", saved("mine"))
        // About this one the dialog has asked.
        assertEquals("mine.recto", saved("mine.recto"))
    }
}
