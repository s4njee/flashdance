package dev.flashdance.data

import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import okio.Path
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What an iCloud or computer backup of the phone leaves out. */
class PhoneBackupTest {
    @OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
    private fun isLeftOut(path: Path): Boolean =
        memScoped {
            // Made anew each time: a URL remembers what it was asked.
            val url = NSURL.fileURLWithPath(path.toString())
            val value = alloc<ObjCObjectVar<Any?>>()
            assertTrue(url.getResourceValue(value.ptr, forKey = NSURLIsExcludedFromBackupKey, error = null))
            (value.value as NSNumber).boolValue
        }

    @Test
    fun theAppsOwnFolderIsLeftOut() = assertTrue(isLeftOut(DataFolder.ios().root))

    @Test
    fun theFolderStaysLeftOutWhateverHappensInIt() =
        storageTest {
            assertTrue(folder.setInPhoneBackups(false))
            val sample = sample()
            sample.run(Command.Answer(sample.cards[0], Grade.GOOD, 1))
            // The side files are there, and in the folder.
            assertTrue(platform.files.exists(folder.root / "flashdance.db-wal"))
            assertTrue(isLeftOut(folder.root))

            val backup = files.backUp(Backup.Reason.ASKED_FOR).value()
            assertEquals(folder.root, backup.path.parent?.parent)
            close()
            files.restore(backup).value().close()
            open()
            assertTrue(isLeftOut(folder.root))
            // Every start says it again.
            assertTrue(folder.setInPhoneBackups(false))
            assertTrue(isLeftOut(folder.root))
        }

    @Test
    fun itCanBeTurnedAround() =
        storageTest {
            assertTrue(folder.setInPhoneBackups(false))
            assertTrue(folder.setInPhoneBackups(true))
            assertFalse(isLeftOut(folder.root))
        }
}
