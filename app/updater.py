"""Manual, signed updates from the official public GitHub releases."""
from __future__ import annotations
import base64
import hashlib
import http.client
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

import update_worker as worker

ROOT = Path(__file__).resolve().parent.parent
CONFIG = json.loads((ROOT / "site/release.json").read_text("utf-8"))
VERSION = CONFIG["version"]
APP = "study.tingdu.reader"
REPO = "jiaziyi6666-dot/TingDu"
BASE = f"https://github.com/{REPO}/releases"
API = f"https://api.github.com/repos/{REPO}/releases/latest"
MANIFEST = "TingDu-update.json"
SMALL = "TingDu-Windows-core.zip"
FULL = "TingDu-Windows-x64.zip"
FRAME = b"TingDu signed release v1\n"
HOSTS = {"github.com", "api.github.com", "release-assets.githubusercontent.com",
         "objects.githubusercontent.com", "github-releases.githubusercontent.com"}
REUSE = ("appdata/runtime/", "appdata/site/sound/", "appdata/model/")
BUDGET = 2 * 1024**3


class Invalid(ValueError):
    """Untrusted or unsupported release."""


class NeedFull(Exception):
    """The installed base does not exactly match the published static files."""


def version_tuple(s):
    if not isinstance(s, str) or not re.fullmatch(r"(?:0|[1-9]\d{0,5})(?:\.(?:0|[1-9]\d{0,5})){2}", s, re.ASCII):
        raise Invalid("版本号无效。")
    return tuple(map(int, s.split(".")))


def verify_manifest(data, config=CONFIG):
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding
    try:
        outer = json.loads(data)
        raw = base64.b64decode(outer["payload"], validate=True)
        sig = base64.b64decode(outer["signature"], validate=True)
        key = serialization.load_der_public_key(base64.b64decode(config["key"], validate=True))
        key.verify(sig, FRAME + raw, padding.PKCS1v15(), hashes.SHA256())
        obj = json.loads(raw)
        version_tuple(obj["version"])
        if obj["schema"] != 1 or obj["app"] != APP or not isinstance(obj["notes"], list):
            raise ValueError
        if not all(isinstance(x, str) and len(x) <= 800 for x in obj["notes"]):
            raise ValueError
        if type(obj["code"]) != int or not 0 < obj["code"] < 2100000000:
            raise ValueError
        for name in [FULL] + ([SMALL] if SMALL in obj["assets"] else []):
            a = obj["assets"][name]
            if not re.fullmatch("[0-9a-f]{64}", a["sha256"]) or type(a["size"]) != int or not 0 < a["size"] < BUDGET:
                raise ValueError
        return obj
    except Exception as ex:
        raise Invalid("版本清单签名或格式校验失败，已停止更新。") from ex


def checked_url(url):
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme != "https" or parsed.hostname not in HOSTS or parsed.port not in (None, 443) or parsed.username is not None:
        raise Invalid("下载地址不属于受信任的 GitHub 发行服务。")
    return url


class Redirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return super().redirect_request(req, fp, code, msg, headers, checked_url(newurl))


def fetch(url, offset=0, timeout=20):
    headers = {"User-Agent": "TingDu-Windows/" + VERSION, "Accept-Encoding": "identity",
               "Cache-Control": "no-cache"}
    if offset:
        headers["Range"] = "bytes=%d-" % offset
    request = urllib.request.Request(checked_url(url), headers=headers)
    return urllib.request.build_opener(Redirect()).open(request, timeout=timeout)


def small_get(url, limit=65536):
    with fetch(url, timeout=12) as r:
        data = r.read(limit + 1)
        if r.status != 200 or len(data) > limit:
            raise Invalid("GitHub 返回的版本清单无效。")
        return data


def check_latest():
    # Prefer the canonical latest endpoint. API fallback also excludes draft and prerelease builds.
    try:
        return verify_manifest(small_get(BASE + "/latest/download/" + MANIFEST))
    except (OSError, http.client.HTTPException):
        data = json.loads(small_get(API, 1024 * 1024))
        if data.get("draft") is not False or data.get("prerelease") is not False:
            raise Invalid("暂未找到稳定版。")
        version = data["tag_name"].removeprefix("v")
        version_tuple(version)
        rel = verify_manifest(small_get(f"{BASE}/download/v{version}/{MANIFEST}"))
        if rel["version"] != version:
            raise Invalid("版本标签与签名清单不匹配。")
        return rel


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def safe_file(name):
    parts = name.split("/")
    if (len(name) > 300 or parts[0] not in worker.OWNED or
        any(not p or p in (".", "..") or p.endswith((" ", ".")) or
            re.search(r'[\x00-\x1f:\\*?"<>|]', p) or
            re.match(r'(?i)^(con|prn|aux|nul|com\d|lpt\d)(\.|$)', p) for p in parts)):
        raise Invalid("安装包内含无效路径。")
    return Path(*parts)


def safe_folder(path):
    if path.is_symlink() or getattr(path, "is_junction", lambda: False)():
        raise Invalid("不能在链接目录安装更新。")
    path.mkdir(parents=True, exist_ok=True)


def assemble(archive, stage, root, expected, partial=False, check=lambda: None):
    """Unpack into a new folder. A core package only reuses byte-identical files."""
    stage.mkdir()
    with zipfile.ZipFile(archive) as z:
        if len(z.filelist) > 20000 or sum(e.file_size for e in z.filelist) >= BUDGET:
            raise Invalid("安装包大小异常。")
        seen = set()
        for entry in z.filelist:
            check()
            if partial and entry.filename == "reuse.json":
                continue
            if not entry.filename.startswith("听读-Windows/"):
                raise Invalid("安装包缺少应用根目录。")
            rel = entry.filename.split("/", 1)[1]
            dest = stage / safe_file(rel)
            if rel.casefold() in seen or (entry.external_attr >> 16) & 0o170000 == 0o120000:
                raise Invalid("安装包存在重名或链接文件。")
            seen.add(rel.casefold())
            dest.parent.mkdir(exist_ok=True, parents=True)
            with z.open(entry) as src, dest.open("xb") as out:
                shutil.copyfileobj(src, out, 1024**2)
        if partial:
            refs = json.loads(z.read("reuse.json"))
            if not isinstance(refs, dict) or len(refs) > 20000:
                raise Invalid("复用文件清单不完整。")
            for rel, sha in refs.items():
                check()
                path = safe_file(rel)
                if not rel.startswith(REUSE) or not re.fullmatch("[0-9a-f]{64}", sha):
                    raise Invalid("复用文件清单无效。")
                old = root / path
                if not old.is_file() or not old.resolve().is_relative_to(root.resolve()):
                    raise NeedFull()
                out = stage / path
                out.parent.mkdir(exist_ok=True, parents=True)
                with old.open("rb") as f, out.open("xb") as g:
                    shutil.copyfileobj(f, g, 1024**2)
                if digest(out) != sha:
                    raise NeedFull()
    if not all((stage / p).is_file() for p in worker.REQUIRED):
        raise Invalid("安装包缺少必需文件。")
    newcfg = json.loads((stage / "appdata/site/release.json").read_text("utf8"))
    if newcfg["version"] != expected or newcfg["key"] != CONFIG["key"]:
        raise Invalid("下载包的版本或签名身份与清单不一致。")
    # Media components are locally installed and not included in the public distribution.
    for rel in ("appdata/runtime/ffmpeg.exe", "appdata/runtime/lib/espeakng_loader"):
        existing = root / rel
        target = stage / rel
        if not existing.exists() or target.exists():
            continue
        if not existing.resolve().is_relative_to(root.resolve()) or existing.is_symlink() or existing.is_junction():
            raise Invalid("本地朗读组件位置异常。")
        if existing.is_file():
            shutil.copy2(existing, target)
        else:
            for file in existing.rglob("*"):
                if file.is_symlink() or file.is_junction():
                    raise Invalid("朗读组件包含外部链接。")
                if file.is_file() and "__pycache__" not in file.parts:
                    dest = target / file.relative_to(existing)
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(file, dest)


def download(version, filename, info, folder, progress, cancel):
    sha, total = info["sha256"], info["size"]
    target = folder / (sha + ".zip")
    partial = folder / (sha + ".part")
    if target.exists():
        if target.stat().st_size == total and digest(target) == sha:
            return target
        target.unlink()
    if partial.is_symlink() or target.is_symlink():
        raise Invalid("下载缓存位置异常。")
    url = f"{BASE}/download/v{version}/{filename}"
    for attempt in range(3):
        cancel()
        start = partial.stat().st_size if partial.exists() else 0
        if start == total:
            break
        if start > total:
            partial.unlink()
            start = 0
        try:
            with fetch(url, start, timeout=35) as resp:
                if resp.status == 200:
                    start = 0
                elif resp.status != 206 or not resp.headers.get("Content-Range", "").startswith(f"bytes {start}-"):
                    raise Invalid("服务器返回了错误的续传位置。")
                with partial.open("ab" if start else "wb") as dst:
                    count = start
                    while True:
                        cancel()
                        chunk = resp.read(128 * 1024)
                        if not chunk:
                            break
                        count += len(chunk)
                        if count > total:
                            raise Invalid("更新文件超出签名清单中的大小。")
                        dst.write(chunk)
                        progress(count, total)
                if count == total:
                    break
                raise ConnectionError("incomplete transfer")
        except urllib.error.HTTPError as exc:
            if exc.code == 416 and start:
                partial.unlink(missing_ok=True)
                continue
            if exc.code < 500 or attempt == 2:
                raise
        except (OSError, http.client.HTTPException):
            if attempt == 2:
                raise
        time.sleep(attempt + 1)
    cancel()
    if not partial.exists() or partial.stat().st_size != total or digest(partial) != sha:
        partial.unlink(missing_ok=True)
        raise Invalid("下载文件的 SHA-256 校验失败，请重新下载。")
    partial.replace(target)
    return target


def error_message(e):
    if isinstance(e, Invalid):
        return str(e)
    if isinstance(e, PermissionError):
        return "目录不可写，请将听读完整解压到有写入权限的文件夹。"
    if isinstance(e, urllib.error.HTTPError):
        if e.code == 404:
            return "当前无法取得正式版文件，请稍后重试。"
        return "GitHub 暂时不可用（HTTP %d），请稍后重试。" % e.code
    if isinstance(e, OSError) and getattr(e, "errno", 0) == 28:
        return "磁盘空间不足，请清理空间后重试。"
    if isinstance(e, (ConnectionError, OSError, http.client.HTTPException)):
        return "连接 GitHub 失败或下载中断。请检查网络后重试，离线练习不受影响。"
    return "更新包无法读取或安装，请重试或从 GitHub 下载完整安装包。"


class Updates:
    def __init__(self, root=ROOT.parent):
        self.root = root
        self.cache = root / ".tingdu-update"
        self.lock = threading.RLock()
        self.state = {"status": "idle", "current": VERSION, "platform": "windows"}
        self.release = None
        self.package = None
        self.cancel = threading.Event()
        self.dispatched = False
        self.full_only = False
        self.active = False

    def report(self, **kw):
        with self.lock:
            self.state.update(kw)

    def cancelled(self):
        if self.cancel.is_set():
            raise InterruptedError

    def check(self):
        rel = check_latest()
        self.cancelled()
        self.release = rel
        self.full_only = False
        if version_tuple(rel["version"]) <= version_tuple(VERSION):
            self.report(status="current", latest=rel["version"])
            return
        filename = SMALL if SMALL in rel["assets"] else FULL
        self.report(status="available", latest=rel["version"], notes=rel["notes"],
                    size=rel["assets"][filename]["size"], small=filename == SMALL)

    def load(self):
        rel = self.release
        name = FULL if self.full_only or SMALL not in rel["assets"] else SMALL
        info = rel["assets"][name]
        safe_folder(self.cache)
        if shutil.disk_usage(self.root).free < info["size"] + 750 * 1024**2:
            raise Invalid("安装新版本并保留旧版需要更多空间，请至少预留 1.5 GB。")
        def progress(got, total):
            self.report(received=got, size=total)
        self.package = download(rel["version"], name, info, self.cache, progress, self.cancelled)
        self.cancelled()
        self.report(status="ready", received=info["size"])

    def install(self, callback):
        rel = self.release
        core = not self.full_only and SMALL in rel["assets"]
        info = rel["assets"][SMALL if core else FULL]
        if digest(self.package) != info["sha256"]:
            self.package = None
            raise Invalid("下载文件已变更，请重新下载。")
        tmp = Path(tempfile.mkdtemp(prefix="stage-", dir=self.cache))
        try:
            assemble(self.package, tmp / "new", self.root, rel["version"], core, self.cancelled)
            self.cancelled()
            helper = tmp / "helper"
            helper.mkdir()
            for file in (self.root / "appdata/runtime").iterdir():
                if file.is_file() and file.suffix.lower() in (".dll", ".exe", ".zip", "._pth", ".pyd"):
                    shutil.copy2(file, helper / file.name)
            shutil.copy2(worker.__file__, helper / "update_worker.py")
            parent = int(os.environ.get("TINGDU_PARENT_PID", "0"))
            plan = {"version": rel["version"], "desktop": bool(parent),
                    "parent": parent, "server": os.getpid()}
            (tmp / "plan.json").write_text(json.dumps(plan), "utf8")
            callback(tmp)
        except Exception:
            shutil.rmtree(tmp, ignore_errors=True)
            raise
        self.dispatched = True
        self.report(status="installing")

    def run(self, action, callback):
        try:
            if action == "check":
                self.check()
            elif action == "download":
                self.load()
            else:
                self.install(callback)
        except NeedFull:
            self.full_only = True
            self.package = None
            self.report(status="available", small=False, size=self.release["assets"][FULL]["size"],
                        message="本机部分资源与新版不匹配，请改用完整包。")
        except InterruptedError:
            self.report(status="available" if self.release else "idle", message="操作已取消。")
        except Exception as e:
            self.report(status="failed", retry="download" if action != "check" else "check",
                        message=error_message(e))
        finally:
            with self.lock:
                self.active = False

    def action(self, op, callback=None):
        with self.lock:
            if op == "cancel" and self.state["status"] in ("checking", "downloading"):
                self.cancel.set()
                self.state["status"] = "cancelling"
            elif not self.active and not self.dispatched and op in ("check", "download", "install"):
                if op == "check":
                    self.release = None
                    self.package = None
                    self.state = {"current": VERSION, "platform": "windows"}
                elif self.release is None or version_tuple(self.release["version"]) <= version_tuple(VERSION):
                    raise ValueError("请先检查新版。")
                if op == "install" and (not self.package or self.state["status"] != "ready"):
                    raise ValueError("请先下载并校验更新文件。")
                self.active = True
                self.cancel.clear()
                self.report(status={"check": "checking", "download": "downloading", "install": "preparing"}[op],
                            message="", received=0)
                threading.Thread(target=self.run, args=(op, callback), daemon=True).start()
            return dict(self.state)

    def dispatch(self, tmp):
        from store import GUARD
        import produce
        with GUARD:
            if produce.info() or getattr(sys.modules.get("pairing"), "wifi", None):
                raise Invalid("请等待生成或设备同步完成，再安装更新。")
            subprocess.Popen([str(tmp / "helper/python.exe"), "-B", "-X", "utf8", "update_worker.py"],
                             cwd=tmp / "helper", creationflags=worker.NO_WINDOW,
                             stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            self.dispatched = True
            (tmp / "go").touch()
        if "--pipe" in sys.argv:
            print("TINGDU_UPDATE_EXIT", flush=True)
        else:
            threading.Timer(1.8, self.shutdown).start()
