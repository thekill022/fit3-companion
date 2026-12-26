"""emu_test.py: runs the watch app on the real R390XXU0AZA3 firmware code in fit3-toolkit's emulator.

    python -I tools/emu_test.py <fit3-toolkit dir> build/companion.f3x

Needs, inside the toolkit dir: local/re/main-hubtest.bin, made from your own stock package with
    python -I src/build_firmware.py local/firmware/stock-aza3.bin local/firmware/hubtest.bin --no-native-transitions
    python -I src/firmware/fwx.py local/firmware/hubtest.bin main local/re/main-hubtest.bin
and unicorn + capstone. It opens the app from the hub, feeds it scene files and checks the LVGL objects it builds."""
import os, struct, sys

TK, F3X = sys.argv[1], sys.argv[2]
sys.path.insert(0, os.path.join(TK, "src", "emu"))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rig import Rig  # noqa: E402
import scene  # noqa: E402

LINE_CLASS, LABEL_CLASS, OBJ_CLASS = 0x2C388D88, 0x2C388A94, None
HUB = "/user/hub/a%02d.f3x"
fails = 0


def ok(claim, cond, seen=""):
    global fails
    print("%s  %s%s" % ("PASS" if cond else "FAIL", claim, "" if cond else "   -> %r" % (seen,)))
    fails += 0 if cond else 1


r = Rig(os.path.join(TK, "local", "re", "main-hubtest.bin"))
e = r.e
r.files[HUB % 0] = open(F3X, "rb").read()
scr = r.create()
lst = r.children(scr)[1]
rows = r.children(lst)
ok("the hub lists the app", [r.alltext(x) for x in rows] == [["Companion"]], [r.alltext(x) for x in rows])
r.calls.clear()
r.click(rows[0])
open_calls = list(r.calls)
r.calls.clear()
kids = r.children(scr)
root = kids[2] if len(kids) > 2 else None
ok("the app opens and builds its page", root is not None)
print("      (calls while opening: %r)" % open_calls)
objs = r.children(root)
lines = [o for o in objs if e.u32(o) == LINE_CLASS]
labels = [o for o in objs if e.u32(o) == LABEL_CLASS]
visible = lambda os_: [o for o in os_ if not r.hidden(o)]
ok("pool: 12 boxes, 24 lines, 8 + 3 labels", len(objs) == 12 + 24 + 11 and len(lines) == 24 and len(labels) == 11, (len(objs), len(lines), len(labels)))
ok("without a scene it shows the waiting text only", [r.text(l) for l in visible(labels)] == ["Fit3 Companion", "Open the phone app and pick a place"], [r.text(l) for l in visible(labels)])

W = 0xFFFF
BLUE = scene.rgb565(33, 150, 243)
s1 = scene.encode(1,
                  rects=[(0, 0, 256, 96, scene.rgb565(18, 110, 100), 0)],
                  lines=[(BLUE, 10, [(128, 300), (128, 200), (180, 120)]), (W, 6, [(20, 60), (40, 20), (60, 60)])],
                  labels=[(80, 20, 170, 3, 0, W, "350 m"), (80, 62, 170, 8, 0, W, "Jl. Parangtritis")],
                  vib_id=1, vib_seq=5)
r.files[scene.path(1)] = s1
r.tick += 400
r.timer_cb()
WM = e.u32(0x2c224d68)  # literal of 0x2c224d60: the window manager block; +0xe7 = "screen may not go off"
ok("a fresh scene with KEEP_AWAKE turns the screen-off policy off", e.u8(WM + 0xe7) == 1, e.u8(WM + 0xe7))
vl = visible(lines)
# (line sizes are only resolved by a layout pass, which this rig does not run; tools/render_lines.py covers drawing)
ok("scene 1: two visible lines", len(vl) == 2, len(vl))
ok("line 1 points: count 3, first point (128,300)", e.u32(vl[0] + 48) & 0xFFFF == 3 and struct.unpack("<ii", bytes(e.read(e.u32(vl[0] + 44), 8))) == (128, 300))
ok("line 2 points: count 3, first point (20,60)", e.u32(vl[1] + 48) & 0xFFFF == 3 and struct.unpack("<ii", bytes(e.read(e.u32(vl[1] + 44), 8))) == (20, 60))
ok("labels: the two texts, waiting text hidden", [r.text(l) for l in visible(labels)] == ["350 m", "Jl. Parangtritis"], [r.text(l) for l in visible(labels)])
ok("no vibration on the first scene", not any(c[0] == "motor" for c in r.calls), r.calls)

r.calls.clear()
bad = bytearray(scene.encode(2, lines=[(W, 4, [(0, 0), (10, 10)])], vib_id=1, vib_seq=6))
bad[20] ^= 0xFF
r.files[scene.path(2)] = bytes(bad)
r.tick += 400
r.timer_cb()
ok("a damaged scene is ignored (still two lines, no buzz)", len(visible(lines)) == 2 and not r.calls, (len(visible(lines)), r.calls))

r.files[scene.path(2)] = scene.encode(2, lines=[(W, 4, [(0, 0), (10, 10)])], labels=[(0, 300, 256, 8, 2, W, "Lurus")], vib_id=1, vib_seq=6)
r.tick += 400
r.timer_cb()
ok("scene 2: one line, one label", len(visible(lines)) == 1 and [r.text(l) for l in visible(labels)] == ["Lurus"], (len(visible(lines)), [r.text(l) for l in visible(labels)]))
ok("vib_seq changed: one short buzz", ("motor", 1, 1) in r.calls, r.calls)

r.files[scene.path(1)] = s1  # an older sequence number in slot 1 must not come back
r.tick += 400
r.timer_cb()
ok("an older scene is not shown again", len(visible(lines)) == 1)

r.tick += 21000
r.timer_cb()
ok("no new scene for 21 s: the waiting-for-phone text appears", "Waiting for phone..." in [r.text(l) for l in visible(labels)], [r.text(l) for l in visible(labels)])
ok("... and the screen may sleep again", e.u8(WM + 0xe7) == 0, e.u8(WM + 0xe7))

big = scene.encode(3, rects=[(0, i * 10, 256, 10, W, 0) for i in range(12)],
                   lines=[(W, 2, [(i, j) for j in range(16)]) for i in range(24)] + [],
                   labels=[(0, i * 30, 256, 8, 0, W, "x" * 27) for i in range(8)])
r.files[scene.path(3)] = big
r.tick += 400
r.timer_cb()
ok("the largest scene (12 boxes, 24 lines, 384 points, 8 labels) loads", len(visible(lines)) == 24 and len([o for o in visible(labels) if r.text(o) == "x" * 27]) == 8, len(visible(lines)))

# scene files made by the Android app (android/app/build/scenes, from SceneTest), if given
seqn = 10
for extra in sys.argv[3:]:
    data = open(extra, "rb").read()
    nl, nt = data[9], data[10]
    npts_per = [data[16 + 12 * data[8] + 4 * i + 3] for i in range(nl)]
    seqn += 1
    data = bytearray(data); struct.pack_into("<I", data, 4, seqn)
    import zlib; struct.pack_into("<I", data, len(data) - 4, zlib.crc32(bytes(data[:-4])) & 0xFFFFFFFF)
    r.files[scene.path(seqn)] = bytes(data)
    r.tick += 400
    r.timer_cb()
    want = sum(1 for n in npts_per if n >= 2)
    ok("%s: %d lines and %d labels shown" % (os.path.basename(extra), want, nt), len(visible(lines)) == want and len([o for o in visible(labels) if r.text(o) not in ("Menunggu HP...", "Waiting for phone...")]) == nt, (len(visible(lines)), [r.text(o) for o in visible(labels)]))

r.freed.clear()
ok("a scene without KEEP_AWAKE (idle screen) lets the screen sleep", e.u8(WM + 0xe7) == (0 if len(sys.argv) > 3 else 1), e.u8(WM + 0xe7))
r.gesture(2)
ok("back closes the app and gives the screen-off setting back", e.u8(WM + 0xe7) == 0, e.u8(WM + 0xe7))
print("\n%d failure(s)" % fails)
sys.exit(1 if fails else 0)
