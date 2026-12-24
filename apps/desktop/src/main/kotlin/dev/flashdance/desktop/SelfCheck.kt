package dev.flashdance.desktop

import dev.flashdance.data.Outcome
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.Opening
import javazoom.jl.decoder.Decoder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Window
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * For `packaging/check.py`, which tries a finished package: Flashdance starts as ever, writes to a file how that
 * went, and is closed as a person would close it.
 */
internal class SelfCheck private constructor(
    private val report: File,
) {
    suspend fun run(
        graph: FlashdanceGraph,
        window: Window,
        quit: () -> Unit,
    ) {
        val opening = withTimeoutOrNull(LONGEST) { graph.opening.first { it !is Opening.Underway } }
        // Long enough to draw the collection, and for the day's backup.
        delay(LOOK)
        report.writeText(
            listOf(
                "collection" to collection(opening),
                "version" to graph.platform.version,
                "system" to "${System.getProperty("os.name")} ${System.getProperty("os.arch")}",
                "window" to "${window.isShowing} ${window.width}x${window.height}",
                "jlayer" to
                    File(
                        Decoder::class.java.protectionDomain.codeSource.location
                            .toURI(),
                    ).name,
            ).joinToString("") { (name, value) -> "$name=$value\n" },
        )
        graph.close(quit)
    }

    private suspend fun collection(opening: Opening?): String =
        when (opening) {
            is Opening.Ready ->
                when (val id = opening.model.collection.id()) {
                    is Outcome.Success -> id.value
                    else -> "unreadable"
                }
            is Opening.Failed -> "failed ${opening.problem}"
            else -> "never opened"
        }

    companion object {
        private val LONGEST = 1.minutes
        private val LOOK = 5.seconds

        /** Null unless it was asked for. */
        fun asked(): SelfCheck? = System.getProperty("flashdance.check")?.let { SelfCheck(File(it)) }
    }
}
