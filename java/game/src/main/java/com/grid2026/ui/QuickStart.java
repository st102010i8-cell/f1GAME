package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Storage;
import com.grid2026.race.Options;
import com.grid2026.save.Season;
import com.grid2026.track.TrackDefs;

/**
 * 「直接開始」（4.0.0-alpha.23）：在選車隊的畫面用上次的賽道與比賽設定馬上開賽，不必再走選賽道那一步。
 * 選過賽道的人才會看到；錦標賽進行中時是接著跑下一站。電腦版放在「下一步」下面，手機放在車隊列上面。
 */
final class QuickStart {
    private QuickStart() {
    }

    static final String CSS = ".qStart{display:block;width:100%;padding:10px 14px;border-radius:8px;border:1px solid var(--signal);background:rgba(11,16,22,.72);color:var(--ink);font:600 14px var(--f-body);cursor:pointer;text-align:center}\n"
            + ".qStart b{color:var(--signal);font-weight:700;margin-right:6px}\n.qStart[hidden],.qStart.qm{display:none}\n"
            + "body.mflow[data-mstep~=\"1\"] #menu .qStart.qm:not([hidden]){display:block;position:fixed;pointer-events:auto;width:auto;max-width:calc(100vw - var(--sl) - var(--sr));white-space:nowrap;"
            + "left:50%;transform:translateX(-50%);bottom:calc(var(--navH) + 64px);min-height:42px}\n"
            // 電腦與平板橫拿：和「下一步」排成一列，矮的視窗也看得到
            + ".cta.two{grid-template-columns:minmax(0,1fr) minmax(0,1.15fr)}.cta.two .ctaSum,.cta.two .disclaim{grid-column:1 / -1}.cta.two #toTracks{padding:10px 6px;font-size:16px;letter-spacing:.06em}"
            + ".cta.two .qStart{order:0;padding:8px 6px;font-size:13px;line-height:1.35}.cta.two .qStart b{display:block;margin:0;font-size:15px}\n"
            // 橫拿：靠右，不擋住中間的車
            + "@media (orientation:landscape){body.mflow[data-mstep~=\"1\"] #menu .qStart.qm:not([hidden]){left:auto;right:var(--sr);transform:none}}\n";

    private static Dom.El side, main;

    static void install() {
        side = make("qStart");
        Dom.El next = Dom.byId("toTracks");
        next.getParentElement().insertBefore(side, next);
        main = make("qStart qm");
        Dom.byId("mTeam").getParentElement().appendChild(main);
        render();
    }

    private static Dom.El make(String cls) {
        Dom.El b = Dom.create("button");
        b.setAttribute("type", "button");
        b.setClassName(cls);
        Dom.on(b, "click", e -> Flow.tap(e, () -> {
            MobileFlow.mstep = 2;
            Game.startRace();
        }), false);
        return b;
    }

    /** 賽道、模式、圈數或錦標賽改變之後更新文字。 */
    static void render() {
        if (side == null) return;
        boolean known = Storage.get("grid26.track") != null, cup = !Options.tt() && Season.counts(Options.track);
        String zh = TrackDefs.ALL[Options.track].zh;
        String t = cup ? "<b>繼續錦標賽</b>第 " + (Season.raced() + 1) + " / " + Season.size() + " 站 · " + zh
                : "<b>直接開始</b>" + zh + " · " + (Options.tt() ? "計時賽" : "正賽 " + Options.laps + " 圈");
        for (Dom.El b : new Dom.El[] {side, main}) {
            b.setInnerHTML(t);
            b.setHidden(!known && !cup);
        }
        side.getParentElement().getClassList().toggle("two", known || cup);
    }
}
