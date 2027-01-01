package com.grid2026.render;

import com.grid2026.bridge.LookGl;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.bridge.WetGl;
import com.grid2026.car.CarState;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.race.Sky;
import com.grid2026.track.TrackData;
import org.teavm.jso.JSObject;

/**
 * 天氣的畫面（4.0.0-alpha.12）：晴天、雨後（路面濕、雨停了）、下雨。這裡只有畫面；正賽的抓地力在 {@link com.grid2026.car.Phy#grip}（4.0.0-alpha.96），計時賽不受影響。
 * <ul>
 *   <li>路面：變暗、積水映出天空（{@link Look#sheen} 裡的濕路面段落），高畫質以上再加車子與護牆的倒影（{@link #reflect}）。</li>
 *   <li>天空與光線：由 {@link Atmos} 混成陰天。</li>
 *   <li>雨絲：固定在世界裡往下落的線段，跟著鏡頭的範圍循環，位置全部在著色器裡算，每格不用上傳資料。</li>
 *   <li>水花：後輪捲起的水霧，每一團只在產生時寫一次，之後的移動、變大、變淡都在著色器裡算。</li>
 * </ul>
 */
public final class Weather {
    private Weather() {
    }

    public static final int DRY = 0, DAMP = 1, RAIN = 2;
    /** 目前畫面上的天氣。 */
    static int now = DRY;
    /** 目前的雨量 0–1、雲 0–2（0 晴、1 雨後、2 下雨的天空）、路面濕度 0–2；整場一樣的天氣是整數。 */
    static double drops, cloud, road;

    /** 比賽中變天（4.0.0-alpha.110）：這一場的天氣與現在的比賽時間；重播時是重播的時間。 */
    private static Sky sky;
    private static double skyT;
    /** 雲量變多少以後才重算光線；倒影的貼圖先畫過一次，雨開始時才不會停頓。 */
    private static double lit;
    private static boolean warmed;

    /** 每一步（和重播的每一格）告訴畫面現在的天氣；s = null 是整場一樣的天氣。 */
    public static void at(Sky s, double t) {
        if (!Look.on) s = null; // 原本的畫法畫不出雨
        boolean ch = s != sky;
        sky = s;
        skyT = t;
        if (!ch) return;
        warmed = false;
        if (TrackScene.T != null && TrackScene.group != null) {
            Atmos.apply(TrackScene.T, Atmos.now);
            Night.stars();
        }
    }

    /** 頒獎典禮等只分三級的地方用。 */
    static int level() {
        return sky == null ? want() : now;
    }

    /** 讀出這一刻的天氣。 */
    private static void read() {
        if (sky == null) {
            now = want();
            drops = now == RAIN ? 1 : 0;
            cloud = road = now;
            return;
        }
        drops = sky.rain(skyT);
        cloud = sky.cloud(skyT);
        road = sky.wet(skyT);
        now = drops > .03 ? RAIN : road > .12 ? DAMP : DRY;
    }

    /** 路面的著色器參數。 */
    private static void surface() {
        Look.A[87] = (float) (road <= 1 ? .85 * road : .85 + .15 * (road - 1));
    }

    private static double time;
    private static Three.Obj3D rain, spray;
    private static Three.Geometry rainG;

    /** 玩家的選擇；原本的畫法（舊裝置）畫不出濕路面，抓地力照樣受影響。 */
    static int want() {
        return Look.on ? Options.wxLevel() : DRY;
    }

    /** 套用到目前的賽道（{@link Atmos#apply} 呼叫）。 */
    static void apply() {
        read();
        lit = cloud;
        surface();
        Look.A[95] = 0;
        boolean live = sky != null; // 會變天：雨絲與水花一開始就放進場景（數量是 0），雨開始時不用再編譯
        if (now != DRY || live) ensure();
        if (rain != null) rain.setVisible(now == RAIN || live);
        if (spray != null) spray.setVisible(now != DRY || live);
        quality();
        clear();
        if (now == DRY && !live && M != null) WetGl.free(M);
    }

    static void quality() {
        if (rainG != null) WetGl.range(rainG, 2 * (int) Math.max(1, Math.round(drops * (Gfx.lv == 0 ? 900 : Gfx.lv == 1 ? 1800 : DROPS))));
    }

    /** 主畫面用對數深度：自己寫的著色器要跟著算，才不會被所有東西擋住。 */
    private static final String DEPTH_V = "#include <common>\n#include <logdepthbuf_pars_vertex>\n", DEPTH_F = "#include <common>\n#include <logdepthbuf_pars_fragment>\n";

    // ================= 雨絲 =================
    private static final int DROPS = 3600;
    /** 鏡頭的速度（雨絲的斜度是雨相對於鏡頭的速度）。 */
    private static final float[] camV = new float[3];
    private static double lx = Double.NaN, ly, lz;
    /** 目前的時間、畫布高度的一半（像素）。 */
    private static final float[] clock = new float[2];

    private static void ensure() {
        if (rain != null) return;
        float[] p = new float[DROPS * 6], e = new float[DROPS * 2];
        for (int i = 0; i < DROPS; i++) {
            float x = (float) Math.random(), y = (float) Math.random(), z = (float) Math.random();
            for (int k = 0; k < 2; k++) {
                p[i * 6 + k * 3] = x;
                p[i * 6 + k * 3 + 1] = y;
                p[i * 6 + k * 3 + 2] = z;
            }
            e[i * 2 + 1] = 1;
        }
        rainG = Three.geometry();
        rainG.setAttribute("position", Three.attr(p, 3));
        rainG.setAttribute("aE", Three.attr(e, 1));
        JSObject u = LookGl.uniforms(null);
        WetGl.uniform(u, "gCV", camV);
        WetGl.uniform(u, "gT", clock);
        Three.Material rm = Three.shader(Params.of().b("transparent", true).b("depthWrite", false).b("fog", false).b("toneMapped", false).o("uniforms", u)
                .s("vertexShader", "#define G_LITE\nattribute float aE;uniform vec3 gCV;uniform float gT[2];varying vec4 vC;\n" + Look.COLOR + DEPTH_V + """
                        void main(){
                          highp vec3 B=vec3(24.0,15.0,24.0),V=vec3(1.4,-10.5-2.5*position.x,0.9);
                          highp vec3 q=fract(position+(V*gT[0]-gA[20].xyz)/B)-0.5;
                          vec3 rel=q*B,s=(V-gCV)*0.020;
                          float l=length(s);s*=min(1.0,1.5/l);
                          rel+=s*aE;
                          float d=length(rel);
                          vC=vec4(gOut(gA[10].rgb*1.15+gA[9].rgb*0.12),(aE*0.50+0.08)*smoothstep(1.2,3.0,d)*smoothstep(13.0,7.0,d));
                          gl_Position=projectionMatrix*vec4(mat3(viewMatrix)*rel,1.0);
                          #include <logdepthbuf_vertex>
                        }
                        """)
                .s("fragmentShader", DEPTH_F + "varying vec4 vC;\nvoid main(){\n#include <logdepthbuf_fragment>\ngl_FragColor=vC;}").get());
        rain = WetGl.lines(rainG, rm);
        rain.setRenderOrder(6);
        Gfx.scene.add(rain);
        Mirror.skip(rain);
        initSpray();
    }

    // ================= 水花 =================
    private static final int SN = 900;
    private static final float[] sP = new float[SN * 3], sV = new float[SN * 3], sB = new float[SN * 4];
    private static Three.Attr aP, aV, aB;
    private static int next, from, count;

    private static void initSpray() {
        Three.Geometry g = Three.geometry();
        aP = Three.attr(sP, 3);
        aV = Three.attr(sV, 3);
        aB = Three.attr(sB, 4);
        for (Three.Attr a : new Three.Attr[] {aP, aV, aB}) Three.dynamic(a);
        g.setAttribute("position", aP);
        g.setAttribute("aV", aV);
        g.setAttribute("aB", aB);
        JSObject u = LookGl.uniforms(null);
        WetGl.uniform(u, "gT", clock);
        Three.Material m = Three.shader(Params.of().b("transparent", true).b("depthWrite", false).b("fog", false).b("toneMapped", false).o("uniforms", u)
                .s("vertexShader", "#define G_LITE\nattribute vec3 aV;attribute vec4 aB;uniform float gT[2];varying vec4 vC;varying vec2 vR;\n" + Look.COLOR + DEPTH_V + """
                        void main(){
                          float t=gT[0]-aB.x,a=t/max(aB.y,0.01),zb=0.0;
                          vC=vec4(0.0);vR=vec2(0.0);gl_PointSize=1.0;gl_Position=vec4(2.0,2.0,2.0,1.0);
                          if(a>=0.0&&a<1.0&&aB.w>0.0){
                            vec3 p=position+aV*((1.0-exp(-2.4*t))/2.4)+vec3(0.5*t,-0.55*t*t,0.3*t);
                            vec4 mv=viewMatrix*vec4(p,1.0);
                            float d=-mv.z,z=aB.z*(1.0+3.6*sqrt(a));zb=z;
                            vC=vec4(gOut(gA[10].rgb*1.15+gA[11].rgb*0.25+gA[9].rgb*0.20),aB.w*(1.0-a)*(1.0-a)*smoothstep(0.0,0.05,a)*smoothstep(1.0,9.0,d)*exp(-gA[20].w*d));
                            float r=fract(aB.x*91.7+aB.z*57.3)*6.283;vR=vec2(cos(r),sin(r));
                            gl_Position=projectionMatrix*mv;
                            gl_PointSize=min(z*projectionMatrix[1][1]*gT[1]/max(d,0.1),gT[1]*0.9);
                          }
                          #include <logdepthbuf_vertex>
                          #ifdef USE_LOGDEPTHBUF_EXT
                          vFragDepth=max(1.0,vFragDepth-zb*0.7); // 往鏡頭拉近一點，水霧貼到地面的地方才不會切出直線
                          #endif
                        }
                        """)
                .s("fragmentShader", DEPTH_F + """
                        varying vec4 vC;varying vec2 vR;
                        void main(){
                          #include <logdepthbuf_fragment>
                          vec2 q=gl_PointCoord-0.5;q=vec2(q.x*vR.x-q.y*vR.y,q.x*vR.y+q.y*vR.x);
                          float r=length(q)*2.0,n=0.72+0.28*sin(q.x*17.0+sin(q.y*13.0)*2.0)*sin(q.y*15.0+vR.x*4.0);
                          float a=1.0-smoothstep(0.0,1.0,r);
                          a*=vC.a*n;if(a<0.003)discard;
                          gl_FragColor=vec4(vC.rgb,a);
                        }
                        """).get());
        spray = Three.points(g, m);
        spray.setFrustumCulled(false);
        spray.setRenderOrder(4.5);
        Gfx.scene.add(spray);
        Mirror.skip(spray);
    }

    /** 換賽道、換天氣：空中的水花清掉。 */
    static void clear() {
        for (int i = 0; i < SN; i++) sB[i * 4 + 3] = 0;
        from = 0;
        count = SN;
        lx = Double.NaN;
    }

    private static void drop(double x, double y, double z, double vx, double vy, double vz, double lifeS, double size, double alpha) {
        int i = next;
        next = (next + 1) % SN;
        if (count == 0) from = i;
        count = Math.min(SN, count + 1);
        sP[i * 3] = (float) x;
        sP[i * 3 + 1] = (float) y;
        sP[i * 3 + 2] = (float) z;
        sV[i * 3] = (float) vx;
        sV[i * 3 + 1] = (float) vy;
        sV[i * 3 + 2] = (float) vz;
        sB[i * 4] = (float) (time - Math.random() * .016);
        sB[i * 4 + 1] = (float) lifeS;
        sB[i * 4 + 2] = (float) size;
        sB[i * 4 + 3] = (float) alpha;
    }

    /** 一台車這一格捲起的水花：後輪往後上方的水霧、底板後面較高的一道；車速越快越多越高。 */
    static void car(RaceSession.Car c, CarState s, double dt) {
        if (now == DRY || s.v < 9 || dt > .2 || s.inPit) return;
        Three.Vec3 q = Gfx.camera.getPosition();
        double dx = q.getX() - c.rx, dz = q.getZ() - c.rz, d2 = dx * dx + dz * dz;
        if (d2 > 170 * 170) return;
        double k = Math.min(1, (s.v - 9) / 55), wet = road <= 1 ? .55 * road : .55 + .45 * (road - 1), far = d2 > 70 * 70 ? .45 : 1;
        c.visSpray += dt * (14 + 62 * k) * wet * far * (Gfx.lv == 0 ? .35 : Gfx.lv == 1 ? .6 : 1);
        double fx = Math.sin(c.rh), fz = Math.cos(c.rh), big = far < 1 ? 1.35 : 1;
        while (c.visSpray >= 1) {
            c.visSpray -= 1;
            double r = Math.random(), sd = r < .4 ? -.8 : r < .8 ? .8 : (Math.random() - .5) * .8, mid = r < .8 ? 0 : 1;
            double back = 1.9 + mid * .5 + Math.random() * s.v * dt, out = sd * (1.1 + Math.random()) + (Math.random() - .5) * 2.4, fwd = s.v * (.46 + Math.random() * .2);
            drop(c.rx - fx * back + fz * sd, c.ry + .16 + mid * .25, c.rz - fz * back - fx * sd,
                    fx * fwd + fz * out, 1.2 + k * (3.0 + mid * 3.2) * (.5 + Math.random()), fz * fwd - fx * out,
                    .55 + .75 * k + Math.random() * .4, (.7 + .7 * k) * big, (.26 + .24 * k) * (c.me ? .8 : 1) * (road <= 1 ? .8 * Math.min(1, road * 2) : .8 + .2 * (road - 1)));
        }
    }

    /** 每格（車都更新之後、畫之前）：時間、鏡頭的速度、這一格新的水花。 */
    static void tick(double dt) {
        if (sky != null) {
            read();
            surface();
            quality();
            if (Math.abs(cloud - lit) > .006 && TrackScene.T != null) {
                lit = cloud;
                Atmos.light(TrackScene.T, Atmos.now);
                Night.stars();
            }
        }
        if (now == DRY && sky == null) return;
        time += dt;
        if (time > 3000) { // 數字太大著色器會不準
            time = 0;
            clear();
        }
        clock[0] = (float) time;
        pixels();
        Look.A[91] = (float) (now == RAIN ? time : -1);
        Three.Vec3 q = Gfx.camera.getPosition();
        if (dt > 1e-4) {
            double k = Math.min(1, dt * 12), vx = (q.getX() - lx) / dt, vy = (q.getY() - ly) / dt, vz = (q.getZ() - lz) / dt;
            boolean cut = Double.isNaN(lx) || vx * vx + vz * vz > 130 * 130; // 換鏡頭
            camV[0] += (float) (((cut ? 0 : vx) - camV[0]) * k);
            camV[1] += (float) (((cut ? 0 : vy) - camV[1]) * k);
            camV[2] += (float) (((cut ? 0 : vz) - camV[2]) * k);
            lx = q.getX();
            ly = q.getY();
            lz = q.getZ();
        }
        if (count == 0) return;
        boolean wrap = from + count > SN;
        int a = wrap ? 0 : from, n = wrap ? SN : count;
        WetGl.upload(aP, a * 3, n * 3);
        WetGl.upload(aV, a * 3, n * 3);
        WetGl.upload(aB, a * 4, n * 4);
        count = 0;
    }

    /** 水花的點依畫面現在的像素高度放大（重播拍照會換解析度多畫一張）。 */
    public static void pixels() {
        clock[1] = (float) (WetGl.height(Gfx.renderer) * .5);
    }

    // ================= 倒影 =================
    private static JSObject M;
    private static int guess;
    private static final TrackData.At P0 = new TrackData.At(), P1 = new TrackData.At();
    private static final TrackData.Pos PS = new TrackData.Pos();

    /** 主畫面畫之前（高畫質以上、路面濕的時候）：把車子、護牆、建築對著鏡頭前方的路面鏡射後畫進貼圖。 */
    static void reflect() {
        Look.A[95] = 0;
        TrackData T = TrackScene.T;
        if (now == DRY && road < .02 && (sky == null || warmed) || Gfx.lv < 2 || T == null || TrackScene.group == null) return;
        Three.Vec3 c = Gfx.camera.getPosition();
        double[] D = Gfx.viewDir();
        double l = Math.max(1e-4, Math.hypot(D[0], D[2])), x = c.getX() + D[0] / l * 12, z = c.getZ() + D[2] / l * 12;
        guess = T.nearest(x, z, guess, 12);
        if (Math.hypot(T.px[guess] - x, T.pz[guess] - z) > 30) guess = T.nearest(x, z, 0, T.n / 2);
        double s = T.trackPos(x, z, guess, PS).s;
        T.at(s - 12, 0, P0);
        T.at(s + 12, 0, P1);
        double y = T.groundY(s, 0), gr = (P1.y - P0.y) / 24, bk = T.lerpS(T.bk, s), h = Math.atan2(P1.x - P0.x, P1.z - P0.z), fx = Math.sin(h), fz = Math.cos(h);
        if (c.getY() - y > 60) return;
        T.at(s, 0, P0);
        // 法線 = 往前的坡度與橫向傾斜（橫向 +d 是 (fz, −fx)）
        double nx = -gr * fx - bk * fz, nz = -gr * fz + bk * fx;
        if (M == null) M = WetGl.init();
        if (!WetGl.pose(M, Gfx.camera, P0.x, y + .03, P0.z, nx, 1, nz, .06)) return;
        TrackScene.ground(false);
        Look.main(WetGl.camera(M));
        WetGl.render(M, Gfx.renderer, Gfx.scene, Gfx.cine ? .6 : .4, Gfx.cine ? 1280 : 800);
        Look.raw();
        TrackScene.ground(true);
        Look.A[95] = 1;
        warmed = true;
    }
}
