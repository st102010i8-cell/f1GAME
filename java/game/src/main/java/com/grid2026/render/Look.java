package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.LookGl;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import org.teavm.jso.JSObject;

/**
 * 畫面質感的著色器（4.0.0-alpha.3）：太陽、天空、霧、環境反射、色調映射與影子共用同一組參數 {@link #A}，
 * 所以方向與顏色一定一致，換時段只改數字、不必重新編譯材質。
 *
 * <p>做法：換掉 three.js 內建材質的幾段著色器（{@link LookGl#install}）——
 * 霧依「看出去的方向」取天空的顏色、依高度變薄，並移到色調映射之前；色調映射是 ACES；
 * 沒有打光的材質（白線、看板、圍網）改成受場景的明暗與影子影響；太陽光乘上自己的影子貼圖（{@link Shadow}）。
 *
 * <p>只有主場景（賽道）用新的大氣（{@link #main}）；車庫、頒獎典禮、選單的小場景用 {@link #raw}，照原本的算法。
 * 網址 ?look=old、WebGL 不支援或著色器編譯失敗時 {@link #on} 是 false：完全不換著色器，畫法跟以前一樣。
 */
public final class Look {
    private Look() {
    }

    /** 新的畫面質感有沒有啟用。 */
    public static boolean on;
    /** 影子貼圖可不可以用（WebGL2）。 */
    static boolean shadows;
    /** 記在分頁裡：這台裝置編譯失敗過，改用原本的畫法。 */
    private static final String KEY = "grid26.look";

    /**
     * 共用參數，每四個一組（A[i*4] 起）：
     * 0 太陽方向 xyz、光暈銳利度；1 天頂色、漸層速度；2 地平線色（背太陽）、霧的濃度；3 地平線色（向太陽）、霧的上限；
     * 4 太陽附近的光暈色、日輪亮度；5 地面反射色、霧隨高度變薄的速度；6 車影強度、場景影子強度、（保留）、霧的基準高度；
     * 7 大氣開關、色調映射開關、飽和度、曝光；8 太陽方位 xz、環境反射強度、遠景的霧；9 陽光照度、場景影子的偏移；
     * 10 天空光（朝上的面）、亮燈的窗戶比例；11 地面反光（朝下的面）、夜間燈光反射；12–14 車影矩陣；15–17 場景影子矩陣；
     * 18 雲的亮面色、雲量；19 雲的暗面色、雲的不透明度；20 鏡頭位置、鏡頭高度的霧濃度；21–23 鏡頭的三個軸（three.js 只給部分材質鏡頭資料，所以自己帶）；24–26 色調映射的輸入矩陣（曝光、飽和度已經乘進去）。
     */
    static final int N = 27;
    static final float[] A = new float[N * 4];
    /** 主場景用的模式值（main() 時寫進 A，raw() 時清掉）。 */
    private static float dyn, stat;

    private static final String TONE = """
            vec3 gTone(vec3 c){
              if(gA[7].y<0.5)return c;
              c=max(gA[24].xyz*c.r+gA[25].xyz*c.g+gA[26].xyz*c.b,0.0);
              c=(c*(c+0.0245786)-0.000090537)/(c*(0.983729*c+0.4329510)+0.238081);
              return clamp(mat3(1.60475,-0.10208,-0.00327,-0.53108,1.10813,-0.07276,-0.07367,-0.00605,1.07602)*c,0.0,1.0);
            }
            """;

    static final String SKY = """
            uniform highp vec4 gA[27];
            #ifdef G_LITE
            // 低、中畫質：同樣的天空，指數與次方換成乘除的近似（每個頂點都要算）
            vec3 gSky(vec3 d){
              float s=max(dot(d,gA[0].xyz),0.0);
              float a=0.5+0.5*dot(d.xz,gA[8].xy)/max(length(d.xz),1e-4),y=max(d.y,0.0)*gA[1].w;
              vec3 c=mix(gA[1].rgb,mix(gA[2].rgb,gA[3].rgb,a*a*a),1.0/(1.0+y*(1.0+y*(0.5+y*0.21))));
              s*=s;s*=s;s*=s;float q=s*s;
              return c+gA[4].rgb*(0.30*s+0.9*q*q*s);
            }
            #else
            vec3 gSky(vec3 d){
              float s=max(dot(d,gA[0].xyz),0.0);
              float a=0.5+0.5*dot(d.xz,gA[8].xy)/max(length(d.xz),1e-4);
              vec3 h=mix(gA[2].rgb,gA[3].rgb,a*a*a);
              vec3 c=mix(gA[1].rgb,h,exp(-max(d.y,0.0)*gA[1].w));
              float q=s*s;q*=q;
              return c+gA[4].rgb*(0.30*q*q+0.9*pow(s,gA[0].w));
            }
            #endif
            """, BASE = SKY + """
            vec3 gEnv(vec3 d){
              vec3 c=gSky(vec3(d.x,max(d.y,0.0),d.z));
              if(gA[11].w>0.0)c+=vec3(1.0,0.93,0.80)*gA[11].w*smoothstep(0.10,0.0,abs(d.y-0.42))*(0.5+0.5*sin(atan(d.x,d.z)*14.0));
              c*=1.0-0.35*smoothstep(0.16,0.0,abs(d.y-0.04));
              return mix(c,gA[5].rgb,smoothstep(0.05,-0.16,d.y));
            }
            """ + TONE;

    /** 線性 → sRGB。 */
    private static final String ENC = "vec3 gEnc(vec3 c){vec3 s=sqrt(clamp(c,0.0,1.0));return s*(-0.0518931+s*(20.4663851+s*74.8792345))/(1.0+s*(9.7484323+s*84.2982535));}\n";

    /** 自己寫的著色器（雨絲、水花）：線性的顏色 → 畫面上的顏色。 */
    static final String COLOR = SKY + TONE + ENC + "vec3 gOut(vec3 c){return gEnc(gTone(c));}\n";

    private static final String HAZE = """
            vec3 gFogC(vec3 d){return gSky(vec3(d.x,max(d.y,0.0)*0.5,d.z));}
            float gHaze(){
              #ifdef G_LITE
              float b=clamp(vGW.y*gA[5].w,-4.0,30.0);
              return min(1.0-exp(-gA[20].w*length(vGW)/(1.0+b*(0.5+b*0.08333))),gA[3].w);
              #else
              float b=clamp(vGW.y*gA[5].w,-30.0,30.0),f=abs(b)>1e-3?(1.0-exp(-b))/b:1.0;
              return min(1.0-exp(-gA[20].w*length(vGW)*f),gA[3].w);
              #endif
            }
            """;

    /** 霧：依方向取天空色，濃度沿著視線積分（越高越薄）。vGW 是「從鏡頭到這個點」的世界座標向量。 */
    private static final String FOG = """
            float gShv=1.0;
            uniform vec3 fogColor;
            uniform float fogNear;
            uniform float fogFar;
            varying highp vec3 vGW;
            #ifdef G_VFOG
            varying vec4 vGF;
            #endif
            """ + HAZE;

    /** 低、中畫質：只有車影，座標在頂點算好、取樣一次；貼圖最外圈永遠是亮的，範圍外不用判斷。 */
    private static final String SHADE1 = """
            uniform highp sampler2DShadow gShD;
            #ifndef G_PIX
            varying highp vec3 vSC;
            #endif
            #ifdef G_NOCAR
            float gShade(bool car){return 1.0;}
            #elif defined( G_PIX )
            float gShade(bool car){if(!car)return 1.0;highp vec4 p=vec4(gA[20].xyz+vGW,1.0);return 1.0-gA[6].x*(1.0-textureLod(gShD,vec3(dot(gA[12],p),dot(gA[13],p),dot(gA[14],p)),0.0));}
            #else
            float gShade(bool car){return car?1.0-gA[6].x*(1.0-textureLod(gShD,vSC,0.0)):1.0;}
            #endif
            """;

    private static final String SHADE = """
            uniform highp sampler2DShadow gShD;
            uniform highp sampler2DShadow gShS;
            float gShade(bool car){
              float s=1.0;
              if(gA[6].x+gA[6].y<=0.0)return s;
              highp vec4 p=vec4(gA[20].xyz+vGW,1.0);
              if(gA[6].x>0.0&&car){
                highp vec3 c=vec3(dot(gA[12],p),dot(gA[13],p),dot(gA[14],p));
                vec2 e=abs(c.xy-0.5);float f=smoothstep(0.5,0.42,max(e.x,e.y));
                if(f>0.0){
                  float t=gA[6].z;
                  float v=t>0.0?0.25*(textureLod(gShD,c+vec3(-t,-t*0.4,0.0),0.0)+textureLod(gShD,c+vec3(t*0.4,-t,0.0),0.0)+textureLod(gShD,c+vec3(t,t*0.4,0.0),0.0)+textureLod(gShD,c+vec3(-t*0.4,t,0.0),0.0)):textureLod(gShD,c,0.0);
                  s=1.0-f*gA[6].x*(1.0-v);
                }
              }
              if(gA[6].y>0.0){
                highp vec3 n=normalize(cross(dFdx(vGW),dFdy(vGW)));if(dot(n,vGW)>0.0)n=-n;
                p.xyz+=n*gA[9].w+gA[0].xyz*0.15;
                highp vec3 c=vec3(dot(gA[15],p),dot(gA[16],p),dot(gA[17],p));
                vec2 e=abs(c.xy-0.5);
                if(max(e.x,e.y)<0.499&&c.z<1.0){
                  highp vec2 t=0.7/vec2(textureSize(gShS,0));
                  float v=0.25*(textureLod(gShS,c+vec3(-t.x,-t.y*0.4,0.0),0.0)+textureLod(gShS,c+vec3(t.x*0.4,-t.y,0.0),0.0)+textureLod(gShS,c+vec3(t.x,t.y*0.4,0.0),0.0)+textureLod(gShS,c+vec3(-t.x*0.4,t.y,0.0),0.0));
                  s=min(s,1.0-gA[6].y*(1.0-v));
                }
              }
              return s;
            }
            """;

    /** 沒有打光的材質（白線、看板、圍網）：用畫面的導數求面的方向，受天空光、陽光與影子影響。 */
    private static final String LIT2 = """
            #ifdef G_FLAT
            vec3 gLit(){return mix(gA[11].rgb,gA[10].rgb,0.6)+gA[9].rgb*0.4;}
            #else
            vec3 gLit(){
              highp vec3 n=normalize(cross(dFdx(vGW),dFdy(vGW)));if(dot(n,vGW)>0.0)n=-n;
              return mix(gA[11].rgb,gA[10].rgb,n.y*0.5+0.5)+gA[9].rgb*max(dot(n,gA[0].xyz),0.0)*gShade(true);
            }
            #endif
            """;
    private static final String LIT1 = """
            vec3 gLit(){return mix(gA[11].rgb,gA[10].rgb,0.7)+gA[9].rgb*max(gA[0].y,0.25);}
            """;

    /** 啟動時、任何材質編譯之前呼叫：決定能不能用新的畫法並換好著色器。 */
    static void init(Three.Renderer r) {
        String q = Js.query("look");
        on = !"old".equals(q) && !"old".equals(Js.tabGet(KEY));
        if (!on) return;
        try {
            boolean gl2 = LookGl.gl2(r);
            shadows = gl2;
            String shade = gl2 ? SHADE : "float gShade(bool car){return 1.0;}\n";
            gl2on = gl2;
            String mask = LookGl.chunk("shadowmask_pars_fragment"), lights = LookGl.chunk("lights_fragment_begin");
            String m1 = rep(mask, "return shadow;", "#if !defined( USE_SHADOWMAP ) && defined( USE_FOG )\nshadow = gShv = gShade( receiveShadow );\n#endif\nreturn shadow;");
            String dl = "getDirectionalDirectLightIrradiance( directionalLight, geometry, directLight );";
            String l1 = rep(lights, dl, dl + "\n#if ( UNROLLED_LOOP_INDEX == 0 ) && !defined( USE_SHADOWMAP ) && defined( USE_FOG )\ngShv = gShade( receiveShadow );directLight.color *= gShv;\n#endif");
            // sRGB 換算用多項式與有理式（誤差最大 0.7 個色階），省掉每個像素的次方運算
            String enc = LookGl.chunk("encodings_pars_fragment");
            int e0 = enc.indexOf("vec4 sRGBToLinear( in vec4 value ) {"), e1 = enc.indexOf("}", e0) + 1;
            if (e0 < 0) throw new IllegalStateException("sRGBToLinear");
            enc = enc.substring(0, e0) + "vec4 sRGBToLinear( in vec4 value ) {\nvec3 c=value.rgb;return vec4(c*(0.0602276+c*(0.3475634+c*(0.9505516-0.3642052*c))),value.a);\n}" + enc.substring(e1);
            e0 = enc.indexOf("vec4 LinearTosRGB( in vec4 value ) {");
            e1 = enc.indexOf("}", e0) + 1;
            if (e0 < 0) throw new IllegalStateException("LinearTosRGB");
            LookGl.chunkSet("encodings_pars_fragment", enc.substring(0, e0) + ENC + "vec4 LinearTosRGB( in vec4 value ) {\nreturn vec4(gEnc(value.rgb),value.a);\n}" + enc.substring(e1));
            LookGl.install(A, new String[] {"fog_fragment", "shadowmask_pars_fragment", "lights_fragment_begin"}, new String[] {
                    // 車庫、頒獎典禮：原本的霧（輸出編碼之後、依距離）
                    "#ifdef USE_FOG\nif(gA[7].x<0.5)gl_FragColor.rgb=mix(gl_FragColor.rgb,fogColor,\n#ifdef G_VFOG\nvGF.a\n#else\nsmoothstep(fogNear,fogFar,-vGW.z)\n#endif\n);\n#endif",
                    m1, l1},
                    "#if defined( USE_FOG ) && defined( TONE_MAPPING )\nreflectedLight.indirectDiffuse+=gA[7].x>0.5?gLit():vec3(1.0);\n#else\nreflectedLight.indirectDiffuse+=vec3(1.0);\n#endif",
                    "\n#if defined( USE_FOG ) && defined( TONE_MAPPING )\nif(gA[7].x>0.5)outgoingLight*=mix(gA[11].rgb,gA[10].rgb,0.7)+gA[9].rgb*0.30;\n#endif\n");
            tonePars = LookGl.chunk("tonemapping_pars_fragment");
            lite = true;
            chunks();
            LookGl.tone(r, true, lite);
        } catch (Throwable e) {
            fallback("換著色器時出錯：" + e.getMessage());
        }
        raw();
    }

    private static boolean gl2on;
    private static String tonePars;
    /** 低、中畫質：霧與路面的反光在頂點算（手機上省很多），高畫質以上逐像素算。 */
    private static boolean lite;

    /** 依目前的等級換好霧與色調映射的片段。 */
    private static void chunks() {
        String df = lite ? "#define G_LITE\n#ifndef G_PIX\n#define G_VFOG\n#endif\n" : "";
        LookGl.chunkSet("tonemapping_pars_fragment", tonePars + "\n" + df + BASE);
        LookGl.chunkSet("fog_pars_vertex", "#ifdef USE_FOG\n" + df + "varying highp vec3 vGW;\n" + SKY + (lite ? "#ifndef G_PIX\nvarying highp vec3 vSC;\n#endif\n#ifdef G_VFOG\nvarying vec4 vGF;\nuniform float fogNear;\nuniform float fogFar;\n" + HAZE + "#endif\n" : "") + "#endif\n");
        LookGl.chunkSet("fog_vertex", "#ifdef USE_FOG\nvGW=gA[7].x>0.5?gA[21].xyz*mvPosition.x+gA[22].xyz*mvPosition.y+gA[23].xyz*mvPosition.z:mvPosition.xyz;\n"
                + (lite ? "#ifdef G_VFOG\nvGF=gA[7].x>0.5?vec4(gFogC(normalize(vGW)),gHaze()):vec4(vec3(0.0),smoothstep(fogNear,fogFar,-vGW.z));\n#endif\n#ifndef G_PIX\nhighp vec4 sp=vec4(gA[20].xyz+vGW,1.0);vSC=vec3(dot(gA[12],sp),dot(gA[13],sp),dot(gA[14],sp));\n#endif\n" : "") + "#endif");
        LookGl.chunkSet("fog_pars_fragment", "#ifdef USE_FOG\n" + df + "#ifndef TONE_MAPPING\n" + BASE + "#endif\n" + FOG + (gl2on ? (lite ? SHADE1 : SHADE) + LIT2 : "float gShade(bool car){return 1.0;}\n" + LIT1) + "#endif\n");
        LookGl.chunkSet("tonemapping_fragment", "#ifdef USE_FOG\nif(gA[7].x>0.5){\n#ifdef G_VFOG\nvec4 gf=vGF;\n#else\nvec4 gf=vec4(gFogC(normalize(vGW)),gHaze());\n#endif"
                + "\n#ifdef G_FAR\ngf.a*=0.62;\n#endif\n#ifndef TONE_MAPPING\ngf.rgb=gTone(gf.rgb);\n#endif\ngl_FragColor.rgb=mix(gl_FragColor.rgb,gf.rgb,gf.a);}\n#endif\n#ifdef TONE_MAPPING\ngl_FragColor.rgb=gTone(gl_FragColor.rgb);\n#endif");
    }

    /** 換畫質：低、中用省的算法。等級變了就讓場景裡的材質重新編譯（three.js 用色調映射的代號分辨兩種）。 */
    static void quality(int q) {
        if (!on || lite == q < 2) return;
        lite = q < 2;
        chunks();
        LookGl.tone(Gfx.renderer, true, lite);
        if (dome != null) LookGl.define(dome, "G_LITE", lite);
        LookGl.refresh(Gfx.scene);
    }

    private static String rep(String s, String from, String to) {
        int i = s == null ? -1 : s.indexOf(from);
        if (i < 0) throw new IllegalStateException("chunk: " + from);
        return s.substring(0, i) + to + s.substring(i + from.length());
    }

    /** 賽道第一次編譯之後檢查：有材質編譯失敗就記下來、改用原本的畫法重新載入（不會黑畫面）。 */
    public static void check() {
        if (!on) return;
        String e = "1".equals(Js.query("lookfail")) ? "測試" : LookGl.broken(Gfx.renderer);
        if (!e.isEmpty()) fallback(e);
    }

    private static void fallback(String why) {
        Js.warn("[look] 改用原本的畫法：" + why);
        Js.tabSet(KEY, "old");
        Js.reload();
    }

    /** 接下來畫主場景（賽道）：大氣、色調映射與影子打開。 */
    static void main(Three.Camera cam) {
        if (!on) return;
        LookGl.camera(cam, A, 80);
        A[83] = (float) (A[11] * Math.exp(-Math.max(A[81] - A[27], 0) * A[23])); // 鏡頭高度的霧濃度
        A[28] = 1;
        A[29] = 1;
        A[24] = dyn;
        A[25] = stat;
    }

    /** 接下來畫其他場景：照原本的算法。 */
    static void raw() {
        A[28] = 0;
        A[29] = 0;
        A[24] = 0;
        A[25] = 0;
    }

    /** 影子的強度（車子、場景；0 = 關）。 */
    static void shadowK(double car, double scene) {
        dyn = (float) car;
        stat = (float) scene;
    }

    /** 色調映射的輸入矩陣：先調飽和度、乘曝光，再轉到 ACES 的色彩空間（合成一個矩陣，著色器裡只乘一次）。 */
    static void toneMatrix(double sat, double exp) {
        double[][] in = {{.59719, .35458, .04823}, {.07600, .90834, .01566}, {.02840, .13383, .83777}};
        double[] lum = {.2126, .7152, .0722};
        for (int c = 0; c < 3; c++) // 輸入的第 c 個色版
            for (int r = 0; r < 3; r++) {
                double v = 0;
                for (int k = 0; k < 3; k++) v += in[r][k] * (lum[c] * (1 - sat) + (k == c ? sat : 0));
                A[96 + c * 4 + r] = (float) (v * exp / .6);
            }
    }

    static void set(int i, double x, double y, double z, double w) {
        A[i * 4] = (float) x;
        A[i * 4 + 1] = (float) y;
        A[i * 4 + 2] = (float) z;
        A[i * 4 + 3] = (float) w;
    }

    // ================= 材質 =================
    /**
     * 朝上的地面（路面、緩衝區、維修道、市區地面）的反光：視線越平反射越強，映出那個方向的天空；逆光時有拉長的陽光亮帶。
     * k = 天空反射、sun = 陽光亮帶、rough = 反射往上散開的程度（越粗糙越大）。
     */
    static void sheen(Three.Material m, double k, double sun, double rough) {
        if (!on || m == null) return;
        String calc = "vec3 gSheen(vec3 v){vec3 sv=-normalize(v);float sf=1.0-clamp(sv.y,0.0,1.0);sf*=sf;sf*=sf;vec3 sr=normalize(vec3(-sv.x,max(sv.y,0.0)+" + f(rough) + ",-sv.z));vec3 sc=gSky(sr);return mix(sc,vec3(dot(sc,vec3(0.2126,0.7152,0.0722))),0.5)*sf*gA[8].z*" + f(k) + ";}\n"
                + "float gGlint(vec3 v){vec3 sv=-normalize(v);vec3 sh=normalize(sv+gA[0].xyz);float a=max(sh.y,0.0),b=1.0-clamp(sv.y,0.0,1.0);a*=a;float a8=a*a*a*a;b*=b;return a*a8*a8*a8*b*b*" + f(sun) + ";}\n";
        LookGl.patch(m, WET_HEAD + "varying vec4 vSh;\n", "if(gA[7].x>0.5){float st=min(0.45+5.0*dot(diffuseColor.rgb,vec3(0.3333)),1.6);\n#ifdef G_LITE\ngl_FragColor.rgb+=(vSh.rgb+gA[9].rgb*(vSh.a*gShv))*st;\n#else\n"
                + "gl_FragColor.rgb+=(gSheen(vGW)+gA[9].rgb*(gGlint(vGW)*gShv))*st;\n#endif\n}" + WET, "varying vec4 vSh;\n", "\n#ifdef G_LITE\nvSh=vec4(gSheen(vGW),gGlint(vGW));\n#else\nvSh=vec4(0.0);\n#endif\n",
                "sheen" + f(k) + "," + f(sun) + "," + f(rough));
        LookGl.after(m, "#include <fog_pars_vertex>", "#include <fog_pars_fragment>", calc, "s");
        LookGl.swap(m, "#include <encodings_fragment>", "#include <encodings_fragment>\n" + WET_REFL, "r");
        com.grid2026.bridge.WetGl.reflects(m);
    }

    /**
     * 動態模糊（4.0.0-alpha.15，高畫質以上）：鏡頭帶著車往前衝，快門開著的那一下，地面在畫面上滑過 gA[24].w、gA[25].w（世界座標 x、z，公尺）。
     * 只模糊柏油與路緣石，車子、看板與遠景維持清楚，不用另外畫整個畫面（alpha.18 拿掉護牆、草地與緩衝區：看不太出來，卻佔了大部分的時間）。
     * 路緣石（0）把位移換算成貼圖座標，沿著它取樣 4 次；柏油（1）把顆粒沿賽道拉長 9 倍，一樣取樣 1 次。
     */
    static final int TAPS = 0, STREAK = 1;
    private static final String SMEAR_HEAD = """
            vec2 gSmD=vec2(0.0);float gSmK=0.0;
            vec4 gSmT(sampler2D t,highp vec2 u,float k){
              #ifndef G_LITE
              #if G_SMEAR==1
              return texture2D(t,vec2(gSmK>0.0?u.x*0.11:u.x,u.y));
              #else
              if(gSmK>0.0){
                vec2 d=gSmD*k;float l=gSmL;
                return 0.25*(textureLod(t,u-d*0.375,l)+textureLod(t,u-d*0.125,l)+textureLod(t,u+d*0.125,l)+textureLod(t,u+d*0.375,l));
              }
              #endif
              #endif
              return texture2D(t,u);
            }
            """, SMEAR_MAP = """
            #ifdef USE_MAP
            #ifndef G_LITE
            {vec2 V=vec2(gA[24].w,gA[25].w);float s=length(V);
            if(s>0.12){
              #if G_SMEAR==0
              highp vec3 px=dFdx(vGW),py=dFdy(vGW),D=vec3(V.x,0.0,V.y);highp vec2 X=dFdx(vUv),Y=dFdy(vUv);
              highp float a=dot(px,px),b=dot(px,py),c=dot(py,py),e=dot(px,D),f=dot(py,D),q=a*c-b*b;
              if(q>a*c*1e-5){
                gSmD=clamp(((c*e-b*f)*X+(a*f-b*e)*Y)/q,-2.0,2.0);
                vec2 z=vec2(textureSize(map,0));
                if(dot(gSmD*z,gSmD*z)>max(dot(X*z,X*z),dot(Y*z,Y*z))){gSmK=1.0;gSmL=max(0.0,0.5*log2(max(min(dot(X*z,X*z),dot(Y*z,Y*z)),1.0)));}
              }
              #else
              gSmK=smoothstep(0.12,0.45,s);
              #endif
            }}
            #endif
            vec4 texelColor=gSmT(map,vUv,1.0);
            texelColor=mapTexelToLinear(texelColor);
            diffuseColor*=texelColor;
            #endif
            """;

    static Three.Material smear(Three.Material m, int kind) {
        if (on && gl2on) LookGl.smear(m, "#define G_SMEAR " + kind + "\nfloat gSmL=0.0;\n" + SMEAR_HEAD, SMEAR_MAP);
        return m;
    }

    /** 這一格鏡頭跟著車移動的速度（公尺／秒，世界座標）；快門 1/110 秒。 */
    public static void motion(double vx, double vz) {
        A[99] = (float) (vx / 110);
        A[103] = (float) (vz / 110);
    }

    /** 濕路面（4.0.0-alpha.12）：gA[21].w = 有多濕（0 = 乾，整段跳過）、gA[22].w = 雨的時間（負 = 沒下雨）、gA[23].w = 有倒影貼圖。 */
    private static final String WET_HEAD = """
            uniform sampler2D gRefl;uniform highp mat4 gRM;uniform highp vec4 gRP;
            vec4 gWt=vec4(0.0);
            highp float gH2(highp vec2 p){highp vec3 q=fract(vec3(p.xyx)*0.1031);q+=dot(q,q.yzx+33.33);return fract((q.x+q.y)*q.z);}
            float gN2(highp vec2 p){highp vec2 i=floor(p);vec2 f=fract(p);f=f*f*(3.0-2.0*f);return mix(mix(gH2(i),gH2(i+vec2(1.0,0.0)),f.x),mix(gH2(i+vec2(0.0,1.0)),gH2(i+vec2(1.0,1.0)),f.x),f.y);}
            """;
    /** 變暗、映出天空；積水的地方（大片的雜訊）更亮、更像鏡子。下雨時水面有細碎的漣漪。 */
    private static final String WET = """

            if(gA[7].x>0.5&&gA[21].w>0.0){
              highp vec2 wp=gA[20].xz+vGW.xz;
              float wd=length(vGW),wn=gN2(wp*0.17);
              #ifndef G_LITE
              wn=wn*0.62+gN2(wp*vec2(0.61,0.57))*0.26+gN2(wp*1.9)*0.12;
              #endif
              float pd=smoothstep(0.50,0.68,wn+mix(-0.02,0.07,smoothstep(0.85,1.0,gA[21].w)));
              vec3 v=-normalize(vGW);
              vec2 rp=vec2(0.0);
              #ifndef G_LITE
              if(wd<45.0){
                float rk=(1.0-wd/45.0)*(gA[22].w>=0.0?0.020:0.006);
                highp vec2 wt=wp*9.0+vec2(gA[22].w*3.1,-gA[22].w*2.3);
                rp=(vec2(gN2(wt),gN2(wt.yx+17.0))-0.5)*rk*(0.5+pd);
              }
              #endif
              float c1=1.0-clamp(v.y,0.0,1.0),c2=c1*c1,F=0.025+0.975*c2*c2*c1;
              vec3 wr=normalize(vec3(-v.x+rp.x,max(v.y,0.0)+mix(0.10,0.01,pd),-v.z+rp.y));
              float wk=F*mix(0.50,0.92,pd)*gA[21].w;
              gl_FragColor.rgb=gl_FragColor.rgb*mix(1.0,mix(0.58,0.36,pd),gA[21].w)*(1.0-wk)+gSky(wr)*wk*0.80;
              gWt=vec4(rp,pd,wk);
            }
            """;
    /** 倒影貼圖（已經是畫面上的顏色）：粗糙的地方上下拉長、糊開；離鏡射的平面太遠的坡道不套。 */
    private static final String WET_REFL = """
            #ifndef G_LITE
            if(gA[23].w>0.5&&gWt.w>0.004){
              highp vec3 rw=gA[20].xyz+vGW;
              float rh=abs(dot(gRP.xyz,rw)+gRP.w),rf=smoothstep(1.6,0.35,rh)*smoothstep(220.0,120.0,length(vGW));
              if(rf>0.0){
                highp vec4 rc=gRM*vec4(rw,1.0);vec2 ru=rc.xy/rc.w+gWt.xy*vec2(0.7,1.2);
                float rs=mix(0.030,0.004,gWt.z);
                vec4 rt=texture2D(gRefl,ru)*0.34+texture2D(gRefl,ru+vec2(rs*0.12,rs))*0.24+texture2D(gRefl,ru-vec2(rs*0.12,rs))*0.24+texture2D(gRefl,ru+vec2(-rs*0.1,rs*2.1))*0.18;
                float rk=rf*min(1.0,sqrt(gWt.w)*1.05)*mix(0.72,0.95,gWt.z);
                gl_FragColor.rgb=gl_FragColor.rgb*(1.0-rt.a*rk)+rt.rgb*rk;
              }
            }
            #endif
            """;

    /** 大樓的外牆：樓層與窗戶用算的（不用貼圖），玻璃映出天空，牆腳較暗；黃昏與夜間有些窗戶亮著。 */
    static void facade(Three.Material m) {
        if (!on || !shadows) return;
        LookGl.patch(m, "varying highp vec3 vBp;varying vec3 vBn;varying vec4 vBs;\nfloat gH(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}",
                """
                {vec3 an=abs(vBn);
                if(an.y<0.5){
                  float W=an.x>0.5?vBs.z:vBs.x,u=an.x>0.5?vBp.z:vBp.x,q=vBs.w,cols=max(2.0,floor(W/mix(1.9,2.3,q)));
                  vec2 c=vec2((u/W+0.5)*cols,(vBp.y-1.0)/3.4),fr=fract(c),id=floor(c),w=fwidth(c)+1e-4;
                  vec2 lo=q>0.62?vec2(0.05,0.10):vec2(0.24,0.26),hi=q>0.62?vec2(0.95,0.96):vec2(0.76,0.82);
                  vec2 e=smoothstep(lo-w*0.5,lo+w*0.5,fr)*(1.0-smoothstep(hi-w*0.5,hi+w*0.5,fr));
                  float m=mix(e.x*e.y,(hi.x-lo.x)*(hi.y-lo.y),clamp(max(w.x,w.y)*1.6-0.5,0.0,1.0));
                  m*=step(0.0,c.y)*step(vBp.y,vBs.y-1.0);
                  highp vec3 n=normalize(cross(dFdx(vGW),dFdy(vGW)));if(dot(n,vGW)>0.0)n=-n;
                  vec3 v=normalize(vGW);float fz=0.10+0.90*pow(1.0-clamp(-dot(n,v),0.0,1.0),5.0);
                  vec3 g=vec3(0.012,0.016,0.022)*gA[10].rgb+gEnv(reflect(v,n))*fz*1.25;
                  float on=1.0-step(gA[10].w,gH(id+floor(vBn.xz*7.0+0.5)+floor(q*31.0)));
                  g+=on*vec3(1.0,0.66,0.32)*(0.35+0.75*gH(id.yx+floor(q*17.0)))*(gA[10].w>0.3?0.75:0.9);
                  gl_FragColor.rgb=mix(gl_FragColor.rgb*mix(0.5,1.0,smoothstep(0.0,7.0,vBp.y)),g,m);
                }else gl_FragColor.rgb*=0.72;}
                """,
                "varying highp vec3 vBp;varying vec3 vBn;varying vec4 vBs;",
                "\n#ifdef USE_INSTANCING\nvBs=vec4(length(instanceMatrix[0].xyz),length(instanceMatrix[1].xyz),length(instanceMatrix[2].xyz),fract(sin(dot(instanceMatrix[3].xz,vec2(1.2989,7.8233)))*4375.85));\n#else\nvBs=vec4(1.0);\n#endif\nvBp=position*vBs.xyz;vBn=normal;",
                "facade");
    }

    /** 貼圖上 v0–v1 這一段是玻璃（維修大樓樓上的窗帶）：映出那個方向的天空，越斜越亮。 */
    static void glassBand(Three.Material m, double v0, double v1) {
        if (!on || !shadows) return;
        LookGl.patch(m, null, "if(gA[7].x>0.5&&vUv.y>" + f(v0) + "&&vUv.y<" + f(v1) + "&&dot(diffuseColor.rgb,vec3(1.0))<0.35){highp vec3 n=normalize(cross(dFdx(vGW),dFdy(vGW)));if(dot(n,vGW)>0.0)n=-n;"
                + "vec3 v=normalize(vGW);gl_FragColor.rgb=gl_FragColor.rgb*0.35+gEnv(reflect(v,n))*(0.12+0.88*pow(1.0-clamp(-dot(n,v),0.0,1.0),5.0))*1.1;}", null, null, "glass" + f(v0));
    }

    /** 地平線的剪影（山、丘陵、城市）：受時段的光照影響，越下面越融進霧裡，向太陽的那一側是逆光的剪影。 */
    static void skyline(Three.Material m) {
        if (!on) return;
        LookGl.swap(m, "#include <tonemapping_fragment>", "{vec3 rd=normalize(vGW);float rs=0.5-0.5*dot(normalize(rd.xz),gA[8].xy);"
                + "vec3 rc=diffuseColor.rgb*(gA[10].rgb*0.85+gA[9].rgb*0.55*rs*rs);float rh=mix(gA[8].w,1.0,smoothstep(0.42,0.04,vUv.y));"
                + "\n#ifdef G_VFOG\nvec3 rf=vGF.rgb;\n#else\nvec3 rf=gFogC(rd);\n#endif\ngl_FragColor.rgb=gTone(mix(rc,rf,rh));}", "skyline");
    }

    /** 這個材質自己發光或是介面（賽車線、號誌、螢幕、尾燈）：不受時段的明暗與色調映射影響。 */
    public static Three.Material glow(Three.Material m) {
        return on ? LookGl.glow(m) : m;
    }

    /** 告示牌（距離牌、X／Z MODE、號誌架的字）：受光照影響，但暗的時候有自己的燈，隨時看得清楚。 */
    static Three.Material sign(Three.Material m) {
        if (on) LookGl.swap(m, "gA[7].x>0.5?gLit():vec3(1.0)", "gA[7].x>0.5?max(gLit(),vec3(0.85/max(gA[7].w,0.3)*0.8)):vec3(1.0)", "sign");
        return m;
    }

    /** 看板的背面是素的深灰色：重播的鏡頭會從背面拍到，直接貼圖的話字是左右相反的。front = 有字的那一面是不是正面。 */
    static Three.Material back(Three.Material m, boolean front) {
        LookGl.swap(m, "#include <map_fragment>", "#include <map_fragment>\nif(" + (front ? "!" : "") + "gl_FrontFacing)diffuseColor.rgb=vec3(0.05,0.06,0.075);", front ? "back" : "backF");
        return m;
    }

    /** 遠山：霧少一點，才看得出是長著樹的山（原本幾乎整片是白的）。 */
    static Three.Material far(Three.Material m) {
        if (on) LookGl.define(m, "G_FAR", true);
        return m;
    }

    /** 頂點很多、畫面上很小的東西（車、觀眾）：霧固定逐像素算，不在頂點算。 */
    static Three.Material pix(Three.Material m) {
        if (on) LookGl.define(m, "G_PIX", true);
        return m;
    }

    /** 黑色的半透明貼花（膠痕、煞車痕、接觸陰影）：不用打光與色調映射，只在遠處跟著霧變淡。 */
    static Three.Material dark(Three.Material m) {
        if (!on) return m;
        LookGl.glow(m);
        LookGl.swap(m, "#include <tonemapping_fragment>", "\ngl_FragColor.a*=1.0-0.55*gA[21].w;\n#ifdef G_VFOG\ngl_FragColor.a*=1.0-vGF.a;\n#else\ngl_FragColor.a*=1.0-gHaze();\n#endif\n", "dark");
        return m;
    }

    /** 圍網這種細線條：不分朝向、用平均的亮度，不必求面的方向。 */
    static Three.Material thin(Three.Material m) {
        if (on) LookGl.define(m, "G_FLAT", true);
        return m;
    }

    /** 牆外的地面：車子的影子照不到，低、中畫質不用取樣。 */
    static Three.Material distant(Three.Material m) {
        if (on) LookGl.define(m, "G_NOCAR", true);
        return m;
    }

    /**
     * 烤漆映出來的四周（4.0.0-alpha.94）：天空、雲、地平線上高低不一的樹和看台、路面。r = 反射的方向，w = 這一點的世界座標：
     * 車往前開，地平線的影子就跟著滑過車身。太陽在透明漆上的亮點另外算（gCoat），比底下的漆面銳利很多。
     */
    private static final String PAINT = """
            #ifdef USE_FOG
            float gPh(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
            float gPn(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);return mix(mix(gPh(i),gPh(i+vec2(1.0,0.0)),f.x),mix(gPh(i+vec2(0.0,1.0)),gPh(i+vec2(1.0,1.0)),f.x),f.y);}
            vec3 gPaint(vec3 r,highp vec3 w,float k){
              vec3 c=gSky(vec3(r.x,max(r.y,0.0),r.z));
              #ifndef G_LITE
              if(r.y>0.02&&gA[19].w>0.0){
                vec2 u=r.xz/(r.y+0.24);float n=gPn(u*1.6+3.0)*0.62+gPn(u*3.9)*0.38;
                c=mix(c,gA[18].rgb,smoothstep(1.0-gA[18].w,1.25-gA[18].w*0.6,n)*smoothstep(0.02,0.24,r.y)*gA[19].w*0.85);
              }
              #endif
              if(gA[11].w>0.0)c+=vec3(1.0,0.93,0.80)*gA[11].w*smoothstep(0.08,0.0,abs(r.y-0.42))*(0.5+0.5*sin(atan(r.x,r.z)*14.0+dot(w.xz,vec2(0.21,0.17))));
              vec2 q=normalize(r.xz+vec2(1e-4))*7.0+w.xz*0.045;
              float h=0.035+0.15*gPn(q)*gPn(q*0.37+9.0);
              #ifndef G_LITE
              h+=0.022*gPn(q*4.3);
              #endif
              h=mix(0.08,h,k);
              c=mix(gA[10].rgb*vec3(0.085,0.10,0.075)+gA[9].rgb*0.018,c,smoothstep(h-mix(0.16,0.012,k),h+mix(0.22,0.02,k),r.y));
              return mix(c,gA[5].rgb*(0.55+0.50*smoothstep(-0.8,-0.05,r.y)),smoothstep(mix(0.10,0.012,k),mix(-0.16,-0.02,k),r.y));
            }
            vec3 gCoat(vec3 r){
              float s=max(dot(r,gA[0].xyz),0.0);
              #ifdef G_LITE
              s*=s;s*=s;s*=s;s*=s;s*=s;s*=s;float a=s*s;a*=a;return gA[9].rgb*(a*a*8.0+s*0.8);
              #else
              return gA[9].rgb*(pow(s,1600.0)*30.0+pow(s,110.0)*1.5);
              #endif
            }
            #endif
            """;

    // gPaint 的 k：貼近鏡頭的零件（第一人稱的後照鏡）把天際線的倒影暈開，不然小圓角上會像油漆往下滴
    /** 車的倒影：改成映出目前時段的四周與太陽（車庫、頒獎典禮照原本的）；高畫質的烤漆近看有細細的金屬亮粉。 */
    static Three.Material car(Three.Material m) {
        pix(m);
        if (!on) return m;
        LookGl.after(m, "#none", "#include <fog_pars_fragment>", PAINT, "paint");
        LookGl.swap(m, "reflectedLight.indirectSpecular+=cE*cE*cF*cG*gK;", """
                vec3 cS=cE*cE;
                #ifdef USE_FOG
                if(gA[7].x>0.5){
                  highp vec3 cW=gA[20].xyz+gA[21].xyz*-vViewPosition.x+gA[22].xyz*-vViewPosition.y+gA[23].xyz*-vViewPosition.z;
                  cS=mix(gEnv(cR),gPaint(cR,cW,smoothstep(1.5,4.0,length(vViewPosition))),smoothstep(0.35,0.8,cG))*gA[8].z;
                  float cP=smoothstep(0.6,0.9,cG)*(1.0-cM);cF+=cP*0.10;
                  reflectedLight.directSpecular+=gCoat(cR)*gShv*cP*(0.05+0.9*(cF-0.12));
                  #if !defined( G_LITE ) && defined( USE_MAP )
                  highp vec2 fu=vUv*1300.0;float fw=max(fwidth(fu.x),fwidth(fu.y)),fk=smoothstep(1.5,4.0,length(vViewPosition))*(1.0-smoothstep(0.35,0.9,fw));
                  if(fk*cP>0.0){vec2 fj=vec2(gPh(floor(fu)),gPh(floor(fu)+7.0))-0.5;vec3 fr=normalize(cR+vec3(fj.x,abs(fj.x*fj.y),fj.y)*1.1);
                    reflectedLight.directSpecular+=gA[9].rgb*diffuseColor.rgb*pow(max(dot(fr,gA[0].xyz),0.0),24.0)*gShv*fk*cP*0.9;}
                  #endif
                }
                #endif
                reflectedLight.indirectSpecular+=cS*cF*cG*gK;""", "car6");
        return m;
    }

    /**
     * 路面的凹凸（4.0.0-alpha.94，中畫質以上）：朝著太陽的那一面亮、背著的暗。大片的起伏兩級都有；石子的顆粒在高畫質由法線貼圖做，
     * 中畫質逐頂點打光、沒有法線，改成往太陽的方向多取一次底圖，用明暗的差當成凹凸。在 {@link #sheen} 之後呼叫。
     */
    static void bump(Three.Material m) {
        if (!on || m == null || Gfx.lv < 1) return;
        LookGl.patch(m, null, """
                if(gA[7].x>0.5){
                  float bd=length(vGW),bk=gShv*(1.0-gA[21].w)*clamp(dot(gA[9].rgb,vec3(0.33))*0.5,0.0,1.0);vec2 bL=gA[8].xy;
                  highp vec2 bp=gA[20].xz+vGW.xz;float br=0.0;
                  if(bd<55.0)br+=((gN2(bp*1.7)-gN2(bp*1.7+bL*0.36))*0.20+(gN2(bp*5.3)-gN2(bp*5.3+bL*0.42))*0.17)*(1.0-smoothstep(14.0,55.0,bd));
                  #ifdef G_LITE
                  if(bd<34.0){
                    highp vec3 X=dFdx(vGW),Y=dFdy(vGW);highp vec2 U=dFdx(vUv),V=dFdy(vUv);highp float q=X.x*Y.z-X.z*Y.x;
                    if(abs(q)>1e-10){
                      vec2 d=((bL.x*Y.z-bL.y*Y.x)*U+(X.x*bL.y-X.z*bL.x)*V)/q*0.007;
                      br+=clamp((texture2D(map,vUv).g-texture2D(map,vUv+d).g)*3.2,-0.4,0.4)*(1.0-smoothstep(12.0,34.0,bd));
                    }
                  }
                  #endif
                  gl_FragColor.rgb*=1.0+br*bk;
                }
                """, null, null, "bump");
    }

    /** 天空：漸層、日輪與光暈、兩層薄雲；最後加一點雜訊避免色帶。跟著鏡頭移動，永遠在最遠處。 */
    static Three.Material dome(Three.Texture clouds) {
        JSObject u = LookGl.uniforms(clouds);
        dome = Three.shader(Params.of().i("side", Three.BACK_SIDE).b("depthWrite", false).b("fog", false).b("toneMapped", false).o("uniforms", u)
                .s("vertexShader", "varying vec3 vD;varying vec3 vC;varying vec3 vL;varying vec3 vK;\n" + SKY + TONE + ENC + """
                        void main(){
                          vD=position;vC=vL=vK=vec3(0.0);
                          #ifdef G_LITE
                          vec3 d=normalize(position);
                          float s=max(dot(d,gA[0].xyz),0.0);s*=s;s=s*s*s*0.8;
                          vC=gEnc(gTone(gSky(vec3(d.x,max(d.y,0.0),d.z))));vL=gEnc(gTone(gA[18].rgb+gA[4].rgb*s));vK=gEnc(gTone(gA[19].rgb+gA[4].rgb*s));
                          #endif
                          vec4 p=projectionMatrix*vec4(mat3(viewMatrix)*position,1.0);gl_Position=vec4(p.xy,p.w*0.99999,p.w);
                        }
                        """)
                .s("fragmentShader", "uniform sampler2D map;varying vec3 vD;varying vec3 vC;varying vec3 vL;varying vec3 vK;\n" + BASE + """
                        float gN(){return (fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(0.06711056,0.00583715))))-0.5)/200.0;}
                        float gCov(vec2 n,float y){return smoothstep(1.0-gA[18].w,1.18-gA[18].w*0.72,n.r*0.62+n.g*0.38)*smoothstep(0.015,0.16,y)*gA[19].w;}
                        void main(){
                          vec3 d=normalize(vD);
                          float s=dot(d,gA[0].xyz);
                          vec2 u=d.xz/(max(d.y,0.0)+0.16);
                          #ifdef G_LITE
                          // 低、中畫質：天空與雲的顏色在頂點就算到最後（色調映射、編碼），這裡只混合
                          vec2 n=texture2D(map,u*0.055+vec2(0.13,0.41)).rg;
                          float k=clamp((n.r*0.62+n.g*0.38-1.0+gA[18].w)/(0.18+0.28*gA[18].w),0.0,1.0)*clamp(d.y*7.0-0.1,0.0,1.0)*gA[19].w*0.9;
                          vec3 c=mix(vC,mix(vL,vK,clamp((n.r-0.35)*1.7,0.0,1.0)),k*k*(3.0-2.0*k));
                          if(s>0.98)c+=smoothstep(0.99983,0.99993,s)*step(0.001,gA[4].w)+0.35*pow(s,900.0)*step(0.001,gA[4].w);
                          gl_FragColor=vec4(c+gN(),1.0);
                          #else
                          vec3 c=gSky(vec3(d.x,max(d.y,0.0),d.z));
                          if(d.y>0.015&&gA[19].w>0.0){
                            vec2 n=texture2D(map,u*0.055+vec2(0.13,0.41)).rg;
                            float th=texture2D(map,(u+gA[0].xz*0.16)*0.055+vec2(0.13,0.41)).r;
                            vec3 l=mix(gA[18].rgb,gA[19].rgb,clamp((th-0.35)*1.7,0.0,1.0));
                            float s2=max(s,0.0);s2*=s2;l+=gA[4].rgb*(s2*s2*s2*0.8);
                            c=mix(c,l,gCov(n,d.y)*0.9);
                          }
                          if(s>0.98)c+=gA[9].rgb*(gA[4].w*smoothstep(0.99983,0.99993,s)+gA[4].w*0.05*pow(s,900.0));
                          gl_FragColor=vec4(gTone(c),1.0);
                          #include <encodings_fragment>
                          gl_FragColor.rgb+=gN();
                          #endif
                        }
                        """).get());
        LookGl.define(dome, "G_LITE", lite);
        return dome;
    }

    private static Three.Material dome;

    /** 寫進著色器的數字（一定有小數點）。 */
    static String f(double v) {
        long k = Math.round(v * 1000);
        long a = Math.abs(k) / 1000, b = Math.abs(k) % 1000;
        return (k < 0 ? "-" : "") + a + "." + (b < 10 ? "00" : b < 100 ? "0" : "") + b;
    }
}
