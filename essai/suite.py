import sqlite3
D=f'/data/data/{P}/databases'
def adb(*a): return subprocess.run(['adb',*a],capture_output=True,text=True)
def base(ecrire=False):
    sh(f'am force-stop {P}'); time.sleep(2)
    for f in ('newpipe.db','newpipe.db-wal','newpipe.db-shm'):
        if os.path.exists('/tmp/'+f): os.remove('/tmp/'+f)
        adb('pull',f'{D}/{f}','/tmp/'+f)
    return sqlite3.connect('/tmp/newpipe.db')
c=base()
print('== base : types', c.execute('select s.stream_type,count(*) from streams s join feed f on f.stream_id=s.uid group by 1').fetchall())
AVANT="select s.stream_type,s.uploader,s.title from streams s join feed f on f.stream_id=s.uid order by s.upload_date is null desc, s.upload_date desc limit 8"
print('== ancien ordre'); [print('  ',r) for r in c.execute(AVANT)]
c.execute("insert or ignore into stream_history(stream_id,access_date,repeat_count) select s.uid, cast(strftime('%s','now') as integer)*1000 - s.uid, 1 from streams s where s.duration>=120 and s.stream_type='VIDEO_STREAM' group by s.uploader limit 5")
print('historique', c.execute('select count(*) from stream_history').fetchall()); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
own=sh(f'stat -c %u:%g {D}/newpipe.db').strip(); sh(f'rm -f {D}/newpipe.db-wal {D}/newpipe.db-shm'); adb('push','/tmp/newpipe.db',f'{D}/newpipe.db'); sh(f'chown {own} {D}/newpipe.db; restorecon {D}/newpipe.db')
main(); time.sleep(60)
def chip(t):
    e=[e for e in nodes() if nz(e.get('text'))==nz(t)]
    if not e: print('ABSENT',t); return
    a,b,cc,d=min(map(box,e),key=lambda x:x[1]); sh(f'input tap {(a+cc)//2} {(b+d)//2}'); time.sleep(4); print('chip',t)
def lire(nom,pages=8):
    vus=[]; 
    for p in range(pages):
        noeuds=nodes()
        for e in noeuds:
            i=(e.get('resource-id') or '').split('/')[-1]
            if i in ('itemVideoTitleView','itemDurationView','itemUploaderView','itemAdditionalDetails','kms_reels_title'):
                v=(i.replace('item','').replace('View',''),e.get('text'))
                if v not in vus[-12:]: vus.append(v)
        if p<3: shot(nom+str(p))
        sh('input swipe 540 1700 540 700 600'); time.sleep(1.5)
    print('==',nom); [print('  ',v) for v in vus]
    print('  directs affiches :',sum(1 for k,t in vus if k=='Duration' and not re.match(r'^[0-9:]+$',t or '')),' durees :',sum(1 for k,t in vus if k=='Duration'),' suggestions :',sum(1 for k,t in vus if 'suggestion' in nz(t)))
def haut():
    for _ in range(14): sh('input swipe 540 700 540 1900 120')
    time.sleep(2)
lire('tous')
sh(f'am force-stop {P}'); main(); time.sleep(15); chip('En direct'); lire('direct',2)
sh(f'am force-stop {P}'); main(); time.sleep(15); chip('Vidéos'); lire('videos',2)
