package com.grid2026.ai;

import com.grid2026.car.CarState;
import com.grid2026.track.TrackData;
import com.grid2026.util.Rng;

import static com.grid2026.util.JsMath.clamp;

/**
 * 電腦車手的個性與比賽行為（3.5）。電腦車仍然沿賽道移動（{@link World#updateAI}），這裡決定「怎麼開」：
 *
 * <ul>
 *   <li>個性：攻擊性、穩定度、煞車點早晚、過彎線的偏移、起步反應。由每台車的亂數種子產生（另一條亂數串，不影響原本的亂數），
 *       依車隊與難度調整：同一個種子跑出相同的結果。</li>
 *   <li>尾流：跟在前車後面 5–35 公尺、直道上，最高快 2.5%；直道末端跟到夠近就換線超車（{@link World} 的 pullOut），
 *       煞車點前還沒並排就放棄、退回原本的線。</li>
 *   <li>防守：後車在 16 公尺內、明顯比較快時，在直道上換一次線（每段直道最多一次），不會在並排時擠過去；並排過彎留一個車寬。</li>
 *   <li>OT 與電能：追擊或防守時用；輪胎（估計的磨耗）超過六成後開得比較保守。</li>
 *   <li>失誤：難度越高越少（傳奇、專家、困難不會）；新手、簡單、普通偶爾煞車過頭跑寬、鎖死、兩輪壓到草地。
 *       附近 30 公尺內有玩家或並排有車時不會發生。</li>
 *   <li>給畫面用的提示（{@link #fx}）：鎖死冒煙、出彎小幅甩尾、被撞後的晃動。</li>
 *   <li>測試用的統計（{@link #stats}）：名次變動、超車、放棄超車、防守、失誤、出賽道、碰撞、倒退、卡住。</li>
 * </ul>
 */
final class Drivers {
    private final World w;
    int n;
    double diff = 0.975;
    /** 個性：攻擊性、穩定度（0–1）、煞車點（-1 早 … 1 晚）、過彎線偏移幅度（m）與相位。 */
    double[] aggr = new double[0], stab, brake, lineA, linePh;
    /** 每台車自己的亂數串（失誤、防守的機率）。 */
    private double[] rs;
    /** 估計的輪胎磨耗（0–1，電腦車沒有輪胎模型）。 */
    double[] wear;
    /** 失誤：剩餘時間、往哪一邊跑寬（+1 左、-1 右）、種類（0 跑寬、1 鎖死、2 壓草）。 */
    double[] misT, misSide;
    int[] misKind;
    /** 4.0.0-alpha.6：這次跑寬大到四輪都出白線（和玩家一樣會被記界線違規）。 */
    boolean[] misBig;
    /** 正在超哪一台車（-1 沒有）；這段直道防守過了沒。 */
    int[] atk;
    /** 這次超車最接近前車的距離（m，負 = 已經在前面）。 */
    double[] atkBest;
    boolean[] defUsed, inBrk;
    /** 煞車區：每一格是不是煞車開始的地方、離下一個煞車點的距離（m）；上一次經過的煞車點。 */
    private boolean[] bzStart = new boolean[0];
    private double[] bzDist = new double[0];
    private int[] lastBz;
    private int nBz;
    /** 畫面提示：鎖死冒煙、甩尾（帶正負號）、被撞晃動的剩餘時間。 */
    double[] fxLock, fxSlide, fxHit, slideT, slideAmp;

    // ---- 測試用統計 ----
    int stPosChg, stOver, stAbort, stDef, stMis, stOff, stCol, stRev, stStuck;
    double stMaxOff;
    private int[] rank = new int[0], ord = new int[0];
    private double[] slowT, lastProg;
    private boolean[] offNow;
    private double[] pairCool = new double[0];
    private boolean[] ahead = new boolean[0];

    Drivers(World w) {
        this.w = w;
    }

    private double rnd(int k) {
        return Rng.next(rs, k);
    }

    /** 開賽時（車放上發車格之後）：每台電腦車的個性。 */
    void init(double difficulty) {
        diff = difficulty;
        n = w.n;
        aggr = new double[n];
        stab = new double[n];
        brake = new double[n];
        lineA = new double[n];
        linePh = new double[n];
        rs = new double[n];
        wear = new double[n];
        misT = new double[n];
        misSide = new double[n];
        misKind = new int[n];
        misBig = new boolean[n];
        atk = new int[n];
        atkBest = new double[n];
        lastBz = new int[n];
        defUsed = new boolean[n];
        inBrk = new boolean[n];
        fxLock = new double[n];
        fxSlide = new double[n];
        fxHit = new double[n];
        slideT = new double[n];
        slideAmp = new double[n];
        rank = new int[n];
        ord = new int[n];
        slowT = new double[n];
        lastProg = new double[n];
        offNow = new boolean[n];
        pairCool = new double[n * n];
        ahead = new boolean[n * n];
        stPosChg = stOver = stAbort = stDef = stMis = stOff = stCol = stRev = stStuck = 0;
        stMaxOff = -9;
        brakeZones();
        // 難度：0.88 新手 … 1.02 傳奇 → 0 … 1
        double dk = clamp((difficulty - 0.88) / 0.14, 0, 1);
        for (int k = 0; k < n; k++) {
            CarState c = w.cars[k];
            atk[k] = -1;
            lastBz[k] = -1;
            lastProg[k] = w.progress(c);
            if (c.me) continue;
            rs[k] = Rng.seed(c.rs, 3501);
            // 前段車隊（電腦車速度高）攻擊性與穩定度略高
            double team = clamp((c.skill / Math.max(0.8, difficulty) - 0.93) / 0.05, 0, 1);
            aggr[k] = clamp(0.2 + 0.55 * rnd(k) + 0.2 * team, 0, 1);
            stab[k] = clamp(0.3 + 0.4 * rnd(k) + 0.3 * dk + 0.1 * team, 0, 1);
            brake[k] = rnd(k) * 2 - 1;
            lineA[k] = 0.12 + 0.3 * rnd(k); // 3.5.1：車會真的走到這條線上，最多 0.42 m
            linePh[k] = rnd(k) * 6.283;
            // 起步反應：穩定度低的反應差異大（原本的反應時間再加減一點）
            c.react = Math.max(0.12, c.react + (rnd(k) - 0.5) * 0.1 * (1.2 - stab[k]));
        }
    }

    boolean ready() {
        return aggr.length == w.n && w.n > 0;
    }

    /** 從速度曲線找煞車區：速度的局部最高點、之後 300 公尺內掉 15 m/s 以上。 */
    private void brakeZones() {
        TrackData T = w.tr;
        double[] P = w.prof[0];
        int N = T.n;
        double DS = T.ds;
        bzStart = new boolean[N];
        nBz = 0;
        bzDist = new double[N];
        int win = (int) Math.round(300 / DS);
        for (int i = 0; i < N; i++) {
            int ia = (i - 1 + N) % N, ib = (i + 1) % N;
            if (!(P[i] >= P[ia] && P[i] > P[ib])) continue;
            double mn = P[i];
            for (int q = 1; q <= win; q++) mn = Math.min(mn, P[(i + q) % N]);
            if (P[i] - mn >= 15) {
                bzStart[i] = true;
                nBz++;
            }
        }
        // 離下一個煞車點的距離：倒著走兩圈
        double d = 1e9;
        for (int q = 2 * N - 1; q >= 0; q--) {
            int i = q % N;
            d = bzStart[i] ? 0 : d + DS;
            bzDist[i] = d;
        }
    }

    private int idx(double s) {
        int N = bzStart.length;
        return N == 0 ? 0 : ((int) Math.floor(s / w.tr.ds) % N + N) % N;
    }

    /** 離下一個煞車點的距離（m）。 */
    double toBrake(CarState c) {
        return bzDist.length == 0 ? 1e9 : bzDist[idx(c.s)];
    }

    /** 這台車的過彎線偏移（m）：沿賽道慢慢變化，每台車不一樣，彎道裡收小一點。 */
    double lineVar(int k, CarState c, double ks) {
        if (!ready() || c.me) return 0;
        double a = lineA[k] * (Math.abs(ks) > 1.0 / 120 ? 0.5 : 1);
        return a * Math.sin(c.s / 95 + linePh[k]);
    }

    /** 煞車點：晚煞車的用比較高的目標速度、煞得比較用力（彎中最低速度不變）。 */
    double brakeShift(int k) {
        return ready() ? brake[k] * 6 : 0;
    }

    double brakeK(int k) {
        return ready() ? 1 + 0.05 * brake[k] : 1;
    }

    /** 尾流：前車在前面 5–35 公尺、橫向 1.6 公尺內、直道上。 */
    double tow(int k, CarState c, int fo, double gap, double ks) {
        if (!ready() || fo < 0 || Math.abs(ks) > 1.0 / 500) return 1;
        CarState o = w.cars[fo];
        if (gap < 5 || gap > 35 || Math.abs(o.d - c.d) > 1.6 || c.v < 30) return 1;
        return 1 + 0.025 * (1 - (gap - 5) / 30) * (0.7 + 0.3 * aggr[k]);
    }

    /** 用 OT：追擊（正在超車或前車 1 秒內）或防守時，攻擊性高的平常也用；輪胎磨耗高時不用。 */
    boolean useOT(int k, boolean attacking, boolean defending) {
        if (!ready()) return true;
        if (wear[k] > 0.75) return attacking;
        return attacking || defending || aggr[k] > 0.55;
    }

    /** 電能：追擊時全開，平常 85%，輪胎磨耗高時省一點。 */
    double ersK(int k, boolean attacking) {
        if (!ready()) return 0.85;
        if (attacking) return 0.95;
        return wear[k] > 0.7 ? 0.8 : 0.85;
    }

    /** 輪胎磨耗高（超過六成）時的速度倍率。 */
    double wearK(int k) {
        if (!ready() || wear[k] < 0.6) return 1;
        return 1 - 0.008 * Math.min(1, (wear[k] - 0.6) / 0.4);
    }

    /** 換了新胎。 */
    void newTyres(int k) {
        if (ready()) wear[k] = 0;
    }

    void wearStep(int k, CarState c, double dt) {
        if (!ready() || c.me || !(w.raceT > 0)) return;
        wear[k] = Math.min(1, wear[k] + dt * Math.max(0, c.v) / 70 * 0.0016 * (0.8 + 0.4 * aggr[k]));
    }

    /**
     * 正在超車（pullOut 換到旁邊的車道）時：煞車區前還沒並排（後車的車頭沒到前車一半），就放棄、退回去跟在後面。
     * 傳回目標速度的上限（不限制時是 +∞）。
     */
    double abortCheck(int k, CarState c, double vNext, double pc) {
        if (!ready() || atk[k] < 0) return Double.POSITIVE_INFINITY;
        CarState o = w.cars[atk[k]];
        double dg = w.near(o, pc);
        atkBest[k] = Math.min(atkBest[k], dg);
        if (c.laneT <= 0 || dg < -World.CAR_L || dg > 60) { // 超過去了、放棄了、或拉開了
            // 真的試過（車頭追到前車一個車身內）卻沒超過去：退回去跟在後面
            if (dg > -World.CAR_L * 0.5 && atkBest[k] < World.CAR_L) stAbort++;
            atk[k] = -1;
            return Double.POSITIVE_INFINITY;
        }
        // 煞車點就在前面（30 公尺內）而還沒並排到一半：放棄、退回前車後面
        if (toBrake(c) < 30 && dg > World.CAR_L * 0.5) {
            if (atkBest[k] < World.CAR_L * 1.5) stAbort++;
            atk[k] = -1;
            c.laneT = 0;
            c.lane *= 0.5;
            return Math.max(0, o.v - 0.5);
        }
        return Double.POSITIVE_INFINITY;
    }

    /** pullOut 換了車道：記下正在超哪一台。 */
    void startAttack(int k, int fo) {
        if (!ready()) return;
        if (atk[k] != fo) atkBest[k] = 1e9;
        atk[k] = fo;
    }

    /**
     * 防守：直道上後車在後面 4–25 公尺、比自己快，而且這段直道還沒防守過 → 往後車那一側換一次線（最多一個車寬）。
     * 後車已經並排時不動；進彎時重設。傳回 true = 這一步在防守。
     */
    boolean defend(int k, CarState c, double base, double pc, double ks, double hwd) {
        if (!ready() || c.me || !(w.raceT > 3)) return false;
        if (Math.abs(ks) > 1.0 / 250) {
            defUsed[k] = false;
            return false;
        }
        if (defUsed[k]) return false;
        int at = -1;
        double ag = -1e9;
        for (int q = 0; q < w.n; q++) {
            CarState o = w.cars[q];
            if (o == c || Math.abs(o.y - c.y) > 2.5) continue;
            double g = w.near(o, pc);
            if (g > -World.CAR_L - 0.5) {
                if (g > -World.CAR_L && g < World.CAR_L && Math.abs(o.d - c.d) < World.CAR_W + 1.5) return false; // 已經並排
                continue;
            }
            if (g < -16 || o.v < c.v + 1.0) continue; // 後車在 16 公尺內、明顯比較快才防守
            if (w.progress(o) > pc) continue; // 套圈的車從後面來：不擋它
            if (g > ag) {
                ag = g;
                at = q;
            }
        }
        if (at < 0) return false;
        defUsed[k] = true;
        if (rnd(k) > 0.2 + 0.45 * aggr[k]) return false; // 不是每次都防守
        CarState o = w.cars[at];
        double want = clamp(o.d - base, -World.CAR_W, World.CAR_W);
        double nd = clamp(base + want, -(hwd - 1.3), hwd - 1.3);
        c.lane = nd - base;
        c.laneT = 1.8;
        stDef++;
        return true;
    }

    /**
     * 失誤：每個煞車區開始時擲一次。傳回目標速度倍率；跑寬時往外推的量由 {@link #misOff} 提供。
     * 附近 30 公尺內有玩家、或旁邊有車時不會發生。
     */
    double mistake(int k, CarState c, double vNext, double ks, double pc, double dt) {
        if (!ready() || c.me || !(w.raceT > 8) || c.finished) return 1;
        if (misT[k] > 0) {
            misT[k] -= dt;
            if (misKind[k] == 1 && misT[k] > 0.6) fxLock[k] = 0.25;
            return misKind[k] == 2 ? 0.9 : 0.82;
        }
        // 經過煞車開始的那一格（每個煞車區一次）
        int bi = idx(c.s), b0 = -1;
        for (int q = 0; q <= 2; q++) {
            int j = (bi - q + bzStart.length) % bzStart.length;
            if (bzStart[j]) b0 = j;
        }
        if (b0 < 0 || b0 == lastBz[k]) return 1;
        lastBz[k] = b0;
        // 每圈的失誤機率：新手 0.35、簡單 0.2、普通 0.1、標準 0.04、困難以上 0；穩定度高的少一點
        double dk = diff <= 0.885 ? 0.35 : diff <= 0.925 ? 0.2 : diff <= 0.955 ? 0.1 : diff <= 0.98 ? 0.04 : 0;
        double p = dk * (1.25 - stab[k]) / Math.max(4, nBz); // 平均分到這條賽道的每個煞車區
        double r = rnd(k);
        if (r >= p) return 1;
        for (int q = 0; q < w.n; q++) {
            CarState o = w.cars[q];
            if (o == c) continue;
            double g = w.near(o, pc);
            if (o.me && Math.abs(g) < 30) return 1;
            if (Math.abs(g) < World.CAR_L + 4 && Math.abs(o.d - c.d) < 4) return 1;
        }
        misKind[k] = (int) Math.floor(rnd(k) * 3) % 3;
        misT[k] = misKind[k] == 2 ? 1.6 : 2.2;
        misSide[k] = ks > 0 ? -1 : ks < 0 ? 1 : (rnd(k) < 0.5 ? 1 : -1); // 往彎道外側
        misBig[k] = misKind[k] == 2 && rnd(k) < 0.6 && roomy(c.s, misSide[k]);
        stMis++;
        if (misKind[k] == 1) fxLock[k] = 0.7;
        return 0.82;
    }

    /** 往 sd 那一側的 220 公尺內護牆都離白線 4 公尺以上（才會真的跑出去）。 */
    private boolean roomy(double s, double sd) {
        com.grid2026.track.TrackData T = w.tr;
        for (double x = 0; x <= 220; x += 10) if (T.lerpS(sd > 0 ? T.wl : T.wr, s + x) < T.hwAt(s + x) + 4) return false;
        return true;
    }

    /** 失誤時往外側跑寬的偏移（m）與允許超出路面的量（兩輪壓到路緣或草地）。 */
    double misOff(int k) {
        if (!ready() || misT[k] <= 0) return 0;
        return misSide[k] * (misBig[k] ? 3.6 : misKind[k] == 2 ? 2.6 : 2.0);
    }

    double offAllow(int k) {
        return ready() && misT[k] > 0 ? (misBig[k] ? 2.5 : misKind[k] == 2 ? 1.2 : 1.0) : 0; // 3.5.1：車會真的走到目標位置，1.2 = 兩輪在草地上
    }

    /** 畫面提示：出彎大油門時偶爾甩一下尾（穩定度低的多一點）。 */
    void slideStep(int k, CarState c, double accel, double ks, double dt) {
        if (!ready() || c.me) return;
        if (slideT[k] > 0) {
            slideT[k] -= dt;
            // 0.15 秒甩出去、0.55 秒修正回來
            double t = 0.7 - slideT[k], env = t < 0.15 ? t / 0.15 : Math.max(0, slideT[k] / 0.55);
            fxSlide[k] = slideAmp[k] * env;
            if (slideT[k] <= 0) fxSlide[k] = 0;
        } else if (accel > 3 && Math.abs(ks) > 1.0 / 200 && c.v > 12 && c.v < 45 && rnd(k) < dt * 0.12 * (1.2 - stab[k])) {
            slideT[k] = 0.7;
            slideAmp[k] = (ks > 0 ? -1 : 1) * (0.02 + 0.025 * (1 - stab[k])); // 3.5.1：幅度減半（最多約 2.5 度）、次數約一半
        }
        if (fxLock[k] > 0) fxLock[k] -= dt;
        if (fxHit[k] > 0) fxHit[k] -= dt;
    }

    /** 被撞（碰撞時相對速度 vn）：晃一下、掉一點速度。 */
    void hit(int k, double vn) {
        if (!ready() || w.cars[k].me) return;
        if (vn < -2) fxHit[k] = Math.max(fxHit[k], Math.min(1.2, -vn * 0.12));
    }

    /** 碰撞統計：同一對車 1 秒內只算一次。 */
    void contact(int a, int b, double vn) {
        if (!ready() || !(w.raceT > 0) || vn > -0.5) return;
        int i = Math.min(a, b) * n + Math.max(a, b);
        if (i >= pairCool.length) return;
        if (w.simT - pairCool[i] < 1) return;
        pairCool[i] = w.simT;
        stCol++;
    }

    /** 每一步最後：名次、超車、出賽道、倒退、卡住的統計。 */
    void statStep(double dt) {
        if (!ready() || !(w.raceT > 0)) return;
        int m = w.n;
        for (int k = 0; k < m; k++) ord[k] = k;
        for (int i = 1; i < m; i++) {
            int x = ord[i], j = i - 1;
            double px = w.progress(w.cars[x]);
            while (j >= 0 && w.progress(w.cars[ord[j]]) < px) {
                ord[j + 1] = ord[j];
                j--;
            }
            ord[j + 1] = x;
        }
        for (int r = 0; r < m; r++) {
            int k = ord[r];
            if (rank[k] != r && w.raceT > 1) stPosChg++;
            rank[k] = r;
        }
        for (int a = 0; a < m; a++) {
            CarState A = w.cars[a];
            double pa = w.progress(A);
            for (int b = 0; b < m; b++) {
                if (a == b) continue;
                boolean ah = pa > w.progress(w.cars[b]);
                int i = a * m + b;
                // 在賽道上、彼此 60 公尺內換了先後 = 一次超車（a 超過 b）
                if (ah && !ahead[i] && w.raceT > 2 && Math.abs(pa - w.progress(w.cars[b])) < 60 && !A.inPit && !w.cars[b].inPit && !A.me) stOver++;
                ahead[i] = ah;
            }
            if (A.me) continue;
            double hw = w.trHw(A.s), off = Math.abs(A.d) - hw;
            if (off > stMaxOff) stMaxOff = off;
            boolean o = off > 0.3;
            if (o && !offNow[a]) stOff++;
            offNow[a] = o;
            double p = w.progress(A);
            if (A.v < -0.1 || p < lastProg[a] - 1) stRev++;
            lastProg[a] = p;
            if (A.v < 3 && !A.finished && !A.inPit && w.raceT > 8) {
                slowT[a] += dt;
                if (slowT[a] > 3 && slowT[a] - dt <= 3) stStuck++;
            } else slowT[a] = 0;
        }
    }

    String stats() {
        return "{\"posChanges\":" + stPosChg + ",\"overtakes\":" + stOver + ",\"aborts\":" + stAbort + ",\"defends\":" + stDef + ",\"mistakes\":" + stMis + ",\"offTrack\":" + stOff
                + ",\"collisions\":" + stCol + ",\"reverse\":" + stRev + ",\"stuck\":" + stStuck + ",\"maxOff\":" + Math.round(stMaxOff * 100) / 100.0 + "}";
    }
}
