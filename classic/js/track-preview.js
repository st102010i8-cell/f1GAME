'use strict';
/* Grid 2026 — 選賽道畫面：所選賽道的 3D 空拍預覽 */
/* ================= TRACK PREVIEW ================= */
// The track screen shows the selected circuit itself behind a see-through menu.
//  · medium / high quality: the real track scene (the same one the race uses, so a race on this track starts without a
//    rebuild), seen from a drone 80-150 m up that follows a car in the player's team colours lapping slowly on the racing
//    line. Height and side swing change slowly and smoothly; over the lap's biggest braking corners the drone comes lower.
//  · low quality: no track scene. The centre line floats over a dark ground as a glowing line that rises and falls with the
//    real elevation (exaggerated), turning slowly, with a team-coloured light running round it.
//  · picking another track: the picture fades out (#tpFade), the outline in the panel draws the new track from the start
//    line as the loading line, the new scene is built one step per frame behind the fade (only one track scene is kept:
//    the old one is released first), drawn once to compile its shaders and upload its textures, and then fades in.
//    Picks made meanwhile only change the target, and a build starts only once a pick has stood for 0.3 s, so in a
//    quick run of picks only the last one is built; a pick made after a build has begun drops the half-built scene.
//  · 選車展示動畫 off or reduced motion: the drone holds one high view of the whole circuit and every fade is 0.2 s.
const TP_SPEED=0.42,TP_CLEAR=0x0d1218,TP_CALM=0.3; // TP_CALM: a pick must stand this long before its scene is built
const TP={on:false,mode:'',want:-1,have:-1,phase:'idle',calm:9,gen:null,genFor:-1,genMode:'',stepI:0,stepN:1,warm:0,
  car:null,carTeam:-1,glow:null,s:0,su:0,v:0,rot:0,prof:null,SX:null,SZ:null,SY:null,DIP:null,keys:[],dataFor:null,
  P:sprMake(3),L:sprMake(3),snap:true,rise:0,desc:null,lo:null,still:false,stillKey:'',stillP:null};
flChan('tpFade',[$('tpFade')]);flSet(FL.ch.tpFade,0);
const tpModeWant=()=>gfx().lv===0?'line':'full';
// elevation range and straight-mode zones of every track, so the panel can show them before a track is loaded
// (filled in again from the real numbers each time a track's data is loaded)
const TP_STAT={'park':[2,14],'at-1969':[3,63],'it-1922':[4,12],'bh-2002':[4,16],'es-1991':[2,23],'ca-1978':[2,5],'gb-1948':[4,11],'br-1940':[2,43],
  'be-1925':[2,102],'hu-1986':[3,35],'jp-1962':[2,40],'es-2026':[2,13],'mc-1929':[0,41],
  'us-2012':[3,33],'nl-1948':[2,6],'az-2016':[3,34],'sg-2008':[4,4],'sa-2021':[3,3]};
function tpStatFix(){if(!TRK)return;const was=TP_STAT[TRK.id],now=[ZONES.length,Math.round(HRANGE)];TP_STAT[TRK.id]=now;
  if(TRACKS[opts.track]===TRK&&(!was||was[0]!==now[0]||was[1]!==now[1]))tdStatsTo(TRK,false)}

/* ---- enter / leave the track screen ---- */
// is the picture for the selected track ready to show (scene built and not being rebuilt)?
function tpReady(){const m=tpModeWant();if(TP.gen)return false;
  return m==='full'?builtTrack===opts.track&&!!trackGroup:!!(TP.lo&&TP.lo.for===opts.track)}
// before the track screen opens (team → tracks starts with this): the cheap parts are made now, outside the cross-fade
function tpPrepare(){TP.want=opts.track;const m=tpModeWant(),def=TRACKS[opts.track];
  if(m==='line'&&!TP.gen&&!(TP.lo&&TP.lo.for===opts.track)){if(trackGroup&&builtTrack!==opts.track){trackBuildAbort();builtTrack=-1}if(TRK!==def)loadTrackCore(def);tpLineBuild(opts.track)} // cheap: made at once
  if(!tpReady())return;if(TRK!==def)loadTrackCore(def);
  TP.mode=m;TP.have=opts.track;if(TP.dataFor!==TRK||TP.profTeam!==opts.team)tpData();if(m==='full')tpCarMake();else tpCarHide()}
// the track screen is now the screen: show the ready picture, or cover and build it
function tpEnter(){TP.on=true;$('tpFade').hidden=false;TP.want=opts.track;TP.desc=null;TP.calm=9;TP.still=!flowMotion();lumReset();
  if(tpReady()){tpPrepare();tpReset(true);TP.phase='idle';flSet(FL.ch.tpFade,0)}
  else{flSet(FL.ch.tpFade,1);TP.phase='out'}
  tdOutlineFull()}
// leaving: a build still running is dropped (or, when a race on that track starts, finished); `race` also frees the car
function tpLeave(race){TP.on=false;TP.desc=null;tpSettle(!!race);tpFog(false);TP.phase='idle';flSet(FL.ch.tpFade,0);$('tpFade').hidden=true;tpCarHide();
  if(race){if(TP.car){disposeCar(TP.car);TP.car=null;TP.carTeam=-1}tpLineFree();if(TP.lo)TP.lo.for=-1}}
// a build in progress is completed (`finish`, and it is the selected track) or thrown away, so the scene and the track
// data agree again
function tpSettle(finish){if(!TP.gen)return;const g=TP.gen;TP.gen=null;
  if(finish&&TP.genFor===opts.track&&TP.genMode==='full'){try{while(!g.next().done);}catch(e){console.error(e)}applyGfx();builtTrack=TP.genFor;markTeam();TP.have=TP.genFor;TP.mode='full';tpStatFix()}
  else{try{g.return()}catch(e){}if(TP.genMode==='full'){trackBuildAbort();builtTrack=-1}TP.have=-1}}

/* ---- picking a track ---- */
function tpPick(i){if(i===opts.track&&TP.want===i)return;opts.track=i;if(!tutSave)ls.set('grid26.track',TRACKS[i].id);TP.want=i;TP.calm=0;renderTrackDetail();tdOutlineStart(TRACKS[i]);if(TP.on)tpRequest(false)}
function tpRequest(force){const C=FL.ch.tpFade,m=flowMotion(),mode=tpModeWant();
  if(TP.phase==='build'||TP.phase==='warm'){if(!force&&TP.genFor===TP.want&&TP.genMode===mode)return;
    if(TP.gen){const g=TP.gen;TP.gen=null;try{g.return()}catch(e){}}
    if(TP.genMode==='full'){trackBuildAbort();builtTrack=-1}TP.have=-1;TP.phase='out';return} // still covered: the next frame starts the new build
  if(!force&&TP.want===TP.have&&TP.mode===mode){ // back to the picture that is still there: fade it back in
    if(TP.phase==='out'||TP.phase==='in'){TP.phase='in';flAnim(C,0,0,0,m?0.35:0.2,0,()=>{TP.phase='idle'})}return}
  if(TP.phase!=='out'){TP.phase='out';flAnim(C,1,0,0,m?0.25:0.2)}}
function tpBuildStart(){const i=TP.want,def=TRACKS[i],mode=tpModeWant();TP.have=-1;TP.genFor=i;TP.genMode=mode;TP.stepI=0;TP.phase='build';tpCarHide();
  if(mode==='full'){TP.stepN=TRACK_BUILD_STEPS;builtTrack=-1;TP.gen=trackBuildSteps(def)}else{TP.stepN=2;TP.gen=tpLineSteps(def)}}
function tpBuildStep(){let r;try{r=TP.gen.next()}catch(e){console.error(e);r={done:true}}TP.stepI++;if(!r.done)return;TP.gen=null;
  const i=TP.genFor;TP.mode=TP.genMode;TP.have=i;if(TP.mode==='full'){applyGfx();builtTrack=i;markTeam()}
  tpStatFix();tpData();if(TP.mode==='full')tpCarMake();tpReset(false);TP.phase='warm';TP.warm=0}
// the finished scene is drawn twice under the cover: shaders compiled, then one tiny frame from high above the whole
// circuit so every model and texture is on the GPU before anyone sees it (nothing appears piece by piece)
function tpWarmStep(){const sc=TP.mode==='line'?TP.lo.scene:scene;
  if(TP.warm===0){tpOverviewCam();try{renderer.compile(sc,camera)}catch(e){}}
  else{tpOverviewCam();warmRender(sc,camera);TP.snap=true;TP.phase='in';flAnim(FL.ch.tpFade,0,0,0,flowMotion()?0.4:0.2,0,()=>{TP.phase='idle'})}TP.warm++}
// quality changed while the track screen is open: the current track is loaded again in the other form
function tpQualityCheck(){if(TP.phase==='idle'&&TP.mode&&TP.mode!==tpModeWant())tpRequest(true)}

/* ---- per frame (main loop, state 'tracks') ---- */
function tpTick(dt){if(!TP.on)return;const C=FL.ch.tpFade;tpQualityCheck();TP.calm+=dt;
  if(TP.phase==='out'&&!C.on&&C.o>=0.999&&TP.calm>=TP_CALM)tpBuildStart(); // quick picks in a row: only the last one is built
  else if(TP.phase==='build')tpBuildStep();
  else if(TP.phase==='warm')tpWarmStep();
  TP.still=!flowMotion();
  if(TP.phase!=='build'&&TP.phase!=='warm'&&TP.have>=0){if(TP.mode==='full')tpFullTick(dt);else if(TP.mode==='line')tpLineTick(dt)}}
function tpCovered(){const C=FL.ch.tpFade;return TP.phase==='build'||(C.o>=0.999&&!C.on&&TP.phase!=='warm')}
const _tpCC=new THREE.Color();
function tpDraw(){if(tpCovered()||TP.have<0){const a=renderer.getClearAlpha();renderer.getClearColor(_tpCC);renderer.setClearColor(TP_CLEAR,1);renderer.clear();renderer.setClearColor(_tpCC,a);return}
  if(TP.mode==='line'&&TP.lo){renderer.render(TP.lo.scene,camera);PERF.calls=renderer.info.render.calls;PERF.tris=renderer.info.render.triangles}else draw()}
// only frames of a settled preview count for the dynamic resolution (a loading step is a slow frame on purpose)
const tpSteady=()=>TP.on&&TP.phase==='idle'&&!TP.desc;

/* ---- track data for the drone: speed profile, smoothed centre line, the corners it dips over ---- */
function tpData(){const n=N;TP.prof=buildProfile(TEAMS[opts.team]);TP.profTeam=opts.team;
  const w=Math.max(2,Math.round(70/DS)),box=src=>{const o=new Float32Array(n);let acc=0;for(let k=-w;k<=w;k++)acc+=src[(k+n*4)%n];
    for(let i=0;i<n;i++){o[i]=acc/(2*w+1);acc+=src[(i+w+1)%n]-src[(i-w+n*4)%n]}return o};
  TP.SX=box(box(PX));TP.SZ=box(box(PZ));TP.SY=box(box(PY));
  // key corners: the biggest drops in speed (at least 20 m/s, at least 500 m apart, four at most)
  const pr=TP.prof,cand=[];for(let i=0;i<n;i++){const a=pr[(i-1+n)%n],b=pr[i],c=pr[(i+1)%n];if(b<=a&&b<c){let mx=b;for(let k=1;k*DS<=600;k++)mx=Math.max(mx,pr[(i-k+n)%n]);if(mx-b>20)cand.push([i,mx-b])}}
  cand.sort((x,y)=>y[1]-x[1]);const keys=[];for(const c of cand){if(keys.length>=4)break;if(keys.every(k=>Math.min(Math.abs(k-c[0]),n-Math.abs(k-c[0]))*DS>500))keys.push(c[0])}
  TP.DIP=new Float32Array(n);const R=220,K=Math.ceil(R/DS);keys.forEach(k=>{for(let j=-K;j<=K;j++){const i=(k+j+n)%n,x=Math.abs(j*DS)/R;if(x<1)TP.DIP[i]=Math.max(TP.DIP[i],0.5+0.5*Math.cos(Math.PI*x))}});
  TP.keys=keys;TP.dataFor=TRK;TP.stillKey=''}
// the still view (選車展示動畫 off / reduced motion): the circuit's long axis across the screen (the screen is wide), seen from
// about 57° up with the start line on the near side, far enough back that the whole circuit fits the width; the menu is
// see-through, so the parts behind the list and the panel still show. The haze is pushed back while this view is used.
function tpStillPose(){const T=TP,W=innerWidth,H=innerHeight,key=W+'x'+H+':'+N;if(T.stillKey===key)return T.stillP;
  let mx=0,mz=0;for(let i=0;i<N;i++){mx+=PX[i];mz+=PZ[i]}mx/=N;mz/=N;let sxx=0,szz=0,sxz=0;
  for(let i=0;i<N;i++){const dx=PX[i]-mx,dz=PZ[i]-mz;sxx+=dx*dx;szz+=dz*dz;sxz+=dx*dz}
  const a=0.5*Math.atan2(2*sxz,sxx-szz),ux=Math.cos(a),uz=Math.sin(a);let vx=-uz,vz=ux,maj=0,min=0;
  for(let i=0;i<N;i++){const dx=PX[i]-mx,dz=PZ[i]-mz;maj=Math.max(maj,Math.abs(dx*ux+dz*uz));min=Math.max(min,Math.abs(dx*vx+dz*vz))}
  if((PX[0]-mx)*vx+(PZ[0]-mz)*vz<0){vx=-vx;vz=-vz} // the camera sits on the start line's side
  const el=1.0,tv=Math.tan(22.5*Math.PI/180),th=tv*W/Math.max(1,H),D=Math.max(400,maj*1.12/(0.92*th),min*Math.sin(el)*1.15/(0.8*tv));
  T.stillP=[mx+vx*Math.cos(el)*D,HAVG+Math.sin(el)*D,mz+vz*Math.cos(el)*D,mx,HAVG,mz,D];T.stillKey=key;return T.stillP}
// the haze of the track scene (track-scene.js sets the same numbers when it builds): pushed back for the still view
function tpFog(still){if(!scene.fog||!TRK)return;const n=still&&TP.stillP?TP.stillP[6]*0.8:Math.max(500,RAD*0.6),f=still&&TP.stillP?TP.stillP[6]*2.6:RAD*2+2400;
  if(scene.fog.near!==n)scene.fog.near=n;if(scene.fog.far!==f)scene.fog.far=f}
// smoothed centre line at (unwrapped) distance su: position and unit tangent
function tpSmooth(su,o){const s=wrapS(su),f=s/DS,i=Math.floor(f)%N,j=(i+1)%N,t=f-Math.floor(f),h=(i-1+N)%N,k=(j+1)%N;
  o.x=lerp(TP.SX[i],TP.SX[j],t);o.y=lerp(TP.SY[i],TP.SY[j],t);o.z=lerp(TP.SZ[i],TP.SZ[j],t);
  let tx=lerp(TP.SX[j]-TP.SX[h],TP.SX[k]-TP.SX[i],t),tz=lerp(TP.SZ[j]-TP.SZ[h],TP.SZ[k]-TP.SZ[i],t);const l=Math.hypot(tx,tz)||1;o.tx=tx/l;o.tz=tz/l;return o}
// the car starts 150 m before the line, so the first view is the start straight; `rise`: the drone climbs into place
function tpReset(rise){TP.s=wrapS(-150);TP.su=-150;TP.v=TP.prof?TP.prof[TP.s/DS|0]*TP_SPEED:30;TP.snap=true;TP.rise=rise&&flowMotion()?1:0;
  if(TP.lo){TP.lo.s=0;TP.lo.trailN=0}}

/* ---- the preview car (medium / high) ---- */
const tpGlowCol=t=>{const c=new THREE.Color(t.base),h={};c.getHSL(h);return c.setHSL(h.h,Math.min(1,h.s*1.1+0.1),Math.max(0.58,h.l))};
function tpCarMake(){const t=TEAMS[opts.team];
  if(!TP.car||TP.carTeam!==opts.team){if(TP.car)disposeCar(TP.car);TP.car=makeCar(t,t.nums[0]);TP.carTeam=opts.team;TP.car.lod.forEach(o=>o.visible=false);setAero(TP.car,0);
    if(typeof cockpitView==='function')cockpitView(TP.car,false);if(TP.car.swT)TP.car.swT.visible=false}
  if(!TP.glow){TP.glow=new THREE.Mesh(new THREE.PlaneGeometry(1,1),new THREE.MeshBasicMaterial({map:smokeTex,transparent:true,depthWrite:false,blending:THREE.AdditiveBlending,opacity:0.6,polygonOffset:true,polygonOffsetFactor:-4,polygonOffsetUnits:-4}));
    TP.glow.rotation.x=-Math.PI/2;TP.glow.renderOrder=2;TP.glow.frustumCulled=false}
  TP.glow.material.color.copy(tpGlowCol(t)).convertSRGBToLinear();
  if(TP.car.group.parent!==scene)scene.add(TP.car.group);if(TP.glow.parent!==scene)scene.add(TP.glow);TP.car.group.visible=true;TP.glow.visible=true}
function tpCarHide(){if(TP.car)TP.car.group.visible=false;if(TP.glow)TP.glow.visible=false}
const _tpa={},_tpb={},_tpc={},_tpd={};
function tpCarMove(dt){const T=TP,i=Math.floor(T.s/DS)%N,vt=Math.max(8,T.prof[i]*TP_SPEED);T.v+=(vt-T.v)*(1-Math.exp(-dt*1.2));T.s=wrapS(T.s+T.v*dt);T.su+=T.v*dt;
  at(T.s,lerpS(LINE,T.s),_tpa);return _tpa}
function tpFullTick(dt){const T=TP;if(!T.prof)return;const p=tpCarMove(dt);
  if(T.car){const g=T.car.group;g.position.set(p.x,p.y,p.z);g.rotation.set(-Math.atan(lerpS(GR,T.s)),p.h,0,'YXZ');T.rot+=T.v*dt/0.36;T.car.wheels.forEach(w=>w.rotation.x=T.rot)}
  if(T.glow){const k=T.still?Math.max(14,RAD*0.045):12;T.glow.position.set(p.x,p.y+0.1,p.z);T.glow.scale.set(k,k,1)}
  let px,py,pz,lx,ly,lz;
  if(T.still){const q=tpStillPose();px=q[0];py=q[1];pz=q[2];lx=q[3];ly=q[4];lz=q[5]} // one still view of the whole circuit
  else{const su=T.su,dip=lerpS(T.DIP,T.s),hb=127+18*Math.sin(su/1300*2*Math.PI+0.6),H=Math.min(150,Math.max(80,hb-(hb-86)*dip)),lat=72*Math.sin(su/1900*2*Math.PI+0.9);
    tpSmooth(su-100,_tpb);px=_tpb.x+_tpb.tz*lat;pz=_tpb.z-_tpb.tx*lat;py=_tpb.y+H;
    tpSmooth(su+70,_tpc);lx=p.x+(_tpc.x-p.x)*0.3;lz=p.z+(_tpc.z-p.z)*0.3;ly=p.y}
  tpFog(T.still);tpCamApply(px,py,pz,lx,ly,lz,dt,2.2,3.2)}
// springs between the wanted pose and the camera (frame-rate independent); a descent (to the race) overrides them
function tpCamApply(px,py,pz,lx,ly,lz,dt,wp,wl){const T=TP;
  if(T.snap){sprSnap(T.P,0,px);sprSnap(T.P,1,py-(T.rise?34:0));sprSnap(T.P,2,pz);sprSnap(T.L,0,lx);sprSnap(T.L,1,ly);sprSnap(T.L,2,lz);T.snap=false}
  let cx=sprStep(T.P,0,px,wp,dt),cy=sprStep(T.P,1,py,T.rise?1.6:wp,dt),cz=sprStep(T.P,2,pz,wp,dt),tx=sprStep(T.L,0,lx,wl,dt),ty=sprStep(T.L,1,ly,wl,dt),tz=sprStep(T.L,2,lz,wl,dt);
  if(T.rise&&Math.abs(cy-py)<0.5)T.rise=0;
  if(T.desc){const D=T.desc;D.t+=dt;const k=ezIO3(D.t/D.d);cx=lerp(D.p0[0],D.p1[0],k);cy=lerp(D.p0[1],D.p1[1],k);cz=lerp(D.p0[2],D.p1[2],k);tx=lerp(D.l0[0],D.l1[0],k);ty=lerp(D.l0[1],D.l1[1],k);tz=lerp(D.l0[2],D.l1[2],k)}
  camera.position.set(cx,cy,cz);camera.up.set(0,1,0);camera.near=T.mode==='line'?Math.max(1,RAD*0.01):0.5;camera.fov=45;
  if(camera.view&&camera.view.enabled)camera.clearViewOffset();camera.lookAt(tx,ty,tz);camera.updateProjectionMatrix()}
// to the race: the drone turns to the start line and comes down towards it (at most 520 m nearer, all the way when it is
// that close); the loading veil covers the second half. Returns false when there is nothing to animate.
function tpDescend(d){const T=TP;if(!T.on||T.have<0||tpCovered()||T.still)return false;const p=camera.position,P1=[0,0,0],L1=[0,0,0];
  if(T.mode==='full'){at(-55,0,_tpd);P1[0]=_tpd.x;P1[1]=_tpd.y+16;P1[2]=_tpd.z;at(25,0,_tpd);L1[0]=_tpd.x;L1[1]=_tpd.y;L1[2]=_tpd.z}
  else{const L=T.lo,v=new THREE.Vector3().copy(L.start).applyMatrix4(L.grp.matrixWorld);L1[0]=v.x;L1[1]=v.y;L1[2]=v.z;P1[0]=lerp(p.x,v.x,0.75);P1[1]=v.y+RAD*0.12;P1[2]=lerp(p.z,v.z,0.75)}
  const dist=Math.hypot(P1[0]-p.x,P1[2]-p.z),f=Math.min(1,520/Math.max(1,dist));
  T.desc={t:0,d,p0:[p.x,p.y,p.z],l0:[T.L.x[0],T.L.x[1],T.L.x[2]],p1:[lerp(p.x,P1[0],f),lerp(p.y,P1[1],Math.max(f,0.6)),lerp(p.z,P1[2],f)],l1:L1};return true}
// a view from high above the whole circuit (used to draw everything once before it is shown)
function tpOverviewCam(){if(TP.mode==='line'){const L=TP.lo;camera.position.copy(L.camPos);camera.lookAt(L.look)}
  else{camera.position.set(CX,HAVG+RAD*1.6+300,CZ+RAD*0.35);camera.lookAt(CX,HAVG,CZ)}camera.fov=60;camera.near=1;if(camera.view&&camera.view.enabled)camera.clearViewOffset();camera.updateProjectionMatrix()}

/* ---- low quality: the floating line ---- */
function tpLoScene(){if(TP.lo)return TP.lo;const sc=new THREE.Scene();sc.background=new THREE.Color(0x0a0e13);
  const grd=canvasTex(512,512,(c,w,h)=>{const g=c.createRadialGradient(w/2,h/2,8,w/2,h/2,w/2);g.addColorStop(0,'#1d2630');g.addColorStop(0.55,'#121921');g.addColorStop(1,'#0a0e13');c.fillStyle=g;c.fillRect(0,0,w,h);
    c.strokeStyle='rgba(150,175,200,.07)';c.lineWidth=1;for(let k=0;k<=w;k+=16){c.beginPath();c.moveTo(k,0);c.lineTo(k,h);c.stroke();c.beginPath();c.moveTo(0,k);c.lineTo(w,k);c.stroke()}
    const v=c.createRadialGradient(w/2,h/2,w*0.3,w/2,h/2,w/2);v.addColorStop(0,'rgba(10,14,19,0)');v.addColorStop(1,'rgba(10,14,19,1)');c.fillStyle=v;c.fillRect(0,0,w,h)});
  const ground=new THREE.Mesh(new THREE.CircleGeometry(1,64),new THREE.MeshBasicMaterial({map:grd,depthWrite:false}));ground.rotation.x=-Math.PI/2;ground.renderOrder=-1;sc.add(ground);
  const grp=new THREE.Group();sc.add(grp);
  const glowTex=canvasTex(8,64,(c,w,h)=>{const g=c.createLinearGradient(0,0,0,h);g.addColorStop(0,'rgba(255,255,255,0)');g.addColorStop(0.5,'rgba(255,255,255,1)');g.addColorStop(1,'rgba(255,255,255,0)');c.fillStyle=g;c.fillRect(0,0,w,h)});
  const add=THREE.AdditiveBlending;
  const mats={core:new THREE.MeshBasicMaterial({color:new THREE.Color(0xfff1d0).convertSRGBToLinear(),side:THREE.DoubleSide}),
    glow:new THREE.MeshBasicMaterial({map:glowTex,color:new THREE.Color(0xf2b33d).convertSRGBToLinear(),transparent:true,opacity:0.55,blending:add,depthWrite:false,side:THREE.DoubleSide}),
    wall:new THREE.MeshBasicMaterial({vertexColors:true,transparent:true,blending:add,depthWrite:false,side:THREE.DoubleSide}),
    floor:new THREE.MeshBasicMaterial({map:glowTex,color:new THREE.Color(0xf2b33d).convertSRGBToLinear(),transparent:true,opacity:0.16,blending:add,depthWrite:false}),
    mark:new THREE.MeshBasicMaterial({color:new THREE.Color(0xffffff),transparent:true,opacity:0.9,blending:add,depthWrite:false,side:THREE.DoubleSide})};
  const dot=new THREE.Sprite(new THREE.SpriteMaterial({map:smokeTex,transparent:true,depthWrite:false,blending:add,fog:false}));dot.renderOrder=5;grp.add(dot);
  const TN=28,tp=new Float32Array(TN*3),tc=new Float32Array(TN*4),tg=new THREE.BufferGeometry();tg.setAttribute('position',new THREE.BufferAttribute(tp,3));tg.setAttribute('color',new THREE.BufferAttribute(tc,4));
  const trail=new THREE.Points(tg,new THREE.PointsMaterial({map:smokeTex,size:1,transparent:true,depthWrite:false,blending:add,vertexColors:true,sizeAttenuation:true}));trail.frustumCulled=false;trail.renderOrder=4;grp.add(trail);
  TP.lo={scene:sc,ground,grp,mats,dot,trail,tp,tc,TN,meshes:[],for:-1,ang:0,s:0,pts:null,cum:null,len:1,start:new THREE.Vector3(),camPos:new THREE.Vector3(),look:new THREE.Vector3(),trailN:0};return TP.lo}
function tpLineFree(){const L=TP.lo;if(!L)return;L.meshes.forEach(m=>{L.grp.remove(m);m.geometry.dispose()});L.meshes=[]}
function* tpLineSteps(def){const idx=TRACKS.indexOf(def);if(trackGroup&&builtTrack!==idx){trackBuildAbort();builtTrack=-1} // one track scene at a time
  if(TRK!==def)loadTrackCore(def);yield 1;tpLineBuild(idx)}
function tpLineBuild(idx){const L=tpLoScene();tpLineFree();const n=N,st=Math.max(1,Math.round(4/DS)),m=Math.ceil(n/st);
  let ymin=1e9;for(let i=0;i<n;i++)ymin=Math.min(ymin,PY[i]);
  const ex=clamp(RAD*0.12/Math.max(HRANGE,4),1.5,5),lift=RAD*0.06,wc=Math.max(2,RAD*0.008),wg=Math.max(10,RAD*0.05);
  const P=new Float32Array((m+1)*3),Nn=new Float32Array((m+1)*2),cum=new Float32Array(m+1);
  for(let q=0;q<=m;q++){const i=(q*st)%n;P[q*3]=PX[i]-CX;P[q*3+1]=(PY[i]-ymin)*ex+lift;P[q*3+2]=PZ[i]-CZ;Nn[q*2]=NX[i];Nn[q*2+1]=NZ[i];
    if(q)cum[q]=cum[q-1]+Math.hypot(P[q*3]-P[q*3-3],P[q*3+1]-P[q*3-2],P[q*3+2]-P[q*3-1])}
  const strip=(w,yo,flatY)=>{const pos=new Float32Array((m+1)*6),uv=new Float32Array((m+1)*4),idx=[];
    for(let q=0;q<=m;q++){const x=P[q*3],y=flatY!=null?flatY:P[q*3+1]+yo,z=P[q*3+2],nx=Nn[q*2]*w/2,nz=Nn[q*2+1]*w/2;pos.set([x+nx,y,z+nz,x-nx,y,z-nz],q*6);uv.set([q/m,0,q/m,1],q*4);
      if(q<m){const a=q*2;idx.push(a,a+1,a+2,a+1,a+3,a+2)}}
    const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.BufferAttribute(pos,3));g.setAttribute('uv',new THREE.BufferAttribute(uv,2));g.setIndex(idx);return g};
  const wall=()=>{const pos=new Float32Array((m+1)*6),col=new Float32Array((m+1)*8),idx=[],c=new THREE.Color(0xf2b33d).convertSRGBToLinear();
    for(let q=0;q<=m;q++){const x=P[q*3],y=P[q*3+1],z=P[q*3+2];pos.set([x,y,z,x,0,z],q*6);col.set([c.r,c.g,c.b,0.3,c.r,c.g,c.b,0],q*8);if(q<m){const a=q*2;idx.push(a,a+1,a+2,a+1,a+3,a+2)}}
    const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.BufferAttribute(pos,3));g.setAttribute('color',new THREE.BufferAttribute(col,4));g.setIndex(idx);return g};
  const mk=(g,mat,ro)=>{const o=new THREE.Mesh(g,mat);o.renderOrder=ro;o.frustumCulled=false;L.grp.add(o);L.meshes.push(o)};
  mk(strip(wg*3,0,0.5),L.mats.floor,0);mk(wall(),L.mats.wall,1);mk(strip(wg,0.2),L.mats.glow,2);mk(strip(wc,0.4),L.mats.core,3);
  {const g=new THREE.BoxGeometry(wc*1.2,lift*0.9+P[1],wc*1.2);g.translate(P[0],(lift*0.9+P[1])/2,P[2]);mk(g,L.mats.mark,3)}
  L.pts=P;L.cum=cum;L.len=cum[m];L.m=m;L.start.set(P[0],P[1],P[2]);
  L.ground.scale.setScalar(RAD*4.2);
  const D=RAD*2.55+200,pitch=0.62;L.camPos.set(0,lift+D*Math.sin(pitch),D*Math.cos(pitch));L.look.set(0,lift*0.6,0);
  L.dot.material.color.copy(tpGlowCol(TEAMS[opts.team])).convertSRGBToLinear();L.dot.scale.setScalar(Math.max(18,RAD*0.07));L.trail.material.size=Math.max(8,RAD*0.03);
  L.for=idx;L.s=0;L.trailN=0}
function tpLinePoint(u,o){const L=TP.lo,d=((u%1)+1)%1*L.len;let a=0,b=L.m;while(b-a>1){const c=(a+b)>>1;if(L.cum[c]<=d)a=c;else b=c}
  const t=(d-L.cum[a])/Math.max(1e-6,L.cum[b]-L.cum[a]),P=L.pts;o.x=lerp(P[a*3],P[b*3],t);o.y=lerp(P[a*3+1],P[b*3+1],t);o.z=lerp(P[a*3+2],P[b*3+2],t);return o}
function tpLineTick(dt){const L=TP.lo;if(!L||L.for<0)return;const team=TEAMS[opts.team];
  if(!TP.still)L.ang+=dt*0.07;L.grp.rotation.y=L.ang;L.grp.updateMatrixWorld();
  L.s=(L.s+dt*Math.min(0.05,95/L.len))%1;tpLinePoint(L.s,_tpa);L.dot.position.set(_tpa.x,_tpa.y+Math.max(2,RAD*0.004),_tpa.z);
  const c=tpGlowCol(team).convertSRGBToLinear();
  for(let k=0;k<L.TN;k++){tpLinePoint(L.s-k*Math.min(0.0025,9/L.len),_tpb);L.tp[k*3]=_tpb.x;L.tp[k*3+1]=_tpb.y+1;L.tp[k*3+2]=_tpb.z;const a=(1-k/L.TN)*0.6;L.tc[k*4]=c.r;L.tc[k*4+1]=c.g;L.tc[k*4+2]=c.b;L.tc[k*4+3]=a}
  L.trail.geometry.attributes.position.needsUpdate=true;L.trail.geometry.attributes.color.needsUpdate=true;
  tpCamApply(L.camPos.x,L.camPos.y,L.camPos.z,L.look.x,L.look.y,L.look.z,dt,3,3)}

/* ---- the outline in the panel: drawn from the start line as the loading line ---- */
const TD_OL={def:null,pts:null,cum:null,len:1,p:1,drawn:-1};
function tdOutlinePrep(def){const cv=$('trkBig'),pts=TRACK_PTS[def.id];let x0=1e9,x1=-1e9,z0=1e9,z1=-1e9;for(let i=0;i<pts.length;i+=2){x0=Math.min(x0,pts[i]);x1=Math.max(x1,pts[i]);z0=Math.min(z0,pts[i+1]);z1=Math.max(z1,pts[i+1])}
  const pad=26,sc=Math.min((cv.width-pad*2)/(x1-x0),(cv.height-pad*2)/(z1-z0)),ox=(cv.width-(x1-x0)*sc)/2,oz=(cv.height-(z1-z0)*sc)/2,n=pts.length/2,P=new Float32Array((n+1)*2),cum=new Float32Array(n+1);
  for(let k=0;k<=n;k++){const i=(k%n)*2;P[k*2]=ox+(pts[i]-x0)*sc;P[k*2+1]=oz+(pts[i+1]-z0)*sc;if(k)cum[k]=cum[k-1]+Math.hypot(P[k*2]-P[k*2-2],P[k*2+1]-P[k*2-1])}
  TD_OL.def=def;TD_OL.pts=P;TD_OL.cum=cum;TD_OL.len=cum[n];TD_OL.n=n}
function tdOutlineStart(def){tdOutlinePrep(def);TD_OL.p=flowMotion()?0:1;TD_OL.drawn=-1;tdOutlineDraw()}
function tdOutlineFull(){const def=TRACKS[opts.track];if(TD_OL.def!==def)tdOutlinePrep(def);if(TD_OL.p<1&&!(TP.on&&TP.phase!=='idle'))TD_OL.p=1;TD_OL.drawn=-1;tdOutlineDraw()}
// the line advances at an even pace (0.75 s for a lap) but never past what is loaded, so it finishes with the scene
function tdOutlineTick(dt){const O=TD_OL;if(!O.def||O.p>=1)return;let cap=1;
  if(TP.on&&TRACKS[TP.want]===O.def){if(TP.phase==='out')cap=0.2;else if(TP.phase==='build')cap=0.2+0.75*Math.min(1,TP.stepI/TP.stepN);else if(TP.phase==='warm')cap=0.97}
  O.p=Math.min(cap,O.p+dt/0.75);if(Math.abs(O.p-O.drawn)>0.001)tdOutlineDraw()}
function tdOutlineDraw(){const O=TD_OL,cv=$('trkBig'),c=cv.getContext('2d'),P=O.pts;if(!P)return;O.drawn=O.p;c.clearRect(0,0,cv.width,cv.height);
  const L=O.len*O.p;let k=1;c.lineJoin='round';c.lineCap='round';c.beginPath();c.moveTo(P[0],P[1]);let hx=P[0],hy=P[1];
  for(;k<=O.n&&O.cum[k]<=L;k++)c.lineTo(P[k*2],P[k*2+1]);
  if(k<=O.n){const t=(L-O.cum[k-1])/Math.max(1e-6,O.cum[k]-O.cum[k-1]);hx=lerp(P[k*2-2],P[k*2],t);hy=lerp(P[k*2-1],P[k*2+1],t);c.lineTo(hx,hy)}else c.closePath();
  c.strokeStyle='rgba(0,0,0,.5)';c.lineWidth=11;c.stroke();c.strokeStyle='#f4f7fa';c.lineWidth=3.6;c.stroke();
  if(O.p<1){const g=c.createRadialGradient(hx,hy,0,hx,hy,18);g.addColorStop(0,'rgba(242,179,61,.95)');g.addColorStop(1,'rgba(242,179,61,0)');c.fillStyle=g;c.fillRect(hx-18,hy-18,36,36);c.fillStyle='#fff';c.beginPath();c.arc(hx,hy,3.4,0,7);c.fill()}
  const a=Math.atan2(P[5]-P[1],P[4]-P[0]);c.save();c.translate(P[0],P[1]);c.rotate(a);c.fillStyle='#f2b33d';c.strokeStyle='rgba(0,0,0,.6)';c.lineWidth=2;c.beginPath();c.moveTo(12,0);c.lineTo(-9,-8);c.lineTo(-9,8);c.closePath();c.stroke();c.fill();c.restore()}

/* ---- the numbers in the panel ease from the old track's values to the new one's ---- */
const TD_TW={el:null,from:[0,0,0,0,0],to:[0,0,0,0,0],cur:[0,0,0,0,0],t:1,d:0.4,bestBy:'',bestOk:[false,false]};
function tdStatsTo(def,anim){const T=TD_TW,st=TP_STAT[def.id]||[0,0],rec=parseFloat(ls.get('grid26.tt.'+def.id));
  if(!T.el)T.el=['tsKm','tsTurns','tsZones','tsHr','tsBest'].map($);
  const to=[def.km,def.turns,st[0],st[1],rec>0?rec:0];T.bestBy=rec>0?normalizePlayerName(ls.get('grid26.tt.'+def.id+'.name')):'';
  // no tween from or to "no record yet": the lap time just changes
  const instant=!anim||!flowMotion();T.from=T.cur.slice();T.to=to;if(!(T.from[4]>0&&to[4]>0))T.from[4]=to[4];
  T.t=instant?T.d:0;if(instant)T.cur=to.slice();tdStatsWrite()}
function tdStatsWrite(){const T=TD_TW,c=T.cur;if(!T.el)return;
  T.el[0].textContent=c[0].toFixed(3)+' km';T.el[1].textContent=String(Math.round(c[1]));T.el[2].textContent=Math.round(c[2])+' 段';T.el[3].textContent=Math.round(c[3])+' m';
  T.el[4].textContent=c[4]>0?fmt(c[4]):'—';const by=$('tsBestBy');if(by){const s=T.to[4]>0?T.bestBy:'這條賽道還沒有紀錄';if(by.textContent!==s)by.textContent=s}}
function tdStatsTick(dt){const T=TD_TW;if(T.t>=T.d)return;T.t=Math.min(T.d,T.t+dt);const k=ezIO3(T.t/T.d);for(let i=0;i<5;i++)T.cur[i]=T.from[i]+(T.to[i]-T.from[i])*k;if(T.t>=T.d)T.cur=T.to.slice();tdStatsWrite()}

/* ---- the two tabs of the panel (track info / race settings): a short cross-fade, the panel keeps its height ---- */
flChan('tdInfo',[$('tdPaneInfo')]);flChan('tdSet',[$('tdPaneSet')]);flSet(FL.ch.tdSet,0);$('tdPaneSet').style.visibility='hidden';
let tdTab='info';
function tdTabSet(t){if(t===tdTab)return;tdTab=t;const m=flowMotion(),on=t==='info'?'tdInfo':'tdSet',off=t==='info'?'tdSet':'tdInfo',C=FL.ch;
  $('tdTabInfo').setAttribute('aria-selected',String(t==='info'));$('tdTabSet').setAttribute('aria-selected',String(t==='set'));
  const pOn=C[on].els[0],pOff=C[off].els[0];pOn.style.visibility='';
  flAnim(C[off],0,0,0,m?0.14:0.2,0,()=>{if(tdTab!==(off==='tdInfo'?'info':'set'))pOff.style.visibility='hidden'});flAnim(C[on],1,0,0,m?0.2:0.2,m?0.06:0)}
$('tdTabInfo').onclick=()=>tdTabSet('info');$('tdTabSet').onclick=()=>tdTabSet('set');
// arrow keys move between the two tabs (the usual tab-list keyboard behaviour)
$('tdTabInfo').parentNode.addEventListener('keydown',e=>{if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;e.preventDefault();const t=tdTab==='info'?'set':'info';tdTabSet(t);$(t==='info'?'tdTabInfo':'tdTabSet').focus()});

/* ---- a faint frosted backing only where the picture behind a panel is bright ----
   About three times a second the drawn frame is copied on the GPU, shrunk to 48 × 30, and read back without waiting
   (WebGL 2: into a buffer, collected a frame or two later); the lightness behind each item (the brighter quarter of it — the brightest
   tenth for the large panel — so a bright stand behind part of a panel counts) switches its backing (16 % tint, light blur, as on the team screen)
   on above L* 66 and off again below L* 60; behind a very bright picture (above L* 82, off below 76: a white street
   circuit, a sunlit stand) the tint goes to 20 % with a little more blur — never more than that. */
const TP_FROST='#trackScreen .trk,#trackScreen .tdPanel,#trackScreen .tsHead .tsTitle,#trackScreen .tools .mini-btn,#trackScreen .tsLede,#trackScreen #backTeams';
const LUM={w:48,h:30,rt:null,scene:null,cam:null,pbo:null,sync:null,t:0,data:null,els:null,rect:null,on:null,dirty:true,gl2:false};
function lumInit(){const L=LUM;L.rt=new THREE.WebGLRenderTarget(L.w,L.h,{minFilter:THREE.LinearFilter,magFilter:THREE.LinearFilter,depthBuffer:false,stencilBuffer:false});
  L.mat=new THREE.MeshBasicMaterial({depthTest:false,depthWrite:false,toneMapped:false});L.scene=new THREE.Scene();const q=new THREE.Mesh(new THREE.PlaneGeometry(2,2),L.mat);q.frustumCulled=false;L.scene.add(q);
  L.cam=new THREE.OrthographicCamera(-1,1,1,-1,-1,1);L.data=new Uint8Array(L.w*L.h*4);L.gl2=!!renderer.capabilities.isWebGL2;
  if(L.gl2){const gl=renderer.getContext();L.pbo=gl.createBuffer();gl.bindBuffer(gl.PIXEL_PACK_BUFFER,L.pbo);gl.bufferData(gl.PIXEL_PACK_BUFFER,L.data.byteLength,gl.STREAM_READ);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null)}}
function lumReset(){LUM.dirty=true}
// called right after the track screen's frame is drawn
function tpFrost(now){const L=LUM;if(!TP.on||state!=='tracks')return;
  if(L.sync){const gl=renderer.getContext(),st=gl.clientWaitSync(L.sync,0,0);if(st===gl.TIMEOUT_EXPIRED)return;gl.deleteSync(L.sync);L.sync=null;
    gl.bindBuffer(gl.PIXEL_PACK_BUFFER,L.pbo);gl.getBufferSubData(gl.PIXEL_PACK_BUFFER,0,L.data);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null);lumApply();return}
  if(now-L.t<(L.gl2?320:900)||flowAnimating()||flSnap.shown||tpCovered()||TP.phase!=='idle')return;L.t=now;
  if(!L.rt)lumInit();try{flSnapSize();renderer.copyFramebufferToTexture(flSnap.at,flSnap.tex)}catch(e){return}
  if(L.mat.map!==flSnap.tex){if(!L.mat.map)L.mat.needsUpdate=true;L.mat.map=flSnap.tex}const rt0=renderer.getRenderTarget();renderer.setRenderTarget(L.rt);renderer.render(L.scene,L.cam);
  if(L.gl2){const gl=renderer.getContext();gl.bindBuffer(gl.PIXEL_PACK_BUFFER,L.pbo);gl.readPixels(0,0,L.w,L.h,gl.RGBA,gl.UNSIGNED_BYTE,0);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null);
    renderer.setRenderTarget(rt0);L.sync=gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE,0);gl.flush()}
  else{renderer.readRenderTargetPixels(L.rt,0,0,L.w,L.h,L.data);renderer.setRenderTarget(rt0);lumApply()}}
const LUM_V=new Float32Array(48*30);
const lumL=v=>{v/=255;return v>0.008856?116*Math.cbrt(v)-16:903.3*v}; // the target holds linear light: CIE lightness L*
function lumApply(){const L=LUM;
  if(!L.els){L.els=Array.from(document.querySelectorAll(TP_FROST));L.rect=new Float32Array(L.els.length*4);L.on=new Uint8Array(L.els.length);L.val=new Float32Array(L.els.length);L.grp=L.els.map(e=>e.classList.contains('trk')?1:0)}
  if(L.dirty){L.dirty=false;for(let i=0;i<L.els.length;i++){const r=L.els[i].getBoundingClientRect(),o=i*4;L.rect[o]=r.left;L.rect[o+1]=r.top;L.rect[o+2]=r.right;L.rect[o+3]=r.bottom;if(r.width<=0)L.rect[o]=L.rect[o+2]=-1}}
  const W=innerWidth,H=innerHeight,D=L.data;
  for(let i=0;i<L.els.length;i++){const o=i*4;if(L.rect[o+2]<=L.rect[o])continue;
    const x0=clamp(Math.floor(L.rect[o]/W*L.w),0,L.w-1),x1=clamp(Math.ceil(L.rect[o+2]/W*L.w)-1,x0,L.w-1),y0=clamp(Math.floor((1-L.rect[o+3]/H)*L.h),0,L.h-1),y1=clamp(Math.ceil((1-L.rect[o+1]/H)*L.h)-1,y0,L.h-1);
    let n=0;for(let y=y0;y<=y1;y++)for(let x=x0;x<=x1;x++){const p=(y*L.w+x)*4;LUM_V[n++]=lumL(0.2126*D[p]+0.7152*D[p+1]+0.0722*D[p+2])}
    const v=LUM_V.subarray(0,n);v.sort();L.val[i]=v[Math.floor((n>40?0.9:0.75)*(n-1))]}
  // the track cards switch together (the brightest card decides), so the list never looks patchy; everything else on its own
  let g=0;for(let i=0;i<L.els.length;i++)if(L.grp[i])g=Math.max(g,L.val[i]);
  for(let i=0;i<L.els.length;i++){const l=L.grp[i]?g:L.val[i],was=L.on[i],lv=l>(was>=2?76:82)?2:l>(was>=1?60:66)?1:0;
    if(lv!==was){L.on[i]=lv;L.els[i].classList.toggle('frost',lv>0);L.els[i].classList.toggle('frost2',lv>1)}}}
addEventListener('resize',lumReset);
if(window.ResizeObserver){const ro=new ResizeObserver(lumReset);['#trackScreen .tsList','#trackScreen .tsSide','#trackScreen .tsHead'].forEach(s=>{const e=document.querySelector(s);if(e)ro.observe(e)})}
