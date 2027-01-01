package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.CarState;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import com.grid2026.race.Options;
import com.grid2026.race.Quali;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Fmt;

import java.util.List;

/** 排位賽的畫面：跑完一圈後的排位結果（再跑一圈、進入正賽）、暫停選單的按鈕、名次框下面的一行。資料與規則在 {@link Quali}。 */
final class QualiView {
    private QualiView() {
    }

    static final String CSS = "#quali .res{max-width:680px;width:100%;display:flex;flex-direction:column;max-height:calc(100vh - 24px - var(--sat) - var(--sab));max-height:calc(100dvh - 24px - var(--sat) - var(--sab));overflow:hidden}\n#quali h2{margin-bottom:2px}\n#quali .qW{flex:1 1 auto;min-height:92px;overflow-y:auto;margin-top:8px}\n"
            + "#quali td{padding:5px 6px;white-space:nowrap}\n#quali td:first-child{width:1%}\n#quali .dot{display:inline-block;width:9px;height:9px;border-radius:50%;margin-right:7px;box-shadow:0 0 0 1px rgba(255,255,255,.25)}\n"
            + "#quali .qAct{flex:none;display:grid;grid-template-columns:minmax(0,1.3fr) minmax(0,1fr) minmax(0,.8fr);gap:8px;margin-top:10px}\n#quali .qAct .btn{width:100%;min-width:0;margin:0}\n#quali [hidden]{display:none}\n"
            + "@media (max-width:600px){#quali .qAct{grid-template-columns:minmax(0,1fr) minmax(0,1fr)}#quali #qRace{grid-column:1 / -1}#quali .qTeam{display:none}}\n"
            + "body #optStart,body #crStart{display:grid;grid-template-columns:repeat(3,minmax(0,1fr))}\n@media (max-height:480px){#quali .res{padding-top:8px;padding-bottom:8px}#quali h2{font-size:26px;line-height:1.1}#quali .qAct{margin-top:6px}}\nbody.compact #quali td{padding:4px 5px;font-size:12px}\nbody.compact #quali .qAct .btn{font-size:14px;padding:8px 6px}\n";

    static String html() {
        return "<div class=\"ov dim\" id=\"quali\" hidden><div class=\"res card\"><div class=\"eyebrow\" id=\"qEye\"></div><h2 id=\"qTitle\"></h2><p class=\"note\" id=\"qNote\" style=\"margin:0\"></p>"
                + "<div class=\"qW\" id=\"qW\"><table><tbody id=\"qBody\"></tbody></table></div>"
                + "<div class=\"qAct\"><button class=\"btn\" id=\"qRace\" type=\"button\"></button><button class=\"btn ghost\" id=\"qMore\" type=\"button\"></button><button class=\"btn ghost\" id=\"qQuit\" type=\"button\">回到車庫</button></div></div></div>";
    }

    /** Screens 安裝之後（暫停選單要多一個按鈕）。 */
    static void install() {
        Dom.El b = Dom.create("button");
        b.setAttribute("id", "pQuali");
        b.setAttribute("type", "button");
        b.setClassName("btn ghost");
        b.setHidden(true);
        Dom.byId("quit").getParentElement().insertBefore(b, Dom.byId("quit"));
        Dom.on(b, "click", e -> race(), false);
        Dom.on(Dom.byId("qRace"), "click", e -> race(), false);
        Dom.on(Dom.byId("qMore"), "click", e -> Game.startRace(null, true), false);
        Dom.on(Dom.byId("qQuit"), "click", e -> Game.toTeams(false), false);
    }

    /** 用目前的成績進入正賽。 */
    private static void race() {
        if (Flow.nav) return;
        Quali.close();
        Game.startRace(null, true);
    }

    private static boolean has() {
        return Quali.best < 1e9;
    }

    private static int place() {
        return has() ? Quali.place(Quali.best, 2) : Quali.rivals.size() + 1;
    }

    /** 暫停選單：重新開始變成再跑一圈，多一個直接進入正賽。 */
    static void pause() {
        Dom.El r = Dom.byId("restart"), q = Dom.byId("pQuali");
        q.setHidden(!Quali.on);
        r.setTextContent(Quali.on ? "重跑" : "重新開始");
        Dom.setDisabled(r, Quali.on && Quali.left() == 0);
        Dom.byId("resume").setTextContent(Quali.on ? "繼續排位" : "繼續比賽");
        if (Quali.on) q.setTextContent("進入正賽 · 第 " + place() + " 位起跑");
    }

    /** 名次框下面的一行：還沒過第一段時是桿位的時間，之後是跑到現在排第幾。 */
    static String goal(CarState p) {
        int k = Quali.soFar(p);
        return k > 0 ? "排位 · 暫列第 " + k : "桿位 " + Fmt.lap(Math.min(Quali.pole(), Quali.best));
    }

    /** 名次框的大字：這一圈暫列第幾；還不知道時用最快的一圈，都沒有就不寫名次。 */
    static String pos(CarState p) {
        int k = Quali.soFar(p);
        return k > 0 ? "P" + k : has() ? "P" + place() : "P—";
    }

    /** 排位結果。 */
    static void show() {
        List<Quali.Row> l = Quali.table();
        int pos = place(), left = Quali.left();
        double pole = l.get(0).t;
        Dom.byId("qEye").setTextContent("排位賽 · " + TrackDefs.ALL[Options.track].zh + " · 第 " + Quali.run + " / " + Quali.MAX + " 次");
        Dom.byId("qTitle").setTextContent(!Quali.valid ? "這一圈不計" : Quali.last <= Quali.best ? pos == 1 ? "桿位！" : "第 " + pos + " 位" : "沒有更快");
        Dom.byId("qNote").setTextContent(!Quali.valid ? "超出賽道界線。" + (has() ? "成績還是 " + Fmt.lap(Quali.best) + "，第 " + pos + " 位。" : left > 0 ? "再跑一圈，或從最後一位起跑。" : "沒有有效的成績，從最後一位起跑。")
                : "這一圈 " + Fmt.lap(Quali.last) + (Quali.last > Quali.best ? "，最快的是 " + Fmt.lap(Quali.best) + "，第 " + pos + " 位。" : pos > 1 ? "，離桿位 " + Js.fixed(Quali.best - pole, 3) + " 秒。" : "，比第 2 位快 " + Js.fixed(l.get(1).t - Quali.best, 3) + " 秒。"));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            Quali.Row r = l.get(i);
            Team t = Team.ALL[r.ti];
            b.append("<tr class=\"").append(r.me ? "me" : "").append("\"><td>").append(i + 1).append("</td><td><i class=\"dot\" style=\"background:").append(t.base).append("\"></i>#").append(CarNumber.of(r.ti, r.k)).append(' ')
                    .append(Screens.esc(r.me ? Screens.playerName() : com.grid2026.save.Career.name(com.grid2026.save.Career.driver(r.ti, r.k)))).append("</td><td class=\"qTeam\">").append(Screens.esc(t.name)).append("</td><td class=\"r\">")
                    .append(r.t < 1e9 ? Fmt.lap(r.t) : "沒有成績").append("</td><td class=\"r\">").append(i > 0 && r.t < 1e9 ? "+" + Js.fixed(r.t - pole, 3) : "").append("</td></tr>");
        }
        Dom.byId("qBody").setInnerHTML(b.toString());
        Dom.byId("qRace").setTextContent("進入正賽 · 第 " + pos + " 位起跑");
        Dom.byId("qMore").setTextContent("再跑一圈（剩 " + left + " 次）");
        Dom.byId("qMore").setHidden(left == 0);
        Screens.show("quali");
        Dom.centerIn(Dom.query("#qBody tr.me"), Dom.byId("qW"));
    }
}
