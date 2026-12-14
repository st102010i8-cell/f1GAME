package com.grid2026.track;

/**
 * 一條賽道的設定（原 js/core.js 的 TRACKS 一筆）：名稱、長度、難度、路寬、護牆距離、場景主題，
 * 以及傾斜彎、窄街道、維修區、直道模式區的參數。座標與高低差在 {@link TrackGeo}。
 */
public final class TrackDef {
    /** 傾斜彎：a..b 是彎道本身（圈的比例），deg 傾斜角度，steep 陡的碗形（緩衝區縮短）。 */
    public static final class Bank {
        public final double a, b, deg;
        public final boolean steep;

        public Bank(double a, double b, double deg, boolean steep) {
            this.a = a;
            this.b = b;
            this.deg = deg;
            this.steep = steep;
        }
    }

    /** 窄街道：a..b（圈的比例）路面半寬 hw，ramp 漸變長度（0 = 預設 30 m），gap 路緣到護牆（0 = 預設 0.9 m），castle 城堡段。 */
    public static final class Narrow {
        public final double a, b, hw, ramp, gap;
        public final boolean castle;

        public Narrow(double a, double b, double hw, double ramp, double gap, boolean castle) {
            this.a = a;
            this.b = b;
            this.hw = hw;
            this.ramp = ramp;
            this.gap = gap;
            this.castle = castle;
        }
    }

    /** 賽道代號（存檔 grid26.track、grid26.lb.代號 用的就是它）、英文名、中文名、國家。 */
    public final String id, name, zh, country;
    /** 一圈公里數、彎數、難度（1–5）。 */
    public final double km;
    public final int turns, diff;
    /** 路面半寬、護牆距離（中心線起算）、緩衝區寬度（公尺）。 */
    public final double hw, wall, run;
    /** 場景主題（green、park、desert、city、prairie、forest、dune、corniche）、說明。 */
    public final String theme, desc;
    /** 維修區在哪一側（1 左、-1 右、0 自動）、發車格起點（0 = 預設）、直道模式彎度門檻（0 = 預設 900 m）、急彎內側最小距離（0 = 預設 4）。 */
    public final double pit, grid, zk, tight;
    /** 夜間賽。 */
    public final boolean night;
    public final Bank[] bank;
    public final Narrow[] narrow;
    /**
     * 維修道出口在起跑線後幾公尺（0 = 第一次載入時依起跑直道自動決定，見 {@link TrackBuilder}），
     * 入口在起跑線前幾公尺（0 = 預設 230）。原 JS 版把算好的值寫回賽道設定，這裡也一樣。
     */
    public double pitA, pitB;

    TrackDef(String id, double pit, String name, String zh, String country, double km, int turns, int diff, double hw, double grid, double wall,
             double run, String theme, double zk, double tight, boolean night, Bank[] bank, Narrow[] narrow, String desc) {
        this.id = id;
        this.pit = pit;
        this.name = name;
        this.zh = zh;
        this.country = country;
        this.km = km;
        this.turns = turns;
        this.diff = diff;
        this.hw = hw;
        this.grid = grid;
        this.wall = wall;
        this.run = run;
        this.theme = theme;
        this.zk = zk;
        this.tight = tight;
        this.night = night;
        this.bank = bank;
        this.narrow = narrow;
        this.desc = desc;
    }
}
