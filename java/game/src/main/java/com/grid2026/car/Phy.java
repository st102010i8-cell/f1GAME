package com.grid2026.car;

import static com.grid2026.util.JsMath.clamp;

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

    /**
     * 4.0.0-alpha.87：五級配方 C1（最硬）到 C5（最軟）；C2、C3、C4 就是上面原本的硬、中、軟。每條賽道用連續三級，
     * {@link #tyG} 等是這場比賽的軟、中、硬（同樣的編號 0、1、2），由 {@link #compounds} 換上。
     */
    private static final double[] C_GRIP = {0.90, 0.94, 1, 1.08, 1.14}, C_WEAR = {0.28, 0.45, 1, 2.8, 4.6}, C_HEAT = {0.7, 0.8, 1, 1.25, 1.4};
    /** 路面（用 C1–C3、C2–C4、C3–C5 的賽道）：配方硬的賽道路面粗，抓地好、磨得快；配方軟的路面滑、磨得慢。 */
    private static final double[] S_GRIP = {1.04, 1, 0.945}, S_WEAR = {2.4, 1, 0.6}, S_HEAT = {1.1, 1, 0.85};
    static double[] tyG = TY_GRIP, tyW = TY_WEAR, tyH = TY_HEAT;

    /**
     * 4.0.0-alpha.96：雨胎（編號 3 = 半雨胎、4 = 全雨胎）與濕路面。第一層是路面：0 乾、1 雨後濕地、2 下雨；
     * 雨胎的數字以這條賽道「乾路面的中性胎」為 1，乾胎的是和乾路面相比的倍率。
     */
    private static final double[][] R_GRIP = {{0.92, 0.86}, {0.90, 0.85}, {0.79, 0.84}}, R_WEAR = {{5, 8}, {1.3, 2.4}, {0.9, 1.2}}, R_HEAT = {{1.5, 1.7}, {1.25, 1.45}, {1.2, 1.25}};
    private static final double[] SLICK_GRIP = {1, 0.76, 0.62}, SLICK_WEAR = {1, 0.7, 0.6}, SLICK_HEAT = {1, 0.8, 0.65};

    /** 硬胎是 C{@code hard}（1–3）時，第 comp 種（0 軟、1 中、2 硬）的抓地、磨耗、升溫倍率。 */
    public static double compGrip(int comp, int hard) {
        return hard == 2 ? TY_GRIP[comp] : C_GRIP[hard + 1 - comp] * S_GRIP[hard - 1];
    }

    public static double compWear(int comp, int hard) {
        return hard == 2 ? TY_WEAR[comp] : C_WEAR[hard + 1 - comp] * S_WEAR[hard - 1];
    }

    public static double compHeat(int comp, int hard) {
        return hard == 2 ? TY_HEAT[comp] : C_HEAT[hard + 1 - comp] * S_HEAT[hard - 1];
    }

    /** 路面 wet（0 乾、1 雨後濕地、2 下雨）時，第 comp 種（0–2 乾胎、3 半雨胎、4 全雨胎）的抓地、磨耗、升溫倍率。 */
    public static double grip(int comp, int hard, int wet) {
        return comp < 3 ? compGrip(comp, hard) * SLICK_GRIP[wet] : compGrip(1, hard) * R_GRIP[wet][comp - 3];
    }

    public static double wear(int comp, int hard, int wet) {
        return comp < 3 ? compWear(comp, hard) * SLICK_WEAR[wet] : compWear(1, hard) * R_WEAR[wet][comp - 3];
    }

    public static double heat(int comp, int hard, int wet) {
        return comp < 3 ? compHeat(comp, hard) * SLICK_HEAT[wet] : compHeat(1, hard) * R_HEAT[wet][comp - 3];
    }

    /** 路面 wet 時最適合的輪胎（乾路面以中性胎為準），和它的抓地相對乾路面中性胎的倍率：電腦車用這種胎、照這個倍率變慢。 */
    public static int bestComp(int wet) {
        return wet == 0 ? 1 : wet + 2;
    }

    public static double wetGrip(int wet) {
        return wet == 0 ? 1 : R_GRIP[wet][wet - 1];
    }

    /** 變天的比賽（4.0.0-alpha.102）：路面濕度 w 是連續的（0–2），在兩級之間內插；整數時和上面完全相同。 */
    private static double mid(double a, double b, double f) {
        return f == 0 ? a : a + (b - a) * f;
    }

    private static int low(double w) {
        return w <= 0 ? 0 : w >= 2 ? 2 : (int) w;
    }

    private static double frac(double w) {
        return w <= 0 || w >= 2 ? 0 : w - (int) w;
    }

    public static double grip(int comp, int hard, double w) {
        int i = low(w);
        return mid(grip(comp, hard, i), grip(comp, hard, Math.min(2, i + 1)), frac(w));
    }

    public static double wear(int comp, int hard, double w) {
        int i = low(w);
        return mid(wear(comp, hard, i), wear(comp, hard, Math.min(2, i + 1)), frac(w));
    }

    /** 某一種胎（1 = 乾胎、3、4 雨胎）在濕度 w 的路面，抓地相對乾路面中性胎的倍率、磨耗相對乾路面中性胎的倍率。 */
    public static double roadGrip(int comp, double w) {
        int i = low(w), j = Math.min(2, i + 1);
        return comp < 3 ? mid(SLICK_GRIP[i], SLICK_GRIP[j], frac(w)) : mid(R_GRIP[i][comp - 3], R_GRIP[j][comp - 3], frac(w));
    }

    public static double roadWear(int comp, double w) {
        int i = low(w), j = Math.min(2, i + 1);
        return comp < 3 ? mid(SLICK_WEAR[i], SLICK_WEAR[j], frac(w)) : mid(R_WEAR[i][comp - 3], R_WEAR[j][comp - 3], frac(w));
    }

    /** 濕度 w 的路面抓地最好的那一類：1 = 乾胎、3 = 半雨胎、4 = 全雨胎。 */
    public static int bestRoad(double w) {
        double s = roadGrip(1, w), i = roadGrip(3, w), f = roadGrip(4, w);
        return s >= i && s >= f ? 1 : i >= f ? 3 : 4;
    }

    /** 比賽開始前（變天時比賽中也會）：換上這條賽道、這種路面的配方。 */
    public static void compounds(int hard, double w) {
        int a = low(w), b = Math.min(2, a + 1);
        double q = frac(w);
        double[] g = new double[5], wr = new double[5], h = new double[5];
        for (int i = 0; i < 5; i++) {
            g[i] = mid(grip(i, hard, a), grip(i, hard, b), q);
            wr[i] = mid(wear(i, hard, a), wear(i, hard, b), q);
            h[i] = mid(heat(i, hard, a), heat(i, hard, b), q);
        }
        tyG = g;
        tyW = wr;
        tyH = h;
    }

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
        return tyG[c.tyComp] * a / 4;
    }
}
