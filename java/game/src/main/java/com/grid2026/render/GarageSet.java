package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import java.util.ArrayList;
import java.util.List;

/**
 * 選車畫面車庫的佈景，參考真實 F1 車庫的配置（原 js/garage-set.js）。座標同 {@link GarageRoom}：車在原點、車頭（+z）朝門。
 * <ul>
 *   <li>地板：淺灰亮面防滑塗層，維修區框線、輪位與千斤頂標記、小貼紙；車停在中線上</li>
 *   <li>上方：車位上的鋁合金桁架，兩排白色 LED 燈條（主光源）、車隊牌、四條給氣動扳手的捲管、臍帶線、對著駕駛艙的螢幕</li>
 *   <li>兩側牆：車隊色牆板與橫幅、整排工具櫃；不鏽鋼工作台與扳手架，上方的螢幕顯示計時與數據，慢慢換畫面
 *       （每 0.9 秒重畫一個，有東西在動時不畫）</li>
 *   <li>車子後方左牆：工程師的長桌、四個螢幕、兩張椅子</li>
 *   <li>後牆：車隊塗裝畫與車號、備用前翼與底板、角落的伺服器機櫃（燈號慢慢閃）、耳機架、搬運箱</li>
 *   <li>輪胎：右牆四疊、每疊四顆，車隊色輪胎毯加配方色條</li>
 *   <li>燈光：LED 燈條的冷白光、牆頂的車隊色光暈，高畫質有柔和陰影</li>
 * </ul>
 * 鏡頭繞車時在兩欄選單後面看到的是低的（工具櫃、輪胎堆、桌子）或遠的（牆上）東西；車頭與車頭斜前方保持乾淨。
 * 全部是一般的 Three.js 幾何，加進房間後依材質合併（很少的繪製次數），跟車庫一起建、一起釋放。
 */
public final class GarageSet {
    private GarageSet() {
    }

    private static final String FONT = "\"Saira Condensed\",\"Arial Narrow\",Arial,sans-serif";

    // ================= 貼圖 =================
    /** 地板：塗層、接縫、輪胎痕、維修區框線與各種標記（以公尺來畫：x 向右、y = 往門的 z）。 */
    static Three.Texture floorTex(boolean lo) {
        return Gfx.canvasTex(lo ? 512 : 1024, lo ? 605 : 1210, (c, w, h) -> {
            c.setFillStyle("#b4b9bf");
            c.fillRect(0, 0, w, h);
            for (int i = 0, n = w * h / 48; i < n; i++) {
                double v = Math.random();
                c.setFillStyle(v > 0.55 ? "rgba(255,255,255,.09)" : "rgba(0,0,0,.06)");
                c.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 1.6, 1 + Math.random() * 1.6);
            }
            c.save();
            c.translate(w / 2.0, h / 2.0);
            c.scale(w / GarageRoom.W, h / GarageRoom.D);
            // 塗層接縫、輪胎走過的地方有點磨損
            c.setFillStyle("rgba(0,0,0,.06)");
            for (double x = -11; x <= 11; x += 2.75) c.fillRect(x - 0.012, -13, 0.024, 26);
            for (double z = -13; z <= 13; z += 2.6) c.fillRect(-11, z - 0.012, 22, 0.024);
            c.setFillStyle("rgba(30,32,36,.05)");
            for (double x : new double[] {-0.8, 0.8})
                for (int k = 0; k < 5; k++) {
                    c.beginPath();
                    c.ellipse(x + (Math.random() - .5) * 0.2, -6 + k * 2.2, 0.22, 1.4, 0, 0, 7);
                    c.fill();
                }
            // 維修區框線、中線、停車線
            c.setStrokeStyle("#f4f6f8");
            c.setLineWidth(0.1);
            c.strokeRect(-2.2, -3.9, 4.4, 7.8);
            Canvas2D.lineDash(c, 0.45, 0.35);
            c.setLineWidth(0.05);
            c.beginPath();
            c.moveTo(0, -3.7);
            c.lineTo(0, 2.55);
            c.stroke();
            Canvas2D.lineDash(c, 0, 0);
            c.setFillStyle("#f4f6f8");
            c.fillRect(-1.1, 2.62, 2.2, 0.06);
            lab(c, "STOP", 0, 2.5, 0.13, "#f4f6f8", null);
            // 每個輪胎的黃色 T 形輪位與標籤
            c.setFillStyle("#f2c230");
            double[][] wm = {{1.75, 0.8}, {-1.65, 0.76}};
            String[] wf = {"F", "R"};
            for (int a = 0; a < 2; a++)
                for (int s = -1; s <= 1; s += 2) {
                    double z = wm[a][0], cx = s * (wm[a][1] + 0.62);
                    c.setFillStyle("#f2c230");
                    c.fillRect(cx - 0.08, z - 0.45, 0.16, 0.9);
                    c.fillRect(cx - 0.3, z - 0.05, 0.6, 0.1);
                    lab(c, wf[a] + (s < 0 ? "L" : "R"), cx + s * 0.34, z + (z > 0 ? -0.62 : 0.62), 0.15, "#f4f6f8", "#1b1e22");
                }
            // 千斤頂位置（前：車鼻前、後：車尾下）
            hatch(c, -0.45, 2.76, 0.9, 0.22);
            lab(c, "JACK", 0, 3.13, 0.12, "#16181b", "#f2c230");
            hatch(c, -0.45, -3.08, 0.9, 0.22);
            lab(c, "JACK", 0, -3.35, 0.12, "#16181b", "#f2c230");
            // 小貼紙：風管下方的氣源點、框角的號碼圓標、走線膠帶、箭頭
            double[][] air = {{1.85, 2.05}, {-1.85, 2.05}, {1.85, -2.35}, {-1.85, -2.35}};
            for (double[] p : air) {
                c.setFillStyle("#2b6fd6");
                c.fillRect(p[0] - 0.12, p[1] - 0.12, 0.24, 0.24);
                lab(c, "AIR", p[0], p[1], 0.1, "#ffffff", null);
            }
            double[][] rnd = {{-2.65, 3.55}, {2.65, 3.55}, {-2.65, -3.55}, {2.65, -3.55}};
            for (double[] p : rnd) {
                c.setFillStyle("#1b1e22");
                c.beginPath();
                c.arc(p[0], p[1], 0.16, 0, 7);
                c.fill();
                c.setStrokeStyle("#f2c230");
                c.setLineWidth(0.025);
                c.stroke();
                lab(c, "26", p[0], p[1], 0.12, "#f4f6f8", null);
            }
            c.setFillStyle("rgba(242,194,48,.85)");
            double[][] tp = {{1.05, 1.25}, {1.05, -1.15}};
            for (double[] p : tp)
                for (int s = -1; s <= 1; s += 2) c.fillRect(s * p[0] - 0.02, p[1] - 0.2, 0.04, 0.4);
            c.setFillStyle("#f4f6f8");
            for (double x : new double[] {-1.2, 1.2}) {
                c.beginPath();
                c.moveTo(x, 4.6);
                c.lineTo(x + 0.16, 4.86);
                c.lineTo(x + 0.06, 4.86);
                c.lineTo(x + 0.06, 5.1);
                c.lineTo(x - 0.06, 5.1);
                c.lineTo(x - 0.06, 4.86);
                c.lineTo(x - 0.16, 4.86);
                c.closePath();
                c.fill();
            }
            lab(c, "PIT BOX", 0, 4.3, 0.26, "#f4f6f8", null);
            lab(c, "NO STEP", -1.85, -0.42, 0.09, "#ffffff", "#c8282e");
            // 門口的警示斜紋
            hatch(c, -7, 12.3, 14, 0.5);
            c.restore();
        }, false);
    }

    private static void lab(Canvas2D.Ctx c, String s, double x, double z, double size, String fg, String bg) {
        c.save();
        c.translate(x, z);
        double k = size / 20;
        c.scale(k, k);
        c.setFont("800 20px Arial,Helvetica,sans-serif");
        c.setTextAlign("center");
        c.setTextBaseline("middle");
        double tw = Canvas2D.textWidth(c, s);
        if (bg != null) {
            c.setFillStyle(bg);
            c.fillRect(-tw / 2 - 7, -14, tw + 14, 28);
        }
        c.setFillStyle(fg);
        c.fillText(s, 0, 1);
        c.restore();
    }

    private static void hatch(Canvas2D.Ctx c, double x, double z, double ww, double hh) {
        c.save();
        c.beginPath();
        c.rect(x, z, ww, hh);
        c.clip();
        c.setFillStyle("#16181b");
        c.fillRect(x, z, ww, hh);
        c.setFillStyle("#f2c230");
        for (double u = x - hh; u < x + ww; u += 0.16) {
            c.beginPath();
            c.moveTo(u, z + hh);
            c.lineTo(u + 0.08, z + hh);
            c.lineTo(u + 0.08 + hh, z);
            c.lineTo(u + hh, z);
            c.closePath();
            c.fill();
        }
        c.restore();
    }

    /** 柔和的光暈：上緣最亮、往下與往兩端淡出（牆上的車隊色光暈）。 */
    private static Three.Texture washTex() {
        return Gfx.canvasTex(128, 64, (c, w, h) -> {
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, 0, h);
            g.addColorStop(0, "rgba(255,255,255,1)");
            g.addColorStop(0.35, "rgba(255,255,255,.45)");
            g.addColorStop(1, "rgba(255,255,255,0)");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
            c.setGlobalCompositeOperation("destination-in");
            Canvas2D.Gradient e = c.createLinearGradient(0, 0, w, 0);
            e.addColorStop(0, "rgba(0,0,0,0)");
            e.addColorStop(0.15, "rgba(0,0,0,1)");
            e.addColorStop(0.85, "rgba(0,0,0,1)");
            e.addColorStop(1, "rgba(0,0,0,0)");
            c.setFillGradient(e);
            c.fillRect(0, 0, w, h);
        }, false);
    }

    /** 後牆的車隊塗裝畫：塗裝線條、車號與隊名（每隊一張畫布，畫一次）。 */
    static void liveryDraw(Canvas2D.Ctx c, int w, int h, Team t) {
        c.clearRect(0, 0, w, h);
        c.setFillStyle(t.base);
        c.fillRect(0, 0, w, h);
        c.setFillStyle("rgba(0,0,0,.34)");
        poly(c, 0, h * 0.66, w, h * 0.3, w, h, 0, h);
        c.setFillStyle(t.acc);
        poly(c, 0, h * 0.52, w, h * 0.15, w, h * 0.26, 0, h * 0.64);
        c.setFillStyle("rgba(255,255,255,.55)");
        poly(c, 0, h * 0.69, w, h * 0.33, w, h * 0.345, 0, h * 0.705);
        c.setTextAlign("right");
        c.setTextBaseline("alphabetic");
        c.setFont("italic 800 168px " + FONT);
        c.setLineWidth(7);
        c.setStrokeStyle("rgba(0,0,0,.45)");
        String num = String.valueOf(CarNumber.mine(t));
        c.strokeText(num, w - 26, h * 0.7);
        c.setFillStyle(t.acc);
        c.fillText(num, w - 26, h * 0.7);
        c.setTextAlign("left");
        c.setFillStyle("#ffffff");
        int fs = 40;
        String name = t.name.toUpperCase();
        while (fs > 20) {
            c.setFont("italic 800 " + fs + "px " + FONT);
            if (Canvas2D.textWidth(c, name) < w * 0.62) break;
            fs -= 2;
        }
        c.fillText(name, 24, h - 28);
        c.setGlobalAlpha(0.75);
        c.setFont("700 16px " + FONT);
        c.fillText("2026 SEASON", 26, h - 28 - fs + 2);
        c.setGlobalAlpha(1);
        c.setFillStyle(t.acc);
        poly(c, 30, 22, 134, 22, 124, 66, 20, 66);
        c.setFillStyle(t.base);
        c.setTextAlign("center");
        c.setFont("italic 800 40px " + FONT);
        c.fillText(t.code, 77, 59);
    }

    private static void poly(Canvas2D.Ctx c, double... p) {
        c.beginPath();
        c.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) c.lineTo(p[i], p[i + 1]);
        c.closePath();
        c.fill();
    }

    // ================= 螢幕：三張畫布（計時塔、遙測曲線、分段與輪胎），所有螢幕共用 =================
    private static final String[] CODES = {"ARN", "BEL", "CAS", "DUV", "EKS", "FOR", "GAL", "HUN", "IVA", "JOR", "KAI", "LEN"};

    /** 小型亂數（mulberry32，同原版的 gsRng）。 */
    private static final class Rng {
        int s;

        Rng(int seed) {
            s = seed;
        }

        double next() {
            s = s + 0x6D2B79F5;
            int t = (s ^ (s >>> 15)) * (1 | s);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            int u = t ^ (t >>> 14);
            return (u < 0 ? u + 4294967296.0 : u) / 4294967296.0;
        }
    }

    private static String pad(int v, int n) {
        String s = String.valueOf(v);
        while (s.length() < n) s = "0" + s;
        return s;
    }

    private static String lap(double ms) {
        return (int) Math.floor(ms / 60000) + ":" + pad((int) Math.floor(ms / 1000) % 60, 2) + "." + pad((int) Math.floor(ms) % 1000, 3);
    }

    /** 一個螢幕的畫面（上面 12 px 留暗色：一條車隊色的標頭蓋在上面，跟著車隊混色、不必重畫）。 */
    static void screenDraw(int k, Canvas2D.Ctx c, int w, int h, int seed) {
        Rng r = new Rng(seed * 7919 + k * 104729);
        String MONO = "600 10px Menlo,Consolas,\"DejaVu Sans Mono\",monospace";
        c.setFillStyle("#0b0f15");
        c.fillRect(0, 0, w, h);
        c.setTextBaseline("middle");
        c.setFont(MONO);
        String PUR = "#b46cff", GRN = "#3fd98a", YEL = "#ffd23f", TXT = "#d7dee8", DIM = "#7f8b9a";
        if (k == 0) { // 計時塔
            c.setFillStyle("#161d29");
            c.fillRect(0, 13, w, 14);
            c.setFillStyle(DIM);
            c.setTextAlign("left");
            c.fillText("LIVE TIMING", 6, 20);
            c.setTextAlign("right");
            c.fillText("LAP " + (10 + seed % 45) + "/57", w - 6, 20);
            double gap = 0;
            for (int i = 0; i < 9; i++) {
                double y = 35 + i * 13.6;
                if (i > 0) gap += 0.4 + r.next() * 2.6;
                c.setFillStyle(i % 2 == 1 ? "#0f141c" : "#121924");
                c.fillRect(0, y - 6.5, w, 13);
                c.setTextAlign("right");
                c.setFillStyle(DIM);
                c.fillText(String.valueOf(i + 1), 18, y);
                c.setTextAlign("left");
                c.setFillStyle(TXT);
                c.fillText(CODES[(i * 5 + seed) % CODES.length], 26, y);
                c.setTextAlign("right");
                c.fillText(i > 0 ? "+" + Js.fixed(gap, 3) : "LEADER", 150, y);
                double q = r.next();
                c.setFillStyle(q < 0.12 ? PUR : q < 0.45 ? GRN : q < 0.8 ? YEL : TXT);
                c.fillText(lap(89200 + r.next() * 2600), w - 6, y);
            }
        } else if (k == 1) { // 遙測：格線上的速度曲線，下面是油門與煞車
            c.setFillStyle(DIM);
            c.setTextAlign("left");
            c.fillText("SPEED  km/h", 6, 20);
            c.setTextAlign("right");
            c.fillText("GEAR " + (3 + (int) Math.floor(r.next() * 5)), w - 6, 20);
            c.setStrokeStyle("#1d2633");
            c.setLineWidth(1);
            for (int x = 0; x <= w; x += 32) {
                c.beginPath();
                c.moveTo(x + 0.5, 28);
                c.lineTo(x + 0.5, 112);
                c.stroke();
            }
            for (int y = 28; y <= 112; y += 21) {
                c.beginPath();
                c.moveTo(0, y + 0.5);
                c.lineTo(w, y + 0.5);
                c.stroke();
            }
            double v = 0.5 + 0.3 * Math.sin(seed * 0.7);
            c.setStrokeStyle("#e8eef6");
            c.setLineWidth(1.6);
            c.beginPath();
            for (int x = 0; x <= w; x += 4) {
                v += (r.next() - 0.5) * 0.14 + (x % 96 < 40 ? 0.02 : -0.024);
                v = v < 0.08 ? 0.08 : v > 0.95 ? 0.95 : v;
                double y = 110 - v * 78;
                if (x > 0) c.lineTo(x, y);
                else c.moveTo(x, y);
            }
            c.stroke();
            for (int x = 0; x < w; x += 4) {
                double t = r.next();
                c.setFillStyle(t < 0.72 ? GRN : "#20262f");
                c.fillRect(x, 120, 3, 12);
                c.setFillStyle(t > 0.84 ? "#ff4b4b" : "#20262f");
                c.fillRect(x, 138, 3, 12);
            }
            c.setFillStyle(DIM);
            c.setTextAlign("left");
            c.fillText("THR", 4, 126);
            c.fillText("BRK", 4, 144);
        } else { // 分段、輪胎溫度、電池
            c.setFillStyle(DIM);
            c.setTextAlign("left");
            c.fillText("SECTORS", 6, 20);
            c.setTextAlign("right");
            c.fillText("LAST " + lap(89400 + r.next() * 1800), w - 6, 20);
            for (int i = 0; i < 3; i++) {
                double x = 6 + i * 83, q = r.next();
                c.setFillStyle(q < 0.2 ? PUR : q < 0.6 ? GRN : YEL);
                c.fillRect(x, 30, 78, 6);
                c.setFillStyle(TXT);
                c.setTextAlign("left");
                c.fillText("S" + (i + 1) + " " + Js.fixed(26 + r.next() * 6, 3), x, 46);
            }
            String[] nm = {"FL", "FR", "RL", "RR"};
            for (int i = 0; i < 4; i++) {
                double x = 6 + (i % 2) * 62, y = 60 + (i / 2) * 42, tC = 86 + r.next() * 24;
                String cc = tC < 92 ? "#3c8dff" : tC < 104 ? GRN : "#ff6a3c";
                c.setFillStyle("#141b25");
                c.fillRect(x, y, 56, 36);
                c.setFillStyle(cc);
                c.fillRect(x, y, 4, 36);
                c.setFillStyle(DIM);
                c.setTextAlign("left");
                c.fillText(nm[i], x + 9, y + 9);
                c.setFillStyle(TXT);
                c.fillText(Js.fixed(tC, 0) + "°C", x + 9, y + 25);
            }
            double e = 0.25 + r.next() * 0.7;
            c.setFillStyle(DIM);
            c.setTextAlign("left");
            c.fillText("ERS", 140, 66);
            c.setFillStyle("#141b25");
            c.fillRect(140, 74, 108, 10);
            c.setFillStyle(GRN);
            c.fillRect(140, 74, 108 * e, 10);
            c.setFillStyle(TXT);
            c.fillText(Js.fixed(e * 4, 1) + " MJ", 140, 96);
            c.setFillStyle(DIM);
            c.fillText("DRS", 140, 116);
            c.setFillStyle(r.next() < 0.4 ? GRN : "#3a4350");
            c.fillRect(170, 110, 30, 12);
        }
    }

    /** 三張螢幕畫布、輪流重畫。 */
    static final class Screens {
        final Canvas2D.Ctx[] ctx = new Canvas2D.Ctx[3];
        final Three.Texture[] tex = new Three.Texture[3];
        final Three.Material[] mat = new Three.Material[3];
        double t;
        int i, seed = 1;
    }

    private static Screens screens(GarageRoom G) {
        Screens S = new Screens();
        for (int k = 0; k < 3; k++) {
            Dom.El cv = Canvas2D.canvas(256, 160);
            Canvas2D.Ctx ctx = Canvas2D.ctx(cv);
            screenDraw(k, ctx, 256, 160, 1);
            Three.Texture tx = Three.canvasTexture(cv);
            tx.setEncoding(Three.SRGB_ENCODING);
            Three.noMip(tx);
            S.ctx[k] = ctx;
            S.tex[k] = G.own(tx);
            S.mat[k] = G.own(Three.basic(Params.of().o("map", tx).o("color", GarageRoom.col("#d2d8df")).get()));
        }
        return S;
    }

    /** 機櫃的狀態燈。 */
    static final class Leds {
        Three.Instanced im;
        int[] on;
        double[] per, ph;
        Three.Color[] col;
        Three.Color off;
    }

    // ================= 建造：全部加進房間（跟房間一起依材質合併） =================
    private static GarageRoom G;
    private static Three.Obj3D room;

    private static Three.Mesh reg(Three.Mesh m) {
        room.add(m);
        return m;
    }

    private static Three.Mesh box(Three.Material mat, double x, double y, double z, double sx, double sy, double sz, double ry, double rx, double rz) {
        Three.Mesh m = Three.mesh(G.bx, mat);
        m.getPosition().set(x, y, z);
        m.getScale().set(sx, sy, sz);
        if (rx != 0 || ry != 0 || rz != 0) m.getRotation().set(rx, ry, rz, "XYZ");
        return reg(m);
    }

    private static Three.Mesh box(Three.Material mat, double x, double y, double z, double sx, double sy, double sz) {
        return box(mat, x, y, z, sx, sy, sz, 0, 0, 0);
    }

    private static Three.Mesh box(Three.Material mat, double x, double y, double z, double sx, double sy, double sz, double ry) {
        return box(mat, x, y, z, sx, sy, sz, ry, 0, 0);
    }

    private static Three.Mesh cy(Three.Material mat, double x, double y, double z, double r, double hh, double rz, Three.Geometry geo) {
        Three.Mesh m = Three.mesh(geo != null ? geo : G.cyl, mat);
        m.getPosition().set(x, y, z);
        m.getScale().set(r, hh, r);
        if (rz != 0) m.getRotation().setZ(rz);
        return reg(m);
    }

    private static Three.Mesh cy(Three.Material mat, double x, double y, double z, double r, double hh) {
        return cy(mat, x, y, z, r, hh, 0, null);
    }

    private static double[] V(double x, double y, double z) {
        return new double[] {x, y, z};
    }

    private static double dist(double[] a, double[] b) {
        double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** 兩點之間的細桿（桁架的斜撐等）。 */
    private static Three.Mesh strut(Three.Material mat, double[] a, double[] b, double t) {
        Three.Mesh m = Three.mesh(G.bx, mat);
        m.getPosition().set((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2);
        m.getScale().set(t, t, dist(a, b));
        room.add(m);
        m.lookAt(b[0], b[1], b[2]);
        return m;
    }

    private static Three.Mesh quad(Three.Material mat, double w, double h, double x, double y, double z, double ry) {
        Three.Mesh m = Three.mesh(G.plane(w, h), mat);
        m.getPosition().set(x, y, z);
        m.getRotation().setY(ry);
        return reg(m);
    }

    private static Three.Mesh tube(Three.Material mat, List<double[]> pts, int seg, double r, int rad) {
        double[] a = new double[pts.size() * 3];
        for (int i = 0; i < pts.size(); i++) {
            a[i * 3] = pts.get(i)[0];
            a[i * 3 + 1] = pts.get(i)[1];
            a[i * 3 + 2] = pts.get(i)[2];
        }
        return reg(Three.mesh(G.own(Three.tube(a, seg, r, rad)), mat));
    }

    /** 掛牆螢幕：外框、畫面與畫面上緣 12 px 的車隊色標頭；朝 ry 轉過的 +z 方向。 */
    private static void wallScreen(int k, double x, double y, double z, double ry, double w, double h) {
        double c = Math.cos(ry), s = Math.sin(ry);
        box(G.dark, x + s * -0.03, y, z + c * -0.03, w + 0.06, h + 0.06, 0.05, ry);
        quad(G.scr.mat[k], w, h, x, y, z, ry);
        quad(G.teamB, w, h * 12 / 160, x + s * 0.003, y + h / 2 - h * 6 / 160, z + c * 0.003, ry);
        G.banQ.add(new double[] {x - w / 2 * c, y - h / 2, z + w / 2 * s, x + w / 2 * c, y - h / 2, z - w / 2 * s, x + w / 2 * c, y + h / 2, z - w / 2 * s, x - w / 2 * c, y + h / 2,
                z + w / 2 * s});
    }

    static void build(GarageRoom g) {
        G = g;
        room = g.room;
        int lv = g.lv;
        double HW = GarageRoom.W / 2, HD = GarageRoom.D / 2;
        g.bx = g.own(Three.box(1, 1, 1));
        g.cyl = g.own(Three.cylinder(1, 1, 1, 20));
        g.cyl8 = g.own(Three.cylinder(1, 1, 1, 8));
        g.alu = lam("#b4bbc3");
        g.steel = lam("#959ca5");
        g.charc = lam("#272b31");
        g.rub = lam("#131417");
        g.carbon = lam("#1d2025");
        g.plank = lam("#a8865a");
        g.desk = lam("#30353c");
        g.hose = lam("#d6ae2b");
        g.orange = lam("#e0702c");
        g.red = lam("#d8262f");
        g.yellow = lam("#f2c230");
        g.white = lam("#eceff2");
        g.teamB = g.own(Three.basic(Params.of().i("color", 0xffffff).get()));
        if (lv >= 1) g.scr = screens(g);

        // 天花板 LED 燈條：前、中、後三排；中／高畫質時中間那排是桁架上的
        double[] rowZ = {7, 0, -7};
        for (int k = 0; k < 3; k++) {
            double z = rowZ[k];
            Three.Material lm = lv >= 1 ? g.own(Three.basic(Params.of().i("color", 0x1d2126).get())) : g.steel;
            if (lv >= 1) g.lampMats.add(lm);
            if (k == 1 && lv >= 1) continue;
            for (double dz : new double[] {-0.3, 0.3}) box(g.dark, 0, 5.45, z + dz, 14, 0.05, 0.05);
            for (double x : new double[] {-5.1, -1.7, 1.7, 5.1}) {
                box(g.dark, x, 5.33, z, 2.8, 0.07, 0.24);
                box(lm, x, 5.29, z, 2.66, 0.018, 0.14);
                for (double dx : new double[] {-1.2, 1.2}) box(g.dark, x + dx, 5.4, z, 0.03, 0.09, 0.03);
            }
        }

        // 兩側牆的工具櫃（0.9 m 一櫃，六個車隊色抽屜）；低畫質：各自的櫃頂，中／高：不鏽鋼工作台、扳手架與上方的螢幕
        double[][] rows = {{-1, 9.4, 8}, {1, 9.4, 10}};
        double[] dh = {0.1, 0.1, 0.12, 0.14, 0.16, 0.2};
        for (double[] row : rows) {
            double sd = row[0], z0 = row[1];
            int n = (int) row[2];
            double xc = sd * (HW - 0.32), xf = sd * (HW - 0.62);
            for (int i = 0; i < n; i++) {
                double z = z0 - 0.45 - i * 0.9;
                box(g.charc, xc, 0.52, z, 0.6, 0.96, 0.88);
                box(g.rub, xc - sd * 0.02, 0.04, z, 0.56, 0.08, 0.86);
                double y = 0.12;
                for (double hh : dh) {
                    box(g.team, xf - sd * 0.006, y + hh / 2, z, 0.012, hh - 0.018, 0.82);
                    box(g.alu, xf - sd * 0.018, y + hh - 0.03, z, 0.016, 0.016, 0.6);
                    y += hh;
                }
                if (lv < 1) box(g.steel, xc, 1.015, z, 0.62, 0.03, 0.9);
            }
            if (lv >= 1) {
                double len = n * 0.9, zc = z0 - len / 2;
                box(g.steel, sd * (HW - 0.33), 1.02, zc, 0.66, 0.04, len);
                box(g.dark, sd * (HW - 0.03), 1.42, zc, 0.02, 0.76, len);
            }
        }
        if (lv >= 1) {
            // 工作台上扳手架裡的氣動扳手，管子接回牆上
            double[][] guns = {{-1, 2.75, 3.45, 4.15, 4.85}, {1, 1.05, 1.75, 2.45, 3.15}};
            for (double[] gl : guns) {
                double sd = gl[0];
                for (int i = 1; i < gl.length; i++) {
                    double z = gl[i], x = sd * (HW - 0.36);
                    box(g.dark, x, 1.05, z, 0.3, 0.02, 0.16);
                    for (double dx : new double[] {-0.09, 0.09}) box(g.dark, x + dx, 1.1, z, 0.03, 0.08, 0.14);
                    cy(g.charc, x, 1.15, z, 0.055, 0.22, Math.PI / 2, null);
                    cy(g.team, x + sd * 0.05, 1.15, z, 0.057, 0.04, Math.PI / 2, null);
                    cy(g.alu, x - sd * 0.16, 1.15, z, 0.034, 0.1, Math.PI / 2, null);
                    box(g.rub, x + sd * 0.07, 1.15, z + 0.085, 0.045, 0.05, 0.12);
                    cy(g.hose, x + sd * 0.18, 1.15, z, 0.012, 0.16, Math.PI / 2, g.cyl8);
                }
            }
            // 工作台上方的螢幕
            double[][] scrs = {{-1, 5.4, 7.2}, {1, 2.6, 4.6, 6.6}};
            for (double[] sl : scrs) {
                double sd = sl[0];
                for (int i = 1; i < sl.length; i++) {
                    double z = sl[i];
                    box(g.dark, sd * (HW - 0.05), 2.05, z, 0.06, 0.12, 0.12);
                    wallScreen((i - 1 + (sd > 0 ? 1 : 0)) % 3, sd * (HW - 0.13), 2.05, z, -sd * Math.PI / 2, 0.94, 0.54);
                }
            }
        }

        // 右牆的輪胎堆：四疊、每疊四顆，車隊色輪胎毯，每顆一圈配方色條
        {
            Three.Material[] cmp = {g.red, g.red, g.yellow, g.white};
            double x = HW - 0.6;
            double[] zs = {-2.45, -4.0, -5.55, -7.1};
            for (int s = 0; s < 4; s++) {
                double z = zs[s];
                cy(g.team, x, 0.69, z, 0.375, 1.36);
                cy(g.team, x, 1.385, z, 0.35, 0.03);
                cy(g.accent, x, 1.402, z, 0.13, 0.006);
                for (int k = 0; k < 4; k++) {
                    cy(cmp[s], x, 0.17 + k * 0.34, z, 0.379, 0.055);
                    if (k > 0) cy(g.dark, x, k * 0.34, z, 0.378, 0.014);
                }
                double x0 = x + 0.375, xw = HW - 0.02;
                box(g.rub, (x0 + xw) / 2, 0.008, z + 0.12, xw - x0, 0.012, 0.012);
                box(g.rub, xw - 0.006, 0.16, z + 0.12, 0.01, 0.3, 0.012);
                box(g.dark, xw - 0.02, 0.32, z + 0.12, 0.035, 0.08, 0.06);
                double[] q = new double[24];
                int o = 0;
                for (double y : new double[] {0.0, 1.42})
                    for (double dz : new double[] {-0.38, 0.38})
                        for (double dx : new double[] {-0.38, 0.38}) {
                            q[o++] = x + dx;
                            q[o++] = y;
                            q[o++] = z + dz;
                        }
                g.banQ.add(q);
            }
        }

        // 後牆：通道左邊的塗裝畫（所有畫質）
        {
            Three.Mesh m = Three.mesh(g.banGeo, g.livery);
            m.getPosition().set(-5.45, 2.3, -HD + 0.03);
            m.getScale().set(5.4, 2.7, 1);
            reg(m);
            double zq = -HD + 0.03;
            g.banQ.add(new double[] {-5.45 - 2.7, 2.3 - 1.35, zq, -5.45 + 2.7, 2.3 - 1.35, zq, -5.45 + 2.7, 2.3 + 1.35, zq, -5.45 - 2.7, 2.3 + 1.35, zq});
            box(g.dark, -5.45, 3.67, -HD + 0.04, 5.5, 0.04, 0.03);
            box(g.dark, -5.45, 0.93, -HD + 0.04, 5.5, 0.04, 0.03);
            for (int s = -1; s <= 1; s += 2) box(g.dark, -5.45 + s * 2.73, 2.3, -HD + 0.04, 0.04, 2.78, 0.03);
        }

        if (lv >= 1) {
            // 車位上方的桁架：兩根長箱形樑（x ±1.55）架在三根橫樑上，從天花板吊下來
            double Y = 4.55, h = 0.13, z0 = -4.4, z1 = 3.9;
            Three.Material T = g.alu;
            double[] xs = {-1.55, 1.55}, zc = {-4.4, 1.4, 3.9};
            g.trussY = Y;
            g.trussH = h;
            double[][] cn = {{-h, -h}, {-h, h}, {h, -h}, {h, h}};
            for (double x : xs) {
                for (double[] d : cn) box(T, x + d[0], Y + d[1], (z0 + z1) / 2, 0.036, 0.036, z1 - z0 + 0.3);
                int i = 0;
                for (double z = z0; z < z1 - 1e-6; i++, z += 0.5) {
                    double za = z, zb = Math.min(z1, z + 0.5), f = i % 2 == 1 ? 1 : -1;
                    strut(T, V(x - h, Y + h * f, za), V(x - h, Y - h * f, zb), 0.022);
                    strut(T, V(x + h, Y - h * f, za), V(x + h, Y + h * f, zb), 0.022);
                    strut(T, V(x - h * f, Y + h, za), V(x + h * f, Y + h, zb), 0.022);
                    strut(T, V(x + h * f, Y - h, za), V(x - h * f, Y - h, zb), 0.022);
                }
            }
            for (double z : zc) {
                for (double[] d : cn) box(T, 0, Y + d[1], z + d[0], 3.4, 0.036, 0.036);
                double xa = -1.55 + h, xb = 1.55 - h, st = (xb - xa) / 6;
                for (int i = 0; i < 6; i++) {
                    double a = xa + i * st, b = a + st, f = i % 2 == 1 ? 1 : -1;
                    strut(T, V(a, Y + h * f, z - h), V(b, Y - h * f, z - h), 0.022);
                    strut(T, V(a, Y - h * f, z + h), V(b, Y + h * f, z + h), 0.022);
                    strut(T, V(a, Y + h, z - h * f), V(b, Y + h, z + h * f), 0.022);
                    strut(T, V(a, Y - h, z + h * f), V(b, Y - h, z - h * f), 0.022);
                }
            }
            for (double x : xs)
                for (double z : zc) box(g.steel, x, Y, z, 0.32, 0.32, 0.32);
            for (double x : xs)
                for (double z : new double[] {-3.9, 3.4}) {
                    box(g.dark, x, (Y + h + GarageRoom.H) / 2, z, 0.03, GarageRoom.H - Y - h, 0.03);
                    box(g.dark, x, GarageRoom.H - 0.02, z, 0.2, 0.04, 0.2);
                }
            // 長樑下面的兩條 LED 燈條（中間那排燈：車子上方的主光）
            for (double x : xs) {
                box(g.dark, x, Y - h - 0.05, -0.25, 0.18, 0.06, 8.0);
                box(g.lampMats.get(1), x, Y - h - 0.085, -0.25, 0.12, 0.012, 7.9);
            }
            // 桁架上的車隊牌（兩條長邊、前與後）
            for (double x : xs) g.banner(3.3, 0.55, x + Math.signum(x) * 0.17, Y, -0.25, Math.signum(x) * Math.PI / 2);
            g.banner(2.4, 0.4, 0, Y, z1 + 0.17, 0);
            g.banner(2.4, 0.4, 0, Y, z0 - 0.17, Math.PI);
            // 對著駕駛艙的螢幕，從中間橫樑垂下的桿子上
            strut(g.dark, V(0, Y - h, 1.4), V(0, 2.33, 1.4), 0.04);
            {
                Three.Obj3D o = Three.obj3d();
                o.getPosition().set(0, 2.2, 1.4);
                o.lookAt(0, 0.9, 0.2);
                Three.Quat q = o.getQuaternion();
                Three.Vec3 nn = Three.vec3(0, 0, 1).applyQuaternion(q), uu = Three.vec3(0, 1, 0).applyQuaternion(q), xx = Three.vec3(1, 0, 0).applyQuaternion(q);
                Three.Mesh fr = box(g.dark, 0, 2.2, 1.4, 0.66, 0.42, 0.05);
                fr.getQuaternion().copy(q);
                fr.getPosition().addScaledVector(nn, -0.03);
                Three.Mesh pic = quad(g.scr.mat[0], 0.6, 0.36, 0, 2.2, 1.4, 0);
                pic.getQuaternion().copy(q);
                Three.Mesh hd = quad(g.teamB, 0.6, 0.36 * 12 / 160, 0, 2.2, 1.4, 0);
                hd.getQuaternion().copy(q);
                hd.getPosition().addScaledVector(nn, 0.003).addScaledVector(uu, 0.18 - 0.36 * 6 / 160);
                double[] qq = new double[12];
                double[][] ab = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
                for (int k = 0; k < 4; k++) {
                    Three.Vec3 p = Three.vec3(0, 2.2, 1.4).addScaledVector(xx, ab[k][0] * 0.33).addScaledVector(uu, ab[k][1] * 0.21);
                    qq[k * 3] = p.getX();
                    qq[k * 3 + 1] = p.getY();
                    qq[k * 3 + 2] = p.getZ();
                }
                g.banQ.add(qq);
            }

            // 左牆的工程師桌：長桌、四個螢幕、鍵盤、兩張椅子
            {
                double x0 = -HW + 0.05, xd = x0 + 0.4, zd = -7.8, L = 3.8;
                box(g.desk, xd, 0.74, zd, 0.8, 0.04, L);
                box(g.dark, x0 + 0.03, 0.45, zd, 0.03, 0.5, L - 0.1);
                double[][] legs = {{x0 + 0.06, zd - L / 2 + 0.12}, {x0 + 0.06, zd + L / 2 - 0.12}, {x0 + 0.74, zd - L / 2 + 0.12}, {x0 + 0.74, zd + L / 2 - 0.12}};
                for (double[] p : legs) box(g.alu, p[0], 0.36, p[1], 0.05, 0.72, 0.05);
                double[] mz = {-6.45, -7.3, -8.15, -9.0};
                for (int i = 0; i < 4; i++) {
                    double z = mz[i];
                    box(g.dark, x0 + 0.18, 0.765, z, 0.16, 0.01, 0.2);
                    box(g.dark, x0 + 0.18, 0.86, z, 0.03, 0.18, 0.03);
                    wallScreen((i + 2) % 3, x0 + 0.25, 1.12, z, Math.PI / 2, 0.58, 0.34);
                }
                for (double z : new double[] {-7.0, -8.6}) {
                    box(g.dark, -10.27, 0.77, z, 0.16, 0.02, 0.42);
                    box(g.dark, -10.25, 0.77, z - 0.33, 0.07, 0.02, 0.05);
                }
            }
            chair(-9.95, -7.0, -Math.PI / 2);
            chair(-9.75, -8.6, -Math.PI / 2 + 0.45);

            // 後牆、通道右邊：架子上的備用底板與備用前翼；搬運箱、耳機架、伺服器機櫃
            {
                double fx = 4.75, fz = -HD + 0.06;
                box(g.carbon, fx, 2.75, fz, 3.4, 1.0, 0.04);
                box(g.plank, fx, 2.75, fz + 0.026, 3.1, 0.16, 0.012);
                box(g.accent, fx, 2.27, fz + 0.026, 3.4, 0.04, 0.012);
                for (int s = -1; s <= 1; s += 2) {
                    box(g.carbon, fx + s * 1.0, 2.95, fz + 0.07, 0.02, 0.3, 0.1);
                    box(g.alu, fx + s * 1.2, 2.21, fz + 0.02, 0.08, 0.06, 0.1);
                }
                double wy = 1.45;
                box(g.carbon, fx, wy, fz + 0.01, 1.9, 0.18, 0.035);
                double[] dys = {0.13, 0.235, 0.33};
                for (int k = 0; k < 3; k++) box(k == 2 ? g.team : g.carbon, fx, wy + dys[k], fz + 0.01, 1.78 - k * 0.12, 0.07, 0.03);
                for (int s = -1; s <= 1; s += 2) {
                    box(g.accent, fx + s * 0.965, wy + 0.12, fz + 0.07, 0.025, 0.42, 0.16);
                    box(g.alu, fx + s * 0.6, wy - 0.13, fz + 0.0, 0.06, 0.06, 0.08);
                }
                box(g.team, fx, wy + 0.12, fz + 0.22, 0.2, 0.16, 0.4);
            }
            box(g.charc, 7.75, 0.3, -12.6, 0.9, 0.6, 0.6);
            box(g.team, 7.75, 0.81, -12.62, 0.8, 0.42, 0.55);
            box(g.charc, 6.95, 0.24, -12.65, 0.5, 0.48, 0.5);
            for (int a = -1; a <= 1; a += 2)
                for (int b = -1; b <= 1; b += 2) {
                    box(g.alu, 7.75 + a * 0.445, 0.3, -12.6 + b * 0.295, 0.02, 0.6, 0.02);
                    box(g.alu, 6.95 + a * 0.245, 0.24, -12.65 + b * 0.245, 0.02, 0.48, 0.02);
                }
            box(g.alu, 7.75, 0.44, -12.29, 0.24, 0.03, 0.02);
            box(g.alu, 6.95, 0.33, -12.39, 0.16, 0.03, 0.02);
            cy(g.dark, 9.1, 0.015, -12.55, 0.2, 0.03);
            cy(g.alu, 9.1, 0.78, -12.55, 0.022, 1.5, 0, g.cyl8);
            box(g.alu, 9.1, 1.52, -12.55, 0.76, 0.03, 0.03);
            for (double dx : new double[] {-0.3, -0.1, 0.1, 0.3}) {
                double x = 9.1 + dx;
                box(g.dark, x, 1.46, -12.55, 0.012, 0.1, 0.012);
                box(g.alu, x, 1.405, -12.55, 0.15, 0.015, 0.03);
                for (int s = -1; s <= 1; s += 2) {
                    box(g.dark, x + s * 0.065, 1.33, -12.55, 0.04, 0.09, 0.08);
                    box(g.accent, x + s * 0.087, 1.33, -12.55, 0.005, 0.06, 0.055);
                }
            }
            {
                double rx = 10.22, rz = -12.475;
                box(g.dark, rx, 1.0, rz, 0.7, 2.0, 0.95);
                box(g.alu, rx, 1.0, rz + 0.478, 0.64, 1.92, 0.008);
                box(g.carbon, rx, 1.0, rz + 0.484, 0.56, 1.8, 0.006);
                for (int k = 0; k < 9; k++) box(g.rub, rx, 0.24 + k * 0.19, rz + 0.488, 0.5, 0.025, 0.004);
                g.rackAt = new double[] {rx, rz + 0.49};
            }

            // 牆頂的車隊色光暈（相加混合；顏色與強度每格在 lights() 設定）
            g.wash = g.own(Three.basic(Params.of().o("map", g.own(washTex())).b("transparent", true).i("blending", Three.ADDITIVE_BLENDING).b("depthWrite", false).i("color", 0)
                    .b("fog", false).get()));
            g.washCol = Three.colorRGB(0, 0, 0);
            for (int s = -1; s <= 1; s += 2) quad(g.wash, 20, 1.7, s * (HW - 0.04), 4.75, -0.5, -s * Math.PI / 2).setRenderOrder(5);
            for (int s = -1; s <= 1; s += 2) quad(g.wash, 5.8, 1.4, s * 7.9, 4.85, -HD + 0.04, 0).setRenderOrder(5);
        }

        if (lv >= 2) {
            double Y = g.trussY, h = g.trussH;
            // 氣動扳手的捲管，每個輪子上方一條，停在 2.2 m（比維修人員的頭高）
            double[][] air = {{1.85, 2.05}, {-1.85, 2.05}, {1.85, -2.35}, {-1.85, -2.35}};
            for (double[] p : air) {
                double x = p[0], z = p[1], sd = Math.signum(x), r = 0.075, ya = Y - h - 0.22, yb = 2.72;
                int turns = 12;
                List<double[]> pts = new ArrayList<>();
                pts.add(V(x, Y - h - 0.04, z));
                pts.add(V(x + r, ya + 0.08, z));
                box(g.dark, sd * 1.78, Y - h - 0.035, z, 0.24, 0.03, 0.05);
                for (int i = 0; i <= turns * 10; i++) {
                    double t = i / (turns * 10.0), a = t * turns * Math.PI * 2;
                    pts.add(V(x + r * Math.cos(a), ya + (yb - ya) * t, z + r * Math.sin(a)));
                }
                pts.add(V(x + 0.03, 2.5, z));
                pts.add(V(x, 2.3, z));
                tube(g.hose, pts, turns * 22, 0.011, 5);
                cy(g.alu, x, 2.26, z, 0.026, 0.08, 0, g.cyl8);
                cy(g.rub, x, 2.205, z, 0.02, 0.03, 0, g.cyl8);
            }
            // 臍帶線：資料與電源，從桁架下來接到車子左側箱旁邊的插頭
            List<double[]> u1 = new ArrayList<>(), u2 = new ArrayList<>();
            u1.add(V(-1.4, Y - h - 0.04, -0.55));
            u1.add(V(-1.39, 3.4, -0.6));
            u1.add(V(-1.3, 2.2, -0.56));
            u1.add(V(-1.19, 1.3, -0.47));
            u1.add(V(-1.14, 0.86, -0.42));
            tube(g.dark, u1, 40, 0.024, 6);
            u2.add(V(-1.4, Y - h - 0.04, -0.5));
            u2.add(V(-1.38, 3.4, -0.55));
            u2.add(V(-1.29, 2.2, -0.51));
            u2.add(V(-1.18, 1.3, -0.43));
            u2.add(V(-1.135, 0.88, -0.385));
            tube(g.orange, u2, 40, 0.012, 5);
            box(g.dark, -1.4, Y - h - 0.04, -0.53, 0.1, 0.04, 0.12);
            box(g.dark, -1.12, 0.83, -0.41, 0.08, 0.08, 0.09);
            box(g.alu, -1.01, 0.83, -0.41, 0.14, 0.026, 0.026);
            // 機櫃的狀態燈（慢慢閃，見 tick）
            {
                int n = 24;
                Leds L = new Leds();
                L.im = Three.instanced(g.bx, g.own(Three.basic(Params.of().i("color", 0xffffff).get())), n);
                Three.Obj3D o = Three.obj3d();
                double rx = g.rackAt[0], rz = g.rackAt[1];
                for (int i = 0; i < n; i++) {
                    o.getPosition().set(rx - 0.2 + (i % 3) * 0.2, 0.33 + (i / 3) * 0.19, rz + 0.003);
                    o.getScale().set(0.03, 0.012, 0.008);
                    o.updateMatrix();
                    L.im.setMatrixAt(i, o.getMatrix());
                }
                L.im.setFrustumCulled(false);
                room.add(L.im);
                g.own(L.im);
                L.on = new int[n];
                L.per = new double[n];
                L.ph = new double[n];
                for (int i = 0; i < n; i++) {
                    L.on[i] = -1;
                    L.per[i] = 1.2 + ((i * 37) % 17) / 8.0;
                    L.ph[i] = ((i * 53) % 29) / 29.0;
                }
                L.col = new Three.Color[] {GarageRoom.col("#36e07c"), GarageRoom.col("#ffb43a"), GarageRoom.col("#4aa8ff")};
                L.off = GarageRoom.col("#0d2a1a");
                g.leds = L;
                tick(g, 0);
            }
        }
        G = null;
        room = null;
    }

    private static Three.Material lam(String c) {
        return G.lam(Params.of().o("color", GarageRoom.col(c)));
    }

    private static void chair(double x, double z, double yaw) {
        double f0 = Math.sin(yaw), f1 = Math.cos(yaw);
        box(G.dark, x, 0.45, z, 0.46, 0.04, 0.46, yaw);
        box(G.team, x, 0.48, z, 0.44, 0.02, 0.44, yaw);
        box(G.team, x + f0 * -0.3, 0.8, z + f1 * -0.3, 0.44, 0.5, 0.05, yaw);
        strut(G.dark, V(x + f0 * -0.16, 0.43, z + f1 * -0.16), V(x + f0 * -0.29, 0.58, z + f1 * -0.29), 0.03);
        cy(G.alu, x, 0.25, z, 0.028, 0.34, 0, G.cyl8);
        for (int k = 0; k < 5; k++) {
            double a = yaw + k * Math.PI * 2 / 5;
            double[] e = V(x + Math.sin(a) * 0.3, 0.05, z + Math.cos(a) * 0.3);
            strut(G.dark, V(x, 0.07, z), e, 0.035);
            cy(G.rub, e[0], 0.025, e[2], 0.025, 0.03, Math.PI / 2, G.cyl8);
        }
    }

    /**
     * 車子在車庫裡的配備（中／高）：四個輪子的輪胎毯與電線、車尾下的後千斤頂；加在車自己的群組（不是懸吊部分），
     * 依材質合併，跟著車移動。
     */
    static void carDress(GarageRoom g, CarModel m) {
        if (g.lv < 1) return;
        if (g.blkF == null) {
            g.blkF = g.own(Three.cylinderOpen(0.382, 0.324, 28).rotateZ(Math.PI / 2));
            g.blkR = g.own(Three.cylinderOpen(0.382, 0.404, 28).rotateZ(Math.PI / 2));
            g.blkRing = g.own(Three.ring(0.236, 0.382, 28));
            g.blkBand = g.own(Three.ring(0.296, 0.326, 28));
        }
        Three.Obj3D grp = Three.group();
        double[][] wl = {{1.75, 0.80, 0.30}, {-1.65, 0.76, 0.38}};
        for (double[] w3 : wl) {
            double z = w3[0], xw = w3[1], w = w3[2];
            for (int sd = -1; sd <= 1; sd += 2) {
                double cx = sd * xw;
                add(grp, w < 0.34 ? g.blkF : g.blkR, g.team, cx, 0.36, z, 0);
                for (int o = 1; o >= -1; o -= 2) {
                    double fx = cx + sd * o * (w / 2 + 0.012);
                    add(grp, g.blkRing, g.team, fx, 0.36, z, sd * o * Math.PI / 2);
                    add(grp, g.blkBand, g.band, fx + sd * o * 0.003, 0.36, z, sd * o * Math.PI / 2);
                }
                double dz = z > 0 ? -1 : 1;
                double[] pts = {sd * 0.968, 0.13, z + dz * 0.14, sd * 0.99, 0.035, z + dz * 0.3, sd * 1.08, 0.012, z + dz * 0.5, sd * 1.25, 0.012, z + dz * 0.75};
                grp.add(Three.mesh(g.own(Three.tube(pts, 12, 0.009, 4)), g.rub));
                Three.Mesh p = add(grp, g.bx, g.dark, sd * 1.28, 0.025, z + dz * 0.8, 0);
                p.getScale().set(0.06, 0.04, 0.09);
            }
        }
        // 後千斤頂：車尾後面的托架、小輪子、往後上方的把手
        jack(grp, g, g.team, 0, 0.245, -2.25, 0.50, 0.05, 0.1);
        jack(grp, g, g.rub, 0, 0.272, -2.25, 0.2, 0.014, 0.08);
        jack(grp, g, g.alu, 0, 0.14, -2.27, 0.06, 0.18, 0.06);
        for (int s = -1; s <= 1; s += 2) {
            jack(grp, g, g.alu, s * 0.16, 0.07, -2.40, 0.04, 0.04, 0.32);
            Three.Mesh w = add(grp, g.cyl8, g.rub, s * 0.21, 0.055, -2.52, 0);
            w.getScale().set(0.055, 0.04, 0.055);
            w.getRotation().setZ(Math.PI / 2);
        }
        jack(grp, g, g.alu, 0, 0.07, -2.52, 0.36, 0.04, 0.04);
        {
            double[] a = {0, 0.08, -2.52}, b = {0, 0.95, -3.55};
            Three.Mesh o = add(grp, g.bx, g.alu, (a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2, 0);
            o.getScale().set(0.04, 0.04, dist(a, b));
            o.lookAt(b[0], b[1], b[2]);
            Three.Mesh sl = add(grp, g.bx, g.team, a[0] + (b[0] - a[0]) * 0.78, a[1] + (b[1] - a[1]) * 0.78, a[2] + (b[2] - a[2]) * 0.78, 0);
            sl.getScale().set(0.05, 0.05, 0.3);
            sl.lookAt(b[0], b[1], b[2]);
            jack(grp, g, g.rub, 0, 0.97, -3.57, 0.42, 0.035, 0.035);
        }
        if (g.lv >= 2)
            for (int i = 0, n = Three.childCount(grp); i < n; i++) Three.childAt(grp, i).setCastShadow(true);
        for (Three.Geometry x : Gfx.mergeChildren(grp, null, 0)) g.own.add(x);
        List<Three.Obj3D> kids = new ArrayList<>();
        for (int i = 0, n = Three.childCount(grp); i < n; i++) kids.add(Three.childAt(grp, i));
        for (Three.Obj3D o : kids) {
            Three.userData(o, "dress", 1);
            m.group.add(o);
        }
    }

    private static Three.Mesh add(Three.Obj3D grp, Three.Geometry geo, Three.Material mat, double x, double y, double z, double ry) {
        Three.Mesh o = Three.mesh(geo, mat);
        o.getPosition().set(x, y, z);
        if (ry != 0) o.getRotation().setY(ry);
        grp.add(o);
        return o;
    }

    private static void jack(Three.Obj3D grp, GarageRoom g, Three.Material mat, double x, double y, double z, double sx, double sy, double sz) {
        add(grp, g.bx, mat, x, y, z, 0).getScale().set(sx, sy, sz);
    }

    /**
     * 每格：沒有東西在動時每 0.9 秒換一個螢幕的畫面（一次只重畫、上傳一張畫布）；機櫃的燈號各自慢慢閃。
     */
    static void tick(GarageRoom g, double dt) {
        Screens S = g.scr;
        if (S != null) {
            S.t += dt;
            if (S.t >= 0.9 && !g.introOn && !g.moving && !g.blending && !g.uiBusy) {
                S.t = 0;
                S.seed++;
                int k = S.i;
                S.i = (k + 1) % S.tex.length;
                screenDraw(k, S.ctx[k], 256, 160, S.seed);
                S.tex[k].setNeedsUpdate(true);
            }
        }
        Leds L = g.leds;
        if (L != null) {
            boolean ch = false;
            for (int i = 0; i < L.on.length; i++) {
                int on = ((g.clock / L.per[i] + L.ph[i]) % 1) < (i % 4 == 0 ? 0.85 : 0.5) ? 1 : 0;
                if (on != L.on[i]) {
                    L.on[i] = on;
                    L.im.setColorAt(i, on == 1 ? L.col[i % 3] : L.off);
                    ch = true;
                }
            }
            if (ch) Three.instColorDirty(L.im);
        }
    }
}
