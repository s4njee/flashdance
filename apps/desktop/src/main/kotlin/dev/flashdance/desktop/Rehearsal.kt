package dev.flashdance.desktop

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.ImageComposeScene
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.desktop
import dev.flashdance.ui.app.Asked
import dev.flashdance.ui.app.FlashdanceApp
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.FlashdancePlatform
import dev.flashdance.ui.theme.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath
import kotlin.io.path.createTempDirectory
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.milliseconds

/**
 * Flashdance without a window, on a collection that is thrown away, and to its end by itself. The build runs
 * it once in the finished package, while Java writes down which classes a start needs: see PERFORMANCE.md.
 */
internal object Rehearsal {
    val isAsked: Boolean get() = System.getProperty("flashdance.rehearsal") != null

    fun run(): Nothing {
        val folder = createTempDirectory("flashdance-rehearsal").toFile()
        try {
            runBlocking { withContext(Dispatchers.Swing) { play(DataFolder(folder.toOkioPath())) } }
        } finally {
            folder.deleteRecursively()
        }
        exitProcess(0)
    }

    private suspend fun play(folder: DataFolder) {
        val platform =
            FlashdancePlatform(
                density = Density.POINTER,
                usesCommandKey = Desktop.isMac,
                zooms = true,
                reducedMotion = false,
                version = "",
            )
        val files = CollectionFiles(DataPlatform.desktop(), folder)
        val graph = FlashdanceGraph(files = files, device = DeviceSettings(folder), platform = platform)
        val scene = ImageComposeScene(WIDTH, HEIGHT) { FlashdanceApp(graph, WindowInsets()) }
        try {
            for (part in listOf(null, Asked.BROWSE, Asked.STATISTICS, Asked.ADD, Asked.DECKS)) {
                part?.let(graph::ask)
                repeat(FRAMES) { frame ->
                    scene.render(System.nanoTime()).close()
                    delay(if (part == null && frame < FRAMES / 2) SLOW else FAST)
                }
            }
        } finally {
            scene.close()
        }
    }

    private const val WIDTH = 1_224
    private const val HEIGHT = 765
    private const val FRAMES = 12
    private val SLOW = 200.milliseconds
    private val FAST = 30.milliseconds
}
