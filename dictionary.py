from pathlib import Path
import re,sys,os,struct
import numpy as np
from speech import raw,STYLES,VOC
dst=Path('android/models');dst.mkdir(exist_ok=True)
Path(dst/'voice.bin').write_bytes(b''.join(STYLES[v].astype('<f4').tobytes() for v in ('fast','slow')))
print([s.shape for s in STYLES.values()])
forms={'AA':'ɑ','AE':'æ','AH':'ʌ','AO':'ɔ','AW':'aʊ','AY':'aɪ','B':'b','CH':'ʧ','D':'d','DH':'ð','EH':'ɛ','ER':'ɜɹ','EY':'eɪ','F':'f','G':'ɡ','HH':'h','IH':'ɪ','IY':'i','JH':'ʤ','K':'k','L':'l','M':'m','N':'n','NG':'ŋ','OW':'oʊ','OY':'ɔɪ','P':'p','R':'ɹ','S':'s','SH':'ʃ','T':'t','TH':'θ','UH':'ʊ','UW':'u','V':'v','W':'w','Y':'j','Z':'z','ZH':'ʒ'}
def ipa(v):
    stem=v.rstrip('012');val=forms[stem]
    if v=='AH0':val='ə'
    if v=='ER0':val='ɚ'
    if v[-1:] in ['1','2']:
        val=('ˈ' if v[-1]=='1' else 'ˌ')+val+('ː' if stem in ('IY','UW','AA','AO') else '')
    return val
dic={}
for l in Path('android/cmu').read_text('utf8').splitlines():
    t=l.split('#')[0].strip().split()
    if len(t)<2:continue
    word=t[0].lower()
    if '(' in word or word in dic:continue
    dic[word]=''.join(ipa(v) for v in t[1:])
raw_words=set()
import json
for row in json.load(open('site/course.json',encoding='utf8'))['rows']:
    raw_words.update(re.findall("[a-z']+",row[0].lower()))
for w in raw_words:
    if w not in dic or "'" in w:
        p=raw(w)
        if p:dic[w]=p
dic.update({"i":"aɪ","i'm":"aɪm","i'll":"aɪl","i've":"aɪv","i'd":"aɪd","gonna":"ɡˈʌnə","wanna":"wˈɑnə","gimme":"ɡˈɪmi","didn't":"dˈɪdənt","let's":"lˈɛts","wi-fi":"wˈaɪfaɪ","you're":"jʊɹ","we're":"wɪɹ","there's":"ðɛɹz","there":"ðɛɹ","of":"əv","it's":"ɪts","what's":"wʌts","don't":"dˈoʊnt","can't":"kˈænt","isn't":"ˈɪzənt","too":"tˈuː","that":"ðæt","this":"ðɪs","you":"juː","your":"jʊɹ","their":"ðɛɹ","his":"hɪz","them":"ðɛm","there're":"ðɛɹɚ","has":"hæz","me":"mi","he":"hi","we":"wi","was":"wʌz","is":"ɪz","in":"ɪn","did":"dɪd","she":"ʃi","be":"bi","it":"ɪt","to":"tuː","would":"wʊd","could":"kʊd","should":"ʃʊd","at":"æt","do":"du","on":"ɔn","with":"wɪð","and":"ænd","or":"ɔɹ","as":"æz","a":"ə","the":"ðə","for":"fɚ","if":"ɪf","from":"fɹəm","today":"tədˈeɪ","an":"ən","already":"ɔlɹˈɛdi","got":"ɡˈɑt","of":"əv","uh":"ʌ","hey":"hˈeɪ","email":"ˈiːmeɪl","online":"ˈɑːnlaɪn","pdf":"pˌiːdˌiːˈɛf","wifi":"wˈaɪfˌaɪ","ok":"oʊkˈeɪ","yeah":"jˈæ","therefore":"ðˈɛɹfɔɹ","kokoro":"kˈoʊkoʊɹoʊ"})
print(len(dic),set(''.join(dic.values()))-set(VOC))
(dst/'words.tsv').write_text('\n'.join(k+'\t'+v for k,v in dic.items()),encoding='utf8')
(dst/'vocab.txt').write_text('\n'.join(str(ord(ch))+' '+str(i) for ch,i in VOC.items()),encoding='ascii')

