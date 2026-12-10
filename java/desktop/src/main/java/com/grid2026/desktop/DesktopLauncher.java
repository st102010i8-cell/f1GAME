package com.grid2026.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.grid2026.Grid2026Game;
import com.grid2026.util.PlatformBridge;
import com.grid2026.util.Version;

/**
 * 桌面版啟動器（LWJGL3）：開一個 1280×720 可縮放視窗，方便在電腦上快速測試。
 * 執行：./gradlew desktop:run
 *
 * <p>滑鼠點畫面等同單指觸控，所以桌面版也能測觸控按鈕的區域。</p>
 */
public class DesktopLauncher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Grid 2026 " + Version.label());
        config.setWindowedMode(1280, 720);
        config.setResizable(true);
        config.useVsync(true);
        config.setForegroundFPS(0);
        // 4 倍多重取樣抗鋸齒，深度緩衝 24 位元
        config.setBackBufferConfig(8, 8, 8, 8, 24, 0, 4);
        new Lwjgl3Application(new Grid2026Game(PlatformBridge.NONE), config);
    }
}
