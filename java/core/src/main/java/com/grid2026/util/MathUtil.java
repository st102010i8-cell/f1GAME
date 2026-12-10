package com.grid2026.util;

/**
 * 常用的數學小工具，對應原版 js/core.js 開頭的 clamp、lerp、wrapPi 等函式。
 * 全部是 static 方法，沒有狀態；也刻意不用 java.util.function 之類的東西，TeaVM 轉譯最單純。
 */
public final class MathUtil {
    private MathUtil() {}

    public static final float PI = (float) Math.PI;
    public static final float TAU = (float) (Math.PI * 2);

    /** 把 v 限制在 [a, b]。 */
    public static float clamp(float v, float a, float b) {
        return v < a ? a : (v > b ? b : v);
    }

    public static double clamp(double v, double a, double b) {
        return v < a ? a : (v > b ? b : v);
    }

    /** 線性內插：t=0 得 a，t=1 得 b。 */
    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 角度折回 [-π, π)（用於航向差）。 */
    public static float wrapPi(float a) {
        double t = (a + Math.PI) % TAU;
        if (t < 0) t += TAU;
        return (float) (t - Math.PI);
    }

    /** 從角度 b 轉到角度 a 的最短差值。 */
    public static float angDiff(float a, float b) {
        return wrapPi(a - b);
    }

    /** smoothstep：e0..e1 之間平滑地從 0 走到 1。 */
    public static float smoothstep(float e0, float e1, float x) {
        float t = clamp((x - e0) / (e1 - e0), 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    public static float sign(float v) {
        return v > 0 ? 1f : (v < 0 ? -1f : 0f);
    }

    public static float hypot(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }

    /** 跟隨用的指數平滑係數：與畫面更新率無關（1 - e^(-k·dt)）。 */
    public static float expK(float k, float dt) {
        return 1f - (float) Math.exp(-k * dt);
    }

    /**
     * sRGB 分量（0..1）轉線性。原版的車身塗裝是 canvas 貼圖（sRGB），算光照前會先轉成線性；
     * 這裡用純色畫車身時用同樣的轉換，顏色才會和原版一樣。
     */
    public static float srgbToLinear(float c) {
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** 0xRRGGBB 轉 0..1 的分量。 */
    public static float r(int hex) { return ((hex >> 16) & 255) / 255f; }
    public static float g(int hex) { return ((hex >> 8) & 255) / 255f; }
    public static float b(int hex) { return (hex & 255) / 255f; }
}
