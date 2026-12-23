# S1.9 Sync model and storage

2026-12-21. **The merge rules are settled. WebDAV works; Google Drive has not been probed** (it needs
the owner's Google Cloud project, S0.7).

## The simulation

Two to four simulated devices make random changes (cards, decks, reviews, deletes, undos, backups
and restores) with clocks up to an hour wrong, and sync through a storage whose listings are stale,
whose calls fail one time in eight, and whose uploads sometimes arrive although they reported
failure. At the end every device syncs twice, and then all must show the same collection, hold
every review given, and have each card on the schedule of its latest review.

`./gradlew :spikes:sync-model:installDist`, then `build/install/sync-model/bin/sync-model 1000000`:

| Rules | Runs | Problems |
|---|---|---|
| **As now in §3.7** | 1,000,000 | **none** |
| Schedule merged by its own stamp (the plan's first draft) | 20,000 | 605: a card's schedule ignores its latest review |
| A random id per card (the plan's first draft) | 20,000 | 5,448: the same card exists twice |
| A batch's content not fixed before upload | 20,000 | 5,027 disagreements, 135 lost reviews |
| "Applied up to batch n" instead of batch by batch | 20,000 | 12,177 disagreements, 21 lost reviews |
| The same device id after restoring a backup | 20,000 | 3,852 disagreements, 11 lost reviews |
| The last change to arrive wins | 20,000 | 11,058 disagreements |

The failing rows also show that the simulator can see these faults. The test in this module repeats
all of it with 3,000 runs per row.

**Two rules of the first draft were wrong**, and §3.5 and §3.7 have changed:

1. *Undo and the schedule.* A reviews a card, B reviews it, A undoes. Merging schedules by stamp let
   A's undo wipe out B's later review. A card's schedule is now whatever its latest live review
   recorded, so the log row holds the whole schedule.
2. *Card ids.* Two devices that add the same gap to a note each made a card for it. A card is now
   identified by its note and its place in it.

**Not simulated:** snapshots, removing old batches and the 90-day rule (S11.2), a device meeting a
newer format, stamps from the far future. S11.3 must add them.

## WebDAV

`spikes/storage-probe`, Ktor with the OkHttp engine, against WsgiDAV on this machine:

- All four calls work. `PUT` with `If-None-Match: *` never overwrote, and of 20 uploads at once to
  one name exactly one was accepted. A second delete answers 404, which counts as done.
- Only one server was tried. Nextcloud and one other must be, for S11.6, with that same race: a
  server may ignore `If-None-Match`, and then "never overwrites" rests on each device writing only
  under its own id.

## Google Drive, still to probe

- Sign-in on Android, iOS and desktop; the app-data folder; how stale a listing can be.
- Drive lets two files share a name, so `put` cannot rely on the name being taken. Plan on ids
  asked for in advance, or on the reader accepting two identical files.
