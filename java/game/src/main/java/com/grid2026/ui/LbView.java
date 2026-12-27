package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.save.GhostStore;
import com.grid2026.save.Leaderboard;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.tyre.Tyres;
import com.grid2026.util.Fmt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 計時賽排行榜視窗（原 js/screens.js 的 lbRender、showLB 與 index.html 的 #lb）。
 *
 * <p>可以看單一賽道（最快 10 筆＋灰色的基準成績）或全部賽道的總榜。目前車手的成績有亮框，個人最快標 PB，剛跑出來的標 NEW；
 * 每筆旁邊標出是新版（Java）還是經典版（JS）跑的。標記、class 與文字照原版。
 */
public final class LbView {
    private LbView() {
    }

    /** 目前看的賽道 id，"all" = 總榜（原 lbFilter）。 */
    private static String filter;
    /** 打開前在哪個畫面（關閉時回去用；手機分步流程的第 3 步）。 */
    private static Runnable onClose;

    /** 啟動時一次：賽道選單、關閉鈕。 */
    static void install() {
        Dom.El sel = Dom.byId("lbTrack");
        StringBuilder b = new StringBuilder("<option value=\"all\">全部賽道（總榜）</option>");
        for (TrackDef t : TrackDefs.ALL) b.append("<option value=\"").append(t.id).append("\">").append(Screens.esc(t.zh)).append(' ').append(Screens.esc(t.name)).append("</option>");
        sel.setInnerHTML(b.toString());
        Dom.on(sel, "change", e -> {
            filter = sel.getValue();
            render();
        }, false);
        Dom.on(Dom.byId("lbClose"), "click", e -> close(), false);
    }

    /** 打開（原 showLB）：預設看目前選的賽道。 */
    public static void open(Runnable closed) {
        onClose = closed;
        filter = TrackDefs.ALL[Options.track].id;
        Dom.byId("lbTrack").setValue(filter);
        render();
        Dom.byId("lb").setHidden(false);
    }

    public static boolean isOpen() {
        return !Dom.byId("lb").isHidden();
    }

    public static void close() {
        Dom.byId("lb").setHidden(true);
        Runnable r = onClose;
        onClose = null;
        if (r != null) r.run();
    }

    private static TrackDef def(String id) {
        for (TrackDef t : TrackDefs.ALL) if (t.id.equals(id)) return t;
        return null;
    }

    /** 目前載入的賽道（算基準成績用）：比賽中的或選單背景的。 */
    private static TrackData loaded() {
        if (Game.session != null) return Game.session.T;
        return Game.track;
    }

    /** 重畫表格（原 lbRender）。 */
    static void render() {
        String cur = Settings.playerName();
        boolean all = "all".equals(filter);
        List<Leaderboard.Row> own = new ArrayList<>(), old = new ArrayList<>(), worn = new ArrayList<>(); // old：路寬改變前的成績、worn：輪胎還會磨耗時的成績，各自分開排名
        if (all) for (TrackDef t : TrackDefs.ALL) {
            own.addAll(Leaderboard.load(t.id));
            worn.addAll(Leaderboard.loadWorn(t.id));
            old.addAll(Leaderboard.loadOld(t.id));
        }
        else {
            own.addAll(Leaderboard.load(filter));
            worn.addAll(Leaderboard.loadWorn(filter));
            old.addAll(Leaderboard.loadOld(filter));
        }
        Map<String, Double> bestOf = new HashMap<>();
        for (Leaderboard.Row r : own) {
            if (!r.name.equals(cur)) continue;
            Double b = bestOf.get(r.trk);
            if (b == null || r.t < b) bestOf.put(r.trk, r.t);
        }
        List<Leaderboard.Row> bench = all ? new ArrayList<>() : Leaderboard.bench(filter, loaded());
        List<Leaderboard.Row> rows = new ArrayList<>(own);
        rows.addAll(bench);
        rows.sort((a, b) -> Double.compare(a.t, b.t)); // 穩定排序，同原版 Array.sort
        old.sort((a, b) -> Double.compare(a.t, b.t));
        worn.sort((a, b) -> Double.compare(a.t, b.t));
        int newN = rows.size(), oldN = newN + worn.size();
        rows.addAll(worn);
        rows.addAll(old);
        TrackDef fd = all ? null : def(filter);
        Dom.byId("lbTitle").setTextContent(all ? "全部賽道 · 總榜" : fd != null ? fd.zh + " " + fd.name : filter);
        Dom.byId("lbCur").setTextContent(cur);
        Dom.byId("lbHead").setInnerHTML("<tr><th>#</th><th>車手</th>" + (all ? "<th>賽道</th>" : "") + "<th>單圈</th>" + (all ? "" : "<th>S1 / S2 / S3</th>") + "<th>車隊</th><th>輪胎</th></tr>");
        StringBuilder b = new StringBuilder();
        if (newN == 0) {
            b.append("<tr class=\"empty\"><td colspan=\"6\">").append(all ? "還沒有任何單圈紀錄。選一條賽道跑一圈計時賽，成績就會出現在這裡。" : old.isEmpty() && worn.isEmpty() ? "這條賽道還沒有紀錄。" : "目前的賽道還沒有紀錄。").append("</td></tr>");
        }
        for (int k = 0; k < rows.size(); k++) {
            Leaderboard.Row r = rows.get(k);
            if (k == newN && !worn.isEmpty()) b.append("<tr class=\"lbSep\"><td colspan=\"6\">計時賽輪胎還會磨耗時（4.0.0-alpha.83 以前，以及經典版）的成績，不和上面一起排名</td></tr>");
            if (k == oldN) b.append("<tr class=\"lbSep\"><td colspan=\"6\">舊版賽道（4.0.0-alpha.6 改變路寬以前，以及經典版）的成績，不和上面一起排名</td></tr>");
            boolean mine = !r.ai && cur.equals(r.name);
            Team tm = r.team >= 0 ? Team.ALL[r.team] : Team.ALL[0];
            boolean tyOk = "S".equals(r.ty) || "M".equals(r.ty) || "H".equals(r.ty);
            int ti = tyOk ? Tyres.index(r.ty) : 1;
            boolean isNew = r.d == r.d && r.d != 0 && r.d == Leaderboard.lbNew;
            Double bo = bestOf.get(r.trk);
            boolean isPB = mine && !r.old && bo != null && r.t == bo;
            String tag = isNew && isPB ? "<span class=\"tag\">NEW PB</span>" : isNew ? "<span class=\"tag\">NEW</span>" : isPB ? "<span class=\"tag\">PB</span>" : "";
            String who = r.ai ? "<span class=\"lbName\">基準 · " + Screens.esc(tm.drivers[0]) + "</span>"
                    : "<span class=\"lbName\">" + Screens.esc(r.name) + "</span>" + (r.old ? "<span class=\"oldTag\">" + (r.worn ? "輪胎會磨耗" : "舊版賽道") + "</span>" : "") + coreTag(r) + (mine ? "<span class=\"meTag\">目前玩家</span>" : "");
            TrackDef rd = def(r.trk);
            b.append("<tr class=\"").append(r.ai ? "ai" : "me").append(mine ? " mine" : "").append(isNew ? " new" : "").append(r.old ? " old" : "").append("\"><td>").append(r.worn ? k - newN + 1 : r.old ? k - oldN + 1 : k + 1).append("</td><td class=\"cN\">").append(who).append("</td>");
            if (all) b.append("<td class=\"cS\">").append(Screens.esc(rd != null ? rd.zh : r.trk)).append("</td>");
            b.append("<td class=\"cL\">").append(Fmt.lap(r.t)).append(r.abs ? "<span class=\"absTag\" title=\"這一圈防鎖死煞車介入過\">ABS</span>" : "").append(tag).append("</td>");
            if (!all) b.append("<td class=\"cS\">").append(r.sec).append("</td>");
            b.append("<td class=\"cT\"><i class=\"tdot\" style=\"background:").append(tm.base).append("\"></i>").append(tm.code)
                    .append(r.num == r.num && r.num != 0 ? " #" + (long) r.num : "").append("</td>")
                    .append("<td class=\"cY\"><i class=\"tdot\" style=\"background:").append(Tyres.COL[ti]).append("\"></i>").append(Tyres.NAME[ti]).append("</td></tr>");
        }
        Dom.byId("lbBody").setInnerHTML(b.toString());
        int mineN = 0;
        for (Leaderboard.Row r : own) if (r.name.equals(cur)) mineN++;
        String note;
        if (all) note = !own.isEmpty() ? "共 " + own.size() + " 筆成績，依單圈時間排序（不同賽道的時間僅供參考）。ABS＝那一圈防鎖死煞車介入過。亮框是「" + cur + "」的成績；Java／JS 標出成績是哪一版跑出來的（含版本號）。" : "";
        else if (!own.isEmpty()) note = "每條賽道保留最快 " + Leaderboard.KEEP + " 筆成績，亮框是「" + cur + "」的成績" + (mineN != 0 ? "" : "（目前車手在這條賽道還沒有成績）")
                + (!bench.isEmpty() ? "；灰色是基準成績" : "") + "；ABS＝那一圈防鎖死煞車介入過；Java／JS 標出成績是哪一版跑出來的（含版本號）。";
        else note = !bench.isEmpty() ? "還沒有成績。灰色是依這條賽道算出來的基準成績，跑一圈計時賽就會上榜。" : "跑一圈計時賽就會上榜；選過這條賽道後也會列出基準成績。";
        Dom.byId("lbNote").setTextContent(note);
        ghostAsk = false;
        ghostRow();
    }

    /** 3.6：這條賽道的幽靈車（圈速、車手、刪除）；刪除要再按一次確認。 */
    private static boolean ghostAsk;

    private static void ghostRow() {
        Dom.El g = Dom.byId("lbGhost");
        GhostStore.Info f = "all".equals(filter) ? null : GhostStore.info(filter, loaded());
        g.setHidden(f == null);
        if (f == null) return;
        String txt = "幽靈車 <b>" + Fmt.lap(f.lap) + "</b> · " + Screens.esc(f.name) + (f.old ? "（賽道改過，不會播放）" : f.pb ? "" : "（還不是個人最佳）");
        g.setInnerHTML(ghostAsk ? "<span>確定刪除這條賽道的幽靈車（" + Fmt.lap(f.lap) + "）？排行榜成績不受影響。</span><span><button class=\"mini-btn del\" id=\"lbGhYes\" type=\"button\">刪除</button>"
                + "<button class=\"mini-btn\" id=\"lbGhNo\" type=\"button\">取消</button></span>" : "<span>" + txt + "</span><span><button class=\"mini-btn del\" id=\"lbGhDel\" type=\"button\">刪除幽靈車</button></span>");
        if (!ghostAsk) {
            Dom.on(Dom.byId("lbGhDel"), "click", e -> {
                ghostAsk = true;
                ghostRow();
            }, false);
            return;
        }
        String id = filter;
        Dom.on(Dom.byId("lbGhYes"), "click", e -> {
            GhostStore.remove(id);
            if (Game.session != null && Game.session.T.def.id.equals(id)) Game.session.ghost = null; // 正在跑這條：這一刻起就沒有幽靈車
            ghostAsk = false;
            ghostRow();
        }, false);
        Dom.on(Dom.byId("lbGhNo"), "click", e -> {
            ghostAsk = false;
            ghostRow();
        }, false);
    }

    /** 新版／經典版標記（原 lbCoreTag），加上跑出成績的版本號：Java 版寫了 ver 的顯示「Java 3.2.0」，經典版顯示「JS v2」。 */
    private static String coreTag(Leaderboard.Row r) {
        if ("java".equals(r.core)) {
            String v = r.ver != null && !r.ver.isEmpty() ? " " + Screens.esc(r.ver) : "";
            return "<span class=\"coreTag java\" title=\"新版（Java）" + (v.isEmpty() ? "" : " v" + v.trim()) + " 跑出的成績\">Java" + v + "</span>";
        }
        return "<span class=\"coreTag js\" title=\"經典版 v2（JavaScript）跑出的成績\">JS v2</span>";
    }
}
