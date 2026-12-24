package dev.flashdance.io

import dev.flashdance.core.Cloze
import dev.flashdance.core.ClozeSegment
import dev.flashdance.core.DeckId
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind

/** How a template shows the furigana that a field has as `漢字[かんじ]`. */
internal enum class Reading { AS_IS, BOTH, KANJI, KANA }

/** A field where a template shows it. */
internal class ShownField(
    val number: Int,
    val reading: Reading,
)

/**
 * Which of a note type's fields goes where. Only fields that [hasText] says have words in some note can be
 * asked or answered: a template often begins with a sound or a picture, and shows the words after it.
 */
internal class AnkiLayout(
    type: AnkiType,
    private val hasText: (field: Int) -> Boolean = { true },
) {
    private val names = type.fields.withIndex().associate { (n, name) -> name to n }
    val isCloze = type.isCloze

    /** What one template makes of a note. */
    val faces: List<Face> = type.templates.map(::Face).ifEmpty { listOf(Face(AnkiTemplate("", "", ""))) }

    /** The second template asks for what the first one answers. */
    val isReversible: Boolean =
        !isCloze &&
            faces.getOrNull(1).let { second ->
                val (first) = faces
                val back = first.backs.firstOrNull()?.number
                second != null &&
                    back != null &&
                    second.front.number == back &&
                    second.backs.any { it.number == first.front.number }
            }

    /** Fields that some template shows, or that decide whether something is shown. */
    private val seen = faces.flatMap { face -> face.shown.map { it.number } + face.switches }.toSet()

    /** Fields that Anki has but never shows, as long as the templates name any. */
    val hidden: List<Int> =
        if (faces.any { it.shown.isNotEmpty() }) type.fields.indices.filter { it !in seen } else emptyList()

    inner class Face(
        template: AnkiTemplate,
    ) {
        private val questionMarks = marks(template.question)
        private val answerMarks = marks(template.answer)
        private val asked = shown(questionMarks)
        private val answered = shown(answerMarks)

        /** Whose pictures and sounds belong to the question, and whose come with the answer. */
        val askedFields: List<Int> get() = asked.map { it.number }.ifEmpty { listOf(front.number) }
        val answeredFields: List<Int> get() =
            (backs + others).map { it.number }.distinct() -
                askedFields.toSet()
        val switches =
            (questionMarks + answerMarks)
                .filter { it.first() in "#^" }
                .mapNotNull { names[it.drop(1).trim()] }
        val shown = (asked + answered).distinctBy { it.number }

        val front: ShownField =
            asked.firstOrNull { hasText(it.number) } ?: asked.firstOrNull() ?: ShownField(0, Reading.AS_IS)

        /** Where the answer may be, best first. */
        val backs: List<ShownField> =
            if (shown.isEmpty()) {
                listOf(ShownField(if (front.number == 0) 1 else 0, Reading.AS_IS))
            } else {
                answered.filter { it.number != front.number && hasText(it.number) }
            }

        /** What goes below the answer. */
        val others: List<ShownField> =
            if (shown.isEmpty()) {
                names.values.sorted().map { ShownField(it, Reading.AS_IS) }
            } else {
                shown
            }.filter { it.number != front.number }
    }

    /** As the templates show that field, or as it is. */
    fun field(number: Int): ShownField =
        faces.flatMap { it.shown }.find { it.number == number } ?: ShownField(number, Reading.AS_IS)

    private fun shown(marks: List<String>): List<ShownField> =
        marks
            .filter { it.first() !in "#^/!" }
            .mapNotNull { mark ->
                val filters = mark.split(':').map { it.trim() }
                names[filters.last()]?.let { ShownField(it, reading(filters.dropLast(1))) }
            }.distinctBy { it.number }

    private fun reading(filters: List<String>) =
        when {
            "furigana" in filters -> Reading.BOTH
            "kanji" in filters -> Reading.KANJI
            "kana" in filters -> Reading.KANA
            else -> Reading.AS_IS
        }

    /** What stands between `{{` and `}}`. */
    private fun marks(template: String): List<String> =
        template
            .split("{{")
            .drop(1)
            .filter { "}}" in it }
            .map { it.substringBefore("}}").trim('{', ' ') }
            .filter { it.isNotEmpty() }
}

/** An Anki note, or one card of it, as Flashdance has it before it is in a deck. */
internal class ConvertedNote(
    val kind: NoteKind,
    val front: String,
    val back: String,
    val hint: String,
    /** For each of its places, the `ord` of the card in Anki it takes the schedule of. */
    val ords: List<Int>,
    /** Gaps that were one card in Anki and are several here. */
    val isSplit: Boolean = false,
    val media: List<Media> = emptyList(),
)

/** The notes that one of Anki's becomes: one for each of its cards that differs in more than direction. */
internal class Conversions(
    val notes: List<ConvertedNote>,
    /** Pictures and sounds in all its fields that did not come along. */
    val media: Int,
    val hasFormulas: Boolean,
    /** It has words in fields that none of its cards shows. */
    val hasHidden: Boolean,
    /** For each of the cards that make a note of their own, whether it says the same on both sides. */
    val sameSides: Map<Int, Boolean>,
    /** What each field says. */
    val texts: List<String>,
)

internal fun AnkiNote.convert(
    layout: AnkiLayout,
    cards: List<AnkiCard>,
    limits: AnkiLimits,
    /** Other fields to ask and to answer, for some of the kinds of cards. */
    sides: Map<Int, AnkiSides> = emptyMap(),
    find: (String) -> AttachedFile?,
): Conversions {
    val texts = fields.map(::plainText)
    val words = Words(this, texts, limits, find)
    val ords = cards.map { it.ord }.toSet()
    val sameSides = mutableMapOf<Int, Boolean>()
    val notes =
        if (layout.isCloze) {
            listOfNotNull(words.cloze(layout.faces.first()))
        } else {
            val isReversed = layout.isReversible && 1 in ords
            layout.faces.mapIndexedNotNull { ord, face ->
                when {
                    ord == 0 && isReversed -> words.basic(face, listOf(0, 1))
                    ord == 1 && isReversed || ord !in ords -> null
                    else -> {
                        sameSides[ord] = words.isSameTwice(face)
                        val other = sides[ord]
                        if (other == null) {
                            words.basic(face, listOf(ord))
                        } else {
                            words.basic(face, ord, layout.field(other.question), layout.field(other.answer))
                        }
                    }
                }
            }
        }
    return Conversions(
        notes,
        media = texts.sumOf { text -> text.media.count { it !in words.used } },
        hasFormulas = texts.any { it.formulas > 0 },
        hasHidden = layout.hidden.any { !texts.getOrNull(it)?.text.isNullOrEmpty() },
        sameSides = sameSides,
        texts = texts.map { it.text },
    )
}

/** What the fields of a note say, as its cards show them. */
private class Words(
    private val note: AnkiNote,
    private val texts: List<PlainText>,
    private val limits: AnkiLimits,
    private val find: (String) -> AttachedFile?,
) {
    /** The names of the files that came along. */
    val used = HashSet<String>()

    private fun media(face: AnkiLayout.Face): List<Media> {
        val asked = media(face.askedFields, MediaSide.FRONT)
        val ids = asked.map { it.id }.toSet()
        return (asked + media(face.answeredFields, MediaSide.BACK).filter { it.id !in ids })
            .take(limits.filesInNote)
    }

    private fun media(
        fields: List<Int>,
        side: MediaSide,
    ) = fields
        .flatMap { texts.getOrNull(it)?.media.orEmpty() }
        .mapNotNull { name -> find(name)?.on(side)?.also { used += name } }

    private fun List<Media>.on(side: MediaSide) = any { it.side == side }

    private fun text(field: ShownField): String =
        when {
            field.number >= texts.size -> ""
            field.reading == Reading.AS_IS || '[' !in note.fields[field.number] -> texts[field.number].text
            else -> plainText(furigana(note.fields[field.number], field.reading)).text
        }

    /** Null when nothing is left to ask or to answer. */
    fun basic(
        face: AnkiLayout.Face,
        ords: List<Int>,
    ): ConvertedNote? {
        var front = text(face.front)
        var back =
            face.backs
                .map(::text)
                .firstOrNull { it != front }
                .orEmpty()
        val media = media(face)
        if (face.backs.isEmpty() && !media.on(MediaSide.BACK)) {
            // A card that only tells something shows all of it as the question. Its first line is the title.
            back = front.substringAfter('\n', "").trim()
            front = front.substringBefore('\n')
        }
        val isAsked = front.isNotEmpty() || media.on(MediaSide.FRONT)
        val isAnswered = back.isNotEmpty() || media.on(MediaSide.BACK)
        if (!isAsked || !isAnswered) return null
        val kind = if (ords.size > 1) NoteKind.REVERSED else NoteKind.BASIC
        val hint = oneLine(face.others.map(::text) - setOf(front, back))
        return ConvertedNote(kind, front, back, hint, ords, media = media)
    }

    /** Both sides have words, and they are the same. Nor is there a picture or a sound that would answer. */
    fun isSameTwice(face: AnkiLayout.Face): Boolean {
        val front = text(face.front)
        val backs = face.backs.map(::text).filter { it.isNotEmpty() }
        return front.isNotEmpty() &&
            backs.isNotEmpty() &&
            backs.all { it == front } &&
            !media(face).on(MediaSide.BACK)
    }

    /**
     * Asks [question] and answers [answer] instead. All that the card shows beside its words comes with the
     * answer, since a sound would give it away.
     */
    fun basic(
        face: AnkiLayout.Face,
        ord: Int,
        question: ShownField,
        answer: ShownField,
    ): ConvertedNote? {
        val front = text(question)
        val back = text(answer)
        val fields = listOf(answer.number) + face.askedFields + face.answeredFields
        val media = media(fields.distinct(), MediaSide.BACK).distinct().take(limits.filesInNote)
        if (front.isEmpty() || (back.isEmpty() && media.isEmpty())) return null
        val hint = oneLine((face.shown.map(::text)) - setOf(front, back))
        return ConvertedNote(NoteKind.BASIC, front, back, hint, listOf(ord), media = media)
    }

    fun cloze(face: AnkiLayout.Face): ConvertedNote? {
        val cloze = ankiCloze(text(face.front))
        val gaps = Cloze.parse(cloze.text).count { it is ClozeSegment.Gap }
        if (gaps == 0 || gaps > limits.gaps || gaps != cloze.ords.size) return null
        return ConvertedNote(
            NoteKind.CLOZE,
            cloze.text,
            "",
            oneLine(cloze.hints + face.others.map(::text)),
            cloze.ords,
            isSplit = cloze.ords.distinct().size < gaps,
            media = media(face),
        )
    }
}

private fun oneLine(texts: List<String>) =
    texts
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" · ") { it.replace('\n', ' ') }

/**
 * Writes the readings in [html] as Flashdance writes ruby: `漢字[かんじ]` becomes `漢字(かんじ)`, or only one of
 * the two. The space that says where the kanji begin goes.
 */
internal fun furigana(
    html: String,
    reading: Reading,
): String {
    val out = StringBuilder()
    var word = 0
    var at = 0
    var end = 0
    while (at < html.length) {
        val char = html[at]
        if (char == '[' && end in 0..at) end = html.indexOf(']', at)
        if (char == '[' && end > at + 1 && out.length > word && !html.startsWith("[sound:", at)) {
            val base = out.substring(word)
            out.setLength(if (word > 0 && out[word - 1] == ' ') word - 1 else word)
            if (reading != Reading.KANA) out.append(base)
            if (reading == Reading.BOTH) out.append('(')
            if (reading != Reading.KANJI) out.append(html, at + 1, end)
            if (reading == Reading.BOTH) out.append(')')
            at = end + 1
            word = out.length
        } else {
            out.append(char)
            if (char == ' ' || char == '>') word = out.length
            at++
        }
    }
    return out.toString()
}

internal fun ConvertedNote.inDeck(
    deck: DeckId,
    tags: String,
) = NoteContent(deck, kind, front, back, hint, tags, media).tidied()
