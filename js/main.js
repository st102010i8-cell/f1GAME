'use strict';
/* Grid 2026 — 主迴圈與啟動 */
/* ================= LOOP ================= */
let last=performance.now(),menuAng=0;
// ---- frame pacing and fixed-step simulation ----------------------------------------------------------------------
// Physics runs in fixed 1/120 s steps from an accumulator, independent of the frame rate; at most PHYS_MAX steps are
// caught up per drawn frame, so a stall never snowballs into slow motion. The picture is drawn between the last two
// physics states (physAlpha), so the car moves evenly at 30, 45 or 60 FPS alike.
const PHYS_DT=1/120,PHYS_MAX=5;let physAcc=0,physAlpha=1;
// the display refresh interval (40th percentile of recent frame callbacks, snapped to 120 / 90 / 60 / 30 Hz; it stays
// right while some frames are dropped):
// a 30 / 60 FPS cap draws on exactly every n-th refresh instead of a timer that wanders between 2 and 3 refreshes
// (the last 48 gaps live in a fixed ring and are sorted in a second fixed array: nothing is allocated per frame)
let vsyncMs=1000/60,lastRaf=0,capPhase=0,rafN=0,rafI=0;const rafGaps=new Float64Array(48).fill(Infinity),rafSort=new Float64Array(48);
// performance counters for the optional on-screen panel (Settings · 顯示效能資訊), shown on every screen: frame rate,
// average and longest frame (time between frames), main-thread time per frame (JS ms: game logic plus the time spent
// handing the frame to the GPU), a frame-time graph of the last ~4 s with a line at 33 ms, and the number of frames that
// took longer than 33 ms (in the graph window and since the panel was switched on)
const PERF={fps:0,ms:0,max:0,js:0,jsMax:0,stepsPerSec:0,calls:0,tris:0,ratio:1,_n:0,_t:0,_steps:0,_ms:0,_max:0,_js:0,_jsMax:0,
  ring:new Float32Array(240),ringJ:new Float32Array(240),ri:0,spikes:0,on:false,gT:0};
const PERF_SPIKE=34; // ms: a frame slower than 33 ms (with 1 ms for timer jitter at a 30 FPS cap)
// dynamic resolution: when frames come slower than the target (60 FPS, or the FPS cap) for a while, the render scale drops
// in 10% steps (never below half of the quality's own scale); when there is room again it climbs back. While racing, and
// on the track screen's preview, each with its own scale (the preview's is used only on that screen)
let dynScale=1,dynSlow=0,dynFast=0,dynT=0,tpScale=1,dynKey='';
const renderScaleNow=()=>state==='tracks'?tpScale:dynScale;
function dynResolution(frameMs,dt){const key=state==='tracks'?'tp':'race';if(key!==dynKey){dynKey=key;dynSlow=0;dynFast=0;dynT=0}
  const cap=+settings.assist.fps||0,target=cap?1000/cap:Math.max(16.67,vsyncMs);dynT+=dt;
  if(frameMs>target*1.2)dynSlow+=dt;else dynSlow=Math.max(0,dynSlow-dt*0.5);if(frameMs<target*1.06)dynFast+=dt;else dynFast=0;
  if(dynT<1.5)return;let sc=renderScaleNow();
  if(dynSlow>1&&sc>0.5)sc=Math.max(0.5,+(sc-0.1).toFixed(2));else if(dynFast>4&&sc<1)sc=Math.min(1,+(sc+0.1).toFixed(2));else return;
  if(key==='tp')tpScale=sc;else dynScale=sc;applyRenderScale();dynSlow=0;dynFast=0;dynT=0}
function applyRenderScale(){renderer.setPixelRatio(Math.min(devicePixelRatio,gfx().pr)*renderScaleNow());resize();PERF.ratio=renderer.getPixelRatio()}
// the scale belongs to the screen: checked at the start of a frame (before anything is drawn, so a resize never shows
// an empty canvas), e.g. right after the cross-fade into or out of the track screen
function renderScaleCheck(){const want=Math.min(devicePixelRatio,gfx().pr)*renderScaleNow();if(Math.abs(renderer.getPixelRatio()-want)>1e-3)applyRenderScale()}
// one fixed physics step of the race (countdown lights, race clock, player, computer cars, contacts, lap history)
function simStep(h){simT+=h;cars.forEach(c=>{c.px=c.x;c.py=c.y;c.pz=c.z;c.ph=c.h;c.ppitch=c.pitch||0;c.proll=c.roll||0});
  if(state==='results'){if(CORE.java)coreRaceStep(h,false,true);else{updatePlayer(player,h);cars.forEach(c=>{if(!c.me)updateAI(c,h)});aiFlush(h)}raceT+=h;return}
  if(FORM.on){formStep(h);return} // the formation lap (formation.js); the lights start once every car stands in its slot
  if(raceT<0){lightsT+=h;const n=Math.min(5,Math.floor(lightsT));if(n!==lightsOn){lightsOn=n;[...$('startl').children].forEach((e,k)=>e.classList.toggle('on',k<n));gantryLamps.forEach((m,k)=>m.color.setHex(k<n?0xff2a2a:0x2a0608))}
    if(player.v>2&&!player.penalty){player.penalty=5;radio('偷跑！5 秒罰時','jump',99)}
    if(lightsT>5+goT){raceT=0;lightsOn=0;[...$('startl').children].forEach(e=>e.classList.remove('on'));gantryLamps.forEach(m=>m.color.setHex(0x2a0608));show('startl',false);radio('燈號熄滅，衝！','go',99);crowdEvent('go')}}
  else raceT+=h;
  // contacts run on the grid too (only the player's car can move there: a jumped start cannot push into the car ahead)
  const aiGo=raceT>=0||opts.mode!=='race';
  if(CORE.java)coreRaceStep(h,true,aiGo); // contacts, the player's car, the computer cars: Java core (corebridge.js)
  else{contactPredict(h);updatePlayer(player,h);if(aiGo){for(const c of cars)if(!c.me)updateAI(c,h);aiFlush(h)}contactResolve(h)}
  if(raceT>0)cars.forEach(record)}
function runPhysics(dt,frozen){physAcc+=Math.min(dt,0.25);let steps=0;
  while(physAcc>=PHYS_DT&&steps<PHYS_MAX){if(!frozen)simStep(PHYS_DT);physAcc-=PHYS_DT;steps++}
  if(physAcc>PHYS_DT*3)physAcc=PHYS_DT*3; // a single slow frame is caught up over the next frames; a longer stall is dropped, never chased
  physAlpha=frozen?1:physAcc/PHYS_DT;PERF._steps+=frozen?0:steps}
function perfTick(now,frameMs){PERF._n++;PERF._ms+=frameMs;if(frameMs>PERF._max)PERF._max=frameMs;if(now-PERF._t<500)return;const sec=(now-PERF._t)/1000;
  PERF.fps=PERF._n/sec;PERF.ms=PERF._ms/Math.max(1,PERF._n);PERF.max=PERF._max;PERF.js=PERF._js/Math.max(1,PERF._n);PERF.jsMax=PERF._jsMax;PERF.stepsPerSec=PERF._steps/sec;
  PERF._n=0;PERF._ms=0;PERF._max=0;PERF._js=0;PERF._jsMax=0;PERF._steps=0;PERF._t=now;
  const el=$('perfHud'),on=!!settings.assist.perf;if(on!==PERF.on){PERF.on=on;PERF.spikes=0;PERF.ring.fill(0);PERF.ringJ.fill(0)}
  if(on){if(el.hidden)el.hidden=false;let win=0;for(let i=0;i<PERF.ring.length;i++)if(PERF.ring[i]>PERF_SPIKE)win++;
    $('perfTxt').textContent=`${PERF.fps.toFixed(0)} FPS · 平均 ${PERF.ms.toFixed(1)} ms · 最長 ${PERF.max.toFixed(1)} ms\nJS ${PERF.js.toFixed(1)} ms（最長 ${PERF.jsMax.toFixed(1)}）· 超過 33 ms：近 4 秒 ${win} 格 · 累計 ${PERF.spikes} 格\n`+
      (state==='race'||state==='results'?`物理 ${PERF.stepsPerSec.toFixed(0)} 步/秒 · `:'')+`繪製 ${PERF.calls} 次 · ${(PERF.tris/1000).toFixed(0)}k 三角形 · 解析度 ${PERF.ratio.toFixed(2)}x`;
    // its width follows the numbers: once it changes, the panel is fitted on screen again (a saved spot by the edge)
    if(el.offsetWidth!==PERF._w){PERF._w=el.offsetWidth;applyHudLayout()}}
  else if(!el.hidden&&!touchEdit)el.hidden=true} // the layout editor keeps it on show (as a dashed placeholder) while it is off
// after each drawn frame: its time between frames and its main-thread time go into the ring, and the graph is redrawn
// (at most ten times a second, only while the panel is on)
function perfFrame(now,frameMs,jsMs){PERF._js+=jsMs;if(jsMs>PERF._jsMax)PERF._jsMax=jsMs;if(!PERF.on)return;
  const i=PERF.ri;PERF.ring[i]=frameMs;PERF.ringJ[i]=jsMs;PERF.ri=(i+1)%PERF.ring.length;if(frameMs>PERF_SPIKE)PERF.spikes++;
  if(now-PERF.gT<100)return;PERF.gT=now;const cv=$('perfGraph'),c=cv.getContext('2d'),W=cv.width,H=cv.height,n=PERF.ring.length,sx=W/n,sy=H/50;
  c.clearRect(0,0,W,H);c.fillStyle='rgba(232,237,243,.18)';c.fillRect(0,H-16.7*sy,W,1);c.fillStyle='rgba(255,90,90,.85)';c.fillRect(0,H-33*sy,W,2);
  for(let k=0;k<n;k++){const j=(PERF.ri+k)%n,f=PERF.ring[j],js=PERF.ringJ[j];if(!f)continue;const x=k*sx;
    c.fillStyle=f>PERF_SPIKE?'#ff5a5a':'#5fd08a';const h=Math.min(H,f*sy);c.fillRect(x,H-h,Math.max(1,sx-0.5),h);
    c.fillStyle='rgba(242,179,61,.9)';const hj=Math.min(H,js*sy);c.fillRect(x,H-hj,Math.max(1,sx-0.5),Math.max(1,hj*0.08)+1)}}
// a slow orbit over the whole circuit (used at start-up to draw the track once behind the loading veil)
function tracksCam(){const a=menuAng*0.06,r=RAD*1.05+250;camera.position.set(CX+Math.cos(a)*r,HAVG+RAD*0.75+250,CZ+Math.sin(a)*r);camera.up.set(0,1,0);camera.near=0.3;camera.lookAt(CX,HAVG,CZ);camera.fov=45;
  if(camera.view&&camera.view.enabled)camera.clearViewOffset();camera.updateProjectionMatrix()}
// the first race frame, drawn behind the loading veil (uploads every model, texture and the racing line before the veil goes)
function raceWarmFrame(){sunFollow();updateLine();syncModels(0);updateCamera(1/60);updateHUD(0);crowdTick(0);draw()}
// a measured refresh interval snapped to 120 / 90 / 60 / 30 Hz when it is close to one
const VS_HZ=[1000/120,1000/90,1000/60,1000/30];
function vsSnap(m){const H=VS_HZ;for(let i=0;i<4;i++)if(Math.abs(m-H[i])<H[i]*0.15)return H[i];return m}
function frame(now){requestAnimationFrame(frame);
  {const g=now-lastRaf;lastRaf=now;if(g>2&&g<100){rafGaps[rafI]=g;rafI=(rafI+1)%48;if(rafN<48)rafN++;if(rafN>=6){rafSort.set(rafGaps);rafSort.sort();vsyncMs=vsSnap(rafSort[Math.floor(rafN*0.4)])}}}
  {const cap=+settings.assist.fps||0;if(cap){const every=Math.max(1,Math.round(1000/cap/vsyncMs));if(++capPhase<every)return;capPhase=0}}
  const t0=performance.now(),frameMs=Math.min(250,now-last);
  frameBody(now);
  perfFrame(now,frameMs,performance.now()-t0)}
function frameBody(now){
  {const d=now-fpsL;fpsL=now;if(d>0&&d<2000)fpsAvg+=(1000/d-fpsAvg)*0.08;if(now-fpsShown>500){fpsShown=now;if(!$('settings').hidden)$('setStat').textContent=Math.round(fpsAvg)+' FPS | '+gfx().name}}sunFollow();updateLine();if(state==='menu'||state==='tracks')tickAudio(); /* the track screen must keep updating too, or the last preview note keeps sounding */{const th=state!=='race'&&!touchEdit,te=$('tyreHud');if(te.hidden!==th)te.hidden=th}{const h=state==='race'||state==='results'||!$('menu').hidden||!$('settings').hidden||document.body.classList.contains('compact'),e=$('verTag');if(e.hidden!==h)e.hidden=h}
  const frameMs=Math.min(250,now-last);let dt=Math.min(0.05,Math.max(0.0005,frameMs/1000));last=now; /* two frames with the same timestamp must not divide by zero */
  const hold=flowHoldRace();
  perfTick(now,frameMs);renderScaleCheck();if(state==='race'&&!paused&&!hold||state==='tracks'&&tpSteady()&&!flowAnimating())dynResolution(frameMs,dt);
  tickToast(dt);applyCamClass();{const cd=state==='race'&&raceT<0;if(document.body.classList.contains('countdown')!==cd)document.body.classList.toggle('countdown',cd)}if(now-menuDragT>2500)menuAng+=dt;if(state!=='menu'&&camera.view&&camera.view.enabled)camera.clearViewOffset();mflowTick();guideTick(frameMs/1000);
  // transitions and the stat bars run on the real frame time (at most 0.25 s a frame)
  const uiDt=frameMs/1000;flowTick(uiDt);tickStats(uiDt);tdStatsTick(uiDt);tdOutlineTick(uiDt);
  if(flowCovered())return; // loading behind the veil: nothing is drawn, the frame goes to the loading work
  if(state==='menu'){garageTick();garageDraw()} // the team screen draws its own garage scene (garage.js)
  else if(state==='tracks'){tpTick(uiDt);tpDraw();tpFrost(now)} // the selected track from the air (track-preview.js)
  else if(state==='race'&&!paused&&hold){syncModels(dt);updateCamera(dt);updateHUD(dt);crowdTick(dt);draw()} // the veil is fading out: the race starts once it is gone
  else{
    if(state==='race'&&!paused){
      runPhysics(frameMs/1000,!!(tut&&tut.frz));
      if(endTimer>0){endTimer-=dt;if(endTimer<=0)showResults()}
      syncModels(dt);updateCamera(dt);gridMarkTick(dt);crowdTick(dt);updateHUD(dt);tickRadio(dt);tickWheel(dt);tickTouchGuard(dt);tickAudio();tickSmoke(dt);tickFlame(dt);tickLaunchUI();if(tut)tutTick(dt);
    }else if(state==='results'&&player){runPhysics(frameMs/1000,false);syncModels(dt);updateCamera(dt);crowdTick(dt);tickAudio()}
    else tickAudio();
    draw()}
  flowAfterDraw()}
function draw(){renderer.render(scene,camera);PERF.calls=renderer.info.render.calls;PERF.tris=renderer.info.render.triangles}

/* ================= BOOT ================= */
// the loading veil is up from the first paint; flow.js builds the track and the garage behind it (one piece per frame),
// compiles every shader and uploads every texture, then fades the veil out on the closed garage door
renderTyrePick();renderStats();renderSetupSummary();drawDz();applyGfx();applySteerMode();PERF.ratio=renderer.getPixelRatio();
if(ls.get('grid26.tutNoAsk')!=='1')show('tutAsk',true);
document.querySelectorAll('.ver').forEach(e=>e.textContent='(v '+VERSION+')');
flowBoot();
requestAnimationFrame(frame);
