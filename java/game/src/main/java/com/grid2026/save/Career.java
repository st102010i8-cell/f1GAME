package com.grid2026.save;

import com.grid2026.bridge.Storage;
import com.grid2026.car.Phy;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.tyre.Tyres;
import com.grid2026.util.Rng;
import com.grid2026.util.Str;

import java.util.ArrayList;
import java.util.List;

/**
 * 生涯模式（4.0.0-alpha.40）：選一支車隊，一季一季跑；獎金拿來升級賽車，聲望夠了，季末會有更好的車隊來找你。
 * 這裡只有資料與計算，畫面在 ui/CareerView。賽季的名次與積分用 {@link Season} 的另一本存檔（{@link Season#CAREER_KEY}），不影響錦標賽。
 *
 * <p>存在 {@code grid26.career}（一行文字）：{@code 版本;第幾季;車隊;資金;聲望;升級.升級…;以前的賽季;進行中的升級還要幾站}（alpha.78 起），以前的賽季是 {@code 車隊.名次.積分.勝場|…}。
 * 後面再接 {@code ;亂數;各車位的車手;上一季各車位的車手;勁敵;以前的勁敵}（車手用「.」、以前的勁敵是 {@code 車手.勝.敗|…}）。後面的段落沒有也能讀。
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
    private static final int GOAL_MONEY = 30;
    /** 依車隊名次（1～6）：車隊要求的名次、願意簽你的聲望。 */
    private static final int[] GOAL = {2, 3, 5, 6, 8, 9}, NEED = {90, 65, 45, 28, 10, 0};
    /**
     * 依車隊名次（1～6，4.0.0-alpha.78）：弱隊資源多、強隊升級難。起始資金（萬）、獎金倍率、升級要跑完幾站才完成（0 = 馬上）、失敗機率（%）；
     * 失敗退回一半的錢。
     */
    private static final int[] START_MONEY = {40, 50, 60, 70, 85, 100}, WAIT = {2, 2, 1, 1, 0, 0}, FAIL = {25, 20, 15, 10, 0, 0};
    private static final double[] FUND = {0.8, 0.9, 1, 1.15, 1.3, 1.5};
    /** 電腦車每一季進步多少、最多多少；隊友也用得到你的升級。 */
    private static final double RIVAL = 0.003, RIVAL_MAX = 0.012, MATE = 0.0015;

    /** 一季的成績。 */
    public static final class Past {
        public int team, pos, pts, wins;
        /** 那一季的勁敵（車手編號，-1 = 沒有）與對戰的勝敗。 */
        public int rival = -1, won, lost;
    }

    /** 第幾季（0 = 還沒有生涯）。 */
    public static int year;
    public static int team, money, rep;
    public static final int[] up = new int[4];
    /** 進行中的升級還要跑幾站（0 = 沒有）。 */
    public static final int[] wait = new int[4];
    /** 這段生涯的亂數種子：每一季開始時換一個，決定每一站規定進站幾次（{@link #stops}）。以前的存檔沒有，是 0。 */
    private static int luck;
    /** 這一季、上一季每個車位（車隊 × 2 + 第幾台）是哪位車手；null = 車手轉隊之前的存檔，照原本的名單，下一次簽約才開始轉隊。 */
    private static int[] seats, prev;
    /** 這一季的勁敵（車手編號，-1 = 還沒決定）。 */
    private static int rival = -1;
    /** 剛跑完那一站有沒有升級完成：1 成功、-1 失敗、0 沒有。 */
    public static int built;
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
            int[] ws = new int[up.length];
            if (f.length > 7 && !f[7].isEmpty()) {
                String[] w = Str.split(f[7], '.');
                for (int i = 0; i < ws.length && i < w.length; i++) ws[i] = Math.max(0, Math.min(9, Integer.parseInt(w[i])));
            }
            int lk = f.length > 8 && !f[8].isEmpty() ? Integer.parseInt(f[8]) : 0;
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
            if (f.length > 12 && !f[12].isEmpty()) {
                String[] h = Str.split(f[12], '|');
                for (int i = 0; i < h.length && i < ps.size(); i++) {
                    String[] q = Str.split(h[i], '.');
                    int d = Integer.parseInt(q[0]);
                    if (q.length != 3 || d < 0 || d >= DRIVERS) continue;
                    ps.get(i).rival = d;
                    ps.get(i).won = Integer.parseInt(q[1]);
                    ps.get(i).lost = Integer.parseInt(q[2]);
                }
            }
            int[] st = f.length > 9 ? list(f[9]) : null, pv = f.length > 10 ? list(f[10]) : null;
            int rv = f.length > 11 && !f[11].isEmpty() ? Integer.parseInt(f[11]) : -1;
            year = y;
            luck = lk;
            seats = st;
            prev = pv;
            rival = rv < DRIVERS ? rv : -1;
            team = t;
            money = m;
            rep = r;
            System.arraycopy(u, 0, up, 0, u.length);
            System.arraycopy(ws, 0, wait, 0, ws.length);
            past.addAll(ps);
        } catch (NumberFormatException e) {
            clear(); // 存檔壞掉：當作沒有生涯
        }
    }

    private static void clear() {
        year = team = money = rep = luck = 0;
        for (int i = 0; i < up.length; i++) up[i] = wait[i] = 0;
        seats = prev = null;
        rival = -1;
        built = 0;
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
        b.append(';');
        for (int i = 0; i < wait.length; i++) b.append(i > 0 ? "." : "").append(wait[i]);
        b.append(';').append(luck).append(';').append(text(seats)).append(';').append(text(prev)).append(';').append(rival).append(';');
        for (int i = 0; i < past.size(); i++) b.append(i > 0 ? "|" : "").append(past.get(i).rival).append('.').append(past.get(i).won).append('.').append(past.get(i).lost);
        Storage.set(KEY, b.toString());
    }

    /** 車位名單：每位車手剛好一次才算數，不是的話當作沒有。 */
    private static int[] list(String s) {
        String[] q = Str.split(s, '.');
        if (q.length != DRIVERS) return null;
        int[] o = new int[DRIVERS];
        boolean[] has = new boolean[DRIVERS];
        for (int i = 0; i < o.length; i++) {
            o[i] = Integer.parseInt(q[i]);
            if (o[i] < 0 || o[i] >= DRIVERS || has[o[i]]) return null;
            has[o[i]] = true;
        }
        return o;
    }

    private static String text(int[] a) {
        StringBuilder b = new StringBuilder();
        if (a != null) for (int i = 0; i < a.length; i++) b.append(i > 0 ? "." : "").append(a[i]);
        return b.toString();
    }

    // ================= 比賽長度（4.0.0-alpha.75） =================
    /** 一場大約幾分鐘；圈數依賽道換算，所以每一站的比賽時間差不多。 */
    public static final int[] MINUTES = {8, 12, 16};
    /** 標準難度的電腦車在每條賽道跑一圈幾秒（{@link com.grid2026.track.TrackDefs#ALL} 的順序）。 */
    private static final double[] LAP_S = {57.5, 70.3, 87.8, 94.8, 81.7, 77.6, 94.7, 75.5, 103.9, 113.5, 84.7, 79.0, 97.4, 102.7, 103.0, 101.1, 96.8, 76.5};
    /** 生涯的輪胎磨得比較快（12 分鐘的比賽 {@link #WEAR} 倍，比賽越短越快），選哪種胎、哪一圈進站才有差別。 */
    private static final double WEAR = 2.2;
    /** 12 分鐘的比賽裡，C4、C3、C2 大約幾分鐘後明顯衰退（沒有升級時）。 */
    private static final double[] LIFE_MIN = {3.6, 8.5, 19.8};
    /** 雨胎在濕路面上：路面 1、2 時一圈比乾路面多花幾倍時間；磨耗 1 倍時大約幾分鐘後明顯衰退（4.0.0-alpha.96）。 */
    private static final double[] WET_LAP = {1, 1.04, 1.07};
    private static final double WET_LIFE = 10;

    /** 這條賽道上，軟（0）、中（1）、硬胎（2）大約跑幾圈後明顯衰退。 */
    public static int tyreLaps(int comp, int track) {
        int hd = Tyres.hard(track), wet = Options.wxLevel();
        if (wet > 0) return Math.max(1, (int) Math.round(WET_LIFE / Phy.wear(comp, hd, wet) * minutes() / 12 / STOP_WEAR[stops(Season.raced())] / (1 - 0.06 * up[TYRE]) * 60 / (LAP_S[track] * WET_LAP[wet])));
        return Math.max(1, (int) Math.round(LIFE_MIN[comp] * Phy.TY_WEAR[comp] / Phy.compWear(comp, Tyres.hard(track)) * minutes() / 12 / STOP_WEAR[stops(Season.raced())] / (1 - 0.06 * up[TYRE]) * 60 / LAP_S[track]));
    }

    /** 進站大約多花的時間（秒）。 */
    private static final double PIT_S = 30;
    private static final String LEN_KEY = "grid26.career.len";

    /** 目前選的比賽長度（分鐘），預設 12。 */
    public static int minutes() {
        String v = Storage.get(LEN_KEY);
        for (int m : MINUTES) if (String.valueOf(m).equals(v)) return m;
        return 12;
    }

    public static void minutes(int m) {
        Storage.set(LEN_KEY, String.valueOf(m));
    }

    /** 標準難度的電腦車在這條賽道的乾路面跑一圈幾秒。 */
    public static double lapS(int track) {
        return LAP_S[Math.max(0, Math.min(LAP_S.length - 1, track))];
    }

    /** 這條賽道要跑幾圈。 */
    public static int laps(int track) {
        return Math.max(4, (int) Math.round((minutes() * 60 - PIT_S * stops(Season.raced())) / (LAP_S[track] * WET_LAP[Options.mix() ? 1 : Options.wxLevel()])));
    }

    // ================= 規定的進站次數（4.0.0-alpha.87） =================
    /** 規定進站 0、1、2 次的那幾站，輪胎磨耗的倍率：不用進站的磨得慢（中性胎或硬胎能跑完），兩次的磨得快。 */
    private static final double[] STOP_WEAR = {0.8, 1, 1.6};

    /** 這一季第 i 站（0 起算）規定進站幾次：0、1 或 2。賽季開始就決定；三種次數輪流排進去再打亂，每一季都會遇到。 */
    public static int stops(int i) {
        int n = Season.size();
        if (i < 0 || i >= n) return 0;
        if (plan == null || plan.length != n || planLuck != luck || planYear != year) plan = plan(n);
        return plan[i];
    }

    /** 排好的這一季（4.0.0-alpha.120）：同一季只算一次；換季、換生涯（賽季編號、亂數或站數不同）才重排。 */
    private static int[] plan;
    private static int planLuck, planYear;

    private static int[] plan(int n) {
        planLuck = luck;
        planYear = year;
        int[] a = new int[n];
        rnd[0] = Rng.seed(luck + year * 7919.0, 41);
        int first = (int) Math.floor(Rng.next(rnd, 0) * 3);
        for (int k = 0; k < n; k++) a[k] = (first + k) % 3;
        for (int k = n - 1; k > 0; k--) {
            int j = (int) Math.min(k, Math.floor(Rng.next(rnd, 0) * (k + 1)));
            int x = a[k];
            a[k] = a[j];
            a[j] = x;
        }
        return a;
    }

    /** 進站次數的說明：「不用進站」或「進站 N 次」。 */
    public static String stopText(int i) {
        int s = stops(i);
        return s == 0 ? "不用進站" : "進站 " + s + " 次";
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

    /** 全部車隊（編號，好的在前）。 */
    public static List<Integer> teams() {
        List<Integer> out = new ArrayList<>();
        for (int r = 1; r <= Team.ALL.length; r++)
            for (int t = 0; t < Team.ALL.length; t++) if (Team.ALL[t].rank == r) out.add(t);
        return out;
    }

    /** 剛跑完的這一季拿到車手總冠軍：季末每一支車隊都願意簽（4.0.0-alpha.91）。 */
    public static boolean champion() {
        if (!exists() || !Season.done()) return false;
        List<Season.Row> d = Season.drivers("");
        return !d.isEmpty() && d.get(0).me;
    }

    /** 這支車隊願不願意簽你：開始生涯時每一隊都可以選；之後看聲望，原本的車隊一定願意，世界冠軍每一隊都願意。 */
    public static boolean offered(int t) {
        return !exists() || t == team || repShort(t) == 0 || champion();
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
        int off = 0;
        if (!exists()) {
            money = START_MONEY[Team.ALL[t].rank - 1];
            seats = base();
        } else {
            off = offset();
            Past p = new Past();
            p.team = team;
            if (rival >= 0) {
                int[] w = duel();
                p.rival = rival;
                p.won = w[0];
                p.lost = w[1];
            }
            List<Season.Row> d = Season.drivers("");
            for (int i = 0; i < d.size(); i++)
                if (d.get(i).me) {
                    p.pos = i + 1;
                    p.pts = d.get(i).pts;
                    p.wins = d.get(i).wins();
                }
            past.add(p);
            int[] now = market();
            prev = seats == null ? base() : seats;
            seats = now;
            if (t != team) for (int i = 0; i < up.length; i++) {
                if (wait[i] > 0) { // 還沒完成的升級取消，全額退回
                    money += COST[up[i]];
                    wait[i] = 0;
                }
                up[i] = Math.max(0, up[i] - 1);
            }
        }
        year++;
        team = t;
        luck = 1 + (int) (Math.random() * 999999);
        gain = null;
        built = 0;
        rival = pick(off);
        save();
        Season.createCareer(races, year);
    }

    /** 跑完一站：獎金、車隊目標、聲望。pos 小於 1 = 成績裡沒有玩家：沒有獎金、聲望不變，升級照樣往前一站。 */
    public static void raced(int pos) {
        if (pos < 1) {
            gain = "這一站沒有你的成績，沒有獎金" + build();
            save();
            return;
        }
        double k = 1;
        for (int i = 0; i < Options.DIFFS.length; i++) if (Options.DIFFS[i] == Options.diff) k = DIFF_K[i];
        boolean ok = pos <= goal(team);
        int prize = (int) Math.round(PRIZE[Math.max(1, Math.min(PRIZE.length, pos)) - 1] * k * fund(team)), bonus = ok ? (int) Math.round(GOAL_MONEY * fund(team)) : 0;
        // 聲望：比車隊要求好多少；上頒獎台再加。站數少的賽季每站加得多，一季下來差不多
        int d = Math.max(-2, Math.min(6, goal(team) - pos + (ok ? 1 : 0))) + (pos <= 3 ? 3 : 0);
        d = (int) Math.round(d * 10.0 / Math.max(5, Season.size()));
        int was = rep;
        rep = Math.max(0, rep + d);
        money += prize + bonus;
        d = rep - was;
        String vs = "";
        int b = beat(Season.raced() - 1);
        if (b != 0) {
            int add = b > 0 ? duelRep() : 0;
            vs = b > 0 ? "。贏過勁敵 " + name(rival) + "，聲望再 +" + add : "。這一站輸給勁敵 " + name(rival);
            int[] w = duel();
            if (Season.done()) {
                vs += "；整季對戰 " + w[0] + " 勝 " + w[1] + " 敗";
                if (w[0] > w[1]) {
                    add += DUEL_SEASON;
                    vs += "，贏下對決再 +" + DUEL_SEASON;
                }
            }
            rep += add;
        }
        gain = "第 " + pos + " 名：獎金 +" + prize + " 萬" + (ok ? "，達成車隊目標 +" + bonus + " 萬" : "，沒有達成車隊目標（第 " + goal(team) + " 名）") + (d == 0 ? "" : "，聲望 " + (d > 0 ? "+" : "") + d) + vs + build();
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
        if (wait[k] > 0) return false;
        money -= c;
        wait[k] = waits(team);
        if (wait[k] == 0) up[k]++; // 弱隊：馬上完成，不會失敗
        save();
        return true;
    }

    /** 這支車隊的獎金倍率。 */
    public static double fund(int t) {
        return FUND[Team.ALL[t].rank - 1];
    }

    /** 這支車隊升級要跑完幾站才完成（0 = 馬上）。 */
    public static int waits(int t) {
        return WAIT[Team.ALL[t].rank - 1];
    }

    /** 這支車隊升級失敗的機率（%）。 */
    public static int fails(int t) {
        return FAIL[Team.ALL[t].rank - 1];
    }

    /** 跑完一站：進行中的升級往前一站，完成的決定成功或失敗（失敗退回一半）。傳回接在收入後面的文字。 */
    private static String build() {
        StringBuilder b = new StringBuilder();
        built = 0;
        for (int i = 0; i < wait.length; i++) {
            if (wait[i] <= 0 || --wait[i] > 0) continue;
            rnd[0] = Rng.seed(year * 1000 + money, 7000 + i * 10 + up[i]);
            if (Rng.next(rnd, 0) * 100 < fails(team)) {
                int back = COST[up[i]] / 2;
                money += back;
                b.append("。").append(UP_NAME[i]).append("升級失敗，退回 ").append(back).append(" 萬");
                if (built == 0) built = -1;
            } else {
                up[i]++;
                b.append("。").append(UP_NAME[i]).append("升級完成，現在 ").append(up[i]).append(" 級");
                built = 1;
            }
        }
        return b.toString();
    }

    private static final double[] rnd = new double[1];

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
        return racing ? WEAR * STOP_WEAR[stops(Season.raced())] * 12 / minutes() * (1 - 0.06 * up[TYRE]) : 1;
    }

    /** 電腦車的速度加多少：對手每一季進步一點，隊友的車也有你的升級，再看開這台車的是誰。 */
    public static double pace(int t, int k) {
        return racing ? extra(t, k) : 0;
    }

    private static double extra(int t, int k) {
        return grow() + (t == team ? MATE * (up[POWER] + up[GRIP]) : 0) + (seats == null ? 0 : SKILL[seats[t * 2 + k]] + form(seats[t * 2 + k]) - (SKILL[t * 2] + SKILL[t * 2 + 1]) / 2);
    }

    private static double grow() {
        return Math.min(RIVAL_MAX, RIVAL * (year - 1));
    }

    // ================= 車手轉隊 =================
    /** 電腦車手的人數；編號 = 原本的車隊 × 2 + 第幾台。 */
    public static final int DRIVERS = Team.ALL.length * 2;
    /** 每位車手的實力（加在車隊的速度上）：同隊兩人的平均已經算在車隊裡，所以照原本的名單時每隊平均不變，換了人才變強或變弱。 */
    private static final double[] SKILL = {0.0075, 0.003, 0.006, 0.0015, 0.0045, -0.0015, 0.0045, -0.003, 0, -0.006, 0.003, -0.003};
    /** 每一季的狀態好壞，最多差這麼多。 */
    private static final double FORM = 0.002;
    /** 每次季末最多幾對車手互換。 */
    private static final int SWAPS = 3;

    private static int[] base() {
        int[] a = new int[DRIVERS];
        for (int i = 0; i < a.length; i++) a[i] = i;
        return a;
    }

    private static double form(int d) {
        rnd[0] = Rng.seed(luck + year * 7919.0, 200 + d);
        return (Rng.next(rnd, 0) * 2 - 1) * FORM;
    }

    /** 現在開車隊 t 第 k 台車的是哪位車手；不在生涯的比賽裡就是原本的。 */
    public static int driver(int t, int k) {
        return racing && seats != null ? seats[t * 2 + k] : t * 2 + k;
    }

    /** 生涯這一季坐在這個車位的車手名字。 */
    static String seatName(int seat) {
        return name(seats == null ? seat : seats[seat]);
    }

    public static String name(int d) {
        return Team.ALL[d / 2].drivers[d % 2];
    }

    /** 下一季的車位名單：實力好的往強隊走，偶爾例外。同一季算幾次都一樣，所以簽約前就看得到。 */
    private static int[] market() {
        int[] a = seats == null ? base() : seats.clone();
        boolean[] moved = new boolean[DRIVERS];
        double[] r = {Rng.seed(luck + year * 7919.0, 97)};
        for (int i = 0, n = 0; i < 80 && n < SWAPS; i++) {
            int x = (int) Math.min(DRIVERS - 1, Math.floor(Rng.next(r, 0) * DRIVERS)), y = (int) Math.min(DRIVERS - 1, Math.floor(Rng.next(r, 0) * DRIVERS));
            double luckK = Rng.next(r, 0);
            int gap = Team.ALL[y / 2].rank - Team.ALL[x / 2].rank; // 大於 0：x 是比較強的車隊
            if (gap < 1 || gap > 3 || moved[x] || moved[y]) continue;
            if (SKILL[a[y]] + form(a[y]) <= SKILL[a[x]] + form(a[x]) && luckK > 0.3) continue;
            int d = a[x];
            a[x] = a[y];
            a[y] = d;
            moved[x] = moved[y] = true;
            n++;
        }
        return a;
    }

    /** 下一季車隊 t 的兩位車手；你簽了這一隊（me）就只剩第二位。 */
    public static String line(int t, boolean me) {
        int[] a = exists() ? market() : base();
        return me ? "隊友：" + name(a[t * 2 + 1]) : "車手：" + name(a[t * 2]) + "、" + name(a[t * 2 + 1]);
    }

    /** 車手轉隊的消息，一行一位。next = 季末看下一季的（to = 打算簽的車隊，-1 = 還沒選）；不是的話是這一季開始時的。 */
    public static List<String> news(boolean next, int to) {
        List<String> out = new ArrayList<>();
        int[] a = next ? seats == null ? base() : seats : prev, b = next ? market() : seats;
        if (a == null || b == null || !next && past.isEmpty()) return out;
        int was = next ? team : past.get(past.size() - 1).team, now = next ? to : team;
        for (int d = 0; d < DRIVERS; d++) {
            int x = at(a, d, was), y = at(b, d, now);
            if (x == y || next && to < 0 && x < 0 && y == was) continue; // 還沒選車隊：你空出來的位子不算消息
            out.add(name(d) + "：" + (x < 0 ? "沒有車隊" : Team.ALL[x].name) + " → " + (y < 0 ? "沒有車隊" : Team.ALL[y].name));
        }
        return out;
    }

    /** 車手 d 在哪一隊；位子被玩家坐走是 -1。 */
    private static int at(int[] a, int d, int mine) {
        for (int i = 0; i < a.length; i++) if (a[i] == d) return i == mine * 2 ? -1 : i / 2;
        return -1;
    }

    // ================= 勁敵 =================
    /** 整季對戰贏的場數比較多時，季末多拿的聲望。 */
    public static final int DUEL_SEASON = 6;

    /** 贏過勁敵一站多拿的聲望：站數少的賽季每站加得多。 */
    public static int duelRep() {
        return (int) Math.max(1, Math.round(20.0 / Math.max(5, Season.size())));
    }

    /** 這一季的勁敵（車手編號）；沒有 = -1。 */
    public static int rival() {
        return rival;
    }

    /** 勁敵的車位；沒有 = -1。 */
    public static int rivalSeat() {
        if (rival >= 0) for (int i = 0; i < DRIVERS; i++) if ((seats == null ? i : seats[i]) == rival && i != team * 2) return i;
        return -1;
    }

    /** 這場生涯比賽裡，車隊 t 第 k 台車是不是勁敵。 */
    public static boolean isRival(int t, int k) {
        return racing && t * 2 + k == rivalSeat();
    }

    /** 第 r 站（0 起算）：1 贏過勁敵、-1 輸、0 沒有比到。 */
    public static int beat(int r) {
        return rivalSeat() < 0 ? 0 : Season.versus(r, rivalSeat());
    }

    /** 這一季和勁敵的 {勝, 敗}。 */
    public static int[] duel() {
        int[] w = new int[2];
        for (int r = 0; r < Season.raced(); r++) {
            int b = beat(r);
            if (b != 0) w[b > 0 ? 0 : 1]++;
        }
        return w;
    }

    /** 進行中的舊存檔還沒有勁敵：現在選一位，這一季已經跑過的站也算進對戰成績。 */
    public static void ready() {
        if (!exists() || Season.done() || rivalSeat() >= 0) return;
        rival = pick(offset());
        save();
    }

    private static double speed(int seat) {
        return Team.ALL[seat / 2].pace + extra(seat / 2, seat % 2);
    }

    /** 只看車，玩家應該排第幾。 */
    private static int expect() {
        int n = 1;
        for (int i = 0; i < DRIVERS; i++) if (i != team * 2 && speed(i) > Team.ALL[team].pace + grow()) n++;
        return n;
    }

    /** 這一季的積分排名比「只看車」好多少（負的 = 比較好）；還沒跑過是 0。 */
    private static int offset() {
        List<Season.Row> d = Season.drivers("");
        for (int i = 0; i < d.size(); i++) if (d.get(i).me) return i + 1 - expect();
        return 0;
    }

    /** 選一位實力最接近的車手：照這一季的車與人排出速度，找離玩家預估名次最近的；不選隊友，也不連續兩季同一位。 */
    private static int pick(int off) {
        int last = past.isEmpty() ? -1 : past.get(past.size() - 1).rival, best = -1;
        int want = Math.max(1, Math.min(DRIVERS, expect() + off)), gap = 99;
        for (int i = 0; i < DRIVERS; i++) {
            int d = seats == null ? i : seats[i];
            if (i / 2 == team || d == last) continue;
            int pos = 1;
            for (int j = 0; j < DRIVERS; j++) if (j != team * 2 && speed(j) > speed(i)) pos++;
            int g = Math.abs(pos - want) * 2 + (pos > want ? 1 : 0); // 一樣近：選比較快的
            if (g < gap) {
                gap = g;
                best = d;
            }
        }
        return best;
    }
}
