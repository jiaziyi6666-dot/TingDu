'use strict';
const $=i=>document.getElementById(i), $$=s=>Array.from(document.querySelectorAll(s));
const pad=(n,l=3)=>String(n).padStart(l,'0'), time=x=>pad(Math.floor(x/60),2)+':'+pad(Math.floor(x)%60,2);
const esc=t=>String(t==null?'':t).replace(/[&<>"']/g,ch=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const style=(node,state,cl='active')=>{node.classList.toggle(cl,state);node.setAttribute('aria-pressed',String(state))};
const icons={
sidebar:'M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Zm4 0v16',
panelRight:'M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Zm10 0v16',
menu:'M4 6h16M4 12h16M4 18h10',
compose:'M12 4H6a3 3 0 0 0-3 3v11a3 3 0 0 0 3 3h11a3 3 0 0 0 3-3v-6M10 10l7-7a2.4 2.4 0 0 1 3.4 3.4l-7 7-4.5 1z',
shelf:'M4 4v16M8 4v16M12 4v16m3-15 4-1 3 15-4 1z',
file:'M5 4a2 2 0 0 1 2-2h7l5 5v13a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2zM14 2v5h5M8 12h8m-8 4h5',
moon:'M20.7 14A9 9 0 0 1 10 3.3 9 9 0 1 0 20.7 14Z',
sun:'M17 12a5 5 0 1 1-10 0 5 5 0 1 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5',
display:'M5 4h14q2 0 2 2v9q0 2-2 2H5q-2 0-2-2V6q0-2 2-2ZM9 21h6m-3-4v4',
house:'M3 10l9-7 9 7v9q0 2-2 2h-5v-7h-4v7H5q-2 0-2-2z',
globeLine:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM3 12h18M12 3q-8 9 0 18 8-9 0-18Z',
briefcase:'M9 6V4q0-1 1-1h4q1 0 1 1v2M4 6h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2V8q0-2 2-2ZM2 11q10 4 20 0m-11 2h2',
chat:'M20 12c0 5-4 9-9 9-2 0-3-.2-4-1l-5 1 1.8-4A9 9 0 1 1 20 12ZM8 10h7m-7 4h5',
layers:'M12 3l10 5-10 5L2 8zm-10 9 10 5 10-5M2 16l10 5 10-5',
returnKey:'M21 5v7a3 3 0 0 1-3 3H4m5-5-5 5 5 5',
clock:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM12 7v5l3 2',
left:'m15 5-7 7 7 7',
list:'M9 6h12M9 12h12M9 18h12M3 6h1M3 12h1M3 18h1',
tune:'M3 7h5m4 0h9M3 17h11m4 0h3M12 7a2 2 0 1 1-4 0 2 2 0 1 1 4 0M18 17a2 2 0 1 1-4 0 2 2 0 1 1 4 0',
bulb:'M9 17c0-3-4-3.5-4-8a7 7 0 1 1 14 0c0 4.5-4 5-4 8H9Zm1 4h4m-5-11 3 3 3-3m-3 3v4',
globe:'M21.5 12a9.5 9.5 0 1 1-19 0 9.5 9.5 0 1 1 19 0ZM2.5 12h19M12 2.5c-5.5 4-5.5 15 0 19m0-19c5.5 4 5.5 15 0 19',
settings:'M19.39 8.94 L20.09 10.13 L22.40 10.52 L22.40 13.48 L20.09 13.87 L19.39 15.06 L19.04 16.39 L20.40 18.30 L18.30 20.40 L16.39 19.04 L15.06 19.39 L13.87 20.09 L13.48 22.40 L10.52 22.40 L10.13 20.09 L8.94 19.39 L7.61 19.04 L5.70 20.40 L3.60 18.30 L4.96 16.39 L4.61 15.06 L3.91 13.87 L1.60 13.48 L1.60 10.52 L3.91 10.13 L4.61 8.94 L4.96 7.61 L3.60 5.70 L5.70 3.60 L7.61 4.96 L8.94 4.61 L10.13 3.91 L10.52 1.60 L13.48 1.60 L13.87 3.91 L15.06 4.61 L16.39 4.96 L18.30 3.60 L20.40 5.70 L19.04 7.61Z M15.5 12a3.5 3.5 0 1 1-7 0 3.5 3.5 0 1 1 7 0',
right:'m9 5 7 7-7 7',
down:'m5 9 7 7 7-7',
tick:'m5 12 4 4 10-10',
folder:'M3 5h7l2 2h9v12H3zM3 10h18',
grid:'M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z',
book:'M12 5C9 3 6 3 2 4v15q6-1 10 1 4-2 10-1V4q-6-1-10 1v15',
star:'m12 2 3.1 6.4 7.1 1-5.1 5 1.2 7L12 18l-6.3 3.4 1.2-7-5.1-5 7.1-1Z',
add:'M12 3v18M3 12h18',
back:'M21 12H3m8-8-8 8 8 8',
edit:'M13 5H5a2 2 0 0 0-2 2v12q0 2 2 2h12q2 0 2-2v-7M9 12 19 2l3 3-10 10-4 1Z',
headset:'M3 13v-2a9 9 0 0 1 18 0v2M3 13a2 2 0 0 1 2-2h2v9H5a2 2 0 0 1-2-2zM21 13a2 2 0 0 0-2-2h-2v9h2a2 2 0 0 0 2-2z',
upgrade:'M12 16V4m-5 5 5-5 5 5M4 16v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2',
sync:'M21 10A9 9 0 0 0 5 6L3 9m0-6v6h6M3 14a9 9 0 0 0 16 4l2-3m0 6v-6h-6',
x:'m6 6 12 12M6 18 18 6',
help:'M21.5 12a9.5 9.5 0 1 1-19 0 9.5 9.5 0 1 1 19 0M9 9a3 3 0 1 1 5.1 2.2c-1 .9-2.1 1-2.1 3M12 17.5h.01',
check:'M21.5 12a9.5 9.5 0 1 1-19 0 9.5 9.5 0 1 1 19 0M7.4 12l3 3 6.4-6.4',
play:'M6 3.8a1 1 0 0 1 1.5-.85L21 11.1a1 1 0 0 1 0 1.8L7.5 21.05a1 1 0 0 1-1.5-.85Z',
pause:'M8 5v14M16 5v14',
prev:'M5 5v14M19 5l-10 7 10 7z',next:'M19 5v14M5 5l10 7-10 7z',
search:'M18 10.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 1 1 15 0M16 16l5.5 5.5',
download:'M12 3v13m-5-5 5 5 5-5M3 16v4h18v-4',
upload:'M12 16V3m-5 5 5-5 5 5M3 16v4h18v-4',
wave:'M2 10v4M7 6v12M12 2v20M17 7v10M22 10v4',
film:'M2 4h20v16H2zM10 9l5 3-5 3z',
repeat:'M17 2l4 4-4 4m4-4H7q-4 0-4 4m4 12-4-4 4-4m-4 4h14q4 0 4-4',
spark:'M10 3c1 6 3 8 9 9-6 1-8 3-9 9-1-6-3-8-9-9 6-1 8-3 9-9ZM20 2v5m-2.5-2.5h5'
};
const icon=k=>'<svg aria-hidden="true" class="'+k+'" viewBox="0 0 24 24"><path d="'+icons[k]+'" '+(['prev','next','play'].includes(k)?'fill="currentColor" ':k==='pause'?'stroke-width="4" ':'')+'/></svg>';
$$('[data-icon]').forEach(el=>el.innerHTML=icon(el.dataset.icon));
let toastHandle;
function toast(msg){clearTimeout(toastHandle);$('toast').textContent=msg;$('toast').hidden=false;toastHandle=setTimeout(()=>$('toast').hidden=true,2700)}
function popup(title,s){$('modalTitle').textContent=title;$('modalBody').innerHTML=s;if(!$('modal').open)$('modal').showModal();lockScroll();$('modal').scrollTop=0}
$('close').onclick=()=>$('modal').close();
async function api(act,data={}){
 let res=await fetch('api/'+act,{method:'POST',headers:{'Content-Type':'application/json','X-TingDu-Session':location.pathname.split('/')[1]},body:JSON.stringify(data)});
 let result=await res.json();
 if(!res.ok||result.error)throw Error(result.error||'请求失败，请重新打开软件。');
 return result;
}
window.addEventListener('unhandledrejection',e=>{toast((e.reason&&e.reason.message)||'操作未完成，请重试');console.error(e.reason)});
let platform='windows',course,records=[],state={},tab='',current='b1',scope=1,query='',favFilter='all',shown=65,queue=[],entries=new Map(),revealed=false;
let detail=null,readVoice='fast',partIndex=0,inVideo=false,repeatPart=false,archived=false;
const voiceName={fast:'快女声',slow:'慢男声'};
const val=(k,d=false)=>state[k]&&state[k][1]!=null?state[k][1]:d;
const isfav=id=>!!val('fav:'+id),isdone=id=>!!val('done:'+id);
let writes=Promise.resolve();
function put(key,value){
 const ver=Math.max(Date.now(),((state[key]||[])[0]||0)+1);
 let pair=state[key]=[ver,value];
 writes=writes.then(()=>api('state',{[key]:pair})).catch(e=>toast('本地保存失败，请重试。'+e.message));
 return writes;
}
function saveAs(url,name){
 if(window.FlowHost){window.FlowHost.save(url,name);return}
 const a=document.createElement('a');a.href=url+'?download=1';a.download=name;document.body.append(a);a.click();a.remove();
}
function norm(s){return (s||'').toLowerCase().replace(/[‘’']/g,'').replace(/[.,‿;:!?·，。？！、/()[\]\s_-]+/g,' ').trim()}
function loadIndex(){
 entries.clear();
 course.rows.forEach(([en,key,cn,hint],j)=>{
   const g=Math.floor(j/25)+1,id='b'+(j+1);
   entries.set(id,{id,n:j+1,group:g,en,key,cn,hint,title:course.groups[g-1][0],search:norm([en,cn,key,hint,course.groups[g-1][0]].join(' '))});
 });
 for(const r of records){
   if(val('hide:'+r.id))continue;
   (r.lines||[]).forEach((en,j)=>{
     let id='u'+r.id+'-'+j;
     entries.set(id,{id,n:j+1,work:r.id,ix:j,en,key:'',cn:r.title,title:r.title,hint:'来自你的作品，点标题可回到完整朗读。',search:norm(en+' '+r.title)})
   })
 }
 updateBadge()
}
function updateBadge(){$('favTotal').textContent=[...entries.keys()].filter(isfav).length||''}
function marked(e){
 let s=esc(e.en);
 if(!e.key)return s;
 let key=e.key.replace('‿',' ');
 return s.replace(esc(key),'<em>'+esc(e.key).replace('‿','<span class="arc">‿</span>')+'</em>');
}
function pickMenu(){
 if(tab==='favs')return [['all','全部收藏'],['todo','还没掌握'],['done','已经掌握'],['book','内置例句'],['user','我的作品']].map(([key,name])=>({key,name,count:favEntries().filter(e=>favMatch(e,key)).length}));
 return [{key:0,name:'全部 1000 句'},...course.groups.map(([name],j)=>({key:j+1,name}))]
}
function drawMenu(){
 const fav=tab==='favs', active=fav?favFilter:scope;
 const entry=fav?pickMenu().find(o=>o.key===active):{name:scope?course.groups[scope-1][0]:'全部 1000 句'};
 const title=query&&!fav?'全部短句搜索':entry.name;
 const label=fav?'筛选收藏':'切换练习组';
 const caption=fav?'我的收藏 · '+favEntries().length+' 句':query?'跨组搜索 · '+queue.length+' 句':
   scope?'第 '+pad(scope,2)+' 组':'全部练习组';
 for(const id of ['smallGroups','allGroups']){
   const button=$(id);
   button.disabled=fav&&!favEntries().length;
   button.innerHTML='<span class="groupTitle"><small>'+esc(caption)+'</small><strong>'+esc(title)+'</strong></span><span class="groupAction">'+icon('grid')+label+'</span>';
   button.setAttribute('aria-label',label+'，'+caption+'，'+title);
 }
 $('sort').hidden=!fav;refreshRail();
 $('find').placeholder=fav?'在收藏中搜索英文、中文或编号':'搜全部短句、中文或编号';
}
function listSummary(){
 const total=queue.length,done=queue.reduce((n,key)=>n+(isdone(key)?1:0),0);
 $('listTitle').textContent=query?'搜索结果':tab==='favs'?'收藏短句':'短句列表';
 $('listHead').textContent=(query?'找到 '+total+' 句':(tab==='learn'&&scope?'第 '+pad(scope,2)+' 组 · ':'')+total+' 句')+(done?' · 已掌握 '+done+' 句':'');
 const empty=tab==='favs'&&!favEntries().length;
 $('emptyFav').hidden=!empty;$('lib').hidden=empty&&!$('sentencePanel').open;
 $('playDeck').hidden=!total;
 $('noMatches').hidden=!!total||empty;
 $('practice').classList.toggle('no-favorites',empty);
 $('resetFilter').textContent=query?'清除搜索':'查看全部收藏';
}
function placeLibrary(){
 const mobile=innerWidth<=900,dlg=$('sentencePanel'),target=mobile?dlg:$('listDock');
 if($('lib').parentElement===target)return;
 if(!mobile&&dlg.open)dlg.close();
 target.appendChild($('lib'));
 if(!mobile)requestAnimationFrame(scrollToRow)
}
let initialChoice=null;
function openSentences(){
 if(!compact()){
  hideList=false;alignWorkspace();$('find').focus();return
 }
 if(playing)stop();
 initialChoice={id:current,scope,revealed};
 placeLibrary();
 openPanel('sentencePanel');
 requestAnimationFrame(scrollToRow)
}
function restoreList(){
 if(!initialChoice)return;
 const original=initialChoice;initialChoice=null;
 if(query||!queue.length||current!==original.id||scope!==original.scope||revealed!==original.revealed){
   $('find').value='';current=original.id;scope=original.scope;shown=65;revealed=original.revealed;
   renderPractice()
 }
}
function useSentence(id){
 if(!entries.has(id))return;
 if($('sentencePanel').open){
  initialChoice=null;$('sentencePanel').close();
  if(query){
    $('find').value='';
    if(tab==='learn'&&scope)scope=entries.get(id).group||scope;
    current=id;shown=65;revealed=false;renderPractice()
  }
  window.scrollTo(0,0)
 }
 select(id,true)
}

function favEntries(){return [...entries.values()].filter(e=>isfav(e.id))}
function favMatch(e,f){return f==='all'||f==='todo'&&!isdone(e.id)||f==='done'&&isdone(e.id)||f==='book'&&!e.work||f==='user'&&!!e.work}
function filterQueue(){
 let q=norm($('find').value);query=q;
 let fav=tab==='favs',list=fav?favEntries().filter(e=>favMatch(e,favFilter)):[...entries.values()].filter(e=>!e.work&&(!scope||q||scope===e.group));
 if(q){
   const tokens=q.split(' ');
   list=list.filter(e=>/^\d+$/.test(q)?e.n===+q:e.search.includes(q)||tokens.every(t=>e.search.includes(t)));
 }
 if(fav&&$('sort').value==='time')list.sort((a,b)=>state['fav:'+b.id][0]-state['fav:'+a.id][0]);
 if(q&&!/^\d+$/.test(q)){
   const score=e=>norm(e.key)===q?0:norm(e.en)===q?1:norm(e.en).startsWith(q+' ')?2:norm(e.en).includes(q)||norm(e.cn).includes(q)?3:4;
   list.sort((a,b)=>score(a)-score(b))
 }
 queue=list.map(e=>e.id);
 $('clear').hidden=!q;
 listSummary();
 if(!queue.includes(current)&&queue.length){current=queue[0];revealed=false;setTips(false)}
}
function drawRows(align=true){
 const view=$('view').value,box=$('items'),y=box.scrollTop;
 shown=Math.max(shown,queue.indexOf(current)+15);
 box.innerHTML=queue.slice(0,shown).map(id=>{
  const e=entries.get(id),cn=view==='cn',blind=view==='blind',tag=blind?'点此盲听':cn?esc(e.work?'我的作品 · '+e.title:e.cn):marked(e);
  return '<div class="item '+(current===id?'selected':'')+'" id="row-'+id+'"><button data-id="'+id+'" class="pick"><span class="pickgrid"><span class="idx">'+(e.work?'自 '+e.n:pad(e.n))+'</span><span class="'+(cn||blind?'':'eng')+'">'+tag+'</span><span class="sub">'+(view==='both'?esc(e.cn):'')+'</span></span></button>'+(isdone(id)?'<i class="ok">'+icon('check')+'</i>':'')+'<button aria-pressed="'+isfav(id)+'" class="itemStar '+(isfav(id)?'starred':'')+'" aria-label="收藏第'+e.n+'句" data-star="'+id+'">'+icon('star')+'</button></div>';
 }).join('')+(queue.length>shown?'<button id="more">继续显示 · 还有 '+(queue.length-shown)+' 句</button>':'');
 if(!queue.length)box.innerHTML='<div class="empty">没有匹配的句子。试试缩短关键词或更换分组。</div>';
 const active=box.querySelector('.selected .pick');if(active)active.setAttribute('aria-current','true');
 box.scrollTop=y;if(align)scrollToRow()
}
function scrollToRow(){
 const row=$('row-'+current),box=$('items');
 if(!row||!box.clientHeight)return;
 const r=row.getBoundingClientRect(),b=box.getBoundingClientRect();
 if(r.top<b.top||r.bottom>b.bottom)box.scrollTop+=r.top-b.top-Math.max(0,(b.height-r.height)*.36);
}
// Keep the two joined words on one line even at the largest text size.
function fitPhrase(){
 const el=$('english'),link=el.querySelector('em');
 el.style.removeProperty('font-size');
 el.style.removeProperty('max-width');
 if(!link||el.hidden||!el.clientWidth)return;
 const space=el.clientWidth-3;
 // A trailing punctuation mark may be glued to the pair by the line breaker.
 for(let i=0;i<3;i++){
  const width=Math.max(link.getBoundingClientRect().width,el.scrollWidth>el.clientWidth?el.scrollWidth:0);
  if(width<=space)break;
  el.style.fontSize=Math.max(16,Math.floor(parseFloat(getComputedStyle(el).fontSize)*space/width))+'px'
 }
 // Older Android WebViews have no balanced text wrapping.
 if(!CSS.supports('text-wrap','balance')&&el.clientHeight>parseFloat(getComputedStyle(el).lineHeight)*1.5){
  const height=el.clientHeight;
  let lo=Math.ceil(link.getBoundingClientRect().width),hi=el.clientWidth;
  for(let i=0;hi-lo>3&&i<7;i++){
   const test=Math.floor((lo+hi)/2);
   el.style.maxWidth=test+'px';
   if(el.clientHeight>height+1||el.scrollWidth>el.clientWidth+1)lo=test+1;else hi=test
  }
  el.style.maxWidth=hi+'px'
 }
}
function layoutSentence(){
 const center=$('studyCenter');
 if(!center.clientHeight)return;
 center.classList.remove('compact','foldHint');
 fitPhrase();
 const overflow=()=>center.scrollHeight>center.clientHeight+2;
 if(overflow()&&$('learnTip').hidden){
  center.classList.add('compact');
  if(overflow()&&!$('lessonNote').classList.contains('workNote')){
   center.classList.add('foldHint');
   if(overflow()&&!$('english').hidden){
    const el=$('english'),extra=center.scrollHeight-center.clientHeight;
    const size=parseFloat(getComputedStyle(el).fontSize);
    const desired=Math.max(size*.85,size*(el.clientHeight-extra-3)/Math.max(1,el.clientHeight));
    el.style.fontSize=Math.min(size,Math.max(20,Math.floor(desired)))+'px'
   }
  }
 }
}
function drawText(){
 const e=entries.get(current);if(!e)return;
 if(e.work&&(lastCustom||{}).id!==e.work){
   const id=e.work;
   api('item',{id}).then(x=>{if((entries.get(current)||{}).work===id){lastCustom=x;paint()}}).catch(()=>{})
 }
 const view=$('view').value,hidden=!revealed&&(view==='blind'||view==='cn');
 const n=queue.indexOf(current)+1,total=queue.length, number=e.work?'自 '+e.n:pad(e.n);
 $('counter').textContent=e.work?'我的作品 · 第 '+e.n+' 句':'课程编号 '+number+' · '+e.title;
 $('position').textContent=pad(n,2)+' / '+pad(total,2);
 $('positionFill').style.width=(total?n*100/total:0)+'%';
 $('sentenceCount').textContent=n+' / '+total;
 $('chooseSentence').setAttribute('aria-label','选短句，当前第 '+n+' 句，共 '+total+' 句'+(e.work?'':'，课程编号 '+number));
 if(e.work)$('unit').textContent='回到朗读 · '+e.title;
 $('promptTitle').textContent=e.work?'作品练习':'听辨提示';
 $('lessonNote').hidden=hidden;
 $('english').hidden=hidden;$('english').classList.toggle('long',e.en.length>29);
 $('english').classList.toggle('passage',e.en.length>90);
 $('english').innerHTML=hidden?'':marked(e);
 $('lessonNote').classList.toggle('workNote',!!e.work);
 $('zh').hidden=view==='en';$('zh').textContent=hidden&&view==='blind'?'先听一句，试着说出原句':e.cn;
 $('reveal').hidden=!hidden;$('hint').hidden=hidden;
 $('hint').textContent=hidden?'':e.work?'点下方作品标题，返回完整朗读。':e.hint;
 if(hidden)$('promptTitle').textContent=e.work?'作品练习':'课程编号 '+number;
 $('tipHead').disabled=!!e.work||hidden;
 $('unit').hidden=!e.work||hidden;
 if(e.work||hidden)setTips(false);
 $('tipHead').title=e.work||hidden?'':'展开或收起本组要点';
 if(!e.work){
  const [,...tips]=course.groups[e.group-1];
  $('tipTitle').textContent=(e.group<13?'本组发音要点':'本组场景练习')+' · '+e.title;
  $('tipBody').innerHTML=tips.map(t=>'<p>'+esc(t)+'</p>').join('')
 }
 $('downloadLine').hidden=!!e.work;
 style($('fav'),isfav(current));style($('done'),isdone(current));$('done').querySelector('span').textContent=isdone(current)?'已掌握':'标为掌握';
 $('prev').disabled=n<=1;$('next').disabled=n>=total&&!(total>1&&$('mode').value==='shuffle');
 $('fav').querySelector('span').textContent=isfav(current)?'已收藏':'收藏';
 $('fav').setAttribute('aria-label',isfav(current)?'取消收藏本句':'收藏本句');
 $('fav').title=$('fav').getAttribute('aria-label');
 $('done').setAttribute('aria-label',isdone(current)?'取消掌握标记':'标为掌握');
 const shadow=$('mode').querySelector('option[value="shadow"]');
 shadow.disabled=!!e.work&&Object.keys((records.find(r=>r.id===e.work)||{}).clips||{}).length<2;
 if(shadow.disabled&&$('mode').value==='shadow'){$('mode').value='one';mode='one'}
 practiceState();layoutSentence();
}
function renderPractice(align=true){
 filterQueue();drawMenu();drawText();drawRows(align);controls();
}
function changeGroup(key){
 stop();
 setTips(false);
 if(tab==='favs')favFilter=key;else scope=Number(key);
 current='';revealed=false;shown=65;$('find').value='';$('items').scrollTop=0;renderPractice();remember();
 window.scrollTo(0,0)
}
function remember(){if(tab==='learn'&&current&&current[0]==='b')put('resume',current)}
function toggleFav(id){
 const old=queue.indexOf(current),add=!isfav(id);
 put('fav:'+id,add);updateBadge();
 if(tab==='favs'&&id===current&&!add){stop();filterQueue();current=queue[Math.max(0,Math.min(old,queue.length-1))]||'';revealed=false}
 if(tab==='reader')drawLines(false);else renderPractice(false);
 toast(add?'已加入收藏':'已从收藏移除')
}
$('find').oninput=()=>{
 stop();revealed=false;shown=65;$('items').scrollTop=0;
 if(!$('find').value.trim()&&tab==='learn'&&scope&&entries.has(current))scope=entries.get(current).group||scope;
 filterQueue();if(query&&queue.length)current=queue[0];renderPractice()
};
$('clear').onclick=()=>{$('find').value='';$('find').oninput();if(!initialChoice)remember()};
$('sort').onchange=()=>{renderPractice()};
$('view').onchange=()=>{revealed=false;setTips(false);drawText();drawRows()};
$('reveal').onclick=()=>{revealed=true;drawText()};
function setTips(on){
 $('tipHead').setAttribute('aria-expanded',on);
 $('learnTip').hidden=!on;
 $('underPhrase').classList.toggle('expanded',on);
 if(!on)$('studyCenter').scrollTop=0
}
$('tipHead').onclick=()=>{
 setTips($('learnTip').hidden);
 if(!$('learnTip').hidden){
  const area=$('studyCenter'),note=$('lessonNote');
  if(area.scrollHeight>area.clientHeight+2){
   area.scrollTop+=note.getBoundingClientRect().top-area.getBoundingClientRect().top-10
  }else note.scrollIntoView({block:'nearest'})
 }else layoutSentence()
};
$('unit').onclick=()=>{const e=entries.get(current);if(e.work)openItem(e.work,e.ix)};
$('fav').onclick=()=>toggleFav(current);
$('done').onclick=()=>{
 const flag=!isdone(current);put('done:'+current,flag);
 if(tab==='favs'&&['todo','done'].includes(favFilter))stop();
 renderPractice(false);toast(flag?'已标为掌握':'已改为待复习')
};
$('items').onclick=e=>{
 let star=e.target.closest('[data-star]'),pick=e.target.closest('[data-id]');
 if(star)toggleFav(star.dataset.star);
 if(pick)useSentence(pick.dataset.id);
 if(e.target.closest('#more')){shown+=100;drawRows(false)}
};
$('downloadLine').onclick=()=>{let n=entries.get(current).n;saveAs(soundPath(n,voice),'英语连读-'+pad(n)+'-'+voiceName[voice]+'.mp3')};


const audio=new Audio(),soundPath=(n,v)=>'sound/'+n+(v==='fast'?'a':'b')+'.mp3';
let voice='fast',pref='fast',mode='one',playing=false,playSerial=0,loaded='',gap,phase=0,frame,boundTimer,lastCustom=null,offset=0,cut=0;
function rec(){
 const e=entries.get(current);
 if(!e)return [0,[]];
 if(!e.work)return course.clips[e.n-1][voice==='fast'?0:1];
 const info=(lastCustom||{}).id===e.work?(lastCustom.clips[voice]||{parts:[]}).parts[e.ix]:null;
 return [info?info.end-info.start:0,(info||{}).bars||Array(96).fill(9)]
}
function paint(){
 const canvas=$('wave'),ratio=devicePixelRatio||1,w=Math.round(canvas.clientWidth*ratio),h=Math.round(canvas.clientHeight*ratio);
 if(!w||!h)return;
 const [d,arr]=rec(),tm=loaded?Math.max(0,Math.min(d,audio.currentTime-offset)):0;
 $('timer').textContent=tm.toFixed(1)+'s';$('duration').textContent=d?d.toFixed(1)+'s':'--';
 if(canvas.width!==w||canvas.height!==h){canvas.width=w;canvas.height=h}
 const x=canvas.getContext('2d');x.clearRect(0,0,w,h);
 const count=Math.floor(w/(4.8*ratio)),step=w/count;
 x.lineWidth=Math.max(1,Math.min(3.6*ratio,step*.6));x.lineCap='round';
 for(let b=0;b<count;b++){
  const height=Math.max(.58*ratio,(arr[Math.floor(arr.length*b/count)]||0)*.0043*h);
  x.strokeStyle=(b/count<tm/d)?waveAfter:waveBefore;x.beginPath();x.moveTo(step*(b+.5),h*.5-height);x.lineTo(step*(b+.5),h*.5+height);x.stroke()
 }
}
function controls(){
 const label=playing?'暂停':'播放';
 $('practice').classList.toggle('playing',playing);
 $('play').innerHTML=icon(playing?'pause':'play')+'<span>'+label+'</span>';
 $('play').title=label;$('play').setAttribute('aria-label',label);
 const e=entries.get(current),custom=e&&e.work?(records.find(r=>r.id===e.work)||{}).clips:null;
 if(custom&&!custom[voice])voice=custom.fast?'fast':'slow';
 $$('[data-voice]').forEach(el=>{style(el,el.dataset.voice===voice,'on');el.disabled=!!custom&&!custom[el.dataset.voice]});
 paint()
}
function stop(reset=true){
 ++playSerial;clearTimeout(gap);clearTimeout(boundTimer);cancelAnimationFrame(frame);
 audio.onended=null;audio.pause();playing=false;$('stageStatus').textContent='';
 if(reset){loaded='';voice=pref;phase=0;offset=0;cut=0}
 controls()
}
function select(id,play){
 if(!id||!entries.has(id))return;
 stop();const prev=$('row-'+current);if(prev){prev.classList.remove('selected');prev.querySelector('.pick').removeAttribute('aria-current')}
 current=id;revealed=false;
 if(!$('row-'+id))drawRows(false);
 const row=$('row-'+id);
 if(row){row.classList.add('selected');row.querySelector('.pick').setAttribute('aria-current','true')}
 setTips(false);drawText();scrollToRow();remember();controls();
 if(innerWidth<=900&&!dialogVisible()&&$('playDeck').getBoundingClientRect().top<50)window.scrollTo(0,0);
 if(play)start()
}
function nextId(){
 if($('mode').value==='shuffle'&&queue.length>1)return queue[(queue.indexOf(current)+1+Math.floor(Math.random()*(queue.length-1)))%queue.length];
 return queue[queue.indexOf(current)+1]
}
function finished(epoch){
 if(epoch!==playSerial)return;
 ++playSerial;let ticket=playSerial;
 audio.onended=null;audio.pause();cancelAnimationFrame(frame);clearTimeout(boundTimer);
 let next=null,delay=0,np=0;
 if(mode==='shadow'&&phase<2&&!$('mode').querySelector('option[value="shadow"]').disabled){
  np=phase+1;delay=phase===0?590:(settings.gap==='auto'?Math.max(2250,rec()[0]*1000+930):Number(settings.gap)*1000);
  $('stageStatus').textContent=phase===0?'准备听慢读':'轮到你跟读了'
 }else if(mode==='loop'){delay=1150;$('stageStatus').textContent='准备重听'}
 else if(['shadow','list','shuffle'].includes(mode)&&(next=nextId())){delay=mode==='shadow'?1150:850;$('stageStatus').textContent='准备听下一句'}
 else{stop();if(['shadow','list'].includes(mode))$('stageStatus').textContent='本次播放结束';return}
 loaded='';
 gap=setTimeout(()=>{if(ticket!==playSerial)return;if(next)select(next,true);else{phase=np;start()}},delay)
}
async function start(resume=false,seek=null){
 if(!queue.length)return;
 const epoch=++playSerial;clearTimeout(gap);clearTimeout(boundTimer);cancelAnimationFrame(frame);
 const e=entries.get(current);if(!e)return;
 remember();playing=true;mode=$('mode').value;
 if(!resume)voice=mode==='shadow'?(phase===1?'slow':'fast'):pref;
 controls();
 let file,beg=0,end=0;
 try{
   if(e.work){
    if((lastCustom||{}).id!==e.work||!lastCustom.clips[voice])lastCustom=await api('item',{id:e.work});
    if(epoch!==playSerial)return;
    const clip=lastCustom.clips[voice];file='files/'+e.work+'/'+clip.audio;beg=clip.parts[e.ix].start;end=clip.parts[e.ix].end;
   }else file=soundPath(e.n,voice);
   const same=loaded===current+voice;
   if(!same){audio.src=file;loaded=current+voice}
   offset=beg;cut=end;
   if(!resume||!same||audio.ended||seek!==null)audio.currentTime=beg+(seek==null?0:seek)*rec()[0];
   $('stageStatus').textContent=mode==='shadow'?['先听快读','慢速听辨','快读对照'][phase]:'';
   audio.onended=()=>finished(epoch);
   function tick(){if(epoch!==playSerial)return;if(cut&&audio.currentTime>=cut){finished(epoch);return}paint();frame=requestAnimationFrame(tick)}
   await audio.play();
   if(epoch===playSerial){
    if(cut){
     const check=()=>{if(epoch!==playSerial)return;const diff=cut-audio.currentTime;if(diff<=.018)finished(epoch);else boundTimer=setTimeout(check,Math.max(15,diff*950))};
     check()
    }
    tick()
   }
 }catch(err){if(epoch===playSerial){stop();toast('暂时无法播放这段音频，请重试。');console.error(err)}}
}
$('play').onclick=()=>playing?stop(!loaded):start(!!loaded);
$('prev').onclick=()=>select(queue[queue.indexOf(current)-1],true);$('next').onclick=()=>select(nextId(),true);
$('wave').onclick=e=>{let m=$('wave').getBoundingClientRect();start(!!loaded,Math.min(.985,Math.max(0,(e.clientX-m.left)/m.width)))};
$('mode').onchange=()=>{const was=playing;stop();mode=$('mode').value;drawText();if(was)start()};
$$('[data-voice]').forEach(el=>el.onclick=()=>{pref=el.dataset.voice;stop();if($('mode').value==='shadow')$('mode').value='one';practiceState();start()});
window.addEventListener('resize',paint);
// Pointer clicks on the sentence list should not steal the spacebar player shortcut.
let keyFocus=false;
document.addEventListener('pointerdown',()=>{keyFocus=false},{passive:true});
document.addEventListener('keydown',e=>{
 if(e.key==='Tab')keyFocus=true;
 if(dialogVisible()||e.isComposing||!['learn','favs'].includes(tab)||!queue.length||e.ctrlKey||e.altKey||e.metaKey||/INPUT|SELECT|TEXTAREA/.test(e.target.tagName))return;
 if(e.code==='Space'){if(keyFocus&&e.target.closest('button,summary'))return;e.preventDefault();$('play').click()}
 if(e.code==='ArrowLeft'){e.preventDefault();$('prev').click()}
 if(e.code==='ArrowRight'){e.preventDefault();$('next').click()}
 if(e.code==='KeyS'&&!e.repeat)toggleFav(current)
});
let autosave,dirty=false,saving=Promise.resolve();
function refreshCount(){
 const s=$('text').value;$('count').textContent=(s.match(/[a-zA-Z]+(?:['’-][a-zA-Z]+)*/g)||[]).length+' 词 · '+s.length.toLocaleString()+' 字符';
}
function flushDraft(){
 clearTimeout(autosave);
 if(!dirty)return saving;
 const d={title:$('title').value,text:$('text').value};dirty=false;
 saving=saving.then(()=>api('draft',d)).then(()=>{if(!dirty)$('autosave').textContent=d.text||d.title?'草稿已保存到本机':''}).catch(()=>{dirty=true;$('autosave').textContent='草稿未保存，请重试。'});
 return saving
}
function onEdit(){refreshCount();dirty=true;$('autosave').textContent='正在保存…';clearTimeout(autosave);autosave=setTimeout(flushDraft,350)}
function setEditor(text,title,save=true){$('text').value=text;$('title').value=title;refreshCount();if(save){onEdit();flushDraft()}}
$('title').oninput=$('text').oninput=onEdit;
$('tryDemo').onclick=()=>{if($('text').value.trim()&&!confirm('用示例替换当前草稿吗？已生成的作品会保留。'))return;
 setEditor("What a beautiful morning! Can you hear the birds outside?\nI'll take a walk after breakfast. Would you like to come along?",'A morning walk')};
$('reset').onclick=()=>{if(!$('text').value||confirm('清空当前草稿吗？已保存的作品不受影响。'))setEditor('','')};
$('openFile').onclick=()=>$('file').click();
$('file').onchange=e=>{importFile(e.target.files[0]);e.target.value=''};
async function importFile(f){
 if(!f)return;
 if(f.size>16777216)return toast('请选择小于 16 MB 的文件。');
 if($('text').value.trim()&&!confirm('导入文件会替换当前草稿。继续吗？'))return;
 $('openFile').disabled=true;$('autosave').textContent='正在提取文字…';
 try{
 const buf=await new Promise((resolve,reject)=>{
   const reader=new FileReader();
   reader.onload=()=>resolve(reader.result);
   reader.onerror=()=>reject(new Error('无法读取文件，请检查文件权限。'));
   reader.readAsArrayBuffer(f);
 });
 const chunk=new Uint8Array(buf);let data='';
 for(let i=0;i<chunk.length;i+=24576)data+=btoa(String.fromCharCode(...chunk.subarray(i,i+24576)));
 const r=await api('parse',{name:f.name,data});setEditor(r.text,f.name.replace(/\.[^.]+$/,'').slice(0,80));toast('已读取文件，原文可在生成前编辑。')
 }catch(e){$('autosave').textContent='';toast(e.message)}finally{$('openFile').disabled=false}
}
$('drop').ondragover=e=>{e.preventDefault();$('drop').classList.add('drag')};
$('drop').ondragleave=()=>$('drop').classList.remove('drag');
$('drop').ondrop=e=>{e.preventDefault();$('drop').classList.remove('drag');importFile(e.dataTransfer.files[0])};
$('generate').onclick=async()=>{
 let want=[];if($('wantFast').checked)want.push('fast');if($('wantSlow').checked)want.push('slow');
 if(!want.length)return toast('至少选择一种声音。');
 const text=$('text').value;
 if(!/[a-zA-Z]/.test(text))return toast('请先导入或输入一段英文。');
 if(text.length>30000)return toast('单篇最多 30000 字符，请分篇生成。');
 if(/[\u3400-\u9fff]/.test(text)&&!confirm('朗读只处理英文，将略过汉字。原文会完整保留。继续吗？'))return;
 $('generate').disabled=true;
 try{
 await flushDraft();
 const item=await api('create',{title:$('title').value,text,want,video:$('wantVideo').checked});
 records.unshift(item);loadIndex();await openItem(item.id);scheduleJobs()
 }finally{$('generate').disabled=false}
};
function stamp(t){const d=new Date(t);return (d.getMonth()+1)+' 月 '+d.getDate()+' 日 '+pad(d.getHours(),2)+':'+pad(d.getMinutes(),2)}
const inProgress=r=>['working','queued'].includes(r.status);
function drawShelf(){
 const q=norm($('workQuery').value);
 const list=records.filter(r=>!!val('hide:'+r.id)===archived&&(!q||norm(r.title+' '+r.lines.join(' ')).includes(q)));
 $('works').classList.toggle('virgin',!records.length&&!q&&!archived);
 $('archived').textContent=archived?'全部作品':'已归档';
 $('shelf').innerHTML=list.map(r=>{
  let badges=Object.keys(r.clips).map(k=>voiceName[k]).join(' · ')||'原文已保存';
  if(Object.values(r.clips).some(c=>c.video))badges+=' · 视频';
  return '<button class="work card" data-item="'+r.id+'"><div class="row between"><h3>'+esc(r.title)+'</h3><span class="badge">'+(inProgress(r)?r.progress+'%':r.status==='ready'?r.lines.length+' 句':'可继续')+'</span></div><p lang="en">'+esc(r.lines[0]||r.message)+'</p><div class="row between"><small>'+badges+'</small><small>'+stamp(r.created)+'</small></div></button>';
 }).join('');
 if(!list.length)$('shelf').innerHTML='<div class="empty card"><i>'+icon(q?'search':'headset')+'</i><h2>'+(q?'没有找到这篇练习':archived?'没有已归档的作品':'从一段喜欢的英文开始')+'</h2><p>'+(q?'可以搜索标题或原句。':'生成的原文、音频与视频会保存在这里。')+'</p><button class="primary" data-tab="create">导入英文</button></div>'
}
$('workQuery').oninput=drawShelf;$('archived').onclick=()=>{archived=!archived;drawShelf()};
$('shelf').onclick=e=>{const t=e.target.closest('[data-item]');if(t)openItem(t.dataset.item)};
$('folder').onclick=()=>api('folder');$('readFolder').onclick=()=>api('folder',{id:detail.id});


let readerSerial=0,litIndex=-1,anim,jobTimer,fetching=false,savedTick=0,lastView=0;
function currentPlayer(){return inVideo?$('movie'):$('reading')}
function readClip(){return detail&&detail.clips[readVoice]}
function savePosition(){const p=currentPlayer();if(tab==='reader'&&detail&&readClip()&&p.currentTime>0)put('pos:'+detail.id,{voice:readVoice,time:p.ended?0:p.currentTime})}
function exitReading(){
 cancelAnimationFrame(anim);savePosition();
 for(const m of [$('reading'),$('movie')]){m.pause();m.onloadedmetadata=null;m.removeAttribute('src');m.load()}
}
function drawJob(){
 $('readTitle').textContent=detail.title;
 $('readInfo').textContent=stamp(detail.created)+'　·　'+(Object.keys(detail.clips).length?Object.values(detail.clips)[0].parts.length+' 句':'原文已保存');
 const active=inProgress(detail);
 $('jobProgress').hidden=detail.status==='ready';
 $('jobStatus').textContent=(active?detail.progress+'%　':'')+detail.message;
 $('jobBar').style.width=(detail.progress||0)+'%';
 $('jobCancel').textContent=active?'暂停':'继续生成';
 $('jobCancel').disabled=false;
 $('readReady').hidden=!Object.keys(detail.clips).length;
 $('jobBoth').hidden=active||Object.keys(detail.clips).length!==1;
 $('jobAdd').hidden=active||!Object.values(detail.clips).some(c=>!c.video);
 $('archive').hidden=active;$('archive').textContent=val('hide:'+detail.id)?'取消归档':'归档';
 $('readFolder').hidden=platform==='android';
 $$('[data-rv]').forEach(btn=>{style(btn,btn.dataset.rv===readVoice,'on');btn.disabled=!detail.clips[btn.dataset.rv]});
 $('watch').hidden=!(readClip()||{}).video;
 $('watch').innerHTML=icon(inVideo?'headset':'film')+(inVideo?'听音频':'看视频');
 $('downloads').innerHTML=Object.keys(detail.clips).map(v=>{
  const c=detail.clips[v];return '<div class="down"><b>'+voiceName[v]+'　<small>'+time(c.duration)+'</small></b><button data-get="'+c.audio+'">'+icon('download')+c.audio.split('.').pop().toUpperCase()+'</button>'+(c.video?'<button data-get="'+v+'.mp4">'+icon('download')+'MP4</button>':'')+'</div>'
 }).join('')
}
function userKey(n){return 'u'+detail.id+'-'+n}
function drawLines(scroll=true){
 const clip=readClip();if(!clip)return;
 const y=$('lines').scrollTop;
 $('lines').innerHTML=clip.parts.map((p,n)=>'<div id="s'+n+'" class="sentence '+(n===partIndex?'selected':'')+'"><button data-seek="'+n+'"><time>'+time(p.start)+'</time>'+esc(p.text)+'</button><button class="itemStar '+(isfav(userKey(n))?'starred':'')+'" aria-label="收藏第'+(n+1)+'句" data-us="'+n+'">'+icon('star')+'</button></div>').join('');
 $('lines').scrollTop=y;setPart(partIndex,scroll)
}
function setPart(n,scroll){
 const p=readClip()&&readClip().parts[n];if(!p)return;
 const oldPart=$('s'+partIndex);if(oldPart)oldPart.classList.remove('selected');partIndex=n;litIndex=-1;
 const a=$('s'+n);if(a)a.classList.add('selected');
 $('readCount').textContent=(n+1)+' / '+readClip().parts.length;
 $('liveText').innerHTML='<p>'+p.words.map(([word],idx)=>'<span data-w="'+idx+'">'+esc(word)+'</span>').join(' ')+'</p>';
 style($('readFav'),isfav(userKey(n)));$('readFav').innerHTML=icon('star')+(isfav(userKey(n))?'已收藏':'收藏本句');
 if(a&&scroll){
  const box=$('lines'),z=box.getBoundingClientRect(),r=a.getBoundingClientRect();
  if(r.bottom>z.bottom||r.top<z.top)box.scrollTop+=r.top-z.top-5
 }
}
function readTick(){
 if(tab!=='reader'||!readClip())return;
 const m=currentPlayer(),t=m.currentTime,parts=readClip().parts;
 if(repeatPart&&!m.paused&&t>=parts[partIndex].end-.012){m.currentTime=parts[partIndex].start;return}
 let idx=parts.findIndex(v=>v.start<=t&&v.end+.03>t);
 if(idx<0)idx=parts.findIndex(v=>v.start>t)-1;
 if(idx===-2)idx=parts.length-1;
 if(idx>=0&&idx!==partIndex)setPart(idx,true);
 const words=(parts[partIndex]||{}).words||[];
 let lit=0;while(lit+1<words.length&&t>=words[lit+1][1])lit++;
 if(lit!==litIndex){
  const prevLit=$('liveText').querySelector('.lit');if(prevLit)prevLit.classList.remove('lit');
  const nextLit=$('liveText').querySelector('[data-w="'+lit+'"]');if(nextLit)nextLit.classList.add('lit');litIndex=lit
 }
 if(!m.paused&&Date.now()-savedTick>5000){savedTick=Date.now();savePosition()}
}
function startTicks(){cancelAnimationFrame(anim);function loop(){readTick();if(!currentPlayer().paused&&tab==='reader')anim=requestAnimationFrame(loop)}loop()}
for(const em of [$('movie'),$('reading')]){
 em.addEventListener('play',startTicks);
 em.addEventListener('seeked',()=>{if(em===currentPlayer())readTick()});
 em.addEventListener('pause',()=>{if(em===currentPlayer())savePosition()});
 em.onended=()=>{if(em===currentPlayer()&&repeatPart&&tab==='reader'){em.currentTime=readClip().parts[partIndex].start;em.play()}}
}
function displayClip(pos=0,play=false){
 let clip=readClip();if(!clip)return;
 $('movie').hidden=!inVideo;$('reading').hidden=inVideo;$('liveText').hidden=inVideo;
 let m=currentPlayer();
 m.onloadedmetadata=()=>{m.currentTime=Math.min(Math.max(0,pos),Math.max(0,m.duration-.02));readTick()};
 m.src='files/'+detail.id+'/'+(inVideo?readVoice+'.mp4':clip.audio);
 drawJob();drawLines();if(play)m.play().catch(()=>toast('点播放继续试听。'))
}
async function openItem(id,line=-1){
 const seq=++readerSerial;const item=await api('item',{id});
 if(seq!==readerSerial)return;
 switchPage('reader');detail=item;
 const previous=val('pos:'+id,{});
 readVoice=previous.voice&&item.clips[previous.voice]?previous.voice:item.clips.fast?'fast':item.clips.slow?'slow':'fast';
 partIndex=line>=0?line:0;inVideo=false;repeatPart=false;style($('rl'),false);
 drawJob();
 if(readClip())displayClip(line>=0?((readClip().parts[line]||{}).start||0):previous.time||0);
 scheduleJobs()
}
$('readFav').onclick=()=>toggleFav(userKey(partIndex));
$('lines').onclick=e=>{
 const jump=e.target.closest('[data-seek]'),s=e.target.closest('[data-us]');
 if(s)toggleFav(userKey(+s.dataset.us));
 if(jump){const n=+jump.dataset.seek;setPart(n,false);const m=currentPlayer();m.currentTime=readClip().parts[n].start;m.play()}
};
$('liveText').onclick=e=>{const st=e.target.closest('[data-w]');if(!st)return;const w=readClip().parts[partIndex].words[+st.dataset.w];$('reading').currentTime=w[1];$('reading').play()};
$('rl').onclick=()=>{repeatPart=!repeatPart;style($('rl'),repeatPart);if(repeatPart){const m=currentPlayer();m.currentTime=readClip().parts[partIndex].start;m.play()}};
$('watch').onclick=()=>{let p=currentPlayer(),t=p.currentTime,play=!p.paused;p.pause();inVideo=!inVideo;displayClip(t,play)};
$$('[data-rv]').forEach(btn=>btn.onclick=()=>{
 const v=btn.dataset.rv;if(!detail.clips[v])return;
 const m=currentPlayer();m.pause();readVoice=v;
 if(!readClip().video)inVideo=false;
 displayClip((readClip().parts[partIndex]||{}).start||0,true)
});
function downloadMedia(f){
 const name=detail.title.slice(0,45).replace(/[\\/:*?"<>|]/g,'_')+'-'+(f.startsWith('fast')?'快女声':f.startsWith('slow')?'慢男声':'原文')+'.'+f.split('.').pop();
 saveAs('files/'+detail.id+'/'+f,name)
}
$('downloads').onclick=e=>{const btn=e.target.closest('[data-get]');if(btn)downloadMedia(btn.dataset.get)};
$('source').onclick=()=>{popup('导入原文','<div id="raw">'+esc(detail.text)+'</div><div class="row"><button class="primary" id="txtFile">保存 TXT</button><button id="copy" class="outline">复制原文</button></div>');$('txtFile').onclick=()=>downloadMedia('text.txt');$('copy').onclick=async()=>{try{await navigator.clipboard.writeText(detail.text);$('copy').textContent='已复制'}catch(ignored){window.getSelection().selectAllChildren($('raw'));document.execCommand('copy');$('copy').textContent='已选中原文'}}};
$('edit').onclick=()=>{if($('text').value.trim()&&$('text').value!==detail.text&&!confirm('用这篇原文替换当前草稿吗？原作品仍然保留。'))return;setEditor(detail.text,detail.title);switchPage('create')};
$('archive').onclick=async()=>{let flag=!val('hide:'+detail.id);await put('hide:'+detail.id,flag);loadIndex();archived=false;switchPage('works');toast(flag?'已归档。可在“已归档”恢复。':'已恢复')};
async function extend(extra){
 let r=await api('create',Object.assign({id:detail.id},extra));records=records.map(o=>o.id===r.id?r:o);
 detail=await api('item',{id:r.id});drawJob();scheduleJobs()
}
$('jobAdd').onclick=()=>extend({video:true});$('jobBoth').onclick=()=>extend({both:true});
$('jobCancel').onclick=async()=>{if(inProgress(detail)){$('jobCancel').disabled=true;await api('cancel',{id:detail.id})}else await extend({})};
function scheduleJobs(){
 clearTimeout(jobTimer);if(records.some(inProgress))jobTimer=setTimeout(checkJobs,900)
}
async function checkJobs(){
 if(fetching)return;fetching=true;
 try{
  const old=records;records=await api('list');
  let altered=records.some((r,i)=>r.id!==(old[i]||{}).id||Object.keys(r.clips).length!==Object.keys((old[i]||{}).clips||{}).length||r.status!==(old[i]||{}).status);
  if(altered){loadIndex();lastCustom=null;refreshRail()}
  if(tab==='works')drawShelf();
  if(tab==='reader'&&detail){
    const id=detail.id,now=records.find(o=>o.id===id);
    if(now&&detail.updated!==now.updated){
       const item=await api('item',{id});
       if(tab==='reader'&&(detail||{}).id===id){
        const before=!!readClip();detail=item;if(!readClip())readVoice=item.clips.fast?'fast':item.clips.slow?'slow':'fast';
        drawJob();if(!before&&readClip())displayClip(0)
       }
    }
  }
 }catch(e){console.error(e)}finally{fetching=false;scheduleJobs()}
}
function switchPage(name){
 if(tab==='reader')exitReading();
 if(tab==='create'&&dirty)flushDraft();
 closeDrawer();stop();tab=name;
 for(const id of ['create','reader','works','practice'])$(id).hidden=id!==(name==='learn'||name==='favs'?'practice':name);
 $$('nav button').forEach(btn=>style(btn,btn.dataset.tab===(name==='reader'?'works':name),'sel'));
 if(name==='learn'||name==='favs'){
   favFilter='all';revealed=false;$('find').value='';shown=65;
   current=name==='learn'?val('resume','b1'):'';
   if(!entries.has(current)&&name==='learn')current='b1';
   if(name==='learn')scope=entries.get(current).group||1;
   $('items').scrollTop=0;renderPractice();
   setTips(false);
 }
 if(name==='works'){drawShelf();scheduleJobs()}
 refreshRail();alignWorkspace();
 window.scrollTo(0,0);
}
document.addEventListener('click',e=>{const b=e.target.closest('[data-tab]');if(b)switchPage(b.dataset.tab)});
$('help').onclick=()=>popup('怎么练习','<p><b>选组与选句。</b> 点组名旁的「切换练习组」。手机点「选短句」，也可以左右滑动英文切句。电脑直接点右侧列表，顶部按钮可以收起列表。点左上角展开练习目录。点「听辨提示」可展开本组要点。播放方式、盲听和单句下载都在「练习选项」里。</p><p><b>先听一遍。</b> 小弧线连接本句要连读的词。/ə/ 是轻而短的元音，[ɾ] 表示舌尖快速轻点上齿龈。读法会随重音和语速改变。</p><p><b>再试着说。</b> 留白跟读会依次放快女声、慢男声，留出时间给你跟读，再用快女声对照。切换盲听可以先听后看。</p><p><b>搜词与收藏。</b> 练习页能搜完整英文、词组、中文或 001 到 1000 的编号。在作品里点星，可以把自己的句子放进同一个收藏夹。归档后，对应的收藏暂时隐藏。</p><p><b>导入朗读。</b> 适合英文文章、短句和对话。标点与换行帮助断句，数字、缩写、人名和多音词可能需要手动改写。视频的高亮时间由语音模型估计，连读处可能稍有偏差。</p><p><b>快捷键</b>　空格播放或暂停，左右键切句，S 收藏，Ctrl + K 搜索短句、练习组和作品。应用使用本地 Kokoro 合成美音。保存的原文和录音都在你的设备上。</p>');
// Local preferences and the same settings surface for desktop and mobile.
const defaults={voice:'fast',size:'normal',gap:'auto',theme:'dark'};
let settings=Object.assign({},defaults),topic=0,activePick='',groupOptions=[];
function loadPreferences(){
 const raw=val('prefs',{})||{};
 Object.keys(defaults).forEach(key=>{
  const buttons=$$('[data-pref="'+key+'"] button');
  const v=buttons.some(b=>b.dataset.value===raw[key])?raw[key]:defaults[key];
  settings[key]=v;
  buttons.forEach(b=>style(b,b.dataset.value===v,'chosen'));
 });
 applyAppearance();
 pref=settings.voice;
 if(!playing){voice=pref;controls()}
}
function versionRow(){
 $('deviceName').textContent=(platform==='android'?'Android':'Windows')+' 版 · 英语连读 1000 句';
 api('update',{action:'status'}).then(d=>{
  $('versionName').textContent='v'+d.current;
  $('upLabel').textContent=d.status==='available'?'新版 '+d.latest:({
     ready:'可安装',incomplete:'安装未完成',permission:'等待授权',saving:'正在保存',saved:'尚未安装',
     downloading:'下载中',preparing:'准备安装',installing:'等待确认',restoring:'正在校验',current:'已是最新版'
   }[d.status]||'查看版本');
  $('routeLabel').textContent=routeName(d.source);
 }).catch(()=>$('versionName').textContent='本机版');
}
const screens=['groupPanel','sentencePanel','optionsPanel','settingsPanel','modal','searchPanel','navPanel'];
function dialogVisible(){return screens.some(id=>$(id).open)}
function lockScroll(){document.documentElement.classList.toggle('panel-open',dialogVisible())}
function openPanel(id){
 const sheet=$(id);if(!sheet.open)sheet.showModal();
 lockScroll();
 const content=sheet.querySelector('.panel-content');
 if(content)content.scrollTop=0;
}
screens.forEach(id=>{
 const screen=$(id);
 screen.addEventListener('close',()=>{
   lockScroll();
   if(id==='modal'&&$('settingsPanel').open)versionRow();
 });
 screen.addEventListener('click',event=>{
  if(event.target!==screen)return;
  let r=screen.getBoundingClientRect();
  if(event.clientY<r.top||event.clientY>r.bottom||event.clientX<r.left||event.clientX>r.right)screen.close()
 });
 const head=id==='sentencePanel'?$('lib').querySelector('.libraryHead'):screen.querySelector('.panel-head');
 if(head){
  let touch=null;
  head.addEventListener('touchstart',e=>{touch=e.touches[0].clientY},{passive:true});
  head.addEventListener('touchend',e=>{
   if(screen.open&&touch!==null&&e.changedTouches[0].clientY-touch>72&&innerWidth<=740)screen.close();
   touch=null
  },{passive:true})
 }
});
$$('[data-close]').forEach(b=>b.onclick=()=>$(b.dataset.close).close());
$('settingsBtn').onclick=async()=>{
 if(tab==='create')await flushDraft();
 if(tab==='reader')currentPlayer().pause();
 if(playing)stop();
 versionRow();openPanel('settingsPanel');
};
$$('[data-pref] button').forEach(b=>b.onclick=()=>{
 const key=b.parentNode.dataset.pref;
 settings[key]=b.dataset.value;
 put('prefs',Object.assign({},settings));
 if(key==='voice'){pref=settings.voice;stop()}
 applyAppearance();
 $$('[data-pref="'+key+'"] button').forEach(el=>style(el,el===b,'chosen'));
});
$('dataInfo').onclick=()=>{
 const phone=platform==='android';
 const text=phone?'收藏、学习进度和作品保存在应用本地。卸载或清除数据前，请先同步到电脑。重要作品也可在「我的作品」里单独保存。':'收藏、进度和作品保存在「听读.exe」旁的「我的练习」文件夹。备份前请先退出软件，把整个文件夹复制到其他位置。';
 popup('本机数据与备份','<p>'+text+'</p><p>同步会合并两端的收藏、进度、练习偏好和已完成的作品。未生成的草稿只保存在当前设备。</p><p>检查更新不上传你的原文、录音和练习记录。</p>'+(phone?'':'<button class="primary" id="openData">打开我的练习</button>'));
 if(!phone)$('openData').onclick=()=>api('folder')
};
function groupProgress(g){
 const start=g?(g-1)*25:0,end=g?start+25:course.rows.length;
 let count=0;for(let i=start+1;i<=end;i++)if(isdone('b'+i))count++;
 return count
}
function readTopic(g){return course.sections.find(t=>t[1]<=g&&t[2]>=g)||['全部',1,40]}
function filterTopic(){
 Array.from($('topics').children).forEach(el=>style(el,Number(el.dataset.topic)===topic,'active'));
}
function openGroups(){
 if(playing)stop();
 const fav=tab==='favs';
 activePick=String(fav?favFilter:scope);
 $('pickerTitle').textContent=fav?'筛选收藏':'选择练习组';
 if(fav)$('pickerStats').textContent=favEntries().length+' 句收藏';
 $('pickerTools').hidden=fav;
 $('groupPanel').classList.toggle('fav-picker',fav);
 groupOptions=pickMenu();topic=0;
 $('groupQuery').value='';
 $('topics').innerHTML=['全部',...course.sections.map(s=>s[0])].map((s,k)=>'<button data-topic="'+k+'">'+esc(s)+'</button>').join('');
 filterTopic();renderChoices();
 openPanel('groupPanel');$('topics').scrollLeft=0;
 const pane=$('choices');pane.scrollTop=0;
 if(!fav&&scope>3){
   const row=pane.querySelector('[aria-pressed="true"]');
   if(row)pane.scrollTop=Math.max(0,row.offsetTop-80);
 }
}
function renderChoices(){
 const fav=tab==='favs',q=norm($('groupQuery').value),numeric=/^\d+$/.test(q);
 const opts=topic?course.sections[topic-1]:null;
 let html='',last='',results=0;
 for(const option of groupOptions){
   const k=option.key,selected=String(k)===activePick;
   let total=fav?option.count:k?25:course.rows.length,sample='',target='',header='',done=0;
   if(!fav&&!k&&(q||topic))continue;
   if(!fav&&k){
    if(opts&&(k<opts[1]||k>opts[2]))continue;
    const start=(k-1)*25;
    let sampleIdx=start;
    if(q){
     if(numeric){
       if(q.length<3){if(+q!==k)continue}
       else {if(+q<=start||+q>start+25)continue;sampleIdx=Number(q)-1;target='b'+Number(q)}
     }else if(!norm(option.name+' '+readTopic(k)[0]).includes(q)){
       let found=-1;
       for(let i=start;i<start+25;i++){
        const row=course.rows[i];
        if(norm(row.slice(0,3).join(' ')).includes(q)){found=i;break}
       }
       if(found<0)continue;
       sampleIdx=found;target='b'+(found+1);
     }
    }
    sample=marked(entries.get('b'+(sampleIdx+1)));done=groupProgress(k);
    const category=readTopic(k)[0];
    if(last!==category){header='<div class="choice-caption">'+esc(category)+'</div>';last=category}
   }else if(!fav){sample='按编号连续练习';done=groupProgress(0)}
   if(fav)sample=({all:'所有已加星的句子',todo:'复习还不熟练的内容',done:'回顾学过的句子',book:'来自 1000 句课程',user:'来自自己导入的原文'})[k];
   results++;
   const badge=fav?icon(({all:'star',todo:'repeat',done:'check',book:'book',user:'headset'})[k]):k?pad(k,2):icon('grid');
   const progress=fav?total+' 句':done+' / '+total;
   const path=selected?icon('tick'):done===total&&!fav?icon('check'):'';
   html+=header+'<button class="choice-entry'+(selected?' selected':'')+'" data-folder="'+k+'" data-target="'+target+'" aria-pressed="'+selected+'"><span class="choice-badge">'+badge+'</span><span class="choice-main"><b>'+esc(option.name)+'</b><small'+(fav||!k?'':' lang="en"')+'>'+sample+'</small></span><span class="choice-tail"><i>'+path+'</i><span>'+progress+'</span></span></button>';
 }
 $('choices').innerHTML=html||'<div class="picker-empty">'+icon('search')+'<b>没有匹配的练习组</b><p>试试输入组名、组号或句子编号。</p><button class="outline" id="resetGroups">查看全部</button></div>';
 $('choices').scrollTop=0;
 if(!fav)$('pickerStats').textContent=q||topic?'找到 '+results+' 组练习':course.groups.length+' 组 · 已掌握 '+groupProgress(0)+' / '+course.rows.length+' 句';
}
$('smallGroups').onclick=openGroups;$('allGroups').onclick=openGroups;
$('groupQuery').oninput=renderChoices;
$('groupQuery').onkeydown=e=>{
 if(e.key!=='Enter'||e.isComposing||e.keyCode===229)return;
 e.preventDefault();
 const results=$('choices').querySelectorAll('[data-folder]');
 if(results.length===1)results[0].click();else $('groupQuery').blur()
};
$('topics').onclick=e=>{
 const b=e.target.closest('[data-topic]');if(!b)return;
 topic=Number(b.dataset.topic);filterTopic();
 if($('topics').scrollWidth>$('topics').clientWidth)b.scrollIntoView({block:'nearest',inline:'center'});
 renderChoices()
};
$('choices').onclick=e=>{
 if(e.target.closest('#resetGroups')){openGroups();return}
 const b=e.target.closest('[data-folder]');if(!b)return;
 const k=b.dataset.folder,to=b.dataset.target;
 $('groupPanel').close();
 if(k!==activePick||query||to)changeGroup(k);
 if(to&&queue.includes(to))select(to,false)
};
function practiceState(){
 const m=$('mode'),v=$('view'),active=m.value!=='one'||v.value!=='both';
 $('practiceOptions').classList.toggle('changed',active);
 const currentSetting=[m.value!=='one'?m.selectedOptions[0].text:'',v.value!=='both'?v.selectedOptions[0].text:''].filter(Boolean).join(' · ');
 $('practiceOptions').title=currentSetting||'播放和显示方式';
 $('practiceOptions').setAttribute('aria-label','练习选项'+(active?'，'+currentSetting:''));
 $('optionState').hidden=!active;$('optionState').textContent=currentSetting;
}
function optionButtons(){
 for(const key of ['mode','view']){
  const field=$(key),options=$(key+'Options');
  options.innerHTML=Array.from(field.options).map(o=>'<button data-choice="'+o.value+'" aria-pressed="'+(field.value===o.value)+'"'+(o.disabled?' disabled':'')+'>'+esc(o.text)+'</button>').join('');
  options.onclick=e=>{
   const pick=e.target.closest('[data-choice]');if(!pick||pick.disabled)return;
   field.value=pick.dataset.choice;field.dispatchEvent(new Event('change'));
   refreshOptions()
  }
 }
 refreshOptions()
}
function refreshOptions(){
 const text={one:'每次播放当前一句。',loop:'反复播放当前句，点暂停结束。',list:'听完一句，自动播放下一句。',shadow:'先听快读和慢读，留出时间跟读，再听一次快读。',shuffle:'从当前列表随机选择下一句。'};
 $('modeNote').textContent=text[$('mode').value];
 for(const key of ['mode','view']){
  $(key+'Options').querySelectorAll('button').forEach(b=>style(b,b.dataset.choice===$(key).value,'chosen'))
 }
 $('downloadLine').querySelector('span').textContent='下载本句音频 · '+voiceName[voice];
 practiceState()
}
$('chooseSentence').onclick=openSentences;
$('sentencePanel').addEventListener('close',restoreList);
$('resetFilter').onclick=()=>query?$('clear').click():changeGroup('all');
$('practiceOptions').onclick=()=>{if(playing)stop();optionButtons();openPanel('optionsPanel')};
$('find').onkeydown=e=>{
 if(e.key==='Escape'&&$('sentencePanel').open&&!e.isComposing){e.preventDefault();e.stopPropagation();$('sentencePanel').close();return}
 if(e.key==='Enter'&&!e.isComposing&&e.keyCode!==229&&queue.length){e.preventDefault();$('find').blur();useSentence(queue[0])}
};
// Appearance is a learning preference. The display mode follows the current device.
const themeQuery=window.matchMedia('(prefers-color-scheme: dark)');
let waveBefore='',waveAfter='';
function applyAppearance(){
 const systemDark=window.FlowHost&&window.FlowHost.systemDark?window.FlowHost.systemDark():themeQuery.matches;
 const dark=settings.theme==='dark'||settings.theme==='auto'&&systemDark;
 document.documentElement.dataset.theme=dark?'dark':'light';
 document.querySelector('meta[name="theme-color"]').content=dark?'#191919':'#ffffff';
 const target=dark?'浅色':'深色';
 $('changeSkin').innerHTML=icon(dark?'sun':'moon');
 $('changeSkin').title='切换为'+target;
 $('changeSkin').setAttribute('aria-label','切换为'+target);
 const css=getComputedStyle(document.documentElement);
 waveBefore=css.getPropertyValue('--wave').trim();
 waveAfter=css.getPropertyValue('--fg').trim();
 document.documentElement.dataset.typeSize=settings.size;layoutSentence();
 if(window.FlowHost&&window.FlowHost.appearance)window.FlowHost.appearance(dark);
 if(window.chrome&&window.chrome.webview)window.chrome.webview.postMessage(dark?'theme-dark':'theme-light');
 paint()
}
window.systemAppearanceChanged=applyAppearance;
if(themeQuery.addEventListener)themeQuery.addEventListener('change',applyAppearance);
else themeQuery.addListener(applyAppearance);
$('changeSkin').onclick=()=>{
 const next=document.documentElement.dataset.theme==='dark'?'light':'dark';
 document.querySelector('[data-pref="theme"] [data-value="'+next+'"]').click()
};

// One set of navigation controls moves between the fixed rail and the compact drawer.
let hideRail=false,hideList=false,treeSignature='',treeGroup=null;
const desktopRail=()=>innerWidth>=1150;
const compact=()=>innerWidth<=900;
function closeDrawer(){
 if($('navPanel').open)$('navPanel').close()
}
function alignWorkspace(){
 const wide=desktopRail(),phone=innerWidth<=760&&!(innerWidth>innerHeight&&innerHeight<=525);
 const railHost=wide?$('sideSlot'):$('navPanel');
 if(wide)closeDrawer();
 if($('rail').parentNode!==railHost)railHost.appendChild($('rail'));
 const navHost=phone?$('mobileDock'):$('navSlot');
 if($('tabs').parentNode!==navHost)navHost.appendChild($('tabs'));
 document.body.classList.toggle('rail-hidden',hideRail&&wide);
 document.body.classList.toggle('list-hidden',hideList&&!compact());
 if($('openRail').dataset.wide!==String(wide)){
  $('openRail').dataset.wide=String(wide);
  $('openRail').innerHTML=icon(wide?'sidebar':'menu')
 }
 const open=!hideList||compact();
 $('listSwitch').title=open?'收起短句列表':'展开短句列表';
 $('listSwitch').setAttribute('aria-label',$('listSwitch').title);
 $('listSwitch').setAttribute('aria-expanded',open);
 $('listSwitch').querySelector('span').textContent=open?'收起列表':'短句列表';
 $('chooseSentence').setAttribute('aria-haspopup',compact()?'dialog':'false');
 $('chooseSentence').setAttribute('aria-controls',compact()?'sentencePanel':'listDock');
 requestAnimationFrame(()=>{layoutSentence();paint();scrollToRow()})
}
function revealTree(){
 const row=$('courseTree').querySelector('[aria-current="true"]');
 if(!row)return;
 row.closest('details').open=true;
 const host=$('treeScroll'),r=row.getBoundingClientRect(),b=host.getBoundingClientRect();
 if(r.bottom>b.bottom-8||r.top<b.top)host.scrollTop+=r.top-b.top-54
}
function trail(){
 const label={learn:'单句练习',favs:'我的收藏',create:'导入朗读',works:'我的作品',reader:'我的作品'};
 $('pageName').textContent=label[tab]||'听读';
 const training=tab==='learn'||tab==='favs';
 document.body.dataset.page=tab;
 $('listSwitch').hidden=!training||(tab==='favs'&&!favEntries().length);
 const topic=tab==='learn'?(query?'搜索结果':scope?readTopic(scope)[0]:'全部短句'):tab==='favs'?favEntries().length+' 句':tab==='reader'?'逐句跟读':'';
 $('trail').textContent=topic
}
function refreshRail(force=false){
 if(!course)return;
 trail();
 const done=groupProgress(0),currentGroup=tab==='learn'&&!query?scope:0;
 $('progressText').textContent=done+' / '+course.rows.length;
 $('progressBar').style.width=(100*done/course.rows.length)+'%';
 const sig=[done,currentGroup,records.map(r=>r.id+':'+!!val('hide:'+r.id)).join(',')].join('|');
 if(!force&&treeSignature===sig)return;
 const expanded=new Set($$('#courseTree details[open]').map(el=>+el.dataset.section));
 const changed=treeGroup!==currentGroup;
 treeSignature=sig;treeGroup=currentGroup;
 const pos=$('treeScroll').scrollTop;
 const symbols=['wave','house','globeLine','book','briefcase','chat','layers'];
 $('courseTree').innerHTML=course.sections.map(([title,first,last],i)=>{
   const here=currentGroup>=first&&currentGroup<=last;
   let children='',total=0;
   for(let g=first;g<=last;g++){
     const n=groupProgress(g),name=course.groups[g-1][0];total+=n;
     children+='<button data-group="'+g+'" aria-current="'+(currentGroup===g)+'" title="'+esc(name)+' · 已掌握 '+n+' / 25"><small>'+pad(g,2)+'</small><span>'+esc(name)+'</span>'+(n===25?icon('tick'):'')+'</button>'
   }
   return '<details data-section="'+i+'" '+(expanded.has(i)||here&&changed?'open':'')+'><summary>'+icon('right')+icon(symbols[i]||'book')+'<span>'+esc(title)+'</span><small>'+(total===(last-first+1)*25?icon('tick'):last-first+1)+'</small></summary>'+children+'</details>'
 }).join('');
 const recent=records.filter(r=>!val('hide:'+r.id)).slice(0,4);
 $('recent').innerHTML=recent.length?'<h2>最近作品</h2>'+recent.map(r=>'<button data-recent="'+esc(r.id)+'">'+icon('file')+'<span>'+esc(r.title)+'</span></button>').join(''):'';
 $('treeScroll').scrollTop=pos;
 if(changed&&currentGroup)requestAnimationFrame(revealTree)
}
$('closeRail').onclick=()=>{
 if(!desktopRail()){closeDrawer();return}
 hideRail=true;alignWorkspace();$('openRail').focus()
};
$('openRail').onclick=()=>{
 if(!desktopRail()){openPanel('navPanel');revealTree();return}
 hideRail=false;alignWorkspace();revealTree();$('closeRail').focus()
};
$('listSwitch').onclick=()=>{hideList=!hideList;alignWorkspace()};
$('railHelp').onclick=()=>{closeDrawer();$('help').click()};
$('browseGroups').onclick=()=>{
 closeDrawer();
 if(tab!=='learn')switchPage('learn');
 openGroups()
};
function goGroup(g){
 closeDrawer();
 if(tab!=='learn')switchPage('learn');
 if(scope!==g||query)changeGroup(g);
 else revealTree()
}
$('courseTree').onclick=e=>{
 const row=e.target.closest('[data-group]');
 if(row)goGroup(+row.dataset.group)
};
$('recent').onclick=e=>{
 const b=e.target.closest('[data-recent]');
 if(b){closeDrawer();openItem(b.dataset.recent)}
};
document.querySelector('[data-home]').onclick=()=>{closeDrawer();switchPage('learn')};

// Search is entirely local. Show a short list here, leave full text browsing to the library.
let quickRows=[],quickIndex=0;
function searchContents(){
 if(!course)return;
 closeDrawer();
 $('quickInput').value='';quickIndex=0;
 renderQuick();openPanel('searchPanel');$('quickInput').focus()
}
function renderQuick(){
 const raw=$('quickInput').value.trim(),q=norm(raw),numbers=/^\d+$/.test(q);
 const matches=s=>{const value=norm(s);return q&&q.split(' ').every(t=>value.includes(t))};
 quickIndex=0;quickRows=[];
 let content='';
 function group(label,rows){
  if(!rows.length)return;
  content+='<h3>'+label+'</h3>';
  for(const row of rows){
   const id=quickRows.push(row)-1;
   content+='<button data-result="'+id+'" class="quickItem">'+icon(row.icon)+'<span><b>'+esc(row.name)+'</b><small>'+esc(row.detail)+'</small></span>'+icon('returnKey')+'</button>'
  }
 }
 const groups=course.groups.map(([name],k)=>({icon:'layers',name,detail:'第 '+pad(k+1,2)+' 组 · '+readTopic(k+1)[0],group:k+1}));
 if(!raw){
   const last=entries.get(val('resume','b1'))||entries.get('b1');
   group('继续练习',[{icon:'clock',name:last.en,detail:pad(last.n)+' · '+last.cn,id:last.id}]);
   group('快速打开',[{icon:'star',name:'我的收藏',detail:favEntries().length+' 句',tab:'favs'},{icon:'compose',name:'导入朗读',detail:'粘贴英文或选择文件',tab:'create'},{icon:'shelf',name:'我的作品',detail:'已保存的原文和音视频',tab:'works'}])
 }else if(q){
   group('练习组',groups.filter(g=>numbers?q.length<3&&g.group===+q:matches(g.name+g.detail)).slice(0,4));
   const found=[...entries.values()].filter(e=>!e.work&&(numbers?e.n===+q:matches(e.search)));
   function rank(e){return norm(e.en)===q?0:norm(e.key)===q?1:norm(e.en).startsWith(q)?2:norm(e.en).includes(q)||norm(e.cn).includes(q)?3:4}
   if(!numbers)found.sort((a,b)=>rank(a)-rank(b));
   group('课程短句',found.filter(e=>!e.work).slice(0,10).map(e=>({icon:isfav(e.id)?'star':'wave',name:e.en,detail:pad(e.n)+' · '+e.cn,id:e.id})));
   const works=[];
   for(const record of records){
     if(val('hide:'+record.id))continue;
     const ix=(record.lines||[]).findIndex(matches);
     if(ix>=0||matches(record.title))works.push({icon:'file',name:record.title,detail:ix>=0?record.lines[ix]:'我的作品',work:record.id,ix})
   }
   group('我的作品',works.slice(0,5))
 }
 $('quickResults').innerHTML=content||'<div class="picker-empty">'+icon('search')+'<b>没有匹配的内容</b><p>试试英文、中文或例句编号。</p></div>';
 $('quickResults').scrollTop=0;activeResult(0)
}
function activeResult(n){
 if(!quickRows.length)return;
 quickIndex=(n+quickRows.length)%quickRows.length;
 $$('#quickResults [data-result]').forEach(el=>el.classList.toggle('active',+el.dataset.result===quickIndex));
 const el=$('quickResults').querySelector('.active');
 if(el)el.scrollIntoView({block:'nearest'})
}
function followQuick(n){
 const row=quickRows[n];if(!row)return;
 $('searchPanel').close();
 if(row.id){
  const e=entries.get(row.id);if(!e)return;
  goGroup(e.group);select(e.id,true)
 }else if(row.group)goGroup(row.group);
 else if(row.work)openItem(row.work,row.ix);
 else if(row.tab)switchPage(row.tab)
}
$('quickResults').onclick=e=>{const b=e.target.closest('[data-result]');if(b)followQuick(+b.dataset.result)};
$('quickInput').oninput=renderQuick;
$('quickInput').onkeydown=e=>{
 if(e.isComposing||e.keyCode===229)return;
 if(e.key==='Escape'){e.preventDefault();e.stopPropagation();$('searchPanel').close();return}
 if(e.key==='Enter'){e.preventDefault();followQuick(quickIndex)}
 if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();activeResult(quickIndex+(e.key==='ArrowDown'?1:-1))}
};
$('searchAll').onclick=$('topSearch').onclick=searchContents;
document.addEventListener('keydown',e=>{
 if(e.isComposing||!(e.ctrlKey||e.metaKey)||e.altKey)return;
 if(e.code==='KeyK'&&(!dialogVisible()||$('navPanel').open||$('searchPanel').open)){
   e.preventDefault();
   if($('searchPanel').open)$('searchPanel').close();else searchContents()
 }
});
window.addEventListener('resize',alignWorkspace);
alignWorkspace();

window.addEventListener('resize',placeLibrary);
placeLibrary();

// A deliberate horizontal swipe across the words switches sentences. The wave keeps its own seek gesture.
let swipeStart=null;
$('phrase').addEventListener('touchstart',e=>{
 swipeStart=e.touches.length===1&&!e.target.closest('button')?{x:e.touches[0].clientX,y:e.touches[0].clientY}:null
},{passive:true});
$('phrase').addEventListener('touchcancel',()=>{swipeStart=null},{passive:true});
$('phrase').addEventListener('touchend',e=>{
 if(!swipeStart||e.touches.length){swipeStart=null;return}
 const dx=e.changedTouches[0].clientX-swipeStart.x,dy=e.changedTouches[0].clientY-swipeStart.y;
 swipeStart=null;
 if(Math.abs(dx)>58&&Math.abs(dx)>Math.abs(dy)*1.8)$(dx<0?'next':'prev').click()
},{passive:true});


function applyBoot(d){
 platform=d.platform;state=d.state||{};records=d.history||[];lastCustom=null;loadIndex();loadPreferences();
 $('folder').hidden=platform==='android';
 $('fileHint').textContent='支持 TXT、Markdown、DOCX、LRC、SRT'+(platform==='windows'?' 和文字版 PDF，可拖入文件。':'。')+' 每篇最多 30000 字符。';
 if(platform==='android'){$('file').accept='*/*';$('genInfo').textContent='在手机上离线生成，长文耗时较长。生成期间请保持应用在前台。'}
 setEditor((d.draft||{}).text||'',(d.draft||{}).title||'',false);
 if((d.draft||{}).text)$('autosave').textContent='已恢复上次草稿';
 scheduleJobs()
}
window.flowBack=()=>{
 for(const id of ['modal','optionsPanel','sentencePanel','groupPanel','settingsPanel','searchPanel','navPanel'])if($(id).open){$(id).close();return true}
 if(tab==='reader'){switchPage('works');return true}
 if(tab!=='learn'){switchPage('learn');return true}
 if(query){$('clear').click();return true}
 return false;
};
window.addEventListener('pagehide',()=>{if(dirty)flushDraft();savePosition()});
document.addEventListener('visibilitychange',()=>{if(document.hidden){if(dirty)flushDraft();savePosition()}});
async function boot(){
 const [c,b]=await Promise.all([fetch('course.json').then(r=>r.json()),api('boot')]);course=c;applyBoot(b);$('loading').hidden=true;$('main').hidden=false;switchPage('learn');
 setInterval(()=>{if(!document.hidden)api('ping').catch(()=>{})},50000)
}
boot().catch(e=>{$('loading').textContent='打开失败，请重启软件。'+e.message;console.error(e)});


let pairTimer,asking=false,isPair=false,pairSig='';
function pairIntro(hosts){
 const mobile=platform==='android';
 const copy='<p>把手机和电脑连到同一路由器。两端都要打开听读。默认同步收藏、掌握状态、练习偏好、练习位置和所有已完成的作品，包含原文、音频与视频。草稿仅留在本机。</p>';
 const pc=hosts.length?'<label for="addr">电脑在当前网络的地址</label><p><select id="addr">'+hosts.map(ip=>'<option>'+esc(ip)+'</option>').join('')+'</select></p><button id="connect" class="primary">开启本次同步</button>':'<p>还没有检测到可用的局域网地址。连上家庭网络后重新打开本页。</p>';
 const phone='<p>先在电脑的“设置 → 同步学习数据”中开启本次同步，再把显示的地址填在下面。</p><input id="pairHost" type="text" inputmode="text" placeholder="例如 192.168.1.8:47601" autocomplete="off" maxlength="25"><p><button id="connect" class="primary">连接电脑</button></p>';
 popup('同一 Wi-Fi 同步',copy+(mobile?phone:pc)+'<p><small>仅在自己信任的网络和设备上开启。遇到同一条记录的修改，会按较新的操作合并，请保持两端系统时间准确。连接结束后自动关闭，离线期间的改动下次再同步。</small></p>');
 if($('pairHost'))$('pairHost').value=hosts[0]||'';
 if($('connect'))$('connect').onclick=async()=>{
  const host=mobile?$('pairHost').value.trim():$('addr').value;
  $('connect').disabled=true;
  try{const res=await api('pairStart',{host});pairSig='';isPair=true;pairFrame(res)}catch(e){if($('connect'))$('connect').disabled=false;popup('连接未完成','<p>'+esc(e.message)+'</p><button id="again" class="primary">重新尝试</button>');$('again').onclick=()=>$('sync').click()}
 }
}
function pairFrame(d){
 if(!isPair||!$('modal').open)return;
 clearTimeout(pairTimer);
 const pc=platform==='windows',s=d.status,signature=s+'|'+(d.message||'')+'|'+d.pin;
 if(signature!==pairSig){
   pairSig=signature;
   let t='';
   if(s==='waiting')t='<p>在安卓手机上打开“同步”，输入以下地址。</p><div class="code addr">'+esc(d.host)+'</div><p>等待手机连接，4 分钟内有效。请保持此窗口打开。</p>';
   else if(s==='pending')t='<p>两台设备显示的六位数字必须一致。'+(pc?'核对无误后再允许同步。':'请在电脑上确认相同的配对码。')+'</p><div class="code">'+esc(d.pin)+'</div>'+(pc?'<p><small>本次请求来自 '+esc(d.peer)+'</small></p><button id="allowPair" class="primary">数字一致，允许同步</button>':'');
   else if(s==='done'||s==='error'||s==='off')t='<p>'+esc(d.message||'本次连接已关闭。')+'</p><button id="closePair" class="primary">完成</button>';
   else t='<p>'+esc(d.message||'正在合并两端数据，请保持手机与电脑在线。')+'</p>';
   if(!['done','error','off'].includes(s))t+='<p><button id="stopPair" class="outline">取消连接</button></p>';
   popup(s==='done'?'本次同步':s==='error'?'同步未完成':'设备同步',t);
   if($('allowPair'))$('allowPair').onclick=async()=>{clearTimeout(pairTimer);$('allowPair').disabled=true;pairFrame(await api('pairOK',{pin:d.pin}))};
   if($('stopPair'))$('stopPair').onclick=()=>$('modal').close();
   if($('closePair'))$('closePair').onclick=()=>$('modal').close()
 }
 if(['done','error','off'].includes(s)){
   isPair=false;api('boot').then(r=>{applyBoot(r);switchPage(tab==='reader'?'works':tab)});return
 }
 pairTimer=setTimeout(async()=>{try{pairFrame(await api('pairStatus'))}catch(e){pairFrame({status:'error',message:e.message})}},850)
}
$('sync').onclick=async()=>{
 stop();if(tab==='reader')currentPlayer().pause();
 await flushDraft();await writes;
 const r=await api('pairHosts');isPair=false;pairIntro(r.hosts||[])
};
$('modal').addEventListener('close',()=>{clearTimeout(pairTimer);if(isPair){isPair=false;api('pairStop').catch(()=>{})}});


// Only explicit update actions contact the configured release services.
let updateTimer=0, updateOpen=false, updateTicket=0, updateLast='', routePage=false, lastState=null;
let slowSince=0, routeError='', routeInput='';
const activeUpdates=['checking','downloading','preparing','cancelling','restoring','saving'];
const mb=n=>!n?'0 KB':n<1048576?Math.ceil(n/1024)+' KB':(n/1048576).toFixed(1)+' MB';
const rate=n=>n>0?mb(n)+'/s':'测量中';
const routeName=k=>k==='github'?'GitHub 官方源':!k||k==='auto'?'自动选择':k;
const updateBtn=(op,name,css='primary')=>'<button class="'+css+'" data-update="'+op+'">'+name+'</button>';
function routeMenu(d){
 const busy=d.testing||d.status==='checking', downloading=d.status==='downloading';
 const edit=!busy&&!activeUpdates.includes(d.status)&&d.status!=='installing';
 const ids=d.sources||[],good=ids.filter(s=>s.speed>0).sort((a,b)=>b.speed-a.speed);
 const list=[{id:'auto'},...ids].map(s=>{
  const auto=s.id==='auto',on=s.id===d.source,live=downloading&&s.id===d.using;
  let note=auto?'按实测结果选择，失败时换线':s.id==='github'?'项目发行页':s.custom?'自定义镜像':'公共镜像';
  const label=busy?'测速中':s.status==='invalid'?'续传异常':s.status==='offline'?'暂不可用':s.speed?rate(s.speed):'未测速';
  const tag=live?'下载中':busy?'':s===good[0]?'较快':'';
  if(s.speed&&!busy&&!auto)note+=' · 支持续传';
  return '<div class="route-item'+(on?' route-selected':'')+'"><button data-source="'+esc(s.id)+'" aria-pressed="'+on+'"><i>'+icon(on?'check':auto?'spark':'globe')+'</i><span class="route-label"><b>'+esc(routeName(s.id))+'</b><small>'+note+'</small></span><span class="route-value">'+(tag?'<b>'+tag+'</b>':'')+(auto?'':'<small>'+label+'</small>')+'</span></button>'+(s.custom&&edit?'<button class="route-remove" data-remove-source="'+esc(s.id)+'" aria-label="移除 '+esc(s.id)+'">'+icon('x')+'</button>':'')+'</div>';
 }).join('');
 const instructions=downloading?'点选线路即可换源。进度按已写入的字节保留。':'点选默认线路。设置仅保存在这台设备。';
 let form='';
 if(edit&&ids.filter(s=>s.custom).length<4){
  form='<details class="custom-route"'+(routeInput||routeError?' open':'')+'><summary>添加自定义镜像</summary><p>仅支持 HTTPS 前缀镜像。请确认信任该服务，不要输入账号或密钥。</p><div><input id="newMirror" maxlength="253" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="例如 mirror.example.com" aria-label="镜像域名" value="'+esc(routeInput)+'">'+updateBtn('addSource','添加','outline')+'</div></details>';
 }
 const status=busy?(d.status==='checking'&&!d.probing?'正在验证版本清单…':'正在测速…'):d.status==='failed'?d.message:instructions;
 return '<p class="route-intro">'+esc(status)+'</p>'+(downloading?progressBlock():'')+
  '<div class="route-list">'+list+'</div>'+form+(routeError?'<p class="route-error" role="alert">'+esc(routeError)+'</p>':'')+
  '<p class="route-tips">测速每条线路取最多 64 KB 的样本，含连接耗时。第三方镜像只接收公开文件请求。</p>'+
  '<div class="row update-actions">'+(busy||['preparing','installing','cancelling','restoring','saving'].includes(d.status)?'':updateBtn('test',good.length?'重新测速':'测速','outline'))+updateBtn('back',downloading?'返回下载':'返回更新')+'</div>'
}
function progressBlock(){
 return '<div class="up-progress"><div class="row between"><b id="upBytes"></b><b id="upPercent"></b></div><div class="meter"><div id="upBar"></div></div><div class="row between"><span id="upSpeed"></span><span id="upEta"></span></div><div id="upSlow" hidden></div></div>'
}
function updateProgress(d){
 if(!$('upBar'))return;
 const n=d.received||0,total=d.size||0,finalizing=n>=total,percent=finalizing?100:Math.min(99,Math.floor(100*n/Math.max(1,total)));
 $('upBar').style.width=percent+'%';$('upBytes').textContent=mb(n)+' / '+mb(total);$('upPercent').textContent=percent+'%';
 const seconds=d.speed>0?Math.max(1,Math.ceil((total-n)/d.speed)):0;
 $('upSpeed').textContent=finalizing?'正在校验…':d.switching?'切换线路中…':d.connecting?'正在连接…':rate(d.speed);
 $('upEta').textContent=seconds&&!finalizing&&!d.switching&&!d.connecting?'约剩 '+(seconds<60?seconds+' 秒':Math.ceil(seconds/60)+' 分钟'):'';
 if(d.speed>0&&d.speed<102400&&!finalizing&&!d.connecting&&!d.switching){if(!slowSince)slowSince=Date.now()}else slowSince=0;
 $('upSlow').hidden=!slowSince||Date.now()-slowSince<20000;
 $('upSlow').textContent='当前线路较慢，可切换下载源继续下载。';
}
function showUpdate(d){
 lastState=d;
 const v=d.status,phone=platform==='android',downloading=v==='downloading',busy=v==='checking';
 if(!downloading)slowSince=0;
 const finish=downloading&&d.received>=d.size;
 const signature=JSON.stringify([v,d.message,d.current,d.latest,d.small,d.retry,finish,routePage,d.source,d.using,d.connecting,d.probing,d.testing,d.switching,d.sources,routeError]);
 if(signature===updateLast){updateProgress(d);return}
 const oldScroll=$('modal').scrollTop;
 if(routePage){
   popup('下载源',routeMenu(d));updateProgress(d);
   if(updateLast)$('modal').scrollTop=oldScroll;
   updateLast=signature;return
 }
 const btn=updateBtn;
 const label={idle:'检查新版本',checking:d.probing?'正在测速…':'正在检查更新…',current:'已是最新正式版',available:'有新版本可用',
    downloading:finish?'正在校验更新包':d.switching?'切换下载源…':'正在下载更新',ready:phone?'下载完成，尚未安装':'下载和校验已完成',preparing:'正在准备安装…',
    restoring:'正在核对已下载的安装包…',saving:'正在保存 APK…',saved:'已保存，尚未安装',
    incomplete:'安装未完成',installed:'更新成功',
    permission:'允许安装更新',installing:phone?'请在系统窗口确认安装':'正在重启听读…',
    cancelling:'正在暂停…',failed:'暂时无法更新'}[v]||'检查新版本';
 const ver=esc(d.current||''),target=esc(d.latest||'');
 let info='',actions='',details='';
 if(v==='idle'){
   info='点击检查更新，获取签名版本清单并测试所选线路。';
   actions=btn('check','开始检查')
 }
 if(v==='current'){
   info='你已安装听读 '+ver+'。有新的正式版时，可以在这里下载。';
   actions=btn('check','重新检查','outline')+btn('close','完成');
 }
 if(busy)info=d.probing?'使用少量样本验证续传位置和线路速度。':'只请求公开的更新文件，不上传个人练习资料。';
 if(v==='available'){
   info=d.message||'';
   if(d.received)info+=(info?' ':'')+'已保存 '+mb(d.received)+'。';
   details='<ul class="update-notes">'+(d.notes||[]).map(s=>'<li>'+esc(s)+'</li>').join('')+'</ul>';
   const kind=phone?'安卓安装包':d.small?'轻量更新包':'Windows 完整包';
   actions=btn('close','稍后再说','outline')+btn('download',d.received?'继续下载 · '+mb(d.size-d.received):'下载'+kind+' · '+mb(d.size));
 }
 if(downloading){
   info=finish?'正在核对文件大小和 SHA-256 校验值…':d.message||'可切换下载源，完成后由你确认安装。';
   details=progressBlock()
 }
 if(v==='cancelling')info='正在保存下载进度，请稍候。';
 const canInstall=phone&&['ready','permission','incomplete','saved'].includes(v);
 if(canInstall){
   info=d.message||(v==='permission'?'请在系统设置中允许听读安装应用，再返回这里。':'安装包已通过校验。请在系统窗口中确认更新，无需卸载听读。');
   const caption=v==='permission'?'打开系统设置':(v==='incomplete'?'重试更新至 ':'安装 ')+target;
   if(v!=='saved')details='<p class="apk-help">若系统提示“已安装相同版本”，请取消，保存 APK 后用文件管理打开 '+esc(d.filename||'新版安装包')+'。</p>';
   actions=btn('install',caption)+btn('export','保存 APK','outline')+btn('check','重新检查','outline');
 }
 if(phone&&v==='installing')info='安装完成后再打开听读，在设置中查看实际版本。';
 if(phone&&v==='saving')info='请选择保存位置，等待写入完成。';
 if(phone&&v==='restoring')info='正在验证上次下载的安装包，无需联网。';
 if(phone&&v==='installed'){info=d.message;actions=btn('close','完成')}
 if(!phone&&v==='ready'){
   info=d.message||'将自动退出、安装并重新打开听读。保留“我的练习”、朗读组件和上一版备份。';
   actions=btn('close','稍后安装','outline')+btn('install','安装并重启');
 }
 if(v==='preparing'||(v==='installing'&&!phone))info=phone?'正在验证安装包的签名和版本。':'请等待新版打开。使用浏览器模式时，请在更新后关闭旧标签页。';
 if(v==='failed'){
   info=(d.message||'网络连接失败，请重试。')+(d.retry==='download'&&d.received?' 已保存 '+mb(d.received)+'。':'');
   actions=btn('close','关闭','outline')+btn(d.retry||'check',d.retry==='download'?'继续下载':d.retry==='install'?'重试安装':'重新检查');
 }
 if(busy||downloading&&!finish)actions=btn('cancel',busy?'取消检查':'暂停下载','outline');
 const head='<div class="release-top"><img src="logo.svg" alt=""><div><b>听读 · '+(phone?'Android':'Windows')+'</b><small>当前版本 '+ver+(target&&target!==ver&&v!=='current'?'　→　'+target:'')+'</small></div></div>';
 const name=downloading?d.connecting||d.using||d.source:d.source;
 const auto=d.source==='auto'&&name!=='auto'?'自动 · ':'';
 const route=(!finish&&['idle','current','available','failed','downloading','checking'].includes(v))?
  '<button id="chooseSource" data-update="routes" class="route-summary">'+icon('globe')+'<span>'+auto+esc(routeName(name))+'</span><b>'+(downloading?'切换下载源':'选择下载源')+'</b>'+icon('right')+'</button>':'';
 popup('软件更新',head+'<h3 class="release-title" role="status">'+label+'</h3>'+(info?'<p class="update-desc">'+esc(info)+'</p>':'')+details+route+'<div class="row update-actions'+(canInstall?' apk-actions':'')+'">'+actions+'</div><small class="release-credit">GitHub Releases　/　jiaziyi6666-dot · TingDu</small>');
 updateLast=signature;updateProgress(d)
}
async function releaseAction(action,source){
 const ticket=++updateTicket;
 clearTimeout(updateTimer);
 try{
  if(action==='install'){
   if(records.some(inProgress))throw Error('请在朗读或视频生成结束后安装。');
   stop();if(tab==='reader'){currentPlayer().pause();savePosition()}
   await flushDraft();await writes;
   if(dirty)throw Error('草稿尚未保存，暂时不能安装。');
  }
  const d=await api('update',{action,source});
  if(ticket!==updateTicket||!updateOpen)return;
  if(action==='open'&&['current','idle','failed','installed'].includes(d.status)&&d.retry!=='download'&&!d.testing)return releaseAction('check');
  if(action==='source'&&d.status==='downloading')routePage=false;
  routeError='';routeInput='';showUpdate(d);
  if(d.testing||activeUpdates.includes(d.status)||platform==='android'&&['installing','permission'].includes(d.status))
    updateTimer=setTimeout(()=>releaseAction('status'),d.status==='downloading'?400:700)
 }catch(e){
    if(ticket!==updateTicket||!updateOpen)return;
    if(routePage&&lastState){routeError=e.message;updateLast='';showUpdate(lastState);return}
    popup('软件更新','<p>'+esc(e.message||'无法取得更新状态。')+'</p><button class="outline" data-update="status">返回</button>');updateLast='';
 }
}
function openUpdater(routes){
 updateOpen=true;routePage=routes;updateLast='';routeError='';routeInput='';lastState=null;
 popup(routes?'下载源':'软件更新','<p>正在读取当前版本…</p>');releaseAction(routes?'status':'open')
}
$('upgrade').onclick=()=>openUpdater(false);
$('routeSettings').onclick=()=>openUpdater(true);
$('modalBody').addEventListener('click',e=>{
 const el=e.target.closest('[data-update],[data-source],[data-remove-source]');
 if(!el||!updateOpen)return;
 let op=el.dataset.update,src;
 if(el.dataset.source){op='source';src=el.dataset.source}
 if(el.dataset.removeSource){op='removeSource';src=el.dataset.removeSource}
 if(op==='close'){$('modal').close();return}
 if(op==='routes'||op==='back'){
    routePage=op==='routes';routeError='';routeInput='';updateLast='';showUpdate(lastState);return
 }
 if(op==='addSource'){src=$('newMirror').value.trim();routeInput=src}
 el.disabled=true;updateLast='';releaseAction(op,src)
});
$('modal').addEventListener('close',()=>{clearTimeout(updateTimer);if(updateOpen&&$('settingsPanel').open)versionRow();updateOpen=false;routePage=false;++updateTicket});
