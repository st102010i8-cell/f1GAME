package com.grid2026.bridge;

import org.teavm.jso.JSBody;

/**
 * 瀏覽器的 localStorage（與原版 js/core.js 的 ls 相同：無痕模式或被封鎖時讀到 null、寫入失敗就不寫）。
 * 鍵名與資料格式由 save 套件決定，這裡只負責讀寫。
 */
public final class Storage {
    private Storage() {
    }

    @JSBody(params = {"k"}, script = "try{return localStorage.getItem(k)}catch(e){return null}")
    public static native String get(String k);

    /** 鎖住：之後的寫入與刪除都不做事（效能實測，不可以動到玩家的設定與存檔）。 */
    private static boolean locked;

    public static void lock() {
        locked = true;
    }

    public static void set(String k, String v) {
        if (!locked && !trySet0(k, v)) failed = true;
    }

    /** 有東西寫不進去（被瀏覽器擋住，或空間滿了）；4.0.0-alpha.78。 */
    private static boolean failed;

    /** 這個瀏覽器現在存不存得進去：曾經寫入失敗、或試寫一筆失敗就是 false。 */
    public static boolean works() {
        if (locked) return true;
        if (!failed && !trySet0("grid26.probe", "1")) failed = true;
        remove0("grid26.probe");
        return !failed;
    }

    /** 請瀏覽器不要在空間不足時自動清掉存檔（Firefox 會跳出詢問視窗，所以不問）。 */
    @JSBody(params = {}, script = "try{if(!/firefox/i.test(navigator.userAgent)&&navigator.storage&&navigator.storage.persist)navigator.storage.persist().catch(function(){})}catch(e){}")
    public static native void keep();

    /** 3.6：寫入並回報成不成功（空間不足時 false；原本的內容與其他 key 都不動）。 */
    public static boolean trySet(String k, String v) {
        boolean ok = locked || trySet0(k, v);
        if (!ok) failed = true;
        return ok;
    }

    @JSBody(params = {"k", "v"}, script = "try{localStorage.setItem(k,v);return true}catch(e){return false}")
    private static native boolean trySet0(String k, String v);

    public static void remove(String k) {
        if (!locked) remove0(k);
    }

    @JSBody(params = {"k"}, script = "try{localStorage.removeItem(k)}catch(e){}")
    private static native void remove0(String k);
}
