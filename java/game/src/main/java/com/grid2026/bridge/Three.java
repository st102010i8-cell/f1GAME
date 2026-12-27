package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.JSProperty;

/**
 * Three.js（r128，由 index.html 以函式庫檔案載入）的綁定：場景物件、幾何、材質、貼圖、燈光、攝影機與渲染器。
 *
 * <p>建構子都包成本類別的靜態方法（{@code new THREE.X(...)}），物件本身用 JSObject 介面呼叫。
 * 材質參數用 {@link Params} 組成一般的 JavaScript 物件。陣列：Java 的 float[]／int[] 直接以
 * Float32Array／Int32Array 傳入（不複製）。
 */
public final class Three {
    private Three() {
    }

    // ---- 常數（three.js r128 的值） ----
    public static final int FRONT_SIDE = 0, BACK_SIDE = 1, DOUBLE_SIDE = 2;
    public static final int SRGB_ENCODING = 3001;
    public static final int REPEAT_WRAPPING = 1000;
    public static final int CLAMP_WRAPPING = 1001;
    public static final int PCF_SOFT_SHADOW_MAP = 2;

    // ================= 數學 =================
    public interface Vec3 extends JSObject {
        @JSProperty
        double getX();

        @JSProperty
        void setX(double v);

        @JSProperty
        double getY();

        @JSProperty
        void setY(double v);

        @JSProperty
        double getZ();

        @JSProperty
        void setZ(double v);

        Vec3 set(double x, double y, double z);

        Vec3 copy(Vec3 v);

        Vec3 clone();

        Vec3 add(Vec3 v);

        Vec3 sub(Vec3 v);

        Vec3 addScaledVector(Vec3 v, double s);

        Vec3 normalize();

        double length();

        Vec3 applyMatrix4(Matrix4 m);

        Vec3 applyQuaternion(Quat q);

        Vec3 multiplyScalar(double s);

        Vec3 addVectors(Vec3 a, Vec3 b);

        Vec3 lerpVectors(Vec3 a, Vec3 b, double t);

        double distanceTo(Vec3 v);
    }

    public interface Euler extends JSObject {
        @JSProperty
        double getX();

        @JSProperty
        void setX(double v);

        @JSProperty
        double getY();

        @JSProperty
        void setY(double v);

        @JSProperty
        double getZ();

        @JSProperty
        void setZ(double v);

        Euler set(double x, double y, double z, String order);
    }

    public interface Quat extends JSObject {
        Quat setFromUnitVectors(Vec3 a, Vec3 b);

        Quat set(double x, double y, double z, double w);

        Quat copy(Quat q);
    }

    public interface Matrix4 extends JSObject {
        Matrix4 copy(Matrix4 m);

        Matrix4 invert();

        Matrix4 multiplyMatrices(Matrix4 a, Matrix4 b);
    }

    public interface Color extends JSObject {
        @JSProperty
        double getR();

        @JSProperty
        double getG();

        @JSProperty
        double getB();

        Color setRGB(double r, double g, double b);

        Color setHex(int hex);

        Color set(String css);

        Color copy(Color c);

        Color convertSRGBToLinear();

        Color lerp(Color c, double t);

        Color offsetHSL(double h, double s, double l);

        /** 3.5：六位十六進位色碼（沒有 #）。 */
        String getHexString();

        Color multiplyScalar(double s);

        Color add(Color c);

        Color clone();
    }

    // ================= 物件 =================
    @JSFunctor
    public interface Visit extends JSObject {
        void visit(Obj3D o);
    }

    public interface Obj3D extends JSObject {
        @JSProperty
        Vec3 getPosition();

        @JSProperty
        Euler getRotation();

        @JSProperty
        Vec3 getScale();

        @JSProperty
        Quat getQuaternion();

        @JSProperty
        Vec3 getUp();

        @JSProperty
        Matrix4 getMatrix();

        @JSProperty
        Matrix4 getMatrixWorld();

        @JSProperty
        Obj3D getParent();

        @JSProperty
        boolean isVisible();

        @JSProperty
        void setVisible(boolean v);

        @JSProperty
        void setCastShadow(boolean v);

        @JSProperty
        boolean isCastShadow();

        @JSProperty
        void setReceiveShadow(boolean v);

        @JSProperty
        boolean isReceiveShadow();

        @JSProperty
        void setRenderOrder(double v);

        @JSProperty
        double getRenderOrder();

        @JSProperty
        void setFrustumCulled(boolean v);

        @JSProperty
        boolean isFrustumCulled();

        @JSProperty
        JSObject getUserData();

        @JSProperty
        JSObject getChildren();

        @JSProperty("isMesh")
        boolean isMeshObject();

        @JSProperty("isInstancedMesh")
        boolean isInstanced();

        void add(Obj3D o);

        void remove(Obj3D o);

        void updateMatrix();

        void updateMatrixWorld(boolean force);

        void lookAt(Vec3 v);

        void lookAt(double x, double y, double z);

        void traverse(Visit v);
    }

    public interface Mesh extends Obj3D {
        @JSProperty
        Geometry getGeometry();

        @JSProperty
        void setGeometry(Geometry g);

        @JSProperty
        Material getMaterial();

        @JSProperty
        void setMaterial(Material m);

        @JSProperty("material")
        void setMaterials(JSObject arr);

        @JSProperty("material")
        JSObject getMaterialAny();
    }

    public interface Instanced extends Mesh {
        @JSProperty
        int getCount();

        @JSProperty
        void setCount(int n);

        void setMatrixAt(int i, Matrix4 m);

        void setColorAt(int i, Color c);

        void dispose();
    }

    public interface Scene extends Obj3D {
        @JSProperty
        Fog getFog();

        @JSProperty
        void setFog(Fog f);
    }

    public interface Fog extends JSObject {
        @JSProperty
        Color getColor();

        @JSProperty
        void setNear(double v);

        @JSProperty
        void setFar(double v);
    }

    public interface Camera extends Obj3D {
        @JSProperty
        double getFov();

        @JSProperty
        void setFov(double v);

        @JSProperty
        void setAspect(double v);

        @JSProperty
        double getNear();

        @JSProperty
        void setNear(double v);

        @JSProperty
        void setFar(double v);

        void updateProjectionMatrix();
    }

    public interface Light extends Obj3D {
        @JSProperty
        Color getColor();

        @JSProperty
        void setIntensity(double v);

        @JSProperty
        double getIntensity();

        @JSProperty
        Obj3D getTarget();

        @JSProperty
        JSObject getShadow();
    }

    // ================= 幾何 =================
    public interface Attr extends JSObject {
        @JSProperty
        int getCount();

        @JSProperty
        void setNeedsUpdate(boolean v);

        double getX(int i);

        double getY(int i);

        double getZ(int i);

        void setXY(int i, double x, double y);

        void setXYZ(int i, double x, double y, double z);

        void setXYZW(int i, double x, double y, double z, double w);
    }

    public interface Geometry extends JSObject {
        void setAttribute(String name, Attr a);

        Attr getAttribute(String name);

        @JSProperty
        Attr getIndex();

        @JSProperty
        String getType();

        void computeVertexNormals();

        void computeBoundingSphere();

        Geometry rotateX(double a);

        Geometry rotateY(double a);

        Geometry rotateZ(double a);

        Geometry translate(double x, double y, double z);

        /** 3.5：縮放幾何（樹冠的形狀）。 */
        Geometry scale(double x, double y, double z);

        Geometry applyMatrix4(Matrix4 m);

        Geometry clone();

        Geometry toNonIndexed();

        void dispose();
    }

    public interface Material extends JSObject {
        @JSProperty
        Color getColor();

        @JSProperty
        Texture getMap();

        @JSProperty
        void setOpacity(double v);

        @JSProperty
        void setVisible(boolean v);

        @JSProperty
        void setNeedsUpdate(boolean v);

        @JSProperty
        JSObject getUniforms();

        Material clone();

        void dispose();
    }

    public interface Texture extends JSObject {
        @JSProperty
        void setWrapS(int v);

        @JSProperty
        void setWrapT(int v);

        @JSProperty
        void setEncoding(int v);

        @JSProperty
        void setAnisotropy(int v);

        @JSProperty
        void setNeedsUpdate(boolean v);

        void dispose();
    }

    public interface Renderer extends JSObject {
        void setPixelRatio(double r);

        double getPixelRatio();

        void setSize(double w, double h, boolean style);

        void render(Scene s, Camera c);

        @JSProperty
        void setOutputEncoding(int v);

        void compile(Scene s, Camera c);
    }

    // ================= 建構 =================
    @JSBody(script = "return new THREE.Scene();")
    public static native Scene scene();

    @JSBody(script = "return new THREE.Group();")
    public static native Obj3D group();

    @JSBody(script = "return new THREE.Object3D();")
    public static native Obj3D obj3d();

    @JSBody(params = {"g", "m"}, script = "return new THREE.Mesh(g,m);")
    public static native Mesh mesh(Geometry g, Material m);

    /** 多個材質（每一面一個，BoxGeometry 的六面）。 */
    @JSBody(params = {"g", "m"}, script = "return new THREE.Mesh(g,m);")
    public static native Mesh meshMulti(Geometry g, JSObject materials);

    @JSBody(params = {"g", "m", "n"}, script = "return new THREE.InstancedMesh(g,m,n);")
    public static native Instanced instanced(Geometry g, Material m, int n);

    @JSBody(params = {"fov", "aspect", "near", "far"}, script = "return new THREE.PerspectiveCamera(fov,aspect,near,far);")
    public static native Camera perspective(double fov, double aspect, double near, double far);

    @JSBody(params = {"canvas"}, script = "var r=new THREE.WebGLRenderer({canvas:canvas,antialias:true,logarithmicDepthBuffer:true});"
            + "r.shadowMap.enabled=true;r.shadowMap.type=THREE.PCFSoftShadowMap;r.outputEncoding=THREE.sRGBEncoding;return r;")
    public static native Renderer renderer(Dom.El canvas);

    @JSBody(params = {"r"}, script = "return r.capabilities.getMaxAnisotropy();")
    public static native int maxAnisotropy(Renderer r);

    @JSBody(params = {"r"}, script = "return r.info.render.calls;")
    public static native int drawCalls(Renderer r);

    @JSBody(params = {"r"}, script = "return r.info.render.triangles;")
    public static native int triangles(Renderer r);

    @JSBody(params = {"x", "y", "z"}, script = "return new THREE.Vector3(x,y,z);")
    public static native Vec3 vec3(double x, double y, double z);

    @JSBody(params = {"hex"}, script = "return new THREE.Color(hex);")
    public static native Color color(int hex);

    @JSBody(params = {"css"}, script = "return new THREE.Color(css);")
    public static native Color color(String css);

    @JSBody(params = {"r", "g", "b"}, script = "return new THREE.Color(r,g,b);")
    public static native Color colorRGB(double r, double g, double b);

    @JSBody(params = {"c", "near", "far"}, script = "return new THREE.Fog(c,near,far);")
    public static native Fog fog(int c, double near, double far);

    @JSBody(params = {"sky", "ground", "i"}, script = "return new THREE.HemisphereLight(sky,ground,i);")
    public static native Light hemi(int sky, int ground, double i);

    @JSBody(params = {"c", "i"}, script = "return new THREE.DirectionalLight(c,i);")
    public static native Light directional(int c, double i);

    /** 陰影攝影機的範圍與偏移（原 renderer.js 的設定）。 */
    @JSBody(params = {"l", "half", "near", "far", "bias", "nbias"}, script = "var sc=l.shadow.camera;sc.left=-half;sc.right=half;sc.top=half;sc.bottom=-half;"
            + "sc.near=near;sc.far=far;l.shadow.bias=bias;l.shadow.normalBias=nbias;sc.updateProjectionMatrix();")
    public static native void shadowSetup(Light l, double half, double near, double far, double bias, double nbias);

    @JSBody(params = {"l", "on"}, script = "l.castShadow=on;")
    public static native void castShadow(Light l, boolean on);

    // ---- 幾何 ----
    @JSBody(script = "return new THREE.BufferGeometry();")
    public static native Geometry geometry();

    @JSBody(params = {"w", "h", "d"}, script = "return new THREE.BoxGeometry(w,h,d);")
    public static native Geometry box(double w, double h, double d);

    @JSBody(params = {"w", "h"}, script = "return new THREE.PlaneGeometry(w,h);")
    public static native Geometry plane(double w, double h);

    @JSBody(params = {"w", "h", "nx", "ny"}, script = "return new THREE.PlaneGeometry(w,h,nx,ny);")
    public static native Geometry planeSeg(double w, double h, int nx, int ny);

    @JSBody(params = {"r", "ws", "hs"}, script = "return new THREE.SphereGeometry(r,ws,hs);")
    public static native Geometry sphere(double r, int ws, int hs);

    @JSBody(params = {"r", "ws", "hs", "p0", "pl", "t0", "tl"}, script = "return new THREE.SphereGeometry(r,ws,hs,p0,pl,t0,tl);")
    public static native Geometry spherePart(double r, int ws, int hs, double p0, double pl, double t0, double tl);

    @JSBody(params = {"rt", "rb", "h", "seg"}, script = "return new THREE.CylinderGeometry(rt,rb,h,seg);")
    public static native Geometry cylinder(double rt, double rb, double h, int seg);

    @JSBody(params = {"r", "seg"}, script = "return new THREE.CircleGeometry(r,seg);")
    public static native Geometry circle(double r, int seg);

    @JSBody(params = {"ri", "ro", "seg"}, script = "return new THREE.RingGeometry(ri,ro,seg);")
    public static native Geometry ring(double ri, double ro, int seg);

    @JSBody(params = {"r", "tube", "rs", "ts"}, script = "return new THREE.TorusGeometry(r,tube,rs,ts);")
    public static native Geometry torus(double r, double tube, int rs, int ts);

    /** 旋轉體：pts = [x0, y0, x1, y1, …]（THREE.Vector2）。 */
    @JSBody(params = {"pts", "seg"}, script = "var p=[];for(var i=0;i<pts.length;i+=2)p.push(new THREE.Vector2(pts[i],pts[i+1]));return new THREE.LatheGeometry(p,seg);")
    public static native Geometry lathe(@JSByRef double[] pts, int seg);

    /** 平面多邊形擠出成厚 depth 的板（pts = [x0, y0, …]，第一點 moveTo，其餘 lineTo，最後封閉）。 */
    /** 沿 Catmull-Rom 曲線的管子（pts = [x0, y0, z0, …]）。 */
    @JSBody(params = {"pts", "seg", "r", "rs"}, script = "var p=[];for(var i=0;i<pts.length;i+=3)p.push(new THREE.Vector3(pts[i],pts[i+1],pts[i+2]));"
            + "return new THREE.TubeGeometry(new THREE.CatmullRomCurve3(p),seg,r,rs);")
    public static native Geometry tube(@JSByRef double[] pts, int seg, double r, int rs);

    // ---- 頂點資料 ----
    /** float32 頂點屬性（與 Java 陣列共用記憶體）。 */
    @JSBody(params = {"a", "n"}, script = "return new THREE.BufferAttribute(a,n);")
    public static native Attr attr(@JSByRef float[] a, int n);

    /** float32 頂點屬性（複製一份，Java 陣列之後可以再用）。 */
    @JSBody(params = {"a", "len", "n"}, script = "return new THREE.BufferAttribute(new Float32Array(a.subarray(0,len)),n);")
    public static native Attr attrCopy(@JSByRef float[] a, int len, int n);

    /** 三角形索引（Uint32，複製前 len 個）。 */
    /** 大網格的一塊：和 g 共用頂點，只有自己的索引與包圍球（鏡頭外的塊就不畫）。 */
    @JSBody(params = {"g", "a", "x", "y", "z", "r"}, script = "var t=new THREE.BufferGeometry();for(var k in g.attributes)t.setAttribute(k,g.attributes[k]);t.setIndex(new THREE.BufferAttribute(new Uint32Array(a),1));"
            + "t.boundingSphere=new THREE.Sphere(new THREE.Vector3(x,y,z),r);return t;")
    public static native Geometry tile(Geometry g, @JSByRef int[] a, double x, double y, double z, double r);

    @JSBody(params = {"g", "a", "len"}, script = "g.setIndex(new THREE.BufferAttribute(new Uint32Array(a.subarray(0,len)),1));")
    public static native void index(Geometry g, @JSByRef int[] a, int len);

    // ---- 材質 ----
    @JSBody(params = {"p"}, script = "return new THREE.MeshLambertMaterial(p);")
    public static native Material lambert(JSObject p);

    @JSBody(params = {"p"}, script = "return new THREE.MeshBasicMaterial(p);")
    public static native Material basic(JSObject p);

    @JSBody(params = {"p"}, script = "return new THREE.MeshStandardMaterial(p);")
    public static native Material standard(JSObject p);

    @JSBody(params = {"p"}, script = "return new THREE.ShaderMaterial(p);")
    public static native Material shader(JSObject p);

    /** 著色器的 uniform：{value: THREE.Color}。 */
    @JSBody(params = {"c"}, script = "return {value:c};")
    public static native JSObject uniform(Color c);

    // ---- 貼圖 ----
    @JSBody(params = {"c"}, script = "return new THREE.CanvasTexture(c);")
    public static native Texture canvasTexture(Dom.El c);

    @JSBody(params = {"t", "x", "y"}, script = "t.repeat.set(x,y);")
    public static native void repeat(Texture t, double x, double y);

    // ---- 場景小工具 ----
    @JSBody(params = {"o", "k", "v"}, script = "o.userData[k]=v;")
    public static native void userData(Obj3D o, String k, double v);

    @JSBody(params = {"o", "k", "v"}, script = "o.userData[k]=v;")
    public static native void userDataStr(Obj3D o, String k, String v);

    @JSBody(params = {"o", "k"}, script = "var v=o.userData[k];return typeof v==='number'?v:(v?1:NaN);")
    public static native double userNum(Obj3D o, String k);

    @JSBody(params = {"o"}, script = "return o.children.length;")
    public static native int childCount(Obj3D o);

    @JSBody(params = {"o", "i"}, script = "return o.children[i];")
    public static native Obj3D childAt(Obj3D o, int i);

    @JSBody(params = {"m"}, script = "return Array.isArray(m.material);")
    public static native boolean multiMaterial(Mesh m);

    @JSBody(params = {"m"}, script = "return m.material.uuid;")
    public static native String materialId(Mesh m);

    /** 物件身上的陣列欄位逐個加入（Group.add(a, b, …)）。 */
    @JSBody(params = {"m", "list"}, script = "m.material=list;")
    public static native void materials(Mesh m, JSObject list);

    /** 射線與網格的交點（沒有時傳回 NaN）：從 (ox,oy,oz) 往方向 (dx,dy,dz)，傳回交點在 inv 座標下的 y。 */
    /** 陰影貼圖解析度。 */
    @JSBody(params = {"l", "n"}, script = "if(l.shadow.mapSize.x!==n){l.shadow.mapSize.set(n,n);if(l.shadow.map){l.shadow.map.dispose();l.shadow.map=null}}")
    public static native void shadowMapSize(Light l, int n);

    /**
     * 把幾個網格（同一個父物件底下）合成一個幾何：位置、法線、貼圖座標都轉到父物件的座標（three.js 範例工具
     * BufferGeometryUtils 的做法）。哪些網格要合併由呼叫的一方決定。
     */
    @JSBody(params = {"list"}, script = "var nv=0;var parts=list.map(function(o){o.updateMatrix();var g=o.geometry.clone();g.applyMatrix4(o.matrix);"
            + "if(g.index){var n=g.toNonIndexed();g.dispose();g=n}if(!g.attributes.normal)g.computeVertexNormals();nv+=g.attributes.position.count;return g});"
            + "var hasUv=parts.every(function(g){return g.attributes.uv}),pos=new Float32Array(nv*3),nor=new Float32Array(nv*3),uv=hasUv?new Float32Array(nv*2):null,o=0;"
            + "parts.forEach(function(g){var n=g.attributes.position.count;pos.set(g.attributes.position.array.subarray(0,n*3),o*3);nor.set(g.attributes.normal.array.subarray(0,n*3),o*3);"
            + "if(uv)uv.set(g.attributes.uv.array.subarray(0,n*2),o*2);o+=n;g.dispose()});var geo=new THREE.BufferGeometry();"
            + "geo.setAttribute('position',new THREE.BufferAttribute(pos,3));geo.setAttribute('normal',new THREE.BufferAttribute(nor,3));if(uv)geo.setAttribute('uv',new THREE.BufferAttribute(uv,2));"
            + "geo.computeBoundingSphere();return geo;")
    public static native Geometry mergeGeos(JSObject list);

    /** 頂點顏色屬性（每頂點 4 個 float，與 Java 陣列共用記憶體）。 */
    @JSBody(params = {"g", "a"}, script = "var at=new THREE.BufferAttribute(a,4);g.setAttribute('color',at);return at;")
    public static native Attr colorAttr4(Geometry g, @JSByRef float[] a);

    /** 每個頂點的法線都設成朝上（看台區扇形地面）。 */
    @JSBody(params = {"g"}, script = "var n=g.attributes.normal;for(var k=0;k<n.count;k++)n.setXYZ(k,0,1,0);")
    public static native void normalsUp(Geometry g);

    /**
     * 先在 1×1 像素的範圍畫一次（原 warmRender）：材質編譯、貼圖與網格上傳到 GPU 在載入畫面後面完成，
     * 第一個真正的畫面不會卡一下。
     */
    @JSBody(params = {"r", "sc", "cam"}, script = "var vp=new THREE.Vector4(),sz=new THREE.Vector4(),st=r.getScissorTest();r.getViewport(vp);r.getScissor(sz);"
            + "r.setScissorTest(true);r.setScissor(0,0,1,1);r.setViewport(0,0,1,1);try{r.render(sc,cam)}catch(e){}"
            + "r.setScissorTest(st);r.setScissor(sz);r.setViewport(vp);")
    public static native void warmRender(Renderer r, Scene sc, Camera cam);

    // ================= 2.2：場景裝飾、特效、賽車線 =================
    public static final int ADDITIVE_BLENDING = 2;

    @JSBody(params = {"r", "h", "seg"}, script = "return new THREE.ConeGeometry(r,h,seg);")
    public static native Geometry cone(double r, double h, int seg);

    @JSBody(params = {"p"}, script = "return new THREE.SpriteMaterial(p);")
    public static native Material spriteMaterial(JSObject p);

    @JSBody(params = {"m"}, script = "return new THREE.Sprite(m);")
    public static native Obj3D sprite(Material m);

    @JSBody(params = {"p"}, script = "return new THREE.PointsMaterial(p);")
    public static native Material pointsMaterial(JSObject p);

    @JSBody(params = {"g", "m"}, script = "return new THREE.Points(g,m);")
    public static native Obj3D points(Geometry g, Material m);

    /** RGBA 的資料貼圖（雲用；複製一份成 Uint8Array，sRGB、三線性過濾與 mipmap）。 */
    @JSBody(params = {"d", "w", "h", "name"}, script = "var t=new THREE.DataTexture(new Uint8Array(d),w,h,THREE.RGBAFormat);t.encoding=THREE.sRGBEncoding;"
            + "t.magFilter=THREE.LinearFilter;t.minFilter=THREE.LinearMipmapLinearFilter;t.generateMipmaps=true;t.needsUpdate=true;t.name=name;return t;")
    public static native Texture dataTexture(@JSByRef byte[] d, int w, int h, String name);

    /**
     * 平面多邊形擠出（可加斜角）：pts = [x0, y0, …]，第一點 moveTo，其餘 lineTo，最後封閉。
     * 參數照 THREE.ExtrudeGeometry（depth、bevelEnabled、bevelThickness、bevelSize、bevelOffset、bevelSegments、curveSegments）。
     */
    @JSBody(params = {"pts", "depth", "bevel", "bt", "bs", "bo", "segs", "cs"}, script = "var s=new THREE.Shape();for(var i=0;i<pts.length;i+=2){if(i)s.lineTo(pts[i],pts[i+1]);else s.moveTo(pts[i],pts[i+1])}"
            + "s.closePath();return new THREE.ExtrudeGeometry(s,{depth:depth,bevelEnabled:bevel,bevelThickness:bt,bevelSize:bs,bevelOffset:bo,bevelSegments:segs,curveSegments:cs});")
    public static native Geometry extrudeBevel(@JSByRef double[] pts, double depth, boolean bevel, double bt, double bs, double bo, int segs, int cs);

    /** 每個實例的矩陣改用 Java 陣列（共用記憶體，每格改完呼叫 instUpdate）。 */
    @JSBody(params = {"m", "a"}, script = "m.instanceMatrix=new THREE.InstancedBufferAttribute(a,16);m.instanceMatrix.setUsage(THREE.DynamicDrawUsage);")
    public static native void instMatrix(Instanced m, @JSByRef float[] a);

    /** 每個實例的顏色改用 Java 陣列（每個 3 個 float，共用記憶體）。 */
    @JSBody(params = {"m", "a"}, script = "m.instanceColor=new THREE.InstancedBufferAttribute(a,3);m.instanceColor.setUsage(THREE.DynamicDrawUsage);")
    public static native void instColor(Instanced m, @JSByRef float[] a);

    /** 幾何加一個每實例 1 個 float 的屬性（共用記憶體）。 */
    @JSBody(params = {"g", "name", "a"}, script = "var at=new THREE.InstancedBufferAttribute(a,1);at.setUsage(THREE.DynamicDrawUsage);g.setAttribute(name,at);")
    public static native void instFloat(Geometry g, String name, @JSByRef float[] a);

    /** 實例的矩陣、顏色與 instAlpha 這一格改過了。 */
    @JSBody(params = {"m"}, script = "m.instanceMatrix.needsUpdate=true;if(m.instanceColor)m.instanceColor.needsUpdate=true;var a=m.geometry.attributes.instAlpha;if(a)a.needsUpdate=true;")
    public static native void instUpdate(Instanced m);

    /** 頂點屬性改用動態更新。 */
    @JSBody(params = {"a"}, script = "a.setUsage(THREE.DynamicDrawUsage);")
    public static native void dynamic(Attr a);

    /**
     * 讓 InstancedMesh 的每個實例有自己的透明度（原 chevronMat 的 onBeforeCompile）：
     * 頂點著色器讀 instAlpha 屬性，片段著色器把它乘上 alpha。key 是著色器快取的名字。
     */
    @JSBody(params = {"m", "key"}, script = "m.onBeforeCompile=function(sh){sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\\nattribute float instAlpha;\\nvarying float vInstAlpha;')"
            + ".replace('#include <begin_vertex>','#include <begin_vertex>\\n\\tvInstAlpha=instAlpha;');"
            + "sh.fragmentShader=sh.fragmentShader.replace('#include <common>','#include <common>\\nvarying float vInstAlpha;').replace('#include <fog_fragment>','gl_FragColor.a*=vInstAlpha;\\n#include <fog_fragment>')};"
            + "m.customProgramCacheKey=function(){return key};")
    public static native void instAlphaShader(Material m, String key);

    /** Sprite 的錨點（0.5, 0 = 底邊中間）。 */
    @JSBody(params = {"o", "x", "y"}, script = "o.center.set(x,y);")
    public static native void spriteCenter(Obj3D o, double x, double y);

    // ================= 過場用的畫面快照（原 flSnap） =================
    /**
     * 建立快照用的東西：一張和畫布一樣大的貼圖、蓋滿畫面的四邊形與它的正交攝影機。
     * 畫完一格後在 GPU 上把畫面複製進貼圖（不讀回 CPU，所以不用等 GPU），之後幾格把它蓋在新畫面上淡出。
     */
    @JSBody(script = "var S={tex:null,w:0,h:0,sz:new THREE.Vector2(),at:new THREE.Vector2(0,0),scene:new THREE.Scene(),cam:new THREE.OrthographicCamera(-1,1,1,-1,-1,1),"
            + "mat:new THREE.MeshBasicMaterial({transparent:true,depthTest:false,depthWrite:false,toneMapped:false})};"
            + "var q=new THREE.Mesh(new THREE.PlaneGeometry(2,2),S.mat);q.frustumCulled=false;S.scene.add(q);S.scene.matrixAutoUpdate=false;q.matrixAutoUpdate=false;return S;")
    public static native JSObject snapInit();

    /** 把剛畫好的一格複製進快照貼圖（尺寸變了才重做貼圖）；成功傳回 true。 */
    @JSBody(params = {"S", "r"}, script = "try{var z=r.getDrawingBufferSize(S.sz),w=Math.max(1,Math.floor(z.x)),h=Math.max(1,Math.floor(z.y));"
            + "if(!(S.tex&&S.w===w&&S.h===h)){if(S.tex)S.tex.dispose();var t=new THREE.DataTexture(null,w,h,THREE.RGBFormat);t.minFilter=t.magFilter=THREE.NearestFilter;"
            + "t.generateMipmaps=false;t.encoding=THREE.sRGBEncoding;S.tex=t;S.w=w;S.h=h;S.mat.map=t;S.mat.needsUpdate=true}"
            + "r.copyFramebufferToTexture(S.at,S.tex);return true}catch(e){return false}")
    public static native boolean snapCopy(JSObject S, Renderer r);

    /** 把快照以透明度 o 蓋在剛畫好的一格上。 */
    @JSBody(params = {"S", "r", "o"}, script = "if(!S.tex)return;S.mat.opacity=o;var ac=r.autoClear,sh=r.shadowMap.autoUpdate;r.autoClear=false;r.shadowMap.autoUpdate=false;"
            + "r.render(S.scene,S.cam);r.autoClear=ac;r.shadowMap.autoUpdate=sh;")
    public static native void snapDraw(JSObject S, Renderer r, double o);

    // ================= 夜間（原 night.js 的幾個小動作） =================
    /** 半球光的地面顏色。 */
    @JSBody(params = {"l", "hex"}, script = "l.groundColor.setHex(hex);")
    public static native void groundColor(Light l, int hex);

    @JSBody(params = {"l", "r", "g", "b"}, script = "l.groundColor.setRGB(r,g,b);")
    public static native void groundRGB(Light l, double r, double g, double b);

    /** 攝影機看出去的方向（世界座標），寫進 o。 */
    @JSBody(params = {"c", "o"}, script = "var v=window.__g26W||(window.__g26W=new THREE.Vector3());c.updateMatrixWorld();c.getWorldDirection(v);o[0]=v.x;o[1]=v.y;o[2]=v.z;")
    public static native void direction(Camera c, @JSByRef double[] o);

    /**
     * 大樓夜間換成會亮窗戶的材質（原 todApply 的大樓部分）：第一次時把屋頂的 UV 指到貼圖黑色的角落、建好夜間材質；
     * 之後只交換 material 與 userData.altMat。
     */
    @JSBody(params = {"m", "night", "texWin"}, script = "var u=m.userData;if(!u.bld)return;"
            + "if(night&&!u.night){if(!u.altMat){var uv=m.geometry.attributes.uv;for(var k=8;k<12;k++)uv.setXY(k,0.01,0.99);uv.needsUpdate=true;"
            + "u.altMat=new THREE.MeshLambertMaterial({color:0x5a606b,emissive:0xffffff,emissiveMap:texWin})}"
            + "var d=m.material;m.material=u.altMat;u.altMat=d;u.night=1}"
            + "else if(!night&&u.night){var d2=m.material;m.material=u.altMat;u.altMat=d2;u.night=0}")
    public static native void nightBuilding(Obj3D m, boolean night, Texture texWin);

    /** 夜間組裡依畫質顯示的東西（userData.q = 最低畫質）。 */
    @JSBody(params = {"g", "lv"}, script = "g.traverse(function(o){if(o.userData.q!=null)o.visible=lv>=o.userData.q});")
    public static native void showByQuality(Obj3D g, int lv);

    // ================= 選賽道畫面的空拍（原 track-preview.js 的幾個小動作） =================
    /** 用指定顏色清掉畫面（之後恢復原本的清除顏色）。 */
    @JSBody(params = {"r", "hex"}, script = "var c=new THREE.Color(),a=r.getClearAlpha();r.getClearColor(c);r.setClearColor(hex,1);r.clear();r.setClearColor(c,a);")
    public static native void clearWith(Renderer r, int hex);

    /** 攝影機有偏移視窗（車庫把車放在畫面一側）時取消。 */
    @JSBody(params = {"c"}, script = "if(c.view&&c.view.enabled)c.clearViewOffset();")
    public static native void camNoView(Camera c);

    @JSBody(params = {"s", "hex"}, script = "s.background=new THREE.Color(hex);")
    public static native void sceneBg(Scene s, int hex);

    /** 車隊顏色調亮成光點的顏色（原 tpGlowCol），轉成線性。 */
    @JSBody(params = {"c", "css"}, script = "var h={};c.set(css);c.getHSL(h);c.setHSL(h.h,Math.min(1,h.s*1.1+0.1),Math.max(0.58,h.l));c.convertSRGBToLinear();")
    public static native void glowColor(Color c, String css);

    /** 點的大小（PointsMaterial.size）。 */
    @JSBody(params = {"m", "v"}, script = "m.size=v;")
    public static native void pointSize(Material m, double v);

    /**
     * 面板後面畫面亮度的量測（原 LUM）：48 × 30 的渲染目標、把快照縮小畫進去的四邊形；
     * WebGL 2 用像素緩衝區非同步讀回。
     */
    @JSBody(params = {"r"}, script = "var L={w:48,h:30,sync:null,pbo:null};L.rt=new THREE.WebGLRenderTarget(L.w,L.h,{minFilter:THREE.LinearFilter,magFilter:THREE.LinearFilter,depthBuffer:false,stencilBuffer:false});"
            + "L.mat=new THREE.MeshBasicMaterial({depthTest:false,depthWrite:false,toneMapped:false});L.scene=new THREE.Scene();var q=new THREE.Mesh(new THREE.PlaneGeometry(2,2),L.mat);q.frustumCulled=false;L.scene.add(q);"
            + "L.cam=new THREE.OrthographicCamera(-1,1,1,-1,-1,1);L.data=new Uint8Array(L.w*L.h*4);L.gl2=!!r.capabilities.isWebGL2;"
            + "if(L.gl2){var gl=r.getContext();L.pbo=gl.createBuffer();gl.bindBuffer(gl.PIXEL_PACK_BUFFER,L.pbo);gl.bufferData(gl.PIXEL_PACK_BUFFER,L.data.byteLength,gl.STREAM_READ);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null)}return L;")
    public static native JSObject lumInit(Renderer r);

    @JSBody(params = {"L"}, script = "return L.gl2;")
    public static native boolean lumGl2(JSObject L);

    /** 等待中的讀回：-1 沒有、0 還沒好、1 好了（資料寫進 out）。 */
    @JSBody(params = {"L", "r", "out"}, script = "if(!L.sync)return -1;var gl=r.getContext(),st=gl.clientWaitSync(L.sync,0,0);if(st===gl.TIMEOUT_EXPIRED)return 0;gl.deleteSync(L.sync);L.sync=null;"
            + "gl.bindBuffer(gl.PIXEL_PACK_BUFFER,L.pbo);gl.getBufferSubData(gl.PIXEL_PACK_BUFFER,0,L.data);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null);out.set(L.data);return 1;")
    public static native int lumPoll(JSObject L, Renderer r, @JSByRef byte[] out);

    /** 把剛畫好的畫面（已複製進快照貼圖 S）縮小畫進 48 × 30：0 失敗、1 資料已在 out（WebGL 1）、2 讀回中（WebGL 2）。 */
    @JSBody(params = {"L", "r", "S", "out"}, script = "if(!S.tex)return 0;if(L.mat.map!==S.tex){L.mat.map=S.tex;L.mat.needsUpdate=true}var rt0=r.getRenderTarget();r.setRenderTarget(L.rt);r.render(L.scene,L.cam);"
            + "if(L.gl2){var gl=r.getContext();gl.bindBuffer(gl.PIXEL_PACK_BUFFER,L.pbo);gl.readPixels(0,0,L.w,L.h,gl.RGBA,gl.UNSIGNED_BYTE,0);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null);"
            + "r.setRenderTarget(rt0);L.sync=gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE,0);gl.flush();return 2}"
            + "r.readRenderTargetPixels(L.rt,0,0,L.w,L.h,L.data);r.setRenderTarget(rt0);out.set(L.data);return 1;")
    public static native int lumCapture(JSObject L, Renderer r, JSObject S, @JSByRef byte[] out);

    /** 物件材質的顏色設成 c（精靈、點）。 */
    @JSBody(params = {"o", "c"}, script = "o.material.color.copy(c);")
    public static native void spriteColor(Obj3D o, Color c);

    @JSBody(params = {"o"}, script = "return o.material;")
    public static native Material objMaterial(Obj3D o);

    // ================= 3.2：選車畫面的車庫 =================
    /** 點光源（顏色、強度、距離、衰減）。 */
    @JSBody(params = {"c", "i", "d", "k"}, script = "return new THREE.PointLight(c,i,d,k);")
    public static native Light pointLight(int c, double i, double d, double k);

    /** 聚光燈（顏色、強度、距離、角度、半影、衰減）；目標是 getTarget()。 */
    @JSBody(params = {"c", "i", "d", "a", "pen", "k"}, script = "return new THREE.SpotLight(c,i,d,a,pen,k);")
    public static native Light spotLight(int c, double i, double d, double a, double pen, double k);

    /** 聚光燈投影：貼圖大小、偏差、陰影攝影機的近遠平面。 */
    @JSBody(params = {"l", "n", "bias", "near", "far"}, script = "l.castShadow=true;l.shadow.mapSize.set(n,n);l.shadow.bias=bias;l.shadow.camera.near=near;l.shadow.camera.far=far;")
    public static native void spotShadow(Light l, int n, double bias, double near, double far);

    /** 釋放燈光的陰影貼圖。 */
    @JSBody(params = {"l"}, script = "if(l&&l.shadow&&l.shadow.map){l.shadow.map.dispose();l.shadow.map=null}")
    public static native void freeShadow(Light l);

    @JSBody(params = {"p"}, script = "return new THREE.MeshPhongMaterial(p);")
    public static native Material phong(JSObject p);

    /** 釋放任何有 dispose() 的物件（幾何、材質、貼圖、InstancedMesh）。 */
    @JSBody(params = {"o"}, script = "if(o&&o.dispose)o.dispose();")
    public static native void disposeAny(JSObject o);

    /**
     * 車隊橫幅與塗裝的材質（原 garMixMat）：五張車隊貼圖依權重 W 在著色器裡混合，換車隊不必重畫畫布、不必重傳貼圖。
     * W 與 Java 陣列共用記憶體（改了直接生效）；tex 是五張貼圖的陣列。
     */
    @JSBody(params = {"tex", "W"}, script = "var n=tex.length;var m=new THREE.MeshLambertMaterial({map:tex[0],emissive:0xffffff,emissiveMap:tex[0],emissiveIntensity:0.18});"
            + "var decl='uniform float gW['+n+'];',sum='texture2D(map,vUv)*gW[0]';for(var i=1;i<n;i++){decl+='uniform sampler2D gT'+i+';';sum+='+texture2D(gT'+i+',vUv)*gW['+i+']'}"
            + "m.onBeforeCompile=function(sh){for(var i=1;i<n;i++)sh.uniforms['gT'+i]={value:tex[i]};sh.uniforms.gW={value:W};"
            + "sh.fragmentShader=sh.fragmentShader.replace('#include <map_pars_fragment>','#include <map_pars_fragment>\\n'+decl)"
            + ".replace('#include <map_fragment>','vec4 garTx='+sum+';\\ndiffuseColor*=mapTexelToLinear(garTx);')"
            + ".replace('#include <emissivemap_fragment>','totalEmissiveRadiance*=emissiveMapTexelToLinear(garTx).rgb;')};"
            + "m.customProgramCacheKey=function(){return 'garMix'+n};return m;")
    public static native Material mixMaterial(JSObject tex, @JSByRef float[] W);

    /**
     * 測試用（3.5）：場景用到的貼圖數與估計的 GPU 記憶體（寬×高×4 位元組，有 mipmap 再乘 4/3；MB）、幾何數、網格數。JSON。
     */
    @JSBody(params = {"r", "sc"}, script = "var seen=new Set(),bytes=0,nt=0,meshes=0,keys=['map','normalMap','roughnessMap','metalnessMap','emissiveMap','alphaMap','bumpMap','aoMap','lightMap','envMap'];"
            + "function tx(t){if(!t||!t.isTexture||seen.has(t))return;seen.add(t);nt++;var im=t.image,w=im&&(im.width||im.videoWidth)||0,h=im&&(im.height||im.videoHeight)||0;"
            + "if(t.isDataTexture&&im){w=im.width;h=im.height}var b=w*h*4;if(t.generateMipmaps!==false&&t.minFilter!==THREE.LinearFilter&&t.minFilter!==THREE.NearestFilter)b*=4/3;bytes+=b}"
            + "function mat(m){keys.forEach(function(k){tx(m[k])});if(m.uniforms)for(var u in m.uniforms){var v=m.uniforms[u]&&m.uniforms[u].value;if(v&&v.isTexture)tx(v);if(Array.isArray(v))v.forEach(tx)}}"
            + "sc.traverse(function(o){if(o.isMesh||o.isPoints||o.isSprite||o.isLine){meshes++;var ms=Array.isArray(o.material)?o.material:[o.material];ms.forEach(function(m){if(m)mat(m)})}});"
            + "if(sc.background&&sc.background.isTexture)tx(sc.background);var mi=r.info.memory;"
            + "return JSON.stringify({texMB:Math.round(bytes/1048576*10)/10,textures:nt,gpuTextures:mi.textures,geometries:mi.geometries,meshes:meshes});")
    public static native String sceneStats(Renderer r, Scene sc);

    /**
     * 3.6：把一個物件底下所有看得到的不透明網格合成一個幾何（座標相對於這個物件；只留位置與法線）。
     */
    @JSBody(params = {"root"}, script = "root.updateMatrixWorld(true);var inv=new THREE.Matrix4().copy(root.matrixWorld).invert(),parts=[],nv=0;"
            + "root.traverse(function(o){if(!o.isMesh||o.isInstancedMesh)return;for(var q=o;q&&q!==root;q=q.parent)if(!q.visible)return;var m=Array.isArray(o.material)?o.material[0]:o.material;if(m.transparent)return;"
            + "var g=o.geometry.clone();g.applyMatrix4(new THREE.Matrix4().multiplyMatrices(inv,o.matrixWorld));if(g.index){var n=g.toNonIndexed();g.dispose();g=n}"
            + "if(!g.attributes.normal)g.computeVertexNormals();nv+=g.attributes.position.count;parts.push(g)});"
            + "var pos=new Float32Array(nv*3),nor=new Float32Array(nv*3),k=0;parts.forEach(function(g){var c=g.attributes.position.count;pos.set(g.attributes.position.array.subarray(0,c*3),k*3);"
            + "nor.set(g.attributes.normal.array.subarray(0,c*3),k*3);k+=c;g.dispose()});var geo=new THREE.BufferGeometry();geo.setAttribute('position',new THREE.BufferAttribute(pos,3));"
            + "geo.setAttribute('normal',new THREE.BufferAttribute(nor,3));geo.computeBoundingSphere();return geo;")
    public static native Geometry flatten(Obj3D root);

    // ================= 頒獎典禮（3.7） =================
    /** 物件自己座標裡的點 (x, y, z) → 世界座標（用目前的 matrixWorld）。 */
    @JSBody(params = {"o", "x", "y", "z", "out"}, script = "var v=new THREE.Vector3(x,y,z).applyMatrix4(o.matrixWorld);out[0]=v.x;out[1]=v.y;out[2]=v.z;")
    public static native void worldPoint(Obj3D o, double x, double y, double z, @JSByRef double[] out);

    /** 物件的世界轉動（用目前的 matrixWorld；沒有縮放）→ 四元數。 */
    @JSBody(params = {"o", "out"}, script = "var q=new THREE.Quaternion().setFromRotationMatrix(o.matrixWorld);out[0]=q.x;out[1]=q.y;out[2]=q.z;out[3]=q.w;")
    public static native void worldQuat(Obj3D o, @JSByRef double[] out);

    /** 物件自己的轉動 → 四元數。 */
    @JSBody(params = {"o", "out"}, script = "var q=o.quaternion;out[0]=q.x;out[1]=q.y;out[2]=q.z;out[3]=q.w;")
    public static native void localQuat(Obj3D o, @JSByRef double[] out);

    /** 讓物件的 +y 朝著單位向量 (x, y, z)。 */
    @JSBody(params = {"o", "x", "y", "z"}, script = "o.quaternion.setFromUnitVectors(new THREE.Vector3(0,1,0),new THREE.Vector3(x,y,z));")
    public static native void quatUp(Obj3D o, double x, double y, double z);

    /** 用一張球形光澤圖上色的材質（獎盃的金屬光澤，不需要環境貼圖）。 */
    @JSBody(params = {"p"}, script = "return new THREE.MeshMatcapMaterial(p);")
    public static native Material matcap(JSObject p);

    /** 數字的 uniform。 */
    @JSBody(params = {"v"}, script = "return {value:v};")
    public static native JSObject uniformF(double v);

    @JSBody(params = {"u", "v"}, script = "u.value=v;")
    public static native void setUniform(JSObject u, double v);

    /** 渲染器目前佔用的幾何與貼圖數（"幾何,貼圖,著色器程式"；檢查有沒有釋放乾淨）。 */
    @JSBody(params = {"r"}, script = "var m=r.info.memory;return m.geometries+','+m.textures+','+r.info.programs.length;")
    public static native String memory(Renderer r);

    /** 二維向量（材質的 normalScale 等；3.5）。 */
    @JSBody(params = {"x", "y"}, script = "return new THREE.Vector2(x,y);")
    public static native JSObject vec2(double x, double y);

    /**
     * 3.5：路邊白線在遠處不會細到消失或閃爍：頂點沿 lat 屬性（橫向單位向量，兩側相反）外推，讓線寬至少是 k × 距離
     * （手機上約 1 個像素），變寬的部分顏色稍微往柏油的灰色混（至少保留 55% 的白），遠處不會變成一條粗白線。
     */
    @JSBody(params = {"m", "k"}, script = "m.onBeforeCompile=function(sh){sh.uniforms.lwK={value:k};"
            + "sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\\nattribute vec3 lat;uniform float lwK;varying float vLw;')"
            + ".replace('#include <begin_vertex>','#include <begin_vertex>\\nvec4 lwP=modelMatrix*vec4(transformed,1.0);float lwE=max(0.0,length(cameraPosition-lwP.xyz)*lwK-0.25);"
            + "transformed+=lat*(lwE*0.5);vLw=0.25/(0.25+lwE);');"
            + "sh.fragmentShader=sh.fragmentShader.replace('#include <common>','#include <common>\\nvarying float vLw;')"
            + ".replace('#include <map_fragment>','#include <map_fragment>\\ndiffuseColor.rgb=mix(vec3(0.2,0.205,0.215),diffuseColor.rgb,clamp(0.55+vLw,0.0,1.0));')};"
            + "m.customProgramCacheKey=function(){return 'lw'+k};")
    public static native void lineWiden(Material m, double k);

    /** 場景裡每個材質的 map／emissiveMap 先上傳到 GPU，再加上 extra（陣列）裡的。 */
    @JSBody(params = {"r", "sc", "extra"}, script = "var seen=new Set();sc.traverse(function(o){var ms=o.material?(Array.isArray(o.material)?o.material:[o.material]):[];"
            + "ms.forEach(function(m){['map','emissiveMap'].forEach(function(k){var t=m[k];if(t&&!seen.has(t)){seen.add(t);r.initTexture(t)}})})});"
            + "extra.forEach(function(t){if(!seen.has(t)){seen.add(t);r.initTexture(t)}});")
    public static native void initTextures(Renderer r, Scene sc, JSObject extra);

    /** 攝影機的偏移視窗（畫面中心往旁邊移 ox、oy 像素）。 */
    @JSBody(params = {"c", "w", "h", "ox", "oy"}, script = "c.setViewOffset(w,h,ox,oy,w,h);")
    public static native void viewOffset(Camera c, double w, double h, double ox, double oy);

    /** 位置、轉角（XYZ）、縮放組成的矩陣。 */
    @JSBody(params = {"px", "py", "pz", "rx", "ry", "rz", "sx", "sy", "sz"}, script = "return new THREE.Matrix4().compose(new THREE.Vector3(px,py,pz),"
            + "new THREE.Quaternion().setFromEuler(new THREE.Euler(rx,ry,rz)),new THREE.Vector3(sx,sy,sz));")
    public static native Matrix4 matrixTRS(double px, double py, double pz, double rx, double ry, double rz, double sx, double sy, double sz);

    /** InstancedMesh 的每個實例 k = objs[k] 的世界矩陣 × locals[k]（維修人員的身體零件跟著骨架）。 */
    @JSBody(params = {"im", "objs", "locals"}, script = "var M=window.__g26M||(window.__g26M=new THREE.Matrix4());for(var k=0;k<objs.length;k++){M.multiplyMatrices(objs[k].matrixWorld,locals[k]);im.setMatrixAt(k,M)}"
            + "im.instanceMatrix.needsUpdate=true;")
    public static native void instFromParts(Instanced im, JSObject objs, JSObject locals);

    /** 補一個每個頂點都是 v 的屬性（每點 size 個數）。 */
    @JSBody(params = {"g", "k", "size", "v"}, script = "g.setAttribute(k,new THREE.BufferAttribute(new Float32Array(g.attributes.position.count*size).fill(v),size));")
    public static native void fillAttr(Geometry g, String k, int size, double v);

    /** 物件 o 的矩陣 = 骨頭的世界矩陣 × 零件的位置、轉角與大小。 */
    @JSBody(params = {"o", "bone", "px", "py", "pz", "rx", "sx", "sy", "sz"}, script = "o.matrixAutoUpdate=false;o.matrix.compose(new THREE.Vector3(px,py,pz),new THREE.Quaternion().setFromEuler(new THREE.Euler(rx,0,0)),"
            + "new THREE.Vector3(sx,sy,sz)).premultiply(bone.matrixWorld);")
    public static native void partMatrix(Obj3D o, Obj3D bone, double px, double py, double pz, double rx, double sx, double sy, double sz);

    /** 實例顏色改過了。 */
    @JSBody(params = {"im"}, script = "if(im.instanceColor)im.instanceColor.needsUpdate=true;")
    public static native void instColorDirty(Instanced im);

    /** 開口的圓柱（輪胎毯）。 */
    @JSBody(params = {"r", "h", "seg"}, script = "return new THREE.CylinderGeometry(r,r,h,seg,1,true);")
    public static native Geometry cylinderOpen(double r, double h, int seg);

    /** 貼圖不用 mipmap、線性過濾（一直重畫的螢幕）。 */
    @JSBody(params = {"t"}, script = "t.minFilter=THREE.LinearFilter;t.generateMipmaps=false;")
    public static native void noMip(Texture t);

    /** 清空場景（車庫離開時）。 */
    @JSBody(params = {"s"}, script = "if(s.clear)s.clear();")
    public static native void sceneClear(Scene s);

    /** 物件的 userData 上有沒有這個旗標（true）。 */
    @JSBody(params = {"o", "k"}, script = "return !!o.userData[k];")
    public static native boolean userFlag(Obj3D o, String k);

    /**
     * 一組世界座標的點（[x, y, z, …]）投影到畫面上的外框，寫進 o：左、上、右、下（像素）；有任何一點在鏡頭後面傳回 false。
     * 呼叫前鏡頭的矩陣要是新的（updateMatrixWorld）。
     */
    @JSBody(params = {"c", "p", "W", "H", "o"}, script = "var v=window.__g26V||(window.__g26V=new THREE.Vector3());var x0=1e9,y0=1e9,x1=-1e9,y1=-1e9;"
            + "for(var k=0;k<p.length;k+=3){v.set(p[k],p[k+1],p[k+2]).applyMatrix4(c.matrixWorldInverse);if(v.z>-0.2)return false;v.applyMatrix4(c.projectionMatrix);"
            + "var x=(v.x+1)/2*W,y=(1-v.y)/2*H;if(x<x0)x0=x;if(x>x1)x1=x;if(y<y0)y0=y;if(y>y1)y1=y}o[0]=x0;o[1]=y0;o[2]=x1;o[3]=y1;return true;")
    public static native boolean projectBox(Camera c, @JSByRef double[] p, double W, double H, @JSByRef double[] o);

    // ================= 4.0：車的檢視頁 =================
    /** 正投影攝影機（正側、正上、正前的比對圖沒有透視變形）。 */
    @JSBody(params = {"near", "far"}, script = "return new THREE.OrthographicCamera(-1,1,1,-1,near,far);")
    public static native Camera ortho(double near, double far);

    /** 正投影攝影機看得到的半寬與半高（公尺）。 */
    @JSBody(params = {"c", "hw", "hh"}, script = "c.left=-hw;c.right=hw;c.top=hh;c.bottom=-hh;c.updateProjectionMatrix();")
    public static native void orthoSize(Camera c, double hw, double hh);

    /** 整個場景改用同一個材質畫（量輪廓用；null = 還原）。 */
    @JSBody(params = {"s", "m"}, script = "s.overrideMaterial=m;")
    public static native void overrideMaterial(Scene s, Material m);

    /** 場景的底色（null = 透明）。 */
    @JSBody(params = {"s", "c"}, script = "s.background=c;")
    public static native void background(Scene s, Color c);

    /** 一個物件底下看得到的網格："三角形,網格數,幾何記憶體（KB，相同的幾何只算一次）,貼圖記憶體（KB）"。 */
    @JSBody(params = {"root"}, script = "var tri=0,n=0,by=0,tb=0,sg=new Set(),st=new Set();root.traverse(function(o){if(!o.isMesh)return;for(var q=o;q;q=q.parent){if(!q.visible)return;if(q===root)break}"
            + "var g=o.geometry;n++;tri+=(g.index?g.index.count:g.attributes.position.count)/3;if(!sg.has(g)){sg.add(g);for(var k in g.attributes)by+=g.attributes[k].array.byteLength;if(g.index)by+=g.index.array.byteLength}"
            + "(Array.isArray(o.material)?o.material:[o.material]).forEach(function(m){['map','alphaMap','emissiveMap','bumpMap'].forEach(function(k){var t=m[k];if(t&&!st.has(t)){st.add(t);var im=t.image;tb+=im?im.width*im.height*16/3:0}})})});"
            + "return Math.round(tri)+','+n+','+Math.round(by/1024)+','+Math.round(tb/1024);")
    public static native String objStats(Obj3D root);

    /**
     * 車的材質（4.0）：標準材質加上每個頂點的光澤 aG（0 霧面、1 烤漆、2 金屬；1.x 是比較霧的金屬），
     * 並依反射方向加上天空與地面的倒影（用算的，不需要環境貼圖）。top、hor 是天空的顏色物件，k 是倒影強度的 uniform。
     */
    @JSBody(params = {"p", "top", "hor", "k"}, script = "var m=new THREE.MeshStandardMaterial(p);m.vertexColors=true;m.onBeforeCompile=function(sh){sh.uniforms.gTop={value:top};sh.uniforms.gHor={value:hor};sh.uniforms.gK=k;"
            + "sh.vertexShader=sh.vertexShader.replace('#include <common>','#include <common>\\nattribute float aG;varying float vG;').replace('#include <begin_vertex>','#include <begin_vertex>\\nvG=aG;');"
            + "sh.fragmentShader=sh.fragmentShader.replace('#include <common>','#include <common>\\nvarying float vG;uniform vec3 gTop;uniform vec3 gHor;uniform float gK;')"
            + ".replace('#include <roughnessmap_fragment>','float cM=step(1.02,vG);float cG=cM>0.5?vG-1.0:vG;float roughnessFactor=mix(0.92,0.3,cG);')"
            + ".replace('#include <metalnessmap_fragment>','float metalnessFactor=cM*0.75;')"
            + ".replace('#include <lights_fragment_end>','#include <lights_fragment_end>\\n{vec3 cV=normalize(vViewPosition);vec3 cR=inverseTransformDirection(reflect(-cV,normal),viewMatrix);"
            + "float cF=mix(0.045,0.4,cM)+0.75*pow(1.0-saturate(dot(normal,cV)),5.0);vec3 cE=mix(vec3(0.3,0.31,0.32),mix(gHor*1.05,gTop,smoothstep(0.03,0.55,cR.y)),smoothstep(-0.14,0.10,cR.y));"
            + "reflectedLight.indirectSpecular+=cE*cE*cF*cG*gK;}')};m.customProgramCacheKey=function(){return 'car4'};return m;")
    public static native Material carMaterial(JSObject p, Color top, Color hor, JSObject k);

    /** 由 Java 陣列建立車的幾何（座標、法線、貼圖座標、顏色、光澤；複製一份）。 */
    @JSBody(params = {"p", "n", "u", "c", "a", "nv", "ix", "ni"}, script = "var g=new THREE.BufferGeometry(),A=function(x,k){return new THREE.BufferAttribute(new Float32Array(x.subarray(0,nv*k)),k)};"
            + "g.setAttribute('position',A(p,3));g.setAttribute('normal',A(n,3));g.setAttribute('uv',A(u,2));g.setAttribute('color',A(c,3));g.setAttribute('aG',A(a,1));"
            + "g.setIndex(new THREE.BufferAttribute(nv<65536?new Uint16Array(ix.subarray(0,ni)):new Uint32Array(ix.subarray(0,ni)),1));g.computeBoundingSphere();return g;")
    public static native Geometry carGeometry(@JSByRef float[] p, @JSByRef float[] n, @JSByRef float[] u, @JSByRef float[] c, @JSByRef float[] a, int nv, @JSByRef int[] ix, int ni);
}
