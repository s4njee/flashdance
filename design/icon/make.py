#!/usr/bin/env python3
"""Draws the app's icon for every platform from the wordmark's two cards.

    python3 design/icon/make.py

Needs rsvg-convert and ImageMagick. What it writes is checked in, so a build needs neither.
"""

import re
import struct
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MARK = ROOT / "shared/ui/src/commonMain/composeResources/drawable/icon_wordmark.xml"
CANVAS = "#0c0909"
EDGE = "#383636"
WHITE = "#fafafa"
# The mark stands in a square of 24, and fills 18 of it.
GRID = 24
FILLS = 18

paths = re.findall(r'pathData="([^"]+)"', MARK.read_text())
assert len(paths) == 2


def mark(size: float, share: float) -> str:
    """The cards in the middle of a square, as wide as `share` of it."""
    scale = size * share / FILLS
    at = size / 2 - GRID / 2 * scale
    lines = "".join(f'<path d="{path}"/>' for path in paths)
    return (
        f'<g transform="translate({at:.3f} {at:.3f}) scale({scale:.4f})" fill="none" stroke="{WHITE}" '
        f'stroke-width="2" stroke-linejoin="round">{lines}</g>'
    )


def svg(size: int, plate: str, share: float) -> str:
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 {size} {size}">'
        f"{plate}{mark(size, share)}</svg>\n"
    )


def rounded(size: int, margin: int, radius: int) -> str:
    side = size - 2 * margin - 2
    return (
        f'<rect x="{margin + 1}" y="{margin + 1}" width="{side}" height="{side}" rx="{radius}" '
        f'fill="{CANVAS}" stroke="{EDGE}" stroke-width="2"/>'
    )


def png(source: str, size: int, to: Path) -> bytes:
    to.parent.mkdir(parents=True, exist_ok=True)
    run = ["rsvg-convert", "-w", str(size), "-h", str(size), "-o", str(to)]
    subprocess.run(run, input=source.encode(), check=True)
    return to.read_bytes()


# iOS rounds the corners itself, and wants no transparency.
square = svg(1024, f'<rect width="1024" height="1024" fill="{CANVAS}"/>', 0.54)
ios = ROOT / "apps/ios/Flashdance/Assets.xcassets/AppIcon.appiconset/icon.png"
png(square, 1024, ios)
subprocess.run(["magick", ios, "-alpha", "off", "-strip", f"PNG24:{ios}"], check=True)

# Android cuts out its own shape, and lets only the middle of the picture through for certain.
size, share = 108, 0.36
scale = size * share / FILLS
at = size / 2 - GRID / 2 * scale
lines = "".join(
    f"""
        <path
            android:pathData="{path}"
            android:strokeColor="{WHITE}"
            android:strokeWidth="2"
            android:strokeLineJoin="round" />"""
    for path in paths
)
res = ROOT / "apps/android/src/main/res"
(res / "drawable/ic_launcher_foreground.xml").write_text(
    f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Made by design/icon/make.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{size}dp"
    android:height="{size}dp"
    android:viewportWidth="{size}"
    android:viewportHeight="{size}">
    <group
        android:scaleX="{scale:.4f}"
        android:scaleY="{scale:.4f}"
        android:translateX="{at:.3f}"
        android:translateY="{at:.3f}">{lines}
    </group>
</vector>
"""
)
(res / "mipmap-anydpi").mkdir(exist_ok=True)
(res / "mipmap-anydpi/ic_launcher.xml").write_text(
    """<?xml version="1.0" encoding="utf-8"?>
<!-- Made by design/icon/make.py. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/icon" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
"""
)

# Linux and Windows show the picture as it is.
desktop = svg(512, rounded(512, 16, 104), 0.5)
linux = ROOT / "packaging/linux/icons"
linux.mkdir(parents=True, exist_ok=True)
(linux / "dev.flashdance.app.svg").write_text(desktop)
sizes = (16, 24, 32, 48, 64, 128, 256, 512)
images = {n: png(desktop, n, linux / f"{n}.png") for n in sizes}
for n in (16, 32, 48, 128):
    (ROOT / f"apps/desktop/src/main/resources/icon/{n}.png").parent.mkdir(parents=True, exist_ok=True)
    (ROOT / f"apps/desktop/src/main/resources/icon/{n}.png").write_bytes(images[n])
icons = ROOT / "apps/desktop/icons"
icons.mkdir(exist_ok=True)
(icons / "flashdance.png").write_bytes(images[512])
windows = [linux / f"{n}.png" for n in (16, 24, 32, 48, 64, 128, 256)]
subprocess.run(["magick", *windows, icons / "flashdance.ico"], check=True)

# macOS leaves room around the picture for its shadow.
with tempfile.TemporaryDirectory() as folder:
    mac = svg(1024, rounded(1024, 100, 185), 0.42)
    kinds = {b"icp4": 16, b"icp5": 32, b"ic07": 128, b"ic08": 256, b"ic09": 512, b"ic10": 1024}
    parts = b"".join(
        kind + struct.pack(">I", len(data) + 8) + data
        for kind, data in ((k, png(mac, n, Path(folder) / f"{n}.png")) for k, n in kinds.items())
    )
(icons / "flashdance.icns").write_bytes(b"icns" + struct.pack(">I", len(parts) + 8) + parts)
