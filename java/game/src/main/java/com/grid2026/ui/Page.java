package com.grid2026.ui;

import com.grid2026.bridge.Dom;

/**
 * 建立網頁內容（index.html 只載入程式，畫面全部由這裡放進去）：字型、整份樣式表（原版 css/style.css 原文）、
 * Java 版自己的少量樣式（版本標籤）、比賽畫面與選單、暫停、結算、設定畫面的標記（都是原版 index.html 原文）。
 */
public final class Page {
    private Page() {
    }

    /** 版本（畫面左下角、更新紀錄）。 */
    public static final String VERSION = "4.0.0-alpha.132";

    /** Java 版另外加的樣式：左下角版本標籤、後照鏡框、「後方」標籤、向後看按鈕（3.3）。 */
    static final String EXTRA = "*{touch-action:manipulation}\n#tlCnt{padding:3px 10px 4px;font:600 11px var(--f-body);color:var(--dim);border-bottom:1px solid var(--rule)}\n#tlCnt.warm{color:var(--signal)}\n#tlCnt.hot{color:#ff7a6b}\nbody.compact #tlCnt{padding:1px 7px 2px;font-size:9.5px}\n"
            + "#lastLap.bad{color:#ff8f80}\n#menu :is(.ctaSum,.disclaim):not(#z){background-color:rgba(9,12,16,.62);box-shadow:0 0 0 3px rgba(9,12,16,.62)}\n"
            + ".trow{position:relative}\n.trow .pen{position:absolute;left:calc(100% + 4px);top:50%;transform:translateY(-50%);font:700 10px/1 var(--f-mono);color:#fff;background:#c93628;border-radius:4px;padding:2px 4px}\nbody.compact .trow .pen{font-size:9px;padding:1px 3px}\n"
            + "#results .penS,#results .penBtn{display:block;font:600 11px/1.4 var(--f-body);color:#ff8f80;white-space:normal}\n#results .penBtn{background:none;border:0;padding:4px 0;text-align:left;cursor:pointer;min-height:24px;text-decoration:underline;text-underline-offset:3px}\n"
            + "#penRow ul{margin:2px 0 6px;padding-left:1.1em;font:500 12px/1.65 var(--f-body);color:var(--ink);white-space:normal}\n#results tr.more{cursor:pointer}\n#results tr#penRow td{white-space:normal}\n"
            + "#j26Ver{position:fixed;z-index:70;left:calc(8px + var(--sal));bottom:calc(4px + var(--sab));font:600 11px var(--f-mono);"
            + "letter-spacing:.06em;color:rgba(232,237,243,.6);pointer-events:none;text-shadow:0 1px 2px rgba(0,0,0,.6)}\n"
            // 4.0.0-alpha.20：手機直拿比賽（原本按鈕、儀表、無線電文字互相重疊）：踏板變矮，儀表與輪胎移到上方的天空，無線電用整個寬度
            + "@media (orientation:portrait) and (max-width:600px){\n"
            + "  body.compact.touching:not(#z){--brkW:78px;--thrW:78px;--gapP:12px}\n"
            + "  body.compact.touching:not(#z) #touch > #tThr,body.compact.touching:not(#z) #touch > #tBrake{height:min(210px,26vh)}\n"
            + "  body.compact.touching:not(#z) #radio,body.compact.touching:not(#z) #toast{top:calc(var(--st) + 188px);left:50%;width:max-content;max-width:calc(100vw - 24px);white-space:normal}\n"
            + "  body.compact.touching:not(#z) #cluster{top:calc(var(--st) + 232px);bottom:auto;left:50%;right:auto;transform:translateX(-50%) scale(.5);transform-origin:top center}\n"
            + "  body.compact.touching:not(#z) #tyreHud{top:calc(var(--st) + 232px);bottom:auto;left:var(--sl);right:auto;transform-origin:top left}\n"
            + "  body.compact.touching:not(#z) #touch > #tCam{top:calc(var(--st) + 140px);left:var(--sl);right:auto;bottom:auto}\n"
            + "  body.compact.touching:not(#z) #touch > #tMode{top:calc(var(--st) + 134px);left:calc(var(--sl) + 140px);right:auto;bottom:auto}\n"
            + "  body.compact.touching:not(#z) #touch > #tUp{right:var(--sr);bottom:calc(var(--sb) + min(210px,26vh) + 72px);left:auto;top:auto}body.compact.touching:not(#z) #touch > #tDn{right:calc(var(--sr) + 56px);bottom:calc(var(--sb) + min(210px,26vh) + 72px);left:auto;top:auto}\n"
            + "  body.compact.touching:not(#z) #touch > #tOT{right:var(--sr);bottom:calc(var(--sb) + min(210px,26vh) + 14px);left:auto;top:auto}\n"
            + "  body.compact.touching:not(#z) #touch > #tX{right:calc(var(--sr) + 56px);bottom:calc(var(--sb) + min(210px,26vh) + 14px);left:auto;top:auto}\n"
            + "  body.compact.touching.cam1:not(#z) #mini{top:calc(max(var(--st) + 56px,var(--lapB,60px)) + 6px);right:var(--sr);left:auto;bottom:auto}\n"
            + "  body.compact.touching:not(#z) #startl{top:calc(var(--st) + 344px)}\n"
            + "  body.compact.touching:not(#z) #launchTip{top:calc(var(--st) + 390px);left:50%;max-width:calc(100vw - 24px)}\n"
            + "}\n"
            // 手機第一步：步驟文字不折行，直拿時按鈕靠右排
            + "body.mflow #menu .topbar .eyebrow{white-space:nowrap}@media (min-width:600px){body.mflow #menu .topbar .tools{gap:6px}body.mflow #menu .topbar .verChip{letter-spacing:0;padding:0 2px}}\n"
            // 手機直拿：設定卡片連邊框剛好是螢幕寬，左右不被切掉
            + "@media (orientation:portrait) and (max-width:640px){body.compact #settings .set.card{box-sizing:border-box}}\n"
            // 新手教學的卡片：平板橫拿時不壓到上方後照鏡；手機上這一步要按的東西會被蓋住時往下移（low，見 Tutorial.placeCard）
            + "@media (min-width:900px) and (orientation:landscape){body:not(.compact) #tut{width:min(430px,calc(50vw - 202px))}}\n"
            + "body.compact #tut.low{box-sizing:border-box;left:8px;right:8px;width:auto;top:calc(var(--st) + 300px);max-height:none}\n"
            + "@media (orientation:landscape){body.compact #tut.low{left:calc(var(--sl) + 150px);right:auto;width:min(420px,58vw);top:calc(var(--st) + 132px);max-height:calc(100vh - var(--st) - var(--sb) - 140px)}}\n"
            // 1080p 螢幕的瀏覽器視窗（高度約 970）：收起說明文字與重複的版本號，六支車隊不用捲就看得到
            + "@media (max-height:1010px){body:not(.compact) #menu .lede,body:not(.compact) #menu .verChip{display:none}}\n"
            // 電腦把視窗縮很窄（沒有觸控）：無線電放到面板下面一行，不擠成直的
            + "@media (orientation:portrait) and (max-width:600px){body.compact:not(.touching):not(#z) #radio,body.compact:not(.touching):not(#z) #toast{top:calc(var(--st) + 200px);left:50%;width:max-content;max-width:calc(100vw - 24px);white-space:normal}body.compact:not(.touching):not(#z) #tyreHud{top:calc(var(--st) + 140px);left:var(--sl)}body.compact:not(.touching):not(#z) #startl{top:calc(var(--st) + 240px)}body.compact:not(.touching):not(#z) #launchTip{top:calc(var(--st) + 286px);max-width:calc(100vw - 24px)}}\n"
            // 平板直拿：無線電放到計時面板下面、用一行的寬度，不折行壓到後照鏡（後照鏡會跟著往下）
            + "@media (orientation:portrait) and (min-width:601px){body.compact:not(#z) #radio,body.compact:not(#z) #toast{top:calc(var(--st) + 104px);width:max-content;max-width:calc(100vw - 240px)}}\n"
            // 直拿：讓位、暖胎圈的提示框不蓋住名次、計時與暫停鍵，改放在無線電的位置
            + "@media (orientation:portrait) and (max-width:600px){body.compact:not(#z) #gridCue{top:calc(var(--st) + 172px);width:max-content;max-width:calc(100vw - 24px);padding:4px 12px 5px}body.compact:not(#z) #gridCue .gcRow{font-size:15px}body.compact.gcOn:not(#z) #toast{top:calc(var(--st) + 232px)}}\n"
            + "@media (orientation:portrait) and (min-width:601px){body.compact:not(#z) #gridCue{top:calc(var(--st) + 96px)}body.compact.gcOn:not(#z) #toast{top:calc(var(--st) + 156px)}}\n"
            + "@media (orientation:landscape) and (max-width:760px){body.compact:not(.cam1):not(#z) #gridCue{top:calc(max(var(--st) + 55px,var(--lapB,61px)) + 5px);left:calc(50vw + 16px);max-width:calc(100vw - 260px)}}\n"
            + "@media (orientation:landscape){body.compact.cam1:not(#z) #gridCue{top:calc(var(--st) + 64px);width:max-content;max-width:calc(100vw - var(--sl) - var(--sr) - 340px)}}\n"
            // 小螢幕手機橫拿：兩側面板中間太窄，無線電放到計時面板下面一行、不顯示 RADIO 標籤（後照鏡跟著往下）
            + "@media (orientation:landscape) and (max-width:760px){body.compact:not(.cam1):not(#z) #radio,body.compact:not(.cam1):not(#z) #toast{top:calc(max(var(--st) + 55px,var(--lapB,61px)) + 5px);left:calc(50vw + 16px);width:max-content;max-width:calc(100vw - 260px);white-space:normal}"
            + "body.compact:not(.cam1) #radio .tag{display:none}body.compact.touching:not(.cam1):not(#z) #touch > #tMode{left:var(--sl);right:auto;top:calc(var(--st) + 146px);bottom:auto}}\n"
            // 有瀏海的手機橫拿：放在名次塔的「視角」與計時面板正中間，用滿中間的寬度，一行放得下
            + "@media (orientation:landscape) and (min-width:761px) and (max-width:960px){body.compact:not(.cam1):not(#z) #radio,body.compact:not(.cam1):not(#z) #toast{left:calc((var(--sl) - var(--sr) + 100vw - 78px) / 2);width:max-content;max-width:calc(100vw - var(--sl) - var(--sr) - 460px)}body.compact:not(.cam1) #radio .tag{display:none}}\n"
            // 手機橫拿的駕駛艙視角：上排中間太窄、訊息會被截斷，移到上排面板下面
            + "@media (orientation:landscape){body.compact.cam1:not(#z) #radio,body.compact.cam1:not(#z) #toast{top:calc(var(--st) + 64px);left:50%;width:max-content;max-width:calc(100vw - var(--sl) - var(--sr) - 340px);white-space:normal}body.compact.cam1 #radio .tag{display:none}}\n"
            // 4.0：第一人稱預設只看方向盤的螢幕，圓形轉速表不蓋住方向盤與手；起跑倒數要看目標轉速，仍然顯示（藏起來但保留位置，輪胎面板靠它定位）
            + "body.cam1.cpwheel:not(.countdown) #cluster{visibility:hidden}"
            + "body:not(.compact):not(.touching).cam1.cpwheel:not(.countdown) #tyreHud{left:16px;right:auto;bottom:34px}"
            + "body.touching:not(.compact).cam1.cpwheel:not(.countdown) #tyreHud{left:calc(max(14px,var(--sal)) + 192px);right:auto}\n"
            // 手機、平板的儀表會縮小顯示：轉速數字小到看不清（外圈就是轉速），改把時速、單位與胎溫放大
            + "body.compact:not(.cam1.cpbar) #rpm{display:none}body.compact:not(.cam1.cpbar) #spd{font-size:40px}body.compact:not(.cam1.cpbar) #gearMode,body.compact:not(.cam1.cpbar) .gcenter .u{font-size:15px}"
            + "body.compact #tyT,body.compact #bkT{font-size:11px}body.compact .tyg i{font-size:12px}\n"
            // 手機的第三人稱視角：圓形儀表原本蓋住自己的車（橫拿）或前面的賽道（直拿）。橫拿移到車的右邊、輪胎移到左邊；直拿改成一條檔位＋時速
            + "@media (orientation:landscape) and (max-width:960px){body.compact.touching:not(.cam1):not(#z) #cluster{left:calc(50vw + 78px);right:auto;top:auto;bottom:var(--sb);transform:scale(.54);transform-origin:bottom left}body.compact.touching:not(.cam1):not(#z) #cluster .pedbars{display:none}"
            + "body.compact.touching:not(.cam1):not(#z) #tyreHud{left:calc(var(--sl) + var(--wh) + 8px);right:auto;top:auto;bottom:var(--sb);transform-origin:bottom left}}\n"
            + "@media (orientation:landscape) and (max-width:760px){body.compact.touching:not(.cam1):not(#z) #cluster{left:calc(50vw + 62px);transform:scale(.44)}body.compact.touching:not(.cam1):not(#z) #cluster :is(#gearMode,.u){display:none}body.compact.touching:not(.cam1):not(#z) #spd{font-size:46px}}\n"
            + "@media (max-width:600px){body.compact.touching:not(.z):not(#z) #cluster{align-items:center;padding:3px 12px;background:var(--panel);border:1px solid var(--rule);border-radius:var(--r-m);transform:translateX(-50%)}"
            + "body.compact.touching:not(.z):not(#z) #cluster :is(.pedbars,#gauge,#gearMode){display:none}body.compact.touching:not(.z):not(#z) #cluster .gwrap{width:auto;height:auto}"
            + "body.compact.touching:not(.z):not(#z) #cluster .gcenter{position:static;flex-direction:row;align-items:baseline;gap:7px}body.compact.touching:not(.z):not(#z) #gear{font-size:30px}body.compact.touching:not(.z):not(#z) #spd{font-size:24px;min-width:42px;text-align:right}body.compact.touching:not(.z):not(#z) #cluster .u{font-size:10px;letter-spacing:.08em;margin:0}}\n"
            // 最小的手機（寬 320，或 iPhone 開「放大顯示」）：計時面板、檔位條、踏板都縮一點，不互相蓋住
            + "@media (orientation:landscape) and (max-width:600px){body.compact.touching:not(.z):not(#z) #cluster{left:calc(50vw + 6px);bottom:var(--sb);top:auto;transform-origin:bottom center}}\n"
            + "@media (orientation:portrait) and (max-width:345px){body.compact.touching:not(#z){--brkW:68px;--thrW:68px;--gapP:10px}body.compact:not(#z) #lap{transform:scale(.8);transform-origin:top right}"
            + "body.compact.touching:not(.z):not(#z) #cluster{padding:3px 8px;left:calc(var(--sl) + 149px)}body.compact.touching:not(.z):not(#z) #cluster .u{display:none}body.compact.touching:not(.z):not(#z) #gear{font-size:24px}body.compact.touching:not(.z):not(#z) #spd{font-size:20px;min-width:35px}"
            + "body.compact:not(#z) #trackScreen .trk{grid-template-columns:minmax(0,1fr)}body.compact:not(#z) #trackScreen .trk canvas{display:none}body.compact:not(#z) #trackScreen .tdPanel{display:block}body.compact.countdown #touch > #tBack{visibility:hidden}body.compact #launchTip{font-size:12px;white-space:nowrap}body.compact.touching:not(.z):not(#z) #launchTip{left:calc(50% + 32px)}#mNav .btn{white-space:nowrap;font-size:13px;letter-spacing:0;padding-left:6px;padding-right:6px}}\n"
            // 平板：無線電訊息會佔三行，起跑燈與彈射提示往下移，不要疊在一起
            + "@media (max-width:1180px){body:not(.compact).cam1 #startl{top:calc(94px + var(--sat))}body:not(.compact).cam1 #launchTip{top:calc(148px + var(--sat))}}\n"
            // 手機橫拿的駕駛艙：起跑燈、訊息、提示由上往下排
            + "@media (orientation:landscape){body.compact.cam1.countdown:not(#z) #radio,body.compact.cam1.countdown:not(#z) #toast{top:calc(var(--st) + 72px)}body.compact.cam1.countdown:not(#z) #launchTip{top:calc(var(--st) + 98px);max-width:calc(100vw - 340px)}}\n"
            + "@media (orientation:portrait) and (min-width:601px){body.compact:not(#z) #launchTip{top:calc(var(--st) + 146px)}}\n"
            + "@media (orientation:portrait) and (max-width:600px) and (max-height:700px){body.compact.touching:not(.z):not(#z) #startl{top:calc(var(--st) + 306px)}body.compact.touching:not(.z):not(#z) #launchTip{top:calc(var(--st) + 346px)}}\n"
            + "@media (orientation:portrait) and (max-width:345px){body.compact.countdown #touch > #tX,body.compact.countdown #touch > #tOT{opacity:0}}\n"
            // 暫停鍵很矮：可以按的範圍往上下延伸，外觀不變
            + "body.compact #pauseBtn{position:relative}body.compact #pauseBtn::after{content:\"\";position:absolute;inset:-9px -4px -11px}\n"
            // 比賽設定的選項：平板有空間，按鈕做高；手機可以捲動了，也不用再擠
            + "body.compact:not(#z) #trackScreen .seg button{min-height:33px}\n@media (min-width:601px) and (min-height:601px){body.compact:not(#z) #trackScreen .seg button{min-height:40px;font-size:13px}}\n"
            // iPhone 的 Safari：100vh 包含網址列，用實際看得到的高度（--vvh）算踏板
            + "@media (max-height:340px){body.compact #touch:not(#z) > #tThr{height:calc(var(--vvh,100vh) - var(--sb) - 140px)}body.compact #touch:not(#z) > #tBrake{height:calc(var(--vvh,100vh) - var(--sb) - 158px)}body.compact.cam1 #touch:not(#z) > #tMode{bottom:calc(var(--vvh,100vh) - 122px)}}\n"
            // iPad 橫拿的 Safari（高度約 746）：賽道卡片放不下三行，收起中間那行
            + "@media (max-height:760px){#trackScreen .trk .c{display:none}}\n"
            // 手機選賽道：比賽設定比畫面高時可以往下捲（下緣淡出＝下面還有）；賽道卡片縮小時不顯示輪廓圖與灰色的星，長度不超出卡片
            + "@media (orientation:landscape){body.compact:not(#z) #trackScreen .tdPane{overflow-y:auto;overflow-x:hidden;overscroll-behavior:contain;touch-action:pan-y;scrollbar-width:none}"
            + "#trackScreen:not(#z) #tdPaneSet{padding-bottom:18px;-webkit-mask-image:linear-gradient(#000 calc(100% - 20px),transparent);mask-image:linear-gradient(#000 calc(100% - 20px),transparent)}}\n"
            // 直拿是整頁一起捲：面板自己不能是捲動區，否則手指放在面板上會捲不動
            + "@media (orientation:portrait){body.compact:not(#z) #trackScreen .tdPane{overflow:visible;overscroll-behavior:auto}}\n"
            + "@media (orientation:landscape) and (max-width:900px){body.compact:not(#z) #trackScreen .trks{grid-template-columns:repeat(3,minmax(0,1fr))}body.compact:not(#z) #trackScreen .trk{grid-template-columns:minmax(0,1fr)}body.compact:not(#z) #trackScreen .trk canvas,body.compact:not(#z) #trackScreen .trk .stars i{display:none}}\n"
            + "@media (orientation:landscape) and (max-width:600px){body.compact:not(#z) #trackScreen .trk .stars{display:none}}\n"
            // 小手機（寬 320～375）：車隊卡片不超出畫面，賽道卡片讓出輪廓圖的位置給長度，選項的字不被切掉，下方的「上一步」不透出後面的字
            + "body.compact:not(#z) #trackScreen #optMode{flex-wrap:nowrap}body.compact:not(#z) #trackScreen #optMode button{flex:1 1 auto;padding-left:0;padding-right:0;white-space:nowrap;font-size:11px}"
            + "body.compact #mTeam:not(#z){box-sizing:border-box;width:min(356px,calc(100vw - var(--sl) - var(--sr)))}"
            + "@media (orientation:portrait) and (max-width:379px){body.compact:not(#z) #trackScreen .trk{grid-template-columns:minmax(0,1fr)}body.compact:not(#z) #trackScreen .trk canvas{display:none}}"
            + "@media (max-width:700px){body.compact:not(#z) #trackScreen .seg button{padding-left:2px;padding-right:2px;letter-spacing:0}body.compact:not(#z) #trackScreen :is(#optTod,#optForm) button{flex:1 1 auto;padding-left:0;padding-right:0}}"
            + "@media (orientation:landscape) and (max-width:700px){body.compact:not(#z) #trackScreen .trk .n{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}}"
            + "@media (orientation:landscape) and (max-height:300px){body.compact:not(#z) #trackScreen .trk .m{display:none}}"
            + "body.mflow[data-mstep~=\"2\"] #mNav:not(#z) .btn.ghost{background:#0f151d}\n"
            // 上方後視畫面的框：畫面本身由 WebGL 畫在框裡（圓角、細框線，像轉播的後視畫面）；手機較小
            + "#rMirror{position:fixed;left:50%;top:calc(var(--sat) + 66px);width:300px;height:104px;transform:translateX(-50%);box-sizing:border-box;"
            + "border:2px solid rgba(232,237,243,.62);border-radius:12px;box-shadow:0 3px 14px rgba(0,0,0,.45);pointer-events:none;z-index:5}\n"
            + "body.compact #rMirror{top:calc(var(--st) + 50px);width:204px;height:71px;border-radius:9px;border-width:1.5px}\n"
            + "#rMirror span{display:none}\n"
            + "body.tcEdit #rMirror{z-index:51;pointer-events:auto;touch-action:none;cursor:grab;outline:1px dashed var(--dim);outline-offset:3px;background:rgba(11,16,22,.55)}\n"
            + "body.tcEdit #rMirror.sel{outline:2px solid var(--signal)}\n"
            + "body.tcEdit #rMirror span{display:flex;height:100%;align-items:center;justify-content:center;font:700 12px var(--f-display);letter-spacing:.2em;color:rgba(232,237,243,.75)}\n"
            // 向後看時畫面上方中間的「後方」
            + "#backTag{left:50%;top:calc(var(--sat) + 66px);transform:translateX(-50%);padding:4px 14px;border-radius:999px;background:rgba(11,16,22,.78);"
            + "border:1px solid rgba(242,179,61,.75);color:var(--signal);font:700 13px var(--f-display);letter-spacing:.3em;z-index:6;white-space:nowrap}\n"
            + "body.compact #backTag{top:calc(var(--st) + 50px);font-size:11px;padding:2px 10px}\n"
            // 向後看按鈕：和「視角」一樣大；長按不會跳出系統選單或選取文字
            + "#touch:not(.edit) > #tWheel.tilt{pointer-events:none;opacity:.7}\n"
            + "#touch > #tBack{width:58px;height:44px;left:max(24px,var(--sal));bottom:calc(18px + 176px + 12px + 44px + 10px + var(--sab));gap:3px;"
            + "touch-action:none;-webkit-user-select:none;user-select:none;-webkit-touch-callout:none}\n"
            + "#tBack svg{width:19px;height:19px;flex:none;pointer-events:none}\n#tBack b{font:inherit;pointer-events:none}\n"
            + "body.compact #touch > #tBack{width:42px;height:26px;border-radius:15px;font-size:11px;left:calc(var(--sl) + 91px);bottom:calc(var(--sb) + 135px)}\n"
            + "body.compact #tBack svg{width:15px;height:15px}\nbody.compact #tBack b{display:none}\n"
            // 維修道限速器按鈕（手動時才有）：和向後看一樣大
            + "#touch > #tLim{width:58px;height:44px;left:max(24px,var(--sal));bottom:calc(18px + 176px + 12px + 44px + 10px + 54px + var(--sab));touch-action:none;-webkit-user-select:none;user-select:none;-webkit-touch-callout:none}\n"
            + "#touch > #tLim[hidden]{display:none}\n#touch > #tLim.act{background:var(--signal);color:#0b1016;border-color:var(--signal)}\n"
            + "body.compact #touch > #tLim{width:42px;height:26px;border-radius:15px;font-size:11px;left:calc(var(--sl) + 141px);bottom:calc(var(--sb) + 135px)}\n"
            // 會變天的比賽：名次塔裡的天氣與下次進站的輪胎（可以點）
            + "#wxOpts .optl{flex-wrap:wrap;gap:0 8px}#wxHud{display:grid;gap:3px;padding:4px 8px 5px;border-bottom:1px solid var(--rule)}#wxHud[hidden]{display:none}#wxNow{font:600 11px/1.35 var(--f-body);color:var(--ink)}"
            + "#wxPit{pointer-events:auto;cursor:pointer;touch-action:manipulation;min-height:26px;padding:2px 6px;border:1px solid var(--rule);border-left:4px solid var(--tyc,#888);border-radius:6px;background:rgba(232,237,243,.08);color:var(--ink);font:600 11px/1.3 var(--f-body);text-align:left}"
            + "body.compact #wxHud{padding:3px 5px 4px}body.compact #wxNow{font-size:10px}body.compact #wxPit{font-size:10px;padding:2px 4px;min-height:30px}\n"
            // 進站比較
            + "#resSeg{margin:6px 0}#resSeg[hidden]{display:none}#pitTbl{width:100%}#pitTbl[hidden]{display:none}#pitTbl td:nth-child(3),#pitTbl th:nth-child(3){display:table-cell!important}#pitTbl .best{color:#c98bff}\n"
            + "body.compact #resSeg{margin:3px 0}body.compact #resSeg button{min-height:32px;padding-top:2px;padding-bottom:2px}\n"
            // 輪胎使用長條圖
            + "#resSeg button[hidden]{display:none}#tyTbl{width:100%}#tyTbl[hidden],#tyKey[hidden]{display:none}#tyTbl:not(#z) :is(td,th):nth-child(3){display:table-cell;width:100%;padding-right:14px}#tyTbl:not(#z) td{padding-top:3px;padding-bottom:3px}"
            + ".tyBar{display:flex;align-items:center;height:20px;background:linear-gradient(var(--rule),var(--rule)) center/100% 1px no-repeat}.tyBar i{flex:none;box-sizing:border-box;height:100%;padding-right:2px;font-style:normal}.tyBar i:last-of-type{padding-right:0}"
            + ".tyBar b{display:block;height:100%;border-radius:3px;overflow:hidden;color:#0b1016;font:800 11px/20px var(--f-mono);text-align:center;white-space:nowrap}.tyBar small{margin-left:6px;padding:0 4px;background:#0d131a;color:var(--dim);font:600 11px var(--f-body)}"
            + ".tyAx{position:relative;height:14px}.tyAx span{position:absolute;transform:translateX(-50%);font:600 11px/14px var(--f-mono);letter-spacing:0}"
            + "#tyKey{display:flex;flex-wrap:wrap;gap:2px 12px;margin-top:6px;color:var(--dim);font:600 12px/1.5 var(--f-body)}#tyKey i{display:inline-block;width:10px;height:10px;margin-right:5px;border-radius:2px}"
            + "body.compact .tyBar{height:16px}body.compact .tyBar b{font-size:10px;line-height:16px}body.compact #tyKey{margin-top:3px;font-size:11px;gap:0 10px}body.compact #tyTbl:not(#z) td{padding-top:2px;padding-bottom:2px}\n"
            // 手機的「比賽設定」藏起各項說明，只留判罰的
            + "body.compact #trackScreen :is(#judgeNote,#ttJudge){display:block}\n"
            // 判罰明細
            + "#pnTbl{width:100%}#pnTbl[hidden]{display:none}#pnTbl:not(#z) :is(td,th):nth-child(3){display:table-cell;width:100%;white-space:normal}#pnTbl:not(#z) :is(td,th):last-child{display:table-cell;white-space:nowrap}#pnTbl .pnH td{font-weight:700}#pnTbl .pnS{color:#ff8f80}#pnTbl .pnW{color:var(--dim)}\n"
            // 配置編輯器的工具列也可以靠左、靠右（手機橫放時避開上方中間的後照鏡）
            + "#touchBar.tbl{left:calc(12px + var(--sal));transform:none}\n#touchBar.tbr{left:auto;right:calc(12px + var(--sar));transform:none}\n"
            + "#touchBar.mid.tbl,#touchBar.mid.tbr{transform:translateY(-50%)}\n"
            // 4.0.0-alpha.5：防鎖死煞車的燈號、玩家踩的位置、排行榜的標籤
            + ".pedbars{position:relative}\n#absL{position:absolute;left:-2px;bottom:calc(100% + 3px);padding:1px 4px;border-radius:4px;background:var(--signal);color:#12161c;font:800 9px/1.3 var(--f-mono);letter-spacing:.04em}\n#absL[hidden]{display:none}\n"
            + ".pb s{position:absolute;left:0;right:0;height:2px;background:#fff}\n.pb s[hidden]{display:none}\n"
            + ".absTag{margin-left:6px;padding:1px 5px;border-radius:4px;border:1px solid rgba(242,179,61,.5);color:var(--signal);font:700 10px var(--f-mono)}\n"
            + ".oldTag{margin-left:6px;padding:1px 5px;border-radius:4px;border:1px solid rgba(255,255,255,.25);color:var(--dim);font:600 10px var(--f-body);white-space:nowrap}\n#lb tr.lbSep td{padding-top:16px;color:var(--dim);font:600 12px var(--f-body);text-align:left;white-space:normal}\n#lb tr.old{opacity:.72}\n"
            + "#settings:not(#z) .set{margin:0 0 auto}\n" // 靠上固定：換分頁時分頁列不會跟著內容長短上下跳
            + "#lb:not(#z) #lbClose,#season:not(#z) #ssClose{position:sticky;bottom:0;z-index:2;box-shadow:0 0 0 8px #0f151d,0 calc(10px + var(--sab)) 0 8px #0f151d}\n" // 手機上名單很長，關閉鈕不用捲到最底才看得到
            + "#career .crBar::before{content:'';position:absolute;left:0;right:0;bottom:100%;height:20px;background:linear-gradient(rgba(15,21,29,0),#0f151d);pointer-events:none}\n" // 手機上「這一季跑幾站」在下面，淡出讓人知道可以往下捲
            + "#menu:not(#z) :is(.glass,.card,.team){background:rgba(9,12,16,.6)}\n" // 卡片疊在車庫和車子上，底色要夠深，灰字才看得清楚
            // 寬而不高的螢幕（例如 1707×876）：生涯的結算多了積分與獎金，表格縮一點才不會被捲軸切掉
            + "@media (min-width:1500px) and (min-height:800px) and (max-height:1000px){body.podRes:not(#z) #results .res{width:min(46vw,860px);padding:16px 22px}body.podRes:not(#z) #results .res table{font-size:14px}body.podRes:not(#z) #results .res :is(td,th){padding:4px 7px}}\n"
            + "body.podRes:not(.compact):not(#z) #results .resAct #again{flex:1.9 1 0}body.podRes:not(.compact):not(#z) #results .resAct .btn{white-space:normal;line-height:1.25;font-size:16px;padding-left:10px;padding-right:10px;text-wrap:balance}\n" // 「下一站 · 賽道名」很長時換成兩行，不要貼到邊框
            // 選賽道畫面後面發光的賽道會穿過字：面板與賽道卡片加上底色
            + "#trackScreen:not(#z) .tdPanel,#trackScreen:not(#z) .trk{background-color:rgba(9,12,16,.74)}\n"
            + "body.compact:not(#z) #trackScreen #optTod button{flex:1 1 auto;padding-left:0;padding-right:0;letter-spacing:0}body.ovOpen #garSkip{visibility:hidden}\n"
            + "body.compact #trackScreen #optTyre button{flex:1 0 30%;white-space:nowrap}\n" // 五種輪胎在手機上排兩列：乾胎一列、雨胎一列
            + "#optTod button,#optWx button{padding-left:3px;padding-right:3px}\n" // 4.0：五個時段，手機上字不貼邊
            // 3.4：全螢幕的選單面板（設定、暫停、排行榜…）高度＝實際看得到的畫面（visualViewport，iOS 的網址列、工具列不算），
            // 不用 inset:0（iOS 上可能比看得到的範圍高，最下面的內容藏在工具列後面、捲到底又彈回去）；高度含上下內距（border-box，
            // 原本 content-box 時手機上的面板比畫面高 12 px）；捲到底不帶動整頁回彈
            + ".ov{box-sizing:border-box;bottom:auto;height:100vh;height:100dvh;height:var(--vvh,100dvh);overscroll-behavior:contain}\n"
            + "html,body{overscroll-behavior:none}\n"
            // 設定每個分頁最後面留 24 px＋安全區的空白，最後一個區塊一定能捲到看得見、點得到
            + "#settings [id^=pane-]::after{content:'';display:block;height:calc(24px + var(--sab))}\n"
            // 滑桿：上下滑仍然是捲動設定（原本 pan-x 時從滑桿開始往上滑會捲不動），左右拖才是調整數值
            + "body .ov input[type=range]{touch-action:pan-y}\n"
            // 設定、暫停、排行榜、成績打開時，左下角的版本號收起來，不會疊在內容上
            + "body.ovOpen #j26Ver,body.touching #j26Ver,#trackScreen:not([hidden]) ~ #j26Ver,body.mflow #j26Ver{display:none}\n"
            // 3.6：計時面板裡跟幽靈車的即時差距（領先綠、落後紅），排行榜的幽靈車那一列
            + "#gDelta{grid-column:1/-1;display:flex;justify-content:space-between;align-items:baseline;gap:8px;padding:2px 8px;border-radius:6px;background:rgba(160,205,255,.1);"
            + "font:600 10.5px/1.4 var(--f-body);color:#b9cbe0;white-space:nowrap}\n#gDelta[hidden]{display:none}\n#gDelta b{font:700 15px/1.3 var(--f-mono);color:#cfe8ff}\n"
            + "#gDelta.lead b{color:var(--green)}\n#gDelta.lag b{color:#ff6b6b}\nbody.compact #gDelta{padding:0 6px;font-size:9.5px}\nbody.compact #gDelta b{font-size:12.5px}\n"
            // 手機、平板直拿的排行榜：一筆成績排成兩行，圈速與分段不會被擠到畫面外
            + "@media (max-width:900px){#lb thead{display:none}#lb table,#lb tbody{display:block}#lb tr{display:grid;grid-template-columns:26px minmax(0,1fr) auto auto;border-bottom:1px solid var(--rule);padding:6px 0}#lb td{border:0;padding:2px 5px}"
            + "#lb .cN{white-space:normal;grid-area:1/2}#lb .cL{grid-area:1/3/auto/5;text-align:right;font-size:15px}#lb .cS{grid-area:2/2}#lb .cT{grid-area:2/3}#lb .cY{grid-area:2/4}#lb .cS,#lb .cT,#lb .cY{font-size:12px;opacity:.85}#lb tr.empty,#lb tr.lbSep{display:block}#lb tr.empty td,#lb tr.lbSep td{display:block;white-space:normal}"
            + "#lb tr.new,#lb tr.mine{background:rgba(242,179,61,.12)}#lb tr:not(#z) td{background:none}}@media (max-width:345px){#lb .cS{grid-area:2/2/auto/5}#lb .cT{grid-area:3/2}#lb .cY{grid-area:3/3/auto/5;text-align:right}}\n"
            + "#lbGhost,#lbFriend{display:flex;flex-wrap:wrap;gap:8px;align-items:center;justify-content:space-between;margin-top:10px;padding:8px 12px;border:1px solid rgba(160,205,255,.25);border-radius:8px;font-size:12.5px;color:#b9cbe0}\n"
            + "#lbGhost[hidden]{display:none}\n#lbGhost b{color:#cfe8ff;font-family:var(--f-mono)}\n#lbGhost span:last-child,#lbFriend span:last-child{display:flex;gap:8px;flex-wrap:wrap}\n#lb .mini-btn.del{color:#ff9a9a;border-color:rgba(255,91,91,.45)}\n"
            + "#lbFriend{border-color:rgba(255,140,210,.35);color:#e6cbdc}\n#lbFriend b{color:#ffc4e8;font-family:var(--f-mono)}\n#lb .mini-btn.go{border-color:var(--signal);color:var(--signal)}\n"
            + "#lbPaste[hidden],#lbFrMsg[hidden],#lbClose[hidden],#lbUse[hidden]{display:none!important}\n#lbCode{box-sizing:border-box}\n#lbPaste .btn{width:100%;margin-top:8px}\n#lbFrMsg{margin-top:8px}\n#lbFrMsg.ok{color:var(--green)}\n#lbFrMsg.bad{color:#ff9a9a}\n"
            + "#gDelT{min-width:0;overflow:hidden;text-overflow:ellipsis}\n"
            // 3.5.2：選單也顯示效能資訊時的位置：桌面與平板在下方中央（車隊、賽道清單在左、說明在右），手機、較窄的畫面與設定、暫停、結算只留一行放在最上緣。
            // 用 !important 蓋過玩家擺的比賽中位置（那個位置照樣保留）
            + "#perfHud.pm{left:50%!important;right:auto!important;top:auto!important;bottom:calc(6px + var(--sab))!important;transform:translateX(-50%)!important}\n"
            + "body.compact #perfHud.pm,body.ovOpen #perfHud.pm{top:calc(1px + var(--sat))!important;bottom:auto!important;padding:0 6px;border:0;background:rgba(11,16,22,.55)}\n"
            + "body.compact #perfHud.pm canvas,body.ovOpen #perfHud.pm canvas{display:none}\nbody.compact #perfHud.pm #perfTxt,body.ovOpen #perfHud.pm #perfTxt{height:1.35em;overflow:hidden}\n"
            + "@media (max-width:1100px){#perfHud.pm{top:calc(1px + var(--sat))!important;bottom:auto!important;padding:0 6px;border:0}#perfHud.pm canvas{display:none}#perfHud.pm #perfTxt{height:1.35em;overflow:hidden}}\n"
            // 3.4：暫停中調整後照鏡時，設定畫面只留後照鏡的選項，看得到比賽畫面上的後照鏡即時變化
            + "body.mirPeek #settings{background:transparent!important}\n"
            + "body.mirPeek #settings .set{visibility:hidden}\n"
            + "body.mirPeek #settings .set .mir{visibility:visible;background:rgba(11,16,22,.82);border-radius:8px;padding-left:8px;padding-right:8px}\n"
            + "body.mirPeek #pause{visibility:hidden}\n"
            // 3.4：六個車隊：平板／電腦的選車隊清單在不高的畫面上收緊一點（引擎聲說明在右邊的面板仍然看得到），六張卡片一次看得完
            + "@media (max-height:940px){body:not(.compact) #menu .team .tv{display:none}body:not(.compact) #menu .teams{gap:6px}"
            + "body:not(.compact) #menu .team{padding-top:6px;padding-bottom:6px}}\n"
            // 4.0.0-alpha.20：筆電高度：六支車隊一次看得到（原本最後兩隊要捲動才會出現）；介紹文字與重複的版本號收起來，再矮時收起卡片上的能力條（右邊有）
            + "@media (max-height:880px){body:not(.compact) #menu .lede,body:not(.compact) #menu .topbar .verChip,body:not(.compact) #menu .driverRow .dh{display:none}body:not(.compact) #menu h1{margin-top:4px;margin-bottom:8px}}\n"
            + "@media (max-height:740px){body:not(.compact) #menu .team .tbars,body:not(.compact) #menu .side .card .note{display:none}body:not(.compact) #menu .side .card{padding-top:8px;padding-bottom:8px;margin-bottom:8px}}\n";

    /** 放進字型、樣式、標記（啟動時一次）。 */
    public static void build() {
        Dom.title("Grid 2026 方程式賽車");
        Dom.linkCss("https://fonts.googleapis.com/css2?family=Saira+Condensed:wght@500;700;800&family=IBM+Plex+Mono:wght@400;600&display=swap");
        Dom.injectCss("g26style", StyleSheet.css());
        Dom.injectCss("g26java", EXTRA + Fail.CSS + Podium.CSS + Update.CSS + PadTab.CSS + TelView.CSS + Bench.CSS + SeasonView.CSS + QuickStart.CSS + NumberView.CSS + CareerView.CSS + MedalView.CSS + Replay.CSS + Photo.CSS + QualiView.CSS + AwardView.CSS + DailyView.CSS);
        // 載入畫面（原 index.html 的 #veil）放最前面：開機時第一個畫面就蓋著
        Dom.appendHtml(Dom.body(), "<div id=\"veil\" role=\"status\" aria-live=\"polite\"><div class=\"spin\" aria-hidden=\"true\"></div>"
                + "<div id=\"veilT\">載入中…</div><div class=\"vBar\" aria-hidden=\"true\"><i id=\"veilP\"></i></div><div id=\"veilS\" aria-hidden=\"true\"></div>" + Fail.veilHtml() + "</div>" + Fail.lostHtml() + Podium.html() + Replay.html()); // 3.5.2：出錯時的畫面
        Dom.appendHtml(Dom.body(), Markup.race());
        Dom.appendHtml(Dom.body(), Markup.screens());
        TelView.build();
        Dom.appendHtml(Dom.body(), SeasonView.html() + CareerView.html() + QualiView.html() + AwardView.html() + DailyView.html());
        // 3.3：上方後視畫面的框、「後方」標籤（比賽畫面），向後看按鈕（觸控）
        Dom.appendHtml(Dom.body(), "<div class=\"hud\" id=\"rMirror\" aria-hidden=\"true\" hidden><span>後照鏡</span></div>"
                + "<div class=\"hud\" id=\"backTag\" role=\"status\" hidden>後方</div>");
        {
            Dom.El t = Dom.byId("touch");
            if (t != null) Dom.appendHtml(t, "<div class=\"tc\" id=\"tBack\" aria-label=\"向後看\"><svg viewBox=\"0 0 24 24\" aria-hidden=\"true\">"
                    + "<path d=\"M9 15 4 10l5-5M4 10h10.5a5.5 5.5 0 0 1 0 11H11\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2.4\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/></svg><b>後</b></div><div class=\"tc\" id=\"tLim\" aria-label=\"維修道限速器\" hidden>限速</div>");
        }
        // 經典版的連結：新版在網站根目錄時是 classic/，預覽版在 /next/ 底下時是 ../classic/
        {
            Dom.El ed = Dom.byId("edSwitch");
            if (ed != null) ed.setAttribute("href", classicHref());
        }
        Dom.appendHtml(Dom.body(), "<div id=\"j26Ver\">v " + VERSION + "</div>" + Update.html());
        Fail.install();
        Update.install();
    }

    /** 經典版的網址：新版在網站根目錄時是 classic/，預覽版在 /next/ 底下時是 ../classic/。 */
    static String classicHref() {
        return Dom.pathHas("/next/") ? "../classic/" : "classic/";
    }
}
