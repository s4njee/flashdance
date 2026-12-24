package dev.flashdance.ui.media

import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaType
import dev.flashdance.data.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path

/** What the platform has for playing the sounds on cards. Files come from anywhere and may be damaged. */
interface SoundPlayer {
    /**
     * Plays [file] to its end, and stops when it is cancelled. False when it cannot be played here. One that
     * nobody [isAsked] for, but that comes with a card, stays silent on a phone that is muted.
     */
    suspend fun play(
        file: Path,
        type: MediaType,
        isAsked: Boolean,
    ): Boolean
}

/** Plays one sound at a time, or several one after the other. To be used from the interface's thread. */
class Sounds(
    private val store: MediaStore,
    private val player: SoundPlayer,
    private val scope: CoroutineScope,
    /** Called when one that the person asked for cannot be played. */
    private val onTrouble: () -> Unit,
) {
    private val playing = MutableStateFlow<MediaId?>(null)

    /** The one that can be heard. */
    val current: StateFlow<MediaId?> = playing.asStateFlow()

    private var wanted = emptyList<Media>()
    private var work: Job? = null

    fun play(
        sounds: List<Media>,
        isAsked: Boolean,
    ) {
        val before = work
        wanted = sounds
        work =
            scope.launch {
                before?.cancelAndJoin()
                try {
                    sounds.forEach { sound ->
                        if (!withContext(Dispatchers.Default) { store.has(sound) }) return@forEach
                        playing.value = sound.id
                        val isDone = player.play(store.path(sound.id), sound.type, isAsked)
                        if (!isDone && isAsked) onTrouble()
                    }
                } finally {
                    playing.value = null
                }
            }
    }

    fun stop() {
        wanted = emptyList()
        work?.cancel()
    }

    /** For when [sounds] leave the screen. Others play on. */
    fun stop(sounds: List<Media>) {
        if (wanted.isNotEmpty() && sounds.containsAll(wanted)) stop()
    }
}
