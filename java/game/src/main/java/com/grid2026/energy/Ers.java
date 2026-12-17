package com.grid2026.energy;

/**
 * 電能部署模式與 Overtake（原 js/physics.js 的 ERS_MODES、OT_KW、deployKW、otText，與 js/core.js 的 RATIO）。
 * 電池與動力的計算在 Java 核心（CarCore）；這裡是選單、提示文字與每一步傳給核心的設定值。
 */
public final class Ers {
    private Ers() {
    }

    /** 四種模式的短名、完整名稱與部署功率（kW）。 */
    public static final String[] NAME = {"無", "中", "快", "超"};
    public static final String[] FULL = {"無 · 全力回收", "中 · 均衡", "快 · 最快圈", "超 · 常規上限"};
    public static final double[] KW = {0, 140, 220, 280};
    /** Overtake 的功率（kW）；偵測點 1 秒內時為 350 kW。 */
    public static final double OT_KW = 315, OT_KW_FULL = 350;

    /** 目前的部署功率（原 deployKW）。 */
    public static double deployKW(boolean otOn, boolean otAvail, int mode) {
        return otOn ? (otAvail ? OT_KW_FULL : OT_KW) : KW[mode];
    }

    /** OT 開啟時的提示文字（原 otText）。 */
    public static String otText(boolean otAvail) {
        return otAvail ? "OT OVERRIDE · 100% · 350 kW · 不回充" : "OT ACTIVE · 90% · 315 kW · 不回充";
    }

    /** 齒比設定 → 倍率（原 RATIO）。 */
    public static double ratio(String gearing) {
        if ("short".equals(gearing)) return 0.94;
        if ("long".equals(gearing)) return 1.06;
        return 1;
    }
}
