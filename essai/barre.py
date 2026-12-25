# La barre du haut passe-t-elle sous l'heure et la batterie après un Reel ? Et « Coller » apparaît-il ? : python3 essai/barre.py <dossier>
import sys, os, time, re
sys.argv = [sys.argv[0], sys.argv[1], 'rien']; exec(open(os.path.dirname(os.path.abspath(__file__)) + '/flottant.py').read().split('\nSUITE = ')[0])
def tout():
    """les éléments de toutes les fenêtres : le petit menu « Couper Copier Coller » est une fenêtre à part"""
    for _ in range(3):
        sh('rm -f /sdcard/w.xml; uiautomator dump --windows /sdcard/w.xml'); x = sh('cat /sdcard/w.xml')
        try: return list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        except Exception: time.sleep(1)
    return []
def noeud(i, N=None):
    for e in (N if N is not None else nodes()):
        if e.get('resource-id', '').endswith('/' + i): return e
def barre_etat():
    m = re.search(r'(?:type=statusBars|ITYPE_STATUS_BAR)[^\n]*?frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', sh('dumpsys window | grep -E "statusBars|ITYPE_STATUS_BAR"')); return int(m[4]) if m else 63
def drapeaux():
    d = sh('dumpsys window windows | grep -A40 "MainActivity" | grep -m1 -oE "vsysui=[^}]*"').split('fitSides')[0].strip(); return d or 'aucun drapeau'
def page_ou(N=None):
    e = noeud('fragment_player_holder', N); return box(e) if e is not None else 'fermée'
def cherche_page():
    """ouvre la recherche et mesure où est dessinée la barre du haut"""
    N = nodes(); dire('page vidéo :', page_ou(N)); p = noeud('kms_search_pill', N)
    if p is None: dire('barre de recherche de l’accueil absente :', [t for t in txt()][:12]); return None
    tape(box(p), 3); N = nodes(); t = noeud('toolbar', N); return box(t) if t is not None and noeud('toolbar_search_edit_text', N) is not None else None
def mesure(nom):
    h = barre_etat(); b = cherche_page(); photo('barre_' + nom); dire('barre d’état jusqu’à', h, '| barre du haut', b, '|', drapeaux())
    return ok(b is not None and b[1] >= h - 4, f'{nom} : la barre de recherche est sous l’heure, pas dessous (haut = {b and b[1]}, barre d’état = {h})')
def efface(): sh('input keycombination 113 29; input keyevent 67'); time.sleep(.6)
def coller(nom):
    """copier un lien, puis long appui dans le champ vide : « Coller » doit apparaître et marcher"""
    e = noeud('toolbar_search_edit_text')
    if e is None: ok(False, f'{nom} : champ de recherche absent'); return
    b = box(e); efface(); sh('input text https://youtu.be/LQFPu9L3Ge8'); time.sleep(1); sh('input keycombination 113 29; input keycombination 113 31'); time.sleep(.8); efface()
    x, y = b[0] + 60, (b[1] + b[3]) // 2; sh(f'input swipe {x} {y} {x} {y} 900'); time.sleep(1.8); photo('coller_' + nom); N = tout(); T = [nz(e.get('text') or e.get('content-desc')) for e in N]; dire('après un appui long :', [t for t in T if t][:16])
    c = next((e for e in N if nz(e.get('text') or e.get('content-desc')) in ('coller', 'paste')), None); ok(c is not None, f'{nom} : « Coller » apparaît dans le champ vide')
    if c is not None: tape(box(c), 2)
    e = noeud('toolbar_search_edit_text'); ok(e is not None and 'LQFPu9L3Ge8' in (e.get('text') or ''), f"{nom} : le lien est collé ({e is not None and e.get('text')})"); photo('colle_' + nom); efface()
def propre2(): sh(f'am force-stop {P}'); appli(14); dialogues()
def reel(w=11): ouvre(1, w); dire('lecteur', lecteur(), '| page', page_ou()); photo('reel')
def commandes(): sh(f'input tap {W//2} {int(H*.3)}'); time.sleep(1.0); photo('commandes')
def glisse_titre():
    """doigt posé sur le titre, en haut du Reel, et tiré vers le bas : la page se réduit"""
    commandes(); y = round(H * .085); f = round(H * .86); x = round(W * .3)
    glisse([(x, y)] + [(x + 3 * k, round(y + (f - y) * z)) for k, z in enumerate((.04, .15, .35, .6, .85, 1), 1)]); time.sleep(3); photo('titre_glisse'); dire('page', page_ou(), '|', drapeaux())
def fermer():
    b = carte(); dire('petite fenêtre', b); (tap('Fermer', 3) or tap('Fermer la vidéo', 3)); photo('fermee'); dire('page', page_ou(), '|', drapeaux())
def etape2(nom, f, colle=False):
    dire('=====', nom)
    try: propre2(); f(); mesure(nom); colle and coller(nom)
    except Exception as e: traceback.print_exc(file=sys.stdout); ok(False, f'{nom} : essai interrompu'); photo('interrompu_' + nom)
preparer()
etape2('rien_avant', lambda: None, True)
etape2('reel_retour', lambda: (reel(), retour(4)))
etape2('reel_titre_glisse', lambda: (reel(), glisse_titre()))
etape2('reel_titre_glisse_ferme', lambda: (reel(), glisse_titre(), fermer()), True)
def lien():
    """le lien d'un Reel tapé dans la recherche, comme lui"""
    b = cherche_page(); dire(b); sh(f'input text https://www.youtube.com/shorts/{V[1]}'); time.sleep(1); photo('lien_tape'); sh('input keyevent 66'); time.sleep(13); dire('lecteur', lecteur(), '| page', page_ou()); photo('lien_ouvert'); retour(4); photo('lien_retour')
etape2('lien_dans_recherche', lien, True)
def ferme_pip():
    reel(); accueil(5); b = epingle(); dire('fenêtre d’Android', b)
    if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5); x, y = (b[0]+b[2])//2, (b[1]+b[3])//2; b2 = epingle(); b2 and sh(f'input swipe {(b2[0]+b2[2])//2} {(b2[1]+b2[3])//2} {W//2} {H-150} 700')
    time.sleep(3); dire('après fermeture', epingle()); appli(6); photo('revenu_apres_croix'); dire('page', page_ou()); retour(4)
etape2('reel_fenetre_android_fermee', ferme_pip)
def bouton_page():
    """bouton « quitter le plein écran » du Reel, puis page réduite et fermée"""
    reel(); commandes(); N = nodes(); e = noeud('screenRotationButton', N) or noeud('fullScreenButton', N); dire('bouton', e is not None and box(e)); e is not None and tape(box(e), 3); photo('page_reel'); reduire(); time.sleep(3); photo('page_reduite'); dire('page', page_ou(), drapeaux()); fermer()
etape2('reel_page_reduite_fermee', bouton_page)
etape2('reel_tourne', lambda: (reel(), tourne(True), photo('tourne'), tourne(False), photo('redresse'), retour(4)))
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
