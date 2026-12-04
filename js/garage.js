'use strict';
/* Grid 2026 — 選車隊畫面的車庫展示 */
/* ================= GARAGE SHOWCASE ================= */
// The team screen's car stands in its own small scene, a pit garage, instead of on the track. The garage is built when
// the team screen opens and everything it made (geometries, materials, textures) is disposed when the screen closes,
// so nothing of it is left in the race. Room: 22 m wide (x ±11), 26 m deep (z ±13), 5.6 m high; the car is parked at
// the origin with its nose (+z) toward the roller door. Behind the back wall a dark passage takes the old car out and
// brings the new one in when the team changes.
// Quality: low keeps walls, floor, banners, door and car with two simple lights; mid / high add the ceiling light rig
// (three rows with their own lights), tool carts and tyre racks under blankets.
// Motion: an intro on every entry (door up, lights on row by row, camera pushes in, slow orbit; tap to skip) and a
// ~1 s change of car per team switch. Both are skipped (static garage) when the setting 選車展示動畫 is off or the
// system asks for reduced motion.
let GRG=null;
const GAR_W=22,GAR_D=26,GAR_H=5.6,GAR_DOOR_W=14,GAR_DOOR_H=4.6,GAR_PASS_W=4.6,GAR_PASS_H=3.4;
const GAR_A0=0.96;          // orbit angle where the intro ends: front-right three-quarter view
const GAR_SPIN=0.25;        // orbit speed, rad/s
const GAR_INTRO=3.6,GAR_UI_IN=3.0,GAR_SW=1.0,GAR_SW_SWAP=0.42,GAR_OUT_Z=-13;
const garRM=window.matchMedia?matchMedia('(prefers-reduced-motion: reduce)'):null;
const garMotion=()=>settings.assist.showcase!==false&&!(garRM&&garRM.matches);
const garModal=()=>!$('tutAsk').hidden||!$('settings').hidden||!$('fsHelp').hidden;
const garSmooth=x=>{x=clamp(x,0,1);return x*x*x*(x*(x*6-15)+10)};
const garCol=hex=>new THREE.Color(hex).convertSRGBToLinear();

// ---- textures (greyscale ones are tinted by the material colour, so a team change never redraws them) ----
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
// the team banner: name, code and car number in the team's own colours (redrawn on the same canvas per team)
function garBannerDraw(c,w,h,t){const base=t.base,acc=t.acc;c.clearRect(0,0,w,h);
  const g=c.createLinearGradient(0,0,w,0);g.addColorStop(0,base);g.addColorStop(0.5,base);g.addColorStop(1,base);c.fillStyle=g;c.fillRect(0,0,w,h);
  c.fillStyle='rgba(0,0,0,.18)';c.fillRect(0,h*0.5,w,h*0.5);
  c.fillStyle=acc;c.fillRect(0,0,w,9);c.fillRect(0,h-9,w,9);
  // code block, slanted
  c.beginPath();c.moveTo(34,24);c.lineTo(250,24);c.lineTo(226,h-24);c.lineTo(10,h-24);c.closePath();c.fill();
  c.fillStyle=base;c.textAlign='center';c.textBaseline='middle';c.font='italic 800 84px "Saira Condensed","Arial Narrow",Arial,sans-serif';c.fillText(t.code,130,h/2+4);
  c.fillStyle=acc;c.textAlign='left';c.font='italic 800 92px "Saira Condensed","Arial Narrow",Arial,sans-serif';
  const name=t.name.toUpperCase(),mx=w-290-200;let fs=92;while(fs>40){c.font=`italic 800 ${fs}px "Saira Condensed","Arial Narrow",Arial,sans-serif`;if(c.measureText(name).width<=mx)break;fs-=4}c.fillText(name,286,h/2+4);
  c.textAlign='right';c.font='italic 800 100px "Saira Condensed","Arial Narrow",Arial,sans-serif';c.fillText('#'+t.nums[0],w-34,h/2+6);
  c.globalAlpha=0.55;c.font='700 22px "Saira Condensed","Arial Narrow",Arial,sans-serif';c.fillText('2026 SEASON',w-160,h-34);c.globalAlpha=1}

// ---- geometry helpers: every geometry, material and texture the garage makes is listed in GRG.own ----
function garOwn(G,o){G.own.push(o);return o}
// a plane whose uvs are scaled to metres / tile size, so one tiling texture keeps the same size on every wall
function garPlane(G,w,h,tw,th){const g=new THREE.PlaneGeometry(w,h);if(tw){const uv=g.attributes.uv;for(let i=0;i<uv.count;i++)uv.setXY(i,uv.getX(i)*w/tw,uv.getY(i)*h/th)}return garOwn(G,g)}
function garMesh(G,parent,geo,mat,x,y,z,ry,rx){const m=new THREE.Mesh(geo,mat);m.position.set(x,y,z);if(ry)m.rotation.y=ry;if(rx)m.rotation.x=rx;parent.add(m);return m}

function garBuild(){
  const lv=gfx().lv,G={lv,own:[],scene:new THREE.Scene(),intro:null,sw:null,rowK:[1,1,1],dim:1,doorK:1,orbit:GAR_A0,orbK:1,lastStep:mstep,pause:false,carT:-1,carZ:0,cam:new THREE.Vector3(),look:new THREE.Vector3()};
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
  };
  {const cv=document.createElement('canvas');cv.width=1024;cv.height=170;const tx=new THREE.CanvasTexture(cv);tx.encoding=THREE.sRGBEncoding;tx.anisotropy=renderer.capabilities.getMaxAnisotropy();G.banCv=cv;G.banTex=garOwn(G,tx);
   M.banner=garOwn(G,new THREE.MeshLambertMaterial({map:tx,emissive:0xffffff,emissiveMap:tx,emissiveIntensity:0.18}))}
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
  // the passage behind the back wall (dark; fog finishes it)
  {const L=18,z0=-HD-L/2;garMesh(G,room,garPlane(G,GAR_PASS_W,L),M.pass,0,0.001,z0,0,-Math.PI/2);garMesh(G,room,garPlane(G,GAR_PASS_W,L),M.pass,0,GAR_PASS_H,z0,0,Math.PI/2);
   garMesh(G,room,garPlane(G,L,GAR_PASS_H),M.pass,-PW,GAR_PASS_H/2,z0,Math.PI/2);garMesh(G,room,garPlane(G,L,GAR_PASS_H),M.pass,PW,GAR_PASS_H/2,z0,-Math.PI/2);
   garMesh(G,room,garPlane(G,GAR_PASS_W,GAR_PASS_H),M.pass,0,GAR_PASS_H/2,-HD-L,0)}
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
  crewBuild(G); // the crew and what they hold (crew.js)
  G.own.push(...mergeChildren(room,o=>o===G.door));
  return G}

// team colours: walls, stripe, drawers, blankets and the banners
function garColour(G,i){const t=TEAMS[i];G.colT=i;
  G.mat.wall.color.copy(garCol(t.base)).lerp(new THREE.Color(1,1,1),0.08);G.mat.accent.color.copy(garCol(t.acc));G.mat.team.color.copy(garCol(t.base));
  garBannerDraw(G.banCv.getContext('2d'),G.banCv.width,G.banCv.height,t);G.banTex.needsUpdate=true;crewColour(G,t)}
// the car of team i, with tyre bands in the selected starting compound
function garCar(G,i,z){if(menuCar){disposeCar(menuCar);menuCar=null}
  const t=TEAMS[i];menuCar=makeCar(t,t.nums[0]);menuCar.base={x:0,y:0,z:0,h:0};
  const band=new THREE.MeshBasicMaterial({color:new THREE.Color(TYRES[settings.setup.tyre]?TYRES[settings.setup.tyre].col:'#f2c230'),side:THREE.DoubleSide});
  menuCar.group.traverse(o=>{if(o.isMesh&&o.material===bandMat)o.material=band});menuCar.own.push(band);menuCar.band=band;menuCar.tyre=settings.setup.tyre;
  menuCar.team=i;menuCar.group.position.set(0,0,z);G.room.add(menuCar.group);G.carT=i;G.carZ=z}
function garCarZ(G,z){const d=z-G.carZ;G.carZ=z;if(!menuCar)return;menuCar.group.position.z=z;if(d)menuCar.wheels.forEach(w=>w.rotation.x+=d/0.36)}

// ---- public: enter, leave, switch, skip, tick ----
function garageEnter(o){o=o||{};if(GRG&&GRG.lv!==gfx().lv)garageLeave();
  if(!GRG){GRG=garBuild();garColour(GRG,opts.team);garCar(GRG,opts.team,0)}
  else if(GRG.carT!==opts.team||GRG.sw){GRG.sw=null;garColour(GRG,opts.team);garCar(GRG,opts.team,0);GRG.dim=1}
  menuYaw=0;GRG.orbit=GAR_A0;GRG.lastStep=mstep;
  if(o.intro&&garMotion())garIntroStart();else garIntroEnd();
  garApply(GRG)}
// before the garage car goes: draw it once under the track's lights (into one pixel of the canvas), so the race's first
// frame does not stop to build the car shaders (the garage lights differ from the track's); the next frame paints over it
function garWarm(car){const cam=new THREE.PerspectiveCamera(40,1,0.5,60),vp=new THREE.Vector4(),sc=new THREE.Vector4(),sct=renderer.getScissorTest();
  renderer.getViewport(vp);renderer.getScissor(sc);
  try{car.group.parent&&car.group.parent.remove(car.group);car.group.position.set(0,-3000,0);cam.position.set(0,-2997,8);cam.lookAt(0,-3000,0);scene.add(car.group);
    renderer.setScissorTest(true);renderer.setScissor(0,0,1,1);renderer.setViewport(0,0,1,1);renderer.render(scene,cam)}catch(e){}
  renderer.setScissorTest(sct);renderer.setScissor(sc);renderer.setViewport(vp);scene.remove(car.group)}
function garageLeave(){const G=GRG;if(!G){if(menuCar){disposeCar(menuCar);menuCar=null}return}
  if(menuCar){garWarm(menuCar);disposeCar(menuCar);menuCar=null}
  [G.key,...G.points].forEach(l=>{if(l.shadow&&l.shadow.map){l.shadow.map.dispose();l.shadow.map=null}});
  G.own.forEach(o=>o.dispose());G.own.length=0;G.scene.clear&&G.scene.clear();GRG=null;
  document.body.classList.remove('garIntro');if(camera.view&&camera.view.enabled)camera.clearViewOffset()}
function garageTeam(i){const G=GRG;if(!G)return;if(G.intro)garIntroEnd();
  if(!garMotion()){G.sw=null;G.dim=1;if(G.carT!==i||G.colT!==i){garColour(G,i);garCar(G,i,0)}return}
  if(!G.sw){if(G.carT===i)return;G.sw={t:0,to:i,swapped:false};return}
  G.sw.to=i;
  // already driving in: swap the incoming car and the colours right away, keep its place on the way in
  if(G.sw.swapped&&G.carT!==i){const z=G.carZ;garColour(G,i);garCar(G,i,z)}}
function garIntroStart(){const G=GRG;if(!G)return;G.intro={t:0};if(G.crew)G.crew.dirty=true;G.doorK=0;G.rowK=[0,0,0];G.orbK=0;G.orbit=GAR_A0;menuYaw=0}
function garIntroEnd(){const G=GRG;if(!G)return;G.intro=null;if(G.crew)G.crew.dirty=true;G.doorK=1;G.rowK=[1,1,1];G.orbK=1;document.body.classList.remove('garIntro')}
function garageSkip(){if(GRG&&GRG.intro)garIntroEnd()}
// the tyre compound picked on the track screen also shows on the garage car
function garageTyre(){if(menuCar&&menuCar.band&&TYRES[settings.setup.tyre]){menuCar.band.color.set(TYRES[settings.setup.tyre].col);menuCar.tyre=settings.setup.tyre}}

// light rows: a short flicker as each one comes on
const garFlick=x=>x<0?0:x<0.07?1:x<0.13?0.18:x<0.19?1:x<0.24?0.55:1;
function garApply(G){const lit=(G.rowK[0]+G.rowK[1]+G.rowK[2])/3,d=G.dim;
  if(G.lv>=1){G.hemi.intensity=(0.16+0.36*lit)*d;G.key.intensity=0.42+0.3*lit*d;G.points.forEach((p,k)=>p.intensity=0.85*G.rowK[k]*d);
    G.lampMats.forEach((m,k)=>{const v=G.rowK[k]*(0.35+0.65*d);m.color.setRGB(0.11+0.89*v,0.12+0.86*v,0.14+0.79*v)})}
  else{G.hemi.intensity=(0.2+0.55*lit)*d;G.key.intensity=0.45+0.45*lit*d}
  const k=G.doorK,h=GAR_DOOR_H*(1-k);G.door.visible=k<0.999;if(G.door.visible){G.door.scale.y=Math.max(0.002,1-k);G.door.position.y=GAR_DOOR_H-h/2;G.doorTex.repeat.set(GAR_DOOR_W/2,h/0.25)}}

// the garage keeps its own clock (frame time up to 0.25 s), so the intro and a team change take the same time even when
// the page draws slowly (the animation is a function of time, so a long frame only skips ahead)
function garageTick(){const G=GRG;if(!G)return;const now=performance.now(),dt=G.lastT?Math.min(0.25,Math.max(0,(now-G.lastT)/1000)):0.016;G.lastT=now;
  if(G.lv!==gfx().lv){garageLeave();garageEnter({intro:false});return}
  const motion=garMotion(),flow=document.body.classList.contains('mflow');
  // phone steps: the intro plays each time the team step opens, and waits while the name step is shown
  if(flow){if(mstep===1&&G.lastStep!==1&&motion)garIntroStart();G.lastStep=mstep}
  if(!motion){if(G.intro)garIntroEnd();if(G.sw){G.sw=null;G.dim=1;if(G.carT!==opts.team||G.colT!==opts.team){garColour(G,opts.team);garCar(G,opts.team,0)}else garCarZ(G,0)}}
  if(menuCar&&menuCar.tyre!==settings.setup.tyre)garageTyre();
  const away=flow&&mstep!==1,held=away||garModal();
  if(G.intro){const I=G.intro;if(!held&&!G.pause)I.t+=dt;const t=I.t;
    G.doorK=garSmooth((t-0.2)/1.1);for(let k=0;k<3;k++)G.rowK[k]=garFlick(t-(1.0+k*0.3));
    G.orbK=clamp((t-3.2)/0.4,0,1);
    const on=!away&&t<GAR_UI_IN;if(document.body.classList.contains('garIntro')!==on)document.body.classList.toggle('garIntro',on);
    if(t>=GAR_INTRO&&!G.pause)garIntroEnd()}
  // team switch: lights dip, the old car backs out through the passage, the new one drives in, lights come back
  if(G.sw){const S=G.sw;if(!G.pause)S.t+=dt;const t=S.t;
    G.dim=t<0.2?1-0.62*garSmooth(t/0.2):t<0.8?0.38:0.38+0.62*garSmooth((t-0.8)/0.2);
    if(!S.swapped){const k=clamp(t/GAR_SW_SWAP,0,1);garCarZ(G,GAR_OUT_Z*k*k*k);
      if(t>=GAR_SW_SWAP){S.swapped=true;garColour(G,S.to);garCar(G,S.to,GAR_OUT_Z)}}
    else{const k=clamp((t-GAR_SW_SWAP)/(0.95-GAR_SW_SWAP),0,1),e=1-Math.pow(1-k,3);garCarZ(G,GAR_OUT_Z*(1-e))}
    if(t>=GAR_SW&&!G.pause){G.sw=null;G.dim=1;garCarZ(G,0);if(G.carT!==opts.team){garColour(G,opts.team);garCar(G,opts.team,0)}}}
  // orbit: slow and automatic (paused for a moment after a drag); still when motion is off
  if(motion&&!G.intro&&now-menuDragT>2500)G.orbit+=dt*GAR_SPIN*G.orbK;
  else if(motion&&G.intro&&G.orbK>0&&!G.pause)G.orbit+=dt*GAR_SPIN*G.orbK;
  crewTick(G,dt,now,motion);garApply(G);garCamera(G);garFrost(G,now)}

// free strip between the two menu columns on wide screens (iPad landscape, desktop), re-measured a few times a second
const garGapC={t:-1e9,v:null};
function garGap(){const now=performance.now();if(now-garGapC.t<400)return garGapC.v;garGapC.t=now;let v=null;
  if(!document.body.classList.contains('compact')&&!$('menu').hidden){const a=document.querySelector('#menu .menuMain'),b=document.querySelector('#menu .side');
    if(a&&b){const ra=a.getBoundingClientRect(),rb=b.getBoundingClientRect();if(rb.left-ra.right>140)v={l:ra.right,r:rb.left}}}
  return garGapC.v=v}
// orbit framing: wide = iPad / desktop (the car and its crew fit the strip between the menu columns), step = phone team step
const GAR_CAM={wide:{r:10.2,cy:3.2,ly:0.42,lz:0.5,span:6.2},step:{r:9.6,cy:2.5,ly:0.7,lz:0,offY:0.06}};
function garCamera(G){const W=innerWidth,H=Math.max(1,innerHeight),asp=W/H,port=W<H,gap=port?null:garGap(),D2R=Math.PI/180;
  let r=8,fov=40,offX=0,offY=0,cy=1.75,ly=0.85,lz=0;
  if(port){r=8.6;cy=1.95;ly=0.5;fov=Math.min(75,2*Math.atan(Math.tan(20*D2R)*1.9/asp)/D2R)}
  else if(gap){const C=GAR_CAM.wide;r=C.r;cy=C.cy;ly=C.ly;lz=C.lz;const want=(gap.r-gap.l)*0.9;fov=clamp(2*Math.atan(C.span*W/want/(2*r*asp))/D2R,40,74);offX=W/2-(gap.l+gap.r)/2}
  else if(document.body.classList.contains('mflow')&&mstep===1){const C=GAR_CAM.step;r=C.r;cy=C.cy;ly=C.ly;lz=C.lz;offY=H*C.offY}
  const a=G.orbit+menuYaw;
  const P=G.cam.set(Math.cos(a)*r,cy+Math.sin(a*0.7)*0.15,lz+Math.sin(a)*r),L=G.look.set(0,ly,lz);
  if(G.intro){const t=G.intro.t,k=garSmooth(t/3.2),kl=garSmooth((t-0.9)/1.9);
    const y0=2.2,z0=GAR_D/2+12;P.set(P.x*k,y0+(P.y-y0)*k,z0+(P.z-z0)*k);
    L.set(0,2.7+(ly-2.7)*kl,GAR_D/2*(1-kl))}
  if(offX||offY)camera.setViewOffset(W,H,offX,offY,W,H);else if(camera.view&&camera.view.enabled)camera.clearViewOffset();
  camera.position.copy(P);camera.up.set(0,1,0);camera.near=0.2;camera.lookAt(L);camera.fov=fov;camera.updateProjectionMatrix();
  if(menuCar)setAero(menuCar,(Math.sin(a*1.3)+1)/2)}
// a faint frosted backing (16 % tint and a light blur, see style.css) only behind the menu panels that a team banner or a
// tyre rack shows through right now, so their text stays readable over the big lettering and the bright blankets; every
// other panel stays clear
const GAR_FROST='#menu .card,#menu .driverRow,#menu .team,#mTeam,#carCtl,#menu .lede,#menu .eyebrow,#menu .tools .mini-btn,#menu .ctaSum,#menu .disclaim';
const garFrostC={t:-1e9,els:[],rects:[]},_gfv=new THREE.Vector3();
function garFrost(G,now){if(now-(G.frostT||0)<120)return;G.frostT=now;const C=garFrostC;
  if(now-C.t>400){C.t=now;C.els=[...document.querySelectorAll(GAR_FROST)];C.rects=C.els.map(e=>e.getBoundingClientRect())}
  const W=innerWidth,H=innerHeight,boxes=[];camera.updateMatrixWorld();
  G.banQ.forEach(q=>{let x0=1e9,y0=1e9,x1=-1e9,y1=-1e9;for(const p of q){_gfv.copy(p).applyMatrix4(camera.matrixWorldInverse);if(_gfv.z>-0.2)return;_gfv.applyMatrix4(camera.projectionMatrix);
      const x=(_gfv.x+1)/2*W,y=(1-_gfv.y)/2*H;x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y)}
    if(x1>0&&x0<W&&y1>0&&y0<H)boxes.push([x0-2,y0-2,x1+2,y1+2])});
  C.els.forEach((e,i)=>{const r=C.rects[i],on=r.width>0&&boxes.some(b=>r.left<b[2]&&r.right>b[0]&&r.top<b[3]&&r.bottom>b[1]);if(e.classList.contains('frost')!==on)e.classList.toggle('frost',on)})}
function garageDraw(){if(!GRG){draw();return}renderer.render(GRG.scene,camera);PERF.calls=renderer.info.render.calls;PERF.tris=renderer.info.render.triangles}

// tap anywhere (or any key) skips the intro; the tap does nothing else
addEventListener('pointerdown',e=>{if(GRG&&GRG.intro&&document.body.classList.contains('garIntro')&&!garModal()){garIntroEnd();e.stopPropagation()}},true);
addEventListener('keydown',e=>{if(GRG&&GRG.intro&&document.body.classList.contains('garIntro')&&!garModal()){garIntroEnd();e.preventDefault();e.stopPropagation()}},true);
if(document.fonts&&document.fonts.ready)document.fonts.ready.then(()=>{if(GRG&&GRG.colT!=null)garColour(GRG,GRG.colT)});
