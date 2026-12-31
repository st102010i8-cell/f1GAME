package com.grid2026.audio;

import com.grid2026.bridge.Storage;
import com.grid2026.bridge.WebAudio;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.race.Options;
import com.grid2026.save.Settings;

/**
 * 引擎聲與群眾聲。引擎聲用 {@link EngineModel}（V6 的物理聲音模型）先算好五種轉速、全油門與收油各一段的無縫循環，
 * 播放時依轉速變速、在相鄰兩段之間混合，再依油門在「全油門」與「收油」之間混合，最後經過輕微失真與低通濾波。
 * 另外加上渦輪嘯叫、電動機高頻、收油回火、換檔的排氣聲、群眾的粉紅雜訊。
 * 六個車隊各有自己的引擎構造（點火間隔、管長、進排氣比例）與濾波、失真、渦輪、電動機、回火機率。
 *
 * <p>靜音開關存在 grid26.mute（"1" / "0"），音量是設定的 assist.vol（0–100）。瀏覽器只允許在使用者操作中啟動聲音，
 * 所以第一次點擊或按鍵時才建立。沒有聲音要播一陣子（暫停、結算、選單）就暫停音訊時鐘。
 */
public final class Engine {
    private Engine() {
    }

    /** 六種引擎構造（每個車隊一種），參數的意思見 {@link EngineModel.Spec}。 */
    private static final EngineModel.Spec[] SPEC = {
            new EngineModel.Spec(0.6, 0.12, 0.42, 0.9, 0.12, 0.07, 5.0, 2.2, 0.35, 0.60, 0.10, 0.35),
            new EngineModel.Spec(0.35, 0.07, 0.34, 0.7, 0.10, 0.07, 5.0, 1.8, 0.70, 0.40, 0.05, 0.35),
            new EngineModel.Spec(0.1, 0.10, 0.38, 0.8, 0.04, 0.09, 4.5, 2.4, 0.40, 0.50, 0.10, 0.20),
            new EngineModel.Spec(0.9, 0.20, 0.60, 1.3, 0.15, 0.09, 5.5, 2.6, 0.25, 0.75, 0.20, 0.30),
            new EngineModel.Spec(1.0, 0.15, 0.48, 1.0, 0.25, 0.06, 6.0, 2.0, 0.40, 0.65, 0.10, 0.60),
            new EngineModel.Spec(0.2, 0.05, 0.28, 0.55, 0.08, 0.05, 5.5, 1.5, 0.60, 0.50, 0.03, 0.40)};
    /** 六種聲線：濾波基準 Hz、失真、渦輪、電動機、回火。 */
    private static final double[][] VOICE = {{2600, 1.6, 0.15, 0.2, 0.2}, {3900, 1.2, 0.5, 0.15, 0.05}, {3000, 0.8, 0.2, 0.7, 0.0},
            {2000, 2.4, 0.1, 0.1, 0.8}, {2800, 4.0, 0.3, 0.25, 0.4}, {4600, 1.4, 0.6, 0.35, 0.15}};
    /** 先算好的轉速；播放時用最接近的兩段混合，變速幅度小，音色才不會走樣。 */
    private static final double[] BAND = {4000, 5600, 7600, 9800, 12200};
    private static final int NB = BAND.length;
    /** 引擎聲的整體大小。 */
    private static final double LEVEL = 0.15;
    /** 各車隊的基頻倍率。 */
    private static final double[] VOICE_MUL = {1.0, 1.07, 1.03, 0.93, 0.98, 1.12};
    /** 各車隊踩油門時轉速上升的快慢（車庫裡「按住催油門」）。 */
    private static final double[] VOICE_REV = {1.0, 1.15, 1.05, 0.85, 0.95, 1.25};
    /** 各車隊的聲音特色（選車畫面顯示）。 */
    public static final String[] VOICE_NOTE = {"渾厚均衡，低頻紮實", "高頻進氣嘯叫，渦輪聲明顯", "聲線乾淨，電動機高頻聲最重", "低沉排氣轟鳴，收油會回火", "沙啞粗獷，失真最重", "高轉尖銳、帶金屬嘯聲，升轉最快"};
    /** 選車試聽開始的時間（毫秒，0 = 沒有）、按住催油門、催油門的轉速。 */
    private static double previewT, revR = 4200;
    public static boolean revHold;
    /** 試聽與催油門停下時通知畫面（#revBtn 的按下樣式）。 */
    public static Runnable onRevStop;

    public static boolean muted = "1".equals(Storage.get("grid26.mute"));
    private static WebAudio.Ctx ac;
    private static WebAudio.Osc ow, om, clfo;
    private static WebAudio.Gain g, master, gw, gm, cg, clg;
    private static WebAudio.Shaper sh;
    private static WebAudio.Filter f, cbp;
    private static WebAudio.Buffer nb;
    private static int team = -1;
    private static double[] v;
    /** 播放中的引擎循環（前 NB 段全油門、後 NB 段收油）；bank = 每個車隊算好的循環，換回來時不必重算。 */
    private static Bank cur;
    private static final Bank[] bank = new Bank[SPEC.length];
    private static double prevCut, prevThr, audT, audioIdle;
    /** 上次叫醒音訊時鐘的時間（毫秒，0 = 正在播）；還叫不醒時每半秒試一次。 */
    private static double resumeT;

    private static float[] distCurve(double k) {
        int n = 256;
        float[] c = new float[n];
        for (int i = 0; i < n; i++) {
            double x = i * 2.0 / n - 1;
            c[i] = (float) ((1 + k) * x / (1 + k * Math.abs(x)));
        }
        return c;
    }

    private static double volume() {
        if (muted) return 0;
        double vol = Settings.an("vol");
        return (Double.isNaN(vol) ? 70 : vol) / 100;
    }

    private static WebAudio.Osc mk(String type) {
        WebAudio.Osc o = ac.createOscillator();
        o.setType(type);
        o.start();
        return o;
    }

    private static WebAudio.Gain gn(double val) {
        WebAudio.Gain x = ac.createGain();
        x.getGain().setValue(val);
        return x;
    }

    /** 建立聲音節點（原 startAudio）。 */
    public static void start() {
        if (ac != null || muted) return;
        ac = WebAudio.create();
        if (ac == null) return;
        sh = ac.createWaveShaper();
        f = ac.createBiquadFilter();
        g = gn(0);
        master = gn(1);
        f.setType("lowpass");
        f.getQ().setValue(0.8);
        sh.connect(f);
        f.connect(g);
        g.connect(master);
        master.connect(ac.getDestination());
        ow = mk("sine");
        gw = gn(0);
        om = mk("triangle");
        gm = gn(0);
        ow.connect(gw);
        gw.connect(master);
        om.connect(gm);
        gm.connect(master);
        int nlen = (int) Math.floor(ac.getSampleRate() * 0.09);
        float[] nd = new float[nlen];
        for (int i = 0; i < nlen; i++) nd[i] = (float) ((Math.random() * 2 - 1) * Math.pow(1 - (double) i / nlen, 2));
        nb = WebAudio.buffer(ac, nd);
        // 群眾聲：循環的粉紅雜訊經帶通濾波，慢慢起伏；音量由看台決定（alpha.4 加入看台後才會有聲音）
        int clen = (int) Math.floor(ac.getSampleRate() * 3);
        float[] cd = new float[clen];
        double b0 = 0, b1 = 0, b2 = 0;
        for (int i = 0; i < clen; i++) {
            double w = Math.random() * 2 - 1;
            b0 = 0.99765 * b0 + w * 0.099;
            b1 = 0.963 * b1 + w * 0.2965;
            b2 = 0.57 * b2 + w * 1.0526;
            cd[i] = (float) ((b0 + b1 + b2 + w * 0.1848) * 0.2);
        }
        WebAudio.Source cs = ac.createBufferSource();
        cbp = ac.createBiquadFilter();
        WebAudio.Filter clp = ac.createBiquadFilter();
        cg = gn(0);
        clfo = mk("sine");
        clg = gn(0);
        crowdBuf = WebAudio.buffer(ac, cd);
        cs.setBuffer(crowdBuf);
        cs.setLoop(true);
        cbp.setType("bandpass");
        cbp.getFrequency().setValue(850);
        cbp.getQ().setValue(0.6);
        clp.setType("lowpass");
        clp.getFrequency().setValue(2800);
        cs.connect(cbp);
        cbp.connect(clp);
        clp.connect(cg);
        cg.connect(master);
        clfo.getFrequency().setValue(0.37);
        clfo.connect(clg);
        clg.connect(cg.getGain());
        cs.start(0);
        team = -1;
        WebAudio.expose(ac, sh, f, g, gw, gm, cg, master);
        Voice.warm();
    }

    /** 3.7：頒獎典禮的聲音（{@link PodiumMusic}）接在總音量後面；keep = 典禮進行中，沒有引擎聲也不暫停音訊時鐘。 */
    static boolean keep;
    private static WebAudio.Buffer crowdBuf;

    static WebAudio.Ctx ctx() {
        return ac;
    }

    static WebAudio.Gain out() {
        return master;
    }

    static WebAudio.Buffer crowdNoise() {
        return crowdBuf;
    }

    /** 一個車隊的引擎循環：緩衝區、實際轉速、算好的段數，以及播放中的節點。 */
    private static final class Bank {
        final WebAudio.Buffer[] buf = new WebAudio.Buffer[2 * NB];
        final double[] rpm = new double[2 * NB];
        final WebAudio.Source[] src = new WebAudio.Source[2 * NB];
        final WebAudio.Gain[] gain = new WebAudio.Gain[2 * NB];
        final double[] want = new double[2 * NB];
        final EngineModel.Loop[] loop = new EngineModel.Loop[2 * NB];
        int done;

        /** 算下一段（一段約數毫秒，每格只算一段，畫面不會頓）。 */
        void step(EngineModel.Spec s) {
            int b = done % NB;
            // 各段長度不同，混合時不會同時回到開頭，聽不出循環
            // 全油門的各段對齊前一段轉速，收油的對齊同轉速的全油門
            EngineModel.Loop l = EngineModel.render(s, BAND[b], done < NB ? 1 : 0, 0.5 + 0.07 * ((b * 2) % NB), done == 0 ? null : loop[done < NB ? done - 1 : b]);
            loop[done] = l;
            buf[done] = WebAudio.buffer(ac, l.data, EngineModel.RATE);
            rpm[done++] = l.rpm;
            if (done == 2 * NB) java.util.Arrays.fill(loop, null); // 緩衝區已經有一份，不必再留
        }

        /** 全部同時開始、都從曲軸 0° 起，之後依同一個轉速變速，相位才會一直對齊。 */
        void play(double r) {
            double t = ac.getCurrentTime() + 0.02;
            for (int i = 0; i < 2 * NB; i++) {
                src[i] = ac.createBufferSource();
                gain[i] = gn(0);
                src[i].setBuffer(buf[i]);
                src[i].setLoop(true);
                src[i].getPlaybackRate().setValue(r / rpm[i]);
                want[i] = 0;
                src[i].connect(gain[i]);
                gain[i].connect(sh);
                src[i].start(t);
            }
        }

        void stop() {
            for (int i = 0; i < 2 * NB; i++) {
                WebAudio.stopNow(src[i]);
                gain[i].disconnect();
            }
        }

        /** r = 轉速、load = 油門 0..1。 */
        void set(double r, double load, double t) {
            int b = 0;
            while (b < NB - 2 && r > BAND[b + 1]) b++;
            double x = clamp((r - BAND[b]) / (BAND[b + 1] - BAND[b]), 0, 1);
            for (int i = 0; i < 2 * NB; i++) {
                int j = i % NB;
                double w = (j == b ? 1 - x : j == b + 1 ? x : 0) * (i < NB ? load : 1 - load);
                // 沒在播的也要一起變速，所有循環的相位才會一直對齊
                src[i].getPlaybackRate().setTargetAtTime(r / rpm[i], t, 0.03);
                if (Math.abs(w - want[i]) < 1e-3 && (w > 0 || want[i] == 0)) continue; // 沒變就不排事件
                want[i] = w;
                gain[i].getGain().setTargetAtTime(w, t, 0.03);
            }
        }
    }

    /** 換成車隊 k 的聲音；還沒算好就先算一段、繼續播原本的。回傳是否已經換好。 */
    private static boolean setVoice(int k, double r) {
        int n = k >= 0 && k < SPEC.length ? k : 0;
        if (bank[n] == null) bank[n] = new Bank();
        if (bank[n].done < 2 * NB) {
            bank[n].step(SPEC[n]);
            if (bank[n].done < 2 * NB) return false;
        }
        if (cur != null) cur.stop();
        cur = bank[n];
        cur.play(r);
        team = k;
        v = VOICE[n];
        WebAudio.curve(sh, distCurve(v[1]));
        return true;
    }

    private static void pop() {
        burst(500 + Math.random() * 900, 0.5, Math.random() * 0.05);
        if (onPop != null) onPop.run();
    }

    /** 一小段排氣爆聲：中心頻率、音量、延遲秒數。 */
    private static void burst(double hz, double vol, double delay) {
        if (ac == null) return;
        WebAudio.Source src = ac.createBufferSource();
        WebAudio.Filter bp = ac.createBiquadFilter();
        WebAudio.Gain gg = ac.createGain();
        src.setBuffer(nb);
        bp.setType("bandpass");
        bp.getFrequency().setValue(hz);
        bp.getQ().setValue(0.8);
        gg.getGain().setValue(vol);
        src.connect(bp);
        bp.connect(gg);
        gg.connect(master);
        src.start(ac.getCurrentTime() + delay);
    }

    /** 回火時通知畫面（排氣管冒一下火，原 popFlash）。 */
    public static Runnable onPop;

    /** 立刻靜音（新比賽開始前；原 audioSilence）。 */
    public static void silence() {
        revHold = false;
        previewT = 0;
        revR = 4200;
        prevThr = 0;
        if (onRevStop != null) onRevStop.run();
        if (ac == null) return;
        double t = ac.getCurrentTime();
        for (WebAudio.Gain x : new WebAudio.Gain[] {g, gw, gm}) {
            x.getGain().cancelScheduledValues(t);
            x.getGain().setValueAtTime(0, t);
        }
    }

    /** 使用者操作時叫醒（原 audioWake）。 */
    public static void wake() {
        if (muted) return;
        start();
        if (ac != null && !"running".equals(ac.getState())) WebAudio.resume(ac);
    }

    /** 選車時試聽這個車隊的聲音（約 1.7 秒的一次催油門；原 previewVoice）。 */
    public static void preview() {
        wake();
        if (ac != null) previewT = com.grid2026.bridge.Js.now();
    }

    /** 按下「按住催油門」：從靜音解除、叫醒、開始催（原 revBtn 的 pointerdown）。 */
    public static void revDown() {
        if (muted) setMuted(false);
        wake();
        previewT = 0;
        revHold = true;
    }

    public static void setMuted(boolean m) {
        muted = m;
        if (m) Voice.stop();
        Storage.set("grid26.mute", muted ? "1" : "0");
        if (!muted) wake();
    }

    public static void pageHidden(boolean hidden) {
        if (ac == null) return;
        if (hidden) WebAudio.suspend(ac);
        else audioIdle = 0;
    }

    private static double clamp(double x, double a, double b) {
        return x < a ? a : x > b ? b : x;
    }

    /**
     * 每格（原 tickAudio）：p = 玩家的車（null = 沒有在開車），thr = 油門（玩家輸入），crowd = 群眾聲量 0..1。
     */
    public static void tick(double nowMs, CarState p, double thrIn, boolean formOn, double crowd) {
        tick(nowMs, p, thrIn, formOn, crowd, false, false);
    }

    /** menu = 選車畫面（試聽與催油門）、revShown = 「按住催油門」按鈕看得到。 */
    public static void tick(double nowMs, CarState p, double thrIn, boolean formOn, double crowd, boolean menu, boolean revShown) {
        if (ac == null) return;
        double t = ac.getCurrentTime(), dt = Math.min(0.1, audT != 0 ? (nowMs - audT) / 1000 : 0.016);
        audT = nowMs;
        int k = Options.team;
        // 換車隊時聲音還在準備（約 10 格）：先安靜，試聽等準備好才開始，不會少掉開頭，也不會聽到上一隊的聲音
        boolean wait = team != k && !setVoice(k, 4000);
        if (wait && previewT != 0) previewT = nowMs;
        if (cur == null) return;
        double r = 4000, thr = 0, spd = 0, ers = 0, tension = 0;
        boolean on = false, ot = false;
        if (p != null) {
            r = p.rpm;
            thr = thrIn;
            if (p.ap != 0) thr = 0.45;
            else if (p.fa != 0 && formOn) thr = Double.isNaN(p.faThr) ? 0 : p.faThr;
            on = true;
            spd = Math.abs(p.v);
            ers = Math.max(0, Double.isNaN(p.ersP) ? 0 : p.ersP) / Phy.ERS;
            if (p.launchPend) thr = Math.max(thr, 0.5);
            if (p.shiftCut > 0) {
                if (prevCut <= 0 && thr > 0.6) burst(420 + r * 0.05, 0.16, 0); // 全油門換檔的排氣聲
                thr *= 0.15; // 換檔斷火：聲音短暫降下來
            }
            prevCut = p.shiftCut;
            tension = (p.gear == 0 ? 1 : p.gear) / 8.0 * 0.6 + (p.aero > 0.5 ? 0.4 : 0);
            ot = p.otActive;
        } else {
            double pv = previewT != 0 ? (nowMs - previewT) / 1000 : 9;
            int kk = k % VOICE_REV.length;
            if (menu && revHold && revShown) {
                on = true;
                revR += ((12200 - revR) * 1.9 * VOICE_REV[kk] * (revR < 11800 ? 1 : 0.2)) * dt;
                r = revR;
                thr = 1;
                spd = 0;
                ers = 0.6;
            } else if (menu && !revHold && revR > 4400) {
                on = true;
                revR += (4200 - revR) * 2.6 * dt;
                r = revR;
                thr = 0;
            } else if (menu && pv < 1.7) {
                on = true;
                r = pv < 1.1 ? 5000 + 6800 * (pv / 1.1) : 11800 - 5200 * ((pv - 1.1) / 0.6);
                thr = pv < 1.1 ? 1 : 0;
                spd = 30 + 60 * Math.min(1, pv);
                ers = thr * 0.8;
            }
        }
        if (wait) on = false;
        if (!revHold && !(menu && revR > 4400)) revR = Math.max(4200, Math.min(revR, r));
        double rf = clamp(r / 12000, 0, 1.05);
        cur.set(r * VOICE_MUL[k % VOICE_MUL.length], clamp(thr, 0, 1), t);
        f.getFrequency().setTargetAtTime(v[0] * (0.5 + 0.7 * rf + 0.6 * thr + (ot ? 0.25 : 0)) + tension * 900, t, 0.05);
        g.getGain().setTargetAtTime(on ? LEVEL * (Voice.busy(t) ? 0.45 : 1) * (0.45 + 0.75 * thr) * (0.75 + 0.25 * rf) : 0, t, 0.05);
        ow.getFrequency().setTargetAtTime(2300 + r * 0.36, t, 0.05);
        gw.getGain().setTargetAtTime(on ? v[2] * 0.035 * thr * rf * rf : 0, t, 0.08);
        om.getFrequency().setTargetAtTime(380 + spd * 15, t, 0.05);
        gm.getGain().setTargetAtTime(on ? v[3] * 0.03 * Math.min(1, ers) : 0, t, 0.08);
        master.getGain().setTargetAtTime(volume(), t, 0.05);
        cg.getGain().setTargetAtTime(crowd * 0.055, t, 0.3);
        clg.getGain().setTargetAtTime(crowd * 0.018, t, 0.4);
        cbp.getFrequency().setTargetAtTime(750 + crowd * 600, t, 0.4);
        if (on && prevThr > 0.6 && thr < 0.1 && r > 8800 && Math.random() < v[4]) {
            int n = 1 + (int) (Math.random() * 3);
            for (int i = 0; i < n; i++) pop();
        }
        prevThr = on ? thr : 0;
        // 一陣子沒有聲音要播（暫停、結算、選單）：暫停音訊時鐘，不留雜音、不耗電
        if (on || keep || Voice.busy(t)) {
            audioIdle = 0;
            // iPhone、iPad 接電話、叫出 Siri 或鎖定螢幕後是 "interrupted"，不是 "suspended"；用手把開車不會碰螢幕，要自己叫醒
            if ("running".equals(ac.getState())) resumeT = 0;
            else if (!com.grid2026.bridge.Dom.pageHidden() && (resumeT == 0 || nowMs - resumeT > 500)) {
                resumeT = nowMs;
                WebAudio.resume(ac);
            }
        } else {
            if (audioIdle == 0) audioIdle = nowMs;
            if (nowMs - audioIdle > 1200 && "running".equals(ac.getState())) WebAudio.suspend(ac);
        }
    }
}
