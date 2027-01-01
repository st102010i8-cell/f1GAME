package com.grid2026.race;

import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.save.Career;

/**
 * 玩家自選的車號（4.0.0-alpha.66）：1–99，存在 grid26.num；沒選（空白）時用車隊原本的車號，換車隊就跟著換。
 *
 * <p>同一場比賽不會有兩台車同號：玩家選到電腦車手的車號時，那位車手改用玩家空出來的車號（被玩家取代的那位車手的車號）。
 * 生涯的車手轉隊時帶著自己的車號走。
 */
public final class CarNumber {
    private CarNumber() {
    }

    public static final String KEY = "grid26.num";
    public static final int MAX = 99;

    /** 1–99 的整數；空白、0 或不是數字 = 0（沒選）。 */
    public static int parse(String v) {
        int n = 0;
        if (v == null || v.isEmpty() || v.length() > 2) return 0;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c < '0' || c > '9') return 0;
            n = n * 10 + c - '0';
        }
        return n;
    }

    /** 玩家自己選的車號；0 = 沒選。 */
    public static int picked() {
        return parse(Storage.get(KEY));
    }

    public static void pick(int n) {
        Storage.set(KEY, n > 0 ? String.valueOf(n) : "");
    }

    /** 玩家開車隊 t 時的車號。 */
    public static int mine(Team t) {
        int n = picked();
        return n > 0 ? n : t.nums[0];
    }

    /** 這場比賽裡，車隊 ti 第 k 台車的車號（玩家是 Options.team 的第一台）。 */
    public static int of(int ti, int k) {
        Team my = Team.ALL[Options.team];
        if (ti == Options.team && k == 0) return mine(my);
        int n = num(Career.driver(ti, k));
        return n == mine(my) ? num(Career.driver(Options.team, 0)) : n;
    }

    /** 車手（編號 = 原本的車隊 × 2 + 第幾台）自己的車號。 */
    private static int num(int d) {
        return Team.ALL[d / 2].nums[d % 2];
    }

    /** 這場比賽裡掛 num 號的車隊 t 車手的編號（原本的車隊 × 2 + 第幾台）；找不到 = -1。 */
    public static int who(Team t, int num) {
        for (int ti = 0; ti < Team.ALL.length; ti++)
            if (Team.ALL[ti] == t)
                for (int k = 0; k < t.nums.length; k++) if (of(ti, k) == num) return Career.driver(ti, k);
        return -1;
    }

    /** 被玩家選走車號的電腦車手 {車隊, 第幾台}；沒有 = null。 */
    public static int[] taken() {
        int n = picked();
        for (int ti = 0; ti < Team.ALL.length; ti++)
            for (int k = 0; k < Team.ALL[ti].nums.length; k++)
                if (Team.ALL[ti].nums[k] == n && !(ti == Options.team && k == 0)) return new int[] {ti, k};
        return null;
    }
}
