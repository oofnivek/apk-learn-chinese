"""Generate launcher icons (adaptive foreground + legacy PNGs) into res/.

The artwork is four quiz tiles (triangle, diamond, circle, square) on a purple background.
"""
import os, sys
from PIL import Image, ImageDraw

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "res")
BG_TOP, BG_BOT = (110, 50, 190), (46, 15, 94)        # purple gradient
TILES = [(226, 27, 60), (19, 104, 206), (216, 158, 0), (38, 137, 12)]
WHITE = (255, 255, 255)
SS = 4  # supersampling

def tiles(draw, cx, cy, r):
    """2x2 tiles centred on (cx, cy); r = half the size of the whole block."""
    gap = r * 0.12
    t = (2 * r - gap) / 2
    for i, col in enumerate(TILES):
        x = cx - r + (i % 2) * (t + gap)
        y = cy - r + (i // 2) * (t + gap)
        draw.rounded_rectangle([x, y, x + t, y + t], radius=t * 0.2, fill=col)
        mx, my, s = x + t / 2, y + t / 2, t * 0.26
        if i == 0:
            draw.polygon([(mx, my - s), (mx + s * 1.1, my + s * 0.8), (mx - s * 1.1, my + s * 0.8)], fill=WHITE)
        elif i == 1:
            draw.polygon([(mx, my - s * 1.2), (mx + s, my), (mx, my + s * 1.2), (mx - s, my)], fill=WHITE)
        elif i == 2:
            draw.ellipse([mx - s, my - s, mx + s, my + s], fill=WHITE)
        else:
            draw.rectangle([mx - s * 0.9, my - s * 0.9, mx + s * 0.9, my + s * 0.9], fill=WHITE)

def gradient(size):
    g = Image.new("RGBA", (size, size))
    d = ImageDraw.Draw(g)
    for y in range(size):
        t = y / (size - 1)
        d.line([(0, y), (size, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(BG_TOP, BG_BOT)))
    return g

def foreground(px):
    """108dp adaptive foreground; artwork kept inside the 66dp safe zone."""
    S = px * SS
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    tiles(ImageDraw.Draw(im), S / 2, S / 2, S * 0.24)
    return im.resize((px, px), Image.LANCZOS)

def legacy(px, round_=False):
    """Pre-Android-8 icon: rounded square (or circle) with the tiles."""
    S = px * SS
    mask = Image.new("L", (S, S), 0)
    m = ImageDraw.Draw(mask)
    inset = S * 0.04
    if round_:
        m.ellipse([inset, inset, S - inset, S - inset], fill=255)
    else:
        m.rounded_rectangle([inset, inset, S - inset, S - inset], radius=S * 0.22, fill=255)
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    im.paste(gradient(S), (0, 0), mask)
    tiles(ImageDraw.Draw(im), S / 2, S / 2, S * (0.26 if round_ else 0.3))
    return im.resize((px, px), Image.LANCZOS)

DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
for name, f in DENS.items():
    d = os.path.join(RES, f"mipmap-{name}")
    os.makedirs(d, exist_ok=True)
    legacy(int(48 * f)).save(os.path.join(d, "ic_launcher.png"))
    foreground(int(108 * f)).save(os.path.join(d, "ic_launcher_foreground.png"))

any26 = os.path.join(RES, "mipmap-anydpi-v26")
os.makedirs(any26, exist_ok=True)
open(os.path.join(any26, "ic_launcher.xml"), "w").write("""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
</adaptive-icon>
""")

dr = os.path.join(RES, "drawable")
os.makedirs(dr, exist_ok=True)
open(os.path.join(dr, "ic_launcher_background.xml"), "w").write("""<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <gradient android:angle="270" android:startColor="#6E32BE" android:endColor="#2E0F5E"/>
</shape>
""")

# preview for humans
prev = Image.new("RGBA", (192 * 3 + 40, 232), (245, 245, 245, 255))
prev.paste(legacy(192), (10, 20), legacy(192))
prev.paste(legacy(192, True), (202 + 10, 20), legacy(192, True))
ad = gradient(192); ad.alpha_composite(foreground(192)); msk = Image.new("L", (192, 192), 0)
ImageDraw.Draw(msk).ellipse([0, 0, 191, 191], fill=255)
prev.paste(ad, (394 + 20, 20), msk)
if len(sys.argv) > 1: prev.save(sys.argv[1])
print("icons written")
