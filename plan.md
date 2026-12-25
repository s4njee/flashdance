# Flashdance — plan

A spaced-repetition flashcard app for **iPhone, iPad, Android and the desktop (Linux, macOS,
Windows)**, written once in **Kotlin Multiplatform** with a shared **Compose Multiplatform**
interface, in a dark look that began as xxplorer's. One collection syncs between a person's devices through
storage they already have. The product and the repository are called **Flashdance**; until 2026-12-23 the
product was Recto, as the design still names it (decision D1, §4.10).

> **For agents.** This file is the single source of truth for scope, architecture and order of
> work. Start with §0, then work the milestone marked current in §4. Stories are in §5; each has an
> ID (`S3.2`), a size (S ≤ half a day, M 1–2 days, L 3–5 days) and a "done when". Out-of-scope
> ideas go to §6, not into code. Decisions that are still the owner's are in §8, each with a
> default to build on until they say otherwise.
>
> This plan replaces an earlier Rust/GPUI plan for a Linux-only app. Nothing from it was built.

---

## 0. Quick start

| What | Where |
|---|---|
| This plan | `plan.md` |
| Design reference (source of truth for look and behaviour) | The canvas "Recto flashcards", 18 artboards in three sets: **desktop** 1440 × 900 (`Main` + 4 views), **iPhone** 390 × 844 (`Phone` + 6 views), **iPad** 1194 × 834 and 834 × 1194 (`Pad` + 5 views). `Main`, `Phone` and `Pad` are complete working prototypes; the others open one of them on a given view. A copy is checked in under `design/` (S0.2, `design/README.md`). |
| Design tokens | `design/flashdance-tokens.json`: the colours and accents the artboards use, held to both the artboards and the Kotlin theme by `DesignTokensTest`. The artboards have moved on from xxplorer Dark, so `design/ds/xxplorer-dark/tokens.json` is history, not a source. |
| How to build, run and check | `AGENTS.md` |
| What the spikes measured | `spikes/<name>/RESULTS.md` |
| Where the look comes from | xxplorer's Dark theme (another project of the owner's), since restyled warmer on the canvas. Flashdance takes its Xcalibur Inter font files; it shares no code with it. |
| Milestones and exit criteria | §4 |
| Epics and stories | §5 |
| Risks and spikes | §7 |
| Decisions, open and settled | §8 |

Needed: JDK 21 and the Android SDK (platforms 35–37) with `adb`. The wrapper provides Gradle. Android and the Linux desktop app build
and run on Linux. **iOS and the macOS desktop app need a Mac with Xcode** to build, sign and ship;
CI's macOS runners cover building and testing, but device testing and store submission need one
in hand (D10).

The Linux machine on which most of what follows was tried by hand was erased on 2026-12-25: §4.12.

State on 2026-12-23: M0 to M4 are written as far as the owner's Linux machine allows, and M5 (sync) over
WebDAV: tried on the Linux desktop, an Android emulator and an iPhone simulator, on every pair of them. M5
stays open. M6 (import, export, backups) is written but for beta builds; that iPhone backups leave the cards
out is a default the owner may still change (§4.7). Every view of the design works on the Linux desktop and an
Android emulator. On iOS the app first ran on 2026-12-22, in a simulator (iOS 27.2) on the owner's Mac, and on
no real device. §4.1 to §4.7 list what is open. The repository has been public at
<https://github.com/s4njee/flashdance> since 2026-12-23, and under the MIT License since
2026-12-25, as the owner chose.

---

## 1. Product definition

### 1.1 Goal

A flashcard app to use every day in place of Anki for plain-text cards, on whatever device is to
hand: see what is due, study with a thumb or the keyboard, add and fix cards quickly, and trust
that no review is ever lost. On each device it looks and behaves like that device's Flashdance design.

"Shippable" means, concretely:

1. **No lost reviews, no lost cards.** Every answer is on disk before the next one can be given.
   A crash, a kill, the OS reclaiming the app or power loss leaves a collection that opens and
   passes an integrity check. Destructive actions can be undone, and there are automatic backups.
2. **The whole design works on every form factor.** All five views, every control and state in
   the three prototypes, at the designs' sizes and colours, with one layout per window size.
3. **Right for the input in hand.** Touch targets of at least 44 pt on phone and tablet; a full
   study session, adding cards and browsing without the pointer on the desktop, and with a
   hardware keyboard on a tablet.
4. **Fast.** With 100,000 cards, on a mid-range phone as well as the desktop (§5 E13 holds the
   budgets).
5. **The same collection on every device.** Study on the phone, add cards on the desktop. Each
   device works fully offline, and they converge when they next sync without losing a review.
6. **You can get your cards in and out.** Import from Anki packages and CSV; export to CSV and a
   documented native format.
7. **In the stores and installable.** App Store, Google Play, and desktop packages for Linux,
   macOS and Windows, with CI, tests, a privacy policy, a changelog and a user guide.

### 1.2 In scope for 1.0

Decks with one level of sub-decks; Basic, Reversed and Cloze cards with front, back, note and
tags, and since 2026-12-23 the pictures and sounds an import brings (E15); SM-2-style scheduling as the prototypes define it, with daily limits; study sessions with
undo; browse with filter, search and sort; add and edit with duplicate warning and (where the
design has room) live preview; statistics; settings; a daily reminder on phone and tablet; sync
between a person's own devices; import and export; backups; phone, tablet and desktop layouts on all five operating systems.

### 1.3 Non-goals for 1.0

- A Flashdance-run server, accounts, or anything shared between people. Sync goes through storage the
  person already has (D3); Flashdance never sees their cards.
- Live, keystroke-by-keystroke sync. Devices exchange changes when the app opens, when it closes
  and after a pause in activity.
- End-to-end encryption of synced files (D13). The sync format carries a version so it can follow.
- Rich cards: HTML, LaTeX, custom templates. A card's words are plain text in any script. Pictures and
  sounds come with an import and are shown and played (E15, moved into 1.0 by the owner on 2026-12-23), but
  adding, recording, replacing or cropping them in Flashdance is for later (§6).
- AnkiWeb sync or full Anki fidelity. Import brings text, pictures, sounds and, where asked, scheduling.
- FSRS or other schedulers. The scheduler sits behind an interface so one can be added.
- A light theme. The design is dark only; tokens stay behind one theme object so one can follow.
- Web and watch apps, home-screen widgets, a plugin API, shared decks.
- A native-looking interface per platform. Flashdance draws its own controls from the design on every
  platform; it follows each platform's conventions for navigation, system bars, back and files.

---

## 2. Design reference

### 2.1 One visual language

Every artboard uses the same tokens (`design/flashdance-tokens.json`): a warm near-black window
`bgCanvas` #040303; panels `bgApp` #0c0909 with a 1 px `borderDefault` #2f2c2c and 10 px radius;
raised surfaces and the study card `bgControl` #161414, hover #242222, selected #2e2c2c; text
`textPrimary` #fafafa, `textMuted` #aeaeae, `textFaint` #808080; links, the cloze gap and the 2 px
focus ring `link` #f29b96. Secondary buttons have a 1 px inset outline, `borderControl` #383636.

Type is Xcalibur Inter (400, 500, 600) with tabular numerals, and a Japanese fallback for card
text. Two densities. The pointer sizes below are the design's at 100 %; the desktop artboards draw
the whole interface at **85 %** of them (13 px becomes 11.05), except the study card, which stays at
100 %:

| | Pointer (desktop) | Touch (phone, tablet) |
|---|---|---|
| Body | 13 / 20 | 15 / 20; list rows and fields 17 / 24 |
| Captions | 12 | 12–13 |
| Page title | 28 / 36, weight 600 | 28 / 34 (phone), 28 / 36 (tablet), weight 600 |
| Control heights | 24, 28, 32 | 44; primary actions 50, 64, 80 or 96 |
| Rows | 28 (lists), 32–36 (tables) | 44 (sidebar), 52–64 (lists) |

Card-state colours, always beside the state's name, never alone: New #9e99f7, Learning #f2cf76,
Review #65d9eb, Suspended #808080. Accent #e5484d (red) by default, with blue #3b5cf6, purple
#9b59d0 and green #3fa94f offered. It colours primary buttons (mixed 88 % with black), progress, the
ring around today, and the line above the desktop's status bar. Charts do not use it: forecast bars
are #aeaeae.

### 2.2 Three layouts

| | **Phone** (390 × 844) | **Tablet** (1194 × 834, and 834 × 1194) | **Desktop** (1440 × 900) |
|---|---|---|---|
| **Navigation** | Bottom tab bar: Decks, Browse, Statistics, Add card. Hidden in Study and Add, which are full screen. | Sidebar 248 px: wordmark, four 44 px nav rows, "Study" list of decks with due totals. Hidden in Study. | Sidebar ~224–240 px with 28 px rows, always shown. Content panel with a 48 px header and a status bar. |
| **Decks** | Headline, stacked New/Learning/Review bar and legend, full-width "Study all" (50 px). Decks as one grouped list: 52 px rows with name, "5 due" or "Done", chevron; sub-decks indented; tap studies. Last row "New deck…" turns into a name field and "Create". Heatmap of 18 weeks. | Headline with "New deck…" and "Study all" on its line. Table: Deck, New, Learning, Review, Study button; 56 px rows. Heatmap of 36 weeks. | Header bar with the two buttons. Table adds a Cards column; 36 px rows. Inline "Deck name" form with Create and Cancel. Heatmap of 36 weeks with tooltips. |
| **Study** | Close (✕), a 6 px progress pill, Undo. The card fills the screen; Edit and Suspend sit inside its foot. "Show answer" full width, 64 px; then four grade buttons in a row, 64 px, each with its interval in short form ("10 min", "4 days"). | Header: ‹ Decks, deck name, Undo, Edit, Suspend; 3 px progress. **Landscape:** 132 px rails either side of the card for the thumbs — Again and Hard on the left, Good and Easy on the right (96 px each); before the reveal the right rail is one 204 px "Show answer". **Portrait:** an 80 px bar under the card instead. Type is larger: front 120 px for short Japanese, else 28; back 28 / 36; note 20 / 28. | Card centred, max 680 px wide, min 380 px tall. Buttons under it with their keys shown (Space, 1–4) and intervals beneath. Counts for the rest of the session in the status bar. |
| **Browse** | Title, search field (44 px), filter chips that scroll sideways. List rows 64 px: state dot, front, "Review · Vocabulary", due. Tapping a row opens a bottom sheet "Card": the card, Tags / Ease / Lapses, then Edit, Suspend, Delete (50 px), and "Done". | Two panes. Left: search, filter, 60 px rows. Right: the selected card large, its facts, the three actions. | Sortable five-column table (Front, Deck, State, Due, Interval) with a sticky header; segmented filter and search in the header; a ~320 px detail pane. |
| **Add / Edit** | Full screen: Close, title, Add. Card-type segments (44 px) with a line of help, deck chips that scroll sideways, Front, Back, Note, Tags. No preview. | The same form beside a live preview (landscape), or above it (portrait). | Form and live preview side by side; Close and Add in the header. |
| **Statistics** | Four tiles in a 2 × 2 grid, no captions. Reviews due for the next **7** days. Cards by state. Hardest cards as "front … 180 % ease". | Four tiles with captions (2 × 2 in portrait). Next **14** days. Hardest cards with lapses and ease. | The same, with Cards by state and Hardest cards side by side. |
| **Feedback and undo** | A floating message with "Undo" above the tab bar (48 px, `bgControlSelected`, radius 10, shadow). | The same, bottom right. | In the status bar. |

### 2.3 Behaviour common to all three

- **Headline:** "N cards to study today" or "Nothing left to study today". A parent deck's counts
  include its sub-decks. Zero counts are dimmed.
- **Heatmap:** 0 reviews → `heatEmpty` #1a1717; then #aeaeae mixed into `bgApp` at 16, 34, 58 and
  92 % for 1–10, 11–21, 22–32 and 33+. Today is ringed in the accent. Month labels along the top.
- **The card:** state dot and name top left, deck top right. Up to two ghost cards behind it when
  2+ and 3+ remain. Front size by content: large for short Japanese (under 8 characters with kana
  or kanji), small over 90 characters, else medium — 72 / 20 / 28 px on desktop and phone, 120 /
  28 on tablet. Cloze: the gap is a chip reading "…" until revealed. After the reveal: a divider,
  the back in weight 600, the note muted; a cloze with no note shows nothing below. The back rises
  in over 180 ms; progress eases over 200 ms; neither moves under reduced motion.
- **Grades:** Again (`danger` #f17471 text), Hard, Good (white with near-black text), Easy, each
  showing the interval it would give. Keys, wherever a keyboard exists: Space or Enter reveals, then means Good; 1–4 grade;
  Ctrl/Cmd+Z undoes.
- **Done:** "{deck} is done for today", then "The next review is tomorrow / in N days." or "There
  are no reviews scheduled.", and "Back to decks".
- **Browse:** search matches front, back, note, tags and deck name, ignoring case. Due reads
  "New", "Today", "Tomorrow", "In 5 days", "—" for suspended. Interval reads "12 days",
  "1.2 months", "1.1 years", "—". Empty: "No cards match. Try fewer words or another state."
- **Add:** valid when Front is filled and Back is filled, or for Cloze a `[[gap]]` is present.
  Duplicate warning under Front in `status-warn`: "Duplicate: {deck} already has a card with this
  text." After Add the form stays, keeps type, deck and tags, clears the rest and says "2 cards
  added to Vocabulary". After Save it returns to where the edit began. Editing offers Basic and
  Cloze only.
- **Statistics:** To study, Reviewed today, Mature cards (interval ≥ 21 days), Average ease (as a
  percentage). The first forecast bar is "Today" and includes anything overdue. Hardest cards are
  the five review cards with the lowest ease.

### 2.4 What the design leaves open

Each has a story that proposes the smallest addition in the same visual language. Where one
changes what people see, show the owner before building it out.

| # | Gap | Proposal | Story |
|---|---|---|---|
| G1 | **No Android artboards** | Built in M2. The iPhone and iPad layouts, unchanged, with Android's system behaviour: edge-to-edge, predictive back, the system's insets. No Material restyling. | S4.5, S10.6 |
| G2 | Window sizes between the three artboards (small phones, foldables, split view, resized desktop windows) | Built in M2. Width classes pick the layout (§3.4); where the deck table has less than 480 dp (more with larger text) it becomes the phone's list; the desktop window is at least 820 × 560 | S4.4 |
| G3 | Phone in landscape | Built in M2. Study uses the tablet's rails, and Edit and Suspend move from the card to the header; other views scroll | S6.3 |
| G4 | Sorting in Browse on phone and tablet | Built in M3. A sort button that stays at the right of the filter chips and opens a menu | S8.4 |
| G5 | First run: no decks, no cards | Decks says "No decks yet" and offers "New deck…". "Import…" and "Sync with another device…" join it when they exist (E12, E11) | S5.6 |
| G6 | Rename, delete, move a deck; sub-decks | Built in M2. Right click, long press, the Menu key or Shift+F10 opens a menu; what needs an answer is asked in a sheet at the bottom of a phone, in a panel in the middle elsewhere; everything is undoable | S5.4 |
| G7 | Settings, daily limits, learning steps | Built in M4. A Settings view reached from the sidebar's foot, from the foot of Decks on a phone, and with Ctrl/Cmd+comma | S10.1–S10.3 |
| G8 | Reminders on phone and tablet | Built in M4. An opt-in daily notification, "15 cards to study today"; tapping it studies all | S10.4 |
| G9 | Learning cards not yet due when nothing else is left | Built in M2. "Next card in 6 minutes" with a countdown that continues by itself | S6.8 |
| G10 | Text longer than the card | The card's body scrolls, as the phone and tablet prototypes already do | S6.1 |
| G11 | Several gaps in one cloze | One card per `[[gap]]`; the other gaps show their text | S2.2 |
| G12 | Editing a Reversed card | Built in M3. Editing changes the note, so both cards follow. An edit that would drop a studied card asks first | S7.6 |
| G13 | Selecting several cards | Built in M3. Shift/Ctrl and Ctrl+A on desktop; long press on touch, then taps, with "Select all" | S8.7 |
| G14 | Import, export, backups | Built in M6. A section in Settings, the desktop File menu, "Import…" while there are no decks, a preview before any import, and "Open with Flashdance" | E12 |
| G15 | The on-screen keyboard covering the form | Built in M3. The form scrolls the focused field into view, Add stays at the top, and a bar over the keyboard has "[[ ]]" and "Next" | S7.8 |
| G16 | Heatmap and chart values on touch (the design uses hover tooltips) | Built. Tap a cell or bar to show its value at the right of the heading. On the heatmap it stands at the right of the heading, where the artboards say "Sample history" | S5.5, S9.2 |
| G17 | Desktop window title bar | Settled on 2026-12-23: the system's title bar everywhere; on macOS it takes the colour of the canvas | S4.9 |
| G18 | Errors: collection unreadable, disk full, newer schema | An inline message in the panel and a blocking screen at start | S3.9 |
| G19 | Sync: setting it up, its state, its errors | A Sync section in Settings; a quiet status line at the sidebar's foot (in Settings on phone); a message only when something needs the person | S11.8, S11.9 |
| G21 | Pictures and sounds on cards | Eight additions and JLayer, approved by the owner on 2026-12-23; they are listed in `design/README.md` | E15 |
| G20 | A second device joining with cards already on it | One question, with the counts on each side: merge, use the synced collection, or replace it | S11.7 |

---

## 3. Technology and architecture

### 3.1 Stack

Versions are pinned in `gradle/libs.versions.toml` and bumped in their own change. As of S0.1
(2026-12-21): Kotlin 2.5.0, Compose Multiplatform 1.13.0, Android Gradle Plugin 9.5.3 with compile
SDK 37.2, Room 3.0.3, SQLite 3.50.1 (bundled driver 2.7.1), Gradle 9.9.4.

| Concern | Choice | Notes |
|---|---|---|
| Language and build | Kotlin Multiplatform, Gradle with a version catalog | Targets: `androidTarget`, `iosArm64`, `iosSimulatorArm64`, `jvm` (desktop). AGP 9 project shape: shared code in KMP library modules, the Android app in its own module. |
| Interface | Compose Multiplatform, one shared UI for all targets | Built on `foundation` with Flashdance's own small kit (E4). Material 3 is not used for the look. |
| Navigation | JetBrains' multiplatform **Navigation 3** | Changed in M2 from `navigation-compose`: the list of places is plain state that Flashdance owns (`Navigator`), saves and tests. Gives Android predictive back; the iOS back swipe works in a simulator. |
| State | Plain classes with `StateFlow`, coroutines | One-way: state down, events up. Changed in M2: no `ViewModel` library. One `FlashdanceGraph` for each process outlives activities and windows, which is what `ViewModel` is for. |
| Database | Room 3 on the bundled SQLite driver | The same SQLite build on every platform, with FTS5. Settled by S1.4 (D5). |
| Settings | DataStore Preferences (KMP) | |
| Time | kotlinx-datetime behind a `Clock` interface | |
| Files and formats | okio, kotlinx-serialization | |
| Sync | Flashdance's own change-merging engine in shared code, over a four-call storage interface; Ktor client for HTTP | First storage back ends: Google Drive's private app-data folder, and WebDAV (D3). No Flashdance server. §3.7. |
| Wiring | Constructor injection; one `FlashdanceGraph` built per platform | No DI framework. |
| Resources | Compose resources: fonts, strings with plurals, vector icons | English only in 1.0, ready to translate. |
| Tests | kotlin.test, Kotest property tests, Compose UI test, screenshot tests | Shared tests run on JVM, Android and the iOS simulator. |
| Style | ktlint, warnings as errors | detekt joins when a stable release supports this Kotlin; today only alphas of 2.0 do. |

### 3.2 Modules

```
shared/
  core/    commonMain only. Model, cloze, scheduler, queue, clock, display rules, statistics.
           No IO, no Compose, no platform code.
  data/    Room database, repositories, commands and undo, backups, settings, platform paths.
  sync/    Change batches, merge rules, snapshots, the storage interface and its back ends.
  io/      Import and export: native archive, CSV/TSV, Anki packages.
  ui/      Compose Multiplatform: tokens, kit, adaptive shell, the five views and their state.
apps/
  android/ The Android application: activity, manifest, notifications, file intents.
  desktop/ The JVM application: window, menus, packaging for Linux, macOS, Windows.
  ios/     The Xcode project: a Swift app hosting the Compose view, notifications, documents.
design/    The checked-in copy of the canvas and tokens.
```

Rules:

- `core` has no dependencies beyond the Kotlin standard library, coroutines and kotlinx-datetime.
- Only `ui` and `apps/*` depend on Compose. Platform APIs appear only in `apps/*` and in
  `expect`/`actual` declarations kept as small as possible.
- No colour, size or string literal in a view: tokens from the theme, words from resources.
- Time enters through `Clock`. No direct "now" calls in `core`.
- Anything written for one platform has a note saying what the others do instead.

### 3.3 Data flow

- The database is the source of truth and the read model. Repositories expose `Flow`s: deck
  counts, the study queue, paged Browse results, statistics. The collection is never loaded whole
  into memory; a phone must cope with 100,000 cards.
- Every change is a `Command` (answer, add, edit, delete, suspend, create deck, …) applied in one
  transaction. The rules are in `core`'s `Editor`, once, over a small store interface; the database and
  the in-memory store of the tests only keep rows. Each command returns its inverse; the last 50 inverses are the undo stack, held in
  memory and gone when the process ends.
- An answer writes the card's new state and one review-log row in the same transaction. The next
  answer is not accepted until that commit returns.
- Every command stamps the rows it touches (§3.7). Sync reads those stamps; it does not go
  through the interface or the undo stack. Changes arriving from another device are applied in
  one transaction and reach every screen through the same `Flow`s as local ones.
- A study session can be rebuilt from the database at any moment, so the OS may kill the app
  mid-session: on return the same card is showing, with only "answer shown" restored from saved
  state.

### 3.4 Adaptive layout

Two independent inputs choose what is drawn:

- **Layout**, from the window's width: *compact* (under 600 dp) → the phone design; *medium*
  (600–839 dp) → the tablet portrait design; *expanded* (840 dp and over) → the tablet landscape
  design on touch platforms, the desktop design on desktop.
- **Density**, from the platform: *touch* on Android and iOS, *pointer* on desktop. It selects the
  type sizes and control heights of §2.1.

A window under 480 dp tall keeps the phone's type and control sizes whatever its width. A phone on
its side is wide enough for the tablet's design and far too short for it (S1.1); with G3 its Study
view uses the rails at phone sizes.

Width is observed live, so rotation, split view, foldables and window resizing switch layouts
without losing state. The desktop app has a minimum window size of 820 × 560.

### 3.5 Data model

SQLite in WAL mode with `synchronous = FULL`; no foreign keys, because another device's changes arrive
in any order, a note before its deck. Schema versions and migrations
through Room, with exported schemas under version control. Room sets `synchronous = NORMAL` with a
write-ahead log, so the app sets FULL itself each time the database opens, and a test checks it.

| Table | Columns (main ones) |
|---|---|
| `decks` | id, parent_id (null or a top-level deck), name, position, new_per_day and reviews_per_day (null: the parent's or the collection's), deleted |
| `notes` | id, deck_id, kind (basic, reversed, cloze), front, back, hint (the note line under the answer), tags, search_text (derived), deleted |
| `cards` | note_id and ord (0 forward, 1 reverse, or the gap's index) together are the key; the person's own: suspended, removed (deleted while its note keeps other cards), position; derived from the note: deck_id, live, sort_text; derived from the log: phase (new, learning, review), step, interval_days, due_date (review, a calendar date), due_at (learning, UTC seconds), ease (permille), lapses, reps; derived from both: status |
| `revlog` | id, note_id, ord, answered (stamp: time and device), day (the study day it was given in), grade (0–3, or null for a schedule set by an import or a reset), phase_before, interval_before, the whole schedule after, took_ms, undone, changed (stamp) |
| `review_days` | day, reviews: a running total derived from the log |
| `settings` | key, value: the collection's study settings (limits, steps, day start) |
| `meta` | key, value (collection id, created_at, last backup) |
| `sync_state` | this device's id and clock, whether it syncs, and which install the file belongs to |
| `unsent` | which rows were changed here and have not been packed for sending; empty while sync is off |
| `sync_facts` | key, value: what was applied, sent and said, as `SyncEngine` notes it |
| `sync_held` | batches that are packed and not yet sent, and changes from too far in the future |

Notes own the text; cards own the schedule. A Basic note has one card, a Reversed note two, a
Cloze note one per gap. The interface shows cards, as the design does.

This is schema version 2, in `shared/data`; version 1 had not the last three tables. From here on every
change has a migration.

Built for sync from the first schema (§3.7): every id is a UUID (version 7) made on the device, kept
as 16 bytes. A card has no id of its own: two devices that add the same gap to a note must end up
with one card, not two (S1.9);
every row that syncs carries the stamp of its last change; deletions are kept as stamped
tombstones; the review log only grows.

Days: a "day" starts at the configured hour (default 04:00 local). A review's `due_date` is a
calendar date, so it means the same day on every device, and a review due "today" stays due until
04:00 the next morning wherever the device is.

Study settings belong to the collection: they live in `settings` and sync. Appearance, reminders
and where to sync belong to the device and live in DataStore.

Where the collection lives: Android, the app's private database directory; iOS, Application
Support; desktop, the platform's data directory (`$XDG_DATA_HOME/flashdance`,
`~/Library/Application Support/Flashdance`, `%APPDATA%\Flashdance`). Backups sit beside it.

### 3.6 Scheduler

`interface Scheduler { fun next(card: CardState, grade: Grade, now: Instant): CardState }` with one
implementation for 1.0, `Sm2`, which reproduces the prototypes' `schedule()` exactly and adds what
real use needs. It works in whole numbers, so every device gets the same answer; against the prototypes'
floating point that differs by a day in about one case in 1,600, where they round an exact half down.
Learning steps default to 1 and 10 minutes, with Hard halfway between the first and the last; ease starts at 250 %, floor 130 %, and
the table changes it in percentage points.

| Card is | Again | Hard | Good | Easy |
|---|---|---|---|---|
| New or learning, first step | first step, 1 min | same step, 6 min | second step, 10 min | review, max(4, interval + 1) days |
| Learning, last step | first step, 1 min | same step, 6 min | review, max(1, interval) days | review, max(4, interval + 1) days |
| Review (interval *i*, ease *e*) | learning at the last step (10 min); *i* ← max(1, round(0.2 *i*)); *e* − 20; lapses + 1 | *h* = max(*i* + 1, round(1.2 *i*)); *e* − 15 | *g* = max(*h* + 1, round(*i* × *e*)) | max(*g* + 1, round(*i* × *e* × 1.3)); *e* + 15 |

Additions to the prototypes (stories in E2): daily limits (20 new and 200 reviews a day by
default; a deck uses its own limit, else its parent's, else the collection's, and a limit set on a
top-level deck also caps the total of the decks inside it); queue order learning (when due) → review → new; a learning card
returns when its time arrives or, if nothing else is left, up to 20 minutes early; a deterministic
±5 % fuzz on review intervals, already included in the interval shown on each grade button (in whole
days it does nothing below 10 days); a 100-year cap; a leech mark at 8 lapses.

### 3.7 Sync

One person, several devices, each fully usable offline. Flashdance has no server: devices exchange
files through a storage location the person chooses (D3).

**Merging.**

- Every change is stamped with a hybrid logical clock (wall time, a counter, the device id), so
  stamps order the same way on every device even when their clocks disagree.
- Decks, notes and settings merge per row: the later stamp wins.
- A card's flags (suspended, position) are stamped on their own. Its schedule (state, step,
  interval, due, ease, lapses, reps) is not merged at all: it is always the one recorded by the
  card's latest review that has not been undone, so suspending on one device and reviewing on
  another both survive, and undoing one review never wipes out a later one from another device
  (S1.9). The columns in `cards` are a copy kept for speed. Imported schedules and resets are
  written as log rows too.
- A deletion is a stamped change like any other; a later change, such as an undo, brings the row
  back.
- The review log is a set. Rows are added, and an undo marks its row undone with a new stamp;
  nothing else in them changes. Every review given on every device is kept.
- A deck that still holds live notes is live, even if another device deleted it. A parent that is
  itself inside a deck is ignored, so two devices nesting decks into each other cannot make a loop.
- If the same card is reviewed on two devices before they sync, both reviews are in the log and
  the card takes its schedule from the later one. "Reviewed today" and the daily limits are
  counted from the merged log.
- Merging gives the same collection whatever order changes arrive in and however often they are
  applied. This is the property the tests prove (S11.3).

**Files.** Only whole files that are never modified, so the simplest storage works and nothing
needs locking:

```
recto/<collection-id>/
  format.json                   sync format version, and the oldest app version that may write
  devices/<device-id>/<n>.json  name, platform, last seen, cards, what it has applied; the highest n holds
  changes/<device-id>/<n>.rcz   that device's nth batch of stamped changes
  snapshots/<stamp>-<device-id>.rcz   a whole collection, for new devices and for tidying up
  snapshots/<stamp>-<device-id>.json  which batches it holds; written after it, so it is whole
```

A device uploads its own new batches and downloads the others' that it has not applied. A new
device starts from the latest snapshot. Now and then a device writes a snapshot and removes
batches that every listed device has applied. A device absent for more than 90 days is not waited for: it
merges the snapshot and then sends what it has. A snapshot is always merged and never put in place of what
is there. Deleted rows are kept as tombstones, so merging gives the same result and can lose nothing.

An `.rcz` file is gzipped lines of JSON. Every name holds the id of the device that writes it, so no two
devices ever write the same file; that matters because Apache's WebDAV does not decide fairly between two
that come at the same moment.

Three rules the simulation showed to be necessary (S1.9): a batch's content is fixed on disk before
its first upload, so a retry sends the same bytes; what was applied is remembered batch by batch,
because a stale listing can show batch 5 before batch 4; and restoring a backup gives the device a
new id, or it would reuse batch numbers it has already sent.

**Storage interface.** `list(prefix)`, `get(name)`, `put(name, bytes)` (never overwrites) and
`delete(name)`. A back end implements only these; an in-memory one drives the tests.

**When.** On opening and on returning to the app, a few seconds after the last change, at the end
of a study session, when the app goes to the background (best effort on phones), every few
minutes while a desktop window is open, and on "Sync now". Never while an answer is being
committed.

**Safety.** A backup is taken before the first merge and before a snapshot replaces local data. A
device that meets a newer sync format stops syncing and says to update. Stamps more than a day in
the future are set aside and applied once they are no longer in the future; dropping them would leave
devices disagreeing. Everything travels over TLS; what is stored is not additionally encrypted
in 1.0 (D13).

### 3.8 Pictures and sounds

**State on 2026-12-23.** Built, all of E15, for Linux, Android and iOS. Where this differs from what is written below,
this holds:

- A pack is named by the SHA-256 of its list, `media/<hash>.json` and `media/<hash>.rcm`, not by device and
  number. A number could be used again after a pack was deleted, and devices that remembered the old one then
  never sent the file. The simulation found this.
- A file goes once nothing has used it for 30 days without a break, counted from when that was first seen
  (`media/unused.txt`). Counting only deleted notes lost files that an edit had taken off a note.
- Importing a deck again gives its media to notes that have none, also where someone had taken them off.

As built, on the screens (the additions are in `design/README.md`):

- Sounds go through `SoundPlayer`: MediaPlayer on Android, AVAudioPlayer on iOS, and on the desktop JLayer for MP3
  and Java itself for WAV. **The desktop plays no AAC, FLAC or Ogg, and iOS no Ogg**; the button then says so.
- A sound that comes by itself stays silent on a muted phone; one that is pressed is heard. When a card is turned
  over and its answer has no sound, the question's goes on.
- JLayer believes what a file claims, and it throws on some damaged ones. `Mp3` skips title tags itself, leaves
  bad frames out and gives up after 200.
- JLayer is under the LGPL 2.1. It stays a jar of its own in the packages (`lib/app/jlayer-*.jar`), and Licences
  names it with the whole text. **For the release (E14): no step may merge or shrink that jar into Flashdance's own,
  and its source has to be offered along with the packages.**

Checked by hand with the real deck, 4,239 cards and 4,141 files: imported and studied in the packaged Linux app, on
the Android emulator (11 s) and on an iPhone simulator (about 40 s in a debug build); synced through a Nextcloud 32
to a second Linux copy, where every file was the same to the byte, and to the emulator, which on mobile data took
the cards and left the files until Wi-Fi was back. Linux's sound was compared with what ffmpeg makes of the same
file. By tests only: 300,000 simulated runs, damaged files, sounds other than MP3. **Open: real phones, the
iPhone's ringer switch, and Windows.** On macOS the sounds play since
2026-12-23.

Decided on 2026-12-23, before anything is released. **Changing these later means a migration on every device.**

- A file is known by the SHA-256 of its content. So it is kept once however many notes use it, two devices that
  import the same deck agree without talking, and a damaged file is told from a whole one.
- A note has a list of media: on which side (front, back, note), picture or sound, type, id, length. It is part
  of the note's row and merges with it. It is not markup in the text: search, sorting, duplicates and the form
  stay about words. The place inside the text is lost; pictures stand over the words and sounds under them.
- Files are in `media/<first two digits>/<id>` beside the collection, not in the database: a backup is a copy of
  the database, and 110 MB in each of 16 would fill a phone.
- In sync: `media/<device-id>/<n>.rcm`, a pack of files one after another of about 4 MB, and
  `media/<device-id>/<n>.json`, which lists them and is written after it. Packs are never modified. 4,152 files
  sent one by one would be 4,152 requests, and are about 28 packs. Whoever has a file that notes use and no pack
  holds sends it, so a pack may be deleted without losing anything.
- An archive with media is a zip: `collection.rcz`, as before, and `media/<id>`. One without stays an `.rcz`.
- The format of changes goes from 1 to 2, because a Flashdance that does not know media would drop them when it
  changes a note. Such a one stops and asks for an update. Files of format 1 are read as before.

---

## 4. Milestones

| | Milestone | Epics | Exit criteria |
|---|---|---|---|
| **M0** (open items in §4.1) | Foundations and spikes | E0, E1 | One screen runs on an Android phone, an iPhone and the Linux desktop from one codebase, green in CI on all targets. Every spike has a `spikes/<name>/RESULTS.md` and its risk in §7 is closed or has a chosen fallback. Store accounts exist (S0.7). |
| **M1** (open items in §4.2) | The engine, headless | E2, E3 | The prototypes' 27 sample cards can be studied to completion from a shared test, with the prototypes' intervals, on JVM, Android and the iOS simulator. Kill-during-write tests pass on all three. |
| **M2** (open items in §4.3) | Study every day (alpha) | E4, E5, E6 | The owner does a week of real daily reviews on a phone and on the desktop (separate collections until M5), with no lost review. Decks and Study match their artboards in all three layouts. |
| **M3** (open items in §4.4) | Make and manage cards | E7, E8 | Cards are added and edited on every form factor. Browse is usable at 100,000 cards on a phone. |
| **M4** (open items in §4.5) | Statistics, settings, polish | E9, E10 | All 18 artboards have a matching screen. Everything destructive can be undone. Reminders work. |
| **M5** ← current (§4.6) | Sync | E11 | Phone, tablet and desktop share one collection through each storage back end, on every pair of platforms. The simulation suite (S11.3) has run a million random interleavings without two devices disagreeing or a review going missing. The owner has used synced devices daily for two weeks. |
| **M6** (open items in §4.7) | In and out (beta) | E12, E15 | A collection exported on one device imports on another without loss, pictures and sounds included. The Tae Kim deck (AnkiWeb 911122782) imports with its text, pictures, sounds and Reading cards, can be studied on every platform, and reaches a second device over WebDAV. An Anki deck of the owner's imports with its schedule. Beta builds are on TestFlight and a Play closed test, and desktop builds download from CI. |
| **M7** | Quality | E13 | Performance budgets met on the reference devices, also with a deck full of pictures and sounds. TalkBack, VoiceOver and keyboard passes done. No known data-loss or crash bug. |
| **M8** | 1.0 | E14 | Flashdance is live on the App Store and Google Play, and signed desktop packages for Linux, macOS and Windows are attached to a tagged release with a changelog and user guide. |

### 4.1 Where M0 stands

| Story | State on 2026-12-21 |
|---|---|
| S0.1 Skeleton | Done for Android and desktop. The Xcode project is written but has never been opened. detekt waits for a stable release |
| S0.2 Design, S0.3 `AGENTS.md`, S0.5 Sample data | Done. The debug menu adds the sample cards |
| S0.4 CI | Workflow written, **never run**: needs a GitHub repository |
| S0.6 Developer loop | Debug menu and hot reload are in, and since M2 "Add sample cards" |
| S0.7 Accounts and identifiers | **The owner's, not started** |
| S1.1 One card | Emulator and Linux done. An iPhone simulator too. **Open: a real iPhone, a real Android phone** |
| S1.2 Typography, S1.8 Screenshots | Done (iOS seen in a simulator, not compared with the design picture by picture; CI's fonts unproven) |
| S1.3 Text entry | Japanese typing works in an iPhone simulator, with its own keyboard (§4.8). **Open: Android and the Linux desktop, which need a person and an input method** |
| S1.4 Database, S1.5 Long lists | Settled on the desktop and an emulator. **Open: a mid-range phone, iOS** |
| S1.6 Desktop window | Linux done, with fractional scaling since 2026-12-23 (§4.8), and macOS (§4.9). **Open: Windows** |
| S1.7 Anki packages | All three formats read on the JVM. **Open: iOS, a deck of the owner's** |
| S1.9 Sync | Merge rules settled by a million simulated runs; WebDAV works. **Open: Google Drive, which needs S0.7** |

S1.3 should close before E7 and Google Drive before E11.

### 4.2 Where M1 stands

All stories of E2 and E3 are written. Their tests pass on the JVM and on Android (`core` on its host,
`data` on an emulator), and since 2026-12-22 in an iPhone simulator on the owner's Mac, which M1's exit asks
for. One of them, `EditorTest.undoneCommandsLeaveNoTrace`, first ran past its minute on that Mac, which was
overloaded; alone it passed in 20 seconds.

| Story | State on 2026-12-21 |
|---|---|
| S2.1–S2.9 | Done. Expected values come from running the prototypes' own script |
| S3.1 Schema | Version 1, with a test that opens a file of every exported version. There is no migration yet to test |
| S3.2 Repositories, S3.4 Log, S3.6 Stamps | Done: `FlashdanceCollection` and `StudySession`. Random commands and undos leave the same rows in the database as in memory |
| S3.3 Browse | Done; at 100,000 cards near the budget on an emulator (`spikes/database/RESULTS.md`). **Open: a real phone** |
| S3.5 Crash safety | JVM: killed processes, a kill inside a change, a full disk, a folder that cannot be written. Emulator: `kill -9` by hand, and the shared crash tests, which pass in the iPhone simulator too. **Power loss is tested nowhere** |
| S3.7 Backups | Done. Since 2026-12-23 a copy is compressed to about a third; up to 16 are kept. Those made before can still be restored |
| S3.8 Settings and paths | Done. The accent, the zoom and the window's place are device settings. The one-copy lock runs on Linux. On macOS the settings and the paths were tried, and the system itself keeps to one copy. **Windows unseen** |
| S3.9 Failure surfaces | Done with M2: the blocking screen with its backup, and messages for changes that failed |

### 4.3 Where M2 stands

All stories of E4, E5 and E6 are written except the parts named below. The whole app is tested on the JVM
over a real database, and its views are held to stored images at seven sizes. By hand it was run as the
packaged Linux app and on an Android emulator (one phone).

**M2's exit is open and is the owner's**: a week of real reviews. Cards can be added
since M3; importing them waits for E12.

| Story | State on 2026-12-22 |
|---|---|
| S4.1–S4.3 Tokens, kit, icons | Done. The gallery ("Components" in the debug menu) shows the kit, but not beside crops of the design; the views were compared with rendered artboards instead (`design/render.mjs`) |
| S4.4 Shell, S4.6 Insets | Done. An iPhone simulator too, and since 2026-12-23 an Android tablet and a foldable as emulators. **Open: a real phone, an iPad** |
| S4.5 Navigation and back | Done with Android's predictive back, Escape and the iOS back swipe (simulator) |
| S4.7 Messages | Done |
| S4.8 Keys | Done |
| S4.9 Desktop window | Place, size, minimum and zoom done. macOS has its whole menu bar since 2026-12-23 (§4.9). **Open: Windows** |
| S4.10 Motion, text size | Done to 200 %, on iOS up to its largest size (simulator). Fields that are open while the size is changed keep the old one until the view is opened again |
| S5.1–S5.5 Decks | Done |
| S5.6 First run | "New deck…" only (G5) |
| S6.1–S6.8 Study | Done. **Open: how the haptic and the touch targets feel** |
| S6.9 Edit and suspend | Done; Edit with S7.6 |
| S6.10 Lifecycle | Done: rotation, a killed process, a new day. **Open: iOS, split view on a tablet** |

Decided while building:

- "All decks are done for today", where the prototypes say "All decks is done for today".
- An answer's time is counted to five minutes at most, so a phone put down does not spoil the statistics.
- Undo in Study goes back only through changes made in that session.
- The phone's tab bar grows with the system's text size up to 130 %; above that the four grades stand in
  two rows.
- Each start of the Linux package leaves a core dump from the JDK's launcher, whose helper process ends with
  "pure virtual method called" while Flashdance itself runs on (`spikes/desktop-window/RESULTS.md`). Only this
  machine's own JDK build was tried; look again with the JDK that releases are built with (S14.9).
- On Plasma under Wayland, Java 21 ignores moves and resizes, and Flashdance kept the layout it opened with.
  `PlasmaWindows.kt` sets Java right. Look again with each Java update.
- The packaged desktop app needs the module `jdk.unsupported`. Without it settings are silently not
  saved, and only in the package: try the package, not only `run`.

### 4.4 Where M3 stands

All stories of E7 and E8 are written except the parts named below. They are tested on the JVM over a real
database, held to stored images at seven sizes and compared with the artboards. By hand they were run on an
Android emulator (one phone) and as the packaged Linux app, both also with 100,000 cards.

**M3's exit is open on one point: a real mid-range phone.** On the emulator the list opens at once,
search answers as one types, and the thumb reaches any place. Its frames are drawn in software and take
about 1.3 times as long as those of Decks, which says nothing about a phone.

| Story | State on 2026-12-22 |
|---|---|
| S7.1–S7.4, S7.6, S7.7 The form, preview, adding, editing, tags | Done |
| S7.5 Cloze helper | Done, also over the iPhone's keyboard (simulator) |
| S7.8 Keyboard and unsaved changes | Done: the back gesture, the menu and closing the desktop window ask first; a draft survives a killed process. **Open: Japanese keyboards on Android and the desktop** (S1.3, which should have closed before E7) |
| S8.1–S8.7 Browse | Done. **Open: frame times on a phone; a tablet by hand** |
| S8.8 Show in Browse | Done |

Measured on the emulator, for all 100,000 cards at once: selecting them takes about 2 s, suspending 10 s,
moving 20 s, each as one change that can be undone. Before `CollectionStore.expect` let the store read
ahead and write in groups, suspending took a minute. A change that takes longer than half a second says so.

Decided while building:

- The scroll thumb is not in the design. Without one, 100,000 cards cannot be crossed on a phone.
- The form and "Show in Browse" open on top of where one was, and Close, Save and Back lead there again.
  The prototypes always went to Browse.
- Enter makes a new line in Front, Text and Back; "Next" stands in the bar over the keyboard.
- Opening the form on touch does not raise the keyboard, so the card type and deck are seen first.
- The deck chips show the decks without sub-decks, and the note's own deck if it is another.
- A cloze's preview shows the card of its first gap.
- In portrait the preview stands under the form, as in the artboard.
- In a low desktop window the card stands under the table, with its facts beside it.
- Editing a deck without changing anything is no longer written: it would have won over another device's
  real change.

### 4.5 Where M4 stands

All stories of E9 and E10 are written except the parts named below. Every view is held to stored images at
ten sizes: the seven before, a small phone (360 × 640), a large one and an Android tablet. By hand it was run
as the packaged Linux app and on an Android emulator, where a reminder was refused, allowed, delivered,
tapped, and still planned after an update and a restart.

**M4's exit is open on one point: reminders on a real phone**, an Android one whose maker may hold alarms back,
and an iPhone. In a simulator the reminder came on the second, twice, and tapping it opened "Study all".

| Story | State on 2026-12-22 |
|---|---|
| S9.1–S9.4 Statistics | Done. Weekdays are in English like the rest; the device's language comes with translations (§6) |
| S9.5 Scope | Done, as the owner decided on 2026-12-22: a picker beside the title, shown when there are two decks or more |
| S10.1 Settings | Done. Sync and Data join it with E11 and E12 |
| S10.2, S10.3 Study settings, deck options | Done |
| S10.4 Daily reminder | Done on Android and iOS. **Open: real phones** |
| S10.5 Undo | Done. After Ctrl/Cmd+Z the message names what was undone |
| S10.6 Design pass | Done with stored images; differences are in `design/README.md`. An Android tablet was looked at as an emulator. **Open: a real one** |
| S10.7 About and licences | Version, privacy and licences done. **Open: links, for which the owner needs a website** |

Decided while building:

- A setting that is typed holds from Enter, from going elsewhere, or from leaving the app. One that cannot
  be goes back to what holds. Each change can be undone, but not the accent or the reminder, which belong to
  the device and not to the collection.
- Android gives alarms without a special permission a window of an hour, or of ten minutes if they may wait
  while the device sleeps deeply. Flashdance sets one of each; the first to go off moves both to the next day.
  On the emulator the reminder came within ten seconds.
- Android counts the cards when the reminder is due. iOS cannot, so Flashdance plans the next 14 days with what
  each will hold if nothing is studied before, and again whenever the app comes or goes.
- No reminder comes while Flashdance is on the screen, or on a day with nothing to study.
- The desktop has no reminders in 1.0.
- A card that reaches the leech limit is marked in Browse beside its lapses.
- The list of licences is written by hand, with the official texts, in
  `composeResources/files/notices`. `checkNotices`, a part of `check`, fails when a library that ships is
  not in it. Skia's own parts and OpenJDK are not libraries of the build and are not checked. Flashdance's own licence
  comes first there since 2026-12-25; a test holds it to `LICENSE`.

### 4.6 Where M5 stands

The way to the owner's daily use is a small server at home, designed in [`backlog-sync.md`](backlog-sync.md) (E16),
which the owner approved on 2026-12-25. The server and what to do when it is lost (S16.1, S16.5) are built and tested in
private. Nothing is installed at home yet.

Written for WebDAV. By hand, three copies of the packaged Linux app shared a collection through Apache:
cards and reviews arrived, a card added while the server was away outlived a killed process, and cards on
both sides were merged after a backup, and one copy replaced the synced cards, which the other then said.
All of that was on one machine. The Android emulator and the Linux app then shared a collection through
Nextcloud, with reviews going both ways, and so did an iPhone simulator and the Linux app, and the Android
emulator and the iPhone simulator.

**M5's exit is open on two of its three points:**

- *Every pair of platforms, through each back end:* over WebDAV, desktop with desktop, and the Android emulator
  and an iPhone simulator with the desktop and with each other have been tried, but no real phone or tablet.
  Google Drive is not written.
- *A million interleavings:* done on 2026-12-22: a million runs on the code as it is, again after devices began
  to describe themselves more often, with no two
  devices disagreeing and no review missing. It has to be done again whenever the rules change.
- *Two weeks of daily use by the owner:* not begun.

| Story | State on 2026-12-22 |
|---|---|
| S11.1, S11.2 Batches, snapshots | Done |
| S11.3 Simulation | Done: `SimulationTest` in every `check`, `ManyRunsTest` for as many as wanted. It caught each of seven rules that were broken on purpose |
| S11.4 Runner | Done. The end of a session needs no trigger of its own: the last answer's change is sent seconds later |
| S11.5 Google Drive | **Not begun: needs the owner's Google Cloud project (S0.7)** |
| S11.6 WebDAV | Done; `WebDavServersTest` passed against Nextcloud 32 and Apache 2.4. The password is in the desktop's keyring, or else in a file only its owner can read. On Android it is encrypted with a key from the key store, tried on the emulator. On iOS it is in the keychain: in the simulator it outlived a restart and was gone after disconnecting. **Open: macOS and Windows** |
| S11.7–S11.9 Screens, state, errors | Done; differences from the design are in `design/README.md`. Tried by hand on the emulator's phone and the iPhone simulator. **Open: a real phone, and a tablet** |
| S11.10 Background | Android: a job after leaving, tried on the emulator with the app closed: it opened the collection, read the password and sent a review. **Open: when Android starts it by itself. In nine minutes it had not started a job that was ready, and the test had to ask for it.** iOS: half a minute after leaving. In the simulator, changes were sent after the app had left the screen, but the work often did not end in its half minute and iOS closed the app; nothing was lost, and the rest went on reopening. The Mac was so loaded that a background app got no processor time, so **open: the same on an idle Mac or a real iPhone.** Tried once more on a busy Mac, a review answered right before leaving was on the server two seconds later. iOS's refresh "when the system allows" is written (`IosRefresh.kt`), but the simulator refuses to plan it: **open, on an iPhone** |
| S11.11 Copied installs | Done; its tests pass on the desktop, the emulator and the iPhone simulator |
| S11.12 Changes while in use | Done. Saving a card that another device changed says so, and undo brings that back |
| S11.13 Soak | Done against Nextcloud with three desktop devices (`SoakTest`): 14 days of made-up use, with the server away, clocks set wrong and devices killed between steps. Two runs: 363 answers with 2 kills, and 342 with 12. Every confirmed answer was on every device in the end, and so was every sound. One answer in the second run was cut off by a kill before it was confirmed. **Open: phones in place of the desktop devices, and the owner's own use** |

Decided while building:

- Rows changed here are noted in a table of their own, so nothing has to look for new stamps.
- Joining always gives a device a new id. "Replace the synced cards" makes a new collection and deletes the
  old one once the new one is there; the other devices then say that the synced copy is gone.
- An install is told from its copy by the machine (Linux: `machine-id`; Android: `ANDROID_ID`; iOS: the
  vendor's id) and, except on iOS, the folder. It is only compared, and never sent.
- Only `https` addresses are taken, except on the device itself. A redirect is not followed, so that the
  password goes nowhere the person did not name.
- Setting up tries whether the server refuses to replace a file, since sync relies on it.
- A device says anew what it holds whenever its number of cards changes: the question on joining gives that
  number, and once said 0 where there were 5.
- Leaving the app starts a pass, and what the system runs in the background waits for that one and then says
  whether anything is left (`Syncing.finish`). It first took a pass under way for success, and a review could
  stay behind until Flashdance was next opened.
- Disconnecting, signing in again and removing a device go on when the view that asked is gone
  (`Syncing.toTheEnd`). Disconnecting once ended with its view: the password and the server's entry stayed.
- A device says when it was last seen with every sync, but at most once a minute: one small file written and the
  one before it deleted. It was once an hour, or once a day with nothing new, and a device that had just synced
  looked long gone. For the device in hand the list shows its own last sync.
- The buttons of a sheet stay at its foot and what is above them scrolls (`Sheet(buttons = …)`), and a problem
  scrolls into view. On an iPhone with the keyboard up, "Connect" had been pushed off the screen.
- Debug builds for Android may use plain `http` to `localhost`, for a test server through `adb reverse`.
- A sync asked for while the list of devices was being read was forgotten until the next change or the next start.
  Whoever holds the lock now sees to it afterwards (`Syncing.passIfWanted`).
- A change made in the instant after Flashdance came to the front was sometimes not sent until the next one: listening
  began after the pass. In a loop this happened about once in 100 times, and not in 800 since.
- On the desktop, letters typed into Browse's search were also taken for shortcuts: "e" opened the editor and "s"
  suspended the card at hand. Found by hand on 2026-12-23. The tests put text in without pressing keys, so one now
  presses them (`BrowseTest.lettersTypedIntoTheSearchAreNoShortcuts`).
- Known gap: two devices that both begin at the same moment in an empty place make two collections. A third
  joins the older; the other of the two has to connect again.

### 4.7 Where M6 stands

Begun on 2026-12-22. The design has nothing for it (G14); the owner approved what was added, which
`design/README.md` lists.

**M6's exit is open on two of its three points, and on real phones for the first:**

- *A collection exported on one device imports on another without loss:* tried by hand with made-up cards.
  602 cards with 1,000 reviews went from the packaged Linux app to the Android emulator and on to an iPhone
  simulator, whose own export was the same as Android's to the letter. Not on a real phone.
- *An Anki deck of the owner's:* the Tae Kim course was imported by hand on 2026-12-23, in the packaged Linux app
  and on the emulator: 2,163 of its 2,164 notes, with every word its cards show, compared with the file by a
  script. Its pictures, sounds and 2,076 Reading cards came with E15 on the same day (§3.8), on an iPhone simulator
  too. It has no reviews.
- *Anki's schedules, with simulated reviews and not a person's own:* on 2026-12-23 Anki 26.11's own code studied
  copies of that deck over 60 made-up days: 24,000 answers with SM-2, with FSRS and with a change from one to the
  other, with lapses, suspended and buried cards, a filtered deck and cards put back or moved by hand. Each was
  exported in the current and in the older format and imported on Linux and on the Android emulator. A script
  compared due days, intervals, eases, lapses, suspended cards and the reviews: 1,008, 1,052 and 1,212 studied
  cards were as in Anki, in all twelve imports. One card of each could not be compared, being the note that Flashdance
  leaves out. **The first of these imports failed:** Flashdance refused every file in Anki's current format, because
  SQLite cannot check an index in an order that only Anki knows. The made-up packages had no such index, and have
  one now. A deck that a person has studied has still not been tried; the owner has none.
- *Beta builds:* not begun. They need the owner's store accounts and a GitHub repository.

| Story | State on 2026-12-22 |
|---|---|
| S12.1 Archive | Done. 100,000 cards with 826,000 reviews came into the emulator in about a minute, with 65 MB of memory at most. **Open: the same on a real phone** |
| S12.2 CSV and TSV | Done. The sheet for exporting offers "found in Browse" while something is looked for there, as a table or an archive. Tried by hand in the packaged Linux app and on the Android emulator |
| S12.3 Anki | Written for all three formats, with decks, scheduling, reviews and cloze, and tested on the JVM, the Android emulator and the iPhone simulator with made-up packages: old and new, damaged, hostile and very large. A real deck since 2026-12-23: before that day not one of its notes would have come. The import took under 5 s and 103 MB on the emulator. **Real exports with simulated reviews** since 2026-12-23 (below). **Open: a real phone, and a deck that a person has studied** |
| S12.4 Files | Done: the system's pickers on Android and iOS, its dialogs on the desktop, macOS among them. **Open: Windows** |
| S12.5 Open with Flashdance | Done on Android, on iOS and for `flashdance file.apkg`, also while Flashdance is running. The Linux packages tell the desktop which files Flashdance opens, and so does the Mac app, tried with an Anki deck, a table and an archive. **Open: Windows** |
| S12.6 Backups | Done |
| S12.7 Device backups | **Android: off, decided by the owner on 2026-12-23**, because Settings says that Flashdance sends cards only to the sync server. The manifest has `allowBackup="false"`, and `check` fails when the merged one does not (`checkDebugNoCloudBackup`). A lost phone is restored from sync or an archive. **iOS: left out as well, as a working default that the owner has not decided on.** The app marks its whole folder as excluded at every start, so the collection, its side files, Flashdance's own backups and the device's settings are in neither an iCloud nor a computer backup. To let them in, set `IN_PHONE_BACKUPS` in `IosPlatform.kt` to true and turn `PhoneBackupTest.theAppsOwnFolderIsLeftOut` around; the mark stays on the disk, so taking the code out is not enough. A lost iPhone is restored from sync or an archive |

Decided while building:

- What a file is, is told from its content and not its name. It is copied into a folder of Flashdance's own first,
  with a limit on its size, and that folder is emptied at each start.
- An Anki package is not trusted: how much is unpacked is limited, no name inside it is ever used as a path, its
  database is checked before it is read, and a query that does not advance ends the import.
- Cards of a type that show the same words on both sides can be given other fields. Flashdance suggests them when most
  such cards bear it out: the field with kanji asks and the one with its kana answers.
- S1.7's mapping, as built: front and back are the first fields that the card's templates show **and that hold
  words in some note** of the type, or else the first two: many decks begin with a sound. What else a card shows
  goes to the note under the answer; fields that no card shows are left out and counted. A second card in the
  other direction makes the note Reversed; any other further card becomes an entry of its own. A card that only
  tells something is split after its first line. `{{furigana:…}}` becomes 漢字(かんじ). Formulas stay as their source.
  Gaps asked together become cards of their own.
- `RealPackageTest` prints what comes of any package: `-Papkg=<file>`.
- Importing the same Anki file again adds nothing.
- Restoring a backup **ends syncing** on that device: the others would otherwise bring back at once what was
  changed since. Connecting again asks which cards to keep. The cards from before stay as a backup.
- Closing a collection waits for whoever is reading it (`Doorway`). SQLite takes the whole app down when a file
  is closed under a running statement, which a restore could have done.
- An archive is the file sync calls a snapshot (`ChangeFile`), streamed, so that no whole collection is in
  memory. It is read to its end before anything is touched, and merged in one transaction.
- It merges by the later change. So **importing an old archive does not bring back what was deleted since**;
  restoring a backup does. The screens say so.
- An archive of what Browse found holds those notes with all their cards, decks and reviews. It has no settings,
  which would replace those of whoever imports it, and nothing deleted. Its name says "found cards", so that
  nobody takes it for the whole collection.
- An archive of everything holds what sync needs, so also the words of deleted notes. Leaving them out would let a merge bring those
  cards back, so the sheet for exporting says it.
- What is imported counts as changed here, so that synced devices are told.
- A CSV import is made of the ordinary commands: the rules of the Add form hold, and one Undo takes it all back.
  A row whose front is there already, in any deck and whatever its capitals, is skipped or updates that note; the
  note keeps its deck, its kind and what the file has no column for.
- `shared/io` uses SQLite in its tests, so on Android they run on a device or emulator, like those of `data`.

### 4.8 Where M7 and M8 stand

Begun on 2026-12-23 with what needs no account, device or money. **Both exits are open.** Nothing here was
tried on a real phone or on Windows; the Mac is in §4.9.

| Story | State on 2026-12-23 |
|---|---|
| S13.1 Budgets | Measured with 100,000 cards: `PERFORMANCE.md`. The emulator starts in 0.6 to 1.0 s. The Linux app takes 1.4 s since 2026-12-23, within its budget. **Open: the reference devices, a baseline profile** |
| S13.2 Screen readers | Every control has a name and a role, held by `ReachTest`. **Open: a session with TalkBack and with VoiceOver** |
| S13.3 Keyboard | Every control on the six main views is reached with Tab, held by `ReachTest` |
| S13.4 Contrast | Every pair of colours is held to 4.5 : 1 by `ContrastTest`. Two did not pass and were changed: `design/README.md`. Faint text on a row under the pointer is at 4.0 to 4.4 and was left |
| S13.5, S13.6 UI and screenshot tests | Run on the JVM, and since 2026-12-23 in CI, which passes on Linux, macOS, Windows and an Android 14 emulator. **Open: UI tests on Android and iOS** |
| S13.7 Fuzz | 1.5 million damaged archives, tables and Anki packages: no crash, no hang, and the collection was as before or took what was whole. `DamageTest` runs a few in every `check`, and on the emulator, where 4,500 more were tried |
| S13.8 Odd texts | `OddTextsTest`. Arabic and Hebrew were set as if written from the left, and are not any more |
| S13.9 Device matrix | Emulators of a phone, a tablet and a foldable, folded in the middle of a card. **Open: everything real; an iPad, whose hand test was left out at the owner's wish on 2026-12-23; Windows** |
| S13.10 Dogfood log | **Not begun: the owner's** |
| S14.1 Icon | Done: `design/icon/make.py` makes every size from the owner's picture, `design/icon/icon.jpeg`, since 2026-12-25; before, from the wordmark. **Open: store art; the icon on a real phone** |
| S14.2 Android release | Shrinking works: 10 MB instead of 23. The shrunk build imported the real deck and showed and played it; sync was not tried in it. **Open: signing, the bundle, the listing** |
| S14.3 iOS release | The privacy manifest is there. **Open: all else** |
| S14.4 Linux packages | A tarball with an installer, .deb, .rpm and an Arch package, all with the same files. CI installs, starts and removes each in a fresh Debian, Ubuntu, Fedora and Arch (§4.11). **Open: a homepage for the metadata** |
| S14.5 Other desktops | An unsigned Mac app and disk image, `./gradlew :apps:desktop:macImage` (§4.9). The same for Intel chips, and an installer and a zip for Windows, made and tried in CI (§4.11). **Open: a certificate, notarisation, and a person who uses it on Windows and on an Intel Mac** |
| S14.6 Pipeline | CI makes all desktop packages on every push to `main`, with checksums (§4.11). 0.1.0 was released by hand on 2026-12-25. **Open: a release made from a tag by CI, signing, phones, stores** |
| S14.7 Guide and privacy | `docs/user-guide.md`, and `docs/privacy.md` as a draft. **Open: a contact address, a page, pictures** |
| S14.8 Changelog | `CHANGELOG.md` |

Found while doing this:

- On iOS, leaving a field in the middle of a conversion put the words in twice: か became かか. Compose keeps
  them, and the system then inserts them into the field that was left. `OnlyOnce` in `Field.kt` drops that. Try
  without it when Compose is updated.
- Plasma tells X11 programs the screen's scale and leaves the rest to them, which Java on Linux does not see:
  at 150 % Flashdance was drawn at two thirds of its size. `Desktop.enlargement` reads what Plasma tells. It is read
  at the start only, so a change shows after a restart, and a second screen with another scale is not followed.
- SQLite's messages quote the names in a file, and Android ended the app over one with broken characters: a
  damaged Anki package closed Flashdance on the emulator, whose builds check for that. An import now makes SQLite quote
  nothing and refuses a file whose tables have other than plain names. Since 2026-12-23 a collection of Flashdance's own is
  looked at in the same way before it is opened; 150 damaged ones and three with broken names are tried in every check.
- What unpacks a file of a newer Anki package was never closed, and kept memory outside Java's for each picture
  and sound. Found when a run of damaged files took 35 GB.
- A backup is compressed only after SQLite has written and checked it, and counts only once it has been
  unpacked again and is the same. Beside it stands the list of the pictures and sounds it uses, so that tidying
  up need not unpack it. The copy kept when a backup is restored stays plain.
- **For the release:** the launcher that Arch's Java puts into the Linux package ends with "pure virtual method called"
  each time Flashdance is closed, after Flashdance itself has ended. Nothing is lost, but the system notes a crash. It is in
  Java's `libapplauncher.so`, not in Flashdance. **Settled on 2026-12-24:** packages made with Temurin's Java, which CI uses,
  end with 0 and say nothing of it, and `packaging/check.py` fails if that changes. Arch's Java also gives packages
  that need Arch's own libraries. So give out only what CI made.

### 4.9 Flashdance on the Mac

Begun on 2026-12-23, when the owner asked for it, on a Mac with an M chip and macOS 26.

`./gradlew :apps:desktop:macImage` makes `Flashdance.app` and a disk image, signed without a certificate: what that means for
opening it is in `packaging/macos/README.md`. Its menus and what the window does are in `design/README.md`.

Tried by hand in the packaged app, with a data folder of its own, the Tae Kim deck and 4,242 cards:

- the deck, a table and an archive opened as the Finder opens them, with Flashdance running and not; the import in 4 s;
- studying with pictures, and sound that comes by itself, seen in the Mac's own list of who uses the speaker;
- adding a card with Japanese text, Browse and its search, Statistics, exporting through the Mac's own dialog, a backup;
- the menus, Command with 1, N, F, Z, C, V, A, W and the comma, the full screen, closing and coming back from the Dock
  with an unfinished card, quitting with one and without.

By tests only: a real server through sync's own tests, the real keychain. **Not tried yet: setting up sync in its form,
restoring a backup, Command+W while About is in front, the trackpad, sleep and waking during a sync, VoiceOver, an
older macOS, another Mac.** Typing Japanese needs an input source that this Mac does not have. There is no light look
to follow the system with, since the design has none.

Found while doing this, and mended:

- Flashdance went on running without a window after quitting, held by the menus for while there is none.
- Control+Command+F, the full screen, also asked for the search. Keys with both are now left to the system.
- A name typed in the Mac's dialog without its ending gave a file that nothing opened.
- The keychain's tool gives back a password with a letter such as ü as a row of digits, and sync would have been
  refused by the server. It is kept in Base64 now.
- On 2026-12-24 the window took 38 s to come on the same Mac, in another network: at the start Java looked this
  computer's name up in the network, for sync's form, and waited for an answer. The name now comes from the system alone,
  on every desktop, and the window is there at once again.

The day's backup is made only once the window has been in front, so `packaging/macos/try.sh` says there is none when it runs
while the Mac's screen is locked, or while someone works in another app.

The window of the packaged app is there after 1.7 to 2.5 s with 100,000 cards, measured while the Mac was busy. **To be
measured again on a quiet one.**

### 4.10 From Recto to Flashdance

On 2026-12-23 the owner renamed the app. Names, packages, modules' packages, ids, installers and files follow. The ids
are now `dev.flashdance.app` and `dev.flashdance.app.debug`, still placeholders (D2).

**A desktop's data** is copied at the first start by `CollectionFiles.takeOver`: media, backups, settings, the
sync password, and last the collection, which gets its name only when it is whole. So a start that was interrupted is
simply repeated. Recto's folder is only read, and stays. Recto's lock is held meanwhile; if Recto is open, the person is
asked to close it. A copy is a device of its own for sync. An older schema is updated after it was copied, a newer or damaged
one is refused as always. If Flashdance has a collection, Recto's is not looked at. **On phones** another id is another
app, which cannot see Recto's files; `docs/user-guide.md` says how to move them with an archive or by sync.

Tried by hand on 2026-12-23 with test cards: on Linux with Recto open, then closed, a second start, and Recto's own files
compared before and after; on the Mac with 4,242 cards and 4,142 pictures and sounds, killed half way and started again, and
the password in the real keychain, looked at in the files only; on the Android emulator an archive that Recto
had exported. The last build of Recto and this one also took turns on one Nextcloud server and saw each
other's cards. **Not tried: Windows, the Linux keyring, the Mac app's window under its new name, moving a phone by
sync, a real phone.**

What still says Recto, on purpose. Each is a mark in files that people and other devices already have, and nobody
sees it; another name would gain nothing:

| Where | What | Why |
|---|---|---|
| `Names.ROOT` | the folder `recto/` on the server | A device with another folder would no longer find the others |
| `ChangeFile`'s first line | `{"recto":2}` in synced files and archives | Recto refuses a file without it, and archives that exist have it |
| `Backup.NAME` | `recto-<day>-…` is read, `flashdance-<day>-…` is written | Backups that came along are listed and can be restored |
| `FormerCollection`, `DataFolder.formerDesktop`, `OnlyCopy.holdFormer`, `DesktopSecrets.former` | Recto's folder, `recto.db`, `recto.lock`, the keyring entry `dev.recto.sync` | To find what comes along. They can go once nobody has Recto any more |
| Packages for Linux, macOS, Windows and iOS | `.recto`, `application/vnd.recto.archive`, `dev.recto.archive` | Archives from Recto open with Flashdance |
| `design/artboards`, the canvas's name | "Recto flashcards" | The owner's design files |
| The history of this repository | | Published history is not rewritten |

---

### 4.11 Packages from CI

Since 2026-12-24 `.github/workflows/ci.yml` makes the desktop packages on every push to `main`, and by hand, of what
has passed the tests: a tarball, .deb, .rpm and Arch package for Linux; disk images for Macs with an M and with an
Intel chip; an installer and a zip for Windows. They are artifacts of the run for 90 days, the longest there is.
Nothing is signed, and CI tags and releases nothing. When all are there, one job writes their checksums, so `SHA256SUMS` says that
the run is whole.

Each package is tried where it was made, before it is uploaded (`packaging/check.py`): installed or unpacked, started
twice with a window and a data folder that is thrown away, closed as a person would, and removed. The collection must
open, be found whole by another SQLite, and be the same the second time, with a backup beside it; the program must end
with 0; and the version, the icon, all licences and JLayer's own jar must be inside. The Linux ones run in a fresh
Debian, Ubuntu, Fedora and Arch, where only the package says what it needs. Nobody looks at the window there.

- **Macs with an Intel chip:** AndroidX's SQLite has no library for them since 2.7. The one of 2.6.2 stands in: the same
  SQLite and the same functions (`shared/data/build.gradle.kts`). Kotlin and GitHub are leaving these Macs too, so
  this package may have to end one day.
- **Windows:** the installer needs no administrator, and offers Flashdance for its own archives, not for `.apkg`, which
  it would take from Anki.
- The actions are named by commit, the token can only read, and there are no secrets.
- The first run with all eight packages was
  [51707432918](https://github.com/s4njee/flashdance/actions/runs/51707432918), of 7d235bc on 2026-12-25 (UTC). In the run before,
  GitHub lost the Intel Mac after 53 minutes and kept no log. The next one took 9 minutes, so why is not known.

**0.1.0 is released** since 2026-12-25, when the owner asked for it:
[v0.1.0](https://github.com/s4njee/flashdance/releases/tag/v0.1.0), on 7d235bc, with the files of that run and nothing for phones.
Looked at before: nothing private is in the packages; the .rpm has the .deb's files; JLayer is as its makers published it,
and the notes say where its source and Java's are. Adoptium had taken its API offline on 2026-12-24 over "a security incident",
and has said no more. So Java was made again from its release files of November: every class and native file in the
packages is the same but for labels and signatures. The files of 0.1.0 were made
before the owner chose the MIT License, and still say that none was chosen. To release the next one: a new version in
`gradle/libs.versions.toml`, a green run, its files with their checksums on a tag at that run's commit.

### 4.12 Without the first Linux machine

The owner's Linux machine was erased on 2026-12-25. Results named in this plan stand, but these ran only there and have
to be set up again elsewhere:

| What ran only there | How it runs now |
|---|---|
| Storage tests on an Android emulator | In CI, on every push (`android-storage`) |
| The app by hand on emulators of a phone, a tablet and a foldable | **Not yet.** The owner's Mac has an SDK and an Android 16 system image; an emulator of Flashdance's own has to be made there |
| The packaged Linux app by hand: windows, typing Japanese, the keyring | Packages are installed, started twice and removed in CI, where nobody looks at the window. **By hand: open** until there is a Linux desktop again |
| 100,000 cards: start, search and scrolling on Linux and on the emulator (`PERFORMANCE.md`) | `check` on any machine tests what is right, not how fast. On the Mac it was measured once (§4.9). **New numbers for Linux and Android: open**; old and new ones are not comparable |
| WebDAV against Nextcloud 32 | Against `tools/sync-server`'s Apache, on the Mac and in CI. Nextcloud can run in a container again when it matters |
| Comparing imports with Anki itself, with simulated and real collections | The owner's deck is still on the Mac. The scripts are gone and have to be written again when the importer changes |
| `check` before every push | In CI on Linux, whole. On the Mac all but the stored images: macOS draws text a little differently, and 77 tests say so. There: `./gradlew check -x :shared:ui:jvmTest` |

**The key that signed debug builds for Android is gone.** A new one makes itself with the next debug build on each
machine. An installed debug build can't be updated with it: export an archive, remove the app, install the new one,
import. No key for releases existed (D2).

---

## 5. Epics and stories

### E0 — Repository and tooling (M0)

- **S0.1 Project skeleton** (M). `git init`; Gradle wrapper, version catalog, the modules of
  §3.2 in the AGP 9 shape, the iOS Xcode project consuming the shared framework, ktlint and
  detekt, `.gitignore`, licences. *Done when* `./gradlew check` passes and an empty app starts on
  Android, the iOS simulator and the desktop.
- **S0.2 Check in the design** (S). Copy all 18 `.dc.html` files, `canvas.json` and
  `ds/xxplorer-dark/tokens.json` into `design/`, with a `design/README.md` giving the source link,
  the date copied and which prototype each artboard opens. Copy Xcalibur Inter (Regular, Medium,
  SemiBold) and its licence from xcalibur's `crates/gui/blackbird/assets/fonts`.
- **S0.3 `AGENTS.md`** (S). Working agreement: read-first list, the rules of §3.2, the checks to
  run before claiming done, how to run each target, what cannot be checked without a Mac or a
  device. `CLAUDE.md` points to it.
- **S0.4 CI** (L). GitHub Actions on push and PR. Linux runner: lint, shared tests on JVM, Android
  unit tests and a debug build, desktop tests and a Linux package. macOS runner: shared tests on
  the iOS simulator, the iOS app build, a macOS desktop package. Windows runner: a desktop
  package. Gradle and Kotlin/Native caches. *Done when* a failing shared test fails every platform
  job and a warm run takes under 20 minutes.
- **S0.5 Sample data tool** (S). A JVM command-line tool in `data` that writes a collection: the
  prototypes' 6 decks and 27 cards, or N synthetic cards with a year of review history
  (`--cards 100000`), loadable into any platform's debug build.
- **S0.6 Developer loop** (S). Compose Hot Reload for the desktop target; a debug menu to switch
  layout and density at run time and to load sample data; run configurations documented.
- **S0.7 Accounts and identifiers** (S, the owner's). Apple Developer Program and Google Play
  developer accounts; the application id and bundle id (D2); where signing keys live; a Google Cloud project whose
  sign-in screen is submitted for verification, which needs a public home page and privacy policy
  (for Drive sync, D3). Started in
  M0 because both stores have lead times, and Play requires a closed test with a minimum number of
  testers over two weeks before a new personal account may publish.

### E1 — Spikes (M0)

Throwaway code under `spikes/`, each ending in `RESULTS.md` with what was measured and the
decision taken.

- **S1.1 One card, three platforms** (M). The study card with tokens and fonts on an Android
  phone, an iPhone and the Linux desktop. *Done when* photographs of all three sit beside the
  Phone and Main artboards and the differences are listed.
- **S1.2 Card typography** (M). Centred, wrapped text at 20, 28, 72 and 120 px: Latin, Japanese,
  mixed lines, a 600-character front. Decide the Japanese fallback per platform (D6); how to
  approximate `text-wrap: balance`; how the cloze chip sits inline in wrapped text.
- **S1.3 Text entry and input methods** (M). Typing Japanese into the form's fields: fcitx5 on KDE
  Wayland (and whether the desktop app should run on the JetBrains Runtime's Wayland toolkit or
  XWayland), macOS and Windows input methods, the iOS and Android Japanese keyboards. *Done when*
  懐かしい can be typed and saved on all five, or what fails is recorded with a fallback.
- **S1.4 Database** (M). Room on the bundled SQLite driver on all three targets: WAL with
  `synchronous = FULL`; kill tests; time to open, count, page and search 100,000 cards on a
  mid-range phone; whether FTS5 is available; opening a foreign SQLite file with the raw driver.
  *Done when* D5 is settled with numbers.
- **S1.5 Long lists** (S). Browse over 100,000 cards: a paged lazy list on a phone, and on desktop
  a table with a sticky header and keyboard selection. Measure scroll smoothness and memory.
- **S1.6 Desktop window** (M). On Linux (KWin Wayland, fractional scaling), macOS and Windows:
  title bar options (G17), cold-start time with a bundled runtime, package size, and how the app
  behaves when a second copy is launched.
- **S1.7 Anki packages in shared code** (M). Read three real `.apkg` files (old
  `collection.anki2`, `anki21`, and the zstd-compressed `anki21b`) on JVM and iOS: unzip, read the
  SQLite inside with the raw driver, decompress zstd. Record memory on a phone for a 50 MB
  package, and the mapping table for S12.3.
- **S1.8 Screenshot tests** (S). Render a screen at the four artboard sizes (390 × 844,
  1194 × 834, 834 × 1194, 1440 × 900) from a JVM test and compare against a stored image in CI.
- **S1.9 Sync model and storage** (L). A JVM prototype of §3.7's merge rules, with simulated
  devices exchanging batches in random order, with drops and repeats, until it converges every
  time or shows where the rules must change. Separately, a probe of each storage back end from all
  three targets: Google sign-in on Android, iOS and desktop; listing and uploading in the app-data
  folder; how stale a listing can be; the same against a WebDAV server. *Done when* the merge
  rules are settled and both back ends are confirmed or replaced (D3).

### E2 — Core model and scheduling (M1) — `shared/core`

- **S2.1 Model types** (S). `Deck`, `Note`, `Card`, `CardState`, `Grade`, ids, the deck tree with
  one level of nesting, tag normalisation.
- **S2.2 Cloze** (S). Parse `[[gap]]` syntax into segments; one card per gap; render a card's
  segments hidden or revealed; reject empty and nested gaps. *Done when* property tests show
  parse → render round-trips any text.
- **S2.3 SM-2 scheduler** (M). The table in §3.6 behind `Scheduler`. *Done when* a golden test
  reproduces the prototypes' `schedule()` for all 27 sample cards × 4 grades, and property tests
  hold: intervals never shrink on Hard, Good or Easy; ease stays ≥ 130 %; Again on a review card
  always adds a lapse.
- **S2.4 Clock and days** (S). `Clock`; day number from local time and the day-start hour;
  behaviour across DST changes and timezone moves defined and tested.
- **S2.5 Queue** (M). Build a session for a deck (with its sub-decks) or all decks: order, daily
  limits with overrides, learn-ahead, re-insertion of learning cards by due time, counts per
  state, progress percentage as the design computes it.
- **S2.6 Fuzz, cap, leeches** (S). Deterministic fuzz seeded by card id and repetition count;
  interval cap; leech flag at the lapse threshold.
- **S2.7 Display rules** (S). Pure functions for everything the designs phrase: interval spans in
  long ("10 minutes", "1.2 months") and short ("10 min") forms, due text, ease as a percentage,
  front size class, headline and done-screen sentences, "5 due" / "Done". *Done when* the strings
  equal the three prototypes' for the sample data.
- **S2.8 Statistics** (M). Counts by state, due forecast for 7 and 14 days, mature count, average
  ease, hardest five, reviews per day for 18 and 36 weeks, reviewed today.
- **S2.9 Commands and inverses** (M). The `Command` type of §3.3 and the inverse of each, against
  an in-memory store. *Done when* property tests show apply-then-undo restores the store for
  random command sequences.

### E3 — Storage (M1) — `shared/data`

- **S3.1 Schema and migrations** (M). The tables of §3.5, exported schemas, a migration test per
  version, refusal to open a newer schema with a clear message.
- **S3.2 Repositories** (M). Flows for deck counts, the queue, statistics; reviews per day kept as a
  running total, because counting them from a year's log takes about a second (S1.4); persistence of each
  `Command` in one transaction; typed errors, never crashes.
- **S3.3 Browse queries** (M). Filter by state, search over `search_text`, the five sort keys with
  a stable tie-break. A query keeps only the row numbers it found, in order, so scrolling never searches
  or sorts again. *Done when* a search over 100,000 cards returns its first
  page within the budget of S13.1 on the reference phone.
- **S3.4 Review log** (S). One row per answer, written with the card update and holding the schedule
  it led to; an undone answer marks its row, and the card takes the schedule of the latest row left.
- **S3.5 Crash safety** (M). Tests that kill the process between and during transactions on JVM,
  Android and the iOS simulator; disk-full and read-only cases on JVM. *Done when* every case
  reopens with `integrity_check` ok and at most the in-flight command missing.
- **S3.6 Change stamps** (M). UUID ids; the hybrid logical clock; a stamp on every row that syncs
  and on a card's flags, maintained by the repositories; stamped tombstones; a collection id
  and a device id (§3.5, §3.7). No sync code yet. *Done when* a test shows every command stamps
  every row it touches, and that an undo's stamp is later than the change it reverses.
- **S3.7 Backups** (M). A consistent copy on the first launch of each day and before every import
  and migration; keep 7 daily and 4 weekly; restore replaces the collection after confirmation and
  keeps the replaced file.
- **S3.8 Settings and platform paths** (S). Study settings in the database, device settings in
  DataStore; where the collection,
  backups and logs live on each platform (§3.5); the desktop app refuses a second copy and raises
  the first.
- **S3.9 Failure surfaces** (S). Unreadable, newer-schema and disk-full each have a message that
  says what happened and what to do (G18).

### E4 — Design system and adaptive shell (M2) — `shared/ui`

- **S4.1 Tokens and type** (M). The colours are in place from M0, with the test that fails when they
  drift from the artboards. Add type, spacing and control sizes the same way; the two densities of §2.1; font loading; a `FlashdanceTheme` that carries palette,
  type, density and accent.
- **S4.2 The kit** (L). Button (default, primary, quiet, destructive text; every height the
  designs use; disabled), text field and text area, segmented control, chip, list row, table
  header, state dot, card surface, progress bar, meter bar, bottom sheet, floating message, menu.
  Each with hover, pressed, focused and disabled states, and at least 44 pt of touch area in touch
  density. *Done when* a gallery screen shows each beside a crop of its design and has screenshot
  tests.
- **S4.3 Icons and wordmark** (S). The design's line icons (decks, browse, statistics, add, close,
  chevrons) and the stacked-cards wordmark as vector resources.
- **S4.4 Adaptive shell** (L). The three navigation frames — tab bar, tablet sidebar, desktop
  sidebar with panel and status bar — chosen by §3.4, switching live with state kept (G2).
- **S4.5 Navigation and back** (M). The five destinations plus Study and the card sheet;
  per-destination state kept (Browse keeps query, filter, sort, selection); Android predictive
  back, the iOS back swipe, Escape on desktop; Study and Add hide the tab bar and sidebar as
  designed (G1).
- **S4.6 Insets** (S). Status bar, home indicator, navigation bar, display cut-outs and the
  on-screen keyboard on Android and iOS, matching the designs' top and bottom padding.
- **S4.7 Feedback and undo surface** (S). The floating message on touch and the status-bar message
  on desktop, each with Undo, placed as designed; it never covers the grade buttons.
- **S4.8 Keys, focus and pointer** (M). Shared key handling for desktop and hardware keyboards on
  tablets: the study keys, Ctrl/Cmd+1–4 for navigation, N for add, F for search, Z for undo, comma
  for settings; a visible focus ring; hover states and the right cursor where there is a pointer.
- **S4.9 Desktop window** (M). Title bar per S1.6 (G17), remembered size and position, minimum
  size, a menu bar with File, Edit, View and Help, zoom with Ctrl/Cmd +/−/0.
- **S4.10 Motion and text size** (S). The two transitions of §2.3; reduced motion from each
  platform's setting; the system's text-size setting scales interface text without breaking any
  screen up to 200 %.

### E5 — Decks (M2)

- **S5.1 Today summary** (S). Headline, stacked bar, legend, and "Study all" in each layout's
  place and size.
- **S5.2 Deck list for phone** (M). The grouped list with indented sub-decks, "N due" or "Done",
  chevrons; tap studies.
- **S5.3 Deck table for tablet and desktop** (M). Columns per layout (Cards on desktop only),
  dimmed zeros, Study / Done buttons, parents summing children.
- **S5.4 New deck and deck management** (M). The inline name form in each layout (phone: the last
  row becomes the field); a context or long-press menu with New sub-deck…, Rename…, Move to…,
  Deck options…, Delete… (says how many cards; undoable) (G6).
- **S5.5 Review heatmap** (M). 18 weeks on phone, 36 elsewhere; month labels, four levels,
  today's ring; tooltip on hover, value on tap (G16); a text alternative for screen readers.
- **S5.6 First run** (S). With no decks: an empty state offering "New deck…", "Import…" and
  "Sync with another device…" (G5).

### E6 — Study (M2)

- **S6.1 The card** (L). One composable for every layout: ghost stack, state and deck line, Basic
  and Cloze faces at each layout's sizes, the reveal with back and note, a scrolling body for long
  text (G10). Reused by Browse, the sheet and the Add preview.
- **S6.2 Phone layout** (M). Close, progress pill, Undo; Edit and Suspend in the card's foot;
  full-width "Show answer"; four grade buttons with short intervals.
- **S6.3 Tablet layouts** (M). Header and 3 px progress; landscape rails with the two-then-two
  split and the tall "Show answer"; the portrait bar; the sidebar hidden. Phones in landscape use
  the rails (G3).
- **S6.4 Desktop layout** (M). The centred card, buttons with key hints and intervals, session
  counts in the status bar.
- **S6.5 Answering** (M). Reveal, grade, the answer command, the next card within a frame; a light
  haptic on phone when a grade is given.
- **S6.6 Keyboard** (S). Space/Enter, 1–4, undo, E to edit, S to suspend on desktop and with
  hardware keyboards; keys never fire while a text field has focus.
- **S6.7 Undo and done** (S). Undo returns to the previous card with its answer showing and
  restores counts and progress; the done screen with its sentence and button.
- **S6.8 Waiting for learning cards** (S). "Next card in 6 minutes" with a live countdown (G9).
- **S6.9 Edit and suspend from study** (S). Edit opens the form and returns to the same card;
  Suspend removes it from the queue with its message and Undo.
- **S6.10 Lifecycle** (M). The session survives rotation, split-view resizing, the app going to
  the background and the OS killing it (§3.3); crossing the day start rebuilds the queue; deck
  counts elsewhere stay live.

### E7 — Add and edit (M3)

- **S7.1 The form** (M). Card type with its help line, deck chips (scrolling sideways on phone,
  wrapping elsewhere), Front or Text, Back, Note, Tags; header actions in each layout's place.
- **S7.2 Live preview** (M). Tablet and desktop: the card of S6.1 with placeholders ("Front",
  "Back", "Text", "Nothing hidden yet"), beside the form in landscape and under it in portrait.
- **S7.3 Validation and duplicates** (S). The Add/Save rule and the duplicate warning of §2.3.
- **S7.4 Adding** (S). Add creates one, two or one-per-gap cards as new; the form resets as
  designed; the message names the count and deck; Ctrl/Cmd+Enter adds; focus returns to Front.
- **S7.5 Cloze helper** (S). A "[[ ]]" button above the on-screen keyboard and Ctrl/Cmd+Shift+C
  wrap the selection in a gap.
- **S7.6 Editing** (M). Opens with the note's fields; Save returns to where the edit began;
  changing type or gaps adds or removes cards and says so before deleting any with history (G12).
- **S7.7 Tags** (S). Space-separated entry with completion from existing tags.
- **S7.8 Keyboard and unsaved changes** (M). The focused field stays visible above the on-screen
  keyboard and Add stays reachable (G15); the keyboard's Next moves between fields; leaving a
  dirty form asks once, including by back gesture.

### E8 — Browse (M3)

- **S8.1 Phone list** (M). Title, search field, filter chips, paged 64 px rows, the empty state.
- **S8.2 Card sheet** (M). The bottom sheet with the card, its facts, three actions and Done;
  dismiss by swipe, scrim tap and back.
- **S8.3 Tablet two-pane** (M). List on the left, detail on the right; the selection is kept when
  the window narrows to the phone layout and the sheet takes over.
- **S8.4 Desktop table** (L). Five columns at the design's widths, sticky sortable header with
  arrows, 32 px rows, the detail pane, the count in the status bar. On touch layouts sorting is a
  menu (G4).
- **S8.5 Filter and search** (M). The state filter and search as you type, debounced, over the
  queries of S3.3; if the selected card is filtered out the first row is selected.
- **S8.6 Selection, keyboard and actions** (M). Arrow keys, Home/End, paging keys, Enter or E to
  edit, Delete to delete on desktop; Suspend and Delete undoable everywhere; Delete removes the
  note when it was its last card.
- **S8.7 Several at once** (M). Shift/Ctrl selection on desktop, long-press selection mode on
  touch; Suspend, Delete, Move to deck…, Add tag… act on all (G13).
- **S8.8 Show in Browse** (S). From Statistics' hardest cards and from Study, jump to the card.

### E9 — Statistics (M4)

- **S9.1 Tiles** (S). Four numbers; captions on tablet and desktop; 2 × 2 on phone and tablet
  portrait.
- **S9.2 Forecast** (M). 7 bars on phone, 14 elsewhere; counts, weekday labels in the device's
  language, baseline; tooltip on hover, value on tap.
- **S9.3 Cards by state** (S). Four labelled bars scaled to the largest.
- **S9.4 Hardest cards** (S). Each layout's row format; rows open the card in Browse.
- **S9.5 Scope** (S). A deck picker that scopes every figure (All decks by default). Not in the
  design; the owner said to build it.

### E10 — Settings, reminders and polish (M4)

- **S10.1 Settings screen** (M). In all three layouts: Appearance (the four accent swatches),
  Studying, Reminders (touch platforms), Sync (E11), Data (E12), About. Applied live (G7).
- **S10.2 Study settings** (M). New cards per day, reviews per day, learning steps, day-start
  hour, learn-ahead minutes, leech threshold, with the defaults of §3.6 and plain-language help.
- **S10.3 Per-deck overrides** (S). "Deck options…" for the two limits.
- **S10.4 Daily reminder** (M). Opt-in on Android and iOS: asks for notification permission only
  when turned on; one notification a day at a chosen time, only if cards are due, saying how many;
  tapping it opens Study all (G8).
- **S10.5 Undo everywhere** (M). Every command in every view is undoable from its message and from
  Ctrl/Cmd+Z; the message names what will be undone; 50 deep.
- **S10.6 Design pass** (L). Every screen beside its artboard at the four artboard sizes, plus a
  small phone (360 dp wide), a large phone, an Android tablet and a resized desktop window:
  spacing, type, colour and every control state. Differences are fixed or listed in
  `design/README.md` with the reason.
- **S10.7 About and licences** (S). Version, links, privacy statement, third-party notices
  including the fonts, generated from the build.

### E11 — Sync (M5) — `shared/sync`

- **S11.1 Change batches** (M). Gather a device's unsent stamped changes into a batch; apply
  another device's batch in one transaction under §3.7's rules; record what has been sent and
  applied. Against the in-memory storage.
- **S11.2 Snapshots and tidying** (M). Write and read whole-collection snapshots; start a new
  device from one; remove batches every device has applied; the 90-day rule.
- **S11.3 Simulation suite** (L). Property tests with two to five simulated devices issuing
  random commands (undo included) and syncing in random order through a storage that drops,
  delays, repeats and returns stale listings. *Done when*, after any run that ends with every
  device syncing twice, all collections are identical, every review given is in every log, and
  nothing deleted has come back unless undone. Runs in CI on every change to `sync`, `data` or
  `core`.
- **S11.4 Sync runner** (M). The timing of §3.7: debounce, back-off after failure, one run at
  a time, never during an answer's commit; safe to interrupt at any point, leaving both sides
  consistent; progress and outcome as a `Flow`.
- **S11.5 Google Drive back end** (L). Sign-in on Android, iOS and desktop by each platform's
  recommended route, tokens in its secure store; the private app-data folder; the four storage
  calls with retry, rate-limit and stale-listing handling; sign out, and "Delete synced data".
- **S11.6 WebDAV back end** (M). Address, user and password (secure store); the four calls;
  certificate and permission errors said plainly. Tested against two common servers.
- **S11.7 Setting up and joining** (M). From Settings and from first run: choose where to
  sync, name this device. When both the device and the location hold cards, the one question of
  G20. A backup before anything is merged or replaced.
- **S11.8 Sync in Settings** (M). Where it syncs, when it last did, the list of devices,
  "Sync now", pause, disconnect (local cards stay), remove a lost device.
- **S11.9 Status and errors** (S). The quiet status line (G19). Messages only for what needs
  the person: signed out, storage full, no permission, update needed. Everything else retries
  silently.
- **S11.10 Background sync on phones** (M). Android: a constrained background job when changes
  are waiting. iOS: a background task on leaving the app, and a refresh when the system allows.
  *Done when* a review given on a phone that is then closed at once reaches the desktop at its
  next sync, in a hand test on Wi-Fi and on mobile data.
- **S11.11 Restored and copied installs** (S). A phone restored from a device backup, or a
  copied desktop data folder, notices it shares a device id with another install and takes a new
  one before it syncs.
- **S11.12 Changes arriving while in use** (M). Deck counts, the Browse list and statistics
  update in place. A study session keeps its current card and rebuilds the rest of its queue. An
  open edit form is not overwritten, and says so on Save if its note changed underneath.
- **S11.13 Two-device soak** (M). A scripted fortnight on each pair of platforms (Android and
  desktop, iOS and desktop, Android and iOS) with flight mode, clock changes and app kills between
  syncs; then the owner's own daily use for M5's exit.

### E12 — Import, export, backups (M6) — `shared/io`

- **S12.1 Native export and import** (M). One archive, in the same format as a sync snapshot (§3.7),
  holding decks, notes, cards and the review log, with a format version; import into an empty collection restores it exactly, into an
  existing one merges by id. *Done when* a collection exported on Android and imported on iOS
  re-exports identically.
- **S12.2 CSV and TSV** (M). Import with a preview: pick the deck, the card type, which column is
  front, back, note, tags; skip or update duplicates. Export of the current Browse result.
- **S12.3 Anki packages** (L). Import `.apkg` in all three formats (S1.7): decks (deeper nesting flattened to
  "Parent — Child"), notes mapped by S1.7's table, HTML reduced to text, optional scheduling and
  review history. A report lists what was skipped. Runs off the main thread with progress and
  Cancel, within a phone's memory; a cancelled or failed import changes nothing.
- **S12.4 Files on each platform** (M). The system's pickers and share sheets: Storage Access
  Framework on Android, the document picker and Files on iOS, file dialogs and the File menu on
  desktop.
- **S12.5 Open with Flashdance** (M). `.apkg`, `.csv` and Flashdance archives opened from another app, the
  Files app or the desktop's file manager (and `flashdance file.apkg`) start an import.
- **S12.6 Backup and restore in Settings** (S). Back up now, the list of backups, Restore, Export
  a backup.
- **S12.7 Device backups** (S). Android's cloud backup stays off, by the owner's decision of 2026-12-23: it would
  send the cards to Google. An iPhone's backup leaves the cards out too, until the owner decides (§4.7).

### E15 — Pictures and sound (M6) — moved into 1.0 by the owner on 2026-12-23

What the Tae Kim deck needs to work: 2,076 pictures and 2,076 sounds, 110 MB. The formats are in §3.8. All of
it is built before S11.13's soak and E13, so that neither has to be done twice. **State on 2026-12-23: built;
§3.8 says what was checked and what is open.** Google Drive's side comes with S11.5.

- **S15.1 Media on notes and in a store** (M). A note's list of pictures and sounds, each on a side; files kept
  once by content; schema version 3 with its migration. *Done when* a version 2 collection opens with everything
  it had, and a half-written file is noticed.
- **S15.2 Media from Anki packages** (M). Both ways packages list them; types told from the content; limits on
  number, size and pixels; nothing in the package used as a path, nothing fetched. Importing again gives notes
  that are there their media, and touches neither their words nor their reviews.
- **S15.3 Archives and backups with media** (M). An archive holds the files its notes use; archives from before
  still import. Backups name files and do not copy them, and what a backup names is kept.
- **S15.4 Media over sync** (L). Packs of files beside the batches; words first; resumable; a choice about mobile
  data; the simulation suite proves that every device ends with every file its notes use. WebDAV now, Google
  Drive's side with S11.5.
- **S15.5 Cleaning up** (S). Files that no note and no backup uses go after 30 days, here and in the synced copy.
- **S15.6 Pictures on cards** (M). Decoded no larger than shown, off the main thread, on every platform.
- **S15.7 Sound on cards** (M). MP3, AAC, WAV, FLAC and Ogg where the platform can; one at a time; stops when the
  card or the app goes; the ringer switch and other apps' sound respected.
- **S15.8 Cards whose sides are the same** (M). A card type that shows the same words on both sides can be given
  other fields of the note, as columns of a table can. The deck's Reading cards ask in kanji and answer in kana.

### E13 — Quality (M7)

- **S13.1 Performance budgets** (L). On reference devices (D11) with the 100,000-card sample: cold
  start to a usable Decks screen under 1.0 s on Android, 0.8 s on iOS, 1.5 s on desktop; answer to
  next card within one frame; Browse's first page under 150 ms; a search keystroke under 100 ms;
  scrolling without visible stutter; under 250 MB of memory on a phone. A baseline profile for
  Android. Results in `PERFORMANCE.md`; the ones that can run in CI do.
- **S13.2 Screen readers** (M). TalkBack and VoiceOver through a full session, adding a card and
  browsing: names and roles on every control, the card's text and state announced on change, text
  alternatives for the heatmap and charts.
- **S13.3 Keyboard pass** (M). Desktop, and a tablet with a hardware keyboard: every control
  reachable and operable, focus never lost after an action or a layout switch.
- **S13.4 Contrast, motion, text size** (S). Every text and background pair checked against
  4.5:1; reduced motion honoured; text at 200 % on each platform.
- **S13.5 UI tests** (M). Shared Compose UI tests of each view's main flow in each layout (study a
  deck to the end, add each card type, edit, filter/search/sort, undo each command), run on JVM,
  Android and the iOS simulator.
- **S13.6 Screenshot tests** (M). Every screen and main state at the four artboard sizes, in CI.
- **S13.7 Soak and fuzz** (M). A scripted month of simulated daily use against the store; fuzzing
  of the cloze parser and the three import readers.
- **S13.8 Text edge cases** (S). Right-to-left text, emoji, very long words, combining marks and
  1,000-line fields neither break layout nor lose data.
- **S13.9 Device matrix** (M). Small and large Android phones, a foldable, an Android tablet, the
  oldest supported Android version; a small iPhone, a current iPhone, an iPad in split view, the
  oldest supported iOS; Linux on Wayland and X11, macOS, Windows.
- **S13.10 Dogfood log** (S). `docs/dogfood.md`: every paper cut from daily use on each device,
  each fixed or moved to §6.

### E14 — Release (M8)

- **S14.1 Icons and store art** (M). The app icon from `design/icon/icon.jpeg`, a stack of index cards, in every
  size and format each platform needs; store screenshots generated from the screenshot tests.
- **S14.2 Android release** (M). Signing, shrinking, an app bundle; the Play listing, data-safety
  form, content rating and target-API requirements; the closed test, then production.
- **S14.3 iOS release** (M). Signing and provisioning, the privacy manifest, export-compliance
  answers; TestFlight; the App Store listing, privacy label (expected to be "Data not collected", since synced
  files go only to the person's own storage; confirm against Apple's definitions) and review.
- **S14.4 Linux packages** (M). `.deb`, `.rpm` and a tarball with a `.desktop` file, icons and
  AppStream metadata; an Arch `PKGBUILD` over the tarball.
- **S14.5 macOS and Windows packages** (M). A signed, notarised `.dmg`; a Windows installer
  (signing per D9).
- **S14.6 Release pipeline** (L). On a tag: one version number for every platform, all tests,
  then every artefact built on its own runner and attached to a GitHub release; store uploads as
  a manual, documented step.
- **S14.7 User guide, privacy policy, page** (M). What Flashdance is, a screenshot per view and
  device, install, shortcuts, how scheduling works in plain words, moving a collection between
  devices, backups, setting up sync; a privacy policy the stores and Google's sign-in screen can link to,
  saying what sync sends and where.
- **S14.8 Changelog and versioning** (S). SemVer for the app; the schema and the native export
  format carry their own versions; `CHANGELOG.md` from 0.1.
- **S14.9 Release checklist** (S). Clean install and upgrade-with-data on every platform, restore
  from backup, a sync between every pair of platforms, the dogfood log empty of blockers. Then tag 1.0.

---

## 6. After 1.0

- **More places to sync:** iCloud for Apple-only households, Dropbox. End-to-end encryption
  (D13). Merging schedules by replaying the review log, so that
  two reviews of one card on two devices both count.
- **FSRS** as a second `Scheduler`, with a migration of ease-based cards.
- **Media and formatting:** adding, recording and removing pictures and sounds by hand; video; Markdown;
  furigana above the text; then fuller Anki import.
- **A light theme**, and following the system's appearance.
- **Home-screen widgets** and a watch companion showing what is due.
- Translations; filtered study sessions; sibling burying; swipe gestures for grades; deeper deck
  nesting; desktop reminders; a web build.

---

## 7. Risks

| Risk | Why it matters | Closed by | Fallback |
|---|---|---|---|
| Japanese input on the Linux desktop app is unreliable (the Java runtime's Wayland and input-method support is still settling) | The owner's daily machine; Japanese cards are the design's first example | S1.3 | Run under XWayland; add cards on a phone or by import until fixed upstream |
| Card text does not render alike on all platforms (fallback fonts, no `balance` wrapping, the inline cloze chip) | The card is the product | Closed for desktop and Android by S1.2; iOS remains | Bundle the Japanese font everywhere |
| No Mac in hand | iOS cannot be signed, device-tested or submitted from CI alone | D10, S0.7 | Ship Android and desktop first; iOS follows |
| Store lead times: Play's closed-test rule for new accounts, App Store review | They gate 1.0 by weeks regardless of the code | S0.7, M6 | Start the closed test at beta; desktop and one store can release first |
| Room on the bundled driver falls short on a platform (speed at 100,000 cards, crash safety, FTS) | The whole data layer sits on it | Closed for desktop and emulator by S1.4; on iOS the shared storage tests pass in a simulator; speed there and a real phone remain | SQLDelight with platform drivers |
| One shared UI feels wrong on a platform (scroll physics, text selection, back gestures, keyboard) | "Shippable" on five operating systems | S1.1, S4.5, S13.9 | Platform-specific behaviour behind `expect`/`actual`; never a second UI |
| Desktop start-up and size with a bundled Java runtime | First impression against native apps. It takes 2.6 to 2.8 s with 100,000 cards, over the budget of 1.5 s | S13.1 | Trim the runtime; accept a larger budget |
| Anki's newer package format needs zstd, with no obvious shared-code library | Import is how existing cards arrive | Closed by S1.7: Square's `zstd-kmp` reads it in shared code | Support the two older formats; document "export with legacy support" in Anki |
| Sync loses or duplicates data in some order of events | The first promise of the product, and invisible until it happens to someone | Rules settled by S1.9; then S11.3, S11.13 | Backups before every merge; no release until the simulation and the soak are clean |
| Storage back ends misbehave: stale listings, rate limits, half-finished uploads, expired sign-ins | Sync that passes tests and fails in the field | S1.9, S11.5, S11.6 | Never-modified files and repeatable merging tolerate all of these; retry quietly |
| Google's verification of the sign-in screen takes weeks and needs a public site and privacy policy | Drive sync cannot go to the public without it | S0.7 | Release with WebDAV first; Drive follows in a point release |
| Phones give little background time | A review made just before closing the app may not upload until it is next opened | S11.10 | Sync on opening too; always show when the last sync was |
| Backups fill a phone | Each is a whole copy: about 200 MB at 100,000 cards with a year of reviews | Eased on 2026-12-23: compressed, about 63 MB | Keep fewer when space is short |
| Two devices review the same card before syncing | One of the two reviews does not affect the schedule (both are logged) | §3.7 | Accepted for 1.0; replaying the log is in §6 |
| Real learning-step timing differs from the prototypes' "three cards later" | Study feels different from the design | S2.5, S6.8 | Tune learn-ahead in dogfood |

---

## 8. Decisions

Each open decision has a default the plan is written against. Ones the owner has settled say so.

| | Decision | Default | Alternative |
|---|---|---|---|
| D1 | Product name | **Settled by the owner, 2026-12-23: Flashdance** everywhere, in place of the designs' Recto. **Open: whether the name is free on both stores, and as a trade mark** (S0.7) | — |
| D2 | Application and bundle id | Reverse-DNS of a domain the owner controls; **`dev.flashdance.app`** as the placeholder | — |
| D3 | Where sync keeps its files | **Settled by the owner, 2026-12-21: the person's own storage.** No Flashdance server and no Flashdance account. First back ends, still a default: Google Drive's private app-data folder, and WebDAV | Rejected: a Flashdance-run service with accounts. Still possible: other back ends, such as iCloud for Apple devices |
| D4 | Scheduler for 1.0 | **SM-2 style, exactly as the prototypes**, because the designs show ease | FSRS from the start, and redraw where ease appears |
| D5 | Database library | **Settled by S1.4: Room 3 on the bundled SQLite driver** | SQLDelight |
| D6 | Japanese font | **System fallback on Android and iOS; Noto Sans JP bundled on desktop**, where a Japanese font may be missing | Bundle it everywhere for an identical look (several MB per app) |
| D7 | Cards or notes underneath | **Notes own text, cards own schedule** | Independent cards as the prototypes store them |
| D8 | Minimum OS versions | **Android 8.0 (API 26), iOS 16** | Newer floors for less testing |
| D9 | Desktop platforms and signing at 1.0 | **Linux, macOS (signed, notarised), Windows (unsigned, with a note)** | Buy a Windows signing certificate; or Linux first and the others later |
| D10 | Mac for iOS and macOS work | **The owner has one available**; CI builds on macOS runners regardless | Android and desktop Linux first; iOS when a Mac is |
| D11 | Reference devices for budgets | **A mid-range Android phone about four years old, an iPhone about four years old, the owner's desktop** | Named models |
| D12 | Anki import depth | **Text plus optional schedule and history; settled by the owner, 2026-12-23: pictures and sounds as well** | Text only |
| D13 | End-to-end encryption of synced files | **Not in 1.0.** TLS in transit and the storage provider's own protection; the format is versioned so it can be added | A passphrase-derived key from the start (a forgotten passphrase loses the synced copy; adds an export-compliance filing) |
| D14 | When two devices changed the same thing | **The later change wins, row by row, and reviews are never dropped** (§3.7). No conflict screens | Ask the person to choose |

---

## 9. Definition of done

A story is done when:

1. It does what its "done when" says, and matches the design in every layout it touches.
2. `./gradlew check` passes: lint, and tests on JVM, Android and (in CI) the iOS simulator.
3. New logic in `core`, `data`, `sync` and `io` has shared tests; storage changes include a failure
   case; anything that changes how rows are written passes the sync simulation suite.
4. Anything visible was run on a phone, a tablet-sized window and the desktop, and the report says
   which platforms were checked by hand and which were not (no Mac, no device).
5. Decisions taken are recorded here, and spike outcomes in `spikes/<name>/RESULTS.md`.
