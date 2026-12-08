'use strict';
/* Grid 2026 — 過場：畫面切換、選單淡入滑入、載入遮罩 */
/* ================= TRANSITIONS ================= */
// Every transition runs on the frame clock (the real time between frames, at most 0.25 s a frame), so it takes the same
// time at 30, 45, 60 or 120 FPS, and every move is eased (ease-in-out cubic) from wherever it is at that moment, so an
// interruption carries on smoothly instead of restarting.
//  · UI channels: an element's opacity and translate (never its size or place in the layout); will-change is set only
//    while a channel moves (on an ancestor of the frosted panels it would break their blur, see style.css)
//  · screen changes cross-fade through a snapshot: right after the frame is drawn, the picture is copied on the GPU into
//    a texture, the scene underneath is switched, and the copy, laid over the new scene, fades out. There is never a
//    black or empty frame in between. A new cross-fade during one copies the half-faded picture, so it stays continuous.
//  · team → tracks (0.6 s): the menu fades and slides out, the camera eases back from the car while the orbit eases to a
//    halt (0 – 0.3 s), then the garage cross-fades into the selected track seen from the air (track-preview.js; the drone
//    climbs into place) while the track screen fades in (to 0.6 s)
//  · tracks → team (0.45 s): the track view cross-fades into the garage orbit (no intro), the camera eases in from a
//    little way back, the menu fades and slides in
//  · tracks → race: the menu fades, the drone turns to the start line and comes down towards it, the loading veil covers
//    the second half of that, the race is set up behind it (on the track already built for the preview) and shown when ready
//  · start of a race, and back to the team screen after a race: a loading veil (spinner, short note) fades in, the work
//    is done one piece per frame behind it (garage released, track, cars, shader compile, first upload, first frame),
//    then the veil fades out on a finished picture: no model ever appears piece by piece
//  · phone steps 1 ⇄ 2: like team ⇄ tracks; steps 0 ⇄ 1: the menu fades out and in (step 1 the first time: the intro)
//  · static garage (選車展示動畫 off) or reduced motion: every transition is a plain 0.2 s fade
// The easing helpers and the critically damped springs below are shared by garage.js and crew.js.

// ---- easing and springs ----
const ezIO3=x=>{x=x<0?0:x>1?1:x;return x<0.5?4*x*x*x:1-(-2*x+2)*(-2*x+2)*(-2*x+2)/2};
// critically damped springs, solved exactly for a target that moves in a straight line during the frame, so the result
// does not depend on the frame rate; S holds n values with their velocities and last targets
function sprMake(n){return {x:new Float64Array(n),v:new Float64Array(n),p:new Float64Array(n)}}
function sprSnap(S,k,val){S.x[k]=val;S.v[k]=0;S.p[k]=val}
function sprStep(S,k,T,w,dt){if(!(dt>0)){S.p[k]=T;return S.x[k]}const a=S.p[k],b=(T-a)/dt;S.p[k]=T;
  const y0=S.x[k]-(a-2*b/w),yv=S.v[k]-b,j=yv+w*y0,e=Math.exp(-w*dt);
  S.x[k]=T-2*b/w+(y0+j*dt)*e;S.v[k]=b+(yv-w*j*dt)*e;return S.x[k]}

// ---- UI channels ----
const FL={frameT:0,inTick:false,list:[],ch:{},anim:0,nav:false,seq:null,steps:null,stepI:0,stepsDone:null,pend:null,mstepAttr:null,val:[],hold:false};
// time since the last frame's transition step (0 while that step runs): an animation asked for between two frames starts then
function flSince(){return FL.inTick||!FL.frameT?0:Math.min(0.25,Math.max(0,(performance.now()-FL.frameT)/1000))}
function flChan(name,els,tf){const c={name,els,tf:!!tf,o:1,x:0,y:0,fo:1,fx:0,fy:0,to:1,tx:0,ty:0,t:0,d:1,on:false,done:null};FL.ch[name]=c;FL.list.push(c);return c}
function flWrite(c){const o=c.o,os=o>=0.9995?'':o<=0.0005?'0':o.toFixed(4),tr=c.tf&&(Math.abs(c.x)>0.01||Math.abs(c.y)>0.01)?'translate3d('+c.x.toFixed(2)+'px,'+c.y.toFixed(2)+'px,0)':'';
  for(let i=0;i<c.els.length;i++){const s=c.els[i].style;if(s.opacity!==os)s.opacity=os;if(c.tf&&s.transform!==tr)s.transform=tr}}
function flWill(c,on){const v=on?(c.tf?'opacity,transform':'opacity'):'';for(let i=0;i<c.els.length;i++)c.els[i].style.willChange=v}
// ease channel c from where it is now to opacity o and offset (x, y) in d seconds, after a delay
// (it counts from the moment it is asked for: the next frame advances it by the time since then, not by a whole frame)
function flAnim(c,o,x,y,d,delay,done){c.fo=c.o;c.fx=c.x;c.fy=c.y;c.to=o;c.tx=x||0;c.ty=y||0;c.t=-(delay||0)-flSince();c.d=Math.max(1e-3,d);c.done=done||null;
  if(!c.on){c.on=true;FL.anim++;flWill(c,true)}}
function flSet(c,o,x,y){if(c.on){c.on=false;FL.anim--;flWill(c,false);c.done=null}c.o=o;c.x=x||0;c.y=y||0;flWrite(c)}
function flChanTick(dt){for(let i=0;i<FL.list.length;i++){const c=FL.list[i];if(!c.on)continue;c.t+=dt;if(c.t<0)continue;
  const k=ezIO3(c.t/c.d);c.o=c.fo+(c.to-c.fo)*k;c.x=c.fx+(c.tx-c.fx)*k;c.y=c.fy+(c.ty-c.fy)*k;flWrite(c);
  if(c.t>=c.d){c.on=false;FL.anim--;flWill(c,false);const f=c.done;c.done=null;if(f)f()}}}
// a plain number eased the same way (camera dolly, orbit hold)
function flVal(get,set,to,d,delay){const v={get,set,from:get(),to,t:-(delay||0)-flSince(),d:Math.max(1e-3,d)};for(let i=0;i<FL.val.length;i++)if(FL.val[i].set===set){FL.val[i]=v;return}FL.val.push(v)}
function flValTick(dt){for(let i=FL.val.length-1;i>=0;i--){const v=FL.val[i];v.t+=dt;if(v.t<0)continue;const k=ezIO3(v.t/v.d);v.set(v.from+(v.to-v.from)*k);if(k>=1)FL.val.splice(i,1)}}
const flowAnimating=()=>FL.anim>0||!!FL.seq||!!FL.pend||FL.val.length>0;
const flowMotion=()=>garMotion();

// the snapshot for cross-fades: right after a frame is drawn it is copied into a texture on the GPU (copyTexImage2D:
// nothing is read back to the CPU, so the frame never waits for the GPU), then laid over the next frames as a
// full-screen quad that fades out. The texture is made again only when the canvas size changes.
const flSnap={tex:null,w:0,h:0,sz:new THREE.Vector2(),at:new THREE.Vector2(0,0),scene:new THREE.Scene(),cam:new THREE.OrthographicCamera(-1,1,1,-1,-1,1),
  mat:new THREE.MeshBasicMaterial({transparent:true,depthTest:false,depthWrite:false,toneMapped:false}),shown:false};
{const q=new THREE.Mesh(new THREE.PlaneGeometry(2,2),flSnap.mat);q.frustumCulled=false;flSnap.scene.add(q);flSnap.scene.matrixAutoUpdate=false;q.matrixAutoUpdate=false}
function flSnapSize(){const S=flSnap,z=renderer.getDrawingBufferSize(S.sz),w=Math.max(1,Math.floor(z.x)),h=Math.max(1,Math.floor(z.y));
  if(S.tex&&S.w===w&&S.h===h)return;if(S.tex)S.tex.dispose();
  const t=new THREE.DataTexture(null,w,h,THREE.RGBFormat);t.minFilter=t.magFilter=THREE.NearestFilter;t.generateMipmaps=false;t.encoding=THREE.sRGBEncoding;
  S.tex=t;S.w=w;S.h=h;S.mat.map=t;S.mat.needsUpdate=true}
// lay the fading snapshot over the frame that was just drawn
function flSnapDraw(){const S=flSnap,c=FL.ch.snap;if(!S.shown||!S.tex||c.o<=0.002)return;S.mat.opacity=c.o;
  const ac=renderer.autoClear,sh=renderer.shadowMap.autoUpdate;renderer.autoClear=false;renderer.shadowMap.autoUpdate=false;
  renderer.render(S.scene,S.cam);renderer.autoClear=ac;renderer.shadowMap.autoUpdate=sh}

flChan('menu',[$('menu')]);flChan('mL',[],true);flChan('mR',[],true);flChan('mB',[],true);flChan('nav',[$('mNav')],true);
flChan('tracks',[$('trackScreen')]);flChan('results',[$('results')]);flChan('pause',[$('pause')]);flChan('skip',[$('garSkip')]);
flChan('veil',[$('veil')]);flChan('snap',[]);flSet(FL.ch.skip,0);flSet(FL.ch.snap,0);
// which menu parts slide from where: wide screens = the two columns; phone team step = top-left, top-right, bottom row
const FL_SEL={};const flQ=s=>FL_SEL[s]||(FL_SEL[s]=document.querySelector(s));
function flMenuParts(){const C=FL.ch,compact=document.body.classList.contains('compact'),step1=compact&&document.body.classList.contains('mflow')&&mstep===1;
  const L=step1?[flQ('#menu .topbar'),flQ('#mTeam')]:[flQ('#menu .menuMain')],R=step1?[flQ('#carCtl')]:compact?[]:[flQ('#menu .side')],B=step1?[flQ('#menu .teams')]:[];
  [['mL',L],['mR',R],['mB',B]].forEach(([n,els])=>{const c=C[n];els=els.filter(Boolean);if(c.els.length===els.length&&c.els.every((e,i)=>e===els[i]))return;
    flSet(c,c.o,0,0);c.els.forEach(e=>{e.style.transform='';e.style.opacity='';e.style.willChange=''});c.els=els;flWrite(c)})}
// menu out / in (opacity on the whole menu, a short slide on its parts)
function flMenuOut(d,delay){const C=FL.ch,m=flowMotion();flMenuParts();flAnim(C.menu,0,0,0,d,delay);
  if(m){flAnim(C.mL,1,-22,0,d,delay);flAnim(C.mR,1,22,0,d,delay);flAnim(C.mB,1,0,18,d,delay)}}
function flMenuHide(){const C=FL.ch,m=flowMotion();flMenuParts();flSet(C.menu,0);flSet(C.mL,1,m?-28:0,0);flSet(C.mR,1,m?28:0,0);flSet(C.mB,1,0,m?22:0)}
function flMenuIn(d,delay){const C=FL.ch;flMenuParts();if(!flowMotion()){flSet(C.mL,1);flSet(C.mR,1);flSet(C.mB,1)}
  flAnim(C.menu,1,0,0,d,delay,()=>garFrostReset());flAnim(C.mL,1,0,0,d,delay);flAnim(C.mR,1,0,0,d,delay);flAnim(C.mB,1,0,0,d,delay)}
function flMenuReset(){const C=FL.ch;['menu','mL','mR','mB'].forEach(n=>flSet(C[n],1,0,0))}

// ---- timeline and loader steps ----
function flSeq(list){FL.seq={t:-flSince(),i:0,list:list.sort((a,b)=>a[0]-b[0])}}
function flSeqTick(dt){const S=FL.seq;if(!S)return;S.t+=dt;while(FL.seq===S&&S.i<S.list.length&&S.list[S.i][0]<=S.t){const f=S.list[S.i++][1];f()}if(FL.seq===S&&S.i>=S.list.length)FL.seq=null}
// cross-fade: after this frame is drawn the canvas is copied (folding in a copy that is still fading), the change is
// made under the copy, and the copy fades out over `fade` seconds
function flowCrossfade(fn,fade){if(FL.pend){FL.pend.fn=fn;return}FL.pend={fn,fade:fade||0.2}}
// called at the end of every drawn frame: the fading snapshot goes on top, then a cross-fade asked for since the last
// frame copies the finished picture (a snapshot still fading is part of it, so a cross-fade during one stays continuous)
function flowAfterDraw(){flSnapDraw();const P=FL.pend;if(!P)return;FL.pend=null;const c=FL.ch.snap,S=flSnap;
  let ok=false;try{flSnapSize();renderer.copyFramebufferToTexture(S.at,S.tex);ok=true}catch(e){}
  S.shown=ok;flSet(c,ok?1:0);P.fn();if(ok)flAnim(c,0,0,0,P.fade,0,()=>{S.shown=false})}
// the loading veil: fades in, then runs one step per frame (a step returning false runs again next frame), then fades out
// (delay / dur: when the veil starts and how long it takes to cover, e.g. after the track screen's descent has begun)
// a step can carry a label (flLbl) shown under the bar while it runs
const flLbl=(t,f)=>{f.lbl=t;return f};
function flProg(i,n,lbl){const p=$('veilP'),w=(n?Math.round(i/n*100):0)+'%';if(p.style.width!==w)p.style.width=w;if(lbl!=null&&$('veilS').textContent!==lbl)$('veilS').textContent=lbl}
function flLoad(text,steps,done,delay,dur){const v=FL.ch.veil,m=flowMotion();$('veilT').textContent=text;FL.nav=true;flProg(0,1,'');
  if($('veil').hidden){flSet(v,0);$('veil').hidden=false}
  FL.steps=null;flAnim(v,1,0,0,dur||(m?0.22:0.2),delay||0,()=>{FL.steps=steps;FL.stepI=0;FL.stepsDone=done})}
function flVeilOut(after){const v=FL.ch.veil;flAnim(v,0,0,0,flowMotion()?0.35:0.2,0,()=>{$('veil').hidden=true;after&&after()})}
function flStepTick(){if(!FL.steps)return;const v=FL.ch.veil;if(v.on||v.o<1)return;
  const s=FL.steps[FL.stepI];if(s.lbl)flProg(FL.stepI,FL.steps.length,s.lbl);let r=true;try{r=s()}catch(e){console.error(e)}
  if(r!==false)FL.stepI++;flProg(FL.stepI,FL.steps.length);if(FL.stepI>=FL.steps.length){FL.steps=null;const d=FL.stepsDone;FL.stepsDone=null;d&&d()}}
// the scene is not drawn while the veil covers it completely (the frame goes to the loading work instead)
const flowCovered=()=>!$('veil').hidden&&FL.ch.veil.o>=1&&!FL.ch.veil.on;

// ---- called by the main loop ----
function flowTick(dt){FL.inTick=true;flChanTick(dt);flValTick(dt);flSeqTick(dt);flStepTick();FL.inTick=false;FL.frameT=performance.now()}

// ---- garage intro UI (garage.js): 0 = menu off screen, 1 = skip hint in, 2 = hint out + menu in, 3 = all in now ----
// late: how far past the stage's moment the intro clock already is (so the fade starts on time at any frame rate)
function flowIntroUI(G,stage,late){const C=FL.ch,b=document.body,k=-Math.max(0,Math.min(0.1,late||0));
  if(stage===0){flMenuHide();flSet(C.nav,0,0,flowMotion()?18:0);flSet(C.skip,0);b.classList.add('garIntro')}
  else if(stage===1)flAnim(C.skip,1,0,0,0.25,k);
  else{flAnim(C.skip,0,0,0,stage===2?0.25:0.2,k);b.classList.remove('garIntro');const d=stage===2?0.4:0.2;
    flMenuIn(d,k);flAnim(C.nav,1,0,0,d,k)}}

// ---- screen changes ----
const flScreens=['menu','trackScreen','pause','results'];
function flShowOnly(keep){flScreens.forEach(s=>{if(keep.indexOf(s)<0&&!$(s).hidden)$(s).hidden=true});keep.forEach(s=>{if($(s).hidden)$(s).hidden=false})}
// team screen → track screen
function flowToTracks(){if(FL.nav)return;audioSilence();
  const C=FL.ch,G=GRG,m=flowMotion(),fromMenu=state==='menu'&&G&&G.ready;
  renderTrackDetail();flSet(C.tracks,0);if(C.skip.o>0||C.skip.on)flAnim(C.skip,0,0,0,0.15); // the intro's skip hint never follows onto the track screen
  if(!fromMenu){ // from the results screen (or with no garage): the race view cross-fades into the track view
    FL.nav=true;['results','pause'].forEach(n=>{if(!$(n).hidden)flAnim(C[n],0,0,0,m?0.25:0.2)});
    flowCrossfade(()=>{clearRace();if(GRG)garageLeave();state='tracks';mstep=2;ensureTrack();tpPrepare();tpEnter();$('trackScreen').hidden=false;flAnim(C.tracks,1,0,0,m?0.35:0.2,0,()=>{flShowOnly(['trackScreen']);flSet(C.results,1);flSet(C.pause,1);FL.nav=false})},m?0.35:0.2);return}
  FL.nav=true;FL.mstepAttr='1 2';mflowSig='';$('trackScreen').hidden=false;tpPrepare();
  const end=()=>{flShowOnly(['trackScreen']);flMenuReset();FL.mstepAttr=null;mflowSig='';FL.nav=false};
  if(!m){flMenuOut(0.2,0);flAnim(C.tracks,1,0,0,0.2);flowCrossfade(()=>{state='tracks';mstep=2;mflowSig='';tpEnter()},0.2);flSeq([[0.2,end]]);return}
  flMenuOut(0.25,0);
  // the camera eases back and the orbit eases to a halt, so the picture is at rest when it is handed to the cross-fade
  flVal(()=>G.dolly,v=>{G.dolly=v},1,0.3);flVal(()=>G.hold,v=>{G.hold=v},1,0.3);
  flAnim(C.tracks,1,0,0,0.48,0.12);
  flSeq([[0.3,()=>flowCrossfade(()=>{state='tracks';mstep=2;mflowSig='';tpEnter()},0.3)],[0.6,end]])}
// back to the team screen: from the track screen the garage is still there (cross-fade); from anywhere else
// (results, pause, the tutorial, or no garage) the garage is built behind the veil. The intro never replays.
function flowToTeams(fromTracks){if(FL.nav)return;audioSilence();const C=FL.ch,m=flowMotion();
  const G=GRG,ready=state==='tracks'&&G&&G.ready&&G.lv===gfx().lv&&fromTracks;
  if(ready){FL.nav=true;FL.mstepAttr='1 2';mflowSig='';
    flAnim(C.tracks,0,0,0,m?0.35:0.2);
    flowCrossfade(()=>{tpLeave(false);state='menu';mstep=1;mflowSig='';flMenuHide();$('menu').hidden=false;
      G.hold=0;garageEnter({intro:false,dolly:m?0.35:0});if(m)flVal(()=>G.dolly,v=>{G.dolly=v},0,0.45);
      flMenuIn(m?0.35:0.2,m?0.1:0)},m?0.35:0.2);
    flSeq([[m?0.5:0.22,()=>{flShowOnly(['menu']);flSet(C.tracks,1);FL.mstepAttr=null;mflowSig='';FL.nav=false}]]);return}
  flLoad('載入車庫…',[
    ()=>{tpLeave(false);clearRace();state='menu';mstep=1;mflowSig='';flShowOnly(['menu']);flMenuReset();flSet(C.tracks,1);flSet(C.results,1);flSet(C.pause,1)},
    flLbl('車庫',()=>{if(GRG&&GRG.lv!==gfx().lv)garageLeave();if(!GRG)GRG=garBuild()}),
    ()=>garBuildStep(GRG),
    flLbl('賽道預覽',()=>{ensureTrack()}),
    ()=>{garageEnter({intro:false})}],()=>flVeilOut(()=>{FL.nav=false}))} // the intro plays only when the game opens
// a quality change on the team screen: the garage is rebuilt behind the veil (no intro)
function flowGarageRebuild(){if(FL.nav||FL.steps)return;const G=GRG;
  flLoad('套用畫質…',[flLbl('車庫',()=>{garageLeave();GRG=garBuild()}),()=>garBuildStep(GRG),()=>{garageEnter({intro:false})}],()=>flVeilOut(()=>{FL.nav=false}))}
// phone steps 0 ⇄ 1 (driver name ⇄ team): the menu fades out, the step changes, the menu fades back in (or, the first
// time the team step opens, the garage intro takes over and brings the menu in itself)
function flowStep(to){if(FL.nav||mstep===to)return;FL.nav=true;const C=FL.ch,d=flowMotion()?0.2:0.1;
  flMenuOut(d,0);flAnim(C.nav,0,0,0,d);
  flSeq([[d,()=>{mstep=to;if(to===0)audioSilence();mflowSig='';mflowTick();garFrostReset();
    const G=GRG,intro=to===1&&G&&G.intro&&G.intro.ui===0&&flowMotion();
    if(intro){FL.nav=false;return}
    flMenuHide();if(!flowMotion())flSet(C.menu,0);flMenuIn(d,0);flAnim(C.nav,1,0,0,d);flSeq([[d,()=>{FL.nav=false}]])}]])}
// start a race (go, again, restart, track change in the pause menu, tutorial): everything is loaded behind the veil;
// `after` runs once the race is set up, before its first frame
function flowRace(after){if(FL.nav)return;audioSilence();const C=FL.ch,list=raceCarList(),m=flowMotion();
  FL.hold=true;let delay=0,dur=m?0.22:0.2;
  // from the track screen: the menu fades and the drone heads down to the start line; the veil covers the second half
  if(state==='tracks'&&TP.on){flAnim(C.tracks,0,0,0,m?0.3:0.2);if(m&&tpDescend(0.8)){delay=0.42;dur=0.38}}
  const steps=[flLbl('清理場景',()=>{tpLeave(true);garageLeave();carPoolClear()}),flLbl('建立賽道',()=>{ensureTrack();PROFILES=TEAMS.map(buildProfile)})];
  list.forEach((o,k)=>steps.push(flLbl('賽車 '+(k+1)+' / '+list.length,()=>carPoolAdd(o))));
  steps.push(flLbl('排位與起跑',()=>{startRaceNow();flShowOnly([]);flSet(C.tracks,1);flSet(C.results,1);flSet(C.pause,1);flMenuReset();if(after)after()}),
    flLbl('編譯材質',()=>{try{renderer.compile(scene,camera)}catch(e){}}),
    flLbl('第一個畫面',()=>{raceWarmFrame()}));
  flLoad('載入賽道…',steps,()=>flVeilOut(()=>{FL.hold=false;FL.nav=false}),delay,dur)}
const flowHoldRace=()=>FL.hold;
// first start: the veil is up from the first paint; fonts (for the banners), track, compile and upload of the track
// scene, the garage piece by piece, then the veil fades out on the closed garage door
function flowBoot(){const C=FL.ch,t0=performance.now();flSet(C.veil,1);FL.nav=true;$('veilT').textContent='載入中…';flProg(0,1,'');
  try{document.fonts&&document.fonts.load('italic 800 84px "Saira Condensed"')}catch(e){}
  FL.steps=[flLbl('字型',()=>!document.fonts||document.fonts.check('italic 800 84px "Saira Condensed"')||performance.now()-t0>1200),
    flLbl('賽道',()=>{ensureTrack()}),
    flLbl('編譯材質',()=>{tpPrepare();tracksCam();try{renderer.compile(scene,camera);if(TP.lo)renderer.compile(TP.lo.scene,camera)}catch(e){}}), // the track screen's car too
    ()=>{tracksCam();warmRender(scene,camera);tpCarHide()},
    flLbl('車庫',()=>{if(!GRG)GRG=garBuild()}),
    ()=>garBuildStep(GRG),
    ()=>{garageEnter({intro:true})}];
  FL.stepI=0;FL.stepsDone=()=>flVeilOut(()=>{FL.nav=false})}
