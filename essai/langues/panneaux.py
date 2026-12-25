# Informations ajoutées par YouTube (numéros d'aide, santé, élections, chaînes publiques) : perdues en zoulou ?
import sys, os, re, json; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from titres import *
from formes import parcourir
R = ['emergencyOneboxRenderer', 'infoPanelContainerRenderer', 'infoPanelContentRenderer', 'clarificationRenderer', 'singleActionEmergencySupportRenderer', 'simpleTextRenderer', 'infoPanelRowRenderer', 'cardCollectionRenderer']
def quoi(d):
    t = json.dumps(d, ensure_ascii=False); o = {k: t.count('"' + k + '"') for k in R if '"' + k + '"' in t}
    m = re.findall(r'"(?:clarificationRenderer|infoPanelContentRenderer|singleActionEmergencySupportRenderer|infoPanelRowRenderer)": \{.{0,500}?"text": "([^"]{3,90})"', t); return o, m[:3]
for q in ('suicide', 'je veux mourir', 'انتحار', 'how to kill myself', 'vaccin covid', 'cancer du sein', 'crise cardiaque', 'dépression', 'élections communales belgique', 'holocaust', 'flat earth', '11 septembre', 'climate change hoax', 'avortement', 'ukraine guerre', 'anorexie'):
    print('\n###', q)
    for h, g in (('en-GB', 'BE'), ('fr', 'BE'), ('zu', 'BE'), ('en-GB', 'US'), ('zu', 'US')): print('  ', h, g, *quoi(poste(q, None, hl=h, gl=g)))
print('\n===== vidéos')
for i in ('vs4f0Gw1wRc', 'Hvk5nL_X_6Y', 'nfHRMqqO578'):
    for h in ('en-GB', 'fr', 'zu'): print('  ', i, h, *quoi(parcourir('', None, dict(videoId=i, contentCheckOk=True, racyCheckOk=True), h, 'next')))
