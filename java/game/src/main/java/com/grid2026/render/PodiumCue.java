package com.grid2026.render;

/**
 * 頒獎典禮的時間表（3.7；4.0.0-alpha.5 放慢；秒；r = 0 冠軍、1 亞軍、2 季軍）。人物、鏡頭、字幕、音樂都看同一份，所以任何一個時間點都能直接算出畫面。
 *
 * <p>完整（玩家前三名）約 25 秒；玩家第四名以後約 15 秒；精簡約 8 秒（一開始就站在台上拿著獎盃）。
 * 走路一步 0.5 秒；遞獎盃、舉起、放下、拿香檳、開瓶的每個動作都乘上 {@link #k}（1.3–1.4 倍長），獎盃舉高停約 2 秒。
 */
public final class PodiumCue {
    /** 走路每一步的時間（秒）、手部動作放慢的倍數（1 = 3.7 的速度）。 */
    public static final double STEP = 0.5;
    public double step = STEP, k = 1.4;
    /** 開始走的時間。 */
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
            // 每個人都先走到定位、揮完手，才換下一位
            c.walks(-0.8, 2.0, 5.2);
            c.caps(2.1, 4.9, 7.7, 10.7);
            c.set(11.0, 12.35, 15.75, 23.75);
            if (me >= 0 && me < 3) { // 玩家在台上：介紹他的那一段多停一下，後面全部往後移
                double at = c.cap1[me], x = 1.2;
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
        } else if (kind == 1) { // 開場時三個人已經在路上
            c.k = 1.3;
            c.walks(-3.6, -1.6, 0.9);
            c.caps(0.2, 2.7, 5.2, 7.7);
            c.set(6.75, 7.9, 10.6, 15.7);
        } else {
            c.k = 1.3;
            c.walks(-30, -30, -30);
            c.caps(0.2, 0.2, 0.2, 4.2);
            c.set(-3, 0.5, 2.75, 8.2);
            for (int r = 0; r < 3; r++) {
                c.give[r] = -4;
                c.raise[r] = 0.45 + 0.14 * (2 - r);
            }
        }
        return c;
    }

    /** 季軍、亞軍、冠軍開始走的時間。 */
    private void walks(double w3, double w2, double w1) {
        walk[2] = w3;
        walk[1] = w2;
        walk[0] = w1;
    }

    private void caps(double c3, double c2, double c1, double e) {
        cap0[2] = c3;
        cap0[1] = c2;
        cap0[0] = c1;
        cap1[2] = kind == 2 ? e : c2;
        cap1[1] = kind == 2 ? e : c1;
        cap1[0] = e;
    }

    /** 抱著獎盃握拳歡呼的時間（4.0.0-alpha.72；放下獎盃之前）；精簡版沒有。 */
    public double fist() {
        return kind == 2 ? 0 : 1.7;
    }

    private void set(double g, double r, double p, double e) {
        if (kind != 2) { // 舉起來之前先親吻獎盃，舉高之後再單手抱著歡呼
            r += 1.2;
            p += 2.8;
            e += 2.8;
        }
        give[2] = g;
        give[1] = g + 0.1 * k;
        give[0] = g + 0.25 * k;
        raise[2] = r;
        raise[1] = r + 0.2 * k;
        raise[0] = r + 0.45 * k;
        put = p;
        grab = p + 1.15 * k;
        double more = kind == 2 ? 0.45 : 1.1; // 搖香檳多留一點時間（4.0.0-alpha.71）
        pop = p + 2.25 * k + more;
        end = e + more;
        confetti = r + 0.5 * k;
    }
}
