package dev.flashdance.data

import dev.flashdance.core.MediaKind
import dev.flashdance.core.MediaType
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.EOFException

/** What a file is, told from its content. A name can say anything. */
class Probed(
    val type: MediaType,
    /** Of a picture. 0 for a sound. */
    val width: Int = 0,
    val height: Int = 0,
) {
    /**
     * A small file can hold a picture that fills the memory once it is unpacked. Beyond this it is left
     * alone: more than any phone's camera makes by default.
     */
    val isTooLarge: Boolean
        get() =
            type.kind == MediaKind.PICTURE &&
                (width !in 1..LONGEST || height !in 1..LONGEST || width.toLong() * height > MOST_PIXELS)

    companion object {
        const val LONGEST = 16_000
        const val MOST_PIXELS = 25_000_000L

        /** Null when it is nothing that Flashdance shows or plays. Reads no more than the beginning. */
        fun of(from: BufferedSource): Probed? =
            try {
                Prober(from).probe()
            } catch (_: EOFException) {
                null
            }
    }
}

private class Prober(
    private val from: BufferedSource,
) {
    private fun begins(
        with: ByteString,
        at: Long = 0,
    ) = from.rangeEquals(at, with)

    fun probe(): Probed? =
        when {
            begins(JPEG) -> jpeg()
            begins(PNG) -> png()
            begins(GIF87) || begins(GIF89) -> gif()
            begins(RIFF) && begins(WEBP, FORM) -> webp()
            begins(RIFF) && begins(WAVE, FORM) -> Probed(MediaType.WAV)
            begins(FLAC) -> Probed(MediaType.FLAC)
            begins(OGG) -> ogg()
            begins(FTYP, BRAND_MARK) -> mp4()
            begins(ID3) || isMpegAudio() -> Probed(MediaType.MP3)
            else -> null
        }

    /** The size is in the first frame header, after any number of other segments. */
    private fun jpeg(): Probed? {
        from.skip(2)
        repeat(MOST_SEGMENTS) {
            if (from.byte() != MARK) return null
            var marker = from.byte()
            while (marker == MARK) marker = from.byte()
            val length = from.readShort().toInt() and 0xffff
            if (marker in FRAMES && marker !in NO_FRAMES) {
                from.skip(1)
                val height = from.readShort().toInt() and 0xffff
                val width = from.readShort().toInt() and 0xffff
                return Probed(MediaType.JPEG, width, height)
            }
            if (length < 2) return null
            from.skip(length - 2L)
        }
        return null
    }

    private fun png(): Probed? {
        if (!begins(IHDR, IHDR_AT)) return null
        from.skip(IHDR_AT + IHDR.size)
        return Probed(MediaType.PNG, from.readInt(), from.readInt())
    }

    private fun gif(): Probed {
        from.skip(GIF89.size.toLong())
        val width = from.readShortLe().toInt() and 0xffff
        return Probed(MediaType.GIF, width, from.readShortLe().toInt() and 0xffff)
    }

    private fun webp(): Probed? {
        from.skip(FORM + WEBP.size)
        val kind = from.readByteString(4)
        from.skip(4)
        return when (kind) {
            "VP8X".encodeUtf8() -> {
                from.skip(4)
                Probed(MediaType.WEBP, three() + 1, three() + 1)
            }
            "VP8L".encodeUtf8() -> {
                from.skip(1)
                val bits = from.readIntLe()
                Probed(MediaType.WEBP, (bits and 0x3fff) + 1, (bits ushr 14 and 0x3fff) + 1)
            }
            "VP8 ".encodeUtf8() -> {
                from.skip(6)
                val width = from.readShortLe().toInt() and 0x3fff
                Probed(MediaType.WEBP, width, from.readShortLe().toInt() and 0x3fff)
            }
            else -> null
        }
    }

    private fun three() = from.byte() or (from.byte() shl 8) or (from.byte() shl 16)

    /** Films come in both of these as well. */
    private fun ogg(): Probed? {
        from.require(OGG_CODEC_AT + OPUS.size)
        val isSound = begins(OPUS, OGG_CODEC_AT) || begins(VORBIS, OGG_CODEC_AT)
        return if (isSound) Probed(MediaType.OGG) else null
    }

    private fun mp4(): Probed? {
        val brand = BRAND_MARK + FTYP.size
        return if (begins(M4A, brand) || begins(M4B, brand)) Probed(MediaType.AAC) else null
    }

    /** Eleven bits set, then a version, a layer, a rate and a frequency that exist. */
    private fun isMpegAudio(): Boolean {
        if (!from.request(4)) return false
        val head = from.peek().readInt()
        val isLayer3 = head ushr 17 and 3 == 1
        val hasVersion = head ushr 19 and 3 != 1
        val rate = head ushr 12 and 15
        return head ushr 21 == 0x7ff && isLayer3 && hasVersion && rate in 1..14 && head ushr 10 and 3 != 3
    }

    private fun BufferedSource.byte() = readByte().toInt() and 0xff

    private companion object {
        const val MARK = 0xff
        const val MOST_SEGMENTS = 200
        val FRAMES = 0xc0..0xcf
        val NO_FRAMES = setOf(0xc4, 0xc8, 0xcc)
        const val FORM = 8L
        const val BRAND_MARK = 4L
        const val IHDR_AT = 12L

        /** After the first page's header, with its table of one segment. */
        const val OGG_CODEC_AT = 28L
        val JPEG = ByteString.of(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())
        val PNG = ByteString.of(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val IHDR = "IHDR".encodeUtf8()
        val GIF87 = "GIF87a".encodeUtf8()
        val GIF89 = "GIF89a".encodeUtf8()
        val RIFF = "RIFF".encodeUtf8()
        val WEBP = "WEBP".encodeUtf8()
        val WAVE = "WAVE".encodeUtf8()
        val FLAC = "fLaC".encodeUtf8()
        val OGG = "OggS".encodeUtf8()
        val OPUS = "OpusHead".encodeUtf8()
        val VORBIS = "\u0001vorbis".encodeUtf8()
        val FTYP = "ftyp".encodeUtf8()
        val M4A = "M4A ".encodeUtf8()
        val M4B = "M4B ".encodeUtf8()
        val ID3 = "ID3".encodeUtf8()
    }
}
