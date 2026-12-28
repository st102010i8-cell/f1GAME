package com.grid2026.render;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.MirrorGl;
import com.grid2026.bridge.Three;
import com.grid2026.save.Settings;
import org.teavm.jso.JSObject;

/**
 * 後照鏡（3.3）。
 *
 * <ul>
 *   <li>設定 assist.mirror：「off」關閉；「auto」駕駛艙視角用車上的左右後照鏡（直拿時在畫面外，改用上方後視畫面）、追尾與車頂視角在畫面上方顯示寬幅後視畫面；
 *       「top」所有視角都在畫面上方顯示。</li>
 *   <li>往後看的攝影機（視角 50°）在駕駛頭部後上方、尾翼後面，拍不到自己的車；畫進一張低解析度的 render target
 *       （上方後視畫面約為框的 CSS 大小，手機較小）。駕駛艙的兩面鏡片貼這張圖的左右兩段；上方後視畫面在主畫面畫完後
 *       用 setViewport／setScissor 畫在 #rMirror 框裡（圓角，框線是 HTML）。</li>
 *   <li>鏡中左右翻過來：從左後方接近的車出現在鏡子左邊。</li>
 *   <li>省效能：後照鏡不畫陰影（不更新陰影貼圖）、觀眾與看台、樹、遠山、雲、輪胎煙與賽車線（這些放在圖層 1，
 *       後照鏡的攝影機只看圖層 0），只畫賽道、護牆、建築與車；低畫質每 2 格更新一次；FPS 不夠時先降後照鏡的解析度
 *       （100% → 75% → 50%），再降主畫面。</li>
 *   <li>只在比賽與計時賽進行中顯示與繪製（選單、車庫、選賽道、暫停、結算、倒數紅燈與起跑提示時都不畫）；向後看時不顯示。</li>
 * </ul>
 */
public final class Mirror {
    private Mirror() {
    }

    /** render target 與鏡框的長寬比。 */
    public static final double ASPECT = 2.9;
    /** 後照鏡攝影機在車上的位置與注視點（車頭 +z）：頭部後上方、尾翼（z ≈ −2.25..−2.54、頂端 ≈ 1.0 m）後面。 */
    private static final double CAM_Y = 1.12, CAM_Z = -2.78, LOOK_Y = 0.9, LOOK_Z = -40;
    /** 駕駛艙鏡片：鏡框（寬 0.15、高 0.07、深 0.05，中心 (±0.47, 0.79, 0.80)）朝駕駛那一面。 */
    private static final double GL_X = 0.47, GL_Y = 0.79, GL_Z = 0.772, GL_W = 0.13, GL_H = 0.054;

    /** 車頭視角看得到的車外後照鏡（{@link CarBuild} 的 mirrors）：鏡面的中心與大小，比灰色底板往駕駛那邊一點點。 */
    private static final double GO_X = 0.6, GO_Y = 0.737, GO_Z = 0.6745, GO_W = 0.132, GO_H = 0.048;

    private static JSObject M;
    private static Three.Mesh glL, glR, goL, goR;
    private static CarModel glFor;
    /** 這一格要不要畫上方後視畫面、駕駛艙鏡片。 */
    private static boolean top, side, roof, want;
    /** 上一格有沒有在用（效能面板與動態解析度用）。 */
    private static boolean wasOn;
    private static int frameNo, calls;
    private static boolean fresh = true;
    /** 動態解析度：後照鏡自己的比例（1、0.75、0.5）。 */
    private static double scale = 1;
    private static double rectT, blockT;
    /** 框剛出現後的一小段時間（秒）：換視角時按鈕和框還會再移一次位置，這段時間每一格都重量，畫面才不會和框錯開。 */
    private static double settleT;
    private static boolean blocked;
    private static final double[] R = new double[4];
    private static double rx, ry, rw, rh, rrad;
    private static boolean shownTop, shownTag;
    private static double fdt, zoneT;
    private static java.util.List<com.grid2026.race.RaceSession.Car> cars;
    private static com.grid2026.race.RaceSession.Car player;
    /**
     * 後照鏡裡：超過 CAR_FAR 的車不畫；超過 CAR_BARE 只畫車身；超過 CAR_LOD 藏起小零件（清單見 {@link CarModel#mirrorLite}）
     * （後照鏡解析度低，遠一點的小零件看不出來，省繪製次數）。
     */
    private static final double CAR_FAR = 140, CAR_BARE = 45, CAR_LOD = 14;
    private static final double[] PJ = new double[3];

    /** 主攝影機也看圖層 1（啟動時一次）。 */
    public static void install() {
        MirrorGl.enableLayer(Gfx.camera, MirrorGl.SKIP_LAYER);
    }

    /** 物件（含底下全部）後照鏡不畫。 */
    public static void skip(Three.Obj3D o) {
        MirrorGl.layerOnly(o, MirrorGl.SKIP_LAYER);
    }

    /** 物件標成後照鏡不畫（之後合併的網格也保留這個標記，蓋好賽道後由 {@link #tagTrack} 一次放進圖層 1）。 */
    public static void mark(Three.Obj3D o) {
        Three.userData(o, "nomir", 1);
    }

    /** 賽道蓋好之後：標記過的東西都放到圖層 1。 */
    public static void tagTrack(Three.Obj3D group) {
        MirrorGl.tagSkip(group, MirrorGl.SKIP_LAYER);
    }

    /** 設定值（不認得的值當作 auto）。 */
    public static String mode() {
        String m = Settings.a("mirror");
        return "off".equals(m) || "top".equals(m) ? m : "auto";
    }

    private static Dom.El $(String id) {
        return Dom.byId(id);
    }

    private static void ensure(CarModel m) {
        if (M == null) M = MirrorGl.init(300, 104);
        if (glFor != m) {
            MirrorGl.freeGlass(glL);
            MirrorGl.freeGlass(glR);
            MirrorGl.freeGlass(goL);
            MirrorGl.freeGlass(goR);
            glL = glR = goL = goR = null;
            glFor = m;
            if (m != null) {
                // 左鏡（車的 +x，駕駛看是左邊）：畫面左緣取原圖 u = 1（車的左後方最外側），右緣取 0.55；右鏡對稱
                glL = MirrorGl.glass(M, m.group, GL_X, GL_Y, GL_Z, GL_W, GL_H, 1.0, 0.55, 0.22, 0.78);
                glR = MirrorGl.glass(M, m.group, -GL_X, GL_Y, GL_Z, GL_W, GL_H, 0.45, 0.0, 0.22, 0.78);
                Three.Obj3D body = m.sprung != null ? m.sprung : m.group; // 車外的鏡子跟著車身傾斜
                goL = MirrorGl.glass(M, body, GO_X, GO_Y, GO_Z, GO_W, GO_H, 1.0, 0.55, 0.22, 0.78);
                goR = MirrorGl.glass(M, body, -GO_X, GO_Y, GO_Z, GO_W, GO_H, 0.45, 0.0, 0.22, 0.78);
            }
        }
    }

    /**
     * 比賽進行中每格（畫面之前）：決定這一格畫哪一種後照鏡、更新攝影機。不在比賽進行中的格子不要呼叫，
     * {@link #beforeDraw} 會把後照鏡收起來。
     */
    /**
     * 3.4：暫停中在設定畫面調整後照鏡（大小、位置、透明度）時的即時預覽：一律畫上方後視畫面（不管視角、紅燈或提示）。
     * 由主迴圈在預覽期間每格設成 true、呼叫 {@link #frame}。
     */
    public static boolean preview;

    public static void frame(java.util.List<com.grid2026.race.RaceSession.Car> all, com.grid2026.race.RaceSession.Car p, int camMode, boolean lookBack, double dt) {
        cars = all;
        player = p;
        CarModel me = p == null ? null : p.model;
        fdt = dt;
        String m = mode();
        boolean on = !"off".equals(m) && !lookBack && me != null;
        if ((blockT -= dt) <= 0) {
            blockT = 0.25;
            // 倒數紅燈、起跑提示（離合器）、暖胎圈的上方提示（回發車格、停太久倒數）出現時不顯示上方後視畫面，不會蓋到它們
            blocked = Dom.shown($("startl")) || Dom.shown($("launchTip")) || Dom.shown($("gridCue"))
                    || com.grid2026.ui.Tutorial.coversMirror(); // 3.3.1：暖胎圈的上方提示也一樣
        }
        // 直拿時駕駛艙左右的鏡子在畫面外：改用上方的後視畫面
        side = on && "auto".equals(m) && camMode == 1 && !preview && Dom.width() > Dom.height() * 1.05;
        top = on && !side && (!blocked || preview);
        roof = on && camMode == 2 && !preview; // 車頭視角：左右鏡用同一張後照鏡畫面
        want = side || top || roof;
        if (want) {
            ensure(me);
            MirrorGl.pose(M, me.group, CAM_Y, CAM_Z, LOOK_Y, LOOK_Z);
        }
        if (side) {
            if ((zoneT -= dt) <= 0) {
                zoneT = 0.5;
                boolean first = com.grid2026.input.TouchLayout.mirrorZones == null;
                com.grid2026.input.TouchLayout.mirrorZones = new double[][] {zone(me, 1), zone(me, -1)};
                if (first) {
                    // 剛換到駕駛艙：馬上讓開後照鏡，不等每 0.5 秒的檢查（這一格的攝影機矩陣可能還是舊的，0.1 秒後再量一次）
                    zoneT = 0.1;
                    com.grid2026.input.TouchLayout.schedule();
                }
            }
        } else if (com.grid2026.input.TouchLayout.mirrorZones != null) {
            com.grid2026.input.TouchLayout.mirrorZones = null;
            zoneT = 0;
            com.grid2026.input.TouchLayout.schedule(); // 離開駕駛艙：按鈕回到原來的位置
        }
    }

    /** 一面後照鏡（含鏡框）在畫面上的範圍（CSS px，多留 4 px）。 */
    private static double[] zone(CarModel me, int sd) {
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9, W = Dom.width(), H = Dom.height();
        for (int i = 0; i < 4; i++) {
            double x = sd * GL_X + ((i & 1) == 0 ? -0.075 : 0.075), y = GL_Y + ((i & 2) == 0 ? -0.035 : 0.035);
            MirrorGl.project(M, me.group, Gfx.camera, x, y, GL_Z, PJ);
            if (PJ[2] == 0) return new double[] {0, 0, 0, 0};
            double sx = (PJ[0] + 1) / 2 * W, sy = (1 - PJ[1]) / 2 * H;
            x0 = Math.min(x0, sx);
            x1 = Math.max(x1, sx);
            y0 = Math.min(y0, sy);
            y1 = Math.max(y1, sy);
        }
        return new double[] {x0 - 4, y0 - 4, x1 + 4, y1 + 4};
    }

    /** 主畫面畫之前：需要時把後照鏡畫進 render target，鏡片與上方的框依這一格的狀態顯示或收起。 */
    public static void beforeDraw() {
        double dt = fdt;
        fdt = 0;
        boolean editing = com.grid2026.input.TouchEdit.on;
        Dom.El fr = $("rMirror");
        if (fr != null && !editing && fr.isHidden() == top) {
            fr.setHidden(!top);
            settleT = 0.6;
        }
        settleT -= dt;
        shownTop = top;
        if (glL != null) {
            if (glL.isVisible() != side) {
                glL.setVisible(side);
                glR.setVisible(side);
            }
        }
        if (goL != null && goL.isVisible() != roof) {
            goL.setVisible(roof);
            goR.setVisible(roof);
        }
        calls = 0;
        if (!want) {
            wasOn = false;
            fresh = true;
            return;
        }
        // 大小：上方後視畫面依框的 CSS 大小（最多 2 倍像素，低畫質 1.25 倍），駕駛艙鏡片用固定大小；再乘上動態解析度的比例
        if (top && ((rectT -= dt) <= 0 || settleT > 0 || rw == 0)) {
            rectT = 0.25;
            measure(fr);
        }
        double base;
        if (top && rw > 0) base = rw * Math.min(Dom.dpr(), Gfx.lv == 0 ? 1.25 : 2);
        else base = Dom.body().getClassList().contains("compact") ? 300 : 360;
        base = Math.max(160, Math.min(Gfx.lv == 0 ? 440 : 640, base));
        int w = (int) Math.round(base * scale), h = (int) Math.round(w / ASPECT);
        MirrorGl.setSize(M, w, h);
        frameNo++;
        int every = Gfx.lv == 0 ? 2 : 1; // 低畫質每 2 格更新一次
        if (fresh || frameNo % every == 0) {
            carsLite(true);
            Look.main(MirrorGl.camera(M));
            calls = MirrorGl.renderTarget(M, Gfx.renderer, Gfx.scene);
            Look.raw();
            carsLite(false);
            fresh = false;
        }
        wasOn = true;
    }

    /** 後照鏡畫之前（on）：遠的車藏起來、中距離的車藏小零件；畫完（off）照主畫面的狀態還原。 */
    private static void carsLite(boolean on) {
        if (!on) {
            for (Three.Obj3D o : hidden) o.setVisible(true);
            hidden.clear();
            return;
        }
        if (cars == null || player == null) return;
        for (com.grid2026.race.RaceSession.Car c : cars) {
            if (c == player) continue;
            double dx = c.rx - player.rx, dz = c.rz - player.rz, d2 = dx * dx + dz * dz;
            if (d2 > CAR_FAR * CAR_FAR) hide(c.model.group);
            else if (d2 > CAR_BARE * CAR_BARE) for (Three.Obj3D o : c.model.mirrorBare) hide(o);
            else if (d2 > CAR_LOD * CAR_LOD) for (Three.Obj3D o : c.model.mirrorLite) hide(o);
        }
    }

    private static final java.util.List<Three.Obj3D> hidden = new java.util.ArrayList<>();

    private static void hide(Three.Obj3D o) {
        if (!o.isVisible()) return;
        o.setVisible(false);
        hidden.add(o);
    }

    /** 量後照鏡框的位置（框線以內的範圍，含縮放）。 */
    private static void measure(Dom.El fr) {
        if (fr == null || !Dom.shown(fr)) {
            rw = 0;
            return;
        }
        Dom.rect(fr, R);
        double ow = fr.getOffsetWidth(), s = ow > 0 ? (R[2] - R[0]) / ow : 1;
        double b = Dom.cssNum(fr, "borderTopWidth");
        if (Double.isNaN(b)) b = 0;
        double in = b * s;
        rx = R[0] + in;
        ry = R[1] + in;
        rw = R[2] - R[0] - 2 * in;
        rh = R[3] - R[1] - 2 * in;
        double rad = Dom.cssNum(fr, "borderTopLeftRadius");
        rrad = Math.max(0, (Double.isNaN(rad) ? 0 : rad) * s - in);
    }

    /** 主畫面畫完之後：上方後視畫面。 */
    public static void afterDraw() {
        if (top && want && rw > 1) MirrorGl.overlay(M, Gfx.renderer, rx, ry, rw, rh, rrad, com.grid2026.input.MirrorBox.alpha());
        want = top = side = roof = false; // 下一格重新決定（不在比賽進行中的格子就不畫）
    }

    /** 這一格後照鏡的繪製次數（效能面板加在主畫面上）。 */
    public static int calls() {
        return calls;
    }

    /** 後照鏡正在用（動態解析度先降它）。 */
    public static boolean active() {
        return wasOn;
    }

    /** FPS 不夠：先降後照鏡的解析度；傳回 true 表示降了。 */
    public static boolean lower() {
        if (!wasOn || scale <= 0.5) return false;
        scale = Math.max(0.5, scale - 0.25);
        return true;
    }

    /** 有餘裕（主畫面已經是 100%）：後照鏡的解析度升回來；傳回 true 表示升了。 */
    public static boolean raise() {
        if (scale >= 1) return false;
        scale = Math.min(1, scale + 0.25);
        return true;
    }

    /** 直接設定解析度比例（動態解析度確認「降了有沒有用」時還原用；4.0.0-alpha.81）。 */
    public static void scale(double v) {
        scale = v;
    }

    public static double scale() {
        return scale;
    }

    /** 不在比賽中的格子（選單、車庫、選賽道；這些畫面不經過 {@link #beforeDraw}）：後照鏡框收起來。 */
    public static void idle() {
        want = top = side = roof = false;
        wasOn = false;
        fresh = true;
        if (shownTop || glL != null && (glL.isVisible() || goL.isVisible())) {
            shownTop = false;
            Dom.El fr = $("rMirror");
            if (fr != null && !com.grid2026.input.TouchEdit.on) fr.setHidden(true);
            if (glL != null) {
                glL.setVisible(false);
                glR.setVisible(false);
                goL.setVisible(false);
                goR.setVisible(false);
            }
        }
    }

    /** 換賽道、離開比賽：鏡片跟著車一起釋放。 */
    public static void forget() {
        MirrorGl.freeGlass(glL);
        MirrorGl.freeGlass(glR);
        MirrorGl.freeGlass(goL);
        MirrorGl.freeGlass(goR);
        glL = glR = goL = goR = null;
        glFor = null;
        want = top = side = roof = false;
        Dom.El fr = $("rMirror");
        if (fr != null && !com.grid2026.input.TouchEdit.on) fr.setHidden(true);
    }

    /** 「後方」標籤（向後看時，畫面上方中間）。 */
    public static void tag(boolean on) {
        if (on == shownTag) return;
        shownTag = on;
        Dom.El t = $("backTag");
        if (t != null) t.setHidden(!on);
    }

    /** 給測試讀：{"top":…, "side":…, "w":…, "h":…, "scale":…, "rect":[x,y,w,h]}。 */
    public static String debug() {
        int w = 0, h = 0;
        if (M != null) {
            w = (int) com.grid2026.bridge.Js.num(M, "w");
            h = (int) com.grid2026.bridge.Js.num(M, "h");
        }
        return "{\"top\":" + shownTop + ",\"side\":" + (glL != null && glL.isVisible()) + ",\"w\":" + w + ",\"h\":" + h + ",\"scale\":" + scale + ",\"calls\":" + calls
                + ",\"rect\":[" + Math.round(rx) + "," + Math.round(ry) + "," + Math.round(rw) + "," + Math.round(rh) + "]}";
    }
}
