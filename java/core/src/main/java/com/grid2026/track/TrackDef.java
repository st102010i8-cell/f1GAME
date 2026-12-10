package com.grid2026.track;

/**
 * 一條賽道的設定（不含計算結果），對應原版 js/core.js 的 TRACKS 陣列中的一個物件。
 *
 * <ul>
 *   <li>hw：路面半寬（公尺），紅牛賽道 7.5 → 路寬 15 m。</li>
 *   <li>wall：護牆離中心線的最大距離（公尺）；兩段賽道靠很近時會自動往內縮。</li>
 *   <li>run：緩衝區寬度（原版保留的欄位）。</li>
 * </ul>
 */
public final class TrackDef {
    public final String id;
    public final String name;
    public final String zh;
    public final String country;
    public final float km;
    public final int turns;
    public final float hw;
    public final float wall;
    public final float run;
    public final TrackTheme theme;
    /** 中心線控制點 x,z 交錯。 */
    public final float[] points;
    /** 沿一圈的高度資料。 */
    public final float[] elevation;

    public TrackDef(String id, String name, String zh, String country, float km, int turns,
                    float hw, float wall, float run, TrackTheme theme, float[] points, float[] elevation) {
        this.id = id;
        this.name = name;
        this.zh = zh;
        this.country = country;
        this.km = km;
        this.turns = turns;
        this.hw = hw;
        this.wall = wall;
        this.run = run;
        this.theme = theme;
        this.points = points;
        this.elevation = elevation;
    }
}
