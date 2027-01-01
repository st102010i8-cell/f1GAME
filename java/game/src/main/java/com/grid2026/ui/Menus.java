package com.grid2026.ui;

import com.grid2026.render.Night;
import com.grid2026.audio.Engine;
import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.car.Phy;
import com.grid2026.car.Team;
import com.grid2026.energy.Ers;
import com.grid2026.race.CarNumber;
import com.grid2026.race.Options;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.track.TrackGeo;
import com.grid2026.tyre.Tyres;
import com.grid2026.util.Fmt;
import com.grid2026.util.JsMath;

/**
 * 選車隊與選賽道畫面（原 js/screens.js 的前半與 js/track-preview.js 的面板部分）：
 * 車隊按鈕、所選車隊的性能條（換車隊時從舊值緩動到新值）、車手名稱、車輛調校摘要；
 * 賽道清單（線形小圖、難度星等）、所選賽道的資訊（線形從起跑線畫起、數字緩動）、比賽設定（模式、圈數、計時賽起點、
 * 對手強度、時段、暖胎圈、起跑輪胎）。選擇存回與原版相同的 localStorage key。
 */
public final class Menus {
    private Menus() {
    }

    // ================= 車隊 =================
    /** 性能條：名稱、算法、滿分（原 STAT_DEF）。 */
    private static final String[] STAT_N = {"動力", "下壓力", "綜合"};

    private static double statVal(Team t, int k) {
        return k == 0 ? JsMath.round(t.power * 1000 - 900) : k == 1 ? JsMath.round(t.grip * 1000 - 900) : JsMath.round(t.pace * 1000 - 860);
    }

    private static double statMax(int k) {
        return k == 2 ? 112 : 100;
    }

    private static Dom.El[] bars, vals;
    private static final double[] stFrom = new double[3], stTo = new double[3], stCur = new double[3];
    private static double stT = 1, stD = 0.4;

    /** 安裝（啟動時一次）。 */
    static void install() {
        Dom.El teams = Dom.byId("teams");
        for (int i = 0; i < Team.ALL.length; i++) {
            final int ti = i;
            Team t = Team.ALL[i];
            Dom.El b = Dom.create("button");
            b.setAttribute("type", "button");
            b.setClassName("team");
            b.setAttribute("id", "team-" + t.code);
            b.setAttribute("aria-pressed", String.valueOf(i == Options.team));
            b.getStyle().setProperty("--tc", t.base);
            long pw = (long) JsMath.round(t.power * 1000 - 900), gr = (long) JsMath.round(t.grip * 1000 - 900);
            b.setInnerHTML("<span class=\"sw\" style=\"background:" + t.base + "\"><i style=\"background:" + t.acc + "\"></i></span><span><div class=\"tn\">" + t.name
                    + "</div><div class=\"tm\">" + t.tilt + "</div><div class=\"tbars\"><span>動力<i><b style=\"width:" + pw + "%\"></b></i></span><span>下壓力<i><b style=\"width:" + gr
                    + "%\"></b></i></span></div><div class=\"tv\">♪ " + Engine.VOICE_NOTE[i] + "</div></span><span class=\"tp\">對應積分 P" + t.rank + "<b>" + t.pts + " 分</b></span>");
            Dom.on(b, "click", e -> pickTeam(ti), false);
            teams.appendChild(b);
        }
        // 車手名稱：照打的存，畫面上一律經過 normalizePlayerName
        Dom.El inp = Dom.byId("pName");
        String nm = Storage.get("grid26.name");
        inp.setValue(nm == null ? "" : nm);
        Dom.on(inp, "input", e -> {
            Storage.set("grid26.name", firstCodePoints(inp.getValue(), 16));
            renderCtaSum();
        }, false);
        Dom.on(inp, "blur", e -> {
            if (inp.getValue().trim().isEmpty()) {
                inp.setValue("");
                Storage.set("grid26.name", "");
            }
            renderCtaSum();
        }, false);
        Dom.on(Dom.byId("goSetup"), "click", e -> SettingsView.open("menu", "setup"), false);
        Dom.on(Dom.byId("goSetup2"), "click", e -> SettingsView.open("trackScreen", "setup"), false);
        // 車庫的聲音按鈕
        Dom.on(Dom.byId("engBtn"), "click", e -> {
            Engine.setMuted(!Engine.muted);
            renderEngBtn();
            Game.toast(Engine.muted ? "引擎聲 關" : "引擎聲 開 · " + Engine.VOICE_NOTE[Options.team]);
        }, false);
        {
            Dom.El rb = Dom.byId("revBtn");
            Engine.onRevStop = () -> rb.getClassList().remove("on");
            Dom.on(rb, "pointerdown", e -> {
                e.preventDefault();
                Engine.revDown();
                renderEngBtn();
                rb.getClassList().add("on");
            }, false);
            Dom.on(rb, "pointerup pointercancel pointerleave lostpointercapture", e -> {
                Engine.revHold = false;
                rb.getClassList().remove("on");
            }, false);
            Dom.on(rb, "contextmenu", e -> e.preventDefault(), false);
        }
        renderEngBtn();
        // 賽道清單
        Dom.El trks = Dom.byId("trks");
        for (int i = 0; i < TrackDefs.ALL.length; i++) {
            final int k = i;
            TrackDef d = TrackDefs.ALL[i];
            Dom.El b = Dom.create("button");
            b.setAttribute("type", "button");
            b.setClassName("trk");
            b.setAttribute("id", "trk-" + d.id);
            b.setAttribute("aria-pressed", String.valueOf(i == Options.track));
            Dom.El cv = Dom.create("canvas");
            cv.setWidth(144);
            cv.setHeight(108);
            drawOutline(cv, d);
            Dom.El info = Dom.create("span");
            info.setInnerHTML("<div class=\"n" + (d.name.length() >= 15 ? " long" : "") + "\">" + d.name + "</div><div class=\"c\">" + d.zh + " · " + d.country
                    + "</div><div class=\"m\"><span class=\"stars\">" + stars(d.diff) + "</span>" + Js.fixed(d.km, 3) + " km</div>");
            b.appendChild(cv);
            b.appendChild(info);
            Dom.on(b, "click", e -> pickTrack(k), false);
            trks.appendChild(b);
        }
        // 比賽設定
        segBind("optMode", v -> {
            Options.mode = v;
            Storage.set("grid26.mode", v);
            renderMode();
        });
        segBind("optTT", v -> {
            Options.ttStart = v;
            Storage.set("grid26.ttStart", v);
            renderMode();
        });
        segBind("optForm", v -> {
            Options.form = v;
            renderForm();
        });
        segBind("optLaps", v -> {
            Options.laps = (int) JsMath.parse(v);
            renderTyrePick(); // 變天的預報跟著圈數
            Storage.set("grid26.laps", v);
            QuickStart.render();
            Dom.byId("raceKm").setTextContent(raceKm(TrackDefs.ALL[Options.track]));
        });
        segBind("optDiff", v -> {
            Options.diff = JsMath.parse(v);
            renderDiff();
        });
        segBind("optCars", v -> {
            Options.cars = "10".equals(v) ? 10 : 12;
            renderCars();
        });
        segBind("optTod", v -> {
            Options.tod = v;
            Storage.set("grid26.tod", v);
            renderTod();
            if (Game.track != null) Night.apply();
        });
        segBind("optWx", v -> {
            if ("mix".equals(v)) com.grid2026.race.Sky.roll(); // 每按一次換一個預報
            Options.wx = v;
            Storage.set("grid26.wx", v);
            fitTyres();
            renderTod();
            if (Game.track != null) Night.apply();
        });
        segBind("optTyre", v -> {
            Settings.setU("tyre", v);
            if (Options.tt() && Options.wxLevel() > 0 && !CareerView.isOpen()) {
                // 計時賽的雨天只改畫面：起跑和進站都用選的乾胎；存檔裡的雨胎留給正賽（Tyres.pick）
                for (String k : new String[] {"tyre", "pitTyre", "pitTyre2"}) {
                    Storage.set("grid26.dry." + k, v);
                    Settings.setU(k, Tyres.COMP[com.grid2026.car.Phy.bestComp(Options.wxLevel())]);
                }
            } else if (!CareerView.isOpen()) { // 生涯總部另外選進站的輪胎，不要跟著改（4.0.0-alpha.97）
                // 起跑輪胎不適合路面（濕地選乾胎、乾地選雨胎）時，進站換上適合的，照無線電說的進站才有用（4.0.0-alpha.98）
                int wet = Options.wxLevel();
                String pit = Tyres.index(v) >= Tyres.RAIN == wet > 0 ? v : Tyres.COMP[com.grid2026.car.Phy.bestComp(wet)];
                Settings.setU("pitTyre", pit);
                Settings.setU("pitTyre2", pit);
            }
            Settings.save();
            renderTyrePick();
            Garage.tyre();
        });
        renderForm();
        renderDiff();
        renderCars();
        Dom.on(Dom.byId("tdTabInfo"), "click", e -> tdTab("info"), false);
        Dom.on(Dom.byId("tdTabSet"), "click", e -> tdTab("set"), false);
        // 方向鍵在兩個分頁之間切換（一般分頁列的鍵盤操作）
        Dom.on(Dom.byId("tdTabInfo").getParentElement(), "keydown", e -> {
            if (!"ArrowLeft".equals(e.getKey()) && !"ArrowRight".equals(e.getKey())) return;
            e.preventDefault();
            String t = "info".equals(tdTabNow) ? "set" : "info";
            tdTab(t);
            Dom.byId("info".equals(t) ? "tdTabInfo" : "tdTabSet").focus();
        }, false);
        chInfo = Flow.chan("tdInfo", false, Dom.byId("tdPaneInfo"));
        chSet = Flow.chan("tdSet", false, Dom.byId("tdPaneSet"));
        Flow.set(chSet, 0);
        Dom.byId("tdPaneSet").getStyle().setProperty("visibility", "hidden");
        renderStats();
        renderSetupSummary();
    }

    static String firstCodePoints(String v, int n) {
        int[] cps = v.codePoints().limit(n).toArray();
        return new String(cps, 0, cps.length);
    }

    /** 點車隊：同一隊再點一次是試聽（原 team 按鈕的 onclick）。 */
    static void pickTeam(int i) {
        if (Options.team == i) {
            Engine.silence();
            Engine.preview();
            return;
        }
        Options.team = i;
        Storage.set("grid26.team", String.valueOf(i));
        Dom.El teams = Dom.byId("teams");
        for (int k = 0; k < teams.getChildElementCount(); k++) Dom.child(teams, k).setAttribute("aria-pressed", String.valueOf(k == i));
        renderStats();
        Engine.silence();
        Garage.team(i);
        Game.markTeam();
        Engine.preview();
    }

    static void renderEngBtn() {
        Dom.El b = Dom.byId("engBtn");
        b.setTextContent(Engine.muted ? "引擎聲：關" : "引擎聲：開");
        b.setAttribute("aria-pressed", String.valueOf(!Engine.muted));
    }

    /** 所選車隊的面板（只建一次，之後只換文字；性能條用 scaleX 緩動，版面不會動；原 renderStats）。 */
    public static void renderStats() {
        Team t = Team.ALL[Options.team];
        Dom.byId("selName").setTextContent(t.name.toUpperCase() + " · #" + CarNumber.mine(t));
        Dom.byId("selSw").getStyle().setProperty("background", "linear-gradient(180deg," + t.base + " 0 62%," + t.acc + " 62% 100%)");
        if (bars == null) {
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < 3; k++)
                b.append("<div class=\"stat\"><span class=\"sl\">").append(STAT_N[k]).append("</span><div class=\"t\"><div class=\"f\"></div></div><span class=\"v\"><b></b><i>/")
                        .append((long) statMax(k)).append("</i></span></div>");
            b.append("<div class=\"kvgrid\" style=\"margin-top:12px\">");
            String[][] kv = {{"軸距", "3,400", "mm"}, {"車寬", "1,900", "mm"}, {"最低重量", "768", "kg"}, {"動力", "400 + 350", "kW"}, {"變速箱", "8", "速"}, {"電池可用", "4.0", "MJ"}};
            for (String[] r : kv) b.append("<div><span>").append(r[0]).append("</span><b>").append(r[1]).append("<i>").append(r[2]).append("</i></b></div>");
            b.append("</div>");
            Dom.El st = Dom.byId("stats");
            st.setInnerHTML(b.toString());
            bars = new Dom.El[3];
            vals = new Dom.El[3];
            for (int k = 0; k < 3; k++) {
                Dom.El row = Dom.child(st, k);
                bars[k] = Dom.query(row, ".f");
                vals[k] = Dom.query(row, ".v b");
                stCur[k] = stTo[k] = statVal(t, k) / statMax(k);
                bars[k].getStyle().setProperty("transform", "scaleX(" + Js.fixed(stCur[k], 4) + ")");
            }
        }
        for (int k = 0; k < 3; k++) {
            double v = statVal(t, k);
            vals[k].setTextContent(String.valueOf((long) v));
            stFrom[k] = stCur[k];
            stTo[k] = v / statMax(k);
        }
        stT = 0;
        stD = Flow.motion() ? 0.4 : 0.2;
        Dom.byId("selNote").setInnerHTML("<span class=\"selVoice\">♪ 引擎聲：" + Screens.esc(Engine.VOICE_NOTE[Options.team]) + "</span>對應 2026 車隊積分榜第 " + t.rank + " 名（"
                + t.pts + " 分，巴西站後）。動力與下壓力的取捨是遊戲平衡設定。");
        renderCtaSum();
        NumberView.render();
        Dom.byId("mTeam").setInnerHTML("<span class=\"selSw\" style=\"background:linear-gradient(180deg," + t.base + " 0 62%," + t.acc + " 62% 100%)\"></span><div class=\"mtx\"><div class=\"mtn\">"
                + Screens.esc(t.name) + " <span>#" + CarNumber.mine(t) + "</span></div><div class=\"mtm\">" + Screens.esc(t.tilt) + "</div><div class=\"mtv\">♪ "
                + Screens.esc(Engine.VOICE_NOTE[Options.team]) + "</div></div><div class=\"mtp\">P" + t.rank + "<b>" + t.pts + " 分</b></div>");
    }

    /** 每格：性能條與賽道數字的緩動、賽道線形的載入線（原 tickStats、tdStatsTick、tdOutlineTick）。 */
    public static void tick(double dt) {
        if (bars != null && stT < stD) {
            stT = Math.min(stD, stT + dt);
            double k = Flow.ezIO3(stT / stD);
            for (int i = 0; i < 3; i++) {
                stCur[i] = stFrom[i] + (stTo[i] - stFrom[i]) * k;
                bars[i].getStyle().setProperty("transform", "scaleX(" + Js.fixed(stCur[i], 4) + ")");
            }
        }
        tdStatsTick(dt);
        olTick(dt);
    }

    static void renderCtaSum() {
        Team t = Team.ALL[Options.team];
        Dom.byId("ctaSum").setInnerHTML("已選 <b>" + Screens.esc(t.name) + " #" + CarNumber.mine(t) + "</b> · 車手 <b>" + Screens.esc(Settings.playerName()) + "</b>");
    }

    /** 車輛調校摘要（原 renderSetupSummary）。 */
    public static void renderSetupSummary() {
        double df = Settings.un("df");
        String g = Settings.u("gearing");
        int m = (int) Settings.un("mode");
        String[][] rows = {{"下壓力", (df > 0 ? "+" : "") + num(df)}, {"齒比", "short".equals(g) ? "短" : "long".equals(g) ? "長" : "標準"}, {"煞車平衡", num(Settings.un("bias")) + "% 前"},
                {"電能模式", Ers.NAME[m] + " · " + (long) Ers.KW[m] + " kW"}, {"變速箱", "auto".equals(Settings.a("gearbox")) ? "自動" : "手動"}, {"能量回收", "×" + num(Settings.un("charge"))}};
        StringBuilder b = new StringBuilder();
        for (String[] r : rows) b.append("<div><span>").append(r[0]).append("</span><b>").append(r[1]).append("</b></div>");
        Dom.byId("setupSum").setInnerHTML(b.toString());
    }

    static String num(double v) {
        return v == Math.floor(v) && Math.abs(v) < 1e15 ? String.valueOf((long) v) : String.valueOf(v);
    }

    // ================= 賽道 =================
    private static String stars(int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append('★');
        b.append("<i>");
        for (int i = n; i < 5; i++) b.append('★');
        return b.append("</i>").toString();
    }

    /** 清單裡的小線形圖（原 drawOutline，big = false）。 */
    static void drawOutline(Dom.El cv, TrackDef def) {
        Canvas2D.Ctx c = Canvas2D.ctx(cv);
        double[] pts = TrackGeo.pts(def.id);
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < pts.length; i += 2) {
            x0 = Math.min(x0, pts[i]);
            x1 = Math.max(x1, pts[i]);
            z0 = Math.min(z0, pts[i + 1]);
            z1 = Math.max(z1, pts[i + 1]);
        }
        double W = 144, H = 108, pad = 6, sc = Math.min((W - pad * 2) / (x1 - x0), (H - pad * 2) / (z1 - z0)), ox = (W - (x1 - x0) * sc) / 2, oz = (H - (z1 - z0) * sc) / 2;
        c.clearRect(0, 0, W, H);
        c.setLineJoin("round");
        c.setLineCap("round");
        c.beginPath();
        for (int i = 0; i < pts.length; i += 2) {
            double x = ox + (pts[i] - x0) * sc, y = oz + (pts[i + 1] - z0) * sc;
            if (i != 0) c.lineTo(x, y);
            else c.moveTo(x, y);
        }
        c.closePath();
        // 淺色線下面墊一道深色邊，亮的背景上也看得清楚（選賽道畫面沒有面板底色）
        c.setStrokeStyle("rgba(0,0,0,.55)");
        c.setLineWidth(5);
        c.stroke();
        c.setStrokeStyle("#e8edf3");
        c.setLineWidth(2.2);
        c.stroke();
        double sx = ox + (pts[0] - x0) * sc, sy = oz + (pts[1] - z0) * sc, nx = ox + (pts[2] - x0) * sc, ny = oz + (pts[3] - z0) * sc;
        double a = Math.atan2(ny - sy, nx - sx), r = 5;
        c.save();
        c.translate(sx, sy);
        c.rotate(a);
        c.setFillStyle("#f2b33d");
        c.beginPath();
        c.moveTo(r, 0);
        c.lineTo(-r * 0.8, -r * 0.7);
        c.lineTo(-r * 0.8, r * 0.7);
        c.closePath();
        c.fill();
        c.restore();
    }

    static final String[] DIFF_LBL = {"", "入門", "簡單", "中等", "困難", "極難"};

    /** 比賽距離：圈數 × 一圈，減掉計時線到起跑線那一段（原 raceKm）。 */
    static String raceKm(TrackDef d) {
        return Js.fixed(d.km * Options.laps - d.grid / 1000, 1) + " km";
    }

    /** 點賽道：只換目標，預覽畫面淡出、建好最後選的那一條再淡入（原 tpPick）。 */
    static void pickTrack(int i) {
        if (i == Options.track && TrackPreview.want == i) return;
        Options.track = i;
        if (!Tutorial.saving()) Storage.set("grid26.track", TrackDefs.ALL[i].id);
        QuickStart.render();
        TrackPreview.want = i;
        TrackPreview.calm = 0;
        renderTrackDetail();
        olStart(TrackDefs.ALL[i]);
        if (TrackPreview.on) TrackPreview.request(false);
    }

    /** 所選賽道的文字與數字（原 renderTrackDetail）。 */
    public static void renderTrackDetail() {
        TrackDef def = TrackDefs.ALL[Options.track];
        renderTod();
        Dom.El trks = Dom.byId("trks");
        for (int k = 0; k < trks.getChildElementCount(); k++) {
            Dom.El e = Dom.child(trks, k);
            String on = String.valueOf(k == Options.track);
            if (!on.equals(e.getAttribute("aria-pressed"))) e.setAttribute("aria-pressed", on);
        }
        Dom.byId("tdRank").setTextContent("難度 " + (Options.track + 1) + " / " + TrackDefs.ALL.length + " · " + DIFF_LBL[def.diff]);
        Dom.byId("tdName").setTextContent(def.name);
        Dom.byId("tdRef").setTextContent(def.zh + " · " + def.country);
        Dom.byId("tdDesc").setTextContent(def.desc);
        tdStatsTo(def, TrackPreview.on);
        if (!TrackPreview.on || olDef != def) olFull();
        Dom.byId("raceKm").setTextContent(raceKm(def));
        renderMode();
        MedalView.render();
    }

    // ---- 一排選項按鈕（原 seg／segSync） ----
    interface Pick {
        void pick(String v);
    }

    private static void segBind(String id, Pick p) {
        Dom.El el = Dom.byId(id);
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            Dom.on(b, "click", e -> {
                p.pick(b.getAttribute("data-v"));
                segSyncAll();
            }, false);
        }
    }

    private static void segSync(String id, String cur) {
        Dom.El el = Dom.byId(id);
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            String v = b.getAttribute("data-v");
            boolean on = cur != null && (cur.equals(v) || (Js.parseFloat(cur) == Js.parseFloat(v)));
            String s = String.valueOf(on);
            if (!s.equals(b.getAttribute("aria-pressed"))) b.setAttribute("aria-pressed", s);
        }
    }

    /** 選項按鈕與目前的 Options 一致（引導的建議設定也會用到）。 */
    public static void segSyncAll() {
        segSync("optMode", Options.mode);
        segSync("optTT", Options.ttStart);
        segSync("optForm", Options.form);
        segSync("optLaps", String.valueOf(Options.laps));
        segSync("optDiff", Js.numStr(Options.diff));
        segSync("optCars", String.valueOf(Options.cars));
    }

    /** 出賽車數（3.4）：說明文字、存檔。 */
    static void renderCars() {
        segSync("optCars", String.valueOf(Options.cars));
        Dom.byId("carsNote").setTextContent(Options.cars == 12 ? "六個車隊各兩台。手機覺得卡可以改成 10 台。"
                : "少掉電腦車裡最慢的一個車隊（不會是你的車隊），手機上比較順。");
        Storage.set("grid26.cars", String.valueOf(Options.cars));
    }

    private static final double[] DIFF_K = {0.88, 0.92, 0.95, 0.975, 0.99, 1.005, 1.02};
    static final String[] DIFF_NOTE = {"AI 約慢 12%，會早煞車、出彎保守。適合第一次上手。", "AI 約慢 8%。", "AI 約慢 5%，用自動變速也追得上。", "接近真實車隊差距，前段車隊略快於你。",
            "頂尖車隊幾乎跑到極限，需要穩定的煞車點。", "AI 跑在理論極限，需要善用直道模式與 Overtake。", "AI 超出一般極限，排位第 8 起跑幾乎要完美才拿得到領獎台。"};

    static void renderDiff() {
        String n = "";
        for (int i = 0; i < DIFF_K.length; i++) if (DIFF_K[i] == Options.diff) n = DIFF_NOTE[i];
        Dom.byId("diffNote").setTextContent(n);
        Storage.set("grid26.diff", Js.numStr(Options.diff));
    }

    /** 暖胎圈三個選項的說明（原 FORM_NOTE）。 */
    static String formNote(String f) {
        return "self".equals(f) ? "從發車格出發，自己開一圈暖胎圈（約一般圈速的 55%），跟著前車不可超車，左右擺動車身可以加快暖胎；回到起跑直道停進自己的發車格，全部停好才開始五盞紅燈。在路上停太久（15 秒）會先倒數 5 秒、再暫時交給電腦帶跑，踩油門就能接手。"
                : "auto".equals(f) ? "電腦幫你開完整圈暖胎圈並停進發車格，你只要看；途中踩油門、點一下畫面或按「接手」就可以自己開。" : "skip".equals(f) ? "直接從發車格起跑（和以前一樣）。" : "";
    }

    static void renderForm() {
        String f = Options.form;
        Dom.byId("formNote").setTextContent(formNote(f));
        Storage.set("grid26.form", f);
    }

    /** 天氣改變：輪胎換成適合的（濕路面 = 雨胎；放晴時雨胎換回原本的乾胎），之後還可以自己改（4.0.0-alpha.96）。 */
    static void fitTyres() {
        int wet = Options.wxLevel();
        for (String k : new String[] {"tyre", "pitTyre", "pitTyre2"}) {
            String u = Settings.u(k);
            boolean rain = Tyres.index(u) >= Tyres.RAIN;
            if (wet > 0 && !rain) Storage.set("grid26.dry." + k, u); // 記得原本的乾胎
            if (wet > 0) Settings.setU(k, Tyres.COMP[com.grid2026.car.Phy.bestComp(wet)]);
            else if (rain) Settings.setU(k, Tyres.dry(k));
        }
        Settings.save();
        Storage.set("grid26.wxTyre", "1");
        renderTyrePick();
        Screens.renderPause();
        Garage.tyre();
    }

    /** 以前就選了下雨或濕地（那時只改畫面）的人：第一次替他換成雨胎，不會一上場就打滑。 */
    static void fitOnce() {
        if (Options.dayTyre != null || Storage.get("grid26.wxTyre") != null) return;
        Storage.set("grid26.wxTyre", "1");
        if (Options.wxLevel() > 0) fitTyres();
    }

    /** 時段：依賽道（每條賽道有自己的預設）、或自己選清晨／白天／黃昏／夜間（4.0.0-alpha.3；只影響畫面）。 */
    static void renderTod() {
        fitOnce();
        TrackDef def = TrackDefs.ALL[Options.track];
        Dom.El el = Dom.byId("optTod");
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            String v = b.getAttribute("data-v");
            b.setAttribute("aria-pressed", String.valueOf(v.equals(Options.tod)));
            b.setHidden(!com.grid2026.render.Look.on && ("dawn".equals(v) || "dusk".equals(v))); // 原本的畫法只有白天與夜間
        }
        Dom.El wx = Dom.byId("optWx");
        for (int i = 0; i < wx.getChildElementCount(); i++) {
            Dom.El b = Dom.child(wx, i);
            b.setAttribute("aria-pressed", String.valueOf(b.getAttribute("data-v").equals(Options.wx)));
        }
        Dom.byId("todLbl").setTextContent("這條賽道預設" + com.grid2026.render.Atmos.NAME[com.grid2026.render.Look.on ? com.grid2026.render.Atmos.preset(def) : def.night ? 3 : 1]);
    }

    /** 正賽／計時賽的選項與說明（原 renderMode）。 */
    public static void renderMode() {
        boolean tt = Options.tt();
        Dom.byId("ttOpts").setHidden(!tt);
        Dom.byId("raceOpts").setHidden(tt);
        Dom.byId("raceLaps").setHidden(tt);
        Dom.byId("formOpts").setHidden(tt);
        Dom.byId("formNote").setHidden(tt);
        Dom.byId("tdPaneSet").getClassList().toggle("tt", tt);
        String key = com.grid2026.save.Leaderboard.ttKey();
        double rec = Js.parseFloat(Storage.get(key));
        if (Double.isNaN(rec)) rec = 0; // TeaVM 會把比較反過來寫，NaN 要先處理
        String recBy = Settings.normalizePlayerName(Storage.get(key + ".name"));
        Dom.byId("ttNote").setTextContent(("pit".equals(Options.ttStart) ? "從你的維修站出發，跑一圈暖胎圈，過起跑線開始計時。維修道限速 80 km/h。" : "直接在起跑線前以比賽速度進場，過線就開始計時。")
                + (rec != 0 ? " 這條賽道的紀錄：" + Fmt.lap(rec) + "（" + recBy + "）" : " 這條賽道還沒有紀錄。") + "判罰固定用最嚴的：四輪一超出白線，這一圈就不計。");
        Dom.byId("go").setTextContent(tt ? "開始計時" : "上場");
        renderTyrePick();
        segSyncAll();
        SeasonView.render();
    }

    /** 一種輪胎的說明，數字跟著賽道用的配方（hard = 硬胎是 C 幾）。 */
    static String tyreNote(String t, int hard) {
        int k = Tyres.index(t), wet = Options.wet(), best = com.grid2026.car.Phy.bestComp(wet);
        if (wet > 0 || k >= Tyres.RAIN) {
            long low = Math.round((1 - com.grid2026.car.Phy.grip(k, hard, wet) / com.grid2026.car.Phy.grip(best, hard, wet)) * 100);
            double wr = Math.round(com.grid2026.car.Phy.wear(k, hard, wet) / com.grid2026.car.Phy.wear(best, hard, wet) * 10) / 10.0;
            return Tyres.label(k, hard) + "：" + (wet == 0 ? "雨天用的。路面是乾的，抓地力比中性胎低 " + low + "%，磨耗是 " + wr + " 倍。"
                    : k == best ? (wet == 1 ? "雨後濕地" : "下雨") + "最適合的輪胎。" : k < Tyres.RAIN ? "路面是濕的會打滑，抓地力比" + Tyres.NAME[best] + "低 " + low + "%。"
                    : "抓地力比" + Tyres.NAME[best] + "低 " + low + "%，磨耗是 " + wr + " 倍。");
        }
        long g = Math.round((com.grid2026.car.Phy.compGrip(k, hard) / com.grid2026.car.Phy.compGrip(1, hard) - 1) * 100);
        double w = Math.round(com.grid2026.car.Phy.compWear(k, hard) / com.grid2026.car.Phy.compWear(1, hard) * 10) / 10.0;
        return Tyres.NAME[k] + " " + Tyres.code(k, hard) + "：" + (k == 1 ? "抓地力與壽命均衡。" : k == 0 ? "抓地力比中性胎高 " + g + "%，但磨耗是 " + w + " 倍。" : "抓地力比中性胎低 " + -g + "%，磨耗只有 " + w + " 倍。");
    }

    /** 輪胎按鈕寫上這條賽道的級別（C1 最硬、C5 最軟）；雨胎計時賽用不到，藏起來（生涯總部 cr 開頭的一律顯示）。 */
    static void tyreLabels(String id, int hard) {
        Dom.El el = Dom.byId(id);
        for (int i = 0; i < Tyres.COMP.length; i++) {
            Dom.El b = Dom.child(el, i);
            b.setTextContent(Tyres.label(i, hard));
            b.setHidden(i >= Tyres.RAIN && Options.tt() && !id.startsWith("cr"));
        }
    }

    /** 起跑輪胎（選賽道畫面；暫停選單的那一組在 Screens）。 */
    static void renderTyrePick() {
        String ty = Tyres.pick("tyre");
        Dom.byId("wxNote").setTextContent(Options.tt() ? !com.grid2026.render.Look.on ? "舊版畫面看不到雨" : "計時賽只改畫面，抓地力不變"
                : Options.mix() ? com.grid2026.race.Sky.forecast(Options.track, Options.laps)
                : !com.grid2026.render.Look.on ? "舊版畫面看不到雨，路面一樣會滑" : "濕路面會滑，要用雨胎");
        Dom.El el = Dom.byId("optTyre");
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            b.setAttribute("aria-pressed", String.valueOf(b.getAttribute("data-v").equals(ty)));
        }
        tyreLabels("optTyre", Tyres.hard());
        Dom.byId("tyreNote").setTextContent(tyreNote(ty, Tyres.hard()) + (Options.tt() ? "計時賽每條賽道都用 C2 到 C4。" : Options.wet() > 0 || Tyres.index(ty) >= Tyres.RAIN ? "" : "級別從 C1（最硬）到 C5（最軟），每條賽道用其中三級。"));
    }

    // ---- 面板的兩個分頁：短暫交叉淡化，面板高度不變（原 tdTabSet） ----
    private static String tdTabNow = "info";
    private static Flow.Chan chInfo, chSet;

    static void tdTab(String t) {
        if (t.equals(tdTabNow)) return;
        tdTabNow = t;
        boolean m = Flow.motion();
        final boolean info = "info".equals(t);
        Flow.Chan on = info ? chInfo : chSet, off = info ? chSet : chInfo;
        Dom.byId("tdTabInfo").setAttribute("aria-selected", String.valueOf(info));
        Dom.byId("tdTabSet").setAttribute("aria-selected", String.valueOf(!info));
        Dom.El pOn = Dom.byId(info ? "tdPaneInfo" : "tdPaneSet"), pOff = Dom.byId(info ? "tdPaneSet" : "tdPaneInfo");
        pOn.getStyle().removeProperty("visibility");
        Flow.anim(off, 0, 0, 0, m ? 0.14 : 0.2, 0, () -> {
            if (tdTabNow.equals(info ? "set" : "info")) return; // 又切回來了
            pOff.getStyle().setProperty("visibility", "hidden");
        });
        Flow.anim(on, 1, 0, 0, 0.2, m ? 0.06 : 0, null);
    }

    /** 引導會切到某個分頁。 */
    public static void tdTabForce(String t) {
        tdTab(t);
    }

    public static String tdTabNow() {
        return tdTabNow;
    }

    // ---- 面板裡的數字從舊賽道緩動到新賽道（原 TD_TW） ----
    /** 每條賽道的直道模式區段數與高低差（m），賽道還沒載入前顯示用；載入時用真的數字更新（原 TP_STAT）。 */
    private static final String[] TPS_ID = {"park", "at-1969", "it-1922", "bh-2002", "es-1991", "ca-1978", "gb-1948", "br-1940", "be-1925", "hu-1986", "jp-1962", "es-2026", "mc-1929",
            "us-2012", "nl-1948", "az-2016", "sg-2008", "sa-2021"};
    private static final int[][] TPS = {{2, 14}, {3, 63}, {4, 12}, {4, 16}, {2, 23}, {2, 5}, {4, 11}, {2, 43}, {2, 102}, {3, 35}, {2, 40}, {2, 13}, {0, 41}, {3, 33}, {2, 6}, {3, 34},
            {4, 4}, {3, 3}};

    private static int[] tpStat(String id) {
        for (int i = 0; i < TPS_ID.length; i++) if (TPS_ID[i].equals(id)) return TPS[i];
        return new int[] {0, 0};
    }

    /** 賽道資料載入後：用真的數字更新（原 tpStatFix）。 */
    public static void tpStatFix(TrackData T) {
        if (T == null) return;
        String id = T.def.id;
        int[] now = {T.zoneA.length, (int) JsMath.round(T.hrange)};
        int k = -1;
        for (int i = 0; i < TPS_ID.length; i++) if (TPS_ID[i].equals(id)) k = i;
        int[] was = k >= 0 ? TPS[k] : null;
        if (k >= 0) TPS[k] = now;
        if (TrackDefs.ALL[Options.track] == T.def && (was == null || was[0] != now[0] || was[1] != now[1])) tdStatsTo(T.def, false);
        MedalView.render(); // 4.0.0-alpha.107：賽道載入後就算得出目標時間，沒跑過的賽道也看得到
    }

    private static Dom.El[] twEl;
    private static double[] twFrom = new double[5], twTo = new double[5], twCur = new double[5];
    private static double twT = 1;
    private static final double TW_D = 0.4;
    private static String twBestBy = "";

    static void tdStatsTo(TrackDef def, boolean anim) {
        int[] st = tpStat(def.id);
        double rec = Js.parseFloat(Storage.get(com.grid2026.save.Leaderboard.ttKey(def.id)));
        if (Double.isNaN(rec)) rec = 0; // TeaVM 會把比較反過來寫，NaN 要先處理
        if (twEl == null) twEl = new Dom.El[] {Dom.byId("tsKm"), Dom.byId("tsTurns"), Dom.byId("tsZones"), Dom.byId("tsHr"), Dom.byId("tsBest")};
        double[] to = {def.km, def.turns, st[0], st[1], rec > 0 ? rec : 0};
        twBestBy = rec > 0 ? Settings.normalizePlayerName(Storage.get(com.grid2026.save.Leaderboard.ttKey(def.id) + ".name")) : "";
        // 從「還沒有紀錄」或變成「還沒有紀錄」不緩動：圈速直接換
        boolean instant = !anim || !Flow.motion();
        twFrom = twCur.clone();
        twTo = to;
        if (!(twFrom[4] > 0 && to[4] > 0)) twFrom[4] = to[4];
        twT = instant ? TW_D : 0;
        if (instant) twCur = to.clone();
        tdStatsWrite();
    }

    private static void tdStatsWrite() {
        if (twEl == null) return;
        double[] c = twCur;
        twEl[0].setTextContent(Js.fixed(c[0], 3) + " km");
        twEl[1].setTextContent(String.valueOf((long) JsMath.round(c[1])));
        twEl[2].setTextContent((long) JsMath.round(c[2]) + " 段");
        twEl[3].setTextContent((long) JsMath.round(c[3]) + " m");
        twEl[4].setTextContent(c[4] > 0 ? Fmt.lap(c[4]) : "—");
        Dom.El by = Dom.byId("tsBestBy");
        String s = twTo[4] > 0 ? twBestBy : "這條賽道還沒有紀錄";
        if (!s.equals(by.getTextContent())) by.setTextContent(s);
    }

    private static void tdStatsTick(double dt) {
        if (twT >= TW_D) return;
        twT = Math.min(TW_D, twT + dt);
        double k = Flow.ezIO3(twT / TW_D);
        for (int i = 0; i < 5; i++) twCur[i] = twFrom[i] + (twTo[i] - twFrom[i]) * k;
        if (twT >= TW_D) twCur = twTo.clone();
        tdStatsWrite();
    }

    // ---- 面板的線形：從起跑線畫起，當作載入線（原 TD_OL） ----
    private static TrackDef olDef;
    private static float[] olP, olCum;
    private static double olLen = 1, olProg = 1, olDrawn = -1;
    private static int olN;

    private static void olPrep(TrackDef def) {
        Dom.El cv = Dom.byId("trkBig");
        double W = 640, H = 300;
        double[] pts = TrackGeo.pts(def.id);
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < pts.length; i += 2) {
            x0 = Math.min(x0, pts[i]);
            x1 = Math.max(x1, pts[i]);
            z0 = Math.min(z0, pts[i + 1]);
            z1 = Math.max(z1, pts[i + 1]);
        }
        double pad = 26, sc = Math.min((W - pad * 2) / (x1 - x0), (H - pad * 2) / (z1 - z0)), ox = (W - (x1 - x0) * sc) / 2, oz = (H - (z1 - z0) * sc) / 2;
        int n = pts.length / 2;
        float[] P = new float[(n + 1) * 2], cum = new float[n + 1];
        for (int k = 0; k <= n; k++) {
            int i = (k % n) * 2;
            P[k * 2] = (float) (ox + (pts[i] - x0) * sc);
            P[k * 2 + 1] = (float) (oz + (pts[i + 1] - z0) * sc);
            if (k > 0) cum[k] = (float) (cum[k - 1] + Math.hypot(P[k * 2] - P[k * 2 - 2], P[k * 2 + 1] - P[k * 2 - 1]));
        }
        olDef = def;
        olP = P;
        olCum = cum;
        olLen = cum[n];
        olN = n;
    }

    static void olStart(TrackDef def) {
        olPrep(def);
        olProg = Flow.motion() ? 0 : 1;
        olDrawn = -1;
        olDraw();
    }

    static void olFull() {
        TrackDef def = TrackDefs.ALL[Options.track];
        if (olDef != def) olPrep(def);
        if (olProg < 1 && !(TrackPreview.on && !TrackPreview.idle())) olProg = 1;
        olDrawn = -1;
        olDraw();
    }

    /** 線以固定速度前進（一圈 0.75 秒），但不會超過已經載入的部分，所以和場景一起完成。 */
    private static void olTick(double dt) {
        if (olDef == null || olProg >= 1) return;
        double cap = TrackPreview.outlineCap(olDef);
        olProg = Math.min(cap, olProg + dt / 0.75);
        if (Math.abs(olProg - olDrawn) > 0.001) olDraw();
    }

    private static void olDraw() {
        float[] P = olP;
        if (P == null) return;
        Canvas2D.Ctx c = Canvas2D.ctx(Dom.byId("trkBig"));
        olDrawn = olProg;
        c.clearRect(0, 0, 640, 300);
        double L = olLen * olProg;
        int k = 1;
        c.setLineJoin("round");
        c.setLineCap("round");
        c.beginPath();
        c.moveTo(P[0], P[1]);
        double hx = P[0], hy = P[1];
        for (; k <= olN && olCum[k] <= L; k++) c.lineTo(P[k * 2], P[k * 2 + 1]);
        if (k <= olN) {
            double t = (L - olCum[k - 1]) / Math.max(1e-6, olCum[k] - olCum[k - 1]);
            hx = P[k * 2 - 2] + (P[k * 2] - P[k * 2 - 2]) * t;
            hy = P[k * 2 - 1] + (P[k * 2 + 1] - P[k * 2 - 1]) * t;
            c.lineTo(hx, hy);
        } else c.closePath();
        c.setStrokeStyle("rgba(0,0,0,.5)");
        c.setLineWidth(11);
        c.stroke();
        c.setStrokeStyle("#f4f7fa");
        c.setLineWidth(3.6);
        c.stroke();
        if (olProg < 1) {
            Canvas2D.Gradient g = c.createRadialGradient(hx, hy, 0, hx, hy, 18);
            g.addColorStop(0, "rgba(242,179,61,.95)");
            g.addColorStop(1, "rgba(242,179,61,0)");
            c.setFillGradient(g);
            c.fillRect(hx - 18, hy - 18, 36, 36);
            c.setFillStyle("#fff");
            c.beginPath();
            c.arc(hx, hy, 3.4, 0, 7);
            c.fill();
        }
        double a = Math.atan2(P[5] - P[1], P[4] - P[0]);
        c.save();
        c.translate(P[0], P[1]);
        c.rotate(a);
        c.setFillStyle("#f2b33d");
        c.setStrokeStyle("rgba(0,0,0,.6)");
        c.setLineWidth(2);
        c.beginPath();
        c.moveTo(12, 0);
        c.lineTo(-9, -8);
        c.lineTo(-9, 8);
        c.closePath();
        c.stroke();
        c.fill();
        c.restore();
    }
}
