"""Offline tests for the signed release format, download logic, file selection and rollback."""
import base64
import hashlib
from io import BytesIO
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from cryptography.hazmat.primitives import hashes,serialization
from cryptography.hazmat.primitives.asymmetric import rsa,padding

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app'))
import updater as u
import update_worker as w

def meta(buf):
    return {'size':len(buf),'sha256':hashlib.sha256(buf).hexdigest()}

class Response(BytesIO):
    def __init__(self, b, offset=0):
        super().__init__(b)
        self.status=206 if offset else 200
        self.headers={'Content-Range':f'bytes {offset}-{offset+len(b)-1}/{offset+len(b)}'}

class TestUpdates(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        key=rsa.generate_private_key(public_exponent=65537,key_size=2048)
        pub=key.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
        cls.cfg={'key':base64.b64encode(pub).decode('ascii')}
        cls.sign=lambda self,raw:key.sign(u.FRAME+raw,padding.PKCS1v15(),hashes.SHA256())
        cls.release=dict(app=u.APP,schema=1,version='1.20.0',code=27,assets={u.FULL:meta(b'zip')},notes=['更新'])

    def setUp(self):
        t=tempfile.TemporaryDirectory()
        self.addCleanup(t.cleanup)
        self.d=Path(t.name)

    def envelope(self,release,counterfeit=False):
        raw=json.dumps(release).encode()
        sig=self.sign(raw)
        return json.dumps(dict(payload=base64.b64encode(raw+b' ' if counterfeit else raw).decode(),
                               signature=base64.b64encode(sig).decode())).encode()

    def test_signatures(self):
        data=self.envelope(self.release)
        self.assertEqual(self.release,u.verify_manifest(data,self.cfg))
        self.assertRaises(u.Invalid,u.verify_manifest,data)
        self.assertRaises(u.Invalid,u.verify_manifest,self.envelope(self.release,True),self.cfg)
        for bad in [dict(version='1.2.3-beta'),dict(app='wrong'),dict(assets={}),dict(code=-1)]:
            self.assertRaises(u.Invalid,u.verify_manifest,self.envelope(self.release|bad),self.cfg)

    def test_versions(self):
        self.assertGreater(u.version_tuple('1.12.0'),u.version_tuple('1.2.30'))
        self.assertLess(u.version_tuple('1.1.0'),u.version_tuple('2.0.0'))
        for bad in ('v1.1.1','1.0','1.2.3/../../etc','1.2.3-alpha','-1.0.0','1.0.0002'):
            self.assertRaises(u.Invalid,u.version_tuple,bad)

    def test_only_official_https(self):
        self.assertEqual(u.checked_url(u.API),u.API)
        for bad in ['http://github.com','https://example.com','https://github.com:444',
                    'https://github.com.host.invalid','https://abc@github.com']:
            self.assertRaises(u.Invalid,u.checked_url,bad)

    def test_resumption_and_corruption(self):
        data=b'correct package bytes'
        cfg=meta(data)
        partial=self.d/(cfg['sha256']+'.part')
        partial.write_bytes(data[:9])
        def resume(url,offset=0,timeout=None):
            self.assertEqual(offset,9)
            return Response(data[offset:],offset)
        with patch.object(u,'fetch',resume):
            dst=u.download('1.1.1',u.FULL,cfg,self.d,lambda *_:None,lambda:None)
            self.assertEqual(dst.read_bytes(),data)
        dst.unlink()
        partial.write_bytes(b'other')
        with patch.object(u,'fetch',return_value=Response(data)):
            self.assertRaises(u.Invalid,u.download,'1.1.1',u.FULL,cfg,self.d,lambda *_:None,lambda:None)
            self.assertEqual(partial.read_bytes(),b'other')
        partial.unlink()
        with patch.object(u,'fetch',return_value=Response(b'X'*len(data))):
            self.assertRaises(u.Invalid,u.download,'1.1.1',u.FULL,cfg,self.d,lambda *_:None,lambda:None)
        self.assertFalse(partial.exists())
        self.assertFalse(dst.exists())

    def test_no_downgrade(self):
        for v in [u.VERSION,'0.9.2']:
            up=u.Updates(self.d)
            with patch.object(u,'check_latest',return_value={'version':v}):
                if v==u.VERSION:
                    up.check()
                    self.assertEqual(up.state['status'],'current')
                else:
                    self.assertRaises(u.Invalid,up.check)
                self.assertRaises(ValueError,up.action,'download')

    def fake_release(self, data):
        info = meta(data)
        info['blockSize'] = 65536
        info['blocks'] = [meta(data[i:i+65536])['sha256'] for i in range(0,len(data),65536)]
        info['sample'] = meta(data[len(data)//2:len(data)//2+65536])['sha256']
        return self.release | {'assets':{u.FULL:info}}

    def test_switch_twice(self):
        body=bytes(range(251))*4316
        info=self.fake_release(body)['assets'][u.FULL]
        up=u.Updates(self.d)
        up.state.update(status='downloading',size=len(body),received=0)
        up.action('source',data={'source':u.GITHUB})
        calls=[];changes=[]
        def cb(got,total):
            up.report(received=got)
            if len(changes)<2 and got>=total*(.50 if not changes else .75):
                target=u.MIRRORS[len(changes)]
                up.action('source', data={'source':target})
                changes.append(got)
        def serve(url,offset=0,timeout=None,source=u.GITHUB):
            calls.append((source,offset))
            return Response(body[offset:],offset)
        with patch.object(u,'fetch',serve):
            saved=u.download('1.2.1',u.FULL,info,self.d,cb,up.cancelled,up)
        self.assertEqual(saved.read_bytes(),body)
        self.assertEqual(calls,[(u.GITHUB,0),(u.MIRRORS[0],changes[0]),(u.MIRRORS[1],changes[1])])
        self.assertEqual(u.Updates(self.d).preferred,u.MIRRORS[1])

    def test_no_truncation_and_fallback(self):
        data=b'abcd'*100000
        cfg=self.fake_release(data)['assets'][u.FULL]
        partial=self.d/(cfg['sha256']+'.part')
        for code in (200,206,416):
            partial.write_bytes(data[:12345])
            up=u.Updates(self.d)
            up.save(u.GITHUB,[])
            up.state.update(status='downloading',size=len(data),received=12345)
            offsets=[]
            def respond(url,offset,timeout,source=u.GITHUB):
                offsets.append(offset)
                if source==u.GITHUB:return Response(data[offset:],offset)
                if code==416:raise u.urllib.error.HTTPError(url,416,'',{},None)
                if code==200:return Response(data)
                resp=Response(data[offset:],offset)
                resp.headers['Content-Range']=f'bytes {offset}-{len(data)-1}/{len(data)+1}'
                return resp
            def progress(n,total):
                up.report(received=n)
                if n>12345 and len(offsets)==1:
                    up.action('source',data={'source':u.MIRRORS[0]})
            with patch.object(u,'fetch',respond):
                f=u.download('1.2.1',u.FULL,cfg,self.d,progress,up.cancelled,up)
            self.assertEqual(offsets,[12345,65536,65536])
            self.assertEqual(f.read_bytes(),data)
            f.unlink()

    def test_verified_blocks_and_probe(self):
        data=b'abc'*100000
        info=self.fake_release(data)['assets'][u.FULL]
        part=self.d/(info['sha256']+'.part')
        part.write_bytes(data[:65536]+b'X'*120000)
        self.assertEqual(u.verify_prefix(part,info,lambda:None),65536)
        start=len(data)//2
        def sample(url,offset,timeout,source,end):
            r=Response(data[offset:end+1],offset)
            r.headers['Content-Range']=f'bytes {offset}-{end}/{len(data)}'
            return r
        with patch.object(u,'fetch',sample):
            self.assertEqual(u.test_source(u.MIRRORS[0],u.BASE,info)['status'],'ok')
            info['sample']='0'*64
            self.assertRaises(u.Invalid,u.test_source,u.MIRRORS[0],u.BASE,info)
        self.assertEqual(part.read_bytes(),data[:65536])

    def test_custom_routes(self):
        up=u.Updates(self.d)
        for bad in ('http://mirror.example','localhost','192.168.1.1','127.0.0.1','bad@site.net','github.com',
                    'myhost.dev:443','myhost.dev/extra','https://bad.local','/a','https://a.com?a'):
            self.assertRaises(u.Invalid,up.action,'addSource',None,{'source':bad})
        up.action('addSource',data={'source':'https://myhost.example/'})
        up.action('source',data={'source':'myhost.example'})
        self.assertEqual(u.Updates(self.d).preferred,'myhost.example')
        up.action('removeSource',data={'source':'myhost.example'})
        self.assertEqual(u.Updates(self.d).preferred,'auto')
        self.assertRaises(u.Invalid,u.checked_url,'https://anything.example/z',u.MIRRORS[0])
        self.assertRaises(u.Invalid,u.checked_url,'http://'+u.MIRRORS[0],u.MIRRORS[0])

    def test_newest_signed_and_auto(self):
        new=self.fake_release(b'abc'*100000)
        def metaFor(src):
            if src==u.GITHUB:raise ConnectionError()
            if src==u.MIRRORS[0]:return new|{'version':'1.3.0'}
            return new
        def speed(s,url,info):
            return dict(status='ok',speed=909 if s==u.MIRRORS[1] else 2)
        up=u.Updates(self.d)
        with patch.object(u,'check_latest',metaFor),patch.object(u,'test_source',speed):
            up.check()
        self.assertEqual(up.state['status'],'available')
        self.assertEqual(up.state['latest'],'1.20.0')
        self.assertEqual(up.ranked()[0],u.MIRRORS[1])


    def test_bad_paths(self):
        for bad in ['../听读.exe','appdata/../我的练习/进度.json','appdata/CON.txt',
                    'appdata/a:.cmd','appdata/./a','appdata/a\\b','我的练习/作品/x','/appdata','appdata/A.']:
            self.assertRaises(u.Invalid,u.safe_file,bad)

    def test_static_assets(self):
        with ZipFile(self.d/'p.zip','w') as z:
            z.writestr('reuse.json',json.dumps({'appdata/model/test':meta(b'new')['sha256']}))
        self.assertRaises(u.NeedFull,u.assemble,self.d/'p.zip',self.d/'stage',self.d,'1.1.1',True)
        path=self.d/'appdata/model/test'
        path.parent.mkdir(parents=True)
        path.write_bytes(b'old')
        self.assertRaises(u.NeedFull,u.assemble,self.d/'p.zip',self.d/'stage2',self.d,'1.1.1',True)

    def test_rollback_and_profile(self):
        old=self.d/'backup'
        stage=self.d/'new'
        root=self.d/'installed'
        for folder in (root,stage):
            for item in w.REQUIRED:
                p=folder/item
                p.parent.mkdir(exist_ok=True,parents=True)
                p.write_text(folder.name)
        data=root/'我的练习/作品/demo/text.txt'
        data.parent.mkdir(parents=True)
        data.write_text('My practice')
        def fail():raise RuntimeError('simulated startup error')
        self.assertRaises(RuntimeError,w.swap,root,stage,old,fail)
        self.assertEqual((root/'听读.exe').read_text(),'installed')
        self.assertEqual(data.read_text(),'My practice')
        w.swap(root,stage,self.d/'second',lambda:None)
        self.assertEqual((root/'听读.exe').read_text(),'new')
        self.assertEqual(data.read_text(),'My practice')
        self.assertEqual((self.d/'second/听读.exe').read_text(),'installed')

if __name__=='__main__':
    unittest.main(verbosity=2)
