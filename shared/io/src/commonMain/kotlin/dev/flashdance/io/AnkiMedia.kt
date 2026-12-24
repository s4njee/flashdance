package dev.flashdance.io

import com.squareup.zstd.okio.zstdDecompress
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.data.MediaStore
import dev.flashdance.data.Probed
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/** A picture or a sound that Flashdance can use. */
internal data class AttachedFile(
    val type: MediaType,
    val id: MediaId,
    val bytes: Int,
) {
    fun on(side: MediaSide) = Media(side, type, id, bytes)
}

/**
 * The files that a package has beside its database. They stand in the zip under numbers, and a list says what
 * notes call each. That name is only ever compared, and nothing is fetched from anywhere else.
 */
internal class AnkiMedia(
    private val zip: FileSystem,
    private val isPacked: Boolean,
    private val limits: AnkiLimits,
) {
    private val numbers: Map<String, Int> by lazy {
        val list = entry(LIST, limits.description) ?: return@lazy emptyMap()
        if (isPacked) packedNames(list) else plainNames(list)
    }

    private fun plainNames(list: ByteArray): Map<String, Int> =
        try {
            Json
                .decodeFromString<Map<String, String>>(list.decodeToString())
                .mapNotNull { (number, name) -> number.toIntOrNull()?.let { name to it } }
                .toMap()
        } catch (_: IllegalArgumentException) {
            emptyMap()
        }

    private fun packedNames(list: ByteArray): Map<String, Int> =
        Protobuf(list).messages(1).mapIndexed { n, file -> file.text(1) to n }.toMap()

    /** Null when the package does not have it, or it is damaged or too large. */
    fun read(name: String): ByteArray? {
        val number = numbers[name] ?: numbers[unescaped(name)] ?: return null
        return entry(number.toString(), limits.file)
    }

    private fun entry(
        name: String,
        most: Int,
    ): ByteArray? =
        try {
            zip.source("/$name".toPath()).use { stored ->
                // Closed itself, or what unpacks it stays in memory.
                (if (isPacked) stored.zstdDecompress() else stored).buffer().use { content ->
                    if (content.request(most + 1L)) null else content.readByteArray()
                }
            }
        } catch (_: IOException) {
            null
        }

    /** An address in HTML has some letters as `%20`. */
    private fun unescaped(name: String): String {
        if ('%' !in name) return name
        val out = Buffer()
        var at = 0
        while (at < name.length) {
            val code =
                if (name[at] ==
                    '%'
                ) {
                    name
                        .drop(at + 1)
                        .take(2)
                        .takeIf { it.length == 2 }
                        ?.toIntOrNull(HEX)
                } else {
                    null
                }
            if (code == null) out.writeUtf8(name, at, at + 1) else out.writeByte(code)
            at += if (code == null) 1 else ESCAPED
        }
        return out.readUtf8()
    }

    private companion object {
        const val LIST = "media"
        const val HEX = 16
        const val ESCAPED = 3
    }
}

/** Finds what notes name, looks at it, and keeps it in [store] when there is one. */
internal class Attachments(
    private val media: AnkiMedia,
    private val store: MediaStore?,
    private val limits: AnkiLimits,
) {
    private val known = HashMap<String, AttachedFile?>()
    private var bytes = 0L

    /** Null when it is not there, or nothing that Flashdance shows or plays. */
    fun find(name: String): AttachedFile? {
        if (name.isEmpty()) return null
        if (name !in known) known[name] = look(name)
        return known[name]
    }

    private fun look(name: String): AttachedFile? {
        val content = media.read(name) ?: return null
        bytes += content.size
        if (bytes > limits.files) throw BadPackage(BadPackage.Reason.TOO_LARGE)
        val probed = Probed.of(Buffer().write(content))
        if (probed == null || probed.isTooLarge) return null
        return AttachedFile(probed.type, store?.put(content) ?: MediaStore.idOf(content), content.size)
    }
}
