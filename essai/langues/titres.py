# Dans quelle langue YouTube donne-t-il les titres ? Et corpus de vrais titres pour reconnaître la langue : python3 essai/langues/titres.py
import json, urllib.request, sys, time, concurrent.futures as cf
def poste(q, params=None, hl='fr', gl='BE', client='WEB', al=None, ver=None):
    v = ver or {'WEB': '2.20261220.01.00', 'MWEB': '2.20261220.01.00', 'ANDROID': '20.50.40'}[client]
    c = dict(hl=hl, gl=gl, clientName=client, clientVersion=v, originalUrl='https://www.youtube.com', platform='DESKTOP', utcOffsetMinutes=0) if client == 'WEB' else dict(hl=hl, gl=gl, clientName=client, clientVersion=v)
    b = dict(context=dict(client=c, request=dict(internalExperimentFlags=[], useSsl=True), user=dict(lockedSafetyMode=False)), query=q)
    if params: b['params'] = params
    h = {'Content-Type': 'application/json', 'Origin': 'https://www.youtube.com', 'Referer': 'https://www.youtube.com', 'X-YouTube-Client-Name': '1', 'X-YouTube-Client-Version': v, 'Cookie': 'SOCS=CAE=', 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0'}
    if al: h['Accept-Language'] = al
    for k in range(3):
        try: return json.load(urllib.request.urlopen(urllib.request.Request('https://www.youtube.com/youtubei/v1/search?prettyPrint=false', json.dumps(b).encode(), h), timeout=25))
        except Exception as e: x = e; time.sleep(1 + k)
    print('!!', q, x); return {}
def txt(o): return (o or {}).get('simpleText') or ''.join(r.get('text', '') for r in (o or {}).get('runs', []))
def videos(n, out):
    if isinstance(n, list): [videos(x, out) for x in n]
    elif isinstance(n, dict):
        for k, v in n.items():
            if k == 'videoRenderer' and isinstance(v, dict) and v.get('videoId'):
                o = v.get('ownerText') or {}; out.setdefault(v['videoId'], (txt(v.get('title')), txt(o), txt(v.get('viewCountText')), txt(v.get('publishedTimeText')), txt(v.get('lengthText'))))
            elif k == 'shortsLockupViewModel' and isinstance(v, dict):
                i = v.get('onTap', {}).get('innertubeCommand', {}).get('reelWatchEndpoint', {}).get('videoId'); t = v.get('overlayMetadata', {}).get('primaryText', {}).get('content')
                if i and t: out.setdefault(i, (t, '', v.get('overlayMetadata', {}).get('secondaryText', {}).get('content', ''), '', 'short'))
            else: videos(v, out)
    return out
def oembed(i):
    try: d = json.load(urllib.request.urlopen(f'https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v={i}', timeout=20)); return d['title'], d['author_name']
    except Exception as e: return repr(e)[:60], ''
S = 'EgIQCfABAQ%3D%3D'; V = 'EgIQAfABAQ%3D%3D'
if __name__ == '__main__':
    cas = {'fr BE': dict(), 'fr FR': dict(gl='FR'), 'fr-FR FR': dict(hl='fr-FR', gl='FR'), 'fr BE + Accept-Language fr': dict(al='fr-BE, fr;q=0.9'), 'en US': dict(hl='en', gl='US'), 'ar MA': dict(hl='ar', gl='MA'), 'fr MA': dict(gl='MA'), 'MWEB fr BE': dict(client='MWEB'), 'ANDROID fr BE': dict(client='ANDROID')}
    for q, p in (('recette', S), ('recette', V), ('galaxy s26 ultra', V)):
        R = {n: videos(poste(q, p, **a), {}) for n, a in cas.items()}; print(f'\n################ {q} {"Shorts" if p == S else "vidéos"}'); print({n: len(r) for n, r in R.items()})
        ids = list(R['fr BE'])[:14]
        for i in ids:
            o = oembed(i); print(f'\n{i} | ORIGINAL : {o[0]} — {o[1]}')
            for n, r in R.items():
                if i in r: print(f'     {n:28} {r[i]}')
    # corpus
    D = {'fr': ['recette tajine', 'recette facile four', 'gâteau au chocolat', 'cuisine marocaine', 'test samsung galaxy', 'meilleur smartphone 2026', 'tutoriel excel', 'bricolage maison', 'réparer télé', 'intelligence artificielle', 'résumé match ligue 1', 'actualités belgique', 'documentaire animaux', 'humour sketch', 'voiture essai', 'musique rap français', 'histoire de france', 'santé sommeil', 'enfants comptine', 'jeux vidéo gta'],
         'ar': ['طريقة تحضير البسطيلة', 'شهيوات رمضان', 'وصفات سهلة', 'القرآن الكريم', 'سورة البقرة', 'أخبار المغرب', 'مراجعة هاتف سامسونج', 'أفضل هاتف 2026', 'شرح برنامج', 'ملخص مباراة المغرب', 'مسلسل مغربي', 'أناشيد أطفال', 'قصص الأنبياء', 'تعلم الفرنسية', 'سيارات', 'chhiwat maroc', 'kifach nsawb', 'daret lmaghrib', 'recette marocaine choumicha', 'حلويات العيد'],
         'en': ['easy chicken recipe', 'chocolate cake', 'galaxy s26 ultra review', 'best phone 2026', 'how to fix tv', 'ai news', 'football highlights', 'world news today', 'wildlife documentary', 'stand up comedy', 'car review', 'music video', 'home improvement', 'kids songs', 'gta 6 gameplay', 'excel tutorial', 'street food', 'science explained', 'sleep health', 'raspberry pi project'],
         'es': ['receta fácil pollo', 'pastel de chocolate', 'galaxy s26 ultra análisis', 'mejor móvil 2026', 'cómo reparar tv', 'inteligencia artificial noticias', 'resumen partido', 'noticias de hoy', 'documental animales', 'monólogo humor', 'prueba coche', 'canciones infantiles', 'manualidades casa', 'cocina casera', 'historia de españa'],
         'nl': ['recept makkelijk', 'beste telefoon 2026', 'samenvatting wedstrijd', 'klussen in huis', 'nieuws vandaag'], 'de': ['rezept einfach', 'galaxy s26 test', 'nachrichten heute', 'heimwerken'], 'it': ['ricetta facile', 'recensione smartphone', 'notizie oggi'], 'pt': ['receita fácil', 'melhor celular 2026', 'notícias hoje'], 'tr': ['kolay yemek tarifi', 'telefon inceleme', 'son dakika haber'],
         'id': ['resep ayam', 'review hp samsung', 'berita hari ini'], 'hi': ['आसान रेसिपी', 'chicken recipe hindi', 'mobile review hindi'], 'ur': ['آسان ریسیپی', 'urdu news'], 'fa': ['آموزش آشپزی', 'اخبار امروز'], 'ru': ['простой рецепт', 'обзор телефона'], 'pl': ['przepis na obiad', 'recenzja telefonu'], 'ro': ['reteta simpla'], 'vi': ['công thức nấu ăn'], 'ku': ['گۆرانی کوردی'], 'ber': ['tachlhit film', 'film tamazight'], 'tl': ['lutong pinoy recipe'], 'ms': ['resepi ayam'], 'sq': ['receta shqip'], 'so': ['cunto fudud'], 'sw': ['mapishi rahisi'], 'bn': ['রান্না রেসিপি'], 'th': ['สูตรอาหาร'], 'ko': ['간단 요리'], 'ja': ['簡単レシピ'], 'el': ['εύκολη συνταγή'], 'he': ['מתכון קל']}
    def un(l, q, p, court): return [(l, q, court, i, *r) for i, r in videos(poste(q, p, hl='ar' if l == 'ar' else l if l in ('fr', 'en', 'es') else 'en', gl={'fr': 'FR', 'ar': 'MA', 'en': 'US', 'es': 'ES'}.get(l, 'US')), {}).items()]
    with cf.ThreadPoolExecutor(6) as ex: L = [f.result() for f in [ex.submit(un, l, q, p, c) for l, Q in D.items() for q in Q for p, c in ((V, 0), (S, 1))]]
    L = [x for y in L for x in y]; print('\ncorpus :', len(L), 'titres'); open('essai/langues/corpus.tsv', 'w').write('\n'.join('\t'.join(str(c).replace('\t', ' ').replace('\n', ' ') for c in x) for x in L))
