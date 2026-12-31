package com.grid2026.bridge;

import org.teavm.jso.JSBody;

/**
 * 手機的傾斜感測（deviceorientation，傾斜轉向用）。
 *
 * <p>iPhone、iPad 要先問玩家同意（{@code DeviceOrientationEvent.requestPermission}，只能在點擊的當下問，每次重開網頁都要再問一次），
 * 而且只有 https 的網頁可以用。其他裝置不用問。只有選了傾斜轉向才監聽，平常不耗電。
 */
public final class Motion {
    private Motion() {
    }

    /** 開始／停止監聽；重複呼叫沒有關係。停止時把收到的數值清掉。 */
    @JSBody(params = {"on"}, script = "var m=window.__g26mo||(window.__g26mo={b:NaN,g:NaN});"
            + "if(!m.f)m.f=function(e){if(typeof e.beta==='number'&&typeof e.gamma==='number'){m.b=e.beta;m.g=e.gamma}};"
            + "if(on&&!m.on)window.addEventListener('deviceorientation',m.f);if(!on&&m.on){window.removeEventListener('deviceorientation',m.f);m.b=m.g=NaN}m.on=on;")
    public static native void listen(boolean on);

    /** 前後傾（beta，度）；還沒收到資料時是 NaN。 */
    @JSBody(script = "var m=window.__g26mo;return m?m.b:NaN;")
    public static native double beta();

    /** 左右傾（gamma，度）；還沒收到資料時是 NaN。 */
    @JSBody(script = "var m=window.__g26mo;return m?m.g:NaN;")
    public static native double gamma();

    /** 畫面相對於手機直拿時轉了幾度（0、90、180、270；90 = 手機往左倒）。 */
    @JSBody(script = "var a=typeof window.orientation==='number'?window.orientation:(screen.orientation?screen.orientation.angle:0);return((a||0)+360)%360;")
    public static native int screenAngle();

    /** 問玩家能不能用：f 收到 granted、denied、prompt（要等玩家點一下才能問）或 none（這個瀏覽器或網址不能用）。 */
    @JSBody(params = {"f"}, script = "var D=window.DeviceOrientationEvent;if(!D||window.isSecureContext===false){f('none');return}"
            + "if(typeof D.requestPermission!=='function'){f('granted');return}"
            + "try{D.requestPermission().then(function(s){f(String(s))},function(){f('prompt')})}catch(e){f('prompt')}")
    public static native void ask(Js.TextFn f);
}
