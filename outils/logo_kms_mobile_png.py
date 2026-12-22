# KMS (téléphone/tablette) : icônes de l'appli à partir d'un logo rond sur fond transparent (PNG)
import sys
from PIL import Image
src = Image.open(sys.argv[1]).convert('RGBA'); RES = sys.argv[2]
box = src.split()[3].getbbox(); logo = src.crop(box)
side = max(logo.size); badge = Image.new('RGBA', (side, side), (0, 0, 0, 0))
badge.alpha_composite(logo, ((side - logo.width) // 2, (side - logo.height) // 2))
for dens, k in {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}.items():
    d = f'{RES}/mipmap-{dens}/'
    n = round(48 * k); pad = max(1, round(n * 0.02))
    c = Image.new('RGBA', (n, n), (0, 0, 0, 0)); c.alpha_composite(badge.resize((n - 2 * pad, n - 2 * pad), Image.LANCZOS), (pad, pad)); c.save(d + 'ic_launcher.png')
    f = round(108 * k); b = round(72 * k)   # logo de 72 dp au centre des 108 dp (zone visible ~72 dp)
    c = Image.new('RGBA', (f, f), (0, 0, 0, 0)); o = (f - b) // 2
    c.alpha_composite(badge.resize((b, b), Image.LANCZOS), (o, o)); c.save(d + 'ic_launcher_foreground.png')
badge.resize((384, 384), Image.LANCZOS).save(RES + '/drawable-nodpi/splash_foreground.png')
print('ok')
