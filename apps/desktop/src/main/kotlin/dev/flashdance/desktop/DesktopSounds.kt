package dev.flashdance.desktop

import dev.flashdance.core.MediaType
import dev.flashdance.ui.media.SoundPlayer
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.FileSystem
import okio.Path
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/** Plays MP3 with JLayer and WAV with what Java has. Java has nothing for the other kinds. */
class DesktopSounds : SoundPlayer {
    /** On a thread of its own: writing to the sound card waits, and a decoder may take its time. */
    override suspend fun play(
        file: Path,
        type: MediaType,
        isAsked: Boolean,
    ): Boolean =
        suspendCancellableCoroutine { waiting ->
            thread(name = "sound", isDaemon = true) {
                val isDone =
                    try {
                        val content = FileSystem.SYSTEM.read(file) { readByteArray() }
                        when (type) {
                            MediaType.MP3 -> Speaker { waiting.isActive }.use { it.mp3(content) }
                            MediaType.WAV -> Speaker { waiting.isActive }.use { it.wav(content) }
                            else -> false
                        }
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Exception,
                    ) {
                        // No sound card, or a file that is not what it says.
                        false
                    } catch (_: LinkageError) {
                        // A Linux without ALSA.
                        false
                    }
                waiting.resume(isDone) { _, _, _ -> }
            }
        }

    /** The sound card, for one sound of one format. */
    private class Speaker(
        private val goesOn: () -> Boolean,
    ) : AutoCloseable {
        private var line: SourceDataLine? = null

        fun mp3(content: ByteArray): Boolean {
            val frames =
                Mp3.decode(content) { pcm ->
                    val bytes = ByteArray(pcm.size * 2)
                    for (n in 0 until pcm.size) {
                        val sample = pcm.samples[n].toInt()
                        bytes[n * 2] = sample.toByte()
                        bytes[n * 2 + 1] = (sample shr Byte.SIZE_BITS).toByte()
                    }
                    write(AudioFormat(pcm.rate.toFloat(), BITS, pcm.channels, true, false), bytes, bytes.size)
                }
            return frames > 0
        }

        fun wav(content: ByteArray): Boolean {
            val source = AudioSystem.getAudioInputStream(ByteArrayInputStream(content))
            val own = source.format
            if (own.sampleRate !in RATES || own.channels !in 1..2) return false
            val format = AudioFormat(own.sampleRate, BITS, own.channels, true, false)
            val plain: AudioInputStream =
                if (own.matches(format)) source else AudioSystem.getAudioInputStream(format, source)
            val some = ByteArray(PIECE)
            var isAny = false
            while (true) {
                val read = plain.read(some)
                if (read <= 0) return isAny
                isAny = true
                if (!write(format, some, read)) return true
            }
        }

        private fun write(
            format: AudioFormat,
            bytes: ByteArray,
            size: Int,
        ): Boolean {
            val open =
                line ?: AudioSystem.getSourceDataLine(format).also {
                    // Closed also when it cannot be opened.
                    line = it
                    val aFifthOfASecond = (format.sampleRate / 5).toInt() * format.frameSize
                    it.open(format, aFifthOfASecond)
                    it.start()
                }
            var at = 0
            val whole = size - size % format.frameSize
            while (at < whole && goesOn()) {
                // Little at a time, so that it falls silent at once.
                val piece = minOf(whole - at, format.frameSize * FRAMES)
                at += open.write(bytes, at, piece)
            }
            return goesOn()
        }

        override fun close() {
            val open = line ?: return
            if (goesOn()) open.drain() else open.flush()
            open.close()
        }
    }

    private companion object {
        const val BITS = 16
        const val FRAMES = 1_024
        const val PIECE = 8 * 1_024
        val RATES = 8_000f..192_000f
    }
}
