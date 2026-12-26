"""make_banner.py: draws docs/images/banner.png and docs/images/screens.png from real scene files.

    python -I tools/make_banner.py android/app/build/scenes

The scenes come from the Android app's SceneTest (./gradlew testDebugUnitTest), the watch screens are drawn with
render_scene.py, so the pictures show what the app actually sends. Fonts: Segoe UI (Windows) or DejaVu."""
import math, os, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_scene  # noqa: E402

SC = sys.argv[1] if __name__ == "__main__" else None   # make_story.py sets it
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "images")
os.makedirs(OUT, exist_ok=True)

TEAL = (31, 160, 146)
BG0, BG1 = (10, 16, 22), (16, 38, 44)


def font(names, px):
    for n in names:
        try:
            return ImageFont.truetype(n, px)
        except OSError:
            pass
    return ImageFont.load_default()


BOLD = lambda px: font(["C:/Windows/Fonts/segoeuib.ttf", "DejaVuSans-Bold.ttf"], px)
SEMI = lambda px: font(["C:/Windows/Fonts/seguisb.ttf", "C:/Windows/Fonts/segoeuisb.ttf", "DejaVuSans.ttf"], px)
REG = lambda px: font(["C:/Windows/Fonts/segoeui.ttf", "DejaVuSans.ttf"], px)


def gradient(w, h):
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = min(1.0, (x / w) * 0.7 + (y / h) * 0.3)
            px[x, y] = tuple(int(a + (b - a) * t) for a, b in zip(BG0, BG1))
    return img


def watch(screen, scale=1.0):
    """the screen inside a Fit3-like body: dark rounded case and a strap stub above and below"""
    sw, sh = screen.size
    pad = 14
    w, h = sw + 2 * pad, sh + 2 * pad
    body = Image.new("RGBA", (w + 40, h + 160), (0, 0, 0, 0))
    d = ImageDraw.Draw(body)
    cx = (w + 40) // 2
    for y0, y1 in ((0, 92), (h + 68, h + 160)):          # strap
        d.rounded_rectangle((cx - sw // 2 + 6, y0, cx + sw // 2 - 6, y1), radius=26, fill=(34, 38, 44, 255))
    d.rounded_rectangle((20, 80, 20 + w, 80 + h), radius=62, fill=(58, 62, 70, 255))
    d.rounded_rectangle((24, 84, 16 + w, 76 + h), radius=58, fill=(12, 12, 14, 255))
    mask = Image.new("L", screen.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, sw - 1, sh - 1), radius=44, fill=255)
    body.paste(screen, (20 + pad, 80 + pad), mask)
    if scale != 1.0:
        body = body.resize((int(body.width * scale), int(body.height * scale)), Image.LANCZOS)
    return body


def shadowed(base, item, xy, blur=18, off=(0, 14)):
    sh = Image.new("RGBA", item.size, (0, 0, 0, 0))
    sh.paste((0, 0, 0, 150), (0, 0), item.split()[3])
    sh = sh.filter(ImageFilter.GaussianBlur(blur))
    base.paste(sh, (xy[0] + off[0], xy[1] + off[1]), sh)
    base.paste(item, xy, item)


def screen(name):
    return render_scene.draw(open(os.path.join(SC, name + ".dat"), "rb").read()).convert("RGB")


def pill(d, x, y, text, fg=(220, 240, 236), bg=(31, 160, 146, 60)):
    f = SEMI(22)
    w = d.textlength(text, font=f)
    d.rounded_rectangle((x, y, x + w + 32, y + 40), radius=20, fill=bg, outline=(31, 160, 146, 200), width=2)
    d.text((x + 16, y + 6), text, font=f, fill=fg)
    return x + w + 32 + 12


def main():
    # ---- banner 1600 x 640 ----
    W, H = 1600, 640
    ban = gradient(W, H)
    d = ImageDraw.Draw(ban, "RGBA")
    # faint route lines in the background
    for k in range(5):
        pts = [(1000 + k * 110 + 60 * math.sin(t / 3 + k), t * 40 - 60) for t in range(20)]
        d.line(pts, fill=(31, 160, 146, 22), width=6)
    d.ellipse((1050, -260, 1750, 440), fill=(31, 160, 146, 26))

    icon = Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "watch", "icon.png")).convert("RGBA").resize((96, 96), Image.LANCZOS)
    ban.paste(icon, (96, 118), icon)
    d.text((210, 112), "Fit3 Companion", font=BOLD(84), fill=(245, 248, 250))
    d.text((98, 250), "Turn-by-turn route map on the Galaxy Fit3.", font=REG(36), fill=(200, 214, 220))
    d.text((98, 300), "Phone in your pocket, route on your wrist.", font=REG(30), fill=(150, 168, 176))
    x = 98
    for t in ("Heading-up map", "OpenStreetMap + OSRM", "~1 KB / 2 s", "Open source"):
        x = pill(d, x, 380, t)
    d.text((98, 470), "Galaxy Fit3 SM-R390  ·  fit3-toolkit Application Hub  ·  Android 8+", font=REG(24), fill=(120, 140, 148))

    left = watch(screen("after-left"), 0.86)
    mid = watch(screen("near-left"), 0.98)
    shadowed(ban, left, (1060, 70))
    shadowed(ban, mid, (1250, 18))
    ban.save(os.path.join(OUT, "banner.png"), optimize=True)

    # ---- screens strip ----
    names = [("start", "Turn in 600 m"), ("near-left", "Close to the turn"), ("after-left", "After the turn"),
             ("near-end", "Almost there"), ("idle", "Finding the route")]
    cards = [watch(screen(n), 0.8) for n, _ in names]
    cw = cards[0].width
    SW, SH = len(cards) * (cw + 30) + 60, cards[0].height + 110
    strip = gradient(SW, SH)
    ds = ImageDraw.Draw(strip, "RGBA")
    for i, (c, (_, cap)) in enumerate(zip(cards, names)):
        x = 45 + i * (cw + 30)
        shadowed(strip, c, (x, 20), blur=12, off=(0, 10))
        f = SEMI(26)
        ds.text((x + (cw - ds.textlength(cap, font=f)) / 2, c.height + 40), cap, font=f, fill=(210, 224, 228))
    strip.save(os.path.join(OUT, "screens.png"), optimize=True)
    print("wrote", os.path.normpath(os.path.join(OUT, "banner.png")), "and screens.png")


if __name__ == "__main__":
    main()
