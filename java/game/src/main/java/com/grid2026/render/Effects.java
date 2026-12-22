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

    private static final int SM_N = 96; // 3.5：電腦車鎖死也會冒煙，池子加大
    private static final float[] smPos = new float[SM_N * 3], smCol = new float[SM_N * 4];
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
        applyQuality();
    }

    /** 畫質改變（低畫質沒有煙）。 */
    static void applyQuality() {
        if (smokePts != null) smokePts.setVisible(Gfx.smoke > 0);
    }

    /** 冒一團煙（原 emitSmoke）：依畫質跳過一部分。 */
    public static void emitSmoke(double x, double y, double z) {
        double r = Gfx.smoke;
        if (r <= 0) return;
        smSkip += r;
        if (smSkip < 1) return;
        smSkip -= 1;
        int i = smNext;
        smNext = (smNext + 1) % SM_N;
        life[i] = 1;
        vx[i] = (Math.random() - .5) * 1.6;
        vy[i] = 0.9 + Math.random() * 0.8;
        vz[i] = (Math.random() - .5) * 1.6;
        smPos[i * 3] = (float) x;
        smPos[i * 3 + 1] = (float) y;
        smPos[i * 3 + 2] = (float) z;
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
            if ((c.uBrk > 0.9 && Math.abs(c.steer) > 0.45) || ad > hwc + 1.4)
                emitSmoke(c.x - fx * 1.75 + fz * (Math.random() < .5 ? -0.8 : 0.8), c.y + 0.2, c.z - fz * 1.75);
        }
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
            smCol[i * 4] = smCol[i * 4 + 1] = smCol[i * 4 + 2] = 0.92f;
            smCol[i * 4 + 3] = (float) (a * 0.38);
            if (life[i] <= 0) smPos[i * 3 + 1] = -999;
        }
        if (any) {
            posAttr.setNeedsUpdate(true);
            colAttr.setNeedsUpdate(true);
        }
        if (popFlash > 0) popFlash -= dt;
        boolean on = popFlash > 0 && Gfx.lv >= 2 && racing && hasCar;
        flame.setVisible(on);
        if (on) flame.getPosition().set(rx - Math.sin(rh) * 2.75, ry + 0.42, rz - Math.cos(rh) * 2.75);
    }
}
