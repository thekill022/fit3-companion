"""make_icon.py: draws watch/icon.png, the 64 x 64 icon of the app in the hub's list.
A teal disc with a white route line and a navigation chevron. python -I tools/make_icon.py"""
import os
from PIL import Image, ImageDraw

S = 4  # draw at 4x, then downscale for smooth edges
img = Image.new("RGBA", (64 * S, 64 * S), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.ellipse((2 * S, 2 * S, 62 * S, 62 * S), fill=(31, 160, 146, 255))
route = [(20, 52), (24, 38), (36, 32), (40, 18)]
d.line([(x * S, y * S) for x, y in route], fill=(255, 255, 255, 255), width=5 * S, joint="curve")
for x, y in (route[0], route[-1]):
    d.ellipse(((x - 2.5) * S, (y - 2.5) * S, (x + 2.5) * S, (y + 2.5) * S), fill=(255, 255, 255, 255))
chev = [(40, 8), (47, 22), (40, 18), (33, 22)]
d.polygon([(x * S, y * S) for x, y in chev], fill=(255, 214, 64, 255))
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "watch", "icon.png")
img.resize((64, 64), Image.LANCZOS).save(out)
print("wrote", os.path.normpath(out))
