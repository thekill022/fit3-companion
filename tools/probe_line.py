"""Probe the lv_line functions and line style setters on the stock AZA3 image (emulator)."""
import sys, os
TK = sys.argv[1]
sys.path.insert(0, os.path.join(TK, "src", "emu"))
from probe_lvgl import Probe
from capstone import Cs, CS_ARCH_ARM, CS_MODE_THUMB
p = Probe(os.path.join(TK, "local", "re", "main-stock.bin")); e = p.e
md = Cs(CS_ARCH_ARM, CS_MODE_THUMB)
def dis(addr, n=24):
    code = e.read(addr, n)
    return "; ".join("%s %s" % (i.mnemonic, i.op_str) for i in md.disasm(bytes(code), addr))
for name, a in [("set_bg_color", 0x2c27d53c), ("set_text_color", 0x2c27d69a), ("set_line_width", 0x2c27d60a), ("set_line_rounded", 0x2c27d628), ("set_line_color", 0x2c27d632)]:
    print(name, hex(a), "|", dis(a, 20))
scr = e.call(0x2c27cb84, 0)
n0 = len(e.allocs)
line = e.call(0x2c296654, scr)
print("line obj", hex(line), "allocs", [s for _, s in e.allocs[n0:]])
cls = e.u32(line); bits = e.u32(cls + 0x1c); print("class", hex(cls), "instance_size", (bits >> 4) & 0xffff, "base", hex(e.u32(cls)))
pts = e.alloc(16, 0)
for i, (x, y) in enumerate([(10, 20), (100, 200), (200, 30), (5, 5)]):
    e.write(pts + 4 * i, x.to_bytes(2, "little", signed=True) + y.to_bytes(2, "little", signed=True))
e.call(0x2c29666c, line, pts, 4)
print("after set_points: +44", hex(e.u32(line + 44)), "+48", e.u32(line + 48) & 0xffff, "w,h via obj coords", [e.u32(line + o) for o in (0x14, 0x18, 0x1c, 0x20)])
for a, v in [(0x2c27d60a, 6), (0x2c27d628, 1), (0x2c27d632, 0x041f)]:
    e.call(a, line, v, 0)
print("style setters ran without fault")
