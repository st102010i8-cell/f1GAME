package com.grid2026.util;

/**
 * 版本號的先後（4.0.0-alpha.2 起，更新檢查用）：主版.功能.修正，後面可以加測試版（-alpha.1）。
 * 測試版比同號的正式版舊；測試版之間逐段比，數字照大小、文字照字母，段數多的比較新。
 */
public final class Ver {
    private Ver() {
    }

    /** a 是不是比 b 新；看不懂的版本號一律當成「沒有比較新」。 */
    public static boolean newer(String a, String b) {
        return ok(a) && ok(b) && compare(a, b) > 0;
    }

    /** 格式對不對：三段數字，後面可以有 - 開頭的測試版。 */
    static boolean ok(String v) {
        if (v == null) return false;
        String[] c = Str.split(core(v), '.');
        if (c.length != 3) return false;
        for (String s : c) if (num(s) < 0) return false;
        int k = v.indexOf('-');
        if (k < 0) return true;
        for (String s : Str.split(v.substring(k + 1), '.')) {
            if (s.isEmpty()) return false;
            for (int i = 0; i < s.length(); i++) {
                char h = s.charAt(i);
                if (!(h >= '0' && h <= '9' || h >= 'a' && h <= 'z' || h >= 'A' && h <= 'Z')) return false;
            }
        }
        return true;
    }

    static int compare(String a, String b) {
        String[] x = Str.split(core(a), '.'), y = Str.split(core(b), '.');
        for (int i = 0; i < 3; i++) {
            int d = num(x[i]) - num(y[i]);
            if (d != 0) return d;
        }
        int p = a.indexOf('-'), q = b.indexOf('-');
        if (p < 0 || q < 0) return p < 0 && q < 0 ? 0 : p < 0 ? 1 : -1;
        x = Str.split(a.substring(p + 1), '.');
        y = Str.split(b.substring(q + 1), '.');
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            int m = num(x[i]), n = num(y[i]);
            int d = m >= 0 && n >= 0 ? m - n : m >= 0 ? -1 : n >= 0 ? 1 : x[i].compareTo(y[i]);
            if (d != 0) return d;
        }
        return x.length - y.length;
    }

    private static String core(String v) {
        int k = v.indexOf('-');
        return k < 0 ? v : v.substring(0, k);
    }

    /** 全部是數字時的值（最多 6 位），不是的話 −1。 */
    private static int num(String s) {
        if (s.isEmpty() || s.length() > 6) return -1;
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return -1;
            n = n * 10 + c - '0';
        }
        return n;
    }
}
