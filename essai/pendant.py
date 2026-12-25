# Pendant la mise à jour du fil : ouvrir une vidéo, faire défiler, bouton « Nouvelles vidéos » : python3 essai/pendant.py <dossier>
import os, sys
exec(open(os.path.dirname(os.path.abspath(__file__)) + '/accueil.py').read().split("\ndire('===== 1.")[0])
def vieillir(c):
    c.execute('update feed_last_updated set last_updated = ?', (int(time.time() * 1000) - 7200000,)); return c.execute('delete from feed where stream_id in (select f.stream_id from feed f join streams s on s.uid = f.stream_id order by s.upload_date desc limit 40)').rowcount
def lent(oui):
    """réseau ralenti : chaque aller prend plus d'une seconde"""
    r = sh('tc qdisc add dev wlan0 root netem delay 1300ms 2>&1' if oui else 'tc qdisc del dev wlan0 root 2>&1'); r += sh('tc qdisc show dev wlan0 2>&1'); dire('réseau', 'lent' if oui else 'normal', r.strip()[:160])
def relancer():
    sh(f'am force-stop {P}'); time.sleep(1); dire('vidéos retirées :', base(vieillir)); lent(True); appli(.1); t0 = time.time()
    while time.time() - t0 < 30:
        e = etat()
        if e['ligne'] and e['liste']: break
        time.sleep(.4)
    dire('mise à jour commencée après', round(time.time() - t0, 1), 's', e); return e
dire('===== préparation'); appli(.1); time.sleep(5); attendre_fin(120); time.sleep(12); photo('pret'); dire(etat())

dire('===== A. ouvrir une vidéo pendant la mise à jour'); e = relancer(); time.sleep(1.5); photo('avant'); e = etat(); sh(f'input tap {W//2} {round(H*.76)}'); t0 = time.time(); u = None
while time.time() - t0 < 30 and lecteur()[0] != 'PLAYING': u = etat()['ligne']; time.sleep(.7)
photo('ouverte'); ok(e['ligne'], 'la mise à jour tournait quand on a touché la vidéo'); ok('detail_title_root_layout' in sh(f'dumpsys activity {P}/org.schabi.newpipe.MainActivity'), f'la page de la vidéo s’ouvre pendant la mise à jour (encore en cours : {u}, lecture sur réseau très lent : {lecteur()[0]})')
lent(False); attendre_fin(120); time.sleep(8); ok(lecteur()[0] == 'PLAYING', 'la vidéo joue toujours quand la mise à jour finit'); photo('apres_maj'); retour(1); time.sleep(3); photo('reduite'); fermer(); time.sleep(2); photo('fermee'); e = etat(); ok(e['liste'], f'la liste est là après la vidéo : {e}')

dire('===== B. faire défiler pendant la mise à jour'); e = relancer()
for _ in range(3): sh(f'input swipe {W//2} {round(H*.75)} {W//2} {round(H*.35)} 450'); time.sleep(.8)
time.sleep(1); e = etat(); photo('defile'); ok(e['ligne'], 'la mise à jour tourne encore après le défilement'); lent(False); ok(attendre_fin(150), 'mise à jour finie'); time.sleep(6); photo('defile_fini'); p2 = premier(); e = etat(); dire(e, p2[:3])
ok(e['bouton'], 'le bouton « Nouvelles vidéos » est là'); time.sleep(12); e = etat(); ok(e['bouton'], 'et il reste tant qu’on ne l’a pas touché'); photo('bouton_reste')
if e['bouton']:
    N = nodes(); z = noeud('new_items_loaded_button', N); dire(texte(z), box(z)); ok(nz(texte(z)) == 'nouvelles vidéos', 'bon texte'); tape(box(z), 4); photo('nouvelles'); p3 = premier(); e = etat(); dire(p3[:3], e); ok(p3[:1] != p2[:1], 'le bouton ramène en haut, sur les nouvelles vidéos'); ok(not e['bouton'], 'puis il disparaît')
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
