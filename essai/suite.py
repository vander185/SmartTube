r=ids('kms_reel_thumb'); print('reels',len(r))
if r:
    a,b,c,d=box(r[0]); sh(f'input tap {(a+c)//2} {(b+d)//2}'); 
    for i in range(6): time.sleep(2); print('t',(i+1)*2,st())
    shot('reel1'); sh('input tap 540 700'); time.sleep(2); print('touche en haut',st()); shot('touche'); sh('input tap 540 700'); time.sleep(2); print('retouche',st())
    sh('input swipe 540 1700 540 700 250'); time.sleep(1); shot('glisse'); time.sleep(5); print('apres glisse',st())
    for i in range(30):
        time.sleep(3); print('suite',i*3,st())
        if i%5==0: shot('suite%d'%i)
    sh('input keyevent 4'); time.sleep(3); shot('retour'); print(st())
    r=ids('kms_reel_thumb')
    if r: a,b,c,d=box(r[0]); sh(f'input tap {(a+c)//2} {(b+d)//2}'); [ (time.sleep(2),print('rouvert',st())) for _ in range(5)]; shot('rouvert')
else: print(txt())
