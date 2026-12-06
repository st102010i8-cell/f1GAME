# 素材與授權

## 車庫（選車隊畫面）

車庫的所有物件與貼圖都是程式即時產生的（Three.js 幾何與 canvas 繪圖，見 `js/garage.js`、`js/garage-set.js`、`js/crew.js`），
包含地板塗層與標線、桁架、工具櫃、螢幕畫面、工程師桌、備用前翼與底板、機櫃、輪胎與保溫毯、車隊看板與塗裝看板、維修人員。
**沒有使用任何外部 3D 模型、圖片或材質檔**，所以沒有 `assets/garage/` 資料夾，也不需要額外的授權聲明。

車隊名稱、車號與塗裝都是原創設計，不使用真實車隊商標。

## 第三方程式庫與資料

| 項目 | 用途 | 授權 | 來源 |
|---|---|---|---|
| three.js r128 | 3D 繪圖 | MIT | https://github.com/mrdoob/three.js （從 cdnjs 載入） |
| Saira Condensed | 標題與數字字型 | SIL Open Font License 1.1 | Google Fonts |
| IBM Plex Mono | 等寬字型 | SIL Open Font License 1.1 | Google Fonts |
| bacinger/f1-circuits | 賽道座標（換算成公尺） | MIT | https://github.com/bacinger/f1-circuits |
| Terrain Tiles（Mapzen terrarium 格式，AWS Open Data） | 2.19.0 新增的 COTA、贊德沃特、巴庫、濱海灣、吉達的高低差（沿賽道取樣後平滑） | 資料來源各自的開放授權（SRTM、USGS 3DEP、EU-DEM 等），見來源頁的 attribution | https://registry.opendata.aws/terrain-tiles/ |
