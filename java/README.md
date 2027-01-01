# Grid 2026 — Java 版（整個遊戲用 Java 寫）

《Grid 2026》整個改寫成 Java 17，用 TeaVM 0.13 編譯成網頁執行。3.2.0 起這一版就是網站首頁（`https://st102010i8-cell.github.io/f1GAME/`）；經典版 2.x（純 JavaScript）保留在 `/classic/`，兩版存檔共用。

目前版本：**4.0.0-alpha.132**（測試版：重播拍照；和朋友比幽靈車；玩家也有尾流；生涯的勁敵與車手轉隊；手機的判罰說明；每日挑戰；賽後判罰明細；成就頁的進度；車內的手與生涯進站次數；讓位判定不能取巧；判罰的嚴謹程度分四段；變天時電腦車的換胎時機；超車訊息的名次修正；無線電語音只唸進站、安全車與輪胎；手機傾斜轉向；比賽中變天；正賽前的排位賽；雨燈與輪胎使用長條圖；計時賽、維修道電量與 OT 的修正；車隊無線電語音；安全車；頒獎典禮的黑點、閃爍與天氣；銀石等三條賽道的電腦車變快、頒獎衣服的黑點修正；雨胎與濕路面；第一人稱的手重做形狀；車漆反光、打光與路面凹凸感；第一人稱的手指與手套；換胎人員站定；卡片底色、限速器寬限、世界冠軍簽約、車頭視角後照鏡；試玩找到的問題修正；生涯每一站規定進站 0 到 2 次、輪胎分成 C1 到 C5；換胎動作更流暢；手動維修道限速器、賽後進站比較；計時賽新舊成績分開排名；計時賽的輪胎不磨耗、維修區出入口平順接上賽道；進站時有整組人員換胎、車庫人物與袖子重做；生涯可選全部車隊、弱隊資源多、強隊升級較難；車頭朝後會提醒掉頭、穩定卡在 30 FPS 時解析度會自動降低、用手把玩時螢幕不鎖定；賽車線改成平滑的曲線；人物肩膀放低；生涯比賽約 12 分鐘；進頒獎典禮不再卡住；舉獎盃的動作重新編排；頒獎台舉獎盃、開香檳的動作與衣服皺褶重做；3D 畫面解析度提高、更清楚；人物改用真人比例的模型；第一人稱方向盤重做；掉頭過終點線不再多算一圈；玩家自選車號；鍵盤直線模式與聲音中斷修正；重播鏡頭避開柱子和告示牌；修正夜賽後照鏡被路燈光暈蓋住；修正手把開車時手擦到螢幕油門會斷掉；修正手把開車時碰到鍵盤油門會斷掉；修正手機與平板捲動設定時誤改滑桿數值；修正手把第一下按住油門沒反應；手機直放的升降檔按鈕移到踏板上方；修正手把斷線提示被蓋住；電腦車繞過停著的車更順；電腦車會繞過停在路上的車；電腦車套圈時會避開慢車；被套圈時的名次與積分修正；新手教學的卡片不再蓋住要按的按鈕；進出維修站與後照鏡的修正；引擎聲改用物理模型；直線／彎道模式自動切換；生涯模式；手機與平板的修正、回到賽道、賽道界線只警告；4.0.0-alpha.20：錦標賽、起跑位置、電腦車狀態；4.0.0-alpha.13：試玩修正；4.0.0-alpha.10：車身細節與燈號；4.0.0-alpha.9：實拍貼圖與樹木模型；4.0.0-alpha.8：賽道、車輛與動畫升級第一批；4.0.0-alpha.7：手把修正；4.0.0-alpha.6：判罰系統、賽道路寬與護牆；4.0.0-alpha.5：防鎖死煞車、手把、放慢頒獎典禮、結算用頒獎台當背景；4.0.0-alpha.4：畫面質感第一步，光線、時段與影子；4.0.0-alpha.3：修正低畫質的駕駛艙視角；4.0.0-alpha.2：更新檢查；4.0.0-alpha.1：賽車 3D 模型重做；3.7.0：正賽結束後的頒獎典禮；3.6.0：計時賽的幽靈車；3.5.2：啟動與載入失敗的錯誤畫面、3D 中斷處理、效能資訊框與 FPS 數字；3.5.1：修正電腦車過彎不順與出彎後偏移；3.5.0：電腦車的個性與車身動態、賽道路面材質與貼花、各賽道的周邊造景；五個改寫階段在 3.2.0 全部完成）。畫面左下角顯示版本。

規格參考：v2.22.1（repo 的 `classic/`）。外觀、數值、手感、功能照原版；註解裡的「原 xxx.js」是指 `classic/js/` 裡對應的檔案。

| 項目 | 版本 |
| --- | --- |
| Java | 17 |
| TeaVM | 0.13.0（JSO 綁定瀏覽器功能） |
| Three.js | r128（`web/src/main/webapp/lib/three.min.js`，與 npm `three@0.128.0` 的 `build/three.min.js` 位元相同） |
| Gradle | 8.14.3（附 `gradlew`，不必另外安裝） |

---

## 架構

- 所有遊戲程式都用 Java 寫：3D 場景、賽道產生、物理、電腦車、比賽流程、介面、觸控、音效、存檔。
- 瀏覽器功能（Three.js、DOM、CSS、Web Audio、localStorage、觸控與鍵盤事件、requestAnimationFrame）只在 `bridge` 套件裡用 TeaVM JSO 綁定（`@JSBody`、`@JSFunctor`、`@JSProperty`）；其他套件一行 JS 都沒有。
- CSS 由 Java 產生後注入：`ui/StyleSheet.java` 是原版 `css/` 的全部樣式，`ui/Markup.java` 是原版比賽畫面的 HTML（都由 `game/tools/gen_ui.py` 從 `classic/` 產生），`ui/Page.java` 啟動時注入。
- `index.html` 只做三件事：載入 `lib/three.min.js`、載入編譯好的 `js/grid2026.js`、呼叫 `gridMain([])`，沒有任何遊戲邏輯。
- 固定時間步長物理（1/120 秒，每畫面最多 5 步，累積器上限 3 步）＋畫面在兩步之間內插；鏡頭平滑用時間基準（追尾鏡頭轉向 `1-exp(-dt*10)`、高度 `1-exp(-dt*12)`），照原版 `main.js`／`camera.js` 的做法。
- 存檔：localStorage 的鍵名與資料格式完全照原版，舊存檔直接讀；`grid26.settings` 存檔時把這一版不認得的欄位照原樣寫回（與 3.1.0 相同的做法），不會刪掉其他版本存的東西。

### 套件

| 套件 | 用途 |
| --- | --- |
| `bridge` | 唯一能寫 JS 的地方：Three.js（`Three`、`Params`）、DOM（`Dom`）、Canvas 2D（`Canvas2D`）、Web Audio（`WebAudio`）、localStorage（`Storage`）、JSON（`Json`）、手把（`Pads`，Gamepad API；4.0.0-alpha.5）、其他瀏覽器功能（`Js`）、讓計算結果與 JS 位元相同的掛鉤（`JsHooks`）、開發檢查入口（`DevExports`） |
| `track` | 18 條賽道的資料（`TrackDefs`、`TrackGeo`）與賽道產生（`TrackBuilder` → `TrackData`：中心線、寬度、高度、傾斜、維修道、發車格、地形高度）；各路段的路寬（`Widths`）、緩衝區種類與路緣石（`Runoff`）、官方彎號（`Corners`），4.0.0-alpha.6 |
| `car` | 車隊（`Team`）、一台車的狀態（`CarState`，173 個欄位）、車輛物理（`CarCore`、`Phy`） |
| `tyre` | 輪胎配方：抓地、磨耗、溫度、顏色、HUD 文字（`Tyres`） |
| `energy` | ERS 模式與 Overtake 功率（`Ers`） |
| `ai` | 賽車線與速度曲線（`RacingLine`）、電腦車與碰撞（`World`）、電腦車手的個性與行為（`Drivers`：煞車點、走線、跟車吸尾流、超車與放棄、防守、OT／ERS、輪胎磨耗、失誤、起步反應、統計；3.5.0） |
| `race` | 比賽流程狀態機（`Race`）、計時（`Timing`）、判罰（`Rules`，嚴謹程度 `Judge`）、暖胎圈（`Formation`）、事件（`Events`）、比賽設定（`Options`）、一場比賽的畫面端（`RaceSession`：建車、每一步的輸入、無線電與提示文字） |
| `ui` | 樣式與標記（`StyleSheet`、`Markup`、`Page`）、HUD（`Hud`：名次塔、轉速、輪胎、ERS、小地圖、無線電、提示、紅燈、暖胎圈提示）、選單（`Menus`：選車隊、選賽道、比賽設定）、設定畫面（`SettingsView`：各分頁、按鍵、設定代碼匯出與套用）、暫停／結算（`Screens`）、選車畫面的 3D 車庫（`Garage`）、選賽道畫面的 3D 空拍（`TrackPreview`）與聚光燈引導（`Guide`）、新手教學（`Tutorial`）、轉場與載入黑幕（`Flow`、`Snap`、`Loader`）、手機分步選單（`MobileFlow`）、全螢幕（`Fullscreen`）、效能面板與動態解析度（`Perf`）、計時賽排行榜視窗（`LbView`）、計時賽的遙測比較（`TelView`；4.0.0-alpha.11）、比賽結果的快照（`Standings`，結算表與頒獎典禮共用；3.7.0）、頒獎典禮的流程與字幕（`Podium`；3.7.0）、遊戲流程（`Game`） |
| `render` | 渲染器與畫質（`Gfx`）、光線與著色器（`Look`：色調映射、天空、霧、反光；`Atmos`：四個時段的參數與每條賽道的預設；`Shadow`：車子與場景的影子；`Contact`：接觸陰影）、賽道場景（`TrackScene`）、賽道旁的看板／號誌架／距離牌／建築／雲（`Scenery`）、路面材質與貼花（`Surface`：柏油、路緣石、碎石、煞車痕、街道補丁、彩繪緩衝區；3.5.0）、樹木／地平線剪影／各賽道特色景物／崗亭與攝影塔（`Landscape`；3.5.0）、看台與觀眾（`Crowd`）、夜間照明（`Night`）、賽車線顯示（`RacingLineView`）、路面上的發車格與暖胎圈的格框／箭頭（`GridMarks`）、輪胎煙與回火（`Effects`）、車的模型（`CarModel` 組裝、細節等級與材質，`CarShape` 尺寸與車身斷面，`CarBuild` 各部位的幾何，`CarMesh` 網格工具，`CarPaint` 車隊塗裝貼圖；4.0）、車庫佈景與房間（`GarageSet`、`GarageRoom`）、人物的共用骨架與手腳 IK（`Human`）、一個人的模型（`Figure`）、頭盔與帽子（`Body`）、維修人員（`Crew`）、頒獎典禮（`PodiumCue` 時間表、`PodiumWalk` 走路的落腳點、`PodiumPeople` 車手與頒獎人員、`PodiumScene` 場景與鏡頭；3.7.0）、鏡頭（`CameraRig`：追尾、駕駛艙、車頂） |
| `input` | 鍵盤（照設定的按鍵對應）與觸控（踏板、方向盤三種模式、按鈕）（`Controls`）、傾斜轉向（`Tilt`）、觸控按鍵位置（`TouchLayout`）、觸控配置編輯器（`TouchEdit`）、手把的對應／死區曲線／震動／裝置切換（`Pad`；4.0.0-alpha.5） |
| `audio` | 引擎聲（六個車隊各自的構造，`EngineModel` 是 V6 物理聲音模型）、換檔與回火聲、觀眾聲（`Engine`）、車隊無線電的中文語音（`Voice`，語音包由 `tools/build_radio.py` 產生；新增無線電文字時在那裡加一行，沒有錄的句子會改用裝置的語音唸）、頒獎典禮的音樂與歡呼（`PodiumMusic`，全部即時合成；3.7.0） |
| `save` | 每日挑戰（`Daily`，`grid26.daily`）、設定（`Settings`，`grid26.settings`）、幽靈車（`GhostStore`，`grid26.ghost.*`，3.6.0）、朋友的幽靈車（`FriendStore`，`grid26.friend.*`、`grid26.chase.*`；代碼的格式在 `race/GhostCode`，4.0.0-alpha.131）與計時賽排行榜（`Leaderboard`，`grid26.lb.*`、`grid26.tt.*`、`grid26.bench.*`；4.0.0-alpha.6 改過路寬的賽道 key 後面加 `.w1`；4.0.0-alpha.85 起計時賽輪胎不磨耗的成績與紀錄最後再加 `.w0`） |
| `util` | 數學（`JsMath`）、亂數（`Rng`）、時間格式（`Fmt`）、不用正規表示式的字串工具（`Str`）、陣列工具 |

入口：`com.grid2026.Main`（遊戲迴圈、固定步長、垂直同步估計、選單背景鏡頭）。

## 資料夾結構

```
java/
├── README.md
├── build.gradle                  ← 共用設定（Java 17、TeaVM 版本）
├── settings.gradle               ← 三個模組：game、web、physweb
├── gradle.properties
├── gradlew、gradlew.bat、gradle/wrapper/
├── game/                         ← 整個遊戲（純 Java ＋ TeaVM JSO）
│   ├── build.gradle
│   ├── tools/
│   │   ├── gen_carstate.py       ← 產生 car/CarState.java
│   │   ├── gen_trackgeo.py       ← 產生 track/TrackGeo.java（賽道座標）
│   │   └── gen_ui.py             ← 產生 ui/StyleSheet.java、ui/Markup.java（從 classic/ 的 CSS 與 HTML）
│   └── src/main/java/com/grid2026/
│       ├── Main.java
│       ├── bridge/   Canvas2D、CrowdGl、DevExports、Dom、Js、JsHooks、Json、LookGl、Motion、Pads、Params、RadioClips、Storage、Three、WebAudio
│       ├── track/    TrackBuilder、TrackData、TrackDef、TrackDefs、TrackGeo
│       ├── car/      CarCore、CarState、Phy、Team
│       ├── tyre/     Tyres
│       ├── energy/   Ers
│       ├── ai/       Drivers、RacingLine、World、SafetyCar
│       ├── race/     CarNumber、Events、Formation、Ghost、Judge、Options、Quali、Race、RaceSession、Rules、Sky、Timing
│       ├── render/   Atmos、Barrier、CameraRig、Body、CarBuild、CarMesh、CarModel、CarPaint、CarShape、Contact、Crew、Crowd、Effects、Figure、Foliage、GarageRoom、GarageSet、Gfx、GhostCar、GridMarks、Human、Landscape、Look、Night、PodiumCue、PodiumPeople、PodiumScene、PodiumWalk、RacingLineView、Scenery、Shadow、Surface、TrackScene
│       ├── ui/       Bench、CarViewer、Fail、Flow、Fullscreen、Game、Garage、Guide、Hud、LbView、Loader、Markup、Menus、MobileFlow、PadNav、PadTab、Page、Perf、Podium、Screens、SettingsView、Snap、Standings、StyleSheet、TelView、TrackPreview、Tutorial、Update
│       ├── input/    Controls、LookBack、MirrorBox、Pad、Tilt、TouchEdit、TouchLayout
│       ├── audio/    Engine、EngineModel、PodiumMusic、Voice
│       ├── save/     GhostStore、Leaderboard、Settings
│       └── util/     CellMap、DoubleList、FloatList、Fmt、IntList、JsMath、Rng、Str、Ver
├── web/                          ← 建置：把 game 編譯成網頁
│   ├── build.gradle              ← buildSite、buildGameJs、buildDevJs
│   └── src/main/
│       ├── java/com/grid2026/web/WebBuilder.java   ← 呼叫 TeaVM（release：最佳化＋縮短名稱；debug：可讀）
│       └── webapp/
│           ├── index.html        ← 只載入 Three.js 與編譯結果
│           └── lib/three.min.js  ← Three.js r128
└── physweb/                      ← 比對工具：把 game 的物理、電腦車、比賽流程匯出成 physweb/build/core-java.js（3.1 的遊戲核心格式），用來跟原版 JS 逐步對照數字；網站不再使用
    ├── build.gradle
    └── src/main/java/com/grid2026/phys/web/  CoreExports、CoreJsBuilder
```

## 建置與執行

```bash
cd java
./gradlew web:buildSite
```

輸出 `web/build/site/`（`index.html`、`js/grid2026.js`、`lib/three.min.js`、`icons/`、`manifest.webmanifest`），用任何靜態伺服器開啟即可，例如：

```bash
cd java/web/build/site && python3 -m http.server 8000
```

開發時想要可讀的 JS（方便看錯誤堆疊）：`./gradlew web:buildSite -PjsMode=debug`。

單一檔案版：`python3 ../tools/build_single.py`（先跑 `web:buildSite`）→ 專案根目錄的 `Grid2026.html`（Three.js 與遊戲程式內嵌）。

比對工具（3.1 的遊戲核心格式，跟原版 JS 對照物理數字用，網站不使用）：`./gradlew physweb:buildCoreJs` → `physweb/build/core-java.js`。

### 網址參數與主控台

| 項目 | 說明 |
| --- | --- |
| `?seed=N` | 指定亂數種子：同一個種子、同一組設定跑出相同的比賽 |
| `G26J()` | 主控台輸入，回傳目前狀態（版本、畫面、比賽階段、玩家車速度與位置、圈數、紅燈、種子；3.3.1 起另有暖胎圈的 `fa`、`stall`、`stallLeft`、`parkT` 與向後看 `lb`），測試用 |
| `G26Jsim(…)` | 測試用，一般遊玩不會用到：`'hold'` 停住畫面迴圈的物理、`'release'` 交還給畫面迴圈；`'track'` 傳回賽車線座標與速度曲線；`'油門,煞車,方向盤,按住,步數'` 用指定輸入推進物理並傳回位置、車速、圈數與圈速；`'auto,步數'` 由測試用自動駕駛（追蹤賽車線）開玩家的車；`'cars'` 傳回每台車的名次格、圈數、完賽、位置、罰時、離自己發車格的距離；`'freeze'` 物理停住、畫面照常（截圖用）；`'place,k,後方,側邊'` 把第 k 台車放到玩家後方／側邊（公尺，側邊正數＝左）；`'gridcheck,n[,k]'` 每條賽道 n 台車的發車格與維修區車位檢查；`'gridcam'`／`'gridcam,off'` 攝影機固定在發車區上方（截圖用）。3.5.0 新增：`'viewcam,straight|brake|corner'`／`'viewcam,off'` 固定的對照位置（最長直道、降速最多的煞車區、彎道）；`'carcam,k,side|front|rear|chase|top'` 攝影機對著第 k 台車（`chase` 追尾，3.5.1）；`'film,k,n'` 自動駕駛跑 n 步、更新車身姿態、追尾跟拍第 k 台車並立刻畫一張（連續截圖用，3.5.1）；`'ghost'` 幽靈車狀態、`'ghost,on|off'` 切換（3.6.0）；`'pod'` 頒獎典禮狀態（階段、時間、建造毫秒、時間表、幾何／貼圖／著色器數量、聲音節點）、`'pod,seek,秒'`／`'pod,hold'`／`'pod,go'`／`'pod,skip'` 跳到、停住、繼續、略過，`'pod,max,起,迄'` 手與腳的最大誤差（3.7.0）；`'autoset,倍率,公尺'` 自動駕駛的速度倍率與離路邊的距離（3.5.2；`0.8,2.6` 大多不會壓線）；`'vis'` 每台車的車身姿態（點頭、側傾）；`'autort'` 畫面迴圈即時跑物理、玩家由自動駕駛開；`'aistats'` 電腦車統計（名次變化、超車、放棄、防守、失誤、出界、碰撞、倒車、卡住）；`'scenestats'` 場景的貼圖記憶體、幾何與網格數；`'intrude'` 造景離護牆線的最小間距 |
| `?fail=…` | 測試用（3.5.2）：模擬啟動／載入失敗：`nogl` 沒有 WebGL、`init` 渲染器建立失敗、`track` 賽道步驟、`garage` 車庫步驟、`hang` 編譯材質一直沒完成、`font` 字型一直沒好、`race`／`racehang` 進比賽時出錯／逾時 |
| `?podium=N`、`&pen=S` | 測試用（3.7.0）：正賽起跑約 4 秒後直接完賽，玩家第 N 名衝線；`pen` 加上 S 秒罰時。`?fail=podium` 模擬頒獎場景建立失敗（結算表用原本的背景）；`G26Jsim('pod,rest,T')` 停在結算背景的第 T 秒、`G26Jsim('pod,max,A,B')` 逐格檢查手與腳的誤差 |
| `G26Jsim('rule,k,type,o')`、`G26Jsim('fin,N')` | 測試用（4.0.0-alpha.6）：對第 k 台車送出一筆判罰、讓玩家以第 N 名完賽 |
| `G26Jsim('viewcam,at,s,d,高,s2,d2,高2')` | 測試用（4.0.0-alpha.6）：鏡頭放在賽道座標 (s, d)，看向 (s2, d2)；`'viewcam,off'` 還原 |
| `G26Jsim('pad')` | 測試用（4.0.0-alpha.5）：手把狀態、送進比賽的輸入、選單選到的元素 |
| `G26Jsim('sc')`、`'sc,fail'`、`'sc,behind,k'` | 測試用（4.0.0-alpha.104）：安全車的狀態；現在就有一台車故障；把第 k 台車放到玩家後面 12 公尺。`?bench` 與 `?podium` 沒有安全車 |
| `?car=代碼` | 賽車檢視頁（4.0，測試用）：不載入賽道，只看一台車；拖曳旋轉、滾輪或兩指縮放，按鈕切換車隊、車號、細節等級、角度、襟翼、前輪轉向。可加 `&num=0｜1`、`&view=side｜front｜rear｜top｜fq｜rq`、`&lod=0｜1｜2`、`&gfx=low｜mid｜high`、`&ui=0`（不顯示按鈕） |
| `?bench` | 測試用（4.0.0-alpha.4）：自動開一場 12 台車的正賽、自動駕駛 30 秒，顯示平均／最低 FPS、最慢 1%、卡頓次數；可加 `&gfx=low／mid／high／cine`、`&track=代號`、`&tod=dawn／day／dusk／night`、`&look=old`。不寫入存檔 |
| `?look=old` | 測試用：完全不換著色器，用 4.0.0-alpha.3 以前的畫法（著色器編譯失敗時也會自動切到這個） |
| `?grid=N`、`?dynres=0` | 測試用：正賽 N 台車（11–30）、關閉動態解析度（量效能用） |

## 部署

- 推上 `main` → `.github/workflows/pages.yml`：`web:buildSite` 建出這一版放在網站根目錄、`tools/build_single.py` 產生 `Grid2026.html`、`classic/` 原樣放在 `/classic/`；以前的 `/next/`、`/java/` 留一個轉址頁回到首頁。
- 推上 `java` 分支 → `.github/workflows/next.yml`：取出 main 建出正式網站，再把 `java` 分支的這一版放進 `/next/` 一起部署（合併前預覽用）。
- 第一次使用前：GitHub 專案 → Settings → Environments → `github-pages` → Deployment branches and tags 加入 `java`（預設只允許 main 部署，沒加的話 `next.yml` 的部署步驟會被擋下來）。

## 存檔（localStorage，鍵名與格式照原版）

| 鍵 | 內容 | 這一版 |
| --- | --- | --- |
| `grid26.settings` | 輔助、車輛設定、按鍵、觸控版面、畫質、音量……（JSON）；3.3.0 起多了 `assist.mirror`、`assist.lookBack`、`keys.lookBack`、觸控位置 `tBack`、`rMirror` | 讀寫；不認得的欄位照原樣保留 |
| `grid26.name` | 車手名稱 | 讀 |
| `grid26.num` | 玩家自選的車號，空白＝車隊的車號 | 讀寫 |
| `grid26.team`、`grid26.track`、`grid26.diff`、`grid26.mode`、`grid26.laps`、`grid26.form`、`grid26.ttStart`、`grid26.cam`、`grid26.cars` | 上次的選擇（`grid26.team` 3.4.0 起可以是 `5`；`grid26.cars` 出賽車數 12／10，3.4.0 起） | 讀寫 |
| `grid26.mute` | 靜音 | 讀寫 |
| `grid26.lb.<賽道>` | 計時賽排行榜（每條賽道最快 10 筆，`core: 'java'`、`ver` 為跑出成績的版本號，例如 `'3.3.0'`） | 讀寫（排行榜視窗顯示兩個版本的成績，標出 Java／JS） |
| `grid26.tt.<賽道>` | 賽道紀錄 | 讀 |
| `grid26.bench.<賽道>` | 基準成績（依賽道形狀簽章快取，與原版算出的內容逐字相同） | 讀寫 |
| `grid26.tutNoAsk`、`grid26.guide`、`grid26.tod` | 不再詢問教學、選賽道導覽看過了、夜間賽時段 | 讀寫（與原版相同；Java 版讀寫的鍵名清單與原版 v2.22.1 完全一樣） |

## 階段

| 版本 | 內容 |
| --- | --- |
| 3.2.0-alpha.1（第 1 階段） | 專案結構、Gradle、TeaVM、Actions；bridge（Three.js、DOM、Web Audio、localStorage、觸控與鍵盤）；Red Bull Ring 等 18 條賽道的路面、高低差、路緣、護牆、草地、天空（與原版位元相同）；照原版物理的可駕駛賽車；追尾與座艙鏡頭（固定步長＋畫面插值）；鍵盤與觸控（含自訂按鍵位置、離合器擺放、重疊檢查）；有進度的載入畫面；TeaVM 限制清單 |
| 3.2.0-alpha.2（第 2 階段） | 輪胎（S/M/H、每輪磨耗與溫度）、能量（0/140/220/280 kW、OT 315、偵測點 1 秒內 350 kW）、X/Z 空力、彈射起步、輔助、方向盤重量與阻尼、維修區限速、完整 HUD（效能顯示、SVG 方向盤）、賽車線顯示、全部賽道細節、3 條賽道圈速對照 |
| 3.2.0-alpha.3（第 3 階段） | 電腦車（路線、速度、超車與防守、OT／ERS、進站策略、難度）、車與車碰撞、比賽狀態機（發車格方框、箭頭、停車提示）、計時、區段、名次、差距、最快圈、罰則、進站、計時賽與排行榜、每條賽道 AI 跑 3 圈 |
| 3.2.0-alpha.4（第 4 階段） | 全部選單（主選單、車隊車庫、選賽道與導覽、設定、暫停）、觸控模式與版面編輯器、新手教學、觀眾、雲、依畫質的場景 |
| **3.2.0**（第 5 階段） | 各車隊引擎聲、設定匯出入、v2 存檔相容檢查、效能、檔案大小與載入時間、網站首頁換成 Java 版、v2 放在 /classic/、排行榜記錄版本號、全部賽道正賽／計時賽／暖胎圈測試 |
| **3.3.0** | 後照鏡（後方攝影機＋低解析度畫面：座艙左右鏡、畫面上方寬幅後視畫面，左右翻轉、省效能的繪製範圍）、向後看（B 鍵／觸控按鈕，按住或切換）、版面編輯器可調整後照鏡與向後看按鈕、維修區車庫合併繪製 |
| **3.3.1** | 觸控按鈕不會卡住（漏收放開事件、沒有手指、切到背景、轉方向都放開）、暖胎圈停太久先倒數 5 秒且看後面／在發車格等前車／操作中不累計、被接手後任何操作立刻接手、按煞車只在回發車格對正時倒車 |
| **3.4.0** | 第 6 支車隊 Solenne Racing（wave 塗裝、新的引擎聲、車庫與維修區）、正賽 12 台車（比賽設定可改 10 台）、銀石發車格前移 30 m、後照鏡大小／位置／透明度設定與暫停中即時預覽、手機設定頁捲動與版本號、配置編輯器工具列避開後照鏡 |
| **3.5.0** | 電腦車：沿賽道移動＋車身動態（煞車點頭、加速後蹲、過彎側傾、前輪轉角、壓路緣震動、出彎小甩尾、鎖死冒煙）、每位車手的個性（攻擊性、穩定度、煞車點、走線、起步反應）、吸尾流與直道末端超車、超不過退回、防守只換一次線、輪胎舊了保守、依難度的小失誤；路面：碎石顆粒底圖＋大片色差（各畫質）、高畫質 Standard 材質＋法線、每條賽道的柏油色調、街道賽補丁與人孔蓋、煞車痕與出彎胎痕、凸起的路緣石、香腸路緣石、遠處不消失的白線、彩繪緩衝區、卵石碎石區、草地割痕與磨損；造景：三種樹＋遠處貼片、地平線剪影（阿爾卑斯雪山、森林、城市天際線與夜間窗戶、沙丘、海岸）、摩天輪與雲霄飛車、港口水面與遊艇、沙丘、崗亭、電視攝影塔 |
| **3.5.1** | 電腦車過彎與出彎的修正：車頭朝實際行進方向、賽車線直接跟著走（離線距離用彈簧移動）、真的偏航角速度（前輪轉角與側傾不再頂在上限）、車速就是實際速度（圈速維持 3.5.0 的難度）、並排時限制靠近的速度、換線與被撞開連續移動、甩尾減半；暖胎圈同樣修正 |
| **3.5.2** | 啟動與載入失敗的錯誤畫面（`Fail`：偵測 WebGL、步驟出錯與逾時、回主選單、經典版連結）、3D 畫面中斷時自動暫停與恢復、效能資訊框只在比賽中顯示（選單可另外打開）、設定畫面與效能框共用同一個 FPS 數字 |
| **3.6.0** | 計時賽的幽靈車：錄製與壓縮（`Ghost`，純 Java）、存檔與賽道版本（`GhostStore`）、半透明車（`GhostCar`）、小地圖與即時差距、設定、排行榜刪除、設定代碼匯出匯入 |
| **3.7.0** | 正賽結束後的頒獎典禮：獨立場景（`PodiumScene`）、車手與頒獎人員走路與握持（`PodiumPeople`、`PodiumWalk`，骨架從 `Crew` 抽成 `Human` 共用）、流程、字幕與略過（`Podium`）、結果快照（`Standings`）、合成音樂（`PodiumMusic`）、結算表「重看頒獎」、設定（完整／精簡／關閉） |
| **4.0.0-alpha.130**（這一版，測試） | `World.towOf`：玩家的尾流（條件同 `Drivers.tow`）；`Race.towMax` 是空氣阻力最多少掉的比例，`CarCore.tow` 是現在的值 |
| **4.0.0-alpha.129**（測試） | `Career.seats`（每個車位是哪位車手）、`market`（季末轉隊）、`pick`（選勁敵）、`pace(車隊, 第幾台)`；賽季存檔記的仍是車位，名字由 `Career.seatName` 換算；車號跟著車手（`CarNumber.of`） |
| **4.0.0-alpha.1**（測試） | 模型重做的第一階段：賽車。車身、前後翼、底板、駕駛艙、懸吊、輪胎全部重做（`CarShape`、`CarBuild`、`CarMesh`），六隊新塗裝（`CarPaint`），三級細節共用幾何，賽車檢視頁（`CarViewer`）；只換外觀，物理、電腦車、碰撞、賽道都沒有改。人物與場景留在後面的階段 |
| **4.0.0-alpha.2**（測試） | 更新檢查：選單時讀 `version.json`（`Update`、`util/Ver`），有新版本就提示並更新；首頁載入程式檔時帶版本號（`?v=…`，`web/build.gradle`） |
| **4.0.0-alpha.3**（測試） | 修正：低畫質的駕駛艙視角多出一條防護環（`CarBuild`） |
| **4.0.0-alpha.4**（測試） | 畫面質感第一步：ACES 色調映射、四個時段、方向性的霧與天空、統一的環境反射（`Look`、`Atmos`、`bridge/LookGl`），車子與場景的影子（`Shadow`）、接觸陰影（`Contact`）、「電影」畫質、`?bench` 效能實測（`ui/Bench`） |
| **4.0.0-alpha.5**（測試） | 防鎖死煞車與鍵盤煞車漸進（`CarCore.antiLock`）、手把（`Pads` 讀取、`Pad` 對應與裝置切換、`PadNav` 選單操作、`PadTab` 設定）、頒獎典禮放慢（`PodiumCue`）、結算畫面用頒獎台當背景（`Podium`、`PodiumScene.rest`） |
| **4.0.0-alpha.6**（測試） | 判罰重寫（`Rules`：四輪界線、免罰、持續出界、抄捷徑、讓位、搶跑）與顯示；賽道分段路寬（`Widths`）、連續護牆（`TrackBuilder.smoothWalls`，扇形內場刪掉）、緩衝區與路緣石（`Runoff`，畫面與物理同一份資料）、傾斜彎的漸變；排行榜新舊賽道分開（`Leaderboard`，key 加「.w1」） |
| **4.0.0-alpha.7**（測試） | 好幾支手把（`Pad.plug`、`adopt`、`lost`、`pressed`；`Pads.scan`）：開車中不換、斷線一律暫停、按下按鍵才換、設定分頁選手把（`PadTab`） |
| **4.0.0-alpha.132**（測試） | 重播拍照（`Photo`：繞著車的自由鏡頭、焦段、觸控／滑鼠／鍵盤／手把；存圖在 `bridge/Shot`，同一格用較高解析度多畫一張）；`G26Jsim('rep,photo')`、`'rep,pose,方向,仰角,距離,焦段'` |
| **4.0.0-alpha.128**（測試） | 手機的「比賽設定」顯示判罰說明（`#judgeNote`、`#ttJudge`，樣式在 `Page`） |
| **4.0.0-alpha.127**（測試） | 每日挑戰：題目、連續天數與存檔 `grid26.daily` 在 `Daily`，按鈕、視窗與結算在 `DailyView`；挑戰暫時換掉 `Options`，輪胎用 `Options.dayTyre`、預報用 `Sky.fixed`，離開就還原 |
| **4.0.0-alpha.122** | 結算的「判罰」分頁（`Screens.penTable`、`Standings.Pen`；文字在 `RaceSession.ruleWhere`、`ruleWhy`、`ruleMild`） |
| **4.0.0-alpha.121**（測試） | `Awards.progress`、`share`：還沒解鎖的成就的進度；最好名次以 `bf`、`bq` 放在 `grid26.ach` |
| **4.0.0-alpha.120**（測試） | `CarModel.steerHands` 剛切到駕駛艙視角的第一格只記檔位與模式；`Career.stops` 一季只排一次 |
| **4.0.0-alpha.119**（測試） | `Rules.giveStep`：`Off.giveOk` 在玩家踩油門時歸零，斷斷續續放慢不再算讓過 |
| **4.0.0-alpha.118**（測試） | `Rules.giveStep`：玩家鬆油門放慢累計 `GIVE_OK` 秒就算讓過；`Judge.PRO` 一圈最多記 3 次、讓位 8 秒 |
| **4.0.0-alpha.117**（測試） | `race/Judge`：判罰的嚴謹程度（四段加計時賽的數字都在這裡），`Rules.lv` 決定這場用哪一段；存在 `assist.judge` |
| **4.0.0-alpha.116**（測試） | `World.wxSee`、`wxEager`：變天的比賽每台電腦車看得到多久以後的路面、要多有把握才進站 |
| **4.0.0-alpha.112**（測試） | `SafetyCar.green` 取消已經過期的預定故障、`deploy` 清掉 OT 資格、`bunched(slack)` 容許一個空隙；`Timing` 安全車期間不偵測 OT；`Hud` 不播「超車成功」 |
| **4.0.0-alpha.111**（測試） | 傾斜轉向：`bridge/Motion`（deviceorientation 與 iOS 的同意）、`input/Tilt`（重力在螢幕平面上的角度、正中、收不到資料時退回滑動）；`CarCore.tiltIn` 讓手機的小角度不算「玩家正在操作」 |
| **4.0.0-alpha.109**（測試） | 排位賽：`race/Quali`（規則與成績）、`ui/QualiView`（結果與暫停選單）；`Options.solo()` = 計時賽或排位賽，`Options.tt()` 只有計時賽；`Race.gridOrder` 是排好的發車順序 |
| **4.0.0-alpha.108**（測試） | 雨燈：`CarModel.rearLight` 下雨時固定閃爍、`CarModel.rainGlow` 朝後的光暈；輪胎使用長條圖：`Rules.firstTyre` 與 `Rules.Pit.comp` 記錄每台車的輪胎，`Standings.stints` 換算成圈數，`Screens.tyreChart` 畫圖 |
| **4.0.0-alpha.107**（測試） | `CarCore` 維修道限速器作用時不放電、OT 在電量剩 1% 時關閉；`Timing.crossLine` 計時賽在維修道裡過線不開始計時；`Tyres.dry` 記得換雨胎前的乾胎；`Hud` 標出不計的上一圈；`Menus.tpStatFix` 賽道載入後更新獎牌目標；`Options.wxLevel` 不再看 `Look.on`（`Weather.want` 才看） |
| **4.0.0-alpha.98**（測試） | `People.FOLD` 不對長度 0 的向量做 `normalize`（ANGLE D3D11 會畫出黑點）；`PodiumScene` 通道底面抬高 1 公分、依 `Options.wxLevel` 變成陰天與濕地面 |
| **4.0.0-alpha.110**（測試） | 比賽中變天：`Sky`（預報與這一場的雨量、雲、路面濕度，都是比賽時間的函數，重播也用它）；`Phy.compounds`／`grip`／`wear` 的濕度改成連續的 0–2；`World.skyStart`／`wxDecide`：每台電腦車自己的輪胎、速度曲線與進站判斷；`Weather.at`、`Atmos.light` 逐步改變光線；`Hud.weather` 與 `RaceSession.pitPick` 選下次進站的輪胎 |
| 4.0.0-alpha.106 | `SafetyCar.step`：綠旗後繼續開到停車處再收掉；`SafetyCar.solid`：開進維修道後不和玩家碰撞 |
| 4.0.0-alpha.104 | `ai/SafetyCar`：故障車、安全車出動到綠旗的狀態機、`cap(k)` 全場限速與不可超車；`render/SafetyCarView` 車的模型；`Events.SAFETY`、`Rules.R_SC`；重播每格多 6 個數字 |
| 4.0.0-alpha.97 | `World.trackK`：銀石、巴庫、COTA 的電腦車目標速度 ×1.06；`People.FOLD` 的 `pow` 底數不小於 0（部分顯示卡會畫出黑點）；`Menus` 在生涯總部改起跑胎時不動進站胎 |
| 4.0.0-alpha.96 | 雨胎與濕路面：`Phy.grip`／`wear`／`heat`（配方 3 半雨胎、4 全雨胎 × 路面 0 乾、1 濕地、2 下雨）；`Options.wet`（計時賽一律 0）；`RaceSession.profiles` 開賽時依路面重算速度曲線；`Tyres.rivals` 是電腦車畫面上的輪胎；`Menus.fitTyres` 換天氣時換胎 |
| 4.0.0-alpha.95 | 駕駛艙的手重做：`tools/people/grip.py` 的 `HK` 把手縮到真人比例、握姿重新最佳化、關節與掌面 `palm_`；`Wheel.grip` 用平滑曲線做握把 |
| 4.0.0-alpha.94 | `render/Look` 的 `PAINT`：車漆映出天空、雲、天際線與地面；`Look.bump` 做柏油的起伏；`Atmos` 白天的太陽改低、改亮 |
| 4.0.0-alpha.93 | 駕駛艙的雙手：`tools/people/grip.py` 把 MakeHuman 的手指彎到貼住握把，做成 `G26P.grip`；`People.hands`／`steer` 用四根骨頭（手、前臂、食指、拇指）跟著方向盤 |
| 4.0.0-alpha.92 | 換胎人員的原點固定在停車的位置（`PitCrew.STOP`），明顯停偏時才提早移動；原點移動時踩著的腳留在原地 |
| 4.0.0-alpha.91 | `Rules.PIT_GRACE`（罰過後才打開限速器的寬限）、`Career.champion`（世界冠軍每一隊都願意簽）、`Mirror` 車頭視角的車外鏡片 `goL`／`goR`（共用同一張後照鏡畫面） |
| 4.0.0-alpha.90 | 試玩修正：`Controls` 排行榜開著時按鍵不傳到比賽、`Leaderboard.bestEver` 的 NaN 判斷、`CameraRig` 上坡補償、`PadNav` 不選不能按的按鈕並避開固定在下面的按鈕列、設定視窗靠上與按鍵說明 |
| 4.0.0-alpha.89 | 生涯規定的進站次數 `Career.stops`（種子 `luck` 存在生涯存檔最後一欄）、`Race.mustPit` 改成次數、`World.planPits` 排多次進站；五級配方 `Phy.compounds`、各賽道的配方 `Tyres.HARD`，計時賽固定 C2–C4；第二次進站的輪胎是設定 `pitTyre2` |
| 4.0.0-alpha.87 | 換胎動作：`PitCrew.follow`（位置、方向、彎腰都有慣性）、`ease`／`arc`（動作曲線）、`tau`（停車前就開始的時鐘）；測試指令 `crewat` 印出每個人的關節位置 |
| 4.0.0-alpha.86 | 手動維修道限速器：`CarCore.pitMan`、`limOn`（設定 `assist.pitLim`，要關掉自動進站），`Rules.pitSpeed` 判超速；進站紀錄 `Rules.pits`，結算表在 `Screens.pitTable` |
| 4.0.0-alpha.85 | 計時賽輪胎不磨耗的成績用 `.w0` 的 key（`Leaderboard.split` 搬移 alpha.84 的成績、`loadWorn`、`bestEver`）；`Career.raced(0)` = 沒有名次 |
| 4.0.0-alpha.84 | 計時賽的輪胎不磨耗：`RaceSession` 開賽時把 `CarCore.wearK` 設成 0；維修道出入口的外緣 `TrackData.pitEdge`（畫面與物理共用），展開長度在 `Runoff.tap`，畫面在 `TrackScene.pit`、`gore` |
| 4.0.0-alpha.83 | 換胎：`PitCrew`（只看 `pitT` 決定畫面，不影響物理；最多兩組人，測試指令 `pitT`、`crew`、`pitin,m`）；車庫 `Crew`；袖子：骨架多一節 `tw2`（`tools/people/`），皺褶在 `People` 的 `FOLD` 著色器 |
| 4.0.0-alpha.82 | 生涯開始時可選全部六支車隊：`Career.teams`、`Career.offered`；弱隊資源多、強隊升級要等也可能失敗：`Career.fund`、`waits`、`fails` |
| 4.0.0-alpha.81 | 方向反了的提示（`Hud.wrongWay`）；動態解析度的目標固定 60 FPS，降了沒有用就升回來（`Perf`）；`bridge/WakeLock`；下載畫面在 index.html；`Storage.works` |
| 4.0.0-alpha.80 | 賽車線：`RacingLine.line` 對每個取樣點直接求最平順的線；`coarse` 是起點，也是 `radiusFactor` 的依據，所以速度曲線、獎牌與基準成績不變 |
| 4.0.0-alpha.77（測試） | 人物的肩膀：`Human.SHX`、`SHY` 與 `tools/people/rig.py` 同一組數字，改了要重跑 `tools/build_people.py` |
| 4.0.0-alpha.75 | 生涯的強制進站：`Race.mustPit`、`Rules.R_STOP`，電腦車進站在 `World.pitDrive`；圈數與輪胎磨耗在 `Career.laps`、`Career.wear` |
| 4.0.0-alpha.73 | 進頒獎典禮的停頓：`bridge/Warm`（著色器背景編譯、貼圖上傳、第一次繪製都分到很多格），步驟在 `PodiumScene.steps` |
| 4.0.0-alpha.72 | 舉獎盃的動作：`PodiumPeople.motion`（親吻、蓄力、舉高踮腳、握拳），時間在 `PodiumCue.set` |
| 4.0.0-alpha.71 | `render/Grasp`：手掌貼住的點與方向 → 手腕的位置與轉動（頒獎台的握、揮、拍手）；衣服的皺褶由 `tools/people/suit.py` 的 `folds` 依位置計算 |
| 4.0.0-alpha.70 | 解析度：`Gfx.ratioBase` 依畫質與螢幕大小決定像素比（像素預算），`Perf.dynResolution` 變慢時才降低，車庫也適用 |
| 4.0.0-alpha.69 | 人物模型：`tools/build_people.py` 把 MakeHuman 的資料（CC0）整理成 `web/src/main/webapp/lib/people.js`，建置時接在 `lib/assets.js` 後面，`bridge/People` 讀取與蒙皮（33 根骨頭由 `Human.Rig` 的關節算出來），`render/Figure` 是一個人；`Body` 只剩頭盔與帽子 |
| 4.0.0-alpha.68 | 人物網格（`render/Body`）與駕駛艙方向盤、雙手（`render/Wheel`） |
| 4.0.0-alpha.67 | 同一條計時線第一次到達才計時，掉頭開回來不重複計圈 |
| 4.0.0-alpha.66（測試） | 玩家自選車號（`race/CarNumber`、`ui/NumberView`） |
| 4.0.0-alpha.65（測試） | 鍵盤修方向時直線模式不再收回；iOS 聲音中斷後自動恢復 |
| 4.0.0-alpha.64（測試） | 重播的電視鏡頭避開號誌架柱子和告示牌 |
| 4.0.0-alpha.63（測試） | 後照鏡裡的光點依比例縮小 |
| 4.0.0-alpha.62（測試） | 手把正在操作時，碰螢幕不換裝置 |
| 4.0.0-alpha.61（測試） | 手把開車時，和開車無關的鍵不換裝置 |
| 4.0.0-alpha.60（測試） | 捲動時不改動滑桿 |
| 4.0.0-alpha.59（測試） | 手把第一次讀到時已按著的按鍵算數 |
| 4.0.0-alpha.58（測試） | 下壓力滑桿可以一次拖到底、直放升降檔按鈕換位置 |
| 4.0.0-alpha.57（測試） | 暫停卡片補一列、Esc 固定能暫停 |
| 4.0.0-alpha.56（測試） | 停在路上的車：從後面換邊、剛好過得去時慢慢通過 |
| 4.0.0-alpha.55（測試） | 電腦車停在前車後面 1 秒後會慢慢繞過去（`World.stopT`），窄賽道不再整排卡住 |
| 4.0.0-alpha.54（測試） | 電腦車判斷前後距離不受圈數影響（`World.near`），套圈時不再頂著慢車 |
| 4.0.0-alpha.53（測試） | 名次先比圈數再比時間（`Timing.finLaps`），衝線後不再計時 |
| 4.0.0-alpha.52（測試） | 新手教學的卡片讓開這一步要按的按鈕與後照鏡（`Tutorial.placeCard`） |
| 4.0.0-alpha.51（測試） | 進出維修站不再誤報出界、換視角時後照鏡不再錯開、手機首頁按鈕排成一排 |
| 4.0.0-alpha.50（測試） | 引擎聲改用物理模型 enginesound（`audio/EngineModel`，MIT） |
| 4.0.0-alpha.49 | 手把：先按住的離合器算數（`Pad.clArm`）、選單略過收起來的群組（`Dom.focusables`）與貼底的按鈕列（`PadNav.move`）；火花改成細長的面（`Effects`） |
| 4.0.0-alpha.48 | 直線／彎道模式（主動空力）預設自動切換 |
| 4.0.0-alpha.47 | iPad 建議從主畫面開啟（`Fullscreen`、`Dom.fsPad`），被系統退出全螢幕或停住時自動暫停；備份代碼含生涯與排行榜（`Js.cfgData`） |
| 4.0.0-alpha.45 | 生涯：結算看得到累計積分與下一站，回車庫自動回到生涯 |
| 4.0.0-alpha.44 | 方向按鍵的觸控範圍放大，生涯、計時賽、正賽的資訊補強 |
| 4.0.0-alpha.42 | 燈滅後離合器自動放開、點兩下不放大 |
| 4.0.0-alpha.41 | iPhone、iPad 觸控按鈕放開後卡住 |
| 4.0.0-alpha.40 | 生涯模式（`Career`、`CareerView`；賽季沿用 `Season`，另外存一本） |
| 4.0.0-alpha.38 | 沒選過起跑位置時從第 8 位起跑 |
| 4.0.0-alpha.37 | 矮的手機直拿時 X 與 OT 按鈕的位置 |
| 4.0.0-alpha.34 | 計時賽獎牌（`Medals`、`MedalView`） |
| 4.0.0-alpha.33 | 罰時放寬（`Rules`）：出界多 1 公尺才算、第 6 次起罰 3 秒、一圈最多記兩次 |
| 4.0.0-alpha.29 | 提示框、直拿的後照鏡、看台看板、星星等八個畫面修正 |
| 4.0.0-alpha.28 | 小手機的車隊卡片、賽道卡片與選項 |
| 4.0.0-alpha.27 | 排行榜的手機與平板直拿版面 |
| 4.0.0-alpha.23 | 手機與平板畫面修正、回到賽道、賽道界線可選只警告 |
| 4.0.0-alpha.20 | 錦標賽（5／10／18 站、車手與車隊積分）、可選起跑位置、電腦車每場狀態不同 |
| 4.0.0-alpha.18 | 動態模糊只留柏油與路緣石 |
| 4.0.0-alpha.17 | 賽後重播：`race/ReplayTape`（每秒 15 格的錄影、名次與精彩時刻）、`render/TvCam`（電視鏡頭的位置與切換）、`ui/Replay`（操作與畫面；`rep,…` 測試指令） |
| 4.0.0-alpha.16 | 錦標賽（5／10／18 站、車手與車隊積分）、可選起跑位置、電腦車每場狀態不同 |
| 4.0.0-alpha.15 | 地面動態模糊（只改畫面，高畫質以上）：`Look.smear` 依面積大小用三種取樣方式，`Look.motion` 由 `CameraRig` 給速度 |
| 4.0.0-alpha.12（測試） | 天氣（只改畫面）：`Weather`（狀態、雨絲、水花、倒影的時機）、`bridge/WetGl`（鏡射攝影機、倒影貼圖、部分上傳）、`Atmos.overcast`（陰天的光線）、`Look.sheen` 的濕路面段落；即時胎痕（`TyreMarks`）；自己寫的著色器要加 three.js 的對數深度片段，否則會被場景擋住 |
| **4.0.0-alpha.14**（測試） | 各賽道的特色（只改畫面）：`Landmarks`（找得到空地、最常出現在正前方的位置；造型；`viewcam,lm0` 測試視角）、`Palms`（棕櫚，一次繪製）、`Surface.resurfaced`（重鋪路段）與 `paint`（各國配色）、`Look.distant`（遠山少一點霧） |
| 4.0.0-alpha.13 | 試玩修正（手機第一次玩的選單）；alpha.11 遙測比較、alpha.12 畫面特效在另外的分支 |
| 4.0.0-alpha.12（測試） | 天氣（只改畫面）：`Weather`（狀態、雨絲、水花、倒影的時機）、`bridge/WetGl`（鏡射攝影機、倒影貼圖、部分上傳）、`Atmos.overcast`（陰天的光線）、`Look.sheen` 的濕路面段落；即時胎痕（`TyreMarks`）；自己寫的著色器要加 three.js 的對數深度片段，否則會被場景擋住 |
| 4.0.0-alpha.11 | 遙測比較：每一筆行車紀錄加上速度、油門、煞車、檔位、轉向（`Ghost.tel`，存檔的 `q` 欄位，可以沒有），比較畫面（`ui/TelView`） |
| **4.0.0-alpha.10**（測試） | 車身細節（`CarBuild`：前翼、導流板 `boardTop`／`boardSide`、底板 `floorEdge`、後翼端板；`CarPaint`：百葉、接縫、贊助商貼片）與燈號（`CarModel.rearLight`、`sideLight`） |
| **4.0.0-alpha.9**（測試） | 外部素材（CC0）：`tools/build_assets.py` 把下載的貼圖與模型縮小成 `web/src/main/webapp/lib/assets.js`，`bridge/Assets.java` 讀取；柏油、草地、砂地、水泥護牆、樹木與灌木；樹林沿賽道成片；樹依距離切換立體與貼片，地形分塊，地面最後畫。`?assets=0` 改用程式產生的畫法 |
| **4.0.0-alpha.8**（測試） | 合併 alpha.4；賽道：細顆粒柏油、立體樹冠、連續看板、護欄與防撞墊貼圖、街道賽圍網；車輛：開放式輪圈、煞車碟發熱、轉速模糊；動畫：玩家車身姿態、火花、揚塵、追尾鏡頭速度感（`assist.camFx` 可關） |

## TeaVM 0.13 的注意事項（不照做的話結果最後一位會與 JS 不同）

1. `Math.hypot` 被編成 `sqrt(a*a+b*b)`；`(double)(float)x` 被編成什麼都不做（不是 `Math.fround`）。一律用 `JsMath.hypot`、`JsMath.f32`、`JsMath.parse`，啟動時 `JsHooks.install()` 換成 JS 的 `Math.hypot`、`Math.fround`、`Number()`。
2. 運算式的括號會被拿掉：`a*(b*c)`、`a+(b+c)`、`x += b+c` 會被印成由左往右算。把括號那一項放左邊：`(b*c)*a`、`(b+c)+x`。
3. `x > 0` 會被編成 `!(x <= 0)`：x 是 NaN 時結果相反。可能是 NaN 的值先用 `Double.isNaN` 排除。
4. `Math.min`／`Math.max` 遇到 NaN 或 -0 的結果與 JS 不同。
5. release 建置不縮短名稱（`setObfuscated(false)`）：縮短名稱時 `@JSBody` 的參數會被改名成 b、c、d…，script 裡宣告的區域變數不會跟著改，同名時會蓋掉參數（`canvas(w, h)` 的高度因此變成 0）。之後要縮短名稱的話，script 裡的區域變數都要改成不會撞名的名字。
6. javac 會把很長的字串常數接起來，超過 65535 位元組就編不過：產生的樣式表每段放在自己的方法裡（`css0()`…）。
7. Java 的 `double[]`／`float[]` 傳給 JS 是同一塊記憶體（`Float64Array`／`Float32Array`），可直接當 Three.js 的頂點資料。
8. 不要用 `String.split`、`replaceAll`、`matches`、`Pattern`：TeaVM 會把整個 `java.util.regex` 編進來（release 多約 400 KB）。用 `util.Str` 的 `split(s, ch)`、`collapseSpaces(s)`；真的要正規表示式就在 bridge 裡用 `@JSBody` 呼叫 JS 的 RegExp。

## TeaVM 不支援或行為與 JVM 不同的 Java 功能（實測）

用 30 多個小程式分別在 JVM 與 Chromium（TeaVM debug 與 release）跑過對照。

| 功能 | TeaVM 的結果 | 遊戲裡的做法 |
| --- | --- | --- |
| 整數除以 0 | 得到 0，不會丟 `ArithmeticException` | 除數先檢查 |
| 陣列超出範圍 | 不會丟例外，讀到 `undefined`（變成 0 或 null） | 索引自己夾在範圍內 |
| 對 null 呼叫方法 | JS 的 `TypeError`，`catch (NullPointerException)` 接不到 | 先判斷 null |
| `getStackTrace()` | 長度 0 | 除錯看瀏覽器主控台 |
| 反射：`Class.forName(..).getDeclaredConstructor().newInstance()` | `NoSuchMethodException`；`getDeclaredMethods` 只有一部分 | 不用反射，直接 new |
| `ServiceLoader` | 找不到任何實作 | 不用 |
| `java.io.File`、檔案系統 | `exists()` 永遠 false | 存檔只用 `save.Storage`（localStorage） |
| `java.util.Random(種子)` | 忽略種子，每次結果不同 | 一律用 `util.Rng`（與原版 JS 相同的亂數序列） |
| `Math.hypot` 很小的數 | `hypot(3e-200,4e-200)` 得 0（JVM 是 5e-200） | 用 `JsMath.hypot` |
| `String.lines()` | 建置失敗 | 用 `Str.split(s,'\n')` |
| `Thread.sleep` 在 JS 回呼（事件、requestAnimationFrame）裡 | 丟「Suspension point reached from non-threading context」 | 不用 sleep，用計時器或每畫面累計時間 |
| `long` 運算 | release 比 `int` 慢約 40 倍（BigInt） | 物理與迴圈只用 `int`／`double` |
| `String.format`、`DecimalFormat` | 可以用，但 release 多約 400 KB | 用 `Js.fixed`（等於 JS 的 `toFixed`） |
| 正規表示式 | 可以用，但 release 多約 400 KB | 見上面第 8 點 |

可以正常使用的：`(double)(float)` 單純轉型、`java.time`、stream、record、switch 運算式、`instanceof` 模式比對、文字區塊、`strip`／`repeat`／`isBlank`、`Thread`（綠色執行緒）、`Timer`、`synchronized`、`ConcurrentHashMap`、`WeakReference`、`String.hashCode`（與 JVM 相同）。

## iPhone／iPad Safari

- **需要 iOS／iPadOS 15 以上**：TeaVM 的執行環境載入時會建立 `BigInt64Array`，iOS 14 以前的 Safari 沒有，整個遊戲會載入失敗。原版 v2 沒有這個限制。
- 聲音：Safari 的 `AudioContext` 一開始是暫停的，要在第一次觸碰或按鍵時 `resume()`（`audio` 套件已照原版在第一次輸入時處理）。
- 觸控用 pointer／touch 事件並設 `passive:false` 才能擋住捲動與雙擊縮放；`touch-action:none` 照原版的樣式表。
- 瀏海與 Home 指示條：用 `env(safe-area-inset-*)`；觸控按鍵的安全範圍由 `#safeProbe` 量出來（`TouchLayout.safeBox`），跟原版一樣。
- 這裡只能用 Chromium 測試（844×390 與 1180×820），實機 Safari 需要你試玩確認。

## 後續階段要注意的事

- 新的程式碼不要用正規表示式、`String.format`、反射、`Random`、`long`（見上表），建置後看一下 `grid2026.js` 大小有沒有突然變大。
- 跟原版 JS 比對數字時，算式照「TeaVM 0.13 的注意事項」寫，比對工具（`physweb`、`cmptrack`）每次改物理都要重跑。
- `@JSBody` 的 script 不要寫立即執行函式 `(function f(){…})(x)`：TeaVM 重新輸出時會把外面的括號拿掉，變成只宣告、沒有執行（不會報錯）。改成 `var f=function(){…};f(x)`。
- three.js 的內建著色器片段由 `Look` 在啟動時換掉；新的材質要自己決定：會發光或介面性質的用 `Look.glow`，黑色半透明貼花用 `Look.dark`，頂點很多的小東西用 `Look.pix`。
- `@JSBody` 只放在 bridge 套件；script 裡的區域變數不要跟參數撞名（以後打開名稱縮短時才不會出錯）。
- 新的 localStorage 鍵名與格式一律照原版，不要自己發明。
- 賽道形狀改了（路寬、窄段、傾斜、起跑線）時，`Leaderboard.geoSig` 要跟原版的 `GEO_REV`／`geoSig` 一起改，否則兩個版本的基準成績快取會互相覆蓋。
- 版面相關的元素 id 不要跟原版樣式表撞名（例如原版 `#mTeam{display:none}` 曾讓預覽版選單的選項消失，所以預覽版選單用 `j` 開頭的 id）。
