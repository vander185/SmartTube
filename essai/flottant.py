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
    if nom and nom.startswith('demo'): n += 1; i.save(f'{O}{n:02d}_{nom}.jpg', quality=93); dire('photo', n, nom); return i
    if nom: n += 1; j = i.copy(); j.thumbnail((430, 950) if i.height > i.width else (950, 430)); j.save(f'{O}{n:02d}_{nom}.jpg', quality=78); dire('photo', n, nom)
    return i
def nodes():
    for _ in range(4):
        sh('rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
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
    v = bords0(i, b)
    if v != 'GHDB' and i and b and b[0] < i.width and b[1] < i.height: i.crop((max(0, b[0] - 40), max(0, b[1] - 40), min(i.width, b[2] + 40), min(i.height, b[3] + 40))).save(f'{O}{n:02d}_detail_{v.replace("?", "x")}.jpg', quality=92)
    return v
def bords0(i, b):
    """le cadre vert de la vidéo d'essai est-il visible des quatre côtés ? (sinon l'image est coupée)"""
    if not i or not b: return 'rien'
    l, t, r, d = b; w = r - l; h = d - t; k = max(3, int(min(w, h) * .018)); vus = ''
    for c, (x, y) in dict(G=(l + k, (t + d) // 2), H=((l + r) // 2, t + k), D=(r - k - 1, (t + d) // 2), B=((l + r) // 2, d - min(k, 5) - 1)).items():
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
def glisse(points, fin=0.0):
    """un doigt posé, déplacé point par point, puis levé (« input swipe » va trop vite pour un téléphone virtuel lent)"""
    c = [f'input motionevent DOWN {points[0][0]} {points[0][1]}'] + [f'input motionevent MOVE {x} {y}' for x, y in points[1:]]
    sh('; '.join(c) + (f'; sleep {fin}' if fin else '') + f'; input motionevent UP {points[-1][0]} {points[-1][1]}')
def reduire():
    """un doigt part du milieu de l'image et descend"""
    x, y = (W // 2, round(H * .18)) if H > W else (round(W * .3), round(H * .25)); f = round(H * .81)
    glisse([(x, y)] + [(x + 4 * k, round(y + (f - y) * z)) for k, z in enumerate((.04, .17, .4, .62, 1), 1)])
def zone():
    """l'image dans la page ouverte"""
    return [100, 150, W - 100, 700] if H > W else [100, 100, round(W * .5), round(H * .45)]
def dialogues():
    """les questions posées au premier lancement"""
    for _ in range(5):
        N = nodes(); T = ' '.join(nz(e.get('text')) for e in N); b = None
        if 'keep android open' in T or 'android 6' in T: b = cherche('OK', N)
        elif 'vérifier les mises à jour' in T: b = cherche('Oui', N)
        else: b = cherche('Attendre', N) or cherche('Wait', N) or cherche('Non merci', N) or cherche('OK', N)
        if not b: return
        tape(b, 1.5); dire('question fermée')
CREE = 0
def creations():
    """combien de fois l'écran de l'appli a été reconstruit depuis le dernier appel, et pourquoi"""
    d = sh("logcat -d -b events | grep -E 'wm_relaunch|wm_on_create_called|wm_create_activity|configuration_changed' | grep -E 'MainActivity|configuration_changed'"); sh('logcat -c -b events')
    L = [x[33:190] for x in d.strip().split('\n') if x.strip()]
    for x in L: dire('     évènement', x)
    for x in sh(f"logcat -d | grep -E 'KMS :|KmsFloating|PlaybackException|Process: {P}'; logcat -c").split('\n'):
        if x.strip(): dire('     journal', x[6:230])
    return sum('wm_on_create' in x for x in L)
def tourne(couche):
    """tourne vraiment le téléphone (capteurs), rotation automatique allumée"""
    global COUCHE
    sh('settings put system accelerometer_rotation 1')
    if couche != COUCHE:
        for _ in range(1 if couche else 3): dire('rotation', run('adb', 'emu', 'rotate').decode().strip()); time.sleep(1.5)
        COUCHE = couche
    time.sleep(6)
COUCHE = False

def propre():
    """l'appli relancée, sans vidéo en cours"""
    sh(f'am force-stop {P}'); appli(14)

def etape(f):
    dire('==', f.__name__, '-', f.__doc__)
    if W and not sh('dumpsys window | grep mCurrentFocus').count(P): dire('devant :', sh('dumpsys window | grep mCurrentFocus').strip()[:150]); dialogues()
    try: f()
    except Exception: ok(False, f'{f.__name__} : {traceback.format_exc()[-400:]}')
    creations()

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
    appli(20); dialogues()
    for c in ('UCSJ4gkVC6NrvII8umztf0Ow', 'UCX6OQ3DkcsbYNE6H8uQQuVA', 'UCsBjURrPoezykLs9EqgamOA'):
        sh(f'am start -a android.intent.action.VIEW -d https://www.youtube.com/channel/{c} {P}'); time.sleep(6)
        if tap('Afficher les infos', 1): tap('TOUJOURS', 8)
        time.sleep(4); tap("S'abonner", 1)
    sh(f'am force-stop {P}'); appli(15); dialogues(); sh('input swipe 540 900 540 1700 300'); time.sleep(35); dialogues()
    i = photo('accueil'); W, H = i.size; sh(f'am force-stop {P}'); time.sleep(1)
    # chaque vidéo d'essai repart de zéro, sinon elle finit au milieu d'une étape
    sh(f"""sed -i 's/name="enable_playback_resume" value="true"/name="enable_playback_resume" value="false"/' /data/data/{P}/shared_prefs/*_preferences.xml"""); dire(sh(f'grep -h enable_playback_resume /data/data/{P}/shared_prefs/*.xml').strip())
    appli(15); dialogues()
    x = sh(f'grep -h minimize_on_exit /data/data/{P}/shared_prefs/*.xml'); ok('popup' in x, f'en quittant l’appli : {x.strip()}')

def page():
    """la page d'une vidéo, avant de la réduire"""
    ouvre(0, 12); e = lecteur(); photo('page'); ok(e[0] == 'PLAYING', f'la vidéo joue dans la page : {e}'); ok(bouge(zone()) > 1.5, "l'image bouge dans la page")

def reduite():
    """glisser la vidéo vers le bas : petite fenêtre, la vidéo continue"""
    film('reduire', lambda: (reduire(), time.sleep(2.5))); b = carte(); i = photo('petite_fenetre'); ok(b, f'petite fenêtre affichée : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière dans la petite fenêtre : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge dans la petite fenêtre : {m}"); ok(b[0] > 0 and b[2] < W and b[3] < H, 'elle est entière dans l’écran')
    ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}')

def liste():
    """la liste derrière défile et reçoit les touchers"""
    b0 = carte(); a = txt(); sh(f'input swipe {W//4} {round(H*.62)} {W//4} {round(H*.29)} 400'); time.sleep(2); c = txt(); photo('liste_defilee'); ok(a != c, 'la liste a défilé'); ok(carte() == b0, 'la petite fenêtre n’a pas bougé')

def deplacer():
    """on la déplace au doigt vers les quatre coins"""
    for nom, (x, y) in dict(haut_gauche=(.23, .21), bas_gauche=(.23, .79), haut_droite=(.77, .21), bas_droite=(.77, .79)).items():
        b = carte()
        if not b: ok(False, 'plus de petite fenêtre'); return
        x *= W; y *= H; X, Y = (b[0]+b[2])//2, (b[1]+b[3])//2; glisse([(X, Y)] + [(round(X + (x - X) * k / 6), round(Y + (y - Y) * k / 6)) for k in range(1, 7)], .2); time.sleep(1.5); c = carte()
        if not c: ok(False, f'{nom} : disparue'); return
        g = (c[0] + c[2]) / 2 < W / 2; h = (c[1] + c[3]) / 2 < H / 2; ok(g == ('gauche' in nom) and h == ('haut' in nom), f'{nom} : {c}'); i = photo(nom); ok(bords(i, c) == 'GHDB', f'{nom} : image entière {bords(i, c)}')

def lancer():
    """lancée vite d'un côté à l'autre : elle se range en face, elle ne se ferme pas"""
    for nom, sens in (('lancee_a_gauche', -1), ('lancee_a_droite', 1)):
        b = carte()
        if not b: ok(False, 'plus de petite fenêtre'); return
        X, Y = (b[0]+b[2])//2, (b[1]+b[3])//2; x = round(W * (.82 if sens > 0 else .18)); sh(f'input swipe {X} {Y} {x} {Y} 160'); time.sleep(2.5); c = carte(); photo(nom)
        ok(c and ((c[0] + c[2]) / 2 > W / 2) == (sens > 0), f'{nom} : {c}')

def pincer():
    """agrandir et rapetisser à deux doigts (option rallumée)"""
    sh(f'am force-stop {P}'); f = sh(f'grep -l kms_floating_video /data/data/{P}/shared_prefs/*.xml').strip().split('\n')[0]
    if f: sh(f"""sed -i 's/name="kms_floating_video" value="false"/name="kms_floating_video" value="true"/' {f}"""); dire(sh(f'grep -h kms_floating {f}').strip())
    propre(); ouvre(0, 11); reduire(); time.sleep(3); ok(carte(), 'option rallumée : petite fenêtre')
    try:
        import uiautomator2 as u2; d = u2.connect(); e = d(description='Agrandir la vidéo'); e.wait(timeout=20)
        def ou(): z = e.info['bounds']; return [z['left'], z['top'], z['right'], z['bottom']]
        b = ou()
    except Exception as x: ok(False, f'pas de geste à deux doigts ici : {x!r}'[:300]); return
    e.pinch_out(percent=90, steps=30); time.sleep(2); c = ou(); i = photo('agrandie_deux_doigts'); ok(c[2] - c[0] > (b[2] - b[0]) * 1.1, f'plus grande : {b} puis {c}'); ok(bords(i, c) == 'GHDB', f'image entière : {bords(i, c)}'); ok(c[0] > 0 and c[2] < W, 'elle reste dans l’écran')
    e.pinch_in(percent=90, steps=30); time.sleep(2); f = ou(); i = photo('rapetissee'); ok(f[2] - f[0] < c[2] - c[0], f'plus petite : {f}'); ok(bords(i, f) == 'GHDB', f'image entière : {bords(i, f)}'); m = bouge(f); ok(m > 1.5, f"l'image bouge : {m}")
    sh(f'am force-stop {P}'); time.sleep(1); appli(12); ouvre(0, 11); e.wait(timeout=2)
    x, y = W // 2, round(H * .18); d.touch.down(x, y); [(d.touch.move(x, round(y + (H * .81 - y) * k / 8)), time.sleep(.05)) for k in range(1, 9)]; d.touch.up(x, round(H * .81)); time.sleep(4); g = ou(); photo('taille_gardee'); ok(abs((g[2] - g[0]) - (f[2] - f[0])) < 8, f'taille gardée après avoir relancé l’appli : {g}')

def boutons():
    """pause, lecture, toucher pour agrandir, retour pour réduire"""
    N = nodes(); b = cherche('Mettre en pause', N) or cherche('Pause', N); ok(b, f'bouton pause : {b}')
    if b: tape(b, 2); ok(lecteur()[0] == 'PAUSED', f'pause : {lecteur()}'); photo('en_pause')
    b = cherche('Lire') or cherche('Lecture'); ok(b, f'bouton lecture : {b}')
    if b: tape(b, 2); ok(lecteur()[0] == 'PLAYING', f'lecture : {lecteur()}')
    c = carte()
    if c: film('agrandir', lambda: (tape(c, 2.5)))
    photo('agrandie'); ok(not carte(), 'la page est rouverte'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}'); m = bouge(zone()); ok(m > 1.5, f"l'image bouge dans la page : {m}")
    retour(); photo('retour_reduit'); ok(carte(), 'le bouton retour réduit la vidéo en petite fenêtre')

def quitter():
    """bouton accueil : fenêtre d'Android, depuis la petite fenêtre puis depuis la page"""
    propre(); ouvre(0, 11); reduire(); time.sleep(3); ok(carte(), 'petite fenêtre dans l’appli')
    for nom in ('petite_fenetre', 'page'):
        if nom == 'page':
            if carte(): tape(carte(), 3)
        accueil(5); b = epingle(); i = photo('hors_appli_depuis_' + nom); ok(b, f'depuis la {nom} : fenêtre au-dessus du téléphone {b}'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}')
        if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
        appli(5); photo('revenu_depuis_' + nom); ok(not epingle(), 'revenu en grand'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}'); m = bouge(zone()); ok(m > 1.5, f"l'image bouge dans la page : {m}")

def ecran_eteint():
    """écran éteint puis rallumé pendant la petite fenêtre"""
    accueil(4); ok(epingle(), 'petite fenêtre ouverte'); sh('svc power stayon false; input keyevent 26'); time.sleep(5); e = lecteur(); ok(e[0] == 'PLAYING', f'écran éteint, le son continue : {e}')
    sh('input keyevent 26'); time.sleep(2); sh('input keyevent 82'); time.sleep(5); b = epingle(); i = photo('ecran_rallume'); ok(b, 'petite fenêtre toujours là')
    if b: m = bouge(b); ok(m > 1.5, f"l'image est revenue : {m}")
    sh('svc power stayon true')

def fermer():
    """croix de la fenêtre d'Android : la vidéo s'arrête"""
    b = epingle()
    if not b: accueil(4); b = epingle()
    if not b: ok(False, 'pas de petite fenêtre à fermer'); return
    sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(.8); c = epingle() or b; sh(f'input tap {c[2]-62} {c[1]+62}'); time.sleep(3); photo('apres_croix'); dire('fermée par la croix :', not epingle())
    if epingle(): c = epingle(); sh(f'input swipe {(c[0]+c[2])//2} {(c[1]+c[3])//2} {W//2} {H-150} 900'); time.sleep(3)
    ok(not epingle(), 'la fenêtre est fermée'); e = lecteur(); ok(e[0] != 'PLAYING', f"la vidéo s'est arrêtée : {e}"); photo('fermee'); appli(4); photo('rouvert_apres_fermeture')

def plein_ecran():
    """plein écran couché, puis accueil, puis retour"""
    sh('settings put system accelerometer_rotation 0'); ouvre(2, 11); sh(f'input tap {W//2} 250; sleep 0.6; input tap {W-60} {round(W*.5625)+75}'); time.sleep(6)
    i = photo('plein_ecran'); ok(i.width > i.height, 'écran couché'); m = bouge([200, 200, i.width - 200, i.height - 200]); ok(m > 1.5, f"l'image bouge : {m}")
    accueil(5); b = epingle(); i = photo('plein_ecran_quitte'); ok(b, f'petite fenêtre : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
    appli(6); i = photo('plein_ecran_revenu'); ok(i.width > i.height, 'toujours en plein écran'); m = bouge([200, 200, i.width - 200, i.height - 200]); ok(m > 1.5, f"l'image bouge : {m}")
    retour(4); photo('plein_ecran_fini'); sh('settings put system user_rotation 0'); time.sleep(2)

def reel():
    """un Reel (vertical), puis accueil, puis retour"""
    ouvre(1, 11); photo('reel'); accueil(5); b = epingle(); i = photo('reel_quitte'); ok(b and b[3] - b[1] > b[2] - b[0], f'petite fenêtre verticale : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
    appli(5); i = photo('reel_revenu'); ok(lecteur()[0] in ('PLAYING', 'PAUSED'), f'{lecteur()}'); retour(3); photo('reel_ferme'); ok(not carte(), 'retour ferme le Reel')

def verticale():
    """une vidéo verticale longue : petite fenêtre verticale"""
    ouvre(3, 11); photo('verticale_page'); reduire(); time.sleep(3); b = carte(); i = photo('verticale_reduite'); ok(b and b[3] - b[1] > b[2] - b[0], f'petite fenêtre verticale : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")

def tourner():
    """téléphone tourné avec la petite fenêtre"""
    ouvre(0, 11); reduire(); time.sleep(3); photo('avant_de_tourner'); tourne(True); b = carte(); i = photo('tourne'); ok((i.width > i.height) == (H > W), 'écran tourné'); ok(b, f'petite fenêtre dans l’autre sens : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
    tourne(False); b = carte(); i = photo('redresse'); ok(b, f'petite fenêtre, téléphone redressé : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")

def tourner_page():
    """page ouverte, on tourne le téléphone : plein écran, puis on le redresse"""
    propre(); ouvre(0, 11)
    tourne(True); i = photo('page_tournee'); ok(i.width > i.height, 'écran couché'); m = bouge([200, 200, i.width - 200, i.height - 200]); ok(m > 1.5, f"l'image bouge : {m}")
    accueil(5); b = epingle(); i = photo('page_tournee_quittee'); ok(b, f'petite fenêtre : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
    appli(6); i = photo('page_tournee_revenue'); m = bouge([200, 200, i.width - 200, i.height - 200]); ok(m > 1.5, f"l'image bouge : {m}")
    tourne(False); i = photo('page_redressee'); ok(i.height > i.width, 'écran debout'); m = bouge(zone()); ok(m > 1.5, f"l'image bouge : {m}")

def page_defilee():
    """page défilée puis bouton retour : l'image entière revient dans la petite fenêtre"""
    propre(); ouvre(0, 11); sh(f'input swipe 300 {H-700} 300 {H-1100} 300'); time.sleep(1.5); photo('page_defilee'); retour(3); b = carte(); i = photo('page_defilee_reduite'); ok(b, f'petite fenêtre : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}')
    if b: tape(b, 3); i = photo('page_defilee_rouverte'); ok(bords(i, [0, epaisseur(i), W, epaisseur(i) + round(W * .5625)]) == 'GHDB', 'image entière dans la page rouverte')

def epaisseur(i):
    """hauteur de la barre d'état : première ligne verte au milieu de l'écran"""
    for y in range(20, 400):
        p = i.getpixel((i.width // 2, y))
        if p[1] > 130 and p[0] < 120 and p[2] < 120: return y
    return 0

def recherche():
    """chercher une vidéo pendant la petite fenêtre : clavier, puis résultats"""
    if not carte(): retour(3)
    b0 = carte(); tap('Rechercher', 3); b = carte(); photo('clavier'); ok(b, f'petite fenêtre au-dessus du clavier : {b}'); sh('input text lofi'); time.sleep(1); sh('input keyevent 66'); time.sleep(8); b = carte(); i = photo('resultats'); ok(b, f'petite fenêtre dans les résultats : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}"); ok(b0 and abs(b[1] - b0[1]) < 6, f'même place que sur l’accueil : {b0} puis {b}')
    retour(2); retour(3); ok(carte(), 'toujours là en revenant sur l’accueil')

def autre_video():
    """toucher une autre vidéo pendant la petite fenêtre"""
    if not carte(): ouvre(0, 11); reduire(); time.sleep(3)
    ouvre(2, 11); i = photo('autre_video'); ok(not carte(), 'la page de l’autre vidéo est ouverte'); m = bouge(zone()); ok(m > 1.5, f"l'image bouge : {m}"); retour(3.5); b = carte(); i = photo('autre_video_reduite'); ok(b, f'« retour » la réduit : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
    ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}')

def reglages():
    """ouvrir les réglages n'ouvre pas la fenêtre d'Android ; la page Personnaliser"""
    propre(); ouvre(0, 11); reduire(); time.sleep(3)
    if not tap('Ouvrir le menu', 2): dire(txt()[:40])
    for _ in range(3):
        if cherche('Paramètres'): break
        sh(f'input swipe 300 {H-600} 300 900 300'); time.sleep(1)
    photo('menu'); tap('Paramètres', 4); photo('reglages'); ok(not epingle(), 'pas de fenêtre d’Android en ouvrant les réglages'); ok(lecteur()[0] == 'PLAYING', f'le son continue : {lecteur()}')
    if tap('Personnaliser', 3):
        photo('personnaliser'); sh(f'input swipe 540 {H-700} 540 700 300'); time.sleep(1); photo('personnaliser2')
        if tap("Quand je quitte l'appli pendant une vidéo", 2): photo('choix_quitter'); retour(1)
        if tap('Petite vidéo flottante', 1): photo('option_coupee')
    retour(2); retour(4); photo('retour_des_reglages'); ok(not carte(), 'option coupée : la petite fenêtre redevient la barre'); ok(lecteur()[0] == 'PLAYING', f'la lecture continue : {lecteur()}')

def file_attente():
    """file d'attente ouverte par-dessus l'image, puis accueil : on voit la vidéo, pas la file"""
    propre(); ouvre(0, 11); z = zone(); x, y = W // 2, (z[1] + z[3]) // 2; b = None
    sh(f'input tap {x} {y - 120}; sleep 0.8; input tap {x} {y}'); time.sleep(2)
    for e in nodes():
        if (e.get('resource-id') or '').endswith('/queueButton'): b = box(e)
    ok(b, f'bouton de la file d’attente : {b}'); dire(lecteur())
    if not b: photo('file_absente'); return
    tape(b, 2.5); photo('file_ouverte')
    if lecteur()[0] != 'PLAYING': sh('input keyevent 126'); time.sleep(2)
    accueil(5); b = epingle(); i = photo('file_quittee'); ok(b, f'petite fenêtre : {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}'); m = bouge(b); ok(m > 1.5, f"l'image bouge : {m}")
    appli(5); photo('file_revenue')

def laquelle(i):
    """quelle vidéo d'essai est affichée dans la page : 0 (fond bleu) ou 2 (fond vert)"""
    z = zone(); p = i.getpixel((round(W * .12), (z[1] + z[3]) // 2 + 60)); return 0 if p[2] > p[1] + 20 else 2 if p[1] > p[2] + 20 else p

def course():
    """beaucoup d'ouvertures à la suite, et des sorties suivies d'un retour rapide"""
    propre(); ouvre(0, 11); reduire(); time.sleep(3)
    for k in range(6):
        v = 0 if k % 2 else 2; ouvre(v, 10); e = lecteur(); i = photo(f'course_{k}'); q = laquelle(i); ok(e[0] == 'PLAYING' and q == v, f'ouverture {k} : vidéo {q} (attendue {v}), {e}'); retour(3.5); b = carte()
        if not b: photo(f'course_{k}_pas_reduite'); dire('écran lu :', txt()[:6]); time.sleep(2); b = carte()
        ok(b, f'réduite : {b}')
    # Android 14 et avant : revenir moins de 0,8 s après être sorti bloque la petite fenêtre du téléphone lui-même (corrigé dans Android 15)
    neuf = int(sh('getprop ro.build.version.sdk') or 0) >= 35; ouvre(3, 11)
    for k in range(12 if neuf else 6):
        d = .3 + .1 * k if neuf else 1 + .25 * k; sh(f"input keyevent 3; sleep {d:.2f}; am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {P}/org.schabi.newpipe.MainActivity"); time.sleep(5.5)
        if not sh('dumpsys window | grep mCurrentFocus').count(P): photo(f'aller_retour_{k}_reste_dehors'); dire(f'aller-retour {k} ({d:.2f} s) : l’accueil du téléphone est resté devant, petite fenêtre : {epingle()}'); appli(5)
        e = lecteur(); i = photo(f'aller_retour_{k}'); ok(e[0] == 'PLAYING' and not epingle(), f'aller-retour {k} ({d:.2f} s) : {e}'); m = bouge(zone()); ok(m > .4, f"l'image bouge : {m}")

def lien():
    """un lien YouTube touché dans une autre appli pendant que la fenêtre d'Android est ouverte"""
    propre(); ouvre(0, 11); accueil(5); ok(epingle(), 'fenêtre d’Android ouverte')
    for k, v in enumerate((2, 0, 2)):
        ouvre(v, 11); e = lecteur(); i = photo(f'lien_{k}'); q = laquelle(i); ok(not epingle() and e[0] == 'PLAYING' and q == v, f'lien {k} : vidéo {q} en grand (attendue {v}), {e}'); m = bouge(zone()); ok(m > 1.5, f"l'image bouge : {m}")
        retour(3.5); b = carte(); photo(f'lien_reduit_{k}'); ok(b and lecteur()[0] == 'PLAYING', f'« retour » la réduit : {b}, {lecteur()}')
        accueil(5); b = epingle(); i = photo(f'lien_quitte_{k}'); ok(b, f'de nouveau dans la petite fenêtre : {b}')
        if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}')

def enquete():
    """ce que fait Android quand un lien est touché pendant la petite fenêtre"""
    for k, v in enumerate((2, 0)):
        propre(); ouvre(0, 11); accueil(5); ok(epingle(), 'fenêtre d’Android ouverte'); sh('logcat -c -b all')
        ouvre(v, 4); photo(f'enquete_{k}')
        open(f'{O}enquete_{k}_evenements.txt', 'w').write(sh("logcat -d -b events | grep -E ' (wm|am|input|ssm|sysui)_' | grep -vE 'am_pss|am_mem|low_memory'")[-60000:])
        open(f'{O}enquete_{k}_journal.txt', 'w').write(sh("logcat -d -b main -b system -b crash | grep -iE 'ActivityTaskManager|ActivityManager|Pip|mediashield|newpipe|MainActivity|Router|AndroidRuntime|WindowManagerShell|Transition'")[-90000:])

def icones():
    """les icônes sous la vidéo sont claires sur le fond sombre, téléphone en mode clair"""
    dire(sh('cmd uimode night').strip()); propre(); ouvre(0, 11); i = photo('icones'); N = nodes()
    for t in ('Ajouter à', 'Arrière-plan', 'Flottant', 'Télécharger'):
        b = cherche(t, N)
        if not b: ok(False, f'{t} : absent'); continue
        h = i.crop((b[0], b[1], b[2], b[1] + round((b[3] - b[1]) * .55))).convert('L').histogram(); clair = sum(h[190:]); noir = sum(h[:12]); ok(clair > 60 and noir < 30, f'{t} : {clair} points clairs, {noir} noirs')

def ancienne_barre():
    """option coupée : l'ancienne barre du bas"""
    propre(); ouvre(0, 11)
    reduire(); time.sleep(3); photo('barre'); ok(not carte(), 'pas de petite fenêtre'); ok(any((e.get('resource-id') or '').endswith('/overlay_layout') for e in nodes()), 'la barre du bas est là')
    accueil(5); b = epingle(); i = photo('accueil_avec_barre'); ok(b, f'depuis la barre : fenêtre au-dessus du téléphone {b}')
    if b: ok(bords(i, b) == 'GHDB', f'image entière : {bords(i, b)}')
    appli(4); photo('barre_revenue')

def jeter():
    """pousser la petite fenêtre hors de l'écran la ferme"""
    ouvre(0, 11); reduire(); time.sleep(3); b = carte(); ok(b, f'petite fenêtre : {b}')
    if b: X, Y = (b[0]+b[2])//2, (b[1]+b[3])//2; glisse([(X, Y), (X + 60, Y), (X + 160, Y), (W - 60, Y), (W - 4, Y)], .2); time.sleep(3); photo('jetee')
    ok(not carte(), 'elle est fermée'); e = lecteur(); ok(e[0] != 'PLAYING', f'la vidéo est arrêtée : {e}')

def demonstration():
    """avec le film KMS, pour les images à montrer"""
    propre(); sh(f"am start -a android.intent.action.VIEW -d 'https://www.youtube.com/watch?v=kmsEssai0zz' {P}"); time.sleep(12); photo('demo_page'); reduire(); time.sleep(2)
    tap('Rechercher', 3); sh('input text lofi'); time.sleep(1); sh('input keyevent 66'); time.sleep(9)
    for k in range(5): photo(f'demo_appli_{k}', 2)
    accueil(4)
    for k in range(3): photo(f'demo_telephone_{k}', 2.5)
    appli(4)

def quitter_retour():
    """bouton retour sur l'accueil de l'appli : la vidéo continue dehors"""
    propre(); ouvre(0, 11); reduire(); time.sleep(3); ok(carte(), 'petite fenêtre dans l’appli')
    for k in range(5):
        retour(3)
        if epingle(): break
        photo(f'retour_{k}')
    b = epingle(); photo('retour_quitte'); ok(b, f'petite fenêtre après le dernier retour : {b}'); appli(5)

def croix():
    """croix de la petite fenêtre de l'appli"""
    ouvre(0, 11); reduire(); time.sleep(3); b = cherche('Fermer'); ok(b, f'croix : {b}')
    if b: tape(b, 3)
    photo('croix'); ok(not carte(), 'la petite fenêtre a disparu'); e = lecteur(); ok(e[0] != 'PLAYING', f'la vidéo est arrêtée : {e}')

SUITE = [preparer, icones, page, reduite, liste, deplacer, lancer, boutons, recherche, autre_video, page_defilee, quitter, ecran_eteint, fermer, lien, course, plein_ecran, reel, verticale, tourner, tourner_page, quitter_retour, croix, jeter, demonstration, file_attente, reglages, ancienne_barre, pincer]
if len(sys.argv) > 2: SUITE = [f for f in SUITE if f.__name__ in sys.argv[2].split(',')]
for f in SUITE: etape(f)
open(O + 'crash.txt', 'w').write(sh('logcat -d -b crash')[-9000:])
open(O + 'log.txt', 'w').write(sh('logcat -d | grep -v AccessibilityNodeInfoDumper | grep -iE "KmsFloating|ExoPlayer|PictureInPicture|AndroidRuntime|Config changes|newpipe" | tail -400')[-30000:])
ok('FATAL' not in open(O + 'crash.txt').read() or P not in open(O + 'crash.txt').read(), "l'appli n'a pas planté")
r = [m for c, m in bilan if not c]; print(f'\n{len(bilan)} contrôles, {len(r)} à revoir'); [print(' ✗', m) for m in r]
