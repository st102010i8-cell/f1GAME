package com.grid2026.ui;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Three;
import com.grid2026.input.TouchLayout;
import com.grid2026.render.Gfx;
import com.grid2026.save.Settings;

/**
 * 效能面板與動態解析度（移植自原 js/main.js 的 PERF、perfTick、perfFrame、dynResolution）。
 *
 * <p>效能面板（設定「顯示效能資訊」）：比賽與計時賽進行中顯示；選單、設定、暫停、結算要另外打開「選單也顯示效能資訊」（3.5.2），
 * 那時放在不蓋住車隊與賽道清單的地方。數字每半秒算一次，面板關著也照算（設定畫面右上角用同一個數字）。內容：每秒畫面數、平均與最長的一格（兩格之間的時間）、
 * 每格主執行緒時間（JS：遊戲邏輯加上交給 GPU 的時間）、近 4 秒的畫面時間圖（33 ms 那條線）、
 * 超過 33 ms 的格數（圖裡的與打開面板以來的累計）、比賽時每秒物理步數、繪製次數、三角形數、解析度。
 *
 * <p>動態解析度：比目標（60 FPS 或 FPS 上限）慢一陣子，畫面解析度每次降 10%（慢很多時 20%；最低到哪裡見 Gfx.scaleMin）；
 * 有餘裕時再升回來，升了馬上又變慢的話，下次多等一倍的時間再試，畫面不會忽清忽糊。比賽中、車庫與選賽道畫面的預覽各自有一個比例。
 */
public final class Perf {
    private Perf() {
    }

    /** 超過這麼多毫秒算一次卡頓（33 ms 加 1 ms 給 30 FPS 上限時的計時抖動）。 */
    private static final double SPIKE = 34;
    private static final int RING = 240;
    private static double fps, ms, max, js, jsMax, stepsPerSec, ratio = 1;
    private static int calls, tris;
    private static int n, steps, spikes, ri;
    private static double t0, msSum, maxAcc, jsSum, jsMaxAcc, gT, lastW = -1;
    /** on = 設定打開；has = 面板已經寫過完整內容；skip = 下一格不列入統計。 */
    private static boolean on, has, skip;
    private static final float[] ring = new float[RING], ringJ = new float[RING];

    // 動態解析度
    private static double dynScale = 1, dynSlow = 0, dynFast = 0, dynT = 0, tpScale = 1, garScale = 1;
    /** 要順暢多久才試著升回解析度（秒）；upT = 上次升回來之後過了多久。 */
    private static double upWait = 4, upT = 1e9;
    private static String dynKey = "";
    /**
     * 降解析度有沒有用（4.0.0-alpha.76）：0 = 還沒降；1 = 正在降（from = 開始降之前每格幾毫秒、fromSc、fromMir = 那時的比例）；
     * 2 = 降到底也沒有變快，升回原本的比例再量一次確認（low = 降到底時每格幾毫秒、lowSc、lowMir）；3 = 確認有用，不再試；
     * 4 = 確認沒有用（手機的省電模式固定 30 FPS、或慢的是處理器），holdT 秒內不再降。
     */
    private static int probe;
    private static double from, fromSc, fromMir, low, lowSc, lowMir, holdT, hold = 120;
    /** 最近約半秒的平均每格毫秒數（NaN = 重新開始量）。 */
    private static double avg = Double.NaN;
    private static int noDyn;

    /** 物理跑了幾步（runPhysics 每次呼叫）。 */
    public static void addSteps(int k) {
        steps += k;
    }

    /** 畫完一格之後記下繪製次數與三角形數（原 draw）。 */
    public static void afterDraw() {
        calls = Three.drawCalls(Gfx.renderer) + com.grid2026.render.Mirror.calls(); // 加上後照鏡（3.3）
        tris = Three.triangles(Gfx.renderer);
    }

    /** 現在這個畫面用的解析度比例（車庫與選賽道畫面的預覽有自己的）。 */
    private static double scaleNow() {
        return "tracks".equals(Game.state) ? tpScale : Game.onMenu() ? garScale : dynScale;
    }

    private static void applyRenderScale() {
        Gfx.renderScale = scaleNow();
        Gfx.renderer.setPixelRatio(Gfx.ratioBase() * Gfx.renderScale);
        Gfx.resize();
        ratio = Gfx.renderer.getPixelRatio();
    }

    /** 每格一開始：比例屬於畫面，換畫面時（例如進出選賽道畫面）先調好再畫，不會畫出空白（原 renderScaleCheck）。 */
    public static void renderScaleCheck() {
        double want = Gfx.ratioBase() * scaleNow();
        if (Math.abs(Gfx.renderer.getPixelRatio() - want) > 1e-3) applyRenderScale();
    }

    /** 動態解析度（原 dynResolution）：比賽中（沒暫停、黑幕已淡出）每格呼叫。 */
    public static void dynResolution(double frameMs, double dt) {
        if (noDyn == 0) noDyn = "0".equals(Js.query("dynres")) || Bench.on() ? 1 : -1; // 測試用：網址加 ?dynres=0 時固定解析度（效能比較）
        if (noDyn > 0) return;
        String key = "tracks".equals(Game.state) ? "tp" : Game.onMenu() ? "gar" : "race";
        if (!key.equals(dynKey)) {
            dynKey = key;
            dynSlow = 0;
            dynFast = 0;
            dynT = "gar".equals(key) ? -3 : 0; // 剛進車庫還在準備貼圖，先不算
            upWait = 4;
            upT = 1e9;
            if (probe != 4) probe = 0;
            avg = Double.NaN;
        }
        double cap = Settings.an("fps");
        // 目標不看量到的螢幕更新間隔：畫面一直只有 30 FPS 時，量到的也是 33 ms，會以為螢幕就是這樣而永遠不降（4.0.0-alpha.76）
        double target = cap > 0 ? 1000 / cap : 16.67;
        dynT += dt;
        upT += dt;
        if (frameMs > target * 1.2) dynSlow += dt;
        else dynSlow = Math.max(0, dynSlow - dt * 0.5);
        if (frameMs < target * 1.06) dynFast += dt;
        else dynFast = 0;
        if (holdT > 0) holdT -= dt;
        if (dynT > 0.5) { // 剛換解析度的半秒不算
            avg = Double.isNaN(avg) ? frameMs : avg + (frameMs - avg) * Math.min(1, dt / 0.6);
        }
        if (dynT < 1.5) return;
        double sc = scaleNow();
        boolean race = "race".equals(key);
        if (probe == 2) { // 升回去之後：真的變慢就回到降過的比例，不然以後就維持清楚的畫面
            if (avg > low * 1.1) {
                probe = 3;
                if (race) com.grid2026.render.Mirror.scale(lowMir);
                setScale(key, lowSc);
            } else {
                probe = 4;
                holdT = hold;
                hold = Math.min(600, hold * 2);
                settle();
            }
            return;
        }
        if (probe == 4 && holdT <= 0) probe = 0;
        double lo = Gfx.scaleMin();
        boolean slow = dynSlow > 1 && probe != 4;
        if (slow && probe == 0) {
            probe = 1;
            from = avg;
            fromSc = sc;
            fromMir = com.grid2026.render.Mirror.scale();
        }
        // 後照鏡（3.3）：慢的時候先降後照鏡的解析度，有餘裕時主畫面先升回 100% 再升後照鏡
        if (race && (slow && com.grid2026.render.Mirror.lower() || dynFast > upWait && sc >= 1 && com.grid2026.render.Mirror.raise())) {
            settle();
            return;
        }
        if (slow && sc > lo) {
            sc = Math.max(lo, com.grid2026.util.JsMath.parse(Js.fixed(sc - (frameMs > target * 1.6 ? 0.2 : 0.1), 2)));
            if (upT < 12) upWait = Math.min(60, upWait * 2);
        } else if (slow && probe == 1) { // 已經降到底了還是慢：跟開始時比，看有沒有用
            if (avg < from * 0.9) {
                probe = 3;
                return;
            }
            probe = 2;
            low = avg;
            lowSc = sc;
            lowMir = com.grid2026.render.Mirror.scale();
            if (race) com.grid2026.render.Mirror.scale(fromMir);
            sc = fromSc;
        } else if (dynFast > upWait && sc < 1) {
            sc = Math.min(1, com.grid2026.util.JsMath.parse(Js.fixed(sc + 0.1, 2)));
            upT = 0;
            if (probe == 1) probe = 0;
        } else return;
        setScale(key, sc);
    }

    private static void setScale(String key, double sc) {
        if ("tp".equals(key)) tpScale = sc;
        else if ("gar".equals(key)) garScale = sc;
        else dynScale = sc;
        applyRenderScale();
        settle();
    }

    /** 剛換過比例：重新開始量。 */
    private static void settle() {
        dynSlow = 0;
        dynFast = 0;
        dynT = 0;
        avg = Double.NaN;
    }

    /** 從背景分頁切回來、3D 中斷恢復：重新開始算，停住的時間不算進去（3.5.2）。 */
    public static void restart() {
        t0 = 0;
        skip = true;
    }

    /** 每秒畫面數（設定畫面與效能面板用同一個數字、同一種寫法）；剛開始還沒有數字時是「—」。 */
    public static String fpsText() {
        return fps > 0 ? Js.fixed(fps, 0) : "—";
    }

    /**
     * 效能面板現在要不要顯示、放哪裡（3.5.2）：比賽進行中放在玩家擺的位置（沒擺過 = 左側中間）；
     * 其他畫面預設不顯示，打開「選單也顯示效能資訊」時加上 pm 這個 class（固定放中間下方或最上緣，見 Page 的樣式）。配置編輯器裡由編輯器決定。
     */
    private static void place(Dom.El el) {
        if (com.grid2026.input.TouchEdit.on) {
            if (el.getClassList().contains("pm")) el.getClassList().remove("pm");
            return;
        }
        boolean want = Settings.ab("perf");
        boolean play = Game.inRace() && !Game.paused() && !SettingsView.isOpen() && !Dom.body().getClassList().contains("ovOpen");
        boolean vis = want && (play || Settings.ab("perfMenu")) && !Podium.busy(); // 3.7：頒獎典禮不顯示
        if (el.getClassList().contains("pm") == play) {
            el.getClassList().toggle("pm", !play);
            lastW = -1;
            if (vis && !el.isHidden()) TouchLayout.applyHud();
        }
        if (el.isHidden() == vis) {
            el.setHidden(!vis);
            if (vis) {
                if (!has) Dom.byId("perfTxt").setTextContent(fpsText() + " FPS");
                TouchLayout.applyHud();
            }
        }
    }

    /** 每格一開始（原 perfTick）：每半秒算一次平均，更新面板文字。 */
    public static void tick(double now, double frameMs) {
        place(Dom.byId("perfHud"));
        if (t0 == 0) { // 第一格、或剛從背景回來：從現在開始算
            t0 = now;
            n = 0;
            msSum = maxAcc = jsSum = jsMaxAcc = 0;
            steps = 0;
            return;
        }
        n++;
        msSum += frameMs;
        if (frameMs > maxAcc) maxAcc = frameMs;
        if (now - t0 < 500) return;
        double sec = (now - t0) / 1000;
        fps = n / sec;
        ms = msSum / Math.max(1, n);
        max = maxAcc;
        js = jsSum / Math.max(1, n);
        jsMax = jsMaxAcc;
        stepsPerSec = steps / sec;
        n = 0;
        msSum = 0;
        maxAcc = 0;
        jsSum = 0;
        jsMaxAcc = 0;
        steps = 0;
        t0 = now;
        SettingsView.stat(fpsText());
        Dom.El el = Dom.byId("perfHud");
        boolean want = Settings.ab("perf");
        if (want != on) {
            on = want;
            spikes = 0;
            java.util.Arrays.fill(ring, 0);
            java.util.Arrays.fill(ringJ, 0);
        }
        if (on && !el.isHidden()) {
            has = true;
            int win = 0;
            for (float f : ring) if (f > SPIKE) win++;
            boolean race = "race".equals(Game.state) || "results".equals(Game.state);
            Dom.byId("perfTxt").setTextContent(fpsText() + " FPS · 平均 " + Js.fixed(ms, 1) + " ms · 最長 " + Js.fixed(max, 1) + " ms\n"
                    + "JS " + Js.fixed(js, 1) + " ms（最長 " + Js.fixed(jsMax, 1) + "）· 超過 33 ms：近 4 秒 " + win + " 格 · 累計 " + spikes + " 格\n"
                    + (race ? "物理 " + Js.fixed(stepsPerSec, 0) + " 步/秒 · " : "") + "繪製 " + calls + " 次 · " + Js.fixed(tris / 1000.0, 0) + "k 三角形 · 解析度 " + Js.fixed(ratio, 2) + "x");
            // 寬度跟著數字變：變了就重新放進畫面（存好的位置靠邊時）
            double w = el.getOffsetWidth();
            if (w != lastW) {
                lastW = w;
                TouchLayout.applyHud();
            }
        }
    }

    /** 畫完一格之後（原 perfFrame）：這格的時間進環狀緩衝，面板打開時每秒最多重畫 10 次圖。 */
    public static void frame(double now, double frameMs, double jsMs) {
        jsSum += jsMs;
        if (jsMs > jsMaxAcc) jsMaxAcc = jsMs;
        if (skip) { // 剛從背景回來的那一格（包含停住的時間）不進圖
            skip = false;
            return;
        }
        if (!on) return;
        int i = ri;
        ring[i] = (float) frameMs;
        ringJ[i] = (float) jsMs;
        ri = (i + 1) % RING;
        if (frameMs > SPIKE) spikes++;
        if (now - gT < 100 || Dom.byId("perfHud").isHidden()) return;
        gT = now;
        Dom.El cv = Dom.byId("perfGraph");
        Canvas2D.Ctx c = Canvas2D.ctx(cv);
        int W = cv.getWidth(), H = cv.getHeight();
        double sx = (double) W / RING, sy = H / 50.0;
        c.clearRect(0, 0, W, H);
        c.setFillStyle("rgba(232,237,243,.18)");
        c.fillRect(0, H - 16.7 * sy, W, 1);
        c.setFillStyle("rgba(255,90,90,.85)");
        c.fillRect(0, H - 33 * sy, W, 2);
        for (int k = 0; k < RING; k++) {
            int j = (ri + k) % RING;
            double f = ring[j], jv = ringJ[j];
            if (f == 0) continue;
            double x = k * sx;
            c.setFillStyle(f > SPIKE ? "#ff5a5a" : "#5fd08a");
            double h = Math.min(H, f * sy);
            c.fillRect(x, H - h, Math.max(1, sx - 0.5), h);
            c.setFillStyle("rgba(242,179,61,.9)");
            double hj = Math.min(H, jv * sy);
            c.fillRect(x, H - hj, Math.max(1, sx - 0.5), Math.max(1, hj * 0.08) + 1);
        }
    }

    /** 給測試讀：面板是否打開、目前的解析度比例。 */
    public static String debug() {
        return "{\"on\":" + on + ",\"fps\":" + Js.fixed(fps, 1) + ",\"ms\":" + Js.fixed(ms, 2) + ",\"mirrorScale\":" + com.grid2026.render.Mirror.scale() + ",\"scale\":" + dynScale + ",\"ratio\":" + ratio + ",\"calls\":" + calls + ",\"tris\":" + tris + "}";
    }
}
