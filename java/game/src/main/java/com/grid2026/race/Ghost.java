package com.grid2026.race;

import com.grid2026.track.TrackData;

/**
 * 計時賽的幽靈車（3.6）：一圈的行車紀錄——錄製、壓縮成文字、還原、依圈內時間取出位置與方向、算出「同一個地方差幾秒」。
 * 純計算，不碰存檔與畫面（見 save/GhostStore、render/GhostCar），也不影響玩家車的物理。
 *
 * <p>每 {@link #EVERY} 個物理步（每秒 15 次）記一筆：x、z（公分）、車頭方向（千分之一弧度），第一筆是過線的那一步（圈內時間 0），
 * 最後一筆是衝線的那一步（圈內時間 = 圈速）。壓縮：與「照上一段的速度直走」的預測值的差（第二次差分）用變長的 64 進位文字寫出來，
 * 一圈大約 5–12 KB。
 */
public final class Ghost {
    /** 每幾個物理步記一筆（1/120 秒一步 → 每秒 15 次）、一筆幾秒、最多幾筆（6 分鐘；更長的圈不錄）。 */
    public static final int EVERY = 8, MAX = 15 * 360;
    public static final double DT = EVERY / 120.0;
    private static final double Q = 100, QH = 1000;
    private static final String A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

    /** 圈速（秒）、是不是個人最佳、車隊、車手、版本、日期、賽道版本。 */
    public double lap;
    public boolean pb;
    public int team;
    public String name = "", ver = "", geo = "";
    public double date;
    /** n 筆紀錄；最後一筆的時間是 lap，其餘是 i × DT。 */
    public int n;
    public double[] x, z, h;
    /** 每一筆在這一圈的進度（公尺，遞增；播放前由 {@link #prepare} 算出）。 */
    private double[] prog;

    // ================= 錄製 =================
    /** 錄一圈：過線時 begin，之後每一步 step，衝線時 end。 */
    public static final class Recorder {
        private final double[] x = new double[MAX + 2], z = new double[MAX + 2], h = new double[MAX + 2];
        private int n, k;
        private boolean on;

        public void begin(double px, double pz, double ph) {
            on = true;
            n = 0;
            k = 0;
            put(px, pz, ph);
        }

        /** 停止錄製（離開、重新開始）。 */
        public void stop() {
            on = false;
        }

        private void put(double px, double pz, double ph) {
            x[n] = px;
            z[n] = pz;
            h[n++] = ph;
        }

        public void step(double px, double pz, double ph) {
            if (!on || ++k % EVERY != 0) return;
            if (n > MAX) on = false; // 太長（停在路邊之類）：這一圈不錄
            else put(px, pz, ph);
        }

        /** 衝線：傳回這一圈（沒在錄、太短是 null）。 */
        public Ghost end(double px, double pz, double ph, double lap) {
            if (!on || n < 15) {
                on = false;
                return null;
            }
            on = false;
            if (k % EVERY == 0) n--; // 最後一筆剛好和衝線同一步：用衝線的那一筆
            put(px, pz, ph);
            Ghost g = new Ghost();
            g.lap = lap;
            g.n = n;
            g.x = java.util.Arrays.copyOf(x, n);
            g.z = java.util.Arrays.copyOf(z, n);
            g.h = java.util.Arrays.copyOf(h, n);
            return g;
        }
    }

    // ================= 壓縮 =================
    private static void var(StringBuilder b, int v) {
        int u = v << 1 ^ v >> 31;
        while (u >= 32 || u < 0) {
            b.append(A.charAt(u & 31 | 32));
            u >>>= 5;
        }
        b.append(A.charAt(u));
    }

    /** 行車紀錄 → 文字。 */
    public String encode() {
        StringBuilder b = new StringBuilder(n * 6);
        double[][] ch = {x, z, h};
        int[] p1 = new int[3], p2 = new int[3];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            // 方向先接成連續的角度（不在 ±180 度跳動）
            double hh = h[i];
            if (i > 0) while (hh - ph > Math.PI) hh -= 2 * Math.PI;
            if (i > 0) while (hh - ph < -Math.PI) hh += 2 * Math.PI;
            ph = hh;
            for (int c = 0; c < 3; c++) {
                int v = (int) Math.round(c == 2 ? hh * QH : ch[c][i] * Q), pred = i == 0 ? 0 : i == 1 || i == n - 1 ? p1[c] : 2 * p1[c] - p2[c];
                var(b, v - pred);
                p2[c] = p1[c];
                p1[c] = v;
            }
        }
        return b.toString();
    }

    /** 文字 → 行車紀錄；內容不對時傳回 false。 */
    public boolean decode(String s, int count) {
        if (s == null || count < 2 || count > MAX + 2) return false;
        n = count;
        x = new double[n];
        z = new double[n];
        h = new double[n];
        int at = 0, len = s.length();
        int[] p1 = new int[3], p2 = new int[3];
        for (int i = 0; i < n; i++)
            for (int c = 0; c < 3; c++) {
                int u = 0, sh = 0, q;
                do {
                    if (at >= len || sh > 30) return false;
                    q = A.indexOf(s.charAt(at++));
                    if (q < 0) return false;
                    u |= (q & 31) << sh;
                    sh += 5;
                } while (q >= 32);
                int v = (u >>> 1 ^ -(u & 1)) + (i == 0 ? 0 : i == 1 || i == n - 1 ? p1[c] : 2 * p1[c] - p2[c]);
                p2[c] = p1[c];
                p1[c] = v;
                if (c == 0) x[i] = v / Q;
                else if (c == 1) z[i] = v / Q;
                else h[i] = v / QH;
            }
        return at == len;
    }

    // ================= 播放 =================
    private double timeOf(int i) {
        return i >= n - 1 ? lap : i * DT;
    }

    /** 算出每一筆在賽道上的進度（即時差距用）。 */
    public void prepare(TrackData T) {
        prog = new double[n];
        double last = 0;
        TrackData.Pos q = new TrackData.Pos();
        int hint = near0(T);
        for (int i = 0; i < n; i++) {
            q = T.trackPos(x[i], z[i], hint, q); // 和玩家車的進度用同一個算法，差距才準
            hint = q.i;
            double s = q.s;
            if (i == 0) s = s > T.tl / 2 ? s - T.tl : s;
            else {
                while (s < last - T.tl / 2) s += T.tl;
                while (s > last + T.tl / 2) s -= T.tl;
            }
            prog[i] = i == 0 ? s : Math.max(last, s);
            last = prog[i];
        }
        prog[n - 1] = Math.max(prog[n - 1], T.tl);
    }

    /** 第一筆（起跑線附近）最近的取樣點。 */
    private int near0(TrackData T) {
        int best = 0;
        double bd = 1e18;
        for (int i = 0; i < T.n; i++) {
            double dx = x[0] - T.px[i], dz = z[0] - T.pz[i], d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    /** 圈內時間 t 的位置與方向，寫進 out = {x, z, h}；t 超出範圍時停在頭尾。 */
    public void at(double t, double[] out) {
        if (t <= 0) t = 0;
        if (t >= lap) t = lap;
        int i = Math.min(n - 2, (int) (t / DT));
        double t0 = timeOf(i), t1 = timeOf(i + 1), f = t1 > t0 ? Math.max(0, Math.min(1, (t - t0) / (t1 - t0))) : 1;
        double dx = x[i + 1] - x[i], dz = z[i + 1] - z[i], gap = Math.sqrt(dx * dx + dz * dz);
        if (gap > 12) { // 1/15 秒移動超過 12 公尺：是「回到賽道」的跳動，不要在中間滑過去
            int j = f < 0.5 ? i : i + 1;
            out[0] = x[j];
            out[1] = z[j];
            out[2] = h[j];
            return;
        }
        // Catmull-Rom（頭尾兩段、旁邊有跳動時用直線）
        boolean cr = i > 0 && i < n - 3 && jump(i - 1) < 12 && jump(i + 1) < 12;
        out[0] = cr ? cr(x[i - 1], x[i], x[i + 1], x[i + 2], f) : x[i] + dx * f;
        out[1] = cr ? cr(z[i - 1], z[i], z[i + 1], z[i + 2], f) : z[i] + dz * f;
        double dh = h[i + 1] - h[i];
        while (dh > Math.PI) dh -= 2 * Math.PI;
        while (dh < -Math.PI) dh += 2 * Math.PI;
        out[2] = h[i] + dh * f;
    }

    private double jump(int i) {
        double dx = x[i + 1] - x[i], dz = z[i + 1] - z[i];
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double cr(double a, double b, double c, double d, double t) {
        return b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }

    /** 幽靈車跑到這一圈的 s 公尺時的圈內時間。 */
    public double timeAt(double s) {
        if (prog == null) return Double.NaN;
        if (s <= prog[0]) return 0;
        if (s >= prog[n - 1]) return lap;
        int lo = 0, hi = n - 1;
        while (hi - lo > 1) {
            int m = lo + hi >>> 1;
            if (prog[m] <= s) lo = m;
            else hi = m;
        }
        double a = prog[lo], b = prog[hi], f = b > a ? (s - a) / (b - a) : 0;
        return timeOf(lo) + (timeOf(hi) - timeOf(lo)) * f;
    }
}
