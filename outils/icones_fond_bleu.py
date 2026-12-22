# Icône adaptative KMS : logo (PNG transparent) posé sur un fond bleu nuit PLEIN.
# Android peint du noir derrière une icône adaptative transparente : le fond doit donc toujours être opaque.
# usage : icones_fond_bleu.py logo.png dossier_res hauteur_logo_en_dp
import sys
import numpy as np
from PIL import Image
src=Image.open(sys.argv[1]).convert('RGBA'); RES=sys.argv[2]; dp=float(sys.argv[3])
src=src.crop(src.split()[3].getbbox())
for dens,k in {'mdpi':1,'hdpi':1.5,'xhdpi':2,'xxhdpi':3,'xxxhdpi':4}.items():
    f=round(108*k); y,x=np.mgrid[0:f,0:f]/f
    d=np.clip(np.hypot(x-.5,y-.45)/.62,0,1)[...,None]
    bg=np.array((36,74,140))*(1-d)+np.array((8,20,52))*d
    Image.fromarray(bg.round().astype('uint8')).save(f'{RES}/mipmap-{dens}/ic_launcher_background.png')
    s=dp*k/max(src.size); l=src.resize((round(src.width*s),round(src.height*s)),Image.LANCZOS)
    c=Image.new('RGBA',(f,f),(0,0,0,0)); c.alpha_composite(l,((f-l.width)//2,(f-l.height)//2)); c.save(f'{RES}/mipmap-{dens}/ic_launcher_foreground.png')
