"""make_story.py: draws Instagram story pictures (1080 x 1920) from real scene files, in English and Indonesian.

    python -I tools/make_story.py android/app/build/scenes

A road at dusk with the Fit3 floating over it, showing a real screen from the app. Writes docs/promo/story-en.png and docs/promo/story-id.png. Key content stays out of the top 220 px and
the bottom 300 px, which Instagram covers with its own bars."""
import math, os, random, sys
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_banner as mb  # noqa: E402

SCENES = sys.argv[1].rstrip("/\\")   # English scenes; Indonesian ones in <dir>-id (SceneTest writes both)
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "docs", "promo")
os.makedirs(OUT, exist_ok=True)
W, H = 1080, 1920
SS = 2                      # drawn at 2x, scaled down: smooth edges
HZ = 1010                   # horizon
VP = (560, HZ)              # vanishing point of the road
WHITE = (248, 250, 252)
SOFT = (214, 222, 235)
TEAL = (38, 196, 170)
MINT = (120, 236, 208)

TEXT = {
    "en": dict(sub="Free navigation app for the Galaxy Fit3.", foot="Needs fit3-toolkit on the watch"),
    "id": dict(sub="Aplikasi navigasi gratis untuk Galaxy Fit3.", foot="Butuh fit3-toolkit di jam"),
}


def s(v):
    return int(round(v * SS))


def S(pts):
    return [(s(x), s(y)) for x, y in pts]


def lerp(a, b, t):
    return tuple(int(x + (y - x) * t) for x, y in zip(a, b))


def vgrad(img, y0, y1, stops):
    """vertical gradient through colour stops [(t, rgb), ...] between y0 and y1 (2x coordinates)"""
    d = ImageDraw.Draw(img)
    for y in range(y0, y1):
        t = (y - y0) / max(1, y1 - y0 - 1)
        for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
            if t0 <= t <= t1:
                d.line([(0, y), (img.width, y)], fill=lerp(c0, c1, (t - t0) / max(1e-6, t1 - t0)))
                break


def scene_behind():
    """dusk sky, a city skyline, the road with lamps; blurred like a photo focused on the wrist"""
    w, h = s(W), s(H)
    img = Image.new("RGB", (w, h))
    vgrad(img, 0, s(HZ), [(0, (12, 16, 38)), (0.45, (38, 36, 84)), (0.78, (150, 78, 102)), (1, (252, 150, 86))])
    vgrad(img, s(HZ), h, [(0, (46, 40, 52)), (1, (14, 14, 20))])
    d = ImageDraw.Draw(img, "RGBA")
    # sun glow on the horizon
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse(S([(300, HZ - 200), (820, HZ + 160)]), fill=(255, 176, 96, 170))
    glow = glow.filter(ImageFilter.GaussianBlur(s(90)))
    img.paste(glow, (0, 0), glow)
    d = ImageDraw.Draw(img, "RGBA")
    # skyline
    rnd = random.Random(3)
    x = -20
    while x < W + 20:
        bw = rnd.randint(40, 110)
        bh = rnd.randint(40, 190) if abs(x - VP[0]) > 160 else rnd.randint(20, 70)
        d.rectangle(S([(x, HZ - bh), (x + bw, HZ + 2)]), fill=(28, 24, 44, 255))
        for wy in range(HZ - bh + 14, HZ - 8, 22):          # a few lit windows
            for wx in range(x + 8, x + bw - 10, 18):
                if rnd.random() < 0.18:
                    d.rectangle(S([(wx, wy), (wx + 7, wy + 9)]), fill=(255, 196, 120, 170))
        x += bw + rnd.randint(-6, 8)
    # road: asphalt wedge, edge lines, dashed centre line
    d.polygon(S([(VP[0] - 14, HZ), (VP[0] + 14, HZ), (W + 700, H), (-700, H)]), fill=(36, 34, 44, 255))
    for side in (-1, 1):
        d.line(S([(VP[0] + side * 12, HZ), (VP[0] + side * 1100, H)]), fill=(230, 220, 200, 150), width=s(5))
    for k in range(14):
        t0 = (k / 14) ** 2.2
        t1 = ((k + 0.45) / 14) ** 2.2
        y0, y1 = HZ + (H - HZ) * t0, HZ + (H - HZ) * t1
        w0, w1 = 2 + 26 * t0, 2 + 26 * t1
        d.polygon(S([(VP[0] - w0 / 2, y0), (VP[0] + w0 / 2, y0), (VP[0] + w1 / 2, y1), (VP[0] - w1 / 2, y1)]),
                  fill=(250, 236, 200, 210))
    # street lamps with warm glow
    lamps = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ld = ImageDraw.Draw(lamps)
    for side in (-1, 1):
        for k in range(1, 6):
            t = (k / 6) ** 1.8
            lx = VP[0] + side * (40 + 1250 * t)
            ly = HZ + (H - HZ) * t * 0.55
            ph = 40 + 520 * t
            d.line(S([(lx, ly), (lx, ly - ph)]), fill=(20, 20, 28, 255), width=max(2, s(2 + 8 * t)))
            ld.ellipse(S([(lx - 20 - 80 * t, ly - ph - 20 - 80 * t), (lx + 20 + 80 * t, ly - ph + 20 + 80 * t)]),
                       fill=(255, 190, 110, 150))
            d.ellipse(S([(lx - 4 - 10 * t, ly - ph - 4 - 10 * t), (lx + 4 + 10 * t, ly - ph + 4 + 10 * t)]),
                      fill=(255, 236, 190, 255))
    lamps = lamps.filter(ImageFilter.GaussianBlur(s(18)))
    img.paste(lamps, (0, 0), lamps)
    return img.filter(ImageFilter.GaussianBlur(s(5)))


def shaded(layer, poly, base, dark, light_side=1):
    """a flat shape with a soft darker edge, for the arm and the hand"""
    w, h = layer.size
    m = Image.new("L", (w, h), 0)
    ImageDraw.Draw(m).polygon(S(poly), fill=255)
    body = Image.new("RGBA", (w, h), base + (255,))
    inner = m.filter(ImageFilter.GaussianBlur(s(22)))
    edge = Image.new("RGBA", (w, h), dark + (255,))
    # darker towards the outline: base where the blurred mask is high, dark where it falls off
    mix = Image.composite(body, edge, inner.point(lambda v: min(255, int(v * 1.9))))
    layer.paste(mix, (0, 0), m)


def floating(img, watch):
    """the Fit3 floating over the road: a warm glow behind it, its shadow on the asphalt below"""
    w, h = img.size
    cx, cy = 540, 1240
    # shadow on the road, flattened by the perspective
    sh = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(sh).ellipse(S([(cx - 210, 1560), (cx + 210, 1630)]), fill=(0, 0, 0, 170))
    sh = sh.filter(ImageFilter.GaussianBlur(s(26)))
    img.paste(sh, (0, 0), sh)
    # glow: teal close to the watch, the sunset's orange around it
    gl = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(gl)
    gd.ellipse(S([(cx - 380, cy - 420), (cx + 380, cy + 420)]), fill=(255, 150, 90, 70))
    gd.ellipse(S([(cx - 240, cy - 300), (cx + 240, cy + 300)]), fill=TEAL + (90,))
    gl = gl.filter(ImageFilter.GaussianBlur(s(80)))
    img.paste(gl, (0, 0), gl)
    wt = watch.rotate(-8, resample=Image.BICUBIC, expand=True)
    x0, y0 = s(cx) - wt.width // 2, s(cy) - wt.height // 2
    pad = s(120)                                   # room for the blur, so the shadow has no hard box edge
    shadow = Image.new("RGBA", (wt.width + 2 * pad, wt.height + 2 * pad), (0, 0, 0, 0))
    shadow.paste((0, 0, 0, 150), (pad, pad), wt.split()[3])
    shadow = shadow.filter(ImageFilter.GaussianBlur(s(30)))
    img.paste(shadow, (x0 - pad + s(12), y0 - pad + s(30)), shadow)
    img.paste(wt, (x0, y0), wt)


def centered(d, y, text, font, fill, shadow=True):
    x = (s(W) - d.textlength(text, font=font)) / 2
    if shadow:
        d.text((x, s(y) + s(3)), text, font=font, fill=(0, 0, 0, 120))
    d.text((x, s(y)), text, font=font, fill=fill)


def story(lang):
    t = TEXT[lang]
    mb.SC = SCENES if lang == "en" or not os.path.isdir(SCENES + "-id") else SCENES + "-id"
    img = scene_behind()
    d = ImageDraw.Draw(img, "RGBA")

    # the app: icon, name, one line on what it is
    icon = Image.open(os.path.join(HERE, "..", "watch", "icon.png")).convert("RGBA").resize((s(132), s(132)), Image.LANCZOS)
    img.paste(icon, ((s(W) - s(132)) // 2, s(258)), icon)
    d = ImageDraw.Draw(img, "RGBA")
    centered(d, 410, "Fit3 Companion", mb.BOLD(s(104)), WHITE)
    centered(d, 534, "App", mb.BOLD(s(104)), MINT)
    centered(d, 704, t["sub"], mb.REG(s(40)), SOFT)

    floating(img, mb.watch(mb.screen("near-left"), 0.92 * SS))
    d = ImageDraw.Draw(img, "RGBA")
    f = mb.REG(s(26))
    fw = d.textlength(t["foot"], font=f) + s(44)
    d.rounded_rectangle(((s(W) - fw) / 2, s(1606), (s(W) + fw) / 2, s(1656)), radius=s(25), fill=(8, 10, 20, 190))
    centered(d, 1612, t["foot"], f, SOFT, shadow=False)

    out = img.resize((W, H), Image.LANCZOS)
    path = os.path.join(OUT, "story-%s.png" % lang)
    out.save(path, optimize=True)
    print("wrote", os.path.normpath(path))


for lang in TEXT:
    story(lang)
