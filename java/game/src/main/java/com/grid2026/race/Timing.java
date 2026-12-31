package com.grid2026.race;

import com.grid2026.car.CarState;

/**
 * 計時與排名（原 js/state.js 的 TIMING 一節，逐行移植）：圈數、圈速、三個分段、個人與全場最快、Overtake 偵測點的 1 秒判定、
 * 與前車差距、名次、結算順序；計時賽的圈速判定（有效圈、賽道紀錄）。
 *
 * <p>差距的算法與原版相同：每台車每 20 公尺記下第一次到達的比賽時間（{@link #record}），後車到同一點時的時間差就是差距。
 */
public final class Timing {
    /** 差距紀錄每格的距離（公尺）。 */
    public static final double HIST_STEP = 20;
    /** 起跑線後方也有紀錄（發車格在線後）：索引的位移。 */
    static final int HIST_OFF = 256;

    private final Race r;
    public double fastestT = Double.POSITIVE_INFINITY;
    public int fastestK = -1;
    public final double[] bestSec = new double[3];
    private double[][] hist = new double[0][];
    /** 每台車衝線時跑完的圈數：被領先者套圈的車會少跑（4.0.0-alpha.53）。 */
    private int[] finLaps = new int[0];
    /** 每台車計過時的最遠一段（圈數 × 3 + 第幾段）：掉頭開回計時線後面再過一次，不會又算一段或一圈（4.0.0-alpha.66）。 */
    private int[] mark = new int[0];

    Timing(Race race) {
        this.r = race;
    }

    /** 新的比賽（或暖胎圈結束）：全場最快與分段最佳清空，每台車的差距紀錄清空。 */
    void reset(int n) {
        fastestT = Double.POSITIVE_INFINITY;
        fastestK = -1;
        bestSec[0] = bestSec[1] = bestSec[2] = Double.POSITIVE_INFINITY;
        if (hist.length < n) hist = new double[n][];
        finLaps = new int[n];
        mark = new int[n];
        for (int k = 0; k < n; k++) {
            int len = HIST_OFF + (int) Math.ceil((Math.max(1, r.laps) + 2) * r.tl() / HIST_STEP) + 8;
            if (hist[k] == null || hist[k].length < len) hist[k] = new double[len];
            java.util.Arrays.fill(hist[k], Double.NaN);
        }
    }

    /** 排位賽：先放進電腦車的最快分段與最快圈，自己的分段顏色與「全場最快」才是和它們比。 */
    void rivalBest(double t, double s0, double s1, double s2) {
        fastestT = t;
        bestSec[0] = s0;
        bestSec[1] = s1;
        bestSec[2] = s2;
    }

    /** 一台車的計時欄位歸零（spawnCars 與 formEnd 的設定）。 */
    static void resetCar(CarState c) {
        c.lapStart = 0;
        c.best = Double.POSITIVE_INFINITY;
        c.lastLap = Double.NaN;
        c.nLaps = 0;
        c.secT0 = c.secT1 = c.secT2 = 0;
        c.pbS0 = c.pbS1 = c.pbS2 = Double.POSITIVE_INFINITY;
        c.secStart = 0;
        c.secCol0 = c.secCol1 = c.secCol2 = 0;
        c.lapValid = true;
    }

    double progress(CarState c) {
        return c.laps * r.tl() + c.s;
    }

    private static double secT(CarState c, int k) {
        return k == 0 ? c.secT0 : k == 1 ? c.secT1 : c.secT2;
    }

    private static double pbS(CarState c, int k) {
        return k == 0 ? c.pbS0 : k == 1 ? c.pbS1 : c.pbS2;
    }

    private void sectorDone(CarState c, int k, double st) {
        if (k == 0) c.secT0 = st;
        else if (k == 1) c.secT1 = st;
        else c.secT2 = st;
        double pb = pbS(c, k);
        if (c.me) {
            int col = st < bestSec[k] ? 1 : st <= pb ? 2 : 3;
            if (k == 0) c.secCol0 = col;
            else if (k == 1) c.secCol1 = col;
            else c.secCol2 = col;
        }
        if (st < bestSec[k]) bestSec[k] = st;
        if (st < pb) {
            if (k == 0) c.pbS0 = st;
            else if (k == 1) c.pbS1 = st;
            else c.pbS2 = st;
        }
    }

    /** 記下這台車衝線時跑完的圈數。 */
    void setFinished(int k) {
        finLaps[k] = (int) r.car(k).laps;
    }

    /** 第一次到達這一段的終點才計時。 */
    private boolean pass(int k, int m) {
        if (m <= mark[k]) return false;
        mark[k] = m;
        return true;
    }

    private void crossLine(int ki, CarState c) {
        double raceT = r.raceT;
        // 4.0.0-alpha.107：計時賽從維修區出發，還在維修道裡就過線（維修站在起跑線前面）：還是暖胎圈，下一次過線才開始計時
        if (r.tt && c.laps == -1 && c.inPit) return;
        c.laps++;
        if (c.finished) return; // 衝線後的緩速圈不計時，完賽時間也不能被改掉
        if (r.tt && c.laps == 0) {
            c.lapStart = raceT;
            c.secStart = raceT;
            c.lapValid = true;
            mark[ki] = 0;
            if (r.rules.offNow(ki)) r.rules.lapStartsOff(ki); // 在界線外過線：這一圈一開始就不算
        }
        if (c.laps >= 1 && pass(ki, (int) c.laps * 3)) {
            double lt = raceT - c.lapStart;
            sectorDone(c, 2, raceT - c.secStart);
            c.lastLap = lt;
            c.nLaps++;
            c.lapStart = raceT;
            // 計時賽：超出賽道界線的一圈不算成績（不更新個人與全場最快、不進排行榜與紀錄）
            boolean offLine = r.tt && r.rules.offNow(ki);
            boolean counts = !r.tt || c.lapValid && !offLine;
            if (counts && lt < c.best) {
                c.best = lt;
                if (c.me && c.laps > 1) r.ev.add(Events.LAP_PB, ki, lt, 0);
            }
            if (counts && lt < fastestT) {
                fastestT = lt;
                fastestK = ki;
                if (c.me) r.ev.add(Events.LAP_FASTEST, ki, lt, 0);
            }
            boolean leaderDone = false;
            for (int q = 0; q < r.n; q++) if (r.car(q).finished) {
                leaderDone = true;
                break;
            }
            if (r.tt && !r.tut) {
                if (counts) {
                    double rec = r.ttRec;
                    if (Double.isNaN(rec) || rec > lt) {
                        r.ttRec = lt;
                        r.ev.add(Events.TT_RECORD, ki, lt, 0);
                    }
                }
                if (c.me) r.ev.add(Events.TT_LAP, ki, lt, counts ? 1 : 0);
            } else if (c.laps >= r.laps || leaderDone) {
                r.rules.finish(ki); // 還欠著的位置（4.0.0-alpha.6）
                c.finished = true;
                c.finishT = raceT + c.penalty;
                setFinished(ki);
                if (c.me) r.playerFinished();
                if (!leaderDone || c.me) r.ev.add(Events.CROWD, ki, 1, 0);
            } else if (c.me && r.pitDue() && r.laps - c.laps <= 2 + r.mustPit - r.stops) r.ev.add(Events.PIT_DUE, ki, r.laps - c.laps, 0);
            else if (c.me && c.laps == r.laps - 1) r.ev.add(Events.LAST_LAP, ki, 0, 0);
            c.secStart = raceT;
            c.lapValid = true;
            if (offLine) r.rules.lapStartsOff(ki); // 4.0.0-alpha.6：在界線外衝線，新的一圈也不算
            if (c.me) {
                c.secCol0 = 0;
                c.secCol1 = 0;
            }
        }
    }

    /** 前方最近的車（依進度）。 */
    int carAhead(CarState c) {
        double pc = progress(c), bd = Double.POSITIVE_INFINITY;
        int best = -1;
        for (int q = 0; q < r.n; q++) {
            CarState o = r.car(q);
            if (o == c || r.world.sc.out(q)) continue;
            double d = progress(o) - pc;
            if (d > 0 && d < bd) {
                bd = d;
                best = q;
            }
        }
        return best;
    }

    private static int key(double progress) {
        return (int) Math.floor(progress / HIST_STEP) + HIST_OFF;
    }

    /** a 在前、b 在後：b 現在的位置 a 是多久以前經過的（NaN = 沒有紀錄）。 */
    public double gapBehind(int a, CarState b) {
        double[] h = hist[a];
        int i = key(progress(b));
        if (h == null || i < 0 || i >= h.length) return Double.NaN;
        double t = h[i];
        return Double.isNaN(t) ? Double.NaN : r.raceT - t;
    }

    /** 每台車到達每個 20 公尺點的第一個時間。 */
    void record(int k) {
        CarState c = r.car(k);
        int i = key(progress(c));
        if (i < 0) return;
        double[] h = hist[k];
        if (i >= h.length) {
            double[] h2 = new double[Math.max(i + 64, h.length * 2)];
            java.util.Arrays.fill(h2, Double.NaN);
            System.arraycopy(h, 0, h2, 0, h.length);
            hist[k] = h = h2;
        }
        if (Double.isNaN(h[i])) h[i] = r.raceT;
    }

    /** 車子移動後（prevS = 移動前的 s）：越過起跑線、分段點、OT 偵測點（原 advanceTiming）。 */
    public void advance(int ki, double prevS) {
        CarState c = r.car(ki);
        double s = c.s, TL = r.tl(), raceT = r.raceT;
        if (r.form.on) { // 暖胎圈：只記錄車在哪一圈，不計時
            if (prevS > TL * 0.8 && s < TL * 0.2) c.laps++;
            else if (prevS < TL * 0.2 && s > TL * 0.8) c.laps--;
            return;
        }
        if (prevS > TL * 0.8 && s < TL * 0.2) crossLine(ki, c);
        else if (prevS < TL * 0.2 && s > TL * 0.8) c.laps--;
        if (c.laps >= 0) for (int k = 0; k < 2; k++) {
            double S = k == 0 ? TL / 3 : 2 * TL / 3;
            if (prevS < S && s >= S && s - prevS < 200 && pass(ki, (int) c.laps * 3 + k + 1)) {
                sectorDone(c, k, raceT - c.secStart);
                c.secStart = raceT;
            }
        }
        double OT = r.otdet;
        if (OT >= 0 && !r.world.sc.on() && prevS < OT && s >= OT && s - prevS < 200) {
            int ahead = carAhead(c);
            double g = ahead >= 0 ? gapBehind(ahead, c) : Double.NaN;
            boolean was = c.otAvail;
            c.otAvail = !Double.isNaN(g) && g < 1.0 && raceT > 4;
            c.otBonus = c.otAvail ? 0.5e6 : 0;
            if (!c.me) c.otActive = false;
            if (c.me && c.otAvail) r.ev.add(Events.OT_ON, ki, g, 0);
            else if (c.me && was) r.ev.add(Events.OT_OFF, ki, 0, 0);
        }
    }

    // ---- 名次與結算 ----
    private int[] ord = new int[0];

    /**
     * 目前名次（HUD 的排名塔）：暖胎圈依發車順序；比賽中已完賽的先比圈數再比完賽時間，其餘依進度。
     * 寫進 out：[0..n) 車號，[n..2n) 與前一名的差距（秒，NaN = 沒有紀錄）。穩定排序（同分維持原順序），與 JS 的 Array.sort 相同。
     */
    public void order(double[] out) {
        int n = r.n;
        if (ord.length < n) ord = new int[n];
        for (int k = 0; k < n; k++) ord[k] = k;
        boolean form = r.form.on;
        for (int i = 1; i < n; i++) { // 插入排序：穩定，車數少
            int x = ord[i], j = i - 1;
            while (j >= 0 && cmpOrder(ord[j], x, form) > 0) {
                ord[j + 1] = ord[j];
                j--;
            }
            ord[j + 1] = x;
        }
        for (int k = 0; k < n; k++) {
            out[k] = ord[k];
            out[n + k] = k == 0 ? Double.NaN : gapBehind(ord[k - 1], r.car(ord[k]));
        }
    }

    private double cmpOrder(int ia, int ib, boolean form) {
        CarState a = r.car(ia), b = r.car(ib);
        if (form) return a.gp - b.gp;
        if (r.world.sc.out(ia) != r.world.sc.out(ib)) return r.world.sc.out(ia) ? 1 : -1; // 退賽的排最後
        if (a.finished && b.finished) return finLaps[ia] != finLaps[ib] ? finLaps[ib] - finLaps[ia] : a.finishT - b.finishT;
        // 被套圈的車先衝線時，還在跑、圈數比它多的車仍然在它前面
        if (a.finished) return progress(b) > finLaps[ia] * r.tl() ? 1 : -1;
        if (b.finished) return progress(a) > finLaps[ib] * r.tl() ? -1 : 1;
        return progress(b) - progress(a);
    }

    private static boolean after(CarState a, CarState b) {
        return a.lapsDown != b.lapsDown ? a.lapsDown > b.lapsDown : a.estT > b.estT;
    }

    /** 結算：沒完賽的車依目前平均速度推估衝線時間（estT）與落後圈數；out = 先比落後圈數、再比 estT 排好的車號。 */
    public void results(double[] out) {
        int n = r.n;
        double raceT = r.raceT, TL = r.tl();
        for (int k = 0; k < n; k++) {
            CarState c = r.car(k);
            if (r.world.sc.out(k)) { // 退賽
                c.lapsDown = 999;
                c.estT = raceT;
            } else if (!c.finished) {
                double rem = (r.laps * TL) - progress(c);
                c.lapsDown = Math.max(0, Math.floor(rem / TL));
                // 被套圈的車跑完目前這一圈就衝線；罰時也算進推估時間
                c.estT = raceT + (rem - c.lapsDown * TL) / Math.max(5, progress(c) / Math.max(raceT, 1)) + c.penalty;
            } else {
                c.estT = c.finishT;
                c.lapsDown = Math.max(0, r.laps - finLaps[k]);
            }
        }
        if (ord.length < n) ord = new int[n];
        for (int k = 0; k < n; k++) ord[k] = k;
        for (int i = 1; i < n; i++) {
            int x = ord[i], j = i - 1;
            while (j >= 0 && after(r.car(ord[j]), r.car(x))) {
                ord[j + 1] = ord[j];
                j--;
            }
            ord[j + 1] = x;
        }
        for (int k = 0; k < n; k++) out[k] = ord[k];
    }
}
