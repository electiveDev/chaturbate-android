#!/usr/bin/env python3
"""Generate Android launcher icons, splash art and web assets from assets/logo.png.

Requires Pillow:  python -m pip install pillow
The original logo is never modified; every output is derived deterministically.

The source artwork is a gradient badge on a transparent canvas with a soft glow.
Cropping the badge and letting its own outline define the shape avoids stacking a
second frame (plate + mask + badge), which reads as a double border at icon sizes.
"""

from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "assets" / "logo.png"

BACKGROUND = (7, 9, 42)          # sampled from the logo's dark interior
BADGE_GLOW_MARGIN = 0.02         # keeps a thin rim of the designed glow
BORDER_LUMINANCE = 90            # the gradient ring is the brightest large feature
ADAPTIVE_SCALE = 0.70            # badge corners stay inside a circular mask
LEGACY_SCALE = 0.92
ROUND_SCALE = 0.72            # keeps the badge corners inside a circular mask
SPLASH_SAFE_FRACTION = 2 / 3     # Android 12+ masks a 288dp icon to a 192dp circle
SPLASH_SCALE = 0.62
MONO_THRESHOLD = 55             # keeps the ring continuous after the glow fades

RES = ROOT / "app" / "src" / "main" / "res"
ASSETS = ROOT / "assets"

DENSITIES = {
    "mdpi": 1.0,
    "hdpi": 1.5,
    "xhdpi": 2.0,
    "xxhdpi": 3.0,
    "xxxhdpi": 4.0,
}


def badge_box(art: Image.Image) -> tuple[int, int, int, int]:
    """Square box around the gradient ring, which is not centred in the source."""
    luminance = art.convert("L")
    width, height = art.size
    mid_x, mid_y = width // 2, height // 2
    column = [luminance.getpixel((x, mid_y)) for x in range(width)]
    row = [luminance.getpixel((mid_x, y)) for y in range(height)]
    left = next(i for i, v in enumerate(column) if v >= BORDER_LUMINANCE)
    right = next(i for i in range(width - 1, -1, -1) if column[i] >= BORDER_LUMINANCE)
    top = next(i for i, v in enumerate(row) if v >= BORDER_LUMINANCE)
    bottom = next(i for i in range(height - 1, -1, -1) if row[i] >= BORDER_LUMINANCE)
    half = int(round(max(right - left, bottom - top) * (0.5 + BADGE_GLOW_MARGIN)))
    centre_x, centre_y = (left + right) // 2, (top + bottom) // 2
    return (
        max(0, centre_x - half),
        max(0, centre_y - half),
        min(width, centre_x + half),
        min(height, centre_y + half),
    )


def badge() -> Image.Image:
    """The badge artwork without the empty margin around it."""
    art = Image.open(SOURCE).convert("RGBA")
    return art.crop(badge_box(art))


def plate(size: int, scale: float, mask: str | None = None) -> Image.Image:
    """Badge artwork on the logo's background colour, optionally shape-masked."""
    canvas = Image.new("RGBA", (size, size), BACKGROUND + (255,))
    art_size = max(1, int(round(size * scale)))
    canvas.alpha_composite(badge().resize((art_size, art_size), Image.LANCZOS),
                           ((size - art_size) // 2, (size - art_size) // 2))
    if mask == "circle":
        shape = Image.new("L", (size * 4, size * 4), 0)
        ImageDraw.Draw(shape).ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
        canvas.putalpha(shape.resize((size, size), Image.LANCZOS))
    elif mask == "rounded":
        shape = Image.new("L", (size * 4, size * 4), 0)
        ImageDraw.Draw(shape).rounded_rectangle(
            (0, 0, size * 4 - 1, size * 4 - 1), radius=int(size * 4 * 0.22), fill=255
        )
        canvas.putalpha(shape.resize((size, size), Image.LANCZOS))
    return canvas


def foreground(size: int) -> Image.Image:
    """Transparent layer holding just the badge; the background layer fills the rest."""
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    art_size = max(1, int(round(size * ADAPTIVE_SCALE)))
    canvas.alpha_composite(badge().resize((art_size, art_size), Image.LANCZOS),
                           ((size - art_size) // 2, (size - art_size) // 2))
    return canvas


def monochrome(size: int = 432) -> Image.Image:
    """White glyph cut from the bright parts of the badge, for themed icons."""
    art = foreground(size)
    luminance = art.convert("L")
    alpha = art.getchannel("A")
    mask = Image.new("L", (size, size), 0)
    mask.putdata([
        255 if (lum > MONO_THRESHOLD and a > 90) else 0
        for lum, a in zip(luminance.getdata(), alpha.getdata())
    ])
    # Close single-pixel gaps so the glyph stays solid at 108 px.
    mask = mask.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.MaxFilter(3))
    glyph = Image.new("RGBA", (size, size), (255, 255, 255, 0))
    glyph.putalpha(mask)
    return glyph


def splash(size: int = 512) -> Image.Image:
    """Badge on a dark disc sized to the circle the system keeps of a splash icon."""
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    disc_size = int(round(size * SPLASH_SAFE_FRACTION))
    disc = Image.new("L", (disc_size * 4, disc_size * 4), 0)
    ImageDraw.Draw(disc).ellipse((0, 0, disc_size * 4 - 1, disc_size * 4 - 1), fill=255)
    offset = (size - disc_size) // 2
    canvas.paste(Image.new("RGBA", (disc_size, disc_size), BACKGROUND + (255,)),
                 (offset, offset), disc.resize((disc_size, disc_size), Image.LANCZOS))
    art_size = int(round(disc_size * SPLASH_SCALE))
    canvas.alpha_composite(badge().resize((art_size, art_size), Image.LANCZOS),
                           ((size - art_size) // 2, (size - art_size) // 2))
    return canvas


def save(image: Image.Image, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.suffix == ".webp":
        image.save(path, "WEBP", quality=92, method=6)
    else:
        image.save(path, "PNG", optimize=True)


def preview(path: Path) -> None:
    """Contact sheet for manual review of every generated surface."""
    tiles = [
        plate(192, LEGACY_SCALE, "rounded"),
        plate(192, ROUND_SCALE, "circle"),
        monochrome(192),
        splash(192),
        splash(192),
    ]
    sheet = Image.new("RGBA", (5 * 208 + 16, 224), (255, 255, 255, 255))
    dark = Image.new("RGBA", (5 * 208 + 16, 224), (32, 32, 36, 255))
    for index, tile in enumerate(tiles):
        sheet.alpha_composite(tile, (16 + index * 208, 16))
        dark.alpha_composite(tile, (16 + index * 208, 16))
    both = Image.new("RGBA", (sheet.width, sheet.height * 2 + 8), (128, 128, 128, 255))
    both.paste(sheet, (0, 0))
    both.paste(dark, (0, sheet.height + 8))
    both.save(path, "PNG", optimize=True)


def main() -> None:
    ASSETS.mkdir(exist_ok=True)
    badge().resize((512, 512), Image.LANCZOS).save(ASSETS / "logo-512.png", "PNG", optimize=True)

    for density, factor in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        save(foreground(int(108 * factor)), folder / "ic_launcher_foreground.webp")
        save(plate(int(48 * factor), LEGACY_SCALE, "rounded"), folder / "ic_launcher.webp")
        save(plate(int(48 * factor), ROUND_SCALE, "circle"), folder / "ic_launcher_round.webp")

    save(monochrome(), RES / "mipmap-xxxhdpi" / "ic_launcher_monochrome.webp")
    save(splash(), RES / "drawable-nodpi" / "splash_logo.webp")
    save(plate(256, 0.98, "rounded"), RES / "drawable-nodpi" / "logo_about.webp")

    if "--preview" in sys.argv:
        preview(Path(sys.argv[sys.argv.index("--preview") + 1]))
    print("icons generated")


if __name__ == "__main__":
    main()
