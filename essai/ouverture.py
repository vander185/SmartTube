# L'ouverture de l'appli, filmée : pas de rouge, pas de blanc, téléphone en mode clair puis sombre : python3 essai/ouverture.py <dossier>
import sys, os
exec(open(os.path.dirname(os.path.abspath(__file__)) + '/nouveautes.py').read().split('\npreparer()\n')[0])
A = f'{P}/org.schabi.newpipe.MainActivity'
dire(sh('getprop ro.build.version.release').strip(), 'mode', sh('cmd uimode night').strip())
preparer(); appli(40); photo('prete')
import threading
for mode in ('no', 'yes'):
    sh(f'cmd uimode night {mode}'); time.sleep(4); dire('mode', sh('cmd uimode night').strip())
    for i in range(2):
        sh(f'am force-stop {P}; input keyevent 3'); time.sleep(3); f = f'/sdcard/o_{mode}_{i}.mp4'
        t = threading.Thread(target=lambda: sh(f'screenrecord --time-limit 9 --bit-rate 12000000 {f}')); t.start(); time.sleep(2)
        dire(mode, i, ' '.join(sh(f'am start -W -n {A}').split())[-120:]); t.join(); time.sleep(1); run('adb', 'pull', f, O + f'ouverture_{mode}_{i}.mp4'); sh(f'rm {f}'); photo(f'apres_{mode}_{i}')
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir')
