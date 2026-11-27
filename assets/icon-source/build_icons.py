#!/usr/bin/env python3
"""Derive flat Android and iOS app icons from the Homa shield-bird artwork."""

from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SOURCE = Path(__file__).parent / "homa-flat-source.jpg"

IOS_ICON = ROOT / "ios/Homa/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png"
PLAY_ICON = ROOT / "assets/icon-source/play-store-512.png"
ANDROID_RES = ROOT / "android/app/src/main/res"

TURQUOISE = (10, 121, 128)
WHITE = (255, 255, 255)


def white_artwork(crop=True):
    """Extract the white silhouette from the flat teal-background source.

    The source is JPEG, so the background is not perfectly uniform. Project each
    pixel onto the teal -> white axis to recover a clean alpha matte, then keep
    the foreground pure white so the generated icons stay flat two-colour.
    """
    src = Image.open(SOURCE).convert("RGB")
    if src.size != (1024, 1024):
        src = src.resize((1024, 1024), Image.LANCZOS)

    dr, dg, db = (WHITE[i] - TURQUOISE[i] for i in range(3))
    denom = dr * dr + dg * dg + db * db
    out = Image.new("RGBA", src.size, (*WHITE, 0))
    src_px = src.load()
    out_px = out.load()
    for y in range(src.height):
        for x in range(src.width):
            r, g, b = src_px[x, y]
            t = ((r - TURQUOISE[0]) * dr + (g - TURQUOISE[1]) * dg + (b - TURQUOISE[2]) * db) / denom
            if t < 0.15:
                alpha = 0
            elif t > 0.85:
                alpha = 255
            else:
                alpha = int((t - 0.15) / 0.70 * 255)
            out_px[x, y] = (*WHITE, alpha)

    if crop:
        bbox = out.getbbox()
        return out.crop(bbox) if bbox else out
    return out


def flat_source():
    """Rebuild the full 1024px tile with an exact flat teal background."""
    base = Image.new("RGBA", (1024, 1024), (*TURQUOISE, 255))
    return Image.alpha_composite(base, white_artwork(crop=False)).convert("RGB")


def place_artwork(base, art, fraction):
    target = int(base.width * fraction)
    ratio = min(target / art.width, target / art.height)
    scaled = art.resize((int(art.width * ratio), int(art.height * ratio)), Image.LANCZOS)
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    layer.paste(scaled, ((base.width - scaled.width) // 2, (base.height - scaled.height) // 2))
    return Image.alpha_composite(base, layer)


def save_full_icon(source, size, path):
    source.resize((size, size), Image.LANCZOS).save(path)


def main():
    art = white_artwork()
    art.save(ROOT / "assets/icon-source/homa-artwork-transparent.png")
    source = flat_source()

    IOS_ICON.parent.mkdir(parents=True, exist_ok=True)
    save_full_icon(source, 1024, IOS_ICON)
    save_full_icon(source, 512, PLAY_ICON)

    # Android adaptive icon: transparent foreground, flat teal background.
    drawable = ANDROID_RES / "drawable-xxxhdpi"
    drawable.mkdir(parents=True, exist_ok=True)
    fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
    # 0.47 keeps the wing tip inside the guaranteed 66dp safe circle of the
    # 108dp adaptive canvas, so circular and squircle masks never clip it.
    place_artwork(fg, art, 0.47).save(drawable / "homa_launcher_foreground.png")
    Image.new("RGB", (432, 432), TURQUOISE).save(drawable / "homa_launcher_background.png")

    # Legacy square icons for launchers that ignore adaptive icons.
    for folder, size in {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }.items():
        target = ANDROID_RES / folder
        target.mkdir(parents=True, exist_ok=True)
        save_full_icon(source, size, target / "ic_launcher.png")
        save_full_icon(source, size, target / "ic_launcher_round.png")

    print("generated:", IOS_ICON, PLAY_ICON, drawable)


if __name__ == "__main__":
    main()
