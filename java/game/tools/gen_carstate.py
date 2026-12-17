#!/usr/bin/env python3
"""產生 CarState.java（JS 與 Java 共用的每台車資料欄位）。

用法：在 java/game 資料夾執行  python3 tools/gen_carstate.py
新增或調整欄位時改這裡的 FIELDS，再同步修改 js/corebridge.js 的 packCar／unpackCar 與 CarCore.java。
欄位型別：d = double、i = int、b = boolean（共用陣列中以 0/1 表示）；JS 的 null／undefined 以 NaN 表示。
"""
from pathlib import Path

FIELDS = [
    ('x','d','世界座標 x'),
    ('z','d','世界座標 z'),
    ('y','d','車身高度'),
    ('h','d','車頭方向（弧度，0 = +z）'),
    ('v','d','速度（m/s，倒車為負）'),
    ('yaw','d','偏航角速度（rad/s）'),
    ('steer','d','轉向 -1..1（左正）'),
    ('gear','i','檔位 1..8'),
    ('shiftCut','d','換檔斷油剩餘時間'),
    ('rpm','d','轉速'),
    ('lrpm','d','起步控制：踩住離合器時的轉速'),
    ('launchPend','b','起步控制：等待放離合器'),
    ('lTr','d','起步後的抓地倍率（0 = 未設，視為 1）'),
    ('lDist','d','完美起步剩餘距離'),
    ('lT','d','起步失誤剩餘時間'),
    ('lPw','d','起步後的動力倍率（0 = 未設，視為 1）'),
    ('lSpin','d','後輪空轉冒煙剩餘時間'),
    ('idx','i','所在取樣點'),
    ('s','d','沿賽道距離'),
    ('d','d','離中心線距離（左正）'),
    ('slope','d','前後輪高度差 / 軸距'),
    ('offT','d','出界時間'),
    ('xmode','b','X 模式（低阻力）'),
    ('aero','d','空力 0 = Z 模式 … 1 = X 模式'),
    ('otActive','b','OT 作用中'),
    ('otAvail','b','有 OT 資格'),
    ('soc','d','電池電量（J）'),
    ('ersP','d','電能功率（正 = 部署、負 = 回收）'),
    ('otBonus','d','OT 額外回充額度'),
    ('bT','d','煞車溫度（NaN = 未設）'),
    ('wallT','d','最後撞牆時間（NaN = 沒撞過）'),
    ('pside','d','在維修區牆的哪一側（NaN = 未設，0 = 賽道、1 = 維修道）'),
    ('inPit','b','在維修道內'),
    ('pitT','d','停在自己維修位的時間'),
    ('pitDone','b','這次進站已換胎'),
    ('slide','d','超出抓地力的比例'),
    ('pitch','d','俯仰（NaN = 未設）'),
    ('roll','d','側傾（NaN = 未設）'),
    ('lift','d','越過凹處的抬升（NaN = 未設）'),
    ('wear','d','平均磨耗'),
    ('tyComp','i','輪胎配方 0 = 軟、1 = 中、2 = 硬、-1 = 沒有輪胎模型（電腦車）'),
    ('tyW0','d','左前磨耗'),
    ('tyW1','d','右前磨耗'),
    ('tyW2','d','左後磨耗'),
    ('tyW3','d','右後磨耗'),
    ('tyT0','d','左前胎溫'),
    ('tyT1','d','右前胎溫'),
    ('tyT2','d','左後胎溫'),
    ('tyT3','d','右後胎溫'),
    ('tyWarned','b','已提醒換胎'),
    ('teamGrip','d','車隊抓地倍率'),
    ('teamPower','d','車隊動力倍率'),
    ('tqI','i','最後一次定位：線段'),
    ('tqT','d','最後一次定位：段內位置'),
    ('tqTx','d','最後一次定位：切線 x'),
    ('tqTz','d','最後一次定位：切線 z'),
    ('thrK','d','輸入：鍵盤油門 0/1'),
    ('thrRamp','d','輸入：漸進後的鍵盤油門（會更新）'),
    ('thrT','d','輸入：觸控油門'),
    ('brkK','d','輸入：鍵盤煞車'),
    ('brkT','d','輸入：觸控煞車'),
    ('steerD','d','輸入：按鍵或觸控箭頭（左 − 右）'),
    ('steerT','d','輸入：類比轉向'),
    ('steerTOn','b','輸入：使用類比轉向'),
    ('cThr','d','操作結果：油門'),
    ('cBrk','d','操作結果：煞車'),
    ('apUserThr','d','操作結果：玩家原始油門'),
    ('apUserSteer','d','操作結果：玩家原始轉向'),
    ('uThr','d','物理輸入：油門'),
    ('uBrk','d','物理輸入：煞車'),
    ('uCin','b','物理輸入：離合器'),
    ('uXPress','b','物理輸入：按了 X 模式'),
    ('uShift','i','物理輸入：換檔要求 -1/0/1'),
    ('uRnd','d','物理輸入：限速器亂數（NaN = 自己抽）'),
    ('uOtOn','b','物理輸入：OT 開關（會更新）'),
    ('uAp','b','物理輸入：自動進站中'),
    ('uFa','b','物理輸入：暖胎圈電腦帶跑'),
    ('steerA','d','設定：轉向比'),
    ('weight','d','設定：轉向重量'),
    ('dead','d','設定：類比轉向死區 %'),
    ('ramp','b','設定：鍵盤油門漸進'),
    ('guard','b','設定：防誤踩'),
    ('aeroAuto','b','設定：自動空力'),
    ('gearAuto','b','設定：自動換檔'),
    ('clutchOn','b','設定：起步控制（手動離合器）'),
    ('df','d','設定：下壓力調校'),
    ('ratio','d','設定：齒比倍率'),
    ('bias','d','設定：煞車比例'),
    ('charge','d','設定：回充倍率'),
    ('modeKW','d','設定：電能模式部署上限 kW'),
    ('pitTyre','i','設定：進站換的配方（-1 = 原配方）'),
    ('boxS','d','設定：自己維修位的 s'),
    ('live','b','環境：比賽中'),
    ('racing','b','環境：燈號已熄'),
    ('raceT','d','環境：比賽時間'),
    ('simT','d','環境：模擬時間'),
    ('formOn','b','環境：暖胎圈'),
    ('tut','b','環境：教學'),
    ('dt','d','環境：時間步長'),
    ('ev','i','輸出：事件旗標（PEV）'),
    # ---- 第 3 階段：電腦車、車與車碰撞、暖胎圈（js/ai.js、js/formation.js 的欄位） ----
    ('me','b','玩家的車'),
    ('ti','i','車隊編號（速度曲線）'),
    ('gp','i','發車順位 0..'),
    ('skill','d','電腦車：速度倍率（車隊與難度）'),
    ('react','d','電腦車：燈號熄滅後的反應時間'),
    ('launchK','d','電腦車：起步加速倍率'),
    ('col','d','發車格所在的 d（電腦車開到第一彎前沿這條線）'),
    ('colDone','b','已離開發車縱列'),
    ('lane','d','相對賽車線的橫向偏移（超車、被推開）'),
    ('laneT','d','偏移保持時間'),
    ('dT','d','想要的 d（NaN = 未設）'),
    ('phT','d','被撞開後保持位置的時間'),
    ('phD','d','被撞開後的位置'),
    ('phS','d','被撞開的方向'),
    ('dv','d','電腦車：碰撞造成的橫向速度'),
    ('dvel','d','電腦車：橫向速度'),
    ('pushT','d','這一步已被推開的距離'),
    ('laps','d','圈數（暖胎圈前為 -1）'),
    ('finished','b','已完賽'),
    ('finishT','d','完賽時間'),
    ('fParked','b','暖胎圈：已停進發車格'),
    ('gOn','b','暖胎圈：電腦正把車移進格內'),
    ('gK','i','移動路徑：目前點'),
    ('gN','i','移動路徑：點數（最多 3）'),
    ('gSp','d','移動路徑：速度'),
    ('gP0','d','移動路徑點 1：進度'),
    ('gD0','d','移動路徑點 1：d'),
    ('gP1','d','移動路徑點 2：進度'),
    ('gD1','d','移動路徑點 2：d'),
    ('gP2','d','移動路徑點 3：進度'),
    ('gD2','d','移動路徑點 3：d'),
    ('fTarget','d','暖胎圈：自己發車格的進度（出發點 + 一圈）'),
    ('fGo','d','暖胎圈：出發時間'),
    ('wvPh','d','暖胎圈：蛇行相位'),
    ('wvA','d','暖胎圈：蛇行幅度'),
    ('fStuck','d','暖胎圈：卡住時間'),
    ('fa','i','暖胎圈電腦帶跑：0 = 否、1 = 跑一圈、2 = 停進格內'),
    ('faThr','d','暖胎圈電腦帶跑：油門'),
    ('rs','d','這台車的亂數狀態（mulberry32，0..2^32-1）'),
    # ---- 第 4 階段：比賽流程、計時、判罰（js/state.js、js/physics.js、js/formation.js 的比賽邏輯移到 Java） ----
    ('ap','i','自動進站：0 = 否、1 = 進站中、2 = 出站中'),
    ('apBlock','b','自動進站：已取消，離開維修區前不再接手'),
    ('apIn','d','自動進站：接手時的橫向位置'),
    ('apR0','d','自動進站：接手時離維修道入口的距離'),
    ('apT0','d','自動進站：接手時的比賽時間'),
    ('apArm','b','自動進站：玩家已放開輸入（之後的輸入才算取消）'),
    ('apHold','d','自動進站：取消輸入已持續的時間'),
    ('pitWas','b','上一步在維修道內（判斷進入維修道的瞬間）'),
    ('penalty','d','罰時合計（秒）'),
    ('penJump','b','搶跑罰時'),
    ('penPit','i','維修道超速罰時次數'),
    ('tlN','i','賽道界線違規次數'),
    ('tlPen','i','賽道界線罰時次數'),
    ('tlOff','b','目前四輪都在白線外'),
    ('tlOnT','d','回到線內的時間'),
    ('lapValid','b','這一圈有效（計時賽：沒有超出賽道界線）'),
    ('lapStart','d','這一圈的開始時間'),
    ('best','d','個人最快圈（Infinity = 沒有）'),
    ('lastLap','d','上一圈（NaN = 沒有）'),
    ('nLaps','i','完成的計時圈數'),
    ('secT0','d','第 1 段時間'),
    ('secT1','d','第 2 段時間'),
    ('secT2','d','第 3 段時間'),
    ('pbS0','d','第 1 段個人最佳'),
    ('pbS1','d','第 2 段個人最佳'),
    ('pbS2','d','第 3 段個人最佳'),
    ('secStart','d','這一段的開始時間'),
    ('secCol0','i','第 1 段顏色：0 = 未完成、1 = 紫（全場最快）、2 = 綠（個人最佳）、3 = 黃'),
    ('secCol1','i','第 2 段顏色'),
    ('secCol2','i','第 3 段顏色'),
    ('fS','d','暖胎圈：出發時的 s（結束後回到這裡）'),
    ('fLaps0','d','暖胎圈：出發時的圈數'),
    ('estT','d','結算：完賽時間或推估時間'),
    ('lapsDown','d','結算：落後圈數'),
]

def main():
    L = ['package com.grid2026.car;\n']
    L.append('/**\n * 一台車在物理核心裡的全部資料：狀態、這一步的輸入、設定、環境、事件。\n *\n'
             ' * <p>JavaScript 與 Java 之間用一個共用的 Float64Array 交換資料：每台車佔 {@link #SLOT} 個 double，\n'
             ' * 順序就是 {@link #NAMES}（JS 啟動時讀這個字串建立同樣的欄位索引，兩邊不會對不上）。\n'
             ' * 布林以 0/1、JS 的 null／undefined 以 NaN 表示。\n *\n'
             ' * <p>這個檔案由 java/game/tools/gen_carstate.py 產生，請改那裡的欄位清單再重新產生。\n */')
    L.append('public final class CarState {')
    L.append('    /** 欄位名稱（以逗號分隔，順序即共用陣列中的位置）。 */')
    L.append('    public static final String NAMES = "' + ','.join(f[0] for f in FIELDS) + '";')
    L.append('    /** 每台車佔用的 double 數。 */')
    L.append('    public static final int SLOT = %d;\n' % len(FIELDS))
    for n, t, c in FIELDS:
        jt = {'d': 'double', 'i': 'int', 'b': 'boolean'}[t]
        L.append('    /** %s */\n    public %s %s;' % (c, jt, n))
    L.append('\n    /** 從共用陣列 b 的位置 o 讀入。 */')
    L.append('    public void load(double[] b, int o) {')
    for k, (n, t, c) in enumerate(FIELDS):
        if t == 'd':
            L.append('        %s = b[o + %d];' % (n, k))
        elif t == 'i':
            L.append('        %s = (int) b[o + %d];' % (n, k))
        else:
            L.append('        %s = b[o + %d] != 0;' % (n, k))
    L.append('    }\n')
    L.append('    /** 寫回共用陣列 b 的位置 o。 */')
    L.append('    public void store(double[] b, int o) {')
    for k, (n, t, c) in enumerate(FIELDS):
        if t == 'b':
            L.append('        b[o + %d] = %s ? 1 : 0;' % (k, n))
        else:
            L.append('        b[o + %d] = %s;' % (k, n))
    L.append('    }')
    L.append('}\n')
    out = Path(__file__).resolve().parent.parent / 'src/main/java/com/grid2026/car/CarState.java'
    out.write_text('\n'.join(L), encoding='utf-8')
    print('CarState.java: %d fields' % len(FIELDS))

if __name__ == '__main__':
    main()
