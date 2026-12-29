package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.People;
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
 * 進站時的維修人員（4.0.0-alpha.83）：每個輪子三個人（拿槍、拆輪、裝輪）、前後千斤頂手，共 14 人，加上放行燈。
 * 車開進維修道時從車庫走出來就位，換好、車開走後走回去。玩家的車一定有一組人；另一組給離鏡頭最近的電腦車（低畫質只有玩家的）。
 *
 * <p>只是畫面：動作照物理的停車秒數（{@link CarState#pitT}，2.2 秒換好）排，不影響換胎的時間與結果，重播與慢動作也對得上。
 * 人是 {@link Figure}（車庫人員的同一套模型），手用 {@link Grasp} 貼在輪胎、氣動槍與千斤頂的把手上，腳踩在地上、離太遠才跨一步。
 *
 * <p>座標：跟車子一樣，車頭 +z、車的左邊 +x；整組人的原點是車停下來的位置。
 */
public final class PitCrew {
    /** 換胎時間表（秒，2.2 秒完成）：千斤頂頂起、放下；頂起的高度。 */
    private static final double SERVICE = 2.2, UP0 = .16, UP1 = .5, DOWN0 = 1.78, DOWN1 = 2.04, LIFT = .075, PULL = .54;
    /** 輪子的位置（同 {@link CarModel}）、千斤頂托架的 z、輪胎半徑。 */
    private static final double[][] W = {{.80, 1.75}, {-.80, 1.75}, {.76, -1.65}, {-.76, -1.65}};
    private static final double NOSE = 2.84, TAIL = -2.35, R = .36;
    /** 維修道的鋪面比賽道高度高多少：人站在鋪面上，所以車輪中心離腳底是 HUB。 */
    private static final double APRON = .05, HUB = R - APRON;
    /** 千斤頂的長桿：轉軸的高度與 z、長度；人站在托架後面多遠。 */
    private static final double PIVY = .08, PIVZ = .12, LEVER = 1.2, STAND_OFF = 1.52;
    /** 抱著輪子時輪子在人前面多遠、多高；手臂伸直到手腕的長度（留一點彎）。 */
    private static final double CARRY = .42, CARRY_Y = .8, REACH = Human.UP + Human.LO - .012;
    /** 身體跟上目標的時間（秒）；工作位置提早這麼多算，身體才會比手先動、不會落後。 */
    private static final double LEAD = .07;
    /** 自動進站的車停在車位中心前多少公尺：玩家的車、電腦車（量的）。 */
    private static final double STOP = .04, STOP_AI = .45;
    private static final int GUN = 0, OFF = 1, ON = 2, JACK = 3, HOSE = 7;

    private PitCrew() {
    }

    private static final class Foot {
        double x, z, yaw, fx, fz, fyaw, u = 1, dur = .25;
        final double[] f = new double[5];
    }

    private static final class Man {
        int job, w, k; // w：第幾個輪子；千斤頂手 0 = 前、1 = 後
        final Rig rig = new Rig();
        final Pose P = new Pose();
        final Grasp gL = new Grasp(true), gR = new Grasp(false);
        Figure body;
        double x, z, yaw, v, vx, vz, kL, kR, bend, hy;
        /** 有慣性的量：{位置 x, z, 方向, 彎腰, 骨盆高度} 與各自的速度。 */
        final double[] s = new double[5], sv = new double[5];
        final Foot[] ft = {new Foot(), new Foot()};
    }

    private static final class Slots {
        final List<String> ck = new ArrayList<>();
        final JSObject objs = Js.arr(), locals = Js.arr();
        Three.Instanced im;
    }

    // ================= 全部的組 =================
    private static final List<Unit> units = new ArrayList<>();
    private static List<RaceSession.Car> field;
    private static TrackData track;
    private static final TrackData.At at = new TrackData.At();
    private static final Human.Ik ik = new Human.Ik();
    private static final Grasp tl = new Grasp(true), tr = new Grasp(false);
    private static final double[] b3 = new double[3], q0 = new double[4], q1 = new double[4];

    /** 比賽開始前（黑幕還蓋著）先畫一次，第一次進站才不會因為編譯材質頓一下。 */
    public static void warm(boolean on) {
        for (Unit u : units) u.root.setVisible(on || u.shown);
    }

    /** 拿掉所有的組（換比賽、換賽道、回選單）。 */
    public static void dispose() {
        for (Unit u : units) u.free();
        units.clear();
        field = null;
        track = null;
    }

    private static boolean lane(RaceSession.Car c, TrackData T) {
        double r = T.pitRel(c.st.s);
        return c.team != null && (c.st.pside == 1 || c.st.inPit || c.st.ap == 1) && r > 0 && r < T.pitLen - T.pitT;
    }

    /** 車離自己車位多遠（負的 = 還沒到）。 */
    private static double gap(RaceSession.Car c, TrackData T) {
        return T.pitRel(c.st.s) - T.pitRel(T.pitBoxes[c.ti]);
    }

    /** 每格（車的模型擺好之後、鏡頭更新之前）：分配每一組給哪台車，更新位置與動作，頂起時把車抬高。 */
    static void tick(List<RaceSession.Car> cars, TrackData T, double dt) {
        if (cars.isEmpty() || T == null || !T.hasPit || !People.has()) {
            if (!units.isEmpty()) dispose();
            return;
        }
        if (field != cars || track != T || units.isEmpty()) {
            dispose();
            field = cars;
            track = T;
            units.add(new Unit(T));
            if (cars.size() > 1 && Gfx.lv >= 1) units.add(new Unit(T));
        }
        for (Unit u : units)
            if (u.car != null && (!cars.contains(u.car) || !lane(u.car, T) || u.goneT > 7 && gap(u.car, T) > 40)) u.release();
        Three.Vec3 cam = Gfx.camera.getPosition();
        for (RaceSession.Car c : cars) if (c.me) want(c, T, cam);
        for (RaceSession.Car c : cars) if (!c.me) want(c, T, cam);
        for (Unit u : units) if (u.car != null) u.tick(T, dt);
        int hide = 0;
        for (Unit u : units) if (u.car != null) hide |= 1 << u.car.ti;
        Scenery.pitMen(hide);
    }

    /** 這台車要進站、還沒有人：找一組。同一個車位的上一台剛走，就由同一組人接著做。 */
    private static void want(RaceSession.Car c, TrackData T, Three.Vec3 cam) {
        if (!lane(c, T)) return;
        double g = gap(c, T);
        if (g > 8 || g < -110) return;
        Unit free = null;
        for (Unit u : units) {
            if (u.car == c) return;
            if (u.car != null && u.car.ti == c.ti) {
                if (u.goneT > .9 || u.stopT <= 0 && gap(u.car, T) > 8) u.serve(c, false);
                else if (c.me && u.stopT <= 0) u.serve(c, false);
                return;
            }
            if (u.car == null) free = u;
        }
        if (!c.me) {
            double dx = c.rx - cam.getX(), dz = c.rz - cam.getZ();
            if (dx * dx + dz * dz > 170 * 170) return;
        } else if (free == null) for (Unit u : units) if (!u.car.me) free = u;
        if (free == null) return;
        if (free.car != null) free.release();
        free.serve(c, true);
    }

    /** 測試用：第一組每個人的頭、左右手、左右肘、左右腳在世界座標的位置（公尺），以及換胎的時間；量動作順不順用。 */
    public static String trace() {
        if (units.isEmpty() || !units.get(0).shown) return "";
        Unit u = units.get(0);
        double[] q = new double[3];
        StringBuilder b = new StringBuilder("[").append(u.stopT).append(',').append(u.goneT);
        for (Man m : u.men) {
            Three.Obj3D[] o = {m.rig.head, m.rig.hdL, m.rig.hdR, m.rig.elL, m.rig.elR, m.rig.ftL, m.rig.ftR};
            for (Three.Obj3D x : o) {
                Three.worldPoint(x, 0, 0, 0, q);
                for (double v : q) b.append(',').append(Math.round(v * 1e5) / 1e5);
            }
        }
        return b.append(']').toString();
    }

    /** 測試用：{手與握點的最大距離, 著地的腳與地面的最大差距}（公尺），以及每一組服務的車位。 */
    public static String check() {
        double[] o = {0, 0}, q = new double[3], p = new double[3];
        StringBuilder b = new StringBuilder("[");
        for (Unit u : units) {
            if (!u.shown) continue;
            b.append(u.car.ti).append(',').append(Math.round(u.stopT * 100) / 100.0).append(',');
            for (Man m : u.men) {
                double e = 0;
                for (int s = 0; s < 2; s++) {
                    Grasp g = s == 0 ? m.gL : m.gR;
                    if ((s == 0 ? m.kL : m.kR) > .999) {
                        Three.worldPoint(s == 0 ? m.rig.hdL : m.rig.hdR, s == 0 ? -Grasp.DEEP : Grasp.DEEP, -Grasp.REACH, 0, q);
                        Three.worldPoint(u.frame, g.at[0], g.at[1], g.at[2], p);
                        e = Math.max(e, Math.hypot(Math.hypot(q[0] - p[0], q[1] - p[1]), q[2] - p[2]));
                    }
                    if (m.ft[s].u >= 1 && m.ft[s].f[3] == 0) {
                        Three.worldPoint(s == 0 ? m.rig.ftL : m.rig.ftR, 0, -.095, 0, q);
                        Three.worldPoint(u.frame, m.ft[s].x, .015, m.ft[s].z, p);
                        o[1] = Math.max(o[1], Math.hypot(Math.hypot(q[0] - p[0], q[1] - p[1]), q[2] - p[2]));
                    }
                }
                if (e > .02) b.append('"').append("gun,off,on,jack".substring(m.job * 4, Math.min(15, m.job * 4 + 4))).append(m.w).append(':').append(Math.round(e * 1000)).append("\",");
                o[0] = Math.max(o[0], e);
            }
        }
        return b.append(Math.round(o[0] * 1e4) / 1e4).append(',').append(Math.round(o[1] * 1e4) / 1e4).append(']').toString();
    }

    // ================= 小工具 =================
    private static double cl(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** t 從 a 到 b 時平滑地由 0 到 1。 */
    private static double seg(double t, double a, double b) {
        double x = cl((t - a) / (b - a));
        return x * x * (3 - 2 * x);
    }

    /** 跟 seg 一樣由 0 到 1，起步與收尾的加速度也是 0（人揮手、搬東西的速度曲線）。 */
    private static double ease(double t, double a, double b) {
        double x = cl((t - a) / (b - a));
        return x * x * x * (10 - 15 * x + 6 * x * x);
    }

    /** 二次曲線（a 出發、朝著 b、停在 c）的一個座標。 */
    private static double arc(double a, double b, double c, double k) {
        return (1 - k) * (1 - k) * a + 2 * k * (1 - k) * b + k * k * c;
    }

    /** 第 i 個量帶著慣性追到 to，約 lag 秒（臨界阻尼，不會來回晃）。 */
    private static double follow(double[] s, double[] sv, int i, double to, double lag, double dt, boolean jump) {
        if (jump) {
            sv[i] = 0;
            return s[i] = to;
        }
        if (dt <= 0) return s[i];
        double w = 2 / lag, x = w * dt, k = 1 / (1 + x + .48 * x * x + .235 * x * x * x), d = s[i] - to, q = (sv[i] + w * d) * dt;
        sv[i] = (sv[i] - w * q) * k;
        return s[i] = to + (d + q) * k;
    }

    private static double lerp(double a, double b, double k) {
        return a + (b - a) * k;
    }

    private static double ang(double a) {
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    /** 沿賽車左右的一圈輪胎：手掌貼在胎面上，角度 th 從人的左邊（0）經過上面（π/2）到右邊（π），手指朝車子。 */
    private static Grasp tyre(Grasp g, double[] c, double yaw, double th) {
        double fx = Math.sin(yaw), fz = Math.cos(yaw), lx = fz, lz = -fx, cs = Math.cos(th), sn = Math.sin(th);
        double r = R + .004;
        return g.palm(c[0] - fx * .03 + lx * cs * r, c[1] + sn * r, c[2] - fz * .03 + lz * cs * r, fx, 0, fz, -lx * cs, -sn, -lz * cs, .22);
    }

    /** 補上全白的頂點顏色（材質跟頭盔共用）。 */
    private static Three.Geometry white(Three.Geometry g) {
        Three.fillAttr(g, "color", 3, 1);
        return g;
    }

    // ================= 一組人 =================
    private static final class Unit {
        final Three.Obj3D root = Three.group(), frame = Three.group();
        final List<Man> men = new ArrayList<>();
        final List<Slots> slots = new ArrayList<>();
        final List<JSObject> own = new ArrayList<>();
        final Three.Obj3D[] jacks = new Three.Obj3D[2], levers = new Three.Obj3D[2], pads = new Three.Obj3D[2], guns = new Three.Obj3D[4];
        final Three.Obj3D[][] hose = new Three.Obj3D[4][];
        final Three.Obj3D[] oldW = new Three.Obj3D[4], newW = new Three.Obj3D[4];
        final Three.Mesh[] oldM = new Three.Mesh[8], newM = new Three.Mesh[8];
        final double[][] oc = new double[4][3], nc = new double[4][3];
        final Three.Color base = Three.colorRGB(1, 1, 1), acc = Three.colorRGB(1, 1, 1), leg = Three.colorRGB(1, 1, 1), dark = GarageRoom.col("#17191c");
        final Three.Material lampMat;
        final double g, home;
        RaceSession.Car car;
        /** 停了幾秒（換胎中）、換好開走後過了幾秒、這次有沒有換胎、舊胎的配方。 */
        double stopT, goneT;
        boolean service, shown, snap;
        int oldC, propO = -1, propN = -1, team = -1;
        /** 整組人的原點：沿賽道、橫向、方向（相對賽道）。 */
        double fs = Double.NaN, fd, fh;
        private final double[] fp = new double[3], fv = new double[3];
        /** 動作的時鐘（見 tick）。 */
        double clock;
        /** 這台車上一格的速度、減速度（平滑過）。 */
        private double lastV, slow;

        Unit(TrackData T) {
            g = T.pitSide;
            home = T.pitFront - T.pitMid;
            int lv = Gfx.lv, lod = lv < 1 ? People.FAR : People.LOW;
            root.add(frame);
            Map<String, Slots> by = new LinkedHashMap<>();
            JSObject pal = Params.of().o("base", base).o("leg", leg).o("acc", acc).o("dark", dark).o("skin", dark).o("hair", dark).o("hand", GarageRoom.col(Crew.GLOVE)).get();
            Three.Material suit = keep(People.material("suit", pal, lv, false)), skin = keep(People.material("skin", pal, lv, false));
            man(by, JACK, 0, lod, suit, skin);
            man(by, JACK, 1, lod, suit, skin);
            for (int w = 0; w < 4; w++) for (int j = GUN; j <= ON; j++) man(by, j, w, lod, suit, skin);
            for (int i = 0; i < 2; i++) jack(by, i);
            for (int i = 0; i < 4; i++) gun(by, i, lv);
            // 放行燈的燈架
            put(by, "soft", "dark", frame, g * 1.95, .03, 5.2, .5, .1, .4, 0);
            put(by, "cyl", "dark", frame, g * 1.95, .95, 5.2, .03, 1.8, .03, 0);
            put(by, "soft", "dark", frame, g * 1.95, 1.75, 5.2, .54, .36, .1, 0);
            put(by, "soft", "team", frame, g * 1.95, 1.99, 5.2, .5, .09, .07, 0);
            Three.Material kit = keep(Three.lambert(Params.of().i("color", 0xffffff).b("vertexColors", true).get()));
            for (Map.Entry<String, Slots> e : by.entrySet()) {
                String k = e.getKey();
                Slots s = e.getValue();
                boolean blob = "blob".equals(k);
                Three.Material mat = blob ? keep(Look.dark(Three.basic(Params.of().i("color", 0).b("transparent", true).n("opacity", .3).b("depthWrite", false).get()))) : kit;
                Three.Geometry geo;
                if (blob) {
                    geo = Three.circle(1, 14);
                    geo.rotateX(-Math.PI / 2);
                } else geo = "soft".equals(k) ? Crew.soft(6, 12, .35) : "cyl".equals(k) ? white(Three.cylinder(1, 1, 1, lv < 1 ? 8 : 14)) : Body.make(k, Math.min(lv, 1));
                s.im = Three.instanced(keep(geo), mat, s.ck.size());
                s.im.setFrustumCulled(false);
                s.im.setCastShadow(lv >= 2 && !blob);
                root.add(s.im);
                slots.add(s);
            }
            lampMat = keep(Look.glow(Three.basic(Params.of().hex("color", 0xff2a1c).get())));
            Three.Mesh lamp = Three.mesh(keep(Three.box(1, 1, 1)), lampMat);
            lamp.getScale().set(.42, .24, .02);
            lamp.getPosition().set(g * 1.95, 1.75, 5.145);
            frame.add(lamp);
            colours(Team.ALL[0]); // 材質編譯之前就要有每個實例的顏色
            for (int i = 0; i < 4; i++) {
                oldW[i] = wheel(i, oldM);
                newW[i] = wheel(i, newM);
            }
            root.setVisible(false);
            Gfx.scene.add(root);
        }

        private <E extends JSObject> E keep(E o) {
            own.add(o);
            return o;
        }

        private void put(Map<String, Slots> by, String k, String ck, Three.Obj3D o, double x, double y, double z, double sx, double sy, double sz, double rx) {
            Slots s = by.computeIfAbsent(k, a -> new Slots());
            s.ck.add(ck);
            Js.push(s.objs, o);
            Js.push(s.locals, Three.matrixTRS(x, y, z, rx, 0, 0, sx, sy, sz));
        }

        private void man(Map<String, Slots> by, int job, int w, int lod, Three.Material suit, Three.Material skin) {
            Man m = new Man();
            m.job = job;
            m.w = w;
            m.k = men.size();
            men.add(m);
            frame.add(m.rig.root);
            m.body = new Figure(m.rig, root, Gfx.lv >= 2).dress("suit", lod, "neck,hands,shoes", 0, suit, skin);
            own.addAll(m.body.owned());
            for (Part p : Human.HELM) put(by, p.shape, "dome".equals(p.key) ? "team" : p.key, m.rig.bone(p.bone), p.px, p.py, p.pz, p.sx, p.sy, p.sz, p.rx);
            // 護膝：跪著和蹲著工作的人都戴
            for (Three.Obj3D kn : new Three.Obj3D[] {m.rig.knL, m.rig.knR}) if (job != JACK) put(by, "soft", "dark", kn, 0, -.015, .045, .115, .17, .075, 0);
            if (Gfx.lv < 2) put(by, "blob", "", m.rig.root, 0, .03, .05, .34, 1, .38, 0);
        }

        /** 千斤頂：低矮的底座與四個小輪、托著車的墊子、長桿與橫的把手；長桿往 +z。 */
        private void jack(Map<String, Slots> by, int i) {
            Three.Obj3D o = jacks[i] = Three.group(), l = levers[i] = Three.group(), p = pads[i] = Three.group();
            frame.add(o);
            o.add(l);
            o.add(p);
            l.getPosition().set(0, PIVY, PIVZ);
            double w = i == 0 ? .5 : .32;
            put(by, "soft", "team", p, 0, 0, 0, w, .06, .13, 0);
            put(by, "soft", "dark", p, 0, .035, 0, w * .86, .03, .1, 0);
            for (int s = -1; s <= 1; s += 2) {
                put(by, "soft", "metal", o, s * .13, .07, .1, .035, .06, .42, 0);
                put(by, "soft", "metal", p, s * .1, -.03, .06, .03, .04, .17, .35);
                for (int k = 0; k < 2; k++) wheelie(by, o, s * .17, .045, k == 0 ? -.05 : .28);
            }
            put(by, "cyl", "metal", l, 0, 0, LEVER / 2, .02, LEVER, .02, Math.PI / 2);
            put(by, "soft", "team", l, 0, 0, .2, .07, .07, .3, 0);
            grip(by, l, 0, 0, LEVER, .23, .017);
        }

        private void wheelie(Map<String, Slots> by, Three.Obj3D o, double x, double y, double z) {
            Slots s = by.computeIfAbsent("cyl", a -> new Slots());
            s.ck.add("dark");
            Js.push(s.objs, o);
            Js.push(s.locals, Three.matrixTRS(x, y, z, 0, 0, Math.PI / 2, .045, .035, .045));
        }

        /** 橫的把手（沿 x），兩端是握把套。 */
        private void grip(Map<String, Slots> by, Three.Obj3D o, double x, double y, double z, double half, double r) {
            Slots s = by.computeIfAbsent("cyl", a -> new Slots());
            for (int k = -1; k <= 1; k++) {
                s.ck.add(k == 0 ? "metal" : "dark");
                Js.push(s.objs, o);
                Js.push(s.locals, Three.matrixTRS(x + k * half * .72, y, z, 0, 0, Math.PI / 2, k == 0 ? r * .8 : r, half * (k == 0 ? 1.4 : .62), k == 0 ? r * .8 : r));
            }
        }

        /** 氣動槍：套筒朝 +z，原點在套筒前端；後面是槍身，握把往下，管子從握把底下接出去。 */
        private void gun(Map<String, Slots> by, int i, int lv) {
            Three.Obj3D o = guns[i] = Three.group();
            frame.add(o);
            put(by, "cyl", "metal", o, 0, 0, -.045, .036, .09, .036, Math.PI / 2);
            put(by, "cyl", "dark", o, 0, 0, -.105, .028, .05, .028, Math.PI / 2);
            put(by, "cyl", "acc", o, 0, 0, -.2, .052, .15, .052, Math.PI / 2);
            put(by, "cyl", "dark", o, 0, 0, -.285, .046, .03, .046, Math.PI / 2);
            put(by, "soft", "dark", o, 0, -.03, -.235, .05, .06, .1, 0);
            put(by, "cyl", "dark", o, 0, -.115, -.235, .019, .14, .019, 0);
            put(by, "soft", "metal", o, 0, -.19, -.235, .045, .03, .055, 0);
            if (lv < 1) return;
            hose[i] = new Three.Obj3D[HOSE];
            for (int k = 0; k < HOSE; k++) {
                frame.add(hose[i][k] = Three.group());
                put(by, "cyl", "hose", hose[i][k], 0, 0, 0, .012, 1, .012, 0);
            }
        }

        private Three.Obj3D wheel(int i, Three.Mesh[] keepM) {
            Three.Obj3D o = Three.group();
            Three.Geometry[] w = CarModel.wheelGeo(i);
            Three.Mesh t = Three.mesh(w[1], CarModel.rubber), b = Three.mesh(w[5], CarModel.compMat(1));
            t.setCastShadow(true);
            keepM[i] = t;
            keepM[i + 4] = b;
            o.add(t);
            o.add(b);
            frame.add(o);
            return o;
        }

        /** 車上的配方；電腦車沒有輪胎模型，用這一場電腦車的輪胎。 */
        private int on(int c) {
            return c >= 0 ? c : com.grid2026.tyre.Tyres.rivals;
        }

        private void comp(Three.Mesh[] ws, int c) {
            for (int i = 0; i < 4; i++) {
                ws[i].setGeometry(CarModel.wheelGeo(i)[c]);
                ws[i + 4].setMaterial(CarModel.compMat(c));
            }
        }

        private void colours(Team t) {
            base.copy(GarageRoom.col(t.base));
            acc.copy(GarageRoom.col(t.acc));
            leg.copy(GarageRoom.col(t.base).multiplyScalar(.22).add(GarageRoom.col("#15181c").multiplyScalar(.8)));
            Three.Color metal = GarageRoom.col("#8b939c"), hoseC = GarageRoom.col("#c23a2a");
            for (Slots s : slots) {
                if (s.ck.get(0).isEmpty()) continue;
                for (int k = 0; k < s.ck.size(); k++) {
                    String c = s.ck.get(k);
                    s.im.setColorAt(k, "team".equals(c) ? base : "acc".equals(c) ? acc : "metal".equals(c) ? metal : "hose".equals(c) ? hoseC : dark);
                }
                Three.instColorDirty(s.im);
            }
        }

        /** 換成服務這台車；fresh = 從車庫裡出來（否則人就在原地接著做）。 */
        void serve(RaceSession.Car c, boolean fresh) {
            if (car != null) car.model.wheelsOff(false);
            car = c;
            if (team != c.ti) colours(c.team);
            team = c.ti;
            stopT = goneT = 0;
            service = false;
            fs = Double.NaN;
            slow = 0;
            lastV = c.st.v;
            propO = propN = -1;
            snap |= fresh;
        }

        void release() {
            if (car != null) car.model.wheelsOff(false);
            car = null;
            shown = false;
            root.setVisible(false);
            stopT = goneT = 0;
            fs = Double.NaN;
        }

        void free() {
            release();
            if (root.getParent() != null) root.getParent().remove(root);
            for (Slots s : slots) s.im.dispose();
            for (JSObject o : own) Three.disposeAny(o);
        }

        // ================= 每格 =================
        void tick(TrackData T, double dt) {
            CarState s = car.st;
            double rr = T.pitRel(s.s), rb = T.pitRel(T.pitBoxes[car.ti]), db = rr - rb;
            // ---- 時間 ----
            double pt = Double.isNaN(s.pitT) ? 0 : s.pitT;
            if (pt > 0) {
                if (stopT <= 0 || pt < stopT - .5) { // 剛停下：計時賽從車位出發時已經算換好，不演
                    service = !s.pitDone;
                    oldC = on(s.tyComp);
                }
                // 物理每秒 120 步、畫面不一定：自己走時間，再慢慢對回物理的秒數，每一格前進的量才會一樣
                double er = pt - stopT;
                stopT = stopT <= 0 || Math.abs(er) > .12 ? pt : stopT + Math.max(0, dt + er * Math.min(1, dt * 8));
                goneT = service ? 0 : 9;
            } else if (s.pitDone && Math.abs(db) <= 8) { // 換好了，正在開走（重播直接跳到這裡時，用車位的位置）
                if (stopT < SERVICE && (stopT <= 0 || service)) {
                    boolean late = stopT < SERVICE - .15;
                    service = true;
                    stopT = SERVICE;
                    if (late) {
                        fs = rb - .4;
                        fd = T.pitSide * T.pitMid;
                        fh = 0;
                        goneT = Math.max(goneT, .7);
                    }
                }
                goneT += dt;
            } else if (stopT > 0 && stopT < SERVICE || db < -8) { // 還沒換好就開走，或還沒到
                stopT = goneT = 0;
            } else if (stopT > 0 || db > 8) goneT += dt;
            double t = service ? stopT : 0, out = goneT > 0 && service ? seg(goneT, 0, .7) : 0;
            if (dt > 0) slow += ((lastV - s.v) / dt - slow) * Math.min(1, dt * 8);
            lastV = s.v;
            // ---- 原點：等車時站定在車會停的地方；車停好後對準車子（通常差不到半公尺） ----
            double st = car.me ? STOP : STOP_AI, ts = rb - st, td = T.pitSide * T.pitMid, th = 0;
            if (pt > 0) {
                T.at(s.s, s.d, at);
                ts = rr;
                td = s.d;
                th = ang(car.rh - at.h);
            } else if (stopT > 0) {
                ts = fs;
                td = fd;
                th = fh;
            } else if (s.ap != 1 && s.v < 5 && slow > 2 && Math.abs(db) < 8) { // 自己開進來、明顯會停偏：照煞車的力道算停在哪裡，提早跨步過去；差一點點就不動
                double e = Math.max(-6, Math.min(6, db + s.v * s.v / (2 * slow))) + st;
                if (Math.abs(e) > 1) ts += e;
            }
            boolean cut = Double.isNaN(fs) || Math.abs(ts - fs) > 13 || dt <= 0 && snap;
            double lag = pt > 0 ? .12 : .3, os = fs, od = fd;
            fs = follow(fp, fv, 0, ts, lag, dt, cut);
            fd = follow(fp, fv, 1, td, lag, dt, cut);
            fh = follow(fp, fv, 2, th, lag, dt, cut);
            if (!cut) for (Man m : men) for (Foot f : m.ft) { // 原點動了，踩著的腳留在原地，離太遠才跨步
                f.x -= fd - od;
                f.fx -= fd - od;
                f.z -= fs - os;
                f.fz -= fs - os;
            }
            // ---- 車：頂起、拆下的輪子 ----
            double up = ease(t, UP0, UP1) - ease(t, DOWN0, DOWN1), lift = LIFT * up;
            if (lift > 0) car.model.group.getPosition().setY(car.ry + lift);
            boolean open = t > PULL && t < SERVICE;
            car.model.wheelsOff(open);
            // ---- 離鏡頭太遠、整組在鏡頭後面：不畫 ----
            T.at(T.pitA + fs, fd, at);
            Three.Vec3 cam = Gfx.camera.getPosition();
            double dx = at.x - cam.getX(), dz = at.z - cam.getZ();
            boolean see = dx * dx + dz * dz < 190 * 190;
            if (see != shown) {
                root.setVisible(shown = see);
                snap |= see;
            }
            if (!see) return;
            frame.getPosition().set(at.x, at.y + APRON, at.z);
            frame.getRotation().set(-Math.atan(T.gr[at.i]), at.h + fh, 0, "YXZ");
            frame.updateMatrixWorld(true);
            Three.worldQuat(frame, q0);
            int nw = s.pitTyre >= 0 ? s.pitTyre : on(s.tyComp);
            if (stopT < SERVICE && propN != nw && nw >= 0) comp(newM, propN = nw);
            if (stopT <= 0) oldC = on(s.tyComp);
            if (propO != oldC && oldC >= 0) comp(oldM, propO = oldC);
            lampMat.getColor().setHex(t > 2.06 && (s.pitDone || car.me) || out > 0 ? 0x2cff5e : 0xff2a1c);
            double now = Js.now() / 1000;
            // 停下來以前是負的：還要幾秒會停（用車速與距離估），人才能在車停之前就開始動
            double tau = t > 0 ? t + goneT : goneT > 0 ? 9 : -Math.max(s.v, Math.sqrt(9 * Math.abs(db))) / 4.5;
            // 估的時間跟實際停下的瞬間會差一點：時鐘照常走，慢慢對過去
            double off = tau - clock - dt;
            clock = snap || Math.abs(off) > .6 ? tau : clock + dt + off * Math.min(1, dt * 7);
            tau = clock;
            for (Man m : men) man(m, t, tau, out, db, lift, up, now, dt);
            for (int i = 0; i < 4; i++) {
                oldW[i].setVisible(open || service && stopT >= SERVICE);
                newW[i].setVisible(goneT <= 0 && stopT < SERVICE);
            }
            frame.updateMatrixWorld(true);
            for (Man m : men) m.body.update();
            for (Slots x : slots) Three.instFromParts(x.im, x.objs, x.locals);
            snap = false;
        }

        /** 輪子 o 放在 c，外側朝著面向 yaw 的人。 */
        private void place(Three.Obj3D o, double[] c, double yaw) {
            o.getPosition().set(c[0], c[1], c[2]);
            o.getRotation().setY(Math.atan2(Math.cos(yaw), -Math.sin(yaw)));
        }

        private void ahead(Man m, double d, double y, double[] o) {
            Human.set3(o, m.x + Math.sin(m.yaw) * d, y, m.z + Math.cos(m.yaw) * d);
        }

        private void man(Man m, double t, double tau, double out, double db, double lift, double up, double now, double dt) {
            Pose P = m.P;
            P.copy(Human.STAND);
            double sd = m.w % 2 == 0 ? 1 : -1, e = m.w < 2 ? 1 : -1;
            // ---- 這個人現在該在哪裡（工作的位置）----
            double px, pz, py, z0 = W[m.w][1], x0 = Math.abs(W[m.w][0]);
            double tb = t > 0 || tau > -9 ? tau + LEAD : tau;
            if (m.job == JACK) { // 前面的人先蹲在車頭會停的地方等；後面的人等車尾過去就跟進來
                double o = m.w == 0 ? ease(tb, 1.92, 2.75) : 1 - ease(tb, -.85, .24) + ease(tb, 2.02, 3.1);
                double jx = g * (m.w == 0 ? 1.15 : 1.2) * o, jz = m.w == 0 ? NOSE + .35 * o : TAIL - .7 * o, y = m.w == 0 ? g * .7 * (.35 + .65 * o) : Math.PI - g * .8 * (.45 + .55 * o);
                px = jx + Math.sin(y) * STAND_OFF;
                pz = jz + Math.cos(y) * STAND_OFF;
                py = y + Math.PI;
            } else if (m.job == GUN) {
                px = sd * (1.5 + .56 * out);
                pz = z0 + e * (.44 + .1 * out);
                py = Math.atan2(sd * 1.05 - px, z0 - pz);
            } else if (m.job == OFF) { // 輪子先順著輪軸拉出來，再繞一個弧放到旁邊；人先動
                double go = ease(tb, -.1, .42), b = ease(tb, PULL - .06, 1.22), w = ease(t, PULL, 1.24);
                px = sd * (arc(lerp(1.8, 1.46, go), 1.95, 2.2, b) + .15 * out);
                pz = z0 - e * arc(lerp(.64, .52, go), .5, 1.15, b);
                double wx = sd * arc(x0, 1.62, 1.72, w), wz = z0 - e * arc(0, .06, 1.15, w);
                Human.set3(oc[m.w], wx, arc(HUB + lift, HUB + lift + .1, .42, w), wz);
                py = Math.atan2(wx - px, wz - pz);
            } else { // 新輪子從側面繞進來，最後一段順著輪軸推上去
                double q = ease(tb, .76, 1.3), bk = Math.max(ease(tb, 1.4, 2.05), out), w = ease(t, .78, 1.34);
                px = sd * lerp(arc(2.5, 1.95, 1.46, q), 2.2, bk);
                pz = z0 - e * lerp(arc(.15, .5, .5, q), .34, bk);
                Human.set3(nc[m.w], sd * arc(2.5 - CARRY, 1.3, x0, w), arc(CARRY_Y, HUB + lift + .1, HUB + lift, w), z0 - e * arc(.15, 0, 0, w));
                py = lerp2(-sd * Math.PI / 2, Math.atan2(nc[m.w][0] - px, nc[m.w][2] - pz), q);
            }
            // ---- 從車庫走出來、走回去 ----
            double st = m.k * .37 % 1, back = seg(goneT, 1.6 + st * .7, 4.6 + st * .8), H = goneT > 0 ? back : t > 0 ? 0 : 1 - seg(db, -88 + 10 * st, -46 + 14 * st);
            double hx = m.k < 4 ? g * (home - .75) : g * (home + 1.2), hz = m.k < 4 ? -3.4 + m.k * 2.27 : -3.6 + (m.k - 4) * .8, hy = -g * Math.PI / 2;
            double tx = lerp(px, hx, H), tz = lerp(pz, hz, H);
            boolean jump = snap || Math.hypot(tx - m.x, tz - m.z) > 6;
            m.x = follow(m.s, m.sv, 0, tx, LEAD, dt, jump);
            m.z = follow(m.s, m.sv, 1, tz, LEAD, dt, jump);
            m.vx = m.sv[0];
            m.vz = m.sv[1];
            m.v = Math.hypot(m.vx, m.vz);
            double wk = H > 0 && H < 1 ? cl((m.v - .4) / .6) : 0, wy = H >= 1 ? hy : H > 0 ? py + ang(hy - py) * seg(H, .8, 1) : py;
            if (wk > 0) wy += ang(Math.atan2(m.vx, m.vz) - wy) * wk;
            m.yaw = follow(m.s, m.sv, 2, jump ? wy : m.yaw + ang(wy - m.yaw), t > 0 ? LEAD : .24, dt, jump);
            // ---- 手和手上的東西 ----
            double kneel = 0, b0 = .06, kL = 0, kR = 0, look = 0;
            if (m.job == JACK) {
                Three.Obj3D j = jacks[m.w];
                double al = lerp(.8, .42, up), s = Math.sin(m.yaw), c = Math.cos(m.yaw), jx = m.x + s * STAND_OFF, jz = m.z + c * STAND_OFF;
                j.getPosition().set(jx, 0, jz);
                j.getRotation().setY(m.yaw + Math.PI);
                levers[m.w].getRotation().setX(-al);
                pads[m.w].getPosition().set(0, .07 + lift, 0);
                double r = PIVZ + LEVER * Math.cos(al), y = PIVY + LEVER * Math.sin(al);
                double[] ax = {c, 0, -s};
                for (int i = -1; i <= 1; i += 2) {
                    Grasp h = i > 0 ? m.gL : m.gR;
                    ax[0] = -i * c;
                    ax[2] = i * s;
                    h.bar(jx - s * r + c * .165 * i, y, jz - c * r - s * .165 * i, ax, .017, s * .5, -1, c * .5, .95);
                }
                kL = kR = 1;
                b0 = .33 + .54 * (ease(t, UP0 - .11, UP1 - .09) - ease(t, DOWN0 - .06, DOWN1 - .03));
            } else if (m.job == GUN) {
                kneel = 1 - Math.max(H > 0 ? 1 : 0, seg(out, .3, 1));
                if (!jump) kneel = m.bend + Math.max(-dt * 3, Math.min(dt * 3, kneel - m.bend));
                m.bend = kneel;
                kneel = kneel * kneel * (3 - 2 * kneel);
                // 槍離螺帽多近：等車時先瞄著，停下來頂上去，換輪子時收回身邊，再頂一次
                double on = ease(tau, -.12, .2) - ease(tau, .44, .74) + ease(tau, 1.12, 1.42) - ease(tau, 1.72, 2.1);
                double at = .36 + .64 * ease(tau, -.12, .2) - .82 * ease(tau, .44, .74) + .82 * ease(tau, 1.12, 1.42) - ease(tau, 1.72, 2.3), near = kneel * (1 - out);
                double ok = ease(tau, 1.84, 2.4) * (1 - ease(goneT, .7, 1.5));
                Three.Obj3D o = guns[m.w];
                double gy = -sd * Math.PI / 2, sh = on > .95 ? Math.sin(now * 95) * .003 : 0, k = near * at, yw = m.yaw + ang(gy - m.yaw) * k;
                double s = Math.sin(m.yaw), c = Math.cos(m.yaw), low = lerp(.98, .6, kneel);
                double ux = m.x + s * .5 - c * .06 * sd * e, uz = m.z + c * .5 + s * .06 * sd * e;
                double vx = sd * (x0 + .165 + .22 * (1 - on) + sh), pch = lerp(.25, 0, k);
                double qx = lerp(ux, vx, k), qy = lerp(low, HUB + lift, k), qz = lerp(uz, z0, k);
                o.getPosition().set(qx, qy, qz);
                // 拿槍的手在離輪子遠的那一側，另一隻手扶著槍身上面；左右兩邊的人對稱。槍靠在螺帽上時握把斜向自己這邊
                double h = sd * e, ro = h * .75 * k, cr = Math.cos(ro), sr = Math.sin(ro);
                o.getRotation().set(pch, yw, ro, "YXZ");
                double fx = Math.sin(yw) * Math.cos(pch), fy = -Math.sin(pch), fz = Math.cos(yw) * Math.cos(pch), lx2 = Math.cos(yw), lz2 = -Math.sin(yw);
                double ax = Math.sin(yw) * Math.sin(pch), ay = Math.cos(pch), az = Math.cos(yw) * Math.sin(pch);
                double[] uax = {ax * cr - lx2 * sr, ay * cr, az * cr - lz2 * sr};
                Grasp hold = h > 0 ? m.gR : m.gL, help = h > 0 ? m.gL : m.gR;
                hold.bar(qx - fx * .235 - uax[0] * .11, qy - fy * .235 - uax[1] * .11, qz - fz * .235 - uax[2] * .11, uax, .02, fx, fy, fz, .9);
                double si = h * (.8 - 1.2 * k), nl = Math.hypot(si, .8), sx = (lx2 * si + ax * .8) / nl, sy = ay * .8 / nl, sz = (lz2 * si + az * .8) / nl;
                help.palm(qx - fx * .17 + sx * .054, qy - fy * .17 + sy * .054, qz - fz * .17 + sz * .054, fx - lx2 * .5 * h, fy, fz - lz2 * .5 * h, -sx, -sy, -sz, .5);
                kL = kR = 1;
                if (ok > 0) { // 換好了：空著的手舉高
                    Grasp r = h > 0 ? tl : tr;
                    r.palm(m.x + h * c * .3 + s * .24, lerp(1.86, 1.42, kneel), m.z - h * s * .3 + c * .24, 0, 1, 0, s, 0, c, -.1);
                    help.mix(r, ok);
                    double ar = .16 * Math.sin(Math.PI * ok); // 從身體前面繞上去，手不會貼著肩膀過
                    help.wrist[0] += s * ar;
                    help.wrist[2] += c * ar;
                    help.at[0] += s * ar;
                    help.at[2] += c * ar;
                }
                P.hp = lerp(.1, .22, kneel);
                // 彎腰比手早一點開始；換輪子時留在低的位置，不必整個人起來再趴下去
                b0 = .06 + kneel * (.44 + .84 * ease(tau, -.32, .08) - .4 * ease(tau, .46, .82) + .36 * ease(tau, .96, 1.32) - 1.1 * ease(tau, 1.72, 2.3));
                look = 1 - ok;
                if (hose[m.w] != null) hose(m.w, qx - fx * .235 - uax[0] * .2, qy - fy * .235 - uax[1] * .2, qz - fz * .235 - uax[2] * .2, m.x + sd * .25 + g * .2 * H, m.z + e * .75);
            } else {
                boolean offJob = m.job == OFF;
                double[] c = offJob ? oc[m.w] : nc[m.w];
                double side, hold, wyaw;
                if (offJob) { // 放到旁邊以後輪子跟著人
                    hold = ease(tau, -.05, .46);
                    side = ease(t, .7, 1.3);
                    ahead(m, .5, lerp(.42, CARRY_Y, ease(goneT, .8, 1.8)), b3);
                    Human.lerp3(c, c, b3, H > 0 ? 1 : ease(t, 1.1, 1.6));
                    wyaw = lerp2(-sd * Math.PI / 2, m.yaw, side);
                } else { // 等車時抱在身前
                    hold = goneT > 0 && t <= 0 ? 0 : 1 - ease(tau, 1.32, 1.72);
                    side = 1 - ease(t, .76, 1.2);
                    ahead(m, CARRY, CARRY_Y, b3);
                    Human.lerp3(c, b3, c, ease(t, .7, .98));
                    wyaw = lerp2(m.yaw, -sd * Math.PI / 2, ease(t, .7, 1.05));
                }
                place(offJob ? oldW[m.w] : newW[m.w], c, wyaw);
                // 站在輪子哪一邊：靠自己這邊的手扶側面，另一隻手扶上緣；搬著走時兩手扶左右
                double near = lerp(.12, -.1, side), top = lerp(1.62, Math.PI + .1, side);
                boolean left = sd * e < 0;
                tyre(m.gL, c, wyaw, left ? near : Math.PI - top);
                tyre(m.gR, c, wyaw, left ? top : Math.PI - near);
                kL = kR = hold;
                b0 = offJob ? .05 + (1 - H) * (.25 + ease(tau, -.24, .32) + .07 * ease(t, .8, 1.1)) * (1 - ease(goneT, .6, 1.7)) : goneT > 0 && t <= 0 ? .05 : .05 + .51 * (1 - ease(tau, 1.2, 1.8)) + .7 * (ease(tau, .72, 1.16) - ease(tau, 1.2, 1.76));
                if (hold < 1) { // 手離開輪子時在身體前面準備
                    double rd = offJob ? lerp(.5, .12, H) : .12;
                    Human.set3(P.L, .27, .84 + .12 * rd, .04 + .5 * rd);
                    Human.set3(P.R, -.27, .84 + .12 * rd, .04 + .5 * rd);
                }
                look = 1 - hold;
                P.hp = .1 + .15 * hold;
            }
            m.kL = kL;
            m.kR = kR;
            // 等車時頭跟著開過來的車轉
            double hyaw = 0;
            if (t <= 0 && goneT <= 0 && wk <= 0 && H < .3) {
                hyaw = Math.max(-1.15, Math.min(1.15, ang(Math.atan2(-m.x, Math.min(db, 0) + 1 - m.z) - m.yaw))) * (m.job == GUN ? .8 : 1);
                P.hp *= .3;
            } else if (goneT > .5 && H < .2) hyaw = Math.max(-1.1, Math.min(1.1, ang(Math.atan2(-m.x, 30 - m.z) - m.yaw))) * look;
            m.hy += (hyaw - m.hy) * (jump ? 1 : Math.min(1, dt * 7));
            P.hy = m.hy * .75;
            P.twist = m.hy * .22 * (1 - Math.max(kL, kR));
            finish(m, b0, kneel, now, dt, jump);
        }

        private double lerp2(double a, double b, double k) {
            return a + ang(b - a) * k;
        }

        /** 管子：從握把底下垂到地上，再沿著地面到 (x, z)。 */
        private void hose(int i, double x, double y, double z, double ex, double ez) {
            double ox = x, oy = y, oz = z;
            for (int k = 1; k <= HOSE; k++) {
                double u = (double) k / HOSE, v = 1 - u, a = v * v * v, b = 3 * v * v * u, c = 3 * v * u * u, d = u * u * u;
                double nx = a * x + b * x + c * ex + d * ex, ny = a * y + b * (y - Math.min(.45, y * .8)) + (c + d) * .015, nz = a * z + b * z + c * lerp(z, ez, .4) + d * ez;
                Three.Obj3D o = hose[i][k - 1];
                double dx = nx - ox, dy = ny - oy, dz = nz - oz, l = Math.max(1e-4, Math.sqrt(dx * dx + dy * dy + dz * dz));
                Human.Ik.fromDown(dx / l, dy / l, dz / l, q1);
                o.getQuaternion().set(q1[0], q1[1], q1[2], q1[3]);
                o.getPosition().set((nx + ox) / 2, (ny + oy) / 2, (nz + oz) / 2);
                o.getScale().set(1, l * 1.04, 1);
                ox = nx;
                oy = ny;
                oz = nz;
            }
        }

        private void local(Man m, double[] p, double[] o) {
            double c = Math.cos(m.yaw), s = Math.sin(m.yaw), dx = p[0] - m.x, dz = p[2] - m.z;
            Human.set3(o, dx * c - dz * s, p[1], dx * s + dz * c);
        }

        /** 身體彎到這個程度時，肩膀到手腕最遠超過手臂多少。 */
        private double over(double[] L, double[] R0, double kL, double kR, double h, double lean) {
            double y = h + .05 + Human.SHY * Math.cos(lean), z = Human.SHY * Math.sin(lean), r = -1;
            if (kL > .02) r = Math.max(r, Math.sqrt(sq(L[0] - Human.SHX) + sq(L[1] - y) + sq(L[2] - z)) - REACH);
            if (kR > .02) r = Math.max(r, Math.sqrt(sq(R0[0] + Human.SHX) + sq(R0[1] - y) + sq(R0[2] - z)) - REACH);
            return r;
        }

        private double sq(double v) {
            return v * v;
        }

        private double hip(double b, double kneel) {
            return lerp(.95 - .3 * Math.max(0, b - .08), .53, kneel);
        }

        private double lean(double b, double kneel) {
            return lerp(.03 + .62 * b, .06 + .62 * b, kneel);
        }

        private final double[] wl = new double[3], wr = new double[3];

        /** 彎腰到手搆得到的程度，套用骨架、手臂、腳。 */
        private void finish(Man m, double b0, double kneel, double now, double dt, boolean jump) {
            Pose P = m.P;
            local(m, m.gL.wrist, wl);
            local(m, m.gR.wrist, wr);
            double b = b0, o = over(wl, wr, m.kL, m.kR, hip(b, kneel), lean(b, kneel)), best = b, bo = o;
            for (int i = 0; i < 24 && o > 0 && b < 1.5; i++) {
                double p = o;
                b += .06;
                o = over(wl, wr, m.kL, m.kR, hip(b, kneel), lean(b, kneel));
                if (o <= 0) {
                    best = b - .06 * -o / (p - o);
                    bo = 0;
                } else if (o < bo) {
                    bo = o;
                    best = b;
                }
            }
            double k = Math.max(m.kL, m.kR);
            b = follow(m.s, m.sv, 3, b0 + (best - b0) * k, .1, dt, jump);
            P.h = hip(b, kneel);
            P.lean = lean(b, kneel);
            P.hp -= .28 * P.lean * (1 - .4 * k);
            Human.set3(P.Lp, 1, -.7, -.35);
            Human.set3(P.Rp, -1, -.7, -.35);
            Human.lerp3(P.L, P.L, wl, m.kL);
            Human.lerp3(P.R, P.R, wr, m.kR);
            double sw = m.k * .5 + now * 1.8, br = Math.sin(sw), wk = cl(m.v / 1.4) * (1 - k);
            if (wk > 0) { // 空手走路時手臂擺動
                double ph = Math.sin(Math.atan2(m.ft[1].z - m.ft[0].z, .3) * 1.4) * Math.cos(m.yaw) + Math.sin(Math.atan2(m.ft[1].x - m.ft[0].x, .3) * 1.4) * Math.sin(m.yaw);
                P.L[2] += .2 * ph * wk;
                P.R[2] -= .2 * ph * wk;
            }
            // ---- 腳 ----
            double c = Math.cos(m.yaw), s = Math.sin(m.yaw), wd = .125 + .06 * cl(b);
            for (int i = 0; i < 2; i++) {
                double sg = i == 0 ? 1 : -1, fz = lerp(i == 0 ? .05 + .1 * b : -.04 - .1 * b, i == 0 ? .42 : -.33, kneel), fx = sg * lerp(wd, i == 0 ? .16 : .1, kneel);
                double tx = m.x + fx * c + fz * s, tz = m.z - fx * s + fz * c, ty = m.yaw + sg * lerp(.12, .05, kneel);
                Foot F = m.ft[i], O = m.ft[1 - i];
                if (jump) {
                    F.x = tx;
                    F.z = tz;
                    F.yaw = ty;
                    F.u = 1;
                } else if (F.u < 1) {
                    F.u = Math.min(1, F.u + dt / F.dur);
                    double u = F.u * F.u * (3 - 2 * F.u), ld = F.dur * .55;
                    F.x = lerp(F.fx, tx + m.vx * ld, u);
                    F.z = lerp(F.fz, tz + m.vz * ld, u);
                    F.yaw = F.fyaw + ang(ty - F.fyaw) * u;
                } else {
                    double er = Math.hypot(tx - F.x, tz - F.z) + .25 * Math.abs(ang(ty - F.yaw)), eo = O.u < 1 ? 0 : Math.hypot(tx - F.x, tz - F.z);
                    if (er > .09 && (O.u >= 1 || O.u > .8) && (i == 0 || O.u < 1 || eo >= 0) && er >= m.ft[1 - i].dur * 0) {
                        F.u = 0;
                        F.fx = F.x;
                        F.fz = F.z;
                        F.fyaw = F.yaw;
                        F.dur = Math.max(.15, .3 - .07 * m.v);
                    }
                }
                F.f[1] = .015 + (F.u < 1 ? Math.sin(Math.PI * F.u) * (.05 + .05 * cl(m.v)) : 0);
                F.f[3] = i == 1 ? 1.15 * kneel : 0;
                if (F.u < 1 && m.v > .6) F.f[3] = Math.max(F.f[3], .5 * Math.sin(Math.PI * Math.min(1, F.u * 1.6)) * cl(m.v / 2));
                double dx = F.x - m.x, dz = F.z - m.z;
                F.f[0] = dx * c - dz * s;
                F.f[2] = dx * s + dz * c;
                F.f[4] = ang(F.yaw - m.yaw);
            }
            for (int i = 0; i < 2; i++) {
                double[] F = m.ft[i].f;
                double dx = F[0] - (i == 0 ? .1 : -.1), ay = F[1] + .095 + .08 * Math.sin(F[3]);
                P.h = Math.min(P.h, ay + Math.sqrt(Math.max(.01, .868 * .868 - dx * dx - F[2] * F[2])));
            }
            P.h = follow(m.s, m.sv, 4, P.h, .06, dt, jump);
            ik.apply(m.rig, m.x, 0, m.z, m.yaw, P, br);
            hand(m.gL, m.rig.elL, m.rig.hdL, m.kL);
            hand(m.gR, m.rig.elR, m.rig.hdR, m.kR);
            ik.legs(m.rig, P.h + .004 * br, m.ft[0].f, m.ft[1].f);
            m.body.gripL = lerp(.3, m.gL.curl, m.kL);
            m.body.gripR = lerp(.3, m.gR.curl, m.kR);
        }

        /** 手轉到握法的方向（握法是整組人的座標，先轉成世界座標）。 */
        private void hand(Grasp h, Three.Obj3D el, Three.Obj3D hd, double k) {
            if (k <= 0) {
                hd.getQuaternion().set(0, 0, 0, 1);
                return;
            }
            Grasp.mul(q0, h.q, q1);
            System.arraycopy(q1, 0, h.q, 0, 4);
            h.turn(el, hd, k);
        }
    }

    // ================= 車位前站著的人 =================
    /** 站著等的兩種姿勢（別的車位前用）：每種 {衣服, 頸手鞋, 頭盔, 色帶}，已經是固定的網格。 */
    static Three.Geometry[][] standing() {
        Three.Geometry[][] o = new Three.Geometry[2][];
        for (int k = 0; k < 2; k++) {
            Rig r = new Rig();
            Pose p = new Pose().copy(Human.STAND);
            if (k == 0) { // 雙手交握在身前
                Human.set3(p.L, .05, .95, .2);
                Human.set3(p.R, -.05, .97, .22);
                Human.set3(p.Lp, 1, -.5, -.6);
                Human.set3(p.Rp, -1, -.5, -.6);
                p.hy = .25;
            } else { // 一手扶腰
                Human.set3(p.L, .215, 1.02, .05);
                Human.set3(p.Lp, 1, 0, -.5);
                Human.set3(p.R, -.25, .85, .06);
                p.pel = .1;
                p.hy = -.3;
            }
            ik.apply(r, 0, 0, 0, 0, p, 0);
            Three.Geometry h = Body.make("helmet", 0), c = Body.make("crest", 0);
            for (Three.Geometry x : new Three.Geometry[] {h, c}) {
                Three.Obj3D m = Three.obj3d();
                Part q = Human.HELM.get(0);
                Three.partMatrix(m, r.head, q.px, q.py, q.pz, q.rx, q.sx, q.sy, q.sz);
                x.applyMatrix4(m.getMatrix());
            }
            o[k] = new Three.Geometry[] {Figure.bake(r, "suit", People.FAR, "suit", 0, .3), Figure.bake(r, "skin", People.FAR, "neck,hands,shoes", 0, .3), h, c};
        }
        return o;
    }
}
