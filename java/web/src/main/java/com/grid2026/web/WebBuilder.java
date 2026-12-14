package com.grid2026.web;

import java.io.File;
import org.teavm.tooling.TeaVMProblemRenderer;
import org.teavm.tooling.TeaVMTargetType;
import org.teavm.tooling.TeaVMTool;
import org.teavm.vm.TeaVMOptimizationLevel;

/**
 * 建置程式（在電腦上執行，不會進到網頁裡）：用 TeaVM 把指定的 Java 入口類別編譯成一個 JavaScript 檔。
 * 參數：入口類別、全域啟動函式名稱、輸出檔、release 或 debug（debug 不混淆名稱，方便看錯誤訊息）。
 */
public final class WebBuilder {
    private WebBuilder() {
    }

    public static void main(String[] args) throws Exception {
        String main = args[0], entry = args[1];
        File out = new File(args[2]).getCanonicalFile();
        boolean release = args.length < 4 || !"debug".equals(args[3]);
        out.getParentFile().mkdirs();
        TeaVMTool tool = new TeaVMTool();
        tool.setTargetType(TeaVMTargetType.JAVASCRIPT);
        tool.setMainClass(main);
        tool.setEntryPointName(entry);
        tool.setTargetDirectory(out.getParentFile());
        tool.setTargetFileName(out.getName());
        tool.setOptimizationLevel(release ? TeaVMOptimizationLevel.ADVANCED : TeaVMOptimizationLevel.SIMPLE);
        tool.setObfuscated(release);
        tool.generate();
        if (!tool.getProblemProvider().getSevereProblems().isEmpty()) {
            TeaVMProblemRenderer.describeProblems(tool.getDependencyInfo().getCallGraph(), tool.getProblemProvider(), tool.getLog());
            throw new IllegalStateException("TeaVM build failed");
        }
        System.out.println(out.getName() + ": " + out + " (" + out.length() + " bytes)");
    }
}
