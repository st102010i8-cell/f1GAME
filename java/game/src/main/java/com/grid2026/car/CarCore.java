package com.grid2026.car;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;
import static com.grid2026.util.JsMath.or;
import static com.grid2026.util.JsMath.truthy;
import static com.grid2026.util.JsMath.wrapPi;

import com.grid2026.track.TrackData;

/**
 * 車輛物理核心：原 js/carphys.js 的逐行移植（數值與公式完全相同），玩家與電腦車共用。
 *
 * <ul>
 *   <li>{@link #controls}：操作 → 油門、煞車、轉向。鍵盤油門漸進、防誤踩、依車速變化的轉向重量與阻尼（延遲＋最大轉速）、
 *       類比轉向的死區與高速時較柔和的中心。</li>
 *   <li>{@link #physics}：起步控制（離合器、轉速區間）、主動空力（X／Z 模式）、OT 與電能部署／回收、自動或手動變速箱、
 *       引擎出力與牽引力上限、空氣阻力與下壓力、煞車（含煞車比例與煞車溫度）、摩擦圓限制的轉向、
 *       路緣石／緩衝區／砂石的抓地與阻力、坡度、傾斜彎、四個輪胎的溫度與磨耗、護牆與維修區牆（不會穿牆）、
 *       維修道限速 80 km/h 與停在維修位換胎、四輪貼地的車身高度、俯仰與側傾。</li>
 * </ul>
 * 提示、聲音、畫面效果不在這裡：需要提示的事情寫進 {@link CarState#ev}（旗標值與 原 js/carphys.js 的 PEV 相同）。
 */
public final class CarCore {
    public static final int EV_LAUNCH_OK = 1, EV_LAUNCH_HI = 2, EV_LAUNCH_LO = 4, EV_OFF = 8, EV_X_FORM = 16, EV_X_NOZONE = 32,
            EV_XM_HINT = 64, EV_OT_EMPTY = 128, EV_OT_CHANGE = 256, EV_SHIFT_PROT = 512, EV_SOC_LOW = 1024, EV_TYRE_WARN = 2048,
            EV_PIT_TYRE = 4096, EV_WALL = 8192;

    private final TrackData tr;
    private final TrackData.Pos tq = new TrackData.Pos();
    /**
     * 3.3.1：玩家的車這一步可不可以「停住時按住煞車＝倒車」。只有暖胎圈回到自己的發車格、需要倒車對正時才由 {@link
     * com.grid2026.race.Race} 設成 true（每一步算完就清掉）；一般行駛、暖胎圈途中、正賽中按煞車都不會倒車。電腦車照舊。
     */
    public boolean revOk;

    // ---- 4.0.0-alpha.5：防鎖死煞車、鍵盤煞車漸進（只有玩家的車；這些欄位不在共用陣列裡，電腦車用不到） ----
    /** 防鎖死煞車：0 關、1 自動（只有用鍵盤煞車時）、2 開。 */
    public int absMode;
    /** 4.0.0-alpha.86：玩家自己開關維修道限速器（關掉時維修道裡照原本自動限速）、限速器開著。 */
    public boolean pitMan, limOn;
    /** 生涯模式的「輪胎保養」：磨耗的倍率（只有玩家的車算輪胎，1 = 照原本）。 */
    public double wearK = 1;
    /** 玩家的尾流：空氣阻力少掉的比例（只有玩家的車；由 {@link com.grid2026.race.Race} 每一步寫入，計時賽與排位賽是 0）。 */
    public double tow;
    /** 鍵盤煞車漸進：按下約 0.15 秒到 100%，放開約 0.08 秒歸零。 */
    public boolean brkRampOn;
    /** 漸進後的鍵盤煞車、目前允許的最大煞車（平順變化）、玩家踩的與實際的煞車（HUD 用）。 */
    private double brkR, absCap = 1;
    public double absUser, absAct;
    /** 正在介入；從 {@link #absLap} 清掉以來有沒有介入過（計時賽成績的標籤）。 */
    public boolean absOn, absLap;
    private boolean kbBrake;

    /** 新的一場比賽。 */
    public void absReset() {
        brkR = absUser = absAct = tow = 0;
        absCap = 1;
        absOn = absLap = kbBrake = false;
    }

    private final double[] tyT = new double[4], tyW = new double[4];

    public CarCore(TrackData track) {
        this.tr = track;
    }

    /** 玩家正在用手把（4.0.0-alpha.5）：轉向不再套觸控的死區與曲線，煞車優先（防誤觸）也不作用。 */
    public boolean padIn;
    /** 玩家正在用傾斜轉向：手機很難完全拿平，轉向不算「玩家正在操作」（取消自動進站、暖胎圈停太久）。 */
    public boolean tiltIn;

    // ---- 操作 ----
    public void controls(CarState c) {
        boolean live = c.live;
        double dt = c.dt;
        double kt = c.thrK;
        c.thrRamp = c.ramp ? (truthy(kt) ? Math.min(1, c.thrRamp + dt * 3.5) : Math.max(0, c.thrRamp - dt * 6)) : kt;
        double thr = live ? Math.max(c.thrRamp, (c.guard && c.brkT > 0.15 && !(padIn && c.me)) ? 0 : c.thrT) : 0;
        double kb = c.brkK;
        if (c.me) {
            brkR = brkRampOn ? (truthy(kb) ? Math.min(1, brkR + dt / 0.15) : Math.max(0, brkR - dt / 0.08)) : kb;
            kb = brkR;
            kbBrake = kb > 0 && kb >= c.brkT;
        }
        double brk = live ? Math.max(kb, c.brkT) : 0;
        // steering: speed-sensitive weight. hs = 0 below 80 km/h, 1 at 300 km/h
        {
            double hs = clamp((Math.abs(c.v) * 3.6 - 80) / 220, 0, 1), W = c.weight;
            double st = c.steerTOn ? c.steerT : c.steerD;
            if (c.steerTOn && !(padIn && c.me)) { // 手把已經用自己的死區與曲線算好
                double dz = c.dead / 100 + 0.03 * hs, a = Math.abs(st);
                st = a < dz ? 0 : Math.signum(st) * Math.pow((a - dz) / (1 - dz), 1 + 0.45 * hs); // wider, softer centre at speed
            }
            double k = (c.steerTOn ? lerp(16, 9, hs) : truthy(st) ? lerp(6, 3.4, hs) : lerp(4.5, 9, hs)) / W, maxR = lerp(5.5, 2.6, hs) / W;
            c.steer += clamp((st - c.steer) * Math.min(1, dt * k), -maxR * dt, maxR * dt);
        }
        c.cThr = thr;
        c.cBrk = brk;
        c.apUserThr = thr;
        c.apUserSteer = tiltIn && c.me ? 0 : c.steerTOn ? c.steerT : c.steerD; // 傾斜轉向：手機稍微歪著不算玩家要接手
    }

    // ---- 換檔 ----
    private static void shiftUp(CarState c) {
        if (c.gear < 8) {
            c.gear++;
            c.shiftCut = 0.05;
        }
    }

    private static void shiftDown(CarState c, double ratio) {
        if (c.gear <= 1) return;
        double vk = Math.abs(c.v) * 3.6;
        if (Phy.rpmFor(vk, c.gear - 1, ratio) > Phy.REV + 80) {
            c.ev |= EV_SHIFT_PROT;
            return;
        }
        c.gear--;
        c.shiftCut = 0.04;
    }

    private static double deployKW(CarState c) {
        return c.uOtOn ? (c.otAvail ? 350 : Phy.OT_KW) : c.modeKW;
    }

    /** 從目前位置求賽道座標（原 js/physics.js trackLocate）。 */
    public TrackData.Pos locate(CarState c) {
        TrackData.Pos q = tr.trackPos(c.x, c.z, c.idx, tq);
        c.idx = q.i;
        c.s = q.s;
        c.d = q.d;
        c.tqI = q.i;
        c.tqT = q.t;
        c.tqTx = q.tx;
        c.tqTz = q.tz;
        return q;
    }

    /**
     * 防鎖死煞車：方向盤需要的側向力占「不煞車時最大側向力」的比例 x 越大，允許的煞車越小（摩擦圓：sqrt((1 − x²) ÷ 0.7)，夾在 0.3–1），
     * 所以一邊全煞車一邊轉彎時車頭仍然轉得進去；直線時 x 接近 0，煞車維持 100%。允許的煞車約 0.1 秒內平順變化。
     * 自動進站、電腦帶跑時不介入。傳回實際的煞車。
     */
    private double antiLock(CarState c, double v, double brk, double grip) {
        double out = brk;
        if (absMode != 0) {
            double yaw = v * Math.tan(c.steer * (0.34 * c.steerA / (1 + Math.abs(v) / 24))) / Phy.WB;
            double x = clamp(Math.abs(yaw * v) / (grip + Phy.G * Math.abs(tr.lerpS(tr.bk, c.s))), 0, 1);
            absCap += (clamp(Math.sqrt((1 - x * x) / 0.7), 0.3, 1) - absCap) * Math.min(1, c.dt * 25);
            if (c.live && !c.uAp && !c.uFa && v > 0.5 && (absMode == 2 || kbBrake)) out = Math.min(brk, absCap);
        } else absCap = 1;
        absUser = brk;
        absAct = out;
        absOn = brk - out > 0.02;
        if (absOn) absLap = true;
        return out;
    }

    // ---- 物理一步 ----
    public void physics(CarState c) {
        c.ev = 0;
        final double dt = c.dt;
        final boolean live = c.live, racing = c.racing;
        final double ratio = c.ratio;
        double thr = c.uThr, brk = c.uBrk;
        double v = c.v;
        // launch: hold the clutch on the grid, rev into the window, let go when the lights go out
        boolean clutchHold = false;
        {
            boolean cin = c.clutchOn && c.uCin;
            double thrIn = thr;
            if (cin && c.raceT < 0 && !c.formOn) c.launchPend = true;
            if (c.launchPend) {
                if (cin) {
                    clutchHold = true;
                    c.lrpm += clamp(4000 + thrIn * 8500 - c.lrpm, -5000 * dt, 7000 * dt);
                    thr = 0;
                    v = 0;
                    c.v = 0;
                } else {
                    c.launchPend = false;
                    if (c.raceT >= 0 && thrIn > 0.1) {
                        double r = c.lrpm;
                        if (r >= Phy.LAUNCH_LO && r <= Phy.LAUNCH_HI) {
                            c.lTr = 1.3;
                            c.lDist = 100;
                            c.ev |= EV_LAUNCH_OK;
                        } else if (r > Phy.LAUNCH_HI) {
                            c.lTr = 0.5;
                            c.lT = 1.8;
                            c.lSpin = 1.8;
                            c.ev |= EV_LAUNCH_HI;
                        } else {
                            c.lPw = 0.55;
                            c.lT = 1.3;
                            c.ev |= EV_LAUNCH_LO;
                        }
                    }
                }
            } else c.lrpm = 4000;
            if (c.lDist > 0) {
                c.lDist -= Math.abs(c.v) * dt;
                if (c.lDist <= 0) c.lTr = 1;
            }
            if (c.lT > 0) {
                c.lT -= dt;
                if (c.lT <= 0) {
                    c.lTr = 1;
                    c.lPw = 1;
                }
            }
            if (c.lSpin > 0) c.lSpin -= dt;
        }
        // 手動限速器：只斷油，不會幫忙煞車
        if (c.me && pitMan && limOn && !c.uAp) thr *= clamp((22.2 - v) / 0.8, 0, 1);
        locate(c);
        double slope = or(c.slope, 0);
        double ad = Math.abs(c.d), hwc = tr.hwAt(c.s);
        double surfMu = 1, surfDrag = 0;
        // 4.0.0-alpha.84：維修道和它的出入口是正常路面
        boolean pitRoad = tr.hasPit && c.d * tr.pitSide > 0, pitTar = pitRoad && ad > hwc && ad < tr.pitEdge(c.s) + 0.3;
        if (ad > hwc + 1.4 && !pitTar) {
            surfMu = 0.75;
            surfDrag = 0.07; // 4.0.0-alpha.6：0.04 → 0.07，沿著柏油緩衝區加速要比在賽道上慢
        }
        // 4.0.0-alpha.6：砂石與草地（沙地）從柏油邊開始，輪胎一點一點壓上去：車子中心超過邊界前後各 0.8 m 漸變
        int run = (int) (c.d > 0 ? tr.tgl : tr.tgr)[c.idx];
        double edge = run == 0 ? 0 : hwc + tr.lerpS(c.d > 0 ? tr.apl : tr.apr, c.s) - 0.8;
        if (run != 0 && ad > edge) {
            double f = clamp((ad - edge) / 1.6, 0, 1);
            surfMu = Math.min(surfMu, lerp(1, run == 1 ? 0.62 : 0.66, f));
            // 越快陷得越深：高速衝進砂石明顯減速，慢速時阻力小、開得回來
            double fast = Math.min(1, Math.abs(v) / 45);
            surfDrag = Math.max(surfDrag, lerp(0, run == 1 ? 0.2 + 0.28 * fast : 0.09 + 0.07 * fast, f));
        }
        // 維修道和它的出入口在賽道線外，但不是出界：進出站時不提示
        pitRoad = pitRoad && (pitTar || tr.pitRel(c.s) < tr.pitLen);
        if (ad > hwc + 2.4 && v > 15 && !pitRoad) {
            c.offT += dt;
            if (c.offT > 1.2) c.ev |= EV_OFF;
        } else c.offT = 0;
        // active aero
        int zi = tr.zoneAt(c.s);
        if (c.uAp || c.formOn) c.xmode = false;
        // 自動：直道區段裡打開後，修方向也不會關（和手動一樣，煞車或離開區段才關）；鍵盤一按就是大角度，以前每修一次就關掉再打開
        else if (c.aeroAuto) c.xmode = zi >= 0 && brk < 0.05 && (c.xmode || Math.abs(c.steer) < 0.5);
        else {
            if (c.uXPress && zi >= 0) c.xmode = !c.xmode;
            if (zi < 0 || brk > 0.05) c.xmode = false;
        }
        if (c.uXPress && live && c.formOn) c.ev |= EV_X_FORM;
        else if (c.uXPress && zi < 0 && live) c.ev |= EV_X_NOZONE;
        c.uXPress = false;
        if (zi >= 0 && !c.xmode && !c.aeroAuto && v > 40 && !c.formOn) c.ev |= EV_XM_HINT;
        c.aero += ((c.xmode ? 1 : 0) - c.aero) * Math.min(1, dt * 5);
        {
            if (c.raceT < 0 && !c.tut) c.uOtOn = false;
            // 4.0.0-alpha.107：電量越低輸出越小，永遠不會剛好到 0，所以剩 1%（和 Game.toggleOT 拒絕開啟的界線相同）就關掉
            if (c.uOtOn && c.soc <= Phy.BATT * 0.01) {
                c.uOtOn = false;
                if (live) c.ev |= EV_OT_EMPTY;
            }
            boolean was = c.otActive;
            c.otActive = c.uOtOn && c.otAvail;
            if (live && c.uOtOn && was != c.otActive) c.ev |= EV_OT_CHANGE;
        }
        double df = c.df;
        double ClA = lerp(Phy.CLA_Z * (1 + 0.05 * df), Phy.CLA_X * (1 + 0.05 * df), c.aero);
        double CdA = lerp(Phy.CDA_Z * (1 + 0.04 * df), Phy.CDA_X * (1 + 0.03 * df), c.aero);
        if (c.me) CdA *= 1 - tow;
        double k = 0.5 * Phy.RHO * ClA / Phy.M;
        double vabs = Math.abs(v), vk = vabs * 3.6;
        double gN = Math.max(Phy.G * 0.35, Phy.G + k * v * v + v * v * tr.lerpS(tr.vk, c.s));
        double mu = Phy.MU * c.teamGrip * surfMu * Phy.tyreGrip(c);
        // gearbox
        if (c.uShift > 0) shiftUp(c);
        else if (c.uShift < 0) shiftDown(c, ratio);
        c.uShift = 0;
        // automatic: full throttle shifts at 11 650 rpm; part throttle and the pit lane short-shift (from ~8 600 rpm); under
        // braking it drops a gear as soon as it is below 10 600, and flooring it at low speed kicks down a gear
        if (c.gearAuto || c.uAp || c.uFa) {
            boolean lane = c.inPit || c.uAp;
            double up = lane ? 8800 : lerp(8600, 11650, clamp((thr - 0.3) / 0.55, 0, 1));
            if (Phy.rpmFor(vk, c.gear, ratio) > up && c.gear < 8 && (thr > 0.2 || lane)) shiftUp(c);
            else if (c.gear > 1 && Phy.rpmFor(vk, c.gear - 1, ratio) < (brk > 0.1 ? 10600 : up - 1050)) shiftDown(c, ratio);
        } else if (vk < 14 && c.gear > 1) c.gear = 1;
        c.shiftCut = Math.max(0, c.shiftCut - dt);
        double rpm = Phy.rpmFor(vk, c.gear, ratio);
        if (c.gear == 1 && vk < 60) rpm = Math.max(rpm, 4000 + thr * 6500 * (1 - vk / 60));
        c.rpm = Math.min(rpm, Phy.REV + 200);
        if (clutchHold) c.rpm = c.lrpm;
        boolean limiter = rpm >= Phy.REV;
        // rnd 取自這台車的種子亂數（JS 的 u.rnd）；沒有給（NaN）時同 JS 的 undefined < 0.6：不斷油
        boolean cut = c.shiftCut > 0 || (limiter && !Double.isNaN(c.uRnd) && c.uRnd < 0.6);
        // energy: deploy cap by ERS mode; Overtake allows full 350 kW to 337 km/h
        double cap = deployKW(c) * 1000;
        double ers = 0;
        // 4.0.0-alpha.107：維修道限速器作用時電池不輸出，也不當成半油門回收（車速已經到上限，放電只是浪費）
        boolean limited = c.me && c.inPit && v > 21.4 && (!pitMan || limOn);
        if (thr > 0.05 && c.soc > 0 && !cut && c.v >= 0 && !limited) ers = thr * cap * Phy.ersTaper(vk, c.otActive) * clamp(c.soc / 0.5e6, 0, 1);
        double clip = 0;
        if (thr > 0.9 && vk > 275 && !c.otActive) clip = 200e3 * clamp((vk - 275) / 40, 0, 1); // super-clipping
        double Pice = cut ? 0 : Math.max(0, Phy.ICE * c.teamPower * Phy.powerFrac(rpm) * thr - clip * 0.5);
        double trac = mu * gN * Phy.M * 0.62 * or(c.lTr, 1);
        double Fdem = v < 0 ? (Phy.ICE * 0.3 * thr) / Math.max(vabs, 3) : (Pice + ers) * or(c.lPw, 1) / Math.max(vabs, 4);
        double Fd = Math.min(Fdem, trac);
        // wheelspin (tyre heat from the rears): only while really accelerating at the traction limit at low speed
        double spin = v >= 0 && thr > 0.3 && Fdem > trac ? clamp(Fdem / trac - 1, 0, 1) * clamp(1 - vabs / 50, 0, 1) : 0;
        // TeaVM 會把 a*(b/c) 印成 a*b/c（先乘再除，最後一位不同），括號那一項放左邊：(b/c)*a 與 JS 的 a*(b/c) 位元相同
        double engBrake = thr < 0.05 && v > 3 ? (rpm / Phy.REV) * (Phy.M * Phy.G * 0.07) : 0;
        double resist = vabs < 0.05 ? 0 : 0.5 * Phy.RHO * CdA * v * v + (Phy.CRR + surfDrag) * Phy.M * Phy.G + engBrake;
        double bias = c.bias, biasEff = 1 - 0.012 * Math.abs(bias - 56);
        double Fb = 0;
        boolean reversing = false;
        double brkP = c.me ? antiLock(c, v, brk, mu * gN) : brk;
        if (truthy(brk)) {
            if (v > 0.5) Fb = brkP * mu * 1.05 * gN * Phy.M * biasEff;
            else if (thr < 0.05 && (c.me ? revOk : racing || live && c.formOn && !c.uFa)) reversing = true;
            // 3.3.1：玩家的車往後滑（打滑轉向、坡道、倒車對正後離開格子）時按煞車＝正常煞車，停住就停住，不會變成倒車
            else if (c.me && v < -0.5) Fb = brk * mu * 1.05 * gN * Phy.M * biasEff;
        }
        // brake temperature: heated by the braking power, cooled by the air flow
        if (Double.isNaN(c.bT)) c.bT = 300;
        c.bT += dt * (Fb * vabs / Phy.M * 0.06 - 0.009 * (c.bT - 35) * (0.4 + vabs / 35));
        // harvest: braking (MGU-K), lift-off, part throttle, super-clipping; scaled by the charge assist
        double harvest = 0;
        if (Fb > 0) harvest += Math.min(Phy.ERS, Fb * vabs * 0.9);
        // 同上：harvest += a + b 會被印成 harvest + a + b，所以寫成 (a + b) + harvest
        if (thr < 0.05 && vabs > 12) harvest = (90e3 + engBrake * vabs * 0.5) + harvest;
        else if (thr < 0.7 && vabs > 12 && !limited) harvest += 50e3;
        harvest += clip;
        harvest = (c.charge * (1 + 0.3 * (1 - deployKW(c) / 350))) * harvest;
        if (c.uOtOn) harvest = 0; // OT is pure discharge
        if (c.otBonus > 0 && harvest > 0) {
            double ex = Math.min(c.otBonus, harvest * 0.5 * dt);
            c.otBonus -= ex;
            harvest += ex / dt;
        }
        c.soc = clamp(c.soc + (harvest - ers) * dt, 0, Phy.BATT);
        c.ersP = ers > 1 ? ers : -harvest;
        if (c.soc < Phy.BATT * 0.12 && racing) c.ev |= EV_SOC_LOW;
        // lateral: kinematic yaw, capped by tyre grip (friction circle with braking)
        double steerMax = 0.34 * c.steerA / (1 + vabs / 24);
        double delta = c.steer * steerMax;
        double yaw = v * Math.tan(delta) / Phy.WB;
        double brkUse = Fb / (mu * 1.05 * gN * Phy.M + 1e-6);
        double turnInBias = 1 + 0.02 * (56 - bias) * brkUse;
        double aLatMax = mu * gN * Math.sqrt(Math.max(0.15, 1 - 0.7 * brkUse * brkUse)) * turnInBias + Phy.G * Math.abs(tr.lerpS(tr.bk, c.s));
        double latA = Math.abs(yaw * v), slide = 0;
        if (latA > aLatMax && vabs > 1) {
            slide = (latA - aLatMax) / aLatMax;
            yaw = Math.signum(yaw) * aLatMax / vabs;
            latA = aLatMax;
        }
        double Fscrub = Math.min(slide, 1.5) * Phy.M * 3.2;
        double acc = (Fd - Math.signum(v) * (resist + Fb + Fscrub)) / Phy.M - Phy.G * slope;
        double vNew = v + acc * dt;
        if (v > 0 && vNew < 0) vNew = 0;
        if (v < 0 && vNew > 0 && thr < 0.05) vNew = 0;
        if (reversing) vNew = Math.max(vNew - 6 * dt, -5);
        else if (thr < 0.05 && Math.abs(v) < 0.6 && Math.abs(vNew) < 0.6) vNew = 0; // hill hold
        v = vNew;
        c.yaw += (yaw - c.yaw) * Math.min(1, dt * 10);
        c.h += c.yaw * dt;
        c.x += Math.sin(c.h) * v * dt;
        c.z += Math.cos(c.h) * v * dt;
        // tyres: each wheel heats and wears with its own load (fronts under braking, rears under power, outside pair in corners)
        if (c.tyComp >= 0) {
            double[] T = tyT, Wr = tyW;
            T[0] = c.tyT0; T[1] = c.tyT1; T[2] = c.tyT2; T[3] = c.tyT3;
            Wr[0] = c.tyW0; Wr[1] = c.tyW1; Wr[2] = c.tyW2; Wr[3] = c.tyW3;
            int cp = c.tyComp;
            double latN = Math.min(1.3, latA / 45), sg = yaw > 0 ? 1 : -1, bu = Math.min(1, brkUse);
            double aw = 0, worst = 0;
            // sliding (understeer scrub) heat: the extra slip angle beyond what the corner needs, as a share of the peak slip angle
            double sx = Math.min(1.5, slide * aLatMax * Phy.WB / Math.max(vabs * vabs, 25) / 0.1);
            double wall = !Double.isNaN(c.wallT) && c.simT - c.wallT < 0.3 ? 0.25 : 1, sp = c.inPit && vabs > 21 ? 0 : spin * wall;
            if (c.formOn) {
                for (int w = 0; w < 4; w++) {
                    boolean fr = w < 2;
                    double ld = 1 + (w % 2 != 0 ? 1 : -1) * 0.4 * sg * latN;
                    double heat = 0.09 * Math.min(1.5, vabs / 30) + 1.5 * latN * ld * wall + (fr ? 0.9 * bu : 0.5 * sp + 0.25 * thr * clamp(1 - vabs / 40, 0, 1));
                    T[w] += dt * (Phy.tyH[cp] * heat - 0.003 * (T[w] - 40));
                }
            } else {
                for (int w = 0; w < 4; w++) {
                    boolean fr = w < 2;
                    double ld = 1 + (w % 2 != 0 ? 1 : -1) * 0.4 * sg * latN;
                    double E = (fr ? 0.55 : 0.5) * latN * ld * (1 + (fr ? 1 : 0.5) * sx) * wall + (fr ? 0.5 * bu : 0.45 * sp);
                    T[w] += dt * (Phy.TYK_H * Phy.tyH[cp] * E - Phy.TYK_C * (T[w] - 40) * (1 + vabs / 90));
                    Wr[w] = Math.min(1, Wr[w] + dt * E * wearK * Phy.TYK_W * Phy.tyW[cp] * (T[w] > Phy.TY_BEST1 ? 1 + (T[w] - Phy.TY_BEST1) / 20 : 1));
                    aw += Wr[w];
                    worst = Math.max(worst, Wr[w]);
                }
            }
            c.tyT0 = T[0]; c.tyT1 = T[1]; c.tyT2 = T[2]; c.tyT3 = T[3];
            c.tyW0 = Wr[0]; c.tyW1 = Wr[1]; c.tyW2 = Wr[2]; c.tyW3 = Wr[3];
            if (!c.formOn) c.wear = aw / 4;
            if (live && !c.tut && !c.tyWarned && worst > 1 - Phy.TY_LIFE_LOW) {
                c.tyWarned = true;
                c.ev |= EV_TYRE_WARN;
            }
        }
        // barrier and pit wall: width and normal interpolated between the two samples either side of the car
        TrackData.Pos q = locate(c);
        double qtx = q.tx, qtz = q.tz, nx = qtz, nz = -qtx, d2 = q.d;
        int qi = q.i, j2 = (qi + 1) % tr.n;
        double qt = q.t;
        double W = lerp(d2 > 0 ? tr.wl[qi] : tr.wr[qi], d2 > 0 ? tr.wl[j2] : tr.wr[j2], qt) - 1.2;
        if (Math.abs(d2) > W) {
            double sg = Math.signum(d2), ex = Math.abs(d2) - W;
            c.x -= nx * ex * sg;
            c.z -= nz * ex * sg;
            v = bump(c, v, qtx, qtz);
        }
        // pit wall between the track and the pit lane
        {
            double r = tr.pitRel(c.s), dd = d2 * tr.pitSide, g = 1.2;
            if (Double.isNaN(c.pside) || r < tr.pitT || r > tr.pitLen - tr.pitT) c.pside = dd > tr.pitPW ? 1 : 0;
            else if (dd < tr.pitPW - g) c.pside = 0;
            else if (dd > tr.pitPW + g) c.pside = 1;
            else {
                double ex = ((truthy(c.pside) ? tr.pitPW + g : tr.pitPW - g) - dd) * tr.pitSide;
                c.x += nx * ex;
                c.z += nz * ex;
                v = bump(c, v, qtx, qtz);
            }
        }
        // pit lane: speed limiter, and a tyre change when stopped in your own box
        {
            boolean pin = tr.inPit(c.s, c.d);
            c.inPit = pin;
            if (pin && v > 22.2 && !(c.me && pitMan)) v = Math.max(22.2, v - 30 * dt);
            double db = c.s - c.boxS;
            if (db > tr.tl / 2) db -= tr.tl;
            if (db < -tr.tl / 2) db += tr.tl;
            // 自動進站在濕滑的路面煞不住、停過頭時（4.0.0-alpha.110）：不能倒車，就在停下來的地方換胎
            if (pin && Math.abs(v) < 0.6 && (Math.abs(db) < 6 || c.ap == 1 && db > 0 && db < 24)) {
                c.pitT = or(c.pitT, 0) + dt;
                if (c.pitT > 2.2 && !c.pitDone && c.tyComp >= 0) {
                    c.pitDone = true;
                    c.tyComp = c.pitTyre >= 0 ? c.pitTyre : c.tyComp;
                    c.tyW0 = c.tyW1 = c.tyW2 = c.tyW3 = 0;
                    c.tyT0 = c.tyT1 = c.tyT2 = c.tyT3 = 80;
                    c.tyWarned = false;
                    c.wear = 0;
                    c.ev |= EV_PIT_TYRE;
                }
            } else {
                c.pitT = 0;
                if (Math.abs(db) > 8) c.pitDone = false;
            }
        }
        c.v = v;
        c.slide = slide;
        // again from where the car ended up this step, so the drawn body never lags behind
        locate(c);
        rideHeight(c, dt);
    }

    /** 撞牆：速度依撞擊角度減少（連續貼牆時改成慢慢減速），車頭轉向牆的方向（原 js/carphys.js bump）。 */
    private static double bump(CarState c, double v, double qtx, double qtz) {
        double th = Math.atan2(qtx, qtz);
        double dh = wrapPi(c.h - th);
        if (Math.abs(dh) > Math.PI / 2) dh = dh > 0 ? Math.PI - dh : -Math.PI - dh;
        double imp = Math.abs(Math.sin(dh));
        if (Double.isNaN(c.wallT) || c.simT - c.wallT > 0.4) v *= 1 - 0.3 * imp;
        else v -= Math.signum(v) * Math.min(Math.abs(v), 2.5 * c.dt);
        c.wallT = c.simT;
        c.h = th + dh * 0.3;
        c.yaw = 0;
        c.ev |= EV_WALL;
        return v;
    }

    /**
     * 車身高度、俯仰與側傾：四個輪胎接地點下方的地面高度（原 js/physics.js rideHeight）。
     * 俯仰、側傾、越過凹處的抬升用時間平滑（1 − e^(−30dt)），基準高度不平滑，爬坡時車不會陷進路面。
     */
    public void rideHeight(CarState c, double dt) {
        double hb = Phy.WB / 2, fx = Math.sin(c.h), fz = Math.cos(c.h), lx = fz * Phy.WHEEL_X, lz = -fx * Phy.WHEEL_X;
        int g = c.idx;
        double fl = tr.groundAt(c.x + fx * hb + lx, c.z + fz * hb + lz, g), fr = tr.groundAt(c.x + fx * hb - lx, c.z + fz * hb - lz, g);
        double rl = tr.groundAt(c.x - fx * hb + lx, c.z - fz * hb + lz, g), rr = tr.groundAt(c.x - fx * hb - lx, c.z - fz * hb - lz, g);
        double yC = tr.groundY(c.s, c.d), fy = (fl + fr) / 2, ry = (rl + rr) / 2;
        c.slope = (fy - ry) / Phy.WB;
        double pitchT = -Math.atan(c.slope), rollT = Math.atan(((fl + rl) - (fr + rr)) / (4 * Phy.WHEEL_X)), liftT = Math.max(0, (fy + ry) / 2 - yC);
        double k = dt > 0 ? 1 - Math.exp(-dt * 30) : 1;
        c.pitch = Double.isNaN(c.pitch) ? pitchT : c.pitch + (pitchT - c.pitch) * k;
        c.roll = Double.isNaN(c.roll) ? rollT : c.roll + (rollT - c.roll) * k;
        c.lift = Double.isNaN(c.lift) ? liftT : c.lift + (liftT - c.lift) * k;
        c.y = yC + c.lift;
    }
}
