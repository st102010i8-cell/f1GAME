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
// Contacts work all the way (the same rectangle contacts as the race, see ai.js): no car passes through another.
const FORM={on:false,mode:'skip',t:0,allT:-1,prof:null,byGp:[],parkT:-1,stallT:0,stuckT:0,otWarn:false,otT:0,wrong:-1,cue:'',stMsg:'',stWarn:false,lastSt:'',lastCue:''};
// FORM_PARK_S / _D: how far along / across from the slot the player's car may stop and still count as in it (it is then
// lined up exactly); FORM_STOP_V: slow enough to count as stopping; FORM_CREEP: how far past its slot a stopped car may
// still be backed onto it (holding the brake); FORM_CUE: from how far out the banner counts down to the slot
const FORM_K=0.55,FORM_KCATCH=0.6,FORM_BRK=5,FORM_DEC=3.2,FORM_APP=220,FORM_COL=70,FORM_ACC=5,FORM_PARK_S=2.0,FORM_PARK_D=1.8,FORM_STOP_V=1.5,FORM_CREEP=40,FORM_CUE=400;
const formRem=c=>c.fTarget-progress(c); // metres to the car's own grid slot (one lap on from where it started)
const formSmooth=x=>{x=clamp(x,0,1);return x*x*(3-2*x)};

function formStart(){const F=FORM;F.on=opts.mode==='race'&&!tut&&opts.form!=='skip';F.mode=opts.form;
  F.t=0;F.allT=-1;F.parkT=-1;F.stallT=0;F.stuckT=0;F.otWarn=false;F.otT=0;F.wrong=-1;F.cue='';F.stMsg='';F.stWarn=false;F.lastSt='';F.lastCue='';
  if(player){player.fa=null;player.fParked=false;player.fGlide=null;player.bT=F.on?110:300}
  gridMarkRace();
  if(!F.on){formHud(true);return}
  const pole=cars.find(c=>c.gp===0)||cars[0];F.prof=PROFILES[pole.ti];
  // the formation pace: 55 % of a normal lap's speed at every point, with gentle braking (5 m/s²) into each corner, so
  // every car slows in good time and the train keeps its spacing through the slow corners
  {const P=F.prof,fp=new Float32Array(N);for(let i=0;i<N;i++)fp[i]=P[i]*FORM_K;for(let pass=0;pass<2;pass++)for(let c=N-1;c>=0;c--){const j=(c+1)%N,vp=Math.sqrt(fp[j]*fp[j]+2*FORM_BRK*DS);if(fp[c]>vp)fp[c]=vp}F.fp=fp}F.byGp=[];cars.forEach(c=>{F.byGp[c.gp]=c});if(CORE.java)coreFormInit(pole.ti);
  cars.forEach(c=>{c.fp0=progress(c);c.fTarget=c.fp0+TL;c.fS=c.s;c.fLaps0=c.laps;c.fParked=false;c.fGlide=null;c.fStuck=0;
    c.fGo=1+c.gp*0.3;c.wvPh=raceRnd()*6.283;c.wvA=0});
  // the tyres have been off their blankets for a while and the brakes are cold: both come up to temperature on the lap
  if(player.tyre)player.tyre.T=[62,62,62,62];
  player.fa=F.mode==='auto'?'lap':null;
  show('startl',false);
  radio(F.mode==='auto'?'暖胎圈：電腦帶跑，點一下畫面或按「接手」可以自己開':'暖胎圈：跟著前車繞一圈，不可超車，回來停進自己的發車格','form',1);
  formHud(true)}
// every car stands in its slot: the formation lap is over, nothing of it is kept, the lights take over
function formEnd(){FORM.on=false;
  cars.forEach(c=>{c.laps=c.fLaps0;c.s=c.fS;c.d=c.col;const q=at(c.s,c.d,{});c.x=q.x;c.z=q.z;c.h=q.h;c.idx=q.i;c.v=0;c.yaw=0;c.dv=0;c.dvel=0;c.lane=0;c.laneT=0;c.dT=c.col;c.phT=0;
    c.lapStart=0;c.lapTimes=[];c.best=Infinity;c.secT=[0,0,0];c.pbS=[Infinity,Infinity,Infinity];c.secStart=0;c.secCol=['idle','idle','idle'];c.hist=new Map();
    c.finished=false;c.otAvail=false;c.otBonus=0;c.otActive=false;c.xmode=false;c.aero=0;c.lastPos=0;c.fParked=false;c.fGlide=null;c.fa=null;rideHeight(c,0)});
  const p=player;p.steer=0;p.gear=1;p.tq=null;trackLocate(p);
  fastest={t:Infinity,car:null};bestSec=[Infinity,Infinity,Infinity];
  lightsT=0;lightsOn=0;goT=1+raceRnd()*1.5;show('startl',true);[...$('startl').children].forEach(e=>e.classList.remove('on'));gantryLamps.forEach(m=>m.color.setHex(0x2a0608));
  radio('全部就位 — 準備起跑','form',1);formHud(true)}

// the speed a car may run at now (m/s): the formation pace, the car ahead on the grid, any car ahead in its lane, and
// the brake curve that stops it on its own slot
function formTarget(c){const F=FORM,P=F.prof,pc=progress(c),rem=c.fTarget-pc;if(F.t<c.fGo)return 0;
  const L=F.byGp[c.gp-1];let lg=Infinity;if(L){const g=progress(L)-pc-CAR_L;if(g>-CAR_L)lg=g} // a car ahead on the grid that fell behind is not waited for
  const G=4+0.45*c.v;
  let t=lerpS(F.fp,c.s)*(L&&lg>G+12?FORM_KCATCH/FORM_K:1);
  // following: the gap to the car ahead closes in steps of 0.8/s, and there is always room to stop behind it (8 m/s²)
  const fol=(v,gap,g0)=>Math.max(0,Math.min(v+(gap-g0)*0.8,Math.sqrt(Math.max(0,v*v+16*(gap-2)))));
  // the order: the car ahead on the grid (not once both are moving into their own, different grid columns)
  if(lg<Infinity&&!(rem<FORM_APP&&Math.abs(L.d-c.d)>CAR_W+0.4))t=Math.min(t,fol(L.v,lg,G));
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(g<=0||g>90||Math.abs(o.d-c.d)>=CAR_W+0.4)continue;
    t=Math.min(t,fol(o.v,g-CAR_L,2+0.4*c.v))}
  if(rem<FORM_APP+200)t=Math.min(t,Math.sqrt(2*FORM_DEC*Math.max(0,rem-0.05)));
  return Math.max(0,t)}
// where across the road: the racing line (a computer car weaves on the straights to warm its tyres), then on the start
// straight over to its own grid column (from 220 m before its slot, fully there 70 m before it)
function formLineD(c,rem,s,weave){const line=lerpS(LINE,s);if(rem<FORM_COL)return c.col;
  if(rem<FORM_APP)return lerp(line,c.col,formSmooth((FORM_APP-rem)/(FORM_APP-FORM_COL)));
  return line+(weave?c.wvA*Math.sin(c.wvPh):0)}

// a computer car on the formation lap (the same track-frame movement as in the race, see updateAI)
const _ft={};
function formAI(c,dt){const prevS=c.s,prevD=c.d;
  if(c.fParked){formHold(c,dt);return}
  if(c.fGlide){formGlide(c,dt);return}
  const tg=formTarget(c),v=c.v;
  if(v<tg){const P=(PHY.ice+PHY.ers*ersTaper(v*3.6,false)*0.85)*c.team.power,a=Math.min(FORM_ACC,P/Math.max(v,4)/PHY.m)-0.5*PHY.rho*PHY.CdA_Z*v*v/PHY.m;c.v=Math.min(tg,v+Math.max(0.5,a)*dt)}
  else c.v=Math.max(tg,v-11*dt);
  c.s=wrapS(c.s+c.v*dt);const rem=formRem(c);
  // weaving: only on a straight, away from the grid, with room to the car ahead; eases in and out
  {const i=Math.floor(c.s/DS)%N,j=(i+Math.round(60/DS))%N,str=Math.abs(KS[i])<1/600&&Math.abs(KS[j])<1/600;
   let room=true;const pc=progress(c);for(const o of cars){if(o===c)continue;const g=progress(o)-pc;if(g>-6&&g<14){room=false;break}}
   const want=str&&room&&rem>FORM_APP+120&&c.v>12&&FORM.t>c.fGo+4?1.8:0;c.wvA+=clamp(want-c.wvA,-dt,dt);c.wvPh+=dt*2.6}
  const hwd=hwAt(c.s);let dT=formLineD(c,rem,c.s,true);
  // never steer into a car alongside (as in the race)
  const pc=progress(c);
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(Math.abs(g)>CAR_L+1)continue;const od=o.d-c.d,sd=Math.sign(od)||1;
    if(Math.sign(dT-c.d)===sd&&Math.abs(dT-o.d)<CAR_W+0.6)dT=o.d-sd*(CAR_W+0.6)}
  if(c.phT>0){c.phT-=dt;if((dT-c.phD)*c.phS<0)dT=c.phD}
  dT=clamp(dT,-(hwd-1.1),hwd-1.1);c.dT=dT;c.d+=(dT-c.d)*(1-Math.exp(-dt*1.6*Math.min(1,Math.max(c.v,3)/14)));
  if(c.dv){c.d+=c.dv*dt;c.dv*=Math.exp(-dt*5);if(Math.abs(c.dv)<0.02)c.dv=0}
  c.d=clamp(c.d,-(hwd-0.9),hwd-0.9);c.dvel=(c.d-prevD)/dt;
  at(c.s,c.d,_ft);const ph=c.h;c.x=_ft.x;c.z=_ft.z;let dh=_ft.h-ph;dh=wrapPi(dh);c.h=ph+dh*(1-Math.exp(-dt*12));c.yaw=dh/Math.max(dt,1e-4);
  c.idx=_ft.i;rideHeight(c,dt);c.xmode=false;c.otActive=false;c.aero+=(0-c.aero)*Math.min(1,dt*5);
  advanceTiming(c,prevS);
  // on its slot: stops there, lined up with the grid
  if(rem<0.4&&c.v<1.2&&Math.abs(c.d-c.col)<0.6){formPark(c);return}
  // held up for long near its slot (a car in the way): moves over to it down the middle of the grid
  if(rem<FORM_APP&&c.v<0.3){c.fStuck+=dt;if(c.fStuck>20)formGlideHome(c)}else c.fStuck=0}
// exactly on the slot, facing down the grid
function formPark(c){c.fParked=true;c.fGlide=null;c.v=0;c.dv=0;c.dvel=0;c.yaw=0;formPlace(c,c.fTarget,c.col,true)}
function formPlace(c,p,d,square){c.laps=Math.floor(p/TL);c.s=p-c.laps*TL;c.d=d;at(c.s,c.d,_ft);c.x=_ft.x;c.z=_ft.z;if(square)c.h=_ft.h;c.idx=_ft.i;
  if(c.me){c.tq=null;trackLocate(c)}rideHeight(c,0)}
// a parked car that was pushed off its slot rolls slowly back onto it
function formHold(c,dt){c.v=0;c.dvel=0;const p=progress(c),dp=c.fTarget-p,dd=c.col-c.d;
  if(Math.abs(dp)>0.03||Math.abs(dd)>0.03){const k=Math.min(1,1.2*dt/Math.max(1e-6,Math.hypot(dp,dd)));formPlace(c,p+dp*k,c.d+dd*k,false);
    let dh=at(c.s,c.d,_ft).h-c.h;dh=wrapPi(dh);c.h+=dh*Math.min(1,dt*4)}
  else{c.h=at(c.s,c.d,_ft).h}}
// the computer moves the car onto its slot by a fixed path (progress, across), e.g. after a stop outside it
function formGlideTo(c,pts,sp){c.fGlide={pts,k:0,sp};c.fParked=false}
function formGlideHome(c){const p=progress(c),far=Math.abs(c.fTarget-p)>8;
  formGlideTo(c,far?[{p,d:0},{p:c.fTarget,d:0},{p:c.fTarget,d:c.col}]:[{p:c.fTarget,d:c.col}],far?5:2.5)}
function formGlide(c,dt){const G=c.fGlide;let step=G.sp*dt,p=progress(c),d=c.d;
  while(step>1e-6&&G.k<G.pts.length){const T=G.pts[G.k],dp=T.p-p,dd=T.d-d,l=Math.hypot(dp,dd);if(l<=step){p=T.p;d=T.d;step-=l;G.k++}else{p+=dp*step/l;d+=dd*step/l;step=0}}
  const ph=c.h;formPlace(c,p,d,false);let dh=_ft.h-ph;dh=wrapPi(dh);c.h=ph+dh*Math.min(1,dt*6);
  c.v=0;c.dvel=0;c.yaw=0;if(c.me){c.steer=0;c.gear=1;c.rpm=4000}
  if(G.k>=G.pts.length)formPark(c)}

// the player's car while the computer holds it (parked, or being moved onto its slot): true = nothing else to do this step
function formPlayerHold(c,dt){if(CORE.java){if(coreFormHold(c,dt))return true;return formCreep(c,dt)}
  if(c.fGlide){formGlide(c,dt);formCool(c,dt);return true}
  if(c.fParked){formHold(c,dt);c.steer=0;c.gear=1;c.rpm=4000;c.lrpm=4000;formCool(c,dt);return true}
  return formCreep(c,dt)}
// holding the brake at a standstill reverses the car (physics.js); stopped past its own slot (or beside it), that
// reverse is guided instead: 1.6 m/s straight back and over onto the slot's line, stopping on the slot. Letting go stops
// it, and once it is in the box it is lined up (formPlayerRules)
function formCreep(c,dt){if(c.fa||Math.abs(c.v)>0.6)return false;const rem=formRem(c),dd=c.d-c.col;
  if(!((rem<-FORM_PARK_S&&rem>-FORM_CREEP)||(Math.abs(rem)<FORM_PARK_S&&Math.abs(dd)>=FORM_PARK_D)))return false;
  if(Math.max(input.brkK,input.brkT)<0.3||Math.max(input.thr,input.thrT)>0.1)return false;
  const p=progress(c),l=Math.hypot(rem,dd),k=Math.min(1,1.6*dt/Math.max(1e-6,l));formPlace(c,p+rem*k,c.d-dd*k,false);
  let dh=at(c.s,c.d,_ft).h-c.h;dh=wrapPi(dh);c.h+=dh*Math.min(1,dt*3);c.v=0;c.dvel=0;c.yaw=0;c.steer=0;c.gear=1;c.rpm=4000;formCool(c,dt);return true}
// the grid box the car stands in (any slot of the field), -1 if none
function formSlotAt(c){const base=gridLine();for(let k=0;k<cars.length;k++){const sl=gridSlot(k,base);let ds=c.s-wrapS(sl.s);ds-=TL*Math.round(ds/TL);
    if(ds>-GBOX.b-0.6&&ds<GBOX.f+0.6&&Math.abs(c.d-sl.d)<GBOX.hw)return k}return -1}
function formCool(c,dt){const ty=c.tyre;if(ty)for(let w=0;w<4;w++)ty.T[w]-=dt*0.003*(ty.T[w]-40);if(c.bT!=null)c.bT-=dt*0.012*(c.bT-35)*0.4}
// the computer driving the player's car: speed as the computer cars, steering by pure pursuit along the formation path
function formDrive(c,dt){if(CORE.java)return coreFormDrive(c,dt);const v=c.v,rem=formRem(c),vt=formTarget(c),e=vt-v;
  let thr=e>0.3?clamp(e*0.25,0.12,0.85):0,brk=e<-0.3?clamp(-e*0.2,0.08,1):0;if(vt<0.05&&v<0.6){thr=0;brk=0}
  const Ld=clamp(Math.abs(v)*0.55,4,24),sa=c.s+Ld,q=at(sa,formLineD(c,rem-Ld,sa,false),{});
  let a=Math.atan2(q.x-c.x,q.z-c.z)-c.h;a=wrapPi(a);
  const kap=2*Math.sin(a)/Ld,steerMax=0.34*(settings.assist.steer||1)/(1+Math.abs(v)/24);c.steer=clamp(Math.atan(kap*PHY.wb)/steerMax,-1,1);
  c.faThr=thr;return {thr,brk}}
// hand the car to the player (a tap on the screen, a driving key or 「接手」)
function formTakeover(){const p=player;if(!FORM.on||!p||!p.fa||p.fParked||p.fGlide)return;p.fa=null;if(FORM.parkT>=0)FORM.parkT=0;FORM.stallT=0;
  toast('已接手，換你開');radio('換你開了：跟著前車，不可超車，回來停進自己的發車格','form',1);buzz(20);formHud(true)}

// one fixed physics step of the formation lap (in place of the start lights and the race)
function formStep(h){const F=FORM;F.t+=h;
  if(CORE.java)coreRaceStep(h,true,true); // the same steps in the Java core (World.formAI for the computer cars)
  else{contactPredict(h);updatePlayer(player,h);for(const c of cars)if(!c.me)formAI(c,h);contactResolve(h)}
  formPlayerRules(h);
  if(cars.every(c=>c.fParked)){if(F.allT<0)F.allT=0;F.allT+=h;if(F.allT>2.5)formEnd()}else F.allT=-1}
function formPlayerRules(h){const F=FORM,c=player;F.wrong=-1;F.cue='';if(c.fParked||c.fGlide){F.otWarn=false;return}
  const rem=formRem(c),dd=c.d-c.col,stopped=Math.abs(c.v)<FORM_STOP_V;
  // in its own box and slowing to a stop: the car is settled and lined up on the slot (the box turns green, see gridMarkTick)
  if(Math.abs(rem)<FORM_PARK_S&&Math.abs(dd)<FORM_PARK_D&&stopped){formGlideTo(c,[{p:c.fTarget,d:c.col}],1.5);if(!c.fa){radio('已停妥，等其他車就位','form',1);buzz(25)}F.otWarn=false;return}
  // back on the start straight: 30 seconds to stop in the slot before the computer parks the car
  if(rem<FORM_APP+80||rem<0){if(F.parkT<0){F.parkT=0;if(!c.fa)radio('回到起跑直道，停進自己的發車格','form',1)}F.parkT+=h}
  if(!c.fa){
    // stopped near the grid but not in its own box: what to do is shown in the banner (formCue)
    if(F.parkT>=0&&Math.abs(c.v)<0.8){const k=formSlotAt(c);if(k>=0&&k!==c.gp)F.wrong=k;
      else if(rem<-FORM_PARK_S&&rem>-FORM_CREEP)F.cue='back';else if(Math.abs(rem)<FORM_PARK_S)F.cue='side';else if(rem>0&&rem<20)F.cue='fwd'}
    if(F.parkT>30){c.fa='park';toast('超過 30 秒，交給電腦停進發車格');radio('電腦幫你停進發車格','form',1)}
    // stopped out on the lap for long: the computer takes the car round (the field behind would wait for ever)
    if(F.parkT<0&&Math.abs(c.v)<1){F.stallT+=h;if(F.stallT>15){c.fa='lap';F.stallT=0;toast('停太久，交給電腦帶跑');radio('電腦帶你跑完暖胎圈，點一下畫面可以接手','form',1)}}else F.stallT=0
    // no overtaking: ahead of a car that starts in front of it, the player is told to give the place back
    const pc=progress(c);let ot=false;for(const o of cars)if(!o.me&&o.gp<c.gp&&!o.fParked&&progress(o)<pc-CAR_L){ot=true;break}
    if(ot){F.otT-=h;if(!F.otWarn||F.otT<=0){F.otT=4;toast('暖胎圈不可超車，請讓回原位');if(!F.otWarn)buzz([30,40,30])}}else if(F.otWarn)toast('已回到原位');F.otWarn=ot}
  else F.otWarn=false;
  // the computer cannot get the car onto the slot by driving (overshot it, or boxed in): it moves it over
  if(c.fa){const past=rem<-FORM_PARK_S,boxed=rem<FORM_APP&&Math.abs(c.v)<0.3&&rem>FORM_PARK_S;F.stuckT=past||boxed?F.stuckT+h:0;if(past||F.stuckT>6){F.stuckT=0;formGlideHome(c)}}}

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
