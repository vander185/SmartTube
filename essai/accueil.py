# Accueil de KMS Tube : plus d'écran de chargement, vrais titres, langues préférées d'abord : python3 essai/accueil.py <dossier>
import sys, os, glob
exec(open(os.path.dirname(os.path.abspath(__file__)) + '/nouveautes.py').read().split('\npreparer()\n')[0])
D = f'/data/data/{P}'
CH = {'UCxFddzDyfOslMAfG900Bvgw': 'Laurent Mariotte', 'UC6joDErOGcFJC1vHNSfsYQg': '01net', 'UC6gp7J28ytBm_u9rxXICDAA': 'Choumicha Chafay', 'UCfiwzLy-8yKzIbsmZTzxDgw': 'Al Jazeera Arabic', 'UCBJycsmduvYEL83R_U4JriQ': 'Marques Brownlee', 'UCX6OQ3DkcsbYNE6H8uQQuVA': 'MrBeast', 'UCSJ4gkVC6NrvII8umztf0Ow': 'Lofi Girl', 'UCLA_DiR1FfKNvjuUpBHmylQ': 'NASA', 'UCCCPCZNChQdGa9EkATeye4g': 'FRANCE 24', 'UCQfwfsi5VrQ8yKZ-UWmAEFg': 'FRANCE 24 English', 'UC16niRr50-MSBwiO3YDb3RA': 'BBC News', 'UCupvZG-5ko_eiXAupbDfxWw': 'CNN', 'UCtI0Hodo5o5dUb67FeUjDeA': 'SpaceX', 'UChqUTb7kYRX8-EiaN3XFrSQ': 'Reuters', 'UCknLrEdhRCp1aegoMqRaCZg': 'DW News', 'UCsBjURrPoezykLs9EqgamOA': 'Fireship'}
def rend(c): u = sh(f'stat -c %u {D}').strip(); sh(f'chown {u}:{u} {c}; chmod 660 {c}; restorecon {c}')
def base(f, nom='newpipe.db'):
    """ouvre la base de l'appli arrêtée, la change ou la lit"""
    os.makedirs('/tmp/bd', exist_ok=True)
    for x in (nom, nom + '-wal', nom + '-shm'): os.path.exists('/tmp/bd/' + x) and os.remove('/tmp/bd/' + x); run('adb', 'pull', f'{D}/databases/{x}', '/tmp/bd/' + x)
    c = sqlite3.connect('/tmp/bd/' + nom); r = f(c); m = c.total_changes; c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    if m: run('adb', 'push', '/tmp/bd/' + nom, '/data/local/tmp/b.db'); sh(f'rm -f {D}/databases/{nom}-wal {D}/databases/{nom}-shm {D}/databases/{nom}-journal; cp /data/local/tmp/b.db {D}/databases/{nom}'); rend(f'{D}/databases/{nom}')
    return r
def vues():
    """les éléments de l'écran et s'ils sont visibles, sans attendre que rien ne bouge"""
    d = sh(f'dumpsys activity {P}/org.schabi.newpipe.MainActivity'); return re.findall(r'\{\w+ (\S+) \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+) #\w+ app:id/(\w+)', d)
def etat():
    v = vues(); f = lambda i: any(x[5] == i and x[0][0] == 'V' for x in v); return dict(ligne=f('loading_progress_bar'), liste=f('items_list'), gris=f('kms_skeleton'), vide=f('empty_state_view'), compteur=any(x[5] == 'loading_progress_text' for x in v), bouton=f('new_items_loaded_button'), titres=sum(x[5] == 'itemVideoTitleView' and x[0][0] == 'V' for x in v))
def suivre(s, nom, pas=0.6):
    """l'état de l'écran pendant s secondes, avec des photos"""
    t0 = time.time(); L = []; k = 0
    while time.time() - t0 < s:
        e = etat(); e['t'] = round(time.time() - t0, 1); L.append(e); dire('    ', e)
        if k % 3 == 0: photo(f'{nom}_{e["t"]}')
        k += 1; time.sleep(pas)
    return L
def attendre_fin(m=90):
    for _ in range(m):
        if not etat()['ligne']: return True
        time.sleep(1)
    return False
def titres(n=10, nom='liste'):
    S = []
    for k in range(n):
        N = nodes(); T = [texte(e) for e in N if e.get('resource-id', '').endswith('/itemVideoTitleView')]; U = [texte(e) for e in N if e.get('resource-id', '').endswith(('/itemUploaderView', '/itemAdditionalDetails'))]; S += [t for t in T if t and t not in S]
        if k < 4: photo(f'{nom}_{k}')
        sh(f'input swipe {W//2} {round(H*.75)} {W//2} {round(H*.3)} 500'); time.sleep(1.3)
    dire(f'TITRES {nom} :'); [print('     T|' + t) for t in S]; return S
def haut():
    for _ in range(12): sh(f'input swipe {W//2} {round(H*.35)} {W//2} {round(H*.85)} 120')
    time.sleep(1.5)
def premier():
    N = nodes(); return [(texte(e), box(e)) for e in N if e.get('resource-id', '').endswith('/itemVideoTitleView')]
def reglages(): return sh(f'cat {D}/shared_prefs/{P}_preferences.xml')

sh('settings put global hide_error_dialogs 1'); run('adb', 'shell', 'setprop persist.sys.locale fr-FR; stop; sleep 3; start'); time.sleep(30)
for _ in range(40):
    if sh('getprop sys.boot_completed').strip() == '1': break
    time.sleep(3)
time.sleep(12); sh('input keyevent 82'); sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS'); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 0; settings put secure immersive_mode_confirmations confirmed; svc power stayon true'); sh('cmd netpolicy set metered-network AndroidWifi false')
appli(20); dialogues(); i = photo('premier_lancement'); W, H = i.size; dire('réglages d’une installation neuve :', re.findall(r'kms_languages\w+', reglages())); ok('kms_languages_first' not in reglages(), 'installation neuve : pas de langue choisie d’office'); sh(f'am force-stop {P}')
r = run('adb', 'install', '-r', glob.glob('apk/*.apk')[0], t=300).decode(); dire('mise à jour :', r.strip(), sh(f'dumpsys package {P} | grep -E "firstInstallTime|lastUpdateTime"').split())
def remplir(c):
    now = int(time.time() * 1000); c.execute('delete from stream_history')
    for u, n in CH.items(): c.execute('insert or ignore into subscriptions (service_id, url, name, avatar_url, subscriber_count, description, notification_mode) values (0, ?, ?, ?, 0, ?, 0)', ('https://www.youtube.com/channel/' + u, n, '', ''))
    for i, (t, ch, s) in enumerate(HISTOIRE):
        x = c.execute("insert into streams (service_id, url, title, stream_type, duration, uploader) values (0, ?, ?, 'VIDEO_STREAM', ?, ?)", (f'https://www.youtube.com/watch?v=kmsVu{i:06d}', t, s, ch)); c.execute('insert into stream_history (stream_id, access_date, repeat_count) values (?, ?, 1)', (x.lastrowid, now - i * 3600000))
    return c.execute('select count(*) from subscriptions').fetchone()
def regler(**K):
    """des réglages oui/non écrits directement, appli arrêtée : les questions du premier lancement sont déjà répondues"""
    x = reglages()
    for k, v in K.items(): x = re.sub(rf'\s*<boolean name="{k}"[^>]*/>', '', x).replace('</map>', f'    <boolean name="{k}" value="{v}" />\n</map>')
    open('/tmp/prefs.xml', 'w').write(x); f = f'{D}/shared_prefs/{P}_preferences.xml'; run('adb', 'push', '/tmp/prefs.xml', '/data/local/tmp/p.xml'); sh(f'cp /data/local/tmp/p.xml {f}'); rend(f)
sh(f'am force-stop {P}'); regler(update_check_consent_key='true', update_app_key='false', kms_downloads_widget_offered='true')
dire('abonnements :', base(remplir)); sh('logcat -c')

dire('===== 1. tout premier chargement'); appli(.1); L = suivre(14, 'tout_premier'); ok(any(e['gris'] for e in L), 'place des vidéos en gris au tout premier chargement'); ok(not any(e['compteur'] for e in L), 'plus de compteur « 23/27 »'); ok(attendre_fin(), 'premier chargement fini'); time.sleep(12); photo('apres_premier'); dire(etat()); x = reglages(); dire(re.findall(r'<set name="kms_languages.*?</set>', x, re.S)); ok(re.search(r'kms_languages_first">\s*(<string>(ar|fr)</string>\s*){2}</set>', x), 'après une mise à jour : arabe et français d’abord')
A = titres(12, 'accueil'); ok(len(A) > 8, f'{len(A)} vidéos dans l’accueil')
sh(f'am force-stop {P}'); dire(base(lambda c: [c.execute('select count(*) from feed').fetchone(), c.execute('select count(*) from feed_last_updated').fetchone()]))

dire('===== 2. ouverture suivante, deux heures après : la liste reste là pendant la mise à jour')
def vieillir(c):
    c.execute('update feed_last_updated set last_updated = ?', (int(time.time() * 1000) - 7200000,)); n = c.execute('delete from feed where stream_id in (select f.stream_id from feed f join streams s on s.uid = f.stream_id order by s.upload_date desc limit 40)').rowcount; return n
dire('vidéos retirées, pour en avoir de nouvelles :', base(vieillir)); run('adb', 'emu', 'network', 'speed', '500', '500'); run('adb', 'emu', 'network', 'delay', '900'); sh('logcat -c'); appli(.1); L = suivre(16, 'mise_a_jour'); T = [e for e in L if e['ligne']]
ok(T and all(e['liste'] and e['titres'] > 0 for e in T), f'pendant la mise à jour, des vidéos sont toujours à l’écran ({len(T)} contrôles)'); ok(not any(e['gris'] or e['vide'] or e['compteur'] for e in L), 'jamais d’écran vide ni de compteur')
if etat()['ligne']:
    v = premier(); dire(v[:2]); photo('avant_toucher'); v and tape(v[0][1], 6); [time.sleep(2) for _ in range(12) if lecteur()[0] != 'PLAYING']; photo('video_pendant'); ok(lecteur()[0] == 'PLAYING', f'une vidéo s’ouvre pendant la mise à jour : {lecteur()}'); dire('mise à jour encore en cours :', etat()['ligne']); retour(3); fermer(); time.sleep(1)
    for _ in range(3): sh(f'input swipe {W//2} {round(H*.75)} {W//2} {round(H*.3)} 500'); time.sleep(1)
    time.sleep(1); a = photo('defile_pendant'); en_cours = etat()['ligne']; p1 = premier(); dire('en cours :', en_cours, p1[:3]); ok(attendre_fin(150), 'mise à jour finie'); time.sleep(4); b = photo('defile_apres'); p2 = premier(); e = etat(); dire(p2[:3], e); ok(p1[:2] == p2[:2], 'la liste n’a pas bougé sous le doigt'); 
    if e['bouton']: N = nodes(); z = noeud('new_items_loaded_button', N); dire(texte(z)); ok(nz(texte(z)) == 'nouvelles vidéos', 'bouton « Nouvelles vidéos »'); tape(box(z), 4); photo('nouvelles_montrees'); ok(premier()[:1] != p2[:1], 'le bouton ramène en haut')
    else: ok(False, 'le bouton « Nouvelles vidéos » n’est pas là')
else: dire('mise à jour déjà finie : pas d’essai pendant'); ok(attendre_fin(), 'finie')
run('adb', 'emu', 'network', 'speed', 'full'); run('adb', 'emu', 'network', 'delay', 'none'); haut(); time.sleep(6); B = titres(14, 'accueil2')

dire('===== 3. tirer pour actualiser'); haut(); base_t = time.time(); sh(f'input swipe {W//2} {round(H*.45)} {W//2} {round(H*.85)} 400'); L = suivre(5, 'tire'); ok(all(e['liste'] and e['titres'] for e in L), 'la liste reste là aussi en tirant pour actualiser'); attendre_fin()

dire('===== 4. Reels'); haut(); R = dedans(nodes(), 'kms_chips_scroll'); d = dict(R); 'Reels' in d and tape(d['Reels'], 4); photo('reels'); S = []
for k in range(5):
    S += [texte(e) for e in nodes() if e.get('resource-id', '').endswith('/kms_reel_title') and texte(e) not in S]; sh(f'input swipe {W//2} {round(H*.8)} {W//2} {round(H*.3)} 500'); time.sleep(1.2)
dire('TITRES reels :'); [print('     T|' + t) for t in S]; ok(len(S) > 6, f'{len(S)} Reels'); haut(); d = dict(dedans(nodes(), 'kms_chips_scroll')); 'Tous' in d and tape(d['Tous'], 3)

dire('===== 5. recherche'); b = cherche_page(); sh('input text recette%stajine'); time.sleep(1); sh('input keyevent 66'); time.sleep(9); C = titres(4, 'recherche'); ok(len(C) > 5, 'résultats de recherche'); retour(2); retour(2)

dire('===== 6. sous une vidéo'); ouvre(0, 14); photo('page_video')
for _ in range(2): sh(f'input swipe {W//2} {round(H*.85)} {W//2} {round(H*.5)} 500'); time.sleep(1)
photo('similaires'); titres(3, 'similaires'); retour(3); fermer()

dire('===== 7. réglages'); sh(f'am start -n {P}/org.schabi.newpipe.settings.SettingsActivity'); time.sleep(4); tap('Personnaliser', 3)
for _ in range(3):
    if cherche('Langues proposées d’abord') or cherche("Langues proposées d'abord"): break
    sh(f'input swipe {W//2} {round(H*.75)} {W//2} {round(H*.45)} 400'); time.sleep(1)
photo('personnaliser'); T = [texte(e) for e in nodes() if texte(e)]; dire(T); ok('Arabe, Français' in T and 'Anglais, Espagnol' in T, 'les langues sont affichées'); b = cherche("Langues proposées d'abord"); b and tape(b, 2); photo('choix_langues'); dire([(texte(e), e.get('checked')) for e in nodes() if e.get('checkable') == 'true']); tap('Espagnol', 1); photo('espagnol_coche'); tap('OK', 2); photo('apres_choix'); T = [texte(e) for e in nodes() if texte(e)]; dire(T); ok('Arabe, Français, Espagnol' in T, 'l’espagnol est passé dans les premières'); ok('Anglais' in T, 'et plus dans les suivantes')
b = cherche("Langues proposées ensuite"); b and tape(b, 2); photo('choix_ensuite'); X = [texte(e) for e in nodes() if e.get('checkable') == 'true']; dire(X); ok('Arabe' not in X and 'Anglais' in X, 'la deuxième liste ne montre pas les premières'); tap('Annuler', 1)
b = cherche("Langues proposées d'abord"); b and tape(b, 2); [tap(l, .7) for l in ('Arabe', 'Français', 'Espagnol')]; tap('OK', 1); photo('aucune_langue'); T = [texte(e) for e in nodes() if texte(e)]; ok('Arabe, Français, Espagnol' in T, 'il en faut au moins une : rien ne change')
retour(1); retour(1); appli(16); photo('accueil_espagnol'); E = titres(8, 'accueil_es')
for x in sh("logcat -d | grep -E 'KmsSuggestions|KmsReels|KmsLanguages|KmsListCache|FeedFragment|Skipped [0-9]+ frames'").split('\n')[-40:]: x.strip() and dire('     journal', x[6:230])
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
