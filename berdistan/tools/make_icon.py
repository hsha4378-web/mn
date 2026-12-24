"""Draws the launcher icon from the game's own pictures: python3 tools/make_icon.py <folder with grass_top, kilim, dirt .png>"""
import sys, os
import numpy as np
from PIL import Image, ImageDraw
T = sys.argv[1]; R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'android', 'src', 'main', 'res', 'mipmap-xxxhdpi'); N = 432
tex = {n: np.asarray(Image.open(f'{T}/{n}.png').convert('RGB')).astype(float) for n in ('grass_top', 'kilim')}
tex['grass_top'] = tex['grass_top'] * np.array([.50, .74, .30]) * 1.15
y = np.linspace(0, 1, N)[:, None, None]; a = np.array([38, 34, 82.]); b = np.array([232, 122, 64.]); c = np.array([255, 208, 120.])
back = np.where(y < .55, a + (b - a) * (y / .55), b + (c - b) * ((y - .55) / .45)) * np.ones((N, N, 1)); im = Image.fromarray(back.astype('uint8')); d = ImageDraw.Draw(im)
d.ellipse((250, 120, 330, 200), fill=(255, 226, 150))
for x in range(0, N, 12): # stepped mountains
    h = int((150 + 92 * max(0, 1 - abs(x - 150) / 150) + 60 * max(0, 1 - abs(x - 340) / 120)) // 12 * 12); d.rectangle((x, N - h, x + 11, N), fill=(70, 58, 96)); 
    if h > 190: d.rectangle((x, N - h, x + 11, N - h + 24), fill=(238, 240, 248))
im.save(f'{R}/icon_back.png')
f = np.zeros((N, N, 4)); C = N / 2; S = 92
for py in range(N):
    for px in range(N):
        u, v = (px - C) / S, (py - C + 4) / S  # the three faces of a cube seen from a corner
        for name, m, shade in (('grass_top', ((.866, -.5), (-.866, -.5), (0, -1)), 1.08), ('kilim', ((-.866, -.5), (0, 1), (0, 0)), .98), ('kilim', ((.866, -.5), (0, 1), (0, 0)), .72)):
            (ax, ay), (bx, by), (ox, oy) = m
            if name == 'grass_top': ax, ay, bx, by, ox, oy = .866, .5, -.866, .5, 0, -1
            else: ox, oy = 0, 0
            det = ax * by - bx * ay; p, q = ((u - ox) * by - bx * (v - oy)) / det, (ax * (v - oy) - (u - ox) * ay) / det
            if 0 <= p < 1 and 0 <= q < 1: f[py, px, :3] = np.clip(tex[name][int(q * 32), int(p * 32)] * shade, 0, 255); f[py, px, 3] = 255; break
front = Image.fromarray(f.astype('uint8'), 'RGBA'); front.save(f'{R}/icon_front.png')
im.paste(front, (0, 0), front); im.crop((60, 60, N - 60, N - 60)).resize((192, 192), Image.LANCZOS).save(f'{R}/icon.png')
