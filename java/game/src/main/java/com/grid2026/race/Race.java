package com.grid2026.race;

import com.grid2026.ai.SafetyCar;
import com.grid2026.ai.World;
import com.grid2026.car.CarCore;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.track.TrackData;
import com.grid2026.util.Rng;

import static com.grid2026.util.JsMath.clamp;

/**
 * 比賽流程的狀態機與每一步的執行順序（原 js/main.js simStep、原 js/screens.js startRaceNow／showResults、原 js/physics.js updatePlayer、
 * 原 js/state.js spawnCars 的比賽邏輯，逐行移植）。
 *
 * <pre>
 *  選單 MENU ─開始→ 發車格 GRID ─┬─(暖胎圈)→ 暖胎圈 FORMATION → 回到發車格 GRID_RETURN ─全部停好 2.5 秒→ ┐
 *                                 ├─(跳過暖胎圈)──────────────────────────────────────────────────→ 五盞紅燈 LIGHTS ─熄燈→ 正賽 RACE
 *                                 └─(計時賽)─────────────────────────────────────────────────────────────────────────→ 正賽 RACE
 *  正賽 RACE ─玩家衝線→ 衝線 FINISH ─3.5 秒→ 結算 RESULTS ─(再來一場／退出)→ 發車格／選單
 *  暫停（paused）是任何比賽階段上的旗標：暫停時不走任何一步；重新開始 = 再「開始」一次；退出 = 回到選單。
 * </pre>
 *
 * <p>一步（{@link #step}）的順序與原版相同：碰撞預測 → 玩家（操作、自動進站、暖胎圈帶跑、物理、計時）→ 全部電腦車 → 碰撞處理 →
 * 差距紀錄 → 判罰。JS 只在呼叫前寫入玩家的輸入與設定、呼叫後讀回車輛狀態與事件（{@link Events}）。
 */
public final class Race {
    public static final int PH_MENU = 0, PH_GRID = 1, PH_FORMATION = 2, PH_GRID_RETURN = 3, PH_LIGHTS = 4, PH_RACE = 5, PH_FINISH = 6, PH_RESULTS = 7;
    public static final double GRID_GAP = 8, END_DELAY = 3.5;

    /** 每場比賽的狀態好壞（4.0.0-alpha.20）：車隊（這條賽道合不合車）與車手各自最多加減多少速度。 */
    static final double FORM_TEAM = 0.005, FORM_DRV = 0.007;
    /** 玩家的起跑位置（1 起算）；0 = 最後一位。預設第 8 位。 */
    public int startPos = 8;
    /** {@link #startPos}：依計時賽最佳圈排位；{@link #ttBest} 是玩家在這條賽道的最佳圈（秒，沒有是 NaN）。 */
    public static final int START_TT = -1;
    public double ttBest = Double.NaN;
    /** {@link #startPos}：照排位賽的結果（{@link #gridOrder}：參賽名單的編號，第一個是桿位）；沒有結果時和預設的第 8 位相同。 */
    public static final int START_Q = -2;
    public int[] gridOrder;
    /** 上次 {@link #grid} 算出的每台車（依參賽名單）的速度倍率：排位賽估電腦車的圈速用。 */
    double[] skills = new double[0];

    final TrackData tr;
    final CarCore core;
    public final World world;
    public final Timing timing;
    public final Rules rules;
    public final Formation form;
    public final Events ev = new Events();

    public int n, pk = -1;
    public int phase = PH_MENU;
    public boolean paused;
    public double raceT, simT, lightsT, goT, endTimer = -1;
    public int lightsOn;

    // ---- 這場比賽的設定（開始時由 JS 傳入） ----
    public boolean modeRace, tt, quali, tut, autoPit = true, ttFly, aiPhys;
    /** 判罰的嚴謹程度（4.0.0-alpha.117，每場開始時設定）；計時賽不看這個，見 {@link Rules#lv}。 */
    public Judge judge = Judge.STD;
    /** 這場比賽的對手強度（3.5：電腦車手的個性與失誤率依它調整）。 */
    public double diff = 0.975;
    /** 安全車：0 關、1 偶爾、2 每場都有車故障。 */
    public int scMode;
    public int laps = 3, formMode;
    /** 4.0.0-alpha.75：每台車規定要進站換胎幾次（生涯，alpha.87 起每一站不同；0 = 沒有規定），每少一次加罰 {@link Rules#STOP_PEN} 秒。 */
    public int mustPit;
    /** 玩家這場進站換胎幾次。 */
    public int stops;
    public double ttRec = Double.NaN, otdet = -1, gridLine, hw = 7, pitL0, pitL1, pitMid, t1s = 400, seed;
    private final double[] rrs = new double[1];

    // ---- 這一步玩家車的資訊（JS 用來冒煙、清掉離合器輸入） ----
    public boolean ran, zeroClutch, cin;
    public double x0, y0, z0, h0, v0, steer0, brk0;
    public boolean spin0, off0;

    public Race(TrackData track, CarCore core, World world) {
        this.tr = track;
        this.core = core;
        this.world = world;
        this.timing = new Timing(this);
        this.rules = new Rules(this);
        this.form = new Formation(this);
        world.timing = (k, p) -> timing.advance(k, p);
    }

    CarState car(int k) {
        return world.cars[k];
    }

    CarState player() {
        return pk >= 0 ? world.cars[pk] : null;
    }

    double tl() {
        return tr.tl;
    }

    double raceRnd() {
        return Rng.next(rrs, 0);
    }

    public boolean racing() {
        return phase >= PH_GRID && phase <= PH_FINISH;
    }

    private void setPhase(int p) {
        if (p == phase) return;
        phase = p;
        ev.add(Events.PHASE, -1, p, 0);
    }

    // ================= 發車格：順位、起跑參數（原 spawnCars） =================
    /**
     * 排發車順位並算出每台車的起跑參數。in = [種子, 車數, 玩家的車在清單中的位置, 難度, 正賽 1／計時賽 0, 發車線, 賽道半寬，
     * 之後每台車：車隊、車隊內第幾台、車隊速度]。依發車順位寫進 out 每台 8 格：清單位置、格子 s、d、起始圈數、反應時間、起步倍率、速度倍率、亂數狀態。
     * 順位：速度快的在前（車隊二號車慢一點，再加上這一場的狀態好壞），玩家在 {@link #startPos}；計時賽只有玩家。回傳車數。
     */
    public int grid(double[] in, double[] out) {
        seed = in[0];
        int ne = (int) in[1], me = (int) in[2];
        double diff = in[3];
        this.diff = diff;
        modeRace = in[4] != 0;
        gridLine = in[5];
        hw = in[6];
        rrs[0] = Rng.seed(seed, 999);
        // 4.0.0-alpha.20：每場的狀態好壞（同一個種子結果相同），平均是 0，不會改變難度；用另一串亂數，不影響反應時間等
        double[] form = new double[ne], frs = new double[1];
        for (int e = 0; e < ne; e++) {
            frs[0] = Rng.seed(seed, 2000 + (int) in[7 + e * 3]);
            form[e] = (Rng.next(frs, 0) * 2 - 1) * FORM_TEAM;
            frs[0] = Rng.seed(seed, 3000 + e);
            form[e] += (Rng.next(frs, 0) * 2 - 1) * FORM_DRV;
        }
        skills = new double[ne];
        for (int e = 0; e < ne; e++) skills[e] = skill(in, form, e);
        int[] order = new int[ne];
        int m = 0;
        for (int i = 0; i < ne; i++) if (i != me) order[m++] = i;
        // 穩定排序（插入排序）：比較值與原版相同
        for (int i = 1; i < m; i++) {
            int x = order[i], j = i - 1;
            while (j >= 0 && paceKey(in, x) + form[x] - paceKey(in, order[j]) - form[order[j]] > 0) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = x;
        }
        int cnt;
        if (!modeRace) {
            order[0] = me;
            cnt = 1;
        } else if (startPos == START_Q && gridOrder != null && gridOrder.length == ne) {
            for (int i = 0; i < ne; i++) order[i] = gridOrder[i];
            cnt = ne;
        } else {
            int at = startPos == START_Q ? Math.min(7, m) : startPos <= 0 ? m : Math.min(startPos - 1, m);
            if (startPos == START_TT && !Double.isNaN(ttBest) && ttBest > 0) { // 沒有紀錄（NaN）時從最後一位
                at = 0;
                for (int i = 0; i < m; i++) if (world.lapEst((int) in[7 + order[i] * 3], skill(in, form, order[i])) < ttBest) at++;
            }
            for (int i = m; i > at; i--) order[i] = order[i - 1];
            order[at] = me;
            cnt = m + 1;
        }
        // T1S：第一個彎（電腦車在這之前沿自己的發車縱列跑）
        {
            double g = modeRace ? gridLine : 0;
            t1s = g + 400;
            for (int i = (int) Math.floor((g + 30) / tr.ds + 0.5); i < tr.n * 0.5; i++) {
                if (Math.abs(world.ks[i]) > 1.0 / 250) {
                    t1s = i * tr.ds;
                    break;
                }
            }
        }
        double base = modeRace ? gridLine : 0;
        for (int gp = 0; gp < cnt; gp++) {
            int e = order[gp], o = gp * 8, eo = 7 + e * 3;
            boolean isMe = e == me;
            double s0 = base - 15 - gp * GRID_GAP, d0 = (gp % 2 != 0 ? -1 : 1) * Math.min(3, hw - 2);
            out[o] = e;
            out[o + 1] = s0;
            out[o + 2] = d0;
            out[o + 3] = s0 < 0 ? -1 : 0;
            // 起跑：燈熄後由前排往後一排一排反應（每排 0.07 秒，加一點隨機），起步力道越後面越弱（同一縱列每台都比前一台弱）
            out[o + 4] = isMe ? 0 : 0.18 + (gp >> 1) * 0.07 + raceRnd() * 0.04;
            out[o + 5] = isMe ? 1 : 1 - gp * 0.006 - raceRnd() * 0.01;
            out[o + 6] = skill(in, form, e);
            out[o + 7] = Rng.seed(seed, gp);
        }
        return cnt;
    }

    /** 電腦車的速度倍率：車隊速度 × 這一場的狀態 × 難度，二號車慢一點。 */
    private static double skill(double[] in, double[] form, int e) {
        int eo = 7 + e * 3;
        return clamp(in[eo + 2] * (1 + form[e]) * in[3] + (in[eo + 1] != 0 ? -0.006 : 0), 0.8, 1.012);
    }

    private static double paceKey(double[] in, int e) {
        int eo = 7 + e * 3;
        return in[eo + 2] + (in[eo + 1] != 0 ? -0.004 : 0);
    }

    // ================= 開始（原 startRaceNow 的比賽部分） =================
    /**
     * 車已由 JS 依 {@link #grid} 的結果放進共用陣列（buf、count）。這裡設定這場比賽：計時賽的起點、紅燈、計時歸零、暖胎圈，進入「發車格」。
     */
    public void start(double[] buf, int count) {
        ev.clear();
        world.setCars(buf, count);
        world.loadAll();
        n = count;
        pk = -1;
        for (int k = 0; k < n; k++) {
            CarState c = car(k);
            if (c.me) pk = k;
            c.ap = Rules.AP_NONE;
            c.apBlock = false;
            c.apIn = c.apR0 = c.apT0 = c.apHold = 0;
            c.apArm = false;
            c.pitWas = false;
            c.penalty = 0;
            c.penJump = false;
            c.penPit = 0;
            c.tlN = 0;
            c.tlPen = 0;
            c.tlOff = false;
            c.tlOnT = 0;
            Timing.resetCar(c);
            c.fS = c.s;
            c.fLaps0 = c.laps;
            c.estT = 0;
            c.lapsDown = 0;
        }
        rules.reset(n);
        limIn = false;
        core.limOn = tt && !ttFly; // 計時賽從維修站出發：限速器先開著
        stops = 0;
        world.pitFast = (pitL0 + pitL1) / 2;
        world.pitMid = pitMid;
        world.planPits(laps, mustPit, seed);
        world.skyStart(laps, seed);
        world.sc.sink = (what, a) -> {
            if (what == SafetyCar.E_LATE) rules.scPass(pk, a);
            else ev.add(Events.SAFETY, pk, what, a);
        };
        world.sc.plan(laps, tt || tut ? 0 : scMode, seed);
        world.initDrivers(diff); // 3.5：電腦車手的個性（同一個種子結果相同）
        CarState c = player();
        raceT = tt ? 0 : -1;
        if (tt && c != null) {
            double s0 = ttFly ? -flyDist() : c.boxS;
            int i0 = (int) (Math.floor(tr.wrapS(s0) / tr.ds) % tr.n);
            double d0 = ttFly ? world.line[i0] : tr.pitSide * pitMid;
            TrackData.At q = tr.at(s0, d0, new TrackData.At());
            c.x = q.x;
            c.y = q.y;
            c.z = q.z;
            c.h = q.h;
            c.s = tr.wrapS(s0);
            c.d = d0;
            c.idx = q.i;
            c.pitDone = true;
            c.pside = ttFly ? 0 : 1;
            if (ttFly) {
                c.v = world.prof[c.ti][i0] * 0.92;
                double r = c.ratio;
                c.gear = 8;
                for (int g = 1; g <= 8; g++) if (Phy.rpmFor(c.v * 3.6, g, r) < 11200) {
                    c.gear = g;
                    break;
                }
            }
        }
        lightsT = 0;
        lightsOn = 0;
        goT = 1 + raceRnd() * 1.5;
        paused = false;
        endTimer = -1;
        timing.reset(n);
        if (tt) ev.add(Events.TT_START, pk, ttFly ? 1 : 0, 0);
        form.start(formMode);
        phase = -1;
        setPhase(PH_GRID);
        world.storeAll();
    }

    /** 飛行圈的起點：起跑線前的直道有多長（80–420 公尺）。 */
    private double flyDist() {
        double d = 0;
        while (d < 420 && Math.abs(world.ks[(int) (Math.floor(tr.wrapS(-d - 30) / tr.ds) % tr.n)]) < 1.0 / 350) d += tr.ds;
        return Math.max(80, d);
    }

    // ================= 一步 =================
    /** 一個固定時間步（1/120 秒）。暫停或不在比賽中時什麼也不做。 */
    public void step(double h) {
        ev.clear();
        ran = false;
        zeroClutch = false;
        if (paused || !(racing() || phase == PH_RESULTS) || n == 0) return;
        world.loadAll();
        simT += h;
        if (phase == PH_GRID) setPhase(form.on ? PH_FORMATION : raceT < 0 ? PH_LIGHTS : PH_RACE);
        if (phase == PH_RESULTS) {
            worldStep(h, false, true);
            raceT += h;
            world.storeAll();
            return;
        }
        if (form.on) {
            form.step(h);
            if (form.on) {
                if (phase == PH_FORMATION && backOnGrid()) setPhase(PH_GRID_RETURN);
            } else setPhase(PH_LIGHTS);
            world.storeAll();
            return;
        }
        if (raceT < 0) {
            lightsT += h;
            int nl = Math.min(5, (int) Math.floor(lightsT));
            if (nl != lightsOn) {
                lightsOn = nl;
                ev.add(Events.LIGHTS, -1, nl, 0);
            }
            if (pk >= 0) rules.jumpStart(pk);
            if (lightsT > 5 + goT) {
                raceT = 0;
                lightsOn = 0;
                ev.add(Events.GO);
                ev.add(Events.CROWD, -1, 0, 0);
                setPhase(PH_RACE);
            }
        } else raceT += h;
        // 發車格上也有碰撞（那時只有玩家的車會動：搶跑不能推到前車）
        boolean aiGo = raceT >= 0 || !modeRace;
        worldStep(h, true, aiGo);
        if (raceT > 0) for (int k = 0; k < n; k++) timing.record(k);
        for (int k = 0; k < n; k++) rules.afterMove(k, h);
        if (endTimer > 0) {
            endTimer -= h;
            if (endTimer <= 0) toResults();
        }
        world.storeAll();
    }

    /** 暖胎圈的車回到起跑直道：桿位車離自己的格子不到 300 公尺，或已有車停好。 */
    private boolean backOnGrid() {
        for (int k = 0; k < n; k++) {
            CarState c = car(k);
            if (c.fParked || (c.gp == 0 && c.fTarget - timing.progress(c) < World.FORM_APP + 80)) return true;
        }
        return false;
    }

    /** 玩家衝線：3.5 秒後結算（原 endRaceSoon）。 */
    void playerFinished() {
        endTimer = END_DELAY;
        ev.add(Events.FINISH, pk, 0, 0);
        setPhase(PH_FINISH);
    }

    /**
     * 測試用（3.7）：玩家現在衝線、第 rank 名（1 起算），前面與後面的車給間隔固定的完賽時間，最後兩台沒完賽（推估）；
     * 玩家另外罰 pen 秒。名次仍由 {@link Timing#results} 計算。
     */
    void testFinish(int rank, double pen) {
        if (phase != PH_RACE || endTimer > 0) return;
        world.loadAll();
        double t0 = 84.2 * laps;
        int[] ord = new int[n];
        int at = Math.max(1, Math.min(n - 2, rank)) - 1, q = 0;
        for (int p = 0; p < n; p++) {
            if (p != at && q == pk) q++;
            ord[p] = p == at ? pk : q++;
        }
        for (int p = 0; p < n; p++) {
            CarState c = car(ord[p]);
            c.best = 82.6 + p * 0.137;
            if (p == at) c.penalty += pen;
            if (p >= n - 2) {
                c.laps = laps - 1;
                continue;
            }
            c.finished = true;
            c.laps = laps;
            c.finishT = t0 + p * 1.7 + p * p * 0.113 + c.penalty;
            timing.setFinished(ord[p]);
        }
        raceT = t0 + n * 1.7 + n * n * 0.113;
        world.storeAll();
        playerFinished();
    }

    /** 排位賽跑完一圈：sec 秒後看結果。 */
    void endSoon(double sec) {
        if (!(endTimer > 0)) endTimer = sec;
    }

    private void toResults() {
        endTimer = -1;
        setPhase(PH_RESULTS);
        ev.add(Events.RESULTS);
    }

    /**
     * 碰撞預測、玩家、電腦車、碰撞處理（原 corebridge.js coreRaceStep）。每台車的環境欄位與電腦車的設定先寫好（原 coreWorldPack 每一步寫入的值）。
     */
    void worldStep(double h, boolean contacts, boolean ai) {
        boolean live = racing();
        world.raceT = raceT;
        world.simT = simT;
        world.t1s = t1s;
        world.formT = form.t;
        world.otdet = otdet;
        world.modeRace = modeRace;
        world.live = live;
        world.formOn = form.on;
        world.tut = tut;
        world.aiPhys = aiPhys;
        world.ev = 0;
        for (int k = 0; k < n; k++) {
            CarState c = car(k);
            env(c, live, h);
            c.ev = 0;
            if (!c.me) aiSetup(c);
        }
        if (contacts) world.contactPredict(h);
        if (pk >= 0) playerStep(h, live);
        if (ai) world.aiStep(h);
        if (contacts) world.contactResolve(h);
        if ((world.ev & World.WEV_BUZZ) != 0) ev.add(Events.BUZZ, pk, 0, 0);
    }

    private void env(CarState c, boolean live, double h) {
        c.live = live;
        c.racing = live && raceT > 0;
        c.raceT = raceT;
        c.simT = simT;
        c.formOn = form.on;
        c.tut = tut;
        c.dt = h;
    }

    /** 電腦車的設定（原 carphys.js AI_SETUP）。 */
    private static void aiSetup(CarState c) {
        c.steerA = 1;
        c.weight = 1;
        c.dead = 10;
        c.ramp = false;
        c.guard = true;
        c.aeroAuto = true;
        c.gearAuto = true;
        c.clutchOn = false;
        c.df = 0;
        c.ratio = 1;
        c.bias = 56;
        c.charge = 2;
        c.modeKW = 220;
        c.pitTyre = -1;
        c.boxS = 0;
    }

    /**
     * 玩家的車一步（原 js/physics.js updatePlayer 的邏輯部分）：暖胎圈停格 → 操作 → 自動進站 → 暖胎圈電腦帶跑 → 物理 → 計時。
     * 輸入（鍵盤、觸控）與設定由 JS 寫在這台車的欄位裡；提示由 JS 依物理事件與 {@link Events} 處理。
     */
    private void playerStep(double h, boolean live) {
        int k = pk;
        CarState c = car(k);
        if (form.on && form.playerHold(k, h)) return;
        env(c, live, h);
        core.controls(c);
        double thr = c.cThr, brk = c.cBrk;
        rules.autoPitCheck(k, live, h);
        if (c.ap != Rules.AP_NONE) {
            rules.autoPitDrive(k);
            thr = c.uThr;
            brk = c.uBrk;
            c.xmode = false;
            c.uOtOn = false;
            zeroClutch = true;
        }
        if (form.on && c.fa != 0) {
            world.formDrive(k, h);
            thr = c.uThr;
            brk = c.uBrk;
            c.xmode = false;
            c.uOtOn = false;
            zeroClutch = true;
        }
        if (world.sc.on() && live && !c.inPit && c.ap == Rules.AP_NONE && !c.finished) { // 安全車：車隊幫忙限速，快撞上時也幫忙煞車
            double lim = world.sc.cap(k);
            thr *= clamp((lim - c.v) / 0.8, 0, 1);
            if (c.v > lim + 2) brk = Math.max(brk, clamp((c.v - lim - 2) * 0.05, 0, 0.6));
            c.uOtOn = false;
        }
        double prevS = c.s;
        x0 = c.x;
        y0 = c.y;
        z0 = c.z;
        h0 = c.h;
        v0 = c.v;
        spin0 = c.lSpin > 0;
        steer0 = c.steer;
        off0 = Math.abs(c.d) > tr.hwAt(c.s) + 1.4;
        brk0 = brk;
        c.uThr = thr;
        c.uBrk = brk;
        c.uCin = cin && !zeroClutch;
        c.uRnd = Rng.next(c);
        c.uAp = c.ap != Rules.AP_NONE;
        c.uFa = c.fa != 0;
        env(c, live, h);
        c.ev = 0;
        double tow = modeRace && live ? towMax * world.towOf(k) : 0;
        core.tow += (tow - core.tow) * Math.min(1, h / (tow > core.tow ? 0.3 : 0.5)); // 抽出來之後還留一下
        core.revOk = form.on && c.fa == 0 && form.revZone(c); // 3.3.1：只有回發車格對正時能倒車
        core.physics(c);
        core.revOk = false;
        ran = true;
        ev.add(Events.PEV, k, c.ev, 0);
        if ((c.ev & CarCore.EV_PIT_TYRE) != 0) stops++;
        if (live && pitDue() && !form.on && c.laps >= 1 && c.ap == Rules.AP_NONE) { // 還沒進站：接近入口時提醒
            double e = tr.tl - tr.pitRel(c.s);
            if (e < PIT_CALL && e + Math.max(0, c.v) * h >= PIT_CALL) ev.add(Events.PIT_NEAR, k, tr.pitSide, 0);
        }
        if (live && core.pitMan && tr.hasPit && !form.on && c.ap == Rules.AP_NONE) pitLim(k, c);
        if (live) timing.advance(k, prevS);
    }

    /** 手動限速器的提醒：開進入口車道時還沒開、出了維修道還沒關，各說一次。 */
    private void pitLim(int k, CarState c) {
        double rr = tr.pitRel(c.s);
        boolean in = !c.inPit && c.d * tr.pitSide > tr.hwAt(c.s) && (rr > tr.tl - tr.pitTapIn || rr < tr.pitT);
        if (in && !limIn && !core.limOn && c.v > Rules.PIT_LIMIT) ev.add(Events.PIT_LIM, k, 0, 0);
        limIn = in;
        if (c.pitWas && !c.inPit && core.limOn && rr > tr.pitLen / 2) ev.add(Events.PIT_LIM, k, 1, 0);
    }

    private boolean limIn;

    /** 玩家貼在前車後面時，空氣阻力最多少多少：直道極速約快 2.5%，和電腦車的尾流相同。 */
    public double towMax = 0.2;

    /** 離維修道入口幾公尺時提醒。 */
    private static final double PIT_CALL = 450;

    /** 玩家規定的進站次數還沒跑完。 */
    public boolean pitDue() {
        return stops < mustPit && pk >= 0 && !player().finished;
    }

    // ================= 指令 =================
    public void pause(boolean on) {
        paused = on && racing();
    }

    /** 退出（回到選單）：比賽結束，什麼都不保留。 */
    public void quit() {
        ev.clear();
        paused = false;
        n = 0;
        pk = -1;
        form.on = false;
        endTimer = -1;
        setPhase(PH_MENU);
    }

    public void takeover() {
        ev.clear();
        world.loadAll();
        form.takeover();
        world.storeAll();
    }

    /** 教學：把玩家的車放到 s0、路中央，停住（原 tutPlace）。 */
    public void place(double s0) {
        world.loadAll();
        CarState c = player();
        TrackData.At q = tr.at(s0, 0, new TrackData.At());
        c.x = q.x;
        c.y = q.y;
        c.z = q.z;
        c.h = q.h;
        c.s = tr.wrapS(s0);
        c.d = 0;
        c.idx = q.i;
        c.v = 0;
        c.yaw = 0;
        c.steer = 0;
        c.gear = 1;
        c.pside = 0;
        c.xmode = false;
        c.aero = 0;
        world.storeAll();
    }

    /** 卡住時回到賽道中央（原 resetPlayer）。 */
    public void reset() {
        world.loadAll();
        CarState c = player();
        c.pside = 0;
        c.ap = Rules.AP_NONE;
        TrackData.At q = tr.at(c.s, 0, new TrackData.At());
        c.x = q.x;
        c.z = q.z;
        c.h = q.h;
        c.v = 0;
        c.yaw = 0;
        c.steer = 0;
        c.d = 0;
        c.gear = 1;
        world.storeAll();
    }
}
