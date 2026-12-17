# GitHub 指南

這份指南說明怎麼在 GitHub 上管理 Grid 2026：把遊戲放上線、修改檔案、發布新版本。
全部都可以只用 GitHub 網頁完成；後半段另外附上用 git 指令的做法。

專案網址：<https://github.com/st102010i8-cell/f1GAME>

---

## 1. 把 Java 版（`java` 分支）合併到 main

3.2.0 的 Java 版在分支 `java`，合併前可以在 `https://st102010i8-cell.github.io/f1GAME/next/` 試玩。

1. 打開 <https://github.com/st102010i8-cell/f1GAME/compare/main...java?expand=1>
   （或：**Pull requests** → **New pull request** → base 選 `main`、compare 選 `java`）。
2. 按 **Create pull request**。
3. 按 **Merge pull request** → **Confirm merge**。
4. 到 **Actions** 分頁等「Deploy GitHub Pages」跑完（約 3–5 分鐘），首頁就換成 Java 版，經典版在 /classic/，/next/ 會轉回首頁。

如果合併時出現衝突（main 在這段期間另外改過），在 PR 頁面按 **Resolve conflicts**，
或請 Claude 在 `java` 分支上先合併 main 再推上來。

## 2. 用 GitHub Pages 讓遊戲上線

3.2.0 起遊戲是 Java 寫的，要先編譯才能放上網站，所以網站一定要由 GitHub Actions 建置：

1. 專案頁面 → **Settings** → 左側 **Pages**。
2. **Build and deployment** 的 **Source** 選 **GitHub Actions**。
3. 推上 `main` 後，**Actions** 分頁會跑「Deploy GitHub Pages」（`.github/workflows/pages.yml`，約 3–5 分鐘）：
   - 用 Java 17 執行 `java/gradlew web:buildSite`，把遊戲編譯好放在網站根目錄
   - 執行 `tools/build_single.py` 產生單一檔案版 `Grid2026.html`
   - 把 `classic/` 原樣放到 /classic/
   - 檢查兩個版本的檔案都在，再部署
4. 完成後網址是：

   `https://st102010i8-cell.github.io/f1GAME/`（新版，Java）
   `https://st102010i8-cell.github.io/f1GAME/Grid2026.html`（單一檔案版）
   `https://st102010i8-cell.github.io/f1GAME/classic/`（經典版，純 JavaScript 的 2.x）

> Source 選「Deploy from a branch」的話，專案根目錄沒有 `index.html`，首頁會是 404。

推上 `java` 分支時，`.github/workflows/next.yml` 會把 `java` 分支的版本放在 `/next/` 預覽。
這個工作流程需要允許 `java` 分支部署：Settings → **Environments** → `github-pages` → **Deployment branches and tags** 加入 `java`。

之後每次 `main` 有新的提交，網站會自動更新（Actions 跑完後）。
看不到更新時，在瀏覽器強制重新整理（Windows：Ctrl+F5；Mac：Cmd+Shift+R；手機：清除該網站的快取）。

> 免費帳號的 GitHub Pages 需要專案是 **Public**。
> 專案若是 Private，到 Settings → General 最下方 **Change visibility** 改成 Public。

## 3. 在網頁上直接改檔案

適合小修改（調數值、改文字）。

1. 點進要改的檔案，例如 `java/game/src/main/java/com/grid2026/car/Team.java`。
2. 按右上角的鉛筆圖示 **Edit this file**。
3. 改好後按 **Commit changes…**。
4. 訊息寫清楚改了什麼，例如 `修正：蒙札維修區出口太短`。
5. 選 **Commit directly to the main branch** → **Commit changes**。
6. 到 **Actions** 分頁看建置有沒有成功（綠色勾勾）；Java 寫錯的話會是紅色叉叉，點進去可以看到哪一行出錯，網站會維持上一版。

想改哪裡、該開哪個檔案，對照下表（下面的路徑都在 `java/game/src/main/java/com/grid2026/` 底下）：

| 想改的東西 | 檔案 |
| --- | --- |
| 車隊名稱、車手、性能、顏色 | `car/Team.java` |
| 賽道清單、形狀與高低差 | `track/TrackDefs.java`、`track/TrackGeo.java`（由 `java/game/tools/gen_trackgeo.py` 產生） |
| 賽道場景（護欄、看板、維修區、建築） | `render/TrackScene.java`、`render/Scenery.java` |
| 看台與觀眾 | `render/Crowd.java` |
| 操控手感、輪胎、電能 | `car/CarCore.java`、`car/Phy.java`、`tyre/Tyres.java`、`energy/Ers.java` |
| 電腦車難度與行為 | `ai/World.java` |
| 比賽流程、計時、判罰 | `race/` |
| 畫面上的儀表與計時 | `ui/Hud.java` |
| 選單、設定頁 | `ui/Menus.java`、`ui/SettingsView.java`、`ui/Markup.java` |
| 鍵盤與觸控 | `input/Controls.java`、`input/TouchLayout.java` |
| 顏色、字體、版面 | `ui/StyleSheet.java`（由 `java/game/tools/gen_ui.py` 從 `classic/css` 產生） |
| 引擎聲與音效 | `audio/Engine.java` |
| 新手教學的步驟與文字 | `ui/Tutorial.java` |
| 版本號 | `ui/Page.java`（`VERSION`） |
| 經典版（純 JavaScript 2.x，網址 /classic/） | `classic/` 資料夾（只放與新版共用存檔有關的修正） |

## 4. 上傳新檔案或整批取代

1. 進到目標資料夾（例如 `java/game/src/main/java/com/grid2026/render/`）。
2. **Add file** → **Upload files**。
3. 把檔案拖進去；同名檔案會被取代。
4. 填寫訊息後按 **Commit changes**。

新增的 Java 檔放在對應功能的套件資料夾，開頭的 `package` 要跟資料夾一致，建置時會自動編進去。

## 5. 發布新版本

每次改版做這三件事：

1. 改 `java/game/src/main/java/com/grid2026/ui/Page.java` 裡的 `VERSION = "x.y.z";`
2. 在 `CHANGELOG.md` 最上方加一段新版本的說明。
3. （選用）建立 Release 留下版本紀錄：
   專案頁面右側 **Releases** → **Draft a new release** → **Choose a tag** 輸入 `v2.0.2` 這樣的版號
   → **Create new tag** → 填標題與說明 → **Publish release**。

版本規則：大改版 +1.0.0，加功能 +0.1.0，修問題 +0.0.1。

## 6. 改壞了怎麼救回來

- **看歷史**：檔案頁面右上角 **History**，可以看到每一次修改。
- **還原某次提交**：專案頁面 → **Commits** → 點進該次提交 → 右上 **…** → **Revert**
  （如果是透過 Pull request 合併的，在該 PR 頁面底部按 **Revert**）。
- **拿回舊版檔案**：History 裡點某次提交旁的 **<>**（Browse files），就能看到當時的完整專案並下載。

## 7. 用分支試新功能（建議的習慣）

大改動不要直接改 `main`，免得線上的遊戲壞掉。

1. 專案頁面左上的分支選單（顯示 `main`）→ 輸入新名稱，例如 `feature/rain` → **Create branch**。
2. 在這個分支上修改、提交。
3. 測試沒問題後，開 **Pull request** 合併回 `main`（步驟同第 1 節）。

## 8. 用電腦上的 git（進階）

第一次下載：

```bash
git clone https://github.com/st102010i8-cell/f1GAME.git
```

```bash
cd f1GAME
```

本機建置（需要 Java 17）：

```bash
cd java && ./gradlew web:buildSite
```

本機測試（開 `http://localhost:8000/`）：

```bash
cd java/web/build/site && python3 -m http.server 8000
```

重新產生單一檔案版（在專案根目錄）：

```bash
python3 tools/build_single.py
```

改完後提交並上傳：

```bash
git add -A
```

```bash
git commit -m "修正：說明這次改了什麼"
```

```bash
git push
```

開始工作前先拿最新版本：

```bash
git pull
```

用分支開發：

```bash
git checkout -b feature/rain
```

```bash
git push -u origin feature/rain
```

## 9. 常見問題

**打開網址是 404**
Pages 還沒部署完（到 **Actions** 分頁看「Deploy GitHub Pages」），或 Pages 的 Source 沒選 **GitHub Actions**，或專案是 Private。

**畫面一片空白**
按 F12 看 Console 的紅字。iPhone／iPad 需要 iOS 15 以上（更舊的請用 /classic/ 經典版）；其他情況通常是建置失敗後網站停在舊版，或 Three.js 沒載入。

**改了但線上沒變**
到 **Actions** 分頁確認「Deploy GitHub Pages」有綠色勾勾，再強制重新整理瀏覽器。

**玩家的設定與成績會不會因為更新不見？**
不會。設定與排行榜存在玩家瀏覽器的 localStorage，只要網址不變就會保留。
首頁的新版和 /classic/ 的經典版在同一個網域，兩邊讀寫同一組 `grid26.*` 存檔：設定、自訂觸控按鍵、排行榜互通，排行榜上用「Java 3.2.0」／「JS v2」標出成績是哪一版跑的。
