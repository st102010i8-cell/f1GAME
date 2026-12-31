package com.grid2026.render;

import com.grid2026.bridge.LookGl;
import com.grid2026.bridge.Three;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackData;
import org.teavm.jso.JSObject;

/**
 * 影子（4.0.0-alpha.3），兩張只有深度的貼圖：
 * <ul>
 *   <li>車子：跟著鏡頭前方約 ±38 m 的範圍，每格重畫；所有車共用一個簡化的外形、一次畫完。範圍的中心對齊貼圖的格子，移動時邊緣不會抖動。</li>
 *   <li>場景（高畫質以上）：大樓、看台、樹、護牆、看板的影子涵蓋整條賽道，換賽道或換時段時畫一次，之後不再更新，所以不會閃爍、也不佔每格的時間。</li>
 * </ul>
 * 低畫質沒有影子貼圖，只有車底的貼片。
 */
final class Shadow {
    private Shadow() {
    }

    /** 會投影子的場景物件放在這個圖層（主攝影機不看它）。 */
    private static final int LAYER = 5;
    private static final double HALF = 38;
    private static JSObject mapD, mapS, none;
    private static Three.Camera cam;
    private static Three.Material depth;
    private static Three.Scene carScene;
    private static Three.Instanced cars;
    private static final Three.Instanced[] carSet = new Three.Instanced[2];
    private static int wantD, wantS;
    private static double k = 1;
    private static boolean baked;

    /** 依畫質決定貼圖大小：q = 0 低、1 中、2 高、3 電影。 */
    static void quality(int q) {
        if (!Look.on || !Look.shadows) return;
        int max = LookGl.maxTexture(Gfx.renderer);
        int d = q == 0 ? 0 : q == 1 ? 1024 : q == 2 ? 2048 : Math.min(max, 3072), s = q < 2 ? 0 : q == 2 ? Math.min(max, 4096) : Math.min(max, 8192);
        if (none == null) {
            none = LookGl.shadowMap(Gfx.renderer, 4, 4);
            if (none == null) {
                Look.shadows = false;
                Look.shadowK(0, 0);
                return;
            }
            LookGl.bindShadow(Gfx.renderer, none, 0);
            LookGl.bindShadow(Gfx.renderer, none, 1);
        }
        if (d != wantD) {
            wantD = d;
            LookGl.freeShadow(mapD);
            mapD = d > 0 ? LookGl.shadowMap(Gfx.renderer, d, d) : null;
            LookGl.bindShadow(Gfx.renderer, mapD != null ? mapD : none, 0);
        }
        if (s != wantS) {
            wantS = s;
            free();
        }
        Look.A[26] = q >= 2 ? (float) (.8 / d) : 0;
        strength(k);
        bake();
    }

    private static void free() {
        LookGl.freeShadow(mapS);
        mapS = null;
        baked = false;
        if (none != null) LookGl.bindShadow(Gfx.renderer, none, 1);
    }

    /** 3D 畫面中斷後恢復：貼圖都沒了，重新建立。 */
    static void restored() {
        if (none == null) return;
        mapD = mapS = none = null;
        int d = wantD;
        wantD = wantS = -1;
        baked = false;
        if (d >= 0) Gfx.shadowQuality();
    }

    /** 影子的深淺（夜間有很多盞燈，影子比較淡）。 */
    static void strength(double v) {
        k = v;
        Look.shadowK(mapD != null ? v : 0, mapS != null && baked ? v : 0);
    }

    private static void ready() {
        if (cam != null) return;
        cam = Three.ortho(1, 400);
        depth = LookGl.depthMaterial();
    }

    /** 場景的影子：範圍是整條賽道兩側各約 45 m，在「從太陽看過去」的平面上剛好包住。 */
    static void bake() {
        TrackData T = TrackScene.T;
        baked = false;
        if (!Look.on || !Look.shadows || wantS <= 0 || T == null || TrackScene.group == null) {
            strength(k);
            return;
        }
        ready();
        double[] S = Atmos.SUN;
        double[] x = new double[3], y = new double[3];
        axes(S, x, y);
        double u0 = 1e9, u1 = -1e9, v0 = 1e9, v1 = -1e9, w0 = 1e9, w1 = -1e9;
        for (int i = 0; i < T.n; i += 6)
            for (int sd = -1; sd <= 1; sd += 2) {
                double o = (sd > 0 ? T.wl[i] : T.wr[i]) + 45, px = T.px[i] + T.nx[i] * o * sd, pz = T.pz[i] + T.nz[i] * o * sd, py = T.py[i];
                double u = px * x[0] + py * x[1] + pz * x[2], v = px * y[0] + py * y[1] + pz * y[2], w = px * S[0] + py * S[1] + pz * S[2];
                u0 = Math.min(u0, u);
                u1 = Math.max(u1, u);
                v0 = Math.min(v0, v);
                v1 = Math.max(v1, v);
                w0 = Math.min(w0, w);
                w1 = Math.max(w1, w);
            }
        v0 -= 4;
        v1 += 26 * y[1];
        w0 -= 30;
        w1 += Math.min(420, 45 / Math.max(.1, S[1]));
        double hw = (u1 - u0) / 2, hh = (v1 - v0) / 2;
        int W = wantS, H = W > 4096 || hh < hw * .62 ? W / 2 : W;
        if (mapS != null && LookGl.shadowH(mapS) != H) free();
        if (mapS == null) mapS = LookGl.shadowMap(Gfx.renderer, W, H);
        if (mapS == null) {
            strength(k);
            return;
        }
        LookGl.bindShadow(Gfx.renderer, mapS, 1);
        double cu = (u0 + u1) / 2, cv = (v0 + v1) / 2, tx = x[0] * cu + y[0] * cv + S[0] * w0, ty = x[1] * cu + y[1] * cv + S[1] * w0, tz = x[2] * cu + y[2] * cv + S[2] * w0, D = w1 - w0;
        LookGl.shadowCam(cam, tx + S[0] * D, ty + S[1] * D, tz + S[2] * D, tx, ty, tz, hw, hh, 0, D, Look.A, 60);
        Landscape.viewAll();
        JSObject hidden = LookGl.castersOn(TrackScene.group, LAYER, Gfx.lv);
        LookGl.shadowPass(Gfx.renderer, mapS, Gfx.scene, cam, depth, LAYER);
        LookGl.castersOff(hidden);
        Look.A[39] = (float) Math.min(1.2, 2 * hw / W * 1.3);
        baked = true;
        strength(k);
    }

    /** 以太陽方向為 z 軸的攝影機的 x、y 軸（跟 three.js 的 lookAt 一致）。 */
    private static void axes(double[] s, double[] x, double[] y) {
        double l = Math.sqrt(s[2] * s[2] + s[0] * s[0]);
        x[0] = s[2] / l;
        x[1] = 0;
        x[2] = -s[0] / l;
        y[0] = s[1] * x[2] - s[2] * x[1];
        y[1] = s[2] * x[0] - s[0] * x[2];
        y[2] = s[0] * x[1] - s[1] * x[0];
    }

    /** 每格（主場景畫之前）：車子的影子。 */
    static void frame(RaceSession S) {
        if (mapD == null || !Look.on) return;
        ready();
        if (carScene == null) {
            carScene = Three.scene();
            for (int i = 0; i < 2; i++) {
                carSet[i] = Three.instanced(CarModel.shadowGeo(i == 1), depth, 24);
                carSet[i].setFrustumCulled(false);
                carScene.add(carSet[i]);
            }
        }
        cars = carSet[Gfx.lv < 3 ? 1 : 0]; // 最簡單的外形就夠（細的一級每格多畫 15 萬個三角形）
        carSet[Gfx.lv < 3 ? 0 : 1].setVisible(false);
        cars.setVisible(true);
        Three.Vec3 c = Gfx.camera.getPosition();
        double[] D = Gfx.viewDir();
        double l = Math.hypot(D[0], D[2]), fx = l > 1e-4 ? D[0] / l : 0, fz = l > 1e-4 ? D[2] / l : 0;
        double gx = c.getX() + fx * (HALF - 12), gz = c.getZ() + fz * (HALF - 12), gy = S != null && S.player != null ? S.player.ry : c.getY() - 2;
        int n = 0;
        if (S != null && c.getY() - gy < 90)
            for (RaceSession.Car k : S.cars) {
                if (!k.model.group.isVisible() || n >= 24) continue;
                double dx = k.rx - gx, dz = k.rz - gz;
                if (dx * dx + dz * dz > (HALF + 14) * (HALF + 14) * 2) continue;
                if (n == 0) gy = k.ry;
                LookGl.instFrom(cars, n++, k.model.group);
            }
        Three.Obj3D sc = SafetyCarView.model();
        if (sc != null && n < 24) LookGl.instFrom(cars, n++, sc);
        LookGl.instCommit(cars, n);
        double[] s = Atmos.SUN, x = new double[3], y = new double[3];
        axes(s, x, y);
        double hh = HALF * s[1] + 5, u = gx * x[0] + gy * x[1] + gz * x[2], v = gx * y[0] + gy * y[1] + gz * y[2], w = gx * s[0] + gy * s[1] + gz * s[2];
        int R = LookGl.shadowW(mapD);
        double tu = 2 * HALF / R, tv = 2 * hh / R; // 對齊貼圖的格子
        u = Math.round(u / tu) * tu;
        v = Math.round(v / tv) * tv;
        w = Math.round(w);
        double tx = x[0] * u + y[0] * v + s[0] * w, ty = x[1] * u + y[1] * v + s[1] * w, tz = x[2] * u + y[2] * v + s[2] * w;
        LookGl.shadowCam(cam, tx + s[0] * 90, ty + s[1] * 90, tz + s[2] * 90, tx, ty, tz, HALF, hh, 1, 180, Look.A, 48);
        LookGl.shadowPass(Gfx.renderer, mapD, carScene, cam, depth, 0);
    }
}
