package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * 渲染器與共用的場景元素（移植自原 js/renderer.js）：WebGL 渲染器、場景、霧、攝影機、天空與燈光，
 * 用 2D 畫布畫出來的貼圖（柏油、膠痕、圍網、路緣石、方格旗、車庫門面），以及把同材質的小零件合成一個網格的工具。
 */
public final class Gfx {
    private Gfx() {
    }

    public static Three.Renderer renderer;
    public static Three.Scene scene;
    public static Three.Camera camera;
    public static Three.Light hemi, sun, fill;
    public static Three.Mesh sky;
    public static Three.Color skyTop, skyHor;
    public static Three.Texture texAsphalt, texRubber, texFence, texKerb, texCheck;
    static int maxAniso = 1;
    /** 畫質：0 低、1 中、2 高（原 GFX 的 lv）、最大像素比、陰影貼圖大小（0 = 沒有陰影）。 */
    public static int lv = 1, shadowSize = 0;
    /** 電影畫質（4.0.0-alpha.3）：lv 仍然是 2（模型、貼圖跟高畫質一樣），影子貼圖更細。 */
    public static boolean cine;
    public static double renderScale = 1;
    /** 畫質的解析度：min = 至少到這個像素比；lo = 動態解析度最低降到這裡；budget = 3D 畫面最多畫這麼多像素（百萬），小螢幕（手機）因此能用到更高的像素比。 */
    private static double ratioMin = 1.75, ratioLo = 0.75, budget = 2.1;
    /** 樹木與建築的數量比例、輪胎煙的量（原 GFX 的 trees、smoke）。 */
    public static double trees = 0.7, smoke = 0.5;
    private static final List<Three.Texture> KEEP = new ArrayList<>();
    private static final java.util.HashMap<String, Three.Texture> GAR_TEX = new java.util.HashMap<>();

    /** 在一個 2D 畫布上作畫。 */
    public interface Draw {
        void draw(Canvas2D.Ctx c, int w, int h);
    }

    /** 啟動時建立渲染器、場景、攝影機、天空、燈光與共用貼圖（原 renderer.js 載入時做的事）。 */
    public static void init() {
        Dom.El canvas = Dom.byId("gl");
        renderer = Three.renderer(canvas);
        renderer.setPixelRatio(ratioBase());
        Look.init(renderer); // 4.0.0-alpha.3：要在任何材質編譯之前
        maxAniso = Math.min(8, Three.maxAnisotropy(renderer)); // 8 倍以上看不出差別，低階顯示卡卻慢很多
        scene = Three.scene();
        scene.setFog(Three.fog(0xb9c6cf, 500, 2800));
        camera = Three.perspective(62, 1, 0.3, 9000);
        Mirror.install(); // 主攝影機也看後照鏡不畫的圖層 1
        resize();
        Dom.on(Dom.window(), "resize", e -> resize(), true);
        hemi = Three.hemi(0xdfe9f2, 0x3b4a2c, 0.85);
        scene.add(hemi);
        sun = Three.directional(0xfff1dc, 1.15);
        sun.getPosition().set(-400, 600, 300);
        scene.add(sun);
        scene.add(sun.getTarget());
        Three.shadowSetup(sun, 20, 10, 260, -0.0006, 0.04);
        skyTop = Three.colorRGB(.33, .53, .78);
        skyHor = Three.colorRGB(.8, .86, .9);
        JSObject uni = Js.obj();
        Js.set(uni, "top", Three.uniform(skyTop));
        Js.set(uni, "hor", Three.uniform(skyHor));
        sky = Look.on ? Three.mesh(Three.sphere(10, 72, 36), Look.dome(cloudNoise())) : Three.mesh(Three.sphere(6000, 24, 12), Three.shader(Params.of().i("side", Three.BACK_SIDE).b("depthWrite", false).b("fog", false).o("uniforms", uni)
                .s("vertexShader", "varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}")
                .s("fragmentShader", "uniform vec3 top;uniform vec3 hor;varying vec3 p;void main(){float h=normalize(p).y;gl_FragColor=vec4(mix(hor,top,smoothstep(0.,.45,h)),1.);}")
                .get()));
        if (Look.on) {
            sky.setFrustumCulled(false);
            sky.setRenderOrder(1); // 不透明的東西都畫完才畫，被擋住的地方不用算
        }
        scene.add(sky);
        fill = Three.directional(0xcfe0ff, 0.45);
        fill.getPosition().set(300, 250, -400);
        if (!Look.on) scene.add(fill); // 新的畫法：補光由天空光負責，少一盞燈
        texAsphalt = canvasTex(512, 512, (c, w, h) -> {
            noise(c, w, h, "#373b41", 0.2, 52000);
            c.setGlobalAlpha(0.05);
            for (int k = 0; k < 26; k++) {
                c.setFillStyle(k % 2 != 0 ? "#000" : "#9aa0a6");
                c.beginPath();
                c.ellipse(Math.random() * w, Math.random() * h, 30 + Math.random() * 70, 14 + Math.random() * 30, Math.random() * 3, 0, 7);
                c.fill();
            }
        }, true);
        texRubber = canvasTex(8, 64, (c, w, h) -> {
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, 0, h);
            g.addColorStop(0, "rgba(0,0,0,0)");
            g.addColorStop(0.3, "rgba(0,0,0,.34)");
            g.addColorStop(0.5, "rgba(0,0,0,.2)");
            g.addColorStop(0.7, "rgba(0,0,0,.34)");
            g.addColorStop(1, "rgba(0,0,0,0)");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
        }, true);
        texFence = canvasTex(64, 64, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            c.setStrokeStyle("rgba(205,210,215,.6)");
            c.setLineWidth(1.5);
            for (int k = 0; k <= w; k += 8) {
                c.beginPath();
                c.moveTo(k, 0);
                c.lineTo(k, h);
                c.stroke();
                c.beginPath();
                c.moveTo(0, k);
                c.lineTo(w, k);
                c.stroke();
            }
            c.setStrokeStyle("rgba(120,126,132,.95)");
            c.setLineWidth(4);
            c.strokeRect(0, 0, w, h);
        }, true);
        texKerb = canvasTex(64, 16, (c, w, h) -> {
            c.setFillStyle("#e8e8e8");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("#d4282c");
            c.fillRect(0, 0, w / 2.0, h);
        }, true);
        texCheck = canvasTex(64, 64, (c, w, h) -> {
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 8; x++) {
                    c.setFillStyle((x + y) % 2 != 0 ? "#111" : "#f2f2f2");
                    c.fillRect(x * 8, y * 8, 8, 8);
                }
        }, true);
        KEEP.add(texAsphalt);
        KEEP.add(texRubber);
        KEEP.add(texFence);
        KEEP.add(texKerb);
        KEEP.add(texCheck);
    }

    /** 共用貼圖（換賽道時不釋放）。 */
    public static boolean kept(Three.Texture t) {
        for (Three.Texture k : KEEP) if (k == t) return true;
        return false;
    }

    public static void resize() {
        double w = Dom.width(), h = Dom.height();
        renderer.setSize(w, h, false);
        camera.setAspect(w / h);
        camera.updateProjectionMatrix();
    }

    /** 動態解析度還沒降低時的像素比：不超過螢幕本身；電影畫質在一般螢幕上畫 1.5 倍再縮小，邊緣更平滑。 */
    public static double ratioBase() {
        double px = Math.max(1, Dom.width() * Dom.height()) / 1e6;
        return Math.min(cine ? Math.max(1.5, Dom.dpr()) : Dom.dpr(), Math.max(ratioMin, Math.sqrt(budget / px)));
    }

    /** 動態解析度最低降到哪個比例（一般螢幕是一半）。 */
    public static double scaleMin() {
        return Math.min(1, Math.min(0.5 * Dom.dpr(), ratioLo) / ratioBase());
    }

    /** 畫面的寬高比。 */
    public static double aspect() {
        return Dom.width() / Math.max(1.0, Dom.height());
    }

    /** 畫質設定生效（原 graphics.js applyGfx 的渲染器部分）。 */
    public static void applyQuality(String q) {
        cine = "cine".equals(q);
        if ("low".equals(q)) {
            lv = 0;
            ratioMin = 1;
            ratioLo = 0.5;
            budget = 0.75;
            shadowSize = 0;
            trees = 0.35;
            smoke = 0;
        } else if ("high".equals(q) || "cine".equals(q)) {
            lv = 2;
            ratioMin = 2;
            ratioLo = 1;
            budget = cine ? 5 : 3.9;
            shadowSize = 1024;
            trees = 1;
            smoke = 1;
        } else {
            lv = 1;
            ratioMin = 1.75;
            ratioLo = 0.75;
            budget = 2.1;
            shadowSize = 0;
            trees = 0.7;
            smoke = 0.5;
        }
        Look.quality(lv);
        renderer.setPixelRatio(ratioBase() * renderScale);
        resize();
        if (Look.on) shadowQuality();
        else {
            Three.castShadow(sun, shadowSize > 0);
            if (shadowSize > 0) Three.shadowMapSize(sun, shadowSize);
        }
        Scenery.applyQuality(lv, trees);
        Effects.applyQuality();
        RacingLineView.quality();
    }

    /** 畫質的名字（設定畫面的 FPS 欄位用）。 */
    public static String qualityName() {
        return cine ? "電影畫質" : lv == 0 ? "低畫質" : lv == 2 ? "高畫質" : "中畫質";
    }

    /** 換賽道時不釋放的貼圖。 */
    public static void keep(Three.Texture t) {
        KEEP.add(t);
    }

    /** 太陽跟著玩家的車（陰影貼圖只涵蓋車附近；原 sunFollow）。 */
    public static void sunFollow(double x, double y, double z) {
        if (Look.on) sun.getPosition().set(x + Atmos.SUN[0] * 120, y + Atmos.SUN[1] * 120, z + Atmos.SUN[2] * 120);
        else sun.getPosition().set(x - 60, y + 90, z + 45);
        sun.getTarget().getPosition().set(x, y, z);
        sun.getTarget().updateMatrixWorld(false);
    }

    /** 用 2D 畫布畫一張貼圖（原 canvasTex）：sRGB、最大非等向過濾，rep 時可重複鋪。 */
    public static Three.Texture canvasTex(int w, int h, Draw d, boolean rep) {
        Dom.El c = Canvas2D.canvas(w, h);
        d.draw(Canvas2D.ctx(c), w, h);
        Three.Texture t = Three.canvasTexture(c);
        t.setEncoding(Three.SRGB_ENCODING);
        t.setAnisotropy(maxAniso);
        if (rep) {
            t.setWrapS(Three.REPEAT_WRAPPING);
            t.setWrapT(Three.REPEAT_WRAPPING);
        }
        return t;
    }

    /** 底色加上 n 個隨機的亮暗小點（原 noise）。 */
    public static void noise(Canvas2D.Ctx c, int w, int h, String base, double spread, int n) {
        c.setFillStyle(base);
        c.fillRect(0, 0, w, h);
        for (int i = 0; i < n; i++) {
            double v = (Math.random() - .5) * spread;
            int a = (int) Math.round(Math.abs(v) * 1000);
            String al = a >= 1000 ? "1" : a < 10 ? "0.00" + a : a < 100 ? "0.0" + a : "0." + a;
            c.setFillStyle(v > 0 ? "rgba(255,255,255," + al + ")" : "rgba(0,0,0," + al + ")");
            c.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 2, 1 + Math.random() * 2);
        }
    }

    /** 車庫門面（車隊顏色與代號；t = null 是空車庫；原 garageTex）。 */
    public static Three.Texture garageTex(Team t) {
        String key = t != null ? t.code : "n";
        Three.Texture old = GAR_TEX.get(key);
        if (old != null) return old;
        Three.Texture tx = canvasTex(512, 384, (c, w, h) -> {
            c.setFillStyle("#d3d8dd");
            c.fillRect(0, 0, w, h);
            c.setFillStyle("#59626c");
            c.fillRect(0, 0, w, 14);
            c.setFillStyle("#2b3d52");
            c.fillRect(18, 44, w - 36, 82);
            c.setFillStyle("rgba(255,255,255,.13)");
            c.fillRect(18, 44, w - 36, 26);
            c.setFillStyle("#d3d8dd");
            for (int x = 18; x < w - 18; x += 68) c.fillRect(x - 3, 44, 6, 82);
            c.setFillStyle(t != null ? t.base : "#6b7785");
            c.fillRect(0, 150, w, 52);
            c.setFillStyle(t != null ? t.acc : "#8a94a0");
            c.fillRect(0, 194, w, 8);
            if (t != null) {
                c.setFillStyle(t.acc);
                c.setFont("800 40px \"Saira Condensed\",Arial Narrow,sans-serif");
                c.setTextAlign("center");
                c.setTextBaseline("middle");
                c.fillText(t.code, w / 2.0, 174);
            }
            c.setFillStyle("#c0c6cc");
            c.fillRect(0, 202, w, h - 202);
            if (t != null) {
                Canvas2D.Gradient g = c.createLinearGradient(0, 202, 0, h);
                g.addColorStop(0, "#090b0e");
                g.addColorStop(1, "#1c232c");
                c.setFillGradient(g);
                c.fillRect(24, 210, w - 48, h - 210);
                c.setFillStyle("rgba(235,240,255,.75)");
                c.fillRect(44, 220, w - 88, 5);
                c.setFillStyle(t.base);
                c.setGlobalAlpha(0.85);
                int[] xs = {60, 170, 330};
                for (int k = 0; k < 3; k++) c.fillRect(xs[k], 300 - (k % 2) * 18, 90, 84 + (k % 2) * 18);
                c.setGlobalAlpha(1);
                c.setFillStyle("#101214");
                int[][] ps = {{452, 356}, {452, 322}, {452, 288}};
                for (int[] p : ps) {
                    c.beginPath();
                    c.ellipse(p[0], p[1], 26, 16, 0, 0, 7);
                    c.fill();
                }
                c.setFillStyle(t.acc);
                c.fillRect(60, 292, 90, 6);
                c.fillRect(330, 292, 90, 6);
            } else {
                c.setFillStyle("#98a0a8");
                c.fillRect(24, 210, w - 48, h - 210);
                c.setFillStyle("rgba(0,0,0,.16)");
                for (int y = 214; y < h; y += 11) c.fillRect(24, y, w - 48, 2);
            }
        }, false);
        KEEP.add(tx);
        GAR_TEX.put(key, tx);
        return tx;
    }

    /** 哪些網格不合併。 */
    public interface Skip {
        boolean skip(Three.Mesh m);
    }

    /**
     * 省繪製次數：parent 底下材質（與畫質等級、繪製順序、可見度、陰影）相同的網格合成一個（原 mergeChildren）。
     * 標了 userData.keep 的、多材質的、InstancedMesh 和 skip 傳回 true 的不動；cell（公尺）讓離很遠的零件分開，
     * 畫面外的部分仍能被略過。傳回新建的幾何（之後釋放用）。
     */
    public static List<Three.Geometry> mergeChildren(Three.Obj3D parent, Skip skip, double cell) {
        LinkedHashMap<String, List<Three.Mesh>> groups = new LinkedHashMap<>();
        List<Three.Geometry> made = new ArrayList<>();
        int nc = Three.childCount(parent);
        for (int i = 0; i < nc; i++) {
            Three.Obj3D o = Three.childAt(parent, i);
            if (!o.isMeshObject() || o.isInstanced()) continue;
            Three.Mesh m = (Three.Mesh) o;
            if (Three.multiMaterial(m) || Three.userNum(m, "keep") == 1 || (skip != null && skip.skip(m))) continue;
            Three.Vec3 p = m.getPosition();
            String k = Three.materialId(m) + "|" + Three.userNum(m, "q") + "|" + m.getRenderOrder() + "|" + m.isFrustumCulled() + "|" + m.isVisible() + "|" + m.isCastShadow() + "|" + m.isReceiveShadow() + "|" + Three.userNum(m, "nomir")
                    + (cell > 0 ? "|" + (int) Math.floor(p.getX() / cell) + "," + (int) Math.floor(p.getZ() / cell) : "");
            groups.computeIfAbsent(k, x -> new ArrayList<>()).add(m);
        }
        for (List<Three.Mesh> list : groups.values()) {
            if (list.size() < 2) continue;
            JSObject arr = Js.arr();
            for (Three.Mesh m : list) Js.push(arr, m);
            Three.Geometry geo = Three.mergeGeos(arr);
            Three.Mesh o0 = list.get(0);
            Three.Mesh m = Three.mesh(geo, o0.getMaterial());
            m.setCastShadow(o0.isCastShadow());
            m.setReceiveShadow(o0.isReceiveShadow());
            m.setRenderOrder(o0.getRenderOrder());
            m.setFrustumCulled(o0.isFrustumCulled());
            m.setVisible(o0.isVisible());
            double q = Three.userNum(o0, "q");
            if (!Double.isNaN(q)) Three.userData(m, "q", q);
            if (Three.userNum(o0, "nomir") == 1) Three.userData(m, "nomir", 1); // 後照鏡不畫（3.3）
            Three.userData(m, "merged", list.size());
            for (Three.Mesh x : list) parent.remove(x);
            parent.add(m);
            made.add(geo);
        }
        return made;
    }

    /** 影子貼圖依畫質重新配置。 */
    static void shadowQuality() {
        Shadow.quality(cine ? 3 : lv);
    }

    /** 3D 畫面中斷後恢復。 */
    public static void restored() {
        if (Look.on) Shadow.restored();
    }

    private static final double[] DIR = new double[3];

    /** 主攝影機看出去的方向。 */
    static double[] viewDir() {
        Three.direction(camera, DIR);
        return DIR;
    }

    /** 畫主場景（賽道）：先畫車子的影子，再用新的大氣與色調映射畫。 */
    public static void draw() {
        Landscape.view();
        if (Look.on) {
            Shadow.frame(com.grid2026.ui.Game.session);
            Weather.reflect();
            Look.main(camera);
            renderer.render(scene, camera);
            Look.raw();
            Look.A[95] = 0; // 倒影只屬於主鏡頭，後照鏡不能用
        } else renderer.render(scene, camera);
    }

    /** 雲用的雜訊（256 × 256，四方連續的分形雜訊，灰階）。 */
    private static Three.Texture cloudNoise() {
        int R = 256;
        double[] v = new double[R * R], st = {4021};
        double amp = .5;
        for (int n = 4; n <= 64; n *= 2) {
            double[] L = new double[n * n];
            for (int i = 0; i < L.length; i++) L[i] = com.grid2026.util.Rng.next(st, 0);
            for (int y = 0; y < R; y++)
                for (int x = 0; x < R; x++) {
                    double fx = x * n / (double) R, fy = y * n / (double) R;
                    int x0 = (int) fx, y0 = (int) fy, x1 = (x0 + 1) % n, y1 = (y0 + 1) % n;
                    double tx = fx - x0, ty = fy - y0;
                    tx = tx * tx * (3 - 2 * tx);
                    ty = ty * ty * (3 - 2 * ty);
                    v[y * R + x] += amp * ((L[y0 * n + x0] * (1 - tx) + L[y0 * n + x1] * tx) * (1 - ty) + (L[y1 * n + x0] * (1 - tx) + L[y1 * n + x1] * tx) * ty);
                }
            amp *= .55;
        }
        double lo = 1e9, hi = -1e9;
        for (double q : v) {
            lo = Math.min(lo, q);
            hi = Math.max(hi, q);
        }
        byte[] px = new byte[R * R * 4];
        for (int i = 0; i < R * R; i++) {
            byte b = (byte) (int) Math.round(255 * (v[i] - lo) / (hi - lo));
            px[i * 4] = px[i * 4 + 2] = b;
            int j = ((i / R) * 3 % R) * R + (i % R) * 3 % R; // 綠色：三倍細的同一張（一次取樣就有兩層）
            px[i * 4 + 1] = (byte) (int) Math.round(255 * (v[j] - lo) / (hi - lo));
            px[i * 4 + 3] = (byte) 255;
        }
        Three.Texture t = Three.dataTexture(px, R, R, "cloudNoise");
        t.setEncoding(3000); // 線性
        Three.noMip(t); // 天空上永遠是放大的，用不到 mipmap
        t.setWrapS(Three.REPEAT_WRAPPING);
        t.setWrapT(Three.REPEAT_WRAPPING);
        KEEP.add(t);
        return t;
    }
}
