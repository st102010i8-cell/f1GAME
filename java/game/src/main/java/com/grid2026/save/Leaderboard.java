package com.grid2026.save;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Json;
import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.track.TrackDefs;
import org.teavm.jso.JSObject;

/**
 * 計時賽排行榜與賽道紀錄（原 js/screens.js 的 lbAdd、ttKey）。存檔格式與原版相同：
 * <ul>
 *   <li>grid26.lb.&lt;賽道 id&gt;：最快的 10 圈，JSON 陣列，每筆 {t, s:[三段], team, num, name, ty, core, d}；</li>
 *   <li>grid26.tt.&lt;賽道 id&gt;：賽道紀錄（秒，小數 3 位的字串），grid26.tt.&lt;id&gt;.name：紀錄保持人。</li>
 * </ul>
 */
public final class Leaderboard {
    private Leaderboard() {
    }

    /** 每條賽道保留幾筆。 */
    public static final int KEEP = 10;
    private static double lastD = 0;
    /** 剛加入的那一筆的時間戳（排行榜畫面標成新紀錄）。 */
    public static double lbNew = 0;

    /** 賽道紀錄的 key（原 ttKey）。 */
    public static String ttKey() {
        return "grid26.tt." + TrackDefs.ALL[Options.track].id;
    }

    /**
     * 加入一圈（原 lbAdd）：lt = 圈速，sec = 三個分段，tyre = 配方代號。傳回在前 10 名中的位置，沒進榜為 -1。
     */
    public static int add(double lt, double[] sec, String tyre) {
        String id = TrackDefs.ALL[Options.track].id;
        JSObject a = Json.parse(orArr(Storage.get("grid26.lb." + id)));
        if (a == null || !Js.isArray(a)) a = Js.arr();
        Team t = Team.ALL[Options.team];
        JSObject e = Js.obj();
        Js.set(e, "t", round(lt, 3));
        JSObject s = Js.arr();
        for (double x : sec) Js.pushNum(s, round(x, 2));
        Js.set(e, "s", s);
        Js.set(e, "team", Options.team);
        Js.set(e, "num", t.nums[0]);
        Js.set(e, "name", Settings.playerName());
        Js.set(e, "ty", tyre != null ? tyre : "M");
        Js.set(e, "core", "java");
        lastD = Math.max(Js.dateNow(), lastD + 1);
        Js.set(e, "d", lastD);
        Js.push(a, e);
        int k = Js.sortByTKeep(a, e, KEEP);
        Storage.set("grid26.lb." + id, Json.stringify(a));
        if (k >= 0) lbNew = lastD;
        return k;
    }

    private static String orArr(String v) {
        return v == null || v.isEmpty() ? "[]" : v;
    }

    /** JS 的 +x.toFixed(d)。 */
    public static double round(double x, int d) {
        return com.grid2026.util.JsMath.parse(Js.fixed(x, d));
    }
}
