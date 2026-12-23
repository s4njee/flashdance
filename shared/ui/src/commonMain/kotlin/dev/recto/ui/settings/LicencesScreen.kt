package dev.recto.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import dev.recto.ui.app.Around
import dev.recto.ui.app.PageBar
import dev.recto.ui.app.pagePadding
import dev.recto.ui.kit.Heading
import dev.recto.ui.kit.Label
import dev.recto.ui.res.Res
import dev.recto.ui.res.licences
import dev.recto.ui.theme.Metrics
import dev.recto.ui.theme.RectoTheme
import dev.recto.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** One licence, what is under it, and its words. */
internal class Notices(
    val licence: String,
    /** The name of each part, and what else is to be said about it. */
    val parts: List<Pair<String, String>>,
    val paragraphs: List<String>,
)

private const val FOLDER = "files/notices"
private const val NO_TEXT = "-"

/** Shorter lines end where they were meant to end; longer ones were only broken to fit a page. */
private const val FULL_LINE = 50

internal fun paragraphs(text: String): List<String> =
    text
        .lines()
        .joinToString("\n") { it.trim() }
        .split(Regex("\n{2,}"))
        .filter { it.isNotBlank() }
        .map { block ->
            block.trim().lines().reduce { sofar, line ->
                val broken = sofar.substringAfterLast('\n').length >= FULL_LINE
                sofar + (if (broken && !line.startsWith("Copyright")) " " else "\n") + line
            }
        }

internal suspend fun readNotices(): List<Notices> {
    suspend fun read(name: String) = Res.readBytes("$FOLDER/$name.txt").decodeToString()
    val lines = read("index").lines().filter { it.isNotBlank() && !it.startsWith("#") }
    val starts = lines.indices.filter { !lines[it].startsWith(" ") }
    return starts.zip(starts.drop(1) + lines.size).map { (from, to) ->
        val (file, licence) = lines[from].split(" | ")
        Notices(
            licence,
            lines.subList(from + 1, to).map { line -> line.trim().split(" | ").let { it[0] to it[1] } },
            if (file == NO_TEXT) emptyList() else paragraphs(read(file)),
        )
    }
}

/** What Recto is made with, and on what terms. */
@Composable
internal fun LicencesScreen(around: Around) {
    val title = stringResource(Res.string.licences)
    val lines by produceState(emptyList<Line>()) { value = readNotices().flatMap { it.lines() } }
    val width = Modifier.widthIn(max = Metrics.settings)
    Column(Modifier.fillMaxSize()) {
        PageBar(title, around.onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = pagePadding(isUnderTitle = true),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            items(lines.size, key = { it }) { Line(lines[it], width) }
        }
    }
}

/** One thing in the list, which is far too long to lay out at once. */
private sealed interface Line {
    class Licence(
        val name: String,
    ) : Line

    class Part(
        val name: String,
        val about: String,
    ) : Line

    class Paragraph(
        val text: String,
    ) : Line
}

private fun Notices.lines(): List<Line> =
    listOf(Line.Licence(licence)) +
        parts.map { (name, about) -> Line.Part(name, about) } +
        paragraphs.map { Line.Paragraph(it) }

@Composable
private fun Line(
    line: Line,
    modifier: Modifier,
) = when (line) {
    is Line.Licence -> Heading(line.name, modifier.padding(top = Space.l), RectoTheme.metrics.row, lines = 2)
    is Line.Part ->
        Column(modifier) {
            Label(line.name, color = RectoTheme.colors.textPrimary, lines = Int.MAX_VALUE)
            Label(line.about, lines = Int.MAX_VALUE)
        }
    is Line.Paragraph ->
        Label(
            line.text,
            modifier,
            RectoTheme.metrics.help,
            RectoTheme.colors.textFaint,
            lines = Int.MAX_VALUE,
        )
}
