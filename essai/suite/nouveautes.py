# Nouveautés de KMS Tube : barre du haut, « Coller », chaîne et titre d'un Reel, menus à glisser, catégorie au téléchargement, suggestions : python3 essai/nouveautes.py <dossier>
import sys, os
exec(open(os.path.dirname(os.path.abspath(__file__)) + '/barre.py').read().split('\npreparer()\n')[0])
import sqlite3, json
QUOI = (os.environ.get('QUOI') or 'complet barre bouton_coller reel_infos menu onglets telecharger rangees suggestions').split()
def texte(e): return (e.get('text') or e.get('content-desc') or '') if e is not None else ''
def dedans(N, zone):
    """les boutons d'une rangée, de gauche à droite"""
    z = noeud(zone, N)
    if z is None: return []
    a = box(z); return [(texte(e), box(e)) for e in sorted((e for e in N if e.get('class') == 'android.widget.TextView' and texte(e) and box(e)[1] >= a[1] and box(e)[3] <= a[3] + 2), key=lambda e: box(e)[0])]
def porte(b, x2, y2=None, pas=7, tenir=1.0):
    """appui long sur un bouton, puis glissé jusqu'à x2, puis lâché"""
    x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2; y2 = y2 or y
    c = [f'input motionevent DOWN {x} {y}', f'sleep {tenir}'] + [f'input motionevent MOVE {round(x + (x2 - x) * k / pas)} {round(y + (y2 - y) * k / pas)}' for k in range(1, pas + 1)] + ['sleep 0.4', 'PHOTO', f'input motionevent UP {x2} {y2}']
    i = c.index('PHOTO'); sh('; '.join(c[:i])); photo('pendant_' + str(len(bilan))); sh(c[-1]); time.sleep(1.6)
def tenir(b):
    x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2; sh(f'input motionevent DOWN {x} {y}; sleep 1.0; input motionevent UP {x} {y}'); time.sleep(1.5)
def debut(zone):
    """remet la rangée à son début, comme on le ferait avec le doigt"""
    z = noeud(zone); a = box(z); y = (a[1] + a[3]) // 2
    for _ in range(3): sh(f'input swipe {a[0] + 160} {y} {a[2] - 120} {y} 180')
    time.sleep(1.2); return dedans(nodes(), zone)
def dossier():
    """premier téléchargement : l'appli demande où ranger les vidéos"""
    for k in range(6):
        N = nodes(); T = [nz(texte(e)) for e in N]
        if 'utiliser ce dossier' not in T: dire('dossier :', [t for t in T if t][:14]); return
        if 'autoriser' in T: tape(cherche('Autoriser', N), 4); photo('dossier_choisi'); return
        b = next((cherche(d, N) for d in ('Movies', 'Documents', 'Pictures', 'Music') if cherche(d, N)), None); u = next(e for e in N if nz(texte(e)) == 'utiliser ce dossier')
        dire('dossiers visibles :', [t for t in T if t][6:30], '| bouton actif', u.get('enabled'))
        if u.get('enabled') == 'true' and 'impossible d\'utiliser ce dossier' not in T: tape(box(u), 3); tap('Autoriser', 4); photo('dossier_choisi'); return
        if b: tape(b, 4)
        else: time.sleep(2)
def ecrire(t): sh("input text '" + t.replace(' ', '%s') + "'"); time.sleep(.8)
def partie(f):
    if f.__name__ not in QUOI: return
    dire('==========', f.__name__, '-', f.__doc__)
    try: f()
    except Exception: traceback.print_exc(file=sys.stdout); ok(False, f'{f.__name__} : essai interrompu'); photo('interrompu_' + f.__name__)

def barre():
    """la barre du haut ne passe plus sous l'heure"""
    etape2('reel_retour', lambda: (reel(), retour(4)))
    etape2('reel_titre_glisse_ferme', lambda: (reel(), glisse_titre(), fermer()), True)
    def page_du_reel():
        reel(); sh(f'input tap {W//2} {int(H*.3)}'); time.sleep(.7); sh(f'input tap {round(W*.911)} {round(H*.943)}'); time.sleep(3); photo('page_reel'); dire('page', page_ou(), drapeaux()); reduire(); time.sleep(3); photo('page_reduite'); dire('page', page_ou(), drapeaux()); fermer()
    etape2('reel_page_reduite_fermee', page_du_reel)
    def lecteur_arrete():
        reel(); sh(f'am stopservice {P}/org.schabi.newpipe.player.PlayerService'); time.sleep(3); photo('arrete'); dire('lecteur', lecteur(), 'page', page_ou(), drapeaux()); retour(3); noeud('kms_search_pill') is None and retour(3)
    etape2('lecteur_arrete', lecteur_arrete)

def bouton_coller():
    """bouton « Coller » dans la recherche vide"""
    propre2(); cherche_page(); sh('input text https://youtu.be/kmsEssai0ab'); time.sleep(1); ok(noeud('kms_search_paste') is None, 'pas de bouton « Coller » quand un texte est écrit')
    sh('input keycombination 113 29; input keycombination 113 31'); time.sleep(.8); efface(); time.sleep(.6); photo('bouton_coller'); e = noeud('kms_search_paste'); ok(e is not None, 'bouton « Coller » dans la recherche vide'); dire(texte(e), e is not None and box(e))
    if e is None: return
    tape(box(e), 14); photo('lien_colle'); ok(lecteur()[0] == 'PLAYING', f'le lien collé s’ouvre tout de suite : {lecteur()}'); retour(4)
    cherche_page(); time.sleep(1); e = noeud('kms_search_paste'); ok(e is not None, 'bouton toujours là à la recherche suivante'); photo('bouton_encore')

def reel_infos():
    """nom de la chaîne et titre pendant un Reel"""
    propre2(); reel(); N = nodes(); t, c, a = noeud('kmsReelTitle', N), noeud('kmsReelChannelName', N), noeud('kmsReelActions', N); dire('titre', texte(t), t is not None and box(t)); dire('chaîne', texte(c), c is not None and box(c))
    ok(t is not None and 'Tajine' in texte(t), 'le titre du Reel est affiché'); ok(c is not None and texte(c) == 'Cuisine de Fatima', 'la chaîne est affichée')
    if t is None or c is None: return
    b, d = box(t), box(a) if a is not None else [W, 0, W, H]; ok(b[2] <= d[0] + 2 and b[3] < H, f'le titre ne passe pas sous les boutons ({b} / {d})')
    commandes(); N = nodes(); photo('reel_commandes'); m = noeud('titleTextView', N); ok(m is None, 'le titre n’est pas écrit deux fois quand les commandes sont là'); time.sleep(3)
    tape(b, 1.5); N = nodes(); t2 = noeud('kmsReelTitle', N); photo('titre_deplie'); ok(t2 is not None and box(t2)[3] - box(t2)[1] > b[3] - b[1] + 10, f'le titre se déplie quand on le touche ({b} → {t2 is not None and box(t2)})'); t2 is not None and tape(box(t2), 1.5)
    p0 = lecteur(); c = noeud('kmsReelChannelName'); ok(c is not None and lecteur()[0] == 'PLAYING', f'la lecture n’a pas été touchée : {p0}')
    if c is not None: tape(box(c), 8); photo('chaine_ouverte'); N = nodes(); T = [nz(texte(e)) for e in N]; dire(T[:20]); h = barre_etat(); tb = noeud('toolbar', N); ok(any('fireship' in x for x in T), 'la page de la chaîne s’ouvre'); ok(carte() and lecteur()[0] == 'PLAYING', 'le Reel continue dans la petite fenêtre'); ok(tb is not None and box(tb)[1] >= h - 4, f'la barre du haut est à sa place ({tb is not None and box(tb)} / {h})')
    if carte(): tape(carte(), 3); photo('reel_rouvert'); N = nodes(); ok(noeud('kmsReelTitle', N) is not None, 'le Reel rouvert est de nouveau en grand')
    x, y = W // 3, round(H * .87); glisse([(x, y), (x, y - 150), (x, y - 420), (x, y - 800)]); time.sleep(6); photo('reel_suivant'); t3 = noeud('kmsReelTitle'); dire('après avoir glissé depuis le titre :', texte(t3)[:60], lecteur())

def menu():
    """menu de l'accueil : glisser, renommer, enlever"""
    propre2(); R = dedans(nodes(), 'kms_chips_scroll'); L = [t for t, _ in R]; photo('menu_avant'); dire(L); ok(len(L) >= 4, 'menu de l’accueil lu')
    d = dict(R); cible = d['Téléchargées']; porte(d['Reels'], cible[2] - 20); R = debut('kms_chips_scroll'); L2 = [t for t, _ in R]; photo('menu_apres'); dire(L2); ok(L2.index('Reels') > L2.index('Enregistrées') and L2[0] == 'Tous', f'« Reels » a changé de place : {L2[:5]}')
    sh(f'am force-stop {P}'); appli(12); L3 = [t for t, _ in dedans(nodes(), 'kms_chips_scroll')]; ok(L3[:4] == L2[:4], f'l’ordre est gardé après avoir relancé l’appli : {L3[:5]}')
    d = dict(dedans(nodes(), 'kms_chips_scroll')); tenir(d['Enregistrées']); photo('menu_options'); T = [texte(e) for e in tout()]; dire([t for t in T if t][-12:]); ok('Renommer' in T and 'Enlever du menu' in T, 'appui long sans bouger : options du bouton')
    e = next((e for e in tout() if texte(e) == 'Renommer'), None)
    if e is not None:
        tape(box(e), 1.5); ecrire('Favoris'); photo('renommer'); (tap('OK', 2) or tap('Ok', 2)); L4 = [t for t, _ in debut('kms_chips_scroll')]; ok('Favoris' in L4, f'bouton renommé : {L4[:5]}')
        d = dict(dedans(nodes(), 'kms_chips_scroll'))
        if 'Favoris' in d:
            tape(d['Favoris'], 3); photo('favoris_ouverts'); dire([t for t in txt()][:6]); noeud('kms_chips_scroll') is None and retour(2)
            tenir(dict(dedans(nodes(), 'kms_chips_scroll'))['Favoris']); e = next((e for e in tout() if texte(e) == 'Enlever du menu'), None); e is not None and tape(box(e), 2); L5 = [t for t, _ in dedans(nodes(), 'kms_chips_scroll')]; ok('Favoris' not in L5, f'bouton enlevé : {L5[:5]}'); photo('menu_enleve')
    d = dict(dedans(nodes(), 'kms_chips_scroll')); tape(d['Reels'], 3); photo('reels_choisi'); ok(noeud('kms_reels_list') is not None, 'un simple toucher ouvre toujours le filtre')

def onglets():
    """onglets du bas : glisser, options"""
    propre2()
    def T(): return [(t, b) for t, b in dedans(nodes(), 'main_tab_layout')]
    R = T(); L = [t for t, _ in R]; dire(L); d = dict(R); ok(len(L) >= 3, 'onglets lus'); photo('onglets_avant')
    porte(d[L[-1]], d[L[1]][0] + 10); time.sleep(3); R = T(); L2 = [t for t, _ in R]; photo('onglets_apres'); dire(L2); ok(L[-1] in L2 and L2.index(L[-1]) == 1, f'« {L[-1]} » est passé en deuxième : {L2}')
    for k in range(6): # l'appli s'arrêtait parfois ici : une page remplacée était encore prévenue du changement
        a = T(); b = dict(a); n = [t for t, _ in a]; porte(b[n[-1]], b[n[0]][0] + 10 if k % 2 else b[n[1]][0] + 10, tenir=.8); time.sleep(1)
    n = [t for t, _ in T()]; dire(n); ok(sorted(n) == sorted(L), f'sept déplacements de suite : {n}'); photo('onglets_melanges'); R = T(); L2 = [t for t, _ in R]
    d = dict(R); tenir(d[L2[2]]); photo('onglet_options'); X = [texte(e) for e in tout()]; ok('Enlever cet onglet' in X, 'appui long : options de l’onglet'); retour(1); tape(dict(T())[L2[1]], 4); photo('onglet_ouvert'); ok(P in sh('dumpsys window | grep mCurrentFocus'), 'l’onglet déplacé s’ouvre')

def telecharger():
    """choisir la catégorie en téléchargeant"""
    propre2(); reel(); e = noeud('kmsReelDownload'); ok(e is not None, 'bouton Télécharger'); tape(box(e), 4); photo('fenetre_telechargement'); N = nodes(); L = [t for t, _ in dedans(N, 'kms_category_scroll')]; dire(L); ok('Sans catégorie' in L and 'Tutoriels' in L, f'les catégories sont proposées : {L}')
    e = next((e for e in N if texte(e) == 'Tutoriels'), None); ok(e is not None and e.get('selected') == 'true', 'la catégorie donnée par YouTube est déjà choisie')
    e = next((e for e in N if 'Nouvelle catégorie' in texte(e)), None); e is not None and tape(box(e), 2); ecrire('Recettes'); photo('nouvelle_categorie'); (tap('OK', 2) or tap('Ok', 2)); N = nodes(); L = [(t, ) for t, _ in dedans(N, 'kms_category_scroll')]; dire(L); photo('categorie_choisie'); e = next((e for e in N if texte(e) == 'Recettes'), None); ok(e is not None and e.get('selected') == 'true', 'la nouvelle catégorie est créée et choisie')
    e = noeud('okay', N); e is not None and tape(box(e), 4); photo('apres_ok'); T = [nz(x) for x in txt()]; dire(T[:12])
    dossier()
    time.sleep(8); x = sh(f'cat /data/data/{P}/shared_prefs/kms_downloads.xml'); dire(x[:900]); ok('Recettes' in x and 'category_of' in x and '&quot;:&quot;Recettes&quot;' in x, 'le téléchargement est rangé dans « Recettes »')

def complet():
    """le téléchargement va au bout, et la vidéo est dans sa catégorie"""
    telecharger()
    for k in range(8):
        time.sleep(6); x = sh('ls -la /sdcard/Movies/ | tail -3'); dire(x.strip()[-160:])
        if re.search(r' [0-9]{6,} ', x): break
    time.sleep(6); sh(f'am start -n {P}/org.schabi.newpipe.download.KmsDownloadsActivity'); time.sleep(6); photo('page_apres'); N = nodes(); T = [texte(e) for e in N if texte(e)]; dire(T[:16]); ok('Recettes (1)' in T, 'la page montre « Recettes (1) »')
    b = cherche('Recettes (1)', N); b and tape(b, 3); photo('recettes_avec_video'); T = [texte(e) for e in nodes() if texte(e)]; dire(T[:16]); ok(any('Tajine' in t for t in T), 'la vidéo est dans « Recettes »')
    b = next((box(e) for e in nodes() if 'Tajine' in texte(e)), None); b and tape(b, 8); photo('video_lue'); dire('lecteur', lecteur()); ok(lecteur()[0] == 'PLAYING', 'la vidéo téléchargée se lit')

def rangees():
    """page des téléchargements : glisser les catégories"""
    sh(f'am force-stop {P}'); f = f'/data/data/{P}/shared_prefs/kms_downloads.xml'; x = sh(f'cat {f}'); of = re.search(r'<string name="category_of">(.*?)</string>', x); u = sh(f'stat -c %u /data/data/{P}').strip()
    n = '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="categories">' + json.dumps(['Recettes', 'Coran', 'Enfants', 'Foot'], ensure_ascii=False).replace('"', '&quot;') + '</string>\n' + (f'<string name="category_of">{of[1]}</string>\n' if of else '') + '</map>\n'
    open('/tmp/k.xml', 'w').write(n); run('adb', 'push', '/tmp/k.xml', '/data/local/tmp/k.xml'); sh(f'cp /data/local/tmp/k.xml {f}; chown {u}:{u} {f}; chmod 660 {f}; restorecon {f}'); appli(12); n = dict(dedans(nodes(), 'main_tab_layout')).get('Nouveautés'); n and tape(n, 3); tape(dict(debut('kms_chips_scroll'))['Téléchargées'], 4)
    R = dedans(nodes(), 'kms_dl_chips_scroll'); L = [t for t, _ in R]; photo('categories_avant'); dire(L); ok(any(t.startswith('Recettes') for t in L), 'page des téléchargements ouverte'); d = dict(R); k = [t for t in L if t.startswith(('Recettes', 'Coran', 'Enfants'))] # « Foot » est coupé par le bord de l'écran
    porte(d[k[-1]], d[k[0]][0] + 12); R = debut('kms_dl_chips_scroll'); L2 = [t for t, _ in R]; photo('categories_apres'); dire(L2); ok(L2[0] == 'Tous' and L2[1] == k[-1], f'« {k[-1]} » est passée devant : {L2}'); x = sh(f'cat {f}'); dire(re.findall(r'name="categories">(.*?)<', x))
    tenir(dict(R)[L2[2]]); photo('categorie_options'); X = [texte(e) for e in tout()]; ok('Renommer' in X and 'Supprimer la catégorie' in X, 'appui long : renommer ou supprimer'); retour(1); tape(dict(dedans(nodes(), 'kms_dl_chips_scroll'))[next(t for t in L2 if t.startswith('Recettes'))], 2); photo('recettes_ouverte'); dire([t for t in txt()][:14])

HISTOIRE = [("Recette Tajine de poulet aux olives et citron confit", "Cuisine de Fatima", 600), ("Samsung Galaxy S26 Ultra : le test complet après 1 mois", "Jojol", 900), ("Pain marocain Khobz moelleux et facile", "Choumicha", 420), ("طريقة تحضير البسطيلة بالدجاج واللوز", "مطبخ أم وليد", 700), ("iPhone 18 Pro vs Galaxy S26 Ultra : lequel choisir ?", "Nowtech", 800), ("Gâteau au chocolat fondant - recette rapide", "Hervé Cuisine", 500), ("5 astuces cachées sur Android que tu ne connais pas", "Tech & Co", 45), ("Couscous royal comme au Maroc #recette #cuisine", "Miam", 50), ("Les meilleures IA gratuites en 2026", "Underscore_", 1200), ("Batbout farci à la viande hachée #ramadan #recette", "Sousoukitchen", 58), ("Harira marocaine traditionnelle, la vraie recette", "Choumicha", 640), ("Comment réparer un écran LED de TV Samsung", "Répar'TV", 760), ("Raspberry Pi : construire une borne de commande", "Hacker DIY", 990), ("Messmen feuilletés #cuisine", "Miam", 40)]
def suggestions():
    """suggestions et Reels d'après l'historique (cuisine, technologie)"""
    sh(f'am force-stop {P}'); D = f'/data/data/{P}/databases'; u = sh(f'stat -c %u /data/data/{P}').strip(); os.makedirs('/tmp/bd', exist_ok=True)
    for x in ('newpipe.db', 'newpipe.db-wal', 'newpipe.db-shm'): os.path.exists('/tmp/bd/' + x) and os.remove('/tmp/bd/' + x); run('adb', 'pull', f'{D}/{x}', '/tmp/bd/' + x)
    c = sqlite3.connect('/tmp/bd/newpipe.db'); dire([r[0] for r in c.execute("select name from sqlite_master where type='table'")]); dire([r[1] for r in c.execute('pragma table_info(streams)')], [r[1] for r in c.execute('pragma table_info(stream_history)')]); c.execute('delete from stream_history'); now = int(time.time() * 1000)
    for i, (t, ch, s) in enumerate(HISTOIRE):
        r = c.execute("insert into streams (service_id, url, title, stream_type, duration, uploader) values (0, ?, ?, 'VIDEO_STREAM', ?, ?)", (f'https://www.youtube.com/watch?v=kmsVu{i:06d}', t, s, ch)); c.execute('insert into stream_history (stream_id, access_date, repeat_count) values (?, ?, 1)', (r.lastrowid, now - i * 3600000))
    c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close(); run('adb', 'push', '/tmp/bd/newpipe.db', '/data/local/tmp/n.db'); sh(f'rm -f {D}/newpipe.db-wal {D}/newpipe.db-shm /data/data/{P}/cache/kms_list_*; cp /data/local/tmp/n.db {D}/newpipe.db; chown {u}:{u} {D}/newpipe.db; chmod 660 {D}/newpipe.db; restorecon {D}/newpipe.db')
    sh('logcat -c'); appli(40); dialogues(); photo('accueil_suggestions'); S = []
    for k in range(9):
        N = nodes(); S += [texte(e) for e in N if texte(e)]
        if k < 4 or k == 8: photo(f'suggestions_{k}')
        sh(f'input swipe {W//2} {round(H*.75)} {W//2} {round(H*.3)} 500'); time.sleep(1.5)
    U = list(dict.fromkeys(S)); dire('\n   '.join(U)); n = sum('Suggestion' in x for x in U); ok(n >= 4, f'des suggestions entre les vidéos des abonnements : {n}'); ok(re.search('recette|cuisine|galaxy|samsung|tajine|gâteau|marocain', ' '.join(U), re.I), 'elles parlent de ce qui a été regardé')
    for x in sh("logcat -d | grep -E 'KmsSuggestions|KmsReels|KmsListCache|Skipped [0-9]+ frames'").split('\n')[:25]: x.strip() and dire('     journal', x[6:260])
    dire(sh(f'ls -la /data/data/{P}/cache | grep kms_list')); sh(f'am force-stop {P}'); appli(5); photo('relance_5s'); T = txt(); dire(T[:25]); sh('input swipe 540 700 540 1900 300'); time.sleep(20); photo('actualise'); dire([t for t in txt()][:25])
    b = noeud('kms_reels_list'); 
    if b is not None: b = box(b); tape([b[0] + 40, b[1] + 60, b[0] + 340, b[1] + 420], 12); photo('reel_propose'); dire('Reel proposé :', lecteur(), texte(noeud('kmsReelTitle'))[:80])
preparer()
for f in (barre, bouton_coller, reel_infos, menu, onglets, telecharger, complet, rangees, suggestions): partie(f)
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
