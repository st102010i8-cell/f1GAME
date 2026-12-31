package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.CrowdGl;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.People;
import com.grid2026.bridge.Three;
import com.grid2026.bridge.Warm;
import com.grid2026.car.Team;
import com.grid2026.track.TrackDef;
import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.JSObject;

/**
 * 正賽結束後的頒獎典禮場景（3.7）：獨立的 scene，和賽道分開（典禮時不畫賽道）。三階頒獎台（冠軍在中間最高、亞軍在畫面左邊、
 * 季軍在右邊）、印著賽道名稱的背板、紅毯、觀眾、停在前面的冠軍賽車、獎盃、香檳、彩色紙片；夜賽用夜間燈光。
 *
 * <p>座標（公尺）：舞台中心在原點、觀眾與鏡頭在 +z；人物見 {@link PodiumPeople}，時間表見 {@link PodiumCue}。
 * 在黑幕後面一格一格建好（{@link #steps}），離開時 {@link #dispose} 把幾何、材質、貼圖全部釋放。所有圖案都是原創的。
 */
public final class PodiumScene {
    private static final double ST = PodiumPeople.ST;
    private static final String FONT = "\"Saira Condensed\",\"Noto Sans TC\",\"Arial Narrow\",Arial,sans-serif";

    final int lv;
    final Three.Obj3D root;
    private final Three.Scene scene;
    private final Three.Camera cam;
    private final boolean night, calm;
    private final TrackDef def;
    private final Team[] teams;
    private final int[] nums;
    private PodiumCue cue;
    private final List<JSObject> own = new ArrayList<>();
    private Three.Light key;
    private CarModel car;
    private PodiumPeople people;
    private final List<Shot> shots = new ArrayList<>();
    // 紙片與香檳
    private JSObject confT, confE, crowdU;
    private Three.Attr sprayA;
    private float[] sprayP, sprayV;
    private double[] sprayL;
    private int sprayI;
    private double sprayAcc, crowdT;
    private final Three.Mesh[] corks = new Three.Mesh[3];
    private final double[][] corkV = new double[3][];

    /** teams、nums：前三名的車隊與車號（0 = 冠軍）；calm = 減少動態效果（固定鏡頭、少量紙片）。 */
    public PodiumScene(TrackDef def, boolean night, Team[] teams, int[] nums, PodiumCue cue, boolean calm) {
        this.def = def;
        this.night = night;
        this.teams = teams;
        this.nums = nums;
        this.cue = cue;
        this.calm = calm;
        lv = Gfx.lv;
        scene = Three.scene();
        root = Three.group();
        scene.add(root);
        cam = Three.perspective(40, 1.6, 0.2, 400);
        camera();
    }

    /** 建造的一步：做完傳回 true；傳回 false 的下一格再呼叫一次（每次都不會太久）。 */
    public interface Step {
        boolean run();
    }

    private static Step once(Runnable r) {
        return () -> {
            r.run();
            return true;
        };
    }

    /** 每一步在一格裡最多花的時間（毫秒）。 */
    private static final double SLICE = 6;
    private JSObject warm;

    /** 建造的步驟：黑幕淡入時就開始（賽道還在畫），一格一步。{@link #COVERED} 以後的要等黑幕蓋滿。 */
    public List<Step> steps() {
        List<Step> l = new ArrayList<>();
        l.add(once(this::lights));
        l.add(once(this::crowd));
        l.add(once(this::parkCar));
        l.add(once(() -> people = new PodiumPeople(this, teams, nums, cue, calm)));
        l.add(once(this::cups));
        l.add(once(this::fx));
        l.add(once(this::stage)); // 背板的字型在前面幾格載好
        l.add(once(this::around));
        l.add(once(() -> {
            tick(0, 0);
            warm = Warm.begin(Gfx.renderer, scene, cam);
        }));
        l.add(() -> Warm.link(warm, SLICE));
        l.add(() -> Warm.textures(warm, SLICE));
        l.add(() -> Warm.ready(warm, SLICE));
        // 黑幕後面先畫一次慶祝的畫面：紙片、香檳、軟木塞都先準備好，播放時不會卡
        l.add(once(() -> tick(cue.pop + 0.2, 0)));
        l.add(() -> Warm.draw(warm, 2));
        l.add(once(() -> {
            warm = null;
            draw();
            for (int i = 0; i < sprayL.length; i++) { // 這一格噴出來的先收掉
                sprayL[i] = 0;
                sprayP[i * 3 + 1] = -50;
            }
        }));
        l.add(once(() -> {
            tick(0, 0);
            draw();
        }));
        return l;
    }

    /** 從第幾步開始會畫到畫布上，要等黑幕蓋滿。 */
    public static final int COVERED = 12;

    <T extends JSObject> T own(T o) {
        own.add(o);
        return o;
    }

    static Three.Color col(String hex) {
        return PodiumPeople.col(hex);
    }

    private Three.Material lam(String hex) {
        return own(Three.lambert(Params.of().o("color", col(hex)).get()));
    }

    private Three.Mesh box(Three.Material m, double x, double y, double z, double sx, double sy, double sz) {
        Three.Mesh o = Three.mesh(unit(), m);
        o.getPosition().set(x, y, z);
        o.getScale().set(sx, sy, sz);
        root.add(o);
        if (lv >= 2) {
            o.setCastShadow(true);
            o.setReceiveShadow(true);
        }
        return o;
    }

    private Three.Geometry unitBox;

    private Three.Geometry unit() {
        if (unitBox == null) unitBox = own(Three.box(1, 1, 1));
        return unitBox;
    }

    /** 直立的平面（面向 +z），貼圖取 (u0, v0)–(u1, v1) 那一塊。 */
    private Three.Mesh panel(Three.Material m, double x0, double y0, double x1, double y1, double z, double u0, double v0, double u1, double v1) {
        Three.Geometry g = own(Three.plane(x1 - x0, y1 - y0));
        Three.Attr uv = g.getAttribute("uv");
        for (int i = 0; i < uv.getCount(); i++) uv.setXY(i, u0 + uv.getX(i) * (u1 - u0), v0 + uv.getY(i) * (v1 - v0));
        Three.Mesh o = Three.mesh(g, m);
        o.getPosition().set((x0 + x1) / 2, (y0 + y1) / 2, z);
        root.add(o);
        if (lv >= 2) o.setReceiveShadow(true);
        return o;
    }

    Three.Texture radial(String in, String out) {
        return Gfx.canvasTex(64, 64, (c, w, h) -> {
            Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 1, w / 2.0, h / 2.0, w / 2.0);
            g.addColorStop(0, in);
            g.addColorStop(1, out);
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
        }, false);
    }

    // ================= 燈光與天空 =================
    private void lights() {
        // 4.0.0-alpha.4：清晨與黃昏用比較暖的主光與天空（跟賽道的時段一致）
        int t = night || !Look.on ? Atmos.DAY : Atmos.now;
        boolean dusk = t == Atmos.DUSK, dawn = t == Atmos.DAWN;
        // 4.0.0-alpha.98：下雨或雨後濕地的比賽，頒獎也是陰天（wet = 變灰的比例）
        double wet = wet() == 2 ? 1 : wet() == 1 ? .6 : 0;
        scene.add(Three.hemi(night ? 0x8fa6d8 : dusk ? 0xcdb4cc : dawn ? 0xd6dde8 : 0xe6eef6, night ? 0x1b1d26 : dusk ? 0x6a4c3a : 0x6b665e, night ? 0.5 : dusk ? 0.62 : 0.75));
        key = Three.directional(night ? 0xfff0d8 : dusk ? 0xffb877 : dawn ? 0xffd9ae : 0xfff4e2, (night ? 0.95 : dusk ? 1.05 : 0.85) * (night ? 1 : 1 - .45 * wet));
        key.getPosition().set(5.5, 11, 12);
        scene.add(key);
        scene.add(key.getTarget());
        key.getTarget().getPosition().set(0, 1, 0);
        if (lv >= 2) {
            Three.castShadow(key, true);
            Three.shadowSetup(key, 9, 2, 34, -0.0006, 0.03);
        }
        Three.Light rim = Three.directional(night ? 0x7fa4ff : 0xcfe0ff, night ? 0.45 : 0.25);
        rim.getPosition().set(-7, 7, -6);
        scene.add(rim);
        scene.setFog(Three.fog(night ? 0x0b1020 : wet > 0 ? (wet < 1 ? 0xb3bbc3 : 0x98a1aa) : dusk ? 0xd9a583 : dawn ? 0xd8cdc0 : 0xc3cfd8, wet == 1 ? 30 : 45, wet == 1 ? 150 : 190));
        JSObject u = Js.obj();
        Js.set(u, "top", Three.uniform(night ? Three.colorRGB(.012, .018, .05) : dusk ? grey(.30, .34, .60, .40, wet) : dawn ? grey(.46, .58, .76, .48, wet) : grey(.33, .53, .78, .46, wet)));
        Js.set(u, "hor", Three.uniform(night ? Three.colorRGB(.07, .085, .16) : dusk ? grey(.95, .66, .46, .60, wet) : dawn ? grey(.93, .85, .76, .66, wet) : grey(.8, .86, .9, .64, wet)));
        Three.Mesh sky = Three.mesh(own(Three.sphere(250, 20, 12)), own(Three.shader(Params.of().i("side", Three.BACK_SIDE).b("depthWrite", false).b("fog", false).o("uniforms", u)
                .s("vertexShader", "varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}")
                .s("fragmentShader", "uniform vec3 top;uniform vec3 hor;varying vec3 p;void main(){float h=normalize(p).y;gl_FragColor=vec4(mix(hor,top,smoothstep(0.,.45,h)),1.);}").get())));
        root.add(sky);
    }

    private static int wet() {
        return Look.on ? com.grid2026.race.Options.wxLevel() : 0;
    }

    /** 天空的顏色往陰天的灰（亮度 g，略帶藍）靠過去。 */
    private static Three.Color grey(double r, double gr, double b, double g, double k) {
        return Three.colorRGB(r + (g * .96 - r) * k, gr + (g - gr) * k, b + (g * 1.05 - b) * k);
    }

    // ================= 舞台、台階、背板 =================
    private void stage() {
        Three.Material carpet = lam("#a3182a"), dark = lam("#1b2028"), white = lam("#e8ebef"), edge = lam("#c69a3e"), alu = lam("#8a929b");
        Three.Material led = own(Three.basic(Params.of().o("color", col(night ? "#ffd98a" : "#e9c36a")).get()));
        box(dark, 0, ST / 2 - 0.02, -0.1, 13, ST - 0.04, 5.2);
        box(carpet, 0, ST - 0.02, -0.1, 13.02, 0.04, 5.22);
        box(led, 0, ST - 0.09, 2.515, 13, 0.035, 0.01);
        box(led, 0, 0.09, 2.515, 13, 0.035, 0.01);
        box(carpet, 0, ST - 0.02, -3.7, 2.6, 0.04, 2.1);
        // 地上的紅毯
        box(carpet, 0, 0.012, 5.1, 7.6, 0.024, 5.2);
        // 三個台階與階梯
        for (int r = 0; r < 3; r++) {
            double h = PodiumPeople.H[r], x = PodiumPeople.X[r], hw = PodiumPeople.HW, hd = PodiumPeople.HD, tr = PodiumPeople.TREAD;
            box(white, x, ST + h / 2, 0, hw * 2 - 0.012, h, hd * 2);
            box(edge, x, ST + h - 0.02, hd + 0.006, hw * 2 - 0.012, 0.04, 0.012);
            int n = PodiumPeople.RISERS[r];
            for (int i = 1; i < n; i++) {
                double y = h * i / n, d = (n - i - 0.5) * tr;
                if (r == 0) {
                    box(white, x, ST + y / 2, -hd - d, hw * 2 - 0.2, y, tr);
                    box(edge, x, ST + y - 0.012, -hd - d - tr / 2 + 0.01, hw * 2 - 0.2, 0.025, 0.022);
                } else {
                    double s = r == 1 ? -1 : 1;
                    box(white, x + s * (hw + d), ST + y / 2, 0, tr, y, hd * 2 - 0.1);
                    box(edge, x + s * (hw + d + tr / 2 - 0.01), ST + y - 0.012, 0, 0.022, 0.025, hd * 2 - 0.1);
                }
            }
            // 小桌（放獎盃與香檳）
            double[] o = new double[3];
            PodiumPeople.table(r, 0, 0.5, o);
            double yaw = PodiumPeople.SIDE[r] * PodiumPeople.PHI;
            box(dark, o[0], o[1] - 0.015, o[2], 0.52, 0.03, 0.27).getRotation().setY(yaw);
            box(edge, o[0], o[1] - 0.036, o[2], 0.53, 0.012, 0.28).getRotation().setY(yaw);
            box(alu, o[0], ST + h + PodiumPeople.TABLE / 2, o[2], 0.06, PodiumPeople.TABLE - 0.05, 0.06).getRotation().setY(yaw);
            box(dark, o[0], ST + h + 0.012, o[2], 0.3, 0.024, 0.2).getRotation().setY(yaw);
        }
        // 台階正面的數字
        Three.Texture num = own(Gfx.canvasTex(768, 256, (c, w, h) -> {
            String[] bg = {"#c9992f", "#8e99a6", "#a5673a"}, bg2 = {"#f0cf72", "#d3dae1", "#d99a68"};
            for (int k = 0; k < 3; k++) {
                Canvas2D.Gradient g = c.createLinearGradient(k * 256, 0, k * 256 + 256, 256);
                g.addColorStop(0, bg2[k]);
                g.addColorStop(1, bg[k]);
                c.setFillGradient(g);
                c.fillRect(k * 256, 0, 256, 256);
                c.setFillStyle("#14181e");
                c.setFont("800 250px " + FONT);
                c.setTextAlign("center");
                c.setTextBaseline("middle");
                c.fillText(String.valueOf(k + 1), k * 256 + 128, 142);
            }
        }, false));
        Three.Material nm = own(Three.lambert(Params.of().o("map", num).get()));
        for (int r = 0; r < 3; r++) {
            double h = PodiumPeople.H[r], x = PodiumPeople.X[r], a = Math.min(0.31, h * 0.4);
            panel(nm, x - a, ST + h / 2 - a - 0.01, x + a, ST + h / 2 + a - 0.01, PodiumPeople.HD + 0.008, r / 3.0, 0, (r + 1) / 3.0, 1);
        }
        backdrop(dark, edge, alu, led);
    }

    private void backdrop(Three.Material dark, Three.Material edge, Three.Material alu, Three.Material led) {
        final double W = 10.6, HH = 4.7, DW = 0.85, DH = 2.6, z = -2.5;
        int tw = lv < 1 ? 1024 : 1536;
        Three.Texture tx = own(Gfx.canvasTex(tw, (int) (tw * HH / W), (c, w, h) -> {
            double k = w / W;
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, w, h);
            g.addColorStop(0, "#0f1b33");
            g.addColorStop(0.5, "#1a2d54");
            g.addColorStop(1, "#0f1b33");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
            c.setGlobalAlpha(0.09);
            c.setFillStyle("#9fc2ff");
            for (int i = -6; i < 22; i++) { // 斜紋
                c.beginPath();
                c.moveTo(i * 0.75 * k, h);
                c.lineTo((i * 0.75 + 0.28) * k, h);
                c.lineTo((i * 0.75 + 0.28 + 2.2) * k, 0);
                c.lineTo((i * 0.75 + 2.2) * k, 0);
                c.fill();
            }
            c.setGlobalAlpha(1);
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            // 上方：GRID 2026 與賽道名稱
            c.setFillStyle("#ffffff");
            c.setFont("800 " + (int) (0.86 * k) + "px " + FONT);
            c.fillText("GRID 2026", w / 2.0, 0.62 * k);
            c.setFillStyle("#e5b64f");
            c.fillRect(w / 2.0 - 2.9 * k, 1.13 * k, 5.8 * k, 0.045 * k);
            c.setFont("700 " + (int) (0.44 * k) + "px " + FONT);
            fit(c, def.name.toUpperCase() + "  ·  " + def.zh, w / 2.0, 1.5 * k, 9.6 * k, 0.44 * k, "700");
            // 兩側：重複的小標誌
            for (int side = 0; side < 2; side++)
                for (int row = 0; row < 5; row++)
                    for (int col = 0; col < 3; col++) {
                        double cx = (side == 0 ? 0.85 : W - 0.85 - 2.86) + col * 1.43, cy = 2.2 + row * 0.5;
                        boolean a = (row + col) % 2 == 0;
                        c.setFillStyle(a ? "rgba(255,255,255,.82)" : "rgba(229,182,79,.9)");
                        c.setFont("700 " + (int) (0.2 * k) + "px " + FONT);
                        c.fillText(a ? "GRID 2026" : "PODIUM", cx * k, cy * k);
                    }
        }, false));
        Three.Material m = own(Three.lambert(Params.of().o("map", tx).o("emissive", col(night ? "#2c3340" : "#14181f")).get()));
        double x0 = -W / 2, u0 = (W / 2 - DW) / W, u1 = (W / 2 + DW) / W, v = DH / HH;
        panel(m, x0, ST, -DW, ST + HH, z, 0, 0, u0, 1);
        panel(m, DW, ST, -x0, ST + HH, z, u1, 0, 1, 1);
        panel(m, -DW, ST + DH, DW, ST + HH, z, u0, v, u1, 1);
        // 門後面的通道
        Three.Material hall = own(Three.lambert(Params.of().o("color", col("#1a2233")).i("side", Three.BACK_SIDE).get()));
        Three.Mesh t = Three.mesh(unit(), hall);
        t.getPosition().set(0, ST + DH / 2 + 0.005, z - 1.1); // 底面比紅毯高 1 公分，兩個面重疊會閃爍（4.0.0-alpha.98）
        t.getScale().set(DW * 2, DH - 0.01, 2.19);
        root.add(t);
        box(led, 0, ST + DH - 0.05, z - 1.6, DW * 1.5, 0.03, 0.12);
        // 門框、邊框、燈架
        for (int s = -1; s <= 1; s += 2) {
            box(edge, s * (DW + 0.02), ST + DH / 2, z + 0.03, 0.07, DH, 0.07);
            box(dark, s * (W / 2 + 0.05), ST + HH / 2, z, 0.12, HH + 0.1, 0.14);
            box(alu, s * 6.05, ST + 2.9, z + 0.3, 0.16, 5.8, 0.16);
            box(dark, s * 6.05, 0.1, z + 0.3, 0.8, 0.2, 0.8);
        }
        box(edge, 0, ST + DH + 0.02, z + 0.03, DW * 2 + 0.11, 0.07, 0.07);
        box(dark, 0, ST + HH + 0.05, z, W + 0.22, 0.12, 0.14);
        box(alu, 0, ST + 5.75, z + 0.3, 12.26, 0.16, 0.16);
        Three.Material lamp = own(Three.basic(Params.of().o("color", col(night ? "#fff3d6" : "#dfe5ec")).get()));
        for (int i = 0; i < 6; i++) {
            double x = -4.75 + i * 1.9;
            box(dark, x, ST + 5.55, z + 0.38, 0.22, 0.26, 0.26).getRotation().setX(0.5);
            box(lamp, x, ST + 5.47, z + 0.52, 0.17, 0.17, 0.02).getRotation().setX(0.5);
        }
        if (night && lv >= 1) { // 夜賽：燈架打下來的光束
            Three.Geometry cone = own(Three.cone(0.95, 5.2, 18));
            cone.translate(0, -2.6, 0);
            Three.Material bm = own(Three.basic(Params.of().hex("color", 0xffe2a8).b("transparent", true).n("opacity", 0.035).b("depthWrite", false).i("blending", Three.ADDITIVE_BLENDING)
                    .i("side", Three.DOUBLE_SIDE).b("fog", false).get()));
            for (int i = 0; i < 6; i++) {
                Three.Mesh b = Three.mesh(cone, bm);
                b.getPosition().set(-4.75 + i * 1.9, ST + 5.45, z + 0.5);
                b.getRotation().set(-0.42, 0, (i - 2.5) * -0.07, "XYZ");
                b.setRenderOrder(8);
                root.add(b);
            }
        }
    }

    /** 放得下寬度 max 的字。 */
    private static void fit(Canvas2D.Ctx c, String s, double x, double y, double max, double px, String weight) {
        double w = 0;
        for (int i = 0; i < s.length(); i++) w += s.charAt(i) > 0x2e80 ? 1.0 : 0.5;
        double p = Math.min(px, max / w);
        c.setFont(weight + " " + (int) p + "px " + FONT);
        c.fillText(s, x, y);
    }

    // ================= 周圍：地面、大樓、看台、旗幟、護欄 =================
    private void around() {
        Three.Geometry g = own(Three.plane(260, 260));
        g.rotateX(-Math.PI / 2);
        Three.Attr uv = g.getAttribute("uv");
        for (int i = 0; i < uv.getCount(); i++) uv.setXY(i, uv.getX(i) * 40, uv.getY(i) * 40);
        Three.Mesh gr = Three.mesh(g, own(wet() == 0 ? Three.lambert(Params.of().o("map", Gfx.texAsphalt).o("color", col(night ? "#6d7280" : "#c4c8cc")).get())
                // 濕的地面：比較深，會反光
                : Three.phong(Params.of().o("map", Gfx.texAsphalt).o("color", col(night ? "#3c404a" : wet() == 1 ? "#8b9096" : "#6b7076")).o("specular", col("#5c646e")).n("shininess", 42).get())));
        if (lv >= 2) gr.setReceiveShadow(true);
        root.add(gr);
        // 後面的維修大樓（窗戶夜間亮燈）
        Three.Texture b = own(Gfx.canvasTex(512, 128, (c, w, h) -> {
            c.setFillStyle(night ? "#151b28" : "#aeb8c2");
            c.fillRect(0, 0, w, h);
            for (int r = 0; r < 3; r++) {
                c.setFillStyle(night ? "#0d121c" : "#d9e0e6");
                c.fillRect(0, 8 + r * 40, w, 6);
                for (int i = 0; i < 32; i++) {
                    boolean on = night && (i * 7 + r * 5) % 3 != 0;
                    c.setFillStyle(on ? "#f3cf8a" : night ? "#1f2a3d" : (i + r) % 4 == 0 ? "#5d7385" : "#6f889b");
                    c.fillRect(i * 16 + 2, 17 + r * 40, 12, 22);
                }
            }
        }, false));
        Three.Material bm = own(Three.basic(Params.of().o("map", b).get()));
        panel(bm, -36, 0, 36, 10.5, -17, 0, 0, 2, 1);
        box(lam(night ? "#1a2130" : "#e4e8ec"), 0, 10.7, -17.5, 74, 0.5, 3);
        // 兩側的看台（遠處的人是貼圖）
        Three.Texture cr = own(Gfx.canvasTex(256, 128, (c, w, h) -> {
            c.setFillStyle(night ? "#141823" : "#4b535d");
            c.fillRect(0, 0, w, h);
            String[] C = {teams[0].base, teams[1].base, teams[2].base, "#e6e2da", "#2f3a4a", "#d24b3e", "#e8c24a", "#5c8fc7"};
            for (int r = 0; r < 12; r++)
                for (int i = 0; i < 42; i++) {
                    if (Math.random() < 0.12) continue;
                    double x = i * 6.1 + Math.random() * 2, y = r * 10.5 + 3;
                    c.setFillStyle("#d3a283");
                    c.fillRect(x + 1, y, 2.4, 2.6);
                    c.setFillStyle(C[(int) (Math.random() * C.length)]);
                    c.fillRect(x, y + 2.6, 4.4, 5);
                }
        }, true));
        Three.Material cm = own(Three.lambert(Params.of().o("map", cr).o("color", col(night ? "#a4acc0" : "#ffffff")).i("side", Three.DOUBLE_SIDE).get()));
        Three.Material conc = lam(night ? "#2a303c" : "#8f979f");
        for (int s = -1; s <= 1; s += 2) {
            Three.Geometry p = own(Three.plane(22, 8.6));
            Three.Attr u2 = p.getAttribute("uv");
            for (int i = 0; i < u2.getCount(); i++) u2.setXY(i, u2.getX(i) * 3, u2.getY(i));
            p.rotateX(-0.95);
            p.translate(0, 4.2, -3.4);
            Three.Obj3D st = Three.group();
            st.add(Three.mesh(p, cm));
            Three.Mesh w = Three.mesh(unit(), conc);
            w.getScale().set(22, 1.7, 0.3);
            w.getPosition().set(0, 0.85, 0.2);
            st.add(w);
            st.getPosition().set(s * 19, 0, 1.5);
            st.getRotation().setY(-s * Math.PI / 2);
            root.add(st);
        }
        // 前三名車隊色的直立旗幟
        for (int s = -1; s <= 1; s += 2)
            for (int r = 0; r < 3; r++) {
                double x = s * (7.3 + r * 0.95), z = 0.6 - r * 0.9;
                box(conc, x, 2.4, z, 0.05, 4.8, 0.05);
                box(lam(teams[r].base), x + s * 0.34, 3.35, z, 0.62, 2.7, 0.02);
                box(lam(teams[r].acc), x + s * 0.34, 2.15, z + 0.002, 0.62, 0.24, 0.022);
            }
        // 觀眾前面的護欄
        Three.Texture bar = own(Gfx.canvasTex(512, 64, (c, w, h) -> {
            c.setFillStyle("#14233f");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("#e5b64f");
            c.fillRect(0, h - 7, w, 7);
            c.setFillStyle("#ffffff");
            c.setFont("800 40px " + FONT);
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.fillText("GRID 2026", w * 0.25, h * 0.47);
            c.fillText("GRID 2026", w * 0.75, h * 0.47);
        }, true));
        Three.Material rm = own(Three.lambert(Params.of().o("map", bar).i("side", Three.DOUBLE_SIDE).get()));
        panel(rm, -14, 0.12, 14, 1.0, 8.0, 0, 0, 7, 1);
        box(lam("#c3c9cf"), 0, 1.03, 8.0, 28, 0.06, 0.08);
    }

    // ================= 觀眾 =================
    /** 三種姿勢：雙手舉高揮、拍手、單手舉高。 */
    private static final double[][] CROWD = {{0.42, 1.98, 0.12, -0.4, 2.0, 0.08}, {0.05, 1.3, 0.34, -0.05, 1.27, 0.34}, {0.27, 0.8, 0.08, -0.3, 2.04, 0.12}};

    private void crowd() {
        crowdU = CrowdGl.uniforms(new float[1]);
        if (!People.has()) return;
        int want = lv < 1 ? 70 : lv < 2 ? 150 : 270;
        String[] C = {teams[0].base, teams[0].acc, teams[1].base, teams[2].base, teams[0].base, "#e9e5dc", "#28303b", "#b8433a", "#d9b545", "#4f7fb3", "#7a828b", "#355e4a"},
                LEG = {"#232b3a", "#2f3f5c", "#1c1f24", "#4a4a48", "#6a5d49", "#39465a"},
                SK = {"#cb9a76", "#a87455", "#d2a685", "#80543a", "#be8a68", "#64422f"}, HR = {"#1b1512", "#3a281a", "#6b4a2c", "#14110f", "#9a7748", "#2a1d14", "#8d8a86"};
        // 先排好位置，再分給各種姿勢
        List<Three.Matrix4> at = new ArrayList<>();
        for (int row = 0; row < 14 && at.size() < want; row++) {
            double z = 8.55 + row * 0.82, half = Math.min(13.2, 9 + row * 0.6);
            for (double x = -half + (row % 2) * 0.4; x <= half && at.size() < want; x += lv < 1 ? 1.25 : 0.84) {
                double px = x + (Math.random() - 0.5) * 0.3, pz = z + (Math.random() - 0.5) * 0.3, sc = 0.93 + Math.random() * 0.13;
                at.add(Three.matrixTRS(px, 0, pz, 0, Math.atan2(-px, -pz) + (Math.random() - 0.5) * 0.3, 0, sc, sc, sc));
            }
        }
        // 每種姿勢兩個網格（衣服；頭、手與鞋）：上下跳，舉起來的手左右揮
        String head = "uniform float uT;uniform float uEv;", beg = "#include <begin_vertex>\n#ifdef USE_INSTANCING\nfloat ph=instanceMatrix[3].x*1.7+instanceMatrix[3].z*2.9;"
                + "float hp=max(0.,sin(uT*(5.5+fract(ph)*2.)+ph*3.));transformed.y+=hp*(.03+.13*uEv);"
                + "float ar=smoothstep(1.42,2.,position.y)*smoothstep(.1,.2,abs(position.x));transformed.x+=ar*sin(uT*6.+ph)*.13*(.35+.65*uEv);\n#endif";
        Three.Material mc = own(People.material("suit", Js.obj(), 0, true)), ms = own(People.material("skin", Js.obj(), 0, true));
        CrowdGl.patchMore(mc, crowdU, head, beg);
        CrowdGl.patchMore(ms, crowdU, head, beg);
        Human.Ik ik = new Human.Ik();
        int kinds = CROWD.length;
        for (int k = 0; k < kinds; k++) {
            Human.Rig rig = new Human.Rig();
            Human.Pose P = new Human.Pose();
            double[] h = CROWD[k];
            Human.set3(P.L, h[0], h[1], h[2]);
            Human.set3(P.R, h[3], h[4], h[5]);
            Human.set3(P.Lp, 1, -0.4, -0.4);
            Human.set3(P.Rp, -1, -0.4, -0.4);
            P.hp = -0.12;
            ik.apply(rig, 0, 0, 0, 0, P, 0);
            int n = (at.size() - k + kinds - 1) / kinds;
            Three.Geometry gc = own(Figure.bake(rig, "suit", People.FAR, "suit", 0, 0)), gs = own(Figure.bake(rig, "skin", People.FAR, k == 1 ? "neck,face,eyes,hands,shoes" : "neck,face,eyes,hair,hands,shoes", k * 2, k == 2 ? 0.9 : 0.1));
            People.addCol2(gc, n);
            People.addCol2(gs, n);
            Three.Instanced ic = own(Three.instanced(gc, mc, n)), is = own(Three.instanced(gs, ms, n));
            for (int i = 0; i < n; i++) {
                Three.Matrix4 M = at.get(i * kinds + k);
                ic.setMatrixAt(i, M);
                is.setMatrixAt(i, M);
                ic.setColorAt(i, pick(C));
                People.col2(gc, i, pick(LEG));
                is.setColorAt(i, pick(SK));
                People.col2(gs, i, pick(HR));
            }
            for (Three.Instanced i : new Three.Instanced[] {ic, is}) {
                i.setFrustumCulled(false);
                root.add(i);
            }
        }
    }

    private static Three.Color pick(String[] c) {
        return col(c[(int) (Math.random() * c.length)]);
    }

    // ================= 冠軍的車 =================
    private void parkCar() {
        car = CarModel.make(teams[0], nums[0]);
        car.head.setVisible(false); // 車手在台上
        car.group.getPosition().set(0, 0.026, 5.1);
        car.group.getRotation().set(0, Math.PI / 2 - 0.12, 0, "YXZ");
        root.add(car.group);
        if (lv >= 2) car.group.traverse(o -> {
            if (o.isMeshObject()) o.setReceiveShadow(false);
        });
    }

    // ================= 獎盃與香檳（全部原創造型） =================
    private Three.Material metal(String hi, String mid, String lo) {
        Three.Texture t = own(Gfx.canvasTex(128, 128, (c, w, h) -> {
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, 0, h);
            g.addColorStop(0, "#ffffff");
            g.addColorStop(0.2, hi);
            g.addColorStop(0.46, mid);
            g.addColorStop(0.54, lo);
            g.addColorStop(0.68, mid);
            g.addColorStop(0.86, hi);
            g.addColorStop(1, lo);
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
            Canvas2D.Gradient q = c.createRadialGradient(44, 34, 2, 44, 34, 34);
            q.addColorStop(0, "rgba(255,255,255,.95)");
            q.addColorStop(1, "rgba(255,255,255,0)");
            c.setFillGradient(q);
            c.fillRect(0, 0, w, h);
        }, false));
        return own(Three.matcap(Params.of().o("matcap", t).i("side", Three.DOUBLE_SIDE).get()));
    }

    private Three.Mesh lathe(Three.Obj3D g, Three.Material m, double... p) {
        Three.Mesh o = Three.mesh(own(Three.lathe(p, lv < 1 ? 20 : 32)), m);
        g.add(o);
        if (lv >= 2) o.setCastShadow(true);
        return o;
    }

    private void cups() {
        Three.Material gold = metal("#ffe9a8", "#d9a334", "#6b4410"), silver = metal("#f4f8fc", "#a9b4c0", "#4b5561"), bronze = metal("#f2c19a", "#b06f3c", "#4d2a12"), black = lam("#14171c");
        for (int r = 0; r < 3; r++) {
            Three.Obj3D g = Three.group();
            if (r == 0) { // 冠軍：最大的雙耳高腳杯，杯口有一圈冠
                lathe(g, black, 0, 0, 0.095, 0, 0.095, 0.045, 0, 0.045);
                lathe(g, gold, 0.088, 0.045, 0.085, 0.06, 0.05, 0.08, 0.034, 0.12, 0.034, 0.16, 0.075, 0.2, 0.104, 0.24, 0.12, 0.3, 0.142, 0.42, 0.168, 0.545, 0.172, 0.555, 0.16, 0.55, 0.13, 0.42, 0, 0.3);
                for (int s = -1; s <= 1; s += 2) {
                    Three.Mesh h = Three.mesh(own(Three.tube(new double[] {s * 0.13, 0.37, 0, s * 0.205, 0.37, 0, s * 0.235, 0.45, 0, s * 0.215, 0.53, 0, s * 0.165, 0.53, 0}, 18, 0.011, 7)), gold);
                    g.add(h);
                }
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    Three.Mesh h = Three.mesh(own(Three.cone(0.02, 0.06, 6)), gold);
                    h.getPosition().set(Math.cos(a) * 0.166, 0.58, Math.sin(a) * 0.166);
                    g.add(h);
                }
            } else if (r == 1) { // 亞軍：細長的花瓶形，上面一個立起來的圓環
                lathe(g, black, 0, 0, 0.09, 0, 0.09, 0.04, 0, 0.04);
                lathe(g, silver, 0.075, 0.04, 0.05, 0.055, 0.045, 0.1, 0.07, 0.16, 0.074, 0.21, 0.05, 0.28, 0.034, 0.31, 0.044, 0.325, 0, 0.325);
                Three.Mesh h = Three.mesh(own(Three.torus(0.082, 0.014, 10, 30)), silver);
                h.getPosition().set(0, 0.415, 0);
                g.add(h);
                Three.Mesh q = Three.mesh(own(Three.sphere(0.032, 14, 10)), silver);
                q.getPosition().set(0, 0.415, 0);
                g.add(q);
            } else { // 季軍：寬口淺碗，底下三根立柱
                lathe(g, black, 0, 0, 0.095, 0, 0.095, 0.035, 0, 0.035);
                for (int i = 0; i < 3; i++) {
                    double a = i * Math.PI * 2 / 3 + 0.5;
                    Three.Mesh h = Three.mesh(own(Three.cylinder(0.01, 0.01, 0.09, 8)), bronze);
                    h.getPosition().set(Math.cos(a) * 0.045, 0.075, Math.sin(a) * 0.045);
                    g.add(h);
                }
                lathe(g, bronze, 0, 0.115, 0.07, 0.12, 0.098, 0.145, 0.125, 0.19, 0.155, 0.265, 0.158, 0.275, 0.146, 0.27, 0.11, 0.19, 0, 0.14);
            }
            root.add(g);
            people.cups[r] = g;
        }
        Three.Material glass = own(Three.phong(Params.of().o("color", col("#16402b")).hex("specular", 0x9fd0b0).n("shininess", 70).get())), foil = metal("#fff2bd", "#dcae45", "#7c5a1a"), label = lam("#efe6cf");
        Three.Geometry gl = own(Three.lathe(new double[] {0, 0, 0.046, 0, 0.05, 0.008, 0.05, 0.205, 0.044, 0.235, 0.022, 0.275, 0.017, 0.3}, 18));
        Three.Geometry fo = own(Three.lathe(new double[] {0.021, 0.262, 0.019, 0.3, 0.018, 0.345, 0.021, 0.35, 0.021, 0.368, 0, 0.37}, 14)), la = own(Three.cylinderOpen(0.0508, 0.085, 18)), ck = own(Three.cylinder(0.014, 0.017, 0.045, 8));
        Three.Material cork = lam("#caa36c");
        for (int r = 0; r < 3; r++) {
            Three.Obj3D g = Three.group();
            Three.Mesh a = Three.mesh(gl, glass), b = Three.mesh(fo, foil), c = Three.mesh(la, label);
            c.getPosition().setY(0.12);
            g.add(a);
            g.add(b);
            g.add(c);
            if (lv >= 2) a.setCastShadow(true);
            root.add(g);
            people.bottles[r] = g;
            corks[r] = Three.mesh(ck, cork);
            corks[r].setVisible(false);
            root.add(corks[r]);
        }
    }

    // ================= 紙片與香檳 =================
    private void fx() {
        int n = calm ? 50 : lv < 1 ? 150 : lv < 2 ? 340 : 650;
        String[] C = {teams[0].base, teams[0].acc, teams[1].base, teams[1].acc, teams[2].base, teams[2].acc, "#f0c659"};
        float[] pos = new float[n * 12], seed = new float[n * 16], col = new float[n * 12];
        int[] ix = new int[n * 6];
        for (int i = 0; i < n; i++) {
            double[] q = {Math.random(), Math.random(), Math.random(), Math.random()};
            Three.Color c = Three.color(C[i % C.length]);
            double w = 0.03 + Math.random() * 0.025, h = 0.045 + Math.random() * 0.04;
            for (int v = 0; v < 4; v++) {
                int k = i * 4 + v;
                pos[k * 3] = (float) (v == 0 || v == 3 ? -w : w);
                pos[k * 3 + 1] = (float) (v < 2 ? -h : h);
                for (int e = 0; e < 4; e++) seed[k * 4 + e] = (float) q[e];
                col[k * 3] = (float) c.getR();
                col[k * 3 + 1] = (float) c.getG();
                col[k * 3 + 2] = (float) c.getB();
            }
            int a = i * 4, o = i * 6;
            ix[o] = a;
            ix[o + 1] = a + 1;
            ix[o + 2] = a + 2;
            ix[o + 3] = a;
            ix[o + 4] = a + 2;
            ix[o + 5] = a + 3;
        }
        Three.Geometry g = own(Three.geometry());
        g.setAttribute("position", Three.attrCopy(pos, pos.length, 3));
        g.setAttribute("seed", Three.attrCopy(seed, seed.length, 4));
        g.setAttribute("col", Three.attrCopy(col, col.length, 3));
        Three.index(g, ix, ix.length);
        confT = Three.uniformF(-1);
        confE = Three.uniformF(1e6);
        JSObject u = Js.obj();
        Js.set(u, "uT", confT);
        Js.set(u, "uE", confE); // 停止撒紙片的時間：之後每一片落地就不再從上面出現，慢慢變少
        Three.Mesh cf = Three.mesh(g, own(Three.shader(Params.of().i("side", Three.DOUBLE_SIDE).o("uniforms", u)
                .s("vertexShader", "#include <common>\n#include <logdepthbuf_pars_vertex>\nattribute vec4 seed;attribute vec3 col;uniform float uT;uniform float uE;varying vec3 vC;void main(){float sp=.95+seed.z*.8,y0=4.6+seed.y*6.,y=y0-uT*sp;bool on=uT>0.&&y<7.6&&uT*3.>seed.x;if(y<0.){float n=ceil(-y/7.6);on=on&&(y0+(n-1.)*7.6)/sp<uE+seed.w*16.;y+=n*7.6;}"
                        + "vec3 p=vec3((seed.x-.5)*15.,y,(seed.w-.5)*11.+1.2);p.x+=sin(uT*(.9+seed.z)+seed.w*40.)*.35;p.z+=cos(uT*(.8+seed.x)+seed.y*40.)*.3;"
                        + "float a=uT*(3.+seed.x*5.)+seed.y*30.,b=uT*(2.5+seed.w*4.)+seed.z*30.;float ca=cos(a),sa=sin(a),cb=cos(b),sb=sin(b);"
                        + "vec3 q=vec3(position.x*ca-position.y*sa,(position.x*sa+position.y*ca)*cb,(position.x*sa+position.y*ca)*sb);vec4 m=viewMatrix*vec4(p+q,1.);"
                        + "vC=col*(.62+.38*abs(cb*.8+sb*.3));gl_Position=on&&(viewMatrix*vec4(p,1.)).z<-1.5?projectionMatrix*m:vec4(2.,2.,2.,1.);\n#include <logdepthbuf_vertex>\n}") // 渲染器用對數深度緩衝
                .s("fragmentShader", "#include <logdepthbuf_pars_fragment>\nvarying vec3 vC;void main(){\n#include <logdepthbuf_fragment>\ngl_FragColor=vec4(vC,1.);}").get())));
        cf.setFrustumCulled(false);
        root.add(cf);
        // 香檳：一個 Points，水滴照拋物線飛
        int m = calm ? 90 : lv < 1 ? 150 : lv < 2 ? 330 : 620;
        sprayP = new float[m * 3];
        sprayV = new float[m * 3];
        sprayL = new double[m];
        for (int i = 0; i < m; i++) sprayP[i * 3 + 1] = -50;
        Three.Geometry sg = own(Three.geometry());
        sprayA = Three.attr(sprayP, 3);
        Three.dynamic(sprayA);
        sg.setAttribute("position", sprayA);
        Three.Obj3D pt = Three.points(sg, own(Three.pointsMaterial(Params.of().hex("color", 0xfff6df).n("size", 0.13).b("transparent", true).n("opacity", 0.9).b("depthWrite", false)
                .o("map", own(radial("rgba(255,255,255,1)", "rgba(255,255,255,0)"))).get())));
        pt.setFrustumCulled(false);
        pt.setRenderOrder(9);
        root.add(pt);
    }

    private void spray(double t, double dt) {
        int m = sprayL.length;
        boolean on = t > cue.pop && idle < 0;
        if (on) {
            sprayAcc += dt * m / 0.8;
            int k = (int) sprayAcc;
            sprayAcc -= k;
            for (int j = 0; j < Math.min(k, m); j++) {
                int r = j % 3, i = sprayI;
                sprayI = (sprayI + 1) % m;
                double[] q = people.mouth[r];
                double e = Math.random() * dt, sp = (5.0 + Math.random() * 1.5) * (0.82 + 0.18 * Math.sin(t * 6 + r * 2));
                for (int c = 0; c < 3; c++) {
                    sprayV[i * 3 + c] = (float) (q[3 + c] * sp + (Math.random() - 0.5) * 0.75);
                    sprayP[i * 3 + c] = (float) (q[c] + sprayV[i * 3 + c] * e);
                }
                sprayL[i] = 0.7 + Math.random() * 0.3;
            }
        }
        for (int i = 0; i < m; i++) {
            if (sprayL[i] <= 0) continue;
            sprayL[i] -= dt;
            if (sprayL[i] <= 0) {
                sprayP[i * 3 + 1] = -50;
                continue;
            }
            sprayV[i * 3 + 1] -= 9.8 * dt;
            for (int c = 0; c < 3; c++) {
                sprayV[i * 3 + c] *= 1 - 0.5 * dt;
                sprayP[i * 3 + c] += sprayV[i * 3 + c] * dt;
            }
        }
        sprayA.setNeedsUpdate(true);
        for (int r = 0; r < 3; r++) { // 軟木塞
            double e = t - cue.pop;
            boolean v = e > 0 && e < 1.6 && !(idle >= 0 && cut);
            corks[r].setVisible(v);
            if (!v) {
                corkV[r] = null;
                continue;
            }
            if (corkV[r] == null) corkV[r] = people.mouth[r].clone();
            double[] q = corkV[r];
            corks[r].getPosition().set(q[0] + q[3] * 7 * e, q[1] + q[4] * 7 * e - 4.9 * e * e, q[2] + q[5] * 7 * e);
            corks[r].getRotation().set(e * 17, 0, e * 11, "XYZ");
        }
    }

    // ================= 鏡頭 =================
    private interface Path {
        /** u：這一段的 0–1（混合到下一段時會稍微超過 1）；o = 位置 xyz、看的點 xyz、視角。 */
        void at(double u, double[] o);
    }

    private static final class Shot {
        double t;
        Path p;
    }

    private void shot(double t, Path p) {
        Shot s = new Shot();
        s.t = t;
        s.p = p;
        shots.add(s);
    }

    private static Path line(double... a) {
        return (u, o) -> {
            for (int i = 0; i < 6; i++) o[i] = a[i] + (a[i + 6] - a[i]) * u;
            o[6] = a[12];
        };
    }

    /** 繞著頒獎台：角度 a0 → a1（度，0 = 正前方）、半徑、高度。 */
    private static Path orbit(double a0, double a1, double r0, double r1, double y0, double y1, double l0, double l1, double fov) {
        return (u, o) -> {
            double k = u <= 0 ? 0 : u * Math.sqrt(u), a = (a0 + (a1 - a0) * u) * Math.PI / 180, r = r0 + (r1 - r0) * k; // 先停在近處看噴香檳，再拉遠
            o[0] = Math.sin(a) * r;
            o[1] = y0 + (y1 - y0) * k;
            o[2] = Math.cos(a) * r;
            o[3] = 0;
            o[4] = l0 + (l1 - l0) * k;
            o[5] = 0.1;
            o[6] = fov;
        };
    }

    private void camera() {
        shots.clear();
        if (calm) {
            shot(0, line(0, 3.1, 9.2, 0, 2.25, 0, 0, 3.1, 9.2, 0, 2.25, 0, 36));
            return;
        }
        double[] a = cue.cap0;
        if (cue.kind == 0) shot(0, line(-7.5, 5.4, 15.5, 0, 1.7, 0, -2.2, 3.9, 11.5, 0.4, 2.0, 0, 40));
        else if (cue.kind == 1) shot(0, line(-4.4, 4.7, 14.2, 0, 1.7, 0, -1.6, 3.9, 11.4, 0.4, 2.0, 0, 40));
        if (cue.kind < 2) {
            shot(a[2] - LEAD, line(0.75, 2.65, 5.4, 2.0, 1.95, 0, 1.0, 2.5, 4.3, 1.66, 2.05, 0, 34));
            shot(a[1] - LEAD, line(-0.75, 2.8, 5.4, -2.0, 2.1, 0, -1.0, 2.65, 4.3, -1.66, 2.25, 0, 34));
            shot(a[0] - LEAD, line(-1.5, 2.75, 6.2, 0, 2.5, -0.6, -0.55, 2.95, 4.5, 0, 2.7, 0.1, 34));
            shot(cue.cap1[0] - 0.2, line(2.6, 3.4, 7.4, 0, 2.2, 0.3, 1.3, 3.2, 6.8, 0, 2.3, 0.2, 38));
        } else shot(-1, line(2.2, 3.2, 8.0, 0, 2.4, 0, 1.2, 3.0, 7.2, 0, 2.4, 0, 38));
        shot(cue.raise[0] - (cue.kind == 2 ? 0.1 : 0.6), line(-1.3, 2.0, 5.9, 0, 2.95, 0, -0.55, 1.85, 5.2, 0, 3.05, 0, 36));
        shot(cue.put + (cue.kind == 2 ? 2.1 : 0.7), orbit(cue.kind == 2 ? 8 : -30, cue.kind == 2 ? 30 : 34, cue.kind == 2 ? 8.4 : 6.4, 15.6, 2.8, 4.4, 2.3, 1.9, 38));
    }

    /** 換鏡頭時提早多久開始移動、移動多久（4.0.0-alpha.5 跟著典禮放慢）。 */
    private static final double LEAD = 0.45, BLEND = 1.3;
    private final double[] c0 = new double[7], c1 = new double[7];

    private void aim(double t) {
        int k = 0;
        for (int i = 0; i < shots.size(); i++) if (t >= shots.get(i).t) k = i;
        shotAt(k, t, c0);
        double b = BLEND, e = t - shots.get(k).t;
        if (k > 0 && e < b) {
            shotAt(k - 1, t, c1);
            double w = e / b;
            w = w * w * w * (w * (w * 6 - 15) + 10);
            for (int i = 0; i < 7; i++) c0[i] = c1[i] + (c0[i] - c1[i]) * w;
        }
        double asp = Gfx.aspect(), f = c0[6] * Math.PI / 180;
        // 比較方的螢幕（iPad、直向）：視角放大，左右一樣裝得下
        if (asp < 1.65) f = 2 * Math.atan(Math.tan(f / 2) * 1.65 / asp);
        c0[6] = Math.min(95, f * 180 / Math.PI);
        double ox = 0, oy = 0;
        if (idle >= 0) {
            rest(asp);
            double w = cut || calm ? 1 : ez(idle / 3.6); // 典禮最後的鏡頭平順地移到待機的位置
            for (int i = 0; i < 7; i++) c0[i] += (c1[i] - c0[i]) * w;
            w = cut || calm ? 1 : ez(idle / 1.5); // 先讓出結算表的位置，鏡頭再慢慢靠近
            ox = -(area[0] - 0.5) * w;
            oy = -(area[1] - 0.5) * w;
        }
        cam.setFov(c0[6]);
        Three.viewOffset(cam, asp, 1, ox * asp, oy); // 頒獎台放在沒有被結算表蓋住的那一塊
        cam.updateProjectionMatrix();
        cam.getPosition().set(c0[0], c0[1], c0[2]);
        cam.lookAt(c0[3], c0[4], c0[5]);
    }

    private static double ez(double w) {
        w = w < 0 ? 0 : w > 1 ? 1 : w;
        return w * w * w * (w * (w * 6 - 15) + 10);
    }

    // ================= 結算畫面的背景（4.0.0-alpha.5） =================
    /** 待機過了幾秒（負的 = 典禮中）；cut = 直接是待機的樣子（略過、典禮關閉）。 */
    private double idle = -1;
    private boolean cut;
    /** 沒有被結算表蓋住的那一塊：中心（0–1，左上是 0,0）與寬高占畫面的比例。 */
    private final double[] area = {0.5, 0.5, 1, 1};

    public void area(double cx, double cy, double w, double h) {
        area[0] = cx;
        area[1] = cy;
        area[2] = w;
        area[3] = h;
    }

    /** 待機鏡頭（寫進 c1）：剛好把三個台階放進空出來的那一塊，56 秒慢慢左右繞一輪（±12 度，最快每秒 1.3 度）。 */
    private void rest(double asp) {
        double fov = 30, tf = Math.tan(fov * Math.PI / 360), W = 5.9, HH = 3.5;
        double d = Math.max(6.2, Math.max(W / (2 * tf * asp * Math.max(0.2, area[2])), HH / (2 * tf * Math.max(0.2, area[3]))));
        d = Math.min(d, 24);
        double a = calm ? 0 : 12 * Math.sin(idle * 2 * Math.PI / 56) * Math.PI / 180;
        c1[0] = Math.sin(a) * d;
        c1[1] = 2.35 + 0.125 * d; // 越遠越高：從觀眾的頭上看過去
        c1[2] = Math.cos(a) * d;
        c1[3] = 0;
        c1[4] = 2.12;
        c1[5] = 0;
        c1[6] = fov;
    }

    /** 換一份時間表重頭播（重看頒獎）：場景、模型都不用重做。 */
    public void recue(PodiumCue c) {
        cue = c;
        idle = -1;
        cut = false;
        people.recue(c);
        camera();
        for (int r = 0; r < 3; r++) corkV[r] = null;
    }

    /** 待機的一格：t = 典禮時間（從 cue.end 接著走），it = 待機過了幾秒。 */
    public void rest(double t, double it, boolean direct, double dt) {
        idle = it;
        cut = direct;
        tick(t, dt);
    }

    private void shotAt(int k, double t, double[] o) {
        double a = shots.get(k).t, e = k + 1 < shots.size() ? shots.get(k + 1).t : cue.end + 0.4, u = (t - a) / Math.max(0.1, e - a);
        u = Math.max(0, u);
        shots.get(k).p.at(u <= 1 ? u * (1.25 - 0.25 * u) : 1 + (u - 1) * 0.75, o);
    }

    // ================= 每格 =================
    /** 典禮時間 t（秒）、這一格 dt。 */
    public void tick(double t, double dt) {
        people.tick(t, idle, cut);
        ev = Math.max(bump(t, cue.raise[0] + 0.3, 2.2), t > cue.pop ? 1 : 0);
        for (int r = 0; r < 3; r++) ev = Math.max(ev, 0.75 * bump(t, cue.cap0[r] + 0.6, 1.0));
        if (!calm) {
            crowdT += dt;
            CrowdGl.setU(crowdU, "uT", crowdT);
        }
        if (idle >= 0) ev = Math.max(0.12, (cut ? 0.6 : 1) * (1 - ez(idle / 6))); // 歡呼慢慢平息
        CrowdGl.setU(crowdU, "uEv", ev);
        Three.setUniform(confT, t < cue.confetti ? -1 : calm ? (t - cue.confetti) * 0.7 : t - cue.confetti);
        Three.setUniform(confE, idle < 0 ? 1e6 : (calm ? 0.7 : 1) * (cue.end - cue.confetti));
        spray(t, dt);
        aim(t);
    }

    private double ev;

    /** 觀眾歡呼的程度 0–1（聲音用）。 */
    public double cheer() {
        return ev;
    }

    private static double bump(double t, double c, double w) {
        double k = 1 - Math.abs(t - c) / w;
        return k <= 0 ? 0 : k * k * (3 - 2 * k);
    }

    public void draw() {
        Gfx.renderer.render(scene, cam);
    }

    /** 測試用：這一刻手與握點、腳與台階的誤差（公尺）。 */
    public double[] check() {
        return people.check();
    }

    /** 全部釋放（離開典禮、建造失敗時）。 */
    public void dispose() {
        if (car != null) car.dispose();
        car = null;
        if (key != null) Three.freeShadow(key);
        for (JSObject o : own) Three.disposeAny(o);
        own.clear();
        Three.sceneClear(scene);
    }
}
