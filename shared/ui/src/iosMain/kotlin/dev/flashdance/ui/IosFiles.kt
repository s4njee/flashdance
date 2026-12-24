package dev.flashdance.ui

import dev.flashdance.ui.app.FileWindows
import dev.flashdance.ui.app.IncomingFile
import dev.flashdance.ui.app.Saving
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/** The document picker, which shows what is in Files. */
internal class IosFiles(
    private val onChosen: (IncomingFile) -> Unit,
) : FileWindows {
    /** The picker holds on to it only weakly. */
    private var answers: Answers? = null

    private class Answers(
        private val onDone: (NSURL?) -> Unit,
    ) : NSObject(),
        UIDocumentPickerDelegateProtocol {
        override fun documentPicker(
            controller: UIDocumentPickerViewController,
            didPickDocumentsAtURLs: List<*>,
        ) = onDone(didPickDocumentsAtURLs.firstOrNull() as? NSURL)

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = onDone(null)
    }

    private fun show(
        picker: UIDocumentPickerViewController,
        onDone: (NSURL?) -> Unit,
    ): Boolean {
        val top = top() ?: return false
        answers =
            Answers {
                answers = null
                onDone(it)
            }
        picker.delegate = answers
        top.presentViewController(picker, animated = true, completion = null)
        return true
    }

    private fun top(): UIViewController? {
        val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        val scene =
            scenes.find { it.activationState == UISceneActivationStateForegroundActive }
                ?: scenes.firstOrNull()
        var top =
            scene
                ?.windows
                ?.filterIsInstance<UIWindow>()
                ?.find { it.isKeyWindow() }
                ?.rootViewController
        while (true) top = top?.presentedViewController ?: return top
    }

    /** Any file: the system knows neither Anki's nor Flashdance's. It hands over a copy. */
    override fun choose() =
        show(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)) {
            it?.let(::receive)
        }

    fun receive(url: NSURL) {
        val copy = url.path?.toPath() ?: return
        onChosen(
            IncomingFile(copy.name) { to ->
                withContext(Dispatchers.IO) {
                    // The system's copy goes either way. Where it puts some of them, phone backups look.
                    try {
                        FileSystem.SYSTEM.copy(copy, to)
                    } finally {
                        FileSystem.SYSTEM.delete(copy)
                    }
                }
            },
        )
    }

    override suspend fun save(
        file: Path,
        type: String,
    ): Saving {
        val answer = CompletableDeferred<NSURL?>()
        val url = NSURL.fileURLWithPath(file.toString())
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        if (!show(picker, answer::complete)) return Saving.FAILED
        return if (answer.await() == null) Saving.CANCELLED else Saving.DONE
    }
}
