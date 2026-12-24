package dev.flashdance.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MediaKind
import dev.flashdance.data.MediaStore
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.ButtonSurface
import dev.flashdance.ui.kit.Icon
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.icon_play
import dev.flashdance.ui.res.picture
import dev.flashdance.ui.res.picture_damaged
import dev.flashdance.ui.res.picture_missing
import dev.flashdance.ui.res.play_sound
import dev.flashdance.ui.res.sound_missing
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Metrics
import dev.flashdance.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** What shows and plays the pictures and sounds of an open collection's cards. */
class CardMedia(
    private val store: MediaStore,
    val pictures: Pictures,
    /** Null where nothing plays sounds. */
    val sounds: Sounds?,
    /** Whether sounds play by themselves when their card comes up. */
    private val playsSounds: Flow<Boolean>,
    /** Changes whenever files may have arrived from other devices. */
    internal val arrivals: StateFlow<Any?> = MutableStateFlow(null),
) {
    internal suspend fun playsByItself(): Boolean = sounds != null && playsSounds.first()

    internal suspend fun has(media: Media): Boolean = withContext(Dispatchers.Default) { store.has(media) }
}

/** Null where there is no collection. */
internal val LocalCardMedia = staticCompositionLocalOf<CardMedia?> { null }

/** The pictures among [all], one under the other, which share [height]. They are never cut off. */
@Composable
internal fun CardPictures(
    all: List<Media>,
    height: Dp,
    modifier: Modifier = Modifier,
    squeeze: Squeeze? = null,
    /** How many pictures the whole card has. */
    inCard: Int = all.size,
) {
    val pictures = all.filter { it.type.kind == MediaKind.PICTURE }
    if (pictures.isEmpty()) return
    val gaps = Space.s * (pictures.size - 1)
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        pictures.forEach {
            CardPicture(it, maxOf(LEAST, (height - gaps) / pictures.size), Modifier.squeezed(squeeze, inCard))
        }
    }
}

@Composable
private fun CardPicture(
    media: Media,
    height: Dp,
    modifier: Modifier,
) {
    val cards = LocalCardMedia.current
    var found by remember(media.id, cards) {
        mutableStateOf<Picture?>(if (cards == null) Picture.Missing else cards.pictures.ready(media))
    }
    val arrivals = cards?.arrivals?.collectAsState()?.value
    LaunchedEffect(media.id, cards, cards?.pictures?.most, arrivals.takeIf { found == Picture.Missing }) {
        if (cards != null) found = cards.pictures.load(media)
    }
    when (val picture = found) {
        null -> {}
        is Picture.Ready -> {
            val (width, high) = picture.size
            Image(
                picture.bitmap,
                stringResource(Res.string.picture),
                modifier
                    .widthIn(max = width.dp)
                    .heightIn(max = minOf(height, high.dp))
                    .aspectRatio(width.toFloat() / high),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
            )
        }
        Picture.Missing, Picture.Damaged -> {
            val isMissing = picture == Picture.Missing
            val name =
                stringResource(if (isMissing) Res.string.picture_missing else Res.string.picture_damaged)
            Box(
                Modifier
                    .size(
                        minOf(height, Metrics.missingPicture) * MISSING_SHAPE,
                        minOf(height, Metrics.missingPicture),
                    ).background(FlashdanceTheme.colors.bgControlSelected, RoundedCornerShape(Metrics.radius))
                    .semantics { contentDescription = name },
            )
        }
    }
}

/** A round button for each of the sounds among [all]. They stop when they leave the screen. */
@Composable
internal fun CardSounds(
    all: List<Media>,
    modifier: Modifier = Modifier,
    /** While studying, R plays them, and Space has to go on with the card also after one was pressed. */
    takesFocus: Boolean = true,
) {
    val sounds = remember(all) { all.filter { it.type.kind == MediaKind.SOUND } }
    if (sounds.isEmpty()) return
    val cards = LocalCardMedia.current
    DisposableEffect(cards, sounds) { onDispose { cards?.sounds?.stop(sounds) } }
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.m, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) { sounds.forEach { SoundButton(it, cards, Modifier.focusProperties { canFocus = takesFocus }) } }
}

@Composable
private fun SoundButton(
    sound: Media,
    cards: CardMedia?,
    modifier: Modifier,
) {
    var isHere by remember(sound.id, cards) { mutableStateOf(cards?.sounds != null) }
    val arrivals = cards?.arrivals?.collectAsState()?.value
    LaunchedEffect(sound.id, cards, arrivals.takeIf { !isHere }) {
        isHere = cards?.sounds != null && cards.has(sound)
    }
    val current: MediaId? =
        cards
            ?.sounds
            ?.current
            ?.collectAsState()
            ?.value
    val size = Metrics.soundButton
    ButtonSurface(
        ButtonKind.PLAIN,
        { cards?.sounds?.play(listOf(sound), isAsked = true) },
        modifier.size(size),
        isHere,
        size / 2,
        stringResource(if (isHere) Res.string.play_sound else Res.string.sound_missing),
    ) { colors ->
        val isPlaying = current == sound.id
        Icon(Res.drawable.icon_play, Space.xl, if (isPlaying) FlashdanceTheme.colors.link else colors.text)
    }
}

/** However many share the room, each can still be made out. */
private val LEAST = 48.dp
private const val MISSING_SHAPE = 16f / 9
