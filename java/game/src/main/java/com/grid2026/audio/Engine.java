package com.grid2026.audio;

import com.grid2026.bridge.Storage;
import com.grid2026.bridge.WebAudio;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.race.Options;
import com.grid2026.save.Settings;

/**
 * 引擎聲與群眾聲（原 js/audio.js）：三個振盪器經失真與低通濾波，加上渦輪嘯叫、電動機高頻、收油回火、群眾的粉紅雜訊。
 * 五個車隊各有自己的聲線（第二振盪器波形與倍率、低頻、濾波、失真、渦輪、電動機、回火機率）。
 *
 * <p>靜音開關存在 grid26.mute（"1" / "0"），音量是設定的 assist.vol（0–100）。瀏覽器只允許在使用者操作中啟動聲音，
 * 所以第一次點擊或按鍵時才建立。沒有聲音要播一陣子（暫停、結算、選單）就暫停音訊時鐘。
 */
public final class Engine {
    private Engine() {
    }

    /** 六種聲線（每個車隊一種）：第二振盪器波形、倍率、低頻量、濾波基準 Hz、失真、渦輪、電動機、回火。 */
    private static final Object[][] VOICE = {{"square", 2.0, 0.5, 900.0, 8.0, 0.15, 0.2, 0.2}, {"sawtooth", 3.0, 0.2, 1750.0, 4.0, 0.5, 0.15, 0.05},
            {"triangle", 2.0, 0.3, 1300.0, 3.0, 0.2, 0.7, 0.0}, {"square", 1.5, 0.8, 740.0, 14.0, 0.1, 0.1, 0.8}, {"sawtooth", 2.5, 0.4, 1100.0, 20.0, 0.3, 0.25, 0.4},
            // 3.4：Solenne Racing——高倍率的三角波（尖銳的高轉金屬聲）、濾波開得最高、渦輪嘯聲明顯、低頻少、偶爾回火
            {"triangle", 4.0, 0.15, 2300.0, 6.0, 0.6, 0.35, 0.15}};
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
    private static WebAudio.Osc o1, o2, o3, ow, om, clfo;
    private static WebAudio.Gain g2, g3, g, master, gw, gm, cg, clg;
    private static WebAudio.Shaper sh;
    private static WebAudio.Filter f, cbp;
    private static WebAudio.Buffer nb;
    private static int team = -1;
    private static double[] v;
    private static double prevThr, audT, audioIdle;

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
        o1 = mk("sawtooth");
        o2 = mk("square");
        o3 = mk("sine");
        g2 = gn(0.6);
        g3 = gn(0.5);
        sh = ac.createWaveShaper();
        f = ac.createBiquadFilter();
        g = gn(0);
        master = gn(1);
        f.setType("lowpass");
        f.getQ().setValue(1.2);
        o1.connect(sh);
        o2.connect(g2);
        g2.connect(sh);
        o3.connect(g3);
        g3.connect(sh);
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
        WebAudio.expose(o1, o2, o3, g3, sh, f, g, gw, gm, cg);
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

    private static void setVoice(int k) {
        Object[] vo = VOICE[k >= 0 && k < VOICE.length ? k : 0];
        team = k;
        v = new double[8];
        for (int i = 1; i < 8; i++) v[i] = (Double) vo[i];
        o2.setType((String) vo[0]);
        g3.getGain().setValue(v[2]);
        WebAudio.curve(sh, distCurve(v[4]));
    }

    private static void pop() {
        if (ac == null) return;
        WebAudio.Source src = ac.createBufferSource();
        WebAudio.Filter bp = ac.createBiquadFilter();
        WebAudio.Gain gg = ac.createGain();
        src.setBuffer(nb);
        bp.setType("bandpass");
        bp.getFrequency().setValue(500 + Math.random() * 900);
        bp.getQ().setValue(0.8);
        gg.getGain().setValue(0.5);
        src.connect(bp);
        bp.connect(gg);
        gg.connect(master);
        src.start(ac.getCurrentTime() + Math.random() * 0.05);
        if (onPop != null) onPop.run();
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
        if (team != Options.team) setVoice(Options.team);
        int k = Options.team;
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
            if (p.shiftCut > 0) thr *= 0.15; // 換檔斷火：聲音短暫降下來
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
        if (!revHold && !(menu && revR > 4400)) revR = Math.max(4200, Math.min(revR, r));
        double f0 = r / 60 * 3 * VOICE_MUL[k % VOICE_MUL.length], rf = clamp(r / 12000, 0, 1.05);
        o1.getFrequency().setTargetAtTime(f0, t, 0.03);
        o2.getFrequency().setTargetAtTime(f0 * v[1] * 1.004, t, 0.03);
        o3.getFrequency().setTargetAtTime(f0 * 0.5, t, 0.03);
        f.getFrequency().setTargetAtTime(v[3] * (0.6 + 0.9 * rf) + thr * 650 + tension * 380, t, 0.05);
        g2.getGain().setTargetAtTime(0.6 + (ot ? 0.35 : 0) + tension * 0.15, t, 0.08);
        g.getGain().setTargetAtTime(on ? 0.028 + 0.062 * thr : 0, t, 0.05);
        ow.getFrequency().setTargetAtTime(2300 + r * 0.36, t, 0.05);
        gw.getGain().setTargetAtTime(on ? v[5] * 0.035 * thr * rf * rf : 0, t, 0.08);
        om.getFrequency().setTargetAtTime(380 + spd * 15, t, 0.05);
        gm.getGain().setTargetAtTime(on ? v[6] * 0.03 * Math.min(1, ers) : 0, t, 0.08);
        master.getGain().setTargetAtTime(volume(), t, 0.05);
        cg.getGain().setTargetAtTime(crowd * 0.055, t, 0.3);
        clg.getGain().setTargetAtTime(crowd * 0.018, t, 0.4);
        cbp.getFrequency().setTargetAtTime(750 + crowd * 600, t, 0.4);
        if (on && prevThr > 0.6 && thr < 0.1 && r > 8800 && Math.random() < v[7]) {
            int n = 1 + (int) (Math.random() * 3);
            for (int i = 0; i < n; i++) pop();
        }
        prevThr = on ? thr : 0;
        // 一陣子沒有聲音要播（暫停、結算、選單）：暫停音訊時鐘，不留雜音、不耗電
        if (on || keep) {
            audioIdle = 0;
            if ("suspended".equals(ac.getState()) && !com.grid2026.bridge.Dom.pageHidden()) WebAudio.resume(ac);
        } else {
            if (audioIdle == 0) audioIdle = nowMs;
            if (nowMs - audioIdle > 1200 && "running".equals(ac.getState())) WebAudio.suspend(ac);
        }
    }
}
