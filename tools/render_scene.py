"""render_scene.py: draws scene files (watch/cn_scene.h) to PNG, roughly as the watch shows them.
Fonts are approximated (any TTF; the watch uses Roboto Medium). python -I tools/render_scene.py out.png a.dat [b.dat ...]
Several files are drawn side by side."""
import struct, sys, zlib
from PIL import Image, ImageDraw, ImageFont

SIZES = [86, 48, 44, 40, 36, 32, 30, 28, 24, 23, 20]  # ROBOTO_MEDIUM(i), fit3-toolkit docs/details.md
FONT_FILES = ["C:/Windows/Fonts/segoeuisb.ttf", "C:/Windows/Fonts/arialbd.ttf", "DejaVuSans-Bold.ttf"]


def font(px):
    for f in FONT_FILES:
        try:
            return ImageFont.truetype(f, int(px * 0.82))
        except OSError:
            pass
    return ImageFont.load_default()


def c565(c):
    return ((c >> 11) * 255 // 31, ((c >> 5) & 63) * 255 // 63, (c & 31) * 255 // 31)


def parse(b):
    magic, seq, nr, nl, nt, flags, npts, vid, vseq = struct.unpack_from("<IIBBBBHBB", b, 0)
    assert magic == 0x31534E43, "bad magic"
    assert zlib.crc32(b[:-4]) & 0xFFFFFFFF == struct.unpack_from("<I", b, len(b) - 4)[0], "bad crc"
    o = 16
    rects = [struct.unpack_from("<hhhhHBB", b, o + 12 * i) for i in range(nr)]; o += 12 * nr
    lines = [struct.unpack_from("<HBB", b, o + 4 * i) for i in range(nl)]; o += 4 * nl
    pts = [struct.unpack_from("<hh", b, o + 4 * i) for i in range(npts)]; o += 4 * npts
    labels = []
    for i in range(nt):
        x, y, w, f, al, col = struct.unpack_from("<hhhBBH", b, o); txt = b[o + 10:o + 38].split(b"\0")[0].decode("ascii")
        labels.append((x, y, w, f, al, col, txt)); o += 38
    assert o + 4 == len(b), "size mismatch"
    return rects, lines, pts, labels


def draw(b):
    rects, lines, pts, labels = parse(b)
    img = Image.new("RGB", (256, 402), (0, 0, 0)); d = ImageDraw.Draw(img)
    def boxes(rs):
        for x, y, w, h, col, rad, _ in rs:
            if w > 0 and h > 0:
                d.rounded_rectangle((x, y, x + w - 1, y + h - 1), radius=min(rad, (min(w, h) - 1) // 2), fill=c565(col))
    boxes(rects[:4])                      # boxes 0..3 under the lines, like the watch
    k = 0
    for col, width, n in lines:
        p = pts[k:k + n]; k += n
        d.line(p, fill=c565(col), width=width, joint="curve")   # flat ends, like the watch
    boxes(rects[4:])
    for x, y, w, f, al, col, txt in labels:
        fn = font(SIZES[f] if f < len(SIZES) else 24)
        tw = d.textlength(txt, font=fn)
        tx = x + (w - tw) / 2 if al == 2 else x + w - tw if al == 3 else x
        d.text((tx, y), txt, font=fn, fill=c565(col))
    # the Fit3's rounded screen corners
    mask = Image.new("L", img.size, 0); ImageDraw.Draw(mask).rounded_rectangle((0, 0, 255, 401), radius=44, fill=255)
    out = Image.new("RGB", img.size, (40, 40, 44)); out.paste(img, mask=mask)
    return out


if __name__ == "__main__":
    imgs = [draw(open(p, "rb").read()) for p in sys.argv[2:]]
    sheet = Image.new("RGB", (len(imgs) * 272 + 16, 418), (40, 40, 44))
    for i, im in enumerate(imgs):
        sheet.paste(im, (16 + i * 272, 8))
    sheet.save(sys.argv[1])
    print("wrote", sys.argv[1])
