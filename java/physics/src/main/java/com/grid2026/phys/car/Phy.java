package com.grid2026.phys.car;

import static com.grid2026.phys.util.JsMath.clamp;

/**
 * 物理常數、動力單元與輪胎模型（數值完全照 原 js/core.js 的 PHY 與 原 js/physics.js 的 TYRES／TYK）。
 *
 * <ul>
 *   <li>車重 800 kg、空氣密度 1.225、基本摩擦係數 1.62、Z 模式（高下壓）ClA 3.4 / CdA 1.25、X 模式 ClA 2.1 / CdA 0.86、
 *       滾動阻力 0.014、引擎 400 kW、電能 350 kW、軸距 3.4 m、電池 4 MJ、斷油轉速 12 000 rpm。</li>
 *   <li>變速箱：8 檔，第 g 檔在斷油轉速的時速 = 352 × 齒比倍率 × (g/8)^0.7 km/h。</li>
 *   <li>輪胎：軟／中／硬的抓地 1.08 / 1 / 0.94、磨耗 2.8 / 1 / 0.45、發熱 1.25 / 1 / 0.8；
 *       85–105 °C 抓地最好，剩 40% 壽命以下抓地快速下降。</li>
 * </ul>
 */
public final class Phy {
    private Phy() {
    }

    public static final double M = 800, G = 9.81, RHO = 1.225, MU = 1.62;
    public static final double CLA_Z = 3.4, CLA_X = 2.1, CDA_Z = 1.25, CDA_X = 0.86, CRR = 0.014;
    public static final double ICE = 400e3, ERS = 350e3, WB = 3.4, BATT = 4.0e6, REV = 12000;
    /** 車輪中心離車身中線的距離（四輪貼地用）。 */
    public static final double WHEEL_X = 0.78;
    /** 起步控制的完美轉速區間。 */
    public static final double LAUNCH_LO = 10500, LAUNCH_HI = 11500;
    /** OT（沒有 OT 資格時）的部署上限 kW。 */
    public static final double OT_KW = 315;

    // ---- 動力單元 ----
    /** 第 g 檔在斷油轉速時的時速（km/h）。 */
    public static double gearTop(int g, double ratio) {
        return 352 * ratio * Math.pow(g / 8.0, 0.7);
    }

    public static double rpmFor(double vk, int g, double ratio) {
        return Math.max(4000, vk / gearTop(g, ratio) * REV);
    }

    /** 引擎在某轉速的出力比例（4000 rpm 32%，10 500 rpm 起 100%，超過斷油轉速 60 rpm 為 0）。 */
    public static double powerFrac(double rpm) {
        return rpm >= REV + 60 ? 0 : clamp(0.32 + 0.68 * (rpm - 4000) / 6500, 0.32, 1);
    }

    /** 電能在高速時的遞減（一般 290 km/h 起、OT 337 km/h 起）。 */
    public static double ersTaper(double vk, boolean ot) {
        return ot ? (vk < 337 ? 1 : Math.max(0, 1 - (vk - 337) / 18)) : (vk < 290 ? 1 : Math.max(0, 1 - (vk - 290) / 50));
    }

    // ---- 輪胎 ----
    /** 配方 0 = 軟、1 = 中、2 = 硬。 */
    public static final double[] TY_GRIP = {1.08, 1, 0.94};
    public static final double[] TY_WEAR = {2.8, 1, 0.45};
    public static final double[] TY_HEAT = {1.25, 1, 0.8};
    public static final double TYK_H = 6.5, TYK_C = 0.022, TYK_W = 0.0019;
    public static final double TY_BEST0 = 85, TY_BEST1 = 105, TY_LIFE_LOW = 0.4;

    /** 磨耗對抓地的影響：剩 40% 壽命以前緩降 6%，之後快速下降。 */
    public static double tyWearF(double w) {
        double life = 1 - w, L = TY_LIFE_LOW;
        return life > L ? 1 - 0.06 * (1 - life) / (1 - L) : 0.94 - 0.22 * (L - life) / L;
    }

    /** 胎溫對抓地的影響：85–105 °C 為 1。 */
    public static double tyTempF(double T) {
        return T < 70 ? 0.98 - 0.08 * Math.min(1, (70 - T) / 30) : T < TY_BEST0 ? 0.98 + 0.02 * (T - 70) / 15 : T <= TY_BEST1 ? 1
                : T <= 115 ? 1 - 0.02 * (T - TY_BEST1) / 10 : Math.max(0.86, 0.98 - 0.10 * (T - 115) / 20);
    }

    /** 四個輪胎的平均抓地倍率（沒有輪胎模型的車為 1）。 */
    public static double tyreGrip(CarState c) {
        if (c.tyComp < 0) return 1;
        double a = tyWearF(c.tyW0) * tyTempF(c.tyT0) + tyWearF(c.tyW1) * tyTempF(c.tyT1)
                + tyWearF(c.tyW2) * tyTempF(c.tyT2) + tyWearF(c.tyW3) * tyTempF(c.tyT3);
        return TY_GRIP[c.tyComp] * a / 4;
    }
}
