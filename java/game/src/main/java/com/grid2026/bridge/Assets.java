package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;

/**
 * 外部素材（4.0.0-alpha.9，全部 CC0，來源見 CREDITS.md）：lib/assets.js 裡縮小過的貼圖與樹木模型。
 * 檔案由 tools/build_assets.py 產生；沒有載入到的時候 {@link #has} 是 false，呼叫的一方改用程式畫的貼圖與外形。
 */
public final class Assets {
    private Assets() {
    }

    @JSBody(script = "return !!(window.G26A&&G26A.tex&&G26A.geo)&&!/[?&]assets=0/.test(location.search);")
    public static native boolean has();

    /**
     * 一張貼圖（同一張只建立一次，不隨賽道釋放）。圖片在背景解碼，好了自動上傳。
     * srgb = 顏色圖；false = 拿來相乘的灰階細節。rep = 可以重複鋪。
     */
    @JSBody(params = {"k", "srgb", "rep", "aniso"}, script = "var C=G26A.cache||(G26A.cache={});if(C[k])return C[k];var im=new Image(),t=C[k]=new THREE.Texture(im);t.name=k;"
            + "if(srgb)t.encoding=THREE.sRGBEncoding;if(rep)t.wrapS=t.wrapT=THREE.RepeatWrapping;t.anisotropy=aniso;im.onload=function(){t.needsUpdate=true};im.src=G26A.tex[k];return t;")
    public static native Three.Texture tex(String k, boolean srgb, boolean rep, double aniso);

    /**
     * 葉片模型：前 n 片（越前面越重要），每片以自己的中心放大 k 倍（片數少的時候補滿樹冠）。
     * 正反兩面都有三角形、共用同一個往外的法線，兩面的受光才會一樣。
     */
    @JSBody(params = {"name", "n", "k"}, script = "var m=G26A.geo[name],s=atob(m.v),q=Math.min(n,m.n),N=q*4,b=new Uint8Array(N*12);for(var i=0;i<b.length;i++)b[i]=s.charCodeAt(i);"
            + "var d=new DataView(b.buffer),p=new Float32Array(N*3),o=new Float32Array(N*3),c=new Float32Array(N*3),u=new Float32Array(N*2),ix=new Uint16Array(q*12);"
            + "for(i=0;i<N;i++){var a=i*12;for(var j=0;j<3;j++){p[i*3+j]=d.getInt16(a+j*2,true)/2000;o[i*3+j]=d.getInt8(a+6+j)/127;c[i*3+j]=b[a+9]/200}u[i*2]=b[a+10]/255;u[i*2+1]=1-b[a+11]/255}"
            + "for(i=0;i<q;i++){for(j=0;j<3;j++){var e=i*12+j,g=(p[e]+p[e+3]+p[e+6]+p[e+9])/4;for(var t=0;t<4;t++)p[e+t*3]=g+(p[e+t*3]-g)*k}var v=i*4;ix.set([v,v+1,v+2,v,v+2,v+3,v+2,v+1,v,v+3,v+2,v],i*12)}"
            + "var G=new THREE.BufferGeometry();G.setAttribute('position',new THREE.BufferAttribute(p,3));G.setAttribute('normal',new THREE.BufferAttribute(o,3));G.setAttribute('color',new THREE.BufferAttribute(c,3));"
            + "G.setAttribute('uv',new THREE.BufferAttribute(u,2));G.setIndex(new THREE.BufferAttribute(ix,1));G.computeBoundingSphere();return G;")
    public static native Three.Geometry leaves(String name, int n, double k);

    /** 樹幹模型。 */
    @JSBody(params = {"name"}, script = "var m=G26A.geo[name],f=function(x){var s=atob(x),b=new Uint8Array(s.length);for(var i=0;i<b.length;i++)b[i]=s.charCodeAt(i);return b},b=f(m.v),N=b.length/12,d=new DataView(b.buffer),"
            + "p=new Float32Array(N*3),o=new Float32Array(N*3),c=new Float32Array(N*3);for(var i=0;i<N;i++)for(var j=0;j<3;j++){p[i*3+j]=d.getInt16(i*12+j*2,true)/2000;o[i*3+j]=d.getInt8(i*12+6+j)/127;c[i*3+j]=b[i*12+9]/200}"
            + "var G=new THREE.BufferGeometry();G.setAttribute('position',new THREE.BufferAttribute(p,3));G.setAttribute('normal',new THREE.BufferAttribute(o,3));G.setAttribute('color',new THREE.BufferAttribute(c,3));"
            + "G.setIndex(new THREE.BufferAttribute(new Uint16Array(f(m.i).buffer),1));G.computeBoundingSphere();return G;")
    public static native Three.Geometry trunk(String name);

    /**
     * 地面的近看細節：底色貼圖再乘上灰階的細節圖 t（平均 0.5，所以遠處不改變顏色）。k = 每單位貼圖座標重複幾次，
     * two = 再乘一次轉了角度的大尺度，看不出重複。
     */
    @JSBody(params = {"m", "t", "k", "two"}, script = "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);sh.uniforms.gDet={value:t};"
            + "sh.fragmentShader=sh.fragmentShader.replace('#include <map_pars_fragment>','#include <map_pars_fragment>\\nuniform sampler2D gDet;').replace('#include <map_fragment>','#include <map_fragment>\\n"
            + "diffuseColor.rgb*=texture2D(gDet,vUv*'+k.toFixed(3)+').rgb*2.0;'+(two?'diffuseColor.rgb*=0.45+1.1*texture2D(gDet,mat2(0.8,0.6,-0.6,0.8)*vUv*'+(k*0.137).toFixed(3)+').rgb;':''))};"
            + "var k0=m.customProgramCacheKey();m.customProgramCacheKey=function(){return 'det'+k+two+k0};")
    public static native void detail(Three.Material m, Three.Texture t, double k, boolean two);

    /** 讀出每個實例的矩陣與顏色。 */
    @JSBody(params = {"m", "a", "c"}, script = "a.set(m.instanceMatrix.array.subarray(0,a.length));if(m.instanceColor)c.set(m.instanceColor.array.subarray(0,c.length));else c.fill(1);")
    public static native void instRead(Three.Instanced m, @JSByRef float[] a, @JSByRef float[] c);

    /** 實例的矩陣與顏色改用 Java 的陣列（共用記憶體，改完呼叫 {@link #instDirty}）。 */
    @JSBody(params = {"m", "a", "c"}, script = "m.instanceMatrix=new THREE.InstancedBufferAttribute(a,16);m.instanceMatrix.setUsage(THREE.DynamicDrawUsage);"
            + "if(m.instanceColor){m.instanceColor=new THREE.InstancedBufferAttribute(c,3);m.instanceColor.setUsage(THREE.DynamicDrawUsage)}")
    public static native void instShare(Three.Instanced m, @JSByRef float[] a, @JSByRef float[] c);

    @JSBody(params = {"m"}, script = "m.instanceMatrix.needsUpdate=true;if(m.instanceColor)m.instanceColor.needsUpdate=true;")
    public static native void instDirty(Three.Instanced m);
}
