'use strict';
/* Grid 2026 — 連接層：JavaScript（畫面、介面、音效、存檔）↔ Java 遊戲核心（js/core-java.js）
 *
 * 遊戲邏輯全部在 Java（java/physics，TeaVM 編譯成 js/core-java.js，全域 GridJ）：
 *   比賽流程的狀態機（選單 → 發車格 → 暖胎圈 → 回到發車格 → 五盞紅燈 → 正賽 → 衝線 → 結算，暫停／重新開始／退出）、
 *   玩家車與電腦車的物理與駕駛、車與車碰撞、暖胎圈、計時與排名（圈速、分段、名次、差距、OT 偵測點、最快圈）、
 *   判罰（賽道界線、維修道超速、搶跑）、進站換胎、計時賽的成績判定、賽車線與速度曲線。
 * 這個檔案只負責交換資料：
 *   · 車：Java 配置一塊 double[]，以 Float64Array（同一塊記憶體）放在 GridJ.buf；每台車 GridJ.slot 個欄位，順序是 GridJ.names。
 *     比賽中這塊陣列就是車子的狀態：每一步 JS 只寫入玩家的輸入與設定（raceInput），Java 走一步，JS 讀回畫面要用的值（raceUnpack）。
 *   · 比賽狀態與設定：GridJ.rh（RH 常數），事件：GridJ.evq（EV 常數，raceEvents 轉成無線電、提示、震動、群眾音效、存檔）。
 *   · 賽道：選定賽道後一次傳入（packTrack）；賽車線與速度曲線：coreLine／coreProfile／coreWorldSync；賽車線顏色：coreSev。
 * JS 端保留的狀態（cars 的每個欄位、raceT、state、FORM、fastest……）都是 Java 狀態的鏡像，給畫面與介面讀，不再自己計算。
 */
const CORE=(()=>{const q=new URLSearchParams(location.search);const o={mode:'java',ready:false,err:null,aiPhys:q.get('aiphys')==='1'};
  try{const g=(typeof gridCoreMain==='function')?gridCoreMain:(window.gridCoreMain||null);if(!g)throw new Error('js/core-java.js 沒有載入');
    g([],()=>{});if(!window.GridJ||!GridJ.ready)throw new Error('Java 核心啟動失敗');o.ready=true}
  catch(e){o.err=String(e&&e.message||e);console.error('[core] '+o.err);
    addEventListener('DOMContentLoaded',()=>{const d=document.createElement('div');d.style.cssText='position:fixed;inset:0;z-index:99999;display:grid;place-items:center;background:#0b1016;color:#e8edf3;font:16px/1.6 system-ui;padding:24px;text-align:center';
      d.textContent='遊戲核心載入失敗（'+o.err+'）。請重新整理頁面。';document.body.appendChild(d)})}
  return o})();

// ---- 欄位索引（依 Java 提供的名稱） ----
// JF is made as one object literal: properties added one by one would leave it a slow dictionary object (every field
// lookup a hash lookup, about 4 times slower)
let JF={},JSLOT=0;
function coreJavaIndex(){if(JSLOT)return;const names=GridJ.names.split(',');
  try{if(!names.every(n=>/^[A-Za-z_$][\w$]*$/.test(n)))throw 0;JF=(new Function('return {'+names.map((n,i)=>n+':'+i).join(',')+'}'))()}
  catch(e){JF={};names.forEach((n,i)=>JF[n]=i)}
  JSLOT=GridJ.slot;
  // the fields this file writes and reads must all exist (a renamed field fails here, not silently)
  for(const n of ['x','z','h','v','steer','tyComp','uThr','ev','dt','boxS','lapStart','secCol2','penalty','ap','estT'])if(JF[n]==null)throw new Error('core field missing: '+n)}
let jCap=0;
function coreEnsure(n){coreJavaIndex();if(n>jCap){GridJ.alloc(n);jCap=n}}
const nn=x=>x==null?NaN:+x,bb=x=>x?1:0,nul=x=>Number.isNaN(x)?null:x;
// GridJ.rh：比賽狀態（Java → JS）與設定（JS → Java），與 java/physweb CoreExports.RH_* 相同
const RH={PHASE:0,PAUSED:1,RACET:2,SIMT:3,LIGHTST:4,LIGHTSON:5,GOT:6,ENDT:7,FORM_ON:8,FORM_T:9,FORM_ALLT:10,FORM_PARKT:11,FORM_WRONG:12,FORM_CUE:13,FORM_OTWARN:14,
  FASTEST_T:15,FASTEST_K:16,BESTSEC:17,PK:20,N:21,RAN:22,ZERO_CLUTCH:23,X0:24,Y0:25,Z0:26,H0:27,V0:28,SPIN0:29,STEER0:30,OFF0:31,BRK0:32,FORM_MODE:33,
  IN_RACE:40,IN_LAPS:41,IN_TTFLY:42,IN_FORM:43,IN_TUT:44,IN_AUTOPIT:45,IN_TTREC:46,IN_OTDET:47,IN_GRIDLINE:48,IN_HW:49,IN_PITL0:50,IN_PITL1:51,IN_PITMID:52,IN_AIPHYS:53,IN_CLUTCH:54};
// 比賽階段（java/physics race/Race.PH_*）
const PH={MENU:0,GRID:1,FORMATION:2,GRID_RETURN:3,LIGHTS:4,RACE:5,FINISH:6,RESULTS:7};
let racePhase=PH.MENU;
// 比賽事件（java/physics race/Events）
const EV={PHASE:1,LIGHTS:2,GO:3,FORM_END:4,FINISH:5,RESULTS:6,PEV:7,CROWD:8,BUZZ:9,LAP_PB:20,LAP_FASTEST:21,LAST_LAP:22,OT_ON:23,OT_OFF:24,TT_LAP:25,TT_RECORD:26,
  JUMP_START:40,TRACK_LIMITS:41,PIT_SPEED:42,AP_START:50,AP_CANCEL:51,AP_DONE:52,
  FORM_START:60,FORM_PARKED:61,FORM_APPROACH:62,FORM_AUTO_PARK:63,FORM_AUTO_LAP:64,FORM_NO_OT:65,FORM_OT_OK:66,FORM_TAKEOVER:67,TT_START:68};
// 玩家車的物理事件旗標（java/physics car/CarCore.EV_*）
const PEV={LAUNCH_OK:1,LAUNCH_HI:2,LAUNCH_LO:4,OFF:8,X_FORM:16,X_NOZONE:32,XM_HINT:64,OT_EMPTY:128,OT_CHANGE:256,SHIFT_PROT:512,
  SOC_LOW:1024,TYRE_WARN:2048,PIT_TYRE:4096,WALL:8192};
const TY_COMP=['S','M','H'];

// ---- 賽道資料：選定賽道後（或第一次用到時）一次傳給 Java ----
let coreTrackRef=null;
function packTrack(){const zs=ZONES||[],hs=HUBS||[];let size=11+14*N+2*zs.length;for(const h of hs)size+=9+(h.rows?h.R*5+1:0);
  GridJ.trackAlloc(size);const b=GridJ.tbuf;let k=0;
  b[k++]=N;b[k++]=DS;b[k++]=TL;b[k++]=zs.length;b[k++]=hs.length;b[k++]=PIT?1:0;
  b[k++]=PIT?PIT.side:1;b[k++]=PIT?PIT.a:0;b[k++]=PIT?PIT.len:0;b[k++]=PIT?PIT.T:0;b[k++]=PIT?PIT.PW:1e9;
  for(const A of [PX,PZ,TX,TZ,PY,BK,HWA,VK,WL,WR,TGL,TGR,HUBKL,HUBKR]){for(let i=0;i<N;i++)b[k+i]=A[i];k+=N}
  for(const z of zs){b[k++]=z.a;b[k++]=z.b}
  for(const h of hs){const R=h.rows?h.R:0;b[k++]=h.rows?1:0;b[k++]=nn(h.x);b[k++]=nn(h.z);b[k++]=nn(h.a0);b[k++]=nn(h.dir);b[k++]=R;b[k++]=h.onN?1:0;b[k++]=nn(h.Ym);b[k++]=h.rows?h.rows[0]:0;
    if(R){for(const A of [h.ro,h.rO,h.A,h.Y]){for(let q=0;q<R;q++)b[k+q]=A[q];k+=R}for(let q=0;q<=R;q++)b[k+q]=h.P[q];k+=R+1}}
  if(k!==size)throw new Error('packTrack size '+k+' != '+size);
  GridJ.loadTrack();coreTrackRef=PX}
// the track arrays are rebuilt (new objects) whenever a track loads, so a different PX means a different track
function coreTrackSync(){coreJavaIndex();if(coreTrackRef!==PX)packTrack()}

// ---- 車的設定：玩家 = 設定畫面的值（每一步讀，設定畫面或暫停選單改了立刻生效），電腦車 = 固定值（Java 每一步也會再寫一次） ----
const AI_SETUP={steerA:1,weight:1,dead:10,ramp:false,guard:true,aeroAuto:true,gearAuto:true,clutchOn:false,df:0,ratio:1,bias:56,charge:2,modeKW:220,pitTyre:-1,boxS:0};
function carSetupOf(c,out){if(!c.me){Object.assign(out,AI_SETUP);return out}
  const A=settings.assist,S=settings.setup;
  out.steerA=A.steer||1;out.weight=A.weight||1;out.dead=A.dead==null?10:A.dead;out.ramp=!!A.ramp;out.guard=A.guard!==false;
  out.aeroAuto=A.aero==='auto';out.gearAuto=A.gearbox==='auto';out.clutchOn=clutchOn();
  out.df=S.df||0;out.ratio=RATIO[S.gearing]||1;out.bias=S.bias||56;out.charge=S.charge||2;out.modeKW=ERS_MODES[S.mode].kw;
  out.pitTyre=S.pitTyre?TY_COMP.indexOf(S.pitTyre):-1;out.boxS=PIT?PIT.boxes[opts.team]:0;return out}
function packSet(B,o,set){const F=JF;
  B[o+F.steerA]=set.steerA;B[o+F.weight]=set.weight;B[o+F.dead]=set.dead;B[o+F.ramp]=bb(set.ramp);B[o+F.guard]=bb(set.guard);B[o+F.aeroAuto]=bb(set.aeroAuto);
  B[o+F.gearAuto]=bb(set.gearAuto);B[o+F.clutchOn]=bb(set.clutchOn);B[o+F.df]=set.df;B[o+F.ratio]=set.ratio;B[o+F.bias]=set.bias;B[o+F.charge]=set.charge;
  B[o+F.modeKW]=set.modeKW;B[o+F.pitTyre]=set.pitTyre;B[o+F.boxS]=set.boxS}

// ---- 一台車寫入／讀回共用陣列 ----
// 寫入（新的一場比賽的發車格、或教學與暫停選單直接改了車：corePush）；讀回（每一步之後，給畫面與介面）
function packCar(B,o,c,set){const F=JF,ty=c.tyre;
  B[o+F.x]=c.x;B[o+F.z]=c.z;B[o+F.y]=nn(c.y);B[o+F.h]=c.h;B[o+F.v]=c.v;B[o+F.yaw]=nn(c.yaw);B[o+F.steer]=nn(c.steer);B[o+F.gear]=c.gear|0;
  B[o+F.shiftCut]=nn(c.shiftCut);B[o+F.rpm]=nn(c.rpm);B[o+F.lrpm]=nn(c.lrpm);B[o+F.launchPend]=bb(c.launchPend);B[o+F.lTr]=c.lTr||0;
  B[o+F.lDist]=nn(c.lDist);B[o+F.lT]=nn(c.lT);B[o+F.lPw]=c.lPw||0;B[o+F.lSpin]=nn(c.lSpin);B[o+F.idx]=c.idx|0;B[o+F.s]=nn(c.s);B[o+F.d]=nn(c.d);
  B[o+F.slope]=nn(c.slope);B[o+F.offT]=nn(c.offT);B[o+F.xmode]=bb(c.xmode);B[o+F.aero]=nn(c.aero);B[o+F.otActive]=bb(c.otActive);B[o+F.otAvail]=bb(c.otAvail);
  B[o+F.soc]=nn(c.soc);B[o+F.ersP]=nn(c.ersP);B[o+F.otBonus]=nn(c.otBonus);B[o+F.bT]=nn(c.bT);B[o+F.wallT]=nn(c.wallT);B[o+F.pside]=nn(c.pside);
  B[o+F.inPit]=bb(c.inPit);B[o+F.pitT]=nn(c.pitT);B[o+F.pitDone]=bb(c.pitDone);B[o+F.slide]=nn(c.slide);B[o+F.pitch]=nn(c.pitch);B[o+F.roll]=nn(c.roll);
  B[o+F.lift]=nn(c.lift);B[o+F.wear]=nn(c.wear);
  if(ty){B[o+F.tyComp]=TY_COMP.indexOf(ty.comp);for(let w=0;w<4;w++){B[o+F.tyW0+w]=ty.w[w];B[o+F.tyT0+w]=ty.T[w]}B[o+F.tyWarned]=bb(ty.warned)}
  else{B[o+F.tyComp]=-1;for(let w=0;w<4;w++){B[o+F.tyW0+w]=0;B[o+F.tyT0+w]=0}B[o+F.tyWarned]=0}
  B[o+F.teamGrip]=c.team.grip;B[o+F.teamPower]=c.team.power;packSet(B,o,set);B[o+F.ev]=0}
function unpackCar(B,o,c){const F=JF;
  c.x=B[o+F.x];c.z=B[o+F.z];c.y=B[o+F.y];c.h=B[o+F.h];c.v=B[o+F.v];c.yaw=B[o+F.yaw];c.steer=B[o+F.steer];c.gear=B[o+F.gear];c.shiftCut=B[o+F.shiftCut];
  c.rpm=B[o+F.rpm];c.lrpm=B[o+F.lrpm];c.launchPend=!!B[o+F.launchPend];c.lTr=B[o+F.lTr];c.lDist=B[o+F.lDist];c.lT=B[o+F.lT];c.lPw=B[o+F.lPw];c.lSpin=B[o+F.lSpin];
  c.idx=B[o+F.idx];c.s=B[o+F.s];c.d=B[o+F.d];c.slope=B[o+F.slope];c.offT=B[o+F.offT];c.xmode=!!B[o+F.xmode];c.aero=B[o+F.aero];c.otActive=!!B[o+F.otActive];c.otAvail=!!B[o+F.otAvail];
  c.soc=B[o+F.soc];c.ersP=B[o+F.ersP];{const ob=B[o+F.otBonus];if(!Number.isNaN(ob))c.otBonus=ob}c.bT=nul(B[o+F.bT]);c.wallT=nul(B[o+F.wallT]);c.pside=nul(B[o+F.pside]);
  c.inPit=!!B[o+F.inPit];c.pitT=B[o+F.pitT];c.pitDone=!!B[o+F.pitDone];c.slide=B[o+F.slide];c.pitch=nul(B[o+F.pitch]);c.roll=nul(B[o+F.roll]);c.lift=nul(B[o+F.lift]);
  c.wear=B[o+F.wear];
  const tc=B[o+F.tyComp];if(tc>=0){const k=TY_COMP[tc];if(!c.tyre||c.tyre.comp!==k)c.tyre=newTyres(k);const ty=c.tyre;for(let w=0;w<4;w++){ty.w[w]=B[o+F.tyW0+w];ty.T[w]=B[o+F.tyT0+w]}ty.warned=!!B[o+F.tyWarned]}
  c.ev=B[o+F.ev]}
// a car's computer-driver, contact and formation fields
const FA_CODE={lap:1,park:2},FA_NAME=[null,'lap','park'];
function packAI(B,o,c){const F=JF,G=c.fGlide;
  B[o+F.me]=bb(c.me);B[o+F.ti]=c.ti|0;B[o+F.gp]=c.gp|0;B[o+F.skill]=nn(c.skill);B[o+F.react]=nn(c.react);B[o+F.launchK]=nn(c.launchK);B[o+F.col]=nn(c.col);B[o+F.colDone]=bb(c.colDone);
  B[o+F.lane]=nn(c.lane);B[o+F.laneT]=nn(c.laneT);B[o+F.dT]=nn(c.dT);B[o+F.phT]=nn(c.phT);B[o+F.phD]=nn(c.phD);B[o+F.phS]=nn(c.phS);B[o+F.dv]=nn(c.dv);B[o+F.dvel]=nn(c.dvel);B[o+F.pushT]=nn(c.pushT);
  B[o+F.laps]=c.laps;B[o+F.finished]=bb(c.finished);B[o+F.finishT]=nn(c.finishT);B[o+F.fParked]=bb(c.fParked);
  B[o+F.gOn]=bb(G);if(G){const n=G.pts.length;B[o+F.gK]=G.k;B[o+F.gN]=n;B[o+F.gSp]=G.sp;for(let q=0;q<3;q++){B[o+F['gP'+q]]=q<n?G.pts[q].p:0;B[o+F['gD'+q]]=q<n?G.pts[q].d:0}}
  B[o+F.fTarget]=nn(c.fTarget);B[o+F.fGo]=nn(c.fGo);B[o+F.wvPh]=nn(c.wvPh);B[o+F.wvA]=nn(c.wvA);B[o+F.fStuck]=nn(c.fStuck);B[o+F.fa]=FA_CODE[c.fa]||0;B[o+F.faThr]=nn(c.faThr);B[o+F.rs]=c.rs>>>0}
function unpackAI(B,o,c){const F=JF;
  c.colDone=!!B[o+F.colDone];c.lane=B[o+F.lane];c.laneT=B[o+F.laneT];c.dT=nul(B[o+F.dT]);c.phT=B[o+F.phT];c.phD=B[o+F.phD];c.phS=B[o+F.phS];c.dv=B[o+F.dv];c.dvel=B[o+F.dvel];c.pushT=B[o+F.pushT];
  c.laps=B[o+F.laps];c.fParked=!!B[o+F.fParked];
  if(B[o+F.gOn]){const n=B[o+F.gN],G=c.fGlide&&c.fGlide.pts.length===n?c.fGlide:(c.fGlide={pts:[],k:0,sp:0});G.pts.length=n;
    for(let q=0;q<n;q++){const p=B[o+F['gP'+q]],d=B[o+F['gD'+q]];if(G.pts[q]){G.pts[q].p=p;G.pts[q].d=d}else G.pts[q]={p,d}}G.k=B[o+F.gK];G.sp=B[o+F.gSp]}else c.fGlide=null;
  c.fTarget=B[o+F.fTarget];c.wvPh=B[o+F.wvPh];c.wvA=B[o+F.wvA];c.fStuck=B[o+F.fStuck];c.fa=FA_NAME[B[o+F.fa]]||null;c.faThr=B[o+F.faThr];c.rs=B[o+F.rs]}
// timing, penalties and the pit stop: Java's, read for the HUD, the results and the sounds
const SEC_COL=['idle','purple','green','yellow'],AP_NAME=[null,'in','out'];
function unpackRace(B,o,c){const F=JF;
  c.finished=!!B[o+F.finished];c.finishT=B[o+F.finishT];c.penalty=B[o+F.penalty];c.penJump=!!B[o+F.penJump];c.penPit=B[o+F.penPit];c.tlN=B[o+F.tlN];c.tlPen=B[o+F.tlPen];c.lapValid=!!B[o+F.lapValid];
  c.ap=AP_NAME[B[o+F.ap]]||null;c.lapStart=B[o+F.lapStart];c.best=B[o+F.best];c.secStart=B[o+F.secStart];
  const nl=B[o+F.nLaps],L=c.lapTimes||(c.lapTimes=[]);if(nl<L.length)L.length=0;if(nl>L.length)L.push(B[o+F.lastLap]);
  const S=c.secT||(c.secT=[0,0,0]),P=c.pbS||(c.pbS=[0,0,0]),K=c.secCol||(c.secCol=['idle','idle','idle']);
  for(let k=0;k<3;k++){S[k]=B[o+F.secT0+k];P[k]=B[o+F.pbS0+k];K[k]=SEC_COL[B[o+F.secCol0+k]]||'idle'}
  c.estT=B[o+F.estT];c.lapsDown=B[o+F.lapsDown]}
const coreSlot=c=>c._wk==null?0:c._wk;
// every car back from the shared array (after each Java race call)
function raceUnpack(){const n=cars.length,B=GridJ.buf,S=JSLOT;for(let k=0;k<n;k++){const c=cars[k],o=k*S;unpackCar(B,o,c);unpackAI(B,o,c);unpackRace(B,o,c)}}
// a car changed directly by the interface (the pause menu's tyres): into the shared array again
function corePush(c){if(!c||!JSLOT)return;const B=GridJ.buf,o=coreSlot(c)*JSLOT;packCar(B,o,c,carSetupOf(c,{}));packAI(B,o,c)}
// a few fields of a car set directly (the tutorial)
function corePoke(c,f){if(!c||!JSLOT)return;const B=GridJ.buf,o=coreSlot(c)*JSLOT;for(const k in f){if(JF[k]==null)continue;const v=f[k];B[o+JF[k]]=typeof v==='boolean'?bb(v):v;c[k]=v}}
// the player's tyres swapped from the pause menu (time trial)
function coreSetTyre(c,comp){c.tyre=newTyres(comp);corePush(c)}

// ---- 比賽狀態的鏡像（每次呼叫 Java 之後） ----
function raceSync(){const R=GridJ.rh,ph=R[RH.PHASE];racePhase=ph;
  raceT=R[RH.RACET];simT=R[RH.SIMT];lightsT=R[RH.LIGHTST];lightsOn=R[RH.LIGHTSON];goT=R[RH.GOT];paused=!!R[RH.PAUSED];
  state=ph===PH.RESULTS?'results':ph>=PH.GRID&&ph<=PH.FINISH?'race':state==='race'||state==='results'?'menu':state;
  FORM.on=!!R[RH.FORM_ON];FORM.t=R[RH.FORM_T];FORM.allT=R[RH.FORM_ALLT];FORM.parkT=R[RH.FORM_PARKT];FORM.wrong=R[RH.FORM_WRONG];
  FORM.cue=['','back','side','fwd'][R[RH.FORM_CUE]]||'';FORM.otWarn=!!R[RH.FORM_OTWARN];FORM.mode=['skip','self','auto'][R[RH.FORM_MODE]]||'skip';
  fastest.t=R[RH.FASTEST_T];fastest.car=R[RH.FASTEST_K]>=0?cars[R[RH.FASTEST_K]]||null:null;for(let k=0;k<3;k++)bestSec[k]=R[RH.BESTSEC+k]}
let raceTtRec=NaN;
// the settings Java reads on every step (they can change during a race: the tutorial ends, 自動進站 in the settings)
function raceLiveIn(){const R=GridJ.rh;R[RH.IN_TUT]=tut?1:0;R[RH.IN_AUTOPIT]=settings.assist.autoPit===false?0:1;R[RH.IN_TTREC]=raceTtRec;R[RH.IN_CLUTCH]=bb(input.clutchK||input.clutchT)}

// ---- 發車格與開始（screens.js startRaceNow） ----
// the race seed: ?seed=123 fixes it (the same seed runs the same race), otherwise every race draws a new one (shown in
// the console). Everything random in a race (start reactions and launches, the rev-limiter cut, the formation-lap
// weave, the start-light delay) comes from it, in Java
let raceSeed=0;
function raceSeedNew(){const q=new URLSearchParams(location.search).get('seed'),n=q==null||q===''?NaN:+q;
  raceSeed=Number.isFinite(n)?n>>>0:Math.floor(Math.random()*4294967296)>>>0;console.info('[race] seed '+raceSeed);return raceSeed}
// the grid from Java: entry list in, grid order and every car's start numbers out (Race.grid)
function raceGrid(list,me){coreTrackSync();coreWorldSync();const io=coreIo(7+3*list.length);
  io[0]=raceSeedNew();io[1]=list.length;io[2]=me;io[3]=opts.diff;io[4]=opts.mode==='race'?1:0;io[5]=gridLine();io[6]=HW;
  list.forEach((o,i)=>{io[7+i*3]=o.ti;io[8+i*3]=o.k;io[9+i*3]=TEAMS[o.ti].pace});
  const n=GridJ.r(0,0,0,0),G=GridJ.io,out=[];
  for(let gp=0;gp<n;gp++){const g=gp*8;out.push({e:G[g],s0:G[g+1],d0:G[g+2],laps:G[g+3],react:G[g+4],launchK:G[g+5],skill:G[g+6],rs:G[g+7]})}return out}
// the cars (built by spawnCars) into the shared array and the race settings into GridJ.rh; Java sets up the race
function raceStart(){coreTrackSync();coreWorldSync();const n=cars.length;coreEnsure(n);const B=GridJ.buf,S=JSLOT,set={};
  for(let k=0;k<n;k++){const c=cars[k];c._wk=k;packCar(B,k*S,c,carSetupOf(c,set));packAI(B,k*S,c)}
  const R=GridJ.rh;raceTtRec=opts.mode==='tt'?parseFloat(ls.get(ttKey())):NaN;
  R[RH.IN_RACE]=opts.mode==='race'?1:0;R[RH.IN_LAPS]=opts.laps;R[RH.IN_TTFLY]=opts.ttStart==='fly'?1:0;R[RH.IN_FORM]={skip:0,self:1,auto:2}[opts.form]||0;
  R[RH.IN_OTDET]=OTDET;R[RH.IN_GRIDLINE]=gridLine();R[RH.IN_HW]=HW;R[RH.IN_PITL0]=PIT?PIT.L0:0;R[RH.IN_PITL1]=PIT?PIT.L1:0;R[RH.IN_PITMID]=PIT?PIT.mid:0;
  R[RH.IN_AIPHYS]=CORE.aiPhys?1:0;raceLiveIn();R[RH.IN_CLUTCH]=0;
  GridJ.r(1,n,0,0);raceUnpack();raceSync();raceEvents()}

// ---- 一步（main.js runPhysics） ----
// the player's inputs (keyboard, touch, the buttons) and settings into its slot
const _pSet={};
function raceInput(){const p=player;if(!p)return;const B=GridJ.buf,F=JF,o=coreSlot(p)*JSLOT;
  B[o+F.thrK]=input.thrK;B[o+F.thrRamp]=input.thr;B[o+F.thrT]=input.thrT;B[o+F.brkK]=input.brkK;B[o+F.brkT]=input.brkT;
  B[o+F.steerD]=Math.max(input.left,input.tL)-Math.max(input.right,input.tR);B[o+F.steerT]=nn(input.steerT);B[o+F.steerTOn]=bb(input.steerTOn);
  B[o+F.uXPress]=bb(xPress);B[o+F.uShift]=shiftReq|0;B[o+F.uOtOn]=bb(otOn);packSet(B,o,carSetupOf(p,_pSet));raceLiveIn()}
// one fixed physics step of the race, run by Java (Race.step): the lights, the race clock, the formation lap, the player's
// car, the computer cars, contacts, timing, penalties. Here: the previous pose for the interpolated picture, the inputs
// in, everything back out, then the events (sounds, radio, notices)
function simStep(h){if(!player)return;cars.forEach(c=>{c.px=c.x;c.py=c.y;c.pz=c.z;c.ph=c.h;c.ppitch=c.pitch||0;c.proll=c.roll||0});
  raceInput();GridJ.r(2,h,0,0);raceUnpack();raceSync();
  const R=GridJ.rh,B=GridJ.buf,o=coreSlot(player)*JSLOT;
  if(R[RH.RAN]){xPress=false;shiftReq=0}otOn=!!B[o+JF.uOtOn];input.thr=B[o+JF.thrRamp];if(R[RH.ZERO_CLUTCH])input.clutchK=input.clutchT=0;
  raceEvents()}

// ---- 事件 → 無線電、提示、震動、音效、存檔 ----
let offWarned=-99;
function racePlayerEv(e){const R=GridJ.rh,p=player,x0=R[RH.X0],y0=R[RH.Y0],z0=R[RH.Z0],h0=R[RH.H0],v0=R[RH.V0],brk=R[RH.BRK0],steer0=R[RH.STEER0];
  if(e&PEV.LAUNCH_OK){toast(`完美起步！反應 ${raceT.toFixed(2)} 秒`);buzz([30,20,60])}else if(e&PEV.LAUNCH_HI)toast('轉速過高，後輪空轉');else if(e&PEV.LAUNCH_LO)toast('轉速過低，起步無力');
  if(R[RH.SPIN0]||(e&PEV.LAUNCH_HI)){const fx=Math.sin(h0),fz=Math.cos(h0);for(const sd of [-0.8,0.8])emitSmoke(x0-fx*1.75+fz*sd,y0+0.25,z0-fz*1.75-fx*sd)}
  if(state==='race'&&gfx().lv>=2&&v0>22&&((brk>0.9&&Math.abs(steer0)>0.45)||R[RH.OFF0])){const fx=Math.sin(h0),fz=Math.cos(h0);emitSmoke(x0-fx*1.75+fz*(Math.random()<.5?-0.8:0.8),y0+0.2,z0-fz*1.75)}
  if((e&PEV.OFF)&&simT-offWarned>10){offWarned=simT;radio('出界了，回到賽道上','off',10)}
  if(e&PEV.X_FORM)toast('暖胎圈不可使用直道模式');else if(e&PEV.X_NOZONE)toast('不在直道模式區');
  if(e&PEV.XM_HINT)radio('直道模式區 — 展開前後翼','xm',25);
  if(e&PEV.OT_EMPTY)toast('電池用完，OT 關閉');if(e&PEV.OT_CHANGE)toast(otText());
  if(e&PEV.SHIFT_PROT)toast('降檔保護：轉速過高');
  if(e&PEV.SOC_LOW)radio('電量偏低 — 鬆油或重煞來回收能量','soc',30);
  if(e&PEV.TYRE_WARN)radio('Box, box：輪胎壽命剩不到 '+Math.round(TY_LIFE_LOW*100)+'%，進站換新胎','box',99);
  if(e&PEV.PIT_TYRE){toast('換上新的'+TYRES[p.tyre.comp].n);radio('新胎裝好了，出發！','pit',1)}}
function lampsSet(n){[...$('startl').children].forEach((e,k)=>e.classList.toggle('on',k<n));gantryLamps.forEach((m,k)=>m.color.setHex(k<n?0xff2a2a:0x2a0608))}
const TL_KIND=['警告','黑白旗','罰時','這一圈不計'];
function raceEvents(){const Q=GridJ.evq,n=Q[0];
  for(let i=0;i<n;i++){const o=1+i*4,code=Q[o],k=Q[o+1],a=Q[o+2],b=Q[o+3],c=k>=0?cars[k]:null;
    switch(code){
      case EV.LIGHTS:lampsSet(a);break;
      case EV.GO:lampsSet(0);show('startl',false);radio('燈號熄滅，衝！','go',99);break;
      case EV.CROWD:crowdEvent(a?'finish':'go');break;
      case EV.FORM_END:cars.forEach(o=>o.lastPos=0);lampsSet(0);show('startl',true);radio('全部就位 — 準備起跑','form',1);formHud(true);break;
      case EV.FINISH:radio('方格旗！比賽結束','fin',1);break;
      case EV.RESULTS:showResults();break;
      case EV.PEV:racePlayerEv(a);break;
      case EV.BUZZ:buzz(20);break;
      case EV.LAP_PB:radio(`個人最快圈 ${fmt(a)}`,'pb',2);break;
      case EV.LAP_FASTEST:radio(`全場最快圈！${fmt(a)}`,'fl',2);break;
      case EV.LAST_LAP:radio('最後一圈，全力推進！','final',1);break;
      case EV.OT_ON:radio(`偵測點差距 ${a.toFixed(2)} 秒 — 接下來一圈 OT 解鎖 350 kW`,'ot',3);break;
      case EV.OT_OFF:radio('偵測點差距超過 1 秒，OT 回到 315 kW','otx',3);break;
      // time trial: the track record and the leaderboard stay in localStorage (grid26.tt.* / grid26.lb.*), written here
      case EV.TT_RECORD:ls.set(ttKey(),a.toFixed(3));ls.set(ttKey()+'.name',playerName());raceTtRec=parseFloat(a.toFixed(3));radio(`賽道新紀錄 ${fmt(a)} · ${playerName()}`,'rec',1);break;
      case EV.TT_LAP:if(b){const r=lbAdd(a,c);if(r===0)toast('NEW PB · '+playerName()+' · '+fmt(a));else if(r>0)toast(playerName()+' · 這條賽道第 '+(r+1)+' 快 · '+fmt(a))}
        else toast('超出賽道界線 · 這一圈不計（'+fmt(a)+'）');break;
      case EV.JUMP_START:radio(`偷跑！${a} 秒罰時`,'jump',99);break;
      case EV.TRACK_LIMITS:if(b===3){toast('超出賽道界線 · 這一圈不計');buzz(30)}
        else{radio(b===0?`賽道界線警告（第 ${a} 次）`:b===1?'黑白旗：再超出賽道界線就罰 5 秒':`超出賽道界線 · 罰 5 秒（累計 +${c?c.penalty:5} 秒）`,'tl'+a,1);toast('賽道界線 · '+TL_KIND[b]);buzz(30)}break;
      case EV.PIT_SPEED:radio(`維修道超速 ${Math.round(a)} km/h`+(b?` · 罰 ${b} 秒`:''),'pitspd',1);toast('維修道限速 80 km/h');break;
      case EV.AP_START:radio('自動進站：交給車隊，保持雙手放鬆','pit',1);toast('自動進站中 · 踩油門或用力轉向可取消');break;
      case EV.AP_CANCEL:toast('已取消自動進站，交還控制（維修道限速 80 km/h）');radio('收到，取消進站，維修道限速照常','pit',1);break;
      case EV.AP_DONE:toast('回到賽道，交還控制');radio('出站完成，換你開了','pit',1);break;
      case EV.TT_START:radio(a?'飛行圈，過線開始計時':'出維修道後自由暖胎，過線開始計時','tt',1);break;
      case EV.FORM_START:radio(a?'暖胎圈：電腦帶跑，點一下畫面或按「接手」可以自己開':'暖胎圈：跟著前車繞一圈，不可超車，回來停進自己的發車格','form',1);break;
      case EV.FORM_PARKED:if(!a){radio('已停妥，等其他車就位','form',1);buzz(25)}break;
      case EV.FORM_APPROACH:radio('回到起跑直道，停進自己的發車格','form',1);break;
      case EV.FORM_AUTO_PARK:toast('超過 30 秒，交給電腦停進發車格');radio('電腦幫你停進發車格','form',1);break;
      case EV.FORM_AUTO_LAP:toast('停太久，交給電腦帶跑');radio('電腦帶你跑完暖胎圈，點一下畫面可以接手','form',1);break;
      case EV.FORM_NO_OT:toast('暖胎圈不可超車，請讓回原位');if(a)buzz([30,40,30]);break;
      case EV.FORM_OT_OK:toast('已回到原位');break;
      case EV.FORM_TAKEOVER:toast('已接手，換你開');radio('換你開了：跟著前車，不可超車，回來停進自己的發車格','form',1);buzz(20);formHud(true);break}}
  Q[0]=0}

// ---- 指令：暫停、退出、接手、教學擺放、卡住重置 ----
function racePause(on){if(!CORE.ready)return;GridJ.r(3,on?1:0,0,0);raceSync()}
function raceQuit(){if(!CORE.ready)return;GridJ.r(4,0,0,0);raceSync()}
function raceTakeover(){if(!player)return;raceLiveIn();GridJ.r(5,0,0,0);raceUnpack();raceSync();raceEvents()}
function racePlace(s0){if(!player)return;GridJ.r(8,s0,0,0);raceUnpack();raceSync()}
function raceReset(){if(!player)return;GridJ.r(9,0,0,0);raceUnpack();raceSync()}
// the running order and the gap of each car to the one ahead (Timing.order): [{c, gap (s, null = none yet)}]
const _ord=[];
function raceOrder(){const n=cars.length;_ord.length=n;if(!n)return _ord;GridJ.r(6,0,0,0);const io=GridJ.io;
  for(let k=0;k<n;k++){const e=_ord[k]||(_ord[k]={c:null,gap:null});e.c=cars[io[k]];const g=io[n+k];e.gap=Number.isNaN(g)?null:g}return _ord}
// the classification (Timing.results): every car ordered by its finishing (or estimated) time
function raceResults(){const n=cars.length;if(!n)return [];GridJ.r(7,0,0,0);const io=GridJ.io,out=[];for(let k=0;k<n;k++)out.push(cars[io[k]]);raceUnpack();return out}

// ---- 賽車線、速度曲線、賽車線顏色 ----
function coreIo(n){if(!GridJ.io||GridJ.io.length<n)GridJ.ioAlloc(n);return GridJ.io}
// the racing line of the track being loaded (core.js loadTrackCore): Java from the centre line, normals, widths and curvature
function coreLine(K){const io=coreIo(6*N);let k=0;for(const A of [PX,PZ,NX,NZ,HWA,K]){for(let i=0;i<N;i++)io[k+i]=A[i];k+=N}
  GridJ.w(7,N,DS,0);return Float32Array.from(GridJ.io.subarray(0,N))}
// one team's speed profile (core.js buildProfile)
function coreProfile(team){coreTrackSync();const io=coreIo(2*N);for(let i=0;i<N;i++){io[i]=KS[i];io[N+i]=GR[i]}
  GridJ.w(8,team.grip,team.power,0);return Float32Array.from(GridJ.io.subarray(0,N))}
// the racing line, curvature, grade and every team's speed profile into the Java world (once per track / per new PROFILES)
let coreWLine=null,coreWProf=null;
function coreWorldSync(){if(coreWLine===LINE&&coreWProf===PROFILES&&PROFILES.length)return;const T=PROFILES.length,io=coreIo(2+(3+T)*N);
  io[0]=N;io[1]=T;let k=2;for(const A of [LINE,KS,GR,...PROFILES]){for(let i=0;i<N;i++)io[k+i]=A[i];k+=N}
  GridJ.w(6,0,0,0);coreWLine=LINE;coreWProf=PROFILES}
// how hard the player would have to brake for each point of the line ahead (graphics.js updateLine), into rlSev
function coreSev(p,out){coreTrackSync();coreWorldSync();coreIo(1)[0]=p.team.grip;GridJ.w(9,opts.team,p.v,p.idx|0);const S=GridJ.sev;for(let c=0;c<out.length;c++)out[c]=S[c]}
