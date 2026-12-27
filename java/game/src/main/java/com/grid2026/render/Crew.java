package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.People;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.render.Human.Part;
import com.grid2026.render.Human.Pose;
import com.grid2026.render.Human.Rig;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 車庫裡車子旁邊的維修人員（原 js/crew.js）：八個人（低畫質四個），穿所選車隊的隊服——上衣與頭盔／帽子是
 * 車隊色、肩膀與色條是第二色、深色褲子與手套。身體是 {@link Figure}（每人兩次繪製），頭盔與帽子在 {@link Body}，每一種一個 InstancedMesh，
 * 每個實例自己的顏色。每個人有一副小骨架：腿與軀幹用角度，手臂用雙骨 IK 伸到手的目標，所以手一直放在輪胎毯、
 * 千斤頂、筆電、鍵盤、平板或前翼上。
 *
 * <p>所有工作位置都在車子穿過車庫的路線外（|x| > 1.05）；碰到車的兩個人在車動時把手收回來。每個人像一個小代理人
 * 在車庫的時鐘上移動：速度慢慢加上去（2 m/s²）、慢慢減下來（1.6 m/s²，剛好停在自己的位置），腳步跟著實際走的距離，
 * 身體轉向是一個彈簧，停下來時上半身晃一下。開場：大家站在後面，燈亮了才走到位置。換車隊：四個輪胎手站起來、
 * 兩台車交換時退到兩邊，新車停好再走回去蹲下；千斤頂手、技師和工程師不動（工程師桌那位一開始就坐著）。
 * 低畫質：全部直接擺好（不走路），車動時只把手收回。閒置時（中／高、允許動畫）：呼吸、偶爾轉頭看看，一個人在擦前翼。
 * 每格不配置新物件。高畫質時人和他們拿的東西會投影。骨架、姿勢、身體零件與手臂 IK 在 {@link Human}（3.7 起與頒獎典禮共用）。
 */
final class Crew {
    private static final double VMAX = 1.25, ACC = 2.0, DEC = 1.6, STRIDE = 0.72; // 走路：最高速度、加速／減速（m/s²）、每步幾公尺
    private static final double KNEEL = 0.4, RISE = 0.3, ASIDE = 2.5; // 工作姿勢進出（秒）；輪胎手退到 |x| = 2.5 m
    /** 備胎躺著時的高度；維修人員手套的顏色。 */
    private static final double SPARE_H = 0.38;
    static final String GLOVE = "#6c7379";
    private static final String[] SKIN = {"#e6bf9f", "#c08b68", "#8b5b3d", "#f0d0b5", "#a8714f", "#6c4430", "#d8a885", "#b6805f"};

    /** 圓角的單位方塊（超橢圓體，±0.5）：耳機的零件用它，近看不會是硬邊的方塊。 */
    static Three.Geometry soft(int lat, int lon, double e) {
        int n = (lat + 1) * (lon + 1);
        float[] p = new float[n * 3], nr = new float[n * 3], uv = new float[n * 2];
        int[] ix = new int[lat * lon * 6];
        int k = 0, q = 0;
        for (int i = 0; i <= lat; i++) {
            double a = -Math.PI / 2 + Math.PI * i / lat, ca = Math.cos(a), sa = Math.sin(a);
            for (int j = 0; j <= lon; j++) {
                double b = 2 * Math.PI * j / lon, cb = Math.cos(b), sb = Math.sin(b);
                p[k * 3] = (float) (0.5 * pw(ca, e) * pw(cb, e));
                p[k * 3 + 1] = (float) (0.5 * pw(sa, e));
                p[k * 3 + 2] = (float) (0.5 * pw(ca, e) * pw(sb, e));
                double nx = pw(ca, 2 - e) * pw(cb, 2 - e), ny = pw(sa, 2 - e), nz = pw(ca, 2 - e) * pw(sb, 2 - e), l = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1e-9) {
                    ny = 1;
                    l = 1;
                }
                nr[k * 3] = (float) (nx / l);
                nr[k * 3 + 1] = (float) (ny / l);
                nr[k * 3 + 2] = (float) (nz / l);
                uv[k * 2] = (float) j / lon;
                uv[k * 2 + 1] = (float) i / lat;
                k++;
                if (i < lat && j < lon) {
                    int A = i * (lon + 1) + j, B = A + lon + 1;
                    ix[q++] = A;
                    ix[q++] = B;
                    ix[q++] = A + 1;
                    ix[q++] = B;
                    ix[q++] = B + 1;
                    ix[q++] = A + 1;
                }
            }
        }
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(p, p.length, 3));
        g.setAttribute("normal", Three.attrCopy(nr, nr.length, 3));
        g.setAttribute("uv", Three.attrCopy(uv, uv.length, 2));
        float[] c = new float[n * 3];
        java.util.Arrays.fill(c, 1);
        g.setAttribute("color", Three.attrCopy(c, c.length, 3));
        Three.index(g, ix, ix.length);
        return g;
    }

    private static double pw(double v, double e) {
        return v == 0 ? 0 : Math.signum(v) * Math.pow(Math.abs(v), e);
    }

    /** 一個人的工作位置與設定（車庫公尺；車頭 +z）；yaw：面向（0 = +z）。 */
    private static final class Def {
        String k, pose, hat = "helm";
        double x, z, yaw;
        double[] face, from, wheel, spare, cart;
        boolean low, wipe, phones, fixed, bench;
        int skin;
    }

    private static final Def[] DEF;

    private static Def def(String k, String pose, double x, double z, double yaw, String hat, boolean low, double fx, double fz, int skin) {
        Def d = new Def();
        d.k = k;
        d.pose = pose;
        d.x = x;
        d.z = z;
        d.yaw = yaw;
        d.hat = hat;
        d.low = low;
        d.from = new double[] {fx, fz};
        d.skin = skin;
        return d;
    }

    static {
        List<Def> l = new ArrayList<>();
        // 輪胎手蹲在每個輪胎的外側角落（前輪在前面、後輪在後面），車身側面看得到；手放在輪胎毯和翼端，或旁邊一顆包著毯子的備胎上
        Def d = def("fr", "kneel", 1.46, 2.2, -2.13, "helm", true, 3.8, 3.4, 0);
        d.wheel = new double[] {0.8, 0.36, 1.75};
        l.add(d);
        d = def("fl", "kneel", -1.52, 2.42, Math.PI / 2, "helm", false, -3.8, 3.4, 3);
        d.wheel = new double[] {-0.8, 0.36, 1.75};
        d.wipe = true;
        l.add(d);
        d = def("rr", "kneel", 1.5, -2.16, -Math.PI / 2, "helm", false, 3.9, -1.2, 5);
        d.wheel = new double[] {0.76, 0.36, -1.65};
        d.spare = new double[] {1.66, -2.86};
        l.add(d);
        d = def("rl", "kneel", -1.5, -2.16, Math.PI / 2, "helm", true, -3.9, -1.2, 1);
        d.wheel = new double[] {-0.76, 0.36, -1.65};
        d.spare = new double[] {-1.66, -2.86};
        l.add(d);
        // 前千斤頂手：在車鼻旁邊（從前面看得到）；千斤頂的托架橫在車鼻前
        d = def("jack", "jack", -1.05, 3.55, 0, "helm", true, -3.0, 5.8, 4);
        d.face = new double[] {-0.08, 2.84};
        l.add(d);
        // 左邊工作台筆電前的技師、後面拿平板戴耳機的比賽工程師、坐在工程師桌的數據工程師
        d = def("tech", "laptop", -10.05, 6.3, -Math.PI / 2, "cap", false, -7.4, 4.2, 2);
        d.cart = new double[] {-10.52, 6.3};
        d.bench = true;
        l.add(d);
        d = def("eng", "tablet", -3.4, -10.4, 0, "cap", true, -3.0, -7.6, 7);
        d.face = new double[] {0, -2};
        d.phones = true;
        l.add(d);
        d = def("desk", "seat", -9.85, -7.0, -Math.PI / 2, "cap", false, -9.85, -7.0, 6);
        d.phones = true;
        d.fixed = true;
        l.add(d);
        for (Def x : l) if (x.face != null) x.yaw = Math.atan2(x.face[0] - x.x, x.face[1] - x.z);
        DEF = l.toArray(new Def[0]);
    }

    /** 世界座標的點 → 這個人自己的座標（x = 他的左邊、z = 前方）。 */
    private static double[] localInto(Def d, double x, double y, double z, double[] o) {
        double c = Math.cos(d.yaw), s = Math.sin(d.yaw), dx = x - d.x, dz = z - d.z;
        o[0] = dx * c - dz * s;
        o[1] = y;
        o[2] = dx * s + dz * c;
        return o;
    }

    private static double[] world(Def d, double x, double y, double z) {
        double c = Math.cos(d.yaw), s = Math.sin(d.yaw);
        return new double[] {d.x + x * c + z * s, y, d.z - x * s + z * c};
    }

    private static void legKneel(Pose p) {
        p.h = 0.565;
        p.lean = 0.48;
        p.lh = -1.5;
        p.lk = 1.5;
        p.la = 0;
        p.rh = 0;
        p.rk = 1.52;
        p.ra = -0.75;
        p.lz = 0.14;
        p.rz = 0.04;
        Human.set3(p.Lp, 1, -0.8, -0.2);
        Human.set3(p.Rp, -1, -0.8, -0.2);
    }

    /** 手貼在胎面（輪胎毯）上，角度 th 從這個人的左邊（0）經過上面到右邊（π），手指朝車子裡面。 */
    private static void onTyre(Def d, Grasp g, double th) {
        double[] c = d.wheel;
        double sd = Math.signum(c[0]), lz = sd, r = BLANKET + 0.004, cs = Math.cos(th), sn = Math.sin(th);
        g.palm(c[0] + sd * 0.05, c[1] + sn * r, c[2] + lz * cs * r, -sd, 0, 0, 0, -sn, -lz * cs, 0.2);
    }

    /** 自己座標裡的點與方向 → 握法（世界座標）。 */
    private static void at(Def d, Grasp g, double x, double y, double z, double fx, double fy, double fz, double nx, double ny, double nz, double curl) {
        double c = Math.cos(d.yaw), s = Math.sin(d.yaw);
        double[] p = world(d, x, y, z);
        g.palm(p[0], p[1], p[2], fx * c + fz * s, fy, fz * c - fx * s, nx * c + nz * s, ny, nz * c - nx * s, curl);
    }

    /** 擦前翼端板的那隻手：a 是繞圈的角度。 */
    private static void wipe(Grasp g, double a) {
        g.palm(-0.99 - 0.012 * Math.sin(a), 0.33 + 0.05 * Math.sin(a), 2.5 + 0.1 * Math.cos(a), 0.55, 0.65, -0.5, 1, -0.25, 0, 0.05);
    }

    /** 輪胎毯的半徑（{@link GarageSet#carDress}）。 */
    private static final double BLANKET = 0.382;

    /** 工作姿勢與「準備」姿勢（車在動時輪胎手把手收回來）；工作時兩手的握法放進 gL、gR。 */
    private static Pose[] poses(Def d, Grasp gL, Grasp gR) {
        Pose P = work(d, gL, gR), Q = P;
        localInto(d, gL.wrist[0], gL.wrist[1], gL.wrist[2], P.L);
        localInto(d, gR.wrist[0], gR.wrist[1], gR.wrist[2], P.R);
        if ("kneel".equals(d.pose)) {
            // 彎腰到兩隻手都搆得到
            for (int i = 0; i < 40 && reach(P) > 0 && P.lean < 1.05; i++) P.lean += 0.02;
            P.hp = 0.34 - 0.3 * P.lean;
            Q = new Pose();
            legKneel(Q);
            Q.lean = 0.12;
            Q.hy = 0;
            Q.hp = 0.12;
            Human.set3(Q.L, 0.17, 0.6, 0.42);
            Human.set3(Q.R, -0.13, 0.62, 0.36);
        }
        return new Pose[] {P, Q};
    }

    /** 肩膀到手腕最遠超過手臂多少。 */
    private static double reach(Pose p) {
        double cs = Math.cos(p.side), sn = Math.sin(p.side), r = -1;
        for (int s = 1; s >= -1; s -= 2) {
            double[] h = s > 0 ? p.L : p.R;
            double x = s * Human.SHX * cs - Human.SHY * sn, u = s * Human.SHX * sn + Human.SHY * cs;
            double dx = h[0] - x, dy = h[1] - p.h - 0.05 - u * Math.cos(p.lean), dz = h[2] - u * Math.sin(p.lean);
            r = Math.max(r, Math.sqrt(dx * dx + dy * dy + dz * dz) - (Human.UP + Human.LO - 0.012));
        }
        return r;
    }

    private static Pose work(Def d, Grasp gL, Grasp gR) {
        Pose P = new Pose();
        switch (d.pose) {
            case "kneel":
                legKneel(P);
                P.lean = 0.1;
                P.hy = 0;
                if (d.wipe) {
                    wipe(gR, 0);
                    at(d, gL, 0.17, 0.605, 0.3, 0.1, -0.1, 1, 0, -1, 0, 0.3); // 左手放在膝蓋上
                } else if (d.spare != null) { // 一手扶著車上的輪胎，另一手按著旁邊的備胎
                    boolean l = d.x > 0;
                    P.side = l ? 0.34 : -0.34; // 往備胎那邊側身
                    onTyre(d, l ? gL : gR, l ? 1.15 : Math.PI - 1.15);
                    (l ? gR : gL).palm(d.spare[0] - Math.signum(d.x) * 0.04, SPARE_H + 0.004, d.spare[1] + 0.29, -Math.signum(d.x) * 0.25, 0, -1, 0, -1, 0, 0.12);
                } else { // 兩手扶著輪胎毯
                    onTyre(d, gR, 1.75);
                    onTyre(d, gL, 0.25);
                }
                break;
            case "jack":
                P.h = 0.87;
                P.lean = 0.46;
                P.hp = 0.18;
                P.lh = -0.62;
                P.lk = 0.78;
                P.la = -0.12;
                P.rh = 0.12;
                P.rk = 0.52;
                P.ra = -0.36;
                for (int s = -1; s <= 1; s += 2) {
                    double c = Math.cos(d.yaw), sn = Math.sin(d.yaw);
                    double[] p = world(d, s * 0.15, 0.72, 0.56);
                    (s > 0 ? gL : gR).bar(p[0], p[1], p[2], new double[] {-s * c, 0, s * sn}, 0.02, sn * 0.5, -1, c * 0.5, 0.95);
                }
                Human.set3(P.Lp, 1, -0.6, -0.3);
                Human.set3(P.Rp, -1, -0.6, -0.3);
                break;
            case "laptop": {
                double y = d.bench ? 1.11 : 1.0;
                P.lean = d.bench ? 0.24 : 0.14;
                P.hy = 0.05;
                P.hp = 0.5;
                double[] q = localInto(d, d.cart[0] + 0.06, 0, d.cart[1] - 0.05, new double[3]);
                at(d, gR, q[0] - 0.05, y - 0.03, q[2], 0.15, -0.12, 1, 0, -1, 0, 0.3); // 右手打字
                at(d, gL, q[0] + 0.3, y - 0.055, q[2] - 0.06, -0.3, -0.05, 1, 0, -1, 0, 0.15); // 左手按著桌面
                Human.set3(P.Lp, 1, -0.4, -0.6);
                Human.set3(P.Rp, -1, -0.4, -0.6);
                break;
            }
            case "seat": // 坐在桌前：大腿平放在椅子上、小腿往下伸到桌子底下，手在鍵盤和滑鼠上
                P.h = 0.55;
                P.lean = 0.1;
                P.hy = 0;
                P.hp = 0.12;
                P.lh = -1.42;
                P.lk = 1.36;
                P.la = 0.06;
                P.rh = -1.38;
                P.rk = 1.44;
                P.ra = 0.02;
                P.lz = 0.07;
                P.rz = 0.07;
                gL.palm(-10.17, 0.805, -6.93, -1, -0.08, -0.15, 0, -1, 0, 0.3);
                gR.palm(-10.18, 0.8, -7.31, -1, -0.05, 0, 0, -1, 0, 0.35);
                Human.set3(P.Lp, 1, -0.5, -0.4);
                Human.set3(P.Rp, -1, -0.5, -0.4);
                break;
            default:
                P.lean = 0.03;
                P.hy = 0;
                P.hp = 0.42;
                at(d, gL, 0.14, 1.09, 0.32, -0.25, 0.55, 0.8, -1, 0, 0.1, 0.45); // 兩手拿著平板的左右兩側
                at(d, gR, -0.14, 1.09, 0.32, 0.25, 0.55, 0.8, 1, 0, 0.1, 0.45);
                Human.set3(P.Lp, 1, -0.8, -0.3);
                Human.set3(P.Rp, -1, -0.8, -0.3);
        }
        return P;
    }

    private static final class Turn {
        double next, t0 = -9, from, to;
    }

    /** 一個人。 */
    private static final class Man {
        Def d;
        int i;
        Rig rig;
        Figure body;
        Pose work, ready;
        final Turn turn = new Turn();
        double sway, phase, x, z, yaw, yv, v, vPk, ph, stK = 1, swT = 9, swA, tx, tz, tyaw;
        boolean tSt = true, back, go = true;
        final Pose P = new Pose(), B = new Pose(), Wk = new Pose();
        final Grasp gL = new Grasp(true), gR = new Grasp(false);
        double cL, cR;
        Pose Wp;
    }

    /** 一個 InstancedMesh 的實例清單：第 k 個實例跟著哪個人的哪根骨頭、用哪個顏色。 */
    private static final class Slots {
        final List<Man> man = new ArrayList<>();
        final List<String> ck = new ArrayList<>();
        final JSObject objs = Js.arr(), locals = Js.arr();
        Three.Instanced im;
    }

    private final List<Man> list = new ArrayList<>();
    private final List<Three.Instanced> meshes = new ArrayList<>();
    private final List<Slots> slotList = new ArrayList<>();
    private boolean dirty = true, motion, motionSet;
    private double ready;
    private final Three.Color cShirt = Three.colorRGB(1, 1, 1), cAcc = Three.colorRGB(1, 1, 1), cPants = GarageRoom.col("#24282e"), cGlove = GarageRoom.col("#1b1e22"),
            cPhones = GarageRoom.col("#1f2328"), cHair = GarageRoom.col("#1d1612");
    private Three.Color[] palPants;

    private Three.Color colOf(String ck) {
        switch (ck) {
            case "shirt": return cShirt;
            case "acc": return cAcc;
            default: return cPhones;
        }
    }

    // ================= 建造 =================
    static Crew build(GarageRoom G) {
        if (!People.has()) return null; // 人物模型沒有載入：車庫裡沒有人，其他照常
        Crew C = new Crew();
        int lv = G.lv;
        // 方塊零件的顏色是每個實例自己的（白色材質）；有實例顏色的材質不跟沒有的網格共用（r128 每次切換都會重建著色器）
        Three.Material mKit = G.lam(Params.of().i("color", 0xffffff).b("vertexColors", true));
        Three.Material metal = G.lam(Params.of().o("color", GarageRoom.col("#7d858e"))), dark = G.lam(Params.of().o("color", GarageRoom.col("#202329"))),
                rub = G.lam(Params.of().o("color", GarageRoom.col("#111214")));
        Three.Material screen = G.own(Three.basic(Params.of().o("color", GarageRoom.col("#3d86b3")).get())), cloth = G.lam(Params.of().o("color", GarageRoom.col("#e4e7ea")));
        Three.Geometry box = G.own(Three.box(1, 1, 1)), soft = soft(8, 12, 0.5);
        Map<String, Slots> slots = new LinkedHashMap<>();
        Three.Obj3D group = Three.group();
        G.room.add(group);
        for (int i = 0; i < DEF.length; i++) {
            Def d = DEF[i];
            if (lv < 1 && !d.low) continue;
            Man m = new Man();
            m.d = d;
            m.i = i;
            m.rig = new Rig();
            Pose[] ps = poses(d, m.gL, m.gR);
            m.cL = m.gL.curl;
            m.cR = m.gR.curl;
            m.work = ps[0];
            m.ready = ps[1];
            m.turn.next = 2 + i * 1.37 % 5;
            m.phase = i * 1.7;
            m.x = m.tx = d.x;
            m.z = m.tz = d.z;
            m.yaw = m.tyaw = d.yaw;
            if (d.wipe) m.Wp = new Pose();
            group.add(m.rig.root);
            C.list.add(m);
            // 戴頭盔的人只有脖子、手和鞋子看得到；戴帽子的人有整張臉
            boolean helm = "helm".equals(d.hat);
            m.body = new Figure(m.rig, group, lv >= 2).dress("suit", People.LOW, lv, helm ? "neck,hands,shoes" : "neck,face,eyes,hands,shoes", d.skin, Params.of()
                    .o("base", C.cShirt).o("leg", C.cPants).o("acc", C.cAcc).o("dark", C.cGlove).o("skin", helm ? C.cGlove : GarageRoom.col(SKIN[d.skin])).o("hair", C.cHair).o("hand", helm ? GarageRoom.col(GLOVE) : GarageRoom.col(SKIN[d.skin])).get());
            for (JSObject o : m.body.owned()) G.own(o);
            List<Part> parts = new ArrayList<>(helm ? Human.HELM : Human.CAP);
            if (d.phones) parts.addAll(Human.PHONES);
            if ("kneel".equals(d.pose)) for (String kn : new String[] {"knL", "knR"}) parts.add(new Part(null, "phones", kn, 0, -0.015, 0.045, 0.115, 0.17, 0.075, 0)); // 護膝
            for (Part pt : parts) {
                String g = pt.shape == null ? "" : pt.shape;
                Slots s = slots.computeIfAbsent(g, k -> new Slots());
                s.man.add(m);
                s.ck.add("dome".equals(pt.key) || "cap".equals(pt.key) ? "shirt" : pt.key);
                Js.push(s.objs, m.rig.bone(pt.bone));
                Js.push(s.locals, Three.matrixTRS(pt.px, pt.py, pt.pz, pt.rx, 0, 0, pt.sx, pt.sy, pt.sz));
            }
            if ("tablet".equals(d.pose)) {
                Three.Obj3D tb = Three.group();
                tb.getPosition().set(0, 1.1, 0.33);
                tb.getRotation().setX(-0.95);
                m.rig.root.add(tb);
                Three.Mesh a = Three.mesh(box, dark);
                a.getScale().set(0.27, 0.012, 0.19);
                tb.add(a);
                Three.Mesh b = Three.mesh(box, screen);
                b.getScale().set(0.24, 0.004, 0.16);
                b.getPosition().setY(0.008);
                tb.add(b);
            }
            if (d.wipe) {
                Three.Mesh c = Three.mesh(soft, cloth); // 擦車布夾在手掌底下
                c.getScale().set(0.03, 0.17, 0.15);
                c.getPosition().set(Grasp.DEEP + 0.012, -Grasp.REACH - 0.02, 0.01);
                m.rig.hdR.add(c);
            }
        }
        for (Map.Entry<String, Slots> e : slots.entrySet()) {
            Slots s = e.getValue();
            Three.Instanced im = Three.instanced(G.own("".equals(e.getKey()) ? soft : Body.make(e.getKey(), Math.min(lv, 1))), mKit, s.man.size());
            im.setFrustumCulled(false);
            im.setCastShadow(lv >= 2);
            s.im = im;
            for (int k = 0; k < s.man.size(); k++)
                im.setColorAt(k, C.colOf(s.ck.get(k)));
            group.add(im);
            C.meshes.add(im);
            C.slotList.add(s);
            G.own(im);
        }
        C.kitColours();
        props(G, C, box, metal, dark, rub, screen);
        C.palPants = new Three.Color[Team.ALL.length];
        for (int i = 0; i < Team.ALL.length; i++)
            C.palPants[i] = GarageRoom.col(Team.ALL[i].base).multiplyScalar(0.22).add(GarageRoom.col("#15181c").multiplyScalar(0.8));
        C.snap();
        return C;
    }

    /**
     * 他們拿的東西：包著毯子的備胎、前千斤頂、筆電（放在推車或工作台上）；依材質合併，高畫質會投影。車隊色用車庫共用的
     * 車隊色／第二色材質，換車隊時一起變。
     */
    private static void props(GarageRoom G, Crew C, Three.Geometry box, Three.Material metal, Three.Material dark, Three.Material rub, Three.Material screen) {
        Three.Obj3D P = Three.group();
        G.room.add(P);
        Three.Material tm = G.team, am = G.accent;
        Three.Geometry cyl = G.own(Three.cylinder(1, 1, 1, 18)), cylLo = G.own(Three.cylinder(1, 1, 1, 10));
        // 包著毯子的備胎：邊緣是圓的，中間是輪圈的洞
        Three.Geometry spare = G.own(Three.lathe(new double[] {0.33, 0.01, 0.36, 0.022, 0.374, 0.05, 0.377, 0.19, 0.374, SPARE_H - 0.04, 0.36, SPARE_H - 0.012, 0.33, SPARE_H, 0.25, SPARE_H, 0.225, SPARE_H - 0.006, 0.21, 0.31}, 44)), band = G.own(Three.cylinderOpen(0.3785, 1, 44));
        for (Man m : C.list) {
            Def d = m.d;
            if (d.spare != null) {
                double x = d.spare[0], z = d.spare[1];
                put(P, spare, tm, x, 0, z, 1, 1, 1, 0, 0, 0);
                put(P, band, am, x, 0.19, z, 1, 0.05, 1, 0, 0, 0);
                put(P, cyl, rub, x, 0.17, z, 0.215, 0.3, 0.215, 0, 0, 0); // 輪圈的洞
            }
            if ("jack".equals(d.pose)) {
                double[] h = world(d, 0, 0.72, 0.56), c = {d.face[0], 0.1, d.face[1]};
                double dx = c[0] - h[0], dy = c[1] - h[1], dz = c[2] - h[2], L = Math.sqrt(dx * dx + dy * dy + dz * dz);
                Three.Mesh bar = put(P, box, metal, (h[0] + c[0]) / 2, (h[1] + c[1]) / 2, (h[2] + c[2]) / 2, 0.045, 0.045, L, 0, 0, 0);
                bar.lookAt(c[0], c[1], c[2]);
                Three.Mesh grip = put(P, box, rub, h[0], h[1], h[2], 0.4, 0.04, 0.04, 0, 0, 0);
                grip.getRotation().setY(d.yaw);
                put(P, box, tm, c[0], 0.1, c[2], 0.5, 0.07, 0.14, 0, 0, 0);
                put(P, box, am, c[0], 0.14, c[2], 0.44, 0.02, 0.1, 0, 0, 0);
                for (double a : new double[] {-0.2, 0.2}) put(P, cylLo, rub, c[0] + a, 0.05, c[2] + 0.09, 0.05, 0.05, 0.05, 0, 0, Math.PI / 2);
            }
            if (d.cart != null && d.bench) {
                double x = d.cart[0], z = d.cart[1], y = 0.11;
                put(P, box, dark, x + 0.02, 0.94 + y, z - 0.05, 0.26, 0.018, 0.36, 0, 0, 0);
                put(P, box, dark, x - 0.1, 1.05 + y, z - 0.05, 0.016, 0.23, 0.36, 0, 0, 0.3);
                put(P, box, screen, x - 0.09, 1.05 + y, z - 0.05, 0.006, 0.2, 0.33, 0, 0, 0.3);
            } else if (d.cart != null) {
                double x = d.cart[0], z = d.cart[1];
                put(P, box, dark, x, 0.5, z, 0.5, 0.8, 0.62, 0, 0, 0);
                put(P, box, metal, x, 0.915, z, 0.54, 0.03, 0.66, 0, 0, 0);
                for (int a = -1; a <= 1; a += 2)
                    for (int b = -1; b <= 1; b += 2) put(P, cylLo, rub, x + a * 0.2, 0.05, z + b * 0.25, 0.05, 0.05, 0.05, 0, 0, Math.PI / 2);
                put(P, box, tm, x + 0.255, 0.62, z, 0.01, 0.5, 0.56, 0, 0, 0);
                put(P, box, dark, x + 0.02, 0.94, z - 0.05, 0.26, 0.018, 0.36, 0, 0, 0);
                put(P, box, dark, x - 0.1, 1.05, z - 0.05, 0.016, 0.23, 0.36, 0, 0, 0.3);
                put(P, box, screen, x - 0.09, 1.05, z - 0.05, 0.006, 0.2, 0.33, 0, 0, 0.3);
            }
        }
        if (G.lv >= 2)
            for (int i = 0, n = Three.childCount(P); i < n; i++) Three.childAt(P, i).setCastShadow(true);
        for (Three.Geometry g : Gfx.mergeChildren(P, null, 0)) G.own.add(g);
    }

    private static Three.Mesh put(Three.Obj3D P, Three.Geometry geo, Three.Material mat, double x, double y, double z, double sx, double sy, double sz, double rx, double ry, double rz) {
        Three.Mesh o = Three.mesh(geo, mat);
        o.getPosition().set(x, y, z);
        o.getScale().set(sx, sy, sz);
        o.getRotation().set(rx, ry, rz, "XYZ");
        P.add(o);
        return o;
    }

    /** 隊服：上衣與頭盔車隊色、袖子與胸前色條第二色、褲子深色帶一點車隊色；依車庫的車隊權重混合，換車隊時跟牆一起變。 */
    void colours(GarageRoom G) {
        GarageRoom.mix(cShirt, G.palTeam, G.wts);
        GarageRoom.mix(cAcc, G.palAcc, G.wts);
        if (palPants != null) GarageRoom.mix(cPants, palPants, G.wts);
        kitColours();
    }

    private void kitColours() {
        for (Slots s : slotList) {
            for (int k = 0; k < s.ck.size(); k++)
                s.im.setColorAt(k, colOf(s.ck.get(k)));
            Three.instColorDirty(s.im);
        }
    }

    // ================= 每格 =================
    /** 每個人都在自己的位置、工作姿勢（沒有開場、低畫質、靜態車庫）。 */
    void snap() {
        for (Man m : list) {
            Def d = m.d;
            m.x = m.tx = d.x;
            m.z = m.tz = d.z;
            m.yaw = m.tyaw = d.yaw;
            m.yv = 0;
            m.v = 0;
            m.vPk = 0;
            m.stK = 1;
            m.swT = 9;
            m.tSt = true;
            m.go = true;
        }
        dirty = true;
    }

    /** 開場：每個人站在後面的起點、面向自己的位置，等開始走。 */
    void intro(GarageRoom G) {
        if (G.lv < 1) {
            snap();
            return;
        }
        for (Man m : list) {
            Def d = m.d;
            if (d.fixed) {
                m.x = m.tx = d.x;
                m.z = m.tz = d.z;
                m.yaw = m.tyaw = d.yaw;
                m.yv = 0;
                m.v = 0;
                m.vPk = 0;
                m.stK = 1;
                m.swT = 9;
                m.tSt = true;
                m.go = true;
                continue;
            }
            double fx = d.from[0], fz = d.from[1];
            m.x = m.tx = fx;
            m.z = m.tz = fz;
            m.yaw = m.tyaw = Math.atan2(d.x - fx, d.z - fz);
            m.yv = 0;
            m.v = 0;
            m.vPk = 0;
            m.stK = 0;
            m.swT = 9;
            m.tSt = false;
            m.go = false;
        }
        dirty = true;
    }

    private static double ang(double a) {
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    private static double ezIO3(double x) {
        x = clamp(x, 0, 1);
        return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
    }

    private static double smooth(double x) {
        x = clamp(x, 0, 1);
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    /** 這個人現在該去哪裡：自己的位置，或（輪胎手、兩台車交換時）退到旁邊。 */
    private static void target(GarageRoom G, Man m) {
        Def d = m.d;
        boolean kneel = "kneel".equals(d.pose);
        double x = d.x, z = d.z;
        boolean st = true;
        if (kneel && !G.parked) {
            x = Math.signum(d.x) * ASIDE;
            st = false;
        }
        if (x == m.tx && z == m.tz && st == m.tSt) return;
        m.tx = x;
        m.tz = z;
        m.tyaw = d.yaw;
        m.tSt = st;
        // 短距離往背後移動時倒退著走（還是面向車）
        double dx = x - m.x, dz = z - m.z, dist = Math.sqrt(dx * dx + dz * dz);
        m.back = dist < 1.5 && dist > 1e-3 && (Math.sin(m.yaw) * dx + Math.cos(m.yaw) * dz) / dist < -0.2;
    }

    /** 一個子步（≤ 1/120 秒）的走路。 */
    private static void move(Man m, double h) {
        double dx = m.tx - m.x, dz = m.tz - m.z, dist = Math.sqrt(dx * dx + dz * dz), want = m.tyaw;
        if (dist > 1e-4) {
            // 先站起來（蹲著的人不會滑走），再加速到還能剛好停在位置上的最高速度
            double vd = m.stK > 0.3 ? 0 : Math.min(VMAX, Math.sqrt(2 * DEC * dist));
            m.v += clamp(vd - m.v, -DEC * 2.5 * h, ACC * h);
            if (m.v < 0) m.v = 0;
            double step = Math.min(dist, m.v * h);
            m.x += dx / dist * step;
            m.z += dz / dist * step;
            m.ph += (m.back ? -1 : 1) * step / STRIDE * Math.PI;
            if (m.v > m.vPk) m.vPk = m.v;
            if (!m.back && dist > 0.45) want = Math.atan2(dx, dz);
            else if (!m.back) want = Math.atan2(dx, dz) + ang(m.tyaw - Math.atan2(dx, dz)) * clamp(1 - dist / 0.45, 0, 1);
            if (step >= dist - 1e-6) {
                m.x = m.tx;
                m.z = m.tz;
                m.v = 0;
                if (m.vPk > 0.15) {
                    m.swT = 0;
                    m.swA = 0.055 * Math.min(1, m.vPk);
                }
                m.vPk = 0;
            }
        } else m.v = 0;
        // 身體轉向：臨界阻尼彈簧（不跳、不過頭）
        double w = 8, y0 = ang(m.yaw - want), j = m.yv + w * y0, e = Math.exp(-w * h);
        m.yaw = want + (y0 + j * h) * e;
        m.yv = (m.yv - w * j * h) * e;
        // 到了就進入工作姿勢（蹲下、手放上去）；離開前先起來
        boolean there = m.tSt && dist < 1e-3 && m.v == 0;
        m.stK = there ? Math.min(1, m.stK + h / KNEEL) : Math.max(0, m.stK - h / RISE);
        m.swT += h;
    }

    /** 這個人的姿勢：走路／站著，混進工作姿勢，加上呼吸、轉頭看看、停下時的晃動。 */
    private void pose(GarageRoom G, Man m, boolean idle) {
        Def d = m.d;
        Pose P = m.P;
        double secs = G.clock;
        Pose work = m.work;
        // 擦前翼的人的手繞著前翼端板轉（只在車停在他前面時）
        if (d.wipe && G.parked && m.stK >= 1) {
            wipe(m.gR, idle ? secs * Math.PI * 2 / 1.6 + m.phase : 0);
            m.Wp.copy(work);
            localInto(d, m.gR.wrist[0], m.gR.wrist[1], m.gR.wrist[2], m.Wp.R);
            work = m.Wp;
        }
        Pose st = "kneel".equals(d.pose) && ready > 0 ? m.B.mix(work, m.ready, ready) : work;
        double amp = clamp(m.v / 0.9, 0, 1);
        Human.walkInto(m.Wk, m.ph, amp);
        double k = ezIO3(m.stK);
        P.mix(m.Wk, st, k);
        double br = 0;
        if (idle) {
            br = Math.sin(secs * Math.PI * 2 / (3.6 + m.i * 0.23) + m.phase);
            if (k >= 1) {
                Turn T = m.turn;
                if (secs > T.next) {
                    T.t0 = secs;
                    T.from = T.to;
                    T.to = T.to != 0 ? 0 : (Math.random() < 0.5 ? -1 : 1) * (0.35 + Math.random() * 0.35);
                    T.next = secs + (T.to != 0 ? 1.4 + Math.random() * 1.4 : 3 + Math.random() * 5);
                }
                double turn = T.from + (T.to - T.from) * smooth((secs - T.t0) / 0.6);
                if (turn != 0) {
                    P.hy += turn;
                    P.hp *= 0.6;
                }
            }
        }
        // 走完停下時上半身晃一下：A · e^(−t/0.3) · sin(2π t / 0.5)
        if (m.swT < 1.6) {
            double s = m.swA * Math.exp(-m.swT / 0.3) * Math.sin(Math.PI * 2 * m.swT / 0.5);
            P.lean += s;
            P.h -= Math.abs(s) * 0.08;
        }
        // 站著工作的人：重心慢慢換腳，腳踩在原地
        boolean stand = ("laptop".equals(d.pose) || "tablet".equals(d.pose)) && k >= 1;
        if (stand && idle) {
            m.sway = Math.min(1, m.sway + 0.01);
            double w = Math.sin(secs * 0.45 + m.phase) * m.sway;
            P.hx = 0.028 * w;
            P.side = 0.03 * w;
            P.pel = 0.05 * Math.sin(secs * 0.31 + m.phase) * m.sway;
        } else m.sway = 0;
        ik.apply(m.rig, m.x, 0, m.z, m.yaw, P, br);
        // 手照著握法轉；走路與把手收回來時自然垂著
        double hold = k * ("kneel".equals(d.pose) ? 1 - ready : 1);
        m.gL.turn(m.rig.elL, m.rig.hdL, hold);
        m.gR.turn(m.rig.elR, m.rig.hdR, hold);
        if (hold > 0) m.rig.root.updateMatrixWorld(true);
        m.body.gripL = 0.25 + (m.cL - 0.25) * hold;
        m.body.gripR = 0.25 + (m.cR - 0.25) * hold;
        if (stand && idle) ik.legs(m.rig, P.h + 0.004 * br, FEET[0], FEET[1]);
        m.body.update();
    }

    /** 站著時兩隻腳的位置（{@link Human.Ik#legs}），和 {@link Human#STAND} 一樣寬。 */
    private static final double[][] FEET = {{0.144, 0, 0.0, 0, Human.TOE}, {-0.144, 0, 0.01, 0, -Human.TOE}};
    private final Human.Ik ik = new Human.Ik();

    private void upload() {
        for (Slots s : slotList) Three.instFromParts(s.im, s.objs, s.locals);
    }

    /** 每格（車庫的 tick 呼叫）：目標、走路、姿勢；靜止的姿勢只畫一次。 */
    void tick(GarageRoom G, double dt, boolean mo) {
        if (!motionSet || motion != mo) {
            motionSet = true;
            motion = mo;
            dirty = true;
        }
        boolean walk = mo && G.lv >= 1, I = G.introOn;
        // 車在動時手離開車（所有畫質）
        double r0 = ready, want = mo && !G.parked ? 1 : 0;
        ready = want > ready ? Math.min(want, ready + dt / 0.12) : Math.max(want, ready - dt / 0.2);
        boolean moving = false;
        if (walk) {
            int n = Math.max(1, (int) Math.ceil(dt * 120 - 1e-6));
            double h = dt / n;
            for (Man m : list) {
                if (!m.go && I && G.introT >= GarageRoom.INTRO_CREW + m.i * 0.06) m.go = true;
                if (m.go || !I) {
                    m.go = true;
                    target(G, m);
                }
                if (dt > 0) for (int k = 0; k < n; k++) move(m, h);
                if (m.v > 0 || m.stK > 0 && m.stK < 1 || m.swT < 1.6 || m.x != m.tx || m.z != m.tz || Math.abs(m.yv) > 1e-4) moving = true;
            }
        } else {
            for (Man m : list)
                if (m.stK < 1 || m.x != m.d.x || m.z != m.d.z) {
                    snap();
                    break;
                }
        }
        boolean idle = walk && !I;
        if (moving || idle || ready != r0 || dirty) {
            dirty = false;
            for (Man m : list) pose(G, m, idle);
            upload();
        }
    }
}
