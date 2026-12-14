package com.grid2026.ui;

import com.grid2026.bridge.Dom;

/**
 * 建立網頁內容（index.html 只載入程式，畫面全部由這裡放進去）：字型、整份樣式表（原版 css/style.css 原文）、
 * Java 版自己的少量樣式（版本標籤、預覽版的選單）、比賽畫面的標記（原版 index.html 原文）與暫停、結算、選單畫面。
 */
public final class Page {
    private Page() {
    }

    /** 版本（畫面左下角、更新紀錄）。 */
    public static final String VERSION = "3.2.0-alpha.1";

    /** Java 版另外加的樣式：左下角版本標籤、預覽版選單的下拉選單與分組。 */
    static final String EXTRA = "#j26Ver{position:fixed;z-index:70;left:calc(8px + var(--sal));bottom:calc(4px + var(--sab));font:600 11px var(--f-mono);"
            + "letter-spacing:.06em;color:rgba(232,237,243,.6);pointer-events:none;text-shadow:0 1px 2px rgba(0,0,0,.6)}\n"
            + ".j26panel{max-width:620px;width:100%;margin:auto 0;max-height:100%;overflow:auto}\n"
            + ".j26panel .j26grp{display:grid;grid-template-columns:96px 1fr;gap:8px 12px;align-items:center;margin:10px 0 16px}\n"
            + ".j26panel .j26grp > span{font:600 13px var(--f-body);color:var(--dim)}\n"
            + ".j26panel select{width:100%;padding:10px 12px;border-radius:6px;background:var(--raise);color:var(--ink);border:1px solid var(--rule);font:600 14px var(--f-body);min-height:44px}\n"
            + ".j26panel .note{margin:10px 0 0}\n"
            + "body.compact .j26panel .j26grp{grid-template-columns:76px 1fr;gap:6px 10px;margin:6px 0 10px}\n"
            + "body.compact .j26panel h2{font-size:30px;margin:2px 0 4px}\n";

    /** 放進字型、樣式、標記（啟動時一次）。 */
    public static void build() {
        Dom.title("Grid 2026 方程式賽車");
        Dom.linkCss("https://fonts.googleapis.com/css2?family=Saira+Condensed:wght@500;700;800&family=IBM+Plex+Mono:wght@400;600&display=swap");
        Dom.injectCss("g26style", StyleSheet.css());
        Dom.injectCss("g26java", EXTRA);
        // 載入畫面（原 index.html 的 #veil）放最前面：開機時第一個畫面就蓋著
        Dom.appendHtml(Dom.body(), "<div id=\"veil\" role=\"status\" aria-live=\"polite\"><div class=\"spin\" aria-hidden=\"true\"></div>"
                + "<div id=\"veilT\">載入中…</div><div class=\"vBar\" aria-hidden=\"true\"><i id=\"veilP\"></i></div><div id=\"veilS\" aria-hidden=\"true\"></div></div>");
        Dom.appendHtml(Dom.body(), Markup.race());
        Dom.appendHtml(Dom.body(), Screens.html());
        Dom.appendHtml(Dom.body(), "<div id=\"j26Ver\">v " + VERSION + "</div>");
    }
}
