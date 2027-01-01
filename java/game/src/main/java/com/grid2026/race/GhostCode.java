package com.grid2026.race;

import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;

/**
 * 和朋友比幽靈車的代碼（4.0.0-alpha.128）：把一圈變成一段可以貼在聊天軟體裡的文字，朋友貼上就能追這台車，不用連線。
 *
 * <p>格式：{@code G26GHOST.<賽道 id>.<內容><檢查碼 6 字>}。內容是變長的 64 進位數字：格式版本、賽道形狀檢查碼、圈速（萬分之一秒）、車隊、
 * 車手名稱、行車紀錄（每秒 5 筆：x、z 每格 5 公分、方向每格 1/200 弧度）、油門與煞車（每格 10%）。
 * 比存檔（每秒 15 筆）精簡，一圈大約 2–3 千字；還原時用三次曲線補回每秒 15 筆。
 *
 * <p>代碼是別人給的，什麼都不能相信：{@link #decode} 對任何文字都不會出錯或跑很久，每個數字都檢查範圍；
 * {@link #fits} 再確認這一圈真的沿著這條賽道跑完。檢查碼只用來發現沒複製完整，不是防作弊。
 */
public final class GhostCode {
    private GhostCode() {
    }

    public static final String HEAD = "G26GHOST.";
    /** 不用底線、減號、星號：有些聊天軟體會把它們當成排版符號吃掉。 */
    private static final String A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+=";
    private static final int FORMAT = 1, SKIP = 3, CRC = 6, NAME = 16;
    /** 貼上的文字最多看幾個字（6 分鐘的一圈也用不到兩萬）。 */
    private static final int MAX_TEXT = 60000;
    private static final double STEP = SKIP * Ghost.DT, Q = 20, QH = 200, QT = 1e4, MAX_LAP = Ghost.MAX * Ghost.DT, FAR = 50000, VMAX = 130;

    /** 解開的結果：err 不是 null 時是給玩家看的原因，其他欄位不能用。 */
    public static final class Out {
        public String err, id, code;
        public int geo;
        public Ghost ghost;
    }

    // ================= 寫 =================
    private static void put(StringBuilder b, int v) {
        int u = v << 1 ^ v >> 31;
        while (u >= 32 || u < 0) {
            b.append(A.charAt(u & 31 | 32));
            u >>>= 5;
        }
        b.append(A.charAt(u));
    }

    /** FNV-1a（文字都是 ASCII）。 */
    public static int hash(String s) {
        int h = 0x811c9dc5;
        for (int i = 0; i < s.length(); i++) h = (h ^ s.charAt(i)) * 0x01000193;
        return h;
    }

    private static String crc(String s) {
        int h = hash(s);
        StringBuilder b = new StringBuilder(CRC);
        for (int i = 0; i < CRC; i++) b.append(A.charAt(h >>> 6 * i & 63));
        return b.toString();
    }

    /** 這一圈 → 代碼；id = 賽道，geo = 賽道版本（GhostStore.geo）。 */
    public static String encode(Ghost g, String id, String geo) {
        int reg = (g.n - 2) / SKIP + 1, m = reg + 1;
        StringBuilder b = new StringBuilder(m * 7);
        put(b, FORMAT);
        put(b, hash(geo));
        put(b, (int) Math.round(g.lap * QT));
        put(b, g.team);
        int[] name = g.name.codePoints().limit(NAME).toArray();
        put(b, name.length);
        for (int c : name) put(b, c);
        put(b, g.tel != null ? 1 : 0);
        put(b, m);
        int[] p1 = new int[3], p2 = new int[3];
        int t1 = 0, t2 = 0;
        double ph = 0;
        for (int j = 0; j < m; j++) {
            int i = j < reg ? j * SKIP : g.n - 1;
            double h = g.h[i];
            if (j > 0) h = ph + turn(h - ph);
            ph = h;
            for (int c = 0; c < 3; c++) {
                int v = (int) Math.round(c == 0 ? g.x[i] * Q : c == 1 ? g.z[i] * Q : h * QH);
                put(b, v - (j == 0 ? 0 : j == 1 || j == m - 1 ? p1[c] : 2 * p1[c] - p2[c]));
                p2[c] = p1[c];
                p1[c] = v;
            }
            if (g.tel == null) continue;
            int t = ten(g.tel[Ghost.THR][i]), k = ten(g.tel[Ghost.BRK][i]);
            put(b, t - t1);
            put(b, k - t2);
            t1 = t;
            t2 = k;
        }
        String s = id + "." + b;
        return HEAD + s + crc(s);
    }

    private static int ten(int pct) {
        return (int) Math.round(Math.max(0, Math.min(100, pct)) / 10.0);
    }

    /** 角度差收進 ±π。 */
    private static double turn(double a) {
        return a - 2 * Math.PI * Math.floor(a / (2 * Math.PI) + 0.5);
    }

    // ================= 讀 =================
    /** 依序讀數字；超出結尾或不認得的字之後 bad = true，讀到的都是 0。 */
    private static final class In {
        final String s;
        int at;
        boolean bad;

        In(String s) {
            this.s = s;
        }

        int get() {
            int u = 0, sh = 0, q;
            do {
                q = bad || at >= s.length() || sh > 30 ? -1 : A.indexOf(s.charAt(at++));
                if (q < 0) {
                    bad = true;
                    return 0;
                }
                u |= (q & 31) << sh;
                sh += 5;
            } while (q >= 32);
            return u >>> 1 ^ -(u & 1);
        }
    }

    private static Out fail(String m) {
        Out o = new Out();
        o.err = m;
        return o;
    }

    private static final String BROKEN = "代碼不完整或被改過，請朋友再複製一次完整的代碼。";

    /** 貼上的文字 → 這一圈（前後多貼了別的字、中間被斷行都可以）。還沒有確認和賽道合不合，見 {@link #fits}。 */
    public static Out decode(String text) {
        String t = text == null ? "" : text;
        int k = t.indexOf(HEAD);
        if (k < 0) {
            String s = t.trim();
            return fail(s.isEmpty() ? "先把朋友傳來的代碼貼在框裡。" : s.startsWith("G26.") ? "這是設定代碼，不是幽靈車代碼；請到「設定 → 按鍵」的「設定與進度備份」套用。"
                    : "找不到幽靈車代碼，代碼的開頭是 G26GHOST。");
        }
        // 只留代碼會用到的字（去掉換行與聊天軟體插進來的看不見的字），遇到別的字就停
        StringBuilder b = new StringBuilder();
        for (int i = k + HEAD.length(), end = Math.min(t.length(), i + MAX_TEXT); i < end; i++) {
            char c = t.charAt(i);
            if (c <= ' ' || c == 0xa0 || c >= 0x200b && c <= 0x200f || c == 0x2060 || c == 0xfeff) continue;
            if (c != '.' && c != '-' && A.indexOf(c) < 0) break;
            b.append(c);
        }
        String s = b.toString();
        int dot = s.indexOf('.');
        if (dot < 1 || dot > 20) return fail(BROKEN);
        // 內容有多長由內容自己決定（後面可能黏著別的字）：先照格式走到底，再對檢查碼
        Out o = new Out();
        o.id = s.substring(0, dot);
        In in = new In(s);
        in.at = dot + 1;
        int format = in.get();
        if (!in.bad && format > FORMAT && format < 100) return fail("這段代碼是比較新的版本做的，請先更新遊戲再貼一次。");
        if (format != FORMAT) return fail(BROKEN);
        o.geo = in.get();
        Ghost g = o.ghost = new Ghost();
        g.friend = true;
        g.lap = in.get() / QT;
        g.team = in.get();
        int len = in.get();
        if (in.bad || len < 0 || len > NAME) return fail(BROKEN);
        StringBuilder nm = new StringBuilder();
        for (int i = 0; i < len; i++) {
            int c = in.get();
            if (shown(c)) nm.appendCodePoint(c);
        }
        g.name = nm.toString();
        int tel = in.get(), m = in.get(), reg = m - 1;
        if (in.bad || g.team < 0 || g.team >= com.grid2026.car.Team.ALL.length || tel < 0 || tel > 1 || m < 10 || !(g.lap > 0) || g.lap > MAX_LAP
                || g.lap <= (reg - 1) * STEP || g.lap > reg * STEP + 0.05) return fail(BROKEN);
        double[][] v = new double[tel == 1 ? 5 : 3][m];
        int[] p1 = new int[3], p2 = new int[3];
        int t1 = 0, t2 = 0;
        for (int j = 0; j < m; j++) {
            for (int c = 0; c < 3; c++) {
                int w = in.get() + (j == 0 ? 0 : j == 1 || j == m - 1 ? p1[c] : 2 * p1[c] - p2[c]);
                p2[c] = p1[c];
                p1[c] = w;
                v[c][j] = w / (c == 2 ? QH : Q);
                if (Math.abs(v[c][j]) > (c == 2 ? 1000 : FAR)) in.bad = true;
            }
            if (tel == 1) {
                v[3][j] = (t1 += in.get()) * 10;
                v[4][j] = (t2 += in.get()) * 10;
                if (t1 < 0 || t1 > 10 || t2 < 0 || t2 > 10) in.bad = true;
            }
            if (in.bad) return fail(BROKEN);
        }
        int end = in.at;
        if (s.length() < end + CRC || !crc(s.substring(0, end)).equals(s.substring(end, end + CRC))) return fail(BROKEN);
        if (TrackDefs.indexOf(o.id) < 0) return fail("這段代碼的賽道這個版本沒有，請先更新遊戲再貼一次。");
        fill(g, v, m);
        o.code = HEAD + s.substring(0, end + CRC);
        return o;
    }

    /** 名稱裡可以出現的字：控制字元、看不見的字、改變文字方向的字都不要。 */
    private static boolean shown(int c) {
        return c >= 32 && c <= 0x10ffff && !(c >= 0x7f && c < 0xa0) && !(c >= 0x200b && c <= 0x200f) && !(c >= 0x2028 && c <= 0x202e) && !(c >= 0x2060 && c <= 0x206f)
                && !(c >= 0xd800 && c < 0xe000) && c != 0xfeff && c != 0x61c;
    }

    /** 每秒 5 筆 → 每秒 15 筆（位置與方向用三次曲線，踏板用直線，車速由位置算）。 */
    private static void fill(Ghost g, double[][] v, int m) {
        int n = (int) Math.ceil(g.lap / Ghost.DT - 1e-6) + 1;
        g.n = n;
        g.x = new double[n];
        g.z = new double[n];
        g.h = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i == n - 1 ? g.lap : i * Ghost.DT;
            int j = Math.min(m - 2, (int) (t / STEP + 1e-9));
            double a = j * STEP, e = time(g, m, j + 1) - a, f = Math.max(0, Math.min(1, (t - a) / e));
            double dx = v[0][j + 1] - v[0][j], dz = v[1][j + 1] - v[1][j];
            if (dx * dx + dz * dz > VMAX * STEP * VMAX * STEP) f = f < 0.5 ? 0 : 1; // 「回到賽道」的跳動：不要滑過去
            g.x[i] = cubic(g, v[0], m, j, f);
            g.z[i] = cubic(g, v[1], m, j, f);
            g.h[i] = cubic(g, v[2], m, j, f);
        }
        if (v.length < 5) return;
        int[][] tel = new int[Ghost.CH][n];
        for (int i = 0; i < n; i++) {
            double t = i == n - 1 ? g.lap : i * Ghost.DT;
            int j = Math.min(m - 2, (int) (t / STEP + 1e-9));
            double a = j * STEP, f = Math.max(0, Math.min(1, (t - a) / (time(g, m, j + 1) - a)));
            double sp = g.speed(i);
            tel[Ghost.V][i] = Double.isNaN(sp) ? 0 : (int) Math.round(sp);
            tel[Ghost.THR][i] = (int) Math.round(v[3][j] + (v[3][j + 1] - v[3][j]) * f);
            tel[Ghost.BRK][i] = (int) Math.round(v[4][j] + (v[4][j + 1] - v[4][j]) * f);
        }
        g.tel = tel;
    }

    private static double time(Ghost g, int m, int j) {
        return j == m - 1 ? g.lap : j * STEP;
    }

    /** 第 j 到 j+1 筆之間比例 f 的值（Hermite，斜率取前後兩筆；間隔可以不一樣長）。 */
    private static double cubic(Ghost g, double[] p, int m, int j, double f) {
        double dt = time(g, m, j + 1) - time(g, m, j), d = p[j + 1] - p[j], s0 = slope(g, p, m, j) * dt, s1 = slope(g, p, m, j + 1) * dt;
        if (f <= 0) return p[j];
        if (f >= 1) return p[j + 1];
        return p[j] + f * (s0 + f * (3 * d - 2 * s0 - s1 + f * (s0 + s1 - 2 * d)));
    }

    private static double slope(Ghost g, double[] p, int m, int j) {
        int a = Math.max(0, j - 1), b = Math.min(m - 1, j + 1);
        if (b == m - 1 && b > a + 1) b = j; // 最後一段可能很短，量化的誤差會被放大
        return (p[b] - p[a]) / (time(g, m, b) - time(g, m, a));
    }

    // ================= 和賽道對照 =================
    /** 這一圈是不是真的在這條賽道上跑完（geo = 這台裝置的賽道版本）；可以用時傳回 null，不行時是原因。 */
    public static String fits(Out o, TrackData T, String geo) {
        if (o.geo != hash(geo)) return "你和朋友的遊戲版本不同，這條賽道的形狀不一樣。兩邊都更新到最新版，再請朋友重新跑一圈、複製代碼。";
        Ghost g = o.ghost;
        if (g.lap < T.tl / VMAX) return BROKEN;
        TrackData.Pos q = new TrackData.Pos();
        int hint = T.nearest(g.x[0], g.z[0], 0, T.n), jumps = 0;
        double last = 0;
        for (int i = 0; i < g.n; i++) {
            if (i > 0) {
                double dx = g.x[i] - g.x[i - 1], dz = g.z[i] - g.z[i - 1];
                if (dx * dx + dz * dz > 144) { // 一筆超過 12 公尺只會是「回到賽道」
                    if (++jumps > 20) return BROKEN;
                    hint = T.nearest(g.x[i], g.z[i], hint, T.n);
                }
            }
            q = T.trackPos(g.x[i], g.z[i], hint, q);
            hint = q.i;
            if (!(Math.abs(q.d) < 250)) return BROKEN;
            double s = last + T.tl * frac((q.s - last) / T.tl);
            if (i == 0 && Math.abs(s) > 60) return BROKEN;
            last = s;
        }
        return Math.abs(last - T.tl) > 60 ? BROKEN : null;
    }

    /** 收進 ±0.5。 */
    private static double frac(double a) {
        return a - Math.floor(a + 0.5);
    }
}
