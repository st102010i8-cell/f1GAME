'use strict';
/* Grid 2026 — 電腦車 */
/* ================= AI ================= */
const tmp={};
// the first corner: where the opening run ends (the computer cars hold their grid column until the racing line is free)
let T1S=400;
function findT1(){const g=opts.mode==='race'?gridLine():0;T1S=g+400;for(let i=Math.round((g+30)/DS);i<N*0.5;i++)if(Math.abs(KS[i])>1/250){T1S=i*DS;break}}
const startPhase=c=>c.laps<0||(c.laps===0&&c.s<T1S);
function updateAI(c,dt){
  // lights out: each car reacts after its own delay (front rows first, with a little spread, see spawnCars) and until
  // then stays in its box
  const prof=PROFILES[c.ti];const prevS=c.s,prevD=c.d;const racing=raceT>(c.react||0);
  const i=Math.floor(c.s/DS)%N;const look=(i+Math.round(Math.max(c.v,10)*0.25/DS))%N;
  const lineAt=lerpS(LINE,c.s); // the racing line and the speed profile between the two samples either side
  let target=Math.min(lerpS(prof,c.s),prof[look])*c.skill;
  const zi=zoneAt(c.s);c.xmode=zi>=0&&c.v>30;c.otActive=c.otAvail&&zi>=0;if(c.otActive)target*=1.015;
  let block=null,bg=Infinity;const pc=progress(c);
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(g>0&&g<Math.max(18,c.v*0.9)&&Math.abs(o.d-c.d)<2.3&&g<bg){bg=g;block=o}}
  if(block&&!block.finished){const desired=block.d>0?block.d-3.4:block.d+3.4;const alt=block.d>0?block.d+3.4:block.d-3.4;
    const hwc=hwAt(c.s),free=dd=>Math.abs(dd)<hwc-1.2&&!cars.some(o=>o!==c&&o!==block&&Math.abs(progress(o)-pc)<10&&Math.abs(o.d-dd)<2.4);
    if(c.laneT<=0){if(free(desired)){c.lane=desired-lineAt;c.laneT=2.5}else if(free(alt)){c.lane=alt-lineAt;c.laneT=2.5}}
    }
  // following: the nearest car ahead whose footprint overlaps this one's lane sets the speed, so the gap bumper to
  // bumper never shrinks below 1.2 m + 0.12 s of speed; a car never drives into the spot the car ahead still holds
  {let fo=null,fg=Infinity;for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(g>0&&g<80&&Math.abs(o.d-c.d)<CAR_W+0.5&&g<fg){fg=g;fo=o}}
    if(fo){const gap=fg-CAR_L,safe=1.2+0.12*c.v,vAllow=Math.max(0,fo.v+(gap-safe)*1.6);if(vAllow<target)target=vAllow;if(gap<safe*0.5)c.v=Math.min(c.v,Math.max(0,fo.v+(gap-safe*0.5)*2))}}
  c.laneT-=dt;if(c.laneT<=0)c.lane*=Math.pow(0.5,dt);
  if(!racing)target=0;if(c.finished&&raceT-c.finishT>2)target=Math.min(target,35);
  const v=c.v;const ClA=c.xmode?PHY.ClA_X:PHY.ClA_Z,CdA=c.xmode?PHY.CdA_X:PHY.CdA_Z;const k=0.5*PHY.rho*ClA/PHY.m;
  if(v<target){const P=(PHY.ice+PHY.ers*ersTaper(v*3.6,c.otActive)*0.85)*c.team.power;const a=Math.min(P/Math.max(v,4)/PHY.m,PHY.mu*c.team.grip*(PHY.g+k*v*v)*0.62)-0.5*PHY.rho*CdA*v*v/PHY.m-PHY.g*lerpS(GR,c.s);c.v=Math.min(target,v+Math.max(0,a)*dt*c.skill*(raceT<6&&c.launchK?c.launchK:1))}
  else{const a=PHY.mu*c.team.grip*(PHY.g+k*v*v)+0.5*PHY.rho*CdA*v*v/PHY.m;c.v=Math.max(target,v-a*dt)}
  c.s=wrapS(c.s+c.v*dt);
  const hwd=hwAt(c.s);let dT=lerpS(LINE,c.s)+c.lane;
  // the opening run to the first corner: a car keeps its grid column and only moves over to the racing line once
  // the way across is clear (no car beside it or just ahead in the lanes it would cross); blocked half-way, it holds
  if(startPhase(c)&&racing){const lo=Math.min(c.d,dT)-(CAR_W+0.4),hi=Math.max(c.d,dT)+(CAR_W+0.4);
    const blocked=cars.some(o=>{if(o===c||Math.abs(o.y-c.y)>2.5||Math.abs(o.d-c.d)<CAR_W*0.8)return false;const g=progress(o)-pc;return g>-(CAR_L+2)&&g<CAR_L+4+0.3*c.v&&o.d>lo&&o.d<hi});
    if(blocked)dT=c.d}
  // never steer into a car alongside: the target stays a car's width plus 0.6 m clear of it, on this car's side
  for(const o of cars){if(o===c||Math.abs(o.y-c.y)>2.5)continue;const g=progress(o)-pc;if(Math.abs(g)>CAR_L+1)continue;const od=o.d-c.d,sd=Math.sign(od)||1;
    if(Math.sign(dT-c.d)===sd&&Math.abs(dT-o.d)<CAR_W+0.6)dT=o.d-sd*(CAR_W+0.6)}
  dT=clamp(dT,-(hwd-1.1),hwd-1.1);c.d+=(dT-c.d)*(1-Math.exp(-dt*1.4*Math.min(1,c.v/14)));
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
// any frame rate:
// 1) contactPredict, before the cars move: where each pair will be one step on at its present velocity; a pair that
//    would overlap and is closing loses its closing speed along the line between the two centres (shared evenly,
//    with a little bounce)
// 2) contactResolve, after the move: a pair that still overlaps is pushed apart along the line between the centres by
//    the overlap measured on that line (at most 0.3 m per car per step: never a jump), its closing speed is taken out
//    again, and a computer car pushed sideways shifts its line away for a moment instead of steering straight back
const CAR_L=5.5,CAR_W=2.0,CON_E=0.15,CON_MAXP=0.3;
// separating-axis test of two footprints at the given centres: 0 when apart, else the smallest overlap on the 4 axes
function footOverlap(a,ax,az,b,bx,bz){const dx=bx-ax,dz=bz-az,fa=Math.sin(a.h),ga=Math.cos(a.h),fb=Math.sin(b.h),gb=Math.cos(b.h);let m=Infinity;
  for(let k=0;k<4;k++){const ux=k===0?fa:k===1?ga:k===2?fb:gb,uz=k===0?ga:k===1?-fa:k===2?gb:-fb;
    const o=CAR_L/2*(Math.abs(fa*ux+ga*uz)+Math.abs(fb*ux+gb*uz))+CAR_W/2*(Math.abs(ga*ux-fa*uz)+Math.abs(gb*ux-fb*uz))-Math.abs(dx*ux+dz*uz);if(o<=0)return 0;if(o<m)m=o}return m}
// half-extent of a footprint along the unit direction (nx,nz)
const footR=(c,nx,nz)=>{const f=Math.sin(c.h),g=Math.cos(c.h);return CAR_L/2*Math.abs(f*nx+g*nz)+CAR_W/2*Math.abs(g*nx-f*nz)};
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
function contactPredict(h){for(let a=0;a<cars.length;a++){const A=cars[a];for(let b=a+1;b<cars.length;b++){const B=cars[b];if(!conPair(A,B))continue;
  const av=carVel(A),avx=av[0],avz=av[1],bv=carVel(B),bvx=bv[0],bvz=bv[1],ax=A.x+avx*h,az=A.z+avz*h,bx=B.x+bvx*h,bz=B.z+bvz*h;if(!footOverlap(A,ax,az,B,bx,bz))continue;
  let nx=bx-ax,nz=bz-az;const l=Math.hypot(nx,nz);if(l<1e-4)continue;nx/=l;nz/=l;const vn=(bvx-avx)*nx+(bvz-avz)*nz;if(vn>=0)continue;
  const j=-(1+CON_E)*vn/2;addVel(A,-j*nx,-j*nz);addVel(B,j*nx,j*nz)}}}
// moves a car by up to m along sg·(nx,nz), within its 0.3 m budget for this step; returns how far it really went
// along that line (a computer car already at the edge of the road cannot go further sideways)
function shove(c,sg,m,nx,nz){m=Math.min(m,CON_MAXP-c.pushT);if(m<=1e-5)return 0;const x0=c.x,z0=c.z;addPos(c,sg*m*nx,sg*m*nz);const got=Math.abs((c.x-x0)*nx+(c.z-z0)*nz);c.pushT+=got;return got}
function contactResolve(h){for(const c of cars)c.pushT=0;
  for(let pass=0;pass<4;pass++){let any=false;for(let a=0;a<cars.length;a++){const A=cars[a];for(let b=a+1;b<cars.length;b++){const B=cars[b];if(!conPair(A,B)||!footOverlap(A,A.x,A.z,B,B.x,B.z))continue;
    let nx=B.x-A.x,nz=B.z-A.z;const dist=Math.hypot(nx,nz);if(dist<1e-4){nx=Math.cos(A.h);nz=-Math.sin(A.h)}else{nx/=dist;nz/=dist}
    const pen=footR(A,nx,nz)+footR(B,nx,nz)-dist;if(pen<=0)continue;any=true;
    // shared evenly; a share one car cannot take (budget used, or at the road edge) goes to the other
    const want=pen+0.01;let got=shove(A,-1,want/2,nx,nz);got+=shove(B,1,want-got,nx,nz);if(got<want-1e-4)shove(A,-1,want-got,nx,nz);
    const av=carVel(A),avx=av[0],avz=av[1],bv=carVel(B),vn=(bv[0]-avx)*nx+(bv[1]-avz)*nz;if(vn<0){const j=-(1+CON_E)*vn/2;addVel(A,-j*nx,-j*nz);addVel(B,j*nx,j*nz)}
    for(const [C,sg] of [[A,-1],[B,1]])if(!C.me){const f=Math.sin(C.h),g=Math.cos(C.h),lat=sg*(nx*g-nz*f);if(Math.abs(lat)>0.3){C.lane=C.d-lerpS(LINE,C.s)+Math.sign(lat)*0.5;C.laneT=Math.max(C.laneT,1.2)}}
    if((A.me||B.me)&&raceT>0&&vn<-3)buzz(20)}}if(!any)break}}
