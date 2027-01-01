package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.race.Options;
import com.grid2026.race.Quali;
import com.grid2026.race.Race;
import com.grid2026.save.Leaderboard;
import com.grid2026.util.Fmt;
import com.grid2026.save.Career;
import com.grid2026.save.Season;
import com.grid2026.save.Settings;
import com.grid2026.car.Team;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;

import java.util.List;

/**
 * 錦標賽與起跑位置的畫面：選賽道畫面「比賽設定」裡的兩排選項、結算表的積分與「下一站」、積分榜視窗。
 * 資料與計算在 {@link Season}。
 */
public final class SeasonView {
    private SeasonView() {
    }

    static final String CSS = "#season{z-index:90}\n#season .res{max-width:860px;width:100%}\n#season .ssCols{display:grid;grid-template-columns:minmax(0,1.5fr) minmax(0,1fr);gap:6px 22px;align-items:start}\n"
            + "#season h3{margin:12px 0 4px;font:700 14px var(--f-display);letter-spacing:.1em;color:var(--signal)}\n#season td,#season th{padding:5px 6px;white-space:nowrap}\n#season td:first-child{width:1%}\n#season .ssW{overflow-x:auto}\n"
            + "#season .dot{display:inline-block;width:9px;height:9px;border-radius:50%;margin-right:7px;box-shadow:0 0 0 1px rgba(255,255,255,.25)}\n"
            + "#season ol{list-style:none;margin:0;padding:0;font:500 13px/1.5 var(--f-body)}\n#season li{display:flex;justify-content:space-between;gap:10px;padding:4px 6px;border-bottom:1px solid var(--rule)}\n"
            + "#season li b{font-family:var(--f-mono)}\n#season li.nx{color:var(--signal)}\n#season li.wt{color:var(--dim)}\n#season .champ{margin:8px 0 0;padding:10px 12px;border:1px solid var(--signal);border-radius:8px;background:rgba(242,179,61,.12);font:600 15px/1.5 var(--f-body)}\n"
            + "#season .champ[hidden]{display:none}\n#ssRow .mini-btn{margin-top:4px}\n#ssRow .mini-btn[hidden]{display:none}\n#ssAct{display:flex;gap:6px;flex-wrap:wrap}\n"
            + "#resBody .ssP{display:inline-block;margin-left:7px;padding:0 5px;border-radius:4px;background:rgba(242,179,61,.18);color:var(--signal);font:700 11px/1.5 var(--f-mono)}\n"
            + ".ssV{display:inline-block;margin-left:12px;color:var(--signal);font:600 14px/1.3 var(--f-body);letter-spacing:0;vertical-align:middle}.ssR{display:inline-block;margin-left:7px;padding:0 5px;border-radius:4px;border:1px solid var(--signal);color:var(--signal);font:700 11px/1.5 var(--f-body)}\n#results.ssOn #again{white-space:nowrap}\n@media (max-width:960px){body:not(#z) #results.ssOn .resAct #again{grid-column:span 2}}\n@media (orientation:portrait) and (max-width:600px){body:not(#z) #results .resAct{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));grid-auto-flow:row;gap:6px}body:not(#z) #results .resAct .btn{width:100%;min-width:0;margin:0}}\n@media (orientation:landscape) and (max-width:760px){body:not(#z) #results .res{width:62vw}body:not(#z) #results .res>:first-child{white-space:nowrap;letter-spacing:0;overflow:hidden;text-overflow:ellipsis}body:not(#z) #results .resAct{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));grid-auto-flow:row;gap:5px;margin-top:5px}body:not(#z) #results .resAct .btn{width:100%;min-width:0;margin:0;min-height:36px;height:36px;padding-top:0;padding-bottom:0}}\nbody.compact #season .ssCols{grid-template-columns:minmax(0,1fr)}\nbody.compact #season td,body.compact #season th{padding:4px 5px;font-size:12px}\n";

    static String html() {
        return "<div class=\"ov dim\" id=\"season\" hidden><div class=\"res card\"><div class=\"eyebrow\" id=\"ssEye\">錦標賽</div><h2 id=\"ssTitle\"></h2><p class=\"champ\" id=\"ssChamp\" hidden></p>"
                + "<div class=\"ssCols\"><div><h3>車手積分</h3><div class=\"ssW\"><table><tbody id=\"ssDrv\"></tbody></table></div></div>"
                + "<div><h3>車隊積分</h3><table><tbody id=\"ssTeam\"></tbody></table><h3>賽程</h3><ol id=\"ssCal\"></ol></div></div>"
                + "<button class=\"btn\" id=\"ssClose\" type=\"button\" style=\"margin-top:12px;width:100%\">關閉</button></div></div>";
    }

    /** 放在「比賽設定」最上面的錦標賽，與對手強度後面的起跑位置。 */
    private static final String ROW = "<div id=\"ssRow\"><div class=\"optl\">錦標賽 <b id=\"ssLbl\"></b></div><div class=\"seg\" id=\"optSeason\"><button type=\"button\" id=\"ss0\" data-v=\"0\">單場</button><button type=\"button\" id=\"ss5\" data-v=\"5\">5 站</button>"
            + "<button type=\"button\" id=\"ss10\" data-v=\"10\">10 站</button><button type=\"button\" id=\"ss18\" data-v=\"18\">18 站</button></div><p class=\"note\" id=\"ssNote\"></p>"
            + "<div id=\"ssAct\"><button class=\"mini-btn\" id=\"ssNext\" type=\"button\" hidden>回到下一站</button><button class=\"mini-btn\" id=\"ssOpen\" type=\"button\" hidden>積分榜</button></div></div>",
            GRID = "<div id=\"gpRow\"><div class=\"optl\">起跑位置</div><div class=\"seg\" id=\"optStart\"><button type=\"button\" id=\"gpQ\" data-v=\"-2\">排位賽</button><button type=\"button\" id=\"gp1\" data-v=\"1\">桿位</button><button type=\"button\" id=\"gp4\" data-v=\"4\">第 4</button>"
                    + "<button type=\"button\" id=\"gp8\" data-v=\"8\">第 8</button><button type=\"button\" id=\"gp0\" data-v=\"0\">最後</button><button type=\"button\" id=\"gpT\" data-v=\"-1\">計時紀錄</button></div><p class=\"note\" id=\"gpNote\"></p></div>",
            JUDGE = "<div class=\"optl\">判罰的嚴謹程度</div>";

    /** 這一場比賽會計分（開始時決定，中途改選項不影響）。 */
    private static boolean live;
    /** 剛結束的這一場已經計分。 */
    private static boolean scored;
    /** 要放棄進行中的錦標賽時，第一下只提醒；上次提醒的站數與時間。 */
    private static int askN;
    private static double askT = -1e9;

    // ================= 選項 =================
    static void install() {
        Season.load();
        Dom.El ro = Dom.byId("raceOpts");
        Dom.prependHtml(ro, ROW);
        Dom.appendHtml(ro, GRID);
        Dom.appendHtml(ro, JUDGE + SettingsView.seg("optJudge", Settings.judge().key, SettingsView.judges()) + "<p class=\"note\" id=\"judgeNote\"></p>");
        Dom.El sb = Dom.create("button"), pod = Dom.byId("resPod"); // 結算畫面的「積分榜」，放在「重看頒獎」前面
        sb.setAttribute("id", "resSeason");
        sb.setAttribute("type", "button");
        sb.setClassName("btn ghost");
        sb.setTextContent("積分榜");
        sb.setHidden(true);
        pod.getParentElement().insertBefore(sb, pod);
        Dom.El up = Dom.create("button"); // 生涯：升級再去下一站
        up.setAttribute("id", "resUp");
        up.setAttribute("type", "button");
        up.setClassName("btn ghost");
        up.setHidden(true);
        pod.getParentElement().insertBefore(up, sb);
        Dom.on(up, "click", e -> CareerView.open(), false);
        bind("optSeason", SeasonView::pick);
        bind("optStart", v -> {
            Options.start = Integer.parseInt(v);
            Storage.set("grid26.start", v);
            render();
        });
        bind("optJudge", v -> {
            Settings.judge(v);
            Settings.save();
            render();
        });
        Dom.on(Dom.byId("ssNext"), "click", e -> {
            if (Season.next() >= 0) Menus.pickTrack(Season.next());
        }, false);
        Dom.on(Dom.byId("ssOpen"), "click", e -> open(), false);
        Dom.on(Dom.byId("resSeason"), "click", e -> open(), false);
        Dom.on(Dom.byId("ssClose"), "click", e -> close(), false);
        if (Season.on) Options.track = Season.next(); // 進行中的錦標賽：打開遊戲就停在下一站
    }

    private static void bind(String id, Menus.Pick p) {
        Dom.El el = Dom.byId(id);
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            Dom.on(b, "click", e -> p.pick(b.getAttribute("data-v")), false);
        }
    }

    private static void pick(String v) {
        int n = Integer.parseInt(v);
        if (n == 0) Season.setOn(false);
        else if (Season.size() == n && !Season.done()) Season.setOn(true); // 接著跑
        else {
            if (Season.going() && !(askN == n && Js.now() - askT < 6000)) {
                askN = n;
                askT = Js.now();
                Game.toast("目前的 " + Season.size() + " 站錦標賽跑了 " + Season.raced() + " 站，再按一次會放棄它並重新開始", 5);
                return;
            }
            Season.create(n);
        }
        askN = 0;
        if (Season.on && Options.track != Season.next()) Menus.pickTrack(Season.next());
        Menus.renderMode();
    }

    /** 判罰的嚴謹程度：目前選的與說明（在設定頁改過也要跟著變）。 */
    static void judge() {
        Dom.El e = Dom.byId("optJudge");
        for (int i = 0; i < e.getChildElementCount(); i++) Dom.child(e, i).setAttribute("aria-pressed", String.valueOf(Settings.judge().key.equals(Dom.child(e, i).getAttribute("data-v"))));
        Dom.byId("judgeNote").setTextContent(Settings.judge().note + "計時賽固定最嚴，不看這個選項。");
    }

    /** 兩排選項、說明與「上場」按鈕的字（Menus.renderMode 之後）。 */
    static void render() {
        QuickStart.render();
        Dom.El s = Dom.byId("optSeason");
        for (int i = 0; i < s.getChildElementCount(); i++) press(Dom.child(s, i), Season.on ? Season.size() : 0);
        Dom.El g = Dom.byId("optStart");
        for (int i = 0; i < g.getChildElementCount(); i++) press(Dom.child(g, i), Options.start);
        judge();
        double tt = Leaderboard.record(TrackDefs.ALL[Options.track].id);
        Dom.byId("gpNote").setTextContent(Options.start == Race.START_Q ? "正賽前自己先跑一圈，用圈速和電腦車比，決定第幾位起跑。最多跑 " + Quali.MAX + " 次，取最快的一次。" : Options.start != Race.START_TT ? "" : !Double.isNaN(tt) && tt > 0 ? "用這條賽道的計時賽紀錄 " + Fmt.lap(tt) + " 和電腦車的預估圈速比，決定第幾位起跑。" : "這條賽道還沒有計時賽紀錄，會從最後一位起跑。先跑計時賽就能往前排。");
        int n = Season.size(), r = Season.raced();
        boolean next = Season.counts(Options.track);
        Dom.byId("ssLbl").setTextContent(Season.on ? "第 " + (r + 1) + " / " + n + " 站" : "");
        Dom.byId("ssNote").setTextContent(!Season.on
                ? Season.done() ? "上一季已經結束。選站數就開始新的一季。" : Season.going() ? n + " 站的錦標賽跑了 " + r + " 站，按「" + n + " 站」接著跑。" : "連續跑好幾站、累計積分，可以隨時離開，下次接著跑。"
                : next ? "這一場計入積分：前十名得 25、18、15、12、10、8、6、4、2、1 分。" : "下一站是" + TrackDefs.ALL[Season.next()].zh + "；現在選的賽道當成單場比賽，不計分。");
        Dom.byId("ssNext").setHidden(!Season.on || next);
        Dom.byId("ssOpen").setHidden(r == 0);
        if (next && !Options.tt()) Dom.byId("go").setTextContent("上場 · 第 " + (r + 1) + " 站");
    }

    private static void press(Dom.El b, int v) {
        b.setAttribute("aria-pressed", String.valueOf(b.getAttribute("data-v").equals(String.valueOf(v))));
    }

    // ================= 比賽 =================
    /** 比賽開始（教學、計時賽、效能實測不算）。 */
    static void raceStart(boolean plain) {
        live = plain && com.grid2026.save.Daily.cur == null && Season.counts(Options.track);
        scored = false;
    }

    /** 正式成績出來：計分。 */
    static void finish(Standings r) {
        if (!live) return;
        live = false;
        int[] o = new int[r.rows.size()];
        for (int i = 0; i < o.length; i++) {
            Standings.Row w = r.rows.get(i);
            int t = 0;
            while (Team.ALL[t] != w.team) t++;
            o[i] = Season.id(w.me, t, w.k);
        }
        Season.record(o);
        if (Season.isCareer()) Career.raced(r.me + 1); // 成績裡沒有玩家時是 0：沒有名次
        scored = true;
    }

    /** 結算表的車手名字後面：這一站得到的積分。 */
    static String badge(int pos) {
        int p = Season.points(pos);
        return scored && p > 0 ? "<span class=\"ssP\">+" + p + "</span>" : "";
    }

    /** 生涯的勁敵：名字後面的小標籤。 */
    static String rivalTag(boolean on) {
        return on ? "<span class=\"ssR\">勁敵</span>" : "";
    }

    /** 結算畫面的標題與按鈕。 */
    static void results() {
        Dom.byId("resSeason").setHidden(!scored || Season.done());
        Dom.byId("again").setTextContent(!scored ? "再跑一次" : Season.done() ? "錦標賽結果" : "下一站 · " + TrackDefs.ALL[Season.next()].zh);
        Dom.byId("toTrackSel").setHidden(Career.racing); // 生涯：下一站固定，不能自己選賽道
        Dom.byId("resUp").setHidden(!Career.racing || Season.done());
        if (Career.racing) {
            Dom.byId("resSeason").setHidden(true); // 積分榜在生涯總部裡
            Dom.byId("resUp").setTextContent(Career.built > 0 ? "升級完成" : Career.built < 0 ? "升級失敗" : "升級 · " + Career.money + " 萬");
            if (Season.done()) Dom.byId("again").setTextContent("賽季結束 · 選下一季的車隊");
        }
        Dom.byId("results").getClassList().toggle("ssOn", scored);
        if (!scored) return;
        // 這一站與累計的積分放在最上面（最快圈與差距在下面的表格裡看得到）
        List<Season.Row> d = Season.drivers(Screens.playerName());
        int my = 0;
        while (my < d.size() && !d.get(my).me) my++;
        boolean in = my < d.size(); // 找不到玩家（一站都沒有成績）：不顯示名次，以前會拿最後一名的
        Dom.El sum = Dom.byId("resSum");
        Dom.child(sum, 1).setInnerHTML("<span>這一站積分</span><b>+" + (in ? Season.points(d.get(my).pos[Season.raced() - 1]) : 0) + "</b>");
        Dom.child(sum, 2).setInnerHTML("<span>累計 · " + (in ? "第 " + (my + 1) + " 名" : "沒有名次") + "</span><b>" + (in ? d.get(my).pts : 0) + " 分</b>");
        Dom.El e = Dom.byId("resTrack");
        e.setTextContent((Career.racing ? "生涯第 " + Career.year + " 季 · 第 " : "錦標賽第 ") + Season.raced() + " / " + Season.size() + " 站 · " + e.getTextContent());
        if (Career.racing) Dom.appendHtml(Dom.byId("resTitle"), CareerView.verdict());
    }

    /** 結算畫面的主按鈕：計分的那一場是去下一站（或看最後結果）；不是的話回傳 false（照原本再跑一次）。 */
    static boolean again() {
        if (Career.racing) {
            if (scored && !Season.done()) CareerView.next(); // 直接去下一站；要升級的按「升級賽車」
            else CareerView.open();
            return true;
        }
        if (!scored) return false;
        if (Season.done()) {
            open();
            return true;
        }
        leave();
        Game.startRace();
        return true;
    }

    /** 已經衝線、成績還沒出來（3.5 秒）：這時按「重新開始」或「回到車庫」，先把成績算完，這一站才不會白跑。 */
    static boolean finishing() {
        if (!live || Game.session == null || Game.session.race.phase != Race.PH_FINISH) return false;
        Game.pause(false);
        Game.session.race.endTimer = 0.01;
        return true;
    }

    /** 暫停畫面最上面的字：這一場計不計分。 */
    static String pauseText() {
        if (com.grid2026.save.Daily.cur != null) return DailyView.pauseText();
        return Quali.on ? "暫停 · 排位賽第 " + Quali.run + " / " + Quali.MAX + " 次" : !live ? "暫停" : "暫停 · " + (Career.racing ? "生涯 " : "錦標賽 ") + (Season.raced() + 1) + "/" + Season.size() + " 站，跑完計分";
    }

    /** 離開結算畫面：賽道換成下一站。 */
    static void leave() {
        if (scored && Season.on && Season.next() >= 0) Options.track = Season.next();
        scored = false;
    }

    // ================= 積分榜 =================
    public static boolean isOpen() {
        return !Dom.byId("season").isHidden();
    }

    public static void close() {
        Dom.byId("season").setHidden(true);
    }

    static void open() {
        List<Season.Row> d = Season.drivers(Screens.playerName()), t = Season.teams();
        int n = Season.size(), r = Season.raced(), my = 0;
        while (my < d.size() && !d.get(my).me) my++;
        boolean done = Season.done();
        Dom.byId("ssEye").setTextContent((Season.isCareer() ? "生涯第 " + Career.year + " 季 · " : "錦標賽 · ") + (done ? "最終成績" : "跑完 " + r + " / " + n + " 站"));
        Dom.byId("ssTitle").setTextContent(r == 0 ? "這一季的賽程" : my < d.size() ? "第 " + (my + 1) + " 名 · " + d.get(my).pts + " 分" : "積分榜");
        Dom.El c = Dom.byId("ssChamp");
        c.setHidden(!done || d.isEmpty());
        if (done && !d.isEmpty()) c.setTextContent((my == 0 ? "恭喜！你是世界冠軍，拿下 " + d.get(0).wins() + " 站勝利。" : "世界冠軍：" + d.get(0).name + "（" + d.get(0).pts + " 分）。")
                + " 車隊冠軍：" + t.get(0).name + "（" + t.get(0).pts + " 分）。");
        Dom.byId("ssDrv").setInnerHTML(table(d, true));
        Dom.byId("ssTeam").setInnerHTML(table(t, false));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            TrackDef k = TrackDefs.ALL[Season.track(i)];
            int p = i < r && my < d.size() ? d.get(my).pos[i] : 0;
            b.append("<li class=\"").append(i == r ? "nx" : i > r ? "wt" : "").append("\"><span>").append(i + 1).append(". ").append(Screens.esc(k.zh)).append("</span><b>")
                    .append(p > 0 ? "P" + p + " +" + Season.points(p) : (i == r ? "下一站" : "") + (Season.isCareer() ? (i == r ? " · " : "") + Career.stopText(i) + " · C" + com.grid2026.tyre.Tyres.hard(Season.track(i)) + "–C" + (com.grid2026.tyre.Tyres.hard(Season.track(i)) + 2) : "")).append("</b></li>");
        }
        Dom.byId("ssCal").setInnerHTML(b.toString());
        Dom.byId("season").setHidden(false);
        Dom.scrollTop(Dom.byId("season"), 0);
    }

    private static String table(List<Season.Row> l, boolean drv) {
        if (l.isEmpty()) return "<tr><td>跑完第一站就會有積分</td></tr>";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            Season.Row w = l.get(i);
            b.append("<tr class=\"").append(w.me ? "me" : "").append("\"><td>").append(i + 1).append("</td><td><i class=\"dot\" style=\"background:").append(Team.ALL[w.team].base).append("\"></i>").append(Screens.esc(w.name)).append(rivalTag(Season.isCareer() && w.seat >= 0 && w.seat == Career.rivalSeat())).append("</td>");
            if (drv) b.append("<td>").append(w.wins() > 0 ? w.wins() + " 勝" : "").append("</td>");
            b.append("<td class=\"r\">").append(w.pts).append("</td></tr>");
        }
        return b.toString();
    }
}
