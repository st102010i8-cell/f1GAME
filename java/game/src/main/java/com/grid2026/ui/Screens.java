package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;
import com.grid2026.tyre.Tyres;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Fmt;

import java.util.List;

/**
 * 畫面切換、暫停選單、結算畫面與按鈕（原 js/screens.js 的 screen、showResults、ttSwitchRender、openPause、
 * 各按鈕的 onclick）。標記全部是原版 index.html 的原文（{@link Markup#screens()}）。
 */
public final class Screens {
    private Screens() {
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&#39;"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    /** 會互相取代的四個畫面（原 SCREENS）。 */
    static final String[] SCREENS = {"menu", "trackScreen", "pause", "results"};

    /** 顯示一個畫面、藏起其他的（原 screen）；null = 都藏起來。 */
    public static void show(String id) {
        for (String s : SCREENS) Dom.byId(s).setHidden(!s.equals(id));
        if ("pause".equals(id)) renderPause();
    }

    // ================= 暫停、結算、排行榜 =================
    /** 事件（啟動時一次）。 */
    public static void install() {
        LbView.install();
        Dom.on(Dom.byId("lbOpen1"), "click", e -> openLB(), false);
        Dom.on(Dom.byId("lbOpen2"), "click", e -> openLB(), false);
        // 計時賽：暫停時直接換賽道（車隊與設定保留；原 ttSel.onchange）
        Dom.El ttSel = Dom.byId("ttSel");
        Dom.on(ttSel, "change", e -> {
            double i = com.grid2026.bridge.Js.parseFloat(ttSel.getValue());
            if (Double.isNaN(i) || i == Options.track || i < 0) return;
            Options.track = (int) i;
            if (Game.session != null) Game.session.pause(false);
            show(null);
            Game.toast("載入 " + TrackDefs.ALL[(int) i].zh + "…");
            com.grid2026.bridge.Js.timeout(Game::startRace, 30);
        }, false);
        Dom.on(Dom.byId("resume"), "click", e -> Game.pause(false), false);
        Dom.on(Dom.byId("restart"), "click", e -> {
            if (Tutorial.active()) Tutorial.start();
            else Game.startRace();
        }, false);
        Dom.on(Dom.byId("quit"), "click", e -> Game.toTeams(false), false);
        Dom.on(Dom.byId("again"), "click", e -> Game.startRace(), false);
        Dom.on(Dom.byId("toTrackSel"), "click", e -> Game.toTracks(), false);
        Dom.on(Dom.byId("toGarage"), "click", e -> Game.toTeams(false), false);
        Dom.on(Dom.byId("toTracks"), "click", e -> Game.toTracks(), false);
        Dom.on(Dom.byId("backTeams"), "click", e -> Game.toTeams(true), false);
        Dom.on(Dom.byId("go"), "click", e -> Game.startRace(), false);
        // pointerdown 而不是 click：iOS 在另一指還按著螢幕時（例如維修道按著油門）不會送出 click，
        // 暫停鈕在維修區看起來會沒反應（原 pauseBtn 的註解）
        Dom.El pb = Dom.byId("pauseBtn");
        Dom.on(pb, "pointerdown", e -> {
            e.preventDefault();
            e.stopPropagation();
            openPause();
        }, false);
        Dom.on(pb, "click", e -> openPause(), false);
        // 暫停選單：輪胎（正賽 = 下次進站要換的；計時賽 = 立刻換新胎）、賽車線模式與樣式（下一格就生效）
        pauseSeg("pauseTyre", v -> {
            Settings.setU("pitTyre", v);
            if ("tt".equals(Options.mode) && Game.session != null && Game.session.player != null) {
                Settings.setU("tyre", v);
                Game.session.newTyres(Tyres.index(v));
                Game.toast("換上新的" + Tyres.NAME[Tyres.index(v)]);
            }
            Settings.save();
            renderPause();
        });
        pauseSeg("pauseLine", v -> {
            Settings.setA("line", v);
            Settings.save();
            renderPause();
        });
        pauseSeg("pauseLineStyle", v -> {
            Settings.setA("lineStyle", v);
            Settings.save();
            renderPause();
            Game.toast("賽車線樣式：" + ("flat".equals(v) ? "平面" : "立體"));
        });
    }

    /** 排行榜（原 showLB）：在選賽道畫面打開時是手機分步流程的第 3 步。 */
    static void openLB() {
        if ("tracks".equals(Game.state)) MobileFlow.mstep = 3;
        LbView.open(() -> {
            if (MobileFlow.mstep == 3) MobileFlow.mstep = 2;
        });
    }

    /** 比賽中打開暫停（原 openPause）。 */
    public static void openPause() {
        if (!"race".equals(Game.state) || Game.paused()) return;
        Game.pause(true);
    }

    private static void pauseSeg(String id, Pick p) {
        Dom.on(Dom.byId(id), "click", e -> {
            Dom.El b = Dom.closest(e.getTarget(), "button");
            if (b != null) p.pick(b.getAttribute("data-v"));
        }, false);
    }

    /** 賽車線模式（原 settings.assist.line）：full、corner、off。 */
    public static String lineMode() {
        String m = Settings.a("line");
        return m == null || m.isEmpty() ? "full" : m;
    }

    /** 按 L：完整 → 僅彎道 → 關閉（原 cycleLine）。 */
    public static void cycleLine() {
        String[] o = {"full", "corner", "off"};
        String m = lineMode();
        int k = 0;
        for (int i = 0; i < 3; i++) if (o[i].equals(m)) k = i;
        String v = o[(k + 1) % 3];
        Settings.setA("line", v);
        Settings.save();
        renderPause();
        Game.toast("賽車線：" + ("full".equals(v) ? "完整顯示" : "corner".equals(v) ? "僅限彎道" : "關閉"));
    }

    /** 暫停選單按鈕的狀態（原 renderTyrePick 的暫停部分 + renderPauseLine）。 */
    public static void renderPause() {
        boolean tt = "tt".equals(Options.mode);
        String cur;
        if (tt && Game.session != null && Game.session.player != null) {
            int c = Game.session.player.st.tyComp;
            cur = c >= 0 && c < 3 ? Tyres.COMP[c] : "M";
        } else cur = Settings.u("pitTyre");
        segSet("pauseTyre", cur == null ? "" : cur);
        Dom.byId("tyreSwL").setTextContent(tt ? "輪胎（計時賽：立刻換上一組新胎）" : "下次進站要換上的輪胎");
        {
            boolean tut = Tutorial.active();
            Dom.El sw = Dom.byId("tyreSw");
            sw.setHidden(tut);
            sw.getStyle().setProperty("display", tut ? "none" : "grid");
        }
        segSet("pauseLine", lineMode());
        segSet("pauseLineStyle", "flat".equals(Settings.a("lineStyle")) ? "flat" : "3d");
        // 計時賽：切換賽道與排行榜（原 ttSwitchRender）
        boolean on = tt && !Tutorial.active();
        Dom.byId("ttGrp").setHidden(!on);
        Dom.byId("lbOpen2").setHidden(!on);
        Dom.El sw = Dom.byId("ttSwitch");
        sw.setHidden(!on);
        sw.getStyle().setProperty("display", on ? "grid" : "none");
        if (!on) return;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < TrackDefs.ALL.length; i++) {
            TrackDef t = TrackDefs.ALL[i];
            b.append("<option value=\"").append(i).append('"').append(i == Options.track ? " selected" : "").append('>').append(i == Options.track ? "▶ " : "")
                    .append(esc(t.zh)).append(' ').append(esc(t.name)).append(" · 難度 ").append(t.diff).append("/5</option>");
        }
        Dom.byId("ttSel").setInnerHTML(b.toString());
    }

    interface Pick {
        void pick(String v);
    }

    private static void segSet(String id, String v) {
        Dom.El el = Dom.byId(id);
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            b.setAttribute("aria-pressed", String.valueOf(v.equals(b.getAttribute("data-v"))));
        }
    }

    // ================= 結算 =================
    /** 正式成績（原 showResults）。 */
    public static void showResults(RaceSession S) {
        List<RaceSession.Car> order = S.computeResults();
        if (order.isEmpty()) return;
        RaceSession.Car player = S.player;
        double win = order.get(0).st.estT;
        TrackDef tr = TrackDefs.ALL[Options.track];
        int me = order.indexOf(player);
        int fk = S.race.timing.fastestK;
        RaceSession.Car fastest = fk >= 0 && fk < S.cars.size() ? S.cars.get(fk) : null;
        Dom.byId("resTrack").setTextContent("正式成績 · " + tr.name + " · " + Options.laps + " 圈");
        Dom.byId("resTitle").setTextContent("P" + (me + 1) + (player.st.penalty != 0 ? " · +" + num(player.st.penalty) + "s 罰時" : ""));
        {
            double gap = player.st.estT - win, tm = player.st.best;
            Dom.byId("resSum").setInnerHTML("<div><span>名次</span><b>P" + (me + 1) + "</b></div><div><span>我的最快圈</span><b class=\"" + (fastest == player ? "purple" : "") + "\">"
                    + Fmt.lap(tm) + "</b></div><div><span>與冠軍差距</span><b>" + (me == 0 ? "冠軍" : player.st.lapsDown != 0 ? "+" + num(player.st.lapsDown) + " 圈"
                    : "+" + com.grid2026.bridge.Js.fixed(gap, 3) + "s") + "</b></div>");
        }
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < order.size(); k++) {
            RaceSession.Car c = order.get(k);
            b.append("<tr class=\"").append(c.me ? "me" : "").append("\"><td>").append(k + 1).append("</td><td>#").append(c.num).append(' ').append(esc(c.name))
                    .append("</td><td>").append(esc(c.team.name)).append("</td><td class=\"r\">")
                    .append(k == 0 ? Fmt.lap(c.st.estT) : (c.st.lapsDown != 0 ? "+" + num(c.st.lapsDown) + " 圈" : "+" + com.grid2026.bridge.Js.fixed(c.st.estT - win, 3) + "s"))
                    .append(c.st.finished ? "" : "*").append(c.st.penalty != 0 ? " <small>(+" + num(c.st.penalty) + "s)</small>" : "")
                    .append("</td><td class=\"r\">").append(Fmt.lap(c.st.best)).append(fastest == c ? " ◆" : "").append("</td></tr>");
        }
        Dom.byId("resBody").setInnerHTML(b.toString());
        show("results");
    }

    private static String num(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    /** 玩家名稱（給其他畫面用）。 */
    static String playerName() {
        return Settings.playerName();
    }
}
