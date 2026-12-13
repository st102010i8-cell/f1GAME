'use strict';
/* Grid 2026 — 手機版分步流程（窄螢幕：每個選擇一個畫面） */
// body.compact (short or narrow window) turns the menus into four pages with one fixed bottom bar:
// 0 driver name · 1 team + 3D car + engine sound · 2 track (setup shortcut, best lap) · 3 leaderboard → start
// (time trial only; a race starts from step 2). A returning player opens on step 1.
// Desktop / tablet layout is untouched: none of this applies without body.compact.
let menuYaw=0,menuDragT=-1e9,mflowSig='';
const mflowOn=()=>document.body.classList.contains('compact')&&(state==='menu'||state==='tracks')&&!touchEdit;
// any dialog on top (tutorial prompt, settings, fullscreen help, leaderboard outside its own step) hides the step bar,
// so there is never a second main button competing with the dialog's own buttons
const mflowModal=()=>!$('settings').hidden||!$('fsHelp').hidden||!$('tutAsk').hidden||(!$('lb').hidden&&mstep!==3);
const MF_EYE=[['#menu .topbar .eyebrow','步驟 1 / 4 · 車手名稱','步驟 2 / 4 · 選擇車隊'],['#trackScreen .topbar .eyebrow','步驟 3 / 4 · 選擇賽道'],['#lb .eyebrow','步驟 4 / 4 · 計時賽排行榜']];
function mflowEyebrows(on){MF_EYE.forEach(([sel,...txt])=>{const el=document.querySelector(sel);if(!el)return;if(el.dataset.orig==null)el.dataset.orig=el.textContent;
  el.textContent=!on?el.dataset.orig:sel.startsWith('#menu')?txt[mstep===0?0:1]:sel.startsWith('#lb')&&mstep!==3?el.dataset.orig:txt[0]})}
// checked every frame without building anything: the bar is redrawn only when one of these four changes (mflowSig = ''
// forces it once); during a step transition flow.js sets both steps (data-mstep="1 2"), so the leaving screen keeps its look
const mflowLast={on:null,modal:null,step:null,go:null,attr:null};
function mflowTick(){const on=mflowOn(),modal=on&&mflowModal(),step=on?mstep:-1,go=$('go').textContent,attr=on?(FL.mstepAttr||String(mstep)):'',L0=mflowLast;
  if(mflowSig!==''&&L0.on===on&&L0.modal===modal&&L0.step===step&&L0.go===go&&L0.attr===attr)return;mflowSig='x';L0.on=on;L0.modal=modal;L0.step=step;L0.go=go;L0.attr=attr;
  document.body.classList.toggle('mflow',on);document.body.classList.toggle('mmodal',modal);if(document.body.dataset.mstep!==attr)document.body.dataset.mstep=attr;show('mNav',on&&!modal);mflowEyebrows(on);garFrostReset();if(!on)return;
  const L=[['',`下一步 · 選車隊`],['上一步','下一步 · 選賽道'],['上一步 · 車隊',opts.mode==='tt'?'下一步 · 排行榜':go],['上一步 · 賽道',go]][mstep]||['',''];
  $('mPrev').textContent=L[0];$('mPrev').style.visibility=L[0]?'visible':'hidden';$('mNext').textContent=L[1];
  [...$('mDots').children].forEach((d,k)=>d.classList.toggle('on',k===mstep));
  // each page starts at its top
  const ov=mstep<2?$('menu'):mstep===2?$('trackScreen'):$('lb');if(ov)ov.scrollTop=0}
$('mNext').onclick=()=>{if(FL.nav)return;if(mstep===0){$('pName').blur();flowStep(1)}
  else if(mstep===1)toTracks();
  else if(mstep===2){if(opts.mode==='tt')showLB();else $('go').click()} // the leaderboard page is for time trials only
  else if(mstep===3){show('lb',false);mstep=2;$('go').click()}};
$('mPrev').onclick=()=>{if(FL.nav)return;if(mstep===1)flowStep(0);else if(mstep===2)toTeams(true);else if(mstep===3){show('lb',false);mstep=2}};
// rotate the preview car by dragging the free part of the screen (the menu passes touches through there)
{let px=null;const cv=$('gl'),mv=$('menu');
 const start=(el,e)=>{px=e.clientX;menuDragT=performance.now();try{el.setPointerCapture(e.pointerId)}catch(_){}},
  move=e=>{if(px==null)return;menuYaw+=(e.clientX-px)*0.009;px=e.clientX;menuDragT=performance.now()},end=()=>{px=null};
 cv.addEventListener('pointerdown',e=>{if(state==='menu')start(cv,e)});
 // wide screens: the free middle strip between the two menu columns (the overlay itself, not a card) turns the car too
 mv.addEventListener('pointerdown',e=>{if(state==='menu'&&!document.body.classList.contains('compact')&&(e.target===mv||e.target.classList.contains('menuSheet')))start(mv,e)});
 [cv,mv].forEach(el=>{el.addEventListener('pointermove',move);listen(el,'pointerup pointercancel lostpointercapture',end)})}
// engine sound switch and hold-to-rev on the team screen
$('engBtn').onclick=()=>{setMuted(!muted);toast(muted?'引擎聲 關':'引擎聲 開 · '+VOICE_NOTE[opts.team])};
{const b=$('revBtn'),down=e=>{e.preventDefault();if(muted)setMuted(false);audioWake();previewT=0;revHold=true;b.classList.add('on')},up=()=>{revHold=false;b.classList.remove('on')};
 b.addEventListener('pointerdown',down);listen(b,'pointerup pointercancel pointerleave pointerout lostpointercapture',up);
 listen(window,'blur pagehide',up);document.addEventListener('visibilitychange',()=>{if(document.hidden)up()});addEventListener('pointerup',up,true);b.addEventListener('contextmenu',e=>e.preventDefault())}
renderEngBtn();
