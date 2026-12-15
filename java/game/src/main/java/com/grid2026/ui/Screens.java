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
 * 選單、暫停、結算畫面。
 *
 * <p>暫停與結算沿用原版的標記與樣式（#pause、#results，class 相同）；選單是預覽版的簡化版（賽道、車隊、模式、圈數、
 * 暖胎圈、計時賽起點、難度、視角），原版的車庫與選賽道畫面在 alpha.3 加入。選擇存回與原版相同的 localStorage key。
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

    /** 三個畫面的標記。 */
    static String html() {
        StringBuilder b = new StringBuilder();
        // 選單（預覽版）
        b.append("<div class=\"ov dim\" id=\"menu2\" hidden><div class=\"res card j26panel\">")
                .append("<div class=\"eyebrow\">GRID 2026 · Java 版預覽</div><h2>比賽設定</h2>")
                .append("<div class=\"j26grp\"><span>賽道</span><select id=\"jTrack\" aria-label=\"賽道\">");
        for (int i = 0; i < TrackDefs.ALL.length; i++) {
            TrackDef d = TrackDefs.ALL[i];
            b.append("<option value=\"").append(i).append("\">").append(esc(d.zh)).append(" · ").append(esc(d.name)).append("</option>");
        }
        b.append("</select><span>車隊</span><select id=\"jTeam\" aria-label=\"車隊\">");
        for (int i = 0; i < Team.ALL.length; i++) b.append("<option value=\"").append(i).append("\">").append(esc(Team.ALL[i].name)).append("</option>");
        b.append("</select>")
                .append(seg("模式", "jMode", new String[][] {{"race", "正賽"}, {"tt", "計時賽"}}))
                .append(seg("圈數", "jLaps", new String[][] {{"3", "3 圈"}, {"5", "5 圈"}, {"8", "8 圈"}}))
                .append(seg("暖胎圈", "jForm", new String[][] {{"auto", "電腦帶跑"}, {"self", "自己跑"}, {"skip", "跳過"}}))
                .append(seg("出發方式", "jTts", new String[][] {{"pit", "從維修區出發"}, {"fly", "跳過暖胎圈"}}))
                .append(seg("對手強度", "jDiff", new String[][] {{"0.88", "新手"}, {"0.92", "簡單"}, {"0.95", "普通"}, {"0.975", "標準"}, {"0.99", "困難"}, {"1.005", "專家"}, {"1.02", "傳奇"}}))
                .append(seg("視角", "jCam", new String[][] {{"0", "追尾"}, {"1", "駕駛艙"}, {"2", "車頂"}}))
                .append("</div><button class=\"btn\" id=\"jGo\" type=\"button\">開始比賽</button>")
                .append("<button class=\"btn ghost\" id=\"lbOpen1\" type=\"button\" style=\"margin-top:8px;width:100%\">這條賽道的排行榜</button>")
                .append("<p class=\"note\">Java 版預覽：賽道、車、比賽流程與原版相同；車庫、選賽道畫面、設定、教學與看台在之後的階段加入。鍵盤：")
                .append("W／↑ 油門 · S／↓ 煞車 · A D／← → 轉向 · 空白鍵 直道模式 · Shift Overtake · C 視角 · Esc 暫停。</p>")
                .append("</div></div>");
        // 暫停（原版 #pause 的結構，只留這一版有的按鈕）
        b.append("<div class=\"ov dim\" id=\"pause\" hidden><div class=\"res card pauseCard\">")
                .append("<div class=\"pHead\"><div class=\"eyebrow\">暫停</div><span class=\"ver pver\">(v ").append(Page.VERSION).append(")</span></div>")
                .append("<h2>PIT WALL</h2><div class=\"pGrid\"><div class=\"pMain\">")
                .append("<button class=\"btn pResume\" id=\"resume\" type=\"button\">繼續比賽</button>")
                .append("<div class=\"row2\"><button class=\"btn ghost\" id=\"restart\" type=\"button\">重新開始</button><button class=\"btn ghost fsBtn\" id=\"fsBtn\" type=\"button\">全螢幕</button></div>")
                .append("<button class=\"btn ghost pQuit\" id=\"quit\" type=\"button\">回到選單</button></div>")
                .append("<div class=\"pSide\">")
                .append("<div class=\"pGrp\" id=\"ttGrp\" hidden><div class=\"pgt\">計時賽</div><div id=\"ttSwitch\" hidden style=\"display:grid;gap:6px\"><label for=\"ttSel\" class=\"note\" style=\"margin:0\">切換賽道（計時賽）· 車隊與設定都保留</label>")
                .append("<select id=\"ttSel\" style=\"width:100%;padding:12px;border-radius:8px;background:var(--raise);color:var(--ink);border:1px solid #3a4757;font:600 15px var(--f-body)\"></select></div>")
                .append("<button class=\"btn ghost\" id=\"lbOpen2\" type=\"button\" hidden>這條賽道的排行榜</button></div>")
                .append("<div class=\"pGrp\"><div class=\"pgt\">輪胎</div><div id=\"tyreSw\" style=\"display:grid;gap:6px\"><span class=\"note\" id=\"tyreSwL\" style=\"margin:0\"></span>")
                .append("<div class=\"seg\" id=\"pauseTyre\"><button type=\"button\" data-v=\"S\">軟胎</button><button type=\"button\" data-v=\"M\">中性胎</button><button type=\"button\" data-v=\"H\">硬胎</button></div></div></div>")
                .append("<div class=\"pGrp\"><div class=\"pgt\">賽車線 <span class=\"note\">（也可按 L 切換）</span></div><div class=\"seg\" id=\"pauseLine\">")
                .append("<button type=\"button\" data-v=\"full\">完整顯示</button><button type=\"button\" data-v=\"corner\">僅限彎道</button><button type=\"button\" data-v=\"off\">關閉</button></div>")
                .append("<div class=\"seg\" id=\"pauseLineStyle\" style=\"margin-top:6px\"><button type=\"button\" data-v=\"3d\">立體</button><button type=\"button\" data-v=\"flat\">平面</button></div></div>")
                .append("</div></div></div></div>");
        // 結算（原版 #results）
        b.append("<div class=\"ov dim\" id=\"results\" hidden><div class=\"res card\">")
                .append("<div class=\"eyebrow\" id=\"resTrack\">正式成績</div><h2 id=\"resTitle\">P1</h2><div class=\"resSum\" id=\"resSum\"></div>")
                .append("<div class=\"tblwrap\"><table><thead><tr><th>名次</th><th>車手</th><th>車隊</th><th class=\"r\">時間 / 差距</th><th class=\"r\">最快圈</th></tr></thead>")
                .append("<tbody id=\"resBody\"></tbody></table></div>")
                .append("<div class=\"row2 resAct\"><button class=\"btn\" id=\"again\" type=\"button\">再跑一次</button><button class=\"btn ghost\" id=\"toMenu\" type=\"button\">回到選單</button></div>")
                .append("</div></div>");
        b.append(LbView.html());
        return b.toString();
    }

    private static String seg(String label, String id, String[][] opts) {
        StringBuilder b = new StringBuilder("<span>").append(label).append("</span><div class=\"seg\" id=\"").append(id).append("\">");
        for (String[] o : opts) b.append("<button type=\"button\" data-v=\"").append(o[0]).append("\" aria-pressed=\"false\">").append(o[1]).append("</button>");
        return b.append("</div>").toString();
    }

    /** 顯示一個畫面、藏起其他的（原 screen）；null = 都藏起來。 */
    public static void show(String id) {
        for (String s : new String[] {"menu2", "pause", "results"}) Dom.byId(s).setHidden(!s.equals(id));
        if ("pause".equals(id)) renderPause();
    }

    // ================= 選單 =================
    /** 選單的事件（啟動時一次）。 */
    public static void installMenu() {
        Dom.El tr = Dom.byId("jTrack"), tm = Dom.byId("jTeam");
        Dom.on(tr, "change", e -> {
            Options.track = Integer.parseInt(tr.getValue());
            com.grid2026.bridge.Storage.set("grid26.track", TrackDefs.ALL[Options.track].id);
            Game.menuTrackChanged();
        }, false);
        Dom.on(tm, "change", e -> {
            Options.team = Integer.parseInt(tm.getValue());
            com.grid2026.bridge.Storage.set("grid26.team", String.valueOf(Options.team));
            Game.menuTeamChanged();
        }, false);
        segOn("jMode", v -> {
            Options.mode = v;
            com.grid2026.bridge.Storage.set("grid26.mode", v);
        });
        segOn("jLaps", v -> {
            Options.laps = Integer.parseInt(v);
            com.grid2026.bridge.Storage.set("grid26.laps", v);
        });
        segOn("jForm", v -> {
            Options.form = v;
            com.grid2026.bridge.Storage.set("grid26.form", v);
        });
        segOn("jTts", v -> {
            Options.ttStart = v;
            com.grid2026.bridge.Storage.set("grid26.ttStart", v);
        });
        segOn("jDiff", v -> {
            Options.diff = com.grid2026.util.JsMath.parse(v);
            com.grid2026.bridge.Storage.set("grid26.diff", v);
        });
        segOn("jCam", v -> {
            Options.camMode = Integer.parseInt(v);
            com.grid2026.bridge.Storage.set("grid26.cam", v);
        });
        Dom.on(Dom.byId("jGo"), "click", e -> Game.startFromMenu(), false);
        LbView.install();
        Dom.on(Dom.byId("lbOpen1"), "click", e -> LbView.open(null), false);
        Dom.on(Dom.byId("lbOpen2"), "click", e -> LbView.open(null), false);
        // 計時賽：暫停時直接換賽道（車隊與設定保留；原 ttSel.onchange）
        Dom.El ttSel = Dom.byId("ttSel");
        Dom.on(ttSel, "change", e -> {
            int i = Integer.parseInt(ttSel.getValue());
            if (i == Options.track || i < 0) return;
            Options.track = i;
            show(null);
            Game.toast("載入 " + TrackDefs.ALL[i].zh + "…");
            com.grid2026.bridge.Js.timeout(Game::startRace, 30);
        }, false);
        Dom.on(Dom.byId("resume"), "click", e -> Game.pause(false), false);
        Dom.on(Dom.byId("restart"), "click", e -> Game.restart(), false);
        Dom.on(Dom.byId("quit"), "click", e -> Game.toMenu(), false);
        Dom.on(Dom.byId("fsBtn"), "click", e -> Dom.toggleFullscreen(), false);
        Dom.on(Dom.byId("again"), "click", e -> Game.restart(), false);
        Dom.on(Dom.byId("toMenu"), "click", e -> Game.toMenu(), false);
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
        segSet("pauseLine", lineMode());
        segSet("pauseLineStyle", "flat".equals(Settings.a("lineStyle")) ? "flat" : "3d");
        // 計時賽：切換賽道與排行榜（原 ttSwitchRender）
        boolean on = tt && (Game.session == null || !Game.session.race.tut);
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

    private static void segOn(String id, Pick p) {
        Dom.El el = Dom.byId(id);
        Dom.on(el, "click", e -> {
            Dom.El b = Dom.closest(e.getTarget(), "button");
            if (b == null) return;
            p.pick(b.getAttribute("data-v"));
            renderMenu();
        }, false);
    }

    private static void segSet(String id, String v) {
        Dom.El el = Dom.byId(id);
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            b.setAttribute("aria-pressed", String.valueOf(v.equals(b.getAttribute("data-v"))));
        }
    }

    /** 選單上的選擇與目前選項一致。 */
    public static void renderMenu() {
        Dom.byId("jTrack").setValue(String.valueOf(Options.track));
        Dom.byId("jTeam").setValue(String.valueOf(Options.team));
        segSet("jMode", Options.mode);
        segSet("jLaps", String.valueOf(Options.laps));
        segSet("jForm", Options.form);
        segSet("jTts", Options.ttStart);
        String[] ds = {"0.88", "0.92", "0.95", "0.975", "0.99", "1.005", "1.02"};
        String d = "0.975";
        for (int i = 0; i < ds.length; i++) if (Options.DIFFS[i] == Options.diff) d = ds[i];
        segSet("jDiff", d);
        segSet("jCam", String.valueOf(Options.camMode));
        boolean tt = Options.tt();
        Dom.byId("jLaps").getStyle().setProperty("opacity", tt ? ".45" : "1");
        Dom.byId("jForm").getStyle().setProperty("opacity", tt ? ".45" : "1");
        Dom.byId("jTts").getStyle().setProperty("opacity", tt ? "1" : ".45");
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
