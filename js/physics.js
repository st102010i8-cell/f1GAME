'use strict';
/* Grid 2026 — 玩家車的介面常數與按鈕（物理本身在 Java：java/physics car/CarCore，經 corebridge.js） */
/* ================= PLAYER CAR: UI ================= */
// one-shot button presses for the next physics step (X-mode, a gear change), cleared once Java has run it
let xPress=false,shiftReq=0;
const LAUNCH_LO=10500,LAUNCH_HI=11500;
const clutchOn=()=>settings.assist.launch!=='auto'&&opts.mode==='race'&&!tut;
const clutchPhase=()=>state==='race'&&clutchOn()&&!!player&&!FORM.on&&(raceT<0||player.launchPend); // not on the formation lap: the launch is for the lights
const TYRES={S:{k:'S',n:'軟胎',grip:1.08,wear:2.8,heat:1.25,col:'#e8353b'},M:{k:'M',n:'中性胎',grip:1,wear:1,heat:1,col:'#f2c230'},H:{k:'H',n:'硬胎',grip:0.94,wear:0.45,heat:0.8,col:'#e8edf3'}};
// tyre temperature (degC) and life bands, shared with the grip model (Java), the HUD's tyre panel and the track-screen guide:
// full grip between TY_BEST; the HUD shows blue below TY_HUD[0], green up to TY_HUD[1], orange up to TY_HUD[2], red above;
// below TY_LIFE_LOW of the life left the grip falls off quickly and the pit wall calls the car in
const TY_BEST=[85,105],TY_HUD=[75,110,118],TY_COL={cold:'#4aa3ff',ok:'#35d873',warm:'#f59a3c',hot:'#ef4444'},TY_LIFE_LOW=0.4;
const tyHudCol=T=>T<TY_HUD[0]?TY_COL.cold:T<=TY_HUD[1]?TY_COL.ok:T<=TY_HUD[2]?TY_COL.warm:TY_COL.hot;
const newTyres=k=>({comp:TYRES[k]?k:'M',w:[0,0,0,0],T:[80,80,80,80],warned:false});
// four deployment modes; each keeps its own ±20% trim. Overtake needs the 1-second detection (Java: race/Timing)
const ERS_MODES=[{n:'無',full:'無 · 全力回收',kw:0},{n:'中',full:'中 · 均衡',kw:140},{n:'快',full:'快 · 最快圈',kw:220},{n:'超',full:'超 · 常規上限',kw:280}];
const OT_KW=315;let otOn=false;
const deployKW=()=>otOn?(player&&player.otAvail?350:OT_KW):ERS_MODES[settings.setup.mode].kw;
const otText=()=>player&&player.otAvail?'OT OVERRIDE · 100% · 350 kW · 不回充':'OT ACTIVE · 90% · 315 kW · 不回充';
const buzz=p=>{try{if(navigator.vibrate)navigator.vibrate(p)}catch(e){}};
function setMode(m){const S=settings.setup;m=clamp(m|0,0,3);if(m===S.mode)return;S.mode=m;saveSettings();buzz(15);toast(ERS_MODES[m].full+' · '+ERS_MODES[m].kw+' kW'+(otOn?'（OT 開啟中）':''))}
function cycleMode(d){setMode(settings.setup.mode+d)}
function toggleOT(){if(FORM.on&&state==='race'){toast('暖胎圈不可使用 OT');buzz(20);return}if(!otOn&&player&&player.soc<=PHY.batt*0.01){toast('電池沒電，OT 開不了');buzz(20);return}otOn=!otOn;buzz(otOn?[40,30,90]:15);toast(otOn?otText():'OT 關閉 · 回到「'+ERS_MODES[settings.setup.mode].n+'」'+ERS_MODES[settings.setup.mode].kw+' kW')}

// stuck: back onto the middle of the track, standing (Java: Race.reset)
function resetPlayer(){wAng=wTgt=0;raceReset()}
