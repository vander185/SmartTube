# KMS : petite icône des notifications (blanche sur transparent) : anneau du badge, 3 étoiles, « KMS »
import math, sys
from PIL import Image, ImageDraw, ImageFont
RES = sys.argv[1]; FONT = sys.argv[2]
def star(d, cx, cy, r):
    pts = []
    for i in range(10):
        a = -math.pi/2 + i*math.pi/5; rr = r if i % 2 == 0 else r*0.45
        pts.append((cx + rr*math.cos(a), cy + rr*math.sin(a)))
    d.polygon(pts, fill=255)
B = 960
m = Image.new('L', (B, B), 0); d = ImageDraw.Draw(m)
d.ellipse((20, 20, B-20, B-20), fill=255); d.ellipse((100, 100, B-100, B-100), fill=0)
for i, a in enumerate((-125, -90, -55)):
    t = math.radians(a); star(d, B/2 + 300*math.cos(t), B/2 + 300*math.sin(t), 70 if i == 1 else 55)
f = ImageFont.truetype(FONT, 300)
w = d.textlength('KMS', font=f)
d.text(((B-w)/2, B/2 - 120), 'KMS', font=f, fill=255)
for dens, n in {'mdpi': 24, 'hdpi': 36, 'xhdpi': 48, 'xxhdpi': 72, 'xxxhdpi': 96}.items():
    a = m.resize((n, n), Image.LANCZOS)
    im = Image.new('RGBA', (n, n), (255, 255, 255, 0)); im.putalpha(a)
    for name in ('ic_newpipe_triangle_white', 'ic_newpipe_update'):
        im.save(f'{RES}/drawable-{dens}/{name}.png')
print('ok')
