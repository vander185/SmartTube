# KMS TV : fabrique l icone, les logos et la banniere de la tele a partir du logo rond
# Utilisation : python3 outils/logo_kms.py outils/logo_kms_source.jpg smarttubetv/src/stshield/res
import sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter
SRC = sys.argv[1]; OUT = sys.argv[2]
src = Image.open(SRC).convert('RGB')
cx = cy = 1023.5; r = 813
# badge rond découpé, bord lissé (masque dessiné 4x plus grand puis réduit)
S = 4; W = src.width
m = Image.new('L', (W*S, W*S), 0)
ImageDraw.Draw(m).ellipse(((cx-r)*S, (cy-r)*S, (cx+r)*S, (cy+r)*S), fill=255)
m = m.resize((W, W), Image.LANCZOS)
badge = src.convert('RGBA'); badge.putalpha(m)
badge = badge.crop((int(cx-r)-2, int(cy-r)-2, int(cx+r)+3, int(cy+r)+3))
def fit(size, pad):
    b = badge.copy(); n = size - 2*pad
    b = b.resize((n, n), Image.LANCZOS)
    c = Image.new('RGBA', (size, size), (0,0,0,0)); c.alpha_composite(b, (pad, pad)); return c
import os
d = OUT + '/mipmap-nodpi/'; os.makedirs(d, exist_ok=True); os.makedirs(OUT + '/mipmap-nodpi-v30/', exist_ok=True)
fit(320, 8).save(d + 'app_icon.png'); fit(320, 8).save(OUT + '/mipmap-nodpi-v30/app_icon.png')
for n in ('app_logo', 'app_logo_semi_grey', 'app_logo_semi_red'): fit(180, 6).save(d + n + '.png')
# bannière 640x360 (écran d'accueil de la télé), même style que l'ancienne
B = Image.new('RGBA', (640, 360))
g = ImageDraw.Draw(B)
for y in range(360):
    v = int(26 - 20*y/359); g.line([(0, y), (640, y)], fill=(v, v, v, 255))
lg = badge.resize((250, 250), Image.LANCZOS)
sh = Image.new('RGBA', (640, 360), (0,0,0,0)); sh.alpha_composite(Image.new('RGBA', lg.size, (0,0,0,170)), (38, 61))
shm = Image.new('L', (640, 360), 0); shm.paste(lg.split()[3], (38, 61)); sh.putalpha(shm.point(lambda a: a*0.6)); sh = sh.filter(ImageFilter.GaussianBlur(8))
B.alpha_composite(sh); B.alpha_composite(lg, (30, 55))
f = ImageFont.truetype('/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf', 84)
ft = ImageFont.truetype('/usr/share/fonts/opentype/inter/Inter-Bold.otf', 50)
g = ImageDraw.Draw(B)
x0 = 300; g.text((x0, 180), 'KMS', font=f, fill='white', anchor='lm')
tw = g.textlength('KMS', font=f)
px = x0 + tw + 18; pw = g.textlength('TV', font=ft) + 30
g.rounded_rectangle((px, 150, px + pw, 210), radius=12, fill=(229, 45, 39))
g.text((px + pw/2, 181), 'TV', font=ft, fill='white', anchor='mm')
B.convert('RGB').save(d + 'app_banner.png')
print('ok', x0 + tw, px + pw)
