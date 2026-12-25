"""Draw the mod icon, the logos, and the GitHub social preview.

The icon is pixel art on a 32x32 grid: a boombox with a speaker on the left and a camera lens on the right.
Requires Pillow (`pip install pillow`). Run from the repository root:

    python scripts/generate_brand_assets.py
"""
from __future__ import annotations

from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
BRANDING = ROOT / "docs" / "branding"
MOD_ICONS = (
    ROOT / "common" / "src" / "main" / "resources" / "assets" / "celerant_boombox" / "icon.png",
    ROOT / "neoforge" / "src" / "main" / "resources" / "icon.png",
)
SCENE = ROOT / "docs" / "media" / "drift.jpg"

INK, PANEL = "0d0719", "1b1130"
SHELL, SHELL_LIGHT, SHELL_SHADE, SHELL_DARK = "d9d1f0", "ffffff", "a294cc", "8677b4"
PINK, PINK_LIGHT, CYAN, CYAN_LIGHT, YELLOW = "ff4fa3", "ffc2e2", "22d3ee", "c8f7ff", "ffd36b"
NIGHT = ("150c2c", "190f34", "1e123d", "231547", "291851", "2f1b5c")
SUN = ("ffb35c", "ff9a66", "ff7d7a", "ff6391", "e94fa0", "b843a8")

# 5x7 letters, one string per row.
LETTERS = {
    "A": "01110 11011 11011 11111 11011 11011 11011", "B": "11110 11011 11011 11110 11011 11011 11110",
    "C": "01111 11000 11000 11000 11000 11000 01111", "E": "11111 11000 11000 11110 11000 11000 11111",
    "L": "11000 11000 11000 11000 11000 11000 11111", "M": "10001 11011 11111 11111 10101 10001 10001",
    "N": "10001 11001 11101 11111 10111 10011 10001", "O": "01110 11011 11011 11011 11011 11011 01110",
    "R": "11110 11011 11011 11110 11110 11011 11011", "T": "11111 11111 00100 00100 00100 00100 00100",
    "X": "11011 11011 01110 00100 01110 11011 11011",
}


def rgb(value: str) -> tuple[int, int, int, int]:
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def sun(y: int) -> str:
    return SUN[max(0, min(len(SUN) - 1, (y - 2) // 2))]


def icon() -> Image.Image:
    image = Image.new("RGBA", (32, 32))
    pixels = image.load()

    def rect(x0: int, y0: int, x1: int, y1: int, color: str) -> None:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                pixels[x, y] = rgb(color)

    def disc(cx: float, cy: float, radius: float, color) -> None:
        for y in range(32):
            for x in range(32):
                if (x + .5 - cx) ** 2 + (y + .5 - cy) ** 2 <= radius * radius:
                    pixels[x, y] = rgb(color(y) if callable(color) else color)

    # A neon sun at night over a wet street.
    for y in range(32):
        rect(0, y, 31, y, NIGHT[min(len(NIGHT) - 1, y // 5)])
    disc(16, 16, 14.2, sun)
    rect(0, 29, 31, 31, NIGHT[0])
    for x0, x1, y, color in ((5, 11, 30, "8c2f6c"), (7, 10, 31, "5a2150"), (20, 26, 30, "1a6f8c"),
                             (21, 24, 31, "174a66"), (13, 17, 30, "4a3a72")):
        rect(x0, y, x1, y, color)

    # The handle, then the shell. The light comes from above.
    rect(8, 5, 23, 5, INK)
    rect(7, 6, 24, 11, INK)
    rect(8, 6, 23, 6, SHELL_LIGHT)
    for x in (8, 23):
        rect(x, 7, x, 11, SHELL_SHADE)
    for y in range(8, 11):
        rect(10, y, 21, y, sun(y))
    rect(3, 10, 28, 29, INK)
    rect(2, 11, 29, 28, INK)
    rect(3, 11, 28, 28, SHELL)
    rect(3, 11, 28, 11, SHELL_LIGHT)
    rect(3, 27, 28, 27, SHELL_SHADE)
    rect(3, 28, 28, 28, SHELL_DARK)

    # The level meter.
    rect(4, 13, 27, 16, PANEL)
    for i, level in enumerate((1, 2, 3, 2, 4, 3, 1, 2, 4, 3, 2)):
        for step in range(level):
            pixels[5 + 2 * i, 16 - step] = rgb((CYAN, CYAN, PINK, YELLOW)[step])
    pixels[26, 14] = rgb("ff3b3b")  # recording

    # Left a speaker, right a lens.
    for cx, ring, light, middle in ((8.5, PINK, PINK_LIGHT, "ff8cc6"), (23.5, CYAN, CYAN_LIGHT, "2f6bff")):
        disc(cx, 22.5, 4.6, INK)
        disc(cx, 22.5, 3.7, ring)
        disc(cx, 22.5, 2.6, "24143f")
        disc(cx, 22.5, 1.5, middle)
        pixels[int(cx) - 1, 21] = pixels[int(cx) - 2, 20] = rgb(light)

    # Play.
    rect(14, 19, 17, 25, PANEL)
    for row, width in enumerate((1, 2, 3, 4, 3, 2, 1)):
        rect(14, 19 + row, 13 + width, 19 + row, YELLOW)

    for x, y in ((0, 0), (1, 0), (0, 1)):
        for corner in ((x, y), (31 - x, y), (x, 31 - y), (31 - x, 31 - y)):
            pixels[corner] = (0, 0, 0, 0)
    return image


def word(text: str, color: str) -> Image.Image:
    image = Image.new("RGBA", (6 * len(text) - 1, 7))
    for i, letter in enumerate(text):
        for y, row in enumerate(LETTERS[letter].split()):
            for x, on in enumerate(row):
                if on == "1":
                    image.putpixel((6 * i + x, y), rgb(color))
    return image


def grow(art: Image.Image, scale: int) -> Image.Image:
    return art.resize((art.width * scale, art.height * scale), Image.Resampling.NEAREST)


def draw(target: Image.Image, parts) -> Image.Image:
    for art, scale, x, y in parts:
        target.alpha_composite(grow(art, scale), (x, y))
    return target


def logo_parts(ink: str):
    return ((icon(), 9, 36, 36), (word("CELERANT", ink), 12, 372, 86), (word("BOOMBOX", PINK), 14, 372, 188))


def svg(parts, width: int, height: int) -> str:
    lines = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" role="img" '
             'shape-rendering="crispEdges">', "<title>Celerant Boombox</title>"]
    for art, scale, left, top in parts:
        lines.append(f'<g transform="translate({left} {top}) scale({scale})">')
        for y in range(art.height):
            x = 0
            while x < art.width:
                start, color = x, art.getpixel((x, y))
                while x < art.width and art.getpixel((x, y)) == color:
                    x += 1
                if color[3]:
                    lines.append(f'<rect x="{start}" y="{y}" width="{x - start}" height="1" '
                                 f'fill="#{color[0]:02x}{color[1]:02x}{color[2]:02x}"/>')
        lines.append("</g>")
    return "\n".join(lines) + "\n</svg>\n"


def social_preview() -> Image.Image:
    """A frame of Night Shift, darker on the left, with the logo on it."""
    scene = Image.open(SCENE).convert("RGBA").resize((1664, 936), Image.Resampling.LANCZOS).crop((0, 150, 1280, 790))
    shade = Image.new("L", (1280, 1))
    shade.putdata([int(215 * min(1, max(0, (760 - x) / 420))) for x in range(1280)])
    scene.paste(Image.new("RGBA", scene.size, rgb(NIGHT[0])), (0, 0), shade.resize(scene.size))
    parts = ((icon(), 8, 64, 100), (word("CELERANT", SHELL_LIGHT), 9, 64, 388), (word("BOOMBOX", PINK), 10, 64, 471))
    return draw(scene, parts).convert("RGB")


def main() -> None:
    for path in MOD_ICONS:
        grow(icon(), 8).save(path, optimize=True)
    grow(icon(), 16).save(BRANDING / "icon.png", optimize=True)
    for name, ink in (("logo.png", SHELL_LIGHT), ("logo-on-light.png", PANEL)):
        draw(Image.new("RGBA", (1000, 360)), logo_parts(ink)).save(BRANDING / name, optimize=True)
    (BRANDING / "logo.svg").write_text(svg(logo_parts(SHELL_LIGHT), 1000, 360), encoding="utf-8", newline="\n")
    social_preview().save(ROOT / "docs" / "social-preview.png", optimize=True)


if __name__ == "__main__":
    main()
