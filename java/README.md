# Grid 2026 — Java 改寫版（libGDX + TeaVM）

把原本的 JavaScript 版（Three.js r128，見專案根目錄）改寫成 Java。同一份遊戲程式碼可以：

- **網頁版**：TeaVM 把 Java 編譯成 JavaScript + WebGL，輸出純靜態網頁，放在 GitHub Pages；
- **桌面版**：LWJGL3，在電腦上直接開視窗，改程式後測試最快。

目前版本：**3.0.0-alpha.1**（第 1 階段，共 6 階段；全部完成才是 3.0.0）。
原 JavaScript 版維持 **v2.22.1**，網址不變。

| 項目 | 版本 |
| --- | --- |
| Java | 17（原始碼與位元碼都設為 17；用 JDK 17 或更新版本建置都可以） |
| libGDX | 1.14.0 |
| gdx-teavm（網頁後端） | 1.4.0（內含 TeaVM 0.13.0） |
| Gradle | 8.14.3（附 `gradlew`，不必另外安裝） |

---

## 第 1 階段內容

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

## 資料夾結構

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

## 驗證紀錄（第 1 階段）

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

## 後續階段要注意的事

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

## 與原版不同、需要實際試玩確認的地方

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
