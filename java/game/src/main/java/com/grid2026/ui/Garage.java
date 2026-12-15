package com.grid2026.ui;

/**
 * 選車畫面的 3D 車庫（原 js/garage.js、js/garage-set.js、js/crew.js）。
 * 暫時版本：還沒有車庫場景時，選車畫面後面是賽道的空拍環繞鏡頭。
 */
public final class Garage {
    private Garage() {
    }

    public static boolean ready() {
        return false;
    }

    static boolean build() {
        return true;
    }

    static boolean rebuild() {
        return true;
    }

    static boolean buildStep() {
        return true;
    }

    static void enter(boolean intro, double dolly) {
    }

    public static void leave() {
    }

    static void team(int i) {
    }

    static void tyre() {
    }

    static void skip() {
    }

    static void frostReset() {
    }

    static void easeOut(double d) {
    }

    /** 上次拖曳車庫畫面的時間（毫秒）。 */
    public static double dragT() {
        return MobileFlow.dragT;
    }

    public static void tick() {
    }

    public static void draw() {
    }

    /** 開場還停在一開始、等著選單（手機從第 0 步進到第 1 步時由開場帶進來）。 */
    static boolean introWaiting() {
        return false;
    }
}
