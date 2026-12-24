package dev.flashdance.desktop

import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.Header
import javazoom.jl.decoder.JavaLayerException
import javazoom.jl.decoder.SampleBuffer
import java.io.ByteArrayInputStream

/** Samples of 16 bits, those of the channels in turn. */
internal class Pcm(
    val rate: Int,
    val channels: Int,
    val samples: ShortArray,
    val size: Int,
)

/**
 * Decodes MP3 files with JLayer. They come from anywhere: what is damaged is left out, and nothing is taken
 * at its word that could make it wait or fill the memory.
 */
internal object Mp3 {
    /** Gives [take] one frame after the other, until it says no. Returns how many there were. */
    fun decode(
        content: ByteArray,
        take: (Pcm) -> Boolean,
    ): Int {
        val start = afterTags(content)
        val stream = Bitstream(ByteArrayInputStream(content, start, content.size - start))
        val decoder = Decoder()
        var played = 0
        var bad = 0
        var first: Pcm? = null
        while (bad < MOST_BAD) {
            val pcm =
                try {
                    val header = stream.readFrame() ?: break
                    decoded(decoder, header, stream)
                } catch (_: JavaLayerException) {
                    null
                } catch (
                    @Suppress("TooGenericExceptionCaught") _: RuntimeException,
                ) {
                    // It divides by nothing and reads beyond its tables when a frame is damaged.
                    null
                } finally {
                    stream.closeFrame()
                }
            val as1 = first ?: pcm
            // A sound does not change its pitch halfway: that is noise which looks like a frame.
            if (pcm == null || pcm.rate != as1?.rate || pcm.channels != as1.channels) {
                bad++
                continue
            }
            first = as1
            played++
            if (!take(pcm)) break
        }
        return played
    }

    private fun decoded(
        decoder: Decoder,
        header: Header,
        stream: Bitstream,
    ): Pcm? {
        val buffer = decoder.decodeFrame(header, stream) as? SampleBuffer ?: return null
        val isPlayable =
            buffer.sampleFrequency in RATES && buffer.channelCount in 1..2 && buffer.bufferLength > 0
        if (!isPlayable) return null
        return Pcm(buffer.sampleFrequency, buffer.channelCount, buffer.buffer, buffer.bufferLength)
    }

    /**
     * Where the sound begins. JLayer would make room for as many bytes as a title tag says it has, and that
     * can be anything.
     */
    private fun afterTags(content: ByteArray): Int {
        var at = 0
        while (at + TAG <= content.size && String(content, at, 3, Charsets.ISO_8859_1) == "ID3") {
            val size = (6..9).fold(0) { sum, n -> (sum shl 7) or (content[at + n].toInt() and 0x7f) }
            if (size > content.size - at - TAG) return content.size
            at += TAG + size
        }
        return at
    }

    private const val TAG = 10
    private const val MOST_BAD = 200
    private val RATES = 8_000..48_000
}
