# Flashdance for the Mac

`./gradlew :apps:desktop:macImage`, on a Mac with Apple's command line tools, makes `Flashdance.app` and
`apps/desktop/build/macos/flashdance-<version>-macos-arm64.dmg`. It brings its own Java and runs on Macs with an M
chip and macOS 11 or later. On a Mac with an Intel chip it makes `…-macos-x64.dmg`, for those. CI makes both.

`documents.plist.xml` says which files Flashdance opens. `.flashdance` is Flashdance's own; for Anki's packages and for tables it
offers itself without taking them from the app that has them.

## What being unsigned means

The app is signed "ad hoc", without an Apple certificate, and Apple has not seen it. That is enough on the Mac that
built it. It needs no password and no change to the system's settings.

A Mac that got the `.dmg` through a browser, a message or AirDrop marks it as downloaded and refuses to open the app
at first. After one attempt, System Settings, Privacy & Security, offers "Open Anyway" for a while. That is a choice
for whoever trusts where the file came from, and Flashdance never asks anyone to turn a protection off.

A signed and notarised app opens without this. It needs a paid Apple developer account and is part of S14.5.
