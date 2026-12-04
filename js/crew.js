'use strict';
/* Grid 2026 — 選車隊畫面車庫裡的維修人員 */
/* ================= GARAGE CREW ================= */
// Eight low-poly crew members around the garage car (four on low quality), in the selected team's kit: shirt and
// helmet / cap in the team colour, sleeves in the second colour, dark trousers, gloves. All box parts of all crew are one
// InstancedMesh with a colour per instance; heads, helmets and caps one each (four draw calls for the whole crew),
// placed from a small skeleton per person: legs and torso by angles,
// arms by two-bone IK to a hand target, so hands stay on the tyre blanket, the jack, the laptop, the keyboard, the tablet
// or the wing.
// Every station is outside the car's path through the garage (|x| > 1.05: the car backs out through the rear passage
// and drives in on the centre line during a team change); the two who touch the car pull their hands back while it moves.
// Each person moves like a small agent on the garage clock: speed eases up (2 m/s²) and down (1.6 m/s², so they stop
// exactly on their mark), feet follow the distance actually covered, the body turns on a spring, and stopping ends with
// a small sway of the upper body. Intro: they stand back and walk to their stations once the lights are on. Team change:
// the four wheel crew stand up, step back to the sides while the cars swap and walk back to kneel once the new car has
// stopped; the jack man, the technician and the engineers stay (the one at the engineers' desk is seated from the start
// and never walks). Low quality: everyone is placed at once (no walking),
// only the hands come off the car while it moves. Idle (mid / high quality, motion allowed): breathing, a look around now
// and then, one wipes the front wing. Nothing is allocated per frame (poses and targets are reused objects).
// High quality: the crew and what they hold cast soft shadows (the garage's spot light).
// Everything (geometry, materials, instance buffers) is listed in GRG.own and disposed with the garage.
const CREW_UP=0.28,CREW_LO=0.27;                // upper arm, forearm (to the hand bone)
const CREW_VMAX=1.25,CREW_ACC=2.0,CREW_DEC=1.6,CREW_STRIDE=0.72; // walking: top speed, speed up / slow down (m/s²), metres per step
const CREW_KNEEL=0.4,CREW_RISE=0.3,CREW_ASIDE=2.5;   // station pose blend in / out (s); wheel crew step back to |x| = 2.5 m
// stations (garage metres; the car's nose is +z) — yaw: the way the person faces (0 = +z)
const CREW_DEF=[
  // the wheel crew kneel at the outer corner of each tyre (front ones ahead of it, rear ones behind it), so the car's side
  // stays in view; hands on the tyre blanket and on the wing end or on a spare tyre in its blanket lying beside them
  {k:'fr',pose:'kneel',x:1.56,z:2.32,yaw:-Math.PI/2,hat:'helm',low:true,from:[3.8,3.4],skin:0,R:[1.02,0.55,1.95],L:[1.03,0.42,2.46]},
  {k:'fl',pose:'kneel',x:-1.56,z:2.32,yaw:Math.PI/2,hat:'helm',low:false,from:[-3.8,3.4],skin:3,L:[-1.02,0.55,1.95],R:[-1.03,0.42,2.46],wipe:true},
  {k:'rr',pose:'kneel',x:1.56,z:-2.2,yaw:-Math.PI/2,hat:'helm',low:false,from:[3.9,-1.2],skin:5,L:[1.02,0.55,-1.85],R:[1.62,0.47,-2.72],spare:[1.68,-2.97]},
  {k:'rl',pose:'kneel',x:-1.56,z:-2.2,yaw:Math.PI/2,hat:'helm',low:true,from:[-3.9,-1.2],skin:1,R:[-1.02,0.55,-1.85],L:[-1.62,0.47,-2.72],spare:[-1.68,-2.97]},
  // the front jack man, off to the side of the nose so it stays in view from the front; the jack's cradle sits across the nose
  {k:'jack',pose:'jack',x:-1.05,z:3.55,face:[-0.08,2.84],hat:'helm',low:true,from:[-3.0,5.8],skin:4},
  // a technician at a laptop on the left worktop (between the wall screens), the race engineer (headset, tablet) at the
  // back, and a data engineer seated at the engineers' desk (keyboard and mouse, headset; mid / high, where the desk is)
  {k:'tech',pose:'laptop',x:-10.05,z:6.3,yaw:-Math.PI/2,hat:'cap',low:false,from:[-7.4,4.2],skin:2,cart:[-10.52,6.3],bench:true},
  {k:'eng',pose:'tablet',x:-3.4,z:-10.4,face:[0,-2],hat:'cap',phones:true,low:true,from:[-3.0,-7.6],skin:7},
  {k:'desk',pose:'seat',x:-9.85,z:-7.0,yaw:-Math.PI/2,hat:'cap',phones:true,low:false,fixed:true,from:[-9.85,-7.0],skin:6},
];
const CREW_SKIN=['#e6bf9f','#c08b68','#8b5b3d','#f0d0b5','#a8714f','#6c4430','#d8a885','#b6805f'];

// ---- skeleton ----
function crewRig(){const o=()=>new THREE.Object3D(),R={root:o(),hips:o(),torso:o(),neck:o(),head:o()};
  R.root.add(R.hips);R.hips.add(R.torso);R.torso.add(R.neck);R.neck.add(R.head);R.torso.position.y=0.05;R.neck.position.y=0.52;
  R.torso.rotation.order='YXZ';R.head.rotation.order='YXZ';
  [['L',1],['R',-1]].forEach(([n,s])=>{const sh=o(),el=o(),hd=o();sh.position.set(s*0.215,0.47,0);el.position.y=-CREW_UP;hd.position.y=-CREW_LO;R.torso.add(sh);sh.add(el);el.add(hd);
    const hp=o(),kn=o(),ft=o();hp.position.set(s*0.1,0,0);kn.position.y=-0.44;ft.position.y=-0.44;R.hips.add(hp);hp.add(kn);kn.add(ft);
    R['sh'+n]=sh;R['el'+n]=el;R['hd'+n]=hd;R['hp'+n]=hp;R['kn'+n]=kn;R['ft'+n]=ft});
  return R}
// body parts: [mesh key, bone, position, scale, rotation x]
const CREW_BODY=[['skin','head',[0,0.13,0.01],[0.1,0.118,0.108]],['shirt','torso',[0,0.27,0],[0.4,0.5,0.23]],['acc','torso',[0,0.39,0],[0.41,0.06,0.24]],
  ['pants','hips',[0,0.02,0],[0.34,0.2,0.21]]];
['L','R'].forEach(n=>CREW_BODY.push(['acc','sh'+n,[0,-0.14,0],[0.1,0.29,0.11]],['acc','el'+n,[0,-0.13,0],[0.088,0.26,0.092]],['glove','hd'+n,[0,-0.05,0.008],[0.09,0.11,0.065]],
  ['pants','hp'+n,[0,-0.21,0],[0.155,0.45,0.165]],['pants','kn'+n,[0,-0.21,0],[0.125,0.44,0.135]],['shoe','ft'+n,[0,-0.05,0.06],[0.115,0.09,0.27]]));
const CREW_HAT={helm:[['dome','head',[0,0.14,0],[0.135,0.145,0.148]],['visor','head',[0,0.112,0.118],[0.2,0.075,0.06]],['acc','head',[0,0.24,0.01],[0.035,0.06,0.25]]],
  cap:[['cap','head',[0,0.155,0.006],[0.113,0.088,0.12]],['brim','head',[0,0.162,0.128],[0.17,0.016,0.1],-0.12]]};
const CREW_PHONES=[['phones','head',[0.118,0.13,0],[0.05,0.1,0.09]],['phones','head',[-0.118,0.13,0],[0.05,0.1,0.09]],['phones','head',[0,0.262,0],[0.21,0.025,0.04]],
  ['phones','head',[0.11,0.21,0],[0.025,0.1,0.035]],['phones','head',[-0.11,0.21,0],[0.025,0.1,0.035]]];

// world point → the person's own frame (x = their left, z = ahead)
function crewLocal(d,x,y,z){const c=Math.cos(d.yaw),s=Math.sin(d.yaw),dx=x-d.x,dz=z-d.z;return [dx*c-dz*s,y,dx*s+dz*c]}
function crewWorld(d,x,y,z){const c=Math.cos(d.yaw),s=Math.sin(d.yaw);return [d.x+x*c+z*s,y,d.z-x*s+z*c]}

// ---- poses: plain numbers, so two poses blend by lerp; hands are IK targets in the person's frame ----
const CREW_STAND={h:0.965,lean:0.04,side:0,twist:0,hy:0,hp:0.05,lh:0.02,lk:0.04,la:-0.02,rh:-0.03,rk:0.05,ra:-0.02,lz:0.05,rz:0.05,
  L:[0.25,0.86,0.02],R:[-0.25,0.86,0.02],Lp:[1,-0.2,-0.6],Rp:[-1,-0.2,-0.6]};
const crewP=o=>Object.assign({},CREW_STAND,o);
function crewPoses(d){
  if(d.pose==='kneel'){const leg={h:0.565,lean:0.48,lh:-1.5,lk:1.5,la:0,rh:0,rk:1.52,ra:-0.75,lz:0.14,rz:0.04,Lp:[1,-0.8,-0.2],Rp:[-1,-0.8,-0.2]};
    return {work:crewP(Object.assign({},leg,{hy:0,hp:0.3,L:crewLocal(d,...d.L),R:crewLocal(d,...d.R)})),
      ready:crewP(Object.assign({},leg,{lean:0.12,hy:0,hp:0.12,L:[0.17,0.6,0.42],R:[0.01,0.58,0.38]}))}}
  if(d.pose==='jack'){const P=crewP({h:0.87,lean:0.46,hp:0.18,lh:-0.62,lk:0.78,la:-0.12,rh:0.12,rk:0.52,ra:-0.36,L:[0.13,0.72,0.56],R:[-0.13,0.72,0.56],Lp:[1,-0.6,-0.3],Rp:[-1,-0.6,-0.3]});return {work:P,ready:P}}
  if(d.pose==='laptop'){const y=d.bench?1.11:1.0,P=crewP({lean:d.bench?0.24:0.14,hy:0.05,hp:0.5,R:crewLocal(d,d.cart[0]+0.04,y,d.cart[1]-0.07),L:crewLocal(d,d.cart[0]+0.24,y+0.05,d.cart[1]+0.22),Lp:[1,-0.4,-0.6],Rp:[-1,-0.4,-0.6]});return {work:P,ready:P}}
  // seated at the desk: thighs level on the chair, shins down under the desk, hands on the keyboard and the mouse
  if(d.pose==='seat'){const P=crewP({h:0.55,lean:0.1,hy:0,hp:0.12,lh:-1.42,lk:1.36,la:0.06,rh:-1.38,rk:1.44,ra:0.02,lz:0.07,rz:0.07,
    L:crewLocal(d,-10.13,0.84,-6.92),R:crewLocal(d,-10.14,0.83,-7.31),Lp:[1,-0.5,-0.4],Rp:[-1,-0.5,-0.4]});return {work:P,ready:P}}
  const P=crewP({lean:0.03,hy:0,hp:0.42,L:[0.13,1.1,0.3],R:[-0.13,1.1,0.3],Lp:[1,-0.8,-0.3],Rp:[-1,-0.8,-0.3]});return {work:P,ready:P}}
// poses are plain numbers and four small arrays; these write into a reused pose instead of making new ones
const CREW_F=['h','lean','side','twist','hy','hp','lh','lk','la','rh','rk','ra','lz','rz'],CREW_A=['L','R','Lp','Rp'];
const crewPoseNew=()=>crewP({L:[0,0,0],R:[0,0,0],Lp:[0,0,0],Rp:[0,0,0]});
function crewMixInto(o,a,b,k){for(let i=0;i<CREW_F.length;i++){const n=CREW_F[i];o[n]=a[n]+(b[n]-a[n])*k}
  for(let i=0;i<4;i++){const n=CREW_A[i],x=a[n],y=b[n],z=o[n];z[0]=x[0]+(y[0]-x[0])*k;z[1]=x[1]+(y[1]-x[1])*k;z[2]=x[2]+(y[2]-x[2])*k}return o}
function crewCopy(o,a){return crewMixInto(o,a,a,0)}
// the walking pose at gait phase ph, its swing scaled by amp (0 = standing still, 1 = full stride)
function crewWalkInto(o,ph,amp){const S=CREW_STAND,s=Math.sin(ph)*amp,c=Math.cos(ph);crewCopy(o,S);
  o.h=S.h+amp*(-0.01+0.014*Math.cos(2*ph));o.lean=S.lean+0.04*amp;o.hp=S.hp+0.03*amp;o.lh=-0.42*s;o.rh=0.42*s;
  o.lk=S.lk+amp*(0.06+0.6*Math.max(0,c));o.rk=S.rk+amp*(0.05+0.6*Math.max(0,-c));o.la=S.la+0.1*s+0.12*amp;o.ra=S.ra-0.1*s+0.12*amp;o.lz=0.04;o.rz=0.04;
  o.L[2]=S.L[2]+(-0.16*s-0.02*amp);o.R[2]=S.R[2]+(0.16*s-0.02*amp);o.L[0]=S.L[0]-0.01*amp;o.R[0]=S.R[0]+0.01*amp;
  o.Lp[1]=S.Lp[1]+0.2*amp;o.Lp[2]=S.Lp[2]-0.4*amp;o.Rp[1]=S.Rp[1]+0.2*amp;o.Rp[2]=S.Rp[2]-0.4*amp;return o}
function crewLocalInto(d,x,y,z,o){const c=Math.cos(d.yaw),s=Math.sin(d.yaw),dx=x-d.x,dz=z-d.z;o[0]=dx*c-dz*s;o[1]=y;o[2]=dx*s+dz*c;return o}

// ---- two-bone arm IK in the torso's frame ----
const _kwq=new THREE.Quaternion(),_kwq2=new THREE.Quaternion(),_kwm=new THREE.Matrix4(),_kwm2=new THREE.Matrix4(),_kwT=new THREE.Vector3(),_kwP=new THREE.Vector3(),
  _kwS=new THREE.Vector3(),_kwU=new THREE.Vector3(),_kwW=new THREE.Vector3(),_kwE=new THREE.Vector3(),_kwDown=new THREE.Vector3(0,-1,0);
function crewArm(R,n,t,p){const sh=R['sh'+n],el=R['el'+n];
  _kwT.set(t[0],t[1],t[2]).applyMatrix4(_kwm2);_kwP.set(p[0],p[1],p[2]).transformDirection(_kwm2);_kwS.copy(sh.position);
  _kwU.subVectors(_kwT,_kwS);let d=_kwU.length();d=clamp(d,0.08,CREW_UP+CREW_LO-0.002);_kwU.normalize();
  const ca=clamp((CREW_UP*CREW_UP+d*d-CREW_LO*CREW_LO)/(2*CREW_UP*d),-1,1),sa=Math.sqrt(1-ca*ca);
  _kwW.copy(_kwP).addScaledVector(_kwU,-_kwP.dot(_kwU));if(_kwW.lengthSq()<1e-6)_kwW.set(0,0,-1).addScaledVector(_kwU,-_kwU.z);_kwW.normalize();
  _kwE.copy(_kwU).multiplyScalar(ca).addScaledVector(_kwW,sa); // upper arm direction
  sh.quaternion.setFromUnitVectors(_kwDown,_kwE);
  _kwT.copy(_kwS).addScaledVector(_kwU,d).sub(_kwE.multiplyScalar(CREW_UP).add(_kwS)).normalize(); // forearm direction
  _kwq.setFromUnitVectors(_kwDown,_kwT);el.quaternion.copy(_kwq2.copy(sh.quaternion).invert().multiply(_kwq))}
function crewApply(m,P,x,z,yaw,br){const R=m.rig;R.root.position.set(x,0,z);R.root.rotation.y=yaw;
  R.hips.position.y=P.h+0.004*br;R.torso.rotation.set(P.lean+0.014*br,P.twist,P.side);R.head.rotation.set(P.hp,P.hy,0);
  R.hpL.rotation.set(P.lh,0,P.lz);R.knL.rotation.x=P.lk;R.ftL.rotation.x=P.la;R.hpR.rotation.set(P.rh,0,-P.rz);R.knR.rotation.x=P.rk;R.ftR.rotation.x=P.ra;
  R.shL.position.y=R.shR.position.y=0.47+0.005*br;
  R.hips.updateMatrix();R.torso.updateMatrix();_kwm2.multiplyMatrices(R.hips.matrix,R.torso.matrix).invert(); // person frame → torso frame
  crewArm(R,'L',P.L,P.Lp);crewArm(R,'R',P.R,P.Rp);R.root.updateMatrixWorld(true)}

// ---- build ----
function crewBuild(G){const lv=G.lv,C=G.crew={list:[],meshes:[],dirty:true,ready:0},own=o=>garOwn(G,o);
  const lam=c=>own(new THREE.MeshLambertMaterial({color:c}));
  // the box parts take their colour per instance (kit: white material); a material used with per-instance colours is not
  // shared with a mesh without them (r128 would rebuild its shader on every switch between the two)
  const M=C.mat={shirt:lam(0xffffff),kit:lam(0xffffff),skin:lam(0xffffff),metal:lam(garCol('#7d858e')),dark:lam(garCol('#202329')),rub:lam(garCol('#111214')),
    screen:own(new THREE.MeshBasicMaterial({color:garCol('#3d86b3')})),cloth:lam(garCol('#e4e7ea'))};
  const box=own(new THREE.BoxGeometry(1,1,1)),ball=own(new THREE.SphereGeometry(1,10,8)),dome=own(new THREE.SphereGeometry(1,12,7,0,Math.PI*2,0,Math.PI*0.6)),
    cap=own(new THREE.SphereGeometry(1,12,5,0,Math.PI*2,0,Math.PI*0.5));
  C.col={shirt:new THREE.Color(1,1,1),acc:new THREE.Color(1,1,1),pants:garCol('#24282e'),glove:garCol('#1b1e22'),shoe:garCol('#121417'),visor:garCol('#0d1014'),phones:garCol('#1f2328')};
  const KEY={skin:[ball,M.skin],dome:[dome,M.shirt],cap:[cap,M.shirt],kit:[box,M.kit]};
  const slots={};const add=(key,m,bone,p,s,rx)=>{const g=KEY[key]?key:'kit';(slots[g]=slots[g]||[]).push({m,bone,ck:key==='brim'?'acc':key,mat:new THREE.Matrix4().compose(new THREE.Vector3(...p),new THREE.Quaternion().setFromEuler(new THREE.Euler(rx||0,0,0)),new THREE.Vector3(...s))})};
  const group=new THREE.Group();G.room.add(group);C.group=group;
  CREW_DEF.forEach((d,i)=>{if(lv<1&&!d.low)return;if(d.face)d.yaw=Math.atan2(d.face[0]-d.x,d.face[1]-d.z);const m={d,i,rig:crewRig(),poses:crewPoses(d),turn:{next:2+i*1.37%5,t0:-9,from:0,to:0},phase:i*1.7,
      x:d.x,z:d.z,yaw:d.yaw,yv:0,v:0,vPk:0,ph:0,stK:1,swT:9,swA:0,tx:d.x,tz:d.z,tyaw:d.yaw,tSt:true,back:false,go:true,
      P:crewPoseNew(),B:crewPoseNew(),Wk:crewPoseNew(),Wr:[0,0,0]};if(d.wipe)m.Wp=crewPoseNew();group.add(m.rig.root);C.list.push(m);
    CREW_BODY.concat(CREW_HAT[d.hat],d.phones?CREW_PHONES:[]).forEach(([key,bone,p,s,rx])=>add(key,m,bone,p,s,rx));
    if(d.pose==='tablet'){const tb=new THREE.Group();tb.position.set(0,1.1,0.33);tb.rotation.x=-0.95;m.rig.root.add(tb);
      const a=new THREE.Mesh(box,M.dark);a.scale.set(0.27,0.012,0.19);tb.add(a);const b=new THREE.Mesh(box,M.screen);b.scale.set(0.24,0.004,0.16);b.position.y=0.008;tb.add(b)}
    if(d.wipe){const c=new THREE.Mesh(box,M.cloth);c.scale.set(0.13,0.02,0.11);c.position.set(0,-0.1,0.02);m.rig.hdR.add(c);m.cloth=c}});
  const col=new THREE.Color();
  Object.keys(slots).forEach(key=>{const [geo,mat]=KEY[key],list=slots[key],im=new THREE.InstancedMesh(geo,mat,list.length);im.frustumCulled=false;im.userData.slots=list;im.castShadow=lv>=2;
    if(key==='skin')list.forEach((s,k)=>im.setColorAt(k,col.set(CREW_SKIN[s.m.d.skin]).convertSRGBToLinear()));
    if(key==='kit'){C.kit=im;crewKit(C)}
    group.add(im);C.meshes.push(im);G.own.push(im)});
  crewProps(G,C,box,M);C.pal={pants:TEAMS.map(t=>garCol(t.base).multiplyScalar(0.22).add(garCol('#15181c').multiplyScalar(0.8)))};
  crewSnap(G)}
// things the crew hold: spare tyres in blankets, the front jack, a laptop (on a trolley, or on the worktop) (merged per
// material, casting shadows on high quality; the team
// colours come from the garage's own team / accent materials, so a team change recolours them too)
function crewProps(G,C,box,M){const P=new THREE.Group();G.room.add(P);C.props=P;const tm=G.mat.team,am=G.mat.accent;
  const cyl=garOwn(G,new THREE.CylinderGeometry(1,1,1,18)),cylLo=garOwn(G,new THREE.CylinderGeometry(1,1,1,10));
  const put=(geo,mat,x,y,z,sx,sy,sz,rx,ry,rz)=>{const o=new THREE.Mesh(geo,mat);o.position.set(x,y,z);o.scale.set(sx,sy,sz);o.rotation.set(rx||0,ry||0,rz||0);P.add(o);return o};
  C.list.forEach(m=>{const d=m.d;
    if(d.spare){const [x,z]=d.spare;put(cyl,tm,x,0.19,z,0.37,0.36,0.37);put(cyl,am,x,0.19,z,0.374,0.05,0.374);put(cylLo,M.rub,x,0.372,z,0.17,0.006,0.17)}
    if(d.pose==='jack'){const h=crewWorld(d,0,0.72,0.56),c=[d.face[0],0.1,d.face[1]],dx=c[0]-h[0],dy=c[1]-h[1],dz=c[2]-h[2],L=Math.hypot(dx,dy,dz);
      const bar=put(box,M.metal,(h[0]+c[0])/2,(h[1]+c[1])/2,(h[2]+c[2])/2,0.045,0.045,L);bar.lookAt(c[0],c[1],c[2]);
      const grip=put(box,M.rub,h[0],h[1],h[2],0.4,0.04,0.04);grip.rotation.y=d.yaw;
      put(box,tm,c[0],0.1,c[2],0.5,0.07,0.14);put(box,am,c[0],0.14,c[2],0.44,0.02,0.1);
      [-0.2,0.2].forEach(a=>put(cylLo,M.rub,c[0]+a,0.05,c[2]+0.09,0.05,0.05,0.05,0,0,Math.PI/2))}
    if(d.cart&&d.bench){const [x,z]=d.cart,y=0.11;put(box,M.dark,x+0.02,0.94+y,z-0.05,0.26,0.018,0.36);
      const sc=put(box,M.dark,x-0.1,1.05+y,z-0.05,0.016,0.23,0.36);sc.rotation.z=0.3;const sf=put(box,M.screen,x-0.09,1.05+y,z-0.05,0.006,0.2,0.33);sf.rotation.z=0.3}
    else if(d.cart){const [x,z]=d.cart;put(box,M.dark,x,0.5,z,0.5,0.8,0.62);put(box,M.metal,x,0.915,z,0.54,0.03,0.66);[[-1,-1],[1,-1],[-1,1],[1,1]].forEach(([a,b])=>put(cylLo,M.rub,x+a*0.2,0.05,z+b*0.25,0.05,0.05,0.05,0,0,Math.PI/2));
      put(box,tm,x+0.255,0.62,z,0.01,0.5,0.56);put(box,M.dark,x+0.02,0.94,z-0.05,0.26,0.018,0.36);
      const sc=put(box,M.dark,x-0.1,1.05,z-0.05,0.016,0.23,0.36);sc.rotation.z=0.3;const sf=put(box,M.screen,x-0.09,1.05,z-0.05,0.006,0.2,0.33);sf.rotation.z=0.3}});
  if(G.lv>=2)P.children.forEach(o=>o.castShadow=true);
  G.own.push(...mergeChildren(P))}

// team kit: shirt and helmet in the team colour, sleeves and chest band in the second colour, trousers dark with a hint
// of the team; mixed by the garage's team weights, so the kit blends with the walls during a team change
function crewColours(G){const C=G.crew;if(!C)return;garMix(C.col.shirt,G.pal.team,G.W);garMix(C.col.acc,G.pal.acc,G.W);garMix(C.col.pants,C.pal.pants,G.W);
  C.mat.shirt.color.copy(C.col.shirt);crewKit(C)}
function crewKit(C){const im=C.kit;if(!im)return;const sl=im.userData.slots;for(let k=0;k<sl.length;k++)im.setColorAt(k,C.col[sl[k].ck]);im.instanceColor.needsUpdate=true}

// ---- per frame ----
// everyone at their station, in their working pose (entry without intro, low quality, static garage)
function crewSnap(G){const C=G.crew;if(!C)return;C.list.forEach(m=>{const d=m.d;m.x=m.tx=d.x;m.z=m.tz=d.z;m.yaw=m.tyaw=d.yaw;m.yv=0;m.v=0;m.vPk=0;m.stK=1;m.swT=9;m.tSt=true;m.go=true});C.dirty=true}
// intro: everyone stands back at their starting point, facing their station, until their walk begins
function crewIntro(G){const C=G.crew;if(!C)return;if(G.lv<1){crewSnap(G);return}
  C.list.forEach(m=>{const d=m.d,[fx,fz]=d.from;if(d.fixed){m.x=m.tx=d.x;m.z=m.tz=d.z;m.yaw=m.tyaw=d.yaw;m.yv=0;m.v=0;m.vPk=0;m.stK=1;m.swT=9;m.tSt=true;m.go=true;return}
    m.x=m.tx=fx;m.z=m.tz=fz;m.yaw=m.tyaw=Math.atan2(d.x-fx,d.z-fz);m.yv=0;m.v=0;m.vPk=0;m.stK=0;m.swT=9;m.tSt=false;m.go=false});C.dirty=true}
const crewAng=a=>Math.atan2(Math.sin(a),Math.cos(a));
// where person m should be now: the station, or (wheel crew, while the cars swap) a step back to the side
function crewTarget(G,m){const d=m.d,kneel=d.pose==='kneel';let x=d.x,z=d.z,st=true;
  if(kneel&&!G.parked){x=Math.sign(d.x)*CREW_ASIDE;st=false}
  if(x===m.tx&&z===m.tz&&st===m.tSt)return;
  m.tx=x;m.tz=z;m.tyaw=d.yaw;m.tSt=st;
  // a short move away from where they face is done walking backwards (still facing the car)
  const dx=x-m.x,dz=z-m.z,dist=Math.hypot(dx,dz);m.back=dist<1.5&&dist>1e-3&&(Math.sin(m.yaw)*dx+Math.cos(m.yaw)*dz)/dist<-0.2}
// one sub-step (≤ 1/120 s) of walking for person m
function crewMove(m,h){const dx=m.tx-m.x,dz=m.tz-m.z,dist=Math.hypot(dx,dz);let want=m.tyaw;
  if(dist>1e-4){
    // stand up first (a kneeling person does not slide away), then speed up toward the most that still stops on the mark
    const vd=m.stK>0.3?0:Math.min(CREW_VMAX,Math.sqrt(2*CREW_DEC*dist));
    m.v+=clamp(vd-m.v,-CREW_DEC*2.5*h,CREW_ACC*h);if(m.v<0)m.v=0;
    const step=Math.min(dist,m.v*h);m.x+=dx/dist*step;m.z+=dz/dist*step;m.ph+=(m.back?-1:1)*step/CREW_STRIDE*Math.PI;if(m.v>m.vPk)m.vPk=m.v;
    if(!m.back&&dist>0.45)want=Math.atan2(dx,dz);
    else if(!m.back)want=Math.atan2(dx,dz)+crewAng(m.tyaw-Math.atan2(dx,dz))*clamp(1-dist/0.45,0,1);
    if(step>=dist-1e-6){m.x=m.tx;m.z=m.tz;m.v=0;if(m.vPk>0.15){m.swT=0;m.swA=0.055*Math.min(1,m.vPk)}m.vPk=0}}
  else m.v=0;
  // the body turns on a critically damped spring (no snap, no overshoot)
  const w=8,y0=crewAng(m.yaw-want),j=m.yv+w*y0,e=Math.exp(-w*h);m.yaw=want+(y0+j*h)*e;m.yv=(m.yv-w*j*h)*e;
  // into the station pose once there (kneel down, hands to work); out of it before walking off
  const there=m.tSt&&dist<1e-3&&m.v===0;m.stK=there?Math.min(1,m.stK+h/CREW_KNEEL):Math.max(0,m.stK-h/CREW_RISE);m.swT+=h}
// the pose of person m from its state: walk / stand, blended into the station pose, plus breathing, a look round, a sway
function crewPose(G,m,idle){const d=m.d,C=G.crew,P=m.P,secs=G.clock;
  let work=m.poses.work;
  // the wiper's hand goes round the end of the front wing (only with the car parked in front of them)
  if(d.wipe&&idle&&G.parked&&m.stK>=1){const w=secs*Math.PI*2/1.25+m.phase;crewCopy(m.Wp,work);crewLocalInto(d,-0.78-0.1*Math.sin(w),0.38,2.43+0.1*Math.cos(w),m.Wp.R);work=m.Wp}
  const st=d.pose==='kneel'&&C.ready>0?crewMixInto(m.B,work,m.poses.ready,C.ready):work;
  const amp=clamp(m.v/0.9,0,1);crewWalkInto(m.Wk,m.ph,amp);
  const k=ezIO3(m.stK);crewMixInto(P,m.Wk,st,k);
  let br=0;
  if(idle){br=Math.sin(secs*Math.PI*2/(3.6+m.i*0.23)+m.phase);
    if(k>=1){const T=m.turn;if(secs>T.next){T.t0=secs;T.from=T.to;T.to=T.to?0:(Math.random()<0.5?-1:1)*(0.35+Math.random()*0.35);T.next=secs+(T.to?1.4+Math.random()*1.4:3+Math.random()*5)}
      const turn=T.from+(T.to-T.from)*garSmooth((secs-T.t0)/0.6);if(turn){P.hy+=turn;P.hp*=0.6}}}
  // a small sway of the upper body as a walk ends: A · e^(−t/0.3) · sin(2π t / 0.5)
  if(m.swT<1.6){const s=m.swA*Math.exp(-m.swT/0.3)*Math.sin(Math.PI*2*m.swT/0.5);P.lean+=s;P.h-=Math.abs(s)*0.08}
  crewApply(m,P,m.x,m.z,m.yaw,br)}
const _kwIM=new THREE.Matrix4();
function crewUpload(C){for(let n=0;n<C.meshes.length;n++){const im=C.meshes[n],sl=im.userData.slots;for(let k=0;k<sl.length;k++){const s=sl[k];_kwIM.multiplyMatrices(s.m.rig[s.bone].matrixWorld,s.mat);im.setMatrixAt(k,_kwIM)}im.instanceMatrix.needsUpdate=true}}
// called by garageTick: targets, walking, poses; still poses are drawn once only
function crewTick(G,dt,motion){const C=G.crew;if(!C)return;if(C.motion!==motion){C.motion=motion;C.dirty=true}
  const walk=motion&&G.lv>=1,I=G.intro;
  // hands off the car while it moves (all qualities)
  const r0=C.ready,want=motion&&!G.parked?1:0;C.ready=want>C.ready?Math.min(want,C.ready+dt/0.12):Math.max(want,C.ready-dt/0.2);
  let moving=false;
  if(walk){const n=Math.max(1,Math.ceil(dt*120-1e-6)),h=dt/n;
    for(let i=0;i<C.list.length;i++){const m=C.list[i];
      if(!m.go&&I&&I.t>=GAR_I.crew+m.i*0.06)m.go=true;
      if(m.go||!I){m.go=true;crewTarget(G,m)}
      if(dt>0)for(let k=0;k<n;k++)crewMove(m,h);
      if(m.v>0||m.stK>0&&m.stK<1||m.swT<1.6||m.x!==m.tx||m.z!==m.tz||Math.abs(m.yv)>1e-4)moving=true}}
  else{for(let i=0;i<C.list.length;i++){const m=C.list[i];if(m.stK<1||m.x!==m.d.x||m.z!==m.d.z){crewSnap(G);break}}}
  const idle=walk&&!I;
  if(moving||idle||C.ready!==r0||C.dirty){C.dirty=false;for(let i=0;i<C.list.length;i++)crewPose(G,C.list[i],idle);crewUpload(C)}}
