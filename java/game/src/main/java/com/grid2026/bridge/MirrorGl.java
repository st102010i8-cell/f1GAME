package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;

/**
 * 後照鏡用的 three.js 小動作（3.3）：低解析度的 render target、往後看的攝影機、圖層（後照鏡不畫的東西放在圖層 1）、
 * 駕駛艙兩面鏡片、畫面上方寬幅後視畫面的疊圖（setViewport／setScissor，只畫在後照鏡框裡）。
 *
 * <p>鏡中的左右與真的後照鏡一樣：往後看的攝影機拍到的畫面左右翻過來再貼上，所以從左後方接近的車出現在鏡子左邊。
 */
public final class MirrorGl {
    private MirrorGl() {
    }

    /** 後照鏡不畫的東西放在這一層；主攝影機兩層都看。 */
    public static final int SKIP_LAYER = 1;

    /** 物件與它底下全部只放在圖層 l。 */
    @JSBody(params = {"o", "l"}, script = "if(o)o.traverse(function(c){c.layers.set(l)});")
    public static native void layerOnly(Three.Obj3D o, int l);

    /** 攝影機多看一個圖層。 */
    @JSBody(params = {"c", "l"}, script = "c.layers.enable(l);")
    public static native void enableLayer(Three.Camera c, int l);

    /** root 底下標了 userData.nomir 的物件（含它底下全部）放到圖層 l；傳回放了幾個。 */
    @JSBody(params = {"root", "l"}, script = "var n=0;if(!root)return 0;root.traverse(function(o){if(o.userData&&o.userData.nomir){o.traverse(function(c){c.layers.set(l)});n++}});return n;")
    public static native int tagSkip(Three.Obj3D root, int l);

    /**
     * 建立後照鏡：render target（w × h）、往後看的攝影機（視角 50°）、上方疊圖用的正交攝影機與四邊形
     * （左右翻轉取樣、圓角以外不畫）。
     */
    @JSBody(params = {"w", "h"}, script = "var M={w:w,h:h,calls:0,sz:new THREE.Vector2(),p:new THREE.Vector3(),q:new THREE.Vector3(),"
            + "rt:new THREE.WebGLRenderTarget(w,h,{minFilter:THREE.LinearFilter,magFilter:THREE.LinearFilter,format:THREE.RGBAFormat,depthBuffer:true,stencilBuffer:false}),"
            + "cam:new THREE.PerspectiveCamera(50,w/h,0.3,7000),scene:new THREE.Scene(),ocam:new THREE.OrthographicCamera(-1,1,1,-1,-1,1)};"
            + "M.rt.texture.encoding=THREE.sRGBEncoding;M.rt.texture.generateMipmaps=false;M.cam.layers.set(0);"
            + "M.mat=new THREE.ShaderMaterial({uniforms:{map:{value:M.rt.texture},px:{value:new THREE.Vector2(300,104)},rad:{value:10},alpha:{value:1}},depthTest:false,depthWrite:false,transparent:true,"
            + "vertexShader:'varying vec2 vUv;void main(){vUv=uv;gl_Position=vec4(position.xy,0.0,1.0);}',"
            + "fragmentShader:'uniform sampler2D map;uniform vec2 px;uniform float rad;uniform float alpha;varying vec2 vUv;void main(){vec2 p=vUv*px;vec2 q=min(p,px-p);"
            + "if(q.x<rad&&q.y<rad&&length(vec2(rad)-q)>rad)discard;vec4 c=texture2D(map,vec2(1.0-vUv.x,vUv.y));gl_FragColor=vec4(c.rgb,alpha);}'});"
            + "var qd=new THREE.Mesh(new THREE.PlaneGeometry(2,2),M.mat);qd.frustumCulled=false;M.scene.add(qd);M.scene.matrixAutoUpdate=false;qd.matrixAutoUpdate=false;"
            // three.js 的 Points 大小照整個畫布的高度算，畫進小張的後照鏡時會大好幾倍（夜間的燈暈蓋成一片白、遠處的樹太大）：照高度比例縮小
            + "var P=THREE.Points.prototype;P.onBeforeRender=function(r,s,c,g,m){if(c!==M.cam||!m.isPointsMaterial)return;M.ps=m.size;m.size*=M.h/r.getDrawingBufferSize(M.sz).y};"
            + "P.onAfterRender=function(r,s,c,g,m){if(c===M.cam&&m.isPointsMaterial)m.size=M.ps};return M;")
    public static native JSObject init(int w, int h);

    /** 換 render target 的大小（不同時才換）。 */
    @JSBody(params = {"M", "w", "h"}, script = "if(M.w===w&&M.h===h)return;M.w=w;M.h=h;M.rt.setSize(w,h);M.cam.aspect=w/h;M.cam.updateProjectionMatrix();")
    public static native void setSize(JSObject M, int w, int h);

    /** 往後看的攝影機。 */
    @JSBody(params = {"M"}, script = "return M.cam;")
    public static native Three.Camera camera(JSObject M);

    /** 後照鏡的貼圖（駕駛艙鏡片用）。 */
    @JSBody(params = {"M"}, script = "return M.rt.texture;")
    public static native Three.Texture texture(JSObject M);

    /**
     * 攝影機放在車的座標 (0, y, z) 往 (0, ly, lz) 看（車頭是 +z）：在駕駛頭部後上方、尾翼後面，拍不到自己的車。
     * 上方向用世界的 +y（不跟著車側傾，畫面比較穩）。
     */
    @JSBody(params = {"M", "g", "y", "z", "ly", "lz"}, script = "g.updateMatrixWorld(true);var mw=g.matrixWorld;M.cam.position.set(0,y,z).applyMatrix4(mw);"
            + "M.q.set(0,ly,lz).applyMatrix4(mw);M.cam.up.set(0,1,0);M.cam.lookAt(M.q);M.cam.updateMatrixWorld(true);")
    public static native void pose(JSObject M, Three.Obj3D g, double y, double z, double ly, double lz);

    /** 把場景畫進 render target（不更新陰影貼圖），傳回這次的繪製次數。 */
    @JSBody(params = {"M", "r", "scene"}, script = "var rt0=r.getRenderTarget(),sh=r.shadowMap.autoUpdate,ac=r.autoClear;r.shadowMap.autoUpdate=false;r.autoClear=true;"
            + "r.setRenderTarget(M.rt);r.render(scene,M.cam);M.calls=r.info.render.calls;r.setRenderTarget(rt0);r.shadowMap.autoUpdate=sh;r.autoClear=ac;return M.calls;")
    public static native int renderTarget(JSObject M, Three.Renderer r, Three.Scene scene);

    /**
     * 上方後視畫面：在畫面上 (x, y, w, h)（CSS px，y 從上面算）畫後照鏡的內容，圓角半徑 rad（CSS px），不透明度 al（3.4：0.6–1）。
     * 畫完把 viewport、scissor 還原成整個畫布。
     */
    @JSBody(params = {"M", "r", "x", "y", "w", "h", "rad", "al"}, script = "r.getSize(M.sz);var W=M.sz.x,H=M.sz.y,yb=H-y-h;if(w<2||h<2)return;"
            + "var ac=r.autoClear,sh=r.shadowMap.autoUpdate;r.autoClear=false;r.shadowMap.autoUpdate=false;"
            + "var pr=r.getPixelRatio();M.mat.uniforms.px.value.set(w*pr,h*pr);M.mat.uniforms.rad.value=rad*pr;M.mat.uniforms.alpha.value=al;"
            + "r.setScissorTest(true);r.setScissor(x,yb,w,h);r.setViewport(x,yb,w,h);r.render(M.scene,M.ocam);"
            + "r.setScissorTest(false);r.setScissor(0,0,W,H);r.setViewport(0,0,W,H);r.autoClear=ac;r.shadowMap.autoUpdate=sh;")
    public static native void overlay(JSObject M, Three.Renderer r, double x, double y, double w, double h, double rad, double al);

    /**
     * 駕駛艙的一面鏡片：鏡框後面（朝駕駛那一面）一塊 w × h 的平面，貼後照鏡畫面的一段：
     * 畫面上左邊緣取原圖 u0、右邊緣取 u1，上下取 v0..v1。只放在圖層 0 以外（後照鏡自己不畫它）。
     */
    @JSBody(params = {"M", "g", "x", "y", "z", "w", "h", "u0", "u1", "v0", "v1"}, script = "var geo=new THREE.PlaneGeometry(w,h),uv=geo.attributes.uv;"
            + "for(var i=0;i<uv.count;i++){var a=uv.getX(i),b=uv.getY(i);uv.setXY(i,u0+(u1-u0)*a,v0+(v1-v0)*b)}uv.needsUpdate=true;"
            + "var mat=new THREE.MeshBasicMaterial({map:M.rt.texture,fog:false,toneMapped:false});var m=new THREE.Mesh(geo,mat);"
            + "m.position.set(x,y,z);m.rotation.y=Math.PI;m.layers.set(1);m.visible=false;m.userData.mirrorGlass=1;g.add(m);return m;")
    public static native Three.Mesh glass(JSObject M, Three.Obj3D g, double x, double y, double z, double w, double h, double u0, double u1, double v0, double v1);

    /** 釋放鏡片的幾何與材質（換車、離開比賽時）。 */
    @JSBody(params = {"m"}, script = "if(!m)return;if(m.parent)m.parent.remove(m);m.geometry.dispose();m.material.dispose();")
    public static native void freeGlass(Three.Mesh m);

    /** 把點 (x, y, z)（物件 g 的座標）投影到攝影機畫面，寫進 out：NDC x、y、在不在攝影機前方（1／0）。 */
    @JSBody(params = {"M", "g", "cam", "x", "y", "z", "out"}, script = "M.p.set(x,y,z).applyMatrix4(g.matrixWorld);var c=M.p.clone().applyMatrix4(cam.matrixWorldInverse);"
            + "M.p.project(cam);out[0]=M.p.x;out[1]=M.p.y;out[2]=c.z<0?1:0;")
    public static native void project(JSObject M, Three.Obj3D g, Three.Camera cam, double x, double y, double z, @org.teavm.jso.JSByRef double[] out);
}
