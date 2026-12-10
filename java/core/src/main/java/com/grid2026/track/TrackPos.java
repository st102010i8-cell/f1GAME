package com.grid2026.track;

/**
 * 賽道座標查詢的結果（避免每次配置新物件，呼叫端自己留一個重複使用）。
 *
 * <ul>
 *   <li>i, t：落在第 i 個取樣點與下一點之間，比例 t（0..1）。</li>
 *   <li>s：沿賽道距離（公尺，0..一圈長）。</li>
 *   <li>d：橫向偏移（公尺，正值 = 行車方向左側）。</li>
 *   <li>tx, tz：該處的切線（行車方向單位向量）。</li>
 *   <li>x, y, z, h：{@link Track#at} 的輸出：世界座標與航向角。</li>
 * </ul>
 */
public final class TrackPos {
    public int i;
    public float t;
    public float s;
    public float d;
    public float tx;
    public float tz = 1f;
    public float x;
    public float y;
    public float z;
    public float h;
}
