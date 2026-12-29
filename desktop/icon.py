"""Build native icons from the same 64-unit waveform geometry as site/logo.svg."""
from pathlib import Path
from PIL import Image, ImageDraw

root=Path(__file__).resolve().parents[1]
unit=12
size=64*unit
paper=Image.new('RGBA',(size,size),(0,0,0,0))
mask=Image.new('L',paper.size,0)
ImageDraw.Draw(mask).rounded_rectangle((unit,unit,size-unit-1,size-unit-1),radius=18*unit,fill=255)
paint=ImageDraw.Draw(paper)
for y in range(size):
    v=255-round(38*y/size)
    paint.line((0,y,size-1,y),fill=(v,v,v,255))
paper.putalpha(mask)
paint=ImageDraw.Draw(paper)
paint.rounded_rectangle((unit,unit,size-unit-1,size-unit-1),radius=18*unit,outline='#ffffff',width=unit)
radius=round(2.65*unit)
for x,half in [(13,4),(22.5,12),(32,19),(41.5,9),(51,4)]:
    mid=round(x*unit)
    paint.rounded_rectangle((mid-radius,(32-half)*unit-radius,mid+radius,(32+half)*unit+radius),
                            radius=radius,fill='#1a1a1a')
paper.save(root/'desktop/app.ico',sizes=[(d,d) for d in (16,24,32,48,64,128,256)])
paper.resize((192,192),Image.Resampling.LANCZOS).save(root/'android/res/drawable/ic_launcher.png')
