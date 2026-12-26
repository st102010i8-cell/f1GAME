package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.input.TouchEdit;
import com.grid2026.race.Options;
import com.grid2026.render.CarModel;
import com.grid2026.render.GarageRoom;
import com.grid2026.render.Gfx;
import com.grid2026.save.Settings;
import com.grid2026.tyre.Tyres;
import java.util.ArrayList;
import java.util.List;

/**
 * 選車畫面的 3D 車庫展示（原 js/garage.js 的流程部分）：進場、離開、換車隊、開場、跳過、每格的動作與鏡頭。
 * 場景本身在 {@link GarageRoom}（外殼、燈光、車）、佈景與維修人員在 render 套件。
 *
 * <p>動作（全部用車庫自己的時鐘，所以 30、45、60、120 FPS 看起來都一樣）：
 * <ul>
 *   <li>進場開場：鐵捲門捲起（1.2 秒，慢—快—慢），三排燈一排接一排亮（各 0.15 秒），鏡頭沿曲線從門口推到車的前側
 *       （1.5 秒），接著用環繞自己的速度繼續轉；推進的後半段選單淡入滑進來。點一下讓剩下的開場加快（約 0.55 秒），不是直接切掉。</li>
 *   <li>換車隊（約 1.2 秒，三段重疊）：停好的車倒車出去（先慢後快，輪子跟著距離轉），燈光稍暗、牆面橫幅工作服 0.4 秒
 *       混到新車隊的顏色，新車開進來（先快後慢），停下時懸吊點一下頭。新的點擊從當下的狀態重新設定目標：不排隊、不重播、不跳。</li>
 *   <li>鏡頭位置與注視點各自是臨界阻尼彈簧，畫面構圖改變時不會跳。</li>
 * </ul>
 * 靜態車庫（「選車展示動畫」關閉，或系統要求減少動態效果）：沒有開場、不環繞，換車隊是 0.2 秒的交叉淡化。
 */
public final class Garage {
    private Garage() {
    }

    private static final double A0 = 0.96; // 開場結束的環繞角度：右前方四分之三視角
    private static final double SPIN = -0.25; // 環繞速度（rad/s；這個方向開場的推進才能直接接上環繞）
    private static final double TOUT = 0.55, TIN = 0.65, BLEND = 0.4, BLEND_DELAY = 0.05;
    // 開場時間表（車庫時鐘的秒數）
    private static final double I_DOOR0 = 0.15, I_DOOR = 1.2, I_ROW = 0.15, I_CAM0 = 1.1, I_CAM = 1.5, I_LOOK0 = 1.0, I_LOOK = 1.4, I_HINT = 0.3, I_UI = 1.85, I_END = 2.6,
            I_SKIP = 0.55;
    private static final double[] I_ROWS = {0.55, 0.85, 1.15};
    // 懸吊點頭：車的加速度帶動的阻尼彈簧（1.6 Hz、阻尼 0.32），最多約 1.1°
    private static final double NOD_W = 2 * Math.PI * 1.6, NOD_Z = 0.32, NOD_K = 0.02, NOD_MAX = 0.02, NOD_Y = 0.3;
    private static final String FROST = "#menu .card,#menu .driverRow,#menu .team,#mTeam,#carCtl,#menu .lede,#menu .eyebrow,#menu .tools .mini-btn,#menu .ctaSum,#menu .disclaim";

    /** 車道上的一台車：三次 Hermite 曲線的移動（從現在的位置與速度到 (p1, v1)，T 秒）。 */
    private static final class Lane {
        int i;
        double z = GarageRoom.HIDE, v, a, p0, v0, p1, v1, T = 1, t;
        String mode = "hidden";
    }

    private static final class Skip {
        double t0, left, u, m;
    }

    private static final class Intro {
        double t;
        Skip sk;
        int ui;
    }

    private static GarageRoom G;
    private static boolean built;
    private static Lane[] lane;
    private static Lane vis;
    private static int T;
    private static double bt = -1;
    private static int bTo;
    private static Intro intro;
    private static final double[] rowK = {1, 1, 1};
    private static double doorK = 1, orbit = A0, orbV, dolly, lastT, frostT = -1e9, nodP, nodW, wheelAcc;
    private static boolean snap = true;
    private static TrackPreview.Spring dim, cP, cL, cF;

    /** 車庫建好、可以顯示了。 */
    public static boolean ready() {
        return G != null && built;
    }

    /** 車庫建好，而且是現在的畫質。 */
    static boolean current() {
        return ready() && G.lv == Gfx.lv;
    }

    // ================= 建造 =================
    /** 第一個建造步驟：房間、燈、佈景、維修人員（畫質變了先拆掉舊的）。 */
    static boolean build() {
        if (G != null && G.lv != Gfx.lv) leave();
        if (G == null) {
            G = new GarageRoom(Options.team);
            built = false;
            int n = Team.ALL.length;
            lane = new Lane[n];
            for (int i = 0; i < n; i++) {
                lane[i] = new Lane();
                lane[i].i = i;
            }
            vis = null;
            T = Options.team;
            bt = -1;
            intro = null;
            rowK[0] = rowK[1] = rowK[2] = 1;
            doorK = 1;
            orbit = A0;
            orbV = 0;
            dolly = 0;
            snap = true;
            lastT = 0;
            frostT = -1e9;
            nodP = nodW = wheelAcc = 0;
            dim = new TrackPreview.Spring(1);
            dim.snap(0, 1);
            cP = new TrackPreview.Spring(3);
            cL = new TrackPreview.Spring(3);
            cF = new TrackPreview.Spring(3);
        }
        return true;
    }

    /** 在選車畫面改了畫質：拆掉重建。 */
    static boolean rebuild() {
        leave();
        return build();
    }

    /** 再建一塊：一台車隊的車，最後編譯材質、上傳貼圖；全部好了傳回 true。 */
    static boolean buildStep() {
        if (G == null) build();
        if (built) return true;
        if (G.cars.size() < Team.ALL.length) {
            G.makeCar(G.cars.size());
            Loader.alive(); // 做好一台車 = 有進展，載入逾時重新計時（3.5.2）
            return false;
        }
        Three.Camera wc = Three.perspective(100, 1.4, 0.2, 80);
        wc.getPosition().set(0, 9, 15);
        wc.lookAt(0, 0, 0);
        wc.updateMatrixWorld(false);
        G.warm(wc);
        for (int i = 0; i < G.cars.size(); i++) {
            CarModel m = G.cars.get(i);
            m.group.setVisible(vis == lane[i]);
            m.group.getPosition().setZ(lane[i].z);
        }
        built = true;
        snapTeam(T);
        return true;
    }

    // ================= 五台車：一次只看得到一台 =================
    private static void show(Lane c) {
        if ("hidden".equals(c.mode)) c.mode = "parked";
        G.cars.get(c.i).group.setVisible(true);
        vis = c;
        nodP = 0;
        nodW = 0;
    }

    private static void hide(Lane c) {
        c.mode = "hidden";
        c.z = GarageRoom.HIDE;
        c.v = 0;
        c.a = 0;
        CarModel m = G.cars.get(c.i);
        m.group.setVisible(false);
        m.group.getPosition().setZ(GarageRoom.HIDE);
        if (vis == c) vis = null;
    }

    /** 立刻：第 i 台停好、其他藏起來、第 i 隊的顏色（靜態車庫、進場）。 */
    private static void snapTeam(int i) {
        T = i;
        for (Lane c : lane) if (c.i != i) hide(c);
        Lane c = lane[i];
        c.mode = "parked";
        c.z = 0;
        c.v = 0;
        c.a = 0;
        show(c);
        if (i < G.cars.size()) {
            CarModel m = G.cars.get(i);
            m.group.getPosition().setZ(0);
            Three.Obj3D sp = G.sprung.get(i);
            sp.getRotation().setX(0);
            sp.getPosition().set(0, 0, 0);
        }
        for (int k = 0; k < G.wts.length; k++) G.wts[k] = 0;
        G.wts[i] = 1;
        bt = -1;
        G.colours();
        G.parked = true;
        G.moving = false;
        G.blending = false;
    }

    private static void seg(Lane c, String mode, double p1, double v1, double TT) {
        c.mode = mode;
        c.p0 = c.z;
        c.v0 = c.v;
        c.p1 = p1;
        c.v1 = v1;
        c.T = TT;
        c.t = 0;
    }

    private static boolean segAt(Lane c) {
        double TT = c.T, s = Math.min(1, c.t / TT), s2 = s * s, s3 = s2 * s, m0 = c.v0 * TT, m1 = c.v1 * TT;
        c.z = (2 * s3 - 3 * s2 + 1) * c.p0 + (s3 - 2 * s2 + s) * m0 + (3 * s2 - 2 * s3) * c.p1 + (s3 - s2) * m1;
        c.v = ((6 * s2 - 6 * s) * c.p0 + (3 * s2 - 4 * s + 1) * m0 + (6 * s - 6 * s2) * c.p1 + (3 * s2 - 2 * s) * m1) / TT;
        c.a = ((12 * s - 6) * c.p0 + (6 * s - 4) * m0 + (6 - 12 * s) * c.p1 + (6 * s - 2) * m1) / (TT * TT);
        return s >= 1;
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    /** 退出去：靜止開始是 0.2 s³ + 0.8 s²（先慢後快）；還在開進來的車先停下再倒退。 */
    private static void out(Lane c) {
        double d = Math.abs(GarageRoom.HIDE - c.z), TT = Math.max(0.3, TOUT * Math.sqrt(d / -GarageRoom.HIDE)) + 0.15 * clamp(c.v / 30, 0, 1);
        seg(c, "out", GarageRoom.HIDE, -2.2 * d / TT, TT);
    }

    /** 開進來：從黑暗中是 1 − (1 − s)²（先快後慢到停）；還在倒出去的車先停下再開回來。 */
    private static void in(Lane c) {
        double d = Math.abs(c.z), TT = Math.max(0.35, TIN * Math.sqrt(d / -GarageRoom.HIDE)) + 0.25 * clamp(-c.v / 30, 0, 1);
        seg(c, "in", 0, 0, TT);
    }

    /** 車道的一個固定子步（≤ 1/240 秒）：重設目標、移動、懸吊彈簧。 */
    private static void laneStep(double h) {
        Lane c = vis;
        if (c != null) {
            if (c.i != T && !"out".equals(c.mode)) out(c);
            else if (c.i == T && "out".equals(c.mode)) in(c);
        } else {
            c = lane[T];
            hide(c);
            c.v = -2 * GarageRoom.HIDE / TIN;
            seg(c, "in", 0, 0, TIN);
            show(c);
        }
        double z0 = c.z;
        if ("in".equals(c.mode) || "out".equals(c.mode)) {
            c.t += h;
            if (segAt(c)) {
                if ("in".equals(c.mode)) {
                    c.mode = "parked";
                    c.z = 0;
                    c.v = 0;
                    c.a = 0;
                } else {
                    wheelAcc += c.z - z0;
                    wheels(c);
                    hide(c);
                    return;
                }
            }
        } else c.a = 0;
        wheelAcc += c.z - z0;
        nodW += h * (-NOD_W * NOD_W * nodP - 2 * NOD_Z * NOD_W * nodW - NOD_K * c.a);
        nodP += h * nodW;
    }

    private static void wheels(Lane c) {
        double d = wheelAcc;
        wheelAcc = 0;
        if (d != 0) {
            CarModel m = G.cars.get(c.i);
            for (int k = 0; k < 4; k++) {
                Three.Euler r = m.wheels.get(k).getRotation();
                r.setX(r.getX() + d / 0.36);
            }
        }
    }

    /** 看得到的那台車在場景裡的位置與俯仰（每格一次，在子步之後）。 */
    private static void lanePose() {
        Lane c = vis;
        if (c == null) return;
        wheels(c);
        CarModel m = G.cars.get(c.i);
        m.group.getPosition().setZ(c.z);
        double th = NOD_MAX * Math.tanh(nodP / NOD_MAX);
        Three.Obj3D sp = G.sprung.get(c.i);
        sp.getRotation().setX(th);
        sp.getPosition().set(0, NOD_Y - NOD_Y * Math.cos(th), -NOD_Y * Math.sin(th));
    }

    /** 從現在看到的顏色開始混到第 i 隊（0.4 秒）。 */
    private static void blendTo(int i) {
        System.arraycopy(G.wts, 0, G.wts0, 0, G.wts.length);
        bt = 0;
        bTo = i;
    }

    private static boolean blendTick(double dt) {
        if (bt < 0) return false;
        bt += dt;
        double k = Flow.ezIO3(clamp((bt - BLEND_DELAY) / BLEND, 0, 1));
        for (int i = 0; i < G.wts.length; i++) G.wts[i] = (float) (G.wts0[i] + ((i == bTo ? 1 : 0) - G.wts0[i]) * k);
        G.colours();
        if (k >= 1) bt = -1;
        return true;
    }

    // ================= 對外：進場、離開、換車隊、跳過 =================
    /** 玩家改了車號：車庫的車與牆面跟著換。 */
    static void renumber() {
        if (G != null) G.renumber();
    }

    /** 進場：intro 播開場；dolly 從往後拉開的位置開始（0..1，之後 0.45 秒推回來）。車庫要已經建好（沒建完的當場建完）。 */
    static void enter(boolean withIntro, double d) {
        if (G != null && G.lv != Gfx.lv) leave();
        if (G == null) build();
        while (!buildStep()) {
            // 每呼叫一次多建一台車
        }
        int team = Options.team;
        if (T != team || bt >= 0 || vis != lane[team] || !"parked".equals(vis.mode)) snapTeam(team);
        MobileFlow.yaw = 0;
        MobileFlow.dragT = -1e9;
        dolly = d;
        snap = true;
        lastT = Js.now();
        frostReset();
        if (withIntro && Flow.motion()) {
            orbit = A0;
            introStart();
        } else {
            introEnd();
            G.crewSnap();
        }
        orbV = Flow.motion() && intro == null ? SPIN : 0;
        if (d > 0 && Flow.motion()) Flow.val("garDolly", () -> dolly, v -> dolly = v, 0, 0.45, 0);
        apply();
    }

    /** 開始比賽（或拆掉重建）：全部釋放。 */
    public static void leave() {
        GarageRoom g = G;
        G = null;
        built = false;
        vis = null;
        intro = null;
        if (g == null) return;
        g.dispose();
        Dom.body().getClassList().remove("garIntro");
        if (Game.cSkip != null) Flow.set(Game.cSkip, 0);
        frostReset();
        Three.camNoView(Gfx.camera);
    }

    /** 點了一個車隊：重設車道與混色目標（有動畫），或快速交叉淡化（靜態車庫）。 */
    static void team(int i) {
        if (!ready() || T == i && bt < 0) return;
        if (!Flow.motion()) {
            Snap.crossfade(() -> {
                if (ready()) snapTeam(i);
            }, 0.2);
            return;
        }
        T = i;
        blendTo(i);
    }

    private static void introStart() {
        intro = new Intro();
        doorK = 0;
        rowK[0] = rowK[1] = rowK[2] = 0;
        MobileFlow.yaw = 0;
        G.crewIntro();
        // 選單在畫面外等鏡頭推進的後半段（手機的車手名稱那一步：等到離開那一步）
        if (!away()) {
            intro.ui = 1;
            Game.introUI(0, 0);
        }
    }

    private static void introEnd() {
        Intro I = intro;
        intro = null;
        doorK = 1;
        rowK[0] = rowK[1] = rowK[2] = 1;
        Dom.body().getClassList().remove("garIntro");
        if (I != null && I.ui < 3) Game.introUI(3, 0);
    }

    /**
     * 開場中點一下：剩下的時間表跑快一點，前後平順，結束時剛好是環繞的速度
     * （t = t0 + left · f(u)，f 是三次式，f'(0) = f'(1) = 0.55 / left，時鐘在兩端都保持原速）。
     */
    static void skip() {
        if (G == null || intro == null) return;
        Intro I = intro;
        double left = I_END - I.t;
        if (I.sk != null || left < I_SKIP / 2.9) return;
        Skip s = new Skip();
        s.t0 = I.t;
        s.left = left;
        s.u = 0;
        s.m = I_SKIP / left;
        I.sk = s;
    }

    /** 手機分步、不在車隊那一步：開場等著。 */
    private static boolean away() {
        return Dom.body().getClassList().contains("mflow") && MobileFlow.mstep != 1;
    }

    /** 上面開著對話框、或載入畫面還在：開場等著（版面編輯器也算：開場的點一下會吃掉所有點擊）。 */
    private static boolean modal() {
        return !Dom.byId("tutAsk").isHidden() || SettingsView.isOpen() || !Dom.byId("fsHelp").isHidden() || !Dom.byId("veil").isHidden() || TouchEdit.on;
    }

    /** 選賽道畫面選的輪胎配方也顯示在車庫的車上。 */
    static void tyre() {
        if (G == null) return;
        String t = Settings.u("tyre");
        G.band.getColor().set(Tyres.COL[Tyres.index(t)]);
        G.bandTyre.getColor().copy(G.band.getColor()).convertSRGBToLinear();
        G.tyre = t;
    }

    /** 往選賽道畫面時：鏡頭往後退（d 秒），交叉淡化時畫面是靜止的。 */
    static void easeOut(double d) {
        if (G == null) return;
        Flow.val("garDolly", () -> dolly, v -> dolly = v, 1, d, 0);
    }

    /** 上次拖曳車庫畫面的時間（毫秒）。 */
    public static double dragT() {
        return MobileFlow.dragT;
    }

    /** 開場還停在一開始、等著選單（手機從第 0 步進到第 1 步時由開場帶進來）。 */
    static boolean introWaiting() {
        return G != null && intro != null && intro.ui == 0;
    }

    private static void apply() {
        G.lights(rowK, dim.x[0], doorK);
    }

    // ================= 每格 =================
    /** 車庫自己的時鐘（每格的實際時間，最多 0.25 秒），每個動作在任何幀率下都花一樣的時間。 */
    public static void tick() {
        if (!ready()) return;
        double now = Js.now(), dt = lastT > 0 ? Math.min(0.25, Math.max(0, (now - lastT) / 1000)) : 1.0 / 60;
        lastT = now;
        if (G.lv != Gfx.lv) {
            Game.flowGarageRebuild();
            return;
        }
        boolean motion = Flow.motion(), held = away() || modal();
        if (!Settings.u("tyre").equals(G.tyre)) tyre();
        if (!motion) { // 靜態車庫：沒有開場、不環繞、車不動
            if (intro != null) {
                introEnd();
                G.crewSnap();
            }
            if (vis != lane[T] || !"parked".equals(vis.mode) || bt >= 0) snapTeam(T);
        }
        G.clock += dt;
        // 開場播到一半變成手機分步、又不在車隊那一步（例如平板轉直、視窗縮小）：選單先放回來，等到車隊那一步再播
        if (intro != null && intro.ui > 0 && away()) {
            if (intro.ui < 3) Game.introUI(3, 0);
            intro.ui = 0;
        }
        // 開場
        if (intro != null && !held) {
            Intro I = intro;
            if (I.ui == 0) {
                I.ui = 1;
                Game.introUI(0, 0);
            }
            if (I.sk != null) {
                Skip S = I.sk;
                S.u = Math.min(1, S.u + dt / I_SKIP);
                double u = S.u, f = (u * u * u - 2 * u * u + u) * S.m + (3 * u * u - 2 * u * u * u) + (u * u * u - u * u) * S.m;
                I.t = S.t0 + S.left * f;
            } else I.t += dt;
            double t = I.t;
            doorK = Flow.ezIO3((t - I_DOOR0) / I_DOOR);
            for (int k = 0; k < 3; k++) rowK[k] = Flow.ezIO3((t - I_ROWS[k]) / I_ROW);
            if (I.ui == 1 && t >= I_HINT) {
                I.ui = 2;
                Game.introUI(1, t - I_HINT);
            }
            if (I.ui == 2 && t >= I_UI) {
                I.ui = 3;
                Game.introUI(2, t - I_UI);
            }
            if (t >= I_END) {
                introEnd();
                orbV = SPIN;
            }
        }
        // 車道（固定的子步，最多 1/240 秒，懸吊彈簧在任何幀率下都一樣）
        if (motion) {
            int n = Math.max(1, (int) Math.ceil(dt * 240));
            double h = dt / n;
            for (int k = 0; k < n; k++) laneStep(h);
            lanePose();
        }
        G.blending = blendTick(dt);
        G.moving = vis != null && !"parked".equals(vis.mode) || vis == null;
        G.parked = !G.moving && vis == lane[T];
        // 車在動或顏色在混合時燈光稍暗（臨界阻尼彈簧，慢慢暗下去再亮回來）
        dim.step(0, G.moving || G.blending ? 0.72 : 1, 7, dt);
        // 環繞：慢慢自動轉；拖曳時慢慢停下，拖完 2.5 秒後再慢慢轉回來
        double want = motion && intro == null && now - MobileFlow.dragT > 2500 ? SPIN : 0;
        orbV += (want - orbV) * (1 - Math.exp(-dt / 0.45));
        if (intro == null) orbit += dt * orbV;
        G.introOn = intro != null;
        G.introT = intro != null ? intro.t : 0;
        G.uiBusy = Flow.animating();
        G.tickSet(dt, motion);
        apply();
        camera(dt);
        frost(now);
    }

    // ================= 鏡頭 =================
    // 寬螢幕（iPad 橫放、桌機）兩欄選單之間的空白；用版面位置量（不受滑進來的位移影響），版面可能變了才重量
    private static boolean gapDirty = true, gapOn;
    private static double gapL, gapR;
    private static Dom.El gapA, gapB;

    private static boolean gap() {
        if (!gapDirty || Flow.animating()) return gapOn;
        gapDirty = false;
        gapOn = false;
        if (!Dom.body().getClassList().contains("compact") && !Dom.byId("menu").isHidden()) {
            if (gapA == null) gapA = Dom.query("#menu .menuMain");
            if (gapB == null) gapB = Dom.query("#menu .side");
            if (gapA != null && gapB != null) {
                double l = Dom.layoutLeft(gapA) + gapA.getOffsetWidth(), r = Dom.layoutLeft(gapB);
                if (r - l > 140) {
                    gapL = l;
                    gapR = r;
                    gapOn = true;
                }
            }
        }
        return gapOn;
    }

    private static double fR, fFov, fOffX, fOffY, fCy, fLy, fLz;

    /** 環繞的構圖：wide = iPad／桌機（車和維修人員剛好在兩欄選單之間），step = 手機的車隊那一步。 */
    private static void frame() {
        double W = Dom.width(), H = Math.max(1, Dom.height()), asp = W / H, D2R = Math.PI / 180;
        boolean port = W < H, gp = !port && gap();
        fR = 8;
        fFov = 40;
        fOffX = 0;
        fOffY = 0;
        fCy = 1.75;
        fLy = 0.85;
        fLz = 0;
        if (port) {
            fR = 8.6;
            fCy = 1.95;
            fLy = 0.5;
            fFov = Math.min(75, 2 * Math.atan(Math.tan(20 * D2R) * 1.9 / asp) / D2R);
        } else if (gp) {
            fR = 10.2;
            fCy = 3.2;
            fLy = 0.42;
            fLz = 0.5;
            double wantW = (gapR - gapL) * 0.9;
            fFov = clamp(2 * Math.atan(6.2 * W / wantW / (2 * 10.2 * asp)) / D2R, 40, 74);
            fOffX = W / 2 - (gapL + gapR) / 2;
        } else if (Dom.body().getClassList().contains("mflow") && MobileFlow.mstep == 1) {
            fR = 9.6;
            fCy = 2.5;
            fLy = 0.7;
            fLz = 0;
            fOffY = H * 0.06;
        }
        fR *= 1 + 0.3 * dolly;
        fCy += 0.6 * dolly;
    }

    // 軟限制：路線平順地彎到限制上，不是硬碰
    private static double softMax(double v, double lim, double k) {
        return v < lim - k ? v : lim - k * Math.exp(-(v - lim + k) / k);
    }

    /** 環繞角度 a 的鏡頭位置，留在房間裡（離側牆與後牆 0.7 m）。 */
    private static void orbitAt(double a, double[] o) {
        double x = Math.cos(a) * fR, z = fLz + Math.sin(a) * fR;
        o[0] = Math.signum(x) * softMax(Math.abs(x), GarageRoom.W / 2 - 0.7, 0.6);
        o[1] = fCy + Math.sin(a * 0.7) * 0.15;
        o[2] = -softMax(-z, GarageRoom.D / 2 - 0.7, 0.6);
    }

    private static final double[] cpP = new double[3], cpL = new double[3], b0 = new double[3], b1 = new double[3], b2 = new double[3], b3 = new double[3];

    private static void camera(double dt) {
        frame();
        double a = orbit + MobileFlow.yaw;
        orbitAt(a, cpP);
        cpL[0] = 0;
        cpL[1] = fLy;
        cpL[2] = fLz;
        if (intro != null) {
            double t = intro.t;
            // 從門口沿三次 Bézier 曲線：先直直進來，再沿切線彎進環繞的圓；時間的扭曲從靜止出發（f'(0) = 0），
            // 到達時剛好是環繞的速度（f'(1) = m），所以沒有頓挫
            b0[0] = 0;
            b0[1] = 2.2;
            b0[2] = GarageRoom.D / 2 + 12;
            b1[0] = b0[0];
            b1[1] = b0[1];
            b1[2] = b0[2] - 6;
            orbitAt(A0, b3);
            double sg = Math.signum(SPIN), tx = -Math.sin(A0) * fR * sg, ty = 0.105 * Math.cos(0.7 * A0) * sg, tz = Math.cos(A0) * fR * sg;
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz), vEnd = tl * Math.abs(SPIN);
            b2[0] = b3[0] - tx / tl * 4;
            b2[1] = b3[1] - ty / tl * 4;
            b2[2] = b3[2] - tz / tl * 4;
            double s = clamp((t - I_CAM0) / I_CAM, 0, 1), m = vEnd * I_CAM / 12, u = s * s * (3 - 2 * s) + m * (s * s * s - s * s), w = 1 - u;
            for (int k = 0; k < 3; k++) cpP[k] = b0[k] * w * w * w + b1[k] * 3 * w * w * u + b2[k] * 3 * w * u * u + b3[k] * u * u * u;
            double kl = Flow.ezIO3((t - I_LOOK0) / I_LOOK);
            cpL[0] = 0;
            cpL[1] = 2.4 + (fLy - 2.4) * kl;
            cpL[2] = GarageRoom.D / 2 + (fLz - GarageRoom.D / 2) * kl;
        }
        // 位置與注視點各自跟著臨界阻尼彈簧（注視點軟一點），鏡頭與構圖偏移也是：構圖改變（旋轉、版面、手機分步）會滑過去
        if (snap) {
            snap = false;
            for (int k = 0; k < 3; k++) {
                cP.snap(k, cpP[k]);
                cL.snap(k, cpL[k]);
            }
            cF.snap(0, fFov);
            cF.snap(1, fOffX);
            cF.snap(2, fOffY);
        } else {
            for (int k = 0; k < 3; k++) {
                cP.step(k, cpP[k], 9, dt);
                cL.step(k, cpL[k], 7, dt);
            }
            cF.step(0, fFov, 7, dt);
            cF.step(1, fOffX, 7, dt);
            cF.step(2, fOffY, 7, dt);
        }
        double W = Dom.width(), H = Math.max(1, Dom.height()), ox = cF.x[1], oy = cF.x[2];
        Three.Camera cam = Gfx.camera;
        if (Math.abs(ox) > 0.5 || Math.abs(oy) > 0.5) Three.viewOffset(cam, W, H, ox, oy);
        else Three.camNoView(cam);
        cam.getPosition().set(cP.x[0], cP.x[1], cP.x[2]);
        cam.getUp().set(0, 1, 0);
        cam.setNear(0.2);
        cam.lookAt(cL.x[0], cL.x[1], cL.x[2]);
        cam.setFov(cF.x[0]);
        cam.updateProjectionMatrix();
        if (vis != null) G.cars.get(vis.i).setAero((Math.sin(a * 1.3) + 1) / 2);
    }

    // ================= 選單後面的霧面底 =================
    // 只有後面透出車隊橫幅或輪胎架的選單面板，才加一層淡淡的霧面（16 % 色調加輕微模糊，見樣式表），大字和亮色毯子上的
    // 文字才讀得清楚；其他面板保持透明。面板的範圍只在版面可能變了之後才重量（縮放、捲動、分步、面板大小），選單在動時不量。
    private static final List<Dom.El> frostEls = new ArrayList<>();
    private static double[] frostRect;
    private static boolean[] frostOn;
    private static boolean frostDirty = true, frostInit;
    private static final double[] box = new double[4], rect = new double[4];

    /** 版面可能變了：下次重量。 */
    static void frostReset() {
        frostDirty = true;
        gapDirty = true;
    }

    private static void frost(double now) {
        if (now - frostT < 120 || Flow.animating()) return;
        frostT = now;
        if (!frostInit) {
            frostInit = true;
            Fullscreen.JSObjectList.each(Dom.queryAll(FROST), frostEls::add);
            frostRect = new double[frostEls.size() * 4];
            frostOn = new boolean[frostEls.size()];
        }
        if (frostDirty) {
            frostDirty = false;
            for (int i = 0; i < frostEls.size(); i++) {
                Dom.rect(frostEls.get(i), rect);
                int o = i * 4;
                frostRect[o] = rect[0];
                frostRect[o + 1] = rect[1];
                frostRect[o + 2] = rect[2];
                frostRect[o + 3] = rect[3];
                if (rect[2] - rect[0] <= 0) frostRect[o] = frostRect[o + 2] = -1;
            }
        }
        double W = Dom.width(), H = Dom.height();
        Gfx.camera.updateMatrixWorld(false);
        int nb = 0;
        double[] B = boxes(G.banQ.size());
        for (double[] q : G.banQ) {
            if (!Three.projectBox(Gfx.camera, q, W, H, box)) continue;
            if (box[2] > 0 && box[0] < W && box[3] > 0 && box[1] < H) {
                B[nb * 4] = box[0] - 2;
                B[nb * 4 + 1] = box[1] - 2;
                B[nb * 4 + 2] = box[2] + 2;
                B[nb * 4 + 3] = box[3] + 2;
                nb++;
            }
        }
        for (int i = 0; i < frostEls.size(); i++) {
            int o = i * 4;
            boolean on = false;
            if (frostRect[o + 2] > frostRect[o])
                for (int b = 0; b < nb; b++) {
                    int p = b * 4;
                    if (frostRect[o] < B[p + 2] && frostRect[o + 2] > B[p] && frostRect[o + 1] < B[p + 3] && frostRect[o + 3] > B[p + 1]) {
                        on = true;
                        break;
                    }
                }
            if (frostOn[i] != on) {
                frostOn[i] = on;
                frostEls.get(i).getClassList().toggle("frost", on);
            }
        }
    }

    private static double[] boxBuf = new double[0];

    private static double[] boxes(int n) {
        if (boxBuf.length < n * 4) boxBuf = new double[n * 4];
        return boxBuf;
    }

    /** 畫車庫（還沒建好時畫一般的場景）。 */
    public static void draw() {
        if (!ready()) {
            Gfx.draw();
            Perf.afterDraw();
            return;
        }
        CarModel.envRoom();
        Gfx.renderer.render(G.scene, Gfx.camera);
        Perf.afterDraw();
    }

    // ================= 事件 =================
    private static boolean canSkip() {
        return G != null && intro != null && intro.ui >= 1 && intro.ui < 3 && !modal() && !away();
    }

    /**
     * 開場的前半段點任何地方（或按任何鍵）讓剩下的開場加快，這一下不做別的事。選單進來以後（第 2 段），按在選單的控制項上
     * 直接結束開場並照常作用（老玩家第一下就按「下一步」也算數）。版面變了重量霧面底；字型到了重畫橫幅。
     */
    static void install() {
        Dom.onCapture(Dom.window(), "pointerdown", e -> {
            if (!canSkip()) return;
            if (intro.ui >= 2 && Dom.closest(e.getTarget(), "#menu button,#menu input,#mNav button") != null) {
                introEnd();
                G.crewSnap();
                return;
            }
            skip();
            e.stopPropagation();
        }, true);
        Dom.onCapture(Dom.window(), "keydown", e -> {
            if (canSkip()) {
                skip();
                e.preventDefault();
                e.stopPropagation();
            }
        }, true);
        Dom.onCapture(Dom.window(), "resize", e -> frostReset(), false);
        Dom.on(Dom.byId("menu"), "scroll", e -> frostReset(), true);
        Dom.resizeObs("#menu .menuMain|#menu .side|#menu .teams", Garage::frostReset);
        Dom.fontsReady(() -> {
            if (G != null) G.fontsRedraw();
        });
    }
}
