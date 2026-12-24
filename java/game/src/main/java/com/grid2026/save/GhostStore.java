package com.grid2026.save;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Json;
import com.grid2026.bridge.Storage;
import com.grid2026.race.Ghost;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.ui.Page;
import org.teavm.jso.JSObject;

/**
 * 幽靈車的存檔（3.6）：每條賽道一筆，key 是 grid26.ghost.&lt;賽道 id&gt;，內容是 JSON
 * {v:1, g:賽道版本, t:圈速, n:筆數, pb:是不是個人最佳, team, name, ver, d:日期, p:壓縮的行車紀錄, q:壓縮的遙測}。
 * q 是 4.0.0-alpha.11 加的（可以沒有）；以前的版本不讀它，照樣播放。
 * 與計時賽排行榜一樣不分定點起步與飛行圈。空間不足時只有這一筆寫不進去，其他存檔不受影響。
 */
public final class GhostStore {
    private GhostStore() {
    }

    private static final String K = "grid26.ghost.";

    /** 幽靈車的摘要（排行榜畫面用）。 */
    public static final class Info {
        public double lap, date;
        public String name;
        public boolean pb, old;
    }

    /**
     * 賽道版本：排行榜用的形狀簽章，加上實際建出來的中心線與寬度的檢查碼——賽道形狀改過（即使忘了改簽章）舊的幽靈車就不播放。
     */
    public static String geo(TrackData T) {
        int c = 17;
        for (int i = 0; i < T.n; i += 4) {
            c = c * 31 + (int) Math.round(T.px[i] * 2);
            c = c * 31 + (int) Math.round(T.pz[i] * 2);
            c = c * 31 + (int) Math.round(T.hwa[i] * 10);
        }
        return Leaderboard.geoSig(T.def.id) + "#" + T.n + "." + (c & 0x7fffffff);
    }

    private static JSObject raw(String id) {
        String s = Storage.get(K + id);
        JSObject o = s == null ? null : Json.parse(s);
        return o != null && Js.isPlainObject(o) && Js.numv(o, "v") == 1 && Js.finite(o, "t") ? o : null;
    }

    /** 讀出這條賽道的幽靈車；沒有、壞掉、或賽道改過時是 null。 */
    public static Ghost load(TrackData T) {
        JSObject o = raw(T.def.id);
        if (o == null || !geo(T).equals(Js.strv(o, "g"))) return null;
        Ghost g = new Ghost();
        g.lap = Js.numv(o, "t");
        g.pb = Js.truthy(o, "pb");
        double tm = Js.numv(o, "team");
        g.team = tm >= 0 && tm < com.grid2026.car.Team.ALL.length ? (int) tm : 0;
        g.name = Settings.normalizePlayerName(Js.strv(o, "name"));
        g.ver = String.valueOf(Js.strv(o, "ver"));
        g.date = Js.numv(o, "d");
        g.geo = Js.strv(o, "g");
        double n = Js.numv(o, "n");
        if (Double.isNaN(n) || n < 2 || !g.decode(Js.strv(o, "p"), (int) n)) return null;
        g.decodeTel(Js.strv(o, "q"));
        return g;
    }

    /** 摘要（不解開行車紀錄）；cur = 目前建好的賽道（同一條時才能判斷賽道有沒有改過）。 */
    public static Info info(String id, TrackData cur) {
        JSObject o = raw(id);
        if (o == null) return null;
        Info f = new Info();
        f.lap = Js.numv(o, "t");
        f.date = Js.numv(o, "d");
        f.name = Settings.normalizePlayerName(Js.strv(o, "name"));
        f.pb = Js.truthy(o, "pb");
        String g = String.valueOf(Js.strv(o, "g"));
        f.old = cur != null && id.equals(cur.def.id) ? !geo(cur).equals(g) : !g.startsWith(Leaderboard.geoSig(id) + "#");
        return f;
    }

    public static void remove(String id) {
        Storage.remove(K + id);
    }

    /** 存這一圈，傳回 2；空間不夠放遙測時只存行車紀錄，傳回 1；還是放不下（或瀏覽器不給存）時傳回 0，原本的那一筆與其他存檔都不動。 */
    public static int save(TrackData T, Ghost g) {
        g.geo = geo(T);
        g.ver = Page.VERSION;
        g.date = Js.dateNow();
        JSObject o = Js.obj();
        Js.set(o, "v", 1);
        Js.set(o, "g", g.geo);
        Js.set(o, "t", Leaderboard.round(g.lap, 4));
        Js.set(o, "n", g.n);
        Js.set(o, "pb", g.pb ? 1 : 0);
        Js.set(o, "team", g.team);
        Js.set(o, "name", g.name);
        Js.set(o, "ver", g.ver);
        Js.set(o, "d", g.date);
        Js.set(o, "p", g.encode());
        String q = g.encodeTel();
        if (q != null) {
            Js.set(o, "q", q);
            if (Storage.trySet(K + T.def.id, Json.stringify(o))) return 2;
            Js.del(o, "q");
        }
        return Storage.trySet(K + T.def.id, Json.stringify(o)) ? 1 : 0;
    }

    /**
     * 剛跑完的有效圈要不要換掉目前的幽靈車（old = 目前的，沒有是 null；best = 這位車手在排行榜上原本的最快圈，沒有是 NaN）：
     * 沒有幽靈車 → 存（先有得追）；之後要比目前的幽靈車快，而且刷新了個人最佳——目前那一筆還不是個人最佳、或是別人跑的，只要比較快就換。
     */
    public static boolean better(Ghost old, double lap, double best, String me) {
        if (old == null) return true;
        if (lap >= old.lap) return false;
        return Double.isNaN(best) || lap < best || !old.pb || !old.name.equals(me);
    }

    // ================= 設定匯出、匯入 =================
    /** 全部的幽靈車（賽道 id → 存檔原文）；一筆都沒有時是 null。 */
    public static JSObject all() {
        JSObject o = Js.obj();
        boolean any = false;
        for (TrackDef d : TrackDefs.ALL)
            if (raw(d.id) != null) {
                Js.set(o, d.id, Storage.get(K + d.id));
                any = true;
            }
        return any ? o : null;
    }

    /**
     * 匯入：這台裝置沒有、賽道改過、或匯入的比較快才寫入（不會用比較慢的蓋掉）。傳回 {寫入幾筆, 空間不足沒寫入幾筆, 保留原本幾筆}。
     */
    public static int[] restore(JSObject o) {
        int[] r = new int[3];
        if (o == null || !Js.isPlainObject(o)) return r;
        for (TrackDef d : TrackDefs.ALL) {
            String s = Js.strv(o, d.id);
            JSObject in = s == null ? null : Json.parse(s), my = raw(d.id);
            if (in == null || !Js.isPlainObject(in) || Js.numv(in, "v") != 1 || !Js.finite(in, "t") || !Js.finite(in, "n")) continue;
            if (!new Ghost().decode(Js.strv(in, "p"), (int) Js.numv(in, "n"))) continue;
            if (my != null && String.valueOf(Js.strv(my, "g")).equals(Js.strv(in, "g")) && Js.numv(my, "t") <= Js.numv(in, "t")) r[2]++;
            else if (Storage.trySet(K + d.id, s)) r[0]++;
            else r[1]++;
        }
        return r;
    }
}
