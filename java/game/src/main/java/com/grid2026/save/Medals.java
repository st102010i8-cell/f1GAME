package com.grid2026.save;

import com.grid2026.track.TrackData;
import java.util.List;

/**
 * 計時賽獎牌（4.0.0-alpha.34）：目標時間就是排行榜的基準成績（{@link Leaderboard#bench}），第 2、3、4 名分別是金、銀、銅。
 * 獎牌不另外存檔，每次從玩家在這條賽道的最快圈算出來，所以以前跑過的成績也算。
 */
public final class Medals {
    /** 沒有、銅、銀、金。 */
    public static final int NONE = 0, BRONZE = 1, SILVER = 2, GOLD = 3;
    public static final String[] NAME = {"", "銅牌", "銀牌", "金牌"};

    private Medals() {
    }

    /** 目標時間（索引同獎牌，[0] 不用）；基準成績還沒算過、賽道也沒有載入時是 null。 */
    public static double[] targets(String id, TrackData cur) {
        List<Leaderboard.Row> b = Leaderboard.bench(id, cur);
        if (b.size() < 4) return null;
        return new double[] {0, b.get(3).t, b.get(2).t, b.get(1).t};
    }

    /** 圈速 t 拿到哪一面；沒有成績（NaN）是 NONE。 */
    public static int of(double[] targets, double t) {
        if (targets == null || Double.isNaN(t) || t <= 0) return NONE;
        for (int m = GOLD; m >= BRONZE; m--) if (t <= targets[m]) return m;
        return NONE;
    }

    /** 玩家在這條賽道的獎牌。 */
    public static int mine(String id, String name, TrackData cur) {
        double t = Leaderboard.bestEver(id, name);
        return Double.isNaN(t) ? NONE : of(targets(id, cur), t);
    }
}
