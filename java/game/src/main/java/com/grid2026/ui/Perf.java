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
 * <p>效能面板（設定「顯示效能資訊」，每個畫面都會顯示）：每秒畫面數、平均與最長的一格（兩格之間的時間）、
 * 每格主執行緒時間（JS：遊戲邏輯加上交給 GPU 的時間）、近 4 秒的畫面時間圖（33 ms 那條線）、
 * 超過 33 ms 的格數（圖裡的與打開面板以來的累計）、比賽時每秒物理步數、繪製次數、三角形數、解析度。
 *
 * <p>動態解析度：比目標（60 FPS 或 FPS 上限）慢一陣子，畫面解析度每次降 10%（最低是畫質本身的一半）；
 * 有餘裕時再升回來。比賽中與選賽道畫面的預覽各自有一個比例。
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
    private static boolean on;
    private static final float[] ring = new float[RING], ringJ = new float[RING];

    // 動態解析度
    private static double dynScale = 1, dynSlow = 0, dynFast = 0, dynT = 0, tpScale = 1;
    private static String dynKey = "";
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

    /** 現在這個畫面用的解析度比例（選賽道畫面的預覽有自己的）。 */
    private static double scaleNow() {
        return "tracks".equals(Game.state) ? tpScale : dynScale;
    }

    private static void applyRenderScale() {
        Gfx.renderScale = scaleNow();
        Gfx.renderer.setPixelRatio(Math.min(Dom.dpr(), Gfx.pixelRatioMax) * Gfx.renderScale);
        Gfx.resize();
        ratio = Gfx.renderer.getPixelRatio();
    }

    /** 每格一開始：比例屬於畫面，換畫面時（例如進出選賽道畫面）先調好再畫，不會畫出空白（原 renderScaleCheck）。 */
    public static void renderScaleCheck() {
        double want = Math.min(Dom.dpr(), Gfx.pixelRatioMax) * scaleNow();
        if (Math.abs(Gfx.renderer.getPixelRatio() - want) > 1e-3) applyRenderScale();
    }

    /** 動態解析度（原 dynResolution）：比賽中（沒暫停、黑幕已淡出）每格呼叫。 */
    public static void dynResolution(double frameMs, double dt, double vsyncMs) {
        if (noDyn == 0) noDyn = "0".equals(Js.query("dynres")) ? 1 : -1; // 測試用：網址加 ?dynres=0 時固定解析度（效能比較）
        if (noDyn > 0) return;
        String key = "tracks".equals(Game.state) ? "tp" : "race";
        if (!key.equals(dynKey)) {
            dynKey = key;
            dynSlow = 0;
            dynFast = 0;
            dynT = 0;
        }
        double cap = Settings.an("fps");
        double target = cap > 0 ? 1000 / cap : Math.max(16.67, vsyncMs);
        dynT += dt;
        if (frameMs > target * 1.2) dynSlow += dt;
        else dynSlow = Math.max(0, dynSlow - dt * 0.5);
        if (frameMs < target * 1.06) dynFast += dt;
        else dynFast = 0;
        if (dynT < 1.5) return;
        double sc = scaleNow();
        // 後照鏡（3.3）：慢的時候先降後照鏡的解析度，有餘裕時主畫面先升回 100% 再升後照鏡
        if ("race".equals(key) && (dynSlow > 1 && com.grid2026.render.Mirror.lower() || dynFast > 4 && sc >= 1 && com.grid2026.render.Mirror.raise())) {
            dynSlow = 0;
            dynFast = 0;
            dynT = 0;
            return;
        }
        if (dynSlow > 1 && sc > 0.5) sc = Math.max(0.5, com.grid2026.util.JsMath.parse(Js.fixed(sc - 0.1, 2)));
        else if (dynFast > 4 && sc < 1) sc = Math.min(1, com.grid2026.util.JsMath.parse(Js.fixed(sc + 0.1, 2)));
        else return;
        if ("tp".equals(key)) tpScale = sc;
        else dynScale = sc;
        applyRenderScale();
        dynSlow = 0;
        dynFast = 0;
        dynT = 0;
    }

    /** 每格一開始（原 perfTick）：每半秒算一次平均，更新面板文字。 */
    public static void tick(double now, double frameMs) {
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
        Dom.El el = Dom.byId("perfHud");
        boolean want = Settings.ab("perf");
        if (want != on) {
            on = want;
            spikes = 0;
            java.util.Arrays.fill(ring, 0);
            java.util.Arrays.fill(ringJ, 0);
        }
        if (on) {
            if (el.isHidden()) el.setHidden(false);
            int win = 0;
            for (float f : ring) if (f > SPIKE) win++;
            boolean race = "race".equals(Game.state) || "results".equals(Game.state);
            Dom.byId("perfTxt").setTextContent(Js.fixed(fps, 0) + " FPS · 平均 " + Js.fixed(ms, 1) + " ms · 最長 " + Js.fixed(max, 1) + " ms\n"
                    + "JS " + Js.fixed(js, 1) + " ms（最長 " + Js.fixed(jsMax, 1) + "）· 超過 33 ms：近 4 秒 " + win + " 格 · 累計 " + spikes + " 格\n"
                    + (race ? "物理 " + Js.fixed(stepsPerSec, 0) + " 步/秒 · " : "") + "繪製 " + calls + " 次 · " + Js.fixed(tris / 1000.0, 0) + "k 三角形 · 解析度 " + Js.fixed(ratio, 2) + "x");
            // 寬度跟著數字變：變了就重新放進畫面（存好的位置靠邊時）
            double w = el.getOffsetWidth();
            if (w != lastW) {
                lastW = w;
                TouchLayout.applyHud();
            }
        } else if (!el.isHidden() && !com.grid2026.input.TouchEdit.on) el.setHidden(true); // 配置編輯器裡以虛線框顯示
    }

    /** 畫完一格之後（原 perfFrame）：這格的時間進環狀緩衝，面板打開時每秒最多重畫 10 次圖。 */
    public static void frame(double now, double frameMs, double jsMs) {
        jsSum += jsMs;
        if (jsMs > jsMaxAcc) jsMaxAcc = jsMs;
        if (!on) return;
        int i = ri;
        ring[i] = (float) frameMs;
        ringJ[i] = (float) jsMs;
        ri = (i + 1) % RING;
        if (frameMs > SPIKE) spikes++;
        if (now - gT < 100) return;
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
