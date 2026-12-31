package com.grid2026.race;

import com.grid2026.ai.World;
import com.grid2026.car.CarState;
import com.grid2026.track.TrackData;
import com.grid2026.util.JsMath;
import com.grid2026.util.Rng;

import static com.grid2026.util.JsMath.wrapPi;

/**
 * 暖胎圈的流程（原 js/formation.js 的 formStart／formEnd／formStep／formPlayerRules／formCreep，逐行移植；
 * 電腦車跟車、停格、電腦帶跑在 {@link World}）。
 *
 * <p>每台車依發車順序離開格子，跟著前車以一般圈速約 55% 繞一圈、不可超車；回到起跑直道後移到自己的縱列、停進自己的格子。
 * 全部停好 2.5 秒後暖胎圈結束（一切歸零，車放回格子正中央），紅燈接手。玩家可以自己開（停不進格子時有提示、可按住煞車倒車對正、
 * 30 秒後交給電腦停車）、或交給電腦帶跑（點畫面接手）。自己開時在路上停太久（15 秒；還在發車格上 30 秒）會先倒數 5 秒，
 * 再暫時交給電腦帶跑，踩油門、煞車、轉向或點畫面就能接手（3.3.1）。
 */
public final class Formation {
    public static final double FORM_PARK_S = 2.0, FORM_PARK_D = 1.8, FORM_STOP_V = 1.5, FORM_CREEP = 40;
    public static final int MODE_SKIP = 0, MODE_SELF = 1, MODE_AUTO = 2;
    /** 停不進格子時的提示（{@link #cue}）。 */
    public static final int CUE_NONE = 0, CUE_BACK = 1, CUE_SIDE = 2, CUE_FWD = 3;
    /** 發車格框（原 js/formation.js GBOX）：中心線兩側、車頭前、車尾後的範圍。 */
    static final double GBOX_HW = 1.4, GBOX_F = 3.0, GBOX_B = 3.4;

    private final Race r;
    private final TrackData.At at = new TrackData.At();

    public boolean on;
    public int mode;
    public double t, allT = -1, parkT = -1, stallT, stuckT, otT;
    public boolean otWarn;
    public int wrong = -1, cue;
    /**
     * 3.3.1：畫面這一側每格寫入——玩家正在向後看、打開設定或選單（暫停時物理本來就停住）。這時「停太久」不累計。
     */
    public boolean uiHold;
    /** 停太久交給電腦帶跑的秒數：路上 15 秒；還在發車格上 30 秒（前車出發後才開始算）；最後 5 秒倒數。 */
    public static final double STALL_ROAD = 15, STALL_GRID = 30, STALL_WARN = 5;
    /** 這一次停車要等多久（{@link #STALL_ROAD} 或 {@link #STALL_GRID}）。 */
    public double stallLim = STALL_ROAD;

    Formation(Race race) {
        this.r = race;
    }

    private double rem(CarState c) {
        return c.fTarget - r.timing.progress(c);
    }

    /** 比賽開始時（formStart）：正賽、非教學、沒選「跳過」才有暖胎圈。 */
    void start(int formMode) {
        on = r.modeRace && !r.tut && formMode != MODE_SKIP;
        mode = formMode;
        t = 0;
        allT = -1;
        parkT = -1;
        stallT = 0;
        stallLim = STALL_ROAD;
        stuckT = 0;
        otWarn = false;
        otT = 0;
        wrong = -1;
        cue = CUE_NONE;
        CarState p = r.player();
        if (p != null) {
            p.fa = 0;
            p.fParked = false;
            p.gOn = false;
            p.bT = on ? 110 : 300;
        }
        if (!on) return;
        int pole = 0;
        for (int k = 0; k < r.n; k++) if (r.car(k).gp == 0) {
            pole = k;
            break;
        }
        r.world.formInit(r.car(pole).ti);
        for (int k = 0; k < r.n; k++) {
            CarState c = r.car(k);
            double fp0 = r.timing.progress(c);
            c.fTarget = fp0 + r.tl();
            c.fS = c.s;
            c.fLaps0 = c.laps;
            c.fParked = false;
            c.gOn = false;
            c.fStuck = 0;
            c.fGo = 1 + c.gp * 0.3;
            c.wvPh = r.raceRnd() * 6.283;
            c.wvA = 0;
        }
        // 輪胎離開電熱毯一段時間、煞車是冷的：都在暖胎圈上升溫
        if (p != null && p.tyComp >= 0) p.tyT0 = p.tyT1 = p.tyT2 = p.tyT3 = 62;
        if (p != null) p.fa = mode == MODE_AUTO ? 1 : 0;
        r.ev.add(Events.FORM_START, r.pk, mode == MODE_AUTO ? 1 : 0, 0);
    }

    /** 全部停好：暖胎圈結束，什麼都不保留，車放回格子正中央，紅燈接手（formEnd）。 */
    void end() {
        on = false;
        for (int k = 0; k < r.n; k++) {
            CarState c = r.car(k);
            c.laps = c.fLaps0;
            c.s = c.fS;
            c.d = c.col;
            r.tr.at(c.s, c.d, at);
            c.x = at.x;
            c.z = at.z;
            c.h = at.h;
            c.idx = at.i;
            c.v = 0;
            c.yaw = 0;
            c.dv = 0;
            c.dvel = 0;
            c.lane = 0;
            c.laneT = 0;
            c.dT = c.col;
            c.phT = 0;
            Timing.resetCar(c);
            c.finished = false;
            c.otAvail = false;
            c.otBonus = 0;
            c.otActive = false;
            c.xmode = false;
            c.aero = 0;
            c.fParked = false;
            c.gOn = false;
            c.fa = 0;
            r.core.rideHeight(c, 0);
        }
        CarState p = r.player();
        p.steer = 0;
        p.gear = 1;
        r.core.locate(p);
        r.timing.reset(r.n);
        r.lightsT = 0;
        r.lightsOn = 0;
        r.goT = 1 + r.raceRnd() * 1.5;
        r.ev.add(Events.FORM_END);
    }

    /** 暖胎圈的一步（formStep）：碰撞、玩家、電腦車、碰撞處理，然後玩家的規則；全部停好 2.5 秒後結束。 */
    void step(double h) {
        t += h;
        r.worldStep(h, true, true);
        playerRules(h);
        boolean all = true;
        for (int k = 0; k < r.n; k++) if (!r.car(k).fParked) {
            all = false;
            break;
        }
        if (all) {
            if (allT < 0) allT = 0;
            allT += h;
            if (allT > 2.5) end();
        } else allT = -1;
    }

    /** 玩家的車由電腦扶著（停好、正被移進格內、或按住煞車倒車對正）：回傳 true = 這一步不用再處理（formPlayerHold）。 */
    boolean playerHold(int k, double dt) {
        if (r.world.formPlayerHold(k, dt)) return true;
        return creep(r.car(k), dt);
    }

    /**
     * 停過頭（或停在格子旁邊）按住煞車：不倒車，改由電腦以 1.6 m/s 沿直線退回、移到格子的線上，停在格內；放開就停（formCreep）。
     */
    private boolean creep(CarState c, double dt) {
        if (c.fa != 0 || Math.abs(c.v) > 0.6) return false;
        double rem = rem(c), dd = c.d - c.col;
        if (!((rem < -FORM_PARK_S && rem > -FORM_CREEP) || (Math.abs(rem) < FORM_PARK_S && Math.abs(dd) >= FORM_PARK_D))) return false;
        if (Math.max(c.brkK, c.brkT) < 0.3 || Math.max(c.thrRamp, c.thrT) > 0.1) return false;
        double p = r.timing.progress(c), l = JsMath.hypot(rem, dd), kk = Math.min(1, 1.6 * dt / Math.max(1e-6, l));
        r.world.formPlace(c, p + rem * kk, c.d - dd * kk, false);
        double dh = wrapPi(r.tr.at(c.s, c.d, at).h - c.h);
        c.h += dh * Math.min(1, dt * 3);
        c.v = 0;
        c.dvel = 0;
        c.yaw = 0;
        c.steer = 0;
        c.gear = 1;
        c.rpm = 4000;
        r.world.formCool(c, dt);
        return true;
    }

    /** 車子停在哪一格的格框內（任何一格），-1 = 都不是。 */
    private int slotAt(CarState c) {
        double base = r.gridLine, TL = r.tl();
        for (int k = 0; k < r.n; k++) {
            double ss = base - 15 - k * Race.GRID_GAP, sd = (k % 2 != 0 ? -1 : 1) * Math.min(3, r.hw - 2);
            double ds = c.s - r.tr.wrapS(ss);
            ds -= TL * jsRound(ds / TL);
            if (ds > -GBOX_B - 0.6 && ds < GBOX_F + 0.6 && Math.abs(c.d - sd) < GBOX_HW) return k;
        }
        return -1;
    }

    private static double jsRound(double x) {
        return Math.floor(x + 0.5);
    }

    /** 玩家的規則（formPlayerRules）：停妥、回到直道、停錯格、停太久、不可超車；電腦帶跑時停不進格就直接移進去。 */
    private void playerRules(double h) {
        CarState c = r.player();
        int k = r.pk;
        wrong = -1;
        cue = CUE_NONE;
        if (c.fParked || c.gOn) {
            otWarn = false;
            return;
        }
        double rem = rem(c), dd = c.d - c.col;
        boolean stopped = Math.abs(c.v) < FORM_STOP_V;
        // 在自己的格內、正在停下：停妥並對正（格框變綠）
        if (Math.abs(rem) < FORM_PARK_S && Math.abs(dd) < FORM_PARK_D && stopped) {
            r.world.formGlideTo(c, 1.5, c.fTarget, c.col);
            r.ev.add(Events.FORM_PARKED, k, c.fa != 0 ? 1 : 0, 0);
            otWarn = false;
            return;
        }
        // 回到起跑直道：30 秒內停進格子，否則交給電腦
        if (rem < World.FORM_APP + 80 || rem < 0) {
            if (parkT < 0) {
                parkT = 0;
                if (c.fa == 0) r.ev.add(Events.FORM_APPROACH, k, 0, 0);
            }
            parkT += h;
        }
        if (c.fa == 0) {
            if (parkT >= 0 && Math.abs(c.v) < 0.8) {
                int s = slotAt(c);
                if (s >= 0 && s != c.gp) wrong = s;
                else if (rem < -FORM_PARK_S && rem > -FORM_CREEP) cue = CUE_BACK;
                else if (Math.abs(rem) < FORM_PARK_S) cue = CUE_SIDE;
                else if (rem > 0 && rem < 20) cue = CUE_FWD;
            }
            if (parkT > 30) {
                c.fa = 2;
                r.ev.add(Events.FORM_AUTO_PARK, k, 0, 0);
            }
            // 在路上停太久：電腦帶跑（後面的車不能一直等）。3.3.1：正在按油門／煞車／轉向就重新計算；
            // 向後看、打開設定或選單、還在發車格上而前車還沒出發時不累計；最後 5 秒畫面上倒數（踩油門或轉向取消）
            if (parkT < 0 && Math.abs(c.v) < 1) {
                boolean grid = onGrid(c);
                stallLim = grid ? STALL_GRID : STALL_ROAD;
                if (busy(c)) stallT = 0;
                else if (!uiHold && !(grid && aheadWaiting(c))) {
                    stallT += h;
                    if (stallT > stallLim) {
                        c.fa = 1;
                        stallT = 0;
                        r.ev.add(Events.FORM_AUTO_LAP, k, 0, 0);
                    }
                }
            } else stallT = 0;
            // 不可超車：跑到發車順位在前的車前面，提示讓回去
            double pc = r.timing.progress(c);
            boolean ot = false;
            for (int q = 0; q < r.n; q++) {
                CarState o = r.car(q);
                if (!o.me && o.gp < c.gp && !o.fParked && r.timing.progress(o) < pc - World.CAR_L) {
                    ot = true;
                    break;
                }
            }
            if (ot) {
                otT -= h;
                if (!otWarn || otT <= 0) {
                    otT = 4;
                    r.ev.add(Events.FORM_NO_OT, k, otWarn ? 0 : 1, 0);
                }
            } else if (otWarn) r.ev.add(Events.FORM_OT_OK, k, 0, 0);
            otWarn = ot;
        } else otWarn = false;
        // 電腦帶跑卻開不進格子（開過頭、或被擋住）：直接移進去
        if (c.fa != 0) {
            boolean past = rem < -FORM_PARK_S, boxed = rem < World.FORM_APP && Math.abs(c.v) < 0.3 && rem > FORM_PARK_S;
            stuckT = past || boxed ? stuckT + h : 0;
            if (past || stuckT > 6) {
                stuckT = 0;
                r.world.formGlideHome(c);
            }
        }
    }

    /** 玩家正在操作：油門、煞車或轉向（3.3.1）。 */
    private boolean busy(CarState c) {
        return Math.max(c.thrK, Math.max(c.thrRamp, c.thrT)) > 0.05 || Math.max(c.brkK, c.brkT) > 0.05 || Math.abs(c.steerD) > 0.05
                || c.steerTOn && !r.core.tiltIn && Math.abs(c.steerT) > 0.05;
    }

    /** 從自己的發車格出發的距離（公尺，暖胎圈開始時是 0）。 */
    private double moved(CarState c) {
        return r.tl() - rem(c);
    }

    /** 還在自己的發車格上（還沒開出去 8 公尺）。 */
    private boolean onGrid(CarState c) {
        return moved(c) < 8;
    }

    /** 發車順序在前一位的車還沒出發（還沒離開格子 10 公尺）；桿位前面沒有車，不用等。 */
    private boolean aheadWaiting(CarState c) {
        for (int q = 0; q < r.n; q++) {
            CarState o = r.car(q);
            if (o.gp == c.gp - 1) return moved(o) < 10;
        }
        return false;
    }

    /**
     * 回到起跑直道、在自己的發車格或開過頭（最多整個發車區再多 40 公尺）：停住時按住煞車可以倒車對正（3.3.1；其他時候不會倒車）。
     * 近一點的（40 公尺內、或停在格子旁邊）由 {@link #creep} 直接沿直線退回。
     */
    boolean revZone(CarState c) {
        if (parkT < 0 || c.fParked || c.gOn) return false;
        double rem = rem(c);
        return rem < FORM_PARK_S && rem > -(r.n * Race.GRID_GAP + FORM_CREEP);
    }

    /** 再幾秒交給電腦帶跑（倒數最後 5 秒時才有，其他時候 -1；3.3.1）。 */
    public double stallLeft() {
        if (!on || stallT <= 0) return -1;
        double left = stallLim - stallT;
        return left <= STALL_WARN ? Math.max(0, left) : -1;
    }

    /** 玩家接手電腦帶跑（點畫面、按駕駛鍵或「接手」）。 */
    void takeover() {
        CarState p = r.player();
        if (!on || p == null || p.fa == 0 || p.fParked || p.gOn) return;
        p.fa = 0;
        if (parkT >= 0) parkT = 0;
        stallT = 0;
        r.ev.add(Events.FORM_TAKEOVER, r.pk, 0, 0);
    }
}
