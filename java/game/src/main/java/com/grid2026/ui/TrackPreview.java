package com.grid2026.ui;

import com.grid2026.ai.RacingLine;
import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import com.grid2026.race.Options;
import com.grid2026.render.CameraRig;
import com.grid2026.render.CarModel;
import com.grid2026.render.Effects;
import com.grid2026.render.Gfx;
import com.grid2026.render.TrackScene;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.JsMath;
import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 選賽道畫面：所選賽道的 3D 空拍預覽（原 js/track-preview.js）。
 *
 * <ul>
 * <li>中、高畫質：真的賽道場景（和比賽用的是同一個，所以在這條賽道開賽不必重建），從 80–150 m 高的空拍機看
 * 一台玩家車隊顏色的車沿賽車線慢慢跑。高度和左右擺動慢慢平順地變化；經過這一圈最大的幾個煞車彎時飛低一點。</li>
 * <li>低畫質：沒有賽道場景。中心線浮在暗色地面上，是一條會發光、隨真實高低起伏（放大）的線，慢慢轉，
 * 一個車隊顏色的光點繞著它跑。</li>
 * <li>換賽道：畫面淡出（#tpFade），面板裡的輪廓從起跑線畫起當作載入線，新場景在淡出後面每格建一步
 * （只保留一個賽道場景：先釋放舊的），先畫一次編譯材質、上傳貼圖，再淡入。期間再點只換目標，
 * 一個選擇停留 0.3 秒才開始建，所以連續快點只會建最後一條；建到一半又換的話，半成品丟掉。</li>
 * <li>選車展示動畫關閉或減少動態：空拍機停在一個看得到整條賽道的高處，所有淡入淡出都是 0.2 秒。</li>
 * </ul>
 */
public final class TrackPreview {
    private TrackPreview() {
    }

    static final double SPEED = 0.42, CALM = 0.3;
    static final int CLEAR = 0x0d1218;

    public static boolean on;
    public static int want = -1;
    public static double calm = 9;
    static String mode = "";
    static int have = -1;
    /** idle、out（淡出中）、build（建置中）、warm（先畫一次）、in（淡入中）。 */
    static String phase = "idle";
    // 建置中的工作：一步一步做（原 generator）
    static int genFor = -1, stepI, stepN = 1, warm;
    static String genMode = "";
    static boolean gen;

    static CarModel car;
    static int carTeam = -1;
    private static int carNum;
    static Three.Mesh glow;
    static double s, su, v, rot, rise;
    static double[] prof, SX, SZ, SY, DIP;
    static int profTeam = -1;
    static TrackData dataFor;
    static final Spring P = new Spring(3), L = new Spring(3);
    static boolean snap = true, still;
    static Desc desc;
    static String stillKey = "";
    static double[] stillP;
    private static Flow.Chan ch;

    /** 臨界阻尼彈簧（原 sprMake / sprSnap / sprStep）：對一格內直線移動的目標精確求解，和每秒格數無關。 */
    static final class Spring {
        final double[] x, v, p;

        Spring(int n) {
            x = new double[n];
            v = new double[n];
            p = new double[n];
        }

        void snap(int k, double val) {
            x[k] = val;
            v[k] = 0;
            p[k] = val;
        }

        double step(int k, double T, double w, double dt) {
            if (!(dt > 0)) {
                p[k] = T;
                return x[k];
            }
            double a = p[k], b = (T - a) / dt;
            p[k] = T;
            double y0 = x[k] - (a - 2 * b / w), yv = v[k] - b, j = yv + w * y0, e = Math.exp(-w * dt);
            x[k] = T - 2 * b / w + (y0 + j * dt) * e;
            v[k] = b + (yv - w * j * dt) * e;
            return x[k];
        }
    }

    /** 往比賽飛下去的鏡頭（原 TP.desc）。 */
    static final class Desc {
        double t, d;
        final double[] p0 = new double[3], l0 = new double[3], p1 = new double[3], l1 = new double[3];
    }

    static void init() {
        ch = Flow.chan("tpFade", false, Dom.byId("tpFade"));
        Flow.set(ch, 0);
        Dom.onCapture(Dom.window(), "resize", e -> lumReset(), false);
        Dom.resizeObs("#trackScreen .tsList|#trackScreen .tsSide|#trackScreen .tsHead", TrackPreview::lumReset);
    }

    static String modeWant() {
        return Gfx.lv == 0 ? "line" : "full";
    }

    private static TrackDef def() {
        return TrackDefs.ALL[Options.track];
    }

    // ================= 進入、離開選賽道畫面 =================
    /** 所選賽道的畫面準備好可以顯示了嗎（場景建好、沒有在重建）？ */
    static boolean ready() {
        if (gen) return false;
        return "full".equals(modeWant()) ? Game.builtTrack() == Options.track && TrackScene.group != null : lo != null && lo.forIdx == Options.track;
    }

    /** 選賽道畫面打開之前（選車 → 選賽道一開始就呼叫）：便宜的部分現在做好，在交叉淡化之外。 */
    static void prepare() {
        want = Options.track;
        String m = modeWant();
        TrackDef d = def();
        if ("line".equals(m) && !gen && !(lo != null && lo.forIdx == Options.track)) {
            if (TrackScene.group != null && Game.builtTrack() != Options.track) Game.sceneAbort();
            Game.loadCore(Options.track);
            lineBuild(Options.track); // 便宜：當場做好
        }
        if (!ready()) return;
        Game.loadCore(Options.track);
        mode = m;
        have = Options.track;
        if (dataFor != Game.track || profTeam != Options.team) data();
        if ("full".equals(m)) carMake();
        else carHide();
    }

    /** 選賽道畫面現在是目前的畫面：顯示準備好的畫面，或蓋住後開始建。 */
    static void enter() {
        on = true;
        Dom.byId("tpFade").setHidden(false);
        want = Options.track;
        desc = null;
        calm = 9;
        still = !Flow.motion();
        lumReset();
        if (ready()) {
            prepare();
            reset(true);
            phase = "idle";
            Flow.set(ch, 0);
        } else {
            Flow.set(ch, 1);
            phase = "out";
        }
        Menus.olFull();
    }

    /** 離開：還在建的丟掉（或者要在這條賽道開賽時，把它建完）；race 時也釋放預覽的車。 */
    static void leave(boolean race) {
        on = false;
        desc = null;
        settle(race);
        fog(false);
        phase = "idle";
        Flow.set(ch, 0);
        Dom.byId("tpFade").setHidden(true);
        carHide();
        if (race) {
            if (car != null) {
                car.dispose();
                car = null;
                carTeam = -1;
            }
            lineFree();
            if (lo != null) lo.forIdx = -1;
        }
    }

    /** 建到一半的場景：建完（finish，而且是所選賽道）或丟掉，讓場景和賽道資料再次一致。 */
    static void settle(boolean finish) {
        if (!gen) return;
        gen = false;
        if (finish && genFor == Options.track && "full".equals(genMode)) {
            while (!buildStepRun()) {
            }
            have = genFor;
            mode = "full";
        } else {
            if ("full".equals(genMode)) Game.sceneAbort();
            have = -1;
        }
    }

    // ================= 選賽道 =================
    static void request(boolean force) {
        boolean m = Flow.motion();
        String md = modeWant();
        if ("build".equals(phase) || "warm".equals(phase)) {
            if (!force && genFor == want && genMode.equals(md)) return;
            gen = false;
            if ("full".equals(genMode)) Game.sceneAbort();
            have = -1;
            phase = "out";
            return; // 還蓋著：下一格開始建新的
        }
        if (!force && want == have && mode.equals(md)) { // 回到還在的那個畫面：淡回來
            if ("out".equals(phase) || "in".equals(phase)) {
                phase = "in";
                Flow.anim(ch, 0, 0, 0, m ? 0.35 : 0.2, 0, () -> phase = "idle");
            }
            return;
        }
        if (!"out".equals(phase)) {
            phase = "out";
            Flow.anim(ch, 1, 0, 0, m ? 0.25 : 0.2, 0, null);
        }
    }

    private static void buildStart() {
        int i = want;
        have = -1;
        genFor = i;
        genMode = modeWant();
        stepI = 0;
        phase = "build";
        carHide();
        gen = true;
        stepN = 2;
        if ("full".equals(genMode)) Game.sceneAbort();
    }

    /** 建置的下一步；做完了傳回 true（原 generator 的 next）。 */
    private static boolean buildStepRun() {
        int i = genFor;
        if (stepI == 0) {
            if ("full".equals(genMode)) Game.loadCore(i);
            else {
                if (TrackScene.group != null && Game.builtTrack() != i) Game.sceneAbort(); // 一次只留一個賽道場景
                Game.loadCore(i);
            }
            stepI++;
            return false;
        }
        if ("full".equals(genMode)) Game.sceneBuild(i);
        else lineBuild(i);
        stepI++;
        gen = false;
        Menus.tpStatFix(Game.track);
        return true;
    }

    private static void buildStep() {
        if (!buildStepRun()) return;
        int i = genFor;
        mode = genMode;
        have = i;
        data();
        if ("full".equals(mode)) carMake();
        reset(false);
        phase = "warm";
        warm = 0;
    }

    /** 建好的場景在黑幕下面先畫兩次：編譯材質，然後從整條賽道上方畫一個極小的畫面，所有模型和貼圖都進了 GPU。 */
    private static void warmStep() {
        Three.Scene sc = "line".equals(mode) ? lo.scene : Gfx.scene;
        overviewCam();
        if (warm == 0) {
            Gfx.renderer.compile(sc, Gfx.camera);
        } else {
            Three.warmRender(Gfx.renderer, sc, Gfx.camera);
            snap = true;
            phase = "in";
            Flow.anim(ch, 0, 0, 0, Flow.motion() ? 0.4 : 0.2, 0, () -> phase = "idle");
        }
        warm++;
    }

    /** 選賽道畫面開著時改了畫質：用另一種形式重新載入。 */
    private static void qualityCheck() {
        if ("idle".equals(phase) && !mode.isEmpty() && !mode.equals(modeWant())) request(true);
    }

    // ================= 每格 =================
    public static void tick(double dt) {
        if (!on) return;
        qualityCheck();
        calm += dt;
        if ("out".equals(phase) && !ch.on && ch.o >= 0.999 && calm >= CALM) buildStart(); // 連續快點：只建最後一條
        else if ("build".equals(phase)) buildStep();
        else if ("warm".equals(phase)) warmStep();
        still = !Flow.motion();
        if (!"build".equals(phase) && !"warm".equals(phase) && have >= 0) {
            if ("full".equals(mode)) fullTick(dt);
            else if ("line".equals(mode)) lineTick(dt);
        }
    }

    static boolean covered() {
        return "build".equals(phase) || (ch.o >= 0.999 && !ch.on && !"warm".equals(phase));
    }

    public static void draw() {
        if (covered() || have < 0) {
            Three.clearWith(Gfx.renderer, CLEAR);
            return;
        }
        if ("line".equals(mode) && lo != null) {
            Gfx.renderer.render(lo.scene, Gfx.camera);
            Perf.afterDraw();
        } else {
            CarModel.envSky();
            Gfx.draw();
            Perf.afterDraw();
        }
    }

    /** 只有穩定的預覽畫面算進動態解析度（載入的那幾格本來就慢）。 */
    public static boolean steady() {
        return on && "idle".equals(phase) && desc == null;
    }

    /** 選賽道畫面有自己的空拍畫面要畫。 */
    public static boolean active() {
        return true;
    }

    static boolean idle() {
        return "idle".equals(phase);
    }

    /** 面板的輪廓線最多畫到哪裡（跟著載入進度；原 tdOutlineTick 的 cap）。 */
    static double outlineCap(TrackDef d) {
        if (on && want >= 0 && TrackDefs.ALL[want] == d) {
            if ("out".equals(phase)) return 0.2;
            if ("build".equals(phase)) return 0.2 + 0.75 * Math.min(1, (double) stepI / stepN);
            if ("warm".equals(phase)) return 0.97;
        }
        return 1;
    }

    // ================= 空拍機用的賽道資料 =================
    /** 速度曲線、平滑過的中心線、要飛低的彎（原 tpData）。 */
    private static void data() {
        TrackData T = Game.track;
        int n = T.n;
        Team tm = Team.ALL[Options.team];
        prof = RacingLine.profile(T, T.ks, T.gr, tm.grip, tm.power);
        profTeam = Options.team;
        int w = Math.max(2, (int) JsMath.round(70 / T.ds));
        SX = box(box(T.px, w), w);
        SZ = box(box(T.pz, w), w);
        SY = box(box(T.py, w), w);
        // 關鍵彎：速度掉最多的地方（至少 20 m/s、相隔至少 500 m、最多四個）
        double[] pr = prof;
        List<double[]> cand = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double a = pr[(i - 1 + n) % n], b = pr[i], c = pr[(i + 1) % n];
            if (b <= a && b < c) {
                double mx = b;
                for (int k = 1; k * T.ds <= 600; k++) mx = Math.max(mx, pr[(i - k + n) % n]);
                if (mx - b > 20) cand.add(new double[]{i, mx - b});
            }
        }
        cand.sort((x, y) -> Double.compare(y[1], x[1]));
        List<Integer> keys = new ArrayList<>();
        for (double[] c : cand) {
            if (keys.size() >= 4) break;
            boolean ok = true;
            for (int k : keys) if (Math.min(Math.abs(k - c[0]), n - Math.abs(k - c[0])) * T.ds <= 500) ok = false;
            if (ok) keys.add((int) c[0]);
        }
        DIP = new double[n];
        double R = 220;
        int K = (int) Math.ceil(R / T.ds);
        for (int k : keys)
            for (int j = -K; j <= K; j++) {
                int i = (k + j + n) % n;
                double x = Math.abs(j * T.ds) / R;
                if (x < 1) DIP[i] = Math.max(DIP[i], 0.5 + 0.5 * Math.cos(Math.PI * x));
            }
        dataFor = T;
        stillKey = "";
    }

    /** 環狀的移動平均（float32，和原版一樣）。 */
    private static double[] box(double[] src, int w) {
        int n = src.length;
        double[] o = new double[n];
        double acc = 0;
        for (int k = -w; k <= w; k++) acc += src[(k + n * 4) % n];
        for (int i = 0; i < n; i++) {
            o[i] = (float) (acc / (2 * w + 1));
            acc += src[(i + w + 1) % n] - src[(i - w + n * 4) % n];
        }
        return o;
    }

    /**
     * 靜止視角（選車展示動畫關閉／減少動態）：賽道的長軸橫過畫面，從大約 57° 往下看，起跑線在近的一邊，
     * 退到整條賽道剛好放進畫面寬度；選單是透明的，列表與面板後面的部分也看得到。這時霧推遠。
     */
    private static double[] stillPose() {
        TrackData T = Game.track;
        double W = Dom.width(), H = Dom.height();
        String key = W + "x" + H + ":" + T.n;
        if (stillKey.equals(key)) return stillP;
        int N = T.n;
        double mx = 0, mz = 0;
        for (int i = 0; i < N; i++) {
            mx += T.px[i];
            mz += T.pz[i];
        }
        mx /= N;
        mz /= N;
        double sxx = 0, szz = 0, sxz = 0;
        for (int i = 0; i < N; i++) {
            double dx = T.px[i] - mx, dz = T.pz[i] - mz;
            sxx += dx * dx;
            szz += dz * dz;
            sxz += dx * dz;
        }
        double a = 0.5 * Math.atan2(2 * sxz, sxx - szz), ux = Math.cos(a), uz = Math.sin(a), vx = -uz, vz = ux, maj = 0, min = 0;
        for (int i = 0; i < N; i++) {
            double dx = T.px[i] - mx, dz = T.pz[i] - mz;
            maj = Math.max(maj, Math.abs(dx * ux + dz * uz));
            min = Math.max(min, Math.abs(dx * vx + dz * vz));
        }
        if ((T.px[0] - mx) * vx + (T.pz[0] - mz) * vz < 0) { // 鏡頭在起跑線那一邊
            vx = -vx;
            vz = -vz;
        }
        double el = 1.0, tv = Math.tan(22.5 * Math.PI / 180), th = tv * W / Math.max(1, H),
                D = Math.max(400, Math.max(maj * 1.12 / (0.92 * th), min * Math.sin(el) * 1.15 / (0.8 * tv)));
        stillP = new double[]{mx + vx * Math.cos(el) * D, T.havg + Math.sin(el) * D, mz + vz * Math.cos(el) * D, mx, T.havg, mz, D};
        stillKey = key;
        return stillP;
    }

    /** 賽道場景的霧（建場景時設的同一組數字）：靜止視角時推遠。 */
    private static void fog(boolean st) {
        TrackData T = Game.track;
        Three.Fog f = Gfx.scene.getFog();
        if (f == null || T == null) return;
        double n = st && stillP != null ? stillP[6] * 0.8 : Math.max(500, T.rad * 0.6), fr = st && stillP != null ? stillP[6] * 2.6 : T.rad * 2 + 2400;
        f.setNear(n);
        f.setFar(fr);
    }

    private static final double[] SM = new double[5];

    /** 平滑中心線上（不折回的）距離 su 的位置與單位切線：x、y、z、tx、tz。 */
    private static double[] smooth(double su, double[] o) {
        TrackData T = Game.track;
        int N = T.n;
        double ss = T.wrapS(su), f = ss / T.ds;
        int i = ((int) Math.floor(f)) % N, j = (i + 1) % N, h = (i - 1 + N) % N, k = (j + 1) % N;
        double t = f - Math.floor(f);
        o[0] = lerp(SX[i], SX[j], t);
        o[1] = lerp(SY[i], SY[j], t);
        o[2] = lerp(SZ[i], SZ[j], t);
        double tx = lerp(SX[j] - SX[h], SX[k] - SX[i], t), tz = lerp(SZ[j] - SZ[h], SZ[k] - SZ[i], t), l = Math.hypot(tx, tz);
        if (l == 0) l = 1;
        o[3] = tx / l;
        o[4] = tz / l;
        return o;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 車從起跑線前 150 m 出發，第一個畫面是起跑直道；rise：空拍機升到定位。 */
    private static void reset(boolean r) {
        TrackData T = Game.track;
        s = T.wrapS(-150);
        su = -150;
        v = prof != null ? prof[(int) (s / T.ds)] * SPEED : 30;
        snap = true;
        rise = r && Flow.motion() ? 1 : 0;
        if (lo != null) {
            lo.s = 0;
        }
    }

    // ================= 預覽的車（中、高畫質） =================
    private static final Three.Color GC = Three.color(0xffffff);

    private static void carMake() {
        Team t = Team.ALL[Options.team];
        if (car == null || carTeam != Options.team || carNum != CarNumber.mine(t)) {
            if (car != null) car.dispose();
            carNum = CarNumber.mine(t);
            car = CarModel.make(t, carNum);
            carTeam = Options.team;
            car.setLevel(1);
            car.setAero(0);
            CameraRig.cockpitView(car, false);
            if (car.swT != null) car.swT.setVisible(false);
        }
        if (glow == null) {
            glow = Three.mesh(Three.plane(1, 1), Three.basic(Params.of().o("map", Effects.smokeTex).b("transparent", true).b("depthWrite", false).i("blending", Three.ADDITIVE_BLENDING)
                    .n("opacity", 0.6).b("polygonOffset", true).n("polygonOffsetFactor", -4).n("polygonOffsetUnits", -4).get()));
            glow.getRotation().setX(-Math.PI / 2);
            glow.setRenderOrder(2);
            glow.setFrustumCulled(false);
        }
        Three.glowColor(GC, t.base);
        glow.getMaterial().getColor().copy(GC);
        if (car.group.getParent() != Gfx.scene) Gfx.scene.add(car.group);
        if (glow.getParent() != Gfx.scene) Gfx.scene.add(glow);
        car.group.setVisible(true);
        glow.setVisible(true);
    }

    private static void carHide() {
        if (car != null) car.group.setVisible(false);
        if (glow != null) glow.setVisible(false);
    }

    private static final TrackData.At A = new TrackData.At();
    private static final double[] B = new double[5], C = new double[5];

    private static TrackData.At carMove(double dt) {
        TrackData T = Game.track;
        int i = ((int) Math.floor(s / T.ds)) % T.n;
        double vt = Math.max(8, prof[i] * SPEED);
        v += (vt - v) * (1 - Math.exp(-dt * 1.2));
        s = T.wrapS(s + v * dt);
        su += v * dt;
        return T.at(s, T.lerpS(T.line, s), A);
    }

    private static void fullTick(double dt) {
        if (prof == null) return;
        TrackData T = Game.track;
        TrackData.At p = carMove(dt);
        if (car != null) {
            Three.Obj3D g = car.group;
            g.getPosition().set(p.x, p.y, p.z);
            g.getRotation().set(-Math.atan(T.lerpS(T.gr, s)), p.h, 0, "YXZ");
            rot += v * dt / 0.36;
            for (Three.Obj3D w : car.wheels) w.getRotation().setX(rot);
        }
        if (glow != null) {
            double k = still ? Math.max(14, T.rad * 0.045) : 12;
            glow.getPosition().set(p.x, p.y + 0.1, p.z);
            glow.getScale().set(k, k, 1);
        }
        Gfx.sunFollow(p.x, p.y, p.z);
        double px, py, pz, lx, ly, lz;
        if (still) { // 一個看得到整條賽道的靜止視角
            double[] q = stillPose();
            px = q[0];
            py = q[1];
            pz = q[2];
            lx = q[3];
            ly = q[4];
            lz = q[5];
        } else {
            double dip = T.lerpS(DIP, s), hb = 127 + 18 * Math.sin(su / 1300 * 2 * Math.PI + 0.6), H = Math.min(150, Math.max(80, hb - (hb - 86) * dip)),
                    lat = 72 * Math.sin(su / 1900 * 2 * Math.PI + 0.9);
            smooth(su - 100, B);
            px = B[0] + B[4] * lat;
            pz = B[2] - B[3] * lat;
            py = B[1] + H;
            smooth(su + 70, C);
            lx = p.x + (C[0] - p.x) * 0.3;
            lz = p.z + (C[2] - p.z) * 0.3;
            ly = p.y;
        }
        fog(still);
        camApply(px, py, pz, lx, ly, lz, dt, 2.2, 3.2);
    }

    /** 想要的位置和鏡頭之間用彈簧（和每秒格數無關）；往比賽飛下去時改用飛行路線。 */
    private static void camApply(double px, double py, double pz, double lx, double ly, double lz, double dt, double wp, double wl) {
        if (snap) {
            P.snap(0, px);
            P.snap(1, py - (rise != 0 ? 34 : 0));
            P.snap(2, pz);
            L.snap(0, lx);
            L.snap(1, ly);
            L.snap(2, lz);
            snap = false;
        }
        double cx = P.step(0, px, wp, dt), cy = P.step(1, py, rise != 0 ? 1.6 : wp, dt), cz = P.step(2, pz, wp, dt),
                tx = L.step(0, lx, wl, dt), ty = L.step(1, ly, wl, dt), tz = L.step(2, lz, wl, dt);
        if (rise != 0 && Math.abs(cy - py) < 0.5) rise = 0;
        if (desc != null) {
            Desc D = desc;
            D.t += dt;
            double k = Flow.ezIO3(D.t / D.d);
            cx = lerp(D.p0[0], D.p1[0], k);
            cy = lerp(D.p0[1], D.p1[1], k);
            cz = lerp(D.p0[2], D.p1[2], k);
            tx = lerp(D.l0[0], D.l1[0], k);
            ty = lerp(D.l0[1], D.l1[1], k);
            tz = lerp(D.l0[2], D.l1[2], k);
        }
        Three.Camera cam = Gfx.camera;
        cam.getPosition().set(cx, cy, cz);
        cam.getUp().set(0, 1, 0);
        cam.setNear("line".equals(mode) ? Math.max(1, Game.track.rad * 0.01) : 0.5);
        cam.setFov(45);
        Three.camNoView(cam);
        cam.lookAt(tx, ty, tz);
        cam.updateProjectionMatrix();
    }

    /**
     * 往比賽去：空拍機轉向起跑線往下飛（最多近 520 m，夠近就飛到底）；後半段由載入的黑幕蓋住。
     * 沒有東西可以動時傳回 false。
     */
    static boolean descend(double d) {
        if (!on || have < 0 || covered() || still) return false;
        TrackData T = Game.track;
        Three.Vec3 p = Gfx.camera.getPosition();
        double[] P1 = new double[3], L1 = new double[3];
        if ("full".equals(mode)) {
            T.at(-55, 0, A);
            P1[0] = A.x;
            P1[1] = A.y + 16;
            P1[2] = A.z;
            T.at(25, 0, A);
            L1[0] = A.x;
            L1[1] = A.y;
            L1[2] = A.z;
        } else {
            // 起跑點在旋轉中的群組裡：繞 y 轉 lo.ang
            double c = Math.cos(lo.ang), sn = Math.sin(lo.ang), x = lo.start[0], y = lo.start[1], z = lo.start[2];
            L1[0] = c * x + sn * z;
            L1[1] = y;
            L1[2] = -sn * x + c * z;
            P1[0] = lerp(p.getX(), L1[0], 0.75);
            P1[1] = L1[1] + T.rad * 0.12;
            P1[2] = lerp(p.getZ(), L1[2], 0.75);
        }
        double dist = Math.hypot(P1[0] - p.getX(), P1[2] - p.getZ()), f = Math.min(1, 520 / Math.max(1, dist));
        Desc D = new Desc();
        D.d = d;
        D.p0[0] = p.getX();
        D.p0[1] = p.getY();
        D.p0[2] = p.getZ();
        D.l0[0] = L.x[0];
        D.l0[1] = L.x[1];
        D.l0[2] = L.x[2];
        D.p1[0] = lerp(p.getX(), P1[0], f);
        D.p1[1] = lerp(p.getY(), P1[1], Math.max(f, 0.6));
        D.p1[2] = lerp(p.getZ(), P1[2], f);
        System.arraycopy(L1, 0, D.l1, 0, 3);
        desc = D;
        return true;
    }

    /** 從整條賽道正上方看的視角（先把所有東西畫一次用）。 */
    private static void overviewCam() {
        Three.Camera cam = Gfx.camera;
        if ("line".equals(mode)) {
            cam.getPosition().set(lo.camPos[0], lo.camPos[1], lo.camPos[2]);
            cam.lookAt(lo.look[0], lo.look[1], lo.look[2]);
        } else {
            TrackData T = Game.track;
            cam.getPosition().set(T.cx, T.havg + T.rad * 1.6 + 300, T.cz + T.rad * 0.35);
            cam.lookAt(T.cx, T.havg, T.cz);
        }
        cam.setFov(60);
        cam.setNear(1);
        Three.camNoView(cam);
        cam.updateProjectionMatrix();
    }

    /** 比賽開始的載入步驟「編譯材質」：預覽的車也一起（原 flowRace 的 tpPrepare）。 */
    static void raceCompile() {
        if (lo != null) Gfx.renderer.compile(lo.scene, Gfx.camera);
    }

    // ================= 低畫質：浮在空中的線 =================
    static final class Lo {
        Three.Scene scene;
        Three.Mesh ground;
        Three.Obj3D grp, dot, trail;
        Three.Material core, glowM, wall, floor, mark;
        float[] tp, tc;
        Three.Attr tpA, tcA;
        int TN = 28;
        final List<Three.Mesh> meshes = new ArrayList<>();
        int forIdx = -1, m;
        double ang, s, len = 1;
        float[] pts, cum;
        final double[] start = new double[3], camPos = new double[3], look = new double[3];
    }

    static Lo lo;

    private static Lo loScene() {
        if (lo != null) return lo;
        Lo l = new Lo();
        l.scene = Three.scene();
        Three.sceneBg(l.scene, 0x0a0e13);
        Three.Texture grd = Gfx.canvasTex(512, 512, (c, w, h) -> {
            Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 8, w / 2.0, h / 2.0, w / 2.0);
            g.addColorStop(0, "#1d2630");
            g.addColorStop(0.55, "#121921");
            g.addColorStop(1, "#0a0e13");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
            c.setStrokeStyle("rgba(150,175,200,.07)");
            c.setLineWidth(1);
            for (int k = 0; k <= w; k += 16) {
                c.beginPath();
                c.moveTo(k, 0);
                c.lineTo(k, h);
                c.stroke();
                c.beginPath();
                c.moveTo(0, k);
                c.lineTo(w, k);
                c.stroke();
            }
            Canvas2D.Gradient v = c.createRadialGradient(w / 2.0, h / 2.0, w * 0.3, w / 2.0, h / 2.0, w / 2.0);
            v.addColorStop(0, "rgba(10,14,19,0)");
            v.addColorStop(1, "rgba(10,14,19,1)");
            c.setFillGradient(v);
            c.fillRect(0, 0, w, h);
        }, false);
        Gfx.keep(grd);
        l.ground = Three.mesh(Three.circle(1, 64), Three.basic(Params.of().o("map", grd).b("depthWrite", false).get()));
        l.ground.getRotation().setX(-Math.PI / 2);
        l.ground.setRenderOrder(-1);
        l.scene.add(l.ground);
        l.grp = Three.group();
        l.scene.add(l.grp);
        Three.Texture glowTex = Gfx.canvasTex(8, 64, (c, w, h) -> {
            Canvas2D.Gradient g = c.createLinearGradient(0, 0, 0, h);
            g.addColorStop(0, "rgba(255,255,255,0)");
            g.addColorStop(0.5, "rgba(255,255,255,1)");
            g.addColorStop(1, "rgba(255,255,255,0)");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
        }, false);
        Gfx.keep(glowTex);
        int add = Three.ADDITIVE_BLENDING, DS = Three.DOUBLE_SIDE;
        l.core = Three.basic(Params.of().o("color", lin(0xfff1d0)).i("side", DS).get());
        l.glowM = Three.basic(Params.of().o("map", glowTex).o("color", lin(0xf2b33d)).b("transparent", true).n("opacity", 0.55).i("blending", add).b("depthWrite", false).i("side", DS).get());
        l.wall = Three.basic(Params.of().b("vertexColors", true).b("transparent", true).i("blending", add).b("depthWrite", false).i("side", DS).get());
        l.floor = Three.basic(Params.of().o("map", glowTex).o("color", lin(0xf2b33d)).b("transparent", true).n("opacity", 0.16).i("blending", add).b("depthWrite", false).get());
        l.mark = Three.basic(Params.of().hex("color", 0xffffff).b("transparent", true).n("opacity", 0.9).i("blending", add).b("depthWrite", false).i("side", DS).get());
        l.dot = Three.sprite(Three.spriteMaterial(Params.of().o("map", Effects.smokeTex).b("transparent", true).b("depthWrite", false).i("blending", add).b("fog", false).get()));
        l.dot.setRenderOrder(5);
        l.grp.add(l.dot);
        l.tp = new float[l.TN * 3];
        l.tc = new float[l.TN * 4];
        Three.Geometry tg = Three.geometry();
        l.tpA = Three.attr(l.tp, 3);
        tg.setAttribute("position", l.tpA);
        l.tcA = Three.colorAttr4(tg, l.tc);
        l.trail = Three.points(tg, Three.pointsMaterial(Params.of().o("map", Effects.smokeTex).n("size", 1).b("transparent", true).b("depthWrite", false).i("blending", add)
                .b("vertexColors", true).b("sizeAttenuation", true).get()));
        l.trail.setFrustumCulled(false);
        l.trail.setRenderOrder(4);
        l.grp.add(l.trail);
        lo = l;
        return l;
    }

    private static Three.Color lin(int hex) {
        return Three.color(hex).convertSRGBToLinear();
    }

    private static void lineFree() {
        if (lo == null) return;
        for (Three.Mesh m : lo.meshes) {
            lo.grp.remove(m);
            m.getGeometry().dispose();
        }
        lo.meshes.clear();
    }

    private static void lineBuild(int idx) {
        Lo l = loScene();
        lineFree();
        TrackData T = Game.track;
        int n = T.n, st = Math.max(1, (int) JsMath.round(4 / T.ds)), m = (n + st - 1) / st;
        double ymin = 1e9;
        for (int i = 0; i < n; i++) ymin = Math.min(ymin, T.py[i]);
        double ex = Math.max(1.5, Math.min(5, T.rad * 0.12 / Math.max(T.hrange, 4))), lift = T.rad * 0.06, wc = Math.max(2, T.rad * 0.008), wg = Math.max(10, T.rad * 0.05);
        float[] P = new float[(m + 1) * 3], Nn = new float[(m + 1) * 2], cum = new float[m + 1];
        for (int q = 0; q <= m; q++) {
            int i = (q * st) % n;
            P[q * 3] = (float) (T.px[i] - T.cx);
            P[q * 3 + 1] = (float) ((T.py[i] - ymin) * ex + lift);
            P[q * 3 + 2] = (float) (T.pz[i] - T.cz);
            Nn[q * 2] = (float) T.nx[i];
            Nn[q * 2 + 1] = (float) T.nz[i];
            if (q > 0) cum[q] = (float) (cum[q - 1] + Math.sqrt(sq(P[q * 3] - P[q * 3 - 3]) + sq(P[q * 3 + 1] - P[q * 3 - 2]) + sq(P[q * 3 + 2] - P[q * 3 - 1])));
        }
        mk(l, strip(P, Nn, m, wg * 3, 0, 0.5, true), l.floor, 0);
        mk(l, wall(P, m), l.wall, 1);
        mk(l, strip(P, Nn, m, wg, 0.2, 0, false), l.glowM, 2);
        mk(l, strip(P, Nn, m, wc, 0.4, 0, false), l.core, 3);
        {
            double hh = lift * 0.9 + P[1];
            Three.Geometry g = Three.box(wc * 1.2, hh, wc * 1.2);
            g.translate(P[0], hh / 2, P[2]);
            mk(l, g, l.mark, 3);
        }
        l.pts = P;
        l.cum = cum;
        l.len = cum[m];
        l.m = m;
        l.start[0] = P[0];
        l.start[1] = P[1];
        l.start[2] = P[2];
        double gs = T.rad * 4.2;
        l.ground.getScale().set(gs, gs, gs);
        double D = T.rad * 2.55 + 200, pitch = 0.62;
        l.camPos[0] = 0;
        l.camPos[1] = lift + D * Math.sin(pitch);
        l.camPos[2] = D * Math.cos(pitch);
        l.look[0] = 0;
        l.look[1] = lift * 0.6;
        l.look[2] = 0;
        Three.glowColor(GC, Team.ALL[Options.team].base);
        Three.spriteColor(l.dot, GC);
        double ds = Math.max(18, T.rad * 0.07);
        l.dot.getScale().set(ds, ds, ds);
        Three.pointSize(Three.objMaterial(l.trail), Math.max(8, T.rad * 0.03));
        l.forIdx = idx;
        l.s = 0;
    }

    private static double sq(double x) {
        return x * x;
    }

    private static Three.Geometry strip(float[] P, float[] Nn, int m, double w, double yo, double flatY, boolean flat) {
        float[] pos = new float[(m + 1) * 6], uv = new float[(m + 1) * 4];
        int[] idx = new int[m * 6];
        int ii = 0;
        for (int q = 0; q <= m; q++) {
            double x = P[q * 3], y = flat ? flatY : P[q * 3 + 1] + yo, z = P[q * 3 + 2], nx = Nn[q * 2] * w / 2, nz = Nn[q * 2 + 1] * w / 2;
            int o = q * 6;
            pos[o] = (float) (x + nx);
            pos[o + 1] = (float) y;
            pos[o + 2] = (float) (z + nz);
            pos[o + 3] = (float) (x - nx);
            pos[o + 4] = (float) y;
            pos[o + 5] = (float) (z - nz);
            uv[q * 4] = (float) q / m;
            uv[q * 4 + 1] = 0;
            uv[q * 4 + 2] = (float) q / m;
            uv[q * 4 + 3] = 1;
            if (q < m) {
                int a = q * 2;
                idx[ii++] = a;
                idx[ii++] = a + 1;
                idx[ii++] = a + 2;
                idx[ii++] = a + 1;
                idx[ii++] = a + 3;
                idx[ii++] = a + 2;
            }
        }
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(pos, pos.length, 3));
        g.setAttribute("uv", Three.attrCopy(uv, uv.length, 2));
        Three.index(g, idx, ii);
        return g;
    }

    private static Three.Geometry wall(float[] P, int m) {
        float[] pos = new float[(m + 1) * 6], col = new float[(m + 1) * 8];
        int[] idx = new int[m * 6];
        int ii = 0;
        Three.Color c = lin(0xf2b33d);
        float r = (float) c.getR(), g = (float) c.getG(), b = (float) c.getB();
        for (int q = 0; q <= m; q++) {
            int o = q * 6, k = q * 8;
            pos[o] = P[q * 3];
            pos[o + 1] = P[q * 3 + 1];
            pos[o + 2] = P[q * 3 + 2];
            pos[o + 3] = P[q * 3];
            pos[o + 4] = 0;
            pos[o + 5] = P[q * 3 + 2];
            col[k] = r;
            col[k + 1] = g;
            col[k + 2] = b;
            col[k + 3] = 0.3f;
            col[k + 4] = r;
            col[k + 5] = g;
            col[k + 6] = b;
            col[k + 7] = 0;
            if (q < m) {
                int a = q * 2;
                idx[ii++] = a;
                idx[ii++] = a + 1;
                idx[ii++] = a + 2;
                idx[ii++] = a + 1;
                idx[ii++] = a + 3;
                idx[ii++] = a + 2;
            }
        }
        Three.Geometry geo = Three.geometry();
        geo.setAttribute("position", Three.attrCopy(pos, pos.length, 3));
        geo.setAttribute("color", Three.attrCopy(col, col.length, 4));
        Three.index(geo, idx, ii);
        return geo;
    }

    private static void mk(Lo l, Three.Geometry g, Three.Material mat, int ro) {
        Three.Mesh o = Three.mesh(g, mat);
        o.setRenderOrder(ro);
        o.setFrustumCulled(false);
        l.grp.add(o);
        l.meshes.add(o);
    }

    private static void linePoint(double u, double[] o) {
        Lo l = lo;
        double d = (((u % 1) + 1) % 1) * l.len;
        int a = 0, b = l.m;
        while (b - a > 1) {
            int c = (a + b) >> 1;
            if (l.cum[c] <= d) a = c;
            else b = c;
        }
        double t = (d - l.cum[a]) / Math.max(1e-6, l.cum[b] - l.cum[a]);
        float[] P = l.pts;
        o[0] = lerp(P[a * 3], P[b * 3], t);
        o[1] = lerp(P[a * 3 + 1], P[b * 3 + 1], t);
        o[2] = lerp(P[a * 3 + 2], P[b * 3 + 2], t);
    }

    private static void lineTick(double dt) {
        Lo l = lo;
        if (l == null || l.forIdx < 0) return;
        TrackData T = Game.track;
        if (!still) l.ang += dt * 0.07;
        l.grp.getRotation().setY(l.ang);
        l.grp.updateMatrixWorld(false);
        l.s = (l.s + dt * Math.min(0.05, 95 / l.len)) % 1;
        linePoint(l.s, B);
        l.dot.getPosition().set(B[0], B[1] + Math.max(2, T.rad * 0.004), B[2]);
        Three.glowColor(GC, Team.ALL[Options.team].base);
        float r = (float) GC.getR(), g = (float) GC.getG(), b = (float) GC.getB();
        for (int k = 0; k < l.TN; k++) {
            linePoint(l.s - k * Math.min(0.0025, 9 / l.len), C);
            l.tp[k * 3] = (float) C[0];
            l.tp[k * 3 + 1] = (float) (C[1] + 1);
            l.tp[k * 3 + 2] = (float) C[2];
            float a = (float) ((1 - (double) k / l.TN) * 0.6);
            l.tc[k * 4] = r;
            l.tc[k * 4 + 1] = g;
            l.tc[k * 4 + 2] = b;
            l.tc[k * 4 + 3] = a;
        }
        l.tpA.setNeedsUpdate(true);
        l.tcA.setNeedsUpdate(true);
        camApply(l.camPos[0], l.camPos[1], l.camPos[2], l.look[0], l.look[1], l.look[2], dt, 3, 3);
    }

    // ================= 面板後面畫面亮的地方才加淡淡的霧面底 =================
    /*
     * 大約每秒三次把畫好的畫面在 GPU 上複製、縮成 48 × 30、不等待地讀回（WebGL 2：讀進緩衝區，一兩格後再收）；
     * 每個項目後面的亮度（取較亮的四分之一——大面板取最亮的十分之一——所以只有一部分後面是亮的看台也算）
     * 高於 L* 66 打開霧面底（16 % 底色、淡淡模糊，和選車畫面一樣），低於 60 再關；很亮的畫面（高於 L* 82、
     * 低於 76 關：白色的街道賽、陽光下的看台）底色到 20 %、模糊多一點——不會比這更多。
     */
    private static final String FROST = "#trackScreen .trk,#trackScreen .tdPanel,#trackScreen .tsHead .tsTitle,#trackScreen .tools .mini-btn,#trackScreen .tsLede,#trackScreen #backTeams";
    private static JSObject lum;
    private static double lumT;
    private static final byte[] LUM_D = new byte[48 * 30 * 4];
    private static final double[] LUM_V = new double[48 * 30];
    private static List<Dom.El> lumEls;
    private static double[] lumRect, lumVal;
    private static int[] lumOn;
    private static boolean[] lumGrp;
    private static boolean lumDirty = true;

    static void lumReset() {
        lumDirty = true;
    }

    /** 選賽道畫面畫完一格之後呼叫。 */
    public static void frost(double now) {
        if (!on || !"tracks".equals(Game.state)) return;
        if (lum != null) {
            int r = Three.lumPoll(lum, Gfx.renderer, LUM_D);
            if (r == 0) return;
            if (r == 1) {
                lumApply();
                return;
            }
        }
        if (now - lumT < (lum == null || Three.lumGl2(lum) ? 320 : 900) || Flow.animating() || Snap.shown() || covered() || !"idle".equals(phase)) return;
        lumT = now;
        if (lum == null) lum = Three.lumInit(Gfx.renderer);
        if (!Three.snapCopy(Snap.obj(), Gfx.renderer)) return;
        if (Three.lumCapture(lum, Gfx.renderer, Snap.obj(), LUM_D) == 1) lumApply();
    }

    /** 線性光 → CIE 明度 L*。 */
    private static double lumL(double v) {
        v /= 255;
        return v > 0.008856 ? 116 * Math.cbrt(v) - 16 : 903.3 * v;
    }

    private static void lumApply() {
        if (lumEls == null) {
            lumEls = new ArrayList<>();
            Fullscreen.JSObjectList.each(Dom.queryAll(FROST), lumEls::add);
            int n = lumEls.size();
            lumRect = new double[n * 4];
            lumOn = new int[n];
            lumVal = new double[n];
            lumGrp = new boolean[n];
            for (int i = 0; i < n; i++) lumGrp[i] = lumEls.get(i).getClassList().contains("trk");
        }
        int n = lumEls.size();
        if (lumDirty) {
            lumDirty = false;
            double[] r = new double[4];
            for (int i = 0; i < n; i++) {
                Dom.rect(lumEls.get(i), r);
                int o = i * 4;
                lumRect[o] = r[0];
                lumRect[o + 1] = r[1];
                lumRect[o + 2] = r[2];
                lumRect[o + 3] = r[3];
                if (r[2] - r[0] <= 0) lumRect[o] = lumRect[o + 2] = -1;
            }
        }
        double W = Dom.width(), H = Dom.height();
        int LW = 48, LH = 30;
        for (int i = 0; i < n; i++) {
            int o = i * 4;
            if (lumRect[o + 2] <= lumRect[o]) continue;
            int x0 = clampI((int) Math.floor(lumRect[o] / W * LW), 0, LW - 1), x1 = clampI((int) Math.ceil(lumRect[o + 2] / W * LW) - 1, x0, LW - 1),
                    y0 = clampI((int) Math.floor((1 - lumRect[o + 3] / H) * LH), 0, LH - 1), y1 = clampI((int) Math.ceil((1 - lumRect[o + 1] / H) * LH) - 1, y0, LH - 1);
            int c = 0;
            for (int y = y0; y <= y1; y++)
                for (int x = x0; x <= x1; x++) {
                    int p = (y * LW + x) * 4;
                    LUM_V[c++] = lumL(0.2126 * (LUM_D[p] & 0xff) + 0.7152 * (LUM_D[p + 1] & 0xff) + 0.0722 * (LUM_D[p + 2] & 0xff));
                }
            Arrays.sort(LUM_V, 0, c);
            lumVal[i] = LUM_V[(int) Math.floor((c > 40 ? 0.9 : 0.75) * (c - 1))];
        }
        // 賽道卡片一起切換（最亮的那張決定），列表不會一塊一塊的；其他各自決定
        double g = 0;
        for (int i = 0; i < n; i++) if (lumGrp[i]) g = Math.max(g, lumVal[i]);
        for (int i = 0; i < n; i++) {
            double l = lumGrp[i] ? g : lumVal[i];
            int was = lumOn[i], lv = l > (was >= 2 ? 76 : 82) ? 2 : l > (was >= 1 ? 60 : 66) ? 1 : 0;
            if (lv != was) {
                lumOn[i] = lv;
                lumEls.get(i).getClassList().toggle("frost", lv > 0);
                lumEls.get(i).getClassList().toggle("frost2", lv > 1);
            }
        }
    }

    private static int clampI(int v, int a, int b) {
        return v < a ? a : v > b ? b : v;
    }
}
