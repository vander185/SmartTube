# Comment YouTube écrit les dates et les nombres en zoulou et en azéri, à côté de l'anglais (mêmes vidéos)
import sys, os, re, collections; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
def parcourir(q, p, corps=None, hl='en-GB', point='search'):
    b = dict(context=dict(client=dict(hl=hl, gl='BE', clientName='WEB', clientVersion='2.20261220.01.00', originalUrl='https://www.youtube.com', platform='DESKTOP', utcOffsetMinutes=0)))
    b.update(corps or dict(query=q, params=p) if p else corps or dict(query=q))
    for k in range(3):
        try: return json.load(urllib.request.urlopen(urllib.request.Request(f'https://www.youtube.com/youtubei/v1/{point}?prettyPrint=false', json.dumps(b).encode(), {'Content-Type': 'application/json', 'Origin': 'https://www.youtube.com', 'X-YouTube-Client-Name': '1', 'X-YouTube-Client-Version': '2.20261220.01.00', 'Cookie': 'SOCS=CAE=', 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0'}), timeout=25))
        except Exception as e: x = e; time.sleep(1 + k)
    return {}
def feuilles(n, chemin, out):
    if isinstance(n, dict):
        for k, v in n.items(): feuilles(v, chemin + '.' + k, out)
    elif isinstance(n, list):
        for i, v in enumerate(n): feuilles(v, chemin + f'[{i}]', out)
    elif isinstance(n, str) and len(n) < 90: out[chemin] = n
def blocs(n, out):
    if isinstance(n, list): [blocs(x, out) for x in n]
    elif isinstance(n, dict):
        for k, v in n.items():
            if k in ('videoRenderer', 'gridVideoRenderer', 'lockupViewModel', 'shortsLockupViewModel', 'channelRenderer', 'playlistRenderer', 'reelItemRenderer') and isinstance(v, dict):
                i = v.get('videoId') or v.get('contentId') or v.get('channelId') or v.get('playlistId') or v.get('entityId')
                f = {}; feuilles(v, '', f); f = {c: t for c, t in f.items() if any(x in c.lower() for x in ('viewcount', 'publishedtime', 'metadataparts', 'secondarytext', 'subscribercount', 'videocount', 'badge', 'accessib', 'lengthtext', 'upcoming')) and not any(x in c for x in ('url', 'Url', 'icon', 'tracking', 'style', 'Style', 'command', 'Command', 'endpoint', 'Endpoint'))}
                if i: out[(k, i)] = f
            else: blocs(v, out)
    return out
forme = lambda t: re.sub(r'\d+([.,\u00a0\u202f ]\d+)*', 'N', t).replace('\u00a0', '⍽').replace('\u202f', '⍽')
if __name__ == '__main__':
    RECENT = {'heure': 'EgQIARAB', 'jour': 'EgQIAhAB', 'semaine': 'EgQIAxAB', 'mois': 'EgQIBBAB', 'direct': 'EgJAAQ%3D%3D', 'date': 'CAI%3D', 'tout': None}
    Q = [('news', 'heure'), ('actualités', 'heure'), ('news', 'jour'), ('recette', 'jour'), ('foot', 'semaine'), ('gaming', 'semaine'), ('recette', 'mois'), ('music', 'direct'), ('news', 'direct'), ('cuisine', 'date'), ('mrbeast', 'tout'), ('premiere', 'date'), ('قرآن', 'direct'), ('recette', 'tout'), ('maroc', 'jour')]
    B = [dict(browseId=c, params=p) for c in ('UCX6OQ3DkcsbYNE6H8uQQuVA', 'UCSJ4gkVC6NrvII8umztf0Ow', 'UCXuqSBlHAE6Xw-yeJA0Tunw', 'UCsBjURrPoezykLs9EqgamOA', 'UCBJycsmduvYEL83R_U4JriQ', 'UCCj956IF62FbT7Gouszaj9w') for p in ('EgZ2aWRlb3PyBgQKAjoA', 'EgZzaG9ydHPyBgUKA5oBAA%3D%3D', 'EgdzdHJlYW1z8gYECgJ6AA%3D%3D')]
    HL = ('en-GB', 'zu', 'az')
    with cf.ThreadPoolExecutor(6) as ex:
        F = {(('q',) + q, h): ex.submit(parcourir, q[0], RECENT[q[1]], None, h) for q in Q for h in HL}; F.update({(('b', b['browseId'], b['params']), h): ex.submit(parcourir, '', None, b, h, 'browse') for b in B for h in HL}); R = {k: blocs(f.result(), {}) for k, f in F.items()}
    forme = lambda t: re.sub(r'\d+([.,\u00a0\u202f ]\d+)*', 'N', t).replace('\u00a0', '⍽').replace('\u202f', '⍽')
    for h in ('zu', 'az'):
        M = collections.defaultdict(collections.Counter)
        for (d, l), r in R.items():
            if l != 'en-GB': continue
            for k, f in r.items():
                g = R[(d, h)].get(k)
                if not g: continue
                for c, t in f.items():
                    if c in g and re.search(r'\d|No |LIVE|SHORTS|watching|PREM', t) and not re.search(r'title', c): M[(k[0], re.sub(r'\[\d+\]', '[]', c)[-60:], forme(t))][(g[c] if len(g[c]) < 70 else g[c][:70])] += 1
        print(f'\n################ {h}')
        for (k, c, t), v in sorted(M.items(), key=lambda x: (x[0][0], x[0][1], -sum(x[1].values()))):
            if sum(v.values()) >= 1 and len(t) < 60: print(f'{k[:16]:16} {c[-44:]:44} {t[:46]:46} ← {[x for x, _ in v.most_common(2)]}')

