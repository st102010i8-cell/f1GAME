package com.grid2026.teavm;

import com.github.xpenatan.gdx.backends.teavm.config.AssetFileHandle;
import com.github.xpenatan.gdx.backends.teavm.config.TeaBuildConfiguration;
import com.github.xpenatan.gdx.backends.teavm.config.TeaBuilder;
import com.grid2026.util.Version;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.teavm.tooling.TeaVMTool;
import org.teavm.vm.TeaVMOptimizationLevel;

/**
 * 網頁版建置程式（在電腦上執行，不會進到網頁裡）：用 TeaVM 把遊戲的 Java 位元碼轉成 JavaScript。
 * 由 Gradle 的 teavm:buildJavaScript 任務呼叫，輸出到 teavm/build/dist/webapp。
 *
 * <ol>
 *   <li>設定 gdx-teavm：資源資料夾 ../assets、輸出位置、主類別 {@link TeaVMLauncher}。</li>
 *   <li>TeaVM 最佳化等級 ADVANCED、混淆名稱，輸出單一 app.js。</li>
 *   <li>用自己的 index.html（webapp/index.html，含載入畫面）取代預設頁面，並填入版本號與 app.js 大小
 *       （載入畫面用它計算下載進度）。</li>
 * </ol>
 */
public class TeaVMBuilder {
    public static void main(String[] args) throws Exception {
        File dist = new File(args.length > 0 ? args[0] : "build/dist").getCanonicalFile();
        TeaBuildConfiguration conf = new TeaBuildConfiguration();
        conf.assetsPath.add(new AssetFileHandle("../assets"));
        conf.webappPath = dist.getPath();
        conf.htmlTitle = "Grid 2026";
        // 保留預設的啟動圖示：執行期的資源預載會讀它（缺了會卡住），畫面上它被 HTML 載入畫面蓋住
        conf.showLoadingLogo = true;
        TeaBuilder.config(conf);

        TeaVMTool tool = new TeaVMTool();
        tool.setMainClass(TeaVMLauncher.class.getName());
        tool.setOptimizationLevel(TeaVMOptimizationLevel.ADVANCED);
        tool.setObfuscated(true);
        boolean ok = TeaBuilder.build(tool);
        if (!ok) throw new IllegalStateException("TeaVM build failed");

        // 換成自己的 index.html
        Path webapp = dist.toPath().resolve("webapp");
        Path template = new File("webapp/index.html").getCanonicalFile().toPath();
        long appSize = Files.size(webapp.resolve("app.js"));
        String html = new String(Files.readAllBytes(template), StandardCharsets.UTF_8)
                .replace("%VERSION%", Version.label())
                .replace("%APP_SIZE%", Long.toString(appSize));
        Files.write(webapp.resolve("index.html"), html.getBytes(StandardCharsets.UTF_8));
        System.out.println("Grid 2026 " + Version.label() + " web build: " + webapp + " (app.js " + appSize + " bytes)");
    }
}
