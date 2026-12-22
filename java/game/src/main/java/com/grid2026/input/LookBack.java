package com.grid2026.input;

import com.grid2026.save.Settings;

/**
 * 向後看（3.3）：鍵盤（預設 B）與觸控「向後看」按鈕的狀態。
 *
 * <p>設定 assist.lookBack：「hold」按住時看後面、放開就回前方；「toggle」按一下看後面、再按一下回來。
 * 鍵盤與觸控各記各的，兩個都放開才回前方；視窗失焦、切到背景、暫停、新比賽時一律放開（不會卡住）。
 */
public final class LookBack {
    private LookBack() {
    }

    /** 0 = 鍵盤、1 = 觸控按鈕、2 = 手把。 */
    private static final boolean[] held = new boolean[3];
    private static boolean toggled;

    private static boolean toggleMode() {
        return "toggle".equals(Settings.a("lookBack"));
    }

    /** 按下（同一個來源重複按下不算）。 */
    public static void press(int src) {
        if (held[src]) return;
        held[src] = true;
        if (toggleMode()) toggled = !toggled;
    }

    /** 放開。 */
    public static void release(int src) {
        held[src] = false;
    }

    /** 全部放開、切換狀態歸零（新比賽、離開比賽、暫停）。 */
    public static void reset() {
        held[0] = held[1] = held[2] = false;
        toggled = false;
    }

    /** 全部按住的放開（失焦、切到背景）；切換模式的狀態保留。 */
    public static void releaseAll() {
        held[0] = held[1] = held[2] = false;
    }

    /** 現在是不是在看後面。 */
    public static boolean active() {
        return toggleMode() ? toggled : held[0] || held[1] || held[2];
    }
}
