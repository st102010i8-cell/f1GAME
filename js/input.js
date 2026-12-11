'use strict';
/* Grid 2026 — 鍵盤與觸控輸入 */
/* ================= INPUT ================= */
addEventListener('keydown',e=>{
  if(capture){e.preventDefault();e.stopPropagation();if(e.code==='Escape'){capture=null;renderSettings();return}
    const {a,sl}=capture;if(e.code==='Backspace'){settings.keys[a][sl]=null}else{Object.keys(settings.keys).forEach(k=>settings.keys[k]=settings.keys[k].map(c=>c===e.code?null:c));settings.keys[a][sl]=e.code}
    capture=null;saveSettings();renderSettings();return}
  if(e.target&&e.target.closest&&e.target.closest('input,textarea,select'))return; // typing in a field
  if(!$('settings').hidden){if(e.code==='Escape')closeSettings();return}
  if(KEYMAP[e.code]==='fullscreen'){e.preventDefault();if(!e.repeat)toggleFullscreen();return} // works in menus too
  if(state==='tracks'&&e.code==='Escape'&&!e.repeat&&!guideOpen()){ // Esc on the track screen = back (a dialog on top closes first)
    e.preventDefault();if(!$('lb').hidden)$('lbClose').click();else if(!FL.nav)toTeams(true);return}
  if(state!=='race')return;if(tut&&tut.frz&&!paused&&e.code==='Enter'){e.preventDefault();if(!e.repeat)tutNext();return}
  const act=KEYMAP[e.code];if(!act)return;e.preventDefault();
  if((act==='aero'||act==='overtake')&&clutchPhase()){input.clutchK=1;return}
  if(act==='throttle')input.thrK=1;else if(act==='brake')input.brkK=1;else if(act==='left')input.left=1;else if(act==='right')input.right=1;else if(act==='overtake')input.ot=1;
  if(e.repeat)return;
  if(act==='aero')xPress=true;else if(act==='shiftUp'){if(settings.assist.gearbox==='manual')shiftReq=1;else toast('自動變速中 · 到設定切換手動')}else if(act==='shiftDown'){if(settings.assist.gearbox==='manual')shiftReq=-1}
  else if(act==='ersUp')cycleMode(1);else if(act==='ersDown')cycleMode(-1);else if(act==='overtake')toggleOT();
  else if(act==='camera')cycleCam();else if(act==='line')cycleLine();else if(act==='reset'&&raceT>0)resetPlayer();
  else if(act==='mute'){setMuted(!muted);toast(muted?'引擎聲 關':'引擎聲 開')}
  else if(act==='pause'){releasePads();racePause(!paused);screen(paused?'pause':null);if(paused)ttSwitchRender()}},true);
addEventListener('keyup',e=>{const act=KEYMAP[e.code];if(act==='aero'||act==='overtake')input.clutchK=0;if(act==='throttle')input.thrK=0;else if(act==='brake')input.brkK=0;else if(act==='left')input.left=0;else if(act==='right')input.right=0;else if(act==='overtake')input.ot=0});
addEventListener('blur',()=>{Object.assign(input,{thrK:0,brkK:0,left:0,right:0,ot:0});if(state==='race'&&raceT>0&&!paused){racePause(true);screen('pause')}});
// touch: steering wheel, analog pedals, buttons — all repositionable
const TC=['tWheel','tLeft','tRight','tBrake','tThr','tUp','tDn','tX','tOT','tMode','tClutch','tCam'],TC_NAME={tLeft:'左轉鍵 ◀',tRight:'右轉鍵 ▶',tClutch:'離合器（起跑）',tMode:'電能模式',tERSp:'電能微調 +',tERSm:'電能微調 −',tCam:'切換視角',tWheel:'方向盤',tBrake:'煞車踏板',tThr:'油門踏板',tUp:'升檔',tDn:'降檔',tX:'直道模式',tOT:'Overtake',cluster:'儀表板',mini:'賽道地圖',tyreHud:'輪胎狀態',perfHud:'效能面板'};
// HUD panels that can be moved too; the gauge's and the tyre panel's saved spots only apply while the touch controls
// are in use (they make room for the controls), the map and the performance panel keep their saved spot and size
// everywhere: with or without touch controls, in every view, on every track and after a reload
const TC_HUD=['cluster','mini','tyreHud','perfHud'],TC_ALL=TC.concat(TC_HUD),HUD_ALWAYS=['perfHud','mini'];
// phones (short or narrow landscape screens) get their own compact defaults and their own saved layout,
// so moving a button on a phone never disturbs the layout tuned on a tablet, and the other way round
const isCompact=()=>innerHeight<600||innerWidth<932;
const tlKey=()=>document.body.classList.contains('compact')?'touchLayoutM':'touchLayout';
const TLay=()=>settings[tlKey()]||(settings[tlKey()]={});
function updCompact(){const c=isCompact(),b=document.body.classList;if(b.contains('compact')!==c){b.toggle('compact',c);if(touchEdit)tcSelect(null)}}
let touchEdit=false,tcSel=null,hudWasHidden=null,tcBarFresh=false;updCompact();
function applyTouchLayout(){const L=TLay();if(steerMode()==='buttons')splitSteerKeys(L);TC.forEach(id=>{const el=$(id),l=L[id];if(l&&el.offsetWidth){el.style.left=(l.cx*innerWidth-el.offsetWidth/2)+'px';el.style.top=(l.cy*innerHeight-el.offsetHeight/2)+'px';el.style.right='auto';el.style.bottom='auto';el.style.transform=`scale(${l.s||1})`}else if(!l){el.style.left=el.style.top=el.style.right=el.style.bottom=el.style.transform=''}});applyHudLayout();drawTcLabels()}
// a centre c of an item h half-size wide kept between lo and hi with a little air (centred when it does not fit)
const FIT_AIR=4,fitC=(c,h,lo,hi)=>(h+=FIT_AIR,hi-lo<2*h?(lo+hi)/2:clamp(c,lo+h,hi-h));
// the map's default box differs per view and touch mode (CSS), so a moved map keeps the box it had when it was first
// grabbed (l.w × l.h, then scaled by l.s) and has the same size in every view; folded on a phone it stays a small pill
const miniFold=()=>document.body.classList.contains('compact')&&document.body.classList.contains('miniOff');
function hudBox(id,l){const st=$(id).style;if(id!=='mini')return;
  if(!l.w&&!miniFold()&&!document.body.classList.contains('cam1')&&$(id).offsetWidth){l.w=$(id).offsetWidth;l.h=$(id).offsetHeight} // saved by an older version
  const on=l.w&&!miniFold();st.width=on?l.w+'px':'';st.height=on?l.h+'px':''}
// positioned by their centre in viewport units, so a panel that is still hidden lands in the right place once shown;
// on screen a panel is kept inside the safe area, but its saved spot is never rewritten for that (another view or
// window size may need another shift), only the editor changes it
function applyHudLayout(){const L=TLay(),tch=touchEdit||document.body.classList.contains('touching');TC_HUD.forEach(id=>{const el=$(id),l=L[id],st=el.style,act=tch||HUD_ALWAYS.includes(id);
  if(act&&l){hudBox(id,l);let cx=l.cx*innerWidth,cy=l.cy*innerHeight;
    if(el.offsetWidth){const s=l.s||1,b=safeBox();cx=fitC(cx,el.offsetWidth*s/2,b.l,b.r);cy=fitC(cy,el.offsetHeight*s/2,b.t,b.b)}
    st.left=(cx/innerWidth*100).toFixed(3)+'vw';st.top=(cy/innerHeight*100).toFixed(3)+'vh';st.right=st.bottom='auto';st.transformOrigin='50% 50%';st.transform=`translate(-50%,-50%) scale(${l.s||1})`}
  // (this reset used to hang off the safe-area check, so in the editor, and for a hidden panel, a moved or resized
  // panel snapped straight back to its default spot: the map could be dragged but never moved on screen)
  else st.left=st.top=st.right=st.bottom=st.transform=st.transformOrigin=st.width=st.height=''})}
// item names in the layout editor live in their own layer above every panel and button (only the toolbar is higher),
// so no item can cover another one's name; each name takes the first spot round its item (above, below, the corners,
// the sides) that covers no other item, no other name and not the toolbar, else the spot that covers the least
function drawTcLabels(){const lay=$('tcLabels');if(!lay)return;if(!touchEdit){if(!lay.hidden){lay.hidden=true;lay.textContent=''}return}lay.hidden=false;
  const vis=TC_ALL.filter(id=>{const e=$(id);return e&&!e.hidden&&e.offsetWidth&&getComputedStyle(e).display!=='none'}).map(id=>{const r=$(id).getBoundingClientRect();return {id,q:{x0:r.left,y0:r.top,x1:r.right,y1:r.bottom}}});
  const W=innerWidth,H=innerHeight,placed=[],ov=(a,b)=>Math.max(0,Math.min(a.x1,b.x1)-Math.max(a.x0,b.x0))*Math.max(0,Math.min(a.y1,b.y1)-Math.max(a.y0,b.y0));
  // the toolbar sits at the top, the bottom or the middle, whichever covers least of the items (the selected one counts
  // five times), so a panel moved to the top (the performance panel) is not hidden under it; it only switches when
  // another spot is clearly better, so it does not flick back and forth during a drag (when the editor opens, it simply
  // takes the best spot)
  {const tb=$('touchBar'),bw=tb.offsetWidth,bh=tb.offsetHeight,sb=safeBox(),x0=(W-bw)/2,
      spot={t:{x0,x1:x0+bw,y0:sb.t+12,y1:sb.t+12+bh},b:{x0,x1:x0+bw,y0:sb.b-12-bh,y1:sb.b-12},m:{x0,x1:x0+bw,y0:(H-bh)/2,y1:(H+bh)/2}};
    const cost=q=>vis.reduce((a,o)=>a+ov(q,o.q)*(o.id===tcSel?5:1),0),cur=tb.classList.contains('bot')?'b':tb.classList.contains('mid')?'m':'t';
    let best=cur;['t','b','m'].forEach(k=>{if(cost(spot[k])<cost(spot[best]))best=k});
    if(best!==cur&&(tcBarFresh||cost(spot[best])<cost(spot[cur])*0.7-400)){tb.classList.toggle('bot',best==='b');tb.classList.toggle('mid',best==='m')}tcBarFresh=false}
  const br=$('touchBar').getBoundingClientRect(),bar={x0:br.left,y0:br.top,x1:br.right,y1:br.bottom};
  while(lay.children.length<vis.length)lay.appendChild(document.createElement('span'));
  [...lay.children].forEach((s,k)=>{if(k>=vis.length)s.hidden=true});
  vis.slice().sort((a,b)=>(b.id===tcSel)-(a.id===tcSel)).forEach((v,k)=>{const s=lay.children[k];s.hidden=false;s.textContent=TC_NAME[v.id];s.classList.toggle('sel',v.id===tcSel);s.dataset.for=v.id;
    const w=s.offsetWidth,h=s.offsetHeight,r=v.q,g=4,cx=(r.x0+r.x1)/2,cy=(r.y0+r.y1)/2;let best=null,bs=Infinity;
    [[cx-w/2,r.y0-g-h],[cx-w/2,r.y1+g],[r.x0,r.y0-g-h],[r.x1-w,r.y0-g-h],[r.x0,r.y1+g],[r.x1-w,r.y1+g],[r.x0-g-w,cy-h/2],[r.x1+g,cy-h/2],[cx-w/2,r.y0+2],[cx-w/2,r.y1-h-2]].forEach(([x,y],n)=>{
      x=clamp(x,2,W-w-2);y=clamp(y,2,H-h-2);const q={x0:x,y0:y,x1:x+w,y1:y+h};let sc=n*0.01+3*ov(q,bar);
      vis.forEach(o=>{if(o.id!==v.id)sc+=ov(q,o.q);else sc+=0.3*ov(q,o.q)});placed.forEach(p=>sc+=2*ov(q,p));if(sc<bs){bs=sc;best=q}});
    s.style.left=best.x0.toFixed(1)+'px';s.style.top=best.y0.toFixed(1)+'px';placed.push(best)})}
// ---- layout guard: every touch control (pedals with their invisible touch margin) keeps 8 px from every other
// control, from the HUD panels, from the safe-area edges and, in the cockpit view, from the halo and the road ahead.
// Overlapping controls move to the nearest free spot (at run time); a moved custom position is announced once per session.
const TC_GAP=8;
function safeBox(){const cs=getComputedStyle($('safeProbe'));return {l:parseFloat(cs.paddingLeft)-0.5,t:parseFloat(cs.paddingTop)-0.5,r:innerWidth-parseFloat(cs.paddingRight)+0.5,b:innerHeight-parseFloat(cs.paddingBottom)+0.5}}
function ctlRect(el){const r=el.getBoundingClientRect();const q={x0:r.left,y0:r.top,x1:r.right,y1:r.bottom};
  if(el.classList.contains('pedal')){const a=getComputedStyle(el,'::after');q.x0+=parseFloat(a.left)||0;q.x1-=parseFloat(a.right)||0;q.y0+=parseFloat(a.top)||0;q.y1-=parseFloat(a.bottom)||0}return q}
const rHit=(a,b,g)=>a.x0<b.x1+g&&b.x0<a.x1+g&&a.y0<b.y1+g&&b.y0<a.y1+g;
// cockpit no-go zones from the measured halo (vertical field of view is fixed, so the shape only stretches with the aspect ratio):
// bar top ≈ 33.5% − 19.5·|x'|, bar bottom ≈ 40% − 7.5·|x'| (measured again with the eye at z 0.28), centre pillar |x'| < .03 down to 60%, road ahead |x'| < .45 between 35% and 58%,
// where x' = (x/width − .5)·aspect
function keepOutZones(){if(camMode!==1||state!=='race')return [];const W=innerWidth,H=innerHeight,A=W/H,X=xp=>(0.5+xp/A)*W,out=[];
  for(let xp=-A/2;xp<A/2;xp+=0.1){const m=Math.abs(xp+0.05);out.push({x0:X(xp),x1:X(xp+0.1),y0:(0.335-0.195*m)*H,y1:(0.40-0.075*m)*H})}
  out.push({x0:X(-0.03),x1:X(0.03),y0:0.33*H,y1:0.60*H});out.push({x0:X(-0.45),x1:X(0.45),y0:0.35*H,y1:0.58*H});return out}
let tcNotified=false,tcTimer=0;
function scheduleTouchCheck(){clearTimeout(tcTimer);tcTimer=setTimeout(()=>{resolveTouchOverlaps();setTimeout(resolveTouchOverlaps,400)},60)}
function resolveTouchOverlaps(){if(touchEdit||$('touch').hidden||state!=='race')return;applyTouchLayout(); /* start from the saved / default positions every time */const L=TLay(),sb=safeBox(),zones=keepOutZones();
  const vis=TC.filter(id=>{const e=$(id);return e.offsetWidth&&getComputedStyle(e).display!=='none'&&!e.hidden});
  // the clutch only shows on the grid: it is placed last, so it moves out of everyone's way and nothing moves for it
  const fixed=['tWheel','tLeft','tRight','tThr','tBrake'],order=fixed.filter(id=>vis.includes(id)).concat(vis.filter(id=>!fixed.includes(id)&&id!=='tClutch'),vis.includes('tClutch')?['tClutch']:[]);
  const hud=['tower','lap','mini','cluster','tyreHud','startl','launchTip'].map(i=>$(i)).filter(e=>e&&!e.hidden&&e.offsetWidth&&getComputedStyle(e).display!=='none').map(e=>{const r=e.getBoundingClientRect();return {x0:r.left,y0:r.top,x1:r.right,y1:r.bottom}});
  {const rd=getComputedStyle($('radio')),cx=parseFloat(rd.left),mw=parseFloat(rd.maxWidth)||320,ty=parseFloat(rd.top);if(isFinite(cx)&&isFinite(ty))hud.push({x0:cx-mw/2,x1:cx+mw/2,y0:ty,y1:ty+48})} // the message slot is reserved even while empty
  const placed=[],movedCustom=[],spotOf={};
  order.forEach(id=>{const el=$(id);let r=ctlRect(el);
    const bad=q=>q.x0<sb.l||q.y0<sb.t||q.x1>sb.r||q.y1>sb.b||placed.some(p=>rHit(q,p,TC_GAP))||hud.some(p=>rHit(q,p,TC_GAP))||zones.some(z=>rHit(q,z,0));
    const moveTo=q=>{const cs=getComputedStyle(el);el.style.left=(parseFloat(cs.left)+q.x0-r.x0)+'px';el.style.top=(parseFloat(cs.top)+q.y0-r.y0)+'px';el.style.right='auto';el.style.bottom='auto';r=q};
    // clutch without a saved spot: the free space right of the steering area (bottom-aligned, then centred), else
    // straight above it; every spot keeps 8 px (plus a little air) from the wheel, view button, gauge and tyre panel
    const steerArea=spotOf.tWheel||(spotOf.tLeft&&spotOf.tRight?{x0:Math.min(spotOf.tLeft.x0,spotOf.tRight.x0),y0:Math.min(spotOf.tLeft.y0,spotOf.tRight.y0),x1:Math.max(spotOf.tLeft.x1,spotOf.tRight.x1),y1:Math.max(spotOf.tLeft.y1,spotOf.tRight.y1)}:spotOf.tLeft||spotOf.tRight);
    if(id==='tClutch'&&steerArea&&(!L.tClutch||bad(r))){const w=steerArea,cw=r.x1-r.x0,ch=r.y1-r.y0,G=TC_GAP+4,mid=(w.x0+w.x1)/2;
      const spot=[[w.x1+G,w.y1-ch],[w.x1+G,(w.y0+w.y1-ch)/2],[w.x0,w.y0-G-ch],[mid-cw/2,w.y0-G-ch],[w.x1-cw,w.y0-G-ch]].map(([x,y])=>({x0:x,y0:y,x1:x+cw,y1:y+ch})).find(q=>!bad(q));
      if(spot){if(L.tClutch)movedCustom.push(TC_NAME[id]);moveTo(spot)}}
    if(!fixed.includes(id)&&bad(r)){let best=null;
      for(let rad=6,maxR=Math.max(innerWidth,innerHeight);rad<=maxR&&!best;rad+=6){ /* nearest free spot, searched over the whole screen */const n=Math.max(8,Math.round(rad/6));for(let k=0;k<n;k++){const a=k/n*Math.PI*2,dx=Math.round(Math.cos(a)*rad),dy=Math.round(Math.sin(a)*rad),q={x0:r.x0+dx,x1:r.x1+dx,y0:r.y0+dy,y1:r.y1+dy};if(!bad(q)){best=[dx,dy,q];break}}}
      if(best){const cs=getComputedStyle(el);el.style.left=(parseFloat(cs.left)+best[0])+'px';el.style.top=(parseFloat(cs.top)+best[1])+'px';el.style.right='auto';el.style.bottom='auto';r=best[2];
        if(L[id])movedCustom.push(TC_NAME[id])}} // runtime only: the saved layout is never rewritten (a spot that is fine in one view may be blocked in another)
    placed.push(r);spotOf[id]=r});
  if(movedCustom.length&&!tcNotified){tcNotified=true;toast(movedCustom.length+' 個自訂按鈕和其他元件重疊，已暫時移到最近的空位')}}
addEventListener('resize',scheduleTouchCheck);
// guard: twice a second during a race, re-check the movable controls (a panel that grew, a button that appeared, a
// changed view) and re-run the layout only when one of them is closer than 8 px to something or off the safe area
let tcGuardT=0;
function tickTouchGuard(dt){if((tcGuardT-=dt)>0)return;tcGuardT=0.5;if(touchEdit||$('touch').hidden||state!=='race')return;
  const sb=safeBox(),zones=keepOutZones(),R=id=>{const e=$(id);return e&&!e.hidden&&e.offsetWidth&&getComputedStyle(e).display!=='none'?ctlRect(e):null};
  const ctl=TC.map(id=>[id,R(id)]).filter(x=>x[1]),hud=['tower','lap','mini','cluster','tyreHud','startl','launchTip'].map(R).filter(Boolean),fixed=['tWheel','tLeft','tRight','tThr','tBrake'];
  const bad=ctl.some(([id,q],k)=>!fixed.includes(id)&&(q.x0<sb.l||q.y0<sb.t||q.x1>sb.r||q.y1>sb.b||hud.some(p=>rHit(q,p,TC_GAP-0.5))||zones.some(z=>rHit(q,z,0))||ctl.some(([j,p],m)=>m!==k&&rHit(q,p,TC_GAP-0.5))));
  if(bad)resolveTouchOverlaps()}
function applyTouchVisibility(){updCompact();const t=settings.assist.touch;const want=t==='on'||(t==='auto'&&matchMedia('(pointer:coarse)').matches);const on=touchEdit||(want&&state==='race'&&!!player);show('touch',on);document.body.classList.toggle('touching',on);document.body.classList.toggle('tcEdit',touchEdit);const man=settings.assist.gearbox==='manual'||touchEdit;show('tUp',man);show('tDn',man);if(touchEdit)show('tClutch',true);$('touch').classList.toggle('edit',touchEdit);show('touchBar',touchEdit);if(on)applyTouchLayout();else applyHudLayout();drawTcLabels();if(on&&!touchEdit)scheduleTouchCheck()}
function tcSelect(id){tcSel=id;TC_ALL.forEach(k=>$(k).classList.toggle('sel',k===id));const l=id&&TLay()[id];$('tbSel').textContent=id?TC_NAME[id]+' 大小':'尚未選取項目';$('tbProf').textContent=tlKey()==='touchLayoutM'?'手機配置':'平板／電腦配置';$('tbSize').value=l?l.s||1:1;$('tbSize').disabled=!id;$('tbVal').textContent=l?Math.round((l.s||1)*100)+'%':'—';drawTcLabels()}
function openTouchEdit(){capture=null;show('settings',false);touchEdit=true;TC_ALL.forEach(k=>{$(k).dataset.name=TC_NAME[k]});TC_ALL.forEach(k=>$(k).classList.remove('on'));hudWasHidden=TC_HUD.map(k=>$(k).hidden);TC_HUD.forEach(k=>show(k,true));perfPlaceholder(!settings.assist.perf);tcBarFresh=true;tcSelect(null);applyTouchVisibility()}
// with the performance display off, the editor still shows the panel as a dashed box of its real size, filled with sample
// numbers, so it can be put in place before it is switched on
function perfPlaceholder(on){const el=$('perfHud');el.classList.toggle('ph',on);if(on)$('perfTxt').textContent='60 FPS · 平均 16.7 ms · 最長 18.0 ms\nJS 4.0 ms（最長 6.0）· 超過 33 ms：近 4 秒 0 格 · 累計 0 格\n物理 120 步/秒 · 繪製 300 次 · 500k 三角形 · 解析度 1.00x'}
$('tbDone').onclick=()=>{touchEdit=false;tcSelect(null);perfPlaceholder(false);if(hudWasHidden)TC_HUD.forEach((k,n)=>show(k,!hudWasHidden[n]));hudWasHidden=null;show('tClutch',false);saveSettings();show('settings',true);renderSettings()};
// back to the defaults of this profile: every button and panel, the map and the performance panel included
$('tbReset').onclick=()=>{settings[tlKey()]={};tcSelect(null);applyTouchLayout()};
// an item's centre in the editor: the whole item (at its size) stays on screen, inside the safe area
function tcFit(id,l){const el=$(id);if(!el.offsetWidth)return;const s=l.s||1,b=safeBox();
  l.cx=Math.round(fitC(l.cx*innerWidth,el.offsetWidth*s/2,b.l,b.r)/innerWidth*10000)/10000;l.cy=Math.round(fitC(l.cy*innerHeight,el.offsetHeight*s/2,b.t,b.b)/innerHeight*10000)/10000}
const tcSize=v=>{if(!tcSel)return;const l=TLay()[tcSel];if(!l)return;l.s=clamp(Math.round(v*100)/100,0.5,1.8);$('tbSize').value=l.s;$('tbVal').textContent=Math.round(l.s*100)+'%';tcFit(tcSel,l);applyTouchLayout()};
$('tbSize').addEventListener('input',e=>tcSize(+e.target.value));
$('tbMinus').onclick=()=>tcSize(+$('tbSize').value-0.05);$('tbPlus').onclick=()=>tcSize(+$('tbSize').value+0.05);
TC_ALL.forEach(id=>{const el=$(id);let grab=null;
  el.addEventListener('pointerdown',e=>{if(!touchEdit)return;e.preventDefault();e.stopPropagation();const r=el.getBoundingClientRect(),old=TLay()[id];
    const l=TLay()[id]={cx:(r.left+r.width/2)/innerWidth,cy:(r.top+r.height/2)/innerHeight,s:old?old.s||1:Math.round(r.width/(el.offsetWidth||r.width)*100)/100};
    if(id==='mini'){if(old&&old.w){l.w=old.w;l.h=old.h}else if(!miniFold()){l.w=el.offsetWidth;l.h=el.offsetHeight}} // its box (kept)
    grab={dx:e.clientX-l.cx*innerWidth,dy:e.clientY-l.cy*innerHeight};$('touchBar').classList.add('dim');tcSelect(id);try{el.setPointerCapture(e.pointerId)}catch(_){}applyTouchLayout()});
  el.addEventListener('pointermove',e=>{if(!touchEdit||!grab)return;e.preventDefault();const l=TLay()[id];l.cx=Math.round((e.clientX-grab.dx)/innerWidth*200)/200;l.cy=Math.round((e.clientY-grab.dy)/innerHeight*200)/200; /* snaps to a 0.5 % grid */tcFit(id,l);applyTouchLayout()});
  const end=()=>{if(grab)$('touchBar').classList.remove('dim');grab=null;drawTcLabels()};el.addEventListener('pointerup',end);el.addEventListener('pointercancel',end)});
const padEnders=[];
// each control follows exactly one pointer id; any way that finger can go away releases it
function pad(el,onMove,onEnd,leave,sib){let id=null;
  const fin=()=>{if(id===null)return;const p=id;id=null;try{el.releasePointerCapture(p)}catch(_){}el.classList.remove('on');onEnd()};
  const end=e=>{if(id!==null&&e.pointerId===id)fin()};
  const self={el,busy:()=>id!==null,take(e){if(id!==null)return;id=e.pointerId;try{el.setPointerCapture(id)}catch(_){}el.classList.add('on');onMove(e)}};
  el.addEventListener('pointerdown',e=>{if(touchEdit)return;e.preventDefault();self.take(e)});
  el.addEventListener('pointermove',e=>{if(touchEdit||e.pointerId!==id)return;
    const o=sib&&sib();if(o&&!o.busy()){const r=o.el.getBoundingClientRect();if(e.clientX>=r.left&&e.clientX<=r.right&&e.clientY>=r.top&&e.clientY<=r.bottom){fin();o.take(e);return}} // finger slid onto the other pedal
    if(leave){const r=el.getBoundingClientRect();if(e.clientX<r.left-leave||e.clientX>r.right+leave||e.clientY<r.top-leave||e.clientY>r.bottom+leave){fin();return}}onMove(e)});
  listen(el,'pointerup pointercancel lostpointercapture',end);
  addEventListener('pointerup',end,true);addEventListener('pointercancel',end,true);padEnders.push(fin);return self}
const releasePads=()=>padEnders.forEach(f=>f());
addEventListener('blur',()=>{input.clutchK=0;releasePads()});document.addEventListener('visibilitychange',()=>{if(document.hidden)releasePads()});
function tap(el,down,up){el.addEventListener('pointerdown',e=>{if(touchEdit)return;e.preventDefault();el.classList.add('on');buzz(8);down()});const end=()=>{if(touchEdit)return;el.classList.remove('on');up&&up()};el.addEventListener('pointerup',end);el.addEventListener('pointercancel',end);el.addEventListener('pointerleave',end)}
const pedalVal=(el,e)=>{const r=el.getBoundingClientRect();return clamp(0.2+0.8*(r.bottom-e.clientY)/r.height,0.2,1)};
const padThr=pad($('tThr'),e=>{input.thrT=pedalVal($('tThr'),e);$('tThr').firstElementChild.style.height=input.thrT*100+'%'},()=>{input.thrT=0;$('tThr').firstElementChild.style.height='0'},48,()=>padBrk);
const padBrk=pad($('tBrake'),e=>{input.brkT=pedalVal($('tBrake'),e);$('tBrake').firstElementChild.style.height=input.brkT*100+'%'},()=>{input.brkT=0;$('tBrake').firstElementChild.style.height='0'},48,()=>padThr);pad($('tClutch'),()=>{input.clutchT=1},()=>{input.clutchT=0});
// steering wheel: grab anywhere on it and turn around its centre; springs back on release
let wAng=0,wTgt=0,wHeld=false,wPrev=0;
const wheelLock=()=>(settings.assist.wheelLock||120)*Math.PI/180;
function drawDz(){const A=settings.assist,a=(A.dead==null?10:A.dead)/100*(A.wheelLock||120)*Math.PI/180,x=96*Math.sin(a),y=100-96*Math.cos(a);$('dzArc').setAttribute('d',a<0.005?'':`M ${(100-x).toFixed(1)} ${y.toFixed(1)} A 96 96 0 0 1 ${(100+x).toFixed(1)} ${y.toFixed(1)}`)}
// the classic flat F1 wheel (grips left and right, screen, yellow shift light, green / red buttons), viewBox 200 x 200.
// Written from here as well, so a page cached before this version still shows it; rotation, the dead-zone arc and the
// three steering modes all work on this same #wheelSvg element
const WHEEL_SVG=`<circle cx="100" cy="100" r="96" fill="none" stroke="rgba(232,237,243,.28)" stroke-width="2" stroke-dasharray="3 9"/>
<path d="M30 78 Q30 52 56 52 L144 52 Q170 52 170 78 L170 132 Q170 150 152 150 L138 150 Q128 150 126 138 L124 126 L76 126 L74 138 Q72 150 62 150 L48 150 Q30 150 30 132 Z" fill="rgba(26,35,48,.94)" stroke="rgba(232,237,243,.6)" stroke-width="2"/>
<rect x="74" y="66" width="52" height="34" rx="4" fill="#0b1016" stroke="#3a4757"/>
<rect x="94" y="45" width="12" height="11" rx="2" fill="#f2b33d"/>
<circle cx="50" cy="76" r="5" fill="#35d873"/><circle cx="150" cy="76" r="5" fill="#ff4141"/>
<circle cx="62" cy="92" r="4" fill="#8794a3"/><circle cx="138" cy="92" r="4" fill="#8794a3"/>
<rect x="34" y="102" width="14" height="42" rx="6" fill="rgba(232,237,243,.2)"/>
<rect x="152" y="102" width="14" height="42" rx="6" fill="rgba(232,237,243,.2)"/>`;
$('wheelSvg').innerHTML=WHEEL_SVG;
const wheelRender=()=>{$('wheelSvg').style.transform=`rotate(${wAng.toFixed(4)}rad)`};
function wheelAng(e){const r=$('tWheel').getBoundingClientRect(),dx=e.clientX-(r.left+r.width/2),dy=e.clientY-(r.top+r.height/2);return Math.hypot(dx,dy)<r.width*0.09?null:Math.atan2(dy,dx)}
// the finger sets a target; the wheel follows with damping and a turn-rate limit, and self-centres on release
let wX=0;const steerMode=()=>settings.assist.steerMode||'drag';
function wheelBtnRender(){$('tLeft').classList.toggle('on',!!input.tL);$('tRight').classList.toggle('on',!!input.tR)}
// buttons mode shows two separate keys (◀ tLeft, ▶ tRight), each with its own saved spot and size; the slide and rotate
// modes show the wheel area (tWheel). The two sets are saved under their own names, so one never moves the other.
function applySteerMode(){const btn=steerMode()==='buttons';show('wheelBtns',false);$('wheelSvg').style.display='';$('wheelDz').style.display='';show('tWheel',!btn);show('tLeft',btn);show('tRight',btn);
  wAng=wTgt=0;wHeld=false;input.tL=input.tR=0;wheelBtnRender();if(!$('touch').hidden)applyTouchLayout()}
// an older save has one spot and size for the whole steering square: split it into the two keys (left half, right half,
// 8 px apart, same scale) the first time the buttons mode is laid out with that profile, instead of resetting them
function splitSteerKeys(L){if(!L||!L.tWheel||L.tLeft||L.tRight)return false;const H=$('tLeft').offsetHeight;if(!H)return false;const sc=L.tWheel.s||1,half=(H-8)/2*sc,dx=(half/2+4*sc)/innerWidth;
  L.tLeft={cx:Math.round((L.tWheel.cx-dx)*1000)/1000,cy:L.tWheel.cy,s:sc};L.tRight={cx:Math.round((L.tWheel.cx+dx)*1000)/1000,cy:L.tWheel.cy,s:sc};saveSettings();return true}
pad($('tWheel'),e=>{const m=steerMode(),r=$('tWheel').getBoundingClientRect(),L=wheelLock();
  if(m==='buttons'){const left=e.clientX<r.left+r.width/2;input.tL=left?1:0;input.tR=left?0:1;wheelBtnRender();return} // sliding across the middle swaps sides
  if(m==='rotate'){const a=wheelAng(e);if(a==null)return;if(!wHeld){wHeld=true;wPrev=a;wTgt=wAng}let d=a-wPrev;if(d>Math.PI)d-=2*Math.PI;if(d<-Math.PI)d+=2*Math.PI;wPrev=a;wTgt=clamp(wTgt+d,-L,L);return}
  if(!wHeld){wHeld=true;wX=e.clientX;wTgt=wAng}wTgt=clamp(wTgt+(e.clientX-wX)/(r.width*0.42)*L,-L,L);wX=e.clientX},()=>{wHeld=false;input.tL=input.tR=0;wheelBtnRender()});
function tickWheel(dt){const L=wheelLock(),v=player?Math.abs(player.v):0,hs=clamp((v*3.6-80)/220,0,1),W=settings.assist.weight||1;
  if(wHeld){const maxW=lerp(9,4.2,hs)/W*L/2.094;wAng+=clamp((wTgt-wAng)*Math.min(1,dt*lerp(22,12,hs)/W),-maxW*dt,maxW*dt)}
  else if(wAng!==0){wAng*=Math.exp(-dt*(2.2+7.5*clamp(v/60,0,1))/W);if(Math.abs(wAng)<0.012)wAng=0;wTgt=wAng}
  const on=wHeld||wAng!==0;if(on||input.steerTOn){input.steerTOn=on;input.steerT=-wAng/L;wheelRender()}}
// the two steering keys: press = full lock that way; a finger sliding from one key onto the other switches straight over,
// even when they have been moved apart
const padSL=pad($('tLeft'),()=>{input.tL=1;input.tR=0},()=>{input.tL=0},0,()=>padSR),padSR=pad($('tRight'),()=>{input.tR=1;input.tL=0},()=>{input.tR=0},0,()=>padSL); // like the old square: a press only ends when the finger lifts, however far apart the keys are
tap($('tUp'),()=>{shiftReq=1});tap($('tDn'),()=>{shiftReq=-1});tap($('tX'),()=>{xPress=true});tap($('tOT'),()=>toggleOT());$('tMode').addEventListener('pointerdown',e=>{if(touchEdit)return;e.preventDefault();const b=e.target.closest('b');if(b){setMode(+b.dataset.m);b.classList.add('hit');setTimeout(()=>b.classList.remove('hit'),220)}});tap($('tCam'),()=>cycleCam());
addEventListener('resize',applyTouchVisibility);
applyHudLayout(); // the performance panel's saved spot applies from the first frame

// no text selection, callout menu or pinch/scroll gestures while driving
listen(document,'contextmenu selectstart gesturestart gesturechange dragstart',e=>{if(e.target&&e.target.closest&&e.target.closest('textarea,input'))return;e.preventDefault()});
// the layout editor's own controls (size slider, buttons) must keep their native touch dragging
document.addEventListener('touchmove',e=>{if(state==='race'&&!touchEdit&&!(e.target.closest&&e.target.closest('.ov,#touchBar,input')))e.preventDefault()},{passive:false});
