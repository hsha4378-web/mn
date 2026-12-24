"""Makes every sound and the music of the game from scratch (numpy + ffmpeg). Run: python3 tools/make_sounds.py"""
import numpy as np, subprocess, os, sys
from concurrent.futures import ThreadPoolExecutor
R = 32000
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'assets', 'sound')
rng = np.random.default_rng(7)
def t(d): return np.arange(int(d * R)) / R
def noise(d): return rng.uniform(-1, 1, int(d * R))
def band(x, lo, hi):
    f = np.fft.rfft(x); q = np.fft.rfftfreq(len(x), 1 / R)
    return np.fft.irfft(f * (1 / (1 + (lo / np.maximum(q, 1)) ** 4)) * (1 / (1 + (q / hi) ** 4)), len(x))
def env(d, a=.003, k=20): x = t(d); return np.minimum(1, x / a) * np.exp(-x * k)
def sweep(f0, f1, d, shape=1): x = t(d); f = f0 + (f1 - f0) * (x / d) ** shape; return np.sin(2 * np.pi * np.cumsum(f) / R)
def at(buf, x, s, g=1): i = int(s * R); n = min(len(x), len(buf) - i); buf[i:i + n] += x[:n] * g
jobs = []
def save(name, x, peak=.85, q=4, stereo=False):
    x = x / max(1e-9, np.abs(x).max()) * peak
    raw = (x * 32767).astype('<i2').tobytes()
    jobs.append((name, raw, q, stereo))
def write(j):
    name, raw, q, st = j
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(R), '-ac', '2' if st else '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', str(q), os.path.join(OUT, name + '.ogg')], input=raw, check=True)

def pluck(f, d, bright=.5, seed=0):
    """A struck string (Karplus-Strong), tuned with a fractional delay."""
    n = R / f; N = int(n); r = np.random.default_rng(seed); b = r.uniform(-1, 1, N); b = b * bright + np.convolve(b, np.ones(5) / 5, 'same') * (1 - bright)
    L = int(d * R); o = np.zeros(L + N + 2); o[:N] = b; damp = .5 ** (1 / max(1, f * d * .28)); fr = n - N
    # block-wise so that numpy does the work
    i = N
    o2 = np.concatenate([np.zeros(2), o])
    while i < L:
        k = min(N - 1, L - i); s = o2[i + 2 - N:i + 2 - N + k]; p = o2[i + 1 - N:i + 1 - N + k]
        o2[i + 2:i + 2 + k] = damp * ((1 - fr * .5 - .25) * s + (fr * .5 + .25) * p); i += k
    return o2[2:L + 2]

# materials: stone wood grass sand cloth glass
mat = [(500, 3800, 34, 180), (180, 1300, 30, 130), (900, 6000, 26, 0), (1500, 8000, 22, 0), (120, 900, 34, 70), (2500, 9000, 26, 2300)]
for i, (lo, hi, k, tone) in enumerate(mat):
    def hit(d, kk, tg):
        x = band(noise(d), lo, hi) * env(d, .002, kk)
        x = x / np.abs(x).max()
        if tone: x += tg * sweep(tone * 1.4, tone, d, .4) * env(d, .001, kk * 1.2)
        return x
    d = np.zeros(int(.34 * R)); at(d, hit(.3, k * .7, .8), 0); at(d, hit(.2, k, .3), .045, .6); at(d, hit(.15, k, .2), .09, .4)
    if i == 5:
        for f in (2100, 2900, 3700, 4600): at(d, np.sin(2 * np.pi * f * t(.3)) * env(.3, .001, 16), rng.uniform(0, .06), .3)
    save('dig%d' % i, d); save('hit%d' % i, hit(.12, k * 1.5, .5)); save('step%d' % i, hit(.16, k * 1.3, .25) * .8)

save('pop', sweep(420, 980, .09) * env(.09, .004, 30)); save('click', band(noise(.05), 1500, 6000) * env(.05, .001, 90) + .5 * sweep(1300, 900, .05) * env(.05, .001, 80))
save('hurt', (sweep(330, 170, .22) + .5 * np.sign(sweep(165, 85, .22))) * env(.22, .004, 13) + .3 * band(noise(.22), 200, 1500) * env(.22, .002, 25))
save('thud', sweep(150, 55, .2) * env(.2, .002, 18) + .5 * band(noise(.2), 100, 900) * env(.2, .002, 30))
x = np.zeros(int(.8 * R))
for i in range(3): at(x, band(noise(.16), 500, 3500) * env(.16, .01, 22), i * .2 + rng.uniform(0, .03))
save('eat', x)
save('splash', band(noise(.6), 400, 5000) * env(.6, .03, 8) + .3 * sweep(700, 250, .6) * env(.6, .02, 14))
save('fizz', band(noise(.7), 3000, 11000) * env(.7, .02, 6)); save('fuse', band(noise(3), 2500, 9000) * (.5 + .5 * band(noise(3), 1, 20) / .1).clip(0, 1) * np.minimum(1, t(3) * 6), .5)
b = band(noise(1.8), 20, 420) * env(1.8, .003, 3.2); save('boom', b / np.abs(b).max() + .8 * sweep(95, 28, 1.8, .4) * env(1.8, .003, 4) + .2 * band(noise(1.8), 400, 3000) * env(1.8, .002, 9), .95)
b = np.zeros(int(4 * R))
for s, g in ((0, 1), (.25, .7), (.7, .8), (1.3, .5)): at(b, band(noise(2.6), 25, 260) * env(2.6, .05, 1.6), s, g)
save('thunder', b, .95)
save('snap', band(noise(.18), 900, 5000) * env(.18, .001, 30) + .6 * sweep(900, 300, .18) * env(.18, .001, 28)); save('snip', np.concatenate([band(noise(.08), 3000, 10000) * env(.08, .002, 50)] * 2))
save('bow', pluck(140, .4, .8, 3) * env(.4, .001, 9) + .4 * band(noise(.4), 800, 4000) * env(.4, .03, 12))
def creak(f0, f1, d): x = np.sign(np.sin(2 * np.pi * np.cumsum(np.linspace(f0, f1, int(d * R))) / R)); return band(np.diff(x, prepend=0), 300, 3000) * np.hanning(int(d * R))
save('door', np.concatenate([creak(38, 70, .22) * .7, (band(noise(.14), 120, 1200) * env(.14, .002, 26)) * 1.0])); save('chest', np.concatenate([creak(30, 48, .25), band(noise(.12), 150, 1500) * env(.12, .002, 30)]))
x = np.zeros(int(.3 * R))
for s in (0, .11): at(x, band(noise(.09), 250, 1400) * env(.09, .001, 60), s)
save('hoof', x)
# animals: a buzzing voice through moving formants
def voice(f, d, form, vib=0, vr=6, br=.1, a=.04):
    x = t(d); f = np.interp(x / d, np.linspace(0, 1, len(f)), f) * (1 + vib * np.sin(2 * np.pi * vr * x)); ph = np.cumsum(f) / R; s = 2 * (ph % 1) - 1 + br * noise(d)
    o = sum(band(s, c * .8, c * 1.25) * g for c, g in form); return o * np.minimum(1, x / a) * np.minimum(1, (d - x) / (d * .35))
save('sheep', voice([240, 270, 250, 210], .75, [(600, 1), (1400, .8), (2600, .3)], .07, 11)); save('goat', voice([340, 400, 360, 300], .62, [(800, 1), (1900, .8), (3000, .3)], .09, 14))
save('horse', voice([520, 900, 760, 480, 260], 1.15, [(900, 1), (2000, .8), (3200, .4)], .08, 15, .35)); save('dog', np.concatenate([voice([300, 420, 220], .15, [(700, 1), (1500, .6)], 0, 6, .4, .01), np.zeros(int(.1 * R)), voice([290, 400, 210], .14, [(700, 1), (1500, .6)], 0, 6, .4, .01)]))
save('wolf', voice([260, 430, 470, 460, 330], 1.9, [(500, 1), (1000, .4)], .012, 5, .06, .2)); x = np.zeros(int(.95 * R))
for i in range(5): at(x, voice([900, 1500, 1000], .09, [(1600, 1), (2900, .7)], 0, 6, .3, .008), i * .13 + (i > 1) * .08, .6 + i * .1)
save('kew', x)
x = np.zeros(int(.55 * R))
for s in np.arange(0, .45, .045): at(x, band(noise(.03), 2500, 9000) * env(.03, .001, 120), s)
save('scorpion', x)
save('shade', (band(noise(1.6), 300, 1300) * .8 + sweep(220, 130, 1.6) * .1 + sweep(233, 137, 1.6) * .1) * np.hanning(int(1.6 * R))); save('div', voice([70, 95, 80, 52], 1.5, [(180, 1), (420, .8), (900, .4)], .05, 23, .5, .08), .95)
x = np.zeros(int(2.6 * R))
for i, f in enumerate((294, 370, 440, 587, 740)): at(x, pluck(f, 1.6, .5, i) + pluck(f * 1.003, 1.6, .5, i + 9), i * .13)
save('win', x)
# loops: rain, birds of the day, crickets of the night, cave
def loop(x, f=.5): n = int(f * R); a = np.linspace(0, 1, n); y = x[:-n].copy(); y[:n] = y[:n] * a + x[-n:] * (1 - a); return y
save('rain', loop(band(noise(6.5), 900, 9000) * (1 + .15 * band(noise(6.5), .2, 3) / .02).clip(.6, 1.4)), .6)
x = band(noise(20.5), 150, 700) * .05 * (1 + np.sin(t(20.5) * .6))
for k in range(17):
    s = rng.uniform(0, 18.5); f = rng.uniform(2300, 4200); g = rng.uniform(.04, .16); kind = k % 3
    for i in range(rng.integers(2, 7)): at(x, (sweep(f, f * 1.25, .07) if kind == 0 else sweep(f * 1.2, f * .85, .1) if kind == 1 else np.sin(2 * np.pi * f * t(.12) + 3 * np.sin(2 * np.pi * 32 * t(.12)))) * np.hanning(int((.07 if kind == 0 else .1 if kind == 1 else .12) * R))[:int((.07 if kind == 0 else .1 if kind == 1 else .12) * R)], s + i * (.1 + .05 * kind), g)
save('birds', loop(x), .6)
x = band(noise(12.5), 120, 500) * .03
for c, f, p in ((0, 4300, .62), (.3, 4700, .83), (.1, 3900, 1.1)):
    for s in np.arange(c, 12, p):
        for i in range(3): at(x, np.sin(2 * np.pi * f * t(.03)) * np.hanning(int(.03 * R)), s + i * .045, .1)
save('crickets', loop(x), .5)
x = band(noise(16.5), 40, 220) * .5 * (1 + .6 * np.sin(t(16.5) * .7))
for s in (2, 5.3, 9.1, 13): at(x, sweep(1900, 1100, .12) * env(.12, .001, 32), s, .16); at(x, sweep(1900, 1100, .12) * env(.12, .001, 32), s + .22, .05)
save('cave', loop(x), .6)

# music: new, slow pieces for santur over a soft drone; phrases are drawn by chance from a mode with a neutral second
def reverb(x, d=2.6, seed=1):
    r = np.random.default_rng(seed); n = int(d * R); L = len(x); N = 1 << int(np.ceil(np.log2(L + n))); out = []
    for c in range(2): h = r.normal(0, 1, n) * np.exp(-t(d) * 2.6); h = band(h, 200, 4200); h /= np.sqrt((h ** 2).sum()); out.append(np.fft.irfft(np.fft.rfft(x, N) * np.fft.rfft(h, N), N)[:L])
    return np.stack([x * .8 + out[0] * .5, x * .8 + out[1] * .5], 1)
def piece(seed, root, beat, bars, mode):
    r = np.random.default_rng(seed); D = bars * 4 * beat + 5; x = np.zeros(int(D * R)); f = lambda k: root * 2 ** (mode[k % 7] / 1200 + k // 7)
    for b in range(bars): # drone and a low answer
        s = b * 4 * beat; g = min(1, b / 3 + .3) * min(1, (bars - b) / 3)
        d = t(4 * beat + 1.5); a = np.hanning(len(d))
        at(x, a * (np.sin(2 * np.pi * root / 2 * d) + .5 * np.sin(2 * np.pi * root * .75 * d) + .22 * np.sin(2 * np.pi * root * 1.002 * d)), s, .13 * g)
        if b % 2 == 0: at(x, pluck(f(0) / 2, 3.5, .25, b), s, .5 * g)
        if b % 4 == 3: at(x, pluck(f(4) / 2, 3, .25, b), s + 2 * beat, .4 * g)
    motif = [(int(r.integers(-2, 3)), float(r.choice([.5, .5, 1, 1.5]))) for _ in range(6)]; pos = 7; s = 4 * beat
    while s < (bars - 2) * 4 * beat:
        m = motif if r.random() < .6 else [(int(r.integers(-2, 3)), float(r.choice([.5, 1, 1.5]))) for _ in range(5)]
        for st, ln in m:
            pos = int(np.clip(pos + st, 3, 15)); ff = f(pos); v = r.uniform(.45, .8)
            at(x, pluck(ff, 2.6, .55, int(r.integers(1e6))) + .8 * pluck(ff * 1.0025, 2.6, .5, int(r.integers(1e6))), s + r.uniform(0, .015), v * .55)
            if ln >= 1.5: # tremolo on long notes, as on a real santur
                for q in range(1, 7): at(x, pluck(ff, 1.4, .4, int(r.integers(1e6))), s + q * .11, v * .16 * (1 - q / 9))
            s += ln * beat
        pos = int(np.clip(round((pos + 7) / 2), 5, 10)); at(x, pluck(f(7 if r.random() < .5 else 4), 3.4, .4, 5), s, .5); s += float(r.choice([2, 3, 4])) * beat
    return reverb(x, seed=seed)
save('music1', piece(11, 147, .62, 22, [0, 150, 300, 500, 700, 800, 1000]), .6, 3, True)
save('music2', piece(23, 165, .7, 20, [0, 200, 350, 500, 700, 900, 1050]), .6, 3, True)
save('music3', piece(42, 131, .78, 18, [0, 200, 300, 500, 700, 850, 1000]), .55, 3, True)
os.makedirs(OUT, exist_ok=True)
with ThreadPoolExecutor(4) as p: list(p.map(write, jobs))
print(len(jobs), 'sounds')
