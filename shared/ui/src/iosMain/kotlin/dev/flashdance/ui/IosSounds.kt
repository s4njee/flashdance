package dev.flashdance.ui

import dev.flashdance.core.MediaType
import dev.flashdance.ui.media.SoundPlayer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.dataWithContentsOfFile
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * A sound that comes with a card heeds the ringer switch and leaves other apps' sound alone. One that is
 * pressed is heard in any case, and the others play more quietly meanwhile.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosSounds : SoundPlayer {
    override suspend fun play(
        file: Path,
        type: MediaType,
        isAsked: Boolean,
    ): Boolean {
        // iOS has nothing for Ogg, and looks for it in vain.
        if (type == MediaType.OGG) return false
        val content = NSData.dataWithContentsOfFile(file.toString()) ?: return false
        val session = AVAudioSession.sharedInstance()
        if (isAsked) {
            session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionDuckOthers, null)
        } else {
            session.setCategory(AVAudioSessionCategoryAmbient, null)
        }
        val player = playerFor(content) ?: return false
        try {
            return suspendCancellableCoroutine { waiting ->
                val listener =
                    End { isDone -> if (waiting.isActive) waiting.resume(isDone) }
                player.delegate = listener
                // The player does not hold on to who listens.
                waiting.invokeOnCancellation { listener.onEnd = {} }
                if (!player.play()) listener.onEnd(false)
            }
        } finally {
            player.stop()
            player.delegate = null
            session.setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        }
    }

    /** Null when iOS cannot make sense of it. */
    private fun playerFor(content: NSData): AVAudioPlayer? =
        try {
            AVAudioPlayer(data = content, error = null)
        } catch (_: NullPointerException) {
            // How an initialiser says no that has no result.
            null
        }

    private class End(
        var onEnd: (Boolean) -> Unit,
    ) : NSObject(),
        AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(
            player: AVAudioPlayer,
            successfully: Boolean,
        ) = onEnd(successfully)

        override fun audioPlayerDecodeErrorDidOccur(
            player: AVAudioPlayer,
            error: NSError?,
        ) = onEnd(false)
    }
}
