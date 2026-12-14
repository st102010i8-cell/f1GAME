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

        void removeChild(El e);

        void setAttribute(String k, String v);

        String getAttribute(String k);

        Rect getBoundingClientRect();

        void focus();

        void blur();
    }

    public interface Style extends JSObject {
        void setProperty(String k, String v);

        void removeProperty(String k);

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
}
