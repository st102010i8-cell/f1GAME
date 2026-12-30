package com.grid2026.race;

import com.grid2026.car.CarState;

import java.util.ArrayList;
import java.util.List;

/**
 * 排位賽（起跑位置選「排位賽」）：正賽前自己一台車跑飛行圈，用最快的有效圈和電腦車的排位圈速比，決定發車順序。
 *
 * <p>規則：最多跑 {@link #MAX} 圈（每圈都是重新出發的飛行圈），取最快的有效圈；沒有有效圈從最後一位起跑。輪胎不磨耗，路面與天氣和正賽相同。
 * 電腦車的圈速是用它們在正賽的速度曲線、難度與狀態估的（{@link com.grid2026.ai.World#lapEst}），同一次排位賽裡不會變。
 * 畫面在 {@code ui.QualiView}；這裡只有資料與規則。
 */
public final class Quali {
    private Quali() {
    }

    public static final int MAX = 3;
    /** 電腦車排位用軟胎，比正賽的中性胎快多少（一圈的比例）；濕路面大家都用同一種雨胎，不加。 */
    static final double SOFT = 0.99;
    /** 電腦車排位這一圈發揮好壞的範圍。 */
    static final double SPREAD = 0.0025;

    /** 一台車的排位成績。 */
    public static final class Row {
        /** 參賽名單的第幾個、車隊、車隊內第幾台。 */
        public int e, ti, k;
        public boolean me;
        /** 圈速（沒有成績是無限大）、跑到兩個分段點的時間。 */
        public double t = Double.POSITIVE_INFINITY, c1, c2;
    }

    /** 正在跑排位賽。 */
    public static boolean on;
    /** 跑到第幾圈（1 起算）。 */
    public static int run;
    /** 這次排位賽的種子（NaN = 還沒決定）：重跑時電腦車的成績不變。 */
    public static double seed = Double.NaN;
    /** 排位用的輪胎編號（-1 = 依路面用最快的）；和正賽的起跑輪胎分開。 */
    public static int tyre = -1;
    /** 剛跑完的一圈（還沒跑完是 NaN）與它算不算、最快的有效圈（沒有是無限大）。 */
    public static double last = Double.NaN, best = Double.POSITIVE_INFINITY;
    public static boolean valid;
    /** 電腦車的成績。 */
    public static final List<Row> rivals = new ArrayList<>();
    private static Row mine;
    /** 排出來的發車順序（參賽名單的編號）；null = 沒有跑過排位賽。 */
    public static int[] grid;

    public static void clear() {
        on = false;
        run = 0;
        seed = Double.NaN;
        tyre = -1;
        last = Double.NaN;
        best = Double.POSITIVE_INFINITY;
        valid = false;
        rivals.clear();
        mine = null;
        grid = null;
    }

    /**
     * 要開始一場比賽了：這次是跑排位賽還是正賽。want = 起跑位置選了排位賽而且是正賽；
     * keep = 接著目前的排位賽（再跑一圈、進入正賽、正賽重新開始），不是新的一場。
     */
    public static void begin(boolean want, boolean keep) {
        if (!want) {
            clear();
            return;
        }
        if (keep && grid != null) return; // 正賽，照排好的順序
        if (!keep || !on) clear();
        on = true;
        run++;
        last = Double.NaN;
        valid = false;
    }

    /** 還能再跑幾圈。 */
    public static int left() {
        return Math.max(0, MAX - run);
    }

    /** 玩家在參賽名單的哪一個。 */
    static void me(int e, int ti, int k) {
        mine = new Row();
        mine.e = e;
        mine.ti = ti;
        mine.k = k;
        mine.me = true;
        mine.t = best;
    }

    /** 跑完一圈。 */
    static void lap(double t, boolean ok) {
        last = t;
        valid = ok;
        if (ok && t < best) best = t;
        if (mine != null) mine.t = best;
    }

    /** 目前的排名：快的在前，同時間時電腦車在前；沒有成績的玩家最後。 */
    public static List<Row> table() {
        List<Row> l = new ArrayList<>(rivals);
        if (mine != null) l.add(mine);
        l.sort((a, b) -> Double.compare(a.t, b.t));
        return l;
    }

    /** 玩家用時間 t 排第幾（1 起算）；part 0、1 = 跑到第一、第二個分段點，2 = 一圈。 */
    public static int place(double t, int part) {
        int p = 1;
        for (Row r : rivals) if ((part == 0 ? r.c1 : part == 1 ? r.c2 : r.t) <= t) p++;
        return p;
    }

    /** 電腦車裡最快的一圈。 */
    public static double pole() {
        double t = Double.POSITIVE_INFINITY;
        for (Row r : rivals) t = Math.min(t, r.t);
        return t;
    }

    /** 這一圈跑到現在排第幾（0 = 還沒過第一個分段點）。 */
    public static int soFar(CarState p) {
        if (p.laps != 0 || p.secCol0 == 0) return 0;
        return p.secCol1 == 0 ? place(p.secT0, 0) : place(p.secT0 + p.secT1, 1);
    }

    /** 排位賽結束：定下發車順序，接著開始的是正賽。 */
    public static void close() {
        if (!on || mine == null) return;
        List<Row> l = table();
        grid = new int[l.size()];
        for (int i = 0; i < grid.length; i++) grid[i] = l.get(i).e;
        on = false;
    }
}
