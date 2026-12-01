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
let vsyncMs=1000/60,lastRaf=0,capPhase=0;const rafGaps=[];
// performance counters for the optional on-screen panel (Settings · 顯示效能資訊)
const PERF={fps:0,ms:0,stepsPerSec:0,calls:0,tris:0,ratio:1,_n:0,_t:0,_steps:0,_ms:0};
// dynamic resolution: when frames come slower than the target for a while, the render scale drops in 10% steps (never
// below half of the quality's own scale); when there is room again it climbs back. Only while racing.
let dynScale=1,dynSlow=0,dynFast=0,dynT=0;
function dynResolution(frameMs,dt){const cap=+settings.assist.fps||0,target=cap?1000/cap:Math.max(16.67,vsyncMs);dynT+=dt;
  if(frameMs>target*1.2)dynSlow+=dt;else dynSlow=Math.max(0,dynSlow-dt*0.5);if(frameMs<target*1.06)dynFast+=dt;else dynFast=0;
  if(dynT<1.5)return;
  if(dynSlow>1&&dynScale>0.5){dynScale=Math.max(0.5,+(dynScale-0.1).toFixed(2));applyRenderScale();dynSlow=0;dynFast=0;dynT=0}
  else if(dynFast>4&&dynScale<1){dynScale=Math.min(1,+(dynScale+0.1).toFixed(2));applyRenderScale();dynFast=0;dynT=0}}
function applyRenderScale(){renderer.setPixelRatio(Math.min(devicePixelRatio,gfx().pr)*dynScale);resize();PERF.ratio=renderer.getPixelRatio()}
// one fixed physics step of the race (countdown lights, race clock, player, computer cars, contacts, lap history)
function simStep(h){cars.forEach(c=>{c.px=c.x;c.py=c.y;c.pz=c.z;c.ph=c.h;c.ppitch=c.pitch||0;c.proll=c.roll||0});
  if(state==='results'){updatePlayer(player,h);cars.forEach(c=>{if(!c.me)updateAI(c,h)});raceT+=h;return}
  if(raceT<0){lightsT+=h;const n=Math.min(5,Math.floor(lightsT));if(n!==lightsOn){lightsOn=n;[...$('startl').children].forEach((e,k)=>e.classList.toggle('on',k<n));gantryLamps.forEach((m,k)=>m.color.setHex(k<n?0xff2a2a:0x2a0608))}
    if(player.v>2&&!player.penalty){player.penalty=5;radio('偷跑！5 秒罰時','jump',99)}
    if(lightsT>5+goT){raceT=0;lightsOn=0;[...$('startl').children].forEach(e=>e.classList.remove('on'));gantryLamps.forEach(m=>m.color.setHex(0x2a0608));show('startl',false);radio('燈號熄滅，衝！','go',99)}}
  else raceT+=h;
  updatePlayer(player,h);if(raceT>=0||opts.mode!=='race'){for(const c of cars)if(!c.me)updateAI(c,h);collide()}
  if(raceT>0)cars.forEach(record)}
function runPhysics(dt,frozen){physAcc+=Math.min(dt,0.25);let steps=0;
  while(physAcc>=PHYS_DT&&steps<PHYS_MAX){if(!frozen)simStep(PHYS_DT);physAcc-=PHYS_DT;steps++}
  if(physAcc>PHYS_DT*3)physAcc=PHYS_DT*3; // a single slow frame is caught up over the next frames; a longer stall is dropped, never chased
  physAlpha=frozen?1:physAcc/PHYS_DT;PERF._steps+=frozen?0:steps}
function perfTick(now,frameMs){PERF._n++;PERF._ms+=frameMs;if(now-PERF._t<500)return;const sec=(now-PERF._t)/1000;
  PERF.fps=PERF._n/sec;PERF.ms=PERF._ms/Math.max(1,PERF._n);PERF.stepsPerSec=PERF._steps/sec;PERF._n=0;PERF._ms=0;PERF._steps=0;PERF._t=now;
  const el=$('perfHud');if(settings.assist.perf&&(state==='race'||state==='results')){el.hidden=false;el.textContent=`${PERF.fps.toFixed(0)} FPS · ${PERF.ms.toFixed(1)} ms · 物理 ${PERF.stepsPerSec.toFixed(0)} 步/秒\n繪製 ${PERF.calls} 次 · ${(PERF.tris/1000).toFixed(0)}k 三角形 · 解析度 ${PERF.ratio.toFixed(2)}x`}else if(!el.hidden)el.hidden=true}
function frame(now){requestAnimationFrame(frame);
  {const g=now-lastRaf;lastRaf=now;if(g>2&&g<100){rafGaps.push(g);if(rafGaps.length>48)rafGaps.shift();if(rafGaps.length>=6){const q=[...rafGaps].sort((x,y)=>x-y),m=q[Math.floor(q.length*0.4)];vsyncMs=[1000/120,1000/90,1000/60,1000/30].find(v=>Math.abs(m-v)<v*0.15)||m}}}
  {const cap=+settings.assist.fps||0;if(cap){const every=Math.max(1,Math.round(1000/cap/vsyncMs));if(++capPhase<every)return;capPhase=0}}
  {const d=now-fpsL;fpsL=now;if(d>0&&d<2000)fpsAvg+=(1000/d-fpsAvg)*0.08;if(now-fpsShown>500){fpsShown=now;if(!$('settings').hidden)$('setStat').textContent=Math.round(fpsAvg)+' FPS | '+gfx().name}}sunFollow();updateLine();if(state==='menu'||state==='tracks')tickAudio(); /* the track screen must keep updating too, or the last preview note keeps sounding */{const th=state!=='race'&&!touchEdit,te=$('tyreHud');if(te.hidden!==th)te.hidden=th}{const h=state==='race'||state==='results'||!$('menu').hidden||!$('settings').hidden||document.body.classList.contains('compact'),e=$('verTag');if(e.hidden!==h)e.hidden=h}
  const frameMs=Math.min(250,now-last);let dt=Math.min(0.05,Math.max(0.0005,frameMs/1000));last=now; /* two frames with the same timestamp must not divide by zero */
  perfTick(now,frameMs);if(state==='race'&&!paused)dynResolution(frameMs,dt);
  tickToast(dt);applyCamClass();{const cd=state==='race'&&raceT<0;if(document.body.classList.contains('countdown')!==cd)document.body.classList.toggle('countdown',cd)}if(now-menuDragT>2500)menuAng+=dt;if(state!=='menu'&&camera.view&&camera.view.enabled)camera.clearViewOffset();mflowTick();
  if(state==='menu'){if(menuCar){const b=menuCar.base;const r=7.5*(innerWidth<innerHeight?2.4:1),a=menuAng*0.35+menuYaw;
    if(document.body.classList.contains('mflow')&&mstep===1){const w=innerWidth,h=innerHeight;camera.setViewOffset(w,h,0,h*0.05,w,h)}else if(camera.view&&camera.view.enabled)camera.clearViewOffset();
    camera.position.set(b.x+Math.cos(a)*r,b.y+2.0+Math.sin(a*0.7)*0.4,b.z+Math.sin(a)*r);camera.up.set(0,1,0);camera.near=0.3;camera.lookAt(b.x,b.y+0.5,b.z);camera.fov=40;camera.updateProjectionMatrix();setAero(menuCar,(Math.sin(a*1.3)+1)/2)}draw();return}
  if(state==='tracks'){const a=menuAng*0.06,r=RAD*1.05+250;camera.position.set(CX+Math.cos(a)*r,HAVG+RAD*0.75+250,CZ+Math.sin(a)*r);camera.up.set(0,1,0);camera.near=0.3;camera.lookAt(CX,HAVG,CZ);camera.fov=45;camera.updateProjectionMatrix();draw();return}
  if(state==='race'&&!paused){
    runPhysics(frameMs/1000,!!(tut&&tut.frz));
    if(endTimer>0){endTimer-=dt;if(endTimer<=0)showResults()}
    syncModels(dt);updateCamera(dt);updateHUD(dt);tickRadio(dt);tickWheel(dt);tickTouchGuard(dt);tickAudio();tickSmoke(dt);tickFlame(dt);tickLaunchUI();if(tut)tutTick(dt);
  }else if(state==='results'&&player){runPhysics(frameMs/1000,false);syncModels(dt);updateCamera(dt);tickAudio()}
  else tickAudio();
  draw()}
function draw(){renderer.render(scene,camera);PERF.calls=renderer.info.render.calls;PERF.tris=renderer.info.render.triangles}

/* ================= BOOT ================= */
renderTyrePick();renderStats();renderSetupSummary();ensureTrack();buildMenuCar();drawDz();applyGfx();applySteerMode();PERF.ratio=renderer.getPixelRatio();
if(ls.get('grid26.tutNoAsk')!=='1')show('tutAsk',true);
document.querySelectorAll('.ver').forEach(e=>e.textContent='(v '+VERSION+')');
requestAnimationFrame(frame);
