package dev.flashdance.data

import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** The files of pictures and sounds that are on this device. */
interface MediaFiles {
    /** Whether the whole file is here. One that was cut short by a power failure is as good as none. */
    fun has(media: Media): Boolean

    /** Null when it is not here, or is not what it should be: then it is removed, and may be fetched anew. */
    fun read(media: Media): ByteArray?

    /** Keeps [content] if it is the file that [id] names, and says whether it is. */
    fun put(
        id: MediaId,
        content: ByteArray,
    ): Boolean
}

/**
 * The files of pictures and sounds, beside the collection and not in it: a backup copies the collection and
 * would copy them each time. Each is there once, under the hash of its content, however many notes use it,
 * and is never changed. A name that comes from elsewhere is never used: `MediaId` takes nothing but a hash.
 */
class MediaStore(
    private val files: FileSystem,
    private val folder: Path,
) : MediaFiles {
    fun path(id: MediaId): Path = folder / id.value.take(FOLDER_DIGITS) / id.value

    override fun has(media: Media): Boolean =
        files.metadataOrNull(path(media.id))?.size == media.bytes.toLong()

    override fun read(media: Media): ByteArray? {
        if (!has(media)) return null
        val content = files.read(path(media.id)) { readByteArray() }
        if (idOf(content) == media.id) return content
        files.delete(path(media.id), mustExist = false)
        return null
    }

    /** The name comes last, so a file under its name is whole. */
    fun put(content: ByteArray): MediaId {
        val id = idOf(content)
        val file = path(id)
        if (files.metadataOrNull(file)?.size != content.size.toLong()) {
            files.createDirectories(file.parent!!)
            val unfinished = folder / "$UNFINISHED${Random.nextLong().toULong()}"
            try {
                files.write(unfinished) { write(content) }
                files.atomicMove(unfinished, file)
            } finally {
                files.delete(unfinished, mustExist = false)
            }
        }
        return id
    }

    override fun put(
        id: MediaId,
        content: ByteArray,
    ): Boolean {
        if (idOf(content) != id) return false
        put(content)
        return true
    }

    /**
     * Removes the files that have been in no [used] for as long as [UnusedMedia] says, and gives how many
     * went. It remembers since when beside the files. Without that it starts anew, and they stay longer.
     */
    fun clean(
        used: Set<MediaId>,
        now: Instant,
    ): Int {
        val all = files.listOrNull(folder).orEmpty().filter { files.metadata(it).isDirectory }
        val here =
            all
                .flatMap { files.list(it) }
                .map { it.name }
                .filter(MediaId::isId)
                .map(::MediaId)
        val unused = UnusedMedia(remembered()).look(here, used, now)
        val gone = unused.gone(now)
        gone.forEach { files.delete(path(it), mustExist = false) }
        val left = unused.since - gone
        if (files.exists(folder)) {
            files.write(folder / SINCE) {
                left.forEach { (id, since) -> writeUtf8("${id.value} ${since.toEpochMilliseconds()}\n") }
            }
        }
        // Of an import that was cut off, and not of one that may be under way.
        val yesterday = (now - 1.days).toEpochMilliseconds()
        files
            .listOrNull(folder)
            .orEmpty()
            .filter { it.name.startsWith(UNFINISHED) }
            .filter { (files.metadataOrNull(it)?.lastModifiedAtMillis ?: yesterday) < yesterday }
            .forEach { files.delete(it, mustExist = false) }
        return gone.size
    }

    private fun remembered(): Map<MediaId, Instant> {
        if (!files.exists(folder / SINCE)) return emptyMap()
        val lines = files.read(folder / SINCE) { readUtf8() }.lines().map { it.split(' ') }
        return lines
            .filter { it.size == 2 && MediaId.isId(it[0]) && it[1].toLongOrNull() != null }
            .associate { (id, since) -> MediaId(id) to Instant.fromEpochMilliseconds(since.toLong()) }
    }

    companion object {
        /** Of one file, wherever it comes from. It is held in memory while it is looked at. */
        const val LARGEST = 20 shl 20

        fun idOf(content: ByteArray) = MediaId(content.toByteString().sha256().hex())

        private const val FOLDER_DIGITS = 2
        private const val SINCE = "unused.txt"
        private const val UNFINISHED = "unfinished-"
    }
}

/**
 * Since when files have been unused. Deleting a note is not the only way to that: an edit may take a picture
 * off a note, while another device still has the note as it was and changes it later. So a file stays until
 * nothing has used it for [KEPT], from the first time that was seen.
 */
class UnusedMedia(
    val since: Map<MediaId, Instant> = emptyMap(),
) {
    fun look(
        here: Collection<MediaId>,
        used: Set<MediaId>,
        now: Instant,
    ) = UnusedMedia(here.filter { it !in used }.associateWith { since[it] ?: now })

    fun gone(now: Instant): Set<MediaId> = since.filterValues { now - it >= KEPT }.keys

    companion object {
        val KEPT = 30.days
    }
}
