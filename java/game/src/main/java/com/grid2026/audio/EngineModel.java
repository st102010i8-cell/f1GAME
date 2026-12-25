package com.grid2026.audio;

/**
 * V6 引擎的物理聲音模型：每個汽缸有活塞壓縮、點火脈衝與進排氣門開閉，聲波在進氣管、排氣歧管、排氣直管與尾段之間來回反射。
 *
 * <p>演算法移植自 DasEtwas/enginesound（MIT 授權，Copyright (c) 2020 DasEtwas，全文見 CREDITS.md），
 * 原理出自 Baldan 等人的論文〈Physically informed car engine sound synthesis for virtual and augmented environments〉。
 * 原本是即時合成；這裡改成先算好幾種轉速的無縫循環，播放時再依轉速變速與混合（見 {@link Engine}），手機也跑得動。
 *
 * <p>純計算，不碰瀏覽器功能。
 */
final class EngineModel {
    private EngineModel() {
    }

    /** 合成的取樣率（播放裝置不同時由瀏覽器換算）。 */
    static final int RATE = 44100;
    private static final double SOUND = 343;
    /** 超過這個振幅就壓住，避免管內反射越滾越大。 */
    private static final double MAX_AMP = 20;
    /** 90° V6 的點火順序：間隔 90° 與 150° 交錯，用一個循環（720°）的比例表示；等間隔是 1/6。 */
    private static final double SHORT = 90.0 / 720, EVEN = 1.0 / 6;
    private static final int TN = 4096;
    private static final double[] SIN = new double[TN];

    static {
        for (int i = 0; i < TN; i++) SIN[i] = Math.sin(2 * Math.PI * i / TN);
    }

    /** 一具引擎的構造。長度都是公尺。 */
    static final class Spec {
        /** 點火間隔不均勻的程度：0 = 等間隔（平滑），1 = 90°/150° 交錯（粗獷、帶低半階）。 */
        double uneven;
        /** 進氣管、排氣歧管、集合後直管的長度，以及各缸歧管長度的差異比例。 */
        double intake, header, pipe, spread;
        /** 點火脈衝的長度（循環的比例；越短越尖銳）與強度、活塞壓縮聲的強度。 */
        double ignTime, ign, piston;
        /** 進氣、排氣、引擎本體振動的混合比例，以及進氣的氣流雜訊。 */
        double mixIn, mixEx, mixVib, noise;

        Spec(double uneven, double intake, double header, double pipe, double spread, double ignTime, double ign, double piston,
             double mixIn, double mixEx, double mixVib, double noise) {
            this.uneven = uneven;
            this.intake = intake;
            this.header = header;
            this.pipe = pipe;
            this.spread = spread;
            this.ignTime = ignTime;
            this.ign = ign;
            this.piston = piston;
            this.mixIn = mixIn;
            this.mixEx = mixEx;
            this.mixVib = mixVib;
            this.noise = noise;
        }
    }

    /** 兩端會反射的管子：a 端與 b 端各有一個反射係數，兩個方向各一條延遲線。 */
    private static final class Pipe {
        final double[] fwd, back;
        final double b;
        double a, outA, outB;
        private double endA, endB;
        private int pos;

        Pipe(double meters, double a, double b) {
            int n = Math.max(2, (int) Math.round(meters / SOUND * RATE));
            fwd = new double[n];
            back = new double[n];
            this.a = a;
            this.b = b;
        }

        void pop() {
            int i = pos + 1 == fwd.length ? 0 : pos + 1;
            endA = damp(back[i]);
            endB = damp(fwd[i]);
            outA = endA * (1 - Math.abs(a));
            outB = endB * (1 - Math.abs(b));
        }

        void push(double inA, double inB) {
            fwd[pos] = endA * a + inA;
            back[pos] = endB * b + inB;
            pos = pos + 1 == fwd.length ? 0 : pos + 1;
        }

        private static double damp(double x) {
            double m = Math.abs(x);
            if (m <= MAX_AMP) return x;
            double y = MAX_AMP + 1 - 1 / (m - MAX_AMP + 1);
            return x < 0 ? -y : y;
        }
    }

    private static double sin(double turns) {
        return SIN[(int) (turns * TN) & (TN - 1)];
    }

    private static double lpAlpha(double hz) {
        double w = 2 * Math.PI * hz / RATE;
        return w / (w + 1);
    }

    /**
     * 算出一段無縫循環：從曲軸 0° 開始，剛好包含整數個引擎循環，所以不同轉速的循環一起變速播放時相位不會錯開。
     *
     * @param rpm  希望的轉速；實際轉速由 {@link Loop#rpm} 取得（為了湊成整數個循環會差一點點）
     * @param load 1 = 全油門、0 = 收油
     * @param sec  循環的長度（秒）
     * @param ref  要對齊的另一段（null = 不對齊）：把曲軸起點轉到兩段波形最像的位置，混合時才不會互相抵消
     */
    static Loop render(Spec s, double rpm, double load, double sec, Loop ref) {
        int cycles = Math.max(1, (int) Math.round(sec * rpm / 120)), len = (int) Math.round(cycles * 120.0 / rpm * RATE);
        double inc = (double) cycles / len;
        // 先暖機整數個循環，讓管內的反射穩定下來；最後多算一小段和開頭交疊
        int warm = (int) Math.round(Math.ceil(0.12 * rpm / 120) / inc), fade = Math.min(len / 4, RATE / 25);
        double[] crank = new double[6];
        Pipe[] in = new Pipe[6], ex = new Pipe[6], col = new Pipe[6], tail = new Pipe[3];
        double gap = EVEN + (SHORT - EVEN) * s.uneven, at = 0;
        for (int i = 0; i < 6; i++) {
            crank[i] = at;
            at += i % 2 == 0 ? gap : 2 * EVEN - gap;
            // 各缸的管長略有不同（固定的排列，同一具引擎每次都一樣）
            double k = 1 + s.spread * ((i * 5 + 2) % 6 / 2.5 - 1);
            in[i] = new Pipe(s.intake * k, 1, -0.4);
            ex[i] = new Pipe(s.header * k, 0.75, 0.06);
            col[i] = new Pipe(s.header * 0.6 * (2 - k), 0, 0.02);
        }
        Pipe pipe = new Pipe(s.pipe, 0.06, -0.15);
        for (int i = 0; i < 3; i++) tail[i] = new Pipe(0.05 + 0.03 * i, 0, -0.12);
        double ign = s.ign * (0.12 + 0.88 * load), piston = s.piston * (0.7 + 0.3 * load), noise = s.noise * (0.2 + 0.4 * load);
        double nA = lpAlpha(2200), vA = lpAlpha(900), dA = lpAlpha(25), nz = 0, vib = 0, dc = 0, exCol = 0, prev = 0;
        int seed = 20260 + (int) rpm;
        double[] cyl = new double[6], burst = new double[6];
        float[] out = new float[len];
        double sum = 0;
        for (int n = 0, total = warm + len + fade; n < total; n++) {
            double pos = n * inc, last = exCol / 6, inSum = 0, exSum = 0, vibSum = 0, tailA = 0, tailB = 0;
            seed = seed * 1664525 + 1013904223;
            nz += ((seed >> 8) / 8388608.0 - nz) * nA;
            for (int i = 0; i < 6; i++) {
                double c = pos + crank[i];
                c -= Math.floor(c);
                double y = sin(2 * c + 0.25) * piston;
                if (c > 0.5 && c < 0.5 + s.ignTime / 2) y += sin((c - 0.5) / s.ignTime) * ign * burst[i];
                else if (c < 0.5) burst[i] = 1 + nz * 0.25; // 每次點火的強弱略有不同
                double vIn = c < 0.25 ? sin(2 * c) : 0, vEx = c > 0.75 ? -sin(2 * c) : 0;
                cyl[i] = y;
                in[i].a = 0.95 * (1 - vIn);
                ex[i].a = 0.75 * (1 - vEx);
                ex[i].pop();
                in[i].pop();
                col[i].pop();
                double colA = col[i].outA;
                col[i].push(ex[i].outB, last);
                ex[i].push((1 - ex[i].a) * y * 0.5, colA);
                inSum += in[i].outB;
                exSum += col[i].outB;
                vibSum += y;
            }
            pipe.pop();
            for (Pipe t : tail) {
                t.pop();
                tailA += t.outA;
                tailB += t.outB;
            }
            for (int i = 0; i < 6; i++) {
                double c = pos + crank[i];
                c -= Math.floor(c);
                in[i].push((1 - in[i].a) * cyl[i] * 0.5, inSum / 6 + (c < 0.25 ? nz * noise * sin(2 * c) : 0));
            }
            pipe.push(exSum, tailA);
            exCol = exSum + pipe.outA;
            for (Pipe t : tail) t.push(pipe.outB / 3, 0);
            vib += (vibSum - vib) * vA;
            double mix = inSum * s.mixIn + vib * s.mixVib + tailB * s.mixEx;
            dc += (mix - dc) * dA;
            // 管口向外輻射時高頻比低頻傳得好（近似微分），聲音才有排氣口的銳利感
            double v = mix - dc - prev * 0.96;
            prev = mix - dc;
            int k = n - warm;
            if (k < 0) continue;
            if (k < len) out[k] = (float) v;
            else {
                // 結尾之後的聲音淡出、和開頭的淡入交疊，循環接點就聽不出來
                double f = (k - len) / (double) fade;
                out[k - len] = (float) (out[k - len] * f + v * (1 - f));
            }
        }
        for (float v : out) sum += v * v;
        // 每段循環調成一樣的音量，實際大小由播放時的油門決定
        double g = 0.25 / Math.sqrt(sum / len + 1e-9);
        for (int i = 0; i < len; i++) out[i] *= (float) g;
        return align(out, cycles, inc * RATE * 120, ref);
    }

    /** 一個引擎循環分成幾格來比對波形。 */
    private static final int BINS = 240;

    private static Loop align(float[] d, int cycles, double rpm, Loop ref) {
        // 把所有循環疊在一起平均，得到一個循環的代表波形
        double[] w = new double[BINS];
        int len = d.length;
        for (int i = 0; i < len; i++) w[(int) ((double) i * cycles / len * BINS) % BINS] += d[i];
        if (ref == null) return new Loop(d, rpm, w);
        int best = 0;
        double top = Double.NEGATIVE_INFINITY;
        for (int k = 0; k < BINS; k++) {
            double c = 0;
            for (int i = 0; i < BINS; i++) c += ref.wave[i] * w[(i + k) % BINS];
            if (c > top) {
                top = c;
                best = k;
            }
        }
        int off = (int) Math.round((double) best / BINS * len / cycles);
        float[] o = new float[len];
        double[] v = new double[BINS];
        for (int i = 0; i < len; i++) o[i] = d[(i + off) % len];
        for (int i = 0; i < BINS; i++) v[i] = w[(i + best) % BINS];
        return new Loop(o, rpm, v);
    }

    /** 一段循環與它的實際轉速。 */
    static final class Loop {
        final float[] data;
        final double rpm;
        /** 一個引擎循環的平均波形，給下一段對齊用。 */
        final double[] wave;

        Loop(float[] data, double rpm, double[] wave) {
            this.data = data;
            this.rpm = rpm;
            this.wave = wave;
        }
    }
}
