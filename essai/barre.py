# La barre du haut passe-t-elle sous l'heure et la batterie après un Reel ? Et « Coller » apparaît-il ? : python3 essai/barre.py <dossier>
import sys, os, time, re
sys.argv = [sys.argv[0], sys.argv[1], 'rien']; exec(open(os.path.dirname(os.path.abspath(__file__)) + '/flottant.py').read().split('\nSUITE = ')[0])
def noeud(i, N=None):
    for e in (N if N is not None else nodes()):
        if e.get('resource-id', '').endswith('/' + i): return e
def barre_etat():
    m = re.search(r'(?:type=statusBars|ITYPE_STATUS_BAR)[^\n]*?frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', sh('dumpsys window | grep -E "statusBars|ITYPE_STATUS_BAR"')); return int(m[4]) if m else 63
def drapeaux():
    d = sh('dumpsys window windows | grep -A40 "MainActivity" | grep -m3 -oE "(vsysui|sysui|fitTypes|fitSides|pfl)=[^ }]*.*"'); return ' '.join(d.split())[:260]
def cherche_page():
    """ouvre la recherche et mesure où est dessinée la barre du haut"""
    N = nodes(); p = noeud('kms_search_pill', N)
    if p is None: dire('barre de recherche de l’accueil absente :', [t for t in txt()][:12]); return None
    tape(box(p), 3); N = nodes(); t = noeud('toolbar', N); return box(t) if t is not None else None
def mesure(nom):
    h = barre_etat(); b = cherche_page(); photo('barre_' + nom); dire('barre d’état jusqu’à', h, '| barre du haut', b, '|', drapeaux()); r = ok(b is not None and b[1] >= h - 4, f'{nom} : la barre de recherche est sous l’heure, pas dessous (haut = {b and b[1]}, barre d’état = {h})')
    return r
def coller(nom):
    """long appui dans le champ vide : « Coller » doit apparaître et marcher"""
    e = noeud('toolbar_search_edit_text')
    if e is None: ok(False, f'{nom} : champ de recherche absent'); return
    sh('input keyevent --longpress 67; input keyevent 123'); sh('for i in $(seq 40); do input keyevent 67; done'); b = box(e); x, y = b[0] + 60, (b[1] + b[3]) // 2
    sh('input text https://youtu.be/LQFPu9L3Ge8'); time.sleep(1); sh(f'input swipe {x+60} {y} {x+60} {y} 900'); time.sleep(1.5); photo('selection_' + nom); T = [nz(t) for t in txt()]; dire('après un appui long sur le texte :', T[:14])
    tout = tap('Tout sélectionner', 1) or tap('Select all', 1); cop = tap('Copier', 1.5) or tap('Copy', 1.5); ok(cop, f'{nom} : « Copier » apparaît')
    sh('input keyevent 123; for i in $(seq 40); do input keyevent 67; done'); time.sleep(1); sh(f'input swipe {x} {y} {x} {y} 900'); time.sleep(1.5); photo('coller_' + nom); T = [nz(t) for t in txt()]; c = tap('Coller', 2) or tap('Paste', 2); ok(c, f'{nom} : « Coller » apparaît dans le champ vide')
    e = noeud('toolbar_search_edit_text'); ok(e is not None and 'LQFPu9L3Ge8' in (e.get('text') or ''), f"{nom} : le lien est collé ({e is not None and e.get('text')})"); photo('colle_' + nom); sh('for i in $(seq 40); do input keyevent 67; done')
def ferme_recherche(): sh('input keyevent 4'); time.sleep(1); retour(2) if noeud('kms_search_pill') is None else None
def propre2(): sh(f'am force-stop {P}'); appli(14); dialogues()
def reel(w=11): ouvre(1, w); dire('lecteur', lecteur()); photo('reel')
def etape2(nom, f):
    dire('=====', nom)
    try: propre2(); f(); mesure(nom); coller(nom)
    except Exception as e: traceback.print_exc(file=sys.stdout); ok(False, f'{nom} : essai interrompu'); photo('interrompu_' + nom)
preparer()
etape2('rien_avant', lambda: None)
etape2('reel_retour', lambda: (reel(), retour(4)))
etape2('reel_commandes_retour', lambda: (reel(), sh(f'input tap {W//2} {int(H*.3)}'), time.sleep(1.2), photo('commandes'), retour(4)))
etape2('reel_reduit_ferme', lambda: (reel(), reduire(), time.sleep(3), photo('reduit'), tap('Fermer', 3) or tap('Fermer la vidéo', 3)))
etape2('reel_reduit', lambda: (reel(), reduire(), time.sleep(3)))
etape2('reel_accueil_revenir', lambda: (reel(), accueil(5), photo('dehors'), appli(6), photo('revenu'), retour(4)))
def ferme_pip():
    reel(); accueil(5); b = epingle(); dire('fenêtre d’Android', b)
    if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5); photo('pip_menu'); sh(f'input tap {b[2]-50} {b[1]+50}'); time.sleep(1); x, y = (b[0]+b[2])//2, (b[1]+b[3])//2; b2 = epingle(); b2 and sh(f'input swipe {x} {y} {W//2} {H-150} 700')
    time.sleep(3); dire('après fermeture', epingle()); appli(6); photo('revenu_apres_croix'); noeud('kms_search_pill') is None and retour(4)
etape2('reel_fenetre_fermee', ferme_pip)
etape2('reel_fini', lambda: (reel(), time.sleep(62), photo('fini'), retour(4)))
etape2('reel_ecran_eteint', lambda: (reel(), sh('input keyevent 223'), time.sleep(4), sh('input keyevent 224; input keyevent 82'), time.sleep(4), photo('rallume'), retour(4)))
etape2('reel_notification', lambda: (reel(), sh('cmd statusbar expand-notifications'), time.sleep(2), photo('volet'), sh('cmd statusbar collapse'), time.sleep(2), retour(4)))
etape2('video_large', lambda: (ouvre(0, 11), retour(4), noeud('kms_search_pill') is None and retour(4)))
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:]); ok(P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
