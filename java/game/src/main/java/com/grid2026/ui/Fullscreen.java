package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;

/**
 * 全螢幕（原 js/fullscreen.js）：瀏覽器有 Fullscreen API 時用它（桌機、Android、iPad）。iPhone 的瀏覽器不允許網頁全螢幕，
 * 所以按鈕改成說明「加入主畫面」——從主畫面的圖示開啟就沒有任何瀏覽器工具列。
 */
public final class Fullscreen {
    private Fullscreen() {
    }

    static void install() {
        Dom.on(Dom.document(), "fullscreenchange webkitfullscreenchange", e -> {
            render();
            Dom.dispatchResize();
        }, false);
        JSObjectList.each(Dom.queryAll(".fsBtn"), b -> Dom.on(b, "click", e -> toggle(), false));
        Dom.on(Dom.byId("fsHelpClose"), "click", e -> Dom.byId("fsHelp").setHidden(true), false);
        Dom.byId("fsHelpSteps").setInnerHTML(Dom.fsIos() ? (Dom.fsCriOS() ? "<li>點網址列右側的<b>分享</b>按鈕</li>" : "<li>點下方工具列的<b>分享</b>按鈕（方框加向上箭頭）</li>")
                + "<li>往下找到<b>加入主畫面</b>，按「加入」</li><li>回到主畫面，點 <b>Grid 2026</b> 圖示開啟：沒有網址列與工具列，就是全螢幕</li>"
                : "<li>這個瀏覽器不支援網頁全螢幕。</li><li>可以改用瀏覽器選單裡的<b>加入主畫面／安裝應用程式</b>，從圖示開啟就是全螢幕</li>");
        render();
    }

    /** 切換全螢幕（原 toggleFullscreen）。 */
    public static void toggle() {
        if (Dom.fsStandalone()) {
            Game.toast("已經是全螢幕（從主畫面開啟）");
            return;
        }
        if (!Dom.fsCan()) {
            Dom.byId("fsHelp").setHidden(false);
            return;
        }
        Dom.fsToggle(() -> Dom.byId("fsHelp").setHidden(false));
    }

    /** 按鈕文字（原 fsRender）。 */
    static void render() {
        boolean on = Dom.fsOn(), st = Dom.fsStandalone();
        JSObjectList.each(Dom.queryAll(".fsBtn"), b -> {
            b.setTextContent(on ? "離開全螢幕" : "全螢幕");
            b.setHidden(st);
            b.setAttribute("aria-pressed", String.valueOf(on));
        });
    }

    /** 逐一處理 NodeList。 */
    static final class JSObjectList {
        interface Each {
            void el(Dom.El e);
        }

        static void each(org.teavm.jso.JSObject list, Each f) {
            for (int i = 0; i < Js.len(list); i++) f.el((Dom.El) Js.at(list, i));
        }
    }
}
