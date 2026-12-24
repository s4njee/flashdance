package dev.flashdance.spike.lists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.flashdance.core.CardStatus
import dev.flashdance.core.Clock
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.BrowseResult
import dev.flashdance.data.CardDetails
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.desktop
import dev.flashdance.data.getOrNull
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath

private const val PAGE = 100

/** Holds the pages around what is on screen, and forgets those far away. */
private class Pages(
    private val result: BrowseResult,
) {
    val loaded = mutableStateMapOf<Int, List<CardDetails>>()

    suspend fun show(pages: IntRange) {
        pages.filter { it !in loaded }.forEach {
            loaded[it] =
                checkNotNull(result.page(it * PAGE, PAGE).getOrNull())
        }
        loaded.keys.filter { it !in pages.first - 5..pages.last + 5 }.forEach(loaded::remove)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Table(
    pages: Pages,
    count: Int,
    state: LazyListState,
) {
    val style = remember { TextStyle(color = Color.White) }
    // One loader for the visible range; a new range cancels the old one. One per row asks for each page
    // dozens of times and drowns in a fling.
    LaunchedEffect(state) {
        snapshotFlow {
            val shown = state.layoutInfo.visibleItemsInfo
            (shown.firstOrNull()?.index ?: 0) / PAGE..(shown.lastOrNull()?.index ?: 0) / PAGE
        }.collectLatest(pages::show)
    }
    LazyColumn(state = state) {
        stickyHeader {
            Row(
                Modifier.fillMaxWidth().height(24.dp).background(Color.Black),
            ) { BasicText("Front", style = style) }
        }
        items(count) { index ->
            val row = pages.loaded[index / PAGE]?.getOrNull(index % PAGE)
            Row(Modifier.fillMaxWidth().height(24.dp)) {
                BasicText(
                    row?.label ?: "",
                    Modifier.weight(2f),
                    style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    row?.note?.back ?: "",
                    Modifier.weight(1f),
                    style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(row?.let { Wording.due(it.card, today) } ?: "", Modifier.weight(1f), style)
            }
        }
    }
}

private val today = StudySettings().days.moment(Clock.System).day

/** Draws a table of every review card off-screen while it scrolls, and times each frame. Takes a folder. */
fun main(args: Array<String>) {
    val files = CollectionFiles(DataPlatform.desktop(), DataFolder(args[0].toPath(normalize = true)))
    val collection = runBlocking { checkNotNull(files.open().getOrNull()) }
    val result =
        runBlocking { checkNotNull(collection.browse(BrowseQuery(status = CardStatus.REVIEW)).getOrNull()) }
    val count = result.size
    val state = LazyListState()
    val scene =
        ImageComposeScene(1200, 900, Density(1f)) { Table(remember { Pages(result) }, count, state) }
    var frame = 0L

    fun run(
        what: String,
        frames: Int,
        move: suspend (Int) -> Unit,
    ) {
        val times =
            List(frames) {
                runBlocking { move(it) }
                val start = System.nanoTime()
                scene.render(frame++ * 16_666_667L).close()
                (System.nanoTime() - start) / 1e6
            }.sorted()
        println(
            "%-32s median %5.1f  99th %5.1f  worst %5.1f ms a frame".format(
                what,
                times[frames / 2],
                times[
                    frames *
                        99 /
                        100,
                ],
                times.last(),
            ),
        )
    }
    println("$count rows")
    // Scrolling waits for a first layout.
    scene.render(0).close()
    run("warm-up", 100) { state.scrollToItem(it) }
    run("steady scroll, 3 rows a frame", 300) { state.scrollToItem(300 + it * 3) }
    run("fling, 60 rows a frame", 300) { state.scrollToItem(3_000 + it * 60) }
    run("jumps anywhere", 100) { state.scrollToItem((it * 7_919L * 13 % count).toInt()) }
    System.gc()
    val used = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } / 1_048_576
    println("$used MB of Java heap in use at the end")
    scene.close()
    runBlocking { collection.close() }
}
