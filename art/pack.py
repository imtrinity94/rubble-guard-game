"""Packs the pictures into the game's atlas pages. Run: python pack.py RENDER_DIR ASSETS_DIR"""
import sys, os, glob
from PIL import Image
src, out = sys.argv[1:3]; os.makedirs(out, exist_ok=True); S = 2048; PAD = 3
items = []
for f in sorted(glob.glob(src+"/*.png")):
    name = os.path.basename(f)[:-4]
    if name.startswith("w_") or name == "plate": continue
    im = Image.open(f).convert("RGBA"); keep = name.startswith("ui_") or name in ("white", "planks"); box = (0, 0)+im.size if keep else im.getchannel("A").point(lambda v: 255 if v > 3 else 0).getbbox() or (0, 0, 1, 1)
    items.append((name, im.crop(box), im.size, box))
# the same pieces next to each other: interface first, then by height
items.sort(key=lambda t: (-t[1].height, t[0])); pages = []
for it in items:
    w, h = it[1].width+PAD, it[1].height+PAD
    for p in pages:
        sh = min((s for s in p["shelves"] if s[1] >= h and s[2]+w <= S and s[1] <= h*1.35), key=lambda s: s[1], default=None)
        if sh is None and p["y"]+h <= S: sh = [p["y"], h, PAD]; p["shelves"].append(sh); p["y"] += h
        if sh: break
    else: p = {"y": PAD, "shelves": [], "im": Image.new("RGBA", (S, S), (0, 0, 0, 0)), "it": []}; pages.append(p); sh = [p["y"], h, PAD]; p["shelves"].append(sh); p["y"] += h
    p["im"].paste(it[1], (sh[2], sh[0])); p["it"].append((it, sh[2], sh[0])); sh[2] += w
for f in glob.glob(out+"/game*.png"): os.remove(f)
with open(out+"/game.atlas", "w") as a:
    for i, p in enumerate(pages):
        n = f"game{i}.png"; h = S if p["y"] > S/2 else S//2; p["im"].crop((0, 0, S, h)).save(os.path.join(out, n), optimize=True)
        a.write(f"\n{n}\nsize: {S},{h}\nformat: RGBA8888\nfilter: MipMapLinearLinear,Linear\nrepeat: none\n")
        for (name, im, (ow, oh), b), x, y in p["it"]:
            a.write(f"{name}\n  rotate: false\n  xy: {x}, {y}\n  size: {im.width}, {im.height}\n"+("  split: 22, 22, 22, 22\n" if name.startswith("ui_") else "")+f"  orig: {ow}, {oh}\n  offset: {b[0]}, {oh-b[3]}\n  index: -1\n")
for f in glob.glob(src+"/big/*.png")+glob.glob(src+"/w_*.png"): Image.open(f).convert("RGB").save(os.path.join(out, os.path.basename(f)[:-4]+".jpg"), quality=90)
print(len(items), "pictures on", len(pages), "pages")
