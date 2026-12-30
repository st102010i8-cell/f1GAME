package com.grid2026.render;

import com.grid2026.ai.SafetyCar;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.race.RaceSession;
import com.grid2026.race.ReplayTape;

import java.util.ArrayList;
import java.util.List;

/**
 * 安全車的模型（自己設計的雙門跑車，沒有任何品牌）與它每格的位置：車頂的橘色燈輪流閃，這一圈要進站時燈會關掉。
 * 故障停在路邊的車也在這裡冒煙。每場比賽開始前做好，出動時才不會卡一下。
 */
public final class SafetyCarView {
    private SafetyCarView() {
    }

    private static Three.Obj3D group;
    private static final Three.Obj3D[] wheel = new Three.Obj3D[4], lamp = new Three.Obj3D[2];
    private static final List<Three.Geometry> geos = new ArrayList<>();
    private static final List<Three.Material> mats = new ArrayList<>();
    private static Three.Texture tex;
    private static double roll, blink, smoke;
    /** 現在的位置（小地圖用）。 */
    private static double px, pz;

    private static final double WB = 2.72, R = 0.35;

    /** 開賽前（黑幕後面）：放進場景，先不顯示。 */
    public static void prepare(RaceSession S) {
        dispose();
        if (S == null || S.race.tt || S.tut || S.race.scMode == 0) return;
        group = Three.group();
        CarMesh m = new CarMesh();
        body(m);
        add(m, CarModel.carbon, group);
        // 頭燈與尾燈
        m = new CarMesh();
        m.plain(0xffffff, 1);
        loft(m, HULL, 0.45, 0.008, 0.08, 0.19, 0.075, 0.135, 8, 8);
        loft(m, HULL, 0.45, 0.008, 0.08, 0.19, 0.365, 0.425, 8, 8);
        add(m, glow(0xf4f8ff), group);
        m = new CarMesh();
        m.plain(0xffffff, 1);
        m.box(0, 0.76, X(-2.365), 1.24, 0.05, 0.03, 0);
        add(m, glow(0xff2a1c), group);
        // 車頂燈
        for (int i = 0; i < 2; i++) {
            m = new CarMesh();
            m.plain(0xffffff, 1);
            m.box(i == 0 ? 0.3 : -0.3, 1.36, X(-0.25), 0.5, 0.1, 0.2, 0);
            lamp[i] = add(m, glow(0xff9a14), group);
        }
        // 輪子
        CarMesh w = new CarMesh();
        w.plain(0x15171a, 0.15);
        w.lathe(new double[][] {{0.2, -0.13}, {R - 0.02, -0.13}, {R, -0.1}, {R, 0.1}, {R - 0.02, 0.13}, {0.24, 0.135}}, 28, 0, 0, 0, 1);
        w.plain(0xb9c0c8, 0.9);
        w.lathe(new double[][] {{0.245, 0.135}, {0.235, 0.11}, {0.06, 0.12}, {0.001, 0.125}}, 28, 0, 0, 0, 1);
        w.plain(0x2a2d31, 0.4);
        for (int k = 0; k < 5; k++) { // 輪輻之間的深色空隙
            double a = k * 2 * Math.PI / 5;
            w.box(0.122, Math.sin(a) * 0.15, Math.cos(a) * 0.15, 0.02, 0.075, 0.075, a);
        }
        Three.Geometry wg = w.build();
        geos.add(wg);
        for (int i = 0; i < 4; i++) {
            Three.Obj3D g = Three.group(), sp = Three.group();
            g.getPosition().set((i % 2 == 0 ? 1 : -1) * (i < 2 ? 0.88 : 0.9), R, (i < 2 ? 1 : -1) * WB / 2);
            if (i % 2 == 1) g.getRotation().setY(Math.PI);
            // 輪子的幾何以前輪軸為原點：往回移到自己的中心
            Three.Mesh q = Three.mesh(wg, CarModel.carbon);
            q.getPosition().setZ(-CarMesh.FRONT);
            sp.add(q);
            g.add(sp);
            group.add(g);
            wheel[i] = sp;
        }
        // 車門與車尾的字
        tex = Gfx.canvasTex(512, 96, (c, W, H) -> {
            c.clearRect(0, 0, W, H);
            c.setFillStyle("#12161c");
            c.setFont("italic 800 84px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            c.fillText("SAFETY CAR", W / 2.0, H / 2.0 + 5);
        }, false);
        Three.Material tm = Three.lambert(Params.of().o("map", tex).b("transparent", true).b("depthWrite", false).b("polygonOffset", true).n("polygonOffsetFactor", -2).n("polygonOffsetUnits", -2).get());
        mats.add(tm);
        for (int i = 0; i < 3; i++) {
            Three.Geometry g = i < 2 ? Three.plane(1.7, 0.32) : Three.plane(1.1, 0.2);
            geos.add(g);
            Three.Mesh q = Three.mesh(g, tm);
            if (i < 2) {
                q.getPosition().set(i == 0 ? 0.985 : -0.985, 0.55, -0.05);
                q.getRotation().setY(i == 0 ? Math.PI / 2 : -Math.PI / 2);
            } else {
                q.getPosition().set(0, 0.6, -2.375);
                q.getRotation().setY(Math.PI);
            }
            group.add(q);
        }
        Three.Mesh sh = Three.mesh(CarShape.shadow(), CarModel.shadowMat);
        sh.getScale().setZ(0.88);
        sh.setRenderOrder(-1);
        group.add(sh);
        group.setVisible(false);
        Gfx.scene.add(group);
        roll = blink = smoke = 0;
    }

    /** 車的座標（z 往前）換成 {@link CarMesh} 的 X（從前輪軸往車尾）。 */
    private static double X(double z) {
        return CarMesh.FRONT - z;
    }

    private static Three.Material glow(int hex) {
        Three.Material g = Look.glow(Three.basic(Params.of().hex("color", hex).get()));
        mats.add(g);
        return g;
    }

    private static Three.Mesh add(CarMesh m, Three.Material mat, Three.Obj3D to) {
        Three.Geometry g = m.build();
        geos.add(g);
        Three.Mesh q = Three.mesh(g, mat);
        to.add(q);
        return q;
    }

    /** 沿車長的剖面：{z, 半寬, 底, 上緣}。 */
    private static final double[][] HULL = {{2.36, 0.62, 0.3, 0.5}, {2.3, 0.78, 0.2, 0.62}, {2.05, 0.9, 0.15, 0.7}, {1.36, 0.97, 0.14, 0.8}, {0.7, 0.955, 0.14, 0.87}, {0, 0.95, 0.14, 0.89}, {-0.7, 0.965, 0.14, 0.92},
            {-1.36, 0.99, 0.15, 0.95}, {-1.95, 0.95, 0.2, 0.93}, {-2.28, 0.86, 0.3, 0.9}, {-2.36, 0.74, 0.42, 0.84}};
    /** 座艙：{z, 半寬, 底, 頂}。 */
    private static final double[][] CABIN = {{1.02, 0.6, 0.76, 0.8}, {0.72, 0.68, 0.76, 0.98}, {0.3, 0.71, 0.76, 1.2}, {-0.1, 0.71, 0.76, 1.29}, {-0.55, 0.7, 0.78, 1.28}, {-1.05, 0.67, 0.8, 1.16}, {-1.6, 0.6, 0.82, 0.98}, {-1.85, 0.52, 0.84, 0.9}};

    /** 一圈超橢圓斷面的曲面；grow 往外放大、v0–v1 只取一段（0.25 是正上方）。 */
    private static void loft(CarMesh m, double[][] P, double e, double grow, double u0, double u1, double v0, double v1, int nu, int nv) {
        double[] p = new double[4];
        m.grid(nu, nv, v1 - v0 > 0.999, (u, v, o) -> {
            CarMesh.spline(P, u0 + (u1 - u0) * u, p);
            double a = (v0 + (v1 - v0) * v) * 2 * Math.PI, c = Math.cos(a), s = Math.sin(a), cy = (p[2] + p[3]) / 2, h = (p[3] - p[2]) / 2 + grow;
            o[0] = Math.signum(c) * Math.pow(Math.abs(c), e) * (p[1] + grow) * (s > 0 ? 1 - 0.1 * s * s : 1);
            o[1] = cy + Math.signum(s) * Math.pow(Math.abs(s), e) * h;
            o[2] = X(p[0]);
        });
    }

    private static void ends(CarMesh m, double[][] P, double e) {
        for (int i = 0; i < 2; i++) {
            double[] p = P[i == 0 ? 0 : P.length - 1];
            double[][] c = new double[24][];
            for (int k = 0; k < 24; k++) {
                double a = k * 2 * Math.PI / 24, x = Math.cos(a), y = Math.sin(a);
                c[k] = new double[] {Math.signum(x) * Math.pow(Math.abs(x), e) * p[1] * (y > 0 ? 1 - 0.1 * y * y : 1), (p[2] + p[3]) / 2 + Math.signum(y) * Math.pow(Math.abs(y), e) * (p[3] - p[2]) / 2, X(p[0])};
            }
            m.cap(c, 0, 0, i == 0 ? -1 : 1);
        }
    }

    private static void body(CarMesh m) {
        m.plain(0xd9dee4, 1); // 銀色烤漆
        loft(m, HULL, 0.45, 0, 0, 1, 0, 1, 44, 40);
        ends(m, HULL, 0.45);
        m.plain(0x0d1116, 1); // 玻璃
        loft(m, CABIN, 0.6, 0, 0, 1, 0, 1, 30, 32);
        m.plain(0xd9dee4, 1); // 車頂
        loft(m, CABIN, 0.6, 0.012, 0.37, 0.72, 0.09, 0.41, 14, 18);
        m.plain(0xff7a1a, 1); // 車側與引擎蓋的橘色帶
        loft(m, HULL, 0.45, 0.006, 0.12, 0.36, 0.215, 0.285, 14, 6);
        loft(m, HULL, 0.45, 0.006, 0.06, 0.95, 0.985, 1.005, 36, 2);
        loft(m, HULL, 0.45, 0.006, 0.06, 0.95, 0.495, 0.515, 36, 2);
        m.plain(0x101317, 0.2);
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 2; i++) { // 輪拱
            double z = (i == 0 ? 1 : -1) * WB / 2, x = s * (i == 0 ? 0.984 : 1.0);
            m.disc(1, 30, s, (u, v, o) -> {
                double a = v * 2 * Math.PI, r = u * 0.41;
                o[0] = x;
                o[1] = Math.max(0.16, R + 0.02 + Math.sin(a) * r);
                o[2] = X(z + Math.cos(a) * r);
            });
        }
        m.box(0, 0.36, X(2.345), 1.0, 0.16, 0.05, 0); // 進氣口
        m.box(0, 0.3, X(-2.32), 1.3, 0.16, 0.1, 0);
        m.box(0, 1.09, X(-2.18), 1.7, 0.03, 0.3, -0.08); // 尾翼
        for (int s = -1; s <= 1; s += 2) {
            m.box(s * 0.6, 1.0, X(-2.15), 0.04, 0.18, 0.16, 0);
            m.box(s * 0.98, 0.97, X(0.62), 0.2, 0.12, 0.1, 0); // 後照鏡
            m.box(s * 0.8, 0.95, X(0.62), 0.3, 0.03, 0.05, 0);
        }
        m.box(0, 1.3, X(-0.25), 1.2, 0.04, 0.26, 0); // 燈座
    }

    /** 編譯材質時先顯示。 */
    public static void compile(boolean on) {
        if (group != null) group.setVisible(on);
    }

    public static void dispose() {
        if (group == null) return;
        Gfx.scene.remove(group);
        for (Three.Geometry g : geos) g.dispose();
        for (Three.Material m : mats) m.dispose();
        tex.dispose();
        geos.clear();
        mats.clear();
        group = null;
    }

    /** 畫面上的安全車（影子用）；沒有時是 null。 */
    static Three.Obj3D model() {
        return group != null && group.isVisible() ? group : null;
    }

    /** 小地圖上的位置；沒有時是 null。 */
    public static double[] pos() {
        return model() == null ? null : new double[] {px, pz};
    }

    /** 比賽中每格：alpha = 畫面在最後兩個物理步之間的位置。 */
    public static void tick(RaceSession S, double alpha, double dt) {
        SafetyCar c = S.world.sc;
        CarState s = c.car;
        double jump = Math.abs(s.x - c.px) + Math.abs(s.z - c.pz), t = jump < 15 ? alpha : 1;
        double dh = s.h - c.ph;
        dh -= 2 * Math.PI * Math.floor(dh / (2 * Math.PI) + 0.5);
        pose(c.shown, c.phase == SafetyCar.OUT, c.px + (s.x - c.px) * t, c.py + (s.y - c.py) * t, c.pz + (s.z - c.pz) * t, jump < 15 ? c.ph + dh * t : s.h, s.pitch, s.roll, s.v, dt);
        if (c.dead >= 0 && !c.gone && dt > 0 && (smoke += dt) > 0.09) {
            smoke = 0;
            RaceSession.Car d = S.cars.get(c.dead);
            double dx = d.rx - S.player.rx, dz = d.rz - S.player.rz;
            if (dx * dx + dz * dz < 300 * 300) Effects.emitSmoke(d.rx - Math.sin(d.rh) * 1.9, d.ry + 0.7, d.rz - Math.cos(d.rh) * 1.9);
        }
    }

    private static final double[] TP = new double[6];

    /** 賽後重播：位置來自錄影。 */
    public static void replay(ReplayTape tape, double time, double dt) {
        int f = tape.safety(time, TP);
        pose(f > 0, f == 1, TP[0], TP[1], TP[2], TP[3], 0, 0, TP[4], dt);
    }

    private static void pose(boolean show, boolean lights, double x, double y, double z, double h, double pitch, double lean, double v, double dt) {
        if (group == null) return;
        group.setVisible(show);
        if (!show) return;
        px = x;
        pz = z;
        group.getPosition().set(x, y, z);
        group.getRotation().set(Double.isNaN(pitch) ? 0 : pitch, h, Double.isNaN(lean) ? 0 : lean, "YXZ");
        roll = (roll + v * dt / R) % (2 * Math.PI);
        for (int i = 0; i < 4; i++) wheel[i].getRotation().setX(i % 2 == 0 ? roll : -roll);
        blink = (blink + dt) % 0.8;
        lamp[0].setVisible(lights && blink < 0.4);
        lamp[1].setVisible(lights && blink >= 0.4);
    }
}
