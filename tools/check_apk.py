"""Validate a universal TingDu APK before distributing it. Requires Android Build Tools 35.0.0."""
import hashlib
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
from zipfile import ZipFile, ZIP_STORED

ROOT=Path(__file__).resolve().parents[1]
ABI={"arm64-v8a":(2,183),"armeabi-v7a":(1,40),"x86_64":(2,62),"x86":(1,3)}
LIBRARIES=("libonnxruntime.so","libonnxruntime4j_jni.so")
META=["META-INF/MANIFEST.MF","META-INF/CERT.SF","META-INF/CERT.RSA"]


def require(value, reason):
    if not value:
        raise ValueError(reason)


def elf(data, abi):
    cls, machine=ABI[abi]
    require(data[:6]==b"\x7fELF"+bytes([cls,1]),"Bad ELF class: "+abi)
    header=struct.unpack_from("<16sHHIQQQIHHHHHH" if cls==2 else "<16sHHIIIIIHHHHHH",data)
    require(header[2]==machine,"Wrong native architecture: "+abi)
    offset,step,count=header[5],header[9],header[10]
    segments=0
    size=16384 if cls==2 else 4096
    for k in range(count):
        ph=struct.unpack_from("<IIQQQQQQ" if cls==2 else "<IIIIIIII",data,offset+k*step)
        if ph[0]!=1:
            continue
        segments+=1
        pos,vaddr=(ph[2],ph[3]) if cls==2 else (ph[1],ph[2])
        require(ph[-1]>=size and (pos-vaddr)%size==0,"Shared library page alignment: "+abi)
    require(segments>0,"No valid native segments: "+abi)


def audit_files(z):
    names=z.namelist()
    require(len(names)==len(set(names)) and names[:3]==META,"Leading JAR signature files missing or duplicated")
    require(not z.testzip(),"Archive integrity check failed")
    require(all(not n.startswith(("/", "\\")) and ".." not in n.split("/") and "\\" not in n for n in names),"Illegal ZIP paths")
    for name in ["AndroidManifest.xml","resources.arsc","classes.dex","assets/model/compact.onnx"]:
        require(z.getinfo(name).file_size>0,"Missing "+name)
    expected={f"lib/{abi}/{lib}" for abi in ABI for lib in LIBRARIES}
    require({n for n in names if n.startswith("lib/")}==expected,"Native library set is incomplete")
    for path in expected:
        elf(z.read(path),path.split("/")[1])
    cfg=json.loads(z.read("assets/site/release.json"))
    require(cfg==json.loads((ROOT/"site/release.json").read_text("utf-8-sig")),"Mismatched release metadata")
    require(z.getinfo("assets/course/audio.bin").compress_type==ZIP_STORED,"Audio must be seekable")
    table=z.read("assets/course/index.bin")
    require(len(table)==2000*8,"Missing audio records")
    seen=set()
    source=ROOT/"site/sound"
    with z.open("assets/course/audio.bin") as data:
        for i,(offset,size) in enumerate(struct.iter_unpack(">II",table)):
            require(offset==data.tell() and 1024<size<4*1024*1024,"Bad audio offset")
            b=data.read(size)
            name=str(1+i//2)+("a" if i%2==0 else "b")+".mp3"
            require(len(b)==size and (not source.is_dir() or b==(source/name).read_bytes()),"Wrong audio "+name)
            seen.add(hashlib.sha256(b).digest())
        require(not data.read(1) and len(seen)==2000,"Unexpected end of course audio")
    print("Universal APK: 4 ABIs, 8 native libraries, 2000 distinct clips,",len(names),"ZIP entries")


def verify_apk(apk):
    apk=Path(apk).resolve()
    sdk=Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])/"build-tools/35.0.0"
    jar=sdk/"lib/apksigner.jar"
    with ZipFile(apk) as z:
        audit_files(z)
    subprocess.run([str(sdk/"zipalign.exe"),"-c","-P","16","4",str(apk)],check=True)
    subprocess.run(["java","-Xmx512m","-cp",str(jar),str(ROOT/"tools/SignApk.java"),"verify",str(apk)],check=True)
    # A lower verification floor checks v1 too, without changing minSdkVersion in the APK.
    report=subprocess.run(["java","-Xmx512m","-jar",str(jar),"verify","--verbose","--min-sdk-version","21",
                           "--print-certs",str(apk)],capture_output=True,check=True).stdout.decode("utf8","replace")
    for version in (1,2,3):
        require(re.search(rf"Verified using v{version} scheme .*: true",report),"Invalid v"+str(version)+" signature")
    require("Number of signers: 1" in report,"Unexpected signer count")
    print(next(x for x in report.splitlines() if "certificate SHA-256 digest:" in x))
    print("APK v1, v2, v3 and ZIP alignment OK")


if __name__=="__main__":
    verify_apk(sys.argv[1])
