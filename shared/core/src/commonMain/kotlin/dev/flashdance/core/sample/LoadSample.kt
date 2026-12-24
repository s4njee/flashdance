package dev.flashdance.core.sample

import dev.flashdance.core.CardId
import dev.flashdance.core.CardPhase
import dev.flashdance.core.CardState
import dev.flashdance.core.Cloze
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Done
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.StudyMoment
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlin.time.Instant

fun SampleCard.content(deck: DeckId) =
    NoteContent(
        deck = deck,
        kind = if (Cloze.hasGap(front)) NoteKind.CLOZE else NoteKind.BASIC,
        front = front,
        back = back,
        hint = note,
        tags = tags,
    )

fun SampleCard.state(at: StudyMoment): CardState {
    val phase = CardPhase.valueOf(state.uppercase())
    return CardState(
        phase = phase,
        step = 0,
        intervalDays = intervalDays,
        dueDate = at.day.plus(due, DateTimeUnit.DAY).takeIf { phase == CardPhase.REVIEW },
        dueAt = Instant.fromEpochSeconds(at.now.epochSeconds).takeIf { phase == CardPhase.LEARNING },
        ease = ease,
        lapses = lapses,
        reps = 0,
    )
}

/**
 * Writes the prototypes' decks and cards through [run]. Returns the decks by their short names and the
 * cards in the order of [sampleCards].
 */
suspend fun loadSample(
    at: StudyMoment,
    run: suspend (Command) -> Done,
): Pair<Map<String, DeckId>, List<CardId>> {
    val decks = HashMap<String, DeckId>()
    sampleDecks.forEach { (key, name, parent) ->
        decks[key] = run(Command.CreateDeck(name, parent?.let(decks::getValue))).deck!!
    }
    val cards = sampleCards.map { run(Command.AddNote(it.content(decks.getValue(it.deck)))).cards.single() }
    val schedules =
        cards
            .zip(sampleCards)
            .filter { (_, sample) -> sample.state != "new" }
            .associate { (id, sample) -> id to sample.state(at) }
    check(run(Command.SetSchedules(schedules)).cards.size == schedules.size)
    return decks to cards
}
