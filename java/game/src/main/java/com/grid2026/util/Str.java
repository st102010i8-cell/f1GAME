package com.grid2026.util;

/**
 * 不用正規表示式的字串工具。
 * TeaVM 裡 String.split／replaceAll／matches 都會把整個 java.util.regex 編進網頁（約 390 KB），
 * 所以遊戲只用這裡的簡單版本。空白的定義跟 JavaScript 的 \s 與 trim() 一樣（含全形空白 U+3000）。
 */
public final class Str {
    private Str() {
    }

    /** 用單一字元切開字串；跟 JS 的 s.split(',') 一樣，空字串回傳 [""]、保留中間與結尾的空段。 */
    public static String[] split(String s, char sep) {
        int n = 1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == sep) n++;
        String[] out = new String[n];
        int k = 0, from = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == sep) {
                out[k++] = s.substring(from, i);
                from = i + 1;
            }
        }
        out[k] = s.substring(from);
        return out;
    }

    /** 是不是 JavaScript 的空白字元（\s 與 String.prototype.trim 用的同一組）。 */
    public static boolean jsSpace(char c) {
        switch (c) {
            case '\t': case '\n': case 0x0B: case '\f': case '\r': case ' ':
            case 0x00A0: case 0x1680: case 0x2028: case 0x2029: case 0x202F:
            case 0x205F: case 0x3000: case 0xFEFF:
                return true;
            default:
                return c >= 0x2000 && c <= 0x200A;
        }
    }

    /** 等於 JS 的 s.replace(/\s+/g,' ').trim()：連續空白併成一個空格，再去掉頭尾空白。 */
    public static String collapseSpaces(String s) {
        StringBuilder b = new StringBuilder(s.length());
        boolean pend = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (jsSpace(c)) {
                pend = true;
            } else {
                if (pend && b.length() > 0) b.append(' ');
                pend = false;
                b.append(c);
            }
        }
        return b.toString();
    }
}
