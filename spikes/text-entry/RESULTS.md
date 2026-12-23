# S1.3 Text entry and input methods

**Not done.** It needs a person at a keyboard with an input method, and this machine has none
installed (no fcitx5 or ibus package). The risk in §7 stays open.

To close it, type 懐かしい into a plain `BasicTextField` and record, for each: does the composing text
show in place, does the candidate window sit at the caret, does Enter commit without submitting.

1. Linux, KDE Wayland: install `fcitx5-mozc`. Try the stock runtime (XWayland), then the JetBrains
   Runtime with `-Dawt.toolkit.name=WLToolkit`.
2. Android: Gboard with Japanese on a real phone.
3. iPhone, macOS, Windows: the systems' own Japanese input.

Do this before E7 (Add and edit) is designed in detail. Fallback as in §7: XWayland, or adding
Japanese cards on the phone.
