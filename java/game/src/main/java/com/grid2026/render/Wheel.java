package com.grid2026.render;

import com.grid2026.bridge.Three;

/**
 * 駕駛艙視角的方向盤與雙手（4.0，全部用程式做）：碳纖維盤面、兩側橡膠握把、螢幕外框、按鍵、三個旋鈕、後面的換檔與離合器撥片，
 * 加上握著握把的五指手套和前臂。只有玩家自己的車在駕駛艙視角時用；其他視角用 {@link CarBuild} 裡簡單的那一個。
 *
 * <p>座標同方向盤：x 往左、y 往上、t 朝駕駛（{@link CarMesh} 的 X = FRONT + t）；單位公尺。
 */
final class Wheel {
    private static final double F = CarMesh.FRONT;
    /** 螢幕：寬、高、中心高度、離盤面多遠。 */
    static final double SCR_W = 0.108, SCR_H = 0.0633, SCR_Y = 0.016, SCR_T = 0.0195;
    /** 左手腕（右手左右相反）在方向盤座標的位置（z = −t）。 */
    static final double[] WRIST = {0.170, -0.058, -0.066};
    /** 左手肘在方向盤架（不轉動、已經後仰）座標的位置。 */
    static final double[] ELBOW = {0.205, -0.150, -0.300};

    private static final Three.Geometry[] GEO = new Three.Geometry[3];

    private final int q;

    private Wheel(int q) {
        this.q = q;
    }

    private int n(int a) {
        return q > 0 ? a : Math.max(5, a * 6 / 10);
    }

    /** 0 = 方向盤（碳纖維材質）、1 = 手套（塗裝材質）、2 = 前臂（塗裝材質，手腕在原點、往 −z 伸向手肘）。第一次用到時才做。 */
    static Three.Geometry get(int k) {
        if (GEO[k] != null) return GEO[k];
        CarMesh m = new CarMesh();
        Wheel w = new Wheel(Gfx.lv);
        if (k == 0) w.rim(m);
        else if (k == 1) w.hands(m);
        else w.arm(m);
        return GEO[k] = m.build();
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
        m.plain(0x08090a, .5).ball(x, y, F + t, r * 1.42, r * 1.42, .0032, n(14), n(5), null);
        m.plain(hex, .55).ball(x, y, F + t + .0024, r, r, .0052, n(12), n(6), null);
    }

    /** 旋鈕：滾花的短圓柱（正面朝駕駛），加一條指示線。 */
    private void dial(CarMesh m, double x, double y, double t, double r, int hex, double ang) {
        m.plain(0x2b2f35, .7).ball(x, y, F + t, r * 1.35, r * 1.35, .0034, n(20), n(5), null);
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
        m.plain(0x1c1e21, .10).tube(new double[][] {{.094, .058, F + .001, .010, .012}, {.119, .064, F + .001, .014, .015}, {.138, .046, F, .0155, .017}, {.144, .012, F, .0145, .017}, {.144, -.022, F, .0150, .0175}, {.137, -.056, F, .0165, .018},
                {.117, -.076, F + .001, .015, .015}, {.090, -.070, F + .001, .011, .012}}, n(26), n(12), false);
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

    /** 手套的底色：白（各隊相同，和黑色的方向盤分得開）。 */
    private static CarMesh glove(CarMesh m) {
        return sw(m, 4, .06);
    }

    private static CarMesh sw(CarMesh m, int k, double gloss) {
        double[] u = CarPaint.swatch(k);
        return m.swatch(u[0], u[1], gloss);
    }

    /** 手套：手掌包在握把外側，四指繞到前面，拇指搭在盤面上；手背與拇指各一圈主色。 */
    private void hands(CarMesh m) {
        int b = m.count(), i0 = m.indices(), k = n(12);
        // 手掌到手腕（到指節為止，手指從這裡分開）
        glove(m).tube(new double[][] {{.1705, -.060, F + .070, .0245, .0225}, {.1690, -.046, F + .056, .0235, .0215}, {.1660, -.026, F + .042, .0240, .0280}, {.1645, -.004, F + .030, .0195, .0350}, {.1650, .008, F + .019, .0135, .0365},
                {.1660, .012, F + .012, .0100, .0340}}, n(14), n(20), true);
        // 四指：從手背的指節彎過握把外側，繞到前方；指節最粗
        for (int i = 0; i < 4; i++) {
            double y = .042 - i * .0212, r = i == 3 ? .0088 : i == 0 ? .0098 : .0102, dy = .003 - i * .0012, x = i == 3 ? -.003 : 0;
            glove(m).tube(new double[][] {{.1640 + x, y - .004, F + .030, r * .82, r * .86}, {.1755 + x, y - .001, F + .0195, r * 1.08, r * 1.02}, {.1800 + x, y, F + .004, r * .92, r * .92}, {.1765 + x, y + dy, F - .012, r * 1.02, r},
                    {.1625, y + dy, F - .0255, r * .90, r * .90}, {.1420, y + dy, F - .0260, r * .80, r * .80}}, n(16), k, true);
        }
        // 拇指：從手掌根部往上，搭在按鍵旁邊
        glove(m).tube(new double[][] {{.1640, -.034, F + .046, .0150, .0140}, {.1530, -.014, F + .045, .0140, .0135}, {.1410, .006, F + .036, .0112, .0112}, {.1295, .021, F + .0290, .0118, .0112}, {.1225, .031, F + .0260, .0104, .0100}, {.1188, .0365, F + .0245, .0078, .0076}, {.1170, .0392, F + .0238, .0034, .0034}}, n(14), k, true);
        // 手背的主色條、指節的防護片、拇指的主色環、手腕的束帶
        sw(m, 0, .25).tube(new double[][] {{.1661, -.0290, F + .0438, .0250, .0288}, {.1656, -.0190, F + .0382, .0240, .0316}}, 2, n(20), false);
        for (int i = 0; i < 4; i++) sw(m, 0, .25).ball((i == 3 ? .1795 : .1825), .0415 - i * .0212, F + .0215, .0060, .0066, .0070, n(9), n(6), null);
        sw(m, 0, .25).tube(new double[][] {{.1372, .0110, F + .0337, .0126, .0126}, {.1318, .0180, F + .0304, .0129, .0125}}, 2, k, false);
        sw(m, 1, .25).tube(new double[][] {{.1702, -.0560, F + .0665, .0262, .0242}, {.1693, -.0480, F + .0585, .0256, .0236}}, 2, n(18), false);
        m.mirror(b, i0);
    }

    /** 前臂（賽車服的袖子）：沿 −z 伸出去 1 單位，用的地方依手腕到手肘的距離放大。 */
    private void arm(CarMesh m) {
        int nu = n(20);
        sw(m, 0, .08).grid(nu, n(20), true, (u, v, o) -> {
            double b = v * 2 * Math.PI, fold = 1 + .035 * Math.sin(u * 46 + 1.6 * Math.sin(b)) * (1 - u), r = (.0290 + .0230 * CarShape.smooth(.05, .75, u)) * fold * (u < .02 ? .90 : 1);
            o[0] = Math.cos(b) * r;
            o[1] = Math.sin(b) * r;
            o[2] = F + u - .02;
            o[5] = .82 + .18 * Math.sin(u * 46 + 1.6 * Math.sin(b) + .9);
        });
        sw(m, 1, .2).tube(new double[][] {{0, 0, F - .015, .0312, .0312}, {0, 0, F + .035, .0318, .0318}}, 2, n(20), false);
    }
}
