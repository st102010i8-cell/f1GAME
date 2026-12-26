package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.util.FloatList;

/**
 * 人物戴的東西（全部用程式做）：頭盔與它的色帶、車隊帽與帽簷。每種一份，用 InstancedMesh 重複畫（{@link Crew}、{@link PodiumPeople}），
 * 顏色是每個實例自己的，乘上網格的頂點明暗（面罩、橡膠條、帽子的縫線）。單位公尺，原點在頭的中心下方、和頭的關節一樣高。
 * 身體與衣服是 {@link Figure}。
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
    private static final double[][] SHELL = {{-.034, .074, .096, .050, .92}, {-.022, .094, .128, .078, .88}, {.004, .112, .150, .102, .85}, {.042, .121, .158, .118, .84}, {.082, .126, .155, .130, .86}, {.122, .1285, .150, .138, .88}, {.162, .128, .145, .141, .90},
                    {.202, .119, .131, .133, .93}, {.238, .097, .104, .109, .97}, {.264, .061, .064, .068, 1}, {.277, .024, .025, .027, 1}};

    /** 做一種零件（{@link Human.Part#shape}）。lv：畫質。 */
    static Three.Geometry make(String s, int lv) {
Body m = new Body(lv < 1 ? .6 : lv < 2 ? .85 : 1);
        switch (s) {
            case "helmet":
                m.helmet();
                break;
            case "crest": // 頭盔中間的色帶，貼著殼從面罩上緣繞到後面
                m.crest();
                break;
            case "cap":
                m.cap();
                break;
            default:
                m.brim();
        }
        return m.build();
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
