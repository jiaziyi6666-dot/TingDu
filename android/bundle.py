from pathlib import Path
import zipfile,os,hashlib
d=Path(__file__).resolve().parent
with zipfile.ZipFile(d/'base.apk') as m,zipfile.ZipFile(d/'stage/unsigned.apk','w') as out:
    for f in m.namelist():out.writestr(f,m.read(f))
    out.write(d/'export/classes.dex','classes.dex',compress_type=zipfile.ZIP_DEFLATED,compresslevel=4)
    for abi in ['arm64-v8a','x86_64']:
        for lib in (d/'libs/ort/jni'/abi).glob('*.so'):
            out.write(lib,'lib/'+abi+'/'+lib.name,compress_type=zipfile.ZIP_DEFLATED,compresslevel=4)
    for f in (d.parent/'site').rglob('*'):
        if f.is_file():out.write(f,'assets/site/'+f.relative_to(d.parent/'site').as_posix(),compress_type=zipfile.ZIP_STORED if f.suffix=='.mp3' else zipfile.ZIP_DEFLATED)
    for f in (d/'models').glob('*'):out.write(f,'assets/model/'+f.name,compress_type=zipfile.ZIP_DEFLATED)
    out.write(d/'compact.onnx','assets/model/compact.onnx',compress_type=zipfile.ZIP_STORED)
    out.write(d/'cmu-license.txt','assets/licenses/cmudict.txt')
    if (d.parent/'notice').is_dir():
        for f in (d.parent/'notice').rglob('*'):
            if f.is_file():out.write(f,'assets/licenses/'+f.relative_to(d.parent/'notice').as_posix(),compress_type=zipfile.ZIP_DEFLATED)

