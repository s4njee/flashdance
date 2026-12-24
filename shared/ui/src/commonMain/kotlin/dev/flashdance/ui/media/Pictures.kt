package dev.flashdance.ui.media

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import dev.flashdance.core.CardFace
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaKind
import dev.flashdance.data.MediaStore
import dev.flashdance.data.Probed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Buffer
import kotlin.time.Duration.Companion.milliseconds

/**
 * Unpacks a picture, no larger than [most] and no larger than it is, and turned as its camera was held. Null
 * or any exception when it is damaged. To be called away from the interface's thread.
 */
internal expect fun decodePicture(
    content: ByteArray,
    most: IntSize,
): ImageBitmap?

/** The size of a picture of [width] by [height] that fits into [most], with the same proportions. */
internal fun fitted(
    width: Int,
    height: Int,
    most: IntSize,
): IntSize {
    val scale = minOf(1f, most.width.toFloat() / width, most.height.toFloat() / height)
    return IntSize(maxOf(1, (width * scale).toInt()), maxOf(1, (height * scale).toInt()))
}

internal sealed interface Picture {
    class Ready(
        val bitmap: ImageBitmap,
        /** As it is in the file, where [bitmap] may be smaller. */
        val size: IntSize,
    ) : Picture

    /** The file is not on this device yet. */
    data object Missing : Picture

    data object Damaged : Picture
}

/** The pictures of cards, of which the last few stay in memory. To be used from the interface's thread. */
class Pictures(
    private val store: MediaStore,
) {
    /** The most room there is for one in the window, in pixels. */
    var most = IntSize(MOST, MOST)

    private data class Key(
        val id: MediaId,
        val most: IntSize,
    )

    private val kept = LinkedHashMap<Key, Picture.Ready>()

    internal fun ready(picture: Media): Picture.Ready? = kept[Key(picture.id, most)]

    internal suspend fun load(picture: Media): Picture {
        ready(picture)?.let { return it }
        val key = Key(picture.id, most)
        val found = withContext(Dispatchers.Default) { read(picture, key.most) }
        if (found is Picture.Ready) {
            kept.remove(key)
            kept[key] = found
            if (kept.size > KEPT) kept.remove(kept.keys.first())
        }
        return found
    }

    private fun read(
        picture: Media,
        most: IntSize,
    ): Picture {
        try {
            val content = store.read(picture) ?: return Picture.Missing
            // It may have come from another device, and not through an import that looked at it.
            val probed = Probed.of(Buffer().write(content))
            if (probed == null || probed.type.kind != MediaKind.PICTURE || probed.isTooLarge) {
                return Picture.Damaged
            }
            val bitmap = decodePicture(content, most) ?: return Picture.Damaged
            val isTurned = (bitmap.width > bitmap.height) != (probed.width > probed.height)
            val size =
                if (isTurned) IntSize(probed.height, probed.width) else IntSize(probed.width, probed.height)
            return Picture.Ready(bitmap, size)
        } catch (
            @Suppress("TooGenericExceptionCaught") _: Exception,
        ) {
            // Decoders have their own ways to fail, and none of them may take the app along.
            return Picture.Damaged
        }
    }

    /** Has the pictures of [face] ready before it is shown, unless that takes too long. */
    internal suspend fun prepare(face: CardFace) {
        withTimeoutOrNull(PATIENCE) {
            (face.asked + face.answered)
                .filter { it.type.kind == MediaKind.PICTURE }
                .take(KEPT / 2)
                .forEach { load(it) }
        }
    }

    private companion object {
        const val MOST = 2_048
        const val KEPT = 8
        val PATIENCE = 250.milliseconds
    }
}
