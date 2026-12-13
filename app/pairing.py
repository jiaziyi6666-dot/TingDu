"""On-demand private-network exchange. Connection confirmation is bound to the TLS certificate and client nonce."""
from store import *
import socket,ipaddress,tempfile,ssl,secrets,datetime,contextlib
from http.server import ThreadingHTTPServer,BaseHTTPRequestHandler
from cryptography import x509
from cryptography.hazmat.primitives import hashes,serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.x509.oid import NameOID
from pathlib import Path
import produce
test=os.environ.get('FLOW_PAIR_TEST')=='loopback'
private=[ipaddress.ip_network(t) for t in ['10.0.0.0/8','192.168.0.0/16','172.16.0.0/12']]
def allowed(host):
    try:return any(ipaddress.ip_address(host) in n for n in private) or (test and host=='127.0.0.1')
    except ValueError:return False
def ips():
    if test:return ['127.0.0.1']
    hosts=[]
    try:
        for ad in socket.getaddrinfo(socket.gethostname(),None,socket.AF_INET):
            v=ad[4][0]
            if allowed(v) and v not in hosts:hosts.append(v)
    except OSError:pass
    return sorted(hosts,key=lambda s:0 if s.startswith('192.168.') else 1)
def cert(addr):
    key=ec.generate_private_key(ec.SECP256R1())
    name=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,'Tingdu Local Pair')])
    t=datetime.datetime.now(datetime.timezone.utc)
    c=(x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key())
        .serial_number(x509.random_serial_number()).not_valid_before(t-datetime.timedelta(days=1)).not_valid_after(t+datetime.timedelta(days=2))
        .add_extension(x509.SubjectAlternativeName([x509.IPAddress(ipaddress.ip_address(addr))]),False)
        .sign(key,hashes.SHA256()))
    ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);ctx.minimum_version=ssl.TLSVersion.TLSv1_2
    with tempfile.TemporaryDirectory(dir=HOME) as tmp:
        pem=Path(tmp)/'tls.pem'
        pem.write_bytes(c.public_bytes(serialization.Encoding.PEM)+key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
        ctx.load_cert_chain(str(pem))
    return ctx,c.public_bytes(serialization.Encoding.DER)
def summary_bits(m):
    mask=0
    for name,bit in [('fast',1),('slow',4)]:
        if name in m['clips']:mask|=bit|(bit*2 if m['clips'][name].get('video') else 0)
    return mask
def manifest():
    return {v['id']:summary_bits(v) for v in items() if v['status']=='ready'}
def files(m):
    names=['text.txt','meta.json']
    for name,c in m['clips'].items():
        if name not in ('fast','slow') or c['audio'] not in (name+'.mp3',name+'.wav'):raise ValueError('音频格式不受支持。')
        names.append(c['audio'])
        if c.get('video'):names.append(name+'.mp4')
    return names
def make_zip(uid,dst):
    m=meta(uid)
    if m['status']!='ready':raise ValueError('作品还在生成中。')
    with zipfile.ZipFile(dst,'w',zipfile.ZIP_STORED) as z:
        for f in files(m):z.write(directory(uid)/f,f)
def good_meta(m,uid):
    if m.get('id')!=uid or m.get('status')!='ready' or not isinstance(m.get('title'),str) or not isinstance(m.get('created'),int) or not 1<=len(m.get('clips',{}))<=2:return False
    if not set(m['want'])<=set(('fast','slow')):return False
    for k,v in m['clips'].items():
        if not 0<v['duration']<21600 or not 1<=len(v['parts'])<=5000:return False
        for s in v['parts']:
            if not isinstance(s['text'],str) or not s['words'] or len(s['words'])>120:return False
            if not all(type(a)==str and type(b) in (int,float) and type(c) in (int,float) for a,b,c in s['words']):return False
    return True
def import_zip(uid,source):
    d=directory(uid)
    with zipfile.ZipFile(source) as z:
        if len(z.namelist())>6 or z.getinfo('meta.json').file_size>12000000 or z.getinfo('text.txt').file_size>600000:raise ValueError('无效的作品大小')
        m=json.loads(z.read('meta.json'))
        if not good_meta(m,uid) or sorted(files(m))!=sorted(z.namelist()):raise ValueError('传输不完整，请重试。')
        if sum(v.file_size for v in z.infolist())>2147483648:raise ValueError('文件过大。')
        with tempfile.TemporaryDirectory(dir=HOME) as tmp:
            tmp=Path(tmp)
            for f in files(m):
                if f=='meta.json':continue
                with z.open(f) as a,(tmp/f).open('wb') as b:shutil.copyfileobj(a,b,262144)
            (tmp/'text.txt').read_bytes().decode('utf8')
            with GUARD:
                old=read(d/'meta.json')
                if old:
                    if old['status']!='ready' or (d/'text.txt').read_bytes()!=(tmp/'text.txt').read_bytes():raise ValueError('同名记录冲突，已保留原作。')
                    for v,c in old['clips'].items():
                        if v not in m['clips'] or c.get('video') or not m['clips'][v].get('video'):
                            m['clips'][v]=c
                            for name in (c['audio'],v+'.mp4'):
                                if (tmp/name).exists():(tmp/name).unlink()
                    m['want']=list(m['clips']);m['updated']=now()
                d.mkdir(exist_ok=True)
                for f in files(m):
                    if (tmp/f).is_file():os.replace(tmp/f,d/f)
                write(d/'meta.json',m)
class Wifi(ThreadingHTTPServer):
    daemon_threads=True
    allow_reuse_address=False
    def __init__(self,ip,port):
        self.tls,self.der=cert(ip)
        self.ip=ip;self.until=time.monotonic()+240;self.lock=threading.RLock()
        self.nonce=None;self.peer=None;self.pin=None;self.permitted=False;self.active=True
        self.token=secrets.token_hex(32)
        super().__init__((ip,port),API)
    def process_request_thread(self,request,client_address):
        request.settimeout(45)
        try:
            if not allowed(client_address[0]):return
            with self.tls.wrap_socket(request,server_side=True) as conn:self.finish_request(conn,client_address)
        except (ValueError,ConnectionError,OSError,ssl.SSLError):pass
        finally:self.shutdown_request(request)
class API(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def senddata(self,d,st=200):
        buf=json.dumps(d,ensure_ascii=False,separators=(',',':')).encode()
        self.send_response(st);self.send_header('Content-Type','application/json; charset=utf-8');self.send_header('Content-Length',str(len(buf)));self.end_headers();self.wfile.write(buf)
    def do_POST(self):
        s=self.server;path=self.path;ip=self.client_address[0]
        try:
            if not s.active or time.monotonic()>s.until or self.headers.get('Origin'):return self.senddata({'error':'请重新配对。'},403)
            size=int(self.headers.get('Content-Length',-1))
            if size<0 or size>(2147483648 if path.startswith('/push/') else 4000000 if path=='/merge' else 2048):return self.senddata({'error':'数据量超出单次传输范围。'},413)
            if path=='/hello':
                nonce=json.loads(self.rfile.read(size))['nonce']
                if not re.fullmatch('[0-9a-f]{64}',nonce):raise ValueError()
                with s.lock:
                    if s.nonce is None:
                        s.nonce=nonce;s.peer=ip
                        digest=hashlib.sha256(s.der+nonce.encode('ascii')).hexdigest()
                        s.pin=f'{int(digest[:8],16)%1000000:06}'
                    if s.nonce!=nonce or ip!=s.peer:return self.senddata({'error':'另一台手机正在连接。'},409)
                    self.senddata({'ok':True,'access':s.token if s.permitted else ''})
                return
            if not s.permitted or ip!=s.peer or not secrets.compare_digest(self.headers.get('X-Tingdu',''),s.token):
                return self.senddata({'error':'请先在电脑上确认配对。'},403)
            s.until=time.monotonic()+600
            if path=='/merge':
                d=json.loads(self.rfile.read(size));return self.senddata(dict(state=merge(d['state']),works=manifest()))
            if path=='/done':
                done=json.loads(self.rfile.read(size))
                self.senddata({'ok':True})
                finish(s,'已同步收藏与进度，收到 %d 篇，发出 %d 篇。'%(int(done.get('sent',0)),int(done.get('received',0))))
                return
            if not re.fullmatch(r'/(?:pull|push)/'+ID,path):return self.senddata({},404)
            uid=path.split('/')[-1]
            with tempfile.TemporaryDirectory(dir=HOME) as td:
                z=Path(td)/'project.zip'
                if path.startswith('/pull/'):
                    make_zip(uid,z);self.send_response(200)
                    self.send_header('Content-Type','application/zip')
                    self.send_header('Content-Length',str(z.stat().st_size));self.end_headers()
                    with z.open('rb') as f:shutil.copyfileobj(f,self.wfile,262144)
                else:
                    with z.open('wb') as f:
                        while size:
                            if not s.active:raise ValueError()
                            b=self.rfile.read(min(262144,size))
                            if not b:raise ValueError()
                            f.write(b);size-=len(b)
                    import_zip(uid,z);self.senddata({'ok':True})
        except (KeyError,TypeError,ValueError,OSError,zipfile.BadZipFile,RuntimeError,OverflowError):
            self.senddata({'error':'传输中断，请确认两端有足够空间后重试。'},400)

wifi=None
status={}
LOCK=threading.RLock()
def finish(s,msg):
    global wifi,status
    with LOCK:
        if s is not wifi:return
        s.active=False
        status={'status':'done' if msg else 'off','message':msg}
        wifi=None
    s.shutdown();s.server_close()
def timer(s):
    while s.active:
        if time.monotonic()>s.until:finish(s,'配对已到期，重新开启即可。');break
        time.sleep(1)
def action(act,data):
    global wifi,status
    if act=='pairHosts':return {'hosts':ips()}
    with LOCK:
        if act=='pairStart':
            if wifi is None:
                host=data.get('host')
                if not host or host not in ips():raise ValueError('没有找到家庭网络地址。请先把电脑连接到路由器。')
                try:wifi=Wifi(host,47601)
                except OSError:wifi=Wifi(host,0)
                threading.Thread(target=wifi.serve_forever,daemon=True).start()
                threading.Thread(target=timer,args=(wifi,),daemon=True).start()
                status={}
        if act=='pairStop' and wifi:finish(wifi,'')
        if wifi:
            s=wifi
            with s.lock:
                if act=='pairOK' and s.nonce and data.get('pin')==s.pin:
                    s.permitted=True;s.until=time.monotonic()+600
                return {'status':'sending' if s.permitted else 'pending' if s.nonce else 'waiting','pin':s.pin,'host':s.ip+':'+str(s.server_port),'peer':s.peer}
        return status or {'status':'off'}

