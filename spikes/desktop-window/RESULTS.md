# S1.6 Desktop window

2026-12-21. **Linux only.** macOS and Windows wait for CI's packages and someone to open them. The
packaged app ran in a private KWin Wayland session at 1600 × 1000, scale 1. The machine was under
heavy load from other work (load average about 90 on 32 threads), so times are worse than normal.

| | |
|---|---|
| Launch to a visible window | 3.7 s the first time, then 1.8 s |
| Memory with one card showing | 214 MB resident |
| Unpacked size | 130–136 MB: 86 MB Java runtime, the rest app and Skia |
| Minimum window size | Works: asked for 400 × 300, stayed at 820 × 560 with the frame |

- **Title bar (G17): the system's**, as proposed. KWin draws it; nothing to build on Linux.
- The size given to `rememberWindowState` includes the title bar, so content is 36 px shorter.
- **Found in M2, missed here: the window did not follow a resize.** KWin 6.8 on Wayland no longer puts X11
  windows inside a frame window, and Java 21 ignores moves and resizes until that happens. The window's edge
  moved, the interface did not. `apps/desktop/.../PlasmaWindows.kt` works around it.
- **A second copy started and opened a second window.** Since S3.8 it asks the first to come forward and
  ends (`OnlyCopy.kt`); tried with the package, also after killing the first copy.
- **Each launch leaves a core dump** ("pure virtual method called"). It is the packaging launcher of JDK
  21, which aborts as its helper process exits; the app is another process and is not affected. Package
  with a newer JDK in S14.4 and look again.
- The window class is `dev-flashdance-desktop-MainKt`. Set it to `flashdance` before packaging, or the
  launcher icon will not match the window (S14.4).
- Start-up misses S13.1's 1.5 s under this load. Measure again on a quiet machine before spending
  effort; then trim the runtime's modules and try class-data sharing.

**Not checked:** fractional scaling, the JetBrains Runtime's Wayland toolkit (goes with S1.3), macOS,
Windows.
