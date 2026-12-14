# Grid 2026 方程式賽車

瀏覽器裡的 3D 方程式賽車遊戲（Three.js r128），純前端、不需要建置工具。

- 18 條賽道（含原創練習賽道，依難度排列）、5 支原創車隊、正賽與計時賽
- 賽道功能：高低差、傾斜彎（贊德沃特、馬德里、吉達 T13；傾斜越大過彎越快）、窄街道（巴庫城堡段最窄約 10 公尺、濱海灣 Anderson 橋，護牆緊貼路緣）、夜間賽（濱海灣；比賽設定的「時段」可讓任何賽道改成白天或夜晚：夜空、照明燈柱、路面光池、建築窗戶亮燈）
- 正賽暖胎圈（比賽設定「暖胎圈」：自己跑／電腦帶跑／跳過）：全部車依發車順序跟車繞一圈、不可超車，輪胎與煞車升溫，回到起跑直道停進自己的發車格（每格有白色格框與格號，自己的格子亮黃色、上方浮著「你的位置 · P8」箭頭，畫面上方倒數剩下的公尺數，小地圖標出格子，賽車線變成指向格子的引導線；停妥轉綠並自動對正，停錯格、停太前太後會提示，超過 30 秒由電腦停進格內），全部就位才開始五盞紅燈；電腦帶跑時點一下畫面或按「接手」就換自己開
- 輪胎配方與磨耗、電能模式與 OT、維修區進站（可開啟自動進站）
- 動態賽車線：立體 V 形箭頭或平面光帶（設定與暫停選單可切換）
- 選賽道畫面：背景是所選賽道的 3D 空拍（空拍機在賽道上方 80–150 公尺跟著一台車隊配色的車沿賽車線飛行，經過重點彎道時降低高度；低畫質改成依高低差起伏的發光線形），選單透明，分成「賽道資訊／比賽設定」兩個分頁，電腦與 iPad 一個畫面看得到全部
- 選車隊畫面的車庫展示：參考真實 F1 車庫配置（亮面地板與標線、桁架與 LED 燈條、工具櫃與工作台、計時與遙測螢幕、工程師桌、備用前翼與底板、輪胎保溫毯）、開場動畫、換車隊動畫、車隊顏色的牆面與看板、穿車隊配色的維修人員（設定可關閉）；選單透明，車庫完整顯示
- 畫面之間的過場：依畫面時間推進的緩動與彈簧、交叉淡化（不會黑畫面）、開始比賽前的載入遮罩；設定可開啟 FPS 與每格耗時圖
- 選賽道畫面的新手引導（第一次進入自動開始，右上角「？引導」可重看）：聚光燈逐步說明賽道、模式、圈數與對手、輪胎與胎溫、暖胎圈、操作方式與 2026 規則，可一鍵套用新手推薦設定
- 會記住上次的車隊、賽道、模式、圈數、對手強度、輪胎與暖胎圈：再次開啟只要「下一步 → 上場」
- 鍵盤與觸控操作、新手教學、畫質分級、全螢幕（iPhone 可加入主畫面）

目前版本：**v3.1.0**（更新紀錄見 [CHANGELOG.md](CHANGELOG.md)）

### 新版與經典版

網站同時公開兩個版本，存檔共用：

| 版本 | 網址 | 遊戲核心 | 原始檔 |
| --- | --- | --- | --- |
| 新版 3.x | `https://st102010i8-cell.github.io/f1GAME/` | Java（TeaVM 編譯成 JavaScript） | 專案根目錄 |
| 經典版 2.x | `https://st102010i8-cell.github.io/f1GAME/classic/` | 純 JavaScript（2.22.x） | `classic/` 資料夾 |
| Java 版 3.2.0-alpha（測試中，`java` 分支） | `https://st102010i8-cell.github.io/f1GAME/next/` | 整個遊戲用 Java 寫（TeaVM） | `java/` 資料夾（`java` 分支） |

- 兩版在同一個網域，localStorage 的 `grid26.*` 鍵名與格式相同：設定、自訂觸控按鍵配置、車手名字、上次的選擇、排行榜與賽道紀錄都共用
- 設定存檔時，兩版都會把自己不認得的欄位照原樣寫回，不會刪掉另一版存的欄位
- 排行榜只有一個：每筆成績有 `core` 欄位（`java`＝新版、`js`＝經典版；之前的成績沒有這個欄位，視為 `js`），榜上車手名字旁顯示「Java」或「JS」
- 主選單右上角：新版有「經典版」按鈕，經典版有「新版」按鈕
- 經典版只改了共用存檔需要的部分（見 `classic/CHANGELOG.md` 的 2.22.2），其餘和 main 上最後的 2.x（v2.22.1）相同；單一檔案版用 `python3 classic/tools/build_single.py` 重新產生 `classic/Grid2026.html`

#### 兩版的 localStorage 鍵（完全相同）

| 鍵 | 內容與格式 | 新版 3.x | 經典版 2.x |
| --- | --- | --- | --- |
| `grid26.settings` | JSON：`keys`（動作 → 兩個按鍵碼）、`assist`（輔助、音量 `vol`、操作方式 `steerMode`、畫質、賽車線…）、`setup`（車輛調校、輪胎）、`touchLayout`（平板）／`touchLayoutM`（手機）自訂觸控按鍵位置 `{cx,cy,s,w,h}` | 讀寫 | 讀寫 |
| `grid26.name` | 車手名稱字串（最多 16 字，空白顯示「玩家1」） | 讀寫 | 讀寫 |
| `grid26.team` | 車隊編號 `0`–`4` | 讀寫 | 讀寫 |
| `grid26.track` | 上次的賽道 id（例如 `jp-1962`） | 讀寫 | 讀寫 |
| `grid26.mode` | `race`／`tt` | 讀寫 | 讀寫 |
| `grid26.laps` | `3`／`5`／`8` | 讀寫 | 讀寫 |
| `grid26.diff` | 對手強度（`0.88`–`1.02`） | 讀寫 | 讀寫 |
| `grid26.form` | 暖胎圈 `self`／`auto`／`skip` | 讀寫 | 讀寫 |
| `grid26.ttStart` | 計時賽起步 `pit`／`fly` | 讀寫 | 讀寫 |
| `grid26.tod` | 時段 `auto`／`day`／`night` | 讀寫 | 讀寫 |
| `grid26.cam` | 視角 `0`–`2` | 讀寫 | 讀寫 |
| `grid26.mute` | 引擎聲關閉 `1`／`0` | 讀寫 | 讀寫 |
| `grid26.tutNoAsk` | 不再詢問新手教學 `1` | 讀寫 | 讀寫 |
| `grid26.guide` | 選賽道引導看完 `done` | 讀寫 | 讀寫 |
| `grid26.lb.<賽道id>` | 排行榜 JSON 陣列（最快 10 筆）：`{t,s:[S1,S2,S3],team,num,name,ty,d,core}`；`core` 從 3.1.0／2.22.2 起才有，沒有時視為 `js` | 讀寫（寫 `core:'java'`） | 讀寫（寫 `core:'js'`） |
| `grid26.tt.<賽道id>` | 賽道紀錄秒數（小數 3 位） | 讀寫 | 讀寫 |
| `grid26.tt.<賽道id>.name` | 賽道紀錄的車手名稱 | 讀寫 | 讀寫 |
| `grid26.bench.<賽道id>` | 排行榜灰色基準成績的快取 `{v:1,g,rows}`（依賽道形狀簽名 `g` 自動重算；兩版算出的數值相同） | 讀寫 | 讀寫 |


### 遊戲核心是 Java

3.0.0 起遊戲邏輯全部用 Java 寫（`java/physics`，TeaVM 編譯成 `js/core-java.js`）；畫面、介面、音效、存檔維持 JavaScript，存檔格式與 2.x 相同（設定、自訂按鈕位置、排行榜、賽道紀錄照常讀取）。

| Java（`js/core-java.js`） | JavaScript |
| --- | --- |
| 比賽流程狀態機：選單 → 發車格 → 暖胎圈 → 回到發車格 → 五盞紅燈 → 正賽 → 衝線 → 結算，暫停／重新開始／退出 | 3D 畫面（Three.js）、HUD、選單、設定畫面 |
| 車輛物理（操作、引擎與電能、輪胎、空力、護牆）、進站換胎、自動進站 | 鍵盤與觸控輸入（每一步交給 Java） |
| 電腦車（循線、速度、煞車、跟車、超車與防守、OT）、車與車碰撞 | 音效、無線電、提示、震動（依 Java 送出的事件） |
| 暖胎圈（跟車、不可超車、停格、電腦帶跑、接手） | 存檔：localStorage（`grid26.*`，格式不變） |
| 計時與排名：圈速、分段、名次、差距、OT 偵測點 1 秒判定、最快圈 | 計時賽排行榜與賽道紀錄的儲存與顯示（`grid26.lb.*`、`grid26.tt.*`） |
| 判罰：賽道界線、維修道超速、搶跑；計時賽的圈速與成績判定 | 連接層 `js/corebridge.js`（共用陣列、事件轉成畫面與聲音） |
| 賽車線、速度曲線、賽車線顏色的煞車程度、亂數（種子） | |

- `?seed=N`：指定亂數種子，同一個種子跑出完全相同的比賽，方便除錯；沒指定時主控台會印出這場的種子
- `?aiphys=1`：實驗，電腦車改走車輛物理

建置方式與架構見 [java/README.md](java/README.md)。整個遊戲改寫成 Java 的 3.2.0-alpha 在 `java` 分支，推上 `java` 時由 `.github/workflows/next.yml` 部署到 `/next/`。

## 怎麼玩

**線上**：開啟 GitHub Pages 後，網址是
`https://st102010i8-cell.github.io/f1GAME/`（設定方式見 [GitHub 指南](docs/GITHUB_GUIDE.md)）。

**本機**：下載專案後，直接用瀏覽器開 `index.html`，或在專案資料夾啟動一個靜態伺服器：

```bash
python3 -m http.server 8000
```

然後開 `http://localhost:8000/`。需要網路連線（Three.js 與字型從 CDN 載入）。

## 單一檔案版

`Grid2026.html` 是整個遊戲打包成的單一 HTML 檔（CSS 與程式全部內嵌，Three.js 與字型仍從 CDN 載入），可以直接用瀏覽器開啟或另外存放。修改專案檔案後執行下面的指令重新產生：

```bash
python3 tools/build_single.py
```

## 檔案結構

```
index.html            頁面結構（HUD、選單、設定面板）與載入順序
css/style.css         全部樣式
js/data/tracks.js     賽道座標與高低差資料（TRACK_PTS、TRACK_ELEV；來源見 CREDITS.md）
js/core.js            車隊資料、賽道清單與運算（傾斜彎、逐點路寬、護欄、維修區）、動力單元、版本號 VERSION
js/settings.js        設定的讀取與儲存
js/renderer.js        Three.js 渲染器、燈光
js/track-scene.js     賽道場景（路面、護欄、維修區、場景物件）
js/crowd.js           看台與觀眾（每條賽道的看台位置、階梯看台／草坡／街道陽台、主看台頂棚與大螢幕、InstancedMesh 觀眾與旗子動態、遠處人群貼圖、觀眾歡呼聲音量、畫質分級）
js/car-model.js       賽車模型
js/state.js           遊戲狀態的鏡像、建立車（發車格順序由 Java 決定）、無線電／提示
js/night.js           夜間賽：時段設定、夜空與燈光、照明燈柱與路面光池、建築窗戶燈
js/physics.js         玩家車的介面常數與按鈕：輪胎表（HUD 顏色）、電能模式、OT、直道模式／換檔按鈕、卡住重置
js/core-java.js       Java 遊戲核心（java/physics 用 TeaVM 編譯產生，不要手改）：比賽流程、物理、電腦車、計時、判罰
js/corebridge.js      連接層：載入 Java 核心、共用陣列讀寫、每一步的呼叫、事件 → 無線電／提示／音效／存檔、指令（暫停、退出、接手）
js/formation.js       正賽暖胎圈的畫面：提示列與上方倒數、接手按鈕、發車格格框與格號、自己格子的標示箭頭（邏輯在 Java）
js/hud.js             HUD
js/audio.js           引擎聲與音效
js/camera.js          攝影機
js/screens.js         選單畫面：車隊、賽道、設定
js/input.js           鍵盤與觸控輸入
js/graphics.js        畫質分級、起跑 UI、賽車線
js/tutorial.js        新手教學（實際駕駛）
js/guide.js           選賽道畫面的新手引導（聚光燈、說明卡、新手推薦設定；數字全部讀遊戲資料）
js/fullscreen.js      全螢幕與加入主畫面說明
js/mobileflow.js      手機版分步流程、選單車輛拖曳旋轉、引擎聲試聽按鈕
js/flow.js            過場：選單淡入滑入、交叉淡化、載入遮罩、緩動與彈簧（garage.js、crew.js 共用）
js/track-preview.js   選賽道畫面的 3D 空拍預覽（空拍鏡頭與車、分段建置與換賽道淡出淡入、低畫質線形場景、面板數字與線形動畫、分頁、亮背景霧面）
js/garage-set.js      車庫佈景（地板標線、桁架、工具櫃、螢幕、工程師區、後牆、輪胎、燈光泛光；依畫質分級）
js/garage.js          選車隊畫面的車庫展示（獨立場景、開場與換車隊動畫、離開時釋放）
js/crew.js            車庫裡的維修人員（共用幾何與 InstancedMesh、待機動作、開場走位）
js/main.js            主迴圈與啟動
manifest.webmanifest  主畫面安裝資訊
CREDITS.md            素材與授權（車庫全部程式產生，沒有外部素材）
icons/                主畫面圖示
classic/              經典版（純 JavaScript 的 2.22.x，網址 /classic/）：index.html、Grid2026.html、css、js、icons 與它自己的 CHANGELOG 和單一檔案建置腳本 tools/build_single.py
java/                 Java 改寫版：physics（遊戲核心）、physweb（編譯成 js/core-java.js）、第 1 階段的 libGDX 預覽版（結構見 java/README.md）
.github/workflows/pages.yml  推上 main 後自動建置 Java 遊戲核心與 libGDX 預覽版，連同 classic/ 經典版一起部署 GitHub Pages
.github/workflows/next.yml   推上 java 分支後建出正式網站（與 main 相同）＋Java 版放進 /next/ 一起部署
```

### 修改時要注意

- 這些 JS 是一般的 `<script>`（不是 ES module），共用同一個全域範圍，
  **載入順序就是 `index.html` 裡的順序**，不要隨意調換；`main.js` 必須在最後。
- 新增檔案時，記得在 `index.html` 加上對應的 `<script src="js/檔名.js"></script>`。
- 單一檔案版開頭有「程式目錄」，依功能分成 設定與存檔／輸入／車與暖胎圈（介面）／Java 遊戲核心與連接層／賽道建構／場景與畫質／HUD／選單與流程／教學與引導／音效，每個檔案前有分區標題；新增檔案時也要在 `tools/build_single.py` 的 `SECTIONS` 加上它屬於哪一區（漏了建置會停下來提醒）。
- 共用小工具在 `core.js`：`clamp`、`lerp`、`listen`（一次掛多個事件，回傳移除函式）。
- 最上層不要宣告名為 `top`、`location`、`document`、`window` 的變數（會跟瀏覽器內建衝突）。
- 遊戲規則與數值改在 Java（`java/physics`），改完執行 `cd java && ./gradlew physweb:buildCoreJs` 重新產生 `js/core-java.js` 並一起提交。
- 改版時同步更新 `js/core.js` 的 `VERSION` 與 `CHANGELOG.md`。
- `grid26.*` 存檔兩版共用：不要改鍵名或既有欄位的格式；新增設定欄位時，經典版會照原樣保留它，但不會使用它。
- `index.html` 的 CSS／JS 網址後面帶 `?v=版本號`（避免手機沿用舊檔），執行 `python3 tools/build_single.py` 會自動改成目前的 `VERSION`。

## 版本規則

主版.功能.修正 — 大改版 +1.0.0，加功能 +0.1.0，修問題 +0.0.1。
