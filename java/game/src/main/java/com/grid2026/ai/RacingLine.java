package com.grid2026.ai;

import com.grid2026.util.JsMath;
import static com.grid2026.util.JsMath.clamp;

import com.grid2026.car.Phy;
import com.grid2026.track.TrackData;

/**
 * 賽車線、速度曲線與賽車線顏色（綠／黃／紅）的計算，原 js/core.js 與 原 js/graphics.js 的逐行移植。
 *
 * <ul>
 *   <li>{@link #line}：賽車線（out-in-out）。{@link #coarse} 先用粗取樣的線找出大致走法，再對每個取樣點求整條線最平順的位置
 *       （4.0.0-alpha.80；以前直接用粗取樣的線，會跟著中心線一點一點地擺動）。</li>
 *   <li>{@link #profile}：一支車隊的速度曲線（每個取樣點能跑的最高速度）：過彎速度（下壓力、傾斜彎）→ 往前的加速限制
 *       （引擎與電能、牽引力、空氣阻力、坡度）→ 往後的煞車限制（就是煞車點）。</li>
 *   <li>{@link #severity}：玩家車前方每一點「要煞多重才能降到那一點的速度」（0 = 全油門、約 0.3 = 鬆油、約 0.65 以上 = 重煞），
 *       JS 依這個值把賽車線畫成綠、黃、紅。</li>
 * </ul>
 *
 * <p>JS 版的這些陣列是 Float32Array：每次寫入都會四捨五入成 32 位元浮點數。這裡用 {@link #f32} 做同樣的事
 * （網頁版用 JS 的 Math.fround，見 JsMath.f32），所以結果與 JS 版逐位元相同。
 */
public final class RacingLine {
    private RacingLine() {
    }

    /** 與 JS 寫入 Float32Array 相同的四捨五入。 */
    public static double f32(double x) {
        return JsMath.f32(x);
    }

    /** JS 的 Math.round（.5 往正無限大）。 */
    static double jsRound(double x) {
        return Math.floor(x + 0.5);
    }

    /** 原 js/core.js smooth(src, w)：前後各 w 點的平均，結果是 Float32Array。 */
    public static double[] smooth(double[] src, int w, int n) {
        double[] o = new double[n];
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int k = -w; k <= w; k++) s += src[((i + k) % n + n) % n];
            o[i] = f32(s / (2 * w + 1));
        }
        return o;
    }

    /** {@link #line} 的參數：曲率變化的權重（公尺）、離路邊的餘裕（公尺）、超出時拉回來的力道、數值阻尼、每次最多移動的距離（公尺）、最多求解次數、接頭兩側多算的點數。 */
    private static final double L_JERK = 9, L_EDGE = 1.6, L_PULL = 4e-2, L_DAMP = 1e-7, L_STEP = 0.5;
    private static final int L_ITER = 60, L_WRAP = 200;

    /**
     * 賽車線（每個取樣點離中心線的距離，左正）：從 {@link #coarse} 出發，讓「實際走出來的線」彎得最少、彎度變化也最平順。
     *
     * <p>中心線由稀疏的座標點內插而成，方向一點一點地小幅擺動；只求粗取樣的線再補點的話，擺動會原封不動地留在賽車線上。
     * 所以這裡直接用每個取樣點（2.5 m）的世界座標算曲率 κ，最小化 Σκ² + (L_JERK·κ′)²，路邊用彈性的界線（硬切會在切到的地方留下折角）。
     * 每次把 κ 對橫向位移線性化，解一個半寬 3 的帶狀方程組（Cholesky）；整圈的接頭前後各多算 L_WRAP 點，取中間。
     */
    public static double[] line(int n, double ds, double[] px, double[] pz, double[] nx, double[] nz, double[] hwa, double[] k) {
        double[] d = coarse(n, ds, px, pz, nx, nz, hwa, k);
        int wrap = Math.min(L_WRAP, n / 2), m = n + 2 * wrap;
        double[] c = new double[n], ja = new double[n], jb = new double[n], jc = new double[n];
        double[] b0 = new double[m], b1 = new double[m], b2 = new double[m], b3 = new double[m], r = new double[m], g = new double[4];
        double jw = L_JERK / ds, w2 = jw * jw;
        for (int it = 0; it < L_ITER; it++) {
            for (int i = 0; i < n; i++) {
                int a = (i - 1 + n) % n, b = (i + 1) % n;
                double x = px[i] + nx[i] * d[i], z = pz[i] + nz[i] * d[i];
                double ax = x - px[a] - nx[a] * d[a], az = z - pz[a] - nz[a] * d[a], bx = px[b] + nx[b] * d[b] - x, bz = pz[b] + nz[b] * d[b] - z;
                double la = Math.sqrt(ax * ax + az * az), lb = Math.sqrt(bx * bx + bz * bz), q = 2 / (la * lb * (la + lb));
                c[i] = 2 * Math.atan2(ax * bz - az * bx, ax * bx + az * bz) / (la + lb);
                ja[i] = (nz[a] * bx - nx[a] * bz) * q;
                jb[i] = (nx[i] * (bz + az) - nz[i] * (bx + ax)) * q;
                jc[i] = (ax * nz[b] - az * nx[b]) * q;
                // 點與點的間隔也會跟著變（髮夾彎內側最明顯）
                double u = c[i] / (la + lb);
                ja[i] += (ax * nx[a] + az * nz[a]) / la * u;
                jb[i] -= ((ax * nx[i] + az * nz[i]) / la - (bx * nx[i] + bz * nz[i]) / lb) * u;
                jc[i] -= (bx * nx[b] + bz * nz[b]) / lb * u;
            }
            for (int e = 0; e < m; e++) {
                int i = (e - wrap + n) % n;
                double lim = hwa[i] - L_EDGE, over = d[i] > lim ? d[i] - lim : d[i] < -lim ? d[i] + lim : 0;
                b0[e] = L_DAMP + (over != 0 ? L_PULL : 0);
                b1[e] = b2[e] = b3[e] = 0;
                r[e] = -L_PULL * over;
            }
            for (int e = 1; e < m - 2; e++) {
                int i = (e - wrap + n) % n, j = (i + 1) % n;
                g[0] = ja[i];
                g[1] = jb[i];
                g[2] = jc[i];
                g[3] = 0;
                add(b0, b1, b2, b3, r, e - 1, g, c[i], 1);
                g[0] = -ja[i];
                g[1] = ja[j] - jb[i];
                g[2] = jb[j] - jc[i];
                g[3] = jc[j];
                add(b0, b1, b2, b3, r, e - 1, g, c[j] - c[i], w2);
            }
            solve(b0, b1, b2, b3, r);
            double worst = 0;
            for (int i = 0; i < n; i++) worst = Math.max(worst, Math.abs(r[i + wrap]));
            double f = worst > L_STEP ? L_STEP / worst : 1; // 整條線一起縮小步幅：逐點截斷會留下折角
            for (int i = 0; i < n; i++) d[i] += f * r[i + wrap];
            if (worst < 1e-3) break;
        }
        for (int i = 0; i < n; i++) d[i] = f32(clamp(d[i], -(hwa[i] - 1.3), hwa[i] - 1.3));
        return d;
    }

    /** 把 w·(v + g·δ)² 加進帶狀方程組，g 對應第 o..o+3 個未知數。 */
    private static void add(double[] b0, double[] b1, double[] b2, double[] b3, double[] r, int o, double[] g, double v, double w) {
        for (int p = 0; p < 4; p++) {
            double t = w * g[p];
            r[o + p] -= t * v;
            b0[o + p] += t * g[p];
            if (p < 3) b1[o + p] += t * g[p + 1];
            if (p < 2) b2[o + p] += t * g[p + 2];
            if (p < 1) b3[o + p] += t * g[p + 3];
        }
    }

    /** 解對稱正定、半寬 3 的帶狀方程組（b0 對角線、b1..b3 往後 1..3 格），答案寫回 r。 */
    private static void solve(double[] b0, double[] b1, double[] b2, double[] b3, double[] r) {
        int m = r.length;
        for (int i = 0; i < m; i++) {
            double h = b0[i], u1 = b1[i] / h, u2 = b2[i] / h, u3 = b3[i] / h;
            if (i + 1 < m) {
                b0[i + 1] -= u1 * b1[i];
                b1[i + 1] -= u1 * b2[i];
                b2[i + 1] -= u1 * b3[i];
                r[i + 1] -= u1 * r[i];
            }
            if (i + 2 < m) {
                b0[i + 2] -= u2 * b2[i];
                b1[i + 2] -= u2 * b3[i];
                r[i + 2] -= u2 * r[i];
            }
            if (i + 3 < m) {
                b0[i + 3] -= u3 * b3[i];
                r[i + 3] -= u3 * r[i];
            }
            r[i] /= h;
            b1[i] = u1;
            b2[i] = u2;
            b3[i] = u3;
        }
        for (int i = m - 2; i >= 0; i--) {
            double x = r[i] - b1[i] * r[i + 1];
            if (i + 2 < m) x -= b2[i] * r[i + 2];
            if (i + 3 < m) x -= b3[i] * r[i + 3];
            r[i] = x;
        }
    }

    /**
     * 粗略的賽車線：{@link #line} 的起點，也是 {@link #radiusFactor} 的依據（速度曲線、獎牌與基準成績因此不受平滑影響）。
     *
     * @param k   每點曲率 K（原 js/core.js loadTrackCore）
     * @param hwa 每點路寬的一半
     */
    private static double[] coarse(int n, double ds, double[] px, double[] pz, double[] nx, double[] nz, double[] hwa, double[] k) {
        double[] kl = smooth(k, 22, n);
        double[] line = new double[n];
        for (int i = 0; i < n; i++) line[i] = f32(clamp(-kl[i] * 420, -(hwa[i] - 1.8), hwa[i] - 1.8));
        int M = (int) Math.max(24, jsRound(n / Math.max(2, jsRound(12 / ds))));
        int[] ix = new int[M];
        double[] d = new double[M];
        for (int m = 0; m < M; m++) {
            ix[m] = (int) (jsRound((double) m * n / M) % n);
            d[m] = line[ix[m]];
        }
        for (int it = 0; it < 900; it++) {
            for (int m = 0; m < M; m++) {
                int a = (m - 2 + M) % M, b = (m - 1 + M) % M, c = (m + 1) % M, e = (m + 2) % M, i = ix[m];
                double tx = (4 * (qx(px, nx, ix, d, b) + qx(px, nx, ix, d, c)) - qx(px, nx, ix, d, a) - qx(px, nx, ix, d, e)) / 6;
                double tz = (4 * (qx(pz, nz, ix, d, b) + qx(pz, nz, ix, d, c)) - qx(pz, nz, ix, d, a) - qx(pz, nz, ix, d, e)) / 6;
                double nd = (tx - px[i]) * nx[i] + (tz - pz[i]) * nz[i], lim = hwa[i] - 1.5;
                d[m] = clamp(d[m] + 0.8 * (nd - d[m]), -lim, lim);
            }
        }
        double[] fine = new double[n];
        for (int i = 0; i < n; i++) {
            double f = (double) i * M / n;
            int m = (int) (Math.floor(f) % M);
            double t = f - Math.floor(f), lim = hwa[i] - 1.5;
            fine[i] = f32(clamp(cr(d[(m - 1 + M) % M], d[m], d[(m + 1) % M], d[(m + 2) % M], t), -lim, lim));
        }
        line = smooth(fine, 3, n);
        for (int i = 0; i < n; i++) line[i] = f32(clamp(line[i], -(hwa[i] - 1.5), hwa[i] - 1.5));
        return line;
    }

    /** 一條賽車線的曲率（絕對值，前後各 3 點差分、平滑 6 點、再取前後約 30 公尺內的最大值）。 */
    private static double[] lineCurv(int n, double ds, double[] px, double[] pz, double[] nx, double[] nz, double[] line) {
        double[] k = new double[n];
        for (int i = 0; i < n; i++) {
            int a = (i - 3 + n) % n, b = (i + 3) % n;
            double x0 = px[a] + nx[a] * line[a], z0 = pz[a] + nz[a] * line[a], x1 = px[i] + nx[i] * line[i], z1 = pz[i] + nz[i] * line[i], x2 = px[b] + nx[b] * line[b], z2 = pz[b] + nz[b] * line[b];
            double ax = x1 - x0, az = z1 - z0, bx = x2 - x1, bz = z2 - z1, la = Math.sqrt(ax * ax + az * az), lb = Math.sqrt(bx * bx + bz * bz);
            k[i] = Math.atan2(ax * bz - az * bx, ax * bx + az * bz) / (0.5 * (la + lb));
        }
        double[] s = smooth(k, 6, n), o = new double[n];
        int w = (int) (30 / ds);
        for (int i = 0; i < n; i++) for (int q = -w; q <= w; q++) o[i] = Math.max(o[i], Math.abs(s[((i + q) % n + n) % n]));
        return o;
    }

    /**
     * 路寬改變後賽車線半徑的倍率（1 = 跟整圈一樣寬 hw 的時候相同；窄的彎小於 1）：兩種路寬各算一條賽車線，比較彎裡的最大曲率。
     * 速度曲線、賽車線顏色與煞車牌都用這個倍率。
     */
    public static double[] radiusFactor(int n, double ds, double[] px, double[] pz, double[] nx, double[] nz, double[] hwa, double[] k, double hw) {
        double[] same = new double[n];
        java.util.Arrays.fill(same, hw);
        double[] a = lineCurv(n, ds, px, pz, nx, nz, coarse(n, ds, px, pz, nx, nz, same, k)), b = lineCurv(n, ds, px, pz, nx, nz, coarse(n, ds, px, pz, nx, nz, hwa, k)), r = new double[n];
        for (int i = 0; i < n; i++) r[i] = b[i] < 1e-4 ? 1 : clamp((a[i] + 2e-4) / (b[i] + 2e-4), 0.75, 1.15);
        return smooth(r, 6, n);
    }

    private static double qx(double[] p, double[] nrm, int[] ix, double[] d, int m) {
        return p[ix[m]] + nrm[ix[m]] * d[m];
    }

    private static double cr(double p0, double p1, double p2, double p3, double t) {
        return 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
    }

    /** 原 js/core.js cornerSpeed：半徑 R 的彎能跑多快（含下壓力）。 */
    public static double cornerSpeed(double R, double mu, double ClA) {
        double k = 0.5 * Phy.RHO * ClA / Phy.M;
        double den = 1 - mu * k * R;
        return den <= 0.02 ? 200 : Math.sqrt(mu * Phy.G * R / den);
    }

    /**
     * 一支車隊的速度曲線（原 js/core.js buildProfile）。
     *
     * @param ks 平滑 8 點的曲率 KS
     * @param gr 坡度 GR
     */
    public static double[] profile(TrackData tr, double[] ks, double[] gr, double grip, double power) {
        int n = tr.n;
        double ds = tr.ds;
        double[] prof = new double[n];
        double mu = Phy.MU * grip;
        for (int i = 0; i < n; i++) {
            double R = Math.abs(ks[i]) > 1e-6 ? 1.3 / Math.abs(ks[i]) : 1e6;
            if (tr.rf != null) R *= tr.rf[i]; // 4.0.0-alpha.6：路窄的彎，賽車線的半徑比較小
            prof[i] = f32(Math.min(cornerSpeed(R, mu + Math.abs(tr.bk[i]), Phy.CLA_Z), 100));
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int c = 0; c < n; c++) {
                int i = c, j = (c + 1) % n;
                double v = prof[i];
                boolean z = tr.zoneAt(i * ds) >= 0;
                double CdA = z ? Phy.CDA_X : Phy.CDA_Z;
                double P = (Phy.ICE + Phy.ERS * Phy.ersTaper(v * 3.6, false) * 0.85) * power;
                double k = 0.5 * Phy.RHO * Phy.CLA_Z / Phy.M;
                double trac = mu * (Phy.G + k * v * v) * 0.62;
                double a = Math.min(P / Math.max(v, 4) / Phy.M, trac) - 0.5 * Phy.RHO * CdA * v * v / Phy.M - Phy.CRR * Phy.G - Phy.G * gr[i];
                double vn = Math.sqrt(Math.max(1, v * v + 2 * a * ds));
                if (prof[j] > vn) prof[j] = f32(vn);
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int c = n - 1; c >= 0; c--) {
                int i = c, j = (c + 1) % n;
                double v = prof[j];
                double k = 0.5 * Phy.RHO * Phy.CLA_Z / Phy.M;
                double a = Math.max(3, mu * (Phy.G + k * v * v) + 0.5 * Phy.RHO * Phy.CDA_Z * v * v / Phy.M + Phy.G * gr[i]);
                double vp = Math.sqrt(v * v + 2 * a * ds);
                if (prof[i] > vp) prof[i] = f32(vp);
            }
        }
        return prof;
    }

    /** 賽車線顏色的範圍：前方 RL_W 個取樣點上色，往前看 RL_LA 個取樣點（原 js/graphics.js）。 */
    public static final int RL_W = 150, RL_LA = 230;

    /**
     * 玩家車前方每一點要煞多重（原 js/graphics.js updateLine 的 rlSev），結果寫進 out[0..RL_W)。
     *
     * @param prof 玩家車隊的速度曲線
     * @param v    玩家車速
     * @param idx  玩家車所在取樣點
     * @param grip 玩家車隊抓地倍率
     */
    public static void severity(double[] prof, int n, double ds, double v, int idx, double grip, double[] out) {
        v = Math.max(v, 0);
        double k = 0.5 * Phy.RHO * Phy.CLA_Z / Phy.M;
        double aMax = Phy.MU * grip * (Phy.G + k * v * v) + 0.5 * Phy.RHO * Phy.CDA_Z * v * v / Phy.M;
        int i0 = (idx + 2) % n;
        double run = 0;
        for (int c = RL_LA; c >= 0; c--) {
            int j = (i0 + c) % n;
            double vp = prof[j];
            double r = (v * v - vp * vp) / (2 * (c + 2) * ds) / aMax;
            if (r > run) run = r;
            if (c < RL_W) out[c] = f32(run);
        }
    }
}
