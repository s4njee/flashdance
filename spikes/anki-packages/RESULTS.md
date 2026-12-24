# S1.7 Anki packages in shared code

2026-12-21. **All three formats read in `commonMain`**, on the JVM. It compiles for iOS; it has not
run there, nor on a phone. okio opens the archive, `zstd-kmp-okio` 0.4.0 (Square) decompresses, and
the raw bundled SQLite driver reads the database.

The packages were made with Anki 26.11's own library: decks, a sub-deck, Basic, Reversed and Cloze
notes, reviews, HTML and media references. **None is a deck from daily use**; S12.3 needs the owner's.

| Package | Database inside | Read |
|---|---|---|
| Current export | `collection.anki21b`, zstd | yes |
| "Support older Anki versions" | `collection.anki21` | yes |
| Oldest layout | `collection.anki2` (the file above under the old name) | yes |

60,000 notes in a 32 MB package read in 0.8 s (new) and 1.7 s (older) with the Java heap held to
32 MB: everything streams. The database is unpacked to a file first, so an import needs that much
free disk.

## Watch for

- **Take the newest file present.** Newer packages also hold a `collection.anki2` with a single card
  that says to update Anki.
- **The `unicase` collation.** In the new format, names of decks, fields and note types use a
  collation only Anki has. Selecting works; sorting or comparing on those columns does not. Sort in
  Kotlin.
- Deck names are joined by `\u001f` in the new format and `::` in the older ones.
- The new format keeps note types and decks in tables; the older ones as JSON in the `col` row,
  which SQLite's `json_each` reads.

## Mapping for S12.3

| Anki | Flashdance |
|---|---|
| Deck `A::B::C` | Deck "A", sub-deck "B — C" |
| Note type with one template | Basic: first field front, second back, the rest joined into the note |
| Note type with two templates | Reversed if the second shows the first two fields swapped; else Basic, and reported |
| Cloze `{{c1::text::hint}}` | `[[text]]`; the hint goes to the note. Gaps that share a number become separate cards, and are reported |
| Field HTML | Text: `<br>` and `<div>` to line breaks, entities decoded, other tags dropped |
| `<img>`, `[sound:…]`, LaTeX | Dropped and reported |
| `cards.type` 0, 1 and 3, 2 | New, learning, review |
| `cards.ivl` > 0, `factor`, `lapses`, `reps` | Interval in days, ease in thousandths, lapses, reviews |
| `cards.due` for a review | Days after `col.crt`: a date |
| `cards.queue` = −1 | Suspended |
| `revlog` | Log rows: `id` is the time in milliseconds, `ease` 1–4 is grade 0–3, a negative `ivl` is seconds |
| A card studied with FSRS | Interval and due kept; ease set to the default |
