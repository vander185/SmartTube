# Page d'une vidéo (« next ») : ce qui change entre l'anglais et le zoulou
import sys, os, re; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from formes import parcourir, feuilles, blocs, forme
import collections
IDS = ['UGsvfsrP2fo', '0yVOub4EvmU', 'WfVAYkuqzJI', 'nfHRMqqO578', 'QwQsS2stOb0', 'jfKfPfyJRdk', 'o6muwQTMGxY', 'kaex24cztIU']
for i in IDS:
    A, Z = (parcourir('', None, dict(videoId=i, contentCheckOk=True, racyCheckOk=True), h, 'next') for h in ('en-GB', 'zu')); a, z = {}, {}; feuilles(A, '', a); feuilles(Z, '', z)
    print('\n#########', i, len(a), len(z)); vus = set()
    for c, t in a.items():
        if c in z and z[c] != t and not re.search(r'tracking|Tracking|token|Token|serial|params|url|Url|clickT|continuation|entityKey|Endpoint|Key|visitor|Id$|topbar|desktopTopbar|engagementPanels|playerOverlays|commentsEntryPoint', c):
            k = (re.sub(r'\[\d+\]', '[]', c)[-70:], forme(t))
            if k in vus: continue
            vus.add(k); print(f'  {re.sub(r"[[][0-9]+[]]", "[]", c)[-78:]:78} | {t[:60]!r} ← {z[c][:60]!r}')
