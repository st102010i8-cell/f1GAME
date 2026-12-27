package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.util.Ver;

/**
 * 更新檢查（4.0.0-alpha.2）：在選單時讀網站上的 version.json（不走瀏覽器快取），有比現在新的版本就在畫面上方顯示「有新版本」。
 * <ul>
 *   <li>進選單時檢查一次，之後停在選單每 10 分鐘一次；比賽、結算、頒獎時不檢查也不顯示。</li>
 *   <li>按「立即更新」先把首頁重新抓一次再重新載入；首頁載入程式時帶版本號（?v=…，見 web/build.gradle），不會再配到舊的程式。</li>
 *   <li>離線、讀不到、用檔案直接開啟（單檔版）時什麼都不做；不讀寫任何存檔。</li>
 * </ul>
 */
final class Update {
    private Update() {
    }

    /** 停在選單時多久檢查一次（毫秒）。 */
    private static final double EVERY = 600000;
    /** 按過「立即更新」的版本（只在這個分頁記得）：重新載入後還是舊版，就改成請玩家稍後再試。 */
    private static final String KEY = "grid26.update";

    private static double next;
    /** 網站上比較新的版本（沒有時 null）、玩家按掉的版本。 */
    private static String found, closed;
    private static boolean busy;
    /** 4.0.0-alpha.78：存不進去（封鎖了網站資料、空間滿了）時也用這一條提醒；saveTold = 玩家按掉了，這次開著網頁就不再提醒。 */
    private static boolean noSave, saveTold, saveOn;
    private static double saveNext;

    static String html() {
        return "<div id=\"upd\" role=\"status\" hidden><span id=\"updM\"></span><button type=\"button\" id=\"updGo\">立即更新</button>"
                + "<button type=\"button\" id=\"updX\" aria-label=\"先不更新\">✕</button></div>";
    }

    static final String CSS = "#upd{position:fixed;z-index:60;left:50%;top:calc(8px + var(--sat));transform:translateX(-50%);display:flex;align-items:center;gap:10px;box-sizing:border-box;max-width:calc(100vw - 24px);"
            + "padding:6px 6px 6px 16px;border-radius:12px;background:rgba(14,20,28,.96);border:1px solid var(--signal);box-shadow:0 6px 24px rgba(0,0,0,.5);color:var(--ink);font:600 14px/1.35 var(--f-body)}\n"
            + "#upd[hidden],#upd [hidden],body.ovOpen #upd{display:none}\n#updM b{color:var(--signal);font-family:var(--f-mono);white-space:nowrap}\n"
            + "#upd button{min-height:40px;border:0;border-radius:8px;cursor:pointer;font:700 14px var(--f-body);white-space:nowrap}\n"
            + "#updGo{padding:0 16px;background:var(--signal);color:#12161c}\n#updGo:disabled{opacity:.6;cursor:default}\n"
            + "#updX{width:40px;background:transparent;color:#9aa6b3}\n"
            + "body.compact #upd{top:calc(2px + var(--sat));gap:6px;padding:2px 2px 2px 12px;font-size:12px}\nbody.compact #upd button{min-height:34px;font-size:12.5px}\nbody.compact #updGo{padding:0 12px}\nbody.compact #updX{width:36px}\n";

    /** 按鈕（Page.build 之後一次）。 */
    static void install() {
        Dom.on(Dom.byId("updGo"), "click", e -> go(), true);
        Dom.on(Dom.byId("updX"), "click", e -> {
            if (found != null && !found.equals(closed)) closed = found;
            else saveTold = true;
        }, true);
        Storage.keep();
    }

    /** 每格：在選單（選車隊、選賽道）時檢查與顯示。 */
    static void tick(double now, boolean menu) {
        if (menu && now >= saveNext) { // 每次回到選單後很快就會再看一次
            saveNext = now + 5000;
            noSave = !saveTold && !Storage.works();
        }
        if (menu && now >= next) {
            next = now + EVERY;
            Js.siteVersion(Update::got);
        }
        boolean upd = found != null && !found.equals(closed), hide = !menu || !upd && (!noSave || saveTold);
        Dom.El e = Dom.byId("upd");
        if (!hide && !upd && !saveOn) {
            saveOn = true;
            Dom.byId("updM").setTextContent("這個瀏覽器不能存檔，關掉網頁後新的進度會不見");
        }
        if (Dom.byId("updGo").isHidden() == upd) Dom.byId("updGo").setHidden(!upd);
        if (e.isHidden() != hide) e.setHidden(hide);
    }

    private static void got(String v) {
        if (busy || v.equals(found) || !Ver.newer(v, Page.VERSION)) return;
        found = v;
        saveOn = false;
        boolean tried = v.equals(Js.tabGet(KEY));
        Dom.byId("updM").setInnerHTML(tried ? "新版本 <b>v" + v + "</b> 還在送到你的網路，請過幾分鐘再試" : "有新版本 <b>v" + v + "</b>");
        Dom.byId("updGo").setTextContent(tried ? "再試一次" : "立即更新");
    }

    private static void go() {
        if (busy || found == null) return;
        busy = true;
        Js.tabSet(KEY, found);
        Dom.setDisabled(Dom.byId("updGo"), true);
        Dom.byId("updGo").setTextContent("更新中…");
        Js.refreshPage();
    }
}
