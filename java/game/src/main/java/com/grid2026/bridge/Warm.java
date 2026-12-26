package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;

/**
 * 把一個場景的著色器與貼圖分散到很多格準備好（4.0.0-alpha.73）。{@code renderer.compile} 每個著色器一編譯就馬上問結果，
 * 瀏覽器只好停下來等，二十幾個排在同一格就會卡住。這裡分成三段，每次呼叫都有時間上限：
 * <ol>
 * <li>{@link #link}：先全部送去編譯，不問結果（three.js 問的時候先回答「沒有 uniform」），瀏覽器可以在背景一起編譯。</li>
 * <li>{@link #ready}：編譯好的才去問結果，補上 uniform 的位置。沒有 KHR_parallel_shader_compile 的瀏覽器不知道好了沒，就一次問一個。</li>
 * <li>{@link #textures}：貼圖先上傳。</li>
 * <li>{@link #draw}：每個著色器先畫一個用到它的物件，一格兩個；有些顯示卡驅動要到第一次畫才真的準備好。</li>
 * </ol>
 * link 之後、ready 傳回 true 之前，不可以畫這個場景。
 */
public final class Warm {
    private Warm() {
    }

    /** 開始準備一個場景：回傳進度，交給下面幾個方法。 */
    @JSBody(params = {"r", "scene", "cam"}, script = "var gl=r.getContext(),L=[],T=[],seen=new Set(),tex=function(t){if(t&&t.isTexture&&!seen.has(t)){seen.add(t);T.push(t)}};"
            + "scene.traverse(function(o){var m=o.material;if(!m)return;L.push(o);(Array.isArray(m)?m:[m]).forEach(function(m){['map','emissiveMap','normalMap','alphaMap','matcap','envMap'].forEach(function(k){tex(m[k])});"
            + "for(var k in m.uniforms||{})tex(m.uniforms[k]&&m.uniforms[k].value)})});"
            + "var P=window.G26P;if(P)['suit','formal','skin'].forEach(function(s){var c=P[s]&&P[s].tx;for(var k in c||{})tex(c[k])});"
            + "return{r:r,gl:gl,scene:scene,cam:cam,L:L,T:T,i:0,j:0,wait:[],seq:[],x:gl.getExtension('KHR_parallel_shader_compile'),t0:0};")
    public static native JSObject begin(JSObject r, JSObject scene, JSObject cam);

    /** 送出編譯，最多花 ms 毫秒；全部送完傳回 true。 */
    @JSBody(params = {"w", "ms"}, script = "var gl=w.gl,S=w.scene,ps=w.r.info.programs,n=ps.length,end=performance.now()+ms,C=ps.length?ps[0].getUniforms().constructor:null;"
            + "if(!C){w.r.compile(S,w.cam);w.i=w.L.length;return true}"
            + "var q=C.seqWithValue,own=Object.prototype.hasOwnProperty,set=function(o,k,f){var had=own.call(o,k),v=o[k];o[k]=f;return function(){if(had)o[k]=v;else delete o[k]}},gp=gl.getProgramParameter,"
            + "undo=[set(gl,'getProgramParameter',function(p,k){return k===35714?true:k===35718?0:gp.call(gl,p,k)}),set(gl,'getProgramInfoLog',function(){return''}),set(gl,'getShaderInfoLog',function(){return''}),"
            + "set(C,'seqWithValue',function(seq,u){var a=q.call(C,seq,u);if(!seq.length)w.seq.push({a:a,seq:seq,u:u});return a}),"
            + "set(S,'traverse',function(f){do f(w.L[w.i++]);while(w.i<w.L.length&&performance.now()<end)})];"
            + "try{if(w.i<w.L.length)w.r.compile(S,w.cam)}finally{undo.forEach(function(f){f()})}"
            + "for(var i=n;i<ps.length;i++)w.wait.push(ps[i]);gl.flush();w.t0=performance.now();return w.i>=w.L.length;")
    public static native boolean link(JSObject w, double ms);

    /** 把編譯好的收進來，最多花 ms 毫秒；全部好了傳回 true。背景編譯超過 4 秒就直接等它。 */
    @JSBody(params = {"w", "ms"}, script = "var gl=w.gl,now=performance.now(),end=now+ms,late=now-w.t0>4000;"
            + "for(var i=0;i<w.wait.length&&performance.now()<end;){var p=w.wait[i];if(w.x&&!late&&!gl.getProgramParameter(p.program,w.x.COMPLETION_STATUS_KHR)){i++;continue}"
            + "w.wait.splice(i,1);if(!gl.getProgramParameter(p.program,35714))console.error('[warm] '+p.name+' '+gl.getProgramInfoLog(p.program));"
            + "var E=p.getUniforms(),C=E.constructor,N=new C(gl,p.program),old=E.seq;E.seq=N.seq;E.map=N.map;"
            + "w.seq.forEach(function(s){if(s.seq===old){var v=C.seqWithValue(N.seq,s.u);for(var k=0;k<v.length;k++)s.a.push(v[k])}});p.getAttributes()}"
            + "return!w.wait.length;")
    public static native boolean ready(JSObject w, double ms);

    /** 上傳貼圖，最多花 ms 毫秒；全部傳完傳回 true。 */
    @JSBody(params = {"w", "ms"}, script = "var end=performance.now()+ms;while(w.j<w.T.length&&performance.now()<end)w.r.initTexture(w.T[w.j++]);return w.j>=w.T.length;")
    public static native boolean textures(JSObject w, double ms);

    /** 每次畫 n 個還沒畫過的著色器（畫到畫布上，要在黑幕後面）；全部畫過傳回 true。 */
    @JSBody(params = {"w", "n"}, script = "var P=w.r.properties;if(!w.D){var seen={};w.D=w.L.filter(function(o){var m=Array.isArray(o.material)?o.material[0]:o.material,p=P.get(m).currentProgram;if(!p||!o.visible||!m.visible||seen[p.id])return false;return seen[p.id]=true});w.k=0}"
            + "if(w.k>=w.D.length)return true;var S=w.L.map(function(o){var m=o.layers.mask;o.layers.mask=0;return m}),B=w.D.slice(w.k,w.k+=n),F=B.map(function(o){var f=o.frustumCulled;o.frustumCulled=false;o.layers.mask=1;return f});"
            + "try{w.r.render(w.scene,w.cam)}finally{w.L.forEach(function(o,i){o.layers.mask=S[i]});B.forEach(function(o,i){o.frustumCulled=F[i]})}return w.k>=w.D.length;")
    public static native boolean draw(JSObject w, int n);
}
