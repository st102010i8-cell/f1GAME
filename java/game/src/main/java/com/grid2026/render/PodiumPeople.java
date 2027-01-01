package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.People;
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
 * 拿起瓶子搖一搖再噴。獎盃與瓶子的位置先算好，手掌再貼到握點上（{@link Grasp}），所以手一直真的握著。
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
    /** 獎盃握點（杯身兩側）：高度、離中心多遠、杯壁往外斜的角度。 */
    /** 親吻獎盃的地方：比握點高多少、離中心多遠、杯子往外傾的角度（杯口的冠才不會碰到臉）。 */
    private static final double[] KY = {0.15, 0.09, 0.1}, KR = {0.118, 0.06, 0.155}, KP = {0.62, 0.4, 0.3};
    private static final double[] GY = {0.235, 0.17, 0.17}, GX = {0.102, 0.071, 0.114}, GB = {0.42, 0.1, 0.56};
    /** 拿在胸前時杯底的高度：大的拿低一點，不會擋住臉。 */
    private static final double[] CARRY = {0.9, 0.98, 1.08};
    /** 頒獎人員托著底座。 */
    private static final double SGY = 0.012, SGX = 0.092;
    static final double BOTTLE = 0.37;

    /** 一個人：0–2 車手（依名次）、3–5 頒獎人員（交給第 k−3 名）。 */
    private static final class Man {
        int r;
        boolean staff;
        final Rig rig = new Rig();
        Figure body;
        final Pose P = new Pose();
        PodiumWalk w;
        final double[] b = new double[5], ft = new double[10], fl = new double[5], fr = new double[5];
        final Map<String, Three.Color> pal = new HashMap<>();
        double hipY;
        /** 走上台站好的時間（車手）。 */
        double arr;
        /** 兩隻手：現在的握法、照著它做的程度（0 = 自然垂著）、是不是真的貼住了。 */
        final Grasp gL = new Grasp(true), gR = new Grasp(false);
        double kL, kR;
        boolean gripL, gripR;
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
    private double clock, idle = -1, tp, wt = -1;
    final Three.Obj3D[] cups = new Three.Obj3D[3], bottles = new Three.Obj3D[3];
    /** 每個瓶子的瓶口位置與方向（噴香檳用）。 */
    final double[][] mouth = new double[3][6];
    private final Three.Mesh[] blobs = new Three.Mesh[6];

    /** 膚色 id → 哪一張臉（lib/people.js 的八張）。 */
    private static final int[] FACE = {0, 7, 2, 1, 3, 4};
    private static final String[] SKIN = {"#c4926e", "#a87455", "#cc9f7c", "#80543a", "#b98463", "#64422f"}, HAIR = {"#2a1d14", "#14110f", "#5a3b22", "#1b1512", "#7a5a34", "#100e0d"};

    PodiumPeople(PodiumScene S, Team[] teams, int[] nums, PodiumCue cue, boolean calm) {
        this.cue = cue;
        this.calm = calm;
        sl = cue.k;
        int lv = S.lv;
        Three.Material white = S.own(Three.lambert(Params.of().i("color", 0xffffff).b("vertexColors", true).get()));
        Map<String, Slots> map = new LinkedHashMap<>();
        for (int k = 0; k < 6; k++) {
            Man m = new Man();
            m.r = k % 3;
            m.staff = k >= 3;
            Team t = teams[m.r];
            int who = CarNumber.who(t, nums[m.r]); // 長相照車手原本的車隊與車號：換車號、轉隊都不會換一張臉
            Team from = who < 0 ? t : Team.ALL[who / 2];
            int no = who < 0 ? nums[m.r] : from.nums[who % 2];
            int id = m.staff ? k : (from.nums[0] * 7 + no * 3) % SKIN.length;
            m.pal.put("cap", col(t.base));
            m.pal.put("brim", col(t.acc));
            S.root.add(m.rig.root);
            if (People.has()) {
                Three.Color skin = col(SKIN[id]), hair = col(HAIR[(id * 5 + no) % HAIR.length]);
                m.body = new Figure(m.rig, S.root, lv >= 2);
                if (m.staff) m.body.dress("formal", lv < 1 ? People.LOW : People.NEAR, lv, "neck,face,eyes,hair,hands,shoes", FACE[k], Params.of()
                        .o("skin", skin).o("hair", hair).o("hand", skin).o("dark", col("#e6e8ec")).get());
                else m.body.dress("suit", lv < 1 ? People.LOW : People.NEAR, lv, "neck,face,eyes,hands,shoes", FACE[id], Params.of()
                        .o("base", m.pal.get("cap")).o("leg", m.pal.get("cap")).o("acc", m.pal.get("brim")).o("dark", col("#15181d")).o("skin", skin).o("hair", hair).o("hand", skin).get());
                if (!m.staff) { // 胸前與背後的車號
                    Three.Material nm = S.own(Three.lambert(Params.of().o("map", S.own(CarModel.numberTex(nums[m.r], t))).b("transparent", true).b("skinning", true).b("polygonOffset", true).n("polygonOffsetFactor", -2).n("polygonOffsetUnits", -2).get()));
                    m.body.print(nm, 0.088, 1.27, 0.1, false);
                    m.body.print(nm, 0, 1.24, 0.24, true);
                }
                for (JSObject o : m.body.owned()) S.own(o);
            }
            List<Part> parts = m.staff ? List.of() : Human.CAP;
            for (Part pt : parts) {
                String g = pt.shape == null ? "" : pt.shape;
                Slots s = map.computeIfAbsent(g, q -> new Slots());
                s.man.add(m);
                s.ck.add("acc".equals(pt.key) ? "brim" : pt.key);
                Js.push(s.objs, m.rig.bone(pt.bone));
                Js.push(s.locals, Three.matrixTRS(pt.px, pt.py, pt.pz, pt.rx, 0, 0, pt.sx, pt.sy, pt.sz));
            }
            men.add(m);
            paths(m);
        }
        for (Map.Entry<String, Slots> e : map.entrySet()) {
            Slots s = e.getValue();
            Three.Geometry g = S.own(Body.make(e.getKey(), lv));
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

    /** 獎盃握點的中心、三個軸（左、上、前）。 */
    private final double[][] cupG = new double[3][3], cupA = new double[3][9];
    /** 舉獎盃的動作（每個車手）：舉高的程度、舉之前往下蓄力、舉高後一上一下、左右搖擺（−1..1）。 */
    private final double[] hiA = new double[3], gaA = new double[3], puA = new double[3], swA = new double[3];
    /** 親吻獎盃、踮腳、單手抱著握拳歡呼的程度、握拳的手舉高的程度。 */
    private final double[] kiA = new double[3], tiA = new double[3], fiA = new double[3], fyA = new double[3];
    private final double[] qt = new double[4], ax = new double[3], ay = new double[3], az3 = new double[3];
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
        clock = t;
        idle = it;
        tp = it < 0 ? t : cut ? cue.put : Math.max(cue.put, cue.pop + 0.35 * sl - it);
        wt = it < 0 ? -1 : cut ? it + 1.2 : it - settle();
        for (int r = 0; r < 3; r++) motion(r);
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
            double[] A = cupA[r];
            Human.set3(ax, A[0], A[1], A[2]);
            Human.set3(ay, A[3], A[4], A[5]);
            Human.set3(az3, A[6], A[7], A[8]);
            Grasp.quat(ax, ay, az3, qt);
            cups[r].getQuaternion().set(qt[0], qt[1], qt[2], qt[3]);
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
        if (!m.staff) { // 踮腳
            m.ft[4] += 0.42 * tiA[m.r];
            m.ft[9] += 0.42 * tiA[m.r];
        }
        for (int k = 0; k < 2; k++) {
            double[] f = k == 0 ? m.fl : m.fr;
            w1[0] = m.ft[k * 5];
            w1[1] = m.ft[k * 5 + 1];
            w1[2] = m.ft[k * 5 + 2];
            toLocal(m, w1, f);
            f[3] = m.ft[k * 5 + 4];
            f[4] = Math.atan2(Math.sin(m.ft[k * 5 + 3] - m.b[3]), Math.cos(m.ft[k * 5 + 3] - m.b[3]));
        }
        m.fl[4] += Human.TOE * (1 - m.b[4]);
        m.fr[4] -= Human.TOE * (1 - m.b[4]);
        Pose P = m.P;
        double w = m.b[4], id = m.r + (m.staff ? 3 : 0), br = calm ? 0 : Math.sin(t * 1.7 + id * 1.9), still = calm || idle < 0 ? 0 : up(idle, 0.5, 2.5);
        P.lean = 0.02 + 0.05 * w + 0.012 * br * still;
        P.side = 0.028 * still * Math.sin(t * 0.43 + id * 2.3); // 待機：重心慢慢左右換
        P.twist = 0.1 * (m.fl[2] - m.fr[2]) * w + 0.05 * still * Math.sin(t * 0.31 + id * 1.3);
        P.hp = 0.02 - 0.03 * still;
        P.hy = calm ? 0 : 0.1 * Math.sin(t * 0.7 + id * 2.1) + still * 0.3 * turn(t * 0.16 + id * 0.37);
        Human.set3(P.L, 0.27, 0.85, 0.06 + 0.5 * m.fr[2] * w);
        Human.set3(P.R, -0.27, 0.85, 0.06 + 0.5 * m.fl[2] * w);
        Human.set3(P.Lp, 0.45, -0.2, -1);
        Human.set3(P.Rp, -0.45, -0.2, -1);
        m.hipY = 0.955 + (0.004 + 0.003 * still) * br - 0.012 * w;
        // 走路時骨盆跟著腳轉、重心移到踩地的腳；待機時重心換到一隻腳上，膝蓋一鬆一緊
        P.pel = clamp(0.35 * (m.fr[2] - m.fl[2]), 0.2) * w;
        P.hx = w * clamp(0.25 * (m.fr[1] - m.fl[1]), 0.02) + 0.03 * still * Math.sin(t * 0.43 + id * 2.3);
        P.hy -= 0.7 * P.twist;
        m.kL = m.kR = 0;
        m.gripL = m.gripR = false;
    }

    private static double clamp(double v, double a) {
        return Math.max(-a, Math.min(a, v));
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
        double wv = Math.max(wave(r), fiA[r]), hi = hiA[r], sw = swA[r], arc = 4 * hi * (1 - hi);
        k = up(tp, g + 0.3 * sl, 0.6 * sl);
        toWorld(d, 0.07 * wv + 0.07 * sw, CARRY[r] - 0.02 * wv - 0.09 * gaA[r] + (2.075 - GY[r] - CARRY[r]) * hi - 0.05 * puA[r] - drop(r) - sprayDip(r, t), 0.34 - 0.18 * hi + 0.1 * arc, w1);
        double pt = KP[r] * kiA[r];
        if (kiA[r] > 0) { // 親吻：杯身靠到嘴邊
            toWorld(d, 0, 1.585 - KY[r] * Math.cos(pt) + KR[r] * Math.sin(pt) - GY[r], 0.215 + KY[r] * Math.sin(pt) + KR[r] * Math.cos(pt), w2);
            mix(w1, w2[0], w2[1], w2[2], kiA[r]);
        }
        mix(c, w1[0], w1[1], w1[2], k);
        // 桌上
        table(r, 0.115, 0.53, w1);
        k = up(tp, cue.put + 0.55 * sl, 0.5 * sl);
        mix(c, w1[0], w1[1] + 0.12 * 4 * k * (1 - k), w1[2], k);
        c[3] = tp < g + 0.3 * sl ? 0 : tp > cue.grab ? SIDE[r] * PHI : d.b[3] + 0.25 * sw;
        double cy = Math.cos(c[3]), sy = Math.sin(c[3]), cf = Math.cos(0.17 * sw), sf = Math.sin(0.17 * sw);
        double[] A = cupA[r], G = cupG[r];
        A[0] = cf * cy;
        A[1] = -sf;
        A[2] = -cf * sy;
        A[3] = sf * cy;
        A[4] = cf;
        A[5] = -sf * sy;
        A[6] = sy;
        A[7] = 0;
        A[8] = cy;
        if (pt > 0) { // 往外傾：上、前兩個軸繞著左右的軸轉
            double cp = Math.cos(pt), sp = Math.sin(pt);
            for (int i = 3; i < 6; i++) {
                double u = A[i], f = A[i + 3];
                A[i] = u * cp + f * sp;
                A[i + 3] = f * cp - u * sp;
            }
        }
        Human.set3(G, c[0], c[1] + GY[r], c[2]);
        for (int i = 0; i < 3; i++) c[i] = G[i] - A[3 + i] * GY[r];
        // 瓶子
        double[] b = botP[r], a = botA[r];
        table(r, -0.13, 0.46, b);
        Human.set3(a, 0, 1, 0);
        double lift = up(tp, cue.grab + 0.35 * sl, 0.45 * sl);
        if (lift <= 0) return;
        double sp = up(tp, cue.pop - 0.1, 0.35 * sl), sh = shake(), e = t - cue.pop;
        double az = 0.6 * Math.sin(e * 1.7 + r * 1.3) + (r == 1 ? 0.25 : r == 2 ? -0.25 : 0), el = 0.9 + 0.2 * Math.sin(e * 2.3 + r);
        // 搖的時候沿著瓶身上下；噴的時候手用力，瓶子會抖
        double sx = 0.3, syy = 0.9, sz = 0.32, js = 0.05 * sh * Math.sin(t * 21 + r), jig = calm ? 0 : 0.012 * Math.sin(t * 24 + r) * sp;
        double lx = (1 - sp) * (-0.06 + sx * js) + sp * (0.02 + 0.08 * Math.sin(az)), ly = (1 - sp) * (1.0 + syy * js) + sp * (1.17 + 0.07 * Math.sin(e * 2.3 + r)) + jig - sprayDip(r, t);
        toWorld(d, lx, ly, (1 - sp) * (0.3 + sz * js) + sp * 0.27, w1);
        mix(b, w1[0], w1[1], w1[2], lift);
        double ax = sx * (1 - sp) + Math.sin(az) * Math.cos(el) * sp, ay = syy * (1 - sp) + Math.sin(el) * sp, zz = sz * (1 - sp) + Math.cos(az) * Math.cos(el) * sp;
        double by = Math.cos(d.b[3]), bs = Math.sin(d.b[3]);
        double vx = ax * by + zz * bs, vz = -ax * bs + zz * by;
        a[0] = vx * lift;
        a[1] = 1 + (ay - 1) * lift;
        a[2] = vz * lift;
        double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        for (int i = 0; i < 3; i++) a[i] /= l;
    }

    /**
     * 舉獎盃的動作（4.0.0-alpha.72 重新編排）：親吻獎盃 → 蹲低蓄力 → 手臂伸直一口氣舉過頭、踮起腳 → 膝蓋一彎一蹬跟著歡呼、左右轉給觀眾看 →
     * 收回胸前用左手抱著，右手握拳歡呼。待機時不再舉（倒回去時直接停在胸前）。
     */
    private void motion(int r) {
        hiA[r] = gaA[r] = puA[r] = swA[r] = kiA[r] = tiA[r] = fiA[r] = fyA[r] = 0;
        if (idle >= 0) return;
        double a = cue.raise[r], u = tp - a, end = cue.put - cue.fist();
        hiA[r] = up(tp, a + 0.3 * sl, 0.4 * sl) * (1 - up(tp, end, 0.42 * sl));
        if (cue.kind != 2) {
            kiA[r] = up(tp, a - 1.15, 0.6) * (1 - up(tp, a - 0.1, 0.5));
            fiA[r] = win(tp, end + 0.1, cue.put + 0.35, 0.5);
        }
        if (calm) return;
        gaA[r] = sm(u / (0.34 * sl)) * (1 - sm((u - 0.34 * sl) / (0.26 * sl)));
        double p = u - 0.95 * sl, env = win(tp, a + 0.95 * sl, end + 0.1, 0.35);
        puA[r] = env * (0.5 - 0.5 * Math.cos(p * 7.4));
        swA[r] = env * Math.sin(p * 2.7) * (r == 1 ? -1 : 1);
        tiA[r] = Math.max(sm((u - 0.42 * sl) / (0.24 * sl)) * (1 - sm((u - 0.8 * sl) / (0.3 * sl))), env * 0.55 * sm(1 - 1.6 * puA[r]));
        fyA[r] = 0.5 - 0.5 * Math.cos((tp - end - 0.3) * 9.2);
    }

    /** 舉獎盃時臀部比站直低多少（蹲低是正的、踮腳是負的）；獎盃跟著身體一起上下，手臂保持伸直。 */
    private double drop(int r) {
        return 0.1 * gaA[r] + 0.075 * puA[r] - 0.075 * tiA[r] + 0.03 * fiA[r] * (1 - fyA[r]);
    }

    /** 搖香檳的程度。 */
    private double shake() {
        return calm || idle >= 0 ? 0 : win(tp, cue.grab + 0.8 * sl, cue.pop, 0.25);
    }

    /** 手照著 g 做，程度 k（疊在原本的握法上）；at 是世界座標。 */
    private void hand(Man m, Grasp g, double k) {
        if (k <= 0) return;
        Grasp o = g.left ? m.gL : m.gR;
        double w0 = g.left ? m.kL : m.kR, w = w0 + (1 - w0) * k;
        o.mix(g, k / w);
        if (g.left) {
            m.kL = w;
            m.gripL = k > 0.9999 || m.gripL && k < 1e-4;
        } else {
            m.kR = w;
            m.gripR = k > 0.9999 || m.gripR && k < 1e-4;
        }
    }

    private final Grasp tl = new Grasp(true), tr = new Grasp(false);

    /** 兩手的手掌貼著獎盃兩側：離中心 x、高度差 y、掌心往上的角度 b、手指往上的角度 e。A = 左、上、前三個軸。 */
    private void sides(double[] G, double[] A, double x, double y, double b, double e, double curl) {
        double cb = Math.cos(b), sb = Math.sin(b), ce = Math.cos(e), se = Math.sin(e);
        for (int s = 1; s >= -1; s -= 2) {
            Grasp g = s > 0 ? tl : tr;
            g.palm(G[0] + A[0] * x * s + A[3] * y, G[1] + A[1] * x * s + A[4] * y, G[2] + A[2] * x * s + A[5] * y,
                    A[6] * ce + A[3] * se, A[7] * ce + A[4] * se, A[8] * ce + A[5] * se,
                    -s * A[0] * cb + A[3] * sb, -s * A[1] * cb + A[4] * sb, -s * A[2] * cb + A[5] * sb, curl);
        }
    }

    /** 自己座標裡的手勢（揮手、拍手）。 */
    private Grasp free(Man m, Grasp g, double x, double y, double z, double fx, double fy, double fz, double nx, double ny, double nz) {
        double c = Math.cos(m.b[3]), s = Math.sin(m.b[3]);
        toWorld(m, x, y, z, w3);
        return g.palm(w3[0], w3[1], w3[2], fx * c + fz * s, fy, fz * c - fx * s, nx * c + nz * s, ny, nz * c - nx * s, -0.12);
    }

    private void driver(Man m, double t) {
        int r = m.r;
        Pose P = m.P;
        double g = cue.give[r];
        // 介紹字幕時揮手（冠軍兩手都舉）；到台上站好才開始，換下一位之前放下
        double on = Math.max(cue.cap0[r] + 0.3, m.arr), off = Math.min(Math.max(on + 1.1, cue.cap1[r]), g - 0.5 * sl), dn = Math.min(0.95, Math.max(0.3, (off - on) * 0.45));
        double w = cue.kind == 2 ? 0 : up(tp, on, Math.min(0.6, Math.max(0.2, (off - on) * 0.4))) * (1 - up(tp, off - dn, dn)), arc = 0.75 * w * (1 - w); // 手從旁邊畫弧線舉起、放下
        double wv = calm ? 0 : Math.sin(t * 7.2 + r);
        if (w > 0) {
            hand(m, free(m, tr, -0.37 - arc + 0.08 * wv, 2.0, 0.16, 0.22 * wv - 0.08, 1, 0.05, 0.1, 0, 1), w);
            double q = w * w; // 手肘：舉高時朝外，放下的途中朝下，手臂伸平時才不會翻過去
            Human.set3(P.Rp, -0.3 - 0.7 * q, -1 + 0.9 * q, -0.55 + 0.25 * q);
            if (r == 0) {
                hand(m, free(m, tl, 0.37 + arc - 0.05 * wv, 2.0, 0.16, 0.08 - 0.15 * wv, 1, 0.05, -0.1, 0, 1), w);
                Human.set3(P.Lp, 0.3 + 0.7 * q, -1 + 0.9 * q, -0.55 + 0.25 * q);
            }
            P.hp -= 0.06 * w;
            P.side += (r == 0 ? 0 : 0.03) * w;
        }
        // 接獎盃：彎腰伸手；放桌上、拿瓶子時也稍微彎腰
        double reach = win(tp, g - 0.6 * sl, g + 0.95 * sl, 0.5 * sl), tb = win(tp, cue.put + 0.45 * sl, cue.grab + 0.8 * sl, 0.35 * sl);
        P.lean += 0.42 * reach + 0.24 * tb;
        P.hp += 0.2 * reach + 0.28 * tb;
        double hi = hiA[r], sw = swA[r], sp = up(tp, cue.pop - 0.1, 0.35 * sl), sh = shake();
        P.lean += 0.2 * gaA[r] - 0.06 * hi + 0.03 * puA[r] + 0.03 * kiA[r] - 0.05 * fiA[r] + 0.07 * sh - 0.08 * sp;
        P.hp += 0.05 * gaA[r] - (0.16 + 0.2 * tiA[r]) * hi * (1 - 0.6 * Math.abs(sw)) + 0.16 * kiA[r] - 0.08 * fiA[r] + 0.08 * sh - 0.1 * sp;
        P.twist += 0.24 * sw + 0.16 * fiA[r] * (0.4 + 0.6 * fyA[r]);
        P.side -= 0.07 * sw;
        P.hy += 0.12 * sw;
        P.hx += 0.045 * sw;
        double k = up(tp, g - 0.5 * sl, 0.48 * sl);
        if (k > 0) {
            double[] b = botP[r], a = botA[r];
            double qr = up(tp, cue.grab, 0.3 * sl), ql = up(tp, cue.grab + 0.55 * sl, 0.35 * sl);
            sides(cupG[r], cupA[r], GX[r], 0, GB[r], 0.3 + 1.1 * hi, 0.16);
            hand(m, tl, k * (1 - up(tp, cue.grab, 0.3 * sl)));
            hand(m, tr, k);
            // 右手握瓶身下半，左手握瓶頸（拇指壓著瓶口）
            double c = Math.cos(m.b[3]), s = Math.sin(m.b[3]), rx = 1, rz = 0.45, lx = -1, lz = 0.3;
            if (qr > 0) hand(m, tr.bar(b[0] + a[0] * 0.07, b[1] + a[1] * 0.07, b[2] + a[2] * 0.07, a, 0.05, rx * c + rz * s, 0, rz * c - rx * s, 0.42), qr);
            if (ql > 0) hand(m, tl.bar(b[0] + a[0] * 0.3, b[1] + a[1] * 0.3, b[2] + a[2] * 0.3, a, 0.019, lx * c + lz * s, 0, lz * c - lx * s, 0.8), ql);
            mix(P.L, 0.3, 1.1, 0.24, win(tp, cue.grab - 0.1, cue.grab + 0.9 * sl, 0.25 * sl)); // 換手時左手停在桌面上方，不會穿過桌子
            Human.set3(P.Lp, 1, -0.75 + 0.6 * hi, -0.35);
            Human.set3(P.Rp, -1, -0.75 + 0.6 * hi, -0.35);
            double fi = fiA[r];
            if (fi > 0) { // 左手抱著獎盃，右手握拳上下揮
                Grasp q = free(m, tr, -0.36 - 0.02 * fyA[r], 1.56 + 0.42 * fyA[r] - drop(r), 0.3 - 0.1 * fyA[r], 0.1, 1, 0.3, 0.75, 0, 0.65);
                q.curl = 1.05;
                hand(m, q, fi);
                Human.set3(P.Rp, -1 + 0.4 * fi, -0.75 - 0.35 * fi, -0.35);
            }
            double v = wave(r);
            if (v > 0) { // 待機：左手抱著獎盃，右手揮
                hand(m, free(m, tr, -0.38 + 0.08 * wv, 1.93, 0.18, 0.22 * wv - 0.08, 1, 0.05, 0.1, 0, 1), v);
                Human.set3(P.Rp, -1, -0.55 + 0.45 * v, -0.35);
                P.hp -= 0.05 * v;
            }
        }
        if (!calm) { // 膝蓋跟著彎，腳不離地
            m.hipY -= drop(r) + sprayDip(r, t) + 0.02 * sh * (1 + Math.sin(t * 10.5 + r));
            double e = (t - cue.pop) * 1.7 + r * 1.3;
            P.twist += 0.3 * sp * Math.sin(e);
            P.side -= 0.07 * sp * Math.sin(e);
            P.hx += 0.045 * sp * Math.sin(e);
        }
    }

    /** 噴香檳時開心地彈一彈，臀部降低多少（瓶子跟著一起上下）。 */
    private double sprayDip(int r, double t) {
        return calm ? 0 : up(tp, cue.pop - 0.1, 0.35 * sl) * (0.03 + 0.03 * Math.sin(t * 6.8 + r * 2));
    }

    private void staff(Man m, double t) {
        int r = m.r;
        double g = cue.give[r], k = 1 - up(tp, g + 0.26 * sl, 0.5 * sl);
        Pose P = m.P;
        double reach = win(tp, g - 0.6 * sl, g + 0.7 * sl, 0.45 * sl);
        P.lean += (r == 0 ? 0.1 : 0.16) * reach;
        P.hp -= 0.25 * reach * (r == 0 ? 1 : 0.6);
        // 交出去之後走到旁邊拍手；待機時慢慢停下
        double cl = up(tp, Math.max(g + 0.9 * sl, cue.raise[2]), 0.4 * sl) * (idle < 0 ? 1 : 1 - up(idle, 1.5, 1.2));
        if (cl > 0) {
            double c = calm ? 0.5 : 0.5 + 0.5 * Math.sin(t * 13 + r * 2);
            hand(m, free(m, tl, 0.004 + 0.07 * c, 1.27, 0.36, -0.12, 0.75, 0.6, -1, 0, 0.1), cl);
            hand(m, free(m, tr, -0.004 - 0.07 * c, 1.25, 0.36, 0.12, 0.6, 0.75, 1, 0, 0.1), cl);
        }
        if (k > 0) {
            // 托著底座兩側，面對車手
            double cy = Math.cos(m.b[3]), sy = Math.sin(m.b[3]);
            double[] A = {cy, 0, -sy, 0, 1, 0, sy, 0, cy};
            sides(cupG[r], A, SGX, SGY - GY[r], 0.75, 0.1, 0.3);
            hand(m, tl, k);
            hand(m, tr, k);
            Human.set3(P.Lp, 1, -0.7, -0.3);
            Human.set3(P.Rp, -1, -0.7, -0.3);
        }
    }

    /** 臀部高度限制在兩腿伸得到的範圍，套用骨架、手臂與腿。 */
    private void finish(Man m) {
        double h = m.hipY;
        for (int k = 0; k < 2; k++) {
            double[] f = k == 0 ? m.fl : m.fr;
            double sx = k == 0 ? 0.1 : -0.1, dx = f[0] - m.P.hx - sx * Math.cos(m.P.pel), dz = f[2] + sx * Math.sin(m.P.pel), ay = f[1] + 0.095 + 0.08 * Math.sin(f[3]);
            h = Math.min(h, ay + Math.sqrt(Math.max(0.01, 0.868 * 0.868 - dx * dx - dz * dz)));
        }
        m.P.h = h;
        double br = calm ? 0 : Math.sin(clock * 1.7 + m.r * 1.9 + (m.staff ? 5.7 : 0)); // 呼吸
        if (m.kL > 0) {
            toLocal(m, m.gL.wrist, w3);
            mix(m.P.L, w3[0], w3[1], w3[2], m.kL);
        }
        if (m.kR > 0) {
            toLocal(m, m.gR.wrist, w3);
            mix(m.P.R, w3[0], w3[1], w3[2], m.kR);
        }
        ik.apply(m.rig, m.b[0], m.b[1], m.b[2], m.b[3], m.P, br);
        if (m.kL > 0) m.gL.turn(m.rig.elL, m.rig.hdL, m.kL);
        else m.rig.hdL.getQuaternion().set(0, 0, 0, 1);
        if (m.kR > 0) m.gR.turn(m.rig.elR, m.rig.hdR, m.kR);
        else m.rig.hdR.getQuaternion().set(0, 0, 0, 1);
        ik.legs(m.rig, h + 0.004 * br, m.fl, m.fr);
        if (m.body != null) {
            m.body.gripL = 0.2 + (m.gL.curl - 0.2) * m.kL;
            m.body.gripR = 0.2 + (m.gR.curl - 0.2) * m.kR;
            m.body.update();
        }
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
                Three.worldPoint(m.rig.hdL, -Grasp.DEEP, -Grasp.REACH, 0, q);
                o[0] = Math.max(o[0], dist(q, m.gL.at));
            }
            if (m.gripR) {
                Three.worldPoint(m.rig.hdR, Grasp.DEEP, -Grasp.REACH, 0, q);
                o[0] = Math.max(o[0], dist(q, m.gR.at));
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
