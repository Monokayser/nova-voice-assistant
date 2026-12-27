"""Draws every icon Nova uses, in one hand with its lettering: an even line with soft corners.

Run from the project folder:  python tools/make_icons.py app/src/main/res [sheet.html]
"""
import math, pathlib, sys

res = pathlib.Path(sys.argv[1])
draw = res / "drawable"
LINE = 1.6


def ring(x, y, r): return f"M{x - r},{y}a{r},{r} 0 1,0 {2 * r},0a{r},{r} 0 1,0 {-2 * r},0"
def spot(x, y): return f"M{x},{y}h0.01"
def rays(x, y, a, b, n): return "".join(f"M{x + a * math.cos(t):.2f},{y + a * math.sin(t):.2f}L{x + b * math.cos(t):.2f},{y + b * math.sin(t):.2f}" for t in (2 * math.pi * i / n for i in range(n)))


CLOUD = "M7 18.5a4 4 0 0 1 -0.4 -8 5.6 5.6 0 0 1 10.7 1.3 3.4 3.4 0 0 1 -0.3 6.7z"
ICONS = {
    # What Nova can do
    "call": "M6.5 4h3l1.5 4 -2 1.5a11 11 0 0 0 5.5 5.5l1.5 -2 4 1.5v3a2 2 0 0 1 -2 2A15.5 15.5 0 0 1 4.5 6a2 2 0 0 1 2 -2z",
    "message": "M6 5h12a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-7l-4.5 4v-4H6a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2z",
    "alarm": ring(12, 13.3, 6.8) + "M12 9.8v3.7l2.4 1.5M3.6 7l3 -3M20.4 7l-3 -3",
    "timer": ring(12, 13.6, 6.8) + "M12 13.6V9.6M9.6 3.4h4.8M18.6 5.8l1.4 1.4",
    "bell": "M6 16.5V11a6 6 0 0 1 12 0v5.5M4 16.5h16M10 20h4",
    "weather": CLOUD,
    "rain": "M7 14.5a4 4 0 0 1 -0.4 -8 5.6 5.6 0 0 1 10.7 1.3 3.4 3.4 0 0 1 -0.3 6.7zM8 18v2.5M12 18v2.5M16 18v2.5",
    "torch": "M7.5 3.5h9v3.2l-2 3V20.5h-5V9.7l-2 -3zM7.5 6.7h9M12 12.5v2",
    "music": "M9 17.5V5.5l10 -2v12" + ring(6.4, 17.5, 2.6) + ring(16.4, 15.5, 2.6),
    "camera": "M5 7.5h3l1.5 -2.5h5l1.5 2.5h3a1.5 1.5 0 0 1 1.5 1.5v8.5a1.5 1.5 0 0 1 -1.5 1.5H5a1.5 1.5 0 0 1 -1.5 -1.5V9A1.5 1.5 0 0 1 5 7.5z" + ring(12, 13.1, 3.4),
    "calendar": "M6 5.5h12a2 2 0 0 1 2 2V18a2 2 0 0 1 -2 2H6a2 2 0 0 1 -2 -2V7.500a2 2 0 0 1 2 -2zM4 10h16M8.500 3.500v3.500M15.500 3.500v3.500",
    "place": "M12 20.5C8.400 16.900 6 13.700 6 10.300a6 6 0 0 1 12 0C18 13.700 15.600 16.900 12 20.500z" + ring(12, 10.3, 2),
    "search": ring(10.8, 10.8, 6.3) + "M15.500 15.500l4.700 4.700",
    "note": "M6.500 4h11a1.500 1.500 0 0 1 1.500 1.500v9l-5.500 5.500h-7a1.500 1.500 0 0 1 -1.500 -1.500v-13A1.500 1.500 0 0 1 6.500 4zM19 14.500h-5.500V20M8.500 8.500h7M8.500 12h4",
    "person": ring(12, 8.2, 3.7) + "M5 20a7 6.200 0 0 1 14 0",
    "brightness": ring(12, 12, 3.9) + rays(12, 12, 6.9, 9, 8),
    "quiet": "M19.700 14.200A8.200 8.200 0 1 1 9.800 4.300a6.600 6.600 0 0 0 9.900 9.900z",
    "sound": "M4 12h0.010M8 9v6M12 5v14M16 8v8M20 12h0.010",
    "touch": ring(12, 12, 2.2) + ring(12, 12, 7.8),
    "layers": "M12 4.500l8 4.300 -8 4.300 -8 -4.300zM4 13.500l8 4.300 8 -4.300",
    "window": "M6 4.500h12a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2H6a2 2 0 0 1 -2 -2v-11a2 2 0 0 1 2 -2zM4 15h16",
    "routine": "M4.500 6.500h9.500M4.500 12h6M4.500 17.500h4M14 12v7.500l6 -3.750z",
    "bulb": "M9.300 16.500C7.400 15.300 6.200 13.200 6.200 10.800a5.800 5.800 0 0 1 11.600 0C17.800 13.200 16.600 15.300 14.700 16.500zM10 20h4",
    # Buttons
    "mic": "M12 3.500a3 3 0 0 0 -3 3v5a3 3 0 0 0 6 0v-5a3 3 0 0 0 -3 -3zM5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v3",
    "keyboard": "M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V8a2 2 0 0 1 2 -2zM7 10h0.010M10.300 10h0.010M13.700 10h0.010M17 10h0.010M8 14h8",
    "settings": "M4 8h9M17 8h3M15 5.500v5M4 16h3M11 16h9M9 13.500v5",
    "send": "M12 19V5M6 11l6 -6 6 6",
    "close": "M6.500 6.500l11 11M17.500 6.500l-11 11",
    "back": "M19.500 12H5M11 6l-6 6 6 6",
    "chevron": "M9.500 6.500l5.500 5.500 -5.500 5.500",
    "check": "M5 12.500l4.700 4.700L19.300 7.500",
    "edit": "M4.500 19.500l1 -4.300L16 4.700l3.300 3.300L8.800 18.500zM13.500 7.200l3.300 3.300",
    "add": "M12 5v14M5 12h14",
    "delete": "M4.500 7h15M9.500 7V4.500h5V7M6.500 7l0.800 12.500h9.400L17.500 7M10.300 11v5M13.700 11v5",
    "download": "M12 4.500v10.500M7 10.300l5 5 5 -5M5 19.500h14",
    "info": ring(12, 12, 8) + "M12 11.500v4.500" + spot(12, 8.2),
    # Settings
    "assistant": "M12 3.500v8M7.300 6.500a7.700 7.700 0 1 0 9.400 0",
    "wave": "M4 10v4M8 7v10M12 4v16M16 7v10M20 10v4",
    "voice": "M4 9.500v5h3.500L12 18.500v-13L7.500 9.500zM15.500 9a4.300 4.300 0 0 1 0 6M18 6.300a8 8 0 0 1 0 11.400",
    "speed": "M5.400 18A8.300 8.300 0 1 1 18.600 18M12 13l3.700 -4.300" + spot(12, 13),
    "battery": "M5.500 7h11a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-11a2 2 0 0 1 -2 -2V9a2 2 0 0 1 2 -2zM21.500 10.500v3M7.500 10.500v3M11 10.500v3",
    "offline": "M8.800 7.200a5.600 5.600 0 0 1 8.500 4.600 3.400 3.400 0 0 1 2.400 5M16 18.500H7a4 4 0 0 1 -0.400 -8M4.500 4.500l15 15",
    "cloud": CLOUD,
    "onphone": "M8.500 3.500h7a2 2 0 0 1 2 2v13a2 2 0 0 1 -2 2h-7a2 2 0 0 1 -2 -2v-13a2 2 0 0 1 2 -2zM11 17.500h2",
}


def vector(body, size=24, dp=24):
    return f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{dp}dp" android:height="{dp}dp" android:viewportWidth="{size}" android:viewportHeight="{size}">\n{body}</vector>\n'


def line(d, width=LINE): return f'    <path android:pathData="{d}" android:strokeColor="#FFFFFFFF" android:strokeWidth="{width}" android:strokeLineCap="round" android:strokeLineJoin="round" />\n'
def fill(d, color="#FFFFFFFF"): return f'    <path android:pathData="{d}" android:fillColor="{color}" />\n'
def save(name, text): (draw / f"{name}.xml").write_text(text, encoding="utf-8", newline="\n")


for name, d in ICONS.items(): save(f"ic_{name}", vector(line(d)))
save("ic_grid", vector(fill("".join(ring(x, y, 2.1) + "z" for x in (7, 17) for y in (7, 17)))))


def star(middle, pitch, sizes):
    """Nova's mark: a star of points, largest in the middle. Gives (steps from the middle, path) pairs."""
    for j in range(-2, 3):
        for i in range(-2, 3):
            steps = abs(i) + abs(j)
            if steps <= 2: yield steps, ring(round(middle + i * pitch, 2), round(middle + j * pitch, 2), sizes[steps]) + "z"


MARK = (54, 12.2, (5.7, 4.7, 3.0))
RED = "#FFFF3D2E"
save("ic_nova", vector(fill("".join(d for _, d in star(12, 4.5, (2.2, 1.8, 1.15))))))
save("ic_launcher_fg", vector("".join(fill(d, RED if steps == 0 else "#FFFFFFFF") for steps, d in star(*MARK)), 108, 108))
save("ic_launcher_mono", vector("".join(fill(d) for _, d in star(*MARK)), 108, 108))

if len(sys.argv) > 2:
    svg = lambda d, s=44: f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="{LINE}" stroke-linecap="round" stroke-linejoin="round"><path d="{d}"/></svg>'
    logo = lambda s, r: f'<svg width="{s}" height="{s}" viewBox="18 18 72 72" style="background:#000;border-radius:{r}">' + "".join(f'<path d="{d}" fill="{"#ff3d2e" if k == 0 else "#fff"}"/>' for k, d in star(*MARK)) + "</svg>"
    cells = "".join(f'<div style="display:grid;justify-items:center;gap:6px">{svg(d)}<small>{n}</small></div>' for n, d in ICONS.items())
    pathlib.Path(sys.argv[2]).write_text(f'<body style="margin:0;background:#8b949c;font:12px sans-serif;color:#aaa"><div style="display:flex;gap:26px;align-items:center;padding:20px">{logo(200, "50%")}{logo(120, "28%")}{logo(56, "50%")}{logo(32, "50%")}</div><div style="background:#000;display:grid;grid-template-columns:repeat(10,1fr);gap:20px;padding:22px">{cells}</div>', encoding="utf-8")
