'use strict';
/* Grid 2026 — 遊戲狀態（Java 核心狀態的鏡像）、無線電／提示 */
/* ================= GAME STATE ================= */
const opts={team:0,track:0,laps:3,diff:0.975,mode:'race',ttStart:'pit',form:'auto'};
{const dv=+ls.get('grid26.diff');if([0.88,0.92,0.95,0.975,0.99,1.005,1.02].includes(dv))opts.diff=dv;const t=ls.get('grid26.team');if(t!=null&&TEAMS[+t])opts.team=+t;const k=TRACKS.findIndex(x=>x.id===ls.get('grid26.track'));if(k>=0)opts.track=k;const f=ls.get('grid26.form');if(['self','auto','skip'].includes(f))opts.form=f;
 // the race options of the last visit (v2.22): mode, laps and the time-trial start
 const md=ls.get('grid26.mode');if(md==='race'||md==='tt')opts.mode=md;const lp=+ls.get('grid26.laps');if([3,5,8].includes(lp))opts.laps=lp;const ts=ls.get('grid26.ttStart');if(ts==='pit'||ts==='fly')opts.ttStart=ts}
let cars=[],player=null,PROFILES=[],state='menu',raceT=0,goT=0,lightsT=0,lightsOn=0,camMode=+ls.get('grid26.cam')||0,paused=false;
let fastest={t:Infinity,car:null},bestSec=[Infinity,Infinity,Infinity];
// the race clocks, mirrored from the Java core after every step (corebridge.js raceSync): raceT (negative until the lights
// go out), simT (runs in every race step, formation lap and lights included: the radio cool-downs use it)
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
// the cars of a race: the entry list (every team's two cars) goes to Java, which decides the grid order (the faster teams
// ahead, the player 8th; time trial: the player alone) and every car's start numbers (grid slot, reaction after the
// lights, launch strength, pace, random stream: Race.grid); the car objects here carry the models and names and mirror
// the Java state for the picture and the interface
function spawnCars(){
  cars.forEach(c=>disposeCar(c.model));cars=[];
  const list=[];TEAMS.forEach((t,ti)=>t.nums.forEach((n,k)=>list.push({ti,k})));const me=list.findIndex(o=>o.ti===opts.team&&o.k===0);
  raceGrid(list,me).forEach((g,gp)=>{const o=list[g.e],t=TEAMS[o.ti];const model=carPoolTake(o.ti,o.k)||makeCar(t,t.nums[o.k]);scene.add(model.group);
    const isMe=g.e===me,s0=g.s0,d0=g.d0;const p=at(s0,d0,{});
    const c={team:t,ti:o.ti,num:t.nums[o.k],name:isMe?playerName():t.drivers[o.k],code:isMe?playerName():t.code,me:isMe,model,
      x:p.x,y:p.y,z:p.z,h:p.h,v:0,s:wrapS(s0),d:d0,idx:p.i,laps:g.laps,lapStart:0,lapTimes:[],best:Infinity,secT:[0,0,0],pbS:[Infinity,Infinity,Infinity],secStart:0,secCol:['idle','idle','idle'],
      finished:false,finishT:0,aero:0,xmode:false,steer:0,yaw:0,soc:PHY.batt,wear:0,ersP:0,otAvail:false,otActive:false,lrpm:4000,launchPend:false,lTr:1,lPw:1,lT:0,lDist:0,lSpin:0,penalty:0,
      gear:1,rpm:4000,shiftCut:0,skill:g.skill,lane:0,laneT:0,offT:0,wheelRot:0,lastPos:0,gp,react:g.react,launchK:g.launchK,col:d0,dv:0,dvel:0,rs:g.rs};
    cars.push(c);if(isMe)player=c});
}
// the cars of the next race, built one per frame behind the loading veil (flow.js) and taken by spawnCars
let carPool=[];
function raceCarList(){if(opts.mode==='tt')return [{ti:opts.team,k:0}];const l=[];TEAMS.forEach((t,ti)=>t.nums.forEach((n,k)=>l.push({ti,k})));return l}
function carPoolAdd(o){const t=TEAMS[o.ti];carPool.push({ti:o.ti,k:o.k,model:makeCar(t,t.nums[o.k])})}
function carPoolTake(ti,k){const i=carPool.findIndex(p=>p.ti===ti&&p.k===k);if(i<0)return null;return carPool.splice(i,1)[0].model}
function carPoolClear(){carPool.forEach(p=>disposeCar(p.model));carPool=[]}
const progress=c=>c.laps*TL+c.s;

/* ================= RADIO / TOAST ================= */
let radioQ=[],radioT=0,radioCool={},toastT=0;
function radio(msg,key,cool=8){if(tut)return;if(key){if(radioCool[key]!=null&&simT-radioCool[key]<cool)return;radioCool[key]=simT}radioQ.push(msg)}
// radio and short notices share one slot at the top centre: a notice takes it briefly, the radio line waits and resumes
function tickRadio(dt){const R=$('radio');if(toastT>0){R.classList.remove('on');return}
  radioT-=dt;if(radioT<=0&&radioQ.length){$('radioT').textContent=radioQ.shift();R.classList.add('on');radioT=3.6}else if(radioT<=0)R.classList.remove('on');else R.classList.add('on')}
function tickToast(dt){if(toastT>0){toastT-=dt;if(toastT<=0)$('toast').classList.remove('on')}}
function toast(msg){$('toast').textContent=msg;$('toast').classList.add('on');$('radio').classList.remove('on');toastT=1.1}
