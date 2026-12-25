# faux serveur vidéo : /mode/<hls>/<coupe> ; hls=ok|non, coupe=1 : 403 après 1 Mo comme YouTube
import http.server,os,re,time
M={'hls':'ok','coupe':'0'}; L=open('essai/serveur.log','a',buffering=1)
class H(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(s,*a): pass
    def rep(s,c,b=b'',h={}):
        s.send_response(c); [s.send_header(k,v) for k,v in h.items()]; s.send_header('Content-Length',str(h.pop('_n',len(b)) if 0 else len(b))); s.end_headers(); s.wfile.write(b)
    def do_HEAD(s):
        p=re.sub(r'^/r\d+/','/',s.path.split('?')[0]); f='essai/media'+p; ok=os.path.isfile(f); L.write(f'HEAD {p} {ok}\n')
        s.send_response(200 if ok else 404); s.send_header('Content-Length',str(os.path.getsize(f) if ok else 0)); s.send_header('Accept-Ranges','bytes'); s.send_header('Content-Type','video/mp4'); s.end_headers()
    def do_POST(s):
        n=int(s.headers.get('Content-Length') or 0); s.rfile.read(n); s.do_GET()
    def do_GET(s):
        p=re.sub(r'^/r\d+/','/',s.path.split('?')[0])
        if p.startswith('/mode/'): _,_,M['hls'],M['coupe']=p.split('/'); L.write(f'MODE {M}\n'); return s.rep(200)
        r=s.headers.get('Range') or ''; f='essai/media'+p; c=0
        if not p.endswith('.mp4') and M['hls']!='ok': L.write(f'404 {p}\n'); return s.rep(404)
        if not os.path.isfile(f): L.write(f'404 {p}\n'); return s.rep(404)
        d=open(f,'rb').read(); m=re.match(r'bytes=(\d+)-(\d*)',r); a=int(m[1]) if m else 0; b=int(m[2]) if m and m[2] else len(d)-1; b=min(b,len(d)-1)
        if p.endswith('.mp4') and M['coupe']=='1' and a>=1<<20: L.write(f'403 {p} {r}\n'); return s.rep(403)
        L.write(f'{206 if m else 200} {p} {r}\n')
        s.send_response(206 if m else 200); s.send_header('Content-Length',str(b-a+1)); s.send_header('Accept-Ranges','bytes'); s.send_header('Content-Type','video/mp4' if p.endswith('.mp4') else 'application/vnd.apple.mpegurl' if p.endswith('m3u8') else 'video/mp2t')
        if m: s.send_header('Content-Range',f'bytes {a}-{b}/{len(d)}')
        s.end_headers(); e=b+1
        if p.endswith('.mp4') and M['coupe']=='1': e=min(e,1<<20)
        try: s.wfile.write(d[a:e]); 
        except Exception: pass
        if e<b+1: s.close_connection=True
http.server.ThreadingHTTPServer(('0.0.0.0',8123),H).serve_forever()
