package com.grid2026.ui;

import com.grid2026.input.Controls;
import com.grid2026.input.TouchEdit;
import com.grid2026.input.TouchLayout;
import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.energy.Ers;
import com.grid2026.race.Options;
import com.grid2026.race.Race;
import com.grid2026.race.RaceSession;
import com.grid2026.render.CarModel;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.tyre.Tyres;
import com.grid2026.util.Fmt;
import com.grid2026.util.JsMath;

import java.util.HashMap;
import java.util.Map;

/**
 * 比賽畫面的抬頭顯示（原 js/hud.js、js/formation.js 的提示部分、js/graphics.js 的起步提示、js/state.js 的無線電與提示）。
 *
 * <p>儀表（轉速弧、電量弧、檔位、時速、轉速、踏板）、直道模式／OT／電能模式標籤、輪胎與煞車溫度、計時塔、圈數與圈速、
 * 三個分段、小地圖、暖胎圈的提示列與上方橫幅、起步提示、無線電與短提示、駕駛艙方向盤上的螢幕。
 * 每格更新儀表；計時塔、圈速、小地圖每 0.12 秒更新一次（與原版相同）。
 */
public final class Hud {
    private Hud() {
    }

    private static final Map<String, Dom.El> EL = new HashMap<>();
    private static Dom.El[] rowEls;
    private static boolean towerFull;
    private static double hudT, blink, lapB = -1, clL = -1;
    private static final double REV_C = 2 * Math.PI * 94 * 0.75, SOC_C = 2 * Math.PI * 82 * 0.75;
    private static String lastSt = "", lastCue = "";
    private static int launchShown = -1;

    static Dom.El $(String id) {
        Dom.El e = EL.get(id);
        if (e == null) {
            e = Dom.byId(id);
            if (e != null) EL.put(id, e);
        }
        return e;
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    /** 計時塔的列、儀表刻度、點擊事件（啟動時一次）。 */
    public static void init() {
        Dom.El rows = $("rows");
        // 3.4：列數＝全部參賽車（六個車隊各兩台＝12 列；原本固定 10 列，第 11、12 名不會顯示）
        int nr = 0;
        for (com.grid2026.car.Team t : com.grid2026.car.Team.ALL) nr += t.nums.length;
        rowEls = new Dom.El[nr];
        for (int k = 0; k < nr; k++) {
            Dom.El r = Dom.create("div");
            r.setClassName("trow");
            r.setInnerHTML("<span class=\"p\"></span><span class=\"chip\"></span><span class=\"code\"></span><span class=\"gap\"></span><b class=\"pen\" hidden></b>");
            rows.appendChild(r);
            rowEls[k] = r;
        }
        StringBuilder h = new StringBuilder();
        for (int k = 0; k <= 13; k++) {
            double a = (135 + 270.0 * k / 13) * Math.PI / 180, c = Math.cos(a), s = Math.sin(a);
            h.append("<line x1=\"").append(Js.fixed(110 + c * 100.5, 1)).append("\" y1=\"").append(Js.fixed(110 + s * 100.5, 1)).append("\" x2=\"")
                    .append(Js.fixed(110 + c * 105, 1)).append("\" y2=\"").append(Js.fixed(110 + s * 105, 1)).append("\" stroke=\"").append(k >= 12 ? "#ff4141" : "#8794a3")
                    .append("\" stroke-width=\"").append(k % 2 != 0 ? 1 : 2).append("\"/>");
        }
        $("ticks").setInnerHTML(h.toString());
        Dom.on($("tower"), "click", e -> towerFull = !towerFull, false);
        Dom.on($("wxPit"), "click", e -> {
            e.stopPropagation(); // 不要順便展開名次塔
            if (!TouchEdit.on) Game.cyclePitTyre();
        }, false);
        Dom.on($("mini"), "click", e -> { // 收合／展開：框的大小會變
            if (TouchEdit.on) return;
            Dom.body().getClassList().toggle("miniOff", !Dom.body().getClassList().contains("miniOff"));
            TouchLayout.applyHud();
        }, false);
        double C = 2 * Math.PI * 102 * 0.75;
        $("launchArc").setAttribute("stroke-dasharray", "0 " + Js.fixed(Phy.LAUNCH_LO / 13000 * C, 1) + " " + Js.fixed((Phy.LAUNCH_HI - Phy.LAUNCH_LO) / 13000 * C, 1) + " 2000");
        Dom.on($("formTake"), "click", e -> {
            e.stopPropagation();
            Game.formTakeover();
        }, false);
    }

    /** 新比賽：小地圖的路徑、狀態歸零。 */
    public static void reset(TrackData T) {
        buildMini(T);
        hudT = 0;
        lastSt = "";
        lastCue = "";
        wrongFrom = Double.NaN;
        launchShown = -1;
        radioQ.clear();
        radioT = 0;
    }

    // ================= 無線電與提示（原 js/state.js） =================
    private static final java.util.ArrayDeque<String[]> radioQ = new java.util.ArrayDeque<>();
    private static double radioT, toastT;
    /** 暫停時還沒唸完的無線電：回到比賽再唸一次。 */
    private static String spoken;
    private static double spokenT;
    private static boolean again;

    /** 正在顯示的名次無線電（「超車成功，現在 P8」）與現在的名次：排隊時名次可能又變了，所以顯示時才填、顯示中也跟著改。 */
    private static String posMsg;
    private static int posNow;

    /** 把句尾的名次換成現在的。 */
    private static String posText(String msg) {
        return msg.substring(0, msg.lastIndexOf('P') + 1) + posNow;
    }

    /** 說的時候是第幾名；之後又被超回去（名次比這個差）就不必再說「超車成功」。 */
    private static boolean posLost(String msg) {
        return posNow > (int) com.grid2026.util.JsMath.parse(msg.substring(msg.lastIndexOf('P') + 1));
    }

    /** 顯示一句無線電並唸出來；語音比 sec 長時，文字留到唸完。 */
    private static void radioShow(String msg, double sec, boolean speak) {
        posMsg = null;
        $("radioT").setTextContent(msg);
        $("radio").getClassList().add("on");
        if (speak) speak(msg, sec);
        else radioT = Math.max(sec, spokenT + 0.4); // 不唸的不打斷正在唸的
    }

    private static void speak(String msg, double sec) {
        spokenT = com.grid2026.audio.Voice.say(msg);
        spoken = msg;
        again = false;
        radioT = Math.max(sec, spokenT + 0.4);
    }

    /** 比賽暫停：語音停下來。 */
    static void radioPause() {
        again = spokenT > 0;
        if (again) com.grid2026.audio.Voice.stop();
    }

    /** speak = false：只顯示文字、不唸（{@link Game#spoken}）。 */
    public static void radio(String msg, boolean speak, boolean pos) {
        if (pos) radioQ.removeIf(m -> m[2] != null); // 還沒顯示的舊名次不用再說
        radioQ.add(new String[] {msg, speak ? "" : null, pos ? "" : null});
    }

    /** 判罰的說明：插隊、蓋過短提示，馬上顯示（4.0.0-alpha.6）。 */
    public static void radioNow(String msg, boolean speak) {
        if (toastT > 0) {
            toastT = 0;
            $("toast").getClassList().remove("on");
        }
        radioShow(msg, 4.2, speak);
    }

    /** 收掉無線電（頒獎典禮開始時；3.7）。 */
    static void radioClear() {
        radioQ.clear();
        radioT = 0;
        spokenT = 0;
        again = false;
        com.grid2026.audio.Voice.stop();
        $("radio").getClassList().remove("on");
    }

    /** 無線電與短提示共用上方中央：提示短暫佔用，無線電等它結束再繼續（原 tickRadio）。 */
    public static void tickRadio(double dt) {
        Dom.El R = $("radio");
        if (again) speak(spoken, radioT); // 只有唸過的那句再唸，畫面上可能已經換成判罰的文字
        spokenT -= dt;
        if (toastT > 0) {
            R.getClassList().remove("on");
            return;
        }
        radioT -= dt;
        if (radioT > 0 && posMsg != null && posLost(posMsg)) radioT = 0;
        if (radioT <= 0) while (!radioQ.isEmpty() && radioQ.peek()[2] != null && posLost(radioQ.peek()[0])) radioQ.poll();
        if (radioT <= 0 && !radioQ.isEmpty()) {
            String[] m = radioQ.poll();
            radioShow(m[2] != null ? posText(m[0]) : m[0], 3.6, m[1] != null);
            if (m[2] != null) posMsg = m[0];
        } else if (radioT <= 0) R.getClassList().remove("on");
        else R.getClassList().add("on");
    }

    public static void tickToast(double dt) {
        if (toastT > 0) {
            toastT -= dt;
            if (toastT <= 0) $("toast").getClassList().remove("on");
        }
    }

    private static boolean rival(RaceSession.Car c) {
        return !c.me && com.grid2026.save.Career.isRival(c.ti, c.k);
    }

    /** 短提示還在畫面上。 */
    static boolean toasting() {
        return toastT > 0;
    }

    public static void toast(String msg) {
        toast(msg, msg.startsWith("超出賽道界線") ? 2.5 : 1.1); // 不計的圈：手機沒有「上一圈」，提示停久一點
    }

    static void toast(String msg, double sec) {
        $("toast").setTextContent(msg);
        $("toast").getClassList().add("on");
        $("radio").getClassList().remove("on");
        toastT = sec;
    }

    /** 起跑燈（畫面上的五盞）。 */
    public static void lamps(int n) {
        Dom.El s = $("startl");
        for (int k = 0; k < 5; k++) Dom.child(s, k).getClassList().toggle("on", k < n);
    }

    // ================= 小地圖 =================
    private static double mx0, mz0, msc, mox, moz;
    private static double[] miniPts = new double[0], zonePts = new double[0];
    private static int[] zoneStarts = new int[0];

    private static void buildMini(TrackData T) {
        Dom.El mini = $("miniC");
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < T.n; i++) {
            x0 = Math.min(x0, T.px[i]);
            x1 = Math.max(x1, T.px[i]);
            z0 = Math.min(z0, T.pz[i]);
            z1 = Math.max(z1, T.pz[i]);
        }
        double W = mini.getWidth(), H = mini.getHeight();
        msc = Math.min((W - 40) / (x1 - x0), (H - 40) / (z1 - z0));
        mx0 = x0;
        mz0 = z0;
        mox = (W - (x1 - x0) * msc) / 2;
        moz = (H - (z1 - z0) * msc) / 2;
        com.grid2026.util.DoubleList p = new com.grid2026.util.DoubleList();
        for (int i = 0; i <= T.n; i += 3) {
            p.add(mpx(T.px[i % T.n]));
            p.add(mpy(T.pz[i % T.n]));
        }
        miniPts = p.toArray();
        com.grid2026.util.DoubleList zp = new com.grid2026.util.DoubleList();
        zoneStarts = new int[T.zoneA.length + 1];
        TrackData.At q = new TrackData.At();
        for (int z = 0; z < T.zoneA.length; z++) {
            zoneStarts[z] = zp.size();
            double len = T.wrapS(T.zoneB[z] - T.zoneA[z]);
            for (double d = 0; d <= len; d += 10) {
                T.at(T.zoneA[z] + d, 0, q);
                zp.add(mpx(q.x));
                zp.add(mpy(q.z));
            }
        }
        zoneStarts[T.zoneA.length] = zp.size();
        zonePts = zp.toArray();
    }

    private static double mpx(double x) {
        return mox + (x - mx0) * msc;
    }

    private static double mpy(double z) {
        return moz + (z - mz0) * msc;
    }

    private static void drawMini(RaceSession S) {
        Dom.El mini = $("miniC");
        Canvas2D.Ctx c = Canvas2D.ctx(mini);
        c.clearRect(0, 0, mini.getWidth(), mini.getHeight());
        c.setLineCap("round");
        c.setLineJoin("round");
        c.setStrokeStyle("#3a4552");
        c.setLineWidth(7);
        c.beginPath();
        for (int i = 0; i < miniPts.length; i += 2) {
            if (i == 0) c.moveTo(miniPts[i], miniPts[i + 1]);
            else c.lineTo(miniPts[i], miniPts[i + 1]);
        }
        c.closePath();
        c.stroke();
        c.setStrokeStyle("#f2b33d");
        c.setLineWidth(3);
        c.beginPath();
        for (int z = 0; z + 1 < zoneStarts.length; z++)
            for (int i = zoneStarts[z]; i < zoneStarts[z + 1]; i += 2) {
                if (i == zoneStarts[z]) c.moveTo(zonePts[i], zonePts[i + 1]);
                else c.lineTo(zonePts[i], zonePts[i + 1]);
            }
        c.stroke();
        TrackData T = S.T;
        c.setFillStyle("#e8edf3");
        c.fillRect(mpx(T.px[0]) - 2, mpy(T.pz[0]) - 2, 5, 5);
        for (RaceSession.Car o : S.cars) {
            if (o.me || S.world.sc.gone && S.world.sc.out(S.cars.indexOf(o))) continue;
            c.setFillStyle(o.team.base);
            c.setStrokeStyle("#0b1016");
            c.setLineWidth(1.5);
            c.beginPath();
            c.arc(mpx(o.st.x), mpy(o.st.z), 4.5, 0, 7);
            c.fill();
            c.stroke();
        }
        RaceSession.Car p = S.player;
        double[] gh = com.grid2026.render.GhostCar.pos();
        double[] sp = com.grid2026.render.SafetyCarView.pos();
        if (sp != null) { // 安全車（橘色方塊）
            c.setFillStyle("#ff8c1a");
            c.setStrokeStyle("#fff");
            c.setLineWidth(1.5);
            c.fillRect(mpx(sp[0]) - 5, mpy(sp[1]) - 5, 10, 10);
            c.strokeRect(mpx(sp[0]) - 5, mpy(sp[1]) - 5, 10, 10);
        }
        if (gh != null) { // 3.6：幽靈車（淺藍色空心圓，畫在玩家的點下面）
            boolean fr = com.grid2026.render.GhostCar.friend(); // 朋友的是粉紅色
            c.setFillStyle(fr ? "rgba(255,110,200,.5)" : "rgba(160,210,255,.45)");
            c.setStrokeStyle(fr ? "#ffd0ee" : "#d6ecff");
            c.setLineWidth(2);
            c.beginPath();
            c.arc(mpx(gh[0]), mpy(gh[1]), 5, 0, 7);
            c.fill();
            c.stroke();
        }
        // 暖胎圈：玩家的發車格（路上黃色、停妥綠色），外圈一直往外擴
        if (S.formOn()) {
            double base = S.gridLine();
            double s0 = base - 15 - p.st.gp * Race.GRID_GAP, d0 = (p.st.gp % 2 != 0 ? -1 : 1) * Math.min(3, T.hw - 2);
            TrackData.At q = T.at(s0, d0, new TrackData.At());
            double x = mpx(q.x), y = mpy(q.z), t = Js.now() / 1000;
            boolean ok = p.st.fParked;
            if (!ok) {
                c.setStrokeStyle("rgba(255,204,26," + Js.fixed(0.9 - 0.8 * (t % 1.2) / 1.2, 2) + ")");
                c.setLineWidth(2);
                c.beginPath();
                c.arc(x, y, 6 + 9 * (t % 1.2) / 1.2, 0, 7);
                c.stroke();
            }
            c.save();
            c.translate(x, y);
            c.rotate(-q.h + Math.PI);
            c.setFillStyle(ok ? "#2fe06a" : "#ffcc1a");
            c.setStrokeStyle("#0b1016");
            c.setLineWidth(1.5);
            c.fillRect(-3.5, -5.5, 7, 11);
            c.strokeRect(-3.5, -5.5, 7, 11);
            c.restore();
        }
        c.setFillStyle("#f2b33d");
        c.setStrokeStyle("#fff");
        c.setLineWidth(2);
        c.beginPath();
        c.arc(mpx(p.st.x), mpy(p.st.z), 6, 0, 7);
        c.fill();
        c.stroke();
    }

    // ================= 暖胎圈 =================
    private static double formRem(RaceSession S, CarState c) {
        return c.fTarget - (c.laps * S.T.tl + c.s);
    }

    private static int parkedCount(RaceSession S) {
        int n = 0;
        for (RaceSession.Car o : S.cars) if (o.st.fParked) n++;
        return n;
    }

    /** 暖胎圈的圈速面板：做什麼、電腦帶跑時的「接手」（原 formHud）。 */
    public static void formHud(RaceSession S, boolean force) {
        Dom.El lap = $("lap");
        boolean on = S.formOn();
        if (lap.getClassList().contains("form") != on) {
            lap.getClassList().toggle("form", on);
            force = true;
        }
        formCueShow(S, force);
        if (!on) {
            if (force) {
                $("formSt").setHidden(true);
                $("formTake").setHidden(true);
            }
            return;
        }
        CarState c = S.player.st;
        Formation F = new Formation(S);
        String st;
        boolean warn = false;
        if (F.allT >= 0) st = "全部就位 · 準備起跑";
        else if (c.fParked) st = "已停妥 · 等待其他車（" + parkedCount(S) + "/" + S.cars.size() + "）";
        else if (c.gOn || c.fa == 2) st = "電腦停車中";
        else if (c.fa != 0) st = "電腦帶跑中 · 踩油門或點畫面接手";
        else if (F.stallLeft >= 0) {
            st = "再 " + (int) Math.ceil(F.stallLeft) + " 秒交給電腦帶跑 · 踩油門繼續自己開";
            warn = true;
        } else if (F.otWarn) {
            st = "不可超車 · 請讓回原位";
            warn = true;
        } else if (F.parkT >= 0) st = "停進 P" + (c.gp + 1) + " 發車格 · 看上方提示";
        else st = "自己跑 · 跟著前車，不可超車";
        String key = st + warn;
        if (!key.equals(lastSt) || force) {
            lastSt = key;
            $("formSt").setTextContent(st);
            $("formSt").getClassList().toggle("warn", warn);
            $("formSt").setHidden(false);
        }
        // 3.3.1：倒數開始時震動一下提醒
        boolean cd = c.fa == 0 && F.stallLeft >= 0;
        if (cd && !stallCd) Game.buzz(30, 40, 30);
        stallCd = cd;
        boolean take = c.fa != 0 && !c.fParked && !c.gOn;
        if ($("formTake").isHidden() == take) $("formTake").setHidden(!take);
    }

    /** 離開比賽：暖胎圈的面板與橫幅都收起來。 */
    public static void formHudClear() {
        $("lap").getClassList().remove("form");
        $("formSt").setHidden(true);
        $("formTake").setHidden(true);
        $("gridCue").setHidden(true);
        Dom.body().getClassList().remove("gcOn");
        lastSt = "";
        lastCue = "";
    }

    /** 「停太久」倒數中（3.3.1）。 */
    private static boolean stallCd;

    /** 暖胎圈的狀態（原 FORM 鏡像）。 */
    private static final class Formation {
        final double allT, parkT, stallLeft;
        final int wrong, cue;
        final boolean otWarn;

        Formation(RaceSession S) {
            com.grid2026.race.Formation f = S.race.form;
            allT = f.allT;
            parkT = f.parkT;
            stallLeft = f.stallLeft();
            wrong = (int) f.wrong;
            cue = (int) f.cue;
            otWarn = f.otWarn;
        }
    }

    private static final double FORM_PARK_S = 2.0, FORM_CREEP = 40, FORM_CUE = 400;

    /** 車頭朝後多久才提示（秒）；從哪個時間點開始朝後（NaN = 沒有朝後）、現在提示中。 */
    private static final double WRONG_T = 1.5;
    private static double wrongFrom = Double.NaN;
    private static final TrackData.At wrongAt = new TrackData.At();

    /** 玩家的車頭朝著反方向超過 {@link #WRONG_T} 秒：維修道裡、完賽後、還沒起跑都不算。轉回到側向以內就收掉。 */
    private static boolean wrongWay(RaceSession S) {
        if (!Game.inRace() || Game.paused() || S.player == null) return false;
        CarState c = S.player.st;
        if (S.race.raceT <= 0 || c.finished || c.inPit) {
            wrongFrom = Double.NaN;
            return false;
        }
        double a = Math.abs(JsMath.wrapPi(c.h - S.T.at(c.s, c.d, wrongAt).h)), now = S.race.raceT;
        if (a < (Double.isNaN(wrongFrom) ? 2.2 : 1.6)) wrongFrom = Double.NaN;
        else if (Double.isNaN(wrongFrom) || now < wrongFrom) wrongFrom = now;
        return !Double.isNaN(wrongFrom) && now - wrongFrom >= WRONG_T;
    }

    /** 上方橫幅：回到發車格的路上要做什麼、還有幾公尺（原 formCue + formCueShow）。 */
    private static void formCueShow(RaceSession S, boolean force) {
        Dom.El el = $("gridCue");
        if (el == null) return;
        String t = null, sub = null, k = "";
        double d = Double.NaN;
        if (Game.inRace() && !Game.paused() && S.formOn() && S.player != null) {
            CarState c = S.player.st;
            Formation F = new Formation(S);
            String P = "P" + (c.gp + 1);
            double rem = formRem(S, c);
            int n = parkedCount(S);
            if (F.allT >= 0) {
                t = "全部就位";
                sub = "五盞紅燈即將亮起";
                k = "ok";
            } else if (c.fParked || (c.gOn && Math.abs(rem) < FORM_PARK_S + 0.5)) {
                t = "已停妥";
                sub = P + " · 等待其他車就位（" + n + "/" + S.cars.size() + "）";
                k = "ok";
            } else if (c.fa == 0 && F.stallLeft >= 0) {
                // 3.3.1：停太久，倒數 5 秒後暫時交給電腦帶跑
                t = "再 " + (int) Math.ceil(F.stallLeft) + " 秒交給電腦帶跑";
                sub = "踩油門繼續自己開";
                k = "warn";
            } else if (c.gOn || c.fa == 2) {
                t = "電腦停進 " + P + " 發車格";
                d = rem;
            } else if (F.wrong >= 0) {
                boolean ah = rem > 0;
                t = "這不是你的格子（P" + (F.wrong + 1) + "）";
                sub = "你的 " + P + " 在" + (ah ? "前方" : "後方") + " " + Math.round(Math.abs(rem)) + " m" + (ah ? "" : " · 按住煞車往後退");
                k = "bad";
            } else if (F.cue == 1) {
                t = "停太前了 · 請往後一點";
                sub = "超過格子 " + Js.fixed(Math.abs(rem), 1) + " m · 按住煞車往後退";
                k = "warn";
            } else if (F.cue == 3) {
                t = "請往前一點";
                sub = "離 " + P + " 還差 " + Js.fixed(rem, 1) + " m";
                k = "warn";
            } else if (F.cue == 2) {
                t = "請往" + (c.d > c.col ? "右" : "左") + "一點";
                sub = "沒對準格框 · 按住煞車自動對正";
                k = "warn";
            } else if (c.fa == 0 && rem < -FORM_PARK_S && rem > -FORM_CREEP) {
                t = "開過頭了";
                sub = "超過 " + P + " " + Math.round(-rem) + " m · 停下後按住煞車往後退";
                k = "warn";
            } else if (rem < FORM_CUE && rem > -FORM_PARK_S) {
                t = c.fa != 0 ? "電腦帶你前往 " + P + " 發車格" : "前往 " + P + " 發車格";
                d = rem;
            }
        }
        if (t == null && Game.inRace() && !Game.paused() && !S.formOn() && S.player != null) { // 4.0.0-alpha.6：界線外超車，請讓回位置
            int me = S.cars.indexOf(S.player);
            double left = S.race.rules.giveLeft(me);
            if (left > 0) {
                int o = S.race.rules.giveTo(me);
                t = "請把位置還給 " + (o >= 0 && o < S.cars.size() ? S.cars.get(o).name : "前車");
                sub = "剩 " + (int) Math.ceil(left) + " 秒 · 鬆油門讓它過，否則罰 " + Standings.num(S.race.rules.lv().pen) + " 秒";
                k = "warn";
            }
        }
        com.grid2026.ai.SafetyCar sc = S.world.sc;
        if (t == null && Game.inRace() && !Game.paused() && sc.on() && S.player != null && !S.player.st.finished) {
            int o = sc.owedTo();
            k = "warn";
            if (sc.passedSc) {
                t = "請讓安全車回到前面";
                sub = "已經幫你減速，靠邊讓它過";
            } else if (o >= 0) {
                t = "請把位置還給 " + S.cars.get(o).name;
                sub = "剩 " + (int) Math.ceil(sc.giveT) + " 秒 · 已經幫你減速，靠邊讓它過";
            } else {
                t = sc.phase == com.grid2026.ai.SafetyCar.IN ? "安全車進站 · 過起跑線才能超車" : "安全車 · 不可超車";
                if (sc.phase == com.grid2026.ai.SafetyCar.OUT && sc.t < 6) sub = "車隊會幫你限速，跟著前車";
            }
        }
        if (wrongWay(S) && (t == null || !S.formOn())) { // 4.0.0-alpha.81：車頭朝後（打滑轉了半圈、撞牆後掉頭開錯）
            t = "方向反了 · 請掉頭";
            String rk = keyHtml("reset").replace("<kbd>", "").replace("</kbd>", "");
            sub = com.grid2026.input.Pad.touchHints() || rk.contains("未設定") ? "暫停後可以「回到賽道」" : "掉不了頭就按 " + rk + " 回到賽道";
            k = "bad";
            d = Double.NaN;
        }
        String key = t == null ? "" : t + "|" + (Double.isNaN(d) ? "" : String.valueOf(Math.max(0, Math.round(d)))) + "|" + (sub == null ? "" : sub) + "|" + k;
        if (key.equals(lastCue) && !force) return;
        lastCue = key;
        Dom.body().getClassList().toggle("gcOn", t != null);
        if (t == null) {
            if (!el.isHidden()) el.setHidden(true);
            return;
        }
        el.setClassName("hud box" + (k.isEmpty() ? "" : " " + k));
        $("gcT").setTextContent(t);
        Dom.El dEl = $("gcD");
        if (!Double.isNaN(d)) {
            dEl.setInnerHTML("還有 <b>" + Math.max(0, Math.round(d)) + "</b> m");
            dEl.setHidden(false);
        } else dEl.setHidden(true);
        Dom.El sEl = $("gcS");
        sEl.setTextContent(sub == null ? "" : sub);
        sEl.setHidden(sub == null);
        if (el.isHidden()) el.setHidden(false);
    }

    // ================= 起步 =================
    /** 起步提示與離合器按鈕（原 tickLaunchUI）。 */
    public static void tickLaunchUI(RaceSession S, boolean touchOn) {
        boolean on = Game.clutchPhase();
        boolean held = on && (S.input.clutchK != 0 || S.input.clutchT != 0);
        boolean late = held && S.race.raceT >= 0;
        if (on) Controls.tickClutch(S.race.raceT);
        int key = on ? (late ? 3 : held ? 2 : 1) : 0;
        Dom.El cl = $("tClutch");
        if (!TouchEdit.on && cl.isHidden() == on) {
            cl.setHidden(!on);
            if (on) TouchLayout.resolve(); // 先擺好（避開方向盤、視角鍵、儀表、輪胎面板）再畫出來
        }
        if (key == launchShown) return;
        launchShown = key;
        $("launchTip").setHidden(!on);
        $("launchArc").setAttribute("visibility", on ? "visible" : "hidden");
        if (on) $("launchTip").setInnerHTML(late ? "燈滅了，<b>放開離合器</b>！" : held ? "踩油門，把轉速停在<b>綠色區</b>，燈滅就放開"
                : com.grid2026.input.Pad.active() ? "彈射起步：按住 " + keyHtml("clutch") + " 再踩油門"
                : touchOn && com.grid2026.input.Pad.touchHints() ? "彈射起步：按住<b>離合器</b>再踩油門" : "彈射起步：按住 " + keyHtml("aero") + " 再踩油門");
    }

    /** 不在比賽畫面（起步時離開、暫停、結算、重播）：起步提示與離合器按鈕收起來，回到比賽時會再出現。 */
    static void launchOff() {
        if (launchShown <= 0 || TouchEdit.on) return;
        launchShown = 0;
        $("tClutch").setHidden(true);
        $("launchTip").setHidden(true);
        $("launchArc").setAttribute("visibility", "hidden");
    }

    /** 換了操作裝置（鍵盤、觸控、手把）：提示重寫一次。 */
    public static void hintsChanged() {
        launchShown = -1;
    }

    /** 動作的按鍵（原 tK）。 */
    /** 換晶片的 class，但保留新手教學的亮框（原版每格整個覆寫，亮框會被洗掉）。 */
    private static void chipCls(Dom.El e, String c) {
        e.setClassName(e.getClassList().contains("tutHi") ? c + " tutHi" : c);
    }

    static void limBtn(boolean on) {
        Dom.El l = $("tLim");
        boolean hide = !Settings.pitManual() || Game.session != null && Game.session.tut;
        if (l.isHidden() != hide) {
            l.setHidden(hide);
            TouchLayout.schedule();
        }
        l.getClassList().toggle("act", on);
    }

    static String keyHtml(String action) {
        if (com.grid2026.input.Pad.active()) { // 4.0.0-alpha.5：正在用手把：顯示手把上的按鍵
            String h = com.grid2026.input.Pad.hint(action);
            if (h != null) return "<kbd>" + h + "</kbd>";
        }
        org.teavm.jso.JSObject arr = Js.get(Js.get(Settings.s, "keys"), action);
        StringBuilder b = new StringBuilder();
        for (int i = 0; arr != null && i < Js.len(arr); i++) {
            org.teavm.jso.JSObject c = Js.at(arr, i);
            if (c == null || Js.isNull(c)) continue;
            if (b.length() > 0) b.append(" 或 ");
            b.append("<kbd>").append(keyName(Js.asString(c))).append("</kbd>");
        }
        return b.length() > 0 ? b.toString() : "<kbd>未設定</kbd>";
    }

    /** 按鍵代碼的顯示名稱（原 keyName）。 */
    static String keyName(String c) {
        return SettingsView.keyName(c);
    }

    // ================= 駕駛艙方向盤螢幕 =================
    private static final Map<CarModel, Object[]> SCR = new HashMap<>();

    /** 駕駛艙視角：方向盤的螢幕顯示換檔燈、檔位、時速、電量（原 wheelScreen）。 */
    private static void wheelScreen(RaceSession.Car p, boolean otOn) {
        if (Options.camMode == 0 || p == null || p.model.scr == null) return; // 車載視角也看得到方向盤的螢幕，不更新的話會停在舊的速度
        CarModel m = p.model;
        Object[] s = SCR.get(m);
        if (s == null) {
            Dom.El cv = Canvas2D.canvas(256, 150);
            Three.Texture tex = Three.canvasTexture(cv);
            Three.Material dark = m.scr.getMaterial(), face = com.grid2026.render.Look.glow(Three.basic(Params.of().o("map", tex).get()));
            org.teavm.jso.JSObject arr = Js.arr();
            for (int k = 0; k < 5; k++) Js.push(arr, dark);
            Js.push(arr, face);
            Three.materials(m.scr, arr);
            s = new Object[] {Canvas2D.ctx(cv), tex};
            SCR.put(m, s);
        }
        Canvas2D.Ctx c = (Canvas2D.Ctx) s[0];
        CarState st = p.st;
        double rpm = st.rpm == 0 || Double.isNaN(st.rpm) ? 4000 : st.rpm;
        long lit = Math.round(clamp((rpm - 7600) / (Phy.REV - 7600), 0, 1) * 12);
        double soc = clamp(st.soc / Phy.BATT, 0, 1);
        int g = st.gear == 0 ? 1 : st.gear;
        c.setFillStyle("#061018");
        c.fillRect(0, 0, 256, 150);
        for (int k = 0; k < 12; k++) {
            c.setFillStyle(k < lit ? (k < 4 ? "#35d873" : k < 8 ? "#ff4141" : "#5aa0ff") : "#18232e");
            c.beginPath();
            c.arc(22 + k * 19.3, 12, 7, 0, 7);
            c.fill();
        }
        c.setTextBaseline("middle");
        c.setFillStyle("#fff");
        c.setTextAlign("center");
        c.setFont("800 62px Arial,sans-serif");
        c.fillText(st.v < -0.3 ? "R" : String.valueOf(g), 128, 54);
        c.setTextAlign("left");
        c.setFont("700 30px Arial,sans-serif");
        c.fillText(String.valueOf(Math.round(Math.abs(st.v) * 3.6)), 10, 48);
        c.setFont("600 12px Arial,sans-serif");
        c.setFillStyle("#8794a3");
        if (towOn) c.setFillStyle("#5ec8ff");
        c.fillText(towOn ? "尾流" : "KPH", 12, 72);
        c.setTextAlign("right");
        c.setFillStyle(otOn ? "#ff5ad1" : "#ffd23f");
        c.setFont("700 24px Arial,sans-serif");
        c.fillText(Math.round(soc * 100) + "%", 248, 48);
        c.setFont("600 12px Arial,sans-serif");
        c.setFillStyle("#8794a3");
        c.fillText(otOn ? "OT" : "ERS " + Ers.NAME[RaceSession.ersMode()], 248, 72);
        c.setFillStyle("#18232e");
        c.fillRect(10, 86, 236, 7);
        c.setFillStyle(otOn ? "#ff5ad1" : "#ffd23f");
        c.fillRect(10, 86, 236 * soc, 7);
        // 下面一排（4.0）：直線／彎道模式、OT、轉速
        boolean x = !st.inPit && st.aero >= 0.5;
        c.setTextAlign("center");
        c.setFont("700 19px Arial,sans-serif");
        chip(c, 10, 74, x ? "#35d873" : "#18232e", x ? "#04130a" : "#c5cfda", x ? "直線" : "彎道");
        chip(c, 91, 74, otOn ? "#ff5ad1" : "#18232e", otOn ? "#1c0414" : "#c5cfda", "OT");
        chip(c, 172, 74, "#18232e", "#c5cfda", String.valueOf(Math.round(rpm / 100) * 100));
        ((Three.Texture) s[1]).setNeedsUpdate(true);
    }

    private static void chip(Canvas2D.Ctx c, double x, double w, String bg, String fg, String t) {
        c.setFillStyle(bg);
        c.fillRect(x, 106, w, 34);
        c.setFillStyle(fg);
        c.fillText(t, x + w / 2, 124);
    }

    // ================= 每格 =================
    private static void hudLayoutVars() {
        Dom.El l = $("lap"), c = $("cluster");
        if (!l.isHidden()) {
            double b = Math.round(l.getBoundingClientRect().getBottom());
            if (b > 0 && b != lapB) {
                lapB = b;
                Dom.rootVar("--lapB", (long) b + "px");
                TouchLayout.schedule();
            }
        }
        if (!c.isHidden()) {
            double x = Math.round(c.getBoundingClientRect().getLeft());
            if (x != clL) {
                clL = x;
                Dom.rootVar("--clL", (long) x + "px");
                TouchLayout.schedule();
            }
        }
    }

    private static double absT;
    private static boolean towOn;
    private static final String[] SEC_COL = {"idle", "purple", "green", "yellow"};

    /** 每格更新（原 updateHUD）。 */
    public static void update(RaceSession S, double dt) {
        RaceSession.Car P = S.player;
        CarState p = P.st;
        RaceSession.Input in = S.input;
        long vk = Math.round(Math.abs(p.v) * 3.6);
        blink += dt;
        $("spd").setTextContent(String.valueOf(vk));
        boolean tow = S.core.tow > (towOn ? 0.03 : 0.05);
        if (tow != towOn) { // 跟在前車後面：車速變成藍色，單位換成「尾流」
            towOn = tow;
            $("spdU").setTextContent(tow ? "尾流" : "KPH");
            $("spd").getParentElement().getClassList().toggle("tow", tow);
        }
        boolean man = "manual".equals(Settings.a("gearbox"));
        $("gear").setTextContent(p.v < -0.2 ? "R" : String.valueOf(p.gear));
        $("rpm").setTextContent(Math.round(p.rpm / 100) * 100 + " RPM");
        $("gearMode").setTextContent(man ? "MANUAL" : "AUTO");
        Dom.El rev = $("revFg");
        rev.setAttribute("stroke-dasharray", Js.fixed(clamp(p.rpm / 13000, 0, 1) * REV_C, 1) + " 600");
        rev.setAttribute("stroke", p.rpm >= 11650 ? "#b45cff" : p.rpm >= 10800 ? "#ff4141" : p.rpm >= 9800 ? "#35d873" : "#e8edf3");
        $("gear").getClassList().toggle("shift", man && p.rpm >= 11650 && ((int) (blink * 10)) % 2 == 0);
        double sf = p.soc / Phy.BATT;
        Dom.El sa = $("socArc");
        sa.setAttribute("stroke-dasharray", Js.fixed(sf * SOC_C, 1) + " 600");
        sa.setAttribute("stroke", p.otActive ? (((int) (blink * 6)) % 2 != 0 ? "#ff5ad1" : "#ff9be6") : sf < 0.15 ? "#ff4141" : p.ersP < -1 ? "#35d873" : "#ffd23f");
        sa.setAttribute("stroke-width", p.otActive ? "7" : "4");
        $("thrB").getStyle().setProperty("height", Math.max(in.thr, in.thrT) * 100 + "%");
        {
            // 4.0.0-alpha.5：煞車條是實際的煞車；防鎖死介入時亮「ABS」，細線標出玩家踩到哪裡（燈號至少亮 0.25 秒，不會閃）
            com.grid2026.car.CarCore C = S.core;
            boolean cut = C.absOn && p.live;
            absT = cut ? 0.25 : Math.max(0, absT - dt);
            $("brkB").getStyle().setProperty("height", (p.live ? cut ? C.absAct : C.absUser : 0) * 100 + "%");
            Dom.El u = $("brkU"), l = $("absL");
            if (u.isHidden() == cut) u.setHidden(!cut);
            if (cut) u.getStyle().setProperty("bottom", "calc(" + Js.fixed(C.absUser * 100, 1) + "% - 2px)");
            if (l.isHidden() == absT > 0) l.setHidden(!(absT > 0));
        }
        int zi = S.T.zoneAt(p.s);
        boolean otOn = in.otOn;
        boolean aeroAuto = Settings.aeroAuto(), aeroX = !p.inPit && p.aero >= 0.5;
        $("tX").setTextContent(!aeroAuto || TouchEdit.on ? "X" : aeroX ? "直線" : "彎道");
        $("tX").getClassList().toggle("act", aeroX);
        $("mX").setTextContent(S.core.pitMan && (p.inPit || S.core.limOn) ? S.core.limOn ? "限速 開" : "限速 關" : p.inPit ? "PIT 80" : !aeroAuto ? "X-MODE" : p.aero >= 0.5 ? "直線模式" : "彎道模式");
        chipCls($("mX"), "chip" + (S.core.pitMan && (p.inPit || S.core.limOn) ? S.core.limOn ? " on" : ((int) (blink * 6)) % 2 == 0 ? " ready" : "" : p.inPit || p.aero >= 0.5 ? " on" : zi >= 0 && !S.formOn() ? " ready" : ""));
        limBtn(S.core.limOn);
        chipCls($("mOT"), "chip ot" + (otOn ? " on" : p.otAvail ? " ready" : ""));
        {
            int m = RaceSession.ersMode();
            $("mERS").setTextContent(otOn ? (p.otActive ? "OT OVERRIDE 100% · 350 kW" : "OT ACTIVE 90% · 315 kW") + " · 電量 " + Math.round(sf * 100) + "%"
                    : "ERS " + Math.round(sf * 100) + "% · " + (long) Ers.deployKW(otOn, p.otAvail, m) + " kW");
            $("mERS").getClassList().toggle("otc", p.otActive);
            Dom.El d = $("mDep"), tm = $("tMode");
            d.getClassList().toggle("otc", p.otActive);
            for (int k = 0; k < 4; k++) {
                Dom.child(d, k).setClassName(k == m ? "on" : "");
                Dom.El b = Dom.child(tm, 3 - k);
                if (b != null) b.setClassName(k == m ? "cur" : "");
            }
            $("tOT").getClassList().toggle("act", otOn);
            $("tOT").getClassList().toggle("ovr", p.otAvail);
            $("mERS").getClassList().toggle("ota", otOn && !p.otActive);
        }
        if (p.tyComp >= 0) {
            int cp = p.tyComp;
            double at = 0;
            double[] T = {p.tyT0, p.tyT1, p.tyT2, p.tyT3}, W = {p.tyW0, p.tyW1, p.tyW2, p.tyW3};
            for (int w = 0; w < 4; w++) {
                Dom.El e = $("ty" + w);
                at += T[w];
                e.setTextContent(String.valueOf(Math.round((1 - W[w]) * 100)));
                e.getStyle().setProperty("background", Tyres.hudCol(T[w]));
            }
            $("tyC").setTextContent(Tyres.code(cp, S.tut ? 2 : Tyres.hard()));
            $("tyC").getStyle().setProperty("border-color", Tyres.COL[cp]);
            $("tyT").setTextContent(Math.round(at / 4) + "°C");
        }
        if (!Double.isNaN(p.bT)) {
            Dom.El b = $("bkT");
            long T = Math.round(p.bT);
            b.setTextContent("煞 " + T + "°");
            b.getStyle().setProperty("color", T < 250 ? "#4aa3ff" : T <= 950 ? "#35d873" : "#f59a3c");
        }
        hudT -= dt;
        if (hudT > 0) return;
        hudT = 0.12;

        formHud(S, false);
        // 名次與差距由核心算（Timing.order：暖胎圈依發車順序、完賽的在前）
        double[] ord = S.order();
        int n = S.cars.size();
        int me = -1;
        for (int k = 0; k < n; k++) if (S.cars.get((int) ord[k]) == P) me = k;
        int myPos = me + 1;
        boolean moved = myPos != posNow;
        posNow = myPos;
        if (moved && posMsg != null && radioT > 0) $("radioT").setTextContent(posText(posMsg));
        $("pos").setTextContent(S.race.quali ? QualiView.pos(P.st) : "P" + myPos);
        if (P.lastPos != 0 && myPos < P.lastPos && S.race.raceT > 3 && !P.st.inPit && (!S.world.sc.on() || S.world.sc.outT < 1)) {
            // 剛換到後面的那台車在維修道裡：是對方進站，不是超車（生涯的電腦車會進站）
            boolean pit = myPos < n && S.cars.get((int) ord[myPos]).st.inPit;
            Game.radio((S.world.sc.outT < 1 ? "前面有車退賽，現在 P" : pit ? "前車進站，現在 P" : "超車成功，現在 P") + myPos, "pos", 4);
        }
        P.lastPos = myPos;
        boolean tt = Options.solo();
        {
            $("tower").getClassList().toggle("tt", tt);
            int hid = 0;
            boolean prevH = false;
            boolean cmp = Dom.body().getClassList().contains("compact");
            for (int k = 0; k < rowEls.length; k++) {
                Dom.El r = rowEls[k];
                boolean cpv = Options.camMode == 1;
                boolean far = cpv ? (cmp ? k != me : Math.abs(k - me) > 1) : (k >= 3 && Math.abs(k - me) > 1 && !(k < n && rival(S.cars.get((int) ord[k])))); // 生涯的勁敵一直看得到
                boolean h = tt || k >= n || (!towerFull && far);
                r.setHidden(h);
                if (h && k < n && !tt) hid++;
                Dom.data(r, "gap", !h && prevH && k < n ? "1" : "");
                prevH = h;
            }
            Dom.El tw = $("tower");
            tw.getClassList().toggle("cut", hid > 0);
            tw.getClassList().toggle("full", towerFull && n > 4);
        }
        hudLayoutVars();
        wheelScreen(P, otOn);
        for (int k = 0; k < n && k < rowEls.length; k++) {
            RaceSession.Car c = S.cars.get((int) ord[k]);
            Dom.El r = rowEls[k];
            r.setClassName("trow" + (c.me ? " me" : rival(c) ? " rv" : ""));
            Dom.child(r, 0).setTextContent(String.valueOf(k + 1));
            Dom.child(r, 1).getStyle().setProperty("background", c.team.base);
            Dom.child(r, 2).setTextContent(c.code);
            String g;
            if (S.formOn()) g = k == 0 ? "暖胎圈" : "—";
            else if (S.world.sc.out((int) ord[k])) g = "退賽";
            else if (k == 0) g = c.st.finished ? "FINISH" : "LEADER";
            else {
                double gg = ord[n + k];
                g = Double.isNaN(gg) ? "—" : "+" + Js.fixed(gg, 1);
            }
            Dom.child(r, 3).setTextContent(g);
            Dom.El pn = Dom.child(r, 4); // 4.0.0-alpha.6：有罰時的車標出來
            boolean has = c.st.penalty > 0;
            if (has) pn.setTextContent("+" + Standings.num(c.st.penalty));
            if (pn.isHidden() == has) pn.setHidden(!has);
        }
        if (tt) {
            $("tLap").setTextContent(p.laps < 0 ? "暖胎" : String.valueOf((long) p.laps + 1));
            $("tTot").setTextContent(S.race.quali ? "排位" : "計時");
        } else if (S.formOn()) {
            $("tLap").setTextContent("暖胎");
            $("tTot").setTextContent(String.valueOf(Options.laps));
        } else {
            $("tLap").setTextContent(String.valueOf((long) clamp(p.laps + 1, 1, Options.laps)));
            $("tTot").setTextContent(String.valueOf(Options.laps));
        }
        limits(S, p, tt);
        weather(S);
        double raceT = S.race.raceT;
        $("lapNow").setTextContent(S.formOn() ? "暖胎圈" : raceT > 0 ? Fmt.lap(raceT - p.lapStart) : "0:00.000");
        boolean bad = tt && !S.tut && p.nLaps > 0 && !S.telValid; // 4.0.0-alpha.107：計時賽超出界線的一圈標出來
        $("lastLap").setTextContent(p.nLaps > 0 ? Fmt.lap(p.lastLap) : "—");
        $("lastLap").getClassList().toggle("bad", bad);
        $("lastLapK").setTextContent(bad ? "不計 " : "上一圈 ");
        $("bestLap").setTextContent(Fmt.lap(p.best));
        int fk = S.race.timing.fastestK;
        $("fastLap").setTextContent(fk >= 0 && fk < n ? Fmt.lap(S.race.timing.fastestT) + " " + S.cars.get(fk).code : "—");
        int[] cols = {p.secCol0, p.secCol1, p.secCol2};
        double[] secs = {p.secT0, p.secT1, p.secT2};
        for (int k = 0; k < 3; k++) {
            Dom.El e = $("s" + (k + 1));
            String col = cols[k] >= 0 && cols[k] < 4 ? SEC_COL[cols[k]] : "idle";
            e.setClassName("sec " + col);
            e.setTextContent("idle".equals(col) ? "S" + (k + 1) : Js.fixed(secs[k], 2));
        }
        ghostRow(S);
        drawMini(S);
    }

    private static String lastWx = "";

    /** 下次進站會換的輪胎，例如「自動・半雨胎」（自動 = 車隊照路面挑）。 */
    static String pitText(RaceSession S) {
        return (S.pitPick < 0 ? "自動・" : "") + Tyres.NAME[S.pitComp()];
    }

    /** 4.0.0-alpha.110：會變天的比賽，名次塔裡顯示現在的雨勢、路面多濕，與下次進站的輪胎。 */
    private static void weather(RaceSession S) {
        com.grid2026.race.Sky k = S.sky;
        String t = "", b = "";
        if (k != null) {
            double r = S.race.raceT, rain = k.rain(r), w = k.wet(r);
            long pc = Math.round(w * 50);
            t = (rain > .7 ? "大雨" : rain > .03 ? "小雨" : k.cloud(r) > .3 && r < k.on ? "雨雲接近" : k.cloud(r) > .3 ? "雨停了" : "晴") + " · 路面" + (pc < 3 ? "乾" : "濕 " + pc + "%")
                    + (rain > .03 && k.wet(r + 5) > w + .01 ? " ▲" : k.wet(r + 5) < w - .01 ? " ▼" : "");
            b = "進站 " + pitText(S);
        }
        if ((t + b).equals(lastWx)) return;
        lastWx = t + b;
        Dom.El e = $("wxHud");
        boolean ch = e.isHidden() != t.isEmpty();
        $("wxNow").setTextContent(t);
        $("wxPit").setTextContent(b);
        if (k != null) $("wxPit").getStyle().setProperty("--tyc", Tyres.COL[S.pitComp()]);
        e.setHidden(t.isEmpty());
        if (ch) TouchLayout.schedule();
    }

    private static String lastTl = "";

    /** 4.0.0-alpha.6：名次塔下面的賽道界線次數（例如 2/3）與自己的罰時；計時賽顯示下一面獎牌的目標時間，這一圈不算時改成提示。 */
    private static void limits(RaceSession S, CarState p, boolean tt) {
        String t = S.formOn() || S.tut ? "" : tt ? p.laps >= 0 && !p.lapValid ? "界線 · 這一圈不計" : S.race.quali ? QualiView.goal(p) : MedalView.goal(p.nLaps) : "界線 " + (int) Math.min(p.tlN, 99) + (S.race.rules.lv().free == com.grid2026.race.Judge.WARN ? " · 只警告" : "/" + S.race.rules.lv().free) + (S.race.mustPit > 0 ? " · 進站 " + S.race.stops + "/" + S.race.mustPit : "") + (p.penalty > 0 ? " · 罰 +" + Standings.num(p.penalty) + " 秒" : "");
        int lv = tt ? p.laps >= 0 && !p.lapValid ? 2 : 0 : p.tlN >= S.race.rules.lv().free || p.penalty > 0 ? 2 : p.tlN > 0 || S.race.pitDue() && p.laps >= 1 ? 1 : 0;
        if ((t + lv).equals(lastTl)) return;
        lastTl = t + lv;
        Dom.El e = $("tlCnt");
        boolean ch = e.isHidden() != t.isEmpty();
        e.setTextContent(t);
        e.setClassName(lv == 2 ? "hot" : lv == 1 ? "warm" : "");
        e.setHidden(t.isEmpty());
        if (ch) TouchLayout.schedule();
    }

    /** 3.6：計時面板裡跟幽靈車的即時差距；還沒開始計時時只列出它的圈速。 */
    private static void ghostRow(RaceSession S) {
        Dom.El g = $("gDelta");
        com.grid2026.race.Ghost gh = S.chase();
        boolean on = S.ghostMode() && gh != null && com.grid2026.render.GhostCar.enabled();
        if (g.isHidden() == on) {
            g.setHidden(!on);
            TouchLayout.schedule(); // 面板高度變了
        }
        if (!on) return;
        double d = S.ghostDelta();
        boolean ok = !Double.isNaN(d);
        $("gDelT").setTextContent((gh.friend ? gh.name : "幽靈車") + " " + Fmt.lap(gh.lap));
        $("gDel").setTextContent(ok ? (d < 0 ? "−" : "+") + Js.fixed(Math.abs(d), 2) : "—");
        g.setClassName(!ok || Math.abs(d) < 0.005 ? "" : d < 0 ? "lead" : "lag");
    }
}
