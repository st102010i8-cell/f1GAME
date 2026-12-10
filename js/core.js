'use strict';
/* Grid 2026 — 核心：車隊、賽道運算、動力單元 */
// Performance spread scaled from the 2026 Constructors' standings after round 20 (São Paulo).
// Liveries and names are original; tilts between power and downforce are game balance.
const TEAMS=[
 {code:'HLD',name:'Halden Works',rank:1,pts:652,base:'#1f5a3d',acc:'#d1a64b',pat:'band',power:1.000,grip:1.000,pace:0.972,nums:[3,14],drivers:['Kade Ostrander','Mika Rautio'],tilt:'整體最強，動力與抓地兼備'},
 {code:'KST',name:'Kestrel Dynamics',rank:2,pts:510,base:'#4b3596',acc:'#e9e3f5',pat:'chevron',power:0.986,grip:1.000,pace:0.962,nums:[9,21],drivers:['Elio Varnier','Sander Holt'],tilt:'彎中抓地最好，直道稍慢'},
 {code:'ODN',name:'Ondine Racing',rank:3,pts:415,base:'#b51f5e',acc:'#151515',pat:'split',power:0.997,grip:0.984,pace:0.955,nums:[6,27],drivers:['Luka Brennan','Yusei Mori'],tilt:'直線速度快，高速彎較吃力'},
 {code:'VRG',name:'Varga Motorsport',rank:4,pts:398,base:'#b9d531',acc:'#22252b',pat:'stripe',power:0.982,grip:0.994,pace:0.953,nums:[11,33],drivers:['Teo Lindqvist','Ravi Anand'],tilt:'煞車與入彎穩定'},
 {code:'TSR',name:'Tessaro GP',rank:5,pts:114,base:'#8b6a48',acc:'#f1ece1',pat:'fade',power:0.972,grip:0.976,pace:0.930,nums:[17,40],drivers:['Noah Fairweather','Ilya Petrov'],tilt:'中段班，需要你把它開快'}
];
const PHY={m:800,g:9.81,rho:1.225,mu:1.62,ClA_Z:3.4,ClA_X:2.1,CdA_Z:1.25,CdA_X:0.86,Crr:0.014,ice:400e3,ers:350e3,wb:3.4,batt:4.0e6,rev:12000};
// Ordered by difficulty. Geometry: bacinger/f1-circuits (MIT), projected to metres.
const TRACKS=[
 {id:'park',name:'Grid Park',zh:'原創練習賽道',country:'虛構',km:4.14,turns:12,diff:1,hw:8,wall:30,run:17,theme:'green',desc:'兩段長直道加一個髮夾彎，用來熟悉換檔、直道模式與電池管理。'},
 {id:'at-1969',pit:-1,name:'Red Bull Ring',zh:'紅牛賽道',country:'奧地利 · 史匹堡',km:4.318,turns:10,diff:1,hw:7.5,wall:30,run:17,theme:'green',desc:'只有 10 個彎，三段長直道接重煞彎，最容易上手的正式賽道。'},
 {id:'it-1922',pit:-1,name:'Monza',zh:'蒙札',country:'義大利',km:5.793,turns:11,diff:2,hw:7.5,grid:250,wall:28,run:16,theme:'park',desc:'速度神殿。長直道接減速彎，重點是煞車點和直道模式的時機。'},
 {id:'bh-2002',pit:-1,name:'Bahrain',zh:'巴林國際賽道',country:'巴林 · 薩基爾',km:5.412,turns:15,diff:2,hw:7.5,wall:30,run:18,theme:'desert',desc:'多個重煞髮夾彎，出彎加速與電量回收決定圈速。'},
 {id:'es-1991',pit:-1,name:'Barcelona-Catalunya',zh:'巴塞隆納－加泰隆尼亞',country:'西班牙 · 蒙梅洛',km:4.657,turns:14,diff:2,hw:7.5,wall:30,run:17,theme:'park',desc:'經典測試賽道。超長起跑直道接 T1–T2，T3 高速長右彎最吃下壓力與左前胎，T9 Campsa 是坡頂盲彎，最後兩個右彎全油門衝回直道。'},
 {id:'ca-1978',pit:1,name:'Gilles-Villeneuve',zh:'吉爾·維倫紐夫賽道',country:'加拿大 · 蒙特婁',km:4.361,turns:14,diff:3,hw:7.5,wall:17,run:8,theme:'park',desc:'島上的半永久賽道，牆很近，最後減速彎一碰就撞牆。'},
 {id:'gb-1948',pit:-1,name:'Silverstone',zh:'銀石',country:'英國',km:5.891,turns:18,diff:3,hw:7.5,wall:30,run:17,theme:'green',desc:'高速連續彎多，考驗下壓力設定與連續換向。'},
 {id:'br-1940',name:'Interlagos',zh:'英特拉格斯',country:'巴西 · 聖保羅',km:4.309,turns:15,diff:3,hw:7.5,wall:22,run:13,theme:'city',desc:'逆時針賽道，開場的 Senna S 是最好的超車點。'},
 {id:'us-2012',pit:1,name:'Circuit of the Americas',zh:'美洲賽道 COTA',country:'美國 · 奧斯汀',km:5.513,turns:20,diff:3,hw:7.5,wall:32,run:18,theme:'prairie',desc:'逆時針。起跑後衝上約 20 公尺高、最陡超過 10% 的陡坡，坡頂就是 T1 左轉大髮夾；接著是一連串高速 S 彎，T11 髮夾彎後是超過 1 公里的背直道。'},
 {id:'be-1925',pit:-1,name:'Spa-Francorchamps',zh:'斯帕',country:'比利時',km:7.004,turns:19,diff:4,hw:7.5,wall:28,run:16,theme:'forest',desc:'7 公里，全年最長賽道。Kemmel 長直道和高速 Pouhon 左彎。'},
 {id:'hu-1986',pit:-1,name:'Hungaroring',zh:'匈牙利賽道',country:'匈牙利 · 布達佩斯',km:4.381,turns:14,diff:4,hw:7.5,wall:24,run:14,theme:'green',desc:'彎多直道少，幾乎沒有超車機會，排位就是一切。'},
 {id:'nl-1948',pit:-1,name:'Zandvoort',zh:'贊德沃特',country:'荷蘭 · 贊德沃特',km:4.259,turns:14,diff:4,hw:7,wall:22,run:12,theme:'dune',zk:450,bank:[{a:0.1994,b:0.2322,deg:19,steep:1},{a:0.8701,b:0.9346,deg:18,steep:1}],desc:'夾在海邊沙丘間、起伏不斷的老派賽道。T3 Hugenholtz 與最後一彎 Arie Luyendyk 是約 19 度與 18 度的高傾斜彎，傾斜越大越能用高速過彎；路窄、超車難。'},
 {id:'jp-1962',name:'Suzuka',zh:'鈴鹿',country:'日本',km:5.807,turns:18,diff:4,hw:7.5,wall:22,run:13,pit:-1,theme:'park',desc:'8 字形立體交叉，第一區的 S 字連續彎要一口氣串起來。'},
 {id:'es-2026',pit:-1,name:'Madring',zh:'馬德里環賽道',country:'西班牙 · 馬德里',km:5.474,turns:22,diff:4,hw:7.5,wall:18,run:9,theme:'city',bank:{a:0.41,b:0.49,deg:13.5},desc:'2026 年新加入的半街道賽道，穿過 IFEMA 展館區的連續技術彎，La Monumental 是路面帶傾斜角的長右彎，後段有連續重煞超車點。'},
 {id:'az-2016',pit:1,name:'Baku City Circuit',zh:'巴庫城市賽道',country:'亞塞拜然 · 巴庫',km:6.003,turns:20,diff:4,hw:6.5,wall:12,run:4,theme:'city',narrow:[{a:0.424,b:0.473,hw:5,ramp:40,gap:1.2,castle:1}],desc:'逆時針街道賽。舊城區城堡旁的上坡彎道是全場最窄的一段（現實約 7.6 公尺，遊戲為了觸控操作放寬到約 10 公尺），兩側護牆緊貼路緣；之後是約 2.2 公里的全油門直道，尾流與直道模式決定超車。'},
 {id:'sa-2021',pit:1,name:'Jeddah Corniche',zh:'吉達濱海賽道',country:'沙烏地阿拉伯 · 吉達',km:6.174,turns:27,diff:5,hw:7,wall:12,run:4,theme:'corniche',tight:3,bank:{a:0.3703,b:0.4178,deg:12},desc:'全年最快的街道賽。27 個彎大多是全油門的高速盲彎，護牆緊貼路緣石，T13 是長長的大回轉（全場唯一有傾斜的彎，約 12°），最後的髮夾彎之後衝回起跑直道。'},
 {id:'sg-2008',pit:1,name:'Marina Bay',zh:'濱海灣賽道',country:'新加坡',km:4.94,turns:19,diff:5,hw:6,wall:9,run:3,theme:'city',night:true,tight:2.5,narrow:[{a:0.523,b:0.539,hw:4.8}],desc:'夜間街道賽。兩側都是護牆，19 個彎一個接一個，Anderson 橋一段特別窄；幾乎沒有能喘息的直道，專注力與體力是最大的敵人。'},
 {id:'mc-1929',pit:-1,name:'Monaco',zh:'摩納哥',country:'摩納哥 · 蒙地卡羅',km:3.337,turns:19,diff:5,hw:4.75,wall:11.5,run:4,theme:'city',desc:'狹窄街道、全年最慢的髮夾彎，兩側都是護欄，沒有犯錯空間。'}
];
const clamp=(v,a,b)=>v<a?a:v>b?b:v;
const lerp=(a,b,t)=>a+(b-a)*t;
// one handler for several events (space-separated); returns a function that removes them all again
const listen=(el,types,fn,opt)=>{const T=types.split(' ');T.forEach(t=>el.addEventListener(t,fn,opt));return ()=>T.forEach(t=>el.removeEventListener(t,fn,opt))};
// an angle folded into [-π, π) (heading differences)
const wrapPi=a=>((a+Math.PI)%(2*Math.PI)+2*Math.PI)%(2*Math.PI)-Math.PI;
const fmt=t=>{if(t==null||!isFinite(t))return '—';const m=Math.floor(t/60),s=t-m*60;return m+':'+(s<10?'0':'')+s.toFixed(3)};

/* ---- track runtime ---- */
let PIT,CAPH,TRK,N,DS,TL,PX,PZ,PY,TX,TZ,NX,NZ,KS,LINE,WL,WR,XN,BR,GR,VK,ZONES,SECT,HW,RUNOFF,HASH,CX,CZ,RAD,BB,HAVG,HRANGE,TCELL,TR0,TSX,TSZ,TSY;
function crSample(pts){const P=[];for(let i=0;i<pts.length;i+=2)P.push([pts[i],pts[i+1]]);const n=P.length,xs=[],zs=[];
  for(let i=0;i<n;i++){const p0=P[(i-1+n)%n],p1=P[i],p2=P[(i+1)%n],p3=P[(i+2)%n];
    const tj=(t,a,b)=>t+Math.sqrt(Math.max(Math.hypot(b[0]-a[0],b[1]-a[1]),1e-3));
    const t0=0,t1=tj(t0,p0,p1),t2=tj(t1,p1,p2),t3=tj(t2,p2,p3);
    const seg=Math.max(2,Math.ceil(Math.hypot(p2[0]-p1[0],p2[1]-p1[1])));
    const f=(a,b,ta,tb,t)=>[(tb-t)/(tb-ta)*a[0]+(t-ta)/(tb-ta)*b[0],(tb-t)/(tb-ta)*a[1]+(t-ta)/(tb-ta)*b[1]];
    for(let k=0;k<seg;k++){const t=t1+(t2-t1)*k/seg;const A1=f(p0,p1,t0,t1,t),A2=f(p1,p2,t1,t2,t),A3=f(p2,p3,t2,t3,t),B1=f(A1,A2,t0,t2,t),B2=f(A2,A3,t1,t3,t),C=f(B1,B2,t1,t2,t);xs.push(C[0]);zs.push(C[1])}}
  return {xs,zs}}
const cdist=(i,j)=>{const d=Math.abs(i-j);return Math.min(d,N-d)};
function hashKey(x,z){return Math.floor(x/12)+','+Math.floor(z/12)}
function forNear(x,z,r,cb){const c=Math.ceil(r/12),gx=Math.floor(x/12),gz=Math.floor(z/12);for(let a=-c;a<=c;a++)for(let b=-c;b<=c;b++){const l=HASH.get((gx+a)+','+(gz+b));if(l)for(const j of l)cb(j)}}
function trackDist(x,z,maxR){let best=maxR*maxR;forNear(x,z,maxR,j=>{const d=(x-PX[j])**2+(z-PZ[j])**2;if(d<best)best=d});return Math.sqrt(best)}
const smooth=(src,w)=>{const o=new Float32Array(N);for(let i=0;i<N;i++){let s=0;for(let k=-w;k<=w;k++)s+=src[(i+k+N)%N];o[i]=s/(2*w+1)}return o};
// BK: road cross-slope (tan of the banking angle, signed so the outside of the corner is higher)
let BK=new Float32Array(0);
// HWA: road half-width per sample (def.hw, narrowed by def.narrow sections); NRW: 1 inside a narrow street section
// (past half-way along its ramp in); NRE: 0..1 into the section along the ramp; NRG: road edge to barrier inside it
let HWA=new Float32Array(0),NRW=new Uint8Array(0),NRE=new Float32Array(0),NRG=new Float32Array(0),BKSTEEP=new Uint8Array(0);
const hwAt=s=>lerpS(HWA,s);
// the whole cross-section (road, kerbs, run-off, walls) shares one plane, so there is no crease at the kerb
const bankY=(bk,d)=>bk?bk*d:0;
// the gradient may change by at most SLOPE_DG per metre: relax every sample whose bend is sharper than that
const SLOPE_DG=0.0015;
function limitGrade(){const lim=SLOPE_DG*DS*DS;for(let it=0;it<3000;it++){let worst=0;for(let i=0;i<N;i++){const a=(i-1+N)%N,c=(i+1)%N,d2=PY[a]-2*PY[i]+PY[c],ex=Math.abs(d2)-lim;
  if(ex>0){PY[i]+=Math.sign(d2)*ex*0.5;if(ex>worst)worst=ex}}if(worst<lim*0.002)break}}
// the five tracks added in 2.19 take their heights from terrain data (DEM), which reads short ups and downs from
// buildings, trees and its own grid. Per track: sig = low-pass width (m) of a gaussian along the lap (12 m keeps under
// 4 % of a 30 m wave and over 90 % of a 200 m one; the two flat street tracks use 20 m, which also irons out the
// 0.1 m steps of the data), g = steepest grade allowed, range = total height difference calibrated to the published
// figure (Baku: the terrain data reads the old town's walls and buildings as ground, 34 m against a real 26.8 m)
const ELEV_FIX={'us-2012':{sig:12,g:0.115},'az-2016':{sig:12,g:0.09,range:26.8},'nl-1948':{sig:12,g:0.06},'sg-2008':{sig:20,g:0.02},'sa-2021':{sig:20,g:0.02}};
function gaussLoop(a,sig){const n=a.length,r=Math.ceil(3*sig/DS),w=new Float32Array(2*r+1);let sw=0;for(let k=-r;k<=r;k++){w[k+r]=Math.exp(-0.5*(k*DS/sig)**2);sw+=w[k+r]}
  const o=new Float32Array(n);for(let i=0;i<n;i++){let sum=0;for(let k=-r;k<=r;k++)sum+=w[k+r]*a[(i+k+n)%n];o[i]=sum/sw}return o}
// the grade may be at most g: a pair of samples that climbs more is pulled together evenly (the lap's mean height stays)
// short ups and downs: two turning points of the height (a crest and a dip) less than WIG_L apart and more than
// WIG_H different. Only the stretch around them is touched: from 20 m before the first to 20 m after the last turning
// point of a cluster, the heights are replaced by one smooth curve (cubic Hermite) between the heights and gradients
// just outside, so the gradient stays continuous and the bump is gone; then the grade-change limit is applied again.
// A profile without such a pair is left exactly as it is.
const WIG_L=30,WIG_H=0.005;
function wiggleSpans(pad){const ext=[];for(let i=0;i<N;i++){const a=PY[(i-1+N)%N],b=PY[i],c=PY[(i+1)%N];if((b>a&&b>=c)||(b<a&&b<=c))ext.push(i)}
  const sp=[];for(let k=1;k<ext.length;k++){const i0=ext[k-1],i1=ext[k];if((i1-i0)*DS<WIG_L&&Math.abs(PY[i1]-PY[i0])>WIG_H){const a=i0-Math.ceil(pad/DS),b=i1+Math.ceil(pad/DS),l=sp[sp.length-1];if(l&&a<=l[1])l[1]=b;else sp.push([a,b])}}
  return sp}
function dewiggle(){let touched=false;for(let pass=0;pass<6;pass++){const sp=wiggleSpans(20+pass*10);if(!sp.length)break;touched=true;
    for(const [a,b] of sp){const g=k=>{const i=(k%N+N)%N;return (PY[(i+1)%N]-PY[(i-1+N)%N])/(2*DS)},y=k=>PY[(k%N+N)%N],L=(b-a)*DS,y0=y(a),y1=y(b),m0=g(a-1),m1=g(b+1);
      for(let k=a+1;k<b;k++){const t=(k-a)/(b-a),t2=t*t,t3=t2*t;PY[(k%N+N)%N]=(2*t3-3*t2+1)*y0+(t3-2*t2+t)*L*m0+(-2*t3+3*t2)*y1+(t3-t2)*L*m1}}
    limitGrade()}
  return touched}
function capGrade(g){const lim=g*DS;for(let it=0;it<4000;it++){let worst=0;for(let i=0;i<N;i++){const j=(i+1)%N,d=PY[j]-PY[i],ex=Math.abs(d)-lim;if(ex>0){const m=Math.sign(d)*ex*0.5;PY[i]+=m;PY[j]-=m;if(ex>worst)worst=ex}}if(worst<lim*0.002)break}}
let OTDET=-1,TGL=new Uint8Array(0),TGR=new Uint8Array(0),HUBS=[],HUBKL=new Int16Array(0),HUBKR=new Int16Array(0);
// one height for every surface of a cross-section (road, kerbs, run-off, gravel, cars): Catmull-Rom through the samples
const surfY=(i,t)=>{if(!t)return PY[i];const a=PY[(i-1+N)%N],b=PY[i],c=PY[(i+1)%N],d=PY[(i+2)%N];return 0.5*((2*b)+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t*t*t)};
// tight-corner infield: HUB_K rings close in on one hub. The outer half of every ray keeps the road height of its row
// (the kerb height carried inwards); on the inner half the heights are averaged over a widening window and blend into
// the corner's mean height (h.Ym) at the tyre stack
const HUB_K=6,HUB_F0=0.5;
function hubRing(h,q,k){if(k>=HUB_K)return h.Ym;const f=1-k/HUB_K;if(f>=HUB_F0-1e-6)return h.Y[q];const g=f/HUB_F0,w=Math.round((1-g)*h.R/2.5),a=Math.max(0,q-w),b=Math.min(h.R-1,q+w);
  const ys=(h.P[b+1]-h.P[a]+Math.max(0,w-q)*h.Y[0]+Math.max(0,q+w-(h.R-1))*h.Y[h.R-1])/(2*w+1);return h.Ym+(ys-h.Ym)*g}
function loadTrackCore(def){
  TRK=def;HW=def.hw;RUNOFF=def.run;
  const raw=TRACK_PTS[def.id];const {xs,zs}=crSample(raw);
  const n0=xs.length,cs=new Float64Array(n0+1);for(let i=0;i<n0;i++){const j=(i+1)%n0;cs[i+1]=cs[i]+Math.hypot(xs[j]-xs[i],zs[j]-zs[i])}
  TL=cs[n0];N=Math.round(TL/2.5);DS=TL/N;
  PX=new Float32Array(N);PZ=new Float32Array(N);PY=new Float32Array(N);TX=new Float32Array(N);TZ=new Float32Array(N);NX=new Float32Array(N);NZ=new Float32Array(N);
  let k=0;for(let i=0;i<N;i++){const s=i*DS;while(cs[k+1]<s)k++;const t=(s-cs[k])/Math.max(1e-6,cs[k+1]-cs[k]),j=(k+1)%n0;PX[i]=lerp(xs[k],xs[j],t);PZ[i]=lerp(zs[k],zs[j],t)}
  // no kink tighter than the road can follow: a sample that turns on a radius under HW+2.5 m is pulled towards its
  // neighbours until none is left (otherwise the inside edge of the road and kerb folds over itself), then even spacing again
  {const Rmin=HW+2.5;let moved=false;for(let it=0;it<600;it++){let bad=0;for(let i=0;i<N;i++){const h=(i-1+N)%N,j=(i+1)%N,ax=PX[i]-PX[h],az=PZ[i]-PZ[h],bx=PX[j]-PX[i],bz=PZ[j]-PZ[i];
     const ang=Math.abs(Math.atan2(ax*bz-az*bx,ax*bx+az*bz)),len=(Math.hypot(ax,az)+Math.hypot(bx,bz))/2;if(ang*Rmin>len){bad++;PX[i]+=((PX[h]+PX[j])/2-PX[i])*0.5;PZ[i]+=((PZ[h]+PZ[j])/2-PZ[i])*0.5}}
     if(!bad)break;moved=true}
   if(moved){const qx=Float64Array.from(PX),qz=Float64Array.from(PZ),c2=new Float64Array(N+1);for(let i=0;i<N;i++){const j=(i+1)%N;c2[i+1]=c2[i]+Math.hypot(qx[j]-qx[i],qz[j]-qz[i])}
     TL=c2[N];DS=TL/N;let m=0;for(let i=0;i<N;i++){const s0=i*DS;while(c2[m+1]<s0)m++;const t=(s0-c2[m])/Math.max(1e-9,c2[m+1]-c2[m]),j=(m+1)%N;PX[i]=lerp(qx[m],qx[j],t);PZ[i]=lerp(qz[m],qz[j],t)}}}
  for(let i=0;i<N;i++){const j=(i+1)%N,h=(i-1+N)%N;let tx=PX[j]-PX[h],tz=PZ[j]-PZ[h];const l=Math.hypot(tx,tz)||1;tx/=l;tz/=l;TX[i]=tx;TZ[i]=tz;NX[i]=tz;NZ[i]=-tx}
  const K=new Float32Array(N);for(let i=0;i<N;i++){const j=(i+1)%N;K[i]=Math.atan2(TX[i]*TZ[j]-TZ[i]*TX[j],TX[i]*TX[j]+TZ[i]*TZ[j])/DS}
  KS=smooth(K,8);const kl=smooth(K,22);
  // narrow street sections (def.narrow: lap fractions a..b, half-width hw): smooth ramps in and out, nr.ramp metres long
  // (30 unless the section says otherwise), centred on a and b. NRE: how far into the section a sample is (0..1, the
  // same smoothstep as the width), so the barriers can follow the road in over the same stretch (only where the section
  // gives its own ramp; otherwise 0 or 1, the barrier switching at half-way as before); nr.gap = road edge to
  // barrier inside the section (0.9 m unless the section says otherwise: the kerb takes all of it but 0.2 m)
  HWA=new Float32Array(N).fill(HW);NRW=new Uint8Array(N);NRE=new Float32Array(N);NRG=new Float32Array(N);
  (def.narrow||[]).forEach(nr=>{const a=nr.a*TL,b=nr.b*TL,ramp=nr.ramp||30;for(let i=0;i<N;i++){const x=i*DS,w=clamp(Math.min(x-a,b-x)/ramp+0.5,0,1);if(w>0){const e=w*w*(3-2*w);HWA[i]=Math.min(HWA[i],lerp(HW,nr.hw,e));if(e>NRE[i]){NRE[i]=nr.ramp?e:e>0.5?1:0;NRG[i]=nr.gap||0.9}if(e>0.5)NRW[i]=1}}});
  if(coreJ())LINE=coreLine(K); // ?core=java: the same line from java/physics ai/RacingLine.java
  else{LINE=new Float32Array(N);for(let i=0;i<N;i++)LINE[i]=clamp(-kl[i]*420,-(HWA[i]-1.8),HWA[i]-1.8);
  // relax a coarse copy of the line toward minimum bending (each point moves along its normal to the spot that
  // straightens its four neighbours), clamped to the track: this is what produces out-in-out
  {const M=Math.max(24,Math.round(N/Math.max(2,Math.round(12/DS)))),ix=new Int32Array(M),d=new Float64Array(M);
   for(let m=0;m<M;m++){ix[m]=Math.round(m*N/M)%N;d[m]=LINE[ix[m]]}
   const qx=m=>PX[ix[m]]+NX[ix[m]]*d[m],qz=m=>PZ[ix[m]]+NZ[ix[m]]*d[m];
   for(let it=0;it<900;it++)for(let m=0;m<M;m++){const a=(m-2+M)%M,b=(m-1+M)%M,c=(m+1)%M,e=(m+2)%M,i=ix[m];
     const tx=(4*(qx(b)+qx(c))-qx(a)-qx(e))/6,tz=(4*(qz(b)+qz(c))-qz(a)-qz(e))/6;
     const nd=(tx-PX[i])*NX[i]+(tz-PZ[i])*NZ[i],lim=HWA[i]-1.5;d[m]=clamp(d[m]+0.8*(nd-d[m]),-lim,lim)}
   const cr=(p0,p1,p2,p3,t)=>0.5*((2*p1)+(-p0+p2)*t+(2*p0-5*p1+4*p2-p3)*t*t+(-p0+3*p1-3*p2+p3)*t*t*t);
   const fine=new Float32Array(N);for(let i=0;i<N;i++){const f=i*M/N,m=Math.floor(f)%M,t=f-Math.floor(f),lim=HWA[i]-1.5;fine[i]=clamp(cr(d[(m-1+M)%M],d[m],d[(m+1)%M],d[(m+2)%M],t),-lim,lim)}
   LINE=smooth(fine,3);for(let i=0;i<N;i++)LINE[i]=clamp(LINE[i],-(HWA[i]-1.5),HWA[i]-1.5)}}
  HASH=new Map();for(let i=0;i<N;i++){const key=hashKey(PX[i],PZ[i]);let l=HASH.get(key);if(!l)HASH.set(key,l=[]);l.push(i)}
  let x0=1e9,x1=-1e9,z0=1e9,z1=-1e9;for(let i=0;i<N;i++){x0=Math.min(x0,PX[i]);x1=Math.max(x1,PX[i]);z0=Math.min(z0,PZ[i]);z1=Math.max(z1,PZ[i])}CX=(x0+x1)/2;CZ=(z0+z1)/2;RAD=Math.hypot(x1-x0,z1-z0)/2;BB=[x0,x1,z0,z1];
  // elevation profile. Aligned by distance along the lap: value k of the array sits k/K of a lap after the start line
  // (every array was taken along the same centre line, start line first, at even spacing), so start line meets start
  // line and the profile spans exactly one lap; Catmull-Rom in between. The older tracks (car-position telemetry) keep
  // their clean-up exactly as before; the five tracks added in 2.19 (terrain data, see ELEV_FIX) get their own
  {const ev=TRACK_ELEV[def.id];if(ev){const K=ev.length,rawY=new Float32Array(N);for(let i=0;i<N;i++){const f=i*DS/TL*K,a=Math.floor(f)%K,b=(a+1)%K;const t=f-Math.floor(f),e0=ev[(a-1+K)%K],e1=ev[a],e2=ev[b],e3=ev[(b+1)%K];rawY[i]=0.5*((2*e1)+(-e0+e2)*t+(2*e0-5*e1+4*e2-e3)*t*t+(-e0+3*e1-3*e2+e3)*t*t*t)}
    const F=ELEV_FIX[def.id];if(!F){PY=smooth(smooth(rawY,5),5);limitGrade()}
    else{let y=gaussLoop(rawY,F.sig);
      if(F.range){let mn=1e9,mx=-1e9;for(let i=0;i<N;i++){mn=Math.min(mn,y[i]);mx=Math.max(mx,y[i])}const k=F.range/Math.max(0.01,mx-mn);for(let i=0;i<N;i++)y[i]=mn+(y[i]-mn)*k}
      PY=y;for(let r=0;r<6;r++){capGrade(F.g);limitGrade()}}}}
  // banked corners: def.bank {a,b,deg} (or a list of them), a..b = the corner itself from entry to exit, as lap fractions.
  // BK holds tan(angle), signed so the outside of the corner is the high side; it is applied once, as a turn of the whole
  // cross-section about the centre line (bankY = tan x offset): road, kerbs, run-off and barriers all use it, the centre
  // line keeps its height (nothing is raised), and the car rolls with its four wheel contacts on that surface.
  // Ramps: 0 at 40 m before the entry, full at the entry, full to the exit, back to 0 at 40 m after it (smoothstep).
  // Every other corner keeps a flat (0) cross-slope. B.steep: a steep bowl with short run-off (see the barriers below)
  BK=new Float32Array(N);BKSTEEP=new Uint8Array(N);for(const B of (Array.isArray(def.bank)?def.bank:def.bank?[def.bank]:[])){const a=B.a*TL,b=B.b*TL,ramp=40,span=b-a+2*ramp;let ks=0;for(let i=Math.floor(a/DS);i<b/DS;i++)ks+=KS[i%N];const sg=Math.sign(ks)||1,tb=Math.tan(B.deg*Math.PI/180);
   for(let i=0;i<N;i++){const u=((i*DS-(a-ramp))%TL+TL)%TL;if(u>=span)continue;const w=clamp(Math.min(u,span-u)/ramp,0,1),v=sg*tb*w*w*(3-2*w);
     if(Math.abs(v)>Math.abs(BK[i])){BK[i]=v;if(B.steep)BKSTEEP[i]=1}}}
  // crossovers (figure-8): the higher branch becomes a bridge; top up the real gap to a drivable clearance
  XN=new Uint8Array(N);BR=new Uint8Array(N);const centers=[];
  for(let i=0;i<N;i+=2)forNear(PX[i],PZ[i],5,j=>{if(j>i&&cdist(i,j)>300&&(PX[i]-PX[j])**2+(PZ[i]-PZ[j])**2<25&&!centers.some(c=>cdist(c[1],j)<120))centers.push([i,j])});
  centers.forEach(([a,b])=>{const hi=PY[a]>=PY[b]?a:b,lo=hi===a?b:a,need=7.5-(PY[hi]-PY[lo]);
    for(let i=0;i<N;i++){const dd=cdist(i,hi)*DS;if(need>0&&dd<250)PY[i]+=need*(dd<50?1:0.5+0.5*Math.cos(Math.PI*(dd-50)/200));if(dd<75)BR[i]=1}
    for(let i=0;i<N;i++)if(Math.hypot(PX[i]-PX[hi],PZ[i]-PZ[hi])<45)XN[i]=1});
  if(centers.length)limitGrade();
  dewiggle();
  // barrier offsets, pulled in wherever another part of the circuit runs close by
  const sep=Math.ceil(1.7*(def.wall+HW+6)/DS),minW=HW+(def.tight||4);
  // a point at offset d belongs to this section only while it is closer to it than to any other section (plus a gap)
  // hg: extra gap per metre of height difference, so two sections at different heights leave room for a grass slope
  // between their run-off areas instead of meeting at a tall retaining wall
  const nearer=(i,side,d,m,hg=0)=>{const px=PX[i]+NX[i]*d*side,pz=PZ[i]+NZ[i]*d*side,r=d+m;let hit=false;forNear(px,pz,r+hg*12,j=>{if(!hit&&cdist(i,j)>sep&&!BR[j]){const rr=r+hg*Math.min(12,Math.abs(PY[i]-PY[j]));if((px-PX[j])**2+(pz-PZ[j])**2<rr*rr)hit=true}});return hit};
  const wallFor=(i,side)=>{if(BR[i])return minW;
    // narrow street: the barrier stands right behind a short kerb, no run-off at all; on the way in and out it moves
    // between its open-road place and that one over the same stretch as the road width (NRE)
    if(NRE[i]>0){const g=NRG[i];let d=HWA[i]+g;while(d>HWA[i]+g-0.3&&nearer(i,side,d,0.7))d-=0.1;if(NRE[i]>=0.999)return d;return lerp(wallOpen(i,side),d,NRE[i])}
    return wallOpen(i,side)};
  const wallOpen=(i,side)=>{let d=def.wall;while(d>minW&&nearer(i,side,d,1.6,1.6))d-=0.5;if(d>minW||!nearer(i,side,d,1.6))return Math.max(d,minW);
    // two sections really close (e.g. Monaco): share the gap with a barrier just off each road edge
    d=minW;while(d>HW+0.6&&nearer(i,side,d,0.7))d-=0.25;return Math.max(d,HW+0.6)};
  const wl=new Float32Array(N),wr=new Float32Array(N);for(let i=0;i<N;i++){wl[i]=wallFor(i,1);wr[i]=wallFor(i,-1)}
  // steep banked corners (B.steep) keep their run-off short, so the tilted plane does not climb (or sink) metres beyond the road
  // (the low, inner side shorter still: its edge sits below the road and the infield beside it)
  for(let i=0;i<N;i++)if(Math.abs(BK[i])>0.02&&BKSTEEP[i]){const f=clamp(Math.abs(BK[i])/0.2,0,1),hi=lerp(def.wall,HW+6,f),lo=lerp(def.wall,HW+3.5,f);
    wl[i]=Math.min(wl[i],Math.max(HW+3,BK[i]>0?hi:lo));wr[i]=Math.min(wr[i],Math.max(HW+3,BK[i]<0?hi:lo))}
  // width may only change gradually along the lap (0.3 m per metre), and never beyond the limits found
  const ero=a=>{const o=new Float32Array(N),sl=0.3*DS,K2=Math.ceil((def.wall-HW)/sl)+1;for(let i=0;i<N;i++){let m=1e9;for(let k=-K2;k<=K2;k++)m=Math.min(m,a[(i+k+N)%N]+Math.abs(k)*sl);o[i]=m}return o};
  // inside of a corner the barrier must stay short of the local centre of curvature, otherwise the run-off folds over itself
  // and the barrier ties itself in a knot. Beside the pit straight the gentler, smoothed limit is kept so the pit complex fits.
  // pit exit: as far down the start straight as it stays straight (30 m short of the first real corner), 150-320 m past the line
  if(!def.pitA){let d=150;for(let s0=0;s0<=420;s0+=DS){if(Math.abs(KS[Math.floor(s0/DS)%N])>1/170){d=s0-30;break}d=s0}def.pitA=Math.round(clamp(d,150,320)/5)*5}
  const Kl=smooth(K,1),inPitZone=i=>wrapS(i*DS+(def.pitB||230))<=(def.pitB||230)+(def.pitA||150);
  const limit=(raw,sgn,pitOld)=>{const a=Float32Array.from(raw);for(let i=0;i<N;i++){const old=pitOld&&inPitZone(i),src=old?KS:Kl,w=old?4:3;let km=0;for(let k=-w;k<=w;k++){const q=src[(i+k+N)%N];if(Math.abs(q)>Math.abs(km))km=q}
    if(Math.abs(km)>1e-4&&km*sgn<0){const R=1/Math.abs(km);a[i]=Math.min(a[i],Math.max(HW+1.5,old?Math.max(HW+1.2,0.85*R):Math.max(0.76*R,Math.min(HW+1.2,0.9*R))))}}return smooth(ero(a),2)};
  const WLn=limit(wl,1,false),WRn=limit(wr,-1,false);WL=limit(wl,1,true);WR=limit(wr,-1,true);
  // pit complex beside the start straight: pit wall, fast lane, working lane with team boxes, garages right behind
  {const a=wrapS(-(def.pitB||230)),len=(def.pitB||230)+(def.pitA||150),T=55,ix=s0=>Math.floor(wrapS(a+s0)/DS)%N,sm=x=>{x=clamp(x,0,1);return x*x*(3-2*x)};
   const hitCorr=(i,side,d,m)=>{const px=PX[i]+NX[i]*d*side,pz=PZ[i]+NZ[i]*d*side;let hit=false;forNear(px,pz,def.wall+m+2,j=>{if(!hit&&cdist(i,j)>sep&&!BR[j]&&Math.hypot(px-PX[j],pz-PZ[j])<Math.max(WL[j],WR[j])+m)hit=true});return hit};
   const room=side=>{const W=side>0?WL:WR;let m=HW+13;for(let s0=T;s0<=len-T;s0+=DS*2){const i=ix(s0);if(W[i]<def.wall-0.5)m=Math.min(m,W[i]);let d=m;while(d>HW+4&&hitCorr(i,side,d+6,1.5))d-=0.5;m=d}return m};
   const r1=room(1),r2=room(-1),side=def.pit||(r2>r1+1.5?-1:1),front=Math.min(HW+11.5,def.pit?(side>0?r1:r2):Math.max(r1,r2));if(side>0)WR=WRn;else WL=WLn;
   // tight corners: no barrier or strip run-off on the inside. The whole infield becomes one fan-shaped patch around a hub
   // (a tyre stack at the centre of the corner), so nothing can fold or curl up there.
   TGL=new Uint8Array(N);TGR=new Uint8Array(N);HUBS=[];
   for(const sd of [1,-1]){const W=sd>0?WL:WR,T=sd>0?TGL:TGR,cand=i=>!BR[i]&&!NRW[i]&&Math.abs(BK[i])<0.01&&KS[i]*sd<-1/200&&W[i]<HW+8&&!(sd===side&&inPitZone(i));
     let st=0;while(st<N&&cand(st))st++;if(st===N)continue;
     for(let c=1;c<=N;c++){const i0=(st+c)%N;if(!cand(i0))continue;let len=0;while(len<N&&cand((i0+len)%N))len++;
       let kmax=0;for(let q=0;q<len;q++)kmax=Math.max(kmax,Math.abs(KS[(i0+q)%N]));
       if(kmax>1/34&&len*DS>10){
         // the fan is clean when the outer ring of every row (just past the kerb) goes round the hub in order and short
         // of a full turn, and no row comes closer to the hub than the road can bend
         const ringA=(i,x,z)=>{const dh=Math.hypot(PX[i]-x,PZ[i]-z),ro=Math.min(HW+2.2,dh-1);return Math.atan2(PZ[i]+NZ[i]*sd*ro-z,PX[i]+NX[i]*sd*ro-x)};
         const fanOK=(s0,l0,x,z)=>{let sg=0,tot=0,pa=0;for(let q=-1;q<=l0;q++){const i=(s0+q+N)%N;if(BR[i]||Math.hypot(PX[i]-x,PZ[i]-z)<HW+3.2)return false;const an=ringA(i,x,z);
             if(q>-1){let da=an-pa;da-=2*Math.PI*Math.floor(da/(2*Math.PI)+0.5);if(Math.abs(da)>1e-4){if(!sg)sg=Math.sign(da);if(Math.sign(da)!==sg)return false}tot+=Math.abs(da)}pa=an}return tot<5.4};
         const lat=(a,b)=>Math.abs((PX[b]-PX[a])*NZ[a]-(PZ[b]-PZ[a])*NX[a]);
         // hub candidates, best first: (1) where the normals of the two end rows cross, so the run-off strips either side end
         // exactly on the fan's first and last edges; (2) for a 180-degree hairpin, half-way between an end row and the row
         // straight across from it; (3) the mean centre of curvature. If none gives a clean fan, trim the run and retry.
         let hub=null;
         for(let trim=0;trim<=Math.min(8,(len-6)>>1)&&!hub;trim++){const s0=(i0+trim)%N,l0=len-2*trim,cands=[];
           {const a=(s0-1+N)%N,b=(s0+l0)%N,anx=NX[a]*sd,anz=NZ[a]*sd,bnx=NX[b]*sd,bnz=NZ[b]*sd,ex=PX[b]-PX[a],ez=PZ[b]-PZ[a],den=anx*bnz-anz*bnx;
            if(Math.abs(den)>0.2){const t=(ex*bnz-ez*bnx)/den,u=(ex*anz-ez*anx)/den;if(t>HW+4&&u>HW+4&&t<70&&u<70)cands.push([PX[a]+anx*t,PZ[a]+anz*t,s0,l0,true])}
            for(const [fix,mv,dir] of [[a,b,1],[b,a,-1]])for(let k=-10;k<=10;k++){const o=(mv+k+N)%N,e0=dir>0?fix:o,e1=dir>0?o:fix,l1=((e1-e0+N)%N)-1;if(l1<6||l1>len+20)continue;
              if(NX[fix]*NX[o]+NZ[fix]*NZ[o]<-0.94&&lat(fix,o)<1.5){const cx=(PX[fix]+PX[o])/2,cz=(PZ[fix]+PZ[o])/2,t=(cx-PX[fix])*NX[fix]*sd+(cz-PZ[fix])*NZ[fix]*sd;
                if(t>HW+4&&t<70)cands.push([cx,cz,(e0+1)%N,l1,true])}}}
           {let x=0,z=0,n=0,km=0;for(let q=0;q<l0;q++)km=Math.max(km,Math.abs(KS[(s0+q)%N]));for(let q=0;q<l0;q++){const i=(s0+q)%N,k=Math.abs(KS[i]);if(k>0.6*km){const R=Math.min(1/k,60);x+=PX[i]+NX[i]*sd*R;z+=PZ[i]+NZ[i]*sd*R;n++}}
            if(n)cands.push([x/n,z/n,s0,l0,false])}
           for(const c of cands)if(fanOK(c[2],c[3],c[0],c[1])){hub=c;break}}
         if(hub){const [hx,hz,h0,hl,onN]=hub;let hy=0;for(let q=0;q<hl;q++){const i=(h0+q)%N;hy+=PY[i];T[i]=1;W[i]=Math.max(HW+2.4,Math.hypot(PX[i]-hx,PZ[i]-hz)-0.6)}hy/=hl;
           // the run-off strips either side end where the fan's flat outer half ends (half-way to the hub), then widen again
           const a=(h0-1+N)%N,b=(h0+hl)%N;
           for(const [e,dir] of [[a,-1],[b,1]]){const dh=Math.hypot(PX[e]-hx,PZ[e]-hz),ro=Math.min(HW+2.2,dh-1),we=onN?Math.max(ro,(ro+dh)/2-0.25):ro;
             for(let k=0;k<60;k++){const i=(e+dir*k+N*2)%N;if(T[i])break;W[i]=Math.min(W[i],we+0.3*DS*k)}}
           HUBS.push({x:hx,y:hy,z:hz,sd,i0:h0,len:hl,onN})}}
       c+=len-1}}
   // per hub: its rows (one before to one after the tight run), their road heights and prefix sums for hubRing()
   HUBKL=new Int16Array(N).fill(-1);HUBKR=new Int16Array(N).fill(-1);
   HUBS.forEach((h,hk)=>{h.rows=[];h.Y=[];for(let q=-1;q<=h.len;q++){const i=(h.i0+q+N)%N;h.rows.push(i);h.Y.push(PY[i])}
     h.R=h.rows.length;h.Ym=h.Y.reduce((x,y)=>x+y,0)/h.R;h.P=new Float64Array(h.R+1);for(let q=0;q<h.R;q++)h.P[q+1]=h.P[q]+h.Y[q];
     h.dh=h.rows.map(i=>Math.hypot(PX[i]-h.x,PZ[i]-h.z));h.ro=h.dh.map(d=>Math.min(HW+2.2,d-1));h.rO=h.rows.map((i,q)=>Math.hypot(PX[i]+NX[i]*h.sd*h.ro[q]-h.x,PZ[i]+NZ[i]*h.sd*h.ro[q]-h.z));
     // angle of every ray (hub -> ring 0 of its row), unwrapped and counted in the direction of travel
     {const ang=h.rows.map((i,q)=>Math.atan2(PZ[i]+NZ[i]*h.sd*h.ro[q]-h.z,PX[i]+NX[i]*h.sd*h.ro[q]-h.x)),w=a=>a-2*Math.PI*Math.floor(a/(2*Math.PI)+0.5);
      h.a0=ang[0];h.dir=Math.sign(w(ang[1]-ang[0]))||1;h.A=[0];for(let q=1;q<h.R;q++)h.A.push(h.A[q-1]+h.dir*w(ang[q]-ang[q-1]))}
     const HK=h.sd>0?HUBKL:HUBKR;for(let q=0;q<h.R-1;q++)HK[h.rows[q]]=hk});
   let dep=5;{let ok=true;while(ok&&dep<12){for(let s0=T;s0<=len-T&&ok;s0+=DS*3)if(hitCorr(ix(s0),side,front+dep+1,1.5))ok=false;if(ok)dep+=1}}
   const PW=HW+1.5,L0=PW+0.7,fast=clamp((front-L0)*0.45,2.6,3.8),L1=L0+fast,W=side>0?WL:WR;
   for(let s0=0;s0<=len;s0+=DS){const i=ix(s0),t=sm(Math.min(s0,len-s0)/T),lim=W[i]<def.wall-0.5?W[i]:1e9;W[i]=t>=1?front:Math.min(lerp(W[i],front,t),Math.max(lim,HW+4))}
   PIT={side,a,len,T,PW,L0,L1,front,dep,mid:(L1+front)/2,boxes:TEAMS.map((t,k)=>wrapS(-22-24*k)),room:[r1,r2]}}
  // straight-mode (X) zones: long low-curvature runs (radius over def.zk, 900 m unless the track says otherwise)
  ZONES=[];{let start=-1,zk=def.zk||900;const ok=i=>Math.abs(KS[i])<1/zk;let i0=0;while(ok(i0)&&i0<N-1)i0++;for(let c=0;c<=N;c++){const i=(i0+c)%N;if(ok(i)&&c<N){if(start<0)start=c}else if(start>=0){const len=(c-start)*DS;if(len>280){const a=(i0+start)%N,b=(i0+c)%N;ZONES.push({a:wrapS(a*DS+25),b:wrapS(b*DS-70),det:wrapS(a*DS-120),len})}start=-1}}}
  ZONES.sort((a,b)=>b.len-a.len);ZONES=ZONES.slice(0,4);OTDET=ZONES.reduce((m,z)=>Math.max(m,z.det),-1);
  SECT=[TL/3,2*TL/3];
  // gradient and vertical curvature (crests unload the tyres, compressions load them)
  {const g0=new Float32Array(N),v0=new Float32Array(N),w=4;for(let i=0;i<N;i++){g0[i]=(PY[(i+1)%N]-PY[(i-1+N)%N])/(2*DS);v0[i]=clamp((PY[(i+w)%N]-2*PY[i]+PY[(i-w+N)%N])/((w*DS)*(w*DS)),-0.006,0.006)}GR=smooth(g0,2);VK=smooth(v0,4)}
  let ymin=1e9,ymax=-1e9,ysum=0;for(let i=0;i<N;i++){ymin=Math.min(ymin,PY[i]);ymax=Math.max(ymax,PY[i]);ysum+=PY[i]}HAVG=ysum/N;HRANGE=ymax-ymin;
  // terrain model: flat across each track corridor, inverse-distance blend between sections, fading to the mean far away
  TCELL=clamp((Math.max(BB[1]-BB[0],BB[3]-BB[2])+900)/300,6,12);TR0=def.wall+3+TCELL*1.5;
  CAPH=new Map();for(let i=0;i<N;i+=2)if(!BR[i]){const key=Math.floor(PX[i]/30)+','+Math.floor(PZ[i]/30);let l=CAPH.get(key);if(!l)CAPH.set(key,l=[]);// each side has its own height: on a banked corner the low inner side keeps the ground under its edge, the raised outer
  // side lets the ground come up behind its barrier like an embankment (instead of a drop of several metres behind the wall)
  const bk=BK[i],lo=PY[i]-0.45-Math.abs(bk)*(Math.max(WL[i],WR[i])+1);
  l.push(PX[i],PZ[i],bk>0?PY[i]-0.45+bk*(WL[i]+1):lo,WL[i]+1,WR[i]+1,NX[i],NZ[i],bk<0?PY[i]-0.45-bk*(WR[i]+1):lo,PY[i]-0.45)}
  // (around a raised banked corner the ground follows the low inner edge, not the built-up centre line)
  {const xs=[],zs=[],ys=[];for(let i=0;i<N;i+=6)if(!BR[i]){xs.push(PX[i]);zs.push(PZ[i]);ys.push(PY[i]-(BKSTEEP[i]?Math.abs(BK[i])*(HW+4):0))}TSX=Float32Array.from(xs);TSZ=Float32Array.from(zs);TSY=Float32Array.from(ys)}
}
function terrainH(x,z){let best=1e18,sw=0,sy=0;const n=TSX.length;
  for(let k=0;k<n;k++){const dx=x-TSX[k],dz=z-TSZ[k],d2=dx*dx+dz*dz;if(d2<best)best=d2;const e=Math.sqrt(d2)+20;const w=1/(e*e*e*e);sw+=w;sy+=w*TSY[k]}
  const dn=Math.sqrt(best),f=clamp((dn-150)/300,0,1);let h=lerp(sy/sw,HAVG,f*f*(3-2*f));
  // never rise above any road within reach: the ground stays below the asphalt and may rise (0.7 m per metre) only
  // from 1 m behind the run-off edge (the drawn mesh is also carved under every surface, see buildTrackScene)
  // and never drop into a pit beside it either: within reach of a road it stays at most ~1 m under the run-off and then
  // falls away like an embankment (0.5 m per metre). Where two roads at different heights meet, the cap (lower road) wins.
  let cap=1e9,flo=-1e9;const gx=Math.floor(x/30),gz=Math.floor(z/30);for(let a=-3;a<=3;a++)for(let b=-3;b<=3;b++){const l=CAPH.get((gx+a)+','+(gz+b));if(l)for(let q=0;q<l.length;q+=9){const d=Math.hypot(x-l[q],z-l[q+1]),lf=(x-l[q])*l[q+5]+(z-l[q+1])*l[q+6]>0,e=Math.max(0,d-(lf?l[q+3]:l[q+4])),y=lf?l[q+2]:l[q+7];
    const c=y+0.7*e;if(c<cap)cap=c;const f=y-(y>l[q+8]+0.01?0.4:1)-0.5*e;if(f>flo)flo=f}}
  return Math.min(Math.max(h,flo),cap)}
const wrapS=s=>((s%TL)+TL)%TL;
const pitRel=s=>wrapS(s-PIT.a);
const inPit=c=>{const r=pitRel(c.s);return r>PIT.T&&r<PIT.len-PIT.T&&c.d*PIT.side>PIT.PW};
function at(s,d,out){s=wrapS(s);const f=s/DS,i=Math.floor(f)%N,j=(i+1)%N,t=f-Math.floor(f);const x=lerp(PX[i],PX[j],t),z=lerp(PZ[i],PZ[j],t);let tx=lerp(TX[i],TX[j],t),tz=lerp(TZ[i],TZ[j],t);const l=Math.hypot(tx,tz);tx/=l;tz/=l;out.x=x+tz*d;out.z=z-tx*d;out.y=surfY(i,t)+bankY(lerp(BK[i],BK[j],t),d);out.h=Math.atan2(tx,tz);out.i=i;return out}
// height of whatever surface is under track position (s,d): road / kerb / run-off plane, or a tight corner's infield fan
const _gy={};
function groundY(s,d){at(s,d,_gy);const i=_gy.i,hk=(d>0?HUBKL:HUBKR)[i],h=hk>=0?HUBS[hk]:null;if(!h||!h.rows)return _gy.y;
  {const q=(i-h.rows[0]+N)%N,t=clamp((wrapS(s)/DS-Math.floor(wrapS(s)/DS)),0,1);if(Math.abs(d)<=lerp(h.ro[q],h.ro[q+1],t))return _gy.y}
  // which ray pair the point lies between (by its angle around the hub), and how far in towards the hub
  const x=_gy.x-h.x,z=_gy.z-h.z,r=Math.hypot(x,z);let a=Math.atan2(z,x)-h.a0;a=h.dir*(a-2*Math.PI*Math.floor(a/(2*Math.PI)+0.5));
  // outside the first / last ray: the run-off strip (outer half) or the fan's sloping end skirt (inner half, ~1 m per 4 m)
  if(a<0||a>h.A[h.R-1]){const e=a<0?0:h.R-1,da=a<0?-a:a-h.A[h.R-1],rr=r*Math.cos(da),off=r*Math.sin(da);if(da>Math.PI/2||rr>=h.rO[e]*(h.onN?HUB_F0:1)-0.3)return _gy.y;
    const kf=clamp((1-rr/h.rO[e])*HUB_K,0,HUB_K),k0=Math.min(HUB_K-1,Math.floor(kf));return lerp(hubRing(h,e,k0),hubRing(h,e,k0+1),kf-k0)-0.25*Math.min(off,4)}
  let q=0;while(q<h.R-2&&h.A[q+1]<a)q++;const t=clamp((a-h.A[q])/Math.max(1e-6,h.A[q+1]-h.A[q]),0,1);
  const rq=lerp(h.rO[q],h.rO[q+1],t);if(r>=rq)return lerp(h.Y[q],h.Y[q+1],t);
  const kf=(1-r/rq)*HUB_K,k0=Math.min(HUB_K-1,Math.floor(kf)),u=kf-k0;
  const y0=lerp(hubRing(h,q,k0),hubRing(h,q,k0+1),u),y1=lerp(hubRing(h,q+1,k0),hubRing(h,q+1,k0+1),u);return lerp(y0,y1,t)}
// any per-sample value at track distance s, linear between the two samples either side (never the nearest sample's)
function lerpS(arr,s){s=wrapS(s);const f=s/DS,i=Math.floor(f)%N;return lerp(arr[i],arr[(i+1)%N],f-Math.floor(f))}
// track coordinates of a world point, continuous between samples. The base point and the tangent are both interpolated
// between the two samples either side, exactly as at() builds them, so trackPos is at()'s inverse: Newton steps on
// (point - base(t)) . tangent(t) = 0, moving to the neighbouring segment when t leaves [0,1].
// out: s (along the lap), d (across, + = left), i (segment start sample), t (0..1 within it), tx/tz (unit tangent)
function trackPos(x,z,guess,out){let i=nearest(x,z,guess,24);if((x-PX[i])*TX[i]+(z-PZ[i])*TZ[i]<0)i=(i-1+N)%N;let t=0.5,bx=0,bz=0,tx=0,tz=1;
  for(let it=0;it<8;it++){const j=(i+1)%N;bx=PX[i]+(PX[j]-PX[i])*t;bz=PZ[i]+(PZ[j]-PZ[i])*t;tx=TX[i]+(TX[j]-TX[i])*t;tz=TZ[i]+(TZ[j]-TZ[i])*t;const l=Math.hypot(tx,tz)||1;tx/=l;tz/=l;
    const ex=x-bx,ez=z-bz,f=ex*tx+ez*tz;if(Math.abs(f)<1e-5)break;
    const fp=-((PX[j]-PX[i])*tx+(PZ[j]-PZ[i])*tz)+(ex*(TX[j]-TX[i])+ez*(TZ[j]-TZ[i]));let tn=t-f/(fp<-1e-3?fp:-DS);
    if(tn<0&&it<6){i=(i-1+N)%N;t=Math.min(1,tn+1);continue}if(tn>1&&it<6){i=j;t=Math.max(0,tn-1);continue}t=clamp(tn,0,1)}
  out.i=i;out.t=t;out.tx=tx;out.tz=tz;out.s=wrapS((i+t)*DS);out.d=(x-bx)*tz-(z-bz)*tx;return out}
// ground under a world point: its own (interpolated) track position, then groundY. Used for the wheels, because near
// a tight corner "1.7 m ahead along the track" is not where the axle really is when the car is off the line
const _ga={};function groundAt(x,z,guess){trackPos(x,z,guess,_ga);return groundY(_ga.s,_ga.d)}
function nearest(x,z,guess,win){let best=1e18,bi=guess;for(let k=-win;k<=win;k++){const i=(guess+k+N)%N;const dx=x-PX[i],dz=z-PZ[i];const d=dx*dx+dz*dz;if(d<best){best=d;bi=i}}return bi}
const inZone=(s,z)=>z.a<z.b?(s>=z.a&&s<=z.b):(s>=z.a||s<=z.b);
const zoneAt=s=>{for(let k=0;k<ZONES.length;k++)if(inZone(s,ZONES[k]))return k;return -1};

/* ---- powertrain ---- */
const ersTaper=(vk,ot)=>ot?(vk<337?1:Math.max(0,1-(vk-337)/18)):(vk<290?1:Math.max(0,1-(vk-290)/50));
const RATIO={short:0.94,std:1,long:1.06};
const gearTop=(g,ratio)=>352*ratio*Math.pow(g/8,0.7);            // km/h at the 12,000 rpm limiter
const rpmFor=(vk,g,ratio)=>Math.max(4000,vk/gearTop(g,ratio)*PHY.rev);
const powerFrac=rpm=>rpm>=PHY.rev+60?0:clamp(0.32+0.68*(rpm-4000)/6500,0.32,1);
function cornerSpeed(R,mu,ClA){const k=0.5*PHY.rho*ClA/PHY.m;const den=1-mu*k*R;return den<=0.02?200:Math.sqrt(mu*PHY.g*R/den)}
// ?core=java: the speed profile comes from java/physics ai/RacingLine.java (the same numbers)
const coreJ=()=>typeof CORE!=='undefined'&&CORE.java;
function buildProfile(team){if(coreJ())return coreProfile(team);const prof=new Float32Array(N);const mu=PHY.mu*team.grip;
  for(let i=0;i<N;i++){const R=Math.abs(KS[i])>1e-6?1.3/Math.abs(KS[i]):1e6;prof[i]=Math.min(cornerSpeed(R,mu+Math.abs(BK[i]),PHY.ClA_Z),100)}
  for(let pass=0;pass<2;pass++)for(let c=0;c<N;c++){const i=c,j=(c+1)%N;const v=prof[i];const z=zoneAt(i*DS)>=0;const CdA=z?PHY.CdA_X:PHY.CdA_Z;const P=(PHY.ice+PHY.ers*ersTaper(v*3.6,false)*0.85)*team.power;const k=0.5*PHY.rho*PHY.ClA_Z/PHY.m;const trac=mu*(PHY.g+k*v*v)*0.62;const a=Math.min(P/Math.max(v,4)/PHY.m,trac)-0.5*PHY.rho*CdA*v*v/PHY.m-PHY.Crr*PHY.g-PHY.g*GR[i];const vn=Math.sqrt(Math.max(1,v*v+2*a*DS));if(prof[j]>vn)prof[j]=vn}
  for(let pass=0;pass<2;pass++)for(let c=N-1;c>=0;c--){const i=c,j=(c+1)%N;const v=prof[j];const k=0.5*PHY.rho*PHY.ClA_Z/PHY.m;const a=Math.max(3,mu*(PHY.g+k*v*v)+0.5*PHY.rho*PHY.CdA_Z*v*v/PHY.m+PHY.g*GR[i]);const vp=Math.sqrt(v*v+2*a*DS);if(prof[i]>vp)prof[i]=vp}
  return prof}

const $=id=>document.getElementById(id);
const VERSION='3.0.0-alpha.3';
const ls={get(k){try{return localStorage.getItem(k)}catch(e){return null}},set(k,v){try{localStorage.setItem(k,v)}catch(e){}}};
