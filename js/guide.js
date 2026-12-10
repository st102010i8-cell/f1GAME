'use strict';
/* Grid 2026 — 選賽道畫面的新手引導（聚光燈：其餘變暗、亮出真正的元件，旁邊一張說明卡） */
/* ================= TRACK-SCREEN GUIDE ================= */
// Teaches choosing and preparing a race (the tutorial, tutorial.js, teaches the driving). It opens by itself the first
// time the track screen has settled, never while another dialog (tutorial prompt, settings, leaderboard, fullscreen help)
// is open, and again from 「？引導」. 跳過 closes it for now; 「不再顯示」 or reaching the last step stops it opening by itself.
// Every number on the cards is read from the game's own data (tyres, temperatures, ERS modes, key bindings, layout).
// The highlighted element stays usable (picking a track or a tyre there is real); everything around it is blocked.
const GUIDE_KEY='grid26.guide',GUIDE_WAIT=0.6,GUIDE_PAD=6,GUIDE_GAP=12,GUIDE_EDGE=8;
const GD={on:false,i:0,tried:false,calm:0,sig:'',tyre:'M',ctl:null,applied:false};
const guideOpen=()=>GD.on;
// recommended first-race settings (applied only when the button is pressed)
const GUIDE_REC={tyre:'M',laps:3,diff:0.88,gearbox:'auto',line:'full',form:'auto'};
const GD_TOUCH=['tWheel','tLeft','tRight','tBrake','tThr','tUp','tDn','tX','tOT','tMode','tCam'];
const GD_KEYS=['throttle','brake','left','right','shiftUp','shiftDown','aero','overtake','ersUp','ersDown','camera','line','reset','pause'];
const gdHex=a=>'#'+a.map(v=>Math.round(clamp(v,0,1)*255).toString(16).padStart(2,'0')).join('');
const gdSw=(c,t)=>`<i class="gdSw" style="background:${c}"></i>${t}`;
const gdVis=el=>!!el&&el.getClientRects().length>0&&el.offsetWidth>0;
const gdMflow=()=>document.body.classList.contains('mflow');
const gdTT=()=>opts.mode==='tt';
const gdPct=v=>(v>=0?'+':'−')+Math.abs(Math.round(v*100))+'%';

// ---- where the touch controls sit in a race: the saved layout of this screen size, else the default spots ----
function gdTouchMap(){const T=$('touch'),was=T.hidden,vis=T.style.visibility,man=settings.assist.gearbox==='manual',hid=[$('tUp').hidden,$('tDn').hidden];
  T.style.visibility='hidden';T.hidden=false;show('tUp',man);show('tDn',man);
  const L=JSON.parse(JSON.stringify(TLay()));if(steerMode()==='buttons')splitSteerKeys(L);const out=[];
  GD_TOUCH.forEach(id=>{const el=$(id);if(el.hidden||!el.offsetWidth)return;const l=L[id];let x,y,w,h;
    if(l){const s=l.s||1;w=el.offsetWidth*s;h=el.offsetHeight*s;x=l.cx*innerWidth-w/2;y=l.cy*innerHeight-h/2}
    else{const b=el.getBoundingClientRect();x=b.left;y=b.top;w=b.width;h=b.height}
    out.push({id,x,y,w,h})});
  $('tUp').hidden=hid[0];$('tDn').hidden=hid[1];T.hidden=was;T.style.visibility=vis;return out}
const GD_SHORT={tWheel:'方向盤',tLeft:'◀',tRight:'▶',tBrake:'煞車',tThr:'油門',tUp:'▲升',tDn:'▼降',tX:'X',tOT:'OT',tMode:'電能',tCam:'視角'};
function gdTouchHTML(){const W=innerWidth,H=innerHeight,m=gdTouchMap();
  const cells=m.map(c=>`<b class="gdTc" style="left:${(c.x/W*100).toFixed(1)}%;top:${(c.y/H*100).toFixed(1)}%;width:${(c.w/W*100).toFixed(1)}%;height:${(c.h/H*100).toFixed(1)}%"><span>${GD_SHORT[c.id]}</span></b>`).join('');
  const sm={drag:'左下正方形轉向區：按住左右滑動',rotate:'左下方向盤：按住繞圈轉動',buttons:'左下 ◀ ▶ 兩個鍵'}[steerMode()]||'';
  return `<div class="gdScr" style="aspect-ratio:${W}/${H};width:min(100%,calc(var(--gdScrH) * ${(W/H).toFixed(3)}))">${cells}</div>
  <ul class="gdList"><li>轉向：${sm}</li><li>右下：<b>油門</b>與<b>煞車</b>踏板，手指越高踩越深</li>
  <li>${settings.assist.gearbox==='manual'?'<b>▲升／▼降</b>：手動換檔':'換檔：目前自動（設定 → 輔助與起跑可改手動，會多出 ▲升／▼降）'}</li>
  <li><b>X</b> 直道模式、<b>OT</b> 超車模式、<b>電能</b> 切換 ERS 模式、<b>視角</b> 切換鏡頭</li>
  <li>位置是你目前這個尺寸的配置；可在「設定 → 駕駛與觸控 → 調整觸控配置」拖曳調整</li></ul>`}
function gdKeysHTML(){const name=Object.fromEntries(ACTIONS);
  return `<table class="gdKeys"><tbody>${GD_KEYS.map(a=>`<tr><th>${escHTML(name[a]||a)}</th><td>${tK(a)}</td></tr>`).join('')}</tbody></table>
  <p class="gdNote">這是你目前的按鍵設定（含自訂），可在「設定 → 按鍵操作」修改。${settings.assist.gearbox==='manual'?'':'換檔目前是自動，不必按升降檔。'}</p>`}
const gdTouchFirst=()=>{const t=settings.assist.touch;return t==='on'||(t==='auto'&&matchMedia('(pointer:coarse)').matches)};

// ---- the tyre cards (S / M / H) and the tyre panel legend, all from TYRES, TY_* and newTyres ----
function gdTyreHTML(){const k=GD.tyre,cur=settings.setup.tyre;
  const cards=['S','M','H'].map(c=>{const t=TYRES[c];return `<button type="button" class="gdTy${c===k?' on':''}" data-gd="ty:${c}" aria-pressed="${c===k}"><i class="gdDot" style="border-color:${t.col}"></i><b>${t.n}</b><small>${c==='S'?'紅':c==='M'?'黃':'白'}${c===cur?' · 目前':''}</small>
    <span>抓地 ${c==='M'?'基準':gdPct(t.grip-1)}</span><span>磨耗 ×${t.wear}</span><span>升溫 ×${t.heat}</span></button>`}).join('');
  return `<div class="gdTys">${cards}</div><p class="gdTyN"><b>${TYRES[k].n}</b>：${escHTML(TY_NOTE[k]||'')}</p>
  <p class="gdNote">點卡片比較；真正選用請點後面亮起的「起跑輪胎」按鈕，或下一步的推薦設定。</p>`}
function gdTempHTML(){const T0=newTyres('M').T[0],b=TY_BEST,h=TY_HUD,low=Math.round(TY_LIFE_LOW*100);
  const demo=[[h[0]-10,96],[T0,88],[b[0]+10,62],[h[1]+4,31]].map(([T,life])=>`<b style="background:${tyHudCol(T)}">${life}</b>`).join('');
  return `<div class="gdTyPanel"><div class="gdTyGrid">${demo}</div><span>比賽畫面的輪胎面板：<br>四格＝四個輪胎，數字＝剩餘壽命 %</span></div>
  <ul class="gdList"><li>${gdSw(TY_COL.cold,'')}<b>藍</b>＝太冷（${h[0]}°C 以下），抓地不足</li>
  <li>${gdSw(TY_COL.ok,'')}<b>綠</b>＝正常；${b[0]}–${b[1]}°C 抓地最好</li>
  <li>${gdSw(TY_COL.warm,'')}${gdSw(TY_COL.hot,'')}<b>橘／紅</b>＝過熱（${h[1]}°C 以上），磨耗加快、抓地下降</li>
  <li>出發時胎溫約 ${T0}°C，低於最佳區間：<b>第一圈煞車早一點、油門溫柔一點</b></li>
  <li>剩餘壽命低於 <b>${low}%</b> 抓地明顯下降，車隊會用無線電提醒進站；開進維修道就會換新胎</li>
  <li>${gdTT()?'計時賽在暫停選單選輪胎會立刻換上新胎':'下一次進站要換的輪胎，在<b>暫停選單</b>選'}</li></ul>`}

// ---- the steps: target() = the elements to light up (the first visible set), prep() = get them on screen ----
const gdTab=t=>()=>{if(!document.body.classList.contains('compact'))tdTabSet(t)};
const GUIDE=[
 {t:'選賽道',target:()=>[$('trks')],prep:gdTab('info'),
  b:()=>{const P=TRACKS.findIndex(t=>t.id==='park'),R=TRACKS.findIndex(t=>t.id==='at-1969');
   return `賽道依難度排列，<b>★ 越多越難</b>（${DIFF_LBL.slice(1).join('、')}）。第一次建議從入門的兩條開始：
   <div class="gdBtns">${[P,R].filter(i=>i>=0).map(i=>`<button type="button" class="mini-btn" data-gd="trk:${i}">${escHTML(TRACKS[i].zh)} ${escHTML(TRACKS[i].name)}</button>`).join('')}</div>
   點左邊任何一條，背景就會飛到那條賽道上空。`}},
 {t:'賽道資訊',target:()=>[$('tdSpec')],prep:gdTab('info'),
  b:()=>{const d=TRACKS[opts.track];return `右邊面板是目前選的 <b>${escHTML(d.name)}</b>：長度 ${$('tsKm').textContent}、彎道 ${$('tsTurns').textContent}、直道模式區 ${$('tsZones').textContent}、高低差 ${$('tsHr').textContent}。
   <b>最佳單圈</b>是你在這條賽道計時賽的紀錄${$('tsBest').textContent.trim()&&$('tsBest').textContent.trim()!=='—'?'（目前 '+escHTML($('tsBest').textContent)+'）':'，跑過就會出現'}。`}},
 {t:'模式：正賽或計時賽',target:()=>[$('optMode')],prep:gdTab('set'),
  b:()=>`<ul class="gdList"><li><b>正賽</b>：和 9 台電腦車一起從發車格起跑，比名次</li><li><b>計時賽</b>：賽道上只有你，專心跑單圈，成績進<b>排行榜</b></li></ul>第一次建議選<b>正賽</b>。`},
 {t:'圈數與對手強度',target:()=>gdTT()?[$('optMode')]:[$('optLaps'),$('optDiff')],prep:gdTab('set'),
  b:()=>gdTT()?'圈數與對手強度只在<b>正賽</b>出現；切到正賽就能設定。建議 <b>3 圈</b>、對手<b>新手</b>或<b>簡單</b>。'
   :`建議 <b>3 圈</b>（這條約 ${raceKm(TRACKS[opts.track])}），對手選<b>新手</b>或<b>簡單</b>：<ul class="gdList"><li>新手：${escHTML(DIFF_NOTE[0.88])}</li><li>簡單：${escHTML(DIFF_NOTE[0.92])}</li></ul>`},
 {t:'輪胎',wide:1,target:()=>[$('optTyre')],prep:gdTab('set'),b:gdTyreHTML},
 {t:'胎溫與磨耗',wide:1,target:()=>[$('optTyre')],prep:gdTab('set'),b:gdTempHTML},
 {t:'暖胎圈',target:()=>gdTT()?[$('optTT')]:[$('optForm')],prep:gdTab('set'),
  b:()=>gdTT()?`計時賽沒有暖胎圈，改選出發方式：<b>從維修區出發</b>可以先自己暖胎，<b>跳過暖胎圈</b>直接以比賽速度開始計時。`
   :`<ul class="gdList"><li><b>自己跑</b>：${escHTML(FORM_NOTE.self)}</li><li><b>電腦帶跑</b>：${escHTML(FORM_NOTE.auto)}</li><li><b>跳過</b>：${escHTML(FORM_NOTE.skip)}</li></ul>第一次建議<b>電腦帶跑</b>：輪胎會先暖好。`},
 {t:'操作方式',wide:1,look:1,target:()=>gdMflow()?[]:[$('openSet2')],
  b:()=>{if(GD.ctl==null)GD.ctl=gdTouchFirst()?'touch':'keys';const t=GD.ctl==='touch';
   return `<div class="seg gdSeg"><button type="button" data-gd="ctl:touch" aria-pressed="${t}">觸控</button><button type="button" data-gd="ctl:keys" aria-pressed="${!t}">鍵盤</button></div>${t?gdTouchHTML():gdKeysHTML()}`}},
 {t:'駕駛要點與 2026 規則',wide:1,target:()=>[],
  b:()=>{const E=ERS_MODES.map(m=>`<b>${m.n}</b> ${m.kw}`).join('、');
   return `<ul class="gdList"><li><b>先煞車、再轉彎</b>：直線上把速度降好，出彎方向回正再踩油門</li>
   <li>賽車線顏色：${gdSw(gdHex(RL_RGB.go),'')}<b>綠</b>＝全油門、${gdSw(gdHex(RL_RGB.lift),'')}<b>黃</b>＝收油、${gdSw(gdHex(RL_RGB.brake),'')}<b>紅</b>＝重煞</li>
   <li><b>X 直道模式</b>：只在直道區段可以放平前後翼提高極速，進彎踩煞車會自動收回</li>
   <li><b>ERS 電能模式</b>：${E} kW；輸出越低回收越多，長直道前留電</li>
   <li><b>OT 超車模式</b>：${OT_KW} kW；在偵測點與前車差 1 秒內，下一圈解鎖 350 kW，開著只放電不回充</li></ul>`}},
 {t:'新手推薦設定',target:()=>[$('tdPaneSet')],prep:gdTab('set'),
  b:()=>`按下才會套用（之後都能再改）：<ul class="gdList"><li>${TYRES[GUIDE_REC.tyre].n}、${GUIDE_REC.laps} 圈、對手新手</li><li>自動換檔、賽車線完整顯示</li><li>暖胎圈電腦帶跑</li></ul>
   <button type="button" class="btn${GD.applied?' ghost':''}" data-gd="apply">${GD.applied?'✓ 已套用新手推薦設定':'套用新手推薦設定'}</button>`},
 {t:'準備好了',last:1,target:()=>gdMflow()?[$('mNext')]:[$('go')],
  b:()=>`想先在空的練習賽道摸熟操作，就跑新手教學；已經會開，就直接上場。之後可以按右上角「？引導」再看一次。
   <div class="gdEnd"><button type="button" class="btn" data-gd="tut">開始新手教學（實際駕駛約 3 分鐘）</button><button type="button" class="btn ghost" data-gd="go">直接上場</button></div>`}
];

// ---- open / close / step ----
function guideStart(auto){if(GD.on||state!=='tracks'||FL.nav)return;GD.on=true;GD.tried=true;GD.i=0;GD.applied=false;GD.tyre=settings.setup.tyre||'M';GD.ctl=null;
  $('gdNever').checked=false;$('gdNeverRow').hidden=!auto&&ls.get(GUIDE_KEY)==='done';$('guide').hidden=false;guideGo(0)}
function guideClose(done){if(!GD.on)return;GD.on=false;$('guide').hidden=true;GD.sig='';
  if(done||$('gdNever').checked)ls.set(GUIDE_KEY,'done');const b=$('guideBtn');if(b&&gdVis(b))try{b.focus({preventScroll:true})}catch(e){}}
function guideGo(i){if(i<0||i>=GUIDE.length)return;GD.i=i;const s=GUIDE[i];if(s.prep)s.prep();guideRender();GD.sig='';guidePlace();
  const n=$('gdNext');try{n.focus({preventScroll:true})}catch(e){}}
function guideRender(){const s=GUIDE[GD.i],n=GUIDE.length;$('gdN').textContent=`新手引導 ${GD.i+1} / ${n}`;$('gdT').textContent=s.t;$('gdB').innerHTML=s.b();$('gdB').scrollTop=0;
  $('gdCard').classList.toggle('wide',!!s.wide);$('gdPrev').disabled=GD.i===0;$('gdNext').textContent=s.last?'完成':'下一步'}
// a target inside a scrolling pane (the race settings tab on short screens) is scrolled into view first
function gdReveal(el){const p=el.closest&&el.closest('.tdPane,.tsList');if(!p||p.scrollHeight<=p.clientHeight||!/auto|scroll/.test(getComputedStyle(p).overflowY))return;const a=p.getBoundingClientRect(),b=el.getBoundingClientRect();
  if(b.top<a.top)p.scrollTop-=a.top-b.top+4;else if(b.bottom>a.bottom)p.scrollTop+=Math.min(b.top-a.top-4,b.bottom-a.bottom+4)}

// ---- placing the light and the card (every frame while open: tabs fade, panels move, the window turns) ----
function guidePlace(){if(!GD.on)return;const s=GUIDE[GD.i],W=innerWidth,H=innerHeight,E=GUIDE_EDGE;
  const els=s.target().filter(gdVis);let r=null;
  els.forEach(el=>{gdReveal(el);const b=el.getBoundingClientRect();r=r?{l:Math.min(r.l,b.left),t:Math.min(r.t,b.top),r:Math.max(r.r,b.right),b:Math.max(r.b,b.bottom)}:{l:b.left,t:b.top,r:b.right,b:b.bottom}});
  if(r)r={l:Math.max(2,r.l-GUIDE_PAD),t:Math.max(2,r.t-GUIDE_PAD),r:Math.min(W-2,r.r+GUIDE_PAD),b:Math.min(H-2,r.b+GUIDE_PAD)};
  const card=$('gdCard');let cw=Math.min(card.classList.contains('wide')?460:380,W-2*E);
  if(r){const sp=Math.max(W-r.r-GUIDE_GAP-E,r.l-GUIDE_GAP-E);if(sp>=290&&sp<cw)cw=Math.floor(sp)} // narrower, to fit beside the light
  card.style.width=cw+'px';card.style.maxHeight=(H-2*E)+'px';
  const ch=Math.min(card.offsetHeight,H-2*E);
  const sig=[GD.i,W,H,cw,ch,r?[r.l,r.t,r.r,r.b].map(Math.round).join():'-'].join('|');if(sig===GD.sig)return;GD.sig=sig;
  const hole=$('gdHole'),B=['gdB0','gdB1','gdB2','gdB3'].map($);let x,y;
  hole.className=r?'':'none';
  if(r)Object.assign(hole.style,{left:r.l+'px',top:r.t+'px',width:(r.r-r.l)+'px',height:(r.b-r.t)+'px'});
  else Object.assign(hole.style,{left:W/2+'px',top:H/2+'px',width:'0px',height:'0px'});
  // the light lets clicks through to what it shows, except on look-only steps (a button that would open a dialog)
  if(!r||s.look){gdBlk(B[0],0,0,W,H);[1,2,3].forEach(k=>gdBlk(B[k],0,0,0,0))}
  else{gdBlk(B[0],0,0,W,r.t);gdBlk(B[1],0,r.b,W,H-r.b);gdBlk(B[2],0,r.t,r.l,r.b-r.t);gdBlk(B[3],r.r,r.t,W-r.r,r.b-r.t)}
  if(!r){x=(W-cw)/2;y=(H-ch)/2}
  else{
    // beside the light: right, left, below, above; the first that fits whole, else the spot that covers it least
    const cx=c=>clamp(c,E,W-E-cw),cy=c=>clamp(c,E,H-E-ch),mx=(r.l+r.r)/2,my=(r.t+r.b)/2;
    const C=[[r.r+GUIDE_GAP,cy(my-ch/2)],[r.l-GUIDE_GAP-cw,cy(my-ch/2)],[cx(mx-cw/2),r.b+GUIDE_GAP],[cx(mx-cw/2),r.t-GUIDE_GAP-ch]];
    const fits=([a,b])=>a>=E-0.5&&b>=E-0.5&&a+cw<=W-E+0.5&&b+ch<=H-E+0.5;let best=C.find(fits);
    if(!best){let lo=Infinity;C.forEach(([a,b])=>{a=cx(a);b=cy(b);const ov=Math.max(0,Math.min(a+cw,r.r)-Math.max(a,r.l))*Math.max(0,Math.min(b+ch,r.b)-Math.max(b,r.t));if(ov<lo-1){lo=ov;best=[a,b]}})}
    [x,y]=best}
  card.style.left=Math.round(x)+'px';card.style.top=Math.round(y)+'px'}
function gdBlk(el,x,y,w,h){const s=el.style;s.left=x+'px';s.top=y+'px';s.width=Math.max(0,w)+'px';s.height=Math.max(0,h)+'px'}

// ---- the recommended settings ----
function guideApplyRec(){const R=GUIDE_REC,S=settings.setup,A=settings.assist;
  S.tyre=S.pitTyre=R.tyre;A.gearbox=R.gearbox;A.line=R.line;saveSettings();renderTyrePick();garageTyre();
  opts.mode='race';opts.laps=R.laps;opts.diff=R.diff;opts.form=R.form;
  ls.set('grid26.mode',opts.mode);ls.set('grid26.laps',opts.laps);
  segSync('optMode','mode',String);segSync('optLaps','laps',Number);segSync('optDiff','diff',Number);segSync('optForm','form',String);
  renderDiff();renderForm();renderMode();$('raceKm').textContent=raceKm(TRACKS[opts.track]);GD.applied=true;guideRender();toast('已套用新手推薦設定')}

// ---- called every frame (main.js): the first visit opens it once the track screen has settled; while open it
// follows its target and closes if the screen changes under it ----
function guideTick(dt){
  if(GD.on){ // the screen changed (上場 pressed in the light, back) or a dialog opened from the lit panel: the guide steps aside
    if(state!=='tracks'||!$('veil').hidden||!$('settings').hidden||!$('lb').hidden||touchEdit){guideClose(!!GUIDE[GD.i].last);return}guidePlace();return}
  if(GD.tried||state!=='tracks'||FL.nav||ls.get(GUIDE_KEY)==='done'||touchEdit||tut||!$('tutAsk').hidden||!$('settings').hidden||!$('lb').hidden||!$('fsHelp').hidden||!$('veil').hidden){GD.calm=0;return}
  GD.calm+=dt;if(GD.calm>=GUIDE_WAIT)guideStart(true)}

// ---- buttons and keys ----
$('guideBtn').onclick=()=>{if(GD.on)return;if(state==='tracks'&&!FL.nav){show('lb',false);if(mstep===3)mstep=2;guideStart(false)}};
$('gdNext').onclick=()=>{if(GUIDE[GD.i].last)guideClose(true);else guideGo(GD.i+1)};
$('gdPrev').onclick=()=>guideGo(GD.i-1);
$('gdSkip').onclick=()=>guideClose(false);
$('gdB').addEventListener('click',e=>{const b=e.target.closest('[data-gd]');if(!b)return;const [k,v]=b.dataset.gd.split(':');
  if(k==='ty'){GD.tyre=v;guideRender()}
  else if(k==='ctl'){GD.ctl=v;guideRender()}
  else if(k==='trk'){const el=$('trks').children[+v];if(el)el.click();guideRender()}
  else if(k==='apply')guideApplyRec();
  else if(k==='tut'){guideClose(true);startTutorial()}
  else if(k==='go'){guideClose(true);startRace()}});
addEventListener('keydown',e=>{if(!GD.on)return;if(e.target&&e.target.closest&&e.target.closest('input,textarea,select')&&e.code!=='Escape')return;
  if(e.code==='Escape'){e.preventDefault();guideClose(false)}
  else if(e.code==='ArrowRight'){e.preventDefault();$('gdNext').click()}
  else if(e.code==='ArrowLeft'){e.preventDefault();if(GD.i>0)guideGo(GD.i-1)}},true);
