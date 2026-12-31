package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.race.Options;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;

import java.util.ArrayList;
import java.util.List;

/**
 * 夜間賽（原 js/night.js）：夜空、照明燈柱、路面上的光、大樓的窗戶燈、星星。
 *
 * <p>時段（{@link Options#tod}）："auto" 依賽道（濱海灣是夜間賽，其他白天）、"day"、"night"。
 * 燈柱每 {@link #POLE} 公尺一支、左右交錯，立在護牆後面；不會立在另一段賽道上（路面、路緣、緩衝區到護牆）。
 */
public final class Night {
    private Night() {
    }

    /** 燈柱間距（m）；路面光照貼圖的一個週期也是這麼長。 */
    static final double POLE = 36;
    /** 目前是不是夜間（原 nightNow）。 */
    public static boolean now;
    private static Three.Texture texPool, texGlow, texWin;
    private static Three.Obj3D set;
    private static final List<Three.Geometry> GEOS = new ArrayList<>();
    private static final List<Three.Material> MATS = new ArrayList<>();

    /** 這條賽道現在是不是夜間（原 isNight）。 */
    public static boolean isNight(TrackDef def) {
        return def != null && Atmos.of(def) == Atmos.NIGHT;
    }

    private static void textures() {
        if (texPool != null) return;
        // 路面光照：u 一個週期 = POLE 公尺；橫向 v = 0 是光帶右緣、1 是左緣。左側燈柱在 u = 0（和 1），右側在 u = 0.5
        texPool = Gfx.canvasTex(256, 128, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            spot(c, w, h, 0, 0);
            spot(c, w, h, w, 0);
            spot(c, w, h, w / 2.0, h);
        }, true);
        texPool.setWrapT(Three.CLAMP_WRAPPING);
        texGlow = Gfx.canvasTex(64, 64, (c, w, h) -> {
            Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 0, w / 2.0, h / 2.0, w / 2.0);
            g.addColorStop(0, "rgba(255,250,236,1)");
            g.addColorStop(0.25, "rgba(255,236,200,.55)");
            g.addColorStop(1, "rgba(255,220,170,0)");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
        }, false);
        // 大樓窗戶：沒有亮的地方是黑色（當成自發光貼圖），牆是暗的、亮著的窗戶發光
        texWin = Gfx.canvasTex(128, 256, (c, w, h) -> {
            c.setFillStyle("#000");
            c.fillRect(0, 0, w, h);
            int cols = 6, rows = 18;
            double cw = (double) w / cols, rh = (h - 16.0) / rows;
            for (int y = 0; y < rows; y++)
                for (int x = 0; x < cols; x++) {
                    double r = Math.random();
                    if (r > 0.55) continue;
                    c.setFillStyle(r < 0.08 ? "#cfe2ff" : r < 0.4 ? "#ffd890" : "#f6b060");
                    c.setGlobalAlpha(0.55 + Math.random() * 0.45);
                    c.fillRect(x * cw + 3, 16 + y * rh + 3, cw - 6, rh - 6);
                }
            c.setGlobalAlpha(1);
        }, false);
        Gfx.keep(texPool);
        Gfx.keep(texGlow);
        Gfx.keep(texWin);
    }

    private static void spot(Canvas2D.Ctx c, int w, int h, double x, double y) {
        double r = 0.46 * w;
        c.save();
        c.translate(x, y);
        c.scale(1, 1.05 * h / r);
        Canvas2D.Gradient g = c.createRadialGradient(0, 0, 0, 0, 0, r);
        g.addColorStop(0, "rgba(255,246,228,1)");
        g.addColorStop(0.4, "rgba(255,240,218,.5)");
        g.addColorStop(1, "rgba(255,238,214,0)");
        c.setFillGradient(g);
        c.beginPath();
        c.arc(0, 0, r, 0, 7);
        c.fill();
        c.restore();
    }

    /** 只改燈光（原 todLights）：夜間 = 白色主光、很少的天空光；低畫質沒有路面光照，主光強一點。 */
    public static void lights() {
        if (Gfx.hemi == null) return;
        if (Look.on) { // 新的畫法：燈光由 Atmos 依時段（與畫質）設定
            if (TrackScene.T != null) Atmos.apply(TrackScene.T, Atmos.now);
            return;
        }
        if (now) {
            Gfx.hemi.getColor().setHex(0x8ea3c6);
            Three.groundColor(Gfx.hemi, 0x15181e);
            Gfx.hemi.setIntensity(0.4);
            Gfx.sun.getColor().setHex(0xf1f3ff);
            Gfx.sun.setIntensity(Gfx.lv > 0 ? 0.6 : 0.9);
            Gfx.fill.setIntensity(0.14);
        } else {
            Gfx.hemi.getColor().setHex(0xdfe9f2);
            Three.groundColor(Gfx.hemi, 0x3b4a2c);
            Gfx.hemi.setIntensity(0.85);
            Gfx.sun.getColor().setHex(0xfff1dc);
            Gfx.sun.setIntensity(1.15);
            Gfx.fill.setIntensity(0.45);
        }
    }

    /** 賽道場景剛建好（原 buildTrackScene 最後的 todApply）。 */
    static void built() {
        apply();
    }

    /** 依時段套用已建好的賽道：天空、霧、燈光、雲、大樓窗戶與照明（原 todApply）。 */
    public static void apply() {
        TrackData T = TrackScene.T;
        if (T == null || TrackScene.group == null) return;
        TrackDef def = T.def;
        boolean n = isNight(def);
        now = n;
        TrackScene.Theme th = TrackScene.theme(def.theme);
        if (n) {
            Gfx.skyTop.setRGB(0.012, 0.018, 0.04);
            if (th.bld > 0) Gfx.skyHor.setRGB(0.15, 0.12, 0.12);
            else Gfx.skyHor.setRGB(0.07, 0.08, 0.11);
            Gfx.scene.getFog().getColor().setHex(th.bld > 0 ? 0x17161d : 0x0d1118);
        } else {
            Gfx.skyTop.setRGB(th.top[0], th.top[1], th.top[2]);
            Gfx.skyHor.setRGB(th.hor[0], th.hor[1], th.hor[2]);
            Gfx.scene.getFog().getColor().setHex(th.fog);
        }
        lights();
        Atmos.apply(T, Atmos.of(def));
        // 雲：白天白到淺灰，夜間是暗一點的中性灰（新的畫法：雲畫在天空裡，不用這些貼片）
        for (Three.Material m : Scenery.CLOUD_MATS) {
            m.getColor().setHex(n ? 0x4a4c50 : 0xffffff);
            m.setOpacity(n ? 0.5 : 0.8);
        }
        // 離照明遠的地面與緩衝區暗下來（路面有自己的光）
        if (TrackScene.groundMat != null) TrackScene.groundMat.getColor().setHex(n ? 0x3c414b : 0xffffff);
        if (TrackScene.runMat != null) TrackScene.runMat.getColor().setHex(n ? 0x8b909a : 0xffffff);
        if (n) textures();
        if (!Look.on || !Look.shadows) for (Three.Instanced m : Scenery.INST) Three.nightBuilding(m, n, texWin); // 新的畫法：窗戶在外牆的著色器裡
        Landscape.night(n); // 3.5：地平線剪影
        if (n && set == null) set = build(T); // 燈柱需要這條賽道的中心線
        if (set != null) {
            set.setVisible(n);
            if (n) Three.showByQuality(set, Gfx.lv);
            stars();
        }
        Shadow.bake();
    }

    /** 雲遮住星星（變天時跟著雲量）。 */
    static void stars() {
        double c = Weather.cloud;
        if (stars != null) stars.setOpacity(c <= 1 ? .8 - .58 * c : .22 * (2 - c));
    }

    /** 換賽道時：夜間組跟著賽道群組一起移除。 */
    static void dispose() {
        for (Three.Geometry g : GEOS) g.dispose();
        for (Three.Material m : MATS) m.dispose();
        GEOS.clear();
        MATS.clear();
        set = null;
        stars = null;
    }

    private static <G extends Three.Geometry> G geo(G g) {
        GEOS.add(g);
        return g;
    }

    private static Three.Material mat(Three.Material m) {
        MATS.add(m);
        return m;
    }

    /** 星星的材質（晴天看得到，雨後很淡，下雨看不到）。 */
    private static Three.Material stars;

    private static final class Pole {
        final double x, z, base, top, h;
        final int side;

        Pole(double x, double z, double base, double top, double h, int side) {
            this.x = x;
            this.z = z;
            this.base = base;
            this.top = top;
            this.h = h;
            this.side = side;
        }
    }

    /** 燈柱（柱子、伸過護牆的橫臂、燈頭）、光暈、路面光照、星星（原 nightBuild）。 */
    private static Three.Obj3D build(TrackData T) {
        Three.Obj3D G = Three.group();
        List<Pole> L = new ArrayList<>();
        int N = T.n;
        double DS = T.ds, TL = T.tl;
        for (int k = 0; k * POLE / 2 < TL - POLE / 4; k++) {
            double s0 = k * POLE / 2;
            int side = k % 2 != 0 ? -1 : 1, i = (int) Math.floor(s0 / DS) % N;
            if (T.br[i] != 0 || T.xn[i] != 0) continue;
            double r = T.pitRel(s0);
            if (side == T.pitSide && (r < T.pitLen + 20 || r > TL - 20)) continue; // 維修區有自己的建築燈光
            double W = side > 0 ? T.wl[i] : T.wr[i], off = W + (T.nrw[i] != 0 ? 0.72 : 1.2), x = T.px[i] + T.nx[i] * off * side, z = T.pz[i] + T.nz[i] * off * side;
            // 不立在另一段賽道上（路面、路緣、緩衝區到護牆）
            final int ii = i;
            final boolean[] clear = {true};
            T.forNear(x, z, 45, j -> {
                if (clear[0] && T.cdist(ii, j) > 8 && Math.hypot(x - T.px[j], z - T.pz[j]) < Math.max(T.wl[j], T.wr[j]) + 1.2) clear[0] = false;
                return false;
            });
            if (!clear[0]) continue;
            double yr = T.py[i] + TrackScene.bankY(T.bk[i], side * W), base = Math.min(T.py[i] + TrackScene.bankY(T.bk[i], side * off), TrackScene.meshGroundY(x, z)) - 0.3, top = yr + 11;
            L.add(new Pole(x, z, base, top, Math.atan2(T.tx[i], T.tz[i]), side));
            Scenery.POSTS.add(new Scenery.Post(x, z, "pole"));
        }
        TrackScene.group.add(G);
        if (L.isEmpty()) return G;
        Three.Geometry postG = geo(Three.box(0.32, 1, 0.32));
        postG.translate(0, 0.5, 0);
        Three.Geometry armG = geo(Three.box(2.8, 0.18, 0.18)), headG = geo(Three.box(1.5, 0.32, 0.75));
        Three.Material dark = mat(Three.lambert(Params.of().hex("color", 0x3b434d).get())), lamp = mat(Look.glow(Three.basic(Params.of().hex("color", 0xfff4dc).get())));
        int n = L.size();
        Three.Instanced ip = Three.instanced(postG, dark, n), ia = Three.instanced(armG, dark, n), ih = Three.instanced(headG, lamp, n);
        float[] gl = new float[n * 3];
        Three.Obj3D o = Three.obj3d();
        for (int k = 0; k < n; k++) {
            Pole p = L.get(k);
            o.getRotation().set(0, p.h, 0, "XYZ");
            o.getPosition().set(p.x, p.base, p.z);
            o.getScale().set(1, p.top - p.base, 1);
            o.updateMatrix();
            ip.setMatrixAt(k, o.getMatrix());
            o.getScale().set(1, 1, 1);
            // 本地 +x 是賽道左邊：橫臂往回伸過護牆、指向路面
            double ax = -p.side * 1.3, hx = -p.side * 2.6, c = Math.cos(p.h), s = Math.sin(p.h);
            o.getPosition().set(p.x + c * ax, p.top, p.z - s * ax);
            o.updateMatrix();
            ia.setMatrixAt(k, o.getMatrix());
            o.getPosition().set(p.x + c * hx, p.top - 0.2, p.z - s * hx);
            o.updateMatrix();
            ih.setMatrixAt(k, o.getMatrix());
            gl[k * 3] = (float) (p.x + c * hx);
            gl[k * 3 + 1] = (float) (p.top - 0.45);
            gl[k * 3 + 2] = (float) (p.z - s * hx);
        }
        G.add(ip);
        G.add(ia);
        G.add(ih);
        {
            Three.Geometry g = geo(Three.geometry());
            g.setAttribute("position", Three.attr(gl, 3));
            Three.Obj3D pts = Three.points(g, mat(Three.pointsMaterial(Params.of().o("map", texGlow).n("size", 9).b("sizeAttenuation", true).b("transparent", true).b("depthWrite", false)
                    .i("blending", Three.ADDITIVE_BLENDING).b("fog", false).hex("color", 0xffe7c2).get())));
            Three.userData(pts, "q", 1);
            G.add(pts);
        }
        {
            Three.Geometry g = geo(TrackScene.ribbon(i -> -T.hwa[i] - 1.3, i -> T.hwa[i] + 1.3, 0.085, POLE, null, 0, 2));
            Three.Mesh m = Three.mesh(g, mat(Three.basic(Params.of().o("map", texPool).b("transparent", true).n("opacity", 0.62).b("depthWrite", false).i("blending", Three.ADDITIVE_BLENDING)
                    .i("side", Three.DOUBLE_SIDE).b("fog", false).b("polygonOffset", true).n("polygonOffsetFactor", -1).n("polygonOffsetUnits", -1).get())));
            m.setRenderOrder(2);
            Three.userData(m, "q", 1);
            G.add(m);
        }
        {
            int M = 700;
            float[] p = new float[M * 3];
            for (int k = 0; k < M; k++) {
                double a = Math.random() * Math.PI * 2, e = 0.12 + Math.asin(Math.random()) * 0.95, R = 4600;
                p[k * 3] = (float) (T.cx + Math.cos(a) * Math.cos(e) * R);
                p[k * 3 + 1] = (float) (T.havg + Math.sin(e) * R);
                p[k * 3 + 2] = (float) (T.cz + Math.sin(a) * Math.cos(e) * R);
            }
            Three.Geometry g = geo(Three.geometry());
            g.setAttribute("position", Three.attr(p, 3));
            stars = mat(Three.pointsMaterial(Params.of().n("size", 1.6).b("sizeAttenuation", false).hex("color", 0xdfe6ff).b("transparent", true).n("opacity", 0.8)
                    .b("fog", false).b("depthWrite", false).get()));
            Three.Obj3D st = Three.points(g, stars);
            Three.userData(st, "q", 1);
            st.setFrustumCulled(false);
            G.add(st);
        }
        return G;
    }
}
