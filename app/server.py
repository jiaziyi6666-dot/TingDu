"""Loopback-only interface for the desktop app. The separate LAN server is opt-in."""
import sys,os,time,json,secrets,threading,subprocess,webbrowser,urllib.parse,re,mimetypes,shutil,socket
from pathlib import Path
from http.server import ThreadingHTTPServer,BaseHTTPRequestHandler
from store import *
os.chdir(ROOT)
import produce
import updater
updates = updater.Updates()
TOKEN=secrets.token_hex(20)
SITE=ROOT/'site'
PREFIX='/'+TOKEN+'/'
MIME={'.html':'text/html; charset=utf-8','.css':'text/css; charset=utf-8','.js':'text/javascript; charset=utf-8','.json':'application/json; charset=utf-8','.txt':'text/plain; charset=utf-8','.svg':'image/svg+xml','.mp4':'video/mp4','.mp3':'audio/mpeg','.wav':'audio/wav','.png':'image/png'}
HEART=time.monotonic()
class Local(ThreadingHTTPServer):
    daemon_threads=True
    request_queue_size=32
    allow_reuse_address=False
    def get_request(self):
        c,a=super().get_request();c.settimeout(25);return c,a
class Handler(BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(self,*args):pass
    def end_headers(self):
        self.send_header('Referrer-Policy','no-referrer')
        self.send_header('X-Content-Type-Options','nosniff')
        self.send_header('Cache-Control','no-store')
        self.send_header('Content-Security-Policy',"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; media-src 'self' blob:; frame-ancestors 'none'; base-uri 'none'; object-src 'none'")
        self.send_header('Connection','close')
        super().end_headers()
    def route(self):
        global HEART
        if self.headers.get('Host')!=self.server.address:return None
        if self.headers.get('Origin') not in (None,'http://'+self.server.address):return None
        path=urllib.parse.urlsplit(self.path).path
        if not path.startswith(PREFIX):return None
        HEART=time.monotonic()
        return path[len(PREFIX):] or 'index.html'
    def ret(self,data,status=200):
        b=json.dumps(data,separators=(',',':'),ensure_ascii=False).encode()
        self.send_response(status);self.send_header('Content-Type',MIME['.json']);self.send_header('Content-Length',str(len(b)));self.end_headers()
        try:self.wfile.write(b)
        except OSError:pass
    def do_POST(self):
        try:
            r=self.route()
            if not r or not r.startswith('api/') or self.headers.get_content_type()!='application/json':return self.ret({'error':'访问已失效。'},403)
            n=int(self.headers.get('Content-Length','-1'))
            if n<0 or n>24000000:return self.ret({'error':'文件过大。'},413)
            data=json.loads(self.rfile.read(n))
            act=r[4:]
            if act=='update':
                op=data.get('action','status')
                if op=='install' and (produce.info() or getattr(sys.modules.get('pairing'),'wifi',None)):
                    raise ValueError('请等待生成或设备同步完成，再安装更新。')
                result=updates.action(op,updates.dispatch,data)
            elif act=='boot':result=bootstrap()
            elif updates.dispatched:raise ValueError('软件正在重启，请稍候。')
            elif act=='ping':result={'ok':True}
            elif act=='list':result=[summary(v) for v in items()]
            elif act=='item':
                obj=meta(data['id']);obj['text']=(directory(obj['id'])/'text.txt').read_bytes().decode('utf8');result=obj
            elif act=='state':result={'state':merge(data)}
            elif act=='draft':result=draft(data)
            elif act=='parse':result=parse_file(data)
            elif act=='create':
                with GUARD:
                    if updates.dispatched or updates.state["status"]=="preparing":
                        raise ValueError('正在安装新版，请稍后生成。')
                    result=produce.submit(data)
            elif act=='cancel':result=produce.cancel(data['id'])
            elif act=='folder':
                os.startfile(str(directory(data['id']) if data.get('id') else HOME));result={'ok':True}
            elif act.startswith('pair'):
                import pairing
                with GUARD:
                    if act=='pairStart' and (updates.dispatched or updates.state["status"]=="preparing"):
                        raise ValueError('正在安装新版，请稍后同步。')
                    result=pairing.action(act,data)
            else:return self.ret({'error':'未知操作。'},404)
            self.ret(result)
        except Exception as e:self.ret({'error':str(e)[:180] or '操作没有完成。'},400)
    def do_HEAD(self):self.getfile(True)
    def do_GET(self):self.getfile(False)
    def getfile(self,head):
        try:
            r=self.route()
            if not r:return self.send_error(404)
            label=None
            if r in ('index.html','style.css','ui.js','logo.svg','course.json') or re.fullmatch(r'sound/\d{1,4}[ab]\.mp3',r):
                path=SITE/r
                if r.startswith('sound/'):label='英语连读 '+path.name
            elif re.fullmatch(r'files/'+ID+r'/(?:'+FILE+r')',r):
                _,uid,f=r.split('/');path=directory(uid)/f
                label=re.sub(r'[^\w \u4e00-\u9fff-]','',meta(uid)['title'])[:50]+'-'+('快女声' if f.startswith('fast') else '慢男声' if f.startswith('slow') else '原文')+path.suffix
            else:return self.send_error(404)
            if not path.is_file():return self.send_error(404)
            total=path.stat().st_size;start=0;end=total-1;st=200
            rng=self.headers.get('Range','')
            if rng:
                m=re.fullmatch(r'bytes=(\d*)-(\d*)',rng)
                if not m:return self.send_error(416)
                if m[1]:
                    start=int(m[1]);end=min(end,int(m[2] or end))
                else:start=max(0,total-int(m[2]))
                if start>end:return self.send_error(416)
                st=206
            self.send_response(st);self.send_header('Content-Type',MIME.get(path.suffix,'application/octet-stream'))
            if st==206:self.send_header('Content-Range',f'bytes {start}-{end}/{total}')
            self.send_header('Accept-Ranges','bytes')
            self.send_header('Content-Length',str(end+1-start))
            if label and 'download=1' in self.path:self.send_header('Content-Disposition',"attachment; filename*=UTF-8''"+urllib.parse.quote(label))
            self.end_headers()
            if not head:
                with path.open('rb') as f:
                    f.seek(start);left=end-start+1
                    while left>0:
                        b=f.read(min(256*1024,left))
                        if not b:return
                        self.wfile.write(b);left-=len(b)
        except (OSError,ValueError):return

def run():
    srv=Local(('127.0.0.1',0),Handler)
    updates.shutdown=srv.shutdown
    srv.address='127.0.0.1:'+str(srv.server_port)
    url='http://'+srv.address+PREFIX
    if os.environ.get('FLOW_DEBUG'):
        import faulthandler
        global trace_log
        trace_log=(HOME/'trace.txt').open('w',encoding='utf8')
        faulthandler.dump_traceback_later(20,repeat=True,file=trace_log)
    produce.boot()
    control='--pipe' in sys.argv
    if sys.stdout:print(url,flush=True)
    if control:
        def watch():
            try:
                import ctypes,msvcrt
                pipe=ctypes.c_void_p(msvcrt.get_osfhandle(sys.stdin.fileno()))
                ready=ctypes.c_ulong(0)
                while not produce.halt.wait(.25):
                    if not ctypes.windll.kernel32.PeekNamedPipe(pipe,None,0,None,ctypes.byref(ready),None):break
                    if ready.value:break
            finally:produce.halt.set();srv.shutdown()
        threading.Thread(target=watch,daemon=True).start()
    elif '--test' not in sys.argv:webbrowser.open(url)
    if not control:
        def idle():
            while not produce.halt.wait(10):
                if time.monotonic()-HEART>420 and not produce.info() and not updates.active:srv.shutdown();return
        threading.Thread(target=idle,daemon=True).start()
    try:srv.serve_forever(poll_interval=.4)
    finally:
        produce.halt.set();srv.server_close()
        for _ in range(30):
            if not produce.info():break
            time.sleep(.12)
if __name__=='__main__':run()

