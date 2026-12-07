'use strict';
/* Grid 2026 — 夜間賽：夜空、照明燈柱、路面光照、建築窗戶燈 */
/* ================= NIGHT RACE ================= */
// opts.tod (時段): 'auto' follows the track (Marina Bay is a night race, the rest run in daylight), 'day' or 'night'
opts.tod=['auto','day','night'].includes(ls.get('grid26.tod'))?ls.get('grid26.tod'):'auto';
const isNight=def=>!!def&&(opts.tod==='night'||(opts.tod!=='day'&&!!def.night));
let nightNow=false;
// floodlight poles stand behind the barrier every NIGHT_POLE metres, alternating left and right
const NIGHT_POLE=36;
// light pools on the road: one texture period = NIGHT_POLE metres along the lap; across, v = 0 is the right edge of the
// lit strip and v = 1 the left. Left-side poles are at u = 0 (and 1), right-side poles at u = 0.5, matching nightBuild()
const texPool=canvasTex(256,128,(c,w,h)=>{c.clearRect(0,0,w,h);
  const spot=(x,y)=>{const r=0.46*w;c.save();c.translate(x,y);c.scale(1,1.05*h/r);const g=c.createRadialGradient(0,0,0,0,0,r);
    g.addColorStop(0,'rgba(255,246,228,1)');g.addColorStop(0.4,'rgba(255,240,218,.5)');g.addColorStop(1,'rgba(255,238,214,0)');c.fillStyle=g;c.beginPath();c.arc(0,0,r,0,7);c.fill();c.restore()};
  spot(0,0);spot(w,0);spot(w/2,h)},true);
texPool.wrapT=THREE.ClampToEdgeWrapping;
const texGlow=canvasTex(64,64,(c,w,h)=>{const g=c.createRadialGradient(w/2,h/2,0,w/2,h/2,w/2);g.addColorStop(0,'rgba(255,250,236,1)');g.addColorStop(0.25,'rgba(255,236,200,.55)');g.addColorStop(1,'rgba(255,220,170,0)');c.fillStyle=g;c.fillRect(0,0,w,h)});
// building windows: black where nothing glows (used as an emissive map), so walls stay dark and lit windows shine
const texWin=canvasTex(128,256,(c,w,h)=>{c.fillStyle='#000';c.fillRect(0,0,w,h);const cols=6,rows=18,cw=w/cols,rh=(h-16)/rows;
  for(let y=0;y<rows;y++)for(let x=0;x<cols;x++){const r=Math.random();if(r>0.55)continue;c.fillStyle=r<0.08?'#cfe2ff':r<0.4?'#ffd890':'#f6b060';c.globalAlpha=0.55+Math.random()*0.45;c.fillRect(x*cw+3,16+y*rh+3,cw-6,rh-6)}c.globalAlpha=1});
KEEP_TEX.push(texPool,texGlow,texWin);
const DAY_LIGHT={hemi:[0xdfe9f2,0x3b4a2c,0.85],sun:[0xfff1dc,1.15],fill:[0xcfe0ff,0.45]};
// lights only: night = floodlit (white key, little sky light); low quality has no light pools, so the key is stronger
function todLights(){const q=typeof gfx==='function'?gfx():{lv:1};
  if(nightNow){hemiL.color.setHex(0x8ea3c6);hemiL.groundColor.setHex(0x15181e);hemiL.intensity=0.4;sun.color.setHex(0xf1f3ff);sun.intensity=q.lv>0?0.6:0.9;fillL.intensity=0.14}
  else{hemiL.color.setHex(DAY_LIGHT.hemi[0]);hemiL.groundColor.setHex(DAY_LIGHT.hemi[1]);hemiL.intensity=DAY_LIGHT.hemi[2];sun.color.setHex(DAY_LIGHT.sun[0]);sun.intensity=DAY_LIGHT.sun[1];fillL.intensity=DAY_LIGHT.fill[1]}}
// day or night for the track that is built: sky, fog, lights, clouds, building windows and the floodlight set
function todApply(){const def=trackGroup&&trackGroup.userData.def||TRK;if(!def)return;const n=isNight(def)&&!!trackGroup;nightNow=n;const th=THEMES[def.theme];
  if(n){skyU.top.value.setRGB(0.012,0.018,0.04);skyU.hor.value.setRGB(...(th.bld?[0.15,0.12,0.12]:[0.07,0.08,0.11]));scene.fog.color.setHex(th.bld?0x17161d:0x0d1118)}
  else{skyU.top.value.setRGB(...th.top);skyU.hor.value.setRGB(...th.hor);scene.fog.color.setHex(th.fog)}
  todLights();if(!trackGroup)return;const U=trackGroup.userData;
  // clouds: white to light grey by day, a darker neutral grey at night
  (U.cloudMats||[]).forEach(m=>{m.color.setHex(n?0x4a4c50:0xffffff);m.opacity=n?0.5:0.8})
  // away from the floodlights the ground and run-off fall into darkness (the road keeps its light pools)
  if(U.groundMat)U.groundMat.color.setHex(n?0x3c414b:0xffffff);if(U.runMat)U.runMat.color.setHex(n?0x8b909a:0xffffff);
  (U.inst||[]).forEach(m=>{if(!m.userData.bld)return;
    if(n&&!m.userData.night){if(!m.userData.altMat){
        // roofs take a black corner of the window texture (no windows on top)
        const uv=m.geometry.attributes.uv;for(let k=8;k<12;k++)uv.setXY(k,0.01,0.99);uv.needsUpdate=true;
        m.userData.altMat=new THREE.MeshLambertMaterial({color:0x5a606b,emissive:0xffffff,emissiveMap:texWin})}
      const d=m.material;m.material=m.userData.altMat;m.userData.altMat=d;m.userData.night=1}
    else if(!n&&m.userData.night){const d=m.material;m.material=m.userData.altMat;m.userData.altMat=d;m.userData.night=0}});
  if(n&&!U.nightSet&&def===TRK)U.nightSet=nightBuild(); // the floodlights need this track's centre line loaded
  if(U.nightSet)U.nightSet.visible=n;
  if(typeof applyGfx==='function'&&U.nightSet&&n)U.nightSet.traverse(o=>{if(o.userData.q!=null)o.visible=gfx().lv>=o.userData.q})}
// floodlight poles (post, arm over the barrier, lamp head), their glow, the light pools on the road, and stars
function nightBuild(){const G=new THREE.Group(),L=[],o=new THREE.Object3D();G.name='night';
  for(let k=0;k*NIGHT_POLE/2<TL-NIGHT_POLE/4;k++){const s0=k*NIGHT_POLE/2,side=k%2?-1:1,i=Math.floor(s0/DS)%N;
    if(BR[i]||XN[i]||(side>0?TGL:TGR)[i])continue;
    const r=pitRel(s0);if(side===PIT.side&&(r<PIT.len+20||r>TL-20))continue; // the pit complex has its own building lights
    const W=side>0?WL[i]:WR[i],off=W+(NRW[i]?0.72:1.2),x=PX[i]+NX[i]*off*side,z=PZ[i]+NZ[i]*off*side;
    // never on another part of the circuit (its road, kerbs or run-off up to its barrier)
    let clear=true;forNear(x,z,45,j=>{if(clear&&cdist(i,j)>8&&Math.hypot(x-PX[j],z-PZ[j])<Math.max(WL[j],WR[j])+1.2)clear=false});if(!clear)continue;
    const yr=PY[i]+bankY(BK[i],side*W),base=Math.min(PY[i]+bankY(BK[i],side*off),meshGroundY(x,z))-0.3,top=yr+11;
    L.push({x,z,base,top,h:Math.atan2(TX[i],TZ[i]),side,i});if(typeof POSTS!=='undefined')POSTS.push([x,z,'pole'])}
  if(!L.length)return G;
  const postG=new THREE.BoxGeometry(0.32,1,0.32);postG.translate(0,0.5,0);const armG=new THREE.BoxGeometry(2.8,0.18,0.18),headG=new THREE.BoxGeometry(1.5,0.32,0.75);
  const dark=new THREE.MeshLambertMaterial({color:0x3b434d}),lamp=new THREE.MeshBasicMaterial({color:0xfff4dc});
  const ip=new THREE.InstancedMesh(postG,dark,L.length),ia=new THREE.InstancedMesh(armG,dark,L.length),ih=new THREE.InstancedMesh(headG,lamp,L.length),gl=new Float32Array(L.length*3);
  L.forEach((p,k)=>{o.rotation.set(0,p.h,0);o.position.set(p.x,p.base,p.z);o.scale.set(1,p.top-p.base,1);o.updateMatrix();ip.setMatrixAt(k,o.matrix);o.scale.set(1,1,1);
    // local +x is the track's left: the arm reaches back over the barrier towards the road
    const ax=-p.side*1.3,hx=-p.side*2.6,c=Math.cos(p.h),s=Math.sin(p.h);
    o.position.set(p.x+c*ax,p.top,p.z-s*ax);o.updateMatrix();ia.setMatrixAt(k,o.matrix);
    o.position.set(p.x+c*hx,p.top-0.2,p.z-s*hx);o.updateMatrix();ih.setMatrixAt(k,o.matrix);gl.set([p.x+c*hx,p.top-0.45,p.z-s*hx],k*3)});
  G.add(ip,ia,ih);
  {const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.BufferAttribute(gl,3));const pts=new THREE.Points(g,new THREE.PointsMaterial({map:texGlow,size:9,sizeAttenuation:true,transparent:true,depthWrite:false,blending:THREE.AdditiveBlending,fog:false,color:0xffe7c2}));pts.userData.q=1;G.add(pts)}
  {const g=ribbon(i=>-HWA[i]-1.3,i=>HWA[i]+1.3,0.085,NIGHT_POLE,null,0,2),m=new THREE.Mesh(g,new THREE.MeshBasicMaterial({map:texPool,transparent:true,opacity:0.62,depthWrite:false,blending:THREE.AdditiveBlending,side:THREE.DoubleSide,fog:false,polygonOffset:true,polygonOffsetFactor:-1,polygonOffsetUnits:-1}));m.renderOrder=2;m.userData.q=1;G.add(m)}
  {const M=700,p=new Float32Array(M*3);for(let k=0;k<M;k++){const a=Math.random()*Math.PI*2,e=0.12+Math.asin(Math.random())*0.95,R=4600;p.set([CX+Math.cos(a)*Math.cos(e)*R,HAVG+Math.sin(e)*R,CZ+Math.sin(a)*Math.cos(e)*R],k*3)}
   const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.BufferAttribute(p,3));const st=new THREE.Points(g,new THREE.PointsMaterial({size:1.6,sizeAttenuation:false,color:0xdfe6ff,transparent:true,opacity:0.8,fog:false,depthWrite:false}));st.userData.q=1;st.frustumCulled=false;G.add(st)}
  trackGroup.add(G);return G}
