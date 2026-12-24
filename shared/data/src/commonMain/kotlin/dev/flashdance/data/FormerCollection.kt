package dev.flashdance.data

import okio.FileSystem
import okio.HashingSink
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use

/**
 * The collection from when this app was called Recto. Only desktops can have one: on a phone, an app with
 * another id cannot see the files of the first.
 */
class FormerCollection(
    val folder: DataFolder,
    /** Keeps Recto from starting until it is closed. Null when Recto is open. */
    internal val hold: () -> AutoCloseable?,
    /** Copies what is not in the folder. It may happen more than once. */
    internal val alsoCopy: suspend () -> Unit = {},
) {
    internal val collection = folder.root / "recto.db"

    /** A backup that Recto was putting in the collection's place when it ended. */
    internal val incoming = folder.root / "recto.db.incoming"

    internal fun exists(files: FileSystem) = files.exists(collection) || files.exists(incoming)

    /**
     * Copies the device's settings to a folder that has neither these nor a collection. To be called before
     * anything reads the settings there.
     */
    fun copySettings(
        files: FileSystem,
        to: DataFolder,
    ) {
        val isNeeded = files.exists(folder.deviceSettings) && !files.exists(to.deviceSettings)
        if (!isNeeded || files.exists(to.collection)) return
        CheckedCopies(files, to.root).file(folder.deviceSettings, to.deviceSettings)
    }
}

internal class FormerIsOpen : Exception("Recto is using its collection")

/** Copies files so that one has its name only when it is whole, compared and on the disk. */
internal class CheckedCopies(
    private val files: FileSystem,
    /** Where they are until then, on the same disk. */
    private val workshop: Path,
) {
    /** Leaves alone what is at [to] already. */
    fun file(
        from: Path,
        to: Path,
    ) {
        if (files.exists(to)) return
        files.createDirectories(workshop)
        files.createDirectories(to.parent!!)
        val unfinished = workshop / "copying.tmp"
        val sent = HashingSource.sha256(files.source(from))
        sent.use { files.sink(unfinished).buffer().use { out -> out.writeAll(it) } }
        files.openReadWrite(unfinished, mustExist = true).use { it.flush() }
        val arrived = HashingSink.sha256(blackholeSink())
        arrived.buffer().use { out -> files.source(unfinished).use { out.writeAll(it) } }
        if (sent.hash != arrived.hash) throw IOException("The copy of ${from.name} differs")
        files.atomicMove(unfinished, to)
    }

    /** Copies every file in [from], in folders like those there. */
    fun folder(
        from: Path,
        to: Path,
    ) {
        if (!files.exists(from)) return
        files
            .listRecursively(from)
            .filter { files.metadata(it).isRegularFile && !it.name.endsWith(".tmp") }
            .forEach { file(it, to.resolve(it.relativeTo(from))) }
    }
}
