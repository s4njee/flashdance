package dev.flashdance.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import dev.flashdance.core.MediaType
import dev.flashdance.ui.media.SoundPlayer
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path
import java.io.IOException
import kotlin.coroutines.resume

/** Other apps play more quietly meanwhile, and a call or another app that takes over ends it. */
class AndroidSounds(
    context: Context,
) : SoundPlayer {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes =
        AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

    override suspend fun play(
        file: Path,
        type: MediaType,
        isAsked: Boolean,
    ): Boolean {
        if (!isAsked && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
        val player = MediaPlayer()
        var onLoss = {}
        val focus =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener {
                    val isLost =
                        it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    if (isLost) onLoss()
                }.build()
        // During a call there is none to be had.
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            player.release()
            return false
        }
        try {
            return suspendCancellableCoroutine { waiting ->
                fun end(isDone: Boolean) {
                    if (waiting.isActive) waiting.resume(isDone)
                }
                onLoss = { end(true) }
                player.setAudioAttributes(attributes)
                player.setOnPreparedListener { it.start() }
                player.setOnCompletionListener { end(true) }
                player.setOnErrorListener { _, _, _ ->
                    end(false)
                    true
                }
                try {
                    player.setDataSource(file.toString())
                    player.prepareAsync()
                } catch (_: IOException) {
                    end(false)
                } catch (_: IllegalStateException) {
                    end(false)
                }
            }
        } finally {
            player.release()
            audio.abandonAudioFocusRequest(focus)
        }
    }
}
