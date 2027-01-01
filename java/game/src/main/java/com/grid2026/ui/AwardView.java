package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.race.Options;
import com.grid2026.race.Quali;
import com.grid2026.race.RaceSession;
import com.grid2026.race.Rules;
import com.grid2026.save.Awards;

/** 成就的畫面：首頁的按鍵（解鎖了幾個）、清單視窗、解鎖通知，以及一場正賽結束時的判斷。資料在 {@link Awards}。 */
public final class AwardView {
    private AwardView() {
    }

    static final String CSS = "#ach{z-index:90}\n#ach .res{max-width:860px;width:100%}\n#ach .acBar{height:8px;margin:8px 0 0;border-radius:4px;background:rgba(255,255,255,.12);overflow:hidden}\n#ach .acBar i{display:block;height:100%;background:var(--signal)}\n"
            + "#ach h3{margin:14px 0 6px;font:700 14px var(--f-display);letter-spacing:.1em;color:var(--signal)}\n#ach ul{list-style:none;margin:0;padding:0;display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:6px 10px}\n"
            + "#ach li{display:grid;grid-template-columns:26px minmax(0,1fr);gap:0 10px;align-items:center;padding:8px 10px;border:1px solid var(--rule);border-radius:8px;background:rgba(11,16,22,.6)}\n"
            + "#ach li.on{border-color:var(--signal);background:rgba(242,179,61,.12)}\n#ach li>i{display:flex;align-items:center;justify-content:center;width:24px;height:24px;border:2px solid var(--rule);border-radius:50%;box-sizing:border-box;font:800 14px/1 var(--f-body);color:#0b1016}\n"
            + "#ach li.on>i{border-color:var(--signal);background:var(--signal)}\n#ach li b{font:600 14px/1.35 var(--f-body)}\n#ach li em{margin-left:8px;font:600 11px var(--f-mono);color:var(--signal);white-space:nowrap}\n#ach li small{display:block;font:500 12px/1.45 var(--f-body);color:var(--dim)}\n#ach li .acBar{height:5px;margin-top:6px}\n"
            + "#ach:not(#z) #achClose{position:sticky;bottom:0;z-index:2;margin-top:12px;width:100%;box-shadow:0 0 0 8px #0f151d,0 calc(10px + var(--sab)) 0 8px #0f151d}\n@media (max-width:600px){#ach ul{grid-template-columns:minmax(0,1fr)}}\n"
            // 手機、平板直拿的選車隊那一步沒有上面那排按鍵：放在引擎聲旁邊
            + "#achOpen2{display:none}\nbody.mflow #achOpen2{display:inline-block}\n@media (max-width:345px){#carCtl:not(#z) .mini-btn{padding-left:9px;padding-right:9px}}\n@media (max-width:1250px){body:not(.compact) #menu .topbar .tools .mini-btn{padding-left:9px;padding-right:9px}}\n"
            + ":is(#achOpen,#achOpen2) b{margin-left:5px;color:var(--signal);font-family:var(--f-mono)}\n"
            + "#achPop{position:fixed;z-index:96;left:50%;top:calc(12px + var(--sat));transform:translateX(-50%);box-sizing:border-box;width:max-content;max-width:min(520px,calc(100vw - 24px));padding:9px 16px;border:1px solid var(--signal);border-radius:10px;background:#141b24;color:var(--ink);box-shadow:0 6px 24px rgba(0,0,0,.5);font:600 14px/1.45 var(--f-body);text-align:left;cursor:pointer}\n"
            + "#achPop[hidden]{display:none}\n#achPop span{display:block;color:var(--signal);font-size:12px}\n";

    static String html() {
        return "<div class=\"ov dim\" id=\"ach\" hidden><div class=\"res card\"><div class=\"eyebrow\">成就</div><h2 id=\"achTitle\"></h2><div class=\"acBar\" aria-hidden=\"true\"><i id=\"achBar\"></i></div><div id=\"achList\"></div>"
                + "<button class=\"btn\" id=\"achClose\" type=\"button\">關閉</button></div></div><button id=\"achPop\" type=\"button\" aria-live=\"polite\" hidden></button>";
    }

    /** 通知還要顯示幾秒。 */
    private static double popT;

    /** 生涯與錦標賽的存檔讀好之後。 */
    static void install() {
        Dom.El tut = Dom.byId("openTut"), note = Dom.query("#carCtl .carHint");
        tut.getParentElement().insertBefore(button("achOpen"), tut);
        note.getParentElement().insertBefore(button("achOpen2"), note);
        Dom.on(Dom.byId("achClose"), "click", e -> close(), false);
        Dom.on(Dom.byId("achPop"), "click", e -> {
            popT = 0;
            Dom.byId("achPop").setHidden(true);
            open();
        }, false);
        Awards.load();
        label();
    }

    private static Dom.El button(String id) {
        Dom.El b = Dom.create("button");
        b.setAttribute("id", id);
        b.setAttribute("type", "button");
        b.setClassName("mini-btn");
        Dom.on(b, "click", e -> open(), false);
        return b;
    }

    private static void label() {
        for (String id : new String[] {"achOpen", "achOpen2"}) {
            Dom.El b = Dom.byId(id);
            b.setInnerHTML("成就<b>" + Awards.count() + "/" + Awards.ALL.length + "</b>");
            b.setAttribute("aria-label", "成就，已解鎖 " + Awards.count() + " 個，共 " + Awards.ALL.length + " 個");
        }
    }

    // ================= 清單 =================
    public static boolean isOpen() {
        return !Dom.byId("ach").isHidden();
    }

    public static void close() {
        Dom.byId("ach").setHidden(true);
    }

    static void open() {
        Awards.times(Game.track);
        label();
        int n = Awards.count(), all = Awards.ALL.length;
        Dom.byId("achTitle").setTextContent("已解鎖 " + n + " / " + all);
        Dom.byId("achBar").getStyle().setProperty("width", Js.fixed(100.0 * n / all, 1) + "%");
        StringBuilder b = new StringBuilder();
        String g = "";
        for (Awards.Item i : Awards.ALL) {
            if (!i.group.equals(g)) b.append(g.isEmpty() ? "" : "</ul>").append("<h3>").append(g = i.group).append("</h3><ul>");
            boolean on = Awards.has(i.id);
            String p = on ? "" : Awards.progress(i.id);
            double part = on ? Double.NaN : Awards.share(i.id);
            b.append("<li class=\"").append(on ? "on" : "").append("\"><i role=\"img\" aria-label=\"").append(on ? "已解鎖" : "未解鎖").append("\">").append(on ? "✓" : "").append("</i><div><b>").append(i.name).append("</b>")
                    .append(p.isEmpty() ? "" : "<em>" + p + "</em>").append("<small>").append(i.how).append("</small>")
                    .append(Double.isNaN(part) ? "" : "<div class=\"acBar\" aria-hidden=\"true\"><i style=\"width:" + Js.fixed(100 * part, 1) + "%\"></i></div>").append("</div></li>");
        }
        Dom.byId("achList").setInnerHTML(b.append("</ul>").toString());
        Dom.byId("ach").setHidden(false);
        Dom.scrollTop(Dom.byId("ach"), 0);
    }

    // ================= 判斷 =================
    /** 一場正賽的正式成績出來，錦標賽與生涯也計分之後。 */
    static void race(RaceSession S, Standings R) {
        if (S.tut || Bench.on() || Js.query("podium") != null) return;
        if (R.me >= 0 && R.rows.get(R.me).finished && !R.rows.get(R.me).out) {
            Standings.Row me = R.rows.get(R.me);
            boolean win = R.me == 0;
            Awards.best(false, R.me + 1);
            Awards.unlock("finish", true);
            Awards.unlock("points", R.me < 10);
            Awards.unlock("podium", R.me < 3);
            Awards.unlock("win", win);
            Awards.unlock("clean", me.pen == 0);
            Awards.unlock("fastest", me.fastest);
            Awards.unlock("comeback", win && S.race.startPos == 0);
            Awards.unlock("polewin", win && Quali.grid != null && R.grid == 1);
            Awards.unlock("rain", win && "rain".equals(Options.wx));
            Awards.unlock("safety", win && S.scOut);
            Awards.unlock("legend", win && Options.diff >= Options.DIFFS[Options.DIFFS.length - 1]);
            Awards.unlock("limiter", limiter(S));
        }
        Awards.season();
        Awards.career();
    }

    /** 進站換過胎，全程自己按限速器，沒有維修道超速的罰時。 */
    private static boolean limiter(RaceSession S) {
        int k = S.cars.indexOf(S.player);
        for (Rules.Rec e : S.race.rules.recs) if (e.k == k && e.type == Rules.R_PIT) return false;
        if (S.autoLim) return false;
        for (Rules.Pit p : S.race.rules.pits) if (p.k == k) return true;
        return false;
    }

    /** 排位賽跑完一圈。 */
    static void quali() {
        if (Quali.best >= 1e9) return;
        int p = Quali.place(Quali.best, 2);
        Awards.best(true, p);
        Awards.unlock("pole", p == 1);
    }

    // ================= 通知 =================
    /** 每格：開車時用短提示，在選單與結算時用上方的卡片；載入中、頒獎、重播時先等著。 */
    static void tick(double dt) {
        Dom.El pop = Dom.byId("achPop");
        if (popT > 0 && ((popT -= dt) <= 0 || !pageUp())) {
            popT = 0;
            pop.setHidden(true);
        }
        if (Awards.fresh.isEmpty() || popT > 0) return;
        boolean drive = Game.driving();
        if (drive ? Hud.toasting() : !pageUp()) return;
        StringBuilder b = new StringBuilder();
        int n = Awards.fresh.size();
        for (int i = 0; i < Math.min(3, n); i++) b.append(i > 0 ? "、" : "").append(Awards.fresh.get(i).name);
        if (n > 3) b.append("…");
        String head = n > 1 ? "解鎖 " + n + " 個成就" : "解鎖成就";
        if (drive) Hud.toast(head + "：" + b, 2.4);
        else {
            pop.setInnerHTML("<span>" + head + "</span>" + b);
            pop.setHidden(false);
            popT = 6;
        }
        Awards.fresh.clear();
        label();
    }

    private static boolean pageUp() {
        if (Flow.nav || !Dom.byId("veil").isHidden()) return false;
        for (String s : Screens.SCREENS) if (!Dom.byId(s).isHidden()) return true;
        return false;
    }
}
