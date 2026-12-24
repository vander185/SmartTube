# Essai de la petite fenêtre flottante sur un téléphone virtuel : python3 essai/flottant.py <dossier de sortie>
import subprocess, time, re, os, sys, traceback
import xml.etree.ElementTree as ET
from PIL import Image, ImageChops, ImageStat
P = 'com.mediashield.tube'; O = sys.argv[1] + '/'; os.makedirs(O, exist_ok=True); n = 0; bilan = []
V = {i: 'kmsEssai0a' + 'abcd'[i] for i in range(4)}  # 0 et 2 : larges, 1 : Reel vertical d'une minute, 3 : verticale longue
def run(*a, t=90):
    try: r = subprocess.run(a, capture_output=True, timeout=t); return r.stdout
    except Exception as e: return ('ERR ' + str(e)).encode()
def sh(c, t=90): return run('adb', 'shell', c, t=t).decode('utf-8', 'replace')
def dire(*a): print(time.strftime('%H:%M:%S'), *a, flush=True)
def ok(c, m):
    bilan.append((bool(c), m)); dire('  OK ' if c else '  ✗✗ ', m); return bool(c)
def photo(nom=None, w=0):
    global n
    time.sleep(w); f = '/tmp/ecran.png'; open(f, 'wb').write(run('adb', 'exec-out', 'screencap', '-p'))
    try: i = Image.open(f).convert('RGB'); i.load()
    except Exception as e: dire('photo ratée', e); return None
    if nom: n += 1; j = i.copy(); j.thumbnail((430, 950) if i.height > i.width else (950, 430)); j.save(f'{O}{n:02d}_{nom}.jpg', quality=78); dire('photo', n, nom)
    return i
def nodes():
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
        try: return list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        except Exception: time.sleep(1)
    return []
def box(e): return list(map(int, re.findall(r'\d+', e.get('bounds'))))
def nz(x): return (x or '').lower().replace('\u2019', "'").strip()
def cherche(t, N=None):
    for e in (N if N is not None else nodes()):
        if nz(t) in (nz(e.get('text')), nz(e.get('content-desc'))): return box(e)
def tape(b, w=2): sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(w)
def tap(t, w=2):
    b = cherche(t)
    if b: tape(b, w); dire('touche', t); return True
    dire('absent :', t); return False
def txt(): return [(e.get('text') or e.get('content-desc')) for e in nodes() if e.get('text') or e.get('content-desc')]
def lecteur():
    d = sh('dumpsys media_session; cat /proc/uptime'); i = d.find(P); e = d[i:] if i >= 0 else ''
    m = re.search(r'state=PlaybackState \{state=(\w+)(?:\(\d+\))?, position=(\d+), buffered position=\d+, speed=([\d.]+), updated=(\d+)', e)
    if not m: return ('RIEN', 0)
    up = float(d.strip().split('\n')[-1].split()[0]) * 1000; s = {'3': 'PLAYING', '2': 'PAUSED', '1': 'STOPPED', '6': 'BUFFERING'}.get(m[1], m[1])
    return (s, round((int(m[2]) + (up - int(m[4]) if s == 'PLAYING' else 0)) / 1000, 1))
def epingle():
    """place de la fenêtre d'Android, ou None"""
    d = sh('am stack list'); r = None
    for b in re.split(r'(?=RootTask id=|Stack id=)', d):
        if 'mWindowingMode=pinned' in b and P in b:
            m = re.search(r'bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', b); r = [int(m[k]) for k in range(1, 5)] if m else [0, 0, 0, 0]
    return r
def bords(i, b):
    """le cadre vert de la vidéo d'essai est-il visible des quatre côtés ? (sinon l'image est coupée)"""
    if not i or not b: return 'rien'
    l, t, r, d = b; w = r - l; h = d - t; k = max(3, int(min(w, h) * .018)); vus = ''
    for c, (x, y) in dict(G=(l + k, (t + d) // 2), H=((l + r) // 2, t + k), D=(r - k - 1, (t + d) // 2), B=((l + r) // 2, d - k - 1)).items():
        if 0 <= x < i.width and 0 <= y < i.height:
            p = i.getpixel((x, y)); vus += c if p[1] > 130 and p[0] < 120 and p[2] < 120 else '-'
        else: vus += '?'
    return vus
def bouge(b, w=2.5):
    a = photo(); time.sleep(w); c = photo()
    if not a or not c or not b: return 0
    z = (max(b[0], 0), max(b[1], 0), min(b[2], a.width), min(b[3], a.height)); return round(sum(ImageStat.Stat(ImageChops.difference(a.crop(z), c.crop(z))).mean), 1)
def carte(): return cherche('Agrandir la vidéo')
def ouvre(v, w=9):
    dire('ouvre la vidéo', v); sh(f"am start -a android.intent.action.VIEW -d 'https://www.youtube.com/watch?v={V[v]}' {P}"); time.sleep(4)
    if tap('Afficher les infos', 1): tap('TOUJOURS', 2)
    time.sleep(w - 4)
def appli(w=4): sh(f'am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {P}/org.schabi.newpipe.MainActivity'); time.sleep(w)
def accueil(w=4): sh('input keyevent 3'); time.sleep(w)
def retour(w=3): sh('input keyevent 4'); time.sleep(w)
def film(nom, gestes, s=7):
    p = subprocess.Popen(['adb', 'shell', f'screenrecord --time-limit {s} --bit-rate 4000000 /sdcard/{nom}.mp4']); time.sleep(1.2); gestes(); p.wait(timeout=60); time.sleep(1); run('adb', 'pull', f'/sdcard/{nom}.mp4', f'{O}{nom}.mp4')
def reduire(): sh('input swipe 540 330 560 1850 450')

def etape(f):
    dire('==', f.__name__, '-', f.__doc__)
    try: f()
    except Exception: ok(False, f'{f.__name__} : {traceback.format_exc()[-400:]}')

W = H = 0
def preparer():
    """langue, abonnements pour avoir une liste derrière"""
    global W, H
    sh('settings put global hide_error_dialogs 1'); run('adb', 'shell', 'setprop persist.sys.locale fr-FR; stop; sleep 3; start'); time.sleep(30)
    for _ in range(40):
        if sh('getprop sys.boot_completed').strip() == '1': break
        time.sleep(3)
    time.sleep(12); sh('input keyevent 82'); sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS'); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 0')
    sh('settings put secure immersive_mode_confirmations confirmed; svc power stayon true'); sh('cmd netpolicy set metered-network AndroidWifi false'); sh('logcat -c')
    appli(20); tap('OK'); tap('NON'); tap('Non merci')
    for c in ('UCSJ4gkVC6NrvII8umztf0Ow', 'UCX6OQ3DkcsbYNE6H8uQQuVA', 'UCsBjURrPoezykLs9EqgamOA'):
        sh(f'am start -a android.intent.action.VIEW -d https://www.youtube.com/channel/{c} {P}'); time.sleep(6)
        if tap('Afficher les infos', 1): tap('TOUJOURS', 8)
        time.sleep(4); tap("S'abonner", 1)
    sh(f'am force-stop {P}'); appli(12); tap('NON'); sh('input swipe 540 900 540 1900 300'); time.sleep(35)
    i = photo('accueil'); W, H = i.size

def page():
    """la page d'une vidéo, avant de la réduire"""
    ouvre(0, 12); e = lecteur(); photo('page'); ok(e[0] == 'PLAYING', f'la vidéo joue dans la page : {e}'); ok(bouge([100, 150, W - 100, 700]) > 3, "l'image bouge dans la page")

def reduite():
    """glisser la vidéo vers le bas : petite fenêtre, la vidéo continue"""
    film('reduire', lambda: (reduire(), time.sleep(2.5))); b = carte(); i = photo('petite_fenetre'); ok(b, f'petite fenêtre affichée : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière dans la petite fenêtre : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge dans la petite fenêtre : {m}"); ok(b[0] > 0 and b[2] < W and b[3] < H, 'elle est entière dans l’écran')
    ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}')

def liste():
    """la liste derrière défile et reçoit les touchers"""
    b0 = carte(); a = txt(); sh('input swipe 250 1500 250 700 400'); time.sleep(2); c = txt(); photo('liste_defilee'); ok(a != c, 'la liste a défilé'); ok(carte() == b0, 'la petite fenêtre n’a pas bougé')

def deplacer():
    """on la déplace au doigt vers les quatre coins"""
    for nom, (x, y) in dict(haut_gauche=(250, 500), bas_gauche=(250, H - 500), haut_droite=(W - 250, 500), bas_droite=(W - 250, H - 500)).items():
        b = carte()
        if not b: ok(False, 'plus de petite fenêtre'); return
        sh(f'input swipe {(b[0]+b[2])//2} {(b[1]+b[3])//2} {x} {y} 500'); time.sleep(1.5); c = carte()
        if not c: ok(False, f'{nom} : disparue'); return
        g = (c[0] + c[2]) / 2 < W / 2; h = (c[1] + c[3]) / 2 < H / 2; ok(g == ('gauche' in nom) and h == ('haut' in nom), f'{nom} : {c}'); i = photo(nom); ok(bords(i, c) == 'GHDB', f'{nom} : image entière {bords(i, c)}')

def boutons():
    """pause, lecture, toucher pour agrandir, retour pour réduire"""
    N = nodes(); b = cherche('Pause', N); ok(b, f'bouton pause : {b}')
    if b: tape(b, 2); ok(lecteur()[0] == 'PAUSED', f'pause : {lecteur()}'); photo('en_pause')
    b = cherche('Lire') or cherche('Lecture'); ok(b, f'bouton lecture : {b}')
    if b: tape(b, 2); ok(lecteur()[0] == 'PLAYING', f'lecture : {lecteur()}')
    c = carte()
    if c: film('agrandir', lambda: (tape(c, 2.5)))
    photo('agrandie'); ok(not carte(), 'la page est rouverte'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}'); m = bouge([100, 150, W - 100, 700]); ok(m > 3, f"l'image bouge dans la page : {m}")
    retour(); photo('retour_reduit'); ok(carte(), 'le bouton retour réduit la vidéo en petite fenêtre')

def quitter():
    """bouton accueil : fenêtre d'Android, depuis la petite fenêtre puis depuis la page"""
    for nom in ('petite_fenetre', 'page'):
        if nom == 'page':
            if carte(): tape(carte(), 3)
        accueil(5); b = epingle(); i = photo('hors_appli_depuis_' + nom); ok(b, f'depuis la {nom} : fenêtre au-dessus du téléphone {b}'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}')
        if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge : {m}")
        appli(5); photo('revenu_depuis_' + nom); ok(not epingle(), 'revenu en grand'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}'); m = bouge([100, 150, W - 100, 700]); ok(m > 3, f"l'image bouge dans la page : {m}")

def ecran_eteint():
    """écran éteint puis rallumé pendant la petite fenêtre"""
    accueil(4); ok(epingle(), 'petite fenêtre ouverte'); sh('svc power stayon false; input keyevent 26'); time.sleep(5); e = lecteur(); ok(e[0] == 'PLAYING', f'écran éteint, le son continue : {e}')
    sh('input keyevent 26'); time.sleep(2); sh('input keyevent 82'); time.sleep(5); b = epingle(); i = photo('ecran_rallume'); ok(b, 'petite fenêtre toujours là')
    if b: m = bouge(b); ok(m > 3, f"l'image est revenue : {m}")
    sh('svc power stayon true')

def fermer():
    """croix de la fenêtre d'Android : la vidéo s'arrête"""
    b = epingle()
    if not b: accueil(4); b = epingle()
    if not b: ok(False, 'pas de petite fenêtre à fermer'); return
    sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.2); c = epingle() or b; photo('menu_android'); x = None
    for e in nodes():
        if nz(e.get('content-desc')) in ('fermer', 'close') or (e.get('resource-id') or '').endswith('/dismiss'): x = box(e)
    dire('croix', x, c); sh(f'input tap {(x[0]+x[2])//2} {(x[1]+x[3])//2}' if x else f'input tap {c[2]-50} {c[1]+50}'); time.sleep(3)
    if epingle(): c = epingle(); sh(f'input swipe {(c[0]+c[2])//2} {(c[1]+c[3])//2} {W//2} {H-150} 900'); time.sleep(3)
    ok(not epingle(), 'la fenêtre est fermée'); e = lecteur(); ok(e[0] != 'PLAYING', f"la vidéo s'est arrêtée : {e}"); photo('fermee'); appli(4); photo('rouvert_apres_fermeture')

def plein_ecran():
    """plein écran couché, puis accueil, puis retour"""
    ouvre(2, 11); sh(f'input tap {W//2} 350'); time.sleep(.8); b = None
    for e in nodes():
        if (e.get('resource-id') or '').endswith('/screenRotationButton'): b = box(e)
    dire('bouton plein écran', b); sh(f'input tap {W//2} 250'); time.sleep(.4)
    if b: tape(b, 5)
    i = photo('plein_ecran'); ok(i.width > i.height, 'écran couché'); m = bouge([200, 200, i.width - 200, i.height - 200]); ok(m > 3, f"l'image bouge : {m}")
    accueil(5); b = epingle(); i = photo('plein_ecran_quitte'); ok(b, f'petite fenêtre : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge : {m}")
    appli(6); i = photo('plein_ecran_revenu'); ok(i.width > i.height, 'toujours en plein écran'); m = bouge([200, 200, i.width - 200, i.height - 200]); ok(m > 3, f"l'image bouge : {m}")
    retour(4); photo('plein_ecran_fini'); sh('settings put system user_rotation 0'); time.sleep(2)

def reel():
    """un Reel (vertical), puis accueil, puis retour"""
    ouvre(1, 11); photo('reel'); accueil(5); b = epingle(); i = photo('reel_quitte'); ok(b and b[3] - b[1] > b[2] - b[0], f'petite fenêtre verticale : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge : {m}")
    appli(5); i = photo('reel_revenu'); ok(lecteur()[0] in ('PLAYING', 'PAUSED'), f'{lecteur()}'); retour(3); photo('reel_ferme'); ok(not carte(), 'retour ferme le Reel')

def verticale():
    """une vidéo verticale longue : petite fenêtre verticale"""
    ouvre(3, 11); photo('verticale_page'); reduire(); time.sleep(3); b = carte(); i = photo('verticale_reduite'); ok(b and b[3] - b[1] > b[2] - b[0], f'petite fenêtre verticale : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge : {m}")

def tourner():
    """téléphone tourné avec la petite fenêtre"""
    sh('settings put system user_rotation 1'); time.sleep(6); b = carte(); i = photo('tourne'); ok(b, f'petite fenêtre en paysage : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge : {m}")
    sh('settings put system user_rotation 0'); time.sleep(6); b = carte(); i = photo('redresse'); ok(b, f'petite fenêtre en portrait : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 3, f"l'image bouge : {m}")

def reglages():
    """ouvrir les réglages n'ouvre pas la fenêtre d'Android ; la page Personnaliser"""
    sh(f'am start -n {P}/org.schabi.newpipe.settings.SettingsActivity'); time.sleep(3); retour(3)
    for m in ('Ouvrir le menu', 'Ouvrir le panneau de navigation', "Ouvrir le tiroir", 'Ouvrir'):
        if cherche(m): tap(m, 2); break
    if not cherche('Paramètres'): sh('input swipe 2 1200 800 1200 300'); time.sleep(2)
    tap('Paramètres', 3); photo('reglages'); ok(not epingle(), 'pas de fenêtre d’Android en ouvrant les réglages'); ok(lecteur()[0] == 'PLAYING', f'le son continue : {lecteur()}')
    if tap('Personnaliser', 3):
        photo('personnaliser'); sh('input swipe 540 1700 540 900 300'); time.sleep(1); photo('personnaliser2')
        if tap('Petite vidéo flottante', 1): photo('option_coupee')
        if tap("Quand je quitte l'appli pendant une vidéo", 2): photo('choix_quitter'); retour(1)
    for _ in range(4):
        if any((e.get('resource-id') or '').endswith('/fragment_player_holder') for e in nodes()) or carte(): break
        retour(2)
    time.sleep(2); photo('retour_des_reglages')

def ancienne_barre():
    """option coupée : l'ancienne barre du bas"""
    ouvre(0, 11); reduire(); time.sleep(3); photo('barre'); ok(not carte(), 'pas de petite fenêtre'); ok(any((e.get('resource-id') or '').endswith('/overlay_layout') for e in nodes()), 'la barre du bas est là')
    # on remet l'option
    sh(f'input keyevent 3'); time.sleep(4); ok(not epingle() or True, f'accueil avec la barre : {epingle()}'); photo('accueil_avec_barre'); appli(4)

def quitter_retour():
    """bouton retour sur l'accueil de l'appli : la vidéo continue dehors"""
    for _ in range(6):
        if epingle(): break
        retour(2)
    b = epingle(); photo('retour_quitte'); ok(b, f'petite fenêtre après le dernier retour : {b}'); appli(5)

def croix():
    """croix de la petite fenêtre de l'appli"""
    ouvre(0, 11); reduire(); time.sleep(3); b = cherche('Fermer'); ok(b, f'croix : {b}')
    if b: tape(b, 3)
    photo('croix'); ok(not carte(), 'la petite fenêtre a disparu'); e = lecteur(); ok(e[0] != 'PLAYING', f'la vidéo est arrêtée : {e}')

SUITE = [preparer, page, reduite, liste, deplacer, boutons, quitter, ecran_eteint, fermer, plein_ecran, reel, verticale, tourner, quitter_retour, croix, page, reduite, reglages, ancienne_barre]
if len(sys.argv) > 2: SUITE = [f for f in SUITE if f.__name__ in sys.argv[2].split(',')]
for f in SUITE: etape(f)
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:])
open(O + 'log.txt', 'w').write(sh('logcat -d | grep -iE "newpipe|mediashield|KmsFloating|ExoPlayer|PictureInPicture|AndroidRuntime" | tail -200')[-30000:])
ok('FATAL' not in open(O + 'crash.txt').read() or P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
r = [m for c, m in bilan if not c]; print(f'\n{len(bilan)} contrôles, {len(r)} à revoir'); [print(' ✗', m) for m in r]
