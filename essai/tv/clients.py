# Quels « appareils » annoncés à YouTube donnent une vidéo lisible jusqu'au bout, avec l'identité d'une télé (elle ne peut pas la changer) ?
import json, urllib.request, urllib.error, random, string, time
TV = 'Mozilla/5.0 (SMART-TV; LINUX; Tizen 10.0) AppleWebKit/537.36 (KHTML, like Gecko) 130.0.6723.116/10.0 TV Safari/537.36'
VOS = 'com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; BE)'
C = {
 'VISIONOS': (101, dict(clientName='VISIONOS', clientVersion='1.04', clientScreen='WATCH', platform='MOBILE', deviceMake='Apple', deviceModel='RealityDevice17,1', osName='visionOS', osVersion='26.6.0.23O770')),
 'ANDROID_VR': (28, dict(clientName='ANDROID_VR', clientVersion='1.62.27', deviceMake='Oculus', deviceModel='Quest 3', androidSdkVersion=32, osName='Android', osVersion='12L')),
 'IOS': (5, dict(clientName='IOS', clientVersion='20.10.4', deviceMake='Apple', deviceModel='iPhone16,2', osName='iPhone', osVersion='18.3.2.22D82')),
}
def post(url, body, h):
    r = urllib.request.Request(url, json.dumps(body).encode(), {'Content-Type': 'application/json', **h})
    try:
        with urllib.request.urlopen(r, timeout=25) as a: return a.status, json.loads(a.read())
    except urllib.error.HTTPError as e: return e.code, {'erreur': e.read()[:200].decode('utf8', 'replace')}
    except Exception as e: return -1, {'erreur': str(e)[:200]}
def ctx(c, vd=None): return {'client': {**c, 'hl': 'fr', 'gl': 'BE', 'utcOffsetMinutes': 0, **({'visitorData': vd} if vd else {})}, 'request': {'internalExperimentFlags': [], 'useSsl': True}, 'user': {'lockedSafetyMode': False}}
def morceau(u, a, b, ua):
    r = urllib.request.Request(u, headers={'User-Agent': ua, 'Range': f'bytes={a}-{b}'})
    try:
        with urllib.request.urlopen(r, timeout=25) as x: return f'{x.status}:{len(x.read()) // 1024}Ko'
    except urllib.error.HTTPError as e: return str(e.code)
    except Exception as e: return type(e).__name__
def essai(nom, ident, ua, visiteur, gapis, vid):
    n, c = C[ident]; h = {'User-Agent': ua}
    if ua == TV: h.update({'Origin': 'file://', 'X-YouTube-Client-Name': str(n), 'X-YouTube-Client-Version': c['clientVersion']})
    else: h['X-Goog-Api-Format-Version'] = '2'
    vd = None
    if visiteur:
        s, j = post('https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false', {'context': ctx(c)}, h); vd = (j.get('responseContext') or {}).get('visitorData')
        if not vd: print('   ', nom, 'pas de visiteur', s, str(j)[:120])
    cpn = ''.join(random.choices(string.ascii_letters + string.digits + '-_', k=16))
    base = 'https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t=' + ''.join(random.choices(string.ascii_letters + string.digits, k=12)) + '&id=' + vid if gapis else 'https://www.youtube.com/youtubei/v1/player?prettyPrint=false'
    s, j = post(base, {'context': ctx(c, vd), 'videoId': vid, 'cpn': cpn, 'contentCheckOk': True, 'racyCheckOk': True}, h)
    p = j.get('playabilityStatus') or {}; sd = j.get('streamingData') or {}; af = [f for f in sd.get('adaptiveFormats') or [] if f.get('url')]
    print(f'{nom:34} {vid} réponse {s} {p.get("status")} {(p.get("reason") or "")[:60]} | formats {len(af)}/{len(sd.get("adaptiveFormats") or [])} simples {len([f for f in sd.get("formats") or [] if f.get("url")])} hls {bool(sd.get("hlsManifestUrl"))} sabr {bool(sd.get("serverAbrStreamingUrl"))} {str(j.get("erreur") or "")[:80]}')
    vids = sorted([f for f in af if 'video/mp4' in f['mimeType'] and 'avc1' in f['mimeType'] and (f.get('height') or 0) <= 1080], key=lambda f: -(f.get('height') or 0)); auds = [f for f in af if 'audio/mp4' in f['mimeType']]
    for f in vids[:1] + auds[:1]:
        L = int(f.get('contentLength') or 0); u = f['url'] + '&cpn=' + cpn; T = [morceau(u, 0, 1023, TV)] + [morceau(u, a, a + 262143, TV) for a in (0, 1 << 20, 2 << 20, 5 << 20, 10 << 20) if a + 262144 < L] + ([morceau(u, L - 65536, L - 1, TV)] if L > 65536 else [])
        print('      ', f['mimeType'][:32], f.get('height') or '', f'{L >> 20} Mo', 'morceaux lus avec l’identité de la télé :', T, '| client', 'c=' + f['url'].split('&c=')[1].split('&')[0] if '&c=' in f['url'] else '')
    time.sleep(1)
for vid in ('11ZAOMZ4uxA', 'jNQXAC9IVRw', 'aqz-KE-bpKQ'):
    essai('VISIONOS comme KMS Tube', 'VISIONOS', VOS, True, True, vid)
    essai('VISIONOS, identité de la télé', 'VISIONOS', TV, True, True, vid)
    essai('VISIONOS, télé, www', 'VISIONOS', TV, True, False, vid)
    essai('VISIONOS, télé, sans visiteur', 'VISIONOS', TV, False, True, vid)
    essai('ANDROID_VR, télé (actuel)', 'ANDROID_VR', TV, False, False, vid)
    essai('ANDROID_VR, télé + visiteur', 'ANDROID_VR', TV, True, False, vid)
    essai('IOS, télé (actuel)', 'IOS', TV, False, False, vid)
    print()
