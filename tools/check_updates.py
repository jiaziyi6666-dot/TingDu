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
            dst=u.download('1.1.1',u.FULL,cfg,self.d,lambda *_:None,lambda:None)
            self.assertEqual(dst.read_bytes(),data)
        dst.unlink()
        with patch.object(u,'fetch',return_value=Response(b'X'*len(data))):
            self.assertRaises(u.Invalid,u.download,'1.1.1',u.FULL,cfg,self.d,lambda *_:None,lambda:None)
        self.assertFalse(partial.exists())
        self.assertFalse(dst.exists())

    def test_no_downgrade(self):
        for v in [u.VERSION,'0.9.2']:
            up=u.Updates(self.d)
            with patch.object(u,'check_latest',return_value={'version':v}):
                up.check()
                self.assertEqual(up.state['status'],'current')
                self.assertRaises(ValueError,up.action,'download')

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
