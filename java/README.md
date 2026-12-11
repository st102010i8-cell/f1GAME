# Grid 2026 — Java 改寫版

把《Grid 2026》的遊戲邏輯改寫成 Java，用 TeaVM 編譯成 JavaScript 在瀏覽器執行。

目前版本：**3.0.0**（4 個階段全部完成）。

架構：**遊戲邏輯用 Java，畫面、介面、音效、存檔維持 JavaScript**。原本的 JS 遊戲邏輯與 `?core` 切換已經刪除，只剩 Java 核心。

| 在 Java（`physics` 模組 → `js/core-java.js`） | 在 JavaScript |
| --- | --- |
| 比賽流程狀態機（`race/Race`）：選單 → 發車格 → 暖胎圈 → 回到發車格 → 五盞紅燈 → 正賽 → 衝線 → 結算；暫停是疊在任何階段上的旗標；重新開始＝新的一場，退出＝回到選單 | 3D 畫面（Three.js）、HUD、選單、設定畫面、過場 |
| 計時與排名（`race/Timing`）：圈速、三個分段、名次、與前車差距、Overtake 偵測點 1 秒判定、最快圈、結算的推估完賽時間 | 鍵盤與觸控輸入：每一步寫進玩家車的欄位，交給 Java |
| 判罰（`race/Rules`）：賽道界線、維修道超速、搶跑；進站換胎流程與自動進站 | 音效、無線電、提示、震動：Java 送出事件（`race/Events`），JS 決定文字與聲音 |
| 暖胎圈規則（`race/Formation`）：不可超車、停格判定、30 秒自動停入、電腦帶跑與接手 | 存檔（localStorage，鍵名與格式都與 2.x 相同） |
| 計時賽：計時圈是否有效、個人最快、賽道紀錄的判定 | 計時賽排行榜與賽道紀錄的儲存與顯示（`grid26.lb.*`、`grid26.tt.*`） |
| 車輛物理（`car/CarCore`）、電腦車與碰撞（`ai/World`）、賽車線與速度曲線（`ai/RacingLine`）、亂數（`util/Rng`） | 連接層 `js/corebridge.js` |

第 1 階段做的 libGDX 預覽版（`core`、`desktop`、`teavm` 模組：紅牛賽道、一台車、追車鏡頭）保留在下面，第 2 階段起沒有再改。

| 項目 | 版本 |
| --- | --- |
| Java | 17（原始碼與位元碼都設為 17；用 JDK 17 或更新版本建置都可以） |
| TeaVM（遊戲核心 physweb） | 0.13.0（JavaScript 函式庫輸出） |
| libGDX（第 1 階段預覽版） | 1.14.0 |
| gdx-teavm（第 1 階段預覽版網頁後端） | 1.4.0（內含 TeaVM 0.13.0） |
| Gradle | 8.14.3（附 `gradlew`，不必另外安裝） |

---

## 遊戲核心

### 網址參數

| 參數 | 說明 |
| --- | --- |
| `?seed=N` | 指定亂數種子：同一個種子、同一組設定跑出位元相同的比賽（沒有指定時每場隨機，主控台印出 `[race] seed …`，可拿來重現） |
| `?aiphys=1` | 實驗：電腦車改走車輛物理（油門、煞車、轉向交給物理）；預設關閉 |

### 檔案

```
java/physics/                         ← 遊戲核心（純 Java，不依賴任何函式庫）
├── gen_carstate.py                   ← 產生 CarState.java（共用陣列的 173 個欄位）
└── src/main/java/com/grid2026/phys/
    ├── race/Race.java                比賽流程狀態機、發車格、計時賽起點、每一步的順序、指令（暫停、退出、接手、重置）
    ├── race/Timing.java              圈速、分段、名次與差距、OT 偵測點、最快圈、結算
    ├── race/Rules.java               搶跑、賽道界線、維修道超速、自動進站
    ├── race/Formation.java           暖胎圈：開始、玩家規則（不可超車、停格、提示）、結束後交給紅燈
    ├── race/Events.java              事件佇列（Java → JS：無線電、提示、音效、存檔）
    ├── car/CarState.java             一台車的狀態（欄位順序 = JS 與 Java 共用陣列的順序）
    ├── car/CarCore.java              車輛操作與物理一步
    ├── car/Phy.java                  物理常數、檔位、引擎曲線、輪胎表
    ├── track/TrackData.java          賽道查詢：位置、法線、高度、傾斜、護牆、路寬（資料由 JS 傳入）
    ├── ai/RacingLine.java            賽車線（out-in-out 放鬆法）、速度曲線（煞車點）、賽車線顏色的煞車程度
    ├── ai/World.java                 電腦車決策與移動、車與車碰撞、暖胎圈跟車與停格
    ├── util/Rng.java                 mulberry32 亂數（每台車與整場比賽各一條亂數流）
    └── util/JsMath.java              與 JS 位元相同的數學（clamp、hypot、f32 …；TeaVM 的注意事項見下）
java/physweb/                         ← 把 physics 編譯成 ../js/core-java.js
└── src/main/java/com/grid2026/phys/web/
    ├── CoreExports.java              匯出給 JS 的函式（window.GridJ）：共用陣列、比賽指令 r、賽車線 w、狀態列 rh、事件 evq
    └── CoreJsBuilder.java            TeaVM 建置程式
../js/core-java.js                    ← 建置結果（已提交，直接開網頁不必建置）
../js/corebridge.js                   ← JS 連接層：共用陣列讀寫、每一步、事件轉成無線電／提示／音效／存檔、指令
```

Java 程式註解裡的「原 js/xxx.js」是指移植來源（2.x／alpha 版的 JS 檔，多數已刪除），方便對照歷史版本。

### 建置

```bash
cd java
./gradlew physweb:buildCoreJs
```

輸出 `js/core-java.js`（約 74 KB）。改了 `physics` 或 `physweb` 的程式就要重新建置並一起提交；GitHub Actions 部署時也會重新建置一次。
單一檔案版：`python3 tools/build_single.py`（會把 `js/core-java.js` 一起包進 `Grid2026.html`）。

### JS 與 Java 怎麼交換資料

| 名稱 | 方向 | 內容 |
| --- | --- | --- |
| `GridJ.buf` | 雙向 | 全部車的狀態（Java 的 `double[]` = JS 的 `Float64Array`，同一塊記憶體）。比賽中這就是車子本身：JS 每一步只寫玩家的輸入與設定，讀回其他欄位畫畫面 |
| `GridJ.rh` | 雙向 | 0–33：比賽狀態（階段、暫停、比賽時間、紅燈、暖胎圈、最快圈、玩家這一步的前一個位置……），40–54：設定（正賽／計時賽、圈數、暖胎圈模式、教學、自動進站、賽道紀錄、維修道位置……） |
| `GridJ.evq` | Java → JS | 事件：`[數量, (代碼, 車, a, b)…]`；代碼見 `race/Events.java` 與 `js/corebridge.js` 的 `EV` |
| `GridJ.io` | 雙向 | 一次性的輸入輸出（發車格、排名、結算、賽車線、速度曲線） |
| `GridJ.r(op, a, b)` | 指令 | 0 發車格、1 開始、2 一步、3 暫停、4 退出、5 接手、6 排名、7 結算、8 教學擺放、9 卡住重置 |
| `GridJ.w(op, a, b, c)` | 指令 | 6 賽車線與速度曲線傳入、7 算賽車線、8 算速度曲線、9 賽車線顏色 |

### 每一步怎麼跑

固定時間步長 1/120 秒（`js/main.js` 的 runPhysics 呼叫 `simStep`）：
1. JS 記下每台車的上一個位置（畫面在兩步之間內插），把玩家的油門、煞車、轉向、按鈕與設定寫進共用陣列；
2. `GridJ.r(2, h)`：Java `Race.step`——紅燈與比賽時間、暖胎圈、碰撞預測、玩家車（操作、自動進站、電腦帶跑、物理、計時）、電腦車、碰撞處理、判罰、衝線後 3.5 秒進結算；
3. JS 讀回全部車與 `rh`，依事件播放無線電、提示、音效，寫入存檔（計時賽排行榜、賽道紀錄）。

### 對照測試

整場比賽：同一個 `?seed=`，用 3.0.0-alpha.3 的 `?core=java` 與 3.0.0 各跑一次，比較每一步每台車的位置與速度（結果見 CHANGELOG 3.0.0）。

### TeaVM 0.13 的注意事項（不照做的話結果最後一位會與 JS 不同，比賽會慢慢跑出不同結果）

1. `Math.hypot` 被編成 `sqrt(a*a+b*b)`；`(double)(float)x` 被編成什麼都不做（不是 `Math.fround`）。
   一律用 `JsMath.hypot`、`JsMath.f32`，網頁版啟動時會換成 JS 的 `Math.hypot`、`Math.fround`。
2. 運算式的括號會被拿掉：`a*(b*c)`、`a*(b/c)`、`a+(b+c)`、`x *= b*c`、`x += b+c` 會被印成由左往右算。
   浮點數乘法、加法不能結合但可以交換，所以把括號那一項放左邊：`(b*c)*a`、`(b+c)+x`，結果與 JS 位元相同。
3. `x > 0` 會被編成 `!(x <= 0)`：x 是 NaN（沒有紀錄、還沒算）時結果相反。可能是 NaN 的值先用 `Double.isNaN` 排除（例：`Timing` 的賽道紀錄 `ttRec`）。
4. `Math.min`／`Math.max` 遇到 NaN 或 -0 的結果與 JS 不同；目前沒有用在可能是 NaN 的值上，新增時要注意。

## 第 1 階段內容（libGDX 預覽版）

1. 專案骨架：`core`／`desktop`／`teavm` 三個模組，桌面版與網頁版都能啟動；左下角顯示 `v3.0.0-alpha.1`。
2. 紅牛賽道：中心線 79 點、高低差 215 點、路寬 15 公尺、護牆距離與緩衝區都從原版 `js/data/tracks.js` 搬過來；
   中心線重新取樣、曲率、高低差平滑與坡度限制、賽車線、護牆位置、地形高度都照原版 `js/core.js` 的演算法移植，
   與原版逐點比對誤差小於 0.0001 公尺（見下方「驗證」）。路面、橡膠痕、白線、紅白路緣石、護牆、緩衝區、草地、天空與霧的顏色和貼圖參數沿用原版。
3. 一台車可以開：油門、煞車（停下後按住煞車倒車）、轉向；物理移植自原版 `js/physics.js` 的 `updatePlayer`（簡化版，見「與原版不同」）。
   固定時間步長 1/120 秒，畫面用前後兩步之間插值，任何更新率手感一致；車子不會穿過護牆。
4. 第三人稱追車鏡頭：數值沿用原版（車後 7 公尺、高 2.25 公尺、看向車前 6 公尺、視角 62°），方向與高度用與畫面更新率無關的指數平滑，不會抖動。
5. 操作：鍵盤（方向鍵或 WASD，R 回到賽道）與觸控（左右轉向鍵、煞車、油門，右上角重置；可多指同時按）。iPhone／iPad Safari 已處理捲動、縮放、長按選單等手勢。
6. 網頁版載入畫面：先顯示下載 app.js 的進度（0–55%），再顯示遊戲內建立賽道的進度（55–100%）；畫面隨視窗大小與手機旋轉自動調整，手機直拿時速度表移到上方、按鈕自動縮小，並提示改成橫向。

---

## 資料夾結構（第 1 階段 libGDX 預覽版；遊戲核心的檔案見上面）

```
java/
├── README.md                 ← 本說明
├── settings.gradle           ← 列出三個模組
├── build.gradle              ← 共用設定（Java 17、UTF-8、Maven Central）
├── gradle.properties         ← libGDX / gdx-teavm 版本
├── gradlew, gradlew.bat      ← Gradle Wrapper（自動下載 Gradle 8.14.3）
├── gradle/wrapper/           ← Wrapper 的 jar 與設定
├── .gitignore                ← 忽略 build/、.gradle/ 等建置產物
├── assets/                   ← 共用素材（目前沒有外部素材，貼圖都由程式產生）
│   └── README.md
├── core/                     ← 所有遊戲邏輯，平台無關
│   ├── build.gradle
│   └── src/main/java/com/grid2026/
│       ├── Grid2026Game.java       ← 遊戲主類別：分步載入、主迴圈、繪圖順序
│       ├── track/                  ← 賽道資料與網格產生
│       │   ├── RedBullRingData.java    原版紅牛賽道座標與高低差
│       │   ├── TrackDef.java           一條賽道的原始定義
│       │   ├── TrackTheme.java         地面配色主題
│       │   ├── Track.java              中心線、曲率、高低差、賽車線、護牆、地形（移植 loadTrackCore）
│       │   ├── TrackPos.java           「在賽道上的位置」查詢結果
│       │   ├── TrackTextures.java      程式產生柏油、路緣石、草地、緩衝區貼圖
│       │   └── TrackMeshBuilder.java   產生路面、路緣石、白線、護牆、地形、天空網格
│       ├── car/                    ← 車輛與物理
│       │   ├── Phy.java                原版 PHY 物理常數、檔位、引擎功率曲線
│       │   ├── Car.java                車輛狀態（含插值用的上一步狀態）
│       │   ├── CarControls.java        一步物理的操作輸入
│       │   ├── CarPhysics.java         簡化版車輛物理、護牆碰撞、四輪貼地
│       │   ├── CarModelFactory.java    方塊與圓柱組成的車子 3D 模型
│       │   └── CarView.java            把插值後的車輛狀態套到模型上（含輪子轉向與轉動）
│       ├── race/                   ← 比賽流程
│       │   ├── RaceWorld.java          固定時間步長迴圈、重置
│       │   ├── TrackScene.java         賽道場景（模型實例、光照、霧）
│       │   └── ChaseCamera.java        第三人稱追車鏡頭
│       ├── ui/                     ← 介面與輸入
│       │   ├── Hud.java                速度、檔位、轉速、版本號
│       │   ├── LoadingView.java        遊戲內的載入畫面（桌面版用）
│       │   ├── KeyboardInput.java      鍵盤
│       │   ├── TouchControls.java      觸控按鈕（排版、多指判定、繪圖）
│       │   └── InputState.java         合併鍵盤與觸控
│       ├── util/                   ← 共用工具
│       │   ├── Version.java            版本號（3.0.0-alpha.1）
│       │   ├── GameShader.java         自訂 Shader：原版的半球光＋太陽＋補光、霧、天空漸層
│       │   ├── ShadeAttribute.java     材質的著色模式（受光／不受光／天空）
│       │   ├── MeshData.java           組網格用的頂點緩衝與法線計算
│       │   ├── TexturePainter.java     在記憶體裡畫貼圖（雜訊、矩形、橢圓）再上傳 GPU
│       │   ├── MathUtil.java           數學小工具（夾值、角度差、平滑、sRGB）
│       │   ├── FloatList.java, IntList.java  不裝箱的動態陣列
│       │   └── PlatformBridge.java     核心呼叫平台功能的介面（載入進度、是否觸控裝置）
│       ├── ai/package-info.java    ← 第 3 階段以後：電腦車手（目前只有說明）
│       ├── audio/package-info.java ← 後續階段：引擎聲與音效（目前只有說明）
│       └── save/package-info.java  ← 後續階段：存檔與設定（目前只有說明）
├── desktop/                  ← 桌面版（LWJGL3）
│   ├── build.gradle
│   └── src/main/java/com/grid2026/desktop/DesktopLauncher.java
└── teavm/                    ← 網頁版（TeaVM）
    ├── build.gradle
    ├── webapp/index.html           ← 網頁外殼：載入畫面、進度條、觸控手勢處理、版本號
    └── src/main/java/com/grid2026/teavm/
        ├── TeaVMLauncher.java      網頁版進入點
        ├── WebBridge.java          Java ↔ 網頁的橋（進度條、觸控偵測）
        ├── TeaVMBuilder.java       建置程式：Java → JavaScript，輸出 build/dist/webapp
        └── WebServer.java          本機測試用的小型網頁伺服器

../.github/workflows/pages.yml ← 推上 main 後自動建置並部署 GitHub Pages
```

---

## 操作說明 (a)：在電腦上執行

### 需要安裝

- **JDK 17 或更新版本**（建議 Temurin 17 或 21：<https://adoptium.net/>）。安裝後在終端機輸入 `java -version` 確認。
- 不需要另外安裝 Gradle（`gradlew` 會自動下載）、不需要 Node.js。
- 第一次建置會從 Maven Central 下載 libGDX、TeaVM 等套件（約 200 MB），需要網路。

以下指令都在 `java/` 資料夾裡執行（Windows 把 `./gradlew` 換成 `gradlew.bat`）。

### 桌面版

```bash
cd java
```

```bash
./gradlew desktop:run
```

會開一個 1280×720 的視窗（可調整大小）。macOS 已自動加上 `-XstartOnFirstThread`。

另外可以打包成單一 jar：

```bash
./gradlew desktop:dist
```

產生 `desktop/build/libs/grid2026-desktop.jar`，用 `java -jar` 執行。

### 網頁版

建置並在本機開啟：

```bash
./gradlew teavm:run
```

建置完成後開 <http://localhost:8080/>（按 Ctrl+C 結束伺服器）。

只建置不開伺服器：

```bash
./gradlew teavm:buildJavaScript
```

輸出在 `teavm/build/dist/webapp/`（`index.html`、`app.js`、`assets/`、`scripts/`），整個資料夾就是可以上傳到任何靜態網站的檔案。
注意：不能直接雙擊 `index.html` 開啟（瀏覽器不允許 `file://` 用 XHR 載入），一定要透過網頁伺服器，例如上面的 `teavm:run`，或在該資料夾執行 `python3 -m http.server 8080`。

手機實機測試：電腦和手機連同一個 Wi-Fi，執行 `./gradlew teavm:run`，手機開 `http://電腦的區網IP:8080/`。

---

## 操作說明 (b)：GitHub Pages 自動部署

工作流程檔：`.github/workflows/pages.yml`（在專案根目錄，不在 java/ 裡）。

1. 把 `claude/charming-gauss-gskqtt` 分支合併到 `main`。
2. GitHub 專案頁 → **Settings** → **Pages** → **Build and deployment** → **Source** 選 **GitHub Actions**（只要設定一次）。
   - 原本若是「Deploy from a branch」，改成 GitHub Actions 後，網站改由工作流程部署；工作流程會把原 JS 版的檔案原封不動放在網站根目錄，所以原本的網址都不變。
   - 若沒有切換，工作流程的「部署」步驟會失敗（建置仍會成功），網站維持舊的分支部署。
3. 之後每次推上 `main`（或在 **Actions** 分頁手動按 **Run workflow**），會自動：
   安裝 Java 17 → `./gradlew teavm:buildJavaScript` → 組合網站 → 部署。約 3–5 分鐘，進度在 **Actions** 分頁。
4. 網址：
   - 原 JavaScript 版（v2.22.1）：<https://st102010i8-cell.github.io/f1GAME/>、<https://st102010i8-cell.github.io/f1GAME/Grid2026.html>
   - Java 改寫版：<https://st102010i8-cell.github.io/f1GAME/java/>

手機若看到舊版，重新整理一次（Safari 可能快取 app.js）。

---

## 驗證紀錄（第 1 階段 libGDX 預覽版）

- **賽道資料**：用 Node.js 執行原版 `loadTrackCore`，與 Java 版逐點比對 1721 個取樣點：
  中心線座標最大差 0.00003 m、高度 0.000015 m、曲率 6e-9、左側護牆 0；
  右側護牆只在原版有維修區（第 0–127、1629–1720 點）與內側看台區（第 161–181、533–557 點）的地方不同（這兩項尚未移植，見下方）。
  賽道長度 4300.12 m、取樣間距 2.4986 m、地形格 7.177 m 與原版完全相同。
- **物理**：用同一支自動駕駛程式（沿賽車線、原版速度曲線 × 0.88）分別開原版與 Java 版：
  原版單圈 84.9 秒、在 s=2775／3081／3221／3777 m 撞牆 4 次；Java 版單圈 84.6 秒、在 s=2775／3082／3221／3781 m 撞牆 4 次，行為一致。
- **護牆**：全油門斜撞護牆與整圈測試中，車身中心最多超出護牆限制線 0.00007 m（浮點誤差），沒有穿牆。
- **網頁版**：Chromium（軟體繪圖）載入到可以開車約 1 秒（不含下載）；iPhone 橫向 844×390、直向 390×844、iPad 1180×820 模擬：
  左轉、右轉、煞車、油門四個按鈕都在畫出來的位置按得到、可多指同時按，旋轉後畫面與按鈕重新排版，主控台沒有錯誤。
- **桌面版**：Linux（Xvfb）開啟正常，畫面與網頁版一致。

---

## TeaVM 網頁版的限制（寫 core 程式時要注意）

TeaVM 只支援 Java 標準函式庫的一部分，而且網頁是單執行緒、非同步的環境：

1. **沒有多執行緒**：不能用 `Thread`、`ExecutorService`、`synchronized` 等待、`Thread.sleep`。
   所有工作都要在 `render()` 裡分段做（像載入畫面那樣每格做一步）。
2. **不能阻塞等待 I/O**：不能同步讀網路或等待使用者；檔案載入要用 libGDX 的 `AssetManager`／預載入，或回呼。
3. **沒有檔案系統**：`java.io.File`、`java.nio.file`、`FileOutputStream` 不能用；只能用 `Gdx.files.internal`（預載入的素材）。
   存檔請用 libGDX `Preferences`（網頁版存到瀏覽器 localStorage）。
4. **反射很有限**：`Class.forName`、`getDeclaredFields`、動態代理、依反射運作的 JSON 函式庫大多不能用（或要另外設定保留）。
   資料請用程式碼寫死（像 `RedBullRingData`）或手動解析。
5. **不支援**：`ProcessBuilder`／`Runtime.exec`、Socket、`java.awt`／`javax.swing`／`javax.sound`、JNI、`System.exit` 的行為不同。
6. **部分支援**：`String.format`、`java.text`、`java.time`、`Locale` 只有一部分能用，而且會讓 app.js 變大；HUD 數字請用 `Integer.toString` 或自己組字串。
   `java.util.regex` 可用但慢。`double` 運算正常，`long` 比較慢（JavaScript 沒有 64 位元整數）。
7. **繪圖**：網頁是 WebGL（GLSL ES），Shader 要寫成 GLSL ES 1.00 也能編譯的語法，片段著色器預設 `mediump` 精度；
   iPhone／iPad 的 WebGL 有記憶體與貼圖大小限制，網格要控制在 65535 個頂點以內（目前已分塊）。
8. **畫素操作很慢**：網頁版的 `Pixmap.drawPixel` 透過 Canvas 2D，畫一張 512×512 貼圖要十幾秒。
   程式產生的貼圖請用 `TexturePainter`（在 Java 陣列裡畫完一次上傳）。
9. **音效**：瀏覽器規定要等使用者第一次點擊或按鍵後才能出聲（第 5 階段處理）。
10. **WebGL 內容遺失**（手機切到背景太久）：目前程式產生的貼圖不會自動重建，日後若要處理需要重新產生。
11. **除錯**：網頁版例外訊息經過混淆，請先在桌面版重現與除錯；`Gdx.app.log` 會出現在瀏覽器主控台。

---

## 後續階段要注意的事（第 1 階段寫的，libGDX 預覽版）

- **賽道**：第 2 階段加更多賽道時，把原版 `js/data/tracks.js` 的其他賽道用同樣方式轉成 `XxxData.java`；
  原版的維修區（pit）、內側看台區（hubs）、橋、傾斜彎、窄街道、夜間模式都還沒移植，`Track` 已預留結構，移植時要用同一支比對程式驗證。
- **物理**：第 2／3 階段補上原版的輪胎（配方、溫度、磨耗、tyreGrip）、電池與部署模式、手排、DRS／OT、緩衝區與草地減速；
  目前是無限電量、固定抓地。改動物理後用固定時間步長的自動駕駛比對原版圈速。
- **AI**：原版 AI 依賴賽車線與速度曲線（`PROF`），`Track` 已算好賽車線，速度曲線在第 3 階段移植。
- **存檔**：沿用原版 localStorage 鍵名（`grid26.*`），讓 JS 版與 Java 版的設定可以互通。
- **效能**：目前賽道網格已合併成少數幾塊；加入看台、觀眾、樹木時要合併網格或用實例化，iPhone 才能維持 60 fps。
- **文字**：libGDX 內建字型只有英文；中文介面需要用 FreeType 產生字型或預先產生點陣字型（網頁版只能用預先產生的 `.fnt`），注意檔案大小。
- **版本號**：每階段改 `util/Version.java`（網頁左下角與桌面視窗標題都從這裡讀），格式 `3.0.0-alpha.N`。

---

## libGDX 預覽版與原版不同的地方（第 1 階段）

1. **賽道上還沒有的東西**：起跑門架、維修區建築與維修道、看台與觀眾、樹、廣告牌、發車格、彎道箭頭、輪胎牆、陰影。
   第 1 彎與第 3 彎外側原版有看台區，現在那裡是一般護牆；維修區那段右側護牆的位置也與原版不同（原版有維修道入口）。
2. **車子模型**：用方塊與圓柱組成的簡化車型（配色沿用原版排名第一的車隊 Halden Works 的綠色 #1f5a3d 與金色 #d1a64b），不是原版的完整車型；比例與輪距請確認。
3. **物理簡化**：沒有輪胎溫度與磨耗、電池電量（電能無限、固定 220 kW 部署）、手排、DRS／OT；抓地力固定。
   開起來的極速與過彎速度應與原版接近（自動駕駛圈速差 0.3 秒），但手感（尤其高速彎的推頭、出彎甩尾）請實際比較。
4. **起步位置**：從起跑線後 15 公尺、靠第一排的位置出發，沒有暖胎圈與紅燈起步。
5. **觸控按鈕**：沿用原版的「左右轉向在左下、煞車與油門在右下」配置，但尺寸與位置是新的，還不能自訂位置；
   手機直拿時按鈕會縮小、速度表移到上方。請在 iPhone 與 iPad 上試按，確認大小與位置好不好按。
6. **畫面解析度**：網頁版最高用 2 倍像素密度繪製（原版是 1.5 倍，iPhone 實際是 3 倍）；畫面比原版清楚，但較吃效能，請在手機上確認流暢度。
7. **HUD**：只有速度、檔位、轉速條（英文字型）；沒有圈速、名次、小地圖、輪胎與電池資訊。
8. **鏡頭**：只有追車鏡頭一種，沒有切換；貼著護牆行駛或倒車時鏡頭可能穿到牆後，請確認。
9. **光照與顏色**：沿用原版的光源與顏色數值，但原版有即時陰影，Java 版沒有陰影，整體亮度可能略有差異。
10. **沒有聲音**、沒有選單（直接進入賽道）。
