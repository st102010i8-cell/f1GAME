# Grid 2026 方程式賽車

瀏覽器裡的 3D 方程式賽車遊戲（Three.js r128）。3.2.0 起整個遊戲用 Java 17 撰寫，由 TeaVM 編譯成 JavaScript 在瀏覽器執行；純 JavaScript 的經典版 2.x 保留在 `/classic/`。

- 18 條賽道（含原創練習賽道，依難度排列）、6 支原創車隊（3.4.0 加入 Solenne Racing）、正賽 12 台車（可改成 10 台）與計時賽
- 賽道功能：高低差、傾斜彎（贊德沃特、馬德里、吉達 T13；傾斜越大過彎越快）、窄街道（巴庫城堡段最窄約 10 公尺、濱海灣 Anderson 橋，護牆緊貼路緣）、夜間賽（濱海灣；比賽設定的「時段」可讓任何賽道改成白天或夜晚：夜空、照明燈柱、路面光池、建築窗戶亮燈）
- 正賽暖胎圈（比賽設定「暖胎圈」：自己跑／電腦帶跑／跳過）：全部車依發車順序跟車繞一圈、不可超車，輪胎與煞車升溫，回到起跑直道停進自己的發車格（每格有白色格框與格號，自己的格子亮黃色、上方浮著「你的位置 · P8」箭頭，畫面上方倒數剩下的公尺數，小地圖標出格子，賽車線變成指向格子的引導線；停妥轉綠並自動對正，停錯格、停太前太後會提示，超過 30 秒由電腦停進格內），全部就位才開始五盞紅燈；電腦帶跑時點一下畫面或按「接手」就換自己開
- 輪胎配方與磨耗、電能模式與 OT、維修區進站（可開啟自動進站）
- 動態賽車線：立體 V 形箭頭或平面光帶（設定與暫停選單可切換）
- 選賽道畫面：背景是所選賽道的 3D 空拍（空拍機在賽道上方 80–150 公尺跟著一台車隊配色的車沿賽車線飛行，經過重點彎道時降低高度；低畫質改成依高低差起伏的發光線形），選單透明，分成「賽道資訊／比賽設定」兩個分頁，電腦與 iPad 一個畫面看得到全部
- 選車隊畫面的車庫展示：參考真實 F1 車庫配置（亮面地板與標線、桁架與 LED 燈條、工具櫃與工作台、計時與遙測螢幕、工程師桌、備用前翼與底板、輪胎保溫毯）、開場動畫、換車隊動畫、車隊顏色的牆面與看板、穿車隊配色的維修人員（設定可關閉）；選單透明，車庫完整顯示
- 畫面之間的過場：依畫面時間推進的緩動與彈簧、交叉淡化（不會黑畫面）、開始比賽前的載入遮罩；設定可開啟 FPS 與每格耗時圖
- 選賽道畫面的新手引導（第一次進入自動開始，右上角「？引導」可重看）：聚光燈逐步說明賽道、模式、圈數與對手、輪胎與胎溫、暖胎圈、操作方式與 2026 規則，可一鍵套用新手推薦設定
- 會記住上次的車隊、賽道、模式、圈數、對手強度、輪胎與暖胎圈：再次開啟只要「下一步 → 上場」
- 後照鏡（座艙看車上的左右鏡、其他視角在畫面上方顯示寬幅後視畫面，可關閉）與「向後看」（預設 B 鍵、觸控 ↶ 按鈕，按住或按一下切換）
- 電腦車（3.5.0）：每位車手有自己的攻擊性、穩定度、煞車點與起步反應（同一個種子結果相同）；吸尾流、直道末端超車、超不過會退回、防守只換一次線並留一個車寬；看得到煞車點頭、過彎側傾、前輪轉向、壓路緣震動與鎖死冒煙。3.5.1 修正過彎斜著平移、出彎後往旁邊漂的問題：車頭朝實際行進的方向，貼著賽車線過彎
- 賽道路面與造景（3.5.0）：柏油材質與每條賽道的色調、煞車痕與胎痕、凸起的路緣石、遠處不消失的白線、彩繪緩衝區與卵石碎石區；各賽道的地平線剪影與特色景物（阿爾卑斯雪山、斯帕森林、鈴鹿摩天輪、摩納哥港口與遊艇、新加坡夜景天際線、贊德沃特沙丘…），全部是程式產生的原創造型
- 啟動或載入失敗時（例如瀏覽器沒有 WebGL）會說明原因並提供重試，不會一直轉圈；遊戲中途 3D 畫面中斷時自動暫停，恢復後接著跑（3.5.2）
- 計時賽的幽靈車：半透明的車重播這條賽道你最快的一圈，顯示即時差距（3.6.0）
- 正賽結束後的頒獎典禮：前三名車手走上頒獎台領獎、舉獎盃、噴氣泡飲與彩紙慶祝，可略過、可從結算表重看，也可以改成精簡或關閉（3.7.0）
- 賽車 3D 模型重做（4.0.0-alpha.1）：依 2026 規則的比例，車身是連續曲面（水滴形俯視、內切側箱、分層引擎蓋、弧形端板的前後翼、細中柱防護環），六支車隊各自的新塗裝與車號；近、中、遠三級細節。只換外觀，物理與手感不變。網址加 `?car` 可以單獨看車（例如 `?car=KST&view=fq`）
- 更新檢查（4.0.0-alpha.2）：網站有新版本時，選單上方會提示「有新版本」，按「立即更新」就換成新版，存檔不受影響
- 防鎖死煞車與鍵盤煞車漸進（4.0.0-alpha.5）：用鍵盤全煞車時也轉得進彎；可以關掉，自己控制
- 手把（4.0.0-alpha.5）：Xbox、PlayStation 等手把，類比油門與煞車、震動、自訂按鍵、選單也能用手把操作；可以接好幾支，在設定選要用哪一支（4.0.0-alpha.7）
- 結算畫面的背景是頒獎台：前三名拿著獎盃站在台上（4.0.0-alpha.5）
- 判罰（4.0.0-alpha.6）：用四個輪子判定出界；被別人撞出去、失控、閃避不追究；抄捷徑、界線外超車不讓回會罰時；畫面與結算表寫出原因與彎號
- 賽道（4.0.0-alpha.6）：路寬依實際量測分段變化；連續的護牆；柏油、砂石、草地緩衝區；路寬改過的賽道，排行榜新舊成績分開
- 鍵盤、觸控與手把操作、新手教學、畫質分級、全螢幕（iPhone 可加入主畫面）

目前版本：**v4.0.0-alpha.7**（測試版：手把修正；4.0.0-alpha.6：判罰系統、賽道路寬與護牆；更新紀錄見 [CHANGELOG.md](CHANGELOG.md)）

### 新版與經典版

網站同時公開兩個版本，存檔共用：

| 版本 | 網址 | 程式 | 原始檔 |
| --- | --- | --- | --- |
| 新版 3.x | `https://st102010i8-cell.github.io/f1GAME/` | 全部 Java（TeaVM 編譯成 JavaScript） | `java/` 資料夾 |
| 單一檔案版 | `https://st102010i8-cell.github.io/f1GAME/Grid2026.html` | 同上，Three.js 與遊戲程式內嵌在一個 HTML | 由 `tools/build_single.py` 產生 |
| 經典版 2.x | `https://st102010i8-cell.github.io/f1GAME/classic/` | 純 JavaScript（2.22.x） | `classic/` 資料夾 |

- 兩版在同一個網域，localStorage 的 `grid26.*` 鍵名與格式相同：設定、自訂觸控按鍵配置、車手名字、上次的選擇、排行榜與賽道紀錄都共用
- 設定存檔時，兩版都會把自己不認得的欄位照原樣寫回，不會刪掉另一版存的欄位
- 設定畫面的「設定代碼」兩版通用：一邊複製的代碼可以在另一邊套用
- 排行榜只有一個：每筆成績有 `core` 欄位（`java`＝新版、`js`＝經典版；之前的成績沒有這個欄位，視為 `js`），新版的成績另外記 `ver`（版本號）；榜上車手名字旁顯示「Java 3.2.0」或「JS v2」
- 主選單右上角：新版有「經典版」按鈕，經典版有「新版」按鈕
- 以前的測試網址 `/next/`、`/java/` 會自動轉回首頁
- 經典版只改了共用存檔需要的部分（見 `classic/CHANGELOG.md` 的 2.22.2），其餘和 main 上最後的 2.x（v2.22.1）相同；單一檔案版用 `python3 classic/tools/build_single.py` 重新產生 `classic/Grid2026.html`
- 新版需要 iOS／iPadOS 15 以上的 Safari（TeaVM 的執行環境用到 `BigInt64Array`）；更舊的裝置請用經典版

#### 兩版的 localStorage 鍵（完全相同）

| 鍵 | 內容與格式 | 新版 3.x | 經典版 2.x |
| --- | --- | --- | --- |
| `grid26.settings` | JSON：`keys`（動作 → 兩個按鍵碼）、`assist`（輔助、音量 `vol`、操作方式 `steerMode`、畫質、賽車線…）、`setup`（車輛調校、輪胎）、`touchLayout`（平板）／`touchLayoutM`（手機）自訂觸控按鍵位置 `{cx,cy,s,w,h}`。3.3.0 新增 `assist.mirror`（`off`／`auto`／`top`）、`assist.lookBack`（`hold`／`toggle`）、`keys.lookBack`、觸控位置的 `tBack`（向後看按鈕）與 `rMirror`（上方後視畫面）。3.4.0 新增 `assist.mirrorSize`／`mirrorPos`／`mirrorAlpha`（平板／電腦）與 `mirrorSizeM`／`mirrorPosM`／`mirrorAlphaM`（手機）：後照鏡大小 `0.5`–`1.5`、位置 `top`／`tl`／`tr`／`custom`、透明度 `0.6`–`1`。3.5.2 新增 `assist.perfMenu`（選單也顯示效能資訊），3.6.0 新增 `assist.ghost`、`assist.ghostOp`（幽靈車開關、透明度），3.7.0 新增 `assist.podium`（頒獎典禮 `full`／`short`／`off`，沒有這個鍵時當作 `full`）；經典版不認得但會原樣保留 | 讀寫 | 讀寫 |
| `grid26.name` | 車手名稱字串（最多 16 字，空白顯示「玩家1」） | 讀寫 | 讀寫 |
| `grid26.team` | 車隊編號 `0`–`5`（`5`＝Solenne Racing，3.4.0 起；經典版只認得 `0`–`4`，讀到 `5` 時用它自己的預設車隊） | 讀寫 | 讀寫 |
| `grid26.track` | 上次的賽道 id（例如 `jp-1962`） | 讀寫 | 讀寫 |
| `grid26.mode` | `race`／`tt` | 讀寫 | 讀寫 |
| `grid26.laps` | `3`／`5`／`8` | 讀寫 | 讀寫 |
| `grid26.diff` | 對手強度（`0.88`–`1.02`） | 讀寫 | 讀寫 |
| `grid26.form` | 暖胎圈 `self`／`auto`／`skip` | 讀寫 | 讀寫 |
| `grid26.ttStart` | 計時賽起步 `pit`／`fly` | 讀寫 | 讀寫 |
| `grid26.tod` | 時段 `auto`／`day`／`night` | 讀寫 | 讀寫 |
| `grid26.cam` | 視角 `0`–`2` | 讀寫 | 讀寫 |
| `grid26.cars` | 正賽出賽車數 `12`／`10`（3.4.0 起） | 讀寫 | 不讀 |
| `grid26.ghost.<賽道 id>` | 計時賽的幽靈車（3.6.0 起）：JSON `v`、`g` 賽道版本、`t` 圈速、`n` 筆數、`pb`、`team`、`name`、`ver`、`d`、`p` 壓縮的行車紀錄 | 讀寫 | 不讀 |
| `grid26.mute` | 引擎聲關閉 `1`／`0` | 讀寫 | 讀寫 |
| `grid26.tutNoAsk` | 不再詢問新手教學 `1` | 讀寫 | 讀寫 |
| `grid26.guide` | 選賽道引導看完 `done` | 讀寫 | 讀寫 |
| `grid26.lb.<賽道id>` | 排行榜 JSON 陣列（最快 10 筆）：`{t,s:[S1,S2,S3],team,num,name,ty,d,core,ver}`；`core` 從 3.1.0／2.22.2 起才有，沒有時視為 `js`；`ver`（版本號）從 3.2.0 起由新版寫入，經典版不寫但會保留 | 讀寫（寫 `core:'java'`、`ver:'3.2.0'`） | 讀寫（寫 `core:'js'`） |
| `grid26.tt.<賽道id>` | 賽道紀錄秒數（小數 3 位） | 讀寫 | 讀寫 |
| `grid26.tt.<賽道id>.name` | 賽道紀錄的車手名稱 | 讀寫 | 讀寫 |
| `grid26.bench.<賽道id>` | 排行榜灰色基準成績的快取 `{v:1,g,rows}`（依賽道形狀簽名 `g` 自動重算；兩版算出的數值相同） | 讀寫 | 讀寫 |



### 全部程式用 Java 寫

3.2.0 起畫面、選單、車庫、觀眾、音效、觸控、存檔也和物理、電腦車、比賽流程一樣用 Java 17 撰寫，由 TeaVM 0.13 編譯成 `js/grid2026.js`。瀏覽器功能（Three.js、DOM、Web Audio、localStorage、觸控與鍵盤事件）只在 `bridge` 套件裡綁定；`index.html` 只載入 Three.js 與編譯結果，沒有遊戲邏輯。物理固定步長 1/120 秒，畫面在兩步之間內插。

- `?seed=N`：指定亂數種子，同一個種子跑出完全相同的比賽，方便除錯
- 主控台的 `G26J()`：目前的版本、畫面、比賽階段、車速、圈數等（測試用）

套件、建置方式、TeaVM 的注意事項見 [java/README.md](java/README.md)。

## 怎麼玩

**線上**：開啟 GitHub Pages 後，網址是
`https://st102010i8-cell.github.io/f1GAME/`（設定方式見 [GitHub 指南](docs/GITHUB_GUIDE.md)）。

**本機**：需要 Java 17。在專案資料夾執行

```bash
cd java && ./gradlew web:buildSite
```

```bash
cd java/web/build/site && python3 -m http.server 8000
```

然後開 `http://localhost:8000/`。不想建置的話，直接用瀏覽器開專案根目錄的 `Grid2026.html` 也可以。字型從 Google Fonts 載入，沒有網路時改用系統字型。

## 單一檔案版

`Grid2026.html` 是整個遊戲打包成的單一 HTML 檔（Three.js 與編譯好的遊戲程式全部內嵌），可以直接用瀏覽器開啟或另外存放。改了 Java 程式後先建置，再重新產生：

```bash
cd java && ./gradlew web:buildSite && cd .. && python3 tools/build_single.py
```

推上 main 時 GitHub Actions 也會自動重新產生網站上的那一份。

## 檔案結構

```
java/                 遊戲本體（Java 17＋TeaVM）：game（全部遊戲程式）、web（編譯成網站）、physweb（跟原版 JS 對照物理數字的比對工具）；結構見 java/README.md
java/game/src/main/java/com/grid2026/
  bridge/             唯一能寫 JS 的地方：Three.js、DOM、Canvas、Web Audio、localStorage、JSON
  track/              18 條賽道的資料與賽道產生（中心線、路寬、高低差、傾斜、維修道、發車格）
  car/ tyre/ energy/  車隊、車輛物理、輪胎、ERS
  ai/                 賽車線、速度曲線、電腦車與碰撞
  race/               比賽流程、計時、判罰、暖胎圈、事件
  render/             渲染、賽道場景、看台與觀眾、夜間照明、車庫、維修人員、車的模型、鏡頭
  ui/                 HUD、選單、設定、車庫畫面、空拍預覽、引導、教學、轉場、排行榜視窗
  input/              鍵盤、觸控、觸控配置編輯器
  audio/              引擎聲（五個車隊各自的聲音）、音效、觀眾聲
  save/               設定與排行榜（grid26.*，格式與 2.x 相同）
  util/               數學、亂數、字串工具
java/web/src/main/webapp/index.html  只載入 lib/three.min.js 與 js/grid2026.js
Grid2026.html         單一檔案版（由 tools/build_single.py 產生，不要手改）
tools/build_single.py 從 java/web/build/site 產生 Grid2026.html
manifest.webmanifest  主畫面安裝資訊（建置時複製進網站）
icons/                主畫面圖示（建置時複製進網站）
CREDITS.md            素材與授權（車庫、觀眾全部程式產生，沒有外部素材）
classic/              經典版（純 JavaScript 的 2.22.x，網址 /classic/）：index.html、Grid2026.html、css、js、icons 與它自己的 CHANGELOG 和單一檔案建置腳本 tools/build_single.py
docs/                 GitHub 操作指南
.github/workflows/pages.yml  推上 main 後建置 Java 版放在網站根目錄、產生單一檔案版，連同 classic/ 經典版一起部署 GitHub Pages
.github/workflows/next.yml   推上 java 分支後建出正式網站＋java 分支的版本放進 /next/ 一起部署（合併前預覽）
```

### 修改時要注意

- 瀏覽器功能只能在 `bridge` 套件裡用 `@JSBody` 等綁定，其他套件只寫 Java。
- 不要用正規表示式、`String.format`、反射、`java.util.Random`、`long`（TeaVM 會變大或變慢，見 java/README.md）。
- 改版時同步更新 `java/game/src/main/java/com/grid2026/ui/Page.java` 的 `VERSION` 與 `CHANGELOG.md`。
- `grid26.*` 存檔兩版共用：不要改鍵名或既有欄位的格式；新增設定欄位時，經典版會照原樣保留它，但不會使用它。
- 樣式與比賽畫面的 HTML 由 `java/game/tools/gen_ui.py` 從 `classic/` 產生成 `ui/StyleSheet.java`、`ui/Markup.java`。

## 版本規則

主版.功能.修正 — 大改版 +1.0.0，加功能 +0.1.0，修問題 +0.0.1。
