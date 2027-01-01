package com.grid2026.race;

import com.grid2026.bridge.Storage;
import com.grid2026.save.Career;
import com.grid2026.util.JsMath;
import com.grid2026.util.Rng;

/**
 * 比賽中變天（4.0.0-alpha.110）：一場比賽的雨量、雲量與路面有多濕，全部是比賽時間的函數，所以重播看到的天氣和比賽時一樣。
 *
 * <p>預報（{@link #seed} 決定，選單就看得到）是「會怎麼變、大約什麼時候」；實際的時間與雨量由那一場的亂數決定，和預報會差一點，
 * 要自己判斷何時換胎。路面的濕度是連續的：0 乾、1 雨後濕地、2 下大雨的路面，和 {@link Options#wxLevel} 的三級同一把尺。
 */
public final class Sky {
    /** 變化的方式：乾 → 大雨、乾 → 小雨、大雨 → 放晴、乾 → 下雨 → 放晴。 */
    public static final int HEAVY = 0, LIGHT = 1, CLEAR = 2, SHOWER = 3;
    private static final String KEY = "grid26.wxSeed";
    /** 短於這個秒數的比賽只會變一次，而且早一點下大雨：太晚變天、雨太小時，進站換胎一定划不來。 */
    private static final double SHORT = 400, LONG = 600;

    private static double seed = Double.NaN;
    /** 每日挑戰指定的預報種子；0 = 用平常的。 */
    public static double fixed;

    /** 這一場的預報用的種子；比完一場換一個。 */
    private static double seed() {
        if (fixed > 0) return fixed;
        if (Double.isNaN(seed)) {
            String s = Storage.get(KEY);
            double v = s == null ? Double.NaN : JsMath.parse(s);
            if (!(v >= 1)) roll();
            else seed = v;
        }
        return seed;
    }

    /** 換一個新的預報。 */
    public static void roll() {
        seed = 1 + Math.floor(Math.random() * 1e6);
        Storage.set(KEY, String.valueOf((long) seed));
    }

    // ================= 預報 =================
    /** 預報：種類、雨開始（或 CLEAR 的雨停）與第二次變化在整場的哪裡（0–1）。 */
    public static final class Plan {
        public int kind;
        public double at, off = 2;
    }

    /** 這條賽道、這個圈數的比賽大約幾秒。 */
    static double length(int track, int laps) {
        return Career.lapS(track) * 1.03 * laps;
    }

    public static Plan plan(int track, int laps) {
        double[] r = {Rng.seed(seed(), 71)};
        double T = length(track, laps), a = Rng.next(r, 0), b = Rng.next(r, 0), c = Rng.next(r, 0);
        Plan p = new Plan();
        boolean small = T < SHORT;
        p.kind = wetStart(a) ? CLEAR : a >= WET1 && T >= LONG ? SHOWER : a >= .34 && a < WET0 && !small ? LIGHT : HEAVY;
        p.at = p.kind == CLEAR ? small ? .05 + .1 * b : .12 + .22 * b : small ? .14 + .12 * b : .2 + .25 * b;
        if (p.kind == SHOWER) {
            p.at = .14 + .14 * b;
            p.off = p.at + .26 + .1 * c;
        }
        return p;
    }

    private static final double WET0 = .5, WET1 = .76;

    private static boolean wetStart(double a) {
        return a >= WET0 && a < WET1;
    }

    /** 起跑時的路面：0 乾、2 下雨。只由預報的種子決定，換賽道、改圈數都不會變，選好的起跑輪胎才會一直適合。 */
    static int startLevel() {
        double[] r = {Rng.seed(seed(), 71)};
        return wetStart(Rng.next(r, 0)) ? 2 : 0;
    }

    private static int lapOf(double f, int laps) {
        return (int) Math.max(1, Math.min(laps, Math.floor(f * laps) + 1));
    }

    /** 給選單看的預報，例如「乾路面起跑，約第 3 圈下大雨」。 */
    public static String forecast(int track, int laps) {
        return (plan(track, laps).kind == CLEAR ? "雨中起跑，" : "乾路面起跑，") + change(track, laps);
    }

    /** 預報的變化，例如「約第 3 圈下大雨」；比賽開始後的無線電也用。 */
    public static String change(int track, int laps) {
        Plan p = plan(track, laps);
        String a = "約第 " + lapOf(p.at, laps) + " 圈";
        switch (p.kind) {
            case CLEAR: return a + "雨停";
            case LIGHT: return a + "下小雨";
            case SHOWER: return a + "下雨、第 " + lapOf(p.off, laps) + " 圈雨停";
            default: return a + "下大雨";
        }
    }

    // ================= 這一場實際的天氣 =================
    /** 雨開始、雨停的比賽時間（秒；沒有 = 無限大，一開始就在下 = 負的），這場雨多大（0–1）。 */
    public final double on, off, amount;
    public final Plan plan;
    /** 每秒一格：雨量 0–1、雲（0 晴、1 雨後、2 下雨的天空）、路面濕度 0–2。 */
    private final float[] rain, cloud, wet;

    public Sky(int track, int laps, double raceSeed) {
        plan = plan(track, laps);
        double[] r = {Rng.seed(raceSeed, 72)};
        double T = length(track, laps), a = Rng.next(r, 0) * 2 - 1, b = Rng.next(r, 0) * 2 - 1, c = Rng.next(r, 0), j = T < SHORT ? .05 : .09;
        // 長的比賽變得慢、短的變得快：路面從乾到積水大約是全場的一成多，變乾要兩倍的時間
        double k = Math.max(.4, Math.min(1.2, T / 720)), ramp = 18 * k;
        boolean clear = plan.kind == CLEAR;
        on = clear ? -1e6 : (plan.at + a * j) * T;
        off = clear ? (plan.at + a * j * .8) * T : plan.kind == SHOWER ? Math.max(on + .2 * T, (plan.off + b * j) * T) : Double.POSITIVE_INFINITY;
        // 預報的大小雨有四分之一會不準（短的比賽一定是大雨）
        boolean light = plan.kind == LIGHT ? c < .75 : plan.kind == HEAVY && T >= SHORT && c < .25;
        amount = light ? .5 : 1;
        int n = (int) Math.ceil(T * 1.6) + 240;
        rain = new float[n];
        cloud = new float[n];
        wet = new float[n];
        double w = clear ? 2 : 0;
        for (int i = 0; i < n; i++) {
            double up = clamp((i - on) / ramp), dn = clamp((i - off) / ramp), q = amount * up * (1 - dn);
            rain[i] = (float) q;
            double before = clamp((i - on + 60 * k) / (60 * k)), top = 1 + amount, after = clamp((i - off) / (150 * k));
            cloud[i] = (float) (before * (1 + (top - 1) * up) * (1 - .75 * after));
            wet[i] = (float) w;
            double goal = 2 * q;
            if (w < goal) w = Math.min(goal, w + q / (50 * k));
            else if (w > goal) w = Math.max(goal, w - 1 / (95 * k));
        }
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    private static double at(float[] a, double t) {
        if (!(t > 0)) return a[0];
        int i = (int) t;
        if (i >= a.length - 1) return a[a.length - 1];
        return a[i] + (a[i + 1] - a[i]) * (t - i);
    }

    public double rain(double t) {
        return at(rain, t);
    }

    public double cloud(double t) {
        return at(cloud, t);
    }

    public double wet(double t) {
        return at(wet, t);
    }
}
