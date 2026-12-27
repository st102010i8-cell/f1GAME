package com.grid2026.track;

import java.util.HashMap;
import java.util.Map;

/**
 * 緩衝區的種類與路緣石的位置（4.0.0-alpha.6）：畫面、車輛物理、手把震動、鏡頭晃動都用同一份資料。
 *
 * <p>每個彎的外側（煞車區到出彎後）依現實的配置是柏油、砂石或自然地面（草地；沙漠賽道是沙地），其他路段是自然地面；街道賽全部是柏油。
 * 白線外 {@link #APRON} 公尺以內一律是柏油。各彎的種類依公開的轉播畫面與照片整理，不是逐彎的官方資料。
 */
final class Runoff {
    private Runoff() {
    }

    /** 柏油、砂石、自然地面（{@link TrackData#tgl} 的值）。 */
    static final int A = 0, G = 1, K = 2;
    /** 白線外多寬的柏油之後才是砂石或自然地面。 */
    static final double APRON = 1.6;

    /** 每個彎外側的種類，依彎號排列；沒有列的賽道（街道賽）全部是柏油。 */
    private static final Map<String, String> T = new HashMap<>();

    static {
        T.put("park", "GKGGKGKGKGGK");
        T.put("at-1969", "AKAGKGGAGG");
        T.put("it-1922", "AAGAAGGGGGA");
        T.put("bh-2002", "AAAAAAAAAAAAAAA");
        T.put("es-1991", "AAGGGKGGGAKGGG");
        T.put("ca-1978", "KAKKKGKAKGKKAA");
        T.put("gb-1948", "AAAAAGGAAKAAAAAGAA");
        T.put("br-1940", "AAKAKGGAGAKAKKK");
        T.put("us-2012", "AAAAAAAAAAAAAAAAAAAA");
        T.put("be-1925", "AAAAAGGGGGGGGGGGGAA");
        T.put("hu-1986", "AAGGGAAGGGGAGG");
        T.put("nl-1948", "GGAGGGGGGGGGGA");
        T.put("jp-1962", "GGKKGGKGGKGKGGAAAK");
    }

    /** 彎的範圍：從彎頂往兩邊走到曲率變小（半徑 500 公尺以上）或轉向相反為止，最多 260 公尺；{起點, 終點}（取樣點，可以超出 0..n）。 */
    private static int[] span(double[] ks, int n, double ds, int ap) {
        double sg = Math.signum(ks[ap]);
        int a = ap, b = ap, m = (int) (260 / ds);
        while (ap - a < m && ks[((a - 1) % n + n) % n] * sg > 1.0 / 500) a--;
        while (b - ap < m && ks[(b + 1) % n] * sg > 1.0 / 500) b++;
        return new int[] {a, b};
    }

    /** 彎頂附近（±25 公尺）曲率最大的取樣點。 */
    private static int apex(double[] ks, int n, double ds, double s) {
        int c = (int) Math.round(s / ds) % n, best = c, w = (int) (25 / ds);
        for (int q = -w; q <= w; q++) {
            int i = ((c + q) % n + n) % n;
            if (Math.abs(ks[i]) > Math.abs(ks[best])) best = i;
        }
        return best;
    }

    /** 填 T.tgl／tgr（0 柏油、1 砂石、2 自然地面）與 T.apl／apr（白線外多寬是柏油）。 */
    static void surfaces(TrackData t) {
        int n = t.n;
        t.tgl = new double[n];
        t.tgr = new double[n];
        t.apl = new double[n];
        t.apr = new double[n];
        String r = T.get(t.def.id);
        if (r == null) {
            apron(t, t.tgl, t.wl, t.apl);
            apron(t, t.tgr, t.wr, t.apr);
            return;
        }
        java.util.Arrays.fill(t.tgl, K);
        java.util.Arrays.fill(t.tgr, K);
        int[] c = Corners.of(t.def.id);
        for (int k = 0; k < c.length && k < r.length(); k++) {
            int ap = apex(t.ks, n, t.ds, c[k]);
            if (Math.abs(t.ks[ap]) < 1.0 / 900) continue;
            int[] sp = span(t.ks, n, t.ds, ap);
            double[] o = t.ks[ap] > 0 ? t.tgl : t.tgr; // 右彎的外側是左邊
            int v = r.charAt(k) == 'A' ? A : r.charAt(k) == 'G' ? G : K, a = sp[0] - (int) (45 / t.ds), b = sp[1] + (int) (80 / t.ds);
            for (int q = a; q <= b; q++) o[((q % n) + n) % n] = v;
        }
        // 起跑直道與維修區：柏油
        for (int i = 0; i < n; i++) {
            double s = i * t.ds;
            boolean grid = s < 140 || s > t.tl - 260;
            if (grid || t.pitRel(s) < t.pitLen + TAP + 10 || t.pitRel(s) > t.tl - TAP - 10) (t.pitSide > 0 ? t.tgl : t.tgr)[i] = A;
            if (grid) (t.pitSide > 0 ? t.tgr : t.tgl)[i] = A;
        }
        apron(t, t.tgl, t.wl, t.apl);
        apron(t, t.tgr, t.wr, t.apr);
    }

    /** 柏油與砂石（草地）相接的地方：邊界在 24 公尺內從護牆斜斜切到白線外 {@link #APRON} 公尺，不是垂直切齊。 */
    private static void apron(TrackData t, double[] g, double[] wall, double[] ap) {
        int n = t.n, m = (int) (24 / t.ds);
        for (int i = 0; i < n; i++) {
            double full = Math.max(APRON, wall[i] - t.hwa[i] + 0.5);
            if (g[i] == A) {
                ap[i] = full;
                continue;
            }
            int q = 1;
            while (q <= m && g[(i + q) % n] != A && g[((i - q) % n + n) % n] != A) q++;
            double e = Math.min(1, (q - 1) / (double) m);
            ap[i] = APRON + (full - APRON) * (1 - e) * (1 - e);
        }
    }

    // ================= 路緣石 =================
    /** 路緣石寬度：入口、彎頂（慢彎較窄）、出口。 */
    static final double KB_IN = 1.0, KB_APEX = 1.3, KB_SLOW = 1.0, KB_OUT = 1.5;

    /**
     * 填 T.kbl／kbr（這一側路緣石的寬度，0 = 沒有）：每個彎的外側入口、內側彎頂、外側出口，只放在賽車線靠近路邊的地方；
     * 兩端 6 公尺漸變到 0（寬度與高度一起），不會突然冒出一塊。
     */
    static void kerbs(TrackData t) {
        int n = t.n;
        t.kbl = new double[n];
        t.kbr = new double[n];
        double ds = t.ds;
        for (int i0 = 0; i0 < n; i0++) {
            // 每一段同向的彎（半徑 260 公尺以內）
            if (Math.abs(t.ks[i0]) <= 1.0 / 260 || Math.abs(t.ks[(i0 - 1 + n) % n]) > 1.0 / 260 && t.ks[(i0 - 1 + n) % n] * t.ks[i0] > 0) continue;
            double sg = Math.signum(t.ks[i0]), km = 0;
            int b = i0;
            while (b - i0 < n && t.ks[b % n] * sg > 1.0 / 260) km = Math.max(km, Math.abs(t.ks[b++ % n]));
            double[] in = sg > 0 ? t.kbr : t.kbl, out = sg > 0 ? t.kbl : t.kbr;
            int e0 = i0 - (int) (75 / ds), e1 = i0 + (int) (12 / ds), x0 = b - (int) (18 / ds), x1 = b + (int) (95 / ds);
            for (int q = i0 - (int) (8 / ds); q <= b + (int) (8 / ds); q++) {
                int i = ((q % n) + n) % n;
                boolean core = t.ks[i] * sg > 0.55 * km; // 彎的中段一定有（髮夾彎的賽車線離內側比較遠）
                near(t, in, q, -sg, core ? 1e9 : 3.6, km > 1.0 / 40 ? KB_SLOW : KB_APEX);
            }
            for (int q = e0; q <= e1; q++) near(t, out, q, sg, 2.7, KB_IN);
            for (int q = x0; q <= x1; q++) near(t, out, q, sg, 2.7, KB_OUT);
        }
        clean(t.kbl, t.wl, t.hwa, ds);
        clean(t.kbr, t.wr, t.hwa, ds);
        // 維修道進出口：路緣石不蓋住車道
        double[] pk = t.pitSide > 0 ? t.kbl : t.kbr;
        for (int i = 0; i < n; i++) if (t.pitRel(i * ds) <= t.pitLen) pk[i] = 0;
        // 4.0.0-alpha.84：車道在入口前、出口後各用一段長度從賽道邊緣展開、收回；附近有路緣石就短一點，至少 TAP_MIN 公尺
        t.pitTapIn = tap(t, pk, t.pitA, -1);
        t.pitTapOut = tap(t, pk, t.pitA + t.pitLen, 1);
        clean(pk, t.pitSide > 0 ? t.wl : t.wr, t.hwa, ds);
    }

    private static final double TAP = 45, TAP_MIN = 20;

    /** 從 s0 往 dir 方向，到路緣石為止最多 TAP 公尺；不到 TAP_MIN 時把那一段路緣石拿掉。 */
    private static double tap(TrackData t, double[] pk, double s0, int dir) {
        double len = 0;
        while (len < TAP) {
            int i = (int) Math.floor(t.wrapS(s0 + dir * (len + 4)) / t.ds) % t.n;
            if (pk[i] > 0) {
                if (len >= TAP_MIN) break;
                pk[i] = 0;
            }
            len += t.ds;
        }
        return len;
    }

    /** 高速彎（半徑 140–450 公尺）內側的路緣石後面有沒有香腸路緣石（畫面與震動共用）。 */
    static boolean sausage(TrackData t, int i, double sd) {
        double k = Math.abs(t.ks[i]);
        if (k < 1.0 / 450 || k > 1.0 / 140 || t.ks[i] * sd > 0) return false;
        double wall = sd > 0 ? t.wl[i] : t.wr[i];
        return (sd > 0 ? t.kbl : t.kbr)[i] > 0.9 && (sd > 0 ? t.tgl : t.tgr)[i] == A && wall >= t.hwa[i] + 3;
    }

    /** 賽車線離 sd 那一側的路邊不到 lim 公尺就放。 */
    private static void near(TrackData t, double[] k, int q, double sd, double lim, double w) {
        int i = ((q % t.n) + t.n) % t.n;
        if (t.hwa[i] - sd * t.line[i] < lim) k[i] = Math.max(k[i], w);
    }

    /** 補上短的缺口（24 公尺以內）、去掉太短的（14 公尺以內）、限制在護牆內、兩端漸變。 */
    private static void clean(double[] k, double[] wall, double[] hwa, double ds) {
        int n = k.length, gap = (int) (24 / ds), min = (int) (14 / ds), ramp = Math.max(1, (int) Math.round(6 / ds));
        int st = -1;
        for (int i = 0; i < n; i++) if (k[i] == 0) {
            st = i;
            break;
        }
        if (st < 0) return;
        for (int c = 1; c <= n; c++) { // 缺口
            int i = (st + c) % n;
            if (k[i] != 0 || k[(i - 1 + n) % n] == 0) continue;
            int len = 0;
            while (len <= gap && k[(i + len) % n] == 0) len++;
            if (len <= gap) for (int q = 0; q < len; q++) k[(i + q) % n] = Math.min(k[(i - 1 + n) % n], k[(i + len) % n]);
        }
        for (int c = 1; c <= n; c++) { // 太短的
            int i = (st + c) % n;
            if (k[i] == 0 || k[(i - 1 + n) % n] != 0) continue;
            int len = 0;
            while (len < n && k[(i + len) % n] != 0) len++;
            if (len < min) for (int q = 0; q < len; q++) k[(i + q) % n] = 0;
        }
        double[] o = new double[n];
        for (int i = 0; i < n; i++) {
            double w = Math.min(k[i], Math.max(0, wall[i] - hwa[i] - 0.4));
            for (int q = 1; q <= ramp; q++) w = Math.min(w, Math.min(k[(i + q) % n], k[(i - q + n) % n]) + 1.5 * q / ramp);
            o[i] = w < 0.12 ? 0 : w;
        }
        System.arraycopy(o, 0, k, 0, n);
    }
}
