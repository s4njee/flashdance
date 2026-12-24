package dev.flashdance.core

/** What a card shows. */
sealed interface CardFace {
    /** The muted line under the answer; empty when there is none. */
    val hint: String

    /** Pictures and sounds that come with the question, and those that come with the answer. */
    val asked: List<Media>
    val answered: List<Media>

    data class Basic(
        val front: String,
        val back: String,
        override val hint: String,
        override val asked: List<Media> = emptyList(),
        override val answered: List<Media> = emptyList(),
    ) : CardFace

    /** A text with one gap to fill; the other gaps are already filled in. */
    data class Gap(
        val before: String,
        val hidden: String,
        val after: String,
        override val hint: String,
        override val asked: List<Media> = emptyList(),
        override val answered: List<Media> = emptyList(),
    ) : CardFace

    companion object {
        /** The card at [place], or null when the note makes no such card. */
        fun of(
            note: NoteContent,
            place: Int,
        ): CardFace? {
            if (place !in note.places) return null
            val question = if (note.isTurned(place)) MediaSide.BACK else MediaSide.FRONT
            val (asked, answered) = note.media.partition { it.side == question }
            return when {
                note.kind == NoteKind.CLOZE -> gap(note, place).copy(asked = asked, answered = answered)
                note.isTurned(place) -> Basic(note.back, note.front, note.hint, asked, answered)
                else -> Basic(note.front, note.back, note.hint, asked, answered)
            }
        }

        private fun NoteContent.isTurned(place: Int) = kind == NoteKind.REVERSED && place == 1

        private fun gap(
            note: NoteContent,
            place: Int,
        ): Gap {
            val segments = Cloze.parse(note.front)
            val at = segments.indexOfFirst { it is ClozeSegment.Gap && it.index == place }

            fun text(segments: List<ClozeSegment>) = segments.joinToString("") { it.text }
            return Gap(
                text(segments.take(at)),
                segments[at].text,
                text(segments.drop(at + 1)),
                note.hint,
            )
        }

        /** What a list says of a question without words: whether it is a picture or a sound. */
        fun wordless(
            note: NoteContent,
            place: Int,
        ): MediaKind? =
            of(note, place)
                ?.asked
                ?.firstOrNull()
                ?.type
                ?.kind
                .takeIf { label(note, place).isEmpty() }

        /** The question on one line of a list: a cloze reads as its whole sentence. */
        fun label(
            note: NoteContent,
            place: Int,
        ): String =
            when (note.kind) {
                NoteKind.CLOZE -> Cloze.parse(note.front).joinToString("") { it.text }
                NoteKind.REVERSED -> if (note.isTurned(place)) note.back else note.front
                NoteKind.BASIC -> note.front
            }
    }
}

/** The forms of a note's text that searching and sorting use. */
object SearchText {
    const val SORTED = 48

    fun of(note: NoteContent): String =
        fold(listOf(CardFace.label(note, 0), note.back, note.hint, note.tags).joinToString("\n"))

    /** Enough of the start to sort by; the rest would only make the index larger. */
    fun sortText(
        note: NoteContent,
        place: Int,
    ): String = fold(CardFace.label(note, place)).take(SORTED)

    fun fold(text: String): String = text.lowercase()
}
