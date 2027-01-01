package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.race.Options;
import com.grid2026.save.Leaderboard;
import com.grid2026.save.Medals;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Fmt;

/** 選賽道畫面的計時賽獎牌（4.0.0-alpha.34）：賽道卡片右上角的圓點，賽道資訊裡的三個目標時間。 */
final class MedalView {
    static final String CSS = ".mdl[hidden],#tsMedal[hidden]{display:none!important}.mdl{display:inline-block;width:10px;height:10px;border-radius:50%;background:#46525f;vertical-align:-1px;margin-right:4px}.mdl.m1{background:#c67b43}.mdl.m2{background:#cfd8e2}.mdl.m3{background:#ffc93c;box-shadow:0 0 6px rgba(255,201,60,.55)}\n"
            + "#trackScreen .trk .mdl{position:absolute;top:5px;right:5px;margin:0}\n"
            + "#tsMedal{display:flex;flex-wrap:wrap;gap:3px 12px;margin-top:5px;font:600 12px var(--f-mono);color:var(--dim)}#tsMedal span{white-space:nowrap;margin:0;font:inherit;color:inherit}#tsMedal .got{color:var(--ink)}#tsMedal .next{flex-basis:100%;font:500 12px var(--f-body);white-space:normal}\n"
            // 手機橫拿：賽道資訊只看得到幾行，最佳單圈與獎牌排到最前面
            + "@media (max-height:430px) and (orientation:landscape){body.compact #tdPaneInfo .tsBest{order:-1}#tsMedal{gap:2px 9px}}\n";

    private MedalView() {
    }

    /** 全部賽道卡片與所選賽道的目標時間。 */
    static void render() {
        String me = Settings.playerName();
        Dom.El trks = Dom.byId("trks");
        for (int k = 0; k < TrackDefs.ALL.length && k < trks.getChildElementCount(); k++) {
            int m = Medals.mine(TrackDefs.ALL[k].id, me, Game.track);
            Dom.El card = Dom.child(trks, k), dot = Dom.query("#trk-" + TrackDefs.ALL[k].id + " .mdl");
            if (dot == null) {
                if (m == Medals.NONE) continue;
                dot = Dom.create("i");
                card.appendChild(dot);
            }
            dot.setHidden(m == Medals.NONE);
            dot.setClassName("mdl m" + m);
            dot.setAttribute("title", "計時賽" + Medals.NAME[m]);
        }
        detail(TrackDefs.ALL[Options.track], me);
    }

    private static void detail(TrackDef def, String me) {
        Dom.El box = Dom.byId("tsMedal");
        if (box == null) {
            box = Dom.create("div");
            box.setAttribute("id", "tsMedal");
            Dom.byId("tsBestBy").getParentElement().appendChild(box);
        }
        double[] t = Medals.targets(def.id, Game.track);
        box.setHidden(t == null);
        if (t == null) return;
        double best = Leaderboard.bestEver(def.id, me);
        int got = Medals.of(t, best);
        StringBuilder b = new StringBuilder();
        for (int m = Medals.GOLD; m >= Medals.BRONZE; m--) {
            b.append("<span class=\"").append(got >= m ? "got" : "").append("\"><i class=\"mdl m").append(m).append("\"></i>").append(Fmt.lap(t[m])).append("</span>");
        }
        if (got == Medals.GOLD) b.append("<span class=\"next got\">已經拿到金牌</span>");
        else if (!Double.isNaN(best)) b.append("<span class=\"next\">").append(Screens.esc(me)).append("再快 ").append(gap(best - t[got + 1])).append(" 秒就是").append(Medals.NAME[got + 1]).append("</span>");
        box.setInnerHTML(b.toString());
    }

    private static String goalKey = "", goalText = "";

    /** 計時賽名次框下面的一行：下一面獎牌的目標時間（每跑完一圈才重算，laps 是跑完的圈數）。 */
    static String goal(int laps) {
        String day = DailyView.hudGoal();
        if (day != null) return day;
        TrackDef def = TrackDefs.ALL[Options.track];
        String me = Screens.playerName(), k = def.id + "|" + laps + "|" + me;
        if (k.equals(goalKey)) return goalText;
        goalKey = k;
        double[] t = Medals.targets(def.id, Game.track);
        int got = Medals.of(t, Leaderboard.bestEver(def.id, me));
        goalText = t == null ? "" : got == Medals.GOLD ? "金牌已拿到" : Medals.NAME[got + 1] + "目標 " + Fmt.lap(t[got + 1]);
        return goalText;
    }

    /** 差距，無條件進位到 0.01 秒（剛好差一點點時不會顯示 0.00）。 */
    static String gap(double d) {
        return Js.fixed(Math.ceil(Math.max(0, d) * 100 - 1e-6) / 100, 2);
    }
}
