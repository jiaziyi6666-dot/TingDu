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
            if "blocks" in a or "blockSize" in a or "sample" in a:
                unit = a["blockSize"]
                if (type(unit) != int or not 65536 <= unit <= 8388608 or not isinstance(a["blocks"],list)
                        or len(a["blocks"]) != (a["size"] + unit - 1)//unit
                        or not all(re.fullmatch("[0-9a-f]{64}", h) for h in a["blocks"] + [a["sample"]])):
                    raise ValueError
        return obj
    except Exception as ex:
        raise Invalid("版本清单签名或格式校验失败，已停止更新。") from ex


# Mirror hosts are supplied by the installed app, never by an HTTP redirect.
# User-added sources are opt-in, local to this installation, and can be removed.
GITHUB = "github"
MIRRORS = tuple(CONFIG.get("mirrors", ()))
SAMPLE = 65536


def custom_host(value):
    name = str(value).strip().lower().removeprefix("https://").rstrip("/")
    label = r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
    if (len(name) > 253 or not re.fullmatch(rf"(?:{label}\.)+[a-z]{{2,63}}", name)
            or name in HOSTS or name in MIRRORS
            or name.endswith((".internal", ".localhost", ".local", ".lan", ".home", ".arpa"))):
        raise Invalid("请填写公共 HTTPS 镜像域名，不含路径、端口或凭据。")
    return name


def public_host(host):
    import ipaddress
    import socket
    for record in socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM):
        addr = ipaddress.ip_address(record[4][0])
        if not addr.is_global or addr.is_multicast:
            raise Invalid("自定义镜像必须使用公网地址。")


def via(source, url):
    if source == GITHUB:
        return url
    return f"https://{source}/" + url


def checked_url(url, source=GITHUB):
    parsed = urllib.parse.urlsplit(url)
    allowed = HOSTS if source == GITHUB else (source,)
    if (parsed.scheme != "https" or parsed.hostname not in allowed
            or parsed.port not in (None, 443) or parsed.username is not None):
        raise Invalid("下载地址或重定向不在所选线路内。")
    return url


class Redirect(urllib.request.HTTPRedirectHandler):
    def __init__(self, source=GITHUB):
        self.source = source

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return super().redirect_request(req, fp, code, msg, headers, checked_url(newurl, self.source))


def fetch(url, offset=0, timeout=20, *, source=GITHUB, end=None):
    if source not in (GITHUB, *MIRRORS):
        public_host(custom_host(source))
    headers = {"User-Agent": "TingDu-Windows/" + VERSION, "Accept-Encoding": "identity",
               "Cache-Control": "no-cache"}
    if offset or end is not None:
        headers["Range"] = f"bytes={offset}-" + ("" if end is None else str(end))
    request = urllib.request.Request(checked_url(via(source, url), source), headers=headers)
    return urllib.request.build_opener(Redirect(source)).open(request, timeout=timeout)


def small_get(url, limit=65536, source=GITHUB):
    with fetch(url, timeout=9, source=source) as r:
        data = r.read(limit + 1)
        if r.status != 200 or len(data) > limit:
            raise Invalid("版本清单大小或状态异常。")
        return data


def check_latest(source=GITHUB):
    try:
        return verify_manifest(small_get(BASE + "/latest/download/" + MANIFEST, source=source))
    except (OSError, http.client.HTTPException):
        if source != GITHUB:
            raise
        data = json.loads(small_get(API, 1024 * 1024))
        if data.get("draft") is not False or data.get("prerelease") is not False:
            raise Invalid("暂未找到稳定版。")
        version = data["tag_name"].removeprefix("v")
        version_tuple(version)
        rel = verify_manifest(small_get(f"{BASE}/download/v{version}/{MANIFEST}"))
        if rel["version"] != version:
            raise Invalid("版本标签与签名清单不匹配。")
        return rel


def race(sources, job, cancel, seconds=12, grace=2.0):
    """Bound the wait for slow DNS/CDNs. Only the caller publishes results."""
    import queue
    inbox = queue.Queue()
    def test(source):
        try:
            inbox.put((source, job(source)))
        except Exception as err:
            inbox.put((source, err))
    for name in sources:
        threading.Thread(target=test, args=(name,), daemon=True).start()
    until = time.monotonic() + seconds
    results = {}
    while len(results) < len(sources) and time.monotonic() < until:
        cancel()
        try:
            name, value = inbox.get(timeout=.15)
        except queue.Empty:
            continue
        results[name] = value
        if not isinstance(value, Exception):
            until = min(until, time.monotonic() + grace)
    return results


def interval(resp, start, total, last=None):
    """Never treat an entire file returned to a Range request as a continuation."""
    if resp.headers.get("Content-Encoding", "identity").lower() != "identity":
        raise Invalid("该线路改变了文件编码。")
    if last is None and not start and resp.status == 200:
        end = total - 1
    else:
        found = re.fullmatch(r"bytes (\d+)-(\d+)/(\d+)", resp.headers.get("Content-Range", "").strip(), re.I)
        if resp.status != 206 or not found:
            raise Invalid("该线路不支持断点续传。")
        begin, end, whole = map(int, found.groups())
        if begin != start or whole != total or not start <= end < total or (last is not None and end != last):
            raise Invalid("续传位置或文件大小不符。")
    length = resp.headers.get("Content-Length")
    if length is not None and int(length) != end - start + 1:
        raise Invalid("线路返回的长度有误。")
    return end + 1


def test_source(source, url, info):
    total = info["size"]
    start = total // 2
    last = min(total, start + SAMPLE) - 1
    tic = time.monotonic()
    with fetch(url, start, 9, source=source, end=last) as r:
        interval(r, start, total, last)
        buf = r.read(last - start + 2)
        if (len(buf) != last - start + 1 or
                ("sample" in info and hashlib.sha256(buf).hexdigest() != info["sample"])):
            raise Invalid("测速数据校验不通过。")
    elapsed = max(.001, time.monotonic() - tic)
    return {"speed": int(len(buf) / elapsed), "latency": int(elapsed * 1000), "status": "ok"}


def verify_prefix(part, info, cancel):
    """Revalidate existing complete blocks. Retain the incomplete tail for the next read."""
    unit = info.get("blockSize")
    if not part.exists():
        return 0
    start = part.stat().st_size
    if start > info["size"]:
        raise Invalid("暂存文件大小异常，已停止写入。")
    if unit:
        with part.open("r+b") as f:
            for i, sha in enumerate(info["blocks"]):
                pos = i * unit
                count = min(unit, info["size"] - pos)
                if pos + count > start:
                    break
                cancel()
                if hashlib.sha256(f.read(count)).hexdigest() != sha:
                    f.truncate(pos)
                    return pos
    return start


def stream_into(resp, partial, start, stop_at, info, cancel, progress):
    total, unit = info["size"], info.get("blockSize")
    count = start
    hasher = hashlib.sha256()
    if unit and count % unit:
        with partial.open("rb") as prefix:
            prefix.seek(count - count % unit)
            hasher.update(prefix.read(count % unit))
    with partial.open("ab", buffering=0) as f:
        if f.tell() != count:
            raise Invalid("暂存文件大小已变化，请重试。")
        read = getattr(resp, "read1", resp.read)
        while count < stop_at:
            cancel()
            limit = min(stop_at - count, 65536)
            if unit:
                limit = min(limit, unit - count % unit)
            chunk = read(limit)
            cancel()
            if not chunk or len(chunk) > limit:
                raise ConnectionError("incomplete response")
            if unit:
                hasher.update(chunk)
                after = count + len(chunk)
                if after % unit == 0 or after == total:
                    index = count // unit
                    if hasher.hexdigest() != info["blocks"][index]:
                        # Never discard the prefix a different source supplied at handoff.
                        keep = max(start, index * unit)
                        f.truncate(keep)
                        progress(keep, total)
                        raise Invalid("分块校验失败，保留已验证的数据。")
                    hasher = hashlib.sha256()
            if f.write(chunk) != len(chunk):
                raise OSError("short write")
            count += len(chunk)
            progress(count, total)
    return count


class ChangeRoute(Exception):
    pass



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


def download(version, filename, info, folder, progress, cancel, routes=None):
    sha, total = info["sha256"], info["size"]
    target = folder / (sha + ".zip")
    partial = folder / (sha + ".part")
    if partial.is_symlink() or target.is_symlink():
        raise Invalid("下载缓存位置异常。")
    if target.is_file() and target.stat().st_size == total and digest(target) == sha:
        return target
    url = f"{BASE}/download/v{version}/{filename}"
    start = verify_prefix(partial, info, cancel)
    progress(start, total)
    failed, previous = set(), None
    seen = routes.revision if routes else 0
    last_error = None
    while start < total:
        cancel()
        if routes:
            with routes.lock:
                if routes.revision != seen:
                    failed.clear()
                    seen = routes.revision
                route, rev = routes.begin(failed, previous)
            if route is None:
                raise Invalid("线路暂时不可用，已保留下载进度。请换源后继续下载。") from last_error
        else:
            route, rev = GITHUB, 0
        def guard():
            cancel()
            if routes and rev != routes.revision:
                raise ChangeRoute()
        try:
            guard()
            args = {} if route == GITHUB else {"source": route}
            with fetch(url, start, timeout=15, **args) as resp:
                guard()
                limit = interval(resp, start, total)
                if routes:
                    routes.connected(route, rev, resp)
                start = stream_into(resp, partial, start, limit, info, guard, progress)
                previous = route
        except (ChangeRoute, OSError, http.client.HTTPException, Invalid) as e:
            cancel()
            start = partial.stat().st_size if partial.exists() else 0
            if isinstance(e, PermissionError) or getattr(e, "errno", 0) == 28:
                raise
            if routes and rev != routes.revision:
                if routes.current:
                    previous = routes.current
                failed.clear()
                continue
            if not routes:
                raise
            failed.add(route)
            routes.unavailable(route, e)
            last_error = e
        finally:
            if routes:
                routes.response = None
    cancel()
    if not partial.is_file() or partial.stat().st_size != total or digest(partial) != sha:
        if partial.is_file() and not info.get("blocks"):
            partial.replace(folder / (sha + ".invalid"))
        raise Invalid("完整文件校验失败，已停止安装。请换源重试。")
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
        return "下载线路暂不可用（HTTP %d），请稍后重试。" % e.code
    if isinstance(e, OSError) and getattr(e, "errno", 0) == 28:
        return "磁盘空间不足，请清理空间后重试。"
    if isinstance(e, (ConnectionError, OSError, http.client.HTTPException)):
        return "下载中断，请更换下载源后重试，离线练习不受影响。"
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
        self.revision = 0
        self.current = ""
        self.scores = {}
        self.response = None
        self.testing = False
        self.preferred = "auto"
        self.extras = []
        self.mirrors = list(MIRRORS)
        self.saved = self.cache / "routes.json"
        try:
            if self.saved.stat().st_size <= 4096 and not self.saved.is_symlink():
                prefs = json.loads(self.saved.read_text("utf8"))
                self.extras = [custom_host(h) for h in prefs.get("custom", [])][:4]
                if prefs.get("source") in self.sources():
                    self.preferred = prefs["source"]
        except (OSError, ValueError, TypeError, AttributeError):
            pass

    def sources(self):
        return list(dict.fromkeys([GITHUB, *self.mirrors, *self.extras]))

    def save(self, preferred, extras):
        safe_folder(self.cache)
        tmp = self.saved.with_suffix(".tmp")
        if tmp.is_symlink() or self.saved.is_symlink():
            raise Invalid("线路设置位置异常。")
        tmp.write_text(json.dumps({"source":preferred, "custom":extras}), "utf8")
        tmp.replace(self.saved)
        self.extras = extras
        self.preferred = preferred

    def interrupt(self):
        resp = self.response
        if resp is not None:
            try:
                import socket
                resp.fp.raw._sock.shutdown(socket.SHUT_RDWR)
            except (AttributeError, OSError):
                pass

    def choose(self, source):
        if source != "auto" and source not in self.sources():
            raise Invalid("请选择已有线路。")
        if self.preferred == source and (source == "auto" or source == self.current):
            return
        self.save(source, self.extras)
        if source == "auto" and self.release and not self.testing and self.state["status"] in ("available","downloading","failed","current"):
            self.start_test()
            return
        if source != self.current or self.state.get("switching"):
            self.switch()

    def switch(self):
        if self.state["status"] == "downloading" and self.state.get("received",0) < self.state["size"]:
            self.revision += 1
            self.report(switching=True, message="正在切换线路，已下载的数据会保留。")
            self.interrupt()

    def ranked(self):
        return sorted(self.sources(), key=lambda s: -self.scores.get(s, {}).get("speed", 0))

    def begin(self, failed, previous):
        with self.lock:
            order = self.ranked()
            if self.preferred != "auto":
                order = [self.preferred]
                if previous and previous not in order:
                    order.append(previous)
            src = next((s for s in order if s not in failed), None)
            self.report(connecting=src or "", speed=0)
            return src, self.revision

    def connected(self, src, rev, resp):
        with self.lock:
            if rev != self.revision:
                raise ChangeRoute()
            self.cancelled()
            self.response = resp
            self.current = src
            self.tick = time.monotonic()
            self.last = self.state.get("received", 0)
            self.report(connecting="", switching=False, speed=0,
                        message="所选线路暂不可用，已回到原线路续传。" if self.preferred not in ("auto",src) else "")

    def unavailable(self, src, error):
        with self.lock:
            self.scores[src] = {"status":"invalid" if isinstance(error,Invalid) else "offline"}
            self.report(switching=True, message="线路中断，正在尝试续传。", speed=0)

    def report(self, **kw):
        with self.lock:
            self.state.update(kw)

    def cancelled(self):
        if self.cancel.is_set():
            raise InterruptedError

    def filename(self):
        return FULL if self.full_only or SMALL not in self.release["assets"] else SMALL

    def cache_size(self):
        if self.release is None:
            return 0
        info = self.release['assets'][self.filename()]
        try:
            file = self.cache/(info['sha256']+'.part')
            return min(file.stat().st_size,info['size']) if not file.is_symlink() else 0
        except OSError:
            return 0

    def measure(self, rel, name, sources, cancel, grace=8):
        url = BASE + "/download/v" + rel["version"] + "/" + name
        info = rel["assets"][name]
        results = race(sources, lambda s: test_source(s, url, info), cancel, seconds=15, grace=grace)
        cancel()
        with self.lock:
            for s in sources:
                r = results.get(s)
                self.scores[s] = r if isinstance(r, dict) else {
                    "status": "invalid" if isinstance(r, Invalid) else "offline"}

    def start_test(self):
        self.testing = True
        threading.Thread(target=self.retest, args=(self.release,self.filename(),self.sources()), daemon=True).start()

    def retest(self, rel, name, sources):
        try:
            self.measure(rel, name, sources, lambda: None)
            with self.lock:
                top = self.ranked()[0]
                if (self.preferred == "auto" and top != self.current and
                        self.scores.get(top,{}).get("speed",0) and not self.state.get("switching")):
                    self.switch()
        finally:
            with self.lock:
                self.testing = False

    def check(self, all_sources=False):
        with self.lock:
            ids = self.sources() if all_sources or self.preferred == "auto" else [self.preferred]
        found = race(ids, lambda s: check_latest(s), self.cancelled, seconds=17, grace=2.5)
        self.cancelled()
        valid = [(k,v) for k,v in found.items() if isinstance(v,dict)]
        if not valid:
            raise Invalid("未取得可信的版本清单，请切换下载源后重试。")
        origin, rel = max(valid,key=lambda p: version_tuple(p[1]['version']))
        if version_tuple(rel["version"]) < version_tuple(VERSION):
            raise Invalid("线路中的清单比本机版本旧，请更换线路或稍后重试。")
        with self.lock:
            self.release = rel
            self.full_only = False
            self.report(latest=rel["version"],checkedVia=origin)
        if rel.get("assets"):
            name = self.filename()
            info = rel["assets"][name]
            self.report(size=info["size"], small=name==SMALL, probing=True)
            self.measure(rel,name,ids,self.cancelled,8 if all_sources else 3.5)
        self.cancelled()
        if version_tuple(rel["version"]) == version_tuple(VERSION):
            self.report(status="current",probing=False)
        else:
            self.report(status="available", notes=rel["notes"], probing=False, received=self.cache_size())

    def load(self):
        rel = self.release
        name = self.filename()
        info = rel["assets"][name]
        safe_folder(self.cache)
        if shutil.disk_usage(self.root).free < info["size"] - self.cache_size() + 750 * 1024**2:
            raise Invalid("安装新版本并保留旧版需要更多空间，请至少预留 1.5 GB。")
        self.tick = time.monotonic()
        self.last = self.cache_size()
        def progress(got, total):
            now = time.monotonic()
            with self.lock:
                if now - self.tick >= .5:
                    rate = max(0,int((got-self.last)/(now-self.tick)))
                    self.report(speed=rate)
                    self.tick, self.last = now, got
                self.report(received=got, size=total)
        self.package = download(rel["version"], name, info, self.cache, progress, self.cancelled, self)
        self.cancelled()
        self.report(status="ready", received=info["size"], message="")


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
            if action in ("check","test"):
                self.check(action == "test")
            elif action == "download":
                self.load()
            else:
                self.install(callback)
        except NeedFull:
            self.full_only = True
            self.package = None
            with self.lock:
                self.scores.clear()
            self.report(status="available", small=False, size=self.release["assets"][FULL]["size"],
                        received=self.cache_size(), message="本机部分资源与新版不匹配，请改用完整包。")
        except InterruptedError:
            self.report(status="available" if action == "download" else "idle",
                        message="已暂停，保留下载进度。" if action == "download" else "已取消检查。")
        except Exception as e:
            self.report(status="failed", retry="download" if action == "download" else "check",
                        message=error_message(e))
        finally:
            with self.lock:
                if action == "download" and self.state["status"] not in ("ready","installing"):
                    self.report(received=self.cache_size())
                if self.state["status"] == "cancelling":
                    self.report(status="available" if action == "download" else "idle")
                self.report(probing=False,connecting="",switching=False,speed=0)
                self.active = False

    def snapshot(self):
        data = dict(self.state)
        if data.get("speed") and time.monotonic() - self.tick > 2:
            data["speed"] = 0
        data.update(source=self.preferred, using=self.current, testing=self.testing,
                    sources=[{"id":s, "custom":s in self.extras, **self.scores.get(s, {})}
                             for s in self.sources()])
        return data

    def action(self, op, callback=None, data=None):
        data = data or {}
        with self.lock:
            if op == "source":
                self.choose(data.get("source"))
            elif op in ("addSource","removeSource"):
                if self.active or self.testing:
                    raise Invalid("请在测速或下载结束后编辑线路。")
                src = custom_host(data.get("source",""))
                if op == "addSource":
                    if len(self.extras) >= 4 or src in self.sources():
                        raise Invalid("线路已存在或超过 4 个自定义镜像。")
                    self.save(self.preferred, self.extras + [src])
                elif src in self.extras:
                    self.save("auto" if self.preferred == src else self.preferred, [s for s in self.extras if s!=src])
                    self.scores.pop(src, None)
            elif op == "cancel" and self.state["status"] in ("checking", "downloading"):
                self.cancel.set()
                self.state["status"] = "cancelling"
                self.interrupt()
            elif op == "test" and self.release and not self.testing and self.state["status"] not in (
                    "checking","preparing","cancelling","installing"):
                self.start_test()
            elif not self.active and not self.dispatched and (not self.testing or op in ("download","install")) and op in ("check", "test", "download", "install"):
                if op in ("check","test"):
                    self.release = None
                    self.package = None
                    self.scores = {}
                    self.current = ""
                    self.state = {"current": VERSION, "platform": "windows"}
                elif self.release is None or version_tuple(self.release["version"]) <= version_tuple(VERSION):
                    raise ValueError("请先检查新版。")
                if op == "install" and (not self.package or self.state["status"] != "ready"):
                    raise ValueError("请先下载并校验更新文件。")
                self.active = True
                self.cancel.clear()
                self.report(status={"check":"checking","test":"checking","download":"downloading","install":"preparing"}[op],
                            message="", received=self.cache_size() if op == "download" else 0)
                threading.Thread(target=self.run, args=(op, callback), daemon=True).start()
            return self.snapshot()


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
