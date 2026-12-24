package dev.flashdance.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Two installs with one device id would overwrite each other's changes on the way to a third. */
class CopiedInstallTest {
    private var devices = 100L

    private suspend fun TestFiles.deviceOf(
        machine: String?,
        folder: DataFolder = this.folder,
        countsFolder: Boolean = true,
    ): Long {
        val on = DataPlatform(platform.files, platform.database, machine, countsFolder)
        val collection = CollectionFiles(on, folder, clock, newDevice = { ++devices }).open().value()
        return collection.synced.look { clock().device }.also { collection.close() }
    }

    private fun TestFiles.copy(): DataFolder {
        val to = DataFolder(folder.root / "copy")
        platform.files.createDirectories(to.root)
        platform.files.copy(folder.collection, to.collection)
        return to
    }

    @Test
    fun anInstallKeepsItsId() =
        storageTest {
            val device = deviceOf("a")
            assertEquals(device, deviceOf("a"))
            assertEquals(device, deviceOf(null), "a system that says nothing changes nothing")
            assertEquals(device, deviceOf("a"))
        }

    @Test
    fun oneFromBeforeThisWasNotedKeepsItsIdToo() =
        storageTest {
            val device = deviceOf(null)
            assertEquals(device, deviceOf("a"))
        }

    @Test
    fun aCopyTakesAnIdOfItsOwn() =
        storageTest {
            val device = deviceOf("a")
            assertNotEquals(device, deviceOf("a", copy()), "in another folder")
            assertEquals(device, deviceOf("a"), "the one that was copied")
            assertNotEquals(device, deviceOf("b"), "on another machine")
        }

    @Test
    fun aFolderThatTheSystemMovesIsNoCopy() =
        storageTest {
            val device = deviceOf("a", countsFolder = false)
            assertEquals(device, deviceOf("a", copy(), countsFolder = false))
        }
}
