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
        if (!locked) set0(k, v);
    }

    @JSBody(params = {"k", "v"}, script = "try{localStorage.setItem(k,v)}catch(e){}")
    private static native void set0(String k, String v);

    /** 3.6：寫入並回報成不成功（空間不足時 false；原本的內容與其他 key 都不動）。 */
    public static boolean trySet(String k, String v) {
        return locked || trySet0(k, v);
    }

    @JSBody(params = {"k", "v"}, script = "try{localStorage.setItem(k,v);return true}catch(e){return false}")
    private static native boolean trySet0(String k, String v);

    public static void remove(String k) {
        if (!locked) remove0(k);
    }

    @JSBody(params = {"k"}, script = "try{localStorage.removeItem(k)}catch(e){}")
    private static native void remove0(String k);
}
