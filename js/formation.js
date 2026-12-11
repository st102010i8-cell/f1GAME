'use strict';
/* Grid 2026 — 正賽暖胎圈（Formation Lap） */
/* ================= FORMATION LAP ================= */
// opts.form (選賽道畫面 · 比賽設定 · 暖胎圈, remembered): 'self' = the player drives the lap, 'auto' = the computer drives
// the player's car (the view stays as chosen; a tap on the screen, a driving key or 「接手」 hands it over), 'skip' = the
// race starts from the grid as before. Races only: time trial keeps its pit-lane or flying start, the tutorial is untouched.
//
// The lap: every car leaves its grid slot in grid order and follows the car ahead at about 55 % of a normal lap's speed
// (a car with a gap to close may run up to 60 %), nobody overtakes. Back on the start straight each car moves into its own
// grid column and stops on its own slot (a computer car settles exactly on it); once every car stands in its slot the five
// red lights start. Lap times, sectors, positions, Overtake and X-mode are off until the start: nothing of the formation
// lap is timed or counted (the lap counters, sectors and gaps are reset when the lights come on).
// Contacts work all the way (the same rectangle contacts as the race, Java ai/Contacts): no car passes through another.
// The lap itself (the pace, following, parking, the rules, the hand-over) runs in Java (java/physics race/Formation and
// ai/World); this file shows it: the mirror FORM (filled by raceSync, corebridge.js), the lap panel, the banner over the
// screen, the grid boxes and the arrow, and the guide path drawn into the slot (graphics.js).
const FORM={on:false,mode:'skip',t:0,allT:-1,parkT:-1,otWarn:false,wrong:-1,cue:'',lastSt:'',lastCue:''};
// the same distances as Formation.java (for the banner and the guide path): FORM_PARK_S how far along from the slot a
// car counts as in it, FORM_CREEP how far past it a stopped car may still back onto it, FORM_APP / FORM_COL where the
// path moves over into the slot's column (fully there FORM_COL before it), FORM_CUE from how far the banner counts down
const FORM_APP=220,FORM_COL=70,FORM_PARK_S=2.0,FORM_CREEP=40,FORM_CUE=400;
const formRem=c=>c.fTarget-progress(c); // metres to the car's own grid slot (one lap on from where it started)
const formSmooth=x=>{x=clamp(x,0,1);return x*x*(3-2*x)};
// where across the road the formation path runs (drawn as the guide line): the racing line, then over to the car's own
// grid column (from 220 m before its slot, fully there 70 m before it), as World.formLineD
function formLineD(c,rem,s){const line=lerpS(LINE,s);if(rem<FORM_COL)return c.col;
  if(rem<FORM_APP)return lerp(line,c.col,formSmooth((FORM_APP-rem)/(FORM_APP-FORM_COL)));return line}
// hand the car to the player (a tap on the screen, a driving key or 「接手」): Java (Formation.takeover)
function formTakeover(){const p=player;if(!FORM.on||!p||!p.fa||p.fParked||p.fGlide)return;raceTakeover()}

// the lap panel during the formation lap: 「暖胎圈」 instead of the lap time, what to do now, and 「接手」 while the computer drives
function formHud(force){const lap=$('lap'),on=FORM.on;if(lap.classList.contains('form')!==on){lap.classList.toggle('form',on);force=true}
  formCueShow(force);
  if(!on){if(force){show('formSt',false);show('formTake',false)}return}
  const c=player,rem=formRem(c),n=cars.filter(o=>o.fParked).length;let st='',warn=false;
  if(FORM.allT>=0)st='全部就位 · 準備起跑';
  else if(c.fParked)st=`已停妥 · 等待其他車（${n}/${cars.length}）`;
  else if(c.fGlide||c.fa==='park')st='電腦停車中';
  else if(c.fa)st='電腦帶跑中 · 點一下畫面接手';
  else if(FORM.otWarn){st='不可超車 · 請讓回原位';warn=true}
  else if(FORM.parkT>=0)st=`停進 P${c.gp+1} 發車格 · 看上方提示`;
  else st='自己跑 · 跟著前車，不可超車';
  const key=st+warn;if(key!==FORM.lastSt||force){FORM.lastSt=key;$('formSt').textContent=st;$('formSt').classList.toggle('warn',warn);show('formSt',true)}
  const take=!!c.fa&&!c.fParked&&!c.fGlide;if($('formTake').hidden===take)show('formTake',take)}
// the banner over the top of the screen (#gridCue): on the way back to the grid, what to do and how far it is to the slot
// (counting down), and the slot status once there. t = main text, d = metres to go (shown as 「還有 x m」), sub = a second
// line, k = colour: '' yellow (on the way), ok green, warn orange, bad red
function formCue(){const F=FORM,c=player;if(!F.on||!c)return null;const P='P'+(c.gp+1),rem=formRem(c),n=cars.filter(o=>o.fParked).length;
  if(F.allT>=0)return {t:'全部就位',sub:'五盞紅燈即將亮起',k:'ok'};
  if(c.fParked||(c.fGlide&&Math.abs(rem)<FORM_PARK_S+0.5))return {t:'已停妥',sub:`${P} · 等待其他車就位（${n}/${cars.length}）`,k:'ok'};
  if(c.fGlide||c.fa==='park')return {t:`電腦停進 ${P} 發車格`,d:rem,k:''};
  if(F.wrong>=0){const ah=rem>0;return {t:`這不是你的格子（P${F.wrong+1}）`,sub:`你的 ${P} 在${ah?'前方':'後方'} ${Math.round(Math.abs(rem))} m${ah?'':' · 按住煞車往後退'}`,k:'bad'}}
  if(F.cue==='back')return {t:'停太前了 · 請往後一點',sub:`超過格子 ${Math.abs(rem).toFixed(1)} m · 按住煞車往後退`,k:'warn'};
  if(F.cue==='fwd')return {t:'請往前一點',sub:`離 ${P} 還差 ${rem.toFixed(1)} m`,k:'warn'};
  if(F.cue==='side')return {t:`請往${c.d>c.col?'右':'左'}一點`,sub:'沒對準格框 · 按住煞車自動對正',k:'warn'};
  if(!c.fa&&rem<-FORM_PARK_S&&rem>-FORM_CREEP)return {t:'開過頭了',sub:`超過 ${P} ${Math.round(-rem)} m · 停下後按住煞車往後退`,k:'warn'};
  if(rem<FORM_CUE&&rem>-FORM_PARK_S)return {t:c.fa?`電腦帶你前往 ${P} 發車格`:`前往 ${P} 發車格`,d:rem,k:''};
  return null}
function formCueShow(force){const el=$('gridCue');if(!el)return;const q=state==='race'&&!paused?formCue():null;
  const key=q?q.t+'|'+(q.d!=null?Math.max(0,Math.round(q.d)):'')+'|'+(q.sub||'')+'|'+q.k:'';if(key===FORM.lastCue&&!force)return;FORM.lastCue=key;
  document.body.classList.toggle('gcOn',!!q);if(!q){if(!el.hidden)show('gridCue',false);return}
  el.className='hud box'+(q.k?' '+q.k:'');$('gcT').textContent=q.t;
  const dEl=$('gcD');if(q.d!=null){dEl.innerHTML='還有 <b>'+Math.max(0,Math.round(q.d))+'</b> m';dEl.hidden=false}else dEl.hidden=true;
  const sEl=$('gcS');sEl.textContent=q.sub||'';sEl.hidden=!q.sub;if(el.hidden)show('gridCue',true)}
$('formTake').onclick=e=>{e.stopPropagation();formTakeover()};
// a tap on the picture or on the driving controls hands the car over; so does a driving key
addEventListener('pointerdown',e=>{if(state!=='race'||paused||touchEdit||!FORM.on||!player||!player.fa)return;const t=e.target;
  if(t&&t.closest&&t.closest('#gl,#tWheel,#tLeft,#tRight,#tBrake,#tThr'))formTakeover()},true);
addEventListener('keydown',e=>{if(e.repeat||state!=='race'||paused||!FORM.on||!player||!player.fa||!$('settings').hidden)return;
  if(e.target&&e.target.closest&&e.target.closest('input,textarea,select'))return;const act=KEYMAP[e.code];
  if(act==='throttle'||act==='brake'||act==='left'||act==='right')formTakeover()},true);

/* ---- grid boxes, the player's slot and the way to it ---- */
// Every grid slot of a full field (gridSlot, state.js) is painted on the road as a white box round the car's place (GBOX:
// hw metres either side of the slot's line, f ahead of the car's centre to b behind it) with the slot number on the road
// just behind it (where a car coming up from behind still sees it with the slot taken), upright for that car. During the formation lap (driven or 電腦帶跑):
//  · the player's box is drawn over in yellow with a light fill, green once the car stands in it (kept until the lights
//    go out); a box the player stopped in by mistake is drawn over in red;
//  · an arrow with 「你的位置 · P8」 floats over the player's slot, bobbing gently: drawn over everything from GM_ARROW_R
//    metres out, never smaller on screen than about 60 px, and faded out over the last metres so it never hides the car;
//  · the banner at the top (formCue) counts down to the slot, the minimap marks it (hud.js) and the racing line becomes a
//    guide line into it (graphics.js).
const GBOX={hw:1.4,f:3.0,b:3.4,t:0.16,tf:0.3,nl:1.5,nw:2.0,ng:0.4};
const GM_ARROW_R=450,GM_FADE0=10,GM_FADE1=34,GM_COL={go:0xffcc1a,ok:0x2fe06a,bad:0xff3b30};
let GM=null;
// a quad on the road between s0..s1 (along) and d0..d1 (across, d0 the left edge): corners through at(), so it follows
// the road's slope and banking; uv = [u0,v0,u1,v1], v1 at the far (s1) end
function gmQuad(g,s0,s1,d0,d1,y,uv){const v=g.p.length/3;for(const [ss,dd] of [[s0,d0],[s1,d0],[s1,d1],[s0,d1]]){const q=at(ss,dd,{});g.p.push(q.x,q.y+y,q.z)}
  if(uv)g.u.push(uv[0],uv[1],uv[0],uv[3],uv[2],uv[3],uv[2],uv[1]);g.i.push(v,v+1,v+2,v,v+2,v+3)}
function gmBox(g,sl,t,tf,y){const {hw,f,b}=GBOX,s=sl.s,d=sl.d;
  gmQuad(g,s-b,s+f,d+hw,d+hw-t,y);gmQuad(g,s-b,s+f,d-hw+t,d-hw,y);gmQuad(g,s+f-tf,s+f,d+hw-t,d-hw+t,y);gmQuad(g,s-b,s-b+t,d+hw-t,d-hw+t,y)}
const gmG=()=>({p:[],u:[],i:[]});
function gmGeo(g){const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.Float32BufferAttribute(g.p,3));if(g.u.length)geo.setAttribute('uv',new THREE.Float32BufferAttribute(g.u,2));geo.setIndex(g.i);geo.computeBoundingSphere();return geo}
const gmLin=h=>new THREE.Color(h).convertSRGBToLinear();
// built with the track (track-scene.js): the white boxes and numbers (static), the overlays and the arrow (set per race)
function buildGridMarks(G,G0){const n=TEAMS.reduce((a,t)=>a+t.nums.length,0),wb=gmG(),nb=gmG(),cols=8,rows=Math.ceil(n/cols),cw=256,ch=182;
  const cv=document.createElement('canvas');cv.width=cols*cw;cv.height=rows*ch;const cx=cv.getContext('2d');cx.fillStyle='#fff';cx.textAlign='center';cx.textBaseline='middle';cx.font='800 168px "Saira Condensed",Arial Narrow,sans-serif';
  for(let k=0;k<n;k++){const sl=gridSlot(k,G0);gmBox(wb,sl,GBOX.t,GBOX.tf,0.066);
    const x=k%cols,y=Math.floor(k/cols),s0=sl.s-GBOX.b-GBOX.ng-GBOX.nl;cx.fillText(String(k+1),x*cw+cw/2,y*ch+ch/2+8,cw-24);
    gmQuad(nb,s0,s0+GBOX.nl,sl.d+GBOX.nw/2,sl.d-GBOX.nw/2,0.067,[x/cols,1-(y+1)/rows,(x+1)/cols,1-y/rows])}
  const tex=new THREE.CanvasTexture(cv);tex.encoding=THREE.sRGBEncoding;tex.anisotropy=Math.min(8,renderer.capabilities.getMaxAnisotropy());
  const paint=new THREE.MeshBasicMaterial({color:0xf0f0f0,side:THREE.DoubleSide});
  G.add(new THREE.Mesh(gmGeo(wb),paint),new THREE.Mesh(gmGeo(nb),new THREE.MeshBasicMaterial({map:tex,transparent:true,alphaTest:0.3,depthWrite:false,side:THREE.DoubleSide})));
  // the overlays: their geometry is made per race (gridMarkRace); not merged with the static scenery (frustumCulled off)
  const mk=(op,ord)=>{const m=new THREE.Mesh(new THREE.BufferGeometry(),new THREE.MeshBasicMaterial({color:gmLin(GM_COL.go),transparent:true,opacity:op,depthWrite:false,side:THREE.DoubleSide,polygonOffset:true,polygonOffsetFactor:-3,polygonOffsetUnits:-3}));
    m.visible=false;m.frustumCulled=false;m.renderOrder=ord;G.add(m);return m};
  const acv=document.createElement('canvas');acv.width=512;acv.height=330;const atex=new THREE.CanvasTexture(acv);atex.encoding=THREE.sRGBEncoding;
  const arrow=new THREE.Sprite(new THREE.SpriteMaterial({map:atex,transparent:true,depthTest:false,depthWrite:false,fog:false}));arrow.center.set(0.5,0);arrow.renderOrder=12;arrow.visible=false;arrow.frustumCulled=false;G.add(arrow);
  GM={G0,own:mk(1,4),fill:mk(0.2,4),wrong:mk(1,5),wrongK:-1,arrow,acv,atex,gp:-1,keep:false,t:0}}
// per race: the player's box and arrow for its slot (only with a formation lap)
function gridMarkRace(){if(!GM)return;GM.keep=FORM.on&&!!player;GM.wrongK=-1;GM.wrong.visible=false;GM.arrow.visible=false;
  if(!GM.keep){GM.own.visible=GM.fill.visible=false;return}
  const sl=gridSlot(player.gp,GM.G0),b=gmG(),f=gmG();gmBox(b,sl,0.24,0.38,0.072);gmQuad(f,sl.s-GBOX.b,sl.s+GBOX.f,sl.d+GBOX.hw,sl.d-GBOX.hw,0.07);
  GM.own.geometry.dispose();GM.own.geometry=gmGeo(b);GM.fill.geometry.dispose();GM.fill.geometry=gmGeo(f);
  if(GM.gp!==player.gp){GM.gp=player.gp;const c=GM.acv.getContext('2d'),W=512,txt='你的位置 · P'+(player.gp+1);c.clearRect(0,0,W,330);
    c.font='800 66px "Saira Condensed","PingFang TC","Microsoft JhengHei",sans-serif';const tw=Math.min(W-16,c.measureText(txt).width+64),x0=(W-tw)/2;
    c.fillStyle='rgba(11,16,22,.92)';c.strokeStyle='#ffcc1a';c.lineWidth=8;c.beginPath();c.roundRect?c.roundRect(x0,8,tw,124,30):c.rect(x0,8,tw,124);c.fill();c.stroke();
    c.fillStyle='#ffcc1a';c.textAlign='center';c.textBaseline='middle';c.fillText(txt,W/2,72,tw-40);
    c.beginPath();c.moveTo(W/2-92,170);c.lineTo(W/2+92,170);c.lineTo(W/2,322);c.closePath();c.fillStyle='#ffcc1a';c.fill();c.lineWidth=10;c.strokeStyle='rgba(11,16,22,.9)';c.stroke();
    GM.atex.needsUpdate=true}}
const _gmP={},_gmV=new THREE.Vector3();
function gridMarkTick(dt){if(!GM)return;const F=FORM,c=player,keep=GM.keep&&state==='race'&&!!c&&(F.on||raceT<0);
  if(GM.own.visible!==keep){GM.own.visible=GM.fill.visible=keep}
  if(!keep){GM.arrow.visible=false;GM.wrong.visible=false;return}
  GM.t+=dt;const rem=formRem(c),done=!F.on||c.fParked||(c.fGlide&&Math.abs(rem)<FORM_PARK_S+0.5);
  const col=done?GM_COL.ok:GM_COL.go;if(GM.own.userData.col!==col){GM.own.userData.col=col;GM.own.material.color.copy(gmLin(col));GM.fill.material.color.copy(gmLin(col))}
  GM.fill.material.opacity=done?0.24:0.14+0.08*Math.sin(GM.t*4);
  // a box stopped in by mistake: red
  const wk=F.on?F.wrong:-1;if(wk!==GM.wrongK){GM.wrongK=wk;if(wk>=0){const b=gmG();gmBox(b,gridSlot(wk,GM.G0),0.24,0.38,0.073);GM.wrong.geometry.dispose();GM.wrong.geometry=gmGeo(b);GM.wrong.material.color.copy(gmLin(GM_COL.bad))}GM.wrong.visible=wk>=0}
  if(wk>=0)GM.wrong.material.opacity=0.65+0.35*Math.sin(GM.t*7);
  // the arrow over the slot: shown on the way in, faded out over the last metres (kept up while the car stands in a wrong box)
  // (and never right in front of the camera: faded out within 20 m of it)
  let a=0;if(F.on&&!done&&rem<GM_ARROW_R&&rem>-FORM_CREEP){a=sstep(GM_FADE0,GM_FADE1,Math.abs(rem));if(wk>=0)a=Math.max(a,0.85)}
  const sl=gridSlot(c.gp,GM.G0);at(sl.s,sl.d,_gmP);const y=_gmP.y+1.9+0.28*Math.sin(GM.t*2.6),dist=camera.position.distanceTo(_gmV.set(_gmP.x,y,_gmP.z));a*=sstep(8,20,dist);
  GM.arrow.visible=a>0.01;if(!GM.arrow.visible)return;
  GM.arrow.position.set(_gmP.x,y,_gmP.z);const H=Math.max(2.3,dist*0.085);GM.arrow.scale.set(H*512/330,H,1);GM.arrow.material.opacity=a}
