#!/usr/bin/env python3
"""Derive Android and iOS app icons from the generated Homa artwork."""

from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
SOURCE = Path(__file__).parent / "Transform_this_app_icon_into_a_2026-11-26T08-59-25.png"

IOS_ICON = ROOT / "ios/Homa/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png"
PLAY_ICON = ROOT / "assets/icon-source/play-store-512.png"
ANDROID_RES = ROOT / "android/app/src/main/res"

GRADIENT_TOP = (14, 74, 63)
GRADIENT_BOTTOM = (4, 30, 25)


def keyed_artwork():
    """Remove the white studio background, preserving gold highlights."""
    src = Image.open(SOURCE).convert("RGB")
    src = src.resize((1024, 1024), Image.LANCZOS)
    out = Image.new("RGBA", src.size)
    src_px = src.load()
    out_px = out.load()
    for y in range(src.height):
        for x in range(src.width):
            r, g, b = src_px[x, y]
            spread = max(r, g, b) - min(r, g, b)
            low = min(r, g, b)
            if low >= 248 and spread <= 12:
                alpha = 0
            elif low >= 198 and spread <= 20:
                alpha = int(255 * (248 - low) / 50)
            else:
                alpha = 255
            out_px[x, y] = (r, g, b, max(0, min(255, alpha)))
    # Pull the matte in slightly to kill the residual white antialias fringe.
    alpha = out.getchannel("A").filter(ImageFilter.MinFilter(5))
    alpha = alpha.filter(ImageFilter.GaussianBlur(0.8))
    out.putalpha(alpha)

    # Remove tiny white specks that were baked into the generated highlights.
    px = out.load()
    for y in range(1, out.height - 4):
        for x in range(1, out.width - 4):
            r, g, b, a = px[x, y]
            if a > 0 and min(r, g, b) > 228 and (max(r, g, b) - min(r, g, b)) < 18:
                px[x, y] = px[x, y + 4]

    bbox = out.getbbox()
    return out.crop(bbox)


def gradient(size, top=GRADIENT_TOP, bottom=GRADIENT_BOTTOM):
    strip = Image.new("RGB", (1, 256))
    for y in range(256):
        t = y / 255
        strip.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    return strip.resize((size, size), Image.BICUBIC).convert("RGBA")


def with_glow(base):
    glow = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    s = base.size[0]
    d.ellipse((s * 0.12, s * 0.05, s * 0.88, s * 0.70), fill=(255, 255, 255, 26))
    glow = glow.filter(ImageFilter.GaussianBlur(s * 0.09))
    return Image.alpha_composite(base, glow)


def place_artwork(base, art, fraction):
    target = int(base.width * fraction)
    ratio = min(target / art.width, target / art.height)
    scaled = art.resize((int(art.width * ratio), int(art.height * ratio)), Image.LANCZOS)
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    layer.paste(scaled, ((base.width - scaled.width) // 2, (base.height - scaled.height) // 2))
    return Image.alpha_composite(base, layer)


def save_full_icon(art, size, path):
    # The artwork is already a square tile; fill the canvas with it and let the
    # matching gradient show only in the tile's rounded corners.
    base = gradient(size)
    icon = place_artwork(base, art, 1.0)
    icon.convert("RGB").save(path, quality=95)


def main():
    art = keyed_artwork()
    art.save(ROOT / "assets/icon-source/homa-artwork-transparent.png")

    IOS_ICON.parent.mkdir(parents=True, exist_ok=True)
    save_full_icon(art, 1024, IOS_ICON)
    save_full_icon(art, 512, PLAY_ICON)

    # Android adaptive icon: transparent foreground, opaque background.
    drawable = ANDROID_RES / "drawable-xxxhdpi"
    drawable.mkdir(parents=True, exist_ok=True)
    fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
    fg = place_artwork(fg, art, 0.62)
    fg.save(drawable / "homa_launcher_foreground.png")
    with_glow(gradient(432)).convert("RGB").save(drawable / "homa_launcher_background.png")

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
        save_full_icon(art, size, target / "ic_launcher.png")
        save_full_icon(art, size, target / "ic_launcher_round.png")

    print("generated:", IOS_ICON, PLAY_ICON, drawable)


if __name__ == "__main__":
    main()
