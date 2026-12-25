#!/usr/bin/env python3
"""Makes the app's icon for every platform from one picture, `icon.jpeg`.

    python3 design/icon/make.py

Needs Pillow and NumPy. What it writes is checked in, so a build needs neither.

The picture shows a rounded tile on white. Linux, Windows and macOS get the tile, cut out. iOS and Android cut out a
shape of their own, so they get the cards on the tile's blue, which goes on into the corners.
"""

import base64
import io
import struct
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
SOURCE = Image.open(Path(__file__).with_name("icon.jpeg")).convert("RGB")
SIDE = 2048
assert SOURCE.size == (SIDE, SIDE)
MIDDLE = (SIDE - 1) / 2

# Measured in the picture: half the tile's width, and how its corners bend.
TILE = 820
FLAT = 440
BEND = 2.3
# The cards reach this far from the middle.
CARDS = 779
# The card in front, how round its corners are, and the lines on it that are still seen when it is small.
FRONT = [(347, 787), (1559, 515), (1729, 1275), (518, 1548)]
ROUND = 48
LINES = [((376, 913), (1587, 642)), ((424, 1128), (1636, 858)), ((472, 1342), (1682, 1072))]

LANCZOS = Image.Resampling.LANCZOS


def nearness(half: float) -> np.ndarray:
    """How near each place is to the rim of a tile `half` as wide to each side of the middle: 1 on it, 0 well inside."""
    away = np.abs(np.arange(SIDE) - MIDDLE) * TILE / half
    line = (np.maximum(away - FLAT, 0) / (TILE - FLAT)) ** BEND
    return (line[:, None] + line[None, :]) ** (1 / BEND)


def tile_mask(half: float) -> Image.Image:
    """The shape of such a tile, white on black."""
    inside = 1 - nearness(half)
    return Image.fromarray((np.clip(inside * (TILE - FLAT) * half / TILE + 0.5, 0, 1) * 255).astype(np.uint8))


def cards_mask() -> Image.Image:
    """The cards: all that is not blue within the tile, with the writing on it."""
    red, _, blue = SOURCE.split()
    share = np.asarray(red, dtype=float) / np.maximum(np.asarray(blue, dtype=float), 1)
    other = Image.fromarray(np.where(share > 0.55, 255, 0).astype(np.uint8))
    other = ImageChops.multiply(other, tile_mask(TILE - 30).point(lambda value: 255 if value == 255 else 0))
    # A median takes specks away. What the ground cannot reach is writing, and belongs to the cards.
    ground = other.filter(ImageFilter.MedianFilter(5))
    ImageDraw.floodfill(ground, (0, 0), 128)
    cards = ground.point(lambda value: 0 if value == 128 else 255)
    # A little smaller, so that no blue from the ground is left at the edges.
    return cards.filter(ImageFilter.MinFilter(3))


def ground(side: int, cards: Image.Image) -> Image.Image:
    """The tile's blue without cards and shadows, `side` of the picture's pixels wide.

    A smooth surface is laid through what is seen of it, and goes on where the picture has something else.
    """
    step = 8
    near = cards.resize((SIDE // step, SIDE // step)).filter(ImageFilter.MaxFilter(25))
    seen = np.asarray(tile_mask(TILE - 16).resize(near.size)) == 255
    seen &= np.asarray(near) == 0
    small = np.asarray(SOURCE.resize(near.size, Image.Resampling.BOX), dtype=float)

    def terms(x: np.ndarray, y: np.ndarray) -> np.ndarray:
        # Level far from the middle.
        x, y = np.tanh(x), np.tanh(y)
        return np.stack([np.ones_like(x), x, y, x * x, x * y, y * y], axis=-1)

    at = (np.arange(SIDE // step) * step + step / 2 - MIDDLE) / TILE
    x, y = np.meshgrid(at, at)
    weights = np.linalg.lstsq(terms(x[seen], y[seen]), small[seen], rcond=None)[0]
    size = 512
    at = ((np.arange(size) + 0.5) / size - 0.5) * side / TILE
    x, y = np.meshgrid(at, at)
    surface = terms(x, y) @ weights
    # Noise of less than a step of colour hides the steps.
    surface += np.random.default_rng(1).uniform(-0.5, 0.5, surface.shape)
    return Image.fromarray(np.clip(np.rint(surface), 0, 255).astype(np.uint8))


def middle(picture: Image.Image, side: int) -> Image.Image:
    """The middle of a picture, or more than all of it with nothing around."""
    start = (SIDE - side) // 2
    return picture.crop((start, start, start + side, start + side))


def data(picture: Image.Image, kind: str = "PNG", **options) -> bytes:
    to = io.BytesIO()
    picture.save(to, kind, **options)
    return to.getvalue()


def write(to: str, what: bytes) -> None:
    path = ROOT / to
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(what)


cards = cards_mask()

# iOS rounds the corners itself, and wants no transparency.
wide = 2 * TILE
square = ground(wide, cards).resize((wide, wide), Image.Resampling.BICUBIC)
# The picture turns into the surface slowly, so that the tile's corners are not seen.
inner = Image.fromarray((np.clip((0.95 - nearness(TILE)) / 0.2, 0, 1) * 255).astype(np.uint8))
square.paste(middle(SOURCE, wide), mask=middle(inner, wide))
ios = square.resize((1024, 1024), LANCZOS)
write("apps/ios/Flashdance/Assets.xcassets/AppIcon.appiconset/icon.png", data(ios))

# Android cuts out its own shape and may move the layers. Of 108 units a circle of 66 is seen for certain.
side = round(CARDS * 108 / 33)
stack = SOURCE.convert("RGBA")
stack.putalpha(cards)
shadow = Image.new("RGBA", (SIDE, SIDE), (8, 12, 28, 0))
shadow.putalpha(ImageChops.offset(cards, 0, 18).filter(ImageFilter.GaussianBlur(22)).point(lambda value: value // 2))
front = middle(Image.alpha_composite(shadow, stack), side)
back = ground(side, cards)

# Android's themed icons have one colour, so the cards are told apart by gaps.
first = Image.new("L", (SIDE, SIDE))
ImageDraw.Draw(first).polygon(FRONT, fill=255)
# A blur cut at its half rounds the corners.
first = first.filter(ImageFilter.GaussianBlur(ROUND / 2)).point(lambda value: 255 if value > 127 else 0)
wider = first.filter(ImageFilter.GaussianBlur(16)).point(lambda value: 255 if value > 8 else 0)
gap = Image.new("L", (SIDE, SIDE))
pen = ImageDraw.Draw(gap)
for line in LINES:
    pen.line(line, fill=255, width=30)
behind = ImageChops.subtract(cards, wider).point(lambda value: value * 6 // 10)
shape = ImageChops.lighter(behind, ImageChops.subtract(first, gap))
themed = Image.new("RGBA", (SIDE, SIDE), (255, 255, 255, 0))
themed.putalpha(shape)
themed = middle(themed, side)

for name, density in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    pixels = round(108 * density)
    for layer, picture in {"background": back, "foreground": front, "monochrome": themed}.items():
        small = picture.resize((pixels, pixels), LANCZOS)
        webp = data(small, "WEBP", quality=92, method=6, lossless=layer == "monochrome")
        write(f"apps/android/src/main/res/mipmap-{name}/ic_launcher_{layer}.webp", webp)

# Linux, Windows and macOS show the picture as it is.
tile = SOURCE.convert("RGBA")
tile.putalpha(tile_mask(TILE - 1))


def desktop(size: int, share: float) -> Image.Image:
    """The tile, as wide as `share` of a square."""
    return middle(tile, round(wide / share)).resize((size, size), LANCZOS)


images = {size: desktop(size, 480 / 512) for size in (16, 24, 32, 48, 64, 128, 256, 512)}
for size, picture in images.items():
    write(f"packaging/linux/icons/{size}.png", data(picture))
    if size in (16, 32, 48, 128):
        write(f"apps/desktop/src/main/resources/icon/{size}.png", data(picture))
write("apps/desktop/icons/flashdance.png", data(images[512]))
# Linux looks for a drawing too. There is none, so it holds the picture; without it an older icon would stay in place.
inside = base64.b64encode(data(images[512])).decode()
write(
    "packaging/linux/icons/dev.flashdance.app.svg",
    f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="512" height="512" '
    f'viewBox="0 0 512 512"><image width="512" height="512" xlink:href="data:image/png;base64,{inside}"/></svg>\n'.encode(),
)
windows = [images[size] for size in (16, 24, 32, 48, 64, 128, 256)]
sizes = [picture.size for picture in windows]
# As bitmaps, which every part of Windows reads.
write(
    "apps/desktop/icons/flashdance.ico",
    data(windows[-1], "ICO", sizes=sizes, append_images=windows[:-1], bitmap_format="bmp"),
)

# macOS leaves room around the picture for its shadow.
kinds = {b"icp4": 16, b"icp5": 32, b"ic07": 128, b"ic08": 256, b"ic09": 512, b"ic10": 1024}
parts = b"".join(
    kind + struct.pack(">I", len(png) + 8) + png
    for kind, png in ((kind, data(desktop(size, 824 / 1024))) for kind, size in kinds.items())
)
write("apps/desktop/icons/flashdance.icns", b"icns" + struct.pack(">I", len(parts) + 8) + parts)
