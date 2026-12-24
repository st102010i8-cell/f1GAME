package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSObject;

/**
 * 濕路面、雨絲、水花與胎痕用到的 three.js 動作（4.0.0-alpha.12）：路面的倒影（把場景對著路面鏡射後畫進貼圖）、
 * 線段網格、只上傳改過的那一段頂點資料。
 */
public final class WetGl {
    private WetGl() {
    }

    /** 倒影共用的 uniform：貼圖、投影矩陣、路面的平面（法線、距離）。 */
    private static final String SHARED = "var H=window.__g26wet||(window.__g26wet={t:{value:null},m:{value:new THREE.Matrix4()},p:{value:new THREE.Vector4(0,1,0,0)}});";

    /** 這個材質（路面）可以取樣倒影。 */
    @JSBody(params = {"m"}, script = SHARED + "var p=m.onBeforeCompile;m.onBeforeCompile=function(sh,r){p.call(m,sh,r);sh.uniforms.gRefl=H.t;sh.uniforms.gRM=H.m;sh.uniforms.gRP=H.p};var k0=m.customProgramCacheKey();m.customProgramCacheKey=function(){return 'wet'+k0};")
    public static native void reflects(Three.Material m);

    @JSBody(script = SHARED + "var M={cam:new THREE.PerspectiveCamera(),rt:null,c:new THREE.Color(),n:new THREE.Vector3(),q:new THREE.Vector3(),v:new THREE.Vector3(),t:new THREE.Vector3(),r:new THREE.Matrix4(),pl:new THREE.Plane(),cp:new THREE.Vector4(),u:new THREE.Vector4()};M.cam.layers.set(0);return M;")
    public static native JSObject init();

    @JSBody(params = {"M"}, script = "return M.cam;")
    public static native Three.Camera camera(JSObject M);

    /**
     * 把主攝影機對著「通過 (px, py, pz)、法線 (nx, ny, nz)」的平面鏡射，並把近裁切面換成這個平面（往上 lift 公尺），
     * 平面以下的東西不會出現在倒影裡。攝影機在平面下方時傳回 false。
     */
    @JSBody(params = {"M", "cam", "px", "py", "pz", "nx", "ny", "nz", "lift"}, script = "var H=window.__g26wet,c=M.cam,n=M.n.set(nx,ny,nz).normalize(),q=M.q.set(px,py,pz);cam.updateMatrixWorld();"
            + "var v=M.v.setFromMatrixPosition(cam.matrixWorld),h=v.clone().sub(q).dot(n);if(h<0.05)return false;"
            + "var e=v.clone();v.addScaledVector(n,-2*h);M.r.extractRotation(cam.matrixWorld);var d=M.t.set(0,0,-1).applyMatrix4(M.r);d.addScaledVector(n,-2*d.dot(n));"
            + "c.position.copy(v);c.up.set(0,1,0).applyMatrix4(M.r).reflect(n);c.lookAt(v.x+d.x,v.y+d.y,v.z+d.z);c.near=cam.near;c.far=cam.far;c.updateMatrixWorld(true);c.matrixWorldInverse.copy(c.matrixWorld).invert();c.projectionMatrix.copy(cam.projectionMatrix);"
            + "H.m.value.set(.5,0,0,.5,0,.5,0,.5,0,0,.5,.5,0,0,0,1).multiply(c.projectionMatrix).multiply(c.matrixWorldInverse);H.p.value.set(n.x,n.y,n.z,-n.dot(q));"
            + "q.addScaledVector(n,lift);M.pl.setFromNormalAndCoplanarPoint(n,q).applyMatrix4(c.matrixWorldInverse);var k=M.cp.set(M.pl.normal.x,M.pl.normal.y,M.pl.normal.z,M.pl.constant),E=c.projectionMatrix.elements,u=M.u;"
            + "u.x=(Math.sign(k.x)+E[8])/E[0];u.y=(Math.sign(k.y)+E[9])/E[5];u.z=-1;u.w=(1+E[10])/E[14];k.multiplyScalar(2/k.dot(u));E[2]=k.x;E[6]=k.y;E[10]=k.z+1;E[14]=k.w;c.projectionMatrixInverse.copy(c.projectionMatrix).invert();return true;")
    public static native boolean pose(JSObject M, Three.Camera cam, double px, double py, double pz, double nx, double ny, double nz, double lift);

    /** 把場景畫進倒影貼圖（畫布的 k 倍、寬最多 max）；沒有東西的地方是透明的（由著色器補上天空）。傳回繪製次數。 */
    @JSBody(params = {"M", "r", "scene", "k", "max"}, script = "var H=window.__g26wet,s=r.getDrawingBufferSize(new THREE.Vector2()),w=Math.min(max,Math.round(s.x*k)),h=Math.max(1,Math.round(w*s.y/s.x));"
            + "if(!M.rt){M.rt=new THREE.WebGLRenderTarget(w,h,{minFilter:THREE.LinearFilter,magFilter:THREE.LinearFilter,format:THREE.RGBAFormat,stencilBuffer:false});M.rt.texture.encoding=THREE.sRGBEncoding;M.rt.texture.generateMipmaps=false}"
            + "else if(M.rt.width!==w||M.rt.height!==h)M.rt.setSize(w,h);"
            + "var rt0=r.getRenderTarget(),sh=r.shadowMap.autoUpdate,ac=r.autoClear,al=r.getClearAlpha();r.getClearColor(M.c);H.t.value=null;r.shadowMap.autoUpdate=false;r.autoClear=true;r.setClearColor(0,0);"
            + "r.setRenderTarget(M.rt);r.render(scene,M.cam);var n=r.info.render.calls;r.setRenderTarget(rt0);r.setClearColor(M.c,al);r.shadowMap.autoUpdate=sh;r.autoClear=ac;H.t.value=M.rt.texture;return n;")
    public static native int render(JSObject M, Three.Renderer r, Three.Scene scene, double k, int max);

    /** 不用倒影時把貼圖釋放。 */
    @JSBody(params = {"M"}, script = "if(M.rt){M.rt.dispose();M.rt=null;window.__g26wet.t.value=null}")
    public static native void free(JSObject M);

    /** 主畫面畫布的高度（像素）。 */
    @JSBody(params = {"r"}, script = "return r.domElement.height;")
    public static native int height(Three.Renderer r);

    @JSBody(params = {"g", "m"}, script = "var l=new THREE.LineSegments(g,m);l.frustumCulled=false;return l;")
    public static native Three.Obj3D lines(Three.Geometry g, Three.Material m);

    /** 只畫前 n 個頂點（或索引）。 */
    @JSBody(params = {"g", "n"}, script = "g.setDrawRange(0,n);")
    public static native void range(Three.Geometry g, int n);

    /** 頂點屬性從第 at 個 float 起改了 n 個：只上傳這一段（要在同一格裡只呼叫一次）。 */
    @JSBody(params = {"a", "at", "n"}, script = "a.updateRange.offset=at;a.updateRange.count=n;a.needsUpdate=true;")
    public static native void upload(Three.Attr a, int at, int n);

    /** 著色器材質的一個 float 陣列 uniform（與 Java 共用記憶體）。 */
    @JSBody(params = {"u", "k", "a"}, script = "u[k]={value:a};")
    public static native void uniform(JSObject u, String k, @JSByRef float[] a);
}
