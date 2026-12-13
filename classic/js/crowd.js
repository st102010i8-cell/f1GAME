'use strict';
/* Grid 2026 — 看台與觀眾 */
/* ================= GRANDSTANDS AND CROWD ================= */
// Every track gets 6–12 places where the crowds are: the covered main grandstand opposite the pits, the outside of
// turn 1, the heavy-braking hairpins and slow corners, and the famous places of the real circuit (CROWD_HINTS); as
// grandstands, narrow stands and balconies right behind the barrier on street circuits, or grass banks. Before a stand
// is built it is checked against the circuit: it keeps clear of every other road and its run-off, of the pit complex,
// of signs and posts, of the other stands and of the view across a corner, and it is set on the ground under it.
// Whatever the number of stands, the whole set is nine meshes (nine draw calls at most): structure, sponsor boards, big
// screen, catch fences, crowd cards (far stands), spectators and their flags (near stands, instanced and animated in
// the vertex shader), grass banks and pole flags.

// stand types: rows of seats (rowD deep, each rise higher), the first row hb above the ground at the front; the front
// of the stand stands gap metres behind the barrier (and behind any sign panel); fill = share of occupied seats;
// want / min / max = length along the track
const CR_KIND={
  main:{rows:16,rowD:0.85,rise:0.5,hb:2.4,gap:6,roof:true,fill:0.9,want:280,min:150,max:300},
  mainS:{rows:10,rowD:0.82,rise:0.52,hb:2.3,gap:3.4,roof:true,street:true,fill:0.9,want:240,min:150,max:300},
  big:{rows:12,rowD:0.85,rise:0.48,hb:2.0,gap:6,fill:0.82,want:110,min:60,max:120},
  mid:{rows:9,rowD:0.85,rise:0.46,hb:1.8,gap:6,fill:0.72,want:85,min:45,max:110},
  street:{rows:6,rowD:0.8,rise:0.5,hb:2.0,gap:3.4,street:true,fill:0.78,want:80,min:40,max:110},
  balcony:{levels:[4.2,7.6,11.0],bh:14,depth:9,gap:4.6,street:true,fill:0.75,want:55,min:30,max:70},
  bank:{depth:20,crest:3.2,gap:6,fill:0.6,want:100,min:50,max:120}
};
// famous places: track position of the corner (s, metres from the start line), side (+1 left, -1 right, none = the
// outside of the nearest corner), type, and the name (used in reports and tests)
const CROWD_HINTS={
  'at-1969':[{s:1357,kind:'big',label:'Remus（T3 髮夾彎）'},{s:3958,kind:'big',label:'T10 終點前'},{s:2171,kind:'bank',label:'Schlossgold（T4）'},{s:2700,kind:'bank',label:'Rauch（T6）山坡'},{s:3725,kind:'mid',label:'Jochen Rindt（T9）'}],
  'be-1925':[{s:1050,side:1,kind:'big',label:'Eau Rouge／Raidillon'},{s:2385,kind:'bank',label:'Les Combes'},{s:6682,kind:'big',label:'Bus Stop'},{s:3754,kind:'bank',label:'Pouhon'},{s:2975,kind:'mid',label:'Bruxelles'},{s:6150,kind:'bank',label:'Blanchimont'}],
  'jp-1962':[{s:4956,side:-1,kind:'big',label:'130R'},{s:2907,kind:'big',label:'髮夾彎'},{s:1100,kind:'mid',label:'S 字彎'},{s:3850,kind:'bank',label:'Spoon'},{s:5400,kind:'big',label:'Casio 減速彎'},{s:1712,kind:'bank',label:'Degner'}],
  'gb-1948':[{s:3078,side:1,kind:'big',label:'Copse'},{s:3850,kind:'bank',label:'Maggotts／Becketts'},{s:4978,kind:'big',label:'Stowe'},{s:5640,kind:'big',label:'Vale／Club'},{s:1985,kind:'mid',label:'Luffield'},{s:1045,kind:'bank',label:'The Loop'}],
  'mc-1929':[{s:870,side:1,kind:'balcony',label:'賭場廣場'},{s:2440,kind:'street',label:'港口 Tabac'},{s:2600,side:-1,kind:'street',label:'港口泳池區'},{s:2909,kind:'street',label:'Rascasse'},{s:520,kind:'balcony',label:'Beau Rivage'},{s:1264,kind:'balcony',label:'Grand Hotel 髮夾彎'}],
  'it-1922':[{s:5089,kind:'big',label:'Parabolica'},{s:2105,kind:'mid',label:'Roggia'},{s:2490,kind:'bank',label:'Lesmo'},{s:3917,kind:'mid',label:'Ascari'}],
  'nl-1948':[{s:747,kind:'bank',label:'Hugenholtz'},{s:3574,kind:'big',label:'Arie Luyendyk'},{s:2087,kind:'bank',label:'Scheivlak'},{s:3164,kind:'bank',label:'Hans Ernst'}],
  'us-2012':[{s:3850,kind:'big',label:'體育場區'},{s:2273,kind:'big',label:'T11 髮夾彎'},{s:5040,kind:'mid',label:'T19–T20'},{s:1000,kind:'bank',label:'連續 S 彎'}],
  'hu-1986':[{s:1795,kind:'mid',label:'T4'},{s:3513,kind:'bank',label:'T12'}],
  'bh-2002':[{s:1507,kind:'big',label:'T4'},{s:4903,kind:'mid',label:'最後彎'}],
  'es-1991':[{s:3368,kind:'big',label:'La Caixa'},{s:4240,kind:'mid',label:'最後減速彎'}],
  'ca-1978':[{s:2689,kind:'big',label:'髮夾彎'},{s:3900,kind:'mid',label:'冠軍之牆'}],
  'br-1940':[{s:1413,kind:'big',label:'Descida do Lago'},{s:3255,kind:'mid',label:'Junção'}],
  'az-2016':[{s:180,kind:'street',label:'T1'},{s:2387,kind:'balcony',label:'舊城區'}],
  'sg-2008':[{s:1672,kind:'street',label:'T7'},{s:3494,kind:'street',label:'Anderson 橋'}],
  'sa-2021':[{s:5539,kind:'street',label:'最後髮夾彎'},{s:2345,kind:'street',label:'T13'}],
  'es-2026':[{s:1284,kind:'street',label:'T5'},{s:4561,kind:'street',label:'T19'}]
};
// seat colour per scenery theme (a few circuits have their own); some blocks take a team's colour instead
const CR_SEAT={green:'#2f6db3',park:'#c23a2e',forest:'#d6a21e',desert:'#c77f2a',city:'#7442b8',prairie:'#2c7fd0',dune:'#ee7417',corniche:'#1c8a62'};
const CR_SEAT_TRK={'it-1922':'#c8262c','nl-1948':'#f07a12','at-1969':'#c8102e','gb-1948':'#24509e','jp-1962':'#2a64b8','be-1925':'#d8a21a','mc-1929':'#b8282f','sg-2008':'#d23a4a','us-2012':'#3a5fb0','hu-1986':'#2f8f4e','br-1940':'#2d8a3e'};
const CR_SHIRT=['#e8e8e8','#24272d','#3d5a99','#c0392b','#f1c40f','#27ae60','#e67e22','#8e44ad','#f4f1ea','#34495e','#d35400','#16a085','#7f8c8d','#2980b9','#ffffff','#111111'];
const crLin=h=>{const c=new THREE.Color(h).convertSRGBToLinear();return [c.r,c.g,c.b]};
let CROWD=null;
// uniforms shared by every crowd material: time, the stadium-wide wave (lights out, overtakes, the finish), animation
// level (0 none, 1 sway and standing up, 2 everything) and the excitement of up to 64 near bays (cars passing)
const CRU={uT:{value:0},uEv:{value:0},uLv:{value:1},uEx:{value:new Float32Array(64)}};
// textures shared by every track (kept between track builds)
let crTex=null;
function crTextures(){if(crTex)return crTex;
  // seats: top half one seat per repeat (light seat, dark gap), tinted by the vertex colour; bottom half plain white
  const seat=canvasTex(64,64,(c,w,h)=>{c.fillStyle='#fff';c.fillRect(0,0,w,h);c.fillStyle='#2e333a';c.fillRect(0,0,w,h/2);
    const g=c.createLinearGradient(0,0,0,h/2);g.addColorStop(0,'#ffffff');g.addColorStop(1,'#aab0b6');c.fillStyle=g;c.fillRect(5,2,w-10,h/2-4)});
  seat.wrapS=THREE.RepeatWrapping;
  // far crowd: four bands of seated people (92 / 82 / 70 / 58 % of seats taken), 6 m along, 1.7 m tall; some arms up,
  // some flags in team colours; transparent between people so the seats show through
  const crowd=canvasTex(512,256,(c,w,h)=>{c.clearRect(0,0,w,h);const sx=w/6,sy=64/1.7;
    [0.92,0.82,0.7,0.58].forEach((den,b)=>{const top=b*64,Y=y=>top+(1.7-y)*sy;
      for(let k=0;k<11;k++){if(Math.random()>den)continue;const cx=((k+0.5)*6/11+(Math.random()-0.5)*0.08)*sx;
        c.fillStyle=Math.random()<0.3?TEAMS[Math.random()*TEAMS.length|0].base:CR_SHIRT[Math.random()*CR_SHIRT.length|0];
        c.fillRect(cx-0.2*sx,Y(1.0),0.4*sx,0.6*sy);
        if(Math.random()<0.08){c.fillRect(cx-0.29*sx,Y(1.55),0.08*sx,0.6*sy);c.fillRect(cx+0.21*sx,Y(1.55),0.08*sx,0.6*sy)}
        c.fillStyle=['#f0c8a0','#d9a67c','#a87452','#6e4a32'][Math.random()*4|0];c.beginPath();c.ellipse(cx,Y(1.13),0.11*sx,0.12*sy,0,0,7);c.fill();
        c.fillStyle=Math.random()<0.7?'#2a2018':'#c9a35a';c.fillRect(cx-0.11*sx,Y(1.27),0.22*sx,0.05*sy);
        if(Math.random()<0.07){const t=TEAMS[Math.random()*TEAMS.length|0];c.fillStyle='#c8ccd0';c.fillRect(cx+0.22*sx,Y(1.66),0.03*sx,1.0*sy);
          c.fillStyle=t.base;c.fillRect(cx+0.25*sx,Y(1.66),0.5*sx,0.17*sy);c.fillStyle=t.acc;c.fillRect(cx+0.25*sx,Y(1.49),0.5*sx,0.17*sy)}}})});
  crowd.wrapS=THREE.RepeatWrapping;
  // sponsor boards: eight 16 : 1 banners (the game's own teams and made-up brands)
  const SP=[['GRID 2026','#0f1720','#f2b33d'],['HALDEN WORKS','#1f5a3d','#d1a64b'],['KESTREL DYNAMICS','#4b3596','#e9e3f5'],['ONDINE RACING','#b51f5e','#ffffff'],['VARGA','#b9d531','#22252b'],['TESSARO GP','#8b6a48','#f1ece1'],['NORDVIK FUEL','#e8edf3','#c8262c'],['ARCLINE','#1e6fd9','#ffffff']];
  const spon=canvasTex(1024,512,(c,w,h)=>{SP.forEach(([t,bg,fg],k)=>{const y=k*64;c.fillStyle=bg;c.fillRect(0,y,w,64);c.fillStyle=fg;c.font='800 44px "Saira Condensed",Arial Narrow,sans-serif';c.textAlign='center';c.textBaseline='middle';
    c.fillText(t,w*0.25,y+34);c.fillText(t,w*0.75,y+34);c.fillRect(0,y+58,w,6)})});
  spon.wrapS=THREE.RepeatWrapping;
  KEEP_TEX.push(seat,crowd,spon);return crTex={seat,crowd,spon}}

/* ---- placement ---- */
// corner apexes: local minima of the reference speed profile (m/s) and how much speed is lost braking for them
function crCorners(prof){const cs=[];for(let i=0;i<N;i++){const a=prof[(i-1+N)%N],b=prof[i],c=prof[(i+1)%N];if(!(b<=a&&b<c))continue;
    let mx=b;for(let q=1;q<400;q++){const j=(i-q+N)%N;if(prof[j]<prof[(j+1)%N]-0.001)break;mx=prof[j]}
    if(mx-b>8)cs.push({s:i*DS,i,v:b,drop:mx-b,out:Math.sign(KS[i])||1})}
  return cs}
// the view across a corner: triangles from 40 m and 80 m before the apex, to the apex, to 40 / 80 m after it
function crSightTris(){const T=[];for(let i=0;i<N;i+=3){if(Math.abs(KS[i])<1/250)continue;for(const w of [16,32]){const a=(i-w+N)%N,b=(i+w)%N,ax=PX[a],az=PZ[a],bx=PX[b],bz=PZ[b],cx=PX[i],cz=PZ[i];
    T.push([ax,az,cx,cz,bx,bz,Math.min(ax,bx,cx),Math.max(ax,bx,cx),Math.min(az,bz,cz),Math.max(az,bz,cz)])}}return T}
function crInTri(x,z,t){if(x<t[6]||x>t[7]||z<t[8]||z>t[9])return false;const e=(ax,az,bx,bz)=>(bx-ax)*(z-az)-(bz-az)*(x-ax);
  const d1=e(t[0],t[1],t[2],t[3]),d2=e(t[2],t[3],t[4],t[5]),d3=e(t[4],t[5],t[0],t[1]);return (d1>=0&&d2>=0&&d3>=0)||(d1<=0&&d2<=0&&d3<=0)}
// clear of the circuit: m metres beyond the barrier of the stand's own stretch (iL), 8 m beyond every other one
function crTrackClear(x,z,iL){let ok=true;forNear(x,z,42,j=>{if(!ok)return;const m=cdist(j,iL)<=12?2.4:8,dx=x-PX[j],dz=z-PZ[j];
    if(dx*dx+dz*dz<(Math.min(WL[j],WR[j])+m)**2){ok=false;return}
    const al=dx*TX[j]+dz*TZ[j];if(Math.abs(al)>DS*0.75)return;const lat=dx*NX[j]+dz*NZ[j];if(Math.abs(lat)<(lat>0?WL[j]:WR[j])+m)ok=false});return ok}
// clear of the pit complex (lane, garages and 10 m behind them, entry and exit roads)
function crPitClear(x,z,P){if(x<P.bb[0]||x>P.bb[1]||z<P.bb[2]||z>P.bb[3])return true;for(let q=0;q<P.pts.length;q++){const j=P.pts[q];const dx=x-PX[j],dz=z-PZ[j];
    if(Math.abs(dx*TX[j]+dz*TZ[j])>DS*1.6)continue;const lat=(dx*NX[j]+dz*NZ[j])*PIT.side;if(lat>-1&&lat<P.lim)return false}return true}
function crPitZone(){const lim=PIT.front+0.35+PIT.dep+10,pts=[];let x0=1e9,x1=-1e9,z0=1e9,z1=-1e9;
  for(let i=0;i<N;i++){const r=pitRel(i*DS);if(r>PIT.len+40&&r<TL-40)continue;pts.push(i);
    for(const d of [0,lim]){const x=PX[i]+NX[i]*d*PIT.side,z=PZ[i]+NZ[i]*d*PIT.side;x0=Math.min(x0,x);x1=Math.max(x1,x);z0=Math.min(z0,z);z1=Math.max(z1,z)}}
  return {pts,lim,bb:[x0-15,x1+15,z0-15,z1+15]}}
// a point inside (or within m of) a placed stand's footprint. tree=true: the footprint reaches forward to the barrier,
// so no tree or building stands between the stand and the track
function crFp(x,z,m,tree){const C=CROWD;if(!C||!C.stands.length)return false;const gx=Math.floor(x/20),gz=Math.floor(z/20),r=Math.ceil((m+26)/20);
  for(let a=-r;a<=r;a++)for(let b=-r;b<=r;b++){const l=C.hash.get((gx+a)+','+(gz+b));if(!l)continue;
    for(let q=0;q<l.length;q+=2){const S=C.stands[l[q]],P=S.st[l[q+1]],dx=x-P.x,dz=z-P.z,v=dx*P.ox+dz*P.oz,al=dx*P.tx+dz*P.tz;
      if(Math.abs(al)<=P.half+m&&v>=(tree?S.vTree:S.vMin)-m&&v<=S.vMax+m)return true}}
  return false}
function crowdBlocks(x,z,m){return crFp(x,z,m,true)}
const crDepth=K=>K.rows?K.rows*K.rowD:K.depth;
// the plan: which stands, where, how long. Runs as part of the track build (a few steps, so the track screen's loading
// line keeps drawing); needs the signs and posts already placed (POSTS)
function* crowdPlanSteps(def,prof){
  const C={def,stands:[],hash:new Map(),group:null};CROWD=C;
  const street=def.wall<=18&&(def.theme==='city'||def.theme==='corniche'),natural=['green','park','forest','prairie','dune'].includes(def.theme);C.street=street;
  const tris=crSightTris(),pz=crPitZone(),cs=crCorners(prof),posts=[];
  // every sign base and post with its nearest track sample and its distance from the centre line
  POSTS.forEach(p=>{if(p[2]==='ad')return;let bj=-1,bd=900;forNear(p[0],p[1],30,j=>{const d=(p[0]-PX[j])**2+(p[1]-PZ[j])**2;if(d<bd){bd=d;bj=j}});if(bj>=0)posts.push([p[0],p[1],bj,(p[0]-PX[bj])*NX[bj]+(p[1]-PZ[bj])*NZ[bj]])});
  const nearCorner=s=>{let b=null,bd=1e9;cs.forEach(c=>{const d=Math.abs(wrapS(c.s-s+TL/2)-TL/2);if(d<bd){bd=d;b=c}});return bd<120?b:null};
  const add=o=>{const S=crTry(o,{tris,pz,posts});if(S){S.id=C.stands.length;C.stands.push(S);crRegister(S)}return S};
  // 1. the main grandstand: on the start straight opposite the pits, facing the grid
  {const k=street?'mainS':'main';if(!add({kind:k,side:-PIT.side,c:-30,lead:0.6,core:true,straight:true,label:'主看台'}))add({kind:k,side:-PIT.side,c:-30,lead:0.6,core:true,straight:true,label:'主看台',min:110})}
  yield 7;
  // 2. the outside of turn 1 (the first corner that needs real braking)
  const t1=cs.find(c=>c.s>60&&c.s<1800&&c.drop>25);
  if(t1)add({kind:street?'street':'big',side:t1.out,c:t1.s,lead:0.7,core:true,label:'第 1 彎'});
  // 3. the famous places of this circuit
  // (a little before or after when the exact spot is taken, then the other side, then a grass bank)
  (CROWD_HINTS[def.id]||[]).forEach(h=>{if(C.stands.length>=12)return;const cn=nearCorner(h.s),side=h.side||(cn?cn.out:1);
    if(C.stands.some(S=>S.side===side&&Math.abs(wrapS(S.c-h.s+TL/2)-TL/2)<60))return;
    let kind=h.kind;if(street&&kind!=='balcony'&&kind!=='bank')kind='street';if(!street&&kind==='street')kind='mid';
    const lead=kind==='bank'||kind==='balcony'?0.5:0.65,tries=[[kind,side,h.s,lead],[kind,side,h.s+40,0.5],[kind,side,h.s-40,0.5]];
    if(!h.side&&cn)tries.push([kind,-side,h.s,0.5]);if(!street&&kind!=='bank')tries.push(['bank',side,h.s+40,0.5]);
    for(const [k,sd,c,l] of tries)if(add({kind:k,side:sd,c,lead:l,label:h.label}))break});
  yield 7.3;
  // 4. heavy braking and slow corners, outside first
  const used=s=>C.stands.some(S=>Math.abs(wrapS(S.c-s+TL/2)-TL/2)<110);
  let n=0;for(const c of cs.filter(c=>c!==t1).sort((a,b)=>(b.drop+(b.v<33?12:0))-(a.drop+(a.v<33?12:0)))){if(C.stands.length>=10)break;if(used(c.s))continue;
    const big=c.drop>42,kind=street?(def.id==='mc-1929'||def.id==='az-2016')&&n%3===2?'balcony':'street':natural?(n%2?'bank':big?'big':'mid'):(n%3===2?'bank':big?'big':'mid');n++;
    if(!add({kind,side:c.out,c:c.s,lead:kind==='bank'||kind==='balcony'?0.5:0.7,label:'T@'+Math.round(c.s)})&&kind!=='balcony')add({kind:street?'street':'bank',side:c.out,c:c.s+40,lead:0.5,label:'T@'+Math.round(c.s)})}
  // 5. still fewer than six: along the straights
  for(let s=200;C.stands.length<6&&s<TL-200;s+=170){if(used(s))continue;const i=crIdx(s);if(Math.abs(KS[i])>1/400)continue;
    for(const side of [-PIT.side,PIT.side])if(!used(s)&&add({kind:street?'street':natural?'bank':'mid',side,c:s,lead:0.5,label:'直道 @'+Math.round(s)}))break}
  C.nCore=C.stands.filter(S=>S.core).length;
  yield 7.6}
const crIdx=s=>Math.floor(wrapS(s)/DS)%N;
// try one stand: o = {kind, side, c (track position of its reference point), lead (share of its length before c),
// core, straight (main stand: only where the track is straight), label}. Returns the stand or null.
function crTry(o,X){const K=CR_KIND[o.kind],want=K.want,depth=crDepth(K),side=o.side;
  // vF: the front-most part (catch fence, balcony slabs)
  const vF=K.levels?-1.6:K.street?-0.4:K.rows?-2.6:-2.5,vs=[vF,0.5,depth*0.5,depth+0.8];
  const d0=o.c-o.lead*want,d1=o.c+(1-o.lead)*want,a0=d0-want*0.6,a1=d1+want*0.6,dm=(d0+d1)/2,dh=(d1-d0)/2;
  // the front of the stand: gap metres behind the barrier, and its front-most part 1.6 m behind any sign base on this
  // side (a distance board's panel reaches about 1.5 m to each side of its post)
  let off=0;for(let s=d0-10;s<=d1+10;s+=DS){const i=crIdx(s);off=Math.max(off,side>0?WL[i]:WR[i])}off+=K.gap;
  const near=[];X.posts.forEach(p=>{const dd=Math.abs(wrapS(p[2]*DS-dm+TL/2)-TL/2);if(dd>dh+want*0.6+10)return;near.push(p);if(p[3]*side>0&&dd<=dh+10)off=Math.max(off,Math.abs(p[3])+1.6-vF)});
  const st=[],q={};for(let s=a0;s<=a1+0.01;s+=4){at(s,side*off,q);const ox=side*Math.cos(q.h),oz=-side*Math.sin(q.h);st.push({s,x:q.x,z:q.z,ox,oz,i:q.i})}
  const ok=st.map(P=>{if(o.straight&&Math.abs(KS[P.i])>1/220)return false;
    for(const v of vs){const x=P.x+P.ox*v,z=P.z+P.oz*v;if(!crTrackClear(x,z,P.i)||!crPitClear(x,z,X.pz)||crFp(x,z,5,false))return false;
      for(let t=0;t<X.tris.length;t++)if(crInTri(x,z,X.tris[t]))return false}
    return true});
  // posts and sign bases inside the footprint
  near.forEach(p=>{let bk=-1,bd=1e9;st.forEach((P,k)=>{const d=(p[0]-P.x)**2+(p[1]-P.z)**2;if(d<bd){bd=d;bk=k}});if(bd>50*50)return;const P=st[bk],v=(p[0]-P.x)*P.ox+(p[1]-P.z)*P.oz;
    if(v>vF-1.5&&v<depth+2)for(let k=bk-2;k<=bk+2;k++)if(k>=0&&k<st.length)ok[k]=false});
  // the clear run that covers most of the wanted stretch
  let best=null;for(let k=0;k<st.length;){if(!ok[k]){k++;continue}let e=k;while(e+1<st.length&&ok[e+1])e++;
    const ov=Math.min(st[e].s,d1)-Math.max(st[k].s,d0),sc=ov+(st[e].s-st[k].s)*0.05;if(!best||sc>best.sc)best={k,e,sc};k=e+1}
  if(!best||best.e-best.k<2)return null;
  const run=st.slice(best.k,best.e+1);let u=0;run.forEach((P,k)=>{if(k)u+=Math.hypot(P.x-run[k-1].x,P.z-run[k-1].z);P.u=u});
  const runL=u,len=Math.min(runL,want,K.max);if(len<(o.min||K.min))return null;
  // centre on the wanted stretch, inside the clear run
  let cu=0;{let bd=1e9;run.forEach(P=>{const d=Math.abs(wrapS(P.s-(d0+d1)/2+TL/2)-TL/2);if(d<bd){bd=d;cu=P.u}})}
  const U0=clamp(cu-len/2,0,runL-len),U1=U0+len;
  const S={kind:o.kind,K,side,off,c:o.c,core:!!o.core,label:o.label,depth,vF:K.street?-0.02:vF,L:len,vMin:vF-1,vMax:depth+3,vTree:-(off-(side>0?WL[run[0].i]:WR[run[0].i]))};
  S.poly=crCut(run,U0,U1);crStations(S);return S}
// the part of a station polyline between arc lengths U0 and U1, re-based to start at 0
function crCut(run,U0,U1){const lerpP=(a,b,t)=>({u:lerp(a.u,b.u,t),x:lerp(a.x,b.x,t),z:lerp(a.z,b.z,t),ox:lerp(a.ox,b.ox,t),oz:lerp(a.oz,b.oz,t)});
  const at=U=>{let k=0;while(k<run.length-2&&run[k+1].u<U)k++;const a=run[k],b=run[k+1];return lerpP(a,b,clamp((U-a.u)/Math.max(1e-6,b.u-a.u),0,1))};
  const out=[at(U0)];run.forEach(P=>{if(P.u>U0+0.5&&P.u<U1-0.5)out.push(lerpP(P,P,0))});out.push(at(U1));out.forEach(P=>{P.u-=U0;const l=Math.hypot(P.ox,P.oz)||1;P.ox/=l;P.oz/=l});return out}
// final stations: stairs at both ends of a seated stand, ~19 m bays with a 1.2 m aisle between them, at most 5 m apart;
// base height per station (no row ever closer than 0.6 m to the ground under it, smoothed along the stand)
function crStations(S){const K=S.K,poly=S.poly,L=S.L,seated=!!K.rows;
  const pAt=u=>{let k=0;while(k<poly.length-2&&poly[k+1].u<u)k++;const a=poly[k],b=poly[k+1],t=clamp((u-a.u)/Math.max(1e-6,b.u-a.u),0,1);
    let ox=lerp(a.ox,b.ox,t),oz=lerp(a.oz,b.oz,t);const l=Math.hypot(ox,oz)||1;ox/=l;oz/=l;return {u,x:lerp(a.x,b.x,t),z:lerp(a.z,b.z,t),ox,oz,tx:-S.side*oz,tz:S.side*ox}};
  const us=[],ty=[],push=(u,t)=>{us.push(u);ty.push(t)},e0=seated?1.6:0,e1=seated?L-1.6:L;S.bays=[];
  if(seated)push(0,'stair');
  const nb=Math.max(1,Math.round((e1-e0)/19)),bl=(e1-e0)/nb;
  for(let b=0;b<nb;b++){let u=e0+b*bl;const e=u+bl,k0=us.length;if(seated&&b>0){push(u,'aisle');u+=1.2}
    const n=Math.max(1,Math.ceil((e-u)/5));for(let q=0;q<n;q++)push(u+q*(e-u)/n,'seat');S.bays.push({k0,k1:us.length})}
  if(seated)push(e1,'stair');push(L,'end');
  S.st=us.map((u,k)=>Object.assign(pAt(u),{t:ty[k]}));const st=S.st,n=st.length;
  st.forEach((P,k)=>{P.half=Math.max(k>0?P.u-st[k-1].u:0,k<n-1?st[k+1].u-P.u:0)/2+0.4});
  const g=(P,v)=>meshGroundY(P.x+P.ox*v,P.z+P.oz*v);let rq;
  if(seated)rq=st.map(P=>{let r=g(P,0);for(let q=0;q<K.rows;q++)r=Math.max(r,g(P,(q+0.5)*K.rowD)+0.6-(K.hb+q*K.rise));return Math.max(r,g(P,S.depth+0.4)+0.4-(K.hb+(K.rows-1)*K.rise))});
  else rq=st.map(P=>Math.max(g(P,0.3),g(P,-1)));
  const mx=rq.map((_,k)=>{let m=-1e9;for(let q=-2;q<=2;q++)m=Math.max(m,rq[clamp(k+q,0,n-1)]);return m});
  st.forEach((P,k)=>{let s=0;for(let q=-2;q<=2;q++)s+=mx[clamp(k+q,0,n-1)];P.y=s/5})}
function crRegister(S){const C=CROWD;S.st.forEach((P,k)=>{const key=Math.floor(P.x/20)+','+Math.floor(P.z/20);let l=C.hash.get(key);if(!l)C.hash.set(key,l=[]);l.push(S.id,k)})}

/* ---- geometry ---- */
function crGeo(){return {p:[],n:[],c:[],u:[],i:[],v:0}}
// one quad; it is turned to face f (its normal points to the same side as f). uv: four [u,v] pairs or one for all
function crQuad(g,a,b,c,d,col,f,uv){let ux=b[0]-a[0],uy=b[1]-a[1],uz=b[2]-a[2],vx=d[0]-a[0],vy=d[1]-a[1],vz=d[2]-a[2];
  let nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;const l=Math.hypot(nx,ny,nz);if(l<1e-9)return;nx/=l;ny/=l;nz/=l;
  let q=[a,b,c,d],t=Array.isArray(uv&&uv[0])?uv:[uv||[0.5,0.2],uv||[0.5,0.2],uv||[0.5,0.2],uv||[0.5,0.2]];
  if(nx*f[0]+ny*f[1]+nz*f[2]<0){q=[a,d,c,b];t=[t[0],t[3],t[2],t[1]];nx=-nx;ny=-ny;nz=-nz}
  for(let k=0;k<4;k++){g.p.push(q[k][0],q[k][1],q[k][2]);g.n.push(nx,ny,nz);if(col)g.c.push(col[0],col[1],col[2]);g.u.push(t[k][0],t[k][1])}
  const v=g.v;g.i.push(v,v+1,v+2,v,v+2,v+3);g.v+=4}
// a square bar between two points (four sides, no caps)
function crBar(g,p0,p1,w,col){const ax=p1[0]-p0[0],ay=p1[1]-p0[1],az=p1[2]-p0[2],l=Math.hypot(ax,ay,az);if(l<1e-6)return;
  const r=Math.abs(ay)/l>0.9?[1,0,0]:[0,1,0];let s=[ay*r[2]-az*r[1],az*r[0]-ax*r[2],ax*r[1]-ay*r[0]];const sl=Math.hypot(s[0],s[1],s[2]);s=[s[0]/sl,s[1]/sl,s[2]/sl];
  const t=[(ay*s[2]-az*s[1])/l,(az*s[0]-ax*s[2])/l,(ax*s[1]-ay*s[0])/l],h=w/2;
  const C=(p,a,b)=>[p[0]+(s[0]*a+t[0]*b)*h,p[1]+(s[1]*a+t[1]*b)*h,p[2]+(s[2]*a+t[2]*b)*h];
  // the face whose normal is a*s + b*t has its corners at (a,b) +/- (-b,a)
  for(const [a,b] of [[1,0],[0,1],[-1,0],[0,-1]])crQuad(g,C(p0,a-b,b+a),C(p1,a-b,b+a),C(p1,a+b,b-a),C(p0,a+b,b-a),col,[s[0]*a+t[0]*b,s[1]*a+t[1]*b,s[2]*a+t[2]*b])}
function crMesh(g,mat,extra){const geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.Float32BufferAttribute(g.p,3));
  if(g.n.length)geo.setAttribute('normal',new THREE.Float32BufferAttribute(g.n,3));
  if(g.c.length)geo.setAttribute('color',new THREE.Float32BufferAttribute(g.c,3));if(g.u.length)geo.setAttribute('uv',new THREE.Float32BufferAttribute(g.u,2));
  if(extra)for(const k in extra)geo.setAttribute(k,new THREE.Float32BufferAttribute(extra[k][0],extra[k][1]));
  geo.setIndex(g.i);if(!g.n.length)geo.computeVertexNormals();geo.computeBoundingSphere();const m=new THREE.Mesh(geo,mat);m.userData.crowd=1;m.userData.core=g.core==null?g.i.length:g.core;return m}

/* ---- spectators: one low-poly figure, seated (position) or standing (aAlt); parts: 0 legs, 1 body, 2 head, 7 hair,
   3 left arm, 4 right arm; the flag (separate mesh, only for flag holders): 4 pole, 5 / 6 cloth in the two colours ---- */
function crFigure(flag){const p=[],n=[],c=[],alt=[],part=[],w=[],idx=[];let v=0;
  const face=(cs,as,nn,pt,col,ws)=>{const e1=[cs[1][0]-cs[0][0],cs[1][1]-cs[0][1],cs[1][2]-cs[0][2]],e2=[cs[3][0]-cs[0][0],cs[3][1]-cs[0][1],cs[3][2]-cs[0][2]];
    const cr=[e1[1]*e2[2]-e1[2]*e2[1],e1[2]*e2[0]-e1[0]*e2[2],e1[0]*e2[1]-e1[1]*e2[0]];let o=[0,1,2,3];if(cr[0]*nn[0]+cr[1]*nn[1]+cr[2]*nn[2]<0)o=[0,3,2,1];
    o.forEach(k=>{p.push(...cs[k]);alt.push(...as[k]);n.push(...nn);c.push(...col);part.push(pt);w.push(ws?ws[k]:0)});idx.push(v,v+1,v+2,v,v+2,v+3);v+=4};
  // box: seated bounds a, standing bounds b ([x0,x1,y0,y1,z0,z1]); faces: f front (+z, towards the track), k back,
  // l left (+x), r right, t top, d bottom; part of the top face can differ (hair)
  const box=(a,b,pt,col,faces,topPt,topCol)=>{const cn=(B,ix,iy,iz)=>[B[ix],B[2+iy],B[4+iz]];
    const F={f:[[0,0,1],[1,0,1],[1,1,1],[0,1,1],[0,0,1]],k:[[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,-1]],l:[[1,0,0],[1,0,1],[1,1,1],[1,1,0],[1,0,0]],r:[[0,0,0],[0,0,1],[0,1,1],[0,1,0],[-1,0,0]],t:[[0,1,0],[1,1,0],[1,1,1],[0,1,1],[0,1,0]],d:[[0,0,0],[1,0,0],[1,0,1],[0,0,1],[0,-1,0]]};
    faces.split('').forEach(fk=>{const q=F[fk];face(q.slice(0,4).map(e=>cn(a,...e)),q.slice(0,4).map(e=>cn(b,...e)),q[4],fk==='t'&&topPt!=null?topPt:pt,fk==='t'&&topCol?topCol:col)})};
  const up=(B,dy)=>[B[0],B[1],B[2]+dy,B[3]+dy,B[4],B[5]],W=[1,1,1];
  if(!flag){box([-0.17,0.17,0,0.46,-0.05,0.4],[-0.17,0.17,0,0.88,-0.1,0.12],0,W,'fklrt');
    const body=[-0.21,0.21,0.44,1.02,-0.13,0.13];box(body,up(body,0.42),1,W,'fklrt');
    const head=[-0.11,0.11,1.04,1.3,-0.11,0.11];box(head,up(head,0.42),2,W,'fklrt',7,W);
    const la=[0.21,0.31,0.46,1.0,-0.06,0.06],ra=[-0.31,-0.21,0.46,1.0,-0.06,0.06];box(la,up(la,0.42),3,W,'fklrd');box(ra,up(ra,0.42),4,W,'fklrd')}
  else{const pole=[-0.285,-0.255,-0.75,0.6,-0.015,0.015];box(pole,up(pole,0.42),4,[0.8,0.8,0.8],'fklr');
    for(let h=0;h<2;h++){const y0=h?-0.75:-0.51,y1=h?-0.51:-0.27;for(let k=0;k<4;k++){const x0=-0.27+k*0.18,x1=x0+0.18,w0=k/4,w1=(k+1)/4;
      const cs=[[x0,y0,0],[x1,y0,0],[x1,y1,0],[x0,y1,0]];face(cs,cs.map(q=>[q[0],q[1]+0.42,q[2]]),[0,0,1],5+h,W,[w0,w1,w1,w0])}}}
  const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(p,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(n,3));
  g.setAttribute('color',new THREE.Float32BufferAttribute(c,3));g.setAttribute('aAlt',new THREE.Float32BufferAttribute(alt,3));g.setAttribute('aPart',new THREE.Float32BufferAttribute(part,1));
  if(flag)g.setAttribute('aW',new THREE.Float32BufferAttribute(w,1));g.setIndex(idx);return g}
// the vertex shader: pose (seated -> standing), arms (waving, holding a flag up), sway, then the figure's own place
const CR_GLSL_HEAD=`attribute vec4 aPos;attribute vec4 aInf;attribute vec3 aCol;attribute vec3 aAlt;attribute float aPart;
#ifdef CR_FLAG
attribute vec3 aCol2;attribute float aW;
#endif
uniform float uT;uniform float uEv;uniform float uLv;uniform vec4 uEx[16];`;
const CR_GLSL_COLOR=`#ifdef CR_FLAG
vColor=aPart>5.5?aCol2:(aPart>4.5?aCol:color);
#else
float crH=fract(sin(aInf.x*91.7)*4375.85);
vColor=color;
if(aPart<0.5)vColor*=mix(vec3(0.78,0.8,0.86),vec3(0.2,0.25,0.42),fract(crH*7.3));
else if(aPart<1.5||(aPart>2.5&&aPart<4.5))vColor*=aCol;
else if(aPart<2.5)vColor*=mix(vec3(0.86,0.6,0.44),vec3(0.2,0.11,0.07),crH*crH);
else vColor*=mix(vec3(0.05,0.035,0.025),vec3(0.62,0.45,0.2),step(0.8,fract(crH*13.1)));
#endif`;
const CR_GLSL_MOVE=`float crPh=aInf.x;float crHold=mod(aInf.y,2.0);
int crSl=int(aInf.w+0.5);int crQ=crSl/4;vec4 crE4=uEx[crQ];int crR=crSl-crQ*4;
float crEx=crR==0?crE4.x:(crR==1?crE4.y:(crR==2?crE4.z:crE4.w));
float crSt=step(1.5,aInf.y),crWv=0.0;
if(uLv>0.5)crSt=max(crSt,smoothstep(aInf.z*0.7,aInf.z*0.7+0.25,crEx));
if(uLv>1.5){crWv=max(smoothstep(0.55,0.9,crEx)*step(aInf.z,0.75),uEv*step(aInf.z,1.15));crSt=max(crSt,uEv*step(aInf.z,1.0));}
vec3 crP=mix(position,aAlt,crSt);
vec3 objectNormal=normal;
if(aPart>2.5&&aPart<6.5){float sd=aPart>3.5?-1.0:1.0;vec3 pv=vec3(0.26*sd,1.0+0.42*crSt,0.0);float hold=aPart>3.5?crHold:0.0;
  float th=sd*(mix(0.12,2.5,max(hold,crWv))+crWv*0.5*sin(uT*7.0+crPh+sd)+hold*0.12*sin(uT*1.3+crPh)*step(0.5,uLv));
  vec3 q=crP-pv;
#ifdef CR_FLAG
  if(aPart>4.5)q.z+=sin(uT*9.0-aW*3.0+crPh)*0.13*aW*step(1.5,uLv);
#endif
  float c=cos(th),s=sin(th);crP=pv+vec3(q.x*c-q.y*s,q.x*s+q.y*c,q.z);
  objectNormal=vec3(objectNormal.x*c-objectNormal.y*s,objectNormal.x*s+objectNormal.y*c,objectNormal.z);}
if(uLv>0.5&&aPart>0.5)crP.x+=(crP.y-0.45)*0.05*sin(uT*1.7+crPh);
crP.y+=abs(sin(uT*6.0+crPh))*0.07*crWv;
float crC=cos(aPos.w),crS=sin(aPos.w);
crP=vec3(crP.x*crC+crP.z*crS,crP.y,-crP.x*crS+crP.z*crC)+aPos.xyz;
objectNormal=vec3(objectNormal.x*crC+objectNormal.z*crS,objectNormal.y,-objectNormal.x*crS+objectNormal.z*crC);`;
function crFigureMat(flag){const m=new THREE.MeshLambertMaterial({vertexColors:true,side:flag?THREE.DoubleSide:THREE.FrontSide});
  m.onBeforeCompile=sh=>{Object.assign(sh.uniforms,{uT:CRU.uT,uEv:CRU.uEv,uLv:CRU.uLv,uEx:CRU.uEx});
    sh.vertexShader=sh.vertexShader.replace('#include <common>',(flag?'#define CR_FLAG\n':'')+'#include <common>\n'+CR_GLSL_HEAD).replace('#include <color_vertex>',CR_GLSL_COLOR)
      .replace('#include <beginnormal_vertex>',CR_GLSL_MOVE).replace('#include <begin_vertex>','vec3 transformed=crP;')};
  m.customProgramCacheKey=()=>flag?'crowd-flag-1':'crowd-people-1';return m}
function crCardMat(map){const m=new THREE.MeshLambertMaterial({map,alphaTest:0.45});
  m.onBeforeCompile=sh=>{sh.uniforms.uT=CRU.uT;sh.uniforms.uEv=CRU.uEv;
    sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\nattribute float aHide;attribute float aB;uniform float uT;uniform float uEv;')
      .replace('#include <begin_vertex>','vec3 transformed=position;transformed.y+=uEv*max(0.0,sin(uT*7.0+aB))*0.16;if(aHide>0.5)transformed=vec3(0.0);')};
  m.customProgramCacheKey=()=>'crowd-card-1';return m}
function crPoleFlagMat(){const m=new THREE.MeshLambertMaterial({vertexColors:true,side:THREE.DoubleSide});
  m.onBeforeCompile=sh=>{sh.uniforms.uT=CRU.uT;sh.uniforms.uLv=CRU.uLv;
    sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\nattribute float aW;attribute vec3 aN;attribute float aPh;uniform float uT;uniform float uLv;')
      .replace('#include <begin_vertex>','vec3 transformed=position;if(uLv>1.5)transformed+=aN*(sin(uT*4.5-aW*3.2+aPh)*0.22*aW);')};
  m.customProgramCacheKey=()=>'crowd-poleflag-1';return m}
function crInstGeo(base,cap,flag){const g=new THREE.InstancedBufferGeometry();g.setIndex(base.index);for(const k in base.attributes)g.setAttribute(k,base.attributes[k]);
  const mk=n=>{const a=new THREE.InstancedBufferAttribute(new Float32Array(cap*n),n);a.setUsage(THREE.DynamicDrawUsage);return a};
  g.setAttribute('aPos',mk(4));g.setAttribute('aCol',mk(3));g.setAttribute('aInf',mk(4));if(flag)g.setAttribute('aCol2',mk(3));g.instanceCount=0;return g}
const CR_CAP=4200,CR_FCAP=900;

/* ---- build (after the scene's static merge; everything goes into one group released with the track) ---- */
function crowdBuild(G){const C=CROWD;if(!C||!C.stands.length)return;const def=C.def,tx=crTextures();
  const B={s:crGeo(),sp:crGeo(),f:crGeo(),cd:crGeo(),scr:crGeo(),pf:crGeo(),b:crGeo(),hide:[],cb:[],pw:[],pn:[],pph:[],
    pos:[],col:[],inf:[],fpos:[],fcol:[],fcol2:[],finf:[],bays:[]};
  const seatHex=CR_SEAT_TRK[def.id]||CR_SEAT[def.theme]||'#2f6db3',orange=def.id==='nl-1948';
  C.stands.forEach((S,si)=>{if(si===C.nCore)['s','sp','f','cd','scr','pf','b'].forEach(k=>B[k].core=B[k].i.length);
    // seat colour of each bay: the theme colour, about one bay in four a team's colour
    S.bayTeam=S.bays.map(()=>Math.random()<0.27?Math.random()*TEAMS.length|0:-1);
    if(S.K.rows)crBuildSeated(S,B,seatHex,orange);else if(S.K.levels)crBuildBalcony(S,B,orange);else crBuildBank(S,B,orange)});
  ['s','sp','f','cd','scr','pf','b'].forEach(k=>{if(B[k].core==null)B[k].core=B[k].i.length});
  const grp=new THREE.Group();grp.name='crowd';C.group=grp;
  const add=m=>{if(m.geometry.index&&m.geometry.index.count){grp.add(m);return m}m.geometry.dispose();return null};
  C.mS=add(crMesh(B.s,new THREE.MeshLambertMaterial({map:tx.seat,vertexColors:true})));
  C.mSp=add(crMesh(B.sp,new THREE.MeshLambertMaterial({map:tx.spon})));
  C.mF=add(crMesh(B.f,new THREE.MeshBasicMaterial({map:texFence,transparent:true,depthWrite:false,side:THREE.DoubleSide})));
  {const m=crMesh(B.cd,crCardMat(tx.crowd),{aHide:[B.hide,1],aB:[B.cb,1]});C.mCd=add(m);if(C.mCd)C.hideAttr=m.geometry.attributes.aHide}
  {const m=crMesh(B.pf,crPoleFlagMat(),{aW:[B.pw,1],aN:[B.pn,3],aPh:[B.pph,1]});C.mPf=add(m)}
  if(B.b.i.length){const m=crMesh(B.b,G.userData.groundMat);m.userData.shared=1;C.mB=add(m)}
  // the big screen: a canvas showing the running order and laps (updated now and then)
  if(B.scr.i.length){const cv=document.createElement('canvas');cv.width=512;cv.height=288;C.scrCtx=cv.getContext('2d');const t=new THREE.CanvasTexture(cv);t.encoding=THREE.sRGBEncoding;
    C.scrTex=t;C.mScr=add(crMesh(B.scr,new THREE.MeshBasicMaterial({map:t})));crScreenDraw(true)}
  // spectators and flags near the camera: instanced, refilled from the bays in reach (crSelect)
  C.allPos=new Float32Array(B.pos);C.allCol=new Float32Array(B.col);C.allInf=new Float32Array(B.inf);
  C.allFPos=new Float32Array(B.fpos);C.allFCol=new Float32Array(B.fcol);C.allFCol2=new Float32Array(B.fcol2);C.allFInf=new Float32Array(B.finf);
  {const base=crFigure(false),g=crInstGeo(base,CR_CAP,false),m=new THREE.Mesh(g,crFigureMat(false));base.dispose();m.frustumCulled=false;m.visible=false;m.userData.crowd=1;grp.add(m);C.mP=m}
  {const base=crFigure(true),g=crInstGeo(base,CR_FCAP,true),m=new THREE.Mesh(g,crFigureMat(true));base.dispose();m.frustumCulled=false;m.visible=false;m.userData.crowd=1;grp.add(m);C.mFl=m}
  C.bays=B.bays;C.sel=[];C.selKey='';C.selT=0;C.evT=0;C.env=0;C.evCool=0;C.near=0;C.sndT=0;C.ordT=0;C.lead=null;C.pp=-1;C.scrT=0;C.scrRace=false;
  C.people=C.allPos.length/4;C.flags=C.allFPos.length/4;
  G.add(grp);crowdGfx()}
// a bay of people: every one has a place (x, y, z, heading), a shirt colour, and [phase, flag holder (+2 = always
// standing), how easily they get up, near-bay slot]
function crBayStart(B,S,x,y,z,fx,fz,al){const b={x,y,z,fx,fz,al,half:Math.max(al,S.depth*0.5)+2,p0:B.pos.length/4,f0:B.fpos.length/4,c0:B.hide.length,big:S.kind==='main'||S.kind==='mainS'?1:S.kind==='big'?0.85:0.6,core:S.core,ex:0,near:false};B.bays.push(b);return b}
function crBayEnd(B,b){b.p1=B.pos.length/4;b.f1=B.fpos.length/4;b.c1=B.hide.length;b.np=b.p1-b.p0;b.nf=b.f1-b.f0}
function crPerson(B,x,y,z,h,team,standing,holdP,orange){const t=team>=0?TEAMS[team]:null;const r=Math.random();
  const hex=orange&&r<0.4?'#f07a12':t&&r<0.55?t.base:r<0.75?TEAMS[Math.random()*TEAMS.length|0].base:CR_SHIRT[Math.random()*CR_SHIRT.length|0];
  const hold=Math.random()<holdP,ph=Math.random()*6.283;B.pos.push(x,y,z,h);B.col.push(...crLin(hex));B.inf.push(ph,(hold?1:0)+(standing?2:0),Math.random()*1.3,0);
  if(hold){const ft=t||TEAMS[Math.random()*TEAMS.length|0];B.fpos.push(x,y,z,h);B.fcol.push(...crLin(ft.base));B.fcol2.push(...crLin(ft.acc));B.finf.push(ph,1+(standing?2:0),0,0)}}
// a vertical crowd card (one row of a segment) between stations A and B, v metres out, bottom y0a / y0b, band 0..3
function crCard(B,A,Bq,v,y0a,y0b,band,uo,f){const H=1.7,pa=[A.x+A.ox*v,y0a,A.z+A.oz*v],pb=[Bq.x+Bq.ox*v,y0b,Bq.z+Bq.oz*v],u0=(A.u+uo)/6,u1=(Bq.u+uo)/6,v0=1-(band+1)/4+0.004,v1=1-band/4-0.004;
  crQuad(B.cd,pa,pb,[pb[0],y0b+H,pb[2]],[pa[0],y0a+H,pa[2]],null,f,[[u0,v0],[u1,v0],[u1,v1],[u0,v1]]);const ph=Math.random()*6.283;for(let k=0;k<4;k++){B.hide.push(0);B.cb.push(ph)}}
const crBand=fill=>fill>=0.86?0:fill>=0.76?1:fill>=0.64?2:3;
// a pole flag: pole from the ground point up h metres, a cloth 1.7 x 1.05 along the direction (dx, dz)
function crPoleFlag(B,x,y,z,dx,dz,h,c1,c2){const g=B.pf,v0=g.v;crBar(g,[x,y-0.3,z],[x,y+h,z],0.12,crLin('#c9ced3'));for(let k=g.v-v0;k>0;k--){B.pw.push(0);B.pn.push(0,0,0);B.pph.push(0)}
  const nx=-dz,nz=dx,ph=Math.random()*6.283;for(let s=0;s<4;s++)for(let r=0;r<2;r++){const a0=0.12+s*0.425,a1=a0+0.425,y0=y+h-0.05-(r+1)*0.52,y1=y0+0.52,col=crLin(r?c2:c1),vb=g.v;
    crQuad(g,[x+dx*a0,y0,z+dz*a0],[x+dx*a1,y0,z+dz*a1],[x+dx*a1,y1,z+dz*a1],[x+dx*a0,y1,z+dz*a0],col,[nx,0,nz]);
    const wq=g.p.length/3-vb;for(let k=0;k<wq;k++){const px=g.p[(vb+k)*3]-x,pz=g.p[(vb+k)*3+2]-z;B.pw.push(Math.hypot(px,pz)/1.82);B.pn.push(nx,0,nz);B.pph.push(ph)}}}
// a seated grandstand: front wall, tiers with coloured seats, aisles, back wall and back panel, side walls, stairs at
// both ends, steel columns and bracing, catch fence, sponsor boards; the main stand also a roof, masts and the screen
function crBuildSeated(S,B,seatHex,orange){const K=S.K,st=S.st,R=K.rows,D=K.rowD,RS=K.rise,HB=K.hb,depth=S.depth,Htop=HB+(R-1)*RS,n=st.length;
  const g=B.s,P=(k,v,h)=>[st[k].x+st[k].ox*v,st[k].y+h,st[k].z+st[k].oz*v],Pa=(k,v,y)=>[st[k].x+st[k].ox*v,y,st[k].z+st[k].oz*v];
  const gnd=(k,v)=>meshGroundY(st[k].x+st[k].ox*v,st[k].z+st[k].oz*v),gmid=(k,v)=>{const a=st[k],b=st[k+1];return meshGroundY((a.x+b.x)/2+(a.ox+b.ox)/2*v,(a.z+b.z)/2+(a.oz+b.oz)/2*v)};
  const low=(k,v)=>Math.min(gnd(k,v),gnd(k+1,v),gmid(k,v))-0.4;
  const F=k=>[-(st[k].ox+st[k+1].ox),0,-(st[k].oz+st[k+1].oz)],O=k=>[st[k].ox+st[k+1].ox,0,st[k].oz+st[k+1].oz],UP=[0,1,0],DN=[0,-1,0];
  const cTread=crLin('#a9adb1'),cRiser=crLin('#80868c'),cFront=crLin('#c9ccd0'),cBack=crLin('#59616b'),cSteel=crLin('#6f7a86'),cAisle=crLin('#c4c7ca'),cPanel=crLin(S.kind==='main'||S.kind==='mainS'?'#1d2733':'#2b3440'),cRoof=crLin('#e4e7ea'),cRoofU=crLin('#8f979f'),cRail=crLin('#d5d9dd');
  const seatCol=S.bayTeam.map(t=>crLin(t>=0?TEAMS[t].base:seatHex)),bayOf=k=>{for(let b=0;b<S.bays.length;b++)if(k>=S.bays[b].k0&&k<S.bays[b].k1)return b;return 0};
  const roof=!!K.roof,BP=roof?4.8:1.8,roofB=Htop+BP,roofF=roofB+1.1,vR0=depth+0.5,vR1=depth*0.3;
  for(let k=0;k<n-1;k++){const t=st[k].t,f=F(k),o=O(k);
    // catch fence in front (a separate see-through mesh) or on top of the front wall (street stands)
    {const u0=st[k].u/1.3,u1=st[k+1].u/1.3;if(K.street)crQuad(B.f,P(k,-0.02,HB+0.95),P(k+1,-0.02,HB+0.95),P(k+1,-0.02,HB+3.2),P(k,-0.02,HB+3.2),null,f,[[u0,0],[u1,0],[u1,1.75],[u0,1.75]]);
      else{const ga=gnd(k,S.vF),gb=gnd(k+1,S.vF);crQuad(B.f,Pa(k,S.vF,ga-0.2),Pa(k+1,S.vF,gb-0.2),Pa(k+1,S.vF,gb+4.6),Pa(k,S.vF,ga+4.6),null,f,[[u0,0],[u1,0],[u1,3.75],[u0,3.75]])}}
    if(t==='stair'){crStair(S,B,k,k===0?-1:1,Htop);continue}
    // front wall up to the first row, with a parapet above it
    crQuad(g,Pa(k,0,low(k,0)),Pa(k+1,0,low(k,0)),P(k+1,0,HB+0.95),P(k,0,HB+0.95),cFront,f);
    crQuad(g,P(k,0,HB+0.95),P(k+1,0,HB+0.95),P(k+1,0.18,HB+0.95),P(k,0.18,HB+0.95),cRail,UP);crQuad(g,P(k,0.18,HB),P(k+1,0.18,HB),P(k+1,0.18,HB+0.95),P(k,0.18,HB+0.95),cRail,o);
    for(let r=0;r<R;r++){const va=r*D,vb=va+D,h=HB+r*RS;
      crQuad(g,P(k,va,h),P(k+1,va,h),P(k+1,vb,h),P(k,vb,h),t==='aisle'?cAisle:cTread,UP);
      if(r>0)crQuad(g,P(k,va,h-RS),P(k+1,va,h-RS),P(k+1,va,h),P(k,va,h),t==='aisle'?cTread:cRiser,f);
      if(t==='seat'){const col=seatCol[bayOf(k)],u0=st[k].u/0.55,u1=st[k+1].u/0.55;
        crQuad(g,P(k,va+0.3,h),P(k+1,va+0.3,h),P(k+1,va+0.3,h+0.42),P(k,va+0.3,h+0.42),col,f,[[u0,.56],[u1,.56],[u1,.7],[u0,.7]]);
        crQuad(g,P(k,va+0.3,h+0.42),P(k+1,va+0.3,h+0.42),P(k+1,va+0.64,h+0.42),P(k,va+0.64,h+0.42),col,UP,[[u0,.7],[u1,.7],[u1,.8],[u0,.8]]);
        crQuad(g,P(k,va+0.64,h+0.42),P(k+1,va+0.64,h+0.42),P(k+1,va+0.64,h+0.84),P(k,va+0.64,h+0.84),col,f,[[u0,.8],[u1,.8],[u1,.94],[u0,.94]])}}
    // back wall (ground to the top row) and the back panel above the top row
    crQuad(g,Pa(k,depth,low(k,depth)),Pa(k+1,depth,low(k,depth)),P(k+1,depth,roofB),P(k,depth,roofB),cBack,o);
    crQuad(g,P(k,depth,Htop),P(k+1,depth,Htop),P(k+1,depth,roofB),P(k,depth,roofB),cPanel,f);
    if(!roof)crQuad(g,P(k,depth,roofB),P(k+1,depth,roofB),P(k+1,depth+0.25,roofB),P(k,depth+0.25,roofB),cPanel,UP);
    else{const fr=roofF+0.35;crQuad(g,P(k,vR1,fr),P(k+1,vR1,fr),P(k+1,vR0,roofB+0.35),P(k,vR0,roofB+0.35),cRoof,UP);crQuad(g,P(k,vR1,roofF),P(k+1,vR1,roofF),P(k+1,vR0,roofB),P(k,vR0,roofB),cRoofU,DN);
      crQuad(g,P(k,vR1,roofF-1.4),P(k+1,vR1,roofF-1.4),P(k+1,vR1,fr+0.15),P(k,vR1,fr+0.15),cPanel,f);crQuad(g,P(k,vR1,roofF-1.4),P(k+1,vR1,roofF-1.4),P(k+1,vR1+0.3,roofF-1.4),P(k,vR1+0.3,roofF-1.4),cPanel,DN);
      crQuad(g,P(k,vR0,roofB),P(k+1,vR0,roofB),P(k+1,vR0,roofB+0.35),P(k,vR0,roofB+0.35),cPanel,o)}
    // sponsor boards on the front wall (and on the roof's front edge)
    {const gl=Math.max(gnd(k,0),gnd(k+1,0))+0.3,ya=Math.min(st[k].y,st[k+1].y)+HB-0.25;const band=(S.id*3+(k>>1))%8,u0=st[k].u/16,u1=st[k+1].u/16,v0=1-(band+1)/8+0.01,v1=1-band/8-0.01;
      if(ya-gl>0.7)crQuad(B.sp,Pa(k,-0.03,gl),Pa(k+1,-0.03,gl),Pa(k+1,-0.03,ya),Pa(k,-0.03,ya),null,f,[[u0,v0],[u1,v0],[u1,v1],[u0,v1]]);
      if(roof){const b2=(band+3)%8,w0=1-(b2+1)/8+0.01,w1=1-b2/8-0.01;crQuad(B.sp,P(k,vR1-0.03,roofF-1.25),P(k+1,vR1-0.03,roofF-1.25),P(k+1,vR1-0.03,roofF+0.35),P(k,vR1-0.03,roofF+0.35),null,f,[[u0,w0],[u1,w0],[u1,w1],[u0,w1]])}}}
  // side walls where the seats end (next to the stairs)
  [[1,-1],[n-2,1]].forEach(([k,dir])=>{const T=[st[k].tx*dir,0,st[k].tz*dir];for(let r=0;r<R;r++){const va=r*D,vb=va+D,h=HB+r*RS;crQuad(g,Pa(k,va,Math.min(gnd(k,va),gnd(k,vb))-0.4),Pa(k,vb,Math.min(gnd(k,va),gnd(k,vb))-0.4),P(k,vb,h),P(k,va,h),cFront,T)}
    crQuad(g,Pa(k,-0.01,gnd(k,0)-0.4),Pa(k,0.18,gnd(k,0)-0.4),P(k,0.18,HB+0.95),P(k,-0.01,HB+0.95),cFront,T);crQuad(g,P(k,depth-0.01,Htop),P(k,depth+0.01,Htop),P(k,depth+0.01,roofB),P(k,depth-0.01,roofB),cPanel,T)});
  // steel: columns on the back wall at every bay and both ends (up to the roof masts), X bracing between them
  const cols=[1,...S.bays.slice(1).map(b=>b.k0),n-2];
  cols.forEach((k,q)=>{const top=roof?roofB+4.5:roofB+0.2,gk=gnd(k,depth+0.3)-0.3;crBar(g,Pa(k,depth+0.3,gk),P(k,depth+0.3,top),0.45,cSteel);
    if(roof)crBar(g,P(k,depth+0.3,top),P(k,vR1+1.0,roofF+0.4),0.16,cSteel);
    if(q>0){const k0=cols[q-1],g0=gnd(k0,depth+0.45)+0.6,g1=gnd(k,depth+0.45)+0.6;crBar(g,Pa(k0,depth+0.45,g0),P(k,depth+0.45,Htop-0.5),0.16,cSteel);crBar(g,P(k0,depth+0.45,Htop-0.5),Pa(k,depth+0.45,g1),0.16,cSteel)}});
  // fence posts
  if(!K.street)for(let k=0;k<n;k+=2){const gk=gnd(k,S.vF);crBar(g,Pa(k,S.vF,gk-0.3),Pa(k,S.vF,gk+4.7),0.12,cSteel)}
  else for(let k=0;k<n;k+=2)crBar(g,P(k,-0.02,HB+0.95),P(k,-0.02,HB+3.25),0.08,cSteel);
  // the big screen(s) on the roof's front edge, facing the track, and flags along the roof's back
  if(roof){const scr=S.L>=230?[0.27,0.73]:[0.5];scr.forEach(fu=>{let kc=0,bd=1e9;st.forEach((q,k)=>{const d=Math.abs(q.u-S.L*fu);if(d<bd){bd=d;kc=k}});const q=st[kc],f=[-q.ox,0,-q.oz];
      const base=q.y+roofF+0.35,E=(m,v,y)=>[q.x+q.ox*v+q.tx*m,y,q.z+q.oz*v+q.tz*m],va=vR1+1.0,vb=vR1+1.8,y0=base+0.5,y1=base+9.6;
      // frame (a dark box) on two legs, the picture in front of it
      crQuad(g,E(-8,va,y0),E(8,va,y0),E(8,va,y1),E(-8,va,y1),cPanel,f);crQuad(g,E(-8,vb,y0),E(8,vb,y0),E(8,vb,y1),E(-8,vb,y1),cPanel,[-f[0],0,-f[2]]);
      crQuad(g,E(-8,va,y1),E(8,va,y1),E(8,vb,y1),E(-8,vb,y1),cPanel,UP);crQuad(g,E(-8,va,y0),E(8,va,y0),E(8,vb,y0),E(-8,vb,y0),cPanel,DN);
      crQuad(g,E(-8,va,y0),E(-8,vb,y0),E(-8,vb,y1),E(-8,va,y1),cPanel,[-q.tx,0,-q.tz]);crQuad(g,E(8,va,y0),E(8,vb,y0),E(8,vb,y1),E(8,va,y1),cPanel,[q.tx,0,q.tz]);
      [-5,5].forEach(m=>crBar(g,E(m,vR1+1.4,base-0.2),E(m,vR1+1.4,y0+0.1),0.3,cSteel));
      crQuad(B.scr,E(-7.6,va-0.03,base+0.9),E(7.6,va-0.03,base+0.9),E(7.6,va-0.03,base+9.2),E(-7.6,va-0.03,base+9.2),null,f,[[0,0],[1,0],[1,1],[0,1]])});
    for(let k=2;k<n-2;k+=5){const q=st[k],y=q.y+roofB+0.35,x=q.x+q.ox*(vR0-0.6),z=q.z+q.oz*(vR0-0.6),t=TEAMS[(k/5|0)%TEAMS.length];crPoleFlag(B,x,y+0.3,z,q.tx,q.tz,4.2,t.base,t.acc)}}
  else if(S.kind==='big')for(let k=2;k<n-2;k+=6){const q=st[k],t=TEAMS[(k/6|0)%TEAMS.length];crPoleFlag(B,q.x+q.ox*(depth+0.12),q.y+roofB,q.z+q.oz*(depth+0.12),q.tx,q.tz,3.6,t.base,t.acc)}
  // people and far cards, bay by bay
  const hold=S.kind==='main'||S.kind==='mainS'?0.05:0.04;
  S.bays.forEach((bd,bi)=>{const ka=bd.k0,kb=Math.min(bd.k1,n-1),qa=st[ka],qb=st[kb],mid=st[Math.floor((ka+kb)/2)];
    const bay=crBayStart(B,S,mid.x+mid.ox*depth*0.5,mid.y+HB+R*RS*0.5,mid.z+mid.oz*depth*0.5,mid.x,mid.z,(qb.u-qa.u)/2);
    for(let k=ka;k<kb;k++){if(st[k].t!=='seat')continue;const A=st[k],Bq=st[k+1],len=Bq.u-A.u,m=Math.max(1,Math.round(len/0.55)),f=F(k);
      for(let r=0;r<R;r++){const v=r*D+0.48,h=HB+r*RS,fill=clamp(K.fill+0.06-0.12*r/R,0.55,0.95);
        for(let q=0;q<m;q++){if(Math.random()>fill)continue;const t=(q+0.5)/m,ox=lerp(A.ox,Bq.ox,t),oz=lerp(A.oz,Bq.oz,t);
          crPerson(B,lerp(A.x,Bq.x,t)+ox*v,lerp(A.y,Bq.y,t)+h,lerp(A.z,Bq.z,t)+oz*v,Math.atan2(-ox,-oz)+(Math.random()-0.5)*0.2,S.bayTeam[bi],false,hold,orange)}
        crCard(B,A,Bq,v,A.y+h-0.05,Bq.y+h-0.05,crBand(fill),r*1.37,f)}}
    crBayEnd(B,bay)})}
// a stair flight at one end (dir -1 start, +1 end): from the ground in front up to the top row, with a stringer,
// supports and a railing on the outer side
function crStair(S,B,k,dir,Htop){const st=S.st,g=B.s,a=st[k],b=st[k+1],yS=(a.y+b.y)/2,depth=S.depth;
  const gnd=(q,v)=>meshGroundY(q.x+q.ox*v,q.z+q.oz*v),Pa=(q,v,y)=>[q.x+q.ox*v,y,q.z+q.oz*v],F=[-(a.ox+b.ox),0,-(a.oz+b.oz)],UP=[0,1,0];
  const v0=-0.6,v1=depth,yb=Math.min(gnd(a,v0),gnd(b,v0)),yt=yS+Htop,d=yt-yb,ns=Math.max(2,Math.ceil(d/0.3)),gq=(v1-v0)/ns;
  const cSt=crLin('#b4b8bc'),cSr=crLin('#8a9096'),cSteel=crLin('#6f7a86');
  for(let q=0;q<ns;q++){const va=v0+q*gq,vb=va+gq,ya=yb+(q+1)*d/ns,yp=yb+q*d/ns;
    crQuad(g,Pa(a,va,ya),Pa(b,va,ya),Pa(b,vb,ya),Pa(a,vb,ya),cSt,UP);crQuad(g,Pa(a,va,yp),Pa(b,va,yp),Pa(b,va,ya),Pa(a,va,ya),cSr,F)}
  const e=dir<0?a:b,T=[e.tx*dir,0,e.tz*dir],step=d/ns;
  crQuad(g,Pa(e,v0,yb+step),Pa(e,v1,yt),Pa(e,v1,yt-0.7),Pa(e,v0,yb-0.4),cSteel,T);
  [0.33,0.66,1].forEach(fr=>{const v=v0+(v1-v0)*fr,y=yb+d*fr-0.7;crBar(g,Pa(e,v-0.15,gnd(e,v)-0.3),Pa(e,v-0.15,y),0.22,cSteel)});
  crBar(g,Pa(e,v0,yb+step+1.0),Pa(e,v1,yt+1.0),0.07,cSteel);crBar(g,Pa(e,v0,yb+step),Pa(e,v0,yb+step+1.0),0.07,cSteel);crBar(g,Pa(e,v1,yt),Pa(e,v1,yt+1.0),0.07,cSteel)}
// a grass bank: an embankment rising away from the track, people sitting on the slope, umbrellas, pole flags, a low
// catch fence in front
function crBuildBank(S,B,orange){const K=S.K,st=S.st,D=K.depth,H=K.crest,n=st.length,L=S.L;
  const prof=v=>v<0?lerp(-0.45,0.15,(v+1.5)/1.5):v<D-4?lerp(0.15,H,v/(D-4)):lerp(H,-0.45,(v-(D-4))/4);
  const tap=u=>clamp(Math.min(u,L-u)/8,0,1),hgt=(u,v)=>lerp(-0.45,prof(v),tap(u));
  const surf=(x,z,u,v)=>meshGroundY(x,z)+hgt(u,v);
  const vs=[-1.5,0,2.5,5,7.5,10,12.5,D-4,D-2,D],g=B.b,base=g.v;
  st.forEach(P=>vs.forEach(v=>{const x=P.x+P.ox*v,z=P.z+P.oz*v;g.p.push(x,surf(x,z,P.u,v),z);g.u.push(x/50,z/50)}));g.v+=n*vs.length;
  const W=vs.length;for(let k=0;k<n-1;k++)for(let q=0;q<W-1;q++){const a=base+k*W+q,b=a+W;
    // wound so the surface faces up
    const ax=g.p[a*3],az=g.p[a*3+2],bx=g.p[b*3],bz=g.p[b*3+2],cx=g.p[(a+1)*3],cz=g.p[(a+1)*3+2],up=(bx-ax)*(cz-az)-(bz-az)*(cx-ax)<0;
    if(up)g.i.push(a,b,a+1,a+1,b,b+1);else g.i.push(a,a+1,b,a+1,b+1,b)}
  // low catch fence and its posts
  const cSteel=crLin('#6f7a86'),vF=-2.4;for(let k=0;k<n-1;k++){const A=st[k],Bq=st[k+1],ga=meshGroundY(A.x+A.ox*vF,A.z+A.oz*vF),gb=meshGroundY(Bq.x+Bq.ox*vF,Bq.z+Bq.oz*vF),u0=A.u/1.3,u1=Bq.u/1.3;
    crQuad(B.f,[A.x+A.ox*vF,ga-0.2,A.z+A.oz*vF],[Bq.x+Bq.ox*vF,gb-0.2,Bq.z+Bq.oz*vF],[Bq.x+Bq.ox*vF,gb+2.6,Bq.z+Bq.oz*vF],[A.x+A.ox*vF,ga+2.6,A.z+A.oz*vF],null,[-A.ox,0,-A.oz],[[u0,0],[u1,0],[u1,2.05],[u0,2.05]])}
  for(let k=0;k<n;k+=2){const A=st[k],x=A.x+A.ox*vF,z=A.z+A.oz*vF,y=meshGroundY(x,z);crBar(B.s,[x,y-0.3,z],[x,y+2.7,z],0.1,cSteel)}
  // umbrellas, then people (not under a pole), then pole flags on the crest
  const umb=[];const UC=['#d4282c','#f2b33d','#1e6fd9','#ffffff','#1f5a3d','#ee7417'];
  for(let u=6;u<L-6;u+=7+Math.random()*6){const v=4+Math.random()*(D-11),q=crFrame(st,u),x=q.x+q.ox*v,z=q.z+q.oz*v,y=surf(x,z,u,v);umb.push([x,z]);
    crBar(B.s,[x,y-0.2,z],[x,y+2.4,z],0.06,crLin('#d9dde1'));const c1=crLin(UC[Math.random()*UC.length|0]),c2=crLin(UC[Math.random()*UC.length|0]);
    for(let s=0;s<8;s++){const a0=s/8*Math.PI*2,a1=(s+1)/8*Math.PI*2,r=1.25,p0=[x+Math.cos(a0)*r,y+2.2,z+Math.sin(a0)*r],p1=[x+Math.cos(a1)*r,y+2.2,z+Math.sin(a1)*r],tp=[x,y+2.7,z];
      crQuad(B.s,p0,p1,tp,tp,s%2?c1:c2,[0,1,0]);crQuad(B.s,p0,p1,tp,tp,s%2?c1:c2,[0,-1,0])}}
  S.bays.forEach((bd,bi)=>{const ka=bd.k0,kb=Math.min(bd.k1,n-1),qa=st[ka],qb=st[kb],mid=st[Math.floor((ka+kb)/2)];
    const bay=crBayStart(B,S,mid.x+mid.ox*D*0.45,meshGroundY(mid.x,mid.z)+H*0.5,mid.z+mid.oz*D*0.45,mid.x,mid.z,(qb.u-qa.u)/2);
    for(let v=1.5;v<D-5;v+=1.5){for(let k=ka;k<kb;k++){const A=st[k],Bq=st[k+1],len=Bq.u-A.u,m=Math.max(1,Math.round(len/0.85));
        for(let q=0;q<m;q++){const u=lerp(A.u,Bq.u,(q+0.5+(Math.random()-0.5)*0.5)/m);if(Math.random()>K.fill*Math.min(1,tap(u)*1.4))continue;const vv=v+(Math.random()-0.5)*0.6,fr=crFrame(st,u),x=fr.x+fr.ox*vv,z=fr.z+fr.oz*vv;
          if(umb.some(p=>(p[0]-x)**2+(p[1]-z)**2<1.1))continue;crPerson(B,x,surf(x,z,u,vv)-0.22,z,Math.atan2(-fr.ox,-fr.oz)+(Math.random()-0.5)*0.5,S.bayTeam[bi],false,0.06,orange)}
        const xa=A.x+A.ox*v,za=A.z+A.oz*v,xb=Bq.x+Bq.ox*v,zb=Bq.z+Bq.oz*v;crCard(B,A,Bq,v,surf(xa,za,A.u,v)-0.25,surf(xb,zb,Bq.u,v)-0.25,3,v*1.9,[-A.ox,0,-A.oz])}}
    crBayEnd(B,bay)});
  for(let u=10;u<L-8;u+=14){const q=crFrame(st,u),v=D-3.2,x=q.x+q.ox*v,z=q.z+q.oz*v,t=TEAMS[Math.random()*TEAMS.length|0];crPoleFlag(B,x,surf(x,z,u,v),z,q.tx,q.tz,5,t.base,t.acc)}}
// position and directions at arc length u along a stand
function crFrame(st,u){let k=0;while(k<st.length-2&&st[k+1].u<u)k++;const a=st[k],b=st[k+1],t=clamp((u-a.u)/Math.max(1e-6,b.u-a.u),0,1);
  let ox=lerp(a.ox,b.ox,t),oz=lerp(a.oz,b.oz,t);const l=Math.hypot(ox,oz)||1;ox/=l;oz/=l;return {x:lerp(a.x,b.x,t),z:lerp(a.z,b.z,t),y:lerp(a.y,b.y,t),ox,oz,tx:lerp(a.tx,b.tx,t),tz:lerp(a.tz,b.tz,t)}}
// balconies (street circuits): a building right behind the barrier with three floors of balconies over the street
function crBuildBalcony(S,B,orange){const K=S.K,st=S.st,D=K.depth,BH=K.bh,n=st.length,g=B.s;
  const P=(k,v,h)=>[st[k].x+st[k].ox*v,st[k].y+h,st[k].z+st[k].oz*v],Pa=(k,v,y)=>[st[k].x+st[k].ox*v,y,st[k].z+st[k].oz*v];
  const gnd=(k,v)=>meshGroundY(st[k].x+st[k].ox*v,st[k].z+st[k].oz*v);
  const wall=crLin(['#e6d9c2','#d9c7a8','#efe6d6','#cdb79a'][S.id%4]),glass=crLin('#2c3a48'),white=crLin('#f2f2ee'),roofC=crLin('#8a6f5a'),UP=[0,1,0],DN=[0,-1,0];
  for(let k=0;k<n-1;k++){const f=[-(st[k].ox+st[k+1].ox),0,-(st[k].oz+st[k+1].oz)],o=[-f[0],0,-f[2]],lw=Math.min(gnd(k,0),gnd(k+1,0))-0.4,lb=Math.min(gnd(k,D),gnd(k+1,D))-0.4;
    crQuad(g,Pa(k,0,lw),Pa(k+1,0,lw),P(k+1,0,BH),P(k,0,BH),wall,f);crQuad(g,P(k,0,BH),P(k+1,0,BH),P(k+1,D,BH),P(k,D,BH),roofC,UP);crQuad(g,Pa(k,D,lb),Pa(k+1,D,lb),P(k+1,D,BH),P(k,D,BH),wall,o);
    crQuad(g,P(k,-0.02,1.0),P(k+1,-0.02,1.0),P(k+1,-0.02,3.0),P(k,-0.02,3.0),glass,f);
    K.levels.forEach((h,li)=>{crQuad(g,P(k,-0.02,h+1.15),P(k+1,-0.02,h+1.15),P(k+1,-0.02,h+2.9),P(k,-0.02,h+2.9),glass,f);
      crQuad(g,P(k,-1.5,h),P(k+1,-1.5,h),P(k+1,0,h),P(k,0,h),white,UP);crQuad(g,P(k,-1.5,h-0.25),P(k+1,-1.5,h-0.25),P(k+1,0,h-0.25),P(k,0,h-0.25),white,DN);
      crQuad(g,P(k,-1.5,h-0.25),P(k+1,-1.5,h-0.25),P(k+1,-1.5,h+1.0),P(k,-1.5,h+1.0),white,f);crQuad(g,P(k,-1.4,h),P(k+1,-1.4,h),P(k+1,-1.4,h+1.0),P(k,-1.4,h+1.0),white,o);
      crQuad(g,P(k,-1.5,h+1.0),P(k+1,-1.5,h+1.0),P(k+1,-1.4,h+1.0),P(k,-1.4,h+1.0),white,UP);
      if(li===0&&(k>>1)%2===0){const band=(S.id+k)%8,u0=st[k].u/16,u1=st[k+1].u/16,v0=1-(band+1)/8+0.01,v1=1-band/8-0.01;crQuad(B.sp,P(k,-1.53,h+0.05),P(k+1,-1.53,h+0.05),P(k+1,-1.53,h+0.95),P(k,-1.53,h+0.95),null,f,[[u0,v0],[u1,v0],[u1,v1],[u0,v1]])}})}
  [[0,-1],[n-1,1]].forEach(([k,dir])=>{const T=[st[k].tx*dir,0,st[k].tz*dir],lw=Math.min(gnd(k,0),gnd(k,D))-0.4;crQuad(g,Pa(k,0,lw),Pa(k,D,lw),P(k,D,BH),P(k,0,BH),wall,T);
    K.levels.forEach(h=>{crQuad(g,P(k,-1.5,h-0.25),P(k,0,h-0.25),P(k,0,h+1.0),P(k,-1.5,h+1.0),white,T)})});
  S.bays.forEach((bd,bi)=>{const ka=bd.k0,kb=Math.min(bd.k1,n-1),qa=st[ka],qb=st[kb],mid=st[Math.floor((ka+kb)/2)];
    const bay=crBayStart(B,S,mid.x-mid.ox*0.75,mid.y+K.levels[1]+1,mid.z-mid.oz*0.75,mid.x,mid.z,(qb.u-qa.u)/2);
    for(let k=ka;k<kb;k++){const A=st[k],Bq=st[k+1],len=Bq.u-A.u,m=Math.max(1,Math.round(len/0.62)),f=[-A.ox,0,-A.oz];
      K.levels.forEach((h,li)=>{for(let q=0;q<m;q++){if(Math.random()>K.fill)continue;const t=(q+0.5)/m,ox=lerp(A.ox,Bq.ox,t),oz=lerp(A.oz,Bq.oz,t);
          crPerson(B,lerp(A.x,Bq.x,t)-ox*0.8,lerp(A.y,Bq.y,t)+h,lerp(A.z,Bq.z,t)-oz*0.8,Math.atan2(-ox,-oz)+(Math.random()-0.5)*0.3,S.bayTeam[bi],true,0.07,orange)}
        crCard(B,A,Bq,-0.8,A.y+h+0.38,Bq.y+h+0.38,crBand(K.fill),li*2.1,f)})}
    crBayEnd(B,bay)})}

/* ---- running: quality, near bays, excitement, events, screen, sound ---- */
// quality: low = main and turn-1 stands only, crowd as cards, nothing moves; medium = every stand, people near the
// camera (up to 1500), swaying and standing up as cars pass; high = up to 4200 people, waving, flags, the stadium-wide
// wave on lights out / overtakes / the finish, a live screen
function crowdGfx(){const C=CROWD;if(!C||!C.group)return;const lv=gfx().lv,on=settings.assist.stands!==false;C.group.visible=on;
  [C.mS,C.mSp,C.mF,C.mCd,C.mScr].forEach(m=>{if(m)m.geometry.setDrawRange(0,lv===0?m.userData.core:Infinity)});
  if(C.mB)C.mB.visible=lv>0;if(C.mPf)C.mPf.visible=lv>0;
  CRU.uLv.value=lv;C.cap=lv>=2?CR_CAP:1500;C.R=lv>=2?150:85;
  if(lv===0||!on)crApplySel(C,[]);else C.selT=0}
// which bays get real people: near the camera, in view, nearest first, up to the cap; the cards of those bays hide
const crFr=new THREE.Frustum(),crM4=new THREE.Matrix4(),crSph=new THREE.Sphere();
function crSelect(C){const cam=camera.position;camera.updateMatrixWorld();crM4.copy(camera.matrixWorld).invert().premultiply(camera.projectionMatrix);crFr.setFromProjectionMatrix(crM4);
  const cand=[];C.bays.forEach((b,i)=>{if(!b.np)return;const d=Math.hypot(b.x-cam.x,b.y-cam.y,b.z-cam.z)-b.half;if(d>(b.near?C.R*1.15:C.R))return;
    crSph.center.set(b.x,b.y,b.z);crSph.radius=b.half+14;if(!crFr.intersectsSphere(crSph))return;cand.push([d,i])});
  cand.sort((a,b)=>a[0]-b[0]);const sel=[];let np=0,nf=0;
  for(const [,i] of cand){const b=C.bays[i];if(sel.length>=64)break;if(np+b.np>C.cap||nf+b.nf>CR_FCAP)continue;sel.push(i);np+=b.np;nf+=b.nf}
  crApplySel(C,sel)}
function crApplySel(C,sel){const key=sel.slice().sort((a,b)=>a-b).join(',');if(key===C.selKey&&sel.length===C.sel.length)return;C.selKey=key;
  const now=new Set(sel);let h0=1e9,h1=-1;const H=C.hideAttr?C.hideAttr.array:null;
  C.bays.forEach((b,i)=>{const nb=now.has(i);if(nb===b.near)return;b.near=nb;if(!nb)b.ex=0;if(H){for(let k=b.c0;k<b.c1;k++)H[k]=nb?1:0;h0=Math.min(h0,b.c0);h1=Math.max(h1,b.c1)}});
  if(H&&h1>h0){C.hideAttr.needsUpdate=true}
  const gp=C.mP.geometry,gf=C.mFl.geometry,aP=gp.attributes.aPos,aC=gp.attributes.aCol,aI=gp.attributes.aInf,fP=gf.attributes.aPos,fC=gf.attributes.aCol,fC2=gf.attributes.aCol2,fI=gf.attributes.aInf;
  let n=0,f=0;sel.forEach((i,slot)=>{const b=C.bays[i];
    aP.array.set(C.allPos.subarray(b.p0*4,b.p1*4),n*4);aC.array.set(C.allCol.subarray(b.p0*3,b.p1*3),n*3);aI.array.set(C.allInf.subarray(b.p0*4,b.p1*4),n*4);for(let q=0;q<b.np;q++)aI.array[(n+q)*4+3]=slot;n+=b.np;
    fP.array.set(C.allFPos.subarray(b.f0*4,b.f1*4),f*4);fC.array.set(C.allFCol.subarray(b.f0*3,b.f1*3),f*3);fC2.array.set(C.allFCol2.subarray(b.f0*3,b.f1*3),f*3);fI.array.set(C.allFInf.subarray(b.f0*4,b.f1*4),f*4);for(let q=0;q<b.nf;q++)fI.array[(f+q)*4+3]=slot;f+=b.nf});
  [[aP,n,4],[aC,n,3],[aI,n,4],[fP,f,4],[fC,f,3],[fC2,f,3],[fI,f,4]].forEach(([a,c,s])=>{if(!c)return;a.updateRange.offset=0;a.updateRange.count=c*s;a.needsUpdate=true});
  gp.instanceCount=n;gf.instanceCount=f;C.mP.visible=n>0;C.mFl.visible=f>0;C.sel=sel;C.np=n;C.nf=f}
// stadium-wide moments: 'go' (lights out), 'pass' (an overtake for the lead or the player), 'finish'
function crowdEvent(kind){const C=CROWD;if(!C||!C.group)return;const d={go:[3.6,1],pass:[2.6,0.85],finish:[7,1]}[kind]||[2,0.7];
  if(kind==='pass'&&C.evCool>0)return;C.evDur=C.evT=d[0];C.evAmp=d[1];C.evCool=kind==='pass'?8:5;if(kind==='finish')C.scrT=0}
// crowd noise level for audio.js (0..1): close to a big stand, plus the roar of a stadium-wide moment
function crowdLevel(){const C=CROWD,A=settings.assist;if(!C||!C.group||A.crowdSnd===false||A.stands===false||state!=='race'||paused)return 0;return Math.min(1,C.near*0.85+C.env*0.9)}
function crowdTick(dt){const C=CROWD;if(!C||!C.group||!C.group.visible)return;const lv=gfx().lv;
  CRU.uT.value=(CRU.uT.value+dt)%600;
  if(C.evT>0){C.evT=Math.max(0,C.evT-dt);const e=C.evDur-C.evT;C.env=Math.min(1,e/0.3)*Math.min(1,C.evT/1.2)*C.evAmp}else C.env=0;C.evCool-=dt;
  CRU.uEv.value=lv>=2?C.env:0;
  if(state!=='race'&&state!=='results')return;
  if(lv>0){C.selT-=dt;if(C.selT<=0){C.selT=0.12;crSelect(C)}
    // excitement of each near bay: a car going past within ~80 m of its front
    const ex=CRU.uEx.value,k=Math.min(1,dt*5),kd=Math.min(1,dt*0.9);
    C.sel.forEach((i,slot)=>{const b=C.bays[i];let tg=0;for(const c of cars){if(Math.abs(c.v)<12)continue;const p=c.r||c,d=Math.max(0,Math.hypot(p.x-b.fx,p.z-b.fz)-b.al*0.7);if(d<80)tg=Math.max(tg,clamp(1-(d-20)/60,0,1))}
      b.ex+=(tg-b.ex)*(tg>b.ex?k:kd);ex[slot]=b.ex})}
  // how close the player is to a big stand (crowd noise)
  if((C.sndT-=dt)<=0){C.sndT=0.2;let best=0;const p=player&&(player.r||player);if(p)C.bays.forEach(b=>{if(!b.np||(lv===0&&!b.core))return;const d=Math.max(0,Math.hypot(p.x-b.fx,p.z-b.fz)-b.al);const l=clamp(1-(d-15)/110,0,1)*b.big;if(l>best)best=l});C.near=best}
  // overtakes: a new leader, or the player gains or loses a place
  if(state==='race'&&opts.mode!=='tt'&&raceT>3&&(C.ordT-=dt)<=0){C.ordT=0.25;if(!cars.some(c=>c.finished)&&cars.length>1){const ord=[...cars].sort((a,b)=>progress(b)-progress(a)),lead=ord[0],pp=player?ord.indexOf(player):-1;
      if(C.lead&&(lead!==C.lead||(C.pp>=0&&pp!==C.pp)))crowdEvent('pass');C.lead=lead;C.pp=pp}}
  // the screen: live on high quality (every 2 s), drawn once per race otherwise
  if(C.scrCtx&&cars.length){if(lv>=2){if((C.scrT-=dt)<=0){C.scrT=2;crScreenDraw(false)}}else if(!C.scrRace){crScreenDraw(false)}}}
function crScreenDraw(idle){const C=CROWD;if(!C||!C.scrCtx)return;const c=C.scrCtx,w=512,h=288,def=C.def;C.scrRace=!idle;
  c.fillStyle='#04070b';c.fillRect(0,0,w,h);c.fillStyle='#f2b33d';c.fillRect(0,0,w,42);c.fillStyle='#0b0f14';c.font='800 26px "Saira Condensed",Arial Narrow,sans-serif';c.textBaseline='middle';c.textAlign='left';
  c.fillText('GRID 2026 · '+(def.zh||def.name),14,22);
  if(idle||!cars.length){c.fillStyle='#e8edf3';c.textAlign='center';c.font='800 54px "Saira Condensed",Arial Narrow,sans-serif';c.fillText(def.name.toUpperCase(),w/2,140);c.font='700 30px "Saira Condensed",Arial Narrow,sans-serif';c.fillStyle='#f2b33d';c.fillText('● LIVE',w/2,200);C.scrTex.needsUpdate=true;return}
  const tt=opts.mode==='tt',ord=[...cars].sort((a,b)=>(b.finished-a.finished)||(a.finished&&b.finished?a.finishT-b.finishT:progress(b)-progress(a))),lead=ord[0];
  c.textAlign='right';c.fillText(tt?'TIME TRIAL':lead.finished?'FINISH':'LAP '+clamp(lead.laps+1,1,opts.laps)+' / '+opts.laps,w-14,22);
  c.font='700 28px "Saira Condensed",Arial Narrow,sans-serif';
  if(tt){c.textAlign='left';c.fillStyle='#e8edf3';c.fillText('BEST  '+(player?fmt(player.best):'—'),24,110);c.fillText('LAST  '+(player?fmt(player.lapTimes[player.lapTimes.length-1]):'—'),24,160)}
  else ord.slice(0,6).forEach((car,k)=>{const y=66+k*36;c.fillStyle=car===player?'rgba(242,179,61,.22)':'rgba(255,255,255,.05)';c.fillRect(10,y-15,w-20,31);
    c.textAlign='left';c.fillStyle='#e8edf3';c.fillText(String(k+1),20,y+1);c.fillStyle=car.team.base;c.fillRect(54,y-11,8,23);c.fillStyle='#e8edf3';c.fillText(car.code,72,y+1);
    let gtxt='';if(k===0)gtxt=car.finished?'WINNER':'LEADER';else{const gg=typeof gapBehind==='function'?gapBehind(ord[k-1],car):null;gtxt=gg==null?'':'+'+gg.toFixed(1)}c.textAlign='right';c.fillStyle='#aeb8c4';c.fillText(gtxt,w-22,y+1)});
  C.scrTex.needsUpdate=true}
