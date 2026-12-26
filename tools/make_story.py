"""make_story.py: draws Instagram story pictures (1080 x 1920) from real scene files, in English and Indonesian.

    python -I tools/make_story.py android/app/build/scenes

Writes docs/promo/story-en.png and docs/promo/story-id.png. Key content stays out of the top 220 px and the
bottom 300 px, which Instagram covers with its own bars (the bottom is left free for a link sticker)."""
import math, os, random, sys
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_banner as mb  # noqa: E402

SCENES = sys.argv[1].rstrip("/\\")   # English scenes; Indonesian ones in <dir>-id (SceneTest writes both)
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "docs", "promo")
os.makedirs(OUT, exist_ok=True)
W, H = 1080, 1920
SS = 2                                  # drawn at 2x, scaled down: smooth lines and text
NAVY0, NAVY1 = (8, 12, 18), (12, 30, 38)
TEAL = (38, 196, 170)
BLUE = (64, 150, 255)
MINT = (110, 232, 205)
WHITE = (246, 249, 251)
SOFT = (168, 186, 196)

TEXT = {
    "en": dict(head=["Turn left?", "Just glance down."],
               sub="Turn-by-turn map on your Galaxy Fit3.",
               steps=["Share a place\nfrom Google Maps", "Tap\nStart", "Phone in\nyour pocket"],
               foot="Free  ·  Open source  ·  Galaxy Fit3"),
    "id": dict(head=["Belok kiri?", "Cukup lirik jam."],
               sub="Peta navigasi langsung di Galaxy Fit3.",
               steps=["Bagikan tempat\ndari Google Maps", "Tekan\nMulai", "HP masuk\nkantong"],
               foot="Gratis  ·  Open source  ·  Galaxy Fit3"),
}


def s(v):
    return int(round(v * SS))


def background():
    """night city map: dim streets, a glowing route from the bottom up to a destination pin"""
    w, h = s(W), s(H)
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(0, h, 2):                       # vertical gradient, 2-px bands are invisible after scaling
        t = y / h
        c = tuple(int(a + (b - a) * t) for a, b in zip(NAVY0, NAVY1))
        for x in range(w):
            px[x, y] = c
            if y + 1 < h:
                px[x, y + 1] = c
    d = ImageDraw.Draw(img, "RGBA")
    rnd = random.Random(7)
    # streets: a slightly bent grid, a few wide avenues
    xs = [x for x in range(-60, W + 120, 118)]
    ys = [y for y in range(-40, H + 120, 132)]
    for x in xs:
        dx = rnd.uniform(-40, 40)
        d.line([(s(x), 0), (s(x + dx), s(H))], fill=(90, 130, 150, 34), width=s(3))
    for y in ys:
        dy = rnd.uniform(-50, 50)
        d.line([(0, s(y)), (s(W), s(y + dy))], fill=(90, 130, 150, 34), width=s(3))
    d.line([(s(-50), s(1500)), (s(W + 50), s(820))], fill=(90, 130, 150, 50), width=s(9))
    d.line([(s(260), s(-20)), (s(520), s(H + 20))], fill=(90, 130, 150, 44), width=s(8))
    # a soft light behind the watch
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse((s(190), s(700), s(890), s(1380)), fill=TEAL + (70,))
    img.paste(glow.filter(ImageFilter.GaussianBlur(s(110))), (0, 0), glow.filter(ImageFilter.GaussianBlur(s(110))))
    # the route: glow first, then the line
    route = [(120, 1960), (120, 1250), (200, 1180), (200, 760), (540, 720), (880, 700), (900, 820)]
    rp = [(s(x), s(y)) for x, y in route]
    lay = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(lay).line(rp, fill=BLUE + (150,), width=s(34), joint="curve")
    lay = lay.filter(ImageFilter.GaussianBlur(s(22)))
    img.paste(lay, (0, 0), lay)
    d = ImageDraw.Draw(img, "RGBA")
    d.line(rp, fill=BLUE + (255,), width=s(12), joint="curve")
    for x, y in route[1:-1]:
        d.ellipse((s(x - 6), s(y - 6), s(x + 6), s(y + 6)), fill=BLUE + (255,))
    # destination pin at the end
    px_, py_ = route[-1]
    d.ellipse((s(px_ - 30), s(py_ - 30), s(px_ + 30), s(py_ + 30)), fill=(229, 72, 77, 70))
    d.ellipse((s(px_ - 15), s(py_ - 15), s(px_ + 15), s(py_ + 15)), fill=(229, 72, 77, 255), outline=WHITE, width=s(4))
    return img


def centered(d, y, text, font, fill):
    d.text(((s(W) - d.textlength(text, font=font)) / 2, s(y)), text, font=font, fill=fill)


def buzz(d, cx, cy, side):
    """vibration arcs next to the watch"""
    for k, r in enumerate((44, 74, 104)):
        a = 255 - k * 70
        box = (s(cx - r), s(cy - r), s(cx + r), s(cy + r))
        if side > 0:
            d.arc(box, -38, 38, fill=MINT + (a,), width=s(7))
        else:
            d.arc(box, 142, 218, fill=MINT + (a,), width=s(7))


def steps(img, y, items):
    """three numbered steps in a frosted card"""
    d = ImageDraw.Draw(img, "RGBA")
    x0, x1 = 60, W - 60
    card = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(card).rounded_rectangle((s(x0), s(y), s(x1), s(y + 210)), radius=s(40),
                                           fill=(16, 26, 34, 235), outline=(255, 255, 255, 46), width=s(2))
    img.paste(card, (0, 0), card)
    d = ImageDraw.Draw(img, "RGBA")
    col = (x1 - x0) / 3
    fnum, ftxt = mb.BOLD(s(34)), mb.SEMI(s(29))
    for i, t in enumerate(items):
        cx = x0 + col * i + col / 2
        d.ellipse((s(cx - 32), s(y + 28), s(cx + 32), s(y + 92)), fill=TEAL + (255,))
        n = str(i + 1)
        d.text((s(cx) - d.textlength(n, font=fnum) / 2, s(y + 33)), n, font=fnum, fill=(6, 30, 28))
        for j, line in enumerate(t.split("\n")):
            d.text((s(cx) - d.textlength(line, font=ftxt) / 2, s(y + 110 + j * 40)), line, font=ftxt, fill=WHITE)
        if i < 2:                                             # arrow to the next step
            ax = x0 + col * (i + 1)
            d.line([(s(ax - 12), s(y + 52)), (s(ax + 6), s(y + 60)), (s(ax - 12), s(y + 68))], fill=SOFT + (200,), width=s(4))


def story(lang):
    t = TEXT[lang]
    mb.SC = SCENES if lang == "en" or not os.path.isdir(SCENES + "-id") else SCENES + "-id"
    img = background()
    d = ImageDraw.Draw(img, "RGBA")

    # brand
    icon = Image.open(os.path.join(HERE, "..", "watch", "icon.png")).convert("RGBA").resize((s(64), s(64)), Image.LANCZOS)
    f = mb.SEMI(s(40))
    tw = d.textlength("Fit3 Companion", font=f)
    x = (s(W) - (s(64) + s(18) + tw)) / 2
    img.paste(icon, (int(x), s(238)), icon)
    d.text((x + s(82), s(240)), "Fit3 Companion", font=f, fill=WHITE)

    # headline
    centered(d, 330, t["head"][0], mb.BOLD(s(108)), WHITE)
    centered(d, 452, t["head"][1], mb.BOLD(s(96)), MINT)
    centered(d, 596, t["sub"], mb.REG(s(40)), SOFT)

    # the watch, big and slightly turned, with a real screen from the app
    wt = mb.watch(mb.screen("near-left"), 1.05 * SS).rotate(-6, resample=Image.BICUBIC, expand=True)
    pos = ((s(W) - wt.width) // 2, s(672))
    mb.shadowed(img, wt, pos, blur=s(30), off=(s(10), s(34)))
    d = ImageDraw.Draw(img, "RGBA")
    buzz(d, 300, 960, -1)
    buzz(d, W - 300, 1040, 1)

    steps(img, 1356, t["steps"])
    d = ImageDraw.Draw(img, "RGBA")
    centered(d, 1592, t["foot"], mb.SEMI(s(30)), SOFT)

    out = img.resize((W, H), Image.LANCZOS)
    path = os.path.join(OUT, "story-%s.png" % lang)
    out.save(path, optimize=True)
    print("wrote", os.path.normpath(path))


for lang in TEXT:
    story(lang)
