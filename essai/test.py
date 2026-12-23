import subprocess,time,re,os
import xml.etree.ElementTree as ET
P='com.mediashield.tube'; n=0; import sys; V=sys.argv[1]; O='essai/out/'+V+'_'; os.makedirs('essai/out',exist_ok=True)
def sh(c,t=90):
    try: r=subprocess.run(['adb','shell',c],capture_output=True,text=True,timeout=t); return r.stdout+r.stderr
    except Exception as e: return 'ERR '+str(e)
def shot(name,w=0):
    global n; n+=1; time.sleep(w); f=f'{O}{n:02d}_{name}.png'; open(f,'wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout); mini(f); os.remove(f); print(n,name)
def mini(f):
    from PIL import Image
    try: i=Image.open(f).convert('RGB'); i.thumbnail((400,900)); i.save(f[:-3]+'jpg',quality=70)
    except Exception as e: print('image',e)
def nodes():
    for _ in range(3):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        try: return list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        except Exception: time.sleep(1)
    return []
def box(e): return list(map(int,re.findall(r'\d+',e.get('bounds'))))
def nz(x): return (x or '').lower().replace('\u2019',"'")
def tap(t,wait=3):
    for e in nodes():
        if nz(t) in (nz(e.get('text')),nz(e.get('content-desc'))):
            a,b,c,d=box(e); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(wait); print('tap',t); return True
    print('ABSENT',t); return False
def ids(i): return [e for e in nodes() if (e.get('resource-id') or '').endswith('/'+i)]
def txt(): return [(e.get('text') or e.get('content-desc')) for e in nodes() if e.get('text') or e.get('content-desc')]
def st():
    d=sh('dumpsys media_session; cat /proc/uptime'); i=d.find(P); e=d[i:] if i>=0 else ''
    m=re.search(r'state=PlaybackState \{state=(\w+)(?:\(\d+\))?, position=(\d+), buffered position=\d+, speed=([\d.]+), updated=(\d+)',e); t=re.search(r'description=([^\n]{0,60})',e)
    up=float(d.strip().split('\n')[-1].split()[0])*1000
    if not m: return ('rien',e[:0])
    x=int(m[2])+(up-int(m[4]) if m[1]=='PLAYING' else 0)
    return (m[1],'%.1fs'%(x/1000),t and t[1][:20])
def main(): sh(f'am start -n {P}/org.schabi.newpipe.MainActivity')
if V=='avant':
    sh('settings put global hide_error_dialogs 1'); subprocess.run(['adb','shell','setprop persist.sys.locale fr-FR; stop; sleep 3; start'],timeout=90); time.sleep(30)
    for _ in range(40):
        if sh('getprop sys.boot_completed').strip()=='1': break
        time.sleep(3)
    time.sleep(10); sh('input keyevent 82'); sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS'); sh('settings put system accelerometer_rotation 0')
sh('settings put secure immersive_mode_confirmations confirmed'); sh('logcat -c'); sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS'); sh('settings put system accelerometer_rotation 0'); sh('cmd netpolicy set metered-network AndroidWifi false')
main(); time.sleep(20); tap('OK'); tap('NON')
for c in ('UCCCPCZNChQdGa9EkATeye5g','UCSJ4gkVC6NrvII8umztf0Ow','UCX6OQ3DkcsbYNE6H8uQQuVA','UCsBjURrPoezykLs9EqgamOA'):
    sh(f'am start -a android.intent.action.VIEW -d https://www.youtube.com/channel/{c} {P}'); time.sleep(6)
    tap('Afficher les infos',1) and tap('TOUJOURS',12); time.sleep(6)
    if not tap("S'abonner"): print(txt()[:30])
shot('chaine')
sh(f'am force-stop {P}'); main(); time.sleep(12); tap('NON'); shot('accueil'); sh('input swipe 540 900 540 1900 300'); time.sleep(45); shot('accueil2')
exec(open('essai/suite.py').read())
open(O+'crash.txt','w').write(sh('logcat -d -b crash')[-9000:])
open(O+'log.txt','w').write(sh('logcat -d | grep -iE "newpipe|mediashield|ExoPlayer|PlaybackException" | tail -150')[-30000:])
