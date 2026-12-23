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
mode('ok','1'); print('== 1. REEL, YouTube coupe a 1 Mo')
if ouvre(0,6):
    shot('reel'); sh('input tap 300 500'); time.sleep(1.2); shot('touche_ailleurs'); print('touche ailleurs (doit continuer) ->',st())
    time.sleep(5); sh('input tap 300 500'); time.sleep(.8); sh('input tap 540 1210'); time.sleep(1.5); print('touche bouton (doit etre en pause) ->',st()); shot('pause'); c=centre('playPauseButton'); b=ids('playPauseButton'); print('bouton',b and box(b[0]))
    if b:
        q=box(b[0]); sh(f'input tap {(q[0]+q[2])//2} {q[3]+40}'); time.sleep(1.5); print('touche juste sous le bouton (doit relire) ->',st())
    time.sleep(1); sh('input swipe 540 1700 540 700 200'); time.sleep(.2); shot('glisse')
    for i in range(3): time.sleep(2); print('  apres glisse haut (titre suivant) ->',st())
    shot('suivant'); sh('input swipe 540 1700 540 1520 250'); time.sleep(1.5); print('petit glisse (meme) ->',st())
    sh('input swipe 540 700 540 1700 200'); time.sleep(4); print('glisse bas (precedent) ->',st()); shot('precedent')
    for i in range(20): time.sleep(3); print('  enchainement +%ds'%(i*3+3),st())
    shot('enchaine'); quitte(); print('retour ->',st()); shot('retour')
    print('== 2. rouvert : repart de zero ?'); ouvre(0,4); quitte()
print('== 3. 4G'); sh('cmd netpolicy set metered-network AndroidWifi true'); time.sleep(2); sh(f'am force-stop {P}'); main(); time.sleep(12); tap('NON'); time.sleep(25)
if ouvre(1,8): shot('4g')
quitte(); sh('cmd netpolicy set metered-network AndroidWifi false')
print('== 4. VIDEO + arriere-plan'); sh(f'am start -a android.intent.action.VIEW -d https://www.youtube.com/watch?v=aqz-KE-bpKQ {P}'); time.sleep(5); tap('Afficher les infos',1) and tap('TOUJOURS',3); time.sleep(3); print(st()); shot('video')
sh('input keyevent 3'); time.sleep(4); print('arriere-plan',st()); time.sleep(4); print('arriere-plan +4',st()); main(); time.sleep(4); print('retour',st()); shot('retour_video')
sh('input tap 300 500'); time.sleep(.8); q=ids('qualityTextView'); print('qualite',q and q[0].get('text'))
if q: x=box(q[0]); sh(f'input tap {(x[0]+x[2])//2} {(x[1]+x[3])//2}'); time.sleep(1); shot('menu_qualite'); (print(txt()[:12]), tap('360p',4) or tap('MPEG-4 360p',4)); shot('360p'); print('apres 360p',st())
quitte(); quitte()
mode('non','0'); print('== 5. HLS en panne -> retour au fichier classique'); sh(f'am force-stop {P}'); main(); time.sleep(12); tap('NON'); time.sleep(22)
if ouvre(0,12): shot('classique')
quitte(); mode('non','1'); print('== 6. ancien fonctionnement : HLS absent + coupure'); 
if ouvre(1,20): shot('coupe')
