package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.render.CarShape.Loft;

import java.util.ArrayList;
import java.util.List;

/**
 * 依 {@link CarShape} 的尺寸做出一種細緻度的全部零件（4.0）。
 *
 * <p>d = 0：高畫質的近處；1：中畫質的近處、高畫質的中距離；2：低畫質的近處、中畫質的中距離；3：遠處。
 * 0、1 的防護環、襟翼、頭盔、方向盤、色環是分開的零件；2 的防護環併進車身、色環併進輪胎；3 只剩車身、黑色零件與輪子。
 */
final class CarBuild {
    private static final double PI = Math.PI;
    private final int d;
    /** 烤漆零件與其他零件（碳纖維、金屬、橡膠、內裝）。 */
    private CarMesh paint = new CarMesh(), parts = new CarMesh();

    CarBuild(int d) {
        this.d = d;
    }

    /** 依細緻度選一個數字。 */
    private int n(int a, int b, int c, int e) {
        return d == 0 ? a : d == 1 ? b : d == 2 ? c : e;
    }

    // ---- 顏色 ----
    private static final int CARBON = 0x24272b, FLOOR = 0x17191c, DARK = 0x050607, METAL = 0x9aa1a8, STEEL = 0x5b6066, PAD = 0x1a1c20, WOOD = 0x3a3129;

    private CarMesh carbon() {
        return parts.color(CARBON, .55);
    }

    private CarMesh floor() {
        return parts.color(FLOOR, .42);
    }

    private CarMesh sw(CarMesh m, int k, double gloss) {
        double[] u = CarPaint.swatch(k);
        return m.swatch(u[0], u[1], gloss);
    }

    CarShape.Set make() {
        CarShape.Set s = new CarShape.Set();
        shell();
        frontWing(paint, parts);
        rearWing();
        underbody();
        rear();
        suspension();
        cockpit();
        if (d == 2) column(parts);
        if (d == 3) { // 遠處：襟翼、頭盔直接併進車身（關閉的角度）
            flapsF(paint, 0, 0);
            flapsR(paint, 0, 0);
            helmet(paint, 0, 0);
        }
        // 駕駛艙視角用的車身：後照鏡換成鏡頭看得到的位置
        CarMesh base = paint, base2 = parts;
        if (d < 3) {
            paint = base.copy();
            parts = base2.copy();
            detailsCp();
            s.bodyCp = paint.build();
            s.partsCp = parts.build();
        }
        paint = base;
        parts = base2;
        if (d >= 2) halo(paint, false); // 粗的級別把防護環併進車身；駕駛艙版本（上面）用自己的那一個，不可以重複
        details();
        mirrors(paint, parts);
        s.body = paint.build();
        s.parts = parts.build();
        if (d < 2) s.halo = one(m -> halo(m, false));
        if (d < 3) s.haloCp = one(m -> halo(m, true));
        if (d < 3) {
            s.fFlap = at(one(m -> flapsF(m, 0, 0)), F_PIVOT);
            s.rFlap = at(one(m -> flapsR(m, 0, 0)), R_PIVOT);
            s.head = one(m -> helmet(m, 0, 0));
            s.sw = one(this::wheelSw);
            s.col = one(this::column);
            s.num = one(this::numbers);
        }
        s.light = one(this::lights);
        s.amber = one(this::amber);
        s.wheelF = new Three.Geometry[com.grid2026.tyre.Tyres.COL.length];
        s.wheelR = new Three.Geometry[s.wheelF.length];
        for (int c = 0; c < s.wheelF.length; c++) { // 只有中距離（色環併進輪胎）各種配方不同
            final int k = c;
            s.wheelF[c] = c > 0 && d != 2 ? s.wheelF[0] : one(m -> wheel(m, true, k));
            s.wheelR[c] = c > 0 && d != 2 ? s.wheelR[0] : one(m -> wheel(m, false, k));
        }
        if (d < 2) {
            s.bandF = one(m -> band(m, true));
            s.bandR = one(m -> band(m, false));
        }
        return s;
    }

    private interface Part {
        void add(CarMesh m);
    }

    private static Three.Geometry one(Part p) {
        CarMesh m = new CarMesh();
        p.add(m);
        return m.build();
    }

    /** 襟翼的轉軸（X、高）：幾何改成相對於轉軸。 */
    static final double[] F_PIVOT = {-.925, .135}, R_PIVOT = {3.800, .806};

    private static Three.Geometry at(Three.Geometry g, double[] p) {
        g.translate(0, -p[1], -(CarMesh.FRONT - p[0]));
        return g;
    }

    // ================= 車身 =================
    private static double[] arr(List<Double> l) {
        double[] a = new double[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }

    private void shell() {
        final double[] c = new double[2];
        // ---- 鼻錐與單體殼（一半，再鏡射） ----
        List<Double> xs = new ArrayList<>();
        int nn = n(6, 4, 3, 2);
        for (int i = 0; i <= nn; i++) xs.add(CarShape.NOSE + .06 * (1 - Math.cos(PI / 2 * i / nn)));
        int nf = n(14, 8, 5, 3);
        double a0 = CarShape.NOSE + .06, a1 = CarShape.OPEN0;
        for (int i = 1; i < nf; i++) xs.add(a0 + (a1 - a0) * i / nf);
        if (d < 3) {
            int no = n(16, 11, 6, 4);
            double[] f = new double[no + 1];
            for (int i = 0; i <= no; i++) {
                double p = (1 - Math.cos(PI * i / no)) / 2;
                f[i] = p;
                xs.add(CarShape.OPEN0 + (CarShape.OPEN1 - CarShape.OPEN0) * p);
            }
        } else {
            xs.add(CarShape.OPEN0);
            xs.add(1.40);
            xs.add(CarShape.OPEN1);
        }
        xs.add(CarShape.SPLIT + .001);
        double[] us = arr(xs);
        int nt = n(16, 11, 7, 5);
        int b = paint.count(), i0 = paint.indices();
        sw(paint, 0, 1);
        paint.color(0xffffff, 1);
        Loft A = CarShape.TUB;
        final boolean cut = d < 3;
        paint.skin(0, nt, us, null, (u, v, o) -> {
            double X = u, w = cut ? CarShape.open(X) : 0, t0 = w > 0 ? A.tAtW(X, w, .45) : 0, t = t0 + (1 - t0) * v;
            tub(X, t, o);
            o[6] = t;
        }, CarBuild::tub);
        final int tubEnd = paint.count() - nt - 1; // 單體殼的最後一排
        paint.normals(b, nt + 1, 0, 0, 1); // 鼻尖收成一點：朝前
        paint.mirror(b, i0);
        // ---- 引擎蓋 ----
        Loft B = CarShape.COVER;
        b = paint.count();
        i0 = paint.indices();
        int nc = n(15, 9, 6, 4);
        double[] ts = d == 0 ? null : d == 1 ? null : d == 2 ? new double[] {0, .07, 1 / 8.0, 2 / 8.0, 3 / 8.0, 4 / 8.0, 5 / 8.0, 6 / 8.0, 6.5 / 8, 7 / 8.0} : new double[] {0, 1 / 8.0, 2 / 8.0, 3 / 8.0, 4 / 8.0, 5 / 8.0, 6 / 8.0, 7 / 8.0};
        paint.color(0xffffff, 1).skin(nc, n(24, 15, 0, 0), null, ts, (u, v, o) -> {
            double X = CarShape.SPLIT + (3.30 - CarShape.SPLIT) * u, t = d < 2 ? v * 7.4 / 8 : v;
            B.at(X, t, c);
            o[0] = c[0];
            o[1] = c[1];
            o[2] = X;
            CarPaint.uvCover(X, t, o);
            o[5] = 1 - .35 * CarShape.smooth(6.2 / 8, 7 / 8.0, t);
        }, null);
        paint.matchNormals(b, (ts != null ? ts.length : n(24, 15, 0, 0) + 1), tubEnd, nt + 1, .02); // 跟單體殼的接縫
        paint.mirror(b, i0);
        intake();
        // 車尾的散熱出口（暗面）
        double[][] out = new double[2 * 9][];
        for (int k = 0; k < 9; k++) {
            B.at(3.296, k / 8.0 * 7 / 8, c);
            out[k] = new double[] {c[0], c[1], 3.296};
            out[17 - k] = new double[] {-c[0], c[1], 3.296};
        }
        parts.plain(DARK, 0).cap(out, 0, 0, 1);
        // ---- 側箱 ----
        Loft P = CarShape.POD;
        b = paint.count();
        i0 = paint.indices();
        int ns = n(18, 11, 7, 4);
        double[] ss = new double[ns + 1];
        for (int i = 0; i <= ns; i++) ss[i] = Math.pow((double) i / ns, 1.35);
        double[] tp = d < 2 ? null : d == 2 ? new double[] {0, 1 / 6.0, 2 / 6.0, 2.5 / 6, 3 / 6.0, 3.5 / 6, 4 / 6.0, 5 / 6.0, 1} : new double[] {0, 1 / 6.0, 2 / 6.0, 3 / 6.0, 4 / 6.0, 5 / 6.0, 1};
        paint.color(0xffffff, 1).skin(0, n(20, 12, 0, 0), ss, tp, (u, v, o) -> {
            double l = CarShape.lip(v), X = l + (P.x1 - l) * u;
            pod(X, v, o);
            o[6] = v;
        }, null);
        paint.mirror(b, i0);
        inlet();
        b = parts.count();
        i0 = parts.indices();
        double[][] end = new double[10][];
        for (int k = 0; k < 9; k++) {
            P.at(P.x1 - .004, k / 8.0, c);
            end[k] = new double[] {c[0], c[1], P.x1 - .004};
        }
        end[9] = new double[] {0, .11, P.x1 - .004};
        parts.plain(DARK, 0).cap(end, 0, 0, 1);
        parts.mirror(b, i0);
    }

    /** 單體殼上一點（鼻尖收圓）。 */
    static void tub(double X, double t, double[] o) {
        double[] c = new double[2];
        CarShape.TUB.at(X, t, c);
        double r = CarShape.NOSE + .06 - X;
        if (r > 0) {
            double k = Math.sqrt(Math.max(0, 1 - r * r / .0036)), hc = .172 + (X - CarShape.NOSE) * .5;
            c[0] *= k;
            c[1] = hc + (c[1] - hc) * k;
        }
        o[0] = c[0];
        o[1] = c[1];
        o[2] = X;
        CarPaint.uvTub(X, t, o);
        // 底面與側箱前方比較暗（鼻尖收成一點的地方不變暗，才不會有暗角）
        o[5] = 1 - .45 * CarShape.smooth(.70, .92, t) * CarShape.smooth(CarShape.NOSE + .01, CarShape.NOSE + .12, X);
    }

    static void pod(double X, double t, double[] o) {
        double[] c = new double[2];
        CarShape.POD.at(X, t, c);
        o[0] = c[0];
        o[1] = c[1];
        o[2] = X;
        CarPaint.uvPod(X, t, o);
        // 內切的凹陷：越往下越暗（底板擋住天光）
        o[5] = 1 - .74 * CarShape.smooth(.60, .96, t);
    }

    /** 頭部後方的進氣口：正面圓角三角形、內部暗、下方是車身色的擋板。 */
    private void intake() {
        Loft A = CarShape.TUB, B = CarShape.COVER;
        double X0 = CarShape.SPLIT, T = 4 / 8.0;
        int nk = n(12, 8, 4, 3);
        final double[] c = new double[2];
        final double floorY = .842;
        // 弧形外緣往前收圓、再往內折
        if (d < 3) {
            int b = paint.count(), i0 = paint.indices();
            sw(paint, 2, 1);
            double[][] ring = {{0, 0}, {-.009, .004}, {-.012, .012}, {-.006, .021}, {.03, .026}};
            paint.grid(nk, ring.length - 1, null, null, false, 1, (u, v, o) -> {
                double t = u * T;
                B.at(X0, t, c);
                double[] r = ring[(int) Math.round(v * (ring.length - 1))];
                double cy = .86, dx = c[0], dy = c[1] - cy, l = Math.hypot(dx, dy) + 1e-9, in = r[1] * CarShape.smooth(T, T * .72, t);
                o[0] = Math.max(0, c[0] - dx / l * in);
                o[1] = c[1] - dy / l * in;
                o[2] = X0 + r[0];
            });
            paint.mirror(b, i0);
        }
        // 下方擋板（車身色）：從單體殼的上緣到進氣口下緣
        int b = paint.count(), i0 = paint.indices();
        sw(paint, 0, 1);
        paint.grid(nk, 3, null, null, false, 1, (u, v, o) -> {
            double w = .262 * u;
            double top = Math.min(coverAt(w) - .004, floorY + .035 * Math.pow(w / .142, 4)), bot = tubAt(w) - .02;
            double s = v;
            o[0] = w;
            o[1] = bot + (top - bot) * s;
            o[2] = X0 + .004 - .014 * Math.sin(Math.min(1, s * 1.05) * PI) * (1 - u) + (s > .99 ? .012 : 0);
            o[5] = .72 + .28 * s;
        });
        fixFacing(b, i0, paint);
        // 進氣口內部
        b = parts.count();
        i0 = parts.indices();
        parts.plain(DARK, 0);
        parts.grid(nk, 1, null, null, false, 1, (u, v, o) -> {
            double w = .146 * u, y0 = floorY - .01, y1 = coverAt(w) - .012;
            o[0] = w;
            o[1] = y0 + (Math.max(y0, y1) - y0) * v;
            o[2] = X0 + .016;
        });
        fixFacing(b, i0, parts);
        // 中間的直隔板
        if (d < 2) {
            sw(paint, 3, .7);
            paint.strut(0, floorY - .01, X0 + .012, 0, 1.0, X0 + .012, .02, .008, 6);
        }
    }

    /** 正面朝前的面片：確認朝向之後鏡射。 */
    private static void fixFacing(int b, int i0, CarMesh m) {
        m.faceFront(b, i0);
        m.mirror(b, i0);
    }

    private static double coverAt(double w) {
        double[] c = new double[2];
        CarShape.COVER.at(CarShape.SPLIT, CarShape.COVER.tAtW(CarShape.SPLIT, w, 6 / 8.0), c);
        return c[1];
    }

    private static double tubAt(double w) {
        double[] c = new double[2];
        CarShape.TUB.at(CarShape.SPLIT, CarShape.TUB.tAtW(CarShape.SPLIT, w, .5), c);
        return c[1];
    }

    /** 側箱進氣口：前緣圓弧往內折，裡面是往後的暗色風道。 */
    private void inlet() {
        final double T = 5 / 6.0;
        final int nk = n(16, 10, 6, 4);
        final double[] o0 = new double[6];
        double cx = 0, cy = 0;
        for (int k = 0; k <= 10; k++) {
            double t = T * k / 10;
            pod(CarShape.lip(t), t, o0);
            cx += o0[0] / 11;
            cy += o0[1] / 11;
        }
        final double mx = cx, my = cy;
        double[][] ring = {{0, 0}, {-.012, .005}, {-.016, .015}, {-.008, .025}, {.04, .032}};
        int b = paint.count(), i0 = paint.indices();
        if (d < 3) {
            sw(paint, 3, .8);
            paint.grid(nk, ring.length - 1, null, null, false, 1, (u, v, o) -> {
                double t = T * u;
                pod(CarShape.lip(t), t, o0);
                double[] r = ring[(int) Math.round(v * (ring.length - 1))];
                double dx = o0[0] - mx, dy = o0[1] - my, l = Math.hypot(dx, dy) + 1e-9, e = CarShape.smooth(0, .12, u) * CarShape.smooth(1, .9, u);
                o[0] = o0[0] - dx / l * r[1] * (.3 + .7 * e);
                o[1] = o0[1] - dy / l * r[1];
                o[2] = o0[2] + r[0] * (.4 + .6 * e);
            });
            paint.mirror(b, i0);
        }
        b = parts.count();
        i0 = parts.indices();
        parts.plain(0x0c0e10, 0);
        parts.grid(nk, 2, null, null, false, -1, (u, v, o) -> {
            double t = T * u, in = .03 + .055 * v;
            pod(CarShape.lip(t), t, o0);
            double dx = o0[0] - mx, dy = o0[1] - my, l = Math.hypot(dx, dy) + 1e-9;
            o[0] = o0[0] - dx / l * in;
            o[1] = o0[1] - dy / l * in;
            o[2] = o0[2] + .03 + (1.42 - o0[2]) * v;
            o[5] = .45 - .35 * v;
        });
        double[][] back = new double[nk + 3][];
        for (int k = 0; k <= nk; k++) {
            double t = T * k / nk;
            pod(CarShape.lip(t), t, o0);
            double dx = o0[0] - mx, dy = o0[1] - my, l = Math.hypot(dx, dy) + 1e-9;
            back[k] = new double[] {o0[0] - dx / l * .06, o0[1] - dy / l * .06, 1.40};
        }
        back[nk + 1] = new double[] {.2, .33, 1.40};
        back[nk + 2] = new double[] {.2, .52, 1.40};
        parts.plain(DARK, 0).cap(back, 0, 0, -1);
        parts.mirror(b, i0);
    }

    // ================= 前翼 =================
    private static final double FW = .655;

    private static double fwLe(double w) {
        double s = Math.abs(w) / FW;
        return -1.160 + .185 * s * s;
    }

    private void frontWing(CarMesh m, CarMesh k) {
        double[] tx = CarPaint.rect(CarPaint.FWM);
        m.color(0xffffff, 1).foil(n(32, 20, 8, 4), n(14, 10, 6, 4), (u, s) -> {
            double w = -FW + 2 * FW * u, a = Math.abs(w) / FW;
            s[0] = w;
            s[1] = .131 - .043 * CarShape.smooth(.12, .5, a) + .010 * CarShape.smooth(.7, 1, a);
            s[2] = fwLe(w);
            s[3] = .245 - .03 * a;
            s[4] = .05 + .05 * CarShape.smooth(.15, .5, a);
            s[5] = .5 * .115;
            s[6] = .035;
        }, tx, false);
        // 端板：上緣往後升高、下緣貼近地面，外側有小翼與踏板
        int b = m.count(), i0 = m.indices();
        double[] ep = CarPaint.rect(CarPaint.FWEP);
        double x0 = -.990, x1 = -.308;
        double[] xs = d < 2 ? new double[] {-.990, -.987, -.978, -.963, -.940, -.90, -.80, -.68, -.56, -.46, -.418, -.390, -.360, -.335, -.308} : d == 2 ? new double[] {-.990, -.975, -.94, -.80, -.60, -.418, -.36, -.308} : new double[] {-.990, -.95, -.418, -.36, -.308};
        for (int i = 0; i < xs.length; i++) xs[i] = (xs[i] - x0) / (x1 - x0);
        m.color(0xffffff, 1);
        m.plate(x0, x1, 0, n(3, 2, 1, 1), xs, CarBuild::fwepTop, X -> .046 + .05 * (1 - Math.sqrt(Math.max(0, 1 - Math.pow(Math.max(0, (-.955 - X) / .035), 2)))), CarBuild::fwepSide, .016, new double[] {ep[0], ep[1], ep[2], ep[3], .04, .40});
        if (d < 3) {
            // 踏板：端板下緣往外的薄片，中間略拱起
            sw(m, 3, .75);
            sheet(m, n(7, 4, 2, 2), n(6, 4, 2, 2), .012, (u, v, o) -> {
                double w = .662 + .213 * v, f = -.905 + .13 * v * v;
                o[0] = w;
                o[2] = f + (-.308 - f) * u;
                o[1] = .050 + .022 * Math.sin(v * PI) * (1 - .5 * u);
            });
            if (d < 2) m.plate(-.775, -.312, n(5, 3, 3, 2), 1, null, X -> .072 + .036 * CarShape.smooth(-.775, -.5, X), X -> .040, (X, y) -> .872, .011, null);
            // 端板外側的小翼
            sw(m, 1, 1);
            sheet(m, n(7, 4, 2, 2), n(3, 2, 1, 1), .010, (u, v, o) -> {
                double X = -.80 + .385 * u;
                o[2] = X;
                o[0] = fwepSide(X, .14) + .165 * v * Math.pow(u, .8);
                o[1] = .107 + .072 * u + .012 * v * v;
            });
            if (d < 2) {
                // 4.0.0-alpha.10：踏板上的直立導片，與端板上緣的碳纖維包邊
                sw(m, 3, .75);
                m.plate(-.70, -.33, n(5, 3, 2, 2), 1, null, X -> .078 + .052 * CarShape.smooth(-.70, -.42, X), X -> .055, (X, y) -> .770 + .030 * CarShape.smooth(-.70, -.33, X), .008, null);
                m.plate(-.925, -.425, n(6, 4, 2, 2), 1, null, X -> fwepTop(X) + .003, X -> fwepTop(X) - .012, CarBuild::fwepSide, .021, null);
            }
        }
        m.mirror(b, i0);
        // 主翼與鼻錐之間的兩片支架
        b = k.count();
        i0 = k.indices();
        k.color(CARBON, .55).plate(-1.03, -.85, 4, 1, null, X -> .185 + (X + 1.03) * .12, X -> .118, (X, y) -> .062, .016, null);
        // 主翼與襟翼之間的固定片（看得出三層翼片是分開的）
        if (d < 2) for (double w : new double[] {.265, .455}) {
            double x = fwLe(w) + .155;
            k.plate(x, x + .175, n(4, 3, 2, 2), 1, null, X -> .140 + .045 * CarShape.smooth(x + .02, x + .175, X), X -> .092 + .030 * CarShape.smooth(x, x + .175, X), (X, y) -> w, .006, null);
        }
        k.mirror(b, i0);
    }

    static double fwepTop(double X) {
        double s = (X + .990) / .055, base = .287 + (X + .930) * (.392 - .287) / (.930 - .418);
        if (s < 1) return .118 + (base - .118) * Math.sqrt(Math.max(0, 1 - (1 - s) * (1 - s)));
        if (X < -.418) return base;
        return X < -.360 ? .392 - .262 * (X + .418) / .058 : .130 - .040 * (X + .360) / .052;
    }

    static double fwepSide(double X, double y) {
        return .655 + .022 * CarShape.smooth(-.99, -.6, X) + .012 * Math.sin((y - .05) / .34 * PI) * (X < -.6 ? 1 : 1);
    }

    /** 前翼兩片可動襟翼（左右各一段，內側接在鼻錐側面）。 */
    private void flapsF(CarMesh m, double a, double z) {
        double[] t1 = CarPaint.rect(CarPaint.FF1), t2 = CarPaint.rect(CarPaint.FF2);
        for (int e = 0; e < 2; e++) {
            final boolean second = e == 1;
            int b = m.count(), i0 = m.indices();
            m.color(0xffffff, 1).foil(n(14, 9, 4, 2), n(12, 8, 6, 4), (u, s) -> {
                double w = .118 + (FW - .012 - .118) * u, q = w / FW, x0 = fwLe(w) + .205 - .025 * q, h0 = .148 - .020 * CarShape.smooth(.12, .5, q) + .012 * CarShape.smooth(.7, 1, q);
                double a1 = .28 + .09 * q, c1 = .180 - .02 * q;
                s[0] = w;
                if (!second) {
                    s[1] = h0;
                    s[2] = x0;
                    s[3] = c1;
                    s[4] = a1;
                    s[5] = .5 * .10;
                    s[6] = .045;
                } else {
                    s[1] = h0 + c1 * .90 * Math.sin(a1) + .029;
                    s[2] = x0 + c1 * .87;
                    s[3] = .150 - .015 * q;
                    s[4] = .56 + .12 * q;
                    s[5] = .5 * .09;
                    s[6] = .045;
                }
            }, second ? t2 : t1, true);
            m.mirror(b, i0);
        }
    }

    /** 有厚度的薄片：f 給上表面，往下 th 是下表面，四邊封起來。 */
    private static void sheet(CarMesh m, int nu, int nv, double th, CarMesh.Surf f) {
        int L = 2 * nv + 2;
        double[] vs = new double[L + 1];
        for (int k = 0; k <= L; k++) vs[k] = k;
        double[] c = new double[6];
        m.grid(nu, 0, null, vs, true, 1, (u, v, o) -> {
            int k = (int) Math.round(v) % L;
            boolean up = k <= nv;
            double q = up ? (double) k / nv : (double) (2 * nv + 1 - k) / nv;
            f.at(u, q, c);
            o[0] = c[0];
            o[1] = c[1] - (up ? 0 : th);
            o[2] = c[2];
            o[3] = c[0] * CarMesh.WEAVE;
            o[4] = c[2] * CarMesh.WEAVE;
            o[5] = up ? c[5] == 0 ? 1 : c[5] : .8;
        });
        for (int e = 0; e < 2; e++) {
            double[][] p = new double[2 * nv + 2][];
            for (int k = 0; k <= nv; k++) {
                f.at(e, (double) k / nv, c);
                p[k] = new double[] {c[0], c[1], c[2]};
                p[2 * nv + 1 - k] = new double[] {c[0], c[1] - th, c[2]};
            }
            f.at(e == 0 ? .1 : .9, .5, c);
            double dX = p[nv / 2][2] - c[2];
            m.cap(p, 0, 0, dX);
        }
    }

    // ================= 後翼 =================
    private void rearWing() {
        CarMesh m = paint;
        double[] tx = CarPaint.rect(CarPaint.RWM);
        // 主翼兩端往上翻、蓋在端板上緣
        double[] ws = d == 1 ? new double[] {0, .012, .035, .065, .10, .17, .5, .83, .90, .935, .965, .988, 1} : d == 0 ? new double[] {0, .010, .025, .045, .07, .10, .17, .28, .5, .72, .83, .90, .93, .955, .975, .990, 1} : d == 2 ? new double[] {0, .03, .07, .11, .5, .89, .93, .97, 1} : new double[] {0, .04, .11, .89, .96, 1};
        m.color(0xffffff, 1).foil(ws.length - 1, n(14, 10, 6, 4), (u, s) -> {
            double w = -.613 + 1.226 * ws[(int) Math.round(u * (ws.length - 1))], a = Math.abs(w) / .613, tip = CarShape.smooth(.80, .985, a);
            s[0] = w;
            s[1] = .790 + .086 * tip;
            s[2] = 3.583 + .006 * a * a;
            s[3] = .215 - .030 * tip;
            s[4] = .075 - .055 * tip;
            s[5] = .5 * .14;
            s[6] = .05 * (1 - tip);
        }, tx, true);
        int b = m.count(), i0 = m.indices();
        double[] ep = CarPaint.rect(CarPaint.RWEP);
        m.color(0xffffff, 1);
        double[] xs;
        if (d < 2) {
            xs = new double[] {3.585, 3.605, 3.630, 3.650, 3.662, 3.670, 3.735, 3.752, 3.775, 3.795, 3.90, 3.975, 3.980, 3.984, 3.995, 4.015, 4.050, 4.108};
        } else if (d == 2) xs = new double[] {3.585, 3.64, 3.67, 3.735, 3.795, 3.98, 3.995, 4.03, 4.108};
        else xs = new double[] {3.585, 3.67, 3.74, 3.79, 3.98, 4.0, 4.108};
        double[] us = new double[xs.length];
        for (int i = 0; i < us.length; i++) us[i] = (xs[i] - 3.585) / (4.108 - 3.585);
        rows = n(8, 5, 2, 1);
        rowLo = 1e9;
        rowHi = -1e9;
        for (double x : xs) {
            rowLo = Math.min(rowLo, rwepBot(x));
            rowHi = Math.max(rowHi, rwepTop(x));
        }
        m.plate(3.585, 4.108, 0, rows, us, CarBuild::rwepTop, CarBuild::rwepBot, CarBuild::rwepSide, .016, new double[] {ep[0], ep[1], ep[2], ep[3], .20, .92});
        if (d < 2) { // 端板下緣的碳纖維包邊與外側的直立導片
            sw(m, 3, .75);
            m.plate(3.745, 4.105, n(5, 3, 2, 2), 1, null, X -> rwepBot(X) + .016, X -> rwepBot(X) - .003, CarBuild::rwepSide, .022, null);
            m.plate(3.80, 4.06, n(4, 3, 2, 2), 1, null, X -> rwepBot(X) + .115, X -> rwepBot(X) + .012, (X, y) -> rwepSide(X, y) + .010 + .030 * CarShape.smooth(3.80, 3.95, X), .006, null);
        }
        m.mirror(b, i0);
        // 襟翼的作動器（中間的小整流罩）
        if (d < 3) rounded(carbon(), 0, .846, 3.735, .021, .024, .085, .75, n(12, 8, 5, 4), n(8, 5, 4, 3));
    }

    static double rwepTop(double X) {
        double top = .858 + .046 * CarShape.smooth(3.70, 3.795, X);
        if (X < 3.640) { // 前緣上方的圓角
            double s = 1 - Math.max(0, X - 3.585) / .055;
            return top - .055 * (1 - Math.sqrt(Math.max(0, 1 - s * s)));
        }
        if (X <= 3.98) return top;
        double s = Math.min(1, (X - 3.98) / .128); // 後方上角往下收
        return top - .150 * (1 - Math.sqrt(Math.max(0, 1 - s * s * .98)));
    }

    static double rwepBot(double X) {
        if (X < 3.74) return .60 - (X - 3.585) * (.60 - .222) / .155;
        return .222 + (X - 3.74) * (.330 - .222) / (4.108 - 3.74);
    }

    static double rwepSide(double X, double y) {
        return .610 - .058 * CarShape.smooth(.72, .58, y) - .078 * CarShape.smooth(.60, .22, y);
    }

    /** 後翼兩片可動襟翼（在兩片端板之間）。 */
    private void flapsR(CarMesh m, double a, double z) {
        double[] t1 = CarPaint.rect(CarPaint.RF1), t2 = CarPaint.rect(CarPaint.RF2);
        for (int e = 0; e < 2; e++) {
            final boolean second = e == 1;
            m.color(0xffffff, 1).foil(n(4, 3, 2, 1), n(14, 10, 6, 4), (u, s) -> {
                s[0] = -.598 + 1.196 * u;
                s[1] = second ? .859 : .803;
                s[2] = second ? 3.892 : 3.790;
                s[3] = second ? .108 : .128;
                s[4] = second ? .52 : .38;
                s[5] = .5 * (second ? .10 : .12);
                s[6] = .05;
            }, second ? t2 : t1, true);
        }
    }

    // ================= 底板、擴散器、導流板 =================
    /** 底板的細節：側緣外翻的長條翼片與支撐、後輪前方的直立擋片、前緣的導流片。 */
    private void floorEdge() {
        CarMesh m = carbon();
        int b = m.count(), i0 = m.indices();
        sheet(m, n(10, 6, 3, 2), n(3, 2, 1, 1), .009, (u, v, o) -> {
            double X = 1.50 + 1.10 * u, e = CarShape.smooth(0, .10, u) * CarShape.smooth(1, .92, u);
            o[0] = .700 + (.045 + .048 * e) * v;
            o[1] = .112 + .010 * u + .016 * v * v;
            o[2] = X;
        });
        for (double x : new double[] {1.62, 1.95, 2.28, 2.52}) m.plate(x, x + .075, 2, 1, null, X -> .118, X -> .070, (X, y) -> .735, .007, null);
        m.plate(2.63, 2.95, n(6, 4, 2, 2), 1, null, X -> .085 + .095 * Math.sin(PI * CarShape.smooth(2.60, 3.10, X)), X -> .060, (X, y) -> .752 - .035 * CarShape.smooth(2.72, 2.95, X), .008, null);
        m.plate(2.74, 2.95, n(4, 3, 2, 2), 1, null, X -> .080 + .060 * CarShape.smooth(2.74, 2.90, X), X -> .060, (X, y) -> .690 - .030 * CarShape.smooth(2.78, 2.95, X), .007, null);
        for (int i = 0; i < 3; i++) {
            final double w0 = .17 + .11 * i, x = .56 + .09 * i;
            m.plate(x, x + .42, n(6, 4, 2, 2), 1, null, X -> .075 + .055 * CarShape.smooth(x, x + .22, X), X -> .050, (X, y) -> w0 + .10 * CarShape.smooth(x, x + .42, X), .008, null);
        }
        m.mirror(b, i0);
        floor();
    }

    private void underbody() {
        CarMesh m = floor();
        int b = m.count(), i0 = m.indices();
        // 底板：薄板，邊緣微翹（斷面從中線下方 → 邊緣 → 上方）
        double[][] sec = {{0, 0}, {.72, 0}, {.90, .002}, {.968, .010}, {.994, .024}, {1, .036}, {.992, .044}, {.970, .040}, {.93, .028}, {.86, .020}, {.55, .018}, {0, .018}};
        double[] xs = d == 1 ? new double[] {.445, .46, .50, .57, .70, .85, 1.0, 1.15, 1.30, 2.0, 2.70, 2.90, 2.97, 3.01, 3.04, 3.10} : d == 0 ? new double[] {.445, .455, .47, .51, .55, .62, .70, .80, .90, 1.0, 1.10, 1.20, 1.30, 1.60, 2.0, 2.4, 2.70, 2.86, 2.93, 2.97, 3.0, 3.02, 3.038, 3.05, 3.10}
                : d == 2 ? new double[] {.445, .47, .55, .72, 1.0, 1.30, 2.70, 2.97, 3.04, 3.10} : new double[] {.445, .55, .90, 1.30, 2.70, 2.97, 3.05, 3.10};
        double[] vs = d == 0 ? null : d == 1 ? new double[] {0, 1 / 11.0, 3 / 11.0, 5 / 11.0, 7 / 11.0, 9 / 11.0, 1} : new double[] {0, 3 / 11.0, 5 / 11.0, 6 / 11.0, 8 / 11.0, 1};
        m.grid(0, 11, xs, vs, false, 1, (u, v, o) -> {
            double[] p = sec[(int) Math.round(v * 11)];
            double hw = CarShape.lerp(CarShape.FLOOR_TABLE, u), lift = 1 + 1.3 * CarShape.smooth(2.2, 3.0, u) * (u < 3.03 ? 1 : 0), e = CarShape.smooth(.45, .75, u);
            o[0] = p[0] * hw;
            o[1] = CarShape.under(Math.min(u, 2.86)) + p[1] * (p[0] > .8 ? lift * (.45 + .55 * e) : 1);
            o[2] = u;
            o[3] = u * CarMesh.WEAVE;
            o[4] = o[0] * CarMesh.WEAVE;
            o[5] = v > .6 ? 1 : .6;
        });
        m.mirror(b, i0);
        // 擴散器：底板後段往上翹的頂面與兩側直板、直立隔板
        b = m.count();
        i0 = m.indices();
        int nx = n(10, 6, 3, 2);
        m.grid(nx, 11, null, vs, false, 1, (u, v, o) -> {
            double X = 3.06 + .66 * u, hw = CarShape.lerp(CarShape.FLOOR_TABLE, X);
            double[] p = sec[(int) Math.round(v * 11)];
            double y = CarShape.under(X), side = CarShape.smooth(.80, 1, p[0]);
            o[0] = p[0] * hw;
            o[1] = y + .016 * (v > .5 ? 1 : 0) - .030 * side * u;
            o[2] = X;
            o[3] = X * CarMesh.WEAVE;
            o[4] = o[0] * CarMesh.WEAVE;
            o[5] = v > .55 ? 1 : .55;
        });
        m.plate(3.04, 3.735, n(7, 4, 2, 1), n(2, 1, 1, 1), null, X -> CarShape.under(X) + .012, X -> .050 + .035 * CarShape.smooth(3.2, 3.73, X), (X, y) -> CarShape.lerp(CarShape.FLOOR_TABLE, X) - .008, .010, null);
        if (d < 3) for (double q : d < 2 ? new double[] {.24, .48, .74} : new double[] {.52})
            m.plate(3.14, 3.72, n(5, 3, 1, 1), 1, null, CarShape::under, X -> .058 + .05 * CarShape.smooth(3.2, 3.72, X), (X, y) -> q * CarShape.lerp(CarShape.FLOOR_TABLE, X), .008, null);
        m.mirror(b, i0);
        // 後緣封口（從後面看得到的薄邊）
        double[][] tail = new double[24][];
        double[] o = new double[2];
        for (int k = 0; k < 12; k++) {
            double[] p = sec[k];
            double hw = CarShape.lerp(CarShape.FLOOR_TABLE, 3.72), side = CarShape.smooth(.80, 1, p[0]);
            o[0] = p[0] * hw;
            o[1] = CarShape.under(3.72) + .016 * (k > 5 ? 1 : 0) - .030 * side;
            tail[k] = new double[] {o[0], o[1], 3.72};
            tail[23 - k] = new double[] {-o[0], o[1], 3.72};
        }
        for (int k = 0; k < 11; k++) if (k < 5) for (int s = -1; s <= 1; s += 2) m.quad(new double[][] {{s * tail[k][0], tail[k][1], 3.72}, {s * tail[k + 1][0], tail[k + 1][1], 3.72}, {s * tail[10 - k][0], tail[10 - k][1], 3.72}, {s * tail[11 - k][0], tail[11 - k][1], 3.72}}, 0, 0, 1, null);
        if (d < 2) floorEdge();
        // 滑板
        if (d < 2) m.plain(WOOD, 0).box(0, .038, 1.75, .30, .014, 2.4, 0);
        // 單體殼下方往前伸的龍骨（從底板前緣斜上去）
        carbon().grid(n(6, 4, 2, 2), n(12, 8, 6, 4), true, (u, v, q) -> {
            double X = .30 + .95 * u, bot = .045 + .275 * CarShape.smooth(.52, .33, X), w = .13 + .14 * CarShape.smooth(.3, .9, X), a = v * 2 * PI, cs = Math.cos(a), sn = Math.sin(a);
            q[0] = Math.signum(cs) * Math.pow(Math.abs(cs), .55) * w;
            q[1] = (bot + .345) / 2 + Math.signum(sn) * Math.pow(Math.abs(sn), .55) * (.345 - bot) / 2;
            q[2] = X;
            q[3] = v * 4;
            q[4] = X * CarMesh.WEAVE;
            q[5] = .75;
        });
        // 前輪後方的直立導流板：近、中距離是前後錯開的三片（每一片的前緣在前一片的內側），加上往內的橫向百葉
        if (d < 2) {
            double[][] fin = {{.655, .945}, {.850, 1.190}, {1.090, 1.500}};
            for (double[] f : fin) {
                int pb = paint.count(), pi = paint.indices();
                CarMesh.Side side = (X, y) -> boardSide(X, y) - .060 * (1 - CarShape.smooth(f[0], f[1], X)) + .012;
                CarMesh.Fn top = X -> boardTop(X) - .055 * (1 - Math.sqrt(1 - Math.pow(1 - Math.min(1, (X - f[0]) / .07), 2)));
                b = parts.count();
                i0 = parts.indices();
                carbon().plate(f[0], f[1], n(8, 5, 3, 2), n(3, 2, 1, 1), null, top, X -> .062, side, .011, null);
                parts.mirror(b, i0);
                sw(paint, 1, 1); // 上緣的車隊色
                paint.plate(f[0] + .02, f[1], n(8, 5, 3, 2), 1, null, X -> top.at(X) + .003, X -> top.at(X) - .015, side, .017, null);
                paint.mirror(pb, pi);
            }
            b = m.count();
            i0 = m.indices();
            for (int k = 0; k < 3; k++) {
                final double y0 = .125 + .062 * k, w = .150 - .020 * k;
                sheet(carbon(), n(6, 4, 2, 2), n(2, 1, 1, 1), .008, (u, v, q) -> {
                    double X = .690 + .33 * u;
                    q[0] = boardSide(X, y0) - .030 - w * v * (1 - .35 * u);
                    q[1] = y0 + .022 * u - .010 * v;
                    q[2] = X;
                });
            }
            sheet(floor(), n(7, 4, 3, 2), n(2, 1, 1, 1), .012, (u, v, q) -> { // 下緣往內的踏板
                double X = .665 + .70 * u, e = boardSide(X, .07);
                q[0] = e + .025 - (.045 + .16 * (1 - .5 * u)) * v;
                q[1] = .072 - .010 * v;
                q[2] = X;
            });
            for (double X : new double[] {.86, 1.10}) carbon().strut(boardSide(X, .2) - .02, .20, X, .20, .205, X + .10, .045, .010, n(8, 6, 4, 4));
        } else {
            b = m.count();
            i0 = m.indices();
            carbon().plate(.655, 1.485, n(12, 7, 4, 2), 1, null, CarBuild::boardTop, X -> .066 + .012 * CarShape.smooth(.9, .66, X), CarBuild::boardSide, .012, null);
        }
        m.mirror(b, i0);
    }

    static double boardTop(double X) {
        double s = (X - .655) / .83;
        return .347 - .160 * CarShape.smooth(-.05, 1.02, s) + .012 * Math.sin(s * PI);
    }

    static double boardSide(double X, double y) {
        double s = (X - .655) / .83;
        return .882 - .175 * CarShape.smooth(-.1, 1.0, s) + .018 * (y - .2) / .15 * (1 - s);
    }

    // ================= 車尾 =================
    private void rear() {
        // 變速箱與撞擊結構
        carbon().grid(n(9, 6, 3, 2), n(16, 10, 6, 4), true, (u, v, q) -> {
            double X = 3.02 + 1.085 * u, w = .145 - .030 * CarShape.smooth(3.05, 3.4, X) - .040 * CarShape.smooth(3.4, 4.0, X), top = .455 - .045 * CarShape.smooth(3.2, 3.9, X), bot = .20 + .075 * CarShape.smooth(3.1, 3.8, X), a = v * 2 * PI, cs = Math.cos(a), sn = Math.sin(a);
            double k = u > .985 ? .86 : 1;
            q[0] = Math.signum(cs) * Math.pow(Math.abs(cs), .7) * w * k;
            q[1] = (top + bot) / 2 + Math.signum(sn) * Math.pow(Math.abs(sn), .7) * (top - bot) / 2 * k;
            q[2] = X;
            q[3] = v * 4;
            q[4] = X * CarMesh.WEAVE;
        });
        double[][] e = new double[12][];
        for (int k = 0; k < 12; k++) {
            double a = k / 12.0 * 2 * PI, cs = Math.cos(a), sn = Math.sin(a);
            e[k] = new double[] {Math.signum(cs) * Math.pow(Math.abs(cs), .7) * .075 * .86, .3425 + Math.signum(sn) * Math.pow(Math.abs(sn), .7) * .0675 * .86, 4.105};
        }
        parts.plain(0x101214, .2).cap(e, 0, 0, 1);
        // 單一排氣管（尾翼主支架中間，往後上方）
        int ne = n(18, 12, 8, 5);
        parts.plain(0x6d665e, 1.55).grid(3, ne, true, (u, v, q) -> {
            double X = 3.22 + .40 * u, r = .056 + .003 * u;
            q[0] = Math.cos(v * 2 * PI) * r;
            q[1] = .520 + .045 * u + Math.sin(v * 2 * PI) * r;
            q[2] = X + Math.sin(v * 2 * PI) * .012 * u;
        });
        parts.plain(0x141210, .1).grid(1, ne, null, null, true, -1, (u, v, q) -> {
            double r = .050;
            q[0] = Math.cos(v * 2 * PI) * r;
            q[1] = .565 - .02 * (1 - u) + Math.sin(v * 2 * PI) * r;
            q[2] = 3.44 + .178 * u + Math.sin(v * 2 * PI) * .012;
        });
        ring(parts.plain(0x8a8378, 1.6), .050, .059, 3.62, .565, ne);
        double[][] hole = new double[12][];
        for (int k = 0; k < 12; k++) hole[k] = new double[] {Math.cos(k / 6.0 * PI) * .052, .546 + Math.sin(k / 6.0 * PI) * .052, 3.45};
        parts.plain(DARK, 0).cap(hole, 0, 0, 1);
        // 尾翼的兩片鵝頸支架（從撞擊結構往上繞過排氣管，接到主翼前緣上方）
        int b = parts.count(), i0 = parts.indices();
        carbon().tube(new double[][] {{.076, .38, 3.50, .009, .058}, {.087, .50, 3.478, .009, .058}, {.089, .62, 3.478, .009, .056}, {.082, .73, 3.505, .009, .052}, {.074, .805, 3.565, .009, .040}, {.070, .826, 3.640, .008, .026}, {.070, .806, 3.700, .007, .016}}, n(12, 8, 5, 3), n(10, 6, 4, 4), false);
        parts.mirror(b, i0);
    }

    /** 朝後的圓環（排氣管口）。 */
    private static void ring(CarMesh m, double r0, double r1, double X, double cy, int n) {
        for (int k = 0; k < n; k++) {
            double a = k * 2 * PI / n, b = (k + 1) * 2 * PI / n;
            m.quad(new double[][] {{Math.cos(a) * r0, cy + Math.sin(a) * r0, X + Math.sin(a) * .012}, {Math.cos(a) * r1, cy + Math.sin(a) * r1, X + Math.sin(a) * .012}, {Math.cos(b) * r1, cy + Math.sin(b) * r1, X + Math.sin(b) * .012}, {Math.cos(b) * r0, cy + Math.sin(b) * r0, X + Math.sin(b) * .012}}, 0, 0, 1, null);
        }
    }

    /** 三個後方警示燈：撞擊結構尾端一個、後翼端板後緣各一條。 */
    private void lights(CarMesh m) {
        m.color(0xffffff, 0);
        m.box(0, .342, 4.108, .086, .070, .010, 0);
        // 端板的燈條貼著後緣：分段的高度跟端板的網格相同，才不會跟端板錯開
        double[] ys = new double[rows + 3];
        int k = 0;
        ys[k++] = .44;
        for (int i = 1; i < rows; i++) {
            double y = rowLo + (rowHi - rowLo) * i / rows;
            if (y > .445 && y < .675) ys[k++] = y;
        }
        ys[k++] = .68;
        for (int s = -1; s <= 1; s += 2)
            for (int i = 0; i + 1 < k; i++) {
                double y0 = ys[i], y1 = ys[i + 1], w0 = s * edge(y0), w1 = s * edge(y1);
                m.quad(new double[][] {{w0 - .011, y0, 4.1125}, {w0 + .011, y0, 4.1125}, {w1 + .011, y1, 4.1125}, {w1 - .011, y1, 4.1125}}, 0, 0, 1, null);
            }
    }

    /** 後照鏡外側的琥珀色側燈（2026 規則：車子停住或開得很慢時閃爍，提醒後車）。 */
    private void amber(CarMesh m) {
        m.color(0xffffff, 0);
        for (int s = -1; s <= 1; s += 2) m.box(s * .698, .737, 1.040, .022, .044, .074, 0);
    }

    /** 後翼端板網格的分段（燈條要用同樣的高度）。 */
    private int rows;
    private double rowLo, rowHi;

    /** 端板後緣在高度 y 的左右位置（照網格的折線，不是原本的曲線）。 */
    private double edge(double y) {
        double b = rwepBot(4.108) + .007, t = rwepTop(4.108) - .007, a0 = b, a1 = t;
        for (int i = 0; i <= rows; i++) {
            double h = i == 0 ? b : i == rows ? t : Math.max(b, Math.min(t, rowLo + (rowHi - rowLo) * i / rows));
            if (h <= y) a0 = h;
            if (h > y) {
                a1 = h;
                break;
            }
        }
        double f = a1 - a0 < 1e-6 ? 0 : (y - a0) / (a1 - a0);
        return rwepSide(4.108, a0) + (rwepSide(4.108, a1) - rwepSide(4.108, a0)) * f;
    }

    // ================= 懸吊 =================
    private void suspension() {
        int k = n(8, 6, 4, 4);
        int b = parts.count(), i0 = parts.indices();
        carbon();
        // 前：上、下 V 形臂（外端伸進輪圈的輪轂，輪子轉向時仍插在裡面）、轉向橫桿、推桿
        double[][] arms = {
                {.160, .560, -.13, .735, .490, -.015, .070, .015}, {.190, .560, .36, .735, .490, .015, .070, .015},
                {.160, .340, -.10, .735, .235, -.015, .075, .015}, {.185, .350, .42, .735, .235, .015, .075, .015},
                {.165, .450, -.24, .700, .400, -.105, .050, .014}, {.190, .530, .12, .700, .270, .015, .040, .016},
                // 後：上、下 V 形臂、束角桿、拉桿、驅動軸
                {.110, .470, 3.00, .700, .500, 3.385, .070, .015}, {.095, .430, 3.62, .700, .500, 3.415, .070, .015},
                {.120, .250, 2.98, .700, .225, 3.385, .075, .015}, {.090, .290, 3.62, .700, .225, 3.415, .075, .015},
                {.110, .330, 3.72, .680, .330, 3.50, .045, .013}, {.120, .440, 3.24, .680, .280, 3.37, .040, .016}};
        for (int i = 0; i < arms.length; i++) {
            if (d == 3 && (i == 4 || i == 5 || i >= 10)) continue;
            double[] a = arms[i];
            parts.strut(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], k);
        }
        parts.plain(STEEL, 1.3).strut(.08, .355, 3.40, .70, .360, 3.40, .042, .042, n(10, 8, 5, 4));
        parts.mirror(b, i0);
    }

    // ================= 駕駛艙 =================
    private void cockpit() {
        if (d == 3) return;
        CarMesh m = parts;
        double[] c = new double[2];
        Loft A = CarShape.TUB;
        int no = n(16, 11, 6, 4);
        double[] xs = new double[no + 1];
        for (int i = 0; i <= no; i++) xs[i] = CarShape.OPEN0 + (CarShape.OPEN1 - CarShape.OPEN0) * (1 - Math.cos(PI * i / no)) / 2;
        // 開口邊緣的軟墊往內折，接著是內壁與底
        int b = m.count(), i0 = m.indices();
        double[][] r = {{0, 0}, {.004, .010}, {.014, .014}, {.024, .006}, {.028, -.02}, {.030, -.12}, {.045, -.30}, {.20, -.33}};
        m.plain(PAD, .25).grid(0, r.length - 1, xs, null, false, -1, (u, v, o) -> {
            double w = CarShape.open(u);
            A.at(u, w > 0 ? A.tAtW(u, w, .45) : 0, c);
            int i = (int) Math.round(v * (r.length - 1));
            o[0] = Math.max(0, i == r.length - 1 ? 0 : w - r[i][0]);
            o[1] = c[1] + r[i][1];
            double e = Math.min(1, w / .05);
            o[2] = u + (u < 1.4 ? 1 : -1) * r[i][0] * (1 - CarShape.smooth(0, .2, w) * .9) * .9;
            o[5] = i < 4 ? 1 : i == 4 ? .6 : i == 5 ? .28 : .12;
            if (e < 0) o[5] = 1;
        });
        m.mirror(b, i0);
        // 儀表板的遮罩
        // 頭枕：U 形軟墊，靠在開口後段
        m.plain(0x23262b, .12).tube(new double[][] {{-.165, .690, 1.36, .026, .022}, {-.176, .722, 1.50, .030, .032}, {-.150, .742, 1.63, .034, .040}, {-.075, .750, 1.70, .036, .046}, {0, .752, 1.715, .036, .048}, {.075, .750, 1.70, .036, .046}, {.150, .742, 1.63, .034, .040}, {.176, .722, 1.50, .030, .032}, {.165, .690, 1.36, .026, .022}}, n(18, 12, 8, 6), n(8, 6, 4, 4), true);
    }

    private void column(CarMesh m) {
        m.plain(0x15171a, .3).strut(0, .635, 1.10, 0, .56, .92, .05, .05, n(8, 6, 5, 4));
    }

    /** 防護環：正面一根細中柱往上分成左右，頂部接近水平，往後慢慢降低接到車身。cp = 駕駛艙視角用的位置（抬高，不擋視線）。 */
    private void halo(CarMesh m, boolean cp) {
        int seg = n(36, 24, 16, 8), nr = n(10, 8, 5, 3);
        if (!cp) {
            sw(m, 2, 1);
            double[][] half = {{0, .871, .975, .027, .022}, {.080, .873, .985, .027, .022}, {.155, .876, 1.015, .027, .022}, {.214, .875, 1.070, .027, .023}, {.252, .864, 1.150, .027, .025}, {.268, .845, 1.260, .027, .028},
                    {.272, .818, 1.380, .028, .032}, {.266, .784, 1.500, .030, .037}, {.254, .742, 1.620, .032, .042}, {.238, .694, 1.725, .032, .044}, {.222, .640, 1.830, .030, .040}};
            m.tube(both(half), seg, nr, false);
            // 中柱：往後斜的細柱，前後長、左右窄
            m.tube(new double[][] {{0, .650, .680, .019, .042}, {0, .704, .762, .0165, .034}, {0, .774, .848, .0155, .029}, {0, .835, .922, .0165, .026}, {0, .871, .982, .019, .020}}, n(9, 6, 4, 2), n(10, 7, 5, 3), false);
            return;
        }
        sw(m, 3, .7);
        double[][] h = {{0, 1.000, .87, .026, .024}, {.10, .998, .905, .026, .024}, {.20, .990, 1.02, .026, .025}, {.275, .965, 1.19, .026, .026}, {.315, .930, 1.36, .026, .026}, {.325, .890, 1.50, .026, .026}, {.300, .800, 1.70, .026, .026}};
        m.tube(both(h), seg, nr, false);
        m.tube(new double[][] {{0, .66, .70, .016, .030}, {0, .80, .765, .016, .026}, {0, .92, .82, .017, .022}, {0, 1.0, .872, .020, .020}}, n(9, 6, 4, 2), n(10, 7, 5, 3), false);
    }

    /** 左右對稱的路徑：從右側尾端繞過中間到左側尾端。 */
    private static double[][] both(double[][] h) {
        int k = h.length;
        double[][] p = new double[2 * k - 1][];
        for (int i = 0; i < k; i++) {
            p[k - 1 + i] = h[i];
            double[] q = h[i].clone();
            q[0] = -q[0];
            p[k - 1 - i] = q;
        }
        return p;
    }

    /** 頭盔、面罩、上半身與手臂（一起藏起來）。 */
    private void helmet(CarMesh m, double a, double z) {
        double hx = 1.435, hy = .752;
        double[] tx = CarPaint.rect(CarPaint.HELM);
        // 殼：兩側略平、下巴往前、後下方收進去、頂部後緣一道小擾流
        m.color(0xffffff, 1).grid(n(16, 12, 7, 4), n(24, 16, 10, 7), true, (u, v, o) -> {
            double A = u * PI, B = v * 2 * PI, s = Math.sin(A), y = Math.cos(A), f = Math.cos(B), low = CarShape.smooth(.05, -.75, y);
            double k = f > 0 ? 1 + .17 * low * f : 1 - .10 * low * -f + .05 * Math.exp(-Math.pow((y - .55) / .13, 2)) * f * f;
            o[0] = .116 * Math.pow(s, low > 0 ? 1 - .35 * low : 1) * Math.sin(B);
            o[1] = hy + (y > 0 ? .127 : .131) * y;
            o[2] = hx - .134 * Math.pow(s, low > 0 ? 1 - .35 * low : 1) * f * k;
            o[3] = tx[0] + (tx[2] - tx[0]) * v;
            o[4] = tx[1] + (tx[3] - tx[1]) * u;
        });
        if (d == 3) return;
        // 面罩：前面的一塊，比頭盔大 2 mm
        sw(m, 6, 1);
        m.grid(n(5, 3, 2, 2), n(12, 8, 4, 4), false, (u, v, o) -> {
            double A = PI * (.385 + .19 * u), B = (v - .5) * 2.15, s = Math.sin(A);
            o[0] = .1205 * s * Math.sin(B);
            o[1] = hy + .1275 * Math.cos(A);
            o[2] = hx - .1365 * s * Math.cos(B);
        });
        sw(m, 5, .12);
        m.ball(0, .565, 1.52, .185, .125, .13, n(14, 10, 6, 6), n(8, 5, 4, 4), null);
        int b = m.count(), i0 = m.indices();
        if (d < 3) m.tube(new double[][] {{.155, .600, 1.50, .050, .050}, {.168, .575, 1.36, .044, .044}, {.160, .600, 1.23, .036, .036}, {.132, .665, 1.165, .030, .030}}, n(9, 5, 3, 3), n(8, 6, 4, 4), false);
        m.mirror(b, i0);
    }

    /** 方向盤（自己的座標：x 往左、y 往上、朝駕駛是 −z）；螢幕另外貼。 */
    private void wheelSw(CarMesh m) {
        double F = CarMesh.FRONT;
        int k = n(9, 6, 5, 5);
        m.color(CARBON, .5);
        // 盤面：扁的圓角方塊
        m.grid(n(6, 4, 3, 3), n(16, 12, 8, 8), true, (u, v, o) -> {
            double A = u * PI, s = Math.pow(Math.sin(A), .35), B = v * 2 * PI, cs = Math.cos(B), sn = Math.sin(B);
            o[0] = Math.signum(cs) * Math.pow(Math.abs(cs), .5) * .102 * s;
            o[1] = Math.signum(sn) * Math.pow(Math.abs(sn), .6) * .058 * s;
            o[2] = F + Math.cos(A) * .015;
        });
        int b = m.count(), i0 = m.indices();
        m.plain(0x15171a, .15).tube(new double[][] {{.088, .058, F, .013, .015}, {.118, .060, F, .015, .017}, {.140, .030, F, .016, .018}, {.143, -.015, F, .016, .018}, {.128, -.056, F, .015, .016}, {.096, -.060, F, .012, .014}}, n(10, 7, 4, 4), k, true);
        m.plain(0x2b2f35, .1).ball(.140, .0, F + .022, .030, .046, .032, n(10, 7, 5, 5), n(7, 5, 4, 4), null); // 手套
        m.mirror(b, i0);
        int[] bc = {0xe23b3b, 0x2fb865, 0xe5b52c, 0x3f8fe0};
        double[][] bq = {{-.074, .038}, {.074, .038}, {-.074, -.030}, {.074, -.030}};
        for (int i = 0; i < 4; i++) m.plain(bc[i], .3).box(bq[i][0], bq[i][1], F + .0165, .015, .015, .006, 0);
    }

    // ================= 後照鏡與小零件 =================
    private static void rounded(CarMesh m, double cx, double cy, double cX, double rx, double ry, double rX, double e, int nu, int nv) {
        int b = m.count();
        m.grid(nv, nu, true, (u, v, o) -> {
            double A = u * PI, B = v * 2 * PI, s = Math.pow(Math.sin(A), e), cs = Math.cos(B), sn = Math.sin(B);
            o[0] = cx + rx * Math.signum(cs) * Math.pow(Math.abs(cs), e) * s;
            double c = Math.cos(A);
            o[1] = cy + ry * Math.signum(sn) * Math.pow(Math.abs(sn), e) * s;
            o[2] = cX - rX * Math.signum(c) * Math.pow(Math.abs(c), e);
        });
        m.roundedNormals(b, cx, cy, cX, rx, ry, rX, e);
    }

    /** 後照鏡：細支架往外伸，殼在前輪內側上方。 */
    private void mirrors(CarMesh m, CarMesh k) {
        int b = m.count(), i0 = m.indices();
        sw(m, 1, 1);
        rounded(m, .600, .737, 1.010, .096, .042, .062, .5, n(16, 11, 7, 5), n(9, 6, 4, 3));
        sw(m, 3, .8);
        m.strut(.275, .640, .985, .530, .718, 1.000, .050, .012, n(8, 6, 4, 4));
        if (d < 3) m.strut(.585, .705, 1.010, .505, .520, 1.185, .030, .010, n(8, 6, 4, 4));
        m.mirror(b, i0);
        b = k.count();
        i0 = k.indices();
        k.plain(0x6f7f8c, 1.9).quad(new double[][] {{.534, .713, 1.0730}, {.666, .713, 1.0730}, {.666, .761, 1.0730}, {.534, .761, 1.0730}}, 0, 0, 1, null);
        k.mirror(b, i0);
    }

    /** 車頂攝影機、鼻錐攝影機、天線。 */
    private void details() {
        CarMesh m = parts;
        if (d < 3) {
            carbon().tube(new double[][] {{0, .985, 1.858, .022, .072}, {0, 1.020, 1.895, .018, .062}, {0, 1.060, 1.950, .016, .054}, {0, 1.080, 1.980, .014, .032}}, n(5, 3, 2, 1), n(10, 7, 5, 4), false);
        }
        m.plain(0x202328, .8);
        rounded(m, 0, 1.098, 2.000, .140, .026, .082, .66, n(16, 11, 7, 5), n(8, 5, 4, 3));
        extras();
    }

    /** 駕駛艙視角：後照鏡放在兩側看得到的位置（3.3 起的位置，鏡面貼即時畫面，見 {@link Mirror}），車頂攝影機不畫。 */
    private void detailsCp() {
        int b = paint.count(), i0 = paint.indices();
        sw(paint, 1, 1);
        rounded(paint, .478, .79, .944, .094, .042, .034, .3, n(18, 12, 8, 6), n(10, 7, 5, 4));
        sw(paint, 3, .8);
        paint.strut(.275, .640, .950, .415, .765, .950, .040, .010, n(8, 6, 4, 4));
        paint.mirror(b, i0);
        extras();
    }

    private void extras() {
        CarMesh m = parts;
        if (d > 1) return;
        int b = m.count(), i0 = m.indices();
        carbon();
        rounded(m, .192, .492, -.400, .026, .018, .070, .8, 10, 8); // 鼻錐兩側的攝影機
        m.mirror(b, i0);
        m.plain(0x2c3036, .3);
        m.strut(0, .640, .205, 0, .765, .215, .012, .006, 6); // 風速管
        m.box(0, .768, .200, .036, .005, .060, 0);
        m.strut(.03, .660, .385, .03, .740, .385, .006, .006, 5);
        m.strut(-.03, .660, .455, -.03, .725, .455, .006, .006, 5);
    }

    // ================= 輪子 =================
    /** 一個輪子（外側朝 +x）：輪胎、輪圈、輪蓋、輪轂與內側的煞車罩，中心在原點。 */
    private void wheel(CarMesh m, boolean front, int comp) {
        double F = CarMesh.FRONT, h = front ? .15 : .19, R = .36;
        int seg = n(44, 28, 17, 10);
        // 胎面寬 280／375 mm（規則），胎壁中段略鼓到 300／380 mm；胎肩圓弧
        double tr = front ? .140 : .1875, sh = .030, bulge = h;
        List<double[]> p = new ArrayList<>();
        int na = n(4, 2, 2, 1);
        double[][] side = {{.232, tr - .012}, {.250, tr + .004}, {.285, bulge}, {.320, bulge - .0025}};
        if (d == 2) side = new double[][] {{.232, tr - .008}, {.285, bulge}};
        if (d == 3) side = new double[][] {{.232, tr - .006}, {.300, bulge}};
        for (double[] s : side) p.add(new double[] {s[0], -s[1]});
        double cy = R - sh, cx = tr - sh + (front ? .004 : .001);
        for (int i = 0; i <= na; i++) {
            double a = PI / 2 * i / na;
            p.add(new double[] {cy + Math.sin(a) * sh, -(cx + Math.cos(a) * (bulge - .006 - cx))});
        }
        for (int i = p.size() - 1; i >= 0; i--) p.add(new double[] {p.get(i)[0], -p.get(i)[1]});
        m.plain(0x131416, .05).lathe(p.toArray(new double[0][]), seg, 0, 0, F, 1);
        // 4.0.0-alpha.8：2026 年規則拿掉了輪蓋：近、中距離是開放式輪圈（看得到輪輻後面的煞車碟），低細節與遠處仍用一片深色圓盤
        double o = tr - .012;
        int rs = n(36, 24, 14, 9);
        double[][] cover = {{.2335, o + .001}, {.2300, o + .008}, {.2240, o + .008}, {.2190, o - .003}, {.2060, o - .013}, {.1820, o - .011}, {.1500, o - .003}, {.1180, o - .006}, {.0880, o - .025}, {.0560, o - .042}};
        if (d == 1) cover = new double[][] {{.2335, o + .001}, {.2260, o + .009}, {.2190, o - .003}, {.2060, o - .013}, {.1820, o - .011}, {.1500, o - .003}, {.1050, o - .012}, {.0560, o - .042}};
        if (d == 2) cover = new double[][] {{.2335, o + .001}, {.2260, o + .009}, {.2060, o - .013}, {.1500, o - .003}, {.0560, o - .042}};
        if (d == 3) cover = new double[][] {{.2335, o + .003}, {.1500, o - .004}, {.05, o - .03}};
        if (d < 2) openRim(m, o, rs);
        else m.color(0x1d2024, .7).lathe(cover, rs, 0, 0, F, 1);
        if (d < 3) {
            m.plain(0xb9bfc5, 1.7).lathe(new double[][] {{.0560, o - .042}, {.0560, o - .028}, {.0560, o - .028}, {.0480, o - .024}, {.0400, o - .026}, {.0400, o - .026}, {.0340, o - .036}}, n(18, 12, 7, 8), 0, 0, F, 1);
            m.plain(0x3c4248, 1.5).lathe(new double[][] {{.0340, o - .036}, {.0280, o - .018}, {.0280, o - .018}, {.0180, o - .014}, {.0001, o - .014}}, n(12, 8, 5, 6), 0, 0, F, 1);
        } else m.plain(0x9aa1a8, 1.4).lathe(new double[][] {{.05, o - .03}, {.0001, o - .02}}, 8, 0, 0, F, 1);
        // 內側：輪圈唇與煞車罩（懸吊臂從這裡插進輪轂）
        m.color(0x1a1c20, .5).lathe(d < 2 ? new double[][] {{.150, -(o - .035)}, {.200, -(o - .028)}, {.218, -(o - .004)}, {.2280, -(o + .008)}, {.2335, -(o + .001)}} : new double[][] {{.10, -(o - .035)}, {.2335, -(o + .001)}}, rs, 0, 0, F, 1);
        m.plain(0x0b0c0e, .1).lathe(new double[][] {{.0001, -(o - .040)}, {.150, -(o - .035)}}, n(16, 12, 8, 6), 0, 0, F, 1);
        // 中距離：色環併進輪胎（跟近處的貼圖一樣是前後兩段弧線）
        if (d == 2) {
            m.plain(Integer.parseInt(com.grid2026.tyre.Tyres.COL[comp].substring(1), 16), .05);
            for (int i = 0; i < 2; i++) {
                final double a0 = i * PI - .62;
                m.disc(5, 1, 1, (u, v, q) -> {
                    double a = a0 + 1.24 * u, r = .298 + .016 * v;
                    q[0] = bulge + .0014;
                    q[1] = Math.sin(a) * r;
                    q[2] = F + Math.cos(a) * r;
                });
            }
        }
    }

    /** 煞車碟的內外半徑，與它離輪圈外緣的深度（發熱的光圈也用，見 {@link CarModel}）。 */
    static final double DISC_IN = .098, DISC_OUT = .168, DISC_X = .050;

    /** 輪圈外緣的左右位置（輪子中心起算）。 */
    static double rimX(boolean front) {
        return (front ? .140 : .1875) - .012;
    }

    /** 開放式輪圈：外圈圓唇與深的內壁、十組 Y 形輪輻，後面是碳纖維煞車碟與煞車罩。o = 輪圈外緣的左右位置。 */
    private void openRim(CarMesh m, double o, int rs) {
        double F = CarMesh.FRONT;
        m.color(0x23272c, .8).lathe(new double[][] {{.2335, o + .001}, {.2300, o + .008}, {.2240, o + .008}, {.2170, o - .004}, {.2120, o - .030}, {.2090, o - .075}}, rs, 0, 0, F, 1);
        m.plain(0x0c0d0f, .1).lathe(new double[][] {{.2090, o - .075}, {DISC_OUT, o - .070}}, rs, 0, 0, F, 1);
        m.plain(0x34373b, .45).lathe(new double[][] {{DISC_OUT, o - .070}, {DISC_OUT, o - DISC_X}, {DISC_OUT, o - DISC_X}, {DISC_IN, o - DISC_X}, {DISC_IN, o - DISC_X}, {DISC_IN, o - .066}}, rs, 0, 0, F, 1);
        m.plain(0x121316, .2).lathe(new double[][] {{DISC_IN, o - .066}, {.050, o - .056}}, rs, 0, 0, F, 1);
        int ns = 10;
        m.plain(0x767d85, 1.45);
        for (int i = 0; i < ns; i++) {
            double a = i * 2 * PI / ns, w = PI / ns * .52;
            spoke(m, .050, a, .0085, o - .034, .138, a, .0070, o - .016);
            spoke(m, .134, a, .0062, o - .016, .2175, a - w, .0050, o - .005);
            spoke(m, .134, a, .0062, o - .016, .2175, a + w, .0050, o - .005);
        }
    }

    /** 一段輪輻：半徑 r、角度 a、半寬 w、左右位置 x；畫正面與兩個側面。 */
    private static void spoke(CarMesh m, double r0, double a0, double w0, double x0, double r1, double a1, double w1, double x1) {
        double F = CarMesh.FRONT, y0 = Math.sin(a0) * r0, z0 = Math.cos(a0) * r0, y1 = Math.sin(a1) * r1, z1 = Math.cos(a1) * r1;
        double L = Math.hypot(y1 - y0, z1 - z0), ty = -(z1 - z0) / L, tz = (y1 - y0) / L, dep = .012;
        m.quad(new double[][] {{x0, y0 - ty * w0, F + z0 - tz * w0}, {x0, y0 + ty * w0, F + z0 + tz * w0}, {x1, y1 + ty * w1, F + z1 + tz * w1}, {x1, y1 - ty * w1, F + z1 - tz * w1}}, 1, 0, 0, null);
        for (int s = -1; s <= 1; s += 2)
            m.quad(new double[][] {{x0 - dep, y0 + s * ty * w0, F + z0 + s * tz * w0}, {x0, y0 + s * ty * w0, F + z0 + s * tz * w0}, {x1, y1 + s * ty * w1, F + z1 + s * tz * w1}, {x1 - dep, y1 + s * ty * w1, F + z1 + s * tz * w1}}, 0, s * ty, s * tz, null);
    }

    /** 胎壁上的配方色環與字樣（貼片，離胎壁 1.5 mm）。 */
    private void band(CarMesh m, boolean front) {
        double h = front ? .15 : .19, F = CarMesh.FRONT;
        double[] rr = {.274, .300, .327};
        double tr = front ? .140 : .1875;
        double[] xx = {h - .0012, h, h - .0036};
        m.color(0xffffff, 0);
        for (int s = -1; s <= 1; s += 2) {
            final int sd = s;
            m.disc(n(44, 28, 17, 10), rr.length - 1, sd, (u, v, o) -> {
                int i = (int) Math.round(v * (rr.length - 1));
                double a = u * 2 * PI, r = rr[i];
                o[0] = sd * (xx[i] + .0016);
                o[1] = Math.sin(a) * r;
                o[2] = F + Math.cos(a) * r;
                o[3] = .5 + sd * Math.cos(a) * r / .72;
                o[4] = .5 + Math.sin(a) * r / .72;
            });
        }
    }

    // ================= 車號與隊名貼片 =================
    private void numbers(CarMesh m) {
        m.color(0xffffff, .5);
        double[] c = new double[2];
        double e = .0028, ec = d == 2 ? .013 : e; // 粗的車身是大塊平面，貼片要離遠一點才不會陷進去
        // 鼻錐上方：從車前方看是正的
        double[] q = CarPaint.decal(CarPaint.D_NUM);
        int k = n(7, 5, 3, 3);
        m.grid(k, k, (u, v, o) -> {
            double X = -.52 + .27 * u, w = -.088 + .176 * v;
            CarShape.TUB.at(X, CarShape.TUB.tAtW(X, Math.abs(w), .5), c);
            o[0] = w;
            o[1] = c[1] + e;
            o[2] = X;
            o[3] = q[0] + (q[2] - q[0]) * v;
            o[4] = q[3] + (q[1] - q[3]) * u;
        }, 0, 1, 0);
        // 引擎蓋兩側的大車號；側箱的隊名；後翼端板的代號
        double[] nm = CarPaint.decal(CarPaint.D_NAME), cd = CarPaint.decal(CarPaint.D_CODE);
        for (int s = -1; s <= 1; s += 2) {
            final int sd = s;
            m.grid(k + 2, k + 2, (u, v, o) -> {
                double X = 2.02 + .34 * u;
                hAt(CarShape.COVER, X, .915 - .27 * v - .10 * u * .5, 1 / 8.0, 4 / 8.0, c);
                o[0] = sd * (c[0] + ec);
                o[1] = c[1] + ec * .4;
                o[2] = X;
                o[3] = sd > 0 ? q[0] + (q[2] - q[0]) * u : q[2] + (q[0] - q[2]) * u;
                o[4] = q[1] + (q[3] - q[1]) * v;
            }, sd, 0, 0);
            m.grid(k + 6, 4, (u, v, o) -> {
                double X = 1.42 + .74 * u;
                hAt(CarShape.POD, X, .418 - .105 * v - .055 * u, 2 / 6.0, 4.2 / 6, c);
                o[0] = sd * (c[0] + (d == 2 ? .006 : e));
                o[1] = c[1];
                o[2] = X;
                o[3] = sd > 0 ? nm[0] + (nm[2] - nm[0]) * u : nm[2] + (nm[0] - nm[2]) * u;
                o[4] = nm[1] + (nm[3] - nm[1]) * v;
            }, sd, 0, 0);
            for (int a = 0; a < 2; a++) { // 4.0.0-alpha.10：虛構贊助商：前翼端板外側、駕駛艙前方兩側
                double[] br = CarPaint.decal(a == 0 ? CarPaint.D_AD1 : CarPaint.D_AD2);
                final boolean ep = a == 0;
                m.grid(k + 2, 3, (u, v, o) -> {
                    double X = ep ? -.88 + .34 * u : .43 + .40 * u;
                    if (ep) {
                        c[1] = .272 - .078 * v;
                        c[0] = fwepSide(X, c[1]) + .009;
                    } else hAt(CarShape.TUB, X, .618 - .078 * v, 1 / 6.0, 3.5 / 6, c);
                    o[0] = sd * (c[0] + (d == 2 ? .010 : e));
                    o[1] = c[1];
                    o[2] = X;
                    o[3] = sd > 0 ? br[0] + (br[2] - br[0]) * u : br[2] + (br[0] - br[2]) * u;
                    o[4] = br[1] + (br[3] - br[1]) * v;
                }, sd, 0, 0);
            }
            m.grid(2, 5, (u, v, o) -> {
                double X = 3.725 + .29 * u, y = .790 - .145 * v;
                o[0] = sd * (rwepSide(X, y) + .0125);
                o[1] = y;
                o[2] = X;
                o[3] = sd > 0 ? cd[0] + (cd[2] - cd[0]) * u : cd[2] + (cd[0] - cd[2]) * u;
                o[4] = cd[1] + (cd[3] - cd[1]) * v;
            }, sd, 0, 0);
        }
    }

    /** 斷面在 t0–t1 之間高度等於 y 的點。 */
    static double hAt(Loft L, double X, double y, double t0, double t1, double[] c) {
        double a = t0, b = t1;
        for (int i = 0; i < 24; i++) {
            double m = (a + b) / 2;
            L.at(X, m, c);
            if (c[1] > y) a = m;
            else b = m;
        }
        return (a + b) / 2;
    }
}
