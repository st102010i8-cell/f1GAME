package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.track.TrackData;

/**
 * 輪胎煙與排氣管回火（移植自原 js/graphics.js）。
 *
 * <ul>
 * <li>輪胎煙：256 團的循環池（3.5 起電腦車鎖死也會冒）；4.0.0-alpha.24 起每一團會長大、翻滾、被車帶著走，向陽面亮、背陽面暗；起步轉速過高時兩個後輪冒煙，高畫質時重煞加大轉向（前輪）或開出路面也會冒（只有玩家的車）。
 * 數量依畫質（低畫質沒有煙、中畫質一半）。</li>
 * <li>回火：引擎聲發出回火聲時，車尾亮一下 0.09 秒的橘色光（只在高畫質）。</li>
 * </ul>
 */
public final class Effects {
    private Effects() {
    }

    private static final int SM_N = 256;
    private static final float[] smPos = new float[SM_N * 3], smCol = new float[SM_N * 4], smTint = new float[SM_N * 3], smShape = new float[SM_N * 2];
    private static final double[] life = new double[SM_N], vx = new double[SM_N], vy = new double[SM_N], vz = new double[SM_N],
            fade = new double[SM_N], big = new double[SM_N], size0 = new double[SM_N], spin = new double[SM_N];
    private static int smNext = 0;
    private static double smSkip = 0, popFlash = 0;
    private static Three.Obj3D smokePts, flame;
    private static Three.Attr posAttr, colAttr, shapeAttr;

    /** 啟動時建立（Gfx.init 之後）。 */
    /** 柔和的圓形光點貼圖（煙、尾焰、選賽道畫面的光點共用）。 */
    public static Three.Texture smokeTex;

    public static void init() {
        for (int i = 0; i < SM_N; i++) smPos[i * 3 + 1] = -999;
        smokeTex = Gfx.canvasTex(64, 64, (c, w, h) -> {
            Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 2, w / 2.0, h / 2.0, w / 2.0);
            g.addColorStop(0, "rgba(255,255,255,.9)");
            g.addColorStop(1, "rgba(255,255,255,0)");
            c.setFillGradient(g);
            c.fillRect(0, 0, w, h);
        }, false);
        Gfx.keep(smokeTex);
        Three.Geometry geo = Three.geometry();
        posAttr = Three.attr(smPos, 3);
        colAttr = Three.attr(smCol, 4);
        geo.setAttribute("position", posAttr);
        geo.setAttribute("color", colAttr);
        shapeAttr = Three.attr(smShape, 2);
        geo.setAttribute("aS", shapeAttr);
        for (Three.Attr a : new Three.Attr[] {posAttr, colAttr, shapeAttr}) Three.dynamic(a);
        smokePts = Three.points(geo, Look.on ? puffMat() : Three.pointsMaterial(Params.of().n("size", 1.5).o("map", smokeTex).b("transparent", true).b("depthWrite", false)
                .b("vertexColors", true).b("sizeAttenuation", true).get()));
        smokePts.setFrustumCulled(false);
        smokePts.setRenderOrder(4);
        Gfx.scene.add(smokePts);
        Mirror.skip(smokePts); // 後照鏡不畫輪胎煙（3.3）
        flame = Three.sprite(Three.spriteMaterial(Params.of().o("map", smokeTex).hex("color", 0xffa24a).b("transparent", true).b("depthWrite", false)
                .i("blending", Three.ADDITIVE_BLENDING).b("fog", false).get()));
        flame.setVisible(false);
        flame.getScale().set(0.9, 0.9, 1);
        Gfx.scene.add(flame);
        Mirror.skip(flame);
        initSparks();
        TyreMarks.init();
        applyQuality();
    }

    private static final float[] half = new float[1];

    /**
     * 有體積感的煙（4.0.0-alpha.24）：每一團有自己的大小與角度，用雲狀的貼圖，當成一顆球算向陽面與背陽面的亮度；
     * 靠近鏡頭時淡出，貼到地面的地方往鏡頭拉近一點，不會切出直線。
     */
    private static Three.Material puffMat() {
        org.teavm.jso.JSObject u = com.grid2026.bridge.LookGl.uniforms(Surface.puffTex());
        com.grid2026.bridge.WetGl.uniform(u, "gH", half);
        return Three.shader(Params.of().b("transparent", true).b("depthWrite", false).b("fog", false).b("toneMapped", false).o("uniforms", u)
                .s("vertexShader", "#define G_LITE\nattribute vec4 color;attribute vec2 aS;uniform float gH[1];varying vec4 vC;varying vec3 vD,vL;varying vec2 vR;\n" + Look.COLOR + Weather.DEPTH_V + """
                        void main(){
                          vec4 mv=viewMatrix*vec4(position+vec3(0.0,aS.x*0.27,0.0),1.0); // 越大團、中心越高，像是堆在地上
                          float d=-mv.z;
                          vec3 amb=mix(gA[11].rgb,gA[10].rgb,0.75);
                          vC=vec4(gOut(color.rgb*(amb*0.95+gA[9].rgb*0.62)),color.a*smoothstep(1.0,7.0,d)*exp(-gA[20].w*max(d,0.0)));
                          vD=gOut(color.rgb*(amb*0.72+gA[9].rgb*0.10));
                          vL=mat3(viewMatrix)*gA[0].xyz;
                          vR=vec2(cos(aS.y),sin(aS.y));
                          gl_Position=projectionMatrix*mv;
                          gl_PointSize=min(aS.x*projectionMatrix[1][1]*gH[0]/max(d,0.1),gH[0]*1.2);
                          #include <logdepthbuf_vertex>
                          #ifdef USE_LOGDEPTHBUF_EXT
                          vFragDepth=max(1.0,vFragDepth-aS.x*0.7);
                          #endif
                        }
                        """)
                .s("fragmentShader", Weather.DEPTH_F + """
                        uniform sampler2D map;varying vec4 vC;varying vec3 vD,vL;varying vec2 vR;
                        void main(){
                          #include <logdepthbuf_fragment>
                          vec2 q=gl_PointCoord-0.5;
                          vec4 t=texture2D(map,vec2(q.x*vR.x-q.y*vR.y,q.x*vR.y+q.y*vR.x)+0.5);
                          float a=vC.a*t.r*step(dot(q,q),0.245);if(a<0.004)discard;
                          vec3 n=vec3(q.x,-q.y,0.0)*2.0;n.z=sqrt(max(0.0,1.0-dot(n,n)));
                          float l=clamp(dot(n,vL)*0.5+0.5+(t.g-0.5)*0.7,0.0,1.0);
                          gl_FragColor=vec4(mix(vD,vC.rgb,l),a);
                        }
                        """).get());
    }

    /** 畫質改變（低畫質沒有煙）。 */
    static void applyQuality() {
        if (smokePts != null) smokePts.setVisible(Gfx.smoke > 0);
        Weather.quality();
    }

    /** 冒一團輪胎煙：依畫質跳過一部分；wx、wz 是車子的速度，煙會被帶著往前一小段。 */
    static void emitSmoke(double x, double y, double z, double wx, double wz) {
        if (Weather.now != Weather.DRY && Math.random() < .7) return; // 路面濕：輪胎不太冒煙
        emit(x, y, z, .92, .92, .92, wx * .24, wz * .24, 2.1 + Math.random() * 1.2, .44);
    }

    /** 冒一團有顏色的煙塵（4.0.0-alpha.8：砂石、草地揚起的塵土）。 */
    private static void emit(double x, double y, double z, double r0, double g0, double b0, double wx, double wz, double size, double alpha) {
        double r = Gfx.smoke;
        if (r <= 0) return;
        smSkip += r;
        if (smSkip < 1) return;
        smSkip -= 1;
        int i = smNext;
        smNext = (smNext + 1) % SM_N;
        smTint[i * 3] = (float) r0;
        smTint[i * 3 + 1] = (float) g0;
        smTint[i * 3 + 2] = (float) b0;
        life[i] = 1;
        vx[i] = wx + (Math.random() - .5) * 2.4;
        vy[i] = 0.25 + Math.random() * .8;
        vz[i] = wz + (Math.random() - .5) * 2.4;
        big[i] = size;
        size0[i] = .5 + Math.min(1, Math.hypot(wx, wz) * .06); // 車越快，煙一離開輪胎就散得越開
        fade[i] = alpha * (.8 + Math.random() * .4);
        spin[i] = Math.random() * 6.283;
        smPos[i * 3] = (float) x;
        smPos[i * 3 + 1] = (float) y;
        smPos[i * 3 + 2] = (float) z;
    }

    /** 剛從草地、砂石回到柏油的車，後輪甩出一點塵土（4.0.0-alpha.12）。 */
    static void dirt(com.grid2026.race.RaceSession.Car c, double fx, double fz) {
        double sd = Math.random() < .5 ? -.8 : .8;
        emit(c.rx - fx * 2 + fz * sd, c.ry + .15, c.rz - fz * 2 - fx * sd, .50, .43, .31, fx * c.st.v * .2, fz * c.st.v * .2, 1.6, .4);
    }

    /**
     * 玩家的車跑完一個物理步之後（原 physics.js 裡的兩處 emitSmoke）：
     * 起步空轉時兩個後輪冒煙；高畫質、車速 &gt; 22 m/s、重煞加大轉向或開出路面時冒一團。
     */
    public static void afterStep(CarState c, TrackData T, boolean live) {
        double fx = Math.sin(c.h), fz = Math.cos(c.h);
        double wx = fx * c.v, wz = fz * c.v;
        // 每秒 120 步：平均三、四步冒一團，每一團大而慢，不是一堆小點
        if (c.lSpin > 0 && Math.random() < .6) {
            double sd = Math.random() < .5 ? -.8 : .8;
            emitSmoke(c.x - fx * 1.9 + fz * sd, c.y + .3, c.z - fz * 1.9 - fx * sd, wx, wz);
        }
        if (live && Gfx.lv >= 2 && c.v > 22) {
            double ad = Math.abs(c.d), hwc = T.hwAt(c.s), sd = Math.random() < .5 ? -.8 : .8;
            double paved = hwc + (c.d > 0 ? T.apl[c.idx] : T.apr[c.idx]);
            if (ad > paved + .4) { // 柏油緩衝區外面：砂石或草地，後輪揚起塵土
                if (Math.random() < .6) emit(c.x - fx * 2.1 + fz * sd, c.y + .25, c.z - fz * 2.1 - fx * sd, .62, .54, .40, wx * .2, wz * .2, 3.2 + Math.random() * 1.6, .7);
            } else if (c.uBrk > .8 && Math.abs(c.steer) > .4 && Math.random() < .45) // 重煞又轉向：前輪鎖死（和地上的胎痕同一個條件）
                emitSmoke(c.x + fx * 1.75 + fz * sd, c.y + .2, c.z + fz * 1.75 - fx * sd, wx, wz);
            else if (ad > hwc + 1.4 && Math.random() < .3) emitSmoke(c.x - fx * 1.75 + fz * sd, c.y + .2, c.z - fz * 1.75 - fx * sd, wx, wz);
        }
    }

    // ================= 火花（4.0.0-alpha.8） =================
    /** 底板的鈦塊磨到地面的火花：每顆畫三個點（沿速度方向拖尾），落地彈一次。 */
    private static final int SP_N = 120, SP_T = 6;
    private static final float[] spPos = new float[SP_N * SP_T * 3], spCol = new float[SP_N * SP_T * 4];
    private static final double[] spL = new double[SP_N], spX = new double[SP_N], spY = new double[SP_N], spZ = new double[SP_N], spVx = new double[SP_N], spVy = new double[SP_N], spVz = new double[SP_N], spG = new double[SP_N];
    private static int spNext;
    private static boolean spLive;
    private static Three.Obj3D sparkPts;
    private static Three.Attr spPosA, spColA;

    private static void initSparks() {
        for (int i = 0; i < SP_N * SP_T; i++) spPos[i * 3 + 1] = -999;
        Three.Geometry g = Three.geometry();
        spPosA = Three.attr(spPos, 3);
        spColA = Three.attr(spCol, 4);
        g.setAttribute("position", spPosA);
        g.setAttribute("color", spColA);
        // 煙的貼圖邊緣太淡，火花用中心實、邊緣短的亮點
        Three.Texture tex = Gfx.canvasTex(32, 32, (c, w, h) -> {
            Canvas2D.Gradient gr = c.createRadialGradient(w / 2.0, h / 2.0, 0, w / 2.0, h / 2.0, w / 2.0);
            gr.addColorStop(0, "rgba(255,255,255,1)");
            gr.addColorStop(.5, "rgba(255,255,255,1)");
            gr.addColorStop(1, "rgba(255,255,255,0)");
            c.setFillGradient(gr);
            c.fillRect(0, 0, w, h);
        }, false);
        Gfx.keep(tex);
        sparkPts = Three.points(g, Look.glow(Three.pointsMaterial(Params.of().n("size", .13).o("map", tex).b("transparent", true).b("depthWrite", false).b("vertexColors", true)
                .b("sizeAttenuation", true).b("fog", false).get())));
        sparkPts.setFrustumCulled(false);
        sparkPts.setRenderOrder(5);
        Gfx.scene.add(sparkPts);
        Mirror.skip(sparkPts);
    }

    /** 這台車這一格要不要噴火花：高速時偶爾一陣（底板壓到路面起伏），壓路緣石時更多；只在中畫質以上、離鏡頭 90 m 內。 */
    static void carSparks(com.grid2026.race.RaceSession.Car c, CarState s, TrackData T, double dt) {
        if (Gfx.smoke <= 0 || T == null || s.v < 55 || dt > .2) return;
        Three.Vec3 q = Gfx.camera.getPosition();
        if (Math.abs(q.getX() - c.rx) + Math.abs(q.getZ() - c.rz) > 90) return;
        boolean kerb = T.onKerb(s.s, s.d);
        double rate = (kerb ? 2.4 : .22) + (s.v > 78 ? .35 : 0);
        if (Math.random() < rate * dt) c.visBurst = .10 + Math.random() * .22;
        if (c.visBurst <= 0) return;
        c.visBurst -= dt;
        c.visSpark += dt * 150 * Gfx.smoke;
        double fx = Math.sin(c.rh), fz = Math.cos(c.rh);
        while (c.visSpark >= 1) {
            c.visSpark -= 1;
            int i = spNext;
            spNext = (spNext + 1) % SP_N;
            double sd = (Math.random() - .5) * .5, k = .35 + Math.random() * .4, side = (Math.random() - .5) * 5;
            spX[i] = c.rx - fx * 1.7 + fz * sd;
            spY[i] = c.ry + .05;
            spZ[i] = c.rz - fz * 1.7 - fx * sd;
            spG[i] = c.ry + .03;
            spVx[i] = fx * s.v * k + fz * side;
            spVz[i] = fz * s.v * k - fx * side;
            spVy[i] = 1 + Math.random() * 3.6;
            spL[i] = .3 + Math.random() * .4;
        }
        spLive = true;
    }

    private static void tickSparks(double dt) {
        if (!spLive) return;
        spLive = false;
        for (int i = 0; i < SP_N; i++) {
            if (spL[i] <= 0) continue;
            spL[i] -= dt;
            spVy[i] -= 9.8 * dt;
            spX[i] += spVx[i] * dt;
            spY[i] += spVy[i] * dt;
            spZ[i] += spVz[i] * dt;
            if (spY[i] < spG[i] && spVy[i] < 0) {
                spY[i] = spG[i];
                spVy[i] *= -.4;
                spVx[i] *= .7;
                spVz[i] *= .7;
            }
            boolean on = spL[i] > 0;
            spLive |= on;
            double a = Math.min(1, spL[i] * 4);
            for (int t = 0; t < SP_T; t++) {
                int o = (i * SP_T + t) * 3, k = (i * SP_T + t) * 4;
                double b = t * .0028;
                spPos[o] = (float) (spX[i] - spVx[i] * b);
                spPos[o + 1] = on ? (float) (spY[i] - spVy[i] * b) : -999;
                spPos[o + 2] = (float) (spZ[i] - spVz[i] * b);
                spCol[k] = 1;
                spCol[k + 1] = (float) (.3 + .45 * a);
                spCol[k + 2] = (float) (.02 + .22 * a * a);
                spCol[k + 3] = on ? (float) (a * (1 - t * .15)) : 0;
            }
        }
        spPosA.setNeedsUpdate(true);
        spColA.setNeedsUpdate(true);
    }

    /** 引擎聲發出回火聲（Engine.onPop）。 */
    public static void pop() {
        popFlash = 0.09;
    }

    /** 每格：煙往上飄、變淡（原 tickSmoke）；回火的光跟著車尾（原 tickFlame，rx…是畫出來的車位置）。 */
    public static void tick(double dt, boolean racing, boolean hasCar, double rx, double ry, double rz, double rh) {
        boolean any = false;
        for (int i = 0; i < SM_N; i++) {
            if (life[i] <= 0) continue;
            any = true;
            life[i] -= dt * .5;
            double age = 1 - Math.max(0, life[i]), slow = Math.exp(-1.7 * dt);
            vx[i] *= slow;
            vz[i] *= slow;
            vy[i] *= Math.exp(-.6 * dt);
            smPos[i * 3] += (float) (vx[i] * dt);
            smPos[i * 3 + 1] += (float) (vy[i] * dt);
            smPos[i * 3 + 2] += (float) (vz[i] * dt);
            double a = Math.max(0, life[i]);
            for (int q = 0; q < 3; q++) smCol[i * 4 + q] = smTint[i * 3 + q];
            smCol[i * 4 + 3] = (float) (fade[i] * a * Math.sqrt(a) * Math.min(1, age * 60));
            smShape[i * 2] = (float) (size0[i] + big[i] * Math.sqrt(age));
            smShape[i * 2 + 1] = (float) (spin[i] + (i % 2 == 0 ? .9 : -.9) * age);
            if (life[i] <= 0) smPos[i * 3 + 1] = -999;
        }
        if (any) {
            posAttr.setNeedsUpdate(true);
            colAttr.setNeedsUpdate(true);
            shapeAttr.setNeedsUpdate(true);
            half[0] = (float) (com.grid2026.bridge.WetGl.height(Gfx.renderer) * .5);
        }
        tickSparks(dt);
        TyreMarks.flush();
        Weather.tick(dt);
        if (popFlash > 0) popFlash -= dt;
        boolean on = popFlash > 0 && Gfx.lv >= 2 && racing && hasCar;
        flame.setVisible(on);
        if (on) flame.getPosition().set(rx - Math.sin(rh) * 2.75, ry + 0.42, rz - Math.cos(rh) * 2.75);
    }
}
