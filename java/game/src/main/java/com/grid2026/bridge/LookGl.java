package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSObject;

/**
 * 畫面質感（4.0.0-alpha.3）用到的 three.js／WebGL2 動作：把共用的大氣參數與影子貼圖接到所有內建材質、
 * 換掉幾段著色器（霧、色調映射、影子）、建立只有深度的影子貼圖並把場景畫進去。著色器的文字在 render/Look.java。
 */
public final class LookGl {
    private LookGl() {
    }

    /** 渲染器是不是 WebGL2。 */
    @JSBody(params = {"r"}, script = "return !!r.capabilities.isWebGL2;")
    public static native boolean gl2(Three.Renderer r);

    @JSBody(params = {"r"}, script = "return r.capabilities.maxTextureSize;")
    public static native int maxTexture(Three.Renderer r);

    /** 顯示卡的名稱（實測頁顯示；瀏覽器不給時是空字串）。 */
    @JSBody(params = {"r"}, script = "try{var g=r.getContext(),e=g.getExtension('WEBGL_debug_renderer_info');return String(g.getParameter(e?e.UNMASKED_RENDERER_WEBGL:g.RENDERER)||'')}catch(e){return ''}")
    public static native String gpu(Three.Renderer r);

    /**
     * 接上共用參數：a（每四個一組）與兩張影子貼圖的代替物件加進內建材質的 uniform（用參照共用，改了直接生效），
     * 著色器片段 names[i] 換成 text[i]。要在任何材質編譯之前呼叫。
     */
    @JSBody(params = {"a", "names", "text", "basicLit", "pointLit"}, script = "var H=window.__g26L={a:a,d:{version:0},s:{version:0}};"
            + "['lambert','basic','standard','physical','phong','points','sprite','toon'].forEach(function(k){var L=THREE.ShaderLib[k];if(!L)return;L.uniforms.gA={value:a};L.uniforms.gShD={value:H.d};L.uniforms.gShS={value:H.s}});"
            + "for(var i=0;i<names.length;i++){if(THREE.ShaderChunk[names[i]]===undefined)throw new Error('chunk '+names[i]);THREE.ShaderChunk[names[i]]=text[i]}"
            + "var b=THREE.ShaderLib.basic,t='reflectedLight.indirectDiffuse += vec3( 1.0 );';if(b.fragmentShader.indexOf(t)<0)throw new Error('basic');b.fragmentShader=b.fragmentShader.replace(t,basicLit);"
            + "['points','sprite'].forEach(function(k){var L=THREE.ShaderLib[k],q='outgoingLight = diffuseColor.rgb;';if(L.fragmentShader.indexOf(q)<0)throw new Error(k);L.fragmentShader=L.fragmentShader.replace(q,q+pointLit)});")
    private static native void install0(@JSByRef float[] a, String[] names, String[] text, String basicLit, String pointLit);

    public static void install(float[] a, String[] names, String[] text, String basicLit, String pointLit) {
        install0(a, names, text, basicLit, pointLit);
    }

    /** 目前的著色器片段（要在原文上小改時用）。 */
    @JSBody(params = {"k"}, script = "return THREE.ShaderChunk[k];")
    public static native String chunk(String k);

    /** 換掉一段著色器（之後編譯的材質生效）。 */
    @JSBody(params = {"k", "t"}, script = "if(THREE.ShaderChunk[k]===undefined)throw new Error('chunk '+k);THREE.ShaderChunk[k]=t;")
    public static native void chunkSet(String k, String t);

    /** 自己寫的著色器材質加上或拿掉一個 #define。 */
    @JSBody(params = {"m", "k", "on"}, script = "m.defines=m.defines||{};if(on)m.defines[k]=1;else delete m.defines[k];m.needsUpdate=true;")
    public static native void define(Three.Material m, String k, boolean on);

    /** 場景裡所有材質重新編譯（下一次畫的時候）。 */
    @JSBody(params = {"s"}, script = "s.traverse(function(o){if(o.material)(Array.isArray(o.material)?o.material:[o.material]).forEach(function(m){m.needsUpdate=true})});")
    public static native void refresh(Three.Scene s);

    /**
     * 色調映射只當成「這個材質要做」的旗標；實際的 ACES 在 Look 的著色器裡（霧要在它之前算）。
     * lite 用另一個代號：three.js 的著色器快取看代號，兩種等級才不會拿到對方編好的程式。
     */
    @JSBody(params = {"r", "on", "lite"}, script = "r.toneMapping=!on?THREE.NoToneMapping:lite?THREE.CineonToneMapping:THREE.ACESFilmicToneMapping;")
    public static native void tone(Three.Renderer r, boolean on, boolean lite);

    /** 頂點、片段著色器裡 va、fa 這兩行之後都加上同一段程式。 */
    @JSBody(params = {"m", "va", "fa", "code", "key"}, script = "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);sh.vertexShader=sh.vertexShader.replace(va,va+'\\n'+code);sh.fragmentShader=sh.fragmentShader.replace(fa,fa+'\\n'+code)};"
            + "var k0=m.customProgramCacheKey();m.customProgramCacheKey=function(){return key+k0};")
    public static native void after(Three.Material m, String va, String fa, String code, String key);

    /** 自己寫的著色器材質用的共用 uniform（gA、兩張影子貼圖），加上額外的貼圖 map（可為 null）。 */
    @JSBody(params = {"map"}, script = "var H=window.__g26L,u={gA:{value:H.a},gShD:{value:H.d},gShS:{value:H.s}};if(map)u.map={value:map};return u;")
    public static native JSObject uniforms(Three.Texture map);

    /**
     * 在材質的著色器裡插入程式：head 加在片段著色器 common 之後，before 加在色調映射（含霧）之前，
     * vHead、vEnd 加在頂點著色器的 common 之後與霧之後（null = 不加）。key 是著色器快取的名字。
     */
    @JSBody(params = {"m", "head", "before", "vHead", "vEnd", "key"}, script = "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);var f=sh.fragmentShader,v=sh.vertexShader;"
            + "if(head)f=f.replace('#include <common>','#include <common>\\n'+head);if(before)f=f.replace('#include <tonemapping_fragment>',before+'\\n#include <tonemapping_fragment>');"
            + "if(vHead)v=v.replace('#include <common>','#include <common>\\n'+vHead);if(vEnd)v=v.replace('#include <fog_vertex>','#include <fog_vertex>\\n'+vEnd);sh.fragmentShader=f;sh.vertexShader=v};"
            + "var k0=m.customProgramCacheKey();m.customProgramCacheKey=function(){return key+k0};")
    public static native void patch(Three.Material m, String head, String before, String vHead, String vEnd, String key);

    /**
     * 地面、路緣石與護牆的動態模糊：head 是函式，map 是底圖那一段的替代程式；細節貼圖也改用同一個函式取樣，法線在高速時變平。
     * 要在 {@link Assets#detail} 之後呼叫。
     */
    @JSBody(params = {"m", "head", "map"}, script = "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);var f=sh.fragmentShader;"
            + "f=f.replace('#include <map_pars_fragment>','#include <map_pars_fragment>\\n'+head).replace('#include <map_fragment>',map)"
            + ".replace(/texture2D\\(gDet,vUv\\*([0-9.]+)\\)/g,'gSmT(gDet,vUv*$1,$1)').replace('#include <normal_fragment_maps>',THREE.ShaderChunk.normal_fragment_maps.replace('mapN.xy *= normalScale;','mapN.xy *= normalScale*(1.0-gSmK);'));"
            + "sh.fragmentShader=f};var k0=m.customProgramCacheKey();m.customProgramCacheKey=function(){return 'smear'+head.charAt(16)+k0};")
    public static native void smear(Three.Material m, String head, String map);

    /** 片段著色器裡的一段文字換成另一段（在 patch 之前或之後都可以；找不到就不換）。 */
    @JSBody(params = {"m", "from", "to", "key"}, script = "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);sh.fragmentShader=sh.fragmentShader.replace(from,to)};"
            + "var k0=m.customProgramCacheKey();m.customProgramCacheKey=function(){return key+k0};")
    public static native void swap(Three.Material m, String from, String to, String key);

    /** 這個材質不做色調映射、不受場景明暗影響（賽車線、號誌、螢幕等自己發光或介面性質的東西）。 */
    @JSBody(params = {"m"}, script = "m.toneMapped=false;return m;")
    public static native Three.Material glow(Three.Material m);

    /** 有沒有著色器編譯失敗（three.js 把失敗的記在 program.diagnostics）；傳回第一個錯誤，沒有時空字串。 */
    @JSBody(params = {"r"}, script = "var P=r.info.programs||[];for(var i=0;i<P.length;i++){var d=P[i].diagnostics;if(d&&d.runnable===false)return String(P[i].name)+' '+String((d.fragmentShader&&d.fragmentShader.log)||(d.vertexShader&&d.vertexShader.log)||d.programLog||'link').slice(0,400)}return '';")
    public static native String broken(Three.Renderer r);

    /** 攝影機的位置與三個軸（世界座標）寫進 a 的第 at 個起（四個一組）。 */
    @JSBody(params = {"c", "a", "at"}, script = "c.updateMatrixWorld();var e=c.matrixWorld.elements;for(var k=0;k<3;k++){a[at+k]=e[12+k];a[at+4+k]=e[k];a[at+8+k]=e[4+k];a[at+12+k]=e[8+k]}")
    public static native void camera(Three.Camera c, @JSByRef float[] a, int at);

    // ================= 影子貼圖 =================
    /**
     * 只有深度的影子貼圖（w × h，16 位元）：開啟硬體的深度比較（取樣一次就是 2 × 2 的平滑邊緣），
     * 把用不到的顏色附件拿掉（省記憶體）。失敗時傳回 null。
     */
    @JSBody(params = {"r", "w", "h"}, script = "try{var gl=r.getContext(),P=r.properties,rt0=r.getRenderTarget();while(gl.getError()){}"
            + "var dt=new THREE.DepthTexture(w,h,THREE.UnsignedShortType,THREE.UVMapping,THREE.ClampToEdgeWrapping,THREE.ClampToEdgeWrapping,THREE.LinearFilter,THREE.LinearFilter);"
            + "var rt=new THREE.WebGLRenderTarget(w,h,{minFilter:THREE.NearestFilter,magFilter:THREE.NearestFilter,format:THREE.RedFormat,type:THREE.UnsignedByteType,stencilBuffer:false,depthTexture:dt});rt.texture.generateMipmaps=false;"
            + "r.setRenderTarget(rt);gl.framebufferTexture2D(gl.FRAMEBUFFER,gl.COLOR_ATTACHMENT0,gl.TEXTURE_2D,null,0);gl.drawBuffers([gl.NONE]);gl.readBuffer(gl.NONE);"
            + "var ok=gl.checkFramebufferStatus(gl.FRAMEBUFFER)===gl.FRAMEBUFFER_COMPLETE;var ct=P.get(rt.texture).__webglTexture;if(ct)gl.deleteTexture(ct);"
            + "var t=P.get(dt).__webglTexture;r.state.activeTexture();r.state.bindTexture(gl.TEXTURE_2D,t);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_COMPARE_MODE,gl.COMPARE_REF_TO_TEXTURE);"
            + "gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_COMPARE_FUNC,gl.LEQUAL);gl.clearDepth(1);gl.depthMask(true);gl.clear(gl.DEPTH_BUFFER_BIT);r.state.reset();r.setRenderTarget(rt0);"
            + "if(!ok||gl.getError()){rt.dispose();dt.dispose();return null}return {rt:rt,dt:dt,w:w,h:h}}catch(e){console.warn('shadow map',e);return null}")
    public static native JSObject shadowMap(Three.Renderer r, int w, int h);

    /** 把影子貼圖接到著色器（which：0 車子、1 場景）。 */
    @JSBody(params = {"r", "m", "which"}, script = "var H=window.__g26L,o=which?H.s:H.d;r.properties.get(o).__webglTexture=r.properties.get(m.dt).__webglTexture;")
    public static native void bindShadow(Three.Renderer r, JSObject m, int which);

    @JSBody(params = {"m"}, script = "if(m){m.rt.dispose();m.dt.dispose()}")
    public static native void freeShadow(JSObject m);

    @JSBody(params = {"m"}, script = "return m.w;")
    public static native int shadowW(JSObject m);

    @JSBody(params = {"m"}, script = "return m.h;")
    public static native int shadowH(JSObject m);

    /** 只寫深度的材質（兩面都畫，加一點偏移）。 */
    @JSBody(script = "return new THREE.ShaderMaterial({vertexShader:'#include <common>\\nvoid main(){\\n#include <begin_vertex>\\n#include <project_vertex>\\n}',fragmentShader:'void main(){gl_FragColor=vec4(1.0);}',"
            + "side:THREE.DoubleSide,colorWrite:false,fog:false,toneMapped:false,polygonOffset:true,polygonOffsetFactor:1.5,polygonOffsetUnits:3});")
    public static native Three.Material depthMaterial();

    /** 用攝影機 cam 把場景（只畫圖層 layer）的深度畫進影子貼圖。 */
    @JSBody(params = {"r", "m", "scene", "cam", "mat", "layer"}, script = "var rt0=r.getRenderTarget(),ac=r.autoClear,sa=r.shadowMap.autoUpdate,bg=scene.background,om=scene.overrideMaterial;"
            + "cam.layers.set(layer);r.shadowMap.autoUpdate=false;r.autoClear=false;scene.background=null;scene.overrideMaterial=mat;r.setRenderTarget(m.rt);r.clear(false,true,false);"
            + "var sc=m.rt.scissor;sc.set(1,1,m.w-2,m.h-2);m.rt.scissorTest=true;r.setRenderTarget(m.rt);r.render(scene,cam);m.rt.scissorTest=false;"
            + "scene.overrideMaterial=om;scene.background=bg;r.autoClear=ac;r.shadowMap.autoUpdate=sa;r.setRenderTarget(rt0);")
    public static native void shadowPass(Three.Renderer r, JSObject m, Three.Scene scene, Three.Camera cam, Three.Material mat, int layer);

    /**
     * root 底下不透明、會投影子的網格加進圖層 layer（userData.flat＝貼地的面，不投影子；userData.q 大於 lv 的是這個畫質不顯示的）。
     * 載入中或依距離先藏起來的也算：暫時打開，傳回要還原的清單。
     */
    @JSBody(params = {"root", "layer", "lv"}, script = "var L=[],f=function(o){if(o.userData.q>lv){o.layers.disable(layer);return}if(!o.visible){L.push(o);o.visible=true}"
            + "var on=false;if(o.isMesh&&!o.userData.flat&&!(o.geometry&&o.geometry.isInstancedBufferGeometry)){var m=Array.isArray(o.material)?o.material[0]:o.material;on=!!m&&!m.transparent&&m.depthWrite!==false}"
            + "if(on)o.layers.enable(layer);else o.layers.disable(layer);for(var i=0;i<o.children.length;i++)f(o.children[i])};f(root);return L;")
    public static native JSObject castersOn(Three.Obj3D root, int layer, int lv);

    @JSBody(params = {"L"}, script = "for(var i=0;i<L.length;i++)L[i].visible=false;")
    public static native void castersOff(JSObject L);

    /** 正投影攝影機放在 (px, py, pz)，看向 (tx, ty, tz)，範圍 ±hw、±hh，深度 near 到 far；把「世界座標 → 貼圖座標與深度（0–1）」的三列寫進 a 的第 at 個起。 */
    @JSBody(params = {"c", "px", "py", "pz", "tx", "ty", "tz", "hw", "hh", "near", "far", "a", "at"}, script = "c.left=-hw;c.right=hw;c.top=hh;c.bottom=-hh;c.near=near;c.far=far;c.updateProjectionMatrix();"
            + "c.position.set(px,py,pz);c.up.set(0,1,0);c.lookAt(tx,ty,tz);c.updateMatrixWorld(true);c.matrixWorldInverse.copy(c.matrixWorld).invert();"
            + "var M=window.__g26S||(window.__g26S=new THREE.Matrix4());M.multiplyMatrices(c.projectionMatrix,c.matrixWorldInverse);var e=M.elements;"
            + "for(var r=0;r<3;r++)for(var k=0;k<4;k++)a[at+r*4+k]=e[k*4+r]*0.5+(k===3?0.5:0);")
    public static native void shadowCam(Three.Camera c, double px, double py, double pz, double tx, double ty, double tz, double hw, double hh, double near, double far, @JSByRef float[] a, int at);

    /** 一個物件（掛在場景最上層）目前的位置與轉角 → 第 i 個實例的矩陣。 */
    @JSBody(params = {"im", "i", "o"}, script = "o.updateMatrix();im.setMatrixAt(i,o.matrix);")
    public static native void instFrom(Three.Instanced im, int i, Three.Obj3D o);

    @JSBody(params = {"im", "n"}, script = "im.count=n;im.instanceMatrix.needsUpdate=true;")
    public static native void instCommit(Three.Instanced im, int n);
}
