package com.grid2026.audio;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.WebAudio;
import com.grid2026.render.PodiumCue;
import com.grid2026.save.Settings;
import java.util.ArrayList;
import java.util.List;

/**
 * 頒獎典禮的聲音（3.7）：全部用 Web Audio 即時合成的原創配樂——入場的進行曲、冠軍舉盃的號角、慶祝段（銅管、低音、定音鼓、小鼓、鐃鈸），
 * 加上歡呼聲、口哨、開瓶聲與香檳噴灑聲。接在 {@link Engine} 的總音量後面，所以跟著音量設定與靜音鍵。
 *
 * <p>樂譜先依時間表（{@link PodiumCue}）排好：進行曲剛好在冠軍舉盃的那一刻結束、接號角。每格只把接下來 0.25 秒的音符送進音訊時鐘，
 * 切到背景（音訊時鐘停住）回來會接著播。典禮放慢後（4.0.0-alpha.5）進行曲與慶祝段多了幾個小節（新的樂句），速度不變、不是把音樂放慢。{@link #stop} 在 0.3 秒內淡出，然後停掉並拆掉所有節點。
 */
public final class PodiumMusic {
    private PodiumMusic() {
    }

    private static final int BRASS = 0, BASS = 1, TIMP = 2, SNARE = 3, CYM = 4, BELL = 5, POP = 6;

    private static final class Note {
        double t, d, v, f;
        int k;
    }

    private static List<Note> score;
    private static int at;
    private static double shift = Double.NaN;
    private static WebAudio.Ctx ac;
    private static WebAudio.Gain bus, mus, fx, cheer, hiss;
    private static WebAudio.Source noise, noise2;
    private static final List<WebAudio.Node> ends = new ArrayList<>();
    private static double whistle;

    // ================= 樂譜 =================
    private static void add(int k, double t, double d, double midi, double v) {
        Note n = new Note();
        n.k = k;
        n.t = t;
        n.d = d;
        n.f = 440 * Math.pow(2, (midi - 69) / 12);
        n.v = v;
        score.add(n);
    }

    /** 進行曲（降 B 大調，四小節一輪）：旋律 {拍, 長度, 音高}。 */
    private static final double[][] MARCH = {{0, 1.5, 65}, {1.5, .5, 65}, {2, 1, 70}, {3, 1, 74}, {4, 1.5, 72}, {5.5, .5, 70}, {6, 2, 67}, {8, 1.5, 63}, {9.5, .5, 67}, {10, 1, 70}, {11, 1, 75}, {12, 2, 74}, {14, 1, 72}, {15, 1, 69}};
    private static final int[][] MARCH_CH = {{46, 58, 62, 65}, {43, 58, 62, 67}, {51, 58, 63, 67}, {41, 57, 60, 65}};
    /** 進行曲的第二段（前面多出來的小節用）：平行小調開始、往上爬。 */
    private static final double[][] MARCH2 = {{0, 1.5, 67}, {1.5, .5, 67}, {2, 1, 70}, {3, 1, 74}, {4, 1, 75}, {5, .5, 74}, {5.5, .5, 72}, {6, 2, 70}, {8, 1.5, 69}, {9.5, .5, 70}, {10, 1, 72}, {11, 1, 77}, {12, 2, 74}, {14, 2, 70}};
    private static final int[][] MARCH2_CH = {{43, 58, 62, 67}, {51, 58, 63, 67}, {41, 57, 60, 65}, {46, 58, 62, 65}};
    /** 號角與慶祝段（四小節一輪）。 */
    private static final double[][] JOY = {{0, .75, 70}, {.75, .25, 70}, {1, 1, 74}, {2, 1.5, 77}, {3.5, .5, 75}, {4, 1, 75}, {5, .5, 74}, {5.5, .5, 72}, {6, 2, 79}, {8, .75, 77}, {8.75, .25, 77}, {9, 1, 74}, {10, 1, 70},
            {11, 1, 74}, {12, 1.5, 72}, {13.5, .5, 74}, {14, 2, 77}};
    private static final int[][] JOY_CH = {{46, 58, 62, 65}, {51, 58, 63, 67}, {43, 58, 62, 67}, {41, 57, 60, 65}};

    private static void compose(PodiumCue c) {
        score = new ArrayList<>();
        double hit = c.raise[0] + 0.15, s = 0.25;
        int bars = (int) Math.floor((hit - s) / 2.0);
        if (bars > 0) {
            double b = (hit - s) / bars / 4; // 一拍幾秒：剛好整數小節
            for (int m = 0; m < bars; m++) {
                double t0 = s + m * 4 * b;
                // 最後四小節一定是第一段（結尾停在屬和弦，舉盃時解決）；前面多出來的是第二段的最後幾小節
                int left = bars - m, bar = left <= 4 ? 4 - left : ((4 - (left - 4) % 4) % 4);
                if (bars < 4) bar = m == bars - 1 ? 3 : m;
                boolean second = left > 4;
                int[] ch = second ? MARCH2_CH[bar] : MARCH_CH[bar];
                boolean last = m == bars - 1;
                double lv = 0.62 + 0.3 * m / Math.max(1, bars - 1);
                for (double[] n : second ? MARCH2 : MARCH) if ((int) (n[0] / 4) == bar && !(last && n[0] % 4 >= 2)) add(BRASS, t0 + n[0] % 4 * b, n[1] * b * 0.92, n[2], lv);
                for (int q = 0; q < 4; q++) {
                    add(BASS, t0 + q * b, b * 0.8, q % 2 == 0 ? ch[0] : ch[0] - 5, 0.7);
                    if (q % 2 == 1) for (int j = 1; j < 4; j++) add(BRASS, t0 + q * b, b * 0.35, ch[j], 0.2);
                    if (!last) add(SNARE, t0 + q * b, 0.09, 60, q % 2 == 0 ? 0.3 : 0.55);
                    if (!last) add(SNARE, t0 + (q + 0.75) * b, 0.05, 60, 0.2);
                }
                add(TIMP, t0, 0.5, ch[0] - (ch[0] > 45 ? 12 : 0), 0.8);
                if (last) for (int q = 0; q < 24; q++) add(q % 3 == 0 ? TIMP : SNARE, t0 + q * b / 6, 0.12, 41, 0.15 + 0.6 * q / 24); // 滾奏推到舉盃
            }
        }
        double end = c.end - 0.4, len = end - hit;
        int jb = Math.max(1, (int) Math.round(len / 1.9));
        double b = len / (jb * 4 + 0.0);
        for (int m = 0; m < jb; m++) {
            double t0 = hit + m * 4 * b;
            int[] ch = JOY_CH[m % 4];
            boolean last = m == jb - 1;
            if (last) { // 結尾：長和弦
                for (int j = 0; j < 4; j++) add(BRASS, t0, b * 3.4, new int[] {58, 65, 70, 77}[j], 0.62);
                add(BASS, t0, b * 3.4, 46, 0.9);
                add(TIMP, t0, 0.9, 34, 1);
                add(CYM, t0, 1.6, 60, 0.8);
                for (int j = 0; j < 4; j++) add(BELL, t0 + j * b / 3, 0.9, new int[] {82, 86, 89, 94}[j], 0.35);
                continue;
            }
            for (double[] n : JOY) if ((int) (n[0] / 4) == m % 4) {
                add(BRASS, t0 + n[0] % 4 * b, n[1] * b * 0.94, n[2], 0.95);
                add(BRASS, t0 + n[0] % 4 * b, n[1] * b * 0.94, n[2] - 12, 0.4);
                if (n[1] >= 1) add(BELL, t0 + n[0] % 4 * b, 0.6, n[2] + 12, 0.2);
            }
            for (int q = 0; q < 8; q++) {
                if (q % 2 == 0) add(BASS, t0 + q * b / 2, b * 0.44, ch[0], 0.85);
                else for (int j = 1; j < 4; j++) add(BRASS, t0 + q * b / 2, b * 0.26, ch[j], 0.24);
                add(SNARE, t0 + q * b / 2, 0.07, 60, q % 4 == 2 ? 0.75 : 0.22);
            }
            add(TIMP, t0, 0.6, ch[0] - (ch[0] > 45 ? 12 : 0), 1);
            add(TIMP, t0 + 2.5 * b, 0.4, 41, 0.6);
            if (m % 2 == 0) add(CYM, t0, 1.2, 60, m == 0 ? 1 : 0.5);
        }
        for (int r = 0; r < 3; r++) add(POP, c.pop + r * 0.07, 0.2, 60 + r, 0.9 - 0.15 * r);
        score.sort((x, y) -> Double.compare(x.t, y.t));
        at = 0;
        shift = Double.NaN;
    }

    // ================= 播放 =================
    private static WebAudio.Gain gain(double v, WebAudio.Node to) {
        WebAudio.Gain g = ac.createGain();
        g.getGain().setValue(v);
        g.connect(to);
        return g;
    }

    private static WebAudio.Filter filt(String type, double f, double q, WebAudio.Node to) {
        WebAudio.Filter x = ac.createBiquadFilter();
        x.setType(type);
        x.getFrequency().setValue(f);
        x.getQ().setValue(q);
        x.connect(to);
        return x;
    }

    private static WebAudio.Source loop(WebAudio.Buffer b, WebAudio.Node to) {
        WebAudio.Source s = ac.createBufferSource();
        s.setBuffer(b);
        s.setLoop(true);
        s.connect(to);
        s.start(0);
        return s;
    }

    private static void openBus() {
        ac = Engine.ctx();
        bus = gain(1, Engine.out());
        mus = gain(0.42, bus);
        fx = gain(0.6, bus);
        cheer = gain(0, bus);
        hiss = gain(0, bus);
        noise = loop(Engine.crowdNoise(), filt("bandpass", 1250, 0.55, cheer));
        noise2 = loop(Engine.crowdNoise(), filt("highpass", 5200, 0.4, hiss));
    }

    /** 每格：把接下來的音符送出去；ev = 歡呼的程度 0–1。沒有聲音（靜音、瀏覽器還不允許）時什麼都不做。 */
    public static void tick(double t, PodiumCue c, double ev, boolean calm) {
        if (score == null) compose(c);
        if (Engine.ctx() == null) return;
        Engine.keep = true;
        if (bus == null) openBus();
        double now = ac.getCurrentTime(), want = now - t;
        if (Double.isNaN(shift) || Math.abs(want - shift) > 0.09) shift = want; // 典禮時間 ↔ 音訊時間；差太多（卡頓、剛從背景回來）才重新對齊
        while (at < score.size() && score.get(at).t < t + 0.25) {
            Note n = score.get(at++);
            if (n.t > t - 0.12) play(n, Math.max(now + 0.005, n.t + shift));
        }
        boolean crowd = !Js.isFalse(Settings.assist(), "crowdSnd");
        cheer.getGain().setTargetAtTime(crowd ? 0.05 + 0.17 * ev : 0, now, 0.25);
        double h = t - c.pop;
        hiss.getGain().setTargetAtTime(h > 0 && t < c.end ? 0.05 + 0.16 * Math.exp(-h * 1.3) : 0, now, 0.05);
        if (crowd && ev > 0.5 && t > whistle) { // 口哨
            whistle = t + 0.5 + Math.random() * 0.9;
            WebAudio.Osc o = ac.createOscillator();
            WebAudio.Gain g = gain(0, bus);
            double f = 1900 + Math.random() * 700, a = now + 0.02;
            o.setType("sine");
            o.getFrequency().setValueAtTime(f, a);
            o.getFrequency().linearRampToValueAtTime(f * 1.35, a + 0.16);
            o.getFrequency().linearRampToValueAtTime(f * 0.95, a + 0.42);
            g.getGain().setValueAtTime(0, a);
            g.getGain().linearRampToValueAtTime(0.018, a + 0.05);
            g.getGain().linearRampToValueAtTime(0, a + 0.45);
            o.connect(g);
            run(o, a, a + 0.5);
        }
    }

    private static void run(WebAudio.Osc o, double a, double e) {
        o.start(a);
        o.stop(e);
        ends.add(o);
        if (ends.size() > 400) ends.subList(0, 200).clear(); // 很久以前的早就停了
    }

    private static void play(Note n, double a) {
        double e = a + n.d;
        WebAudio.Gain g = gain(0, n.k == POP ? fx : mus);
        WebAudio.Param v = g.getGain();
        v.setValueAtTime(0, a);
        if (n.k == BRASS) { // 兩個稍微走音的鋸齒波，起音時濾波打開
            WebAudio.Filter f = filt("lowpass", 700, 0.8, g);
            f.getFrequency().setValueAtTime(500, a);
            f.getFrequency().linearRampToValueAtTime(900 + 2300 * n.v, a + 0.05);
            f.getFrequency().linearRampToValueAtTime(700 + 1300 * n.v, e);
            v.linearRampToValueAtTime(0.17 * n.v, a + 0.028);
            v.linearRampToValueAtTime(0.125 * n.v, Math.max(a + 0.04, e - 0.03));
            v.linearRampToValueAtTime(0, e + 0.07);
            for (int k = 0; k < 2; k++) osc("sawtooth", n.f * (k == 0 ? 0.9972 : 1.0028), f, a, e + 0.1);
        } else if (n.k == BASS) {
            WebAudio.Filter f = filt("lowpass", 520, 0.7, g);
            v.linearRampToValueAtTime(0.3 * n.v, a + 0.02);
            v.linearRampToValueAtTime(0.18 * n.v, e);
            v.linearRampToValueAtTime(0, e + 0.05);
            osc("sawtooth", n.f, f, a, e + 0.08);
            osc("sine", n.f / 2, f, a, e + 0.08);
        } else if (n.k == TIMP) {
            v.linearRampToValueAtTime(0.5 * n.v, a + 0.006);
            v.setTargetAtTime(0, a + 0.01, n.d * 0.32);
            WebAudio.Osc o = osc("sine", n.f, g, a, a + n.d * 2);
            o.getFrequency().setValueAtTime(n.f * 1.5, a);
            o.getFrequency().linearRampToValueAtTime(n.f, a + 0.05);
        } else if (n.k == BELL) {
            v.linearRampToValueAtTime(0.12 * n.v, a + 0.004);
            v.setTargetAtTime(0, a + 0.01, n.d * 0.35);
            osc("sine", n.f, g, a, a + n.d * 2);
            osc("sine", n.f * 2.76, g, a, a + n.d);
        } else if (n.k == POP) { // 開瓶：低頻的一聲「啵」加短雜訊
            v.linearRampToValueAtTime(0.8 * n.v, a + 0.003);
            v.setTargetAtTime(0, a + 0.012, 0.035);
            WebAudio.Osc o = osc("sine", 420, g, a, a + 0.3);
            o.getFrequency().setValueAtTime(520 + 60 * (n.f % 3), a);
            o.getFrequency().linearRampToValueAtTime(140, a + 0.09);
            burst(a, 0.12, filt("bandpass", 1700, 0.9, g));
        } else { // 小鼓、鐃鈸：雜訊
            boolean cy = n.k == CYM;
            v.linearRampToValueAtTime((cy ? 0.2 : 0.3) * n.v, a + 0.003);
            v.setTargetAtTime(0, a + 0.008, cy ? n.d * 0.35 : n.d * 0.6);
            burst(a, cy ? n.d * 2.2 : n.d * 4, filt("highpass", cy ? 5000 : 1500, 0.6, g));
        }
    }

    private static WebAudio.Osc osc(String type, double f, WebAudio.Node to, double a, double e) {
        WebAudio.Osc o = ac.createOscillator();
        o.setType(type);
        o.getFrequency().setValue(f);
        o.connect(to);
        run(o, a, e);
        return o;
    }

    private static void burst(double a, double d, WebAudio.Node to) {
        WebAudio.Source s = ac.createBufferSource();
        s.setBuffer(Engine.crowdNoise());
        s.connect(to);
        s.start(a, Math.random() * 2, d);
    }

    /** 0.3 秒內淡出，然後停掉、拆掉所有節點。 */
    public static void stop() {
        score = null;
        whistle = 0;
        Engine.keep = false;
        if (bus == null) return;
        final WebAudio.Gain b = bus;
        final WebAudio.Source n1 = noise, n2 = noise2;
        final List<WebAudio.Node> l = new ArrayList<>(ends);
        final WebAudio.Ctx c = ac;
        ends.clear();
        bus = null;
        double now = c.getCurrentTime();
        b.getGain().cancelScheduledValues(now);
        b.getGain().setValueAtTime(1, now);
        b.getGain().linearRampToValueAtTime(0, now + 0.26);
        fading++;
        Js.timeout(() -> {
            fading--;
            b.disconnect();
            WebAudio.stopNow(n1);
            WebAudio.stopNow(n2);
            for (WebAudio.Node o : l) WebAudio.stopNow(o);
        }, 300);
    }

    private static int fading;

    /** 測試用：還接著的聲音匯流排數（離開 0.3 秒後應該是 0）。 */
    public static int live() {
        return (bus != null ? 1 : 0) + fading;
    }
}
