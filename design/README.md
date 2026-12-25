# Design reference

The app was called Recto until 2026-12-23. The canvas and the artboards here still say Recto, in the wordmark and in
their titles, and stay as the owner made them; the app says Flashdance in those places.

A copy of the canvas "Recto flashcards", taken
2026-12-21 (canvas version `1797904625-6354`). The canvas is edited on claude.ai; when it changes,
copy it again and update the version here and in `flashdance-tokens.json`.

| Artboard | Size | Opens |
|---|---|---|
| `Main` | 1440 × 900 | desktop prototype, Decks |
| `Study`, `Add`, `Browse`, `Stats` | 1440 × 900 | `Main` on that view (`Study` with the answer shown) |
| `Phone` | 390 × 844 | phone prototype, Decks |
| `PhoneStudy`, `PhoneAnswer`, `PhoneBrowse`, `PhoneCard`, `PhoneAdd`, `PhoneStats` | 390 × 844 | `Phone` on that view |
| `Pad` | 1194 × 834 | tablet prototype, Decks |
| `PadStudy`, `PadBrowse`, `PadAdd` | 1194 × 834 | `Pad` on that view |
| `PadStudyTall`, `PadStatsTall` | 834 × 1194 | `Pad` in portrait |

The files are text: markup with inline styles, then the prototype's logic as a script. They need
the canvas's own runtime, so they do not run from this folder. For still images see "Comparing with the app".

## Tokens

- `flashdance-tokens.json` is what the app is built from. It was extracted from the artboards.
- `ds/xxplorer-dark/tokens.json` is the design system the canvas started from. The artboards have
  since moved on (warmer near-black, red accent, a white "Good" button, grey charts), so its
  colours are **not** Flashdance's. It is kept for its type, spacing and radius notes.

The desktop artboards draw the interface at 85 % (13 px text is 11.05 px) and the study card at
100 %. Phone and tablet are at 100 %.

## Comparing with the app

`render.mjs` draws the artboards of every view as images, with a small stand-in for the canvas's
runtime. It needs Node and Chromium:

```bash
node design/render.mjs "$PWD" /tmp/artboards "$(command -v chromium || command -v google-chrome-stable)"
```

A fourth argument draws only the artboards whose name contains it.

The app's own images are in `shared/ui/src/jvmTest/screenshots`, at the same sizes. Differences that
are meant:

- Decks: no "Sample history" line; a Settings row at the foot on the phone.
- Sidebar: Settings at its foot.
- Study: "Show in Browse", and "All decks are done for today".
- Browse: a sort button and a scroll thumb; "leech" beside the lapses.
- Statistics: "Answers given today.", where the prototypes say "in this session", since it counts the day.
  More room between lapses and ease on the tablet.
- Statistics: a deck picker beside the title when there are two decks or more. The owner asked for it.
- The wordmark says "Flashdance".
- On a desktop, "Recto is still open" when the first start finds cards from before the new name and that app is running.
  It uses the screen for a collection that cannot be opened, with "Try again".
- Sync has no artboard. The owner approved these additions on 2026-12-22, made from the parts that Settings
  already uses:
  - a Sync section in Settings, with a sheet to set it up; once on, where it syncs, how it stands, "Sync now",
    pause, disconnect, and the devices;
  - a quiet line above Settings in the sidebar on tablet and desktop. A phone has it in Settings only;
  - one question when both sides have cards: merge, use the synced ones, or replace them;
  - "Sync with another device…" under "New deck…" while there are no decks;
  - a message only when the person has to do something.
- Import, export and backups have no artboard. The owner approved these additions on 2026-12-22, made from the
  same parts:
  - a Data section in Settings: "Import…", "Export…" and "Backups…";
  - a File menu with the same three on the desktop, in Flashdance's colours on Linux and Windows. macOS has its own
    menu bar;
  - "Import…" under "New deck…" while there are no decks;
  - one sheet before any import, which says what the file holds, what will not come along, and that a backup is
    made first. Nothing is changed before "Import" is pressed there;
  - sheets for exporting, for the list of backups and for restoring one. The one for exporting says that an
    archive holds the text of deleted cards, and the one for restoring that syncing ends with it;
  - in the sheet for exporting, a row "Cards" with "All" and "10 found in Browse". It is there only while Browse
    looks for something and finds it, and Browse itself has no new control;
  - a file opened with Flashdance from elsewhere leads to the same sheet.
- On a Mac, since 2026-12-23, as the system expects it and with commands that Flashdance has anyway:
  - the menus File, Edit, View and Window at the top of the screen, beside the one with Flashdance's name, which has
    About, Settings and Quit. "New Card", "Find", "Decks", "Browse", "Statistics" and the zoom do what their keys do;
  - the window's title bar takes the colour of the canvas, with the system's own buttons and title (G17);
  - closing the window leaves Flashdance in the Dock, and pressing it there brings the window back. Quitting ends it.
- Pictures and sounds have no artboard. The owner approved these additions on 2026-12-23, together with JLayer
  (LGPL 2.1), which plays MP3 files on the desktop:
  - a card's picture stands above its words, takes at most 40 % of the card's height and is never cropped. What
    is not on the device yet is a grey box;
  - a round play button for each sound under the words, and R on a keyboard;
  - "Play sounds" in Settings, for each device: "By themselves", as in Anki, or "When pressed";
  - the sheet before an import says how many pictures and sounds come and how large they are, and lists only
    those that cannot be used. Where cards of an Anki deck show the same words on both sides, two rows,
    "Question" and "Answer", say which of the note's fields they should show, or leave the cards out;
  - Browse shows pictures and sounds with the opened card, and "Picture" or "Sound" in the list for a question
    without words. The form says "1 picture, 1 sound" and keeps them; it cannot change them;
  - "Pictures and sounds on mobile data" in the Sync section on phones and tablets, off at first, and what is
    still to be moved in the line on how syncing stands;
  - "Pictures and sounds" in the sheet for exporting an archive, on at first.
  When question and answer do not fit, the card's pictures shrink to make room, down to half their height. Where
  that is not enough, as on a phone on its side, they stay whole and the card scrolls to the answer as it is shown.
- Settings and Licences have no artboard. They use the parts and distances of the other views.
- Colours that were too close to read are changed, so that text has a contrast of 4.5 : 1 (S13.4): buttons in the
  green accent are darker, and on the chosen row of Browse's table and of the sidebar the faint text is the muted one.
- Text runs in the direction of its own script, so Arabic and Hebrew start on the right.
- The app icon has no artboard. It is the owner's picture of a stack of coloured index cards, `design/icon/icon.jpeg`, chosen on
  2026-12-25; `design/icon/make.py` makes every size from it. Desktops show its rounded tile. iOS and Android cut out a
  shape of their own, so there the cards lie on the tile's blue up to the corners. The wordmark in the app stays as designed.

`DesignSizesTest` holds every view at three sizes that no artboard has: a small phone, a large phone and an
Android tablet.
