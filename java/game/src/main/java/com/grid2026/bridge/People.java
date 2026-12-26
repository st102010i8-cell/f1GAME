package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;

/**
 * 人物模型（4.0.0-alpha.69，MakeHuman 的 CC0 資料，由 tools/build_people.py 產生 lib/people.js，建置時接進 lib/assets.js）：
 * 連續的蒙皮網格，33 根骨頭跟著 {@code render.Human.Rig} 的 17 個關節。關節之間多一根「轉一半」的骨頭，手肘、膝蓋、肩膀彎曲時
 * 衣服才不會塌下去；手指的三根骨頭用握拳的程度算。顏色由調色盤決定：貼圖只有明暗，遮罩分出第二色、深色與白色的部分。
 */
public final class People {
    private People() {
    }

    /** 精細度：近看、低畫質、觀眾。 */
    public static final int NEAR = 0, LOW = 1, FAR = 2;

    @JSBody(script = "return !!window.G26P;")
    public static native boolean has();

    /**
     * 一個網格：set = suit／formal／skin，lod = 精細度，parts = 要畫的部位（逗號分開），face = 第幾張臉（只有 skin 用到）。
     * 頂點資料共用，不隨場景釋放。
     */
    @JSBody(params = {"set", "lod", "parts", "face"}, script = "var S=G26P[set],C=S.cache||(S.cache={}),key=lod+parts+face;if(C[key])return C[key];"
            + "var raw=function(s){s=atob(s);var b=new Uint8Array(s.length);for(var i=0;i<b.length;i++)b[i]=s.charCodeAt(i);return b},n=S.n,i,j;"
            + "if(!S.at){var d=new DataView(raw(S.v).buffer),p=new Float32Array(n*3),o=new Float32Array(n*3),u=new Float32Array(n*2),z=new Float32Array(n),bi=new Uint8Array(n*4),bw=new Float32Array(n*4);"
            + "for(i=0;i<n;i++){var a=i*22;for(j=0;j<3;j++){p[i*3+j]=d.getInt16(a+j*2,true)/10000;o[i*3+j]=d.getInt8(a+6+j)/127}z[i]=d.getUint8(a+9);u[i*2]=d.getUint16(a+10,true)/65535;u[i*2+1]=d.getUint16(a+12,true)/65535;"
            + "for(j=0;j<4;j++){bi[i*4+j]=d.getUint8(a+14+j);bw[i*4+j]=d.getUint8(a+18+j)/255}}"
            + "S.at={normal:new THREE.BufferAttribute(o,3),uv:new THREE.BufferAttribute(u,2),aZ:new THREE.BufferAttribute(z,1),skinIndex:new THREE.BufferAttribute(bi,4),skinWeight:new THREE.BufferAttribute(bw,4)};S.p=p;S.pf={};S.ix=[]}"
            + "var f=S.f?face:0;if(!S.pf[f]){var q=S.p;if(S.f){var e=new Int8Array(raw(S.f[f]).buffer);q=new Float32Array(q);for(i=0;i<q.length;i++)q[i]+=e[i]*.0002}S.pf[f]=new THREE.BufferAttribute(q,3)}"
            + "var X=S.ix[lod]||(S.ix[lod]=new Uint16Array(raw(S.i[lod]).buffer)),L=parts.split(','),m=0,R=S.r[lod];for(i=0;i<L.length;i++)m+=R[L[i]][1];var x=new Uint16Array(m);m=0;"
            + "for(i=0;i<L.length;i++){var r=R[L[i]];x.set(X.subarray(r[0],r[0]+r[1]),m);m+=r[1]}"
            + "var G=C[key]=new THREE.BufferGeometry();G.setIndex(new THREE.BufferAttribute(x,1));G.setAttribute('position',S.pf[f]);for(var k in S.at)G.setAttribute(k,S.at[k]);G.boundingSphere=new THREE.Sphere(new THREE.Vector3(0,1,0),3);return G;")
    public static native Three.Geometry geo(String set, int lod, String parts, int face);

    /**
     * 材質。pal = {base, leg, acc, dark, skin, hair, hand} 調色盤（顏色物件直接共用，外面改了就跟著變）。
     * lv ≥ 1 用 Phong 加上布料的法線貼圖。crowd = 觀眾：底色與第二色改用每個實例自己的。
     */
    @JSBody(params = {"set", "pal", "lv", "crowd"}, script = "var S=G26P[set],T=function(k,srgb){var c=S.tx||(S.tx={});if(c[k])return c[k];if(!S[k])return null;var im=new Image(),t=c[k]=new THREE.Texture(im);if(srgb)t.encoding=THREE.sRGBEncoding;"
            + "t.anisotropy=4;im.onload=function(){t.needsUpdate=true};im.src=S[k];return t};"
            + "var o={map:T('tex',true),skinning:!crowd},m,skin=set==='skin',raw=!S.mask;if(lv<1||crowd)m=new THREE.MeshLambertMaterial(o);else{o.specular=new THREE.Color(skin?0x1c1a18:0x060606);o.shininess=skin?22:8;"
            + "if(S.norm){o.normalMap=T('norm',false);o.normalScale=new THREE.Vector2(1,1)}m=new THREE.MeshPhongMaterial(o)}if(raw&&!crowd)return m;var K=T('mask',false);"
            + "m.onBeforeCompile=function(s){s.uniforms.uMk={value:K};for(var k in pal)s.uniforms['p_'+k]={value:pal[k]};"
            + "s.vertexShader='attribute float aZ;varying float vZ;'+(crowd?'attribute vec3 aCol2;varying vec3 vCol2;':'')+'\\n'+s.vertexShader.replace('#include <uv_vertex>','#include <uv_vertex>\\nvZ=aZ;'+(crowd?'vCol2=aCol2;':''));"
            + "var h='varying float vZ;uniform sampler2D uMk;'+(crowd?'varying vec3 vCol2;':'');for(k in pal)h+='uniform vec3 p_'+k+';';"
            + "var c=crowd?(skin?'vec3 b=vColor,h=vCol2,e=vec3(.03);':'vec3 b=mix(vColor,vCol2,step(.5,vZ)),h=vColor,e=vec3(.03);'):skin?'vec3 b=mix(p_skin,p_hand,step(1.5,vZ)),h=p_hair,e=p_dark;':'vec3 b=mix(p_base,p_leg,step(.5,vZ)),h=p_acc,e=p_dark;';"
            + "s.fragmentShader=h+'\\n'+s.fragmentShader.replace('#include <map_fragment>','{vec3 k=texture2D(uMk,vUv).rgb;'+c+'b=mix(mix(mix(b,h,k.r),e,k.g),vec3('+(skin?'1.':'.8')+'),k.b);diffuseColor.rgb*=b*mapTexelToLinear(texture2D(map,vUv)).rgb*2.;}').replace('#include <color_fragment>',crowd?'':'#include <color_fragment>')};"
            + "m.customProgramCacheKey=function(){return 'people'+set+(crowd?1:0)};return m;")
    public static native Three.Material material(String set, JSObject pal, int lv, boolean crowd);

    /**
     * 一個人的骨頭。rig = 關節 [hips, torso, head, 左 sh el hd hp kn ft, 右 …]（關節的父子關係就是骨架）。
     * 畫之前用 {@link #pose} 更新；three.js 不會自己更新它。
     */
    @JSBody(params = {"rig"}, script = "var P=G26P,n=P.bind.length;if(!P.inv)P.inv=P.bind.map(function(m){return new THREE.Matrix4().set(m[0],m[1],m[2],m[3],m[4],m[5],m[6],m[7],m[8],m[9],m[10],m[11],0,0,0,1).invert()});"
            + "var B=[];for(var i=0;i<n;i++)B.push(new THREE.Bone());var S=new THREE.Skeleton(B,P.inv);S.rig=rig;S.w=[];for(i=0;i<n;i++)S.w.push(new THREE.Matrix4());S.update=function(){};S.grip=[0,0];return S;")
    public static native JSObject skeleton(JSObject rig);

    /** 關節的世界矩陣 → 33 根骨頭。gl、gr = 左右手握起來的程度（0 自然張開、1 握拳，拇指也收進來；負的 = 手指伸直）。 */
    @JSBody(params = {"S", "gl", "gr"}, script = "var P=G26P,r=S.rig,W=S.w,k=0,q=P.q||(P.q=new THREE.Quaternion()),a=P.a||(P.a=new THREE.Matrix4()),v=P.v3||(P.v3=new THREE.Vector3()),one=P.one||(P.one=new THREE.Vector3(1,1,1));"
            + "var full=function(o){W[k++].copy(o.matrixWorld)},half=function(o){q.copy(o.quaternion);if(q.w<0)q.set(-q.x,-q.y,-q.z,-q.w);q.w+=1;q.normalize();a.compose(o.position,q,one);W[k++].multiplyMatrices(o.parent.matrixWorld,a)};"
            + "var fin=function(p,o,x,z,y){var e=P.eu||(P.eu=new THREE.Euler());e.set(x,y||0,z);q.setFromEuler(e);v.set(o[0],o[1],o[2]);a.compose(v,q,one);W[k++].multiplyMatrices(p,a)};"
            + "full(r[0]);half(r[1]);full(r[1]);half(r[2]);full(r[2]);"
            + "for(var s=0;s<2;s++){var b=3+s*6,g=s?gr:gl,d=s?1:-1,F=P.fing;half(r[b]);full(r[b]);half(r[b+1]);full(r[b+1]);"
            + "var h=r[b+2].quaternion,t=Math.atan2(h.y,h.w);t-=Math.PI*Math.round(t/Math.PI);q.set(0,Math.sin(t/2),0,Math.cos(t/2));a.makeRotationFromQuaternion(q);W[k++].multiplyMatrices(r[b+1].matrixWorld,a);"
            + "full(r[b+2]);var H=W[k-1];fin(H,F[s*3],0,d*g*1.15);fin(W[k-1],F[s*3+1],0,d*g*1.35);var o=Math.max(0,Math.min(1,(g-.85)*5));fin(H,F[s*3+2],o*1.4-(1-o)*g*.35,d*(1-o)*g*.55,-d*o*.9);half(r[b+3]);full(r[b+3]);half(r[b+4]);full(r[b+4]);full(r[b+5])}"
            + "for(k=0;k<W.length;k++){a.multiplyMatrices(W[k],P.inv[k]);a.toArray(S.boneMatrices,k*16)}if(S.boneTexture)S.boneTexture.needsUpdate=true;")
    public static native void pose(JSObject S, double gl, double gr);

    /** 蒙皮網格；放在沒有轉動的群組底下或任何地方都可以（骨頭是世界座標）。 */
    @JSBody(params = {"g", "m", "S"}, script = "var o=new THREE.SkinnedMesh(g,m);o.bind(S,new THREE.Matrix4());o.frustumCulled=false;return o;")
    public static native Three.Mesh mesh(Three.Geometry g, Three.Material m, JSObject S);

    /**
     * 貼在衣服上的圖案（車號）：從正面（back = 從背面）把邊長 w、中心 (x, y) 的方形投影到綁定姿勢的衣服上，跟著衣服一起變形。
     */
    @JSBody(params = {"g", "x", "y", "w", "back"}, script = "var A=g.attributes,p=A.position,n=A.normal,N=p.count,u=new Float32Array(N*2),d=back?-1:1,ix=g.index.array,o=[];for(var i=0;i<N;i++){u[i*2]=d*(p.getX(i)-x)/w+.5;u[i*2+1]=(p.getY(i)-y)/w+.5}"
            + "for(i=0;i<ix.length;i+=3){var a=ix[i],b=ix[i+1],c=ix[i+2],z=n.getZ(a)+n.getZ(b)+n.getZ(c),f=function(k){return Math.max(u[a*2+k],u[b*2+k],u[c*2+k])>0&&Math.min(u[a*2+k],u[b*2+k],u[c*2+k])<1};"
            + "if(z*d>.6&&Math.abs(p.getX(a))<.21&&f(0)&&f(1))o.push(a,b,c)}var G=new THREE.BufferGeometry();G.setIndex(o);for(var k in A)G.setAttribute(k,A[k]);G.setAttribute('uv',new THREE.BufferAttribute(u,2));G.boundingSphere=g.boundingSphere;return G;")
    public static native Three.Geometry decal(Three.Geometry g, double x, double y, double w, boolean back);

    /** 骨頭貼圖等 GPU 資源（場景拆掉時）。 */
    @JSBody(params = {"S"}, script = "S.dispose();")
    public static native void free(JSObject S);

    /** 把現在的姿勢烤成不會動的網格（觀眾用）；只留下用到的頂點。 */
    @JSBody(params = {"g", "S"}, script = "var ix=g.index.array,A=g.attributes,mp={},n=0,x=new Uint16Array(ix.length),L=[];for(var i=0;i<ix.length;i++){var v=ix[i];if(mp[v]===undefined){mp[v]=n++;L.push(v)}x[i]=mp[v]}"
            + "var p=new Float32Array(n*3),o=new Float32Array(n*3),u=new Float32Array(n*2),z=new Float32Array(n),M=S.boneMatrices;"
            + "for(i=0;i<n;i++){v=L[i];var a=[A.position.getX(v),A.position.getY(v),A.position.getZ(v)],b=[A.normal.getX(v),A.normal.getY(v),A.normal.getZ(v)];"
            + "for(var j=0;j<4;j++){var w=A.skinWeight.array[v*4+j],k=A.skinIndex.array[v*4+j]*16;if(!w)continue;for(var c=0;c<3;c++){p[i*3+c]+=w*(M[k+c]*a[0]+M[k+4+c]*a[1]+M[k+8+c]*a[2]+M[k+12+c]);o[i*3+c]+=w*(M[k+c]*b[0]+M[k+4+c]*b[1]+M[k+8+c]*b[2])}}"
            + "u[i*2]=A.uv.getX(v);u[i*2+1]=A.uv.getY(v);z[i]=A.aZ.getX(v)}"
            + "var G=new THREE.BufferGeometry();G.setIndex(new THREE.BufferAttribute(x,1));G.setAttribute('position',new THREE.BufferAttribute(p,3));G.setAttribute('normal',new THREE.BufferAttribute(o,3));G.setAttribute('uv',new THREE.BufferAttribute(u,2));G.setAttribute('aZ',new THREE.BufferAttribute(z,1));G.normalizeNormals();return G;")
    public static native Three.Geometry bake(Three.Geometry g, JSObject S);

    /** 觀眾每個人的第二色（褲子或頭髮）：n 個實例的屬性，用 {@link #col2} 設定。 */
    @JSBody(params = {"g", "n"}, script = "g.setAttribute('aCol2',new THREE.InstancedBufferAttribute(new Float32Array(n*3),3));")
    public static native void addCol2(Three.Geometry g, int n);

    @JSBody(params = {"g", "i", "c"}, script = "g.attributes.aCol2.setXYZ(i,c.r,c.g,c.b);")
    public static native void col2(Three.Geometry g, int i, Three.Color c);
}
