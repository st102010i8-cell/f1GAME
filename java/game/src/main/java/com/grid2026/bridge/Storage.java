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

    @JSBody(params = {"k", "v"}, script = "try{localStorage.setItem(k,v)}catch(e){}")
    public static native void set(String k, String v);

    /** 3.6：寫入並回報成不成功（空間不足時 false；原本的內容與其他 key 都不動）。 */
    @JSBody(params = {"k", "v"}, script = "try{localStorage.setItem(k,v);return true}catch(e){return false}")
    public static native boolean trySet(String k, String v);

    @JSBody(params = {"k"}, script = "try{localStorage.removeItem(k)}catch(e){}")
    public static native void remove(String k);
}
