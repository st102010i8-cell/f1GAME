package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.util.FloatList;
import com.grid2026.util.IntList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 賽車 3D 模型（原 car-model.js）：2026 年規則的比例（軸距 3.4 m、車寬 1.9 m、較窄的輪胎、會動的前後翼襟翼）。
 *
 * <p>一台車由約 130 個小零件組成；彼此不會相對移動、材質相同的零件合併成一個網格（{@link Gfx#mergeChildren}），
 * 一台車約 45 次繪製而不是 130 次。駕駛艙視角會一個一個藏起或換掉的零件（駕駛艙開口、單體殼、防護環、方向柱、
 * 方向盤螢幕）與影子不合併。離鏡頭超過 55 m 的電腦車把輪蓋、配方色環、安全帽面罩、懸吊直立件等小零件藏起來（lod）。
 */
public final class CarModel {
    // ---- 一台車的物件 ----
    /** 整台車（位置與朝向由 CameraRig.syncModels 每格設定）。 */
    public final Three.Obj3D group;
    /** 前翼與後翼可動襟翼（主動空力）。 */
    public final Three.Obj3D fFlap, rFlap;
    /** 四個輪子（滾動）與兩個前輪轉向軸。 */
    public final List<Three.Obj3D> wheels = new ArrayList<>(), steer = new ArrayList<>();
    /** 頭盔、方向盤（轉動）與方向盤支架。 */
    public final Three.Obj3D head, sw, swT;
    /** 方向柱、單體殼、防護環、方向盤螢幕。 */
    public Three.Mesh col, body, halo, scr;
    /** 遠距離時藏起來的小零件。 */
    public final List<Three.Obj3D> lod = new ArrayList<>();
    /** 駕駛艙視角時藏起的近處零件（原 cpNear）與加上的腳艙暗面（原 cpWell）。 */
    public List<Three.Obj3D> cpNear;
    /** 後照鏡裡中距離的車只畫車身塗裝與輪胎，其餘零件（第一次用到時列出，見 render/Mirror）。 */
    public List<Three.Obj3D> mirrorLite;
    /**
     * 3.5：懸吊以上的車身（輪子、輪子的直立件與地面陰影以外的全部零件）。電腦車用它做煞車點頭、加速蹲尾、過彎側傾、
     * 壓路緣的震動；玩家的車不動它（手感與鏡頭不變）。
     */
    public Three.Obj3D sprung;
    /** 後照鏡用：很遠時藏起來的零件（{@link Mirror} 第一次用到時才建）。 */
    public List<Three.Obj3D> mirrorBare;
    public Three.Mesh cpWell;
    /** 現在是否為駕駛艙視角（原 cpOn）。 */
    public boolean cpOn;
    /** 這台車自己的材質、貼圖、幾何（拆掉時釋放）。 */
    final List<Three.Material> ownMat = new ArrayList<>();
    final List<Three.Texture> ownTex = new ArrayList<>();
    final List<Three.Geometry> ownGeo = new ArrayList<>();

    // ---- 共用（所有車） ----
    private static Map<String, Three.Geometry> GEO;
    private static Three.Geometry[] POD;
    private static final Map<String, Three.Texture> LIVERY = new HashMap<>(), RIM = new HashMap<>(), CODE = new HashMap<>();
    /** 碳纖維、底板、輪胎、暗面、配方色環、面罩、尾燈、排氣、螢幕、按鈕、影子的材質（所有車共用）。 */
    public static Three.Material carbon, floorMat, rubber, darkMat, bandMat, visorMat, lightMat, exhMat, screenMat, shadowMat;
    private static Three.Material[] btnMats;
    private static Three.Vec3 UP;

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
        carbon = Three.standard(Params.of().hex("color", 0x1b1e23).n("roughness", 0.38).n("metalness", 0.2).i("side", Three.DOUBLE_SIDE).get());
        floorMat = Three.standard(Params.of().hex("color", 0x0b0c0e).n("roughness", 0.75).n("metalness", 0.1).i("side", Three.DOUBLE_SIDE).get());
        rubber = Three.standard(Params.of().hex("color", 0x0d0e10).n("roughness", 0.86).n("metalness", 0).get());
        darkMat = Three.basic(Params.of().hex("color", 0x040506).get());
        bandMat = Three.basic(Params.of().hex("color", 0xf2c230).i("side", Three.DOUBLE_SIDE).get());
        visorMat = Three.standard(Params.of().hex("color", 0x0c1016).n("roughness", 0.08).n("metalness", 0.3).get());
        lightMat = Three.basic(Params.of().hex("color", 0xff2a2a).get());
        Three.Texture shadowTex = Gfx.canvasTex(64, 128, (c, w, h) -> {
            Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 4, w / 2.0, h / 2.0, h / 2.0);
            g.addColorStop(0, "rgba(0,0,0,.6)");
            g.addColorStop(1, "rgba(0,0,0,0)");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
        }, false);
        shadowMat = Three.basic(Params.of().o("map", shadowTex).b("transparent", true).b("depthWrite", false).get());
        exhMat = Three.standard(Params.of().hex("color", 0x2c2723).n("roughness", 0.5).n("metalness", 0.6).get());
        screenMat = Three.basic(Params.of().hex("color", 0x1b4a63).get());
        int[] bc = {0xff4141, 0x35d873, 0xffd23f, 0x4aa3ff};
        btnMats = new Three.Material[4];
        for (int k = 0; k < 4; k++) btnMats[k] = Three.basic(Params.of().hex("color", bc[k]).get());
        UP = Three.vec3(0, 1, 0);
    }

    // ================= 幾何 =================
    private static Three.Geometry geo(FloatList pos, FloatList uv, IntList idx) {
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(pos.raw(), pos.size(), 3));
        g.setAttribute("uv", Three.attrCopy(uv.raw(), uv.size(), 2));
        Three.index(g, idx.raw(), idx.size());
        g.computeVertexNormals();
        return g;
    }

    /** 沿 z 排列的超橢圓斷面拉成的殼（原 loft）：每個斷面 [z, 寬, 高, 中心 y, 中心 x]。 */
    static Three.Geometry loft(double[][] sections, int around, double exp) {
        FloatList pos = new FloatList(), uv = new FloatList();
        IntList idx = new IntList();
        for (int i = 0; i < sections.length; i++) {
            double[] s = sections[i];
            for (int j = 0; j <= around; j++) {
                double a = (double) j / around * Math.PI * 2, c = Math.cos(a), sn = Math.sin(a);
                double x = Math.signum(c) * Math.pow(Math.abs(c), 2 / exp) * s[1] / 2 + (s.length > 4 ? s[4] : 0);
                double y = Math.signum(sn) * Math.pow(Math.abs(sn), 2 / exp) * s[2] / 2 + s[3];
                pos.add3(x, y, s[0]);
                uv.add2((double) j / around, (double) i / (sections.length - 1));
            }
        }
        for (int i = 0; i < sections.length - 1; i++)
            for (int j = 0; j < around; j++) {
                int a = i * (around + 1) + j, b = a + around + 1;
                idx.add3(a, b, a + 1);
                idx.add3(b, b + 1, a + 1);
            }
        return geo(pos, uv, idx);
    }

    /** 沿翼展的彎曲：傳回 {dy, dz, scale}。 */
    interface Bend {
        double[] at(double xn);
    }

    /** 翼片（原 foil）：沿 x 展開，前緣朝 +z；bend 可讓它沿翼展後掠、抬起或變細。 */
    static Three.Geometry foil(double span, double chord, double thick, double camber, int segs, Bend bend) {
        double[][] prof = {{0, 0}, {0.25, camber + thick / 2}, {0.65, camber * 0.9 + thick / 2}, {1, thick * 0.15}, {0.65, camber * 0.9 - thick / 2}, {0.25, camber - thick / 2}};
        int n = prof.length;
        FloatList pos = new FloatList(), uv = new FloatList();
        IntList idx = new IntList();
        for (int i = 0; i <= segs; i++) {
            double xn = (double) i / segs * 2 - 1;
            double[] b = bend != null ? bend.at(xn) : null;
            double dy = b != null ? b[0] : 0, dz = b != null ? b[1] : 0, sc = b != null ? b[2] : 1;
            for (double[] p : prof) {
                pos.add3(xn * span / 2, p[1] * sc + dy, dz - (p[0] - 0.5) * chord * sc);
                uv.add2(0.12 + 0.2 * p[0], (double) i / segs);
            }
        }
        for (int i = 0; i < segs; i++)
            for (int j = 0; j < n; j++) {
                int a = i * n + j, b2 = i * n + (j + 1) % n, c = a + n, d = b2 + n;
                idx.add3(a, c, b2);
                idx.add3(b2, c, d);
            }
        return geo(pos, uv, idx);
    }

    /** 立在 z-y 平面的平板（點為 [z, y]），厚度沿 x（原 plate）。 */
    static Three.Geometry plate(double[] pts, double thick) {
        Three.Geometry g = Three.extrude(pts, thick);
        g.translate(0, 0, -thick / 2);
        g.rotateY(-Math.PI / 2);
        return g;
    }

    /** 輪胎（旋轉體，寬 w；原 tyreGeo）。 */
    static Three.Geometry tyreGeo(double w) {
        double h = w / 2;
        Three.Geometry g = Three.lathe(new double[] {0.225, -h, 0.325, -h, 0.352, -h + 0.025, 0.36, -h + 0.07, 0.36, h - 0.07, 0.352, h - 0.025, 0.325, h, 0.225, h}, 30);
        g.rotateZ(Math.PI / 2);
        return g;
    }

    /** 前翼襟翼的彎曲：後掠 k、中間 c 以內縮成 s。 */
    private static Bend flapBend(double k, double c, double s) {
        return x -> new double[] {0, -Math.abs(x) * k * 0.13, Math.abs(x) < c ? s : 1};
    }

    /** 所有車共用的幾何（原 carGeo）。 */
    private static Map<String, Three.Geometry> carGeo() {
        if (GEO != null) return GEO;
        Map<String, Three.Geometry> G = new HashMap<>();
        G.put("tub", loft(new double[][] {{2.62, 0.12, 0.06, 0.20}, {2.54, 0.20, 0.10, 0.22}, {2.25, 0.29, 0.16, 0.29}, {1.80, 0.39, 0.26, 0.37}, {1.32, 0.50, 0.38, 0.44},
                {0.95, 0.60, 0.46, 0.47}, {0.55, 0.72, 0.52, 0.48}, {0.10, 0.78, 0.56, 0.48}, {-0.45, 0.70, 0.52, 0.46}, {-1.00, 0.52, 0.44, 0.42}, {-1.55, 0.34, 0.32, 0.38},
                {-2.05, 0.20, 0.20, 0.36}, {-2.30, 0.09, 0.09, 0.36}}, 30, 2.7));
        G.put("spine", loft(new double[][] {{0.20, 0.20, 0.20, 0.86}, {0.04, 0.30, 0.34, 0.84}, {-0.30, 0.34, 0.44, 0.78}, {-0.90, 0.26, 0.40, 0.68}, {-1.50, 0.14, 0.30, 0.56},
                {-2.05, 0.05, 0.14, 0.46}}, 22, 2.4));
        POD = new Three.Geometry[2];
        for (int k = 0; k < 2; k++) {
            double sd = k == 0 ? -1 : 1;
            POD[k] = loft(new double[][] {{0.72, 0.34, 0.26, 0.44, sd * 0.58}, {0.45, 0.46, 0.42, 0.40, sd * 0.56}, {-0.10, 0.50, 0.42, 0.38, sd * 0.52},
                    {-0.70, 0.42, 0.34, 0.34, sd * 0.44}, {-1.25, 0.26, 0.24, 0.30, sd * 0.32}, {-1.75, 0.10, 0.12, 0.28, sd * 0.2}}, 22, 3.4);
        }
        {
            double[][] o = {{0.3, 1.3}, {0.74, 1.0}, {0.8, 0.2}, {0.8, -0.9}, {0.64, -1.25}, {0.5, -2.3}};
            double[] pts = new double[o.length * 4];
            for (int i = 0; i < o.length; i++) {
                pts[i * 2] = o[i][0];
                pts[i * 2 + 1] = o[i][1];
                double[] p = o[o.length - 1 - i];
                pts[o.length * 2 + i * 2] = -p[0];
                pts[o.length * 2 + i * 2 + 1] = p[1];
            }
            Three.Geometry f = Three.extrude(pts, 0.03);
            f.rotateX(Math.PI / 2);
            G.put("floor", f);
        }
        G.put("fwMain", foil(1.86, 0.30, 0.022, -0.012, 14, x -> new double[] {0, -Math.abs(x) * 1.86 / 2 * 0.13, 1}));
        G.put("fwFlap1", foil(1.80, 0.17, 0.016, 0.012, 14, flapBend(0.9, 0.13, 0.35)));
        G.put("fwFlap2", foil(1.56, 0.14, 0.014, 0.014, 14, flapBend(0.78, 0.15, 0.3)));
        G.put("fwEnd", plate(new double[] {-0.14, 0, 0.24, 0, 0.28, 0.05, 0.16, 0.2, -0.14, 0.24}, 0.016));
        G.put("rwMain", foil(1.0, 0.36, 0.03, 0.035, 6, null));
        G.put("rwFlap", foil(1.0, 0.22, 0.02, 0.02, 6, null));
        G.put("beam", foil(0.92, 0.16, 0.016, 0.02, 4, null));
        G.put("rwEnd", plate(new double[] {0.3, 0.52, 0.3, 1.0, -0.28, 1.0, -0.28, 0.3, -0.1, 0.3, 0.04, 0.5}, 0.02));
        G.put("rwPylon", plate(new double[] {-1.92, 0.48, -1.8, 0.48, -2.1, 0.89, -2.2, 0.89}, 0.03));
        G.put("tyreF", tyreGeo(0.30));
        G.put("tyreR", tyreGeo(0.38));
        Three.Geometry rimF = Three.cylinder(0.232, 0.232, 0.27, 24);
        rimF.rotateZ(Math.PI / 2);
        G.put("rimF", rimF);
        Three.Geometry rimR = Three.cylinder(0.232, 0.232, 0.35, 24);
        rimR.rotateZ(Math.PI / 2);
        G.put("rimR", rimR);
        G.put("cover", Three.circle(0.228, 28));
        G.put("band", Three.ring(0.262, 0.3, 32));
        G.put("halo", Three.tube(new double[] {-0.27, 0.77, 0.02, -0.33, 0.91, 0.3, -0.22, 0.985, 0.68, 0, 1.0, 0.88, 0.22, 0.985, 0.68, 0.33, 0.91, 0.3, 0.27, 0.77, 0.02}, 28, 0.026, 8));
        G.put("helmet", Three.sphere(0.125, 20, 14));
        G.put("visor", Three.spherePart(0.129, 16, 6, Math.PI / 2 - 1, 2, Math.PI * 0.36, Math.PI * 0.2));
        G.put("sphere", Three.sphere(1, 18, 12));
        G.put("disc", Three.circle(1, 24));
        G.put("box", Three.box(1, 1, 1));
        G.put("cyl", Three.cylinder(1, 1, 1, 7));
        G.put("fwFlap3", foil(1.3, 0.1, 0.012, 0.014, 12, flapBend(0.65, 0.18, 0.3)));
        G.put("fin", plate(new double[] {-0.25, 0.98, -0.6, 1.0, -1.95, 0.66, -1.95, 0.52, -0.25, 0.8}, 0.014));
        G.put("vane", plate(new double[] {-0.14, 0.1, 0.14, 0.1, 0.14, 0.4, -0.08, 0.46}, 0.012));
        Three.Geometry torus = Three.torus(1, 0.09, 8, 32);
        torus.rotateX(Math.PI / 2);
        G.put("torus", torus);
        G.put("num", Three.plane(1, 1));
        Three.Geometry sh = Three.plane(2.4, 5.8);
        sh.rotateX(-Math.PI / 2);
        G.put("shadow", sh);
        return GEO = G;
    }

    // ================= 貼圖 =================
    /** 車身塗裝（u 繞車身一圈：0.25 為頂部中線、0/0.5 為兩側、0.75 為底部；v 由車頭到車尾；原 livery）。 */
    static Three.Texture livery(Team t) {
        Three.Texture c0 = LIVERY.get(t.code);
        if (c0 != null) return c0;
        Three.Texture tx = Gfx.canvasTex(1024, 512, (c, w, h) -> {
            c.setFillStyle(t.base);
            c.fillRect(0, 0, w, h);
            c.setFillStyle(t.acc);
            switch (t.pat) {
                case "band":
                    c.fillRect(w * 0.215, 0, w * 0.07, h);
                    c.fillRect(0, h * 0.56, w * 0.6, h * 0.05);
                    c.fillRect(0, h * 0.63, w * 0.6, h * 0.012);
                    break;
                case "chevron":
                    for (int k = 0; k < 3; k++) {
                        c.beginPath();
                        double y = h * (0.25 + k * 0.18);
                        c.moveTo(0, y);
                        c.lineTo(w * 0.25, y - h * 0.08);
                        c.lineTo(w * 0.5, y);
                        c.lineTo(w * 0.5, y + h * 0.05);
                        c.lineTo(w * 0.25, y - h * 0.03);
                        c.lineTo(0, y + h * 0.05);
                        c.fill();
                    }
                    break;
                case "split":
                    c.fillRect(w * 0.5, 0, w * 0.5, h);
                    c.fillRect(0, h * 0.78, w, h * 0.22);
                    c.setFillStyle(t.base);
                    c.fillRect(0, h * 0.8, w * 0.5, h * 0.012);
                    break;
                case "stripe": {
                    double[] us = {0.17, 0.23, 0.29, 0.33};
                    for (int k = 0; k < 4; k++) c.fillRect(w * us[k], 0, w * (k % 2 != 0 ? 0.012 : 0.03), h);
                    c.fillRect(0, h * 0.7, w * 0.6, h * 0.02);
                    break;
                }
                case "wave": {
                    // 3.4：從車頭到尾翼的斜向波浪色帶（兩側對稱，車頭低、往後慢慢爬到車背）＋一條細的伴隨線
                    for (int side = 0; side < 2; side++) {
                        for (int band = 0; band < 2; band++) {
                            double half = band == 0 ? 0.022 : 0.006, off = band == 0 ? 0 : 0.05;
                            c.beginPath();
                            int N = 48;
                            for (int i = 0; i <= N; i++) {
                                double tt = i / (double) N, uc = 0.215 - 0.15 * tt + 0.022 * Math.sin(tt * Math.PI * 5) + off;
                                double u = side == 0 ? 0.25 - uc - half : 0.25 + uc + half;
                                if (i == 0) c.moveTo(w * u, h * tt);
                                else c.lineTo(w * u, h * tt);
                            }
                            for (int i = N; i >= 0; i--) {
                                double tt = i / (double) N, uc = 0.215 - 0.15 * tt + 0.022 * Math.sin(tt * Math.PI * 5) + off;
                                double u = side == 0 ? 0.25 - uc + half : 0.25 + uc - half;
                                c.lineTo(w * u, h * tt);
                            }
                            c.fill();
                        }
                    }
                    break;
                }
                case "fade": {
                    Canvas2D.Gradient gr = c.createLinearGradient(0, 0, 0, h);
                    gr.addColorStop(0, "rgba(0,0,0,0)");
                    gr.addColorStop(1, t.acc);
                    c.setFillGradient(gr);
                    c.fillRect(0, h * 0.3, w * 0.5, h * 0.7);
                    c.setFillStyle(t.acc);
                    c.fillRect(w * 0.245, 0, w * 0.01, h);
                    break;
                }
                default:
                    break;
            }
            // 下側面與底部是裸碳纖維
            Canvas2D.Gradient sh = c.createLinearGradient(0, 0, w, 0);
            sh.addColorStop(0.5, "rgba(18,20,23,0)");
            sh.addColorStop(0.56, "rgba(18,20,23,1)");
            sh.addColorStop(0.94, "rgba(18,20,23,1)");
            sh.addColorStop(1, "rgba(18,20,23,0)");
            c.setFillGradient(sh);
            c.fillRect(0, 0, w, h);
        }, false);
        LIVERY.put(t.code, tx);
        return tx;
    }

    /** 輪圈蓋（五輻、車隊色外圈；原 rimTex）。 */
    static Three.Texture rimTex(Team t) {
        Three.Texture c0 = RIM.get(t.code);
        if (c0 != null) return c0;
        Three.Texture tx = Gfx.canvasTex(128, 128, (c, w, h) -> {
            c.setFillStyle("#0d0f12");
            c.beginPath();
            c.arc(64, 64, 64, 0, 7);
            c.fill();
            c.setStrokeStyle(t.acc);
            c.setLineWidth(5);
            c.beginPath();
            c.arc(64, 64, 57, 0, 7);
            c.stroke();
            c.setStrokeStyle("#2c323a");
            c.setLineWidth(8);
            for (int k = 0; k < 5; k++) {
                double a = k / 5.0 * Math.PI * 2;
                c.beginPath();
                c.moveTo(64 + Math.cos(a) * 12, 64 + Math.sin(a) * 12);
                c.lineTo(64 + Math.cos(a) * 52, 64 + Math.sin(a) * 52);
                c.stroke();
            }
            c.setFillStyle("#8b939c");
            c.beginPath();
            c.arc(64, 64, 10, 0, 7);
            c.fill();
            c.setFillStyle(t.acc);
            c.beginPath();
            c.arc(64, 64, 4.5, 0, 7);
            c.fill();
        }, false);
        RIM.put(t.code, tx);
        return tx;
    }

    /** 車號（原 numberTex）。 */
    static Three.Texture numberTex(int n, Team t) {
        return Gfx.canvasTex(128, 128, (c, w, h) -> {
            c.setFillStyle(t.acc);
            c.setFont("800 96px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.fillText(String.valueOf(n), w / 2.0, h / 2.0 + 6);
        }, false);
    }

    /** 車隊代號字樣（原 codeTex）。 */
    static Three.Texture codeTex(Team t) {
        Three.Texture c0 = CODE.get(t.code);
        if (c0 != null) return c0;
        Three.Texture tx = Gfx.canvasTex(256, 96, (c, w, h) -> {
            c.setFillStyle(t.acc);
            c.setFont("800 84px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.fillText(t.code, w / 2.0, h / 2.0 + 6);
        }, false);
        CODE.put(t.code, tx);
        return tx;
    }

    // ================= 組裝 =================
    private Three.Mesh add(Three.Geometry geo, Three.Material mat, double x, double y, double z, Three.Obj3D p) {
        Three.Mesh m = Three.mesh(geo, mat);
        m.getPosition().set(x, y, z);
        p.add(m);
        return m;
    }

    private Three.Mesh add(Three.Geometry geo, Three.Material mat, double x, double y, double z) {
        return add(geo, mat, x, y, z, group);
    }

    private Three.Mesh add(Three.Geometry geo, Three.Material mat) {
        return add(geo, mat, 0, 0, 0, group);
    }

    private static Three.Mesh scale(Three.Mesh m, double x, double y, double z) {
        m.getScale().set(x, y, z);
        return m;
    }

    /** 兩點之間的細桿（懸吊臂、方向柱、天線；原 rod）。 */
    private Three.Mesh rod(double ax, double ay, double az, double bx, double by, double bz, double r, Three.Material mat) {
        Three.Vec3 a = Three.vec3(ax, ay, az), d = Three.vec3(bx - ax, by - ay, bz - az);
        Three.Mesh m = Three.mesh(GEO.get("cyl"), mat);
        m.getScale().set(r, d.length(), r);
        m.getPosition().copy(a).addScaledVector(d, 0.5);
        m.getQuaternion().setFromUnitVectors(UP, d.normalize());
        group.add(m);
        return m;
    }

    private Three.Mesh rod(double ax, double ay, double az, double bx, double by, double bz, double r) {
        return rod(ax, ay, az, bx, by, bz, r, carbon);
    }

    private static Three.Material physical(Params p) {
        return Three.physical(p.n("metalness", 0.08).n("clearcoat", 1).i("side", Three.DOUBLE_SIDE).get());
    }

    /** 造一台車（原 makeCar）：組好零件、合併、列出遠距離藏起的零件、全部投影。 */
    public static CarModel make(Team t, int num) {
        CarModel m = make0(t, num);
        for (Three.Obj3D o : CameraRig.cockpitParts(m)) Three.userData(o, "keep", 1);
        for (Three.Mesh o : new Three.Mesh[] {m.body, m.halo, m.col, m.scr}) if (o != null) Three.userData(o, "keep", 1);
        m.ownGeo.addAll(Gfx.mergeChildren(m.group, o -> o.getMaterial() == shadowMat, 0));
        for (Three.Obj3D w : m.wheels) m.ownGeo.addAll(Gfx.mergeChildren(w, null, 0));
        m.ownGeo.addAll(Gfx.mergeChildren(m.fFlap, null, 0));
        m.ownGeo.addAll(Gfx.mergeChildren(m.rFlap, null, 0));
        m.ownGeo.addAll(Gfx.mergeChildren(m.sw, null, 0));
        m.ownGeo.addAll(Gfx.mergeChildren(m.head, null, 0));
        // 遠處（離鏡頭 55 m 以上的電腦車）：輪蓋與配方色環、面罩與頭盔條紋、直立件、方向柱、駕駛艙邊框藏起來
        for (Three.Obj3D w : m.wheels)
            for (int i = 0, n = Three.childCount(w); i < n; i++) {
                Three.Obj3D o = Three.childAt(w, i);
                if (o.isMeshObject()) {
                    Three.Material mt = ((Three.Mesh) o).getMaterial();
                    if (mt != rubber && mt != carbon) m.lod.add(o);
                }
            }
        for (int i = 0, n = Three.childCount(m.head); i < n; i++) {
            Three.Obj3D o = Three.childAt(m.head, i);
            if (!o.isMeshObject()) continue;
            Three.Mesh me = (Three.Mesh) o;
            String ty = me.getGeometry().getType();
            if (me.getMaterial() == visorMat || !"SphereGeometry".equals(ty) && Double.isNaN(Three.userNum(me, "merged")) && "BoxGeometry".equals(ty)) m.lod.add(o);
        }
        for (Three.Obj3D p : m.steer)
            for (int i = 0, n = Three.childCount(p); i < n; i++) {
                Three.Obj3D o = Three.childAt(p, i);
                if (o.isMeshObject()) m.lod.add(o);
            }
        m.lod.add(m.col);
        if (m.cpNear != null)
            for (Three.Obj3D o : m.cpNear) if ("TorusGeometry".equals(((Three.Mesh) o).getGeometry().getType())) m.lod.add(o);
        m.group.traverse(o -> {
            if (o.isMeshObject() && ((Three.Mesh) o).getMaterial() != shadowMat) o.setCastShadow(true);
        });
        // 3.5：車身放進一個可以俯仰、側傾的群組（以地面中心為軸，角度很小），輪子與陰影留在原地
        m.sprung = Three.group();
        List<Three.Obj3D> keep = new ArrayList<>();
        for (Three.Obj3D w : m.wheels) keep.add(w.getParent());
        List<Three.Obj3D> move = new ArrayList<>();
        for (int k = 0, n = Three.childCount(m.group); k < n; k++) {
            Three.Obj3D o = Three.childAt(m.group, k);
            if (keep.contains(o)) continue;
            if (o.isMeshObject() && ((Three.Mesh) o).getMaterial() == shadowMat) continue;
            move.add(o);
        }
        for (Three.Obj3D o : move) {
            m.group.remove(o);
            m.sprung.add(o);
        }
        m.group.add(m.sprung);
        return m;
    }

    private static CarModel make0(Team t, int num) {
        mats();
        Map<String, Three.Geometry> G = carGeo();
        Three.Obj3D g = Three.group();
        Three.Material paint = physical(Params.of().o("map", livery(t)).n("roughness", 0.3).n("clearcoatRoughness", 0.06));
        Three.Material base = physical(Params.of().o("color", Three.color(t.base).convertSRGBToLinear()).n("roughness", 0.3).n("clearcoatRoughness", 0.06));
        Three.Material accent = physical(Params.of().o("color", Three.color(t.acc).convertSRGBToLinear()).n("roughness", 0.32).n("clearcoatRoughness", 0.08));
        Three.Texture nt = numberTex(num, t);
        Three.Material numMat = Three.basic(Params.of().o("map", nt).b("transparent", true).b("depthWrite", false).get());
        Three.Material rimM = Three.standard(Params.of().o("map", rimTex(t)).n("roughness", 0.4).n("metalness", 0.15).get());
        Three.Material codeMat = Three.basic(Params.of().o("map", codeTex(t)).b("transparent", true).b("depthWrite", false).get());

        Three.Obj3D head = Three.group(), swT = Three.group(), sw = Three.group(), fFlap = Three.group(), rFlap = Three.group();
        CarModel m = new CarModel(g, fFlap, rFlap, head, sw, swT);
        m.ownMat.add(paint);
        m.ownMat.add(base);
        m.ownMat.add(accent);
        m.ownTex.add(nt);
        m.ownMat.add(numMat);
        m.ownMat.add(rimM);
        m.ownMat.add(codeMat);
        Three.Geometry box = G.get("box"), num1 = G.get("num"), disc = G.get("disc"), sphere = G.get("sphere");

        // 車身
        m.body = m.add(G.get("tub"), paint);
        m.add(G.get("spine"), paint);
        for (Three.Geometry p : POD) m.add(p, paint);
        m.add(G.get("floor"), floorMat, 0, 0.085, 0);
        {
            Three.Mesh d = scale(m.add(box, floorMat, 0, 0.19, -2.22), 0.98, 0.018, 0.5);
            d.getRotation().setX(0.36);
            for (double x : new double[] {-0.42, -0.2, 0, 0.2, 0.42}) {
                Three.Mesh st = scale(m.add(box, carbon, x, 0.17, -2.2), 0.012, 0.1, 0.48);
                st.getRotation().setX(0.36);
            }
            for (int sd = -1; sd <= 1; sd += 2) {
                Three.Mesh e = scale(m.add(box, floorMat, sd * 0.49, 0.18, -2.2), 0.014, 0.14, 0.5);
                e.getRotation().setX(0.36);
            }
        }
        scale(m.add(box, carbon, 0, 0.37, -2.28), 0.16, 0.12, 0.22);
        for (int sd = -1; sd <= 1; sd += 2) scale(m.add(box, floorMat, sd * 0.79, 0.13, -0.3), 0.02, 0.09, 2.6);
        scale(m.add(sphere, darkMat, 0, 0.735, 0.42), 0.2, 0.045, 0.4); // 駕駛艙開口
        scale(m.add(disc, darkMat, 0, 0.86, 0.203), 0.085, 0.085, 1); // 進氣口
        for (int sd = -1; sd <= 1; sd += 2) {
            scale(m.add(disc, darkMat, sd * 0.58, 0.44, 0.722), 0.15, 0.11, 1); // 側箱進氣口
            // 後照鏡（3.3 起稍微往內、往前，駕駛艙視角在 4:3～21:9 的畫面上都看得到；鏡面貼後照鏡畫面，見 render/Mirror）
            scale(m.add(box, paint, sd * 0.47, 0.79, 0.80), 0.15, 0.07, 0.05);
            m.rod(sd * 0.3, 0.71, 0.8, sd * 0.42, 0.775, 0.8, 0.012);
            Three.Mesh n = scale(m.add(num1, numMat, sd * 0.152, 0.7, -0.72), 0.27, 0.27, 1);
            n.getRotation().setY(sd * Math.PI / 2);
        }
        {
            Three.Mesh n = scale(m.add(num1, numMat, 0, 0.545, 1.68), 0.22, 0.22, 1);
            n.getRotation().setX(-Math.PI / 2 + 0.26);
            n.getRotation().setZ(Math.PI);
        }
        scale(m.add(box, carbon, 0, 0.985, -0.06), 0.06, 0.05, 0.18); // T 型攝影機
        g.add(head);
        m.add(G.get("helmet"), accent, 0, 0.83, 0.36, head);
        m.add(G.get("visor"), visorMat, 0, 0.83, 0.36, head);
        scale(m.add(box, base, 0, 0.955, 0.36, head), 0.03, 0.02, 0.2);
        scale(m.add(G.get("torus"), carbon, 0, 0.752, 0.44), 0.215, 0.5, 0.4); // 駕駛艙邊框
        scale(m.add(box, carbon, 0, 0.8, 0.1), 0.3, 0.14, 0.16); // 頭枕
        // 方向盤：螢幕、按鈕、手套
        swT.getPosition().set(0, 0.755, 0.64);
        swT.getRotation().setX(0.38);
        g.add(swT);
        swT.add(sw);
        scale(m.add(box, carbon, 0, 0, 0, sw), 0.2, 0.11, 0.03);
        m.scr = scale(m.add(box, screenMat, 0, 0.012, -0.017, sw), 0.085, 0.05, 0.004);
        for (int sd = -1; sd <= 1; sd += 2) {
            scale(m.add(box, carbon, sd * 0.125, -0.005, 0, sw), 0.045, 0.14, 0.04);
            scale(m.add(sphere, base, sd * 0.128, -0.005, -0.028, sw), 0.03, 0.045, 0.035);
        }
        double[][] bq = {{-0.072, 0.036}, {0.072, 0.036}, {-0.072, -0.03}, {0.072, -0.03}};
        for (int k = 0; k < 4; k++) scale(m.add(box, btnMats[k], bq[k][0], bq[k][1], -0.017, sw), 0.016, 0.016, 0.005);
        m.col = m.rod(0, 0.74, 0.67, 0, 0.66, 0.95, 0.02); // 方向柱
        // 鯊魚鰭、排氣管、襟翼致動器、導流片、鼻錐攝影機、尾翼端板燈、車隊字樣、天線
        m.add(G.get("fin"), paint);
        m.rod(0, 0.5, -2.0, 0, 0.52, -2.27, 0.05, exhMat);
        scale(m.add(box, carbon, 0, 0.955, -2.2), 0.07, 0.05, 0.2);
        for (int sd = -1; sd <= 1; sd += 2) {
            Three.Mesh v = m.add(G.get("vane"), carbon, sd * 0.44, 0, 0.98);
            v.getRotation().setY(sd * 0.12);
            scale(m.add(box, carbon, sd * 0.2, 0.45, 1.5), 0.05, 0.035, 0.12);
            scale(m.add(box, lightMat, sd * 0.5, 0.74, -2.535), 0.02, 0.1, 0.015);
            Three.Mesh d = scale(m.add(num1, codeMat, sd * 0.782, 0.41, -0.05), 0.36, 0.135, 1);
            d.getRotation().setY(sd * Math.PI / 2);
            Three.Mesh e = scale(m.add(num1, codeMat, sd * 0.513, 0.8, -2.24), 0.42, 0.158, 1);
            e.getRotation().setY(sd * Math.PI / 2);
        }
        m.rod(0.04, 0.49, 1.45, 0.04, 0.6, 1.43, 0.006);
        m.rod(-0.05, 0.5, 1.3, -0.05, 0.58, 1.3, 0.005);
        m.halo = m.add(G.get("halo"), carbon);
        m.rod(0, 1.0, 0.88, 0, 0.7, 1.02, 0.022);
        // 前翼：主翼固定，兩片襟翼在可動軸上
        m.add(G.get("fwMain"), carbon, 0, 0.1, 2.5);
        for (int sd = -1; sd <= 1; sd += 2) {
            m.add(G.get("fwEnd"), accent, sd * 0.93, 0.07, 2.36);
            scale(m.add(box, carbon, sd * 0.09, 0.15, 2.5), 0.03, 0.1, 0.2);
        }
        fFlap.getPosition().set(0, 0.15, 2.46);
        g.add(fFlap);
        m.add(G.get("fwFlap1"), base, 0, 0.03, -0.09, fFlap);
        m.add(G.get("fwFlap2"), accent, 0, 0.085, -0.2, fFlap);
        m.add(G.get("fwFlap3"), base, 0, 0.13, -0.29, fFlap);
        // 後翼：主翼固定，上襟翼在可動軸上
        m.add(G.get("rwMain"), carbon, 0, 0.9, -2.25);
        m.add(G.get("beam"), carbon, 0, 0.46, -2.3);
        m.add(G.get("rwPylon"), carbon);
        for (int sd = -1; sd <= 1; sd += 2) m.add(G.get("rwEnd"), base, sd * 0.5, 0, -2.25);
        rFlap.getPosition().set(0, 0.99, -2.38);
        g.add(rFlap);
        m.add(G.get("rwFlap"), accent, 0, 0, 0.11, rFlap);
        scale(m.add(box, lightMat, 0, 0.34, -2.33), 0.14, 0.08, 0.04);
        // 懸吊
        for (int sd = -1; sd <= 1; sd += 2) {
            double fux = sd * 0.66, fuy = 0.5, fuz = 1.75, flx = sd * 0.66, fly = 0.22, flz = 1.75;
            m.rod(sd * 0.15, 0.5, 2.0, fux, fuy, fuz, 0.014);
            m.rod(sd * 0.2, 0.55, 1.45, fux, fuy, fuz, 0.014);
            m.rod(sd * 0.13, 0.3, 2.0, flx, fly, flz, 0.014);
            m.rod(sd * 0.18, 0.3, 1.45, flx, fly, flz, 0.014);
            m.rod(sd * 0.16, 0.5, 1.72, sd * 0.64, 0.25, 1.75, 0.012);
            m.rod(sd * 0.16, 0.4, 1.95, sd * 0.66, 0.38, 1.87, 0.01);
            double rux = sd * 0.58, ruy = 0.5, ruz = -1.65, rlx = sd * 0.58, rly = 0.22, rlz = -1.65;
            m.rod(sd * 0.14, 0.48, -1.3, rux, ruy, ruz, 0.014);
            m.rod(sd * 0.08, 0.44, -1.95, rux, ruy, ruz, 0.014);
            m.rod(sd * 0.16, 0.24, -1.3, rlx, rly, rlz, 0.014);
            m.rod(sd * 0.08, 0.26, -1.95, rlx, rly, rlz, 0.014);
            m.rod(0, 0.36, -1.65, sd * 0.6, 0.36, -1.65, 0.026);
        }
        // 輪子
        Object[][] axles = {{1.75, 0.80, 0.30, G.get("tyreF"), G.get("rimF"), true}, {-1.65, 0.76, 0.38, G.get("tyreR"), G.get("rimR"), false}};
        for (Object[] ax : axles) {
            double z = (Double) ax[0], x = (Double) ax[1], w = (Double) ax[2];
            Three.Geometry tg = (Three.Geometry) ax[3], rg = (Three.Geometry) ax[4];
            boolean front = (Boolean) ax[5];
            for (int sd = -1; sd <= 1; sd += 2) {
                Three.Obj3D piv = Three.group();
                piv.getPosition().set(sd * x, 0.36, z);
                Three.Obj3D wh = Three.group();
                piv.add(wh);
                g.add(piv);
                m.add(tg, rubber, 0, 0, 0, wh);
                m.add(rg, carbon, 0, 0, 0, wh);
                scale(m.add(box, carbon, -sd * (w / 2 + 0.03), 0, 0, piv), 0.05, 0.34, 0.3);
                for (int o = 1; o >= -1; o -= 2) {
                    Three.Mesh c = m.add(G.get("cover"), rimM, sd * o * (w / 2 - 0.012), 0, 0, wh);
                    c.getRotation().setY(sd * o * Math.PI / 2);
                    Three.Mesh b = m.add(G.get("band"), bandMat, sd * o * (w / 2 + 0.002), 0, 0, wh);
                    b.getRotation().setY(Math.PI / 2);
                }
                m.wheels.add(wh);
                if (front) m.steer.add(piv);
            }
        }
        m.add(G.get("shadow"), shadowMat, 0, 0.08, 0);
        return m;
    }

    /** 主動空力：a = 0 高下壓力、1 直線模式（原 setAero）。 */
    public void setAero(double a) {
        fFlap.getRotation().setX(0.34 + (0.05 - 0.34) * a);
        rFlap.getRotation().setX(0.6 + (0.08 - 0.6) * a);
    }

    /** 從場景拿掉並釋放自己的材質、貼圖與幾何（原 disposeCar）。 */
    public void dispose() {
        Three.Obj3D p = group.getParent();
        if (p != null) p.remove(group);
        for (Three.Material x : ownMat) x.dispose();
        for (Three.Texture x : ownTex) x.dispose();
        for (Three.Geometry x : ownGeo) x.dispose();
    }
}
