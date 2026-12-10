package com.grid2026.phys.web;

import java.io.File;
import org.teavm.tooling.TeaVMProblemRenderer;
import org.teavm.tooling.TeaVMTargetType;
import org.teavm.tooling.TeaVMTool;
import org.teavm.vm.TeaVMOptimizationLevel;

/**
 * 建置程式（在電腦上執行）：用 TeaVM 把 {@link CoreExports}（及 physics 模組）編譯成單一 JavaScript 檔 js/core-java.js。
 * 輸出是 UMD 格式，瀏覽器載入後在全域放一個 gridCoreMain 函式，corebridge.js 呼叫它來啟動核心。
 */
public class CoreJsBuilder {
    public static void main(String[] args) throws Exception {
        File out = new File(args[0]).getCanonicalFile();
        TeaVMTool tool = new TeaVMTool();
        tool.setTargetType(TeaVMTargetType.JAVASCRIPT);
        tool.setMainClass(CoreExports.class.getName());
        tool.setEntryPointName("gridCoreMain");
        tool.setTargetDirectory(out.getParentFile());
        tool.setTargetFileName(out.getName());
        tool.setOptimizationLevel(TeaVMOptimizationLevel.ADVANCED);
        tool.setObfuscated(true);
        tool.generate();
        if (!tool.getProblemProvider().getSevereProblems().isEmpty()) {
            TeaVMProblemRenderer.describeProblems(tool.getDependencyInfo().getCallGraph(), tool.getProblemProvider(), tool.getLog());
            throw new IllegalStateException("TeaVM build failed");
        }
        System.out.println("core-java.js: " + out + " (" + out.length() + " bytes)");
    }
}
