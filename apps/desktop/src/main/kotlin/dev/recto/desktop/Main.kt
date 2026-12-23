package dev.recto.desktop

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import dev.recto.data.CollectionFiles
import dev.recto.data.DataFolder
import dev.recto.data.DataPlatform
import dev.recto.data.DeviceSettings
import dev.recto.data.WindowPlace
import dev.recto.data.desktop
import dev.recto.sync.DesktopSecrets
import dev.recto.sync.Syncing
import dev.recto.ui.app.RectoApp
import dev.recto.ui.app.RectoGraph
import dev.recto.ui.app.RectoPlatform
import dev.recto.ui.app.Syncs
import dev.recto.ui.theme.Density
import dev.recto.ui.theme.RectoColors
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.io.File
import kotlin.time.Duration.Companion.minutes
import androidx.compose.ui.unit.Density as ScreenDensity

/** [arguments] are files to import, as a file manager gives them. */
fun main(arguments: Array<String>) {
    val folder = DataFolder.desktop()
    val calls = MutableSharedFlow<String>(extraBufferCapacity = CALLS)
    // Another copy may have been started in another folder.
    val file = arguments.firstOrNull()?.let { File(it).absolutePath }.orEmpty()
    val onlyCopy = OnlyCopy.claim(folder.root.toFile(), file) { calls.tryEmit(it) } ?: return
    if (Desktop.isMac) {
        System.setProperty("apple.laf.useScreenMenuBar", "true")
        System.setProperty("apple.awt.application.name", "Recto")
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua")
    }
    PlasmaWindows.follow()
    onlyCopy.use { run(folder, calls, file) }
}

/** While the window is open. */
private val SYNC_EVERY = 5.minutes

/** So many files can be opened with Recto at once. */
private const val CALLS = 16

private fun run(
    folder: DataFolder,
    calls: MutableSharedFlow<String>,
    opened: String,
) {
    val device = DeviceSettings(folder)
    // The window has to know its place before it opens.
    val start = runBlocking { device.window.first() }
    var place: WindowPlace? = start
    application(exitProcessOnExit = false) {
        // By now Compose has chosen how Java draws, which this changes.
        val enlarged = remember { Desktop.enlargement() }
        remember { if (!Desktop.isMac) styleMenus(enlarged) }
        val files = remember { DesktopFiles() }
        val graph =
            remember {
                RectoGraph(
                    files = CollectionFiles(DataPlatform.desktop(), folder),
                    device = device,
                    platform =
                        RectoPlatform(
                            density = Density.POINTER,
                            usesCommandKey = Desktop.isMac,
                            zooms = true,
                            reducedMotion = Desktop.reducesMotion(),
                            version = System.getProperty("recto.version").orEmpty(),
                            syncs =
                                Syncs(
                                    DesktopSecrets((folder.root / "sync-password").toFile()),
                                    deviceName = Desktop.computerName(),
                                    system = Desktop.name,
                                    timing = Syncing.Timing(every = SYNC_EVERY),
                                ),
                            files = files,
                            sounds = DesktopSounds(),
                            debug = Desktop.isDebug,
                        ),
                )
            }
        val state = remember { windowState(start, enlarged) }
        Window(onCloseRequest = { graph.close(::exitApplication) }, title = "Recto", state = state) {
            LaunchedEffect(window) {
                window.minimumSize = smallest(enlarged)
                window.iconImages = Desktop.icons()
                // Shows for a moment where the window grows faster than it is drawn.
                window.background = Color(RectoColors().bgCanvas.toArgb())
            }
            LaunchedEffect(state) { state.keepSizeWhileOpening() }
            LaunchedEffect(state) { snapshotFlow { state.place(place) }.collect { place = it } }
            LaunchedEffect(window) {
                files.owner = window
                files.onChosen = graph::receive
                if (opened.isNotEmpty()) files.receive(File(opened))
            }
            LaunchedEffect(window) {
                calls.collect { file ->
                    // The system may only mark the window as wanting attention.
                    state.isMinimized = false
                    window.toFront()
                    window.requestFocus()
                    if (file.isNotEmpty()) files.receive(File(file))
                }
            }
            RectoMenu(graph) { graph.close(::exitApplication) }
            val usual = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides ScreenDensity(usual.density * enlarged, usual.fontScale),
            ) { RectoApp(graph, WindowInsets()) }
        }
    }
    runBlocking { place?.let { device.setWindow(it) } }
}
