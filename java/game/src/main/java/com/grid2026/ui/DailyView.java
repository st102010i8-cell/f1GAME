package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.Phy;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.race.Sky;
import com.grid2026.save.Daily;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.tyre.Tyres;
import com.grid2026.util.Fmt;

/**
 * 每日挑戰的畫面：選車隊畫面的按鈕、題目視窗、結算畫面的結果。題目與連續天數在 {@link Daily}。
 * 挑戰暫時換掉車隊、賽道、圈數、天氣、起跑位置與輪胎，離開就還原，不會改到平常的選擇；對手強度、判罰與輔助照玩家自己的設定。
 */
public final class DailyView {
    private DailyView() {
    }

    static final String CSS = "#daily{z-index:88}\n#daily .res{max-width:620px;width:100%}\n#daily h2{margin-bottom:2px}\n#daily [hidden]{display:none!important}\n"
            + "#daily #dyGoal{margin:4px 0 0;font:600 17px/1.5 var(--f-body)}\n#daily #dyDone{margin:8px 0 0;padding:8px 12px;border:1px solid var(--signal);border-radius:8px;background:rgba(242,179,61,.12);font:600 14px/1.5 var(--f-body)}\n"
            + "#daily .dyInfo{display:grid;grid-template-columns:132px minmax(0,1fr);gap:12px;align-items:center;margin-top:10px}\n#daily canvas{width:132px;height:99px}\n"
            + "#daily .dySt{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:6px}\n#daily .dySt.dyRun{grid-template-columns:repeat(3,minmax(0,1fr));margin-top:12px}\n#daily .dySt div{padding:6px 8px;border:1px solid var(--rule);border-radius:8px;min-width:0}\n"
            + "#daily .dySt span{display:block;font:500 11px var(--f-body);color:var(--dim)}\n#daily .dySt b{font:600 14px/1.35 var(--f-body)}\n#daily .dyRun b{font:700 19px var(--f-mono)}\n"
            + "#dyWeek{list-style:none;display:grid;grid-template-columns:repeat(7,minmax(0,1fr));gap:4px;margin:10px 0 0;padding:0;text-align:center;font:500 11px/1.3 var(--f-body);color:var(--dim)}\n"
            + "#dyWeek i{display:flex;align-items:center;justify-content:center;width:26px;height:26px;margin:0 auto 3px;box-sizing:border-box;border:2px solid var(--rule);border-radius:50%;font:800 14px/1 var(--f-body);color:#0b1016}\n"
            + "#dyWeek .on i{border-color:var(--signal);background:var(--signal)}\n#dyWeek .now{color:var(--ink);font-weight:700}\n#dyWeek .now:not(.on) i{border-color:var(--signal);border-style:dashed}\n#daily .seg button{padding-left:2px;padding-right:2px;letter-spacing:0;min-width:0}\n"
            + "#daily .dyBar{position:sticky;bottom:0;z-index:3;display:grid;grid-template-columns:minmax(0,1fr) minmax(0,2fr);gap:8px;margin-top:12px;padding:8px 0;background:#0f151d;box-shadow:0 12px 0 #0f151d,0 calc(12px + var(--sab)) 0 #0f151d}\n#daily .dyBar .btn{width:100%;min-width:0;margin:0}\n"
            + "@media (max-width:420px){#daily .dyInfo{grid-template-columns:96px minmax(0,1fr)}#daily canvas{width:96px;height:72px}}\n"
            // 選車隊畫面：電腦版和生涯並排（不多佔一列），手機直拿疊在生涯上面，橫拿放左邊、不擋住車
            + ".cta.two .dyBtn.dyBtn,.cta.two .crBtn.crBtn{grid-column:auto;padding:5px 6px;line-height:1.3;font-size:12px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.cta.two .dyBtn.dyBtn b,.cta.two .crBtn.crBtn b{display:block;margin:0;font-size:14px}\n.cta .dyBtn.dyBtn{order:0;padding:7px 10px}\n"
            + ".dyBtn.qm{display:none}\nbody.mflow[data-mstep~=\"1\"] #menu .dyBtn.qm:not([hidden]){bottom:calc(var(--navH) + 160px)}\n"
            + "@media (orientation:landscape){body.mflow[data-mstep~=\"1\"] #menu .dyBtn.qm:not([hidden]){right:auto;left:var(--sl);bottom:calc(var(--navH) + 64px)}}\n"
            + "#resDay{margin:4px 0 8px;padding:7px 12px;border:1px solid var(--rule);border-radius:8px;font:600 14px/1.45 var(--f-body)}\n#resDay[hidden]{display:none}\n#resDay.ok{border-color:var(--signal);background:rgba(242,179,61,.14)}\n@media (max-height:480px){#resDay{margin:2px 0 4px;padding:3px 10px;font-size:12px}}\n";

    static String html() {
        return "<div class=\"ov dim\" id=\"daily\" hidden><div class=\"res card\"><div class=\"eyebrow\" id=\"dyEye\"></div><h2 id=\"dyTitle\"></h2><p id=\"dyGoal\"></p><p id=\"dyDone\" hidden></p>"
                + "<div class=\"dyInfo\"><canvas id=\"dyMap\" width=\"144\" height=\"108\" aria-hidden=\"true\"></canvas><div class=\"dySt\" id=\"dyInfo\"></div></div>"
                + "<div id=\"dyDiffBox\"><div class=\"optl\">對手強度</div><div class=\"seg\" id=\"dyDiff\"></div></div>"
                + "<div class=\"dySt dyRun\" id=\"dyRun\"></div><ul id=\"dyWeek\"></ul>"
                + "<p class=\"note\" style=\"margin-top:10px\">每天半夜 12 點換新題目，同一天可以重試到完成。每天完成就會連續累計，漏掉一天從頭算起。</p>"
                + "<div class=\"dyBar\"><button class=\"btn ghost\" id=\"dyClose\" type=\"button\">關閉</button><button class=\"btn\" id=\"dyGo\" type=\"button\">開始挑戰</button></div></div></div>";
    }

    private static Dom.El side, main, res;
    /** 視窗裡的題目。 */
    private static Daily.Plan show;
    /** 按鈕上的題目是哪一天的。 */
    private static int shown = -1;
    private static double wait;
    /** 比賽中已經提醒過目標。 */
    private static boolean told;
    /** 挑戰前的選擇，離開時還原。 */
    private static int wasTeam, wasTrack, wasLaps, wasStart;
    private static String wasMode, wasWx, wasFrom;

    /** CareerView、Screens 安裝之後。 */
    static void install() {
        Daily.load();
        side = button("qStart dyBtn");
        Dom.El quick = Dom.query(".cta .qStart:not(.crBtn)");
        quick.getParentElement().insertBefore(side, quick);
        main = button("qStart qm dyBtn");
        Dom.byId("mTeam").getParentElement().appendChild(main);
        res = Dom.create("p");
        res.setAttribute("id", "resDay");
        res.setHidden(true);
        Dom.byId("resSum").getParentElement().insertBefore(res, Dom.byId("resSum"));
        Dom.El to = Dom.byId("dyDiff"), from = Dom.byId("optDiff"); // 直接按原本的選項
        for (int i = 0; i < from.getChildElementCount(); i++) {
            Dom.El src = Dom.child(from, i), b = Dom.create("button");
            b.setAttribute("type", "button");
            b.setTextContent(src.getTextContent());
            Dom.on(b, "click", e -> {
                src.click();
                diff();
            }, false);
            to.appendChild(b);
        }
        Dom.on(Dom.byId("dyClose"), "click", e -> close(), false);
        Dom.on(Dom.byId("dyGo"), "click", e -> Flow.tap(e, DailyView::go), false);
        label();
    }

    private static Dom.El button(String cls) {
        Dom.El b = Dom.create("button");
        b.setAttribute("type", "button");
        b.setClassName(cls);
        Dom.on(b, "click", e -> Flow.tap(e, DailyView::open), false);
        return b;
    }

    /** 選車隊畫面按鈕上的字。 */
    private static void label() {
        shown = Daily.today();
        boolean ok = Daily.has(shown);
        int s = Daily.streak();
        String t = ok ? "<b>每日挑戰 ✓</b>已連續 " + s + " 天" : "<b>每日挑戰</b>" + Daily.plan(shown).name() + (s > 0 ? " · 連續 " + s + " 天" : "");
        side.setInnerHTML(t);
        main.setInnerHTML(t);
    }

    // ================= 開關 =================
    public static boolean isOpen() {
        return !Dom.byId("daily").isHidden();
    }

    public static void close() {
        Dom.byId("daily").setHidden(true);
    }

    static void open() {
        Daily.load();
        label();
        show = Daily.plan(shown);
        render();
        Dom.byId("daily").setHidden(false);
        Dom.scrollTop(Dom.byId("daily"), 0);
    }

    private static String box(String k, String v) {
        return "<div><span>" + k + "</span><b>" + v + "</b></div>";
    }

    private static final String[] WD = {"日", "一", "二", "三", "四", "五", "六"};

    private static void render() {
        Daily.Plan p = show;
        TrackDef d = TrackDefs.ALL[p.track];
        int day = p.day;
        boolean ok = Daily.has(day);
        Dom.byId("dyEye").setTextContent("每日挑戰 · " + Js.dayText(day));
        Dom.byId("dyTitle").setTextContent(p.name());
        double goal = p.tt() ? Daily.target(Game.track) : Double.NaN;
        Dom.byId("dyGoal").setTextContent(p.goal() + (Double.isNaN(goal) ? "" : "（" + Fmt.lap(goal) + " 以內）"));
        Dom.byId("dyDone").setHidden(!ok);
        Dom.byId("dyDone").setTextContent("✓ 今天完成了，明天有新題目。想再跑也可以，不會重複累計。");
        Menus.drawOutline(Dom.byId("dyMap"), d);
        String wx = "計時賽";
        if (!p.tt()) {
            Sky.fixed = p.sky;
            wx = "rain".equals(p.wx) ? "下雨" : "mix".equals(p.wx) ? Sky.forecast(p.track, p.laps) : "晴天";
            Sky.fixed = 0;
        }
        Dom.byId("dyInfo").setInnerHTML(box("賽道", d.zh) + box("車隊", Screens.esc(Team.ALL[p.team].name)) + box(p.tt() ? "圈數" : "長度", p.tt() ? "不限" : p.laps + " 圈") + box(p.tt() ? "模式" : "天氣", wx));
        Dom.byId("dyDiffBox").setHidden(p.tt());
        diff();
        Dom.byId("dyRun").setInnerHTML(box("連續完成", Daily.streak() + " 天") + box("最長連續", Daily.best() + " 天") + box("總共完成", Daily.total() + " 天"));
        StringBuilder b = new StringBuilder();
        for (int i = day - 6; i <= day; i++) { // 1970-01-01 是星期四
            boolean on = Daily.has(i);
            b.append("<li class=\"").append(on ? "on" : "").append(i == day ? " now" : "").append("\"><i role=\"img\" aria-label=\"").append(on ? "已完成" : "未完成").append("\">").append(on ? "✓" : "").append("</i>").append(i == day ? "今天" : WD[(i + 4) % 7]).append("</li>");
        }
        Dom.byId("dyWeek").setInnerHTML(b.toString());
        Dom.byId("dyGo").setTextContent(ok ? "再跑一次" : "開始挑戰");
    }

    private static void diff() {
        Menus.segSyncAll();
        Dom.El to = Dom.byId("dyDiff"), from = Dom.byId("optDiff");
        for (int i = 0; i < from.getChildElementCount(); i++) Dom.child(to, i).setAttribute("aria-pressed", String.valueOf(Dom.child(from, i).getAttribute("aria-pressed")));
    }

    // ================= 比賽 =================
    private static String dry(String key) {
        String v = Settings.u(key);
        return Tyres.index(v) >= Tyres.RAIN ? Tyres.dry(key) : Tyres.COMP[Tyres.index(v)];
    }

    private static void go() {
        if (Flow.nav) return;
        if (show.day != Daily.today()) { // 視窗開著過了半夜：先換成今天的題目
            open();
            return;
        }
        Daily.Plan p = Daily.cur = show;
        Daily.fresh = false;
        wasTeam = Options.team;
        wasTrack = Options.track;
        wasLaps = Options.laps;
        wasStart = Options.start;
        wasMode = Options.mode;
        wasWx = Options.wx;
        wasFrom = Options.ttStart;
        Options.team = p.team;
        Options.track = p.track;
        Options.laps = p.laps;
        Options.start = p.start;
        Options.mode = p.tt() ? "tt" : "race";
        Options.wx = p.wx;
        Options.ttStart = "fly";
        Sky.fixed = p.sky;
        int wet = Options.wet();
        String rain = Tyres.COMP[Phy.bestComp(wet)];
        Options.dayTyre = p.tt() ? new String[] {"S", "S"} : new String[] {wet > 0 ? rain : dry("tyre"), wet > 0 && !Options.mix() ? rain : dry("pitTyre")};
        close();
        MobileFlow.mstep = 2;
        Game.startRace();
    }

    /** 離開挑戰（回車庫、選賽道）：還原原本的選擇。 */
    static void exit() {
        if (Daily.cur == null) return;
        Daily.cur = null;
        Daily.fresh = false;
        Options.team = wasTeam;
        Options.track = wasTrack;
        Options.laps = wasLaps;
        Options.start = wasStart;
        Options.mode = wasMode;
        Options.wx = wasWx;
        Options.ttStart = wasFrom;
        Options.dayTyre = null;
        Sky.fixed = 0;
        label();
        Menus.renderMode();
    }

    /** 新的一場開始。 */
    static void raceStart() {
        told = false;
        res.setHidden(true);
    }

    /** 暫停畫面最上面的字。 */
    static String pauseText() {
        return "暫停 · 每日挑戰：" + Daily.cur.brief();
    }

    /** 正賽的正式成績出來：有沒有達成。 */
    static void finish(RaceSession S, Standings R) {
        Daily.Plan p = Daily.cur;
        if (p == null || Bench.on() || Js.query("podium") != null) return;
        String miss = miss(p, S, R);
        boolean first = miss == null && Daily.done(p.day);
        res.getClassList().toggle("ok", miss == null);
        res.setTextContent(miss != null ? "挑戰沒過：" + miss : first ? "✓ 每日挑戰完成！連續 " + Daily.streak() + " 天" + (Daily.streak() > 1 && Daily.streak() == Daily.best() ? "，是你的最長紀錄" : "") : "✓ 又完成一次，今天已經累計過了");
        res.setHidden(false);
    }

    /** 哪裡沒達成；null = 達成。 */
    private static String miss(Daily.Plan p, RaceSession S, Standings R) {
        if (R.me < 0 || !R.rows.get(R.me).finished || R.rows.get(R.me).out) return "沒有跑完比賽";
        Standings.Row me = R.rows.get(R.me);
        if (p.top > 0 && R.me >= p.top) return "你是第 " + (R.me + 1) + " 名，目標是" + (p.top == 1 ? "第 1 名" : "前 " + p.top + " 名");
        if (p.kind == Daily.CLEAN && me.pen > 0) return "名次夠了，但是被罰了 " + Standings.num(me.pen) + " 秒";
        if (p.kind == Daily.FAST && !me.fastest) {
            for (Standings.Row c : R.rows) if (c.fastest) return "最快圈是 " + c.name + " 的 " + Fmt.lap(c.best) + "，你最快 " + Fmt.lap(me.best);
            return "沒有跑出全場最快圈";
        }
        return null;
    }

    /** 結算畫面：標題與主按鈕（SeasonView.results 之後）。 */
    static void results() {
        if (Daily.cur == null) return;
        Dom.byId("resTrack").setTextContent("每日挑戰 · " + Daily.cur.name() + " · " + TrackDefs.ALL[Daily.cur.track].name + " · " + Daily.cur.laps + " 圈");
        Dom.byId("again").setTextContent(res.getClassList().contains("ok") ? "再跑一次" : "再挑戰一次");
    }

    /** 計時賽名次框下面的一行；不是單圈挑戰時是 null。 */
    static String hudGoal() {
        if (Daily.cur == null || !Daily.cur.tt()) return null;
        double t = Daily.target(Game.track);
        return Daily.has(Daily.cur.day) ? "每日挑戰完成" : Double.isNaN(t) ? "" : "挑戰目標 " + Fmt.lap(t);
    }

    /** 每格：起跑後提醒目標、單圈挑戰完成的通知；在選單過了半夜換題目。 */
    static void tick(double dt) {
        if (Daily.cur != null && Game.driving()) {
            if (!told && Game.session.race.raceT > 3) {
                told = true;
                Game.radio("每日挑戰：" + Daily.cur.brief(), "daily", 1);
            }
            if (Daily.fresh && !Hud.toasting()) {
                Daily.fresh = false;
                Hud.toast("每日挑戰完成！連續 " + Daily.streak() + " 天", 5);
            }
            return;
        }
        if ((wait -= dt) > 0) return;
        wait = 2;
        if (Game.onMenu() && shown != Daily.today()) {
            label();
            if (isOpen()) open();
        }
    }
}
