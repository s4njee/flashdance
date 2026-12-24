package dev.flashdance.core

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a person could see: no stamps, nothing deleted. */
fun MemoryRows.view(): Map<String, Any?> {
    val tree = tree()
    return buildMap {
        tree.ordered.forEach {
            put(
                "deck ${it.id}",
                listOf(it.name, tree.parentOf(it.id), it.position, it.options),
            )
        }
        notes.values.filter { !it.deleted }.forEach { put("note ${it.id}", it.content) }
        liveCards().forEach { put("card ${it.id}", it.copy(flagsChanged = Stamp(0, 0))) }
        reviews.values.filter { !it.undone }.forEach { put("review ${it.id}", it.after) }
        settings.values.filter { it.value != null }.forEach { put("setting ${it.key}", it.value) }
        put("days", days)
    }
}

/** How many files the notes that [randomCommand] makes share between them. */
const val MEDIA_FILES = 12

/** The [n]th of them, with its name. */
fun mediaFile(n: Int): Pair<MediaId, ByteArray> {
    val content = "sound $n".repeat(n + 1).encodeToByteArray()
    return MediaId(MEDIA_NAMES[n]) to content
}

/** Something a person could do now. */
fun MemoryRows.randomCommand(random: Random): Command {
    val cards = liveCards()
    val decks = tree().ordered
    val top = decks.filter { it.parent == null }

    fun some() = cards.shuffled(random).take(random.nextInt(1, 4)).map { it.id }

    fun media() =
        List(random.nextInt(3)) {
            val n = random.nextInt(MEDIA_FILES)
            Media(
                MediaSide.entries.random(random),
                MediaType.MP3,
                mediaFile(n).first,
                mediaFile(n).second.size,
            )
        }

    fun content(deck: DeckId): NoteContent {
        val word = "w${random.nextInt(1000)}"
        return when (random.nextInt(3)) {
            0 -> NoteContent(deck, NoteKind.BASIC, word, "b", tags = word, media = media())
            1 -> NoteContent(deck, NoteKind.REVERSED, word, "b", "h")
            else ->
                NoteContent(
                    deck,
                    NoteKind.CLOZE,
                    List(random.nextInt(1, 4)) { "[[$word$it]]" }.joinToString(" "),
                )
        }
    }
    if (decks.isEmpty()) return Command.CreateDeck("Deck")
    val deck = decks.random(random).id
    if (cards.isEmpty()) return Command.AddNote(content(deck))
    val card = cards.random(random)
    return when (random.nextInt(19)) {
        0, 1, 2, 3, 4 -> Command.Answer(card.id, Grade.entries.random(random), random.nextInt(20_000))
        5, 6 -> Command.AddNote(content(deck))
        7 -> Command.EditNote(card.id.note, content(deck))
        8 ->
            Command.EditNote(
                card.id.note,
                notes.getValue(card.id.note).content.copy(hint = "h${random.nextInt(9)}"),
            )
        9 -> Command.MoveNotes(some().map { it.note }.distinct(), deck)
        10 -> Command.SetTags(some().associate { it.note to "t${random.nextInt(3)}" })
        11 -> Command.DeleteCards(some())
        12 -> Command.SetSuspended(some(), random.nextBoolean())
        13 ->
            Command.CreateDeck(
                "Deck ${random.nextInt(100)}",
                top.randomOrNull(random)?.id?.takeIf {
                    random.nextBoolean()
                },
            )
        14 -> Command.RenameDeck(deck, "Deck ${random.nextInt(100)}")
        15 ->
            if (random.nextBoolean()) {
                Command.DeleteDeck(deck)
            } else {
                Command.SetDeckOptions(deck, DeckOptions(random.nextInt(9)))
            }
        16 ->
            Command.ChangeSettings(
                StudySettings(newPerDay = random.nextInt(9), dayStartHour = random.nextInt(6)),
            )
        17 -> Command.AddTag(some().map { it.note }.distinct(), "t${random.nextInt(3)}")
        else ->
            Command.Several(
                listOf(
                    Command.SetSuspended(listOf(card.id), true),
                    Command.SetSchedules(
                        mapOf(
                            card.id to CardState.NEW,
                        ),
                    ),
                ),
            )
    }
}

/** Every row that changed since [before] carries a stamp later than any before it. */
fun MemoryRows.assertStamped(
    before: MemoryRows,
    command: Command,
) {
    fun <K, V> Map<K, V>.changedFrom(
        old: Map<K, V>,
        stamp: (V) -> Stamp,
        content: (V) -> Any?,
    ) = forEach { (key, row) ->
        val was = old[key]
        if (was == null || content(was) != content(row)) {
            assertTrue(stamp(row) > before.clock && stamp(row) <= clock, "$command left $row unstamped")
        } else {
            assertEquals(stamp(was), stamp(row), "$command stamped $row for nothing")
        }
    }
    decks.changedFrom(before.decks, Deck::changed) { it.copy(changed = clock) }
    notes.changedFrom(before.notes, Note::changed) { it.copy(changed = clock) }
    reviews.changedFrom(before.reviews, Review::changed) { it.copy(changed = clock) }
    settings.changedFrom(before.settings, Setting::changed) { it.value }
    cards.filterKeys { it in before.cards }.changedFrom(before.cards, Card::flagsChanged) {
        listOf(it.suspended, it.removed, it.position)
    }
}

/** Everything that is kept as a copy says what its source does. */
fun MemoryRows.assertWhole(command: Command) {
    val counted =
        reviews.values
            .filter { it.counts }
            .groupingBy { it.day }
            .eachCount()
    assertEquals(counted, days, "$command")
    notes.values.forEach { note ->
        val own = cards.values.filter { it.id.note == note.id }
        note.content.places.forEach { place -> assertTrue(own.any { it.id.ord == place }, "$command") }
        own.forEach { card ->
            val latest =
                reviews.values
                    .filter {
                        it.card == card.id && !it.undone
                    }.maxByOrNull { it.answered }
            assertEquals(latest?.after ?: CardState.NEW, card.state, "$command")
            assertEquals(note.content.deck, card.deck)
            assertEquals(
                !note.deleted && !card.removed && card.id.ord in note.content.places,
                card.live,
                "$command",
            )
            if (card.live) assertEquals(SearchText.sortText(note.content, card.id.ord), card.sortText)
        }
        if (!note.deleted) assertTrue(own.any { it.live }, "$command left ${note.id} without cards")
    }
}

/** `core` has no way to make a hash. A test in `sync` holds these to the files. */
private val MEDIA_NAMES =
    listOf(
        "3c2a5c7be9399351c896816976b6ce274cf4f28ff9db6dd355ed98a79f47cc87",
        "256f02712a062357206b66bf5e7d152261efd846ca1490605417663090dc5999",
        "517e028ac8ec5c1dca19674b8f704543f56ffdfe10b62b35f3121e3f5ea02de1",
        "bf4131e5bb1179111742bf14c4a51d0cca97d643b1848c04394b2069546b17c0",
        "efc7c7b20fc0befb1af687aac36c55a05e5d1021934897a6d77d2847bf31ba30",
        "036e56320db50ef4217d73e2488f4924ba5e6c03a8497834aa5262a72579018f",
        "9de82c11132155ba71e99f1cb013dc44f425561637fac6e24fa12f52dcf03ea6",
        "8f0c772747d2bccf320dc5d6f1509049ef1caa2c620d0adbe58a6a4d3d79e950",
        "45cc5bf8dc49abd005964a03635d1b4a73f5557459051403ef169fe6704abd2b",
        "c3ee8af2a5a8b85b547eec46e3d1c430e61b7fdc82a85a8cd4423143cce88142",
        "5292526ac2b0ea7a74c65d8f8eed54ff6b27a18aa635d9f98f6c949551d70d5d",
        "060e8b2a6e328f7e644ff831517ca52b15651972de2e4f5f9b1d10e51c4443ed",
    )
