package com.grid2026.track;

import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.LongMap;
import com.grid2026.util.MathUtil;

/**
 * 賽道的執行期資料：中心線取樣、高低差、路寬、護牆距離、賽車線與地形高度。
 *
 * <p>這個類別是原版 js/core.js {@code loadTrackCore()} 的 Java 移植，演算法與常數逐一對照原版：</p>
 * <ol>
 *   <li>中心線控制點經 centripetal Catmull-Rom 取樣（{@link #crSample}），再以約 2.5 m 等距重新取樣成 N 個點。</li>
 *   <li>轉彎半徑小於「半寬 + 2.5 m」的折角往鄰點拉平（避免路面內緣自己折疊），切線、法線、曲率 KS。</li>
 *   <li>高度：TRACK_ELEV 沿一圈 Catmull-Rom 內插 → 兩次 5 點平滑 → 坡度變化限制（SLOPE_DG）→ 去除短距離起伏。</li>
 *   <li>護牆：預設在 def.wall 公尺；附近有別段賽道時往內縮（nearer）；寬度沿賽道每公尺最多變化 0.3 m；
 *       彎道內側不超過曲率中心（limit）。</li>
 *   <li>地形：沿線取樣點的反距離加權高度，遠處漸漸回到平均高度，並保證不高過路面、不陷成深坑（terrainH）。</li>
 * </ol>
 *
 * <p>第 1 階段刻意省略（之後的階段補上，見 README）：維修區、急彎內側的扇形草地與輪胎堆（原版 HUBS）、
 * 立體交叉橋、傾斜彎、窄街段。紅牛賽道沒有立體交叉、傾斜彎與窄街段，所以這些省略不影響它的形狀與高度。</p>
 *
 * <p>座標系：x 向右、y 向上、z 向前（與原版 Three.js 相同）。橫向偏移 d 為正 = 行車方向左側。</p>
 */
public final class Track {
    /** 坡度變化上限（每公尺），原版 SLOPE_DG。 */
    private static final float SLOPE_DG = 0.0015f;
    /** 短起伏的判定：相距 WIG_L 公尺內、高差超過 WIG_H 的一對峰谷。 */
    private static final float WIG_L = 30f, WIG_H = 0.005f;
    /** 空間雜湊的格子大小（公尺），原版 hashKey 用 12。 */
    private static final float HASH_CELL = 12f;

    public final TrackDef def;
    /** 路面半寬（def.hw）。 */
    public final float hw;

    /** 取樣點數、取樣間距（約 2.5 m）、一圈長度。 */
    public int n;
    public float ds;
    public float tl;

    /** 中心線位置與高度。 */
    public float[] px, pz, py;
    /** 切線（行車方向）。 */
    public float[] tx, tz;
    /** 法線（指向左側）：nx = tz、nz = -tx。 */
    public float[] nx, nz;
    /** 平滑後的曲率（1/m，正 = 左彎）。 */
    public float[] ks;
    /** 每個取樣點的路面半寬。 */
    public float[] hwa;
    /** 左、右護牆離中心線的距離。 */
    public float[] wl, wr;
    /** 賽車線（中心線的橫向偏移）。 */
    public float[] line;
    /** 縱向曲率（坡頂卸載、坡底加載輪胎），物理用。 */
    public float[] vk;

    /** 賽道外框與中心。 */
    public float minX, maxX, minZ, maxZ, cx, cz, radius;
    /** 平均高度、地形網格格距。 */
    public float havg, tcell;

    // ---- 內部輔助資料 ----
    private float[] curvRaw;
    private LongMap<IntArray> hash;
    private float[] tsx, tsz, tsy;
    private LongMap<com.badlogic.gdx.utils.FloatArray> caph;

    /** 建構時只記下設定；實際計算分成數個步驟（{@link #buildStep}），讓載入畫面能逐步顯示進度。 */
    public Track(TrackDef def) {
        this.def = def;
        this.hw = def.hw;
    }

    /** 建構步驟總數。 */
    public static final int BUILD_STEPS = 5;

    /** 每個步驟的中文說明（載入畫面顯示用）。 */
    public static String stepName(int step) {
        switch (step) {
            case 0: return "取樣賽道中心線";
            case 1: return "計算高低差";
            case 2: return "計算賽車線";
            case 3: return "計算護牆位置";
            default: return "計算地形";
        }
    }

    /** 執行第 step 個建構步驟（0..BUILD_STEPS-1），依序呼叫。 */
    public void buildStep(int step) {
        switch (step) {
            case 0: buildCenterLine(); break;
            case 1: buildElevation(); break;
            case 2: buildRacingLine(); break;
            case 3: buildWalls(); break;
            default: buildTerrainModel(); break;
        }
    }

    /** 一次做完全部步驟（測試、桌面工具用）。 */
    public Track buildAll() {
        for (int k = 0; k < BUILD_STEPS; k++) buildStep(k);
        return this;
    }

    // =====================================================================
    // 步驟 0：中心線
    // =====================================================================

    /** centripetal Catmull-Rom 取樣（原版 crSample）：每段約每公尺一點。結果存成 {xs, zs}。 */
    private static double[][] crSample(float[] pts) {
        int n = pts.length / 2;
        double[] xs = new double[0], zs = new double[0];
        int cnt = 0;
        // 先估計總點數再配置
        int total = 0;
        for (int i = 0; i < n; i++) {
            int i2 = (i + 1) % n;
            total += Math.max(2, (int) Math.ceil(Math.hypot(pts[i2 * 2] - pts[i * 2], pts[i2 * 2 + 1] - pts[i * 2 + 1])));
        }
        xs = new double[total];
        zs = new double[total];
        for (int i = 0; i < n; i++) {
            int a = (i - 1 + n) % n, b = i, c = (i + 1) % n, d = (i + 2) % n;
            double p0x = pts[a * 2], p0z = pts[a * 2 + 1], p1x = pts[b * 2], p1z = pts[b * 2 + 1];
            double p2x = pts[c * 2], p2z = pts[c * 2 + 1], p3x = pts[d * 2], p3z = pts[d * 2 + 1];
            double t0 = 0;
            double t1 = t0 + Math.sqrt(Math.max(Math.hypot(p1x - p0x, p1z - p0z), 1e-3));
            double t2 = t1 + Math.sqrt(Math.max(Math.hypot(p2x - p1x, p2z - p1z), 1e-3));
            double t3 = t2 + Math.sqrt(Math.max(Math.hypot(p3x - p2x, p3z - p2z), 1e-3));
            int seg = Math.max(2, (int) Math.ceil(Math.hypot(p2x - p1x, p2z - p1z)));
            for (int k = 0; k < seg; k++) {
                double t = t1 + (t2 - t1) * k / seg;
                double a1x = (t1 - t) / (t1 - t0) * p0x + (t - t0) / (t1 - t0) * p1x;
                double a1z = (t1 - t) / (t1 - t0) * p0z + (t - t0) / (t1 - t0) * p1z;
                double a2x = (t2 - t) / (t2 - t1) * p1x + (t - t1) / (t2 - t1) * p2x;
                double a2z = (t2 - t) / (t2 - t1) * p1z + (t - t1) / (t2 - t1) * p2z;
                double a3x = (t3 - t) / (t3 - t2) * p2x + (t - t2) / (t3 - t2) * p3x;
                double a3z = (t3 - t) / (t3 - t2) * p2z + (t - t2) / (t3 - t2) * p3z;
                double b1x = (t2 - t) / (t2 - t0) * a1x + (t - t0) / (t2 - t0) * a2x;
                double b1z = (t2 - t) / (t2 - t0) * a1z + (t - t0) / (t2 - t0) * a2z;
                double b2x = (t3 - t) / (t3 - t1) * a2x + (t - t1) / (t3 - t1) * a3x;
                double b2z = (t3 - t) / (t3 - t1) * a2z + (t - t1) / (t3 - t1) * a3z;
                xs[cnt] = (t2 - t) / (t2 - t1) * b1x + (t - t1) / (t2 - t1) * b2x;
                zs[cnt] = (t2 - t) / (t2 - t1) * b1z + (t - t1) / (t2 - t1) * b2z;
                cnt++;
            }
        }
        return new double[][] {xs, zs};
    }

    private void buildCenterLine() {
        double[][] sm = crSample(def.points);
        double[] xs = sm[0], zs = sm[1];
        int n0 = xs.length;
        double[] cs = new double[n0 + 1];
        for (int i = 0; i < n0; i++) {
            int j = (i + 1) % n0;
            cs[i + 1] = cs[i] + Math.hypot(xs[j] - xs[i], zs[j] - zs[i]);
        }
        double TL = cs[n0];
        n = (int) Math.round(TL / 2.5);
        double DS = TL / n;
        px = new float[n]; pz = new float[n]; py = new float[n];
        tx = new float[n]; tz = new float[n]; nx = new float[n]; nz = new float[n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            double s = i * DS;
            while (cs[k + 1] < s) k++;
            double t = (s - cs[k]) / Math.max(1e-6, cs[k + 1] - cs[k]);
            int j = (k + 1) % n0;
            px[i] = (float) MathUtil.lerp(xs[k], xs[j], t);
            pz[i] = (float) MathUtil.lerp(zs[k], zs[j], t);
        }
        // 轉彎半徑小於 HW+2.5 m 的折角往鄰點拉，直到沒有為止，然後重新等距取樣
        double rMin = hw + 2.5;
        boolean moved = false;
        for (int it = 0; it < 600; it++) {
            int bad = 0;
            for (int i = 0; i < n; i++) {
                int h = (i - 1 + n) % n, j = (i + 1) % n;
                double ax = px[i] - px[h], az = pz[i] - pz[h], bx = px[j] - px[i], bz = pz[j] - pz[i];
                double ang = Math.abs(Math.atan2(ax * bz - az * bx, ax * bx + az * bz));
                double len = (Math.hypot(ax, az) + Math.hypot(bx, bz)) / 2;
                if (ang * rMin > len) {
                    bad++;
                    px[i] = (float) (px[i] + ((px[h] + (double) px[j]) / 2 - px[i]) * 0.5);
                    pz[i] = (float) (pz[i] + ((pz[h] + (double) pz[j]) / 2 - pz[i]) * 0.5);
                }
            }
            if (bad == 0) break;
            moved = true;
        }
        if (moved) {
            double[] qx = new double[n], qz = new double[n], c2 = new double[n + 1];
            for (int i = 0; i < n; i++) { qx[i] = px[i]; qz[i] = pz[i]; }
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                c2[i + 1] = c2[i] + Math.hypot(qx[j] - qx[i], qz[j] - qz[i]);
            }
            TL = c2[n];
            DS = TL / n;
            int m = 0;
            for (int i = 0; i < n; i++) {
                double s0 = i * DS;
                while (c2[m + 1] < s0) m++;
                double t = (s0 - c2[m]) / Math.max(1e-9, c2[m + 1] - c2[m]);
                int j = (m + 1) % n;
                px[i] = (float) MathUtil.lerp(qx[m], qx[j], t);
                pz[i] = (float) MathUtil.lerp(qz[m], qz[j], t);
            }
        }
        tl = (float) TL;
        ds = (float) DS;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n, h = (i - 1 + n) % n;
            double ttx = px[j] - px[h], ttz = pz[j] - pz[h];
            double l = Math.hypot(ttx, ttz);
            if (l == 0) l = 1;
            ttx /= l; ttz /= l;
            tx[i] = (float) ttx; tz[i] = (float) ttz;
            nx[i] = (float) ttz; nz[i] = (float) -ttx;
        }
        curvRaw = new float[n];
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            curvRaw[i] = (float) (Math.atan2((double) tx[i] * tz[j] - (double) tz[i] * tx[j],
                    (double) tx[i] * tx[j] + (double) tz[i] * tz[j]) / ds);
        }
        ks = smooth(curvRaw, 8);
        hwa = new float[n];
        for (int i = 0; i < n; i++) hwa[i] = hw;

        // 空間雜湊（12 m 一格）：快速找附近的取樣點
        hash = new LongMap<>();
        for (int i = 0; i < n; i++) {
            long key = hashKey((int) Math.floor(px[i] / HASH_CELL), (int) Math.floor(pz[i] / HASH_CELL));
            IntArray l = hash.get(key);
            if (l == null) { l = new IntArray(8); hash.put(key, l); }
            l.add(i);
        }
        minX = 1e9f; maxX = -1e9f; minZ = 1e9f; maxZ = -1e9f;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, px[i]); maxX = Math.max(maxX, px[i]);
            minZ = Math.min(minZ, pz[i]); maxZ = Math.max(maxZ, pz[i]);
        }
        cx = (minX + maxX) / 2;
        cz = (minZ + maxZ) / 2;
        radius = MathUtil.hypot(maxX - minX, maxZ - minZ) / 2;
    }

    private static long hashKey(int gx, int gz) {
        return (((long) gx) << 32) ^ (gz & 0xffffffffL);
    }

    /** 沿一圈的移動平均（原版 smooth）：視窗 2w+1，首尾相接。 */
    public float[] smooth(float[] src, int w) {
        float[] o = new float[n];
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int k = -w; k <= w; k++) s += src[((i + k) % n + n) % n];
            o[i] = (float) (s / (2 * w + 1));
        }
        return o;
    }

    /** 兩取樣點在一圈上的最短索引距離。 */
    public int cdist(int i, int j) {
        int d = Math.abs(i - j);
        return Math.min(d, n - d);
    }

    // =====================================================================
    // 步驟 1：高低差
    // =====================================================================

    private void buildElevation() {
        float[] ev = def.elevation;
        if (ev != null && ev.length > 0) {
            int K = ev.length;
            float[] rawY = new float[n];
            for (int i = 0; i < n; i++) {
                double f = i * (double) ds / tl * K;
                int a = (int) Math.floor(f) % K, b = (a + 1) % K;
                double t = f - Math.floor(f);
                double e0 = ev[(a - 1 + K) % K], e1 = ev[a], e2 = ev[b], e3 = ev[(b + 1) % K];
                rawY[i] = (float) (0.5 * ((2 * e1) + (-e0 + e2) * t + (2 * e0 - 5 * e1 + 4 * e2 - e3) * t * t
                        + (-e0 + 3 * e1 - 3 * e2 + e3) * t * t * t));
            }
            py = smooth(smooth(rawY, 5), 5);
            limitGrade();
        }
        dewiggle();
        // 縱向曲率（原版 VK）
        float[] v0 = new float[n];
        int w = 4;
        for (int i = 0; i < n; i++) {
            double d2 = (py[(i + w) % n] - 2.0 * py[i] + py[(i - w + n) % n]) / ((w * (double) ds) * (w * (double) ds));
            v0[i] = (float) MathUtil.clamp(d2, -0.006, 0.006);
        }
        vk = smooth(v0, 4);
        double sum = 0;
        for (int i = 0; i < n; i++) sum += py[i];
        havg = (float) (sum / n);
    }

    /** 坡度每公尺最多變化 SLOPE_DG：彎折太大的點往鄰點放鬆（原版 limitGrade）。 */
    private void limitGrade() {
        double lim = SLOPE_DG * (double) ds * ds;
        for (int it = 0; it < 3000; it++) {
            double worst = 0;
            for (int i = 0; i < n; i++) {
                int a = (i - 1 + n) % n, c = (i + 1) % n;
                double d2 = (double) py[a] - 2.0 * py[i] + py[c];
                double ex = Math.abs(d2) - lim;
                if (ex > 0) {
                    py[i] = (float) (py[i] + Math.signum(d2) * ex * 0.5);
                    if (ex > worst) worst = ex;
                }
            }
            if (worst < lim * 0.002) break;
        }
    }

    /** 找出相距不到 WIG_L 公尺、高差超過 WIG_H 的峰谷對，回傳要重畫的區段 [a,b]（原版 wiggleSpans）。 */
    private IntArray wiggleSpans(float pad) {
        IntArray ext = new IntArray();
        for (int i = 0; i < n; i++) {
            float a = py[(i - 1 + n) % n], b = py[i], c = py[(i + 1) % n];
            if ((b > a && b >= c) || (b < a && b <= c)) ext.add(i);
        }
        IntArray sp = new IntArray();
        int padN = (int) Math.ceil(pad / ds);
        for (int k = 1; k < ext.size; k++) {
            int i0 = ext.get(k - 1), i1 = ext.get(k);
            if ((i1 - i0) * ds < WIG_L && Math.abs(py[i1] - py[i0]) > WIG_H) {
                int a = i0 - padN, b = i1 + padN;
                if (sp.size > 0 && a <= sp.get(sp.size - 1)) sp.set(sp.size - 1, b);
                else { sp.add(a); sp.add(b); }
            }
        }
        return sp;
    }

    private float pyWrap(int k) {
        return py[((k % n) + n) % n];
    }

    private double gradAt(int k) {
        int i = ((k % n) + n) % n;
        return (py[(i + 1) % n] - (double) py[(i - 1 + n) % n]) / (2 * ds);
    }

    /** 去除短距離起伏：區段內用三次 Hermite 曲線接上兩端的高度與坡度（原版 dewiggle）。 */
    private void dewiggle() {
        for (int pass = 0; pass < 6; pass++) {
            IntArray sp = wiggleSpans(20 + pass * 10);
            if (sp.size == 0) break;
            for (int q = 0; q < sp.size; q += 2) {
                int a = sp.get(q), b = sp.get(q + 1);
                double L = (b - a) * (double) ds, y0 = pyWrap(a), y1 = pyWrap(b), m0 = gradAt(a - 1), m1 = gradAt(b + 1);
                for (int k = a + 1; k < b; k++) {
                    double t = (k - a) / (double) (b - a), t2 = t * t, t3 = t2 * t;
                    py[((k % n) + n) % n] = (float) ((2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * L * m0
                            + (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * L * m1);
                }
            }
            limitGrade();
        }
    }

    // =====================================================================
    // 步驟 2：賽車線（路面上的橡膠痕用；之後的 AI 也會用）
    // =====================================================================

    private void buildRacingLine() {
        float[] kl = smooth(curvRaw, 22);
        line = new float[n];
        for (int i = 0; i < n; i++) line[i] = MathUtil.clamp(-kl[i] * 420, -(hwa[i] - 1.8f), hwa[i] - 1.8f);
        // 粗取樣的賽車線往「最少彎曲」放鬆，夾在路面內：這就是外-內-外的走線
        int M = Math.max(24, Math.round(n / (float) Math.max(2, Math.round(12 / ds))));
        int[] ix = new int[M];
        double[] d = new double[M];
        for (int m = 0; m < M; m++) {
            ix[m] = Math.round(m * n / (float) M) % n;
            d[m] = line[ix[m]];
        }
        for (int it = 0; it < 900; it++) {
            for (int m = 0; m < M; m++) {
                int a = (m - 2 + M) % M, b = (m - 1 + M) % M, c = (m + 1) % M, e = (m + 2) % M, i = ix[m];
                double tX = (4 * (qx(ix, d, b) + qx(ix, d, c)) - qx(ix, d, a) - qx(ix, d, e)) / 6;
                double tZ = (4 * (qz(ix, d, b) + qz(ix, d, c)) - qz(ix, d, a) - qz(ix, d, e)) / 6;
                double nd = (tX - px[i]) * nx[i] + (tZ - pz[i]) * nz[i];
                double lim = hwa[i] - 1.5;
                d[m] = MathUtil.clamp(d[m] + 0.8 * (nd - d[m]), -lim, lim);
            }
        }
        float[] fine = new float[n];
        for (int i = 0; i < n; i++) {
            double f = i * (double) M / n;
            int m = (int) Math.floor(f) % M;
            double t = f - Math.floor(f), lim = hwa[i] - 1.5;
            double p0 = d[(m - 1 + M) % M], p1 = d[m], p2 = d[(m + 1) % M], p3 = d[(m + 2) % M];
            double v = 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
            fine[i] = (float) MathUtil.clamp(v, -lim, lim);
        }
        line = smooth(fine, 3);
        for (int i = 0; i < n; i++) line[i] = MathUtil.clamp(line[i], -(hwa[i] - 1.5f), hwa[i] - 1.5f);
    }

    private double qx(int[] ix, double[] d, int m) {
        return px[ix[m]] + nx[ix[m]] * d[m];
    }

    private double qz(int[] ix, double[] d, int m) {
        return pz[ix[m]] + nz[ix[m]] * d[m];
    }

    // =====================================================================
    // 步驟 3：護牆
    // =====================================================================

    private int sep;
    private float minW;

    private void buildWalls() {
        sep = (int) Math.ceil(1.7 * (def.wall + hw + 6) / ds);
        minW = hw + 4;
        float[] wlRaw = new float[n], wrRaw = new float[n];
        for (int i = 0; i < n; i++) {
            wlRaw[i] = wallOpen(i, 1);
            wrRaw[i] = wallOpen(i, -1);
        }
        float[] kl = smooth(curvRaw, 1);
        wl = limit(wlRaw, 1, kl);
        wr = limit(wrRaw, -1, kl);
    }

    /**
     * 偏移 d 處的點是否「比較靠近別段賽道」（原版 nearer）：m = 額外間隙，hg = 每公尺高差再加的間隙
     * （兩段不同高度的賽道之間留一片草坡，而不是一道高擋土牆）。
     */
    private boolean nearer(int i, int side, float d, float m, float hg) {
        float qx = px[i] + nx[i] * d * side, qz = pz[i] + nz[i] * d * side, r = d + m;
        float reach = r + hg * 12;
        int c = (int) Math.ceil(reach / HASH_CELL);
        int gx = (int) Math.floor(qx / HASH_CELL), gz = (int) Math.floor(qz / HASH_CELL);
        for (int a = -c; a <= c; a++) {
            for (int b = -c; b <= c; b++) {
                IntArray l = hash.get(hashKey(gx + a, gz + b));
                if (l == null) continue;
                for (int q = 0; q < l.size; q++) {
                    int j = l.get(q);
                    if (cdist(i, j) > sep) {
                        float rr = r + hg * Math.min(12f, Math.abs(py[i] - py[j]));
                        float dx = qx - px[j], dz = qz - pz[j];
                        if (dx * dx + dz * dz < rr * rr) return true;
                    }
                }
            }
        }
        return false;
    }

    /** 一般路段的護牆距離（原版 wallOpen）。 */
    private float wallOpen(int i, int side) {
        float d = def.wall;
        while (d > minW && nearer(i, side, d, 1.6f, 1.6f)) d -= 0.5f;
        if (d > minW || !nearer(i, side, d, 1.6f, 0)) return Math.max(d, minW);
        // 兩段賽道真的很近（例如摩納哥）：中間的空間平分，護牆就在路邊
        d = minW;
        while (d > hw + 0.6f && nearer(i, side, d, 0.7f, 0)) d -= 0.25f;
        return Math.max(d, hw + 0.6f);
    }

    /** 沿賽道每公尺最多變化 0.3 m（原版 ero）。 */
    private float[] ero(float[] a) {
        float[] o = new float[n];
        float sl = 0.3f * ds;
        int K2 = (int) Math.ceil((def.wall - hw) / sl) + 1;
        for (int i = 0; i < n; i++) {
            float m = 1e9f;
            for (int k = -K2; k <= K2; k++) m = Math.min(m, a[((i + k) % n + n) % n] + Math.abs(k) * sl);
            o[i] = m;
        }
        return o;
    }

    /** 彎道內側的護牆不可超過曲率中心，否則緩衝區會自己折疊（原版 limit，非維修區版本）。 */
    private float[] limit(float[] raw, int sgn, float[] kl) {
        float[] a = new float[n];
        System.arraycopy(raw, 0, a, 0, n);
        int w = 3;
        for (int i = 0; i < n; i++) {
            float km = 0;
            for (int k = -w; k <= w; k++) {
                float q = kl[((i + k) % n + n) % n];
                if (Math.abs(q) > Math.abs(km)) km = q;
            }
            if (Math.abs(km) > 1e-4f && km * sgn < 0) {
                float R = 1 / Math.abs(km);
                a[i] = Math.min(a[i], Math.max(hw + 1.5f, Math.max(0.76f * R, Math.min(hw + 1.2f, 0.9f * R))));
            }
        }
        return smooth(ero(a), 2);
    }

    // =====================================================================
    // 步驟 4：地形模型
    // =====================================================================

    private void buildTerrainModel() {
        tcell = MathUtil.clamp((Math.max(maxX - minX, maxZ - minZ) + 900) / 300, 6, 12);
        caph = new LongMap<>();
        for (int i = 0; i < n; i += 2) {
            long key = hashKey((int) Math.floor(px[i] / 30), (int) Math.floor(pz[i] / 30));
            com.badlogic.gdx.utils.FloatArray l = caph.get(key);
            if (l == null) { l = new com.badlogic.gdx.utils.FloatArray(); caph.put(key, l); }
            float lo = py[i] - 0.45f; // 沒有傾斜彎：左右兩側同高
            l.add(px[i]); l.add(pz[i]); l.add(lo); l.add(wl[i] + 1); l.add(wr[i] + 1);
            l.add(nx[i]); l.add(nz[i]); l.add(lo); l.add(py[i] - 0.45f);
        }
        int cnt = (n + 5) / 6;
        tsx = new float[cnt]; tsz = new float[cnt]; tsy = new float[cnt];
        int k = 0;
        for (int i = 0; i < n; i += 6) {
            tsx[k] = px[i]; tsz[k] = pz[i]; tsy[k] = py[i];
            k++;
        }
    }

    /**
     * 地形高度（原版 terrainH）：沿線取樣點反距離加權（權重 1/(d+20)^4），離賽道 150～450 m 漸漸回到平均高度；
     * 再限制成不高過附近路面（每公尺最多升 0.7 m，從緩衝區外 1 m 起算），也不低成深坑（每公尺最多降 0.5 m）。
     */
    public float terrainH(float x, float z) {
        double best = 1e18, sw = 0, sy = 0;
        for (int k = 0; k < tsx.length; k++) {
            double dx = x - tsx[k], dz = z - tsz[k], d2 = dx * dx + dz * dz;
            if (d2 < best) best = d2;
            double e = Math.sqrt(d2) + 20, w = 1 / (e * e * e * e);
            sw += w;
            sy += w * tsy[k];
        }
        double dn = Math.sqrt(best), f = MathUtil.clamp((dn - 150) / 300, 0, 1);
        double h = MathUtil.lerp(sy / sw, havg, f * f * (3 - 2 * f));
        double cap = 1e9, flo = -1e9;
        int gx = (int) Math.floor(x / 30), gz = (int) Math.floor(z / 30);
        for (int a = -3; a <= 3; a++) {
            for (int b = -3; b <= 3; b++) {
                com.badlogic.gdx.utils.FloatArray l = caph.get(hashKey(gx + a, gz + b));
                if (l == null) continue;
                float[] v = l.items;
                for (int q = 0; q < l.size; q += 9) {
                    double d = Math.hypot(x - v[q], z - v[q + 1]);
                    boolean lf = (x - v[q]) * v[q + 5] + (z - v[q + 1]) * v[q + 6] > 0;
                    double e = Math.max(0, d - (lf ? v[q + 3] : v[q + 4]));
                    double y = lf ? v[q + 2] : v[q + 7];
                    double c = y + 0.7 * e;
                    if (c < cap) cap = c;
                    double fl = y - (y > v[q + 8] + 0.01 ? 0.4 : 1) - 0.5 * e;
                    if (fl > flo) flo = fl;
                }
            }
        }
        return (float) Math.min(Math.max(h, flo), cap);
    }

    // =====================================================================
    // 查詢函式（物理、相機、網格產生共用）
    // =====================================================================

    /** s 折回 [0, 一圈長)。 */
    public float wrapS(float s) {
        float r = s % tl;
        return r < 0 ? r + tl : r;
    }

    /** 取樣點 i 與 i+1 之間比例 t 處的路面高度（Catmull-Rom，原版 surfY）。 */
    public float surfY(int i, float t) {
        if (t == 0) return py[i];
        float a = py[(i - 1 + n) % n], b = py[i], c = py[(i + 1) % n], d = py[(i + 2) % n];
        return 0.5f * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (-a + 3 * b - 3 * c + d) * t * t * t);
    }

    /** 沿賽道內插陣列（原版 lerpS）。 */
    public float lerpS(float[] arr, float s) {
        s = wrapS(s);
        float f = s / ds;
        int i = (int) Math.floor(f) % n;
        return MathUtil.lerp(arr[i], arr[(i + 1) % n], f - (float) Math.floor(f));
    }

    /** 賽道座標 (s, d) → 世界座標 x, y, z 與該處航向 h（原版 at）。 */
    public TrackPos at(float s, float d, TrackPos out) {
        s = wrapS(s);
        float f = s / ds;
        int i = (int) Math.floor(f) % n, j = (i + 1) % n;
        float t = f - (float) Math.floor(f);
        float x = MathUtil.lerp(px[i], px[j], t), z = MathUtil.lerp(pz[i], pz[j], t);
        float ttx = MathUtil.lerp(tx[i], tx[j], t), ttz = MathUtil.lerp(tz[i], tz[j], t);
        float l = MathUtil.hypot(ttx, ttz);
        ttx /= l; ttz /= l;
        out.x = x + ttz * d;
        out.z = z - ttx * d;
        out.y = surfY(i, t);
        out.h = (float) Math.atan2(ttx, ttz);
        out.i = i;
        out.t = t;
        out.tx = ttx;
        out.tz = ttz;
        out.s = s;
        out.d = d;
        return out;
    }

    /** 在 guess 前後 win 個取樣點內找最近的點。 */
    public int nearest(float x, float z, int guess, int win) {
        float best = Float.MAX_VALUE;
        int bi = guess;
        for (int k = -win; k <= win; k++) {
            int i = ((guess + k) % n + n) % n;
            float dx = x - px[i], dz = z - pz[i], d = dx * dx + dz * dz;
            if (d < best) { best = d; bi = i; }
        }
        return bi;
    }

    /** 在整圈裡找最近的點（不知道車在哪裡時用，例如重置）。 */
    public int nearestAll(float x, float z) {
        return nearest(x, z, n / 2, n / 2);
    }

    /**
     * 世界座標 → 賽道座標（原版 trackPos）：以牛頓法解「點到中心線的垂足」，
     * 基準點與切線都在兩取樣點之間內插，和 {@link #at} 互為反函式。guess = 上一次的取樣點索引。
     */
    public TrackPos trackPos(float x, float z, int guess, TrackPos out) {
        int i = nearest(x, z, guess, 24);
        if ((x - px[i]) * tx[i] + (z - pz[i]) * tz[i] < 0) i = (i - 1 + n) % n;
        float t = 0.5f, bx = 0, bz = 0, ttx = 0, ttz = 1;
        for (int it = 0; it < 8; it++) {
            int j = (i + 1) % n;
            bx = px[i] + (px[j] - px[i]) * t;
            bz = pz[i] + (pz[j] - pz[i]) * t;
            ttx = tx[i] + (tx[j] - tx[i]) * t;
            ttz = tz[i] + (tz[j] - tz[i]) * t;
            float l = MathUtil.hypot(ttx, ttz);
            if (l == 0) l = 1;
            ttx /= l; ttz /= l;
            float ex = x - bx, ez = z - bz, f = ex * ttx + ez * ttz;
            if (Math.abs(f) < 1e-5f) break;
            float fp = -((px[j] - px[i]) * ttx + (pz[j] - pz[i]) * ttz) + (ex * (tx[j] - tx[i]) + ez * (tz[j] - tz[i]));
            float tn = t - f / (fp < -1e-3f ? fp : -ds);
            if (tn < 0 && it < 6) { i = (i - 1 + n) % n; t = Math.min(1, tn + 1); continue; }
            if (tn > 1 && it < 6) { i = j; t = Math.max(0, tn - 1); continue; }
            t = MathUtil.clamp(tn, 0, 1);
        }
        out.i = i;
        out.t = t;
        out.tx = ttx;
        out.tz = ttz;
        out.s = wrapS((i + t) * ds);
        out.d = (x - bx) * ttz - (z - bz) * ttx;
        return out;
    }

    private final TrackPos tmpGround = new TrackPos();

    /** 賽道座標 (s, d) 處的地面高度（路面、路緣石、緩衝區共用同一個橫截面平面，原版 groundY）。 */
    public float groundY(float s, float d) {
        return at(s, d, tmpGround).y;
    }

    /** 世界座標處的地面高度（車輪接地點用）。 */
    public float groundAt(float x, float z, int guess) {
        trackPos(x, z, guess, tmpGround);
        return groundY(tmpGround.s, tmpGround.d);
    }
}
