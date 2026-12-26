# Polish: from working to shippable — backlog

Status: **proposals, written on 2026-12-26. Nothing here is built, scheduled or approved.** Put in a new order the same day,
when Sanjee said that Flashdance isn't meant for any app store for now: what only a store needs is set aside in E30. Every
story marked ◆ shows something the design doesn't have, so it needs Sanjee's approval, screens included, before it is built.

`plan.md` says what 1.0 is, and most of what is open there is in M7 and M8. This file puts that in an order, adds what
is missing, and says what may wait. Where a story finishes one of the plan's, it names it: the plan's "done when" holds
too. New ideas are in `backlog.md` (E17 to E22), sync in `backlog-sync.md` (E16).

## 1. What shippable means here

**Somebody installs Flashdance from GitHub, or gets it from Sanjee, studies for a month, changes phone, and loses nothing.**
No app store is part of that. `plan.md` still counts the stores among 1.0 (§1.1, M8) and has to be changed to match.

| Step | Who it is for | What it takes |
|---|---|---|
| **A. Solid** | Sanjee, every day, on all devices | Updates that keep every card, proof on the real devices, clear errors, and 0.2 released from a tag |
| **B. For others** | Anyone who finds the GitHub page: desktops, and an APK for Android | A way in for beginners, help, reports, and screens tried by strangers |
| **Store** | Nobody for now | E30. Not to be worked on until Sanjee says so |

On iPhones and iPads the app is for devices that Sanjee installs it on, and for people who build it themselves.

### What to do first

| Order | Story | Why now | Size |
|---|---|---|---|
| 1 | **S24.1 An update with real cards** | Real cards are on devices already, and every new version goes over them | M |
| 2 | **S29.1 One version number** | Tells apart what is installed where, and Android needs it to update | S |
| 3 | **S24.5 The lost device** ◆ | Without sync, a lost device loses everything, and the app doesn't say so | S |
| 4 | **S28.2 A report after a crash** ◆ | In daily use a crash leaves nothing to look at | M |
| 5 | **S29.3 A release from a tag** | 0.1.0 has the old icon and the wrong licence note | L |

## 2. What was found

Looked at on 2026-12-26: the code, CI and the stored screenshots of commit 6d15c8d. Not run by hand.

| Found | Where | Story |
|---|---|---|
| A new user sees "No decks yet" and buttons, with nothing to try and no word on what the app does | `phone/first-run.png` | S25.1 |
| The app has no link to the guide, to the privacy page or to a place for problems | Settings, About | S28.1 |
| After a crash nothing is kept that a person could send | No handler in the code | S28.2 |
| Android's `versionCode` is always 1, and the iPhone's version is written in a second place | `apps/android/build.gradle.kts`, `project.pbxproj` | S29.1 |
| Release builds for Android have no signing set up | `apps/android/build.gradle.kts` | S29.2 |
| Nobody with a desktop package learns that there is a new one | | S29.4 |
| At 200 % text on a phone, "Browse" under the card is cut to "B…", and the word asked runs up against the card's top line | `phone-large-text/answer.png` | S26.1 |
| Phrases with numbers and some errors are English in the code, not in `strings.xml` | `Wording.kt`, `Problem.kt` | Later (§5) |
| The tests of import and sync don't run on Windows in CI | `ci.yml` | S24.4 |
| The released 0.1.0 has the old icon and says that no licence was chosen | `CHANGELOG.md` | S29.3 |

## 3. Epics and stories

Sizes as in `plan.md`: S up to half a day, M one to two days, L three to five. **A or B is the step that needs the
story;** "later" means that both can do without it.

### E23 — What is settled, and one key

- **The name.** Flashdance stays. If the app ever goes to a store, Sanjee will change it: S30.1.
- **The id.** `dev.flashdance.app` stays with it. To a phone another id is another app, so a new name later means moving
  the cards by sync or an archive, as from Recto.
- **S23.2 A key for Android** (S, **B**). A signing key for the APK, with a copy in two safe places: the key for debug
  builds was already lost once with a machine, and an app can't be updated with another. *Done when* the key has been
  restored from its copy and has signed a build.

### E24 — Proof that nothing is lost

The rules are well tested. What is thin is the evidence from real devices and from versions that follow each other.

- **S24.1 An update with real cards** (M, **A**). CI installs the last release, fills it with cards, reviews, a
  picture, a sound and a backup, installs the new build over it, and compares. *Done when* it does so for Linux, macOS,
  Windows and Android, from every version ever released, and a release can't be made without it. On the iPhone by hand,
  by the checklist (S14.9).
- **S24.2 Real devices** (M, **A**, *Sanjee*). One page to go through, about an hour a device: import, study,
  sound, reminder, rotate, a call in the middle, no network, a full disk, a restart. *Done when* it has been done on
  each device that Sanjee uses, for A, and on an Android phone and a Windows PC as well, for B, and each fault has a
  story. *Finishes* most of S13.9.
- **S24.3 Android sends by itself** (M, **B**). In one test on an emulator, a waiting sync job had not been started after
  nine minutes. *Done when* on a real phone a review given just before closing the app is on the server within 15
  minutes, five times out of five, on battery; or Settings says plainly when it will be sent. *Finishes* S11.10.
- **S24.4 Tests where people are** (M, **A**). CI runs the tests of `shared/io` and `shared/sync` on Windows too, and one
  short path through the interface on an Android emulator and an iPhone simulator: add, study, undo, restart, export.
  *Done when* a fault made on purpose in each is caught. *Finishes* what is needed now of S13.5.
- **S24.5 The lost device** ◆ (S, **A**). Cards are kept out of both systems' cloud backups, on purpose. So a person without
  sync who loses a phone loses everything, and the app never says so. One line in Settings, Data, while sync is off:
  "Your cards are only on this device", with "Export…" beside it. *Done when* it is there and gone once sync works.
  *Sanjee:* decides again for the iPhone, where leaving the cards out is only a default.
- **S24.6 A diary of daily use** (S of work, **A**). `docs/dogfood.md`, a line for each annoyance. *Done when* two weeks
  in a row brought no lost card, no crash without a fix, and nothing that stops a session. *Finishes* S13.10.

### E25 — The first ten minutes

- **S25.1 A deck to try** ◆ (M, **B**). On the empty first screen, one sentence on what the app does, and "Try a small
  deck": about 15 cards that Sanjee owns the rights to, one of each type, that teach the app by being studied. *Done when*
  somebody new gives their first answer within a minute, and the deck goes away like any other.
- **S25.2 The first grades** ◆ (S, **B**). Under the four buttons, for the first ten answers only: "Good is the usual
  one." No tour and no arrows. *Done when* it goes by itself and is never seen by somebody who imported a schedule.
- **S25.3 Bringing an Anki deck on a phone** (S, **B**). The commonest first act of the people most likely to come. Try
  it from Files, a browser's downloads, a mail and a cloud drive, on both systems. *Done when* each way leads to the sheet
  before the import, or the guide says which don't.
- **S25.4 Sync for people without a server** (later, *Sanjee decides*). Sync needs a WebDAV address, which most people have
  never heard of. For Sanjee's devices the server at home does it. Google Drive (S11.5) is an L, needs a Google project,
  and is worth it only if others ask. *Recommended:* leave it, and say openly in the README what sync needs.
- **S25.5 Three strangers** (S, **B**). Three people who don't know the app each try to import or write five cards and
  study them, while somebody watches and says nothing. *Done when* it has been done, and whatever stopped two of the
  three is mended. This is worth more than another round of guesses in this file.

### E26 — Paper cuts on the screens

- **S26.1 Large text on a phone** (S, **A**). At 200 % the actions under the card wrap or get room instead of ending in
  "B…", and the question keeps its distance from the line above. *Done when* no button on any screen of
  `phone-large-text` is cut, and a test says so. *Finishes* that part of S13.4.
- **S26.2 Errors that say what to do** (M, **A**). Every message is read once by somebody who didn't write it. The
  worst first: the ones on connecting to sync, which are S16.7. "Something went wrong with your collection" has to
  offer the backups and a report (S28.2). *Done when* each message says what happened, whether cards are safe, and the
  next step.
- **S26.3 Waiting that shows** ◆ (S, **B**). Importing 100,000 cards took a minute on an emulator. *Done when* anything
  longer than two seconds shows how far it is, where that is known, and an import can be cancelled with nothing changed.
- **S26.4 Real devices, side by side** (M, **A**). Each view on a real phone, tablet and desktop beside its artboard:
  touch feel, haptics, scrolling, the keyboard over the form, the icon among others. *Done when* differences are
  mended or in `design/README.md`. *Finishes* S10.6.
- **S26.5 Speed on real devices** (M, **B**). The budgets of S13.1 on a phone about four years old and an iPhone, and a
  baseline profile for Android. *Done when* `PERFORMANCE.md` has the numbers, and each budget is met or changed with a
  reason. *Finishes* S13.1.

### E27 — Usable by everyone

- **S27.1 A session by ear** (M, **B**). With TalkBack on a phone, VoiceOver on an iPhone and on a Mac, screen covered:
  import, study ten cards, undo, add one, find it in Browse. *Done when* all of it can be done, and focus goes to the
  answer when it is shown and to the next card after a grade. *Finishes* S13.2.
- **S27.2 Windows' and Linux' own readers** (S, later). The same with Narrator or NVDA, and Orca. Compose may not allow
  all of it. *Done when* the guide says honestly what works.
- **S27.3 Japanese typing** (S, **A**). By hand on Android and on Windows, macOS and Linux, with the usual input methods.
  *Done when* 20 cards can be typed without a lost or doubled character. *Finishes* S1.3.

### E28 — When something goes wrong

- **S28.1 Help inside the app** ◆ (S, **B**). In About: "User guide", "Privacy", "Report a problem" and "What's new", all
  leading to GitHub. *Done when* each opens on all five systems, and says something sensible without a network.
  *Finishes* S10.7, which waited for a website that this doesn't need.
- **S28.2 A report the person sends** ◆ (M, **A**). After a crash, at the next start: "Flashdance closed unexpectedly. Your
  cards are safe", said only once that has been checked, with "Show report…". The report has the version, the system, the
  place in the code and counts, and never a word of a card, a file's name, an address or a password. It is shown whole and
  goes nowhere until the person shares it. *Done when* a crash made on purpose gives a readable report on each system, and a
  test with marked cards finds none of their words in it. The promise in `docs/privacy.md` stays true.
- **S28.3 Where reports land** (S, **B**). A form for problems on GitHub that asks for the version and system, and warns
  that it is public. *Done when* `SECURITY.md` says how to report a weakness in private.
- **S28.4 Help for what will be asked** (S, **B**). Ten questions with short answers in the guide: moving to a new phone,
  sync that doesn't, sounds that don't play, coming from Anki, getting everything out again. *Finishes* the guide of S14.7.

### E29 — Releases without fear

- **S29.1 One version number** (S, **A**). The version is written in one place for all five systems, and the number
  that Android compares rises with each release. *Done when* a release with a number that doesn't rise fails in CI.
- **S29.2 Signing** (**B** for Android, the rest only if wanted).
  - *Android* (S): an APK on GitHub, signed with S23.2's key. From 2027 Google wants
    [developers to be verified](https://developer.android.com/developer-verification/guides) worldwide, for apps from
    outside its store as well. An account for up to 50 devices is free and needs no identity card; look again then.
  - *Mac and Windows:* both warn before the first start, and the README says what to do. Good enough without stores.
    [SignPath](https://signpath.org/terms) signs open-source projects for Windows for free, if it accepts them.
  - *iPhone and iPad:* with the free account the app has to be installed again every seven days. Apple's program, at
    [99 USD a year](https://developer.apple.com/programs/whats-included/), would end that, without any store. It would
    also cover a signed Mac app. Question 1.

  *Done when* the APK updates itself over an older one with its cards kept, and the key is in CI's protected secrets,
  which pull requests can't reach.
- **S29.3 A release from a tag** (L, **A** for desktops, **B** with the APK). A tag makes a draft with all packages, their
  checksums and the text from `CHANGELOG.md`; a person looks and presses publish. *Done when* 0.2.0 was made in this way,
  with the new icon and the licence. *Finishes* S14.6.
- **S29.4 News of an update** ◆ (M, **B**). Nothing tells anyone that there is a new version. For desktops and Android:
  "Look for updates" in About, by hand, and a switch to do it weekly that is **off at first**, since the privacy page says
  that nothing but sync uses the network. It opens the page and installs nothing. *Done when* it sends no more than an
  ordinary request, and `docs/privacy.md` names it.
- **S29.5 The bad release** (S, **B**). Written down and tried once: how to take a release back, what to do when a new version
  has changed the database and the old one refuses it, how to tell people. *Done when* a backup from before the
  update has been restored in the older version, by the guide alone.
- **S29.6 Package managers** (M, later). winget, Homebrew, Flathub, AUR. Each brings updates for free and asks for upkeep.
- **S29.7 The README, once more** (S, **A**). Its table of platforms says what is true on the day of the release.

### E30 — Only if it goes to a store

**Set aside by Sanjee on 2026-12-26.** Kept so that nobody has to look it up twice. Nothing above waits for it.

- **S30.1 A new name and id** (M). First, since both are permanent once a store has them. Search the stores and the trade
  mark registers for the candidates before choosing. *Finishes* D1 and D2.
- **S30.2 Accounts** (S of work). Apple's program, and Google Play at
  [25 USD once](https://support.google.com/googleplay/android-developer/answer/6112435?hl=en). Google
  [shows the legal name and country](https://support.google.com/googleplay/android-developer/answer/13628312?hl=en) of a
  personal account to everyone. *Finishes* S0.7.
- **S30.3 Twelve testers** (at least 14 days). A new personal Play account needs
  [12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en) before it
  may publish. TestFlight is the iPhone's counterpart.
- **S30.4 Listing and forms** (M). Pictures, texts, age rating, privacy answers, encryption, the EU's question whether one is a
  [trader](https://developer.apple.com/news/upcoming-requirements/), a page with a contact address, and a way for reviewers
  to try sync. Apple [requires](https://developer.apple.com/app-store/review/guidelines/) a link to the privacy policy
  inside the app, which S28.1 brings. *Finishes* S14.1 to S14.3 and S14.7.

## 4. When it isn't ready

Whatever the list says, **a release waits** while one of these holds:

1. A way is known to lose a card or a review, however rare.
2. An update from any released version hasn't been tried with real data.
3. A person can't get their cards out again.
4. The app or the README says something that isn't so.

A platform on which nobody has studied for a week is called untried in the README. Today that is Windows, a Mac with an Intel
chip and a real Android phone.

## 5. What we leave alone

- **Stores**, and what only they need: E30.
- **Everything in `backlog.md`**, until step A is done. Nothing there makes the app safer to use.
- **Google Drive**, if S25.4 is decided as recommended.
- **Translations.** The words in the code (§2) are moved out when a second language is wanted.
- **A light theme, widgets, FSRS, pictures by hand.** They are in `plan.md` §6.
- **Analytics.** They would break the promise that nothing is collected. S25.5 and the reports people send have to do.
- **Automatic updates.** They need signing everywhere first, and are the most dangerous code an app can have.

## 6. Questions for Sanjee

1. **Is installing again every seven days on the iPads bearable?** Recommended: try it for the two weeks of daily use. If a
   missed week gets in the way, 99 USD a year ends it, without any store.
2. **Should others be invited at all for now?** Recommended: step A first, for your own use. Step B is worth its work only
   if you want strangers to use it.
3. **May `plan.md` drop the stores from 1.0?** Recommended: yes, so that M8 ends with releases on GitHub.

Settled on 2026-12-26: no store for now, and the name stays until there is one.

## What this rests on

The findings in §2 were read in the code or seen in the stored screenshots. Rules, prices and signing were looked up on
2026-12-25 and 26 and change often: look again before relying on them. Sizes are guesses.
