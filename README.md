<p align="center">
  <img src="packaging/linux/icons/256.png" width="128" height="128" alt="Flashdance's icon: a stack of index cards in white, yellow, pink and green on blue">
</p>

<h1 align="center">Flashdance</h1>

<p align="center">
  Flashcards with spaced repetition, for phone and desktop, in one shared Kotlin codebase.
</p>

<p align="center">
  <a href="https://github.com/s4njee/flashdance/actions/workflows/ci.yml"><img src="https://github.com/s4njee/flashdance/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.5.0">
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-4285F4?logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.13.0">
  <img src="https://img.shields.io/badge/platforms-Android_%7C_iOS_%7C_Linux_%7C_macOS_%7C_Windows-555555" alt="Platforms: Android, iOS, Linux, macOS, Windows">
  <a href="https://github.com/s4njee/flashdance/releases/latest"><img src="https://img.shields.io/github/v/release/s4njee/flashdance?label=release&color=C93C42" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-555555" alt="Licence: MIT"></a>
  <img src="https://img.shields.io/badge/status-before_1.0-C93C42" alt="Status: before 1.0">
</p>

<p align="center">
  <img src="docs/images/linux-study.png" width="74%" alt="Studying on the desktop: a card with a drawing of a mountain, the character 山, its meaning and reading, and the buttons Again, Hard, Good and Easy">
  <img src="docs/images/android-study.png" width="20.5%" alt="The same card on an Android phone">
</p>

Flashdance shows you a card, you try to remember what is on its back, and you say how well it went. Cards you know come
back after days, then weeks, then months. Cards you forget come back in minutes.

**It is compatible with [Anki](https://apps.ankiweb.net/) decks.** Anki is a widely used flashcard program that made this
way of learning popular: it asks for each card again around the time you would forget it. People use it for languages,
medicine and much else, and share [thousands of ready-made decks](https://ankiweb.net/shared/decks). Flashdance is a
separate app that opens the same deck files (`.apkg`), so you can start with a shared deck or bring your own:

- **What comes along:** the words on your cards, pictures, sounds, tags and decks, gap (cloze) cards, and, if you like,
  your schedule and past reviews, so that you go on where you left off.
- **What doesn't:** card layouts, colours, formulas and add-ons. Cards become plain text with their pictures and sounds.
- **One way only:** Flashdance reads Anki's files but doesn't write them, and doesn't sync with AnkiWeb. Your cards can
  leave as a table (`.csv`), without schedules, pictures or sounds.

[How to bring your cards from Anki](docs/user-guide.md#bringing-cards-from-anki).

**The app works from end to end.** What is left before 1.0 is mostly trying it on real devices, syncing through Google
Drive, and the app stores. The first release, [0.1.0](https://github.com/s4njee/flashdance/releases/tag/v0.1.0), is out
[for Linux, macOS and Windows](#installing-it-on-a-desktop). For phones you [build it yourself](#building-it).
[Where it stands](#where-it-stands) says what is done and what isn't.

Until December 2026 it was called Recto. If you used it under that name, see
[how your cards come along](docs/user-guide.md#if-you-used-recto).

## What it does

- **Study** with spaced repetition (SM-2), daily limits for new cards and reviews, and undo for nearly everything.
- **Write cards** with a front and a back, in both directions, or as sentences with gaps to fill (cloze). Sort them into
  decks and sub-decks, and tag them.
- **Browse** all cards with search, filters and sorting, and change several at once.
- **Statistics:** what is due in the coming days, how many cards you know well, the ones you forget most, and a
  heatmap of your reviews.
- **Import Anki decks** (`.apkg`, in Anki's old and current formats) with their pictures, sounds and schedules, and
  tables (`.csv`, `.tsv`).
- **Export** everything as one archive, or the cards as a table. Flashdance also makes daily backups and restores them.
- **Sync** your devices through a [WebDAV folder of your own](#sync). There is no Flashdance account.
- **On the desktop**, study, write and browse [with the keyboard alone](docs/user-guide.md#keys). **On phones and tablets**,
  get a daily reminder.

Not everything in an Anki deck comes along: card layouts, colours and formulas don't. Pictures and sounds
come with an import; you can't add them to a card by hand yet.

## Screenshots

These are pictures of the running app, with made-up cards and reviews.

<p align="center">
  <img src="docs/images/linux-decks.png" width="49%" alt="Decks on Linux: 38 cards to study today, a table of decks and a heatmap of reviews">
  <img src="docs/images/linux-browse.png" width="49%" alt="Browse on Linux: a table of cards beside the card that is chosen">
</p>

<p align="center">
  <img src="docs/images/linux-statistics.png" width="49%" alt="Statistics on Linux: reviews due in the next 14 days, cards by state, and the hardest cards">
</p>

<p align="center">
  <img src="docs/images/android-decks.png" width="30%" alt="Decks on an Android phone">
  <img src="docs/images/android-browse.png" width="30%" alt="Browse on an Android phone">
  <img src="docs/images/android-statistics.png" width="30%" alt="Statistics on an Android phone">
</p>

## Where it stands

| Part | State |
|---|---|
| Decks, studying, adding, Browse, Statistics, Settings | Done, in layouts for phone, tablet and desktop |
| Import, export, backups | Done. Of a real Anki deck with pictures and sounds, 2,163 of 2,164 notes came through. Schedules were compared with Anki's own, with simulated reviews |
| Sync over WebDAV | Done, and tested against Nextcloud and Apache. Not yet used every day, or on a real phone |
| A sync server for home | Written, and tested on GitHub's Linux machines. Not yet run at anyone's home |
| Desktop packages | Released as 0.1.0, unsigned |
| Google Drive sync | Not begun |
| App Store and Google Play | Not begun |

And by platform:

| Platform | State |
|---|---|
| **Linux** (x64) | Used by hand as a package: studying, import, export and sync. |
| **macOS** (M chip, Intel) | Used by hand on one Mac with an M chip. Setting up sync, restoring a backup and VoiceOver haven't been tried by hand there yet. The Intel package is only tried by GitHub's machines. |
| **Android** (8 or later) | Used by hand on emulators of a phone, a tablet and a foldable, not yet on a real device. |
| **iOS** (16 or later) | Used by hand on a simulated iPhone, sync included. Not tried on a real iPhone, or on an iPad. |
| **Windows** (x64) | GitHub's machines install it, start it and remove it. No person has used it yet. |

Every push to `main` is tested on Linux, macOS and Windows, on an iPhone simulator and on an Android emulator.
[`plan.md`](plan.md) lists every milestone and what is open in it.

## Installing it on a desktop

Take your file from the [latest release](https://github.com/s4njee/flashdance/releases/latest):

| System | File | How |
|---|---|---|
| Debian, Ubuntu | `…-linux-x64.deb` | `sudo apt install ./flashdance-*.deb` |
| Fedora | `…-linux-x64.rpm` | `sudo dnf install ./flashdance-*.rpm` |
| Arch | `…-x86_64.pkg.tar.zst` | `sudo pacman -U flashdance-*.pkg.tar.zst` |
| Any Linux | `…-linux-x64.tar.gz` | unpack it and run `./install.sh`, for you alone and without `sudo` |
| Mac, M chip | `…-macos-arm64.dmg` | open it and drag Flashdance to Applications |
| Mac, Intel | `…-macos-x64.dmg` | the same |
| Windows | `…-windows-x64.msi` | open it; it installs for you alone |
| Windows, without installing | `…-windows-x64.zip` | unpack it and open `Flashdance.exe` |

`SHA256SUMS` has the checksums: `sha256sum --check --ignore-missing SHA256SUMS`, or `shasum -a 256` on a Mac.

**The packages aren't signed.** macOS refuses to open the app at first;
[what that means](packaging/macos/README.md). Windows may show "Windows protected your PC"; "More info" then offers
"Run anyway". Do that only if you trust where the file came from.

What has changed since the release is in the packages that every push to `main` makes, once it has passed the tests: open
the newest green run under
[Actions, CI](https://github.com/s4njee/flashdance/actions/workflows/ci.yml?query=branch%3Amain+is%3Asuccess) and look for
"Artifacts" at the bottom. You need to be signed in to GitHub, which deletes them after 90 days.

## Sync

Each device holds the whole collection and works offline. When they sync, changes are merged: if two devices changed
the same card, the later change stays, and no review is ever dropped. In a simulation, a million random orders of
events ended with every device the same and no review missing.

You need a server that speaks WebDAV over `https`:

- **One you have**, such as Nextcloud. [How to set it up](docs/user-guide.md#several-devices).
- **A small one of your own**, on a Linux box at home: [`tools/sync-server`](tools/sync-server/README.md) sets up Apache
  in a container, which Tailscale makes reachable from your devices only. It is new; its page says what has been tried.

The user guide also says what to do [if the synced copy is lost](docs/user-guide.md#if-the-synced-copy-is-lost).

## Building it

You need JDK 21, and the Android SDK, whose place you give as `ANDROID_HOME` or as `sdk.dir=…` in `local.properties`.
The wrapper brings Gradle.

```bash
git clone https://github.com/s4njee/flashdance.git
cd flashdance
./gradlew :apps:desktop:run
```

| For | Command | Result |
|---|---|---|
| Linux, with an installer | `./gradlew :apps:desktop:linuxTarball` | `apps/desktop/build/linux` |
| macOS, on a Mac | `./gradlew :apps:desktop:macImage` | `apps/desktop/build/macos` |
| Windows, on Windows | `./gradlew :apps:desktop:windowsInstaller :apps:desktop:windowsZip` | `apps/desktop/build/windows` |
| Android, on a connected device | `./gradlew :apps:android:installDebug` | Flashdance on the device |
| iOS, on a Mac with Xcode | open `apps/ios/Flashdance.xcodeproj` and run it | Flashdance in the simulator |

On your own iPhone it needs your Apple team and an id nobody else uses. Put both into `apps/ios/Local.xcconfig`, which
git ignores: see `apps/ios/Flashdance.xcconfig`. With a free Apple account the app has to be installed again every seven
days.

The Mac app isn't signed with an Apple certificate. [What that means for opening it](packaging/macos/README.md).

Lint and tests run with `./gradlew check`. [`AGENTS.md`](AGENTS.md) has the rest: tests on a device, screenshots,
sample collections and the rules of the code.

## How it is laid out

| Folder | What is in it |
|---|---|
| `shared/core` | The rules: scheduling, commands and undo, settings. Kotlin only |
| `shared/data` | The collection in SQLite (Room), backups, and the files of pictures and sounds |
| `shared/sync` | Syncing, and the WebDAV client (Ktor) |
| `shared/io` | Import and export |
| `shared/ui` | The whole interface, in Compose Multiplatform |
| `apps` | The Android, iOS and desktop apps around it |
| `design` | The artboards the interface follows, and its colours |
| `packaging` | Packages for Linux, macOS and Windows, and what tries them |
| `tools/sync-server` | A sync server for a Linux box at home |
| `spikes` | Early experiments and what they measured. The app doesn't use them |

## Your data

Your cards stay on your device. Flashdance collects nothing, and has no advertising, analytics or crash reports. If you set
up sync, your cards go to the server you enter and nowhere else. The connection is encrypted; Flashdance does not encrypt
the files on the server, so whoever runs it can read them. More in [`docs/privacy.md`](docs/privacy.md), which is still
a draft.

## More to read

- [User guide](docs/user-guide.md)
- [Plan: milestones, decisions and what is open](plan.md)
- [Syncing with a server at home: design and what comes next](backlog-sync.md)
- [Changelog](CHANGELOG.md)
- [Performance: goals and measurements](PERFORMANCE.md)
- [Design notes](design/README.md)

## Licence

Flashdance is under the [MIT License](LICENSE), © 2026 Sanjee Yogeswaran.

Work by others keeps its own licence. The interface font is Xcalibur Inter, made from
[Inter](https://github.com/rsms/inter), under the [SIL Open Font License](design/licences/Inter-LICENSE.txt). On the
desktop, JLayer (LGPL 2.1) plays MP3 files, and the packages bring their own Java (GPL 2 with the Classpath Exception).
The full list, with the texts, is in the app under Settings, Licences, and in
[`notices`](shared/ui/src/commonMain/composeResources/files/notices).

Anki is a separate project. Flashdance is not connected with it.
