"""Independent Windows process. Runs from a private staging directory while the app exits."""
from __future__ import annotations
import ctypes
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import traceback

OWNED = ("appdata", "听读.exe", "浏览器模式.cmd", "安装朗读组件.cmd", "使用指南.pdf", "先读我.txt")
REQUIRED = ("听读.exe", "appdata/app/server.py", "appdata/app/updater.py",
            "appdata/app/update_worker.py", "appdata/site/index.html", "appdata/site/release.json",
            "appdata/site/course.json", "appdata/runtime/python.exe", "appdata/model/read.onnx")
NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def wait_for_exit(pid, seconds=75):
    if not pid:
        return
    api = ctypes.WinDLL("kernel32", use_last_error=True)
    api.OpenProcess.restype = ctypes.c_void_p
    h = api.OpenProcess(0x00100000, False, int(pid))
    if not h:
        if ctypes.get_last_error() == 87:
            return
        raise RuntimeError("无法确认旧程序是否已经退出。")
    try:
        if api.WaitForSingleObject(ctypes.c_void_p(h), seconds * 1000) != 0:
            raise RuntimeError("等待旧程序退出超时，请关闭所有听读窗口后重试。")
    finally:
        api.CloseHandle(ctypes.c_void_p(h))


def move(src, dst):
    for retry in range(36):
        try:
            src.rename(dst)
            return
        except PermissionError:
            if retry == 35:
                raise
            time.sleep(.25)


def swap(root, stage, old, verify):
    """Only replace owned top-level paths. Never rename the installation or data folder."""
    if not all((stage / p).is_file() for p in REQUIRED):
        raise ValueError("新版本的程序文件不完整。")
    for base in (stage, root):
        if any((base / p).is_symlink() or getattr(base / p, "is_junction", lambda: False)() for p in OWNED):
            raise ValueError("程序目录包含链接，请改用完整包在独立目录安装。")
    old.mkdir()
    saved, moved = [], []
    try:
        for name in OWNED:
            if (root / name).exists():
                move(root / name, old / name)
                saved.append(name)
        for name in OWNED:
            if (stage / name).exists():
                move(stage / name, root / name)
                moved.append(name)
        verify()
    except Exception:
        for name in reversed(moved):
            move(root / name, stage / name)
        for name in reversed(saved):
            move(old / name, root / name)
        raise


def check(root, tmp, desktop):
    data = tmp / "selftest"
    data.mkdir()
    app = root / "appdata"
    env = dict(os.environ, FLOW_DATA=str(data))
    cmd = [str(app / "runtime/python.exe"), "-B", "-X", "utf8", "-c",
           "import server, updater, json; assert len(json.loads((server.SITE/'course.json').read_text('utf8'))['rows'])>0"]
    subprocess.run(cmd, cwd=app, creationflags=NO_WINDOW, env=env, timeout=35, check=True)
    if desktop:
        output = tmp / "test.json"
        subprocess.run([str(root / "听读.exe"), "--check", str(output)], cwd=root,
                       creationflags=NO_WINDOW, env=env, timeout=55, check=True)
        state = json.loads(output.read_text("utf-8-sig"))
        if isinstance(state, str):
            state = json.loads(state)
        if not isinstance(state, list) or state[0] is not False or not state[1]:
            raise RuntimeError("新版本界面未正常打开。")


def launch(root, desktop):
    if desktop:
        subprocess.Popen([str(root / "听读.exe")], cwd=root)
    else:
        cwd = root / "appdata"
        subprocess.Popen([str(cwd / "runtime/python.exe"), "-B", "-X", "utf8", "open.py"],
                         cwd=cwd, creationflags=NO_WINDOW)


def run():
    # Folder layout: <program>/.tingdu-update/<random>/helper/update_worker.py
    tmp = Path(__file__).resolve().parent.parent
    root = tmp.parent.parent
    if tmp.parent.name != ".tingdu-update" or not tmp.name.startswith("stage-"):
        raise RuntimeError("安装目录不正确。")
    plan = json.loads((tmp / "plan.json").read_text("utf8"))
    desktop = bool(plan["desktop"])
    status = tmp.parent / "result.json"
    old = tmp.parent / ("backup-" + tmp.name[6:])
    while not (tmp / "go").is_file():
        if time.time() - (tmp / "plan.json").stat().st_mtime > 90:
            return
        time.sleep(.2)
    try:
        wait_for_exit(plan["parent"])
        wait_for_exit(plan["server"])
        os.chdir(tmp)
        swap(root, tmp / "new", old, lambda: check(root, tmp, desktop))
        status.write_text(json.dumps({"ok": True, "version": plan["version"], "backup": old.name}), "utf8")
        launch(root, desktop)
    except Exception:
        (tmp / "failed.log").write_text(traceback.format_exc(), "utf8")
        status.write_text(json.dumps({"ok": False, "version": plan["version"], "backup": old.name}), "utf8")
        ctypes.windll.user32.MessageBoxW(0, "未能完成安装，请关闭占用程序的窗口后再试。"
            "旧版程序如已换下，会尝试自动还原。个人练习目录未被替换。\n\n详细记录\n" +
            str(tmp / "failed.log"), "听读更新", 0x10)
        if (root / "听读.exe").is_file() and (root / "appdata").is_dir():
            launch(root, desktop)


if __name__ == "__main__":
    run()
