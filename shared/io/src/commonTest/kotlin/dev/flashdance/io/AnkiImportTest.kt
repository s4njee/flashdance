package dev.flashdance.io

import dev.flashdance.core.CardPhase
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.Grade
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteKind
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.BrowseSort
import dev.flashdance.data.CardDetails
import dev.flashdance.data.FlashdanceCollection
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import okio.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.measureTimedValue
import kotlin.uuid.Uuid

class AnkiImportTest {
    private fun TestDevices.anki(limits: AnkiLimits = AnkiLimits()) =
        AnkiImport(system, root / "scratch", media, clock, limits)

    private fun TestDevices.write(
        made: Package,
        layout: Package.Layout = Package.Layout.NEWER,
    ): Path = made.write(system, root, layout)

    private fun report(outcome: ImportOutcome<AnkiReport>) =
        assertIs<ImportOutcome.Done<AnkiReport>>(outcome, "$outcome").value

    private suspend fun FlashdanceCollection.cards(): List<CardDetails> =
        browse(BrowseQuery(sort = BrowseSort.FRONT))
            .value()
            .page(0, 1_000)
            .value()
            .sortedBy { it.card.id }

    /** The clock of the tests stands at 2026-12-21, noon. */
    private val day = LocalDate(2026, 12, 21)

    private fun Package.everyKind() {
        decks += mapOf(2L to "Languages::French::Verbs", 3L to "Rivers", 9L to "Filtered")
        types += listOf(Package.REVERSED, Package.CLOZE)
        note(
            1_700_000_000_001,
            "aller<br><b>to</b> &amp; fro",
            "to go",
            tags = " verb  french ",
            cards = listOf(card(deck = 2)),
        )
        note(1_700_000_000_002, "un", "one", "y", type = 200, cards = listOf(card(0, 2), card(1, 2)))
        note(1_700_000_000_003, "deux", "two", "", type = 200, cards = listOf(card(0, 2)))
        note(
            1_700_000_000_004,
            "The {{c2::Danube::river}} meets {{c1::Vienna}} and {{c2::Budapest}}",
            "Long",
            type = 300,
            cards = listOf(card(0, 3), card(1, 3)),
        )
        note(1_700_000_000_005, "<img src=\"flag.png\">", "Austria", cards = listOf(card(deck = 3)))
        note(1_700_000_000_006, "listen [sound:x.mp3]", "\\(x^2\\)", cards = listOf(card(deck = 3)))
    }

    @Test
    fun everyLayoutGivesTheSame() =
        devicesTest {
            val made = Package().apply { everyKind() }
            val seen =
                Package.Layout.entries.mapIndexed { n, layout ->
                    val collection = device(n + 1)
                    val file = write(made, layout)
                    val looked = report(anki().look(file, collection))
                    assertEquals(emptyList(), collection.cards(), "looking changes nothing")
                    assertEquals(looked, report(anki().import(file, collection)), "$layout")
                    assertEquals(emptyList(), system.list(root / "scratch"))
                    looked to collection.cards().map { it.note.copy(deck = anyDeck) to it.deckName }
                }
            assertEquals(1, seen.toSet().size, seen.joinToString("\n"))
            val (report, cards) = seen.first()
            val decks = mapOf("Languages / French — Verbs" to 3, "Rivers" to 2)
            assertEquals(
                AnkiReport(
                    added = 5,
                    cards = 8,
                    decks = decks,
                    empty = 1,
                    media = 1,
                    formulas = 1,
                    split = 1,
                ),
                report,
            )
            val (first) = cards.first()
            assertEquals("aller\nto & fro", first.front)
            assertEquals("to go", first.back)
            assertEquals("verb french", first.tags)
            assertEquals(
                listOf(NoteKind.BASIC, NoteKind.REVERSED, NoteKind.REVERSED, NoteKind.BASIC),
                cards.take(4).map { it.first.kind },
            )
            assertEquals("", cards[1].first.hint, "what only switches the second card on is no note")
            val cloze = cards[4].first
            assertEquals("The [[Danube]] meets [[Vienna]] and [[Budapest]]", cloze.front)
            assertEquals("river · Long", cloze.hint)
            assertEquals("x^2", cards.last().first.back)
        }

    private fun picture(n: Int) =
        "GIF89a".encodeToByteArray() + byteArrayOf(n.toByte(), 0, 1, 0) + ByteArray(n)

    private fun sound(n: Int) = "ID3".encodeToByteArray() + ByteArray(n)

    @Test
    fun picturesAndSoundsComeAlong() =
        devicesTest {
            val made = Package()
            made.media["flag & co.gif"] = picture(1)
            made.media["wo rd.mp3"] = sound(2)
            made.media["answer.gif"] = picture(3)
            made.media["film.gif"] = "\u0000\u0000\u0000 ftypisom".encodeToByteArray()
            made.media["../../evil.gif"] = picture(4)
            made.media["huge.gif"] = picture(5) + ByteArray(1_000)
            made.media["unused.gif"] = picture(6)
            made.note(1_001, "<img src=\"flag%20&amp;%20co.gif\">", "Austria")
            made.note(1_002, "word [sound:wo rd.mp3]", "Wort<img class=x src='answer.gif'>")
            made.note(
                1_003,
                "bad",
                "x <img src=film.gif><img src=huge.gif><img src=\"https://example.com/a.gif\">",
            )
            made.note(1_004, "[sound:wo rd.mp3]", "<img src=\"../../evil.gif\">")
            Package.Layout.entries.forEachIndexed { n, layout ->
                val collection = device(n + 1)
                val import = anki(AnkiLimits(file = 500))
                val looked = report(import.look(write(made, layout), collection))
                if (n == 0) assertEquals(emptyList(), collection.synced.look { media() }.filter(media::has))
                assertEquals(looked, report(import.import(write(made, layout), collection)))
                assertEquals(
                    AnkiReport(
                        added = 4,
                        cards = 4,
                        decks = mapOf("Default" to 4),
                        pictures = 3,
                        sounds = 1,
                        mediaBytes = 43,
                        media = 3,
                    ),
                    looked,
                    "$layout",
                )
                val notes = collection.cards().map { it.note }
                val sides = notes.map { note -> note.media.map { it.side to it.type } }
                assertEquals(listOf(MediaSide.FRONT to MediaType.GIF), sides[0])
                assertEquals(
                    listOf(MediaSide.FRONT to MediaType.MP3, MediaSide.BACK to MediaType.GIF),
                    sides[1],
                )
                assertEquals(emptyList(), sides[2])
                assertEquals("word" to "Wort", notes[1].front to notes[1].back)
                assertEquals("" to "", notes[3].front to notes[3].back)
                assertContentEquals(picture(1), media.read(notes[0].media.single()))
                assertTrue(collection.synced.look { media() }.all(media::has))
            }
            val names = system.listRecursively(root).map { it.name }.toList()
            assertTrue(names.none { "evil" in it || "flag" in it }, "$names")
        }

    @Test
    fun aSecondTimeBringsPicturesThatWereLeftOut() =
        devicesTest {
            val made = Package()
            made.note(
                1_001,
                "a <img src=a.gif>",
                "b",
                cards = listOf(made.card(type = 2, due = 370, ivl = 30, reps = 1)),
            )
            made.note(1_002, "<img src=a.gif>", "c")
            val collection = device(1)
            assertEquals(1, report(anki().import(write(made), collection)).added)
            val before = collection.cards().single()
            collection.run(Command.EditNote(before.card.id.note, before.note.copy(back = "mine"))).value()
            made.media["a.gif"] = picture(1)
            repeat(2) { n ->
                val report = report(anki().import(write(made), collection))
                assertEquals(Triple(1, 1, 1), Triple(report.added, report.there, report.illustrated))
                val (first, second) = collection.cards()
                assertEquals("mine" to 1, first.note.back to first.note.media.size)
                assertEquals(before.card.state, first.card.state)
                assertEquals(1, second.note.media.size)
                assertEquals(2, report(anki().import(write(made), collection)).there, "and no more")
                if (n == 0) {
                    collection.undo().value()
                    val left = collection.cards().single()
                    assertEquals("mine" to 0, left.note.back to left.note.media.size)
                }
            }
        }

    /** As decks with sounds and pictures from films are made: the words come after them, if at all. */
    private fun Package.films() {
        decks += mapOf(2L to "Films::Hear", 3L to "Films::Read")
        types +=
            Package.Type(
                400,
                "Scene",
                listOf("Number", "Sound", "Picture", "Line", "Kanji", "Meaning", "Source", "Gap", "Whole"),
                listOf(
                    "{{Sound}}<br>{{Picture}}{{Line}} {{furigana:Kanji}} <p>{{Source}}</p>" to
                        "{{FrontSide}}{{Meaning}}<br>{{kana:Kanji}}",
                    "{{Sound}} {{Gap}}" to "{{Sound}} {{Whole}} {{Picture}}",
                ),
            )
        types +=
            Package.Type(500, "Info", listOf("Number", "Text"), listOf("{{Text}}" to "{{FrontSide}}"))
        val both = listOf(card(0, 2), card(1, 3, type = 2, due = 370, ivl = 30, factor = 2300, reps = 4))

        fun scene(
            id: Long,
            line: String,
            gap: String,
            whole: String,
        ) = note(
            id,
            "$id",
            "[sound:$id.mp3]",
            "<img src=\"$id.jpg\">",
            line,
            " 犬[いぬ]が 来[く]る",
            "The dog<br>comes",
            "A film",
            gap,
            whole,
            type = 400,
            cards = both,
        )
        scene(2_001, "inu ga kuru", "inu ga ___", "inu ga kuru")
        scene(2_002, "inu da", "inu da", "inu da")
        scene(2_003, "", "", "")
        note(2_004, "4", "<p><b>Before you start</b></p>Listen first.<br>Then read.", type = 500)
        note(2_005, "5", "Only a title", type = 500)
    }

    @Test
    fun wordsAreFoundBehindSoundsAndPictures() =
        devicesTest {
            val made = Package().apply { films() }
            Package.Layout.entries.forEachIndexed { n, layout ->
                val collection = device(n + 1)
                val file = write(made, layout)
                val report = report(anki().import(file, collection))
                assertEquals(
                    AnkiReport(
                        added = 4,
                        cards = 4,
                        decks = mapOf("Films / Hear" to 2, "Films / Read" to 1, "Default" to 1),
                        empty = 2,
                        media = 4,
                        otherCards = 1,
                        hidden = 3,
                    ),
                    report,
                )
                val cards = collection.cards().associateBy { it.note.front }
                with(cards.getValue("inu ga kuru")) {
                    assertEquals("The dog\ncomes", note.back)
                    assertEquals("犬(いぬ)が来(く)る · A film", note.hint, "but not the number, which no card shows")
                    assertEquals(CardPhase.NEW, card.state.phase)
                }
                // The second card asks for something else, so it is an entry of its own, with its own past.
                with(cards.getValue("inu ga ___")) {
                    assertEquals("inu ga kuru", note.back)
                    assertEquals("Read", deckName.substringAfterLast(" / "))
                    assertEquals(30, card.state.intervalDays)
                }
                assertEquals("Listen first.\nThen read.", cards.getValue("Before you start").note.back)

                val again = report(anki().import(file, collection))
                assertEquals(0 to 4, again.added to again.there)
                collection.undo().value()
                assertEquals(emptyList(), collection.cards())
            }
        }

    /** As in decks for Japanese: the second card shows the same words twice, to be read aloud. */
    private fun Package.reading() {
        types +=
            Package.Type(
                600,
                "Scene",
                listOf("Sound", "Picture", "Lemma", "Kanji", "Spaced", "Kana", "Meaning", "Romaji", "Again"),
                listOf(
                    "{{Sound}}" to "{{Meaning}}",
                    "{{Sound}}<br>{{Picture}}{{furigana:Romaji}}" to "{{Sound}} {{Again}}",
                ),
            )
        val both = listOf(card(0), card(1, type = 2, due = 370, ivl = 30, factor = 2300, reps = 4))
        media["a.mp3"] = sound(1)
        media["a.gif"] = picture(2)

        fun scene(
            id: Long,
            vararg words: String,
        ) = note(id, "[sound:a.mp3]", "<img src=a.gif>", *words, words.last(), type = 600, cards = both)
        scene(3_001, "駅", "駅で傘を買う", "駅 で 傘 を 買う", "えき で かさ を かう", "At the station", "eki de kasa o kau")
        scene(3_002, "犬", "犬が来る", "犬 が 来る。", "いぬ が くる。", "The dog", "inu ga kuru")
        scene(3_003, "", "これは", "これ は", "これ は", "This", "kore wa")
    }

    @Test
    fun cardsWithTheSameWordsTwiceCanAskForSomethingElse() =
        devicesTest {
            val made = Package().apply { reading() }
            Package.Layout.entries.forEachIndexed { n, layout ->
                val collection = device(n + 1)
                val file = write(made, layout)
                val plain = report(anki().import(file, collection))
                assertEquals(3 to 0, plain.cards to plain.otherCards - 3, "the second cards are left out")
                val same = plain.sameSides.single()
                assertEquals(AnkiCardKind(600, 1) to 3, same.kind to same.cards)
                assertEquals(
                    listOf("Lemma", "Kanji", "Spaced", "Kana", "Meaning", "Romaji", "Again"),
                    same.fields.map { it.name },
                )
                assertEquals("駅 で 傘 を 買う", same.fields[2].example)
                // Of the fields in kanji, the one that goes word by word with the one in kana.
                assertEquals(AnkiSides(question = 4, answer = 5), same.suggested)

                val sides = mapOf(same.kind to checkNotNull(same.suggested))
                val looked = report(anki().look(file, collection, sides = sides))
                // What was imported before stays, and only the other cards come.
                assertEquals(listOf(3, 3, 0), listOf(looked.added, looked.there, looked.otherCards))
                assertEquals(plain.sameSides, looked.sameSides)
                assertEquals(looked, report(anki().import(file, collection, sides = sides)))
                val cards = collection.cards().associateBy { it.note.front }
                with(cards.getValue("駅 で 傘 を 買う")) {
                    assertEquals("えき で かさ を かう" to "eki de kasa o kau", note.back to note.hint)
                    assertEquals(
                        listOf(MediaSide.BACK to MediaType.MP3, MediaSide.BACK to MediaType.GIF),
                        note.media.map { it.side to it.type },
                        "a sound with the question would give the answer away",
                    )
                    assertEquals(30, card.state.intervalDays)
                }
                assertEquals(6, collection.cards().size)
                assertEquals(
                    0 to 6,
                    report(anki().import(file, collection, sides = sides)).let {
                        it.added to
                            it.there
                    },
                )
            }
        }

    @Test
    fun choicesThatDoNotFitThePackageAreLeftOut() =
        devicesTest {
            val file = write(Package().apply { reading() })
            val wrong = mapOf(AnkiCardKind(600, 1) to AnkiSides(1, 99), AnkiCardKind(7, 0) to AnkiSides(0, 1))
            val report = report(anki().import(file, device(1), sides = wrong))
            assertEquals(3, report.added)
        }

    @Test
    fun nothingIsSuggestedWhereNothingSpeaksForIt() =
        devicesTest {
            val made = Package()
            made.types +=
                Package.Type(700, "Say", listOf("A", "B"), listOf("{{A}}" to "{{B}}"))
            repeat(3) { made.note(4_000L + it, "say $it", "say $it", type = 700) }
            val report = report(anki().look(write(made), device(1)))
            assertEquals(listOf(null), report.sameSides.map { it.suggested })
            assertEquals(3, report.empty)
        }

    @Test
    fun cardsDeletedInAnkiAreNotMade() =
        devicesTest {
            val made = Package().apply { films() }
            made.note(
                2_006,
                "6",
                "",
                "",
                "one",
                "",
                "two",
                "",
                "three",
                "four",
                type = 400,
                cards = listOf(made.card(1, 3)),
            )
            val collection = device(1)
            anki().import(write(made), collection)
            val fronts = collection.cards().map { it.note.front }
            assertTrue("three" in fronts && "one" !in fronts, "$fronts")
        }

    private val anyDeck = DeckId(Uuid.NIL)

    @Test
    fun schedulesAndHistoryComeAlong() =
        devicesTest {
            val made =
                Package().apply {
                    // The collection began 365 days before the test's day.
                    note(1_001, "new", "x", cards = listOf(card(due = 7)))
                    note(
                        1_002,
                        "review",
                        "x",
                        cards =
                            listOf(
                                card(type = 2, due = 370, ivl = 30, factor = 2300, reps = 9, lapses = 2),
                            ),
                    )
                    note(
                        1_003,
                        "late",
                        "x",
                        cards = listOf(card(type = 2, due = 300, ivl = 5, factor = 1300, reps = 4)),
                    )
                    note(
                        1_004,
                        "learning",
                        "x",
                        cards = listOf(card(type = 1, due = 1_797_854_700, left = 1001, reps = 1)),
                    )
                    note(
                        1_005,
                        "relearning",
                        "x",
                        cards =
                            listOf(
                                card(
                                    type = 3,
                                    queue = 3,
                                    due = 366,
                                    ivl = 3,
                                    factor = 2100,
                                    reps = 8,
                                    lapses = 1,
                                    left = 1,
                                ),
                            ),
                    )
                    note(
                        1_006,
                        "suspended",
                        "x",
                        cards =
                            listOf(
                                card(type = 2, queue = -1, due = 400, ivl = 40, factor = 2500, reps = 5),
                            ),
                    )
                    note(
                        1_007,
                        "filtered",
                        "x",
                        cards =
                            listOf(
                                card(
                                    deck = 9,
                                    type = 2,
                                    due = -100_000,
                                    ivl = 12,
                                    factor = 2500,
                                    odue = 368,
                                    odid = 1,
                                ),
                            ),
                    )
                    note(
                        1_008,
                        "fsrs",
                        "x",
                        cards =
                            listOf(
                                card(
                                    type = 2,
                                    due = 380,
                                    ivl = 20,
                                    factor = 0,
                                    reps = 3,
                                    data = """{"s":20.5,"d":5.1}""",
                                ),
                            ),
                    )
                    decks[9] = "Filtered"
                    val noon = 1_797_595_200_000 // 2026-12-18T12:00:00Z
                    reviews += "$noon, 10020, 3, -600, -60, 0, 4000, 0"
                    reviews += "${noon + 600_000}, 10020, 3, 1, -600, 2500, 5000, 0"
                    reviews += "${noon + 86_400_000}, 10020, 1, -600, 1, 2300, 900000000, 1"
                    // By hand, before there was time, and from the future.
                    reviews += "${noon + 86_500_000}, 10020, 0, 5, 1, 2300, 0, 4"
                    reviews += "-5, 10020, 3, 5, 1, 2300, 0, 1"
                    reviews += "${noon + 900_000_000}, 10020, 3, 5, 1, 2300, 0, 1"
                }
            val collection = device(1)
            val file = write(made)
            assertEquals(3, report(anki().import(file, collection)).reviews)
            val cards = collection.cards().associate { it.note.front to it.card }

            fun state(front: String) = cards.getValue(front).state
            assertEquals(CardPhase.NEW, state("new").phase)
            assertEquals(7, cards.getValue("new").position)
            with(state("review")) {
                assertEquals(CardPhase.REVIEW, phase)
                assertEquals(LocalDate(2026, 12, 26), dueDate)
                assertEquals(listOf(30, 2300, 9, 2), listOf(intervalDays, ease, reps, lapses))
            }
            assertEquals(LocalDate(2026, 10, 17), state("late").dueDate)
            assertEquals(CardPhase.LEARNING, state("learning").phase)
            assertEquals(Instant.fromEpochSeconds(1_797_854_700), state("learning").dueAt)
            assertEquals(1, state("learning").step)
            assertEquals(CardPhase.LEARNING, state("relearning").phase)
            assertEquals(3, state("relearning").intervalDays)
            assertEquals(Instant.parse("2026-12-22T04:00:00Z"), state("relearning").dueAt)
            assertTrue(cards.getValue("suspended").suspended)
            assertEquals(LocalDate(2026, 12, 24), state("filtered").dueDate)
            assertEquals(2500, state("fsrs").ease)
            assertEquals(day, LocalDate(2026, 12, 21))
            assertEquals(setOf("Default"), collection.cards().map { it.deckName }.toSet())

            // And it can be studied on from there.
            val card = cards.getValue("late").id
            val after = collection.run(Command.Answer(card, Grade.GOOD, 1_000)).value()
            assertTrue(after.review!!.after.intervalDays > 5)

            val plain = device(2)
            val without = report(anki().import(file, plain, withSchedule = false))
            assertEquals(0, without.reviews)
            assertTrue(plain.cards().all { it.card.state.phase == CardPhase.NEW && !it.card.suspended })
        }

    @Test
    fun aSecondTimeAddsOnlyWhatIsNew() =
        devicesTest {
            val made = Package().apply { everyKind() }
            val collection = device(1)
            anki().import(write(made), collection)
            val edited = collection.cards().first()
            collection
                .run(Command.EditNote(edited.card.id.note, edited.note.copy(back = "mine")))
                .value()
            made.note(1_800_000_000_000, "new one", "x", cards = listOf(made.card(deck = 3)))
            val again = report(anki().import(write(made), collection))
            assertEquals(1, again.added)
            assertEquals(5, again.there)
            assertEquals(
                "mine",
                collection
                    .cards()
                    .first()
                    .note.back,
            )
            assertEquals(3, collection.synced.look { decks() }.size, "no deck twice")
        }

    @Test
    fun undoTakesTheWholeImportBack() =
        devicesTest {
            val made = Package().apply { everyKind() }
            val collection = device(1)
            collection.run(Command.CreateDeck("Rivers")).value()
            val file = write(made)
            anki().import(file, collection)
            assertEquals(8, collection.cards().size)
            assertIs<Command.Import>(collection.undo().value()!!.command)
            assertEquals(emptyList(), collection.cards())
            // The deck that was there before stays, and a new try brings all of it.
            assertEquals(5, report(anki().import(file, collection)).added)
            assertEquals(8, collection.cards().size)
        }

    private suspend fun TestDevices.outcomes(file: Path): Pair<ImportOutcome<AnkiReport>, List<CardDetails>> {
        val collection = device(1)
        val outcome = anki().import(file, collection)
        assertEquals(emptyList(), system.listOrNull(root / "scratch").orEmpty())
        return outcome to collection.cards()
    }

    private fun refuses(
        outcome: ImportOutcome<AnkiReport>,
        change: Package.() -> Unit,
    ) = devicesTest {
        val made = Package().apply { note(1_001, "a", "b") }.apply(change)
        assertEquals(outcome to emptyList(), outcomes(write(made, Package.Layout.OLDER)))
    }

    @Test
    fun aViewIsNotReadAsATable() =
        refuses(ImportOutcome.Unreadable) {
            damage += "ALTER TABLE notes RENAME TO real"
            damage +=
                "CREATE VIEW notes AS WITH RECURSIVE n(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM n) " +
                "SELECT x AS id, 'g' AS guid, 1 AS mid, '' AS tags, 'a' AS flds FROM n"
        }

    @Test
    fun computedColumnsAreRefused() =
        refuses(ImportOutcome.Unreadable) {
            damage += "ALTER TABLE cards ADD COLUMN more AS (zeroblob(900000000))"
        }

    @Test
    fun aMissingTableIsNoticed() = refuses(ImportOutcome.Unreadable) { damage += "DROP TABLE revlog" }

    @Test
    fun brokenDescriptionsAreNoticed() =
        refuses(ImportOutcome.Unreadable) { damage += "UPDATE col SET models = '{\"100\":{\"flds\":['" }

    @Test
    fun oddRowsAreLeftOut() =
        devicesTest {
            val made =
                Package().apply {
                    note(1_001, "good", "b")
                    note(1_002, "x".repeat(300_000), "too long")
                    note(1_003, "no type", "b", type = 777)
                    note(1_004, "no deck", "b", cards = listOf(card(deck = 555)))
                    note(1_005, "no cards", "b", cards = emptyList())
                    note(1_006, "one field")
                    note(
                        1_007,
                        "wild",
                        "b",
                        cards =
                            listOf(
                                card(
                                    type = 2,
                                    due = Long.MAX_VALUE,
                                    ivl = Long.MAX_VALUE,
                                    factor = -5,
                                    reps = -1,
                                ),
                            ),
                    )
                    note(-5, "before time", "b", cards = listOf(card(type = 99, queue = 99, ord = 0)))
                    damage += "UPDATE cards SET due = 'soon', ivl = NULL WHERE nid = 1001"
                    damage += "UPDATE col SET crt = -99999999999999"
                }
            val collection = device(1)
            val report = report(anki().import(write(made, Package.Layout.OLDEST), collection))
            assertEquals(4, report.added)
            assertEquals(4, report.empty)
            assertEquals(setOf("Default" to 3, "Anki" to 1), report.decks.toList().toSet())
            assertEquals(4, collection.cards().size)
        }

    @Test
    fun whatIsTooLargeIsNotUnpacked() =
        devicesTest {
            val zeros = Package.packed(ByteArray(20_000_000))
            assertTrue(zeros.size < 20_000, "${zeros.size}")
            val bomb = root / "bomb.apkg"
            system.write(bomb) { write(Package.zip(listOf("collection.anki21b" to zeros))) }
            val collection = device(1)
            val strict = AnkiLimits(database = 1_000_000)
            assertEquals(ImportOutcome.TooLarge, anki(strict).import(bomb, collection))
            // Within the limit it is unpacked, and is no database.
            assertEquals(ImportOutcome.Unreadable, anki().import(bomb, collection))

            val made = Package().apply { repeat(50) { note(1_000L + it, "a$it", "b") } }
            repeat(50) { made.reviews += "${1_700_000_000_000 + it}, 10000, 3, 1, 1, 2500, 1, 1" }
            val file = write(made)
            assertEquals(ImportOutcome.TooLarge, anki(AnkiLimits(directory = 50)).import(file, collection))
            assertEquals(ImportOutcome.TooLarge, anki(AnkiLimits(description = 20)).import(file, collection))
            assertEquals(ImportOutcome.TooLarge, anki(AnkiLimits(reviews = 20)).import(file, collection))
            assertEquals(emptyList(), collection.cards())
            assertEquals(emptyList(), system.list(root / "scratch"))
            assertEquals(50, report(anki().import(file, collection)).added)
        }

    @Test
    fun namesInThePackageAreNoPaths() =
        devicesTest {
            val database = Package().apply { note(1_001, "a", "b") }.database(system, root, false)
            val evil = "owned".encodeToByteArray()
            val names =
                listOf(
                    "../../evil.txt",
                    "/evil.txt",
                    "..\\evil.txt",
                    "a/../../evil.txt",
                    "../collection.anki21b",
                )
            val file = root / "paths.apkg"
            system.write(file) {
                write(Package.zip(names.map { it to evil } + ("collection.anki21" to database)))
            }
            val before = system.listRecursively(root).toSet()
            val collection = device(1)
            val outcome = anki().import(file, collection)
            val made = system.listRecursively(root).toSet() - before
            assertTrue(made.none { "evil" in it.name }, "$made")
            assertTrue(made.all { "device-1" in it.toString() || it.name == "scratch" }, "$made")
            assertTrue(outcome is ImportOutcome.Done || outcome == ImportOutcome.Unreadable, "$outcome")
        }

    @Test
    fun damagedFilesChangeNothing() =
        devicesTest {
            val made = Package().apply { repeat(150) { note(1_000L + it, "a$it", "b".repeat(100)) } }
            val collection = device(1)
            Package.Layout.entries.forEach { layout ->
                val whole = system.read(write(made, layout)) { readByteArray() }
                val broken = root / "broken.apkg"
                val cuts = listOf(0, 1, 21, 22, whole.size / 3, whole.size / 2, whole.size - 1)
                cuts.forEach { cut ->
                    system.write(broken) { write(whole.copyOf(cut)) }
                    assertEquals(
                        ImportOutcome.Unreadable,
                        anki().import(broken, collection),
                        "$layout cut to $cut",
                    )
                }
                // Bytes changed anywhere: read or refused, but never half.
                val random = Random(7)
                repeat(40) { round ->
                    val bent = whole.copyOf()
                    repeat(1 + round % 8) { bent[random.nextInt(bent.size)] = random.nextInt().toByte() }
                    system.write(broken) { write(bent) }
                    val (outcome, time) = measureTimedValue { anki().import(broken, collection) }
                    assertTrue(time < 20.seconds, "$layout round $round: $time")
                    if (outcome is ImportOutcome.Done && outcome.value.added > 0) {
                        collection.undo().value()
                    } else {
                        assertTrue(outcome !is ImportOutcome.Failed, "$layout round $round: $outcome")
                    }
                    assertEquals(emptyList(), collection.cards(), "$layout round $round: $outcome")
                }
            }
            assertEquals(ImportOutcome.Unreadable, anki().import(root / "nothing.apkg", collection))
            assertEquals(emptyList(), system.list(root / "scratch"))
        }

    @Test
    fun cancellingHalfwayChangesNothing() =
        devicesTest {
            val made = Package().apply { repeat(250) { note(1_000L + it, "a$it", "b") } }
            val collection = device(1)
            assertFailsWith<CancellationException> {
                anki().import(write(made), collection) {
                    if (it >
                        0.7f
                    ) {
                        throw CancellationException("enough")
                    }
                }
            }
            assertEquals(emptyList(), collection.cards())
            assertEquals(emptyList(), system.list(root / "scratch"))
        }
}
