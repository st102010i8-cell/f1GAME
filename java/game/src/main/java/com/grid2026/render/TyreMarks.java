package com.grid2026.render;

import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.bridge.WetGl;
import com.grid2026.car.CarState;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackData;

/**
 * 即時胎痕（4.0.0-alpha.12）：鎖死、甩尾、起步空轉、重煞留下的橡膠，以及開出柏油後的輪溝和帶回賽道的泥土。
 * 整場比賽共用一條循環的帶子（一次繪製），最舊的一段會被新的蓋掉，所以下一圈回來還看得到自己上一圈的煞車痕。
 */
final class TyreMarks {
    private TyreMarks() {
    }

    private static final int QN = 3000;
    /** 輪子的位置（車的座標：前後、左右）與胎痕的半寬。 */
    private static final double[] WX = {1.72, 1.72, -1.70, -1.70}, WD = {.80, -.80, .78, -.78}, WW = {.13, .13, .17, .17};
    private static final float[] pos = new float[QN * 12], col = new float[QN * 16], uv = new float[QN * 8];
    private static Three.Attr aP, aC, aU;
    private static Three.Mesh mesh;
    private static Three.Geometry geo;
    private static int next, used, from, count;

    static void init() {
        int[] ix = new int[QN * 6];
        for (int i = 0; i < QN; i++) {
            int v = i * 4, k = i * 6;
            ix[k] = v;
            ix[k + 1] = v + 2;
            ix[k + 2] = v + 1;
            ix[k + 3] = v + 1;
            ix[k + 4] = v + 2;
            ix[k + 5] = v + 3;
        }
        geo = Three.geometry();
        aP = Three.attr(pos, 3);
        aC = Three.attr(col, 4);
        aU = Three.attr(uv, 2);
        for (Three.Attr a : new Three.Attr[] {aP, aC, aU}) Three.dynamic(a);
        geo.setAttribute("position", aP);
        geo.setAttribute("color", aC);
        geo.setAttribute("uv", aU);
        Three.index(geo, ix, ix.length);
        WetGl.range(geo, 0);
        // 橫向：中間實、兩邊淡；縱向：細的條紋（胎面的溝與顆粒）
        Three.Texture t = Gfx.canvasTex(32, 64, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            for (int x = 0; x < w; x++) {
                double e = Math.min(x, w - 1 - x) / (w * .16), b = Math.min(1, e) * (.72 + .28 * Math.random());
                for (int y = 0; y < h; y += 2) {
                    c.setFillStyle("rgba(255,255,255," + (float) (b * (.78 + .22 * Math.random())) + ")");
                    c.fillRect(x, y, 1, 2);
                }
            }
        }, true);
        Gfx.keep(t);
        mesh = Three.mesh(geo, Look.dark(Three.basic(Params.of().o("map", t).b("transparent", true).b("depthWrite", false).b("vertexColors", true).i("side", Three.DOUBLE_SIDE)
                .b("polygonOffset", true).n("polygonOffsetFactor", -2).n("polygonOffsetUnits", -2).get())));
        mesh.setFrustumCulled(false);
        mesh.setRenderOrder(.9);
        Gfx.scene.add(mesh);
        Mirror.skip(mesh);
    }

    /** 新的比賽：清掉。 */
    static void clear() {
        next = used = from = count = 0;
        if (geo != null) WetGl.range(geo, 0);
    }

    /** 一台車這一格的四個輪子。lock、slide：電腦車的鎖死秒數與甩尾角度。 */
    static void car(RaceSession.Car c, CarState s, TrackData T, double lock, double slide, double dt) {
        if (mesh == null || T == null || dt > .25) return;
        if (c.visMark == null) c.visMark = new double[24]; // 每輪：上一點 x、y、z、不透明度、累計長度、有沒有在畫
        Three.Vec3 q = Gfx.camera.getPosition();
        boolean near = Math.abs(q.getX() - c.rx) + Math.abs(q.getZ() - c.rz) < 320;
        double v = Math.abs(s.v), dec = c.me ? s.uBrk * 45 : -c.visA, brake = v > 14 ? clamp((dec - 24) / 14) : 0;
        double front = brake * .50, rear = brake * .26, wet = Weather.now == Weather.DRY ? 1 : .22;
        if (v > 10 && (lock > 0 || c.me && brake > .8 && Math.abs(s.steer) > .4)) front = .9;
        if (v > 8 && (Math.abs(slide) > .025 || c.me && s.slide > .06)) rear = Math.max(rear, .30 + .4 * clamp(Math.abs(slide) * 8 + (c.me ? s.slide * 2 : 0)));
        if (c.me && s.lSpin > 0) rear = .85;
        double fx = Math.sin(c.rh), fz = Math.cos(c.rh);
        boolean off = false;
        for (int w = 0; w < 4; w++) {
            double d = s.d + WD[w], hw = T.hwAt(s.s), paved = hw + (d > 0 ? T.apl[s.idx] : T.apr[s.idx]), a = (w < 2 ? front : rear) * wet, r = .012, g = .012, b = .013;
            if (Math.abs(d) > paved + .25 && !s.inPit) { // 砂石、草地：輪溝
                off = true;
                a = v > 3 ? .50 : 0;
                r = .10;
                g = .075;
                b = .045;
            } else if (c.visDirt > .05 && v > 3 && a < c.visDirt * .5) { // 剛回到柏油：輪胎上的泥土
                a = c.visDirt * .5;
                r = .15;
                g = .115;
                b = .07;
            }
            double[] m = c.visMark;
            int o = w * 6;
            if (!near || a < .02) {
                m[o + 5] = 0;
                continue;
            }
            double x = c.rx + fx * WX[w] + fz * WD[w], z = c.rz + fz * WX[w] - fx * WD[w];
            double dx = x - m[o], dz = z - m[o + 2], l = Math.sqrt(dx * dx + dz * dz);
            if (m[o + 5] != 0 && l < .45) continue;
            double y = T.groundY(s.s + WX[w], d) + .072;
            if (m[o + 5] != 0 && l < 14) quad(m, o, x, y, z, dx / l, dz / l, l, WW[w], a, r, g, b);
            m[o] = x;
            m[o + 1] = y;
            m[o + 2] = z;
            m[o + 3] = m[o + 5] != 0 ? a : 0; // 開頭由淡變深
            m[o + 5] = 1;
        }
        if (off && v > 5) c.visDirt = Math.min(1, c.visDirt + dt * 1.6);
        else if (c.visDirt > 0) {
            c.visDirt = Math.max(0, c.visDirt - dt * (.10 + v * .012));
            if (c.visDirt > .15 && v > 12 && Math.random() < dt * 26 * c.visDirt) Effects.dirt(c, fx, fz); // 甩掉的草屑與砂粒
        }
    }

    private static double clamp(double x) {
        return x < 0 ? 0 : x > 1 ? 1 : x;
    }

    private static void quad(double[] m, int o, double x, double y, double z, double tx, double tz, double l, double w, double a, double r, double g, double b) {
        int i = next, p = i * 12, k = i * 16, u = i * 8;
        next = (next + 1) % QN;
        used = Math.min(QN, used + 1);
        if (count == 0) from = i;
        count = Math.min(QN, count + 1);
        double sx = tz * w, sz = -tx * w, v0 = m[o + 4], v1 = v0 + l / 1.4;
        m[o + 4] = v1 % 64;
        put(p, m[o] + sx, m[o + 1], m[o + 2] + sz);
        put(p + 3, m[o] - sx, m[o + 1], m[o + 2] - sz);
        put(p + 6, x + sx, y, z + sz);
        put(p + 9, x - sx, y, z - sz);
        for (int q = 0; q < 4; q++) {
            col[k + q * 4] = (float) r;
            col[k + q * 4 + 1] = (float) g;
            col[k + q * 4 + 2] = (float) b;
            col[k + q * 4 + 3] = (float) (q < 2 ? m[o + 3] : a);
            uv[u + q * 2] = q % 2;
            uv[u + q * 2 + 1] = (float) (q < 2 ? v0 : v1);
        }
    }

    private static void put(int p, double x, double y, double z) {
        pos[p] = (float) x;
        pos[p + 1] = (float) y;
        pos[p + 2] = (float) z;
    }

    /** 每格一次：上傳新的幾段。 */
    static void flush() {
        if (count == 0) return;
        boolean wrap = from + count > QN;
        int a = wrap ? 0 : from, n = wrap ? QN : count;
        WetGl.upload(aP, a * 12, n * 12);
        WetGl.upload(aC, a * 16, n * 16);
        WetGl.upload(aU, a * 8, n * 8);
        WetGl.range(geo, used * 6);
        count = 0;
    }
}
