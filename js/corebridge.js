'use strict';
/* Grid 2026 — 物理核心切換與 Java 核心橋接
 *
 * 網址參數 ?core=js（預設）或 ?core=java 選擇車輛物理核心：
 *   js   ：原本的 JavaScript（carphys.js 物理、ai.js 電腦車、formation.js 暖胎圈、core.js 賽車線與速度曲線）。
 *   java ：java/physics 用 TeaVM 編譯成的 js/core-java.js。玩家車的物理、全部電腦車（決策與移動）、車與車碰撞、
 *          暖胎圈帶跑與停格、賽車線、速度曲線、賽車線顏色都在 Java 算；畫面、介面、音效、存檔、計時仍在 JS。
 *          同一個種子（?seed=N）兩個核心跑出位元相同的比賽。
 *   ?aiphys=1（實驗）：電腦車改用車輛物理（油門、煞車、轉向交給物理），兩個核心都有、結果相同；預設關閉，
 *          電腦車維持原本沿賽道移動的模型。
 *
 * JS ↔ Java 的資料交換：Java 配置一塊 double[]，以 Float64Array 形式（同一塊記憶體）放在 GridJ.buf；
 * 每台車佔 GridJ.slot 個欄位，欄位順序由 Java 提供（GridJ.names），這裡依名稱建立索引。
 * 每一步：把車輛狀態與輸入寫進去（packCar）→ 呼叫 Java → 讀回（unpackCar）。賽道資料在選定賽道後一次傳入（packTrack）。
 *
 * 對照測試：coreCompare(n)（單步比對 n 組隨機狀態）、coreBench(cars, steps)（多車物理計時），見檔案後半。
 */
const CORE=(()=>{
  const q=new URLSearchParams(location.search);const want=(q.get('core')||'js').toLowerCase();
  const o={mode:'js',java:false,aiPhys:false,ready:false,err:null,controls:carControls,physics:carPhysics,
    // 一次走多台車（電腦車）：js 核心逐台呼叫 carPhysics，java 核心整批交給 Java
    physicsMany(list,us,sets,env,dt){for(let k=0;k<list.length;k++)carPhysics(list[k],us[k],sets[k],env,dt)}};
  const ap=q.get('aiphys');o.aiPhys=ap==='1';
  if(want==='java'){
    try{const g=(typeof gridCoreMain==='function')?gridCoreMain:(window.gridCoreMain||null);if(!g)throw new Error('js/core-java.js 沒有載入');
      g([],()=>{});if(!window.GridJ||!GridJ.ready)throw new Error('Java 核心啟動失敗');
      o.mode='java';o.java=true;o.ready=true}
    catch(e){o.err=String(e&&e.message||e);console.error('[core] '+o.err+'，改用 JavaScript 核心')}}
  return o})();

// ---- 欄位索引（依 Java 提供的名稱） ----
// JF is made as one object literal: 139 properties added one by one would leave it a slow dictionary object (every
// packCar / unpackCar field lookup a hash lookup, about 4 times slower)
let JF={},JSLOT=0;
function coreJavaIndex(){if(JSLOT)return;const names=GridJ.names.split(',');
  try{if(!names.every(n=>/^[A-Za-z_$][\w$]*$/.test(n)))throw 0;JF=(new Function('return {'+names.map((n,i)=>n+':'+i).join(',')+'}'))()}
  catch(e){JF={};names.forEach((n,i)=>JF[n]=i)}
  JSLOT=GridJ.slot;
  // the fields this file writes and reads must all exist (a renamed field fails here, not silently)
  for(const n of ['x','z','h','v','steer','tyComp','uThr','ev','dt','boxS'])if(JF[n]==null)throw new Error('core field missing: '+n)}
let jCap=0;
function coreEnsure(n){coreJavaIndex();if(n>jCap){GridJ.alloc(n);jCap=n}}
const nn=x=>x==null?NaN:+x,bb=x=>x?1:0,nul=x=>Number.isNaN(x)?null:x;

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

// ---- 一台車寫入／讀回共用陣列 ----
function packCar(B,o,c,set,env,dt){const F=JF,ty=c.tyre;
  B[o+F.x]=c.x;B[o+F.z]=c.z;B[o+F.y]=nn(c.y);B[o+F.h]=c.h;B[o+F.v]=c.v;B[o+F.yaw]=nn(c.yaw);B[o+F.steer]=nn(c.steer);B[o+F.gear]=c.gear|0;
  B[o+F.shiftCut]=nn(c.shiftCut);B[o+F.rpm]=nn(c.rpm);B[o+F.lrpm]=nn(c.lrpm);B[o+F.launchPend]=bb(c.launchPend);B[o+F.lTr]=c.lTr||0;
  B[o+F.lDist]=nn(c.lDist);B[o+F.lT]=nn(c.lT);B[o+F.lPw]=c.lPw||0;B[o+F.lSpin]=nn(c.lSpin);B[o+F.idx]=c.idx|0;B[o+F.s]=nn(c.s);B[o+F.d]=nn(c.d);
  B[o+F.slope]=nn(c.slope);B[o+F.offT]=nn(c.offT);B[o+F.xmode]=bb(c.xmode);B[o+F.aero]=nn(c.aero);B[o+F.otActive]=bb(c.otActive);B[o+F.otAvail]=bb(c.otAvail);
  B[o+F.soc]=nn(c.soc);B[o+F.ersP]=nn(c.ersP);B[o+F.otBonus]=nn(c.otBonus);B[o+F.bT]=nn(c.bT);B[o+F.wallT]=nn(c.wallT);B[o+F.pside]=nn(c.pside);
  B[o+F.inPit]=bb(c.inPit);B[o+F.pitT]=nn(c.pitT);B[o+F.pitDone]=bb(c.pitDone);B[o+F.slide]=nn(c.slide);B[o+F.pitch]=nn(c.pitch);B[o+F.roll]=nn(c.roll);
  B[o+F.lift]=nn(c.lift);B[o+F.wear]=nn(c.wear);
  if(ty){B[o+F.tyComp]=TY_COMP.indexOf(ty.comp);for(let w=0;w<4;w++){B[o+F.tyW0+w]=ty.w[w];B[o+F.tyT0+w]=ty.T[w]}B[o+F.tyWarned]=bb(ty.warned)}
  else{B[o+F.tyComp]=-1;for(let w=0;w<4;w++){B[o+F.tyW0+w]=0;B[o+F.tyT0+w]=0}B[o+F.tyWarned]=0}
  B[o+F.teamGrip]=c.team.grip;B[o+F.teamPower]=c.team.power;
  B[o+F.steerA]=set.steerA;B[o+F.weight]=set.weight;B[o+F.dead]=set.dead;B[o+F.ramp]=bb(set.ramp);B[o+F.guard]=bb(set.guard);B[o+F.aeroAuto]=bb(set.aeroAuto);
  B[o+F.gearAuto]=bb(set.gearAuto);B[o+F.clutchOn]=bb(set.clutchOn);B[o+F.df]=set.df;B[o+F.ratio]=set.ratio;B[o+F.bias]=set.bias;B[o+F.charge]=set.charge;
  B[o+F.modeKW]=set.modeKW;B[o+F.pitTyre]=set.pitTyre;B[o+F.boxS]=set.boxS;
  B[o+F.live]=bb(env.live);B[o+F.racing]=bb(env.racing);B[o+F.raceT]=env.raceT;B[o+F.simT]=env.simT;B[o+F.formOn]=bb(env.formOn);B[o+F.tut]=bb(env.tut);B[o+F.dt]=dt;B[o+F.ev]=0}
function packU(B,o,u){const F=JF;B[o+F.uThr]=u.thr;B[o+F.uBrk]=u.brk;B[o+F.uCin]=bb(u.cin);B[o+F.uXPress]=bb(u.xPress);B[o+F.uShift]=u.shift|0;
  B[o+F.uRnd]=u.rnd==null?NaN:u.rnd;B[o+F.uOtOn]=bb(u.otOn);B[o+F.uAp]=bb(u.ap);B[o+F.uFa]=bb(u.fa)}
function unpackCar(B,o,c,u){const F=JF;
  c.x=B[o+F.x];c.z=B[o+F.z];c.y=B[o+F.y];c.h=B[o+F.h];c.v=B[o+F.v];c.yaw=B[o+F.yaw];c.steer=B[o+F.steer];c.gear=B[o+F.gear];c.shiftCut=B[o+F.shiftCut];
  c.rpm=B[o+F.rpm];c.lrpm=B[o+F.lrpm];c.launchPend=!!B[o+F.launchPend];c.lTr=B[o+F.lTr];c.lDist=B[o+F.lDist];c.lT=B[o+F.lT];c.lPw=B[o+F.lPw];c.lSpin=B[o+F.lSpin];
  c.idx=B[o+F.idx];c.s=B[o+F.s];c.d=B[o+F.d];c.slope=B[o+F.slope];c.offT=B[o+F.offT];c.xmode=!!B[o+F.xmode];c.aero=B[o+F.aero];c.otActive=!!B[o+F.otActive];
  c.soc=B[o+F.soc];c.ersP=B[o+F.ersP];{const ob=B[o+F.otBonus];if(!Number.isNaN(ob))c.otBonus=ob}c.bT=nul(B[o+F.bT]);c.wallT=nul(B[o+F.wallT]);c.pside=nul(B[o+F.pside]);
  c.inPit=!!B[o+F.inPit];c.pitT=B[o+F.pitT];c.pitDone=!!B[o+F.pitDone];c.slide=B[o+F.slide];c.pitch=nul(B[o+F.pitch]);c.roll=nul(B[o+F.roll]);c.lift=nul(B[o+F.lift]);
  c.wear=B[o+F.wear];
  const tc=B[o+F.tyComp];if(tc>=0){const k=TY_COMP[tc];if(!c.tyre||c.tyre.comp!==k)c.tyre=newTyres(k);const ty=c.tyre;for(let w=0;w<4;w++){ty.w[w]=B[o+F.tyW0+w];ty.T[w]=B[o+F.tyT0+w]}ty.warned=!!B[o+F.tyWarned]}
  const tq=c.tq||(c.tq={});tq.i=B[o+F.tqI];tq.t=B[o+F.tqT];tq.tx=B[o+F.tqTx];tq.tz=B[o+F.tqTz];tq.s=c.s;tq.d=c.d;
  c.ev=B[o+F.ev];if(u){u.otOn=!!B[o+F.uOtOn];u.xPress=false;u.shift=0}}

if(CORE.java){
  // 操作（只有玩家用）：寫入狀態與按鍵 → Java → 讀回轉向、漸進油門與這一步的油門／煞車
  // the player's car uses its own slot of the shared array (its place in cars, set by coreWorldPack), so the other cars
  // packed for this step's world calls stay where they are
  CORE.controls=function(c,inp,set,live,dt){const k=coreSlot(c);coreEnsure(k+1);const B=GridJ.buf,F=JF,o=k*JSLOT;
    packCar(B,o,c,set,_jEnv(live),dt);B[o+F.thrK]=inp.thrK;B[o+F.thrRamp]=inp.thr;B[o+F.thrT]=inp.thrT;B[o+F.brkK]=inp.brkK;B[o+F.brkT]=inp.brkT;
    B[o+F.steerD]=inp.steerD;B[o+F.steerT]=nn(inp.steerT);B[o+F.steerTOn]=bb(inp.steerTOn);
    GridJ.controls(k);c.steer=B[o+F.steer];inp.thr=B[o+F.thrRamp];c.cThr=B[o+F.cThr];c.cBrk=B[o+F.cBrk];c.apUserThr=B[o+F.apUserThr];c.apUserSteer=B[o+F.apUserSteer]};
  CORE.physics=function(c,u,set,env,dt){coreTrackSync();const k=coreSlot(c);coreEnsure(k+1);const B=GridJ.buf,o=k*JSLOT;packCar(B,o,c,set,env,dt);packU(B,o,u);GridJ.physics(k,1);unpackCar(B,o,c,u)}
  CORE.physicsMany=function(list,us,sets,env,dt){const n=list.length;if(!n)return;coreTrackSync();coreEnsure(n);const B=GridJ.buf,S=JSLOT;
    for(let k=0;k<n;k++){packCar(B,k*S,list[k],sets[k],env,dt);packU(B,k*S,us[k])}GridJ.physics(0,n);for(let k=0;k<n;k++)unpackCar(B,k*S,list[k],us[k])};
}
const _jEnvO={live:false,racing:false,raceT:0,simT:0,formOn:false,tut:false};
function _jEnv(live){const e=physEnvNow(_jEnvO);e.live=live;return e}

// ================= 第 3 階段：電腦車、碰撞、暖胎圈、賽車線（?core=java） =================
// 每一步：全部車寫進共用陣列（coreWorldPack）→ Java 碰撞預測 → 玩家（JS 讀輸入、Java 操作與物理）→ Java 全部電腦車 → Java 碰撞處理 →
// 全部讀回（coreWorldUnpack）。車子越過起跑線、分段點、OT 偵測點時 Java 呼叫 GridJ.onTiming，由 JS 的 advanceTiming 計時。
const coreSlot=c=>c._wk==null?0:c._wk;
// a car's computer-driver, contact and formation fields (the rest of the car is packCar / unpackCar)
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
  c.wvPh=B[o+F.wvPh];c.wvA=B[o+F.wvA];c.fStuck=B[o+F.fStuck];c.fa=FA_NAME[B[o+F.fa]]||null;c.faThr=B[o+F.faThr];c.rs=B[o+F.rs]}
const _wEnv={live:false,racing:false,raceT:0,simT:0,formOn:false,tut:false},_wSet={};
// every car into the shared array, and this step's environment into GridJ.wh
function coreWorldPack(h){coreTrackSync();coreWorldSync();const n=cars.length;coreEnsure(n);const B=GridJ.buf,S=JSLOT,W=GridJ.wh,env=physEnvNow(_wEnv);
  for(let k=0;k<n;k++){const c=cars[k];c._wk=k;packCar(B,k*S,c,c.me?carSetupOf(c,_wSet):AI_SETUP,env,h);packAI(B,k*S,c)}
  W[0]=n;W[1]=raceT;W[2]=simT;W[3]=T1S;W[4]=FORM.t;W[5]=OTDET;W[6]=opts.mode==='race'?1:0;W[7]=state==='race'?1:0;W[8]=FORM.on?1:0;W[9]=tut?1:0;W[10]=CORE.aiPhys?1:0;W[11]=0;W[12]=h}
function coreWorldUnpack(){const n=cars.length,B=GridJ.buf,S=JSLOT;for(let k=0;k<n;k++){const c=cars[k];unpackCar(B,k*S,c,null);unpackAI(B,k*S,c)}
  if(GridJ.wh[11]&1)buzz(20)} // the player's car was hit (World.WEV_BUZZ)
// one car back from the shared array (the player's car between the world calls) / into it again
function coreCarIn(c){const B=GridJ.buf,o=coreSlot(c)*JSLOT;unpackCar(B,o,c,null);unpackAI(B,o,c)}
function coreCarOut(c){const B=GridJ.buf,o=coreSlot(c)*JSLOT;packCar(B,o,c,carSetupOf(c,_wSet),physEnvNow(_wEnv),GridJ.wh[12]);packAI(B,o,c)}
// timing from inside a Java step: the car crossed the line, a sector mark or the Overtake detection point
function coreOnTiming(k,prevS){const B=GridJ.buf,S=JSLOT,F=JF;
  for(let q=0;q<cars.length;q++){const o=cars[q];o.s=B[q*S+F.s];o.laps=B[q*S+F.laps]} // where every car is now (carAhead at the detection point)
  const c=cars[k],o=k*S;advanceTiming(c,prevS);
  B[o+F.laps]=c.laps;B[o+F.otAvail]=bb(c.otAvail);B[o+F.otBonus]=nn(c.otBonus);B[o+F.otActive]=bb(c.otActive);B[o+F.finished]=bb(c.finished);B[o+F.finishT]=nn(c.finishT)}
if(CORE.java)GridJ.onTiming=coreOnTiming;
// the race step (main.js simStep) and the formation-lap step (formation.js formStep) on the Java core
function coreRaceStep(h,contacts,ai){coreWorldPack(h);const p=player;
  if(contacts)GridJ.w(0,0,0,0);
  coreCarIn(p);updatePlayer(p,h);coreCarOut(p);
  if(ai)GridJ.w(1,0,0,0);
  if(contacts)GridJ.w(2,0,0,0);
  coreWorldUnpack()}
// formation lap, the player's car: parked or being moved onto its slot by the computer (formation.js formPlayerHold)
function coreFormHold(c,dt){coreCarOut(c);const r=GridJ.w(3,coreSlot(c),0,0);coreCarIn(c);return r>0}
// the computer drives the player's car round the formation lap (formation.js formDrive)
function coreFormDrive(c,dt){coreCarOut(c);GridJ.w(4,coreSlot(c),0,0);const B=GridJ.buf,o=coreSlot(c)*JSLOT,F=JF;c.steer=B[o+F.steer];c.faThr=B[o+F.faThr];return {thr:B[o+F.uThr],brk:B[o+F.uBrk]}}
function coreFormInit(poleTi){coreWorldSync();GridJ.w(5,poleTi,0,0)}
// ---- racing line, speed profiles and the line's colours ----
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

// ================= 對照測試與效能 =================
// 隨機車輛狀態：在賽道上任一點、路面內外（含緩衝區、砂石、貼牆、維修道）、各種速度、轉向、檔位、輪胎、電量、起步狀態
function coreRandState(rnd){const R=rnd,pick=a=>a[Math.floor(R()*a.length)];
  const s=R()*TL,hw=hwAt(s),side=R()<0.5?1:-1,wall=lerpS(side>0?WL:WR,s);
  const d=side*pick([R()*hw,hw+R()*2.5,hw+1.4+R()*Math.max(0.5,wall-hw-1.4),wall-1.2+R()*0.6,R()*(wall+0.5)]);
  const p=at(s,d,{});const v=pick([0,R()*0.6,R()*20,20+R()*40,60+R()*35,-R()*5]);
  const team=TEAMS[Math.floor(R()*TEAMS.length)];const comp=pick(['S','M','H',null]);
  const c={me:true,team,x:p.x,y:p.y,z:p.z,h:p.h+(R()-0.5)*pick([0.05,0.4,1.2]),v,yaw:(R()-0.5)*0.6,steer:(R()-0.5)*2,gear:1+Math.floor(R()*8),
    shiftCut:R()<0.2?R()*0.05:0,rpm:4000+R()*8000,lrpm:4000+R()*8000,launchPend:R()<0.08,lTr:pick([1,1,1.3,0.5]),lDist:R()<0.1?R()*100:0,lT:R()<0.1?R()*1.8:0,lPw:pick([1,1,0.55]),lSpin:R()<0.05?R()*1.8:0,
    idx:Math.floor(s/DS),s,d,slope:(R()-0.5)*0.1,offT:R()<0.2?R()*2:0,xmode:R()<0.3,aero:R(),otActive:R()<0.2,otAvail:R()<0.3,soc:pick([0,R()*PHY.batt,PHY.batt]),ersP:0,otBonus:R()<0.3?R()*0.5e6:0,
    bT:R()<0.1?null:30+R()*900,wallT:R()<0.5?null:-R()*0.6,pside:R()<0.3?null:(R()<0.5?0:1),inPit:R()<0.1,pitT:R()<0.1?R()*3:0,pitDone:R()<0.1,slide:0,
    pitch:R()<0.1?null:(R()-0.5)*0.05,roll:R()<0.1?null:(R()-0.5)*0.05,lift:R()<0.1?null:R()*0.05,wear:R()*0.5,tq:{}};
  if(comp){c.tyre=newTyres(comp);for(let w=0;w<4;w++){c.tyre.w[w]=R()*0.9;c.tyre.T[w]=40+R()*90}c.tyre.warned=R()<0.3}
  const set=c.me&&R()<0.5?carSetupOf(c,{}):Object.assign({},AI_SETUP);
  set.steerA=pick([1,0.8,1.2]);set.weight=pick([1,0.8,1.3]);set.dead=pick([0,10,20]);set.ramp=R()<0.3;set.guard=R()<0.7;set.aeroAuto=R()<0.5;set.gearAuto=R()<0.6;
  set.clutchOn=R()<0.3;set.df=pick([-2,0,2]);set.ratio=pick([0.94,1,1.06]);set.bias=pick([50,56,62]);set.charge=pick([1,2,3]);set.modeKW=pick([0,140,220,280]);
  set.pitTyre=pick([-1,0,1,2]);set.boxS=PIT?PIT.boxes[Math.floor(R()*TEAMS.length)]:0;
  const raceT=pick([-1,0.5,30]),env={live:R()<0.9,racing:false,raceT,simT:100+R()*100,formOn:R()<0.1,tut:R()<0.05};env.racing=env.live&&raceT>0;if(c.wallT!=null)c.wallT+=env.simT;
  const u={thr:pick([0,1,R()]),brk:pick([0,0,1,R()]),cin:R()<0.2,xPress:R()<0.1,shift:pick([0,0,0,1,-1]),rnd:R(),otOn:R()<0.3,ap:R()<0.05,fa:R()<0.05};
  const inp={thrK:pick([0,1]),thr:R(),thrT:R()<0.5?0:R(),brkK:pick([0,0,1]),brkT:R()<0.6?0:R(),steerD:pick([-1,0,1,R()*2-1]),steerT:R()*2-1,steerTOn:R()<0.5};
  return {c,set,env,u,inp}}
const coreClone=o=>{const c=Object.assign({},o);if(o.tyre)c.tyre={comp:o.tyre.comp,w:o.tyre.w.slice(),T:o.tyre.T.slice(),warned:o.tyre.warned};c.tq={};return c};
// relative error of a against b (absolute below 1e-3, so values near zero compare by their size); angles wrapped
const coreErr=(a,b,ang)=>{if(a==null&&b==null)return 0;if(typeof a==='boolean'||typeof b==='boolean')return a===b?0:1;a=+a;b=+b;if(Number.isNaN(a)&&Number.isNaN(b))return 0;
  const d=ang?Math.abs(wrapPi(a-b)):Math.abs(a-b);return d/Math.max(1e-3,Math.abs(b))};
const CORE_CMP=[['x'],['z'],['y'],['h',1],['v'],['yaw'],['steer'],['s'],['d'],['gear'],['rpm'],['soc'],['aero'],['bT'],['pitch'],['roll'],['lift'],['slope'],['offT'],['lrpm'],['lTr'],['lPw'],['wear'],['xmode'],['otActive'],['inPit'],['pitT'],['ev'],['cThr'],['cBrk'],['apUserSteer'],['thrRamp'],['wallT'],['pside']];
// 單步比對：n 組隨機狀態，各自交給 JS 與 Java 核心算一步（先操作、再物理；物理的油門／煞車用隨機值，讓各種組合都測到），
// 比較所有輸出欄位；回傳最大誤差與發生情況
function coreCompare(n,seed){if(!window.GridJ||!GridJ.ready){const g=window.gridCoreMain||(typeof gridCoreMain==='function'?gridCoreMain:null);if(g)g([],()=>{})}
  if(!window.GridJ||!GridJ.ready)return {err:'Java 核心沒有載入'};coreTrackSync();coreEnsure(1);
  let x=(seed||12345)>>>0;const rnd=()=>{x^=x<<13;x>>>=0;x^=x>>>17;x^=x<<5;x>>>=0;return x/4294967296};
  const worst={},cases=[];let maxAll=0,maxCase=null,exact=0;const B=GridJ.buf,F=JF;
  for(let k=0;k<n;k++){const t=coreRandState(rnd),dt=PHYS_DT;
    // JS
    const a=coreClone(t.c),ia=Object.assign({},t.inp),ua=Object.assign({},t.u);carControls(a,ia,t.set,t.env.live,dt);a.thrRamp=ia.thr;carPhysics(a,ua,t.set,t.env,dt);
    // Java
    const b=coreClone(t.c),ib=Object.assign({},t.inp),ub=Object.assign({},t.u);
    packCar(B,0,b,t.set,t.env,dt);B[F.thrK]=ib.thrK;B[F.thrRamp]=ib.thr;B[F.thrT]=ib.thrT;B[F.brkK]=ib.brkK;B[F.brkT]=ib.brkT;B[F.steerD]=ib.steerD;B[F.steerT]=ib.steerT;B[F.steerTOn]=bb(ib.steerTOn);
    GridJ.controls(0);b.steer=B[F.steer];b.cThr=B[F.cThr];b.cBrk=B[F.cBrk];b.apUserSteer=B[F.apUserSteer];b.thrRamp=B[F.thrRamp];packCar(B,0,b,t.set,t.env,dt);packU(B,0,ub);GridJ.physics(0,1);unpackCar(B,0,b,ub);
    let caseMax=0,caseKey='';
    for(const [key,ang] of CORE_CMP){const e=coreErr(b[key],a[key],ang);if(!(e<=(worst[key]||0)))worst[key]=e;if(e>caseMax){caseMax=e;caseKey=key}}
    if(a.tyre){for(let w=0;w<4;w++){const e=Math.max(coreErr(b.tyre.T[w],a.tyre.T[w]),coreErr(b.tyre.w[w],a.tyre.w[w]));if(!(e<=(worst.tyre||0)))worst.tyre=e;if(e>caseMax){caseMax=e;caseKey='tyre'}}}
    if(ua.otOn!==ub.otOn){worst.otOn=1;caseMax=Math.max(caseMax,1);caseKey='otOn'}
    if(caseMax===0)exact++;
    if(caseMax>maxAll){maxAll=caseMax;maxCase={k,key:caseKey,js:a[caseKey],java:b[caseKey],s:+t.c.s.toFixed(1),d:+t.c.d.toFixed(2),v:+t.c.v.toFixed(2),gear:t.c.gear,thr:+t.u.thr.toFixed(2),brk:+t.u.brk.toFixed(2)}}}
  return {n,exact,maxRel:maxAll,maxCase,worst}}
// 多車物理計時：cars 台車在賽道上各自沿賽車線前進（同樣的油門、煞車、轉向），js 與 java 各跑 steps 步，回傳每步平均毫秒
function coreBench(nc,steps,which){coreTrackSync();const make=()=>{const L=[];for(let k=0;k<nc;k++){const s=wrapS(k*TL/nc),p=at(s,lerpS(LINE,s),{}),t=TEAMS[k%TEAMS.length];
    L.push({me:false,team:t,x:p.x,y:p.y,z:p.z,h:p.h,v:40+k%5*5,yaw:0,steer:0,gear:5,shiftCut:0,rpm:9000,lrpm:4000,launchPend:false,lTr:1,lDist:0,lT:0,lPw:1,lSpin:0,idx:p.i,s,d:lerpS(LINE,s),
      offT:0,xmode:false,aero:0,otActive:false,otAvail:false,soc:PHY.batt,ersP:0,otBonus:0,wear:0,tq:{}})}return L};
  const env={live:true,racing:true,raceT:30,simT:100,formOn:false,tut:false},dt=PHYS_DT,res={};
  for(const w of (which||['js','java'])){if(w==='java'&&!(window.GridJ&&GridJ.ready))continue;const L=make(),us=L.map(()=>({thr:0,brk:0,cin:false,xPress:false,shift:0,rnd:null,otOn:false,ap:false,fa:false})),sets=L.map(()=>Object.assign({},AI_SETUP));
    const run=w==='java'?(list,u,st)=>{const n=list.length;coreEnsure(n);const B=GridJ.buf,S=JSLOT;for(let k=0;k<n;k++){packCar(B,k*S,list[k],st[k],env,dt);packU(B,k*S,u[k])}GridJ.physics(0,n);for(let k=0;k<n;k++)unpackCar(B,k*S,list[k],u[k])}
                       :(list,u,st)=>{for(let k=0;k<list.length;k++)carPhysics(list[k],u[k],st[k],env,dt)};
    const drive=()=>{for(let k=0;k<L.length;k++){const c=L[k],u=us[k];aiSteerTo(c,c.s,lerpS(LINE,c.s));const vt=Math.min(lerpS(PROFILES[k%TEAMS.length],c.s),PROFILES[k%TEAMS.length][(c.idx+12)%N])*0.95;u.thr=clamp((vt-c.v)*0.6,0,1);u.brk=c.v>vt+0.5?clamp((c.v-vt)*0.8,0,1):0;u.rnd=0.5}};
    for(let s=0;s<120;s++){drive();run(L,us,sets);env.simT+=dt} // warm-up (JIT)
    let t=0;for(let s=0;s<steps;s++){drive();const t0=performance.now();run(L,us,sets);t+=performance.now()-t0;env.simT+=dt}
    res[w]={msPerStep:t/steps,usPerCar:t/steps/nc*1000,avgV:L.reduce((a,c)=>a+c.v,0)/L.length}}
  return res}
