package com.grid2026.teavm;

import com.github.xpenatan.gdx.backends.teavm.TeaApplication;
import com.github.xpenatan.gdx.backends.teavm.TeaApplicationConfiguration;
import com.grid2026.Grid2026Game;

/**
 * 網頁版啟動器：TeaVM 把這個類別的 main() 轉成 JavaScript 的 main()，由 index.html 呼叫。
 *
 * <ul>
 *   <li>畫布 id = "canvas"；寬高 0 = 自動填滿整個視窗，視窗大小改變（含手機轉向）時自動調整。</li>
 *   <li>usePhysicalPixels：用實體像素畫（Retina 螢幕才清楚）；index.html 會把像素比例上限設為 2，
 *       避免 iPhone 3 倍螢幕畫太多像素而掉格。</li>
 *   <li>不開抗鋸齒以外的額外緩衝；WebGL 1，iPhone / iPad Safari 都支援。</li>
 * </ul>
 */
public class TeaVMLauncher {
    public static void main(String[] args) {
        TeaApplicationConfiguration config = new TeaApplicationConfiguration("canvas");
        config.width = 0;
        config.height = 0;
        config.usePhysicalPixels = true;
        config.antialiasing = true;
        config.showDownloadLogs = false;
        new TeaApplication(new Grid2026Game(new WebBridge()), config);
    }
}
