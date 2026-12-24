package dev.flashdance.android

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import dev.flashdance.ui.app.FileWindows
import dev.flashdance.ui.app.IncomingFile
import dev.flashdance.ui.app.Saving
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.sink
import okio.source
import okio.use
import java.io.FileNotFoundException

/**
 * Files on Android belong to other apps, which hand over one at a time when the person picks it. The
 * activity shows their windows, and may be another one by the time the answer comes.
 */
class AndroidFiles(
    private val resolver: ContentResolver,
    private val onChosen: (IncomingFile) -> Unit,
) : FileWindows {
    /** Shows a window of the system: to save, or else to open. */
    var shower: ((Intent, Boolean) -> Unit)? = null

    private var waiting: CompletableDeferred<Uri?>? = null

    private fun show(
        intent: Intent,
        isToSave: Boolean,
    ): Boolean {
        val shower = shower ?: return false
        return try {
            shower(intent.addCategory(Intent.CATEGORY_OPENABLE), isToSave)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Any file: the types the system goes by know neither Anki's nor Flashdance's. */
    override fun choose() = show(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), isToSave = false)

    fun chosen(answer: Intent?) {
        answer?.data?.let { receive(it) }
    }

    fun receive(uri: Uri) =
        onChosen(
            IncomingFile(nameOf(uri)) { to ->
                withContext(Dispatchers.IO) {
                    reaching {
                        val from = resolver.openInputStream(uri) ?: throw FileNotFoundException()
                        from.source().use { source ->
                            FileSystem.SYSTEM
                                .sink(to)
                                .buffer()
                                .use { it.writeAll(source) }
                        }
                    }
                }
            },
        )

    private fun nameOf(uri: Uri): String {
        val told =
            try {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            } catch (_: RuntimeException) {
                // Another app answers, and may do so with any exception.
                null
            }
        return told ?: uri.lastPathSegment?.substringAfterLast('/') ?: ""
    }

    /** What the other app does wrong is trouble with a file, and nothing else. */
    private inline fun <T> reaching(block: () -> T): T =
        try {
            block()
        } catch (e: SecurityException) {
            throw IOException(e)
        } catch (e: IllegalStateException) {
            throw IOException(e)
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }

    override suspend fun save(
        file: Path,
        type: String,
    ): Saving {
        val answer = CompletableDeferred<Uri?>()
        waiting = answer
        val intent =
            Intent(
                Intent.ACTION_CREATE_DOCUMENT,
            ).setType(type).putExtra(Intent.EXTRA_TITLE, file.name)
        if (!show(intent, isToSave = true)) return Saving.FAILED
        val place = answer.await() ?: return Saving.CANCELLED
        return withContext(Dispatchers.IO) {
            try {
                reaching {
                    val to = resolver.openOutputStream(place, "wt") ?: throw FileNotFoundException()
                    to.sink().buffer().use { sink ->
                        FileSystem.SYSTEM.source(file).use { sink.writeAll(it) }
                    }
                }
                Saving.DONE
            } catch (_: IOException) {
                remove(place)
                Saving.FAILED
            }
        }
    }

    fun placed(answer: Intent?) {
        val place = answer?.data
        val waiting = waiting
        this.waiting = null
        if (waiting != null) {
            waiting.complete(place)
        } else if (place != null) {
            // The app was ended meanwhile, and the export with it: only an empty file is there.
            remove(place)
        }
    }

    private fun remove(document: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, document)
        } catch (_: FileNotFoundException) {
            // Gone already.
        } catch (_: RuntimeException) {
            // Not every app lets go of what it keeps.
        }
    }
}
