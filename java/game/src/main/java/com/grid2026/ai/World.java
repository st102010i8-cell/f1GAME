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
import com.grid2026.car.Team;
import com.grid2026.race.Sky;
import com.grid2026.track.TrackData;
import com.grid2026.tyre.Tyres;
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
    /** 3.5.1：並排時車身之間最少留的橫向空隙（m）與開始留意旁邊的車的縱向距離（車長以外，m）。 */
    private static final double SIDE_GAP = 0.5, SIDE_LON = 1.5;
    /** 3.5.1：需要停止橫移時的最大減速（m/s²），與目標速度修正的比例（見 {@link #paceK}）。 */
    private static final double LAT_A = 60, PACE_B = 0.58;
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

    /** 兩台車碰在一起的每一步（race/Rules 判斷是誰撞誰）：push = a 被推往賽道的哪一側（左正，前後追撞是 0）、va／vb = a、b 往對方靠近的速度。 */
    public interface Bumps {
        void hit(int a, int b, double push, double va, double vb);
    }

    public Bumps bumps;
    /** 在界線外超了車、要讓回去的電腦車：讓給哪一台（-1 = 沒有）。 */
    public int[] yieldTo = new int[0];

    // ---- 賽道上的線（開賽時由 JS 傳入，見 corebridge.js coreWorldSync） ----
    public double[] line = new double[0], ks = new double[0], gr = new double[0], fp = new double[0];
    public double[][] prof = new double[0][];

    // ---- 環境（每一步由 JS 傳入） ----
    public double raceT, simT, t1s, formT, otdet = -1;
    public boolean modeRace, live, formOn, tut, aiPhys;
    /** 世界事件（{@link #WEV_BUZZ}）。 */
    public int ev;

    // ---- 電腦車進站（4.0.0-alpha.75，生涯：每台車至少進站一次） ----
    /** 每台電腦車在第幾圈（從 0 起算）的圈末進站；-1 = 不進站或已經進過。 */
    public int[] pitLap = new int[0];
    /** 每台電腦車之後還要在第幾圈進站（依序）。 */
    private int[][] pitMore = new int[0][];
    /** 每台車停在維修位多久才走（秒）。 */
    private double[] pitDwell = new double[0];
    /** 進站路線：快車道與維修位的橫向位置（往維修道那一側為正；由 Race 寫入）。 */
    public double pitFast, pitMid;
    /** 進站前多遠開始往維修道那一側靠（公尺）、進入維修道後的速度（m/s）。 */
    private static final double PIT_APP = 260, PIT_V = 21.8;

    /** 排進站的圈：第 2 圈到倒數第 2 圈之間平均分散，同隊兩台錯開；早晚由亂數種子決定。 */
    public void planPits(int laps, int stops, double seed) {
        pitLap = new int[n];
        pitMore = new int[n][];
        pitDwell = new double[n];
        java.util.Arrays.fill(pitLap, -1);
        if (!tr.hasPit || laps < 3 || stops <= 0) return;
        int span = laps - 2; // 第一圈與最後一圈不進站
        int[] seen = new int[tr.pitBoxes.length];
        for (int k = 0; k < n; k++) {
            CarState c = cars[k];
            prnd[0] = Rng.seed(seed, 5000 + k);
            double u = Rng.next(prnd, 0);
            pitDwell[k] = 2.3 + 1.4 * Rng.next(prnd, 0);
            int mate = seen[c.ti]++;
            if (c.me) continue;
            // 整場平均分成幾段，每段進站一次；同隊一台在這一段的前半、一台在後半
            int m = Math.min(stops, span);
            pitMore[k] = new int[m];
            for (int i = 0; i < m; i++) {
                int a = span * i / m, w = span * (i + 1) / m - a;
                pitMore[k][i] = 1 + a + (int) Math.min(w - 1, Math.floor((mate + u) / 2 * w));
            }
            pitLap[k] = pitMore[k][0];
        }
    }

    private final double[] prnd = new double[1];

    // ---- 比賽中變天（4.0.0-alpha.110）：每台車自己的輪胎與速度曲線，電腦車自己決定何時進站 ----
    /** 這一場的天氣；null = 不會變。 */
    public Sky sky;
    /** 玩家的車磨耗倍率（電腦車的雨胎用同樣的倍率估）。 */
    public double skyWear = 1;
    private int raceLaps;
    /** 每台車：輪胎（1 乾胎、3、4 雨胎）、進站要換的、雨胎磨耗、路面抓地倍率、判斷的準度。 */
    private int[] wxTyre = new int[0], wxNext, wxStops;
    private double[] wxWear, wxK, wxSure;
    /** 每台車看得到幾秒內的路面變化、換上去的輪胎幾秒內會比較快才進站（負的 = 已經比較快一陣子才進）；4.0.0-alpha.115。 */
    private double[] wxSee, wxEager;
    private boolean[] wxSaw;
    private double[][] wxProf;
    /** 抓地倍率 .5、.6 … 1 時每個車隊的速度曲線，與跑一圈的秒數（只算第一個車隊）。 */
    private double[][][] knot;
    private double[] knotLap;
    private static final int KN = 6;
    private static final double K0 = .5, KD = .1;
    /** 進站大約多花幾秒；生涯規定的進站反正要進，只差時機。安全車期間大家都慢，損失比較少。 */
    private static final double PIT_COST = 24, PIT_SC = 13, PIT_OWED = 4;
    /** 雨胎每秒的磨耗（磨耗 1 倍、一般正賽）：半雨胎在乾路面大約 4 分鐘就磨掉六成。 */
    private static final double WX_WEAR = .00046;

    /** 開賽時（{@link #planPits} 之後）。 */
    public void skyStart(int laps, double seed) {
        wxProf = null;
        raceLaps = laps;
        if (sky == null) return;
        if (knot == null) {
            double[][] p0 = prof;
            knot = new double[KN][Team.ALL.length][];
            knotLap = new double[KN];
            for (int q = 0; q < KN; q++) {
                for (int t = 0; t < Team.ALL.length; t++) knot[q][t] = RacingLine.profile(tr, ks, gr, Team.ALL[t].grip * (K0 + KD * q), Team.ALL[t].power);
                prof = knot[q];
                knotLap[q] = lapEst(0, 1);
            }
            prof = p0;
        }
        wxTyre = new int[n];
        wxNext = new int[n];
        wxStops = new int[n];
        wxWear = new double[n];
        wxK = new double[n];
        wxSure = new double[n];
        wxSee = new double[n];
        wxEager = new double[n];
        wxSaw = new boolean[n];
        wxProf = new double[n][tr.n];
        for (int k = 0; k < n; k++) {
            prnd[0] = Rng.seed(seed, 6000 + k);
            wxSure[k] = .7 + .6 * Rng.next(prnd, 0);
            wxSee[k] = 25 + 115 * Rng.next(prnd, 0);
            wxEager[k] = -30 + 85 * Rng.next(prnd, 0);
            if (pitDwell[k] == 0) pitDwell[k] = 2.3 + 1.4 * Rng.next(prnd, 0);
            if (pitMore[k] == null) pitMore[k] = new int[0];
            wxTyre[k] = wxNext[k] = Phy.bestRoad(sky.wet(0));
            if (!cars[k].me) cars[k].tyComp = Tyres.ai(wxTyre[k]);
            wxGrip(k);
        }
    }

    /** 第 k 台車的速度曲線：變天的比賽每台不同，平常是車隊的。 */
    public double[] profOf(int k) {
        return wxProf != null && k >= 0 && k < wxProf.length ? wxProf[k] : prof[cars[k].ti];
    }

    /** 第 k 台車的輪胎在目前路面上的抓地倍率。 */
    public double skyK(int k) {
        return wxProf != null && k >= 0 && k < wxK.length ? wxK[k] : 1;
    }

    private static double knotAt(double g) {
        return clamp((g - K0) / KD, 0, KN - 1.0001);
    }

    /** 抓地倍率 g 時一圈幾秒。 */
    private double skyLap(double g) {
        double q = knotAt(g);
        int i = (int) q;
        return knotLap[i] + (knotLap[i + 1] - knotLap[i]) * (q - i);
    }

    /** 重算第 k 台車的抓地與速度曲線。 */
    private void wxGrip(int k) {
        CarState c = cars[k];
        int ty = c.me ? c.tyComp < Tyres.RAIN ? 1 : c.tyComp : wxTyre[k];
        double g = Phy.roadGrip(ty, sky.wet(raceT)) * (c.me ? 1 : Phy.tyWearF(wxWear[k])), q = knotAt(g);
        wxK[k] = g;
        int i = (int) q;
        double f = q - i;
        double[] a = knot[i][c.ti], b = knot[i + 1][c.ti], o = wxProf[k];
        for (int x = 0; x < o.length; x++) o[x] = a[x] + (b[x] - a[x]) * f;
        if (!c.me) c.teamGrip = Team.ALL[c.ti].grip * g;
    }

    /** 換成 to 那種新胎，比起繼續用現在的，剩下的比賽大約快幾秒（不含進站的時間）。每台車只看得到 wxSee 秒內的變化，之後當成不變。 */
    private double wxGain(int k, int to, double left) {
        double w0 = wxWear[k], w1 = 0, sum = 0, dt = Math.max(1, left / 24);
        for (double t = 0; t < left; t += dt) {
            double w = sky.wet(raceT + Math.min(wxSee[k], t + dt / 2));
            sum += (skyLap(Phy.roadGrip(wxTyre[k], w) * Phy.tyWearF(w0)) / skyLap(Phy.roadGrip(to, w) * Phy.tyWearF(w1)) - 1) * dt;
            w0 = Math.min(1, w0 + wxRate(wxTyre[k], w) * dt);
            w1 = Math.min(1, w1 + wxRate(to, w) * dt);
        }
        return sum;
    }

    private double wxRate(int ty, double w) {
        return ty < Tyres.RAIN ? 0 : Phy.roadWear(ty, w) * skyWear * WX_WEAR;
    }

    /** 快到維修道入口時決定這一圈要不要進站換胎。 */
    private void wxDecide(int k, CarState c) {
        int left = raceLaps - (int) c.laps - 1;
        if (left < 1 || !tr.hasPit) return;
        double sec = left * skyLap(wxK[k]), best = 0;
        int to = wxTyre[k];
        for (int ty : new int[] {1, 3, 4}) {
            double g = wxGain(k, ty, sec);
            if (g > best + .5) {
                best = g;
                to = ty;
            }
        }
        boolean owed = pitLap[k] >= 0;
        if (pitLap[k] == c.laps) {
            wxNext[k] = to;
            // 這一圈排好要進站，但馬上要變天：等一圈再換，不要換了又要再進來
            if (left > 2 && Phy.bestRoad(sky.wet(raceT + 100)) != Phy.bestRoad(sky.wet(raceT + 25))) pitLap[k]++;
            return;
        }
        if (to == wxTyre[k] || best * wxSure[k] < (owed ? PIT_OWED : sc.on() ? PIT_SC : PIT_COST)) return;
        // 什麼時候進站每台不同：有的搶先換，有的等新胎真的比較快才換；只剩兩圈時不等，再等就來不及賺回來
        double w = sky.wet(Math.max(0, raceT + wxEager[k]));
        if (left > 2 && Phy.roadGrip(to, w) < Phy.roadGrip(wxTyre[k], w) * Phy.tyWearF(wxWear[k])) return;
        wxNext[k] = to;
        pitLap[k] = (int) c.laps; // 規定的進站就用這一次；沒有規定的是多進一次
    }

    /** 變天的比賽每一步（暖胎圈以外）。 */
    private void skyStep(double dt) {
        if (wxProf == null) return;
        int tick = (int) (raceT * 120);
        for (int k = 0; k < n; k++) {
            CarState c = cars[k];
            if (!c.me && raceT > 0) {
                wxWear[k] = Math.min(1, wxWear[k] + wxRate(wxTyre[k], sky.wet(raceT)) * Math.min(1, c.v / 40) * dt);
                boolean near = tr.tl - tr.pitRel(c.s) < PIT_APP + 260;
                if (near && !wxSaw[k] && !sc.out(k) && c.ap == 0 && !c.finished && c.laps >= 0) wxDecide(k, c);
                wxSaw[k] = near;
            }
            if ((tick + k * 5) % 60 == 0) wxGrip(k);
        }
    }

    /** 換好胎。 */
    private void wxNew(int k, CarState c) {
        if (wxProf == null) return;
        wxTyre[k] = wxNext[k];
        wxWear[k] = 0;
        c.tyComp = Tyres.ai(wxTyre[k]);
        wxGrip(k);
    }

    /** 這台車在維修道的路線上：離入口 rr 公尺的橫向位置（往維修道那一側為正）。 */
    private double pitPath(CarState c, double rr, double rb) {
        double T = tr.pitT, E = tr.pitLen;
        if (rr < T) return lerp(c.apIn, pitFast, formSmooth((rr - c.apR0) / Math.max(8, T - c.apR0)));
        if (rr < rb - 28) return pitFast;
        if (rr < rb - 6) return lerp(pitFast, pitMid, formSmooth((rr - (rb - 28)) / 22));
        if (rr < rb) return pitMid;
        if (rr < rb + 24) return lerp(pitMid, pitFast, formSmooth((rr - rb) / 24));
        if (rr < E - T) return pitFast;
        return lerp(pitFast, tr.hwAt(c.s) - 2.2, formSmooth((rr - (E - T)) / T));
    }

    /** 維修道裡前方最近的車（同一條路線上、或停在同一個維修位）限制的車速；沒有時是無限大。玩家的自動進站也用。 */
    public double pitFollow(CarState c) {
        double rr = tr.pitRel(c.s), vt = Double.POSITIVE_INFINITY;
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || o.ap == 0 && !o.inPit) continue;
            double g = tr.pitRel(o.s) - rr;
            if (g <= 0 || g > 60 || g == 0) continue;
            boolean box = o.ti == c.ti && c.ap == 1 && o.ap == 1;
            if (Math.abs(o.d - c.d) > CAR_W + 0.3 && !box) continue;
            vt = Math.min(vt, Math.max(0, Math.min(o.v + (g - CAR_L - 3) * 0.8, Math.sqrt(2 * 6 * Math.max(0, g - CAR_L - 1.5)))));
        }
        return vt;
    }

    /** 快車道後方有車靠近：先別出維修位。 */
    private boolean pitBusy(CarState c) {
        double rr = tr.pitRel(c.s);
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || o.ap == 0 && !o.inPit || o.v < 5) continue;
            double g = rr - tr.pitRel(o.s);
            if (g > -CAR_L && g < 26 && Math.abs(o.d * tr.pitSide - pitFast) < 1.2) return true;
        }
        return false;
    }

    /** 這一圈要進站，而且已經接近入口。 */
    private boolean pitComing(int k, CarState c) {
        return live && !formOn && k < pitLap.length && pitLap[k] >= 0 && c.laps == pitLap[k] && !c.finished && tr.pitRel(c.s) > tr.tl - PIT_APP;
    }

    /** 電腦車在維修道裡的一步：進站、停在自己的維修位、出站。傳回 false = 沒有進站，照常跑。 */
    private boolean pitDrive(int k, double dt) {
        CarState c = cars[k];
        double rr = tr.pitRel(c.s), prevSv = c.s, prevD = c.d;
        if (c.ap == 0) {
            if (k >= pitLap.length || pitLap[k] < 0 || c.laps != pitLap[k] || c.finished || rr > tr.pitT * 0.6) return false;
            c.ap = 1;
            c.apIn = c.d * tr.pitSide;
            c.apR0 = rr;
            c.pitT = 0;
            c.pitDone = false;
            c.lane = 0;
            c.laneT = 0;
            if (wxProf != null) c.pitTyre = wxNext[k];
        }
        double rb = tr.pitRel(tr.pitBoxes[c.ti]), T = tr.pitT, E = tr.pitLen;
        double vt = rr < T ? Math.sqrt(PIT_V * PIT_V + 2 * 11 * (T - rr)) : rr < E - T ? PIT_V : 45;
        vt = Math.min(vt, pitFollow(c));
        if (c.ap == 1) {
            vt = Math.min(vt, Math.sqrt(2 * 4.5 * Math.max(0, rb - rr)));
            if (rb - rr < 0.5) {
                vt = 0;
                c.v = 0;
                c.pitT += dt;
                if (c.pitT > pitDwell[k]) {
                    if (!c.pitDone) {
                        drv.newTyres(k);
                        wxNew(k, c);
                    }
                    c.pitDone = true;
                    if (!pitBusy(c) || c.pitT > pitDwell[k] + 4) {
                        c.ap = 2;
                        c.pitT = 0;
                        int now = pitLap[k];
                        pitLap[k] = -1;
                        if (wxProf != null) { // 變天時提早或延後的進站也算規定的一次：依次數往下排
                            int i = ++wxStops[k];
                            if (i < pitMore[k].length) pitLap[k] = Math.max(now + 1, pitMore[k][i]);
                            if (pitLap[k] > raceLaps - 2) pitLap[k] = Math.min(pitLap[k], Math.max(now + 1, raceLaps - 2));
                        } else
                            for (int i = pitMore[k].length - 1; i >= 0; i--) if (pitMore[k][i] > now) pitLap[k] = pitMore[k][i];
                    }
                }
            } else vt = Math.max(vt, Math.min(0.8, pitFollow(c)));
        }
        c.v = c.v < vt ? Math.min(vt, c.v + (rr > E - T ? 9 : 7) * dt) : Math.max(vt, c.v - 14 * dt);
        c.s = tr.wrapS(c.s + c.v * dt);
        rr = tr.pitRel(c.s);
        double want = tr.pitSide * pitPath(c, rr, rb);
        c.d = prevD + clamp(want - prevD, -6 * dt, 6 * dt);
        c.dv = 0;
        c.dT = c.d;
        c.dvel = (c.d - prevD) / dt;
        c.xmode = false;
        c.otActive = false;
        c.inPit = tr.inPit(c.s, c.d);
        c.pside = rr > T && rr < E - T ? 1 : 0;
        steerHead(c, dt);
        core.rideHeight(c, dt);
        c.aero += (0 - c.aero) * Math.min(1, dt * 5);
        c.idx = (int) (Math.floor(c.s / tr.ds) % tr.n);
        if (c.ap == 2 && rr >= E - 4) { // 回到賽道：先守在外側，再慢慢回賽車線
            c.ap = 0;
            c.inPit = false;
            c.pside = 0;
            offV[k] = 0;
            c.lane = c.d - lineAt(c.s);
            c.laneT = 2;
        }
        adv(k, prevSv);
        return true;
    }

    // ---- 走物理的電腦車用的設定（原 js/ai.js AI_PHYS_SET） ----
    public static final double AI_STEER_A = 1, AI_WEIGHT = 1, AI_DEAD = 10, AI_DF = 0, AI_RATIO = 1, AI_BIAS = 56, AI_CHARGE = 2, AI_MODE_KW = 220;

    private int[] byGp = new int[0];
    private double[] prevS = new double[0];
    private boolean[] queued = new boolean[0];
    /**
     * 3.5.1：每台電腦車相對於賽車線的橫向速度（m/s，換線、讓車、被推開都經過它，所以橫向移動是連續的），
     * 與失誤時允許超出路面的量（失誤結束後每秒收 1.5 公尺，不會一下子被拉回路面）。
     */
    private double[] offV = new double[0], allowV = new double[0], stopT = new double[0];
    /** 3.5.1：碰撞把電腦車推開的位移還有多少沒有畫出來（世界座標 m，約 0.1 秒內收掉）：碰撞計算不變，畫面上是滑開而不是跳一下。 */
    private double[] shX = new double[0], shZ = new double[0];
    /** {@link #paceK} 的結果，與它是哪一條賽車線算的。 */
    private double[] paceV = new double[0], paceRef;

    // ---- 3.5：電腦車手的個性與行為（見 {@link Drivers}） ----
    final Drivers drv = new Drivers(this);
    /** 安全車（alpha.100）。 */
    public final SafetyCar sc;

    /** 安全車出動時：本來就快要進站的電腦車提早進來（這時進站損失的時間少）。 */
    void pitUnderSc(int laps) {
        for (int k = 0; k < n && k < pitLap.length; k++) {
            CarState c = cars[k];
            if (c.me || k == sc.dead || pitLap[k] < 0 || c.inPit || c.ap != 0) continue;
            int now = (int) c.laps + (tr.tl - tr.pitRel(c.s) > PIT_APP + 250 ? 0 : 1);
            if (now < 1 || now >= pitLap[k] || pitLap[k] - now > Math.max(2, laps / 3) || k % 3 == 2) continue;
            for (int i = 0; i < pitMore[k].length; i++) if (pitMore[k][i] == pitLap[k]) pitMore[k][i] = now;
            pitLap[k] = now;
        }
    }

    /** 沿賽道移動的車：換成世界座標、車高（安全車與故障的車用）。 */
    void head(CarState c, double dt) {
        steerHead(c, dt);
    }

    void settle(int k, double dt) {
        CarState c = cars[k];
        offV[k] = 0;
        steerHead(c, dt);
        core.rideHeight(c, dt);
        c.aero += (0 - c.aero) * Math.min(1, dt * 5);
    }

    /** 開賽時（車放上發車格之後）：每台電腦車手的個性（難度 diff）。 */
    public void initDrivers(double diff) {
        drv.init(diff);
        java.util.Arrays.fill(offV, 0);
        java.util.Arrays.fill(allowV, 0);
        java.util.Arrays.fill(stopT, 0);
        java.util.Arrays.fill(shX, 0);
        java.util.Arrays.fill(shZ, 0);
    }

    /** 車隊 ti、速度倍率 skill 的電腦車在空的賽道上跑一圈大約幾秒（不含磨耗與失誤）：起跑位置依計時賽排位時用。 */
    public double lapEst(int ti, double skill) {
        return lapEst(ti, skill, tr.tl);
    }

    /** 同上，從起跑線跑到位置 s 的時間（排位賽的分段比較用）。 */
    public double lapEst(int ti, double skill, double s) {
        double[] P = prof[ti], K = paceK();
        double t = 0;
        for (int i = 0; i < tr.n && i * tr.ds < s; i++) t += tr.ds / (P[i] * K[i]);
        return t / skill;
    }

    /** 測試用：這場比賽的名次變動、超車、失誤、出賽道、碰撞等統計（JSON）。 */
    public String driverStats() {
        return drv.stats();
    }

    /** 給畫面用的提示：kind 0 = 鎖死冒煙（剩餘秒數）、1 = 甩尾（弧度，帶正負號）、2 = 被撞晃動（剩餘秒數）、3／4 = 被推開還沒畫出來的位移 x／z（m）。 */
    public double fx(int k, int kind) {
        if (kind >= 3) return k < 0 || k >= n || k >= shX.length ? 0 : kind == 3 ? shX[k] : shZ[k];
        if (!drv.ready() || k < 0 || k >= drv.n) return 0;
        return kind == 0 ? drv.fxLock[k] : kind == 1 ? drv.fxSlide[k] : drv.fxHit[k];
    }

    double trHw(double s) {
        return tr.hwAt(s);
    }

    public World(TrackData track, CarCore core) {
        this.tr = track;
        this.core = core;
        this.sc = new SafetyCar(this, core);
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
            offV = new double[count];
            allowV = new double[count];
            stopT = new double[count];
            shX = new double[count];
            shZ = new double[count];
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

    /**
     * 車 o 在賽道上比進度 pc 前面多少公尺（後面是負的）：不管差幾圈，只看實際的距離（4.0.0-alpha.54）。
     * 以前直接比進度，套圈時看不到前面慢一圈的車，會一路頂著它的車尾跑。
     */
    double near(CarState o, double pc) {
        double g = progress(o) - pc, TL = tr.tl;
        if (formOn || Math.abs(g) <= TL / 2) return g;
        return g - TL * Math.floor(g / TL + 0.5);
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

    /**
     * 玩家的尾流（0–1）：和電腦車同一套條件（{@link Drivers#tow}：直道上、離前車 5–35 公尺、越近越強），
     * 但玩家是自己轉方向盤，貼得更近時不會消失，橫向偏一點也是慢慢變弱。安全車出動時沒有。
     */
    public double towOf(int k) {
        CarState c = cars[k];
        if (formOn || sc.on() || c.inPit || c.v < 30 || Math.abs(tr.lerpS(ks, c.s)) > 1.0 / 500) return 0;
        double best = 0, pc = progress(c);
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (q == k || o.inPit || o.v < 30 || Math.abs(o.y - c.y) > 2.5) continue;
            double gap = near(o, pc) - CAR_L;
            if (gap < -CAR_L / 2 || gap > 35) continue;
            best = Math.max(best, Math.min(1, 1 - (gap - 5) / 30) * clamp((2.4 - Math.abs(o.d - c.d)) / 0.8, 0, 1));
        }
        return best;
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
        return holdColumn(c) ? c.col : lineAt(c.s);
    }

    /** 3.5.1：賽車線的橫向位置，取樣點之間用 Catmull-Rom 平滑內插（直線內插在急彎裡每過一個取樣點方向就折一下，車頭會抖）。 */
    double lineAt(double s) {
        int N = tr.n;
        double f = tr.wrapS(s) / tr.ds, fl = Math.floor(f), t = f - fl;
        int i = ((int) fl) % N;
        double a = line[(i - 1 + N) % N], b = line[i], c = line[(i + 1) % N], d = line[(i + 2) % N];
        return b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }

    // ================= 電腦車：沿賽道移動（原版模型，原 js/ai.js updateAI） =================
    public void updateAI(int k, double dt) {
        CarState c = cars[k];
        if (sc.deadStep(k, dt)) return;
        if (pitDrive(k, dt)) return;
        boolean toPit = pitComing(k, c);
        double[] P = profOf(k), K = paceK();
        double prevSv = c.s, prevD = c.d;
        boolean racing = raceT > or(c.react, 0);
        int N = tr.n;
        double DS = tr.ds;
        int i = (int) (Math.floor(c.s / DS) % N);
        int look = (int) ((i + jsRound(Math.max(c.v, 10) * 0.25 / DS)) % N);
        boolean hold = holdColumn(c);
        double base = hold ? c.col : lineAt(c.s);
        double pc = progress(c), lookD = Math.max(FOL_LOOK, c.v * 0.6 + 10), dPlan = Double.isNaN(c.dT) ? c.d : c.dT;
        // 3.5：煞車點早晚（晚煞車的看比較後面的目標速度、煞得比較用力）、輪胎磨耗、失誤
        double ksH = tr.lerpS(ks, c.s), vNext = P[look] * K[look] * c.skill;
        double sB = tr.wrapS(c.s - drv.brakeShift(k));
        double target = Math.min(tr.lerpS(P, sB) * tr.lerpS(K, sB), P[look] * K[look]) * c.skill * drv.wearK(k);
        if (racing && !sc.on()) target *= drv.mistake(k, c, vNext, ksH, pc, dt);
        int zi = tr.zoneAt(c.s);
        c.xmode = zi >= 0 && c.v > 30;
        int fo = -1;
        double fg = Double.POSITIVE_INFINITY, lnC = lineAt(c.s);
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = near(o, pc);
            if (g <= 0 || g > lookD + CAR_L || g >= fg) continue;
            // 3.5.1：彎道裡前車的橫向位置本來就不同，另外比較兩台車各自離賽車線的偏移（是不是走在同一條路線上）
            double lnO = lineAt(o.s);
            if (Math.abs(o.d - c.d) < CAR_W + 0.4 || (!hold && Math.abs(o.d - lnO - (c.d - lnC)) < CAR_W + 0.2) || (g < CAR_L + 12 && Math.abs(o.d - dPlan) < CAR_W + 0.4)) {
                fg = g;
                fo = q;
            }
        }
        // 尾流、OT（追擊或防守時用）
        target *= drv.tow(k, c, fo, fg - CAR_L, ksH);
        boolean attacking = drv.ready() && drv.atk[k] >= 0 || fo >= 0 && fg - CAR_L < Math.max(8, c.v);
        boolean defending = !sc.on() && drv.defend(k, c, base, pc, ksH, tr.hwAt(c.s));
        c.otActive = !sc.on() && c.otAvail && zi >= 0 && drv.useOT(k, attacking, defending);
        if (c.otActive) target *= 1.015;
        if (k < yieldTo.length && yieldTo[k] >= 0) target = Math.min(target, Math.max(10, cars[yieldTo[k]].v - 6)); // 4.0.0-alpha.6：把位置讓回去
        if (toPit) target = Math.min(target, Math.sqrt(PIT_V * PIT_V + 2 * 11 * (tr.tl - tr.pitRel(c.s) + tr.pitT)));
        target = Math.min(target, sc.cap(k)); // 安全車：全場減速、排隊
        double want = target;
        // 前車停在路上、自己也停在它後面：停著時沒辦法往旁邊移，會一直卡住。停 1 秒後慢慢往空的那一側移，旁邊剛好過得去就慢慢開過去
        if (!racing || !(raceT > 8) || fo < 0 || cars[fo].v >= 3) stopT[k] = 0;
        else if (c.v < 3) stopT[k] += dt;
        boolean around = stopT[k] > 1, squeeze = around && Math.abs(cars[fo].d - c.d) > CAR_W + 0.05;
        if (squeeze) target = Math.min(target, 5);
        else if (fo >= 0) {
            CarState o = cars[fo];
            double gap = fg - CAR_L, safe = FOL_G0 + FOL_T * c.v, vAllow = Math.max(0, o.v + (gap - safe) * 1.5);
            if (vAllow < target) target = vAllow;
            if (gap < 1) c.v = Math.min(c.v, Math.max(0, o.v - (1 - gap) * 2));
        }
        if (!toPit && (!sc.on() || sc.mayPass(k, fo))) pullOut(c, fo, fg, want, racing, hold, base, pc);
        if (!around) target = Math.min(target, drv.abortCheck(k, c, vNext, pc)); // 煞車點前還沒並排：放棄超車
        else if (!squeeze && c.laneT > 0 && fg - CAR_L > 0.8) target = Math.max(target, Math.min(want, 1.5));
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
        // 3.5.1：車速是車子實際走的路：沿賽道的分量 ÷ 這個橫向位置的弧長比例（彎道內側短、外側長）
        double rel = Math.atan2(c.dvel, Math.max(c.v, 3)), base0 = base;
        tr.at(c.s - 2, c.d, tmp);
        double gx = tmp.x, gz = tmp.z;
        tr.at(c.s + 2, c.d, tmp);
        double scale = clamp(JsMath.hypot(tmp.x - gx, tmp.z - gz) / 4, 0.5, 1.8);
        c.s = tr.wrapS(c.s + c.v * Math.cos(rel) / scale * dt);
        double hwd = tr.hwAt(c.s), al = drv.offAllow(k);
        allowV[k] = al > allowV[k] ? al : Math.max(al, allowV[k] - 1.5 * dt);
        double allow = allowV[k];
        boolean holdNow = holdColumn(c);
        if (holdNow != hold) base0 = lineAt(prevSv);
        double base1 = holdNow ? c.col : lineAt(c.s);
        // 3.5：每台車的過彎線有一點不一樣；失誤時往外側跑寬（最多兩輪壓出路面）
        double dT = (holdNow ? c.col : lineAt(c.s) + drv.lineVar(k, c, ksH) + drv.misOff(k)) + c.lane;
        if (toPit) dT = tr.pitSide * (hwd - 1.8); // 要進站：靠到維修道那一側
        if (startPhase(c) && racing && !holdNow && blockedAcross(c, dT, pc)) dT = c.d;
        dT = keepClear(c, dT, pc, dt);
        dT = clamp(dT, -(hwd - 1.1 + allow), hwd - 1.1 + allow);
        c.dT = dT;
        // 3.5.1：賽車線本身直接跟著走（不落後），只有「離賽車線的距離」用臨界阻尼的彈簧慢慢移到目標（換線、讓車、個人走線）
        double off = prevD - base0, offT = dT - base1, om = 2.2 * Math.max(Math.min(1, c.v / 14), around ? 0.4 : 0);
        double acc = clamp(om * om * (offT - off) - 2 * om * offV[k], -6, 6);
        offV[k] = clamp(offV[k] + acc * dt, -3.5, 3.5);
        creep = around && c.v < 3;
        c.d = sideLimit(c, prevD, base1 + off + offV[k] * dt, hwd - 0.9 + allow, pc, dt);
        offV[k] = clamp((c.d - base1 - off) / dt, -3.5, 3.5); // 被旁邊的車擋住時記下實際的橫向速度，放開後接著走，不會突然彈開
        if (truthy(c.dv)) {
            c.d += c.dv * dt;
            c.dv *= Math.exp(-dt * 5);
            if (Math.abs(c.dv) < 0.02) c.dv = 0;
        }
        c.d = clamp(c.d, -(hwd - 0.8 + allow), hwd - 0.8 + allow);
        c.dvel = (c.d - prevD) / dt;
        steerHead(c, dt);
        core.rideHeight(c, dt);
        c.aero += ((c.xmode ? 1 : 0) - c.aero) * Math.min(1, dt * 5);
        c.idx = i;
        adv(k, prevSv);
    }

    /**
     * 3.5.1：目標速度的修正，讓圈速（難度）和 3.5.0 一樣。3.5.0 以前電腦車的位置是「車速 × 時間」直接加在中心線上，在彎道內側實際上比車速慢；
     * 現在車速就是實際速度，不修正的話每圈會快 1–3.5%。修正量依「賽車線走一公尺中心線，實際走幾公尺」計算；3.5.0 的車沒有真的走在賽車線上
     * （落後約 4 公尺），所以只套用 {@link #PACE_B} 的比例：18 條賽道單獨跑圈與 3.5.0 的差距都在 1% 以內（難度 0.88、0.975、1.02）。
     */
    private double[] paceK() {
        if (paceRef == line) return paceV;
        paceRef = line;
        int N = tr.n;
        double[] v = new double[N];
        double f = trackK(tr.def != null ? tr.def.id : "");
        for (int i = 0; i < N; i++) {
            int a = (i - 1 + N) % N, b = (i + 1) % N;
            tr.at(a * tr.ds, line[a], tmp2);
            double ax = tmp2.x, az = tmp2.z;
            tr.at(b * tr.ds, line[b], tmp2);
            v[i] = f * (1 + PACE_B * (clamp(JsMath.hypot(tmp2.x - ax, tmp2.z - az) / (2 * tr.ds), 0.5, 1.8) - 1));
        }
        return paceV = v;
    }

    /**
     * 4.0.0-alpha.97：速度曲線假設的過彎半徑在這幾條賽道偏小（路寬、連續彎或直角彎多），電腦車比同樣的車慢約 4%；
     * 其他賽道都在 3% 以內。只調電腦車，玩家的賽車線顏色與煞車提示不變。
     */
    private static double trackK(String id) {
        return "gb-1948".equals(id) || "az-2016".equals(id) || "us-2012".equals(id) ? 1.06 : 1;
    }

    /**
     * 3.5.1：把 (s, d) 換成世界座標，車頭朝實際行進的方向（賽道方向加上橫向移動的角度，低速時收掉）；
     * yaw 是真的偏航角速度（這一步轉了多少），畫面用它算前輪轉角與側傾。
     */
    private void steerHead(CarState c, double dt) {
        tr.at(c.s, c.d, tmp);
        c.x = tmp.x;
        c.z = tmp.z;
        c.idx = tmp.i;
        double ph = c.h, h = tmp.h + Math.atan2(c.dvel, Math.max(c.v, 3)) * Math.min(1, c.v / 8);
        double dh = wrapPi(h - ph) * (1 - Math.exp(-dt * 30));
        c.h = ph + dh;
        c.yaw += (dh / Math.max(dt, 1e-4) - c.yaw) * Math.min(1, dt * 15);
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
            double g = near(o, pc);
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
            double g = near(o, pc);
            if (g > -(CAR_L + 2) && g < CAR_L + 4 + 0.3 * c.v && o.d > lo && o.d < hi) return true;
        }
        return false;
    }

    /** 不往旁邊的車轉過去（目標保持一個車寬加 0.6 公尺）；被撞開後一陣子不往撞到的車那邊回去。 */
    private double keepClear(CarState c, double dT, double pc, double dt) {
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = near(o, pc);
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

    /** 這台車正停在別的車後面、準備繞過去（{@link #stopT}）。 */
    private boolean creep;

    /**
     * 3.5.1：這一步橫向最多可以移到哪裡（從 d0 往 d1）。並排（或車頭剛到旁邊那台車的車尾）時，離旁邊的車越近、靠過去的速度越慢，
     * 剩 SIDE_GAP 時不再靠近，已經太近時慢慢讓開；離路邊（edge）也一樣。賽車線在彎道裡往旁邊移時，兩台車會一起移，不會擠在一起。
     * 需要停下來時，橫向速度每秒最多減 LAT_A，不會一步之內突然停住。
     */
    private double sideLimit(CarState c, double d0, double d1, double edge, double pc, double dt) {
        for (int e = -1; e <= 1; e += 2) d1 = approach(d0, d1, e, edge - e * d0, 8, 3, c.dvel, dt);
        for (int q = 0; q < n; q++) {
            CarState o = cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = Math.abs(near(o, pc)), od = o.d - d0;
            if (g > CAR_L + SIDE_LON || (g > CAR_L - 0.5 && Math.abs(od) < CAR_W * 0.8)) continue; // 正前方、正後方的車由跟車處理
            if (creep && g > CAR_L + 0.3) continue; // 停在它後面、正要從後面橫移到另一側：還沒並排
            d1 = approach(d0, d1, od < 0 ? -1 : 1, Math.abs(od) - CAR_W - SIDE_GAP, 5, 1.5, c.dvel, dt);
        }
        return d1;
    }

    /** 往 sd 那一側還剩 free 公尺：靠近的速度最多 free × rate，已經超過時以最多 back m/s 退回。 */
    private static double approach(double d0, double d1, double sd, double free, double rate, double back, double v, double dt) {
        double most = free > 0 ? free * (1 - Math.exp(-dt * rate)) : Math.max(free * 4, -back) * dt;
        most = Math.max(most, (sd * v - LAT_A * dt) * dt);
        return sd * (d1 - d0) > most ? d0 + sd * most : d1;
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
            double g = near(o, pc);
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
        sc.step(dt);
        double sh = Math.exp(-dt * 14);
        for (int k = 0; k < n; k++) {
            queued[k] = false;
            shX[k] *= sh;
            shZ[k] *= sh;
        }
        boolean any = false;
        if (!formOn) skyStep(dt);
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

    /** 碰撞用的方向：走物理的車是車頭方向；沿賽道移動的車是賽道方向（3.5.1 起車頭含橫向移動的角度，不能再當成賽道方向）。 */
    private double frameH(CarState c) {
        return phys(c) ? c.h : tr.at(c.s, c.d, tmp2).h;
    }

    void carVel(CarState c) {
        double fh = frameH(c), f = Math.sin(fh), g = Math.cos(fh), l = phys(c) ? 0 : or(c.dvel, 0);
        double v = phys(c) ? c.v : c.v * Math.cos(Math.atan2(l, Math.max(c.v, 3)));
        cvx = v * f + l * g;
        cvz = v * g - l * f;
    }

    void addVel(CarState c, double jx, double jz) {
        double fh = frameH(c), f = Math.sin(fh), g = Math.cos(fh), lon = jx * f + jz * g, lat = jx * g - jz * f;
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
            double fh = frameH(c), f = Math.sin(fh), g = Math.cos(fh), hw = Math.max(tr.hwAt(c.s) - 0.9, Math.abs(c.d)); // 已經在外面的車（失誤、讓車）不會被一下子拉回來
            c.s = tr.wrapS(c.s + mx * f + mz * g);
            c.d = clamp(c.d + mx * g - mz * f, -hw, hw);
            tr.at(c.s, c.d, tmp);
            shX[k] = clamp(shX[k] + tmp.x - c.x, -1.5, 1.5);
            shZ[k] = clamp(shZ[k] + tmp.z - c.z, -1.5, 1.5);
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
                blame(a, b, nx, nz);
                unClose(a, b, nx, nz, vn);
            }
        }
    }

    /** 車子相對賽道方向的橫向速度（左正）。 */
    private double latV(CarState c) {
        return phys(c) ? c.v * Math.sin(wrapPi(c.h - tr.at(c.s, c.d, tmp2).h)) : or(c.dvel, 0);
    }

    /**
     * 4.0.0-alpha.6：兩台車（a → b 的方向 nx, nz）是誰往誰靠近。並排時比較兩台車橫向靠近對方的速度；前後追撞算後車的，
     * 除非前車正在橫切到後車面前。
     */
    private void blame(int a, int b, double nx, double nz) {
        if (bumps == null || !modeRace || formOn) return;
        CarState A = cars[a], B = cars[b];
        double la = latV(A), lb = latV(B), sd = B.d >= A.d ? 1 : -1;
        int r = rearOf(a, b, nx, nz);
        if (r < 0) {
            bumps.hit(a, b, -sd, Math.max(0, la * sd), Math.max(0, -lb * sd));
            return;
        }
        CarState R = cars[r], F = cars[r == a ? b : a];
        double lf = r == a ? lb : la, sr = R.d >= F.d ? 1 : -1, cut = lf * sr > 1.5 ? lf * sr : 0, dv = cut > 0 ? 0 : Math.max(0, R.v - F.v);
        double push = Math.abs(B.d - A.d) > 0.5 ? -sd : 0;
        bumps.hit(a, b, push, r == a ? dv : cut, r == a ? cut : dv);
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
                    if (pass == 0) blame(a, b, satNx, satNz);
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
        if (sc.solid()) for (int k = 0; k < n; k++) { // 玩家撞到安全車：只推玩家的車
            CarState p = cars[k], S = sc.car;
            if (!p.me || !conPair(p, S)) continue;
            footSAT(p, p.x, p.z, S, S.x, S.z);
            if (!truthy(satPen)) continue;
            double m = Math.min(CON_MAXP, satPen + 0.005), nx = satNx, nz = satNz;
            addPos(k, -m * nx, -m * nz);
            if (Math.sin(p.h) * nx + Math.cos(p.h) * nz > 0.5 && p.v > S.v) {
                if (p.v > S.v + 3) ev |= WEV_BUZZ;
                p.v = S.v;
            }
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
        steerHead(c, dt);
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
