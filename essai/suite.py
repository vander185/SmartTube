import urllib.request
def mode(h,c): urllib.request.urlopen(f'http://127.0.0.1:8123/mode/{h}/{c}').read(); print(f'-- serveur : HLS {h}, coupure 1 Mo {c}')
def pos(): return st()
def centre(i):
    b=ids(i); return ((box(b[0])[0]+box(b[0])[2])//2,(box(b[0])[1]+box(b[0])[3])//2) if b else None
def ouvre(k=0,sec=8):
    r=ids('kms_reel_thumb'); print('reels visibles',len(r))
    if len(r)<=k: print(txt()[:40]); return False
    a,b,c,d=box(r[k]); sh(f'input tap {(a+c)//2} {(b+d)//2}')
    for i in range(sec//2): time.sleep(2); print('  +%ds'%((i+1)*2),st())
    return True
def quitte(): sh('input keyevent 4'); time.sleep(3)
print('taille choisie: 360p attendu en E'); mode('ok','1'); print('== A. ouvrir')
ouvre(0,4); quitte(); print('retour',st()); shot('retour')
print('== B. rouvrir le meme'); ouvre(0,12); shot('rouvert'); quitte()
print('== C. ouvrir un autre'); ouvre(1,8); shot('autre'); quitte()
print('== D. encore le premier'); ouvre(0,4); shot('encore')
print('== E. qualite'); sh('input tap 300 500'); time.sleep(.9); sh('input tap 540 1240'); time.sleep(1.5); print('pause',st()); q=ids('qualityTextView'); print('qualite',q and q[0].get('text'))
if q:
    x=box(q[0]); sh(f'input tap {(x[0]+x[2])//2} {(x[1]+x[3])//2}'); time.sleep(1); print(txt()[:12]); tap('MPEG-4 360p',4) or tap('360p',4); shot('360p'); print('apres 360p',st())
sh('input tap 200 1500 & input tap 200 1500'); time.sleep(2); print('double toucher gauche',st())
quitte()
