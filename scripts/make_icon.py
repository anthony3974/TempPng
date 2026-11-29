#!/usr/bin/env python3
"""Draws the launcher icon: a camera whose lens is a countdown clock.

Writes the adaptive icon's vector drawables and the PNGs (which F-Droid shows).
Needs rsvg-convert. Run from anywhere: scripts/make_icon.py
"""
import subprocess
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "app/src/main/res"

BACKGROUND = "#0F172A"
BODY = "#FFFFFF"
LENS = "#0F172A"
TIMER = "#2DD4BF"


def circle(r, cx=54, cy=56):
    return f"M{cx - r},{cy}a{r},{r} 0 1,0 {2 * r},0a{r},{r} 0 1,0 {-2 * r},0z"


# On the 108 x 108 adaptive icon canvas; everything stays inside the middle 66 circle.
CAMERA = (
    "M45,35h18l4,6h9a5,5 0 0 1 5,5v22a5,5 0 0 1 -5,5h-44a5,5 0 0 1 -5,-5v-22"
    "a5,5 0 0 1 5,-5h9z"
)
GLASS = circle(14)
# Three quarters of a ring, clockwise from twelve o'clock: the time that's left.
ARC = "M54,46.5a9.5,9.5 0 1,1 -9.5,9.5"
HANDS = "M54,50.5v5.5l4,3"

# (path, fill, stroke, stroke width)
COLOUR = [
    (CAMERA, BODY, None, 0),
    (GLASS, LENS, None, 0),
    (ARC, None, TIMER, 3.5),
    (HANDS, None, BODY, 2.6),
]
# Themed icons use one colour, so the lens is a hole in the body.
MONOCHROME = [
    (CAMERA + GLASS, BODY, None, 0),
    (ARC, None, BODY, 3.5),
    (HANDS, None, BODY, 2.6),
]


def vector(layers):
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- Made by scripts/make_icon.py -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="108dp" android:height="108dp"',
        '    android:viewportWidth="108" android:viewportHeight="108">',
    ]
    for path, fill, stroke, width in layers:
        attrs = [f'android:pathData="{path}"']
        if fill:
            attrs += [f'android:fillColor="{fill}"', 'android:fillType="evenOdd"']
        if stroke:
            attrs += [
                f'android:strokeColor="{stroke}"',
                f'android:strokeWidth="{width}"',
                'android:strokeLineCap="round"',
                'android:strokeLineJoin="round"',
            ]
        out.append("    <path\n        " + "\n        ".join(attrs) + " />")
    out.append("</vector>")
    return "\n".join(out) + "\n"


def svg(layers):
    """The older square icon: the middle 72 of the canvas on a rounded square."""
    parts = [
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72">',
        f'<rect x="20" y="20" width="68" height="68" rx="15" fill="{BACKGROUND}"/>',
    ]
    for path, fill, stroke, width in layers:
        parts.append(
            f'<path d="{path}" fill="{fill or "none"}" fill-rule="evenodd" '
            f'stroke="{stroke or "none"}" stroke-width="{width}" '
            'stroke-linecap="round" stroke-linejoin="round"/>'
        )
    return "".join(parts) + "</svg>"


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text)


write(RES / "drawable/ic_launcher_foreground.xml", vector(COLOUR))
write(RES / "drawable/ic_launcher_monochrome.xml", vector(MONOCHROME))
write(
    RES / "values/colors.xml",
    "<!-- Made by scripts/make_icon.py -->\n<resources>\n"
    f'    <color name="icon_background">{BACKGROUND}</color>\n</resources>\n',
)
write(
    RES / "mipmap-anydpi-v26/ic_launcher.xml",
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@color/icon_background" />\n'
    '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
    '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
    "</adaptive-icon>\n",
)
for density, size in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    png = RES / f"mipmap-{density}/ic_launcher.png"
    png.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        ["rsvg-convert", "-w", str(size), "-h", str(size), "-o", str(png)],
        input=svg(COLOUR).encode(),
        check=True,
    )
