from pathlib import Path
import subprocess,json,os,sys,time,zipfile,hashlib
from playwright.sync_api import sync_playwright
import tempfile
w=Path(__file__).resolve().parent.parent
base=w/'build/听读-Windows/appdata'
tmp=tempfile.TemporaryDirectory(prefix='tingdu-check-')
test=Path(tmp.name)
sample=test/'sample.txt'
sample.write_text("Could you give me a hand?\nLet's meet at the entrance at five.\nI'll see you there!",encoding="utf-8")
os.environ['FLOW_DATA']=str(test)
os.environ['FLOW_PAIR_TEST']='loopback'
app=subprocess.Popen([base/'runtime/python.exe','-B','-X','utf8','-u','app/server.py','--pipe'],cwd=base,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,creationflags=0x08000000)
url=app.stdout.readline().decode().strip()
try:
 with sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge",headless=True,args=['--no-first-run','--mute-audio'])
    ctx=b.new_context(viewport={"width":1250,"height":940},accept_downloads=True)
    pg=ctx.new_page();errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.set_default_timeout(10000)
    def until(js,timeout=12000):
        begin=time.monotonic()
        while not pg.evaluate(js):
            if time.monotonic()-begin>timeout/1000:raise RuntimeError((js,pg.evaluate('[tab,current,playing,detail?.message,document.getElementById("toast").textContent]'),errs))
            pg.wait_for_timeout(60)
    pg.goto(url);pg.wait_for_selector('#row-b1')
    pg.fill('#find','151');pg.click('[data-id=b151]');until('playing&&audio.currentTime>.025')
    pg.click('#fav');pg.click('#clear')
    pg.select_option('#mode','shadow')
    if not pg.evaluate('playing'):pg.click('#play')
    until("playing&&voice==='slow'");until("phase===2 && playing");until("current==='b152'");pg.click('#play');pg.click('#fav')
    pg.select_option('#view','blind');assert pg.is_hidden('#english')
    pg.click('#reveal');assert pg.is_visible('#english')
    pg.select_option('#view','both')
    pg.fill('#find','counterexample');assert pg.evaluate('queue')==['b699']
    pg.fill('#find','打车');assert pg.evaluate('queue.length')>=2
    pg.click('#clear')
    pg.click('[data-tab=favs]');assert pg.evaluate('queue.length')==2
    pg.fill('#find','did you');assert pg.evaluate('queue')==['b151']
    pg.click('#done');pg.click('#clear');pg.click('[data-group=todo]');assert pg.evaluate('queue')==['b152']
    pg.click('#sync');pg.wait_for_selector('#connect');pg.click('#connect')
    pg.wait_for_selector('.addr');assert '127.0.0.1' in pg.inner_text('.addr')
    pg.click('#stopPair');pg.wait_for_timeout(750)
    assert pg.evaluate('!document.querySelector("dialog").open')
    pg.click('nav [data-tab=create]')
    pg.set_input_files('#file',str(sample))
    until("document.getElementById('text').value.startsWith('Could')")
    pg.click('#generate')
    until("detail?.status==='ready'||detail?.status==='error'",timeout=160000)
    assert pg.evaluate("detail.status==='ready'")
    pg.click('#lines [data-seek="1"]')
    until("document.getElementById('reading').currentTime>1")
    pg.click('#readFav');pg.click('#watch')
    pg.evaluate("document.getElementById('movie').play()")
    until("document.getElementById('movie').currentTime>1.2")
    for f in ['fast.mp3','slow.mp4']:
        with pg.expect_download() as d:pg.click('[data-get="'+f+'"]')
        assert d.value.path().stat().st_size>2000
    pg.click('[data-tab=favs]');pg.fill('#find','entrance')
    assert pg.evaluate('queue.length')==1
    pg.click('#items .pick');until('playing && audio.currentTime>1')
    pg.click('#clear');pg.wait_for_timeout(500)
    for width in [320,360,400,430,760,920,1030,1366]:
        pg.set_viewport_size({'width':width,'height':795})
        assert pg.evaluate("document.body.scrollWidth<=innerWidth+1"),width
    pg.reload();pg.wait_for_selector('#main')
    pg.click('nav [data-tab=favs]');assert pg.evaluate('queue.length')==3
    pg.click('[data-tab=works]');pg.click('.work')
    until('detail && detail.clips.slow && detail.clips.slow.video')
    pg.click('#archive');pg.wait_for_timeout(550)
    assert pg.evaluate("favEntries().length") == 2
    pg.click('#archived');pg.click('.work');pg.click('#archive');pg.wait_for_timeout(750)
    assert pg.evaluate("favEntries().length")==3
    assert not errs,errs
    print('PASS packaged server, UI, A/B, videos, saved stars, archive, downloads, local sync setup, 8 widths')
    b.close()
finally:
    app.stdin.write(b'stop\n');app.stdin.flush()
    print('Exit',app.wait(timeout=15))
    tmp.cleanup()
