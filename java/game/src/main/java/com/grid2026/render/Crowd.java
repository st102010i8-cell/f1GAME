package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.CrowdGl;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.util.CellMap;
import com.grid2026.util.FloatList;
import com.grid2026.util.Fmt;
import com.grid2026.util.IntList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 看台與觀眾（原 js/crowd.js）。
 *
 * <p>每條賽道 6–12 處有觀眾：維修區對面有頂棚的主看台、第 1 彎外側、重煞的髮夾彎與慢彎，以及真實賽道的
 * 著名位置（HINTS）；形式有看台、街道賽護欄後的窄看台與陽台，或草坡。蓋之前先檢查：離其他路段和緩衝區、
 * 維修區、看板與柱子、其他看台和彎道視線都有距離，並坐在地面上。不管幾座，整組最多九個網格（九次繪製）：
 * 結構、贊助看板、大螢幕、防護網、遠處的人形卡片、近處的觀眾與旗子（實例化、在頂點著色器裡動）、草坡、旗桿。
 *
 * <p>畫質：低 = 只有主看台和第 1 彎、觀眾是卡片、不會動；中 = 全部看台、鏡頭附近最多 1500 人、車經過時搖擺
 * 站起來；高 = 最多 4200 人、揮手、旗子、燈號熄滅／超車／完賽時全場歡呼、大螢幕即時名次。
 *
 * <p>位置與顏色用 Math.random（純外觀，與原版一樣每次載入略有不同）。
 */
public final class Crowd {
    private Crowd() {
    }

    // ================= 資料 =================
    /** 看台種類：座位排數 rows（每排深 rowD、高 rise）、第一排離地 hb、離護牆 gap、入座比例 fill、想要／最短／最長的長度。 */
    static final class Kind {
        int rows;
        double rowD, rise, hb, gap, fill, want, min, max, bh, depth, crest;
        boolean roof, street;
        double[] levels;

        Kind(int rows, double rowD, double rise, double hb, double gap, boolean roof, boolean street, double fill, double want, double min, double max) {
            this.rows = rows;
            this.rowD = rowD;
            this.rise = rise;
            this.hb = hb;
            this.gap = gap;
            this.roof = roof;
            this.street = street;
            this.fill = fill;
            this.want = want;
            this.min = min;
            this.max = max;
        }
    }

    private static final Map<String, Kind> KIND = new HashMap<>();

    static {
        KIND.put("main", new Kind(16, 0.85, 0.5, 2.4, 6, true, false, 0.9, 280, 150, 300));
        KIND.put("mainS", new Kind(10, 0.82, 0.52, 2.3, 3.4, true, true, 0.9, 240, 150, 300));
        KIND.put("big", new Kind(12, 0.85, 0.48, 2.0, 6, false, false, 0.82, 110, 60, 120));
        KIND.put("mid", new Kind(9, 0.85, 0.46, 1.8, 6, false, false, 0.72, 85, 45, 110));
        KIND.put("street", new Kind(6, 0.8, 0.5, 2.0, 3.4, false, true, 0.78, 80, 40, 110));
        Kind b = new Kind(0, 0, 0, 0, 4.6, false, true, 0.75, 55, 30, 70);
        b.levels = new double[] {4.2, 7.6, 11.0};
        b.bh = 14;
        b.depth = 9;
        KIND.put("balcony", b);
        Kind g = new Kind(0, 0, 0, 0, 6, false, false, 0.6, 100, 50, 120);
        g.depth = 20;
        g.crest = 3.2;
        KIND.put("bank", g);
    }

    /** 著名位置：離起跑線 s 公尺、哪一側（0 = 最近彎道的外側）、種類、名稱。 */
    private static final class Hint {
        final double s;
        final int side;
        final String kind, label;

        Hint(double s, int side, String kind, String label) {
            this.s = s;
            this.side = side;
            this.kind = kind;
            this.label = label;
        }
    }

    private static final Map<String, Hint[]> HINTS = new HashMap<>();

    private static void hint(String id, Hint... h) {
        HINTS.put(id, h);
    }

    private static Hint h(double s, String kind, String label) {
        return new Hint(s, 0, kind, label);
    }

    private static Hint h(double s, int side, String kind, String label) {
        return new Hint(s, side, kind, label);
    }

    static {
        hint("at-1969", h(1357, "big", "Remus（T3 髮夾彎）"), h(3958, "big", "T10 終點前"), h(2171, "bank", "Schlossgold（T4）"), h(2700, "bank", "Rauch（T6）山坡"), h(3725, "mid", "Jochen Rindt（T9）"));
        hint("be-1925", h(1050, 1, "big", "Eau Rouge／Raidillon"), h(2385, "bank", "Les Combes"), h(6682, "big", "Bus Stop"), h(3754, "bank", "Pouhon"), h(2975, "mid", "Bruxelles"), h(6150, "bank", "Blanchimont"));
        hint("jp-1962", h(4956, -1, "big", "130R"), h(2907, "big", "髮夾彎"), h(1100, "mid", "S 字彎"), h(3850, "bank", "Spoon"), h(5400, "big", "Casio 減速彎"), h(1712, "bank", "Degner"));
        hint("gb-1948", h(3078, 1, "big", "Copse"), h(3850, "bank", "Maggotts／Becketts"), h(4978, "big", "Stowe"), h(5640, "big", "Vale／Club"), h(1985, "mid", "Luffield"), h(1045, "bank", "The Loop"));
        hint("mc-1929", h(870, 1, "balcony", "賭場廣場"), h(2440, "street", "港口 Tabac"), h(2600, -1, "street", "港口泳池區"), h(2909, "street", "Rascasse"), h(520, "balcony", "Beau Rivage"), h(1264, "balcony", "Grand Hotel 髮夾彎"));
        hint("it-1922", h(5089, "big", "Parabolica"), h(2105, "mid", "Roggia"), h(2490, "bank", "Lesmo"), h(3917, "mid", "Ascari"));
        hint("nl-1948", h(747, "bank", "Hugenholtz"), h(3574, "big", "Arie Luyendyk"), h(2087, "bank", "Scheivlak"), h(3164, "bank", "Hans Ernst"));
        hint("us-2012", h(3850, "big", "體育場區"), h(2273, "big", "T11 髮夾彎"), h(5040, "mid", "T19–T20"), h(1000, "bank", "連續 S 彎"));
        hint("hu-1986", h(1795, "mid", "T4"), h(3513, "bank", "T12"));
        hint("bh-2002", h(1507, "big", "T4"), h(4903, "mid", "最後彎"));
        hint("es-1991", h(3368, "big", "La Caixa"), h(4240, "mid", "最後減速彎"));
        hint("ca-1978", h(2689, "big", "髮夾彎"), h(3900, "mid", "冠軍之牆"));
        hint("br-1940", h(1413, "big", "Descida do Lago"), h(3255, "mid", "Junção"));
        hint("az-2016", h(180, "street", "T1"), h(2387, "balcony", "舊城區"));
        hint("sg-2008", h(1672, "street", "T7"), h(3494, "street", "Anderson 橋"));
        hint("sa-2021", h(5539, "street", "最後髮夾彎"), h(2345, "street", "T13"));
        hint("es-2026", h(1284, "street", "T5"), h(4561, "street", "T19"));
    }

    /** 座椅顏色：依場景主題，有些賽道有自己的顏色；約四分之一的區塊改用車隊顏色。 */
    private static final Map<String, String> SEAT = new HashMap<>(), SEAT_TRK = new HashMap<>();

    static {
        String[] a = {"green", "#2f6db3", "park", "#c23a2e", "forest", "#d6a21e", "desert", "#c77f2a", "city", "#7442b8", "prairie", "#2c7fd0", "dune", "#ee7417", "corniche", "#1c8a62"};
        for (int i = 0; i < a.length; i += 2) SEAT.put(a[i], a[i + 1]);
        String[] b = {"it-1922", "#c8262c", "nl-1948", "#f07a12", "at-1969", "#c8102e", "gb-1948", "#24509e", "jp-1962", "#2a64b8", "be-1925", "#d8a21a", "mc-1929", "#b8282f",
            "sg-2008", "#d23a4a", "us-2012", "#3a5fb0", "hu-1986", "#2f8f4e", "br-1940", "#2d8a3e"};
        for (int i = 0; i < b.length; i += 2) SEAT_TRK.put(b[i], b[i + 1]);
    }

    private static final String[] SHIRT = {"#e8e8e8", "#24272d", "#3d5a99", "#c0392b", "#f1c40f", "#27ae60", "#e67e22", "#8e44ad", "#f4f1ea", "#34495e", "#d35400", "#16a085", "#7f8c8d",
        "#2980b9", "#ffffff", "#111111"};
    private static final Map<String, double[]> LIN = new HashMap<>();

    /** sRGB 色碼轉成線性色（頂點顏色用；結果快取）。 */
    private static double[] lin(String hex) {
        double[] c = LIN.get(hex);
        if (c == null) {
            c = new double[3];
            CrowdGl.lin(hex, c);
            LIN.put(hex, c);
        }
        return c;
    }

    private static double rnd() {
        return Math.random();
    }

    private static Team team(int k) {
        return Team.ALL[k];
    }

    private static int rndTeam() {
        return (int) (rnd() * Team.ALL.length);
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double hyp(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }

    // ================= 共用狀態 =================
    /** 所有觀眾材質共用的 uniform（原 CRU）；uEx = 64 區近處看台的興奮程度。 */
    private static final float[] EX = new float[64];
    private static JSObject U;

    private static JSObject U() {
        if (U == null) U = CrowdGl.uniforms(EX);
        return U;
    }

    /** 換賽道也保留的貼圖（原 crTex）：座椅、遠處的人群、贊助看板。 */
    private static Three.Texture texSeat, texCrowd, texSpon;

    private static void textures() {
        if (texSeat != null) return;
        // 座椅：上半每格一個座位（亮的座位、暗的間隙），用頂點顏色上色；下半純白
        texSeat = Gfx.canvasTex(64, 64, (c, w, h) -> {
            c.setFillStyle("#fff");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("#2e333a");
            c.fillRect(0, 0, w, h / 2.0);
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, 0, h / 2.0);
            g.addColorStop(0, "#ffffff");
            g.addColorStop(1, "#aab0b6");
            c.setFillGradient(g);
            c.fillRect(5, 2, w - 10, h / 2.0 - 4);
        }, false);
        texSeat.setWrapS(Three.REPEAT_WRAPPING);
        // 遠處的人群：四條坐著的人（入座 92／82／70／58%），每條 6 m 寬、1.7 m 高；有人舉手、有人拿車隊旗；人之間透明
        texCrowd = Gfx.canvasTex(512, 256, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            double sx = w / 6.0, sy = 64 / 1.7;
            double[] dens = {0.92, 0.82, 0.7, 0.58};
            String[] skin = {"#f0c8a0", "#d9a67c", "#a87452", "#6e4a32"};
            for (int b = 0; b < 4; b++) {
                double top = b * 64;
                for (int k = 0; k < 11; k++) {
                    if (rnd() > dens[b]) continue;
                    double cx = ((k + 0.5) * 6 / 11 + (rnd() - 0.5) * 0.08) * sx;
                    c.setFillStyle(rnd() < 0.3 ? team(rndTeam()).base : SHIRT[(int) (rnd() * SHIRT.length)]);
                    c.fillRect(cx - 0.2 * sx, top + (1.7 - 1.0) * sy, 0.4 * sx, 0.6 * sy);
                    if (rnd() < 0.08) {
                        c.fillRect(cx - 0.29 * sx, top + (1.7 - 1.55) * sy, 0.08 * sx, 0.6 * sy);
                        c.fillRect(cx + 0.21 * sx, top + (1.7 - 1.55) * sy, 0.08 * sx, 0.6 * sy);
                    }
                    c.setFillStyle(skin[(int) (rnd() * 4)]);
                    c.beginPath();
                    c.ellipse(cx, top + (1.7 - 1.13) * sy, 0.11 * sx, 0.12 * sy, 0, 0, 7);
                    c.fill();
                    c.setFillStyle(rnd() < 0.7 ? "#2a2018" : "#c9a35a");
                    c.fillRect(cx - 0.11 * sx, top + (1.7 - 1.27) * sy, 0.22 * sx, 0.05 * sy);
                    if (rnd() < 0.07) {
                        Team t = team(rndTeam());
                        c.setFillStyle("#c8ccd0");
                        c.fillRect(cx + 0.22 * sx, top + (1.7 - 1.66) * sy, 0.03 * sx, 1.0 * sy);
                        c.setFillStyle(t.base);
                        c.fillRect(cx + 0.25 * sx, top + (1.7 - 1.66) * sy, 0.5 * sx, 0.17 * sy);
                        c.setFillStyle(t.acc);
                        c.fillRect(cx + 0.25 * sx, top + (1.7 - 1.49) * sy, 0.5 * sx, 0.17 * sy);
                    }
                }
            }
        }, false);
        texCrowd.setWrapS(Three.REPEAT_WRAPPING);
        // 贊助看板：八條 16 : 1 的橫幅（遊戲裡的車隊與虛構品牌）
        String[][] SP = {{"GRID 2026", "#0f1720", "#f2b33d"}, {"HALDEN WORKS", "#1f5a3d", "#d1a64b"}, {"KESTREL DYNAMICS", "#4b3596", "#e9e3f5"}, {"ONDINE RACING", "#b51f5e", "#ffffff"},
            {"VARGA", "#b9d531", "#22252b"}, {"TESSARO GP", "#8b6a48", "#f1ece1"}, {"NORDVIK FUEL", "#e8edf3", "#c8262c"}, {"ARCLINE", "#1e6fd9", "#ffffff"}};
        texSpon = Gfx.canvasTex(1024, 512, (c, w, h) -> {
            for (int k = 0; k < SP.length; k++) {
                int y = k * 64;
                c.setFillStyle(SP[k][1]);
                c.fillRect(0, y, w, 64);
                c.setFillStyle(SP[k][2]);
                c.setFont("800 44px \"Saira Condensed\",Arial Narrow,sans-serif");
                c.setTextAlign("center");
                c.setTextBaseline("middle");
                c.fillText(SP[k][0], w * 0.25, y + 34);
                c.fillText(SP[k][0], w * 0.75, y + 34);
                c.fillRect(0, y + 58, w, 6);
            }
        }, false);
        texSpon.setWrapS(Three.REPEAT_WRAPPING);
        Gfx.keep(texSeat);
        Gfx.keep(texCrowd);
        Gfx.keep(texSpon);
    }

    // ================= 擺放 =================
    /** 一個站點：沿看台的位置、往看台裡面的方向 (ox, oz)、沿看台的方向 (tx, tz)、種類（stair、aisle、seat、end）。 */
    static final class St {
        double s, x, z, ox, oz, tx, tz, u, y, half;
        int i;
        String t;

        St copy() {
            St p = new St();
            p.s = s;
            p.x = x;
            p.z = z;
            p.ox = ox;
            p.oz = oz;
            p.tx = tx;
            p.tz = tz;
            p.u = u;
            p.y = y;
            p.half = half;
            p.i = i;
            p.t = t;
            return p;
        }
    }

    /** 一座看台。 */
    static final class Stand {
        String kind, label;
        Kind K;
        int side, id, nb;
        double off, c, depth, vF, L, vMin, vMax, vTree;
        boolean core;
        List<St> poly, st;
        IntList bays = new IntList();
        int[] bayTeam;
    }

    /** 一區觀眾（近處時換成真的人）。 */
    static final class Bay {
        double x, y, z, fx, fz, al, half, big, ex;
        int p0, f0, c0, p1, f1, c1, np, nf;
        boolean core, near;
    }

    private static final class Corner {
        double s, v, drop;
        int i, out;
    }

    /** 目前賽道的看台（原 CROWD）。 */
    private static TrackData T;
    private static TrackDef def;
    private static int N;
    private static double DS, TL;
    private static boolean street;
    private static final List<Stand> stands = new ArrayList<>();
    private static CellMap<IntList> hash = new CellMap<>();
    private static int nCore;

    private static int idx(double s) {
        return ((int) Math.floor(T.wrapS(s) / DS)) % N;
    }

    private static double wdist(double a) {
        return Math.abs(T.wrapS(a + TL / 2) - TL / 2);
    }

    /** 彎道頂點：速度曲線的局部最小值，以及為它煞掉多少速度（原 crCorners）。 */
    private static List<Corner> corners(double[] prof) {
        List<Corner> cs = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            double a = prof[(i - 1 + N) % N], b = prof[i], c = prof[(i + 1) % N];
            if (!(b <= a && b < c)) continue;
            double mx = b;
            for (int q = 1; q < 400; q++) {
                int j = (i - q + N) % N;
                if (prof[j] < prof[(j + 1) % N] - 0.001) break;
                mx = prof[j];
            }
            if (mx - b > 8) {
                Corner o = new Corner();
                o.s = i * DS;
                o.i = i;
                o.v = b;
                o.drop = mx - b;
                o.out = T.ks[i] > 0 ? 1 : T.ks[i] < 0 ? -1 : 1;
                cs.add(o);
            }
        }
        return cs;
    }

    /** 彎道的視線：彎前 40 m 與 80 m 到頂點、再到彎後 40／80 m 的三角形（原 crSightTris）。 */
    private static List<double[]> sightTris() {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < N; i += 3) {
            if (Math.abs(T.ks[i]) < 1.0 / 250) continue;
            for (int w : new int[] {16, 32}) {
                int a = (i - w + N) % N, b = (i + w) % N;
                double ax = T.px[a], az = T.pz[a], bx = T.px[b], bz = T.pz[b], cx = T.px[i], cz = T.pz[i];
                out.add(new double[] {ax, az, cx, cz, bx, bz, Math.min(ax, Math.min(bx, cx)), Math.max(ax, Math.max(bx, cx)), Math.min(az, Math.min(bz, cz)), Math.max(az, Math.max(bz, cz))});
            }
        }
        return out;
    }

    private static double edge(double ax, double az, double bx, double bz, double x, double z) {
        return (bx - ax) * (z - az) - (bz - az) * (x - ax);
    }

    private static boolean inTri(double x, double z, double[] t) {
        if (x < t[6] || x > t[7] || z < t[8] || z > t[9]) return false;
        double d1 = edge(t[0], t[1], t[2], t[3], x, z), d2 = edge(t[2], t[3], t[4], t[5], x, z), d3 = edge(t[4], t[5], t[0], t[1], x, z);
        return (d1 >= 0 && d2 >= 0 && d3 >= 0) || (d1 <= 0 && d2 <= 0 && d3 <= 0);
    }

    /** 離賽道夠遠：自己那一段護牆外 2.4 m，其他路段護牆外 8 m（原 crTrackClear）。 */
    private static boolean trackClear(double x, double z, int iL) {
        boolean[] ok = {true};
        T.forNear(x, z, 42, j -> {
            double m = T.cdist(j, iL) <= 12 ? 2.4 : 8, dx = x - T.px[j], dz = z - T.pz[j];
            double mw = Math.min(T.wl[j], T.wr[j]) + m;
            if (dx * dx + dz * dz < mw * mw) {
                ok[0] = false;
                return true;
            }
            double al = dx * T.tx[j] + dz * T.tz[j];
            if (Math.abs(al) > DS * 0.75) return false;
            double lat = dx * T.nx[j] + dz * T.nz[j];
            if (Math.abs(lat) < (lat > 0 ? T.wl[j] : T.wr[j]) + m) {
                ok[0] = false;
                return true;
            }
            return false;
        });
        return ok[0];
    }

    /** 維修區（維修道、車房與後面 10 m、進出的路）：取樣點、範圍、外框（原 crPitZone）。 */
    private static final class PitZone {
        IntList pts = new IntList();
        double lim;
        double[] bb;
    }

    private static PitZone pitZone() {
        PitZone P = new PitZone();
        P.lim = T.pitFront + 0.35 + T.pitDep + 10;
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < N; i++) {
            double r = T.pitRel(i * DS);
            if (r > T.pitLen + 40 && r < TL - 40) continue;
            P.pts.add(i);
            for (double d : new double[] {0, P.lim}) {
                double x = T.px[i] + T.nx[i] * d * T.pitSide, z = T.pz[i] + T.nz[i] * d * T.pitSide;
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                z0 = Math.min(z0, z);
                z1 = Math.max(z1, z);
            }
        }
        P.bb = new double[] {x0 - 15, x1 + 15, z0 - 15, z1 + 15};
        return P;
    }

    private static boolean pitClear(double x, double z, PitZone P) {
        if (x < P.bb[0] || x > P.bb[1] || z < P.bb[2] || z > P.bb[3]) return true;
        for (int q = 0; q < P.pts.size(); q++) {
            int j = P.pts.get(q);
            double dx = x - T.px[j], dz = z - T.pz[j];
            if (Math.abs(dx * T.tx[j] + dz * T.tz[j]) > DS * 1.6) continue;
            double lat = (dx * T.nx[j] + dz * T.nz[j]) * T.pitSide;
            if (lat > -1 && lat < P.lim) return false;
        }
        return true;
    }

    /**
     * (x, z) 在某座看台的範圍裡（或 m 公尺內；原 crFp）。tree = true 時範圍往前延伸到護牆，
     * 看台和賽道之間不會有樹或建築。
     */
    private static boolean fp(double x, double z, double m, boolean tree) {
        if (stands.isEmpty()) return false;
        int gx = (int) Math.floor(x / 20), gz = (int) Math.floor(z / 20), r = (int) Math.ceil((m + 26) / 20);
        for (int a = -r; a <= r; a++)
            for (int b = -r; b <= r; b++) {
                IntList l = hash.get(gx + a, gz + b);
                if (l == null) continue;
                for (int q = 0; q < l.size(); q += 2) {
                    Stand S = stands.get(l.get(q));
                    St P = S.st.get(l.get(q + 1));
                    double dx = x - P.x, dz = z - P.z, v = dx * P.ox + dz * P.oz, al = dx * P.tx + dz * P.tz;
                    if (Math.abs(al) <= P.half + m && v >= (tree ? S.vTree : S.vMin) - m && v <= S.vMax + m) return true;
                }
            }
        return false;
    }

    /** 樹木與建築避開看台（原 crowdBlocks）。 */
    static boolean blocks(double x, double z, double m) {
        return fp(x, z, m, true);
    }

    private static double depthOf(Kind K) {
        return K.rows > 0 ? K.rows * K.rowD : K.depth;
    }

    /** 試蓋一座看台的條件。 */
    private static final class Try {
        String kind, label;
        int side;
        double c, lead, min;
        boolean core, straight;

        Try(String kind, int side, double c, double lead, String label) {
            this.kind = kind;
            this.side = side;
            this.c = c;
            this.lead = lead;
            this.label = label;
        }
    }

    private static List<double[]> tris;
    private static PitZone pz;
    /** 看板底座與柱子：x、z、最近的取樣點、離中心線的橫向距離。 */
    private static List<double[]> posts;

    private static Stand add(Try o) {
        Stand S = tryStand(o);
        if (S != null) {
            S.id = stands.size();
            stands.add(S);
            register(S);
        }
        return S;
    }

    /**
     * 決定蓋哪些看台、在哪裡、多長（原 crowdPlanSteps）：賽道建造時、看板與柱子擺好之後、樹木建築之前。
     *
     * @param prof 第一個車隊的速度曲線（m/s）
     */
    static void plan(TrackData t, double[] prof) {
        T = t;
        def = t.def;
        N = t.n;
        DS = t.ds;
        TL = t.tl;
        stands.clear();
        hash = new CellMap<>();
        street = def.wall <= 18 && ("city".equals(def.theme) || "corniche".equals(def.theme));
        boolean natural = Arrays.asList("green", "park", "forest", "prairie", "dune").contains(def.theme);
        tris = sightTris();
        pz = pitZone();
        List<Corner> cs = corners(prof);
        posts = new ArrayList<>();
        for (Scenery.Post p : Scenery.POSTS) {
            if ("ad".equals(p.kind)) continue;
            int[] bj = {-1};
            double[] bd = {900};
            T.forNear(p.x, p.z, 30, j -> {
                double d = (p.x - T.px[j]) * (p.x - T.px[j]) + (p.z - T.pz[j]) * (p.z - T.pz[j]);
                if (d < bd[0]) {
                    bd[0] = d;
                    bj[0] = j;
                }
                return false;
            });
            if (bj[0] >= 0) {
                int j = bj[0];
                posts.add(new double[] {p.x, p.z, j, (p.x - T.px[j]) * T.nx[j] + (p.z - T.pz[j]) * T.nz[j]});
            }
        }
        int ps = T.pitSide > 0 ? 1 : -1;
        // 1. 主看台：起跑直道上、維修區對面、面向發車格
        {
            String k = street ? "mainS" : "main";
            Try o = new Try(k, -ps, -30, 0.6, "主看台");
            o.core = o.straight = true;
            if (add(o) == null) {
                o.min = 110;
                add(o);
            }
        }
        // 2. 第 1 彎外側（第一個真的需要重煞的彎）
        Corner t1 = null;
        for (Corner c : cs)
            if (c.s > 60 && c.s < 1800 && c.drop > 25) {
                t1 = c;
                break;
            }
        if (t1 != null) {
            Try o = new Try(street ? "street" : "big", t1.out, t1.s, 0.7, "第 1 彎");
            o.core = true;
            add(o);
        }
        // 3. 這條賽道的著名位置（被占了就往前後挪一點、再換另一側、最後改成草坡）
        Hint[] hs = HINTS.get(def.id);
        if (hs != null) for (Hint h : hs) {
            if (stands.size() >= 12) break;
            Corner cn = nearCorner(cs, h.s);
            int side = h.side != 0 ? h.side : cn != null ? cn.out : 1;
            boolean taken = false;
            for (Stand S : stands) if (S.side == side && wdist(S.c - h.s) < 60) taken = true;
            if (taken) continue;
            String kind = h.kind;
            if (street && !"balcony".equals(kind) && !"bank".equals(kind)) kind = "street";
            if (!street && "street".equals(kind)) kind = "mid";
            double lead = "bank".equals(kind) || "balcony".equals(kind) ? 0.5 : 0.65;
            List<Try> tries = new ArrayList<>();
            tries.add(new Try(kind, side, h.s, lead, h.label));
            tries.add(new Try(kind, side, h.s + 40, 0.5, h.label));
            tries.add(new Try(kind, side, h.s - 40, 0.5, h.label));
            if (h.side == 0 && cn != null) tries.add(new Try(kind, -side, h.s, 0.5, h.label));
            if (!street && !"bank".equals(kind)) tries.add(new Try("bank", side, h.s + 40, 0.5, h.label));
            for (Try o : tries) if (add(o) != null) break;
        }
        // 4. 重煞與慢速彎，先蓋外側
        List<Corner> rest = new ArrayList<>();
        for (Corner c : cs) if (c != t1) rest.add(c);
        Collections.sort(rest, (a, b) -> Double.compare((b.drop + (b.v < 33 ? 12 : 0)), (a.drop + (a.v < 33 ? 12 : 0))));
        int n = 0;
        for (Corner c : rest) {
            if (stands.size() >= 10) break;
            if (used(c.s)) continue;
            boolean big = c.drop > 42;
            String kind = street ? (("mc-1929".equals(def.id) || "az-2016".equals(def.id)) && n % 3 == 2 ? "balcony" : "street")
                    : natural ? (n % 2 != 0 ? "bank" : big ? "big" : "mid") : (n % 3 == 2 ? "bank" : big ? "big" : "mid");
            n++;
            String lb = "T@" + Math.round(c.s);
            if (add(new Try(kind, c.out, c.s, "bank".equals(kind) || "balcony".equals(kind) ? 0.5 : 0.7, lb)) == null && !"balcony".equals(kind))
                add(new Try(street ? "street" : "bank", c.out, c.s + 40, 0.5, lb));
        }
        // 5. 還不到六座：沿直道
        for (double s = 200; stands.size() < 6 && s < TL - 200; s += 170) {
            if (used(s)) continue;
            int i = idx(s);
            if (Math.abs(T.ks[i]) > 1.0 / 400) continue;
            for (int side : new int[] {-ps, ps})
                if (!used(s) && add(new Try(street ? "street" : natural ? "bank" : "mid", side, s, 0.5, "直道 @" + Math.round(s))) != null) break;
        }
        nCore = 0;
        for (Stand S : stands) if (S.core) nCore++;
    }

    private static Corner nearCorner(List<Corner> cs, double s) {
        Corner b = null;
        double bd = 1e9;
        for (Corner c : cs) {
            double d = wdist(c.s - s);
            if (d < bd) {
                bd = d;
                b = c;
            }
        }
        return bd < 120 ? b : null;
    }

    private static boolean used(double s) {
        for (Stand S : stands) if (wdist(S.c - s) < 110) return true;
        return false;
    }

    /** 試蓋一座看台（原 crTry）：傳回看台或 null。 */
    private static Stand tryStand(Try o) {
        Kind K = KIND.get(o.kind);
        double want = K.want, depth = depthOf(K);
        int side = o.side;
        double vF = K.levels != null ? -1.6 : K.street ? -0.4 : K.rows > 0 ? -2.6 : -2.5;
        double[] vs = {vF, 0.5, depth * 0.5, depth + 0.8};
        double d0 = o.c - o.lead * want, d1 = o.c + (1 - o.lead) * want, a0 = d0 - want * 0.6, a1 = d1 + want * 0.6, dm = (d0 + d1) / 2, dh = (d1 - d0) / 2;
        // 看台前緣：護牆後 gap 公尺，且最前面的部分離這一側的看板底座 1.6 m 以上
        double off = 0;
        for (double s = d0 - 10; s <= d1 + 10; s += DS) {
            int i = idx(s);
            off = Math.max(off, side > 0 ? T.wl[i] : T.wr[i]);
        }
        off += K.gap;
        List<double[]> near = new ArrayList<>();
        for (double[] p : posts) {
            double dd = wdist(p[2] * DS - dm);
            if (dd > dh + want * 0.6 + 10) continue;
            near.add(p);
            if (p[3] * side > 0 && dd <= dh + 10) off = Math.max(off, Math.abs(p[3]) + 1.6 - vF);
        }
        List<St> st = new ArrayList<>();
        TrackData.At q = new TrackData.At();
        for (double s = a0; s <= a1 + 0.01; s += 4) {
            T.at(s, side * off, q);
            St P = new St();
            P.s = s;
            P.x = q.x;
            P.z = q.z;
            P.ox = side * Math.cos(q.h);
            P.oz = -side * Math.sin(q.h);
            P.i = q.i;
            st.add(P);
        }
        int ns = st.size();
        boolean[] ok = new boolean[ns];
        for (int k = 0; k < ns; k++) {
            St P = st.get(k);
            boolean good = !(o.straight && Math.abs(T.ks[P.i]) > 1.0 / 220);
            for (int vi = 0; good && vi < vs.length; vi++) {
                double v = vs[vi], x = P.x + P.ox * v, z = P.z + P.oz * v;
                if (!trackClear(x, z, P.i) || !pitClear(x, z, pz) || fp(x, z, 5, false)) good = false;
                else for (double[] t : tris)
                    if (inTri(x, z, t)) {
                        good = false;
                        break;
                    }
            }
            ok[k] = good;
        }
        // 範圍內的柱子與看板底座
        for (double[] p : near) {
            int bk = -1;
            double bd = 1e9;
            for (int k = 0; k < ns; k++) {
                St P = st.get(k);
                double d = (p[0] - P.x) * (p[0] - P.x) + (p[1] - P.z) * (p[1] - P.z);
                if (d < bd) {
                    bd = d;
                    bk = k;
                }
            }
            if (bd > 50 * 50) continue;
            St P = st.get(bk);
            double v = (p[0] - P.x) * P.ox + (p[1] - P.z) * P.oz;
            if (v > vF - 1.5 && v < depth + 2) for (int k = bk - 2; k <= bk + 2; k++) if (k >= 0 && k < ns) ok[k] = false;
        }
        // 涵蓋最多想要範圍的連續空地
        int bk0 = -1, bk1 = -1;
        double bsc = 0;
        for (int k = 0; k < ns;) {
            if (!ok[k]) {
                k++;
                continue;
            }
            int e = k;
            while (e + 1 < ns && ok[e + 1]) e++;
            double ov = Math.min(st.get(e).s, d1) - Math.max(st.get(k).s, d0), sc = ov + (st.get(e).s - st.get(k).s) * 0.05;
            if (bk0 < 0 || sc > bsc) {
                bk0 = k;
                bk1 = e;
                bsc = sc;
            }
            k = e + 1;
        }
        if (bk0 < 0 || bk1 - bk0 < 2) return null;
        List<St> run = new ArrayList<>(st.subList(bk0, bk1 + 1));
        double u = 0;
        for (int k = 0; k < run.size(); k++) {
            if (k > 0) u += hyp(run.get(k).x - run.get(k - 1).x, run.get(k).z - run.get(k - 1).z);
            run.get(k).u = u;
        }
        double runL = u, len = Math.min(runL, Math.min(want, K.max));
        if (len < (o.min > 0 ? o.min : K.min)) return null;
        // 置中在想要的範圍，在空地裡
        double cu = 0;
        {
            double bd = 1e9;
            for (St P : run) {
                double d = wdist(P.s - (d0 + d1) / 2);
                if (d < bd) {
                    bd = d;
                    cu = P.u;
                }
            }
        }
        double U0 = clamp(cu - len / 2, 0, runL - len), U1 = U0 + len;
        Stand S = new Stand();
        S.kind = o.kind;
        S.K = K;
        S.side = side;
        S.off = off;
        S.c = o.c;
        S.core = o.core;
        S.label = o.label;
        S.depth = depth;
        S.vF = K.street ? -0.02 : vF;
        S.L = len;
        S.vMin = vF - 1;
        S.vMax = depth + 3;
        int i0 = run.get(0).i;
        S.vTree = -(off - (side > 0 ? T.wl[i0] : T.wr[i0]));
        S.poly = cut(run, U0, U1);
        stations(S);
        return S;
    }

    private static St lerpP(St a, St b, double t) {
        St p = new St();
        p.u = lerp(a.u, b.u, t);
        p.x = lerp(a.x, b.x, t);
        p.z = lerp(a.z, b.z, t);
        p.ox = lerp(a.ox, b.ox, t);
        p.oz = lerp(a.oz, b.oz, t);
        return p;
    }

    private static St runAt(List<St> run, double U) {
        int k = 0;
        while (k < run.size() - 2 && run.get(k + 1).u < U) k++;
        St a = run.get(k), b = run.get(k + 1);
        return lerpP(a, b, clamp((U - a.u) / Math.max(1e-6, b.u - a.u), 0, 1));
    }

    /** 站點折線在弧長 U0 到 U1 之間的部分，重新從 0 算起（原 crCut）。 */
    private static List<St> cut(List<St> run, double U0, double U1) {
        List<St> out = new ArrayList<>();
        out.add(runAt(run, U0));
        for (St P : run) if (P.u > U0 + 0.5 && P.u < U1 - 0.5) out.add(lerpP(P, P, 0));
        out.add(runAt(run, U1));
        for (St P : out) {
            P.u -= U0;
            double l = hyp(P.ox, P.oz);
            if (l == 0) l = 1;
            P.ox /= l;
            P.oz /= l;
        }
        return out;
    }

    private static St pAt(Stand S, double u) {
        List<St> poly = S.poly;
        int k = 0;
        while (k < poly.size() - 2 && poly.get(k + 1).u < u) k++;
        St a = poly.get(k), b = poly.get(k + 1);
        double t = clamp((u - a.u) / Math.max(1e-6, b.u - a.u), 0, 1);
        double ox = lerp(a.ox, b.ox, t), oz = lerp(a.oz, b.oz, t), l = hyp(ox, oz);
        if (l == 0) l = 1;
        ox /= l;
        oz /= l;
        St p = new St();
        p.u = u;
        p.x = lerp(a.x, b.x, t);
        p.z = lerp(a.z, b.z, t);
        p.ox = ox;
        p.oz = oz;
        p.tx = -S.side * oz;
        p.tz = S.side * ox;
        return p;
    }

    private static double gnd(St P, double v) {
        return TrackScene.meshGroundY(P.x + P.ox * v, P.z + P.oz * v);
    }

    /**
     * 最後的站點（原 crStations）：有座位的看台兩端是樓梯，約 19 m 一區、區間有 1.2 m 走道，站點最多相隔 5 m；
     * 每個站點的底部高度（任何一排離下面地面至少 0.6 m，沿看台平滑）。
     */
    private static void stations(Stand S) {
        Kind K = S.K;
        double L = S.L;
        boolean seated = K.rows > 0;
        List<Double> us = new ArrayList<>();
        List<String> ty = new ArrayList<>();
        double e0 = seated ? 1.6 : 0, e1 = seated ? L - 1.6 : L;
        if (seated) {
            us.add(0.0);
            ty.add("stair");
        }
        int nb = Math.max(1, (int) Math.round((e1 - e0) / 19));
        double bl = (e1 - e0) / nb;
        for (int b = 0; b < nb; b++) {
            double u = e0 + b * bl, e = u + bl;
            int k0 = us.size();
            if (seated && b > 0) {
                us.add(u);
                ty.add("aisle");
                u += 1.2;
            }
            int n = Math.max(1, (int) Math.ceil((e - u) / 5));
            for (int q = 0; q < n; q++) {
                us.add(u + q * (e - u) / n);
                ty.add("seat");
            }
            S.bays.add(k0);
            S.bays.add(us.size());
        }
        S.nb = nb;
        if (seated) {
            us.add(e1);
            ty.add("stair");
        }
        us.add(L);
        ty.add("end");
        S.st = new ArrayList<>();
        for (int k = 0; k < us.size(); k++) {
            St p = pAt(S, us.get(k));
            p.t = ty.get(k);
            S.st.add(p);
        }
        List<St> st = S.st;
        int n = st.size();
        for (int k = 0; k < n; k++) {
            St P = st.get(k);
            P.half = Math.max(k > 0 ? P.u - st.get(k - 1).u : 0, k < n - 1 ? st.get(k + 1).u - P.u : 0) / 2 + 0.4;
        }
        double[] rq = new double[n];
        for (int k = 0; k < n; k++) {
            St P = st.get(k);
            if (seated) {
                double r = gnd(P, 0);
                for (int q = 0; q < K.rows; q++) r = Math.max(r, gnd(P, (q + 0.5) * K.rowD) + 0.6 - (K.hb + q * K.rise));
                rq[k] = Math.max(r, gnd(P, S.depth + 0.4) + 0.4 - (K.hb + (K.rows - 1) * K.rise));
            } else rq[k] = Math.max(gnd(P, 0.3), gnd(P, -1));
        }
        double[] mx = new double[n];
        for (int k = 0; k < n; k++) {
            double m = -1e9;
            for (int q = -2; q <= 2; q++) m = Math.max(m, rq[(int) clamp(k + q, 0, n - 1)]);
            mx[k] = m;
        }
        for (int k = 0; k < n; k++) {
            double s = 0;
            for (int q = -2; q <= 2; q++) s += mx[(int) clamp(k + q, 0, n - 1)];
            st.get(k).y = s / 5;
        }
    }

    private static void register(Stand S) {
        for (int k = 0; k < S.st.size(); k++) {
            St P = S.st.get(k);
            int gx = (int) Math.floor(P.x / 20), gz = (int) Math.floor(P.z / 20);
            IntList l = hash.get(gx, gz);
            if (l == null) {
                l = new IntList();
                hash.put(gx, gz, l);
            }
            l.add(S.id);
            l.add(k);
        }
    }

    // ================= 幾何 =================
    /** 一個網格的頂點資料（原 crGeo）。 */
    static final class Geo {
        final FloatList p = new FloatList(), n = new FloatList(), c = new FloatList(), u = new FloatList();
        final IntList i = new IntList();
        int v, core = -1;
    }

    private static final double[] UV0 = {0.5, 0.2};

    /** 一個四邊形，翻成面向 f（原 crQuad）；uv：四組或 null（全部 0.5, 0.2）。 */
    private static void quad(Geo g, double[] a, double[] b, double[] c, double[] d, double[] col, double[] f, double[][] uv) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9) return;
        nx /= l;
        ny /= l;
        nz /= l;
        double[][] q = {a, b, c, d};
        double[][] t = uv != null ? uv : new double[][] {UV0, UV0, UV0, UV0};
        if (nx * f[0] + ny * f[1] + nz * f[2] < 0) {
            q = new double[][] {a, d, c, b};
            t = new double[][] {t[0], t[3], t[2], t[1]};
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        for (int k = 0; k < 4; k++) {
            g.p.add3(q[k][0], q[k][1], q[k][2]);
            g.n.add3(nx, ny, nz);
            if (col != null) g.c.add3(col[0], col[1], col[2]);
            g.u.add2(t[k][0], t[k][1]);
        }
        int v = g.v;
        g.i.add3(v, v + 1, v + 2);
        g.i.add3(v, v + 2, v + 3);
        g.v += 4;
    }

    private static void quad(Geo g, double[] a, double[] b, double[] c, double[] d, double[] col, double[] f) {
        quad(g, a, b, c, d, col, f, null);
    }

    private static double[][] uv4(double u0, double v0, double u1, double v1) {
        return new double[][] {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
    }

    /** 兩點之間的方柱（四面、沒有頂底；原 crBar）。 */
    private static void bar(Geo g, double[] p0, double[] p1, double w, double[] col) {
        double ax = p1[0] - p0[0], ay = p1[1] - p0[1], az = p1[2] - p0[2], l = Math.sqrt(ax * ax + ay * ay + az * az);
        if (l < 1e-6) return;
        double[] r = Math.abs(ay) / l > 0.9 ? new double[] {1, 0, 0} : new double[] {0, 1, 0};
        double[] s = {ay * r[2] - az * r[1], az * r[0] - ax * r[2], ax * r[1] - ay * r[0]};
        double sl = Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]);
        s[0] /= sl;
        s[1] /= sl;
        s[2] /= sl;
        double[] t = {(ay * s[2] - az * s[1]) / l, (az * s[0] - ax * s[2]) / l, (ax * s[1] - ay * s[0]) / l};
        double h = w / 2;
        int[][] fs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int[] ab : fs) {
            int a = ab[0], b = ab[1];
            quad(g, bc(p0, s, t, h, a - b, b + a), bc(p1, s, t, h, a - b, b + a), bc(p1, s, t, h, a + b, b - a), bc(p0, s, t, h, a + b, b - a), col,
                    new double[] {s[0] * a + t[0] * b, s[1] * a + t[1] * b, s[2] * a + t[2] * b});
        }
    }

    private static double[] bc(double[] p, double[] s, double[] t, double h, double a, double b) {
        return new double[] {p[0] + (s[0] * a + t[0] * b) * h, p[1] + (s[1] * a + t[1] * b) * h, p[2] + (s[2] * a + t[2] * b) * h};
    }

    private static final List<Three.Geometry> geos = new ArrayList<>();
    private static final List<Three.Material> mats = new ArrayList<>();
    private static final List<Three.Texture> texs = new ArrayList<>();

    /** 一個網格（原 crMesh）：extra = 額外的屬性名稱、資料、每頂點幾個。 */
    private static Three.Mesh mesh(Geo g, Three.Material mat, String[] names, FloatList[] data, int[] sizes) {
        Three.Geometry geo = Three.geometry();
        geo.setAttribute("position", Three.attrCopy(g.p.raw(), g.p.size(), 3));
        if (g.n.size() > 0) geo.setAttribute("normal", Three.attrCopy(g.n.raw(), g.n.size(), 3));
        if (g.c.size() > 0) geo.setAttribute("color", Three.attrCopy(g.c.raw(), g.c.size(), 3));
        if (g.u.size() > 0) geo.setAttribute("uv", Three.attrCopy(g.u.raw(), g.u.size(), 2));
        if (names != null) for (int k = 0; k < names.length; k++) geo.setAttribute(names[k], Three.attrCopy(data[k].raw(), data[k].size(), sizes[k]));
        Three.index(geo, g.i.raw(), g.i.size());
        if (g.n.size() == 0) geo.computeVertexNormals();
        geo.computeBoundingSphere();
        geos.add(geo);
        Three.Mesh m = Three.mesh(geo, mat);
        Three.userData(m, "crowd", 1);
        return m;
    }

    // ---- 觀眾：一個低面數的人，坐著（position）或站著（aAlt）；部位 0 腿、1 身體、2 頭、7 頭髮、3 左手、4 右手；
    // 旗子（另一個網格，只給拿旗的人）：4 旗桿、5／6 兩種顏色的旗面 ----
    private static final class Fig {
        final FloatList p = new FloatList(), n = new FloatList(), c = new FloatList(), alt = new FloatList(), part = new FloatList(), w = new FloatList();
        final IntList idx = new IntList();
        int v;

        void face(double[][] cs, double[][] as, double[] nn, int pt, double[] col, double[] ws) {
            double[] e1 = {cs[1][0] - cs[0][0], cs[1][1] - cs[0][1], cs[1][2] - cs[0][2]}, e2 = {cs[3][0] - cs[0][0], cs[3][1] - cs[0][1], cs[3][2] - cs[0][2]};
            double[] cr = {e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]};
            int[] o = cr[0] * nn[0] + cr[1] * nn[1] + cr[2] * nn[2] < 0 ? new int[] {0, 3, 2, 1} : new int[] {0, 1, 2, 3};
            for (int k : o) {
                p.add3(cs[k][0], cs[k][1], cs[k][2]);
                alt.add3(as[k][0], as[k][1], as[k][2]);
                n.add3(nn[0], nn[1], nn[2]);
                c.add3(col[0], col[1], col[2]);
                part.add(pt);
                w.add(ws != null ? ws[k] : 0);
            }
            idx.add3(v, v + 1, v + 2);
            idx.add3(v, v + 2, v + 3);
            v += 4;
        }

        /** 盒子：a 坐姿範圍、b 站姿範圍；faces：f 前（+z，朝賽道）、k 後、l 左（+x）、r 右、t 上、d 下；頂面可以是另一部位（頭髮）。 */
        void box(double[] a, double[] b, int pt, double[] col, String faces, int topPt, double[] topCol) {
            for (int q = 0; q < faces.length(); q++) {
                char fk = faces.charAt(q);
                int[][] F = FACES.get(fk);
                double[][] cs = new double[4][], as = new double[4][];
                for (int k = 0; k < 4; k++) {
                    cs[k] = new double[] {a[F[k][0]], a[2 + F[k][1]], a[4 + F[k][2]]};
                    as[k] = new double[] {b[F[k][0]], b[2 + F[k][1]], b[4 + F[k][2]]};
                }
                double[] nn = {F[4][0], F[4][1], F[4][2]};
                face(cs, as, nn, fk == 't' && topPt >= 0 ? topPt : pt, fk == 't' && topCol != null ? topCol : col, null);
            }
        }
    }

    private static final Map<Character, int[][]> FACES = new HashMap<>();

    static {
        FACES.put('f', new int[][] {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}, {0, 0, 1}});
        FACES.put('k', new int[][] {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}, {0, 0, -1}});
        FACES.put('l', new int[][] {{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {1, 1, 0}, {1, 0, 0}});
        FACES.put('r', new int[][] {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}, {-1, 0, 0}});
        FACES.put('t', new int[][] {{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}, {0, 1, 0}});
        FACES.put('d', new int[][] {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}, {0, -1, 0}});
    }

    private static double[] up(double[] B, double dy) {
        return new double[] {B[0], B[1], B[2] + dy, B[3] + dy, B[4], B[5]};
    }

    /** 一個人（或一面旗）的幾何（原 crFigure）。 */
    private static Three.Geometry figure(boolean flag) {
        Fig F = new Fig();
        double[] W = {1, 1, 1};
        if (!flag) {
            F.box(new double[] {-0.17, 0.17, 0, 0.46, -0.05, 0.4}, new double[] {-0.17, 0.17, 0, 0.88, -0.1, 0.12}, 0, W, "fklrt", -1, null);
            double[] body = {-0.21, 0.21, 0.44, 1.02, -0.13, 0.13};
            F.box(body, up(body, 0.42), 1, W, "fklrt", -1, null);
            double[] head = {-0.11, 0.11, 1.04, 1.3, -0.11, 0.11};
            F.box(head, up(head, 0.42), 2, W, "fklrt", 7, W);
            double[] la = {0.21, 0.31, 0.46, 1.0, -0.06, 0.06}, ra = {-0.31, -0.21, 0.46, 1.0, -0.06, 0.06};
            F.box(la, up(la, 0.42), 3, W, "fklrd", -1, null);
            F.box(ra, up(ra, 0.42), 4, W, "fklrd", -1, null);
        } else {
            double[] pole = {-0.285, -0.255, -0.75, 0.6, -0.015, 0.015};
            F.box(pole, up(pole, 0.42), 4, new double[] {0.8, 0.8, 0.8}, "fklr", -1, null);
            for (int h = 0; h < 2; h++) {
                double y0 = h != 0 ? -0.75 : -0.51, y1 = h != 0 ? -0.51 : -0.27;
                for (int k = 0; k < 4; k++) {
                    double x0 = -0.27 + k * 0.18, x1 = x0 + 0.18, w0 = k / 4.0, w1 = (k + 1) / 4.0;
                    double[][] cs = {{x0, y0, 0}, {x1, y0, 0}, {x1, y1, 0}, {x0, y1, 0}}, as = new double[4][];
                    for (int q = 0; q < 4; q++) as[q] = new double[] {cs[q][0], cs[q][1] + 0.42, cs[q][2]};
                    F.face(cs, as, new double[] {0, 0, 1}, 5 + h, W, new double[] {w0, w1, w1, w0});
                }
            }
        }
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(F.p.raw(), F.p.size(), 3));
        g.setAttribute("normal", Three.attrCopy(F.n.raw(), F.n.size(), 3));
        g.setAttribute("color", Three.attrCopy(F.c.raw(), F.c.size(), 3));
        g.setAttribute("aAlt", Three.attrCopy(F.alt.raw(), F.alt.size(), 3));
        g.setAttribute("aPart", Three.attrCopy(F.part.raw(), F.part.size(), 1));
        if (flag) g.setAttribute("aW", Three.attrCopy(F.w.raw(), F.w.size(), 1));
        Three.index(g, F.idx.raw(), F.idx.size());
        return g;
    }

    // 頂點著色器：姿勢（坐 → 站）、手（揮手、舉旗）、搖擺，再放到這個人的位置
    private static final String GLSL_HEAD = "attribute vec4 aPos;attribute vec4 aInf;attribute vec3 aCol;attribute vec3 aAlt;attribute float aPart;\n"
            + "#ifdef CR_FLAG\nattribute vec3 aCol2;attribute float aW;\n#endif\nuniform float uT;uniform float uEv;uniform float uLv;uniform vec4 uEx[16];\n";
    private static final String GLSL_COLOR = "#ifdef CR_FLAG\nvColor=aPart>5.5?aCol2:(aPart>4.5?aCol:color);\n#else\nfloat crH=fract(sin(aInf.x*91.7)*4375.85);\nvColor=color;\n"
            + "if(aPart<0.5)vColor*=mix(vec3(0.78,0.8,0.86),vec3(0.2,0.25,0.42),fract(crH*7.3));\n"
            + "else if(aPart<1.5||(aPart>2.5&&aPart<4.5))vColor*=aCol;\n"
            + "else if(aPart<2.5)vColor*=mix(vec3(0.86,0.6,0.44),vec3(0.2,0.11,0.07),crH*crH);\n"
            + "else vColor*=mix(vec3(0.05,0.035,0.025),vec3(0.62,0.45,0.2),step(0.8,fract(crH*13.1)));\n#endif\n";
    private static final String GLSL_MOVE = "float crPh=aInf.x;float crHold=mod(aInf.y,2.0);\n"
            + "int crSl=int(aInf.w+0.5);int crQ=crSl/4;vec4 crE4=uEx[crQ];int crR=crSl-crQ*4;\n"
            + "float crEx=crR==0?crE4.x:(crR==1?crE4.y:(crR==2?crE4.z:crE4.w));\n"
            + "float crSt=step(1.5,aInf.y),crWv=0.0;\n"
            + "if(uLv>0.5)crSt=max(crSt,smoothstep(aInf.z*0.7,aInf.z*0.7+0.25,crEx));\n"
            + "if(uLv>1.5){crWv=max(smoothstep(0.55,0.9,crEx)*step(aInf.z,0.75),uEv*step(aInf.z,1.15));crSt=max(crSt,uEv*step(aInf.z,1.0));}\n"
            + "vec3 crP=mix(position,aAlt,crSt);\n"
            + "vec3 objectNormal=normal;\n"
            + "if(aPart>2.5&&aPart<6.5){float sd=aPart>3.5?-1.0:1.0;vec3 pv=vec3(0.26*sd,1.0+0.42*crSt,0.0);float hold=aPart>3.5?crHold:0.0;\n"
            + "  float th=sd*(mix(0.12,2.5,max(hold,crWv))+crWv*0.5*sin(uT*7.0+crPh+sd)+hold*0.12*sin(uT*1.3+crPh)*step(0.5,uLv));\n"
            + "  vec3 q=crP-pv;\n"
            + "#ifdef CR_FLAG\n  if(aPart>4.5)q.z+=sin(uT*9.0-aW*3.0+crPh)*0.13*aW*step(1.5,uLv);\n#endif\n"
            + "  float c=cos(th),s=sin(th);crP=pv+vec3(q.x*c-q.y*s,q.x*s+q.y*c,q.z);\n"
            + "  objectNormal=vec3(objectNormal.x*c-objectNormal.y*s,objectNormal.x*s+objectNormal.y*c,objectNormal.z);}\n"
            + "if(uLv>0.5&&aPart>0.5)crP.x+=(crP.y-0.45)*0.05*sin(uT*1.7+crPh);\n"
            + "crP.y+=abs(sin(uT*6.0+crPh))*0.07*crWv;\n"
            + "float crC=cos(aPos.w),crS=sin(aPos.w);\n"
            + "crP=vec3(crP.x*crC+crP.z*crS,crP.y,-crP.x*crS+crP.z*crC)+aPos.xyz;\n"
            + "objectNormal=vec3(objectNormal.x*crC+objectNormal.z*crS,objectNormal.y,-objectNormal.x*crS+objectNormal.z*crC);\n";

    private static Three.Material own(Three.Material m) {
        mats.add(m);
        return m;
    }

    private static Three.Material figureMat(boolean flag) {
        Three.Material m = own(Look.pix(Three.lambert(Params.of().b("vertexColors", true).i("side", flag ? Three.DOUBLE_SIDE : 0).get())));
        CrowdGl.patch(m, U(), (flag ? "#define CR_FLAG\n" : "") + GLSL_HEAD, GLSL_COLOR, GLSL_MOVE, "vec3 transformed=crP;", flag ? "crowd-flag-1" : "crowd-people-1");
        return m;
    }

    private static Three.Material cardMat() {
        Three.Material m = own(Look.pix(Three.lambert(Params.of().o("map", texCrowd).n("alphaTest", 0.45).get())));
        CrowdGl.patch(m, U(), "attribute float aHide;attribute float aB;uniform float uT;uniform float uEv;", null, null,
                "vec3 transformed=position;transformed.y+=uEv*max(0.0,sin(uT*7.0+aB))*0.16;if(aHide>0.5)transformed=vec3(0.0);", "crowd-card-1");
        return m;
    }

    private static Three.Material poleFlagMat() {
        Three.Material m = own(Look.pix(Three.lambert(Params.of().b("vertexColors", true).i("side", Three.DOUBLE_SIDE).get())));
        CrowdGl.patch(m, U(), "attribute float aW;attribute vec3 aN;attribute float aPh;uniform float uT;uniform float uLv;", null, null,
                "vec3 transformed=position;if(uLv>1.5)transformed+=aN*(sin(uT*4.5-aW*3.2+aPh)*0.22*aW);", "crowd-poleflag-1");
        return m;
    }

    private static final int CAP = 4200, FCAP = 900;

    // ================= 建造 =================
    /** 建造時的暫存（原 crowdBuild 的 B）。 */
    private static final class Build {
        final Geo s = new Geo(), sp = new Geo(), f = new Geo(), cd = new Geo(), scr = new Geo(), pf = new Geo(), b = new Geo();
        final FloatList hide = new FloatList(), cb = new FloatList(), pw = new FloatList(), pn = new FloatList(), pph = new FloatList();
        final FloatList pos = new FloatList(), col = new FloatList(), inf = new FloatList(), fpos = new FloatList(), fcol = new FloatList(), fcol2 = new FloatList(), finf = new FloatList();
        final List<Bay> bays = new ArrayList<>();

        Geo[] all() {
            return new Geo[] {s, sp, f, cd, scr, pf, b};
        }
    }

    /** 建好的網格與狀態。 */
    private static Three.Obj3D group;
    private static Three.Mesh mS, mSp, mF, mCd, mPf, mB, mScr, mP, mFl;
    private static Canvas2D.Ctx scrCtx;
    private static Three.Texture scrTex;
    private static float[] allPos, allCol, allInf, allFPos, allFCol, allFCol2, allFInf;
    private static List<Bay> bays = new ArrayList<>();
    private static int[] sel = new int[0];
    private static String selKey = "";
    private static double selT, evT, evDur, evAmp, env, evCool, nearLv, sndT, ordT, scrT, R = 85;
    private static int cap = 1500, lead = -1, pp = -1;
    private static boolean scrRace;

    /** 放掉這條賽道的看台（換賽道時；共用貼圖保留）。 */
    static void dispose() {
        for (Three.Geometry g : geos) g.dispose();
        for (Three.Material m : mats) m.dispose();
        for (Three.Texture t : texs) t.dispose();
        geos.clear();
        mats.clear();
        texs.clear();
        group = null;
        mS = mSp = mF = mCd = mPf = mB = mScr = mP = mFl = null;
        scrCtx = null;
        scrTex = null;
        bays = new ArrayList<>();
        sel = new int[0];
        selKey = "";
        stands.clear();
        hash = new CellMap<>();
        T = null;
    }

    /** 蓋出看台（原 crowdBuild）：在場景合併之後，全部放進一個群組、跟著賽道一起釋放。 */
    static void build(Three.Obj3D G) {
        if (stands.isEmpty()) return;
        textures();
        Build B = new Build();
        String seatHex = SEAT_TRK.containsKey(def.id) ? SEAT_TRK.get(def.id) : SEAT.containsKey(def.theme) ? SEAT.get(def.theme) : "#2f6db3";
        boolean orange = "nl-1948".equals(def.id);
        for (int si = 0; si < stands.size(); si++) {
            Stand S = stands.get(si);
            if (si == nCore) for (Geo g : B.all()) g.core = g.i.size();
            // 每一區的座椅顏色：主題色，約四分之一換成車隊顏色
            S.bayTeam = new int[S.nb];
            for (int b = 0; b < S.nb; b++) S.bayTeam[b] = rnd() < 0.27 ? rndTeam() : -1;
            if (S.K.rows > 0) buildSeated(S, B, seatHex, orange);
            else if (S.K.levels != null) buildBalcony(S, B, orange);
            else buildBank(S, B, orange);
        }
        for (Geo g : B.all()) if (g.core < 0) g.core = g.i.size();
        group = Three.group();
        Mirror.mark(group); // 後照鏡不畫看台與觀眾（3.3）
        mS = add(mesh(B.s, own(Look.pix(Three.lambert(Params.of().o("map", texSeat).b("vertexColors", true).get()))), null, null, null), B.s);
        mSp = add(mesh(B.sp, own(Look.pix(Three.lambert(Params.of().o("map", texSpon).get()))), null, null, null), B.sp);
        mF = add(mesh(B.f, own(Look.thin(Three.basic(Params.of().o("map", Gfx.texFence).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get()))), null, null, null), B.f);
        mCd = add(mesh(B.cd, cardMat(), new String[] {"aHide", "aB"}, new FloatList[] {B.hide, B.cb}, new int[] {1, 1}), B.cd);
        mPf = add(mesh(B.pf, poleFlagMat(), new String[] {"aW", "aN", "aPh"}, new FloatList[] {B.pw, B.pn, B.pph}, new int[] {1, 3, 1}), B.pf);
        if (B.b.i.size() > 0) mB = add(mesh(B.b, TrackScene.groundMat, null, null, null), B.b);
        // 大螢幕：顯示名次與圈數的畫布（不時更新）
        if (B.scr.i.size() > 0) {
            Dom.El cv = Canvas2D.canvas(512, 288);
            scrCtx = Canvas2D.ctx(cv);
            scrTex = Three.canvasTexture(cv);
            scrTex.setEncoding(Three.SRGB_ENCODING);
            texs.add(scrTex);
            mScr = add(mesh(B.scr, own(Look.glow(Three.basic(Params.of().o("map", scrTex).get()))), null, null, null), B.scr);
            screenDraw(true, null);
        }
        // 鏡頭附近的觀眾與旗子：實例化，從範圍內的區塊重新填（select）
        allPos = copy(B.pos);
        allCol = copy(B.col);
        allInf = copy(B.inf);
        allFPos = copy(B.fpos);
        allFCol = copy(B.fcol);
        allFCol2 = copy(B.fcol2);
        allFInf = copy(B.finf);
        mP = figures(false, CAP);
        mFl = figures(true, FCAP);
        bays = B.bays;
        sel = new int[0];
        selKey = "";
        selT = evT = env = evCool = nearLv = sndT = ordT = scrT = 0;
        lead = -1;
        pp = -1;
        scrRace = false;
        G.add(group);
        gfx();
    }

    private static float[] copy(FloatList l) {
        return Arrays.copyOf(l.raw(), l.size());
    }

    private static Three.Mesh add(Three.Mesh m, Geo g) {
        if (g.i.size() > 0) {
            Three.userData(m, "core", g.core);
            group.add(m);
            return m;
        }
        return null;
    }

    private static Three.Mesh figures(boolean flag, int capN) {
        Three.Geometry base = figure(flag), g = CrowdGl.instGeo(base, capN, flag);
        geos.add(g);
        Three.Mesh m = Three.mesh(g, figureMat(flag));
        m.setFrustumCulled(false);
        m.setVisible(false);
        Three.userData(m, "crowd", 1);
        group.add(m);
        return m;
    }

    private static int coreOf(Three.Mesh m) {
        return (int) Three.userNum(m, "core");
    }

    /** 一區觀眾開始（原 crBayStart）。 */
    private static Bay bayStart(Build B, Stand S, double x, double y, double z, double fx, double fz, double al) {
        Bay b = new Bay();
        b.x = x;
        b.y = y;
        b.z = z;
        b.fx = fx;
        b.fz = fz;
        b.al = al;
        b.half = Math.max(al, S.depth * 0.5) + 2;
        b.p0 = B.pos.size() / 4;
        b.f0 = B.fpos.size() / 4;
        b.c0 = B.hide.size();
        b.big = "main".equals(S.kind) || "mainS".equals(S.kind) ? 1 : "big".equals(S.kind) ? 0.85 : 0.6;
        b.core = S.core;
        B.bays.add(b);
        return b;
    }

    private static void bayEnd(Build B, Bay b) {
        b.p1 = B.pos.size() / 4;
        b.f1 = B.fpos.size() / 4;
        b.c1 = B.hide.size();
        b.np = b.p1 - b.p0;
        b.nf = b.f1 - b.f0;
    }

    /** 一個人：位置、朝向、衣服顏色，以及 [相位, 拿旗（+2 = 一直站著）, 多容易站起來, 近處區塊的編號]（原 crPerson）。 */
    private static void person(Build B, double x, double y, double z, double h, int tm, boolean standing, double holdP, boolean orange) {
        Team t = tm >= 0 ? team(tm) : null;
        double r = rnd();
        String hex = orange && r < 0.4 ? "#f07a12" : t != null && r < 0.55 ? t.base : r < 0.75 ? team(rndTeam()).base : SHIRT[(int) (rnd() * SHIRT.length)];
        boolean hold = rnd() < holdP;
        double ph = rnd() * 6.283;
        B.pos.add3(x, y, z);
        B.pos.add(h);
        double[] c = lin(hex);
        B.col.add3(c[0], c[1], c[2]);
        B.inf.add3(ph, (hold ? 1 : 0) + (standing ? 2 : 0), rnd() * 1.3);
        B.inf.add(0);
        if (hold) {
            Team ft = t != null ? t : team(rndTeam());
            B.fpos.add3(x, y, z);
            B.fpos.add(h);
            double[] a = lin(ft.base), b = lin(ft.acc);
            B.fcol.add3(a[0], a[1], a[2]);
            B.fcol2.add3(b[0], b[1], b[2]);
            B.finf.add3(ph, 1 + (standing ? 2 : 0), 0);
            B.finf.add(0);
        }
    }

    /** 一張直立的人形卡片（一排的一段），站點 A 到 B、往外 v 公尺、底部高 y0a／y0b、第 band 條（原 crCard）。 */
    private static void card(Build B, St A, St Bq, double v, double y0a, double y0b, int band, double uo, double[] f) {
        double H = 1.7;
        double[] pa = {A.x + A.ox * v, y0a, A.z + A.oz * v}, pb = {Bq.x + Bq.ox * v, y0b, Bq.z + Bq.oz * v};
        double u0 = (A.u + uo) / 6, u1 = (Bq.u + uo) / 6, v0 = 1 - (band + 1) / 4.0 + 0.004, v1 = 1 - band / 4.0 - 0.004;
        quad(B.cd, pa, pb, new double[] {pb[0], y0b + H, pb[2]}, new double[] {pa[0], y0a + H, pa[2]}, null, f, uv4(u0, v0, u1, v1));
        double ph = rnd() * 6.283;
        for (int k = 0; k < 4; k++) {
            B.hide.add(0);
            B.cb.add(ph);
        }
    }

    private static int band(double fill) {
        return fill >= 0.86 ? 0 : fill >= 0.76 ? 1 : fill >= 0.64 ? 2 : 3;
    }

    /** 旗桿：從地面往上 h 公尺，旗面 1.7 × 1.05 沿 (dx, dz) 方向（原 crPoleFlag）。 */
    private static void poleFlag(Build B, double x, double y, double z, double dx, double dz, double h, String c1, String c2) {
        Geo g = B.pf;
        int v0 = g.v;
        bar(g, new double[] {x, y - 0.3, z}, new double[] {x, y + h, z}, 0.12, lin("#c9ced3"));
        for (int k = g.v - v0; k > 0; k--) {
            B.pw.add(0);
            B.pn.add3(0, 0, 0);
            B.pph.add(0);
        }
        double nx = -dz, nz = dx, ph = rnd() * 6.283;
        for (int s = 0; s < 4; s++)
            for (int r = 0; r < 2; r++) {
                double a0 = 0.12 + s * 0.425, a1 = a0 + 0.425, y0 = y + h - 0.05 - (r + 1) * 0.52, y1 = y0 + 0.52;
                int vb = g.v;
                quad(g, new double[] {x + dx * a0, y0, z + dz * a0}, new double[] {x + dx * a1, y0, z + dz * a1}, new double[] {x + dx * a1, y1, z + dz * a1},
                        new double[] {x + dx * a0, y1, z + dz * a0}, lin(r != 0 ? c2 : c1), new double[] {nx, 0, nz});
                int wq = g.p.size() / 3 - vb;
                for (int k = 0; k < wq; k++) {
                    double px = g.p.get((vb + k) * 3) - x, pz = g.p.get((vb + k) * 3 + 2) - z;
                    B.pw.add(hyp(px, pz) / 1.82);
                    B.pn.add3(nx, 0, nz);
                    B.pph.add(ph);
                }
            }
    }

    private static double[] P(St s, double v, double h) {
        return new double[] {s.x + s.ox * v, s.y + h, s.z + s.oz * v};
    }

    private static double[] Pa(St s, double v, double y) {
        return new double[] {s.x + s.ox * v, y, s.z + s.oz * v};
    }

    private static final double[] UP = {0, 1, 0}, DN = {0, -1, 0};

    private static int bayOf(Stand S, int k) {
        for (int b = 0; b < S.nb; b++) if (k >= S.bays.get(b * 2) && k < S.bays.get(b * 2 + 1)) return b;
        return 0;
    }

    /**
     * 有座位的看台（原 crBuildSeated）：前牆、有彩色座椅的階梯、走道、後牆與後板、側牆、兩端的樓梯、鋼柱與斜撐、
     * 防護網、贊助看板；主看台另有頂棚、旗桿與大螢幕。
     */
    private static void buildSeated(Stand S, Build B, String seatHex, boolean orange) {
        Kind K = S.K;
        List<St> st = S.st;
        int R = K.rows, n = st.size();
        double D = K.rowD, RS = K.rise, HB = K.hb, depth = S.depth, Htop = HB + (R - 1) * RS;
        Geo g = B.s;
        double[] cTread = lin("#a9adb1"), cRiser = lin("#80868c"), cFront = lin("#c9ccd0"), cBack = lin("#59616b"), cSteel = lin("#6f7a86"), cAisle = lin("#c4c7ca"),
                cPanel = lin("main".equals(S.kind) || "mainS".equals(S.kind) ? "#1d2733" : "#2b3440"), cRoof = lin("#e4e7ea"), cRoofU = lin("#8f979f"), cRail = lin("#d5d9dd");
        double[][] seatCol = new double[S.nb][];
        for (int b = 0; b < S.nb; b++) seatCol[b] = lin(S.bayTeam[b] >= 0 ? team(S.bayTeam[b]).base : seatHex);
        boolean roof = K.roof;
        double BP = roof ? 4.8 : 1.8, roofB = Htop + BP, roofF = roofB + 1.1, vR0 = depth + 0.5, vR1 = depth * 0.3;
        for (int k = 0; k < n - 1; k++) {
            St a = st.get(k), b = st.get(k + 1);
            String t = a.t;
            double[] f = {-(a.ox + b.ox), 0, -(a.oz + b.oz)}, o = {a.ox + b.ox, 0, a.oz + b.oz};
            // 前面的防護網（另一個透明網格），街道看台則在前牆上方
            {
                double u0 = a.u / 1.3, u1 = b.u / 1.3;
                if (K.street) quad(B.f, P(a, -0.02, HB + 0.95), P(b, -0.02, HB + 0.95), P(b, -0.02, HB + 3.2), P(a, -0.02, HB + 3.2), null, f, uv4(u0, 0, u1, 1.75));
                else {
                    double ga = gnd(a, S.vF), gb = gnd(b, S.vF);
                    quad(B.f, Pa(a, S.vF, ga - 0.2), Pa(b, S.vF, gb - 0.2), Pa(b, S.vF, gb + 4.6), Pa(a, S.vF, ga + 4.6), null, f, uv4(u0, 0, u1, 3.75));
                }
            }
            if ("stair".equals(t)) {
                stair(S, B, k, k == 0 ? -1 : 1, Htop);
                continue;
            }
            double lw = low(a, b, 0);
            // 前牆到第一排，上面一道矮牆
            quad(g, Pa(a, 0, lw), Pa(b, 0, lw), P(b, 0, HB + 0.95), P(a, 0, HB + 0.95), cFront, f);
            quad(g, P(a, 0, HB + 0.95), P(b, 0, HB + 0.95), P(b, 0.18, HB + 0.95), P(a, 0.18, HB + 0.95), cRail, UP);
            quad(g, P(a, 0.18, HB), P(b, 0.18, HB), P(b, 0.18, HB + 0.95), P(a, 0.18, HB + 0.95), cRail, o);
            for (int r = 0; r < R; r++) {
                double va = r * D, vb = va + D, h = HB + r * RS;
                quad(g, P(a, va, h), P(b, va, h), P(b, vb, h), P(a, vb, h), "aisle".equals(t) ? cAisle : cTread, UP);
                if (r > 0) quad(g, P(a, va, h - RS), P(b, va, h - RS), P(b, va, h), P(a, va, h), "aisle".equals(t) ? cTread : cRiser, f);
                if ("seat".equals(t)) {
                    double[] col = seatCol[bayOf(S, k)];
                    double u0 = a.u / 0.55, u1 = b.u / 0.55;
                    quad(g, P(a, va + 0.3, h), P(b, va + 0.3, h), P(b, va + 0.3, h + 0.42), P(a, va + 0.3, h + 0.42), col, f, uv4(u0, .56, u1, .7));
                    quad(g, P(a, va + 0.3, h + 0.42), P(b, va + 0.3, h + 0.42), P(b, va + 0.64, h + 0.42), P(a, va + 0.64, h + 0.42), col, UP, uv4(u0, .7, u1, .8));
                    quad(g, P(a, va + 0.64, h + 0.42), P(b, va + 0.64, h + 0.42), P(b, va + 0.64, h + 0.84), P(a, va + 0.64, h + 0.84), col, f, uv4(u0, .8, u1, .94));
                }
            }
            // 後牆（地面到最高一排）與最高一排上面的後板
            double lb = low(a, b, depth);
            quad(g, Pa(a, depth, lb), Pa(b, depth, lb), P(b, depth, roofB), P(a, depth, roofB), cBack, o);
            quad(g, P(a, depth, Htop), P(b, depth, Htop), P(b, depth, roofB), P(a, depth, roofB), cPanel, f);
            if (!roof) quad(g, P(a, depth, roofB), P(b, depth, roofB), P(b, depth + 0.25, roofB), P(a, depth + 0.25, roofB), cPanel, UP);
            else {
                double fr = roofF + 0.35;
                quad(g, P(a, vR1, fr), P(b, vR1, fr), P(b, vR0, roofB + 0.35), P(a, vR0, roofB + 0.35), cRoof, UP);
                quad(g, P(a, vR1, roofF), P(b, vR1, roofF), P(b, vR0, roofB), P(a, vR0, roofB), cRoofU, DN);
                quad(g, P(a, vR1, roofF - 1.4), P(b, vR1, roofF - 1.4), P(b, vR1, fr + 0.15), P(a, vR1, fr + 0.15), cPanel, f);
                quad(g, P(a, vR1, roofF - 1.4), P(b, vR1, roofF - 1.4), P(b, vR1 + 0.3, roofF - 1.4), P(a, vR1 + 0.3, roofF - 1.4), cPanel, DN);
                quad(g, P(a, vR0, roofB), P(b, vR0, roofB), P(b, vR0, roofB + 0.35), P(a, vR0, roofB + 0.35), cPanel, o);
            }
            // 前牆上的贊助看板（頂棚前緣也有）
            {
                // 兩段一面：上下緣取兩段共同的範圍，才不會在中間錯開
                int p0 = k >> 1 << 1, p1 = Math.min(p0 + 2, n - 1);
                while ("stair".equals(st.get(p0).t)) p0++;
                while ("stair".equals(st.get(p1 - 1).t)) p1--;
                double gl = -1e9, ya = 1e9;
                for (int q = p0; q <= p1; q++) {
                    gl = Math.max(gl, gnd(st.get(q), 0) + 0.3);
                    ya = Math.min(ya, st.get(q).y + HB - 0.25);
                }
                int bd = (S.id * 3 + (k >> 1)) % 8;
                double u0 = adU(st, p0, p1, a), u1 = adU(st, p0, p1, b), v0 = 1 - (bd + 1) / 8.0 + 0.01, v1 = 1 - bd / 8.0 - 0.01;
                if (ya - gl > 0.7) quad(B.sp, Pa(a, -0.03, gl), Pa(b, -0.03, gl), Pa(b, -0.03, ya), Pa(a, -0.03, ya), null, f, uv4(u0, v0, u1, v1));
                if (roof) {
                    int b2 = (bd + 3) % 8;
                    double w0 = 1 - (b2 + 1) / 8.0 + 0.01, w1 = 1 - b2 / 8.0 - 0.01;
                    quad(B.sp, P(a, vR1 - 0.03, roofF - 1.25), P(b, vR1 - 0.03, roofF - 1.25), P(b, vR1 - 0.03, roofF + 0.35), P(a, vR1 - 0.03, roofF + 0.35), null, f, uv4(u0, w0, u1, w1));
                }
            }
        }
        // 座位結束處的側牆（樓梯旁邊）
        for (int[] kd : new int[][] {{1, -1}, {n - 2, 1}}) {
            St a = st.get(kd[0]);
            int dir = kd[1];
            double[] Tn = {a.tx * dir, 0, a.tz * dir};
            for (int r = 0; r < R; r++) {
                double va = r * D, vb = va + D, h = HB + r * RS, lo = Math.min(gnd(a, va), gnd(a, vb)) - 0.4;
                quad(g, Pa(a, va, lo), Pa(a, vb, lo), P(a, vb, h), P(a, va, h), cFront, Tn);
            }
            quad(g, Pa(a, -0.01, gnd(a, 0) - 0.4), Pa(a, 0.18, gnd(a, 0) - 0.4), P(a, 0.18, HB + 0.95), P(a, -0.01, HB + 0.95), cFront, Tn);
            quad(g, P(a, depth - 0.01, Htop), P(a, depth + 0.01, Htop), P(a, depth + 0.01, roofB), P(a, depth - 0.01, roofB), cPanel, Tn);
        }
        // 鋼構：每一區與兩端在後牆的柱子（一直到頂棚的桅杆），柱子之間 X 形斜撐
        IntList cols = new IntList();
        cols.add(1);
        for (int b = 1; b < S.nb; b++) cols.add(S.bays.get(b * 2));
        cols.add(n - 2);
        for (int q = 0; q < cols.size(); q++) {
            St a = st.get(cols.get(q));
            double top = roof ? roofB + 4.5 : roofB + 0.2, gk = gnd(a, depth + 0.3) - 0.3;
            bar(g, Pa(a, depth + 0.3, gk), P(a, depth + 0.3, top), 0.45, cSteel);
            if (roof) bar(g, P(a, depth + 0.3, top), P(a, vR1 + 1.0, roofF + 0.4), 0.16, cSteel);
            if (q > 0) {
                St a0 = st.get(cols.get(q - 1));
                double g0 = gnd(a0, depth + 0.45) + 0.6, g1 = gnd(a, depth + 0.45) + 0.6;
                bar(g, Pa(a0, depth + 0.45, g0), P(a, depth + 0.45, Htop - 0.5), 0.16, cSteel);
                bar(g, P(a0, depth + 0.45, Htop - 0.5), Pa(a, depth + 0.45, g1), 0.16, cSteel);
            }
        }
        // 防護網的柱子
        if (!K.street) for (int k = 0; k < n; k += 2) {
            St a = st.get(k);
            double gk = gnd(a, S.vF);
            bar(g, Pa(a, S.vF, gk - 0.3), Pa(a, S.vF, gk + 4.7), 0.12, cSteel);
        }
        else for (int k = 0; k < n; k += 2) bar(g, P(st.get(k), -0.02, HB + 0.95), P(st.get(k), -0.02, HB + 3.25), 0.08, cSteel);
        // 頂棚前緣的大螢幕（面向賽道），頂棚後面一排旗子
        if (roof) {
            double[] scr = S.L >= 230 ? new double[] {0.27, 0.73} : new double[] {0.5};
            for (double fu : scr) {
                int kc = 0;
                double bd = 1e9;
                for (int k = 0; k < n; k++) {
                    double d = Math.abs(st.get(k).u - S.L * fu);
                    if (d < bd) {
                        bd = d;
                        kc = k;
                    }
                }
                St q = st.get(kc);
                double[] f = {-q.ox, 0, -q.oz};
                double base = q.y + roofF + 0.35, va = vR1 + 1.0, vb = vR1 + 1.8, y0 = base + 0.5, y1 = base + 9.6;
                // 外框（深色盒子）架在兩支腳上，畫面在前面
                quad(g, E(q, -8, va, y0), E(q, 8, va, y0), E(q, 8, va, y1), E(q, -8, va, y1), cPanel, f);
                quad(g, E(q, -8, vb, y0), E(q, 8, vb, y0), E(q, 8, vb, y1), E(q, -8, vb, y1), cPanel, new double[] {-f[0], 0, -f[2]});
                quad(g, E(q, -8, va, y1), E(q, 8, va, y1), E(q, 8, vb, y1), E(q, -8, vb, y1), cPanel, UP);
                quad(g, E(q, -8, va, y0), E(q, 8, va, y0), E(q, 8, vb, y0), E(q, -8, vb, y0), cPanel, DN);
                quad(g, E(q, -8, va, y0), E(q, -8, vb, y0), E(q, -8, vb, y1), E(q, -8, va, y1), cPanel, new double[] {-q.tx, 0, -q.tz});
                quad(g, E(q, 8, va, y0), E(q, 8, vb, y0), E(q, 8, vb, y1), E(q, 8, va, y1), cPanel, new double[] {q.tx, 0, q.tz});
                for (double m : new double[] {-5, 5}) bar(g, E(q, m, vR1 + 1.4, base - 0.2), E(q, m, vR1 + 1.4, y0 + 0.1), 0.3, cSteel);
                quad(B.scr, E(q, -7.6, va - 0.03, base + 0.9), E(q, 7.6, va - 0.03, base + 0.9), E(q, 7.6, va - 0.03, base + 9.2), E(q, -7.6, va - 0.03, base + 9.2), null, f,
                        uv4(0, 0, 1, 1));
            }
            for (int k = 2; k < n - 2; k += 5) {
                St q = st.get(k);
                double y = q.y + roofB + 0.35, x = q.x + q.ox * (vR0 - 0.6), z = q.z + q.oz * (vR0 - 0.6);
                Team t = team((k / 5) % Team.ALL.length);
                poleFlag(B, x, y + 0.3, z, q.tx, q.tz, 4.2, t.base, t.acc);
            }
        } else if ("big".equals(S.kind)) for (int k = 2; k < n - 2; k += 6) {
            St q = st.get(k);
            Team t = team((k / 6) % Team.ALL.length);
            poleFlag(B, q.x + q.ox * (depth + 0.12), q.y + roofB, q.z + q.oz * (depth + 0.12), q.tx, q.tz, 3.6, t.base, t.acc);
        }
        // 觀眾與遠處的卡片，一區一區
        double hold = "main".equals(S.kind) || "mainS".equals(S.kind) ? 0.05 : 0.04;
        for (int bi = 0; bi < S.nb; bi++) {
            int ka = S.bays.get(bi * 2), kb = Math.min(S.bays.get(bi * 2 + 1), n - 1);
            St qa = st.get(ka), qb = st.get(kb), mid = st.get((ka + kb) / 2);
            Bay bay = bayStart(B, S, mid.x + mid.ox * depth * 0.5, mid.y + HB + R * RS * 0.5, mid.z + mid.oz * depth * 0.5, mid.x, mid.z, (qb.u - qa.u) / 2);
            for (int k = ka; k < kb; k++) {
                if (!"seat".equals(st.get(k).t)) continue;
                St A = st.get(k), Bq = st.get(k + 1);
                double len = Bq.u - A.u;
                int m = Math.max(1, (int) Math.round(len / 0.55));
                double[] f = {-(A.ox + Bq.ox), 0, -(A.oz + Bq.oz)};
                for (int r = 0; r < R; r++) {
                    double v = r * D + 0.48, h = HB + r * RS, fill = clamp(K.fill + 0.06 - 0.12 * r / R, 0.55, 0.95);
                    for (int q = 0; q < m; q++) {
                        if (rnd() > fill) continue;
                        double t = (q + 0.5) / m, ox = lerp(A.ox, Bq.ox, t), oz = lerp(A.oz, Bq.oz, t);
                        person(B, lerp(A.x, Bq.x, t) + ox * v, lerp(A.y, Bq.y, t) + h, lerp(A.z, Bq.z, t) + oz * v, Math.atan2(-ox, -oz) + (rnd() - 0.5) * 0.2, S.bayTeam[bi], false, hold, orange);
                    }
                    card(B, A, Bq, v, A.y + h - 0.05, Bq.y + h - 0.05, band(fill), r * 1.37, f);
                }
            }
            bayEnd(B, bay);
        }
    }

    private static double[] E(St q, double m, double v, double y) {
        return new double[] {q.x + q.ox * v + q.tx * m, y, q.z + q.oz * v + q.tz * m};
    }

    /** 兩個站點之間、往外 v 公尺處最低的地面再低 0.4 m（牆埋進地裡）。 */
    private static double low(St a, St b, double v) {
        double gm = TrackScene.meshGroundY((a.x + b.x) / 2 + (a.ox + b.ox) / 2 * v, (a.z + b.z) / 2 + (a.oz + b.oz) / 2 * v);
        return Math.min(gnd(a, v), Math.min(gnd(b, v), gm)) - 0.4;
    }

    /** 一端的樓梯（dir -1 起點、+1 終點）：從前面的地面到最高一排，外側有側板、支柱與扶手（原 crStair）。 */
    private static void stair(Stand S, Build B, int k, int dir, double Htop) {
        List<St> st = S.st;
        Geo g = B.s;
        St a = st.get(k), b = st.get(k + 1);
        double yS = (a.y + b.y) / 2, depth = S.depth;
        double[] F = {-(a.ox + b.ox), 0, -(a.oz + b.oz)};
        double v0 = -0.6, v1 = depth, yb = Math.min(gnd(a, v0), gnd(b, v0)), yt = yS + Htop, d = yt - yb;
        int ns = Math.max(2, (int) Math.ceil(d / 0.3));
        double gq = (v1 - v0) / ns;
        double[] cSt = lin("#b4b8bc"), cSr = lin("#8a9096"), cSteel = lin("#6f7a86");
        for (int q = 0; q < ns; q++) {
            double va = v0 + q * gq, vb = va + gq, ya = yb + (q + 1) * d / ns, yp = yb + q * d / ns;
            quad(g, Pa(a, va, ya), Pa(b, va, ya), Pa(b, vb, ya), Pa(a, vb, ya), cSt, UP);
            quad(g, Pa(a, va, yp), Pa(b, va, yp), Pa(b, va, ya), Pa(a, va, ya), cSr, F);
        }
        St e = dir < 0 ? a : b;
        double[] Tn = {e.tx * dir, 0, e.tz * dir};
        double step = d / ns;
        quad(g, Pa(e, v0, yb + step), Pa(e, v1, yt), Pa(e, v1, yt - 0.7), Pa(e, v0, yb - 0.4), cSteel, Tn);
        for (double fr : new double[] {0.33, 0.66, 1}) {
            double v = v0 + (v1 - v0) * fr, y = yb + d * fr - 0.7;
            bar(g, Pa(e, v - 0.15, gnd(e, v) - 0.3), Pa(e, v - 0.15, y), 0.22, cSteel);
        }
        bar(g, Pa(e, v0, yb + step + 1.0), Pa(e, v1, yt + 1.0), 0.07, cSteel);
        bar(g, Pa(e, v0, yb + step), Pa(e, v0, yb + step + 1.0), 0.07, cSteel);
        bar(g, Pa(e, v1, yt), Pa(e, v1, yt + 1.0), 0.07, cSteel);
    }

    /** 從賽道看過去，沿看台的方向是往右（1）還是往左（-1）；往左時看板的貼圖反著取，字才不會左右相反。 */
    private static double side(St a) {
        return a.tz * a.ox - a.tx * a.oz >= 0 ? 1 : -1;
    }

    /** 看板貼圖的橫向位置：站點 p0 到 p1 是一面看板，剛好放一個完整的名字（貼圖的左半）。 */
    private static double adU(List<St> st, int p0, int p1, St a) {
        double f = (a.u - st.get(p0).u) / Math.max(1e-6, st.get(p1).u - st.get(p0).u);
        return .5 * (side(a) > 0 ? f : 1 - f);
    }

    /** 看台上弧長 u 處的位置與方向（原 crFrame）。 */
    private static St frame(List<St> st, double u) {
        int k = 0;
        while (k < st.size() - 2 && st.get(k + 1).u < u) k++;
        St a = st.get(k), b = st.get(k + 1);
        double t = clamp((u - a.u) / Math.max(1e-6, b.u - a.u), 0, 1);
        double ox = lerp(a.ox, b.ox, t), oz = lerp(a.oz, b.oz, t), l = hyp(ox, oz);
        if (l == 0) l = 1;
        St p = new St();
        p.x = lerp(a.x, b.x, t);
        p.z = lerp(a.z, b.z, t);
        p.y = lerp(a.y, b.y, t);
        p.ox = ox / l;
        p.oz = oz / l;
        p.tx = lerp(a.tx, b.tx, t);
        p.tz = lerp(a.tz, b.tz, t);
        return p;
    }

    /** 草坡（原 crBuildBank）：離賽道越遠越高的土堤、坐在坡上的人、陽傘、旗桿，前面一道矮防護網。 */
    private static void buildBank(Stand S, Build B, boolean orange) {
        Kind K = S.K;
        List<St> st = S.st;
        double D = K.depth, H = K.crest, L = S.L;
        int n = st.size();
        double[] vs = {-1.5, 0, 2.5, 5, 7.5, 10, 12.5, D - 4, D - 2, D};
        Geo g = B.b;
        int base = g.v;
        for (St P : st)
            for (double v : vs) {
                double x = P.x + P.ox * v, z = P.z + P.oz * v;
                g.p.add3(x, bankSurf(K, L, x, z, P.u, v), z);
                g.u.add2(x / 50, z / 50);
            }
        g.v += n * vs.length;
        int W = vs.length;
        for (int k = 0; k < n - 1; k++)
            for (int q = 0; q < W - 1; q++) {
                int a = base + k * W + q, b = a + W;
                // 繞向讓表面朝上
                double ax = g.p.get(a * 3), az = g.p.get(a * 3 + 2), bx = g.p.get(b * 3), bz = g.p.get(b * 3 + 2), cx = g.p.get((a + 1) * 3), cz = g.p.get((a + 1) * 3 + 2);
                boolean up = (bx - ax) * (cz - az) - (bz - az) * (cx - ax) < 0;
                if (up) {
                    g.i.add3(a, b, a + 1);
                    g.i.add3(a + 1, b, b + 1);
                } else {
                    g.i.add3(a, a + 1, b);
                    g.i.add3(a + 1, b + 1, b);
                }
            }
        // 矮防護網與柱子
        double[] cSteel = lin("#6f7a86");
        double vF = -2.4;
        for (int k = 0; k < n - 1; k++) {
            St A = st.get(k), Bq = st.get(k + 1);
            double ga = TrackScene.meshGroundY(A.x + A.ox * vF, A.z + A.oz * vF), gb = TrackScene.meshGroundY(Bq.x + Bq.ox * vF, Bq.z + Bq.oz * vF), u0 = A.u / 1.3, u1 = Bq.u / 1.3;
            quad(B.f, new double[] {A.x + A.ox * vF, ga - 0.2, A.z + A.oz * vF}, new double[] {Bq.x + Bq.ox * vF, gb - 0.2, Bq.z + Bq.oz * vF},
                    new double[] {Bq.x + Bq.ox * vF, gb + 2.6, Bq.z + Bq.oz * vF}, new double[] {A.x + A.ox * vF, ga + 2.6, A.z + A.oz * vF}, null, new double[] {-A.ox, 0, -A.oz},
                    uv4(u0, 0, u1, 2.05));
        }
        for (int k = 0; k < n; k += 2) {
            St A = st.get(k);
            double x = A.x + A.ox * vF, z = A.z + A.oz * vF, y = TrackScene.meshGroundY(x, z);
            bar(B.s, new double[] {x, y - 0.3, z}, new double[] {x, y + 2.7, z}, 0.1, cSteel);
        }
        // 陽傘，然後是人（不在陽傘柱子上），最後是坡頂的旗桿
        List<double[]> umb = new ArrayList<>();
        String[] UC = {"#d4282c", "#f2b33d", "#1e6fd9", "#ffffff", "#1f5a3d", "#ee7417"};
        for (double u = 6; u < L - 6; u += 7 + rnd() * 6) {
            double v = 4 + rnd() * (D - 11);
            St q = frame(st, u);
            double x = q.x + q.ox * v, z = q.z + q.oz * v, y = bankSurf(K, L, x, z, u, v);
            umb.add(new double[] {x, z});
            bar(B.s, new double[] {x, y - 0.2, z}, new double[] {x, y + 2.4, z}, 0.06, lin("#d9dde1"));
            double[] c1 = lin(UC[(int) (rnd() * UC.length)]), c2 = lin(UC[(int) (rnd() * UC.length)]);
            for (int s = 0; s < 8; s++) {
                double a0 = s / 8.0 * Math.PI * 2, a1 = (s + 1) / 8.0 * Math.PI * 2, r = 1.25;
                double[] p0 = {x + Math.cos(a0) * r, y + 2.2, z + Math.sin(a0) * r}, p1 = {x + Math.cos(a1) * r, y + 2.2, z + Math.sin(a1) * r}, tp = {x, y + 2.7, z};
                quad(B.s, p0, p1, tp, tp, s % 2 != 0 ? c1 : c2, UP);
                quad(B.s, p0, p1, tp, tp, s % 2 != 0 ? c1 : c2, DN);
            }
        }
        for (int bi = 0; bi < S.nb; bi++) {
            int ka = S.bays.get(bi * 2), kb = Math.min(S.bays.get(bi * 2 + 1), n - 1);
            St qa = st.get(ka), qb = st.get(kb), mid = st.get((ka + kb) / 2);
            Bay bay = bayStart(B, S, mid.x + mid.ox * D * 0.45, TrackScene.meshGroundY(mid.x, mid.z) + H * 0.5, mid.z + mid.oz * D * 0.45, mid.x, mid.z, (qb.u - qa.u) / 2);
            for (double v = 1.5; v < D - 5; v += 1.5) {
                for (int k = ka; k < kb; k++) {
                    St A = st.get(k), Bq = st.get(k + 1);
                    double len = Bq.u - A.u;
                    int m = Math.max(1, (int) Math.round(len / 0.85));
                    for (int q = 0; q < m; q++) {
                        double u = lerp(A.u, Bq.u, (q + 0.5 + (rnd() - 0.5) * 0.5) / m);
                        if (rnd() > K.fill * Math.min(1, tap(L, u) * 1.4)) continue;
                        double vv = v + (rnd() - 0.5) * 0.6;
                        St fr = frame(st, u);
                        double x = fr.x + fr.ox * vv, z = fr.z + fr.oz * vv;
                        boolean hit = false;
                        for (double[] p : umb) if ((p[0] - x) * (p[0] - x) + (p[1] - z) * (p[1] - z) < 1.1) hit = true;
                        if (hit) continue;
                        person(B, x, bankSurf(K, L, x, z, u, vv) - 0.22, z, Math.atan2(-fr.ox, -fr.oz) + (rnd() - 0.5) * 0.5, S.bayTeam[bi], false, 0.06, orange);
                    }
                    double xa = A.x + A.ox * v, za = A.z + A.oz * v, xb = Bq.x + Bq.ox * v, zb = Bq.z + Bq.oz * v;
                    card(B, A, Bq, v, bankSurf(K, L, xa, za, A.u, v) - 0.25, bankSurf(K, L, xb, zb, Bq.u, v) - 0.25, 3, v * 1.9, new double[] {-A.ox, 0, -A.oz});
                }
            }
            bayEnd(B, bay);
        }
        for (double u = 10; u < L - 8; u += 14) {
            St q = frame(st, u);
            double v = D - 3.2, x = q.x + q.ox * v, z = q.z + q.oz * v;
            Team t = team(rndTeam());
            poleFlag(B, x, bankSurf(K, L, x, z, u, v), z, q.tx, q.tz, 5, t.base, t.acc);
        }
    }

    private static double tap(double L, double u) {
        return clamp(Math.min(u, L - u) / 8, 0, 1);
    }

    private static double bankProf(Kind K, double v) {
        double D = K.depth, H = K.crest;
        return v < 0 ? lerp(-0.45, 0.15, (v + 1.5) / 1.5) : v < D - 4 ? lerp(0.15, H, v / (D - 4)) : lerp(H, -0.45, (v - (D - 4)) / 4);
    }

    private static double bankSurf(Kind K, double L, double x, double z, double u, double v) {
        return TrackScene.meshGroundY(x, z) + lerp(-0.45, bankProf(K, v), tap(L, u));
    }

    /** 陽台（街道賽，原 crBuildBalcony）：護欄正後方的建築，三層陽台面向街道。 */
    private static void buildBalcony(Stand S, Build B, boolean orange) {
        Kind K = S.K;
        List<St> st = S.st;
        double D = K.depth, BH = K.bh;
        int n = st.size();
        Geo g = B.s;
        String[] wc = {"#e6d9c2", "#d9c7a8", "#efe6d6", "#cdb79a"};
        double[] wall = lin(wc[S.id % 4]), glass = lin("#2c3a48"), white = lin("#f2f2ee"), roofC = lin("#8a6f5a");
        for (int k = 0; k < n - 1; k++) {
            St a = st.get(k), b = st.get(k + 1);
            double[] f = {-(a.ox + b.ox), 0, -(a.oz + b.oz)}, o = {-f[0], 0, -f[2]};
            double lw = Math.min(gnd(a, 0), gnd(b, 0)) - 0.4, lb = Math.min(gnd(a, D), gnd(b, D)) - 0.4;
            quad(g, Pa(a, 0, lw), Pa(b, 0, lw), P(b, 0, BH), P(a, 0, BH), wall, f);
            quad(g, P(a, 0, BH), P(b, 0, BH), P(b, D, BH), P(a, D, BH), roofC, UP);
            quad(g, Pa(a, D, lb), Pa(b, D, lb), P(b, D, BH), P(a, D, BH), wall, o);
            quad(g, P(a, -0.02, 1.0), P(b, -0.02, 1.0), P(b, -0.02, 3.0), P(a, -0.02, 3.0), glass, f);
            for (int li = 0; li < K.levels.length; li++) {
                double h = K.levels[li];
                quad(g, P(a, -0.02, h + 1.15), P(b, -0.02, h + 1.15), P(b, -0.02, h + 2.9), P(a, -0.02, h + 2.9), glass, f);
                quad(g, P(a, -1.5, h), P(b, -1.5, h), P(b, 0, h), P(a, 0, h), white, UP);
                quad(g, P(a, -1.5, h - 0.25), P(b, -1.5, h - 0.25), P(b, 0, h - 0.25), P(a, 0, h - 0.25), white, DN);
                quad(g, P(a, -1.5, h - 0.25), P(b, -1.5, h - 0.25), P(b, -1.5, h + 1.0), P(a, -1.5, h + 1.0), white, f);
                quad(g, P(a, -1.4, h), P(b, -1.4, h), P(b, -1.4, h + 1.0), P(a, -1.4, h + 1.0), white, o);
                quad(g, P(a, -1.5, h + 1.0), P(b, -1.5, h + 1.0), P(b, -1.4, h + 1.0), P(a, -1.4, h + 1.0), white, UP);
                if (li == 0 && (k >> 1) % 2 == 0) {
                    int bd = (S.id + k) % 8;
                    double u0 = adU(st, k, k + 1, a), u1 = adU(st, k, k + 1, b), v0 = 1 - (bd + 1) / 8.0 + 0.01, v1 = 1 - bd / 8.0 - 0.01;
                    quad(B.sp, P(a, -1.53, h + 0.05), P(b, -1.53, h + 0.05), P(b, -1.53, h + 0.95), P(a, -1.53, h + 0.95), null, f, uv4(u0, v0, u1, v1));
                }
            }
        }
        for (int[] kd : new int[][] {{0, -1}, {n - 1, 1}}) {
            St a = st.get(kd[0]);
            int dir = kd[1];
            double[] Tn = {a.tx * dir, 0, a.tz * dir};
            double lw = Math.min(gnd(a, 0), gnd(a, D)) - 0.4;
            quad(g, Pa(a, 0, lw), Pa(a, D, lw), P(a, D, BH), P(a, 0, BH), wall, Tn);
            for (double h : K.levels) quad(g, P(a, -1.5, h - 0.25), P(a, 0, h - 0.25), P(a, 0, h + 1.0), P(a, -1.5, h + 1.0), white, Tn);
        }
        for (int bi = 0; bi < S.nb; bi++) {
            int ka = S.bays.get(bi * 2), kb = Math.min(S.bays.get(bi * 2 + 1), n - 1);
            St qa = st.get(ka), qb = st.get(kb), mid = st.get((ka + kb) / 2);
            Bay bay = bayStart(B, S, mid.x - mid.ox * 0.75, mid.y + K.levels[1] + 1, mid.z - mid.oz * 0.75, mid.x, mid.z, (qb.u - qa.u) / 2);
            for (int k = ka; k < kb; k++) {
                St A = st.get(k), Bq = st.get(k + 1);
                double len = Bq.u - A.u;
                int m = Math.max(1, (int) Math.round(len / 0.62));
                double[] f = {-A.ox, 0, -A.oz};
                for (int li = 0; li < K.levels.length; li++) {
                    double h = K.levels[li];
                    for (int q = 0; q < m; q++) {
                        if (rnd() > K.fill) continue;
                        double t = (q + 0.5) / m, ox = lerp(A.ox, Bq.ox, t), oz = lerp(A.oz, Bq.oz, t);
                        person(B, lerp(A.x, Bq.x, t) - ox * 0.8, lerp(A.y, Bq.y, t) + h, lerp(A.z, Bq.z, t) - oz * 0.8, Math.atan2(-ox, -oz) + (rnd() - 0.5) * 0.3, S.bayTeam[bi], true, 0.07, orange);
                    }
                    card(B, A, Bq, -0.8, A.y + h + 0.38, Bq.y + h + 0.38, band(K.fill), li * 2.1, f);
                }
            }
            bayEnd(B, bay);
        }
    }

    // ================= 執行：畫質、近處區塊、興奮程度、全場時刻、大螢幕、聲音 =================
    private static boolean standsOn() {
        return !Js.isFalse(Settings.assist(), "stands");
    }

    /** 依畫質與「看台與觀眾」設定（原 crowdGfx）。 */
    public static void gfx() {
        if (group == null) return;
        int lv = Gfx.lv;
        boolean on = standsOn();
        group.setVisible(on);
        for (Three.Mesh m : new Three.Mesh[] {mS, mSp, mF, mCd, mScr}) if (m != null) CrowdGl.drawRange(m.getGeometry(), lv == 0 ? coreOf(m) : -1);
        if (mB != null) mB.setVisible(lv > 0);
        if (mPf != null) mPf.setVisible(lv > 0);
        CrowdGl.setU(U(), "uLv", lv);
        cap = lv >= 2 ? CAP : 1500;
        R = lv >= 2 ? 150 : 85;
        if (lv == 0 || !on) applySel(new int[0]);
        else selT = 0;
    }

    /** 哪些區塊換成真的人：鏡頭附近、在畫面內、近的先，直到上限；那些區塊的卡片藏起來（原 crSelect）。 */
    private static void select() {
        Three.Vec3 cam = Gfx.camera.getPosition();
        double cx = cam.getX(), cy = cam.getY(), cz = cam.getZ();
        CrowdGl.frustum(Gfx.camera);
        List<double[]> cand = new ArrayList<>();
        for (int i = 0; i < bays.size(); i++) {
            Bay b = bays.get(i);
            if (b.np == 0) continue;
            double dx = b.x - cx, dy = b.y - cy, dz = b.z - cz, d = Math.sqrt(dx * dx + dy * dy + dz * dz) - b.half;
            if (d > (b.near ? R * 1.15 : R)) continue;
            if (!CrowdGl.inView(b.x, b.y, b.z, b.half + 14)) continue;
            cand.add(new double[] {d, i});
        }
        Collections.sort(cand, (a, b) -> Double.compare(a[0], b[0]));
        IntList s = new IntList();
        int np = 0, nf = 0;
        for (double[] c : cand) {
            Bay b = bays.get((int) c[1]);
            if (s.size() >= 64) break;
            if (np + b.np > cap || nf + b.nf > FCAP) continue;
            s.add((int) c[1]);
            np += b.np;
            nf += b.nf;
        }
        applySel(Arrays.copyOf(s.raw(), s.size()));
    }

    private static void applySel(int[] ns) {
        if (mP == null) return;
        int[] sorted = ns.clone();
        Arrays.sort(sorted);
        StringBuilder kb = new StringBuilder();
        for (int i : sorted) kb.append(i).append(',');
        String key = kb.toString();
        if (key.equals(selKey) && ns.length == sel.length) return;
        selKey = key;
        boolean[] now = new boolean[bays.size()];
        for (int i : ns) now[i] = true;
        Three.Geometry cg = mCd != null ? mCd.getGeometry() : null;
        for (int i = 0; i < bays.size(); i++) {
            Bay b = bays.get(i);
            if (now[i] == b.near) continue;
            b.near = now[i];
            if (!b.near) b.ex = 0;
            if (cg != null && b.c1 > b.c0) CrowdGl.setRange(cg, "aHide", b.c0, b.c1, b.near ? 1 : 0);
        }
        Three.Geometry gp = mP.getGeometry(), gf = mFl.getGeometry();
        int n = 0, f = 0;
        for (int slot = 0; slot < ns.length; slot++) {
            Bay b = bays.get(ns[slot]);
            for (int q = b.p0; q < b.p1; q++) allInf[q * 4 + 3] = slot;
            for (int q = b.f0; q < b.f1; q++) allFInf[q * 4 + 3] = slot;
            if (b.np > 0) {
                CrowdGl.fill(gp, "aPos", allPos, b.p0 * 4, b.np * 4, n * 4);
                CrowdGl.fill(gp, "aCol", allCol, b.p0 * 3, b.np * 3, n * 3);
                CrowdGl.fill(gp, "aInf", allInf, b.p0 * 4, b.np * 4, n * 4);
            }
            n += b.np;
            if (b.nf > 0) {
                CrowdGl.fill(gf, "aPos", allFPos, b.f0 * 4, b.nf * 4, f * 4);
                CrowdGl.fill(gf, "aCol", allFCol, b.f0 * 3, b.nf * 3, f * 3);
                CrowdGl.fill(gf, "aCol2", allFCol2, b.f0 * 3, b.nf * 3, f * 3);
                CrowdGl.fill(gf, "aInf", allFInf, b.f0 * 4, b.nf * 4, f * 4);
            }
            f += b.nf;
        }
        if (n > 0) {
            CrowdGl.commit(gp, "aPos", n * 4);
            CrowdGl.commit(gp, "aCol", n * 3);
            CrowdGl.commit(gp, "aInf", n * 4);
        }
        if (f > 0) {
            CrowdGl.commit(gf, "aPos", f * 4);
            CrowdGl.commit(gf, "aCol", f * 3);
            CrowdGl.commit(gf, "aCol2", f * 3);
            CrowdGl.commit(gf, "aInf", f * 4);
        }
        CrowdGl.instanceCount(gp, n);
        CrowdGl.instanceCount(gf, f);
        mP.setVisible(n > 0);
        mFl.setVisible(f > 0);
        sel = ns;
    }

    /** 全場的時刻（原 crowdEvent）：go（燈號熄滅）、pass（領先或玩家的超車）、finish。 */
    public static void event(String kind) {
        if (group == null) return;
        double d0 = 2, d1 = 0.7;
        if ("go".equals(kind)) {
            d0 = 3.6;
            d1 = 1;
        } else if ("pass".equals(kind)) {
            d0 = 2.6;
            d1 = 0.85;
        } else if ("finish".equals(kind)) {
            d0 = 7;
            d1 = 1;
        }
        if ("pass".equals(kind) && evCool > 0) return;
        evDur = evT = d0;
        evAmp = d1;
        evCool = "pass".equals(kind) ? 8 : 5;
        if ("finish".equals(kind)) scrT = 0;
    }

    /** 給引擎聲用的觀眾聲量 0..1（原 crowdLevel）：靠近大看台，加上全場時刻的歡呼；racing = 比賽中且沒有暫停。 */
    public static double level(boolean racing) {
        if (group == null || !racing || Js.isFalse(Settings.assist(), "crowdSnd") || !standsOn()) return 0;
        return Math.min(1, nearLv * 0.85 + env * 0.9);
    }

    /** 每格（原 crowdTick）：state = 目前畫面（只有 race／results 選近處的人、算興奮程度）。 */
    public static void tick(double dt, RaceSession S, String state) {
        if (group == null || !group.isVisible()) return;
        int lv = Gfx.lv;
        CrowdGl.setU(U(), "uT", (CrowdGl.getU(U(), "uT") + dt) % 600);
        if (evT > 0) {
            evT = Math.max(0, evT - dt);
            double e = evDur - evT;
            env = Math.min(1, e / 0.3) * Math.min(1, evT / 1.2) * evAmp;
        } else env = 0;
        evCool -= dt;
        CrowdGl.setU(U(), "uEv", lv >= 2 ? env : 0);
        if (!"race".equals(state) && !"results".equals(state)) return;
        if (S == null) return;
        if (lv > 0) {
            selT -= dt;
            if (selT <= 0) {
                selT = 0.12;
                select();
            }
            // 每個近處區塊的興奮程度：前面約 80 m 內有車開過
            double k = Math.min(1, dt * 5), kd = Math.min(1, dt * 0.9);
            for (int slot = 0; slot < sel.length; slot++) {
                Bay b = bays.get(sel[slot]);
                double tg = 0;
                for (RaceSession.Car c : S.cars) {
                    if (Math.abs(c.st.v) < 12) continue;
                    double d = Math.max(0, hyp(c.rx - b.fx, c.rz - b.fz) - b.al * 0.7);
                    if (d < 80) tg = Math.max(tg, clamp(1 - (d - 20) / 60, 0, 1));
                }
                b.ex += (tg - b.ex) * (tg > b.ex ? k : kd);
                EX[slot] = (float) b.ex;
            }
        }
        // 玩家離大看台多近（觀眾聲）
        if ((sndT -= dt) <= 0) {
            sndT = 0.2;
            double best = 0;
            RaceSession.Car p = S.player;
            if (p != null) for (Bay b : bays) {
                if (b.np == 0 || (lv == 0 && !b.core)) continue;
                double d = Math.max(0, hyp(p.rx - b.fx, p.rz - b.fz) - b.al);
                double l = clamp(1 - (d - 15) / 110, 0, 1) * b.big;
                if (l > best) best = l;
            }
            nearLv = best;
        }
        // 超車：換了領先者，或玩家名次變了
        if ("race".equals(state) && !Options.solo() && S.race.raceT > 3 && (ordT -= dt) <= 0) {
            ordT = 0.25;
            boolean anyFin = false;
            for (RaceSession.Car c : S.cars) if (c.st.finished) anyFin = true;
            if (!anyFin && S.cars.size() > 1) {
                double[] ord = S.order();
                int ld = (int) ord[0], np = -1;
                for (int q = 0; q < S.cars.size(); q++) if (S.cars.get((int) ord[q]) == S.player) np = q;
                if (lead >= 0 && (ld != lead || (pp >= 0 && np != pp))) event("pass");
                lead = ld;
                pp = np;
            }
        }
        // 大螢幕：高畫質即時（每 2 秒），其他畫質每場畫一次
        if (scrCtx != null && !S.cars.isEmpty()) {
            if (lv >= 2) {
                if ((scrT -= dt) <= 0) {
                    scrT = 2;
                    screenDraw(false, S);
                }
            } else if (!scrRace) screenDraw(false, S);
        }
    }

    private static final String FONT = "\"Saira Condensed\",Arial Narrow,sans-serif";

    /** 大螢幕的畫面（原 crScreenDraw）：idle = 還沒比賽，只顯示賽道名。 */
    private static void screenDraw(boolean idle, RaceSession S) {
        if (scrCtx == null) return;
        Canvas2D.Ctx c = scrCtx;
        int w = 512, h = 288;
        scrRace = !idle;
        c.setFillStyle("#04070b");
        c.fillRect(0, 0, w, h);
        c.setFillStyle("#f2b33d");
        c.fillRect(0, 0, w, 42);
        c.setFillStyle("#0b0f14");
        c.setFont("800 26px " + FONT);
        c.setTextBaseline("middle");
        c.setTextAlign("left");
        c.fillText("GRID 2026 · " + (def.zh != null && !def.zh.isEmpty() ? def.zh : def.name), 14, 22);
        if (idle || S == null || S.cars.isEmpty()) {
            c.setFillStyle("#e8edf3");
            c.setTextAlign("center");
            c.setFont("800 54px " + FONT);
            c.fillText(def.name.toUpperCase(), w / 2.0, 140);
            c.setFont("700 30px " + FONT);
            c.setFillStyle("#f2b33d");
            c.fillText("● LIVE", w / 2.0, 200);
            scrTex.setNeedsUpdate(true);
            return;
        }
        boolean tt = Options.solo();
        double[] ord = S.order();
        int nc = S.cars.size();
        RaceSession.Car ld = S.cars.get((int) ord[0]);
        int laps = S.race.laps;
        c.setTextAlign("right");
        c.fillText(tt ? com.grid2026.race.Quali.on ? "QUALIFYING" : "TIME TRIAL" : ld.st.finished ? "FINISH" : "LAP " + (int) clamp(ld.st.laps + 1, 1, laps) + " / " + laps, w - 14, 22);
        c.setFont("700 28px " + FONT);
        RaceSession.Car p = S.player;
        if (tt) {
            c.setTextAlign("left");
            c.setFillStyle("#e8edf3");
            c.fillText("BEST  " + (p != null ? Fmt.lap(p.st.best) : "—"), 24, 110);
            c.fillText("LAST  " + (p != null ? Fmt.lap(p.st.lastLap) : "—"), 24, 160);
        } else for (int k = 0; k < Math.min(6, nc); k++) {
            RaceSession.Car car = S.cars.get((int) ord[k]);
            double y = 66 + k * 36;
            c.setFillStyle(car == p ? "rgba(242,179,61,.22)" : "rgba(255,255,255,.05)");
            c.fillRect(10, y - 15, w - 20, 31);
            c.setTextAlign("left");
            c.setFillStyle("#e8edf3");
            c.fillText(String.valueOf(k + 1), 20, y + 1);
            c.setFillStyle(car.team.base);
            c.fillRect(54, y - 11, 8, 23);
            c.setFillStyle("#e8edf3");
            c.fillText(car.code, 72, y + 1);
            String gt;
            if (k == 0) gt = car.st.finished ? "WINNER" : "LEADER";
            else {
                double gg = ord[nc + k];
                gt = Double.isNaN(gg) ? "" : "+" + Js.fixed(gg, 1);
            }
            c.setTextAlign("right");
            c.setFillStyle("#aeb8c4");
            c.fillText(gt, w - 22, y + 1);
        }
        scrTex.setNeedsUpdate(true);
    }

    /** 測試用：看台數、座位區數、觀眾人數、旗子數、近處的人數。 */
    public static String stats() {
        if (group == null) return "none";
        int np = 0;
        for (int i : sel) np += bays.get(i).np;
        StringBuilder sb = new StringBuilder();
        for (Stand S : stands) sb.append(S.kind).append(':').append(Math.round(S.L)).append(' ');
        return stands.size() + " stands, core " + nCore + ", bays " + bays.size() + ", people " + (allPos.length / 4) + ", flags " + (allFPos.length / 4) + ", near " + np + " | " + sb;
    }
}
