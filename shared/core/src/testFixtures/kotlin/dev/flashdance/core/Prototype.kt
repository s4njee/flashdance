@file:Suppress("ktlint:standard:max-line-length")

package dev.flashdance.core

/**
 * What the prototypes' own code gives for their 27 sample cards, taken by running the script in
 * design/artboards/Main.dc.html and Phone.dc.html. Cards are in the order of `sampleCards`.
 */
object Prototype {
    /**
     * For Again, Hard, Good and Easy: "phase step minutes interval ease lapses"; minutes are 0 for a review.
     */
    val schedules =
        listOf(
            listOf(
                "learning 1 10 2 2100 2",
                "review 0 0 14 2150 1",
                "review 0 0 28 2300 1",
                "review 0 0 36 2450 1",
            ),
            listOf(
                "learning 1 10 6 2300 1",
                "review 0 0 37 2350 0",
                "review 0 0 78 2500 0",
                "review 0 0 101 2650 0",
            ),
            listOf(
                "learning 1 10 13 2450 1",
                "review 0 0 77 2500 0",
                "review 0 0 170 2650 0",
                "review 0 0 220 2800 0",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 1 10 4 2300 1",
                "review 0 0 22 2350 0",
                "review 0 0 45 2500 0",
                "review 0 0 59 2650 0",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 1 10 2 2300 1",
                "review 0 0 11 2350 0",
                "review 0 0 23 2500 0",
                "review 0 0 29 2650 0",
            ),
            listOf(
                "learning 1 10 4 2300 1",
                "review 0 0 26 2350 0",
                "review 0 0 55 2500 0",
                "review 0 0 72 2650 0",
            ),
            listOf(
                "learning 1 10 1 1950 3",
                "review 0 0 6 2000 2",
                "review 0 0 11 2150 2",
                "review 0 0 14 2300 2",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 1 10 3 2300 1",
                "review 0 0 17 2350 0",
                "review 0 0 35 2500 0",
                "review 0 0 46 2650 0",
            ),
            listOf(
                "learning 1 10 1 1750 4",
                "review 0 0 7 1800 3",
                "review 0 0 12 1950 3",
                "review 0 0 15 2100 3",
            ),
            listOf(
                "learning 1 10 8 2300 1",
                "review 0 0 48 2350 0",
                "review 0 0 100 2500 0",
                "review 0 0 130 2650 0",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 1 10 5 2300 1",
                "review 0 0 30 2350 0",
                "review 0 0 63 2500 0",
                "review 0 0 81 2650 0",
            ),
            listOf(
                "learning 1 10 10 2400 1",
                "review 0 0 58 2450 0",
                "review 0 0 125 2600 0",
                "review 0 0 162 2750 0",
            ),
            listOf(
                "learning 1 10 18 2500 1",
                "review 0 0 108 2550 0",
                "review 0 0 243 2700 0",
                "review 0 0 316 2850 0",
            ),
            listOf(
                "learning 1 10 2 2000 2",
                "review 0 0 10 2050 1",
                "review 0 0 18 2200 1",
                "review 0 0 23 2350 1",
            ),
            listOf(
                "learning 0 1 0 2500 0",
                "learning 0 6 0 2500 0",
                "learning 1 10 0 2500 0",
                "review 0 0 4 2500 0",
            ),
            listOf(
                "learning 1 10 1 1600 5",
                "review 0 0 5 1650 4",
                "review 0 0 7 1800 4",
                "review 0 0 9 1950 4",
            ),
            listOf(
                "learning 1 10 2 2150 2",
                "review 0 0 13 2200 1",
                "review 0 0 26 2350 1",
                "review 0 0 34 2500 1",
            ),
            listOf(
                "learning 1 10 5 2300 1",
                "review 0 0 32 2350 0",
                "review 0 0 68 2500 0",
                "review 0 0 88 2650 0",
            ),
            listOf(
                "learning 1 10 1 1900 3",
                "review 0 0 8 1950 2",
                "review 0 0 15 2100 2",
                "review 0 0 19 2250 2",
            ),
            listOf(
                "learning 1 10 11 2400 1",
                "review 0 0 66 2450 0",
                "review 0 0 143 2600 0",
                "review 0 0 186 2750 0",
            ),
            listOf(
                "learning 1 10 7 2300 1",
                "review 0 0 40 2350 0",
                "review 0 0 83 2500 0",
                "review 0 0 107 2650 0",
            ),
        )

    /** The grade buttons, long and short. */
    val grades =
        listOf(
            listOf("10 minutes|10 min", "14 days|14 days", "28 days|28 days", "1.2 months|1.2 months"),
            listOf(
                "10 minutes|10 min",
                "1.2 months|1.2 months",
                "2.6 months|2.6 months",
                "3.4 months|3.4 months",
            ),
            listOf(
                "10 minutes|10 min",
                "2.6 months|2.6 months",
                "5.7 months|5.7 months",
                "7.3 months|7.3 months",
            ),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("10 minutes|10 min", "22 days|22 days", "1.5 months|1.5 months", "2 months|2 months"),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("10 minutes|10 min", "11 days|11 days", "23 days|23 days", "29 days|29 days"),
            listOf("10 minutes|10 min", "26 days|26 days", "1.8 months|1.8 months", "2.4 months|2.4 months"),
            listOf("10 minutes|10 min", "6 days|6 days", "11 days|11 days", "14 days|14 days"),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("10 minutes|10 min", "17 days|17 days", "1.2 months|1.2 months", "1.5 months|1.5 months"),
            listOf("10 minutes|10 min", "7 days|7 days", "12 days|12 days", "15 days|15 days"),
            listOf(
                "10 minutes|10 min",
                "1.6 months|1.6 months",
                "3.3 months|3.3 months",
                "4.3 months|4.3 months",
            ),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("10 minutes|10 min", "1 month|1 month", "2.1 months|2.1 months", "2.7 months|2.7 months"),
            listOf(
                "10 minutes|10 min",
                "1.9 months|1.9 months",
                "4.2 months|4.2 months",
                "5.4 months|5.4 months",
            ),
            listOf(
                "10 minutes|10 min",
                "3.6 months|3.6 months",
                "8.1 months|8.1 months",
                "10.5 months|10.5 months",
            ),
            listOf("10 minutes|10 min", "10 days|10 days", "18 days|18 days", "23 days|23 days"),
            listOf("1 minute|1 min", "6 minutes|6 min", "10 minutes|10 min", "4 days|4 days"),
            listOf("10 minutes|10 min", "5 days|5 days", "7 days|7 days", "9 days|9 days"),
            listOf("10 minutes|10 min", "13 days|13 days", "26 days|26 days", "1.1 months|1.1 months"),
            listOf(
                "10 minutes|10 min",
                "1.1 months|1.1 months",
                "2.3 months|2.3 months",
                "2.9 months|2.9 months",
            ),
            listOf("10 minutes|10 min", "8 days|8 days", "15 days|15 days", "19 days|19 days"),
            listOf(
                "10 minutes|10 min",
                "2.2 months|2.2 months",
                "4.8 months|4.8 months",
                "6.2 months|6.2 months",
            ),
            listOf(
                "10 minutes|10 min",
                "1.3 months|1.3 months",
                "2.8 months|2.8 months",
                "3.6 months|3.6 months",
            ),
        )

    val spans =
        mapOf(
            0 to "0 days",
            1 to "1 day",
            2 to "2 days",
            29 to "29 days",
            30 to "1 month",
            31 to "1 month",
            44 to "1.5 months",
            45 to "1.5 months",
            46 to "1.5 months",
            59 to "2 months",
            60 to "2 months",
            100 to "3.3 months",
            359 to "12 months",
            360 to "12 months",
            364 to "12.1 months",
            365 to "1 year",
            366 to "1 year",
            400 to "1.1 years",
            547 to "1.5 years",
            548 to "1.5 years",
            730 to "2 years",
            36500 to "100 years",
        )

    /** Browse in due order: front, deck, state, due, interval. */
    val rows =
        listOf(
            listOf("約束", "Vocabulary", "Learning", "Today", "—"),
            listOf(
                "At any moment a value can have many shared references or one mutable reference, never both.",
                "Rust",
                "Learning",
                "Today",
                "—",
            ),
            listOf("急ぐ", "Vocabulary", "New", "New", "—"),
            listOf("海", "Kanji", "New", "New", "—"),
            listOf("語", "Kanji", "New", "New", "—"),
            listOf("What does Option::take leave behind?", "Rust", "New", "New", "—"),
            listOf(
                "Which valve sits between the left atrium and left ventricle?",
                "Anatomy",
                "New",
                "New",
                "—",
            ),
            listOf("懐かしい", "Vocabulary", "Review", "Today", "12 days"),
            listOf("図書館", "Vocabulary", "Review", "Today", "1 month"),
            listOf("森", "Kanji", "Review", "Today", "9 days"),
            listOf("What does the ? operator do with an Err?", "Rust", "Review", "Today", "14 days"),
            listOf(
                "Which trait lets a type be shared by reference between threads?",
                "Rust",
                "Review",
                "Today",
                "6 days",
            ),
            listOf("Which nerve controls the diaphragm?", "Anatomy", "Review", "Today", "25 days"),
            listOf("What is the capital of Kazakhstan?", "World capitals", "Review", "Today", "4 days"),
            listOf("What is the capital of Bhutan?", "World capitals", "Review", "Today", "11 days"),
            listOf("休", "Kanji", "Review", "Tomorrow", "22 days"),
            listOf(
                "Insulin is made by the beta cells of the pancreas.",
                "Anatomy",
                "Review",
                "Tomorrow",
                "8 days",
            ),
            listOf("What is the capital of Burkina Faso?", "World capitals", "Review", "Tomorrow", "7 days"),
            listOf("明", "Kanji", "Review", "In 2 days", "5 days"),
            listOf("天気", "Vocabulary", "Review", "In 3 days", "18 days"),
            listOf("What is the capital of Slovenia?", "World capitals", "Review", "In 3 days", "27 days"),
            listOf("What is the capital of Canada?", "World capitals", "Review", "In 4 days", "1.1 months"),
            listOf(
                "Rc<T> or Arc<T>: which one can cross threads?",
                "Rust",
                "Review",
                "In 5 days",
                "1.3 months",
            ),
            listOf("What is the longest bone in the body?", "Anatomy", "Review", "In 7 days", "3 months"),
            listOf("猫", "Vocabulary", "Review", "In 9 days", "2.1 months"),
            listOf(
                "What is the capital of New Zealand?",
                "World capitals",
                "Review",
                "In 10 days",
                "1.8 months",
            ),
            listOf(
                "How many carpal bones are in one wrist?",
                "Anatomy",
                "Review",
                "In 12 days",
                "1.6 months",
            ),
        )

    /** Places in `sampleCards` for each of Browse's sort keys, ascending; descending is the reverse. */
    val sorted =
        mapOf(
            "front" to
                listOf(
                    14,
                    17,
                    19,
                    13,
                    15,
                    11,
                    22,
                    24,
                    26,
                    21,
                    25,
                    23,
                    18,
                    16,
                    12,
                    20,
                    7,
                    1,
                    4,
                    5,
                    0,
                    8,
                    6,
                    9,
                    2,
                    3,
                    10,
                ),
            "deck" to
                listOf(
                    16,
                    17,
                    18,
                    19,
                    20,
                    6,
                    7,
                    8,
                    9,
                    10,
                    11,
                    12,
                    13,
                    14,
                    15,
                    0,
                    1,
                    2,
                    3,
                    4,
                    5,
                    21,
                    22,
                    23,
                    24,
                    25,
                    26,
                ),
            "state" to
                listOf(
                    3,
                    14,
                    5,
                    9,
                    10,
                    15,
                    20,
                    0,
                    1,
                    2,
                    4,
                    6,
                    7,
                    8,
                    11,
                    12,
                    13,
                    16,
                    17,
                    18,
                    19,
                    21,
                    22,
                    23,
                    24,
                    25,
                    26,
                ),
            "due" to
                listOf(
                    3,
                    14,
                    5,
                    9,
                    10,
                    15,
                    20,
                    0,
                    1,
                    6,
                    11,
                    12,
                    16,
                    21,
                    22,
                    7,
                    19,
                    24,
                    8,
                    4,
                    23,
                    26,
                    13,
                    18,
                    2,
                    25,
                    17,
                ),
            "ivl" to
                listOf(
                    3,
                    5,
                    9,
                    10,
                    14,
                    15,
                    20,
                    21,
                    8,
                    12,
                    24,
                    19,
                    6,
                    22,
                    0,
                    11,
                    4,
                    7,
                    16,
                    23,
                    1,
                    26,
                    13,
                    17,
                    25,
                    2,
                    18,
                ),
        )

    /** Name, new, learning, review, all cards, the phone's text. */
    val decks =
        listOf(
            "Japanese|3|1|3|11|7 due",
            "Vocabulary|1|1|2|6|4 due",
            "Kanji|2|0|1|5|3 due",
            "Rust|1|1|2|5|4 due",
            "Anatomy|1|0|1|5|2 due",
            "World capitals|0|0|2|6|2 due",
        )

    /** Title, sentence and status bar for each deck's session, and its queue as places in `sampleCards`. */
    val sessions =
        mapOf(
            "all" to
                (
                    listOf(
                        "All decks is done for today",
                        "The next review is tomorrow.",
                        "New 5 · Learning 2 · Review 8",
                    ) to
                        listOf(3, 14, 0, 1, 6, 11, 12, 16, 21, 22, 5, 9, 10, 15, 20)
                ),
            "ja" to
                (
                    listOf(
                        "Japanese is done for today",
                        "The next review is tomorrow.",
                        "New 3 · Learning 1 · Review 3",
                    ) to
                        listOf(3, 0, 1, 6, 5, 9, 10)
                ),
            "jv" to
                (
                    listOf(
                        "Vocabulary is done for today",
                        "The next review is in 3 days.",
                        "New 1 · Learning 1 · Review 2",
                    ) to
                        listOf(3, 0, 1, 5)
                ),
            "jk" to
                (
                    listOf(
                        "Kanji is done for today",
                        "The next review is tomorrow.",
                        "New 2 · Learning 0 · Review 1",
                    ) to
                        listOf(6, 9, 10)
                ),
            "rs" to
                (
                    listOf(
                        "Rust is done for today",
                        "The next review is in 5 days.",
                        "New 1 · Learning 1 · Review 2",
                    ) to
                        listOf(14, 11, 12, 15)
                ),
            "an" to
                (
                    listOf(
                        "Anatomy is done for today",
                        "The next review is tomorrow.",
                        "New 1 · Learning 0 · Review 1",
                    ) to
                        listOf(16, 20)
                ),
            "wc" to
                (
                    listOf(
                        "World capitals is done for today",
                        "The next review is tomorrow.",
                        "New 0 · Learning 0 · Review 2",
                    ) to
                        listOf(21, 22)
                ),
        )

    val forecast = listOf(8, 3, 1, 2, 1, 1, 0, 1, 0, 1, 1, 0, 1, 0)
    val hardest =
        listOf(
            "What is the capital of Kazakhstan?|4|180%",
            "Which trait lets a type be shared by reference between threads?|3|195%",
            "What is the capital of Burkina Faso?|2|210%",
            "明|2|215%",
            "Insulin is made by the beta cells of the pancreas.|1|220%",
        )

    /** After studying everything: "phase interval days-until-due ease lapses" when every answer is Good. */
    val allGood =
        listOf(
            "review 28 28 2300 1",
            "review 78 78 2500 0",
            "review 64 9 2650 0",
            "review 1 1 2500 0",
            "review 18 3 2500 0",
            "review 1 1 2500 0",
            "review 23 23 2500 0",
            "review 22 1 2500 0",
            "review 5 2 2150 2",
            "review 1 1 2500 0",
            "review 1 1 2500 0",
            "review 35 35 2500 0",
            "review 12 12 1950 3",
            "review 40 5 2500 0",
            "review 1 1 2500 0",
            "review 1 1 2500 0",
            "review 63 63 2500 0",
            "review 48 12 2600 0",
            "review 90 7 2700 0",
            "review 8 1 2200 1",
            "review 1 1 2500 0",
            "review 7 7 1800 4",
            "review 26 26 2350 1",
            "review 27 3 2500 0",
            "review 7 1 2100 2",
            "review 55 10 2600 0",
            "review 33 4 2500 0",
        )

    /** The same when the n-th answer to card c, both from 1, is (7c + 3n) % 4, and Good from the fifth. */
    val mixed =
        listOf(
            "review 28 28 2300 1",
            "review 37 37 2350 0",
            "review 64 9 2650 0",
            "review 4 4 2500 0",
            "review 18 3 2500 0",
            "review 4 4 2500 0",
            "review 4 4 2300 1",
            "review 22 1 2500 0",
            "review 5 2 2150 2",
            "review 4 4 2500 0",
            "review 4 4 2500 0",
            "review 46 46 2650 0",
            "review 12 12 1950 3",
            "review 40 5 2500 0",
            "review 4 4 2500 0",
            "review 4 4 2500 0",
            "review 63 63 2500 0",
            "review 48 12 2600 0",
            "review 90 7 2700 0",
            "review 8 1 2200 1",
            "review 4 4 2500 0",
            "review 5 5 1650 4",
            "review 4 4 2150 2",
            "review 27 3 2500 0",
            "review 7 1 2100 2",
            "review 55 10 2600 0",
            "review 33 4 2500 0",
        )

    /** Week and name of each month label of the 36-week heatmap on 2026-12-21, then of the 18-week one. */
    val months36 = listOf("2 May", "7 Jun", "11 Jul", "15 Aug", "20 Sept", "24 Oct", "28 Nov", "33 Dec")
    val months18 = listOf("2 Sept", "6 Oct", "10 Nov", "15 Dec")
}
