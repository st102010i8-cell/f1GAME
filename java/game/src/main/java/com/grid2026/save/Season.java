package com.grid2026.save;

import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Str;

import java.util.ArrayList;
import java.util.List;

/**
 * 錦標賽（4.0.0-alpha.20）：連續跑好幾站正賽、累計積分，隨時可以離開，下次接著跑。這裡只有資料與計算，畫面在 ui/SeasonView。
 *
 * <p>存在 {@code grid26.season}（一行文字）：{@code 版本;站數;進行中;賽道,賽道…;第一站名次|第二站名次…}。
 * 一站的名次是車手編號依完賽順序用「.」連起來：電腦車手 = 車隊 × 2 + 第幾台，玩家 = {@code m} 加車隊（中途可以換車隊）。
 */
public final class Season {
    private Season() {
    }

    public static final String KEY = "grid26.season";
    /** 生涯模式的賽季（格式相同，另外存一本；4.0.0-alpha.40）。 */
    public static final String CAREER_KEY = "grid26.career.season";
    private static boolean career;
    /** 前十名的積分（2025 年起最快圈不加分）。 */
    static final int[] PTS = {25, 18, 15, 12, 10, 8, 6, 4, 2, 1};
    /** 可以選的站數與賽道（由簡單到難）。 */
    public static final int[] SIZES = {5, 10, 18};
    private static final String[][] CAL = {
            {"at-1969", "it-1922", "gb-1948", "jp-1962", "mc-1929"},
            {"at-1969", "it-1922", "bh-2002", "ca-1978", "gb-1948", "br-1940", "be-1925", "jp-1962", "sg-2008", "mc-1929"}};
    /** 生涯每一季輪流用的賽道：5 站三組、10 站兩組。 */
    private static final String[][] CAREER5 = {CAL[0], {"bh-2002", "ca-1978", "br-1940", "be-1925", "sg-2008"}, {"es-1991", "hu-1986", "us-2012", "nl-1948", "az-2016"}},
            CAREER10 = {CAL[1], {"es-1991", "gb-1948", "be-1925", "hu-1986", "jp-1962", "es-2026", "us-2012", "nl-1948", "az-2016", "sa-2021"}};

    /** 現在要不要計分（關掉時進度保留）。 */
    public static boolean on;
    /** 這一季的賽道編號；空的 = 沒有錦標賽。 */
    private static int[] tracks = new int[0];
    /** 跑完的每一站：依名次的車手編號（玩家是 100 + 車隊）。 */
    private static final List<int[]> rounds = new ArrayList<>();

    /** 積分榜的一列（車手或車隊）。 */
    public static final class Row {
        public String name;
        public int team, pts;
        /** 電腦車手的車位（車隊 × 2 + 第幾台）；玩家與車隊是 -1。 */
        public int seat = -1;
        public boolean me;
        /** 每一站的名次（1 起算，0 = 沒有出賽）；車隊的是兩台車比較好的那一台。 */
        public int[] pos;
        /** 各名次拿過幾次（同分時比冠軍數、亞軍數…）。 */
        final int[] cnt = new int[31];

        public int wins() {
            return cnt[1];
        }
    }

    // ================= 存檔 =================
    /** 換成生涯的賽季，或換回錦標賽。 */
    public static void use(boolean c) {
        if (career == c) return;
        career = c;
        load();
    }

    /** 現在用的是生涯的賽季。 */
    public static boolean isCareer() {
        return career;
    }

    public static void load() {
        clear();
        String v = Storage.get(career ? CAREER_KEY : KEY);
        if (v == null) return;
        try {
            String[] f = Str.split(v, ';');
            if (f.length < 5 || !"1".equals(f[0])) return;
            String[] ts = Str.split(f[3], ',');
            int[] t = new int[ts.length];
            for (int i = 0; i < t.length; i++) if ((t[i] = TrackDefs.indexOf(ts[i])) < 0) return;
            List<int[]> rs = new ArrayList<>();
            if (!f[4].isEmpty()) for (String r : Str.split(f[4], '|')) {
                String[] ds = Str.split(r, '.');
                int[] o = new int[ds.length];
                for (int i = 0; i < o.length; i++) {
                    boolean m = ds[i].startsWith("m");
                    int n = Integer.parseInt(m ? ds[i].substring(1) : ds[i]);
                    if (n < 0 || n >= Team.ALL.length * (m ? 1 : 2)) return;
                    o[i] = m ? 100 + n : n;
                }
                rs.add(o);
            }
            if (rs.size() > t.length) return;
            tracks = t;
            rounds.addAll(rs);
            on = "1".equals(f[2]) && !done();
        } catch (NumberFormatException e) {
            clear(); // 存檔壞掉：當作沒有錦標賽
        }
    }

    private static void clear() {
        tracks = new int[0];
        rounds.clear();
        on = false;
    }

    private static void save() {
        StringBuilder b = new StringBuilder("1;").append(tracks.length).append(';').append(on ? 1 : 0).append(';');
        for (int i = 0; i < tracks.length; i++) b.append(i > 0 ? "," : "").append(TrackDefs.ALL[tracks[i]].id);
        b.append(';');
        for (int r = 0; r < rounds.size(); r++) {
            if (r > 0) b.append('|');
            int[] o = rounds.get(r);
            for (int i = 0; i < o.length; i++) b.append(i > 0 ? "." : "").append(o[i] >= 100 ? "m" + (o[i] - 100) : String.valueOf(o[i]));
        }
        Storage.set(career ? CAREER_KEY : KEY, b.toString());
    }

    // ================= 進度 =================
    public static int size() {
        return tracks.length;
    }

    /** 跑完幾站。 */
    public static int raced() {
        return rounds.size();
    }

    public static boolean done() {
        return tracks.length > 0 && rounds.size() >= tracks.length;
    }

    /** 有跑到一半、還沒結束的。 */
    public static boolean going() {
        return rounds.size() > 0 && !done();
    }

    public static int track(int round) {
        return tracks[round];
    }

    /** 下一站的賽道編號；沒有（沒開始或已結束）= -1。 */
    public static int next() {
        return done() || tracks.length == 0 ? -1 : tracks[rounds.size()];
    }

    /** 選這條賽道開始正賽會不會計分。 */
    public static boolean counts(int track) {
        return on && track == next();
    }

    /** 開新的一季。 */
    public static void create(int n) {
        create(n >= TrackDefs.ALL.length ? null : CAL[n <= 5 ? 0 : 1]);
    }

    /** 生涯的新一季：每一季換一組賽道。 */
    public static void createCareer(int n, int year) {
        create(n >= TrackDefs.ALL.length ? null : n <= 5 ? CAREER5[(year - 1) % CAREER5.length] : CAREER10[(year - 1) % CAREER10.length]);
    }

    /** c = 賽道 id；null = 全部賽道。 */
    private static void create(String[] c) {
        clear();
        tracks = new int[c == null ? TrackDefs.ALL.length : c.length];
        for (int i = 0; i < tracks.length; i++) tracks[i] = c == null ? i : TrackDefs.indexOf(c[i]);
        on = true;
        save();
    }

    public static void setOn(boolean v) {
        on = v && next() >= 0;
        if (tracks.length > 0) save();
    }

    /** 電腦車手的編號、玩家的編號。 */
    public static int id(boolean me, int team, int k) {
        return me ? 100 + team : team * 2 + k;
    }

    /** 記下一站的名次（車手編號依完賽順序）。 */
    public static void record(int[] order) {
        if (next() < 0) return;
        rounds.add(order.clone());
        if (done()) on = false;
        save();
    }

    /** 第 r 站玩家和這個車位的車手誰在前面：1 玩家、-1 對方、0 有人沒出賽。 */
    static int versus(int r, int seat) {
        if (r < 0 || r >= rounds.size()) return 0;
        int me = -1, he = -1;
        int[] o = rounds.get(r);
        for (int i = 0; i < o.length; i++) {
            if (o[i] >= 100) me = i;
            else if (o[i] == seat) he = i;
        }
        return me < 0 || he < 0 ? 0 : me < he ? 1 : -1;
    }

    public static int points(int pos) {
        return pos >= 1 && pos <= PTS.length ? PTS[pos - 1] : 0;
    }

    // ================= 積分榜 =================
    /** 車手積分榜（玩家的名字由畫面給）。 */
    public static List<Row> drivers(String me) {
        List<Row> out = new ArrayList<>();
        Row[] by = new Row[101];
        for (int r = 0; r < rounds.size(); r++) {
            int[] o = rounds.get(r);
            for (int p = 0; p < o.length; p++) {
                boolean m = o[p] >= 100;
                int key = m ? 100 : o[p];
                Row w = by[key];
                if (w == null) {
                    w = by[key] = row(out);
                    w.me = m;
                    w.name = m ? me : career ? Career.seatName(key) : Team.ALL[key / 2].drivers[key % 2];
                    w.seat = m ? -1 : key;
                }
                w.team = m ? o[p] - 100 : key / 2;
                add(w, r, p + 1);
            }
        }
        sort(out);
        return out;
    }

    /** 車隊積分榜（兩台車加總）。 */
    public static List<Row> teams() {
        List<Row> out = new ArrayList<>();
        Row[] by = new Row[Team.ALL.length];
        for (int r = 0; r < rounds.size(); r++) {
            int[] o = rounds.get(r);
            for (int p = 0; p < o.length; p++) {
                boolean m = o[p] >= 100;
                int t = m ? o[p] - 100 : o[p] / 2;
                Row w = by[t];
                if (w == null) {
                    w = by[t] = row(out);
                    w.team = t;
                    w.name = Team.ALL[t].name;
                }
                w.me = w.me || m;
                add(w, r, p + 1);
            }
        }
        sort(out);
        return out;
    }

    private static Row row(List<Row> out) {
        Row w = new Row();
        w.pos = new int[tracks.length];
        out.add(w);
        return w;
    }

    private static void add(Row w, int round, int pos) {
        w.pts += points(pos);
        w.cnt[Math.min(30, pos)]++;
        if (w.pos[round] == 0 || pos < w.pos[round]) w.pos[round] = pos;
    }

    private static void sort(List<Row> l) {
        l.sort((a, b) -> {
            if (a.pts != b.pts) return b.pts - a.pts;
            for (int i = 1; i < a.cnt.length; i++) if (a.cnt[i] != b.cnt[i]) return b.cnt[i] - a.cnt[i];
            return 0;
        });
    }
}
