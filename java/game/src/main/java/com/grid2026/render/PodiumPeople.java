package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import com.grid2026.render.Human.Part;
import com.grid2026.render.Human.Pose;
import com.grid2026.render.Human.Rig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 頒獎典禮的人（3.7）：三位車手與三位頒獎人員，用車庫人員的骨架與手臂 IK（{@link Human}），加上腿的 IK 與落腳點
 * （{@link PodiumWalk}）。車手穿車隊主色與第二色的賽車服、戴車隊帽；走上台階、揮手、接獎盃、舉獎盃、放到台上的小桌、
 * 拿起瓶子搖一搖再噴。獎盃與瓶子的位置先算好，手再伸到握點上，所以手一直真的握著。
 *
 * <p>每個姿勢都是典禮時間 t 的函數（沒有累積的狀態），跳過、重看、測試截圖都可以直接跳到任何時間。
 */
final class PodiumPeople {
    /** 舞台高度、三個台階（0 冠軍、1 亞軍、2 季軍）比舞台高多少、中心 x；台階半寬、半深；階梯每階的深度。 */
    static final double ST = 0.6, HW = 0.8, HD = 0.7, TREAD = 0.32;
    static final double[] H = {0.9, 0.6, 0.4}, X = {0, -1.6, 1.6};
    /** 階數（含踏上台面的那一步）。 */
    static final int[] RISERS = {4, 3, 2};
    /** 車手站的 z、小桌（在車手側前方 55 度）的高度。 */
    static final double ZS = 0.1, TABLE = 0.95, PHI = 55 * Math.PI / 180;
    /** 小桌在車手的哪一側（+1 = 畫面右邊）。 */
    static final int[] SIDE = {1, 1, -1};
    /** 獎盃握點：高度、離中心多遠。 */
    private static final double[] GY = {0.205, 0.2, 0.15}, GX = {0.108, 0.105, 0.125};
    /** 拿在胸前時杯底的高度：大的拿低一點，不會擋住臉。 */
    private static final double[] CARRY = {0.9, 0.98, 1.08};
    private static final double SGY = 0.05, SGX = 0.125, PALM = 0.05;
    static final double BOTTLE = 0.37;

    /** 一個人：0–2 車手（依名次）、3–5 頒獎人員（交給第 k−3 名）。 */
    private static final class Man {
        int r;
        boolean staff;
        final Rig rig = new Rig();
        final Pose P = new Pose();
        PodiumWalk w;
        final double[] b = new double[5], ft = new double[10], fl = new double[5], fr = new double[5];
        final Map<String, Three.Color> pal = new HashMap<>();
        double hipY;
        /** 走上台站好的時間（車手）。 */
        double arr;
        boolean gripL, gripR;
        final double[] tL = new double[3], tR = new double[3];
    }

    private static final class Slots {
        final List<Man> man = new ArrayList<>();
        final List<String> ck = new ArrayList<>();
        final JSObject objs = Js.arr(), locals = Js.arr();
        Three.Instanced im;
    }

    private final List<Man> men = new ArrayList<>();
    private final List<Slots> slots = new ArrayList<>();
    private final Human.Ik ik = new Human.Ik();
    private PodiumCue cue;
    private final boolean calm;
    /** 動作放慢的倍數（{@link PodiumCue#k}）。 */
    private double sl;
    /** 結算待機已經過了幾秒（負的 = 典禮中）、典禮時間表走到哪裡（待機時倒回去把香檳換回獎盃）、站好之後過了幾秒。 */
    private double idle = -1, tp, wt = -1;
    final Three.Obj3D[] cups = new Three.Obj3D[3], bottles = new Three.Obj3D[3];
    /** 每個瓶子的瓶口位置與方向（噴香檳用）。 */
    final double[][] mouth = new double[3][6];
    private final Three.Mesh[] blobs = new Three.Mesh[6];

    // ================= 身體零件 =================
    private static final List<Part> DRIVER = new ArrayList<>(), STAFF = new ArrayList<>(), HEAD = new ArrayList<>(), CAPP = new ArrayList<>();

    private static void p(List<Part> l, String key, String bone, double x, double y, double z, double sx, double sy, double sz) {
        l.add(new Part(key, bone, x, y, z, sx, sy, sz, 0));
    }

    static {
        for (List<Part> l : new List[] {DRIVER, STAFF}) {
            boolean dr = l == DRIVER;
            p(l, "suit", "torso", 0, 0.29, 0, 0.42, 0.5, 0.25);
            p(l, dr ? "suit" : "pants", "torso", 0, 0.03, 0, 0.36, 0.2, 0.215);
            p(l, dr ? "suit" : "pants", "hips", 0, 0.01, 0, 0.352, 0.19, 0.196);
            p(l, "skin2", "torso", 0, 0.54, 0.004, 0.11, 0.12, 0.115);
            p(l, dr ? "acc" : "shirt", "torso", 0, 0.505, 0.004, 0.17, 0.055, 0.16);
            if (dr) {
                p(l, "acc", "torso", 0, 0.375, 0, 0.428, 0.055, 0.256);
                p(l, "dark", "torso", 0, 0.075, 0, 0.372, 0.045, 0.236);
            } else {
                p(l, "shirt", "torso", 0, 0.4, 0.108, 0.1, 0.2, 0.05);
                p(l, "acc", "torso", 0, 0.37, 0.122, 0.036, 0.24, 0.03);
            }
            for (String n : new String[] {"L", "R"}) {
                int s = "L".equals(n) ? 1 : -1;
                p(l, dr ? "acc" : "suit", "sh" + n, 0, -0.02, 0, 0.125, 0.13, 0.13);
                p(l, "suit", "sh" + n, 0, -0.15, 0, 0.108, 0.3, 0.115);
                p(l, "suit", "el" + n, 0, -0.125, 0, 0.092, 0.27, 0.097);
                p(l, dr ? "acc" : "shirt", "el" + n, 0, -0.245, 0, 0.096, 0.035, 0.1);
                p(l, dr ? "skin2" : "glove", "hd" + n, 0, -0.045, 0.004, 0.072, 0.1, 0.05);
                p(l, dr ? "skin2" : "glove", "hd" + n, -s * 0.012, -0.03, 0.034, 0.03, 0.065, 0.03);
                p(l, dr ? "suit" : "pants", "hp" + n, 0, -0.195, 0, 0.17, 0.53, 0.188);
                p(l, dr ? "suit" : "pants", "kn" + n, 0, -0.2, 0, 0.13, 0.47, 0.142);
                if (dr) {
                    p(l, "acc", "hp" + n, s * 0.072, -0.2, 0, 0.03, 0.42, 0.07);
                    p(l, "acc", "kn" + n, s * 0.055, -0.19, 0, 0.028, 0.38, 0.06);
                }
                p(l, "shoe", "ft" + n, 0, -0.05, 0.06, 0.105, 0.09, 0.27);
            }
        }
        // 頭：眼睛、眉毛、鼻子、嘴、耳朵、頭髮（橢圓球）
        p(HEAD, "skin", "head", 0, 0.13, 0.008, 0.096, 0.122, 0.108);
        p(HEAD, "hair", "head", 0, 0.158, -0.016, 0.101, 0.104, 0.108);
        for (int s = -1; s <= 1; s += 2) {
            p(HEAD, "white", "head", s * 0.036, 0.142, 0.096, 0.0175, 0.0115, 0.0135);
            p(HEAD, "eye", "head", s * 0.036, 0.142, 0.1035, 0.0085, 0.0095, 0.0085);
            p(HEAD, "hair", "head", s * 0.037, 0.167, 0.1, 0.021, 0.0045, 0.009);
            p(HEAD, "skin", "head", s * 0.097, 0.13, 0.004, 0.012, 0.027, 0.018);
        }
        p(HEAD, "skin", "head", 0, 0.117, 0.115, 0.0125, 0.021, 0.0155);
        // 微笑：中間低、兩邊嘴角往上
        p(HEAD, "mouth", "head", 0, 0.0785, 0.104, 0.017, 0.006, 0.008);
        for (int s = -1; s <= 1; s += 2) {
            p(HEAD, "mouth", "head", s * 0.0175, 0.0805, 0.1015, 0.0095, 0.0052, 0.008);
            p(HEAD, "mouth", "head", s * 0.0265, 0.0855, 0.0975, 0.006, 0.0055, 0.007);
        }
        p(CAPP, "cap", "head", 0, 0.172, 0.0, 0.114, 0.094, 0.122);
        CAPP.add(new Part("brim", "head", 0, 0.182, 0.142, 0.18, 0.018, 0.13, 0.12));
    }

    /** 圓角的單位方塊（超橢圓體，±0.5）：手臂、腿、軀幹都用它，近看不會是硬邊的方塊。 */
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
        Three.index(g, ix, ix.length);
        return g;
    }

    private static double pw(double v, double e) {
        return v == 0 ? 0 : Math.signum(v) * Math.pow(Math.abs(v), e);
    }

    private static final String[] SKIN = {"#e2b594", "#bb8562", "#e9c4a6", "#8f5f42", "#d6a27d", "#6f4a35"}, HAIR = {"#2a1d14", "#14110f", "#5a3b22", "#1b1512", "#7a5a34", "#100e0d"};

    PodiumPeople(PodiumScene S, Team[] teams, int[] nums, PodiumCue cue, boolean calm) {
        this.cue = cue;
        this.calm = calm;
        sl = cue.k;
        int lv = S.lv;
        Three.Material white = S.own(Three.lambert(Params.of().i("color", 0xffffff).get()));
        Three.Geometry kit = S.own(soft(lv < 1 ? 8 : 12, lv < 1 ? 12 : 20, 0.42)), ball = S.own(Three.sphere(1, lv < 1 ? 12 : 18, lv < 1 ? 9 : 14)),
                cap = S.own(Three.spherePart(1, lv < 1 ? 14 : 22, 8, 0, Math.PI * 2, 0, Math.PI * 0.5));
        Map<String, Slots> map = new LinkedHashMap<>();
        for (int k = 0; k < 6; k++) {
            Man m = new Man();
            m.r = k % 3;
            m.staff = k >= 3;
            Team t = teams[m.r];
            int no = CarNumber.original(t, nums[m.r]); // 長相照車手原本的車號，換車號不會換一張臉
            int id = m.staff ? k : (t.nums[0] * 7 + no * 3) % SKIN.length;
            Three.Color skin = col(SKIN[id]);
            m.pal.put("skin", skin);
            m.pal.put("skin2", skin);
            m.pal.put("hair", col(HAIR[(id * 5 + no) % HAIR.length]));
            m.pal.put("eye", col("#1c1512"));
            m.pal.put("white", col("#e9e6e0"));
            m.pal.put("mouth", col("#7d3b34"));
            m.pal.put("shoe", col(m.staff ? "#101215" : "#1a1d22"));
            m.pal.put("dark", col("#15181d"));
            m.pal.put("suit", col(m.staff ? "#26303f" : t.base));
            m.pal.put("pants", col("#1b222d"));
            m.pal.put("shirt", col("#e6e8ec"));
            m.pal.put("glove", col("#eceef1"));
            m.pal.put("acc", col(m.staff ? "#c69a3e" : t.acc));
            m.pal.put("cap", col(t.base));
            m.pal.put("brim", col(t.acc));
            S.root.add(m.rig.root);
            List<Part> parts = new ArrayList<>(m.staff ? STAFF : DRIVER);
            parts.addAll(HEAD);
            if (!m.staff) parts.addAll(CAPP);
            for (Part pt : parts) {
                String g = HEAD.contains(pt) ? "ball" : "cap".equals(pt.key) ? "cap" : "kit";
                Slots s = map.computeIfAbsent(g, q -> new Slots());
                s.man.add(m);
                s.ck.add(pt.key);
                Js.push(s.objs, m.rig.bone(pt.bone));
                Js.push(s.locals, Three.matrixTRS(pt.px, pt.py, pt.pz, pt.rx, 0, 0, pt.sx, pt.sy, pt.sz));
            }
            if (!m.staff) { // 胸前與背後的車號
                Three.Texture tx = S.own(CarModel.numberTex(nums[m.r], t));
                Three.Material nm = S.own(Three.lambert(Params.of().o("map", tx).b("transparent", true).b("polygonOffset", true).n("polygonOffsetFactor", -2).n("polygonOffsetUnits", -2).get()));
                Three.Geometry pl = S.own(Three.plane(1, 1));
                Three.Mesh a = Three.mesh(pl, nm), b = Three.mesh(pl, nm);
                a.getScale().set(0.1, 0.1, 1);
                a.getPosition().set(0.085, 0.275, 0.128);
                b.getScale().set(0.24, 0.24, 1);
                b.getPosition().set(0, 0.24, -0.128);
                b.getRotation().setY(Math.PI);
                m.rig.torso.add(a);
                m.rig.torso.add(b);
            }
            men.add(m);
            paths(m);
        }
        for (Map.Entry<String, Slots> e : map.entrySet()) {
            Slots s = e.getValue();
            Three.Geometry g = "ball".equals(e.getKey()) ? ball : "cap".equals(e.getKey()) ? cap : kit;
            s.im = S.own(Three.instanced(g, white, s.man.size()));
            s.im.setFrustumCulled(false);
            s.im.setCastShadow(lv >= 2);
            s.im.setReceiveShadow(lv >= 2);
            for (int i = 0; i < s.man.size(); i++) s.im.setColorAt(i, s.man.get(i).pal.get(s.ck.get(i)));
            S.root.add(s.im);
            slots.add(s);
        }
        if (lv < 2) { // 沒有即時陰影時：腳下一塊柔和的影子
            Three.Texture bt = S.own(S.radial("rgba(0,0,0,.55)", "rgba(0,0,0,0)"));
            Three.Material bm = S.own(Three.basic(Params.of().o("map", bt).b("transparent", true).b("depthWrite", false).get()));
            Three.Geometry bg = S.own(Three.plane(0.85, 0.7));
            bg.rotateX(-Math.PI / 2);
            for (int k = 0; k < 6; k++) {
                blobs[k] = Three.mesh(bg, bm);
                S.root.add(blobs[k]);
            }
        }
    }

    static Three.Color col(String hex) {
        return Three.color(hex).convertSRGBToLinear();
    }

    /** 地面高度（舞台、台階、階梯）。 */
    static double ground(double x, double z) {
        for (int r = 0; r < 3; r++) {
            double dx = x - X[r];
            if (Math.abs(dx) <= HW && Math.abs(z) <= HD) return ST + H[r];
            int n = RISERS[r] - 1;
            double d = r == 0 ? -z - HD : (r == 1 ? -dx : dx) - HW;
            if (d > 0 && d <= n * TREAD && (r == 0 ? Math.abs(dx) <= HW : Math.abs(z) <= HD)) return ST + H[r] * (RISERS[r] - Math.ceil(d / TREAD)) / RISERS[r];
        }
        return ST;
    }

    /** 重看典禮：換一份時間表（重排路線，模型不用重做）。 */
    void recue(PodiumCue c) {
        cue = c;
        sl = c.k;
        idle = -1;
        for (Man m : men) paths(m);
    }

    // ================= 走路的路線 =================
    private void paths(Man m) {
        int r = m.r;
        double d = cue.step;
        if (!m.staff) {
            int n = RISERS[r] - 1;
            double up = H[r] / RISERS[r];
            if (r == 0) { // 冠軍從背板中間的門走出來，從後面的階梯上去
                double z0 = -HD - n * TREAD;
                m.w = new PodiumWalk(0, ST, z0 - 1.5, 0, d).at(cue.walk[0]).flat(0, z0 - 0.25, d);
                for (int i = 1; i <= n; i++) m.w.to(0, ST + up * i, z0 + (i - 0.5) * TREAD - 0.06, 0, d * 1.08);
                m.w.to(0, ST + H[0], -HD + 0.2, 0, d * 1.08).stand(0, ST + H[0], ZS, 0, d);
            } else { // 亞軍從左邊、季軍從右邊
                double s = r == 1 ? -1 : 1, yw = -s * Math.PI / 2, e = X[r] + s * (HW + n * TREAD);
                m.w = new PodiumWalk(s * 5.0, ST, 0, yw, d).at(cue.walk[r]).flat(e + s * 0.26, 0, d);
                for (int i = 1; i <= n; i++) m.w.to(e - s * ((i - 0.5) * TREAD - 0.06), ST + up * i, 0, yw, d * 1.08);
                m.w.to(X[r] + s * (HW - 0.2), ST + H[r], 0, yw, d * 1.08).to(X[r] + s * 0.12, ST + H[r], ZS * 0.5, yw * 0.6, d).stand(X[r], ST + H[r], ZS, 0, d);
            }
            m.arr = m.w.done() - d * 0.7;
            double ph = SIDE[r] * PHI;
            m.w.at(cue.put + 0.1 * sl).stand(X[r], ST + H[r], ZS, ph, 0.22 * sl).at(cue.grab + 0.38 * sl).stand(X[r], ST + H[r], ZS, 0, 0.22 * sl);
        } else {
            double s = r == 1 ? -1 : 1, gx = X[r] + s * (r == 0 ? 0.36 : 0.42), gz = 1.0, fx = X[r] - gx, fz = ZS - gz, yw = Math.atan2(fx, fz), sd = d, st = 0.36;
            double ox = r == 0 ? 3.9 : s * 5.3, oz = r == 0 ? 2.2 : 1.6;
            // 剛好在交獎盃前走到（介紹車手的近景才不會被擋住；冠軍盃從右邊來，介紹亞軍時鏡頭看左邊）
            int n = r == 0 ? PodiumWalk.steps(ox, oz, 1.35, 1.95) + PodiumWalk.steps(1.35, 1.95, gx, gz) : PodiumWalk.steps(ox, oz, gx, gz);
            m.w = new PodiumWalk(ox, ST, oz, Math.atan2(-ox, -oz), sd).at(cue.kind == 2 ? -30 : cue.give[r] - 0.55 * sl - n * sd - 2 * st);
            if (r == 0) m.w.flat(1.35, 1.95, sd);
            m.w.flat(gx, gz, sd).stand(gx, ST, gz, yw, st);
            m.w.at(cue.give[r] + 0.75 * sl);
            if (r == 0) m.w.flat(1.35, 1.95, sd);
            m.w.flat(ox, oz, sd).stand(ox, ST, oz, Math.atan2(-ox, -oz), st);
        }
    }

    // ================= 每格 =================
    /** 緩衝：頭尾的速度與加速度都是 0（五次曲線），動作自然地起步與停下。 */
    private static double sm(double k) {
        k = k < 0 ? 0 : k > 1 ? 1 : k;
        return k * k * k * (k * (k * 6 - 15) + 10);
    }

    /** 從 a 開始、花 d 秒由 0 到 1。 */
    private static double up(double t, double a, double d) {
        return sm((t - a) / d);
    }

    private static double win(double t, double a, double b, double f) {
        return up(t, a, f) * (1 - up(t, b - f, f));
    }

    private static void mix(double[] o, double x, double y, double z, double k) {
        o[0] += (x - o[0]) * k;
        o[1] += (y - o[1]) * k;
        o[2] += (z - o[2]) * k;
    }

    private static void toWorld(Man m, double x, double y, double z, double[] o) {
        double c = Math.cos(m.b[3]), s = Math.sin(m.b[3]);
        o[0] = m.b[0] + x * c + z * s;
        o[1] = m.b[1] + y;
        o[2] = m.b[2] - x * s + z * c;
    }

    private static void toLocal(Man m, double[] w, double[] o) {
        double c = Math.cos(m.b[3]), s = Math.sin(m.b[3]), dx = w[0] - m.b[0], dz = w[2] - m.b[2];
        double y = w[1] - m.b[1];
        o[0] = dx * c - dz * s;
        o[1] = y;
        o[2] = dx * s + dz * c;
    }

    /** 小桌上的位置（世界座標）：lat = 桌面橫向（+ = 後面）、f = 離車手多遠。 */
    static void table(int r, double lat, double f, double[] o) {
        double ph = SIDE[r] * PHI, s = SIDE[r];
        o[0] = X[r] + Math.sin(ph) * f + Math.cos(ph) * lat * s;
        o[1] = ST + H[r] + TABLE;
        o[2] = ZS + Math.cos(ph) * f - Math.sin(ph) * lat * s;
    }

    private final double[][] cupP = new double[3][4], botP = new double[3][3], botA = new double[3][3];
    private final double[] w1 = new double[3], w2 = new double[3], w3 = new double[3];

    /** 典禮結束後把香檳放回桌上、拿起獎盃要幾秒。 */
    double settle() {
        return cue.pop + 0.35 * sl - cue.put;
    }

    /**
     * 這一刻（典禮時間 t）的所有人、獎盃、瓶子。
     *
     * @param it 結算待機已經過了幾秒（負的 = 典禮中）：車手的時間表從噴香檳倒回「獎盃在胸前」（同一套動作倒著走：放下香檳、轉身、拿起獎盃），
     *           之後站著呼吸、轉頭、輪流揮手。cut = 略過或沒有典禮：直接是最後的樣子
     */
    void tick(double t, double it, boolean cut) {
        idle = it;
        tp = it < 0 ? t : cut ? cue.put : Math.max(cue.put, cue.pop + 0.35 * sl - it);
        wt = it < 0 ? -1 : cut ? it + 1.2 : it - settle();
        for (Man m : men) base(m, t);
        for (int r = 0; r < 3; r++) props(r, t);
        for (Man m : men) {
            if (m.staff) staff(m, t);
            else driver(m, t);
            finish(m);
        }
        for (Slots s : slots) Three.instFromParts(s.im, s.objs, s.locals);
        for (int r = 0; r < 3; r++) {
            cups[r].getPosition().set(cupP[r][0], cupP[r][1], cupP[r][2]);
            cups[r].getRotation().setY(cupP[r][3]);
            double[] b = botP[r], a = botA[r];
            bottles[r].getPosition().set(b[0], b[1], b[2]);
            Three.quatUp(bottles[r], a[0], a[1], a[2]);
            for (int i = 0; i < 3; i++) {
                mouth[r][i] = b[i] + a[i] * BOTTLE;
                mouth[r][i + 3] = a[i];
            }
        }
    }

    /** 走路：身體中心、兩隻腳，和站著／走路的基本姿勢。 */
    private void base(Man m, double t) {
        double w0 = m.staff ? t : tp;
        m.w.body(w0, m.b);
        m.w.foot(0, w0, m.ft, 0);
        m.w.foot(1, w0, m.ft, 5);
        for (int k = 0; k < 2; k++) {
            double[] f = k == 0 ? m.fl : m.fr;
            w1[0] = m.ft[k * 5];
            w1[1] = m.ft[k * 5 + 1];
            w1[2] = m.ft[k * 5 + 2];
            toLocal(m, w1, f);
            f[3] = m.ft[k * 5 + 4];
            f[4] = Math.atan2(Math.sin(m.ft[k * 5 + 3] - m.b[3]), Math.cos(m.ft[k * 5 + 3] - m.b[3]));
        }
        Pose P = m.P;
        double w = m.b[4], id = m.r + (m.staff ? 3 : 0), br = calm ? 0 : Math.sin(t * 1.7 + id * 1.9), still = calm || idle < 0 ? 0 : up(idle, 0.5, 2.5);
        P.lean = 0.02 + 0.05 * w + 0.012 * br * still;
        P.side = 0.028 * still * Math.sin(t * 0.43 + id * 2.3); // 待機：重心慢慢左右換
        P.twist = 0.1 * (m.fl[2] - m.fr[2]) * w + 0.05 * still * Math.sin(t * 0.31 + id * 1.3);
        P.hp = 0.02 - 0.03 * still;
        P.hy = calm ? 0 : 0.1 * Math.sin(t * 0.7 + id * 2.1) + still * 0.3 * turn(t * 0.16 + id * 0.37);
        Human.set3(P.L, 0.27, 0.8, 0.06 + 0.5 * m.fr[2] * w);
        Human.set3(P.R, -0.27, 0.8, 0.06 + 0.5 * m.fl[2] * w);
        Human.set3(P.Lp, 1, -0.2, -0.8);
        Human.set3(P.Rp, -1, -0.2, -0.8);
        m.hipY = 0.955 + (0.004 + 0.003 * still) * br - 0.012 * w;
        m.gripL = m.gripR = false;
    }

    /** 轉頭：看一邊停一下、再看另一邊（−1..1，一輪是 1）。 */
    private static double turn(double p) {
        p -= Math.floor(p);
        return p < 0.12 ? sm(p / 0.12) : p < 0.36 ? 1 : p < 0.56 ? 1 - 2 * sm((p - 0.36) / 0.2) : p < 0.8 ? -1 : -1 + sm((p - 0.8) / 0.2);
    }

    /** 待機時輪流揮手的程度 0–1（一次約 3 秒，每人隔 11 秒）。 */
    private double wave(int r) {
        if (calm || wt < 0) return 0;
        double p = wt - 0.4 - new double[] {0, 7.2, 3.6}[r];
        if (p < 0) return 0;
        p -= Math.floor(p / 11) * 11;
        return win(p, 0, 3.2, 0.6);
    }

    /** 獎盃與瓶子的位置：頒獎人員拿著 → 交接點 → 車手胸前 → 舉高 → 桌上；瓶子在桌上 → 胸前搖 → 噴。t 只用在來回晃動，流程看 tp。 */
    private void props(int r, double t) {
        Man d = men.get(r), s = men.get(r + 3);
        double g = cue.give[r], ra = cue.raise[r];
        double[] c = cupP[r];
        // 頒獎人員胸前
        toWorld(s, 0, 1.0, 0.36, w1);
        // 交接點：台階前緣上方
        w2[0] = X[r] + (r == 1 ? -0.12 : r == 2 ? 0.12 : 0.07);
        w2[1] = ST + H[r] + 1.14 - (r == 0 ? 0.24 : GY[r]); // 站在地上的頒獎人員伸得到的高度
        w2[2] = 0.66;
        double k = up(tp, g - 0.55 * sl, 0.55 * sl);
        Human.lerp3(c, w1, w2, k);
        // 車手胸前；待機揮手時移到左手那一邊
        double wv = wave(r);
        double pump = calm ? 0 : 0.02 * Math.sin((t - ra) * 6) * win(tp, ra + 0.6 * sl, cue.put, 0.4) - dip(r, t);
        k = up(tp, g + 0.3 * sl, 0.6 * sl);
        double hi = high(r);
        double arc = 4 * hi * (1 - hi);
        toWorld(d, 0.07 * wv, CARRY[r] - 0.02 * wv + (2.015 - GY[r] - CARRY[r]) * hi + pump, 0.34 - 0.24 * hi + 0.1 * arc, w1);
        mix(c, w1[0], w1[1], w1[2], k);
        // 桌上
        table(r, 0.115, 0.53, w1);
        k = up(tp, cue.put + 0.55 * sl, 0.5 * sl);
        mix(c, w1[0], w1[1] + 0.12 * 4 * k * (1 - k), w1[2], k);
        c[3] = tp < g + 0.3 * sl ? 0 : tp > cue.grab ? SIDE[r] * PHI : d.b[3];
        // 瓶子
        double[] b = botP[r], a = botA[r];
        table(r, -0.13, 0.46, b);
        Human.set3(a, 0, 1, 0);
        double lift = up(tp, cue.grab + 0.3 * sl, 0.45 * sl);
        if (lift <= 0) return;
        double sp = up(tp, cue.pop - 0.1, 0.35 * sl), sh = calm || idle >= 0 ? 0 : win(tp, cue.grab + 0.65 * sl, cue.pop, 0.25);
        double az = 0.62 * Math.sin((t - cue.pop) * 1.5 + r * 1.3) + (r == 1 ? 0.35 : r == 2 ? -0.35 : 0), el = 0.95 + 0.16 * Math.sin((t - cue.pop) * 2.1 + r);
        double jig = calm ? 0 : 0.02 * Math.sin(t * 24 + r) * sp;
        double lx = 0.03 + 0.035 * Math.sin(az) * sp, ly = 1.1 + 0.15 * sp + 0.055 * sh * Math.sin(t * 17) + jig, lz = 0.33 - 0.015 * sp;
        toWorld(d, lx, ly, lz, w1);
        mix(b, w1[0], w1[1], w1[2], lift);
        double ax = 0.12 * (1 - sp) + Math.sin(az) * Math.cos(el) * sp, ay = 0.95 * (1 - sp) + Math.sin(el) * sp, zz = 0.25 * (1 - sp) + Math.cos(az) * Math.cos(el) * sp;
        double cy = Math.cos(d.b[3]), sy = Math.sin(d.b[3]);
        double vx = ax * cy + zz * sy, vz = -ax * sy + zz * cy;
        a[0] = vx * lift;
        a[1] = 1 + (ay - 1) * lift;
        a[2] = vz * lift;
        double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        for (int i = 0; i < 3; i++) a[i] /= l;
    }

    /** 獎盃舉高的程度 0–1；待機時不再舉高（倒回去時直接停在胸前）。 */
    private double high(int r) {
        return idle >= 0 ? 0 : up(tp, cue.raise[r], 0.65 * sl) * (1 - up(tp, cue.put, 0.55 * sl));
    }

    /** 兩手握住（世界座標的握點，k = 0 自然放、1 完全握住）。 */
    private void hold(Man m, double[] wl, double[] wr, double k) {
        toLocal(m, wl, w3);
        mix(m.P.L, w3[0], w3[1], w3[2], k);
        toLocal(m, wr, w3);
        mix(m.P.R, w3[0], w3[1], w3[2], k);
        if (k > 0.9999) {
            m.gripL = m.gripR = true;
            System.arraycopy(wl, 0, m.tL, 0, 3);
            System.arraycopy(wr, 0, m.tR, 0, 3);
        }
    }

    private final double[] hl = new double[3], hr = new double[3], bl = new double[3], brr = new double[3];

    private void driver(Man m, double t) {
        int r = m.r;
        Pose P = m.P;
        double g = cue.give[r];
        // 介紹字幕時揮手（冠軍兩手都舉）；到台上站好才開始，換下一位之前放下
        double on = Math.max(cue.cap0[r] + 0.3, m.arr), w = cue.kind == 2 ? 0 : win(tp, on, Math.max(on + 1.1, cue.cap1[r]), 0.45) * (1 - up(tp, g - 0.8 * sl, 0.3 * sl));
        double wv = calm ? 0 : Math.sin(t * 7.2 + r);
        if (w > 0) {
            mix(P.R, -0.36 + 0.09 * wv, 1.98, 0.16, w);
            Human.set3(P.Rp, -1, -0.1, -0.3);
            if (r == 0) {
                mix(P.L, 0.36 - 0.05 * wv, 1.98, 0.16, w);
                Human.set3(P.Lp, 1, -0.1, -0.3);
            }
            P.hp -= 0.06 * w;
            P.side += (r == 0 ? 0 : 0.03) * w;
        }
        // 接獎盃：彎腰伸手；放桌上、拿瓶子時也稍微彎腰
        double reach = win(tp, g - 0.6 * sl, g + 0.95 * sl, 0.5 * sl), tb = win(tp, cue.put + 0.45 * sl, cue.grab + 0.8 * sl, 0.35 * sl);
        P.lean += 0.42 * reach + 0.24 * tb;
        P.hp += 0.2 * reach + 0.28 * tb;
        double hi = high(r), sp = up(tp, cue.pop - 0.1, 0.35 * sl);
        P.lean -= 0.07 * hi + 0.05 * sp;
        P.hp -= 0.22 * hi + 0.12 * sp;
        double k = up(tp, g - 0.5 * sl, 0.48 * sl);
        if (k > 0) {
            double[] c = cupP[r];
            double cy = Math.cos(m.b[3]), sy = Math.sin(m.b[3]);
            Human.set3(hl, c[0] + GX[r] * cy, c[1] + GY[r], c[2] - GX[r] * sy);
            Human.set3(hr, c[0] - GX[r] * cy, c[1] + GY[r], c[2] + GX[r] * sy);
            double q = up(tp, cue.grab, 0.28 * sl);
            double[] b = botP[r], a = botA[r];
            // 瓶子的左右方向：瓶身方向 × 車手的前方
            double fx = sy, fz = cy, nx = a[1] * fz, ny = a[2] * fx - a[0] * fz, nz = -a[1] * fx, l = Math.max(1e-6, Math.sqrt(nx * nx + ny * ny + nz * nz));
            nx /= l;
            ny /= l;
            nz /= l;
            Human.set3(brr, b[0] + a[0] * 0.09 - nx * 0.068, b[1] + a[1] * 0.09 - ny * 0.068, b[2] + a[2] * 0.09 - nz * 0.068);
            Human.set3(bl, b[0] + a[0] * 0.275 + nx * 0.04, b[1] + a[1] * 0.275 + ny * 0.04, b[2] + a[2] * 0.275 + nz * 0.04);
            mix(hl, bl[0], bl[1], bl[2], q);
            mix(hr, brr[0], brr[1], brr[2], q);
            hold(m, hl, hr, k);
            if (q > 0 && q < 1) m.gripL = m.gripR = false;
            Human.set3(P.Lp, 1, -0.55 + 0.4 * hi, -0.35);
            Human.set3(P.Rp, -1, -0.55 + 0.4 * hi, -0.35);
            double v = wave(r);
            if (v > 0) { // 待機：左手抱著獎盃，右手揮
                m.gripR = false;
                mix(P.R, -0.37 + 0.09 * wv, 1.9, 0.18, v);
                Human.set3(P.Rp, -1, -0.55 + 0.45 * v, -0.35);
                P.hp -= 0.05 * v;
            }
        }
        // 開心地彈一彈（膝蓋彎，腳不離地）
        if (!calm) {
            m.hipY -= dip(r, t);
            P.twist += 0.22 * sp * Math.sin((t - cue.pop) * 1.5 + r * 1.3);
        }
    }

    /** 開心地彈一彈時臀部降低多少（獎盃跟著一起上下，手臂的長度才夠）。 */
    private double dip(int r, double t) {
        if (calm) return 0;
        double j = idle >= 0 ? 0 : win(tp, cue.raise[r] + 0.5 * sl, cue.put, 0.4) * 0.6;
        j += up(tp, cue.pop - 0.1, 0.35 * sl);
        return j * (0.03 + 0.03 * Math.sin(t * 6.8 + r * 2));
    }

    private void staff(Man m, double t) {
        int r = m.r;
        double g = cue.give[r], k = 1 - up(tp, g + 0.3 * sl, 0.3 * sl);
        Pose P = m.P;
        double reach = win(tp, g - 0.6 * sl, g + 0.7 * sl, 0.45 * sl);
        P.lean += (r == 0 ? 0.1 : 0.16) * reach;
        P.hp -= 0.25 * reach * (r == 0 ? 1 : 0.6);
        // 交出去之後走到旁邊拍手；待機時慢慢停下
        double cl = up(tp, Math.max(g + 0.9 * sl, cue.raise[2]), 0.4 * sl) * (idle < 0 ? 1 : 1 - up(idle, 1.5, 1.2));
        if (cl > 0) {
            double c = calm ? 0.5 : 0.5 + 0.5 * Math.sin(t * 13 + r * 2);
            mix(P.L, 0.045 + 0.07 * c, 1.27, 0.33, cl);
            mix(P.R, -0.045 - 0.07 * c, 1.27, 0.33, cl);
        }
        if (k > 0) {
            double[] c = cupP[r];
            double cy = Math.cos(m.b[3]), sy = Math.sin(m.b[3]);
            Human.set3(hl, c[0] + SGX * cy, c[1] + SGY, c[2] - SGX * sy);
            Human.set3(hr, c[0] - SGX * cy, c[1] + SGY, c[2] + SGX * sy);
            hold(m, hl, hr, k);
            Human.set3(P.Lp, 1, -0.7, -0.3);
            Human.set3(P.Rp, -1, -0.7, -0.3);
        }
    }

    /** 臀部高度限制在兩腿伸得到的範圍，套用骨架、手臂與腿。 */
    private void finish(Man m) {
        double h = m.hipY;
        for (int k = 0; k < 2; k++) {
            double[] f = k == 0 ? m.fl : m.fr;
            double dx = f[0] - (k == 0 ? 0.1 : -0.1), dz = f[2], ay = f[1] + 0.095 + 0.08 * Math.sin(f[3]);
            h = Math.min(h, ay + Math.sqrt(Math.max(0.01, 0.868 * 0.868 - dx * dx - dz * dz)));
        }
        m.P.h = h;
        ik.fore = Human.LO + PALM;
        ik.apply(m.rig, m.b[0], m.b[1], m.b[2], m.b[3], m.P, 0);
        ik.legs(m.rig, h, m.fl, m.fr);
        int i = men.indexOf(m);
        if (blobs[i] != null) {
            double y = Math.min(m.ft[1], m.ft[6]);
            blobs[i].getPosition().set(m.b[0], y + 0.012, m.b[2]);
        }
    }

    /** 測試用：{手與握點的最大距離, 著地的腳與地面的最大差距, 離地的腳穿進台階最深}（公尺），這一刻的值。 */
    double[] check() {
        double[] o = {0, 0, 0}, q = new double[3];
        for (Man m : men) {
            if (m.gripL) {
                Three.worldPoint(m.rig.hdL, 0, -PALM, 0, q);
                o[0] = Math.max(o[0], dist(q, m.tL));
            }
            if (m.gripR) {
                Three.worldPoint(m.rig.hdR, 0, -PALM, 0, q);
                o[0] = Math.max(o[0], dist(q, m.tR));
            }
            for (int k = 0; k < 2; k++) {
                Three.Obj3D ft = k == 0 ? m.rig.ftL : m.rig.ftR;
                boolean air = m.ft[k * 5 + 4] != 0;
                for (double z : new double[] {-0.07, 0.06, 0.19}) {
                    Three.worldPoint(ft, 0, -0.095, z, q);
                    double d = q[1] - ground(q[0], q[2]);
                    if (!air) o[1] = Math.max(o[1], Math.abs(d));
                    else o[2] = Math.max(o[2], -d);
                }
            }
        }
        return o;
    }

    private static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
