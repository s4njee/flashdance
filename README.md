<p align="center">
  <img src="packaging/linux/icons/256.png" width="128" height="128" alt="Flashdance's icon: a stack of lined index cards on dark blue, the one in front saying 2×4">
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
  <img src="https://img.shields.io/badge/status-early_development-C93C42" alt="Status: early development">
</p>

<p align="center">
  <img src="docs/images/linux-study.png" width="74%" alt="Studying on the desktop: a card with a drawing of a mountain, the character 山, its meaning and reading, and the buttons Again, Hard, Good and Easy">
  <img src="docs/images/android-study.png" width="20.5%" alt="The same card on an Android phone">
</p>

Flashdance shows you a card, you try to remember what is on its back, and you say how well it went. Cards you know come
back after days, then weeks, then months. Cards you forget come back in minutes.

**Flashdance is in early development.** There are no releases yet. For the desktop there are
[test packages](#installing-it-on-a-desktop); for phones you build it yourself.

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
| **macOS** (M chip, Intel) | Used by hand on one Mac with an M chip. Setting up sync, restoring a backup and VoiceOver haven't been tried by hand there yet. The Intel package is only tried by GitHub's machines. |
| **Android** (8 or later) | Used by hand on emulators of a phone, a tablet and a foldable, not yet on a real device. |
| **iOS** (16 or later) | Used by hand on a simulated iPhone. Not tried on a real iPhone, or on an iPad. |
| **Windows** (x64) | GitHub's machines install it, start it and remove it. No person has used it yet. |

[`plan.md`](plan.md) lists what is open.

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
git ignores: see `apps/ios/Flashdance.xcconfig`.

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

Flashdance is under the [MIT License](LICENSE), © 2026 Sanjee Yogeswaran.

Work by others keeps its own licence. The interface font is Xcalibur Inter, made from
[Inter](https://github.com/rsms/inter), under the [SIL Open Font License](design/licences/Inter-LICENSE.txt). On the
desktop, JLayer (LGPL 2.1) plays MP3 files, and the packages bring their own Java (GPL 2 with the Classpath Exception).
The full list, with the texts, is in the app under Settings, Licences, and in
[`notices`](shared/ui/src/commonMain/composeResources/files/notices).

Anki is a separate project. Flashdance is not connected with it.
