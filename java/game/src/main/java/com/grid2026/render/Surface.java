package com.grid2026.render;

import com.grid2026.ai.RacingLine;
import com.grid2026.bridge.Assets;
import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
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
 * 賽道路面的材質與貼花（3.5）。貼圖全部在這裡用程式產生（可無縫重複的雜訊），不從外部載入。
 *
 * <ul>
 *   <li>柏油：高畫質是 MeshStandardMaterial（粗糙度、細微的法線凹凸）；低／中畫質是 Lambert（r128 的 Lambert 逐頂點打光，
 *       手機上比逐像素的 Standard 省很多，中畫質的 FPS 才能維持在 3.4.0 的 10% 以內）。底圖是碎石顆粒（近看），
 *       路面每個頂點再乘上大約 130 公尺一次的大片色差（遠看），不會看出重複的花紋；mipmap 與異向過濾開到裝置上限。
 *       每條賽道的柏油色調略有不同；街道賽另外有補丁、接縫與人孔蓋。</li>
 *   <li>貼花（依賽車線與速度曲線產生）：重煞車區前的煞車痕、彎道出口的胎痕；疊在路面上，高度與膠痕、白線錯開，不會閃爍。</li>
 *   <li>路緣石：凸起（內側斜面、頂面、外側斜面）；高速彎內側加香腸路緣石（只有外觀與震動）。</li>
 *   <li>緩衝區：現代賽道彎道外側的藍紅彩繪柏油；碎石區用卵石顆粒的貼圖（高畫質有法線）；草地靠近賽道的地方有磨損。</li>
 * </ul>
 * 畫質：低 = Lambert、256 貼圖、沒有煞車痕；中 = Lambert、512 貼圖、有煞車痕與胎痕；高 = Standard、1024 柏油、柏油與碎石有法線、街道補丁較多。
 */
final class Surface {
    private Surface() {
    }

    /** 共用貼圖（依畫質產生一次，換賽道時不釋放）。 */
    private static final Map<String, Three.Texture> TEX = new HashMap<>();

    private static Three.Texture keepTex(String k, Three.Texture t) {
        TEX.put(k, t);
        Gfx.keep(t);
        return t;
    }

    // ================= 雜訊 =================
    /** 可無縫重複的值雜訊：n×n 的格點，(x, y) 以格點為單位。 */
    private static double vn(double[] L, int n, double x, double y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        int a = ((x0 % n) + n) % n, b = ((y0 % n) + n) % n, a1 = (a + 1) % n, b1 = (b + 1) % n;
        double v00 = L[b * n + a], v10 = L[b * n + a1], v01 = L[b1 * n + a], v11 = L[b1 * n + a1];
        return (v00 + (v10 - v00) * fx) + ((v01 + (v11 - v01) * fx) - (v00 + (v10 - v00) * fx)) * fy;
    }

    private static double[] lattice(double[] st, int n) {
        double[] L = new double[n * n];
        for (int i = 0; i < L.length; i++) L[i] = Rng.next(st, 0);
        return L;
    }

    private static int cl(double v) {
        return v < 0 ? 0 : v > 255 ? 255 : (int) v;
    }

    /** RGBA 位元組做成可重複的貼圖（color = sRGB 顏色貼圖；否則是法線等資料貼圖）。 */
    private static Three.Texture fromBytes(byte[] px, int w, int h, boolean color) {
        Dom.El c = Canvas2D.canvas(w, h);
        Canvas2D.putRgba(c, px, w, h);
        Three.Texture t = Three.canvasTexture(c);
        if (color) t.setEncoding(Three.SRGB_ENCODING);
        t.setAnisotropy(Gfx.maxAniso);
        t.setWrapS(Three.REPEAT_WRAPPING);
        t.setWrapT(Three.REPEAT_WRAPPING);
        return t;
    }

    /** 高度圖算出法線貼圖（k = 凹凸強度）。 */
    private static Three.Texture normalFrom(double[] hgt, int R, double k) {
        byte[] px = new byte[R * R * 4];
        for (int y = 0; y < R; y++)
            for (int x = 0; x < R; x++) {
                double dx = (hgt[y * R + (x + R - 1) % R] - hgt[y * R + (x + 1) % R]) * k, dy = (hgt[((y + R - 1) % R) * R + x] - hgt[((y + 1) % R) * R + x]) * k;
                double l = Math.sqrt(dx * dx + dy * dy + 1);
                int o = (y * R + x) * 4;
                px[o] = (byte) cl(128 + 127 * dx / l);
                px[o + 1] = (byte) cl(128 + 127 * dy / l);
                px[o + 2] = (byte) cl(128 + 127 / l);
                px[o + 3] = (byte) 255;
            }
        return fromBytes(px, R, R, false);
    }

    // ================= 柏油 =================
    private static int asphRes() {
        return Gfx.lv >= 2 ? 1024 : Gfx.lv >= 1 ? 512 : 256;
    }

    /**
     * 柏油底圖（碎石顆粒、亮石與暗坑）與它的高度（做法線用）。石子的大小用實際尺寸（貼圖 8 m 一次，石子半徑約 1–3 cm），
     * 所以 256／512／1024 三種解析度看起來的顆粒感一樣，不會在 mipmap 裡糊掉。
     */
    private static void asphalt(int R) {
        if (TEX.containsKey("asph" + R) && (Gfx.lv < 2 || TEX.containsKey("asphN" + R))) return;
        double[] st = {3511};
        int n1 = Math.max(8, R / 8), n2 = Math.max(4, R / 32);
        double[] L1 = lattice(st, n1), L2 = lattice(st, n2);
        double[] val = new double[R * R], hgt = new double[R * R];
        for (int y = 0; y < R; y++)
            for (int x = 0; x < R; x++) {
                double g = 0.55 * vn(L1, n1, x * n1 / (double) R, y * n1 / (double) R) + 0.3 * vn(L2, n2, x * n2 / (double) R, y * n2 / (double) R) + 0.15 * Rng.next(st, 0);
                val[y * R + x] = 0.74 + 0.5 * g;
                hgt[y * R + x] = g * 0.5;
            }
        // 石子：半徑 1–3 cm（512 像素 = 8 m → 1 像素 1.6 cm）
        double sc = R / 512.0;
        int stones = (int) (R * R * 0.05 / (sc * sc * 3.2));
        for (int k = 0; k < stones; k++) {
            double cx = Rng.next(st, 0) * R, cy = Rng.next(st, 0) * R, rad = Math.max(0.55, sc * (0.28 + 0.42 * Rng.next(st, 0))); // 4.0.0-alpha.8：真實柏油的骨材約 0.5–1 cm，原本放大到像鵝卵石
            boolean bright = Rng.next(st, 0) < 0.62;
            double v = bright ? 1.08 + 0.26 * Rng.next(st, 0) : 0.66 + 0.16 * Rng.next(st, 0), hb = bright ? 0.5 : -0.4;
            int r0 = (int) Math.ceil(rad);
            for (int dy = -r0; dy <= r0; dy++)
                for (int dx = -r0; dx <= r0; dx++) {
                    double d = Math.sqrt(dx * dx + dy * dy) / rad;
                    if (d > 1) continue;
                    int px = (((int) cx + dx) % R + R) % R, py = (((int) cy + dy) % R + R) % R, o = py * R + px;
                    double a = d < 0.6 ? 1 : (1 - d) / 0.4; // 邊緣柔一點
                    val[o] += (v - val[o]) * a;
                    hgt[o] += (hb - hgt[o]) * a;
                }
        }
        byte[] px = new byte[R * R * 4];
        for (int i = 0; i < R * R; i++) {
            double v = val[i];
            px[i * 4] = (byte) cl(60 * v);
            px[i * 4 + 1] = (byte) cl(63 * v);
            px[i * 4 + 2] = (byte) cl(67 * v);
            px[i * 4 + 3] = (byte) 255;
        }
        keepTex("asph" + R, fromBytes(px, R, R, true));
        if (Gfx.lv >= 2) keepTex("asphN" + R, normalFrom(hgt, R, 2.0)); // 法線只有高畫質用
    }

    private static double[] mA, mB, mC;

    /**
     * 大片色差（遠看的深淺斑塊，約 130 m、55 m、20 m 三層）：寫進路面每個頂點的顏色（0.78–1.22 倍），
     * 不必在像素著色器多取一次貼圖（手機上省效能），遠處也看不出底圖重複的花紋。
     */
    static Three.Geometry macroColors(Three.Geometry g, TrackDef def, double tl) {
        if (mA == null) {
            double[] st = {907};
            mA = lattice(st, 64);
            mB = lattice(st, 64);
            mC = lattice(st, 64);
        }
        Three.Attr p = g.getAttribute("position");
        int n = p.getCount();
        float[] col = new float[n * 3];
        double[][] sec = resurfaced(def, tl);
        Three.Attr uv = g.getAttribute("uv");
        for (int v = 0; v < n; v++) {
            double x = p.getX(v), z = p.getZ(v);
            double m = 0.5 * vn(mA, 64, x / 130, z / 130) + 0.32 * vn(mB, 64, x / 55 + 17, z / 55 + 5) + 0.18 * vn(mC, 64, x / 20 + 3, z / 20 + 41);
            double s = uv.getX(v) * 8, age = 1; // u 每 8 公尺一次
            for (double[] q : sec) if (s >= q[0] && s < q[1]) age = q[2];
            float k = (float) ((0.78 + 0.44 * m) * age);
            col[v * 3] = k;
            col[v * 3 + 1] = k;
            col[v * 3 + 2] = k;
        }
        g.setAttribute("color", Three.attr(col, 3));
        return g;
    }

    /**
     * 4.0.0-alpha.14：重鋪過的路段 {起點, 終點, 亮度倍數}：新柏油較黑、舊的較灰白。每條賽道固定；街道賽多一點、短一點。
     * 只改顏色，抓地力不變。
     */
    static double[][] resurfaced(TrackDef def, double tl) {
        double[] st = {(def.id.hashCode() ^ 0x2f5b) & 0x7fffffff};
        boolean street = street(def);
        List<double[]> L = new ArrayList<>();
        double s = 60 + Rng.next(st, 0) * 200;
        while (s < tl - 60) {
            double len = street ? 50 + Rng.next(st, 0) * 170 : 120 + Rng.next(st, 0) * 380, e = Math.min(s + len, tl - 30);
            L.add(new double[] {s, e, Rng.next(st, 0) < .62 ? .70 + Rng.next(st, 0) * .12 : 1.13 + Rng.next(st, 0) * .10});
            s = e + (street ? 60 + Rng.next(st, 0) * 260 : 250 + Rng.next(st, 0) * 700);
        }
        return L.toArray(new double[0][]);
    }

    /** 每條賽道的柏油色調：依代號略亮略暗、略冷略暖；街道賽偏灰暗。 */
    private static int tint(TrackDef def) {
        int h = 0;
        for (int i = 0; i < def.id.length(); i++) h = h * 31 + def.id.charAt(i);
        double b = 0.94 + ((h & 0xff) / 255.0) * 0.12, w = (((h >> 8) & 0xff) / 255.0 - 0.5) * 0.06;
        if (street(def)) b *= 0.92;
        if (Gfx.lv >= 2) b *= 0.8; // Standard 材質在同樣的燈光下比 Lambert 亮，壓暗一點讓柏油的深淺與以前接近
        return (cl(255 * b * (1 + w)) << 16) | (cl(255 * b) << 8) | cl(255 * b * (1 - w));
    }

    static boolean street(TrackDef def) {
        String id = def.id;
        return "mc-1929".equals(id) || "az-2016".equals(id) || "sg-2008".equals(id) || "sa-2021".equals(id);
    }

    /** 路面材質（vtx = 用頂點顏色的大片色差：主賽道是 true，維修道沒有頂點顏色是 false）。 */
    static Three.Material road(TrackDef def, boolean vtx) {
        int R = asphRes();
        // 4.0.0-alpha.9：實拍的柏油（貼圖 2.7 m 一次，法線由它的高度圖算出）；沒有素材時用程式產生的碎石顆粒
        boolean photo = Assets.has();
        Three.Texture map, nor = null;
        if (photo) {
            map = Assets.tex("road", true, true, Gfx.maxAniso);
            Three.repeat(map, 3, 3);
            if (Gfx.lv >= 2) nor = Assets.tex("roadN", false, true, Gfx.maxAniso);
        } else {
            asphalt(R);
            map = TEX.get("asph" + R);
            nor = TEX.get("asphN" + R);
        }
        Three.Material m;
        // 低／中畫質：Lambert（逐頂點打光，手機上最省）＋碎石顆粒底圖＋大片色差；高畫質：Standard（逐像素、粗糙度、法線）
        if (Gfx.lv < 2) m = Three.lambert(Params.of().o("map", map).i("color", tint(def)).b("vertexColors", vtx).i("side", Three.DOUBLE_SIDE).get());
        else m = Three.standard(Params.of().o("map", map).o("normalMap", nor).o("normalScale", Look.on ? Three.vec2(0.36, 0.36) : Three.vec2(0.55, 0.55)).n("roughness", 0.92)
                .n("metalness", 0).i("color", tint(def)).b("vertexColors", vtx).i("side", Three.DOUBLE_SIDE).get());
        return m;
    }

    /** 一團煙的貼圖（4.0.0-alpha.38）：紅 = 濃度（邊緣不規則的雲狀），綠 = 明暗的細節。 */
    static Three.Texture puffTex() {
        Three.Texture t = TEX.get("puff");
        if (t != null) return t;
        int R = 128;
        double[] st = {4242}, A = lattice(st, 5), B = lattice(st, 11), C = lattice(st, 23);
        byte[] px = new byte[R * R * 4];
        for (int y = 0; y < R; y++) for (int x = 0; x < R; x++) {
            double u = (x + .5) / R, v = (y + .5) / R, n = vn(A, 5, u * 5, v * 5) * .5 + vn(B, 11, u * 11, v * 11) * .32 + vn(C, 23, u * 23, v * 23) * .18;
            double r = Math.hypot(u - .5, v - .5) * 2, k = Math.max(0, Math.min(1, (1 - r) * 1.7 + (n - .5) * 1.5 * Math.min(1, r * 1.6))), e = Math.max(0, Math.min(1, (1 - r) * 6));
            int i = (y * R + x) * 4;
            px[i] = (byte) cl(255 * k * k * (3 - 2 * k) * e * (.7 + .3 * n));
            px[i + 1] = (byte) cl(255 * (.5 + (n - .5) * 1.8));
            px[i + 3] = (byte) 255;
        }
        return keepTex("puff", fromBytes(px, R, R, false));
    }

    // ================= 路緣石 =================
    private static final String K_RED = "#c9252b", K_WHITE = "#ececea", K_BLUE = "#2456a8", K_GREEN = "#1f8048", K_YELLOW = "#f0c02c";

    /** 路緣石的配色（4.0.0-alpha.38）：依國家的代表色設計，不是照著實際賽道量的；沒有列的是紅白。第一項是 "saw" 時交界是鋸齒，"slant" 是斜的。 */
    private static String[] kerbCols(TrackDef def) {
        switch (def.id) {
            case "it-1922":
            case "hu-1986":
                return new String[] {"", K_GREEN, K_WHITE, K_RED};
            case "nl-1948":
            case "us-2012":
                return new String[] {"", K_RED, K_WHITE, K_BLUE};
            case "az-2016":
                return new String[] {"", K_BLUE, K_RED, K_GREEN};
            case "br-1940":
                return new String[] {"", K_GREEN, K_YELLOW, K_BLUE};
            case "gb-1948":
                return new String[] {"", K_BLUE, K_WHITE};
            case "sa-2021":
                return new String[] {"slant", K_GREEN, K_WHITE};
            case "be-1925":
            case "es-1991":
                return new String[] {"", K_RED, K_YELLOW};
            case "es-2026":
                return new String[] {"slant", K_RED, K_YELLOW};
            case "ca-1978":
                return new String[] {"slant", K_RED, K_WHITE};
            case "bh-2002":
                return new String[] {"saw", K_RED, K_WHITE};
            default:
                return new String[] {"", K_RED, K_WHITE};
        }
    }

    /** 路緣石的貼圖：沿賽道 3 m 重複一次。色塊、一道道橫向的凸紋、磨掉的漆與胎痕。 */
    private static Three.Texture kerbTex(TrackDef def) {
        String[] k = kerbCols(def);
        StringBuilder key = new StringBuilder("kerb");
        for (String q : k) key.append(q);
        Three.Texture t = TEX.get(key.toString());
        if (t != null) return t;
        return keepTex(key.toString(), Gfx.canvasTex(256, 64, (c, w, h) -> {
            int n = k.length - 1;
            double bw = (double) w / n;
            for (int y = 0; y < h; y++) { // 一列一列畫：斜的與鋸齒的交界每列位置不同
                double f = (double) y / h, off = "slant".equals(k[0]) ? (f - .5) * 40 : "saw".equals(k[0]) ? (Math.abs(f * 3 % 1 - .5) * 2 - .5) * 34 : 0;
                for (int q = -1; q <= n; q++) {
                    c.setFillStyle(k[1 + (q + n) % n]);
                    c.fillRect(q * bw + off, y, bw + .5, 1);
                }
            }
            // 橫向的凸紋：每 0.19 m 一道，一邊亮一邊暗
            for (int x = 0; x < w; x += 16) {
                c.setFillStyle("rgba(0,0,0,.26)");
                c.fillRect(x, 0, 3, h);
                c.setFillStyle("rgba(255,255,255,.16)");
                c.fillRect(x + 4, 0, 3, h);
            }
            // 頂面的亮邊、內外斜面較暗
            c.setFillStyle("rgba(0,0,0,.18)");
            c.fillRect(0, 0, w, 8);
            c.fillRect(0, h - 10, w, 10);
            c.setFillStyle("rgba(255,255,255,.12)");
            c.fillRect(0, 12, w, 6);
            // 磨掉的漆與胎痕
            for (int i = 0; i < 110; i++) {
                c.setFillStyle(i % 3 == 0 ? "rgba(120,118,112,.20)" : "rgba(30,30,30,.13)");
                c.fillRect(Math.random() * w, 6 + Math.random() * (h - 14), 4 + Math.random() * 22, 1 + Math.random());
            }
        }, true));
    }

    static Three.Material kerb(TrackDef def) {
        if (Gfx.lv < 2) return Three.lambert(Params.of().o("map", kerbTex(def)).i("side", Three.DOUBLE_SIDE).get());
        return Three.standard(Params.of().o("map", kerbTex(def)).n("roughness", 0.62).n("metalness", 0).i("side", Three.DOUBLE_SIDE).get());
    }

    /** 凸起的路緣石的橫斷面：內側斜面、頂面、外側斜面（位置 0–1、離路面的高度）；內緣貼著路面、外緣埋進緩衝區，沒有縫隙。 */
    static final double[] KERB_FR = {0, 0.14, 0.9, 1}, KERB_Y = {0.03, 0.09, 0.09, -0.02};

    // ================= 碎石 =================
    private static void gravel(String col) {
        String key = "grav" + col;
        if (TEX.containsKey(key) && (Gfx.lv < 2 || TEX.containsKey(key + "N"))) return; // 中畫質做過、換成高畫質時補上法線
        int R = 256, cells = 24;
        double[] st = {1771};
        double[] px0 = new double[cells * cells * 2], shade = new double[cells * cells];
        for (int i = 0; i < cells * cells; i++) {
            px0[i * 2] = Rng.next(st, 0);
            px0[i * 2 + 1] = Rng.next(st, 0);
            shade[i] = 0.8 + 0.38 * Rng.next(st, 0);
        }
        int br = Integer.parseInt(col.substring(1, 3), 16), bg = Integer.parseInt(col.substring(3, 5), 16), bb = Integer.parseInt(col.substring(5, 7), 16);
        byte[] px = new byte[R * R * 4];
        double[] hgt = new double[R * R];
        double cs = R / (double) cells;
        for (int y = 0; y < R; y++)
            for (int x = 0; x < R; x++) {
                int cx = (int) (x / cs), cy = (int) (y / cs);
                double best = 1e9, sh = 1;
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++) {
                        int qx = (cx + dx + cells) % cells, qy = (cy + dy + cells) % cells, qi = qy * cells + qx;
                        double fx = (cx + dx + px0[qi * 2]) * cs, fy = (cy + dy + px0[qi * 2 + 1]) * cs, d = Math.hypot(x - fx, y - fy);
                        if (d < best) {
                            best = d;
                            sh = shade[qi];
                        }
                    }
                double dome = Math.max(0, 1 - best / (cs * 0.62));
                double v = sh * (0.70 + 0.36 * dome) * (0.92 + 0.16 * Rng.next(st, 0));
                int o = (y * R + x) * 4;
                px[o] = (byte) cl(br * v);
                px[o + 1] = (byte) cl(bg * v);
                px[o + 2] = (byte) cl(bb * v);
                px[o + 3] = (byte) 255;
                hgt[y * R + x] = dome;
            }
        keepTex(key, fromBytes(px, R, R, true));
        if (Gfx.lv >= 2) keepTex(key + "N", normalFrom(hgt, R, 1.6));
    }

    static Three.Material gravelMat(String col) {
        gravel(col);
        Three.Texture map = TEX.get("grav" + col);
        Three.repeat(map, 2.5, 2.5); // 4.0.0-alpha.9：石子約 10 公分（原本 25 公分，像鋪了大卵石）
        if (Gfx.lv < 2) return Three.lambert(Params.of().o("map", map).i("side", Three.DOUBLE_SIDE).get());
        return Three.standard(Params.of().o("map", map).n("roughness", 1).n("metalness", 0).i("side", Three.DOUBLE_SIDE)
                .o("normalMap", TEX.get("grav" + col + "N")).o("normalScale", Three.vec2(0.8, 0.8)).get());
    }

    // ================= 貼花 =================
    /** 煞車痕與胎痕：兩條輪胎的深色條紋，u 由淡（0）到濃（1）。 */
    private static Three.Texture markTex() {
        Three.Texture t = TEX.get("mark");
        if (t != null) return t;
        int W = 256, H = 64;
        double[] st = {77};
        double[] L = lattice(st, 32);
        byte[] px = new byte[W * H * 4];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                double v = y / (double) (H - 1), u = x / (double) (W - 1);
                double tr = Math.exp(-Math.pow((v - 0.28) / 0.1, 2)) + Math.exp(-Math.pow((v - 0.72) / 0.1, 2));
                double nz = 0.6 + 0.4 * vn(L, 32, u * 32, v * 4);
                double a = tr * nz * Math.pow(u, 1.3) * 0.62 * Math.min(1, (1 - u) * 7); // 最濃的一端也有漸淡，不會切出一條橫線
                int o = (y * W + x) * 4;
                px[o] = px[o + 1] = px[o + 2] = (byte) 14;
                px[o + 3] = (byte) cl(a * 255);
            }
        Three.Texture tx = fromBytes(px, W, H, true);
        tx.setWrapS(Three.CLAMP_WRAPPING);
        return keepTex("mark", tx);
    }

    /** 街道賽的路面細節：補丁、人孔蓋、接縫、裂縫補線（2×2 格的貼圖集）。 */
    private static Three.Texture patchTex() {
        Three.Texture t = TEX.get("patch");
        if (t != null) return t;
        Three.Texture tx = Gfx.canvasTex(256, 256, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            // 補丁（左上）
            c.setFillStyle("rgba(28,30,33,.55)");
            c.fillRect(6, 10, 116, 100);
            c.setStrokeStyle("rgba(10,10,10,.6)");
            c.setLineWidth(3);
            c.strokeRect(6, 10, 116, 100);
            // 人孔蓋（右上）
            c.setFillStyle("rgba(40,40,42,.95)");
            c.beginPath();
            c.arc(192, 64, 52, 0, 7);
            c.fill();
            c.setStrokeStyle("rgba(120,120,118,.85)");
            c.setLineWidth(5);
            c.beginPath();
            c.arc(192, 64, 50, 0, 7);
            c.stroke();
            c.setStrokeStyle("rgba(90,90,90,.7)");
            c.setLineWidth(2);
            for (int k = -40; k <= 40; k += 10) {
                c.beginPath();
                c.moveTo(192 + k, 64 - Math.sqrt(48 * 48 - k * k));
                c.lineTo(192 + k, 64 + Math.sqrt(48 * 48 - k * k));
                c.stroke();
            }
            // 接縫（左下）：橫越整個路面的一條線（u 沿賽道只有 0.35 m，所以畫成直的）
            c.setFillStyle("rgba(12,12,12,.7)");
            c.fillRect(58, 128, 8, 128);
            c.setFillStyle("rgba(70,70,70,.35)");
            c.fillRect(66, 128, 4, 128);
            // 裂縫補線（右下）
            c.setStrokeStyle("rgba(8,8,8,.75)");
            c.setLineWidth(1.6);
            c.beginPath();
            c.moveTo(132, 170);
            double[] cy = {168, 173, 171, 180, 186, 183, 191, 199, 196, 204, 212, 209, 216}; // 不規則的走向（原本是等距的鋸齒）
            for (int k = 0; k <= 12; k++) c.lineTo(132 + k * 10, cy[k]);
            c.stroke();
        }, false);
        tx.setWrapS(Three.CLAMP_WRAPPING);
        tx.setWrapT(Three.CLAMP_WRAPPING);
        return keepTex("patch", tx);
    }

    /** 彩繪緩衝區的配色（4.0.0-alpha.14：每個國家不同）：{底色, 色塊, 靠路緣石的細條}。 */
    private static String[] paint(TrackDef def) {
        switch (def.id) {
            case "it-1922":
                return new String[] {"#2f7d4a", "#e4e4de", "#c23339"};
            case "at-1969":
                return new String[] {"#c23339", "#e4e4de", "#c23339"};
            case "be-1925":
                return new String[] {"#26282b", "#e0b32c", "#c23339"};
            case "es-1991":
            case "es-2026":
                return new String[] {"#c23339", "#e3b534", "#c23339"};
            case "br-1940":
                return new String[] {"#2f8a4e", "#e6c536", "#2a5cad"};
            case "hu-1986":
                return new String[] {"#2f7d4a", "#c23339", "#e4e4de"};
            case "nl-1948":
                return new String[] {"#e07a26", "#e4e4de", "#2a5cad"};
            case "ca-1978":
            case "jp-1962":
                return new String[] {"#e4e4de", "#c23339", "#c23339"};
            case "gb-1948":
                return new String[] {"#24427e", "#e4e4de", "#c23339"};
            case "bh-2002":
                return new String[] {"#b3313a", "#e4e4de", "#8c6c3e"};
            case "us-2012":
                return new String[] {"#2a4f9d", "#c23339", "#e4e4de"};
            default:
                return new String[] {"#2a5cad", "#c23339", "#e4e4de"};
        }
    }

    /** 彩繪緩衝區：色塊沿賽道 2 m 一格，靠路緣石的一邊有一道細條。 */
    private static Three.Texture paintTex(TrackDef def) {
        String[] pc = paint(def);
        String key = "paint" + pc[0] + pc[1] + pc[2];
        Three.Texture t = TEX.get(key);
        if (t != null) return t;
        return keepTex(key, Gfx.canvasTex(128, 32, (c, w, h) -> {
            c.setFillStyle(pc[0]);
            c.fillRect(0, 0, w, h);
            c.setFillStyle(pc[1]);
            c.fillRect(0, 0, w / 2.0, h);
            c.setFillStyle(pc[2]);
            c.fillRect(0, 0, w, 5);
            c.fillRect(0, h - 5, w, 5);
            c.setFillStyle("rgba(255,255,255,.08)");
            for (int i = 0; i < 300; i++) c.fillRect(Math.random() * w, Math.random() * h, 1, 1);
            c.setFillStyle("rgba(0,0,0,.12)");
            c.fillRect(0, 0, w, 2);
        }, true));
    }

    /** 長條修補：比路面深的一塊，四周是更黑的封邊膠。 */
    private static Three.Texture repairTex() {
        Three.Texture t = TEX.get("repair");
        if (t != null) return t;
        t = Gfx.canvasTex(256, 64, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            c.setFillStyle("rgba(12,12,14,.30)");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("rgba(8,8,10,.42)");
            c.fillRect(0, 0, w, 3);
            c.fillRect(0, h - 3, w, 3);
            c.fillRect(0, 0, 3, h);
            c.fillRect(w - 3, 0, 3, h);
        }, false);
        t.setWrapS(Three.CLAMP_WRAPPING);
        t.setWrapT(Three.CLAMP_WRAPPING);
        return keepTex("repair", t);
    }

    /** 草地邊緣的磨損：偏黃褐的草、往外漸淡（v = 0 靠賽道）。 */
    private static Three.Texture wearTex() {
        Three.Texture t = TEX.get("wear");
        if (t != null) return t;
        int W = 128, H = 32;
        double[] st = {5150};
        double[] L = lattice(st, 16);
        byte[] px = new byte[W * H * 4];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                // 畫布最下面一列是貼圖的 v = 0（靠賽道的一邊），最濃
                double v = y / (double) (H - 1), n = vn(L, 16, x * 16.0 / W, y * 4.0 / H);
                double a = v * (0.45 + 0.4 * n);
                int o = (y * W + x) * 4;
                px[o] = (byte) cl(120 + 40 * n);
                px[o + 1] = (byte) cl(108 + 30 * n);
                px[o + 2] = (byte) cl(70 + 20 * n);
                px[o + 3] = (byte) cl(a * 255);
            }
        t = fromBytes(px, W, H, true);
        t.setWrapT(Three.CLAMP_WRAPPING); // 外側邊緣不可以接到靠賽道的一邊（會多一條細線）
        return keepTex("wear", t);
    }

    /**
     * 賽道建好以後（路面、膠痕、白線、路緣石之後）：煞車痕、出彎胎痕、街道補丁、香腸路緣石、彩繪緩衝區、草地磨損。
     */
    static void decals(TrackData T, TrackDef def, String theme) {
        int N = T.n;
        double DS = T.ds;
        Team t0 = Team.ALL[0];
        double[] prof = RacingLine.profile(T, T.ks, T.gr, t0.grip, t0.power);
        // ---- 煞車痕與出彎胎痕 ----
        if (Gfx.lv >= 1) {
            FloatList pos = new FloatList(4096), uv = new FloatList(4096);
            IntList idx = new IntList(4096);
            int w = (int) Math.round(300 / DS);
            for (int i = 0; i < N; i++) {
                int ia = (i - 1 + N) % N, ib = (i + 1) % N;
                if (!(prof[i] >= prof[ia] && prof[i] > prof[ib] + 0.05)) continue; // 速度的局部最高點 = 煞車開始
                int apex = i;
                double mn = prof[i];
                for (int q = 1; q <= w; q++) {
                    int j = (i + q) % N;
                    if (prof[j] < mn) {
                        mn = prof[j];
                        apex = j;
                    } else if (prof[j] > mn + 1.5) break;
                }
                double drop = prof[i] - mn;
                if (drop < 16) continue;
                double s0 = i * DS, s1 = (apex < i ? apex + N : apex) * DS, L = s1 - s0;
                double[][] sets = {{0, 1.0}, {0.85, 0.72}, {-0.75, 0.55}};
                for (double[] st : sets) {
                    double off = st[0], a = s1 - 4 - L * 0.62 * st[1];
                    TrackScene.strip(pos, uv, idx, a, s1 - 4, s -> T.lerpS(T.line, T.wrapS(s)) + off - 1.0, s -> T.lerpS(T.line, T.wrapS(s)) + off + 1.0, 0.06, 0, 1);
                }
                // 出彎：頂點之後 40 公尺，沿賽車線、往外側一點，越往後越淡
                double side = T.ks[apex] > 0 ? -1 : 1;
                for (double off : new double[] {0.35, -0.5}) {
                    double o2 = off * side;
                    TrackScene.strip(pos, uv, idx, s1 + 2, s1 + 42, s -> T.lerpS(T.line, T.wrapS(s)) + o2 - 1.0, s -> T.lerpS(T.line, T.wrapS(s)) + o2 + 1.0, 0.06, 1, 0);
                }
            }
            if (idx.size() > 0) {
                Three.Material mm = TrackScene.keep(Look.dark(Three.basic(Params.of().o("map", markTex()).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get())));
                TrackScene.add(TrackScene.geo(pos, uv, idx, false), mm).setRenderOrder(1);
            }
        }
        // ---- 街道賽：補丁、人孔蓋、接縫、裂縫 ----
        if (street(def)) {
            FloatList pos = new FloatList(4096), uv = new FloatList(4096);
            IntList idx = new IntList(4096);
            double[] st = {def.id.hashCode() & 0x7fffffff};
            double step = Gfx.lv >= 2 ? 26 : Gfx.lv >= 1 ? 38 : 60;
            TrackData.At at = new TrackData.At();
            for (double s = 10; s < T.tl - 10; s += step * (0.6 + 0.8 * Rng.next(st, 0))) {
                int kind = (int) Math.floor(Rng.next(st, 0) * 4) % 4;
                double hw = T.hwAt(s), d = (Rng.next(st, 0) * 2 - 1) * (hw - 1.6);
                double len = kind == 0 ? 2.4 + Rng.next(st, 0) * 2 : kind == 1 ? 0.95 : kind == 2 ? 0.35 : 3.2, wid = kind == 0 ? 1.4 + Rng.next(st, 0) : kind == 1 ? 0.95 : kind == 3 ? 2.6 : 2 * hw - 0.6, cd = kind == 2 ? 0 : d; // 4.0.0-alpha.12：裂縫原本被拉到整條路寬，變成鋸齒狀的大黑影
                double u0 = (kind % 2) * 0.5, v0 = kind >= 2 ? 0.5 : 0;
                int b = pos.size() / 3;
                for (int q = 0; q < 4; q++) {
                    double ss = s + (q == 1 || q == 2 ? len / 2 : -len / 2), dd = cd + (q >= 2 ? wid / 2 : -wid / 2);
                    T.at(T.wrapS(ss), dd, at);
                    pos.add3(at.x, T.groundY(T.wrapS(ss), dd) + 0.045, at.z);
                    // 貼圖集：u 沿賽道、v 橫向（canvas 的上方是 v = 1）
                    uv.add2(u0 + (q == 1 || q == 2 ? 0.5 : 0), 1 - v0 - (q >= 2 ? 0.5 : 0));
                }
                idx.add3(b, b + 1, b + 2);
                idx.add3(b, b + 2, b + 3);
            }
            if (idx.size() > 0) {
                Three.Material pm = TrackScene.keep(Three.lambert(Params.of().o("map", patchTex()).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get()));
                TrackScene.add(TrackScene.geo(pos, uv, idx, true), pm).setRenderOrder(1);
            }
        }
        // ---- 4.0.0-alpha.14：永久賽道的長條修補，以及新舊柏油交接的接縫 ----
        if (Gfx.lv >= 1) {
            FloatList pos = new FloatList(4096), uv = new FloatList(4096);
            IntList idx = new IntList(4096);
            double[] st = {(def.id.hashCode() ^ 0x77a1) & 0x7fffffff};
            for (double[] q : resurfaced(def, T.tl))
                for (int e = 0; e < 2; e++) TrackScene.strip(pos, uv, idx, q[e] - .11, q[e] + .11, s -> -T.hwAt(T.wrapS(s)) + .3, s -> T.hwAt(T.wrapS(s)) - .3, .05, .4, .6);
            if (!street(def)) for (double s = 70; s < T.tl - 70; s += 110 + 190 * Rng.next(st, 0)) {
                double hw = T.hwAt(s), wd = 1.5 + 1.9 * Rng.next(st, 0), d = (Rng.next(st, 0) * 2 - 1) * (hw - .5 - wd / 2), len = 7 + 22 * Rng.next(st, 0);
                TrackScene.strip(pos, uv, idx, s, s + len, x -> d - wd / 2, x -> d + wd / 2, .05, 0, 1);
            }
            Three.Material rm = TrackScene.keep(Look.dark(Three.basic(Params.of().o("map", repairTex()).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get())));
            TrackScene.add(TrackScene.geo(pos, uv, idx, false), rm).setRenderOrder(1);
        }
        // ---- 香腸路緣石：高速彎內側（路緣石後面）；不影響車速，壓到會震動（TrackData.onKerb） ----
        {
            Three.Material ym = TrackScene.keep(Gfx.lv < 2 ? Three.lambert(Params.of().hex("color", 0xf2c21b).get())
                    : Three.standard(Params.of().hex("color", 0xf2c21b).n("roughness", 0.55).n("metalness", 0).get()));
            Three.Geometry sg = Three.box(0.42, 0.11, 1.7);
            sg.translate(0, 0.055, 0);
            TrackScene.geos.add(sg);
            TrackData.At at = new TrackData.At();
            int cnt = 0;
            List<double[]> sp = new ArrayList<>();
            for (int i = 0; i < N && cnt < 400; i++) {
                double ks = T.ks[i], side = ks > 0 ? -1 : 1;
                if (!T.sausage(i, side)) continue;
                if (i % Math.max(1, (int) Math.round(2.4 / DS)) != 0) continue;
                double d = side * (T.hwa[i] + (side > 0 ? T.kbl : T.kbr)[i] + 0.35);
                T.at(i * DS, d, at);
                sp.add(new double[] {at.x, T.groundY(i * DS, d), at.z, at.h});
                cnt++;
            }
            // 一個 InstancedMesh（1 次繪製）
            if (!sp.isEmpty()) {
                Three.Instanced im = Three.instanced(sg, ym, sp.size());
                Three.Obj3D o = Three.obj3d();
                for (int q = 0; q < sp.size(); q++) {
                    double[] v = sp.get(q);
                    o.getPosition().set(v[0], v[1], v[2]);
                    o.getRotation().set(0, v[3], 0, "XYZ");
                    o.updateMatrix();
                    im.setMatrixAt(q, o.getMatrix());
                }
                im.setFrustumCulled(false);
                TrackScene.group.add(im);
            }
        }
        // ---- 彩繪緩衝區：現代賽道（不是街道賽或老式賽道）彎道外側的柏油緩衝區 ----
        if (!street(def) && (!"city".equals(theme) || "br-1940".equals(def.id))) {
            Three.Material pm = TrackScene.keep(Three.lambert(Params.of().o("map", paintTex(def)).i("side", Three.DOUBLE_SIDE).get()));
            // 4.0.0-alpha.6：只畫在有路緣石、緩衝區是柏油的地方（不含維修道那一側）
            for (int q = 0; q < 2; q++) {
                boolean left = q == 0;
                double[] kb = left ? T.kbl : T.kbr, tg = left ? T.tgl : T.tgr, wall = left ? T.wl : T.wr;
                // 彩繪的寬度：兩端 12 公尺漸變到 0
                double[] pw = new double[N];
                for (int i = 0; i < N; i++) pw[i] = kb[i] > 0.5 && tg[i] == 0 && wall[i] > T.hwa[i] + 4 && !((T.pitSide > 0) == left && T.pitRel(i * DS) <= T.pitLen + 10) ? 2.2 : 0;
                double sl = 2.2 * DS / 12;
                for (int c = 1; c < 2 * N; c++) pw[c % N] = Math.min(pw[c % N], pw[(c - 1) % N] + sl);
                for (int c = 2 * N - 2; c >= 0; c--) pw[c % N] = Math.min(pw[c % N], pw[(c + 1) % N] + sl);
                TrackScene.On on = i -> pw[i] > 0 || pw[(i + 1) % N] > 0 || pw[(i - 1 + N) % N] > 0;
                TrackScene.add(left ? TrackScene.ribbon(i -> T.hwa[i] + kb[i], i -> T.hwa[i] + kb[i] + pw[i], 0.018, 4, on, 0, 1)
                        : TrackScene.ribbon(i -> -T.hwa[i] - kb[i] - pw[i], i -> -T.hwa[i] - kb[i], 0.018, 4, on, 0, 1), pm);
            }
        }
        // ---- 草地靠近賽道的磨損：從柏油邊往外 1.8 m，偏黃褐、往外漸淡 ----
        {
            Three.Material wm = TrackScene.keep(Three.lambert(Params.of().o("map", wearTex()).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get()));
            double[] fr = {0, 1}, ys = {0.012, 0.012};
            for (int q = 0; q < 2; q++) {
                boolean left = q == 0;
                double[] tg = left ? T.tgl : T.tgr, ap = left ? T.apl : T.apr, wall = left ? T.wl : T.wr;
                TrackScene.On on = i -> tg[i] == 2 && wall[i] > T.hwa[i] + ap[i] + 2;
                TrackScene.add(left ? TrackScene.ribbonProfile(i -> T.hwa[i] + ap[i], i -> T.hwa[i] + ap[i] + 1.8, fr, ys, 6, on)
                        : TrackScene.ribbonProfile(i -> -T.hwa[i] - ap[i], i -> -T.hwa[i] - ap[i] - 1.8, fr, ys, 6, on), wm);
            }
        }
    }
}
