from PIL import Image,ImageDraw
from pathlib import Path
m=Image.new('RGBA',(512,512),'#00000000')
p=ImageDraw.Draw(m)
p.rounded_rectangle((0,0,511,511),130,fill='#113949')
for j,y in enumerate([30,101,160,80,37]):
    x=110+j*73
    p.rounded_rectangle((x-19,256-y,x+19,256+y),19,fill='#97EACD')
m.save('desktop/app.ico',sizes=[(16,16),(24,24),(32,32),(48,48),(64,64),(128,128),(256,256)])
m.resize((192,192),Image.Resampling.LANCZOS).save('android/ic_launcher.png')

