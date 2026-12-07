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
function updateAI(c,dt){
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
  at(c.s,c.d,tmp);const ph=c.h;c.x=tmp.x;c.z=tmp.z;let dh=tmp.h-ph;dh=((dh+Math.PI)%(2*Math.PI)+2*Math.PI)%(2*Math.PI)-Math.PI;c.h=ph+dh*(1-Math.exp(-dt*12));c.yaw=dh/Math.max(dt,1e-4);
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
function footOverlap(a,ax,az,b,bx,bz){return footSAT(a,ax,az,b,bx,bz).pen}
// world velocity: speed along the heading, plus a computer car's sideways speed (its +d side is (cos h, -sin h))
const _cvel=[0,0];function carVel(c){const f=Math.sin(c.h),g=Math.cos(c.h),l=c.me?0:(c.dvel||0);_cvel[0]=c.v*f+l*g;_cvel[1]=c.v*g-l*f;return _cvel}
// a change of world velocity: along the car into its speed; across it, a computer car drifts sideways (fading) and
// the player's car (which has no sideways speed of its own) is moved by the position correction alone
function addVel(c,jx,jz){const f=Math.sin(c.h),g=Math.cos(c.h),lon=jx*f+jz*g,lat=jx*g-jz*f;if(c.me)c.v+=lon;else{c.v=Math.max(0,c.v+lon);c.dv=(c.dv||0)+lat;c.dvel=(c.dvel||0)+lat}}
function addPos(c,mx,mz){const s0=c.s;
  if(c.me){c.x+=mx;c.z+=mz;trackLocate(c)}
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
