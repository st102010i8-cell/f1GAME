package com.grid2026.save;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Json;
import com.grid2026.bridge.Storage;
import com.grid2026.util.JsMath;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import com.grid2026.race.Options;
import com.grid2026.track.TrackDefs;
import com.grid2026.ai.RacingLine;
import com.grid2026.track.TrackData;
import com.grid2026.track.Widths;
import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 計時賽排行榜與賽道紀錄（原 js/screens.js 的 lbAdd、ttKey）。存檔格式與原版相同：
 * <ul>
 *   <li>grid26.lb.&lt;賽道 id&gt;：最快的 10 圈，JSON 陣列，每筆 {t, s:[三段], team, num, name, ty, core, ver, abs, d}（ver = 跑出成績的版本號，3.2.0 起才有；abs = 1 這一圈防鎖死煞車介入過、0 沒有，4.0.0-alpha.5 起才有）；</li>
 *   <li>grid26.tt.&lt;賽道 id&gt;：賽道紀錄（秒，小數 3 位的字串），grid26.tt.&lt;id&gt;.name：紀錄保持人。</li>
 *   <li>4.0.0-alpha.6 改過路寬的 14 條賽道：新成績、紀錄、基準成績存在同樣的 key 後面加「.w1」；原本的 key 不動，
 *       排行榜標示「舊版賽道」另外列出。經典版的賽道沒有改，仍然讀寫原本的 key，所以它的成績也列在舊版賽道。</li>
 *   <li>4.0.0-alpha.84 起計時賽的輪胎不磨耗：成績與紀錄的 key 最後再加「.w0」，和磨耗時代的分開排名（4.0.0-alpha.85）；
 *       alpha.84 已經混進舊榜的成績在 {@link #split} 搬過來。基準成績和磨耗無關，key 不變。</li>
 *   <li>grid26.bench.&lt;賽道 id&gt;：四個基準成績（依賽道速度曲線算出），{v:1, g:賽道形狀簽章, rows:[…]}。</li>
 * </ul>
 * 兩個版本共用同一份排行榜，每筆記下是哪個版本跑的（core：java = 新版，沒有或 js = 經典版）。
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
        return ttKey(TrackDefs.ALL[Options.track].id);
    }

    public static String ttKey(String id) {
        split(id);
        return "grid26.tt." + id + rev(id) + W0;
    }

    /** 這條賽道的紀錄（秒）：輪胎不磨耗的優先，沒有時用磨耗時代的；都沒有是 NaN。正賽依計時賽成績排位用。 */
    public static double record(String id) {
        double t = Js.parseFloat(Storage.get(ttKey(id)));
        return !Double.isNaN(t) && t > 0 ? t : Js.parseFloat(Storage.get("grid26.tt." + id + rev(id)));
    }

    /** 計時賽的輪胎不磨耗（4.0.0-alpha.84 起）的成績。 */
    private static final String W0 = ".w0";
    /** 第一個不磨耗的版本，當時還寫在舊的 key。 */
    private static final String MIXED = "4.0.0-alpha.84";
    private static final java.util.Set<String> done = new java.util.HashSet<>();

    /** 把 alpha.84 寫進舊榜的成績（和紀錄）搬到新榜，每條賽道開啟後做一次；搬完舊榜裡就沒有那一版的成績了。 */
    private static void split(String id) {
        if (!done.add(id)) return;
        String ok = "grid26.lb." + id + rev(id), nk = ok + W0;
        JSObject a = Json.parse(orArr(Storage.get(ok)));
        if (a == null || !Js.isArray(a)) return;
        JSObject keep = Js.arr(), moved = Json.parse(orArr(Storage.get(nk)));
        if (moved == null || !Js.isArray(moved)) moved = Js.arr();
        JSObject best = null, left = null;
        for (int i = 0, n = Js.len(a); i < n; i++) {
            JSObject e = Js.at(a, i);
            boolean fin = !Js.isNull(e) && Js.finite(e, "t");
            if (fin && "java".equals(Js.strv(e, "core")) && MIXED.equals(Js.strv(e, "ver"))) {
                Js.push(moved, e);
                if (best == null || Js.numv(e, "t") < Js.numv(best, "t")) best = e;
            } else {
                Js.push(keep, e);
                if (fin && (left == null || Js.numv(e, "t") < Js.numv(left, "t"))) left = e;
            }
        }
        if (best == null) return;
        Js.sortByTKeep(moved, best, KEEP);
        if (!Storage.trySet(nk, Json.stringify(moved))) return; // 存不進去：舊榜不動，成績不會不見
        Storage.set(ok, Json.stringify(keep));
        String ot = "grid26.tt." + id + rev(id), nt = ot + W0;
        double t = Js.numv(best, "t"), was = Js.parseFloat(Storage.get(ot)), now = Js.parseFloat(Storage.get(nt));
        if (Double.isNaN(now) || t < now) record(nt, best);
        if (!Double.isNaN(was) && Math.abs(was - t) < 0.0015) { // 舊紀錄就是 alpha.84 跑的：還原成舊榜剩下最快的一筆
            if (left != null) record(ot, left);
            else {
                Storage.remove(ot);
                Storage.remove(ot + ".name");
            }
        }
    }

    private static void record(String key, JSObject e) {
        Storage.set(key, Js.fixed(Js.numv(e, "t"), 3));
        Storage.set(key + ".name", Settings.normalizePlayerName(Js.strv(e, "name")));
    }

    /** 改過路寬的賽道：存檔 key 與形狀簽章的後綴。 */
    private static String rev(String id) {
        return Widths.has(id) ? ".w1" : "";
    }

    /**
     * 加入一圈（原 lbAdd）：lt = 圈速，sec = 三個分段，tyre = 配方代號，abs = 防鎖死煞車介入過。傳回在前 10 名中的位置，沒進榜為 -1。
     */
    public static int add(double lt, double[] sec, String tyre, boolean abs) {
        String id = TrackDefs.ALL[Options.track].id;
        split(id);
        JSObject a = Json.parse(orArr(Storage.get("grid26.lb." + id + rev(id) + W0)));
        if (a == null || !Js.isArray(a)) a = Js.arr();
        Team t = Team.ALL[Options.team];
        JSObject e = Js.obj();
        Js.set(e, "t", round(lt, 3));
        JSObject s = Js.arr();
        for (double x : sec) Js.pushNum(s, round(x, 2));
        Js.set(e, "s", s);
        Js.set(e, "team", Options.team);
        Js.set(e, "num", CarNumber.mine(t));
        Js.set(e, "name", Settings.playerName());
        Js.set(e, "ty", tyre != null ? tyre : "M");
        Js.set(e, "core", "java");
        Js.set(e, "ver", com.grid2026.ui.Page.VERSION); // 排行榜顯示是哪一版跑的（經典版不寫這個欄位，讀到時照樣接受）
        Js.set(e, "abs", abs ? 1 : 0);
        lastD = Math.max(Js.dateNow(), lastD + 1);
        Js.set(e, "d", lastD);
        Js.push(a, e);
        int k = Js.sortByTKeep(a, e, KEEP);
        Storage.set("grid26.lb." + id + rev(id) + W0, Json.stringify(a));
        if (k >= 0) lbNew = lastD;
        return k;
    }

    /** 這位車手在這條賽道排行榜上的最快圈（沒有是 NaN）。 */
    public static double bestOf(String id, String name) {
        return best(load(id), name);
    }

    /** 同上，磨耗時代的成績也算（獎牌用：以前拿到的不會不見）。 */
    public static double bestEver(String id, String name) {
        double a = bestOf(id, name), b = best(loadWorn(id), name);
        if (Double.isNaN(b)) return a; // NaN 要明確判斷：TeaVM 的 b < a 在 b 是 NaN 時會是 true
        return Double.isNaN(a) || b < a ? b : a;
    }

    private static double best(List<Row> l, String name) {
        double b = Double.NaN;
        for (Row r : l) if (name.equals(r.name) && (Double.isNaN(b) || r.t < b)) b = r.t; // NaN 要明確判斷（TeaVM 的 !(NaN <= x) 是 false）
        return b;
    }

    private static String orArr(String v) {
        return v == null || v.isEmpty() ? "[]" : v;
    }

    /** JS 的 +x.toFixed(d)。 */
    public static double round(double x, int d) {
        return com.grid2026.util.JsMath.parse(Js.fixed(x, d));
    }

    /** 排行榜的一列（原 lbLoad 的物件加上 trk）。 */
    public static final class Row {
        public double t, num, d;
        public int team;
        public String name, ty, core, ver, trk, sec;
        public boolean ai, abs;
        /** 在舊版賽道（路寬改變前，或經典版）跑出的成績。 */
        public boolean old;
        /** 計時賽輪胎還會磨耗時（4.0.0-alpha.83 以前）的成績。 */
        public boolean worn;
    }

    /**
     * 賽道形狀簽章（原 geoSig = [hw, JSON.stringify(narrow||[]), JSON.stringify(bank||[]), grid||0, GEO_REV[id]||0].join('|')）。
     * 照原版逐字列出，基準成績的快取兩個版本才能共用；改了賽道形狀時要同時改這裡與原版的 GEO_REV；4.0.0-alpha.6 改過路寬的賽道最後加上「|w1」（和經典版分開存）。
     */
    public static String geoSig(String id) {
        return Widths.has(id) ? oldSig(id) + "|w1" : oldSig(id);
    }

    private static String oldSig(String id) {
        switch (id) {
            case "park": return "8|[]|[]|0|0";
            case "at-1969": return "7.5|[]|[]|0|1";
            case "it-1922": return "7.5|[]|[]|250|1";
            case "bh-2002": return "7.5|[]|[]|0|1";
            case "es-1991": return "7.5|[]|[]|0|1";
            case "ca-1978": return "7.5|[]|[]|0|1";
            case "gb-1948": return "7.5|[]|[]|0|1";
            case "br-1940": return "7.5|[]|[]|0|0";
            case "us-2012": return "7.5|[]|[]|0|2";
            case "be-1925": return "7.5|[]|[]|0|1";
            case "hu-1986": return "7.5|[]|[]|0|0";
            case "nl-1948": return "7|[]|[{\"a\":0.1994,\"b\":0.2322,\"deg\":19,\"steep\":1},{\"a\":0.8701,\"b\":0.9346,\"deg\":18,\"steep\":1}]|0|1";
            case "jp-1962": return "7.5|[]|[]|0|1";
            case "es-2026": return "7.5|[]|{\"a\":0.41,\"b\":0.49,\"deg\":13.5}|0|1";
            case "az-2016": return "6.5|[{\"a\":0.424,\"b\":0.473,\"hw\":5,\"ramp\":40,\"gap\":1.2,\"castle\":1}]|[]|0|2";
            case "sa-2021": return "7|[]|{\"a\":0.3703,\"b\":0.4178,\"deg\":12}|0|1";
            case "sg-2008": return "6|[{\"a\":0.523,\"b\":0.539,\"hw\":4.8}]|[]|0|1";
            case "mc-1929": return "4.75|[]|[]|0|1";
            default: return "";
        }
    }

    /** 賽道改過形狀（原 GEO_REV 有這條賽道）：沒有簽章的舊快取不能用。 */
    private static boolean reshaped(String id) {
        String g = geoSig(id);
        return !g.isEmpty() && !g.endsWith("|0");
    }

    private static Row row(JSObject e, String id) {
        Row r = new Row();
        r.t = Js.numv(e, "t");
        r.num = Js.numv(e, "num");
        r.d = Js.numv(e, "d");
        double tm = Js.numv(e, "team");
        r.team = tm >= 0 && tm < Team.ALL.length && tm == Math.floor(tm) ? (int) tm : -1;
        r.ty = Js.strv(e, "ty");
        r.core = Js.strv(e, "core");
        r.ver = Js.strv(e, "ver");
        r.ai = Js.truthy(e, "ai");
        r.abs = Js.truthy(e, "abs"); // 舊成績沒有這個欄位：當成沒有介入，照常顯示
        r.sec = Js.secText(e);
        r.trk = id;
        return r;
    }

    /** 一條賽道的成績（原 lbLoad）：壞掉的存檔當成沒有，名字照目前的規則整理。 */
    public static List<Row> load(String id) {
        split(id);
        return read(id, "grid26.lb." + id + rev(id) + W0, false);
    }

    /** 同一條賽道、計時賽輪胎還會磨耗時的成績（不和新成績一起排名）；路寬沒有改過的賽道也包含經典版的成績。 */
    public static List<Row> loadWorn(String id) {
        split(id);
        List<Row> l = read(id, "grid26.lb." + id + rev(id), true);
        for (Row r : l) r.worn = true;
        return l;
    }

    /** 改過路寬的賽道在舊版賽道上的成績（不和新成績一起排名）；其他賽道沒有。 */
    public static List<Row> loadOld(String id) {
        return Widths.has(id) ? read(id, "grid26.lb." + id, true) : new ArrayList<>();
    }

    private static List<Row> read(String id, String key, boolean old) {
        List<Row> out = new ArrayList<>();
        JSObject a = Json.parse(orArr(Storage.get(key)));
        if (a == null || !Js.isArray(a)) return out;
        for (int i = 0, n = Js.len(a); i < n; i++) {
            JSObject e = Js.at(a, i);
            if (Js.isNull(e) || !Js.finite(e, "t")) continue;
            Row r = row(e, id);
            r.name = Settings.normalizePlayerName(Js.strv(e, "name"));
            r.old = old;
            out.add(r);
        }
        return out;
    }

    /**
     * 基準成績（原 lbBench）：快取的形狀簽章相同就直接用；否則只有目前載入的賽道（cur）能重新算，算好存回 grid26.bench.&lt;id&gt;。
     * 依車隊 0 的速度曲線算出一圈與三段的時間，乘上 1.03／1.07／1.12／1.18。
     */
    public static List<Row> bench(String id, TrackData cur) {
        List<Row> out = new ArrayList<>();
        String sig = geoSig(id);
        JSObject b = Json.parse(orNull(Storage.get("grid26.bench." + id + rev(id))));
        if (b != null && !Js.isNull(b) && Js.numv(b, "v") == 1 && Js.isArray(Js.get(b, "rows"))
                && (Js.has(b, "g") && !Js.isNull(Js.get(b, "g")) ? sig.equals(Js.strv(b, "g")) : !reshaped(id))) {
            JSObject rows = Js.get(b, "rows");
            for (int i = 0, n = Js.len(rows); i < n; i++) {
                Row r = row(Js.at(rows, i), id);
                out.add(r);
            }
            return out;
        }
        if (cur == null || !id.equals(cur.def.id)) return out; // 基準成績要載入那條賽道才算得出來
        Team t0 = Team.ALL[0];
        double[] pr = RacingLine.profile(cur, cur.ks, cur.gr, t0.grip, t0.power);
        for (int i = 0; i < pr.length; i++) pr[i] = JsMath.f32(pr[i]);
        double acc = 0, s1 = 0, s2 = 0;
        int i1 = (int) Math.floor(cur.sect[0] / cur.ds), i2 = (int) Math.floor(cur.sect[1] / cur.ds);
        for (int i = 0; i < cur.n; i++) {
            if (i == i1) s1 = acc;
            if (i == i2) s2 = acc;
            acc += cur.ds / Math.max(5, pr[i]);
        }
        double[][] k = {{1.03, 0}, {1.07, 1}, {1.12, 2}, {1.18, 4}};
        String[] ty = {"S", "S", "M", "H"};
        JSObject rows = Js.arr();
        for (int q = 0; q < 4; q++) {
            double f = k[q][0];
            JSObject e = Js.obj();
            Js.set(e, "t", round(acc * f, 3));
            JSObject s = Js.arr();
            Js.pushNum(s, round(s1 * f, 2));
            Js.pushNum(s, round((s2 - s1) * f, 2));
            Js.pushNum(s, round((acc - s2) * f, 2));
            Js.set(e, "s", s);
            Js.set(e, "team", k[q][1]);
            Js.set(e, "ty", ty[q]);
            Js.set(e, "ai", 1);
            Js.push(rows, e);
            out.add(row(e, id));
        }
        JSObject st = Js.obj();
        Js.set(st, "v", 1);
        Js.set(st, "g", sig);
        Js.set(st, "rows", rows);
        Storage.set("grid26.bench." + id + rev(id), Json.stringify(st));
        return out;
    }

    private static String orNull(String v) {
        return v == null || v.isEmpty() ? "null" : v;
    }
}
