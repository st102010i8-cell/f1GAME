'use strict';
/* Grid 2026 — 車輛物理核心（JavaScript 參考實作）
 *
 * 從原本的 updatePlayer 拆出來的「純物理」部分，數值與公式一字不改，只是把讀寫的東西整理成固定的介面：
 *   carControls(c, inp, set, live, dt)   操作 → 油門、煞車、轉向（鍵盤油門漸進、防誤踩、轉向重量與阻尼、死區）
 *   carPhysics(c, u, set, env, dt)       引擎與變速箱、起步控制、輪胎、下壓力、X/Z 主動空力、高低差與傾斜、
 *                                        路緣石／草地／砂石、護牆與維修區牆、維修道限速、四輪貼地
 * 兩個函式都不碰畫面、聲音、提示：要提示的事情寫進 c.ev（PEV 位元旗標），由 physics.js 轉成提示與無線電。
 *
 * Java 核心（java/physics，TeaVM 編譯成 js/core-java.js）是這個檔案逐行移植的版本，介面完全相同，
 * ?core=java 時改用 Java，?core=js（預設）時用這裡。對照測試（corebridge.js 的 coreCompare）也拿這裡當標準答案。
 *
 * set：一台車的設定（玩家 = 設定畫面的值，電腦車 = 固定的預設值），見 carSetupOf
 * env：這一步的比賽狀態（live = 比賽中、racing = 燈號熄滅後、raceT、simT、formOn = 暖胎圈、tut = 教學）
 * u  ：這一步的輸入 thr、brk、cin（離合器）、xPress、shift（換檔要求 -1/0/1）、rnd（限速器的亂數，取自這台車自己的種子亂數串 rngNext(c)）、
 *      otOn（OT 開關，物理會關掉它：電池用完、燈號前）、ap（自動進站中）、fa（暖胎圈電腦帶跑中）
 */
const PEV={LAUNCH_OK:1,LAUNCH_HI:2,LAUNCH_LO:4,OFF:8,X_FORM:16,X_NOZONE:32,XM_HINT:64,OT_EMPTY:128,OT_CHANGE:256,SHIFT_PROT:512,
  SOC_LOW:1024,TYRE_WARN:2048,PIT_TYRE:4096,WALL:8192};
const TY_COMP=['S','M','H'];
// 電腦車在 Java 核心下的設定：自動換檔、自動空力、預設的車輛調校（與設定畫面的預設值相同）
const AI_SETUP={steerA:1,weight:1,dead:10,ramp:false,guard:true,aeroAuto:true,gearAuto:true,clutchOn:false,df:0,ratio:1,bias:56,charge:2,modeKW:220,pitTyre:-1,boxS:0};
// 玩家的設定（每一步從 settings 讀，設定畫面或暫停選單改了立刻生效）
function carSetupOf(c,out){if(!c.me){Object.assign(out,AI_SETUP);return out}
  const A=settings.assist,S=settings.setup;
  out.steerA=A.steer||1;out.weight=A.weight||1;out.dead=A.dead==null?10:A.dead;out.ramp=!!A.ramp;out.guard=A.guard!==false;
  out.aeroAuto=A.aero==='auto';out.gearAuto=A.gearbox==='auto';out.clutchOn=clutchOn();
  out.df=S.df||0;out.ratio=RATIO[S.gearing]||1;out.bias=S.bias||56;out.charge=S.charge||2;out.modeKW=ERS_MODES[S.mode].kw;
  out.pitTyre=S.pitTyre?TY_COMP.indexOf(S.pitTyre):-1;out.boxS=PIT?PIT.boxes[opts.team]:0;return out}
// 換檔（原本的 shiftUp / shiftDown，降檔保護改成事件）
function carShiftUp(c){if(c.gear<8){c.gear++;c.shiftCut=0.05}}
function carShiftDown(c,ratio){if(c.gear<=1)return;const vk=Math.abs(c.v)*3.6;if(rpmFor(vk,c.gear-1,ratio)>PHY.rev+80){c.ev|=PEV.SHIFT_PROT;return}c.gear--;c.shiftCut=0.04}
// OT／電能模式的部署上限（kW）：otOn 時 350（有 OT 資格）或 315，否則電能模式的值
const carDeployKW=(c,otOn,set)=>otOn?(c.otAvail?350:OT_KW):set.modeKW;
// ---- 操作：鍵盤油門漸進、防誤踩（踩煞車時忽略觸控油門）、轉向重量與阻尼 ----
// inp：thrK（鍵盤油門 0/1）、thr（漸進後的鍵盤油門，會被更新）、thrT（觸控油門）、brkK、brkT、
//      steerD（按鍵或觸控箭頭：左 − 右）、steerT（類比轉向）、steerTOn（是否用類比轉向）
// 結果：c.steer 更新；c.cThr、c.cBrk = 這一步的油門與煞車；c.apUserThr、c.apUserSteer = 玩家原始輸入（自動進站取消判定用）
function carControls(c,inp,set,live,dt){
  const kt=inp.thrK;inp.thr=set.ramp?(kt?Math.min(1,inp.thr+dt*3.5):Math.max(0,inp.thr-dt*6)):kt;
  const thr=live?Math.max(inp.thr,(set.guard&&inp.brkT>0.15)?0:inp.thrT):0,brk=live?Math.max(inp.brkK,inp.brkT):0;
  // steering: speed-sensitive weight. hs = 0 below 80 km/h, 1 at 300 km/h
  {const hs=clamp((Math.abs(c.v)*3.6-80)/220,0,1),W=set.weight;let st=inp.steerTOn?inp.steerT:inp.steerD;
   if(inp.steerTOn){const dz=set.dead/100+0.03*hs,a=Math.abs(st);st=a<dz?0:Math.sign(st)*Math.pow((a-dz)/(1-dz),1+0.45*hs)} // wider, softer centre at speed
   const k=(inp.steerTOn?lerp(16,9,hs):st?lerp(6,3.4,hs):lerp(4.5,9,hs))/W,maxR=lerp(5.5,2.6,hs)/W; // lag + rate limit; key release = self-aligning, stronger at speed
   c.steer+=clamp((st-c.steer)*Math.min(1,dt*k),-maxR*dt,maxR*dt)}
  c.cThr=thr;c.cBrk=brk;c.apUserThr=thr;c.apUserSteer=inp.steerTOn?inp.steerT:inp.steerD}
// ---- 物理一步 ----
function carPhysics(c,u,set,env,dt){
  c.ev=0;const live=env.live,racing=env.racing,ratio=set.ratio;let thr=u.thr,brk=u.brk;
  let v=c.v;
  // launch: hold the clutch on the grid, rev into the window, let go when the lights go out
  let clutchHold=false;{const cin=set.clutchOn&&u.cin,thrIn=thr;
    if(cin&&env.raceT<0&&!env.formOn)c.launchPend=true;
    if(c.launchPend){if(cin){clutchHold=true;c.lrpm+=clamp(4000+thrIn*8500-c.lrpm,-5000*dt,7000*dt);thr=0;v=0;c.v=0}
      else{c.launchPend=false;if(env.raceT>=0&&thrIn>0.1){const r=c.lrpm;
        if(r>=LAUNCH_LO&&r<=LAUNCH_HI){c.lTr=1.3;c.lDist=100;c.ev|=PEV.LAUNCH_OK}
        else if(r>LAUNCH_HI){c.lTr=0.5;c.lT=1.8;c.lSpin=1.8;c.ev|=PEV.LAUNCH_HI}
        else{c.lPw=0.55;c.lT=1.3;c.ev|=PEV.LAUNCH_LO}}}}
    else c.lrpm=4000;
    if(c.lDist>0){c.lDist-=Math.abs(c.v)*dt;if(c.lDist<=0)c.lTr=1}
    if(c.lT>0){c.lT-=dt;if(c.lT<=0){c.lTr=1;c.lPw=1}}
    if(c.lSpin>0)c.lSpin-=dt}
  trackLocate(c);const slope=c.slope||0;
  const ad=Math.abs(c.d),hwc=hwAt(c.s);let surfMu=1,surfDrag=0;
  if(ad>hwc+1.4){surfMu=0.75;surfDrag=0.04}
  if(ad>hwc+1.6&&(c.d>0?TGL:TGR)[c.idx]){surfMu=0.62;surfDrag=0.2}
  if(ad>hwc+2.4&&v>15){c.offT+=dt;if(c.offT>1.2)c.ev|=PEV.OFF}else c.offT=0;
  // active aero
  const zi=zoneAt(c.s);
  if(u.ap||env.formOn)c.xmode=false;else if(set.aeroAuto)c.xmode=zi>=0&&brk<0.05&&Math.abs(c.steer)<0.5;
  else{if(u.xPress&&zi>=0)c.xmode=!c.xmode;if(zi<0||brk>0.05)c.xmode=false}
  if(u.xPress&&live&&env.formOn)c.ev|=PEV.X_FORM;else if(u.xPress&&zi<0&&live)c.ev|=PEV.X_NOZONE;u.xPress=false;
  if(zi>=0&&!c.xmode&&!set.aeroAuto&&v>40&&!env.formOn)c.ev|=PEV.XM_HINT;
  c.aero+=((c.xmode?1:0)-c.aero)*Math.min(1,dt*5);
  {if(env.raceT<0&&!env.tut)u.otOn=false;if(u.otOn&&c.soc<=0){u.otOn=false;if(live)c.ev|=PEV.OT_EMPTY}const was=c.otActive;c.otActive=u.otOn&&c.otAvail;if(live&&u.otOn&&was!==c.otActive)c.ev|=PEV.OT_CHANGE}
  const df=set.df;
  const ClA=lerp(PHY.ClA_Z*(1+0.05*df),PHY.ClA_X*(1+0.05*df),c.aero),CdA=lerp(PHY.CdA_Z*(1+0.04*df),PHY.CdA_X*(1+0.03*df),c.aero);
  const k=0.5*PHY.rho*ClA/PHY.m;const vabs=Math.abs(v),vk=vabs*3.6;const gN=Math.max(PHY.g*0.35,PHY.g+k*v*v+v*v*lerpS(VK,c.s));
  const mu=PHY.mu*c.team.grip*surfMu*tyreGrip(c);
  // gearbox
  if(u.shift>0)carShiftUp(c);else if(u.shift<0)carShiftDown(c,ratio);u.shift=0;
  // automatic: full throttle shifts at 11 650 rpm as before; part throttle and the pit lane short-shift (from ~8 600 rpm), so
  // the car no longer cruises along in 1st at 9 000 rpm; under braking it still drops a gear as soon as it is below 10 600,
  // and flooring it at low speed kicks down a gear for the best pull
  if(set.gearAuto||u.ap||u.fa){const lane=c.inPit||u.ap,up=lane?8800:lerp(8600,11650,clamp((thr-0.3)/0.55,0,1));
    if(rpmFor(vk,c.gear,ratio)>up&&c.gear<8&&(thr>0.2||lane))carShiftUp(c); /* road-speed rpm, never the clutch-slip rpm of a standing start (that made it hunt 1st/2nd) */else if(c.gear>1&&rpmFor(vk,c.gear-1,ratio)<(brk>0.1?10600:up-1050))carShiftDown(c,ratio)}
  else if(vk<14&&c.gear>1)c.gear=1;
  c.shiftCut=Math.max(0,c.shiftCut-dt);
  let rpm=rpmFor(vk,c.gear,ratio);if(c.gear===1&&vk<60)rpm=Math.max(rpm,4000+thr*6500*(1-vk/60));
  c.rpm=Math.min(rpm,PHY.rev+200);if(clutchHold)c.rpm=c.lrpm;
  const limiter=rpm>=PHY.rev,cut=c.shiftCut>0||(limiter&&u.rnd<0.6);
  // energy: deploy cap by ERS mode; Overtake allows full 350 kW to 337 km/h
  const cap=carDeployKW(c,u.otOn,set)*1000;
  let ers=0;if(thr>0.05&&c.soc>0&&!cut&&c.v>=0)ers=thr*cap*ersTaper(vk,c.otActive)*clamp(c.soc/0.5e6,0,1);
  let clip=0;if(thr>0.9&&vk>275&&!c.otActive)clip=200e3*clamp((vk-275)/40,0,1); // "super-clipping": ICE charges the battery at the end of long straights
  const Pice=cut?0:Math.max(0,PHY.ice*c.team.power*powerFrac(rpm)*thr-clip*0.5);
  const trac=mu*gN*PHY.m*0.62*(c.lTr||1);
  const Fdem=v<0?(PHY.ice*0.3*thr)/Math.max(vabs,3):(Pice+ers)*(c.lPw||1)/Math.max(vabs,4),Fd=Math.min(Fdem,trac);
  // wheelspin (tyre heat from the rears): only while the car is really accelerating at the traction limit at low speed
  let spin=v>=0&&thr>0.3&&Fdem>trac?clamp(Fdem/trac-1,0,1)*clamp(1-vabs/50,0,1):0;
  const engBrake=thr<0.05&&v>3?PHY.m*PHY.g*0.07*(rpm/PHY.rev):0;
  const resist=vabs<0.05?0:0.5*PHY.rho*CdA*v*v+(PHY.Crr+surfDrag)*PHY.m*PHY.g+engBrake;
  const bias=set.bias,biasEff=1-0.012*Math.abs(bias-56);
  let Fb=0,reversing=false;
  if(brk){if(v>0.5)Fb=brk*mu*1.05*gN*PHY.m*biasEff;else if(thr<0.05&&(racing||live&&env.formOn&&!u.fa))reversing=true}
  // brake temperature (carbon discs, shown in the tyre panel): heated by the braking power, cooled by the air flow
  if(c.bT==null)c.bT=300;c.bT+=dt*(Fb*vabs/PHY.m*0.06-0.009*(c.bT-35)*(0.4+vabs/35));
  // harvest: braking (MGU-K), lift-off, part throttle, super-clipping; scaled by the charge assist
  let harvest=0;if(Fb>0)harvest+=Math.min(PHY.ers,Fb*vabs*0.9);
  if(thr<0.05&&vabs>12)harvest+=90e3+engBrake*vabs*0.5;else if(thr<0.7&&vabs>12)harvest+=50e3;
  harvest+=clip;harvest*=set.charge*(1+0.3*(1-carDeployKW(c,u.otOn,set)/350));if(u.otOn)harvest=0; // OT is pure discharge
  if(c.otBonus>0&&harvest>0){const ex=Math.min(c.otBonus,harvest*0.5*dt);c.otBonus-=ex;harvest+=ex/dt} // Overtake: +0.5 MJ extra recharge allowance for the lap
  c.soc=clamp(c.soc+(harvest-ers)*dt,0,PHY.batt);c.ersP=ers>1?ers:-harvest;
  if(c.soc<PHY.batt*0.12&&racing)c.ev|=PEV.SOC_LOW;
  // lateral: kinematic yaw, capped by tyre grip (friction circle with braking)
  const steerMax=0.34*set.steerA/(1+vabs/24);const delta=c.steer*steerMax;
  let yaw=v*Math.tan(delta)/PHY.wb;
  const brkUse=Fb/(mu*1.05*gN*PHY.m+1e-6);const turnInBias=1+0.02*(56-bias)*brkUse;
  const aLatMax=mu*gN*Math.sqrt(Math.max(0.15,1-0.7*brkUse*brkUse))*turnInBias+PHY.g*Math.abs(lerpS(BK,c.s));
  let latA=Math.abs(yaw*v),slide=0;
  if(latA>aLatMax&&vabs>1){slide=(latA-aLatMax)/aLatMax;yaw=Math.sign(yaw)*aLatMax/vabs;latA=aLatMax}
  const Fscrub=Math.min(slide,1.5)*PHY.m*3.2;
  const acc=(Fd-Math.sign(v)*(resist+Fb+Fscrub))/PHY.m-PHY.g*slope;
  let vNew=v+acc*dt;if(v>0&&vNew<0)vNew=0;if(v<0&&vNew>0&&thr<0.05)vNew=0;
  if(reversing)vNew=Math.max(vNew-6*dt,-5);else if(thr<0.05&&Math.abs(v)<0.6&&Math.abs(vNew)<0.6)vNew=0; // hill hold
  v=vNew;
  c.yaw+=(yaw-c.yaw)*Math.min(1,dt*10);c.h+=c.yaw*dt;
  c.x+=Math.sin(c.h)*v*dt;c.z+=Math.cos(c.h)*v*dt;
  // tyres: each wheel heats and wears with its own load (fronts under braking, rears under power, outside pair in corners)
  if(c.tyre){const ty=c.tyre,cp=TYRES[ty.comp],latN=Math.min(1.3,latA/45),sg=yaw>0?1:-1,bu=Math.min(1,brkUse);let aw=0,worst=0;
    // pressed against a barrier the car is not really cornering or sliding: the wall takes it, not the tyres. In the pit
    // lane the speed limiter cuts the power, so there is no wheelspin either.
    // Sliding (understeer scrub) heat: the tyre's extra slip angle beyond what the corner needs, as a share of its peak slip
    // angle (~0.1 rad), on top of the cornering load. `slide` is the yaw asked for over the grip limit, which at speed
    // grossly overstates the slip: full lock at 250 km/h is ~2.3x the grip but only ~3 degrees past the needed steering
    // angle - and on/off steering (keys, the touch arrows) does that on every correction, which cooked all four tyres in
    // normal driving. Long hard scrubbing still overheats the fronts (+60-100 % heat), and they cool once it stops.
    const sx=Math.min(1.5,slide*aLatMax*PHY.wb/Math.max(vabs*vabs,25)/0.1);
    const wall=c.wallT!=null&&env.simT-c.wallT<0.3?0.25:1,sp=c.inPit&&vabs>21?0:spin*wall;
    if(env.formOn){for(let w=0;w<4;w++){const fr=w<2,ld=1+(w%2?1:-1)*0.4*sg*latN,heat=0.09*Math.min(1.5,vabs/30)+1.5*latN*ld*wall+(fr?0.9*bu:0.5*sp+0.25*thr*clamp(1-vabs/40,0,1));
      ty.T[w]+=dt*(cp.heat*heat-0.003*(ty.T[w]-40))}}
    else for(let w=0;w<4;w++){const fr=w<2,ld=1+(w%2?1:-1)*0.4*sg*latN,E=(fr?0.55:0.5)*latN*ld*(1+(fr?1:0.5)*sx)*wall+(fr?0.5*bu:0.45*sp);
      ty.T[w]+=dt*(TYK.h*cp.heat*E-TYK.c*(ty.T[w]-40)*(1+vabs/90));
      ty.w[w]=Math.min(1,ty.w[w]+dt*E*TYK.w*cp.wear*(ty.T[w]>TY_BEST[1]?1+(ty.T[w]-TY_BEST[1])/20:1));aw+=ty.w[w];worst=Math.max(worst,ty.w[w])}
    if(!env.formOn)c.wear=aw/4;if(live&&!env.tut&&!ty.warned&&worst>1-TY_LIFE_LOW){ty.warned=true;c.ev|=PEV.TYRE_WARN}}
  // barrier and pit wall: width and normal interpolated between the two samples either side of the car
  const tq=trackLocate(c),nx=tq.tz,nz=-tq.tx,d2=tq.d,j2=(tq.i+1)%N;
  const bump=()=>{const th=Math.atan2(tq.tx,tq.tz);let dh=wrapPi(c.h-th);if(Math.abs(dh)>Math.PI/2)dh=dh>0?Math.PI-dh:-Math.PI-dh;const imp=Math.abs(Math.sin(dh));if(c.wallT==null||env.simT-c.wallT>0.4)v*=1-0.3*imp;else v-=Math.sign(v)*Math.min(Math.abs(v),2.5*dt);c.wallT=env.simT;c.h=th+dh*0.3;c.yaw=0;c.ev|=PEV.WALL};
  const W=lerp(d2>0?WL[tq.i]:WR[tq.i],d2>0?WL[j2]:WR[j2],tq.t)-1.2;
  if(Math.abs(d2)>W){const sg=Math.sign(d2),ex=Math.abs(d2)-W;c.x-=nx*ex*sg;c.z-=nz*ex*sg;bump()}
  // pit wall between the track and the pit lane
  {const r=pitRel(c.s),dd=d2*PIT.side,g=1.2;
   // which side of the pit wall the car is on: before the wall starts, the side of the wall line its centre is on (so a car
   // that meets the nose is pushed the shorter way). The wall line is 1.5 m past the road edge, so a car on the track, its
   // kerb or the run-off before it stays on the track side; only a car already out on the entry road ends up in the lane
   if(c.pside==null||r<PIT.T||r>PIT.len-PIT.T)c.pside=dd>PIT.PW?1:0;
   else if(dd<PIT.PW-g)c.pside=0;else if(dd>PIT.PW+g)c.pside=1;else{const ex=((c.pside?PIT.PW+g:PIT.PW-g)-dd)*PIT.side;c.x+=nx*ex;c.z+=nz*ex;bump()}}
  // pit lane: speed limiter, and a tyre change when stopped in your own box
  {const pin=inPit(c);c.inPit=pin;if(pin&&v>22.2)v=Math.max(22.2,v-30*dt);
   let db=c.s-set.boxS;if(db>TL/2)db-=TL;if(db<-TL/2)db+=TL;
   if(pin&&Math.abs(v)<0.6&&Math.abs(db)<6){c.pitT=(c.pitT||0)+dt;if(c.pitT>2.2&&!c.pitDone&&c.tyre){c.pitDone=true;c.tyre=newTyres(set.pitTyre>=0?TY_COMP[set.pitTyre]:c.tyre.comp);c.wear=0;c.ev|=PEV.PIT_TYRE}}else{c.pitT=0;if(Math.abs(db)>8)c.pitDone=false}}
  c.v=v;c.slide=slide;
  // again from where the car ended up this step, so the drawn body never lags behind (sinking uphill, floating downhill)
  trackLocate(c);rideHeight(c,dt)}
