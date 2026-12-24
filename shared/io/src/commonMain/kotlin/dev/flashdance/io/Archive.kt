package dev.flashdance.io

import dev.flashdance.core.Change
import dev.flashdance.core.DeckId
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.NoteId
import dev.flashdance.core.SyncStore
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.MediaStore
import dev.flashdance.data.Outcome
import dev.flashdance.data.problemOf
import dev.flashdance.sync.ChangeFile
import dev.flashdance.sync.DamagedFile
import dev.flashdance.sync.NewerFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.openZip
import okio.use
import kotlin.random.Random

/** What an archive holds, apart from what was deleted before it was made. */
data class Contents(
    val decks: Int = 0,
    val cards: Int = 0,
    val reviews: Int = 0,
    /** Pictures and sounds that came with it. */
    val media: Int = 0,
    val mediaBytes: Long = 0,
) {
    internal fun with(changes: List<Change>) =
        copy(
            decks = decks + changes.count { it is Change.OfDeck && !it.deck.deleted },
            cards = cards + changes.sumOf { if (it is Change.OfNote) cardsOf(it) else 0 },
            reviews = reviews + changes.count { it is Change.OfReview && it.review.counts },
        )
}

private fun cardsOf(change: Change.OfNote): Int =
    if (change.note.deleted) {
        0
    } else {
        change.note.content.places
            .count()
    }

/**
 * A whole collection in one file: decks, notes, cards, the review log and the settings, in the format sync
 * stores (`ChangeFile`). Rows keep their ids and stamps. So in an empty collection an import restores
 * exactly what was exported, and in any other the later version of each row stays: what was deleted here
 * after the export stays deleted.
 *
 * When notes have pictures or sounds, the file is a zip: that file first, and then each of them under its id.
 */
class Archive(
    private val files: FileSystem,
    private val media: MediaStore,
) {
    /**
     * Writes [collection] to [file], which gets its name, or is replaced, only once it is whole. With [only]
     * these notes and what belongs to them, but no settings and nothing deleted. Without [withMedia] the
     * notes still name their pictures and sounds, for a device that has them or gets them by syncing.
     */
    suspend fun export(
        collection: FlashdanceCollection,
        file: Path,
        only: Set<NoteId>? = null,
        withMedia: Boolean = true,
    ): Outcome<Unit> =
        withContext(Dispatchers.Default) {
            val unfinished = file.parent!! / "${file.name}.${Random.nextInt(0, Int.MAX_VALUE)}.part"
            val together = file.parent!! / "${unfinished.name}.zip"
            try {
                collection.reading {
                    val part = only?.let { partOf(it) }
                    val used = LinkedHashMap<MediaId, Media>()
                    ChangeFile.write(files.sink(unfinished)) { add ->
                        everything { all ->
                            currentCoroutineContext().ensureActive()
                            val wanted = if (part == null) all else all.filter(part::has)
                            if (wanted.isNotEmpty()) add(wanted)
                            wanted.media().associateByTo(used) { it.id }
                        }
                    }
                    val there = if (withMedia) used.values.filter(media::has) else emptyList()
                    if (there.isEmpty()) {
                        files.atomicMove(unfinished, file)
                    } else {
                        zip(unfinished, there, together)
                        files.atomicMove(together, file)
                    }
                }
            } finally {
                files.delete(unfinished, mustExist = false)
                files.delete(together, mustExist = false)
            }
        }

    private suspend fun zip(
        rows: Path,
        used: List<Media>,
        to: Path,
    ) = files.sink(to).buffer().use { sink ->
        val zip = ZipWriter(sink)
        val crc = Crc()
        files.read(rows) {
            val some = ByteArray(PIECE)
            while (true) {
                val read = read(some)
                if (read < 0) break
                crc.add(some, read)
            }
        }
        files.source(rows).use { zip.add(ROWS, files.metadata(rows).size!!, crc.value, it) }
        used.forEach {
            currentCoroutineContext().ensureActive()
            // One that turns out to be damaged is not in the archive, like one that is not here.
            media.read(it)?.let { content -> zip.add(FOLDER + it.id.value, content) }
        }
        zip.finish()
    }

    private fun List<Change>.media(): List<Media> =
        flatMap { if (it is Change.OfNote && !it.note.deleted) it.note.content.media else emptyList() }

    /** The files in an archive. Null when it is one without. */
    private fun opened(file: Path): FileSystem? {
        val isZip = files.read(file) { request(ZIP.size.toLong()) && rangeEquals(0, ZIP) }
        if (!isZip) return null
        if (directoryBytes(files, file) > LARGEST_LIST) throw BadPackage(BadPackage.Reason.TOO_LARGE)
        return files.openZip(file)
    }

    private fun rows(
        file: Path,
        zip: FileSystem?,
    ) = zip?.source("/$ROWS".toPath()) ?: files.source(file)

    /** Reads the rows to their end, and says what is in them and in the zip. */
    private suspend fun read(
        file: Path,
        zip: FileSystem?,
        each: (Media) -> Unit,
    ): Contents {
        var contents = Contents()
        val used = HashSet<MediaId>()
        ChangeFile.read(rows(file, zip)) { changes ->
            currentCoroutineContext().ensureActive()
            contents = contents.with(changes)
            if (zip != null) {
                changes.media().filter { used.add(it.id) && zip.exists(it.inZip) }.forEach {
                    contents =
                        contents.copy(
                            media = contents.media + 1,
                            mediaBytes = contents.mediaBytes + it.bytes,
                        )
                    each(it)
                }
            }
        }
        return contents
    }

    private val Media.inZip get() = "/$FOLDER${id.value}".toPath()

    /** Keeps the file if it is what its name says. Any other is as good as none. */
    private fun keep(
        found: Media,
        zip: FileSystem,
    ) {
        if (media.has(found) || found.bytes > MediaStore.LARGEST) return
        val content =
            try {
                zip.read(found.inZip) { if (request(found.bytes + 1L)) null else readByteArray() }
            } catch (_: okio.IOException) {
                null
            }
        content?.let { media.put(found.id, it) }
    }

    /** Those of [notes] that are still there, with their decks and the decks these are in. */
    private suspend fun SyncStore.partOf(notes: Set<NoteId>): Part {
        val parents = HashMap<DeckId, DeckId?>()
        val there = HashSet<NoteId>()
        val decks = HashSet<DeckId>()
        everything { all ->
            currentCoroutineContext().ensureActive()
            all.forEach {
                if (it is Change.OfDeck) parents[it.deck.id] = it.deck.parent
                if (it is Change.OfNote && it.note.id in notes && !it.note.deleted) {
                    there += it.note.id
                    decks += it.note.content.deck
                }
            }
        }
        decks.toList().forEach { deck ->
            var above = parents[deck]
            while (above != null && decks.add(above)) above = parents[above]
        }
        return Part(there, decks)
    }

    private class Part(
        val notes: Set<NoteId>,
        val decks: Set<DeckId>,
    ) {
        fun has(change: Change): Boolean =
            when (change) {
                is Change.OfDeck -> change.deck.id in decks
                is Change.OfNote -> change.note.id in notes
                is Change.OfFlags -> change.card.note in notes
                is Change.OfReview -> change.review.card.note in notes
                is Change.OfSetting -> false
            }
    }

    /** Reads [file] to its end, and changes nothing. */
    suspend fun look(file: Path): ImportOutcome<Contents> =
        withContext(Dispatchers.Default) {
            try {
                ImportOutcome.Done(read(file, opened(file)) {})
            } catch (_: DamagedFile) {
                ImportOutcome.Unreadable
            } catch (_: BadPackage) {
                ImportOutcome.Unreadable
            } catch (_: NewerFormat) {
                ImportOutcome.Newer
            } catch (_: okio.IOException) {
                ImportOutcome.Unreadable
            }
        }

    /**
     * Merges [file] into [collection], in one transaction. The file is read to its end first, so that a bad
     * one is known before anything is touched. A backup beforehand is the caller's to make.
     */
    suspend fun import(
        file: Path,
        collection: FlashdanceCollection,
    ): ImportOutcome<Contents> =
        withContext(Dispatchers.Default) {
            val found = look(file)
            if (found !is ImportOutcome.Done) return@withContext found
            val zip = opened(file)
            if (zip != null) {
                // Before the notes that use them. Without those they go again after a while.
                try {
                    read(file, zip) { keep(it, zip) }
                } catch (e: okio.IOException) {
                    return@withContext ImportOutcome.Failed(problemOf(e))
                }
            }
            val merged =
                collection.merge { take ->
                    ChangeFile.read(rows(file, zip)) {
                        currentCoroutineContext().ensureActive()
                        take(it)
                    }
                }
            when (merged) {
                is Outcome.Success -> found
                is Outcome.Failure -> ImportOutcome.Failed(merged.problem)
                is Outcome.No -> error("A merge is never refused")
            }
        }

    internal companion object {
        /** The names in the zip. They are in people's files. */
        const val ROWS = "collection.rcz"
        const val FOLDER = "media/"
        private const val PIECE = 64 * 1024
        private const val LARGEST_LIST = 64L shl 20
        private val ZIP = "PK".encodeUtf8()
    }
}
