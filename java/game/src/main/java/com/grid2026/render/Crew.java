package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 車庫裡車子旁邊的維修人員（原 js/crew.js）：八個低多邊形的人（低畫質四個），穿所選車隊的隊服——上衣與頭盔／帽子是
 * 車隊色、袖子是第二色、深色褲子與手套。所有人的方塊零件是一個 InstancedMesh，每個實例自己的顏色；頭、頭盔、帽子
 * 各一個（整組人四次繪製）。每個人有一副小骨架：腿與軀幹用角度，手臂用雙骨 IK 伸到手的目標，所以手一直放在輪胎毯、
 * 千斤頂、筆電、鍵盤、平板或前翼上。
 *
 * <p>所有工作位置都在車子穿過車庫的路線外（|x| > 1.05）；碰到車的兩個人在車動時把手收回來。每個人像一個小代理人
 * 在車庫的時鐘上移動：速度慢慢加上去（2 m/s²）、慢慢減下來（1.6 m/s²，剛好停在自己的位置），腳步跟著實際走的距離，
 * 身體轉向是一個彈簧，停下來時上半身晃一下。開場：大家站在後面，燈亮了才走到位置。換車隊：四個輪胎手站起來、
 * 兩台車交換時退到兩邊，新車停好再走回去蹲下；千斤頂手、技師和工程師不動（工程師桌那位一開始就坐著）。
 * 低畫質：全部直接擺好（不走路），車動時只把手收回。閒置時（中／高、允許動畫）：呼吸、偶爾轉頭看看，一個人在擦前翼。
 * 每格不配置新物件。高畫質時人和他們拿的東西會投影。
 */
final class Crew {
    private static final double UP = 0.28, LO = 0.27; // 上臂、前臂（到手的骨頭）
    private static final double VMAX = 1.25, ACC = 2.0, DEC = 1.6, STRIDE = 0.72; // 走路：最高速度、加速／減速（m/s²）、每步幾公尺
    private static final double KNEEL = 0.4, RISE = 0.3, ASIDE = 2.5; // 工作姿勢進出（秒）；輪胎手退到 |x| = 2.5 m
    private static final String[] SKIN = {"#e6bf9f", "#c08b68", "#8b5b3d", "#f0d0b5", "#a8714f", "#6c4430", "#d8a885", "#b6805f"};

    /** 一個人的工作位置與設定（車庫公尺；車頭 +z）；yaw：面向（0 = +z）。 */
    private static final class Def {
        String k, pose, hat = "helm";
        double x, z, yaw;
        double[] face, from, R, L, spare, cart;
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
        Def d = def("fr", "kneel", 1.56, 2.32, -Math.PI / 2, "helm", true, 3.8, 3.4, 0);
        d.R = new double[] {1.02, 0.55, 1.95};
        d.L = new double[] {1.03, 0.42, 2.46};
        l.add(d);
        d = def("fl", "kneel", -1.56, 2.32, Math.PI / 2, "helm", false, -3.8, 3.4, 3);
        d.L = new double[] {-1.02, 0.55, 1.95};
        d.R = new double[] {-1.03, 0.42, 2.46};
        d.wipe = true;
        l.add(d);
        d = def("rr", "kneel", 1.56, -2.2, -Math.PI / 2, "helm", false, 3.9, -1.2, 5);
        d.L = new double[] {1.02, 0.55, -1.85};
        d.R = new double[] {1.62, 0.47, -2.72};
        d.spare = new double[] {1.68, -2.97};
        l.add(d);
        d = def("rl", "kneel", -1.56, -2.2, Math.PI / 2, "helm", true, -3.9, -1.2, 1);
        d.R = new double[] {-1.02, 0.55, -1.85};
        d.L = new double[] {-1.62, 0.47, -2.72};
        d.spare = new double[] {-1.68, -2.97};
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

    // ================= 姿勢：都是數字，兩個姿勢用線性內插混合；手是人自己座標裡的 IK 目標 =================
    private static final class Pose {
        double h = 0.965, lean = 0.04, side, twist, hy, hp = 0.05, lh = 0.02, lk = 0.04, la = -0.02, rh = -0.03, rk = 0.05, ra = -0.02, lz = 0.05, rz = 0.05;
        double[] L = {0.25, 0.86, 0.02}, R = {-0.25, 0.86, 0.02}, Lp = {1, -0.2, -0.6}, Rp = {-1, -0.2, -0.6};

        Pose mix(Pose a, Pose b, double k) {
            h = a.h + (b.h - a.h) * k;
            lean = a.lean + (b.lean - a.lean) * k;
            side = a.side + (b.side - a.side) * k;
            twist = a.twist + (b.twist - a.twist) * k;
            hy = a.hy + (b.hy - a.hy) * k;
            hp = a.hp + (b.hp - a.hp) * k;
            lh = a.lh + (b.lh - a.lh) * k;
            lk = a.lk + (b.lk - a.lk) * k;
            la = a.la + (b.la - a.la) * k;
            rh = a.rh + (b.rh - a.rh) * k;
            rk = a.rk + (b.rk - a.rk) * k;
            ra = a.ra + (b.ra - a.ra) * k;
            lz = a.lz + (b.lz - a.lz) * k;
            rz = a.rz + (b.rz - a.rz) * k;
            lerp3(L, a.L, b.L, k);
            lerp3(R, a.R, b.R, k);
            lerp3(Lp, a.Lp, b.Lp, k);
            lerp3(Rp, a.Rp, b.Rp, k);
            return this;
        }

        Pose copy(Pose a) {
            return mix(a, a, 0);
        }
    }

    private static final Pose STAND = new Pose();

    private static void lerp3(double[] o, double[] a, double[] b, double k) {
        o[0] = a[0] + (b[0] - a[0]) * k;
        o[1] = a[1] + (b[1] - a[1]) * k;
        o[2] = a[2] + (b[2] - a[2]) * k;
    }

    private static void set3(double[] o, double x, double y, double z) {
        o[0] = x;
        o[1] = y;
        o[2] = z;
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
        set3(p.Lp, 1, -0.8, -0.2);
        set3(p.Rp, -1, -0.8, -0.2);
    }

    /** 工作姿勢與「準備」姿勢（車在動時輪胎手把手收回來）。 */
    private static Pose[] poses(Def d) {
        Pose P = new Pose();
        switch (d.pose) {
            case "kneel": {
                legKneel(P);
                P.hy = 0;
                P.hp = 0.3;
                localInto(d, d.L[0], d.L[1], d.L[2], P.L);
                localInto(d, d.R[0], d.R[1], d.R[2], P.R);
                Pose Q = new Pose();
                legKneel(Q);
                Q.lean = 0.12;
                Q.hy = 0;
                Q.hp = 0.12;
                set3(Q.L, 0.17, 0.6, 0.42);
                set3(Q.R, 0.01, 0.58, 0.38);
                return new Pose[] {P, Q};
            }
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
                set3(P.L, 0.13, 0.72, 0.56);
                set3(P.R, -0.13, 0.72, 0.56);
                set3(P.Lp, 1, -0.6, -0.3);
                set3(P.Rp, -1, -0.6, -0.3);
                break;
            case "laptop": {
                double y = d.bench ? 1.11 : 1.0;
                P.lean = d.bench ? 0.24 : 0.14;
                P.hy = 0.05;
                P.hp = 0.5;
                localInto(d, d.cart[0] + 0.04, y, d.cart[1] - 0.07, P.R);
                localInto(d, d.cart[0] + 0.24, y + 0.05, d.cart[1] + 0.22, P.L);
                set3(P.Lp, 1, -0.4, -0.6);
                set3(P.Rp, -1, -0.4, -0.6);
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
                localInto(d, -10.13, 0.84, -6.92, P.L);
                localInto(d, -10.14, 0.83, -7.31, P.R);
                set3(P.Lp, 1, -0.5, -0.4);
                set3(P.Rp, -1, -0.5, -0.4);
                break;
            default:
                P.lean = 0.03;
                P.hy = 0;
                P.hp = 0.42;
                set3(P.L, 0.13, 1.1, 0.3);
                set3(P.R, -0.13, 1.1, 0.3);
                set3(P.Lp, 1, -0.8, -0.3);
                set3(P.Rp, -1, -0.8, -0.3);
        }
        return new Pose[] {P, P};
    }

    /** 步態相位 ph 的走路姿勢，擺幅乘上 amp（0 = 站著、1 = 完整步幅）。 */
    private static Pose walkInto(Pose o, double ph, double amp) {
        Pose S = STAND;
        double s = Math.sin(ph) * amp, c = Math.cos(ph);
        o.copy(S);
        o.h = S.h + amp * (-0.01 + 0.014 * Math.cos(2 * ph));
        o.lean = S.lean + 0.04 * amp;
        o.hp = S.hp + 0.03 * amp;
        o.lh = -0.42 * s;
        o.rh = 0.42 * s;
        o.lk = S.lk + amp * (0.06 + 0.6 * Math.max(0, c));
        o.rk = S.rk + amp * (0.05 + 0.6 * Math.max(0, -c));
        o.la = S.la + 0.1 * s + 0.12 * amp;
        o.ra = S.ra - 0.1 * s + 0.12 * amp;
        o.lz = 0.04;
        o.rz = 0.04;
        o.L[2] = S.L[2] + (-0.16 * s - 0.02 * amp);
        o.R[2] = S.R[2] + (0.16 * s - 0.02 * amp);
        o.L[0] = S.L[0] - 0.01 * amp;
        o.R[0] = S.R[0] + 0.01 * amp;
        o.Lp[1] = S.Lp[1] + 0.2 * amp;
        o.Lp[2] = S.Lp[2] - 0.4 * amp;
        o.Rp[1] = S.Rp[1] + 0.2 * amp;
        o.Rp[2] = S.Rp[2] - 0.4 * amp;
        return o;
    }

    // ================= 骨架 =================
    private static final class Rig {
        final Three.Obj3D root = Three.obj3d(), hips = Three.obj3d(), torso = Three.obj3d(), neck = Three.obj3d(), head = Three.obj3d();
        final Three.Obj3D shL = Three.obj3d(), elL = Three.obj3d(), hdL = Three.obj3d(), hpL = Three.obj3d(), knL = Three.obj3d(), ftL = Three.obj3d();
        final Three.Obj3D shR = Three.obj3d(), elR = Three.obj3d(), hdR = Three.obj3d(), hpR = Three.obj3d(), knR = Three.obj3d(), ftR = Three.obj3d();

        Rig() {
            root.add(hips);
            hips.add(torso);
            torso.add(neck);
            neck.add(head);
            torso.getPosition().setY(0.05);
            neck.getPosition().setY(0.52);
            arm(shL, elL, hdL, hpL, knL, ftL, 1);
            arm(shR, elR, hdR, hpR, knR, ftR, -1);
        }

        private void arm(Three.Obj3D sh, Three.Obj3D el, Three.Obj3D hd, Three.Obj3D hp, Three.Obj3D kn, Three.Obj3D ft, int s) {
            sh.getPosition().set(s * 0.215, 0.47, 0);
            el.getPosition().setY(-UP);
            hd.getPosition().setY(-LO);
            torso.add(sh);
            sh.add(el);
            el.add(hd);
            hp.getPosition().set(s * 0.1, 0, 0);
            kn.getPosition().setY(-0.44);
            ft.getPosition().setY(-0.44);
            hips.add(hp);
            hp.add(kn);
            kn.add(ft);
        }

        Three.Obj3D bone(String n) {
            switch (n) {
                case "head": return head;
                case "torso": return torso;
                case "hips": return hips;
                case "shL": return shL;
                case "elL": return elL;
                case "hdL": return hdL;
                case "hpL": return hpL;
                case "knL": return knL;
                case "ftL": return ftL;
                case "shR": return shR;
                case "elR": return elR;
                case "hdR": return hdR;
                case "hpR": return hpR;
                case "knR": return knR;
                default: return ftR;
            }
        }
    }

    /** 身體零件：[網格類別, 骨頭, 位置, 縮放, x 轉角]。 */
    private static final class Part {
        final String key, bone;
        final double px, py, pz, sx, sy, sz, rx;

        Part(String key, String bone, double px, double py, double pz, double sx, double sy, double sz, double rx) {
            this.key = key;
            this.bone = bone;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.rx = rx;
        }
    }

    private static final List<Part> BODY = new ArrayList<>(), HELM = new ArrayList<>(), CAP = new ArrayList<>(), PHONES = new ArrayList<>();

    private static void p(List<Part> l, String key, String bone, double px, double py, double pz, double sx, double sy, double sz) {
        l.add(new Part(key, bone, px, py, pz, sx, sy, sz, 0));
    }

    static {
        p(BODY, "skin", "head", 0, 0.13, 0.01, 0.1, 0.118, 0.108);
        p(BODY, "shirt", "torso", 0, 0.27, 0, 0.4, 0.5, 0.23);
        p(BODY, "acc", "torso", 0, 0.39, 0, 0.41, 0.06, 0.24);
        p(BODY, "pants", "hips", 0, 0.02, 0, 0.34, 0.2, 0.21);
        for (String n : new String[] {"L", "R"}) {
            p(BODY, "acc", "sh" + n, 0, -0.14, 0, 0.1, 0.29, 0.11);
            p(BODY, "acc", "el" + n, 0, -0.13, 0, 0.088, 0.26, 0.092);
            p(BODY, "glove", "hd" + n, 0, -0.05, 0.008, 0.09, 0.11, 0.065);
            p(BODY, "pants", "hp" + n, 0, -0.21, 0, 0.155, 0.45, 0.165);
            p(BODY, "pants", "kn" + n, 0, -0.21, 0, 0.125, 0.44, 0.135);
            p(BODY, "shoe", "ft" + n, 0, -0.05, 0.06, 0.115, 0.09, 0.27);
        }
        p(HELM, "dome", "head", 0, 0.14, 0, 0.135, 0.145, 0.148);
        p(HELM, "visor", "head", 0, 0.112, 0.118, 0.2, 0.075, 0.06);
        p(HELM, "acc", "head", 0, 0.24, 0.01, 0.035, 0.06, 0.25);
        p(CAP, "cap", "head", 0, 0.155, 0.006, 0.113, 0.088, 0.12);
        CAP.add(new Part("brim", "head", 0, 0.162, 0.128, 0.17, 0.016, 0.1, -0.12));
        p(PHONES, "phones", "head", 0.118, 0.13, 0, 0.05, 0.1, 0.09);
        p(PHONES, "phones", "head", -0.118, 0.13, 0, 0.05, 0.1, 0.09);
        p(PHONES, "phones", "head", 0, 0.262, 0, 0.21, 0.025, 0.04);
        p(PHONES, "phones", "head", 0.11, 0.21, 0, 0.025, 0.1, 0.035);
        p(PHONES, "phones", "head", -0.11, 0.21, 0, 0.025, 0.1, 0.035);
    }

    private static final class Turn {
        double next, t0 = -9, from, to;
    }

    /** 一個人。 */
    private static final class Man {
        Def d;
        int i;
        Rig rig;
        Pose work, ready;
        final Turn turn = new Turn();
        double phase, x, z, yaw, yv, v, vPk, ph, stK = 1, swT = 9, swA, tx, tz, tyaw;
        boolean tSt = true, back, go = true;
        final Pose P = new Pose(), B = new Pose(), Wk = new Pose();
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
    private Slots kit;
    private boolean dirty = true, motion, motionSet;
    private double ready;
    private Three.Material shirtMat;
    private final Three.Color cShirt = Three.colorRGB(1, 1, 1), cAcc = Three.colorRGB(1, 1, 1), cPants = GarageRoom.col("#24282e"), cGlove = GarageRoom.col("#1b1e22"),
            cShoe = GarageRoom.col("#121417"), cVisor = GarageRoom.col("#0d1014"), cPhones = GarageRoom.col("#1f2328");
    private Three.Color[] palPants;

    private Three.Color colOf(String ck) {
        switch (ck) {
            case "shirt": return cShirt;
            case "acc": return cAcc;
            case "pants": return cPants;
            case "glove": return cGlove;
            case "shoe": return cShoe;
            case "visor": return cVisor;
            default: return cPhones;
        }
    }

    // ================= 建造 =================
    static Crew build(GarageRoom G) {
        Crew C = new Crew();
        int lv = G.lv;
        // 方塊零件的顏色是每個實例自己的（白色材質）；有實例顏色的材質不跟沒有的網格共用（r128 每次切換都會重建著色器）
        Three.Material mShirt = G.lam(Params.of().i("color", 0xffffff)), mKit = G.lam(Params.of().i("color", 0xffffff)), mSkin = G.lam(Params.of().i("color", 0xffffff));
        Three.Material metal = G.lam(Params.of().o("color", GarageRoom.col("#7d858e"))), dark = G.lam(Params.of().o("color", GarageRoom.col("#202329"))),
                rub = G.lam(Params.of().o("color", GarageRoom.col("#111214")));
        Three.Material screen = G.own(Three.basic(Params.of().o("color", GarageRoom.col("#3d86b3")).get())), cloth = G.lam(Params.of().o("color", GarageRoom.col("#e4e7ea")));
        C.shirtMat = mShirt;
        Three.Geometry box = G.own(Three.box(1, 1, 1)), ball = G.own(Three.sphere(1, 10, 8)), dome = G.own(Three.spherePart(1, 12, 7, 0, Math.PI * 2, 0, Math.PI * 0.6)),
                cap = G.own(Three.spherePart(1, 12, 5, 0, Math.PI * 2, 0, Math.PI * 0.5));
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
            Pose[] ps = poses(d);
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
            List<Part> parts = new ArrayList<>(BODY);
            parts.addAll("helm".equals(d.hat) ? HELM : CAP);
            if (d.phones) parts.addAll(PHONES);
            for (Part pt : parts) {
                String g = "skin".equals(pt.key) || "dome".equals(pt.key) || "cap".equals(pt.key) ? pt.key : "kit";
                Slots s = slots.computeIfAbsent(g, k -> new Slots());
                s.man.add(m);
                s.ck.add("brim".equals(pt.key) ? "acc" : pt.key);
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
                Three.Mesh c = Three.mesh(box, cloth);
                c.getScale().set(0.13, 0.02, 0.11);
                c.getPosition().set(0, -0.1, 0.02);
                m.rig.hdR.add(c);
            }
        }
        for (Map.Entry<String, Slots> e : slots.entrySet()) {
            String key = e.getKey();
            Slots s = e.getValue();
            Three.Geometry geo = "skin".equals(key) ? ball : "dome".equals(key) ? dome : "cap".equals(key) ? cap : box;
            Three.Material mat = "skin".equals(key) ? mSkin : "dome".equals(key) || "cap".equals(key) ? mShirt : mKit;
            Three.Instanced im = Three.instanced(geo, mat, s.man.size());
            im.setFrustumCulled(false);
            im.setCastShadow(lv >= 2);
            s.im = im;
            if ("skin".equals(key))
                for (int k = 0; k < s.man.size(); k++) im.setColorAt(k, Three.color(SKIN[s.man.get(k).d.skin]).convertSRGBToLinear());
            if ("kit".equals(key)) C.kit = s;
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
        for (Man m : C.list) {
            Def d = m.d;
            if (d.spare != null) {
                double x = d.spare[0], z = d.spare[1];
                put(P, cyl, tm, x, 0.19, z, 0.37, 0.36, 0.37, 0, 0, 0);
                put(P, cyl, am, x, 0.19, z, 0.374, 0.05, 0.374, 0, 0, 0);
                put(P, cylLo, rub, x, 0.372, z, 0.17, 0.006, 0.17, 0, 0, 0);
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
        shirtMat.getColor().copy(cShirt);
        kitColours();
    }

    private void kitColours() {
        if (kit == null) return;
        for (int k = 0; k < kit.ck.size(); k++) kit.im.setColorAt(k, colOf(kit.ck.get(k)));
        Three.instColorDirty(kit.im);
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
        if (d.wipe && idle && G.parked && m.stK >= 1) {
            double w = secs * Math.PI * 2 / 1.25 + m.phase;
            m.Wp.copy(work);
            localInto(d, -0.78 - 0.1 * Math.sin(w), 0.38, 2.43 + 0.1 * Math.cos(w), m.Wp.R);
            work = m.Wp;
        }
        Pose st = "kneel".equals(d.pose) && ready > 0 ? m.B.mix(work, m.ready, ready) : work;
        double amp = clamp(m.v / 0.9, 0, 1);
        walkInto(m.Wk, m.ph, amp);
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
        apply(m, P, br);
    }

    // ---- 雙骨手臂 IK（在軀幹座標裡算） ----
    private final double[] tT = new double[3], tP = new double[3], q1 = new double[4], q2 = new double[4], q3 = new double[4];
    private final double[] Rm = new double[9];

    /** 姿勢套到骨架上，手臂用 IK，最後更新整副骨架的世界矩陣。 */
    private void apply(Man m, Pose P, double br) {
        Rig R = m.rig;
        R.root.getPosition().set(m.x, 0, m.z);
        R.root.getRotation().setY(m.yaw);
        double hipY = P.h + 0.004 * br, lean = P.lean + 0.014 * br;
        R.hips.getPosition().setY(hipY);
        R.torso.getRotation().set(lean, P.twist, P.side, "YXZ");
        R.head.getRotation().set(P.hp, P.hy, 0, "YXZ");
        R.hpL.getRotation().set(P.lh, 0, P.lz, "XYZ");
        R.knL.getRotation().setX(P.lk);
        R.ftL.getRotation().setX(P.la);
        R.hpR.getRotation().set(P.rh, 0, -P.rz, "XYZ");
        R.knR.getRotation().setX(P.rk);
        R.ftR.getRotation().setX(P.ra);
        double shY = 0.47 + 0.005 * br;
        R.shL.getPosition().setY(shY);
        R.shR.getPosition().setY(shY);
        // 人的座標 → 軀幹座標：p' = Rᵀ (p − (0, 臀部高 + 0.05, 0))，R 是軀幹的轉動（YXZ）
        double a = Math.cos(lean), b = Math.sin(lean), c = Math.cos(P.twist), d = Math.sin(P.twist), e = Math.cos(P.side), f = Math.sin(P.side);
        double ce = c * e, cf = c * f, de = d * e, df = d * f;
        // 欄（column）0、1、2
        Rm[0] = ce + df * b;
        Rm[1] = a * f;
        Rm[2] = cf * b - de;
        Rm[3] = de * b - cf;
        Rm[4] = a * e;
        Rm[5] = df + ce * b;
        Rm[6] = a * d;
        Rm[7] = -b;
        Rm[8] = a * c;
        double oy = hipY + 0.05;
        arm(R.shL, R.elL, P.L, P.Lp, 0.215, shY, oy);
        arm(R.shR, R.elR, P.R, P.Rp, -0.215, shY, oy);
        R.root.updateMatrixWorld(true);
    }

    private void toTorso(double[] p, double oy, double[] out, boolean dir) {
        double x = p[0], y = dir ? p[1] : p[1] - oy, z = p[2];
        out[0] = Rm[0] * x + Rm[1] * y + Rm[2] * z;
        out[1] = Rm[3] * x + Rm[4] * y + Rm[5] * z;
        out[2] = Rm[6] * x + Rm[7] * y + Rm[8] * z;
        if (dir) {
            double l = Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]);
            if (l > 0) {
                out[0] /= l;
                out[1] /= l;
                out[2] /= l;
            }
        }
    }

    /** 從 (0, −1, 0) 轉到單位向量 (x, y, z) 的四元數（同 three.js 的 setFromUnitVectors）。 */
    private static void fromDown(double x, double y, double z, double[] q) {
        double r = -y + 1, qx, qy, qz, qw;
        if (r < 2.220446049250313e-16) {
            qx = 0;
            qy = 0;
            qz = -1;
            qw = 0;
        } else {
            qx = -z;
            qy = 0;
            qz = x;
            qw = r;
        }
        double l = Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
        q[0] = qx / l;
        q[1] = qy / l;
        q[2] = qz / l;
        q[3] = qw / l;
    }

    private void arm(Three.Obj3D sh, Three.Obj3D el, double[] t, double[] p, double sx, double sy, double oy) {
        toTorso(t, oy, tT, false);
        toTorso(p, oy, tP, true);
        double ux = tT[0] - sx, uy = tT[1] - sy, uz = tT[2], dd = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (dd > 0) {
            ux /= dd;
            uy /= dd;
            uz /= dd;
        }
        dd = clamp(dd, 0.08, UP + LO - 0.002);
        double ca = clamp((UP * UP + dd * dd - LO * LO) / (2 * UP * dd), -1, 1), sa = Math.sqrt(1 - ca * ca);
        double pd = tP[0] * ux + tP[1] * uy + tP[2] * uz;
        double wx = tP[0] - ux * pd, wy = tP[1] - uy * pd, wz = tP[2] - uz * pd;
        if (wx * wx + wy * wy + wz * wz < 1e-6) {
            wx = -ux * uz;
            wy = -uy * uz;
            wz = -1 - uz * uz;
        }
        double wl = Math.sqrt(wx * wx + wy * wy + wz * wz);
        wx /= wl;
        wy /= wl;
        wz /= wl;
        double ex = ux * ca + wx * sa, ey = uy * ca + wy * sa, ez = uz * ca + wz * sa; // 上臂方向
        fromDown(ex, ey, ez, q1);
        sh.getQuaternion().set(q1[0], q1[1], q1[2], q1[3]);
        // 前臂方向
        double fx = ux * dd - ex * UP, fy = uy * dd - ey * UP, fz = uz * dd - ez * UP, fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fl > 0) {
            fx /= fl;
            fy /= fl;
            fz /= fl;
        }
        fromDown(fx, fy, fz, q2);
        // 手肘 = 上臂的反轉 × 前臂
        double ax = -q1[0], ay = -q1[1], az = -q1[2], aw = q1[3], bx = q2[0], by = q2[1], bz = q2[2], bw = q2[3];
        q3[0] = ax * bw + aw * bx + ay * bz - az * by;
        q3[1] = ay * bw + aw * by + az * bx - ax * bz;
        q3[2] = az * bw + aw * bz + ax * by - ay * bx;
        q3[3] = aw * bw - ax * bx - ay * by - az * bz;
        el.getQuaternion().set(q3[0], q3[1], q3[2], q3[3]);
    }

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
