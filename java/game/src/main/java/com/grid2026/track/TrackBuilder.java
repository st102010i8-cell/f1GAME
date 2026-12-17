package com.grid2026.track;

import com.grid2026.ai.RacingLine;
import com.grid2026.car.Team;
import com.grid2026.util.CellMap;
import com.grid2026.util.DoubleList;
import com.grid2026.util.IntList;
import com.grid2026.util.JsMath;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.f32;
import static com.grid2026.util.JsMath.hypot;
import static com.grid2026.util.JsMath.lerp;

/**
 * 由賽道定義與中心線座標建出整條賽道（逐行移植自原 js/core.js loadTrackCore）。
 *
 * <p>步驟：Catmull-Rom 取樣中心線 → 每 2.5 m 一點 → 去掉路面跟不上的急折 → 切線、法線、曲率 →
 * 窄街段路寬 → 賽車線 → 高低差（平滑、坡度限制）→ 傾斜彎 → 立體交叉 → 護牆距離 → 維修區 →
 * 急彎內側扇形看台區 → 直道模式區 → 坡度與縱向曲率 → 地形資料。
 *
 * <p>JS 版的陣列多是 Float32Array，每次寫入都四捨五入成 32 位元浮點數：這裡寫入時一律經過 {@link JsMath#f32}，
 * 所以每個值都和 JS 版逐位元相同（物理、電腦車、圈速才會和原版一致）。
 * 寫法注意（TeaVM）：+ 的右邊不放加減的括號、* 的右邊不放乘除的括號（TeaVM 會把括號拿掉），需要時把括號那項放左邊。
 */
public final class TrackBuilder {
    private TrackBuilder() {
    }

    /** 高低差每公尺最多改變的坡度（原 SLOPE_DG）。 */
    static final double SLOPE_DG = 0.0015;
    /** 短起伏的判斷：兩個轉折點距離小於 WIG_L 公尺、高度差大於 WIG_H 公尺。 */
    static final double WIG_L = 30, WIG_H = 0.005;

    /** 2.19 加入的五條賽道（地形資料的高度）各自的平滑寬度、最大坡度與校正後的總高低差（原 ELEV_FIX）。 */
    static double[] elevFix(String id) {
        switch (id) {
            case "us-2012": return new double[]{12, 0.115, 0};
            case "az-2016": return new double[]{12, 0.09, 26.8};
            case "nl-1948": return new double[]{12, 0.06, 0};
            case "sg-2008": return new double[]{20, 0.02, 0};
            case "sa-2021": return new double[]{20, 0.02, 0};
            default: return null;
        }
    }

    // ---- 建造中的狀態（與 JS 版的全域變數同名） ----
    private TrackDef def;
    private int N;
    private double DS, TL, HW;
    private double[] PX, PZ, PY, TX, TZ, NX, NZ, K, KS, HWA, NRE, NRG, BK, WL, WR;
    private int[] NRW, BKSTEEP, XN, BR;
    private TrackData T;

    /** 建出賽道。def.pitA 沒有指定時會算出來寫回 def（與 JS 版相同）。 */
    public static TrackData build(TrackDef def) {
        return new TrackBuilder().run(def);
    }

    private double wrapS(double s) {
        return ((s % TL) + TL) % TL;
    }

    private int cdist(int i, int j) {
        int d = Math.abs(i - j);
        return Math.min(d, N - d);
    }

    private double[] smooth(double[] src, int w) {
        return RacingLine.smooth(src, w, N);
    }

    /** 中心線控制點的向心 Catmull-Rom 取樣（原 crSample），傳回 {xs, zs}。 */
    static double[][] crSample(double[] pts) {
        int n = pts.length / 2;
        DoubleList xs = new DoubleList(n * 40), zs = new DoubleList(n * 40);
        double[] A1 = new double[2], A2 = new double[2], A3 = new double[2], B1 = new double[2], B2 = new double[2], C = new double[2];
        for (int i = 0; i < n; i++) {
            int i0 = (i - 1 + n) % n, i2 = (i + 1) % n, i3 = (i + 2) % n;
            double p0x = pts[2 * i0], p0z = pts[2 * i0 + 1], p1x = pts[2 * i], p1z = pts[2 * i + 1];
            double p2x = pts[2 * i2], p2z = pts[2 * i2 + 1], p3x = pts[2 * i3], p3z = pts[2 * i3 + 1];
            double t0 = 0;
            double t1 = t0 + Math.sqrt(Math.max(hypot(p1x - p0x, p1z - p0z), 1e-3));
            double t2 = t1 + Math.sqrt(Math.max(hypot(p2x - p1x, p2z - p1z), 1e-3));
            double t3 = t2 + Math.sqrt(Math.max(hypot(p3x - p2x, p3z - p2z), 1e-3));
            int seg = (int) Math.max(2, Math.ceil(hypot(p2x - p1x, p2z - p1z)));
            for (int k = 0; k < seg; k++) {
                double t = t1 + (t2 - t1) * k / seg;
                f(p0x, p0z, p1x, p1z, t0, t1, t, A1);
                f(p1x, p1z, p2x, p2z, t1, t2, t, A2);
                f(p2x, p2z, p3x, p3z, t2, t3, t, A3);
                f(A1[0], A1[1], A2[0], A2[1], t0, t2, t, B1);
                f(A2[0], A2[1], A3[0], A3[1], t1, t3, t, B2);
                f(B1[0], B1[1], B2[0], B2[1], t1, t2, t, C);
                xs.add(C[0]);
                zs.add(C[1]);
            }
        }
        return new double[][]{xs.toArray(), zs.toArray()};
    }

    private static void f(double ax, double az, double bx, double bz, double ta, double tb, double t, double[] out) {
        out[0] = (tb - t) / (tb - ta) * ax + (t - ta) / (tb - ta) * bx;
        out[1] = (tb - t) / (tb - ta) * az + (t - ta) / (tb - ta) * bz;
    }

    /** 坡度的變化每公尺最多 SLOPE_DG：彎得比這更急的點往鄰點拉（原 limitGrade）。 */
    private void limitGrade() {
        double lim = SLOPE_DG * DS * DS;
        for (int it = 0; it < 3000; it++) {
            double worst = 0;
            for (int i = 0; i < N; i++) {
                int a = (i - 1 + N) % N, c = (i + 1) % N;
                double d2 = PY[a] - 2 * PY[i] + PY[c], ex = Math.abs(d2) - lim;
                if (ex > 0) {
                    PY[i] = f32(PY[i] + JsMath.sign(d2) * ex * 0.5);
                    if (ex > worst) worst = ex;
                }
            }
            if (worst < lim * 0.002) break;
        }
    }

    /** 沿整圈的高斯低通（原 gaussLoop），結果是 Float32。 */
    private double[] gaussLoop(double[] a, double sig) {
        int n = a.length, r = (int) Math.ceil(3 * sig / DS);
        double[] w = new double[2 * r + 1];
        double sw = 0;
        for (int k = -r; k <= r; k++) {
            w[k + r] = f32(Math.exp(-0.5 * Math.pow(k * DS / sig, 2)));
            sw += w[k + r];
        }
        double[] o = new double[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            for (int k = -r; k <= r; k++) sum += w[k + r] * a[(i + k + n) % n];
            o[i] = f32(sum / sw);
        }
        return o;
    }

    /** 短起伏的範圍（原 wiggleSpans），每筆 [起點, 終點]（取樣點，可超出 0..N）。 */
    private int[][] wiggleSpans(int pad) {
        IntList ext = new IntList();
        for (int i = 0; i < N; i++) {
            double a = PY[(i - 1 + N) % N], b = PY[i], c = PY[(i + 1) % N];
            if ((b > a && b >= c) || (b < a && b <= c)) ext.add(i);
        }
        IntList sa = new IntList(), sb = new IntList();
        for (int k = 1; k < ext.size(); k++) {
            int i0 = ext.get(k - 1), i1 = ext.get(k);
            if ((i1 - i0) * DS < WIG_L && Math.abs(PY[i1] - PY[i0]) > WIG_H) {
                int a = i0 - (int) Math.ceil(pad / DS), b = i1 + (int) Math.ceil(pad / DS);
                int L = sa.size() - 1;
                if (L >= 0 && a <= sb.get(L)) sbSet(sb, L, b);
                else {
                    sa.add(a);
                    sb.add(b);
                }
            }
        }
        int[][] r = new int[sa.size()][];
        for (int k = 0; k < r.length; k++) r[k] = new int[]{sa.get(k), sb.get(k)};
        return r;
    }

    private static void sbSet(IntList l, int idx, int v) {
        // IntList 沒有 set：重建最後一筆（只會改最後一筆）
        int[] all = l.toArray();
        all[idx] = v;
        l.clear();
        for (int x : all) l.add(x);
    }

    /** 去掉短起伏：範圍內換成一條平順的三次 Hermite 曲線，再做一次坡度限制（原 dewiggle）。 */
    private boolean dewiggle() {
        boolean touched = false;
        for (int pass = 0; pass < 6; pass++) {
            int[][] sp = wiggleSpans(20 + pass * 10);
            if (sp.length == 0) break;
            touched = true;
            for (int[] s : sp) {
                int a = s[0], b = s[1];
                double L = (b - a) * DS, y0 = yAt(a), y1 = yAt(b), m0 = gAt(a - 1), m1 = gAt(b + 1);
                for (int k = a + 1; k < b; k++) {
                    double t = (double) (k - a) / (b - a), t2 = t * t, t3 = t2 * t;
                    PY[(k % N + N) % N] = f32((2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * L * m0 + (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * L * m1);
                }
            }
            limitGrade();
        }
        return touched;
    }

    private double yAt(int k) {
        return PY[(k % N + N) % N];
    }

    private double gAt(int k) {
        int i = (k % N + N) % N;
        return (PY[(i + 1) % N] - PY[(i - 1 + N) % N]) / (2 * DS);
    }

    /** 相鄰兩點的坡度最多 g：超過的兩點平均往中間拉（整圈平均高度不變；原 capGrade）。 */
    private void capGrade(double g) {
        double lim = g * DS;
        for (int it = 0; it < 4000; it++) {
            double worst = 0;
            for (int i = 0; i < N; i++) {
                int j = (i + 1) % N;
                double d = PY[j] - PY[i], ex = Math.abs(d) - lim;
                if (ex > 0) {
                    double m = JsMath.sign(d) * ex * 0.5;
                    PY[i] = f32(PY[i] + m);
                    PY[j] = f32(PY[j] - m);
                    if (ex > worst) worst = ex;
                }
            }
            if (worst < lim * 0.002) break;
        }
    }

    // ---- 護牆 ----
    private int sep;
    private double minW;

    /** 離中心線 d（side 側）的點是否比較靠近別的賽道段（加 m 的間隔；hg：每公尺高度差再多留的間隔；原 nearer）。 */
    private boolean nearer(int i, double side, double d, double m, double hg) {
        double px = PX[i] + NX[i] * d * side, pz = PZ[i] + NZ[i] * d * side, r = d + m;
        boolean[] hit = {false};
        T.forNear(px, pz, r + hg * 12, j -> {
            if (cdist(i, j) > sep && BR[j] == 0) {
                double rr = r + hg * Math.min(12, Math.abs(PY[i] - PY[j]));
                if (Math.pow(px - PX[j], 2) + Math.pow(pz - PZ[j], 2) < rr * rr) {
                    hit[0] = true;
                    return true;
                }
            }
            return false;
        });
        return hit[0];
    }

    private double wallFor(int i, double side) {
        if (BR[i] != 0) return minW;
        if (NRE[i] > 0) {
            double g = NRG[i];
            double d = HWA[i] + g;
            while (d > HWA[i] + g - 0.3 && nearer(i, side, d, 0.7, 0)) d -= 0.1;
            if (NRE[i] >= 0.999) return d;
            return lerp(wallOpen(i, side), d, NRE[i]);
        }
        return wallOpen(i, side);
    }

    private double wallOpen(int i, double side) {
        double d = def.wall;
        while (d > minW && nearer(i, side, d, 1.6, 1.6)) d -= 0.5;
        if (d > minW || !nearer(i, side, d, 1.6, 0)) return Math.max(d, minW);
        d = minW;
        while (d > HW + 0.6 && nearer(i, side, d, 0.7, 0)) d -= 0.25;
        return Math.max(d, HW + 0.6);
    }

    /** 寬度沿賽道每公尺最多變 0.3 m（原 ero）。 */
    private double[] ero(double[] a) {
        double[] o = new double[N];
        double sl = 0.3 * DS;
        int K2 = (int) Math.ceil((def.wall - HW) / sl) + 1;
        for (int i = 0; i < N; i++) {
            double m = 1e9;
            for (int k = -K2; k <= K2; k++) m = Math.min(m, a[(i + k + N) % N] + Math.abs(k) * sl);
            o[i] = f32(m);
        }
        return o;
    }

    private double[] Kl;
    private double pitAv, pitBv;

    private boolean inPitZone(int i) {
        return wrapS(i * DS + pitBv) <= pitBv + pitAv;
    }

    /** 彎道內側的護牆不能超過該處的曲率中心（原 limit）。 */
    private double[] limit(double[] raw, double sgn, boolean pitOld) {
        double[] a = raw.clone();
        for (int i = 0; i < N; i++) {
            boolean old = pitOld && inPitZone(i);
            double[] src = old ? KS : Kl;
            int w = old ? 4 : 3;
            double km = 0;
            for (int k = -w; k <= w; k++) {
                double q = src[(i + k + N) % N];
                if (Math.abs(q) > Math.abs(km)) km = q;
            }
            if (Math.abs(km) > 1e-4 && km * sgn < 0) {
                double R = 1 / Math.abs(km);
                a[i] = f32(Math.min(a[i], Math.max(HW + 1.5, old ? Math.max(HW + 1.2, 0.85 * R) : Math.max(0.76 * R, Math.min(HW + 1.2, 0.9 * R)))));
            }
        }
        return smooth(ero(a), 2);
    }

    // ---- 維修區 ----
    private double pitA0, pitLen;

    private int ix(double s0) {
        return ((int) Math.floor(wrapS(pitA0 + s0) / DS)) % N;
    }

    private boolean hitCorr(int i, double side, double d, double m) {
        double px = PX[i] + NX[i] * d * side, pz = PZ[i] + NZ[i] * d * side;
        boolean[] hit = {false};
        T.forNear(px, pz, def.wall + m + 2, j -> {
            if (cdist(i, j) > sep && BR[j] == 0 && hypot(px - PX[j], pz - PZ[j]) < Math.max(WL[j], WR[j]) + m) {
                hit[0] = true;
                return true;
            }
            return false;
        });
        return hit[0];
    }

    private double room(double side) {
        double[] W = side > 0 ? WL : WR;
        double m = HW + 13;
        for (double s0 = 55; s0 <= pitLen - 55; s0 += DS * 2) {
            int i = ix(s0);
            if (W[i] < def.wall - 0.5) m = Math.min(m, W[i]);
            double d = m;
            while (d > HW + 4 && hitCorr(i, side, d + 6, 1.5)) d -= 0.5;
            m = d;
        }
        return m;
    }

    private static double sm(double x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private TrackData run(TrackDef d) {
        def = d;
        T = new TrackData();
        T.def = d;
        HW = d.hw;
        T.hw = d.hw;
        T.runoff = d.run;
        double[][] xz = crSample(TrackGeo.pts(d.id));
        double[] xs = xz[0], zs = xz[1];
        int n0 = xs.length;
        double[] cs = new double[n0 + 1];
        for (int i = 0; i < n0; i++) {
            int j = (i + 1) % n0;
            cs[i + 1] = cs[i] + hypot(xs[j] - xs[i], zs[j] - zs[i]);
        }
        TL = cs[n0];
        N = (int) Math.floor(TL / 2.5 + 0.5);
        DS = TL / N;
        PX = new double[N];
        PZ = new double[N];
        PY = new double[N];
        TX = new double[N];
        TZ = new double[N];
        NX = new double[N];
        NZ = new double[N];
        {
            int k = 0;
            for (int i = 0; i < N; i++) {
                double s = i * DS;
                while (cs[k + 1] < s) k++;
                double t = (s - cs[k]) / Math.max(1e-6, cs[k + 1] - cs[k]);
                int j = (k + 1) % n0;
                PX[i] = f32(lerp(xs[k], xs[j], t));
                PZ[i] = f32(lerp(zs[k], zs[j], t));
            }
        }
        // 路面跟不上的急折：轉彎半徑小於 HW+2.5 m 的點往鄰點拉，直到沒有為止，然後重新等距取樣
        {
            double Rmin = HW + 2.5;
            boolean moved = false;
            for (int it = 0; it < 600; it++) {
                int bad = 0;
                for (int i = 0; i < N; i++) {
                    int h = (i - 1 + N) % N, j = (i + 1) % N;
                    double ax = PX[i] - PX[h], az = PZ[i] - PZ[h], bx = PX[j] - PX[i], bz = PZ[j] - PZ[i];
                    double ang = Math.abs(Math.atan2(ax * bz - az * bx, ax * bx + az * bz)), len = (hypot(ax, az) + hypot(bx, bz)) / 2;
                    if (ang * Rmin > len) {
                        bad++;
                        PX[i] = f32(PX[i] + ((PX[h] + PX[j]) / 2 - PX[i]) * 0.5);
                        PZ[i] = f32(PZ[i] + ((PZ[h] + PZ[j]) / 2 - PZ[i]) * 0.5);
                    }
                }
                if (bad == 0) break;
                moved = true;
            }
            if (moved) {
                double[] qx = PX.clone(), qz = PZ.clone(), c2 = new double[N + 1];
                for (int i = 0; i < N; i++) {
                    int j = (i + 1) % N;
                    c2[i + 1] = c2[i] + hypot(qx[j] - qx[i], qz[j] - qz[i]);
                }
                TL = c2[N];
                DS = TL / N;
                int m = 0;
                for (int i = 0; i < N; i++) {
                    double s0 = i * DS;
                    while (c2[m + 1] < s0) m++;
                    double t = (s0 - c2[m]) / Math.max(1e-9, c2[m + 1] - c2[m]);
                    int j = (m + 1) % N;
                    PX[i] = f32(lerp(qx[m], qx[j], t));
                    PZ[i] = f32(lerp(qz[m], qz[j], t));
                }
            }
        }
        for (int i = 0; i < N; i++) {
            int j = (i + 1) % N, h = (i - 1 + N) % N;
            double tx = PX[j] - PX[h], tz = PZ[j] - PZ[h];
            double l = hypot(tx, tz);
            if (l == 0 || Double.isNaN(l)) l = 1;
            tx /= l;
            tz /= l;
            TX[i] = f32(tx);
            TZ[i] = f32(tz);
            NX[i] = f32(tz);
            NZ[i] = f32(-tx);
        }
        K = new double[N];
        for (int i = 0; i < N; i++) {
            int j = (i + 1) % N;
            K[i] = f32(Math.atan2(TX[i] * TZ[j] - TZ[i] * TX[j], TX[i] * TX[j] + TZ[i] * TZ[j]) / DS);
        }
        KS = smooth(K, 8);
        // 窄街段：入口與出口各一段平順的過渡（預設 30 m），NRE = 進入程度、NRG = 路緣到護欄
        HWA = new double[N];
        java.util.Arrays.fill(HWA, f32(HW));
        NRW = new int[N];
        NRE = new double[N];
        NRG = new double[N];
        for (TrackDef.Narrow nr : d.narrow) {
            double a = nr.a * TL, b = nr.b * TL, ramp = JsMath.or(nr.ramp, 30);
            for (int i = 0; i < N; i++) {
                double x = i * DS, w = clamp(Math.min(x - a, b - x) / ramp + 0.5, 0, 1);
                if (w > 0) {
                    double e = w * w * (3 - 2 * w);
                    HWA[i] = f32(Math.min(HWA[i], lerp(HW, nr.hw, e)));
                    if (e > NRE[i]) {
                        NRE[i] = f32(JsMath.truthy(nr.ramp) ? e : e > 0.5 ? 1 : 0);
                        NRG[i] = f32(JsMath.or(nr.gap, 0.9));
                    }
                    if (e > 0.5) NRW[i] = 1;
                }
            }
        }
        T.n = N;
        T.ds = DS;
        T.tl = TL;
        T.px = PX;
        T.pz = PZ;
        double[] line = RacingLine.line(N, DS, PX, PZ, NX, NZ, HWA, K);
        for (int i = 0; i < N; i++) line[i] = f32(line[i]);
        T.line = line;
        CellMap<IntList> hash = new CellMap<>();
        for (int i = 0; i < N; i++) {
            int gx = (int) Math.floor(PX[i] / 12), gz = (int) Math.floor(PZ[i] / 12);
            IntList l = hash.get(gx, gz);
            if (l == null) hash.put(gx, gz, l = new IntList());
            l.add(i);
        }
        T.hash = hash;
        {
            double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
            for (int i = 0; i < N; i++) {
                x0 = Math.min(x0, PX[i]);
                x1 = Math.max(x1, PX[i]);
                z0 = Math.min(z0, PZ[i]);
                z1 = Math.max(z1, PZ[i]);
            }
            T.cx = (x0 + x1) / 2;
            T.cz = (z0 + z1) / 2;
            T.rad = hypot(x1 - x0, z1 - z0) / 2;
            T.bb = new double[]{x0, x1, z0, z1};
        }
        // 高低差：第 k 個值在起跑線後 k/K 圈，Catmull-Rom 內插；舊賽道（遙測）平滑兩次＋坡度限制，2.19 的五條另外處理
        {
            double[] ev = TrackGeo.elev(d.id);
            if (ev != null) {
                int Kn = ev.length;
                double[] rawY = new double[N];
                for (int i = 0; i < N; i++) {
                    double f = i * DS / TL * Kn;
                    int a = ((int) Math.floor(f)) % Kn, b = (a + 1) % Kn;
                    double t = f - Math.floor(f), e0 = ev[(a - 1 + Kn) % Kn], e1 = ev[a], e2 = ev[b], e3 = ev[(b + 1) % Kn];
                    rawY[i] = f32(0.5 * ((2 * e1) + (-e0 + e2) * t + (2 * e0 - 5 * e1 + 4 * e2 - e3) * t * t + (-e0 + 3 * e1 - 3 * e2 + e3) * t * t * t));
                }
                double[] F = elevFix(d.id);
                if (F == null) {
                    PY = smooth(smooth(rawY, 5), 5);
                    limitGrade();
                } else {
                    double[] y = gaussLoop(rawY, F[0]);
                    if (F[2] != 0) {
                        double mn = 1e9, mx = -1e9;
                        for (int i = 0; i < N; i++) {
                            mn = Math.min(mn, y[i]);
                            mx = Math.max(mx, y[i]);
                        }
                        double k = F[2] / Math.max(0.01, mx - mn);
                        for (int i = 0; i < N; i++) y[i] = f32(mn + (y[i] - mn) * k);
                    }
                    PY = y;
                    for (int r = 0; r < 6; r++) {
                        capGrade(F[1]);
                        limitGrade();
                    }
                }
            }
        }
        // 傾斜彎：BK = tan(角度)，彎外側高；進彎前 40 m 起漸增、出彎後 40 m 內漸減（smoothstep）
        BK = new double[N];
        BKSTEEP = new int[N];
        for (TrackDef.Bank B : d.bank) {
            double a = B.a * TL, b = B.b * TL, ramp = 40, span = b - a + 2 * ramp;
            double ks = 0;
            for (int i = (int) Math.floor(a / DS); i < b / DS; i++) ks += KS[i % N];
            double sg = JsMath.or(JsMath.sign(ks), 1), tb = Math.tan(B.deg * Math.PI / 180);
            double aStart = a - ramp;
            for (int i = 0; i < N; i++) {
                double u = ((i * DS - aStart) % TL + TL) % TL;
                if (u >= span) continue;
                double w = clamp(Math.min(u, span - u) / ramp, 0, 1), v = sg * tb * w * w * (3 - 2 * w);
                if (Math.abs(v) > Math.abs(BK[i])) {
                    BK[i] = f32(v);
                    if (B.steep) BKSTEEP[i] = 1;
                }
            }
        }
        // 立體交叉（8 字形）：較高的一段變成橋，不夠高就補到可以通過的淨高
        XN = new int[N];
        BR = new int[N];
        {
            IntList ca = new IntList(), cb = new IntList();
            for (int i = 0; i < N; i += 2) {
                final int fi = i;
                T.forNear(PX[i], PZ[i], 5, j -> {
                    if (j > fi && cdist(fi, j) > 300 && Math.pow(PX[fi] - PX[j], 2) + Math.pow(PZ[fi] - PZ[j], 2) < 25) {
                        boolean near = false;
                        for (int c = 0; c < cb.size(); c++) if (cdist(cb.get(c), j) < 120) near = true;
                        if (!near) {
                            ca.add(fi);
                            cb.add(j);
                        }
                    }
                    return false;
                });
            }
            for (int c = 0; c < ca.size(); c++) {
                int a = ca.get(c), b = cb.get(c);
                int hi = PY[a] >= PY[b] ? a : b, lo = hi == a ? b : a;
                double gap = PY[hi] - PY[lo], need = 7.5 - gap;
                for (int i = 0; i < N; i++) {
                    double dd = cdist(i, hi) * DS;
                    if (need > 0 && dd < 250) PY[i] = f32(PY[i] + need * (dd < 50 ? 1 : 0.5 + 0.5 * Math.cos(Math.PI * (dd - 50) / 200)));
                    if (dd < 75) BR[i] = 1;
                }
                for (int i = 0; i < N; i++) if (hypot(PX[i] - PX[hi], PZ[i] - PZ[hi]) < 45) XN[i] = 1;
            }
            if (ca.size() > 0) limitGrade();
        }
        dewiggle();
        T.py = PY;
        // 護牆距離：別的賽道段靠近的地方往內縮
        sep = (int) Math.ceil(1.7 * (def.wall + HW + 6) / DS);
        minW = HW + JsMath.or(def.tight, 4);
        double[] wl = new double[N], wr = new double[N];
        for (int i = 0; i < N; i++) {
            wl[i] = f32(wallFor(i, 1));
            wr[i] = f32(wallFor(i, -1));
        }
        // 陡傾斜彎的緩衝區保持短（低的內側更短）
        for (int i = 0; i < N; i++)
            if (Math.abs(BK[i]) > 0.02 && BKSTEEP[i] != 0) {
                double f = clamp(Math.abs(BK[i]) / 0.2, 0, 1), hi = lerp(def.wall, HW + 6, f), lo = lerp(def.wall, HW + 3.5, f);
                wl[i] = f32(Math.min(wl[i], Math.max(HW + 3, BK[i] > 0 ? hi : lo)));
                wr[i] = f32(Math.min(wr[i], Math.max(HW + 3, BK[i] < 0 ? hi : lo)));
            }
        // 維修區出口：起跑直道上，第一個真正的彎前 30 m，離起跑線 150–320 m
        if (!JsMath.truthy(def.pitA)) {
            double dd = 150;
            for (double s0 = 0; s0 <= 420; s0 += DS) {
                if (Math.abs(KS[((int) Math.floor(s0 / DS)) % N]) > 1.0 / 170) {
                    dd = s0 - 30;
                    break;
                }
                dd = s0;
            }
            def.pitA = Math.floor(clamp(dd, 150, 320) / 5 + 0.5) * 5;
        }
        Kl = smooth(K, 1);
        pitBv = JsMath.or(def.pitB, 230);
        pitAv = JsMath.or(def.pitA, 150);
        double[] WLn = limit(wl, 1, false), WRn = limit(wr, -1, false);
        WL = limit(wl, 1, true);
        WR = limit(wr, -1, true);
        // 起跑直道旁的維修區：維修牆、快車道、工作道與車隊車位，車庫在後面
        pitA0 = wrapS(-pitBv);
        pitLen = pitBv + pitAv;
        double Tw = 55;
        double r1 = room(1), r2 = room(-1);
        double side = JsMath.truthy(def.pit) ? def.pit : (r2 > r1 + 1.5 ? -1 : 1);
        double front = Math.min(HW + 11.5, JsMath.truthy(def.pit) ? (side > 0 ? r1 : r2) : Math.max(r1, r2));
        if (side > 0) WR = WRn;
        else WL = WLn;
        // 急彎：內側沒有護牆與緩衝區帶，整個內場變成一片以輪胎堆為中心的扇形地面
        int[] TGL = new int[N], TGR = new int[N];
        java.util.ArrayList<TrackData.Hub> hubs = new java.util.ArrayList<>();
        for (int sdi = 0; sdi < 2; sdi++) {
            double sd = sdi == 0 ? 1 : -1;
            double[] W = sd > 0 ? WL : WR;
            int[] Tg = sd > 0 ? TGL : TGR;
            int st = 0;
            while (st < N && cand(st, sd, W, side)) st++;
            if (st == N) continue;
            for (int c = 1; c <= N; c++) {
                int i0 = (st + c) % N;
                if (!cand(i0, sd, W, side)) continue;
                int len = 0;
                while (len < N && cand((i0 + len) % N, sd, W, side)) len++;
                double kmax = 0;
                for (int q = 0; q < len; q++) kmax = Math.max(kmax, Math.abs(KS[(i0 + q) % N]));
                if (kmax > 1.0 / 34 && len * DS > 10) {
                    double[] hub = null;
                    for (int trim = 0; trim <= Math.min(8, (len - 6) >> 1) && hub == null; trim++) {
                        int s0 = (i0 + trim) % N, l0 = len - 2 * trim;
                        java.util.ArrayList<double[]> cands = new java.util.ArrayList<>();
                        {
                            int a = (s0 - 1 + N) % N, b = (s0 + l0) % N;
                            double anx = NX[a] * sd, anz = NZ[a] * sd, bnx = NX[b] * sd, bnz = NZ[b] * sd, ex = PX[b] - PX[a], ez = PZ[b] - PZ[a], den = anx * bnz - anz * bnx;
                            if (Math.abs(den) > 0.2) {
                                double t = (ex * bnz - ez * bnx) / den, u = (ex * anz - ez * anx) / den;
                                if (t > HW + 4 && u > HW + 4 && t < 70 && u < 70) cands.add(new double[]{PX[a] + anx * t, PZ[a] + anz * t, s0, l0, 1});
                            }
                            for (int fm = 0; fm < 2; fm++) {
                                int fix = fm == 0 ? a : b, mv = fm == 0 ? b : a, dir = fm == 0 ? 1 : -1;
                                for (int k = -10; k <= 10; k++) {
                                    int o = (mv + k + N) % N, e0 = dir > 0 ? fix : o, e1 = dir > 0 ? o : fix, l1 = ((e1 - e0 + N) % N) - 1;
                                    if (l1 < 6 || l1 > len + 20) continue;
                                    if (NX[fix] * NX[o] + NZ[fix] * NZ[o] < -0.94 && lat(fix, o) < 1.5) {
                                        double cx = (PX[fix] + PX[o]) / 2, cz = (PZ[fix] + PZ[o]) / 2;
                                        double t = (cx - PX[fix]) * NX[fix] * sd + (cz - PZ[fix]) * NZ[fix] * sd;
                                        if (t > HW + 4 && t < 70) cands.add(new double[]{cx, cz, (e0 + 1) % N, l1, 1});
                                    }
                                }
                            }
                        }
                        {
                            double x = 0, z = 0, km = 0;
                            int nn = 0;
                            for (int q = 0; q < l0; q++) km = Math.max(km, Math.abs(KS[(s0 + q) % N]));
                            for (int q = 0; q < l0; q++) {
                                int i = (s0 + q) % N;
                                double k = Math.abs(KS[i]);
                                if (k > 0.6 * km) {
                                    double R = Math.min(1 / k, 60);
                                    x = (PX[i] + NX[i] * sd * R) + x;
                                    z = (PZ[i] + NZ[i] * sd * R) + z;
                                    nn++;
                                }
                            }
                            if (nn > 0) cands.add(new double[]{x / nn, z / nn, s0, l0, 0});
                        }
                        for (double[] cc : cands)
                            if (fanOK((int) cc[2], (int) cc[3], cc[0], cc[1], sd)) {
                                hub = cc;
                                break;
                            }
                    }
                    if (hub != null) {
                        double hx = hub[0], hz = hub[1];
                        int h0 = (int) hub[2], hl = (int) hub[3];
                        boolean onN = hub[4] != 0;
                        double hy = 0;
                        for (int q = 0; q < hl; q++) {
                            int i = (h0 + q) % N;
                            hy += PY[i];
                            Tg[i] = 1;
                            W[i] = f32(Math.max(HW + 2.4, hypot(PX[i] - hx, PZ[i] - hz) - 0.6));
                        }
                        hy /= hl;
                        // 扇形兩側的緩衝區帶在扇形平坦外半圈的地方結束，然後再漸漸變寬
                        int a = (h0 - 1 + N) % N, b = (h0 + hl) % N;
                        for (int ed = 0; ed < 2; ed++) {
                            int e = ed == 0 ? a : b, dir = ed == 0 ? -1 : 1;
                            double dh = hypot(PX[e] - hx, PZ[e] - hz), ro = Math.min(HW + 2.2, dh - 1), we = onN ? Math.max(ro, (ro + dh) / 2 - 0.25) : ro;
                            for (int k = 0; k < 60; k++) {
                                int i = (e + dir * k + N * 2) % N;
                                if (Tg[i] != 0) break;
                                W[i] = f32(Math.min(W[i], we + 0.3 * DS * k));
                            }
                        }
                        TrackData.Hub hb = new TrackData.Hub();
                        hb.x = hx;
                        hb.hy = hy;
                        hb.z = hz;
                        hb.sd = sd;
                        hb.i0 = h0;
                        hb.len = hl;
                        hb.onN = onN;
                        hubs.add(hb);
                    }
                }
                c += len - 1;
            }
        }
        // 每個扇形：各列（急彎前一點到後一點）的路面高度與前綴和（hubRing 用）、每條射線的角度
        int[] HUBKL = new int[N], HUBKR = new int[N];
        java.util.Arrays.fill(HUBKL, -1);
        java.util.Arrays.fill(HUBKR, -1);
        for (int hk = 0; hk < hubs.size(); hk++) {
            TrackData.Hub h = hubs.get(hk);
            int R = h.len + 2;
            h.rows = new int[R];
            h.y = new double[R];
            for (int q = -1; q <= h.len; q++) {
                int i = (h.i0 + q + N) % N;
                h.rows[q + 1] = i;
                h.y[q + 1] = PY[i];
            }
            h.r = R;
            h.hasRows = true;
            h.rows0 = h.rows[0];
            double sum = 0;
            for (int q = 0; q < R; q++) sum += h.y[q];
            h.ym = sum / R;
            h.p = new double[R + 1];
            for (int q = 0; q < R; q++) h.p[q + 1] = h.p[q] + h.y[q];
            h.dh = new double[R];
            h.ro = new double[R];
            h.rO = new double[R];
            double[] ang = new double[R];
            for (int q = 0; q < R; q++) {
                int i = h.rows[q];
                h.dh[q] = hypot(PX[i] - h.x, PZ[i] - h.z);
                h.ro[q] = Math.min(HW + 2.2, h.dh[q] - 1);
            }
            for (int q = 0; q < R; q++) {
                int i = h.rows[q];
                double ex = PX[i] + NX[i] * h.sd * h.ro[q] - h.x, ez = PZ[i] + NZ[i] * h.sd * h.ro[q] - h.z;
                h.rO[q] = hypot(ex, ez);
                ang[q] = Math.atan2(ez, ex);
            }
            h.a0 = ang[0];
            h.dir = JsMath.or(JsMath.sign(wrapA(ang[1] - ang[0])), 1);
            h.a = new double[R];
            h.a[0] = 0;
            for (int q = 1; q < R; q++) h.a[q] = h.a[q - 1] + h.dir * wrapA(ang[q] - ang[q - 1]);
            int[] HK = h.sd > 0 ? HUBKL : HUBKR;
            for (int q = 0; q < R - 1; q++) HK[h.rows[q]] = hk;
        }
        double dep = 5;
        {
            boolean ok = true;
            while (ok && dep < 12) {
                for (double s0 = Tw; s0 <= pitLen - Tw && ok; s0 += DS * 3) if (hitCorr(ix(s0), side, front + dep + 1, 1.5)) ok = false;
                if (ok) dep += 1;
            }
        }
        double PW = HW + 1.5, L0 = PW + 0.7, fast = clamp((front - L0) * 0.45, 2.6, 3.8), L1 = L0 + fast;
        {
            double[] W = side > 0 ? WL : WR;
            for (double s0 = 0; s0 <= pitLen; s0 += DS) {
                int i = ix(s0);
                double t = sm(Math.min(s0, pitLen - s0) / Tw), lim = W[i] < def.wall - 0.5 ? W[i] : 1e9;
                W[i] = f32(t >= 1 ? front : Math.min(lerp(W[i], front, t), Math.max(lim, HW + 4)));
            }
        }
        T.hasPit = true;
        T.pitSide = side;
        T.pitA = pitA0;
        T.pitLen = pitLen;
        T.pitT = Tw;
        T.pitPW = PW;
        T.pitL0 = L0;
        T.pitL1 = L1;
        T.pitFront = front;
        T.pitDep = dep;
        T.pitMid = (L1 + front) / 2;
        T.pitBoxes = new double[Team.ALL.length];
        for (int k = 0; k < Team.ALL.length; k++) T.pitBoxes[k] = wrapS(-22 - 24 * k);
        T.pitRoom = new double[]{r1, r2};
        // 直道模式區：曲率半徑大於 def.zk（預設 900 m）、長度超過 280 m 的直道，取最長的四段
        {
            double zk = JsMath.or(def.zk, 900);
            DoubleList za = new DoubleList(), zb = new DoubleList(), zd = new DoubleList(), zl = new DoubleList();
            int start = -1, i0 = 0;
            while (Math.abs(KS[i0]) < 1 / zk && i0 < N - 1) i0++;
            for (int c = 0; c <= N; c++) {
                int i = (i0 + c) % N;
                if (Math.abs(KS[i]) < 1 / zk && c < N) {
                    if (start < 0) start = c;
                } else if (start >= 0) {
                    double len = (c - start) * DS;
                    if (len > 280) {
                        int a = (i0 + start) % N, b = (i0 + c) % N;
                        za.add(wrapS(a * DS + 25));
                        zb.add(wrapS(b * DS - 70));
                        zd.add(wrapS(a * DS - 120));
                        zl.add(len);
                    }
                    start = -1;
                }
            }
            // 依長度由長到短（穩定排序，與 JS 的 sort 相同），最多四段
            int nz = za.size();
            Integer[] ord = new Integer[nz];
            for (int q = 0; q < nz; q++) ord[q] = q;
            java.util.Arrays.sort(ord, (p, q) -> Double.compare(zl.get(q), zl.get(p)));
            int m = Math.min(4, nz);
            T.zoneA = new double[m];
            T.zoneB = new double[m];
            T.zoneDet = new double[m];
            T.zoneLen = new double[m];
            double ot = -1;
            for (int q = 0; q < m; q++) {
                int o = ord[q];
                T.zoneA[q] = za.get(o);
                T.zoneB[q] = zb.get(o);
                T.zoneDet[q] = zd.get(o);
                T.zoneLen[q] = zl.get(o);
                ot = Math.max(ot, zd.get(o));
            }
            T.otdet = ot;
        }
        T.sect = new double[]{TL / 3, 2 * TL / 3};
        // 坡度與縱向曲率（坡頂讓輪胎變輕、坡底壓緊）
        {
            double[] g0 = new double[N], v0 = new double[N];
            int w = 4;
            double wd = w * DS;
            for (int i = 0; i < N; i++) {
                g0[i] = f32((PY[(i + 1) % N] - PY[(i - 1 + N) % N]) / (2 * DS));
                v0[i] = f32(clamp((PY[(i + w) % N] - 2 * PY[i] + PY[(i - w + N) % N]) / (wd * wd), -0.006, 0.006));
            }
            T.gr = smooth(g0, 2);
            T.vk = smooth(v0, 4);
        }
        {
            double ymin = 1e9, ymax = -1e9, ysum = 0;
            for (int i = 0; i < N; i++) {
                ymin = Math.min(ymin, PY[i]);
                ymax = Math.max(ymax, PY[i]);
                ysum += PY[i];
            }
            T.havg = ysum / N;
            T.hrange = ymax - ymin;
        }
        // 地形：每段賽道走廊內平坦，段與段之間反距離混合，遠處淡到平均高度
        double[] BB = T.bb;
        T.tcell = clamp((Math.max(BB[1] - BB[0], BB[3] - BB[2]) + 900) / 300, 6, 12);
        T.tr0 = def.wall + 3 + T.tcell * 1.5;
        CellMap<DoubleList> caph = new CellMap<>();
        for (int i = 0; i < N; i += 2)
            if (BR[i] == 0) {
                int gx = (int) Math.floor(PX[i] / 30), gz = (int) Math.floor(PZ[i] / 30);
                DoubleList l = caph.get(gx, gz);
                if (l == null) caph.put(gx, gz, l = new DoubleList(36));
                // 兩側各有自己的高度：傾斜彎低的內側地面在路緣下，高的外側地面像路堤一樣在護牆後升起
                double bk = BK[i], lo = PY[i] - 0.45 - Math.abs(bk) * (Math.max(WL[i], WR[i]) + 1);
                l.add(PX[i]);
                l.add(PZ[i]);
                l.add(bk > 0 ? PY[i] - 0.45 + bk * (WL[i] + 1) : lo);
                l.add(WL[i] + 1);
                l.add(WR[i] + 1);
                l.add(NX[i]);
                l.add(NZ[i]);
                l.add(bk < 0 ? PY[i] - 0.45 - bk * (WR[i] + 1) : lo);
                l.add(PY[i] - 0.45);
            }
        T.caph = caph;
        {
            DoubleList xs2 = new DoubleList(), zs2 = new DoubleList(), ys2 = new DoubleList();
            for (int i = 0; i < N; i += 6)
                if (BR[i] == 0) {
                    xs2.add(PX[i]);
                    zs2.add(PZ[i]);
                    ys2.add(f32(PY[i] - (BKSTEEP[i] != 0 ? Math.abs(BK[i]) * (HW + 4) : 0)));
                }
            T.tsx = xs2.toArray();
            T.tsz = zs2.toArray();
            T.tsy = ys2.toArray();
        }
        // 交給 TrackData
        T.tx = TX;
        T.tz = TZ;
        T.nx = NX;
        T.nz = NZ;
        T.bk = BK;
        T.hwa = HWA;
        T.wl = WL;
        T.wr = WR;
        T.ks = KS;
        T.nre = NRE;
        T.nrg = NRG;
        T.nrw = NRW;
        T.xn = XN;
        T.br = BR;
        T.bksteep = BKSTEEP;
        T.tgl = new double[N];
        T.tgr = new double[N];
        for (int i = 0; i < N; i++) {
            T.tgl[i] = TGL[i];
            T.tgr[i] = TGR[i];
        }
        T.hubkl = HUBKL;
        T.hubkr = HUBKR;
        T.hubs = hubs.toArray(new TrackData.Hub[0]);
        return T;
    }

    private static double wrapA(double a) {
        return a - 2 * Math.PI * Math.floor(a / (2 * Math.PI) + 0.5);
    }

    private boolean cand(int i, double sd, double[] W, double side) {
        return BR[i] == 0 && NRW[i] == 0 && Math.abs(BK[i]) < 0.01 && KS[i] * sd < -1.0 / 200 && W[i] < HW + 8 && !(sd == side && inPitZone(i));
    }

    private double lat(int a, int b) {
        return Math.abs((PX[b] - PX[a]) * NZ[a] - (PZ[b] - PZ[a]) * NX[a]);
    }

    private double ringA(int i, double x, double z, double sd) {
        double dh = hypot(PX[i] - x, PZ[i] - z), ro = Math.min(HW + 2.2, dh - 1);
        return Math.atan2(PZ[i] + NZ[i] * sd * ro - z, PX[i] + NX[i] * sd * ro - x);
    }

    /** 扇形是否乾淨：每一列的外圈依序繞中心、不滿一圈，且沒有一列比路面能彎的更靠近中心（原 fanOK）。 */
    private boolean fanOK(int s0, int l0, double x, double z, double sd) {
        double sg = 0, tot = 0, pa = 0;
        for (int q = -1; q <= l0; q++) {
            int i = (s0 + q + N) % N;
            if (BR[i] != 0 || hypot(PX[i] - x, PZ[i] - z) < HW + 3.2) return false;
            double an = ringA(i, x, z, sd);
            if (q > -1) {
                double da = an - pa;
                da -= 2 * Math.PI * Math.floor(da / (2 * Math.PI) + 0.5);
                if (Math.abs(da) > 1e-4) {
                    if (sg == 0) sg = JsMath.sign(da);
                    if (JsMath.sign(da) != sg) return false;
                }
                tot += Math.abs(da);
            }
            pa = an;
        }
        return tot < 5.4;
    }
}
