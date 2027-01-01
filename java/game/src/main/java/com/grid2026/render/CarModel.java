package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.People;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.car.Team;
import com.grid2026.tyre.Tyres;

import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 賽車 3D 模型（4.0 重做；2026 年規則的外形：軸距 3.4 m、車寬 1.9 m、較窄的輪胎、會動的前後翼襟翼）。
 *
 * <p>外形在 {@link CarShape}／{@link CarBuild}（連續曲面，全部用程式產生）、塗裝與貼圖在 {@link CarPaint}，
 * 這裡把零件組成一台車：
 * <ul>
 *   <li>零件依材質合併：烤漆（車身、翼片、端板、防護環、頭盔共用車隊塗裝貼圖）、其他零件（碳纖維、底板、橡膠、金屬、內裝：
 *       每個頂點自己的顏色與光澤），再加車號、色環、尾燈、陰影。</li>
 *   <li>幾何所有車共用；一台車自己的只有車號貼圖。塗裝貼圖與材質同一支車隊共用，換成另一種大小、又沒有車在用時釋放。</li>
 *   <li>三級細節（{@link #setLevel}）：近、中、遠；每一級用哪一種細緻度依畫質決定，換級只換幾何，物件不變。</li>
 * </ul>
 */
public final class CarModel {
    // ---- 一台車的物件 ----
    /** 整台車（位置與朝向由 CameraRig.syncModels 每格設定）。 */
    public final Three.Obj3D group;
    /** 前翼與後翼可動襟翼（主動空力）。 */
    public final Three.Obj3D fFlap, rFlap;
    /** 四個輪子（滾動）與兩個前輪轉向軸。 */
    public final List<Three.Obj3D> wheels = new ArrayList<>(), steer = new ArrayList<>();
    /** 頭盔與上半身、方向盤（轉動）與方向盤支架。 */
    public final Three.Obj3D head, sw, swT;
    /** 方向柱、車身、防護環、方向盤螢幕。 */
    public Three.Mesh col, body, halo, scr;
    /** 遠距離時藏起來的小零件（{@link #setLevel} 會處理；這些零件遠處已經併進車身）。 */
    public final List<Three.Obj3D> lod = new ArrayList<>();
    /** 駕駛艙視角時藏起的近處零件。 */
    public List<Three.Obj3D> cpNear;
    /** 後照鏡裡中距離的車藏起來的零件（只留車身、黑色零件、前翼與輪胎）。 */
    public List<Three.Obj3D> mirrorLite;
    /**
     * 3.5：懸吊以上的車身（輪子與地面陰影以外的全部零件）。電腦車用它做煞車點頭、加速蹲尾、過彎側傾、
     * 壓路緣的震動；玩家的車不動它（手感與鏡頭不變）。
     */
    public Three.Obj3D sprung;
    /** 後照鏡裡很遠的車藏起來的零件（只留車身）。 */
    public List<Three.Obj3D> mirrorBare;
    /** 駕駛艙視角才加上的零件（4.0 起駕駛艙真的有內裝，這裡是換成駕駛艙版的黑色零件網格）。 */
    public Three.Mesh cpWell;
    /** 現在是否為駕駛艙視角。 */
    public boolean cpOn;
    /** 這台車自己的材質、貼圖、幾何（拆掉時釋放）。 */
    final List<Three.Material> ownMat = new ArrayList<>();
    final List<Three.Texture> ownTex = new ArrayList<>();
    final List<Three.Geometry> ownGeo = new ArrayList<>();

    private Three.Mesh shade, parts, num, light, rainGlow, amber, helmet, swMesh, fMesh, rMesh;
    /** 駕駛艙視角的雙手與袖子（{@link People#hands}）：玩家的車比賽開始前做好，第一次切到駕駛艙視角才不會頓一下。 */
    private JSObject hands;
    private Team team;
    /** 撥片與按鍵：左右手的食指（換檔）、拇指（直線模式、超車模式）按下去之後過了幾秒；上一格的檔位與模式。 */
    private final double[] press = {9, 9, 9, 9};
    private int gear0;
    private boolean x0, ot0;
    /** 剛換成駕駛艙視角：第一格只記下檔位與模式，不做動作（4.0.0-alpha.120）。 */
    private boolean handsNew;
    private final Three.Mesh[] tyre = new Three.Mesh[4], bands = new Three.Mesh[4];
    /** 4.0.0-alpha.8：煞車碟發熱的光圈、輪輻轉快時的模糊圓盤（材質每台車自己的，透明度各自變化）。 */
    private final Three.Mesh[] glow = new Three.Mesh[4], blur = new Three.Mesh[4];
    private Three.Material glowF, glowR, blurMat;
    private double heatF, heatR, spinK;
    private Skin skin;
    /** 車號與隊名的貼片（{@link #renumber} 換掉）。 */
    private Three.Texture numTex;
    private Three.Material numMat;
    private int numSize;
    private int level = -1, comp = 1;

    // ---- 共用（所有車） ----
    /** 碳纖維、底板、輪胎與內裝共用同一種材質（顏色與光澤在頂點上）；配方色環、尾燈、螢幕、影子各一種。 */
    public static Three.Material carbon, floorMat, rubber, darkMat, bandMat, visorMat, lightMat, amberMat, exhMat, screenMat, shadowMat;
    /** 三種配方的色環。 */
    private static Three.Material[] bandMats;
    private static Three.Texture bandTex;
    private static Three.Geometry screenGeo;
    /** 烤漆倒影用的天空顏色與強度（比賽、車庫各自設定）。 */
    private static Three.Color envTop, envHor;
    private static JSObject envK;

    /** 一支車隊的塗裝材質（同車隊的車共用）。 */
    private static final class Skin {
        Three.Material mat;
        Three.Texture tex;
        String code;
        int refs, size;
    }

    private static final Map<String, Skin> SKIN = new HashMap<>();

    private CarModel(Three.Obj3D group, Three.Obj3D fFlap, Three.Obj3D rFlap, Three.Obj3D head, Three.Obj3D sw, Three.Obj3D swT) {
        this.group = group;
        this.fFlap = fFlap;
        this.rFlap = rFlap;
        this.head = head;
        this.sw = sw;
        this.swT = swT;
    }

    /** 建立共用材質（第一次造車時）。 */
    private static void mats() {
        if (carbon != null) return;
        envTop = Three.colorRGB(.33, .53, .78);
        envHor = Three.colorRGB(.8, .86, .9);
        envK = Three.uniformF(1);
        carbon = Look.car(Three.carMaterial(Params.of().o("map", CarPaint.weave()).get(), envTop, envHor, envK));
        floorMat = rubber = darkMat = visorMat = exhMat = carbon;
        bandMats = new Three.Material[Tyres.COL.length];
        bandTex = CarPaint.band();
        for (int i = 0; i < bandMats.length; i++) bandMats[i] = bandMat(Three.color(Tyres.COL[i]));
        bandMat = bandMats[1];
        lightMat = Look.glow(Three.basic(Params.of().hex("color", 0xff2418).get()));
        amberMat = Look.glow(Three.basic(Params.of().hex("color", 0xffa316).get()));
        screenMat = Look.glow(Three.basic(Params.of().hex("color", 0x1b4a63).get()));
        shadowMat = Look.dark(Three.basic(Params.of().o("map", CarPaint.shadow()).b("transparent", true).b("depthWrite", false).get()));
        screenGeo = Three.box(1, 1, 1);
    }

    /** 胎壁色環的材質（車庫自己的一份也用它；顏色是一般的 sRGB）。 */
    static Three.Material bandMat(Three.Color c) {
        mats();
        return Three.basic(Params.of().o("map", bandTex).o("color", Three.colorRGB(c.getR(), c.getG(), c.getB()).convertSRGBToLinear()).b("transparent", true).b("depthWrite", false).get());
    }

    /** 室外：烤漆映出目前賽道的天空。 */
    public static void envSky() {
        if (envTop == null || Gfx.skyTop == null) return;
        envTop.copy(Gfx.skyTop);
        envHor.copy(Gfx.skyHor);
        Three.setUniform(envK, 1);
    }

    /** 室內（車庫）：映出燈光明亮的天花板。 */
    public static void envRoom() {
        if (envTop == null) return;
        envTop.setRGB(.86, .88, .92);
        envHor.setRGB(.36, .38, .42);
        Three.setUniform(envK, .8);
    }

    /**
     * 車隊的塗裝（同一種大小共用）。比賽中別隊的車在中畫質用小一號的貼圖；同一隊另一種大小的沒有車在用時就釋放，
     * 所以一隊最多只留一份沒在用的，來回換車隊、換畫質都不會累積。
     */
    private static Skin skin(Team t, boolean near) {
        int z = CarPaint.size(near);
        Skin s = SKIN.get(t.code + z);
        trim(t.code, z);
        if (s == null) {
            s = new Skin();
            s.code = t.code;
            s.size = z;
            s.tex = CarPaint.livery(t, z);
            s.mat = Look.car(Three.carMaterial(Params.of().o("map", s.tex).get(), envTop, envHor, envK));
            SKIN.put(t.code + z, s);
        }
        s.refs++;
        return s;
    }

    /** 釋放這一隊不是 keep 大小、又沒有車在用的塗裝。 */
    private static void trim(String code, int keep) {
        for (int z = 512; z <= 1024; z *= 2) {
            Skin o = z == keep ? null : SKIN.get(code + z);
            if (o == null || o.refs > 0) continue;
            SKIN.remove(code + z);
            free(o);
        }
    }

    private static void free(Skin s) {
        s.mat.dispose();
        s.tex.dispose();
    }

    /** 車號貼圖（頒獎典禮車手衣服上也用；用完由呼叫的一方釋放）。 */
    static Three.Texture numberTex(int n, Team t) {
        return Gfx.canvasTex(128, 128, (c, w, h) -> {
            c.setFillStyle(t.acc);
            c.setFont("800 96px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.fillText(String.valueOf(n), w / 2.0, h / 2.0 + 6);
        }, false);
    }

    private static Three.Geometry shadowGeo, shadowFar;

    /** 影子與幽靈車用的簡化外形（整台車合成一個幾何；far = 最簡單的一級；所有車隊共用，不釋放）。 */
    static Three.Geometry shadowGeo(boolean far) {
        if (far ? shadowFar == null : shadowGeo == null) {
            CarModel m = make(Team.ALL[0], Team.ALL[0].nums[0], false);
            m.setLevel(far ? 2 : 1);
            Three.Geometry g = Three.flatten(m.group);
            if (far) shadowFar = g;
            else shadowGeo = g;
            m.dispose();
        }
        return far ? shadowFar : shadowGeo;
    }

    // ================= 組裝 =================
    /** 每一級（近、中、遠）在低、中、高畫質用的細緻度。 */
    private static final int[][] DETAIL = {{2, 2, 3}, {1, 2, 3}, {0, 1, 3}};

    /** 造一台車（近看用的塗裝貼圖）。 */
    public static CarModel make(Team t, int num) {
        return make(t, num, true);
    }

    /** 造一台車：一次組好，近、中、遠用 {@link #setLevel} 換。near = 塗裝用近看的大小（別隊的車在比賽中用小的）。 */
    public static CarModel make(Team t, int num, boolean near) {
        mats();
        CarModel m = new CarModel(Three.group(), Three.group(), Three.group(), Three.group(), Three.group(), Three.group());
        m.skin = skin(t, near);
        m.team = t;
        Three.Material paint = m.skin.mat;
        m.numSize = near && Gfx.lv > 0 ? 512 : 256;
        Three.Texture dt = CarPaint.decals(t, num, m.numSize);
        Three.Material dm = Look.car(Three.carMaterial(Params.of().o("map", dt).b("transparent", true).b("depthWrite", false).get(), envTop, envHor, envK));
        m.ownTex.add(dt);
        m.ownMat.add(dm);
        m.numTex = dt;
        m.numMat = dm;
        CarShape.Set g = CarShape.get(DETAIL[Gfx.lv][0]);
        Three.Obj3D sp = m.sprung = Three.group();
        m.group.add(sp);
        m.body = mesh(g.body, paint, sp);
        m.parts = m.cpWell = mesh(g.parts, carbon, sp);
        m.halo = mesh(g.haloCp, paint, sp);
        m.num = mesh(g.num, dm, sp);
        m.light = mesh(g.light, lightMat, sp);
        sp.add(m.rainGlow = rainGlow());
        m.amber = mesh(g.amber, amberMat, sp);
        m.amber.setVisible(false);
        m.amber.setCastShadow(false);
        m.col = mesh(g.col, carbon, sp);
        sp.add(m.head);
        m.helmet = mesh(g.head, paint, m.head);
        // 襟翼：群組在轉軸上
        m.fFlap.getPosition().set(0, CarBuild.F_PIVOT[1], CarMesh.FRONT - CarBuild.F_PIVOT[0]);
        m.rFlap.getPosition().set(0, CarBuild.R_PIVOT[1], CarMesh.FRONT - CarBuild.R_PIVOT[0]);
        sp.add(m.fFlap);
        sp.add(m.rFlap);
        m.fMesh = mesh(g.fFlap, paint, m.fFlap);
        m.rMesh = mesh(g.rFlap, paint, m.rFlap);
        // 方向盤：螢幕是單獨的方塊（駕駛艙視角時換成即時畫面，見 ui/Hud）
        m.swT.getPosition().set(CameraRig.CP_SW0[0], CameraRig.CP_SW0[1], CameraRig.CP_SW0[2]);
        m.swT.getRotation().setX(0.38);
        sp.add(m.swT);
        m.swT.add(m.sw);
        m.swMesh = mesh(g.sw, carbon, m.sw);
        m.scr = mesh(screenGeo, screenMat, m.sw);
        m.scr.getScale().set(0.085, 0.05, 0.004);
        m.scr.getPosition().set(0, 0.012, -0.017);
        // 輪子：右側的繞垂直軸轉半圈，外側永遠朝外
        double[][] at = {{0.80, 1.75}, {-0.80, 1.75}, {0.76, -1.65}, {-0.76, -1.65}};
        for (int i = 0; i < 4; i++) {
            Three.Obj3D piv = Three.group(), wh = Three.group();
            piv.getPosition().set(at[i][0], 0.36, at[i][1]);
            piv.add(wh);
            m.group.add(piv);
            m.tyre[i] = mesh(i < 2 ? g.wheelF[1] : g.wheelR[1], rubber, wh);
            m.bands[i] = mesh(i < 2 ? CarShape.get(1).bandF : CarShape.get(1).bandR, bandMat, wh);
            m.bands[i].setCastShadow(false);
            if (i % 2 == 1) {
                m.tyre[i].getRotation().setY(Math.PI);
                m.bands[i].getRotation().setY(Math.PI);
            }
            m.wheels.add(wh);
            if (Gfx.lv >= 1) {
                if (m.blurMat == null) m.wheelFx();
                double x = CarBuild.rimX(i < 2), sd = i % 2 == 1 ? -1 : 1;
                Three.Mesh gl = m.glow[i] = Three.mesh(glowGeo, i < 2 ? m.glowF : m.glowR), bl = m.blur[i] = Three.mesh(blurGeo, m.blurMat);
                gl.getPosition().setX(sd * (x + .004)); // 畫在輪輻前面：輪輻轉快時是半透明的，光會透出來
                bl.getPosition().setX(sd * (x + .002));
                for (Three.Mesh q : new Three.Mesh[] {gl, bl}) {
                    q.getRotation().setY(sd * Math.PI / 2);
                    q.setCastShadow(false);
                    q.setVisible(false);
                    piv.add(q); // 不跟著輪子滾：圓形的東西轉不轉都一樣
                }
                bl.setRenderOrder(1);
                gl.setRenderOrder(2);
            }
            if (i < 2) m.steer.add(piv);
        }
        Three.Mesh sh = m.shade = mesh(CarShape.shadow(), shadowMat, m.group);
        sh.getPosition().setY(0.035);
        sh.setCastShadow(false);
        m.num.setCastShadow(false);
        m.light.setCastShadow(false);
        m.lod.add(m.num);
        m.lod.add(m.col);
        m.lod.add(m.helmet);
        m.lod.add(m.halo);
        m.lod.add(m.fMesh);
        m.lod.add(m.rMesh);
        m.lod.add(m.swMesh);
        m.lod.add(m.scr);
        for (Three.Mesh b : m.bands) m.lod.add(b);
        m.cpNear = new ArrayList<>();
        m.cpNear.add(m.num);
        m.mirrorLite = new ArrayList<>();
        m.mirrorBare = new ArrayList<>();
        for (Three.Obj3D o : new Three.Obj3D[] {m.num, m.col, m.light, m.rMesh, m.swMesh, m.scr, m.bands[0], m.bands[1], m.bands[2], m.bands[3], sh}) {
            m.mirrorLite.add(o);
            m.mirrorBare.add(o);
        }
        for (Three.Obj3D o : new Three.Obj3D[] {m.parts, m.halo, m.helmet, m.fMesh, m.tyre[0], m.tyre[1], m.tyre[2], m.tyre[3]}) m.mirrorBare.add(o);
        m.setLevel(0);
        m.setAero(0);
        return m;
    }

    private static Three.Geometry glowGeo, blurGeo, rainGeo;
    private static Three.Texture blurTex;
    /** 雨燈光暈的材質（全部的車共用）。 */
    private static Three.Material rainMat;

    /** 雨燈的光暈（4.0.0-alpha.108）：一片朝後的平面，只有後面的車看得到。 */
    private static Three.Mesh rainGlow() {
        if (rainGeo == null) {
            rainGeo = Three.plane(1.3, .85);
            Three.Texture t = Gfx.canvasTex(64, 64, (c, w, h) -> {
                Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 0, w / 2.0, h / 2.0, w / 2.0);
                g.addColorStop(0, "rgba(255,70,50,1)");
                g.addColorStop(.18, "rgba(255,40,26,.55)");
                g.addColorStop(.5, "rgba(255,24,14,.16)");
                g.addColorStop(1, "rgba(255,20,10,0)");
                c.setFillGradient(g);
                c.fillRect(0, 0, w, h);
            }, false);
            Gfx.keep(t);
            rainMat = Look.glow(Three.basic(Params.of().o("map", t).b("transparent", true).b("depthWrite", false).i("blending", Three.ADDITIVE_BLENDING).b("fog", false).get()));
        }
        Three.Mesh q = Three.mesh(rainGeo, rainMat);
        q.getPosition().set(0, .40, CarMesh.FRONT - 4.17);
        q.getRotation().setY(Math.PI);
        q.setRenderOrder(5); // 在水花（4.5）之後畫：光從水霧裡透出來
        q.setCastShadow(false);
        q.setVisible(false);
        return q;
    }

    /** 輪子特效的共用幾何、貼圖與這台車自己的材質。 */
    private void wheelFx() {
        if (glowGeo == null) {
            glowGeo = Three.ring(CarBuild.DISC_IN, CarBuild.DISC_OUT, 28);
            blurGeo = Three.circle(.2165, 28);
            blurTex = Gfx.canvasTex(128, 128, (c, w, h) -> {
                c.clearRect(0, 0, w, h);
                // 由外往內一圈圈疊上去：輪輻末端較淡、中段較實、輪轂是空的（看得到原本的輪轂）
                double[][] k = {{1, .72}, {.86, .74}, {.72, .80}, {.62, .84}, {.48, .86}, {.36, .88}};
                for (int i = 0; i < k.length; i++) {
                    double r1 = k[i][0], r0 = i + 1 < k.length ? k[i + 1][0] : .27;
                    c.setStrokeStyle("rgba(58,62,67," + k[i][1] + ")");
                    c.setLineWidth((r1 - r0) * w / 2);
                    c.beginPath();
                    c.arc(w / 2.0, h / 2.0, (r1 + r0) / 2 * w / 2, 0, Math.PI * 2);
                    c.stroke();
                }
            }, false);
            Gfx.keep(blurTex);
        }
        glowF = Look.glow(Three.basic(Params.of().hex("color", 0xff5208).b("transparent", true).n("opacity", 0).b("depthWrite", false).i("blending", Three.ADDITIVE_BLENDING).b("fog", false).get()));
        glowR = Look.glow(Three.basic(Params.of().hex("color", 0xff5208).b("transparent", true).n("opacity", 0).b("depthWrite", false).i("blending", Three.ADDITIVE_BLENDING).b("fog", false).get()));
        blurMat = Three.lambert(Params.of().o("map", blurTex).b("transparent", true).n("opacity", 0).b("depthWrite", false).get());
        ownMat.add(glowF);
        ownMat.add(glowR);
        ownMat.add(blurMat);
    }

    /**
     * 每格更新輪子的特效（只在畫面上）：decel = 減速度（m/s²，正數是煞車）、v = 車速。
     * 煞車碟依「車速 × 減速度」升溫、隨車速降溫，前輪比後輪熱；輪子轉快時輪輻糊成一片，不會看起來倒轉或閃爍。
     */
    public void wheelTick(double decel, double v, double dt) {
        if (blurMat == null || dt <= 0) return;
        double in = decel > 8 ? (decel - 8) * v / 1100 : 0, cool = .35 + v * .012;
        heatF = Math.min(1, Math.max(0, heatF + (in * 1.5 - heatF * cool) * dt));
        heatR = Math.min(1, Math.max(0, heatR + (in * .9 - heatR * cool) * dt));
        spinK = Math.max(0, Math.min(1, (v - 9) / 22));
        glowF.setOpacity(Math.pow(heatF, 1.4));
        glowR.setOpacity(Math.pow(heatR, 1.4));
        blurMat.setOpacity(spinK * .92);
        boolean near = level < 2;
        for (int i = 0; i < 4; i++) {
            glow[i].setVisible(near && (i < 2 ? heatF : heatR) > .12);
            blur[i].setVisible(near && spinK > .02);
        }
    }

    /** 後方警示燈與後翼端板的燈條。 */
    public void lightOn(boolean on) {
        light.setVisible(on);
    }

    /** 雨燈的光暈：dist = 離鏡頭幾公尺，遠的放大一點，隔著水霧才看得到前車；自己的車小一點，不擋視線。 */
    public void rainGlow(boolean on, double dist, boolean me) {
        rainGlow.setVisible(on);
        if (!on) return;
        double k = me ? .5 : 1 + Math.min(1.6, dist / 60);
        rainGlow.getScale().set(k, k, 1);
    }

    /** 雨燈每秒閃幾次。 */
    static final double RAIN_HZ = 3;

    /** 後照鏡外側的琥珀色側燈（駕駛艙視角的後照鏡位置不同，不畫）。 */
    public void sideLight(boolean on) {
        amber.setVisible(on && !cpOn);
    }

    /**
     * 後方燈號（2026 年規則的閃法，t = 秒）：電能全力輸出不亮、輸出不到上限閃一下、沒有輸出閃兩下、
     * 回收電能（煞車、收油、高速時一邊全油門一邊充電）快閃；維修道限速時規律閃爍，停著時恆亮。
     * 下雨時（4.0.0-alpha.108）當雨燈用：不管電能，一直規律閃爍。
     */
    static boolean rearLight(double v, double ersP, boolean clip, boolean pit, boolean rain, double t) {
        if (v < 2) return true;
        if (pit) return t * 2.5 % 1 < .5;
        if (rain) return t * RAIN_HZ % 1 < .5;
        if (clip || ersP < -20e3) return t * 7 % 1 < .5;
        double p = t % 1.2;
        if (ersP >= 335e3) return false;
        return p < .16 || ersP < 5e3 && p > .32 && p < .48;
    }

    private static Three.Mesh mesh(Three.Geometry g, Three.Material mat, Three.Obj3D p) {
        Three.Mesh m = Three.mesh(g, mat);
        m.setCastShadow(true);
        p.add(m);
        return m;
    }

    /** 細節等級：0 近、1 中、2 遠。只換幾何與顯示，不重建物件。 */
    public void setLevel(int k) {
        if (k == level) return;
        level = k;
        apply();
    }

    public int level() {
        return level;
    }

    private void apply() {
        CarShape.Set g = CarShape.get(DETAIL[Gfx.lv][level]);
        boolean far = g.fFlap == null, cp = cpOn && g.bodyCp != null;
        body.setGeometry(cp ? g.bodyCp : g.body);
        parts.setGeometry(cp ? g.partsCp : g.parts);
        light.setGeometry(g.light);
        amber.setGeometry(g.amber);
        for (int i = 0; i < 4; i++) {
            tyre[i].setGeometry((i < 2 ? g.wheelF : g.wheelR)[comp]);
            bands[i].setVisible(g.bandF != null);
            if (g.bandF != null) bands[i].setGeometry(i < 2 ? g.bandF : g.bandR);
        }
        // 中距離起防護環併進車身（駕駛艙視角例外），遠處襟翼、頭盔、車號也併掉或不畫
        halo.setVisible(cp || g.halo != null);
        if (cp) halo.setGeometry(g.haloCp);
        else if (g.halo != null) halo.setGeometry(g.halo);
        num.setVisible(!far && !cp);
        fMesh.setVisible(!far);
        rMesh.setVisible(!far);
        helmet.setVisible(!far);
        col.setVisible(!far && !cp);
        swMesh.setVisible(!far);
        scr.setVisible(!far);
        if (!far) {
            num.setGeometry(g.num);
            fMesh.setGeometry(g.fFlap);
            rMesh.setGeometry(g.rFlap);
            helmet.setGeometry(g.head);
            col.setGeometry(g.col);
            swMesh.setGeometry(cpOn ? Wheel.get() : g.sw);
        }
    }

    /** 駕駛艙視角（{@link CameraRig#cockpitView} 呼叫）：換成後照鏡與防護環在鏡頭看得到的位置的車身，頭盔藏起來。 */
    void setCockpit(boolean on) {
        cpOn = on;
        if (on) handsNew = true;
        head.setVisible(!on);
        if (on) makeHands();
        if (hands != null) People.show(hands, on);
        scr.getScale().set(on ? Wheel.SCR_W : 0.085, on ? Wheel.SCR_H : 0.05, 0.004);
        scr.getPosition().set(0, on ? Wheel.SCR_Y : 0.012, on ? -Wheel.SCR_T : -0.017);
        apply();
    }

    private void makeHands() {
        if (hands != null || !People.has()) return;
        JSObject pal = Params.of().o("base", GarageRoom.col(team.base)).o("leg", GarageRoom.col(team.base)).o("acc", GarageRoom.col(team.acc)).o("dark", GarageRoom.col("#24272c")).get();
        Three.Material mat = People.material("grip", pal, Gfx.lv, false);
        ownMat.add(mat);
        hands = People.hands(Gfx.lv < 1 ? People.LOW : People.NEAR, mat, sw, swT);
        People.steer(hands, 0, 0, 0, 0);
    }

    /** 比賽開始前（黑幕還蓋著）先畫一次雙手，材質編譯好。 */
    public void warmHands(boolean on) {
        if (on) makeHands();
        if (hands != null) People.show(hands, on || cpOn);
    }

    /** 駕駛艙視角（每格轉完方向盤之後呼叫）：雙手跟著方向盤，換檔時食指拉撥片（右升左降），切換模式時拇指按一下。 */
    void steerHands(CarState s, double dt) {
        if (!cpOn || hands == null) return;
        if (handsNew) { // 在別的視角時換的檔不算，不然一切回來手指就會動一下
            handsNew = false;
            for (int i = 0; i < 4; i++) press[i] = 9;
        } else {
            if (s.gear > gear0 && gear0 > 0) press[2] = 0;
            else if (s.gear < gear0 && s.gear > 0) press[0] = 0;
            if (s.xmode != x0) press[1] = 0;
            if (s.otActive && !ot0) press[3] = 0;
        }
        gear0 = s.gear;
        x0 = s.xmode;
        ot0 = s.otActive;
        double[] k = new double[4];
        for (int i = 0; i < 4; i++) {
            press[i] = Math.min(9, press[i] + dt);
            k[i] = Math.sin(Math.PI * Math.min(1, press[i] / .2));
        }
        People.steer(hands, k[0], k[1], k[2], k[3]);
    }

    /** 輪胎配方（0 軟、1 中、2 硬、3 半雨胎、4 全雨胎）：胎壁色環的顏色。 */
    public void setTyre(int c) {
        if (c < 0 || c >= bandMats.length || c == comp) return;
        comp = c;
        CarShape.Set g = CarShape.get(DETAIL[Gfx.lv][level]);
        for (int i = 0; i < 4; i++) {
            bands[i].setMaterial(bandMats[c]);
            tyre[i].setGeometry((i < 2 ? g.wheelF : g.wheelR)[c]);
        }
    }

    /** 4.0.0-alpha.22：換胎時四個輪子從車上拆下來（畫面上由維修人員拿著的輪子代替，見 {@link PitCrew}）。 */
    void wheelsOff(boolean off) {
        if (off == wheelsOff) return;
        wheelsOff = off;
        for (Three.Obj3D w : wheels) w.getParent().setVisible(!off);
    }

    private boolean wheelsOff;

    /** 第 i 個輪子的幾何（各種配方，最後一個是色環），維修人員拿的輪子用。 */
    static Three.Geometry[] wheelGeo(int i) {
        CarShape.Set g = CarShape.get(1);
        Three.Geometry[] w = i < 2 ? g.wheelF : g.wheelR;
        return new Three.Geometry[] {w[0], w[1], w[2], w[3], w[4], i < 2 ? g.bandF : g.bandR};
    }

    /** 配方 c 的色環材質（共用，不釋放）。 */
    static Three.Material compMat(int c) {
        return bandMats[c];
    }

    /** 地面陰影要不要畫（檢視頁拍輪廓時關掉）。 */
    public void shade(boolean on) {
        shade.setVisible(on);
    }

    /** 主動空力：a = 0 高下壓力、1 直線模式（襟翼放平）。 */
    public void setAero(double a) {
        fFlap.getRotation().setX(-0.30 * a);
        rFlap.getRotation().setX(-0.50 * a);
    }

    /** 換車號：只換車號貼片的貼圖。 */
    void renumber(Team t, int n) {
        ownTex.remove(numTex);
        numTex.dispose();
        numTex = CarPaint.decals(t, n, numSize);
        ownTex.add(numTex);
        com.grid2026.bridge.Js.set(numMat, "map", numTex);
    }

    /** 從場景拿掉並釋放自己的材質與貼圖（共用的幾何、塗裝留著；塗裝見 {@link #skin}）。 */
    public void dispose() {
        Three.Obj3D p = group.getParent();
        if (p != null) p.remove(group);
        if (hands != null) People.freeHands(hands);
        hands = null;
        for (Three.Material x : ownMat) x.dispose();
        for (Three.Texture x : ownTex) x.dispose();
        for (Three.Geometry x : ownGeo) x.dispose();
        ownMat.clear();
        ownTex.clear();
        ownGeo.clear();
        if (skin != null && --skin.refs <= 0) { // 同一隊還有另一種大小的：這份不會再用到
            Skin o = SKIN.get(skin.code + (skin.size == 512 ? 1024 : 512));
            if (o != null) trim(skin.code, o.size);
        }
        skin = null;
    }
}
