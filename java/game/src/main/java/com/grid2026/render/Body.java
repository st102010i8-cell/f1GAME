package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.util.FloatList;

/**
 * 人物的零件網格（4.0，全部用程式做）：軀幹、上臂、前臂、大腿、小腿、手（五指）、鞋、頭、頭髮、頭盔、帽子。每種一份，
 * 用 InstancedMesh 重複畫（{@link Crew}、{@link PodiumPeople}），顏色是每個實例自己的，乘上網格的頂點明暗（衣服皺褶、
 * 鞋底、面罩、指縫），所以一個零件一次繪製就有細節。
 *
 * <p>軀幹與四肢在 ±0.5 的單位方塊裡（由 {@link Human.Part} 的縮放決定大小）；手、頭、頭盔、帽子直接用公尺，原點在骨頭上。
 */
final class Body {
    /** 網格上的一點：u 沿著長度、v 繞一圈（0–1）；o = {x, y, z, 明暗}。 */
    private interface Surf {
        void at(double u, double v, double[] o);
    }

    private final FloatList pos = new FloatList(), nor = new FloatList(), col = new FloatList();
    private int[] idx = new int[3000];
    private int ni;
    /** 面數的倍率（低畫質少一點）。 */
    private final double k;

    private Body(double k) {
        this.k = k;
    }

    private int seg(int n) {
        return Math.max(4, (int) Math.round(n * k));
    }

    private void index(int a) {
        if (ni == idx.length) {
            int[] b = new int[ni * 2];
            System.arraycopy(idx, 0, b, 0, ni);
            idx = b;
        }
        idx[ni++] = a;
    }

    // ================= 網格 =================
    /** 繞一圈的曲面（v 接起來）；面朝外：u 往上、v 逆時針（由上往下看）。out = −1 時反過來。 */
    private void wrap(int nu, int nv, int out, Surf f) {
        int b = pos.size() / 3;
        double[] o = new double[4];
        for (int i = 0; i <= nu; i++)
            for (int j = 0; j < nv; j++) {
                o[3] = 1;
                f.at((double) i / nu, (double) j / nv, o);
                for (int a = 0; a < 3; a++) {
                    pos.add(o[a]);
                    nor.add(0);
                    col.add(o[3]);
                }
            }
        for (int i = 0; i < nu; i++)
            for (int j = 0; j < nv; j++) {
                int p = b + i * nv + j, q = b + i * nv + (j + 1) % nv, r = p + nv, s = q + nv;
                tri(p, out > 0 ? r : q, out > 0 ? q : r);
                tri(q, out > 0 ? r : s, out > 0 ? s : r);
            }
    }

    private void tri(int a, int b, int c) {
        index(a);
        index(b);
        index(c);
        double ax = pos.get(a * 3), ay = pos.get(a * 3 + 1), az = pos.get(a * 3 + 2);
        double ux = pos.get(b * 3) - ax, uy = pos.get(b * 3 + 1) - ay, uz = pos.get(b * 3 + 2) - az;
        double vx = pos.get(c * 3) - ax, vy = pos.get(c * 3 + 1) - ay, vz = pos.get(c * 3 + 2) - az;
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        for (int i : new int[] {a, b, c}) {
            nor.set(i * 3, nor.get(i * 3) + nx);
            nor.set(i * 3 + 1, nor.get(i * 3 + 1) + ny);
            nor.set(i * 3 + 2, nor.get(i * 3 + 2) + nz);
        }
    }

    private Three.Geometry build() {
        int n = pos.size() / 3;
        for (int i = 0; i < n; i++) {
            double x = nor.get(i * 3), y = nor.get(i * 3 + 1), z = nor.get(i * 3 + 2), l = Math.sqrt(x * x + y * y + z * z);
            if (l < 1e-14) {
                y = l = 1;
            }
            nor.set(i * 3, x / l);
            nor.set(i * 3 + 1, y / l);
            nor.set(i * 3 + 2, z / l);
        }
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(pos.raw(), n * 3, 3));
        g.setAttribute("normal", Three.attrCopy(nor.raw(), n * 3, 3));
        g.setAttribute("color", Three.attrCopy(col.raw(), n * 3, 3));
        Three.index(g, idx, ni);
        return g;
    }

    // ================= 斷面沿 y 疊起來的形狀 =================
    private static double pw(double v, double e) {
        return v == 0 ? 0 : Math.signum(v) * Math.pow(Math.abs(v), e);
    }

    /** 第 t（0–1）處的斷面：每一欄用 Catmull–Rom 內插。 */
    private static void ring(double[][] r, double t, double[] q) {
        int n = r.length - 1;
        double x = Math.min(Math.max(t, 0), 1) * n;
        int i = Math.min((int) x, n - 1);
        double f = x - i;
        double[] a = r[Math.max(0, i - 1)], b = r[i], c = r[i + 1], d = r[Math.min(n, i + 2)];
        for (int j = 0; j < b.length; j++)
            q[j] = b[j] + 0.5 * f * (c[j] - a[j] + f * (2 * a[j] - 5 * b[j] + 4 * c[j] - d[j] + f * (3 * (b[j] - c[j]) + d[j] - a[j])));
        q[1] = Math.max(0, q[1]);
        q[2] = Math.max(0, q[2]);
        q[3] = Math.max(0, q[3]);
    }

    /** 明暗：高度 y、角度 b（0 = 他的左邊、π/2 = 正面）。 */
    private interface Shade {
        double at(double y, double b);
    }

    /** r = {高度, 左右半徑, 前半徑, 後半徑, 斷面的指數（1 = 橢圓、越小越方）}，由下往上；頭尾自動收起來。 */
    private void loft(double[][] r, int nu, int nv, double lo, double hi, double fat, Shade sh) {
        double[] q = new double[5];
        boolean capLo = lo <= 0, capHi = hi >= 1;
        int n = nu + (capLo ? 1 : 0) + (capHi ? 1 : 0);
        wrap(n, nv, 1, (u, v, o) -> {
            int i = (int) Math.round(u * n);
            boolean c = capLo && i == 0 || capHi && i == n;
            double t = lo + (hi - lo) * Math.min(1, Math.max(0, (double) (i - (capLo ? 1 : 0)) / nu)), b = v * 2 * Math.PI, cs = Math.cos(b), sn = Math.sin(b);
            ring(r, t, q);
            double m = c ? 0 : fat;
            o[0] = q[1] * m * pw(cs, q[4]);
            o[1] = q[0];
            o[2] = (sn > 0 ? q[2] : q[3]) * m * pw(sn, q[4]);
            o[3] = sh == null ? 1 : sh.at(q[0], b);
        });
    }

    /** 兩點之間的圓頭管子（手指）：半徑 r0 到 r1。 */
    private void finger(double[][] p, double r0, double r1, int nu, int nv, double shade) {
        double[] q = new double[5], w = new double[5];
        int n = nu + 2;
        double[][] pad = new double[p.length][];
        for (int i = 0; i < p.length; i++) pad[i] = new double[] {p[i][0], p[i][1] + 5, p[i][2] + 5, 0, 0}; // +5：ring 會把半徑的欄位夾到 0 以上
        for (double[] a : pad) a[0] += 5;
        wrap(n, nv, 1, (u, v, o) -> {
            int i = (int) Math.round(u * n);
            double t = Math.min(1, Math.max(0, (double) (i - 1) / nu)), b = v * 2 * Math.PI;
            ring(pad, t - 0.01, q);
            ring(pad, t + 0.01, w);
            double tx = w[0] - q[0], ty = w[1] - q[1], tz = w[2] - q[2], l = Math.sqrt(tx * tx + ty * ty + tz * tz);
            tx /= l;
            ty /= l;
            tz /= l;
            // 斷面的兩個軸：和切線垂直（手指大致往下，拿 z 軸當參考；拇指往前時改用 x 軸）
            double hx = Math.abs(tz) > 0.8 ? 1 : 0, hz = 1 - hx, d = hx * tx + hz * tz;
            hx -= d * tx;
            double hy = -d * ty;
            hz -= d * tz;
            l = Math.sqrt(hx * hx + hy * hy + hz * hz);
            hx /= l;
            hy /= l;
            hz /= l;
            double sx = hy * tz - hz * ty, sy = hz * tx - hx * tz, sz = hx * ty - hy * tx;
            double r = i == 0 || i == n ? 0 : (r0 + (r1 - r0) * t) * (t >= 1 ? 0.62 : 1), end = i == n ? r1 * 0.55 : 0, cs = Math.cos(b) * r, sn = Math.sin(b) * r;
            ring(pad, t, q);
            o[0] = q[0] - 5 + hx * cs + sx * sn + tx * end;
            o[1] = q[1] - 5 + hy * cs + sy * sn + ty * end;
            o[2] = q[2] - 5 + hz * cs + sz * sn + tz * end;
            o[3] = shade * (t < 0.12 ? 0.72 : 1);
        });
    }

    private void ball(double x, double y, double z, double rx, double ry, double rz, int nu, int nv, double shade) {
        wrap(nu, nv, 1, (u, v, o) -> {
            double a = (u - 0.5) * Math.PI, b = v * 2 * Math.PI, c = Math.cos(a);
            o[0] = x + rx * c * Math.cos(b);
            o[1] = y + ry * Math.sin(a);
            o[2] = z + rz * c * Math.sin(b);
            o[3] = shade;
        });
    }

    // ================= 每個零件的輪廓 =================
    private static final double[][] TORSO = {{-.5, .40, .40, .38, .80}, {-.36, .405, .43, .37, .78}, {-.12, .435, .46, .42, .76}, {.10, .485, .50, .47, .74}, {.24, .50, .48, .49, .76}, {.34, .465, .40, .46, .80},
            {.42, .35, .30, .38, .88}, {.49, .20, .22, .28, 1}},
            UPPER = {{-.60, .20, .22, .22, 1}, {-.53, .39, .42, .42, .95}, {-.36, .43, .46, .45, .92}, {-.08, .47, .49, .49, .92}, {.18, .55, .52, .55, .92}, {.36, .58, .53, .56, .95}, {.50, .46, .43, .45, 1}, {.60, .22, .22, .22, 1}},
            FORE = {{-.52, .34, .34, .34, 1}, {-.46, .40, .41, .41, .95}, {-.36, .37, .38, .38, .95}, {-.05, .45, .47, .46, .95}, {.22, .51, .52, .50, .95}, {.42, .47, .49, .48, .95}, {.54, .32, .34, .34, 1}, {.60, .16, .16, .16, 1}},
            THIGH = {{-.56, .16, .18, .16, 1}, {-.50, .33, .37, .32, .95}, {-.40, .385, .42, .37, .92}, {-.12, .43, .45, .44, .92}, {.15, .485, .48, .50, .90}, {.36, .50, .47, .50, .90}, {.47, .42, .40, .43, .95}, {.52, .22, .22, .24, 1}},
            CALF = {{-.52, .36, .38, .38, .95}, {-.45, .42, .44, .46, .92}, {-.36, .39, .40, .43, .92}, {-.10, .43, .41, .52, .92}, {.16, .48, .44, .56, .92}, {.36, .47, .47, .48, .92}, {.47, .36, .39, .36, .95}, {.53, .16, .18, .16, 1}},
            HIPS = {{-.55, .22, .24, .26, 1}, {-.44, .42, .38, .44, .85}, {-.18, .50, .47, .52, .78}, {.14, .50, .48, .50, .78}, {.40, .475, .46, .44, .80}, {.54, .44, .43, .40, .84}},
            HEAD = {{.004, .016, .066, .006, 1}, {.010, .036, .085, .030, 1}, {.026, .052, .0965, .056, .96}, {.048, .066, .0990, .072, .94}, {.074, .076, .0985, .084, .92}, {.102, .083, .0975, .094, .92}, {.126, .087, .0955, .101, .92},
                    {.146, .089, .0965, .105, .92}, {.168, .0895, .1010, .106, .92}, {.192, .086, .0980, .102, .94}, {.216, .073, .0830, .088, .97}, {.236, .050, .0570, .060, 1}, {.247, .022, .0250, .026, 1}},
            SHELL = {{-.034, .074, .096, .050, .92}, {-.022, .094, .128, .078, .88}, {.004, .112, .150, .102, .85}, {.042, .121, .158, .118, .84}, {.082, .126, .155, .130, .86}, {.122, .1285, .150, .138, .88}, {.162, .128, .145, .141, .90},
                    {.202, .119, .131, .133, .93}, {.238, .097, .104, .109, .97}, {.264, .061, .064, .068, 1}, {.277, .024, .025, .027, 1}};

    /** 衣服的皺褶：彎的地方（兩端）幾道淺淺的暗紋。 */
    private static double fold(double y, double b, double lo, double hi) {
        double e = Math.max(0, 1 - Math.min(Math.abs(y - lo), Math.abs(y - hi)) / .20);
        return 1 - .13 * e * (.5 + .5 * Math.sin(y * 70 + 2.2 * Math.sin(b)));
    }

    /** 做一種零件（{@link Human.Part#shape}）。lv：畫質。 */
    static Three.Geometry make(String s, int lv) {
        return make(s, lv < 1 ? .6 : lv < 2 ? .85 : 1);
    }

    /** k = 面數的倍率（遠處的觀眾用很小的值）。 */
    static Three.Geometry make(String s, double k) {
        Body m = new Body(k);
        int n = m.seg(20);
        switch (s) {
            case "torso": // 拉鍊、腋下與腰的陰影
                m.loft(TORSO, m.seg(18), m.seg(28), 0, 1, 1, (y, b) -> (Math.abs(b - Math.PI / 2) < .06 && y < .40 ? .62 : 1) * (1 - .16 * Math.max(0, 1 - Math.abs(y + .42) / .14)) * (1 - .10 * (.5 + .5 * Math.sin(y * 34 + 3 * Math.cos(b))) * Math.max(0, -y * 1.6)));
                break;
            case "chest":
                m.loft(TORSO, m.seg(5), m.seg(28), .47, .60, 1.018, null);
                break;
            case "yoke": // 肩膀到領口
                m.loft(TORSO, m.seg(6), m.seg(28), .66, .93, 1.018, null);
                break;
            case "belt":
                m.loft(TORSO, 3, m.seg(28), .03, .13, 1.03, (y, b) -> Math.abs(b - Math.PI / 2) < .24 ? 2.2 : 1);
                break;
            case "hips":
                m.loft(HIPS, m.seg(9), m.seg(24), 0, 1, 1, null);
                break;
            case "upper":
                m.loft(UPPER, m.seg(13), n, 0, 1, 1, (y, b) -> fold(y, b, -.5, .3));
                break;
            case "fore":
                m.loft(FORE, m.seg(12), n, 0, 1, 1, (y, b) -> y < -.42 ? .78 : fold(y, b, .5, .5));
                break;
            case "cuff":
                m.loft(FORE, 3, n, .02, .16, 1.05, null);
                break;
            case "thigh":
                m.loft(THIGH, m.seg(13), n, 0, 1, 1, (y, b) -> fold(y, b, -.45, .42));
                break;
            case "calf":
                m.loft(CALF, m.seg(13), n, 0, 1, 1, (y, b) -> y < -.44 ? .74 : fold(y, b, -.34, .46));
                break;
            case "shoe":
                m.shoe();
                break;
            case "handL":
                m.hand(1);
                break;
            case "handR":
                m.hand(-1);
                break;
            case "head":
                m.head();
                break;
            case "hair":
                m.hair();
                break;
            case "helmet":
                m.helmet();
                break;
            case "crest": // 頭盔中間的色帶，貼著殼從面罩上緣繞到後面
                m.crest();
                break;
            case "cap":
                m.cap();
                break;
            case "brim":
                m.brim();
                break;
            default:
                m.ball(0, 0, 0, 1, 1, 1, m.seg(12), m.seg(16), 1);
        }
        return m.build();
    }

    /** 防火鞋（±0.5）：鞋面往前收低、鞋口、淺色的鞋底。 */
    private void shoe() {
        double[][] r = {{-.50, .20, .20, .16}, {-.46, .34, .42, .40}, {-.30, .40, .50, .46}, {-.08, .40, .46, .46}, {.10, .43, .22, .46}, {.28, .47, .02, .46}, {.42, .40, -.10, .46}, {.49, .20, -.24, .42}};
        double[] q = new double[4];
        int nu = seg(14), nv = seg(20), n = nu + 2;
        wrap(n, nv, -1, (u, v, o) -> {
            int i = (int) Math.round(u * n);
            double t = Math.min(1, Math.max(0, (double) (i - 1) / nu)) * (r.length - 1), b = v * 2 * Math.PI, m = i == 0 || i == n ? 0 : 1;
            int a = Math.min((int) t, r.length - 2);
            for (int j = 0; j < 4; j++) q[j] = r[a][j] + (r[a + 1][j] - r[a][j]) * (t - a);
            double top = q[2], bot = -q[3], mid = (top + bot) / 2, h = (top - bot) / 2, y = mid + h * pw(Math.sin(b), .75) * m;
            o[0] = q[1] * pw(Math.cos(b), .7) * m;
            o[1] = y;
            o[2] = q[0];
            o[3] = y < -.32 ? 3.4 : 1;
        });
    }

    /** 左手（s = 1）或右手：掌心朝身體、拇指朝前，手指微彎；原點在手腕、往 −y 伸出去。 */
    private void hand(int s) {
        int nv = seg(12), f = seg(6), fv = seg(8);
        double[][] palm = {{-.092, .012, .036, .036, .8}, {-.080, .015, .042, .040, .7}, {-.050, .0165, .041, .039, .7}, {-.022, .017, .031, .032, .8}, {.004, .0195, .025, .026, .95}, {.022, .018, .024, .024, 1}};
        loft(palm, seg(8), nv, 0, 1, 1, (y, b) -> y > -.006 ? .8 : 1);
        double[] z = {.030, .0105, -.0095, -.028}, l = {.92, 1, .95, .76};
        for (int i = 0; i < 4; i++) {
            double L = l[i];
            finger(new double[][] {{0, -.080, z[i]}, {-s * .003, -.080 - .032 * L, z[i] * 1.04}, {-s * .013, -.080 - .058 * L, z[i] * 1.02}, {-s * .029, -.080 - .073 * L, z[i] * .98}}, .0102 - .0006 * i, .0082 - .0006 * i, f, fv, 1);
        }
        finger(new double[][] {{-s * .004, -.018, .022}, {-s * .010, -.042, .046}, {-s * .017, -.066, .056}, {-s * .022, -.088, .055}}, .0128, .0092, f, fv, 1);
    }

    private void head() {
        // 眼窩、臉頰下方與下巴底下暗一點
        loft(HEAD, seg(22), seg(28), 0, 1, 1, (y, b) -> {
            double f = b - Math.PI / 2, e = Math.exp(-Math.pow((Math.abs(f) - .40) / .20, 2) - Math.pow((y - .143) / .012, 2));
            return (1 - .22 * e) * (y < .016 ? .8 : 1);
        });
        // 鼻子：鼻樑到鼻尖
        double[][] nose = {{.0905, .0125, .013, .02, 1}, {.0965, .0165, .0225, .02, .95}, {.104, .0145, .0265, .02, .95}, {.120, .0095, .0190, .02, 1}, {.140, .0075, .0110, .02, 1}, {.156, .0065, .0040, .02, 1}};
        int b = pos.size() / 3;
        loft(nose, seg(8), seg(10), 0, 1, 1, (y, a) -> y < .094 ? .72 : 1);
        for (int i = b; i < pos.size() / 3; i++) pos.set(i * 3 + 2, pos.get(i * 3 + 2) + .0955);
        for (int s = -1; s <= 1; s += 2) {
            ball(s * .0885, .126, -.006, .008, .027, .0165, seg(7), seg(10), 1);
            ball(s * .0945, .127, -.003, .004, .017, .009, seg(5), seg(8), .72);
        }
    }

    /** 短髮：髮際線前面高、鬢角低、後面到脖子。 */
    private void hair() {
        double[] q = new double[5];
        int nu = seg(12), nv = seg(28);
        wrap(nu, nv, 1, (u, v, o) -> {
            double b = v * 2 * Math.PI, cs = Math.cos(b), sn = Math.sin(b);
            double lo = sn > 0 ? .118 + .078 * CarShape.smooth(.12, .62, sn) : .118 - .070 * CarShape.smooth(.05, .8, -sn);
            double y = lo + (.247 - lo) * Math.sin(u * Math.PI / 2);
            int i = 0;
            while (i < HEAD.length - 2 && HEAD[i + 1][0] < y) i++;
            double t = Math.min(1, (y - HEAD[i][0]) / (HEAD[i + 1][0] - HEAD[i][0])), g = u == 0 ? 0 : .0075;
            for (int j = 0; j < 5; j++) q[j] = HEAD[i][j] + (HEAD[i + 1][j] - HEAD[i][j]) * t;
            double m = u >= 1 ? 0 : 1;
            o[0] = (q[1] + g) * m * pw(cs, q[4]);
            o[1] = y + (u == 0 ? 0 : .008 * u);
            o[2] = ((sn > 0 ? q[2] : q[3]) + g) * m * pw(sn, q[4]);
            o[3] = 1 - .22 * (.5 + .5 * Math.sin(b * 26 + 5 * u));
        });
    }

    /** 面罩的開口：高度 lo–hi、左右 ±half。 */
    private static final double V_LO = .076, V_HI = .162, V_HALF = 1.22;

    private void helmet() {
        loft(SHELL, Math.max(16, seg(34)), Math.max(24, seg(44)), 0, 1, 1, (y, b) -> {
            double f = Math.abs(b - Math.PI / 2);
            if (y < -.026) return .12; // 下緣的橡膠條
            if (f < .34 && y > .012 && y < .030) return .10; // 下巴的進氣孔
            return 1;
        });
        // 面罩：深色、比殼高 2 mm，兩側有轉軸
        double[] q = new double[5];
        int nu = seg(8), nv = Math.max(22, seg(26));
        wrap(nu, nv, 1, (u, v, o) -> {
                // 前半圈是外面，後半圈摺回殼裡，成為一片有厚度的弧
                double w = v < .5 ? v * 2 : 2 - v * 2, b = Math.PI / 2 + (2 * w - 1) * V_HALF, e = Math.abs(w - .5) * 2;
                double y0 = V_LO + .016 * e * e, y1 = V_HI - .010 * e * e, y = y0 + (y1 - y0) * u;
                shell(y, q);
                double g = v < .5 && u > 0 && u < 1 ? .0042 : -.004, cs = Math.cos(b), sn = Math.sin(b);
                o[0] = (q[1] + g) * pw(cs, q[4]);
                o[1] = y;
                o[2] = ((sn > 0 ? q[2] : q[3]) + g) * pw(sn, q[4]);
                o[3] = u > .8 ? .16 : .035;
        });
        for (int s = -1; s <= 1; s += 2) ball(s * .125, .112, .034, .009, .017, .017, seg(6), seg(10), .12);
    }

    private static void shell(double y, double[] q) {
        int i = 0;
        while (i < SHELL.length - 2 && SHELL[i + 1][0] < y) i++;
        double t = Math.min(1, Math.max(0, (y - SHELL[i][0]) / (SHELL[i + 1][0] - SHELL[i][0])));
        for (int j = 0; j < 5; j++) q[j] = SHELL[i][j] + (SHELL[i + 1][j] - SHELL[i][j]) * t;
    }

    private void crest() {
        // 沿著殼的正中線：從面罩上緣往上、過頂、到後面；斷面是扁的橢圓
        int nu = seg(20), nv = 6, K = SHELL.length;
        double[][] p = new double[nu + 1][];
        double[] q = new double[5];
        for (int i = 0; i <= nu; i++) {
            double t = (double) i / nu * 2 - 1, y = .283 - (t < 0 ? .115 : .235) * Math.pow(Math.abs(t), 2.4);
            shell(Math.min(y, SHELL[K - 1][0]), q);
            double z = t < 0 ? q[2] : -q[3];
            p[i] = new double[] {y, y > .277 ? z * Math.abs(t) * 3 : z};
        }
        wrap(nu, nv, 1, (u, v, o) -> {
            int i = (int) Math.round(u * nu);
            double b = v * 2 * Math.PI, dy = p[Math.min(nu, i + 1)][0] - p[Math.max(0, i - 1)][0], dz = p[Math.min(nu, i + 1)][1] - p[Math.max(0, i - 1)][1], l = Math.hypot(dy, dz);
            double h = Math.sin(b) * .0055;
            o[0] = Math.cos(b) * .019;
            o[1] = p[i][0] - dz / l * h;
            o[2] = p[i][1] + dy / l * h;
            o[3] = 1;
        });
    }

    /** 車隊帽：六片帽身、頂扣；帽簷另外畫（第二色）。 */
    private void cap() {
        double[][] r = {{.156, .0985, .1115, .1130, .92}, {.166, .1015, .1145, .1155, .92}, {.196, .1010, .1120, .1140, .94}, {.226, .0890, .0985, .1010, .96}, {.250, .0660, .0730, .0750, 1}, {.265, .0360, .0400, .0410, 1}, {.271, .0120, .0130, .0130, 1}};
        loft(r, seg(16), seg(36), 0, 1, 1, (y, b) -> (Math.abs(Math.sin(b * 3 + Math.PI / 2)) < .10 && y > .17 ? .74 : 1) * (y < .164 ? .7 : 1));
        ball(0, .271, 0, .0085, .005, .0085, seg(5), seg(8), .8);
    }

    private void brim() {
        int nu = seg(8), nv = seg(28);
        wrap(nu, nv, 1, (u, v, o) -> {
            // v 前半：上面（左到右），後半：下面（右到左）；u：帽身到前緣
            double w = v < .5 ? v * 2 : 2 - v * 2, a = (.5 - w) * 2.35, x = Math.sin(a), L = .070 * Math.sqrt(Math.max(0, 1 - Math.pow(Math.abs(w - .5) * 2, 3.2)));
            double t = 1 - u, bx = .0985 * x, bz = .1095 * Math.cos(a);
            o[0] = bx * (1 + .02 * t);
            o[2] = bz + L * t;
            o[1] = .171 - .20 * L * t - 2.3 * bx * bx * (.35 + .65 * t) + (v < .5 ? .0022 : -.0022) * (u > 0 && u < 1 ? 1 : .3);
            o[3] = v >= .5 ? .55 : t > .9 ? .85 : 1;
        });
    }
}
