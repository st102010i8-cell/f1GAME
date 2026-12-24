package com.grid2026.render;

import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.util.FloatList;
import com.grid2026.util.IntList;
import com.grid2026.util.Rng;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 每條賽道的代表景物（4.0.0-alpha.14）：遠遠看到就知道在哪裡。全部用程式產生的簡化造型，不是實際建築的測繪。
 *
 * <p>位置自動決定、每次都一樣：在護牆外找一塊放得下、不擋到看台的空地，挑「開車時最常出現在正前方」的那一塊。
 * 只有外觀，在護牆線以外，不影響物理。零件依材質合併，每個景物只有幾次繪製。
 */
final class Landmarks {
    private Landmarks() {
    }

    /** 一塊地：位置、半徑、朝向（局部的 +z 朝著看它的車）、看得最清楚的賽道位置 s。 */
    static final class Site {
        double x, z, y, r, face, s;
    }

    private static final List<Site> SITES = new ArrayList<>();
    private static final List<Three.Obj3D> NIGHT = new ArrayList<>();
    private static final Map<String, Three.Material> MATS = new HashMap<>();
    private static TrackData T;
    private static Three.Obj3D root;
    private static List<double[]> bld;
    private static Site at;
    private static double[] rnd;

    static void dispose() {
        SITES.clear();
        NIGHT.clear();
        MATS.clear();
        root = null;
        bld = null;
    }

    /** (x, z) 半徑 m 的東西會不會碰到代表景物（樹與大樓避開它們）。 */
    static boolean blocks(double x, double z, double m) {
        for (Site q : SITES) if (Math.hypot(x - q.x, z - q.z) < q.r + m) return true;
        return false;
    }

    /** 測試用：第 k 個景物看得最清楚的賽道位置與它的座標；沒有傳回 null。 */
    static double[] view(int k) {
        if (k >= SITES.size()) return null;
        Site q = SITES.get(k);
        return new double[] {q.s, q.x, q.y, q.z};
    }

    /** 佔地記到景物檢查裡（Landscape.check）。 */
    static void feet() {
        for (Site q : SITES) Landscape.foot(q.x, q.z, q.r, 8);
    }

    static void night(boolean n) {
        for (Three.Obj3D o : NIGHT) o.setVisible(n);
    }

    static void build(TrackData t, TrackDef def) {
        dispose();
        T = t;
        rnd = new double[] {def.id.hashCode() & 0x7fffffff};
        bld = new ArrayList<>();
        switch (def.id) {
            case "park":
                if (site(26, 40, 160)) balloons();
                break;
            case "at-1969":
                if (site(24, 10, 90)) arch();
                if (site(46, 20, 160)) village(11, 0x8a5a36, 0x5d4a3e, 1.35, 0);
                break;
            case "it-1922":
                if (site(66, 8, 60)) banking();
                break;
            case "bh-2002":
                if (site(24, 14, 130)) roundTower();
                break;
            case "es-1991":
                if (site(20, 10, 110)) sails();
                serrated();
                break;
            case "ca-1978":
                if (site(44, 14, 170)) dome();
                if (site(48, 20, 200)) blocksHousing();
                break;
            case "gb-1948":
                if (site(80, 8, 130)) wing();
                break;
            case "br-1940":
                if (site(74, 24, 200)) hillside(new int[] {0xc8553d, 0xe0a458, 0x5c8fa8, 0xd9c7a3, 0x8fae6b, 0xb5654a}, 6, 7.5, 6, 9, 12);
                break;
            case "us-2012":
                if (site(26, 8, 90)) redTower();
                break;
            case "be-1925":
                if (site(50, 16, 130)) village(13, 0xe9e2d2, 0x3c4148, 1.0, 1);
                break;
            case "hu-1986":
                if (site(48, 16, 150)) village(12, 0xf1ead9, 0xa5482f, .8, 2);
                break;
            case "nl-1948":
                if (site(12, 16, 90)) lighthouse();
                for (int k = 0; k < 3; k++) if (site(10, 60, 240)) turbine();
                break;
            case "es-2026":
                if (site(62, 130, 300)) fourTowers();
                break;
            case "az-2016":
                if (site(60, 120, 300)) flames();
                break;
            case "sa-2021":
                if (site(34, 14, 150)) mosque();
                if (site(14, 60, 260)) fountain();
                break;
            case "sg-2008":
                if (site(74, 30, 230)) skyDeck();
                if (site(66, 14, 240)) wheel(58);
                if (site(26, 8, 110)) superTrees();
                break;
            case "mc-1929":
                if (site(84, 16, 190)) hillside(new int[] {0xf0dcb4, 0xeec7a0, 0xf4ead6, 0xe6b48c, 0xf2e2c4, 0xd9a58a}, 6, 11, 11, 17, 24);
                break;
            default:
                break;
        }
        towersDone();
        night(Night.isNight(def));
    }

    // ================= 找位置 =================
    /** 找一塊半徑 r 的空地（邊緣離護牆 lo–hi 公尺），之後的零件都放在這塊地的局部座標裡；找不到傳回 false。 */
    private static boolean site(double r, double lo, double hi) {
        TrackData.At p = new TrackData.At();
        Site best = null;
        double bs = 0;
        int step = Math.max(1, (int) Math.round(18 / T.ds));
        for (double s = 0; s < T.tl; s += 45)
            for (int sd = -1; sd <= 1; sd += 2)
                for (int k = 0; k < 3; k++) {
                    int i = (int) Math.floor(s / T.ds) % T.n;
                    T.at(s, sd * ((sd > 0 ? T.wl[i] : T.wr[i]) + r + lo + (hi - lo) * k / 2), p);
                    double x = p.x, z = p.z;
                    if (x < T.bb[0] - 380 || x > T.bb[1] + 380 || z < T.bb[2] - 380 || z > T.bb[3] + 380) continue;
                    if (blocks(x, z, r + 12) || Landscape.wallClear(T, x, z, r) < Math.min(lo, 8) || Crowd.blocks(x, z, r + 4)) continue;
                    double sc = 0, w0 = 0, sx = 0, sz = 0, bw = 0, bj = 0;
                    for (int j = 0; j < T.n; j += step) {
                        double dx = x - T.px[j], dz = z - T.pz[j], D = Math.hypot(dx, dz);
                        if (D < r + 30 || D > 750) continue;
                        double c = (dx * T.tx[j] + dz * T.tz[j]) / D;
                        if (c < .92) continue; // 正前方約 23 度以內
                        double w = (c - .92) / .08 * Math.min(1, 260 / D), rel = T.wrapS(j * T.ds + 300);
                        if (rel < 700) w *= 2.5; // 起跑直道：每圈、每次開場都看得到
                        sc += w;
                        w0 += w;
                        sx += T.px[j] * w;
                        sz += T.pz[j] * w;
                        if (w > bw) {
                            bw = w;
                            bj = j;
                        }
                    }
                    if (sc <= bs) continue;
                    bs = sc;
                    best = new Site();
                    best.x = x;
                    best.z = z;
                    best.r = r;
                    best.face = Math.atan2(sx / w0 - x, sz / w0 - z);
                    best.s = bj * T.ds;
                }
        if (best == null) return false;
        // 地面最低的地方當底，免得斜坡上有一邊懸空
        double y = 1e9;
        for (int k = 0; k < 8; k++) y = Math.min(y, TrackScene.meshGroundY(best.x + Math.cos(k * .785) * best.r * .7, best.z + Math.sin(k * .785) * best.r * .7));
        best.y = Math.min(y, TrackScene.meshGroundY(best.x, best.z));
        SITES.add(best);
        at = best;
        root = Three.group();
        root.getPosition().set(best.x, best.y, best.z);
        root.getRotation().setY(best.face);
        TrackScene.group.add(root);
        parts.add(root);
        return true;
    }

    private static final List<Three.Obj3D> parts = new ArrayList<>();

    /** 全部放好之後：每個景物的零件依材質合併；有窗戶的大樓全部合成一個 InstancedMesh。 */
    private static void towersDone() {
        for (Three.Obj3D o : parts) {
            TrackScene.geos.addAll(Gfx.mergeChildren(o, null, 0));
            Mirror.mark(o);
        }
        parts.clear();
        if (bld.isEmpty()) return;
        Three.Geometry bx = g(Three.box(1, 1, 1));
        bx.translate(0, .5, 0);
        Three.Material m = TrackScene.keep(Three.lambert(Params.of().hex("color", 0xffffff).get()));
        Look.facade(m);
        Three.Instanced im = Three.instanced(bx, m, bld.size());
        Three.Obj3D o = Three.obj3d();
        Three.Color c = Three.color(0xffffff);
        for (int i = 0; i < bld.size(); i++) {
            double[] b = bld.get(i);
            o.getPosition().set(b[0], b[1], b[2]);
            o.getScale().set(b[3], b[4], b[5]);
            o.getRotation().setY(b[6]);
            o.updateMatrix();
            im.setMatrixAt(i, o.getMatrix());
            c.setHex((int) b[7]);
            if (Look.on) c.convertSRGBToLinear();
            im.setColorAt(i, c);
        }
        im.setFrustumCulled(false);
        Mirror.mark(im);
        TrackScene.group.add(im);
    }

    // ================= 小工具 =================
    private static double r() {
        return Rng.next(rnd, 0);
    }

    private static Three.Geometry g(Three.Geometry x) {
        TrackScene.geos.add(x);
        return x;
    }

    private static Three.Material mat(int hex) {
        return MATS.computeIfAbsent("m" + hex, k -> TrackScene.keep(Three.lambert(Params.of().hex("color", hex).i("side", Three.DOUBLE_SIDE).get())));
    }

    /** 晚上自己會亮的顏色。 */
    private static Three.Material lit(int hex) {
        return MATS.computeIfAbsent("l" + hex, k -> TrackScene.keep(Look.glow(Three.basic(Params.of().hex("color", hex).i("side", Three.DOUBLE_SIDE).get()))));
    }

    private static Three.Mesh put(Three.Geometry geo, Three.Material m, double x, double y, double z) {
        Three.Mesh o = Three.mesh(g(geo), m);
        o.getPosition().set(x, y, z);
        root.add(o);
        return o;
    }

    private static Three.Mesh put(Three.Geometry geo, Three.Material m, double x, double y, double z, double rx, double ry, double rz) {
        Three.Mesh o = put(geo, m, x, y, z);
        o.getRotation().set(rx, ry, rz, "YXZ");
        return o;
    }

    /** 底部在 y 的方塊。 */
    private static Three.Mesh box(int hex, double x, double y, double z, double w, double h, double d) {
        return put(Three.box(w, h, d), mat(hex), x, y + h / 2, z);
    }

    /** 有窗戶的大樓：局部座標 (x, y, z)、寬 w、高 h、深 d、轉角 ry。 */
    private static void tower(int hex, double x, double y, double z, double w, double h, double d, double ry) {
        double c = Math.cos(at.face), s = Math.sin(at.face);
        bld.add(new double[] {at.x + x * c + z * s, at.y + y, at.z - x * s + z * c, w, h, d, at.face + ry, hex});
    }

    /** 晚上才看得到的亮面。 */
    private static void nightOnly(Three.Mesh m) {
        Three.userData(m, "keep", 1);
        NIGHT.add(m);
    }

    /** 一圈一圈的橢圓連成的外殼：每圈 {y, 中心x, 中心z, 半徑x, 半徑z}；頂端封起來。 */
    private static Three.Geometry loft(double[][] q, int seg) {
        FloatList p = new FloatList(), u = new FloatList();
        IntList ix = new IntList();
        int n = q.length;
        for (int k = 0; k < n; k++)
            for (int i = 0; i <= seg; i++) {
                double a = i * 2 * Math.PI / seg;
                p.add3(q[k][1] + Math.cos(a) * q[k][3], q[k][0], q[k][2] + Math.sin(a) * q[k][4]);
                u.add2(i / (double) seg, k / (double) (n - 1));
                if (k > 0 && i > 0) {
                    int b = k * (seg + 1) + i, d = b - seg - 1;
                    ix.add3(d - 1, b - 1, d);
                    ix.add3(d, b - 1, b);
                }
            }
        int c = p.size() / 3;
        double[] e = q[n - 1];
        p.add3(e[1], e[0], e[2]);
        u.add2(.5, 1);
        for (int i = 0; i < seg; i++) ix.add3((n - 1) * (seg + 1) + i, c, (n - 1) * (seg + 1) + i + 1);
        return TrackScene.geo(p, u, ix, true);
    }

    /** 雙斜屋頂（底面 w × d、高 h，屋脊沿 z）。 */
    private static Three.Geometry gable(double w, double h, double d) {
        FloatList p = new FloatList(), u = new FloatList();
        IntList ix = new IntList();
        double a = w / 2, b = d / 2;
        double[][][] f = {{{-a, 0, -b}, {-a, 0, b}, {0, h, b}, {0, h, -b}}, {{a, 0, b}, {a, 0, -b}, {0, h, -b}, {0, h, b}}, {{-a, 0, b}, {a, 0, b}, {0, h, b}, {0, h, b}}, {{a, 0, -b}, {-a, 0, -b}, {0, h, -b}, {0, h, -b}}};
        for (double[][] q : f) {
            int k = p.size() / 3;
            for (double[] v : q) {
                p.add3(v[0], v[1], v[2]);
                u.add2(0, 0);
            }
            ix.add3(k, k + 1, k + 2);
            if (q[2] != q[3] && (q[2][2] != q[3][2])) ix.add3(k, k + 2, k + 3);
        }
        return TrackScene.geo(p, u, ix, true);
    }

    // ================= 各個景物 =================
    /** 熱氣球三顆，停在半空。 */
    private static void balloons() {
        int[] a = {0xd8443c, 0x2f7fc1, 0xf0b63a}, b = {0xf4efe6, 0xf4efe6, 0x7a3f98};
        for (int k = 0; k < 3; k++) {
            double x = (k - 1) * 42, y = 38 + k * 17 % 40, z = (k == 1 ? -30 : 0), R = 9 + k;
            for (int w = 0; w < 12; w++) put(Three.spherePart(R, 2, 12, w * Math.PI / 6, Math.PI / 6, 0, Math.PI * .8), mat(w % 2 == 0 ? a[k] : b[k]), x, y, z);
            put(Three.cylinder(R * .56, 1.1, R * .75, 12), mat(a[k]), x, y - R * 1.17, z);
            box(0x6b4a2c, x, y - R * 1.9, z, 2, 1.6, 2);
        }
    }

    /** 兩道交叉的大鋼拱，中間一顆金色的球。 */
    private static void arch() {
        for (int sd = -1; sd <= 1; sd += 2) {
            double[] p = new double[27];
            for (int k = 0; k < 9; k++) {
                double a = Math.PI * k / 8;
                p[k * 3] = Math.cos(a) * 17;
                p[k * 3 + 1] = Math.sin(a) * 26 - 1;
                p[k * 3 + 2] = Math.cos(a) * 9 * sd;
            }
            put(Three.tube(p, 40, 1.15, 8), mat(0x9aa4ad), 0, 0, 0);
        }
        put(Three.sphere(3.6, 20, 14), mat(0xe2ab32), 0, 17.5, 0);
        put(Three.cylinder(.25, .25, 6, 6), mat(0x9aa4ad), 0, 22.5, 0);
        put(Three.cylinder(20, 21, 1.4, 32), mat(0xa9aaa6), 0, .2, 0);
    }

    /** 村落：斜屋頂的房子圍著一座教堂（kind 0 沒有教堂、1 尖塔、2 洋蔥頂）。 */
    private static void village(int n, int wall, int roof, double wide, int kind) {
        double[][] put = new double[n][];
        int c = 0;
        for (int tr = 0; c < n && tr < 500; tr++) {
            double a = r() * 6.283, d = Math.sqrt(r()) * (at.r - 12), x = Math.cos(a) * d, z = Math.sin(a) * d;
            boolean ok = kind == 0 || d > 17;
            for (int k = 0; k < c; k++) if (Math.hypot(put[k][0] - x, put[k][1] - z) < 16) ok = false;
            if (!ok) continue;
            put[c++] = new double[] {x, z};
            double w = (8 + r() * 2) * wide, d2 = 10 + r() * 4, h = 5.2 + r() * 2.2, ry = (r() - .5) * .9 + (r() < .4 ? Math.PI / 2 : 0), gy = TrackScene.meshGroundY(at.x + x * Math.cos(at.face) + z * Math.sin(at.face), at.z - x * Math.sin(at.face) + z * Math.cos(at.face)) - at.y;
            put(Three.box(w, h + 3, d2), mat(kind == 0 && r() < .5 ? 0xe8e0d0 : wall), x, gy + h / 2 - 1.5, z, 0, ry, 0);
            put(gable(w * 1.18, w * (kind == 0 ? .34 : .5), d2 * 1.12), mat(roof), x, gy + h, z, 0, ry, 0);
            // 門面的窗戶
            for (int q = -1; q <= 1; q += 2)
                for (int f = 0; f < 2; f++)
                    for (int e = -1; e <= 1; e += 2)
                        put(Three.box(1.3, 1.3, .12), mat(0x2b333b), x + Math.cos(ry) * q * w * .24 + Math.sin(ry) * e * (d2 / 2 + .04), gy + 1.6 + f * 2.5, z - Math.sin(ry) * q * w * .24 + Math.cos(ry) * e * (d2 / 2 + .04), 0, ry, 0);
            put(Three.box(1, 2.6, 1), mat(0x7b6558), x + 1.4, gy + h + w * .3, z);
        }
        if (kind == 0) return;
        box(wall, 0, -3, -4, 9, 13, 19);
        put(gable(10.4, 6.4, 20), mat(roof), 0, 10, -4);
        box(wall, 0, -3, 8, 6, 24, 6);
        box(0x2b333b, 0, 14, 11.02, 1.6, 3.4, .1);
        if (kind == 1) put(Three.cone(4.6, 17, 4), mat(roof), 0, 29.5, 8, 0, Math.PI / 4, 0);
        else {
            put(Three.lathe(new double[] {3.2, 0, 3.9, 1.6, 3.6, 3.2, 2.2, 5, .9, 6.6, .5, 9, 0, 11}, 14), mat(0x3f7a63), 0, 21, 8);
        }
        box(0xe6b84a, 0, kind == 1 ? 38 : 32, 8, .3, 2.6, .3);
    }

    /** 舊的高速傾斜彎：一段弧形的混凝土斜坡，下面有柱子。 */
    private static void banking() {
        FloatList p = new FloatList(), u = new FloatList();
        IntList ix = new IntList();
        int M = 30;
        double R = 150;
        for (int k = 0; k <= M; k++) {
            double a = (k / (double) M - .5) * .82, s = Math.sin(a), c = Math.cos(a);
            for (int q = 0; q <= 5; q++) {
                double t = q / 5.0, w = 14 * t, h = 15 * t * t + 1;
                p.add3(s * (R + w), h, R * .96 - c * (R + w));
                u.add2(k * .5, t);
                if (k > 0 && q > 0) {
                    int b = k * 6 + q, d = b - 6;
                    ix.add3(d - 1, d, b - 1);
                    ix.add3(b - 1, d, b);
                }
            }
            if (k % 2 == 0) for (double t : new double[] {.55, .8, 1}) {
                double w = 14 * t, h = 15 * t * t;
                put(Three.box(.7, h + 3, .7), mat(0x8c8a82), s * (R + w), h / 2 - 1.5, R * .96 - c * (R + w), 0, -a, 0);
            }
            if (k > 0) {
                double a2 = a - .82 / M / 2;
                put(Three.box((R + 14) * .82 / M + .1, 1.1, .16), mat(k % 2 == 0 ? 0xc93a34 : 0xe6e4de), Math.sin(a2) * (R + 14), 16.5, R * .96 - Math.cos(a2) * (R + 14), 0, -a2, 0);
            }
        }
        Three.Texture tx = TrackScene.tex(Gfx.canvasTex(256, 128, (c, w, h) -> {
            Gfx.noise(c, w, h, "#9b978c", .16, 5000);
            c.setFillStyle("rgba(50,46,38,.35)");
            for (int x = 0; x < w; x += 64) c.fillRect(x, 0, 2, h);
            c.fillRect(0, h / 2.0, w, 2);
            for (int k = 0; k < 40; k++) {
                c.setFillStyle(k % 3 == 0 ? "rgba(70,92,48,.22)" : "rgba(40,38,34,.14)");
                c.fillRect(Math.random() * w, Math.random() * h * .3, 3 + Math.random() * 7, h);
            }
        }, true));
        put(TrackScene.geo(p, u, ix, true), TrackScene.keep(Three.lambert(Params.of().o("map", tx).i("side", Three.DOUBLE_SIDE).get())), 0, 0, 0);
    }

    /** 圓形的貴賓塔：一層層圓盤與玻璃帶，頂上是外擴的平台。 */
    private static void roundTower() {
        put(Three.cylinder(8.2, 8.8, 50, 28), mat(0x27323d), 0, 24, 0);
        for (int k = 0; k < 9; k++) put(Three.cylinder(10.2 + (k > 6 ? (k - 6) * 2.2 : 0), 9.8 + (k > 6 ? (k - 6) * 2.2 : 0), 1.7, 32), mat(0xe6ddc9), 0, 4 + k * 5.4, 0);
        put(Three.cylinder(14.5, 9, 3, 32), mat(0xe6ddc9), 0, 50.5, 0);
        put(Three.cone(11, 7, 32), mat(0xc9b48c), 0, 56, 0);
        put(Three.cylinder(.3, .5, 16, 6), mat(0xb8bcc0), 0, 66, 0);
        put(Three.cylinder(18, 19, 5, 32), mat(0xd3c19c), 0, 1, 0);
        for (int k = 0; k < 9; k++) nightOnly(put(Three.cylinderOpen(8.9, .7, 28), lit(0xffc978), 0, 6 + k * 5.4, 0));
    }

    /** 細高的塔，三片白色的帆。 */
    private static void sails() {
        box(0x3a444e, 0, 0, 0, 5, 40, 5);
        for (int k = 0; k < 3; k++) {
            double a = k * 2.094 + .5;
            put(loft(new double[][] {{0, Math.sin(a) * 13, Math.cos(a) * 13, 4.5, 4.5}, {14, Math.sin(a) * 11.5, Math.cos(a) * 11.5, 5.4, 5.4}, {30, Math.sin(a) * 8.5, Math.cos(a) * 8.5, 4.4, 4.4}, {46, Math.sin(a) * 5, Math.cos(a) * 5, 2.4, 2.4}, {60, Math.sin(a) * 2.8, Math.cos(a) * 2.8, .3, .3}}, 14), mat(0xf1f1ee), 0, 0, 0);
        }
        put(Three.cylinder(14.5, 12, 3.4, 28), mat(0x26303a), 0, 31, 0);
        put(Three.cylinder(15, 15, .8, 28), mat(0xc63a34), 0, 33, 0);
    }

    /** 遠方鋸齒狀的石頭山（巴塞隆納西北邊看得到的那一種）。 */
    private static void serrated() {
        root = Three.group();
        // 起跑直道的正前方，橫著排開
        double D = T.rad + 900;
        root.getPosition().set(T.cx + T.tx[0] * D, T.havg - 60, T.cz + T.tz[0] * D);
        root.getRotation().setY(Math.atan2(T.tx[0], T.tz[0]) + Math.PI / 2 + .25);
        TrackScene.group.add(root);
        parts.add(root);
        Three.Material rock = TrackScene.keep(Look.distant(Three.lambert(Params.of().hex("color", 0x75695f).get())));
        for (int k = 0; k < 44; k++) {
            double t = k / 43.0 - .5, h = (190 + 130 * r()) * (1 - 1.5 * t * t), w = 55 + 45 * r(), x = (r() - .5) * 160, z = t * 1700;
            put(loft(new double[][] {{0, x, z, w * 2.2, w * 2.2}, {h * .5, x, z, w * 1.25, w * 1.1}, {h * .8, x + 6, z, w * .85, w * .7}, {h * .95, x + 9, z, w * .5, w * .4}, {h, x + 9, z, w * .12, w * .1}}, 9), rock, 0, 0, 0);
        }
    }

    /** 三角格子的透明大圓頂，裡面有幾層平台。 */
    private static void dome() {
        double R = 38;
        Three.Texture tx = TrackScene.tex(Gfx.canvasTex(128, 128, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            c.setStrokeStyle("#e9eef2");
            c.setLineWidth(9);
            c.beginPath();
            c.moveTo(0, h);
            c.lineTo(w / 2.0, 0);
            c.lineTo(w, h);
            c.moveTo(0, h);
            c.lineTo(w, h);
            c.moveTo(0, 0);
            c.lineTo(w, 0);
            c.stroke();
        }, true));
        Three.repeat(tx, 30, 15);
        Three.Material m = TrackScene.keep(Three.lambert(Params.of().o("map", tx).b("transparent", true).n("alphaTest", .12).i("side", Three.DOUBLE_SIDE).get()));
        Three.Geometry s = Three.sphere(R, 40, 24);
        put(s, m, 0, R * .72, 0);
        for (int k = 0; k < 4; k++) box(k % 2 == 0 ? 0xc9ced2 : 0x59646e, (k % 2 - .5) * 6, 2 + k * 11, (k % 2 - .5) * -8, 34 - k * 5, 3, 24 - k * 4);
        for (int k = -1; k <= 1; k += 2) box(0x6d7780, k * 8, 0, 0, 2.4, 48, 2.4);
    }

    /** 層層錯開堆起來的方塊住宅。 */
    private static void blocksHousing() {
        for (int f = 0; f < 8; f++)
            for (int k = 0; k < 9 - f / 2; k++) {
                if (f > 1 && r() < .16) continue;
                tower(k % 3 == 0 ? 0xcfc8bb : k % 3 == 1 ? 0xbdb6a9 : 0xd9d3c6, (k - 4 + f * .25 + (r() - .5) * .5) * 9.4, f * 5.4 - 1, (r() - .5) * 18 - f * 1.4, 10.5, 5.5, 12 + r() * 6, r() < .3 ? Math.PI / 2 : 0);
            }
    }

    /** 長條的維修大樓，刀片般折起的屋頂。 */
    private static void wing() {
        double L = 138;
        for (int k = 0; k < 6; k++) tower(k % 2 == 0 ? 0xc7ccd1 : 0xb6bcc3, (k - 2.5) * 23, -2, 0, 22.8, 17, 22, 0);
        FloatList p = new FloatList(), u = new FloatList();
        IntList ix = new IntList();
        double[][] y = {{0, 19, 17}, {.18, 21, 18}, {.36, 27, 21}, {.5, 31, 23}, {.64, 26, 21}, {.82, 21, 18}, {1, 24, 17}};
        for (int k = 0; k < y.length; k++) {
            double x = (y[k][0] - .5) * L * 1.12;
            double[][] c = {{y[k][1] - 3.6, -19}, {y[k][1], 0}, {y[k][2] + 3, 25}, {y[k][2] + 1.6, 25}, {y[k][1] - 1.6, 0}, {y[k][1] - 5, -19}};
            for (double[] v : c) {
                p.add3(x, v[0], v[1]);
                u.add2(0, 0);
            }
            if (k > 0) for (int q = 0; q < 6; q++) {
                int b = k * 6 + q, b2 = k * 6 + (q + 1) % 6;
                ix.add3(b - 6, b, b2 - 6);
                ix.add3(b2 - 6, b, b2);
            }
        }
        put(TrackScene.geo(p, u, ix, true), mat(0xf0f2f3), 0, 0, 0);
        for (int k = 0; k < 7; k++) put(Three.cylinder(.45, .45, 22, 8), mat(0x8f979e), (k - 3) * 21, 8, 20, .12, 0, 0);
    }

    /** 一層層往上蓋的山坡房子：rows 排、每排高 rise、每棟寬 lo–hi、高到 top。 */
    private static void hillside(int[] pal, int rows, double rise, double lo, double hi, double top) {
        double R = at.r, dep = (R * 1.5) / rows;
        for (int k = 0; k < rows; k++) {
            double z = R * .62 - k * dep, half = Math.sqrt(Math.max(0, R * R - z * z)) * .96, y = k * rise;
            for (double x = -half; x < half - lo; ) {
                double w = lo + r() * (hi - lo), h = top * (.55 + .45 * r());
                tower(pal[(int) (r() * pal.length)], x + w / 2, -3, z + (r() - .5) * 3, w * .97, y + h + 3, dep * .8, (r() - .5) * .06);
                if (r() < .7) box(r() < .6 ? 0xb5583a : 0x8f8a80, x + w / 2, y + h, z, w * 1.02, .8, dep * .86);
                x += w + (r() < .15 ? 3 : 0);
            }
            box(k % 2 == 0 ? 0x5c7044 : 0x8b8470, 0, -3, z + dep * .5, half * 1.9, y + 1.6, 2.4); // 擋土牆與樹籬
        }
    }

    /** 觀景塔：細的塔身，一束紅色的管子從地面往上彎、蓋過塔頂。 */
    private static void redTower() {
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) put(Three.cylinder(.35, .45, 66, 6), mat(0xdfe3e6), sx * 2.6, 32, sz * 2.6);
        for (int k = 1; k < 13; k++) box(0xb9c0c6, 0, k * 5, 0, 5.4, .3, 5.4);
        put(Three.cylinder(1.5, 1.5, 66, 10), mat(0x4c565f), 0, 32, 0);
        box(0x2b343c, 0, 62, 1.5, 11, 3.6, 12);
        box(0xdfe3e6, 0, 65.6, 1.5, 12, .5, 13);
        for (int k = -7; k <= 7; k++) {
            double t = k / 7.0;
            put(Three.tube(new double[] {t * 15, -1, 24, t * 11, 6, 13, t * 6.5, 24, 6.8, t * 5.4, 46, 5.6, t * 5.6, 64, 7, t * 5.6, 74, 2, t * 5, 73, -5, t * 4, 64, -5.5}, 34, .32, 5), mat(0xd02a2c), 0, 0, 0);
        }
    }

    /** 紅白相間的燈塔。 */
    private static void lighthouse() {
        for (int k = 0; k < 7; k++) put(Three.cylinder(4.6 - (k + 1) * .33, 4.6 - k * .33, 5.2, 20), mat(k % 2 == 0 ? 0xc23a32 : 0xf0eee8), 0, k * 5.2 + 1.6, 0);
        put(Three.cylinder(3.6, 3.6, .7, 20), mat(0x2f363d), 0, 35.8, 0);
        put(Three.cylinder(1.9, 1.9, 3.4, 12), lit(0xffe6a8), 0, 37.8, 0);
        put(Three.cone(2.7, 2.6, 14), mat(0x2f363d), 0, 40.8, 0);
        box(0xf0eee8, 8, -2, 0, 9, 7, 7);
        put(gable(10, 3.6, 8), mat(0xa5482f), 8, 5, 0);
    }

    /** 風力發電機。 */
    private static void turbine() {
        put(Three.cylinder(.9, 1.7, 72, 12), mat(0xeef1f3), 0, 35, 0);
        put(Three.box(3, 3, 8), mat(0xeef1f3), 0, 72, 0);
        double a0 = r() * 2;
        for (int k = 0; k < 3; k++) {
            double a = a0 + k * 2.094;
            put(loft(new double[][] {{0, 0, 0, .7, .7}, {6, 0, 0, 1.7, .5}, {20, 0, 0, 1.1, .3}, {37, 0, 0, .25, .1}}, 8), mat(0xf4f6f7), 0, 72, 5, 0, 0, a);
        }
    }

    /** 四棟並排的超高層，各自的頂部不同；前面是波浪屋頂的展覽館。 */
    private static void fourTowers() {
        double[] h = {168, 182, 176, 160};
        int[] c = {0x9fb2c0, 0xb9c2c8, 0x8ea1ae, 0xc6c9c6};
        for (int k = 0; k < 4; k++) tower(c[k], (k - 1.5) * 29, -3, -34, 19, h[k], 19, (k - 1.5) * .12);
        for (int k = 0; k < 2; k++) box(0xc6ccd1, -.5 * 29 + (k == 0 ? -7.5 : 7.5), h[1] - 3, -34, 3.4, 15, 17); // 第二棟的門形頂
        put(Three.cone(9, 16, 4), mat(0x8ea1ae), .5 * 29, h[2] + 5, -34, 0, Math.PI / 4, 0);
        for (int k = 0; k < 5; k++) {
            put(Three.cylinder(12.5, 12.5, 34, 24), mat(k % 2 == 0 ? 0xe4e6e7 : 0xd2d6d9), (k - 2) * 23, -5.5, 26, Math.PI / 2, 0, 0);
            box(0x2d3842, (k - 2) * 23, -2, 43.1, 17, 7.5, .3);
        }
    }

    /** 三座火焰形的玻璃大樓，晚上整面亮起火光。 */
    private static void flames() {
        Three.Texture tx = TrackScene.tex(Gfx.canvasTex(256, 256, (c, w, h) -> {
            c.setFillStyle("#33495c");
            c.fillRect(0, 0, w, h);
            for (int y = 0; y < h; y += 6) {
                c.setFillStyle(y % 12 == 0 ? "rgba(170,200,220,.55)" : "rgba(120,156,182,.45)");
                c.fillRect(0, y, w, 2);
            }
            c.setFillStyle("rgba(20,30,40,.5)");
            for (int x = 0; x < w; x += 8) c.fillRect(x, 0, 1, h);
        }, true));
        Three.Texture fire = TrackScene.tex(Gfx.canvasTex(128, 256, (c, w, h) -> {
            com.grid2026.bridge.Canvas2D.Gradient gr = c.createLinearGradient(0, h, 0, 0);
            gr.addColorStop(0, "#ffb347");
            gr.addColorStop(.35, "#ff6a1a");
            gr.addColorStop(.75, "#c81e12");
            gr.addColorStop(1, "#4a0a10");
            c.setFillGradient(gr);
            c.fillRect(0, 0, w, h);
            c.setFillStyle("rgba(0,0,0,.45)");
            for (int y = 0; y < h; y += 4) c.fillRect(0, y, w, 1.6);
            for (int k = 0; k < 60; k++) {
                c.setFillStyle(k % 2 == 0 ? "rgba(255,214,120,.16)" : "rgba(60,0,0,.16)");
                double x = Math.random() * w, y = Math.random() * h;
                c.fillRect(x, y, 3 + Math.random() * 8, 20 + Math.random() * 60);
            }
        }, true));
        Three.Material gm = TrackScene.keep(Three.lambert(Params.of().o("map", tx).i("side", Three.DOUBLE_SIDE).get())), fm = TrackScene.keep(Look.glow(Three.basic(Params.of().o("map", fire).get())));
        double[][] at3 = {{-27, 8, 150, 1}, {24, 14, 128, -1}, {0, -30, 138, .4}};
        for (double[] q : at3)
            for (int pass = 0; pass < 2; pass++) {
                double k = pass * .25, H = q[2], L = q[3];
                Three.Mesh m = put(loft(new double[][] {{-3, 0, 0, 14 + k, 10 + k}, {H * .12, L * .5, 0, 16 + k, 11.5 + k}, {H * .28, L * 1.4, 0, 17 + k, 12 + k}, {H * .45, L * 1.6, 0, 15.6 + k, 11 + k}, {H * .62, L * .2, 0, 12.4 + k, 8.8 + k},
                        {H * .78, L * -3, 0, 8.2 + k, 5.8 + k}, {H * .9, L * -6, 0, 4.4 + k, 3.2 + k}, {H + k, L * -9, 0, .3, .3}}, 24), pass == 0 ? gm : fm, q[0], 0, q[1]);
                if (pass == 1) nightOnly(m);
            }
        box(0x9a9588, 0, -2, 0, 92, 7, 74);
    }

    /** 水邊的白色清真寺：大圓頂、小圓頂與宣禮塔。 */
    private static void mosque() {
        int w = 0xf3efe6;
        box(0xd8cfbd, 0, -2, 0, 52, 3.4, 44);
        box(w, 0, 1, 0, 30, 11, 26);
        put(Three.cylinder(8.6, 8.6, 3.6, 28), mat(w), 0, 13.6, 0);
        put(Three.lathe(new double[] {8.4, 0, 9.2, 2.6, 8.8, 5.4, 6.8, 8.8, 3.6, 11.4, 1, 13, 0, 14.6}, 28), mat(0x5fa8a5), 0, 15.2, 0);
        put(Three.cylinder(.16, .16, 3.4, 6), mat(0xd9b24a), 0, 31, 0);
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) put(Three.spherePart(3.1, 16, 8, 0, 6.2832, 0, 1.571), mat(0x5fa8a5), sx * 11, 12, sz * 9);
        for (int k = -2; k <= 2; k++) box(0x3a4f58, k * 5.2, 2, 13.02, 2.6, 6.4, .12);
        put(Three.cylinder(2, 2.4, 34, 12), mat(w), -20, 17, 8);
        put(Three.cylinder(3.1, 2.2, 1.4, 12), mat(w), -20, 33, 8);
        put(Three.cylinder(1.4, 1.6, 10, 12), mat(w), -20, 38.6, 8);
        put(Three.cone(2, 6.4, 12), mat(0x5fa8a5), -20, 46.8, 8);
        nightOnly(put(Three.box(13.2 * 2, .5, .2), lit(0xffd08a), 0, 11.4, 13.2));
        nightOnly(put(Three.cylinderOpen(3.2, .5, 12), lit(0xffd08a), -20, 34, 8));
    }

    /** 高高噴起的水柱。 */
    private static void fountain() {
        Three.Texture tx = TrackScene.tex(Gfx.canvasTex(64, 256, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            for (int k = 0; k < 2600; k++) {
                double t = Math.random(), y = h * (1 - t * .97), half = w * (.05 + .30 * t * t), x = w / 2.0 + (Math.random() + Math.random() - 1) * half + 6 * t * t;
                c.setFillStyle("rgba(255,255,255," + (.42 - .30 * t) + ")");
                c.beginPath();
                c.ellipse(x, y, 1 + 2.4 * t, 2.5 + 5 * t, 0, 0, 7);
                c.fill();
            }
        }, true));
        Three.Obj3D o = Three.sprite(TrackScene.keep(Look.glow(Three.spriteMaterial(Params.of().o("map", tx).hex("color", 0xeaf2f6).b("transparent", true).b("depthWrite", false).get()))));
        o.getPosition().set(0, 84, 0);
        o.getScale().set(46, 170, 1);
        Three.userData(o, "flat", 1);
        root.add(o);
        put(Three.cylinder(9, 10, 2.4, 24), mat(0xc9bfa8), 0, .6, 0);
    }

    /** 三棟高樓頂著一艘船形的空中平台。 */
    private static void skyDeck() {
        for (int k = -1; k <= 1; k++) {
            tower(0xb7c3cc, k * 47, -3, 0, 27, 172, 13, k * -.1);
            tower(0xa9b6c0, k * 47, -3, 11, 27, 118, 9, k * -.1);
        }
        double[][] q = {{0, 0, 0, 78, 11}, {3, 0, 0, 82, 13.5}, {7, 0, 0, 84, 14.5}, {8, 0, 0, 83.5, 14}};
        put(loft(q, 40), mat(0xe3e6e6), 6, 169, 3);
        for (int k = 0; k < 11; k++) put(Three.sphere(3.2, 8, 6), mat(0x3f6b3a), (k - 5) * 13 + 6, 179.5, 3 + (k % 2 - .5) * 9);
        nightOnly(put(loft(new double[][] {{0, 0, 0, 84.3, 14.8}, {.9, 0, 0, 84.3, 14.8}}, 40), lit(0xbfe3ff), 6, 174, 3));
        put(loft(new double[][] {{-2, 0, 0, 44, 13}, {9, 0, 0, 44, 13}, {15, 0, 0, 30, 9}, {17, 0, 0, 5, 2}}, 32), mat(0xdde1e2), 0, 0, 46);
    }

    /** 大摩天輪（半徑 R）。 */
    private static void wheel(double R) {
        double cy = R + 12;
        Three.Material steel = mat(0xe2e6ea);
        for (int k = -1; k <= 1; k += 2) put(Three.torus(R, .5, 6, 72), steel, 0, cy, k * 1.6);
        for (int k = 0; k < 28; k++) {
            double a = k * 2 * Math.PI / 28;
            put(Three.cylinder(.08, .08, R, 3), steel, Math.cos(a) * R / 2, cy + Math.sin(a) * R / 2, 0, 0, 0, a - Math.PI / 2);
            put(Three.box(3, 2.8, 5), mat(0xc4d3dd), Math.cos(a) * (R + 2), cy + Math.sin(a) * (R + 2), 0);
        }
        put(Three.cylinder(2.4, 2.4, 9, 14), steel, 0, cy, 0, Math.PI / 2, 0, 0);
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                double lx = sx * 20, lz = sz * 13, L = Math.sqrt(lx * lx + cy * cy + (lz - sz * 4) * (lz - sz * 4));
                Three.Mesh leg = put(Three.cylinder(.8, 1.2, L, 8), steel, lx / 2, cy / 2, (lz + sz * 4) / 2);
                leg.getRotation().set(Math.asin((sz * 4 - lz) / L), 0, Math.asin(lx / L), "XYZ");
            }
        box(0xc9ced2, 0, -2, 0, 46, 9, 30);
        nightOnly(put(Three.torus(R + .2, .75, 5, 72), lit(0x6fb7ff), 0, cy, 2.4));
        nightOnly(put(Three.torus(R * .72, .3, 5, 60), lit(0xff7ad0), 0, cy, 2.4));
    }

    /** 樹形的鋼架花園。 */
    private static void superTrees() {
        double[][] q = {{0, 0, 34}, {-15, 5, 25}, {14, 7, 28}, {-6, -16, 30}, {11, -14, 23}};
        for (double[] v : q) {
            double h = v[2], R = h * .36;
            put(Three.lathe(new double[] {2.6, 0, 1.7, h * .35, 1.6, h * .7, 2.6, h * .84}, 12), mat(0x5b4a63), v[0], 0, v[1]);
            for (int k = 0; k < 18; k++) {
                double a = k * Math.PI / 9, c = Math.cos(a), s = Math.sin(a);
                put(Three.tube(new double[] {c * 2.4, h * .6, s * 2.4, c * 3, h * .82, s * 3, c * R * .62, h * .95, s * R * .62, c * R, h, s * R}, 8, .17, 4), mat(0x8b5fa0), v[0], 0, v[1]);
            }
            put(Three.torus(R * .8, .16, 4, 30), mat(0x8b5fa0), v[0], h * .98, v[1], Math.PI / 2, 0, 0);
            nightOnly(put(Three.torus(R, .28, 4, 30), lit(0xd76bff), v[0], h, v[1], Math.PI / 2, 0, 0));
            nightOnly(put(Three.lathe(new double[] {2.75, 0, 1.85, h * .35, 1.75, h * .7, 2.75, h * .84}, 12), lit(0x4a1f66), v[0], 0, v[1]));
        }
    }
}
