# KMS Pack sur un appareil virtuel : python3 pack.py <dossier> <mobile|tv> <ancienne.apk> <nouvelle.apk> <page.html> [boitier]
# La page est servie à l'adresse réelle (le navigateur intégré est piloté), les applis sont vraiment téléchargées et installées.
import subprocess, time, re, os, sys, json, base64, urllib.request, traceback
import xml.etree.ElementTree as ET
from PIL import Image
import websocket
O, GENRE, ANCIENNE, NOUVELLE, PAGE = sys.argv[1] + '/', *sys.argv[2:6]; BOITIER = 'boitier' in sys.argv; PUBLIEE = PAGE == 'publiee'
os.makedirs(O, exist_ok=True); P = 'com.kmsdigitals.pack'; bilan = []; n = 0
NOMS = dict(tel=('KMS Tube', 'com.mediashield.tube'), player=('KMS Player', 'com.kmsdigitals.player'), tv=('KMS TV', 'be.mediashield.tv'), adhan=('KMS Athan', 'com.kmsdigitals.adhan'))
ATTENDU = ['player', 'tv', 'adhan'] if GENRE == 'tv' else ['tel', 'player', 'adhan']; EXCLU = 'tel' if GENRE == 'tv' else 'tv'
def run(*a, t=120):
    try: return subprocess.run(a, capture_output=True, timeout=t).stdout
    except Exception as e: return ('ERR ' + str(e)).encode()
def sh(c, t=120): return run('adb', 'shell', c, t=t).decode('utf-8', 'replace')
def dire(*a): print(time.strftime('%H:%M:%S'), *a, flush=True)
def ok(c, m): bilan.append((bool(c), m)); dire('  OK ' if c else '  ✗✗ ', m); return bool(c)
def photo(nom):
    global n
    n += 1; open('/tmp/e.png', 'wb').write(run('adb', 'exec-out', 'screencap', '-p'))
    try: i = Image.open('/tmp/e.png').convert('RGB'); i.thumbnail((520, 1150) if i.height > i.width else (1150, 720)); i.save(f'{O}{n:02d}_{nom}.jpg', quality=82); dire('photo', n, nom)
    except Exception as e: dire('photo ratée', e)
def nodes():
    for _ in range(4):
        sh('rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
        try: return list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        except Exception: time.sleep(1)
    return []
def textes(N=None): return [e.get('text') or e.get('content-desc') for e in (nodes() if N is None else N) if e.get('text') or e.get('content-desc')]
def tape(e, w=2):
    b = list(map(int, re.findall(r'\d+', e.get('bounds')))); sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(w)
def bouton(mots, N): return next((e for m in mots for e in N if (e.get('text') or '').strip().lower() == m.lower()), None)
def devant():
    m = re.search(r'(?:mCurrentFocus|mFocusedApp)=.*? ([\w.]+)/', sh('dumpsys window | grep -E "mCurrentFocus|mFocusedApp"')); return m[1] if m else ''
class Page:
    """le navigateur intégré de KMS Pack"""
    def __init__(s, html=None):
        s.n = 0; s.html = html
        for _ in range(30):
            m = re.findall(r'@(webview_devtools_remote_\d+)', sh('cat /proc/net/unix')); pid = sh(f'pidof {P}').strip()
            m = [x for x in m if x.endswith('_' + pid)]
            if m:
                run('adb', 'forward', 'tcp:9333', 'localabstract:' + m[-1])
                try:
                    L = json.load(urllib.request.urlopen('http://localhost:9333/json', timeout=5)); L = [x for x in L if x.get('type', 'page') == 'page']
                    if L: s.w = websocket.create_connection(L[0]['webSocketDebuggerUrl'], timeout=40, suppress_origin=True); break
                except Exception as e: dire('attente du navigateur', str(e)[:80])
            time.sleep(1.5)
        else: raise Exception('navigateur intégré introuvable')
        if html:  # la nouvelle page, à l'adresse de la page publiée
            s.cmd('Fetch.enable', patterns=[dict(urlPattern='https://vander185.github.io/kms/pack/*', resourceType='Document')]); s.cmd('Page.enable'); s.cmd('Page.reload', ignoreCache=True); s.attend(4)
    def servir(s, m):
        if m.get('method') == 'Fetch.requestPaused':
            s.n += 1; s.w.send(json.dumps(dict(id=s.n, method='Fetch.fulfillRequest', params=dict(requestId=m['params']['requestId'], responseCode=200, responseHeaders=[dict(name='Content-Type', value='text/html; charset=utf-8')], body=base64.b64encode(s.html.encode()).decode()))))
    def attend(s, t):
        f = time.time() + t; s.w.settimeout(.5)
        while time.time() < f:
            try: s.servir(json.loads(s.w.recv()))
            except websocket.WebSocketTimeoutException: pass
        s.w.settimeout(40)
    def cmd(s, m, **p):
        s.n += 1; i = s.n; s.w.send(json.dumps(dict(id=i, method=m, params=p)))
        while True:
            r = json.loads(s.w.recv())
            if r.get('id') == i:
                if 'error' in r: dire('refusé :', m, r['error'])
                return r.get('result', {})
            s.servir(r)
    def js(s, c): return s.cmd('Runtime.evaluate', expression=c, returnByValue=True, awaitPromise=True).get('result', {}).get('value')
    def etat(s): return s.js("""JSON.stringify({adresse: location.href, genre: typeof KIND === 'undefined' ? null : KIND, isTV: window.KMSPackNative && KMSPackNative.isTV(), type: window.KMSPackNative && KMSPackNative.deviceType ? KMSPackNative.deviceType() : null,
      pack: PACK_VERSION, applis: [...document.querySelectorAll('.app h2')].map(e => e.textContent), etats: [...document.querySelectorAll('.app .st')].map(e => e.textContent), tout: document.getElementById('allBtn').textContent, majPack: document.getElementById('packUp').style.display !== 'none', sous: document.querySelector('.sub').textContent, mot: document.getElementById('toast').className ? document.getElementById('toast').textContent : '',
      large: document.documentElement.scrollWidth - innerWidth, taille: innerWidth + 'x' + innerHeight, ecran: devicePixelRatio, pointeurs: ['none', 'coarse', 'fine'].filter(p => matchMedia('(any-pointer:' + p + ')').matches), points: navigator.maxTouchPoints, ua: navigator.userAgent})""")
class Lue:
    """la page lue par l'accessibilité d'Android (images de télé : navigateur intégré non pilotable)"""
    def __init__(s): s.w = s
    def close(s): pass
    def js(s, c): dire('non pilotable :', c[:60])
    def etat(s):
        for _ in range(8):
            T = [t.strip() for t in textes()]
            if any(t.startswith('KMS') for t in T): break
            time.sleep(3)
        A = [t for t in T if t in [v[0] for v in NOMS.values()]]; sous = next((t for t in T if t.startswith('Installe et met')), '')
        return json.dumps(dict(adresse='', genre='tv' if 'pour la télé' in sous else 'mobile' if 'téléphone et tablette' in sous else None, applis=A, etats=[t for t in T if t.startswith(('Installée', 'Pas installée', 'Téléchargement'))], tout=next((t for t in T if t.startswith('Tout ')), ''), majPack='Mettre à jour KMS Pack' in T, sous=sous, mot=next((t for t in T if 'faite pour la télé' in t), ''), large=0), ensure_ascii=False)
PILOTABLE = True; REMPLACE = True  # REMPLACE : le navigateur intégré accepte qu'on lui serve la nouvelle page à l'adresse de l'ancienne
def page(h=None): return Page(h) if PILOTABLE else Lue()
def lancer(w=9): sh(f'am force-stop {P}'); sh(f'am start -n {P}/.MainActivity'); time.sleep(w)
def installees(): L = sh('pm list packages').split(); return [k for k, (_, p) in NOMS.items() if 'package:' + p in L]
def controle(e, quoi, pack=None):
    e = json.loads(e); dire(quoi, json.dumps(e, ensure_ascii=False)); voulu = [NOMS[k][0] for k in ATTENDU]
    ok(e['genre'] == GENRE, f"{quoi} : l'appareil est reconnu ({e['genre']})"); ok(e['applis'] == voulu, f"{quoi} : applis montrées = {e['applis']}")
    ok(NOMS[EXCLU][0] not in ' '.join(e['applis']), f'{quoi} : {NOMS[EXCLU][0]} n’est pas montrée'); ok(e['large'] <= 0, f"{quoi} : rien ne déborde")
    if pack is not None: ok(e['majPack'] == pack, f"{quoi} : bouton « Mettre à jour KMS Pack » {'présent' if pack else 'absent'}")
    return e
html = None if PUBLIEE else open(PAGE, encoding='utf8').read()
def parcours():
    global PILOTABLE, REMPLACE
    PILOTABLE = sh('getprop ro.build.type').strip() != 'user'; REMPLACE = PILOTABLE and int(sh('getprop ro.build.version.sdk').strip()) >= 30; dire('système', sh('getprop ro.build.type').strip(), '| navigateur pilotable :', PILOTABLE, '| page remplaçable :', REMPLACE)
    dire('Android', sh('getprop ro.build.version.release').strip(), sh('getprop ro.product.model').strip(), '|', sh('wm size').strip(), sh('wm density').strip())
    dire('fonctions :', re.findall(r'feature:(\S*(?:touchscreen|telephony|leanback|television|fire_tv|arc|ethernet)\S*)', sh('pm list features')))
    dire('écrans tactiles :', re.findall(r'Device \d+: (.*?)\r?\n(?:.*\n)*?\s+Sources: (.*TOUCHSCREEN.*)', sh('dumpsys input')) or re.findall(r'Sources: (.*)', sh('dumpsys input'))[:8]); dire('batterie :', re.findall(r'present: \w+', sh('dumpsys battery')))
    sh('settings put global package_verifier_enable 0; settings put global package_verifier_user_consent -1')
    # 1. L'appli d'aujourd'hui (1.1.1), avec la nouvelle page
    if ANCIENNE != 'non':
        dire(run('adb', 'install', '-r', ANCIENNE, t=300).decode().strip()); lancer(12)
        try:
            p = page(html if REMPLACE else None); photo('ancienne_appli')
            if REMPLACE or PUBLIEE: controle(p.etat(), 'appli 1.1.1', pack=not PUBLIEE or None)
            else: dire('page publiée, non remplaçable ici :', p.etat())
            p.w.close()
        except Exception as e: photo('ancienne_appli_ratee'); ok(False, f'appli 1.1.1 : {e}')
        if not PUBLIEE: dire(run('adb', 'uninstall', P).decode().strip())  # la clé de signature de l'essai n'est pas la vraie
    # 2. La nouvelle appli, sans internet : la page fournie avec elle
    r = run('adb', 'install', '-r', NOUVELLE, t=300).decode().strip(); dire(r); ok('Success' in r, 'nouvelle appli installée' + (' par-dessus la 1.1.1' if PUBLIEE else '')); dire(sh(f'dumpsys package {P} | grep -E "versionName|versionCode"').split())
    sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
    sh('settings put global http_proxy 127.0.0.1:9'); time.sleep(3); lancer(14)
    try:
        p = page(); photo('sans_internet'); e = controle(p.etat(), 'sans internet', pack=False)
        ok('pour ' in e['sous'] and 'cet appareil' not in e['sous'], f"sans internet : « {e['sous'][:70]} »")
        if PILOTABLE: ok(e['adresse'].startswith('file:'), 'sans internet : page fournie avec l’appli')
        p.w.close()
    except Exception as e: photo('sans_internet_ratee'); dire(devant(), sh(f'pidof {P}'), sh('cat /proc/net/unix | grep -a devtools'), sh('logcat -d | grep -iE "kmsdigitals|chromium.*pack|ActivityTaskManager.*pack"')[-3500:]); ok(False, f'sans internet : {e}')
    sh('settings put global http_proxy :0'); time.sleep(6)
    # 3. La nouvelle appli, avec internet : tout installer, pour de vrai
    if REMPLACE or PUBLIEE: lancer(12)   # sinon : la page fournie avec l'appli reste ouverte, internet est revenu
    p = page(html if REMPLACE else None); photo('nouvelle_appli'); controle(p.etat(), 'appli 1.1.2', pack=False)
    if GENRE == 'mobile' and PILOTABLE:  # l'installation de KMS TV est refusée, même demandée directement
        p.js("KMSPackNative.install('tv', 'https://github.com/vander185/SmartTube/releases/download/latest/KMS_TV_universal.apk')"); time.sleep(3); e = json.loads(p.etat()); photo('kmstv_refusee')
        ok('faite pour la télé' in e['mot'], f"installation de KMS TV refusée : « {e['mot']} »"); time.sleep(3)
    if GENRE == 'tv' and not BOITIER: sh('input keyevent 23')
    else:
        p.js("document.getElementById('allBtn').scrollIntoView({block:'center'})"); time.sleep(2)
        N = nodes(); b = next((x for x in N if (x.get('text') or '').startswith('Tout installer')), None)
        if b is None: dire('bouton non lu par Android, touché par la page', textes(N)[:20]); p.js("document.getElementById('allBtn').click()")
        else: tape(b, 1)
    vus = []; fin = time.time() + 420
    while time.time() < fin:
        N = nodes(); T = textes(N); av = devant()
        if 'packageinstaller' in av or bouton(['Install', 'Installer', 'Update', 'Done', 'OK', 'Open'], N) is not None and P not in av:
            nom = next((x for x in T if x.startswith('KMS')), '?')
            b = bouton(['Install', 'Installer', 'Install anyway', 'Installer quand même', 'Update', 'Mettre à jour'], N)
            if b is not None:
                if nom not in vus: vus.append(nom); photo('installe_' + re.sub(r'\W+', '_', nom))
                tape(b, 4); continue
            b = bouton(['Done', 'Terminé', 'OK'], N)
            if b is not None: dire('fini :', nom, '|', [t for t in T if not t.startswith('KMS')][:4]); tape(b, 3); continue
            b = bouton(['More details', 'Plus de détails', 'Continue', 'Continuer', 'Allow', 'Autoriser'], N)
            if b is not None: dire('question :', T[:8]); tape(b, 2); continue
        if set(installees()) >= set(ATTENDU) and P in av: break
        time.sleep(2)
    I = installees(); dire('installateur ouvert pour :', vus, '| installées :', I); ok(sorted(I) == sorted(ATTENDU), f'« Tout installer » a installé {I}'); ok(EXCLU not in I, f"{NOMS[EXCLU][0]} n'est pas installée"); ok(not any(v.startswith(NOMS[EXCLU][0]) for v in vus), f'{NOMS[EXCLU][0]} jamais proposée')
    for k in ATTENDU:  # pourquoi une appli manque-t-elle ?
        if k not in I:
            u = {'tel': 'https://github.com/vander185/SmartTube/releases/download/mobile-latest/KMS.apk', 'tv': 'https://github.com/vander185/SmartTube/releases/download/latest/KMS_TV_universal.apk', 'player': 'https://vander185.github.io/kms.apk', 'adhan': 'https://vander185.github.io/adhan.apk'}[k]
            run('curl', '-sSL', '-o', '/tmp/manque.apk', u, t=300); q = subprocess.run(['adb', 'install', '-r', '/tmp/manque.apk'], capture_output=True, timeout=300); dire('manque', k, '| installation directe :', (q.stdout + q.stderr).decode('utf-8', 'replace')[-400:], '| place :', sh('df -h /data | tail -1').strip())
    time.sleep(3); e = json.loads(p.etat()); dire(e['etats'], e['tout']); photo('tout_installe'); ok(e['tout'] == 'Tout mettre à jour' and all('Installée' in x for x in e['etats']), 'les trois applis sont affichées comme installées')
    dire('fichiers téléchargés :', sh(f'ls -la /data/data/{P}/cache/apk').split('\n'))
try: parcours()
except Exception:
    traceback.print_exc(file=sys.stdout); ok(False, 'essai interrompu'); photo('interrompu')
    dire('devant :', devant(), '| processus :', sh(f'pidof {P}')); print(sh('logcat -d -b events | grep -E "am_kill|am_proc_died|am_proc_start|wm_finish|wm_destroy|am_crash|am_low|wm_restart|wm_on_" | tail -60')[-7000:]); print(sh('logcat -d | grep -iE "killing|kmsdigitals|has died|lowmemorykiller|sandboxed|WebViewUpdate" | tail -60')[-7000:])
c = sh('logcat -d -b crash'); open(O + 'plantages.txt', 'w').write(c[-6000:]); ok(P not in c, "KMS Pack n'a pas planté")
print(f'\n{len(bilan)} contrôles, {len([1 for c, m in bilan if not c])} à revoir'); [print(' ✗', m) for c, m in bilan if not c]
