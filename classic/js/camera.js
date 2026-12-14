'use strict';
/* Grid 2026 — 攝影機 */
/* ================= CAMERA ================= */
const camPos=new THREE.Vector3(),camLook=new THREE.Vector3();
const CAM_NAME=['追尾視角','第一人稱 · 駕駛艙','車頂視角'],_cv=new THREE.Vector3();
function cycleCam(){camMode=(camMode+1)%3;ls.set('grid26.cam',camMode);toast(CAM_NAME[camMode])}
// each view has its own default HUD layout (body.cam0 chase · cam1 cockpit · cam2 roof); switching re-checks the touch layout
function applyCamClass(){const b=document.body,k=String(camMode);b.classList.toggle('cpbar',settings.assist.cpGauge==='bar');if(b.dataset.cam===k)return;b.dataset.cam=k;
  ['cam0','cam1','cam2'].forEach((c,i)=>b.classList.toggle(c,i===camMode));hudT=0;camLayoutDue=true; /* tower rows, panel positions and touch layout all change in this same frame */if(state==='race'&&typeof scheduleTouchCheck==='function')scheduleTouchCheck()}
// cockpit view (player car only), car-local metres (+z forward): the eye sits where the driver's eyes are, inside the
// cockpit behind the steering wheel and a little above the rim, and looks straight ahead along the car.
// The steering wheel is moved onto the same line of sight 0.48 m in front of the eye (it was 0.36 m, where a full-lock
// turn swung a glove right across the lens); its face points at the eye and it only turns about its own column axis.
const CP_EYE=new THREE.Vector3(0,0.875,0.28),CP_AHEAD=new THREE.Vector3(0,0.8,30),CP_SW=new THREE.Vector3(0,0.715,0.753),CP_SW0=new THREE.Vector3(0,0.755,0.64),CP_NEAR=0.3;
// small parts with any point closer than 0.3 m in front of the eye and inside the view (cockpit opening, rim, ...);
// the monocoque shell and the halo stay: they frame the view from the side and never come into it
function cockpitParts(m){if(m.cpNear)return m.cpNear;const g=m.group,inv=new THREE.Matrix4(),mt=new THREE.Matrix4(),v=new THREE.Vector3(),out=[];g.updateMatrixWorld(true);inv.copy(g.matrixWorld).invert();
  const skip=o=>{if(o===m.body||o===m.halo||o===m.col)return true;for(let q=o;q&&q!==g;q=q.parent)if(q===m.head||q===m.swT)return true;return false};
  g.traverse(o=>{if(!o.isMesh||skip(o))return;mt.multiplyMatrices(inv,o.matrixWorld);const pa=o.geometry.attributes.position;
    for(let i=0;i<pa.count;i++){v.fromBufferAttribute(pa,i).applyMatrix4(mt).sub(CP_EYE);if(v.z>0&&v.length()<CP_NEAR&&Math.abs(v.x)<2.2*v.z&&Math.abs(v.y)<0.9*v.z){out.push(o);break}}});
  return m.cpNear=out}
// with the cockpit opening hidden (it starts right under the eye), the footwell ahead of 0.3 m is drawn instead: a dark
// patch lying 6 mm on top of the monocoque under the wheel, so the view still looks into the cockpit
function cockpitWell(m){if(m.cpWell)return m.cpWell;const g=m.group,rc=new THREE.Raycaster(),dn=new THREE.Vector3(0,-1,0),pos=[],idx=[],cx=0,cz=0.6975,rx=0.15,rz=0.1325,S=24,RINGS=3;
  g.updateMatrixWorld(true);const inv=new THREE.Matrix4().copy(g.matrixWorld).invert(),wp=new THREE.Vector3();
  const yAt=(x,z)=>{wp.set(x,2,z).applyMatrix4(g.matrixWorld);rc.set(wp,dn.set(0,-1,0).transformDirection(g.matrixWorld));const h=rc.intersectObject(m.body,false);return h.length?h[0].point.applyMatrix4(inv).y+0.006:0.74};
  pos.push(cx,yAt(cx,cz),cz);for(let r=1;r<=RINGS;r++)for(let k=0;k<S;k++){const a=k/S*Math.PI*2,x=cx+Math.cos(a)*rx*r/RINGS,z=cz+Math.sin(a)*rz*r/RINGS;pos.push(x,yAt(x,z),z)}
  for(let k=0;k<S;k++)idx.push(0,1+(k+1)%S,1+k);
  for(let r=1;r<RINGS;r++)for(let k=0;k<S;k++){const a=1+(r-1)*S+k,b=1+(r-1)*S+(k+1)%S,c=1+r*S+k,d=1+r*S+(k+1)%S;idx.push(a,b,c,b,d,c)}
  const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.Float32BufferAttribute(pos,3));geo.setIndex(idx);geo.computeVertexNormals();
  const mat=new THREE.MeshBasicMaterial({color:0x07090c,side:THREE.DoubleSide}) /* unlit: reads as a dark cavity, not a grey disc */,w=new THREE.Mesh(geo,mat);w.visible=false;g.add(w);m.own.push(geo,mat);return m.cpWell=w}
function cockpitView(m,on){if(!!m.cpOn===on)return;m.cpOn=on;m.head.visible=!on;m.col.visible=!on;cockpitParts(m).forEach(o=>o.visible=!on);cockpitWell(m).visible=on;m.swT.position.copy(on?CP_SW:CP_SW0)}
// chase view: the camera swings round behind the car with a time-based exponential lag (1 - e^(-k·dt)), never a fixed
// fraction per frame, so it moves the same at 30, 45 or 60 FPS; the roof and cockpit views ride on the drawn car
let chaseCar=null,chaseYaw=0,chaseY=0;
const angDiff=(a,b)=>{let d=(a-b)%(2*Math.PI);if(d>Math.PI)d-=2*Math.PI;if(d<-Math.PI)d+=2*Math.PI;return d};
// the chase camera never goes through a barrier, or through the pit wall and its 3 m debris fence to the other side
// from the car (it is pulled sideways back inside, in track coordinates)
const _cq={},_cp={};
function chaseClamp(p){const q=trackPos(camPos.x,camPos.z,p.idx|0,_cq),j=(q.i+1)%N;let d=q.d;
  const wl=lerp(WL[q.i],WL[j],q.t)+0.1,wr=lerp(WR[q.i],WR[j],q.t)+0.1;d=clamp(d,-wr,wl);
  if(PIT){const rr=pitRel(q.s);if(rr>PIT.T-2&&rr<PIT.len-PIT.T+2){const dd=d*PIT.side,inLane=p.pside===1;if(inLane&&dd<PIT.PW+0.45)d=(PIT.PW+0.45)*PIT.side;else if(!inLane&&dd>PIT.PW-0.45)d=(PIT.PW-0.45)*PIT.side}}
  if(d!==q.d){at(q.s,d,_cp);camPos.x=_cp.x;camPos.z=_cp.z}}
function updateCamera(dt){const p=player,r=p.r||p;
  const sp=Math.sin(r.pitch||0);
  if(camMode===0){const back=7,upT=r.y+2.25+sp*back;
    if(chaseCar!==p||Math.abs(angDiff(r.h,chaseYaw))>1.2){chaseCar=p;chaseYaw=r.h;chaseY=upT}
    else{chaseYaw+=angDiff(r.h,chaseYaw)*(1-Math.exp(-dt*10));chaseY+=(upT-chaseY)*(1-Math.exp(-dt*12))}
    const fx=Math.sin(chaseYaw),fz=Math.cos(chaseYaw);camPos.set(r.x-fx*back,chaseY,r.z-fz*back);chaseClamp(p);camera.position.copy(camPos);camLook.set(r.x+fx*6,r.y+0.85-sp*6,r.z+fz*6);camera.up.set(0,1,0);camera.lookAt(camLook);camera.fov=62;camera.near=0.3}
  else if(camMode===1){chaseCar=null;const g=p.model.group;g.updateMatrixWorld(true);camera.position.copy(CP_EYE).applyMatrix4(g.matrixWorld);camLook.copy(CP_AHEAD).applyMatrix4(g.matrixWorld);
    camera.up.set(0,1,0).applyQuaternion(g.quaternion);camera.lookAt(camLook);camera.fov=76;camera.near=0.05} // rolls with the car on a banked turn, so the halo stays put on screen
  else{chaseCar=null;const g=p.model.group;g.updateMatrixWorld(true);camera.position.copy(_cv.set(0,1.17,-0.32)).applyMatrix4(g.matrixWorld);camLook.set(0,0.95,30).applyMatrix4(g.matrixWorld);camera.up.set(0,1,0);camera.lookAt(camLook);camera.fov=70;camera.near=0.2}
  camera.updateProjectionMatrix()}
// every car is drawn between its last two physics states (physAlpha, see main.js): position, height, heading, pitch
// and roll (roll = the road under its four wheels, so it leans on a banked turn). A jump of more than 15 m (a reset,
// the start grid) is drawn straight away instead of being smeared across a frame.
function syncModels(dt){const a=typeof physAlpha==='number'?physAlpha:1;cars.forEach(c=>{const g=c.model.group,r=c.r||(c.r={}),ok=c.px!=null&&Math.abs(c.x-c.px)+Math.abs(c.z-c.pz)<15,t=ok?a:1;
  r.x=ok?lerp(c.px,c.x,t):c.x;r.y=ok?lerp(c.py,c.y,t):c.y;r.z=ok?lerp(c.pz,c.z,t):c.z;r.h=ok?c.ph+angDiff(c.h,c.ph)*t:c.h;r.pitch=ok?lerp(c.ppitch,c.pitch||0,t):c.pitch||0;r.roll=ok?lerp(c.proll,c.roll||0,t):c.roll||0;
  g.position.set(r.x,r.y,r.z);g.rotation.set(r.pitch,r.h,r.roll,'YXZ');if(c.me)cockpitView(c.model,camMode===1&&state!=='menu');else{if(c.model.swT.visible)c.model.swT.visible=false; /* other cars' steering wheels: never seen */
    const far=(r.x-camera.position.x)**2+(r.z-camera.position.z)**2>55*55;if(far!==c.lodFar){c.lodFar=far;c.model.lod.forEach(o=>o.visible=!far)}}setAero(c.model,c.aero);
  c.wheelRot+=c.v*dt/0.36;c.model.wheels.forEach(w=>w.rotation.x=c.wheelRot);
  const sa=c.me?c.steer*0.34/(1+Math.abs(c.v)/24):clamp(c.yaw*PHY.wb/Math.max(c.v,5),-0.3,0.3);c.model.steer.forEach(s=>s.rotation.y=sa);c.model.sw.rotation.z=-sa*4.2})}
