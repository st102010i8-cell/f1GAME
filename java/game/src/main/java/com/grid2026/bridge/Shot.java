package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/** 重播拍照：把剛畫好的 3D 畫面變成圖片檔，再下載或交給 iPhone、iPad 的分享選單（可以存進「照片」）。 */
public final class Shot {
    private Shot() {
    }

    @JSFunctor
    public interface Done extends JSObject {
        void call(int r);
    }

    /** 畫完之後馬上呼叫（同一個工作裡，畫面還沒被清掉）：成功時 o.u 是圖片網址、o.w、o.h 是大小，done(1)；失敗 done(0)。 */
    @JSBody(params = {"o", "c", "done"}, script = "o.w=c.width;o.h=c.height;try{c.toBlob(function(b){if(!b){done(0);return}o.b=b;o.u=URL.createObjectURL(b);done(1)},'image/jpeg',.95)}"
            + "catch(e){setTimeout(function(){done(0)},0)}")
    public static native void take(JSObject o, Dom.El c, Done done);

    /** 存檔：1 = 下載了、2 = 分享選單完成、0 = 玩家取消。share = 先試分享選單（不行就改成下載）。 */
    @JSBody(params = {"o", "name", "share", "done"}, script = "var dl=function(){var a=document.createElement('a');a.href=o.u;a.download=name;document.body.appendChild(a);a.click();document.body.removeChild(a);done(1)},f=null;"
            + "if(share)try{f=new File([o.b],name,{type:'image/jpeg'});if(!navigator.canShare||!navigator.canShare({files:[f]}))f=null}catch(e){f=null}"
            + "if(!f){dl();return}navigator.share({files:[f]}).then(function(){done(2)},function(e){if(e&&e.name==='AbortError')done(0);else dl()});")
    public static native void save(JSObject o, String name, boolean share, Done done);

    /** 不用了：釋放記憶體（下載可能還在讀，晚一點才放）。 */
    @JSBody(params = {"o"}, script = "var u=o.u;o.b=null;o.u=null;if(u)setTimeout(function(){URL.revokeObjectURL(u)},60000);")
    public static native void free(JSObject o);

    /** 顯示卡畫得出來的最大邊長。 */
    @JSBody(params = {"r"}, script = "var g=r.getContext();return Math.min(g.getParameter(g.MAX_RENDERBUFFER_SIZE),g.getParameter(g.MAX_TEXTURE_SIZE));")
    public static native int maxSide(Three.Renderer r);

    /** 檔名用的時間：20270101-123045。 */
    @JSBody(script = "var d=new Date(),p=function(n){return (n<10?'0':'')+n};return d.getFullYear()+p(d.getMonth()+1)+p(d.getDate())+'-'+p(d.getHours())+p(d.getMinutes())+p(d.getSeconds());")
    public static native String stamp();
}
