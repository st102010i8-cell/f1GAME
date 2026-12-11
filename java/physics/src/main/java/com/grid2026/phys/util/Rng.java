package com.grid2026.phys.util;

/**
 * 可指定種子的亂數產生器（mulberry32），與原本 JS 版（原 js/state.js 的 rngNext／rngSeed）逐位元相同：同一個種子在兩個核心產生同一串亂數。
 *
 * <p>狀態是一個 32 位元無號整數，存成 double（0 … 2^32−1，double 可以精確表示），所以可以放進 JS 與 Java 共用的陣列裡。
 * 整數乘法用 Java 的 int 乘法（溢位時自動取低 32 位元），等同 JS 的 Math.imul；不用 long（TeaVM 的 long 很慢）。
 */
public final class Rng {
    private Rng() {
    }

    private static final double TWO32 = 4294967296.0;

    private static int toInt(double u) {
        return (int) (u >= 2147483648.0 ? u - TWO32 : u);
    }

    private static double toU(int a) {
        return a < 0 ? a + TWO32 : a;
    }

    /** 狀態 st[k] 走一步，回傳 0 ≤ x < 1。 */
    public static double next(double[] st, int k) {
        int a = toInt(st[k]) + 0x6D2B79F5;
        st[k] = toU(a);
        int t = (a ^ (a >>> 15)) * (1 | a);
        t = (t + (t ^ (t >>> 7)) * (61 | t)) ^ t;
        return toU(t ^ (t >>> 14)) / TWO32;
    }

    /** 一台車的亂數狀態走一步（狀態在 {@code c.rs}）。 */
    public static double next(com.grid2026.phys.car.CarState c) {
        int a = toInt(c.rs) + 0x6D2B79F5;
        c.rs = toU(a);
        int t = (a ^ (a >>> 15)) * (1 | a);
        t = (t + (t ^ (t >>> 7)) * (61 | t)) ^ t;
        return toU(t ^ (t >>> 14)) / TWO32;
    }

    /** 由比賽種子與編號 k 產生一條獨立的亂數串的起始狀態（原 js/state.js rngSeed）。 */
    public static double seed(double seed, int k) {
        int h = toInt(seed) ^ ((k + 1) * 0x9E3779B1);
        h = (h ^ (h >>> 16)) * 0x85EBCA6B;
        h = (h ^ (h >>> 13)) * 0xC2B2AE35;
        return toU(h ^ (h >>> 16));
    }
}
