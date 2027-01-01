package com.grid2026.save;

import com.grid2026.bridge.Storage;
import com.grid2026.race.Ghost;
import com.grid2026.race.GhostCode;
import com.grid2026.track.TrackBuilder;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;

/**
 * 朋友的幽靈車（4.0.0-alpha.123）：每條賽道一台，key 是 grid26.friend.&lt;賽道 id&gt;，內容就是檢查過的代碼原文，每次讀出來再檢查一次。
 * grid26.chase.&lt;賽道 id&gt; = "me" 時改追自己的最快圈。不碰自己的幽靈車（{@link GhostStore}）、排行榜與其他存檔。
 */
public final class FriendStore {
    private FriendStore() {
    }

    private static final String K = "grid26.friend.", C = "grid26.chase.";

    /** 匯入的結果：err 不是 null 時什麼都沒有存。 */
    public static final class Result {
        public String err, id, name, was;
        public double lap;
    }

    /** 這條賽道的資料：已經載入的就用它，不然另外建一份（只算，不動畫面）。 */
    private static TrackData track(String id, TrackData cur) {
        return cur != null && id.equals(cur.def.id) ? cur : TrackBuilder.build(TrackDefs.ALL[TrackDefs.indexOf(id)]);
    }

    /** 貼上的文字 → 檢查 → 存。cur = 目前載入的賽道（可以是 null）。 */
    public static Result add(String text, TrackData cur) {
        Result r = new Result();
        GhostCode.Out o = GhostCode.decode(text);
        r.err = o.err;
        if (r.err != null) return r;
        TrackData T = track(o.id, cur);
        r.err = GhostCode.fits(o, T, GhostStore.geo(T));
        if (r.err != null) return r;
        Ghost old = peek(o.id);
        if (!Storage.trySet(K + o.id, o.code)) {
            r.err = "這個瀏覽器的存檔空間不足，沒有存進去；其他存檔沒有動。";
            return r;
        }
        r.id = o.id;
        r.name = name(o.ghost);
        r.lap = o.ghost.lap;
        r.was = old != null && !name(old).equals(r.name) ? name(old) : null;
        chase(o.id, true);
        return r;
    }

    private static String name(Ghost g) {
        return Settings.normalizePlayerName(g.name);
    }

    private static GhostCode.Out read(String id) {
        String s = Storage.get(K + id);
        if (s == null) return null;
        GhostCode.Out o = GhostCode.decode(s);
        if (o.err != null || !id.equals(o.id)) return null;
        o.ghost.name = name(o.ghost);
        return o;
    }

    /** 排行榜畫面用（不檢查賽道版本）；沒有時 null。 */
    public static Ghost peek(String id) {
        GhostCode.Out o = read(id);
        return o == null ? null : o.ghost;
    }

    /** 比賽用：沒有、壞掉、或賽道改過時是 null。 */
    public static Ghost load(TrackData T) {
        GhostCode.Out o = read(T.def.id);
        return o == null || GhostCode.fits(o, T, GhostStore.geo(T)) != null ? null : o.ghost;
    }

    public static void remove(String id) {
        Storage.remove(K + id);
        Storage.remove(C + id);
    }

    /** 這條賽道追朋友（true）還是追自己。 */
    public static boolean chasing(String id) {
        return !"me".equals(Storage.get(C + id));
    }

    public static void chase(String id, boolean friend) {
        if (friend) Storage.remove(C + id);
        else Storage.set(C + id, "me");
    }

    /** 自己的最快圈 → 代碼；沒有幽靈車或賽道改過時是 null。 */
    public static String share(String id, TrackData cur) {
        if (GhostStore.info(id, null) == null) return null;
        TrackData T = track(id, cur);
        Ghost g = GhostStore.load(T);
        return g == null ? null : GhostCode.encode(g, id, GhostStore.geo(T));
    }
}
