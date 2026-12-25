# Quels mots ajouter à un sujet neutre pour trouver des vidéos en français ou en arabe ?
import sys, os, re, collections; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
T = ['galaxy s26 ultra', 'iphone 18 pro', 'raspberry pi', 'claude opus 5.6', 'tv samsung', 'gta 6', 'chocolate cake', 'ai news', 'real madrid', 'home assistant']
S_ = {'': '', 'en français': ' en français', 'français': ' français', 'test avis': ' test avis', 'بالعربي': ' بالعربي', 'بالعربية': ' بالعربية', 'شرح': ' شرح', 'بالدارجة': ' بالدارجة المغربية'}
with cf.ThreadPoolExecutor(6) as ex: R = {(t, n, p): ex.submit(lambda t=t, s=s, p=p: videos(poste(t + s, p, hl='zu', gl='BE'), {})) for t in T for n, s in S_.items() for p in (V, S)}; R = {k: f.result() for k, f in R.items()}
open('essai/langues/mots.json', 'w').write(json.dumps([[t, n, p, [[i, *x] for i, x in r.items()]] for (t, n, p), r in R.items()], ensure_ascii=False)); print(len(R))
