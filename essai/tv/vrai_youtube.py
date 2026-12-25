# KMS TV Samsung 1.4.0 avec le vrai YouTube : ce que montre « Pour vous », et les suggestions du lecteur avant / après le tri
import subprocess, time, os, json
from playwright.sync_api import sync_playwright
ICI = os.path.dirname(os.path.abspath(__file__)); APP = ICI + '/appli/kms-tv-nouvelle'
HIST = [('Recette de tajine de poulet aux olives', 'Cuisine de Fatima', '12:30'), ('Galaxy S26 Ultra : test complet', 'Tech FR', '14:02'), ('Pastilla au poulet, recette marocaine', 'Choumicha', '9:12'), ('Les 10 astuces du Galaxy S26 Ultra', 'Tech FR', '8:40'), ('Couscous marocain recette traditionnelle', 'Cuisine de Fatima', '15:00'), ('سورة البقرة كاملة - القرآن الكريم', 'Quran TV', '2:01:00'), ('Harira marocaine', 'Choumicha', '7:00')]
hist = [{'id': f'vu{i:09d}', 'title': t, 'channel': c, 'len': l, 'thumb': 'x', 'live': False, 'views': '', 'ago': ''} for i, (t, c, l) in enumerate(HIST)]
s = subprocess.Popen(['python3', '-m', 'http.server', '8131', '-d', APP], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); time.sleep(1)
C = {'access-control-allow-origin': '*', 'access-control-allow-headers': '*'}
def lu(g):
    try: return g.evaluate('window.KMSBoot && KMSBoot.running')
    except Exception: return None
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=['--no-sandbox']); c = b.new_context(viewport={'width': 1920, 'height': 1080}); g = c.new_page(); L = []; Q = []; N = [0]
        g.on('pageerror', lambda e: L.append(str(e)[:300]))
        def r(route):
            q = route.request; u = q.url
            if q.method == 'OPTIONS': return route.fulfill(status=200, headers=C, body='')
            if 'vander185.github.io/kms/tv2/' in u:
                f = ICI + '/tv3/' + u.split('/tv2/')[1].split('?')[0]; return route.fulfill(status=200, headers=C, body=open(f, encoding='utf-8').read()) if os.path.isfile(f) else route.fulfill(status=404, headers=C, body='')
            if 'supabase' in u: return route.abort()
            if 'ytimg.com' in u and '/vi/' in u and N[0] > 60: return route.abort()
            if 'youtube.com' in u or 'ytimg.com' in u:
                if 'youtubei/v1/search' in u: Q.append(json.loads(q.post_data).get('query'))
                h = {k: v for k, v in q.headers.items() if k.lower() not in ('origin', 'referer', 'host', 'sec-fetch-mode', 'sec-fetch-site')}
                try: a = route.fetch(headers=h, timeout=20000)
                except Exception as e: print('réseau', u[:80], str(e)[:80]); return route.abort()
                H = dict(a.headers); H.update(C); N[0] += 1; return route.fulfill(response=a, headers=H)
            return route.continue_() if '127.0.0.1' in u or u.startswith('data:') else route.abort()
        c.route('**/*', r); g.goto('http://127.0.0.1:8131/index.html'); t = time.time()
        while time.time() - t < 40 and lu(g) != '1.4.0': time.sleep(.4)
        print('version', lu(g)); time.sleep(2); g.evaluate("h=>localStorage.setItem('kmstv_hist',JSON.stringify(h))", hist)
        for essai in range(1):
            Q.clear(); g.evaluate("localStorage.removeItem('kmstv_reco')"); g.reload(); time.sleep(6)
            for _ in range(40):
                if not g.evaluate("document.querySelectorAll('#rows .ske').length"): break
                time.sleep(1)
            rows = g.evaluate("[...document.querySelectorAll('#rows .row')].map(r=>[r.querySelector('h2').textContent,[...r.querySelectorAll('.card:not(.ske)')].map(x=>x.querySelector('.t').textContent+'  ['+x.querySelector('.c').textContent+']')])")
            y = [x for x in rows if x[0] == 'Pour vous']; print('\n### essai', essai + 1, '| cherché :', Q[:6]); print('rangées', [(x[0], len(x[1])) for x in rows]); [print('  -', t) for t in (y[0][1] if y else ['AUCUNE RANGÉE'])]
        time.sleep(3); g.keyboard.press('ArrowRight'); time.sleep(.3); g.keyboard.press('ArrowDown'); time.sleep(3); g.screenshot(path=ICI + '/accueil.png')
        for n in range(2):
            it = g.evaluate("n=>JSON.parse(localStorage.getItem('kmstv_reco')||'{}').l[n]", n); print('\n### suggestions à côté de :', it['title'], '|', it['channel'])
            brut = g.evaluate("it=>new Promise(d=>YT.related(it,l=>d(l.map(x=>x.title+'  ['+x.channel+']'))))", it); tri = g.evaluate("it=>new Promise(d=>YT.related(it,l=>App.near(it,l,z=>d(z.map(x=>x.title+'  ['+x.channel+']')))))", it)
            print('avant :', len(brut)); [print('   ', 'x' if t not in tri else ' ', t) for t in brut[:25]]; print('ajoutées :'); [print('    +', t) for t in tri if t not in brut][:15]
        print('erreurs de page :', L, '| réponses de YouTube :', N[0]); c.unroute_all(behavior='ignoreErrors'); b.close()
finally: s.terminate()
