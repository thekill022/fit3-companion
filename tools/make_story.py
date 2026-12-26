"""make_story.py: draws Instagram story pictures (1080 x 1920) from real scene files, in English and Indonesian.

    python -I tools/make_story.py android/app/build/scenes

Writes docs/promo/story-en.png and docs/promo/story-id.png. Key content stays out of the top 220 px and the
bottom 300 px, which Instagram covers with its own bars."""
import math, os, sys
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_banner as mb  # noqa: E402

SCENES = sys.argv[1].rstrip("/\\")   # English scenes; Indonesian ones in <dir>-id (SceneTest writes both)
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "docs", "promo")
os.makedirs(OUT, exist_ok=True)
W, H = 1080, 1920
TEAL = (31, 160, 146)
URL = "github.com/thekill022/fit3-companion"

TEXT = {
    "en": dict(head=["Your route,", "on your wrist."], sub="Phone in your pocket, screen off.",
               chips=[["Heading-up map", "Turn arrows"], ["Buzz before turns", "Free & open source"]],
               foot="For Galaxy Fit3 with fit3-toolkit"),
    "id": dict(head=["Navigasi,", "di pergelangan."], sub="HP di kantong, layar boleh mati.",
               chips=[["Peta rute heading-up", "Panah belokan"], ["Getar sebelum belok", "Gratis & open source"]],
               foot="Untuk Galaxy Fit3 dengan fit3-toolkit"),
}


def background():
    img = Image.new("RGB", (W, H))
    px = img.load()
    for y in range(H):
        for x in range(W):
            t = min(1.0, (y / H) * 0.75 + (x / W) * 0.25)
            px[x, y] = tuple(int(a + (b - a) * t) for a, b in zip(mb.BG0, mb.BG1))
    d = ImageDraw.Draw(img, "RGBA")
    d.ellipse((140, 620, 940, 1420), fill=TEAL + (30,))                 # soft glow behind the watches
    for k in range(6):                                                    # faint route lines
        pts = [(80 + k * 190 + 70 * math.sin(t / 3.2 + k), t * 70 - 40) for t in range(30)]
        d.line(pts, fill=TEAL + (18,), width=7)
    return img


def centered(d, y, text, font, fill):
    d.text(((W - d.textlength(text, font=font)) / 2, y), text, font=font, fill=fill)


def chip_row(d, y, items):
    f = mb.SEMI(34)
    widths = [d.textlength(t, font=f) + 52 for t in items]
    x = (W - sum(widths) - 18 * (len(items) - 1)) / 2
    for t, w in zip(items, widths):
        d.rounded_rectangle((x, y, x + w, y + 64), radius=32, fill=TEAL + (55,), outline=TEAL + (210,), width=2)
        d.text((x + 26, y + 10), t, font=f, fill=(225, 242, 238))
        x += w + 18


def story(lang):
    t = TEXT[lang]
    mb.SC = SCENES if lang == "en" or not os.path.isdir(SCENES + "-id") else SCENES + "-id"
    img = background()
    d = ImageDraw.Draw(img, "RGBA")

    # name
    icon = Image.open(os.path.join(HERE, "..", "watch", "icon.png")).convert("RGBA").resize((76, 76), Image.LANCZOS)
    f = mb.BOLD(52)
    tw = d.textlength("Fit3 Companion", font=f)
    x = (W - (76 + 20 + tw)) / 2
    img.paste(icon, (int(x), 242), icon)
    d.text((x + 96, 244), "Fit3 Companion", font=f, fill=(235, 242, 245))

    # headline
    for i, line in enumerate(t["head"]):
        centered(d, 360 + i * 112, line, mb.BOLD(100), (248, 250, 252))
    centered(d, 610, t["sub"], mb.REG(42), (170, 190, 198))

    # watches: two behind, one in front
    back_l = mb.watch(mb.screen("after-left"), 0.98)
    back_r = mb.watch(mb.screen("near-end"), 0.98)
    front = mb.watch(mb.screen("near-left"), 1.22)
    for im in (back_l, back_r):                                        # dim the ones behind
        a = im.split()[3].point(lambda v: int(v * 0.55))
        im.putalpha(a)
    mb.shadowed(img, back_l, (40, 760), blur=16)
    mb.shadowed(img, back_r, (W - 40 - back_r.width, 760), blur=16)
    mb.shadowed(img, front, ((W - front.width) // 2, 690), blur=24, off=(0, 20))

    # what it does
    d = ImageDraw.Draw(img, "RGBA")
    chip_row(d, 1430, t["chips"][0])
    chip_row(d, 1512, t["chips"][1])

    # where to get it
    f = mb.SEMI(34)
    w = d.textlength(URL, font=f) + 64
    d.rounded_rectangle(((W - w) / 2, 1610, (W + w) / 2, 1682), radius=36, fill=(245, 248, 250))
    centered(d, 1620, URL, f, (14, 40, 44))
    centered(d, 1702, t["foot"], mb.REG(28), (130, 150, 158))

    path = os.path.join(OUT, "story-%s.png" % lang)
    img.save(path, optimize=True)
    print("wrote", os.path.normpath(path))


for lang in TEXT:
    story(lang)
