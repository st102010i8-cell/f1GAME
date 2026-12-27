package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackData;

/**
 * 重播的電視鏡頭（4.0.0-alpha.17）：沿著護牆上方架一排攝影機，車開進哪一台看得到的範圍就切過去，跟著車轉、拉近拉遠；
 * 每切幾次穿插一段空拍。位置由賽道資料算出來（彎道架在外側），先檢查視線不會被地形或彎道內側的景物擋住。
 */
public final class TvCam {
    private TvCam() {
    }

    private static TrackData T;
    /** 每台攝影機：位置，以及看得到的範圍（賽道距離，相對自己的 s，往回 a、往前 b）。 */
    private static double[] cx, cy, cz, cs, ca, cb;
    private static int n, cur = -1, cuts;
    private static double heli, yaw, fov = 40, time;
    private static RaceSession.Car who;
    private static final TrackData.At P = new TrackData.At();
    private static final TrackData.Pos Q = new TrackData.Pos();

    /** 換場比賽、跳時間、換車：重新選鏡頭。 */
    public static void cut() {
        cur = -1;
        who = null;
        heli = 0;
    }

    public static void close() {
        cut();
        T = null;
        cx = null;
    }

    private static void build(TrackData t) {
        T = t;
        n = (int) Math.max(12, Math.round(t.tl / 95));
        cx = new double[n];
        cy = new double[n];
        cz = new double[n];
        cs = new double[n];
        ca = new double[n];
        cb = new double[n];
        for (int c = 0; c < n; c++) {
            double s = c * t.tl / n;
            for (double q : new double[] {0, 10, -10, 20, -20, 30, -30}) if (roomy(t.wrapS(s + q))) { // 告示牌、號誌架柱子就在旁邊會占掉半個畫面：往前後挪
                s = t.wrapS(s + q);
                break;
            }
            int i = (int) Math.floor(s / t.ds) % t.n, g = (int) Math.round(30 / t.ds), a = (i - g + t.n) % t.n, b = (i + g) % t.n;
            double turn = (t.tx[b] - t.tx[a]) * t.nx[i] + (t.tz[b] - t.tz[a]) * t.nz[i], side = Math.abs(turn) < .06 ? c % 2 == 0 ? 1 : -1 : turn > 0 ? -1 : 1;
            if (t.hasPit) { // 維修區那一邊有牆與房子
                double r = t.pitRel(s);
                if (r > -20 && r < t.pitLen + 20) side = -t.pitSide;
            }
            double d = side * ((side > 0 ? t.wl[i] : t.wr[i]) - .3);
            t.at(s, d, P);
            cs[c] = s;
            cx[c] = P.x;
            cz[c] = P.z;
            double y0 = Math.max(t.groundY(s, side * t.hwa[i]), t.terrainH(P.x, P.z));
            for (double h : new double[] {4.6, 7.5, 11}) { // 看得夠遠就用低的
                cy[c] = y0 + h;
                ca[c] = reach(c, -1, 260);
                cb[c] = reach(c, 1, 110);
                if (ca[c] >= 110) break;
            }
            for (double q = 0; q <= cb[c]; q += 3) if (hidden(c, T.wrapS(s + q))) { // 車開過去之後會躲到號誌架柱子後面：在那之前就換鏡頭
                cb[c] = Math.max(0, q - 3);
                break;
            }
        }
    }

    /** 賽道 s 這一點附近沒有告示牌與號誌架的柱子。 */
    private static boolean roomy(double s) {
        int i = (int) Math.floor(s / T.ds) % T.n;
        double r = 15 + Math.max(T.wl[i], T.wr[i]);
        double[] g = TrackScene.startPosts;
        for (int k = 0; k < 4; k += 2) if (Math.hypot(g[k] - T.px[i], g[k + 1] - T.pz[i]) < r) return false;
        for (Scenery.Post o : Scenery.POSTS) if (!o.kind.equals("ad") && !o.kind.equals("pole") && Math.hypot(o.x - T.px[i], o.z - T.pz[i]) < r) return false;
        return true;
    }

    /** 從攝影機沿賽道往 dir 走，連續看得到多遠。 */
    private static double reach(int c, int dir, double max) {
        double ok = 0;
        for (double q = 0; q <= max; q += 12) {
            if (!sees(c, T.wrapS(cs[c] + dir * q))) break;
            ok = q;
        }
        return ok;
    }

    private static boolean sees(int c, double s) {
        double d = T.lerpS(T.line, s);
        T.at(s, d, P);
        double x = P.x, z = P.z, y = T.groundY(s, d) + .9, l = Math.hypot(cx[c] - x, cz[c] - z);
        int g = (int) Math.floor(s / T.ds) % T.n, m = (int) Math.ceil(l / 10);
        for (int k = 1; k < m; k++) {
            double u = (double) k / m, px = x + (cx[c] - x) * u, pz = z + (cz[c] - z) * u;
            T.trackPos(px, pz, g, Q);
            g = Q.i;
            if (Q.d > T.wl[g] + 5 || Q.d < -T.wr[g] - 5) return false;
            if (y + (cy[c] - y) * u < T.groundY(Q.s, Q.d) + .7) return false;
        }
        return true;
    }

    /** 接下來 30 公尺，攝影機 c 和車之間有沒有號誌架的粗柱子。 */
    private static boolean posted(int c, double s0) {
        for (double q = 0; q <= 30; q += 6) if (hidden(c, T.wrapS(s0 + q))) return true;
        return false;
    }

    /** 車在 s 的時候，攝影機 c 和車之間有沒有號誌架的粗柱子。 */
    private static boolean hidden(int c, double s) {
        double[] g = TrackScene.startPosts;
        T.at(s, T.lerpS(T.line, s), P);
        for (int k = 0; k < 4; k += 2) if (between(c, g[k], g[k + 1])) return true;
        for (Scenery.Post o : Scenery.POSTS) if (o.kind.endsWith("gantry") && between(c, o.x, o.z)) return true;
        return false;
    }

    private static boolean between(int c, double x, double z) {
        double vx = P.x - cx[c], vz = P.z - cz[c], l = Math.hypot(vx, vz);
        if (l < 1) return false;
        double u = ((x - cx[c]) * vx + (z - cz[c]) * vz) / l, w = ((x - cx[c]) * vz - (z - cz[c]) * vx) / l;
        return u > 1 && u < l && Math.abs(w) < Math.max(2, u * .07);
    }

    /** 車相對攝影機 c 走了多遠（負 = 還沒到）。 */
    private static double rel(int c, double s) {
        double r = (s - cs[c]) % T.tl;
        if (r > T.tl / 2) r -= T.tl;
        if (r < -T.tl / 2) r += T.tl;
        return r;
    }

    private static boolean covers(int c, double s, double pad) {
        double r = rel(c, s);
        return r >= -ca[c] && r <= cb[c] - pad;
    }

    /** 玩家的車在自己車位附近：攝影機在維修道牆邊、車位前面 8 公尺（位置寫進 P）。 */
    private static boolean pit(TrackData t, RaceSession.Car c) {
        if (!c.me || !t.hasPit || c.st.pside != 1) return false;
        double box = t.pitRel(t.pitBoxes[c.ti]), r = t.pitRel(c.st.s) - box;
        if (r < -45 || r > 32) return false;
        t.at(t.pitA + box + 8, t.pitSide * (t.pitL0 + .2), P);
        return true;
    }

    /** 每格：dt = 畫面過了多久（鏡頭晃動），sim = 重播前進了多久，auto = 電視（false = 一直空拍）。 */
    public static void update(TrackData t, RaceSession.Car c, boolean auto, double dt, double sim) {
        if (T != t || cx == null) build(t);
        time += dt;
        double v = Math.min(1, dt > 0 ? sim / dt : 1) * c.st.v;
        Look.motion(Math.sin(c.rh) * v, Math.cos(c.rh) * v);
        boolean fresh = who != c;
        who = c;
        boolean pit = auto && pit(t, c); // 4.0.0-alpha.22：進站時切到車位旁的攝影機
        if (pit) {
            fresh |= cur != -2;
            cur = -2;
            heli = 0;
        }
        if (auto && heli > 0 && (heli -= sim) <= 0) cur = -1;
        if (auto && !pit && heli <= 0 && (cur < 0 || !covers(cur, c.st.s, 0))) {
            int best = -1;
            double far = -1e9;
            for (int k = 0; k < n; k++) {
                if (k == cur || !covers(k, c.st.s, 30)) continue;
                double left = cb[k] - rel(k, c.st.s), use = Math.min(left, 260) * (posted(k, c.st.s) ? .3 : 1); // 還能拍多久；有柱子擋在車前面的排後面
                if (use > far) {
                    far = use;
                    best = k;
                }
            }
            cur = best;
            fresh = true;
            if (best < 0 || !(++cuts % 5 != 0)) heli = best < 0 ? 2 : 6;
        }
        Three.Camera cam = Gfx.camera;
        cam.getUp().set(0, 1, 0);
        if (!auto || heli > 0) {
            if (fresh) yaw = c.rh;
            else yaw += CameraRig.angDiff(c.rh, yaw) * (1 - Math.exp(-sim * 1.6));
            double fx = Math.sin(yaw), fz = Math.cos(yaw), sw = Math.sin(time * .5) * .6;
            cam.getPosition().set(c.rx - fx * 27 + fz * (11 + sw), c.ry + 17 + sw * .4, c.rz - fz * 27 - fx * (11 + sw));
            cam.lookAt(c.rx + fx * 7, c.ry, c.rz + fz * 7);
            fov = 38;
        } else {
            double px = pit ? P.x : cx[cur], py = pit ? P.y + 2.5 : cy[cur], pz = pit ? P.z : cz[cur];
            double dx = c.rx - px, dy = c.ry + .5 - py, dz = c.rz - pz, l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double want = Math.max(6, Math.min(52, Math.toDegrees(2 * Math.atan(3.9 / l))));
            fov = fresh ? want : fov + (want - fov) * (1 - Math.exp(-sim * 5));
            double k = l * fov * .000045; // 手持的輕微晃動（畫面上的大小固定）
            double sx = k * (Math.sin(time * 1.7) + .5 * Math.sin(time * 4.1)), sy = k * (Math.sin(time * 1.3 + 1) + .5 * Math.sin(time * 3.7));
            cam.getPosition().set(px, py, pz);
            cam.lookAt(c.rx - dz / l * sx, c.ry + .5 + sy, c.rz + dx / l * sx);
        }
        cam.setFov(fov);
        cam.setNear(.5);
        cam.updateProjectionMatrix();
    }

    /** 測試用。 */
    public static String debug() {
        int blind = 0, m = 0;
        if (T != null && cx != null)
            for (double s = 0; s < T.tl; s += 10) {
                m++;
                boolean ok = false;
                for (int c = 0; c < n && !ok; c++) ok = covers(c, s, 0);
                if (!ok) blind++;
            }
        return "{\"n\":" + n + ",\"cur\":" + cur + ",\"heli\":" + (heli > 0) + ",\"fov\":" + Math.round(fov * 10) / 10.0 + ",\"blind\":" + blind + ",\"of\":" + m + "}";
    }
}
