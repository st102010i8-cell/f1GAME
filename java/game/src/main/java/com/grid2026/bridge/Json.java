package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;

/** JSON 文字與 JavaScript 物件互轉（存檔格式要與原版完全相同，所以直接用瀏覽器的 JSON）。 */
public final class Json {
    private Json() {
    }

    /** 解析失敗時傳回 null（與原版的 try{JSON.parse}catch 相同）。 */
    @JSBody(params = {"s"}, script = "try{return s==null?null:JSON.parse(s)}catch(e){return null}")
    public static native JSObject parse(String s);

    @JSBody(params = {"o"}, script = "return JSON.stringify(o);")
    public static native String stringify(JSObject o);

    /** 深層複製（JSON.parse(JSON.stringify(o))）。 */
    @JSBody(params = {"o"}, script = "return JSON.parse(JSON.stringify(o));")
    public static native JSObject copy(JSObject o);
}
