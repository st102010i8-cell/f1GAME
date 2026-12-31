package com.grid2026.audio;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.RadioClips;
import com.grid2026.save.Settings;

/**
 * 車隊無線電的中文語音：把畫面上的無線電文字拆成語音包（tools/build_radio.py）裡的片段，接起來唸。
 * 數字由 0–99 等片段組成，圈速唸成「一分二十三秒四五六」。有一段拆不出來（新加的文字還沒錄）就用裝置自己的中文語音唸整句。
 * 接在 {@link Engine} 的總音量後面，所以跟著引擎聲的開關；另外有自己的開關（assist.radioV）與音量（assist.radioVol）。
 */
public final class Voice {
    private Voice() {
    }

    /** 唸到什麼時候（音訊時鐘的秒數）。 */
    private static double until;
    private static StringBuilder keys, gaps;
    private static double len;

    public static boolean enabled() {
        return !Js.isFalse(Settings.assist(), "radioV");
    }

    /** 音量 0–100（預設 80）。 */
    public static double vol() {
        double v = Settings.an("radioVol");
        return Double.isNaN(v) ? 80 : Math.max(0, Math.min(100, v));
    }

    /** 先把語音包下載好（約 1.4 MB，背景進行）。 */
    static void warm() {
        if (enabled()) RadioClips.load("lib/radio.js?v=" + com.grid2026.ui.Page.VERSION);
    }

    /** 現在是不是正在唸（引擎聲會小一點，音訊時鐘不可以停）。 */
    static boolean busy(double t) {
        return t < until;
    }

    /** 唸一句，傳回大約幾秒；沒有唸（關閉、靜音、語音包還沒下載好）是 0。 */
    public static double say(String msg) {
        if (Engine.muted || !enabled() || vol() <= 0 || Engine.ctx() == null) return 0;
        stop();
        if (!RadioClips.ready()) {
            warm();
            if (!RadioClips.failed()) return 0;
        } else if (split(msg)) {
            RadioClips.play(Engine.ctx(), Engine.out(), Engine.crowdNoise(), keys.toString(), gaps.toString(), vol() / 100 * 2.4);
            until = Engine.ctx().getCurrentTime() + len + 0.4;
            return len + 0.3;
        }
        return RadioClips.device(cut(msg), vol() / 100) ? 0.8 + msg.length() * 0.2 : 0;
    }

    /** 設定畫面的試聽。 */
    public static void sample() {
        Engine.wake();
        say("Box, box：輪胎壽命剩不到 40%，進站換新胎");
    }

    public static void stop() {
        until = 0;
        RadioClips.stop(Engine.ctx());
    }

    // ================= 文字 → 片段 =================
    /** 「賽道新紀錄 1:23.456 · 名字」後面的名字不唸。 */
    private static String cut(String s) {
        int i = s.indexOf(" · ");
        return i < 0 ? s : s.substring(0, i);
    }

    private static boolean digit(String s, int i) {
        return i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9';
    }

    private static boolean add(String k) {
        int ms = RadioClips.ms(k);
        if (ms < 0) return false;
        if (keys.length() > 0) {
            keys.append('\n');
            gaps.append(',');
        }
        keys.append(k);
        gaps.append("0.02");
        len += ms / 1000.0 + 0.02;
        return true;
    }

    /** 上一段後面停久一點（逗號、句號）。 */
    private static void pause() {
        if (gaps.length() == 0 || gaps.charAt(gaps.length() - 1) == '4') return;
        gaps.setLength(gaps.length() - 4);
        gaps.append("0.14");
        len += 0.12;
    }

    /** 0–399 的整數。 */
    private static boolean num(int n) {
        if (n < 100) return add("#" + n);
        if (n > 399 || !add("#" + n / 100 * 100)) return false;
        int r = n % 100;
        return r == 0 || (r >= 10 || add("#0")) && add("#" + r);
    }

    /** 逐位唸小數。 */
    private static boolean digits(String s, int a, int b) {
        for (int i = a; i < b; i++) if (!add("#" + s.charAt(i))) return false;
        return true;
    }

    private static boolean split(String msg) {
        String s = cut(msg);
        int n = s.length(), i = 0;
        keys = new StringBuilder();
        gaps = new StringBuilder();
        len = 0.25;
        while (i < n) {
            char c = s.charAt(i);
            if (" ，。！：、（）「」—+".indexOf(c) >= 0) {
                if (c != ' ' && c != '+') pause();
                i++;
                continue;
            }
            int j = n;
            while (j > i && RadioClips.ms(s.substring(i, j)) < 0) j--;
            if (j > i) {
                add(s.substring(i, j));
                i = j;
                continue;
            }
            if (!digit(s, i)) return false;
            j = i;
            int v = 0;
            while (digit(s, j) && j - i < 4) v = v * 10 + s.charAt(j++) - '0';
            if (j < n && s.charAt(j) == ':' && digit(s, j + 1) && digit(s, j + 2)) { // 圈速 1:23.456
                int sec = (s.charAt(j + 1) - '0') * 10 + s.charAt(j + 2) - '0';
                if (!add("#" + v + "分") && !(num(v) && add("分")) || !num(sec) || !add("秒")) return false;
                i = j + 3;
                if (i < n && s.charAt(i) == '.') {
                    j = ++i;
                    while (digit(s, j)) j++;
                    if (!digits(s, i, j)) return false;
                    i = j;
                }
                continue;
            }
            boolean dec = j < n && s.charAt(j) == '.' && digit(s, j + 1);
            int u = j;
            while (u < n && s.charAt(u) == ' ') u++;
            if (!dec && v == 2 && u < n && "圈台次秒".indexOf(s.charAt(u)) >= 0) {
                if (!add("兩")) return false;
            } else if (!num(v)) return false;
            i = j;
            if (dec) {
                j = ++i;
                while (digit(s, j)) j++;
                if (!add("點") || !digits(s, i, j)) return false;
                i = j;
            }
        }
        return keys.length() > 0;
    }

    /** 測試用：一句文字拆成哪些片段（拆不出來是空字串）。 */
    public static String test(String msg) {
        return split(msg) ? Js.fixed(len, 2) + "|" + keys.toString().replace('\n', '|') : "";
    }
}
