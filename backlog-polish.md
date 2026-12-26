# Polish: from working to shippable — backlog

Status: **proposals, written on 2026-12-26. Nothing here is built, scheduled or approved.** Every story marked ◆ shows
something the design doesn't have, so it needs Sanjee's approval, screens included, before it is built.

`plan.md` says what 1.0 is, and most of what is open there is in M7 and M8. This file puts that in an order, adds what
is missing, and says what may wait. Where a story finishes one of the plan's, it names it: the plan's "done when" holds
too. New ideas are in `backlog.md` (E17 to E22), sync in `backlog-sync.md` (E16).

## 1. What shippable means here

**Somebody who has never met Sanjee installs Flashdance, studies for a month, changes phone, and loses nothing and asks
nobody.** The features for that are there. What is missing is mostly around them: proof on real devices, a way in for
beginners, a way to get help, and a way to receive the next version.

It is reached in three steps, each worth having alone:

| Gate | Who gets it | What it takes |
|---|---|---|
| **A. A desktop beta** | Anyone who finds the GitHub page | The name and ids, S24.1, a deck to try, help in the app, and 0.2 released from a tag |
| **B. Phone testers** | 12 or more invited people, on Android and iPhone | The store accounts, signing, real devices tried, and the B stories of E25 to E28 |
| **C. 1.0** | Everyone | The stores' listings, signed desktop packages, and two weeks without a serious bug at gate B |

### What to do first

| Order | Story | Why now | Size |
|---|---|---|---|
| 1 | **S23.1 The name** | Everything permanent hangs on it, and it may have to change | S |
| 2 | **S23.2 Ids and keys** | Can't be changed once a store has them | S |
| 3 | **S24.1 An update with real cards** | People will have cards from the first beta on | M |
| 4 | **S29.1 One version number** | No second upload is possible without it | S |
| 5 | **S25.1 A deck to try** ◆ | The first screen is empty today | M |

## 2. What was found

Looked at on 2026-12-26: the code, CI and the stored screenshots of commit 6d15c8d. Not run by hand.

| Found | Where | Story |
|---|---|---|
| A new user sees "No decks yet" and buttons, with nothing to try and no word on what the app does | `phone/first-run.png` | S25.1 |
| The app has no link to the guide, to the privacy policy or to anyone who could help | Settings, About | S28.1 |
| After a crash nothing is kept that a person could send | No handler in the code | S28.2 |
| Android's `versionCode` is always 1, and the iPhone's version is written in a second place | `apps/android/build.gradle.kts`, `project.pbxproj` | S29.1 |
| Release builds for Android have no signing set up | `apps/android/build.gradle.kts` | S29.2 |
| Nobody with a desktop package learns that there is a new one | | S29.4 |
| At 200 % text on a phone, "Browse" under the card is cut to "B…", and the word asked runs up against the card's top line | `phone-large-text/answer.png` | S26.1 |
| Phrases with numbers and some errors are English in the code, not in `strings.xml` | `Wording.kt`, `Problem.kt` | Not for 1.0 (§5) |
| The tests of import and sync don't run on Windows in CI | `ci.yml` | S24.4 |
| The released 0.1.0 has the old icon and says that no licence was chosen | `CHANGELOG.md` | S29.3 |

## 3. Epics and stories

Sizes as in `plan.md`: S up to half a day, M one to two days, L three to five. **A, B or C is the gate that needs the
story;** "later" means that 1.0 can do without it.

### E23 — What can't be changed later

- **S23.1 The name** (S, **A**, *Sanjee decides*). Flashdance is the title of a well-known film, and there is at least
  [one registered US trade mark](https://trademark.justia.com/878/06/flashdance-87806144.html) for the word, for
  costumes and wigs. None for software was found, but the search was short. Apple's
  [rules](https://developer.apple.com/app-store/review/guidelines/) forbid using others' trade marks without permission
  (5.2.1), and a complaint could come after people have the app. This is a risk to weigh and not legal advice.
  *Done when* both stores and the trade mark registers of the US and EU have been searched, for this name and for one
  or two others, and Sanjee has chosen. A new name costs a day or two now, as Recto showed (`plan.md` §4.10), and far
  more after gate B. *Finishes* D1.
- **S23.2 Ids and keys** (S, **A**). The final application id, under a domain or an account that Sanjee controls, in
  place of `dev.flashdance.app`. A signing key for Android, with a copy in two safe places: the key for debug builds was
  already lost once with a machine. *Done when* the id is the same everywhere, a test fails if it isn't, and the key
  has been restored from its copy and has signed a build. *Finishes* D2. *Needs* S23.1.
- **S23.3 Accounts** (S of work, days to weeks of waiting, **B**, *Sanjee*). Apple's program costs
  [99 USD a year](https://developer.apple.com/programs/whats-included/) and ends the installs that last seven days.
  Google Play costs [25 USD once](https://support.google.com/googleplay/android-developer/answer/6112435?hl=en), and
  asks a person to confirm that they have a real Android device. **Google
  [shows the legal name and country](https://support.google.com/googleplay/android-developer/answer/13628312?hl=en)
  of a personal account to everyone**, and an address if the app earns money. *Done when* both accounts are open.
  *Finishes* S0.7, but for Google Drive.
- **S23.4 An address for people** (S, **A**, *Sanjee*). An e-mail address for support that isn't a private one, and a
  page of its own, which can be GitHub Pages. *Done when* a mail to it arrives and `docs/privacy.md` names it.

### E24 — Proof that nothing is lost

The rules are well tested. What is thin is the evidence from real devices and from versions that follow each other.

- **S24.1 An update with real cards** (M, **A**). CI installs the last release, fills it with cards, reviews, a
  picture, a sound and a backup, installs the new build over it, and compares. *Done when* it does so for Linux, macOS,
  Windows and Android, from every version ever released, and a release can't be made without it. On the iPhone by hand,
  by the checklist (S14.9).
- **S24.2 Real devices** (M, **B**, *Sanjee or testers*). One page to go through, about an hour a device: import, study,
  sound, reminder, rotate, a call in the middle, no network, a full disk, a restart. *Done when* it has been done on an
  iPhone, an iPad, an Android phone of the last four years, a Windows PC, a Mac and a Linux desktop, and each fault has
  a story. An Android phone and a person on Windows have to be found. *Finishes* most of S13.9.
- **S24.3 Android sends by itself** (M, **B**). In one test on an emulator, a waiting sync job had not been started after
  nine minutes. *Done when* on a real phone a review given just before closing the app is on the server within 15
  minutes, five times out of five, on battery; or Settings says plainly when it will be sent. *Finishes* S11.10.
- **S24.4 Tests where people are** (M, **B**). CI runs the tests of `shared/io` and `shared/sync` on Windows too, and one
  short path through the interface on an Android emulator and an iPhone simulator: add, study, undo, restart, export.
  *Done when* a fault made on purpose in each is caught. *Finishes* what 1.0 needs of S13.5.
- **S24.5 The lost phone** (S, **B**). Cards are kept out of both systems' cloud backups, on purpose. So a person without
  sync who loses a phone loses everything, and the app never says so. ◆ One line in Settings, Data, while sync is off:
  "Your cards are only on this device", with "Export…" beside it. *Done when* it is there and gone once sync works.
  *Sanjee:* decides again for the iPhone, where leaving the cards out is only a default.
- **S24.6 A month in use** (S of work, **C**). `docs/dogfood.md`, a line for each annoyance. *Done when* the last two
  weeks before 1.0 brought no lost card, no crash without a fix, and nothing that stops a session. *Finishes* S13.10.

### E25 — The first ten minutes

- **S25.1 A deck to try** ◆ (M, **A**). On the empty first screen, one sentence on what the app does, and "Try a small
  deck": about 15 cards that Sanjee owns the rights to, one of each type, that teach the app by being studied. *Done when*
  somebody new gives their first answer within a minute, and the deck goes away like any other. It gives Apple's
  reviewers something to look at too.
- **S25.2 The first grades** ◆ (S, **B**). Under the four buttons, for the first ten answers only: "Good is the usual
  one." No tour and no arrows. *Done when* it goes by itself and is never seen by somebody who imported a schedule.
- **S25.3 Bringing an Anki deck on a phone** (S, **B**). The commonest first act of the people most likely to come. Try
  it from Files, a browser's downloads, a mail and a cloud drive, on both systems. *Done when* each way leads to the sheet
  before the import, or the guide says which don't.
- **S25.4 Sync for people without a server** (**C**, *Sanjee decides*). Today sync needs a WebDAV address, which most
  people have never heard of. Google Drive (S11.5) is an L, and Google's checks come on top. *Recommended:* 1.0
  without it, said openly in the listing, as the plan already allows; Drive follows as the first large update.
- **S25.5 Three strangers** (S, **B**). Three people who don't know the app each try to import or write five cards and
  study them, while somebody watches and says nothing. *Done when* it has been done, and whatever stopped two of the
  three is mended. This is worth more than another round of guesses in this file.

### E26 — Paper cuts on the screens

- **S26.1 Large text on a phone** (S, **B**). At 200 % the actions under the card wrap or get room instead of ending in
  "B…", and the question keeps its distance from the line above. *Done when* no button on any screen of
  `phone-large-text` is cut, and a test says so. *Finishes* that part of S13.4.
- **S26.2 Errors that say what to do** (M, **B**). Every message is read once by somebody who didn't write it. The
  worst first: the ones on connecting to sync, which are S16.7. "Something went wrong with your collection" has to
  offer the backups and a report (S28.2). *Done when* each message says what happened, whether cards are safe, and the
  next step.
- **S26.3 Waiting that shows** ◆ (S, **B**). Importing 100,000 cards took a minute on an emulator. *Done when* anything
  longer than two seconds shows how far it is, where that is known, and an import can be cancelled with nothing changed.
- **S26.4 Real devices, side by side** (M, **C**). Each view on a real phone, tablet and desktop beside its artboard:
  touch feel, haptics, scrolling, the keyboard over the form, the icon among others. *Done when* differences are
  mended or in `design/README.md`. *Finishes* S10.6.
- **S26.5 Speed on real devices** (M, **C**). The budgets of S13.1 on a phone about four years old and an iPhone, and a
  baseline profile for Android. *Done when* `PERFORMANCE.md` has the numbers, and each budget is met or changed with a
  reason. *Finishes* S13.1.

### E27 — Usable by everyone

- **S27.1 A session by ear** (M, **B**). With TalkBack on a phone, VoiceOver on an iPhone and on a Mac, screen covered:
  import, study ten cards, undo, add one, find it in Browse. *Done when* all of it can be done, and focus goes to the
  answer when it is shown and to the next card after a grade. *Finishes* S13.2.
- **S27.2 Windows' and Linux' own readers** (S, **C**). The same with Narrator or NVDA, and Orca. Compose may not allow
  all of it. *Done when* the guide says honestly what works.
- **S27.3 Japanese typing** (S, **B**). By hand on Android and on Windows, macOS and Linux, with the usual input methods.
  *Done when* 20 cards can be typed without a lost or doubled character. *Finishes* S1.3.

### E28 — When something goes wrong

- **S28.1 Help inside the app** ◆ (S, **A**). In About: "User guide", "Privacy", "Report a problem" and "What's new". Apple
  [requires the link to the privacy policy inside the app](https://developer.apple.com/app-store/review/guidelines/)
  (5.1.1), and an easy way to reach the developer (1.5). *Done when* each opens on all five systems, and says something
  sensible without a network. *Finishes* S10.7. *Needs* S23.4.
- **S28.2 A report the person sends** ◆ (M, **B**). After a crash, at the next start: "Flashdance closed unexpectedly. Your
  cards are safe", said only once that has been checked, with "Show report…". The report has the version, the system, the
  place in the code and counts, and never a word of a card, a file's name, an address or a password. It is shown whole and
  goes nowhere until the person shares it. *Done when* a crash made on purpose gives a readable report on each system, and a
  test with marked cards finds none of their words in it. The promise in `docs/privacy.md` stays true.
- **S28.3 Where reports land** (S, **A**). A form for problems on GitHub that asks for the version and system, and warns
  that it is public; the mail address for everyone else. *Done when* `SECURITY.md` says how to report a weakness in
  private.
- **S28.4 Help for what will be asked** (S, **C**). Ten questions with short answers in the guide: moving to a new phone,
  sync that doesn't, sounds that don't play, coming from Anki, getting everything out again. *Finishes* S14.7.

### E29 — Releases without fear

- **S29.1 One version number** (S, **A**). The version is written in one place for all five systems, and the numbers that
  the stores compare rise with each build. *Done when* a release with a number that doesn't rise fails in CI.
- **S29.2 Signing** (M each, **B** for phones, **C** for desktops).
  - *Android:* a signed bundle, and an APK for GitHub. From 2027 Google wants
    [developers to be verified](https://developer.android.com/developer-verification/guides) for apps from outside its
    store as well, worldwide; the Play account counts for that.
  - *Apple:* TestFlight for phones, and a signed and notarised Mac app, all from the one account.
  - *Windows:* the plan says unsigned (D9), and Windows then warns strongly. For a person in the US or Canada Microsoft's
    own signing is [about 10 USD a month](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/code-signing-options),
    and warnings go only as the app gets known. [SignPath](https://signpath.org/terms) signs open-source projects for
    free, under its own name and if it accepts them. *Recommended:* ask SignPath first.

  *Done when* a stranger's Mac opens the app with no detour, and keys are in CI's protected secrets, which pull requests
  can't reach. *Finishes* S14.2, S14.3 and S14.5, but for the listings.
- **S29.3 A release from a tag** (L, **A** for desktops, **B** for phones). A tag makes a draft with all packages, their
  checksums and the text from `CHANGELOG.md`; a person looks and presses publish. *Done when* 0.2.0 was made in this way,
  with the new icon and the licence. *Finishes* S14.6.
- **S29.4 News of an update** ◆ (M, **C**). Stores and package managers do it themselves. For the desktop packages:
  "Look for updates" in About, by hand, and a switch to do it weekly that is **off at first**, since the privacy page says
  that nothing but sync uses the network. It opens the page and installs nothing. *Done when* it sends no more than an
  ordinary request, and `docs/privacy.md` names it.
- **S29.5 The bad release** (S, **B**). Written down and tried once: how to stop a rollout, what to do when a new version
  has changed the database and the old one refuses it, how to tell people. *Done when* a backup from before the
  update has been restored in the older version, by the guide alone.
- **S29.6 Package managers** (M, later). winget, Homebrew, Flathub, AUR. Each brings updates for free and asks for upkeep.

### E30 — The stores

- **S30.1 Twelve testers** (S of work, at least 14 days, **B**, *Sanjee finds them*). A personal Play account made since
  November 2023 needs [12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en)
  before it may publish, and then a review of about a week. Google asks what testers did and what was changed. So start
  looking at gate A. *Done when* production access is granted. **This is the longest wait of all.**
- **S30.2 The listing** (M, **C**). Name, short text, pictures made from the screenshot tests with cards of our own, for
  phone and tablet. It says what doesn't come along from Anki and that sync needs a server. Anki is named once, as a
  format it reads, and not in the title. *Finishes* S14.1.
- **S30.3 The forms** (S, **C**). Privacy answers, age rating, encryption (`Info.plist` has no answer yet), and for the EU
  whether Sanjee is a [trader](https://developer.apple.com/news/upcoming-requirements/). *Done when* each answer is
  written down in the repository with its reason, so that the next release gives the same.
- **S30.4 Something for the reviewer** (S, **C**). Reviewers can't try sync without a server. *Done when* the notes
  explain it, with a throwaway login for a test server that holds made-up cards, or a film of it.
- **S30.5 A page** (S, **C**). What it is, five pictures, the downloads, guide, privacy, contact. *Finishes* S14.7.
- **S30.6 The README, once more** (S, **A**). Its table of platforms says what is true on the day of the release.

## 4. When it isn't ready

Whatever the list says, **1.0 waits** while one of these holds:

1. A way is known to lose a card or a review, however rare.
2. An update from any released version hasn't been tried with real data.
3. There is a system in the listing on which nobody has studied for a week.
4. A person can't get their cards out again.
5. The app or its page says something that isn't so.

If one platform holds the others up, it leaves the listing and follows later. That is most likely Windows or the Mac with
an Intel chip, for want of a person who uses them.

## 5. What 1.0 does without

- **Everything in `backlog.md`.** Nothing there makes the app safer to hand to a stranger.
- **Google Drive**, if S25.4 is decided as recommended.
- **Translations.** One language done well comes first. The words in the code (§2) are moved out when a second one is
  wanted.
- **A light theme, widgets, FSRS, pictures by hand.** They are in `plan.md` §6. Of these, adding a picture by hand is what
  testers will probably miss first; count how many say so.
- **Analytics.** They would tell us where people get stuck, and break the promise that nothing is collected. S25.5 and
  the reports people send have to do.
- **Automatic updates on the desktop.** They need signing on every system first, and are the most dangerous code an app
  can have.

## 6. Questions for Sanjee

1. **Keep the name Flashdance?** Recommended: search before anything else is made permanent, and have a second name ready.
2. **Is 124 USD for the first year all right, and 99 a year after that?** Recommended: yes, both stores, but only once the
   name is settled. Without Apple's part there is no iPhone app for others and no Mac app that opens without a detour.
3. **May your legal name and country stand on Google Play?** That is Google's rule for personal accounts. The alternative
   is an organisation, which needs a registered one.
4. **Can you find 12 people with Android phones for two weeks?** If not, 1.0 can start with desktops and the iPhone, and
   an APK on GitHub.
5. **1.0 without Google Drive?** Recommended: yes, and said openly.

## What this rests on

The findings in §2 were read in the code or seen in the stored screenshots. Store rules, prices and signing were looked
up on 2026-12-25 and 26 and change often: look again before paying. The trade mark search was one short look on the web.
Sizes are guesses, and waiting for people, accounts and reviews will take longer than the work.
