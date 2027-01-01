package com.grid2026.race;

import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.JsMath;

/**
 * 這一場比賽的選項（原 js/state.js 的 opts）：車隊、賽道、圈數、難度、模式、計時賽起點、暖胎圈。
 *
 * <p>啟動時從 localStorage 讀回上次的選擇，key 與值的格式與原版相同：grid26.diff、grid26.team、grid26.track（賽道 id）、
 * grid26.form、grid26.mode、grid26.laps、grid26.ttStart；視角是 grid26.cam。
 */
public final class Options {
    private Options() {
    }

    public static int team = 0, track = 0, laps = 3;
    public static double diff = 0.975;
    /** "race" 正賽、"tt" 計時賽。 */
    public static String mode = "race";
    /** 計時賽起點："pit" 維修道、"fly" 飛行圈。 */
    public static String ttStart = "pit";
    /** 暖胎圈："self" 自己跑、"auto" 電腦帶跑、"skip" 跳過。 */
    public static String form = "auto";
    /** 時段："auto" 依賽道（每條賽道有自己的預設）、"dawn" 清晨、"day" 白天、"dusk" 黃昏、"night" 夜間（grid26.tod）；只影響畫面。 */
    public static String tod = "auto";
    /** 天氣：dry 晴天、damp 雨後、rain 下雨、mix 比賽中會變天（{@link Sky}，4.0.0-alpha.110）。4.0.0-alpha.96 起正賽的濕路面會滑（{@link #wet}）；計時賽只改畫面。 */
    public static String wx = "dry";
    /** 視角：0 追尾、1 駕駛艙、2 車頂。 */
    public static int camMode = 0;
    /** 3.4：正賽的出賽車數：12（六個車隊）或 10（手機較順；少掉電腦車裡最慢的一隊，不會是自己的車隊）。存在 grid26.cars。 */
    public static int cars = 12;
    /** 正賽的起跑位置（4.0.0-alpha.20）：1 桿位、4 前段、8 中段（預設，和以前一樣）、0 最後一位、-1 依計時賽最佳圈排位、-2 正賽前先跑排位賽（{@link Quali}）。存在 grid26.start。 */
    public static int start = 8;
    /** 安全車：off 關、some 偶爾（預設）、always 每場都有車故障停在賽道上。存在 grid26.sc。 */
    public static String sc = "some";
    /** 指定亂數種子（效能實測每次跑一樣的比賽）；null = 照網址的 ?seed= 或隨機。 */
    public static String seed;

    /** 每日挑戰這一場的輪胎 {起跑, 進站}（輪胎代號）；null = 照設定。只在挑戰中有，不會存檔。 */
    public static String[] dayTyre;

    /** 可選的難度（電腦車速度倍率）。 */
    public static final double[] DIFFS = {0.88, 0.92, 0.95, 0.975, 0.99, 1.005, 1.02};

    /** 讀回上次的選擇（原 state.js 開頭的區塊）。 */
    public static void load() {
        double dv = JsMath.parse(Storage.get("grid26.diff"));
        for (double d : DIFFS) if (d == dv) diff = dv;
        String t = Storage.get("grid26.team");
        if (t != null) {
            double ti = JsMath.parse(t);
            if (ti >= 0 && ti < Team.ALL.length && ti == Math.floor(ti)) team = (int) ti;
        }
        int k = TrackDefs.indexOf(Storage.get("grid26.track"));
        if (k >= 0) track = k;
        String f = Storage.get("grid26.form");
        if ("self".equals(f) || "auto".equals(f) || "skip".equals(f)) form = f;
        String md = Storage.get("grid26.mode");
        if ("race".equals(md) || "tt".equals(md)) mode = md;
        double lp = JsMath.parse(Storage.get("grid26.laps"));
        if (lp == 3 || lp == 5 || lp == 8) laps = (int) lp;
        String ts = Storage.get("grid26.ttStart");
        if ("pit".equals(ts) || "fly".equals(ts)) ttStart = ts;
        String td = Storage.get("grid26.tod");
        if ("auto".equals(td) || "dawn".equals(td) || "day".equals(td) || "dusk".equals(td) || "night".equals(td)) tod = td;
        String w = Storage.get("grid26.wx");
        if ("dry".equals(w) || "damp".equals(w) || "rain".equals(w) || "mix".equals(w)) wx = w;
        String so = Storage.get("grid26.sc");
        if ("off".equals(so) || "always".equals(so)) sc = so;
        double cn = JsMath.parse(Storage.get("grid26.cars"));
        if (cn == 10 || cn == 12) cars = (int) cn;
        String st = Storage.get("grid26.start"); // 沒選過時是 null，網頁版的 Number(null) 是 0，會被當成「最後一位」
        double sp = st == null ? Double.NaN : JsMath.parse(st);
        if (sp == 0 || sp == Race.START_TT || sp == Race.START_Q || sp == 1 || sp == 4 || sp == 8) start = (int) sp;
        double cm = JsMath.parse(Storage.get("grid26.cam"));
        camMode = cm >= 0 && cm <= 2 && cm == Math.floor(cm) ? (int) cm : 0;
    }

    /** 比賽中會變天（正賽才有）。原本的畫法畫不出雨，路面與進站照樣會變，名次塔看得到路面多濕。 */
    public static boolean mix() {
        return "mix".equals(wx);
    }

    /** 選的天氣讓路面多濕（會變天的是起跑時）：0 乾、1 雨後濕地、2 下雨。原本的畫法畫不出雨（Weather.want），路面一樣會滑（4.0.0-alpha.107）。 */
    public static int wxLevel() {
        return "rain".equals(wx) ? 2 : "damp".equals(wx) ? 1 : mix() ? Sky.startLevel() : 0;
    }

    /** 影響抓地力的濕度：計時賽一律是乾的，成績才能比較。 */
    public static int wet() {
        return tt() ? 0 : wxLevel();
    }

    public static boolean tt() {
        return "tt".equals(mode);
    }

    /** 賽道上只有自己一台車在計時：計時賽或排位賽。 */
    public static boolean solo() {
        return tt() || Quali.on;
    }
}
