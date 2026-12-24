package com.grid2026.save;

import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.util.Str;

import java.util.ArrayList;
import java.util.List;

/**
 * 生涯模式（4.0.0-alpha.40）：從後段車隊開始，一季一季跑；獎金拿來升級賽車，聲望夠了，季末會有更好的車隊來找你。
 * 這裡只有資料與計算，畫面在 ui/CareerView。賽季的名次與積分用 {@link Season} 的另一本存檔（{@link Season#CAREER_KEY}），不影響錦標賽。
 *
 * <p>存在 {@code grid26.career}（一行文字）：{@code 版本;第幾季;車隊;資金;聲望;升級.升級…;以前的賽季}，以前的賽季是 {@code 車隊.名次.積分.勝場|…}。
 */
public final class Career {
    private Career() {
    }

    public static final String KEY = "grid26.career";

    // ---- 升級項目 ----
    public static final int POWER = 0, GRIP = 1, ERS = 2, TYRE = 3;
    public static final String[] UP_NAME = {"引擎", "空力", "電能回收", "輪胎保養"};
    public static final String[] UP_NOTE = {"每級動力 +0.6%", "每級抓地力 +0.5%", "每級回收 +6%", "每級磨耗 −6%"};
    public static final int MAX = 5;
    /** 升到第 1～5 級的費用（萬）。 */
    private static final int[] COST = {60, 100, 150, 210, 280};
    /** 第 1～12 名的獎金（萬），乘上對手強度的倍率。 */
    private static final int[] PRIZE = {100, 85, 75, 66, 58, 50, 43, 37, 31, 26, 22, 18};
    private static final double[] DIFF_K = {0.7, 0.8, 0.9, 1, 1.1, 1.2, 1.3};
    private static final int START_MONEY = 60, GOAL_MONEY = 30;
    /** 依車隊名次（1～6）：車隊要求的名次、願意簽你的聲望。 */
    private static final int[] GOAL = {2, 3, 5, 6, 8, 9}, NEED = {90, 65, 45, 28, 10, 0};
    /** 電腦車每一季進步多少、最多多少；隊友也用得到你的升級。 */
    private static final double RIVAL = 0.003, RIVAL_MAX = 0.012, MATE = 0.0015;

    /** 一季的成績。 */
    public static final class Past {
        public int team, pos, pts, wins;
    }

    /** 第幾季（0 = 還沒有生涯）。 */
    public static int year;
    public static int team, money, rep;
    public static final int[] up = new int[4];
    public static final List<Past> past = new ArrayList<>();
    /** 正在跑生涯的比賽：玩家的車用升級過的性能。 */
    public static boolean racing;
    /** 剛跑完那一站的收入（結算後顯示一次）；沒有是 null。 */
    public static String gain;

    // ================= 存檔 =================
    public static void load() {
        clear();
        String v = Storage.get(KEY);
        if (v == null) return;
        try {
            String[] f = Str.split(v, ';');
            if (f.length < 7 || !"1".equals(f[0])) return;
            int y = Integer.parseInt(f[1]), t = Integer.parseInt(f[2]), m = Integer.parseInt(f[3]), r = Integer.parseInt(f[4]);
            String[] us = Str.split(f[5], '.');
            if (y < 1 || t < 0 || t >= Team.ALL.length || m < 0 || r < 0 || us.length != up.length) return;
            int[] u = new int[up.length];
            for (int i = 0; i < u.length; i++) {
                u[i] = Integer.parseInt(us[i]);
                if (u[i] < 0 || u[i] > MAX) return;
            }
            List<Past> ps = new ArrayList<>();
            if (!f[6].isEmpty()) for (String s : Str.split(f[6], '|')) {
                String[] q = Str.split(s, '.');
                if (q.length != 4) return;
                Past p = new Past();
                p.team = Integer.parseInt(q[0]);
                p.pos = Integer.parseInt(q[1]);
                p.pts = Integer.parseInt(q[2]);
                p.wins = Integer.parseInt(q[3]);
                if (p.team < 0 || p.team >= Team.ALL.length) return;
                ps.add(p);
            }
            year = y;
            team = t;
            money = m;
            rep = r;
            System.arraycopy(u, 0, up, 0, u.length);
            past.addAll(ps);
        } catch (NumberFormatException e) {
            clear(); // 存檔壞掉：當作沒有生涯
        }
    }

    private static void clear() {
        year = team = money = rep = 0;
        for (int i = 0; i < up.length; i++) up[i] = 0;
        past.clear();
        gain = null;
    }

    private static void save() {
        StringBuilder b = new StringBuilder("1;").append(year).append(';').append(team).append(';').append(money).append(';').append(rep).append(';');
        for (int i = 0; i < up.length; i++) b.append(i > 0 ? "." : "").append(up[i]);
        b.append(';');
        for (int i = 0; i < past.size(); i++) {
            Past p = past.get(i);
            b.append(i > 0 ? "|" : "").append(p.team).append('.').append(p.pos).append('.').append(p.pts).append('.').append(p.wins);
        }
        Storage.set(KEY, b.toString());
    }

    // ================= 流程（賽季都用生涯那一本，呼叫前要先 Season.use(true)） =================
    public static boolean exists() {
        return year > 0;
    }

    /** 放棄生涯。 */
    public static void quit() {
        clear();
        Storage.remove(KEY);
        Storage.remove(Season.CAREER_KEY);
        Season.load();
    }

    /** 願意簽你的車隊（編號，好的在前）：第一季是最後兩隊；之後看聲望，原本的車隊一定願意。 */
    public static List<Integer> offers() {
        List<Integer> out = new ArrayList<>();
        for (int r = 1; r <= Team.ALL.length; r++)
            for (int t = 0; t < Team.ALL.length; t++)
                if (Team.ALL[t].rank == r && (exists() ? t == team || rep >= NEED[r - 1] : r >= 5)) out.add(t);
        return out;
    }

    /** 下一支還不願意簽你、但比目前能選的都好的車隊（{@link Team#ALL} 的位置）；每一支都願意了是 -1。 */
    public static int nextOffer() {
        for (int r = NEED.length; r >= 1; r--)
            for (int t = 0; t < Team.ALL.length; t++)
                if (Team.ALL[t].rank == r && r < Team.ALL[team].rank && rep < NEED[r - 1]) return t;
        return -1;
    }

    /** 那支車隊還要多少聲望才願意簽你。 */
    public static int repShort(int t) {
        return Math.max(0, NEED[Team.ALL[t].rank - 1] - rep);
    }

    /** 簽約，開始新的一季；換車隊時每項升級少一級（新車隊要重新適應）。 */
    public static void sign(int t, int races) {
        if (!exists()) money = START_MONEY;
        else {
            Past p = new Past();
            p.team = team;
            List<Season.Row> d = Season.drivers("");
            for (int i = 0; i < d.size(); i++)
                if (d.get(i).me) {
                    p.pos = i + 1;
                    p.pts = d.get(i).pts;
                    p.wins = d.get(i).wins();
                }
            past.add(p);
            if (t != team) for (int i = 0; i < up.length; i++) up[i] = Math.max(0, up[i] - 1);
        }
        year++;
        team = t;
        gain = null;
        save();
        Season.createCareer(races, year);
    }

    /** 跑完一站：獎金、車隊目標、聲望。 */
    public static void raced(int pos) {
        double k = 1;
        for (int i = 0; i < Options.DIFFS.length; i++) if (Options.DIFFS[i] == Options.diff) k = DIFF_K[i];
        boolean ok = pos <= goal(team);
        int prize = (int) Math.round(PRIZE[Math.max(1, Math.min(PRIZE.length, pos)) - 1] * k), bonus = ok ? GOAL_MONEY : 0;
        // 聲望：比車隊要求好多少；上頒獎台再加。站數少的賽季每站加得多，一季下來差不多
        int d = Math.max(-2, Math.min(6, goal(team) - pos + (ok ? 1 : 0))) + (pos <= 3 ? 3 : 0);
        d = (int) Math.round(d * 10.0 / Math.max(5, Season.size()));
        int was = rep;
        rep = Math.max(0, rep + d);
        money += prize + bonus;
        d = rep - was;
        gain = "第 " + pos + " 名：獎金 +" + prize + " 萬" + (ok ? "，達成車隊目標 +" + bonus + " 萬" : "，沒有達成車隊目標（第 " + goal(team) + " 名）") + (d == 0 ? "" : "，聲望 " + (d > 0 ? "+" : "") + d);
        save();
    }

    /** 車隊要求的名次。 */
    public static int goal(int t) {
        return GOAL[Team.ALL[t].rank - 1];
    }

    // ================= 升級 =================
    /** 下一級的費用；滿級 = -1。 */
    public static int cost(int k) {
        return up[k] >= MAX ? -1 : COST[up[k]];
    }

    public static boolean buy(int k) {
        int c = cost(k);
        if (c < 0 || c > money) return false;
        money -= c;
        up[k]++;
        save();
        return true;
    }

    // ---- 給比賽用的倍率（不在生涯的比賽中都是 1、0） ----
    public static double power() {
        return racing ? 1 + 0.006 * up[POWER] : 1;
    }

    public static double grip() {
        return racing ? 1 + 0.005 * up[GRIP] : 1;
    }

    public static double charge() {
        return racing ? 1 + 0.06 * up[ERS] : 1;
    }

    public static double wear() {
        return racing ? 1 - 0.06 * up[TYRE] : 1;
    }

    /** 電腦車的速度加多少：對手每一季進步一點，隊友的車也有你的升級。 */
    public static double pace(int t) {
        return !racing ? 0 : Math.min(RIVAL_MAX, RIVAL * (year - 1)) + (t == team ? MATE * (up[POWER] + up[GRIP]) : 0);
    }
}
