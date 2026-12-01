#!/usr/bin/env python3
"""Generate CashRoute Android launcher PNGs from assets/app-icon.png."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "assets" / "app-icon.png"
ANDROID_RES = ROOT / "android" / "app" / "src" / "main" / "res"
SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def round_icon(image):
    image = image.convert("RGBA")
    side = min(image.size)
    x = (image.width - side) // 2
    y = (image.height - side) // 2
    image = image.crop((x, y, x + side, y + side))
    mask = Image.new("L", (side, side), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, side - 1, side - 1), fill=255)
    image.putalpha(mask)
    return image


def main():
    if not SOURCE.exists():
        raise SystemExit(f"Master icon not found: {SOURCE}")
    master = Image.open(SOURCE).convert("RGBA")
    if master.width != master.height:
        raise SystemExit(
            f"Master icon must be square, got {master.width}x{master.height}")
    for folder, size in SIZES.items():
        target = ANDROID_RES / folder
        target.mkdir(parents=True, exist_ok=True)
        resized = master.resize((size, size), Image.Resampling.LANCZOS)
        resized.save(target / "ic_launcher.png", optimize=True)
        round_icon(resized).save(
            target / "ic_launcher_round.png", optimize=True)
        print(f"Generated {folder}: {size}x{size} (regular + round)")
    print("CashRoute launcher icons generated successfully.")


if __name__ == "__main__":
    main()
