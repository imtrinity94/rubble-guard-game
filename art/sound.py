"""Makes the game's sound effects. Run: python sound.py ASSETS_DIR   (needs numpy and ffmpeg)"""
import sys, os, subprocess, wave
import numpy as np
out = sys.argv[1]+"/sound"; os.makedirs(out, exist_ok=True); SR = 44100; rng = np.random.default_rng(3)
def T(d): return np.arange(int(d*SR))/SR
def low(x, f):
    """one pole low pass; f may change over time"""
    f = np.broadcast_to(f, x.shape); k = 1-np.exp(-2*np.pi*f/SR); y = np.empty_like(x); s = 0.
    for i in range(len(x)): s += k[i]*(x[i]-s); y[i] = s
    return y
def noise(d, f0, f1, v, decay=5, att=.002):
    t = T(d); f = f0*(f1/f0)**(t/d); n = low(low(rng.uniform(-1, 1, len(t)), f), f); n /= np.abs(n).max(); return n*v*np.exp(-t/d*decay)*np.clip(t/att, 0, 1)
def tone(d, f0, f1, v, decay=5, kind="sine", at=0.):
    t = T(d); ph = 2*np.pi*np.cumsum(f0*(f1/f0)**(t/d))/SR; w = {"sine": np.sin(ph), "tri": 2/np.pi*np.arcsin(np.sin(ph)), "sq": np.tanh(4*np.sin(ph)), "saw": ((ph/np.pi) % 2)-1}[kind]
    return np.r_[np.zeros(int(at*SR)), w*v*np.exp(-t/d*decay)*np.clip(t/.003, 0, 1)*np.clip((d-t)/.01, 0, 1)]
def mix(*a): n = max(map(len, a)); return sum(np.pad(x, (0, n-len(x))) for x in a)
def room(x, d=.35, v=.25): t = T(d); ir = rng.uniform(-1, 1, len(t))*np.exp(-t/d*6); n = len(x)+len(ir); w = np.fft.irfft(np.fft.rfft(x, n)*np.fft.rfft(ir, n), n); w /= np.abs(w).max()+1e-9; return mix(x, w*v*np.abs(x).max())
def ring(f, d, v): return mix(*[tone(d*k, f*m, f*m*.997, v/(i+1), 7) for i, (m, k) in enumerate(((1, 1), (2.76, .7), (5.4, .45), (8.9, .3)))])
S = {
 "shot": room(mix(noise(.2, 5200, 300, .9, 7), tone(.2, 210, 48, .9, 5), noise(.03, 9000, 5000, .5, 4)), .3, .22),
 "shotfoe": room(mix(noise(.17, 2600, 240, .55, 7), tone(.16, 160, 50, .5, 5)), .25, .2),
 "shotbig": room(mix(noise(.36, 4200, 160, 1, 6), tone(.36, 150, 34, 1, 4.5)), .5, .3),
 "brick": mix(noise(.24, 2600, 300, .7, 6), *[np.r_[np.zeros(int(rng.uniform(.01, .16)*SR)), noise(.05, 3800, 900, .35, 5)] for _ in range(6)]),
 "steel": mix(ring(1180, .3, .45), noise(.04, 9000, 4000, .5, 4)), "boom": room(mix(noise(.95, 2400, 70, 1, 5), tone(.6, 115, 26, 1, 4), *[np.r_[np.zeros(int(rng.uniform(.1, .6)*SR)), noise(.07, 2600, 500, .22, 5)] for _ in range(9)]), .8, .35),
 "big": room(mix(noise(2, 2000, 45, 1, 5), tone(1.3, 85, 20, 1.1, 4), noise(.3, 6000, 500, .6, 6), *[np.r_[np.zeros(int(rng.uniform(.2, 1.4)*SR)), noise(.09, 2200, 400, .25, 5)] for _ in range(16)]), 1.4, .45),
 "fall": tone(1.8, 1500, 240, .35, .6), "alarm": mix(*[tone(.2, 640, 470, .4, 1.2, "sq", i*.26) for i in range(3)]),
 "get": room(mix(*[tone(.3, f, f, .4, 5, "tri", i*.07) for i, f in enumerate((523, 659, 784, 1047))]), .4, .3), "win": room(mix(*[tone(.7 if i == 3 else .3, f, f, .4, 4, "tri", i*.13) for i, f in enumerate((392, 523, 659, 784))], *[tone(.7, f, f, .14, 4, "saw", .39) for f in (392, 523, 659)]), .7, .35),
 "jet": mix(noise(1.6, 600, 5200, .5, 0, .5)*np.exp(-((T(1.6)-.75)/.38)**2), tone(1.6, 320, 90, .16, 1, "saw")*np.exp(-((T(1.6)-.75)/.4)**2)), "wind": noise(2.6, 500, 900, .6, 0, .8)*np.exp(-((T(2.6)-1.3)/.7)**2),
 "click": mix(tone(.05, 900, 420, .4, 5, "tri"), noise(.02, 6000, 3000, .25, 4)), "lose": room(mix(*[tone(.9 if i == 3 else .34, f, f*.985, .4, 3, "tri", i*.26) for i, f in enumerate((392, 349, 311, 233))]), .8, .4),
 "clang": room(mix(ring(310, 1.3, .8), noise(.2, 3000, 200, .9, 6), tone(.5, 90, 36, 1, 4)), 1.2, .5), "count": tone(.12, 700, 690, .4, 4, "tri"), "go": tone(.35, 1050, 1040, .45, 4, "tri"),
}
# engine: a loop without a seam
n = SR; t = np.arange(n)/SR; e = sum(np.sin(2*np.pi*f*t+p)*v for f, v, p in ((44, .5, 0), (66, .32, 1), (88, .28, 2), (132, .16, .5), (176, .1, 1.5)))*(.75+.25*np.sin(2*np.pi*22*t)); r = np.fft.rfft(rng.uniform(-1, 1, n)); r[900:] = 0; r[:60] = 0; q = np.fft.irfft(r, n); e += q/np.abs(q).max()*.35*(.6+.4*np.sin(2*np.pi*22*t)); S["engine"] = e
for k, x in S.items():
    x = np.tanh(x*1.15); x = x/np.abs(x).max()*(.5 if k in ("engine", "click", "count", "fall") else .85); p = f"{out}/{k}.wav"
    if k != "engine": x[-400:] *= np.linspace(1, 0, 400)
    w = wave.open(p, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes()); w.close()
    if k != "engine": subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-c:a", "libvorbis", "-q:a", "4", p[:-3]+"ogg"], check=True); os.remove(p)
print(len(S), "sounds")
