package dev.flashdance.ui.card

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.flashdance.core.CardFace
import dev.flashdance.core.FrontSize
import dev.flashdance.core.MediaKind
import dev.flashdance.ui.kit.panel
import dev.flashdance.ui.media.CardPictures
import dev.flashdance.ui.media.CardSounds
import dev.flashdance.ui.media.Squeeze
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Space
import dev.flashdance.ui.theme.TextSize

/** The question's sizes: a few characters stand large, a long text small. */
class FrontSizes(
    private val glyph: Float,
    private val normal: Float,
    private val long: Float,
    private val line: Float,
) {
    internal fun of(text: String): TextSize {
        val size =
            when (FrontSize.of(text)) {
                FrontSize.GLYPH -> glyph
                FrontSize.NORMAL -> normal
                FrontSize.LONG -> long
            }
        return TextSize(size, size * line)
    }
}

/** The sizes of what a card says, for one place it is shown in. */
class FaceSizes(
    val front: FrontSizes,
    val cloze: TextSize,
    /** Its lines come out about equally long. */
    val balancedCloze: Boolean,
    val back: TextSize,
    val note: TextSize,
    /** On each side of the line between question and answer. */
    val gap: Dp,
    val noteGap: Dp,
    /** The line stands between an answer and a cloze's note too. */
    val ruleOverNote: Boolean = true,
)

/** Question and answer, one under the other. */
@Composable
internal fun FaceText(
    face: CardFace,
    sizes: FaceSizes,
    revealed: Boolean = true,
    /** The answer comes up from a little below when it appears. */
    rises: Boolean = false,
    front: Color = FlashdanceTheme.colors.textPrimary,
    back: Color = FlashdanceTheme.colors.textPrimary,
    /** The most that the pictures of one side take. */
    pictures: Dp = 0.dp,
    /** The buttons for sounds can be reached with the keyboard. */
    soundsTakeFocus: Boolean = true,
    /** Told how far down the answer begins. */
    onAnswer: (Int) -> Unit = {},
    squeeze: Squeeze? = null,
) {
    val colors = FlashdanceTheme.colors
    val wide = Modifier.fillMaxWidth()
    val hasFront = face !is CardFace.Basic || face.front.isNotEmpty()
    val inCard =
        (face.asked + if (revealed) face.answered else emptyList()).count {
            it.type.kind == MediaKind.PICTURE
        }
    CardPictures(
        face.asked,
        pictures,
        Modifier.padding(bottom = if (hasFront) Space.l else 0.dp),
        squeeze,
        inCard,
    )
    when (face) {
        is CardFace.Gap ->
            BalancedText(
                text = clozeText(face, revealed, colors.link),
                style = FlashdanceTheme.text(sizes.cloze).copy(color = colors.textPrimary),
                chipColor = colors.bgControlSelected,
                balanced = sizes.balancedCloze,
                modifier = wide,
            )
        is CardFace.Basic ->
            if (hasFront) {
                BalancedText(
                    text = AnnotatedString(face.front),
                    style = FlashdanceTheme.text(sizes.front.of(face.front)).copy(color = front),
                    modifier = wide,
                )
            }
    }
    CardSounds(face.asked, Modifier.padding(top = Space.l), soundsTakeFocus)
    if (!revealed || (face is CardFace.Gap && face.hint.isBlank() && face.answered.isEmpty())) return
    // A little above the line, where nothing is left to see of the question.
    val above = with(LocalDensity.current) { (sizes.gap - Space.s).roundToPx() }
    val place = Modifier.onPlaced { onAnswer(it.positionInParent().y.toInt() + above) }
    Column(if (rises) place.rises() else place) {
        Spacer(Modifier.height(sizes.gap))
        if (face is CardFace.Basic || sizes.ruleOverNote) {
            Box(wide.height(1.dp).background(colors.bgControlSelected))
            Spacer(Modifier.height(sizes.gap))
        }
        Answer(face, sizes, back) {
            CardPictures(face.answered, pictures, Modifier.padding(bottom = sizes.noteGap), squeeze, inCard)
        }
        CardSounds(face.answered, Modifier.padding(top = Space.l), soundsTakeFocus)
    }
}

@Composable
private fun Answer(
    face: CardFace,
    sizes: FaceSizes,
    back: Color,
    pictures: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(sizes.noteGap)) {
    val wide = Modifier.fillMaxWidth()
    pictures()
    if (face is CardFace.Basic && face.back.isNotEmpty()) {
        BalancedText(
            text = AnnotatedString(face.back),
            style = FlashdanceTheme.text(sizes.back, FontWeight.SemiBold).copy(color = back),
            modifier = wide,
        )
    }
    if (face.hint.isNotBlank()) {
        BalancedText(
            text = AnnotatedString(face.hint),
            style = FlashdanceTheme.text(sizes.note).copy(color = FlashdanceTheme.colors.textMuted),
            modifier = wide,
        )
    }
}

/** Fades in from a little below its place when it first appears. */
@Composable
internal fun Modifier.rises(): Modifier {
    val still = FlashdanceTheme.reducedMotion
    val risen = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { risen.animateTo(1f, tween(RISE_MS, easing = LinearOutSlowInEasing)) }
    return graphicsLayer {
        alpha = risen.value
        translationY = (1 - risen.value) * Space.s.toPx()
    }
}

/** The gap keeps its words on one background: no-break spaces stand in for the chip's padding. */
private fun clozeText(
    face: CardFace.Gap,
    revealed: Boolean,
    gapColor: Color,
): AnnotatedString =
    buildAnnotatedString {
        append(face.before)
        val start = length
        append(NBSP + (if (revealed) face.hidden else "…") + NBSP)
        listOf(start, length - 1).forEach { addStyle(SpanStyle(letterSpacing = CHIP_PADDING.em), it, it + 1) }
        addStyle(SpanStyle(color = gapColor), start, length)
        addStringAnnotation(CHIP, "", start, length)
        append(face.after)
    }

private const val RISE_MS = 180

/** The most of a card's height that its picture takes. */
internal const val PICTURE_SHARE = 0.4f

/** What the no-break spaces lack of the padding in the design. */
private const val CHIP_PADDING = 0.12f
private const val NBSP = "\u00A0"

/** Where a card is shown to look at rather than to study: question and answer together. */
enum class StillCard(
    internal val text: FaceSizes,
    internal val height: Dp,
    internal val side: Dp,
    internal val top: Dp,
) {
    PHONE_SHEET(
        FaceSizes(
            FrontSizes(56f, 20f, 20f, 1.35f),
            cloze = TextSize(20f, 32f),
            balancedCloze = false,
            back = TextSize(17f, 24f),
            note = TextSize(15f, 20f),
            gap = 16.dp,
            noteGap = 16.dp,
            ruleOverNote = false,
        ),
        height = 240.dp,
        side = 20.dp,
        top = 24.dp,
    ),
    TABLET_BROWSE(
        FaceSizes(
            FrontSizes(72f, 28f, 20f, 1.35f),
            cloze = TextSize(24f, 38.4f),
            balancedCloze = false,
            back = TextSize(20f, 28f),
            note = TextSize(17f, 24f),
            gap = 24.dp,
            noteGap = 24.dp,
            ruleOverNote = false,
        ),
        height = 320.dp,
        side = 24.dp,
        top = 32.dp,
    ),
    DESKTOP_BROWSE(
        FaceSizes(
            FrontSizes(whole(48f), whole(16f), whole(16f), 1.4f),
            cloze = TextSize(16f, 27.2f),
            balancedCloze = false,
            back = TextSize(16f, 24f),
            note = TextSize(13f, 20f),
            gap = 16.dp,
            noteGap = 16.dp,
            ruleOverNote = false,
        ),
        height = 260.dp,
        side = 20.dp,
        top = 32.dp,
    ),
    TABLET_PREVIEW(
        FaceSizes(
            FrontSizes(72f, 28f, 20f, 1.3f),
            cloze = TextSize(24f, 38.4f),
            balancedCloze = true,
            back = TextSize(20f, 28f),
            note = TextSize(17f, 24f),
            gap = 24.dp,
            noteGap = 24.dp,
            ruleOverNote = false,
        ),
        height = 320.dp,
        side = 24.dp,
        top = 32.dp,
    ),
    DESKTOP_PREVIEW(
        FaceSizes(
            FrontSizes(whole(72f), whole(28f), whole(20f), 1.3f),
            cloze = TextSize(24f, 38.4f),
            balancedCloze = true,
            back = TextSize(20f, 28f),
            note = TextSize(16f, 24f),
            gap = 24.dp,
            noteGap = 24.dp,
            ruleOverNote = false,
        ),
        height = 380.dp,
        side = 32.dp,
        top = 32.dp,
    ),
}

/** The design gives the question's size at 100 %, also where all around it is drawn at 85 %. */
private fun whole(size: Float) = size / FlashdanceTheme.POINTER_SCALE

/** A card with nothing hidden. It is as tall as its text needs; the view around it scrolls. */
@Composable
internal fun CardPanel(
    face: CardFace,
    place: StillCard,
    modifier: Modifier = Modifier,
    front: Color = FlashdanceTheme.colors.textPrimary,
    back: Color = FlashdanceTheme.colors.textPrimary,
) = Column(
    modifier
        .fillMaxWidth()
        .heightIn(min = place.height)
        .panel(fill = FlashdanceTheme.colors.bgControl)
        .padding(horizontal = place.side, vertical = place.top)
        .semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.Center,
) { FaceText(face, place.text, front = front, back = back, pictures = place.height * PICTURE_SHARE) }
