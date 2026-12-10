package com.grid2026.util;

/**
 * 平台橋接介面：core 不能直接碰瀏覽器或桌面視窗，需要平台配合的事情都透過這個介面。
 *
 * <p>網頁版（teavm 模組）實作成呼叫頁面上的 JavaScript，讓 HTML 載入畫面顯示進度並在完成後淡出；
 * 桌面版用 {@link #NONE}（什麼都不做，載入畫面直接畫在遊戲視窗裡）。</p>
 */
public interface PlatformBridge {

    /** 回報載入進度。progress = 0..1，stage = 目前在做的事（中文說明）。 */
    void loadingProgress(float progress, String stage);

    /** 載入完成、第一個遊戲畫面已經畫好。 */
    void loadingDone();

    /** 是否是觸控裝置（手機、平板）：決定一開始要不要顯示觸控按鈕。 */
    boolean isTouchDevice();

    /** 桌面版或測試用：沒有任何平台功能。 */
    PlatformBridge NONE = new PlatformBridge() {
        @Override public void loadingProgress(float progress, String stage) {}
        @Override public void loadingDone() {}
        @Override public boolean isTouchDevice() { return false; }
    };
}
