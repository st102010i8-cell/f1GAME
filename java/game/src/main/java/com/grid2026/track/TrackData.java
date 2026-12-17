package com.grid2026.track;

import com.grid2026.util.CellMap;
import com.grid2026.util.DoubleList;
import com.grid2026.util.IntList;
import com.grid2026.util.JsMath;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;

/**
 * 賽道取樣資料與位置查詢（物理核心用）。
 *
 * <p>選定賽道時，JavaScript 版把已經算好的取樣資料用一個 Float64Array 一次傳進來（格式見 {@link #load}），
 * Java 不重算賽道，只負責查詢；查詢函式逐行移植自 原 js/core.js，取樣點之間一律內插：
 * <ul>
 *   <li>{@link #at}：賽道座標 (s, d) → 世界座標、路面高度（Catmull-Rom 高度＋傾斜）、方向。</li>
 *   <li>{@link #trackPos}：世界座標 → 賽道座標（s 沿賽道、d 離中心線，左為正），在兩個取樣點之間連續。</li>
 *   <li>{@link #groundY}／{@link #groundAt}：某位置的地面高度（路面、路緣石、緩衝區，或急彎內側看台區的扇形地面）。</li>
 *   <li>{@link #lerpS}：任何逐點資料在 s 的內插值（路寬、縱向曲率 VK、傾斜 BK）。</li>
 *   <li>{@link #zoneAt}：直道模式區；{@link #pitRel}／{@link #inPit}：維修道。</li>
 * </ul>
 * 「是否在路面上」由物理依 |d| 與路寬 {@link #hwAt} 判斷（超出 1.4 m 為緩衝區、1.6 m 且該側是砂石為砂石區）。
 */
public final class TrackData {
    public int n;
    public double ds, tl;
    /** 中心線、單位切線、Catmull-Rom 高度控制點、傾斜（tan）、半路寬、縱向曲率、左右護牆距離。 */
    public double[] px, pz, tx, tz, py, bk, hwa, vk, wl, wr;
    /** 該點左／右側緩衝區是砂石（1）或柏油（0）。 */
    public double[] tgl, tgr;
    /** 該點左／右側屬於哪個看台區扇形（-1 = 沒有）。 */
    public int[] hubkl, hubkr;
    /** 直道模式區（起點、終點，s）。 */
    public double[] zoneA, zoneB;
    public Hub[] hubs;
    public boolean hasPit;
    public double pitSide, pitA, pitLen, pitT, pitPW;

    // ---- 以下由 {@link TrackBuilder} 填入（畫面、電腦車、介面用；物理核心只用上面的欄位） ----
    /** 這條賽道的定義（名稱、路寬、護牆、主題……）。 */
    public TrackDef def;
    /** 路寬的一半（def.hw）與緩衝區寬（def.run）。 */
    public double hw, runoff;
    /** 單位法線（左）、平滑後曲率 KS、賽車線 LINE（離中心線，左正）、坡度 GR。 */
    public double[] nx, nz, ks, line, gr;
    /** 窄街段：進入程度 NRE（0..1）、路緣到護欄 NRG；NRW = 1 表示在窄街段內。 */
    public double[] nre, nrg;
    public int[] nrw;
    /** 立體交叉附近（XN）、橋上（BR）、陡傾斜彎（BKSTEEP），1 = 是。 */
    public int[] xn, br, bksteep;
    /** 直道模式區的偵測點與長度；OTDET = 最後一個偵測點（沒有為 -1）。 */
    public double[] zoneDet, zoneLen;
    public double otdet = -1;
    /** 兩個分段點（TL/3、2TL/3）。 */
    public double[] sect;
    /** 外框 [x0, x1, z0, z1]、中心與半徑。 */
    public double[] bb;
    public double cx, cz, rad;
    /** 平均高度、最高最低差；地形格大小與賽道走廊寬。 */
    public double havg, hrange, tcell, tr0;
    /** 維修區：快車道兩側、維修區前緣、深度、工作道中線、各隊車庫位置、兩側可用寬度。 */
    public double pitL0, pitL1, pitFront, pitDep, pitMid;
    public double[] pitBoxes, pitRoom;
    /** 12 m 方格 → 取樣點編號（原 HASH）。 */
    public CellMap<IntList> hash;
    /** 30 m 方格 → 地形上限資料，每筆 9 個數（原 CAPH）。 */
    public CellMap<DoubleList> caph;
    /** 地形高度取樣點（原 TSX／TSZ／TSY）。 */
    public double[] tsx, tsz, tsy;

    /** 急彎內側看台區的扇形地面（原 js/core.js HUBS 的一筆）。 */
    public static final class Hub {
        public boolean hasRows;
        public double x, z, a0, dir, ym;
        public int r, rows0;
        public boolean onN;
        public double[] ro, rO, a, y, p;
        /** 扇形中心的高度（原 h.y）、在哪一側（1 左、-1 右）、急彎起點與長度、每一列的取樣點與到中心的距離。 */
        public double hy, sd;
        public int i0, len;
        public int[] rows;
        public double[] dh;

        double ro(int q) {
            return q >= 0 && q < ro.length ? ro[q] : Double.NaN;
        }
    }

    /** 讀取 {@link #at} 結果用的暫存。 */
    public static final class At {
        public double x, z, y, h;
        public int i;
    }

    /** {@link #trackPos} 的結果：s、d、所在線段 i 與段內位置 t、內插後的單位切線 (tx, tz)。 */
    public static final class Pos {
        public int i;
        public double t, tx, tz, s, d;
    }

    private final At gy = new At();
    private final Pos ga = new Pos();

    /**
     * 從 JS 傳來的扁平陣列讀入賽道（corebridge.js 的 packTrack 依同樣順序寫入）：
     * N、DS、TL、區段數、看台區數、有無維修區、維修區側 side、起點 a、長度 len、牆起點 T、牆距 PW，
     * 接著 14 個長度 N 的陣列（PX、PZ、TX、TZ、PY、BK、HWA、VK、WL、WR、TGL、TGR、HUBKL、HUBKR），
     * 直道模式區（a、b 成對），最後每個看台區：hasRows、x、z、a0、dir、R、onN、Ym、rows[0]、ro[R]、rO[R]、A[R]、Y[R]、P[R+1]。
     */
    public void load(double[] b) {
        int k = 0;
        n = (int) b[k++];
        ds = b[k++];
        tl = b[k++];
        int nz = (int) b[k++], nh = (int) b[k++];
        hasPit = b[k++] != 0;
        pitSide = b[k++];
        pitA = b[k++];
        pitLen = b[k++];
        pitT = b[k++];
        pitPW = b[k++];
        double[][] arrs = new double[14][];
        for (int a = 0; a < 14; a++) {
            arrs[a] = new double[n];
            System.arraycopy(b, k, arrs[a], 0, n);
            k += n;
        }
        px = arrs[0]; pz = arrs[1]; tx = arrs[2]; tz = arrs[3]; py = arrs[4]; bk = arrs[5]; hwa = arrs[6]; vk = arrs[7];
        wl = arrs[8]; wr = arrs[9]; tgl = arrs[10]; tgr = arrs[11];
        hubkl = new int[n];
        hubkr = new int[n];
        for (int i = 0; i < n; i++) {
            hubkl[i] = (int) arrs[12][i];
            hubkr[i] = (int) arrs[13][i];
        }
        zoneA = new double[nz];
        zoneB = new double[nz];
        for (int z = 0; z < nz; z++) {
            zoneA[z] = b[k++];
            zoneB[z] = b[k++];
        }
        hubs = new Hub[nh];
        for (int h = 0; h < nh; h++) {
            Hub u = new Hub();
            u.hasRows = b[k++] != 0;
            u.x = b[k++];
            u.z = b[k++];
            u.a0 = b[k++];
            u.dir = b[k++];
            u.r = (int) b[k++];
            u.onN = b[k++] != 0;
            u.ym = b[k++];
            u.rows0 = (int) b[k++];
            int r = u.r;
            u.ro = new double[r];
            u.rO = new double[r];
            u.a = new double[r];
            u.y = new double[r];
            u.p = new double[r + 1];
            System.arraycopy(b, k, u.ro, 0, r); k += r;
            System.arraycopy(b, k, u.rO, 0, r); k += r;
            System.arraycopy(b, k, u.a, 0, r); k += r;
            System.arraycopy(b, k, u.y, 0, r); k += r;
            System.arraycopy(b, k, u.p, 0, r + 1); k += r + 1;
            hubs[h] = u;
        }
    }

    public double wrapS(double s) {
        return ((s % tl) + tl) % tl;
    }

    /** 任何逐點資料在 s 的值，取前後兩點線性內插（原 js/core.js lerpS）。 */
    public double lerpS(double[] arr, double s) {
        s = wrapS(s);
        double f = s / ds;
        double fl = Math.floor(f);
        int i = ((int) fl) % n;
        return lerp(arr[i], arr[(i + 1) % n], f - fl);
    }

    public double hwAt(double s) {
        return lerpS(hwa, s);
    }

    /** 路面高度：Catmull-Rom 內插（原 js/core.js surfY）。 */
    public double surfY(int i, double t) {
        if (t == 0 || Double.isNaN(t)) return py[i];
        double a = py[(i - 1 + n) % n], b = py[i], c = py[(i + 1) % n], d = py[(i + 2) % n];
        return 0.5 * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (-a + 3 * b - 3 * c + d) * t * t * t);
    }

    private static double bankY(double bk, double d) {
        return bk != 0 && !Double.isNaN(bk) ? bk * d : 0;
    }

    /** 賽道座標 → 世界座標（原 js/core.js at）。 */
    public At at(double s, double d, At out) {
        s = wrapS(s);
        double f = s / ds;
        double fl = Math.floor(f);
        int i = ((int) fl) % n, j = (i + 1) % n;
        double t = f - fl;
        double x = lerp(px[i], px[j], t), z = lerp(pz[i], pz[j], t);
        double ttx = lerp(tx[i], tx[j], t), ttz = lerp(tz[i], tz[j], t);
        double l = JsMath.hypot(ttx, ttz);
        ttx /= l;
        ttz /= l;
        out.x = x + ttz * d;
        out.z = z - ttx * d;
        out.y = surfY(i, t) + bankY(lerp(bk[i], bk[j], t), d);
        out.h = Math.atan2(ttx, ttz);
        out.i = i;
        return out;
    }

    public static final int HUB_K = 6;
    static final double HUB_F0 = 0.5;

    /** 看台區扇形第 q 條射線、第 k 圈的高度（原 js/core.js hubRing）。 */
    public double hubRing(Hub h, int q, double k) {
        if (k >= HUB_K) return h.ym;
        double f = 1 - k / HUB_K;
        if (f >= HUB_F0 - 1e-6) return h.y[q];
        double g = f / HUB_F0;
        // JS Math.round（正數）= floor(x + 0.5)；不用 Java 的 Math.round，因為它回傳 long，TeaVM 的 long 很慢
        int w = (int) Math.floor((1 - g) * h.r / 2.5 + 0.5);
        int a = Math.max(0, q - w), b = Math.min(h.r - 1, q + w);
        double ys = (h.p[b + 1] - h.p[a] + Math.max(0, w - q) * h.y[0] + Math.max(0, q + w - (h.r - 1)) * h.y[h.r - 1]) / (2 * w + 1);
        return h.ym + (ys - h.ym) * g;
    }

    /** 賽道座標 (s, d) 下的地面高度：路面／路緣石／緩衝區平面，或急彎內側的扇形地面（原 js/core.js groundY）。 */
    public double groundY(double s, double d) {
        at(s, d, gy);
        int i = gy.i;
        int hk = (d > 0 ? hubkl : hubkr)[i];
        Hub h = hk >= 0 ? hubs[hk] : null;
        if (h == null || !h.hasRows) return gy.y;
        {
            int q = (i - h.rows0 + n) % n;
            double ws = wrapS(s) / ds;
            double t = clamp(ws - Math.floor(ws), 0, 1);
            if (Math.abs(d) <= lerp(h.ro(q), h.ro(q + 1), t)) return gy.y;
        }
        // which ray pair the point lies between (by its angle around the hub), and how far in towards the hub
        double x = gy.x - h.x, z = gy.z - h.z, r = JsMath.hypot(x, z);
        double a = Math.atan2(z, x) - h.a0;
        a = h.dir * (a - 2 * Math.PI * Math.floor(a / (2 * Math.PI) + 0.5));
        int R = h.r;
        if (a < 0 || a > h.a[R - 1]) {
            int e = a < 0 ? 0 : R - 1;
            double da = a < 0 ? -a : a - h.a[R - 1], rr = r * Math.cos(da), off = r * Math.sin(da);
            if (da > Math.PI / 2 || rr >= h.rO[e] * (h.onN ? HUB_F0 : 1) - 0.3) return gy.y;
            double kf = clamp((1 - rr / h.rO[e]) * HUB_K, 0, HUB_K);
            double k0 = Math.min(HUB_K - 1, Math.floor(kf));
            return lerp(hubRing(h, e, k0), hubRing(h, e, k0 + 1), kf - k0) - 0.25 * Math.min(off, 4);
        }
        int q = 0;
        while (q < R - 2 && h.a[q + 1] < a) q++;
        double t = clamp((a - h.a[q]) / Math.max(1e-6, h.a[q + 1] - h.a[q]), 0, 1);
        double rq = lerp(h.rO[q], h.rO[q + 1], t);
        if (r >= rq) return lerp(h.y[q], h.y[q + 1], t);
        double kf = (1 - r / rq) * HUB_K, k0 = Math.min(HUB_K - 1, Math.floor(kf)), u = kf - k0;
        double y0 = lerp(hubRing(h, q, k0), hubRing(h, q, k0 + 1), u), y1 = lerp(hubRing(h, q + 1, k0), hubRing(h, q + 1, k0 + 1), u);
        return lerp(y0, y1, t);
    }

    /** guess 前後 win 個取樣點中最近的一點（原 js/core.js nearest）。 */
    public int nearest(double x, double z, int guess, int win) {
        double best = 1e18;
        int bi = guess;
        for (int k = -win; k <= win; k++) {
            int i = ((guess + k) % n + n) % n;
            double dx = x - px[i], dz = z - pz[i];
            double d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                bi = i;
            }
        }
        return bi;
    }

    /**
     * 世界座標 → 賽道座標，在取樣點之間連續（原 js/core.js trackPos）：基準點與切線都在前後兩點間內插，
     * 用牛頓法解 (點 − 基準點(t))·切線(t) = 0，t 超出 0..1 時換到相鄰線段。
     */
    public Pos trackPos(double x, double z, int guess, Pos out) {
        int i = nearest(x, z, guess, 24);
        if ((x - px[i]) * tx[i] + (z - pz[i]) * tz[i] < 0) i = (i - 1 + n) % n;
        double t = 0.5, bx = 0, bz = 0, ttx = 0, ttz = 1;
        for (int it = 0; it < 8; it++) {
            int j = (i + 1) % n;
            bx = px[i] + (px[j] - px[i]) * t;
            bz = pz[i] + (pz[j] - pz[i]) * t;
            ttx = tx[i] + (tx[j] - tx[i]) * t;
            ttz = tz[i] + (tz[j] - tz[i]) * t;
            double l = JsMath.hypot(ttx, ttz);
            if (l == 0 || Double.isNaN(l)) l = 1;
            ttx /= l;
            ttz /= l;
            double ex = x - bx, ez = z - bz, f = ex * ttx + ez * ttz;
            if (Math.abs(f) < 1e-5) break;
            // JS：-(…) + (ex·… + ez·…)。TeaVM 會把右邊的括號拿掉（變成由左往右加），所以括號那一項放左邊
            double fp = (ex * (tx[j] - tx[i]) + ez * (tz[j] - tz[i])) + -((px[j] - px[i]) * ttx + (pz[j] - pz[i]) * ttz);
            double tn = t - f / (fp < -1e-3 ? fp : -ds);
            if (tn < 0 && it < 6) {
                i = (i - 1 + n) % n;
                t = Math.min(1, tn + 1);
                continue;
            }
            if (tn > 1 && it < 6) {
                i = j;
                t = Math.max(0, tn - 1);
                continue;
            }
            t = clamp(tn, 0, 1);
        }
        out.i = i;
        out.t = t;
        out.tx = ttx;
        out.tz = ttz;
        out.s = wrapS((i + t) * ds);
        out.d = (x - bx) * ttz - (z - bz) * ttx;
        return out;
    }

    /** 世界座標下的地面高度：先求它自己的賽道座標，再 groundY（車輪用，原 js/core.js groundAt）。 */
    public double groundAt(double x, double z, int guess) {
        trackPos(x, z, guess, ga);
        return groundY(ga.s, ga.d);
    }

    private static boolean inZone(double s, double a, double b) {
        return a < b ? (s >= a && s <= b) : (s >= a || s <= b);
    }

    /** 位置 s 所在的直道模式區編號，不在區內為 -1。 */
    public int zoneAt(double s) {
        for (int k = 0; k < zoneA.length; k++) if (inZone(s, zoneA[k], zoneB[k])) return k;
        return -1;
    }

    public double pitRel(double s) {
        return wrapS(s - pitA);
    }

    /** 車在維修道內（過了牆的起點、在牆的維修道那一側）。 */
    public boolean inPit(double s, double d) {
        double r = pitRel(s);
        return r > pitT && r < pitLen - pitT && d * pitSide > pitPW;
    }

    /** 兩個取樣點沿賽道的距離（點數，取較短的方向；原 js/core.js cdist）。 */
    public int cdist(int i, int j) {
        int d = Math.abs(i - j);
        return Math.min(d, n - d);
    }

    /** 逐一走訪 (x, z) 半徑 r 內各方格的取樣點（原 js/core.js forNear）；回呼傳回 true 就停止。 */
    public interface Near {
        boolean visit(int j);
    }

    public void forNear(double x, double z, double r, Near cb) {
        int c = (int) Math.ceil(r / 12), gx = (int) Math.floor(x / 12), gz = (int) Math.floor(z / 12);
        for (int a = -c; a <= c; a++)
            for (int b = -c; b <= c; b++) {
                IntList l = hash.get(gx + a, gz + b);
                if (l != null) for (int q = 0; q < l.size(); q++) if (cb.visit(l.get(q))) return;
            }
    }

    /** (x, z) 到最近中心線取樣點的距離，最多 maxR（原 js/core.js trackDist）。 */
    public double trackDist(double x, double z, double maxR) {
        double[] best = {maxR * maxR};
        forNear(x, z, maxR, j -> {
            double d = Math.pow(x - px[j], 2) + Math.pow(z - pz[j], 2);
            if (d < best[0]) best[0] = d;
            return false;
        });
        return Math.sqrt(best[0]);
    }

    /**
     * 賽道外的地面高度（原 js/core.js terrainH）：各賽道段的反距離加權，遠處淡到平均高度；
     * 不會高過附近任何一段路面（緩衝區邊緣外 1 m 起，每公尺最多升 0.7 m），也不會在路旁陷成深坑（每公尺最多降 0.5 m）。
     */
    public double terrainH(double x, double z) {
        double best = 1e18, sw = 0, sy = 0;
        int cnt = tsx.length;
        for (int k = 0; k < cnt; k++) {
            double dx = x - tsx[k], dz = z - tsz[k], d2 = dx * dx + dz * dz;
            if (d2 < best) best = d2;
            double e = Math.sqrt(d2) + 20;
            double w = 1 / (e * e * e * e);
            sw += w;
            sy += w * tsy[k];
        }
        double dn = Math.sqrt(best), f = clamp((dn - 150) / 300, 0, 1);
        double h = lerp(sy / sw, havg, f * f * (3 - 2 * f));
        double cap = 1e9, flo = -1e9;
        int gx = (int) Math.floor(x / 30), gz = (int) Math.floor(z / 30);
        for (int a = -3; a <= 3; a++)
            for (int b = -3; b <= 3; b++) {
                DoubleList L = caph.get(gx + a, gz + b);
                if (L == null) continue;
                double[] l = L.raw();
                for (int q = 0; q < L.size(); q += 9) {
                    double d = JsMath.hypot(x - l[q], z - l[q + 1]);
                    boolean lf = (x - l[q]) * l[q + 5] + (z - l[q + 1]) * l[q + 6] > 0;
                    double e = Math.max(0, d - (lf ? l[q + 3] : l[q + 4])), y = lf ? l[q + 2] : l[q + 7];
                    double c = y + 0.7 * e;
                    if (c < cap) cap = c;
                    double fl = y - (y > l[q + 8] + 0.01 ? 0.4 : 1) - 0.5 * e;
                    if (fl > flo) flo = fl;
                }
            }
        return Math.min(Math.max(h, flo), cap);
    }
}
