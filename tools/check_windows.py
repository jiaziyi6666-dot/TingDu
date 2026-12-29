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
    # Check the actual release metadata and storage, with no GitHub request on opening settings.
    version=json.loads((base/'site/release.json').read_text('utf8'))['version']
    requests=[]
    pg.on('request',lambda r:requests.append(r.post_data) if r.url.endswith('/api/update') else None)
    pg.click('#settingsBtn')
    pg.wait_for_selector('#versionName:has-text("v'+version+'")')
    assert requests and all(json.loads(s)['action']=='status' for s in requests)
    assert pg.is_visible('#settingsPanel #upgrade') and pg.is_visible('#settingsPanel #sync')
    # The appearance uses the real preference store, including when the port changes.
    pg.click('[data-pref="theme"] [data-value="light"]')
    until("document.documentElement.dataset.theme==='light'")
    pg.evaluate('writes')
    pg.reload();pg.wait_for_selector('#row-b1')
    assert pg.evaluate("settings.theme==='light' && document.documentElement.dataset.theme==='light'")
    pg.click('#settingsBtn')
    pg.emulate_media(color_scheme='dark')
    pg.click('[data-pref="theme"] [data-value="auto"]')
    until("document.documentElement.dataset.theme==='dark'")
    pg.emulate_media(color_scheme='light')
    until("document.documentElement.dataset.theme==='light'")
    pg.click('[data-pref="theme"] [data-value="dark"]')
    pg.click('[data-close=settingsPanel]')
    pg.emulate_media(color_scheme='dark')
    pg.click('#closeRail');pg.click('#listSwitch')
    assert pg.is_hidden('#sideSlot') and pg.is_hidden('#listDock')
    pg.click('#chooseSentence')
    assert pg.is_visible('#listDock') and pg.evaluate("document.activeElement.id==='find'")
    pg.click('#openRail')
    assert pg.locator('#courseTree [data-group]').count()==40
    pg.click('#courseTree [data-group="2"]')
    assert pg.evaluate("current==='b26' && scope===2")
    pg.keyboard.press('Control+k')
    pg.fill('#quickInput','024')
    pg.keyboard.press('Enter')
    until("current==='b24' && scope===1 && !$('searchPanel').open")
    pg.set_viewport_size({'width':360,'height':760})
    pg.set_viewport_size({'width':320,'height':568})
    pg.evaluate("document.documentElement.dataset.typeSize='xl';scope=40;current='b1000';renderPractice()")
    pg.wait_for_timeout(100)
    assert pg.evaluate('''() => {
        const words=$('english'),bottom=$('mobileDock').getBoundingClientRect().top;
        return words.scrollWidth<=words.clientWidth+1 && ['play','voices','practiceOptions'].every(
          id=>$(id).getBoundingClientRect().bottom<=bottom)
    }''')
    pg.click('#tipHead');assert pg.is_visible('#learnTip')
    pg.click('#tipHead')
    pg.evaluate("document.documentElement.dataset.typeSize='normal';scope=1;current='b24';renderPractice()")
    pg.set_viewport_size({'width':360,'height':760})
    pg.click('#openRail')
    assert pg.is_visible('#navPanel #courseTree')
    pg.click('#navPanel [data-section="1"] summary')
    pg.click('#navPanel [data-group="13"]')
    until("current==='b301' && !$('navPanel').open")
    pg.click('#topSearch');pg.fill('#quickInput','did you')
    pg.keyboard.press('ArrowDown');pg.keyboard.press('ArrowUp')
    pg.keyboard.press('Enter')
    until("current==='b151' && scope===7")
    pg.click('#topSearch');pg.fill('#quickInput','no-results-zqzz')
    assert pg.is_visible('#quickResults .picker-empty')
    pg.keyboard.press('Escape')
    until("!$('searchPanel').open && current==='b151'")
    pg.set_viewport_size({'width':1250,'height':940})
    pg.click('#courseTree [data-group="1"]')
    until("current==='b1'")
    pg.click('#settingsBtn')
    pg.click('#routeSettings');pg.wait_for_selector('[data-source="auto"]')
    assert pg.locator('[data-source]').count()>=4
    assert all(json.loads(s)['action']=='status' for s in requests)
    pg.click('[data-source="github"]')
    pg.wait_for_selector('[data-source="github"][aria-pressed="true"]')
    pg.click('[data-source="auto"]')
    pg.wait_for_selector('[data-source="auto"][aria-pressed="true"]')
    # Both packages ship this screen. Exercise the Android presentation here without an installer.
    pg.set_viewport_size({'width':320,'height':568})
    for status in ('ready','permission','saving','saved','restoring','preparing','installing','incomplete','installed'):
        pg.evaluate('''s=>{
            platform='android';routePage=false;updateLast='';
            showUpdate({status:s,current:s==='installed'?'2.0.1':'2.0.0',latest:'2.0.1',
                message:s==='incomplete'?'安装已取消。 当前仍为 2.0.0。':'',filename:'TingDu-Android-2.0.1.apk'})
        }''',status)
        assert pg.evaluate("$('modal').scrollWidth<=$('modal').clientWidth+1")
        body=pg.locator('#modalBody').inner_text()
        assert ('更新成功' in body)==(status=='installed')
        controls=pg.locator('#modalBody [data-update]').evaluate_all('els=>els.map(b=>b.dataset.update)')
        if status in ('ready','permission','incomplete','saved'):
            assert controls==['install','export','check']
            assert '2.0.0' in body and '2.0.1' in body
        else:
            assert controls==(['close'] if status=='installed' else [])
    pg.evaluate("platform='windows';showUpdate({status:'ready',current:'2.0.0',latest:'2.0.1'})")
    assert pg.locator('#modalBody [data-update=install]').inner_text()=='安装并重启'
    assert not pg.locator('#modalBody [data-update=export]').count()
    pg.set_viewport_size({'width':1250,'height':940})
    pg.click('#close')
    pg.click('[data-pref="voice"] [data-value="slow"]')
    pg.click('[data-pref="gap"] [data-value="5"]')
    pg.click('[data-pref="size"] [data-value="large"]')
    pg.click('#dataInfo');pg.wait_for_selector('#openData');pg.keyboard.press('Escape')
    until("!$('modal').open && $('settingsPanel').open")
    pg.click('[data-close="settingsPanel"]')
    pg.evaluate('writes')
    pg.reload();pg.wait_for_selector('#row-b1')
    assert pg.evaluate("settings.gap==='5' && settings.size==='large' && pref==='slow'")
    pg.click('#settingsBtn')
    for pref,value in [('gap','auto'),('size','normal'),('voice','fast')]:
        pg.click(f'[data-pref="{pref}"] [data-value="{value}"]')
    pg.click('[data-close="settingsPanel"]')
    def practice_option(key):
        pg.click('#practiceOptions')
        pg.click(f'[data-choice="{key}"]')
        pg.click('.optionFoot button')
    assert '切换练习组' in pg.inner_text('#allGroups')
    assert [pg.inner_text('#'+btn) for btn in ('prev','play','next')]==['上一句','播放','下一句']
    assert pg.is_visible('#listDock #lib') and pg.is_hidden('#chooseSentence')
    pg.click('#allGroups')
    assert pg.locator('#choices [data-folder]').count()==41
    pg.click('#topics [data-topic="1"]')
    assert pg.locator('#choices [data-folder]').count()==12
    pg.fill('#groupQuery','不存在的练习组');pg.click('#resetGroups')
    pg.fill('#groupQuery','数学');pg.click('[data-folder="28"]')
    assert pg.evaluate("current==='b676'")
    pg.set_viewport_size({'width':360,'height':792})
    pg.click('#smallGroups');pg.fill('#groupQuery','024');pg.keyboard.press('Enter')
    assert pg.evaluate("current==='b24' && scope===1")
    assert pg.is_hidden('#lib') and pg.is_visible('#chooseSentence')
    pg.click('#chooseSentence')
    pg.fill('#find','1000')
    pg.keyboard.press('Escape')
    until("!$('sentencePanel').open && current==='b24' && scope===1 && !query")
    pg.click('#chooseSentence');pg.fill('#find','151');pg.click('[data-id=b151]')
    until("!$('sentencePanel').open && current==='b151' && scope===7 && !query && queue.length===25")
    pg.click('#next');until("current==='b152'")
    pg.click('#prev');until("current==='b151'")
    pg.click('#tipHead');assert pg.is_visible('#learnTip')
    pg.click('#tipHead');assert pg.is_hidden('#learnTip')
    practice_option('cn')
    assert pg.is_hidden('#english') and pg.is_visible('#zh')
    practice_option('both')
    pg.click('#practiceOptions')
    with pg.expect_download() as clip:pg.click('#downloadLine')
    assert clip.value.path().stat().st_size>2000
    pg.click('.optionFoot button')
    pg.click('#smallGroups');pg.fill('#groupQuery','did you hear that')
    pg.click('[data-folder="7"]')
    assert pg.evaluate("current==='b151' && scope===7")
    pg.click('#smallGroups');pg.fill('#groupQuery','01');pg.click('[data-folder="1"]')
    pg.set_viewport_size({'width':1250,'height':940})
    pg.fill('#find','151');pg.click('[data-id=b151]');until('playing&&audio.currentTime>.025')
    pg.click('#fav');pg.click('#clear')
    practice_option('shadow')
    if not pg.evaluate('playing'):pg.click('#play')
    until("playing&&voice==='slow'");until("phase===2 && playing");until("current==='b152'");pg.click('#play');pg.click('#fav')
    practice_option('blind');assert pg.is_hidden('#english')
    pg.click('#reveal');assert pg.is_visible('#english')
    practice_option('both')
    pg.fill('#find','counterexample');assert pg.evaluate('queue')==['b699']
    pg.fill('#find','打车');assert pg.evaluate('queue.length')>=2
    pg.click('#clear')
    pg.click('[data-tab=favs]');assert pg.evaluate('queue.length')==2
    pg.click('#allGroups');assert pg.is_hidden('#pickerTools')
    assert pg.locator('#choices [data-folder]').count()==5
    pg.click('#choices [data-folder="all"]')
    pg.fill('#find','did you');assert pg.evaluate('queue')==['b151']
    pg.click('#done');pg.click('#clear');pg.click('#allGroups');pg.click('[data-folder=todo]');assert pg.evaluate('queue')==['b152']
    pg.click('#settingsBtn');pg.wait_for_selector('#settingsPanel');pg.click('#sync');pg.wait_for_selector('#connect');pg.click('#connect')
    pg.wait_for_selector('.addr');assert '127.0.0.1' in pg.inner_text('.addr')
    pg.click('#stopPair');pg.wait_for_timeout(750)
    assert not pg.is_visible('#modal')
    pg.click('[data-close="settingsPanel"]')
    pg.click('nav [data-tab=create]')
    pg.set_input_files('#file',str(sample))
    until("document.getElementById('text').value.startsWith('Could')")
    pg.click('#generate')
    until("detail?.status==='ready'||detail?.status==='error'",timeout=160000)
    assert pg.evaluate("detail.status==='ready'")
    pg.keyboard.press('Control+k');pg.fill('#quickInput','entrance')
    assert pg.locator('#quickResults .quickItem svg.file').count()==1
    pg.keyboard.press('Escape')
    until("!$('searchPanel').open")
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
        panels=[('#settingsBtn','settingsPanel'),('#smallGroups' if width<=900 else '#allGroups','groupPanel'),('#practiceOptions','optionsPanel')]
        if width<=900:panels.append(('#chooseSentence','sentencePanel'))
        for button,panel in panels:
            pg.click(button)
            assert pg.evaluate("(id)=>$(id).scrollWidth<=$(id).clientWidth+1 && $(id).clientHeight<=innerHeight+1",panel),width
            pg.locator(f'[data-close="{panel}"]').first.click()
    pg.reload();pg.wait_for_selector('#main')
    pg.click('nav [data-tab=favs]');assert pg.evaluate('queue.length')==3
    pg.click('[data-tab=works]');pg.click('.work')
    until('detail && detail.clips.slow && detail.clips.slow.video')
    pg.click('#archive');pg.wait_for_timeout(550)
    assert pg.evaluate("favEntries().length") == 2
    pg.click('#archived');pg.click('.work');pg.click('#archive');pg.wait_for_timeout(750)
    assert pg.evaluate("favEntries().length")==3
    assert not errs,errs
    print('PASS packaged server, rail, global search, dark/light/system themes, settings, focus controls, searchable groups and sentence picker, A/B, videos, saved stars, archive, downloads, local sync setup, 8 widths')
    b.close()
finally:
    app.stdin.write(b'stop\n');app.stdin.flush()
    print('Exit',app.wait(timeout=15))
    tmp.cleanup()
