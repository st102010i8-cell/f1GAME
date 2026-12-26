package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSObject;

/**
 * 看台與觀眾專用的 three.js 呼叫（原 js/crowd.js 裡直接用 THREE 的部分）：共用的 uniform、在標準 Lambert
 * 著色器裡插入觀眾動作的程式（onBeforeCompile）、觀眾的 InstancedBufferGeometry 與它的每實例資料、
 * 繪製範圍，以及「這一區在不在畫面內」的視錐測試。
 */
public final class CrowdGl {
    private CrowdGl() {
    }

    /**
     * 所有觀眾材質共用的 uniform（原 CRU）：uT 時間、uEv 全場歡呼、uLv 動作等級、uEx 64 區近處看台的興奮程度
     * （與 Java 陣列共用記憶體，Java 每格直接寫）。
     */
    @JSBody(params = {"ex"}, script = "return {uT:{value:0},uEv:{value:0},uLv:{value:1},uEx:{value:ex}};")
    public static native JSObject uniforms(@JSByRef float[] ex);

    @JSBody(params = {"u", "k", "v"}, script = "u[k].value=v;")
    public static native void setU(JSObject u, String k, double v);

    @JSBody(params = {"u", "k"}, script = "return u[k].value;")
    public static native double getU(JSObject u, String k);

    /**
     * 在 Lambert 材質的頂點著色器插入程式：common 之後加 head，color_vertex、beginnormal_vertex、begin_vertex
     * 換成給的程式（null = 不換）；uniform 共用 u。key 是著色器快取的名字。
     */
    @JSBody(params = {"m", "u", "head", "color", "normal", "begin", "key"}, script = "m.onBeforeCompile=function(sh){for(var k in u)sh.uniforms[k]=u[k];"
            + "var v=sh.vertexShader.replace('#include <common>','#include <common>\\n'+head);"
            + "if(color!=null)v=v.replace('#include <color_vertex>',color);if(normal!=null)v=v.replace('#include <beginnormal_vertex>',normal);"
            + "if(begin!=null)v=v.replace('#include <begin_vertex>',begin);sh.vertexShader=v};m.customProgramCacheKey=function(){return key};")
    public static native void patch(Three.Material m, JSObject u, String head, String color, String normal, String begin, String key);

    /** 在已經改過著色器的材質上再加：common 之後的宣告 head、begin_vertex 換成 begin；uniform 共用 u。 */
    @JSBody(params = {"m", "u", "head", "begin"}, script = "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);for(var k in u)sh.uniforms[k]=u[k];"
            + "sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\\n'+head).replace('#include <begin_vertex>',begin)};var c=m.customProgramCacheKey();m.customProgramCacheKey=function(){return c+'move'};")
    public static native void patchMore(Three.Material m, JSObject u, String head, String begin);

    /**
     * 觀眾（或旗子）的實例幾何（原 crInstGeo）：沿用 base 的索引與頂點屬性，加上每實例的 aPos(4)、aCol(3)、
     * aInf(4)，旗子另有 aCol2(3)；容量 cap，一開始畫 0 個。
     */
    @JSBody(params = {"base", "cap", "flag"}, script = "var g=new THREE.InstancedBufferGeometry();g.setIndex(base.index);for(var k in base.attributes)g.setAttribute(k,base.attributes[k]);"
            + "var mk=function(n){var a=new THREE.InstancedBufferAttribute(new Float32Array(cap*n),n);a.setUsage(THREE.DynamicDrawUsage);return a};"
            + "g.setAttribute('aPos',mk(4));g.setAttribute('aCol',mk(3));g.setAttribute('aInf',mk(4));if(flag)g.setAttribute('aCol2',mk(3));g.instanceCount=0;return g;")
    public static native Three.Geometry instGeo(Three.Geometry base, int cap, boolean flag);

    /** 把 src[off, off+len) 複製到實例屬性 name 的第 dst 個 float 起。 */
    @JSBody(params = {"g", "name", "src", "off", "len", "dst"}, script = "g.attributes[name].array.set(src.subarray(off,off+len),dst);")
    public static native void fill(Three.Geometry g, String name, @JSByRef float[] src, int off, int len, int dst);

    /** 實例屬性 name 的第 i 個 float 設成 v。 */
    @JSBody(params = {"g", "name", "i", "v"}, script = "g.attributes[name].array[i]=v;")
    public static native void put(Three.Geometry g, String name, int i, double v);

    /** 實例屬性 name 的前 n 個 float 改過了，上傳那一段。 */
    @JSBody(params = {"g", "name", "n"}, script = "var a=g.attributes[name];a.updateRange.offset=0;a.updateRange.count=n;a.needsUpdate=true;")
    public static native void commit(Three.Geometry g, String name, int n);

    @JSBody(params = {"g", "n"}, script = "g.instanceCount=n;")
    public static native void instanceCount(Three.Geometry g, int n);

    /** 頂點屬性 name 的 [k0, k1) 設成 v（遠處看台的人形卡片藏起來／顯示），並標記要上傳。 */
    @JSBody(params = {"g", "name", "k0", "k1", "v"}, script = "var a=g.attributes[name];for(var k=k0;k<k1;k++)a.array[k]=v;a.needsUpdate=true;")
    public static native void setRange(Three.Geometry g, String name, int k0, int k1, double v);

    /** 只畫前 count 個索引（count < 0 = 全部）。 */
    @JSBody(params = {"g", "count"}, script = "g.setDrawRange(0,count<0?Infinity:count);")
    public static native void drawRange(Three.Geometry g, int count);

    /** 量好鏡頭的視錐（之後用 inView 測試）。 */
    @JSBody(params = {"cam"}, script = "var F=window.__g26CF||(window.__g26CF={f:new THREE.Frustum(),m:new THREE.Matrix4(),s:new THREE.Sphere()});"
            + "cam.updateMatrixWorld();F.m.copy(cam.matrixWorld).invert().premultiply(cam.projectionMatrix);F.f.setFromProjectionMatrix(F.m);")
    public static native void frustum(Three.Camera cam);

    /** 球心 (x, y, z)、半徑 r 的球有沒有碰到上次量的視錐。 */
    @JSBody(params = {"x", "y", "z", "r"}, script = "var F=window.__g26CF;F.s.center.set(x,y,z);F.s.radius=r;return F.f.intersectsSphere(F.s);")
    public static native boolean inView(double x, double y, double z, double r);

    /** 線性色（three.js Color 轉 sRGB → 線性），寫進 out[0..2]。 */
    @JSBody(params = {"hex", "out"}, script = "var c=new THREE.Color(hex).convertSRGBToLinear();out[0]=c.r;out[1]=c.g;out[2]=c.b;")
    public static native void lin(String hex, @JSByRef double[] out);
}
