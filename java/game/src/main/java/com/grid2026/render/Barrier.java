package com.grid2026.render;

import com.grid2026.bridge.Assets;
import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.track.TrackDef;
import com.grid2026.util.FloatList;
import com.grid2026.util.IntList;
import com.grid2026.util.Rng;

import static com.grid2026.render.TrackScene.DS;
import static com.grid2026.render.TrackScene.N;
import static com.grid2026.render.TrackScene.T;
import static com.grid2026.render.TrackScene.bankY;

/**
 * 賽道邊的護欄、看板、防撞墊與圍網（4.0.0-alpha.8）；貼圖全部用程式畫，品牌都是虛構的。
 */
final class Barrier {
    private Barrier() {
    }

    private static Three.Texture armco, concrete, block, ads, mesh;

    /** 護牆貼圖（橫向 4 m、直向 1.1 m）：street = 水泥護牆，否則三條波浪鋼板的護欄。 */
    static Three.Texture wallTex(boolean street) {
        if (street && Assets.has()) return Assets.tex("wall", true, true, Gfx.maxAniso); // 4.0.0-alpha.9：實拍的水泥板
        if (street ? concrete != null : armco != null) return street ? concrete : armco;
        Three.Texture t = Gfx.canvasTex(256, 128, (c, w, h) -> {
            double[] st = {street ? 311 : 733};
            if (street) {
                c.setFillStyle("#a9acab");
                c.fillRect(0, 0, w, h);
                for (int i = 0; i < 900; i++) speck(c, st, w, h, .10);
                for (int i = 0; i < 26; i++) { // 往下流的水漬
                    c.setFillStyle("rgba(40,42,44," + (.03 + .07 * Rng.next(st, 0)) + ")");
                    double x = Rng.next(st, 0) * w;
                    c.fillRect(x, Rng.next(st, 0) * 30, 2 + Rng.next(st, 0) * 6, h);
                }
                c.setFillStyle("rgba(255,255,255,.30)");
                c.fillRect(0, 0, w, 6);
                c.setFillStyle("rgba(20,22,24,.55)"); // 每塊之間的接縫、吊掛孔、輪胎擦痕
                c.fillRect(0, 0, 3, h);
                c.fillRect(w * .30, h * .30, 7, 7);
                c.fillRect(w * .70, h * .30, 7, 7);
                c.setFillStyle("rgba(18,18,18,.16)");
                for (int i = 0; i < 7; i++) c.fillRect(Rng.next(st, 0) * w, h * (.55 + .3 * Rng.next(st, 0)), 30 + Rng.next(st, 0) * 70, 2);
            } else {
                c.setFillStyle("#23272b");
                c.fillRect(0, 0, w, h);
                double rh = h / 3.0;
                for (int r = 0; r < 3; r++)
                    for (int y = 0; y < (int) rh - 3; y++) { // 波浪鋼板：上下兩個凸起
                        double p = y / (rh - 3), s = .5 - .5 * Math.cos(p * Math.PI * 4), k = .50 + .42 * s - .16 * p;
                        int g = (int) (205 * k);
                        c.setFillStyle("rgb(" + g + "," + (g + 3) + "," + (g + 7) + ")");
                        c.fillRect(0, r * rh + y, w, 1);
                    }
                for (int i = 0; i < 300; i++) speck(c, st, w, h, .10);
                c.setFillStyle("rgba(20,22,25,.55)"); // 立柱的位置：接縫與螺栓
                c.fillRect(0, 0, 3, h);
                c.fillRect(w / 2.0, 0, 2, h);
                c.setFillStyle("#e2e6ea");
                for (int r = 0; r < 3; r++) for (int k = 0; k < 2; k++) c.fillRect(k * w / 2.0 + 7, r * rh + rh * .42, 4, 4);
            }
            // 牆腳（也是地面以下沿用的顏色）
            c.setFillStyle(street ? "#77797a" : "#2a2d2f");
            c.fillRect(0, h - 5, w, 5);
        }, false);
        t.setWrapS(Three.REPEAT_WRAPPING);
        Gfx.keep(t);
        if (street) concrete = t;
        else armco = t;
        return t;
    }

    private static void speck(Canvas2D.Ctx c, double[] st, int w, int h, double a) {
        c.setFillStyle(Rng.next(st, 0) < .5 ? "rgba(0,0,0," + a + ")" : "rgba(255,255,255," + a + ")");
        c.fillRect(Rng.next(st, 0) * w, Rng.next(st, 0) * h, 1 + Rng.next(st, 0) * 2, 1 + Rng.next(st, 0) * 2);
    }

    /** 防撞墊貼圖（一塊一張，顏色由每一塊決定）：上下兩條綁帶、邊緣的陰影與擦痕。 */
    static Three.Texture blockTex() {
        if (block != null) return block;
        block = Gfx.canvasTex(128, 64, (c, w, h) -> {
            double[] st = {157};
            c.setFillStyle("#f4f4f4");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("rgba(0,0,0,.14)");
            c.fillRect(0, h * .55, w, h * .45);
            c.setFillStyle("rgba(0,0,0,.62)");
            c.fillRect(0, 0, 3, h);
            c.fillRect(w - 3, 0, 3, h);
            c.fillRect(0, h - 4, w, 4);
            c.setFillStyle("rgba(25,27,30,.72)");
            c.fillRect(0, h * .24, w, 5);
            c.fillRect(0, h * .66, w, 5);
            c.setFillStyle("rgba(255,255,255,.75)");
            c.fillRect(0, 0, w, 3);
            c.setFillStyle("rgba(20,20,20,.22)");
            for (int i = 0; i < 9; i++) c.fillRect(Rng.next(st, 0) * w, h * (.3 + .6 * Rng.next(st, 0)), 10 + Rng.next(st, 0) * 34, 1.5);
        }, false);
        Gfx.keep(block);
        return block;
    }

    // ================= 看板 =================
    /** 虛構品牌：文字、底色、字色、圖案（0 素色、1 斜紋、2 左邊圓標、3 上下色條）。 */
    private static final String[][] AD = {{"GRID 2026", "#0f1720", "#f2b33d", "3"}, {"HALDEN WORKS", "#1f5a3d", "#e2bf66", "2"}, {"KESTREL DYNAMICS", "#4b3596", "#f0ebfa", "1"}, {"ONDINE RACING", "#b51f5e", "#ffffff", "2"},
            {"VARGA", "#b9d531", "#1c2024", "1"}, {"TESSARO GP", "#8b6a48", "#f6f0e4", "3"}, {"NORDVIK FUEL", "#eef1f4", "#c8262c", "1"}, {"ARCLINE", "#1e6fd9", "#ffffff", "2"},
            {"LUMEO", "#f2f3f5", "#14181d", "2"}, {"PORTA AIR", "#0b3b5c", "#ffffff", "1"}, {"SOLENNE", "#e9762b", "#ffffff", "3"}, {"BRIGHTWELL TYRES", "#16181b", "#ffd21f", "3"},
            {"MERIDIAN BANK", "#12402f", "#ffffff", "0"}, {"CASTA COFFEE", "#5b2a1c", "#f4dcc0", "2"}, {"VOLTA ENERGY", "#101418", "#35d07f", "1"}};
    private static final int ROWS = 16;

    private static Three.Texture adTex() {
        if (ads != null) return ads;
        ads = Gfx.canvasTex(1024, 1024, (c, w, h) -> {
            c.setFillStyle("#23272b"); // 最後一列：看板背面
            c.fillRect(0, 0, w, h);
            int rh = h / ROWS;
            for (int k = 0; k < AD.length; k++) {
                String[] a = AD[k];
                int y = k * rh;
                c.save();
                c.beginPath();
                c.rect(0, y, w, rh);
                c.clip();
                c.setFillStyle(a[1]);
                c.fillRect(0, y, w, rh);
                c.setFillStyle(a[2]);
                if ("1".equals(a[3])) {
                    c.setGlobalAlpha(.85);
                    for (int s = 0; s < 2; s++)
                        for (int q = 0; q < 3; q++) {
                            double x = s == 0 ? 24 + q * 34 : w - 130 + q * 34;
                            c.beginPath();
                            c.moveTo(x + 24, y);
                            c.lineTo(x + 40, y);
                            c.lineTo(x + 16, y + rh);
                            c.lineTo(x, y + rh);
                            c.closePath();
                            c.fill();
                        }
                    c.setGlobalAlpha(1);
                } else if ("3".equals(a[3])) {
                    c.fillRect(0, y, w, 5);
                    c.fillRect(0, y + rh - 5, w, 5);
                }
                c.setFont("800 " + (a[0].length() > 13 ? 38 : 50) + "px \"Saira Condensed\",Arial Narrow,sans-serif");
                c.setTextAlign("center");
                c.setTextBaseline("middle");
                for (int s = 0; s < 2; s++) {
                    double x = w * (.27 + .46 * s);
                    c.fillText(a[0], x, y + rh / 2.0 + 3);
                    if ("2".equals(a[3])) {
                        c.beginPath();
                        c.arc(x - (a[0].length() * 13 + 38), y + rh / 2.0, 15, 0, Math.PI * 2);
                        c.fill();
                    }
                }
                c.restore();
            }
        }, false);
        Gfx.keep(ads);
        return ads;
    }

    /** 直道護牆上的看板：一整條網格，跟著護牆的方向與坡度，同一個品牌連續放好幾面。 */
    static void boards(TrackDef def) {
        FloatList pos = new FloatList(8192), uv = new FloatList(8192);
        IntList idx = new IntList(8192);
        double y0 = 1.14, y1 = 2.34, off = .28;
        int step = 5;
        for (int i = 0; i + step <= N; i += step) {
            if (T.br[i] != 0 || Math.abs(T.ks[i]) > 1.0 / 500) continue;
            for (int sd = 1; sd >= -1; sd -= 2) {
                double r = T.pitRel(i * DS);
                if (sd == T.pitSide && (r < T.pitLen + 40 || r > T.tl - 40)) continue;
                double[] W = sd > 0 ? T.wl : T.wr;
                if (W[i] < def.wall - 1.5) continue;
                int brand = (int) (((i / step / 4) * 7L + (sd > 0 ? 0 : 4)) % AD.length);
                double va = 1 - (brand + 1.0) / ROWS + .002, vb = 1 - brand / (double) ROWS - .002, dark = .5 / ROWS;
                int b = pos.size() / 3;
                for (int k = 0; k <= step; k++) {
                    int j = (i + k) % N;
                    // 兩端各縮 0.1 m，看得出是一面一面的
                    double in = k == 0 ? .1 : k == step ? -.1 : 0;
                    double f = k / (double) step, u = sd > 0 ? f : 1 - f;
                    for (int s = 0; s < 2; s++) { // 正面與背面
                        double d = sd * (W[j] + off + s * .12), x = T.px[j] + T.nx[j] * d + T.tx[j] * in, z = T.pz[j] + T.nz[j] * d + T.tz[j] * in, y = T.py[j] + bankY(T.bk[j], d);
                        pos.add3(x, y + y0, z);
                        pos.add3(x, y + y1, z);
                        uv.add2(u, s == 0 ? va : dark);
                        uv.add2(u, s == 0 ? vb : dark);
                    }
                    if (k == 0) continue;
                    int q = b + (k - 1) * 4;
                    for (int s = 0; s < 2; s++) {
                        int a0 = q + s * 2;
                        if ((sd > 0) == (s == 0)) {
                            idx.add3(a0, a0 + 1, a0 + 4);
                            idx.add3(a0 + 4, a0 + 1, a0 + 5);
                        } else {
                            idx.add3(a0, a0 + 4, a0 + 1);
                            idx.add3(a0 + 4, a0 + 5, a0 + 1);
                        }
                    }
                }
                int m = (i + step / 2) % N;
                double d = sd * (W[m] + off);
                Scenery.POSTS.add(new Scenery.Post(T.px[m] + T.nx[m] * d, T.pz[m] + T.nz[m] * d, "ad"));
            }
        }
        if (idx.size() == 0) return;
        Three.Mesh m = TrackScene.add(TrackScene.geo(pos, uv, idx, true), TrackScene.keep(Look.back(Three.lambert(Params.of().o("map", adTex()).i("side", Three.DOUBLE_SIDE).get()), false)));
        Three.userData(m, "q", 1);
    }

    // ================= 圍網 =================
    /** 圍網貼圖（一格 2.5 m）：細的鋼索網、上下橫索，左緣一根立柱。 */
    private static Three.Texture meshTex() {
        if (mesh != null) return mesh;
        mesh = Gfx.canvasTex(256, 256, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            c.setStrokeStyle("rgba(178,184,190,.42)");
            c.setLineWidth(1);
            for (int k = 0; k < w; k += 10) {
                c.beginPath();
                c.moveTo(k + .5, 0);
                c.lineTo(k + .5, h);
                c.moveTo(0, k + .5);
                c.lineTo(w, k + .5);
                c.stroke();
            }
            c.setFillStyle("rgba(150,157,164,.9)");
            for (int k = 0; k < 4; k++) c.fillRect(0, 2 + k * (h - 5) / 3.0, w, 2);
            c.setFillStyle("#7c848c");
            c.fillRect(0, 0, 8, h);
            c.setFillStyle("#a8afb6");
            c.fillRect(2, 0, 2, h);
        }, true);
        Gfx.keep(mesh);
        return mesh;
    }

    /** 街道賽護牆上方的防護圍網（維修區那一側的維修道旁沒有；橋上沒有）。 */
    static void fences() {
        FloatList pos = new FloatList(8192), uv = new FloatList(8192);
        IntList idx = new IntList(8192);
        for (int sd = 1; sd >= -1; sd -= 2) {
            double[] W = sd > 0 ? T.wl : T.wr;
            double len = 0, lx = 0, lz = 0;
            boolean run = false;
            for (int c = 0; c <= N; c++) {
                int i = c % N;
                double r = T.pitRel(i * DS);
                if (T.br[i] != 0 || T.hasPit && sd == T.pitSide && (r < T.pitLen + 20 || r > T.tl - 20)) {
                    run = false;
                    continue;
                }
                double d = sd * (W[i] + .48), x = T.px[i] + T.nx[i] * d, z = T.pz[i] + T.nz[i] * d, y = T.py[i] + bankY(T.bk[i], d);
                if (run) len += Math.hypot(x - lx, z - lz);
                lx = x;
                lz = z;
                int v = pos.size() / 3;
                pos.add3(x, y + 1.05, z);
                pos.add3(x, y + 3.55, z);
                uv.add2(len / 2.5, 0);
                uv.add2(len / 2.5, 1);
                if (run) {
                    idx.add3(v - 2, v, v - 1);
                    idx.add3(v - 1, v, v + 1);
                }
                run = true;
            }
        }
        if (idx.size() == 0) return;
        Three.Mesh m = TrackScene.add(TrackScene.geo(pos, uv, idx, false),
                TrackScene.keep(Look.thin(Three.basic(Params.of().o("map", meshTex()).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get()))));
        Three.userData(m, "q", 1);
        Mirror.mark(m);
    }
}
