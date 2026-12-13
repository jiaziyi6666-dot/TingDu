import uuid,queue,threading,subprocess,time,os,wave,tempfile,json,struct,shutil,traceback,math,re
from pathlib import Path
from store import ROOT,HOME,GUARD,directory,update,items,meta,summary,register,read
FF=ROOT/'runtime/ffmpeg.exe'
RATE=24000
events={}
tasks=queue.Queue()
halt=threading.Event()
busy_lock=threading.Lock()
def info():return bool(events)
def submit(data):
    if not (FF.is_file() and (ROOT/'runtime/lib/espeakng_loader/espeak-ng.dll').is_file()):
        raise RuntimeError('请先关闭听读，双击程序目录内的“安装朗读组件.cmd”，安装完成后再打开听读。')
    with GUARD:
        if 'id' not in data:job=register(data)
        else:
            uid=data['id']
            if uid in events:return summary(meta(uid))
            job=meta(uid)
            m={'status':'queued','progress':0,'message':'等待生成'}
            if data.get('video'):m['video']=True
            if data.get('both'):m['want']=['fast','slow']
            job=update(uid,**m)
        uid=job['id']
        events[uid]=threading.Event()
        tasks.put(uid)
        return summary(job)
def cancel(uid):
    with GUARD:
        if uid in events:events[uid].set()
        return {'ok':True}
def check(uid):
    if events[uid].is_set() or halt.is_set():raise InterruptedError
def encode(args,uid,cwd):
    log=cwd/'encode.log'
    with log.open('wb') as f:
        proc=subprocess.Popen([str(FF),'-hide_banner','-nostdin','-y','-loglevel','error',*args],stdout=subprocess.DEVNULL,stderr=f,stdin=subprocess.DEVNULL,cwd=str(cwd),creationflags=0x08000000)
        try:
            while proc.poll() is None:
                check(uid)
                try:proc.wait(.2)
                except subprocess.TimeoutExpired:pass
        finally:
            if proc.poll() is None:proc.kill();proc.wait()
    if proc.returncode:raise RuntimeError('媒体编码失败。'+log.read_text(encoding='utf8',errors='replace')[-300:])
    log.unlink(missing_ok=True)

def make_audio(session,uid,voice,clauses,notify):
    from speech import infer,np
    d=directory(uid);wav=d/(voice+'.working.wav')
    target=d/(voice+'.mp3')
    segments=[];offset=0
    with wave.open(str(wav),'wb') as f:
        f.setparams((1,2,RATE,0,'NONE','not compressed'))
        total=sum(len(w) for w,_ in clauses)
        done=0
        for idx,(words,forms) in enumerate(clauses):
            check(uid)
            ph,bounds=forms[voice]
            x,edges=infer(session,ph,voice,bounds=bounds)
            clocks=[[w,round((offset+t[0])/RATE,4),round((offset+t[1])/RATE,4)] for w,t in zip(words,edges)]
            segment={'text':' '.join(words),'start':round(offset/RATE,4),'end':round((offset+len(x))/RATE,4),'words':clocks}
            levels=np.sqrt(np.mean(np.square(x[:len(x)//96*96].astype(np.float32).reshape(96,-1)),axis=1))
            segment['bars']=np.maximum(3,np.rint(100*(levels/max(1e-4,float(levels.max())))**.65)).astype(int).tolist()
            segments.append(segment)
            f.writeframesraw(x.tobytes())
            offset+=len(x);done+=len(words)
            if idx<len(clauses)-1:
                last=words[-1].rstrip("\"'”)]}")
                amt=round(RATE*((.34 if voice=='fast' else .49) if last.endswith(('.','!','?')) else .18 if last.endswith((';',':',',')) else .24))
                f.writeframesraw(b'\0\0'*amt);offset+=amt
            notify(done/total,f'第 {idx+1} / {len(clauses)} 句')
    encode(['-i',wav.name,'-ar','24000','-ac','1','-b:a','96k','-codec:a','libmp3lame','-id3v2_version','3',voice+'.work.mp3'],uid,d)
    (d/(voice+'.work.mp3')).replace(target)
    wav.unlink(missing_ok=True)
    return dict(audio=target.name,video=False,parts=segments,duration=round(offset/RATE,4))

def font(name,size):
    from PIL import ImageFont
    return ImageFont.truetype(str(Path(os.environ.get('WINDIR','C:/Windows'))/'Fonts'/name),size)
def video(uid,voice,clip,notify):
    from PIL import Image,ImageDraw
    d=directory(uid);total=clip['duration']
    parts=clip['parts'];totalwords=sum(len(p['words']) for p in parts)
    if shutil.disk_usage(d).free<80000000+totalwords*125000:raise ValueError('剩余空间不足，请腾出空间后再补做视频。已生成的音频仍可用。')
    with tempfile.TemporaryDirectory(dir=d,prefix='frames_') as td:
        td=Path(td)
        def drawbase():
            im=Image.new('RGB',(1280,720),'#F6F7F1');p=ImageDraw.Draw(im)
            p.rounded_rectangle((58,43,108,93),radius=14,fill='#113849')
            for ix,v in enumerate((6,14,21,11,5)):
                xx=67+ix*8;p.rounded_rectangle((xx,68-v*.73,xx+3,68+v*.73),2,fill='#9FE1C6')
            p.text((125,68),'LISTEN   /   READ ALONG',font=label,fill='#13384A',anchor='lm')
            p.text((1218,68),'AMERICAN ENGLISH    •    '+('FAST' if voice=='fast' else 'SLOW'),font=label,fill='#146866',anchor='rm')
            p.line((60,124,1220,124),fill='#C5D6D2',width=2)
            p.rounded_rectangle((60,626,1220,633),4,fill='#DDE8E3')
            return im
        label=font('seguisb.ttf',22);sub=font('segoeui.ttf',22);mono=font('consolab.ttf',23)
        base=drawbase();durs=[];ix=0
        sec=lambda t:f'{int(t)//60:02}:{int(t)%60:02}'
        for si,part in enumerate(parts):
            check(uid)
            words=part['words']
            # Fit the line breaks once so highlighting a word never moves its neighbors.
            for size in range(72,13,-2):
                tf=font('georgiab.ttf',size);space=max(tf.getlength(' ')+9,19)
                lines=[[]];widths=[0];ok=True
                for j,(w,a,b) in enumerate(words):
                    width=tf.getlength(w)
                    if width>1100:ok=False;break
                    if widths[-1]+width+space>1100 and lines[-1]:lines.append([]);widths.append(0)
                    if lines[-1]:widths[-1]+=space
                    lines[-1].append((j,w,width));widths[-1]+=width
                dy=round(size*1.56)
                if ok and dy*len(lines)<=410:break
            if not ok:raise ValueError('有单词过长，无法排入视频。请拆分长单词。')
            layout=[]
            for ln,row in enumerate(lines):
                x=(1280-widths[ln])/2;y=352+(ln-(len(lines)-1)*.5)*dy
                for num,w,width in row:
                    layout.append((x,y,w,width));x+=width+space
            for active,(w,a,b) in enumerate(words):
                if ix%10==0:check(uid)
                pic=base.copy();dr=ImageDraw.Draw(pic)
                for j,(x,y,wd,width) in enumerate(layout):
                    if j==active:
                        dr.rounded_rectangle((x-9,y-size*.66,x+width+9,y+size*.74),radius=12,fill='#08796C')
                    dr.text((x,y),wd,font=tf,anchor='lm',fill='#FFFFFF' if j==active else '#193B49' if j>active else '#537269')
                dr.text((60,664),f'{si+1:02} / {len(parts):02}',font=mono,fill='#27645F',anchor='lm')
                dr.text((640,664),f'WORD  {ix+1}  /  {totalwords}',font=label,fill='#587467',anchor='mm')
                dr.text((1220,664),sec(a)+' / '+sec(total),font=mono,fill='#365764',anchor='rm')
                dr.rounded_rectangle((60,626,60+1160*(ix+1)/totalwords,633),4,fill='#0D8174')
                frame=0 if ix==0 else round(a*25)
                name=f'{ix:06}.png'
                pic.save(td/name,compress_level=2)
                if durs and frame<=durs[-1][0]:frame=durs[-1][0]+1
                durs.append((frame,name));ix+=1
                if ix%5==0 or ix==totalwords:notify(.7*ix/totalwords,f'标记到第 {ix} / {totalwords} 个词')
        lst=[]
        for n,(start,name) in enumerate(durs):
            stop=durs[n+1][0] if n+1<len(durs) else math.ceil(total*25)
            lst+=["file '"+name+"'",f'duration {max(1,stop-start)/25:.4f}']
        lst.append("file '"+durs[-1][1]+"'")
        (td/'movie.txt').write_text('\n'.join(lst),encoding='ascii')
        notify(.78,'正在合成 MP4')
        encode(['-f','concat','-safe','1','-i','movie.txt','-i',str(d/clip['audio']),'-t',str(total),'-map','0:v:0','-map','1:a:0','-vf','fps=25,format=yuv420p','-c:v','libx264','-preset','veryfast','-crf','17','-threads','4','-c:a','aac','-b:a','128k','-movflags','+faststart','movie.mp4'],uid,td)
        (td/'movie.mp4').replace(d/(voice+'.mp4'))
    notify(1,'视频已完成')

def run():
    session=None
    while not halt.is_set():
        try:uid=tasks.get(timeout=180)
        except queue.Empty:session=None;continue
        try:
            with busy_lock:
                check(uid)
                job=update(uid,status='working',progress=1,message='正在加载本地语音引擎')
                import speech
                job=update(uid,status='working',progress=1,message='正在准备英文文本')
                d=directory(uid);clips=job['clips']
                txt=(d/'text.txt').read_text('utf8')
                clauses=list(speech.make_clauses(txt)) if any(v not in clips for v in job['want']) else []
                if not clauses and not clips:raise ValueError('没有可朗读的英文内容。')
                if len(clauses)>2000:raise ValueError('请分成每篇不超过 2000 句的内容。')
                steps=[(v,False) for v in job['want'] if v not in clips]
                if job['video']:steps.extend((v,True) for v in job['want'] if not clips.get(v,{}).get('video'))
                for index,(v,isvideo) in enumerate(steps):
                    check(uid)
                    label=('快女声' if v=='fast' else '慢男声')+('视频' if isvideo else '音频')
                    def notify(fraction,desc):
                        update(uid,progress=1+round((index+fraction)*98/len(steps)),message=label+' · '+desc)
                    notify(0,'准备中')
                    if isvideo:
                        video(uid,v,clips[v],notify);clips[v]['video']=True
                    else:
                        if session is None:session=speech.new_session(6)
                        clips[v]=make_audio(session,uid,v,clauses,notify)
                    update(uid,clips=clips)
                update(uid,status='ready',message='生成完成',progress=100)
        except InterruptedError:
            update(uid,status='paused',message='已暂停，已完成的文件仍可播放')
        except Exception as e:
            trace=traceback.format_exc()
            (directory(uid)/'错误日志.txt').write_text(trace,encoding='utf8')
            update(uid,status='error',message=str(e)[:220] or '生成出错，请重试。')
        finally:
            with GUARD:
                events.pop(uid,None)
                for p in directory(uid).glob('*.working.wav'):p.unlink(missing_ok=True)
                tasks.task_done()
def boot():
    for v in items():
        if v.get('status') in ('working','queued'):update(v['id'],status='paused',message='上次退出时尚未完成，可继续生成。')
    threading.Thread(target=run,daemon=True).start()

