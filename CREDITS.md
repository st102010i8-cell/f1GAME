# 素材與授權

## 車庫（選車隊畫面）

車庫的所有物件與貼圖都是程式即時產生的（Three.js 幾何與 canvas 繪圖，見 `js/garage.js`、`js/garage-set.js`、`js/crew.js`）；4.0.0-alpha.69 起維修人員改用下面列出的 CC0 人體模型。
包含地板塗層與標線、桁架、工具櫃、螢幕畫面、工程師桌、備用前翼與底板、機櫃、輪胎與保溫毯、車隊看板與塗裝看板、維修人員。
除了維修人員，**沒有使用任何外部 3D 模型、圖片或材質檔**，所以沒有 `assets/garage/` 資料夾，也不需要額外的授權聲明。

車隊名稱、車號與塗裝都是原創設計，不使用真實車隊商標。

## 賽道路面與周邊造景（3.5.0）

Java 版 3.5.0 的路面與造景貼圖全部在執行時用程式產生（`java/game/src/main/java/com/grid2026/render/Surface.java`、`Landscape.java`）：
柏油的碎石顆粒與法線、大片色差、碎石區的卵石與法線、煞車痕與出彎胎痕、街道賽的補丁／人孔蓋／接縫、藍紅彩繪緩衝區、草地磨損、
遠處樹木的剪影貼片、地平線的山／森林／城市天際線／沙丘／海岸剪影與夜間窗戶。景物（三種樹、摩天輪、雲霄飛車、遊艇、沙丘、
工作人員崗亭、電視攝影塔）都是 Three.js 基本幾何組成的原創造型。
4.0.0-alpha.8 以前沒有使用任何外部圖片、材質或 3D 模型檔；4.0.0-alpha.9 起使用下面列出的 CC0 素材，縮小後隨遊戲一起發布，執行時不從外部下載。沒有真實品牌或商標。

## 外部素材（4.0.0-alpha.9）

由 `tools/build_assets.py` 縮小、去色並重新組合成 `java/web/src/main/webapp/lib/assets.js`（約 0.4 MB），沒有收錄原始檔。

| 素材 | 用途 | 授權 | 來源 |
|---|---|---|---|
| Asphalt Track（Poly Haven） | 柏油路面的顏色與法線 | CC0 1.0 | https://polyhaven.com/a/asphalt_track |
| Leafy Grass（Poly Haven） | 草地的近看細節 | CC0 1.0 | https://polyhaven.com/a/leafy_grass |
| Sand 03（Poly Haven） | 沙地與緩衝區的近看細節 | CC0 1.0 | https://polyhaven.com/a/sand_03 |
| Concrete Wall 009（Poly Haven） | 街道賽的水泥護牆 | CC0 1.0 | https://polyhaven.com/a/concrete_wall_009 |
| Stylized Nature MegaKit 免費版（Quaternius） | 樹木、灌木與遠處樹木的貼片 | CC0 1.0 | https://quaternius.com/packs/stylizednaturemegakit.html |

## 人物模型（4.0.0-alpha.69）

由 `tools/build_people.py` 把人體、衣服與貼圖縮小、改成遊戲的骨架與車隊配色，輸出成 `java/web/src/main/webapp/lib/people.js`（約 1.4 MB），沒有收錄原始檔。

| 素材 | 用途 | 授權 | 來源 |
|---|---|---|---|
| MakeHuman 的人體、體型與臉部變化、皮膚、頭髮、眼睛、連身服、西裝、鞋子（Data Collection AB、Joel Palmius、Jonas Hauquier） | 駕駛艙視角的雙手、車庫人員、頒獎台的車手與頒獎人員、台下觀眾 | CC0 1.0 | http://www.makehumancommunity.org/ ，取自 npm 套件 ara3d-data 1.4.0（沒有使用其中的動作擷取資料） |

## 車隊無線電的語音（4.0.0-alpha.100）

由 `tools/build_radio.py` 用語音模型合成、加上無線電音色，輸出成 `java/web/src/main/webapp/lib/radio.js`（約 1.4 MB）。沒有收錄模型，也不是真人的錄音。

| 素材 | 用途 | 授權 | 來源 |
|---|---|---|---|
| Kokoro-82M v1.1-zh（hexgrad），sherpa-onnx 轉換的版本 | 合成車隊無線電的中文語音 | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models |

## 第三方程式庫與資料

| 項目 | 用途 | 授權 | 來源 |
|---|---|---|---|
| three.js r128 | 3D 繪圖 | MIT | https://github.com/mrdoob/three.js （從 cdnjs 載入） |
| enginesound（DasEtwas） | 4.0.0-alpha.50 起的引擎聲模型（演算法移植成 Java，見 `audio/EngineModel.java`；沒有收錄音檔） | MIT（全文見下） | https://github.com/DasEtwas/enginesound |
| Saira Condensed | 標題與數字字型 | SIL Open Font License 1.1 | Google Fonts |
| IBM Plex Mono | 等寬字型 | SIL Open Font License 1.1 | Google Fonts |
| bacinger/f1-circuits | 賽道座標（換算成公尺） | MIT | https://github.com/bacinger/f1-circuits |
| TUMFTM/racetrack-database（慕尼黑工業大學） | 4.0.0-alpha.6 的分段路寬（依逐點路寬整理成分段數值，沒有收錄原始資料檔） | LGPL-3.0 | https://github.com/TUMFTM/racetrack-database |
| Terrain Tiles（Mapzen terrarium 格式，AWS Open Data） | 2.19.0 新增的 COTA、贊德沃特、巴庫、濱海灣、吉達的高低差（沿賽道取樣後平滑） | 資料來源各自的開放授權（SRTM、USGS 3DEP、EU-DEM 等），見來源頁的 attribution | https://registry.opendata.aws/terrain-tiles/ |

### enginesound 授權全文

```
MIT License

Copyright (c) 2020 DasEtwas

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
