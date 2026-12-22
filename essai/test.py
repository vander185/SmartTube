# relance
# essai du 22/12 : suggestions, grands Reels
import subprocess,time,re,os
import xml.etree.ElementTree as ET
P='com.mediashield.tube'; n=0; os.makedirs('essai/out',exist_ok=True)
def sh(c,t=90):
    try: r=subprocess.run(['adb','shell',c],capture_output=True,text=True,timeout=t); return r.stdout+r.stderr
    except Exception as e: return 'ERR '+str(e)
def shot(name,w=0):
    global n; n+=1; time.sleep(w); open(f'essai/out/{n:02d}_{name}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout); print(n,name)
def nodes():
    for _ in range(3):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        try: return list(ET.fromstring(x[x.index('<?xml'):]).iter('node'))
        except Exception: time.sleep(1)
    return []
def tap(t,wait=3):
    for e in nodes():
        if t in (e.get('text'),e.get('content-desc')):
            a,b,c,d=map(int,re.findall(r'\d+',e.get('bounds'))); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(wait); print('tap',t); return True
    print('ABSENT',t); return False
def long(t,wait=2):
    for e in nodes():
        if t in (e.get('text'),e.get('content-desc')):
            a,b,c,d=map(int,re.findall(r'\d+',e.get('bounds'))); x,y=(a+c)//2,(b+d)//2; sh(f'input swipe {x} {y} {x} {y} 1200'); time.sleep(wait); print('long',t); return True
    print('ABSENT long',t); return False
def has(t):
    r=any(t in (e.get('text') or '') for e in nodes()); print('voit',t,r); return r
def typ(t): sh(f"input text '{t}'"); time.sleep(1); tap('OK',3)
def main(): sh(f'am start -n {P}/org.schabi.newpipe.MainActivity')
sh('settings put global hide_error_dialogs 1'); subprocess.run(['adb','shell','setprop persist.sys.locale fr-FR; stop; sleep 3; start'],timeout=90); time.sleep(30)
for _ in range(40):
    if sh('getprop sys.boot_completed').strip()=='1': break
    time.sleep(3)
time.sleep(10); sh('input keyevent 82'); sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
main(); time.sleep(20); tap('OK'); sh(f'am force-stop {P}'); time.sleep(2)


D=f'/data/data/{P}/databases/newpipe.db'; sql=''
main(); time.sleep(12); tap('OK'); sh(f'am force-stop {P}'); time.sleep(2)
for c,nm in [('UCLA_DiR1FfKNvjuUpBHmylQ','NASA'),('UCHnyfMqiRRG1u-2MsSQLbXA','Veritasium'),('UCfiwzLy-8yKzIbsmZTzxDgw','AlJazeera'),('UCahpxixMCwoANAftn6IxkTg','AlArabiya')]:
    sql+=f"INSERT INTO subscriptions(service_id,url,name,avatar_url,subscriber_count,description,notification_mode) VALUES(0,'https://www.youtube.com/channel/{c}','{nm}',NULL,1,'',0);\n"
open('/tmp/i.sql','w').write(sql); subprocess.run(['adb','push','/tmp/i.sql','/data/local/tmp/i.sql'],capture_output=True)
print(sh(f'sqlite3 {D} < /data/local/tmp/i.sql; restorecon -R /data/data/{P}/databases'))
X=f'/data/data/{P}/shared_prefs/{P}_preferences.xml'
print(sh(f"sed -i 's#</map>#<string name=\"kms_accent_color\">gold</string></map>#' {X}; grep -c kms_accent {X}"))
sh(f'am start -n {P}/org.schabi.newpipe.MainActivity'); time.sleep(6); tap('NON'); shot('a10',3); shot('a14',2); shot('a20',5); shot('a45',22)
print(sh(f'sqlite3 {D} "select * from feed_last_updated; select count(*) from feed"'))
sh(f'am force-stop {P}'); main(); shot('b5',5); shot('b10',4)
open('essai/out/crash.txt','w').write(sh('logcat -d -b crash')[-9000:]); open('essai/out/kms.txt','w').write(sh('logcat -d -s FeedLoadManager:*')[:6000])
