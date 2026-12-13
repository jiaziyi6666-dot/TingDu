"""The on-disk data is intentionally independent of the browser and its cache."""
from pathlib import Path
import json,time,os,threading,uuid,re,hashlib,zipfile,io,base64,shutil
import xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parent.parent
HOME=Path(os.environ.get('FLOW_DATA',(ROOT.parent if ROOT.name=='appdata' else ROOT)/'我的练习')).resolve()
HOME.mkdir(exist_ok=True,parents=True)
BOOK=HOME/'作品'
BOOK.mkdir(exist_ok=True)
GUARD=threading.RLock()
STATE=HOME/'进度.json'
DRAFT=HOME/'草稿.json'
ID=r'[0-9a-f]{32}'
FILE=r'(?:fast|slow)\.(?:wav|mp3|mp4)|text\.txt'
ALLOWED=re.compile(r'(?:fav|done):(?:b(?:1000|[1-9]\d{0,2})|u[0-9a-f]{32}-\d{1,5})|(?:hide|pos):[0-9a-f]{32}|resume|prefs')
def now():return int(1000*time.time())
def read(path,default=None):
    with GUARD:
        if not path.is_file():return default
        return json.loads(path.read_text('utf8'))
def write(path,data):
    with GUARD:
        p=path.with_suffix('.new')
        p.write_text(json.dumps(data,ensure_ascii=False,separators=(',',':')),encoding='utf8')
        os.replace(p,path)
def sha(path):
    with path.open('rb') as h:return hashlib.file_digest(h,'sha256').hexdigest()
def directory(uid):
    if not re.fullmatch(ID,uid):raise ValueError('记录编号错误。')
    return BOOK/uid
def meta(uid):
    m=read(directory(uid)/'meta.json')
    if not m:raise ValueError('这条练习不存在。')
    return m
def update(uid,**fields):
    with GUARD:
        m=meta(uid);m.update(fields);m['updated']=now()
        write(directory(uid)/'meta.json',m)
        return m
def items():
    vs=[]
    for p in BOOK.glob('*/meta.json'):
        if not re.fullmatch(ID,p.parent.name):continue
        try:
            v=read(p)
            if v['id']==p.parent.name:vs.append(v)
        except (KeyError,ValueError,OSError):continue
    return sorted(vs,key=lambda x:-x.get('created',0))
def summary(item):
    data={k:item.get(k) for k in ('id','title','created','updated','status','progress','message','want','video')}
    data['clips']={}
    data['lines']=[]
    for key,v in item.get('clips',{}).items():
        data['clips'][key]={k:v.get(k) for k in ('audio','duration','video')}
        if not data['lines']:data['lines']=[x['text'] for x in v['parts']]
    return data
def getstate():return read(STATE,{})
def merge(delta):
    with GUARD:
        state=getstate()
        for k,v in delta.items():
            if not ALLOWED.fullmatch(k) or not isinstance(v,list) or len(v)!=2 or type(v[0])!=int or not 0<=v[0]<=now()+86400000 or len(str(v[1]))>2048:continue
            old=state.get(k)
            if not old or v[0]>=old[0]:state[k]=v
        if delta:write(STATE,state)
        return state
def bootstrap():
    return dict(platform='windows',state=getstate(),history=[summary(m) for m in items()],draft=read(DRAFT,{}))
def draft(data):
    obj={k:str(data.get(k,''))[:100000] for k in ('title','text')}
    write(DRAFT,obj)
    return {'ok':True}
def parse_file(payload):
    raw=base64.b64decode(payload['data'],validate=True)
    if len(raw)>16*1024*1024:raise ValueError('文件超过 16 MB，请分段导入。')
    ext=Path(payload['name']).suffix.lower()
    if ext=='.docx':
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            name='word/document.xml'
            if z.getinfo(name).file_size>24*1024*1024:raise ValueError('Word 正文过长。')
            xml=z.read(name)
            if b'<!DOCTYPE' in xml:raise ValueError('请另存为普通 DOCX 文件。')
            ns='{http://schemas.openxmlformats.org/wordprocessingml/2006/main}'
            text='\n'.join(''.join(c.text or '' if c.tag==ns+'t' else '\n' if c.tag==ns+'br' else ' ' if c.tag==ns+'tab' else '' for c in p.iter()) for p in ET.fromstring(xml).iter(ns+'p'))
    elif ext=='.pdf':
        from pypdf import PdfReader
        doc=PdfReader(io.BytesIO(raw))
        if doc.is_encrypted:raise ValueError('请先去掉 PDF 阅读密码。')
        text='\n'.join(p.extract_text() or '' for p in doc.pages)
        if not re.search('[a-zA-Z]',text):raise ValueError('没有提取到英文。扫描件请先转成可复制的文字。')
    else:
        for enc in (['utf-16'] if raw.startswith((b'\xff\xfe',b'\xfe\xff')) else ['utf-8-sig','gb18030','cp1252']):
            try:text=raw.decode(enc);break
            except UnicodeError:pass
        else:raise ValueError('读取失败，请将文本另存为 UTF-8。')
    if len(text)>100000:raise ValueError('正文过长，请分章节导入。')
    return {'text':text.replace('\r\n','\n').replace('\r','\n').replace('\x00','')}
def register(payload):
    title=str(payload.get('title','')).strip()
    txt=payload['text']
    if type(txt)!=str or len(txt)>30000:raise ValueError('单篇最多 30000 个字符，请分篇生成。')
    if not re.search('[A-Za-z]',txt):raise ValueError('请输入或导入英文内容。')
    want=[v for v in ('fast','slow') if v in payload.get('want',[])]
    if not want:raise ValueError('请至少选择一个声音。')
    uid=uuid.uuid4().hex
    d=directory(uid);d.mkdir()
    (d/'text.txt').write_bytes(txt.encode('utf8'))
    item=dict(id=uid,title=(title or txt.strip().splitlines()[0][:45])[:80],created=now(),updated=now(),want=want,video=bool(payload.get('video')),clips={},status='queued',progress=0,message='已保存原文，等待生成')
    write(d/'meta.json',item)
    return item

