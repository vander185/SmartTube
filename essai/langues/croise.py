# Sujets en français ou en arabe : que trouve-t-on dans l'autre langue ? Et en anglais, en espagnol ?
import sys, os, json; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
FR = ['recette tajine', 'gâteau chocolat', 'bricolage maison', 'résumé match foot', 'pain marocain moelleux', 'test téléphone pliable', 'documentaire animaux', 'pâte feuilletée']
AR = ['شهيوات مغربية', 'طريقة تحضير البسطيلة', 'أخبار المغرب', 'مراجعة هاتف سامسونج', 'سورة البقرة', 'ملخص مباراة', 'وصفات سهلة']
N = ['galaxy s26 ultra', 'raspberry pi', 'iphone 18 pro', 'tajine poulet citron confit', 'choumicha', 'samsung tv']
J = [(t, s, l) for t in FR for s, l in (('', 'fr'), (' بالعربي', 'ar'), (' عربي', 'ar'), (' وصفة', 'ar'), (' in english', 'en'), (' en español', 'es'))] + [(t, s, l) for t in AR for s, l in (('', 'ar'), (' en français', 'fr'), (' français', 'fr'))] + [(t, s, l) for t in N for s, l in (('', None), (' en français', 'fr'), (' بالعربي', 'ar'), (' en español', 'es'), (' in english', 'en'))]
with cf.ThreadPoolExecutor(6) as ex: R = [ex.submit(lambda t=t, s=s, p=p: videos(poste(t + s, p, hl='zu', gl='BE'), {})) for t, s, l in J for p in (V, S)]; R = [r.result() for r in R]
open('essai/langues/croise.json', 'w').write(json.dumps([[t, s, l, k, [[i, *x] for i, x in R[2 * n + k].items()]] for n, (t, s, l) in enumerate(J) for k in (0, 1)], ensure_ascii=False)); print(len(R), [len(r) for r in R][:40])
