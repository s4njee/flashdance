package dev.flashdance.desktop

import dev.flashdance.ui.app.FileWindows
import dev.flashdance.ui.app.IncomingFile
import dev.flashdance.ui.app.Saving
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toOkioPath
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.SwingUtilities

/** The desktop's own file dialogs. */
class DesktopFiles : FileWindows {
    var onChosen: (IncomingFile) -> Unit = {}

    /** The window they belong to. */
    var owner: Frame? = null

    override fun choose(): Boolean {
        // The dialog holds up whoever opens it, so whatever was pressed is let go first.
        SwingUtilities.invokeLater { ask("Import", FileDialog.LOAD)?.let(::receive) }
        return true
    }

    fun receive(file: File) =
        onChosen(
            IncomingFile(file.name) { to ->
                withContext(Dispatchers.IO) { FileSystem.SYSTEM.copy(file.toOkioPath(), to) }
            },
        )

    private fun ask(
        title: String,
        mode: Int,
        name: String? = null,
    ): File? {
        val dialog = FileDialog(owner, title, mode)
        dialog.file = name
        // Returns when the person is done with it; the window goes on being drawn.
        dialog.isVisible = true
        val chosen = dialog.files.firstOrNull()
        dialog.dispose()
        return chosen
    }

    override suspend fun save(
        file: Path,
        type: String,
    ): Saving {
        val place =
            ask("Export", FileDialog.SAVE, file.name)?.let { withEnding(it, file.name).toOkioPath() }
                ?: return Saving.CANCELLED
        return withContext(Dispatchers.IO) {
            // What is there under this name is replaced only by the whole file.
            val unfinished = place.parent!! / "${place.name}.part"
            try {
                FileSystem.SYSTEM.copy(file, unfinished)
                FileSystem.SYSTEM.atomicMove(unfinished, place)
                Saving.DONE
            } catch (_: IOException) {
                FileSystem.SYSTEM.delete(unfinished, mustExist = false)
                Saving.FAILED
            }
        }
    }
}

/**
 * [chosen] with the ending of [offered] where the person left that out: without it no system knows what the
 * file is. The dialog asked about replacing [chosen] only, so another file is never taken instead.
 */
internal fun withEnding(
    chosen: File,
    offered: String,
): File {
    val ending = File(offered).extension
    if (ending.isEmpty() || chosen.extension.equals(ending, ignoreCase = true)) return chosen
    return generateSequence(1) { it + 1 }
        .map { n -> File(chosen.parentFile, chosen.name + (if (n == 1) "" else " $n") + ".$ending") }
        .first { !it.exists() }
}
