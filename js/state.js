'use strict';
/* Grid 2026 — 遊戲狀態、無線電／提示、計時 */
/* ================= GAME STATE ================= */
const opts={team:0,track:0,laps:3,diff:0.975,mode:'race',ttStart:'pit',form:'auto'};
{const dv=+ls.get('grid26.diff');if([0.88,0.92,0.95,0.975,0.99,1.005,1.02].includes(dv))opts.diff=dv;const t=ls.get('grid26.team');if(t!=null&&TEAMS[+t])opts.team=+t;const k=TRACKS.findIndex(x=>x.id===ls.get('grid26.track'));if(k>=0)opts.track=k;const f=ls.get('grid26.form');if(['self','auto','skip'].includes(f))opts.form=f;
 // the race options of the last visit (v2.22): mode, laps and the time-trial start
 const md=ls.get('grid26.mode');if(md==='race'||md==='tt')opts.mode=md;const lp=+ls.get('grid26.laps');if([3,5,8].includes(lp))opts.laps=lp;const ts=ls.get('grid26.ttStart');if(ts==='pit'||ts==='fly')opts.ttStart=ts}
let cars=[],player=null,PROFILES=[],state='menu',raceT=0,goT=0,lightsT=0,lightsOn=0,camMode=+ls.get('grid26.cam')||0,paused=false;
let fastest={t:Infinity,car:null},bestSec=[Infinity,Infinity,Infinity];
// physics clock: runs in every race step (formation lap and start lights included, where raceT stands still); for the
// cool-downs of radio messages and warnings and the wall-contact timing
let simT=0;
const input={tL:0,tR:0,clutchK:0,clutchT:0,thrK:0,brkK:0,left:0,right:0,ot:0,thrT:0,brkT:0,steerT:0,steerTOn:false,thr:0};
let menuCar=null,builtTrack=-1;
// the track scene is rebuilt only for another track (the team only changes which box outline is shown, see markTeam);
// a preview build of this track still in progress (track screen) is finished, one of another track dropped first, and
// the track data (centre line, heights ...) is loaded again if the track screen's low-quality preview loaded another's
function ensureTrack(){if(typeof tpSettle==='function')tpSettle(true);const def=TRACKS[opts.track];
  if(builtTrack!==opts.track||!trackGroup){buildTrackScene(def);applyGfx();builtTrack=opts.track}else{if(TRK!==def)loadTrackCore(def);todApply()}markTeam()}
// only the track data (no scene): for numbers that need the centre line, e.g. the leaderboard's reference laps
function trackCore(){if(typeof tpSettle==='function'&&TP.gen&&TP.genFor!==opts.track)tpSettle(false);const def=TRACKS[opts.track];if(TRK!==def)loadTrackCore(def)}

// grid slot of position gp (0 = pole): one slot every 8 m back from 15 m behind the start line, alternating left / right of
// the centre line like a real F1 grid (16 m between two cars on the same side); the painted slot marks use it too.
// The start line is the timing line (s = 0) unless the track's real start line is further on (def.grid metres, e.g. Monza,
// whose finish line sits about 250 m before the grid): the race grid lines up behind that line and lap 1 is that much shorter
const GRID_GAP=8;
const gridLine=()=>(TRK&&TRK.grid)||0;
function gridSlot(gp,base=gridLine()){return {s:base-15-gp*GRID_GAP,d:(gp%2?-1:1)*Math.min(3,HW-2)}}
// ---- seeded random numbers (mulberry32): everything random in a race (start reactions and launches, the rev-limiter
// cut, the formation-lap weave, the start-light delay) comes from the race seed, so the same seed runs the same race in
// either core (java/physics util/Rng.java is bit-identical). ?seed=123 fixes the seed; otherwise each race draws a new one
// (shown in the console). Each car has its own stream (c.rs), the race one more (RACE_RNG); scenery, crowd and sound
// effects keep Math.random (they do not change the race).
function rngNext(o){const a=((o.rs|0)+0x6D2B79F5)|0;o.rs=a>>>0;let t=Math.imul(a^(a>>>15),1|a);t=(t+Math.imul(t^(t>>>7),61|t))^t;return ((t^(t>>>14))>>>0)/4294967296}
function rngSeed(seed,k){let h=(seed|0)^Math.imul(k+1,0x9E3779B1);h=Math.imul(h^(h>>>16),0x85EBCA6B);h=Math.imul(h^(h>>>13),0xC2B2AE35);return (h^(h>>>16))>>>0}
const RACE_RNG={seed:0,rs:0};
function raceSeedNew(){const q=new URLSearchParams(location.search).get('seed'),n=q==null||q===''?NaN:+q;
  RACE_RNG.seed=Number.isFinite(n)?n>>>0:Math.floor(Math.random()*4294967296)>>>0;RACE_RNG.rs=rngSeed(RACE_RNG.seed,999);console.info('[race] seed '+RACE_RNG.seed);return RACE_RNG.seed}
const raceRnd=()=>rngNext(RACE_RNG);
function spawnCars(){
  cars.forEach(c=>disposeCar(c.model));cars=[];raceSeedNew();
  const order=[];TEAMS.forEach((t,ti)=>t.nums.forEach((n,k)=>order.push({ti,k})));
  const meIdx=order.findIndex(o=>o.ti===opts.team&&o.k===0);const me=order.splice(meIdx,1)[0];
  order.sort((a,b)=>TEAMS[b.ti].pace+(b.k?-0.004:0)-(TEAMS[a.ti].pace+(a.k?-0.004:0)));order.splice(7,0,me);
  if(opts.mode==='tt'){order.length=0;order.push(me)}
  findT1();
  order.forEach((o,gp)=>{const t=TEAMS[o.ti];const model=carPoolTake(o.ti,o.k)||makeCar(t,t.nums[o.k]);scene.add(model.group);
    const isMe=o===me,slot=gridSlot(gp,opts.mode==='race'?gridLine():0),s0=slot.s,d0=slot.d;const p=at(s0,d0,{});
    const c={team:t,ti:o.ti,num:t.nums[o.k],name:isMe?playerName():t.drivers[o.k],code:isMe?playerName():t.code,me:isMe,model,
      x:p.x,y:p.y,z:p.z,h:p.h,v:0,s:wrapS(s0),d:d0,idx:p.i,laps:s0<0?-1:0,lapStart:0,lapTimes:[],best:Infinity,secT:[0,0,0],pbS:[Infinity,Infinity,Infinity],secStart:0,secCol:['idle','idle','idle'],
      finished:false,finishT:0,hist:new Map(),aero:0,xmode:false,steer:0,yaw:0,soc:PHY.batt,wear:0,ersP:0,otAvail:false,otActive:false,otZone:-1,lrpm:4000,launchPend:false,lTr:1,lPw:1,lT:0,lDist:0,lSpin:0,penalty:0,
      gear:1,rpm:4000,shiftCut:0,skill:clamp(t.pace*opts.diff+(o.k?-0.006:0),0.8,1.012),lane:0,laneT:0,offT:0,wheelRot:0,lastPos:0,
      // the start, staggered by grid slot: reaction after the lights go out row by row from the front (0.07 s a row, a
      // little spread) and launch strength for the first seconds, lower for every slot further back (each car's launch is
      // weaker than that of the car ahead in its column), so the gaps open from the front instead of the field closing up;
      // col = its grid column, which it keeps until just before the first corner (see holdColumn)
      gp,react:isMe?0:0.18+(gp>>1)*0.07+raceRnd()*0.04,launchK:isMe?1:1-gp*0.006-raceRnd()*0.01,col:d0,dv:0,dvel:0,rs:rngSeed(RACE_RNG.seed,gp)};
    cars.push(c);if(isMe)player=c});
}
// the cars of the next race, built one per frame behind the loading veil (flow.js) and taken by spawnCars
let carPool=[];
function raceCarList(){if(opts.mode==='tt')return [{ti:opts.team,k:0}];const l=[];TEAMS.forEach((t,ti)=>t.nums.forEach((n,k)=>l.push({ti,k})));return l}
function carPoolAdd(o){const t=TEAMS[o.ti];carPool.push({ti:o.ti,k:o.k,model:makeCar(t,t.nums[o.k])})}
function carPoolTake(ti,k){const i=carPool.findIndex(p=>p.ti===ti&&p.k===k);if(i<0)return null;return carPool.splice(i,1)[0].model}
function carPoolClear(){carPool.forEach(p=>disposeCar(p.model));carPool=[]}
const progress=c=>c.laps*TL+c.s;
function record(c){const key=Math.floor(progress(c)/20);if(!c.hist.has(key))c.hist.set(key,raceT)}
function gapBehind(a,b){const t=a.hist.get(Math.floor(progress(b)/20));return t==null?null:raceT-t}

/* ================= RADIO / TOAST ================= */
let radioQ=[],radioT=0,radioCool={},toastT=0;
function radio(msg,key,cool=8){if(tut)return;if(key){if(radioCool[key]!=null&&simT-radioCool[key]<cool)return;radioCool[key]=simT}radioQ.push(msg)}
// radio and short notices share one slot at the top centre: a notice takes it briefly, the radio line waits and resumes
function tickRadio(dt){const R=$('radio');if(toastT>0){R.classList.remove('on');return}
  radioT-=dt;if(radioT<=0&&radioQ.length){$('radioT').textContent=radioQ.shift();R.classList.add('on');radioT=3.6}else if(radioT<=0)R.classList.remove('on');else R.classList.add('on')}
function tickToast(dt){if(toastT>0){toastT-=dt;if(toastT<=0)$('toast').classList.remove('on')}}
function toast(msg){$('toast').textContent=msg;$('toast').classList.add('on');$('radio').classList.remove('on');toastT=1.1}

/* ================= TIMING ================= */
function sectorDone(c,k,st){c.secT[k]=st;const pb=c.pbS[k];if(c.me)c.secCol[k]=st<bestSec[k]?'purple':st<=pb?'green':'yellow';if(st<bestSec[k])bestSec[k]=st;if(st<pb)c.pbS[k]=st}
function crossLine(c){c.laps++;
  if(opts.mode==='tt'&&c.laps===0){c.lapStart=raceT;c.secStart=raceT}
  if(c.laps>=1){const lt=raceT-c.lapStart;sectorDone(c,2,raceT-c.secStart);c.lapTimes.push(lt);c.lapStart=raceT;
    if(lt<c.best){c.best=lt;if(c.me&&c.laps>1)radio(`個人最快圈 ${fmt(lt)}`,'pb',2)}
    if(lt<fastest.t){fastest={t:lt,car:c};if(c.me)radio(`全場最快圈！${fmt(lt)}`,'fl',2)}
    const leaderDone=cars.some(o=>o.finished);
    if(opts.mode==='tt'&&!tut){const rec=parseFloat(ls.get(ttKey()));if(!(rec<=lt)){ls.set(ttKey(),lt.toFixed(3));ls.set(ttKey()+'.name',playerName());radio(`賽道新紀錄 ${fmt(lt)} · ${playerName()}`,'rec',1)}if(c.me){const k=lbAdd(lt,c);if(k===0)toast('NEW PB · '+playerName()+' · '+fmt(lt));else if(k>0)toast(playerName()+' · 這條賽道第 '+(k+1)+' 快 · '+fmt(lt))}}
    else if(c.laps>=opts.laps||leaderDone){c.finished=true;c.finishT=raceT+c.penalty;if(c.me)endRaceSoon();if(!leaderDone||c.me)crowdEvent('finish')}
    else if(c.me&&c.laps===opts.laps-1)radio('最後一圈，全力推進！','final',1);
    c.secStart=raceT;if(c.me){c.secCol[0]='idle';c.secCol[1]='idle'}}}
function carAhead(c){const pc=progress(c);let best=null,bd=Infinity;for(const o of cars){if(o===c)continue;const d=progress(o)-pc;if(d>0&&d<bd){bd=d;best=o}}return best}
function advanceTiming(c,prevS){const s=c.s;
  if(FORM.on){if(prevS>TL*0.8&&s<TL*0.2)c.laps++;else if(prevS<TL*0.2&&s>TL*0.8)c.laps--;return} // formation lap: only where the car is, nothing timed
  if(prevS>TL*0.8&&s<TL*0.2)crossLine(c);else if(prevS<TL*0.2&&s>TL*0.8)c.laps--;
  if(c.laps>=0)for(let k=0;k<2;k++)if(prevS<SECT[k]&&s>=SECT[k]&&s-prevS<200){sectorDone(c,k,raceT-c.secStart);c.secStart=raceT}
  if(OTDET>=0&&prevS<OTDET&&s>=OTDET&&s-prevS<200){const ahead=carAhead(c),g=ahead?gapBehind(ahead,c):null,was=c.otAvail;
    c.otAvail=g!=null&&g<1.0&&raceT>4;c.otBonus=c.otAvail?0.5e6:0;if(!c.me)c.otActive=false;
    if(c.me&&c.otAvail)radio(`偵測點差距 ${g.toFixed(2)} 秒 — 接下來一圈 OT 解鎖 350 kW`,'ot',3);else if(c.me&&was)radio('偵測點差距超過 1 秒，OT 回到 315 kW','otx',3)}}
