package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.render.CarShape.Loft;

/**
 * 車的貼圖（4.0，全部用程式畫）：每支車隊一張塗裝（{@link #livery}），車身三組曲面、翼片、端板、頭盔與色票都在同一張上，
 * 所以一台車的烤漆零件只要一種材質；另外有車號貼片、碳纖維紋路、輪胎色環與字樣、地面陰影。
 *
 * <p>車身的塗裝用「側面看的位置」描述（例如「高度低於這條線的地方塗黑」），再換算到曲面的貼圖座標，
 * 所以同一條線從鼻錐、側箱到引擎蓋會接在一起。
 */
final class CarPaint {
    private CarPaint() {
    }

    /** 塗裝貼圖的版面（以 1024×1024 計；{x, y, 寬, 高}）。 */
    static final int[] TUB = {4, 4, 1016, 224}, POD = {4, 236, 616, 320}, COVER = {628, 236, 392, 320}, FWEP = {4, 564, 200, 130}, RWEP = {212, 564, 200, 232}, FWM = {420, 564, 296, 48},
            FF1 = {420, 620, 296, 40}, FF2 = {420, 668, 296, 40}, RWM = {420, 716, 296, 48}, RF1 = {420, 772, 296, 40}, RF2 = {420, 820, 296, 40}, HELM = {724, 564, 296, 148};
    private static final double S = 1024;

    static double[] rect(int[] r) {
        return new double[] {(r[0] + 1) / S, 1 - (r[1] + 1) / S, (r[0] + r[2] - 1) / S, 1 - (r[1] + r[3] - 1) / S};
    }

    /** 色票：0 主色、1 輔色、2 防護環、3 黑、4 白、5 賽車服、6 面罩、7 暗主色。 */
    static double[] swatch(int k) {
        return new double[] {(20 + 40 * k) / S, 1 - 900 / S};
    }

    static void uvTub(double X, double t, double[] o) {
        uv(TUB, (X - CarShape.NOSE) / (1.80 - CarShape.NOSE), t, o);
    }

    static void uvPod(double X, double t, double[] o) {
        uv(POD, (X - .88) / (3.22 - .88), t, o);
    }

    static void uvCover(double X, double t, double[] o) {
        uv(COVER, (X - CarShape.SPLIT) / (3.30 - CarShape.SPLIT), t, o);
    }

    private static void uv(int[] r, double u, double v, double[] o) {
        o[3] = (r[0] + 1 + (r[2] - 2) * u) / S;
        o[4] = 1 - (r[1] + 1 + (r[3] - 2) * v) / S;
    }

    // ================= 曲面上的區域 =================
    /** 曲面上的區域：正數 = 裡面（X、離中線的距離 w、高度 h）。 */
    interface Zone {
        double at(double X, double w, double h);
    }

    private static final int NX = 160, NT = 96;
    /** 三組曲面取樣點的 X、w、h。 */
    private static float[][] PT;

    private static void sample() {
        if (PT != null) return;
        PT = new float[3][(NX + 1) * (NT + 1) * 3];
        double[] c = new double[2];
        Loft[] L = {CarShape.TUB, CarShape.POD, CarShape.COVER};
        for (int s = 0; s < 3; s++) {
            double a = s == 1 ? .88 : s == 2 ? CarShape.SPLIT : CarShape.NOSE, b = s == 1 ? 3.22 : s == 2 ? 3.30 : 1.80;
            for (int i = 0; i <= NX; i++)
                for (int j = 0; j <= NT; j++) {
                    double X = a + (b - a) * i / NX;
                    L[s].at(X, (double) j / NT, c);
                    int k = (i * (NT + 1) + j) * 3;
                    PT[s][k] = (float) X;
                    PT[s][k + 1] = (float) c[0];
                    PT[s][k + 2] = (float) c[1];
                }
        }
    }

    /** 每個取樣點的值（四周各多一圈：沿用邊上的值，往外多塗 3 個像素，中線才不會有底色的細縫）。 */
    private static final double[] V = new double[(NX + 3) * (NT + 3)];
    private static final double[] PX = new double[NX + 3], PY = new double[NT + 3];
    /** 裁切用的多邊形：x、y、值。 */
    private static final double[][] A = new double[8][3], B = new double[8][3];

    /** 把區域塗上顏色（目前的 fillStyle）；k = 畫布比例；which：0 鼻錐與單體殼、1 側箱、2 引擎蓋、-1 全部。 */
    private static void zone(Canvas2D.Ctx c, double k, int which, Zone z) {
        fill(c, k, which, z, 0, 1e9);
    }

    /** 線條：z 傳回「離線中心的距離 ÷ 半寬」。 */
    private static void stripe(Canvas2D.Ctx c, double k, int which, Zone z) {
        fill(c, k, which, z, -1, 1);
    }

    /** 值在 lo 到 hi 之間的地方：每一格切成兩個三角形照直線內插後裁切，整塊當成一個路徑一次填滿（細線不會斷、邊緣不會有鋸齒，相鄰的格子也沒有接縫）。 */
    private static void fill(Canvas2D.Ctx c, double k, int which, Zone z, double lo, double hi) {
        int[][] R = {TUB, POD, COVER};
        int m = NT + 3;
        for (int s = 0; s < 3; s++) {
            if (which >= 0 && which != s) continue;
            int[] r = R[s];
            float[] P = PT[s];
            for (int i = 0; i < NX + 3; i++) {
                int a = Math.min(NX, Math.max(0, i - 1));
                PX[i] = (r[0] + 1 + (r[2] - 2.0) * a / NX + (i == 0 ? -3 : i == NX + 2 ? 3 : 0)) * k;
                for (int j = 0; j < m; j++) {
                    int b = Math.min(NT, Math.max(0, j - 1)), q = (a * (NT + 1) + b) * 3;
                    V[i * m + j] = z.at(P[q], P[q + 1], P[q + 2]);
                }
            }
            for (int j = 0; j < m; j++) PY[j] = (r[1] + 1 + (r[3] - 2.0) * Math.min(NT, Math.max(0, j - 1)) / NT + (j == 0 ? -3 : j == NT + 2 ? 3 : 0)) * k;
            c.beginPath();
            boolean any = false;
            for (int i = 0; i < NX + 2; i++) {
                int from = -1; // 整格都在裡面的，連成一條長方形
                for (int j = 0; j <= NT + 2; j++) {
                    int in = 0;
                    if (j < NT + 2) {
                        double v0 = V[i * m + j], v1 = V[(i + 1) * m + j], v2 = V[(i + 1) * m + j + 1], v3 = V[i * m + j + 1];
                        double a = Math.min(Math.min(v0, v1), Math.min(v2, v3)), b = Math.max(Math.max(v0, v1), Math.max(v2, v3));
                        in = a >= lo && b <= hi ? 2 : b <= lo || a >= hi ? 0 : 1;
                    }
                    if (in == 2) {
                        if (from < 0) from = j;
                        continue;
                    }
                    if (from >= 0) {
                        c.moveTo(PX[i], PY[from]);
                        c.lineTo(PX[i + 1], PY[from]);
                        c.lineTo(PX[i + 1], PY[j]);
                        c.lineTo(PX[i], PY[j]);
                        from = -1;
                        any = true;
                    }
                    if (in == 1) {
                        tri(c, i, j, i + 1, j, i + 1, j + 1, lo, hi);
                        tri(c, i, j, i + 1, j + 1, i, j + 1, lo, hi);
                        any = true;
                    }
                }
            }
            if (any) c.fill();
        }
    }

    private static void put(double[] o, int i, int j) {
        o[0] = PX[i];
        o[1] = PY[j];
        o[2] = V[i * (NT + 3) + j];
    }

    /** 三角形裡值在 lo 到 hi 之間的部分，加進目前的路徑。 */
    private static void tri(Canvas2D.Ctx c, int i0, int j0, int i1, int j1, int i2, int j2, double lo, double hi) {
        put(A[0], i0, j0);
        put(A[1], i1, j1);
        put(A[2], i2, j2);
        int n = clip(B, clip(A, 3, B, lo, 1), A, hi, -1);
        for (int a = 0; a < n; a++) {
            if (a == 0) c.moveTo(A[a][0], A[a][1]);
            else c.lineTo(A[a][0], A[a][1]);
        }
    }

    /** 留下 (值 − at)·sg ≥ 0 的部分；傳回頂點數。 */
    private static int clip(double[][] p, int n, double[][] o, double at, int sg) {
        int m = 0;
        for (int a = 0; a < n; a++) {
            double[] u = p[a], w = p[(a + 1) % n];
            double du = (u[2] - at) * sg, dw = (w[2] - at) * sg;
            if (du >= 0) {
                o[m][0] = u[0];
                o[m][1] = u[1];
                o[m++][2] = u[2];
            }
            if (du >= 0 != dw >= 0) {
                double f = du / (du - dw);
                o[m][0] = u[0] + (w[0] - u[0]) * f;
                o[m][1] = u[1] + (w[1] - u[1]) * f;
                o[m++][2] = at;
            }
        }
        return m;
    }

    // ================= 六支車隊的塗裝 =================
    /** 塗裝貼圖的大小：低畫質 512；中畫質玩家的車隊 1024、其他車隊 512；高畫質 1024。 */
    static int size(boolean near) {
        return Gfx.lv == 0 || Gfx.lv == 1 && !near ? 512 : 1024;
    }

    static Three.Texture livery(Team t, int z) {
        sample();
        return Gfx.canvasTex(z, z, (c, w, h) -> paint(c, w / S, t), false);
    }

    private static void rectFill(Canvas2D.Ctx c, double k, int[] r, String col) {
        c.setFillStyle(col);
        c.fillRect((r[0] - 3) * k, (r[1] - 3) * k, (r[2] + 6) * k, (r[3] + 6) * k);
    }

    /** 某一塊裡面的一部分（0–1 的比例）。 */
    private static void part(Canvas2D.Ctx c, double k, int[] r, double x, double y, double w, double h, String col) {
        c.setFillStyle(col);
        c.fillRect((r[0] + r[2] * x) * k, (r[1] + r[3] * y) * k, r[2] * w * k, r[3] * h * k);
    }

    /** 斜線切過一塊（端板用）：在 x 比例 a（上緣）到 b（下緣）的右邊塗色。 */
    private static void slash(Canvas2D.Ctx c, double k, int[] r, double a, double b, double w, String col) {
        c.setFillStyle(col);
        c.beginPath();
        c.moveTo((r[0] + r[2] * a) * k, r[1] * k);
        c.lineTo((r[0] + r[2] * Math.min(1.02, a + w)) * k, r[1] * k);
        c.lineTo((r[0] + r[2] * Math.min(1.02, b + w)) * k, (r[1] + r[3]) * k);
        c.lineTo((r[0] + r[2] * b) * k, (r[1] + r[3]) * k);
        c.fill();
    }

    /** 側面看的曲線：{X, 高, …} 的折線（線性內插，兩端延伸）。 */
    private static double line(double X, double... p) {
        int n = p.length / 2;
        if (X <= p[0]) return p[1];
        for (int i = 1; i < n; i++)
            if (X <= p[i * 2]) {
                double s = (X - p[i * 2 - 2]) / (p[i * 2] - p[i * 2 - 2]);
                s = s * s * (3 - 2 * s);
                return p[i * 2 - 1] + (p[i * 2 + 1] - p[i * 2 - 1]) * s;
            }
        return p[n * 2 - 1];
    }

    static final String BLACK = "#0e1012";

    private static void paint(Canvas2D.Ctx c, double k, Team t) {
        String A = t.base, B = t.acc;
        // 底色
        c.setFillStyle(A);
        c.fillRect(0, 0, S * k, S * k);
        String halo = BLACK, helmA = B, helmB = A, suit = "#1a1d22", mir = B, dark = shade(t.base, .45);
        switch (t.pat) {
            case "band": { // HLD：深綠＋金色細線沿肩線一路到車尾，金色鼻尖與引擎蓋環帶
                c.setFillStyle(dark);
                zone(c, k, -1, (X, w, h) -> line(X, -1.2, .10, -.3, .30, .6, .37, 1.3, .30, 2.4, .23, 3.3, .22) - h);
                c.setFillStyle(B);
                stripe(c, k, -1, (X, w, h) -> (h - line(X, -1.0, .225, -.3, .395, .5, .500, 1.2, .478, 2.2, .402, 3.0, .315, 3.3, .29)) / .014);
                stripe(c, k, -1, (X, w, h) -> (h - line(X, -1.0, .195, -.3, .357, .5, .462, 1.2, .438, 2.2, .366, 3.0, .283, 3.3, .26)) / .0045);
                zone(c, k, 0, (X, w, h) -> -1.0 - .6 * w * w - X);
                stripe(c, k, 2, (X, w, h) -> (X - 2.62 - (h - .6) * .55) / .075);
                stripe(c, k, 2, (X, w, h) -> (X - 2.76 - (h - .6) * .55) / .014);
                rectFill(c, k, FWM, A);
                part(c, k, FWM, 0, 0, 1, .22, B);
                rectFill(c, k, FF1, A);
                rectFill(c, k, FF2, B);
                rectFill(c, k, FWEP, A);
                part(c, k, FWEP, 0, .66, 1, .07, B);
                rectFill(c, k, RWM, A);
                rectFill(c, k, RF1, A);
                rectFill(c, k, RF2, B);
                rectFill(c, k, RWEP, A);
                part(c, k, RWEP, 0, .47, 1, .045, B);
                part(c, k, RWEP, 0, .535, 1, .012, B);
                break;
            }
            case "chevron": { // KST：深紫，引擎蓋與側箱是大片往前指的淺紫箭形
                c.setFillStyle(B);
                zone(c, k, -1, (X, w, h) -> X - 2.14 - Math.abs(h - .46) * 1.25);
                c.setFillStyle(A);
                zone(c, k, -1, (X, w, h) -> X - 2.50 - Math.abs(h - .46) * 1.25);
                c.setFillStyle(B);
                zone(c, k, -1, (X, w, h) -> X - 2.60 - Math.abs(h - .46) * 1.25);
                c.setFillStyle(A);
                zone(c, k, -1, (X, w, h) -> X - 2.72 - Math.abs(h - .46) * 1.25);
                c.setFillStyle(B);
                stripe(c, k, 0, (X, w, h) -> (X + .87 - w * 1.9) / .080);
                stripe(c, k, 0, (X, w, h) -> (X + .725 - w * 1.9) / .020);
                zone(c, k, 0, (X, w, h) -> -1.06 + w - X);
                c.setFillStyle(dark);
                zone(c, k, 1, (X, w, h) -> line(X, .9, .335, 1.6, .25, 3.2, .19) - h);
                rectFill(c, k, FWM, A);
                rectFill(c, k, FF1, B);
                rectFill(c, k, FF2, A);
                rectFill(c, k, FWEP, A);
                slash(c, k, FWEP, .62, .40, .22, B);
                rectFill(c, k, RWM, A);
                rectFill(c, k, RF1, B);
                rectFill(c, k, RF2, A);
                rectFill(c, k, RWEP, A);
                part(c, k, RWEP, 0, .50, 1, .11, B);
                part(c, k, RWEP, 0, .65, 1, .03, B);
                halo = A;
                helmA = B;
                helmB = A;
                break;
            }
            case "split": { // ODN：前半洋紅、後半黑，斜切線從側箱下方往上到引擎蓋
                c.setFillStyle(B);
                zone(c, k, -1, (X, w, h) -> X - 1.30 - (h - .10) * 1.55);
                zone(c, k, -1, (X, w, h) -> line(X, -1.2, .16, -.2, .30, .7, .36, 1.3, .36) - h);
                c.setFillStyle(A);
                stripe(c, k, -1, (X, w, h) -> (X - 1.43 - (h - .10) * 1.55) / .022);
                zone(c, k, 2, (X, w, h) -> h - line(X, 2.2, 1.2, 2.6, .845, 3.3, .70));
                c.setFillStyle(B);
                zone(c, k, 0, (X, w, h) -> .045 - w * (X < -.95 ? .4 : 1) - (X > .75 ? 1 : 0));
                rectFill(c, k, FWM, B);
                rectFill(c, k, FF1, A);
                rectFill(c, k, FF2, A);
                rectFill(c, k, FWEP, A);
                slash(c, k, FWEP, .70, .30, 1, B);
                rectFill(c, k, RWM, B);
                rectFill(c, k, RF1, B);
                rectFill(c, k, RF2, A);
                rectFill(c, k, RWEP, B);
                slash(c, k, RWEP, .62, .20, 1, A);
                mir = A;
                helmA = "#1d1d1f";
                helmB = A;
                dark = "#0b0b0c";
                break;
            }
            case "stripe": { // VRG：萊姆綠，下半炭灰，上方兩條賽車線
                c.setFillStyle(B);
                zone(c, k, -1, (X, w, h) -> line(X, -1.2, .175, -.4, .33, .5, .455, 1.15, .44, 1.7, .385, 2.4, .33, 3.3, .335) - h);
                stripe(c, k, 0, (X, w, h) -> (w - .112 - (X + 1.1) * .020) / .013);
                stripe(c, k, 2, (X, w, h) -> (h - line(X, 1.75, .955, 2.2, .925, 2.7, .82, 3.3, .735)) / .0145);
                rectFill(c, k, FWM, B);
                rectFill(c, k, FF1, A);
                rectFill(c, k, FF2, A);
                part(c, k, FF2, 0, .7, 1, .4, B);
                rectFill(c, k, FWEP, A);
                part(c, k, FWEP, 0, .60, 1, .45, B);
                rectFill(c, k, RWM, B);
                rectFill(c, k, RF1, A);
                rectFill(c, k, RF2, A);
                rectFill(c, k, RWEP, A);
                part(c, k, RWEP, 0, .56, 1, .46, B);
                mir = B;
                helmA = A;
                helmB = B;
                break;
            }
            case "fade": { // TSR：古銅色往車尾用一條比一條寬的斜紋漸變成奶油白
                c.setFillStyle(B);
                for (int i = 0; i < 9; i++) {
                    final double x = .84 + i * .125, hw = .008 + i * .0068;
                    stripe(c, k, -1, (X, w, h) -> (X - x - (.6 - h) * .55) / hw);
                }
                zone(c, k, -1, (X, w, h) -> X - 1.90 - (.6 - h) * .55);
                zone(c, k, 0, (X, w, h) -> .020 - w * (X > .75 || X > -.57 && X < -.20 ? 9 : 1));
                c.setFillStyle(A);
                stripe(c, k, -1, (X, w, h) -> (X - 2.86 - (.6 - h) * .55) / .030);
                c.setFillStyle(dark);
                zone(c, k, -1, (X, w, h) -> line(X, -1.2, .16, -.2, .31, .6, .385, 1.2, .33, 2.0, .22, 3.3, .18) - h);
                rectFill(c, k, FWM, A);
                rectFill(c, k, FF1, A);
                rectFill(c, k, FF2, B);
                rectFill(c, k, FWEP, A);
                for (int i = 0; i < 4; i++) slash(c, k, FWEP, .55 + i * .11, .40 + i * .11, .03 + i * .014, B);
                rectFill(c, k, RWM, A);
                rectFill(c, k, RF1, B);
                rectFill(c, k, RF2, B);
                rectFill(c, k, RWEP, B);
                part(c, k, RWEP, 0, .60, 1, .5, A);
                part(c, k, RWEP, 0, .555, 1, .02, A);
                helmA = B;
                helmB = A;
                break;
            }
            default: { // SOL：海軍藍，橘色波浪從鼻錐下方翻上引擎蓋
                c.setFillStyle(B);
                Zone wave = (X, w, h) -> {
                    double y = line(X, -1.2, .20, -.5, .30, .3, .41, 1.1, .455, 1.7, .495, 2.1, .485, 2.4, .505, 2.65, .60, 2.95, .70, 3.3, .72) + .022 * Math.sin(X * 4.3), q = line(X, -1.2, .02, .2, .040, 1.6, .065, 2.5, .10, 3.3, .05);
                    return (h - y) / q;
                };
                stripe(c, k, -1, wave);
                stripe(c, k, -1, (X, w, h) -> {
                    double y = line(X, -1.2, .25, -.5, .365, .3, .485, 1.1, .555, 1.7, .605, 1.95, .61, 3.3, .61) + .022 * Math.sin(X * 4.3 - .35);
                    return (h - y) / line(X, -1.2, .006, .2, .009, 1.5, .013, 1.92, .0004, 3.3, .0004);
                });
                zone(c, k, 0, (X, w, h) -> -1.015 + 1.2 * w * w - X);
                c.setFillStyle(dark);
                zone(c, k, 1, (X, w, h) -> line(X, .9, .20, 1.6, .20, 2.4, .175, 3.2, .16) - h);
                rectFill(c, k, FWM, A);
                part(c, k, FWM, 0, 0, 1, .2, B);
                rectFill(c, k, FF1, A);
                rectFill(c, k, FF2, B);
                rectFill(c, k, FWEP, A);
                part(c, k, FWEP, 0, .70, 1, .30, B);
                part(c, k, FWEP, 0, .60, 1, .035, B);
                rectFill(c, k, RWM, A);
                rectFill(c, k, RF1, A);
                rectFill(c, k, RF2, B);
                rectFill(c, k, RWEP, A);
                part(c, k, RWEP, 0, .52, 1, .15, B);
                part(c, k, RWEP, 0, .71, 1, .025, B);
                helmA = A;
                helmB = B;
                break;
            }
        }
        // 4.0.0-alpha.10：翼片後緣露出碳纖維（層次分明），引擎蓋與側箱的散熱百葉、車身板件的接縫
        for (int[] r : new int[][] {FWM, FF1, FF2, RWM, RF1}) part(c, k, r, -.01, .89, 1.02, .14, BLACK);
        for (int i = 0; i < 7; i++) slit(c, k, POD, .88, 3.22, 1.72 + .078 * i, .013, .13, .29);
        for (int i = 0; i < 6; i++) slit(c, k, COVER, CarShape.SPLIT, 3.30, 2.50 + .062 * i, .011, .47, .60);
        c.setFillStyle("rgba(6,8,10,.55)");
        for (double X : new double[] {-.60, .66}) seam(c, k, TUB, CarShape.NOSE, 1.80, X, .0, .85);
        seam(c, k, COVER, CarShape.SPLIT, 3.30, 2.42, .0, .9);
        seam(c, k, POD, .88, 3.22, 1.42, .05, .75);
        // 頭盔：底色、兩道環帶、頂部
        rectFill(c, k, HELM, helmA);
        part(c, k, HELM, -.01, .60, 1.02, .10, helmB);
        part(c, k, HELM, -.01, .73, 1.02, .03, helmB);
        part(c, k, HELM, -.01, -.01, 1.02, .16, helmB);
        part(c, k, HELM, .42, 0, .16, .5, helmB);
        // 色票
        String[] sw = {A, mir, halo, BLACK, "#f2f3f4", suit, "#0a0d12", dark};
        for (int i = 0; i < sw.length; i++) {
            c.setFillStyle(sw[i]);
            c.fillRect(40 * i * k, 880 * k, 40 * k, 40 * k);
        }
    }

    /** 一道散熱縫：暗色的開口，後緣一條亮邊。X = 位置、hw = 半寬、t0–t1 = 斷面範圍。 */
    private static void slit(Canvas2D.Ctx c, double k, int[] r, double a, double b, double X, double hw, double t0, double t1) {
        double px = (r[2] - 2) / (b - a), x = r[0] + 1 + (X - hw - a) * px, y = r[1] + 1 + (r[3] - 2) * t0, h = (r[3] - 2) * (t1 - t0), w = 2 * hw * px;
        c.setFillStyle("#08090b");
        c.fillRect(x * k, y * k, w * k, h * k);
        c.setFillStyle("rgba(255,255,255,.35)");
        c.fillRect((x + w) * k, y * k, 1.6 * k, h * k);
    }

    /** 板件接縫：一條細暗線。 */
    private static void seam(Canvas2D.Ctx c, double k, int[] r, double a, double b, double X, double t0, double t1) {
        c.fillRect((r[0] + 1 + (X - a) * (r[2] - 2) / (b - a)) * k, (r[1] + 1 + (r[3] - 2) * t0) * k, 1.5 * k, (r[3] - 2) * (t1 - t0) * k);
    }

    /** 變暗的顏色（#rrggbb）。 */
    static String shade(String hex, double f) {
        int v = Integer.parseInt(hex.substring(1), 16);
        return "rgb(" + (int) ((v >> 16 & 255) * f) + "," + (int) ((v >> 8 & 255) * f) + "," + (int) ((v & 255) * f) + ")";
    }

    // ================= 車號與隊名 =================
    /** 貼片的版面（256×256）：車號、隊名、代號。 */
    static final int[] D_NUM = {0, 0, 160, 136}, D_NAME = {0, 144, 256, 40}, D_CODE = {0, 192, 128, 64}, D_AD1 = {132, 192, 124, 30}, D_AD2 = {132, 224, 124, 30};
    /** 每支車隊的兩個虛構贊助商（車隊代號、前翼端板、駕駛艙前方；與賽道看板同一批品牌）。 */
    private static final String[] ADS = {"HLD", "MERIDIAN", "ARCLINE", "KST", "LUMEO", "PORTA AIR", "ODN", "VOLTA", "LUMEO", "VRG", "NORDVIK", "CASTA", "TSR", "CASTA", "MERIDIAN", "SOL", "ARCLINE", "NORDVIK"};

    static double[] decal(int[] r) {
        return new double[] {r[0] / 256.0, 1 - r[1] / 256.0, (r[0] + r[2]) / 256.0, 1 - (r[1] + r[3]) / 256.0};
    }

    /** 車號要在兩種底色上都看得清楚：白字黑邊，或深色字淺邊。 */
    static Three.Texture decals(Team t, int num, int z) {
        boolean light = "stripe".equals(t.pat) || "fade".equals(t.pat);
        String ink = light ? "#121417" : "#ffffff", edge = light ? "rgba(255,255,255,.85)" : "rgba(8,10,12,.85)";
        return Gfx.canvasTex(z, z, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            c.scale(z / 256.0, z / 256.0);
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.setLineJoin("round");
            c.setFont("italic 800 138px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setStrokeStyle(edge);
            c.setLineWidth(9);
            c.strokeText(String.valueOf(num), 78, 76);
            c.setFillStyle(ink);
            c.fillText(String.valueOf(num), 78, 76);
            c.setFont("800 36px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setFillStyle("stripe".equals(t.pat) ? t.base : ink);
            Canvas2D.fillTextMax(c, t.name.toUpperCase(), 128, 166, 246);
            c.setFont("800 66px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setFillStyle("split".equals(t.pat) ? "#ffffff" : "fade".equals(t.pat) ? "#3a2a1c" : "band".equals(t.pat) ? t.acc : ink);
            Canvas2D.fillTextMax(c, t.code, 64, 227, 122);
            for (int i = 0; i < ADS.length; i += 3)
                if (ADS[i].equals(t.code)) {
                    c.setFont("800 24px \"Saira Condensed\",Arial Narrow,sans-serif");
                    c.setLineWidth(4);
                    for (int a = 0; a < 2; a++) {
                        c.setFillStyle(ink);
                        c.strokeText(ADS[i + 1 + a], 194, 208 + 32 * a);
                        c.fillText(ADS[i + 1 + a], 194, 208 + 32 * a);
                    }
                }
        }, false);
    }

    // ================= 共用貼圖 =================
    private static Three.Texture weave, band, shadow;

    /** 碳纖維斜紋（灰階，乘在頂點顏色上）；四個角是純白，給不用紋路的零件。 */
    static Three.Texture weave() {
        if (weave != null) return weave;
        weave = Gfx.canvasTex(64, 64, (c, w, h) -> {
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 8; x++) {
                    int p = (x + y) % 4;
                    c.setFillStyle(p == 0 ? "#d2d2d2" : p == 1 ? "#ffffff" : p == 2 ? "#c4c4c4" : "#a6a6a6");
                    c.fillRect(x * 8, y * 8, 8, 8);
                }
            c.setFillStyle("#ffffff");
            for (int[] q : new int[][] {{0, 0}, {62, 0}, {0, 62}, {62, 62}}) c.fillRect(q[0], q[1], 2, 2);
        }, true);
        Gfx.keep(weave);
        return weave;
    }

    /** 胎壁：兩段色環弧線、原創字樣（白色，顏色由材質決定）。 */
    static Three.Texture band() {
        if (band != null) return band;
        band = Gfx.canvasTex(512, 512, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            double m = w / 2.0, u = w / .72;
            c.setStrokeStyle("#fff");
            c.setLineWidth(.0135 * u);
            for (int k = 0; k < 2; k++) {
                c.beginPath();
                c.arc(m, m, .306 * u, -.62 + k * Math.PI, .62 + k * Math.PI);
                c.stroke();
            }
            c.setFillStyle("#fff");
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.setFont("italic 800 " + Math.round(.046 * u) + "px \"Saira Condensed\",Arial Narrow,sans-serif");
            around(c, "GRID·26", m, .303 * u, -Math.PI / 2, .118);
            around(c, "SLICK", m, .303 * u, Math.PI / 2, .118);
        }, false);
        Gfx.keep(band);
        return band;
    }

    /** 沿圓弧排的字（字頭朝外）。 */
    private static void around(Canvas2D.Ctx c, String t, double m, double r, double a0, double step) {
        int n = t.length();
        for (int i = 0; i < n; i++) {
            double a = a0 + (i - (n - 1) / 2.0) * step;
            c.save();
            c.translate(m + Math.cos(a) * r, m + Math.sin(a) * r);
            c.rotate(a + Math.PI / 2);
            c.fillText(t.substring(i, i + 1), 0, 0);
            c.restore();
        }
    }

    /** 地面陰影：車底較深，四個輪子與前後翼的形狀，邊緣柔和。 */
    static Three.Texture shadow() {
        if (shadow != null) return shadow;
        shadow = Gfx.canvasTex(128, 256, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            // 平面 2.5 × 5.9 m：X 從 −1.49 到 4.41
            double kx = w / 2.5, ky = h / 5.9;
            double[][] b = { // {中心 w, 中心 X, 半寬, 半長, 深度}
                    {0, 1.75, .95, 1.75, .62}, {0, -.70, 1.05, .55, .34}, {0, 3.75, .80, .60, .40}, {.80, 0, .30, .52, .55}, {-.80, 0, .30, .52, .55}, {.76, 3.4, .33, .52, .55}, {-.76, 3.4, .33, .52, .55}};
            for (double[] q : b) {
                c.save();
                c.translate(w / 2.0 + q[0] * kx, (q[1] + 1.49) * ky);
                c.scale(q[2] * kx, q[3] * ky);
                Canvas2D.Gradient g = c.createRadialGradient(0, 0, 0, 0, 0, 1);
                g.addColorStop(0, "rgba(0,0,0," + q[4] + ")");
                g.addColorStop(.62, "rgba(0,0,0," + q[4] * .72 + ")");
                g.addColorStop(1, "rgba(0,0,0,0)");
                c.setFillGradient(g);
                c.fillRect(-1, -1, 2, 2);
                c.restore();
            }
        }, false);
        Gfx.keep(shadow);
        return shadow;
    }
}
