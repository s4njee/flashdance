package dev.flashdance.io

import dev.flashdance.core.Clock
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.problemOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path

/** What a file is, going by what is in it: names and types often say something else. */
enum class FileKind { ARCHIVE, ANKI, TABLE }

/** What Flashdance can import, and the files of it that are on their way in or out. */
class Intake(
    private val collections: CollectionFiles,
    clock: Clock = Clock.System,
) {
    private val files get() = collections.files

    /** For copies of files while they are read or written. [clear] empties it. */
    val scratch: Path = collections.folder.root / "scratch"

    val archive = Archive(files, collections.media)
    val anki = AnkiImport(files, scratch / "anki", collections.media, clock)

    /** To be called at the start, for what a Flashdance that was ended has left. */
    suspend fun clear() =
        withContext(Dispatchers.Default) {
            try {
                files.deleteRecursively(scratch)
            } catch (_: okio.IOException) {
                // It is only in the way, and there is another start.
            }
        }

    /** Null when it is none of them. */
    suspend fun kind(file: Path): FileKind? =
        withContext(Dispatchers.Default) {
            try {
                val start =
                    files.read(
                        file,
                    ) { ByteArray(LOOKED_AT).let { it.copyOf(maxOf(0, readUpTo(it))) } }
                kindOf(start)
            } catch (_: okio.IOException) {
                null
            }
        }

    suspend fun table(file: Path): ImportOutcome<Table> =
        withContext(Dispatchers.Default) {
            try {
                if ((files.metadata(file).size ?: 0) > LARGEST_TABLE) {
                    ImportOutcome.TooLarge
                } else {
                    val table = Table.parse(files.read(file) { readByteArray() })
                    if (table.rows.isEmpty()) ImportOutcome.Unreadable else ImportOutcome.Done(table)
                }
            } catch (e: okio.IOException) {
                ImportOutcome.Failed(problemOf(e))
            }
        }

    companion object {
        private const val LOOKED_AT = 4_096
        private const val NAME_AT = 30
        private const val LARGEST_TABLE = 32L * 1024 * 1024
        private val GZIP = listOf(0x1f, 0x8b)
        private val ZIP = listOf('P'.code, 'K'.code)
        private val WIDE = listOf(listOf(0xff, 0xfe), listOf(0xfe, 0xff))

        private fun okio.BufferedSource.readUpTo(to: ByteArray): Int {
            var read = 0
            while (read < to.size) {
                val more = read(to, read, to.size - read)
                if (more < 0) break
                read += more
            }
            return read
        }

        /** An archive has its rows as the first file, whose name begins at the thirtieth byte. */
        private fun isArchive(start: ByteArray): Boolean {
            val name = Archive.ROWS.encodeToByteArray()
            return start.size >= NAME_AT + name.size && name.indices.all { start[NAME_AT + it] == name[it] }
        }

        internal fun kindOf(start: ByteArray): FileKind? {
            val mark = start.take(2).map { it.toInt() and 0xff }
            return when {
                mark == GZIP -> FileKind.ARCHIVE
                mark == ZIP -> if (isArchive(start)) FileKind.ARCHIVE else FileKind.ANKI
                start.isEmpty() -> null
                // No text has these, but for one that says it is written with two bytes a letter.
                mark !in WIDE && 0.toByte() in start -> null
                else -> FileKind.TABLE
            }
        }
    }
}
