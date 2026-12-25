# La version PUBLIÉE, installée par-dessus la précédente : mise à jour, réglage, ouverture, mise à jour non reproposée
import subprocess, sys, time, os
sys.argv = [sys.argv[0], sys.argv[1], 'rien']; exec(open(os.path.dirname(os.path.abspath(__file__)) + '/flottant.py').read().split('\nSUITE = ')[0])
def installee(): return sh(f'dumpsys package {P} | grep -E "versionName|versionCode"').split()
dire('avant :', installee(), sh(f'grep -h minimize_on_exit /data/data/{P}/shared_prefs/*.xml').strip())
r = run('adb', 'install', '-r', 'nouvelle.apk', t=300).decode(); dire(r.strip()); ok('Success' in r, 'installée par-dessus la version précédente'); v = installee(); dire('après :', v); ok('0.29.3-ms8594' in ' '.join(v), 'c’est bien la version publiée')
preparer()
sh(f"am start -a android.intent.action.VIEW -d 'https://www.youtube.com/watch?v=dQw4w9WgXcQ' {P}"); time.sleep(12)
if tap('Afficher les infos', 1): tap('TOUJOURS', 2)
time.sleep(10); photo('vraie_video'); dire(txt()[:25]); dire(lecteur())
if lecteur()[0] == 'PLAYING': reduire(); time.sleep(3); photo('vraie_reduite'); ok(carte(), 'petite fenêtre'); accueil(5); photo('vraie_dehors'); ok(epingle(), 'fenêtre d’Android')
sh(f'am force-stop {P}'); appli(12); dialogues(); photo('accueil_apres'); tap('Ouvrir le menu', 2); tap('Paramètres', 3); tap('Personnaliser', 3); photo('personnaliser_publiee'); N = nodes(); ok(cherche('Petite vidéo flottante', N), 'le réglage « Petite vidéo flottante » est là')
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
