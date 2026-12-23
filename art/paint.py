"""Paints everything that isn't a 3D model: ground, water, marks, smoke and fire, power-up icons and interface pieces.
Run: python paint.py RENDER_DIR   (adds its pictures next to the rendered ones; needs numpy and pillow)"""
import sys, os, math, random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
OUT = sys.argv[1]; BIG = os.path.join(OUT, "big"); os.makedirs(BIG, exist_ok=True)
rng = np.random.default_rng(7); R = random.Random(7)
def save(a, name, big=False):
    im = a if isinstance(a, Image.Image) else Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)); im.save(os.path.join(BIG if big else OUT, name+".png"))
def noise(n, cells, octaves=5, seed=0, pers=.5):
    """seamless noise, 0 to 1"""
    r = np.random.default_rng(seed); out = np.zeros((n, n), np.float32); amp = 1; tot = 0
    for o in range(octaves):
        c = cells*2**o
        if c > n: break
        g = r.random((c, c)).astype(np.float32); x = np.arange(n)*c/n; i = x.astype(int); f = x-i; f = f*f*(3-2*f); j = (i+1) % c
        a = g[:, i]*(1-f)+g[:, j]*f; out += amp*(a[i]*(1-f)[:, None]+a[j]*f[:, None]); tot += amp; amp *= pers
    out /= tot; return (out-out.min())/(out.max()-out.min())
def wrapdraw(n, f):
    """draws on a canvas that wraps round, so the picture repeats without a seam"""
    im = Image.new("L", (2*n, 2*n), 0); f(ImageDraw.Draw(im)); a = np.asarray(im, np.float32)/255; return np.maximum.reduce([a[:n, :n], a[n:, :n], a[:n, n:], a[n:, n:]])
def blur(a, r):
    n = a.shape[0]; p = min(n, int(r*4)+4); b = np.pad(a, p, mode="wrap"); im = Image.fromarray((np.clip(b, 0, 1)*255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r)); return np.asarray(im, np.float32)[p:-p, p:-p]/255
def relief(h, k):
    """light from the top left"""
    return ((np.roll(h, 1, 0)-np.roll(h, -1, 0))+(np.roll(h, 1, 1)-np.roll(h, -1, 1)))*-k
def cracks(d, n, count, w, seed):
    r = random.Random(seed)
    def go(x, y, a, L, w):
        for _ in range(L):
            a += r.uniform(-.7, .7); s = r.uniform(8, 20); x2, y2 = x+math.cos(a)*s, y+math.sin(a)*s; d.line((x, y, x2, y2), fill=255, width=max(1, int(w)))
            if r.random() < .16 and L > 6: go(x2, y2, a+r.choice((-1, 1))*r.uniform(.6, 1.3), L//2, w*.7)
            x, y = x2, y2; w *= .97
    for _ in range(count): go(r.uniform(0, n), r.uniform(0, n), r.uniform(0, 6.28), r.randint(9, 24), w)
def ground(name, base, tint, slab, dirt, stripes=False, wet=0):
    """8 x 8 tiles, 1024 px, repeating"""
    n = 1024; a = noise(n, 4, 7, 1+slab); b = noise(n, 16, 6, 2+slab, .65); c = noise(n, 128, 3, 3, .8); g = rng.random((n, n)).astype(np.float32)
    h = a*.35+b*.4+c*.5; joints = np.zeros((n, n), np.float32)
    if slab:
        def f(d):
            for k in range(0, 2*n+1, n//slab): d.line((k, 0, k, 2*n), fill=255, width=6); d.line((0, k, 2*n, k), fill=255, width=6)
        joints = blur(wrapdraw(n, f), 1.2)
        for i in range(slab):
            for j in range(slab): s = n//slab; h[j*s:(j+1)*s, i*s:(i+1)*s] += R.uniform(-.05, .05)
    cr = wrapdraw(n, lambda d: cracks(d, n, 9 if slab else 13, 4, slab+5)); crs = blur(cr, 1); h = h-joints*.7-crs*.8
    peb = wrapdraw(n, lambda d: [d.ellipse((x, y, x+s, y+s), fill=R.randint(120, 255)) for x, y, s in [(R.uniform(0, n), R.uniform(0, n), R.choice((2, 2, 3, 3, 4, 6, 8))) for _ in range(900)]]); h = h+blur(peb, .7)*.35
    L = relief(h, 52)+relief(blur(np.clip(h, 0, 1), 5), 110); shade = .86+.4*(a-.5)+.26*(b-.5)+.2*(g-.5)*.9
    rgb = np.array(base, np.float32)[None, None]*shade[..., None]+np.array(tint, np.float32)[None, None]*((b-.45)*dirt)[..., None]+L[..., None]*np.array((1.1, 1, .86))
    stain = np.clip((noise(n, 5, 6, 9+slab)-.6)*4.2, 0, 1); rgb *= (1-.3*stain)[..., None]; rgb *= (1-.78*joints)[..., None]; rgb *= (1-.8*crs)[..., None]
    if stripes:
        pass
    save(rgb, name, True)
ground("ground_yard", (112, 104, 94), (70, 46, 26), 2, 1.1); ground("ground_asphalt", (74, 74, 80), (46, 36, 30), 0, .9); ground("ground_dust", (142, 116, 84), (60, 34, 12), 0, 1.3); ground("ground_steelyard", (88, 92, 96), (74, 42, 22), 4, 1.0)
# water: two layers of ripples that drift over each other in the shader
n = 512; w1 = noise(n, 6, 4, 21); w2 = noise(n, 9, 4, 22); ridge = 1-np.abs(w1-.5)*2; r2 = 1-np.abs(w2-.5)*2
save(np.stack([ridge**4*255, r2**4*255, noise(n, 4, 5, 23)*255], -1), "ripples", True)
# a tile of armour plate for the console round the battlefield
n = 256; h = noise(n, 8, 5, 31); s = wrapdraw(n, lambda d: [d.rectangle((k*128-3, 0, k*128+2, 512), fill=255) or d.rectangle((0, k*128-3, 512, k*128+2), fill=255) for k in range(5)]); sb = blur(s, 1.4)
riv = wrapdraw(n, lambda d: [d.ellipse((x*128+a-5, y*128+b-5, x*128+a+5, y*128+b+5), fill=255) for x in range(2) for y in range(2) for a in (16, 112) for b in (16, 112)]); H = h*.3-sb*1.2+blur(riv, 1.5)*1.1
scr = wrapdraw(n, lambda d: [d.line((x, y, x+R.uniform(-30, 30), y+R.uniform(-9, 9)), fill=R.randint(30, 110)) for x, y in [(R.uniform(0, n), R.uniform(0, n)) for _ in range(70)]])
save(np.array((46, 45, 44), np.float32)[None, None]*(.75+.5*h+.35*scr)[..., None]*(1-.55*sb)[..., None]+(relief(H, 40))[..., None], "plate_dark", True)
# smoke, fire and light: soft white shapes, coloured in the game
def puff(n, seed, hard):
    y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; d = np.hypot(x, y); q = noise(n, 4, 5, seed); v = np.clip((1-d-(q-.35)*.75)*hard, 0, 1); sh = np.clip(.62+.5*(-(x+y))*.5+(noise(n, 5, 5, seed+50)-.5)*.7, .2, 1)
    v = v*v*(3-2*v)*np.clip((1-d)*6, 0, 1); return np.dstack([sh*255]*3+[v*255])
for i in range(4): save(puff(128, 40+i, 1.7), f"smoke{i}")
def fire(n, seed):
    y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; d = np.hypot(x, y); q = noise(n, 4, 5, seed); v = np.clip((1-d-(q-.3)*.9)*1.9, 0, 1)*np.clip((1-d)*5, 0, 1); t = np.clip(v*1.25, 0, 1)
    return np.dstack([255*np.clip(t*2.6, 0, 1), 255*np.clip(t*1.7-.28, 0, 1), 255*np.clip(t*2.2-1.3, 0, 1), 255*np.clip(v*1.6, 0, 1)])
for i in range(4): save(fire(128, 60+i), f"fire{i}")
y, x = np.mgrid[0:128, 0:128]/127*2-1; d = np.hypot(x, y); g = np.clip(1-d, 0, 1); W = np.full((128, 128, 3), 255.)
save(np.dstack([W, 255*g**2.2]), "glow"); ring = np.exp(-((d-.82)/.06)**2)*np.clip((1-d)*12, 0, 1); save(np.dstack([W, 255*ring]), "ring")
save(np.dstack([W, 255*np.clip((1-d)*30, 0, 1)]), "disc")
cone_a = np.arctan2(x, -y+1.0); cone_d = np.hypot(x, -y+1.0)/2; save(np.dstack([W, 255*np.exp(-(cone_a/.36)**2)*np.clip(1-cone_d, 0, 1)**1.3*np.clip(cone_d*9, 0, 1)]), "beam")
save(np.full((32, 32, 4), 255.), "white"); sx = np.exp(-(x*5)**2)*np.clip(1-np.abs(y), 0, 1)**1.5; save(np.dstack([W, 255*sx]), "streak")
star = np.clip(np.exp(-(x*16)**2)*np.clip(1-np.abs(y), 0, 1)**2+np.exp(-(y*16)**2)*np.clip(1-np.abs(x), 0, 1)**2+g**6, 0, 1); save(np.dstack([W, 255*star]), "flare")
# shell with a hot tip, pointing up
def ss(w, h, f, k=4): im = Image.new("RGBA", (w*k, h*k), (0, 0, 0, 0)); f(ImageDraw.Draw(im), k); return im.resize((w, h), Image.LANCZOS)
def shell(d, k):
    d.rounded_rectangle((9*k, 14*k, 23*k, 44*k), 3*k, fill=(150, 104, 38)); d.rounded_rectangle((9*k, 14*k, 15*k, 44*k), 3*k, fill=(250, 214, 122)); d.polygon([(9*k, 16*k), (16*k, 2*k), (23*k, 16*k)], fill=(232, 222, 200)); d.polygon([(16*k, 2*k), (23*k, 16*k), (17*k, 16*k)], fill=(150, 134, 110)); d.rectangle((8*k, 40*k, 24*k, 45*k), fill=(74, 52, 24))
save(ss(32, 48, shell), "shell")
for i in range(3): save(ss(16, 16, lambda d, k: d.polygon([(8*k+math.cos(q)*R.uniform(3, 7.5)*k, 8*k+math.sin(q)*R.uniform(3, 7.5)*k) for q in [j*1.05 for j in range(6)]], fill=(255, 255, 255, 255))), f"chip{i}")
# marks on the ground
def scorch(seed):
    n = 192; y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; d = np.hypot(x, y); a = np.arctan2(y, x); q = noise(n, 5, 5, seed); ray = np.interp((a+math.pi)/(2*math.pi)*48, np.arange(49), np.r_[rng.random(48), 0])*.35
    v = np.clip((.95-d-ray-(q-.4)*.5)*1.8, 0, 1); return np.dstack([np.full((n, n), 10.), np.full((n, n), 8.), np.full((n, n), 6.), v*215])
for i in range(3): save(scorch(80+i), f"scorch{i}")
def oil(seed):
    n = 160; y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; d = np.hypot(x, y); q = noise(n, 3, 5, seed); v = np.clip((.8-d-(q-.4)*1.1)*6, 0, 1); return np.dstack([np.full((n, n), 12.), np.full((n, n), 11.), np.full((n, n), 13.), v*150])
for i in range(2): save(oil(90+i), f"oil{i}")
def hazard():
    im = Image.new("RGBA", (128, 128), (0, 0, 0, 0)); d = ImageDraw.Draw(im); [d.polygon([(k*32, 128), (k*32+16, 128), (k*32+144, 0), (k*32+128, 0)], fill=(226, 218, 200, 255)) for k in range(-5, 5)]
    a = np.asarray(im, np.float32).copy(); w = noise(128, 8, 5, 101); a[..., 3] *= np.clip((w-.3)*4, 0, 1)*.62; return a
save(hazard(), "hazard")
def dash():
    a = np.zeros((128, 32, 4), np.float32); a[..., :3] = (222, 206, 170); w = noise(128, 10, 4, 102)[:, :32]; a[8:120, 8:24, 3] = 255; a[..., 3] *= np.clip((w-.25)*4, 0, 1)*.55; return a
save(dash(), "dash")
def tyre():
    a = np.zeros((32, 128, 4), np.float32)
    for s in (24, 90):
        for r0 in (6, 20): a[r0:r0+8, s-9:s+9, 3] = 120
    a[..., :3] = (10, 8, 6); return Image.fromarray(a.astype(np.uint8)).filter(ImageFilter.GaussianBlur(1))
save(tyre(), "trackmark")
def manhole(d, k):
    d.ellipse((4*k, 4*k, 92*k, 92*k), fill=(26, 24, 23, 230)); d.ellipse((8*k, 8*k, 88*k, 88*k), fill=(74, 70, 66)); d.ellipse((13*k, 13*k, 83*k, 83*k), fill=(56, 53, 50))
    for i in range(7):
        for j in range(7):
            if math.hypot(i-3, j-3) < 3.5: d.rectangle(((19+i*9)*k, (19+j*9)*k, (24+i*9)*k, (24+j*9)*k), fill=(88, 83, 77))
save(ss(96, 96, manhole), "manhole")
for i in range(3):
    def litter(d, k):
        for _ in range(16):
            x, y = R.uniform(10, 118)*k, R.uniform(10, 118)*k; s = R.uniform(2, 7)*k; q = [(x+math.cos(a+R.random())*s, y+math.sin(a+R.random())*s) for a in (0, 1.5, 3.1, 4.6)]; c = R.choice(((122, 60, 36), (94, 44, 26), (110, 104, 96), (60, 56, 52))); d.polygon([(a+1.6*k, b+2*k) for a, b in q], fill=(0, 0, 0, 120)); d.polygon(q, fill=c)
    save(ss(128, 128, litter, 2), f"litter{i}")
# ice and mud: soft edged patches a bit larger than a tile
def patch(ice):
    n = 192; y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; q = noise(n, 5, 5, 110+ice); d = np.maximum(np.abs(x), np.abs(y)); v = np.clip((.93-d-(q-.5)*.3)*7, 0, 1)
    if ice: s = noise(n, 6, 6, 120); c = wrapdraw(n, lambda dr: cracks(dr, n, 4, 2, 8)); b = np.array((176, 210, 228.))[None, None]*(.82+.3*s)[..., None]+(relief(s, 60))[..., None]+c[..., None]*46; v = v*.78
    else: s = noise(n, 7, 6, 121); b = np.array((74, 50, 30.))[None, None]*(.55+.8*s)[..., None]+(relief(blur(s, 1.5), 190))[..., None]*np.array((1.1, 1., .85)); v = v*.93
    return np.dstack([np.clip(b, 0, 255), v*255])
save(patch(1), "ice"); save(patch(0), "mud")
# planks for the bridges: one tile, boards across
pl = np.zeros((128, 128, 3), np.float32)
for i in range(6):
    t = noise(128, 4, 5, 130+i); g = np.asarray(Image.fromarray((t*255).astype(np.uint8)).resize((16, 128)).resize((128, 128)), np.float32)/255; y0, y1 = int(i*21.4), int((i+1)*21.4); c = np.array(R.choice(((132, 96, 58), (116, 82, 48), (146, 108, 68))), np.float32); pl[y0:y1] = (c*(.62+.6*(np.tile(t[:1].T, (1, 128)).T[:1].repeat(y1-y0, 0)*.4+t[y0:y1]*.4+.1))[..., None]); pl[y0:y0+2] *= 1.35; pl[y1-3:y1] *= .28
    for bx in (8, 118): pl[(y0+y1)//2-2:(y0+y1)//2+2, bx-2:bx+2] = 40
save(np.dstack([pl, np.full((128, 128), 255.)]), "planks")
# power-ups: a lit steel plate from the 3D set with an enamel badge on top
COL = {"upgrade": "#d9532c", "strike": "#b03a22", "armour": "#3f6f9c", "fortify": "#7c858c", "jam": "#6d4f9c", "tank": "#6f8a2e", "speed": "#d99a1c", "angel": "#e2d3a4", "hover": "#2a93a8", "extreme": "#1c1a18"}
def icon(kind):
    k = 4; S = 160*k; im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im); w = (255, 246, 226, 255); P = lambda *p, f=w: d.polygon([(x*k*1.6, y*k*1.6) for x, y in p], fill=f)
    def E(x0, y0, x1, y1, f=w): d.ellipse([v*k*1.6 for v in (x0, y0, x1, y1)], fill=f)
    def B(x0, y0, x1, y1, f=w, r=0): d.rounded_rectangle([v*k*1.6 for v in (x0, y0, x1, y1)], r*k, fill=f)
    X = (0, 0, 0, 0)
    if kind == "upgrade": P((50, 24), (74, 50), (61, 50), (61, 60), (39, 60), (39, 50), (26, 50)); B(39, 65, 61, 76)
    if kind == "strike": P((50, 20), (55, 38), (80, 54), (80, 61), (55, 55), (54, 68), (62, 75), (62, 80), (50, 77), (38, 80), (38, 75), (46, 68), (45, 55), (20, 61), (20, 54), (45, 38))
    if kind == "armour": P((50, 20), (75, 29), (73, 55), (50, 80), (27, 55), (25, 29)); P((50, 28), (50, 71), (33, 52), (32, 34), f=(255, 246, 226, 120)); P((50, 28), (67, 34), (66, 52), (50, 71), f=X); P((50, 30), (65, 35), (64, 51), (50, 68), f=(255, 246, 226, 255))
    if kind == "fortify":
        for r in range(4):
            for c in range(-1, 3): x0 = 24+c*18+(9 if r % 2 else 0); B(max(24, x0), 27+r*12, min(76, x0+16), 37+r*12) if min(76, x0+16) > max(24, x0) else None
    if kind == "jam": P((56, 18), (30, 54), (47, 54), (42, 82), (70, 44), (53, 44))
    if kind == "tank": B(24, 34, 34, 76, r=8); B(66, 34, 76, 76, r=8); B(37, 40, 63, 73, r=8); B(46, 20, 54, 52); E(42, 48, 58, 64, X); E(44, 50, 56, 62)
    if kind == "speed": [P((26+q, 28), (40+q, 28), (58+q, 50), (40+q, 72), (26+q, 72), (44+q, 50)) for q in (0, 20)]
    if kind == "angel": c = (74, 52, 16, 255); P((46, 40), (18, 28), (24, 46), (30, 58), (46, 62), f=c); P((54, 40), (82, 28), (76, 46), (70, 58), (54, 62), f=c); B(44, 36, 56, 76, c, 10); d.ellipse([v*k*1.6 for v in (36, 18, 64, 28)], outline=c, width=5*k)
    if kind == "hover": P((28, 34), (72, 34), (78, 52), (22, 52)); [d.arc([v*k*1.6 for v in (18+i*22, 54, 40+i*22, 72)], 200, 340, fill=w, width=6*k) for i in range(3)]; [d.arc([v*k*1.6 for v in (18+i*22, 64, 40+i*22, 82)], 200, 340, fill=w, width=5*k) for i in range(3)]
    if kind == "extreme": g = (255, 200, 70, 255); P((22, 34), (36, 50), (50, 24), (64, 50), (78, 34), (72, 70), (28, 70), f=g); B(28, 73, 72, 79, g); [E(x-5, y-5, x+5, y+5, g) for x, y in ((22, 32), (50, 22), (78, 32))]
    return im.resize((160, 160), Image.LANCZOS)
plate = Image.open(os.path.join(OUT, "plate.png")).convert("RGBA")
for kind, c in COL.items():
    c = tuple(int(c[i:i+2], 16) for i in (1, 3, 5)); im = plate.copy(); g = icon(kind); face = Image.new("RGBA", (160, 160), (0, 0, 0, 0)); d = ImageDraw.Draw(face); d.rounded_rectangle((30, 30, 129, 129), 9, fill=c+(255,)); f = np.asarray(face, np.float32).copy(); yy, xx = np.mgrid[0:160, 0:160]/159.; f[..., :3] = np.clip(f[..., :3]*(1.22-.5*(xx+yy)/2)[..., None], 0, 255); f[..., 3] *= .9; face = Image.fromarray(f.astype(np.uint8)); im.alpha_composite(face)
    sh = Image.new("RGBA", (160, 160), (0, 0, 0, 0)); sh.putalpha(g.getchannel("A").filter(ImageFilter.GaussianBlur(2)).point(lambda v: int(v*.7))); m = Image.new("RGBA", (160, 160), (0, 0, 0, 0)); s = .82; g2 = g.resize((131, 131), Image.LANCZOS); sh2 = sh.resize((131, 131)); m.paste(sh2, (17, 19)); im.alpha_composite(m); m = Image.new("RGBA", (160, 160), (0, 0, 0, 0)); m.paste(g2, (14, 14)); im.alpha_composite(m); save(im, "drop_"+kind)
    save(g, "icon_"+kind)
# the goat
def goat(d, k):
    w, o = (243, 236, 228), (29, 27, 26); S = lambda *p, f=w: d.polygon([(x*k*1.6, y*k*1.6) for x, y in p], fill=f, outline=o, width=3*k)
    S((34, 30), (24, 14), (18, 26), (23, 38), (38, 42)); S((66, 30), (76, 14), (82, 26), (77, 38), (62, 42)); S((31, 36), (50, 24), (69, 36), (63, 70), (55, 80), (45, 80), (37, 70)); S((45, 78), (55, 78), (50, 94)); [d.ellipse([v*k*1.6 for v in b], fill=o) for b in ((38, 42, 45, 51), (55, 42, 62, 51), (44, 64, 56, 71))]
save(ss(160, 160, goat), "goat")
# interface: stretchable plates and symbols
def ui(name, fill, light, dark, edge, r=14, sunk=False):
    k = 4; n = 64; im = Image.new("RGBA", (n*k, n*k), (0, 0, 0, 0)); d = ImageDraw.Draw(im); cut = r*k
    def oct_(m, f): a, b, c = m*k, (n-m)*k, max(2, cut-m*k*.6); d.polygon([(a+c, a), (b-c, a), (b, a+c), (b, b-c), (b-c, b), (a+c, b), (a, b-c), (a, a+c)], fill=f)
    oct_(0, edge); oct_(2, dark if not sunk else light); im2 = Image.new("RGBA", im.size, (0, 0, 0, 0)); im.alpha_composite(im2)
    a, b, c = 2*k, (n-2)*k, cut-4; d.polygon([(a+c, a), (b-c, a), (b, a+c), (b, (n-14)*k), (a, (n-14)*k), (a, a+c)], fill=light if not sunk else dark)
    a, b, c = 4*k, (n-4)*k, cut-8; lo = (n-8)*k if not sunk else (n-4)*k; d.polygon([(a+c, a), (b-c, a), (b, a+c), (b, lo-c), (b-c, lo), (a+c, lo), (a, lo-c), (a, a+c)], fill=fill)
    save(im.resize((n, n), Image.LANCZOS), name)
ui("ui_btn", (70, 64, 58, 255), (112, 103, 94, 255), (34, 31, 28, 255), (12, 11, 10, 255)); ui("ui_btn_down", (56, 51, 46, 255), (80, 73, 66, 255), (26, 24, 22, 255), (12, 11, 10, 255), sunk=True)
ui("ui_main", (217, 83, 44, 255), (250, 142, 96, 255), (128, 40, 16, 255), (20, 9, 5, 255)); ui("ui_main_down", (184, 66, 32, 255), (196, 84, 48, 255), (110, 34, 14, 255), (20, 9, 5, 255), sunk=True)
ui("ui_on", (240, 230, 214, 255), (255, 255, 255, 255), (158, 146, 128, 255), (12, 11, 10, 255)); ui("ui_panel", (30, 28, 26, 236), (74, 68, 62, 236), (16, 15, 14, 240), (8, 8, 7, 220)); ui("ui_slot", (22, 20, 19, 230), (56, 51, 47, 230), (12, 11, 10, 230), (8, 8, 7, 220), sunk=True)
Y = (243, 236, 228)
def sym(name, f): save(ss(64, 64, f, 6), "sym_"+name)
def pl_(d, k, pts, f=Y): d.polygon([(x*k, y*k) for x, y in pts], fill=f)
sym("pause", lambda d, k: (d.rectangle((16*k, 12*k, 27*k, 52*k), fill=Y), d.rectangle((37*k, 12*k, 48*k, 52*k), fill=Y))); sym("play", lambda d, k: pl_(d, k, ((18, 10), (52, 32), (18, 54)))); sym("lock", lambda d, k: (d.arc((20*k, 8*k, 44*k, 40*k), 180, 360, fill=Y, width=6*k), d.rounded_rectangle((13*k, 28*k, 51*k, 56*k), 4*k, fill=Y)))
sym("star", lambda d, k: pl_(d, k, [(32+math.sin(i*math.pi/5)*(28 if i % 2 == 0 else 12), 33-math.cos(i*math.pi/5)*(28 if i % 2 == 0 else 12)) for i in range(10)])); sym("back", lambda d, k: pl_(d, k, ((42, 10), (18, 32), (42, 54), (50, 46), (35, 32), (50, 18)))); sym("arrow", lambda d, k: pl_(d, k, ((32, 12), (54, 46), (10, 46))))
sym("info", lambda d, k: (d.ellipse((26*k, 8*k, 38*k, 20*k), fill=Y), d.rectangle((26*k, 26*k, 38*k, 56*k), fill=Y))); sym("check", lambda d, k: d.line([(12*k, 34*k), (27*k, 49*k), (53*k, 16*k)], fill=Y, width=9*k))
sym("medal", lambda d, k: (pl_(d, k, ((14, 4), (28, 4), (36, 28), (26, 30)), (176, 58, 34)), pl_(d, k, ((50, 4), (36, 4), (28, 28), (38, 30)), (210, 90, 52)), d.ellipse((14*k, 24*k, 50*k, 60*k), fill=(176, 122, 26)), d.ellipse((17*k, 26*k, 47*k, 56*k), fill=(242, 194, 78)), pl_(d, k, [(32+math.sin(i*math.pi/5)*(11 if i % 2 == 0 else 5), 41-math.cos(i*math.pi/5)*(11 if i % 2 == 0 else 5)) for i in range(10)], (150, 98, 16))))
def tk(d, k): d.rounded_rectangle((8*k, 16*k, 18*k, 58*k), 3*k, fill=Y); d.rounded_rectangle((46*k, 16*k, 56*k, 58*k), 3*k, fill=Y); d.rounded_rectangle((21*k, 22*k, 43*k, 55*k), 3*k, fill=Y); d.rectangle((28*k, 4*k, 36*k, 30*k), fill=Y)
sym("tank", tk); sym("skull", lambda d, k: (d.ellipse((10*k, 6*k, 54*k, 46*k), fill=Y), d.rectangle((20*k, 40*k, 44*k, 58*k), fill=Y), d.ellipse((17*k, 22*k, 29*k, 36*k), fill=(0, 0, 0, 0)), d.ellipse((35*k, 22*k, 47*k, 36*k), fill=(0, 0, 0, 0)), [d.rectangle((x*k, 48*k, (x+2)*k, 58*k), fill=(0, 0, 0, 0)) for x in (27, 35)])); sym("gun", lambda d, k: [pl_(d, k, ((x, 54), (x, 22), (x+5, 8), (x+10, 22), (x+10, 54))) for x in (10, 27, 44)]); sym("clock", lambda d, k: (d.ellipse((6*k, 6*k, 58*k, 58*k), outline=Y, width=6*k), d.line([(32*k, 16*k), (32*k, 34*k), (44*k, 40*k)], fill=Y, width=6*k)))
# touch controls
def padbase():
    n = 384; y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; d = np.hypot(x, y); q = noise(n, 6, 5, 140); r = np.clip((.97-d)*60, 0, 1); rim = np.exp(-((d-.9)/.045)**2); dish = np.clip((.82-d)*30, 0, 1); v = 44+q*14+rim*46*(1-.9*(x+y)*.5)-dish*(16+10*(-(x+y)))
    return np.dstack([v*1.04, v, v*.95, r*255])
save(padbase(), "pad_base")
def knob(c, name):
    n = 256; y, x = np.mgrid[0:n, 0:n]/(n-1)*2-1; d = np.hypot(x, y); r = np.clip((.96-d)*50, 0, 1); l = .8+.45*np.clip(-(x+y), -1, 1)*.7*np.clip(d*1.1, 0, 1)+.3*np.exp(-((x+.35)**2+(y+.4)**2)*7); e = np.clip((d-.78)*8, 0, 1); a = np.array(c, np.float32)[None, None]*(l*(1-.4*e))[..., None]; save(np.dstack([np.clip(a, 0, 255), r*255]), name)
knob((94, 88, 81), "pad_knob"); knob((217, 83, 44), "fire_btn")
print("painted")
