# La carte de la chaîne quand on cherche son nom, et le texte de la limite d'âge : anglais, français, zoulou
import sys, os, re, json; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
from formes import parcourir
def cartes(n, out):
    if isinstance(n, list): [cartes(x, out) for x in n]
    elif isinstance(n, dict):
        for k, v in n.items():
            if k == 'channelRenderer': out.append(('CHAÎNE', txt(v.get('title')), txt(v.get('subscriberCountText')), txt(v.get('videoCountText'))))
            elif k in ('playlistRenderer', 'radioRenderer'): out.append((k, txt(v.get('title')) or str(v.get('title'))[:60], v.get('videoCount') or txt(v.get('videoCountText'))))
            elif k == 'lockupViewModel': out.append((v.get('contentType'), v.get('metadata', {}).get('lockupMetadataViewModel', {}).get('title', {}).get('content'), json.dumps(v.get('contentImage'), ensure_ascii=False)[-0:].count('text') and re.findall(r'"text": "([^"]{1,40})"', json.dumps(v.get('contentImage'), ensure_ascii=False))[:2]))
            elif k == 'videoRenderer': out.append(('v', txt(v.get('title'))[:40]))
            elif k in ('shelfRenderer', 'gridShelfViewModel', 'reelShelfRenderer', 'didYouMeanRenderer', 'showingResultsForRenderer', 'universalWatchCardRenderer', 'secondarySearchContainerRenderer', 'backgroundPromoRenderer', 'messageRenderer'): out.append(('[' + k + ']',)); cartes(v, out)
            else: cartes(v, out)
    return out
Q = ['mrbeast', 'lofi', 'choumicha', 'jojol', '01net', 'herve cuisine', 'squeezie', 'bein sports', 'al jazeera', 'marques brownlee', 'قناة الجزيرة', 'cuisine de fatima', 'squeezi', 'mister v']
for q in Q:
    print('\n#########', q)
    for tour in (1, 2):
        for h in ('en-GB', 'fr', 'zu', 'xh', 'sw', 'af'):
            r = poste(q, None, hl=h, gl='BE'); c = cartes(r.get('contents', r), []); print(f'  {tour} {h:6}', [x for x in c if x[0] != 'v'][:7], '| vidéos', sum(x[0] == 'v' for x in c), '| sections', len(r.get('contents', {}).get('twoColumnSearchResultsRenderer', {}).get('primaryContents', {}).get('sectionListRenderer', {}).get('contents', [])))
print('\n===== limite d\'âge')
for i in ('6kLq3WMV1nU', 'Tq92D6wQ1mg', 'HtVdAasjOgU'):
    for h in ('en-GB', 'fr', 'zu'):
        d = json.dumps(parcourir('', None, dict(videoId=i, contentCheckOk=True, racyCheckOk=True), h, 'next'), ensure_ascii=False)
        m = re.search(r'"metadataRowContainer": .{0,900}', d); print(i, h, m and m.group(0))
print('\n===== chaînes fermées, vidéos retirées')
for b in ('UCk1SpWNzOs4MYmr0uICEntg', 'UC0000000000000000000000', 'UCqwUrj10mAEsqezcItqvwEw', 'UCGC2GkVvvkgyyLhpv4bOKmg'):
    for h in ('en-GB', 'zu'):
        d = json.dumps(parcourir('', None, dict(browseId=b), h, 'browse'), ensure_ascii=False); print(b, h, len(d), re.findall(r'"alertRenderer": .{0,260}', d)[:1])
# relance
