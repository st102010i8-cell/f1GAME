package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;
import org.teavm.jso.JSProperty;

/** 2D 畫布（貼圖、小地圖、方向盤螢幕用）。 */
public final class Canvas2D {
    private Canvas2D() {
    }

    public interface Ctx extends JSObject {
        @JSProperty
        void setFillStyle(String v);

        @JSProperty("fillStyle")
        void setFillGradient(Gradient g);

        @JSProperty
        void setStrokeStyle(String v);

        @JSProperty
        void setLineWidth(double v);

        @JSProperty
        void setGlobalAlpha(double v);

        @JSProperty
        void setFont(String v);

        @JSProperty
        void setTextAlign(String v);

        @JSProperty
        void setTextBaseline(String v);

        @JSProperty
        void setLineCap(String v);

        @JSProperty
        void setLineJoin(String v);

        void fillRect(double x, double y, double w, double h);

        void clearRect(double x, double y, double w, double h);

        void strokeRect(double x, double y, double w, double h);

        void beginPath();

        void closePath();

        void moveTo(double x, double y);

        void lineTo(double x, double y);

        void arc(double x, double y, double r, double a0, double a1);

        void ellipse(double x, double y, double rx, double ry, double rot, double a0, double a1);

        void fill();

        void stroke();

        void fillText(String t, double x, double y);

        void save();

        void restore();

        void translate(double x, double y);

        void rotate(double a);

        Gradient createLinearGradient(double x0, double y0, double x1, double y1);

        Gradient createRadialGradient(double x0, double y0, double r0, double x1, double y1, double r1);
    }

    public interface Gradient extends JSObject {
        void addColorStop(double t, String color);
    }

    /** 新的畫布元素（w × h 像素）。 */
    @JSBody(params = {"w", "h"}, script = "var c=document.createElement('canvas');c.width=w;c.height=h;return c;")
    public static native Dom.El canvas(int w, int h);

    @JSBody(params = {"c"}, script = "return c.getContext('2d');")
    public static native Ctx ctx(Dom.El c);

    /** 用 RGBA 位元組陣列（Java byte[] 原地共用）直接寫入整張畫布。 */
    @JSBody(params = {"c", "data", "w", "h"}, script = "var x=c.getContext('2d'),im=x.createImageData(w,h);im.data.set(new Uint8ClampedArray(data.buffer,data.byteOffset,w*h*4));x.putImageData(im,0,0);")
    public static native void putRgba(Dom.El c, @org.teavm.jso.JSByRef byte[] data, int w, int h);
}
