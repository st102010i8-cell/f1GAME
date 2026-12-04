'use strict';
/* Grid 2026 — 選車隊畫面的車庫展示 */
/* ================= GARAGE SHOWCASE ================= */
// The team screen's car stands in its own small scene, a pit garage. The garage, all five team cars and the five team
// banners are built once when the team screen opens (one piece per frame behind the loading veil, see flow.js), shaders
// are compiled and textures uploaded before the first visible frame, and everything stays while the player moves
// between the team and the track screen. A team change only moves cars, switches which one is visible and blends
// colours: it never builds a geometry, a material or a texture. Everything is disposed when a race starts (behind the
// loading veil), so nothing of it is left in the race.
// Room: 22 m wide (x ±11), 26 m deep (z ±13), 5.6 m high; the parked car stands at the origin with its nose (+z) toward
// the roller door. Behind the back wall a passage fades to black: cars back out into it and drive in from it.
// Quality: low keeps walls, floor, banners, door and cars with two simple lights; mid / high add the ceiling light rig
// (three rows with their own lights), tool carts and tyre racks under blankets.
// Motion (everything runs on the garage's own frame-time clock, so 30, 45, 60 and 120 FPS look the same):
//  · intro on entry: the door rolls up (1.2 s, slow - fast - slow), the lamp rows fade on one after another (0.15 s each)
//    with the ambient light, the camera follows a curve from the door to the car's front quarter (1.5 s) and runs on
//    into the slow orbit at the orbit's own speed; the menu fades and slides in during the second half of the push.
//    A tap speeds the rest of the intro up (~0.55 s) instead of cutting it.
//  · team change (~1.2 s, three overlapping moves): the parked car reverses out (slow, then fast; the wheels turn with
//    the distance), the lights dip and walls, banners and crew kit blend to the new team in 0.4 s, the new car drives in
//    (fast, then slowing) and nods once on its suspension as it stops. A new click retargets from wherever things are:
//    nothing queues, nothing replays, nothing jumps.
//  · camera position and look target each follow their own critically damped spring, so framing changes never jump.
// Static garage (setting 選車展示動畫 off, or the system asks for reduced motion): no intro, no orbit, a team change is
// a 0.2 s cross-fade (flow.js).
let GRG=null;
const GAR_W=22,GAR_D=26,GAR_H=5.6,GAR_DOOR_W=14,GAR_DOOR_H=4.6,GAR_PASS_W=4.6,GAR_PASS_H=3.4;
const GAR_A0=0.96;          // orbit angle where the intro ends: front-right three-quarter view
const GAR_SPIN=-0.25;       // orbit speed, rad/s (this way round, the intro's push-in runs straight on into the orbit)
const GAR_HIDE=-17.6;       // car lane: a car this far back is behind the black plane in the passage, out of sight
const GAR_TOUT=0.55,GAR_TIN=0.65,GAR_BLEND=0.4,GAR_BLEND_DELAY=0.05;
// intro timeline (seconds on the garage clock)
const GAR_I={door0:0.15,door:1.2,rows:[0.55,0.85,1.15],row:0.15,cam0:1.1,cam:1.5,look0:1.0,look:1.4,crew:1.3,hint:0.3,ui:1.85,end:2.6,skip:0.55};
// suspension nod: a damped spring (1.6 Hz, damping 0.32) driven by the car's acceleration, at most ~1.1°
const GAR_NOD_W=2*Math.PI*1.6,GAR_NOD_Z=0.32,GAR_NOD_K=0.02,GAR_NOD_MAX=0.02,GAR_NOD_Y=0.3;
const garRM=window.matchMedia?matchMedia('(prefers-reduced-motion: reduce)'):null;
const garMotion=()=>settings.assist.showcase!==false&&!(garRM&&garRM.matches);
// a dialog on top, or the loading veil still there: the intro waits (it starts on a picture the player can see)
const garModal=()=>!$('tutAsk').hidden||!$('settings').hidden||!$('fsHelp').hidden||!$('veil').hidden;
const garSmooth=x=>{x=clamp(x,0,1);return x*x*x*(x*(x*6-15)+10)};
const garCol=hex=>new THREE.Color(hex).convertSRGBToLinear();

// ---- textures (greyscale ones are tinted by the material colour) ----
function garFloorTex(){return canvasTex(440,520,(c,w,h)=>{
  c.fillStyle='#5b6169';c.fillRect(0,0,w,h);
  for(let i=0;i<9000;i++){const v=Math.random();c.fillStyle=v>0.5?'rgba(255,255,255,.035)':'rgba(0,0,0,.05)';c.fillRect(Math.random()*w,Math.random()*h,1+Math.random()*2,1+Math.random()*2)}
  c.save();c.translate(w/2,h/2);c.scale(w/GAR_W,h/GAR_D); // draw in metres: x right, y = z toward the door
  c.fillStyle='rgba(0,0,0,.09)';for(let x=-11;x<=11;x+=2.75)c.fillRect(x-0.015,-13,0.03,26);for(let z=-13;z<=13;z+=2.6)c.fillRect(-11,z-0.015,22,0.03);
  // pit box outline, centre line and the crew marks at each wheel and jack
  c.strokeStyle='#eef1f4';c.lineWidth=0.11;c.strokeRect(-2.2,-3.8,4.4,7.6);
  c.setLineDash([0.45,0.35]);c.lineWidth=0.06;c.beginPath();c.moveTo(0,-3.6);c.lineTo(0,3.6);c.stroke();c.setLineDash([]);
  c.fillStyle='#f2c230';[[1.75,0.8],[-1.65,0.76]].forEach(([z,x])=>[-1,1].forEach(s=>{const cx=s*(x+0.62);c.fillRect(cx-0.08,z-0.45,0.16,0.9);c.fillRect(cx-0.3,z-0.05,0.6,0.1)}));
  c.fillRect(-0.35,3.95,0.7,0.12);c.fillRect(-0.06,3.95,0.12,0.45);c.fillRect(-0.35,-4.07,0.7,0.12);c.fillRect(-0.06,-4.4,0.12,0.45);
  // hazard line at the door
  c.save();c.beginPath();c.rect(-7,12.3,14,0.5);c.clip();c.fillStyle='#1a1c1f';c.fillRect(-7,12.3,14,0.5);c.fillStyle='#f2c230';for(let x=-7.5;x<7.5;x+=0.6){c.beginPath();c.moveTo(x,12.8);c.lineTo(x+0.3,12.8);c.lineTo(x+0.6,12.3);c.lineTo(x+0.3,12.3);c.closePath();c.fill()}c.restore();
  c.restore()})}
function garPanelTex(){return canvasTex(256,256,(c,w,h)=>{const g=c.createLinearGradient(0,0,0,h);g.addColorStop(0,'#f2f2f2');g.addColorStop(1,'#d2d2d2');c.fillStyle=g;c.fillRect(0,0,w,h);
  c.fillStyle='rgba(0,0,0,.28)';c.fillRect(0,0,w,3);c.fillRect(0,0,3,h);c.fillStyle='rgba(255,255,255,.35)';c.fillRect(3,3,w-3,2);c.fillRect(3,3,2,h-3);
  c.fillStyle='rgba(0,0,0,.18)';[[14,14],[w-14,14],[14,h-14],[w-14,h-14]].forEach(([x,y])=>{c.beginPath();c.arc(x,y,3,0,7);c.fill()})},true)}
function garCladTex(){return canvasTex(128,128,(c,w,h)=>{c.fillStyle='#d9dde1';c.fillRect(0,0,w,h);for(let x=0;x<w;x+=16){c.fillStyle='rgba(0,0,0,.16)';c.fillRect(x,0,2,h);c.fillStyle='rgba(255,255,255,.25)';c.fillRect(x+2,0,1,h)}},true)}
function garDoorTex(){return canvasTex(64,64,(c,w,h)=>{c.fillStyle='#e4e7ea';c.fillRect(0,0,w,h);c.fillStyle='rgba(0,0,0,.35)';c.fillRect(0,h-6,w,6);c.fillStyle='rgba(255,255,255,.5)';c.fillRect(0,0,w,3);c.fillStyle='rgba(0,0,0,.12)';c.fillRect(0,h/2,w,2)},true)}
// a team banner: name, code and car number in the team's own colours (one canvas per team, drawn once)
function garBannerDraw(c,w,h,t){const base=t.base,acc=t.acc;c.clearRect(0,0,w,h);
  c.fillStyle=base;c.fillRect(0,0,w,h);
  c.fillStyle='rgba(0,0,0,.18)';c.fillRect(0,h*0.5,w,h*0.5);
  c.fillStyle=acc;c.fillRect(0,0,w,9);c.fillRect(0,h-9,w,9);
  // code block, slanted
  c.beginPath();c.moveTo(34,24);c.lineTo(250,24);c.lineTo(226,h-24);c.lineTo(10,h-24);c.closePath();c.fill();
  c.fillStyle=base;c.textAlign='center';c.textBaseline='middle';c.font='italic 800 84px "Saira Condensed","Arial Narrow",Arial,sans-serif';c.fillText(t.code,130,h/2+4);
  c.fillStyle=acc;c.textAlign='left';c.font='italic 800 92px "Saira Condensed","Arial Narrow",Arial,sans-serif';
  const name=t.name.toUpperCase(),mx=w-290-200;let fs=92;while(fs>40){c.font=`italic 800 ${fs}px "Saira Condensed","Arial Narrow",Arial,sans-serif`;if(c.measureText(name).width<=mx)break;fs-=4}c.fillText(name,286,h/2+4);
  c.textAlign='right';c.font='italic 800 100px "Saira Condensed","Arial Narrow",Arial,sans-serif';c.fillText('#'+t.nums[0],w-34,h/2+6);
  c.globalAlpha=0.55;c.font='700 22px "Saira Condensed","Arial Narrow",Arial,sans-serif';c.fillText('2026 SEASON',w-160,h-34);c.globalAlpha=1}
// the banner material samples all five team banners and mixes them with the team weights (GRG.W): a team change blends
// the lettering and colours in the shader, with no canvas redraw and no texture upload
function garBannerMat(G){const n=TEAMS.length;G.banCv=[];const tex=G.banTex=TEAMS.map(t=>{const cv=document.createElement('canvas');G.banCv.push(cv);cv.width=1024;cv.height=170;garBannerDraw(cv.getContext('2d'),cv.width,cv.height,t);
    const tx=new THREE.CanvasTexture(cv);tx.encoding=THREE.sRGBEncoding;tx.anisotropy=renderer.capabilities.getMaxAnisotropy();return garOwn(G,tx)});
  const m=new THREE.MeshLambertMaterial({map:tex[0],emissive:0xffffff,emissiveMap:tex[0],emissiveIntensity:0.18});
  let decl='uniform float gW['+n+'];',sum='texture2D(map,vUv)*gW[0]';for(let i=1;i<n;i++){decl+='uniform sampler2D gT'+i+';';sum+='+texture2D(gT'+i+',vUv)*gW['+i+']'}
  m.onBeforeCompile=sh=>{for(let i=1;i<n;i++)sh.uniforms['gT'+i]={value:tex[i]};sh.uniforms.gW={value:G.W};
    sh.fragmentShader=sh.fragmentShader.replace('#include <map_pars_fragment>','#include <map_pars_fragment>\n'+decl)
      .replace('#include <map_fragment>','vec4 garTx='+sum+';\ndiffuseColor*=mapTexelToLinear(garTx);')
      .replace('#include <emissivemap_fragment>','totalEmissiveRadiance*=emissiveMapTexelToLinear(garTx).rgb;')};
  m.customProgramCacheKey=()=>'garBanner'+n;
  return garOwn(G,m)}

// ---- geometry helpers: every geometry, material and texture the garage makes is listed in GRG.own ----
function garOwn(G,o){G.own.push(o);return o}
// a plane whose uvs are scaled to metres / tile size, so one tiling texture keeps the same size on every wall
function garPlane(G,w,h,tw,th){const g=new THREE.PlaneGeometry(w,h);if(tw){const uv=g.attributes.uv;for(let i=0;i<uv.count;i++)uv.setXY(i,uv.getX(i)*w/tw,uv.getY(i)*h/th)}return garOwn(G,g)}
function garMesh(G,parent,geo,mat,x,y,z,ry,rx){const m=new THREE.Mesh(geo,mat);m.position.set(x,y,z);if(ry)m.rotation.y=ry;if(rx)m.rotation.x=rx;parent.add(m);return m}

// the room, lights, props, banners and crew (the first build step); the five cars follow one per step (garBuildStep)
function garBuild(){
  const lv=gfx().lv,n=TEAMS.length,G={lv,own:[],scene:new THREE.Scene(),ready:false,cars:[],lane:[],vis:null,T:opts.team,
    W:new Float32Array(n),W0:new Float32Array(n),bt:-1,bTo:0,intro:null,introDone:false,rowK:[1,1,1],doorK:1,
    orbit:GAR_A0,orbV:0,dolly:0,snap:true,clock:0,lastT:0,pause:false,parked:true,moving:false,blending:false,frostT:-1e9,
    nod:{p:0,w:0},dim:sprMake(1),cP:sprMake(3),cL:sprMake(3),cF:sprMake(3),wheelAcc:0};
  G.W[G.T]=1;sprSnap(G.dim,0,1);G.fontsOk=!document.fonts||document.fonts.check('italic 800 84px "Saira Condensed"');
  const S=G.scene;S.background=new THREE.Color(0x06080b);S.fog=new THREE.Fog(0x06080b,22,46);
  const room=new THREE.Group();S.add(room);G.room=room;
  // materials
  const M=G.mat={
    floor:garOwn(G,new THREE.MeshLambertMaterial({map:garOwn(G,garFloorTex())})),
    wall:garOwn(G,new THREE.MeshLambertMaterial({map:garOwn(G,garPanelTex())})),
    dark:garOwn(G,new THREE.MeshLambertMaterial({color:0x1a1d22})),
    ceil:garOwn(G,new THREE.MeshLambertMaterial({color:0x2a2f36})),
    accent:garOwn(G,new THREE.MeshLambertMaterial({color:0xffffff})),
    team:garOwn(G,new THREE.MeshLambertMaterial({color:0xffffff})),
    clad:garOwn(G,new THREE.MeshLambertMaterial({map:garOwn(G,garCladTex()),color:garCol('#8c939b')})),
    apron:garOwn(G,new THREE.MeshLambertMaterial({color:garCol('#3b4047')})),
    line:garOwn(G,new THREE.MeshLambertMaterial({color:garCol('#dfe3e8')})),
    pass:garOwn(G,new THREE.MeshLambertMaterial({color:0x101216})),
    door:garOwn(G,new THREE.MeshLambertMaterial({map:G.doorTex=garOwn(G,garDoorTex()),color:garCol('#aab1b9'),side:THREE.DoubleSide})),
    shade:garOwn(G,new THREE.MeshBasicMaterial({color:0x000000,transparent:true,opacity:0.4,depthWrite:false})),
    black:garOwn(G,new THREE.MeshBasicMaterial({color:0x000000})),
  };
  M.banner=garBannerMat(G);
  // team colours in linear space, mixed by the team weights
  G.pal={wall:TEAMS.map(t=>garCol(t.base).lerp(new THREE.Color(1,1,1),0.08)),acc:TEAMS.map(t=>garCol(t.acc)),team:TEAMS.map(t=>garCol(t.base))};
  // the tyre bands of all five cars (the compound picked on the track screen)
  G.band=garOwn(G,new THREE.MeshBasicMaterial({color:new THREE.Color(TYRES[settings.setup.tyre]?TYRES[settings.setup.tyre].col:'#f2c230'),side:THREE.DoubleSide}));G.tyre=settings.setup.tyre;
  const HW=GAR_W/2,HD=GAR_D/2,PW=GAR_PASS_W/2,DW=GAR_DOOR_W/2;
  // floor, ceiling
  garMesh(G,room,garPlane(G,GAR_W,GAR_D),M.floor,0,0,0,0,-Math.PI/2);
  garMesh(G,room,garPlane(G,GAR_W,GAR_D),M.ceil,0,GAR_H,0,0,Math.PI/2);
  // walls (inner faces), tiled 4 m × 2.7 m panels in the team colour
  const wall=(w,h,x,y,z,ry)=>garMesh(G,room,garPlane(G,w,h,4,2.7),M.wall,x,y,z,ry);
  const sideL=(HW-PW);
  wall(sideL,GAR_H,-HW+sideL/2,GAR_H/2,-HD,0);wall(sideL,GAR_H,HW-sideL/2,GAR_H/2,-HD,0);wall(GAR_PASS_W,GAR_H-GAR_PASS_H,0,(GAR_H+GAR_PASS_H)/2,-HD,0);
  wall(GAR_D,GAR_H,-HW,GAR_H/2,0,Math.PI/2);wall(GAR_D,GAR_H,HW,GAR_H/2,0,-Math.PI/2);
  const fl=HW-DW;wall(fl,GAR_H,-HW+fl/2,GAR_H/2,HD,Math.PI);wall(fl,GAR_H,HW-fl/2,GAR_H/2,HD,Math.PI);wall(GAR_DOOR_W,GAR_H-GAR_DOOR_H,0,(GAR_H+GAR_DOOR_H)/2,HD,Math.PI);
  // skirting and accent stripe along the walls (broken at the door and the passage)
  const strip=(mat,y,hh,off)=>{const p=(w,x,z,ry)=>garMesh(G,room,garPlane(G,w,hh),mat,x,y,z,ry);
    p(sideL,-HW+sideL/2,-HD+off,0);p(sideL,HW-sideL/2,-HD+off,0);p(GAR_D,-HW+off,0,Math.PI/2);p(GAR_D,HW-off,0,-Math.PI/2);p(fl,-HW+fl/2,HD-off,Math.PI);p(fl,HW-fl/2,HD-off,Math.PI)};
  strip(M.dark,0.18,0.36,0.01);strip(M.accent,1.32,0.09,0.012);
  // banners: one above the passage, one on each side wall, one hanging above the car, one outside over the door
  // every banner inside the room is also kept as four screen-projectable corners (G.banQ, for the menu's frosted backing;
  // the tyre racks add their eight box corners there as well)
  G.banQ=[];
  {const bg=garOwn(G,new THREE.PlaneGeometry(1,1));const ban=(w,h,x,y,z,ry,out)=>{const m=garMesh(G,room,bg,M.banner,x,y,z,ry);m.scale.set(w,h,1);
     if(!out){const c=Math.cos(ry||0),s=Math.sin(ry||0);G.banQ.push([[-1,-1],[1,-1],[1,1],[-1,1]].map(([u,v])=>new THREE.Vector3(x+u*w/2*c,y+v*h/2,z-u*w/2*s)))}return m};
   ban(9.6,1.6,0,4.55,-HD+0.03,0);ban(7.2,1.2,-HW+0.03,2.45,-0.6,Math.PI/2);ban(7.2,1.2,HW-0.03,2.45,-0.6,-Math.PI/2);
   // a four-sided team banner hanging above the car: in view from every orbit angle (on wide screens it sits in the free
   // strip between the menu columns)
   {const y=4.0,hw=2.2;[[0,hw,0],[0,-hw,Math.PI],[hw,0,Math.PI/2],[-hw,0,-Math.PI/2]].forEach(([x,z,ry])=>ban(4.4,0.74,x,y,z,ry));
    const cap=garMesh(G,room,garPlane(G,4.4,4.4),M.dark,0,y-0.36,0,0,Math.PI/2);cap.scale.set(0.995,0.995,1); // underside, seen from the floor
    [-1.6,1.6].forEach(x=>{const w=garMesh(G,room,garOwn(G,new THREE.BoxGeometry(0.03,1,0.03)),M.dark,x,0,0);w.scale.y=GAR_H-y-0.37;w.position.y=(GAR_H+y+0.37)/2})}

   // outside: grey cladding around the door, the team sign above it, the pit lane apron
   const out=HD+0.02,cw=30,ch=6.8;
   garMesh(G,room,garPlane(G,cw-DW,ch,2,2),M.clad,-(DW+(cw-DW)/2),ch/2,out,0);garMesh(G,room,garPlane(G,cw-DW,ch,2,2),M.clad,DW+(cw-DW)/2,ch/2,out,0);
   garMesh(G,room,garPlane(G,GAR_DOOR_W,ch-GAR_DOOR_H,2,2),M.clad,0,(ch+GAR_DOOR_H)/2,out,0);
   ban(7.2,1.2,0,5.7,out+0.02,0,true)}
  garMesh(G,room,garPlane(G,60,34),M.apron,0,-0.005,HD+17,0,-Math.PI/2);
  garMesh(G,room,garPlane(G,60,0.16),M.line,0,0.002,HD+4.2,0,-Math.PI/2);garMesh(G,room,garPlane(G,60,0.16),M.line,0,0.002,HD+9,0,-Math.PI/2);
  // the passage behind the back wall: dark walls, then four see-through black veils and an opaque black plane, so a car
  // backing out fades into the dark (and one driving in comes out of it) instead of popping in or out of view
  {const L=2.6,z0=-HD-L/2;garMesh(G,room,garPlane(G,GAR_PASS_W,L),M.pass,0,0.001,z0,0,-Math.PI/2);garMesh(G,room,garPlane(G,GAR_PASS_W,L),M.pass,0,GAR_PASS_H,z0,0,Math.PI/2);
   garMesh(G,room,garPlane(G,L,GAR_PASS_H),M.pass,-PW,GAR_PASS_H/2,z0,Math.PI/2);garMesh(G,room,garPlane(G,L,GAR_PASS_H),M.pass,PW,GAR_PASS_H/2,z0,-Math.PI/2);
   const veil=garOwn(G,new THREE.PlaneGeometry(GAR_PASS_W+0.02,GAR_PASS_H+0.02));
   [-13.3,-13.7,-14.1,-14.5].forEach((z,k)=>{const m=garMesh(G,room,veil,M.shade,0,GAR_PASS_H/2,z,0);m.renderOrder=1+k;m.userData.keep=true});
   garMesh(G,room,veil,M.black,0,GAR_PASS_H/2,-14.9,0)}
  // roller door (scaled as it rolls up)
  G.door=garMesh(G,room,garOwn(G,new THREE.PlaneGeometry(GAR_DOOR_W,GAR_DOOR_H)),M.door,0,GAR_DOOR_H/2,HD-0.05,0);
  // lights: always the same set of lights for the whole visit (only intensities change, so no shader is rebuilt)
  G.hemi=new THREE.HemisphereLight(0xdfe6ef,0x24272c,0.5);S.add(G.hemi);
  G.key=new THREE.DirectionalLight(0xfff3e2,0.6);G.key.position.set(3,9,17);S.add(G.key);S.add(G.key.target);
  G.points=[];G.lampMats=[];
  if(lv>=1){
    const rig=new THREE.Group();room.add(rig);G.rig=rig;
    const metal=garOwn(G,new THREE.MeshLambertMaterial({color:0x3a4049})),bx=garOwn(G,new THREE.BoxGeometry(1,1,1));
    [7,0,-7].forEach((z,k)=>{const lm=garOwn(G,new THREE.MeshBasicMaterial({color:0x1d2126}));G.lampMats.push(lm);
      [-0.32,0.32].forEach(dz=>{const b=garMesh(G,rig,bx,metal,0,5.32,z+dz);b.scale.set(14,0.08,0.08)});
      [-6.4,6.4].forEach(x=>{const b=garMesh(G,rig,bx,metal,x,5.47,z);b.scale.set(0.05,0.26,0.05)});
      [-5.1,-1.7,1.7,5.1].forEach(x=>{const h=garMesh(G,rig,bx,metal,x,5.25,z);h.scale.set(2.8,0.08,0.5);const p=garMesh(G,rig,bx,lm,x,5.2,z);p.scale.set(2.6,0.03,0.36)});
      const pl=new THREE.PointLight(0xfff1dc,0,19,1.5);pl.position.set(0,4.8,z);S.add(pl);G.points.push(pl)});
    G.own.push(...mergeChildren(rig));
    // tool carts and tyre racks under blankets, against the side walls
    const props=new THREE.Group();room.add(props);G.props=props;
    const body=garOwn(G,new THREE.MeshLambertMaterial({color:0x262a30})),top=garOwn(G,new THREE.MeshLambertMaterial({color:0x9aa1a8})),rub=garOwn(G,new THREE.MeshLambertMaterial({color:0x111214})),scr=garOwn(G,new THREE.MeshBasicMaterial({color:0x1d5a78}));
    const cyl=garOwn(G,new THREE.CylinderGeometry(1,1,1,20)),cylLo=garOwn(G,new THREE.CylinderGeometry(1,1,1,12));
    const box=(mat,x,y,z,sx,sy,sz)=>{const m=garMesh(G,props,bx,mat,x,y,z);m.scale.set(sx,sy,sz);return m};
    const cart=(x,z,s,screen)=>{ // s = which way the front faces (+1 toward +x)
      box(body,x,0.6,z,0.6,0.86,1.2);box(top,x,1.05,z,0.66,0.04,1.28);
      for(let k=0;k<4;k++){const y=0.3+k*0.19;box(M.team,x+s*0.305,y,z,0.012,0.16,1.12);box(M.accent,x+s*0.318,y+0.045,z,0.012,0.025,0.6)}
      [[-0.22,-0.5],[0.22,-0.5],[-0.22,0.5],[0.22,0.5]].forEach(([dx,dz])=>{const w=garMesh(G,props,cylLo,rub,x+dx,0.08,z+dz);w.scale.set(0.07,0.05,0.07);w.rotation.z=Math.PI/2});
      if(screen){box(body,x,1.35,z,0.05,0.6,0.05);box(body,x+s*0.02,1.78,z,0.05,0.44,0.72);box(scr,x+s*0.05,1.78,z,0.01,0.38,0.66)}};
    cart(-HW+0.45,-6.8,1,true);cart(-HW+0.45,-5.0,1,false);cart(HW-0.45,3.6,-1,false);cart(HW-0.45,5.4,-1,true);
    const rack=(x,z0)=>{ // 2 shelves × 4 tyres, axles across the room
      [z0-0.45,z0+2.79].forEach(z=>[-0.22,0.22].forEach(dx=>box(top,x+dx,0.85,z,0.05,1.7,0.05)));
      [0.06,0.84].forEach(y=>box(top,x,y,z0+1.17,0.5,0.04,3.3));
      [0.45,1.23].forEach(y=>{for(let k=0;k<4;k++){const z=z0+k*0.78;
        const b=garMesh(G,props,cyl,M.team,x,y,z);b.scale.set(0.37,0.38,0.37);b.rotation.z=Math.PI/2;
        const a=garMesh(G,props,cyl,M.accent,x,y,z);a.scale.set(0.375,0.06,0.375);a.rotation.z=Math.PI/2;
        const h=garMesh(G,props,cylLo,rub,x,y,z);h.scale.set(0.2,0.395,0.2);h.rotation.z=Math.PI/2}});
      // the tyre stacks are busy behind text too (bright blankets on bright walls): their box joins the frosted-backing test
      G.banQ.push([0.06,1.6].flatMap(y=>[z0-0.45,z0+2.79].flatMap(z=>[-0.25,0.25].map(dx=>new THREE.Vector3(x+dx,y,z)))))};
    rack(-HW+0.55,3.0);rack(HW-0.55,-8.2);
    G.own.push(...mergeChildren(props))}
  G.frostBox=new Float32Array(G.banQ.length*4);
  crewBuild(G); // the crew and what they hold (crew.js)
  G.own.push(...mergeChildren(room,o=>o===G.door));
  TEAMS.forEach((t,i)=>G.lane.push({i,z:GAR_HIDE,v:0,a:0,mode:'hidden',p0:0,v0:0,p1:0,v1:0,T:1,t:0}));
  garColours(G);
  return G}
// one more piece of the garage per call: a team car, then the shader compile and the first upload; true when complete
function garBuildStep(G){if(G.ready)return true;
  if(G.cars.length<TEAMS.length){garMakeCar(G,G.cars.length);return false}
  garWarm(G);G.ready=true;garSnapTeam(G,G.T);return true}

// ---- the five cars: built once; only one is visible at a time ----
function garMakeCar(G,i){const t=TEAMS[i],m=makeCar(t,t.nums[0]);
  m.group.traverse(o=>{if(o.isMesh&&o.material===bandMat)o.material=G.band});
  // everything but the wheels and the ground shadow goes into a sprung group that can pitch (the nod as it stops)
  const sp=new THREE.Group(),wheel=new Set(m.wheels.map(w=>w.parent));
  m.group.children.slice().forEach(o=>{if(!wheel.has(o)&&o.material!==shadowMat)sp.add(o)});
  m.group.add(sp);m.sprung=sp;m.team=i;m.band=G.band;m.tyre=G.tyre;m.base={x:0,y:0,z:0,h:0};
  m.group.visible=false;m.group.position.set(0,0,GAR_HIDE);G.room.add(m.group);G.cars.push(m)}
function garShow(G,c){c.mode=c.mode==='hidden'?'parked':c.mode;G.cars[c.i].group.visible=true;G.vis=c;menuCar=G.cars[c.i];G.nod.p=0;G.nod.w=0}
function garHide(G,c){c.mode='hidden';c.z=GAR_HIDE;c.v=0;c.a=0;const m=G.cars[c.i];m.group.visible=false;m.group.position.z=GAR_HIDE;if(G.vis===c)G.vis=null}
// instantly: car i parked, every other car hidden, colours of team i (static garage, entry)
function garSnapTeam(G,i){G.T=i;G.lane.forEach(c=>{if(c.i!==i)garHide(G,c)});const c=G.lane[i];c.mode='parked';c.z=0;c.v=0;c.a=0;garShow(G,c);
  const m=G.cars[i];if(m){m.group.position.z=0;m.sprung.rotation.x=0;m.sprung.position.set(0,0,0)}
  G.W.fill(0);G.W[i]=1;G.bt=-1;garColours(G);G.parked=true;G.moving=false;G.blending=false}
// a lane move is a cubic Hermite curve in time: from the car's own position and speed now to (p1, v1) in T seconds, so a
// car can be turned round mid-way without a jump in position or speed
function garSeg(c,mode,p1,v1,T){c.mode=mode;c.p0=c.z;c.v0=c.v;c.p1=p1;c.v1=v1;c.T=T;c.t=0}
function garSegAt(c){const T=c.T,s=Math.min(1,c.t/T),s2=s*s,s3=s2*s,m0=c.v0*T,m1=c.v1*T;
  c.z=(2*s3-3*s2+1)*c.p0+(s3-2*s2+s)*m0+(3*s2-2*s3)*c.p1+(s3-s2)*m1;
  c.v=((6*s2-6*s)*c.p0+(3*s2-4*s+1)*m0+(6*s-6*s2)*c.p1+(3*s2-2*s)*m1)/T;
  c.a=((12*s-6)*c.p0+(6*s-4)*m0+(6-12*s)*c.p1+(6*s-2)*m1)/(T*T);return s>=1}
// out: from rest it is 0.2 s³ + 0.8 s² (slow, then fast); a car still rolling in first stops, then reverses
function garOut(c){const d=Math.abs(GAR_HIDE-c.z),T=Math.max(0.3,GAR_TOUT*Math.sqrt(d/-GAR_HIDE))+0.15*clamp(c.v/30,0,1);garSeg(c,'out',GAR_HIDE,-2.2*d/T,T)}
// in: from the dark it is 1 − (1 − s)² (fast, then slowing to a stop); a car still reversing out first stops, then comes back
function garIn(c){const d=Math.abs(c.z),T=Math.max(0.35,GAR_TIN*Math.sqrt(d/-GAR_HIDE))+0.25*clamp(-c.v/30,0,1);garSeg(c,'in',0,0,T)}
// one fixed sub-step of the lane (≤ 1/240 s): retarget, move, and the suspension spring
function garLaneStep(G,h){let c=G.vis;
  if(c){if(c.i!==G.T&&c.mode!=='out')garOut(c);else if(c.i===G.T&&c.mode==='out')garIn(c)}
  else{c=G.lane[G.T];garHide(G,c);c.v=-2*GAR_HIDE/GAR_TIN;garSeg(c,'in',0,0,GAR_TIN);garShow(G,c)}
  const z0=c.z;
  if(c.mode==='in'||c.mode==='out'){c.t+=h;if(garSegAt(c)){if(c.mode==='in'){c.mode='parked';c.z=0;c.v=0;c.a=0}else{G.wheelAcc+=c.z-z0;garWheels(G,c);garHide(G,c);return}}}
  else c.a=0;
  G.wheelAcc+=c.z-z0;
  const N=G.nod;N.w+=h*(-GAR_NOD_W*GAR_NOD_W*N.p-2*GAR_NOD_Z*GAR_NOD_W*N.w-GAR_NOD_K*c.a);N.p+=h*N.w}
function garWheels(G,c){const d=G.wheelAcc;G.wheelAcc=0;if(d){const m=G.cars[c.i];for(let k=0;k<4;k++)m.wheels[k].rotation.x+=d/0.36}}
// the visible car's place and pitch in the scene (once per frame, after the sub-steps)
function garLanePose(G){const c=G.vis;if(!c)return;garWheels(G,c);const m=G.cars[c.i];m.group.position.z=c.z;
  const th=GAR_NOD_MAX*Math.tanh(G.nod.p/GAR_NOD_MAX);m.sprung.rotation.x=th;m.sprung.position.set(0,GAR_NOD_Y-GAR_NOD_Y*Math.cos(th),-GAR_NOD_Y*Math.sin(th))}

// ---- team colours: walls, stripe, drawers, blankets, banners and crew kit, mixed by the team weights W ----
function garMix(out,list,W){out.setRGB(0,0,0);for(let i=0;i<W.length;i++){const w=W[i];if(w){const c=list[i];out.r+=c.r*w;out.g+=c.g*w;out.b+=c.b*w}}return out}
function garColours(G){garMix(G.mat.wall.color,G.pal.wall,G.W);garMix(G.mat.accent.color,G.pal.acc,G.W);garMix(G.mat.team.color,G.pal.team,G.W);crewColours(G)}
// start a blend from the colours shown right now toward team i (eased, 0.4 s)
function garBlendTo(G,i){G.W0.set(G.W);G.bt=0;G.bTo=i}
function garBlendTick(G,dt){if(G.bt<0)return false;G.bt+=dt;const k=ezIO3(clamp((G.bt-GAR_BLEND_DELAY)/GAR_BLEND,0,1));
  for(let i=0;i<G.W.length;i++)G.W[i]=G.W0[i]+((i===G.bTo?1:0)-G.W0[i])*k;garColours(G);if(k>=1)G.bt=-1;return true}

// ---- precompile and upload (behind the loading veil, before the garage is ever seen) ----
// every material is compiled for the garage's lights (hidden cars too), every texture uploaded, and one frame drawn into
// a single pixel with all five cars in place, so their buffers are on the GPU; the next frame paints over that pixel
function garWarm(G){try{renderer.compile(G.scene,camera);
    const seen=new Set();G.scene.traverse(o=>{const ms=o.material?(Array.isArray(o.material)?o.material:[o.material]):[];ms.forEach(m=>['map','emissiveMap'].forEach(k=>{const t=m[k];if(t&&!seen.has(t)){seen.add(t);renderer.initTexture(t)}}))});
    G.banTex.forEach(t=>{if(!seen.has(t))renderer.initTexture(t)});
    G.cars.forEach(m=>{m.group.visible=true;m.group.position.z=0});warmRender(G.scene,garWarmCam)}catch(e){}
  G.cars.forEach((m,i)=>{const c=G.lane[i];m.group.visible=G.vis===c;m.group.position.z=c.z})}
const garWarmCam=new THREE.PerspectiveCamera(100,1.4,0.2,80);garWarmCam.position.set(0,9,15);garWarmCam.lookAt(0,0,0);garWarmCam.updateMatrixWorld();
// draw a scene into one pixel of the canvas (uploads what the draw needs; the next frame paints over it)
function warmRender(sc,cam){const vp=new THREE.Vector4(),sz=new THREE.Vector4(),st=renderer.getScissorTest();renderer.getViewport(vp);renderer.getScissor(sz);
  renderer.setScissorTest(true);renderer.setScissor(0,0,1,1);renderer.setViewport(0,0,1,1);try{renderer.render(sc,cam)}catch(e){}
  renderer.setScissorTest(st);renderer.setScissor(sz);renderer.setViewport(vp)}

// ---- public: enter, leave, switch, skip, tick ----
// o.intro: play the intro; o.dolly: start pulled back (0..1, flow.js eases it in). The garage must be complete (flow.js
// builds it one piece per frame); a caller that cannot wait builds the rest at once here.
function garageEnter(o){o=o||{};if(GRG&&GRG.lv!==gfx().lv)garageLeave();
  if(!GRG)GRG=garBuild();const G=GRG;while(!garBuildStep(G));
  if(G.T!==opts.team||G.bt>=0||G.vis!==G.lane[opts.team]||G.vis.mode!=='parked')garSnapTeam(G,opts.team);
  menuYaw=0;menuDragT=-1e9;G.dolly=o.dolly||0;G.snap=true;G.lastT=performance.now();garFrostReset();
  if(o.intro&&garMotion()){G.orbit=GAR_A0;garIntroStart(G)}else{garIntroEnd(G);crewSnap(G)}
  G.orbV=garMotion()&&!G.intro?GAR_SPIN:0;garApply(G)}
function garageLeave(){const G=GRG;GRG=null;if(!G){menuCar=null;return}
  G.cars.forEach(m=>disposeCar(m));menuCar=null;
  [G.key,...G.points].forEach(l=>{if(l.shadow&&l.shadow.map){l.shadow.map.dispose();l.shadow.map=null}});
  G.own.forEach(o=>o.dispose());G.own.length=0;G.scene.clear&&G.scene.clear();
  document.body.classList.remove('garIntro');garFrostReset();if(camera.view&&camera.view.enabled)camera.clearViewOffset()}
// a team click: retarget the car lane and the colour blend (motion), or a quick cross-fade (static garage)
function garageTeam(i){const G=GRG;if(!G||!G.ready||G.T===i&&G.bt<0)return;
  if(!garMotion()){flowCrossfade(()=>{if(GRG)garSnapTeam(GRG,i)});return}
  G.T=i;garBlendTo(G,i)}
function garIntroStart(G){G.intro={t:0,rate:1,sk:null,ui:0};G.introDone=false;G.doorK=0;G.rowK[0]=G.rowK[1]=G.rowK[2]=0;menuYaw=0;crewIntro(G);
  // the menu waits off screen for the second half of the camera push (on the phone's name step it stays until that step is left)
  if(!garAway()){G.intro.ui=1;flowIntroUI(G,0)}}
function garIntroEnd(G){const I=G.intro;G.intro=null;G.introDone=true;G.doorK=1;G.rowK[0]=G.rowK[1]=G.rowK[2]=1;
  document.body.classList.remove('garIntro');if(I&&I.ui<3)flowIntroUI(G,3)}
// a tap during the intro: the rest of the timeline runs faster, eased in and out, and ends at the orbit's own speed
// (t = t0 + left · f(u), f a cubic with f'(0) = f'(1) = 0.55 / left, so the clock keeps its speed at both ends)
function garageSkip(){const G=GRG;if(!G||!G.intro)return;const I=G.intro,left=GAR_I.end-I.t;if(I.sk||left<GAR_I.skip/2.9)return;I.sk={t0:I.t,left,u:0,m:GAR_I.skip/left}}
function garAway(){return document.body.classList.contains('mflow')&&mstep!==1}
// the tyre compound picked on the track screen also shows on the garage cars
function garageTyre(){const G=GRG;if(G&&TYRES[settings.setup.tyre]){G.band.color.set(TYRES[settings.setup.tyre].col);G.tyre=settings.setup.tyre}}

// lights: rows on, dimmed while a car moves or the colours blend
function garApply(G){const lit=(G.rowK[0]+G.rowK[1]+G.rowK[2])/3,d=G.dim.x[0];
  if(G.lv>=1){G.hemi.intensity=(0.16+0.36*lit)*d;G.key.intensity=0.42+0.3*lit*d;for(let k=0;k<G.points.length;k++)G.points[k].intensity=0.85*G.rowK[k]*d;
    for(let k=0;k<G.lampMats.length;k++){const v=G.rowK[k]*(0.35+0.65*d);G.lampMats[k].color.setRGB(0.11+0.89*v,0.12+0.86*v,0.14+0.79*v)}}
  else{G.hemi.intensity=(0.2+0.55*lit)*d;G.key.intensity=0.45+0.45*lit*d}
  const k=G.doorK,h=GAR_DOOR_H*(1-k);G.door.visible=k<0.999;if(G.door.visible){G.door.scale.y=Math.max(0.002,1-k);G.door.position.y=GAR_DOOR_H-h/2;G.doorTex.repeat.set(GAR_DOOR_W/2,h/0.25)}}

// the garage keeps its own clock (frame time, at most 0.25 s a frame), so every move takes the same time at any frame rate
function garageTick(){const G=GRG;if(!G||!G.ready)return;const now=performance.now(),dt=G.lastT?Math.min(0.25,Math.max(0,(now-G.lastT)/1000)):1/60;G.lastT=now;
  if(G.lv!==gfx().lv){flowGarageRebuild();return}
  const motion=garMotion(),away=garAway(),held=away||garModal(),run=!G.pause;
  if(G.tyre!==settings.setup.tyre)garageTyre();
  if(!motion){ // static garage: no intro, no orbit, no moving car
    if(G.intro){garIntroEnd(G);crewSnap(G)}
    if(G.vis!==G.lane[G.T]||G.vis.mode!=='parked'||G.bt>=0)garSnapTeam(G,G.T)}
  if(run)G.clock+=dt;
  // intro
  if(G.intro&&run&&!held){const I=G.intro;
    if(I.ui===0){I.ui=1;flowIntroUI(G,0)}
    if(I.sk){const S=I.sk;S.u=Math.min(1,S.u+dt/GAR_I.skip);const u=S.u,f=(u*u*u-2*u*u+u)*S.m+(3*u*u-2*u*u*u)+(u*u*u-u*u)*S.m;I.t=S.t0+S.left*f}else I.t+=dt;
    const t=I.t;G.doorK=ezIO3((t-GAR_I.door0)/GAR_I.door);for(let k=0;k<3;k++)G.rowK[k]=ezIO3((t-GAR_I.rows[k])/GAR_I.row);
    if(I.ui===1&&t>=GAR_I.hint){I.ui=2;flowIntroUI(G,1,t-GAR_I.hint)}
    if(I.ui===2&&t>=GAR_I.ui){I.ui=3;flowIntroUI(G,2,t-GAR_I.ui)}
    if(t>=GAR_I.end){garIntroEnd(G);G.orbV=GAR_SPIN}}
  // car lane (fixed sub-steps of at most 1/240 s, so the suspension spring behaves the same at any frame rate)
  if(motion&&run){const n=Math.max(1,Math.ceil(dt*240)),h=dt/n;for(let k=0;k<n;k++)garLaneStep(G,h);garLanePose(G)}
  G.blending=run&&garBlendTick(G,dt);
  G.moving=!!G.vis&&G.vis.mode!=='parked'||!G.vis;G.parked=!G.moving&&G.vis===G.lane[G.T];
  // lights dip while a car moves or the colours blend (a critically damped spring, so they ease down and back)
  sprStep(G.dim,0,G.moving||G.blending?0.72:1,7,run?dt:0);
  // orbit: slow and automatic; it eases to a stop while the car is dragged and eases back in 2.5 s after the drag
  const want=motion&&!G.intro&&now-menuDragT>2500?GAR_SPIN:0;if(run){G.orbV+=(want-G.orbV)*(1-Math.exp(-dt/0.45));if(!G.intro)G.orbit+=dt*G.orbV}
  crewTick(G,run?dt:0,motion);garApply(G);garCamera(G,run?dt:0);garFrost(G,now)}

// ---- camera ----
// free strip between the two menu columns on wide screens (iPad landscape, desktop); measured from layout boxes
// (offsetLeft / offsetWidth ignore the slide transforms), and only after the layout may have changed
const garGapC={dirty:true,v:null,l:0,r:0,a:null,b:null};
function garLeft(el){let x=0;for(let e=el;e;e=e.offsetParent)x+=e.offsetLeft;return x}
function garGap(){const C=garGapC;if(!C.dirty||flowAnimating())return C.v;C.dirty=false;C.v=null;
  if(!document.body.classList.contains('compact')&&!$('menu').hidden){const a=C.a||(C.a=document.querySelector('#menu .menuMain')),b=C.b||(C.b=document.querySelector('#menu .side'));
    if(a&&b){const l=garLeft(a)+a.offsetWidth,r=garLeft(b);if(r-l>140){C.l=l;C.r=r;C.v=C}}}
  return C.v}
// orbit framing: wide = iPad / desktop (the car and its crew fit the strip between the menu columns), step = phone team step
const GAR_CAM={wide:{r:10.2,cy:3.2,ly:0.42,lz:0.5,span:6.2},step:{r:9.6,cy:2.5,ly:0.7,lz:0,offY:0.06}};
const _gF={r:8,fov:40,offX:0,offY:0,cy:1.75,ly:0.85,lz:0};
function garFrame(G){const W=innerWidth,H=Math.max(1,innerHeight),asp=W/H,port=W<H,gap=port?null:garGap(),D2R=Math.PI/180,F=_gF;
  F.r=8;F.fov=40;F.offX=0;F.offY=0;F.cy=1.75;F.ly=0.85;F.lz=0;
  if(port){F.r=8.6;F.cy=1.95;F.ly=0.5;F.fov=Math.min(75,2*Math.atan(Math.tan(20*D2R)*1.9/asp)/D2R)}
  else if(gap){const C=GAR_CAM.wide;F.r=C.r;F.cy=C.cy;F.ly=C.ly;F.lz=C.lz;const want=(gap.r-gap.l)*0.9;F.fov=clamp(2*Math.atan(C.span*W/want/(2*C.r*asp))/D2R,40,74);F.offX=W/2-(gap.l+gap.r)/2}
  else if(document.body.classList.contains('mflow')&&mstep===1){const C=GAR_CAM.step;F.r=C.r;F.cy=C.cy;F.ly=C.ly;F.lz=C.lz;F.offY=H*C.offY}
  F.r*=1+0.3*G.dolly;F.cy+=0.6*G.dolly;return F}
const _gP=new THREE.Vector3(),_gL=new THREE.Vector3(),_gT=new THREE.Vector3(),_gB=[0,1,2,3].map(()=>new THREE.Vector3());
const garOrbitAt=(F,a,out)=>out.set(Math.cos(a)*F.r,F.cy+Math.sin(a*0.7)*0.15,F.lz+Math.sin(a)*F.r);
function garCamera(G,dt){const F=garFrame(G),a=G.orbit+menuYaw,P=garOrbitAt(F,a,_gP),L=_gL.set(0,F.ly,F.lz);
  if(G.intro){const t=G.intro.t,B=_gB;
    // from the door along a cubic Bézier: straight in first, then curving onto the orbit circle along its tangent; the
    // time warp leaves at rest (f'(0) = 0) and arrives at exactly the orbit's speed (f'(1) = m), so nothing jolts
    B[0].set(0,2.2,GAR_D/2+12);B[1].copy(B[0]);B[1].z-=6;garOrbitAt(F,GAR_A0,B[3]);
    _gT.set(-Math.sin(GAR_A0)*F.r,0.105*Math.cos(0.7*GAR_A0),Math.cos(GAR_A0)*F.r).multiplyScalar(Math.sign(GAR_SPIN));
    const vEnd=_gT.length()*Math.abs(GAR_SPIN);_gT.normalize();B[2].copy(B[3]).addScaledVector(_gT,-4);
    const s=clamp((t-GAR_I.cam0)/GAR_I.cam,0,1),m=vEnd*GAR_I.cam/12,u=s*s*(3-2*s)+m*(s*s*s-s*s),w=1-u;
    P.set(0,0,0).addScaledVector(B[0],w*w*w).addScaledVector(B[1],3*w*w*u).addScaledVector(B[2],3*w*u*u).addScaledVector(B[3],u*u*u);
    const kl=ezIO3((t-GAR_I.look0)/GAR_I.look);L.set(0,2.4+(F.ly-2.4)*kl,GAR_D/2+(F.lz-GAR_D/2)*kl)}
  // position and look target follow separate critically damped springs (look a little softer), as do the lens and the
  // framing offsets: a framing change (rotation, layout, phone step) glides instead of jumping
  if(G.snap){G.snap=false;sprSnap(G.cP,0,P.x);sprSnap(G.cP,1,P.y);sprSnap(G.cP,2,P.z);sprSnap(G.cL,0,L.x);sprSnap(G.cL,1,L.y);sprSnap(G.cL,2,L.z);sprSnap(G.cF,0,F.fov);sprSnap(G.cF,1,F.offX);sprSnap(G.cF,2,F.offY)}
  else{sprStep(G.cP,0,P.x,9,dt);sprStep(G.cP,1,P.y,9,dt);sprStep(G.cP,2,P.z,9,dt);sprStep(G.cL,0,L.x,7,dt);sprStep(G.cL,1,L.y,7,dt);sprStep(G.cL,2,L.z,7,dt);
    sprStep(G.cF,0,F.fov,7,dt);sprStep(G.cF,1,F.offX,7,dt);sprStep(G.cF,2,F.offY,7,dt)}
  const W=innerWidth,H=Math.max(1,innerHeight),ox=G.cF.x[1],oy=G.cF.x[2];
  if(Math.abs(ox)>0.5||Math.abs(oy)>0.5)camera.setViewOffset(W,H,ox,oy,W,H);else if(camera.view&&camera.view.enabled)camera.clearViewOffset();
  camera.position.set(G.cP.x[0],G.cP.x[1],G.cP.x[2]);camera.up.set(0,1,0);camera.near=0.2;camera.lookAt(G.cL.x[0],G.cL.x[1],G.cL.x[2]);camera.fov=G.cF.x[0];camera.updateProjectionMatrix();
  if(menuCar)setAero(menuCar,(Math.sin(a*1.3)+1)/2)}

// a faint frosted backing (16 % tint and a light blur, see style.css) only behind the menu panels that a team banner or a
// tyre rack shows through right now, so their text stays readable over the big lettering and the bright blankets; every
// other panel stays clear. Panel boxes are measured only after the layout may have changed (resize, scroll, a step or a
// panel's size), never while the menu moves; the test itself runs on stored numbers.
const GAR_FROST='#menu .card,#menu .driverRow,#menu .team,#mTeam,#carCtl,#menu .lede,#menu .eyebrow,#menu .tools .mini-btn,#menu .ctaSum,#menu .disclaim';
const garFrostC={els:null,rect:null,on:null,dirty:true},_gfv=new THREE.Vector3();
function garFrostReset(){garFrostC.dirty=true;garGapC.dirty=true}
function garFrost(G,now){if(now-G.frostT<120||flowAnimating())return;G.frostT=now;const C=garFrostC;
  if(!C.els){C.els=Array.from(document.querySelectorAll(GAR_FROST));C.rect=new Float32Array(C.els.length*4);C.on=new Uint8Array(C.els.length)}
  if(C.dirty){C.dirty=false;for(let i=0;i<C.els.length;i++){const r=C.els[i].getBoundingClientRect(),o=i*4;C.rect[o]=r.left;C.rect[o+1]=r.top;C.rect[o+2]=r.right;C.rect[o+3]=r.bottom;
    if(r.width<=0){C.rect[o]=C.rect[o+2]=-1}}}
  const W=innerWidth,H=innerHeight,B=G.frostBox;let nb=0;camera.updateMatrixWorld();
  for(let q=0;q<G.banQ.length;q++){const Q=G.banQ[q];let x0=1e9,y0=1e9,x1=-1e9,y1=-1e9,behind=false;
    for(let k=0;k<Q.length;k++){_gfv.copy(Q[k]).applyMatrix4(camera.matrixWorldInverse);if(_gfv.z>-0.2){behind=true;break}_gfv.applyMatrix4(camera.projectionMatrix);
      const x=(_gfv.x+1)/2*W,y=(1-_gfv.y)/2*H;if(x<x0)x0=x;if(x>x1)x1=x;if(y<y0)y0=y;if(y>y1)y1=y}
    if(!behind&&x1>0&&x0<W&&y1>0&&y0<H){B[nb*4]=x0-2;B[nb*4+1]=y0-2;B[nb*4+2]=x1+2;B[nb*4+3]=y1+2;nb++}}
  for(let i=0;i<C.els.length;i++){const o=i*4;let on=0;if(C.rect[o+2]>C.rect[o])for(let b=0;b<nb;b++){const p=b*4;if(C.rect[o]<B[p+2]&&C.rect[o+2]>B[p]&&C.rect[o+1]<B[p+3]&&C.rect[o+3]>B[p+1]){on=1;break}}
    if(C.on[i]!==on){C.on[i]=on;C.els[i].classList.toggle('frost',!!on)}}}
function garageDraw(){if(!GRG||!GRG.ready){draw();return}renderer.render(GRG.scene,camera);PERF.calls=renderer.info.render.calls;PERF.tris=renderer.info.render.triangles}
// the layout of the menu panels changes on resize, scroll, a phone step or a panel growing: measure again next time
addEventListener('resize',garFrostReset);$('menu').addEventListener('scroll',garFrostReset,{passive:true});
if(window.ResizeObserver){const ro=new ResizeObserver(garFrostReset);['#menu .menuMain','#menu .side','#menu .teams'].forEach(s=>{const e=document.querySelector(s);if(e)ro.observe(e)})}

// tap anywhere (or any key) during the first part of the intro speeds the rest of it up; the tap does nothing else
const garCanSkip=()=>GRG&&GRG.intro&&GRG.intro.ui>=1&&GRG.intro.ui<3&&!garModal()&&!garAway();
addEventListener('pointerdown',e=>{if(garCanSkip()){garageSkip();e.stopPropagation()}},true);
addEventListener('keydown',e=>{if(garCanSkip()){garageSkip();e.preventDefault();e.stopPropagation()}},true);
// the banners are drawn before the race fonts may have arrived: once they are in, the five canvases are drawn again (once)
if(document.fonts&&document.fonts.ready)document.fonts.ready.then(()=>{const G=GRG;if(!G||G.fontsOk)return;G.fontsOk=true;
  G.banTex.forEach((tx,i)=>{const cv=G.banCv[i];garBannerDraw(cv.getContext('2d'),cv.width,cv.height,TEAMS[i]);tx.needsUpdate=true})});
