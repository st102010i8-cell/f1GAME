package com.grid2026.tyre;

import com.grid2026.race.Options;
import com.grid2026.save.Settings;

/**
 * 輪胎配方與溫度、壽命的顯示門檻（原 js/physics.js 的 TYRES、TY_*、newTyres）。抓地與磨耗的計算在
 * {@link com.grid2026.car.CarCore}（數值表 {@link com.grid2026.car.Phy#TY_GRIP} 等），這裡是畫面與選單用的資料。
 */
public final class Tyres {
    private Tyres() {
    }

    /** 配方代號，順序即 Java 核心的 tyComp 編號（0 軟、1 中、2 硬、3 半雨胎、4 全雨胎）。 */
    public static final String[] COMP = {"S", "M", "H", "I", "W"};
    /** 中文名稱。 */
    public static final String[] NAME = {"軟胎", "中性胎", "硬胎", "半雨胎", "全雨胎"};
    /** 雨胎從這個編號開始（4.0.0-alpha.96）。 */
    public static final int RAIN = 3;
    /** 電腦車裝的輪胎（它們沒有輪胎模型，只有畫面）：乾路面中性胎，濕路面換雨胎；開賽時決定。 */
    public static int rivals = 1;
    /** 電腦車的 tyComp 是負的（沒有輪胎模型）：-1 用 {@link #rivals}；變天的比賽每台不一樣，存成 -2 減編號（4.0.0-alpha.110）。 */
    public static int ai(int comp) {
        return -2 - comp;
    }

    /** 車上看得到的是哪一種胎。 */
    public static int shown(double tyComp) {
        int c = (int) tyComp;
        return c >= 0 ? c : c == -1 ? rivals : -2 - c;
    }

    /** 乾胎的抓地、磨耗、升溫倍率（與 Phy 相同的值，給選單顯示）。 */
    public static final double[] GRIP = {1.08, 1, 0.94}, WEAR = {2.8, 1, 0.45}, HEAT = {1.25, 1, 0.8};
    /** 顏色（輪胎面板、車輪色環）。 */
    public static final String[] COL = {"#e8353b", "#f2c230", "#e8edf3", "#35c46a", "#2f7df0"};
    /** 最佳工作溫度範圍（°C）。 */
    public static final double[] BEST = {85, 105};
    /** 輪胎面板的顏色門檻：低於 [0] 藍、到 [1] 綠、到 [2] 橘、以上紅。 */
    public static final double[] HUD = {75, 110, 118};
    public static final String COLD = "#4aa3ff", OK = "#35d873", WARM = "#f59a3c", HOT = "#ef4444";
    /** 壽命低於這個比例時抓地快速下降、車隊叫你進站。 */
    public static final double LIFE_LOW = 0.4;
    /** 新胎的溫度（四輪）。 */
    public static final double T0 = 80;

    /** 配方代號 → 編號（找不到時當成中性胎，與 newTyres 相同）。 */
    public static int index(String k) {
        for (int i = 0; i < COMP.length; i++) if (COMP[i].equals(k)) return i;
        return 1;
    }

    /** 設定裡選的輪胎（tyre、pitTyre、pitTyre2），每日挑戰用那一場的；計時賽的路面都是乾的，選了雨胎也用中性胎。 */
    public static String pick(String key) {
        if (Options.dayTyre != null) return Options.dayTyre["tyre".equals(key) ? 0 : 1];
        String v = Settings.u(key);
        return Options.tt() && index(v) >= RAIN ? dry(key) : v;
    }

    /** 換成雨胎之前選的乾胎（4.0.0-alpha.107）：計時賽換天氣時照用，放晴時換回來。 */
    public static String dry(String key) {
        String v = com.grid2026.bridge.Storage.get("grid26.dry." + key);
        return v == null || index(v) >= RAIN ? "M" : COMP[index(v)];
    }

    /**
     * 4.0.0-alpha.87：每條賽道用 C1（最硬）到 C5（最軟）裡連續的三級，這裡是硬胎那一級（中、軟依序加一）。
     * 順序同 TrackDefs.ALL；照 2026 年 F1 各站的配方，沒有 C6 的加拿大與沒辦的吉達用 C3–C5，原創賽道用 C2–C4。
     */
    private static final int[] HARD = {2, 3, 3, 2, 2, 3, 1, 3, 2, 2, 3, 2, 1, 2, 3, 3, 3, 3};

    /** 這條賽道的硬胎是 C 幾。 */
    public static int hard(int track) {
        return track >= 0 && track < HARD.length ? HARD[track] : 2;
    }

    /** 目前選的賽道與模式；計時賽每條賽道都用 C2–C4，新舊成績才能比。 */
    public static int hard() {
        return Options.tt() ? 2 : hard(Options.track);
    }

    /** 第 comp 種的級別，例如 C4；半雨胎是 I、全雨胎是 W。 */
    public static String code(int comp, int hard) {
        return comp >= RAIN ? COMP[comp] : "C" + (hard + 2 - comp);
    }

    /** 名稱加級別，例如「軟胎 C4」；雨胎沒有級別。 */
    public static String label(int comp, int hard) {
        return comp >= RAIN ? NAME[comp] : NAME[comp] + " " + code(comp, hard);
    }

    /** 溫度對應的面板顏色（原 tyHudCol）。 */
    public static String hudCol(double t) {
        return t < HUD[0] ? COLD : t <= HUD[1] ? OK : t <= HUD[2] ? WARM : HOT;
    }
}
