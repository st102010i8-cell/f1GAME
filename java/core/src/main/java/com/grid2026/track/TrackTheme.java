package com.grid2026.track;

/**
 * 賽道主題配色（草地、緩衝區、天空、霧、護牆）。
 *
 * <p>數值搬自原版 js/track-scene.js 的 THEMES 物件與 js/renderer.js 的天空球；第 1 階段只用到紅牛賽道的 green 主題，
 * 其他主題之後的階段加入賽道時再補上（同樣直接沿用原數值）。</p>
 */
public final class TrackTheme {
    /** 草地底色（#RRGGBB）。 */
    public final int ground;
    /** 緩衝區（柏油／碎石帶）底色。 */
    public final int run;
    /** 天空頂端顏色 r,g,b（0..1）。 */
    public final float[] skyTop;
    /** 天空地平線顏色 r,g,b（0..1）。 */
    public final float[] skyHorizon;
    /** 霧的顏色。 */
    public final int fog;
    /** 護牆顏色（原版：城市主題 0xb9c1c8，其他 0x2f3a46）。 */
    public final int wall;

    public TrackTheme(int ground, int run, float[] skyTop, float[] skyHorizon, int fog, int wall) {
        this.ground = ground;
        this.run = run;
        this.skyTop = skyTop;
        this.skyHorizon = skyHorizon;
        this.fog = fog;
        this.wall = wall;
    }

    /** green：ground '#4e7a35'、run '#5c5f5a'、top [.33,.53,.78]、hor [.8,.86,.9]、fog 0xb9c6cf。 */
    public static final TrackTheme GREEN = new TrackTheme(0x4e7a35, 0x5c5f5a,
            new float[] {0.33f, 0.53f, 0.78f}, new float[] {0.8f, 0.86f, 0.9f}, 0xb9c6cf, 0x2f3a46);
}
