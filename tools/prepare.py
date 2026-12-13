"""Extract pinned run-time dependencies and course audio from the 1.0 release."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import urllib.request
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / "build"
PC = DIST / "听读-Windows"
ORT = "onnxruntime-android-1.22.0.aar"
ORT_URL = "https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/" + ORT
ORT_SHA = "04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2"
PINS = {p: h for h, p in (line.split() for line in (ROOT / "tools/SHA256SUMS.txt").read_text("ascii").splitlines())}

def verify(path, digest):
    with path.open("rb") as f:
        if hashlib.file_digest(f, "sha256").hexdigest() != digest:
            raise ValueError(f"SHA-256 校验失败，请确认使用的是 v1.0.0 文件。{path}")

def unpack(archive, member, path):
    path.parent.mkdir(exist_ok=True, parents=True)
    with archive.open(member) as src, path.open("wb") as dst:
        shutil.copyfileobj(src, dst)

def resources(z, prefix):
    for i in range(1, 1001):
        for voice in "ab":
            path = f"site/sound/{i}{voice}.mp3"
            unpack(z, prefix + path, ROOT / path)

def windows(path):
    verify(path, PINS["TingDu-Windows-x64.zip"])
    with ZipFile(path) as z:
        resources(z, "听读-Windows/appdata/")
        for name in z.namelist():
            if name.startswith(("听读-Windows/appdata/app/", "听读-Windows/appdata/site/")) or name.endswith("听读.exe"):
                continue
            if name.startswith("听读-Windows/") and not name.endswith("/"):
                unpack(z, name, DIST / name)
    core = PC / "appdata"
    for folder in ["app", "site", "notice"]:
        shutil.copytree(ROOT / folder, core / folder, dirs_exist_ok=True, ignore=shutil.ignore_patterns("__pycache__"))
    for src, dst in [("install_media.py",core/"install_media.py"),("install_media.cmd",PC/"安装朗读组件.cmd"),
                     ("ReadFirst.txt",PC/"先读我.txt"),("Windows-components.txt",core/"notice/Windows-components.txt")]:
        shutil.copyfile(ROOT/"desktop"/src,dst)
    shutil.copyfile(ROOT/"desktop/Listen.cs",core/"notice/Listen.cs")
    csc = Path(os.environ["WINDIR"]) / "Microsoft.NET/Framework64/v4.0.30319/csc.exe"
    subprocess.run([str(csc),"/nologo","/target:winexe","/optimize+","/platform:x64","/codepage:65001",
                    "/win32icon:"+str(ROOT/"desktop/app.ico"),"/r:System.Drawing.dll","/r:System.Windows.Forms.dll",
                    "/r:"+str(core/"Microsoft.Web.WebView2.Core.dll"),"/r:"+str(core/"Microsoft.Web.WebView2.WinForms.dll"),
                    "/out:"+str(PC/"听读.exe"),str(ROOT/"desktop/Listen.cs")],cwd=ROOT,check=True)
    print("Windows", PC)

def android(path, aar):
    verify(path, PINS["TingDu-Android.apk"])
    d = ROOT / "android"
    if not aar:
        aar = DIST / ORT
        if not aar.exists():
            with urllib.request.urlopen(ORT_URL,timeout=90) as src, aar.open("wb") as dst:
                shutil.copyfileobj(src,dst)
    verify(aar, ORT_SHA)
    with ZipFile(path) as z:
        resources(z, "assets/")
        unpack(z, "assets/model/compact.onnx",d/"compact.onnx")
        for name in ("words.tsv","voice.bin","vocab.txt"):
            unpack(z,"assets/model/"+name,d/"models"/name)
    with ZipFile(aar) as z:
        for name in z.namelist():
            if name=="classes.jar" or re.fullmatch(r"jni/(?:arm64-v8a|armeabi-v7a|x86_64|x86)/[^/]+\.so",name):
                unpack(z,name,d/"libs/ort"/name)
    print("Android 资源已就绪。接下来运行 android/build.ps1。")

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--windows",type=Path,metavar="ZIP")
    p.add_argument("--android",type=Path,metavar="APK")
    p.add_argument("--aar",type=Path,help="Optional local ONNX Runtime Android 1.22.0 AAR")
    args=p.parse_args()
    if not args.android and not args.windows:
        p.error("请提供 --windows 或 --android")
    DIST.mkdir(exist_ok=True)
    if args.windows:
        windows(args.windows)
    if args.android:
        android(args.android,args.aar)
