package com.grid2026.phys.race;

import com.grid2026.phys.car.CarState;
import com.grid2026.phys.car.Phy;
import com.grid2026.phys.track.TrackData;

import static com.grid2026.phys.util.JsMath.clamp;
import static com.grid2026.phys.util.JsMath.lerp;
import static com.grid2026.phys.util.JsMath.wrapPi;

/**
 * 判罰與規則：搶跑、賽道界線、維修道超速，以及進站換胎的流程（自動進站：車真的開進維修道後由車隊開到維修位、換胎、開出去）。
 *
 * <ul>
 *   <li>搶跑：紅燈亮著時玩家的車速超過 2 m/s，罰 5 秒（原 js/main.js simStep）。</li>
 *   <li>賽道界線：車身完全越過白線（車中心離白線超過 {@link #TL_OUT} 公尺、時速超過約 30 km/h），回到線內 1 秒後才算下一次。
 *       正賽第 1、2 次警告，第 3 次黑白旗，第 4 次起每次罰 5 秒；計時賽則這一圈不算成績。維修區那一側的維修道路段不算。
 *       半徑小於 {@link #TL_TIGHT_R} 公尺的髮夾彎前後 {@link #TL_TIGHT_W} 公尺不判（車的最小迴轉半徑約 12–15 公尺，
 *       摩納哥 Fairmont 髮夾彎中心線半徑 11.8 公尺、內側 7 公尺，車身不可能完全留在白線內；目前只有這一個彎）。</li>
 *   <li>維修道超速：開進維修道（過了維修牆起點）那一刻的車速超過 {@link #PIT_TOL} m/s（約 85 km/h），正賽罰 5 秒，計時賽警告；
 *       自動進站由車隊控制速度，不會被罰。維修道內的 80 km/h 限速器本身在車輛物理（CarCore）。</li>
 *   <li>自動進站（原 js/physics.js autoPitCheck／autoPitDrive，逐行移植）：只有整台車都進了維修道才接手；油門 85% 以上或轉向 60% 以上
 *       持續 0.25 秒可取消；換胎在車輛物理裡（停在自己的維修位 2.2 秒）。</li>
 * </ul>
 */
public final class Rules {
    public static final double JUMP_V = 2, JUMP_PEN = 5;
    public static final double TL_OUT = 1.0, TL_BACK = 0.5, TL_REARM = 1.0, TL_MINV = 8, TL_PEN = 5;
    /** 不判賽道界線的髮夾彎：中心線半徑（公尺）與前後範圍（公尺）。 */
    public static final double TL_TIGHT_R = 15, TL_TIGHT_W = 30;
    public static final double PIT_LIMIT = 22.2, PIT_TOL = 23.6, PIT_PEN = 5;
    /** 自動進站狀態（CarState.ap）。 */
    public static final int AP_NONE = 0, AP_IN = 1, AP_OUT = 2;

    private final Race r;
    private final TrackData.At q = new TrackData.At();

    Rules(Race race) {
        this.r = race;
    }

    /** 一個可能是 NaN（JS 的 undefined）的數 &gt; 0（TeaVM 會把 x &gt; 0 寫成 !(x &lt;= 0)，NaN 時結果相反，所以先排除 NaN）。 */
    static boolean pos(double x) {
        return !Double.isNaN(x) && x > 0;
    }

    // ================= 搶跑 =================
    void jumpStart(int k) {
        CarState p = r.car(k);
        if (p.v > JUMP_V && !p.penJump) {
            p.penJump = true;
            p.penalty += JUMP_PEN;
            r.ev.add(Events.JUMP_START, k, JUMP_PEN, 0);
        }
    }

    // ================= 賽道界線、維修道超速（每一步、每台車移動之後） =================
    void afterMove(int k, double dt) {
        CarState c = r.car(k);
        TrackData tr = r.tr;
        // 維修道超速：進入維修道的那一刻
        boolean pin = c.inPit;
        if (pin && !c.pitWas && r.raceT > 0 && !r.form.on && !r.tut && c.ap == AP_NONE && c.v > PIT_TOL && !c.finished) {
            double pen = r.tt ? 0 : PIT_PEN;
            if (pen > 0) {
                c.penPit++;
                c.penalty += pen;
            }
            if (c.me) r.ev.add(Events.PIT_SPEED, k, c.v * 3.6, pen);
        }
        c.pitWas = pin;
        // 賽道界線
        if (r.raceT <= 0 || r.form.on || r.tut || c.finished || r.phase == Race.PH_RESULTS) return;
        if (r.tt && c.laps < 0) return; // 計時賽的出站圈不計時
        if (tightAt(c.s)) return;
        double hw = tr.hwAt(c.s), ad = Math.abs(c.d);
        boolean pitSide = tr.hasPit && c.d * tr.pitSide > 0 && tr.pitRel(c.s) < tr.pitLen + 30;
        if (c.tlOff) {
            if (ad <= hw + TL_BACK) {
                c.tlOnT += dt;
                if (c.tlOnT >= TL_REARM) c.tlOff = false;
            } else c.tlOnT = 0;
            return;
        }
        if (pitSide || pin || ad <= hw + TL_OUT || Math.abs(c.v) < TL_MINV) return;
        c.tlOff = true;
        c.tlOnT = 0;
        if (r.tt) {
            if (c.lapValid) {
                c.lapValid = false;
                c.tlN++;
                if (c.me) r.ev.add(Events.TRACK_LIMITS, k, c.tlN, 3);
            }
            return;
        }
        c.tlN++;
        int kind = c.tlN < 3 ? 0 : c.tlN == 3 ? 1 : 2;
        if (kind == 2) {
            c.tlPen++;
            c.penalty += TL_PEN;
        }
        if (c.me) r.ev.add(Events.TRACK_LIMITS, k, c.tlN, kind);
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
        if (c.ap == AP_OUT && rr > tr.pitLen - tr.pitT * 0.35 && dd < r.hw - 1) {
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
        return lerp(fast, r.hw - 2.5, sm((rr - (tr.pitLen - tr.pitT)) / tr.pitT));
    }

    /** 車隊開車：入口前煞到 80 km/h，停在自己的維修位，出口加速；轉向用純追蹤。結果寫進 uThr、uBrk 與 steer。 */
    void autoPitDrive(int k) {
        CarState c = r.car(k);
        TrackData tr = r.tr;
        double rr = tr.pitRel(c.s), v = c.v, rb = tr.pitRel(c.boxS);
        double vt = rr < tr.pitT ? Math.sqrt(22.2 * 22.2 + 2 * 11 * Math.max(0, tr.pitT - rr)) : 21.5;
        if (c.ap == AP_IN) {
            vt = Math.min(vt, Math.sqrt(2 * 4.5 * Math.max(0, rb - rr)));
            if (rb - rr < 1.2) vt = 0;
        } else if (rr > tr.pitLen - tr.pitT) vt = 40;
        if (c.ap == AP_IN && pos(c.pitT)) vt = 0;
        double e = vt - v;
        double thr = e > 0.3 ? clamp(e * 0.35, 0.15, 1) : 0, brk = e < -0.3 ? clamp(-e * 0.22, 0.1, 1) : 0;
        if (vt == 0) { // 停住時不踩煞車（踩著會變倒車），坡道駐車會讓車停住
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
