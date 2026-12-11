# KMS (téléphone/tablette) : icônes de l'appli à partir du logo rond
import sys
from PIL import Image, ImageDraw
src = Image.open(sys.argv[1]).convert('RGB'); RES = sys.argv[2]
cx = cy = 1023.5; r = 813; W = src.width; S = 4
m = Image.new('L', (W*S, W*S), 0)
ImageDraw.Draw(m).ellipse(((cx-r)*S, (cy-r)*S, (cx+r)*S, (cy+r)*S), fill=255)
badge = src.convert('RGBA'); badge.putalpha(m.resize((W, W), Image.LANCZOS))
badge = badge.crop((int(cx-r)-2, int(cy-r)-2, int(cx+r)+3, int(cy+r)+3))
for dens, k in {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}.items():
    d = f'{RES}/mipmap-{dens}/'
    n = round(48*k); pad = max(1, round(n*0.02))
    c = Image.new('RGBA', (n, n), (0,0,0,0)); c.alpha_composite(badge.resize((n-2*pad, n-2*pad), Image.LANCZOS), (pad, pad)); c.save(d + 'ic_launcher.png')
    f = round(108*k); b = round(70*k)   # logo de 70 dp au centre des 108 dp (zone visible ~72 dp)
    c = Image.new('RGBA', (f, f), (0,0,0,0)); o = (f-b)//2
    c.alpha_composite(badge.resize((b, b), Image.LANCZOS), (o, o)); c.save(d + 'ic_launcher_foreground.png')
print('ok')
# Logo du menu latéral et de l'écran de démarrage : drawable-nodpi/splash_foreground.png (badge rond 384 px)
badge.resize((384, 384), Image.LANCZOS).save(RES + '/drawable-nodpi/splash_foreground.png')
