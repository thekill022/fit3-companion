"""scene.py: encoder of the scene file (watch/cn_scene.h), for tests and for sending a demo from a PC.
The Android app has its own encoder (Scene.kt) with the same layout."""
import struct, zlib

MAGIC = 0x31534E43
MAX_RECTS, MAX_LINES, MAX_PTS, MAX_LABELS, TEXT = 12, 24, 400, 8, 28
KEEP_AWAKE = 1
LANG_ID = 2


def rgb565(r, g, b):
    return ((r & 0xF8) << 8) | ((g & 0xFC) << 3) | (b >> 3)


def encode(seq, rects=(), lines=(), labels=(), flags=KEEP_AWAKE, vib_id=0, vib_seq=0):
    """rects: (x, y, w, h, color, radius); lines: (color, width, [(x, y), ...]); labels: (x, y, w, font, align, color, text)"""
    assert len(rects) <= MAX_RECTS and len(lines) <= MAX_LINES and len(labels) <= MAX_LABELS
    pts = [p for _, _, ps in lines for p in ps]
    assert len(pts) <= MAX_PTS and all(len(ps) <= 255 for _, _, ps in lines)
    out = struct.pack("<IIBBBBHBB", MAGIC, seq & 0xFFFFFFFF, len(rects), len(lines), len(labels), flags, len(pts), vib_id, vib_seq & 0xFF)
    for x, y, w, h, color, radius in rects:
        out += struct.pack("<hhhhHBB", x, y, w, h, color, radius, 0)
    for color, width, ps in lines:
        out += struct.pack("<HBB", color, width, len(ps))
    for x, y in pts:
        out += struct.pack("<hh", x, y)
    for x, y, w, font, align, color, text in labels:
        raw = text.encode("ascii", "replace")[:TEXT - 1]
        out += struct.pack("<hhhBBH", x, y, w, font, align, color) + raw + bytes(TEXT - len(raw))
    return out + struct.pack("<I", zlib.crc32(out) & 0xFFFFFFFF)


def path(seq):
    return "/user/cnsc%d.dat" % (seq & 1)
