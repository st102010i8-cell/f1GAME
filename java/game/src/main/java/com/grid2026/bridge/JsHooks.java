package com.grid2026.bridge;

import com.grid2026.util.JsMath;
import org.teavm.jso.JSBody;

/**
 * 把 {@link JsMath} 的幾個計算換成瀏覽器原生的版本，讓 Java 版的結果和原版 JavaScript 逐位元相同：
 * Math.hypot（TeaVM 自己的寫法最後一位會不同）、Math.fround（TeaVM 把 float 轉型編成什麼都不做）、
 * Number()（賽道資料字串轉數字）。遊戲啟動時第一件事就呼叫 {@link #install}。
 */
public final class JsHooks {
    private JsHooks() {
    }

    @JSBody(params = {"a", "b"}, script = "return Math.hypot(a, b);")
    private static native double hypot(double a, double b);

    @JSBody(params = {"x"}, script = "return Math.fround(x);")
    private static native double fround(double x);

    @JSBody(params = {"s"}, script = "return Number(s);")
    private static native double number(String s);

    public static void install() {
        JsMath.HYPOT = JsHooks::hypot;
        JsMath.F32 = JsHooks::fround;
        JsMath.PARSE = JsHooks::number;
    }
}
