package com.grid2026.car;

/**
 * 車輛物理常數，逐字搬自原版 js/core.js 的 PHY 物件與動力系統函式（gearTop、rpmFor、powerFrac、ersTaper）。
 *
 * <ul>
 *   <li>m 800 kg、g 9.81、空氣密度 rho 1.225、輪胎摩擦係數 mu 1.62。</li>
 *   <li>ClA / CdA：下壓力與阻力面積，Z = 一般模式（翼片關閉），X = 直道模式（第 1 階段不開放直道模式）。</li>
 *   <li>Crr 滾動阻力、ice 內燃機 400 kW、ers 電動機 350 kW、軸距 wb 3.4 m、轉速上限 rev 12000。</li>
 * </ul>
 */
public final class Phy {
    private Phy() {}

    public static final float M = 800f;
    public static final float G = 9.81f;
    public static final float RHO = 1.225f;
    public static final float MU = 1.62f;
    public static final float CLA_Z = 3.4f;
    public static final float CLA_X = 2.1f;
    public static final float CDA_Z = 1.25f;
    public static final float CDA_X = 0.86f;
    public static final float CRR = 0.014f;
    public static final float ICE = 400e3f;
    public static final float ERS = 350e3f;
    public static final float WB = 3.4f;
    public static final float BATT = 4.0e6f;
    public static final float REV = 12000f;

    /** 輪距的一半：車輪接地點離車身中線的距離（原版 WHEEL_X）。 */
    public static final float WHEEL_X = 0.78f;
    /** 車輪半徑（畫輪胎轉動用，原版 0.36）。 */
    public static final float WHEEL_R = 0.36f;

    /** 預設的 ERS 部署模式「快」：220 kW（原版 ERS_MODES[2]，設定預設 mode = 2）。 */
    public static final float DEPLOY_KW = 220f;

    /** 檔位 g 在轉速上限時的車速（km/h）：352 × ratio × (g/8)^0.7。 */
    public static float gearTop(int g, float ratio) {
        return 352f * ratio * (float) Math.pow(g / 8.0, 0.7);
    }

    /** 車速 vk（km/h）在檔位 g 的引擎轉速（最低 4000）。 */
    public static float rpmFor(float vk, int g, float ratio) {
        return Math.max(4000f, vk / gearTop(g, ratio) * REV);
    }

    /** 轉速對應的出力比例（4000 rpm 32% → 10500 rpm 100%，超過上限斷油）。 */
    public static float powerFrac(float rpm) {
        if (rpm >= REV + 60) return 0f;
        float f = 0.32f + 0.68f * (rpm - 4000f) / 6500f;
        return f < 0.32f ? 0.32f : (f > 1f ? 1f : f);
    }

    /** ERS 在高速時遞減（290 km/h 起，50 km/h 內降到 0）。 */
    public static float ersTaper(float vk) {
        return vk < 290f ? 1f : Math.max(0f, 1f - (vk - 290f) / 50f);
    }
}
