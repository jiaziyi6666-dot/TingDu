"""One APK with four Android ABIs and a small, bounded ZIP directory."""
import struct
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

BASE = Path(__file__).resolve().parent
ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
LIBS = ("libonnxruntime.so","libonnxruntime4j_jni.so")
SITE = ("index.html", "ui.js", "style.css", "logo.svg", "course.json", "release.json")


def audio(out):
    """Store the original bytes consecutively with a network-order offset index."""
    table = bytearray()
    position = 0
    with out.open("assets/course/audio.bin", "w") as stream:
        for number in range(1, 1001):
            for voice in ("a", "b"):
                data = (BASE.parent / f"site/sound/{number}{voice}.mp3").read_bytes()
                if not 1024 < len(data) < 4 * 1024 * 1024:
                    raise ValueError("Unexpected audio size")
                table.extend(struct.pack(">II",position,len(data)))
                stream.write(data)
                position += len(data)
    out.writestr("assets/course/index.bin", table, compress_type=ZIP_DEFLATED)


def bundle():
    with ZipFile(BASE/'base.apk') as manifest, ZipFile(BASE/'stage/unsigned.apk','w') as out:
        for name in manifest.namelist():
            out.writestr(name,manifest.read(name),compress_type=ZIP_STORED)
        out.write(BASE/'export/classes.dex','classes.dex',compress_type=ZIP_DEFLATED,compresslevel=5)
        for abi in ABIS:
            for name in LIBS:
                out.write(BASE/'libs/ort/jni'/abi/name, f'lib/{abi}/{name}', compress_type=ZIP_DEFLATED,compresslevel=5)
        for name in SITE:
            out.write(BASE.parent/'site'/name, f'assets/site/{name}', compress_type=ZIP_DEFLATED)
        audio(out)
        for name in ('words.tsv','vocab.txt','voice.bin'):
            out.write(BASE/'models'/name, f'assets/model/{name}', compress_type=ZIP_DEFLATED)
        out.write(BASE/'compact.onnx','assets/model/compact.onnx',compress_type=ZIP_DEFLATED,compresslevel=5)
        out.write(BASE/'cmu-license.txt','assets/licenses/cmudict.txt')
        for name in sorted((BASE.parent/'notice').glob('*.txt')):
            out.write(name,'assets/licenses/'+name.name,compress_type=ZIP_DEFLATED)


if __name__=='__main__':
    bundle()
