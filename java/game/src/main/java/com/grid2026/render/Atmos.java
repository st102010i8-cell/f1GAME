package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.race.Options;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;

/**
 * 時段（4.0.0-alpha.3）：清晨、白天、黃昏、夜間。每個時段是一組光線參數（太陽的高度與顏色、天空、霧、雲、曝光），
 * 由 {@link #apply} 寫進 {@link Look} 的共用參數與三盞燈，所以太陽、天空、霧與反射永遠一致。
 *
 * <p>時段的選擇是 {@link Options#tod}："auto"＝依賽道（{@link #preset}）、"dawn"、"day"、"dusk"、"night"。只影響畫面。
 */
public final class Atmos {
    private Atmos() {
    }

    public static final int DAWN = 0, DAY = 1, DUSK = 2, NIGHT = 3;
    static final String[] KEY = {"dawn", "day", "dusk", "night"};
    public static final String[] NAME = {"清晨", "白天", "黃昏", "夜間"};

    /** 一個時段的光線參數；顏色都是線性值（可以大於 1，由曝光與色調映射壓回來）。 */
    private static final class P {
        /** 太陽：高度角、方位（相對於主直道的行進方向，度）、顏色、強度。 */
        double el, az, sunI;
        double[] sun, zen, horA, horS, halo, up, down, ground;
        /** 天空漸層的速度、光暈銳利度、日輪亮度。 */
        double grad, haloP, disc;
        /** 霧：濃度（每公尺）、隨高度變薄（1/公尺）、上限；遠景剪影的霧。 */
        double fog, fogK, fogMax, ring;
        /** 曝光、飽和度、環境反射、亮燈的窗戶、夜間燈光的倒影、影子強度。 */
        double exp, sat, env, win, lamp, shade;
        double[] cloudL, cloudD;
        double cloud, cloudA;
    }

    private static double[] c(double r, double g, double b) {
        return new double[] {r, g, b};
    }

    private static P make(int k) {
        P p = new P();
        p.sat = 1.08;
        p.env = 1;
        p.shade = 1;
        switch (k) {
            case DAWN:
                p.el = 13;
                p.az = 42;
                p.sun = c(1, .72, .44);
                p.sunI = 3.3;
                p.up = c(.52, .60, .76);
                p.down = c(.26, .23, .20);
                p.zen = c(.16, .28, .50);
                p.horA = c(.46, .56, .74);
                p.horS = c(1.42, .87, .46);
                p.halo = c(1.25, .76, .38);
                p.ground = c(.16, .16, .16);
                p.grad = 3.4;
                p.haloP = 60;
                p.disc = 9;
                p.fog = .0013;
                p.fogK = 1 / 26.0;
                p.fogMax = .94;
                p.ring = .55;
                p.exp = .74;
                p.win = .10;
                p.cloudL = c(1.25, 1.02, .86);
                p.cloudD = c(.52, .55, .66);
                p.cloud = .46;
                p.cloudA = .75;
                break;
            case DUSK:
                p.el = 10.5;
                p.az = 30;
                p.sun = c(1, .54, .22);
                p.sunI = 4.6;
                p.up = c(.44, .46, .58);
                p.down = c(.27, .19, .14);
                p.zen = c(.055, .135, .34);
                p.horA = c(.44, .39, .47);
                p.horS = c(1.28, .53, .15);
                p.halo = c(1.45, .54, .13);
                p.ground = c(.13, .105, .09);
                p.grad = 4.2;
                p.haloP = 42;
                p.disc = 12;
                p.fog = .00075;
                p.fogK = 1 / 60.0;
                p.fogMax = .93;
                p.ring = .42;
                p.exp = .80;
                p.win = .24;
                p.sat = 1.10;
                p.cloudL = c(1.35, .60, .30);
                p.cloudD = c(.30, .25, .36);
                p.cloud = .56;
                p.cloudA = .85;
                break;
            case NIGHT: // 「太陽」是上方的照明燈
                p.el = 62;
                p.az = 70;
                p.sun = c(.93, .96, 1);
                p.sunI = .85;
                p.up = c(.20, .23, .32);
                p.down = c(.12, .12, .13);
                p.zen = c(.004, .007, .020);
                p.horA = c(.030, .034, .052);
                p.horS = c(.034, .036, .052);
                p.halo = c(0, 0, 0);
                p.ground = c(.045, .045, .05);
                p.grad = 5;
                p.haloP = 60;
                p.disc = 0;
                p.fog = .00075;
                p.fogK = 1 / 90.0;
                p.fogMax = .85;
                p.ring = .55;
                p.exp = 1.0;
                p.win = .36;
                p.lamp = 1.5;
                p.shade = .62;
                p.cloudL = c(.05, .05, .065);
                p.cloudD = c(.014, .016, .026);
                p.cloud = .42;
                p.cloudA = .6;
                break;
            default:
                p.el = 40;
                p.az = -58;
                p.sun = c(1, .93, .82);
                p.sunI = 3.45;
                p.up = c(.47, .54, .66);
                p.down = c(.20, .19, .16);
                p.zen = c(.075, .27, .86);
                p.horA = c(.66, .96, 1.34);
                p.horS = c(1.02, 1.16, 1.30);
                p.halo = c(.42, .37, .28);
                p.ground = c(.17, .17, .165);
                p.grad = 3.0;
                p.haloP = 90;
                p.disc = 14;
                p.env = .72;
                p.fog = .00034;
                p.fogK = 1 / 120.0;
                p.fogMax = .90;
                p.ring = .40;
                p.exp = .57;
                p.cloudL = c(1.95, 1.92, 1.86);
                p.cloudD = c(.88, .98, 1.14);
                p.cloud = .52;
                p.cloudA = .85;
        }
        return p;
    }

    private static final P[] PS = new P[4];

    /** 每條賽道的預設時段。 */
    public static int preset(TrackDef d) {
        if (d.night) return NIGHT;
        switch (d.id) {
            case "sa-2021":
                return NIGHT;
            case "be-1925":
            case "gb-1948":
                return DAWN;
            case "park":
            case "at-1969":
            case "it-1922":
            case "bh-2002":
            case "br-1940":
            case "nl-1948":
            case "jp-1962":
            case "az-2016":
            case "es-2026":
                return DUSK;
            default:
                return DAY;
        }
    }

    /** 這條賽道現在的時段（套用玩家的選擇）。原本的畫法只有白天與夜間。 */
    public static int of(TrackDef d) {
        if (d == null) return DAY;
        for (int i = 0; i < 4; i++) if (KEY[i].equals(Options.tod)) return Look.on || i == NIGHT ? i : DAY;
        return Look.on ? preset(d) : d.night ? NIGHT : DAY;
    }

    /** 目前的時段。 */
    public static int now = DAY;
    /** 太陽的方向（世界座標單位向量，指向太陽）。 */
    static final double[] SUN = {-.51, .77, .38};

    /** 把時段 k 的光線套到賽道 T。 */
    static void apply(TrackData T, int k) {
        now = k;
        if (!Look.on) return;
        if (PS[k] == null) PS[k] = make(k);
        Weather.apply();
        light(T, k);
    }

    /** 雲量 c（0 晴、1 雨後、2 下雨）的光線：整數是原本的三種天氣，中間的（變天時）是兩種混在一起。 */
    private static P sky(int k, double c) {
        if (c <= 0) return PS[k];
        if (c == 1) return overcast(make(k), k, false);
        if (c >= 2) return overcast(make(k), k, true);
        return c < 1 ? mix(make(k), overcast(make(k), k, false), c) : mix(overcast(make(k), k, false), overcast(make(k), k, true), c - 1);
    }

    private static double m(double a, double b, double f) {
        return a + (b - a) * f;
    }

    private static void m(double[] a, double[] b, double f) {
        for (int i = 0; i < a.length; i++) a[i] = m(a[i], b[i], f);
    }

    /** a 往 b 混 f（改 a）；太陽的位置與光暈的形狀各種天氣都一樣。 */
    private static P mix(P a, P b, double f) {
        a.sunI = m(a.sunI, b.sunI, f);
        m(a.sun, b.sun, f);
        m(a.zen, b.zen, f);
        m(a.horA, b.horA, f);
        m(a.horS, b.horS, f);
        m(a.halo, b.halo, f);
        m(a.up, b.up, f);
        m(a.down, b.down, f);
        m(a.ground, b.ground, f);
        m(a.cloudL, b.cloudL, f);
        m(a.cloudD, b.cloudD, f);
        a.disc = m(a.disc, b.disc, f);
        a.fog = m(a.fog, b.fog, f);
        a.fogK = m(a.fogK, b.fogK, f);
        a.fogMax = m(a.fogMax, b.fogMax, f);
        a.ring = m(a.ring, b.ring, f);
        a.exp = m(a.exp, b.exp, f);
        a.sat = m(a.sat, b.sat, f);
        a.env = m(a.env, b.env, f);
        a.win = m(a.win, b.win, f);
        a.lamp = m(a.lamp, b.lamp, f);
        a.shade = m(a.shade, b.shade, f);
        a.cloud = m(a.cloud, b.cloud, f);
        a.cloudA = m(a.cloudA, b.cloudA, f);
        return a;
    }

    /** 只換光線與天空，不清掉空中的水花（變天時每隔一小段呼叫）。 */
    static void light(TrackData T, int k) {
        if (!Look.on || PS[k] == null) return;
        P p = sky(k, Weather.cloud);
        double hd = Math.atan2(T.tx[0], T.tz[0]), side = T.hasPit ? -T.pitSide : 1; // 太陽在維修區的對面，不會被維修大樓擋住
        double az = hd + side * Math.toRadians(p.az), el = Math.toRadians(p.el), sx = Math.sin(az), sz = Math.cos(az);
        SUN[0] = sx * Math.cos(el);
        SUN[1] = Math.sin(el);
        SUN[2] = sz * Math.cos(el);
        boolean city = TrackScene.theme(T.def.theme).bld > 0;
        double sunI = p.sunI * (k == NIGHT && Gfx.lv == 0 ? 1.7 : 1); // 低畫質沒有路面上的燈光貼片：整體亮一點
        double glow = k == NIGHT && city ? 2.4 : 1; // 城市的夜空被燈光映亮
        Look.set(0, SUN[0], SUN[1], SUN[2], p.haloP);
        Look.set(1, p.zen[0], p.zen[1], p.zen[2], p.grad);
        Look.set(2, p.horA[0] * glow * (glow > 1 ? 1.35 : 1), p.horA[1] * glow, p.horA[2] * glow * (glow > 1 ? .8 : 1), p.fog * haze(T.def));
        Look.set(3, p.horS[0] * glow * (glow > 1 ? 1.35 : 1), p.horS[1] * glow, p.horS[2] * glow * (glow > 1 ? .8 : 1), p.fogMax);
        Look.set(4, p.halo[0], p.halo[1], p.halo[2], p.disc);
        Look.set(5, p.ground[0], p.ground[1], p.ground[2], p.fogK);
        Look.A[27] = (float) (T.havg - 4);
        Look.A[30] = (float) p.sat;
        Look.A[31] = (float) p.exp;
        Look.toneMatrix(p.sat, p.exp);
        Look.set(8, sx, sz, p.env, p.ring);
        Look.set(9, p.sun[0] * sunI, p.sun[1] * sunI, p.sun[2] * sunI, Look.A[39]);
        Look.set(10, p.up[0], p.up[1], p.up[2], p.win);
        Look.set(11, p.down[0], p.down[1], p.down[2], p.lamp);
        Look.set(18, p.cloudL[0], p.cloudL[1], p.cloudL[2], p.cloud);
        Look.set(19, p.cloudD[0], p.cloudD[1], p.cloudD[2], p.cloudA);
        Gfx.sun.getColor().setRGB(p.sun[0], p.sun[1], p.sun[2]);
        Gfx.sun.setIntensity(sunI);
        Gfx.hemi.getColor().setRGB(p.up[0], p.up[1], p.up[2]);
        Three.groundRGB(Gfx.hemi, p.down[0], p.down[1], p.down[2]);
        Gfx.hemi.setIntensity(1);
        Gfx.fill.setIntensity(0);
        Shadow.strength(p.shade);
    }

    private static double lum(double[] c) {
        return c[0] * .2126 + c[1] * .7152 + c[2] * .0722;
    }

    private static void grey(double[] c, double l, double r) {
        c[0] += (l * .95 - c[0]) * r;
        c[1] += (l - c[1]) * r;
        c[2] += (l * 1.10 - c[2]) * r;
    }

    /** 雨後、下雨（4.0.0-alpha.12）：同一個時段的光線往陰天混。雨後的雲還有縫，保留一部分陽光與天色；夜間的主光是照明燈，只有天空與霧改變。 */
    private static P overcast(P p, int k, boolean rain) {
        double r = rain ? 1 : .55, L = lum(p.horA) * .5 + lum(p.horS) * .5;
        if (k == NIGHT) {
            p.fog *= rain ? 2.6 : 1.5;
            p.cloud = rain ? .8 : .6;
            p.lamp *= 1.25;
            p.sunI *= rain ? .9 : 1;
            return p;
        }
        if (k == DAY) L *= .72;
        grey(p.zen, L * .62, r * .94);
        grey(p.horA, L * .88, r * .94);
        grey(p.horS, L * .95, r * .85);
        for (int i = 0; i < 3; i++) p.halo[i] *= 1 - .92 * r;
        grey(p.sun, 1, r * .8);
        p.sunI *= 1 - .84 * r;
        grey(p.up, lum(p.up) * (1 + .28 * r), r * .85);
        grey(p.down, lum(p.down), r * .6);
        grey(p.ground, lum(p.ground) * .7, r);
        p.disc *= rain ? 0 : .5;
        p.fog = rain ? Math.max(p.fog * 1.5, .0014) : p.fog * 1.5;
        p.fogK = Math.min(p.fogK, 1 / 70.0);
        p.fogMax = Math.max(p.fogMax, .94);
        p.ring = Math.min(1, p.ring + .3 * r);
        p.exp *= 1 + .26 * r;
        p.sat = 1.08 - .12 * r;
        p.shade *= 1 - .62 * r;
        p.env = Math.max(p.env, .9);
        p.win = Math.max(p.win, .16 * r);
        grey(p.cloudL, L * 1.05, r * .95);
        grey(p.cloudD, L * .62, r * .95);
        p.cloud = rain ? .82 : .68;
        p.cloudA = .92;
        return p;
    }

    /** 各地的空氣：森林與海邊比較濃，沙漠有沙塵。 */
    private static double haze(TrackDef d) {
        switch (d.theme) {
            case "forest":
                return 1.25;
            case "desert":
            case "corniche":
                return 1.2;
            case "city":
                return .85;
            default:
                return 1;
        }
    }
}
