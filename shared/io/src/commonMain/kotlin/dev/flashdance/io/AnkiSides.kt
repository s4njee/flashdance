package dev.flashdance.io

/** One of the kinds of cards that a package's note type makes. */
data class AnkiCardKind(
    val type: Long,
    val ord: Int,
)

/** The fields whose words a kind of card asks and answers. Its pictures and sounds come with the answer. */
data class AnkiSides(
    val question: Int,
    val answer: Int,
)

/** A field that could be asked or answered. */
data class AnkiField(
    val number: Int,
    val name: String,
    /** What it says in one of the notes. */
    val example: String,
)

/** Cards that say the same on both sides, so that as they are there is nothing to answer. */
data class AnkiSameSides(
    val kind: AnkiCardKind,
    /** What its maker calls this kind of card. */
    val name: String,
    val cards: Int,
    /** In the order of the note type. */
    val fields: List<AnkiField>,
    /** What such cards most likely want. Null when nothing speaks for any of the fields. */
    val suggested: AnkiSides?,
)

/**
 * Counts the cards of one kind, and looks at the notes of those that say the same on both sides. In a deck
 * for Japanese these are most likely cards for reading: they show a sentence that somebody is to read aloud.
 * So a field in kanji is asked and one in kana answered, where there are both.
 */
internal class SameSides(
    private val kind: AnkiCardKind,
    private val type: AnkiType,
) {
    private var all = 0
    private var same = 0
    private var example = emptyList<String>()
    private val kanji = IntArray(type.fields.size)
    private val kana = IntArray(type.fields.size)
    private val filled = IntArray(type.fields.size)

    /** How often a field has as many words as another: a sentence and its reading do, if both have spaces. */
    private val inStep = HashMap<AnkiSides, Int>()

    fun count(
        isSame: Boolean,
        texts: () -> List<String>,
    ) {
        all++
        if (!isSame) return
        same++
        val fields = texts().take(type.fields.size)
        if (fields.told() > example.told()) example = fields
        val scripts = fields.map(::scriptOf)
        fields.forEachIndexed { n, text ->
            if (text.isNotEmpty()) filled[n]++
            if (scripts[n] == Script.KANJI) kanji[n]++
            if (scripts[n] == Script.KANA) kana[n]++
        }
        // Without kanji the two are the same, which says nothing of which is which.
        if (Script.KANJI !in scripts) return
        val words = fields.map { it.split(' ').size }
        fields.indices.filter { scripts[it] == Script.KANJI }.forEach { question ->
            fields.indices.filter { scripts[it] == Script.KANA && words[it] == words[question] }.forEach {
                val sides = AnkiSides(question, it)
                inStep[sides] = (inStep[sides] ?: 0) + 1
            }
        }
    }

    /** How much there is to see in a note. */
    private fun List<String>.told() = filter { it.isNotEmpty() }.distinct().size

    /** Null when most of these cards are like any others, and a few happen to say the same twice. */
    fun found(): AnkiSameSides? {
        if (same * 2 <= all) return null
        val fields =
            type.fields.indices
                .filter { filled[it] > 0 }
                .map { AnkiField(it, type.fields[it], example.getOrElse(it) { "" }.replace('\n', ' ')) }
        if (fields.size < 2) return null
        val name =
            type.templates
                .getOrNull(kind.ord)
                ?.name
                .orEmpty()
        return AnkiSameSides(kind, name, same, fields, suggested())
    }

    private fun suggested(): AnkiSides? {
        val best = inStep.values.maxOrNull() ?: 0
        // The first of the fields that do as well as any, give or take a few notes.
        val fits = inStep.filterValues { it * CLOSE >= best * (CLOSE - 1) }.keys
        val sides = fits.minWithOrNull(compareBy({ it.question }, { it.answer }))
        return sides?.takeIf { best * RARE >= same }
    }

    private enum class Script { KANJI, KANA, OTHER }

    /** What a whole text is written in, apart from spaces and marks. */
    private fun scriptOf(text: String): Script {
        val letters = text.filter { it.isLetter() && it != LONG_VOWEL }
        return when {
            letters.isEmpty() || letters.any { it !in KANA && it !in HAN && it != AGAIN } -> Script.OTHER
            letters.all { it in KANA } -> Script.KANA
            else -> Script.KANJI
        }
    }

    private companion object {
        const val CLOSE = 20
        const val RARE = 4
        val KANA = '\u3041'..'\u30ff'
        val HAN = '\u3400'..'\u9fff'

        /** Says that the kanji before it comes twice. */
        const val AGAIN = '\u3005'
        const val LONG_VOWEL = '\u30fc'
    }
}
