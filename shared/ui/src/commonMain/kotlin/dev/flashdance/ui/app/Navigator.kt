package dev.flashdance.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import dev.flashdance.core.DeckId
import dev.flashdance.core.NoteId
import dev.flashdance.core.StudyScope
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** Where one can be in Flashdance. */
sealed interface Place {
    data object Decks : Place

    data object Browse : Place

    data object Statistics : Place

    data object Settings : Place

    /** What Flashdance is made with, over the settings. */
    data object Licences : Place

    /** A form for a new card. */
    data object Add : Place

    /** The same form with a note in it, and so with all of the note's cards. */
    data class Edit(
        val note: NoteId,
    ) : Place

    data class Study(
        val scope: StudyScope,
        /** When it began. With it the session can be made again after the system ended the app. */
        val since: Instant,
    ) : Place
}

/** The forms. Closing one leads back to where it was opened. */
val Place.isForm: Boolean get() = this == Place.Add || this is Place.Edit

/** Reached from the foot of Decks on a phone, which gives them the whole screen. */
val Place.isAside: Boolean get() = this == Place.Settings || this == Place.Licences

/**
 * The way here. Decks comes first and the place chosen from the menu on top of it, so back always leads
 * to Decks. What is opened from a place for a while, a form or a card in Browse, comes on top of that
 * place and leads back to it.
 */
@Stable
class Navigator(
    places: List<Place> = listOf(Place.Decks),
) {
    private val stack = mutableStateListOf<Place>().apply { addAll(places) }
    val places: List<Place> get() = stack
    val here: Place get() = stack.last()

    fun go(place: Place) {
        if (place.isForm) return open(place)
        if (place == here) return
        show(listOf(Place.Decks) + listOf(place).filter { it != Place.Decks })
    }

    /** Shows [place] on top of this one. A form gives way to another; one place is never there twice. */
    fun open(place: Place) {
        if (place == here) return
        val below = stack.takeWhile { it != place }
        show(below.filter { !it.isForm } + place)
    }

    private fun show(places: List<Place>) {
        // Never empty in between, which the display would not survive.
        val same = stack.zip(places).takeWhile { (old, new) -> old == new }.size
        stack.addAll(places.drop(same))
        repeat(stack.size - places.size) { stack.removeAt(same) }
    }

    fun back(): Boolean = (stack.size > 1).also { if (it) stack.removeAt(stack.lastIndex) }

    companion object {
        private const val ALL = "all"

        /** Written to the system's saved state, which lives no longer than this installation. */
        private fun write(place: Place): String =
            when (place) {
                Place.Decks -> "decks"
                Place.Browse -> "browse"
                Place.Statistics -> "statistics"
                Place.Settings -> "settings"
                Place.Licences -> "licences"
                Place.Add -> "add"
                is Place.Edit -> "edit ${place.note.value}"
                is Place.Study -> {
                    val scope = (place.scope as? StudyScope.One)?.deck?.value?.toString() ?: ALL
                    "study $scope ${place.since}"
                }
            }

        private fun read(text: String): Place =
            when (text) {
                "browse" -> Place.Browse
                "statistics" -> Place.Statistics
                "settings" -> Place.Settings
                "licences" -> Place.Licences
                "add" -> Place.Add
                else ->
                    text.split(' ').let { words ->
                        when (words.first()) {
                            "edit" -> Place.Edit(NoteId(Uuid.parse(words[1])))
                            "study" -> Place.Study(scope(words[1]), Instant.parse(words[2]))
                            else -> Place.Decks
                        }
                    }
            }

        private fun scope(text: String): StudyScope =
            if (text == ALL) StudyScope.All else StudyScope.One(DeckId(Uuid.parse(text)))

        val saver = listSaver<Navigator, String>({ it.stack.map(::write) }, { Navigator(it.map(::read)) })
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(saver = Navigator.saver) { Navigator() }
