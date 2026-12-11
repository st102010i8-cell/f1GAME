package com.grid2026.phys.car;

/**
 * 一台車在物理核心裡的全部資料：狀態、這一步的輸入、設定、環境、事件。
 *
 * <p>JavaScript 與 Java 之間用一個共用的 Float64Array 交換資料：每台車佔 {@link #SLOT} 個 double，
 * 順序就是 {@link #NAMES}（JS 啟動時讀這個字串建立同樣的欄位索引，兩邊不會對不上）。
 * 布林以 0/1、JS 的 null／undefined 以 NaN 表示。
 *
 * <p>這個檔案由 java/physics/gen_carstate.py 產生，請改那裡的欄位清單再重新產生。
 */
public final class CarState {
    /** 欄位名稱（以逗號分隔，順序即共用陣列中的位置）。 */
    public static final String NAMES = "x,z,y,h,v,yaw,steer,gear,shiftCut,rpm,lrpm,launchPend,lTr,lDist,lT,lPw,lSpin,idx,s,d,slope,offT,xmode,aero,otActive,otAvail,soc,ersP,otBonus,bT,wallT,pside,inPit,pitT,pitDone,slide,pitch,roll,lift,wear,tyComp,tyW0,tyW1,tyW2,tyW3,tyT0,tyT1,tyT2,tyT3,tyWarned,teamGrip,teamPower,tqI,tqT,tqTx,tqTz,thrK,thrRamp,thrT,brkK,brkT,steerD,steerT,steerTOn,cThr,cBrk,apUserThr,apUserSteer,uThr,uBrk,uCin,uXPress,uShift,uRnd,uOtOn,uAp,uFa,steerA,weight,dead,ramp,guard,aeroAuto,gearAuto,clutchOn,df,ratio,bias,charge,modeKW,pitTyre,boxS,live,racing,raceT,simT,formOn,tut,dt,ev,me,ti,gp,skill,react,launchK,col,colDone,lane,laneT,dT,phT,phD,phS,dv,dvel,pushT,laps,finished,finishT,fParked,gOn,gK,gN,gSp,gP0,gD0,gP1,gD1,gP2,gD2,fTarget,fGo,wvPh,wvA,fStuck,fa,faThr,rs,ap,apBlock,apIn,apR0,apT0,apArm,apHold,pitWas,penalty,penJump,penPit,tlN,tlPen,tlOff,tlOnT,lapValid,lapStart,best,lastLap,nLaps,secT0,secT1,secT2,pbS0,pbS1,pbS2,secStart,secCol0,secCol1,secCol2,fS,fLaps0,estT,lapsDown";
    /** 每台車佔用的 double 數。 */
    public static final int SLOT = 173;

    /** 世界座標 x */
    public double x;
    /** 世界座標 z */
    public double z;
    /** 車身高度 */
    public double y;
    /** 車頭方向（弧度，0 = +z） */
    public double h;
    /** 速度（m/s，倒車為負） */
    public double v;
    /** 偏航角速度（rad/s） */
    public double yaw;
    /** 轉向 -1..1（左正） */
    public double steer;
    /** 檔位 1..8 */
    public int gear;
    /** 換檔斷油剩餘時間 */
    public double shiftCut;
    /** 轉速 */
    public double rpm;
    /** 起步控制：踩住離合器時的轉速 */
    public double lrpm;
    /** 起步控制：等待放離合器 */
    public boolean launchPend;
    /** 起步後的抓地倍率（0 = 未設，視為 1） */
    public double lTr;
    /** 完美起步剩餘距離 */
    public double lDist;
    /** 起步失誤剩餘時間 */
    public double lT;
    /** 起步後的動力倍率（0 = 未設，視為 1） */
    public double lPw;
    /** 後輪空轉冒煙剩餘時間 */
    public double lSpin;
    /** 所在取樣點 */
    public int idx;
    /** 沿賽道距離 */
    public double s;
    /** 離中心線距離（左正） */
    public double d;
    /** 前後輪高度差 / 軸距 */
    public double slope;
    /** 出界時間 */
    public double offT;
    /** X 模式（低阻力） */
    public boolean xmode;
    /** 空力 0 = Z 模式 … 1 = X 模式 */
    public double aero;
    /** OT 作用中 */
    public boolean otActive;
    /** 有 OT 資格 */
    public boolean otAvail;
    /** 電池電量（J） */
    public double soc;
    /** 電能功率（正 = 部署、負 = 回收） */
    public double ersP;
    /** OT 額外回充額度 */
    public double otBonus;
    /** 煞車溫度（NaN = 未設） */
    public double bT;
    /** 最後撞牆時間（NaN = 沒撞過） */
    public double wallT;
    /** 在維修區牆的哪一側（NaN = 未設，0 = 賽道、1 = 維修道） */
    public double pside;
    /** 在維修道內 */
    public boolean inPit;
    /** 停在自己維修位的時間 */
    public double pitT;
    /** 這次進站已換胎 */
    public boolean pitDone;
    /** 超出抓地力的比例 */
    public double slide;
    /** 俯仰（NaN = 未設） */
    public double pitch;
    /** 側傾（NaN = 未設） */
    public double roll;
    /** 越過凹處的抬升（NaN = 未設） */
    public double lift;
    /** 平均磨耗 */
    public double wear;
    /** 輪胎配方 0 = 軟、1 = 中、2 = 硬、-1 = 沒有輪胎模型（電腦車） */
    public int tyComp;
    /** 左前磨耗 */
    public double tyW0;
    /** 右前磨耗 */
    public double tyW1;
    /** 左後磨耗 */
    public double tyW2;
    /** 右後磨耗 */
    public double tyW3;
    /** 左前胎溫 */
    public double tyT0;
    /** 右前胎溫 */
    public double tyT1;
    /** 左後胎溫 */
    public double tyT2;
    /** 右後胎溫 */
    public double tyT3;
    /** 已提醒換胎 */
    public boolean tyWarned;
    /** 車隊抓地倍率 */
    public double teamGrip;
    /** 車隊動力倍率 */
    public double teamPower;
    /** 最後一次定位：線段 */
    public int tqI;
    /** 最後一次定位：段內位置 */
    public double tqT;
    /** 最後一次定位：切線 x */
    public double tqTx;
    /** 最後一次定位：切線 z */
    public double tqTz;
    /** 輸入：鍵盤油門 0/1 */
    public double thrK;
    /** 輸入：漸進後的鍵盤油門（會更新） */
    public double thrRamp;
    /** 輸入：觸控油門 */
    public double thrT;
    /** 輸入：鍵盤煞車 */
    public double brkK;
    /** 輸入：觸控煞車 */
    public double brkT;
    /** 輸入：按鍵或觸控箭頭（左 − 右） */
    public double steerD;
    /** 輸入：類比轉向 */
    public double steerT;
    /** 輸入：使用類比轉向 */
    public boolean steerTOn;
    /** 操作結果：油門 */
    public double cThr;
    /** 操作結果：煞車 */
    public double cBrk;
    /** 操作結果：玩家原始油門 */
    public double apUserThr;
    /** 操作結果：玩家原始轉向 */
    public double apUserSteer;
    /** 物理輸入：油門 */
    public double uThr;
    /** 物理輸入：煞車 */
    public double uBrk;
    /** 物理輸入：離合器 */
    public boolean uCin;
    /** 物理輸入：按了 X 模式 */
    public boolean uXPress;
    /** 物理輸入：換檔要求 -1/0/1 */
    public int uShift;
    /** 物理輸入：限速器亂數（NaN = 自己抽） */
    public double uRnd;
    /** 物理輸入：OT 開關（會更新） */
    public boolean uOtOn;
    /** 物理輸入：自動進站中 */
    public boolean uAp;
    /** 物理輸入：暖胎圈電腦帶跑 */
    public boolean uFa;
    /** 設定：轉向比 */
    public double steerA;
    /** 設定：轉向重量 */
    public double weight;
    /** 設定：類比轉向死區 % */
    public double dead;
    /** 設定：鍵盤油門漸進 */
    public boolean ramp;
    /** 設定：防誤踩 */
    public boolean guard;
    /** 設定：自動空力 */
    public boolean aeroAuto;
    /** 設定：自動換檔 */
    public boolean gearAuto;
    /** 設定：起步控制（手動離合器） */
    public boolean clutchOn;
    /** 設定：下壓力調校 */
    public double df;
    /** 設定：齒比倍率 */
    public double ratio;
    /** 設定：煞車比例 */
    public double bias;
    /** 設定：回充倍率 */
    public double charge;
    /** 設定：電能模式部署上限 kW */
    public double modeKW;
    /** 設定：進站換的配方（-1 = 原配方） */
    public int pitTyre;
    /** 設定：自己維修位的 s */
    public double boxS;
    /** 環境：比賽中 */
    public boolean live;
    /** 環境：燈號已熄 */
    public boolean racing;
    /** 環境：比賽時間 */
    public double raceT;
    /** 環境：模擬時間 */
    public double simT;
    /** 環境：暖胎圈 */
    public boolean formOn;
    /** 環境：教學 */
    public boolean tut;
    /** 環境：時間步長 */
    public double dt;
    /** 輸出：事件旗標（PEV） */
    public int ev;
    /** 玩家的車 */
    public boolean me;
    /** 車隊編號（速度曲線） */
    public int ti;
    /** 發車順位 0.. */
    public int gp;
    /** 電腦車：速度倍率（車隊與難度） */
    public double skill;
    /** 電腦車：燈號熄滅後的反應時間 */
    public double react;
    /** 電腦車：起步加速倍率 */
    public double launchK;
    /** 發車格所在的 d（電腦車開到第一彎前沿這條線） */
    public double col;
    /** 已離開發車縱列 */
    public boolean colDone;
    /** 相對賽車線的橫向偏移（超車、被推開） */
    public double lane;
    /** 偏移保持時間 */
    public double laneT;
    /** 想要的 d（NaN = 未設） */
    public double dT;
    /** 被撞開後保持位置的時間 */
    public double phT;
    /** 被撞開後的位置 */
    public double phD;
    /** 被撞開的方向 */
    public double phS;
    /** 電腦車：碰撞造成的橫向速度 */
    public double dv;
    /** 電腦車：橫向速度 */
    public double dvel;
    /** 這一步已被推開的距離 */
    public double pushT;
    /** 圈數（暖胎圈前為 -1） */
    public double laps;
    /** 已完賽 */
    public boolean finished;
    /** 完賽時間 */
    public double finishT;
    /** 暖胎圈：已停進發車格 */
    public boolean fParked;
    /** 暖胎圈：電腦正把車移進格內 */
    public boolean gOn;
    /** 移動路徑：目前點 */
    public int gK;
    /** 移動路徑：點數（最多 3） */
    public int gN;
    /** 移動路徑：速度 */
    public double gSp;
    /** 移動路徑點 1：進度 */
    public double gP0;
    /** 移動路徑點 1：d */
    public double gD0;
    /** 移動路徑點 2：進度 */
    public double gP1;
    /** 移動路徑點 2：d */
    public double gD1;
    /** 移動路徑點 3：進度 */
    public double gP2;
    /** 移動路徑點 3：d */
    public double gD2;
    /** 暖胎圈：自己發車格的進度（出發點 + 一圈） */
    public double fTarget;
    /** 暖胎圈：出發時間 */
    public double fGo;
    /** 暖胎圈：蛇行相位 */
    public double wvPh;
    /** 暖胎圈：蛇行幅度 */
    public double wvA;
    /** 暖胎圈：卡住時間 */
    public double fStuck;
    /** 暖胎圈電腦帶跑：0 = 否、1 = 跑一圈、2 = 停進格內 */
    public int fa;
    /** 暖胎圈電腦帶跑：油門 */
    public double faThr;
    /** 這台車的亂數狀態（mulberry32，0..2^32-1） */
    public double rs;
    /** 自動進站：0 = 否、1 = 進站中、2 = 出站中 */
    public int ap;
    /** 自動進站：已取消，離開維修區前不再接手 */
    public boolean apBlock;
    /** 自動進站：接手時的橫向位置 */
    public double apIn;
    /** 自動進站：接手時離維修道入口的距離 */
    public double apR0;
    /** 自動進站：接手時的比賽時間 */
    public double apT0;
    /** 自動進站：玩家已放開輸入（之後的輸入才算取消） */
    public boolean apArm;
    /** 自動進站：取消輸入已持續的時間 */
    public double apHold;
    /** 上一步在維修道內（判斷進入維修道的瞬間） */
    public boolean pitWas;
    /** 罰時合計（秒） */
    public double penalty;
    /** 搶跑罰時 */
    public boolean penJump;
    /** 維修道超速罰時次數 */
    public int penPit;
    /** 賽道界線違規次數 */
    public int tlN;
    /** 賽道界線罰時次數 */
    public int tlPen;
    /** 目前四輪都在白線外 */
    public boolean tlOff;
    /** 回到線內的時間 */
    public double tlOnT;
    /** 這一圈有效（計時賽：沒有超出賽道界線） */
    public boolean lapValid;
    /** 這一圈的開始時間 */
    public double lapStart;
    /** 個人最快圈（Infinity = 沒有） */
    public double best;
    /** 上一圈（NaN = 沒有） */
    public double lastLap;
    /** 完成的計時圈數 */
    public int nLaps;
    /** 第 1 段時間 */
    public double secT0;
    /** 第 2 段時間 */
    public double secT1;
    /** 第 3 段時間 */
    public double secT2;
    /** 第 1 段個人最佳 */
    public double pbS0;
    /** 第 2 段個人最佳 */
    public double pbS1;
    /** 第 3 段個人最佳 */
    public double pbS2;
    /** 這一段的開始時間 */
    public double secStart;
    /** 第 1 段顏色：0 = 未完成、1 = 紫（全場最快）、2 = 綠（個人最佳）、3 = 黃 */
    public int secCol0;
    /** 第 2 段顏色 */
    public int secCol1;
    /** 第 3 段顏色 */
    public int secCol2;
    /** 暖胎圈：出發時的 s（結束後回到這裡） */
    public double fS;
    /** 暖胎圈：出發時的圈數 */
    public double fLaps0;
    /** 結算：完賽時間或推估時間 */
    public double estT;
    /** 結算：落後圈數 */
    public double lapsDown;

    /** 從共用陣列 b 的位置 o 讀入。 */
    public void load(double[] b, int o) {
        x = b[o + 0];
        z = b[o + 1];
        y = b[o + 2];
        h = b[o + 3];
        v = b[o + 4];
        yaw = b[o + 5];
        steer = b[o + 6];
        gear = (int) b[o + 7];
        shiftCut = b[o + 8];
        rpm = b[o + 9];
        lrpm = b[o + 10];
        launchPend = b[o + 11] != 0;
        lTr = b[o + 12];
        lDist = b[o + 13];
        lT = b[o + 14];
        lPw = b[o + 15];
        lSpin = b[o + 16];
        idx = (int) b[o + 17];
        s = b[o + 18];
        d = b[o + 19];
        slope = b[o + 20];
        offT = b[o + 21];
        xmode = b[o + 22] != 0;
        aero = b[o + 23];
        otActive = b[o + 24] != 0;
        otAvail = b[o + 25] != 0;
        soc = b[o + 26];
        ersP = b[o + 27];
        otBonus = b[o + 28];
        bT = b[o + 29];
        wallT = b[o + 30];
        pside = b[o + 31];
        inPit = b[o + 32] != 0;
        pitT = b[o + 33];
        pitDone = b[o + 34] != 0;
        slide = b[o + 35];
        pitch = b[o + 36];
        roll = b[o + 37];
        lift = b[o + 38];
        wear = b[o + 39];
        tyComp = (int) b[o + 40];
        tyW0 = b[o + 41];
        tyW1 = b[o + 42];
        tyW2 = b[o + 43];
        tyW3 = b[o + 44];
        tyT0 = b[o + 45];
        tyT1 = b[o + 46];
        tyT2 = b[o + 47];
        tyT3 = b[o + 48];
        tyWarned = b[o + 49] != 0;
        teamGrip = b[o + 50];
        teamPower = b[o + 51];
        tqI = (int) b[o + 52];
        tqT = b[o + 53];
        tqTx = b[o + 54];
        tqTz = b[o + 55];
        thrK = b[o + 56];
        thrRamp = b[o + 57];
        thrT = b[o + 58];
        brkK = b[o + 59];
        brkT = b[o + 60];
        steerD = b[o + 61];
        steerT = b[o + 62];
        steerTOn = b[o + 63] != 0;
        cThr = b[o + 64];
        cBrk = b[o + 65];
        apUserThr = b[o + 66];
        apUserSteer = b[o + 67];
        uThr = b[o + 68];
        uBrk = b[o + 69];
        uCin = b[o + 70] != 0;
        uXPress = b[o + 71] != 0;
        uShift = (int) b[o + 72];
        uRnd = b[o + 73];
        uOtOn = b[o + 74] != 0;
        uAp = b[o + 75] != 0;
        uFa = b[o + 76] != 0;
        steerA = b[o + 77];
        weight = b[o + 78];
        dead = b[o + 79];
        ramp = b[o + 80] != 0;
        guard = b[o + 81] != 0;
        aeroAuto = b[o + 82] != 0;
        gearAuto = b[o + 83] != 0;
        clutchOn = b[o + 84] != 0;
        df = b[o + 85];
        ratio = b[o + 86];
        bias = b[o + 87];
        charge = b[o + 88];
        modeKW = b[o + 89];
        pitTyre = (int) b[o + 90];
        boxS = b[o + 91];
        live = b[o + 92] != 0;
        racing = b[o + 93] != 0;
        raceT = b[o + 94];
        simT = b[o + 95];
        formOn = b[o + 96] != 0;
        tut = b[o + 97] != 0;
        dt = b[o + 98];
        ev = (int) b[o + 99];
        me = b[o + 100] != 0;
        ti = (int) b[o + 101];
        gp = (int) b[o + 102];
        skill = b[o + 103];
        react = b[o + 104];
        launchK = b[o + 105];
        col = b[o + 106];
        colDone = b[o + 107] != 0;
        lane = b[o + 108];
        laneT = b[o + 109];
        dT = b[o + 110];
        phT = b[o + 111];
        phD = b[o + 112];
        phS = b[o + 113];
        dv = b[o + 114];
        dvel = b[o + 115];
        pushT = b[o + 116];
        laps = b[o + 117];
        finished = b[o + 118] != 0;
        finishT = b[o + 119];
        fParked = b[o + 120] != 0;
        gOn = b[o + 121] != 0;
        gK = (int) b[o + 122];
        gN = (int) b[o + 123];
        gSp = b[o + 124];
        gP0 = b[o + 125];
        gD0 = b[o + 126];
        gP1 = b[o + 127];
        gD1 = b[o + 128];
        gP2 = b[o + 129];
        gD2 = b[o + 130];
        fTarget = b[o + 131];
        fGo = b[o + 132];
        wvPh = b[o + 133];
        wvA = b[o + 134];
        fStuck = b[o + 135];
        fa = (int) b[o + 136];
        faThr = b[o + 137];
        rs = b[o + 138];
        ap = (int) b[o + 139];
        apBlock = b[o + 140] != 0;
        apIn = b[o + 141];
        apR0 = b[o + 142];
        apT0 = b[o + 143];
        apArm = b[o + 144] != 0;
        apHold = b[o + 145];
        pitWas = b[o + 146] != 0;
        penalty = b[o + 147];
        penJump = b[o + 148] != 0;
        penPit = (int) b[o + 149];
        tlN = (int) b[o + 150];
        tlPen = (int) b[o + 151];
        tlOff = b[o + 152] != 0;
        tlOnT = b[o + 153];
        lapValid = b[o + 154] != 0;
        lapStart = b[o + 155];
        best = b[o + 156];
        lastLap = b[o + 157];
        nLaps = (int) b[o + 158];
        secT0 = b[o + 159];
        secT1 = b[o + 160];
        secT2 = b[o + 161];
        pbS0 = b[o + 162];
        pbS1 = b[o + 163];
        pbS2 = b[o + 164];
        secStart = b[o + 165];
        secCol0 = (int) b[o + 166];
        secCol1 = (int) b[o + 167];
        secCol2 = (int) b[o + 168];
        fS = b[o + 169];
        fLaps0 = b[o + 170];
        estT = b[o + 171];
        lapsDown = b[o + 172];
    }

    /** 寫回共用陣列 b 的位置 o。 */
    public void store(double[] b, int o) {
        b[o + 0] = x;
        b[o + 1] = z;
        b[o + 2] = y;
        b[o + 3] = h;
        b[o + 4] = v;
        b[o + 5] = yaw;
        b[o + 6] = steer;
        b[o + 7] = gear;
        b[o + 8] = shiftCut;
        b[o + 9] = rpm;
        b[o + 10] = lrpm;
        b[o + 11] = launchPend ? 1 : 0;
        b[o + 12] = lTr;
        b[o + 13] = lDist;
        b[o + 14] = lT;
        b[o + 15] = lPw;
        b[o + 16] = lSpin;
        b[o + 17] = idx;
        b[o + 18] = s;
        b[o + 19] = d;
        b[o + 20] = slope;
        b[o + 21] = offT;
        b[o + 22] = xmode ? 1 : 0;
        b[o + 23] = aero;
        b[o + 24] = otActive ? 1 : 0;
        b[o + 25] = otAvail ? 1 : 0;
        b[o + 26] = soc;
        b[o + 27] = ersP;
        b[o + 28] = otBonus;
        b[o + 29] = bT;
        b[o + 30] = wallT;
        b[o + 31] = pside;
        b[o + 32] = inPit ? 1 : 0;
        b[o + 33] = pitT;
        b[o + 34] = pitDone ? 1 : 0;
        b[o + 35] = slide;
        b[o + 36] = pitch;
        b[o + 37] = roll;
        b[o + 38] = lift;
        b[o + 39] = wear;
        b[o + 40] = tyComp;
        b[o + 41] = tyW0;
        b[o + 42] = tyW1;
        b[o + 43] = tyW2;
        b[o + 44] = tyW3;
        b[o + 45] = tyT0;
        b[o + 46] = tyT1;
        b[o + 47] = tyT2;
        b[o + 48] = tyT3;
        b[o + 49] = tyWarned ? 1 : 0;
        b[o + 50] = teamGrip;
        b[o + 51] = teamPower;
        b[o + 52] = tqI;
        b[o + 53] = tqT;
        b[o + 54] = tqTx;
        b[o + 55] = tqTz;
        b[o + 56] = thrK;
        b[o + 57] = thrRamp;
        b[o + 58] = thrT;
        b[o + 59] = brkK;
        b[o + 60] = brkT;
        b[o + 61] = steerD;
        b[o + 62] = steerT;
        b[o + 63] = steerTOn ? 1 : 0;
        b[o + 64] = cThr;
        b[o + 65] = cBrk;
        b[o + 66] = apUserThr;
        b[o + 67] = apUserSteer;
        b[o + 68] = uThr;
        b[o + 69] = uBrk;
        b[o + 70] = uCin ? 1 : 0;
        b[o + 71] = uXPress ? 1 : 0;
        b[o + 72] = uShift;
        b[o + 73] = uRnd;
        b[o + 74] = uOtOn ? 1 : 0;
        b[o + 75] = uAp ? 1 : 0;
        b[o + 76] = uFa ? 1 : 0;
        b[o + 77] = steerA;
        b[o + 78] = weight;
        b[o + 79] = dead;
        b[o + 80] = ramp ? 1 : 0;
        b[o + 81] = guard ? 1 : 0;
        b[o + 82] = aeroAuto ? 1 : 0;
        b[o + 83] = gearAuto ? 1 : 0;
        b[o + 84] = clutchOn ? 1 : 0;
        b[o + 85] = df;
        b[o + 86] = ratio;
        b[o + 87] = bias;
        b[o + 88] = charge;
        b[o + 89] = modeKW;
        b[o + 90] = pitTyre;
        b[o + 91] = boxS;
        b[o + 92] = live ? 1 : 0;
        b[o + 93] = racing ? 1 : 0;
        b[o + 94] = raceT;
        b[o + 95] = simT;
        b[o + 96] = formOn ? 1 : 0;
        b[o + 97] = tut ? 1 : 0;
        b[o + 98] = dt;
        b[o + 99] = ev;
        b[o + 100] = me ? 1 : 0;
        b[o + 101] = ti;
        b[o + 102] = gp;
        b[o + 103] = skill;
        b[o + 104] = react;
        b[o + 105] = launchK;
        b[o + 106] = col;
        b[o + 107] = colDone ? 1 : 0;
        b[o + 108] = lane;
        b[o + 109] = laneT;
        b[o + 110] = dT;
        b[o + 111] = phT;
        b[o + 112] = phD;
        b[o + 113] = phS;
        b[o + 114] = dv;
        b[o + 115] = dvel;
        b[o + 116] = pushT;
        b[o + 117] = laps;
        b[o + 118] = finished ? 1 : 0;
        b[o + 119] = finishT;
        b[o + 120] = fParked ? 1 : 0;
        b[o + 121] = gOn ? 1 : 0;
        b[o + 122] = gK;
        b[o + 123] = gN;
        b[o + 124] = gSp;
        b[o + 125] = gP0;
        b[o + 126] = gD0;
        b[o + 127] = gP1;
        b[o + 128] = gD1;
        b[o + 129] = gP2;
        b[o + 130] = gD2;
        b[o + 131] = fTarget;
        b[o + 132] = fGo;
        b[o + 133] = wvPh;
        b[o + 134] = wvA;
        b[o + 135] = fStuck;
        b[o + 136] = fa;
        b[o + 137] = faThr;
        b[o + 138] = rs;
        b[o + 139] = ap;
        b[o + 140] = apBlock ? 1 : 0;
        b[o + 141] = apIn;
        b[o + 142] = apR0;
        b[o + 143] = apT0;
        b[o + 144] = apArm ? 1 : 0;
        b[o + 145] = apHold;
        b[o + 146] = pitWas ? 1 : 0;
        b[o + 147] = penalty;
        b[o + 148] = penJump ? 1 : 0;
        b[o + 149] = penPit;
        b[o + 150] = tlN;
        b[o + 151] = tlPen;
        b[o + 152] = tlOff ? 1 : 0;
        b[o + 153] = tlOnT;
        b[o + 154] = lapValid ? 1 : 0;
        b[o + 155] = lapStart;
        b[o + 156] = best;
        b[o + 157] = lastLap;
        b[o + 158] = nLaps;
        b[o + 159] = secT0;
        b[o + 160] = secT1;
        b[o + 161] = secT2;
        b[o + 162] = pbS0;
        b[o + 163] = pbS1;
        b[o + 164] = pbS2;
        b[o + 165] = secStart;
        b[o + 166] = secCol0;
        b[o + 167] = secCol1;
        b[o + 168] = secCol2;
        b[o + 169] = fS;
        b[o + 170] = fLaps0;
        b[o + 171] = estT;
        b[o + 172] = lapsDown;
    }
}
