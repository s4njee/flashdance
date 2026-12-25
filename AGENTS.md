# Working on Flashdance

Flashdance is a spaced-repetition flashcard app for Android, iOS and the desktop, in Kotlin
Multiplatform. It was called Recto until 2026-12-23. What still has that name has it on purpose: `plan.md` §4.10.

## Read first

1. `plan.md`: goal, design, architecture, milestones, stories. Stories are the unit of work; name
   the one you are on.
2. `design/README.md`: which artboard shows what. The artboards are the source of truth for look and
   behaviour.
3. `spikes/*/RESULTS.md`: what was measured and decided. Do not decide it again from memory.

## Rules

- `shared/core` depends on the Kotlin standard library, coroutines and kotlinx-datetime only.
- Only `shared/ui` and `apps/*` use Compose. Platform APIs appear only in `apps/*` and in small
  platform source sets.
- No colour or size literal in a view: colours come from `FlashdanceColors`, which a test holds to
  `design/flashdance-tokens.json`. Material components are not used.
- Time enters through a `Clock`; no "now" calls in `core`.
- Each plugin is declared once, in `build-logic`. A plugin with a version in a module breaks the
  Android plugin's class loading.
- Something written for one platform says what the others do instead.
- What a change to the collection does is decided in `core`'s `Editor` and `Rows`, nowhere else. Stores
  only keep rows. A command about many notes says so with `expect`, or each row costs a query of its own.
  A new `Command` gets an inverse and a place in `RandomCommands.kt`.
- Columns marked "Derived" in `Entities.kt` are written only through `Rows`. The codes in `Codes.kt` never
  change meaning.
- State that must outlive a view lives in `FlashdanceGraph` and below it, not in a composable. There is no
  `ViewModel` library. Words shown to people come from `strings.xml`; phrases with numbers or dates from
  core's `Wording`.
- A change to the settings of the collection goes through `FlashdanceModel.changeSettings`; what belongs to the
  device (accent, reminder, window) is in `DeviceSettings` and is not undone.
- `spikes/` is throwaway. Product code never depends on it.
- Changing a synced rule or table, or `SyncEngine`, means re-running the simulation with many runs:
  `./gradlew :shared:sync:jvmTest --tests "*ManyRunsTest*" -Psimulations=1000000` (about four minutes).
- A name in the synced folder holds the id of the device that writes it. No two devices may write one file.

## Before saying something is done

```bash
./gradlew check
```

It runs lint, the shared tests on the JVM and Android's host, the token check and the screenshots.
Then run the app on what you changed.

SQLite does not load on Android's host. After a change in `shared/data` or `shared/io`, with an
emulator or device:

```bash
./gradlew :shared:data:connectedAndroidDeviceTest :shared:io:connectedAndroidDeviceTest
```

- Changing a table: raise `FlashdanceDatabase.VERSION`, add a migration, and commit the new file in
  `shared/data/schemas`. `MigrationTest` then covers it.
- To see what an import makes of a real Anki deck: `./gradlew :shared:io:jvmTest --tests "*RealPackageTest*"
  -Papkg=<file>`. Such decks are other people's: keep them out of the repository and the tests.
- After a change in `WebDavStorage`, try a real server: `./gradlew :shared:sync:jvmTest --tests
  "*WebDavServersTest*" -Pwebdav=<address>,<user>,<password>`, with a throwaway server on this machine.
  Without `-Pwebdav` those tests are skipped. The emulator reaches such a server at `localhost` after
  `adb reverse tcp:<port> tcp:<port>`, in debug builds only.
- After a change in `tools/sync-server`, its CI job `sync-server` must pass. It sets the server up on a real Linux,
  runs the tests of sync through it, and takes it away. On a Mac: `tools/sync-server/README.md`, "Testing it".
- After a change in `shared/io`'s readers, damage many files: `./gradlew :shared:io:jvmTest --tests
  "*ManyDamagedTest*" -Pdamaged=300`, each of the 300 being 300 files. Watch the memory: what it takes should
  not grow.
- After a change in sync, let three devices live for two weeks against a throwaway server: `./gradlew
  :shared:sync:jvmTest --tests "*SoakTest*" -Pwebdav=<address>,<user>,<password> -Psoak=<seed>
  --no-configuration-cache`.
- Fix formatting with `./gradlew ktlintFormat`.
- A new library must be named in `shared/ui/src/commonMain/composeResources/files/notices/index.txt`, with its
  licence's official text; `checkNotices` fails until it is.
- Flashdance is under the MIT License. Take no code from a project whose licence asks for more, such as Anki's AGPL.
- Screenshots are stored in `shared/ui/src/jvmTest/screenshots`. When a change to them is meant, run
  `FLASHDANCE_UPDATE_SCREENSHOTS=1 ./gradlew :shared:ui:jvmTest`, look at every changed image, and commit
  them with the change. They need Noto Sans CJK installed.
- A test of the whole app starts with `appTest(Device.PHONE) { … }` (`AppTest.kt`): a real database with
  the sample cards, a clock that the test moves, `recreate()` for a new activity, `restart()` for a new
  process.
- To compare a view with its artboard: `design/README.md`, "Comparing with the app".

## Running it

Android needs its SDK: `sdk.dir=…` in `local.properties`, or `ANDROID_HOME`.

| What | How |
|---|---|
| Desktop | `./gradlew :apps:desktop:run` |
| Desktop, reloading on save | `./gradlew :apps:desktop:hotRun --auto` |
| Desktop package | `./gradlew :apps:desktop:createDistributable`, then `apps/desktop/build/compose/binaries/main/app/Flashdance/bin/Flashdance` |
| Linux packages | `./gradlew :apps:desktop:linuxTarball`, into `apps/desktop/build/linux`; `packaging/linux/packages.sh` makes the .deb and .rpm from it, `arch.sh` the Arch package |
| Mac app and image (on a Mac) | `./gradlew :apps:desktop:macImage`, into `apps/desktop/build/macos`; what being unsigned means is in `packaging/macos/README.md` |
| The icon, after a change to `design/icon/icon.jpeg` | `python3 design/icon/make.py` |
| Windows installer and zip (on Windows) | `./gradlew :apps:desktop:windowsInstaller :apps:desktop:windowsZip`, into `apps/desktop/build/windows` |
| Try a finished package | `packaging/linux/try.sh` in a container, `packaging/macos/try.sh`, `packaging/windows/try.ps1`; all run `packaging/check.py`, and CI runs them |
| Android | `./gradlew :apps:android:installDebug`, then open Flashdance |
| iOS (on a Mac) | open `apps/ios/Flashdance.xcodeproj` and run; Xcode builds the Kotlin framework itself. A real iPhone needs a team and an id of one's own, in `apps/ios/Local.xcconfig`, never in git |
| A sample collection | `./gradlew :shared:data:runJvm --args="$PWD/sample/flashdance.db"`, or add `--cards 100000` |

Debug menu: Ctrl+Shift+D on the desktop; on touch, a long press on the headline of Decks or on the
wordmark. It switches layout, pointer or touch sizes, and accent, adds the sample cards, and shows every
component. Debug builds have it; the desktop package only with `FLASHDANCE_DEBUG=1`.

Try the desktop package too when a change touches files, settings or a dependency: its Java runtime is cut
down, and what is missing there fails only there.

The package's Java starts with the classes laid out by `shareClasses`, and does not notice when a jar in the package
is another one. Never replace a jar there by hand: make the package again.

## What cannot be checked here

- Without a Mac: linking, running or signing the iOS app. `./gradlew compileKotlinIosArm64` still
  compiles the shared code for iOS on Linux. The macOS job in CI does the rest.
- Without a device: touch feel, frame times, battery, the Japanese keyboards, notifications as the
  maker's Android shows them. An emulator is not evidence for these.
- Say which of these a change leaves unchecked.
