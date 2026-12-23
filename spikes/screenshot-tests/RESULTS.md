# S1.8 Screenshot tests

2026-12-21. **Works; kept as product code** in `shared/ui/src/jvmTest` (`Screenshots.kt`,
`SpecimenScreenshotTest.kt`).

- `ImageComposeScene` draws a screen off-screen at an exact size with no window or display, so it
  runs on a CI machine as it is. 24 images at the four artboard sizes.
- The comparison allows a colour channel to differ by 24 and 0.1 % of pixels to differ more than
  that. **Not yet proven across machines:** the images were drawn here, and CI has not run. If
  Ubuntu's fonts differ from Arch's, store the images that CI draws.
- Compose resources load over the first few frames; the helper draws five before the one it keeps.
- The images depend on Noto Sans CJK until Noto Sans JP is bundled (S4.1).
