package dev.recto.ui

import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import dev.recto.data.CollectionFiles
import dev.recto.data.DataFolder
import dev.recto.data.DataPlatform
import dev.recto.data.DeviceSettings
import dev.recto.data.ios
import dev.recto.sync.KeychainSecrets
import dev.recto.ui.app.IncomingFile
import dev.recto.ui.app.RectoApp
import dev.recto.ui.app.RectoGraph
import dev.recto.ui.app.RectoPlatform
import dev.recto.ui.app.Syncs
import dev.recto.ui.theme.Density
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi

private val files = IosFiles { receive(it) }

/** One for the process: iOS may make the view controller again. */
private val graph: RectoGraph by lazy {
    val folder = DataFolder.ios()
    RectoGraph(
        files = CollectionFiles(DataPlatform.ios(), folder),
        device = DeviceSettings(folder),
        platform =
            RectoPlatform(
                density = Density.TOUCH,
                usesCommandKey = true,
                reducedMotion = UIAccessibilityIsReduceMotionEnabled(),
                version = version,
                reminders = IosReminders { studyAll() },
                syncs =
                    Syncs(
                        KeychainSecrets(),
                        deviceName = UIDevice.currentDevice.name,
                        system = "iOS",
                        onLeave = ::finishSyncing,
                        freeNetwork = freeNetwork(),
                    ),
                files = files,
                sounds = IosSounds(),
                debug = @OptIn(ExperimentalNativeApi::class) Platform.isDebugBinary,
            ),
    )
}

private val version: String
    get() = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""

/**
 * Asks iOS for the time to send what is new after the app has left the screen, half a minute at most. What
 * does not get there in time goes when iOS allows it, or else when Recto is next opened.
 */
private fun finishSyncing() {
    val app = UIApplication.sharedApplication
    var task = UIBackgroundTaskInvalid

    fun end() {
        app.endBackgroundTask(task)
        task = UIBackgroundTaskInvalid
    }
    task = app.beginBackgroundTaskWithName("sync") { end() }
    // Before anything is sent: iOS may close the app at the end of the half minute.
    refresh.plan()
    MainScope().launch {
        if (graph.syncInBackground()) refresh.cancel()
        end()
    }
}

private val refresh = IosRefresh { graph.syncInBackground() }

private fun studyAll(): Unit = graph.studyAll()

private fun receive(file: IncomingFile): Unit = graph.receive(file)

/**
 * To be called while the app starts: iOS hands over the reminder that was tapped to open it only to those
 * who listen by then.
 */
fun prepareRecto() {
    refresh.register()
    graph.start()
}

/** For a file opened with Recto from another app, which iOS has copied for it. */
fun openFile(url: NSURL) = files.receive(url)

/** What the Swift app shows: the whole interface in one view controller. */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(): UIViewController =
    ComposeUIViewController(
        // The interface makes room for the keyboard itself.
        configure = { onFocusBehavior = OnFocusBehavior.DoNothing },
    ) { RectoApp(graph) }
