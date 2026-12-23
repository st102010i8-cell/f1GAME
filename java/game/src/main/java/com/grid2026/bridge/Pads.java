package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/** 瀏覽器的 Gamepad API（4.0.0-alpha.5）：連接／斷線事件、每格讀一次搖桿與按鍵、震動。沒有手把時完全不讀。 */
public final class Pads {
    private Pads() {
    }

    @JSFunctor
    public interface Idx extends JSObject {
        void call(int i);
    }

    /** 讀回的陣列：0–7 搖桿軸（−1..1）、8–39 按鍵（0..1）、40 軸數、41 按鍵數、42 是不是 standard 配置。 */
    public static final int AX = 8, BT = 32, LEN = 43;

    /** 聽連接與斷線（瀏覽器要等玩家按一下手把才會送出連接事件）；不支援時傳回 false。 */
    @JSBody(params = {"on", "off"}, script = "if(!navigator.getGamepads)return false;window.addEventListener('gamepadconnected',function(e){on(e.gamepad?e.gamepad.index:0)});"
            + "window.addEventListener('gamepaddisconnected',function(e){off(e.gamepad?e.gamepad.index:0)});return true;")
    public static native boolean listen(Idx on, Idx off);

    /** 最多看幾支手把。 */
    public static final int MAX = 16;

    /** 每一支手把現在按著哪些按鍵（o[編號]：第 k 位元 = 按鍵 k；沒有連接是 −1），傳回連接了幾支。 */
    @JSBody(params = {"o"}, script = "var L,n=0,i,k,m,p,b;try{L=navigator.getGamepads()}catch(e){L=null}for(i=0;i<o.length;i++){p=L?L[i]:null;if(!p||!p.connected){o[i]=-1;continue}n++;m=0;"
            + "for(k=0;k<31&&k<p.buttons.length;k++){b=p.buttons[k];if(typeof b==='object'?(b.pressed||b.value>.5):b>.5)m|=1<<k}o[i]=m}return n;")
    public static native int scan(@JSByRef int[] o);

    /** 讀第 want 支手把（不在的話讀第一支找得到的），傳回它的編號；一支都沒有是 −1。 */
    @JSBody(params = {"want", "o"}, script = "var L;try{L=navigator.getGamepads()}catch(e){return -1}if(!L)return -1;var p=want>=0?L[want]:null;if(!p||!p.connected){p=null;for(var i=0;i<L.length;i++)if(L[i]&&L[i].connected){p=L[i];break}}"
            + "if(!p)return -1;var a=p.axes,b=p.buttons,k,v;for(k=0;k<8;k++){v=k<a.length?+a[k]:0;o[k]=v===v?v:0}for(k=0;k<32;k++){v=k<b.length?b[k]:0;if(typeof v==='object')v=v.value||(v.pressed?1:0);o[8+k]=v===v?v:0}"
            + "o[40]=a.length;o[41]=b.length;o[42]=p.mapping==='standard'?1:0;return p.index;")
    public static native int poll(int want, @JSByRef float[] o);

    /** 手把的名稱（瀏覽器給的 id）。 */
    @JSBody(params = {"i"}, script = "try{var p=navigator.getGamepads()[i];return p?String(p.id||''):''}catch(e){return ''}")
    public static native String name(int i);

    /** 這支手把能不能震動。 */
    @JSBody(params = {"i"}, script = "try{var p=navigator.getGamepads()[i];return !!p&&!!((p.vibrationActuator&&p.vibrationActuator.playEffect)||(p.hapticActuators&&p.hapticActuators.length&&p.hapticActuators[0].pulse))}catch(e){return false}")
    public static native boolean canRumble(int i);

    /** 震動 ms 毫秒：strong 低頻（大馬達）、weak 高頻（小馬達），0–1。 */
    @JSBody(params = {"i", "strong", "weak", "ms"}, script = "try{var p=navigator.getGamepads()[i];if(!p)return;var v=p.vibrationActuator,q;if(v&&v.playEffect)q=v.playEffect('dual-rumble',{startDelay:0,duration:ms,strongMagnitude:strong,weakMagnitude:weak});"
            + "else if(p.hapticActuators&&p.hapticActuators[0])q=p.hapticActuators[0].pulse(Math.max(strong,weak),ms);if(q&&q.catch)q.catch(function(){})}catch(e){}")
    public static native void rumble(int i, double strong, double weak, double ms);
}
