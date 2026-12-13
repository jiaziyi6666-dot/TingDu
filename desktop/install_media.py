"""Install optional Windows x64 media tools from pinned upstream wheels."""
import hashlib
import os
from pathlib import Path
import shutil
import sys
import tempfile
import urllib.request
from zipfile import ZipFile

BASE = "https://files.pythonhosted.org/packages/"
SPEECH = ("9d/ed/a3d872fbad4f3a3f3db0e8c31768ab14e77cd77306de16b8b20b1e1df7ea/espeakng_loader-0.2.4-py3-none-win_amd64.whl",
          "41f1e08ac9deda2efd1ea9de0b81dab9f5ae3c4b24284f76533d0a7b1dd7abd7")
MOVIE = ("2c/c6/fa760e12a2483469e2bf5058c5faff664acf66cadb4df2ad6205b016a73d/imageio_ffmpeg-0.6.0-py3-none-win_amd64.whl",
         "02fa47c83703c37df6bfe4896aab339013f62bf02c5ebf2dce6da56af04ffc0a")
HERE = Path(__file__).resolve().parent
RT = HERE / "runtime" if (HERE / "runtime").exists() else HERE.parent / "runtime"

def wheel(item, tmp):
    path, digest = item
    file = HERE / Path(path).name
    if not file.is_file():
        print("正在下载", file.name, flush=True)
        file = tmp / file.name
        with urllib.request.urlopen(BASE + path, timeout=90) as response, file.open("wb") as target:
            shutil.copyfileobj(response, target)
    with file.open("rb") as source:
        if hashlib.file_digest(source, "sha256").hexdigest() != digest:
            raise ValueError(file.name + " 的校验值不匹配，已停止。")
    return ZipFile(file)

def install():
    RT.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=RT) as folder:
        tmp = Path(folder)
        with wheel(SPEECH, tmp) as lib, wheel(MOVIE, tmp) as ff:
            for item in lib.namelist():
                if item.startswith("espeakng_loader/") and not item.endswith("/"):
                    lib.extract(item, tmp / "lib")
            with ff.open("imageio_ffmpeg/binaries/ffmpeg-win-x86_64-v7.1.exe") as f, (tmp/"ffmpeg.exe").open("wb") as dest:
                shutil.copyfileobj(f, dest)
        for file in (tmp/"lib").rglob("*"):
            if file.is_file():
                target = RT / file.relative_to(tmp)
                target.parent.mkdir(exist_ok=True, parents=True)
                os.replace(file, target)
        os.replace(tmp/"ffmpeg.exe", RT/"ffmpeg.exe")
    print("组件已校验并安装，请重新打开听读。之后可以离线生成音视频。")

if __name__ == "__main__":
    try:
        install()
    except Exception as err:
        print("安装未完成。请检查网络及目录写入权限，关闭听读后再试。", err)
        print("也可以把以下两个文件下载到 install_media.py 旁边，再次运行。")
        print(BASE + SPEECH[0], BASE + MOVIE[0], sep="\n")
        sys.exit(1)
