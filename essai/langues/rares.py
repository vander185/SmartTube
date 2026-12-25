# Textes rares : vidéos privées ou supprimées d'une playlist, diffusions à venir, mixes, messages d'une chaîne fermée
import sys, os, re, json; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
from formes import parcourir, feuilles
P = []
for q in ('best songs 2012', 'top hits 2015', 'recettes', 'cours maths', 'quran', 'funny videos 2014', 'rap français 2016', 'dessin animé', 'documentaire', 'football highlights 2018', 'minecraft', 'anasheed'):
    P += re.findall(r'"contentId": "(PL[\w-]{16,40})"', json.dumps(poste(q, 'EgIQAw%3D%3D', hl='en-GB')))[:12]
P = list(dict.fromkeys(P)); print(len(P), 'playlists'); vus = {}
def une(p):
    a = json.dumps(parcourir('', None, dict(browseId='VL' + p, params='wgYCCAA%3D'), 'en-GB', 'browse'), ensure_ascii=False)
    if '[Private video]' not in a and '[Deleted video]' not in a: return p, None, None
    return p, a, json.dumps(parcourir('', None, dict(browseId='VL' + p, params='wgYCCAA%3D'), 'zu', 'browse'), ensure_ascii=False)
with cf.ThreadPoolExecutor(6) as ex:
    for p, a, z in ex.map(une, P):
        if not a: continue
        ta = dict(re.findall(r'"videoId": "([\w-]{11})", "thumbnail".{0,900}?"title": \{"runs": \[\{"text": "((?:[^"\\]|\\.)*)"', a)); tz = dict(re.findall(r'"videoId": "([\w-]{11})", "thumbnail".{0,900}?"title": \{"runs": \[\{"text": "((?:[^"\\]|\\.)*)"', z))
        for i, t in ta.items():
            if t.startswith('['): vus[(t, tz.get(i))] = vus.get((t, tz.get(i)), 0) + 1
        la = re.findall(r'"\[[A-Z][a-z]+ [a-z]+\]"', a); lz = re.findall(r'"\[[A-Z][a-z]+ [a-z]+\]"', z); vus[('tous', tuple(sorted(set(la))), tuple(sorted(set(lz))))] = vus.get(('tous', tuple(sorted(set(la))), tuple(sorted(set(lz)))), 0) + 1
for k, v in sorted(vus.items(), key=str): print('  ', v, k)
print('\n===== diffusions à venir'); F = {}
for c in ('UCLA_DiR1FfKNvjuUpBHmylQ', 'UCNye-wNBqNL5ZzHSJj3l8Bg', 'UCSJ4gkVC6NrvII8umztf0Ow', 'UC16niRr50-MSBwiO3YDb3RA', 'UCfiwzLy-8yKzIbsmZTzxDgw', 'UCtI0Hodo5o5dUb67FeUjDeA', 'UCCCPCZNChQdGa9EkATeye4g', 'UCupvZG-5ko_eiXAupbDfxWw', 'UCQfwfsi5VrQ8yKZ-UWmAEFg', 'UChqUTb7kYRX8-EiaN3XFrSQ', 'UCknLrEdhRCp1aegoMqRaCZg', 'UC6uKrU_WqJ1R2HMTY3LIx5Q'):
    for par, nom in (('EgdzdHJlYW1z8gYECgJ6AA%3D%3D', 'directs'), ('EgZ2aWRlb3PyBgQKAjoA', 'vidéos')):
        a, z = {}, {}; feuilles(parcourir('', None, dict(browseId=c, params=par), 'en-GB', 'browse'), '', a); feuilles(parcourir('', None, dict(browseId=c, params=par), 'zu', 'browse'), '', z)
        n = 0
        for k, t in a.items():
            if re.search(r'Scheduled for|Premieres|waiting|Upcoming|Members|premiere|No views|Streamed live|Premiered', str(t)) and k in z and len(str(t)) < 160 and not re.search('ccessib', k): F.setdefault((re.sub(r'\d+', '#', str(t))[:60]), []).append((k[-60:], t, z[k])); n += 1
        print(c, nom, len(a), len(z), n)
for f, L in F.items(): print('  ', len(L), f, '→', [(t, y) for _, t, y in L[:4]], L[0][0])
print('\n===== recherche : à venir'); G = {}
for q in ('live football', 'premiere', 'rocket launch live', 'match en direct ce soir', 'بث مباشر', 'new year live 2027', 'nasa live'):
    for p in (None, 'EgJAAQ%3D%3D', 'EgQIBRAB'):
        a, z = {}, {}; feuilles(parcourir(q, p), '', a); feuilles(parcourir(q, p, hl='zu'), '', z)
        for k, t in list(a.items()) + [(k, t) for k, t in z.items()]:
            if re.search(r'viewCountText|publishedTimeText|upcoming|badge|Badge|thumbnailOverlayTimeStatus', k) and isinstance(t, str) and 2 < len(t) < 60 and not re.search('ccessib|racking|icon', k): G[re.sub(r'\d+', '#', t)] = G.get(re.sub(r'\d+', '#', t), 0) + 1
print(sorted(G.items(), key=lambda x: -x[1])[:150])
