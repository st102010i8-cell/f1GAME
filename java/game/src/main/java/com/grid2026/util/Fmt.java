package com.grid2026.util;

import com.grid2026.bridge.Js;

/** 時間格式（原 js/core.js 的 fmt）：圈速顯示成 1:23.456，沒有值時顯示「—」。 */
public final class Fmt {
    private Fmt() {
    }

    public static String lap(double t) {
        if (Double.isNaN(t) || Double.isInfinite(t)) return "—";
        double m = Math.floor(t / 60), s = t - m * 60;
        return (long) m + ":" + (s < 10 ? "0" : "") + Js.fixed(s, 3);
    }
}
