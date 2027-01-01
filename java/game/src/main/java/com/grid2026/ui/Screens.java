package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.Team;
import com.grid2026.save.Career;
import com.grid2026.race.Options;
import com.grid2026.race.Quali;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;
import com.grid2026.tyre.Tyres;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Fmt;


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
    static final String[] SCREENS = {"menu", "trackScreen", "pause", "results", "quali"};

    /** 顯示一個畫面、藏起其他的（原 screen）；null = 都藏起來。 */
    public static void show(String id) {
        for (String s : SCREENS) Dom.byId(s).setHidden(!s.equals(id));
        if ("pause".equals(id)) renderPause();
    }

    // ================= 暫停、結算、排行榜 =================
    /** 事件（啟動時一次）。 */
    public static void install() {
        LbView.install();
        TelView.install();
        Dom.on(Dom.byId("resSeg-a"), "click", e -> resTab(0), false);
        Dom.on(Dom.byId("resSeg-b"), "click", e -> resTab(1), false);
        Dom.on(Dom.byId("resSeg-c"), "click", e -> resTab(2), false);
        Dom.on(Dom.byId("resSeg-d"), "click", e -> resTab(3), false);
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
        // 觸控沒有 R 鍵：卡住時從暫停選單把車放回賽道
        Dom.El rs = Dom.create("button");
        rs.setAttribute("id", "pReset");
        rs.setAttribute("type", "button");
        rs.setClassName("btn ghost");
        rs.setTextContent("回到賽道");
        Dom.byId("restart").getParentElement().insertBefore(rs, Dom.byId("restart"));
        Dom.on(rs, "click", e -> {
            Game.pause(false);
            if (Game.session != null && Game.session.race.raceT > 0) Game.resetPlayer();
        }, false);
        Dom.on(Dom.byId("restart"), "click", e -> {
            if (SeasonView.finishing()) return;
            if (Tutorial.active()) Tutorial.start();
            else Game.startRace(null, true); // 排位賽：再跑一圈；正賽：起跑順序照剛才的排位
        }, false);
        Dom.on(Dom.byId("quit"), "click", e -> {
            if (!SeasonView.finishing()) Game.toTeams(false);
        }, false);
        Dom.on(Dom.byId("again"), "click", e -> {
            if (!SeasonView.again()) Game.startRace();
        }, false);
        Dom.on(Dom.byId("toTrackSel"), "click", e -> {
            SeasonView.leave();
            Game.toTracks();
        }, false);
        Dom.on(Dom.byId("toGarage"), "click", e -> {
            SeasonView.leave();
            Game.toTeams(false);
        }, false);
        Dom.on(Dom.byId("toTracks"), "click", e -> Flow.tap(e, () -> Game.toTracks()), false);
        Dom.on(Dom.byId("backTeams"), "click", e -> Flow.tap(e, () -> Game.toTeams(true)), false);
        Dom.on(Dom.byId("go"), "click", e -> Flow.tap(e, () -> Game.startRace()), false);
        // pointerdown 而不是 click：iOS 在另一指還按著螢幕時（例如維修道按著油門）不會送出 click，
        // 暫停鈕在維修區看起來會沒反應（原 pauseBtn 的註解）
        Dom.El pb = Dom.byId("pauseBtn");
        Dom.on(pb, "pointerdown", e -> {
            e.preventDefault();
            e.stopPropagation();
            openPause();
            pauseTapAt = e.getTimeStamp();
        }, false);
        Dom.on(pb, "click", e -> openPause(), false);
        // 手指按下時選單就開了，放開時瀏覽器會把 click 送給手指下面的新按鈕：直拿時剛好是「繼續比賽」，一暫停就又繼續。這一下不算
        Dom.onCapture(Dom.window(), "pointerdown", e -> pauseTapAt = -1, true);
        Dom.onCapture(Dom.window(), "click", e -> {
            boolean same = pauseTapAt >= 0 && e.getTimeStamp() - pauseTapAt < 2000 && Dom.closest(e.getTarget(), "#pause") != null;
            pauseTapAt = -1;
            if (!same) return;
            e.preventDefault();
            e.stopPropagation();
        }, true);
        // 暫停選單：輪胎（正賽 = 下次進站要換的；計時賽 = 立刻換新胎）、賽車線模式與樣式（下一格就生效）
        pauseSeg("pauseTyre", v -> {
            if (Quali.on) { // 排位賽：立刻換上，正賽的起跑輪胎不變
                Quali.tyre = Tyres.index(v);
                Game.session.newTyres(Quali.tyre);
                Game.toast("換上新的" + Tyres.NAME[Quali.tyre]);
                renderPause();
                return;
            }
            if (Options.dayTyre != null && (Game.session == null || Game.session.sky == null)) { // 每日挑戰：只影響這一場，不改設定
                Options.dayTyre[1] = v;
                if (Options.tt() && Game.session != null && Game.session.player != null) {
                    Options.dayTyre[0] = v;
                    Game.session.newTyres(Tyres.index(v));
                    Game.toast("換上新的" + Tyres.NAME[Tyres.index(v)]);
                }
                renderPause();
                return;
            }
            if (Game.session != null && Game.session.sky != null) { // 會變天：只影響這一場；再按一次同一種 = 交給車隊挑
                int k = Tyres.index(v);
                Game.session.pitPick = Game.session.pitPick == k ? -1 : k;
                renderPause();
                return;
            }
            Settings.setU(Game.session != null && !"tt".equals(Options.mode) ? Game.session.pitKey() : "pitTyre", v);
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

    /** 按下暫停鈕的時間；-1 = 後面的點擊和它無關。 */
    private static double pauseTapAt = -1;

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
        Dom.query("#pause .eyebrow").setTextContent(SeasonView.pauseText());
        boolean tt = "tt".equals(Options.mode);
        QualiView.pause();
        String cur;
        if (Options.solo() && Game.session != null && Game.session.player != null) {
            int c = Game.session.player.st.tyComp;
            cur = c >= 0 && c < Tyres.COMP.length ? Tyres.COMP[c] : "M";
        } else cur = Options.dayTyre != null ? Options.dayTyre[1] : Settings.u(Game.session != null ? Game.session.pitKey() : "pitTyre");
        boolean sky = Game.session != null && Game.session.sky != null;
        if (sky) cur = Tyres.COMP[Game.session.pitComp()];
        Menus.tyreLabels("pauseTyre", Tutorial.active() ? 2 : Tyres.hard());
        segSet("pauseTyre", cur == null ? "" : cur);
        Dom.byId("tyreSwL").setTextContent(Quali.on ? "輪胎（排位賽：立刻換上，正賽的輪胎不變）" : tt ? "輪胎（計時賽：立刻換上，不會磨耗）" : sky ? Game.session.pitPick < 0 ? "下次進站的輪胎：車隊照路面挑，也可以自己選" : "下次進站的輪胎：自己選的（再按一次改回車隊挑）" : "下次進站要換上的輪胎");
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
        TelView.button(on);
        Dom.El sw = Dom.byId("ttSwitch");
        if (Options.dayTyre != null) on = false; // 每日挑戰的賽道是固定的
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
    private static int teamAt(Team t) {
        int i = 0;
        while (Team.ALL[i] != t) i++;
        return i;
    }

    /** 正式成績（原 showResults）；3.7 起用固定下來的一份（{@link Standings}，和頒獎典禮相同）。 */
    static void showResults(Standings R) {
        if (R.rows.isEmpty() || R.me < 0) return;
        Standings.Row me = R.rows.get(R.me);
        String pos = "P" + (R.me + 1);
        Dom.byId("resTrack").setTextContent("正式成績 · " + R.track.name + " · " + R.laps + " 圈");
        Dom.byId("resTitle").setTextContent(pos + (me.pen != 0 ? " · +" + Standings.num(me.pen) + "s 罰時" : ""));
        Dom.byId("resSum").setInnerHTML((R.grid > 0 ? "<div><span>起跑 → 完賽</span><b>P" + R.grid + " → " + pos : "<div><span>名次</span><b>" + pos) + "</b></div><div><span>我的最快圈</span><b class=\"" + (me.fastest ? "purple" : "") + "\">" + Fmt.lap(me.best)
                + "</b></div><div><span>與冠軍差距</span><b>" + (R.me == 0 ? "冠軍" : me.finished ? me.gap : me.gap.substring(0, me.gap.length() - 1)) + "</b></div>");
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < R.rows.size(); k++) {
            Standings.Row c = R.rows.get(k);
            // 4.0.0-alpha.6：每台車的罰時分類；自己的那一列可以展開看每一次的原因
            boolean open = c.me && !c.notes.isEmpty();
            String pen = c.pen != 0 ? "+" + Standings.num(c.pen) + " 秒" + (c.penSum.isEmpty() ? "" : "：" + c.penSum) : "";
            b.append("<tr class=\"").append(c.me ? "me" : "").append(open ? " more" : "").append("\"><td>").append(k + 1).append("</td><td>#").append(c.num).append(' ').append(esc(c.name)).append(c.me ? "" : SeasonView.rivalTag(Career.isRival(teamAt(c.team), c.k))).append(SeasonView.badge(k + 1)).append("<small class=\"tmS\">").append(esc(c.team.name)).append("</small>")
                    .append(open ? "<button type=\"button\" class=\"penBtn\" id=\"penBtn\" aria-expanded=\"false\">" + (pen.isEmpty() ? "判罰紀錄 " + c.notes.size() + " 筆" : pen) + " ▾</button>" : pen.isEmpty() ? "" : "<small class=\"penS\">" + pen + "</small>")
                    .append("</td><td>").append(esc(c.team.name)).append("</td><td class=\"r\">").append(c.gap).append("</td><td class=\"r\">").append(Fmt.lap(c.best))
                    .append(c.fastest ? " ◆" : "").append("</td></tr>");
            if (open) {
                b.append("<tr id=\"penRow\" hidden><td></td><td colspan=\"4\"><ul>");
                for (String n : c.notes) b.append("<li>").append(esc(n)).append("</li>");
                b.append("</ul></td></tr>");
            }
        }
        Dom.byId("resBody").setInnerHTML(b.toString());
        Dom.El mine = Dom.query("#resBody tr.more");
        if (mine != null) Dom.on(mine, "click", e -> {
            Dom.El pr = Dom.byId("penRow"), bt = Dom.byId("penBtn");
            boolean o = pr.isHidden();
            pr.setHidden(!o);
            bt.setAttribute("aria-expanded", String.valueOf(o));
            if (o) Dom.center(pr); // 手機的表格很矮：展開後捲到看得到
        }, false);
        pitTable(R);
        tyreChart(R);
        penTable(R);
        resTab(0);
        Dom.byId("resPod").setHidden(Game.session == null || !Podium.allowed(Game.session, R));
        Dom.byId("resRep").setHidden(!Replay.allowed(Game.session));
        SeasonView.results();
        DailyView.results();
        show("results");
        Dom.centerIn(Dom.query("#resBody tr.me"), Dom.byId("results")); // 名次在後面時，手機的表格很矮、看不到自己
    }

    /** 4.0.0-alpha.108：輪胎使用長條圖。一台車一列，照名次排；一段是一組輪胎，長度是用了幾圈。 */
    private static void tyreChart(Standings R) {
        int hard = Tyres.hard();
        boolean[] used = new boolean[Tyres.COMP.length];
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < R.rows.size(); k++) {
            Standings.Row c = R.rows.get(k);
            b.append("<tr class=\"").append(c.me ? "me" : "").append("\"><td>").append(k + 1).append("</td><td>#").append(c.num).append(' ').append(esc(c.name)).append("</td><td><div class=\"tyBar\">");
            for (Standings.Stint t : c.stints) {
                int n = t.to - t.from + 1;
                used[t.comp] = true;
                String tip = Tyres.label(t.comp, hard) + "，第 " + (n > 1 ? t.from + "–" + t.to : String.valueOf(t.from)) + " 圈，共 " + n + " 圈";
                b.append("<i style=\"width:").append(Js.fixed(100.0 * n / R.laps, 3)).append("%\" title=\"").append(tip).append("\" aria-label=\"").append(tip).append("\" role=\"img\"><b style=\"background:").append(Tyres.COL[t.comp]).append("\">")
                        .append(Tyres.COMP[t.comp]).append(n * 12 >= R.laps ? " " + n : "").append("</b></i>");
            }
            b.append(c.out ? "<small>退賽</small>" : "").append("</div></td></tr>");
        }
        Dom.byId("tyBody").setInnerHTML(b.toString());
        // 圈數的刻度：寫在那一圈結束的位置
        int step = R.laps <= 8 ? 1 : R.laps <= 16 ? 2 : 5;
        StringBuilder a = new StringBuilder("<div class=\"tyAx\">");
        for (int i = step; i <= R.laps; i += step) a.append("<span style=\"left:").append(Js.fixed(100.0 * i / R.laps, 3)).append("%\">").append(i).append("</span>");
        Dom.byId("tyAxis").setInnerHTML(a.append("</div>").toString());
        StringBuilder l = new StringBuilder();
        for (int i = 0; i < used.length; i++) if (used[i]) l.append("<span><i style=\"background:").append(Tyres.COL[i]).append("\"></i>").append(Tyres.COMP[i]).append(' ').append(Tyres.label(i, hard)).append("</span>");
        Dom.byId("tyKey").setInnerHTML(l.append("<span>數字＝用了幾圈</span>").toString());
    }

    /** 4.0.0-alpha.122：判罰明細（第幾圈、第幾彎、原因、罰幾秒）。自己在最前面，警告也列；電腦車只列有罰秒的。沒有紀錄時不顯示切換鈕。 */
    private static void penTable(Standings R) {
        StringBuilder b = new StringBuilder();
        penRows(b, R.rows.get(R.me));
        for (Standings.Row c : R.rows) if (!c.me) penRows(b, c);
        Dom.byId("resSeg-d").setHidden(b.length() == 0);
        Dom.byId("pnBody").setInnerHTML(b.toString());
    }

    private static void penRows(StringBuilder b, Standings.Row c) {
        StringBuilder l = new StringBuilder();
        for (Standings.Pen p : c.pens) {
            if (!c.me && p.sec <= 0) continue;
            l.append("<tr><td>").append(p.lap).append("</td><td>").append(p.where).append("</td><td>").append(esc(p.why)).append("</td><td class=\"r").append(p.sec > 0 ? " pnS\">+" + Standings.num(p.sec) + " 秒" : " pnW\">" + p.mild).append("</td></tr>");
        }
        if (l.length() == 0) return;
        b.append("<tr class=\"pnH").append(c.me ? " me" : "").append("\"><td colspan=\"3\">#").append(c.num).append(' ').append(esc(c.name)).append("</td><td class=\"r\">").append(c.pen > 0 ? "共 +" + Standings.num(c.pen) + " 秒" : "沒有罰秒").append("</td></tr>").append(l);
    }

    /** 4.0.0-alpha.86：進站比較。沒有車進站時不顯示切換鈕。 */
    private static void pitTable(Standings R) {
        Dom.byId("resSeg-b").setHidden(R.pits.isEmpty());
        double quick = Double.POSITIVE_INFINITY;
        for (Standings.PitRow p : R.pits) quick = Math.min(quick, p.stop);
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < R.pits.size(); k++) {
            Standings.PitRow p = R.pits.get(k);
            b.append("<tr class=\"").append(p.car.me ? "me" : "").append("\"><td>").append(k + 1).append("</td><td>#").append(p.car.num).append(' ').append(esc(p.car.name)).append("</td><td>").append(p.lap)
                    .append("</td><td class=\"r").append(p.stop == quick ? " best" : "").append("\">").append(Js.fixed(p.stop, 1)).append(" 秒</td><td class=\"r\">").append(p.lane < 1e9 ? Js.fixed(p.lane, 1) + " 秒" : "未出站").append("</td><td class=\"r\">")
                    .append(!(p.lane < 1e9) ? "—" : k == 0 ? "最快" : "+" + Js.fixed(p.lane - R.pits.get(0).lane, 1)).append("</td></tr>");
        }
        Dom.byId("pitBody").setInnerHTML(b.toString());
    }

    private static final String[] RES_TBL = {"resTbl", "pitTbl", "tyTbl", "pnTbl"}, RES_ME = {"#resBody tr.me", "#pitBody tr.me", "#tyBody tr.me", "#pnBody tr.me"}, RES_BTN = {"resSeg-a", "resSeg-b", "resSeg-c", "resSeg-d"};

    /** 結算表：0 成績、1 進站比較、2 輪胎使用、3 判罰。 */
    private static void resTab(int t) {
        for (int i = 0; i < RES_TBL.length; i++) {
            Dom.byId(RES_TBL[i]).setHidden(i != t);
            Dom.byId(RES_BTN[i]).setAttribute("aria-pressed", String.valueOf(i == t));
        }
        Dom.byId("tyKey").setHidden(t != 2);
        Dom.El me = Dom.query(RES_ME[t]);
        if (t > 0 && me != null) Dom.centerIn(me, Dom.byId("results"));
    }

    /** 玩家名稱（給其他畫面用）。 */
    static String playerName() {
        return Settings.playerName();
    }
}
