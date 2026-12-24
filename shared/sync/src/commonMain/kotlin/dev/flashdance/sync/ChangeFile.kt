package dev.flashdance.sync

import dev.flashdance.core.Change
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.GzipSink
import okio.GzipSource
import okio.Sink
import okio.Source
import okio.buffer
import okio.use

/** The file cannot be read: it was cut short, or is none of Flashdance's. */
class DamagedFile internal constructor(
    cause: Throwable? = null,
) : Exception("A file of changes cannot be read", cause)

/** A newer Flashdance wrote it, and this one might not understand all it says. */
class NewerFormat internal constructor() : Exception("Written by a newer version")

@Serializable
private class Header(
    /** The name of the app when the format was made. Every version has to find it. */
    @SerialName("recto") val format: Int,
)

internal val json =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

/**
 * Stamped changes in a file: a line that says the format, then one for each change, compressed. What sync
 * stores is made of these, and so is an exported collection.
 */
object ChangeFile {
    /**
     * Raise it for anything an older Flashdance must not overlook. Older ones then stop and ask for an
     * update. 2 has the pictures and sounds of notes, which a Flashdance that knows only 1 would drop from
     * any it changes.
     */
    const val FORMAT = 2

    /** How many changes are read and handed on together. */
    private const val TOGETHER = 1_000

    internal suspend fun write(fill: suspend (add: (List<Change>) -> Unit) -> Unit): ByteArray =
        Buffer().also { write(it, fill) }.readByteArray()

    /** Closes [to] when it is done. */
    suspend fun write(
        to: Sink,
        fill: suspend (add: (List<Change>) -> Unit) -> Unit,
    ) {
        val lines: BufferedSink = GzipSink(to).buffer()
        lines.use {
            it.writeUtf8(json.encodeToString(Header(FORMAT))).writeByte('\n'.code)
            fill { changes ->
                changes.forEach { change ->
                    it.writeUtf8(json.encodeToString(change.line())).writeByte('\n'.code)
                }
            }
        }
    }

    internal suspend fun of(changes: List<Change>): ByteArray = write { it(changes) }

    internal suspend fun read(
        content: ByteArray,
        each: suspend (List<Change>) -> Unit,
    ) = read(Buffer().write(content), each)

    /**
     * Closes [from] when it is done.
     *
     * @throws DamagedFile when it cannot be read to its end; [each] may have been given a part by then.
     * @throws NewerFormat before anything is read.
     */
    suspend fun read(
        from: Source,
        each: suspend (List<Change>) -> Unit,
    ) {
        val lines: BufferedSource = GzipSource(from).buffer()
        lines.use {
            val header = reading { json.decodeFromString<Header>(it.readUtf8Line() ?: throw DamagedFile()) }
            if (header.format > FORMAT) throw NewerFormat()
            while (true) {
                val some =
                    reading {
                        generateSequence { it.readUtf8Line() }
                            .take(TOGETHER)
                            .map { line -> json.decodeFromString<Line>(line).change() ?: throw DamagedFile() }
                            .toList()
                    }
                if (some.isEmpty()) return
                each(some)
            }
        }
    }

    internal suspend fun read(content: ByteArray): List<Change> = buildList { read(content) { addAll(it) } }

    /** What goes wrong here is the file's fault; what goes wrong with the changes is not. */
    private inline fun <T> reading(block: () -> T): T =
        try {
            block()
        } catch (e: DamagedFile) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            throw DamagedFile(e)
        }
}
