# La version PUBLIÉE, installée par-dessus celle d'avant, avec des menus, des catégories, une vidéo téléchargée et un historique déjà là
import sys, os
exec(open(os.path.dirname(os.path.abspath(__file__)) + '/nouveautes.py').read().split('\npreparer()\n')[0])
import html
D = f'/data/data/{P}'; PR = P + '_preferences'; F = f'/storage/emulated/0/Android/data/{P}/files'; U = 'file://' + F + '/Tajine%20de%20poulet.mp4'
def installee(): return ' '.join(sh(f'dumpsys package {P} | grep -E "versionName|versionCode"').split())
def rend(c): u = sh(f'stat -c %u {D}').strip(); sh(f'chown {u}:{u} {c}; chmod 660 {c}; restorecon {c}')
def poser(f, cles):
    """réglages écrits dans l'appli arrêtée, comme s'ils y étaient depuis longtemps"""
    x = sh(f'cat {D}/shared_prefs/{f}.xml'); x = x if '<map' in x else '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n</map>\n'; x = x.replace('<map />', '<map>\n</map>')
    for k, v in cles.items(): x = re.sub(rf'\s*<string name="{k}">.*?</string>', '', x, flags=re.S).replace('</map>', f'    <string name="{k}">{html.escape(v, quote=True)}</string>\n</map>')
    open('/tmp/p.xml', 'w').write(x); run('adb', 'push', '/tmp/p.xml', '/data/local/tmp/p.xml'); sh(f'cp /data/local/tmp/p.xml {D}/shared_prefs/{f}.xml'); rend(f'{D}/shared_prefs/{f}.xml')
def base(nom, f):
    """ouvre une base de l'appli arrêtée, la change ou la lit"""
    os.makedirs('/tmp/bd', exist_ok=True)
    for x in (nom, nom + '-wal', nom + '-shm'): os.path.exists('/tmp/bd/' + x) and os.remove('/tmp/bd/' + x); run('adb', 'pull', f'{D}/databases/{x}', '/tmp/bd/' + x)
    c = sqlite3.connect('/tmp/bd/' + nom); r = f(c); m = c.total_changes; c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    if m: run('adb', 'push', '/tmp/bd/' + nom, '/data/local/tmp/b.db'); sh(f'rm -f {D}/databases/{nom}-wal {D}/databases/{nom}-shm {D}/databases/{nom}-journal; cp /data/local/tmp/b.db {D}/databases/{nom}'); rend(f'{D}/databases/{nom}')
    return r
def compte(): sh(f'am force-stop {P}'); return base('newpipe.db', lambda c: {t: c.execute(f'select count(*) from {t}').fetchone()[0] for t in ('subscriptions', 'stream_history')})
def puces():
    """les boutons du menu horizontal, d'un bout à l'autre"""
    L = [t for t, _ in debut('kms_chips_scroll')]; z = box(noeud('kms_chips_scroll')); y = (z[1] + z[3]) // 2
    for _ in range(6):
        sh(f'input swipe {z[2] - 200} {y} {z[0] + 200} {y} 500'); time.sleep(1.2); L += [t for t, _ in dedans(nodes(), 'kms_chips_scroll') if t not in L]
    debut('kms_chips_scroll'); return L
def nouveautes_onglet():
    n = dict(dedans(nodes(), 'main_tab_layout')).get('Nouveautés'); n and tape(n, 3)
def telechargees(nom):
    sh(f'am start -n {P}/org.schabi.newpipe.download.KmsDownloadsActivity'); time.sleep(6); photo('page_' + nom); T = [texte(e) for e in nodes() if texte(e)]; dire(T[:18]); b = cherche('Recettes (1)'); ok(b, f'{nom} : « Recettes (1) » est là'); ok(all(any(t.split(' (')[0] == c for t in T) for c in ('Coran', 'Enfants')), f'{nom} : les autres catégories aussi')
    if b: tape(b, 3); T = [texte(e) for e in nodes() if texte(e)]; ok(any('Tajine' in t for t in T), f'{nom} : la vidéo est dans « Recettes »'); photo('recettes_' + nom); v = next((box(e) for e in nodes() if 'Tajine' in texte(e)), None); v and tape(v, 6); i = photo('lue_' + nom); m = bouge([200, 700, W - 200, H - 700]); ok(m > 1, f"{nom} : la vidéo téléchargée se lit, l'image bouge : {m}"); retour(2)
    retour(2); retour(2)
def verifier(nom):
    """le bouton « Vérifier les mises à jour » des Paramètres"""
    sh(f'am force-stop {P}'); sh('logcat -c'); appli(10); dialogues(); tap('Ouvrir le menu', 2)
    for _ in range(3):
        if cherche('Paramètres'): break
        sh(f'input swipe 300 {H-600} 300 900 300'); time.sleep(1)
    tap('Paramètres', 3)
    for _ in range(3):
        if cherche('Mises à jour'): break
        sh(f'input swipe 540 {H-500} 540 800 300'); time.sleep(1)
    photo('parametres_' + nom); tap('Mises à jour', 3); photo('mises_a_jour_' + nom); T = txt(); dire(T); b = next((box(e) for e in nodes() if 'mises à jour' in nz(texte(e)) and 'rifier' in nz(texte(e))), None) or cherche('Vérifier manuellement de nouvelles versions'); ok(b, f'{nom} : le bouton pour vérifier : {b}')
    if not b: return ''
    tape(b, 1.2)
    for k in range(4): photo(f'verifie_{nom}_{k}'); time.sleep(1.2)
    x = sh("logcat -d | grep -E 'START u0' | grep -vE 'newpipe|launcher' | tail -4"); dire(x.strip()[:700]); time.sleep(4); photo(f'verifie_{nom}_fin'); dire('devant :', sh('dumpsys window | grep mCurrentFocus').strip()[:160]); return x

dire('installée :', installee()); preparer(); sh(f'am force-stop {P}')
sh(f'am start -n {P}/org.schabi.newpipe.download.KmsDownloadsActivity'); time.sleep(6); sh(f'am force-stop {P}'); dire(sh(f'ls {D}/databases {D}/shared_prefs').split())
# 1. ce qu'il a déjà dans l'ancienne version
sh(f'mkdir -p {F}'); run('adb', 'push', 'essai/media/1/f.mp4', '/data/local/tmp/f.mp4'); u = sh(f'stat -c %u {D}').strip(); R = F.replace('/storage/emulated/0', '/data/media/0'); sh(f"mkdir -p {R}; cp /data/local/tmp/f.mp4 '{R}/Tajine de poulet.mp4'; chown -R {u}:ext_data_rw {R}; chmod 770 {R}; chmod 660 {R}/*.mp4; restorecon -R {R}"); dire(sh(f'ls -la {R}'))
MENU = [dict(id='all', on=True), dict(id='reels', on=True), dict(id='q:cuisine marocaine', on=True), dict(id='downloaded', on=True), dict(id='news', on=True), dict(id='music', on=False), dict(id='sport', on=True)]
poser(PR, {'kms_horizontal_menu': json.dumps(MENU, ensure_ascii=False)}); poser('kms_downloads', {'categories': json.dumps(['Recettes', 'Coran', 'Enfants']), 'removed_categories': json.dumps(['Musique']), 'category_of': json.dumps({U: 'Recettes'}), 'channels': json.dumps({U: 'Cuisine de Fatima'})})
def mission(c): dire([r[0] for r in c.execute('select sql from sqlite_master')]); c.execute('insert into finished_missions (path, url, bytes_downloaded, timestamp, kind) values (?, ?, ?, ?, ?)', (U, 'https://www.youtube.com/watch?v=kmsVu000000', 670000, int(time.time() * 1000), 'v'))
base('downloads.db', mission)
def histoire(c):
    c.execute('delete from stream_history'); now = int(time.time() * 1000)
    for i, (t, ch, s) in enumerate(HISTOIRE):
        r = c.execute("insert into streams (service_id, url, title, stream_type, duration, uploader) values (0, ?, ?, 'VIDEO_STREAM', ?, ?)", (f'https://www.youtube.com/watch?v=kmsVu{i:06d}', t, s, ch)); c.execute('insert into stream_history (stream_id, access_date, repeat_count) values (?, ?, 1)', (r.lastrowid, now - i * 3600000))
base('newpipe.db', histoire); avant = compte(); dire('ancienne version :', installee(), avant)
appli(16); dialogues(); nouveautes_onglet(); photo('accueil_ancienne'); L1 = puces(); dire(L1); ok('cuisine marocaine' in L1 and 'Musique' not in L1, 'ancienne version : son menu est bien celui-là'); telechargees('ancienne')
x = verifier('ancienne'); ok('github.com' in x, 'ancienne version : le bouton trouve la nouvelle et ouvre son téléchargement')
sh('cmd statusbar expand-notifications'); time.sleep(2); photo('notifications'); T = [t for t in txt() if t]; dire(T[:30]); ok(any('0.29.3-ms8605' in t for t in T), 'ancienne version : une notification propose aussi la nouvelle'); sh('cmd statusbar collapse'); accueil(2)
# 2. la mise à jour, avec l'appli ouverte comme chez lui
appli(5); r = run('adb', 'install', '-r', 'nouvelle.apk', t=300).decode(); dire(r.strip()); ok('Success' in r, 'installée par-dessus la version précédente'); v = installee(); dire('après :', v); ok('0.29.3-ms8605' in v, 'c’est bien la version publiée')
# 3. tout est resté
apres = compte(); dire('nouvelle version :', apres); ok(apres == avant, f'abonnements et historique gardés : {avant} puis {apres}')
sh('logcat -c -b all')
def vues(): return re.findall(r'\{\w+ (\S+) \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+) #\w+ app:id/(\w+)', sh(f'dumpsys activity {P}/org.schabi.newpipe.MainActivity'))
def rond():
    v = vues(); f = lambda i: any(x[5] == i and x[0][0] == 'V' for x in v); return dict(liste=f('items_list'), ligne=f('loading_progress_bar'), compteur=any(x[5] == 'loading_progress_text' for x in v), titres=sum(x[5] == 'itemVideoTitleView' and x[0][0] == 'V' for x in v))
sh(f'am force-stop {P}'); t0 = time.time(); sh(f'am start -n {P}/org.schabi.newpipe.MainActivity'); E = []
while time.time() - t0 < 16: e = rond(); e['t'] = round(time.time() - t0, 1); E.append(e); dire('    ', e); len(E) in (3, 6, 10) and photo(f'ouverture_{e["t"]}'); time.sleep(.5)
ok(E and not any(e['compteur'] for e in E), 'nouvelle version : plus de compteur « 23/27 »'); ok(any(e['liste'] and e['titres'] for e in E), 'nouvelle version : les vidéos sont là dès l’ouverture')
appli(12); dialogues(); nouveautes_onglet(); photo('accueil_nouvelle'); L2 = puces(); dire(L2); ok(L1 == L2, 'le menu est resté dans le même ordre'); telechargees('nouvelle')
sh(f'am force-stop {P}'); appli(45); dialogues(); photo('suggestions_0')
for k in range(1, 5): sh(f'input swipe {W//2} {round(H*.75)} {W//2} {round(H*.3)} 500'); time.sleep(1.5); photo(f'suggestions_{k}')
T = ' '.join(txt()); dire(T[:900])
x = verifier('nouvelle'); ok('github.com' not in x, 'nouvelle version : elle ne se repropose pas elle-même')
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
