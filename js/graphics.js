'use strict';
/* Grid 2026 — 畫質分級、起跑 UI、賽車線 */
/* ================= GRAPHICS QUALITY ================= */
const GFX={low:{lv:0,pr:1,sh:0,trees:0.35,smoke:0,name:'低畫質'},mid:{lv:1,pr:1.5,sh:0,trees:0.7,smoke:0.5,name:'中畫質'},high:{lv:2,pr:2,sh:1024,trees:1,smoke:1,name:'高畫質'}};
const gfx=()=>GFX[settings.assist.gfx]||GFX.mid;
// real-time shadows only on high (a 1024 map that only covers the ground around the player's car, see sunFollow)
function applyGfx(){const q=gfx();renderer.setPixelRatio(Math.min(devicePixelRatio,q.pr)*(typeof renderScaleNow==='function'?renderScaleNow():1));resize();if(typeof PERF==='object')PERF.ratio=renderer.getPixelRatio();
  sun.castShadow=q.sh>0;if(q.sh&&sun.shadow.mapSize.x!==q.sh){sun.shadow.mapSize.set(q.sh,q.sh);if(sun.shadow.map){sun.shadow.map.dispose();sun.shadow.map=null}}
  if(trackGroup){trackGroup.traverse(o=>{if(o.userData.q!=null)o.visible=q.lv>=o.userData.q;if(o.isMesh&&!o.isInstancedMesh&&!o.userData.crowd&&o.material&&o.material.isMeshLambertMaterial)o.receiveShadow=true});
    (trackGroup.userData.inst||[]).forEach(m=>{if(m.userData.full==null)m.userData.full=m.count;m.count=Math.max(1,Math.ceil(m.userData.full*q.trees))})}
  smokePts.visible=q.smoke>0;chevronQuality();if(typeof todLights==='function')todLights();crowdGfx()}
// the 1024 shadow map covers the ground around the player's car (on the track screen: the preview car)
function sunFollow(){if(state==='menu')return;const p=state==='tracks'?(TP.car&&TP.car.group.visible?TP.car.group.position:null):player&&(player.r||player);if(!p)return;sun.position.set(p.x-60,p.y+90,p.z+45);sun.target.position.set(p.x,p.y,p.z);sun.target.updateMatrixWorld()}
// tyre smoke: a small pool of soft points
const SM_N=48,smPos=new Float32Array(SM_N*3),smCol=new Float32Array(SM_N*4),smP=[];let smNext=0,smSkip=0;
for(let i=0;i<SM_N;i++){smP.push({life:0,vx:0,vy:0,vz:0});smPos[i*3+1]=-999}
const smokeTex=canvasTex(64,64,(c,w,h)=>{const g=c.createRadialGradient(w/2,h/2,2,w/2,h/2,w/2);g.addColorStop(0,'rgba(255,255,255,.9)');g.addColorStop(1,'rgba(255,255,255,0)');c.fillStyle=g;c.fillRect(0,0,w,h)});
const smokeGeo=new THREE.BufferGeometry();smokeGeo.setAttribute('position',new THREE.BufferAttribute(smPos,3));smokeGeo.setAttribute('color',new THREE.BufferAttribute(smCol,4));
const smokePts=new THREE.Points(smokeGeo,new THREE.PointsMaterial({size:1.5,map:smokeTex,transparent:true,depthWrite:false,vertexColors:true,sizeAttenuation:true}));smokePts.frustumCulled=false;smokePts.renderOrder=4;scene.add(smokePts);
function emitSmoke(x,y,z){const r=gfx().smoke;if(!r)return;smSkip+=r;if(smSkip<1)return;smSkip-=1;const i=smNext;smNext=(smNext+1)%SM_N;const p=smP[i];p.life=1;p.vx=(Math.random()-.5)*1.6;p.vy=0.9+Math.random()*0.8;p.vz=(Math.random()-.5)*1.6;smPos[i*3]=x;smPos[i*3+1]=y;smPos[i*3+2]=z}
const flame=new THREE.Sprite(new THREE.SpriteMaterial({map:smokeTex,color:0xffa24a,transparent:true,depthWrite:false,blending:THREE.AdditiveBlending,fog:false}));flame.visible=false;flame.scale.set(0.9,0.9,1);scene.add(flame);
function tickFlame(dt){if(popFlash>0)popFlash-=dt;const on=popFlash>0&&gfx().lv>=2&&state==='race'&&!!player;flame.visible=on;if(on){const p=player.r||player;flame.position.set(p.x-Math.sin(p.h)*2.75,p.y+0.42,p.z-Math.cos(p.h)*2.75)}}
function tickSmoke(dt){let any=false;for(let i=0;i<SM_N;i++){const p=smP[i];if(p.life<=0)continue;any=true;p.life-=dt*0.9;smPos[i*3]+=p.vx*dt;smPos[i*3+1]+=p.vy*dt;smPos[i*3+2]+=p.vz*dt;const a=Math.max(0,p.life);smCol[i*4]=smCol[i*4+1]=smCol[i*4+2]=0.92;smCol[i*4+3]=a*0.38;if(p.life<=0)smPos[i*3+1]=-999}
  if(any){smokeGeo.attributes.position.needsUpdate=true;smokeGeo.attributes.color.needsUpdate=true}}
let fpsAvg=60,fpsL=0,fpsShown=0;
/* ================= LAUNCH UI ================= */
{const C=2*Math.PI*102*0.75;$('launchArc').setAttribute('stroke-dasharray',`0 ${(LAUNCH_LO/13000*C).toFixed(1)} ${((LAUNCH_HI-LAUNCH_LO)/13000*C).toFixed(1)} 2000`)}
let launchShown=null;
function tickLaunchUI(){const on=clutchPhase(),held=on&&(input.clutchK||input.clutchT),key=on?(held?2:1):0;
  if(!touchEdit){const was=!$('tClutch').hidden;show('tClutch',on);if(on&&!was)resolveTouchOverlaps()} // placed (free of the wheel, view button, gauge, tyres) before it is drawn
  if(key===launchShown)return;launchShown=key;show('launchTip',on);$('launchArc').setAttribute('visibility',on?'visible':'hidden');
  if(on)$('launchTip').innerHTML=held?'踩油門，把轉速停在<b>綠色區</b>，燈滅就放開':(tutTouch()?'彈射起步：按住<b>離合器</b>再踩油門':`彈射起步：按住 ${tK('aero')} 再踩油門`)}
/* ================= RACING LINE ================= */
// colour = how hard the car would have to brake, from its speed right now, to make the slowest point still ahead
const RL_W=150,RL_LA=230,rlSev=new Float32Array(RL_W);
const sstep=(a,b,x)=>{const t=clamp((x-a)/(b-a),0,1);return t*t*(3-2*t)};
// the line ribbon has the shared track rows (2 or 3 per sample, 2 vertices = 8 floats per row); colour every row of sample i
function rlSet(i,r,g,b,a){const put=o=>{rlCol[o]=r;rlCol[o+1]=g;rlCol[o+2]=b;rlCol[o+3]=a;rlCol[o+4]=r;rlCol[o+5]=g;rlCol[o+6]=b;rlCol[o+7]=a};for(let k=ROW0[i];k<ROW0[i+1];k++)put(k*8);if(i===0)put((NROW-1)*8)}
function cycleLine(){const A=settings.assist,o=['full','corner','off'];A.line=o[(o.indexOf(A.line||'full')+1)%3];saveSettings();renderPauseLine();toast('賽車線：'+{full:'完整顯示',corner:'僅限彎道',off:'關閉'}[A.line])}
function renderPauseLine(){const el=$('pauseLine');if(!el)return;const m=settings.assist.line||'full';[...el.children].forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.v===m)));
  const st=$('pauseLineStyle'),sv=settings.assist.lineStyle==='flat'?'flat':'3d';if(st)[...st.children].forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.v===sv)))}
{const el=$('pauseLine');if(el)[...el.children].forEach(b=>b.onclick=()=>{settings.assist.line=b.dataset.v;saveSettings();renderPauseLine()})}
// racing-line style in the pause menu: takes effect on the very next frame (updateLine reads it every frame)
{const el=$('pauseLineStyle');if(el)[...el.children].forEach(b=>b.onclick=()=>{settings.assist.lineStyle=b.dataset.v;saveSettings();renderPauseLine();toast('賽車線樣式：'+(b.dataset.v==='flat'?'平面':'立體'))})}
// ---- 3-D racing line: V-shaped chevrons (Settings · 賽車線樣式 立體) -------------------------------------------------
// Every chevron of the lap sits at a fixed spot on the racing line (pitch 2.2 m: 1.6 m chevron + 0.6 m gap), tip pointing
// along the line, tilted with the road's slope and banking and floating 2 cm above it. Their matrices are worked out
// once per track; each frame only the ~70 within 150 m ahead are copied into one InstancedMesh with their own colour
// and opacity (green / yellow / red as the flat line, X-mode flashing, corner-only fade, near the car faded out).
const CHEV_L=1.6,CHEV_W=0.68,CHEV_PITCH=2.2,CHEV_AHEAD=150,CHEV_CAP=80;
let chev=null;
// the chevron: 3 cm thick with bevelled edges; shading is baked into the vertex colours (top bright, bevels a little
// darker, sides darker still) so it reads as solid whatever the sun does. Low quality: plain V, flat colour.
function chevronGeo(simple){const L=CHEV_L,W=CHEV_W,sl=0.62,sh=new THREE.Shape();
  sh.moveTo(0,L/2);sh.lineTo(W/2,L/2-sl);sh.lineTo(W/2,-L/2);sh.lineTo(0,-L/2+sl);sh.lineTo(-W/2,-L/2);sh.lineTo(-W/2,L/2-sl);sh.closePath();
  const bt=simple?0:0.007,bs=simple?0:0.016,g=new THREE.ExtrudeGeometry(sh,{depth:0.03-2*bt,bevelEnabled:!simple,bevelThickness:bt,bevelSize:bs,bevelOffset:-bs,bevelSegments:1,curveSegments:1});
  g.rotateX(Math.PI/2);g.translate(0,0.03-bt,0); // shape +y becomes forward (+z), the extrusion goes down: bottom at y 0, top at 0.03
  const n=g.attributes.normal,col=new Float32Array(n.count*3);for(let k=0;k<n.count;k++){const ny=n.getY(k),v=simple?1:ny>0.95?1:ny>0.2?0.8:ny>-0.5?0.58:0.42;col[k*3]=col[k*3+1]=col[k*3+2]=v}
  g.setAttribute('color',new THREE.BufferAttribute(col,3));g.setAttribute('instAlpha',new THREE.InstancedBufferAttribute(new Float32Array(CHEV_CAP),1).setUsage(THREE.DynamicDrawUsage));return g}
function chevronMat(){const m=new THREE.MeshBasicMaterial({vertexColors:true,transparent:true,depthWrite:true,fog:false,polygonOffset:true,polygonOffsetFactor:-2,polygonOffsetUnits:-2});
  // per-instance opacity: InstancedMesh has a colour per instance but no alpha, so one float attribute is added
  m.onBeforeCompile=sh=>{sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\nattribute float instAlpha;\nvarying float vInstAlpha;').replace('#include <begin_vertex>','#include <begin_vertex>\n\tvInstAlpha=instAlpha;');
    sh.fragmentShader=sh.fragmentShader.replace('#include <common>','#include <common>\nvarying float vInstAlpha;').replace('#include <fog_fragment>','gl_FragColor.a*=vInstAlpha;\n#include <fog_fragment>')};
  m.customProgramCacheKey=()=>'chevron';return m}
// the matrix of one chevron at s on the path ln(s) (metres across): written into out at off
const _cvA={},_cvB={},_cvC={},_cvL={},_cvR={},_cvX=new THREE.Vector3(),_cvY=new THREE.Vector3(),_cvZ=new THREE.Vector3(),_cvM=new THREE.Matrix4();
function chevMat(s,ln,out,off){const a=_cvA,b=_cvB,c=_cvC,l=_cvL,r=_cvR,X=_cvX,Y=_cvY,Z=_cvZ;
  at(s-CHEV_L/2,ln(s-CHEV_L/2),a);at(s+CHEV_L/2,ln(s+CHEV_L/2),b);at(s,ln(s),c);at(s,ln(s)+0.4,l);at(s,ln(s)-0.4,r);
  Z.set(b.x-a.x,b.y-a.y,b.z-a.z).normalize();X.set(l.x-r.x,l.y-r.y,l.z-r.z);X.addScaledVector(Z,-X.dot(Z)).normalize();Y.crossVectors(Z,X);
  _cvM.makeBasis(X,Y,Z).setPosition(c.x+Y.x*0.02,c.y+Y.y*0.02,c.z+Y.z*0.02);_cvM.toArray(out,off)}
function buildChevrons(G){const n=Math.max(1,Math.round(TL/CHEV_PITCH)),S=TL/n,mats=new Float32Array(n*16),ln=s=>lerpS(LINE,s);
  for(let k=0;k<n;k++)chevMat(k*S,ln,mats,k*16);
  const simple=gfx().lv===0,mesh=new THREE.InstancedMesh(chevronGeo(simple),chevronMat(),CHEV_CAP);mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
  mesh.setColorAt(0,new THREE.Color(1,1,1));mesh.instanceColor.setUsage(THREE.DynamicDrawUsage);mesh.count=0;mesh.frustumCulled=false;mesh.renderOrder=3;mesh.visible=false;mesh.userData.chevron=true;G.add(mesh);
  chev={mesh,n,S,mats,simple}}
// low quality uses the plain chevron: swap the geometry in place when the quality setting changes
function chevronQuality(){if(!chev)return;const simple=gfx().lv===0;if(simple===chev.simple)return;const old=chev.mesh.geometry;chev.mesh.geometry=chevronGeo(simple);old.dispose();chev.simple=simple}
const lineStyle=()=>settings.assist.lineStyle==='flat'?'flat':'3d';
// racing-line colours (linear RGB 0–1): green = full throttle, yellow = lift, red = brake hard (also shown by the guide)
const RL_RGB={go:[0.16,1,0.42],lift:[1,0.84,0.1],brake:[1,0.16,0.14]};
function updateLine(){if(!rlMesh)return;const mode=settings.assist.line||'full',p=player,prof=PROFILES[opts.team];
  const vis=mode!=='off'&&state==='race'&&!!p&&!!prof&&prof.length===N&&!p.ap&&!(FORM.on&&(p.fParked||p.fGlide)), // shown in the pit lane too (time trial starts there); hidden only while the team drives the car (and once the car stands in its grid slot)
    guide=vis&&FORM.on&&!!chev, // formation lap: the chevrons lead into the player's own grid slot, whichever line style is set
    d3=vis&&!!chev&&(lineStyle()==='3d'||guide);
  if(rlMesh.visible!==(vis&&!d3))rlMesh.visible=vis&&!d3;if(chev&&chev.mesh.visible!==d3)chev.mesh.visible=d3;if(!vis)return;
  for(let c=0;c<rlN;c++)rlSet((rlI0+c)%N,0,0,0,0);
  const v=Math.max(p.v,0),k=0.5*PHY.rho*PHY.ClA_Z/PHY.m,aMax=PHY.mu*p.team.grip*(PHY.g+k*v*v)+0.5*PHY.rho*PHY.CdA_Z*v*v/PHY.m;
  const i0=(p.idx+2)%N;let run=0;
  if(CORE.java)coreSev(p,rlSev); // Java core: RacingLine.severity (same numbers)
  else for(let c=RL_LA;c>=0;c--){const j=(i0+c)%N,vp=prof[j],r=(v*v-vp*vp)/(2*(c+2)*DS)/aMax;if(r>run)run=r;if(c<RL_W)rlSev[c]=run}
  const flash=p.aero>0.5&&((performance.now()/110|0)&1);
  if(d3){updateChevrons(p,i0,mode,flash,guide);return}
  for(let c=0;c<RL_W;c++){const j=(i0+c)%N,sv=rlSev[c],y=sstep(0.26,0.38,sv),rd=sstep(0.58,0.72,sv);
    const G=RL_RGB.go,Y=RL_RGB.lift,R=RL_RGB.brake,r=lerp(lerp(G[0],Y[0],y),R[0],rd),g=lerp(lerp(G[1],Y[1],y),R[1],rd),b=lerp(lerp(G[2],Y[2],y),R[2],rd);
    let a=0.66*Math.min(1,c/4)*Math.min(1,(RL_W-c)/36);
    if(mode==='corner')a*=Math.max(sstep(0.14,0.28,sv),clamp(Math.abs(KS[j])*320-0.6,0,1));
    if(flash&&rd>0.5)a*=0.25;
    rlSet(j,r,g,b,a)}
  rlI0=i0;rlN=RL_W;rlMesh.geometry.attributes.color.needsUpdate=true}

// colour (same green / yellow / red rule as the flat line) and opacity for every chevron within 150 m ahead
const _cc=new THREE.Color();
// guide (formation lap): the chevrons follow the path the car takes into its own grid slot (formLineD, formation.js),
// turn yellow over the last FORM_COL metres (from where the path runs straight down the slot's column) and end on the slot
function updateChevrons(p,i0,mode,flash,guide){const m=chev.mesh,arr=m.instanceMatrix.array,al=m.geometry.attributes.instAlpha.array,S=chev.S,n=chev.n,cp=camMode===1;
  const k0=Math.floor(p.s/S)+1,rem=guide?formRem(p):0;let cnt=0;
  for(let q=0;q<n&&cnt<CHEV_CAP;q++){const k=(k0+q)%n,along=((k*S-p.s)%TL+TL)%TL;if(along>CHEV_AHEAD)break;
    const rs=rem-along,gd=guide&&rs<FORM_APP+10;if(guide&&rs<0)break; // nothing beyond the slot
    let co=((k*S/DS-i0)%N+N)%N;if(co>N-RL_W)co=0; /* just ahead of the first coloured sample: same colour as it */const c0=Math.floor(co);if(c0>=RL_W-1)break;const sv=lerp(rlSev[c0],rlSev[c0+1],co-c0),j=(i0+c0)%N;
    const y=sstep(0.26,0.38,sv),rd=sstep(0.58,0.72,sv);let r=lerp(lerp(0.16,1,y),1,rd),g=lerp(lerp(1,0.84,y),0.16,rd),bl=lerp(lerp(0.42,0.1,y),0.14,rd);
    if(guide){const t=sstep(FORM_COL+12,FORM_COL-4,rs),Y=RL_RGB.lift;r=lerp(r,Y[0],t);g=lerp(g,Y[1],t);bl=lerp(bl,Y[2],t)}
    // fades: out within ~4 m of the nose (further in the cockpit, so nothing looms at the lens), in towards 150 m
    let a=(cp?0.95:0.82)*sstep(cp?5:2.6,cp?14:6.6,along)*Math.min(1,(CHEV_AHEAD-along)/30); // seen almost edge-on from the cockpit: full strength there
    if(mode==='corner'&&!gd)a*=Math.max(sstep(0.14,0.28,sv),clamp(Math.abs(KS[j])*320-0.6,0,1));
    if(flash&&rd>0.5)a*=0.25;if(a<0.01)continue;
    if(gd)chevMat(k*S,s=>formLineD(p,rs-(s-k*S),s,false),arr,cnt*16);else for(let e=0;e<16;e++)arr[cnt*16+e]=chev.mats[k*16+e];
    _cc.setRGB(r,g,bl);m.setColorAt(cnt,_cc);al[cnt]=a;cnt++}
  m.count=cnt;m.instanceMatrix.needsUpdate=true;m.instanceColor.needsUpdate=true;m.geometry.attributes.instAlpha.needsUpdate=true}
