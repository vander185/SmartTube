
def ouvre(k=0,sec=10):
    r=ids('kms_reel_thumb'); print('reels visibles',len(r))
    if len(r)<=k: print(txt()[:40]); return False
    a,b,c,d=box(r[k]); sh(f'input tap {(a+c)//2} {(b+d)//2}')
    for i in range(sec//2): time.sleep(2); print('  ouvert +%ds'%((i+1)*2),st())
    return True
print('== WIFI')
if ouvre():
    shot('reel1'); sh('input tap 300 500'); time.sleep(2); print('touche hors du bouton ->',st()); shot('touche_hors')
    time.sleep(4); sh('input tap 300 500'); time.sleep(1.5); b=ids('playPauseButton'); print('bouton',b and box(b[0]))
    x,y=(540,1200)
    if b: q=box(b[0]); x,y=(q[0]+q[2])//2,(q[1]+q[3])//2
    sh(f'input tap {x} {y}'); time.sleep(2); print('touche bouton ->',st()); shot('touche_bouton')
    sh(f'input tap {x} {y+110}'); time.sleep(2); print('touche juste sous le bouton ->',st())
    time.sleep(4); sh('input swipe 540 1700 540 700 250'); shot('glisse_haut',.3)
    for i in range(4): time.sleep(2); print('  apres glisse haut',st())
    shot('reel_suivant'); sh('input swipe 540 1700 540 1500 250'); time.sleep(2); print('petit glisse ->',st())
    sh('input swipe 540 700 540 1700 250'); time.sleep(6); print('glisse bas ->',st()); shot('reel_precedent')
    for i in range(24):
        time.sleep(3); print('  suite',i*3,st())
        if i%8==0: shot('suite%d'%i)
    sh('input keyevent 4'); time.sleep(3); shot('retour'); print('retour',st())
    print('== REOUVERT'); ouvre(0,8); sh('input keyevent 4'); time.sleep(3)
print('== RESEAU MOBILE'); sh('cmd netpolicy set metered-network AndroidWifi true'); print(sh('cmd netpolicy list wifi-networks')[:300]); time.sleep(3)
sh(f'am force-stop {P}'); main(); time.sleep(12); tap('NON'); time.sleep(28)
if ouvre(1,14): shot('mobile')

sh('cmd netpolicy set metered-network AndroidWifi false'); sh('input keyevent 4'); time.sleep(3)
print('== VIDEO LONGUE'); sh(f'am start -a android.intent.action.VIEW -d https://www.youtube.com/watch?v=aqz-KE-bpKQ {P}'); time.sleep(6); tap('Afficher les infos',1) and tap('TOUJOURS',4)
for i in range(16):
    time.sleep(5); print('  video +%ds'%(i*5+5),st())
    if i in (3,13): shot('video')
sh('input tap 300 400'); time.sleep(1); shot('commandes'); sh('input keyevent 3'); time.sleep(8); print('arriere-plan',st()); time.sleep(6); print('arriere-plan +6',st()); main(); time.sleep(6); print('retour',st()); shot('retour_video')
