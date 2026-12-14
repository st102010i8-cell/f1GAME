package com.grid2026.bridge;

import org.teavm.jso.JSObject;

/**
 * 組一個 JavaScript 參數物件（材質、貼圖的設定），例如
 * {@code Three.lambert(Params.of().hex("color", 0x2f3a46).i("side", Three.DOUBLE_SIDE).get())}。
 */
public final class Params {
    private final JSObject o = Js.obj();

    private Params() {
    }

    public static Params of() {
        return new Params();
    }

    /** 數字。 */
    public Params n(String k, double v) {
        Js.set(o, k, v);
        return this;
    }

    /** 整數（顏色 0xRRGGBB、列舉值）。 */
    public Params i(String k, int v) {
        Js.set(o, k, v);
        return this;
    }

    public Params hex(String k, int v) {
        Js.set(o, k, v);
        return this;
    }

    public Params b(String k, boolean v) {
        Js.set(o, k, v);
        return this;
    }

    public Params s(String k, String v) {
        Js.set(o, k, v);
        return this;
    }

    public Params o(String k, JSObject v) {
        Js.set(o, k, v);
        return this;
    }

    public JSObject get() {
        return o;
    }
}
