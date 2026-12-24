<p align="center">
  <img src="packaging/linux/icons/128.png" width="96" height="96" alt="Flashdance's icon: two white cards on black">
</p>

<h1 align="center">Flashdance</h1>

<p align="center">
  Flashcards with spaced repetition, for phone and desktop, in one shared Kotlin codebase.
</p>

<p align="center">
  <a href="https://github.com/s4njee/flashdance/actions/workflows/ci.yml"><img src="https://github.com/s4njee/flashdance/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.5.0">
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-4285F4?logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.13.0">
  <img src="https://img.shields.io/badge/platforms-Android_%7C_iOS_%7C_Linux_%7C_macOS-555555" alt="Platforms: Android, iOS, Linux, macOS">
  <img src="https://img.shields.io/badge/status-early_development-C93C42" alt="Status: early development">
</p>

<p align="center">
  <img src="docs/images/linux-study.png" width="74%" alt="Studying on the desktop: a card with a drawing of a mountain, the character 山, its meaning and reading, and the buttons Again, Hard, Good and Easy">
  <img src="docs/images/android-study.png" width="20.5%" alt="The same card on an Android phone">
</p>

Flashdance shows you a card, you try to remember what is on its back, and you say how well it went. Cards you know come
back after days, then weeks, then months. Cards you forget come back in minutes.

**Flashdance is in early development.** There are no releases yet, so for now you build it yourself.

Until December 2026 it was called Recto. If you used it under that name, see
[how your cards come along](docs/user-guide.md#if-you-used-recto).

## What it does

- **Study** with spaced repetition (SM-2), daily limits for new cards and reviews, and undo for nearly everything.
- **Write cards** with a front and a back, in both directions, or as sentences with gaps to fill (cloze).
- **Browse** all cards with search, filters and sorting, and change several at once.
- **Statistics:** what is due in the coming days, how many cards you know well, the ones you forget most, and a
  heatmap of your reviews.
- **Import Anki decks** (`.apkg`) with their pictures, sounds and schedules, and tables (`.csv`, `.tsv`).
- **Export** everything as one archive, or the cards as a table. Flashdance also makes daily backups.
- **Sync** through a WebDAV folder of your own, such as Nextcloud. There is no Flashdance account.

Not everything in an Anki deck comes along: card layouts, colours and formulas don't.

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

## Where it runs

| Platform | State |
|---|---|
| **Linux** (x64) | Used by hand as a package: studying, import, export and sync. |
| **macOS** (M chip) | Used by hand on one Mac. Setting up sync, restoring a backup and VoiceOver haven't been tried by hand there yet. |
| **Android** (8 or later) | Used by hand on emulators of a phone, a tablet and a foldable, not yet on a real device. |
| **iOS** (16 or later) | Used by hand on a simulated iPhone. Not tried on a real iPhone, or on an iPad. |
| **Windows** | Set up to build, but nobody has tried it. |

Known problem: on Linux, Java's launcher reports a crash each time Flashdance is closed. It happens after Flashdance has ended,
and no lost data has been seen. [`plan.md`](plan.md) lists everything else that is open.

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
| Android, on a connected device | `./gradlew :apps:android:installDebug` | Flashdance on the device |
| iOS, on a Mac with Xcode | open `apps/ios/Flashdance.xcodeproj` and run it | Flashdance in the simulator |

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
| `packaging` | Linux and macOS packages |
| `spikes` | Early experiments and what they measured. The app doesn't use them |

## Your data

Your cards stay on your device. Flashdance collects nothing, and has no advertising, analytics or crash reports. If you set
up sync, your cards go to the server you enter and nowhere else. The connection is encrypted; Flashdance does not encrypt
the files on the server, so whoever runs it can read them. More in [`docs/privacy.md`](docs/privacy.md), which is still
a draft.

## More to read

- [User guide](docs/user-guide.md)
- [Plan: milestones, decisions and what is open](plan.md)
- [Changelog](CHANGELOG.md)
- [Performance: goals and measurements](PERFORMANCE.md)
- [Design notes](design/README.md)

## Licence

No licence has been chosen for Flashdance's code yet. Until then all rights are reserved.

Work by others keeps its own licence. The interface font is Xcalibur Inter, made from
[Inter](https://github.com/rsms/inter), under the [SIL Open Font License](design/licences/Inter-LICENSE.txt). On the
desktop, JLayer (LGPL 2.1) plays MP3 files. The full list, with
the texts, is in the app under Settings, Licences, and in
[`notices`](shared/ui/src/commonMain/composeResources/files/notices).

Anki is a separate project. Flashdance is not connected with it.
