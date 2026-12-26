package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import com.grid2026.tyre.Tyres;
import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.JSObject;

/**
 * 選車畫面的車庫場景本身（原 js/garage.js 的 garBuild、garMakeCar、garColours 與貼圖）：房間外殼（牆、橫幅、
 * 鐵捲門、後方通道、維修道）、燈光、五台車隊的車，以及給佈景（{@link GarageSet}）與維修人員（{@link Crew}）共用的
 * 材質和狀態。車庫只在第一次打開選車畫面時建一次（每格一塊，在載入畫面後面），開始比賽時整個釋放。
 *
 * <p>座標（公尺）：房間寬 22（x ±11）、深 26（z ±13）、高 5.6；停好的車在原點，車頭（+z）朝著鐵捲門；
 * 後牆後面是一條漸暗的通道，車從那裡倒車出去、開進來。換車隊只移動車、換哪一台看得到、混合顏色，
 * 不建任何幾何、材質或貼圖。
 *
 * <p>畫質：低 = 地板、牆、橫幅與塗裝、工具櫃、輪胎堆、門和車，兩盞簡單的燈；中 = 加桁架與 LED 燈條（三盞冷白點光源）、
 * 螢幕、工作台、工程師桌、後牆備件、機櫃、牆面車隊色光暈、車上的輪胎毯與後千斤頂；高 = 再加風管、臍帶線、機櫃燈號，
 * 以及車子上方會投影的聚光燈。
 */
public final class GarageRoom {
    public static final double W = 22, D = 26, H = 5.6, DOOR_W = 14, DOOR_H = 4.6, PASS_W = 4.6, PASS_H = 3.4;
    /** 車道：車退到這裡就在通道的黑幕後面，看不到了。 */
    public static final double HIDE = -17.6;
    /** 開場：維修人員開始走向工作位置的時間（秒）。 */
    public static final double INTRO_CREW = 1.3;
    private static final String FONT = "\"Saira Condensed\",\"Arial Narrow\",Arial,sans-serif";

    public final int lv;
    /** 車庫自己建的幾何、材質、貼圖與 InstancedMesh（離開時全部釋放）。 */
    final List<JSObject> own = new ArrayList<>();
    public final Three.Scene scene;
    public final Three.Obj3D room;

    // ---- 材質 ----
    Three.Material floor, wall, dark, ceil, accent, team, clad, apron, line, pass, doorMat, shade, black, banner, livery;
    Three.Material alu, steel, charc, rub, carbon, plank, desk, hose, orange, red, yellow, white, teamB, wash;
    Three.Texture doorTex;
    Dom.El[] banCv, livCv;
    Three.Texture[] banTex, livTex;
    boolean fontsOk;
    // 車隊顏色（線性色彩空間），依權重 W 混合
    Three.Color[] palWall, palAcc, palTeam, palWash;
    /** 五台車的輪胎色環（選賽道畫面選的配方）。 */
    public Three.Material band;
    /** 輪胎胎壁上的色環（貼圖跟比賽時一樣，顏色跟著 {@link #band}）。 */
    public Three.Material bandTyre;
    public String tyre;
    public Three.Mesh door;
    public Three.Light hemi, key, spot;
    public final List<Three.Light> points = new ArrayList<>();
    public final List<Three.Material> lampMats = new ArrayList<>();
    /** 可以投影到畫面上的四邊形（或八個角）：橫幅、塗裝、螢幕、輪胎堆（給選單的霧面底用）；每個 [x, y, z, …]。 */
    public final List<double[]> banQ = new ArrayList<>();
    public final float[] wts, wts0;
    Three.Color washCol;

    // ---- 佈景共用 ----
    Three.Geometry bx, cyl, cyl8, banGeo, blkF, blkR, blkRing, blkBand;
    double trussY = Double.NaN, trussH;
    double[] rackAt;
    GarageSet.Screens scr;
    GarageSet.Leds leds;
    Crew crew;

    // ---- 每格狀態（ui.Garage 更新，佈景與維修人員讀取） ----
    /** 車庫自己的時鐘（秒）。 */
    public double clock;
    /** 看得到的車停在自己的位置上（維修人員可以蹲下工作）。 */
    public boolean parked = true;
    /** 有車在動、顏色正在混合。 */
    public boolean moving, blending;
    /** 開場進行中、開場的時間。 */
    public boolean introOn;
    public double introT;
    /** 選單的過場動畫正在跑（螢幕這時候不重畫）。 */
    public boolean uiBusy;

    /** 五台車與各自的懸吊部分（可以點頭的部分）。 */
    public final List<CarModel> cars = new ArrayList<>();
    public final List<Three.Obj3D> sprung = new ArrayList<>();

    static Three.Color col(String hex) {
        return Three.color(hex).convertSRGBToLinear();
    }

    <T extends JSObject> T own(T o) {
        own.add(o);
        return o;
    }

    /** 一個平面；給了 tw、th 時貼圖座標換成「公尺 / 一塊的大小」，同一張重複貼圖在每面牆上一樣大。 */
    Three.Geometry plane(double w, double h, double tw, double th) {
        Three.Geometry g = Three.plane(w, h);
        if (tw > 0) {
            Three.Attr uv = g.getAttribute("uv");
            for (int i = 0; i < uv.getCount(); i++) uv.setXY(i, uv.getX(i) * w / tw, uv.getY(i) * h / th);
        }
        return own(g);
    }

    Three.Geometry plane(double w, double h) {
        return plane(w, h, 0, 0);
    }

    Three.Mesh mesh(Three.Obj3D parent, Three.Geometry geo, Three.Material mat, double x, double y, double z, double ry, double rx) {
        Three.Mesh m = Three.mesh(geo, mat);
        m.getPosition().set(x, y, z);
        if (ry != 0) m.getRotation().setY(ry);
        if (rx != 0) m.getRotation().setX(rx);
        parent.add(m);
        return m;
    }

    Three.Material lam(Params p) {
        return own(Three.lambert(p.get()));
    }

    // ================= 貼圖（灰階的由材質顏色上色） =================
    private Three.Texture panelTex() {
        return Gfx.canvasTex(256, 256, (c, w, h) -> {
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, 0, h);
            g.addColorStop(0, "#f2f2f2");
            g.addColorStop(1, "#d2d2d2");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
            c.setFillStyle("rgba(0,0,0,.28)");
            c.fillRect(0, 0, w, 3);
            c.fillRect(0, 0, 3, h);
            c.setFillStyle("rgba(255,255,255,.35)");
            c.fillRect(3, 3, w - 3, 2);
            c.fillRect(3, 3, 2, h - 3);
            c.setFillStyle("rgba(0,0,0,.18)");
            double[][] P = {{14, 14}, {w - 14, 14}, {14, h - 14}, {w - 14, h - 14}};
            for (double[] p : P) {
                c.beginPath();
                c.arc(p[0], p[1], 3, 0, 7);
                c.fill();
            }
        }, true);
    }

    private Three.Texture cladTex() {
        return Gfx.canvasTex(128, 128, (c, w, h) -> {
            c.setFillStyle("#d9dde1");
            c.fillRect(0, 0, w, h);
            for (int x = 0; x < w; x += 16) {
                c.setFillStyle("rgba(0,0,0,.16)");
                c.fillRect(x, 0, 2, h);
                c.setFillStyle("rgba(255,255,255,.25)");
                c.fillRect(x + 2, 0, 1, h);
            }
        }, true);
    }

    private Three.Texture doorTexMake() {
        return Gfx.canvasTex(64, 64, (c, w, h) -> {
            c.setFillStyle("#e4e7ea");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("rgba(0,0,0,.35)");
            c.fillRect(0, h - 6, w, 6);
            c.setFillStyle("rgba(255,255,255,.5)");
            c.fillRect(0, 0, w, 3);
            c.setFillStyle("rgba(0,0,0,.12)");
            c.fillRect(0, h / 2.0, w, 2);
        }, true);
    }

    /** 車隊橫幅：代號、名稱與車號，用車隊自己的顏色（每隊一張畫布，畫一次；原 garBannerDraw）。 */
    static void bannerDraw(Canvas2D.Ctx c, int w, int h, Team t) {
        String base = t.base, acc = t.acc;
        c.clearRect(0, 0, w, h);
        c.setFillStyle(base);
        c.fillRect(0, 0, w, h);
        c.setFillStyle("rgba(0,0,0,.18)");
        c.fillRect(0, h * 0.5, w, h * 0.5);
        c.setFillStyle(acc);
        c.fillRect(0, 0, w, 9);
        c.fillRect(0, h - 9, w, 9);
        // 代號的斜框
        c.beginPath();
        c.moveTo(34, 24);
        c.lineTo(250, 24);
        c.lineTo(226, h - 24);
        c.lineTo(10, h - 24);
        c.closePath();
        c.fill();
        c.setFillStyle(base);
        c.setTextAlign("center");
        c.setTextBaseline("middle");
        c.setFont("italic 800 84px " + FONT);
        c.fillText(t.code, 130, h / 2.0 + 4);
        c.setFillStyle(acc);
        c.setTextAlign("left");
        c.setFont("italic 800 92px " + FONT);
        String name = t.name.toUpperCase();
        double mx = w - 290 - 200;
        int fs = 92;
        while (fs > 40) {
            c.setFont("italic 800 " + fs + "px " + FONT);
            if (Canvas2D.textWidth(c, name) <= mx) break;
            fs -= 4;
        }
        c.fillText(name, 286, h / 2.0 + 4);
        c.setTextAlign("right");
        c.setFont("italic 800 100px " + FONT);
        c.fillText("#" + CarNumber.mine(t), w - 34, h / 2.0 + 6);
        c.setGlobalAlpha(0.55);
        c.setFont("700 22px " + FONT);
        c.fillText("2026 SEASON", w - 160, h - 34);
        c.setGlobalAlpha(1);
    }

    interface TeamDraw {
        void draw(Canvas2D.Ctx c, int w, int h, Team t);
    }

    /** 每個車隊一張畫布貼圖，畫一次（橫幅、後牆塗裝）。 */
    private Three.Texture[] teamTex(int w, int h, TeamDraw d, Dom.El[] cvOut) {
        Three.Texture[] out = new Three.Texture[Team.ALL.length];
        for (int i = 0; i < Team.ALL.length; i++) {
            Dom.El c = Canvas2D.canvas(w, h);
            d.draw(Canvas2D.ctx(c), w, h, Team.ALL[i]);
            cvOut[i] = c;
            Three.Texture tx = Three.canvasTexture(c);
            tx.setEncoding(Three.SRGB_ENCODING);
            tx.setAnisotropy(Gfx.maxAniso);
            out[i] = own(tx);
        }
        return out;
    }

    private Three.Material mixMat(Three.Texture[] tex) {
        JSObject arr = Js.arr();
        for (Three.Texture t : tex) Js.push(arr, t);
        return own(Three.mixMaterial(arr, wts));
    }

    /** 字型下載好以後把橫幅與塗裝重畫一次（原 document.fonts.ready 那段）。 */
    public void fontsRedraw() {
        if (fontsOk) return;
        fontsOk = true;
        redraw();
    }

    /** 玩家改了車號：做好的車、橫幅與後牆的塗裝畫換成新的（還沒做的車做的時候就是新的）。 */
    public void renumber() {
        for (int i = 0; i < cars.size(); i++) cars.get(i).renumber(Team.ALL[i], CarNumber.mine(Team.ALL[i]));
        redraw();
    }

    private void redraw() {
        for (int i = 0; i < Team.ALL.length; i++) {
            Dom.El c = banCv[i];
            bannerDraw(Canvas2D.ctx(c), 1024, 170, Team.ALL[i]);
            banTex[i].setNeedsUpdate(true);
            c = livCv[i];
            GarageSet.liveryDraw(Canvas2D.ctx(c), 512, 256, Team.ALL[i]);
            livTex[i].setNeedsUpdate(true);
        }
    }

    private void ban(double w, double h, double x, double y, double z, double ry, boolean out) {
        Three.Mesh m = mesh(room, banGeo, banner, x, y, z, ry, 0);
        m.getScale().set(w, h, 1);
        if (!out) {
            double c = Math.cos(ry), s = Math.sin(ry);
            banQ.add(new double[] {x - w / 2 * c, y - h / 2, z + w / 2 * s, x + w / 2 * c, y - h / 2, z - w / 2 * s, x + w / 2 * c, y + h / 2, z - w / 2 * s, x - w / 2 * c,
                    y + h / 2, z + w / 2 * s});
        }
    }

    void banner(double w, double h, double x, double y, double z, double ry) {
        ban(w, h, x, y, z, ry, false);
    }

    // ================= 建造 =================
    /** 房間、燈光、佈景、橫幅與維修人員（第一個建造步驟；五台車之後每步一台，見 {@link #makeCar}）。 */
    public GarageRoom(int team0) {
        lv = Gfx.lv;
        int n = Team.ALL.length;
        wts = new float[n];
        wts0 = new float[n];
        wts[team0] = 1;
        fontsOk = Dom.fontsCheck("italic 800 84px \"Saira Condensed\"");
        scene = Three.scene();
        Three.sceneBg(scene, 0x06080b);
        scene.setFog(Three.fog(0x06080b, 22, 46));
        room = Three.group();
        scene.add(room);
        // 材質：地板是淺灰亮面塗層（中／高畫質逐像素打光，燈光會映在上面），用材質顏色壓暗一些，選單的字才看得清楚
        Three.Texture floorTex = own(GarageSet.floorTex(lv < 1));
        floor = lv >= 1 ? own(Three.phong(Params.of().o("map", floorTex).o("color", Three.colorRGB(0.27, 0.27, 0.28)).o("specular", Three.colorRGB(0.04, 0.04, 0.042)).n("shininess", 110).get()))
                : lam(Params.of().o("map", floorTex).o("color", Three.colorRGB(0.4, 0.4, 0.41)));
        wall = lam(Params.of().o("map", own(panelTex())));
        dark = lam(Params.of().i("color", 0x1a1d22));
        ceil = lam(Params.of().i("color", 0x2a2f36));
        accent = lam(Params.of().i("color", 0xffffff));
        team = lam(Params.of().i("color", 0xffffff));
        clad = lam(Params.of().o("map", own(cladTex())).o("color", col("#8c939b")));
        apron = lam(Params.of().o("map", Gfx.texAsphalt).o("color", col("#9aa0a7")));
        line = lam(Params.of().o("color", col("#dfe3e8")));
        pass = lam(Params.of().i("color", 0x101216));
        doorTex = own(doorTexMake());
        doorMat = lam(Params.of().o("map", doorTex).o("color", col("#aab1b9")).i("side", Three.DOUBLE_SIDE));
        shade = own(Three.basic(Params.of().i("color", 0).b("transparent", true).n("opacity", 0.4).b("depthWrite", false).get()));
        black = own(Three.basic(Params.of().i("color", 0).get()));
        banCv = new Dom.El[n];
        livCv = new Dom.El[n];
        banTex = teamTex(1024, 170, GarageRoom::bannerDraw, banCv);
        banner = mixMat(banTex);
        livTex = teamTex(512, 256, GarageSet::liveryDraw, livCv);
        livery = mixMat(livTex);
        // 車隊顏色（線性），光暈是車隊色往白色提亮一點
        palWall = new Three.Color[n];
        palAcc = new Three.Color[n];
        palTeam = new Three.Color[n];
        palWash = new Three.Color[n];
        for (int i = 0; i < n; i++) {
            Team t = Team.ALL[i];
            palWall[i] = col(t.base).lerp(Three.colorRGB(1, 1, 1), 0.08);
            palAcc[i] = col(t.acc);
            palTeam[i] = col(t.base);
            palWash[i] = col(t.base).lerp(Three.colorRGB(1, 1, 1), 0.2);
        }
        // 五台車的輪胎色環
        tyre = com.grid2026.save.Settings.u("tyre");
        int ti = Tyres.index(tyre);
        band = own(Three.basic(Params.of().o("color", Three.color(ti >= 0 ? Tyres.COL[ti] : "#f2c230")).i("side", Three.DOUBLE_SIDE).get()));
        bandTyre = own(CarModel.bandMat(band.getColor()));
        buildShell();
        // 燈光：整趟都是同一組燈（只改強度，著色器不會重編）；冷白 LED：中／高每排燈一盞點光源，高再加車子上方會投影的聚光燈
        hemi = Three.hemi(0xe4ebf4, 0x2a2d31, 0.5);
        scene.add(hemi);
        // 主光從很高的正上方來（室內、屋頂下）：從門口低低照進來會在選單後面的亮面地板上反出太陽般的光斑
        key = Three.directional(0xf2f6ff, 0.6);
        key.getPosition().set(3, 12, 6);
        scene.add(key);
        scene.add(key.getTarget());
        if (lv >= 1) {
            double[][] P = {{7, 4.9}, {-0.25, 4.15}, {-7, 4.9}};
            for (double[] p : P) {
                Three.Light pl = Three.pointLight(0xe6efff, 0, 19, 1.5);
                pl.getPosition().set(0, p[1], p[0]);
                scene.add(pl);
                points.add(pl);
            }
        }
        if (lv >= 2) {
            spot = Three.spotLight(0xe8f0ff, 0, 14, 0.78, 0.75, 1.5);
            spot.getPosition().set(0, 5.2, 0.3);
            spot.getTarget().getPosition().set(0, 0, -0.2);
            scene.add(spot);
            scene.add(spot.getTarget());
            Three.spotShadow(spot, 1024, -0.0006, 1, 12);
        }
        GarageSet.build(this); // 佈景：地板標線、桁架、工具櫃、螢幕、工程師桌、備件、輪胎堆、光暈
        crew = Crew.build(this); // 維修人員與他們拿的東西
        Three.Mesh d = door;
        for (Three.Geometry g : Gfx.mergeChildren(room, m -> m == d, 0)) own.add(g);
        colours();
    }

    /** 外殼：地板、天花板、牆、踢腳板與色條、橫幅、外牆、維修道、後方通道、鐵捲門。 */
    private void buildShell() {
        double HW = W / 2, HD = D / 2, PW = PASS_W / 2, DW = DOOR_W / 2;
        Three.Mesh fl0 = mesh(room, plane(W, D), floor, 0, 0, 0, 0, -Math.PI / 2);
        fl0.setReceiveShadow(lv >= 2);
        mesh(room, plane(W, D), ceil, 0, H, 0, 0, Math.PI / 2);
        // 牆（內面）：4 m × 2.7 m 的板子，車隊色
        double sideL = HW - PW, fl = HW - DW;
        wallP(sideL, H, -HW + sideL / 2, H / 2, -HD, 0);
        wallP(sideL, H, HW - sideL / 2, H / 2, -HD, 0);
        wallP(PASS_W, H - PASS_H, 0, (H + PASS_H) / 2, -HD, 0);
        wallP(D, H, -HW, H / 2, 0, Math.PI / 2);
        wallP(D, H, HW, H / 2, 0, -Math.PI / 2);
        wallP(fl, H, -HW + fl / 2, H / 2, HD, Math.PI);
        wallP(fl, H, HW - fl / 2, H / 2, HD, Math.PI);
        wallP(DOOR_W, H - DOOR_H, 0, (H + DOOR_H) / 2, HD, Math.PI);
        // 沿牆的踢腳板與色條（門與通道處斷開）
        strip(dark, 0.18, 0.36, 0.01);
        strip(accent, 3.06, 0.09, 0.012);
        // 橫幅：通道上方一面、兩側牆高處各一面、門外上方一面；低畫質車子上方再掛四面（中／高是桁架上的車隊牌）
        banGeo = own(Three.plane(1, 1));
        ban(9.6, 1.6, 0, 4.55, -HD + 0.03, 0, false);
        ban(7.2, 1.2, -HW + 0.03, 3.85, -0.6, Math.PI / 2, false);
        ban(7.2, 1.2, HW - 0.03, 3.85, -0.6, -Math.PI / 2, false);
        if (lv < 1) {
            double y = 4.0, hw = 2.2;
            double[][] B = {{0, hw, 0}, {0, -hw, Math.PI}, {hw, 0, Math.PI / 2}, {-hw, 0, -Math.PI / 2}};
            for (double[] b : B) ban(4.4, 0.74, b[0], y, b[1], b[2], false);
            Three.Mesh cap = mesh(room, plane(4.4, 4.4), dark, 0, y - 0.36, 0, 0, Math.PI / 2); // 底面，從地上看得到
            cap.getScale().set(0.995, 0.995, 1);
            Three.Geometry wg = own(Three.box(0.03, 1, 0.03));
            for (double x : new double[] {-1.6, 1.6}) {
                Three.Mesh w = mesh(room, wg, dark, x, 0, 0, 0, 0);
                w.getScale().setY(H - y - 0.37);
                w.getPosition().setY((H + y + 0.37) / 2);
            }
        }
        // 外面：門四周的灰色外牆、門上的車隊招牌，門前的維修道（柏油、快車道線與維修牆線）
        double out = HD + 0.02, cw = 30, ch = 6.8;
        mesh(room, plane(cw - DW, ch, 2, 2), clad, -(DW + (cw - DW) / 2), ch / 2, out, 0, 0);
        mesh(room, plane(cw - DW, ch, 2, 2), clad, DW + (cw - DW) / 2, ch / 2, out, 0, 0);
        mesh(room, plane(DOOR_W, ch - DOOR_H, 2, 2), clad, 0, (ch + DOOR_H) / 2, out, 0, 0);
        ban(7.2, 1.2, 0, 5.7, out + 0.02, 0, true);
        mesh(room, plane(60, 34, 8, 8), apron, 0, -0.005, HD + 17, 0, -Math.PI / 2);
        mesh(room, plane(60, 0.16), line, 0, 0.002, HD + 4.2, 0, -Math.PI / 2);
        mesh(room, plane(60, 0.16), line, 0, 0.002, HD + 9, 0, -Math.PI / 2);
        for (int x = -29; x < 30; x += 3) mesh(room, plane(1.5, 0.1), line, x, 0.002, HD + 1.1, 0, -Math.PI / 2);
        // 後牆後面的通道：暗色的牆，再來四層半透明黑幕和一片不透明的黑板，倒車出去的車慢慢沒入黑暗（開進來的從黑暗中出現）
        double L = 2.6, z0 = -HD - L / 2;
        mesh(room, plane(PASS_W, L), pass, 0, 0.001, z0, 0, -Math.PI / 2);
        mesh(room, plane(PASS_W, L), pass, 0, PASS_H, z0, 0, Math.PI / 2);
        mesh(room, plane(L, PASS_H), pass, -PW, PASS_H / 2, z0, Math.PI / 2, 0);
        mesh(room, plane(L, PASS_H), pass, PW, PASS_H / 2, z0, -Math.PI / 2, 0);
        Three.Geometry veil = own(Three.plane(PASS_W + 0.02, PASS_H + 0.02));
        double[] vz = {-13.3, -13.7, -14.1, -14.5};
        for (int k = 0; k < 4; k++) {
            Three.Mesh m = mesh(room, veil, shade, 0, PASS_H / 2, vz[k], 0, 0);
            m.setRenderOrder(1 + k);
            Three.userData(m, "keep", 1);
        }
        mesh(room, veil, black, 0, PASS_H / 2, -14.9, 0, 0);
        // 鐵捲門（捲起時縮放）
        door = mesh(room, own(Three.plane(DOOR_W, DOOR_H)), doorMat, 0, DOOR_H / 2, HD - 0.05, 0, 0);
    }

    private void wallP(double w, double h, double x, double y, double z, double ry) {
        mesh(room, plane(w, h, 4, 2.7), wall, x, y, z, ry, 0);
    }

    private void strip(Three.Material mat, double y, double hh, double off) {
        double HW = W / 2, HD = D / 2, PW = PASS_W / 2, DW = DOOR_W / 2, sideL = HW - PW, fl = HW - DW;
        mesh(room, plane(sideL, hh), mat, -HW + sideL / 2, y, -HD + off, 0, 0);
        mesh(room, plane(sideL, hh), mat, HW - sideL / 2, y, -HD + off, 0, 0);
        mesh(room, plane(D, hh), mat, -HW + off, y, 0, Math.PI / 2, 0);
        mesh(room, plane(D, hh), mat, HW - off, y, 0, -Math.PI / 2, 0);
        mesh(room, plane(fl, hh), mat, -HW + fl / 2, y, HD - off, Math.PI, 0);
        mesh(room, plane(fl, hh), mat, HW - fl / 2, y, HD - off, Math.PI, 0);
    }

    /** 再造一台車隊的車（每個建造步驟一台）：輪胎色環換成車庫共用的，輪子與地面陰影以外的放進可以點頭的懸吊群組。 */
    public void makeCar(int i) {
        Team t = Team.ALL[i];
        CarModel m = CarModel.make(t, CarNumber.mine(t));
        m.group.traverse(o -> {
            if (o.isMeshObject() && ((Three.Mesh) o).getMaterial() == CarModel.bandMat) ((Three.Mesh) o).setMaterial(bandTyre);
        });
        Three.Obj3D sp = Three.group();
        List<Three.Obj3D> wheelPar = new ArrayList<>();
        for (Three.Obj3D w : m.wheels) wheelPar.add(w.getParent());
        List<Three.Obj3D> move = new ArrayList<>();
        for (int k = 0, n = Three.childCount(m.group); k < n; k++) {
            Three.Obj3D o = Three.childAt(m.group, k);
            if (wheelPar.contains(o)) continue;
            if (o.isMeshObject() && ((Three.Mesh) o).getMaterial() == CarModel.shadowMat) continue;
            move.add(o);
        }
        for (Three.Obj3D o : move) sp.add(o);
        m.group.add(sp);
        GarageSet.carDress(this, m); // 輪胎毯、電線與後千斤頂（中／高）
        m.group.setVisible(false);
        m.group.getPosition().set(0, 0, HIDE);
        room.add(m.group);
        cars.add(m);
        sprung.add(sp);
    }

    // ================= 車隊顏色：牆、色條、抽屜、輪胎毯、螢幕標頭、光暈、橫幅與工作服，依權重混合 =================
    static Three.Color mix(Three.Color out, Three.Color[] list, float[] wv) {
        double r = 0, g = 0, b = 0;
        for (int i = 0; i < wv.length; i++) {
            double w = wv[i];
            if (w != 0) {
                Three.Color c = list[i];
                r += c.getR() * w;
                g += c.getG() * w;
                b += c.getB() * w;
            }
        }
        return out.setRGB(r, g, b);
    }

    public void colours() {
        mix(wall.getColor(), palWall, wts);
        mix(accent.getColor(), palAcc, wts);
        mix(team.getColor(), palTeam, wts);
        if (teamB != null) teamB.getColor().copy(team.getColor());
        if (washCol != null) mix(washCol, palWash, wts);
        if (crew != null) crew.colours(this);
    }

    /** 燈光：燈排亮起、車在動或顏色在混合時稍暗；LED 燈條是冷白光，牆上的光暈跟著燈排（原 garApply 的燈光部分）。 */
    public void lights(double[] rowK, double d, double doorK) {
        double lit = (rowK[0] + rowK[1] + rowK[2]) / 3;
        // （高畫質時車子上方的聚光燈分走中間那排一部分的光，柔和的陰影才看得出來）
        if (lv >= 1) {
            hemi.setIntensity((0.16 + 0.36 * lit) * d);
            key.setIntensity(0.42 + 0.3 * lit * d);
            for (int k = 0; k < points.size(); k++) points.get(k).setIntensity(0.85 * rowK[k] * d * (spot != null && k == 1 ? 0.4 : 1));
            for (int k = 0; k < lampMats.size(); k++) {
                double v = rowK[k] * (0.35 + 0.65 * d);
                lampMats.get(k).getColor().setRGB(0.1 + 0.83 * v, 0.11 + 0.86 * v, 0.13 + 0.87 * v);
            }
            if (wash != null) wash.getColor().copy(washCol).multiplyScalar(0.55 * lit * d);
            if (spot != null) spot.setIntensity(1.1 * rowK[1] * d);
        } else {
            hemi.setIntensity((0.2 + 0.55 * lit) * d);
            key.setIntensity(0.45 + 0.45 * lit * d);
        }
        double h = DOOR_H * (1 - doorK);
        door.setVisible(doorK < 0.999);
        if (door.isVisible()) {
            door.getScale().setY(Math.max(0.002, 1 - doorK));
            door.getPosition().setY(DOOR_H - h / 2);
            Three.repeat(doorTex, DOOR_W / 2, h / 0.25);
        }
    }

    /** 每格：維修人員與佈景（螢幕、機櫃燈號）。 */
    public void tickSet(double dt, boolean motion) {
        if (crew != null) crew.tick(this, dt, motion);
        GarageSet.tick(this, dt);
    }

    /** 維修人員回到工作位置（不走路）。 */
    public void crewSnap() {
        if (crew != null) crew.snap();
    }

    /** 開場：維修人員站在後面，等燈亮了再走過來。 */
    public void crewIntro() {
        if (crew != null) crew.intro(this);
    }

    /** 釋放所有東西（開始比賽時，在載入畫面後面）。 */
    public void dispose() {
        for (CarModel m : cars) m.dispose();
        cars.clear();
        Three.freeShadow(key);
        Three.freeShadow(spot);
        for (Three.Light l : points) Three.freeShadow(l);
        for (JSObject o : own) Three.disposeAny(o);
        own.clear();
        Three.sceneClear(scene);
    }

    /** 編譯所有材質、上傳所有貼圖，五台車都擺好在 1 個像素裡畫一次（之後的畫面會蓋過去；原 garWarm）。 */
    public void warm(Three.Camera cam) {
        try {
            Gfx.renderer.compile(scene, Gfx.camera);
            JSObject extra = Js.arr();
            for (Three.Texture t : banTex) Js.push(extra, t);
            for (Three.Texture t : livTex) Js.push(extra, t);
            Three.initTextures(Gfx.renderer, scene, extra);
            for (CarModel m : cars) {
                m.group.setVisible(true);
                m.group.getPosition().setZ(0);
            }
            Three.warmRender(Gfx.renderer, scene, cam);
        } catch (Throwable e) {
            // 預先上傳失敗不影響之後的畫面
        }
    }
}
