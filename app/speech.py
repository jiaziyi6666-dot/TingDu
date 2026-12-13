"""Local American-English speech and phoneme-derived word timings."""
import ctypes,json,os,re,unicodedata
from pathlib import Path
from functools import lru_cache
import espeakng_loader
import numpy as np
import onnxruntime as ort
ROOT=Path(__file__).resolve().parent.parent
MODEL=ROOT/'model'
VOC=json.loads((MODEL/'vocab.json').read_text('utf8'))
RATE=24000
VOWELS='aeiouɑɒæəɛɜɪɔʊʌɚᵻ'
SPEED={'fast':1.01,'slow':.85}
with np.load(MODEL/'us.npz',allow_pickle=False) as voices:
    STYLES={t:voices[t] for t in SPEED}

def new_session(threads=4):
    op=ort.SessionOptions()
    op.intra_op_num_threads=threads
    op.inter_op_num_threads=1
    op.log_severity_level=3
    op.enable_cpu_mem_arena=False
    op.add_session_config_entry('session.intra_op.allow_spinning','0')
    return ort.InferenceSession(str(MODEL/'read.onnx'),sess_options=op,providers=['CPUExecutionProvider'])

@lru_cache(1)
def start_espeak():
    lib=espeakng_loader.load_library()
    if not lib:raise RuntimeError('无法加载英语发音库。')
    c=ctypes
    lib.espeak_Initialize.argtypes=[c.c_int,c.c_int,c.c_char_p,c.c_int]
    path=os.path.relpath(str(Path(espeakng_loader.get_data_path()).parent),os.getcwd())
    if lib.espeak_Initialize(2,0,path.encode('utf8'),0x8000)<=0 or lib.espeak_SetVoiceByName(b'en-us')!=0:
        raise RuntimeError('找不到英语发音数据，请检查程序文件是否齐全。')
    fn=lib.espeak_TextToPhonemes
    fn.argtypes=[c.POINTER(c.c_char_p),c.c_int,c.c_int]
    fn.restype=c.c_char_p
    return lib,fn

@lru_cache(15000)
def raw(t):
    lib,fn=start_espeak()
    ptr=ctypes.c_char_p(t.encode('utf8'))
    parts=[]
    for _ in range(len(t)+2):
        if not ptr.value:break
        before=ptr.value
        data=fn(ctypes.byref(ptr),1,2)
        if data:parts.append(data.decode('utf8','replace'))
        if ptr.value==before:break
    s=' '.join(parts)
    s=s.replace('ɐ','ə').replace('ɚɹˈaʊnd','əɹˈaʊnd').replace('ɜːɹ','ɜɹ').replace('ɜː','ɜɹ').replace('dʒ','ʤ').replace('tʃ','ʧ').replace('ʔn̩','tən').replace('ɛvɹɪw','ɛvɹiw').replace('ɛnɪw','ɛniw')
    return ' '.join(''.join(c for c in s if c in VOC).split())

def english_source(text):
    text=unicodedata.normalize('NFKC',text).replace('‿',' ').replace('’',"'").replace('‘',"'").replace('“','"').replace('”','"').replace('…','...')
    text=re.sub(r'[\u2010\u2011\u2012]','-',text)
    text=re.sub(r'[ \t]*[\u2013\u2014][ \t]*',', ',text)
    text=re.sub(r'[\u3000-\u30ff\u3400-\u9fff\uf900-\ufaff]+',' ',text)
    text=re.sub(r'[\u200b\ufeff\u00ad]','',text)
    text=re.sub(r'([a-z][!?])(?=[A-Z])',r'\1 ',text)
    text=re.sub(r"(?<=[A-Za-z])[ \t]*'[ \t]*(re|ll|ve|s|m|d|t)\b",r"'\1",text,flags=re.I)
    text=re.sub(r'(?m)^\s*\d+\s*\n(?=\d\d:\d\d:\d\d[,.])','',text)
    text=re.sub(r'(?m)^[ \t]*\d\d:\d\d:\d\d[,.]\d{1,3}[^\n]*-->[^\n]*','',text)
    text=re.sub(r'\[\d{1,3}:\d\d[.:]\d+\]','',text)
    return text.strip()
def tokens(line):
    items=[]
    for v in line.split():
        if not re.search(r'[A-Za-z0-9À-ÿ]',v):
            if v in ('&','+','=','%') and items:items.append(v)
            elif items and v in ('.',',',':',';','!','?','...','"'):items[-1]+=v
            continue
        items.append(v)
    return items
def spelling(w):
    return w.strip('.,:;?!“”‘’"()[]{}<>*/_#~–—\x60-').strip("'").lower()
def tail(w):
    w=w.rstrip('"\'”)]}')
    if re.fullmatch(r'(?i)(mr|ms|mrs|dr|prof|st|jr|sr|no|vs|etc|e\.g|i\.e|[a-z]|(?:[a-z]\.)+[a-z])\.',w):
        return ''
    return w[-1] if w and w[-1] in '.!?;:,' else ''
def split_passage(text):
    out=[]
    for line in english_source(text).splitlines():
        block=[]
        line_words=tokens(line)
        for pos,v in enumerate(line_words):
            if len(v)>100:raise ValueError('有一个词超过 100 个字符，请去掉长网址或检查空格。')
            block.append(v)
            end=tail(v)
            if v.lower() in ('a.m.','p.m.') and pos+1<len(line_words) and line_words[pos+1][0].isupper():end='.' 
            length=sum(len(w)+1 for w in block)
            if end in ('.','!','?') or (end in (',',';',':') and (length>67 or len(block)>11)) or len(block)>=23 or length>148:
                out.append(block);block=[]
        if block:out.append(block)
    return out

def word_value(w):
    v=w.strip('?!,;:"“”()[]{}<>*/_#~–—\x60').strip("'")
    low=v.lower()
    if low in ['a.m.','p.m.','u.s.','u.k.']:return v
    if v.endswith('.') and len(v)>1:v=v.rstrip('.')
    cost=re.fullmatch(r'\$([0-9][0-9,]*)(?:\.(\d{1,2}))?',v)
    if cost:
        value=int(cost.group(1).replace(',',''))
        cents=int((cost.group(2) or '0').ljust(2,'0'))
        words=[]
        if value or not cents:words.append(str(value)+(' dollar' if value==1 else ' dollars'))
        if cents:words.append(str(cents)+(' cent' if cents==1 else ' cents'))
        return ' and '.join(words)
    if low in ('mr.','ms.','mrs.','dr.','prof.','e.g.','i.e.'):
        return {'mr.':'Mister','ms.':'Ms','mrs.':'Mrs','dr.':'Doctor','prof.':'Professor','e.g.':'for example','i.e.':'that is'}[low]
    return {'&':'and','+':'plus','=':'equals','%':'percent'}.get(v,v)
def clean(s):return re.sub('[ˈˌː ]','',s)
def phrase_words(words):
    if not words:return []
    vals=[word_value(w) for w in words]
    # Read expanded numbers and abbreviations as a single display token.
    # Adjacent short words may fuse under eSpeak, so split by these anchors first.
    if len(words)>1:
        for j,v in enumerate(vals):
            if ' ' in v or any(ch.isdigit() for ch in v) or '.' in v:
                return phrase_words(words[:j])+[raw(v)]+phrase_words(words[j+1:])
    ph=raw(' '.join(vals)).split()
    if len(ph)==len(vals):return ph
    if len(words)==1:return [' '.join(ph)]
    singles=[raw(v) for v in vals]
    expected=[max(1,len(u.split())) for u in singles]
    if sum(expected)==len(ph):
        res=[];pos=0
        for n in expected:res.append(' '.join(ph[pos:pos+n]));pos+=n
        return res
    result=[];pos=0
    for k,(word,u) in enumerate(zip(words,singles)):
        if pos>=len(ph):return singles
        if clean(u)==clean(ph[pos]):result.append(ph[pos]);pos+=1
        elif clean(ph[pos]).startswith(clean(u)) and clean(u):
            n=len(clean(u));j=0
            while j<len(ph[pos]) and len(clean(ph[pos][:j]))<n:j+=1
            result.append(ph[pos][:j]);ph[pos]=ph[pos][j:]
        else:return singles
    return result if pos==len(ph) else singles
def plan(words):
    start=0
    ph=[]
    for i,w in enumerate(words):
        if tail(w) or i==len(words)-1:
            ph.extend(phrase_words(words[start:i+1]))
            start=i+1
    if len(ph)!=len(words):raise ValueError('无法切分句内单词。')
    return ph


def natural(words,base,voice):
    fast=voice=='fast'
    spoken=list(base)
    forms=[spelling(w) for w in words]
    for k,w in enumerate(forms):
        a=forms[k-1] if k>0 else ''
        b=forms[k+1] if k+1<len(forms) and not tail(words[k]) else ''
        s=spoken[k]
        nextsound=clean(base[k+1])[:1] if b else ''
        vowel=bool(nextsound and nextsound in VOWELS)
        if w=='a' and b:s='ə'
        elif w=='an' and b:s='ən'
        elif w=='the':s='ði' if vowel else 'ðə'
        elif w=='of' and b:s='əv'
        elif w=='and' and b and a:s='ən' if fast else 'ənd'
        elif w=='to' and b:s='tu' if vowel else 'tə'
        elif w=='for' and b:s='fɚ'
        elif w=='at' and b:s='ət'
        elif w=='can' and b and a not in ('a','the','his','this','that','tin','your','my','one','trash','garbage','yes','no'):s='kən' if fast else 'kæn'
        elif w=='some' and b and fast:s='səm'
        elif w=='from' and b and fast:s='fɹəm'
        elif w=='him' and fast:s='hɪm'
        elif w=='her':s='hɚ'
        elif w=='them':s='ðəm' if fast else 'ðɛm'
        elif w=='us' and words[k].strip('.,?!') not in ['US','U.S'] and fast:s='əs'
        elif w=='your':s='jɚ' if fast else 'jʊɹ'
        elif w=='were':s='wɚ' if b and fast else 'wɜɹ'
        elif w=='was' and b and fast:s='wəz'
        elif w=='are' and b:s='ɚ' if a and fast else 'ɑɹ'
        elif w=='you' and b and fast:s='ju'
        elif w=='have' and a in ('could','should','would','might','must','may'):s='əv' if fast else 'həv'
        elif w=='have' and b=='to':s='hˈæf'
        elif w=='has' and b=='to':s='hˈæs'
        elif w=='used' and b=='to':s='jˈuːs'
        elif w=='close' and (a in ['to','please','can','we','they','you','i','will','could','should'] or b in ['the','your','our','my','it']):s='klˈoʊz'
        elif w=='entrance' and a not in ['to','will']:s='ˈɛntɹəns'
        elif w=='use' and (not a or b=='up' or a in ['to','we','i','they','you','please','can','could','will','always','just'] or b in ['my','a','an','the','our','their','these','that','your','this','it']):s='jˈuːz'
        elif w=='read' and (a in ('have','already','had','just','never',"i've","you've","we've","he's","i'd") or 'yesterday' in forms):s='ɹˈɛd'
        elif w=='live' and b in ('music','show','concert','stream','event','performance','video','broadcast'):s='lˈaɪv'
        elif w=='live' and a in ['i','we','they','you','to','can','will','still']:s='lˈɪv'
        elif w=='minute' and b not in ['details','detail']:s='mˈɪnɪt'
        elif w=='wi-fi':s='wˈaɪfˌaɪ'
        elif w in ('email','e-mail'):s='ˈiːmeɪl'
        elif w=='please':s='plˈiːz'
        elif w=='tomorrow':s='təmˈɑɹoʊ'
        if not s:s=raw(word_value(words[k]))
        spoken[k]=s
    if fast:
        for i in range(len(words)-1):
            a,b=forms[i:i+2]
            left,right=spoken[i:i+2]
            if not left or not right or tail(words[i]):continue
            if b in ('you','your',"you're") and right.startswith('j') and left[-1] in 'dt':
                soft='ə' if b=='you' and i+2<len(words) and a in ('could','would','did','let',"don't") else right[1:]
                spoken[i]=left[:-1]+('ʤ' if left[-1]=='d' else 'ʧ')
                spoken[i+1]=soft
            elif b in ('it','a','at','of','about','an','again','away','us','are') and len(clean(left))>1 and left[-1] in 'td' and clean(left)[-2] in VOWELS and a not in ('and','that','it'):
                spoken[i]=left[:-1]+'ɾ'
    return spoken

def compose(words,ph):
    text='';bounds=[]
    for j,(word,p) in enumerate(zip(words,ph)):
        if j and not (spelling(word) in ('you','your',"you're") and ph[j-1].endswith(('ʧ','ʤ')) and p and p[0]!='j'):text+=' '
        p=''.join(x for x in p if x in VOC)
        if not p:raise ValueError('无法朗读单词 '+word[:35]+'，请去掉特殊符号。')
        a=len(text);text+=p;bounds.append((a,len(text)))
        pu=tail(word)
        if pu:text+=pu
    if text and text[-1] not in '.?!,;:':text+='.'
    return text,bounds
def make_clauses(text):
    def part(words):
        base=plan(words)
        forms={v:compose(words,natural(words,base,v)) for v in SPEED}
        if max(len(x[0]) for x in forms.values())>360:
            if len(words)<2:raise ValueError('数字或单词过长，请分段后再试。')
            middle=len(words)//2
            yield from part(words[:middle]);yield from part(words[middle:])
        else:yield words,forms
    for words in split_passage(text):yield from part(words)

def infer(session,phone,voice,speed=None,bounds=None):
    ids=[VOC[x] for x in phone]
    if not 0<len(ids)<510:raise ValueError('句子过长，请补充标点。')
    if speed is None:speed=SPEED[voice]
    result,durs=session.run(None,{'tokens':np.array([[0,*ids,0]],dtype=np.int64),'style':STYLES[voice][len(ids)-1],
        'speed':np.array([speed],dtype=np.float32)})
    x=result.ravel()
    durs=durs.ravel().astype(np.float64)
    if len(durs)!=len(ids)+2 or len(x)<2400:raise ValueError('合成返回的音频无效。')
    edges=np.concatenate(([0.],np.cumsum(durs)))
    edges=edges*(len(x)/edges[-1])
    hits=np.flatnonzero(np.abs(x)>.0025)
    if len(hits)<60 or not np.isfinite(x).all():raise ValueError('没有合成有效语音，请检查英文内容。')
    st=max(0,int(hits[0])-1320);en=min(len(x),int(hits[-1])+2700)
    x=x[st:en].copy()
    x-=np.mean(x)
    x*=min(.85/np.max(np.abs(x)),.091/np.sqrt(np.mean(x*x)))
    x[:96]*=np.linspace(0,1,96);x[-240:]*=np.linspace(1,0,240)
    x=np.pad(x,(1000,1200))
    timings=[]
    for m,n in (bounds or []):
        a=max(0,min(len(x)-1,round(edges[m+1])-st+1000))
        b=min(len(x),round(edges[n+1])-st+1000)
        timings.append([a,max(a+1,b)])
    return np.int16(np.clip(np.rint(x*32767),-32767,32767)),timings

