package com.grid2026.race;

/**
 * 判罰的嚴謹程度（4.0.0-alpha.117）：玩家在比賽設定、生涯或「設定 → 輔助與起跑」選一段，用在正賽、排位賽、錦標賽與生涯，玩家與電腦車同一套標準；
 * 計時賽不看這個選項，一律用 {@link #TT}。{@link #STD} 就是 4.0.0-alpha.33 以來的標準。
 */
public final class Judge {
    /** 存檔的代號（Settings 的 assist.judge）、選項上的名稱。 */
    public final String key, name;
    /** 界線：超出白線幾公尺才算、連續出界幾秒才算。 */
    public final double slack, min;
    /** 界線：前幾次只警告（最後一次是黑白旗；{@link #WARN} = 永遠只警告）、一圈最多記幾次。 */
    public final int free, lap;
    /** 每次罰幾秒（出界、抄捷徑、搶跑、沒讓回位置、自動限速時的維修道超速）。 */
    public final double pen;
    /** 抄捷徑省下幾公尺才罰、讓回位置的期限（秒）、失控至少要損失幾秒才不追究、搶跑的距離（公尺）。 */
    public final double cut, give, loss, jump;
    /** 維修道超速（km/h）：開進維修道那一刻、手動限速器時的整段。 */
    public final int pit, pitMan;
    /** 選項下面的說明。 */
    public final String note;

    /** 永遠只警告。 */
    public static final int WARN = Integer.MAX_VALUE;

    private Judge(String key, String name, double slack, double min, int free, int lap, double pen, double cut, double give, double loss, double jump, int pit, int pitMan, String note) {
        this.key = key;
        this.name = name;
        this.slack = slack;
        this.min = min;
        this.free = free;
        this.lap = lap;
        this.pen = pen;
        this.cut = cut;
        this.give = give;
        this.loss = loss;
        this.jump = jump;
        this.pit = pit;
        this.pitMan = pitMan;
        this.note = note;
    }

    public static final Judge EASY = new Judge("easy", "寬鬆", 1.5, 0.5, WARN, 2, 3, 40, 12, 0.5, 1.0, 95, 90,
            "出界只警告、不罰秒，適合還在練習的人。搶跑、大幅抄捷徑、超車後沒讓回位置還是罰 3 秒。");
    public static final Judge STD = new Judge("std", "標準", 1.0, 0.3, 5, 2, 3, 25, 8, 0.8, 0.5, 90, 85,
            "四輪超出白線 1 公尺以上算出界，第 6 次起每次罰 3 秒。抄捷徑、搶跑、沒讓回位置罰 3 秒。");
    public static final Judge HARD = new Judge("hard", "嚴格", 0.5, 0.25, 4, 3, 3, 20, 8, 1.2, 0.4, 87, 85,
            "四輪超出白線半公尺就算出界，第 5 次起每次罰 3 秒。抄捷徑與搶跑也抓得更緊。");
    public static final Judge PRO = new Judge("pro", "職業", 0, 0.2, 3, 99, 5, 15, 6, 1.5, 0.3, 85, 83,
            "四輪一超出白線就算出界，第 4 次起每次罰 5 秒。抄捷徑、搶跑、沒讓回位置也罰 5 秒。");
    /** 計時賽：最嚴。界線的標準從 4.0.0-alpha.6 起沒有變過，圈速紀錄才能比較；出界一次這一圈就不計，沒有警告、沒有免罰，所以次數與罰秒用不到。 */
    public static final Judge TT = new Judge("tt", "最嚴", 0, 0.15, 0, 99, 0, 15, 6, 99, 0.3, 85, 83, "");

    /** 可以選的，由鬆到嚴。 */
    public static final Judge[] ALL = {EASY, STD, HARD, PRO};

    /** 存檔的代號 → 標準；沒選過（null）或不認得的用標準。 */
    public static Judge of(String key) {
        for (Judge j : ALL) if (j.key.equals(key)) return j;
        return STD;
    }
}
