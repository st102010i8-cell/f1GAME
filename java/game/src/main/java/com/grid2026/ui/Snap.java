package com.grid2026.ui;

import com.grid2026.bridge.Three;
import com.grid2026.render.Gfx;
import org.teavm.jso.JSObject;

/**
 * 換畫面的交叉淡化（原 flSnap、flowCrossfade、flowAfterDraw）：畫完一格後把畫面在 GPU 上複製成貼圖，
 * 在它底下換場景，再讓這張快照在新畫面上淡出——中間不會有黑畫面或空畫面。淡化中又要換畫面時，
 * 複製的是半透明的那一格，所以仍然連續。
 */
public final class Snap {
    private Snap() {
    }

    private static JSObject S;
    private static boolean shown;
    private static Runnable pendFn;
    private static double pendFade;
    private static Flow.Chan ch;

    static void init() {
        S = Three.snapInit();
        ch = Flow.chan("snap", false);
        Flow.set(ch, 0);
    }

    /** 快照的 JS 物件（亮度量測共用它的貼圖）。 */
    static JSObject obj() {
        return S;
    }

    /** 快照正蓋在畫面上淡出。 */
    static boolean shown() {
        return shown;
    }

    static boolean pending() {
        return pendFn != null;
    }

    /** 畫完這一格後換畫面（fn 在快照底下執行），快照用 fade 秒淡出。 */
    public static void crossfade(Runnable fn, double fade) {
        if (pendFn != null) {
            pendFn = fn;
            return;
        }
        pendFn = fn;
        pendFade = fade > 0 ? fade : 0.2;
    }

    /** 每畫完一格：先蓋上還在淡出的快照，再處理這一格之前要求的交叉淡化。 */
    public static void afterDraw() {
        if (S == null) return;
        if (shown && ch.o > 0.002) Three.snapDraw(S, Gfx.renderer, ch.o);
        Runnable fn = pendFn;
        if (fn == null) return;
        pendFn = null;
        boolean ok = Three.snapCopy(S, Gfx.renderer);
        shown = ok;
        Flow.set(ch, ok ? 1 : 0);
        fn.run();
        if (ok) Flow.anim(ch, 0, 0, 0, pendFade, 0, () -> shown = false);
    }
}
