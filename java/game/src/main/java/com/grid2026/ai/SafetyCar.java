package com.grid2026.ai;

import com.grid2026.car.CarCore;
import com.grid2026.car.CarState;
import com.grid2026.track.TrackData;
import com.grid2026.util.Rng;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;

/**
 * 安全車（正賽、錦標賽、生涯）：有車停在賽道上時全場減速，安全車開到領先者前面，差距重新拉近，路清空後再重新起跑。
 *
 * <pre>
 *  沒有 OFF ─有車停在賽道上→ 出動 OUT ─路清空、車隊跟上（或只剩兩圈）→ 這一圈進站 IN ─安全車進維修道、領先者過起跑線→ 沒有 OFF
 * </pre>
 *
 * <ul>
 *   <li>誰會停：設定選「偶爾」或「每場」時，有一台電腦車會故障，慢慢靠邊停下來（退賽）；另外任何車（包括玩家）停在賽道上 {@link #STILL} 秒也算。
 *       只剩不到 {@link #LATE} 圈時不出動，只有黃旗。</li>
 *   <li>減速：每台車有速度上限（{@link #cap}），跟著前車保持距離；玩家的車由車隊限速（race/Race），所以不會因為超速被罰。</li>
 *   <li>不可超車：玩家超過前面的車要在 {@link #GIVE_T} 秒內讓回去，沒有讓才罰（race/Rules）。停住、很慢、進站的車可以過。</li>
 * </ul>
 */
public final class SafetyCar {
    public static final int OFF = 0, OUT = 1, IN = 2;
    /** 事件：故障停車、出動、這一圈進站、重新起跑、請讓回位置（a = 哪一台）、已經讓回、沒有讓、不能超過安全車、不出動時的黃旗。 */
    public static final int E_FAIL = 1, E_OUT = 2, E_IN = 3, E_GREEN = 4, E_ASK = 5, E_OK = 6, E_LATE = 7, E_PASS = 8, E_YELLOW = 9;
    /** 停在賽道上幾秒就出動、剩幾圈以內不出動、讓回位置的期限。 */
    public static final double STILL = 8, LATE = 1.65, GIVE_T = 12;
    /** 安全車的速度：車隊速度曲線的倍率與上限（m/s）；還在追上車陣的車的倍率與上限。 */
    private static final double SC_K = 0.67, SC_V = 54, RUN_K = 0.88, RUN_V = 72;

    /** 事件的接收者（race/Race）。 */
    public interface Sink {
        void sc(int what, int a);
    }

    private final World w;
    private final TrackData tr;
    private final CarCore core;
    private final TrackData.At q = new TrackData.At();
    public Sink sink;

    /** 0 關、1 偶爾、2 每場。 */
    public int mode;
    public int phase;
    /** 這次出動了幾秒。 */
    public double t;
    /** 安全車在畫面上（出動到開進維修道）；它的位置與車頭（沒有車輛物理）。 */
    public boolean shown;
    public final CarState car = new CarState();
    /** 上一步的位置（畫面內插用）。 */
    public double px, py, pz, ph;
    /** 0 在賽道上、1 開進維修道、2 從維修道開出來。 */
    private int path;
    private double dIn, rIn, inT, off, offV;
    private int inLap;

    /** 故障退賽的車（-1 = 沒有）、已經拖走了。 */
    public int dead = -1;
    public boolean gone;
    private double deadS, deadSide, deadT, failAt;
    private boolean stopped;
    /** 退賽後過了幾秒（名次提示用）。 */
    public double outT = 99;

    private int laps, used;
    private double[] still = new double[0], rnd = new double[1];
    private int n;

    /** 玩家：前面的車、要讓回去的車（每台一個位元）、還剩幾秒、超過了安全車、開得太慢多久了。 */
    private int front, owed;
    public double giveT;
    public boolean passedSc;
    private double lastG, slowT;

    SafetyCar(World w, CarCore core) {
        this.w = w;
        this.tr = w.tr;
        this.core = core;
    }

    /** 開賽時：決定會不會有車故障、什麼時候（同一個種子結果相同）。 */
    public void plan(int laps, int mode, double seed) {
        this.laps = laps;
        this.mode = mode;
        n = w.n;
        still = new double[n];
        phase = OFF;
        dead = -1;
        shown = gone = stopped = passedSc = false;
        used = front = owed = 0;
        t = giveT = slowT = off = offV = 0;
        outT = 99;
        failAt = Double.POSITIVE_INFINITY;
        rnd[0] = Rng.seed(seed, 7100);
        double a = Rng.next(rnd, 0), b = Rng.next(rnd, 0);
        if (mode == 0 || laps < 3 || n < 4) return;
        if (mode == 2 || a < (laps < 4 ? 0.2 : laps < 7 ? 0.4 : 0.5)) failAt = 0.35 + b * (laps - 2.3 - 0.35);
    }

    /** 測試用：現在就有車故障。 */
    public void failNow() {
        failAt = 0;
    }

    /** 測試用：把電腦車 k 放到玩家後面 12 公尺（當成玩家剛超過它）。 */
    public void behind(int k) {
        for (int j = 0; j < n; j++) if (w.cars[j].me) {
            CarState c = w.cars[k], p = w.cars[j];
            double g = w.progress(p) - 12;
            c.laps = Math.floor(g / tr.tl);
            c.s = g - c.laps * tr.tl;
        }
    }

    /** 全場減速中（從出動到重新起跑）。 */
    public boolean on() {
        return phase != OFF;
    }

    /** 安全車擋得到玩家：在賽道上時才算；開進維修道以後不擋進站的車。 */
    boolean solid() {
        return shown && path != 1;
    }

    /** 這台車退賽了。 */
    public boolean out(int k) {
        return k == dead;
    }

    /** 玩家要把位置還給誰（-1 = 沒有）。 */
    public int owedTo() {
        return owed == 0 ? -1 : Integer.numberOfTrailingZeros(owed);
    }

    private void tell(int what, int a) {
        if (sink != null) sink.sc(what, a);
    }

    // ================= 每一步 =================
    /** 電腦車移動之前（World.aiStep）。 */
    void step(double dt) {
        if (mode == 0 || w.formOn || w.aiPhys || !w.modeRace || w.tut || still.length != w.n) return;
        outT += dt;
        px = car.x;
        py = car.y;
        pz = car.z;
        ph = car.h;
        if (phase == OFF && shown) drive(dt, 0); // 綠旗之後：繼續開到維修道裡的停車處再收掉
        int lead = leader();
        if (lead < 0) return;
        double lp = w.progress(w.cars[lead]) / tr.tl;
        if (dead < 0 && phase == OFF && lp >= failAt && lp < laps - LATE - 0.2) fail();
        boolean blocked = dead >= 0 && !gone && stopped;
        for (int k = 0; k < n; k++) {
            CarState c = w.cars[k];
            boolean s = k != dead && !c.finished && !c.inPit && c.ap == 0 && Math.abs(c.v) < 1.5 && Math.abs(c.d) < tr.hwAt(c.s) + 1.5 && w.raceT > 25;
            still[k] = s ? still[k] + dt : 0;
            blocked |= still[k] > (phase == OFF ? STILL : 2);
        }
        if (phase == OFF) {
            if (blocked && (dead < 0 || gone || deadT > 3)) {
                if (lp < laps - LATE && laps >= 3 && used < 2 && !w.cars[lead].finished) deploy(lead);
                else if (used < 9) {
                    used = 9;
                    tell(E_YELLOW, 0);
                }
            }
            if (dead >= 0 && !gone && stopped && phase == OFF && deadT > 25) tow(false);
            return;
        }
        t += dt;
        boolean force = lp >= laps - 2;
        if (dead >= 0 && !gone && t > 12) tow(force || t > 90);
        if (shown) drive(dt, lead);
        if (phase == OUT) {
            double toPit = tr.tl - tr.pitRel(car.s);
            boolean clear = !blocked && (dead < 0 || gone);
            if (toPit > 500 && toPit < 1700 && path == 0 && t > 20 && (force || clear && (bunched(t > 50 ? 1 : 0) || t > 75))) {
                phase = IN;
                tell(E_IN, 0);
            }
        } else if (path == 1 || !shown) {
            inT += dt;
            CarState L = w.cars[lead];
            if (L.laps > inLap || inT > 45) {
                green();
                return;
            }
        }
        player(dt);
    }

    /** 在賽道上（不在維修道、沒退賽、沒完賽）跑最前面的車。 */
    private int leader() {
        int b = -1;
        for (int k = 0; k < n; k++) {
            CarState c = w.cars[k];
            if (k == dead || c.finished || c.inPit || c.ap != 0) continue;
            if (b < 0 || w.progress(c) > w.progress(w.cars[b])) b = k;
        }
        return b;
    }

    /** 車隊都跟上了：在賽道上的每一台離前面那台（或安全車）都不遠；落後很多（大半圈、被套圈）的不等，不然安全車會跑好幾圈。 */
    private boolean bunched(int slack) {
        for (int k = 0; k < n; k++) {
            CarState c = w.cars[k];
            if (k == dead || c.inPit || c.ap != 0 || still[k] > 2 || c.finished) continue;
            double g = Math.min(gapAhead(k), ahead(car.s, c.s));
            if (g > 70 && g < 700 && --slack < 0) return false; // 落後太多的不等；slack = 容許幾個還沒補上的空隙
        }
        return true;
    }

    /** s 在 from 前面幾公尺（後面是負的，最多半圈）。 */
    private double ahead(double s, double from) {
        double g = s - from, TL = tr.tl;
        return g - TL * Math.floor(g / TL + 0.5);
    }

    private double gapAhead(int k) {
        int a = nextCar(k);
        return a < 0 ? 1e9 : w.near(w.cars[a], w.progress(w.cars[k]));
    }

    /** 緊接在前面、一起排隊的車（不看橫向位置）；停住、進站、退賽的，以及要把位置讓出來的玩家不算。 */
    private int nextCar(int k) {
        double pc = w.progress(w.cars[k]), bg = 1e9;
        int b = -1;
        for (int j = 0; j < n; j++) {
            CarState o = w.cars[j];
            if (j == k || j == dead || o.finished || o.inPit || o.ap != 0 || still[j] > 2) continue;
            if (o.me && mayPass(k, j)) continue;
            double g = w.near(o, pc);
            if (g > 0 && g < bg) {
                bg = g;
                b = j;
            }
        }
        return b;
    }

    /** 電腦車 k 現在可以超過 o：停住或退賽的車、開得太慢的玩家、要把位置還給它的玩家。 */
    boolean mayPass(int k, int o) {
        if (o < 0 || o == dead || still[o] > 1) return true;
        return w.cars[o].me && ((owed & 1 << k) != 0 || slowT > 5);
    }

    /** 全場減速時這台車最快可以開多快（沒有減速時是無限大）；電腦車與玩家的限速都用它。 */
    public double cap(int k) {
        CarState c = w.cars[k];
        if (phase == OFF || c.finished || k == dead) return Double.POSITIVE_INFINITY;
        double[] P = w.prof[c.ti];
        double p = c.me ? 1e9 : tr.lerpS(P, c.s), v = Math.min(p * RUN_K, RUN_V);
        if (c.me && passedSc) return 8;
        if (c.me && owed != 0) return 22;
        double pc = w.progress(c);
        for (int j = 0; j < n; j++) { // 事故現場
            double g = j == dead && !gone || still[j] > 2 ? w.near(w.cars[j], pc) : 1e9;
            if (g > -5 && g < 220 && j != k) v = Math.min(v, 36);
        }
        int a = nextCar(k);
        double g = a < 0 ? 1e9 : w.near(w.cars[a], pc);
        if (g < 400) v = Math.min(v, follow(c.v, w.cars[a].v, g - World.CAR_L, 7 + 0.2 * c.v));
        else if (phase == IN && !shown || path == 1) v = Math.min(v, Math.min(tr.lerpS(P, c.s) * SC_K, SC_V)); // 領先者帶隊到起跑線
        double gs = shown && path != 1 ? ahead(car.s, c.s) : -1;
        if (gs > 0 && gs < 400) v = Math.min(v, follow(c.v, car.v, gs - World.CAR_L, 10 + 0.25 * c.v));
        return v;
    }

    private static double follow(double v, double vo, double gap, double want) {
        return Math.max(0, Math.min(vo + (gap - want) * 0.45, Math.sqrt(vo * vo + 2 * 6 * Math.max(0, gap - 2))));
    }

    // ================= 故障的車 =================
    private void fail() {
        failAt = Double.POSITIVE_INFINITY;
        int pick = -1, m = 0;
        for (int k = 0; k < n; k++) {
            CarState c = w.cars[k];
            if (c.me || c.finished || c.inPit || c.ap != 0 || c.laps < 0) continue;
            if (Rng.next(rnd, 0) * ++m < 1) pick = k;
        }
        if (pick < 0) return;
        dead = pick;
        outT = 0;
        gone = stopped = false;
        deadT = 0;
        CarState c = w.cars[pick];
        // 停車的地方：直一點、賽車線離停車那一側遠一點，不在維修道出入口與起跑直道
        double best = -1e9, s0 = c.s + c.v * c.v / (2 * 3.2) + 60;
        for (double x = 0; x < 700; x += 25) {
            double s = tr.wrapS(s0 + x), rr = tr.pitRel(s), bend = 0, l = 0;
            for (double y = -60; y <= 60; y += 20) {
                bend = Math.max(bend, Math.abs(tr.lerpS(w.ks, s + y)));
                l += w.lineAt(tr.wrapS(s + y)) / 7;
            }
            double sd = l > 0 ? -1 : 1, room = 1e9;
            for (double y = -60; y <= 60; y += 20) room = Math.min(room, tr.hwAt(s + y) - 1.2 - sd * w.lineAt(tr.wrapS(s + y)));
            double score = Math.min(room, 7) - bend * 300 - x * 0.004 - (rr < tr.pitLen + 80 || rr > tr.tl - 320 ? 50 : 0);
            if (score > best) {
                best = score;
                deadS = s;
                deadSide = sd;
            }
        }
        tell(E_FAIL, pick);
    }

    /** 故障的車自己的一步：滑行、靠邊、停住。傳回 true = 這台車由這裡移動。 */
    boolean deadStep(int k, double dt) {
        if (k != dead) return false;
        CarState c = w.cars[k];
        if (gone) return true;
        double prevS = c.s, prevD = c.d, left = Math.max(0, ahead(deadS, c.s));
        if (stopped) left = 0;
        double vt = Math.sqrt(2 * 3.2 * left);
        for (int j = 0; j < n; j++) {
            CarState o = w.cars[j];
            double g = j == k || Math.abs(o.d - c.d) > 2.4 ? -1 : w.near(o, w.progress(c));
            if (g > 0 && g < 40) vt = Math.min(vt, o.v + Math.max(0, g - World.CAR_L - 2) * 0.8);
        }
        c.v = c.v > vt ? Math.max(vt, c.v - 8 * dt) : Math.min(vt, Math.max(c.v - 1.5 * dt, Math.min(c.v + 2 * dt, 26)));
        if (left < 1 || stopped) {
            c.v = 0;
            stopped = true;
            deadT += dt;
        }
        c.s = tr.wrapS(c.s + c.v * dt);
        double hw = tr.hwAt(c.s), want = deadSide * (hw - 1.2), k1 = Math.min(1, c.v / 10), room = clamp((want - c.d) * 0.8, -2.2, 2.2) * k1;
        c.dvel = room;
        c.d = clamp(prevD + (room + nz(c.dv)) * dt, -hw, hw);
        c.dv = nz(c.dv) * Math.exp(-dt * 5);
        c.dT = c.d;
        c.xmode = c.otActive = false;
        c.lane = c.laneT = 0;
        w.settle(k, dt);
        w.adv(k, prevS);
        return true;
    }

    private static double nz(double v) {
        return Double.isNaN(v) ? 0 : v;
    }

    /** 拖走停住的車：玩家看不到的時候（已經開過去一段，或還很遠）；now = 不等。 */
    private void tow(boolean now) {
        CarState c = w.cars[dead];
        if (!stopped) return;
        for (int k = 0; k < n && !now; k++) {
            CarState p = w.cars[k];
            if (!p.me) continue;
            double g = ahead(c.s, p.s);
            if (g > -160 && g < 450) return;
        }
        gone = true;
        c.y = -1000; // 其他車的判斷都會略過高度差這麼多的車
        c.v = 0;
        c.d = 0;
        c.inPit = false;
        tr.at(c.s, 0, q);
    }

    // ================= 出動與收回 =================
    private void deploy(int lead) {
        phase = OUT;
        used++;
        t = inT = 0;
        front = owed = 0;
        giveT = slowT = 0;
        passedSc = false;
        off = offV = 0;
        CarState L = w.cars[lead];
        // 維修道出口就在領先者前面不遠：從那裡開出來；否則從前方看不到的地方上賽道
        double exit = tr.wrapS(tr.pitA + tr.pitLen - tr.pitT - 60), g = ahead(exit, L.s);
        path = 0;
        double s = exit;
        if (tr.hasPit && g > 330 && g < 1300) path = 2;
        else for (int i = 0; i < 40; i++) {
            s = tr.wrapS(L.s + 600 + i * 40);
            boolean ok = true;
            for (int k = 0; k < n; k++) {
                if (k == dead && gone) continue;
                double a = ahead(s, w.cars[k].s);
                if (w.cars[k].me ? a > -120 && a < 350 : Math.abs(a) < 35) ok = false;
            }
            if (ok) break;
        }
        car.s = s;
        car.d = path == 2 ? tr.pitSide * w.pitFast : w.lineAt(s);
        car.v = path == 2 ? 20 : 35;
        car.dvel = car.yaw = 0;
        car.slope = car.pitch = car.roll = car.lift = Double.NaN;
        tr.at(car.s, car.d, q);
        car.x = q.x;
        car.z = q.z;
        car.y = q.y;
        car.h = q.h;
        car.idx = q.i;
        shown = true;
        lastG = 0;
        for (int k = 0; k < n; k++) { // 不可超車：已經拿到的 OT 資格取消
            w.cars[k].otAvail = w.cars[k].otActive = false;
            w.cars[k].otBonus = 0;
        }
        w.pitUnderSc(laps);
        tell(E_OUT, dead >= 0 && !gone ? dead : -1);
    }

    private void green() {
        phase = OFF;
        front = owed = 0;
        giveT = 0;
        passedSc = false;
        java.util.Arrays.fill(still, 0);
        int lead = leader(); // 預定的故障落在這段期間或之後一圈內：取消，不要綠旗後馬上又出動
        if (lead >= 0 && failAt < w.progress(w.cars[lead]) / tr.tl + 1) failAt = Double.POSITIVE_INFINITY;
        tell(E_GREEN, 0);
    }

    /** 安全車自己的一步。 */
    private void drive(double dt, int lead) {
        CarState c = car;
        double[] P = w.prof[0];
        double rr = tr.pitRel(c.s), prevD = c.d;
        boolean away = phase == IN && tr.tl - rr < 700; // 快進站了：開快一點，和車隊拉開
        double vt = Math.min(tr.lerpS(P, c.s) * (away ? 0.74 : SC_K), away ? 60 : SC_V);
        double back = ahead(c.s, w.cars[lead].s);
        if (phase == OUT) vt *= back > 150 || back < 0 ? 0.75 : bunched(0) ? 1 : 0.85; // 等領先者、等車隊跟上來
        double wantOff = 0;
        if (path != 1) for (int j = 0; j < n; j++) { // 前面的車：慢的從旁邊繞過去，其他的跟著
            CarState o = w.cars[j];
            if (j == dead && gone || o.inPit) continue;
            double g = ahead(o.s, c.s), side = o.d - w.lineAt(o.s);
            if (g < -8 || g > 90) continue;
            if (o.v < vt * 0.5 && Math.abs(side) < 3.4) {
                double room = tr.hwAt(o.s) - 1.3, a = o.d + 3.6, b = o.d - 3.6;
                boolean left = a <= room && (b < -room || Math.abs(a - c.d) < Math.abs(b - c.d));
                wantOff = (left ? a : b) - w.lineAt(o.s);
                vt = Math.min(vt, Math.max(14, g * 0.6));
            }
            if (g > 0 && Math.abs(o.d - c.d) < 2.3) vt = Math.min(vt, follow(c.v, o.v, g - 5.2, 3 + 0.2 * c.v));
        }
        if (path == 0 && phase == IN && tr.hasPit) {
            double to = tr.tl - rr;
            if (to < 260) {
                vt = Math.min(vt, Math.sqrt(21 * 21 + 2 * 7 * (to + tr.pitT)));
                wantOff = tr.pitSide * (tr.hwAt(c.s) - 1.8) - w.lineAt(c.s);
            }
            if (rr < tr.pitT * 0.6) {
                path = 1;
                dIn = c.d * tr.pitSide;
                rIn = rr;
                inT = 0;
                inLap = (int) w.cars[lead].laps;
            }
        }
        double T = tr.pitT, E = tr.pitLen, stop = E - T - 25;
        if (path == 1) vt = Math.min(rr < T ? Math.sqrt(21 * 21 + 2 * 9 * (T - rr)) : 21, Math.sqrt(2 * 4 * Math.max(0, stop - rr)));
        if (path == 2) vt = rr < E - T ? 21 : 40;
        c.v = c.v < vt ? Math.min(vt, c.v + 6 * dt) : Math.max(vt, c.v - 10 * dt);
        c.s = tr.wrapS(c.s + c.v * dt);
        rr = tr.pitRel(c.s);
        if (path == 1) {
            double d = rr < T ? lerp(dIn, w.pitFast, World.formSmooth((rr - rIn) / Math.max(8, T - rIn))) : lerp(w.pitFast, w.pitMid, World.formSmooth((rr - stop + 45) / 35));
            c.d = prevD + clamp(tr.pitSide * d - prevD, -6 * dt, 6 * dt);
            if (c.v < 0.3 && rr > stop - 3) { // 停在維修道裡：玩家走遠了就收掉
                for (int j = 0; j < n; j++) if (w.cars[j].me && Math.abs(ahead(c.s, w.cars[j].s)) > 250) shown = false;
            }
        } else if (path == 2) {
            c.d = prevD + clamp(tr.pitSide * (rr < E - T ? w.pitFast : lerp(w.pitFast, tr.hwAt(c.s) - 2.2, World.formSmooth((rr - (E - T)) / T))) - prevD, -6 * dt, 6 * dt);
            if (rr >= E - 4 && rr < tr.tl / 2) {
                path = 0;
                off = c.d - w.lineAt(c.s);
                offV = 0;
            }
        } else { // 離賽車線的距離慢慢變
            double om = 1.6, a = clamp(om * om * (wantOff - off) - 2 * om * offV, -5, 5);
            offV = clamp(offV + a * dt, -3.2, 3.2);
            off += offV * dt;
            double hw = tr.hwAt(c.s) - 1.1;
            c.d = clamp(w.lineAt(c.s) + off, -hw, hw);
        }
        c.dvel = (c.d - prevD) / dt;
        w.head(c, dt);
        core.rideHeight(c, dt);
    }

    // ================= 玩家：不可超車 =================
    private void player(double dt) {
        int me = -1;
        for (int k = 0; k < n; k++) if (w.cars[k].me) me = k;
        if (me < 0) return;
        CarState p = w.cars[me];
        double pc = w.progress(p);
        if (p.inPit || p.ap != 0 || p.finished) {
            front = owed = 0;
            giveT = slowT = lastG = 0;
            passedSc = false;
            return;
        }
        // 太慢：後面的車可以過去
        slowT = p.v < 0.45 * Math.min(SC_V, tr.lerpS(w.prof[p.ti], p.s) * SC_K) && !passedSc && owed == 0 && gapAhead(me) > 45 ? slowT + dt : Math.max(0, slowT - dt * 3);
        int before = owed;
        for (int j = 0; j < n; j++) {
            if (j == me) continue;
            CarState o = w.cars[j];
            int bit = 1 << j;
            double g = w.progress(o) - pc;
            if (j == dead || o.finished || o.inPit || o.ap != 0 || o.v < 8 || Math.abs(g) > 400) {
                front &= ~bit;
                owed &= ~bit;
            } else if (g > 2) {
                front |= bit;
                owed &= ~bit;
            } else if (g < -4 && (front & bit) != 0) {
                front &= ~bit;
                owed |= bit;
            }
        }
        if (before == 0 && owed != 0) {
            giveT = GIVE_T;
            tell(E_ASK, owedTo());
        } else if (before != 0 && owed == 0) {
            giveT = 0;
            tell(E_OK, 0);
        } else if (owed != 0 && (giveT -= dt) <= 0) {
            int o = owedTo();
            owed = 0;
            tell(E_LATE, o);
        }
        // 超過安全車
        double g = shown && path == 0 ? ahead(car.s, p.s) : 0;
        if (g == 0) passedSc = false;
        else if (!passedSc && g < -4 && g > -60 && lastG > 0 && lastG < 60) {
            passedSc = true;
            tell(E_PASS, 0);
        } else if (passedSc && (g > 3 || g < -300)) passedSc = false;
        if (g > 0 || g < -4) lastG = g;
    }
}
