"""Generate the mod icon and GitHub social preview from the gallery screenshot.

Requires Pillow (`pip install pillow`). Run from the repository root:

    python scripts/generate_brand_assets.py
"""
from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
GALLERY = ROOT / "docs" / "gallery" / "01-timeline-camera.png"
ICON_OUT = ROOT / "common" / "src" / "main" / "resources" / "assets" / "celerant_boombox" / "icon.png"
NEOFORGE_ICON_OUT = ROOT / "neoforge" / "src" / "main" / "resources" / "icon.png"
SOCIAL_OUT = ROOT / "docs" / "social-preview.png"
LOGO_OUT = ROOT / "docs" / "branding" / "logo.png"
LOGO_LIGHT_OUT = ROOT / "docs" / "branding" / "logo-on-light.png"

ACCENT = (232, 163, 61, 255)
CYAN = (92, 200, 255, 255)
RED = (255, 92, 102, 255)
BG_TOP = (13, 17, 25, 255)
BG_BOTTOM = (27, 36, 52, 255)


def font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont:
    names = ["segoeuib.ttf", "arialbd.ttf"] if bold else ["segoeui.ttf", "arial.ttf"]
    for name in names:
        path = Path("C:/Windows/Fonts") / name
        if path.is_file():
            return ImageFont.truetype(str(path), size)
    return ImageFont.load_default()


def rounded_mask(size: int, radius: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return mask


def draw_diamond(draw: ImageDraw.ImageDraw, cx: float, cy: float, radius: float, fill) -> None:
    draw.polygon(
        [(cx, cy - radius), (cx + radius, cy), (cx, cy + radius), (cx - radius, cy)],
        fill=fill,
    )


def make_icon() -> Image.Image:
    scale = 4
    size = 256 * scale
    image = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)

    # Vertical gradient background.
    for y in range(size):
        t = y / (size - 1)
        color = tuple(int(BG_TOP[i] * (1 - t) + BG_BOTTOM[i] * t) for i in range(3)) + (255,)
        draw.line([(0, y), (size, y)], fill=color)

    # Subtle vignette border.
    draw.rounded_rectangle(
        (10 * scale, 10 * scale, size - 10 * scale, size - 10 * scale),
        radius=46 * scale,
        outline=(255, 255, 255, 34),
        width=3 * scale,
    )

    # Timeline lane.
    lane_y = 154 * scale
    draw.rounded_rectangle(
        (34 * scale, lane_y - 44 * scale, 222 * scale, lane_y + 70 * scale),
        radius=16 * scale,
        fill=(12, 16, 24, 215),
        outline=(255, 255, 255, 26),
        width=2 * scale,
    )
    draw.rounded_rectangle(
        (52 * scale, lane_y - 22 * scale, 206 * scale, lane_y - 14 * scale),
        radius=4 * scale,
        fill=(42, 51, 66, 255),
    )
    draw.rounded_rectangle(
        (52 * scale, lane_y + 22 * scale, 206 * scale, lane_y + 30 * scale),
        radius=4 * scale,
        fill=(42, 51, 66, 255),
    )

    # Camera keyframes (orange diamonds) and expression keys (cyan squares).
    draw_diamond(draw, 86 * scale, lane_y - 18 * scale, 19 * scale, ACCENT)
    draw_diamond(draw, 146 * scale, lane_y - 18 * scale, 13 * scale, (255, 213, 138, 255))
    draw_diamond(draw, 190 * scale, lane_y - 18 * scale, 13 * scale, ACCENT)
    for x in (82, 132, 184):
        r = 10 * scale
        draw.rounded_rectangle(
            (x * scale - r, lane_y + 26 * scale - r, x * scale + r, lane_y + 26 * scale + r),
            radius=3 * scale,
            fill=CYAN if x != 132 else RED,
        )

    # Playhead.
    draw.rounded_rectangle(
        (120 * scale, lane_y - 50 * scale, 125 * scale, lane_y + 58 * scale),
        radius=2 * scale,
        fill=RED,
    )
    draw_diamond(draw, 122 * scale, lane_y - 50 * scale, 13 * scale, RED)

    # Lens/camera glyph at the top.
    cx, cy = 128 * scale, 70 * scale
    draw.ellipse((cx - 42 * scale, cy - 30 * scale, cx + 42 * scale, cy + 30 * scale),
                 fill=(15, 21, 31, 255), outline=ACCENT, width=7 * scale)
    draw.ellipse((cx - 19 * scale, cy - 19 * scale, cx + 19 * scale, cy + 19 * scale), fill=ACCENT)
    draw.ellipse((cx - 7 * scale, cy - 7 * scale, cx + 7 * scale, cy + 7 * scale), fill=(15, 21, 31, 255))

    image = image.resize((256, 256), Image.Resampling.LANCZOS)
    image.putalpha(rounded_mask(256, 52))
    return image


def make_social_preview() -> Image.Image:
    width, height = 1280, 640
    background = Image.open(GALLERY).convert("RGB")
    # Cover-crop the screenshot to the 2:1 social card.
    bg_ratio = background.width / background.height
    target_ratio = width / height
    if bg_ratio > target_ratio:
        new_w = int(background.height * target_ratio)
        left = (background.width - new_w) // 2
        background = background.crop((left, 0, left + new_w, background.height))
    else:
        new_h = int(background.width / target_ratio)
        top = 0
        background = background.crop((0, top, background.width, top + new_h))
    background = background.resize((width, height), Image.Resampling.LANCZOS)

    # Left-to-right dark wash so the copy stays readable over the screenshot.
    overlay = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    pixels = overlay.load()
    for x in range(width):
        t = x / (width - 1)
        if t < 0.64:
            alpha = 240
        else:
            alpha = int(240 * (1 - (t - 0.64) / 0.36) ** 1.5)
        for y in range(height):
            pixels[x, y] = (9, 12, 18, alpha)
    card = Image.alpha_composite(background.convert("RGBA"), overlay)
    draw = ImageDraw.Draw(card)

    # Accent bar + brand line.
    draw.rectangle((64, 94, 72, 118), fill=ACCENT)
    draw.text((88, 94), "MINECRAFT 26.3  ·  FABRIC + NEOFORGE  ·  CLIENT-SIDE",
              font=font(21, True), fill=(201, 211, 226, 255))

    title_font = font(92, True)
    draw.text((60, 140), "CELERANT", font=title_font, fill=(245, 247, 251, 255))
    draw.text((60, 228), "BOOMBOX", font=title_font, fill=ACCENT)

    subtitle = [
        "Keyframed cinematic camera paths,",
        "VRM expression tracks & an in-game timeline editor.",
    ]
    for i, line in enumerate(subtitle):
        draw.text((64, 356 + i * 36), line, font=font(27), fill=(222, 229, 239, 255))

    pills = ["F6 timeline editor", "PNG / MP4 export", "Celerant VRM", "Fabric + NeoForge"]
    x = 64
    for pill in pills:
        text_font = font(19, True)
        text_w = draw.textlength(pill, font=text_font)
        w = int(text_w + 32)
        draw.rounded_rectangle((x, 470, x + w, 512), radius=21,
                               fill=(20, 27, 39, 220), outline=(255, 255, 255, 46), width=2)
        draw.text((x + 16, 480), pill, font=text_font, fill=(230, 234, 242, 255))
        x += w + 12

    draw.text((64, 572), "github.com/westernbear/celerant_boombox",
              font=font(20), fill=(150, 163, 184, 255))

    return card.convert("RGB")


def make_logo(light_background: bool) -> Image.Image:
    width, height = 1280, 360
    image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)

    mark = make_icon().resize((256, 256), Image.Resampling.LANCZOS)
    image.alpha_composite(mark, (36, 52))

    title_color = (17, 24, 39, 255) if light_background else (245, 247, 251, 255)
    sub_color = (71, 85, 105, 255) if light_background else (160, 173, 193, 255)
    draw.text((332, 72), "CELERANT", font=font(104, True), fill=title_color)
    draw.text((332, 176), "BOOMBOX", font=font(104, True), fill=ACCENT)
    draw.text((338, 300), "CINEMATIC CAMERA  ·  VRM EXPRESSIONS  ·  TIMELINE EDITOR",
              font=font(21, True), fill=sub_color)
    return image


def main() -> None:
    icon = make_icon()
    for out in (ICON_OUT, NEOFORGE_ICON_OUT):
        out.parent.mkdir(parents=True, exist_ok=True)
        icon.save(out, "PNG")
        print(f"wrote {out}")
    social = make_social_preview()
    SOCIAL_OUT.parent.mkdir(parents=True, exist_ok=True)
    social.save(SOCIAL_OUT, "PNG", optimize=True)
    print(f"wrote {SOCIAL_OUT}")
    for out, light_bg in ((LOGO_OUT, False), (LOGO_LIGHT_OUT, True)):
        out.parent.mkdir(parents=True, exist_ok=True)
        make_logo(light_bg).save(out, "PNG", optimize=True)
        print(f"wrote {out}")


if __name__ == "__main__":
    main()
