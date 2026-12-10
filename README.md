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

目前版本：**v3.0.0-alpha.3**（更新紀錄見 [CHANGELOG.md](CHANGELOG.md)）

### Java 遊戲核心（開發中，網址加 `?core=java`）

遊戲邏輯正在改寫成 Java（TeaVM 編譯成 `js/core-java.js`），畫面、介面、音效、存檔維持 JavaScript，存檔格式不變。
目前 **v3.0.0-alpha.3**（第 3 階段／共 4 階段）：車輛物理、電腦車（循線、速度、煞車、超車與防守、OT）、車與車碰撞、暖胎圈帶跑與停格、賽車線與速度曲線都在 Java。

- `?core=js`（預設）：原本的 JavaScript；`?core=java`：Java 遊戲核心（例：`https://st102010i8-cell.github.io/f1GAME/?core=java`）
- `?seed=N`：指定亂數種子，同一個種子跑出完全相同的比賽（兩個核心也相同），方便除錯；沒指定時主控台會印出這場的種子
- `?aiphys=1`：實驗，電腦車改走車輛物理

建置方式、架構與對照測試見 [java/README.md](java/README.md)。第 1 階段的 libGDX 預覽版在 `https://st102010i8-cell.github.io/f1GAME/java/`。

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
js/state.js           遊戲狀態、無線電／提示、計時
js/night.js           夜間賽：時段設定、夜空與燈光、照明燈柱與路面光池、建築窗戶燈
js/carphys.js         車輛操作與物理一步（輪胎、電能、空力、護牆；?core=js 時使用，Java 版在 java/physics）
js/physics.js         玩家車：讀輸入、呼叫物理（JS 或 Java 核心）、賽道位置與車身高度
js/ai.js              電腦車、車與車碰撞（?core=java 時由 Java 的 ai/World.java 執行，行為相同）
js/core-java.js       Java 遊戲核心（java/physics 用 TeaVM 編譯產生，不要手改；?core=java 時使用）
js/corebridge.js      核心切換與 Java 橋接：共用陣列讀寫、每一步的呼叫順序、對照測試 coreCompare／coreBench
js/formation.js       正賽暖胎圈：跟車與排序、電腦帶跑（玩家車）、停進發車格、接手、結束後接五盞紅燈；發車格格框與格號、自己格子的標示箭頭、上方提示列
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
java/                 Java 改寫版：physics（遊戲核心）、physweb（編譯成 js/core-java.js）、第 1 階段的 libGDX 預覽版（結構見 java/README.md）
.github/workflows/pages.yml  推上 main 後自動建置 Java 遊戲核心與 libGDX 預覽版並部署 GitHub Pages
```

### 修改時要注意

- 這些 JS 是一般的 `<script>`（不是 ES module），共用同一個全域範圍，
  **載入順序就是 `index.html` 裡的順序**，不要隨意調換；`main.js` 必須在最後。
- 新增檔案時，記得在 `index.html` 加上對應的 `<script src="js/檔名.js"></script>`。
- 單一檔案版開頭有「程式目錄」，依功能分成 設定與存檔／輸入／物理／AI／Java 核心／賽道建構／場景與畫質／HUD／選單與流程／教學與引導／音效，每個檔案前有分區標題；新增檔案時也要在 `tools/build_single.py` 的 `SECTIONS` 加上它屬於哪一區（漏了建置會停下來提醒）。
- 共用小工具在 `core.js`：`clamp`、`lerp`、`wrapPi`（角度折回 ±π）、`listen`（一次掛多個事件，回傳移除函式）。
- 最上層不要宣告名為 `top`、`location`、`document`、`window` 的變數（會跟瀏覽器內建衝突）。
- 改版時同步更新 `js/core.js` 的 `VERSION` 與 `CHANGELOG.md`。
- `index.html` 的 CSS／JS 網址後面帶 `?v=版本號`（避免手機沿用舊檔），執行 `python3 tools/build_single.py` 會自動改成目前的 `VERSION`。

## 版本規則

主版.功能.修正 — 大改版 +1.0.0，加功能 +0.1.0，修問題 +0.0.1。
