package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.car.Team;
import com.grid2026.race.RaceSession;
import com.grid2026.render.Human.Part;
import com.grid2026.render.Human.Pose;
import com.grid2026.render.Human.Rig;
import com.grid2026.track.TrackData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 進站時的維修人員（4.0.0-alpha.22）：每個輪子三個人（拿槍、拆輪、裝輪）、前後千斤頂手，共 14 人，加上放行燈。
 * 只有玩家的車會進站，所以只有玩家的車位有人：車進了維修道才出現，開走後收起來。
 *
 * <p>只是畫面：動作完全照物理的停車秒數（{@link CarState#pitT}，2.2 秒換好）排，不影響換胎的時間與結果。
 * 每個姿勢都是停車秒數的函數，所以重播、拖曳時間、慢動作都對得上。身體零件整組人是三個 InstancedMesh，骨架與手臂 IK 在 {@link Human}。
 *
 * <p>座標：跟車子一樣，車頭 +z、車的左邊 +x；整組人的原點是車停下來的位置。
 */
public final class PitCrew {
    /** 換胎時間表（秒，2.2 秒完成）：千斤頂頂起、放下，槍鬆開、鎖上，拆輪、裝輪。 */
    private static final double SERVICE = 2.2, UP0 = .22, UP1 = .42, DOWN0 = 1.84, DOWN1 = 2.0, LIFT = .075;
    /** 輪子的位置（同 {@link CarModel}）、千斤頂托架的 z、輪胎半徑。 */
    private static final double[][] W = {{.80, 1.75}, {-.80, 1.75}, {.76, -1.65}, {-.76, -1.65}};
    private static final double NOSE = 2.84, TAIL = -2.35, R = .36;
    private static final String[] SKIN = {"#e6bf9f", "#c08b68", "#8b5b3d", "#f0d0b5", "#a8714f", "#6c4430", "#d8a885", "#b6805f"};
    private static final int GUN = 0, OFF = 1, ON = 2, JACK = 3;

    private static final class Man {
        int job, w; // w：第幾個輪子；千斤頂手 0 = 前、1 = 後
        final Rig rig = new Rig();
        final Pose P = new Pose(), Q = new Pose();
        double x, z, yaw, lx, lz, ph, amp;
        final double[] fl = new double[5], fr = new double[5];
    }

    private static final class Slots {
        final List<String> ck = new ArrayList<>();
        final List<Integer> who = new ArrayList<>();
        final JSObject objs = Js.arr(), locals = Js.arr();
        Three.Instanced im;
    }

    private static RaceSession.Car car;
    private static Three.Obj3D root, frame;
    private static final List<Man> men = new ArrayList<>();
    private static final List<Slots> slots = new ArrayList<>();
    private static final List<Three.Material> mats = new ArrayList<>();
    private static final List<Three.Geometry> geos = new ArrayList<>();
    private static final Three.Obj3D[] jacks = new Three.Obj3D[2], oldW = new Three.Obj3D[4], newW = new Three.Obj3D[4];
    private static final Three.Mesh[] oldM = new Three.Mesh[8], newM = new Three.Mesh[8];
    private static Three.Mesh lamp;
    private static Three.Material lampMat;
    private static final Human.Ik ik = new Human.Ik();
    private static final TrackData.At at = new TrackData.At();
    /** 停了幾秒（換胎中）、換好開走後過了幾秒、這次有沒有換胎、舊胎的配方。 */
    private static double stopT, goneT;
    private static boolean service, shown;
    private static int oldC, propO = -1, propN = -1;
    /** 整組人的原點：沿賽道、橫向、方向（相對賽道）。 */
    private static double fs = Double.NaN, fd, fh;
    private static final double[] b3 = new double[3];

    private PitCrew() {
    }

    // ================= 建造 =================
    private static Three.Material keep(Three.Material m) {
        mats.add(m);
        return m;
    }

    private static Three.Geometry keep(Three.Geometry g) {
        geos.add(g);
        return g;
    }

    private static void build(RaceSession.Car c, TrackData T) {
        dispose();
        car = c;
        Team t = c.team;
        root = Three.group();
        frame = Three.group();
        root.add(frame);
        Map<String, Slots> by = new LinkedHashMap<>();
        for (int w = 0; w < 4; w++) for (int j = GUN; j <= ON; j++) man(by, j, w);
        man(by, JACK, 0);
        man(by, JACK, 1);
        // 千斤頂：橫的托架、長桿、把手、兩個小輪；桿往 +z
        for (int i = 0; i < 2; i++) {
            Three.Obj3D o = jacks[i] = Three.group();
            frame.add(o);
            put(by, "kit", "team", 0, o, 0, .1, 0, i == 0 ? .5 : .34, .07, .16, 0);
            put(by, "kit", "metal", 0, o, 0, .43, .46, .05, .05, 1.1, -.63);
            put(by, "kit", "dark", 0, o, 0, .76, .9, .42, .045, .045, 0);
            for (int s = -1; s <= 1; s += 2) put(by, "kit", "dark", 0, o, s * .2, .05, .1, .05, .1, .1, 0);
        }
        // 放行燈的燈架
        double g = T.pitSide;
        put(by, "kit", "dark", 0, frame, g * 1.95, .06, 5.2, .5, .1, .4, 0);
        put(by, "kit", "dark", 0, frame, g * 1.95, .95, 5.2, .06, 1.8, .06, 0);
        put(by, "kit", "dark", 0, frame, g * 1.95, 1.75, 5.2, .52, .34, .08, 0);
        Three.Geometry box = keep(Three.box(1, 1, 1)), ball = keep(Three.sphere(1, 10, 8)), dome = keep(Three.spherePart(1, 12, 7, 0, Math.PI * 2, 0, Math.PI * .6)), disc = keep(Three.circle(1, 14));
        disc.rotateX(-Math.PI / 2);
        Three.Color base = GarageRoom.col(t.base), acc = GarageRoom.col(t.acc), pants = GarageRoom.col(t.base).multiplyScalar(.55).add(GarageRoom.col("#15181c").multiplyScalar(.5));
        for (Map.Entry<String, Slots> e : by.entrySet()) {
            String key = e.getKey();
            Slots s = e.getValue();
            boolean blob = "blob".equals(key);
            Three.Material mat = keep(blob ? Look.dark(Three.basic(Params.of().i("color", 0).b("transparent", true).n("opacity", .3).b("depthWrite", false).get()))
                    : Three.lambert(Params.of().hex("color", 0xffffff).get()));
            Three.Instanced im = s.im = Three.instanced("skin".equals(key) ? ball : "dome".equals(key) ? dome : blob ? disc : box, mat, s.ck.size());
            im.setFrustumCulled(false);
            im.setCastShadow(Gfx.lv >= 2 && !blob);
            if (!blob) for (int k = 0; k < s.ck.size(); k++) {
                Three.Color col;
                switch (s.ck.get(k)) {
                    case "skin": col = GarageRoom.col(SKIN[s.who.get(k) * 3 % SKIN.length]); break;
                    case "dome": case "shirt": case "team": col = base; break;
                    case "acc": col = acc; break;
                    case "pants": col = pants; break;
                    case "glove": col = GarageRoom.col("#1b1e22"); break;
                    case "shoe": col = GarageRoom.col("#121417"); break;
                    case "visor": col = GarageRoom.col("#0d1014"); break;
                    case "metal": col = GarageRoom.col("#8b939c"); break;
                    default: col = GarageRoom.col("#202329");
                }
                im.setColorAt(k, col);
            }
            root.add(im);
            slots.add(s);
        }
        lampMat = keep(Look.glow(Three.basic(Params.of().hex("color", 0xff2a1c).get())));
        lamp = Three.mesh(box, lampMat);
        lamp.getScale().set(.42, .24, .02);
        lamp.getPosition().set(g * 1.95, 1.75, 5.15);
        frame.add(lamp);
        for (int i = 0; i < 4; i++) {
            oldW[i] = wheel(i, oldM);
            newW[i] = wheel(i, newM);
        }
        propO = propN = -1;
        fs = Double.NaN;
        stopT = goneT = 0;
        service = shown = false;
        root.setVisible(false);
        Gfx.scene.add(root);
    }

    private static Three.Obj3D wheel(int i, Three.Mesh[] keepM) {
        Three.Obj3D o = Three.group();
        Three.Geometry[] g = CarModel.wheelGeo(i);
        Three.Mesh t = Three.mesh(g[1], CarModel.rubber), b = Three.mesh(g[3], CarModel.compMat(1));
        t.setCastShadow(true);
        keepM[i] = t;
        keepM[i + 4] = b;
        o.add(t);
        o.add(b);
        if (i % 2 == 1) o.getRotation().setY(Math.PI);
        o.setVisible(false);
        frame.add(o);
        return o;
    }

    private static void comp(Three.Mesh[] ws, int c) {
        for (int i = 0; i < 4; i++) {
            ws[i].setGeometry(CarModel.wheelGeo(i)[c]);
            ws[i + 4].setMaterial(CarModel.compMat(c));
        }
    }

    private static void man(Map<String, Slots> by, int job, int w) {
        Man m = new Man();
        m.job = job;
        m.w = w;
        int k = men.size();
        men.add(m);
        frame.add(m.rig.root);
        List<Part> l = new ArrayList<>(Human.BODY);
        l.addAll(Human.HELM);
        for (Part p : l) {
            String g = "skin".equals(p.key) || "dome".equals(p.key) ? p.key : "kit";
            put(by, g, p.key, k, m.rig.bone(p.bone), p.px, p.py, p.pz, p.sx, p.sy, p.sz, p.rx);
        }
        put(by, "blob", "", k, m.rig.root, 0, .05, .05, .34, 1, .38, 0);
        if (job == GUN) { // 氣動槍：槍身與套筒順著前臂往前
            put(by, "kit", "acc", k, m.rig.hdR, 0, -.12, 0, .1, .2, .12, 0);
            put(by, "kit", "metal", k, m.rig.hdR, 0, -.265, 0, .07, .1, .07, 0);
            put(by, "kit", "dark", k, m.rig.hdR, 0, -.04, -.09, .05, .06, .16, 0);
        }
    }

    private static void put(Map<String, Slots> by, String g, String ck, int who, Three.Obj3D o, double x, double y, double z, double sx, double sy, double sz, double rx) {
        Slots s = by.computeIfAbsent(g, k -> new Slots());
        s.ck.add(ck);
        s.who.add(who);
        Js.push(s.objs, o);
        Js.push(s.locals, Three.matrixTRS(x, y, z, rx, 0, 0, sx, sy, sz));
    }

    // ================= 每格 =================
    private static double cl(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** t 從 a 到 b 時平滑地由 0 到 1。 */
    private static double seg(double t, double a, double b) {
        double x = cl((t - a) / (b - a));
        return x * x * (3 - 2 * x);
    }

    private static double lerp(double a, double b, double k) {
        return a + (b - a) * k;
    }

    /** 比賽開始前（黑幕還蓋著）先畫一次，第一次進站才不會因為編譯材質頓一下。 */
    public static void warm(boolean on) {
        if (root != null) root.setVisible(on || shown);
    }

    /** 每格（車的模型擺好之後、鏡頭更新之前）：整組人的位置與動作，頂起時把車抬高。 */
    static void tick(List<RaceSession.Car> cars, TrackData T, double dt) {
        RaceSession.Car c = null;
        for (RaceSession.Car x : cars) if (x.me) c = x;
        if (c == null || T == null || !T.hasPit || c.team == null) {
            if (root != null) dispose();
            return;
        }
        if (car != c) build(c, T);
        CarState s = c.st;
        double box = T.pitBoxes[c.ti], rr = T.pitRel(s.s), rb = T.pitRel(box), db = rr - rb;
        boolean lane = s.pside == 1 && rr > T.pitT && rr < T.pitLen - T.pitT;
        if (!lane) {
            c.model.wheelsOff(false);
            if (shown) root.setVisible(shown = false);
            stopT = goneT = 0;
            fs = Double.NaN;
            return;
        }
        // ---- 時間 ----
        double pt = Double.isNaN(s.pitT) ? 0 : s.pitT;
        if (pt > 0) {
            if (stopT <= 0 || pt < stopT - .5) { // 剛停下：計時賽從車位出發時已經算換好，不演
                service = !s.pitDone;
                oldC = s.tyComp;
            }
            stopT = pt;
            goneT = service ? 0 : 9;
        } else if (s.pitDone && Math.abs(db) <= 8) { // 換好了，正在開走（重播直接跳到這裡時，用車位的位置）
            if (stopT < SERVICE && (stopT <= 0 || service)) {
                service = true;
                stopT = SERVICE;
                fs = rb - .4;
                fd = T.pitSide * T.pitMid;
                fh = 0;
                goneT = Math.max(goneT, .7);
            }
            goneT += dt;
        } else if (stopT > 0 && stopT < SERVICE || db < -8) { // 還沒換好就開走，或還沒到
            stopT = goneT = 0;
        } else if (stopT > 0 || db > 8) {
            goneT += dt;
            if (stopT <= 0) goneT = Math.max(goneT, 9);
        }
        double t = service ? stopT : 0, out = goneT > 0 ? seg(goneT, 0, .7) : 0;
        // ---- 原點：等車時在車會停的地方，車慢下來後跟著實際停的位置 ----
        double ts = rb, td = T.pitSide * T.pitMid, th = 0;
        if (pt > 0) {
            T.at(s.s, s.d, at);
            ts = rr;
            td = s.d;
            th = c.rh - at.h;
            th = Math.atan2(Math.sin(th), Math.cos(th));
        } else if (stopT > 0) {
            ts = fs;
            td = fd;
            th = fh;
        } else if (Math.abs(db) < 14 && s.v < 13) ts = Math.max(rb - 6, Math.min(rb + 6, rr + s.v * s.v / 9));
        if (Double.isNaN(fs) || Math.abs(ts - fs) > 13 || dt <= 0) {
            fs = ts;
            fd = td;
            fh = th;
        } else {
            double m = 4.5 * dt;
            fs += Math.max(-m, Math.min(m, ts - fs));
            fd += Math.max(-m, Math.min(m, td - fd));
            fh += (th - fh) * Math.min(1, dt * 8);
        }
        T.at(T.pitA + fs, fd, at);
        frame.getPosition().set(at.x, at.y, at.z);
        frame.getRotation().set(-Math.atan(T.gr[at.i]), at.h + fh, 0, "YXZ");
        if (!shown) {
            shown = true;
            root.setVisible(true);
        }
        // ---- 車：頂起、拆下的輪子 ----
        double lift = LIFT * (seg(t, UP0, UP1) - seg(t, DOWN0, DOWN1));
        if (lift > 0) c.model.group.getPosition().setY(c.ry + lift);
        boolean open = t > .55 && t < SERVICE;
        c.model.wheelsOff(open);
        int nc = s.pitTyre >= 0 ? s.pitTyre : s.tyComp;
        if (stopT < SERVICE && propN != nc) comp(newM, propN = nc);
        if (stopT <= 0) oldC = s.tyComp;
        if (propO != oldC && oldC >= 0) comp(oldM, propO = oldC);
        for (int i = 0; i < 4; i++) {
            double sd = i % 2 == 0 ? 1 : -1, e = i < 2 ? 1 : -1, x0 = Math.abs(W[i][0]), z0 = W[i][1];
            double a = seg(t, .55, .8), b = seg(t, .74, 1.1);
            oldW[i].getPosition().set(sd * (lerp(lerp(x0, 1.36, a), 1.66, b)), R + lift + (.06 * Math.sin(Math.PI * b) - lift * b), z0 - e * b);
            oldW[i].setVisible(open || service && stopT >= SERVICE);
            double q = seg(t, .84, 1.14), f = seg(t, 1.1, 1.28);
            newW[i].getPosition().set(sd * lerp(lerp(2.08, 1.32, q), x0, f), lerp(.76, R + lift, q), z0 - e * .15 * (1 - q));
            newW[i].setVisible(goneT <= 0 && stopT < SERVICE);
        }
        lampMat.getColor().setHex(t > 2.06 || out > 0 ? 0x2cff5e : 0xff2a1c);
        for (int i = 0; i < 2; i++) jack(i, t, T.pitSide, lift);
        // ---- 人 ----
        double ready = seg(100 + db, 0, 45); // 車還遠時站著，接近時就定位
        double now = Js.now() / 1000;
        frame.updateMatrixWorld(true);
        for (int k = 0; k < men.size(); k++) pose(men.get(k), k, t, out, ready, lift, T.pitSide, now, dt);
        for (Slots x : slots) Three.instFromParts(x.im, x.objs, x.locals);
    }

    /** 千斤頂的托架在車鼻／車尾底下；等車與放下之後拉到旁邊。 */
    private static void jack(int i, double t, double g, double lift) {
        double in = seg(t, 0, .2) - seg(t, 1.98, 2.3), o = 1 - in;
        double yaw = i == 0 ? g * .7 : Math.PI - g * .8;
        jacks[i].getPosition().set(g * (i == 0 ? 1.15 : 1.2) * o, lift, i == 0 ? NOSE + .35 * o : TAIL - .7 * o);
        jacks[i].getRotation().set(lift > 0 ? lift * 1.6 : 0, yaw, 0, "YXZ");
    }

    private static void local(Man m, double x, double y, double z, double[] o) {
        double c = Math.cos(m.yaw), s = Math.sin(m.yaw), dx = x - m.x, dz = z - m.z;
        o[0] = dx * c - dz * s;
        o[1] = y;
        o[2] = dx * s + dz * c;
    }

    private static void pose(Man m, int k, double t, double out, double ready, double lift, double g, double now, double dt) {
        Pose P = m.P;
        P.copy(Human.STAND);
        double bend = 0, sd = m.w % 2 == 0 ? 1 : -1, e = m.w < 2 ? 1 : -1, kneel = 0;
        if (m.job == JACK) {
            Three.Obj3D j = jacks[m.w];
            double y = m.w == 0 ? g * .7 : Math.PI - g * .8, sn = Math.sin(y), cs = Math.cos(y), jx = j.getPosition().getX(), jz = j.getPosition().getZ();
            m.x = jx + sn * 1.34;
            m.z = jz + cs * 1.34;
            m.yaw = y + Math.PI;
            double hy = .78 - 1.1 * lift;
            bend = .45 + 3 * lift;
            for (int s = -1; s <= 1; s += 2) local(m, jx + sn * .92 + cs * .17 * s, hy, jz + cs * .92 - sn * .17 * s, s > 0 ? P.R : P.L);
        } else {
            double z0 = W[m.w][1], hx = sd * (Math.abs(W[m.w][0]) + .17);
            if (m.job == GUN) {
                double on = seg(t, .02, .2) - seg(t, .5, .6) + seg(t, 1.24, 1.34) - seg(t, 1.74, 1.86), ok = seg(t, 1.84, 2.02) * (1 - seg(out, .4, 1));
                m.x = sd * (1.74 + .4 * out);
                m.z = z0 + e * .5;
                kneel = ready * (1 - out);
                m.yaw = Math.atan2(hx - m.x, z0 - m.z);
                double sh = on > .9 ? Math.sin(now * 95) * .004 : 0;
                Human.set3(b3, -.06, .66, .4);
                local(m, hx + sd * .33, R + lift + .03 + sh, z0 + e * .03, P.R);
                Human.lerp3(P.R, b3, P.R, on);
                Human.set3(P.L, .2, .62, .34);
                if (ok > 0) { // 換好了：舉手
                    Human.set3(b3, .34, 1.5, .1);
                    Human.lerp3(P.L, P.L, b3, ok);
                }
                P.hp = .3;
            } else if (m.job == OFF) {
                double go = seg(t, .2, .42), a = seg(t, .55, .8), b = seg(t, .74, 1.1), end = seg(t, 1.5, 1.8);
                m.x = sd * (lerp(lerp(lerp(1.8, 1.42, go), 1.72, a), 2.24, b) + .1 * out);
                m.z = z0 - e * lerp(lerp(.62, .5, go), 1.0, b);
                double wx = sd * lerp(lerp(Math.abs(W[m.w][0]), 1.36, a), 1.66, b), wz = z0 - e * b, wy = R + lift * (1 - b);
                m.yaw = Math.atan2(wx - m.x, wz - m.z);
                double hold = Math.max(go, 0) * (1 - end);
                bend = lerp(.25 * ready, .95, hold);
                // 一手扶上緣、一手扶靠自己這邊的側面；拿到旁邊後兩手扶左右
                double ox = sd * .06;
                local(m, wx + ox, wy + .3 * (1 - b) + .1 * b, wz + e * lerp(-.2, .34, b), sd * e > 0 ? P.L : P.R);
                local(m, wx + ox, wy + .05, wz - e * .35, sd * e > 0 ? P.R : P.L);
                rest(P, hold, .3 * ready);
            } else {
                double q = seg(t, .84, 1.14), f = seg(t, 1.1, 1.28), end = seg(t, 1.32, 1.55), bk = Math.max(seg(t, 1.5, 1.9), out);
                double wx = sd * lerp(lerp(2.08, 1.32, q), Math.abs(W[m.w][0]), f), wy = lerp(.76, R + lift, q), wz = z0 - e * .15 * (1 - q);
                m.x = sd * lerp(lerp(lerp(2.5, 1.76, q), 1.44, f), 2.15, bk);
                m.z = z0 - e * lerp(lerp(.15, .5, q), .3, bk);
                m.yaw = Math.atan2(wx - m.x, wz - m.z);
                double hold = 1 - end;
                bend = lerp(lerp(.12, .95, q), 0, bk);
                double ox = sd * .06;
                local(m, wx + ox, wy + lerp(.02, .28, q), wz + e * lerp(.34, -.16, q), sd * e > 0 ? P.L : P.R);
                local(m, wx + ox, wy, wz - e * .35, sd * e > 0 ? P.R : P.L);
                rest(P, hold, 0);
            }
        }
        // ---- 走動：依實際移動的速度踏步 ----
        double dx = m.x - m.lx, dz = m.z - m.lz, v = dt > 1e-4 ? Math.min(4, Math.sqrt(dx * dx + dz * dz) / dt) : 0;
        m.lx = m.x;
        m.lz = m.z;
        m.amp += (cl(v / 1.4) - m.amp) * Math.min(1, dt * 14);
        m.ph += v * dt * 5.5;
        double br = Math.sin(now * 1.8 + k * 1.3);
        if (kneel > 0) {
            Pose Q = m.Q;
            Q.copy(P);
            Q.h = .565;
            Q.lean = .46;
            Q.lh = -1.5;
            Q.lk = 1.5;
            Q.la = 0;
            Q.rh = 0;
            Q.rk = 1.52;
            Q.ra = -.75;
            Q.lz = .14;
            Human.set3(Q.Lp, 1, -.8, -.2);
            Human.set3(Q.Rp, -1, -.8, -.2);
            P.mix(P, Q, kneel);
            ik.apply(m.rig, m.x, 0, m.z, m.yaw, P, br);
            return;
        }
        P.h = .95 - .2 * bend;
        P.lean = .05 + .62 * bend;
        P.hp = .1 + .1 * bend;
        ik.apply(m.rig, m.x, 0, m.z, m.yaw, P, br);
        double s = Math.sin(m.ph), st = .05 + .13 * bend;
        foot(m.fl, .12 + .05 * bend, st + .16 * s * m.amp, Math.max(0, Math.cos(m.ph)) * .1 * m.amp, .1);
        foot(m.fr, -.12 - .05 * bend, -st - .16 * s * m.amp, Math.max(0, -Math.cos(m.ph)) * .1 * m.amp, -.1);
        ik.legs(m.rig, P.h + .004 * br, m.fl, m.fr);
    }

    /** 手：hold = 0 時垂在身邊（low = 微微往前準備），1 = 目前的目標。 */
    private static void rest(Pose P, double hold, double low) {
        Human.set3(b3, .25, .86 + .1 * low, .05 + .6 * low);
        Human.lerp3(P.L, b3, P.L, hold);
        Human.set3(b3, -.25, .86 + .1 * low, .05 + .6 * low);
        Human.lerp3(P.R, b3, P.R, hold);
    }

    private static void foot(double[] f, double x, double z, double y, double yaw) {
        f[0] = x;
        f[1] = .015 + y;
        f[2] = z;
        f[3] = 0;
        f[4] = yaw;
    }

    /** 站著的一個人（車隊色、深色、皮膚各一個幾何），別隊車位前的人用；用完由呼叫的一方釋放。 */
    static Three.Geometry[] standing() {
        Rig r = new Rig();
        Pose p = new Pose().copy(Human.STAND);
        ik.apply(r, 0, 0, 0, 0, p, 0);
        List<Part> l = new ArrayList<>(Human.BODY);
        l.addAll(Human.HELM);
        Three.Obj3D[] g = {Three.group(), Three.group(), Three.group()};
        Three.Geometry box = Three.box(1, 1, 1), ball = Three.sphere(1, 7, 5), dome = Three.spherePart(1, 8, 5, 0, Math.PI * 2, 0, Math.PI * .6);
        Three.Material m = Three.basic(Params.of().get());
        for (Part q : l) {
            int j = "skin".equals(q.key) ? 2 : "shirt".equals(q.key) || "acc".equals(q.key) || "dome".equals(q.key) || "pants".equals(q.key) ? 0 : 1;
            Three.Mesh o = Three.mesh("skin".equals(q.key) ? ball : "dome".equals(q.key) ? dome : box, m);
            Three.partMatrix(o, r.bone(q.bone), q.px, q.py, q.pz, q.rx, q.sx, q.sy, q.sz);
            g[j].add(o);
        }
        Three.Geometry[] out = {Three.flatten(g[0]), Three.flatten(g[1]), Three.flatten(g[2])};
        box.dispose();
        ball.dispose();
        dome.dispose();
        m.dispose();
        return out;
    }

    /** 拿掉整組人（換比賽、換賽道、回選單）。 */
    public static void dispose() {
        if (root == null) return;
        if (root.getParent() != null) root.getParent().remove(root);
        for (Slots s : slots) s.im.dispose();
        for (Three.Material m : mats) m.dispose();
        for (Three.Geometry g : geos) g.dispose();
        slots.clear();
        mats.clear();
        geos.clear();
        men.clear();
        root = null;
        car = null;
    }
}
