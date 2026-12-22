package com.grid2026.render;

/**
 * 頒獎典禮的時間表（3.7，秒；r = 0 冠軍、1 亞軍、2 季軍）。人物、鏡頭、字幕、音樂都看同一份，所以任何一個時間點都能直接算出畫面。
 *
 * <p>完整（玩家前三名）約 17.5–19 秒；玩家第四名以後約 10 秒；精簡約 6 秒（一開始就站在台上拿著獎盃）。
 */
public final class PodiumCue {
    /** 每一步的時間、開始走的時間。 */
    public double step = 0.38;
    public final double[] walk = new double[3];
    /** 介紹字幕的開始與結束；揮手的開始與結束。 */
    public final double[] cap0 = new double[3], cap1 = new double[3];
    /** 交獎盃、舉起來。 */
    public final double[] give = new double[3], raise = new double[3];
    /** 放下獎盃（轉身開始）、拿起香檳、開瓶、結束。 */
    public double put, grab, pop, end;
    /** 紙片開始撒。 */
    public double confetti;
    /** 0 = 完整、1 = 縮短（玩家第四名以後）、2 = 精簡。 */
    public int kind;

    /** kind 同上；me = 玩家的名次（0 起算；前三名時介紹他的時間多 1.2 秒）。 */
    public static PodiumCue of(int kind, int me) {
        PodiumCue c = new PodiumCue();
        c.kind = kind;
        if (kind == 0) {
            double[] w = {3.4, 1.6, 0.05}, a = {5.8, 3.8, 1.8}, b = {8.2, 5.8, 3.8};
            for (int r = 2; r >= 0; r--) {
                c.walk[r] = w[r];
                c.cap0[r] = a[r];
                c.cap1[r] = b[r];
            }
            c.set(8.3, 9.3, 11.5, 17.6);
            if (me >= 0 && me < 3) { // 玩家在台上：介紹他的那一段多停一下，後面全部往後移
                double at = b[me], x = 1.2;
                for (int r = 0; r < 3; r++) {
                    if (c.cap0[r] >= at - 1e-9) {
                        c.cap0[r] += x;
                        c.walk[r] += x;
                    }
                    if (c.cap1[r] >= at - 1e-9) c.cap1[r] += x;
                    c.give[r] += x;
                    c.raise[r] += x;
                }
                c.put += x;
                c.grab += x;
                c.pop += x;
                c.end += x;
                c.confetti += x;
            }
        } else if (kind == 1) {
            c.step = 0.34;
            double[] w = {-0.7, -0.8, -0.9};
            for (int r = 0; r < 3; r++) c.walk[r] = w[r];
            c.caps(1.0, 2.1, 3.2, 4.5);
            c.set(4.4, 5.25, 6.9, 10.6);
        } else {
            for (int r = 0; r < 3; r++) c.walk[r] = -20;
            c.caps(0.2, 0.2, 0.2, 3.0);
            c.set(-3, 0.5, 1.7, 6.2);
            for (int r = 0; r < 3; r++) {
                c.give[r] = -3;
                c.raise[r] = 0.45 + 0.12 * (2 - r);
            }
        }
        return c;
    }

    private void caps(double c3, double c2, double c1, double e) {
        cap0[2] = c3;
        cap0[1] = c2;
        cap0[0] = c1;
        cap1[2] = kind == 2 ? e : c2;
        cap1[1] = kind == 2 ? e : c1;
        cap1[0] = e;
    }

    private void set(double g, double r, double p, double e) {
        give[2] = g;
        give[1] = g + 0.1;
        give[0] = g + 0.25;
        raise[2] = r;
        raise[1] = r + 0.2;
        raise[0] = r + 0.45;
        put = p;
        grab = p + 1.15;
        pop = p + 2.25;
        end = e;
        confetti = r + 0.5;
    }
}
