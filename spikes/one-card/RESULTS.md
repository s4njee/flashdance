# S1.1 One card, three platforms

2026-12-21. **Two of three done; the iPhone is open** (no Mac here).

| Platform | Checked on | Result |
|---|---|---|
| Android phone | Emulator, API 36, 1080 × 2400 at 420 dpi | Runs. `images/android-emulator.png` |
| Linux desktop | Packaged app under a private KWin session, through XWayland | Runs. `images/linux-desktop.png` |
| iPhone | Not run | The shared code, with Compose and Room, compiles for `iosArm64` on Linux. The Xcode project in `apps/ios` was written by hand and **has never been opened or built** |

A real Android phone has not been tried either; an emulator says nothing about touch or frame rate.

## Differences from the artboards

- The rounded ends of a cloze gap that wraps: each line's piece has four round corners; CSS rounds
  only the first and last. Left as it is.
- Text is a shade heavier than Chrome's at the same weight (different rasteriser). Not adjustable in
  shared code.
- The specimen shows the card and one button. Edit and Suspend in the card's foot, the headers and
  the grade rails are E6.

## What changed in the plan

- **A phone on its side is 900 dp wide and 400 dp tall**, so width alone gives it the tablet's
  design, whose 80 px button and large type leave the card two lines. Layout must look at height as
  well: under 480 dp tall keeps the phone's sizes, with the rails of G3. Now in §3.4.
- `compileSdk` must be 37.1 or later for this Compose; the project uses 37.2.
