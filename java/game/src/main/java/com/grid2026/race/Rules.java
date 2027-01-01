package com.grid2026.race;

import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.ai.World;
import com.grid2026.track.Corners;
import com.grid2026.track.TrackData;
import com.grid2026.util.JsMath;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;
import static com.grid2026.util.JsMath.wrapPi;

/**
 * 判罰與規則：搶跑、賽道界線（出界、抄捷徑、界線外超車）、維修道超速，以及進站換胎的流程（自動進站：車真的開進維修道後由車隊開到維修位、換胎、開出去）。
 * 玩家與電腦車用同一套標準。4.0.0-alpha.6 重寫賽道界線與搶跑。
 *
 * <ul>
 *   <li>下面的數字是「標準」；4.0.0-alpha.117 起可以選寬鬆、標準、嚴格、職業，計時賽固定最嚴，每一段的數字在 {@link Judge}。</li>
 *   <li>搶跑：紅燈亮著時離開停車位置超過 0.5 公尺，罰 3 秒。</li>
 *   <li>賽道界線：用位置、車頭方向、軸距與輪胎外緣算出四個輪子，四輪都完全在白線外（路緣石不算賽道內）連續 0.3 秒（計時賽 0.15 秒）才算；
 *       只要有一個輪子壓到白線就不算，正賽與排位賽再放寬 1 公尺。回到線內 1 秒後才算下一次。正賽第 1 到 4 次警告，第 5 次黑白旗，第 6 次起每次罰 3 秒（4.0.0-alpha.33 放寬，原本第 4 次起罰 5 秒），一圈最多記 2 次；
 *       出界超過 {@link #TL_LONG} 秒而且還在加速，再記一次。計時賽這一圈不算成績。</li>
 *   <li>免罰（只有正賽）：{@link #PUSH_T} 秒內被別台車撞出去（看是誰往誰靠近，自己去撞別人的不免）、失控或撞牆而且明顯損失時間、
 *       閃避前方停住或打滑的車。</li>
 *   <li>抄捷徑：實際走的距離比賽車線短 25 公尺以上，直接罰 3 秒。</li>
 *   <li>在界線外超車：8 秒內把位置還給對方就不罰，沒有還罰 3 秒。電腦車會自己放慢讓回去。</li>
 *   <li>維修區：真的進了維修道的車不判；入口與出口的開口處，沒有進維修道的車只有占到便宜（省距離、超車）或一直開在外面才判。</li>
 *   <li>半徑小於 {@link #TL_TIGHT_R} 公尺的髮夾彎前後 {@link #TL_TIGHT_W} 公尺不判（車的最小迴轉半徑約 12–15 公尺，
 *       摩納哥 Fairmont 髮夾彎中心線半徑 11.8 公尺、內側 7 公尺，車身不可能完全留在白線內；目前只有這一個彎）。</li>
 *   <li>維修道超速：開進維修道（過了維修牆起點）那一刻的車速超過 90 km/h，正賽罰 3 秒，計時賽超過 85 km/h 警告；
 *       自動進站由車隊控制速度，不會被罰。維修道內的 80 km/h 限速器本身在車輛物理（CarCore）。</li>
 *   <li>手動限速器（4.0.0-alpha.86，設定裡打開才有，只管玩家）：維修道裡不會自動限速，整段都量車速，超過 85 km/h 罰 {@link #PIT_PEN_MAN} 秒，
 *       {@link #PIT_AGAIN} 秒後還在超速再罰一次；罰過後才打開限速器時，{@link #PIT_GRACE} 秒內不重複罰（每次進站一次）。</li>
 *   <li>自動進站（原 js/physics.js autoPitCheck／autoPitDrive，逐行移植）：只有整台車都進了維修道才接手；油門 85% 以上或轉向 60% 以上
 *       持續 0.25 秒可取消；換胎在車輛物理裡（停在自己的維修位 2.2 秒）。</li>
 * </ul>
 */
public final class Rules {
    /** 界線：回到線內多久後算下一次、多久算一直開在外面、低於這個車速（m/s）不計。 */
    public static final double TL_REARM = 1.0, TL_LONG = 3, TL_MINV = 8;
    /** 輪胎接地面：離車身中心最前（後）與最外側的距離（公尺；軸距 3.4、車寬 1.9）。 */
    public static final double WHEEL_L = Phy.WB / 2 + 0.1, WHEEL_W = 0.95;
    /** 讓位：一直放開油門（中途踩油門就重新算）、比正常慢很多共這麼多秒，要讓的車就在後面這麼多公尺內卻不超過去，就算已經讓了（電腦車在彎裡常常只跟著減速）。 */
    public static final double GIVE_OK = 3, GIVE_NEAR = 30;
    /** 被推出去的時限（秒）。 */
    public static final double PUSH_T = 1.5;
    /** 不判賽道界線的髮夾彎：中心線半徑（公尺）與前後範圍（公尺）。 */
    public static final double TL_TIGHT_R = 15, TL_TIGHT_W = 30;
    public static final double PIT_LIMIT = 22.2;
    /** 手動限速器（4.0.0-alpha.86）：罰秒（哪一段都一樣）、一直超速每隔幾秒再罰一次、剛打開限速器的寬限。 */
    public static final double PIT_PEN_MAN = 5, PIT_AGAIN = 2, PIT_GRACE = 7;
    /** 自動進站狀態（CarState.ap）。 */
    public static final int AP_NONE = 0, AP_IN = 1, AP_OUT = 2;

    private final Race r;
    private final TrackData.At q = new TrackData.At();

    Rules(Race race) {
        this.r = race;
    }

    /** 這場比賽用的標準：計時賽固定最嚴，其他照玩家選的（排位賽也是）。 */
    public Judge lv() {
        return r.tt && !r.quali ? Judge.TT : r.judge;
    }

    /** 一個可能是 NaN（JS 的 undefined）的數 &gt; 0（TeaVM 會把 x &gt; 0 寫成 !(x &lt;= 0)，NaN 時結果相反，所以先排除 NaN）。 */
    static boolean pos(double x) {
        return !Double.isNaN(x) && x > 0;
    }

    // ================= 判罰紀錄（無線電、結算表明細） =================
    /** 種類：搶跑、維修道超速、出界、一直開在外面、抄捷徑、沒有讓回位置、不追究、計時賽這一圈不計。 */
    public static final int R_JUMP = 0, R_PIT = 1, R_LIMIT = 2, R_LONG = 3, R_CUT = 4, R_GIVE = 5, R_FREE = 6, R_TT = 7, R_STOP = 8, R_SC = 9;
    /** 規定要進站卻沒有進站的罰秒（比進站一次多花的時間長，不進站不會比較快）。 */
    public static final double STOP_PEN = 30;
    /** 不追究的原因：被推出去、閃避前方的車、失控而且已經損失時間。 */
    public static final int F_PUSH = 1, F_AVOID = 2, F_SPIN = 3;

    /** 一次判罰（或不追究）。 */
    public static final class Rec {
        /** 哪一台車、種類、第幾圈（1 起算）、第幾彎（0 = 直道）、第幾次界線違規、不追究的原因、另一台車（沒有是 -1）。 */
        public int k, type, lap, corner, count, why, other = -1;
        /** 罰秒（0 = 警告或只記錄）、這時的累計罰時、省下幾公尺或時速。 */
        public double sec, total, val;
    }

    /** 一次進站（4.0.0-alpha.86）：哪一台車、第幾圈（1 起算）、在維修道裡一共幾秒、停著幾秒。只記有換胎的。 */
    public static final class Pit {
        public int k, lap;
        public double lane, stop;
        /** 換上哪一種胎（4.0.0-alpha.108）。 */
        public int comp;
        boolean tyres;
    }

    /** 全部車的進站（依出站順序）。 */
    public final java.util.ArrayList<Pit> pits = new java.util.ArrayList<>();
    private Pit[] inLane = new Pit[0];
    /** 每台車起跑時的輪胎。 */
    private int[] first = new int[0];

    /** 第 k 台車起跑時用哪一種胎。 */
    public int firstTyre(int k) {
        return first[k];
    }

    private double limT;
    /** 手動限速器：這次進站罰過了、寬限用過了、上一步限速器開著。 */
    private boolean limHit, limGrace, limWas;

    /** 換好胎、還沒開出維修道的（在維修道裡完賽，或成績出來時還在裡面）。 */
    public java.util.List<Pit> openPits() {
        java.util.List<Pit> l = new java.util.ArrayList<>();
        for (Pit p : inLane) if (p != null && p.tyres) l.add(p);
        return l;
    }

    /** 每一步：量在維修道裡的時間與停車的時間。 */
    private void pitClock(int k, CarState c, double dt) {
        if (first[k] < 0 || r.raceT <= 0) first[k] = com.grid2026.tyre.Tyres.shown(c.tyComp);
        Pit p = inLane[k];
        if (!c.inPit) {
            if (p != null && p.tyres) pits.add(p);
            inLane[k] = null;
            return;
        }
        if (p == null) {
            if (c.pitWas || c.finished || r.tt || r.tut || r.form.on || r.raceT <= 0) return;
            p = inLane[k] = new Pit();
            p.k = k;
            p.lap = (int) Math.max(1, c.laps + 1);
        }
        p.lane += dt;
        if (pos(c.pitT) && Math.abs(c.v) < 0.6) p.stop += dt;
        if (c.pitDone && !p.tyres) {
            p.tyres = true;
            p.comp = com.grid2026.tyre.Tyres.shown(c.tyComp);
        }
    }

    /** 手動限速器：在維修道裡超速。 */
    private void pitSpeed(int k, CarState c, double dt) {
        limT = Math.max(0, limT - dt);
        if (!c.inPit) {
            limT = 0;
            limHit = limGrace = false;
        }
        boolean on = r.core.limOn;
        if (on && !limWas && limHit && !limGrace) { // 剛打開：限速器只收油門，給時間煞下來；只給一次，不能靠一直開關躲罰
            limGrace = true;
            limT = Math.max(limT, PIT_GRACE);
        }
        limWas = on;
        if (!c.inPit || limT > 0 || c.v * 3.6 <= lv().pitMan || c.ap != AP_NONE || r.raceT <= 0 || r.form.on || r.tut || c.finished) return;
        limT = PIT_AGAIN;
        limHit = true;
        if (!r.tt) c.penPit++;
        Rec e = rec(k, R_PIT, c.s, r.tt ? 0 : PIT_PEN_MAN);
        e.val = c.v * 3.6;
        post(e);
    }

    /** 這場比賽的全部紀錄（依發生順序）。 */
    public final java.util.ArrayList<Rec> recs = new java.util.ArrayList<>();

    private Rec rec(int k, int type, double s, double sec) {
        CarState c = r.car(k);
        Rec e = new Rec();
        e.k = k;
        e.type = type;
        e.lap = (int) Math.max(1, c.laps + 1);
        e.corner = Corners.at(r.tr.def, r.tr.tl, s);
        e.count = c.tlN;
        e.sec = sec;
        c.penalty += sec;
        e.total = c.penalty;
        recs.add(e);
        return e;
    }

    private void post(Rec e) {
        r.ev.add(Events.JUDGE, e.k, recs.size() - 1, 0);
    }

    /** 新的比賽：全部清空。 */
    void reset(int n) {
        recs.clear();
        pits.clear();
        inLane = new Pit[n];
        first = new int[n];
        java.util.Arrays.fill(first, -1);
        limT = 0;
        off = new Off[n];
        for (int k = 0; k < n; k++) off[k] = new Off();
        jSet = false;
        r.world.yieldTo = new int[n];
        java.util.Arrays.fill(r.world.yieldTo, -1);
        r.world.bumps = this::bump;
        cumL = null;
    }

    // ================= 搶跑 =================
    private boolean jSet;
    private double jx, jz;

    /** 紅燈亮著的每一步：第一步記下停車的位置，之後離開超過 {@link Judge#jump} 公尺就是搶跑。 */
    void jumpStart(int k) {
        CarState p = r.car(k);
        if (!jSet) {
            jSet = true;
            jx = p.x;
            jz = p.z;
            return;
        }
        if (!p.penJump && JsMath.hypot(p.x - jx, p.z - jz) > lv().jump) {
            p.penJump = true;
            post(rec(k, R_JUMP, p.s, lv().pen));
        }
    }

    // ================= 碰撞：是誰往誰靠近 =================
    /**
     * 碰撞的每一步（{@link World.Bumps}）：push = 車 a 被推的方向（賽道橫向，左正）、va、vb = a、b 往對方靠近的速度。
     * 對方靠近得比較快就往「被推」那邊加分，自己比較快就扣分；分數約 0.75 秒減半，出界時看正負。
     */
    private void bump(int a, int b, double push, double va, double vb) {
        hit(a, b, push, vb - va);
        hit(b, a, -push, va - vb);
    }

    private void hit(int k, int o, double push, double dv) {
        if (k >= off.length) return;
        Off f = off[k];
        f.score += clamp(dv, -5, 5);
        f.hitT = r.simT;
        f.hitO = o;
        if (push != 0) f.hitSide = push > 0 ? 1 : -1;
    }

    // ================= 賽道界線 =================
    /** 一台車的出界狀態。 */
    private static final class Off {
        /** 四輪都在線外連續多久、已經成立（出界夠久，還沒回到線內滿 1 秒）、判過了、不追究。 */
        double t;
        boolean ep, dec, free;
        /** 回到線內多久、出去的位置與時間、哪一側。 */
        double on, s0, t0, side;
        /** 走過的距離、賽車線在同一段的長度、正常速度需要的時間。 */
        double dist, line, ref;
        /** 上一次記違規後過了多久、上半秒的車速、還在加速。 */
        double since, vRef, vT;
        boolean acc;
        /** 打滑或撞牆、前方有停住的車、在維修道開口處、這一次已經罰過時間、已經算過抄捷徑與超車。 */
        boolean slid, avoid, pit, pen, back;
        /** 出去的那一刻在前面的車（每台一個位元）、出去時是被哪一台推的（-1 = 沒有）。 */
        int ahead, pusher = -1;
        /** 碰撞歸責：分數（正 = 被撞）、時間、對方、被推往哪一側。 */
        double score, hitT = -99, hitSide;
        int hitO = -1;
        /** 要讓回位置的車（位元）、剩幾秒、在第幾彎。 */
        int give;
        double giveT, giveS;
        /** 玩家已經放慢讓了幾秒，對方卻一直跟在後面不超過去（4.0.0-alpha.118）；踩油門就歸零（alpha.119）。 */
        double giveOk;
        /** 這一圈（第幾圈）已經記了幾次出界。 */
        double capLap = -99;
        int capN;
        /** 剛從維修道出來，還沒回到賽道上。 */
        boolean fromPit;
        /** 上一步的進度（算賽車線長度用）。 */
        double p0;
    }

    private Off[] off = new Off[0];

    /** 四個輪子是不是全部在白線外：車身中心在線內時一定不是；其餘時候逐一求四個輪胎最外緣的賽道座標。 */
    boolean fourOut(CarState c) {
        TrackData tr = r.tr;
        double hw = tr.hwAt(c.s), sd = c.d > 0 ? 1 : -1;
        if (Math.abs(c.d) <= hw) return false;
        double fx = Math.sin(c.h), fz = Math.cos(c.h);
        for (int w = 0; w < 4; w++) {
            double l = (w & 1) == 0 ? WHEEL_L : -WHEEL_L, q = w < 2 ? WHEEL_W : -WHEEL_W;
            tr.trackPos(c.x + fx * l + fz * q, c.z + fz * l - fx * q, c.idx, wp);
            if (wp.d * sd <= tr.hwAt(wp.s) + lv().slack) return false;
        }
        return true;
    }

    private final TrackData.Pos wp = new TrackData.Pos();

    /** 現在四輪都在白線外（計時賽過線時用：剛跑完的與新的一圈都不算）。 */
    boolean offNow(int k) {
        return k < off.length && off[k].t > 0;
    }

    /** 測試用：這台車的出界狀態。 */
    public boolean outside(int k) {
        return offNow(k);
    }

    private double[] cumL;

    /** 賽車線從起跑線到位置 s 的長度。 */
    private double lineLen(double prog) {
        TrackData tr = r.tr;
        int n = tr.n;
        if (cumL == null || cumL.length != n + 1) {
            cumL = new double[n + 1];
            double[] L = r.world.line;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                cumL[i + 1] = cumL[i] + JsMath.hypot(tr.px[j] + tr.nx[j] * L[j] - tr.px[i] - tr.nx[i] * L[i], tr.pz[j] + tr.nz[j] * L[j] - tr.pz[i] - tr.nz[i] * L[i]);
            }
        }
        double laps = Math.floor(prog / tr.tl), f = (prog - laps * tr.tl) / tr.ds, fl = Math.floor(f);
        int i = Math.min(n - 1, (int) fl);
        return laps * cumL[n] + lerp(cumL[i], cumL[i + 1], f - fl);
    }

    // ================= 每一步、每台車移動之後 =================
    void afterMove(int k, double dt) {
        CarState c = r.car(k);
        // 維修道超速：進入維修道的那一刻
        boolean pin = c.inPit, man = c.me && r.core.pitMan;
        pitClock(k, c, dt);
        if (man) pitSpeed(k, c, dt);
        if (!man && pin && !c.pitWas && r.raceT > 0 && !r.form.on && !r.tut && c.ap == AP_NONE && c.v * 3.6 > lv().pit && !c.finished) {
            if (!r.tt) c.penPit++;
            Rec e = rec(k, R_PIT, c.s, r.tt ? 0 : lv().pen);
            e.val = c.v * 3.6;
            post(e);
        }
        c.pitWas = pin;
        Off f = off[k];
        f.score *= Math.exp(-dt * 0.92);
        if (r.raceT <= 0 || r.form.on || r.tut || c.finished || r.world.sc.out(k) || r.phase == Race.PH_RESULTS) {
            clear(c, f);
            return;
        }
        giveStep(k, f, dt);
        if (tightAt(c.s)) { // 極小半徑的髮夾彎：不判
            clear(c, f);
            return;
        }
        int pz = pitZone(c);
        if (pz == 2) { // 在維修道裡
            clear(c, f);
            f.fromPit = true;
            return;
        }
        boolean out = fourOut(c);
        if (!out && Math.abs(c.d) <= r.tr.hwAt(c.s)) f.fromPit = false;
        if (out && pz == 1 && f.fromPit) { // 出站的車走出口的開口回到賽道
            clear(c, f);
            f.fromPit = true;
            return;
        }
        if (!out && !f.ep) {
            f.t = 0;
            return;
        }
        if (out && f.t == 0 && !f.ep) begin(k, c, f);
        track(k, c, f, dt);
        if (pz == 1 && out) f.pit = true;
        if (out) {
            f.t += dt;
            f.on = 0;
            f.back = false;
        } else f.on += dt;
        if (!f.ep) {
            if (f.t < lv().min || Math.abs(c.v) < TL_MINV) return;
            f.ep = true;
            c.tlOff = true;
            f.since = 0;
        }
        if (r.tt) {
            stepTT(k, c, f, out);
            return;
        }
        // 判定：回到線內、或在外面 1.5 秒；看起來是失控或撞牆的多等一下，看損失多少時間
        if (!f.dec && (!out || f.t >= (f.slid ? 4 : 1.5))) decide(k, c, f);
        f.since += dt;
        if (out && f.dec && f.acc && f.since >= TL_LONG && f.t >= TL_LONG) count(k, c, f, R_LONG);
        if (!out && !f.back) {
            f.back = true;
            returned(k, c, f);
        }
        if (out && f.t > TL_LONG && !f.back) passed(k, c, f); // 一直不回來：超過的車也要讓
        if (!out && f.on >= TL_REARM) clear(c, f);
    }

    private static void clear(CarState c, Off f) {
        f.t = 0;
        f.ep = f.dec = f.free = f.slid = f.avoid = f.pit = f.pen = f.back = f.acc = f.fromPit = false;
        f.on = 0;
        f.ahead = 0;
        f.pusher = -1;
        c.tlOff = false;
    }

    /** 第一個四輪都在外面的瞬間：記下當時的情況。 */
    private void begin(int k, CarState c, Off f) {
        f.s0 = c.s;
        f.t0 = r.raceT;
        f.side = c.d > 0 ? 1 : -1;
        f.dist = f.line = f.ref = 0;
        f.vRef = Math.abs(c.v);
        f.vT = 0;
        f.p0 = r.timing.progress(c);
        f.pusher = r.simT - f.hitT <= PUSH_T && f.score > 0.05 && f.hitSide * f.side >= 0 ? f.hitO : -1;
        f.ahead = 0;
        double v = Math.abs(c.v);
        for (int q = 0; q < r.n; q++) {
            CarState o = r.car(q);
            if (q == k || o.finished) continue;
            double g = r.timing.progress(o) - f.p0;
            if (g > 0 && g < 80) f.ahead |= 1 << q;
            // 閃避：前方不遠、大致在自己的路線上，有停住或打滑（橫在路上）的車
            if (g > -4 && g < Math.max(40, v * 1.4) && Math.abs(o.y - c.y) < 2.5 && Math.abs(o.d - r.world.line[Math.max(0, Math.min(r.tr.n - 1, o.idx))]) < 7
                    && v > 15 && (o.v < v * 0.35 || Math.abs(wrapPi(o.h - r.tr.at(o.s, 0, q1).h)) > 0.7)) f.avoid = true;
        }
    }

    private final TrackData.At q1 = new TrackData.At();

    /** 出界期間每一步累計：走過的距離、賽車線長度、正常需要的時間、有沒有失控、還在不在加速。 */
    private void track(int k, CarState c, Off f, double dt) {
        double p = r.timing.progress(c), v = Math.abs(c.v), dp = p - f.p0;
        if (Math.abs(dp) > r.tr.tl / 2) dp = 0; // 倒退過線之類，不計
        else f.line += lineLen(p) - lineLen(f.p0);
        f.p0 = p;
        f.dist += v * dt;
        double[] P = r.world.prof.length > c.ti && c.ti >= 0 ? r.world.profOf(k) : null;
        if (P != null) f.ref += dp / Math.max(8, P[Math.max(0, Math.min(P.length - 1, c.idx))] * 0.97);
        if (c.slide > 0.15 || !Double.isNaN(c.wallT) && c.simT - c.wallT < 0.2 || Math.abs(r.world.fx(k, 1)) > 0.2
                || Math.abs(wrapPi(c.h - r.tr.at(c.s, c.d, q1).h)) > 0.6) f.slid = true;
        if ((f.vT += dt) >= 0.5) {
            f.acc = v > f.vRef + 0.3;
            f.vRef = v;
            f.vT = 0;
        }
    }

    /** 已經損失幾秒（跟同一段正常跑的時間比）。 */
    private double lost(Off f) {
        return r.raceT - f.t0 - f.ref;
    }

    private void decide(int k, CarState c, Off f) {
        f.dec = true;
        int why = f.pusher >= 0 ? F_PUSH : f.avoid ? F_AVOID : f.slid && lost(f) >= lv().loss ? F_SPIN : 0;
        if (why != 0) {
            f.free = true;
            f.since = 0;
            Rec e = rec(k, R_FREE, f.s0, 0);
            e.why = why;
            if (why == F_PUSH) e.other = f.pusher;
            post(e);
            return;
        }
        if (f.pit && f.t < TL_LONG && f.line - f.dist < 5) return; // 維修道開口：沒有占到便宜就不算
        if (f.capLap != c.laps) {
            f.capLap = c.laps;
            f.capN = 0;
        }
        if (f.capN >= lv().lap) return;
        f.capN++;
        count(k, c, f, R_LIMIT);
    }

    /** 記一次界線違規：前 {@link Judge#free} 次警告（最後一次黑白旗），之後每次罰秒。 */
    private void count(int k, CarState c, Off f, int type) {
        c.tlN++;
        f.since = 0;
        double pen = c.tlN > lv().free ? lv().pen : 0;
        if (pen > 0) {
            c.tlPen++;
            f.pen = true;
        }
        post(rec(k, type, type == R_LONG ? c.s : f.s0, pen));
    }

    /** 剛回到線內：抄捷徑、界線外超車。 */
    private void returned(int k, CarState c, Off f) {
        double saved = f.line - f.dist;
        if (saved > lv().cut && !f.free && !f.pen) {
            f.pen = true;
            c.tlPen++;
            Rec e = rec(k, R_CUT, f.s0, lv().pen);
            e.val = saved;
            post(e);
        }
        passed(k, c, f);
    }

    /** 出去時在前面、現在被超過的車：請他讓回去（對方在維修道、已完賽、自己也出界或慢下來的不算；被那台車推出去的不用讓）。 */
    private void passed(int k, CarState c, Off f) {
        double p = r.timing.progress(c);
        int m = 0;
        for (int q = 0; q < r.n; q++) {
            if ((f.ahead & 1 << q) == 0 || q == f.pusher) continue;
            CarState o = r.car(q);
            if (o.finished || o.inPit || r.world.sc.out(q) || off[q].ep || o.v < Math.max(12, c.v * 0.4)) continue;
            if (p > r.timing.progress(o)) m |= 1 << q;
        }
        f.ahead &= ~m;
        if (m == 0) return;
        boolean first = f.give == 0;
        f.give |= m;
        if (!first) return;
        f.giveT = lv().give;
        f.giveOk = 0;
        f.giveS = f.s0;
        r.ev.add(Events.GIVE_ASK, k, firstOf(f.give), Integer.bitCount(f.give));
    }

    private static int firstOf(int m) {
        return m == 0 ? -1 : Integer.numberOfTrailingZeros(m);
    }

    /** 等他把位置讓回去；{@link Judge#give} 秒內沒有讓就罰秒。對方進站、完賽或停下來就不用讓了。 */
    private void giveStep(int k, Off f, double dt) {
        if (f.give == 0) {
            r.world.yieldTo[k] = -1;
            return;
        }
        CarState c = r.car(k);
        double p = r.timing.progress(c);
        boolean gave = false, near = false;
        for (int q = 0; q < r.n; q++) {
            if ((f.give & 1 << q) == 0) continue;
            CarState o = r.car(q);
            if (r.timing.progress(o) > p) {
                f.give &= ~(1 << q);
                gave = true;
            } else if (o.finished || o.inPit || o.v < 8) f.give &= ~(1 << q);
            else if (p - r.timing.progress(o) < GIVE_NEAR) near = true;
        }
        r.world.yieldTo[k] = c.me ? -1 : firstOf(f.give);
        if (f.give == 0) {
            r.ev.add(Events.GIVE_OK, k, gave ? 1 : 0, 0);
            return;
        }
        if (c.uThr >= 0.2) f.giveOk = 0; // 踩了油門就重新算；一直鬆著、只是進了慢彎或對方落後一點，就先停著不算
        else if (c.me && near && slow(k, c) && (f.giveOk += dt) >= GIVE_OK) {
            f.give = 0;
            r.ev.add(Events.GIVE_OK, k, 2, 0);
            return;
        }
        if ((f.giveT -= dt) <= 0) giveFail(k, f);
    }

    /** 比這裡正常的車速慢 25% 以上。 */
    private boolean slow(int k, CarState c) {
        if (c.ti < 0 || r.world.prof.length <= c.ti) return false;
        double[] P = r.world.profOf(k);
        return c.v < 0.75 * P[Math.max(0, Math.min(P.length - 1, c.idx))];
    }

    /** 安全車期間超車，沒有把位置還給 o。 */
    void scPass(int k, int o) {
        Rec e = rec(k, R_SC, r.car(k).s, lv().pen);
        e.other = o;
        post(e);
    }

    private void giveFail(int k, Off f) {
        Rec e = rec(k, R_GIVE, f.giveS, lv().pen);
        e.other = firstOf(f.give);
        f.give = 0;
        r.world.yieldTo[k] = -1;
        post(e);
    }

    /** 測試用（截圖）：直接記一筆；type = 9 是「請把位置還給 o」。 */
    public void test(int k, int type, int o) {
        CarState c = r.car(k);
        if (type == 9) {
            off[k].give = 1 << o;
            off[k].giveT = lv().give;
            off[k].giveOk = 0;
            off[k].giveS = c.s;
            r.ev.add(Events.GIVE_ASK, k, o, 1);
            return;
        }
        if (type == R_LIMIT) {
            count(k, c, off[k], R_LIMIT);
            return;
        }
        Rec e = rec(k, type, c.s, type == R_FREE || type == R_TT ? 0 : lv().pen);
        e.other = o;
        e.why = F_PUSH;
        e.val = 22.6;
        post(e);
    }

    /** 還剩幾秒要讓回位置（沒有是 0）與要讓給哪一台（HUD 用）。 */
    public double giveLeft(int k) {
        return k >= 0 && k < off.length && off[k].give != 0 ? Math.max(0, off[k].giveT) : 0;
    }

    public int giveTo(int k) {
        return k >= 0 && k < off.length ? firstOf(off[k].give) : -1;
    }

    /** 衝線的那一刻（算完賽時間之前）：還欠著的位置直接罰。 */
    void finish(int k) {
        if (k < off.length && off[k].give != 0) giveFail(k, off[k]);
        if (k == r.pk && r.pitDue()) post(rec(k, R_STOP, r.car(k).s, STOP_PEN * (r.mustPit - r.stops)));
    }

    /** 計時賽：這一圈不計（不套用免罰）；一直到過線都還在外面的話，新的一圈也不計（{@link Timing}）。 */
    private void stepTT(int k, CarState c, Off f, boolean out) {
        if (c.laps >= 0 && c.lapValid) {
            boolean ex = f.pit && f.t < TL_LONG && f.line - f.dist < 5; // 維修道開口處，還沒占到便宜
            if (!ex) {
                c.lapValid = false;
                c.tlN++;
                post(rec(k, R_TT, f.s0, 0));
            }
        }
        if (!out && f.on >= TL_REARM) clear(c, f);
    }

    /** 計時賽：過線時還在界線外，新的一圈一開始就不計。 */
    void lapStartsOff(int k) {
        CarState c = r.car(k);
        c.lapValid = false;
        c.tlN++;
        Rec e = rec(k, R_TT, c.s, 0);
        e.val = 1;
        post(e);
    }

    /** 2 = 在維修道裡（牆的維修道那一側）、1 = 維修區那一側的入口或出口開口（牆兩端與前後 30 公尺）、0 = 其他。 */
    private int pitZone(CarState c) {
        TrackData tr = r.tr;
        if (!tr.hasPit || c.d * tr.pitSide <= 0) return 0;
        if (c.inPit) return 2;
        double rr = tr.pitRel(c.s);
        if (rr >= tr.pitT && rr <= tr.pitLen - tr.pitT) return c.pside == 1 ? 2 : 0;
        return rr < tr.pitLen + Math.max(30, tr.pitTapOut) || rr > tr.tl - Math.max(30, tr.pitTapIn) ? 1 : 0;
    }

    private boolean[] tight = new boolean[0];
    private double[] tightKs;

    /** s 是否在不判賽道界線的髮夾彎範圍內（每條賽道算一次：曲率 ks 換了就重算）。 */
    private boolean tightAt(double s) {
        double[] ks = r.world.ks;
        TrackData tr = r.tr;
        int n = tr.n;
        if (ks != tightKs || tight.length != n) {
            tightKs = ks;
            tight = new boolean[n];
            int w = (int) Math.ceil(TL_TIGHT_W / tr.ds);
            for (int i = 0; i < n && i < ks.length; i++) {
                if (Math.abs(ks[i]) * TL_TIGHT_R <= 1) continue;
                for (int j = -w; j <= w; j++) tight[((i + j) % n + n) % n] = true;
            }
        }
        if (n == 0) return false;
        int i = (int) Math.floor(tr.wrapS(s) / tr.ds) % n;
        return tight[i];
    }

    // ================= 自動進站（原 js/physics.js autoPitCheck） =================
    /**
     * 整台車真的在維修道內（過了牆的起點、在牆的維修道那一側、車的內側離牆線 1 公尺以上）才接手；被取消過的車要離開維修區才會再接手。
     */
    void autoPitCheck(int k, boolean live, double dt) {
        CarState c = r.car(k);
        TrackData tr = r.tr;
        if (!live || !r.autoPit || !tr.hasPit || r.tut) return;
        double rr = tr.pitRel(c.s), dd = c.d * tr.pitSide, TL = tr.tl;
        if (c.apBlock && (rr > tr.pitLen + 10 && rr < TL - 60)) c.apBlock = false;
        if (c.ap == AP_NONE) {
            if (!c.apBlock && c.pside == 1 && rr >= tr.pitT && rr < tr.pitT + 60 && dd - 1 > tr.pitPW && c.v > 2 && r.raceT > 0) {
                c.ap = AP_IN;
                c.apIn = dd;
                c.apR0 = rr;
                c.pitDone = false;
                c.apT0 = r.raceT;
                c.apArm = false;
                c.apHold = 0;
                r.ev.add(Events.AP_START, k, 0, 0);
            }
            return;
        }
        // 取消：用力踩油門（> 85%）或轉向（> 60%）0.25 秒，車停進維修位之前。接手時已經在按的輸入（彎道入口的轉向）要先放開、或 1 秒後才算
        if (c.ap == AP_IN && !c.pitDone && !pos(c.pitT)) {
            boolean want = c.apUserThr > 0.85 || Math.abs(c.apUserSteer) > 0.6;
            if (!want) c.apArm = true;
            c.apHold = want && (c.apArm || r.raceT - c.apT0 > 1) ? (Double.isNaN(c.apHold) ? 0 : c.apHold) + dt : 0;
            if (c.apHold > 0.25) {
                c.ap = AP_NONE;
                c.apBlock = true;
                r.ev.add(Events.AP_CANCEL, k, 0, 0);
                return;
            }
        }
        if (c.ap == AP_IN && c.pitDone) c.ap = AP_OUT;
        if (c.ap == AP_OUT && rr > tr.pitLen - tr.pitT * 0.35 && dd < tr.hwAt(c.s) - 1) {
            c.ap = AP_NONE;
            r.ev.add(Events.AP_DONE, k, 0, 0);
        }
        if (rr > tr.pitLen + 40 && rr < TL - 40) c.ap = AP_NONE; // 保險：出了維修區一定交還
    }

    private static double sm(double x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** 自動進站的路線：離維修道入口 rr 公尺處的橫向位置（往維修道那一側為正）。 */
    private double autoPitPath(CarState c, double rr) {
        TrackData tr = r.tr;
        double fast = (r.pitL0 + r.pitL1) / 2, rb = tr.pitRel(c.boxS), mid = r.pitMid;
        if (rr < tr.pitT) return lerp(c.apIn, fast, sm((rr - c.apR0) / Math.max(8, tr.pitT - c.apR0)));
        if (c.ap == AP_IN) {
            if (rr < rb - 28) return fast;
            return lerp(fast, mid, sm((rr - (rb - 28)) / 22));
        }
        if (rr < rb) return mid;
        if (rr < rb + 24) return lerp(mid, fast, sm((rr - rb) / 24));
        if (rr < tr.pitLen - tr.pitT) return fast;
        return lerp(fast, tr.hwAt(c.s) - 2.5, sm((rr - (tr.pitLen - tr.pitT)) / tr.pitT));
    }

    /** 車隊開車：入口前煞到 80 km/h，停在自己的維修位，出口加速；轉向用純追蹤。結果寫進 uThr、uBrk 與 steer。 */
    void autoPitDrive(int k) {
        CarState c = r.car(k);
        TrackData tr = r.tr;
        double rr = tr.pitRel(c.s), v = c.v, rb = tr.pitRel(c.boxS), g = r.world.skyK(k); // g：變天的比賽路面多滑，滑的時候早一點、用力一點煞
        double vt = rr < tr.pitT ? Math.sqrt(22.2 * 22.2 + 2 * 11 * Math.max(0, tr.pitT - rr)) : 21.5;
        if (c.ap == AP_IN) {
            vt = Math.min(vt, Math.sqrt(2 * 4.5 * g * Math.max(0, rb - rr)));
            if (rb - rr < 1.2) vt = 0;
        } else if (rr > tr.pitLen - tr.pitT) vt = 40;
        if (c.ap == AP_IN && pos(c.pitT)) vt = 0;
        else vt = Math.min(vt, r.world.pitFollow(c)); // 維修道裡前面有車：跟著，不要撞上去
        double e = vt - v;
        double thr = e > 0.3 ? clamp(e * 0.35, 0.15, 1) : 0, brk = e < -0.3 ? clamp(-e * 0.22 / (g * g), 0.1, 1) : 0;
        if (vt == 0) { // 停住時不踩煞車，坡道駐車會讓車停住（3.3.1 起玩家的車按煞車本來就不會倒車）
            thr = 0;
            brk = v > 0.7 ? Math.max(brk, 0.6) : 0;
        }
        double Ld = clamp(Math.abs(v) * 0.7, 5, 16);
        tr.at(tr.pitA + rr + Ld, tr.pitSide * autoPitPath(c, rr + Ld), q);
        double a = wrapPi(Math.atan2(q.x - c.x, q.z - c.z) - c.h);
        double kap = 2 * Math.sin(a) / Ld, steerMax = 0.34 * c.steerA / (1 + Math.abs(v) / 24);
        c.steer = clamp(Math.atan(kap * Phy.WB) / steerMax, -1, 1);
        c.uThr = thr;
        c.uBrk = brk;
    }
}
