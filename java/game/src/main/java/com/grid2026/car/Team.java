package com.grid2026.car;

/**
 * 車隊資料（原 js/core.js 的 TEAMS）：名稱、塗裝顏色與圖樣、性能倍率、車號、車手、特色說明。
 *
 * <p>性能分布依 2026 年車隊積分榜（第 20 站聖保羅之後）換算；名稱與塗裝是原創，動力與下壓力的取捨是遊戲平衡。
 * 順序就是車隊編號（存檔 grid26.team 存的就是這個編號），不可調換。
 */
public final class Team {
    /** 三字代碼、全名、名次、積分。 */
    public final String code, name;
    public final int rank, pts;
    /** 主色、輔色（CSS 色碼）、塗裝圖樣（band、chevron、split、stripe、fade、wave）。 */
    public final String base, acc, pat;
    /** 動力倍率、抓地倍率、電腦車速度倍率。 */
    public final double power, grip, pace;
    /** 兩台車的車號。 */
    public final int[] nums;
    /** 兩位車手。 */
    public final String[] drivers;
    /** 車隊特色（選車隊畫面的說明）。 */
    public final String tilt;

    private Team(String code, String name, int rank, int pts, String base, String acc, String pat, double power, double grip, double pace,
                 int[] nums, String[] drivers, String tilt) {
        this.code = code;
        this.name = name;
        this.rank = rank;
        this.pts = pts;
        this.base = base;
        this.acc = acc;
        this.pat = pat;
        this.power = power;
        this.grip = grip;
        this.pace = pace;
        this.nums = nums;
        this.drivers = drivers;
        this.tilt = tilt;
    }

    /** 六支車隊（編號 0–5）。前五支依積分排序；第 6 支 Solenne Racing（3.4 加入）積分第 5 名，但編號放在最後，舊存檔的編號不變。 */
    public static final Team[] ALL = {
        new Team("HLD", "Halden Works", 1, 652, "#1f5a3d", "#d1a64b", "band", 1.000, 1.000, 0.972, new int[]{3, 14},
                new String[]{"Kade Ostrander", "Mika Rautio"}, "整體最強，動力與抓地兼備"),
        new Team("KST", "Kestrel Dynamics", 2, 510, "#4b3596", "#e9e3f5", "chevron", 0.986, 1.000, 0.962, new int[]{9, 21},
                new String[]{"Elio Varnier", "Sander Holt"}, "彎中抓地最好，直道稍慢"),
        new Team("ODN", "Ondine Racing", 3, 415, "#b51f5e", "#151515", "split", 0.997, 0.984, 0.955, new int[]{6, 27},
                new String[]{"Luka Brennan", "Yusei Mori"}, "直線速度快，高速彎較吃力"),
        new Team("VRG", "Varga Motorsport", 4, 398, "#b9d531", "#22252b", "stripe", 0.982, 0.994, 0.953, new int[]{11, 33},
                new String[]{"Teo Lindqvist", "Ravi Anand"}, "煞車與入彎穩定"),
        // 3.4：Tessaro GP 的名次改成第 6 名（只改顯示的名次，編號與資料不變）
        new Team("TSR", "Tessaro GP", 6, 114, "#8b6a48", "#f1ece1", "fade", 0.972, 0.976, 0.930, new int[]{17, 40},
                new String[]{"Noah Fairweather", "Ilya Petrov"}, "中段班，需要你把它開快"),
        // 3.4：第 6 支車隊（編號 5，一定要放在最後；前 5 支的順序就是舊存檔的車隊編號）
        new Team("SOL", "Solenne Racing", 5, 236, "#13294b", "#ff7a1a", "wave", 0.978, 0.990, 0.946, new int[]{5, 22},
                new String[]{"Aiden Calloway", "Ren Takahara"}, "高速彎穩定，低速彎出彎稍慢"),
    };
}
