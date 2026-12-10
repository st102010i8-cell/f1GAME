package com.grid2026.teavm;

import com.grid2026.util.PlatformBridge;
import org.teavm.jso.JSBody;

/**
 * 網頁版的平台橋接：用 TeaVM 的 @JSBody 直接呼叫頁面上的 JavaScript。
 *
 * <ul>
 *   <li>載入進度 → index.html 裡的 {@code window.gridLoading(p, stage)}，更新 HTML 載入畫面（可顯示中文）。</li>
 *   <li>載入完成 → {@code window.gridLoaded()}，載入畫面淡出。</li>
 *   <li>是否為觸控裝置 → 看瀏覽器有沒有觸控點（iPad 的 Safari 會假裝是 Mac，所以用 maxTouchPoints 判斷）。</li>
 * </ul>
 */
public final class WebBridge implements PlatformBridge {

    @JSBody(params = {"p", "stage"}, script = "if (window.gridLoading) window.gridLoading(p, stage);")
    private static native void jsProgress(float p, String stage);

    @JSBody(script = "if (window.gridLoaded) window.gridLoaded();")
    private static native void jsDone();

    @JSBody(script = "return ('ontouchstart' in window) || (navigator.maxTouchPoints > 0);")
    private static native boolean jsTouch();

    @Override
    public void loadingProgress(float progress, String stage) {
        jsProgress(progress, stage);
    }

    @Override
    public void loadingDone() {
        jsDone();
    }

    @Override
    public boolean isTouchDevice() {
        return jsTouch();
    }
}
