'use strict';
/* Grid 2026 — HUD */
/* ================= HUD ================= */
const rowsEl=$('rows');const rowEls=[];for(let k=0;k<10;k++){const r=document.createElement('div');r.className='trow';r.innerHTML='<span class="p"></span><span class="chip"></span><span class="code"></span><span class="gap"></span>';rowsEl.appendChild(r);rowEls.push(r)}
// phones: the timing tower shows the top 3 plus you until tapped; the map folds to a small tab when tapped
let towerFull=false,lapB=0,clL=-1;
// cockpit view: the steering wheel's own display shows shift lights, gear, speed and battery (player car only)
function wheelScreen(p){if(camMode!==1||!p||!p.model||!p.model.scr)return;const m=p.model;
  if(!m.scrCtx){const cv=document.createElement('canvas');cv.width=256;cv.height=150;m.scrCtx=cv.getContext('2d');m.scrTex=new THREE.CanvasTexture(cv);
    const dark=m.scr.material,face=new THREE.MeshBasicMaterial({map:m.scrTex});m.scr.material=[dark,dark,dark,dark,dark,face];m.own.push(m.scrTex,face)}
  const c=m.scrCtx,rpm=p.rpm||4000,lit=Math.round(clamp((rpm-7600)/(PHY.rev-7600),0,1)*12),soc=clamp(p.soc/PHY.batt,0,1),g=p.gear||1;
  // the cockpit rim hides the lower part of the screen from the driver's eye, so everything that matters sits in the top 60 %
  c.fillStyle='#061018';c.fillRect(0,0,256,150);
  for(let k=0;k<12;k++){c.fillStyle=k<lit?(k<4?'#35d873':k<8?'#ff4141':'#5aa0ff'):'#18232e';c.beginPath();c.arc(22+k*19.3,12,7,0,7);c.fill()}
  c.textBaseline='middle';c.fillStyle='#fff';c.textAlign='center';c.font='800 62px Arial,sans-serif';c.fillText(p.v<-0.3?'R':String(g),128,54);
  c.textAlign='left';c.font='700 30px Arial,sans-serif';c.fillText(String(Math.round(Math.abs(p.v)*3.6)),10,48);c.font='600 12px Arial,sans-serif';c.fillStyle='#8794a3';c.fillText('KPH',12,72);
  c.textAlign='right';c.fillStyle=otOn?'#ff5ad1':'#ffd23f';c.font='700 24px Arial,sans-serif';c.fillText(Math.round(soc*100)+'%',248,48);c.font='600 12px Arial,sans-serif';c.fillStyle='#8794a3';c.fillText(otOn?'OT':'ERS '+ERS_MODES[settings.setup.mode].n,248,72);
  c.fillStyle='#18232e';c.fillRect(10,86,236,7);c.fillStyle=otOn?'#ff5ad1':'#ffd23f';c.fillRect(10,86,236*soc,7);m.scrTex.needsUpdate=true}
// the map sits right under the timing panel and the tyre panel right beside the gauge, whatever their current size
function hudLayoutVars(){const st=document.documentElement.style,l=$('lap'),c=$('cluster');
  if(!l.hidden){const b=Math.round(l.getBoundingClientRect().bottom);if(b>0&&b!==lapB){lapB=b;st.setProperty('--lapB',b+'px');if(typeof scheduleTouchCheck==='function')scheduleTouchCheck()}}
  if(!c.hidden){const x=Math.round(c.getBoundingClientRect().left);if(x!==clL){clL=x;st.setProperty('--clL',x+'px');if(typeof scheduleTouchCheck==='function')scheduleTouchCheck()}}}$('tower').addEventListener('click',()=>{towerFull=!towerFull});
$('mini').addEventListener('click',()=>{if(!touchEdit){document.body.classList.toggle('miniOff');applyHudLayout()}}); // folded / unfolded: its box changes
const mini=$('miniC'),mctx=mini.getContext('2d');let mB;
function buildMiniPath(){let x0=1e9,x1=-1e9,z0=1e9,z1=-1e9;for(let i=0;i<N;i++){x0=Math.min(x0,PX[i]);x1=Math.max(x1,PX[i]);z0=Math.min(z0,PZ[i]);z1=Math.max(z1,PZ[i])}const sc=Math.min((mini.width-40)/(x1-x0),(mini.height-40)/(z1-z0));mB={x0,z0,sc,ox:(mini.width-(x1-x0)*sc)/2,oz:(mini.height-(z1-z0)*sc)/2};
  miniPath=new Path2D();for(let i=0;i<=N;i+=3){const [x,y]=mp(PX[i%N],PZ[i%N]);i?miniPath.lineTo(x,y):miniPath.moveTo(x,y)}miniPath.closePath();
  miniZones=new Path2D();ZONES.forEach(z=>{const len=wrapS(z.b-z.a);for(let d=0;d<=len;d+=10){const p=at(z.a+d,0,{});const [x,y]=mp(p.x,p.z);d?miniZones.lineTo(x,y):miniZones.moveTo(x,y)}})}
const mp=(x,z)=>[mB.ox+(x-mB.x0)*mB.sc,mB.oz+(z-mB.z0)*mB.sc];
function drawMini(){const c=mctx;c.clearRect(0,0,mini.width,mini.height);c.lineCap='round';c.lineJoin='round';
  c.strokeStyle='#3a4552';c.lineWidth=7;c.stroke(miniPath);c.strokeStyle='#f2b33d';c.lineWidth=3;c.stroke(miniZones);
  {const [x,y]=mp(PX[0],PZ[0]);c.fillStyle='#e8edf3';c.fillRect(x-2,y-2,5,5)}
  cars.forEach(o=>{if(o.me)return;const [x,y]=mp(o.x,o.z);c.fillStyle=o.team.base;c.strokeStyle='#0b1016';c.lineWidth=1.5;c.beginPath();c.arc(x,y,4.5,0,7);c.fill();c.stroke()});
  // formation lap: the player's grid slot (yellow on the way, green once parked), with a ring pulsing round it
  if(FORM.on&&player){const sl=gridSlot(player.gp),q=at(sl.s,sl.d,{}),[x,y]=mp(q.x,q.z),ok=player.fParked,t=performance.now()/1000;
    if(!ok){c.strokeStyle='rgba(255,204,26,'+(0.9-0.8*(t%1.2)/1.2).toFixed(2)+')';c.lineWidth=2;c.beginPath();c.arc(x,y,6+9*(t%1.2)/1.2,0,7);c.stroke()}
    c.save();c.translate(x,y);c.rotate(-q.h+Math.PI);c.fillStyle=ok?'#2fe06a':'#ffcc1a';c.strokeStyle='#0b1016';c.lineWidth=1.5;c.fillRect(-3.5,-5.5,7,11);c.strokeRect(-3.5,-5.5,7,11);c.restore()}
  {const [x,y]=mp(player.x,player.z);c.fillStyle='#f2b33d';c.strokeStyle='#fff';c.lineWidth=2;c.beginPath();c.arc(x,y,6,0,7);c.fill();c.stroke()}}
let hudT=0,blink=0,camLayoutDue=false;const hudOrd=[]; // camLayoutDue: set on a view switch, so the touch layout is redone in that same frame
const REV_C=2*Math.PI*94*0.75,SOC_C=2*Math.PI*82*0.75;
{let h='';for(let k=0;k<=13;k++){const a=(135+270*k/13)*Math.PI/180,c=Math.cos(a),s=Math.sin(a);h+=`<line x1="${(110+c*100.5).toFixed(1)}" y1="${(110+s*100.5).toFixed(1)}" x2="${(110+c*105).toFixed(1)}" y2="${(110+s*105).toFixed(1)}" stroke="${k>=12?'#ff4141':'#8794a3'}" stroke-width="${k%2?1:2}"/>`}$('ticks').innerHTML=h}
function updateHUD(dt){const p=player;const vk=Math.round(Math.abs(p.v)*3.6);blink+=dt;
  $('spd').textContent=vk;
  const man=settings.assist.gearbox==='manual';
  $('gear').textContent=p.v<-0.2?'R':String(p.gear);$('rpm').textContent=Math.round(p.rpm/100)*100+' RPM';$('gearMode').textContent=man?'MANUAL':'AUTO';
  const rev=$('revFg');rev.setAttribute('stroke-dasharray',(clamp(p.rpm/13000,0,1)*REV_C).toFixed(1)+' 600');rev.setAttribute('stroke',p.rpm>=11650?'#b45cff':p.rpm>=10800?'#ff4141':p.rpm>=9800?'#35d873':'#e8edf3');
  $('gear').classList.toggle('shift',man&&p.rpm>=11650&&(blink*10|0)%2===0);
  const sf=p.soc/PHY.batt,sa=$('socArc');sa.setAttribute('stroke-dasharray',(sf*SOC_C).toFixed(1)+' 600');sa.setAttribute('stroke',p.otActive?((blink*6|0)%2?'#ff5ad1':'#ff9be6'):sf<0.15?'#ff4141':p.ersP<-1?'#35d873':'#ffd23f');sa.setAttribute('stroke-width',p.otActive?7:4);
  $('thrB').style.height=Math.max(input.thr,input.thrT)*100+'%';$('brkB').style.height=Math.max(input.brkK,input.brkT)*100+'%';
  const zi=zoneAt(p.s);$('mX').textContent=p.inPit?'PIT 80':'X-MODE';$('mX').className='chip'+(p.inPit||p.aero>=0.5?' on':zi>=0&&!FORM.on?' ready':'');$('mOT').className='chip ot'+(otOn?' on':p.otAvail?' ready':'');
  {const S2=settings.setup,m=S2.mode;$('mERS').textContent=otOn?(p.otActive?'OT OVERRIDE 100% · 350 kW':'OT ACTIVE 90% · 315 kW')+' · 電量 '+Math.round(sf*100)+'%':'ERS '+Math.round(sf*100)+'% · '+deployKW()+' kW';$('mERS').classList.toggle('otc',p.otActive);const d=$('mDep'),tm=$('tMode');d.classList.toggle('otc',p.otActive);for(let k=0;k<4;k++){d.children[k].className=k===m?'on':'';tm.children[3-k].className=k===m?'cur':''}$('tOT').classList.toggle('act',otOn);$('tOT').classList.toggle('ovr',!!p.otAvail);$('mERS').classList.toggle('ota',otOn&&!p.otActive);}
  {const ty=p.tyre;if(ty){const cp=TYRES[ty.comp];let at=0;for(let w=0;w<4;w++){const T=ty.T[w],e=$('ty'+w);at+=T;e.textContent=Math.round((1-ty.w[w])*100);e.style.background=tyHudCol(T)}$('tyC').textContent=cp.k;$('tyC').style.borderColor=cp.col;$('tyT').textContent=Math.round(at/4)+'°C'}
   // brakes: cold below about 250 degC (blue), working range green, very hot (over 950 degC) orange
   if(p.bT!=null){const b=$('bkT'),T=Math.round(p.bT);b.textContent='煞 '+T+'°';b.style.color=T<250?'#4aa3ff':T<=950?'#35d873':'#f59a3c'}}
  hudT-=dt;if(hudT>0)return;hudT=0.12;

  formHud(false);
  // the running order and the gaps come from Java (Timing.order: grid order on the formation lap, finishers first)
  const ord=raceOrder(),order=hudOrd;order.length=ord.length;for(let k=0;k<ord.length;k++)order[k]=ord[k].c;
  const myPos=order.indexOf(p)+1;$('pos').textContent='P'+myPos;
  if(p.lastPos&&myPos<p.lastPos&&raceT>3)radio(`超車成功，現在 P${myPos}`,'pos',4);p.lastPos=myPos;
  {const me=order.indexOf(p),tt=opts.mode==='tt';$('tower').classList.toggle('tt',tt);let hid=0,prevH=false;rowEls.forEach((r,k)=>{const cp=camMode===1,cmp=document.body.classList.contains('compact'),far=cp?(cmp?k!==me:Math.abs(k-me)>1):(k>=3&&Math.abs(k-me)>1),h=tt||k>=order.length||(!towerFull&&far); /* cockpit: fewer rows so the tower stays above the halo */r.hidden=h;if(h&&k<order.length&&!tt)hid++;r.dataset.gap=!h&&prevH&&k<order.length?'1':'';prevH=h});const tw=$('tower');tw.classList.toggle('cut',hid>0);tw.classList.toggle('full',towerFull&&order.length>4)}
  hudLayoutVars();wheelScreen(p);if(camLayoutDue){camLayoutDue=false;resolveTouchOverlaps()}
  order.forEach((c,k)=>{const r=rowEls[k];r.className='trow'+(c.me?' me':'');r.children[0].textContent=k+1;r.children[1].style.background=c.team.base;r.children[2].textContent=c.code;
    let g='';if(FORM.on)g=k===0?'暖胎圈':'—';else if(k===0)g=c.finished?'FINISH':'LEADER';else{const gg=ord[k].gap;g=gg==null?'—':'+'+gg.toFixed(1)}r.children[3].textContent=g});
  if(opts.mode==='tt'){$('tLap').textContent=p.laps<0?'暖胎':p.laps+1;$('tTot').textContent='計時'}else if(FORM.on){$('tLap').textContent='暖胎';$('tTot').textContent=opts.laps}else{$('tLap').textContent=clamp(p.laps+1,1,opts.laps);$('tTot').textContent=opts.laps}
  $('lapNow').textContent=FORM.on?'暖胎圈':raceT>0?fmt(raceT-p.lapStart):'0:00.000';
  $('lastLap').textContent=fmt(p.lapTimes[p.lapTimes.length-1]);$('bestLap').textContent=fmt(p.best);$('fastLap').textContent=fastest.car?fmt(fastest.t)+' '+fastest.car.code:'—';
  ['s1','s2','s3'].forEach((id,k)=>{const e=$(id);const col=p.secCol[k];e.className='sec '+col;e.textContent=col==='idle'?'S'+(k+1):p.secT[k].toFixed(2)});
  drawMini()}
