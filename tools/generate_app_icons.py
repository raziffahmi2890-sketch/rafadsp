#!/usr/bin/env python3
"""Generate RQpro launcher icons (adaptive vector + legacy PNG mipmaps).

Requires Pillow: pip install pillow
Run from repository root: python tools/generate_app_icons.py
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

# Emblem geometry in the 108x108 adaptive-icon viewport.
BARS = [
    # (center_x, height)
    (31.0, 24.0),
    (42.5, 42.0),
    (54.0, 32.0),
    (65.5, 52.0),
    (77.0, 28.0),
]
BAR_WIDTH = 7.2
CENTER_Y = 54.0


def rounded_rect_path(x: float, y: float, w: float, h: float, r: float) -> str:
    return (
        f"M{x + r:.2f},{y:.2f} "
        f"H{x + w - r:.2f} "
        f"A{r:.2f},{r:.2f} 0 0 1 {x + w:.2f},{y + r:.2f} "
        f"V{y + h - r:.2f} "
        f"A{r:.2f},{r:.2f} 0 0 1 {x + w - r:.2f},{y + h:.2f} "
        f"H{x + r:.2f} "
        f"A{r:.2f},{r:.2f} 0 0 1 {x:.2f},{y + h - r:.2f} "
        f"V{y + r:.2f} "
        f"A{r:.2f},{r:.2f} 0 0 1 {x + r:.2f},{y:.2f} Z"
    )


def write_vector_resources() -> None:
    drawable = RES / "drawable"
    drawable.mkdir(parents=True, exist_ok=True)

    background = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="radial"
                android:centerX="54"
                android:centerY="54"
                android:gradientRadius="72">
                <item android:color="#FF16263F" android:offset="0.0" />
                <item android:color="#FF0D1420" android:offset="0.55" />
                <item android:color="#FF07090D" android:offset="1.0" />
            </gradient>
        </aapt:attr>
    </path>
    <path
        android:fillColor="#1A00E5FF"
        android:pathData="M54,22a32,32 0,1 0,0.01 0z" />
</vector>
"""

    bars_xml = []
    for cx, height in BARS:
        x = cx - BAR_WIDTH / 2.0
        y = CENTER_Y - height / 2.0
        path = rounded_rect_path(x, y, BAR_WIDTH, height, BAR_WIDTH / 2.0)
        bars_xml.append(
            f"""    <path android:pathData="{path}">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="54"
                android:startY="26"
                android:endX="54"
                android:endY="82">
                <item android:color="#FF00F0FF" android:offset="0.0" />
                <item android:color="#FF00C8FF" android:offset="0.5" />
                <item android:color="#FF2979FF" android:offset="1.0" />
            </gradient>
        </aapt:attr>
    </path>"""
        )

    foreground = f"""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
{chr(10).join(bars_xml)}
</vector>
"""

    (drawable / "ic_launcher_background.xml").write_text(background, encoding="utf-8", newline="\n")
    (drawable / "ic_launcher_foreground.xml").write_text(foreground, encoding="utf-8", newline="\n")

    old_v24 = RES / "drawable-v24" / "ic_launcher_foreground.xml"
    if old_v24.exists():
        old_v24.unlink()
    v24_dir = old_v24.parent
    if v24_dir.exists() and not any(v24_dir.iterdir()):
        v24_dir.rmdir()


def gradient_image(size: int, stops: list[tuple[float, tuple[int, int, int]]]) -> Image.Image:
    """Create a vertical linear gradient image from (offset, rgb) stops."""
    w, h = 1, size
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        t = y / max(1, h - 1)
        for i in range(len(stops) - 1):
            t0, c0 = stops[i]
            t1, c1 = stops[i + 1]
            if t0 <= t <= t1:
                local = (t - t0) / max(1e-6, t1 - t0)
                px[0, y] = tuple(round(c0[k] + (c1[k] - c0[k]) * local) for k in range(3))
                break
    return img.resize((size, size), Image.Resampling.NEAREST)


def radial_background(size: int) -> Image.Image:
    """Deep charcoal background with navy radial glow and subtle cyan halo."""
    grad = Image.radial_gradient("L").resize((size, size), Image.Resampling.BICUBIC)
    stops = [
        (0.0, (22, 38, 63)),
        (0.55, (13, 20, 32)),
        (1.0, (7, 9, 13)),
    ]
    luts = []
    for channel in range(3):
        lut = []
        for v in range(256):
            t = v / 255.0
            for i in range(len(stops) - 1):
                t0, c0 = stops[i]
                t1, c1 = stops[i + 1]
                if t0 <= t <= t1:
                    local = (t - t0) / max(1e-6, t1 - t0)
                    lut.append(round(c0[channel] + (c1[channel] - c0[channel]) * local))
                    break
            else:
                lut.append(stops[-1][1][channel])
        luts.append(lut)
    r = grad.point(luts[0])
    g = grad.point(luts[1])
    b = grad.point(luts[2])
    bg = Image.merge("RGB", (r, g, b)).convert("RGBA")

    # Soft cyan glow behind the equalizer bars.
    cyan = Image.new("RGBA", (size, size), (0, 229, 255, 0))
    glow_mask = grad.point(lambda v: max(0, round(((150 - v) / 150.0) ** 2 * 38)) if v < 150 else 0)
    cyan.putalpha(glow_mask)
    bg.alpha_composite(cyan)
    return bg


def bars_mask(size: int, scale: float = 1.0, inset: float = 0.0) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    unit = size / 108.0
    for cx, height in BARS:
        x0 = (cx - BAR_WIDTH / 2.0) * unit
        x1 = (cx + BAR_WIDTH / 2.0) * unit
        y0 = (CENTER_Y - height / 2.0) * unit
        y1 = (CENTER_Y + height / 2.0) * unit
        if inset:
            cxu = size / 2.0
            cyu = size / 2.0
            x0 = cxu + (x0 - cxu) * scale + inset
            x1 = cxu + (x1 - cxu) * scale - inset
            y0 = cyu + (y0 - cyu) * scale + inset
            y1 = cyu + (y1 - cyu) * scale - inset
        d.rounded_rectangle((x0, y0, x1, y1), radius=(x1 - x0) / 2.0, fill=255)
    return mask


def master_icon(size: int = 1024, round_icon: bool = False) -> Image.Image:
    bg = radial_background(size)
    bars_grad = gradient_image(
        size,
        [
            (0.22, (0, 240, 255)),
            (0.50, (0, 200, 255)),
            (0.78, (41, 121, 255)),
        ],
    ).convert("RGBA")
    # Map the vertical gradient to bars (bars occupy y 24%..78% of viewport).
    bars_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    mask = bars_mask(size)
    bars_layer.paste(bars_grad, (0, 0), mask)

    # Glow around bars.
    glow_mask = bars_mask(size).filter(ImageFilter.GaussianBlur(size * 0.035))
    glow = Image.new("RGBA", (size, size), (0, 229, 255, 0))
    glow.putalpha(glow_mask.point(lambda v: min(170, round(v * 0.95))))
    bg.alpha_composite(glow)
    bg.alpha_composite(bars_layer)

    if round_icon:
        shape = Image.new("L", (size, size), 0)
        ImageDraw.Draw(shape).ellipse((0, 0, size - 1, size - 1), fill=255)
    else:
        shape = Image.new("L", (size, size), 0)
        radius = round(size * 0.22)
        ImageDraw.Draw(shape).rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)

    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(bg, (0, 0), shape)
    return out


def write_legacy_pngs() -> None:
    square_master = master_icon(1024, round_icon=False)
    round_master = master_icon(1024, round_icon=True)
    for density, px in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        for old in folder.glob("ic_launcher*.*"):
            if old.suffix.lower() == ".webp":
                old.unlink()
        square = square_master.resize((px, px), Image.Resampling.LANCZOS)
        rounded = round_master.resize((px, px), Image.Resampling.LANCZOS)
        square.save(folder / "ic_launcher.png", optimize=True)
        rounded.save(folder / "ic_launcher_round.png", optimize=True)


def write_preview() -> None:
    artifacts = ROOT / ".artifacts"
    artifacts.mkdir(exist_ok=True)
    preview = Image.new("RGBA", (1120, 560), (11, 13, 16, 255))
    square = master_icon(480, round_icon=False)
    rounded = master_icon(480, round_icon=True)
    preview.alpha_composite(square, (40, 40))
    preview.alpha_composite(rounded, (600, 40))
    preview.save(artifacts / "app_icon_preview.png")


def main() -> None:
    write_vector_resources()
    write_legacy_pngs()
    if "--preview" in sys.argv:
        write_preview()
    print("Generated adaptive icon vectors and legacy PNG mipmaps.")


if __name__ == "__main__":
    main()
