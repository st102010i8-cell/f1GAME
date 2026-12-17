package com.grid2026.util;

/**
 * 與 JavaScript 版完全相同的數學小工具。
 *
 * <p>物理核心要和 JS 版逐步比對（誤差要小於 0.1%，實際目標是完全一樣），所以每個函式都照 原 js/core.js 的寫法：
 * <ul>
 *   <li>{@link #clamp}：{@code v<a?a:v>b?b:v}，NaN 會原樣傳回（和 JS 一樣）。</li>
 *   <li>{@link #wrapPi}：角度包到 -π..π，用與 JS 相同的兩次取餘數。</li>
 *   <li>全部用 double：TeaVM 把 double 直接編成 JavaScript 的 number，計算結果與 JS 版位元相同。</li>
 * </ul>
 *
 * <p>TeaVM 編譯時要注意的地方（不照做的話結果最後一位會和 JS 不同，電腦車會慢慢偏離）：
 * <ul>
 *   <li>Math.hypot 被編成 sqrt(a·a+b·b)、(double)(float)x 被編成什麼都不做：一律用這裡的 {@link #hypot}、{@link #f32}，
 *       網頁版啟動時會換成 JS 的 Math.hypot、Math.fround。</li>
 *   <li>a*(b*c)、a*(b/c)、a+(b+c)、x *= b*c、x += b+c 會被印成由左往右算（括號不見）：括號那一項放左邊，
 *       寫成 (b*c)*a、(b+c)+x（乘法、加法可交換，結果與 JS 位元相同）。</li>
 *   <li>x &gt; 0 會被編成 !(x &lt;= 0)：x 可能是 NaN（JS 的 undefined）時要先用 Double.isNaN 排除。</li>
 * </ul>
 */
public final class JsMath {
    private JsMath() {
    }

    public static final double PI = Math.PI;

    /** 兩數的平方和開根號。 */
    public interface Hypot {
        double hypot(double a, double b);
    }

    /**
     * JS 的 Math.hypot。TeaVM 把 Java 的 Math.hypot 編成 sqrt(a·a+b·b)，最後一位會和瀏覽器的 Math.hypot 不同，
     * 電腦車的位置就會一點一點偏離 JS 版；網頁版（physweb）啟動時把這裡換成真正的 JS Math.hypot。
     */
    public static Hypot HYPOT = Math::hypot;

    public static double hypot(double a, double b) {
        return HYPOT.hypot(a, b);
    }

    /** 一個數取到 float32 精度。 */
    public interface F32 {
        double f32(double x);
    }

    /**
     * 存進 JS 的 Float32Array 時的捨入（Math.fround）。TeaVM 把 (double)(float)x 編成什麼都不做，
     * 所以網頁版（physweb）啟動時把這裡換成真正的 Math.fround；在 Java 裡就是 float 轉型。
     */
    public static F32 F32 = x -> (double) (float) x;

    public static double f32(double x) {
        return F32.f32(x);
    }

    /** 字串轉數字（JS 的 Number(s)）。 */
    public interface Parse {
        double parse(String s);
    }

    /**
     * 資料字串（賽道座標、高低差）轉成數字。網頁版啟動時由 bridge 換成 JS 的 Number()，
     * 保證和 JavaScript 版讀到的值位元相同；在 Java 裡用 Double.parseDouble（同樣是最接近的 double）。
     */
    public static Parse PARSE = Double::parseDouble;

    public static double parse(String s) {
        return PARSE.parse(s);
    }

    /** JS 的 Math.round（.5 往正方向）。 */
    public static double round(double x) {
        return Math.floor(x + 0.5);
    }

    /** JS 的 Math.sign。 */
    public static double sign(double x) {
        return Math.signum(x);
    }

    /** 同 JS 的 Math.max(a, Math.min(b, v))：v 是 NaN 時回傳 NaN（TeaVM 會把比較反過來寫，NaN 要先處理）。 */
    public static double clamp(double v, double a, double b) {
        if (Double.isNaN(v)) return v;
        return v < a ? a : v > b ? b : v;
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static double wrapPi(double a) {
        return ((a + PI) % (2 * PI) + 2 * PI) % (2 * PI) - PI;
    }

    /** JS 的 {@code x||d}：0、NaN（undefined/null）時用預設值。 */
    public static double or(double x, double d) {
        return x == 0 || Double.isNaN(x) ? d : x;
    }

    /** JS 的布林判斷（0 與 NaN 為假）。 */
    public static boolean truthy(double x) {
        return x != 0 && !Double.isNaN(x);
    }
}
