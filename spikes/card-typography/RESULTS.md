# S1.2 Card typography

2026-12-21. Desktop (Skia on the JVM) at the four artboard sizes, and the Android emulator. iOS not
seen. The stored screenshots in `shared/ui/src/jvmTest/screenshots/specimen` are the evidence.

- **Balanced wrapping: solved.** Compose has no `text-wrap: balance`. `BalancedText` measures the
  text at full width, then searches for the narrowest width that needs no more lines. On all five
  samples the line breaks are the same as Chrome's (`chrome-reference.png`). It costs about nine text
  measurements when a card appears, for text of two to six lines; longer text is left alone.
- **Cloze chip: solved.** The gap stays ordinary text with a no-break space at each end, and the
  chip is drawn behind it from the text layout, one box per line. It wraps, and it needs no inline
  placeholder of a size fixed in advance.
- **Line height.** Compose puts the extra space of a tall line above the text; CSS splits it. The
  theme sets `LineHeightStyle.Alignment.Center` with no trimming, or chips sit too high.
- **600 characters** scroll inside the card on every layout.
- **Japanese fallback (D6).** Android's system font gives Japanese forms. On this desktop the
  fallback was the installed Noto Sans CJK; with no such font the card would show boxes, so bundling
  Noto Sans JP on desktop stands (S4.1). Which regional forms a Chinese- or Korean-language phone
  picks for 直 or 骨 has not been checked; text should carry a Japanese locale if they are wrong.
