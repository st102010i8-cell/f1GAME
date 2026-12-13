'use strict';
/* Grid 2026 — 選車隊畫面的車庫佈景（參考真實 F1 車庫的配置） */
/* ================= GARAGE SET ================= */
// The furniture of the team-screen garage, laid out after real F1 garages (garage metres: the car stands at the origin
// with its nose (+z) toward the roller door; the room is x ±11, z ±13, 5.6 m high):
//  · floor: light grey glossy anti-slip coating with the pit box lines, wheel and jack marks and small stickers; the car
//    on the centre line with a jack at each end (front: held by the jack man; rear: under the tail) and its four wheels
//    in tyre blankets with their cables
//  · overhead: a modular aluminium truss over the car bay with two rows of white LED bars (the main light), team boards,
//    four coiled air hoses for the wheel guns, the umbilical down beside the car and a screen facing the cockpit
//  · side walls: team-coloured panels and banners over a full row of tool chests; a stainless worktop with wheel-gun
//    holders, and two (left) or three (right) screens above it showing timing and data that tick over slowly (canvas,
//    one screen redrawn every 0.9 s, never while anything moves)
//  · engineers' station against the left wall behind the car: a long desk, four screens, two chairs, an engineer with a
//    headset at the keyboard
//  · back wall: the team's livery artwork and car number, a spare front wing and a spare floor on brackets, a server
//    rack in the corner (status lights blinking slowly), a headset rack and flight cases
//  · tyres: four stacks of four against the right wall, in team blankets with compound stripes (red, red, yellow, white)
//  · out front: a strip of pit-lane asphalt with its white lines, seen through the open door
//  · light: cool white from the LED bars, a team-coloured wash along the top of the walls, soft shadows on high
// Screen layout: what shows behind the two menu columns as the camera turns is low (tool chests, tyre stacks, the desk)
// or far away on the walls; the front and front quarter of the car stay clear: the truss is above the camera's line to
// the car, the hoses end above head height (2.2 m), the umbilical comes down beside the car (outside its path through
// the garage) and the cockpit screen hangs 1.95 m up. Nothing crosses the car, the crew's walks or the camera's orbit.
// Quality: low = floor, walls, banners and livery, tool chests, tyre stacks and cars (LED bars unlit, no screens); mid
// adds the truss with its LED bars and boards, the screens, the worktops, the engineers' station, the back-wall spares,
// rack, headsets and cases, the blankets and rear jacks on the cars and the wall wash; high adds the air hoses, the
// umbilical, the rack's blinking status lights and soft shadows (a spot light over the car).
// Everything is plain Three.js geometry added to the room and merged there per material (a few draw calls), built once
// with the garage and disposed with it. Team colours come from the garage's shared team / accent materials, the mixed
// banner shader, the screen headers and the wall wash, so a team change blends all of them with the walls.

// ---- textures ----
function gsFloorTex(lo){return canvasTex(lo?512:1024,lo?605:1210,(c,w,h)=>{
  c.fillStyle='#b4b9bf';c.fillRect(0,0,w,h);
  for(let i=0,n=w*h/48;i<n;i++){const v=Math.random();c.fillStyle=v>0.55?'rgba(255,255,255,.09)':'rgba(0,0,0,.06)';c.fillRect(Math.random()*w,Math.random()*h,1+Math.random()*1.6,1+Math.random()*1.6)}
  c.save();c.translate(w/2,h/2);c.scale(w/GAR_W,h/GAR_D); // draw in metres: x right, y = z toward the door
  // coating joints and a little wear along the wheel tracks
  c.fillStyle='rgba(0,0,0,.06)';for(let x=-11;x<=11;x+=2.75)c.fillRect(x-0.012,-13,0.024,26);for(let z=-13;z<=13;z+=2.6)c.fillRect(-11,z-0.012,22,0.024);
  c.fillStyle='rgba(30,32,36,.05)';[-0.8,0.8].forEach(x=>{for(let k=0;k<5;k++){c.beginPath();c.ellipse(x+(Math.random()-.5)*0.2,-6+k*2.2,0.22,1.4,0,0,7);c.fill()}});
  const lab=(s,x,z,size,fg,bg)=>{c.save();c.translate(x,z);const k=size/20;c.scale(k,k);c.font='800 20px Arial,Helvetica,sans-serif';c.textAlign='center';c.textBaseline='middle';
    const tw=c.measureText(s).width;if(bg){c.fillStyle=bg;c.fillRect(-tw/2-7,-14,tw+14,28)}c.fillStyle=fg;c.fillText(s,0,1);c.restore()};
  const hatch=(x,z,ww,hh)=>{c.save();c.beginPath();c.rect(x,z,ww,hh);c.clip();c.fillStyle='#16181b';c.fillRect(x,z,ww,hh);c.fillStyle='#f2c230';
    for(let u=x-hh;u<x+ww;u+=0.16){c.beginPath();c.moveTo(u,z+hh);c.lineTo(u+0.08,z+hh);c.lineTo(u+0.08+hh,z);c.lineTo(u+hh,z);c.closePath();c.fill()}c.restore()};
  // pit box outline, centre line, stop line
  c.strokeStyle='#f4f6f8';c.lineWidth=0.1;c.strokeRect(-2.2,-3.9,4.4,7.8);
  c.setLineDash([0.45,0.35]);c.lineWidth=0.05;c.beginPath();c.moveTo(0,-3.7);c.lineTo(0,2.55);c.stroke();c.setLineDash([]);
  c.fillStyle='#f4f6f8';c.fillRect(-1.1,2.62,2.2,0.06);lab('STOP',0,2.5,0.13,'#f4f6f8');
  // wheel marks (yellow T at each tyre) with their labels
  c.fillStyle='#f2c230';[[1.75,0.8,'F'],[-1.65,0.76,'R']].forEach(([z,x,f])=>[-1,1].forEach(s=>{const cx=s*(x+0.62);c.fillRect(cx-0.08,z-0.45,0.16,0.9);c.fillRect(cx-0.3,z-0.05,0.6,0.1);
    lab(f+(s<0?'L':'R'),cx+s*0.34,z+(z>0?-0.62:0.62),0.15,'#f4f6f8','#1b1e22')}));
  // jack positions (front: across the nose, rear: under the tail)
  hatch(-0.45,2.76,0.9,0.22);lab('JACK',0,3.13,0.12,'#16181b','#f2c230');hatch(-0.45,-3.08,0.9,0.22);lab('JACK',0,-3.35,0.12,'#16181b','#f2c230');
  // small stickers: air points under the hose drops, number roundels at the box corners, cable-routing tape, arrows
  [[1.85,2.05],[-1.85,2.05],[1.85,-2.35],[-1.85,-2.35]].forEach(([x,z])=>{c.fillStyle='#2b6fd6';c.fillRect(x-0.12,z-0.12,0.24,0.24);lab('AIR',x,z,0.1,'#ffffff')});
  [[-2.65,3.55],[2.65,3.55],[-2.65,-3.55],[2.65,-3.55]].forEach(([x,z])=>{c.fillStyle='#1b1e22';c.beginPath();c.arc(x,z,0.16,0,7);c.fill();c.strokeStyle='#f2c230';c.lineWidth=0.025;c.stroke();lab('26',x,z,0.12,'#f4f6f8')});
  c.fillStyle='rgba(242,194,48,.85)';[[1.05,1.25],[1.05,-1.15]].forEach(([x,z])=>[-1,1].forEach(s=>{c.fillRect(s*x-0.02,z-0.2,0.04,0.4)}));
  c.fillStyle='#f4f6f8';[-1.2,1.2].forEach(x=>{c.beginPath();c.moveTo(x,4.6);c.lineTo(x+0.16,4.86);c.lineTo(x+0.06,4.86);c.lineTo(x+0.06,5.1);c.lineTo(x-0.06,5.1);c.lineTo(x-0.06,4.86);c.lineTo(x-0.16,4.86);c.closePath();c.fill()});
  lab('PIT BOX',0,4.3,0.26,'#f4f6f8');lab('NO STEP',-1.85,-0.42,0.09,'#ffffff','#c8282e');
  // hazard line at the door
  hatch(-7,12.3,14,0.5);
  c.restore()})}
// a soft glow, brightest along the top edge and fading out at both ends (the team-coloured wash on the walls)
function gsWashTex(){return canvasTex(128,64,(c,w,h)=>{const g=c.createLinearGradient(0,0,0,h);g.addColorStop(0,'rgba(255,255,255,1)');g.addColorStop(0.35,'rgba(255,255,255,.45)');g.addColorStop(1,'rgba(255,255,255,0)');
  c.fillStyle=g;c.fillRect(0,0,w,h);c.globalCompositeOperation='destination-in';const e=c.createLinearGradient(0,0,w,0);e.addColorStop(0,'rgba(0,0,0,0)');e.addColorStop(0.15,'rgba(0,0,0,1)');e.addColorStop(0.85,'rgba(0,0,0,1)');e.addColorStop(1,'rgba(0,0,0,0)');c.fillStyle=e;c.fillRect(0,0,w,h)})}
// the back-wall livery artwork of a team: livery swoosh, car number and name (one canvas per team, drawn once)
function gsLiveryDraw(c,w,h,t){const F='"Saira Condensed","Arial Narrow",Arial,sans-serif';c.clearRect(0,0,w,h);
  c.fillStyle=t.base;c.fillRect(0,0,w,h);
  c.fillStyle='rgba(0,0,0,.34)';c.beginPath();c.moveTo(0,h*0.66);c.lineTo(w,h*0.3);c.lineTo(w,h);c.lineTo(0,h);c.closePath();c.fill();
  c.fillStyle=t.acc;c.beginPath();c.moveTo(0,h*0.52);c.lineTo(w,h*0.15);c.lineTo(w,h*0.26);c.lineTo(0,h*0.64);c.closePath();c.fill();
  c.fillStyle='rgba(255,255,255,.55)';c.beginPath();c.moveTo(0,h*0.69);c.lineTo(w,h*0.33);c.lineTo(w,h*0.345);c.lineTo(0,h*0.705);c.closePath();c.fill();
  c.textAlign='right';c.textBaseline='alphabetic';c.font='italic 800 168px '+F;c.lineWidth=7;c.strokeStyle='rgba(0,0,0,.45)';c.strokeText(String(t.nums[0]),w-26,h*0.7);c.fillStyle=t.acc;c.fillText(String(t.nums[0]),w-26,h*0.7);
  c.textAlign='left';c.fillStyle='#ffffff';let fs=40;const name=t.name.toUpperCase();while(fs>20){c.font='italic 800 '+fs+'px '+F;if(c.measureText(name).width<w*0.62)break;fs-=2}c.fillText(name,24,h-28);
  c.globalAlpha=0.75;c.font='700 16px '+F;c.fillText('2026 SEASON',26,h-28-fs+2);c.globalAlpha=1;
  c.fillStyle=t.acc;c.beginPath();c.moveTo(30,22);c.lineTo(134,22);c.lineTo(124,66);c.lineTo(20,66);c.closePath();c.fill();
  c.fillStyle=t.base;c.textAlign='center';c.font='italic 800 40px '+F;c.fillText(t.code,77,59)}

// ---- the screens: three canvases (timing tower, telemetry trace, sectors and tyres), shared by all the monitors ----
const GS_CODES=['ARN','BEL','CAS','DUV','EKS','FOR','GAL','HUN','IVA','JOR','KAI','LEN'];
function gsRng(s){return ()=>{s=s+0x6D2B79F5|0;let t=Math.imul(s^s>>>15,1|s);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const gsLap=ms=>Math.floor(ms/60000)+':'+String(Math.floor(ms/1000)%60).padStart(2,'0')+'.'+String(Math.floor(ms)%1000).padStart(3,'0');
// the top 12 px stay dark: a team-coloured header strip lies over them (so it blends with the team, no redraw)
function gsScreenDraw(k,c,w,h,seed){const r=gsRng(seed*7919+k*104729),MONO='600 10px Menlo,Consolas,"DejaVu Sans Mono",monospace';
  c.fillStyle='#0b0f15';c.fillRect(0,0,w,h);c.textBaseline='middle';c.font=MONO;
  const PUR='#b46cff',GRN='#3fd98a',YEL='#ffd23f',TXT='#d7dee8',DIM='#7f8b9a';
  if(k===0){ // timing tower
    c.fillStyle='#161d29';c.fillRect(0,13,w,14);c.fillStyle=DIM;c.textAlign='left';c.fillText('LIVE TIMING',6,20);c.textAlign='right';c.fillText('LAP '+(10+seed%45)+'/57',w-6,20);
    let gap=0;for(let i=0;i<9;i++){const y=35+i*13.6;if(i)gap+=0.4+r()*2.6;
      c.fillStyle=i%2?'#0f141c':'#121924';c.fillRect(0,y-6.5,w,13);
      c.textAlign='right';c.fillStyle=DIM;c.fillText(String(i+1),18,y);c.textAlign='left';c.fillStyle=TXT;c.fillText(GS_CODES[(i*5+seed)%GS_CODES.length],26,y);
      c.textAlign='right';c.fillText(i?'+'+gap.toFixed(3):'LEADER',150,y);const q=r();c.fillStyle=q<0.12?PUR:q<0.45?GRN:q<0.8?YEL:TXT;c.fillText(gsLap(89200+r()*2600),w-6,y)}}
  else if(k===1){ // telemetry: speed trace over a grid, throttle and brake below
    c.fillStyle=DIM;c.textAlign='left';c.fillText('SPEED  km/h',6,20);c.textAlign='right';c.fillText('GEAR '+(3+Math.floor(r()*5)),w-6,20);
    c.strokeStyle='#1d2633';c.lineWidth=1;for(let x=0;x<=w;x+=32){c.beginPath();c.moveTo(x+0.5,28);c.lineTo(x+0.5,112);c.stroke()}for(let y=28;y<=112;y+=21){c.beginPath();c.moveTo(0,y+0.5);c.lineTo(w,y+0.5);c.stroke()}
    let v=0.5+0.3*Math.sin(seed*0.7);c.strokeStyle='#e8eef6';c.lineWidth=1.6;c.beginPath();
    for(let x=0;x<=w;x+=4){v+=(r()-0.5)*0.14+(x%96<40?0.02:-0.024);v=v<0.08?0.08:v>0.95?0.95:v;const y=110-v*78;x?c.lineTo(x,y):c.moveTo(x,y)}c.stroke();
    for(let x=0;x<w;x+=4){const t=r();c.fillStyle=t<0.72?GRN:'#20262f';c.fillRect(x,120,3,12);c.fillStyle=t>0.84?'#ff4b4b':'#20262f';c.fillRect(x,138,3,12)}
    c.fillStyle=DIM;c.textAlign='left';c.fillText('THR',4,126);c.fillText('BRK',4,144)}
  else{ // sectors, tyre temperatures, battery
    c.fillStyle=DIM;c.textAlign='left';c.fillText('SECTORS',6,20);c.textAlign='right';c.fillText('LAST '+gsLap(89400+r()*1800),w-6,20);
    for(let i=0;i<3;i++){const x=6+i*83,q=r();c.fillStyle=q<0.2?PUR:q<0.6?GRN:YEL;c.fillRect(x,30,78,6);c.fillStyle=TXT;c.textAlign='left';c.fillText('S'+(i+1)+' '+(26+r()*6).toFixed(3),x,46)}
    ['FL','FR','RL','RR'].forEach((n,i)=>{const x=6+(i%2)*62,y=60+Math.floor(i/2)*42,tC=86+r()*24,cc=tC<92?'#3c8dff':tC<104?GRN:'#ff6a3c';
      c.fillStyle='#141b25';c.fillRect(x,y,56,36);c.fillStyle=cc;c.fillRect(x,y,4,36);c.fillStyle=DIM;c.textAlign='left';c.fillText(n,x+9,y+9);c.fillStyle=TXT;c.fillText(tC.toFixed(0)+'°C',x+9,y+25)});
    const e=0.25+r()*0.7;c.fillStyle=DIM;c.textAlign='left';c.fillText('ERS',140,66);c.fillStyle='#141b25';c.fillRect(140,74,108,10);c.fillStyle=GRN;c.fillRect(140,74,108*e,10);
    c.fillStyle=TXT;c.fillText((e*4).toFixed(1)+' MJ',140,96);c.fillStyle=DIM;c.fillText('DRS',140,116);c.fillStyle=r()<0.4?GRN:'#3a4350';c.fillRect(170,110,30,12)}}
function gsScreens(G){const S=G.scr={ctx:[],tex:[],t:0,i:0,seed:1};
  for(let k=0;k<3;k++){const cv=document.createElement('canvas');cv.width=256;cv.height=160;const ctx=cv.getContext('2d');gsScreenDraw(k,ctx,256,160,1);
    const tx=new THREE.CanvasTexture(cv);tx.encoding=THREE.sRGBEncoding;tx.minFilter=THREE.LinearFilter;tx.generateMipmaps=false;S.ctx.push(ctx);S.tex.push(garOwn(G,tx))}
  return S.tex.map(t=>garOwn(G,new THREE.MeshBasicMaterial({map:t,color:garCol('#d2d8df')})))}

// ---- build: everything goes into the room (merged per material with it, see garBuild) ----
function gsBuild(G,room){const lv=G.lv,M=G.mat,HW=GAR_W/2,HD=GAR_D/2,V=(x,y,z)=>new THREE.Vector3(x,y,z);
  const lam=c=>garOwn(G,new THREE.MeshLambertMaterial({color:garCol(c)}));
  const S=G.set={bx:garOwn(G,new THREE.BoxGeometry(1,1,1)),cyl:garOwn(G,new THREE.CylinderGeometry(1,1,1,20)),cyl8:garOwn(G,new THREE.CylinderGeometry(1,1,1,8)),item:'',dbg:G.dbg||null};
  Object.assign(M,{alu:lam('#b4bbc3'),steel:lam('#959ca5'),char:lam('#272b31'),rub:lam('#131417'),carbon:lam('#1d2025'),plank:lam('#a8865a'),desk:lam('#30353c'),
    hose:lam('#d6ae2b'),orange:lam('#e0702c'),red:lam('#d8262f'),yellow:lam('#f2c230'),white:lam('#eceff2')});
  M.teamB=garOwn(G,new THREE.MeshBasicMaterial({color:0xffffff}));
  // helpers: each part is listed with the item it belongs to (for the clipping check in the tests, only when G.dbg is set)
  const it=n=>{S.item=n},reg=m=>{room.add(m);if(S.dbg)S.dbg.push([S.item,m]);return m};
  const box=(mat,x,y,z,sx,sy,sz,ry,rx,rz)=>{const m=new THREE.Mesh(S.bx,mat);m.position.set(x,y,z);m.scale.set(sx,sy,sz);if(rx||ry||rz)m.rotation.set(rx||0,ry||0,rz||0);return reg(m)};
  const cy=(mat,x,y,z,r,hh,rz,geo)=>{const m=new THREE.Mesh(geo||S.cyl,mat);m.position.set(x,y,z);m.scale.set(r,hh,r);if(rz)m.rotation.z=rz;return reg(m)};
  const strut=(mat,a,b,t)=>{const m=new THREE.Mesh(S.bx,mat);m.position.addVectors(a,b).multiplyScalar(0.5);m.scale.set(t,t,a.distanceTo(b));room.add(m);m.lookAt(b);room.remove(m);return reg(m)};
  const quad=(mat,w,h,x,y,z,ry)=>{const m=new THREE.Mesh(garPlane(G,w,h),mat);m.position.set(x,y,z);m.rotation.y=ry||0;return reg(m)};
  const tube=(mat,pts,seg,r,rad)=>reg(new THREE.Mesh(garOwn(G,new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts),seg,r,rad||5,false)),mat));
  // a screen: frame, picture and the team-coloured header strip over the picture's top 12 px; facing the way ry turns +z
  const scr=lv>=1?gsScreens(G):null;
  const wallScreen=(k,x,y,z,ry,w,h)=>{const c=Math.cos(ry),s=Math.sin(ry);const at=d=>[x+s*d,z+c*d];
    let p=at(-0.03);box(M.dark,p[0],y,p[1],w+0.06,h+0.06,0.05,ry);p=at(0.0);quad(scr[k],w,h,p[0],y,p[1],ry);p=at(0.003);quad(M.teamB,w,h*12/160,p[0],y+h/2-h*6/160,p[1],ry);
    G.banQ.push([[-1,-1],[1,-1],[1,1],[-1,1]].map(([u,v])=>V(x+u*w/2*c,y+v*h/2,z-u*w/2*s)))};

  // ceiling LED bars: three rows across the room (front, middle, back); on mid / high the middle row is the truss's
  it('ceiling');const rowZ=[7,0,-7];G.lampMats=[];
  for(let k=0;k<3;k++){const z=rowZ[k],lm=lv>=1?garOwn(G,new THREE.MeshBasicMaterial({color:0x1d2126})):M.steel;if(lv>=1)G.lampMats.push(lm);if(k===1&&lv>=1)continue;
    [-0.3,0.3].forEach(dz=>box(M.dark,0,5.45,z+dz,14,0.05,0.05));
    [-5.1,-1.7,1.7,5.1].forEach(x=>{box(M.dark,x,5.33,z,2.8,0.07,0.24);box(lm,x,5.29,z,2.66,0.018,0.14);[-1.2,1.2].forEach(dx=>box(M.dark,x+dx,5.4,z,0.03,0.09,0.03))})}

  // tool chests along both side walls (0.9 m units, six team-coloured drawers each); low: their own tops, mid / high: a
  // stainless worktop with wheel-gun holders and screens above
  const rows=[[-1,9.4,8],[1,9.4,10]];
  rows.forEach(([sd,z0,n])=>{const xc=sd*(HW-0.32),xf=sd*(HW-0.62);
    for(let i=0;i<n;i++){const z=z0-0.45-i*0.9;it('chest'+sd+'_'+i);
      box(M.char,xc,0.52,z,0.6,0.96,0.88);box(M.rub,xc-sd*0.02,0.04,z,0.56,0.08,0.86);
      let y=0.12;[0.1,0.1,0.12,0.14,0.16,0.2].forEach(hh=>{box(M.team,xf-sd*0.006,y+hh/2,z,0.012,hh-0.018,0.82);box(M.alu,xf-sd*0.018,y+hh-0.03,z,0.016,0.016,0.6);y+=hh});
      if(lv<1)box(M.steel,xc,1.015,z,0.62,0.03,0.9)}
    if(lv>=1){const len=n*0.9,zc=z0-len/2;it('bench'+sd);box(M.steel,sd*(HW-0.33),1.02,zc,0.66,0.04,len);box(M.dark,sd*(HW-0.03),1.42,zc,0.02,0.76,len)}});
  if(lv>=1){
    // wheel guns lying in their holders on the worktops, hoses back to the wall
    [[-1,[2.75,3.45,4.15,4.85]],[1,[1.05,1.75,2.45,3.15]]].forEach(([sd,zs])=>zs.forEach((z,i)=>{it('gun'+sd+'_'+i);const x=sd*(HW-0.36);
      box(M.dark,x,1.05,z,0.3,0.02,0.16);[-0.09,0.09].forEach(dx=>box(M.dark,x+dx,1.1,z,0.03,0.08,0.14));
      cy(M.char,x,1.15,z,0.055,0.22,Math.PI/2);cy(M.team,x+sd*0.05,1.15,z,0.057,0.04,Math.PI/2);cy(M.alu,x-sd*0.16,1.15,z,0.034,0.1,Math.PI/2);
      box(M.rub,x+sd*0.07,1.15,z+0.085,0.045,0.05,0.12);cy(M.hose,x+sd*0.18,1.15,z,0.012,0.16,Math.PI/2,S.cyl8)}));
    // screens over the worktops
    [[-1,[5.4,7.2]],[1,[2.6,4.6,6.6]]].forEach(([sd,zs])=>zs.forEach((z,i)=>{it('wallscr'+sd+'_'+i);box(M.dark,sd*(HW-0.05),2.05,z,0.06,0.12,0.12);wallScreen((i+(sd>0?1:0))%3,sd*(HW-0.13),2.05,z,-sd*Math.PI/2,0.94,0.54)}))}

  // tyre stacks against the right wall: four of four tyres in team blankets, a compound stripe round each tyre
  {const cmp=[M.red,M.red,M.yellow,M.white],x=HW-0.6;
   [-2.45,-4.0,-5.55,-7.1].forEach((z,s)=>{it('stack'+s);
     cy(M.team,x,0.69,z,0.375,1.36);cy(M.team,x,1.385,z,0.35,0.03);cy(M.accent,x,1.402,z,0.13,0.006);
     for(let k=0;k<4;k++){cy(cmp[s],x,0.17+k*0.34,z,0.379,0.055);if(k)cy(M.dark,x,k*0.34,z,0.378,0.014)}
     const x0=x+0.375,xw=HW-0.02;box(M.rub,(x0+xw)/2,0.008,z+0.12,xw-x0,0.012,0.012);box(M.rub,xw-0.006,0.16,z+0.12,0.01,0.3,0.012);box(M.dark,xw-0.02,0.32,z+0.12,0.035,0.08,0.06);
     G.banQ.push([0.0,1.42].flatMap(y=>[-0.38,0.38].flatMap(dz=>[-0.38,0.38].map(dx=>V(x+dx,y,z+dz)))))})}

  // back wall: the livery artwork (all qualities), left of the passage
  it('livery');{const m=new THREE.Mesh(G.banGeo,M.livery);m.position.set(-5.45,2.3,-HD+0.03);m.scale.set(5.4,2.7,1);reg(m);
    G.banQ.push([[-1,-1],[1,-1],[1,1],[-1,1]].map(([u,v])=>V(-5.45+u*2.7,2.3+v*1.35,-HD+0.03)));
    [[0,3.67,5.5,0.04],[0,0.93,5.5,0.04]].forEach(([dx,y,w,h])=>box(M.dark,-5.45+dx,y,-HD+0.04,w,h,0.03));[-1,1].forEach(s=>box(M.dark,-5.45+s*2.73,2.3,-HD+0.04,0.04,2.78,0.03))}

  if(lv>=1){
    // the truss over the car bay: two long box beams (x ±1.55) on three cross beams, hung from the ceiling
    const Y=4.55,h=0.13,T=M.alu,xs=[-1.55,1.55],z0=-4.4,z1=3.9,zc=[-4.4,1.4,3.9];G.truss={Y,h};
    it('truss');
    xs.forEach(x=>{[[-h,-h],[-h,h],[h,-h],[h,h]].forEach(([dx,dy])=>box(T,x+dx,Y+dy,(z0+z1)/2,0.036,0.036,z1-z0+0.3));
      for(let i=0,z=z0;z<z1-1e-6;i++,z+=0.5){const za=z,zb=Math.min(z1,z+0.5),f=i%2?1:-1;
        strut(T,V(x-h,Y+h*f,za),V(x-h,Y-h*f,zb),0.022);strut(T,V(x+h,Y-h*f,za),V(x+h,Y+h*f,zb),0.022);
        strut(T,V(x-h*f,Y+h,za),V(x+h*f,Y+h,zb),0.022);strut(T,V(x+h*f,Y-h,za),V(x-h*f,Y-h,zb),0.022)}});
    zc.forEach(z=>{[[-h,-h],[-h,h],[h,-h],[h,h]].forEach(([dz,dy])=>box(T,0,Y+dy,z+dz,3.4,0.036,0.036));
      const xa=-1.55+h,xb=1.55-h,n=6,st=(xb-xa)/n;for(let i=0;i<n;i++){const a=xa+i*st,b=a+st,f=i%2?1:-1;
        strut(T,V(a,Y+h*f,z-h),V(b,Y-h*f,z-h),0.022);strut(T,V(a,Y-h*f,z+h),V(b,Y+h*f,z+h),0.022);
        strut(T,V(a,Y+h,z-h*f),V(b,Y+h,z+h*f),0.022);strut(T,V(a,Y-h,z+h*f),V(b,Y-h,z-h*f),0.022)}});
    xs.forEach(x=>zc.forEach(z=>box(M.steel,x,Y,z,0.32,0.32,0.32)));
    xs.forEach(x=>[-3.9,3.4].forEach(z=>{box(M.dark,x,(Y+h+GAR_H)/2,z,0.03,GAR_H-Y-h,0.03);box(M.dark,x,GAR_H-0.02,z,0.2,0.04,0.2)}));
    // the two LED bars under the long beams (the middle lamp row: the main light over the car)
    xs.forEach(x=>{box(M.dark,x,Y-h-0.05,-0.25,0.18,0.06,8.0);box(G.lampMats[1],x,Y-h-0.085,-0.25,0.12,0.012,7.9)});
    // team boards on the truss (both long sides, front and back)
    it('trussboards');xs.forEach(x=>G.ban(3.3,0.55,x+Math.sign(x)*0.17,Y,-0.25,Math.sign(x)*Math.PI/2));G.ban(2.4,0.4,0,Y,z1+0.17,0);G.ban(2.4,0.4,0,Y,z0-0.17,Math.PI);
    // the screen facing the cockpit, on a drop pole from the middle cross beam
    it('drivermon');strut(M.dark,V(0,Y-h,1.4),V(0,2.33,1.4),0.04);
    {const g=new THREE.Object3D();g.position.set(0,2.2,1.4);g.lookAt(0,0.9,0.2);const q=g.quaternion,P=g.position,n=V(0,0,1).applyQuaternion(q),u=V(0,1,0).applyQuaternion(q);
     const fr=box(M.dark,P.x,P.y,P.z,0.66,0.42,0.05);fr.quaternion.copy(q);fr.position.addScaledVector(n,-0.03);
     const pic=quad(scr[0],0.6,0.36,P.x,P.y,P.z);pic.quaternion.copy(q);
     const hd=quad(M.teamB,0.6,0.36*12/160,P.x,P.y,P.z);hd.quaternion.copy(q);hd.position.addScaledVector(n,0.003).addScaledVector(u,0.18-0.36*6/160);
     G.banQ.push([[-1,-1],[1,-1],[1,1],[-1,1]].map(([a,b])=>P.clone().addScaledVector(V(1,0,0).applyQuaternion(q),a*0.33).addScaledVector(u,b*0.21)))}

    // engineers' station against the left wall: long desk, four screens, keyboards, two chairs
    it('desk');{const x0=-HW+0.05,xd=x0+0.4,zd=-7.8,L=3.8;
     box(M.desk,xd,0.74,zd,0.8,0.04,L);box(M.dark,x0+0.03,0.45,zd,0.03,0.5,L-0.1);
     [[x0+0.06,zd-L/2+0.12],[x0+0.06,zd+L/2-0.12],[x0+0.74,zd-L/2+0.12],[x0+0.74,zd+L/2-0.12]].forEach(([x,z])=>box(M.alu,x,0.36,z,0.05,0.72,0.05));
     [-6.45,-7.3,-8.15,-9.0].forEach((z,i)=>{box(M.dark,x0+0.18,0.765,z,0.16,0.01,0.2);box(M.dark,x0+0.18,0.86,z,0.03,0.18,0.03);wallScreen((i+2)%3,x0+0.25,1.12,z,Math.PI/2,0.58,0.34)});
     [-7.0,-8.6].forEach(z=>{box(M.dark,-10.27,0.77,z,0.16,0.02,0.42);box(M.dark,-10.25,0.77,z-0.33,0.07,0.02,0.05)})}
    const chair=(x,z,yaw,nm)=>{it(nm);const f=[Math.sin(yaw),Math.cos(yaw)],at=(u,y)=>V(x+f[0]*u,y,z+f[1]*u);
      box(M.dark,x,0.45,z,0.46,0.04,0.46,yaw);box(M.team,x,0.48,z,0.44,0.02,0.44,yaw);
      let p=at(-0.3,0.8);box(M.team,p.x,p.y,p.z,0.44,0.5,0.05,yaw);strut(M.dark,at(-0.16,0.43),at(-0.29,0.58),0.03);
      cy(M.alu,x,0.25,z,0.028,0.34,0,S.cyl8);
      for(let k=0;k<5;k++){const a=yaw+k*Math.PI*2/5,e=V(x+Math.sin(a)*0.3,0.05,z+Math.cos(a)*0.3);strut(M.dark,V(x,0.07,z),e,0.035);cy(M.rub,e.x,0.025,e.z,0.025,0.03,Math.PI/2,S.cyl8)}};
    chair(-9.95,-7.0,-Math.PI/2,'chair0');chair(-9.75,-8.6,-Math.PI/2+0.45,'chair1');

    // back wall, right of the passage: spare floor and spare front wing on brackets; flight cases, headset rack, server rack
    {const fx=4.75,fz=-HD+0.06;it('sparefloor');
     box(M.carbon,fx,2.75,fz,3.4,1.0,0.04);box(M.plank,fx,2.75,fz+0.026,3.1,0.16,0.012);box(M.accent,fx,2.27,fz+0.026,3.4,0.04,0.012);
     [-1,1].forEach(s=>{box(M.carbon,fx+s*1.0,2.95,fz+0.07,0.02,0.3,0.1);box(M.alu,fx+s*1.2,2.21,fz+0.02,0.08,0.06,0.1)});
     it('sparewing');const wy=1.45;box(M.carbon,fx,wy,fz+0.01,1.9,0.18,0.035);
     [0.13,0.235,0.33].forEach((dy,k)=>box(k===2?M.team:M.carbon,fx,wy+dy,fz+0.01,1.78-k*0.12,0.07,0.03));
     [-1,1].forEach(s=>{box(M.accent,fx+s*0.965,wy+0.12,fz+0.07,0.025,0.42,0.16);box(M.alu,fx+s*0.6,wy-0.13,fz+0.0,0.06,0.06,0.08)});box(M.team,fx,wy+0.12,fz+0.22,0.2,0.16,0.4)}
    it('cases');box(M.char,7.75,0.3,-12.6,0.9,0.6,0.6);box(M.team,7.75,0.81,-12.62,0.8,0.42,0.55);box(M.char,6.95,0.24,-12.65,0.5,0.48,0.5);
    [[-1,-1],[1,-1],[-1,1],[1,1]].forEach(([a,b])=>{box(M.alu,7.75+a*0.445,0.3,-12.6+b*0.295,0.02,0.6,0.02);box(M.alu,6.95+a*0.245,0.24,-12.65+b*0.245,0.02,0.48,0.02)});
    box(M.alu,7.75,0.44,-12.29,0.24,0.03,0.02);box(M.alu,6.95,0.33,-12.39,0.16,0.03,0.02);
    it('headsets');cy(M.dark,9.1,0.015,-12.55,0.2,0.03);cy(M.alu,9.1,0.78,-12.55,0.022,1.5,0,S.cyl8);box(M.alu,9.1,1.52,-12.55,0.76,0.03,0.03);
    [-0.3,-0.1,0.1,0.3].forEach(dx=>{const x=9.1+dx;box(M.dark,x,1.46,-12.55,0.012,0.1,0.012);box(M.alu,x,1.405,-12.55,0.15,0.015,0.03);
      [-1,1].forEach(s=>{box(M.dark,x+s*0.065,1.33,-12.55,0.04,0.09,0.08);box(M.accent,x+s*0.087,1.33,-12.55,0.005,0.06,0.055)})});
    it('rack');{const rx=10.22,rz=-12.475;box(M.dark,rx,1.0,rz,0.7,2.0,0.95);box(M.alu,rx,1.0,rz+0.478,0.64,1.92,0.008);box(M.carbon,rx,1.0,rz+0.484,0.56,1.8,0.006);
     for(let k=0;k<9;k++)box(M.rub,rx,0.24+k*0.19,rz+0.488,0.5,0.025,0.004);G.rackAt=[rx,rz+0.49]}

    // team-coloured wash along the top of the walls (additive glow; colour and strength set every frame in garApply)
    it('wash');const wm=M.wash=garOwn(G,new THREE.MeshBasicMaterial({map:garOwn(G,gsWashTex()),transparent:true,blending:THREE.AdditiveBlending,depthWrite:false,color:0x000000,fog:false}));
    G.washCol=new THREE.Color();[-1,1].forEach(s=>{const m=quad(wm,20,1.7,s*(HW-0.04),4.75,-0.5,-s*Math.PI/2);m.renderOrder=5});
    [-1,1].forEach(s=>{const m=quad(wm,5.8,1.4,s*7.9,4.85,-HD+0.04,0);m.renderOrder=5})}

  if(lv>=2){const Y=G.truss.Y,h=G.truss.h;
    // coiled air hoses for the wheel guns, one over each wheel, ending at 2.2 m (above the crew's heads)
    it('hoses');[[1.85,2.05],[-1.85,2.05],[1.85,-2.35],[-1.85,-2.35]].forEach(([x,z])=>{const sd=Math.sign(x),r=0.075,turns=12,ya=Y-h-0.22,yb=2.72,pts=[V(x,Y-h-0.04,z),V(x+r,ya+0.08,z)];
      box(M.dark,sd*1.78,Y-h-0.035,z,0.24,0.03,0.05);
      for(let i=0;i<=turns*10;i++){const t=i/(turns*10),a=t*turns*Math.PI*2;pts.push(V(x+r*Math.cos(a),ya+(yb-ya)*t,z+r*Math.sin(a)))}
      pts.push(V(x+0.03,2.5,z),V(x,2.3,z));tube(M.hose,pts,turns*22,0.011,5);cy(M.alu,x,2.26,z,0.026,0.08,0,S.cyl8);cy(M.rub,x,2.205,z,0.02,0.03,0,S.cyl8)});
    // the umbilical: data and power down from the truss to a plug beside the car's left sidepod
    it('umbilical');tube(M.dark,[V(-1.4,Y-h-0.04,-0.55),V(-1.39,3.4,-0.6),V(-1.3,2.2,-0.56),V(-1.19,1.3,-0.47),V(-1.14,0.86,-0.42)],40,0.024,6);
    tube(M.orange,[V(-1.4,Y-h-0.04,-0.5),V(-1.38,3.4,-0.55),V(-1.29,2.2,-0.51),V(-1.18,1.3,-0.43),V(-1.135,0.88,-0.385)],40,0.012,5);
    box(M.dark,-1.4,Y-h-0.04,-0.53,0.1,0.04,0.12);box(M.dark,-1.12,0.83,-0.41,0.08,0.08,0.09);box(M.alu,-1.01,0.83,-0.41,0.14,0.026,0.026);
    // the rack's status lights (blink slowly, see gsTick)
    {const n=24,im=new THREE.InstancedMesh(S.bx,garOwn(G,new THREE.MeshBasicMaterial({color:0xffffff})),n),o=new THREE.Object3D(),[rx,rz]=G.rackAt;
     for(let i=0;i<n;i++){o.position.set(rx-0.2+(i%3)*0.2,0.33+Math.floor(i/3)*0.19,rz+0.003);o.scale.set(0.03,0.012,0.008);o.updateMatrix();im.setMatrixAt(i,o.matrix)}
     im.frustumCulled=false;room.add(im);garOwn(G,im);G.leds={im,on:new Int8Array(n).fill(-1),per:new Float32Array(n).map((_,i)=>1.2+((i*37)%17)/8),ph:new Float32Array(n).map((_,i)=>((i*53)%29)/29),
       col:[garCol('#36e07c'),garCol('#ffb43a'),garCol('#4aa8ff')],off:garCol('#0d2a1a')};gsTick(G,0)}}}

// the cars' garage dress (mid / high): blankets on all four wheels with their cables, and the rear jack under the tail;
// added to the car's own group (not its sprung part), merged per material, so it moves with the car
function gsCarDress(G,m){if(G.lv<1)return;const S=G.set,M=G.mat,g=new THREE.Group(),V=(x,y,z)=>new THREE.Vector3(x,y,z);
  if(!S.blkF){S.blkF=garOwn(G,new THREE.CylinderGeometry(0.382,0.382,0.324,28,1,true).rotateZ(Math.PI/2));S.blkR=garOwn(G,new THREE.CylinderGeometry(0.382,0.382,0.404,28,1,true).rotateZ(Math.PI/2));
    S.blkRing=garOwn(G,new THREE.RingGeometry(0.236,0.382,28));S.blkBand=garOwn(G,new THREE.RingGeometry(0.296,0.326,28))}
  const add=(geo,mat,x,y,z,ry)=>{const o=new THREE.Mesh(geo,mat);o.position.set(x,y,z);if(ry)o.rotation.y=ry;g.add(o);return o};
  [[1.75,0.80,0.30],[-1.65,0.76,0.38]].forEach(([z,x,w])=>[-1,1].forEach(sd=>{const cx=sd*x;add(w<0.34?S.blkF:S.blkR,M.team,cx,0.36,z);
    [1,-1].forEach(o=>{const fx=cx+sd*o*(w/2+0.012);add(S.blkRing,M.team,fx,0.36,z,sd*o*Math.PI/2);add(S.blkBand,G.band,fx+sd*o*0.003,0.36,z,sd*o*Math.PI/2)});
    const dz=z>0?-1:1;g.add(new THREE.Mesh(garOwn(G,new THREE.TubeGeometry(new THREE.CatmullRomCurve3([V(sd*0.968,0.13,z+dz*0.14),V(sd*0.99,0.035,z+dz*0.3),V(sd*1.08,0.012,z+dz*0.5),V(sd*1.25,0.012,z+dz*0.75)]),12,0.009,4,false)),M.rub));
    const p=add(S.bx,M.dark,sd*1.28,0.025,z+dz*0.8);p.scale.set(0.06,0.04,0.09)}));
  // rear jack: cradle behind the tail, small wheels, handle up and back
  const J=(mat,x,y,z,sx,sy,sz)=>{const o=add(S.bx,mat,x,y,z);o.scale.set(sx,sy,sz);return o};
  J(M.team,0,0.15,-2.7,0.56,0.05,0.1);J(M.rub,0,0.182,-2.7,0.5,0.014,0.08);J(M.alu,0,0.09,-2.72,0.06,0.08,0.06);
  [-1,1].forEach(s=>{J(M.alu,s*0.16,0.07,-2.85,0.04,0.04,0.32);const w=add(S.cyl8,M.rub,s*0.21,0.055,-2.97);w.scale.set(0.055,0.04,0.055);w.rotation.z=Math.PI/2});
  J(M.alu,0,0.07,-2.97,0.36,0.04,0.04);
  {const a=V(0,0.08,-2.97),b=V(0,0.95,-4.0),o=add(S.bx,M.alu,0,0,0);o.position.addVectors(a,b).multiplyScalar(0.5);o.scale.set(0.04,0.04,a.distanceTo(b));o.lookAt(b);
   const sl=add(S.bx,M.team,0,0,0);sl.position.lerpVectors(a,b,0.78);sl.scale.set(0.05,0.05,0.3);sl.lookAt(b);J(M.rub,0,0.97,-4.02,0.42,0.035,0.035)}
  if(G.lv>=2)g.children.forEach(o=>o.castShadow=true);G.own.push(...mergeChildren(g));g.children.slice().forEach(o=>{o.userData.dress=true;m.group.add(o)})}

// per frame (garageTick): a screen ticks over every 0.9 s while nothing moves (one canvas redrawn and uploaded at a
// time); the rack's status lights blink on their own slow rhythms
function gsTick(G,dt){const S=G.scr;
  if(S){S.t+=dt;if(S.t>=0.9&&!G.intro&&!G.moving&&!G.blending&&!flowAnimating()){S.t=0;S.seed++;const k=S.i;S.i=(k+1)%S.tex.length;gsScreenDraw(k,S.ctx[k],256,160,S.seed);S.tex[k].needsUpdate=true}}
  const L=G.leds;if(L){let ch=false;for(let i=0;i<L.on.length;i++){const on=((G.clock/L.per[i]+L.ph[i])%1)<(i%4===0?0.85:0.5)?1:0;
    if(on!==L.on[i]){L.on[i]=on;L.im.setColorAt(i,on?L.col[i%3]:L.off);ch=true}}if(ch)L.im.instanceColor.needsUpdate=true}}
