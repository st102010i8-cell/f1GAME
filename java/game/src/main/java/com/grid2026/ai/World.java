package com.grid2026.ai;

import com.grid2026.util.JsMath;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;
import static com.grid2026.util.JsMath.or;
import static com.grid2026.util.JsMath.truthy;
import static com.grid2026.util.JsMath.wrapPi;

import com.grid2026.car.CarCore;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.track.TrackData;
import com.grid2026.util.Rng;

/**
 * 全部車輛的「世界」：電腦車駕駛、車與車碰撞、暖胎圈。原 js/ai.js 與 原 js/formation.js 的逐行移植（數值、公式與執行順序都相同）。
 *
 * <ul>
 *   <li>電腦車有兩種開法：沿賽道移動（{@link #updateAI}，原版的模型：目標速度、跟車、超車線、發車縱列、不撞旁邊的車），
 *       或走車輛物理（{@link #decidePhys} 決定油門、煞車、轉向，{@link #flushPhys} 交給 {@link CarCore#physics}）。</li>
 *   <li>碰撞：{@link #contactPredict}（移動前，預測會撞上的車對先去掉接近速度）、{@link #contactResolve}（移動後，重疊的車對沿最短方向推開，
 *       前後追撞只推後車並讓它不比前車快；最多 6 輪，每台車每步最多被推 1.5 公尺）。</li>
 *   <li>暖胎圈：電腦車跟車（{@link #formAI}）、停進發車格（{@link #formPark}，位置與原版完全相同）、卡住時由電腦移進格內（{@link #formGlide}）、
 *       玩家車的電腦帶跑（{@link #formDrive}）。</li>
 * </ul>
 * 車子越過起跑線、分段點或 OT 偵測點時，透過 {@link Timing} 交給計時（race/Timing）；比賽流程與玩家的車在 race/Race。
 */
public final class World {
    public static final double CAR_L = 5.5, CAR_W = 2.0, CON_E = 0.1, CON_MAXP = 1.5;
    public static final double T1_HOLD = 80, FOL_LOOK = 30, FOL_G0 = 1.5, FOL_T = 0.22;
    /** 走物理的電腦車：速度曲線打折（速度曲線假設完美的線與抓地極限），見 原 js/ai.js AI_PHYS_PACE。 */
    public static final double AI_PHYS_PACE = 0.95;
    public static final double FORM_K = 0.55, FORM_KCATCH = 0.6, FORM_BRK = 5, FORM_DEC = 3.2, FORM_APP = 220, FORM_COL = 70, FORM_ACC = 5;
    /** {@link #ev} 的旗標：玩家的車被撞（JS 震動手機）。 */
    public static final int WEV_BUZZ = 1;

    /** 車子越過計時點時呼叫計時（race/Timing.advance）。 */
    public interface Timing {
        void cross(int k, double prevS);
    }

    final TrackData tr;
    private final CarCore core;
    private final TrackData.At tmp = new TrackData.At();
    private final TrackData.At tmp2 = new TrackData.At();

    public CarState[] cars = new CarState[0];
    public int n;
    public double[] buf;
    public Timing timing;

    // ---- 賽道上的線（開賽時由 JS 傳入，見 corebridge.js coreWorldSync） ----
    public double[] line = new double[0], ks = new double[0], gr = new double[0], fp = new double[0];
    public double[][] prof = new double[0][];

    // ---- 環境（每一步由 JS 傳入） ----
    public double raceT, simT, t1s, formT, otdet = -1;
    public boolean modeRace, live, formOn, tut, aiPhys;
    /** 世界事件（{@link #WEV_BUZZ}）。 */
    public int ev;

    // ---- 走物理的電腦車用的設定（原 js/ai.js AI_PHYS_SET） ----
    public static final double AI_STEER_A = 1, AI_WEIGHT = 1, AI_DEAD = 10, AI_DF = 0, AI_RATIO = 1, AI_BIAS = 56, AI_CHARGE = 2, AI_MODE_KW = 220;

    private int[] byGp = new int[0];
    private double[] prevS = new double[0];
    private boolean[] queued = new boolean[0];

    // ---- 3.5：電腦車手的個性與行為（見 {@link Drivers}） ----
    final Drivers drv = new Drivers(this);

    /** 開賽時（車放上發車格之後）：每台電腦車手的個性（難度 diff）。 */
    public void initDrivers(double diff) {
        drv.init(diff);
    }

    /** 測試用：這場比賽的名次變動、超車、失誤、出賽道、碰撞等統計（JSON）。 */
    public String driverStats() {
        return drv.stats();
    }

    /** 給畫面用的提示：kind 0 = 鎖死冒煙（剩餘秒數）、1 = 甩尾（弧度，帶正負號）、2 = 被撞晃動（剩餘秒數）。 */
    public double fx(int k, int kind) {
        if (!drv.ready() || k < 0 || k >= drv.n) return 0;
        return kind == 0 ? drv.fxLock[k] : kind == 1 ? drv.fxSlide[k] : drv.fxHit[k];
    }

    double trHw(double s) {
        return tr.hwAt(s);
    }

    public World(TrackData track, CarCore core) {
        this.tr = track;
        this.core = core;
    }

    /** 共用陣列 b 裡有 n 台車。 */
    public void setCars(double[] b, int count) {
        buf = b;
        if (cars.length < count) {
            CarState[] c2 = new CarState[count];
            for (int i = 0; i < count; i++) c2[i] = i < cars.length ? cars[i] : new CarState();
            cars = c2;
            prevS = new double[count];
            queued = new boolean[count];
        }
        n = count;
    }

    public void loadAll() {
        int maxGp = 0;
        for (int k = 0; k < n; k++) {
            cars[k].load(buf, k * CarState.SLOT);
            if (cars[k].gp > maxGp) maxGp = cars[k].gp;
        }
        if (byGp.length < maxGp + 1) byGp = new int[maxGp + 1];
        java.util.Arrays.fill(byGp, -1);
        for (int k = 0; k < n; k++) if (cars[k].gp >= 0 && cars[k].gp < byGp.length) byGp[cars[k].gp] = k;
    }

    public void storeAll() {
        for (int k = 0; k < n; k++) cars[k].store(buf, k * CarState.SLOT);
    }

    // ---- 小工具 ----
    public double progress(CarState c) {
        return c.laps * tr.tl + c.s;
    }

    /** 這台車由物理移動（玩家，或 ?core=java 時正賽中的電腦車）；否則沿賽道移動。 */
    boolean phys(CarState c) {
        return c.me || (aiPhys && !formOn);
    }

    static double sign(double x) {
        return x > 0 ? 1 : x < 0 ? -1 : x;
    }

    static double jsRound(double x) {
        return Math.floor(x + 0.5);
    }

    /** 越過起跑線、分段點或 OT 偵測點：交給計時（只有可能越過時才呼叫，其餘情況計時什麼也不做）。 */
    void adv(int k, double p) {
        CarState c = cars[k];
        double s = c.s, TL = tr.tl;
        boolean hit = (p > TL * 0.8 && s < TL * 0.2) || (p < TL * 0.2 && s > TL * 0.8);
        if (!hit && !formOn) {
            for (int q = 1; q <= 2 && !hit; q++) {
                double S = q == 1 ? TL / 3 : 2 * TL / 3;
                if (c.laps >= 0 && p < S && s >= S && s - p < 200) hit = true;
            }
            if (otdet >= 0 && p < otdet && s >= otdet && s - p < 200) hit = true;
        }
        if (!hit || timing == null) return;
        timing.cross(k, p);
    }

    // ================= 電腦車：開賽階段 =================
    boolean startPhase(CarState c) {
        return c.laps < 0 || (c.laps == 0 && c.s < t1s);
    }

    boolean holdColumn(CarState c) {
        if (Double.isNaN(c.col) || c.colDone || !modeRace || !startPhase(c)) return false;
        if (progress(c) < t1s - T1_HOLD - c.v * c.v / 60) return true;
        c.colDone = true;
        return false;
    }

    double aiBase(CarState c) {
        return holdColumn(c) ? c.col : tr.lerpS(line, c.s);
    }

    // ================= 電腦車：沿賽道移動（原版模型，原 js/ai.js updateAI） =================
    public void updateAI(int k, double dt) {
        CarState c = cars[k];
        double[] P = prof[c.ti];
        double prevSv = c.s, prevD = c.d;
        boolean racing = raceT > or(c.react, 0);
        int N = tr.n;
        double DS = tr.ds;
        int i = (int) (Math.floor(c.s / DS) % N);
        int look = (int) ((i + jsRound(Math.max(c.v, 10) * 0.25 / DS)) % N);
        boolean hold = holdColumn(c);
        double base = hold ? c.col : tr.lerpS(line, c.s);
        double pc = progress(c), lookD = Math.max(FOL_LOOK, c.v * 0.6 + 10), dPlan = Double.isNaN(c.dT) ? c.d : c.dT;
        // 3.5：煞車點早晚（晚煞車的看比較後面的目標速度、煞得比較用力）、輪胎磨耗、失誤
        double ksH = tr.lerpS(ks, c.s), vNext = P[look] * c.skill;
        double target = Math.min(tr.lerpS(P, tr.wrapS(c.s - drv.brakeShift(k))), P[look]) * c.skill * drv.wearK(k);
        if (racing) target *= drv.mistake(k, c, vNext, ksH, pc, dt);
        int zi = tr.zoneAt(c.s);
        c.xmode = zi >= 0 && c.v > 30;
        int fo = -1;
        double fg = Double.POSITIVE_INFINITY;
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = progress(o) - pc;
            if (g <= 0 || g > lookD + CAR_L || g >= fg) continue;
            if (Math.abs(o.d - c.d) < CAR_W + 0.4 || (g < CAR_L + 12 && Math.abs(o.d - dPlan) < CAR_W + 0.4)) {
                fg = g;
                fo = q;
            }
        }
        // 尾流、OT（追擊或防守時用）
        target *= drv.tow(k, c, fo, fg - CAR_L, ksH);
        boolean attacking = drv.ready() && drv.atk[k] >= 0 || fo >= 0 && fg - CAR_L < Math.max(8, c.v);
        boolean defending = drv.defend(k, c, base, pc, ksH, tr.hwAt(c.s));
        c.otActive = c.otAvail && zi >= 0 && drv.useOT(k, attacking, defending);
        if (c.otActive) target *= 1.015;
        double want = target;
        if (fo >= 0) {
            CarState o = cars[fo];
            double gap = fg - CAR_L, safe = FOL_G0 + FOL_T * c.v, vAllow = Math.max(0, o.v + (gap - safe) * 1.5);
            if (vAllow < target) target = vAllow;
            if (gap < 1) c.v = Math.min(c.v, Math.max(0, o.v - (1 - gap) * 2));
        }
        pullOut(c, fo, fg, want, racing, hold, base, pc);
        target = Math.min(target, drv.abortCheck(k, c, vNext, pc)); // 煞車點前還沒並排：放棄超車
        c.laneT -= dt;
        if (c.laneT <= 0) c.lane *= Math.pow(0.5, dt);
        if (!racing) target = 0;
        if (c.finished && raceT - c.finishT > 2) target = Math.min(target, 35);
        double v = c.v;
        double ClA = c.xmode ? Phy.CLA_X : Phy.CLA_Z, CdA = c.xmode ? Phy.CDA_X : Phy.CDA_Z;
        double kk = 0.5 * Phy.RHO * ClA / Phy.M;
        if (v < target) {
            double Pw = (Phy.ICE + Phy.ERS * Phy.ersTaper(v * 3.6, c.otActive) * drv.ersK(k, attacking)) * c.teamPower;
            double a = Math.min(Pw / Math.max(v, 4) / Phy.M, Phy.MU * c.teamGrip * (Phy.G + kk * v * v) * 0.62) - 0.5 * Phy.RHO * CdA * v * v / Phy.M
                    - Phy.G * tr.lerpS(gr, c.s);
            c.v = Math.min(target, v + Math.max(0, a) * dt * c.skill * (raceT < 6 && truthy(c.launchK) ? c.launchK : 1));
        } else {
            double a = (Phy.MU * c.teamGrip * (Phy.G + kk * v * v) + 0.5 * Phy.RHO * CdA * v * v / Phy.M) * drv.brakeK(k);
            c.v = Math.max(target, v - a * dt);
        }
        drv.slideStep(k, c, (c.v - v) / Math.max(dt, 1e-4), ksH, dt);
        drv.wearStep(k, c, dt);
        c.s = tr.wrapS(c.s + c.v * dt);
        double hwd = tr.hwAt(c.s), allow = drv.offAllow(k);
        boolean holdNow = holdColumn(c);
        // 3.5：每台車的過彎線有一點不一樣；失誤時往外側跑寬（最多兩輪壓出路面）
        double dT = (holdNow ? c.col : tr.lerpS(line, c.s) + drv.lineVar(k, c, ksH) + drv.misOff(k)) + c.lane;
        if (startPhase(c) && racing && !holdNow && blockedAcross(c, dT, pc)) dT = c.d;
        dT = keepClear(c, dT, pc, dt);
        dT = clamp(dT, -(hwd - 1.1 + allow), hwd - 1.1 + allow);
        c.dT = dT;
        c.d += (dT - c.d) * (1 - Math.exp(-dt * 1.4 * Math.min(1, c.v / 14)));
        if (truthy(c.dv)) {
            c.d += c.dv * dt;
            c.dv *= Math.exp(-dt * 5);
            if (Math.abs(c.dv) < 0.02) c.dv = 0;
        }
        c.d = clamp(c.d, -(hwd - 0.9 + allow), hwd - 0.9 + allow);
        c.dvel = (c.d - prevD) / dt;
        tr.at(c.s, c.d, tmp);
        double ph = c.h;
        c.x = tmp.x;
        c.z = tmp.z;
        double dh = wrapPi(tmp.h - ph);
        c.h = ph + dh * (1 - Math.exp(-dt * 12));
        c.yaw = dh / Math.max(dt, 1e-4);
        c.idx = tmp.i;
        core.rideHeight(c, dt);
        c.aero += ((c.xmode ? 1 : 0) - c.aero) * Math.min(1, dt * 5);
        c.idx = i;
        adv(k, prevSv);
    }

    /** 被前車擋住：移到旁邊沒有車的車道（離賽道中央近的一側先），與前車並排而不是排在後面（原 js/ai.js）。 */
    private void pullOut(CarState c, int foI, double fg, double want, boolean racing, boolean hold, double base, double pc) {
        if (foI < 0) return;
        CarState fo = cars[foI];
        if (fo.finished || !racing || !(fg - CAR_L < 25) || !(want > fo.v + 1.5) || !(c.laneT <= 0)) return;
        double hwc = tr.hwAt(c.s), a = fo.d + 3.4, b = fo.d - 3.4;
        // 依離中央的距離排序（JS 的 sort 是穩定排序：一樣近時維持 a、b 的順序）
        boolean swap = Math.abs(b) < Math.abs(a);
        double first = swap ? b : a, second = swap ? a : b;
        for (int t = 0; t < 2; t++) {
            double dd = t == 0 ? first : second;
            if (freeLane(c, fo, dd, hwc, pc)) {
                c.lane = dd - base;
                c.laneT = hold ? 1.2 : 2.5;
                for (int q = 0; q < n; q++) if (cars[q] == c) drv.startAttack(q, foI);
                break;
            }
        }
    }

    private boolean freeLane(CarState c, CarState fo, double dd, double hwc, double pc) {
        if (!(Math.abs(dd) < hwc - 1.2)) return false;
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || o == fo || Math.abs(o.y - c.y) > 2.5) continue;
            double g = progress(o) - pc;
            if (g > -(CAR_L + 6) && g < CAR_L + 20 && Math.abs(o.d - dd) < CAR_W + 0.6) return false;
        }
        return true;
    }

    /** 離開發車縱列後，要橫越到賽車線的路上（旁邊或稍前方）有車就先不動。 */
    private boolean blockedAcross(CarState c, double dT, double pc) {
        double lo = Math.min(c.d, dT) - (CAR_W + 0.4), hi = Math.max(c.d, dT) + (CAR_W + 0.4);
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5 || Math.abs(o.d - c.d) < CAR_W * 0.8) continue;
            double g = progress(o) - pc;
            if (g > -(CAR_L + 2) && g < CAR_L + 4 + 0.3 * c.v && o.d > lo && o.d < hi) return true;
        }
        return false;
    }

    /** 不往旁邊的車轉過去（目標保持一個車寬加 0.6 公尺）；被撞開後一陣子不往撞到的車那邊回去。 */
    private double keepClear(CarState c, double dT, double pc, double dt) {
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = progress(o) - pc;
            if (Math.abs(g) > CAR_L + 1) continue;
            double od = o.d - c.d, sd = sign(od);
            if (sd == 0 || Double.isNaN(sd)) sd = 1;
            // 3.5：並排過彎時多留一點（不把旁邊的車擠出賽道）
            double room = CAR_W + (Math.abs(tr.lerpS(ks, c.s)) > 1.0 / 300 ? 1.0 : 0.6);
            if (sign(dT - c.d) == sd && Math.abs(dT - o.d) < room) dT = o.d - sd * room;
        }
        // JS 的 undefined > 0 是 false；TeaVM 把 x > 0 編成 !(x <= 0)，遇到 NaN 會變 true，所以明確排除 NaN
        if (!Double.isNaN(c.phT) && c.phT > 0) {
            c.phT -= dt;
            if ((dT - c.phD) * c.phS < 0) dT = c.phD;
        }
        return dT;
    }

    // ================= 電腦車：走車輛物理（原 js/ai.js updateAIPhys／aiFlush） =================
    /** 純追蹤轉向：朝前方 clamp(v·0.5, 5, 30) 公尺、離中心線 dAt 的點。 */
    double steerTo(CarState c, double s0, double dAt) {
        double v = Math.abs(c.v), Ld = clamp(v * 0.5, 5, 30), sa = s0 + Ld;
        tr.at(sa, dAt, tmp2);
        double a = wrapPi(Math.atan2(tmp2.x - c.x, tmp2.z - c.z) - c.h);
        double kap = 2 * Math.sin(a) / Ld, steerMax = 0.34 / (1 + v / 24);
        return clamp(Math.atan(kap * Phy.WB) / steerMax, -1, 1);
    }

    /** 決定這一步的油門、煞車、轉向與 OT（寫進 uThr／uBrk／steer／uOtOn），車子還沒動。 */
    private double[] lockV = new double[0], lockRef;

    /**
     * 每一點方向盤打到底能過的最高速度（原 js/ai.js aiLockSpeeds）：賽車線前後 15 公尺三點畫圓求曲率，需要的前輪角度
     * atan(κ·軸距) 對上最大轉角 0.34/(1+v/24)·0.9，再往回推出 8 m/s² 的煞車距離。結果是 Float32Array，所以每次寫入都取 f32。
     */
    double[] lockSpeeds() {
        if (lockRef == line) return lockV;
        lockRef = line;
        int N = tr.n;
        double DS = tr.ds;
        double[] v = new double[N], P = new double[2 * N];
        int w = Math.max(1, (int) jsRound(15 / DS));
        for (int i = 0; i < N; i++) {
            tr.at(i * DS, line[i], tmp2);
            P[2 * i] = tmp2.x;
            P[2 * i + 1] = tmp2.z;
        }
        for (int i = 0; i < N; i++) {
            int a = (i - w + N) % N, b = (i + w) % N;
            double ax = P[2 * a], az = P[2 * a + 1], bx = P[2 * i], bz = P[2 * i + 1], cx = P[2 * b], cz = P[2 * b + 1];
            double cr = Math.abs((bx - ax) * (cz - az) - (bz - az) * (cx - ax));
            double kap = 2 * cr / Math.max(1e-6, JsMath.hypot(bx - ax, bz - az) * JsMath.hypot(cx - bx, cz - bz) * JsMath.hypot(cx - ax, cz - az));
            double need = Math.atan(kap * Phy.WB);
            v[i] = need > 1e-4 ? RacingLine.f32(Math.min(100, Math.max(5, 24 * (0.34 * 0.9 / need - 1)))) : 100;
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int c = N - 1; c >= 0; c--) {
                int j = (c + 1) % N;
                double vp = Math.sqrt(v[j] * v[j] + 2 * 8 * DS);
                if (v[c] > vp) v[c] = RacingLine.f32(vp);
            }
        }
        return lockV = v;
    }

    public void decidePhys(int k, double dt) {
        CarState c = cars[k];
        double[] P = prof[c.ti];
        boolean racing = raceT > or(c.react, 0);
        int N = tr.n;
        int i = c.idx;
        boolean hold = holdColumn(c);
        double base = hold ? c.col : tr.lerpS(line, c.s);
        double target = Math.min(Math.min(tr.lerpS(P, c.s), P[(i + 4) % N]) * c.skill * AI_PHYS_PACE, lockSpeeds()[(i + 4) % N]);
        double want = target;
        int zi = tr.zoneAt(c.s);
        boolean otWant = c.otAvail && zi >= 0;
        if (otWant) target *= 1.015;
        double pc = progress(c), lookD = Math.max(FOL_LOOK, c.v * 0.6 + 10), dPlan = Double.isNaN(c.dT) ? c.d : c.dT;
        int fo = -1;
        double fg = Double.POSITIVE_INFINITY;
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = progress(o) - pc;
            if (g <= 0 || g > lookD + CAR_L || g >= fg) continue;
            if (Math.abs(o.d - c.d) < CAR_W + 0.4 || (g < CAR_L + 12 && Math.abs(o.d - dPlan) < CAR_W + 0.4)) {
                fg = g;
                fo = q;
            }
        }
        if (fo >= 0) {
            CarState o = cars[fo];
            double gap = fg - CAR_L, safe = FOL_G0 + FOL_T * c.v, vAllow = Math.max(0, o.v + (gap - safe) * 1.5);
            if (vAllow < target) target = vAllow;
            if (gap < 1) target = Math.min(target, Math.max(0, o.v - (1 - gap) * 2));
        }
        pullOut(c, fo, fg, want, racing, hold, base, pc);
        c.laneT -= dt;
        if (c.laneT <= 0) c.lane *= Math.pow(0.5, dt);
        if (!racing) target = 0;
        if (c.finished && raceT - c.finishT > 2) target = Math.min(target, 35);
        double hwd = tr.hwAt(c.s);
        double dT = base + c.lane;
        if (startPhase(c) && racing && !hold && blockedAcross(c, dT, pc)) dT = c.d;
        dT = keepClear(c, dT, pc, dt);
        dT = clamp(dT, -(hwd - 1.1), hwd - 1.1);
        c.dT = dT;
        double v = c.v, vt = target, e = vt - v;
        double thr = e > 0.5 ? clamp(e * 0.3, 0.2, 1) : 0, brk = e < -1 && v > 0.6 ? clamp(-e * 0.15, 0.1, 1) : 0;
        if (vt <= 0.01) {
            thr = 0;
            brk = v > 0.7 ? Math.max(brk, 0.6) : 0;
        }
        if (raceT < 6 && truthy(c.launchK)) thr *= c.launchK;
        double off = dT - base, sAhead = c.s + clamp(Math.abs(v) * 0.5, 5, 30);
        double hwa = tr.hwAt(sAhead);
        double dAhead = clamp((hold ? c.col : tr.lerpS(line, sAhead)) + off, -(hwa - 1.1), hwa - 1.1);
        double st0 = v > 0.3 ? steerTo(c, c.s, dAhead) : 0;
        // 和玩家類比轉向一樣的反應（原 js/carphys.js carControls：死區、指數、延遲與速率限制）
        double hs = clamp((Math.abs(v) * 3.6 - 80) / 220, 0, 1), dz = 0.1 + 0.03 * hs, aa = Math.abs(st0);
        double st = aa < dz ? 0 : sign(st0) * Math.pow((aa - dz) / (1 - dz), 1 + 0.45 * hs);
        double kk = lerp(16, 9, hs), maxR = lerp(5.5, 2.6, hs);
        c.steer += clamp((st - c.steer) * Math.min(1, dt * kk), -maxR * dt, maxR * dt);
        c.uThr = thr;
        c.uBrk = brk;
        c.uOtOn = otWant;
    }

    /** 這一步決定好的電腦車一起走一步物理，然後計時（原 js/ai.js aiFlush）。 */
    public void flushPhys(double dt) {
        for (int k = 0; k < n; k++) {
            if (!queued[k]) continue;
            CarState c = cars[k];
            prevS[k] = c.s;
            c.steerA = AI_STEER_A;
            c.weight = AI_WEIGHT;
            c.dead = AI_DEAD;
            c.ramp = false;
            c.guard = true;
            c.aeroAuto = false;
            c.gearAuto = true;
            c.clutchOn = false;
            c.df = AI_DF;
            c.ratio = AI_RATIO;
            c.bias = AI_BIAS;
            c.charge = AI_CHARGE;
            c.modeKW = AI_MODE_KW;
            c.pitTyre = -1;
            c.boxS = 0;
            c.live = live;
            c.racing = live && raceT > 0;
            c.raceT = raceT;
            c.simT = simT;
            c.formOn = formOn;
            c.tut = tut;
            c.dt = dt;
            c.uCin = false;
            c.uXPress = false;
            c.uShift = 0;
            c.uRnd = Rng.next(c);
            c.uAp = false;
            c.uFa = false;
            core.physics(c);
        }
        for (int k = 0; k < n; k++) {
            if (!queued[k]) continue;
            cars[k].dvel = 0;
            adv(k, prevS[k]);
        }
    }

    /** 一步的全部電腦車（原 js/main.js simStep 與 formation.js formStep 中的電腦車部分）。 */
    public void aiStep(double dt) {
        for (int k = 0; k < n; k++) queued[k] = false;
        boolean any = false;
        for (int k = 0; k < n; k++) {
            CarState c = cars[k];
            if (c.me) continue;
            if (formOn) formAI(k, dt);
            else if (aiPhys) {
                decidePhys(k, dt);
                queued[k] = true;
                any = true;
            } else updateAI(k, dt);
        }
        if (any) flushPhys(dt);
        if (!formOn) drv.statStep(dt);
    }

    // ================= 車與車碰撞（原 js/ai.js contactPredict／contactResolve） =================
    private double satPen, satNx, satNz;
    private double cvx, cvz;

    boolean conPair(CarState A, CarState B) {
        double dx = B.x - A.x, dz = B.z - A.z;
        return Math.abs(A.y - B.y) <= 2.5 && dx * dx + dz * dz < 49;
    }

    /** 兩個車身矩形（長 5.5、寬 2.0 公尺，跟著車頭方向）的分離軸測試：不重疊為 0，否則最小重疊量與方向（a 指向 b）。 */
    void footSAT(CarState a, double ax, double az, CarState b, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, fa = Math.sin(a.h), ga = Math.cos(a.h), fb = Math.sin(b.h), gb = Math.cos(b.h);
        double m = Double.POSITIVE_INFINITY, mx = 0, mz = 0;
        for (int k = 0; k < 4; k++) {
            double ux = k == 0 ? fa : k == 1 ? ga : k == 2 ? fb : gb, uz = k == 0 ? ga : k == 1 ? -fa : k == 2 ? gb : -fb;
            double o = CAR_L / 2 * (Math.abs(fa * ux + ga * uz) + Math.abs(fb * ux + gb * uz)) + CAR_W / 2 * (Math.abs(ga * ux - fa * uz) + Math.abs(gb * ux - fb * uz))
                    - Math.abs(dx * ux + dz * uz);
            if (o <= 0) {
                satPen = 0;
                return;
            }
            if (o < m) {
                m = o;
                double sg = dx * ux + dz * uz < 0 ? -1 : 1;
                mx = ux * sg;
                mz = uz * sg;
            }
        }
        satPen = m;
        satNx = mx;
        satNz = mz;
    }

    void carVel(CarState c) {
        double f = Math.sin(c.h), g = Math.cos(c.h), l = phys(c) ? 0 : or(c.dvel, 0);
        cvx = c.v * f + l * g;
        cvz = c.v * g - l * f;
    }

    void addVel(CarState c, double jx, double jz) {
        double f = Math.sin(c.h), g = Math.cos(c.h), lon = jx * f + jz * g, lat = jx * g - jz * f;
        if (phys(c)) c.v += lon;
        else {
            c.v = Math.max(0, c.v + lon);
            c.dv = or(c.dv, 0) + lat;
            c.dvel = or(c.dvel, 0) + lat;
        }
    }

    void addPos(int k, double mx, double mz) {
        CarState c = cars[k];
        double s0 = c.s;
        if (phys(c)) {
            c.x += mx;
            c.z += mz;
            core.locate(c);
        } else {
            double f = Math.sin(c.h), g = Math.cos(c.h), hw = tr.hwAt(c.s) - 0.9;
            c.s = tr.wrapS(c.s + mx * f + mz * g);
            c.d = clamp(c.d + mx * g - mz * f, -hw, hw);
            tr.at(c.s, c.d, tmp);
            c.x = tmp.x;
            c.z = tmp.z;
        }
        if (live) adv(k, s0);
    }

    /** 前後追撞時的後車（並排時為 -1）。 */
    int rearOf(int a, int b, double nx, double nz) {
        CarState A = cars[a], B = cars[b];
        double fx = Math.sin(A.h) + Math.sin(B.h), fz = Math.cos(A.h) + Math.cos(B.h), l = JsMath.hypot(fx, fz);
        if (l < 1e-3) return -1;
        double al = (nx * fx + nz * fz) / l;
        if (Math.abs(al) < 0.6) return -1;
        return al > 0 ? a : b;
    }

    void unClose(int a, int b, double nx, double nz, double vn) {
        int r = rearOf(a, b, nx, nz);
        if (r >= 0) {
            CarState R = cars[r];
            double fr = Math.max(0.3, Math.abs(Math.sin(R.h) * nx + Math.cos(R.h) * nz));
            R.v = Math.max(0, R.v + vn * (1 + CON_E) / fr);
            return;
        }
        double j = -(1 + CON_E) * vn / 2;
        addVel(cars[a], -j * nx, -j * nz);
        addVel(cars[b], j * nx, j * nz);
    }

    public void contactPredict(double h) {
        for (int a = 0; a < n; a++) {
            CarState A = cars[a];
            for (int b = a + 1; b < n; b++) {
                CarState B = cars[b];
                if (!conPair(A, B)) continue;
                carVel(A);
                double avx = cvx, avz = cvz;
                carVel(B);
                double bvx = cvx, bvz = cvz;
                double ax = A.x + avx * h, az = A.z + avz * h, bx = B.x + bvx * h, bz = B.z + bvz * h;
                footSAT(A, ax, az, B, bx, bz);
                if (!truthy(satPen)) continue;
                double nx = satNx, nz = satNz, vn = (bvx - avx) * nx + (bvz - avz) * nz;
                if (vn >= 0) continue;
                unClose(a, b, nx, nz, vn);
            }
        }
    }

    double shove(int k, double sg, double m, double nx, double nz) {
        CarState c = cars[k];
        m = Math.min(m, CON_MAXP - c.pushT);
        if (m <= 1e-5) return 0;
        double x0 = c.x, z0 = c.z;
        addPos(k, sg * m * nx, sg * m * nz);
        double got = Math.abs((c.x - x0) * nx + (c.z - z0) * nz);
        c.pushT += got;
        return got;
    }

    public void contactResolve(double h) {
        for (int k = 0; k < n; k++) cars[k].pushT = 0;
        for (int pass = 0; pass < 6; pass++) {
            boolean any = false;
            for (int a = 0; a < n; a++) {
                CarState A = cars[a];
                for (int b = a + 1; b < n; b++) {
                    CarState B = cars[b];
                    if (!conPair(A, B)) continue;
                    footSAT(A, A.x, A.z, B, B.x, B.z);
                    if (!truthy(satPen)) continue;
                    any = true;
                    double nx = satNx, nz = satNz, want = satPen + 0.005, dA0 = A.d, dB0 = B.d;
                    int r = rearOf(a, b, nx, nz);
                    if (r >= 0) {
                        int f = r == a ? b : a;
                        double sg = r == a ? -1 : 1;
                        double got = shove(r, sg, want, nx, nz);
                        if (got < want - 1e-4) shove(f, -sg, want - got, nx, nz);
                    } else {
                        double got = shove(a, -1, want / 2, nx, nz);
                        got += shove(b, 1, want - got, nx, nz);
                        if (got < want - 1e-4) shove(a, -1, want - got, nx, nz);
                    }
                    carVel(A);
                    double avx = cvx, avz = cvz;
                    carVel(B);
                    double vn = (cvx - avx) * nx + (cvz - avz) * nz;
                    if (vn < 0) {
                        drv.contact(a, b, vn); // 3.5：碰撞統計、被撞的車晃一下
                        drv.hit(a, vn);
                        drv.hit(b, vn);
                        unClose(a, b, nx, nz, vn);
                    }
                    if (r >= 0) {
                        CarState R = cars[r], F = cars[r == a ? b : a];
                        if (R.v > F.v) R.v = F.v;
                    }
                    pushedAside(A, dA0);
                    pushedAside(B, dB0);
                    if ((A.me || B.me) && raceT > 0 && vn < -3) ev |= WEV_BUZZ;
                }
            }
            if (!any) break;
        }
    }

    /** 電腦車被橫向推開：0.8 秒內保持在被推到的位置（不會被賽車線或轉向拉回另一台車）。 */
    private void pushedAside(CarState C, double d0) {
        if (C.me || !(Math.abs(C.d - d0) > 0.005)) return;
        double sd = sign(C.d - d0);
        C.phT = 0.8;
        C.phD = C.d;
        C.phS = sd;
        C.lane = C.d - aiBase(C);
        C.laneT = Math.max(C.laneT, 0.8);
        C.dT = C.d;
    }

    // ================= 暖胎圈（原 js/formation.js） =================
    /** 暖胎圈的速度曲線：桿位車隊速度曲線的 55%，每個彎前以 5 m/s² 平緩減速（formStart）。 */
    public void formInit(int poleTi) {
        double[] P = prof[poleTi];
        int N = tr.n;
        double[] f = new double[N];
        for (int i = 0; i < N; i++) f[i] = RacingLine.f32(P[i] * FORM_K);
        for (int pass = 0; pass < 2; pass++) {
            for (int c = N - 1; c >= 0; c--) {
                int j = (c + 1) % N;
                double vp = Math.sqrt(f[j] * f[j] + 2 * FORM_BRK * tr.ds);
                if (f[c] > vp) f[c] = RacingLine.f32(vp);
            }
        }
        fp = f;
    }

    static double formSmooth(double x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    public double formRem(CarState c) {
        return c.fTarget - progress(c);
    }

    static double fol(double v, double gap, double g0) {
        return Math.max(0, Math.min(v + (gap - g0) * 0.8, Math.sqrt(Math.max(0, v * v + 16 * (gap - 2)))));
    }

    /** 現在可以跑多快：暖胎圈速度、發車順序的前一台、同一車道前方的車、在自己格子停下的煞車曲線。 */
    double formTarget(CarState c) {
        double pc = progress(c), rem = c.fTarget - pc;
        if (formT < c.fGo) return 0;
        int li = c.gp - 1 >= 0 && c.gp - 1 < byGp.length ? byGp[c.gp - 1] : -1;
        CarState L = li >= 0 ? cars[li] : null;
        double lg = Double.POSITIVE_INFINITY;
        if (L != null) {
            double g = progress(L) - pc - CAR_L;
            if (g > -CAR_L) lg = g;
        }
        double G = 4 + 0.45 * c.v;
        double t = tr.lerpS(fp, c.s) * (L != null && lg > G + 12 ? FORM_KCATCH / FORM_K : 1);
        if (lg < Double.POSITIVE_INFINITY && !(rem < FORM_APP && Math.abs(L.d - c.d) > CAR_W + 0.4)) t = Math.min(t, fol(L.v, lg, G));
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = progress(o) - pc;
            if (g <= 0 || g > 90 || Math.abs(o.d - c.d) >= CAR_W + 0.4) continue;
            t = Math.min(t, fol(o.v, g - CAR_L, 2 + 0.4 * c.v));
        }
        if (rem < FORM_APP + 200) t = Math.min(t, Math.sqrt(2 * FORM_DEC * Math.max(0, rem - 0.05)));
        return Math.max(0, t);
    }

    /** 橫向位置：賽車線（電腦車在直道蛇行暖胎），起跑直道上從格子前 220 公尺移到自己的縱列，70 公尺前完全對齊。 */
    public double formLineD(CarState c, double rem, double s, boolean weave) {
        double ln = tr.lerpS(line, s);
        if (rem < FORM_COL) return c.col;
        if (rem < FORM_APP) return lerp(ln, c.col, formSmooth((FORM_APP - rem) / (FORM_APP - FORM_COL)));
        return ln + (weave ? c.wvA * Math.sin(c.wvPh) : 0);
    }

    /** 暖胎圈的電腦車（沿賽道移動，與正賽同一種模型）。 */
    public void formAI(int k, double dt) {
        CarState c = cars[k];
        double prevSv = c.s, prevD = c.d;
        if (c.fParked) {
            formHold(c, dt);
            return;
        }
        if (c.gOn) {
            formGlide(c, dt);
            return;
        }
        double tg = formTarget(c), v = c.v;
        if (v < tg) {
            double P = (Phy.ICE + Phy.ERS * Phy.ersTaper(v * 3.6, false) * 0.85) * c.teamPower;
            double a = Math.min(FORM_ACC, P / Math.max(v, 4) / Phy.M) - 0.5 * Phy.RHO * Phy.CDA_Z * v * v / Phy.M;
            c.v = Math.min(tg, v + Math.max(0.5, a) * dt);
        } else c.v = Math.max(tg, v - 11 * dt);
        c.s = tr.wrapS(c.s + c.v * dt);
        double rem = formRem(c);
        {
            int N = tr.n;
            int i = (int) (Math.floor(c.s / tr.ds) % N), j = (int) ((i + jsRound(60 / tr.ds)) % N);
            boolean str = Math.abs(ks[i]) < 1.0 / 600 && Math.abs(ks[j]) < 1.0 / 600;
            boolean room = true;
            double pc = progress(c);
            for (int q = 0; q < n; q++) {
                CarState o = cars[q];
                if (o == c) continue;
                double g = progress(o) - pc;
                if (g > -6 && g < 14) {
                    room = false;
                    break;
                }
            }
            double want = str && room && rem > FORM_APP + 120 && c.v > 12 && formT > c.fGo + 4 ? 1.8 : 0;
            c.wvA += clamp(want - c.wvA, -dt, dt);
            c.wvPh += dt * 2.6;
        }
        double hwd = tr.hwAt(c.s);
        double dT = formLineD(c, rem, c.s, true);
        double pc = progress(c);
        dT = keepClear(c, dT, pc, dt);
        dT = clamp(dT, -(hwd - 1.1), hwd - 1.1);
        c.dT = dT;
        c.d += (dT - c.d) * (1 - Math.exp(-dt * 1.6 * Math.min(1, Math.max(c.v, 3) / 14)));
        if (truthy(c.dv)) {
            c.d += c.dv * dt;
            c.dv *= Math.exp(-dt * 5);
            if (Math.abs(c.dv) < 0.02) c.dv = 0;
        }
        c.d = clamp(c.d, -(hwd - 0.9), hwd - 0.9);
        c.dvel = (c.d - prevD) / dt;
        tr.at(c.s, c.d, tmp);
        double ph = c.h;
        c.x = tmp.x;
        c.z = tmp.z;
        double dh = wrapPi(tmp.h - ph);
        c.h = ph + dh * (1 - Math.exp(-dt * 12));
        c.yaw = dh / Math.max(dt, 1e-4);
        c.idx = tmp.i;
        core.rideHeight(c, dt);
        c.xmode = false;
        c.otActive = false;
        c.aero += (0 - c.aero) * Math.min(1, dt * 5);
        adv(k, prevSv);
        c = cars[k];
        if (rem < 0.4 && c.v < 1.2 && Math.abs(c.d - c.col) < 0.6) {
            formPark(c);
            return;
        }
        if (rem < FORM_APP && c.v < 0.3) {
            c.fStuck += dt;
            if (c.fStuck > 20) formGlideHome(c);
        } else c.fStuck = 0;
    }

    /** 停在格子正中央、車頭朝發車格方向。 */
    public void formPark(CarState c) {
        c.fParked = true;
        c.gOn = false;
        c.v = 0;
        c.dv = 0;
        c.dvel = 0;
        c.yaw = 0;
        formPlace(c, c.fTarget, c.col, true);
    }

    public void formPlace(CarState c, double p, double d, boolean square) {
        c.laps = Math.floor(p / tr.tl);
        c.s = p - c.laps * tr.tl;
        c.d = d;
        tr.at(c.s, c.d, tmp);
        c.x = tmp.x;
        c.z = tmp.z;
        if (square) c.h = tmp.h;
        c.idx = tmp.i;
        if (c.me) core.locate(c);
        core.rideHeight(c, 0);
    }

    /** 停好的車被推離格子：慢慢移回。 */
    void formHold(CarState c, double dt) {
        c.v = 0;
        c.dvel = 0;
        double p = progress(c), dp = c.fTarget - p, dd = c.col - c.d;
        if (Math.abs(dp) > 0.03 || Math.abs(dd) > 0.03) {
            double k = Math.min(1, 1.2 * dt / Math.max(1e-6, JsMath.hypot(dp, dd)));
            formPlace(c, p + dp * k, c.d + dd * k, false);
            double dh = wrapPi(tr.at(c.s, c.d, tmp).h - c.h);
            c.h += dh * Math.min(1, dt * 4);
        } else c.h = tr.at(c.s, c.d, tmp).h;
    }

    public void formGlideTo(CarState c, double sp, double... pd) {
        c.gOn = true;
        c.gK = 0;
        c.gN = pd.length / 2;
        c.gSp = sp;
        c.gP0 = pd[0];
        c.gD0 = pd[1];
        if (pd.length > 2) {
            c.gP1 = pd[2];
            c.gD1 = pd[3];
        }
        if (pd.length > 4) {
            c.gP2 = pd[4];
            c.gD2 = pd[5];
        }
        c.fParked = false;
    }

    public void formGlideHome(CarState c) {
        double p = progress(c);
        boolean far = Math.abs(c.fTarget - p) > 8;
        if (far) formGlideTo(c, 5, p, 0, c.fTarget, 0, c.fTarget, c.col);
        else formGlideTo(c, 2.5, c.fTarget, c.col);
    }

    void formGlide(CarState c, double dt) {
        double step = c.gSp * dt, p = progress(c), d = c.d;
        while (step > 1e-6 && c.gK < c.gN) {
            double tp = c.gK == 0 ? c.gP0 : c.gK == 1 ? c.gP1 : c.gP2, td = c.gK == 0 ? c.gD0 : c.gK == 1 ? c.gD1 : c.gD2;
            double dp = tp - p, dd = td - d, l = JsMath.hypot(dp, dd);
            if (l <= step) {
                p = tp;
                d = td;
                step -= l;
                c.gK++;
            } else {
                p += dp * step / l;
                d += dd * step / l;
                step = 0;
            }
        }
        double ph = c.h;
        formPlace(c, p, d, false);
        double dh = wrapPi(tmp.h - ph);
        c.h = ph + dh * Math.min(1, dt * 6);
        c.v = 0;
        c.dvel = 0;
        c.yaw = 0;
        if (c.me) {
            c.steer = 0;
            c.gear = 1;
            c.rpm = 4000;
        }
        if (c.gK >= c.gN) formPark(c);
    }

    public void formCool(CarState c, double dt) {
        if (c.tyComp >= 0) {
            c.tyT0 -= dt * 0.003 * (c.tyT0 - 40);
            c.tyT1 -= dt * 0.003 * (c.tyT1 - 40);
            c.tyT2 -= dt * 0.003 * (c.tyT2 - 40);
            c.tyT3 -= dt * 0.003 * (c.tyT3 - 40);
        }
        if (!Double.isNaN(c.bT)) c.bT -= dt * 0.012 * (c.bT - 35) * 0.4;
    }

    /** 玩家的車在格內（停好、或正由電腦移進格內）：處理了就回傳 true（原 js/formation.js formPlayerHold 的前兩段）。 */
    public boolean formPlayerHold(int k, double dt) {
        CarState c = cars[k];
        if (c.gOn) {
            formGlide(c, dt);
            formCool(c, dt);
            return true;
        }
        if (c.fParked) {
            formHold(c, dt);
            c.steer = 0;
            c.gear = 1;
            c.rpm = 4000;
            c.lrpm = 4000;
            formCool(c, dt);
            return true;
        }
        return false;
    }

    /** 電腦帶跑玩家的車：速度同電腦車，沿暖胎圈路線純追蹤轉向；結果寫進 uThr、uBrk、steer、faThr。 */
    public void formDrive(int k, double dt) {
        CarState c = cars[k];
        double v = c.v, rem = formRem(c), vt = formTarget(c), e = vt - v;
        double thr = e > 0.3 ? clamp(e * 0.25, 0.12, 0.85) : 0, brk = e < -0.3 ? clamp(-e * 0.2, 0.08, 1) : 0;
        if (vt < 0.05 && v < 0.6) {
            thr = 0;
            brk = 0;
        }
        double Ld = clamp(Math.abs(v) * 0.55, 4, 24), sa = c.s + Ld;
        tr.at(sa, formLineD(c, rem - Ld, sa, false), tmp2);
        double a = wrapPi(Math.atan2(tmp2.x - c.x, tmp2.z - c.z) - c.h);
        double kap = 2 * Math.sin(a) / Ld, steerMax = 0.34 * or(c.steerA, 1) / (1 + Math.abs(v) / 24);
        c.steer = clamp(Math.atan(kap * Phy.WB) / steerMax, -1, 1);
        c.faThr = thr;
        c.uThr = thr;
        c.uBrk = brk;
    }
}
