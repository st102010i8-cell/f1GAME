# Grid 2026 — Java 版（整個遊戲用 Java 寫）

《Grid 2026》整個改寫成 Java 17，用 TeaVM 0.13 編譯成網頁執行。網頁版保留：網站首頁仍是 3.x（JavaScript 畫面＋Java 遊戲核心），`/classic/` 是經典版 2.x，這一版放在測試位置 `/next/`。

目前版本：**3.2.0-alpha.1**（第 1 階段；全部完成後才是 3.2.0）。畫面左下角顯示版本。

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
| `bridge` | 唯一能寫 JS 的地方：Three.js（`Three`、`Params`）、DOM（`Dom`）、Canvas 2D（`Canvas2D`）、Web Audio（`WebAudio`）、localStorage（`Storage`）、JSON（`Json`）、其他瀏覽器功能（`Js`）、讓計算結果與 JS 位元相同的掛鉤（`JsHooks`）、開發檢查入口（`DevExports`） |
| `track` | 18 條賽道的資料（`TrackDefs`、`TrackGeo`）與賽道產生（`TrackBuilder` → `TrackData`：中心線、寬度、高度、傾斜、維修道、發車格、地形高度） |
| `car` | 車隊（`Team`）、一台車的狀態（`CarState`，173 個欄位）、車輛物理（`CarCore`、`Phy`） |
| `tyre` | 輪胎配方：抓地、磨耗、溫度、顏色、HUD 文字（`Tyres`） |
| `energy` | ERS 模式與 Overtake 功率（`Ers`） |
| `ai` | 賽車線與速度曲線（`RacingLine`）、電腦車與碰撞（`World`） |
| `race` | 比賽流程狀態機（`Race`）、計時（`Timing`）、判罰（`Rules`）、暖胎圈（`Formation`）、事件（`Events`）、比賽設定（`Options`）、一場比賽的畫面端（`RaceSession`：建車、每一步的輸入、無線電與提示文字） |
| `render` | 渲染器與畫質（`Gfx`）、賽道場景（`TrackScene`）、車的模型（`CarModel`）、鏡頭（`CameraRig`：追尾、駕駛艙、車頂） |
| `ui` | 樣式與標記（`StyleSheet`、`Markup`、`Page`）、HUD（`Hud`：名次塔、轉速、輪胎、ERS、小地圖、無線電、提示、紅燈、暖胎圈提示）、選單／暫停／結算（`Screens`）、遊戲流程（`Game`） |
| `input` | 鍵盤（照設定的按鍵對應）與觸控（踏板、方向盤三種模式、按鈕）（`Controls`） |
| `audio` | 引擎聲、換檔與回火聲、觀眾聲（`Engine`） |
| `save` | 設定（`Settings`，`grid26.settings`）與計時賽排行榜（`Leaderboard`，`grid26.lb.*`、`grid26.tt.*`） |
| `util` | 數學（`JsMath`）、亂數（`Rng`）、時間格式（`Fmt`）、陣列工具 |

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
│       ├── bridge/   Canvas2D、DevExports、Dom、Js、JsHooks、Json、Params、Storage、Three、WebAudio
│       ├── track/    TrackBuilder、TrackData、TrackDef、TrackDefs、TrackGeo
│       ├── car/      CarCore、CarState、Phy、Team
│       ├── tyre/     Tyres
│       ├── energy/   Ers
│       ├── ai/       RacingLine、World
│       ├── race/     Events、Formation、Options、Race、RaceSession、Rules、Timing
│       ├── render/   CameraRig、CarModel、Gfx、TrackScene
│       ├── ui/       Game、Hud、Markup、Page、Screens、StyleSheet
│       ├── input/    Controls
│       ├── audio/    Engine
│       ├── save/     Leaderboard、Settings
│       └── util/     CellMap、DoubleList、FloatList、Fmt、IntList、JsMath、Rng
├── web/                          ← 建置：把 game 編譯成網頁
│   ├── build.gradle              ← buildSite、buildGameJs、buildDevJs
│   └── src/main/
│       ├── java/com/grid2026/web/WebBuilder.java   ← 呼叫 TeaVM（release：最佳化＋縮短名稱；debug：可讀）
│       └── webapp/
│           ├── index.html        ← 只載入 Three.js 與編譯結果
│           └── lib/three.min.js  ← Three.js r128
└── physweb/                      ← 給網站首頁 3.x 用：把 game 的物理、電腦車、比賽流程匯出成 ../js/core-java.js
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

網站首頁 3.x 的遊戲核心（與這一版共用 `game` 的物理、電腦車、比賽流程）：`./gradlew physweb:buildCoreJs` → `../js/core-java.js`。

### 網址參數與主控台

| 項目 | 說明 |
| --- | --- |
| `?seed=N` | 指定亂數種子：同一個種子、同一組設定跑出相同的比賽 |
| `G26J()` | 主控台輸入，回傳目前狀態（版本、畫面、比賽階段、玩家車速度與位置、圈數、紅燈、種子），測試用 |

## 部署

- 推上 `java` 分支 → `.github/workflows/next.yml`：取出 main，用和 main 的 `pages.yml` 相同的步驟建出正式網站，再把這一版放進 `/next/` 一起部署。main 的檔案與網站內容不變。
- 推上 `main` → 原本的 `pages.yml`（不變）。它會部署整個網站，所以 `/next/` 會暫時不見，直到下一次推上 `java`。
- 第一次使用前：GitHub 專案 → Settings → Environments → `github-pages` → Deployment branches and tags 加入 `java`（預設只允許 main 部署，沒加的話 `next.yml` 的部署步驟會被擋下來）。

## 存檔（localStorage，鍵名與格式照原版）

| 鍵 | 內容 | 這一版 |
| --- | --- | --- |
| `grid26.settings` | 輔助、車輛設定、按鍵、觸控版面、畫質、音量……（JSON） | 讀寫；不認得的欄位照原樣保留 |
| `grid26.name` | 車手名稱 | 讀 |
| `grid26.team`、`grid26.track`、`grid26.diff`、`grid26.mode`、`grid26.laps`、`grid26.form`、`grid26.ttStart`、`grid26.cam` | 上次的選擇 | 讀寫 |
| `grid26.mute` | 靜音 | 讀寫 |
| `grid26.lb.<賽道>` | 計時賽排行榜（每條賽道最快 10 筆，`core: 'java'`） | 寫 |
| `grid26.tt.<賽道>` | 賽道紀錄 | 讀 |
| `grid26.bench.*`、`grid26.tutNoAsk`、其他 | 基準成績、教學詢問…… | 之後的階段加入對應畫面時讀寫，這一版不動它們 |

## 階段

| 版本 | 內容 |
| --- | --- |
| **3.2.0-alpha.1**（這一版） | 套件架構、bridge 綁定、賽道產生（18 條與原版位元相同）、賽道場景、車的模型、三種鏡頭、遊戲迴圈、比賽流程（暖胎圈、紅燈、正賽、計時賽、結算）、HUD、鍵盤與觸控、引擎聲、設定與排行榜存檔、預覽版選單、部署到 /next/ |
| 3.2.0-alpha.2 | 比賽細節：輪胎煙與火花、發車格標線、賽車線顯示、進站、教學提示、排行榜畫面 |
| 3.2.0-alpha.3 | 原版的車庫、選賽道畫面（3D 空拍預覽）、設定畫面、新手教學、觸控版面編輯器 |
| 3.2.0-alpha.4 | 看台與觀眾、夜間賽道、場景裝飾、過場動畫 |
| 3.2.0-alpha.5 | 與原版逐項對照、效能、單一檔案版 |
| 3.2.0 | 全部完成，取代網站首頁 |

## TeaVM 0.13 的注意事項（不照做的話結果最後一位會與 JS 不同）

1. `Math.hypot` 被編成 `sqrt(a*a+b*b)`；`(double)(float)x` 被編成什麼都不做（不是 `Math.fround`）。一律用 `JsMath.hypot`、`JsMath.f32`、`JsMath.parse`，啟動時 `JsHooks.install()` 換成 JS 的 `Math.hypot`、`Math.fround`、`Number()`。
2. 運算式的括號會被拿掉：`a*(b*c)`、`a+(b+c)`、`x += b+c` 會被印成由左往右算。把括號那一項放左邊：`(b*c)*a`、`(b+c)+x`。
3. `x > 0` 會被編成 `!(x <= 0)`：x 是 NaN 時結果相反。可能是 NaN 的值先用 `Double.isNaN` 排除。
4. `Math.min`／`Math.max` 遇到 NaN 或 -0 的結果與 JS 不同。
5. release 建置不縮短名稱（`setObfuscated(false)`）：縮短名稱時 `@JSBody` 的參數會被改名成 b、c、d…，script 裡宣告的區域變數不會跟著改，同名時會蓋掉參數（`canvas(w, h)` 的高度因此變成 0）。之後要縮短名稱的話，script 裡的區域變數都要改成不會撞名的名字。
6. javac 會把很長的字串常數接起來，超過 65535 位元組就編不過：產生的樣式表每段放在自己的方法裡（`css0()`…）。
7. Java 的 `double[]`／`float[]` 傳給 JS 是同一塊記憶體（`Float64Array`／`Float32Array`），可直接當 Three.js 的頂點資料。
