package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Three;
import com.grid2026.util.FloatList;
import com.grid2026.util.Rng;

/**
 * 樹冠的外形與葉子貼圖（4.0.0-alpha.8），全部用程式產生。
 *
 * <p>闊葉與白楊是好幾團表面起伏的葉叢疊成的，針葉是一層層外緣參差、往下垂的枝葉。每個頂點有自己的明暗：
 * 樹冠下方與內側較暗、頂端較亮，所以不靠即時光影也有體積感。三角形數依畫質（高、中、低）遞減，
 * 所有同種的樹共用一份幾何（InstancedMesh），每棵樹自己的顏色照原本的方式乘上去。
 */
final class Foliage {
    private Foliage() {
    }

    private static Three.Texture leafTex;

    /** 頂點資料（不用索引）。 */
    private static final class Buf {
        final FloatList p = new FloatList(4096), n = new FloatList(4096), u = new FloatList(4096), c = new FloatList(4096);

        void v(double[] a, double nx, double ny, double nz, double u0, double v0, double k) {
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-9;
            p.add3(a[0], a[1], a[2]);
            n.add3(nx / l, ny / l, nz / l);
            u.add2(u0, v0);
            c.add3(k, k, k);
        }

        Three.Geometry build() {
            Three.Geometry g = Three.geometry();
            g.setAttribute("position", Three.attrCopy(p.raw(), p.size(), 3));
            g.setAttribute("normal", Three.attrCopy(n.raw(), n.size(), 3));
            g.setAttribute("uv", Three.attrCopy(u.raw(), u.size(), 2));
            g.setAttribute("color", Three.attrCopy(c.raw(), c.size(), 3));
            return g;
        }
    }

    /**
     * 一團葉叢：中心 (cx, cy, cz)、半徑 r、直向比例 sy，表面隨機起伏。
     * 法線混入「從樹冠中心往外」的方向，整棵樹的受光才會連續；明暗依在樹冠裡的高度（y0–y1）與朝上的程度。
     */
    private static void blob(Buf b, double[] st, double cx, double cy, double cz, double r, double sy, int nu, int nv, double y0, double y1) {
        double[][][] q = new double[nv + 1][nu + 1][];
        for (int j = 0; j <= nv; j++) {
            double t = Math.PI * j / nv, top = r * (0.9 + 0.2 * Rng.next(st, 0));
            for (int i = 0; i <= nu; i++) {
                if (i == nu) {
                    q[j][i] = q[j][0];
                    continue;
                }
                double a = 2 * Math.PI * (i + (j % 2) * .5) / nu, rr = j == 0 || j == nv ? top : r * (0.80 + 0.40 * Rng.next(st, 0));
                q[j][i] = new double[] {cx + Math.sin(t) * Math.cos(a) * rr, cy + Math.cos(t) * rr * sy, cz + Math.sin(t) * Math.sin(a) * rr};
            }
        }
        double my = (y0 + y1) / 2;
        for (int j = 0; j < nv; j++)
            for (int i = 0; i < nu; i++) {
                double[][] f = {q[j][i], q[j][i + 1], q[j + 1][i], q[j + 1][i + 1]};
                int[][] tri = j == 0 ? new int[][] {{0, 3, 2}} : j == nv - 1 ? new int[][] {{0, 1, 2}} : new int[][] {{0, 1, 2}, {1, 3, 2}};
                for (int[] tr : tri)
                    for (int e : tr) {
                        double[] a = f[e];
                        double h = Math.max(0, Math.min(1, (a[1] - y0) / (y1 - y0))), up = (a[1] - cy) / (r * sy);
                        double k = 0.62 + 0.46 * h + 0.20 * up;
                        b.v(a, (a[0] - cx) / r * .6 + a[0] * .12, (a[1] - cy) / r * .6 + (a[1] - my) * .12 + .15, (a[2] - cz) / r * .6 + a[2] * .12,
                                (i + (e & 1) + (j % 2) * .5) / nu * 2, (j + (e >> 1)) / (double) nv, Math.max(.32, Math.min(1.25, k)));
                    }
            }
    }

    /** 闊葉樹：中央一大團，周圍與上方幾團較小的。 */
    static Three.Geometry broad(int lv) {
        double[] st = {7717};
        Buf b = new Buf();
        int nu = lv >= 2 ? 8 : 6, nv = lv >= 2 ? 6 : lv >= 1 ? 5 : 4, ring = lv >= 2 ? 6 : lv >= 1 ? 4 : 0;
        blob(b, st, 0, 8.0, 0, ring == 0 ? 4.0 : 3.1, .86, nu, nv, 4.2, 11.4);
        for (int i = 0; i < ring; i++) {
            double a = i * 2 * Math.PI / ring + Rng.next(st, 0) * .7, d = 2.1 + Rng.next(st, 0) * .7;
            blob(b, st, Math.cos(a) * d, 6.4 + Rng.next(st, 0) * 1.7, Math.sin(a) * d, 1.7 + Rng.next(st, 0) * .7, .82, nu, nv - 1, 4.2, 11.4);
        }
        if (lv >= 1) for (int i = 0; i < 2; i++) blob(b, st, (i * 2 - 1) * 1.0 + Rng.next(st, 0) * .4, 9.7 + Rng.next(st, 0) * .6, (Rng.next(st, 0) - .5) * 1.8, 1.7, .85, nu, nv - 1, 4.2, 11.4);
        return b.build();
    }

    /** 白楊：直立細長，幾團往上疊。 */
    static Three.Geometry poplar(int lv) {
        double[] st = {4409};
        Buf b = new Buf();
        int n = lv >= 2 ? 6 : lv >= 1 ? 4 : 2, nu = lv >= 2 ? 7 : 6;
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1), r = (1.25 + .55 * Math.sin(Math.PI * (.22 + .72 * t))) * (n == 2 ? 1.1 : 1);
            blob(b, st, (Rng.next(st, 0) - .5) * .5, 5.2 + 7.6 * t, (Rng.next(st, 0) - .5) * .5, r, n == 2 ? 2.4 : 1.45, nu, 5, 3.8, 14.4);
        }
        return b.build();
    }

    /** 針葉樹：由下往上一層層變小的枝葉，外緣長短不一、尖端下垂。 */
    static Three.Geometry conifer(int lv) {
        double[] st = {2203};
        Buf b = new Buf();
        int tiers = lv >= 2 ? 7 : lv >= 1 ? 5 : 3, n = lv >= 2 ? 16 : lv >= 1 ? 12 : 8;
        for (int k = 0; k < tiers; k++) {
            double t = k / (double) tiers, y = 3.0 + 10.2 * t, r = 3.7 * Math.pow(1 - t, .85) + .25, h = 10.2 / tiers * 1.75 + .3, dim = .68 + .46 * t;
            double[] top = {0, y + h, 0};
            double[][] e = new double[n][];
            double off = Rng.next(st, 0) * 6;
            for (int i = 0; i < n; i++) {
                boolean tip = i % 2 == 0;
                double a = off + 2 * Math.PI * i / n, rr = r * (tip ? .92 + .22 * Rng.next(st, 0) : .58 + .12 * Rng.next(st, 0));
                e[i] = new double[] {Math.cos(a) * rr, y + (tip ? -.25 - .3 * Rng.next(st, 0) : .35), Math.sin(a) * rr};
            }
            for (int i = 0; i < n; i++) {
                double[] p = e[i], q = e[(i + 1) % n];
                b.v(top, 0, 1, 0, (i + .5) / n * 4, 1, dim * .72);
                b.v(q, q[0], r * .55, q[2], (i + 1.0) / n * 4, 0, dim * ((i + 1) % 2 == 0 ? 1.18 : .80));
                b.v(p, p[0], r * .55, p[2], i / (double) n * 4, 0, dim * (i % 2 == 0 ? 1.18 : .80));
            }
        }
        return b.build();
    }

    /** 葉子的貼圖：許多方向不一的小葉片，深淺交錯（白到灰，樹的顏色由頂點與每棵樹決定）。 */
    static Three.Texture leaves() {
        if (leafTex != null) return leafTex;
        leafTex = Gfx.canvasTex(256, 256, (c, w, h) -> {
            double[] st = {991};
            c.setFillStyle("#b4b4b4");
            c.fillRect(0, 0, w, h);
            for (int i = 0; i < 2600; i++) {
                double x = Rng.next(st, 0) * w, y = Rng.next(st, 0) * h, a = Rng.next(st, 0) * Math.PI, l = 3 + Rng.next(st, 0) * 5;
                int g = (int) (i < 1300 ? 112 + Rng.next(st, 0) * 80 : 182 + Rng.next(st, 0) * 73);
                c.setFillStyle("rgb(" + g + "," + g + "," + (int) (g * .9) + ")");
                for (int ox = -1; ox <= 1; ox++) // 邊緣的葉片在對邊補畫，貼圖接得起來
                    for (int oy = -1; oy <= 1; oy++) {
                        double X = x + ox * w, Y = y + oy * h;
                        if (X < -9 || Y < -9 || X > w + 9 || Y > h + 9) continue;
                        c.beginPath();
                        c.ellipse(X, Y, l, l * .42, a, 0, Math.PI * 2);
                        c.fill();
                    }
            }
        }, true);
        Gfx.keep(leafTex);
        return leafTex;
    }

    /** 遠處樹木的貼片：參差的樹冠剪影，上亮下暗（顏色由頂點決定）。 */
    static void sprite(Canvas2D.Ctx c, int w, int h) {
        double[] st = {613};
        c.clearRect(0, 0, w, h);
        c.setFillStyle("#5a4634");
        c.fillRect(w * .47, h * .78, w * .06, h * .22);
        for (int i = 0; i < 420; i++) {
            double t = i / 420.0, y = h * (.84 - .78 * t), half = w * .43 * Math.pow(1 - t, .7) * (.86 + .14 * Math.sin(t * 38)) + 2;
            double x = w / 2.0 + (Rng.next(st, 0) * 2 - 1) * half, side = (x - w / 2.0) / (half + 1);
            int g = (int) Math.max(70, Math.min(255, 118 + 95 * t - 42 * side + (Rng.next(st, 0) - .5) * 70));
            c.setFillStyle("rgb(" + g + "," + g + "," + g + ")");
            c.beginPath();
            c.ellipse(x, y, 3.5 + Rng.next(st, 0) * 5, 2.5 + Rng.next(st, 0) * 3, Rng.next(st, 0) * 3, 0, Math.PI * 2);
            c.fill();
        }
    }
}
