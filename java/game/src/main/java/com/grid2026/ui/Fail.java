package com.grid2026.ui;

import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;

/**
 * 出錯時的畫面（3.5.2）：
 * <ul>
 *   <li>啟動或載入失敗：顯示在載入黑幕（#veil）裡。沒有 WebGL、啟動時出錯、必要的載入步驟出錯或一直沒完成，都到這裡，不會一直轉圈。</li>
 *   <li>遊戲中途 3D 中斷（webglcontextlost）：另一層提示（#glLost），比賽自動暫停；恢復後收起，等不到就提供重新載入。</li>
 * </ul>
 * 全部直接操作網頁元素，不依賴畫面迴圈（出錯時 {@link Loader#tick} 與 Main.frame 可能還沒開始跑）；不讀寫任何存檔。
 */
public final class Fail {
    private Fail() {
    }

    /** 錯誤畫面正在顯示（載入黑幕裡的那一種）。 */
    private static boolean shown;
    /** 3D 畫面中斷中（還沒恢復）。 */
    private static boolean lost;
    private static int lostTimer;
    /** 測試用的網址參數 ?fail=…（見 {@link #sim}）。 */
    private static String simK;

    public static boolean shown() {
        return shown;
    }

    /** 3D 畫面中斷中：畫面迴圈整個停住（比賽時間、載入步驟都不前進）。 */
    public static boolean lost() {
        return lost;
    }

    /** 黑幕與中斷提示用的標記（Page.build 放進網頁）。 */
    static String veilHtml() {
        return "<div id=\"veilF\" hidden><p id=\"veilM\"></p><div class=\"fBtns\"><button class=\"btn\" type=\"button\" id=\"veilMenu\" hidden>回主選單</button>"
                + "<button class=\"btn\" type=\"button\" id=\"veilRetry\">重試</button><a class=\"mini-btn\" id=\"veilClassic\" href=\"classic/\" hidden>改用經典版</a></div>"
                + "<details id=\"veilD\"><summary>錯誤細節</summary><pre id=\"veilE\"></pre></details></div>";
    }

    static String lostHtml() {
        return "<div id=\"glLost\" role=\"alertdialog\" aria-labelledby=\"glLostT\" hidden><div class=\"spin\" id=\"glLostS\" aria-hidden=\"true\"></div><div id=\"glLostT\">3D 畫面中斷</div>"
                + "<p id=\"glLostM\"></p><div class=\"fBtns\"><button class=\"btn\" type=\"button\" id=\"glLostR\" hidden>重新載入頁面</button></div></div>";
    }

    static final String CSS = "#veil.fail{touch-action:auto;overflow:auto;letter-spacing:.02em;justify-content:flex-start;padding:max(16px,var(--sat)) max(20px,var(--sar)) max(16px,var(--sab)) max(20px,var(--sal));box-sizing:border-box}\n"
            + "#veil.fail::before,#veil.fail::after{content:'';margin:auto}\n"
            + "#veil.fail .spin,#veil.fail .vBar,#veil.fail #veilS{display:none}\n"
            + "#veil.fail #veilT{font:800 22px/1.3 var(--f-body);color:var(--ink)}\n"
            + "#veilF:not([hidden]){display:flex;flex-direction:column;align-items:center;gap:14px;width:min(560px,100%)}\n"
            + "#veilF p,#glLost p{margin:0;font:400 14px/1.7 var(--f-body);color:#b8c3cf;text-align:center;white-space:pre-line;letter-spacing:0;max-width:560px}\n"
            + ".fBtns{display:flex;flex-wrap:wrap;gap:10px;justify-content:center;align-items:center}\n"
            + ".fBtns .btn{width:auto;min-width:150px;min-height:44px;padding:10px 26px;font-size:16px;margin:0}\n"
            + ".fBtns .mini-btn{min-height:44px;padding:0 18px;display:inline-flex;align-items:center;text-decoration:none}\n.fBtns [hidden]{display:none!important}\n"
            + "#veilF details{width:100%;font:500 12px/1.5 var(--f-body);letter-spacing:0;color:#8b97a5}\n#veilF summary{cursor:pointer;text-align:center;padding:8px;min-height:28px}\n"
            + "#veilF pre{margin:4px 0 0;max-height:34vh;overflow:auto;-webkit-user-select:text;user-select:text;white-space:pre-wrap;word-break:break-word;text-align:left;font:500 11px/1.5 var(--f-mono);color:#aab5c1;"
            + "background:rgba(255,255,255,.05);border-radius:8px;padding:10px 12px}\n"
            + "#glLost{position:fixed;inset:0;z-index:98;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:14px;background:rgba(9,12,16,.88);padding:20px;box-sizing:border-box}\n"
            + "#glLost[hidden]{display:none}\n#glLost .spin{width:30px;height:30px;border-radius:50%;border:3px solid rgba(232,237,243,.16);border-top-color:var(--signal);animation:veilSpin .8s linear infinite}\n"
            + "#glLost .spin[hidden]{display:none}\n#glLostT{font:800 22px/1.3 var(--f-body);color:var(--ink)}\n";

    /** 按鈕（Page.build 之後一次）。 */
    static void install() {
        Dom.on(Dom.byId("veilRetry"), "click", e -> Js.reload(), true);
        Dom.on(Dom.byId("glLostR"), "click", e -> Js.reload(), true);
        Dom.byId("veilClassic").setAttribute("href", Page.classicHref());
    }

    // ================= 啟動、載入失敗 =================
    /** 完全沒有 WebGL：不提供經典版（它也需要 WebGL）。 */
    public static void noWebgl() {
        show("無法啟動 3D 畫面", "這個瀏覽器現在沒有提供 WebGL（3D 繪圖），遊戲無法執行。可以試試：\n開啟瀏覽器設定裡的「硬體加速／圖形加速」後重新開啟瀏覽器、更新瀏覽器，\n或換一個瀏覽器、換一台裝置。",
                "WebGL：取得不到 webgl2 或 webgl", null, false, null);
    }

    /** 啟動時出錯（WebGL 可以用）：at = 做到哪裡。 */
    public static void boot(String at, Throwable e) {
        show("遊戲啟動失敗", "啟動到「" + at + "」時發生錯誤。請先重試；如果一直失敗，可以先改用經典版（設定與排行榜共用）。\n你的設定、存檔與排行榜都沒有被更動。", "步驟：" + at, e, true, null);
    }

    /**
     * 載入步驟出錯或逾時：step = 步驟名稱，late = 逾時（不是錯誤），back = 「回主選單」要做的事（沒有時 null），boot = 開機的那一次。
     */
    static void step(String step, boolean late, Throwable e, Runnable back, boolean boot) {
        show(boot ? "遊戲啟動失敗" : "載入失敗", (late ? "「" + step + "」超過 " + (int) Loader.LIMIT + " 秒沒有進展。" : "「" + step + "」發生錯誤。")
                + (back != null ? "可以回主選單再試一次，或重新載入頁面。" : "請先重試；如果一直失敗，可以先改用經典版（設定與排行榜共用）。") + "\n你的設定、存檔與排行榜都沒有被更動。",
                "步驟：" + step + (late ? "（逾時）" : ""), e, true, back);
    }

    private static void show(String title, String msg, String detail, Throwable e, boolean classic, Runnable back) {
        if (shown) return; // 只留第一個錯誤（後面的通常是它引起的）
        shown = true;
        String err = e == null ? "" : text(e);
        Js.error("[fail] " + title + " · " + detail + (err.isEmpty() ? "" : "\n" + err));
        if (Dom.byId("veilF") == null) Page.build(); // 連網頁內容都還沒放進去就出錯
        Dom.El v = Dom.byId("veil"), menu = Dom.byId("veilMenu");
        v.getStyle().setProperty("opacity", "");
        v.getClassList().add("fail");
        v.setHidden(false);
        Dom.byId("veilT").setTextContent(title);
        Dom.byId("veilM").setTextContent(msg);
        Dom.byId("veilE").setTextContent("Grid 2026 v" + Page.VERSION + "\n" + detail + (err.isEmpty() ? "" : "\n" + err) + "\n" + Js.userAgent());
        Dom.byId("veilD").setOpen(false);
        Dom.El retry = Dom.byId("veilRetry"); // 可以回主選單時那個是主要的按鈕
        retry.setTextContent(back != null ? "重新載入頁面" : "重試");
        retry.setClassName(back != null ? "mini-btn" : "btn");
        Dom.byId("veilClassic").setHidden(!classic);
        menu.setHidden(back == null);
        onMenu = back;
        if (back != null && !menuBound) {
            menuBound = true;
            Dom.on(menu, "click", ev -> toMenu(), true);
        }
        Dom.byId("veilF").setHidden(false);
        Dom.focusNoScroll(back != null ? menu : retry);
    }

    private static Runnable onMenu;
    private static boolean menuBound;

    /** 「回主選單」：收起錯誤內容（黑幕留著，接著載入車庫），換畫面的鎖與「比賽先不跑」都放開。 */
    private static void toMenu() {
        Runnable f = onMenu;
        if (!shown || f == null) return;
        onMenu = null;
        shown = false;
        Dom.byId("veilF").setHidden(true);
        Dom.byId("veil").getClassList().remove("fail");
        Loader.release();
        f.run();
    }

    /** 錯誤的文字：訊息加上呼叫堆疊（JavaScript 丟出的錯誤也有）。 */
    private static String text(Throwable e) {
        String m = e.getMessage(), s = Js.stack(e);
        if (m == null) m = String.valueOf(e);
        if (m.startsWith("(JavaScript) ")) m = m.substring(13);
        return s == null || s.isEmpty() ? m : s.contains(m) ? s : m + "\n" + s;
    }

    // ================= 3D 畫面中斷 =================
    /** 開始聽 #gl 的 WebGL 中斷與恢復（渲染器建好之後一次）。Three.js 會在恢復時重新上傳貼圖與模型。 */
    public static void watchContext() {
        Dom.El gl = Dom.byId("gl");
        Dom.on(gl, "webglcontextlost", e -> {
            e.preventDefault(); // 沒有這一行瀏覽器不會嘗試恢復
            contextLost();
        }, false);
        Dom.on(gl, "webglcontextrestored", e -> contextBack(), false);
    }

    private static void contextLost() {
        if (lost || shown) return;
        lost = true;
        boolean race = Game.inRace();
        if (race && !Game.paused()) Game.pause(true);
        Engine.pageHidden(true);
        Dom.byId("glLostM").setTextContent("瀏覽器停止了 3D 繪圖（顯示卡忙碌、記憶體不足或切換應用程式時可能發生）。" + (race ? "比賽已經暫停，" : "") + "正在等它恢復…");
        Dom.byId("glLostS").setHidden(false);
        Dom.byId("glLostR").setHidden(true);
        Dom.byId("glLost").setHidden(false);
        lostTimer = Js.timeout(() -> {
            if (!lost) return;
            Dom.byId("glLostM").setTextContent("3D 畫面一直沒有恢復。請重新載入頁面（" + (Game.inRace() ? "這一場比賽的進度不會保留；" : "") + "設定、存檔與排行榜都在）。");
            Dom.byId("glLostS").setHidden(true);
            Dom.byId("glLostR").setHidden(false);
            Dom.focusNoScroll(Dom.byId("glLostR"));
        }, 10000);
    }

    private static void contextBack() {
        if (!lost) return;
        lost = false;
        com.grid2026.render.Gfx.restored(); // 影子貼圖要重新建立
        Dom.clearTimeout(lostTimer);
        Dom.byId("glLost").setHidden(true);
        Engine.pageHidden(false);
        com.grid2026.Main.resetClock();
        Perf.restart();
        Game.toast(Game.inRace() ? "3D 畫面已恢復 · 按「繼續比賽」接著跑" : "3D 畫面已恢復");
    }

    // ================= 測試用 =================
    /**
     * 測試用的網址參數（一般遊玩不會用到）：?fail=nogl 沒有 WebGL、init 渲染器建立失敗、track 開機的賽道步驟出錯、garage 車庫步驟出錯、
     * hang 編譯材質一直沒完成、font 字型一直沒好、race 進比賽時建立賽道出錯、racehang 進比賽時一直沒完成。
     */
    static boolean sim(String k) {
        if (simK == null) {
            String q = Js.query("fail");
            simK = q == null ? "" : q;
        }
        return !simK.isEmpty() && simK.equals(k);
    }

    public static boolean simNoGl() {
        return sim("nogl");
    }

    /** 啟動時的模擬錯誤：真的從 JavaScript 丟出來（和沒有 WebGL 時 Three.js 丟的一樣）。 */
    public static void simInit() {
        if (sim("init")) Js.throwError("Error creating WebGL context.（測試）");
    }
}
