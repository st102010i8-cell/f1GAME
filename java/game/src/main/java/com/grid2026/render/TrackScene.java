package com.grid2026.render;

import com.grid2026.bridge.Assets;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.util.FloatList;
import com.grid2026.util.IntList;
import com.grid2026.util.JsMath;
import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;

/**
 * 賽道的 3D 場景（移植自原 js/track-scene.js）：地形、緩衝區、路面、膠痕、白線、
 * 路緣石、護牆、窄街城牆、橋墩、終點線與起跑線、起跑號誌架、維修區（車道、維修牆與圍網、限速線、車隊車位、車庫）。
 *
 * <p>看板、號誌架、距離牌、防撞墊、廣告看板、碎石區、維修員、雲、遠山、樹木與建築在 {@link Scenery}；
 * 看台與觀眾、發車格標記、夜間照明在後面的階段加入。
 * 每個表面都用同一組「列」（直道每點兩列、急彎三列）與同一個高度函式，所以邊緣完全接合。
 */
public final class TrackScene {
    private TrackScene() {
    }

    /** 各主題的地面、緩衝區、天空、霧的顏色（原 THEMES）。 */
    static final class Theme {
        final String ground, run;
        final double[] top, hor;
        final int fog, trees, tree, hill, bld;

        Theme(String ground, String run, double[] top, double[] hor, int fog, int trees, int tree, int hill, int bld) {
            this.ground = ground;
            this.run = run;
            this.top = top;
            this.hor = hor;
            this.fog = fog;
            this.trees = trees;
            this.tree = tree;
            this.hill = hill;
            this.bld = bld;
        }
    }

    static Theme theme(String k) {
        switch (k) {
            case "park": return new Theme("#5a8340", "#62655f", new double[]{.36, .56, .8}, new double[]{.84, .88, .9}, 0xc3ccd2, 950, 0x355f2e, 0x86958a, 0);
            case "forest": return new Theme("#3e6a2c", "#575a55", new double[]{.42, .5, .6}, new double[]{.78, .8, .8}, 0xa9b2b4, 1500, 0x24461f, 0x5b6f58, 0);
            case "desert": return new Theme("#c8a26a", "#a88c66", new double[]{.3, .48, .76}, new double[]{.95, .85, .7}, 0xe3cda6, 70, 0x6f7d3a, 0xc09d6e, 0);
            case "city": return new Theme("#80868b", "#9a9ea2", new double[]{.3, .52, .8}, new double[]{.84, .89, .92}, 0xbcc8d0, 160, 0x3c6a35, 0x7b8c80, 420);
            case "prairie": return new Theme("#7f8a48", "#686a63", new double[]{.3, .5, .8}, new double[]{.86, .88, .87}, 0xc6cbc4, 420, 0x4b5f2d, 0x8e9271, 0);
            case "dune": return new Theme("#a5a06c", "#8e897a", new double[]{.4, .58, .8}, new double[]{.86, .9, .93}, 0xc8d2d9, 140, 0x5b6d39, 0xc7b78b, 0);
            case "corniche": return new Theme("#c6b18b", "#b19f80", new double[]{.32, .5, .78}, new double[]{.94, .88, .77}, 0xe0d2b9, 90, 0x667a3a, 0xc6a77c, 300);
            default: return new Theme("#4e7a35", "#5c5f5a", new double[]{.33, .53, .78}, new double[]{.8, .86, .9}, 0xb9c6cf, 650, 0x2f5a2c, 0x7d8f86, 0);
        }
    }

    /** 新的畫法（4.0.0-alpha.3）：市區的水泥地改成暖一點的灰，陽光下才不會整片發白發藍。 */
    private static Theme warm(Theme t) {
        if (t.bld == 420) return new Theme("#7f7a6c", "#85827a", t.top, t.hor, t.fog, t.trees, t.tree, t.hill, t.bld);
        // 4.0.0-alpha.8：草地降低飽和度（ACES 之下原本的綠色太鮮豔），接近真實賽道旁的草皮
        String g = "#4e7a35".equals(t.ground) ? "#4d6838" : "#5a8340".equals(t.ground) ? "#586f41" : "#3e6a2c".equals(t.ground) ? "#3f5a2f" : null;
        return g == null ? t : new Theme(g, t.run, t.top, t.hor, t.fog, t.trees, t.tree, t.hill, t.bld);
    }

    /** 目前的賽道群組（換賽道時整個移除釋放）。 */
    public static Three.Obj3D group;
    /** 地面與緩衝區的材質（夜間時調暗；原 userData.groundMat、runMat）。 */
    static Three.Material groundMat, runMat;
    /** 起跑號誌架的五顆燈（比賽中由號誌事件點亮）。 */
    public static final List<Three.Material> gantryLamps = new ArrayList<>();
    /** 每支車隊車位的琥珀色外框（只顯示玩家車隊的）。 */
    public static Three.Material[] teamMarks = new Three.Material[0];

    static TrackData T;
    static int N;
    static double DS, HW;
    static final List<Three.Geometry> geos = new ArrayList<>();
    static final List<Three.Material> mats = new ArrayList<>();
    static final List<Three.Texture> texs = new ArrayList<>();
    private static final Set<Three.Obj3D> layered = new HashSet<>();

    // ---- 列（原 buildRows）：每個取樣點兩列，曲率半徑小於 60 m 的地方 ceil(DS/1) 列 ----
    private static int[] ROWI;
    private static double[] ROWT;
    /** 取樣點 i 的第一列（ROW0[N] = 最後一列之後）。 */
    static int[] ROW0;
    static int NROW;

    private static void buildRows() {
        int[] sub = new int[N];
        int n = 0;
        for (int i = 0; i < N; i++) {
            double k = Math.max(Math.abs(T.ks[i]), Math.abs(T.ks[(i + 1) % N]));
            sub[i] = k > 1.0 / 60 ? (int) Math.ceil(DS / 1.0) : 2;
            n += sub[i];
        }
        ROWI = new int[n + 1];
        ROWT = new double[n + 1];
        ROW0 = new int[N + 1];
        int c = 0;
        for (int i = 0; i < N; i++) {
            ROW0[i] = c;
            for (int k = 0; k < sub[i]; k++) {
                ROWI[c] = i;
                ROWT[c] = (double) k / sub[i];
                c++;
            }
        }
        ROW0[N] = c;
        ROWI[c] = 0;
        ROWT[c] = 0;
        NROW = c + 1;
    }

    /** 每個取樣點的橫向位置。 */
    interface Off {
        double at(int i);
    }

    /** 這個取樣點要不要畫。 */
    interface On {
        boolean at(int i);
    }

    static double bankY(double bk, double d) {
        return bk != 0 && !Double.isNaN(bk) ? bk * d : 0;
    }

    /**
     * 沿賽道的一條帶子（原 ribbon）：從 f0 到 f1（離中心線，左正），高 yo；u 每 uLen 公尺重複一次；
     * filter 為 false 的地方斷開；vs &gt; 0 時 v 依橫向距離每 vs 公尺重複；cols = 橫向分幾格。
     */
    static Three.Geometry ribbon(Off f0, Off f1, double yo, double uLen, On filter, double vs, int cols) {
        if (cols < 1) cols = 1;
        FloatList pos = new FloatList(NROW * 3 * (cols + 1)), uv = new FloatList(NROW * 2 * (cols + 1));
        IntList idx = new IntList(NROW * 6 * cols);
        int W = cols + 1, v = 0, run = -1;
        for (int c = 0; c < NROW; c++) {
            int i = ROWI[c], j = (i + 1) % N;
            double t = ROWT[c];
            boolean on = filter == null || (filter.at(i) && (t == 0 || filter.at(j)));
            if (on) {
                if (run < 0) run = v;
                double d0 = t != 0 ? lerp(f0.at(i), f0.at(j), t) : f0.at(i), d1 = t != 0 ? lerp(f1.at(i), f1.at(j), t) : f1.at(i);
                double y = (t != 0 ? T.surfY(i, t) : T.py[i]) + yo, bk = t != 0 ? lerp(T.bk[i], T.bk[j], t) : T.bk[i];
                double u = (c == NROW - 1 ? T.tl : (i + t) * DS) / uLen;
                double px = T.px[i], pz = T.pz[i], nx = T.nx[i], nz = T.nz[i];
                if (t != 0) {
                    px = lerp(T.px[i], T.px[j], t);
                    pz = lerp(T.pz[i], T.pz[j], t);
                    nx = lerp(T.nx[i], T.nx[j], t);
                    nz = lerp(T.nz[i], T.nz[j], t);
                    double l = JsMath.hypot(nx, nz);
                    if (l == 0 || Double.isNaN(l)) l = 1;
                    nx /= l;
                    nz /= l;
                }
                for (int q = 0; q <= cols; q++) {
                    double d = d0 + (d1 - d0) * q / cols;
                    pos.add3(px + nx * d, y + bankY(bk, d), pz + nz * d);
                    uv.add2(u, vs > 0 ? d / vs : (double) q / cols);
                }
                v += W;
                if (v - run >= 2 * W) {
                    int p = v - 2 * W;
                    for (int q = 0; q < cols; q++) {
                        int a = p + q, b = p + W + q;
                        idx.add3(a, b, a + 1);
                        idx.add3(a + 1, b, b + 1);
                    }
                }
            } else run = -1;
        }
        return geo(pos, uv, idx, true);
    }

    /** 緩衝區裡柏油以外的部分（q：1／2 = 左／右的草地或沙地、3／4 = 左／右的砂石），貼圖用世界座標，和外面的地面接得起來。 */
    private static void natural(int q, String layer, Three.Material m, double scale) {
        boolean left = (q & 1) != 0;
        double[] tg = left ? T.tgl : T.tgr, ap = left ? T.apl : T.apr;
        int kind = q <= 2 ? 2 : 1;
        On on = i -> tg[i] == kind || tg[(i - 1 + N) % N] == kind;
        boolean any = false;
        for (int i = 0; i < N && !any; i++) any = tg[i] == kind;
        if (!any) return;
        Three.Geometry g = left ? ribbon(i -> T.hwa[i] + ap[i], i -> Math.max(T.hwa[i] + ap[i], T.wl[i] + 0.5), 0.0, 14, on, 14, 1)
                : ribbon(i -> -Math.max(T.hwa[i] + ap[i], T.wr[i] + 0.5), i -> -T.hwa[i] - ap[i], 0.0, 14, on, 14, 1);
        Three.Attr p = g.getAttribute("position"), u = g.getAttribute("uv");
        for (int v = 0; v < p.getCount(); v++) u.setXY(v, p.getX(v) / scale, p.getZ(v) / scale);
        lay(add(g, m), layer);
    }

    /** 測試用（3.5）：Landscape 的景物離護牆線的間距。 */
    /** 測試用（4.0.0-alpha.14）：第 k 個代表景物看得最清楚的位置 {s, x, y, z}。 */
    public static double[] landmarkView(int k) {
        return Landmarks.view(k);
    }

    public static String landscapeCheck() {
        return T == null ? "{}" : Landscape.check(T);
    }

    /** 3.5：一欄寬的帶子（每列兩個點）加上 lat 屬性：每個點往帶子外側的水平單位向量（白線加寬用）。 */
    static Three.Geometry latAttr(Three.Geometry g) {
        Three.Attr p = g.getAttribute("position");
        int n = p.getCount();
        float[] lat = new float[n * 3];
        for (int v = 0; v + 1 < n; v += 2) {
            double dx = p.getX(v + 1) - p.getX(v), dz = p.getZ(v + 1) - p.getZ(v), l = Math.sqrt(dx * dx + dz * dz);
            if (l < 1e-6) continue;
            dx /= l;
            dz /= l;
            lat[v * 3] = (float) -dx;
            lat[v * 3 + 2] = (float) -dz;
            lat[v * 3 + 3] = (float) dx;
            lat[v * 3 + 5] = (float) dz;
        }
        g.setAttribute("lat", Three.attr(lat, 3));
        return g;
    }

    /**
     * 3.5：有橫向高度變化的帶子（凸起的路緣石）：從 f0 到 f1，第 q 個點在 fr[q]（0–1）的位置、高 ys[q]（離路面）；
     * u 每 uLen 公尺重複，v 依橫向位置 0–1。
     */
    static Three.Geometry ribbonProfile(Off f0, Off f1, double[] fr, double[] ys, double uLen, On filter) {
        return ribbonProfile(f0, f1, fr, ys, uLen, filter, null);
    }

    /** 同上；rise 不是 null 時，高出路面（0.03）的部分再乘上 rise（路緣石兩端降到路面）。 */
    static Three.Geometry ribbonProfile(Off f0, Off f1, double[] fr, double[] ys, double uLen, On filter, Off rise) {
        int cols = fr.length - 1, W = cols + 1, v = 0, run = -1;
        FloatList pos = new FloatList(NROW * 3 * W), uv = new FloatList(NROW * 2 * W);
        IntList idx = new IntList(NROW * 6 * cols);
        for (int c = 0; c < NROW; c++) {
            int i = ROWI[c], j = (i + 1) % N;
            double t = ROWT[c];
            boolean on = filter == null || (filter.at(i) && (t == 0 || filter.at(j)));
            if (on) {
                if (run < 0) run = v;
                double d0 = t != 0 ? lerp(f0.at(i), f0.at(j), t) : f0.at(i), d1 = t != 0 ? lerp(f1.at(i), f1.at(j), t) : f1.at(i);
                double y = t != 0 ? T.surfY(i, t) : T.py[i], bk = t != 0 ? lerp(T.bk[i], T.bk[j], t) : T.bk[i];
                double u = (c == NROW - 1 ? T.tl : (i + t) * DS) / uLen;
                double px = T.px[i], pz = T.pz[i], nx = T.nx[i], nz = T.nz[i];
                if (t != 0) {
                    px = lerp(T.px[i], T.px[j], t);
                    pz = lerp(T.pz[i], T.pz[j], t);
                    nx = lerp(T.nx[i], T.nx[j], t);
                    nz = lerp(T.nz[i], T.nz[j], t);
                    double l = JsMath.hypot(nx, nz);
                    if (l == 0 || Double.isNaN(l)) l = 1;
                    nx /= l;
                    nz /= l;
                }
                double up = rise == null ? 1 : t != 0 ? lerp(rise.at(i), rise.at(j), t) : rise.at(i);
                for (int q = 0; q <= cols; q++) {
                    double d = d0 + (d1 - d0) * fr[q], yq = rise != null && ys[q] > 0.03 ? 0.03 + (ys[q] - 0.03) * up : ys[q];
                    pos.add3(px + nx * d, y + yq + bankY(bk, d), pz + nz * d);
                    uv.add2(u, fr[q]);
                }
                v += W;
                if (v - run >= 2 * W) {
                    int p = v - 2 * W;
                    for (int q = 0; q < cols; q++) {
                        int a = p + q, b = p + W + q;
                        idx.add3(a, b, a + 1);
                        idx.add3(a + 1, b, b + 1);
                    }
                }
            } else run = -1;
        }
        return geo(pos, uv, idx, true);
    }

    /** 3.5：沿賽道距離 s 的橫向位置。 */
    interface Lat {
        double at(double s);
    }

    /**
     * 3.5：s0 到 s1 之間的一段帶子（煞車痕、胎痕等貼花），橫向從 da(s) 到 db(s)，離路面 yo；u 從 u0 到 u1、v 從 0 到 1。
     * 頂點加進 pos／uv／idx（很多段合成一個幾何、一次繪製）。
     */
    static void strip(FloatList pos, FloatList uv, IntList idx, double s0, double s1, Lat da, Lat db, double yo, double u0, double u1) {
        double len = s1 - s0;
        int M = Math.max(2, (int) Math.ceil(len / 1.5));
        TrackData.At at = new TrackData.At();
        int base = pos.size() / 3;
        for (int m = 0; m <= M; m++) {
            double sv = s0 + len * m / M, ws = T.wrapS(sv), a = da.at(sv), b = db.at(sv), u = u0 + (u1 - u0) * m / M;
            T.at(ws, a, at);
            pos.add3(at.x, T.groundY(ws, a) + yo, at.z);
            uv.add2(u, 0);
            T.at(ws, b, at);
            pos.add3(at.x, T.groundY(ws, b) + yo, at.z);
            uv.add2(u, 1);
            if (m > 0) {
                int p = base + (m - 1) * 2;
                idx.add3(p, p + 2, p + 1);
                idx.add3(p + 1, p + 2, p + 3);
            }
        }
    }

    /** 由頂點、貼圖座標、索引建幾何，算法線（computeNormals）。 */
    static Three.Geometry geo(FloatList pos, FloatList uv, IntList idx, boolean computeNormals) {
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(pos.raw(), pos.size(), 3));
        if (uv != null) g.setAttribute("uv", Three.attrCopy(uv.raw(), uv.size(), 2));
        Three.index(g, idx.raw(), idx.size());
        if (computeNormals) g.computeVertexNormals();
        geos.add(g);
        return g;
    }

    // ---- 畫出來的地形網格（原 TGRID／meshGroundY） ----
    private static double tgX0, tgZ0, tgSX, tgSZ;
    private static int tgNX, tgNZ;
    private static float[] tgPos;

    /** 畫出來的地面在 (x, z) 的高度：與地形網格同樣的三角形。 */
    static double meshGroundY(double x, double z) {
        if (tgPos == null) return T.terrainH(x, z) - 0.35;
        double fx = clamp((x - tgX0) / tgSX, 0, tgNX - 1e-6), fz = clamp((z - tgZ0) / tgSZ, 0, tgNZ - 1e-6);
        int b = (int) Math.floor(fx), a = (int) Math.floor(fz);
        double u = fx - b, v = fz - a;
        double y0 = tgY(a, b), y1 = tgY(a, b + 1), y2 = tgY(a + 1, b), y3 = tgY(a + 1, b + 1);
        return u + v <= 1 ? y0 + u * (y1 - y0) + v * (y2 - y0) : y3 + (1 - u) * (y2 - y3) + (1 - v) * (y1 - y3);
    }

    private static double tgY(int a, int b) {
        return tgPos[(a * (tgNX + 1) + b) * 3 + 1];
    }

    private static void lower(double x, double z, double ymax) {
        double fx = (x - tgX0) / tgSX, fz = (z - tgZ0) / tgSZ;
        if (fx < 0 || fz < 0 || fx >= tgNX || fz >= tgNZ) return;
        double y = meshGroundY(x, z);
        if (y <= ymax) return;
        int b = (int) Math.floor(fx), a = (int) Math.floor(fz);
        double ex = y - ymax;
        int[] vs = fx - b + fz - a <= 1 ? new int[]{a, b, a, b + 1, a + 1, b} : new int[]{a, b + 1, a + 1, b, a + 1, b + 1};
        for (int k = 0; k < 6; k += 2) tgPos[(vs[k] * (tgNX + 1) + vs[k + 1]) * 3 + 1] -= (float) ex;
    }

    // ---- 護牆（原 wallGeo）：頂部離路面 1.1 m，底部埋進地面 0.4 m；整圈連續（4.0.0-alpha.6 起急彎內側也有） ----
    private static double wallOff(int i, int side) {
        return (side > 0 ? T.wl[i] : -T.wr[i]) + side * 0.5;
    }

    private static Three.Geometry wallGeo(int side) {
        FloatList pos = new FloatList(N * 6 + 12), uv = new FloatList(N * 4 + 8);
        IntList idx = new IntList(N * 6);
        double len = 0, lx = 0, lz = 0;
        for (int c = 0; c <= N; c++) {
            int i = c % N;
            double d = wallOff(i, side), x = T.px[i] + T.nx[i] * d, z = T.pz[i] + T.nz[i] * d, by = bankY(T.bk[i], d);
            double bot;
            if (T.br[i] != 0) bot = T.py[i] + by - 0.8;
            else {
                int ia = (i - 1 + N) % N, ib = (i + 1) % N;
                double da = wallOff(ia, side), db = wallOff(ib, side);
                double xa = T.px[ia] + T.nx[ia] * da, za = T.pz[ia] + T.nz[ia] * da, xb = T.px[ib] + T.nx[ib] * db, zb = T.pz[ib] + T.nz[ib] * db;
                bot = Math.min(Math.min(T.py[i] + by - 0.6, meshGroundY(x, z)), Math.min(meshGroundY((x + xa) / 2, (z + za) / 2), meshGroundY((x + xb) / 2, (z + zb) / 2))) - 0.4;
            }
            pos.add3(x, bot, z);
            pos.add3(x, T.py[i] + by + 1.1, z);
            // 貼圖：橫向每 4 m 一段，直向上面 1.1 m 是一整張，再下面沿用最底一列（貼圖直向不重複）
            if (c > 0) len += Math.hypot(x - lx, z - lz);
            lx = x;
            lz = z;
            uv.add(len / 4);
            uv.add((bot - (T.py[i] + by)) / 1.1);
            uv.add(len / 4);
            uv.add(1);
            if (c > 0) {
                int v = c * 2;
                idx.add3(v - 2, v, v - 1);
                idx.add3(v - 1, v, v + 1);
            }
        }
        return geo(pos, uv, idx, true);
    }

    /** 取樣點 i 旁的點沒被別段賽道（路面到護牆再加 m）蓋住（原 clearOf）。 */
    static boolean clearOf(int i, double x, double z, double m) {
        boolean[] ok = {true};
        T.forNear(x, z, 45, j -> {
            if (T.cdist(i, j) > 8 && JsMath.hypot(x - T.px[j], z - T.pz[j]) < Math.max(T.wl[j], T.wr[j]) + m) {
                ok[0] = false;
                return true;
            }
            return false;
        });
        return ok[0];
    }

    static Three.Material keep(Three.Material m) {
        mats.add(m);
        return m;
    }

    static Three.Mesh add(Three.Geometry g, Three.Material m) {
        Three.Mesh o = Three.mesh(g, m);
        group.add(o);
        return o;
    }

    /** 地面（路面、緩衝區、砂石、地形）藏起來或還原：畫濕路面的倒影時不用畫。 */
    static void ground(boolean on) {
        for (Three.Mesh m : grounds) m.setVisible(on);
    }

    private static final List<Three.Mesh> grounds = new ArrayList<>();

    static Three.Mesh lay(Three.Mesh m, String layer) {
        Three.userDataStr(m, "layer", layer);
        layered.add(m);
        // 4.0.0-alpha.9：地面由上往下畫（車、牆、建築先畫，地形最後），被蓋住的地方顯示卡直接跳過
        m.setRenderOrder("terrain".equals(layer) ? .6 : "runoff".equals(layer) || "gravel".equals(layer) ? .4 : "road".equals(layer) ? .2 : 0);
        if (!"wall".equals(layer) && !"kerb".equals(layer)) grounds.add(m);
        if (!"wall".equals(layer)) Three.userData(m, "flat", 1); // 貼地的面：只接影子、不投影子
        return m;
    }

    /** 釋放目前的賽道場景（共用貼圖保留）。 */
    public static void dispose() {
        if (group != null) Gfx.scene.remove(group);
        for (Three.Geometry g : geos) g.dispose();
        for (Three.Material m : mats) m.dispose();
        for (Three.Texture t : texs) if (!Gfx.kept(t)) t.dispose();
        geos.clear();
        mats.clear();
        texs.clear();
        layered.clear();
        grounds.clear();
        TyreMarks.clear();
        gantryLamps.clear();
        Scenery.dispose();
        Landscape.dispose();
        Crowd.dispose();
        RacingLineView.dispose();
        GridMarks.dispose();
        Night.dispose();
        group = null;
        tgPos = null;
    }

    /** 建出賽道 t 的場景並放進 Gfx.scene。 */
    public static void build(TrackData t) {
        dispose();
        T = t;
        N = t.n;
        DS = t.ds;
        HW = t.hw;
        TrackDef def = t.def;
        buildRows();
        final Theme th = Look.on ? warm(theme(def.theme)) : theme(def.theme);
        group = Three.group();
        Contact.clear();
        Gfx.skyTop.setRGB(th.top[0], th.top[1], th.top[2]);
        Gfx.skyHor.setRGB(th.hor[0], th.hor[1], th.hor[2]);
        Gfx.scene.getFog().getColor().setHex(th.fog);
        Gfx.sky.getPosition().set(t.cx, t.havg, t.cz);
        // 3.5：草地的割草條紋更清楚（兩種深淺交錯）、加上大片的顏色變化；中／高畫質 512
        int gr = Gfx.lv >= 1 ? 512 : 256;
        Three.Texture texGround = tex(Gfx.canvasTex(gr, gr, (c, w, h) -> {
            Gfx.noise(c, w, h, th.ground, 0.18, gr * gr / 5);
            c.setGlobalAlpha(Look.on && (th.bld > 0 || "desert".equals(def.theme)) ? 0 : .045); // 割草條紋只有草地有（水泥地、沙地沒有）
            for (int i = 0; i < w; i += w / 8) {
                c.setFillStyle(i % (w / 4) != 0 ? "#fff" : "#000");
                c.fillRect(i, 0, w / 8.0, h);
            }
            c.setGlobalAlpha(.05);
            for (int k = 0; k < 14; k++) {
                c.setFillStyle(k % 2 != 0 ? "#3a2e10" : "#d8e6a0");
                c.beginPath();
                c.ellipse(Math.random() * w, Math.random() * h, w * (0.08 + Math.random() * 0.12), h * (0.05 + Math.random() * 0.1), Math.random() * 3, 0, 7);
                c.fill();
            }
        }, true));
        Three.Texture texRun = tex(Gfx.canvasTex(256, 256, (c, w, h) -> Gfx.noise(c, w, h, th.run, 0.09, 9000), true));
        texGround.setAnisotropy(Math.min(4, Gfx.maxAniso)); // 遠處是大片的顏色，不需要高倍率
        terrain(texGround);
        int DSIDE = Three.DOUBLE_SIDE;
        // 緩衝區
        Three.Material rm = keep(Three.lambert(Params.of().o("map", texRun).i("side", DSIDE).get()));
        runMat = rm;
        Look.sheen(rm, .30, .22, .20);
        if (Gfx.lv >= 1 && Assets.has()) Assets.detail(rm, Assets.tex("sand", false, true, 2), 14 / 2.6, false);
        // 4.0.0-alpha.6：白線外 apl／apr 公尺是柏油，再外面是砂石或草地（沙地），和車輛物理用同一份資料
        lay(add(ribbon(i -> T.hwa[i] - 0.5, i -> T.hwa[i] + T.apl[i], 0.0, 14, null, 14, 2), rm), "runoff");
        lay(add(ribbon(i -> -T.hwa[i] - T.apr[i], i -> -T.hwa[i] + 0.5, 0.0, 14, null, 14, 2), rm), "runoff");
        // 市區主題的地面是鋪面（英特拉格斯）：緩衝區另外用草地
        Three.Material grass = !"city".equals(def.theme) ? groundMat : keep(Three.lambert(Params.of().o("map", tex(Gfx.canvasTex(256, 256, (c, w, h) -> Gfx.noise(c, w, h, "#567d3a", 0.18, 13000), true))).i("side", DSIDE).get()));
        if (grass != groundMat && Gfx.lv >= 1 && Assets.has()) Assets.detail(grass, Assets.tex("grass", false, true, 2), 14 / 3.2, false);
        natural(1, "runoff", grass, "city".equals(def.theme) ? 14 : 50);
        natural(2, "runoff", grass, "city".equals(def.theme) ? 14 : 50);
        Three.Material gravel = keep(Surface.gravelMat("#c8b48c"));
        natural(3, "gravel", gravel, 6);
        natural(4, "gravel", gravel, 6);
        // 路面、膠痕、白線、路緣石、護牆
        // 3.5：碎石顆粒底圖＋頂點顏色的大片色差、每條賽道色調不同；高畫質 Standard＋法線
        Three.Material roadMat = keep(Surface.road(def, true)), pitRoad = keep(Surface.road(def, false));
        Look.sheen(roadMat, .50, .60, .10);
        Look.sheen(pitRoad, .50, .60, .10);
        Look.bump(roadMat);
        Look.bump(pitRoad);
        Look.smear(roadMat, Look.STREAK);
        lay(add(Surface.macroColors(ribbon(i -> -T.hwa[i], i -> T.hwa[i], 0.03, 8, null, 8, 2), def, T.tl), roadMat), "road");
        add(ribbon(i -> T.line[i] - 1.7, i -> T.line[i] + 1.7, 0.055, 16, null, 0, 3),
                keep(Look.dark(Three.basic(Params.of().o("map", Gfx.texRubber).b("transparent", true).b("depthWrite", false).i("side", DSIDE).get()))));
        Three.Material lineMat = keep(Three.basic(Params.of().hex("color", 0xf0f0f0).i("side", DSIDE).get()));
        // 3.5：路邊白線用自己的材質：遠處依距離加寬（手機上至少約 1 個像素）、稍微往柏油的顏色混，不會細到消失或閃爍
        Three.Material edgeMat = keep(Three.basic(Params.of().hex("color", 0xf0f0f0).i("side", DSIDE).get()));
        Three.lineWiden(edgeMat, 0.0024);
        add(latAttr(ribbon(i -> T.hwa[i] - 0.25, i -> T.hwa[i], 0.065, 10, i -> edgeLine(i, 1), 0, 1)), edgeMat);
        add(latAttr(ribbon(i -> -T.hwa[i], i -> -T.hwa[i] + 0.25, 0.065, 10, i -> edgeLine(i, -1), 0, 1)), edgeMat);
        // 3.5：凸起的路緣石（內側斜面、頂面、外側斜面）；4.0.0-alpha.6：入口、彎頂、出口各自的寬度，兩端寬度與高度一起漸變到 0
        Three.Material kerbMat = keep(Look.smear(Surface.kerb(), Look.TAPS));
        double[] kfr = Surface.KERB_FR, ky = Surface.KERB_Y, kfrR = {0, 1 - kfr[2], 1 - kfr[1], 1}, kyR = {ky[3], ky[2], ky[1], ky[0]};
        On kl = i -> T.kbl[i] > 0 || T.kbl[(i + 1) % N] > 0 || T.kbl[(i - 1 + N) % N] > 0, kr = i -> T.kbr[i] > 0 || T.kbr[(i + 1) % N] > 0 || T.kbr[(i - 1 + N) % N] > 0;
        lay(add(ribbonProfile(i -> T.hwa[i], i -> T.hwa[i] + T.kbl[i], kfr, ky, 3, kl, i -> Math.min(1, T.kbl[i])), kerbMat), "kerb");
        lay(add(ribbonProfile(i -> -T.hwa[i] - T.kbr[i], i -> -T.hwa[i], kfrR, kyR, 3, kr, i -> Math.min(1, T.kbr[i])), kerbMat), "kerb");
        // 4.0.0-alpha.8：護牆有材質：永久賽道是三條波浪鋼板的護欄，街道賽是一塊塊的水泥護牆
        Three.Material wallMat = keep(Three.lambert(Params.of().o("map", Barrier.wallTex(Surface.street(def) || th.bld > 0)).i("side", DSIDE).get()));
        lay(add(wallGeo(1), wallMat), "wall");
        lay(add(wallGeo(-1), wallMat), "wall");
        if (Gfx.lv >= 1 && Surface.street(def)) Barrier.fences();
        castle(def);
        pillars();
        lines(lineMat);
        Surface.decals(T, def, def.theme); // 3.5：煞車痕、出彎胎痕、街道補丁、香腸路緣石、彩繪緩衝區、草地磨損
        pit(pitRoad, lineMat);
        Scenery.build(def, th);
        for (Scenery.Post q : Scenery.POSTS) Contact.add(q.x, q.z, .9);
        Contact.build(T);
        Gfx.scene.getFog().setNear(Math.max(500, t.rad * 0.6));
        Gfx.scene.getFog().setFar(t.rad * 2 + 2400);
        List<Three.Geometry> merged = Gfx.mergeChildren(group, m -> layered.contains(m) || !m.isFrustumCulled(), 250);
        geos.addAll(merged);
        Gfx.scene.add(group);
        // 只有高畫質才有即時陰影：Lambert 材質的地面接收陰影
        group.traverse(o -> {
            if (o.isMeshObject() && !o.isInstanced()) o.setReceiveShadow(true);
        });
        Crowd.build(group); // 看台與觀眾：自己的幾個網格，跟著賽道一起釋放（不接收陰影）
        RacingLineView.build(group);
        Mirror.tagTrack(group); // 後照鏡不畫：觀眾與看台、樹、遠山、雲、賽車線（3.3）
        Scenery.applyQuality(Gfx.lv, Gfx.trees);
        Night.built(); // 時段；場景的影子也在這裡畫（看台、樹都已經放好）
    }

    static Three.Texture tex(Three.Texture t) {
        texs.add(t);
        return t;
    }

    /** 地形網格（賽道外框再加 450 m）、壓低到所有路面以下 0.4 m，外圍四片平地（原 trackBuildSteps 的地形部分）。 */
    private static void terrain(Three.Texture texGround) {
        double mg = 450, bx0 = T.bb[0] - mg, bx1 = T.bb[1] + mg, bz0 = T.bb[2] - mg, bz1 = T.bb[3] + mg;
        int nx = (int) Math.ceil((bx1 - bx0) / T.tcell), nz = (int) Math.ceil((bz1 - bz0) / T.tcell);
        float[] pos = new float[(nx + 1) * (nz + 1) * 3], uv = new float[(nx + 1) * (nz + 1) * 2];
        int[] idx = new int[nx * nz * 6];
        int p = 0, q = 0, r = 0;
        for (int a = 0; a <= nz; a++)
            for (int b = 0; b <= nx; b++) {
                double x = bx0 + b * (bx1 - bx0) / nx, z = bz0 + a * (bz1 - bz0) / nz;
                pos[p++] = (float) x;
                pos[p++] = (float) (T.terrainH(x, z) - 0.35);
                pos[p++] = (float) z;
                uv[q++] = (float) (x / 50);
                uv[q++] = (float) (z / 50);
            }
        for (int a = 0; a < nz; a++)
            for (int b = 0; b < nx; b++) {
                int i0 = a * (nx + 1) + b, i1 = i0 + 1, i2 = i0 + nx + 1, i3 = i2 + 1;
                idx[r++] = i0;
                idx[r++] = i2;
                idx[r++] = i1;
                idx[r++] = i1;
                idx[r++] = i2;
                idx[r++] = i3;
            }
        tgX0 = bx0;
        tgZ0 = bz0;
        tgSX = (bx1 - bx0) / nx;
        tgSZ = (bz1 - bz0) / nz;
        tgNX = nx;
        tgNZ = nz;
        tgPos = pos;
        // 壓低：畫出來的地面在每段路面、路緣石與緩衝區下方至少 0.4 m
        TrackData.At tp = new TrackData.At();
        for (int c = 0; c < N * 2; c++) {
            int i = c >> 1;
            boolean tight = Math.abs(T.ks[i]) > 1.0 / 60; // 急彎的外側點距變大：取密一點
            if ((c & 1) != 0 && !tight) continue;
            double sv = c * DS / 2, dl = T.wl[i] + 0.5, dr = T.wr[i] + 0.5;
            int M = (int) Math.ceil((dl + dr) / (tight ? 1.5 : 2.5));
            for (int k = 0; k <= M; k++) {
                double d = -dr + k * (dl + dr) / M;
                T.at(sv, d, tp);
                lower(tp.x, tp.z, T.groundY(sv, d) - 0.4);
            }
        }
        Three.Geometry tg = Three.geometry();
        tg.setAttribute("position", Three.attr(pos, 3));
        tg.setAttribute("uv", Three.attr(uv, 2));
        Three.index(tg, idx, idx.length);
        tg.computeVertexNormals();
        geos.add(tg);
        Three.Material gm = keep(Look.far(Three.lambert(Params.of().o("map", texGround).get())));
        groundMat = gm;
        // 4.0.0-alpha.9：近看的草葉與砂粒（實拍貼圖的明暗細節，乘在每條賽道自己的底色上）
        if (Gfx.lv >= 1 && Assets.has()) {
            boolean sand = "desert".equals(T.def.theme) || "corniche".equals(T.def.theme) || "city".equals(T.def.theme);
            Assets.detail(gm, Assets.tex(sand ? "sand" : "grass", false, true, 2), 50 / (sand ? 2.6 : 3.2), false);
        }
        // 4.0.0-alpha.9：地形分成 8 × 8 塊，鏡頭外的不畫（原本每格都畫整片，佔全部三角形的四成）
        final int C = 8;
        for (int ca = 0; ca < C; ca++)
            for (int cb = 0; cb < C; cb++) {
                int a0 = nz * ca / C, a1 = nz * (ca + 1) / C, b0 = nx * cb / C, b1 = nx * (cb + 1) / C, n = 0;
                if (a1 <= a0 || b1 <= b0) continue;
                int[] part = new int[(a1 - a0) * (b1 - b0) * 6];
                double lo = 1e9, hi = -1e9;
                for (int a = a0; a < a1; a++) {
                    System.arraycopy(idx, (a * nx + b0) * 6, part, n, (b1 - b0) * 6);
                    n += (b1 - b0) * 6;
                }
                for (int a = a0; a <= a1; a++)
                    for (int b = b0; b <= b1; b++) {
                        double y = pos[(a * (nx + 1) + b) * 3 + 1];
                        lo = Math.min(lo, y);
                        hi = Math.max(hi, y);
                    }
                double w = (b1 - b0) * tgSX, h = (a1 - a0) * tgSZ;
                Three.Geometry t = Three.tile(tg, part, bx0 + b0 * tgSX + w / 2, (lo + hi) / 2, bz0 + a0 * tgSZ + h / 2, Math.sqrt(w * w + h * h + (hi - lo) * (hi - lo)) / 2 + 1);
                geos.add(t);
                lay(add(t, gm), "terrain");
            }
        double far = 5000;
        flat(gm, bx0 - far, bx0, bz0 - far, bz1 + far);
        flat(gm, bx1, bx1 + far, bz0 - far, bz1 + far);
        flat(gm, bx0, bx1, bz0 - far, bz0);
        flat(gm, bx0, bx1, bz1, bz1 + far);
    }

    private static void flat(Three.Material gm, double xa, double xb, double za, double zb) {
        Three.Geometry g = Look.on ? Three.planeSeg(xb - xa, zb - za, 14, 14) : Three.plane(xb - xa, zb - za); // 新的畫法：霧在頂點算，要分格
        g.rotateX(-Math.PI / 2);
        Three.Attr u = g.getAttribute("uv");
        for (int i = 0; i < u.getCount(); i++) u.setXY(i, u.getX(i) * (xb - xa) / 50, u.getY(i) * (zb - za) / 50);
        geos.add(g);
        Three.Mesh m = add(g, gm);
        m.setRenderOrder(.7);
        grounds.add(m);
        m.getPosition().set((xa + xb) / 2, T.havg - 0.35, (za + zb) / 2);
    }

    /** 窄街旁的舊城牆（def.narrow[].castle）：砂岩、有城垛，高出路面 8 m，只在沒有別段賽道的地方。 */
    private static void castle(TrackDef def) {
        Three.Texture texCastle = null;
        for (TrackDef.Narrow nr : def.narrow) {
            if (!nr.castle) continue;
            int sd = 1;
            FloatList pos = new FloatList(), uv = new FloatList();
            IntList idx = new IntList();
            int v = 0;
            boolean prev = false;
            for (int i0 = (int) Math.floor(nr.a * N); i0 <= (int) Math.ceil(nr.b * N); i0++) {
                int i = i0 % N;
                double W = sd > 0 ? T.wl[i] : T.wr[i], off = W + 1.1, x = T.px[i] + T.nx[i] * off * sd, z = T.pz[i] + T.nz[i] * off * sd;
                if (T.nrw[i] == 0 || !clearOf(i, x, z, 0.5)) {
                    prev = false;
                    continue;
                }
                double y1 = T.py[i] + 8, y0 = Math.min(T.py[i] - 0.6, meshGroundY(x, z) - 0.4), u = i0 * DS / 9;
                pos.add3(x, y0, z);
                pos.add3(x, y1, z);
                uv.add2(u, 1 - (y1 - y0) / 8);
                uv.add2(u, 1);
                if (prev) {
                    idx.add3(v - 2, v, v - 1);
                    idx.add3(v - 1, v, v + 1);
                }
                v += 2;
                prev = true;
            }
            if (idx.size() == 0) continue;
            if (texCastle == null) texCastle = tex(castleTex());
            add(geo(pos, uv, idx, true), keep(Three.lambert(Params.of().o("map", texCastle).i("side", Three.DOUBLE_SIDE).n("alphaTest", 0.5).get())));
        }
    }

    /** 城牆的貼圖：砂岩雜點、頂部城垛（原 texCastle）。 */
    private static Three.Texture castleTex() {
        Three.Texture t = Gfx.canvasTex(128, 128, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            Gfx.noise(c, w, h, "#c9ae84", 0.16, 2600);
            c.clearRect(0, 0, w, 16);
            c.setFillStyle("#c9ae84");
            for (int x = 0; x < w; x += 32) c.fillRect(x, 0, 18, 16);
            c.setFillStyle("rgba(90,70,45,.35)");
            for (int y = 16; y < h; y += 14) {
                c.fillRect(0, y, w, 1.5);
                for (double x = ((y / 14.0) % 2) * 16; x < w; x += 32) c.fillRect(x, y, 1.5, 14);
            }
        }, false);
        t.setWrapS(Three.REPEAT_WRAPPING);
        return t;
    }

    /** 立體交叉的橋墩。 */
    private static void pillars() {
        Three.Material pm = null;
        for (int i = 0; i < N; i += 6) {
            if (T.br[i] == 0) continue;
            for (int sd = -1; sd <= 1; sd += 2) {
                double off = (sd > 0 ? T.wl[i] : T.wr[i]) - 0.4, x = T.px[i] + T.nx[i] * off * sd, z = T.pz[i] + T.nz[i] * off * sd;
                boolean[] clear = {true};
                T.forNear(x, z, 30, j -> {
                    if (T.br[j] == 0 && JsMath.hypot(x - T.px[j], z - T.pz[j]) < Math.max(T.wl[j], T.wr[j]) + 1.5) {
                        clear[0] = false;
                        return true;
                    }
                    return false;
                });
                if (!clear[0]) continue;
                if (pm == null) pm = keep(Three.lambert(Params.of().hex("color", 0x9aa3ab).get()));
                double h = T.py[i] - meshGroundY(x, z) + 0.65;
                Three.Geometry bg = Three.box(1, h, 1);
                geos.add(bg);
                Three.Mesh b = add(bg, pm);
                b.getPosition().set(x, T.py[i] - 0.6 - h / 2, z);
            }
        }
    }

    /** 實際的起跑線（def.grid 公尺；0 = 就是計時線）。 */
    public static double gridLine() {
        return T != null ? T.def.grid : 0;
    }

    /** 計時線（方格）、起跑線（白）與起跑號誌架。 */
    private static void lines(Three.Material lineMat) {
        double G0 = gridLine();
        TrackData.At p = new TrackData.At();
        if (G0 > 0) {
            Three.Geometry g = Three.plane(T.hwAt(G0) * 2, 0.6);
            g.rotateX(-Math.PI / 2);
            geos.add(g);
            Three.Mesh m = add(g, lineMat);
            T.at(G0, 0, p);
            m.getPosition().set(p.x, p.y + 0.07, p.z);
            m.getRotation().set(-Math.atan(T.gr[p.i]), p.h, 0, "YXZ");
        }
        {
            Three.Geometry g = Three.plane(T.hwa[0] * 2, 2.4);
            g.rotateX(-Math.PI / 2);
            Three.Attr uv = g.getAttribute("uv");
            for (int i = 0; i < uv.getCount(); i++) uv.setXY(i, uv.getX(i) * 7, uv.getY(i) * 1.2);
            geos.add(g);
            Three.Mesh m = add(g, keep(Three.basic(Params.of().o("map", Gfx.texCheck).get())));
            T.at(0, 0, p);
            m.getPosition().set(p.x, p.y + 0.07, p.z);
            m.getRotation().set(-Math.atan(T.gr[p.i]), p.h, 0, "YXZ");
        }
        // 全場每一格的白框與號碼（原 buildGridMarks）
        GridMarks.build(T, G0, HW);
        {
            double gs = G0 + 6, rr = T.pitRel(gs);
            boolean inPitZone = rr > T.pitT && rr < T.pitLen - T.pitT;
            Three.Obj3D grp = Three.group();
            T.at(gs, 0, p);
            grp.getPosition().set(p.x, p.y, p.z);
            grp.getRotation().setY(p.h);
            Three.Material mat = keep(Three.lambert(Params.of().hex("color", 0x1b232c).get()));
            double a = inPitZone ? T.pitSide * (T.pitFront - 0.3) : T.pitSide * (HW + 3), b = -T.pitSide * (HW + 3);
            double g0 = Math.max(a, b), g1 = Math.min(a, b);
            Three.Geometry bg = Three.box(g0 - g1 + 0.6, 1.2, 0.8);
            geos.add(bg);
            Three.Mesh beam = Three.mesh(bg, mat);
            beam.getPosition().set((g0 + g1) / 2, 7.2, 0);
            grp.add(beam);
            TrackData.At q = new TrackData.At();
            T.at(gs, g0, q);
            startPosts[0] = q.x;
            startPosts[1] = q.z;
            T.at(gs, g1, q);
            startPosts[2] = q.x;
            startPosts[3] = q.z;
            for (double x : new double[]{g0, g1}) {
                Three.Geometry pg = Three.box(0.6, 7.8, 0.6);
                geos.add(pg);
                Three.Mesh post = Three.mesh(pg, mat);
                post.getPosition().set(x, 3.9, 0);
                grp.add(post);
            }
            Three.Geometry cg = Three.circle(0.34, 16);
            geos.add(cg);
            for (int k = 0; k < 5; k++) {
                Three.Material lm = keep(Look.glow(Three.basic(Params.of().hex("color", 0x2a0608).get())));
                Three.Mesh l = Three.mesh(cg, lm);
                l.getPosition().set((k - 2) * 1.1, 7.2, -0.42);
                l.getRotation().setY(Math.PI);
                grp.add(l);
                gantryLamps.add(lm);
            }
            group.add(grp);
        }
    }

    /** 起跑號誌架兩根柱子的位置（x、z、x、z）：重播的鏡頭避開。 */
    static final double[] startPosts = new double[4];

    /** 號誌架亮 n 顆紅燈。 */
    public static void lamps(int n) {
        for (int k = 0; k < gantryLamps.size(); k++) gantryLamps.get(k).getColor().setHex(k < n ? 0xff2a2a : 0x2a0608);
    }

    /** 只顯示玩家車隊車位的琥珀色外框。 */
    public static void markTeam(int team) {
        for (int k = 0; k < teamMarks.length; k++) if (teamMarks[k] != null) teamMarks[k].setVisible(k == team);
    }

    private static double pitTT(int i) {
        double r = T.pitRel(i * DS);
        double x = clamp(Math.min(r, T.pitLen - r) / T.pitT, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** 維修道內側的線離賽道邊緣超過這麼多公尺，中間才畫分隔區；更近的地方是可以跨過去的虛線。 */
    private static final double PIT_GORE = 0.35;

    /** 這一點的路邊白線在維修道出入口：畫虛線（每 10 公尺一段），虛線之間是 false。 */
    private static boolean edgeLine(int i, int sd) {
        if (!T.hasPit || sd != T.pitSide) return true;
        double r = T.pitRelTap(i * DS);
        if (r > T.pitLen + T.pitTapOut || lerp(T.hwa[i], T.pitL0, r > 0 && r < T.pitLen ? pitTT(i) : 0) - T.hwa[i] > PIT_GORE) return true;
        return (r + 100) % 10 < 7.5;
    }

    /** 出入口與賽道之間的分隔區：斜線；維修牆的兩端各一個防撞塊。 */
    private static void gore(int sd, Three.Material lineMat) {
        FloatList v = new FloatList();
        IntList ix = new IntList();
        TrackData.At p = new TrackData.At();
        int n = 0;
        for (int end = 0; end < 2; end++) for (double r = 2; r < T.pitT - 2; r += 4) {
            double x = r / T.pitT, g = x * x * (3 - 2 * x);
            double s0 = T.pitA + (end == 0 ? r : T.pitLen - r), a = T.hwAt(s0) + 0.2, b = lerp(T.hwAt(s0), T.pitL0, g) - 0.2;
            if (b - a < 0.5) continue;
            double fw = (end == 0 ? 1 : -1) * (b - a) * 0.8, th = 0.5;
            double[][] q = {{s0, a}, {s0 + th, a}, {s0 + fw, b}, {s0 + fw + th, b}};
            for (double[] c : q) {
                T.at(c[0], sd * c[1], p);
                v.add3(p.x, p.y + 0.062, p.z);
            }
            ix.add3(n, n + 1, n + 2);
            ix.add3(n + 1, n + 3, n + 2);
            n += 4;
        }
        if (n > 0) add(geo(v, null, ix, false), lineMat);
        Three.Geometry nose = Three.box(0.95, 1.25, 1.5), band = Three.box(0.98, 0.28, 1.53);
        geos.add(nose);
        geos.add(band);
        Three.Material red = keep(Three.lambert(Params.of().hex("color", 0xd8372b).get())), white = keep(Three.lambert(Params.of().hex("color", 0xf0f0f0).get()));
        for (int end = 0; end < 2; end++) {
            T.at(T.pitA + (end == 0 ? T.pitT + 0.4 : T.pitLen - T.pitT - 0.4), sd * T.pitPW, p);
            for (int k = 0; k < 2; k++) {
                Three.Mesh m = add(k == 0 ? nose : band, k == 0 ? red : white);
                m.getPosition().set(p.x, p.y + 0.6, p.z);
                m.getRotation().setY(p.h);
            }
        }
    }

    /** 維修區：進出車道、維修牆與圍網、快車道、工作道與車隊車位、車庫。 */
    private static void pit(Three.Material roadMat, Three.Material lineMat) {
        int sd = (int) T.pitSide;
        On on = i -> T.pitRelTap(i * DS) <= T.pitLen + T.pitTapOut, zone = i -> T.pitRel(i * DS) <= T.pitLen;
        On core = i -> {
            double r = T.pitRel(i * DS);
            return r >= T.pitT && r <= T.pitLen - T.pitT;
        };
        Off lin = i -> lerp(T.hwa[i], T.pitL0, pitTT(i)), lout = i -> T.pitEdge(i * DS);
        // 4.0.0-alpha.84：出入口的路面從賽道邊緣開始（以前是切成方形的一條，和賽道中間還隔著緩衝區）
        add(side(sd, i -> core.at(i) ? T.pitL0 : T.hwa[i] - 0.02, lout, 0.045, 8, on, 8), roadMat);
        add(side(sd, i -> T.pitL1, i -> T.pitFront + 0.3, 0.045, 20, core, 0), keep(Three.lambert(Params.of().hex("color", 0x878c92).i("side", Three.DOUBLE_SIDE).get())));
        add(side(sd, i -> lin.at(i) - 0.15, lin, 0.062, 10, i -> zone.at(i) && lin.at(i) - T.hwa[i] > PIT_GORE, 0), lineMat);
        add(side(sd, lout, i -> lout.at(i) + 0.15, 0.062, 10, on, 0), lineMat);
        // 維修牆與圍網
        {
            FloatList wp = new FloatList(), fp = new FloatList(), fu = new FloatList();
            IntList wi = new IntList(), fi = new IntList();
            int n = 0;
            for (double r = T.pitT; r <= T.pitLen - T.pitT; r += DS) {
                int i = ((int) Math.floor(T.wrapS(T.pitA + r) / DS)) % N;
                double bx = T.px[i] + T.nx[i] * sd * T.pitPW, bz = T.pz[i] + T.nz[i] * sd * T.pitPW, ox = T.nx[i] * sd * 0.25, oz = T.nz[i] * sd * 0.25, y = T.py[i];
                wp.add3(bx - ox, y - 0.4, bz - oz);
                wp.add3(bx - ox, y + 1.05, bz - oz);
                wp.add3(bx + ox, y + 1.05, bz + oz);
                wp.add3(bx + ox, y - 0.4, bz + oz);
                fp.add3(bx, y + 1.05, bz);
                fp.add3(bx, y + 3.1, bz);
                fu.add2(r / 1.3, 0);
                fu.add2(r / 1.3, 1.6);
                if (n > 0) {
                    int v = n * 4;
                    for (int k = 0; k < 3; k++) {
                        wi.add3(v - 4 + k, v + k, v - 3 + k);
                        wi.add3(v - 3 + k, v + k, v + 1 + k);
                    }
                    int f = n * 2;
                    fi.add3(f - 2, f, f - 1);
                    fi.add3(f - 1, f, f + 1);
                }
                n++;
            }
            add(geo(wp, null, wi, true), keep(Three.lambert(Params.of().hex("color", Look.on ? 0x8b8d8c : 0xc6cace).i("side", Three.DOUBLE_SIDE).get())));
            add(geo(fp, fu, fi, false), keep(Look.thin(Three.basic(Params.of().o("map", Gfx.texFence).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get()))));
        }
        gore(sd, lineMat);
        // 限速區兩端的線
        mark(T.pitA + T.pitT, (T.pitL0 + T.pitL1) / 2, T.pitL1 - T.pitL0, 0.45, lineMat, 0.075);
        mark(T.pitA + T.pitLen - T.pitT, (T.pitL0 + T.pitL1) / 2, T.pitL1 - T.pitL0, 0.45, lineMat, 0.075);
        // 車隊車位與維修牆上的指揮台
        double bw = Math.max(1.6, T.pitFront - T.pitL1 - 0.7);
        Three.Material dark = keep(Three.lambert(Params.of().hex("color", 0x2b323a).get()));
        Three.Color amberC = Three.color(0xf2b33d).convertSRGBToLinear();
        teamMarks = new Three.Material[Team.ALL.length];
        TrackData.At p = new TrackData.At();
        for (int k = 0; k < T.pitBoxes.length; k++) {
            double bs = T.pitBoxes[k];
            Team tm0 = Team.ALL[k];
            Three.Material tm = keep(Three.basic(Params.of().o("color", Three.color(tm0.base).convertSRGBToLinear()).get()));
            mark(bs + 5, T.pitMid, bw, 0.16, lineMat, 0.075);
            mark(bs - 5, T.pitMid, bw, 0.16, lineMat, 0.075);
            mark(bs, T.pitMid - bw / 2, 0.16, 10, lineMat, 0.075);
            mark(bs, T.pitMid + bw / 2, 0.16, 10, lineMat, 0.075);
            mark(bs + 5.5, T.pitMid, bw, 0.7, tm, 0.075);
            Three.Material am = keep(Three.basic(Params.of().o("color", amberC).get()));
            teamMarks[k] = am;
            mark(bs + 4.7, T.pitMid, bw - 0.4, 0.3, am, 0.08);
            mark(bs - 4.7, T.pitMid, bw - 0.4, 0.3, am, 0.08);
            mark(bs, T.pitMid - bw / 2 + 0.35, 0.3, 9.1, am, 0.08);
            mark(bs, T.pitMid + bw / 2 - 0.35, 0.3, 9.1, am, 0.08);
            T.at(bs, sd * T.pitPW, p);
            Three.Obj3D grp = Three.group();
            grp.getPosition().set(p.x, p.y, p.z);
            grp.getRotation().setY(p.h + Math.PI / 2);
            Three.Geometry rg = Three.box(4.4, 0.1, 1.7), dg = Three.box(3.8, 0.5, 0.6), pg = Three.box(0.1, 1.9, 0.1);
            geos.add(rg);
            geos.add(dg);
            geos.add(pg);
            Three.Mesh roof = Three.mesh(rg, keep(Three.lambert(Params.of().o("color", Three.color(tm0.base).convertSRGBToLinear()).get())));
            roof.getPosition().setY(2.9);
            grp.add(roof);
            Three.Mesh desk = Three.mesh(dg, dark);
            desk.getPosition().setY(1.3);
            grp.add(desk);
            for (int x = -2; x <= 2; x += 4) {
                Three.Mesh po = Three.mesh(pg, dark);
                po.getPosition().set(x, 1.95, 0);
                grp.add(po);
            }
            group.add(grp);
        }
        // 車庫：每段 12 m 一間，車隊的車庫在自己車位正後方
        {
            Three.Material wallM = keep(Three.lambert(Params.of().hex("color", Look.on ? 0x9b9d9e : 0xcfd4d9).get())), roofM = keep(Three.lambert(Params.of().hex("color", 0x59626c).get()));
            // 3.3：原本每間是一個 6 面各自材質的盒子（每間 6 次繪製，後照鏡看後方時特別多）；改成單一材質的牆盒，
            // 屋頂和門面各貼一片略為外移的平面，整排車庫的牆、屋頂、同車隊的門面都能合併成少數幾次繪製
            double hd = T.pitDep / 2 + 0.02;
            Three.Geometry gb = Three.box(12.05, 9, T.pitDep), pl = Three.box(12.05, 5, T.pitDep);
            Three.Geometry gr = Three.plane(12.05, T.pitDep), gf = Three.plane(12.05, 9);
            gr.rotateX(-Math.PI / 2);
            gr.translate(0, 4.52, 0);
            if (sd > 0) gf.rotateY(Math.PI); // 門面朝盒子的 -z（原本的第 5 面），否則朝 +z（第 4 面）
            gf.translate(0, 0, sd > 0 ? -hd : hd);
            geos.add(gb);
            geos.add(pl);
            geos.add(gr);
            geos.add(gf);
            java.util.HashMap<String, Three.Material> fm = new java.util.HashMap<>();
            for (int m = -11; m <= 8; m++) {
                double r = 208 + 12 * m;
                if (r < T.pitT + 8 || r > T.pitLen - T.pitT - 8) continue;
                Team t = (m <= 0 && m % 2 == 0 && -m / 2 < Team.ALL.length) ? Team.ALL[-m / 2] : null;
                String key = t != null ? t.code : "n";
                T.at(T.pitA + r, sd * (T.pitFront + 0.35 + T.pitDep / 2), p);
                Three.Material faceM = fm.get(key);
                if (faceM == null) {
                    faceM = keep(Three.lambert(Params.of().o("map", Gfx.garageTex(t)).get()));
                    Look.glassBand(faceM, .672, .885);
                    fm.put(key, faceM);
                }
                Three.Geometry[] gs = {gb, gr, gf};
                Three.Material[] ms = {wallM, roofM, faceM};
                for (int j = 0; j < 3; j++) {
                    Three.Mesh b = Three.mesh(gs[j], ms[j]);
                    b.getPosition().set(p.x, p.y + 4.5, p.z);
                    b.getRotation().set(0, p.h + Math.PI / 2, -Math.atan(T.gr[p.i]), "YXZ");
                    group.add(b);
                }
                Three.Mesh q = Three.mesh(pl, dark);
                q.getPosition().set(p.x, p.y - 2.5, p.z);
                q.getRotation().setY(p.h + Math.PI / 2);
                group.add(q);
            }
        }
    }

    /** 維修道那一側的帶子（side 為負時左右對調）。 */
    private static Three.Geometry side(int sd, Off fa, Off fb, double yo, double uLen, On filter, double vs) {
        if (sd > 0) return ribbon(fa, fb, yo, uLen, filter, vs, 1);
        return ribbon(i -> -fb.at(i), i -> -fa.at(i), yo, uLen, filter, vs, 1);
    }

    /** 地上一塊平的標記（s0、離中心 lat、橫寬 across、縱長 along）。 */
    private static void mark(double s0, double lat, double across, double along, Three.Material mat, double yo) {
        TrackData.At p = T.at(s0, T.pitSide * lat, new TrackData.At());
        Three.Geometry g = Three.plane(across, along);
        g.rotateX(-Math.PI / 2);
        geos.add(g);
        Three.Mesh m = add(g, mat);
        m.getPosition().set(p.x, p.y + yo, p.z);
        m.getRotation().set(-Math.atan(T.gr[p.i]), p.h, 0, "YXZ");
    }
}
