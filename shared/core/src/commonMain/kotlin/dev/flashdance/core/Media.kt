package dev.flashdance.core

import kotlin.jvm.JvmInline

/**
 * Names a file by its content: the SHA-256 of it, in 64 small hexadecimal digits. So the same picture is the
 * same file on every device. Nothing else is ever used as the name of a file.
 */
@JvmInline
value class MediaId(
    val value: String,
) {
    init {
        require(isId(value)) { "Not the name of a media file" }
    }

    companion object {
        private const val DIGITS = 64

        fun isId(text: String) = text.length == DIGITS && text.all { it in '0'..'9' || it in 'a'..'f' }
    }
}

enum class MediaKind { PICTURE, SOUND }

enum class MediaType(
    val kind: MediaKind,
) {
    JPEG(MediaKind.PICTURE),
    PNG(MediaKind.PICTURE),
    GIF(MediaKind.PICTURE),
    WEBP(MediaKind.PICTURE),
    MP3(MediaKind.SOUND),

    /** In an MP4 file, as `.m4a`. */
    AAC(MediaKind.SOUND),
    WAV(MediaKind.SOUND),
    FLAC(MediaKind.SOUND),

    /** Vorbis or Opus. */
    OGG(MediaKind.SOUND),
}

/** Beside which of a note's texts something stands. It goes with that text to the card's other side. */
enum class MediaSide { FRONT, BACK, HINT }

/** A picture or a sound of a note. The file itself may still be on its way to this device. */
data class Media(
    val side: MediaSide,
    val type: MediaType,
    val id: MediaId,
    /** How long the file is. */
    val bytes: Int,
)
