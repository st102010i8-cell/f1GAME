'use strict';
/* Grid 2026 — 玩家車輛物理 */
/* ================= PLAYER PHYSICS ================= */
let xPress=false,shiftReq=0,offWarned=-99;
const LAUNCH_LO=10500,LAUNCH_HI=11500;
const clutchOn=()=>settings.assist.launch!=='auto'&&opts.mode==='race'&&!tut;
const clutchPhase=()=>state==='race'&&clutchOn()&&!!player&&!FORM.on&&(raceT<0||player.launchPend); // not on the formation lap: the launch is for the lights
const TYRES={S:{k:'S',n:'軟胎',grip:1.08,wear:2.8,heat:1.25,col:'#e8353b'},M:{k:'M',n:'中性胎',grip:1,wear:1,heat:1,col:'#f2c230'},H:{k:'H',n:'硬胎',grip:0.94,wear:0.45,heat:0.8,col:'#e8edf3'}};
const TYK={h:6.5,c:0.022,w:0.0019};
// tyre temperature (degC) and life bands, shared by the grip model, the HUD's tyre panel and the track-screen guide:
// full grip between TY_BEST; the HUD shows blue below TY_HUD[0], green up to TY_HUD[1], orange up to TY_HUD[2], red above;
// below TY_LIFE_LOW of the life left the grip falls off quickly and the pit wall calls the car in
const TY_BEST=[85,105],TY_HUD=[75,110,118],TY_COL={cold:'#4aa3ff',ok:'#35d873',warm:'#f59a3c',hot:'#ef4444'},TY_LIFE_LOW=0.4;
const tyHudCol=T=>T<TY_HUD[0]?TY_COL.cold:T<=TY_HUD[1]?TY_COL.ok:T<=TY_HUD[2]?TY_COL.warm:TY_COL.hot;
const newTyres=k=>({comp:TYRES[k]?k:'M',w:[0,0,0,0],T:[80,80,80,80],warned:false});
// grip falls gently down to 40% life, then quickly; best between 85 and 105 degC
const tyWearF=w=>{const life=1-w,L=TY_LIFE_LOW;return life>L?1-0.06*(1-life)/(1-L):0.94-0.22*(L-life)/L};
const tyTempF=T=>T<70?0.98-0.08*Math.min(1,(70-T)/30):T<TY_BEST[0]?0.98+0.02*(T-70)/15:T<=TY_BEST[1]?1:T<=115?1-0.02*(T-TY_BEST[1])/10:Math.max(0.86,0.98-0.10*(T-115)/20);
function tyreGrip(c){const ty=c.tyre;if(!ty)return 1;let a=0;for(let w=0;w<4;w++)a+=tyWearF(ty.w[w])*tyTempF(ty.T[w]);return TYRES[ty.comp].grip*a/4}
// ---- auto pit: once the car is really in the pit lane, the team drives it to the box and back out ----
// path in pit coordinates r = distance from the pit entry; dd = lateral offset towards the pit side
function autoPitPath(c,r){const P=PIT,fast=(P.L0+P.L1)/2,rb=pitRel(P.boxes[opts.team]),sm=x=>{x=clamp(x,0,1);return x*x*(3-2*x)};
  if(r<P.T)return lerp(c.apIn,fast,sm((r-c.apR0)/Math.max(8,P.T-c.apR0)));
  if(c.ap==='in'){if(r<rb-28)return fast;return lerp(fast,P.mid,sm((r-(rb-28))/22))}
  if(r<rb)return P.mid;if(r<rb+24)return lerp(P.mid,fast,sm((r-rb)/24));
  if(r<P.len-P.T)return fast;return lerp(fast,HW-2.5,sm((r-(P.len-P.T))/P.T))}
// Takes over only when the whole car is in the pit lane proper: past the start of the pit wall (r >= PIT.T), on the lane
// side of it (c.pside: it can only become 1 by driving down the entry road, the wall keeps it), and with the car's inner
// edge (1 m from its centre) clear of the wall line. Nowhere on the track, its kerbs or its run-off can trigger it - the
// old rule (first 60 m of the pit zone, centre 0.6 m past the road edge) fired on the kerb at a corner by the pit entry.
// A car that was handed back (cancelled) is not taken over again until it has left the pit area.
function autoPitCheck(c,live,dt){if(!live||settings.assist.autoPit===false||!PIT||tut)return;const r=pitRel(c.s),dd=c.d*PIT.side;
  if(c.apBlock&&(r>PIT.len+10&&r<TL-60))c.apBlock=false;
  if(!c.ap){if(!c.apBlock&&c.pside===1&&r>=PIT.T&&r<PIT.T+60&&dd-1>PIT.PW&&c.v>2&&raceT>0){c.ap='in';c.apIn=dd;c.apR0=r;c.pitDone=false;c.apT0=raceT;c.apArm=false;c.apHold=0;radio('自動進站：交給車隊，保持雙手放鬆','pit',1);toast('自動進站中 · 踩油門或用力轉向可取消')}return}
  // hand back on demand: firm throttle (>85 %) or steering (>60 %) held for a quarter of a second, before the car has
  // stopped in the box. Input that was already held when it took over (steering through a curved entry) only counts
  // once it has been let go, or after a second, so it does not cancel the stop by itself.
  if(c.ap==='in'&&!c.pitDone&&!(c.pitT>0)){const want=c.apUserThr>0.85||Math.abs(c.apUserSteer)>0.6;if(!want)c.apArm=true;
    c.apHold=want&&(c.apArm||raceT-c.apT0>1)?(c.apHold||0)+(dt||0):0;
    if(c.apHold>0.25){c.ap=null;c.apBlock=true;toast('已取消自動進站，交還控制（維修道限速 80 km/h）');radio('收到，取消進站，維修道限速照常','pit',1);return}}
  if(c.ap==='in'&&c.pitDone)c.ap='out';
  if(c.ap==='out'&&r>PIT.len-PIT.T*0.35&&dd<HW-1){c.ap=null;toast('回到賽道，交還控制');radio('出站完成，換你開了','pit',1)}
  if(r>PIT.len+40&&r<TL-40){c.ap=null}} // safety: never keep control outside the pit area
function autoPitDrive(c){const r=pitRel(c.s),v=c.v,rb=pitRel(PIT.boxes[opts.team]);
  // speed: brake into the 80 km/h limit by the end of the entry, stop at the box, accelerate away at the exit
  let vt=r<PIT.T?Math.sqrt(22.2*22.2+2*11*Math.max(0,PIT.T-r)):21.5;
  if(c.ap==='in'){vt=Math.min(vt,Math.sqrt(2*4.5*Math.max(0,rb-r)));if(rb-r<1.2)vt=0}
  else if(r>PIT.len-PIT.T)vt=40;
  if(c.ap==='in'&&c.pitT>0)vt=0;
  const e=vt-v;let thr=e>0.3?clamp(e*0.35,0.15,1):0,brk=e<-0.3?clamp(-e*0.22,0.1,1):0;if(vt===0){thr=0;brk=v>0.7?Math.max(brk,0.6):0} // standing still: no brake (holding it would select reverse), hill hold keeps the car put
  // steering: pure pursuit towards a point on the path a little way ahead
  const Ld=clamp(Math.abs(v)*0.7,5,16),q=at(PIT.a+r+Ld,PIT.side*autoPitPath(c,r+Ld),{});
  let a=Math.atan2(q.x-c.x,q.z-c.z)-c.h;a=wrapPi(a);
  const kap=2*Math.sin(a)/Ld,steerMax=0.34*(settings.assist.steer||1)/(1+Math.abs(v)/24);
  c.steer=clamp(Math.atan(kap*PHY.wb)/steerMax,-1,1);return {thr,brk}}
// track position of a car, continuous between track samples (see trackPos): s along the lap, d across, the segment
// it is on (idx, t) and the interpolated tangent
function trackLocate(c){const q=trackPos(c.x,c.z,c.idx|0,c.tq||(c.tq={}));c.idx=q.i;c.s=q.s;c.d=q.d;return q}
// body height, pitch and roll from the ground under the four contact patches (interpolated road / kerb / run-off /
// infield heights). Pitch, roll and the small lift over a dip are smoothed a little, by time (1 - e^-30dt); the base
// height is never smoothed, so the car cannot lag into a climb. Player and computer cars use the same function.
const WHEEL_X=0.78;
function rideHeight(c,dt){const hb=PHY.wb/2,fx=Math.sin(c.h),fz=Math.cos(c.h),lx=fz*WHEEL_X,lz=-fx*WHEEL_X,g=c.idx|0; // car +x = the +d side
  const fl=groundAt(c.x+fx*hb+lx,c.z+fz*hb+lz,g),fr=groundAt(c.x+fx*hb-lx,c.z+fz*hb-lz,g),rl=groundAt(c.x-fx*hb+lx,c.z-fz*hb+lz,g),rr=groundAt(c.x-fx*hb-lx,c.z-fz*hb-lz,g);
  const yC=groundY(c.s,c.d),fy=(fl+fr)/2,ry=(rl+rr)/2;c.slope=(fy-ry)/PHY.wb;
  const pitchT=-Math.atan(c.slope),rollT=Math.atan(((fl+rl)-(fr+rr))/(4*WHEEL_X)),liftT=Math.max(0,(fy+ry)/2-yC),k=dt>0?1-Math.exp(-dt*30):1;
  c.pitch=c.pitch==null?pitchT:c.pitch+(pitchT-c.pitch)*k;c.roll=c.roll==null?rollT:c.roll+(rollT-c.roll)*k;c.lift=c.lift==null?liftT:c.lift+(liftT-c.lift)*k;c.y=yC+c.lift}
// the player's car, one fixed step: the inputs are read here, the physics itself runs in the car core (carphys.js, or the
// Java core with ?core=java, see corebridge.js), then its events become toasts, radio calls, smoke and timing
const _pSet={},_pInp={thrK:0,thr:0,thrT:0,brkK:0,brkT:0,steerD:0,steerT:0,steerTOn:false},_pU={thr:0,brk:0,cin:false,xPress:false,shift:0,rnd:null,otOn:false,ap:false,fa:false},_pEnv={live:false,racing:false,raceT:0,simT:0,formOn:false,tut:false};
function physEnvNow(out){out.live=state==='race';out.racing=out.live&&raceT>0;out.raceT=raceT;out.simT=simT;out.formOn=!!FORM.on;out.tut=!!tut;return out}
function updatePlayer(c,dt){
  if(FORM.on&&formPlayerHold(c,dt))return; // formation lap: parked in (or being moved onto) its grid slot
  const env=physEnvNow(_pEnv),live=env.live,set=carSetupOf(c,_pSet),inp=_pInp;
  // inputs: keyboard (optionally ramped) or analog touch pedals; steering weight and damping in the core
  inp.thrK=input.thrK;inp.thr=input.thr;inp.thrT=input.thrT;inp.brkK=input.brkK;inp.brkT=input.brkT;
  inp.steerD=Math.max(input.left,input.tL)-Math.max(input.right,input.tR);inp.steerT=input.steerT;inp.steerTOn=input.steerTOn;
  CORE.controls(c,inp,set,live,dt);input.thr=inp.thr;let thr=c.cThr,brk=c.cBrk;
  autoPitCheck(c,live,dt);if(c.ap){const ap=autoPitDrive(c);thr=ap.thr;brk=ap.brk;c.xmode=false;otOn=false;input.clutchK=input.clutchT=0}
  if(FORM.on&&c.fa){const fd=formDrive(c,dt);thr=fd.thr;brk=fd.brk;c.xmode=false;otOn=false;input.clutchK=input.clutchT=0} // 電腦帶跑 (formation.js)
  const prevS=c.s,x0=c.x,y0=c.y,z0=c.z,h0=c.h,v0=c.v,spin0=c.lSpin>0,steer0=c.steer,off0=Math.abs(c.d)>hwAt(c.s)+1.4;
  const u=_pU;u.thr=thr;u.brk=brk;u.cin=!!(input.clutchK||input.clutchT);u.xPress=xPress;u.shift=shiftReq;u.rnd=rngNext(c);u.otOn=otOn;u.ap=!!c.ap;u.fa=!!c.fa;
  CORE.physics(c,u,set,env,dt);
  xPress=false;shiftReq=0;otOn=u.otOn;
  // events from the core
  const e=c.ev;
  if(e&PEV.LAUNCH_OK){toast(`完美起步！反應 ${raceT.toFixed(2)} 秒`);buzz([30,20,60])}else if(e&PEV.LAUNCH_HI)toast('轉速過高，後輪空轉');else if(e&PEV.LAUNCH_LO)toast('轉速過低，起步無力');
  if(spin0||(e&PEV.LAUNCH_HI)){const fx=Math.sin(h0),fz=Math.cos(h0);for(const sd of [-0.8,0.8])emitSmoke(x0-fx*1.75+fz*sd,y0+0.25,z0-fz*1.75-fx*sd)}
  if(live&&gfx().lv>=2&&v0>22&&((brk>0.9&&Math.abs(steer0)>0.45)||off0)){const fx=Math.sin(h0),fz=Math.cos(h0);emitSmoke(x0-fx*1.75+fz*(Math.random()<.5?-0.8:0.8),y0+0.2,z0-fz*1.75)}
  if((e&PEV.OFF)&&simT-offWarned>10){offWarned=simT;radio('出界了，回到賽道上','off',10)}
  if(e&PEV.X_FORM)toast('暖胎圈不可使用直道模式');else if(e&PEV.X_NOZONE)toast('不在直道模式區');
  if(e&PEV.XM_HINT)radio('直道模式區 — 展開前後翼','xm',25);
  if(e&PEV.OT_EMPTY)toast('電池用完，OT 關閉');if(e&PEV.OT_CHANGE)toast(otText());
  if(e&PEV.SHIFT_PROT)toast('降檔保護：轉速過高');
  if(e&PEV.SOC_LOW)radio('電量偏低 — 鬆油或重煞來回收能量','soc',30);
  if(e&PEV.TYRE_WARN)radio('Box, box：輪胎壽命剩不到 '+Math.round(TY_LIFE_LOW*100)+'%，進站換新胎','box',99);
  if(e&PEV.PIT_TYRE){toast('換上新的'+TYRES[c.tyre.comp].n);radio('新胎裝好了，出發！','pit',1)}
  if(live)advanceTiming(c,prevS);
}
// four deployment modes; each keeps its own ±20% trim. Overtake needs the 1-second detection (see advanceTiming)
const ERS_MODES=[{n:'無',full:'無 · 全力回收',kw:0},{n:'中',full:'中 · 均衡',kw:140},{n:'快',full:'快 · 最快圈',kw:220},{n:'超',full:'超 · 常規上限',kw:280}];
const OT_KW=315;let otOn=false;
const deployKW=()=>otOn?(player&&player.otAvail?350:OT_KW):ERS_MODES[settings.setup.mode].kw;
const otText=()=>player&&player.otAvail?'OT OVERRIDE · 100% · 350 kW · 不回充':'OT ACTIVE · 90% · 315 kW · 不回充';
const buzz=p=>{try{if(navigator.vibrate)navigator.vibrate(p)}catch(e){}};
function setMode(m){const S=settings.setup;m=clamp(m|0,0,3);if(m===S.mode)return;S.mode=m;saveSettings();buzz(15);toast(ERS_MODES[m].full+' · '+ERS_MODES[m].kw+' kW'+(otOn?'（OT 開啟中）':''))}
function cycleMode(d){setMode(settings.setup.mode+d)}
function toggleOT(){if(FORM.on&&state==='race'){toast('暖胎圈不可使用 OT');buzz(20);return}if(!otOn&&player&&player.soc<=PHY.batt*0.01){toast('電池沒電，OT 開不了');buzz(20);return}otOn=!otOn;buzz(otOn?[40,30,90]:15);toast(otOn?otText():'OT 關閉 · 回到「'+ERS_MODES[settings.setup.mode].n+'」'+ERS_MODES[settings.setup.mode].kw+' kW')}

function resetPlayer(){wAng=wTgt=0;const c=player;c.pside=0;c.ap=null;const p=at(c.s,0,{});c.x=p.x;c.z=p.z;c.h=p.h;c.v=0;c.yaw=0;c.steer=0;c.d=0;c.gear=1}
