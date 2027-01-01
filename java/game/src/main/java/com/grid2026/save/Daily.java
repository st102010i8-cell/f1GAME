package com.grid2026.save;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Rng;
import com.grid2026.util.Str;

/**
 * 每日挑戰：每天一個題目（日期決定，同一天大家都一樣），完成的天數連續累計。這裡只有題目、規則與存檔，畫面在 {@code ui.DailyView}。
 *
 * <p>存在 {@code grid26.daily}：{@code 版本;最後完成的日子;連續幾天;最長幾天;總共幾天;最近 7 天}。
 * 日子是 1970-01-01 起的第幾天（這台裝置的時區），最近 7 天是位元（最低位 = 最後完成的那一天）。
 */
public final class Daily {
    private Daily() {
    }

    public static final String KEY = "grid26.daily";

    /** 題目的種類；每 8 天各出現一次，順序打亂。 */
    public static final int RAIN = 0, CHASE = 1, HOLD = 2, CLEAN = 3, FAST = 4, LAP = 5, SKY = 6, WIN = 7;
    private static final int KINDS = 8;
    private static final String[] NAME = {"雨中追趕", "後來居上", "守住桿位", "零罰時", "全場最快", "單圈挑戰", "看天吃飯", "一定要贏"};
    /** 很難超車的賽道：往前追的題目名次放寬。 */
    private static final String TIGHT = ",hu-1986,nl-1948,sg-2008,mc-1929,";

    /** 一天的題目。 */
    public static final class Plan {
        public int day, kind, track, team, laps, start;
        /** 要跑進前幾名（最快圈與單圈挑戰是 0）。 */
        public int top;
        /** 天氣（{@link com.grid2026.race.Options#wx}）；會變天時的預報種子。 */
        public String wx = "dry";
        public double sky;

        public String name() {
            return NAME[kind];
        }

        public boolean tt() {
            return kind == LAP;
        }

        private String place() {
            return top == 1 ? "拿第 1 名" : "跑進前 " + top + " 名";
        }

        /** 要做到什麼（一句話）。 */
        public String goal() {
            switch (kind) {
                case RAIN: return "下雨，從最後一位起跑，" + place();
                case CHASE: return "從最後一位起跑，" + place();
                case HOLD: return "開比較慢的車從桿位起跑，" + place();
                case CLEAN: return place() + "，而且沒有任何罰時";
                case FAST: return "跑完比賽，而且全場最快的一圈是你跑的";
                case LAP: return "計時賽跑出銀牌以上的有效圈";
                case SKY: return "比賽中會變天，" + place();
                default: return "從第 4 位起跑，" + place();
            }
        }

        /** 比賽中提醒用的短句。 */
        public String brief() {
            return kind == CLEAN ? place() + "、不能有罰時" : kind == FAST ? "跑出全場最快圈" : kind == LAP ? "跑出銀牌以上的有效圈" : place();
        }
    }

    // ================= 題目 =================
    /** 今天（這台裝置的日期）。 */
    public static int today() {
        return (int) Js.localDay();
    }

    /** 第 block 輪的順序：0～n-1 各一次；不會和上一輪的最後一個接著重複。 */
    private static int[] order(int block, int n, int salt) {
        int[] a = shuffle(block, n, salt);
        if (a[0] == shuffle(block - 1, n, salt)[n - 1]) {
            int x = a[0];
            a[0] = a[1];
            a[1] = x;
        }
        return a;
    }

    private static int[] shuffle(int block, int n, int salt) {
        double[] r = {Rng.seed(block, salt)};
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = i;
        for (int i = n - 1; i > 0; i--) {
            int j = (int) Math.min(i, Math.floor(Rng.next(r, 0) * (i + 1))), x = a[i];
            a[i] = a[j];
            a[j] = x;
        }
        return a;
    }

    /** 第 day 天的題目。 */
    public static Plan plan(int day) {
        Plan p = new Plan();
        int n = TrackDefs.ALL.length;
        double[] r = {Rng.seed(day, 503)};
        p.day = day;
        p.kind = order(day / KINDS, KINDS, 501)[day % KINDS];
        p.track = order(day / n, n, 502)[day % n];
        // 車隊照強弱挑：要守的題目開後段的車，要贏、要快的題目開前段的車
        int lo = p.kind == HOLD ? 4 : 1, hi = p.kind == WIN ? 2 : p.kind == FAST || p.kind == LAP ? 3 : Team.ALL.length;
        int rank = lo + (int) Math.min(hi - lo, Math.floor(Rng.next(r, 0) * (hi - lo + 1)));
        for (int t = 0; t < Team.ALL.length; t++) if (Team.ALL[t].rank == rank) p.team = t;
        int slow = (rank - 1) / 2, tight = TIGHT.contains("," + TrackDefs.ALL[p.track].id + ",") ? 2 : 0;
        switch (p.kind) {
            case RAIN:
                p.wx = "rain";
                p.top = 5 + slow + tight;
                break;
            case CHASE:
                p.top = 4 + slow + tight;
                break;
            case HOLD:
                p.start = 1;
                p.top = 3;
                break;
            case CLEAN:
                p.start = 8;
                p.top = 5 + slow + tight / 2;
                break;
            case FAST:
                p.start = 8;
                break;
            case SKY:
                p.wx = "mix";
                p.start = 8;
                p.top = 5 + slow + tight / 2;
                p.sky = 1 + Math.floor(Rng.next(r, 0) * 1e6);
                break;
            case WIN:
                p.start = 4;
                p.top = 1;
                break;
            default:
                break;
        }
        // 大約 6 分鐘；會變天的要長一點，才有時間判斷要不要換胎
        p.laps = Math.max(3, (int) Math.round((p.kind == SKY ? 480 : 360) / Career.lapS(p.track)));
        return p;
    }

    // ================= 進行中 =================
    /** 正在跑的挑戰；null = 平常的比賽。開始時決定，過了半夜還是算開始的那一天。 */
    public static Plan cur;
    /** 剛完成、還沒通知（計時賽沒有結算畫面）。 */
    public static boolean fresh;

    /** 計時賽跑完一個有效圈。 */
    public static void lap(double t, TrackData track) {
        if (cur == null || !cur.tt()) return;
        double goal = target(track);
        if (!Double.isNaN(goal) && t <= goal && done(cur.day)) fresh = true;
    }

    /** 單圈挑戰的目標時間；這條賽道的基準成績還沒算過時是 NaN。 */
    public static double target(TrackData track) {
        double[] g = Medals.targets(TrackDefs.ALL[cur != null ? cur.track : plan(today()).track].id, track);
        return g == null ? Double.NaN : g[Medals.SILVER];
    }

    // ================= 紀錄 =================
    private static int last = -1, streak, best, total, week;

    public static void load() {
        last = -1;
        streak = best = total = week = 0;
        String v = Storage.get(KEY);
        if (v == null) return;
        try {
            String[] f = Str.split(v, ';');
            if (f.length < 6 || !"1".equals(f[0])) return;
            int l = Integer.parseInt(f[1]), s = Integer.parseInt(f[2]), b = Integer.parseInt(f[3]), t = Integer.parseInt(f[4]), w = Integer.parseInt(f[5]);
            if (l < 0 || s < 1 || b < s || t < b) return;
            best = b;
            total = t;
            // 裝置的日期曾經調到未來：那一筆不算，不然要等到那一天才能再累計（差一天可能只是換了時區）
            if (l > today() + 1) return;
            last = l;
            streak = s;
            week = w & 127;
        } catch (NumberFormatException e) {
            Js.warn("[daily] " + v);
        }
    }

    /** 完成第 day 天的挑戰；已經完成過（或更早的日子）不重複算，傳回 false。 */
    public static boolean done(int day) {
        load(); // 另一個分頁可能已經完成
        if (day <= last) return false;
        int gap = last < 0 ? 99 : day - last;
        streak = gap == 1 ? streak + 1 : 1;
        week = gap < 7 ? (week << gap | 1) & 127 : 1;
        last = day;
        total++;
        best = Math.max(best, streak);
        Storage.set(KEY, "1;" + last + ";" + streak + ";" + best + ";" + total + ";" + week);
        return true;
    }

    /** 連續幾天：昨天有完成就還沒斷，今天完成會接上。 */
    public static int streak() {
        return last >= today() - 1 ? streak : 0;
    }

    public static int best() {
        return best;
    }

    public static int total() {
        return total;
    }

    /** 那一天完成了沒有（只知道最後完成那天起的 7 天）。 */
    public static boolean has(int day) {
        int k = last - day;
        return last >= 0 && k >= 0 && k < 7 && (week >> k & 1) != 0;
    }
}
