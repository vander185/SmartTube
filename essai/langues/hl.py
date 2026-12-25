# Quelle langue demander à YouTube pour avoir les titres d'origine, avec des nombres et des dates lisibles par l'appli ?
import sys, os, collections; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
HL = ['en-GB', 'fr', 'ar', 'nl', 'is', 'zu', 'sw', 'eu', 'af', 'fil', 'eo', 'la', 'xx', 'zxx', 'und', '', 'mt', 'cy', 'ga', 'en-XA', 'en-ZZ', 'yi', 'ht', 'C']
Q = [('recette', S, 'BE'), ('recette', V, 'BE'), ('galaxy s26 ultra', V, 'BE'), ('طريقة تحضير البسطيلة', V, 'BE'), ('chhiwat', S, 'BE'), ('mrbeast', V, 'BE'), ('astuce bricolage', S, 'BE'), ('iphone 18', S, 'BE')]
with cf.ThreadPoolExecutor(6) as ex: R = {(q, p, h): f for q, p, g in Q for h in HL for f in [ex.submit(lambda q=q, p=p, g=g, h=h: videos(poste(q, p, hl=h, gl=g), {}))]}; R = {k: f.result() for k, f in R.items()}
ids = {i for r in R.values() for i in r}; print(len(ids), 'vidéos')
with cf.ThreadPoolExecutor(8) as ex: O = dict(zip(ids, ex.map(oembed, ids)))
O = {i: o[0] for i, o in O.items() if not o[0].startswith('<') and 'Error' not in o[0]}; print(len(O), 'titres d’origine connus')
net = lambda t: ' '.join(t.split())
for h in HL:
    n = b = 0; ch = []; ex_ = []
    for q, p, g in Q:
        for i, x in R[(q, p, h)].items():
            if i in O:
                n += 1; e = net(x[0]) == net(O[i]); b += e
                if not e and len(ch) < 4: ch.append((x[0][:70], O[i][:70]))
            if len(ex_) < 5 and x[2]: ex_.append(x[2:])
    print(f'\nhl={h!r:8} titres d’origine {b}/{n} ; résultats {[len(R[(q, p, h)]) for q, p, g in Q]}'); print('     exemples', ex_[:3]); s = [x[2:] for x in R[("recette", S, h)].values()][:3]; print('     Reels', s); [print('     changé :', a, ' <<<', o) for a, o in ch]
# mêmes vidéos trouvées ?
for q, p, g in Q: print(q, 'S' if p == S else 'V', {h: len(set(R[(q, p, h)]) & set(R[(q, p, 'fr')])) for h in HL})
