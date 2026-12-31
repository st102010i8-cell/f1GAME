package com.grid2026.save;

import com.grid2026.bridge.Storage;
import com.grid2026.car.Team;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Str;

import java.util.ArrayList;
import java.util.List;

/**
 * 成就：清單、解鎖紀錄，與能從現有存檔（計時賽、錦標賽、生涯）算出來的那些。比賽當場才知道的條件在 {@code ui.AwardView}。
 *
 * <p>存在 {@code grid26.ach}：已解鎖的代號用「,」連起來。解鎖過就一直保留，之後換車手名稱、放棄生涯都不會不見。
 */
public final class Awards {
    private Awards() {
    }

    public static final String KEY = "grid26.ach";

    /** 一個成就：代號（存檔用，不可改）、分類、名稱、怎麼拿到。 */
    public static final class Item {
        public final String id, group, name, how;

        Item(String id, String group, String name, String how) {
            this.id = id;
            this.group = group;
            this.name = name;
            this.how = how;
        }
    }

    private static final String A = "入門", B = "比賽技巧", C = "計時賽", D = "錦標賽與生涯";
    public static final Item[] ALL = {
            new Item("finish", A, "初次完賽", "跑完一場正賽，第幾名都可以"),
            new Item("points", A, "第一分", "正賽跑進前 10 名"),
            new Item("podium", A, "站上頒獎台", "正賽跑進前 3 名"),
            new Item("win", A, "首勝", "正賽拿第 1 名"),
            new Item("launch", B, "完美起步", "「起跑方式」選手動離合器彈射，把轉速停在綠色區，燈滅就放開離合器"),
            new Item("clean", B, "乾淨比賽", "跑完一場正賽，沒有任何罰時"),
            new Item("fastest", B, "全場最快圈", "跑完正賽時，全場最快的一圈是你跑的"),
            new Item("comeback", B, "逆轉勝", "起跑位置選「最後」，拿第 1 名"),
            new Item("pole", B, "桿位", "起跑位置選「排位賽」，跑出第 1 位"),
            new Item("polewin", B, "從頭贏到尾", "排位賽拿桿位，接著贏下同一場正賽"),
            new Item("rain", B, "雨中王者", "天氣選「下雨」，正賽拿第 1 名"),
            new Item("limiter", B, "親手限速", "「維修道限速器」選手動，正賽進站換胎，沒有因維修道超速被罰"),
            new Item("safety", B, "安全車後的勝利", "安全車出動過的正賽拿第 1 名"),
            new Item("legend", B, "擊敗傳奇", "對手強度選「傳奇」，正賽拿第 1 名"),
            new Item("medal", C, "第一面獎牌", "在任何一條賽道拿到銅牌以上"),
            new Item("gold", C, "第一面金牌", "在任何一條賽道拿到金牌"),
            new Item("world", C, "環遊世界", "18 條賽道都跑出一圈有效成績"),
            new Item("allgold", C, "全金牌", "18 條賽道都拿到金牌"),
            new Item("season", D, "錦標賽冠軍", "跑完 5、10 或 18 站的錦標賽，車手積分第 1"),
            new Item("sign", D, "簽下合約", "開始生涯模式，選一支車隊"),
            new Item("maxup", D, "滿級改裝", "生涯裡把任何一項升級升到 5 級"),
            new Item("champion", D, "世界冠軍", "生涯任何一季結束時，車手積分第 1"),
            new Item("underdog", D, "小車隊奇蹟", "生涯用最弱的 Tessaro GP 贏一場比賽"),
            new Item("top", D, "登上頂點", "生涯中從別的車隊轉到最強的 Halden Works")};

    private static final List<String> got = new ArrayList<>();
    /** 剛解鎖、還沒通知的。 */
    public static final List<Item> fresh = new ArrayList<>();
    /** 計時賽進度：有有效成績、有金牌的賽道數。 */
    public static int laps, golds;

    public static boolean has(String id) {
        return got.contains(id);
    }

    public static int count() {
        int n = 0;
        for (Item i : ALL) if (has(i.id)) n++;
        return n;
    }

    private static void read() {
        String v = Storage.get(KEY);
        if (v != null) for (String s : Str.split(v, ',')) if (!s.isEmpty() && !got.contains(s)) got.add(s);
    }

    /** 達成條件就解鎖；已經有的不動。 */
    public static void unlock(String id, boolean ok) {
        if (!ok || has(id)) return;
        read(); // 另一個分頁可能也解鎖了別的
        if (has(id)) return;
        got.add(id);
        StringBuilder b = new StringBuilder();
        for (String s : got) b.append(b.length() > 0 ? "," : "").append(s);
        Storage.set(KEY, b.toString());
        for (Item i : ALL) if (i.id.equals(id)) fresh.add(i);
    }

    /** 啟動時：讀回來，再把以前就達成的補上。 */
    public static void load() {
        read();
        times(null);
        boolean was = Season.isCareer();
        Season.use(false);
        season();
        Season.use(true);
        season();
        Season.use(was);
        career();
    }

    /** 計時賽：從目前車手的排行榜成績算（和獎牌一樣）；cur = 目前載入的賽道，可以是 null。 */
    public static void times(TrackData cur) {
        String me = Settings.playerName();
        int n = TrackDefs.ALL.length, best = Medals.NONE;
        laps = golds = 0;
        for (int i = 0; i < n; i++) {
            String id = TrackDefs.ALL[i].id;
            double t = Leaderboard.bestEver(id, me);
            if (Double.isNaN(t)) continue;
            laps++;
            int m = Medals.of(Medals.targets(id, cur), t);
            if (m == Medals.GOLD) golds++;
            best = Math.max(best, m);
        }
        unlock("medal", best >= Medals.BRONZE);
        unlock("gold", golds > 0);
        unlock("world", laps == n);
        unlock("allgold", golds == n);
    }

    /** 目前這一本賽季（錦標賽或生涯）的名次。 */
    public static void season() {
        List<Season.Row> d = Season.drivers("");
        for (int i = 0; i < d.size(); i++) {
            Season.Row w = d.get(i);
            if (!w.me) continue;
            for (int p : w.pos) if (p > 0) {
                unlock("finish", true);
                unlock("points", p <= 10);
                unlock("podium", p <= 3);
                unlock("win", p == 1);
            }
            unlock(Season.isCareer() ? "champion" : "season", i == 0 && Season.done());
            unlock("underdog", Season.isCareer() && weakest(Career.team) && w.wins() > 0);
        }
    }

    /** 生涯：簽約、升級、以前的賽季。 */
    public static void career() {
        if (!Career.exists()) return;
        unlock("sign", true);
        for (int u : Career.up) unlock("maxup", u >= Career.MAX);
        int last = -1;
        for (Career.Past p : Career.past) {
            unlock("champion", p.pos == 1);
            for (String s : new String[] {"finish", "points", "podium", "win"}) unlock(s, p.wins > 0);
            unlock("underdog", weakest(p.team) && p.wins > 0);
            move(last, p.team);
            last = p.team;
        }
        move(last, Career.team);
    }

    private static void move(int from, int to) {
        unlock("top", from >= 0 && from != to && Team.ALL[to].rank == 1);
    }

    private static boolean weakest(int t) {
        return Team.ALL[t].rank == Team.ALL.length;
    }

    /** 還沒解鎖時的進度（「3 / 18」）；沒有進度可以算的是空字串。 */
    public static String progress(String id) {
        int n = TrackDefs.ALL.length;
        if ("world".equals(id)) return laps + " / " + n + " 條賽道";
        if ("allgold".equals(id)) return golds + " / " + n + " 面金牌";
        if ("maxup".equals(id) && Career.exists()) {
            int m = 0;
            for (int u : Career.up) m = Math.max(m, u);
            return "最高 " + m + " / " + Career.MAX + " 級";
        }
        return "";
    }
}
