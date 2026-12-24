package dev.flashdance.data

import androidx.room3.Room
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIDevice

fun DataPlatform.Companion.ios() =
    DataPlatform(
        FileSystem.SYSTEM,
        { Room.databaseBuilder<FlashdanceDatabase>(it.toString()) },
        machine = UIDevice.currentDevice.identifierForVendor?.UUIDString,
        // Its path is new after each update.
        countsFolder = false,
    )

/**
 * Whether an iCloud or computer backup of the phone holds the collection and its backups. Settings says that
 * the cards go to nobody but the sync server, and iCloud is Apple's. To let them in, turn this around: it is
 * written at every start, so that holds for installs that have been left out until then as well.
 */
private const val IN_PHONE_BACKUPS = false

/** Application Support, which does not show in Files. */
@OptIn(ExperimentalForeignApi::class)
fun DataFolder.Companion.ios(): DataFolder {
    val support =
        NSFileManager.defaultManager.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
    val folder = DataFolder(checkNotNull(support?.path).toPath() / "Flashdance")
    folder.setInPhoneBackups(IN_PHONE_BACKUPS)
    return folder
}

/**
 * Marks the folder and not the files in it. Those are left out with it, whichever they are: a restore puts
 * another file in the collection's place, and SQLite makes its side files anew. False when it did not work.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun DataFolder.setInPhoneBackups(isIn: Boolean): Boolean {
    FileSystem.SYSTEM.createDirectories(root)
    return NSURL
        .fileURLWithPath(root.toString(), isDirectory = true)
        .setResourceValue(!isIn, forKey = NSURLIsExcludedFromBackupKey, error = null)
}
