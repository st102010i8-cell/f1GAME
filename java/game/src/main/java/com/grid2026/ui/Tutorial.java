package com.grid2026.ui;

/** 新手教學（原 js/tutorial.js）。 */
public final class Tutorial {
    private Tutorial() {
    }

    public static boolean active() {
        return false;
    }

    /** 教學中不記住賽道（原 tutSave）。 */
    public static boolean saving() {
        return false;
    }

    static void start() {
        Game.startRace();
    }

    static void end() {
    }

    /** 教學畫面停住等玩家看完說明（按 Enter 繼續）。 */
    public static boolean frozen() {
        return false;
    }

    public static void next() {
    }

    public static void tick(double dt) {
    }

    /** 開機時問要不要先看教學（grid26.tutNoAsk 不是 "1" 時）。 */
    static void bootAsk() {
    }
}
