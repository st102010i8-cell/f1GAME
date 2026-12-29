package com.grid2026.render;

import com.grid2026.bridge.Three;

/**
 * 駕駛艙視角的方向盤（4.0，全部用程式做）：碳纖維盤面、兩側橡膠握把、螢幕外框、按鍵、三個旋鈕、後面的換檔與離合器撥片。
 * 握著它的手是 {@link com.grid2026.bridge.People#hands}（握把的位置改了要跟著改 tools/people/grip.py 的 BAR 再重做）。只有玩家自己的車在駕駛艙視角時用；其他視角用 {@link CarBuild} 裡簡單的那一個。
 *
 * <p>座標同方向盤：x 往左、y 往上、t 朝駕駛（{@link CarMesh} 的 X = FRONT + t）；單位公尺。
 */
final class Wheel {
    private static final double F = CarMesh.FRONT;
    /** 螢幕：寬、高、中心高度、離盤面多遠。 */
    static final double SCR_W = 0.108, SCR_H = 0.0633, SCR_Y = 0.016, SCR_T = 0.0195;

    private static Three.Geometry geo;

    private final int q;

    private Wheel(int q) {
        this.q = q;
    }

    private int n(int a) {
        return q > 0 ? a : Math.max(5, a * 6 / 10);
    }

    /** 方向盤（碳纖維材質）。第一次用到時才做。 */
    static Three.Geometry get() {
        if (geo != null) return geo;
        CarMesh m = new CarMesh();
        new Wheel(Gfx.lv).rim(m);
        return geo = m.build();
    }

    private static double pw(double v, double e) {
        return Math.signum(v) * Math.pow(Math.abs(v), e);
    }

    /** 扁的圓角板：半寬 w、上下 y1／y0、厚 2h、中心 t。 */
    private void slab(CarMesh m, double w, double y0, double y1, double t, double h, double e, double waist) {
        m.grid(n(8), n(40), true, (u, v, o) -> {
            double a = u * Math.PI, s = Math.pow(Math.sin(a), .22), b = v * 2 * Math.PI, cs = Math.cos(b), sn = Math.sin(b), y = pw(sn, e);
            o[0] = pw(cs, e) * w * s * (1 - waist * (1 - y * y));
            o[1] = (y0 + y1) / 2 + y * (y1 - y0) / 2 * s;
            o[2] = F + t + Math.cos(a) * h;
            o[3] = o[0] * CarMesh.WEAVE;
            o[4] = o[1] * CarMesh.WEAVE;
        });
    }

    private void button(CarMesh m, double x, double y, double t, double r, int hex) {
        m.plain(0x08090a, .5).ball(x, y, F + t, r * 1.42, r * 1.42, .0032, n(26), n(7), null);
        m.plain(hex, .55).ball(x, y, F + t + .0024, r, r, .0052, n(24), n(9), null);
    }

    /** 旋鈕：滾花的短圓柱（正面朝駕駛），加一條指示線。 */
    private void dial(CarMesh m, double x, double y, double t, double r, int hex, double ang) {
        m.plain(0x2b2f35, .7).ball(x, y, F + t, r * 1.35, r * 1.35, .0034, n(30), n(6), null);
        double[][] p = {{0, 1}, {.0008, 1}, {.0105, .9}, {.0125, .74}, {.0125, 0}};
        int nv = n(24);
        m.plain(hex, .35).grid(p.length - 1, nv, true, (u, v, o) -> {
            int i = (int) Math.round(u * (p.length - 1)), k = (int) Math.round(v * nv);
            double b = v * 2 * Math.PI, R = r * p[i][1] * (i > 0 && i < 3 && k % 2 == 1 ? .90 : 1);
            o[0] = x + Math.cos(b) * R;
            o[1] = y + Math.sin(b) * R;
            o[2] = F + t + p[i][0];
        });
        double c = Math.cos(ang), s = Math.sin(ang);
        m.plain(0xf2f4f6, .2).quad(new double[][] {{x + c * r * .1 - s * .0011, y + s * r * .1 + c * .0011, F + t + .0129}, {x + c * r * .1 + s * .0011, y + s * r * .1 - c * .0011, F + t + .0129},
                {x + c * r * .72 + s * .0011, y + s * r * .72 - c * .0011, F + t + .0129}, {x + c * r * .72 - s * .0011, y + s * r * .72 + c * .0011, F + t + .0129}}, 0, 0, 1, null);
    }

    /** 握把的中心線（x、y）與半徑（左右、前後）：兩端收進盤面裡。中段要和 tools/people/grip.py 的 BAR 一致。 */
    private static final double[][] GRIP = {{.070, .050, .010, .0105}, {.094, .058, .0115, .0125}, {.119, .064, .0140, .015}, {.138, .046, .0155, .017}, {.144, .012, .0145, .017}, {.144, -.022, .0150, .0175}, {.137, -.056, .0160, .018},
            {.117, -.076, .0145, .015}, {.090, -.070, .0110, .012}, {.068, -.058, .010, .0105}};

    /** 沿著中心線（平滑曲線）的橡膠握把；截面固定在盤面的方向上，轉彎的地方不會扭。 */
    private void grip(CarMesh m) {
        double[] p = new double[4], d = new double[4];
        m.grid(n(44), n(18), true, (u, v, o) -> {
            double s = u * (GRIP.length - 1);
            int i = Math.min(GRIP.length - 2, (int) s);
            double f = s - i, b = v * 2 * Math.PI;
            for (int k = 0; k < 4; k++) {
                double q0 = GRIP[Math.max(0, i - 1)][k], q1 = GRIP[i][k], q2 = GRIP[i + 1][k], q3 = GRIP[Math.min(GRIP.length - 1, i + 2)][k];
                double c1 = (q2 - q0) / 2, c2 = q0 - 2.5 * q1 + 2 * q2 - q3 / 2, c3 = (q3 - q0) / 2 + 1.5 * (q1 - q2);
                p[k] = q1 + f * (c1 + f * (c2 + f * c3));
                d[k] = c1 + f * (2 * c2 + f * 3 * c3);
            }
            double l = Math.max(1e-6, Math.hypot(d[0], d[1])), c = Math.cos(b) * p[2] / l;
            o[0] = p[0] + d[1] * c;
            o[1] = p[1] - d[0] * c;
            o[2] = F + Math.sin(b) * p[3];
        });
    }

    private void rim(CarMesh m) {
        // 盤面：上緣平、兩側到握把、下緣略窄；中間一塊消光的面板
        m.color(0x2a2d32, .55);
        slab(m, .121, -.074, .064, 0, .0115, .42, .10);
        m.plain(0x14161a, .18);
        slab(m, .101, -.068, .058, .0095, .0045, .36, .05);
        // 轉軸與快拆
        m.plain(0x6d747c, 1.1).tube(new double[][] {{0, -.004, F - .004, .030, .030}, {0, -.004, F - .030, .030, .030}, {0, -.005, F - .044, .024, .024}, {0, -.008, F - .16, .021, .021}}, n(8), n(16), false);
        // 螢幕外框
        m.plain(0x050607, .8);
        slab(m, SCR_W / 2 + .006, SCR_Y - SCR_H / 2 - .005, SCR_Y + SCR_H / 2 + .006, .0145, .004, .22, 0);
        // 握把：前後都包著的橡膠，拇指的位置往內凹
        int b = m.count(), i0 = m.indices();
        m.plain(0x1c1e21, .10);
        grip(m);
        // 換檔撥片（上）與離合器撥片（下）：在盤面後方，從握把內側伸出來
        m.color(0x33373d, .9);
        m.plate(F - .031, F - .027, 1, n(6), null, X -> .050, X -> -.012, (X, y) -> .152 - 3.2 * (y - .02) * (y - .02), .0035, null);
        m.plain(0x8a9199, 1.0).box(.120, -.044, F - .030, .046, .020, .0035, 0);
        m.mirror(b, i0);
        // 按鍵：兩側各一直排，外側再一顆
        int[] l = {0x37b24d, 0xf2f4f6, 0x3f8fe0}, r = {0xe03131, 0xf2b33d, 0xb45cff};
        for (int i = 0; i < 3; i++) {
            double y = .044 - i * .0245, x = .0745 + (i == 1 ? .002 : 0);
            button(m, x, y, .0145, .0062, l[i]);
            button(m, -x, y, .0145, .0062, r[i]);
        }
        button(m, .098, .047, .012, .0052, 0xff7a1a);
        button(m, -.098, .047, .012, .0052, 0x20c0c8);
        // 旋鈕：下面三個
        dial(m, .046, -.045, .0135, .0128, 0xd9a72b, 2.2);
        dial(m, 0, -.047, .0135, .0142, 0x3a3f46, 1.57);
        dial(m, -.046, -.045, .0135, .0128, 0xc8323a, .9);
        for (int s = -1; s <= 1; s += 2) button(m, s * .078, -.050, .0145, .0050, 0x9aa1a8);
    }
}
