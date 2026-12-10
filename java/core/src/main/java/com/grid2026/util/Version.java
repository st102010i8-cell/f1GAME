package com.grid2026.util;

/**
 * 版本號（唯一的來源）。
 *
 * <p>規則沿用原網頁版：主版.功能.修正。Java 改寫版從 3.0.0 開始，
 * 六個階段依序是 3.0.0-alpha.1 … 3.0.0-alpha.6，全部完成才發行 3.0.0。
 * 畫面左下角、網頁載入畫面與桌面版視窗標題都讀這裡。</p>
 */
public final class Version {
    private Version() {}

    /** 目前版本：第 1 階段。 */
    public static final String VERSION = "3.0.0-alpha.1";

    /** 顯示用的字串，例如「v3.0.0-alpha.1」。 */
    public static String label() {
        return "v" + VERSION;
    }
}
