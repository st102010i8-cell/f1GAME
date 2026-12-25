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
 * <li>輪胎煙：96 個柔邊點的循環池（3.5 起電腦車鎖死也會冒）；起步轉速過高時兩個後輪冒煙，高畫質時重煞加大轉向或開出路面也會冒（只有玩家的車）。
 * 數量依畫質（低畫質沒有煙、中畫質一半）。</li>
 * <li>回火：引擎聲發出回火聲時，車尾亮一下 0.09 秒的橘色光（只在高畫質）。</li>
 * </ul>
 */
public final class Effects {
    private Effects() {
    }

    private static final int SM_N = 160; // 3.5：電腦車鎖死也會冒煙，池子加大
    private static final float[] smPos = new float[SM_N * 3], smCol = new float[SM_N * 4], smTint = new float[SM_N * 3];
    private static final double[] life = new double[SM_N], vx = new double[SM_N], vy = new double[SM_N], vz = new double[SM_N];
    private static int smNext = 0;
    private static double smSkip = 0, popFlash = 0;
    private static Three.Obj3D smokePts, flame;
    private static Three.Attr posAttr, colAttr;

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
        smokePts = Three.points(geo, Three.pointsMaterial(Params.of().n("size", 1.5).o("map", smokeTex).b("transparent", true).b("depthWrite", false)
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

    /** 畫質改變（低畫質沒有煙）。 */
    static void applyQuality() {
        if (smokePts != null) smokePts.setVisible(Gfx.smoke > 0);
        Weather.quality();
    }

    /** 冒一團煙（原 emitSmoke）：依畫質跳過一部分。 */
    public static void emitSmoke(double x, double y, double z) {
        emit(x, y, z, .92, .92, .92);
    }

    /** 冒一團有顏色的煙塵（4.0.0-alpha.8：砂石、草地揚起的塵土）。 */
    private static void emit(double x, double y, double z, double r0, double g0, double b0) {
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
        vx[i] = (Math.random() - .5) * 1.6;
        vy[i] = 0.9 + Math.random() * 0.8;
        vz[i] = (Math.random() - .5) * 1.6;
        smPos[i * 3] = (float) x;
        smPos[i * 3 + 1] = (float) y;
        smPos[i * 3 + 2] = (float) z;
    }

    /** 剛從草地、砂石回到柏油的車，後輪甩出一點塵土（4.0.0-alpha.12）。 */
    static void dirt(com.grid2026.race.RaceSession.Car c, double fx, double fz) {
        double sd = Math.random() < .5 ? -.8 : .8;
        emit(c.rx - fx * 2 + fz * sd, c.ry + .15, c.rz - fz * 2 - fx * sd, .50, .43, .31);
    }

    /**
     * 玩家的車跑完一個物理步之後（原 physics.js 裡的兩處 emitSmoke）：
     * 起步空轉時兩個後輪冒煙；高畫質、車速 &gt; 22 m/s、重煞加大轉向或開出路面時冒一團。
     */
    public static void afterStep(CarState c, TrackData T, boolean live) {
        double fx = Math.sin(c.h), fz = Math.cos(c.h);
        if (c.lSpin > 0) {
            for (double sd : new double[]{-0.8, 0.8}) emitSmoke(c.x - fx * 1.75 + fz * sd, c.y + 0.25, c.z - fz * 1.75 - fx * sd);
        }
        if (live && Gfx.lv >= 2 && c.v > 22) {
            double ad = Math.abs(c.d), hwc = T.hwAt(c.s);
            double paved = hwc + (c.d > 0 ? T.apl[c.idx] : T.apr[c.idx]);
            if (ad > paved + .4) { // 柏油緩衝區外面：砂石或草地，後輪揚起塵土
                for (double sd : new double[]{-0.8, 0.8}) emit(c.x - fx * 2.1 + fz * sd, c.y + 0.2, c.z - fz * 2.1 - fx * sd, .62, .54, .40);
            } else if ((c.uBrk > 0.9 && Math.abs(c.steer) > 0.45) || ad > hwc + 1.4)
                emitSmoke(c.x - fx * 1.75 + fz * (Math.random() < .5 ? -0.8 : 0.8), c.y + 0.2, c.z - fz * 1.75);
        }
    }

    // ================= 火花（4.0.0-alpha.8） =================
    /** 底板的鈦塊磨到地面的火花：每顆畫三個點（沿速度方向拖尾），落地彈一次。 */
    private static final int SP_N = 120;
    private static final float[] spPos = new float[SP_N * 4 * 3], spCol = new float[SP_N * 4 * 4];
    private static final double[] spL = new double[SP_N], spX = new double[SP_N], spY = new double[SP_N], spZ = new double[SP_N], spVx = new double[SP_N], spVy = new double[SP_N], spVz = new double[SP_N], spG = new double[SP_N];
    private static int spNext;
    private static boolean spLive;
    private static Three.Obj3D sparkPts;
    private static Three.Attr spPosA, spColA;

    private static void initSparks() {
        for (int i = 0; i < SP_N * 4; i++) spPos[i * 3 + 1] = -999;
        int[] ix = new int[SP_N * 6];
        int[] quad = {0, 1, 2, 1, 3, 2};
        for (int i = 0; i < ix.length; i++) ix[i] = i / 6 * 4 + quad[i % 6];
        Three.Geometry g = Three.geometry();
        spPosA = Three.attr(spPos, 3);
        spColA = Three.attr(spCol, 4);
        g.setAttribute("position", spPosA);
        g.setAttribute("color", spColA);
        Three.index(g, ix, ix.length);
        // 每顆一條細長的面：頭亮、尾巴淡掉。用圓點排成一串的話，離鏡頭近時會看成一顆一顆的珠子
        sparkPts = Three.mesh(g, Look.glow(Three.basic(Params.of().b("transparent", true).b("depthWrite", false).b("vertexColors", true).i("side", Three.DOUBLE_SIDE).b("fog", false).get())));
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
        Three.Vec3 eye = Gfx.camera.getPosition();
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
            // 寬度方向和速度、視線都垂直；遠的加寬，才不會細到閃爍
            double ex = spX[i] - eye.getX(), ey = spY[i] - eye.getY(), ez = spZ[i] - eye.getZ();
            double wx = spVy[i] * ez - spVz[i] * ey, wy = spVz[i] * ex - spVx[i] * ez, wz = spVx[i] * ey - spVy[i] * ex;
            double w = Math.max(.012, Math.sqrt(ex * ex + ey * ey + ez * ez) * .0014) / Math.max(1e-6, Math.sqrt(wx * wx + wy * wy + wz * wz));
            for (int t = 0; t < 4; t++) {
                int o = (i * 4 + t) * 3, k = (i * 4 + t) * 4;
                boolean tail = t > 1;
                double b = tail ? .016 : 0, q = (t & 1) == 0 ? w : -w;
                spPos[o] = (float) (spX[i] - spVx[i] * b + wx * q);
                spPos[o + 1] = on ? (float) (spY[i] - spVy[i] * b + wy * q) : -999;
                spPos[o + 2] = (float) (spZ[i] - spVz[i] * b + wz * q);
                spCol[k] = 1;
                spCol[k + 1] = (float) (tail ? .3 : .3 + .45 * a);
                spCol[k + 2] = (float) (tail ? .02 : .02 + .22 * a * a);
                spCol[k + 3] = on && !tail ? (float) a : 0;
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
            life[i] -= dt * 0.9;
            smPos[i * 3] += (float) (vx[i] * dt);
            smPos[i * 3 + 1] += (float) (vy[i] * dt);
            smPos[i * 3 + 2] += (float) (vz[i] * dt);
            double a = Math.max(0, life[i]);
            for (int q = 0; q < 3; q++) smCol[i * 4 + q] = smTint[i * 3 + q];
            smCol[i * 4 + 3] = (float) (a * 0.38);
            if (life[i] <= 0) smPos[i * 3 + 1] = -999;
        }
        if (any) {
            posAttr.setNeedsUpdate(true);
            colAttr.setNeedsUpdate(true);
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
