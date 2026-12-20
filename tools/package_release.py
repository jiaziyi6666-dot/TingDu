"""Build release assets from clean, tested Windows and Android builds."""
import argparse
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app'))
import updater
sys.path.insert(0,str(ROOT/'tools'))
from check_apk import verify_apk

def require(ok,reason):
    if not ok:raise ValueError(reason)

def windows(folder,out):
    reuse={}
    ignored={'__pycache__'}
    paths=[]
    for f in sorted(folder.rglob('*')):
        name=f.relative_to(folder).as_posix()
        if set(f.parts)&ignored:continue
        require(not f.is_symlink() and not getattr(f,'is_junction',lambda:False)(),'Link in build')
        if f.is_dir():continue
        require(not set(f.parts)&{'我的练习','作品','sign','secrets','.git','.tingdu-update','espeakng_loader'},
                'Use a fresh build without user data, components, or credentials')
        require(f.suffix.lower() not in ('.jks','.key','.pem','.pfx','.p12','.log','.whl','.tmp','.pk8','.keystore','.sqlite','.db')
                and f.name.lower() not in ('pass','ffmpeg.exe','credentials.json','.env'),'Unexpected file in build')
        updater.safe_file(name)
        paths.append((name,f))
    require(len([n for n,_ in paths if n.endswith('.mp3')])==2000,'Course assets missing')
    require(all((folder/p).is_file() for p in updater.worker.REQUIRED),'Incomplete build')
    with zipfile.ZipFile(out/updater.FULL,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=3) as full, \
         zipfile.ZipFile(out/updater.SMALL,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=5) as core:
        for name,f in paths:
            full.write(f,'听读-Windows/'+name)
            if name.startswith(updater.REUSE):
                reuse[name]=updater.digest(f)
            else:core.write(f,'听读-Windows/'+name)
        core.writestr('reuse.json',json.dumps(reuse,sort_keys=True,separators=(',',':')).encode())
    for name in (updater.FULL,updater.SMALL):
        with zipfile.ZipFile(out/name) as z:require(z.testzip() is None,'Bad ZIP')

def pack(args):
    output=args.output.resolve()
    output.mkdir(parents=True,exist_ok=True)
    apk=args.apk.resolve()
    verify_apk(apk)
    cfg=updater.CONFIG
    root=ET.parse(ROOT/'android/AndroidManifest.xml').getroot()
    key='{http://schemas.android.com/apk/res/android}'
    require(root.get(key+'versionName')==cfg['version'] and int(root.get(key+'versionCode'))==cfg['code'] and root.get('package')==updater.APP,'AndroidManifest version mismatch')
    build=ROOT/'build/听读-Windows'
    require(json.loads((build/'appdata/site/release.json').read_text('utf8'))==cfg,'Windows version mismatch')
    with zipfile.ZipFile(apk) as z:
        require(z.testzip() is None and json.loads(z.read('assets/site/release.json'))==cfg,'APK version mismatch')
        for n in z.namelist():
            require(not re.search(r'(?i)(?:^|/)(sign|我的练习|\.git|pass)/|\.(?:jks|key|pem|pfx|keystore|pk8)$',n),'Unexpected file in APK')
        for name in ['ui.js','index.html','logo.svg','style.css','course.json','release.json']:
            require(z.read('assets/site/'+name)==(ROOT/'site'/name).read_bytes()==(build/'appdata/site'/name).read_bytes(),'Inconsistent source '+name)
    sdk=Path(os.environ['ANDROID_HOME'])/'build-tools/35.0.0'
    signer=subprocess.run(['java','-jar',str(sdk/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],
                          capture_output=True,check=True)
    keysha=hashlib.sha256(base64.b64decode(cfg['key'])).hexdigest()
    require(keysha.encode() in signer.stdout,'APK signed with another identity')
    manifest=sdk/'aapt.exe'
    info=subprocess.check_output([str(manifest),'dump','badging',str(apk)])
    for field in ("name='"+updater.APP+"'","versionName='"+cfg['version']+"'","versionCode='"+str(cfg['code'])+"'"):
        require(field.encode() in info.splitlines()[0],'Incorrect APK metadata')
    if output/'TingDu-Android.apk'!=apk:shutil.copy2(apk,output/'TingDu-Android.apk')
    windows(build,output)
    names=[updater.FULL,updater.SMALL,'TingDu-Android.apk','TingDu-1000-Audio.zip','TingDu-1000.pdf','TingDu-Guide.pdf']
    # Keep the stable name required by old updaters and provide a clearly
    # versioned, byte-identical file for manual installation from Downloads.
    manual="TingDu-Android-"+cfg["version"]+".apk"
    shutil.copyfile(output/"TingDu-Android.apk",output/manual)
    names.append(manual)
    assets={name:{'sha256':updater.digest(output/name),'size':(output/name).stat().st_size} for name in names}
    require(assets[manual]==assets["TingDu-Android.apk"],"Manual APK differs from the update package")
    # Keep the signed envelope below the 64 KiB read limit of older clients.
    # Per-block hashes protect resumable transfers even if a mirror serves wrong bytes.
    for name in names[:3]:
        record=assets[name]
        record["blockSize"]=2*1024**2
        record["blocks"]=[]
        with (output/name).open("rb") as f:
            while block:=f.read(record["blockSize"]):
                record["blocks"].append(hashlib.sha256(block).hexdigest())
            f.seek(record["size"]//2)
            record["sample"]=hashlib.sha256(f.read(65536)).hexdigest()
    notes=[s.strip() for s in args.notes.read_text('utf-8-sig').splitlines() if s.strip()]
    require(notes and len(notes)<=10,'Expected 1 to 10 lines of release notes')
    payload={'schema':1,'app':updater.APP,'version':cfg['version'],'code':cfg['code'],'notes':notes,'assets':assets}
    raw=json.dumps(payload,sort_keys=True,ensure_ascii=False,separators=(',',':')).encode('utf8')
    env=os.environ.copy()
    if not env.get('TINGDU_SIGN_PASS'):env['TINGDU_SIGN_PASS']=getpass.getpass('Signing keystore password: ')
    signed=subprocess.run(['java',str(ROOT/'tools/SignManifest.java'),str(args.keystore.resolve()),args.alias],
                          input=raw,env=env,capture_output=True,check=True)
    data=json.dumps({'payload':base64.b64encode(raw).decode(),'signature':signed.stdout.decode('ascii').strip()}).encode('ascii')
    require(len(data)<=65536,'Signed manifest exceeds the legacy size limit')
    require(updater.verify_manifest(data)==payload,'Incorrect signature')
    (output/updater.MANIFEST).write_bytes(data)
    names.append(updater.MANIFEST)
    (output/'SHA256SUMS.txt').write_text(''.join(updater.digest(output/n)+'  '+n+'\n' for n in sorted(names)),encoding='ascii',newline='\n')
    print('Verified assets for',cfg['version'],output)

if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    for option in ['--output','--apk','--keystore','--notes']:
        cli.add_argument(option,type=Path,required=True)
    cli.add_argument('--alias',default='listening')
    pack(cli.parse_args())
