'use strict';
/* Grid 2026 — 電腦車 */
/* ================= AI ================= */
const tmp={};
// the first corner: where the opening run ends (the computer cars hold their grid column until the racing line is free)
let T1S=400;
function findT1(){const g=opts.mode==='race'?gridLine():0;T1S=g+400;for(let i=Math.round((g+30)/DS);i<N*0.5;i++)if(Math.abs(KS[i])>1/250){T1S=i*DS;break}}
const startPhase=c=>c.laps<0||(c.laps===0&&c.s<T1S);
// the race start: the two grid columns keep their own lanes on the run to the first corner, until 80 m plus the
// braking distance (about v²/60 m) before it, so the columns merge before the braking zone rather than all at once in it;
// from there each car moves over to the racing line once the way across is clear (a car beside it or just ahead in the
// lanes it would cross keeps it where it is). Once let go, a car does not go back to its column (colDone)
const T1_HOLD=80;
const holdColumn=c=>{if(c.col==null||c.colDone||opts.mode!=='race'||!startPhase(c))return false;
  if(progress(c)<T1S-T1_HOLD-c.v*c.v/60)return true;c.colDone=true;return false};
// the lateral position a computer car keeps when nothing is in its way: its grid column during the opening run, else the
// racing line (its own lane offset, c.lane, is added on top: pulling out to pass, or the spot it was pushed to)
const aiBase=c=>holdColumn(c)?c.col:lerpS(LINE,c.s);
// following: a car looks at least 30 m ahead (more at speed) for the nearest car in its own lane (the two footprints
// overlap sideways, with 0.4 m to spare) or in the lane it is moving into, and keeps a bumper gap of at least
// 1.5 m + 0.22 s of its own speed (about 8 m at 100 km/h, 19 m at 280 km/h); inside the last metre it never closes in
const FOL_LOOK=30,FOL_G0=1.5,FOL_T=0.22;
function updateAI(c,dt){if(CORE.aiPhys){updateAIPhys(c,dt);return}
  // lights out: each car reacts after its own delay (row by row from the front, with a little spread, see spawnCars)
  // and until then stays in its box
  const prof=PROFILES[c.ti];const prevS=c.s,prevD=c.d;const racing=raceT>(c.react||0);
  const i=Math.floor(c.s/DS)%N;const look=(i+Math.round(Math.max(c.v,10)*0.25/DS))%N;
  const hold=holdColumn(c),base=hold?c.col:lerpS(LINE,c.s);
  let target=Math.min(lerpS(prof,c.s),prof[look])*c.skill;const want=target;
  const zi=zoneAt(c.s);c.xmode=zi>=0&&c.v>30;c.otActive=c.otAvail&&zi>=0;if(c.otActive)target*=1.015;
  const pc=progress(c),lookD=Math.max(FOL_LOOK,c.v*0.6+10),dPlan=c.dT==null?c.d:c.dT;
  let fo=null,fg=Infinity;
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(g<=0||g>lookD+CAR_L||g>=fg)continue;
    if(Math.abs(o.d-c.d)<CAR_W+0.4||(g<CAR_L+12&&Math.abs(o.d-dPlan)<CAR_W+0.4)){fg=g;fo=o}}
  if(fo){const gap=fg-CAR_L,safe=FOL_G0+FOL_T*c.v,vAllow=Math.max(0,fo.v+(gap-safe)*1.5);if(vAllow<target)target=vAllow;
    if(gap<1)c.v=Math.min(c.v,Math.max(0,fo.v-(1-gap)*2))}
  // pulling out: held up by a slower car within 25 m, a car moves into a free lane beside it (the side nearer the middle
  // of the road first) and runs alongside instead of queuing on the racing line; the lane is free when no other car is
  // in it from 6 m behind to 20 m ahead of this car
  if(fo&&!fo.finished&&racing&&fg-CAR_L<25&&want>fo.v+1.5&&c.laneT<=0){
    const hwc=hwAt(c.s),sides=[fo.d+3.4,fo.d-3.4].sort((a,b)=>Math.abs(a)-Math.abs(b));
    const freeLane=dd=>Math.abs(dd)<hwc-1.2&&!cars.some(o=>{if(o===c||o===fo||Math.abs(o.y-c.y)>2.5)return false;const g=progress(o)-pc;return g>-(CAR_L+6)&&g<CAR_L+20&&Math.abs(o.d-dd)<CAR_W+0.6});
    for(const dd of sides)if(freeLane(dd)){c.lane=dd-base;c.laneT=hold?1.2:2.5;break}}
  c.laneT-=dt;if(c.laneT<=0)c.lane*=Math.pow(0.5,dt);
  if(!racing)target=0;if(c.finished&&raceT-c.finishT>2)target=Math.min(target,35);
  const v=c.v;const ClA=c.xmode?PHY.ClA_X:PHY.ClA_Z,CdA=c.xmode?PHY.CdA_X:PHY.CdA_Z;const k=0.5*PHY.rho*ClA/PHY.m;
  if(v<target){const P=(PHY.ice+PHY.ers*ersTaper(v*3.6,c.otActive)*0.85)*c.team.power;const a=Math.min(P/Math.max(v,4)/PHY.m,PHY.mu*c.team.grip*(PHY.g+k*v*v)*0.62)-0.5*PHY.rho*CdA*v*v/PHY.m-PHY.g*lerpS(GR,c.s);c.v=Math.min(target,v+Math.max(0,a)*dt*c.skill*(raceT<6&&c.launchK?c.launchK:1))}
  else{const a=PHY.mu*c.team.grip*(PHY.g+k*v*v)+0.5*PHY.rho*CdA*v*v/PHY.m;c.v=Math.max(target,v-a*dt)}
  c.s=wrapS(c.s+c.v*dt);
  const hwd=hwAt(c.s),holdNow=holdColumn(c);let dT=(holdNow?c.col:lerpS(LINE,c.s))+c.lane;
  // after the column hold, the way over to the racing line must be clear (no car beside it or just ahead in the lanes it
  // would cross); blocked half-way, it holds
  if(startPhase(c)&&racing&&!holdNow){const lo=Math.min(c.d,dT)-(CAR_W+0.4),hi=Math.max(c.d,dT)+(CAR_W+0.4);
    const blocked=cars.some(o=>{if(o===c||Math.abs(o.y-c.y)>2.5||Math.abs(o.d-c.d)<CAR_W*0.8)return false;const g=progress(o)-pc;return g>-(CAR_L+2)&&g<CAR_L+4+0.3*c.v&&o.d>lo&&o.d<hi});
    if(blocked)dT=c.d}
  // never steer into a car alongside: the target stays a car's width plus 0.6 m clear of it, on this car's side
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(Math.abs(g)>CAR_L+1)continue;const od=o.d-c.d,sd=Math.sign(od)||1;
    if(Math.sign(dT-c.d)===sd&&Math.abs(dT-o.d)<CAR_W+0.6)dT=o.d-sd*(CAR_W+0.6)}
  // pushed sideways by a contact: for a moment the car does not steer back towards the car it touched
  if(c.phT>0){c.phT-=dt;if((dT-c.phD)*c.phS<0)dT=c.phD}
  dT=clamp(dT,-(hwd-1.1),hwd-1.1);c.dT=dT;c.d+=(dT-c.d)*(1-Math.exp(-dt*1.4*Math.min(1,c.v/14)));
  if(c.dv){c.d+=c.dv*dt;c.dv*=Math.exp(-dt*5);if(Math.abs(c.dv)<0.02)c.dv=0} // sideways drift from a contact, fading
  c.d=clamp(c.d,-(hwd-0.9),hwd-0.9);c.dvel=(c.d-prevD)/dt;
  at(c.s,c.d,tmp);const ph=c.h;c.x=tmp.x;c.z=tmp.z;let dh=tmp.h-ph;dh=wrapPi(dh);c.h=ph+dh*(1-Math.exp(-dt*12));c.yaw=dh/Math.max(dt,1e-4);
  // body height, pitch and roll from the ground under the four contact patches (same as the player's car)
  c.idx=tmp.i;rideHeight(c,dt);
  c.aero+=((c.xmode?1:0)-c.aero)*Math.min(1,dt*5);c.idx=i;
  advanceTiming(c,prevS);
}
// ---- car-to-car contact: every pair (player and computer cars alike), each car a rectangle of its footprint, 5.5 m
// long and 2.0 m wide, turned with the car. Runs inside every fixed physics step (1/120 s), so it behaves the same at
// any frame rate (30, 60 or 120 FPS run the same steps):
// 1) contactPredict, before the cars move: where each pair will be one step on at its present velocity; a pair that
//    would overlap and is closing loses its closing speed (nose to tail: all of it from the car behind)
// 2) contactResolve, after the move: a pair that still overlaps is pushed apart along the shortest way out (the axis of
//    least overlap of the two rectangles) until they no longer overlap; nose to tail only the car behind moves back and
//    slows to the speed of the car ahead (it cannot keep pushing forward), side by side both move half the way and the
//    closing speed is taken out of both. A computer car pushed sideways keeps the spot it was pushed to for 0.8 s (its
//    steering and the racing line cannot pull it back into the other car)
const CAR_L=5.5,CAR_W=2.0,CON_E=0.1,CON_MAXP=1.5;
// separating-axis test of two footprints at the given centres: depth 0 when apart, else the smallest overlap on the four
// axes and that axis (pointing from a to b), the shortest way to separate them
const _sat={pen:0,nx:0,nz:0};
function footSAT(a,ax,az,b,bx,bz){const dx=bx-ax,dz=bz-az,fa=Math.sin(a.h),ga=Math.cos(a.h),fb=Math.sin(b.h),gb=Math.cos(b.h);let m=Infinity,mx=0,mz=0;
  for(let k=0;k<4;k++){const ux=k===0?fa:k===1?ga:k===2?fb:gb,uz=k===0?ga:k===1?-fa:k===2?gb:-fb;
    const o=CAR_L/2*(Math.abs(fa*ux+ga*uz)+Math.abs(fb*ux+gb*uz))+CAR_W/2*(Math.abs(ga*ux-fa*uz)+Math.abs(gb*ux-fb*uz))-Math.abs(dx*ux+dz*uz);
    if(o<=0){_sat.pen=0;return _sat}if(o<m){m=o;const sg=dx*ux+dz*uz<0?-1:1;mx=ux*sg;mz=uz*sg}}
  _sat.pen=m;_sat.nx=mx;_sat.nz=mz;return _sat}
// world velocity: speed along the heading, plus a computer car's sideways speed (its +d side is (cos h, -sin h))
// moved by the car physics (the player's car; computer cars too with ?core=java or ?aiphys=1, except on the formation lap,
// which they drive along the track as before) or along the track (s, d)
const carPhys=c=>c.me||(CORE.aiPhys&&!FORM.on);
const _cvel=[0,0];function carVel(c){const f=Math.sin(c.h),g=Math.cos(c.h),l=carPhys(c)?0:(c.dvel||0);_cvel[0]=c.v*f+l*g;_cvel[1]=c.v*g-l*f;return _cvel}
// a change of world velocity: along the car into its speed; across it, a computer car drifts sideways (fading) and
// the player's car (which has no sideways speed of its own) is moved by the position correction alone
function addVel(c,jx,jz){const f=Math.sin(c.h),g=Math.cos(c.h),lon=jx*f+jz*g,lat=jx*g-jz*f;if(carPhys(c))c.v+=lon;else{c.v=Math.max(0,c.v+lon);c.dv=(c.dv||0)+lat;c.dvel=(c.dvel||0)+lat}}
function addPos(c,mx,mz){const s0=c.s;
  if(carPhys(c)){c.x+=mx;c.z+=mz;trackLocate(c)}
  else{const f=Math.sin(c.h),g=Math.cos(c.h),hw=hwAt(c.s)-0.9;c.s=wrapS(c.s+mx*f+mz*g);c.d=clamp(c.d+mx*g-mz*f,-hw,hw);at(c.s,c.d,tmp);c.x=tmp.x;c.z=tmp.z}
  if(state==='race')advanceTiming(c,s0)} // a push across the line or a sector mark still counts
const conPair=(A,B)=>Math.abs(A.y-B.y)<=2.5&&(B.x-A.x)**2+(B.z-A.z)**2<49;
// nose to tail or side by side: the shortest way apart (nx,nz, from A to B) against the direction both cars travel;
// returns the car behind (or null when they are side by side)
function rearOf(A,B,nx,nz){const fx=Math.sin(A.h)+Math.sin(B.h),fz=Math.cos(A.h)+Math.cos(B.h),l=Math.hypot(fx,fz);if(l<1e-3)return null;
  const al=(nx*fx+nz*fz)/l;if(Math.abs(al)<0.6)return null;return al>0?A:B}
// takes the closing speed out of a pair: nose to tail all of it from the car behind (it slows, the car ahead is not
// pushed on), side by side shared evenly with a little bounce
function unClose(A,B,nx,nz,vn){const R=rearOf(A,B,nx,nz);
  if(R){const fr=Math.max(0.3,Math.abs(Math.sin(R.h)*nx+Math.cos(R.h)*nz));R.v=Math.max(0,R.v+vn*(1+CON_E)/fr);return}
  const j=-(1+CON_E)*vn/2;addVel(A,-j*nx,-j*nz);addVel(B,j*nx,j*nz)}
function contactPredict(h){for(let a=0;a<cars.length;a++){const A=cars[a];for(let b=a+1;b<cars.length;b++){const B=cars[b];if(!conPair(A,B))continue;
  const av=carVel(A),avx=av[0],avz=av[1],bv=carVel(B),bvx=bv[0],bvz=bv[1],ax=A.x+avx*h,az=A.z+avz*h,bx=B.x+bvx*h,bz=B.z+bvz*h;
  const q=footSAT(A,ax,az,B,bx,bz);if(!q.pen)continue;const nx=q.nx,nz=q.nz,vn=(bvx-avx)*nx+(bvz-avz)*nz;if(vn>=0)continue;unClose(A,B,nx,nz,vn)}}}
// moves a car by up to m along sg·(nx,nz), within its budget for this step; returns how far it really went along that
// line (a computer car already at the edge of the road cannot go further sideways)
function shove(c,sg,m,nx,nz){m=Math.min(m,CON_MAXP-c.pushT);if(m<=1e-5)return 0;const x0=c.x,z0=c.z;addPos(c,sg*m*nx,sg*m*nz);const got=Math.abs((c.x-x0)*nx+(c.z-z0)*nz);c.pushT+=got;return got}
function contactResolve(h){for(const c of cars)c.pushT=0;
  for(let pass=0;pass<6;pass++){let any=false;for(let a=0;a<cars.length;a++){const A=cars[a];for(let b=a+1;b<cars.length;b++){const B=cars[b];if(!conPair(A,B))continue;
    const q=footSAT(A,A.x,A.z,B,B.x,B.z);if(!q.pen)continue;any=true;const nx=q.nx,nz=q.nz,want=q.pen+0.005,R=rearOf(A,B,nx,nz),dA0=A.d,dB0=B.d;
    if(R){const F=R===A?B:A,sg=R===A?-1:1;let got=shove(R,sg,want,nx,nz);if(got<want-1e-4)shove(F,-sg,want-got,nx,nz)} // the car behind backs off; what it cannot take, the car ahead
    else{let got=shove(A,-1,want/2,nx,nz);got+=shove(B,1,want-got,nx,nz);if(got<want-1e-4)shove(A,-1,want-got,nx,nz)}
    const av=carVel(A),avx=av[0],avz=av[1],bv=carVel(B),vn=(bv[0]-avx)*nx+(bv[1]-avz)*nz;if(vn<0)unClose(A,B,nx,nz,vn);
    if(R){const F=R===A?B:A;if(R.v>F.v)R.v=F.v} // nose to tail: the car behind is no faster than the car ahead
    for(const [C,d0] of [[A,dA0],[B,dB0]])if(!C.me&&Math.abs(C.d-d0)>0.005){const sd=Math.sign(C.d-d0);C.phT=0.8;C.phD=C.d;C.phS=sd;C.lane=C.d-aiBase(C);C.laneT=Math.max(C.laneT,0.8);C.dT=C.d}
    if((A.me||B.me)&&raceT>0&&vn<-3)buzz(20)}}if(!any)break}}

// ---- computer cars on the car physics (?core=java, or ?aiphys=1): the decisions are the same as above (target speed from
// the team's speed profile and skill, following, pulling out, the grid column at the start, keeping clear of a car
// alongside), but instead of moving the car along the track they become throttle, brake and steering for the physics
// core, which then moves every computer car in one batch (aiFlush, after the loop in simStep) ----
// pace on the physics: the team's speed profile (the same one the kinematic cars use) with a margin, about what a driver
// who follows the racing line cleanly reaches with this car (the profile assumes the perfect line at the grip limit)
const AI_PHYS_PACE=0.95;
const AI_PHYS_SET=Object.assign({},AI_SETUP,{aeroAuto:false});
// the steering lock shrinks with speed (0.34 rad / (1 + v/24), carphys.js): in a hairpin the lock, not the grip, sets the
// speed. Per sample, the curvature of the racing line itself (a circle through the points 15 m before and after) and the
// speed at which 90 % of the lock still follows it, with a gentle braking curve (8 m/s²) before it. Rebuilt whenever a
// new track is loaded.
let aiLockRef=null,aiLockV=null;
function aiLockSpeeds(){if(aiLockRef===PX)return aiLockV;aiLockRef=PX;const v=new Float32Array(N),P=new Float64Array(2*N),q={},w=Math.max(1,Math.round(15/DS));
  for(let i=0;i<N;i++){at(i*DS,LINE[i],q);P[2*i]=q.x;P[2*i+1]=q.z}
  for(let i=0;i<N;i++){const a=(i-w+N)%N,b=(i+w)%N,ax=P[2*a],az=P[2*a+1],bx=P[2*i],bz=P[2*i+1],cx=P[2*b],cz=P[2*b+1];
    const cr=Math.abs((bx-ax)*(cz-az)-(bz-az)*(cx-ax)),kap=2*cr/Math.max(1e-6,Math.hypot(bx-ax,bz-az)*Math.hypot(cx-bx,cz-bz)*Math.hypot(cx-ax,cz-az));
    const need=Math.atan(kap*PHY.wb);v[i]=need>1e-4?Math.min(100,Math.max(5,24*(0.34*0.9/need-1))):100}
  for(let pass=0;pass<2;pass++)for(let c=N-1;c>=0;c--){const j=(c+1)%N,vp=Math.sqrt(v[j]*v[j]+2*8*DS);if(v[c]>vp)v[c]=vp}
  return aiLockV=v}
const _aiQ=[],_aiU=[],_aiSet=[],_aiPrev=[],_aiEnv={live:false,racing:false,raceT:0,simT:0,formOn:false,tut:false},_aiAt={};
// steering towards a point on the track a speed-dependent distance ahead (pure pursuit), lateral offset dOff from the line
function aiSteerTo(c,s0,dAt){const v=Math.abs(c.v),Ld=clamp(v*0.5,5,30),sa=s0+Ld,q=at(sa,dAt,_aiAt);
  let a=Math.atan2(q.x-c.x,q.z-c.z)-c.h;a=wrapPi(a);const kap=2*Math.sin(a)/Ld,steerMax=0.34/(1+v/24);
  return clamp(Math.atan(kap*PHY.wb)/steerMax,-1,1)}
function updateAIPhys(c,dt){
  const prof=PROFILES[c.ti];const racing=raceT>(c.react||0);
  const i=c.idx|0;
  const hold=holdColumn(c),base=hold?c.col:lerpS(LINE,c.s);
  let target=Math.min(Math.min(lerpS(prof,c.s),prof[(i+4)%N])*c.skill*AI_PHYS_PACE,aiLockSpeeds()[(i+4)%N]);const want=target;
  const zi=zoneAt(c.s);const otWant=c.otAvail&&zi>=0;if(otWant)target*=1.015;
  const pc=progress(c),lookD=Math.max(FOL_LOOK,c.v*0.6+10),dPlan=c.dT==null?c.d:c.dT;
  let fo=null,fg=Infinity;
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(g<=0||g>lookD+CAR_L||g>=fg)continue;
    if(Math.abs(o.d-c.d)<CAR_W+0.4||(g<CAR_L+12&&Math.abs(o.d-dPlan)<CAR_W+0.4)){fg=g;fo=o}}
  if(fo){const gap=fg-CAR_L,safe=FOL_G0+FOL_T*c.v,vAllow=Math.max(0,fo.v+(gap-safe)*1.5);if(vAllow<target)target=vAllow;
    if(gap<1)target=Math.min(target,Math.max(0,fo.v-(1-gap)*2))}
  if(fo&&!fo.finished&&racing&&fg-CAR_L<25&&want>fo.v+1.5&&c.laneT<=0){
    const hwc=hwAt(c.s),sides=[fo.d+3.4,fo.d-3.4].sort((a,b)=>Math.abs(a)-Math.abs(b));
    const freeLane=dd=>Math.abs(dd)<hwc-1.2&&!cars.some(o=>{if(o===c||o===fo||Math.abs(o.y-c.y)>2.5)return false;const g=progress(o)-pc;return g>-(CAR_L+6)&&g<CAR_L+20&&Math.abs(o.d-dd)<CAR_W+0.6});
    for(const dd of sides)if(freeLane(dd)){c.lane=dd-base;c.laneT=hold?1.2:2.5;break}}
  c.laneT-=dt;if(c.laneT<=0)c.lane*=Math.pow(0.5,dt);
  if(!racing)target=0;if(c.finished&&raceT-c.finishT>2)target=Math.min(target,35);
  // where across the track it wants to be (same rules as the kinematic cars)
  const hwd=hwAt(c.s);let dT=base+c.lane;
  if(startPhase(c)&&racing&&!hold){const lo=Math.min(c.d,dT)-(CAR_W+0.4),hi=Math.max(c.d,dT)+(CAR_W+0.4);
    const blocked=cars.some(o=>{if(o===c||Math.abs(o.y-c.y)>2.5||Math.abs(o.d-c.d)<CAR_W*0.8)return false;const g=progress(o)-pc;return g>-(CAR_L+2)&&g<CAR_L+4+0.3*c.v&&o.d>lo&&o.d<hi});
    if(blocked)dT=c.d}
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(Math.abs(g)>CAR_L+1)continue;const od=o.d-c.d,sd=Math.sign(od)||1;
    if(Math.sign(dT-c.d)===sd&&Math.abs(dT-o.d)<CAR_W+0.6)dT=o.d-sd*(CAR_W+0.6)}
  if(c.phT>0){c.phT-=dt;if((dT-c.phD)*c.phS<0)dT=c.phD}
  dT=clamp(dT,-(hwd-1.1),hwd-1.1);c.dT=dT;
  // throttle and brake: hold the target speed (a feed-forward for drag and rolling resistance, plus the error), brake
  // hard as soon as it is above it; never brake at a standstill (that would select reverse)
  const v=c.v,vt=target,e=vt-v;
  let thr=e>0.5?clamp(e*0.3,0.2,1):0,brk=e<-1&&v>0.6?clamp(-e*0.15,0.1,1):0;if(vt<=0.01){thr=0;brk=v>0.7?Math.max(brk,0.6):0}
  if(raceT<6&&c.launchK)thr*=c.launchK;
  // steering: towards the point on its line a little way ahead (the offset from the line carries forward)
  const off=dT-base,sAhead=c.s+clamp(Math.abs(v)*0.5,5,30),dAhead=clamp((hold?c.col:lerpS(LINE,sAhead))+off,-(hwAt(sAhead)-1.1),hwAt(sAhead)-1.1);
  const st0=v>0.3?aiSteerTo(c,c.s,dAhead):0;
  // the same steering response as a driver's analog input (carphys.js carControls: dead zone, lag and rate limit)
  {const hs=clamp((Math.abs(v)*3.6-80)/220,0,1),dz=0.1+0.03*hs,a=Math.abs(st0),st=a<dz?0:Math.sign(st0)*Math.pow((a-dz)/(1-dz),1+0.45*hs),k=lerp(16,9,hs),maxR=lerp(5.5,2.6,hs);
   c.steer+=clamp((st-c.steer)*Math.min(1,dt*k),-maxR*dt,maxR*dt)}
  const k=_aiQ.length;_aiQ.push(c);_aiPrev[k]=c.s;
  const u=_aiU[k]||(_aiU[k]={thr:0,brk:0,cin:false,xPress:false,shift:0,rnd:null,otOn:false,ap:false,fa:false});
  u.thr=thr;u.brk=brk;u.otOn=otWant;u.rnd=rngNext(c);_aiSet[k]=AI_PHYS_SET}
// moves every computer car queued this step through the physics core (one batch), then lap timing
function aiFlush(dt){const n=_aiQ.length;if(!n)return;const env=physEnvNow(_aiEnv);
  CORE.physicsMany(_aiQ,_aiU,_aiSet,env,dt); // uses the first n entries of the reused input arrays
  for(let k=0;k<n;k++){const c=_aiQ[k];c.dvel=0;advanceTiming(c,_aiPrev[k])}_aiQ.length=0}
