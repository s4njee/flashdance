# S1.4 Database

2026-12-21. **Room 3.0.3 on the bundled SQLite driver is chosen; D5 is settled.** Measured on the
desktop and on an Android emulator. It compiles for iOS and has not run there. **No mid-range phone
has been measured**, so S13.1's budgets are not yet shown to hold.

The sample: 100,000 cards, 40 decks, 782,863 reviews, a 179 MB file. Times in milliseconds, median of
nine runs (first run in brackets). The machine was heavily loaded by other work (load average about
100 on 32 threads), so take them as upper bounds; the emulator shares that machine.

| | Desktop | Emulator |
|---|---|---|
| Open, with the first query | 788 | 538 |
| Deck counts | 31 (74) | 97 (630) |
| 100 due reviews of a deck | 1.5 (12) | 15 (130) |
| Browse, first 100 | 3 (9) | 11 (77) |
| Browse, 100 from row 80,000 | 27 (65) | 49 (102) |
| Search, a common word | 0.7 (4) | 15 (15) |
| Search, no match, so every card is read | 166 (238) | 187 (961) |
| Search, two Japanese characters | 7 (9) | 10 (10) |
| Reviews per day, 26 weeks | 493 (827) | 925 (1,103) |
| Answer: card and log row in one transaction, FULL | 1.6 (130) | 9 (131) |

## Found

- **Room sets `synchronous = NORMAL` with a write-ahead log**, which can lose the last commits on
  power loss. The app sets FULL when the database opens; `CollectionTest` checks that it holds.
- **Kills lose nothing.** 30 on the desktop and 6 on Android (`kill -9` while answering as fast as it
  can): `integrity_check` ok each time, card and log in step, no reported answer missing. This shows
  safety from kills, not from power loss, which no test here covers. A seventh Android round failed to
  start its writer, so it is not counted.
- **Indexes must cover the counting queries.** With `suspended` and `deleted` left out of the index,
  deck counts took 510 ms on the desktop.
- **Far pages** must find their rows in the index alone and then join; the plain query took 720 ms at
  row 80,000.
- **The heatmap needs a running total per day.** Counting it from the log takes about a second.
- **Search with `LIKE` is enough to begin with.** The worst case, reading every card, is over
  S13.1's 100 ms per keystroke here. FTS5 is in the build if a real phone needs it, but its trigram
  index only finds three characters or more, and most Japanese words are two. It could speed up long
  searches; `LIKE` has to stay for short ones.
- Ids as 16 bytes rather than text: the log dominates the file at about 200 bytes a review.
- Opening another program's SQLite file with the raw driver works (S1.7).

## Again with M1's real queries

2026-12-21, through `FlashdanceCollection`, on schema version 1: 100,000 cards, 40 decks, a 206 MB file. Median
milliseconds, on the same busy machine (load average 70–85 on 32 threads), so upper bounds again.

| | Desktop | Emulator |
|---|---|---|
| Open, with the deck list | 469 | 370 |
| Deck list | 29 | 46 |
| Statistics | 79 | 162 |
| Heatmap, 36 weeks | 2 | 13 |
| Browse, first page, by each sort key | 59–111 | 145–210 |
| Browse, a page anywhere | 17 | 30 |
| Search that finds a third of the cards | 125–132 | 161–180 |
| Search that finds nothing | 43 | 57 |
| Start a session of all decks | 70 | 103 |
| Answer, until the next card is there | 3 | 15 |
| Delete a deck of 2,554 cards / undo it | 941 / 531 | 4,407 / 3,529 |
| Back up | 1,399 | 9,585 |

S13.1 asks for 150 ms for Browse's first page and 100 ms for a keystroke. The emulator is a little over
on the widest cases; a real phone has to say. What is left is mostly reading 100,000 row numbers one by
one. If a phone is too slow, show the first page of a limited query while the whole one runs.

- **Break ties by row number, not by id.** Comparing 16-byte ids made every Browse query about four times
  slower. Row numbers give the same order, the order of adding.
- **Search from the notes, not from the cards.** Looking up each card's note took 800 ms; reading through
  the notes takes 30. SQLite has to be kept from choosing the wrong index for the join (`+c.live`).
- **Killed on the emulator** 8 times while answering through the real API: every reported answer was in
  the file, and each time a backup, which reads and checks the whole file, succeeded.

`./gradlew :shared:data:runJvm --args="$PWD/sample/flashdance.db --cards 100000"` makes the file.
`spikes/database/jvm` runs `bench <folder>`; `spikes/database/android` takes `--es do bench|answer|check`.
