package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.JSProperty;

/** 網頁元素、樣式、事件與視窗（DOM 綁定）。 */
public final class Dom {
    private Dom() {
    }

    /** 一個網頁元素（HTMLElement 會用到的部分）。 */
    public interface El extends JSObject {
        @JSProperty
        String getId();

        /** &lt;details&gt; 是否展開。 */
        @JSProperty("open")
        boolean isOpen();

        @JSProperty("open")
        void setOpen(boolean v);

        @JSProperty
        boolean isHidden();

        @JSProperty
        void setHidden(boolean v);

        @JSProperty
        String getTextContent();

        @JSProperty
        void setTextContent(String v);

        @JSProperty
        void setInnerHTML(String v);

        @JSProperty
        String getClassName();

        @JSProperty
        void setClassName(String v);

        @JSProperty
        Style getStyle();

        @JSProperty
        ClassList getClassList();

        @JSProperty
        double getOffsetWidth();

        @JSProperty
        double getOffsetHeight();

        @JSProperty
        String getValue();

        @JSProperty
        void setValue(String v);

        @JSProperty
        boolean isChecked();

        @JSProperty
        El getParentElement();

        @JSProperty
        int getChildElementCount();

        @JSProperty
        int getWidth();

        @JSProperty
        void setWidth(int v);

        @JSProperty
        int getHeight();

        @JSProperty
        void setHeight(int v);

        void appendChild(El e);

        void insertBefore(JSObject n, JSObject before);

        void removeChild(El e);

        void setAttribute(String k, String v);

        String getAttribute(String k);

        Rect getBoundingClientRect();

        void focus();

        void click();

        void blur();
    }

    public interface Style extends JSObject {
        void setProperty(String k, String v);

        void removeProperty(String k);

        String getPropertyValue(String k);

        @JSProperty
        void setCssText(String v);
    }

    public interface ClassList extends JSObject {
        void add(String c);

        void remove(String c);

        boolean toggle(String c, boolean on);

        boolean contains(String c);
    }

    public interface Rect extends JSObject {
        @JSProperty
        double getLeft();

        @JSProperty
        double getTop();

        @JSProperty
        double getRight();

        @JSProperty
        double getBottom();

        @JSProperty
        double getWidth();

        @JSProperty
        double getHeight();
    }

    /** 鍵盤、指標（滑鼠／觸控筆／手指）與一般事件共用的欄位。 */
    public interface Ev extends JSObject {
        /** 手指按下的時間（毫秒）：畫面慢、事件晚處理時也準。 */
        @JSProperty
        double getTimeStamp();

        @JSProperty
        String getType();

        @JSProperty
        String getCode();

        @JSProperty
        String getKey();

        @JSProperty
        boolean isRepeat();

        @JSProperty
        boolean isCtrlKey();

        @JSProperty
        boolean isMetaKey();

        @JSProperty
        boolean isAltKey();

        @JSProperty
        int getPointerId();

        @JSProperty
        String getPointerType();

        @JSProperty
        double getClientX();

        @JSProperty
        double getClientY();

        @JSProperty
        int getButton();

        @JSProperty
        JSObject getTarget();

        void preventDefault();

        void stopPropagation();
    }

    @JSFunctor
    public interface Handler extends JSObject {
        void handle(Ev e);
    }

    @JSBody(params = {"id"}, script = "return document.getElementById(id);")
    public static native El byId(String id);

    @JSBody(params = {"tag"}, script = "return document.createElement(tag);")
    public static native El create(String tag);

    @JSBody(script = "return document.body;")
    public static native El body();

    @JSBody(script = "return document.documentElement;")
    public static native El root();

    @JSBody(params = {"sel"}, script = "return document.querySelector(sel);")
    public static native El query(String sel);

    @JSBody(params = {"el", "sel"}, script = "return el.querySelector(sel);")
    public static native El query(El el, String sel);

    @JSBody(params = {"el", "i"}, script = "return el.children[i]||null;")
    public static native El child(El el, int i);

    @JSBody(params = {"el", "k", "v"}, script = "el.dataset[k]=v;")
    public static native void data(El el, String k, String v);

    @JSBody(params = {"el", "k"}, script = "var v=el.dataset[k];return v==null?null:v;")
    public static native String data(El el, String k);

    /** el 是否是 other 本身或在它裡面。 */
    @JSBody(params = {"el", "other"}, script = "return !!other&&!!el&&other.contains(el);")
    public static native boolean inside(JSObject el, El other);

    @JSBody(params = {"t", "types", "f", "passive"}, script = "types.split(' ').forEach(function(k){t.addEventListener(k,f,{passive:passive})});")
    public static native void on(JSObject t, String types, Handler f, boolean passive);

    @JSBody(script = "return window;")
    public static native JSObject window();

    @JSBody(script = "return document;")
    public static native JSObject document();

    @JSBody(script = "return innerWidth;")
    public static native double width();

    @JSBody(script = "return innerHeight;")
    public static native double height();

    @JSBody(script = "return devicePixelRatio||1;")
    public static native double dpr();

    @JSBody(script = "return document.hidden;")
    public static native boolean pageHidden();

    /**
     * 3.4：把實際看得到的畫面高度（visualViewport.height，扣掉 iOS 的網址列與工具列）寫進 CSS 變數 --vvh，
     * 畫面大小改變、轉方向時跟著更新。全螢幕面板（.ov）用它當高度。
     */
    @JSBody(script = "var f=function(){var v=window.visualViewport,h=v&&v.height>0?v.height:innerHeight;document.documentElement.style.setProperty('--vvh',Math.round(h)+'px')};"
            + "f();if(window.visualViewport)visualViewport.addEventListener('resize',f);addEventListener('resize',f);addEventListener('orientationchange',function(){setTimeout(f,250)});")
    public static native void watchViewport();

    /**
     * 3.4：在會捲動的容器 box 裡把 el 捲進畫面：底部看得到；太高時改成讓頂端（扣掉 top 像素的固定標題列）看得到。
     */
    @JSBody(params = {"el", "box", "top"}, script = "if(!el||!box)return;var a=box.getBoundingClientRect(),b=el.getBoundingClientRect(),vh=window.visualViewport?visualViewport.height:innerHeight,"
            + "bot=Math.min(a.bottom,vh)-12,up=a.top+top+6,d=0;if(b.bottom>bot)d=b.bottom-bot;if(b.top-d<up)d=b.top-up;if(Math.abs(d)<1)return;"
            + "try{box.scrollBy({top:d,behavior:'smooth'})}catch(e){box.scrollTop+=d}")
    public static native void revealIn(El el, El box, double top);

    /** 觸控事件（touchstart／touchend…）時螢幕上還有幾根手指；不是觸控事件傳回 -1（3.3.1）。 */
    @JSBody(params = {"e"}, script = "return e&&e.touches?e.touches.length:-1;")
    public static native int touchCount(Ev e);

    /** 剛放開的那根手指的位置（touchend）。 */
    @JSBody(params = {"e"}, script = "var t=e.changedTouches;return t&&t.length?t[0].clientX:-1;")
    public static native double touchX(Ev e);

    @JSBody(params = {"e"}, script = "var t=e.changedTouches;return t&&t.length?t[0].clientY:-1;")
    public static native double touchY(Ev e);

    /** 觸控螢幕（粗指標）的裝置。 */
    @JSBody(script = "return matchMedia('(pointer: coarse)').matches||('ontouchstart' in window&&navigator.maxTouchPoints>0);")
    public static native boolean coarse();

    @JSBody(params = {"t"}, script = "document.title=t;")
    public static native void title(String t);

    /** 把 Java 產生的樣式表放進 head（id 相同的舊樣式表先換掉）。 */
    @JSBody(params = {"id", "css"}, script = "var s=document.getElementById(id);if(!s){s=document.createElement('style');s.id=id;document.head.appendChild(s)}s.textContent=css;")
    public static native void injectCss(String id, String css);

    /** 字型載入完成後回呼（沒有 FontFace API 時立刻回呼）。 */
    @JSBody(params = {"f"}, script = "if(document.fonts&&document.fonts.ready)document.fonts.ready.then(function(){f()});else f();")
    public static native void fontsReady(Js.Fn f);

    /** 在 head 加一個外部樣式表連結（Google Fonts）。 */
    @JSBody(params = {"href"}, script = "var l=document.createElement('link');l.rel='stylesheet';l.href=href;document.head.appendChild(l);")
    public static native void linkCss(String href);

    /** 事件監聽，可指定捕獲階段（鍵盤要在其他元素之前收到）。 */
    @JSBody(params = {"t", "types", "f", "capture"}, script = "types.split(' ').forEach(function(k){t.addEventListener(k,f,capture)});")
    public static native void onCapture(JSObject t, String types, Handler f, boolean capture);

    /** 這個元素接下這根手指之後的所有指標事件（手指滑出元素也一樣）。 */
    @JSBody(params = {"el", "id"}, script = "try{el.setPointerCapture(id)}catch(e){}")
    public static native void capturePointer(El el, int id);

    @JSBody(params = {"el", "id"}, script = "try{el.releasePointerCapture(id)}catch(e){}")
    public static native void releasePointer(El el, int id);

    /** 事件目標往上找第一個符合 sel 的元素（沒有時 null）。 */
    @JSBody(params = {"t", "sel"}, script = "return t&&t.closest?t.closest(sel):null;")
    public static native El closest(JSObject t, String sel);

    /** 元素的 dataset 數值（沒有時 NaN）。 */
    @JSBody(params = {"el", "k"}, script = "var v=el.dataset[k];return v==null?NaN:+v;")
    public static native double dataNum(El el, String k);

    /** 指標在元素內（含外擴 pad 像素）。 */
    @JSBody(params = {"el", "x", "y", "pad"}, script = "var r=el.getBoundingClientRect();return x>=r.left-pad&&x<=r.right+pad&&y>=r.top-pad&&y<=r.bottom+pad;")
    public static native boolean hit(El el, double x, double y, double pad);

    /** 整頁的 CSS 變數（:root 的 style）。 */
    @JSBody(params = {"k", "v"}, script = "document.documentElement.style.setProperty(k,v);")
    public static native void rootVar(String k, String v);

    /** 全螢幕切換（不支援時什麼也不做）。 */
    @JSBody(script = "try{var d=document,e=d.documentElement;if(d.fullscreenElement||d.webkitFullscreenElement){(d.exitFullscreen||d.webkitExitFullscreen).call(d)}"
            + "else{var f=e.requestFullscreen||e.webkitRequestFullscreen;if(f)f.call(e,{navigationUI:'hide'})}}catch(x){}")
    public static native void toggleFullscreen();

    /** 在元素最後加入一段 HTML（不動既有內容）。 */
    @JSBody(params = {"el", "html"}, script = "el.insertAdjacentHTML('beforeend',html);")
    public static native void appendHtml(El el, String html);

    /** 在元素最前面加入一段 HTML（不動既有內容）。 */
    @JSBody(params = {"el", "html"}, script = "el.insertAdjacentHTML('afterbegin',html);")
    public static native void prependHtml(El el, String html);

    /** 符合 sel 的所有元素。 */
    @JSBody(params = {"sel"}, script = "return Array.prototype.slice.call(document.querySelectorAll(sel));")
    public static native JSObject queryAll(String sel);

    @JSBody(params = {"el", "sel"}, script = "return el.querySelectorAll(sel);")
    public static native JSObject queryAll(El el, String sel);

    // ---- 全螢幕（原 fullscreen.js） ----
    @JSBody(script = "return !!(document.fullscreenElement||document.webkitFullscreenElement);")
    public static native boolean fsOn();

    @JSBody(script = "var d=document.documentElement;return !!(d.requestFullscreen||d.webkitRequestFullscreen)&&(document.fullscreenEnabled!==false||!!document.webkitFullscreenEnabled);")
    public static native boolean fsCan();

    /** 從主畫面開啟（(display-mode: fullscreen) 在網頁本身全螢幕時也成立，要排除）。 */
    @JSBody(script = "if(document.fullscreenElement||document.webkitFullscreenElement)return false;try{return matchMedia('(display-mode: fullscreen)').matches||"
            + "matchMedia('(display-mode: standalone)').matches||navigator.standalone===true}catch(e){return false}")
    public static native boolean fsStandalone();

    /** 進入或離開全螢幕；進入後鎖定橫向。失敗時呼叫 fail（顯示加入主畫面的說明）。 */
    @JSBody(params = {"fail"}, script = "try{if(document.fullscreenElement||document.webkitFullscreenElement){(document.exitFullscreen||document.webkitExitFullscreen).call(document)}"
            + "else{var d=document.documentElement,r=(d.requestFullscreen||d.webkitRequestFullscreen).call(d,{navigationUI:'hide'});"
            + "var lock=function(){try{var o=screen.orientation;if(o&&o.lock)o.lock('landscape').catch(function(){})}catch(e){}};"
            + "if(r&&r.then)r.then(lock).catch(function(){fail()});else lock()}}catch(e){fail()}")
    public static native void fsToggle(Js.Fn fail);

    @JSBody(script = "return /iPhone|iPod/.test(navigator.userAgent);")
    public static native boolean fsIos();

    /** iPad（Safari 的電腦版網站模式會說自己是 Mac，要再看是不是觸控）。 */
    @JSBody(script = "return /iPad/.test(navigator.userAgent)||/Macintosh/.test(navigator.userAgent)&&navigator.maxTouchPoints>1;")
    public static native boolean fsPad();

    @JSBody(script = "return /CriOS/.test(navigator.userAgent);")
    public static native boolean fsCriOS();

    @JSBody(script = "dispatchEvent(new Event('resize'));")
    public static native void dispatchResize();

    /** 捲動位置。 */
    @JSBody(params = {"el", "v"}, script = "el.scrollTop=v;")
    public static native void scrollTop(El el, double v);

    /** 事件目標有沒有這個 class（目標不是元素時 false）。 */
    @JSBody(params = {"t", "c"}, script = "return !!(t&&t.classList&&t.classList.contains(c));")
    public static native boolean hasClass(JSObject t, String c);

    /** 網址路徑裡有沒有這一段。 */
    @JSBody(params = {"p"}, script = "return location.pathname.indexOf(p)>=0;")
    public static native boolean pathHas(String p);

    /** 輸入框全選。 */
    @JSBody(params = {"el"}, script = "try{el.select()}catch(e){}")
    public static native void select(El el);

    /** 元素在畫面上的範圍，寫進 out：左、上、右、下（getBoundingClientRect）。 */
    @JSBody(params = {"el", "out"}, script = "var r=el.getBoundingClientRect();out[0]=r.left;out[1]=r.top;out[2]=r.right;out[3]=r.bottom;")
    public static native void rect(El el, @org.teavm.jso.JSByRef double[] out);

    /** 觸控按鈕實際可按的範圍（原 ctlRect）：踏板的可按區是 ::after，四邊各自往內縮。 */
    @JSBody(params = {"el", "out"}, script = "var r=el.getBoundingClientRect();out[0]=r.left;out[1]=r.top;out[2]=r.right;out[3]=r.bottom;"
            + "if(el.classList.contains('pedal')){var a=getComputedStyle(el,'::after');out[0]+=parseFloat(a.left)||0;out[2]-=parseFloat(a.right)||0;"
            + "out[1]+=parseFloat(a.top)||0;out[3]-=parseFloat(a.bottom)||0}")
    public static native void ctlRect(El el, @org.teavm.jso.JSByRef double[] out);

    /** 算好的樣式數值（getComputedStyle 再 parseFloat；不是數字時是 NaN）。 */
    @JSBody(params = {"el", "prop"}, script = "return parseFloat(getComputedStyle(el)[prop]);")
    public static native double cssNum(El el, String prop);

    /** 元素真的顯示在畫面上（有寬度、沒有 hidden、display 不是 none）。 */
    @JSBody(params = {"el"}, script = "return !!el&&!el.hidden&&el.offsetWidth>0&&getComputedStyle(el).display!=='none';")
    public static native boolean shown(El el);

    /** 清掉 setTimeout。 */
    @JSBody(params = {"id"}, script = "clearTimeout(id);")
    public static native void clearTimeout(int id);

    /** 這些元素大小改變時呼叫 f（ResizeObserver；沒有的瀏覽器不呼叫）。 */
    @JSBody(params = {"sels", "f"}, script = "if(!window.ResizeObserver)return;var ro=new ResizeObserver(function(){f()});sels.split('|').forEach(function(s){var e=document.querySelector(s);if(e)ro.observe(e)});")
    public static native void resizeObs(String sels, Js.Fn f);

    // ---- 選賽道引導（原 guide.js）用 ----
    /** 元素有沒有排在畫面上（原 gdVis）。 */
    @JSBody(params = {"el"}, script = "return !!el&&el.getClientRects().length>0&&el.offsetWidth>0;")
    public static native boolean laidOut(El el);

    @JSBody(params = {"el", "v"}, script = "el.checked=v;")
    public static native void setChecked(El el, boolean v);

    @JSBody(params = {"el", "v"}, script = "el.disabled=v;")
    public static native void setDisabled(El el, boolean v);

    @JSBody(params = {"el"}, script = "try{el.focus({preventScroll:true})}catch(e){}")
    public static native void focusNoScroll(El el);

    @JSBody(script = "return matchMedia('(pointer:coarse)').matches;")
    public static native boolean pointerCoarse();

    /** 在會捲動的面板（短畫面的比賽設定分頁）裡的目標先捲進畫面（原 gdReveal）。 */
    @JSBody(params = {"el"}, script = "var p=el.closest&&el.closest('.tdPane,.tsList');if(!p||p.scrollHeight<=p.clientHeight||!/auto|scroll/.test(getComputedStyle(p).overflowY))return;"
            + "var a=p.getBoundingClientRect(),b=el.getBoundingClientRect();if(b.top<a.top)p.scrollTop-=a.top-b.top+4;else if(b.bottom>a.bottom)p.scrollTop+=Math.min(b.top-a.top-4,b.bottom-a.bottom+4);")
    public static native void reveal(El el);

    /** 這個字型已經可以用（document.fonts.check；不支援時當作可以）。 */
    @JSBody(params = {"f"}, script = "try{return !document.fonts||document.fonts.check(f)}catch(e){return true}")
    public static native boolean fontsCheck(String f);

    /** 元素版面位置的左緣（offsetLeft 一路加到最外層；不受 transform 影響）。 */
    @JSBody(params = {"el"}, script = "var x=0;for(var e=el;e;e=e.offsetParent)x+=e.offsetLeft;return x;")
    public static native double layoutLeft(El el);

    // ---- 手把操作選單用（4.0.0-alpha.5） ----
    /** 容器裡現在看得到、可以按的控制項。收起來的 details 裡面也有位置（新版 Chrome 用 content-visibility 藏），要另外跳過。 */
    @JSBody(params = {"root"}, script = "var r=[],q=root.querySelectorAll('button,select,summary,input,textarea,[role=button]'),i,e,d;for(i=0;i<q.length;i++){e=q[i];"
            + "if(e.disabled||e.offsetWidth<2||!e.getClientRects().length)continue;d=e.parentElement&&(e.tagName==='SUMMARY'?e.parentElement.parentElement:e).closest('details:not([open])');if(d&&root.contains(d))continue;if(getComputedStyle(e).visibility==='hidden')continue;r.push(e)}return r;")
    public static native JSObject focusables(El root);

    /** 還在頁面上而且看得到。 */
    @JSBody(params = {"el"}, script = "return !!el&&el.isConnected&&el.getClientRects().length>0;")
    public static native boolean alive(El el);

    /** 會上下捲動的外層（沒有是 null）。 */
    @JSBody(params = {"el"}, script = "for(var p=el;p&&p!==document.body;p=p.parentElement)if(p.scrollHeight>p.clientHeight+2&&/auto|scroll/.test(getComputedStyle(p).overflowY))return p;return null;")
    public static native El scroller(El el);

    /** 在固定貼著底部的按鈕列裡（position:sticky）。 */
    @JSBody(params = {"el", "root"}, script = "for(var p=el;p&&p!==root&&p!==document.body;p=p.parentElement){var c=getComputedStyle(p);if(c.position==='sticky'&&c.bottom!=='auto')return true}return false;")
    public static native boolean sticky(El el, El root);

    /** 捲到看得到的地方（盡量在中間）。 */
    @JSBody(params = {"el"}, script = "try{el.scrollIntoView({block:'center',inline:'nearest'})}catch(e){el.scrollIntoView(false)}")
    public static native void center(El el);

    /** 只捲動清單自己的外框，讓這一列在中間（外框就是整個畫面時不捲，標題才不會跑掉）。 */
    @JSBody(params = {"el", "root"}, script = "for(var p=el&&el.parentElement;p&&p!==root&&p!==document.body;p=p.parentElement)if(p.scrollHeight>p.clientHeight+2&&/auto|scroll/.test(getComputedStyle(p).overflowY)){"
            + "var a=el.getBoundingClientRect(),b=p.getBoundingClientRect();if(a.bottom>b.bottom||a.top<b.top)p.scrollTop+=a.top+a.height/2-b.top-b.height/2;return}")
    public static native void centerIn(El el, El root);

    @JSBody(params = {"el", "dy"}, script = "el.scrollTop+=dy;")
    public static native void scrollBy(El el, double dy);

    /** 小寫的標籤名；input 傳回它的 type。 */
    @JSBody(params = {"el"}, script = "var t=el.tagName.toLowerCase();return t==='input'?(el.type||'text'):t;")
    public static native String kind(El el);

    /** 送出一個會冒泡的事件（input、change）。 */
    @JSBody(params = {"el", "type"}, script = "el.dispatchEvent(new Event(type,{bubbles:true}));")
    public static native void fire(El el, String type);

    /** 滑桿往左右一格；有變才傳回 true。 */
    @JSBody(params = {"el", "d"}, script = "var v=el.value;if(d>0)el.stepUp();else el.stepDown();return el.value!==v;")
    public static native boolean stepRange(El el, int d);

    /** 下拉選單換一個選項（不送出事件）；有變才傳回 true。 */
    @JSBody(params = {"el", "d"}, script = "var i=el.selectedIndex+d;if(i<0||i>=el.options.length)return false;el.selectedIndex=i;return true;")
    public static native boolean stepSelect(El el, int d);
}
