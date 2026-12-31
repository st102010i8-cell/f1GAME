package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackData;

import java.util.List;

/**
 * 鏡頭與車的畫面位置（原 js/camera.js）。
 *
 * <ul>
 *   <li>追尾視角：鏡頭以時間為基準的指數延遲（1 − e^(−k·dt)）轉到車後，不是每格固定比例，所以 30、45、60 FPS 動起來一樣；
 *       鏡頭不會穿過護欄，也不會穿過維修道牆跑到另一邊（在賽道座標裡拉回來）。</li>
 *   <li>駕駛艙視角：眼睛在駕駛的位置、方向盤後面，跟著車一起傾斜（傾斜彎道上防護環留在畫面同一處）；
 *       車身換成駕駛艙版（後照鏡與防護環在看得到、不擋路的位置）。</li>
 *   <li>車頂視角：在進氣口上方。</li>
 *   <li>每台車畫在最後兩個物理狀態之間（physAlpha）：位置、高度、方向、俯仰、側傾；一下跳超過 15 m（重置、發車格）時直接畫新位置。</li>
 * </ul>
 */
public final class CameraRig {
    private CameraRig() {
    }

    /** 視角名稱（切換時的提示）。 */
    public static final String[] CAM_NAME = {"追尾視角", "第一人稱 · 駕駛艙", "車頂視角"};
    /** 駕駛艙：眼睛、注視點、方向盤（駕駛艙視角、直拿的駕駛艙視角、平常）的位置。直拿時畫面窄，方向盤放遠一點才看得到握把與手。 */
    static final double[] CP_EYE = {0, 0.875, 0.28}, CP_AHEAD = {0, 0.8, 30}, CP_SW = {0, 0.722, 0.620}, CP_SWP = {0, 0.706, 0.720}, CP_SW0 = {0, 0.755, 0.64};

    private static RaceSession.Car chaseCar;
    private static double chaseYaw, chaseY;
    private static final TrackData.Pos cq = new TrackData.Pos();
    private static final TrackData.At cp = new TrackData.At();
    private static double camX, camY, camZ;

    /** 兩個角度的差（-π..π，原 angDiff）。 */
    public static double angDiff(double a, double b) {
        double d = (a - b) % (2 * Math.PI);
        if (d > Math.PI) d -= 2 * Math.PI;
        if (d < -Math.PI) d += 2 * Math.PI;
        return d;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    /** 換賽道或新比賽時忘掉追尾鏡頭的狀態。 */
    public static void resetChase() {
        camLag = camKerb = 0;
        chaseCar = null;
    }

    // ================= 駕駛艙 =================
    /** 駕駛艙視角開關：車身換成駕駛艙版（見 {@link CarModel#setCockpit}），頭盔藏起來，方向盤移到眼前。 */
    public static void cockpitView(CarModel m, boolean on) {
        if (m.cpOn != on) m.setCockpit(on);
        else if (!on) return;
        double[] p = !on ? CP_SW0 : Gfx.aspect() < 0.8 ? CP_SWP : CP_SW; // 直拿時轉方向也要跟著換
        m.swT.getPosition().set(p[0], p[1], p[2]);
    }

    // ================= 鏡頭 =================
    /** 追尾鏡頭不穿過護欄、也不穿過維修道牆（原 chaseClamp）。 */
    private static void chaseClamp(TrackData T, CarState p) {
        TrackData.Pos q = T.trackPos(camX, camZ, p.idx, cq);
        int j = (q.i + 1) % T.n;
        double d = q.d;
        double wl = lerp(T.wl[q.i], T.wl[j], q.t) + 0.1, wr = lerp(T.wr[q.i], T.wr[j], q.t) + 0.1;
        d = clamp(d, -wr, wl);
        if (T.hasPit) {
            double rr = T.pitRel(q.s);
            if (rr > T.pitT - 2 && rr < T.pitLen - T.pitT + 2) {
                double dd = d * T.pitSide;
                boolean inLane = p.pside == 1;
                if (inLane && dd < T.pitPW + 0.45) d = (T.pitPW + 0.45) * T.pitSide;
                else if (!inLane && dd > T.pitPW - 0.45) d = (T.pitPW - 0.45) * T.pitSide;
            }
        }
        if (d != q.d) {
            T.at(q.s, d, cp);
            camX = cp.x;
            camZ = cp.z;
        }
    }

    /** 向後看（3.3，每格由主迴圈設定）：鏡頭立刻轉向後方，放開立刻轉回來，沒有轉動動畫。 */
    public static boolean lookBack;

    /**
     * 向後看的鏡頭（3.3）：
     * 追尾視角在車頭前上方往後看（看得到自己的車和後面的車，一樣不穿過護欄）；
     * 駕駛艙視角從駕駛頭部的位置往後看（稍微抬高到進氣口上緣，不會看到車殼內側）；
     * 車頂視角同一個位置轉向後方。回到前方時追尾鏡頭直接對準車的方向（不會甩過去）。
     */
    private static void backView(TrackData T, RaceSession.Car p, int camMode) {
        Three.Camera camera = Gfx.camera;
        chaseCar = null; // 放開時追尾鏡頭從車的方向重新開始
        if (camMode == 0) {
            double sp = Math.sin(p.rpitch), fx = Math.sin(p.rh), fz = Math.cos(p.rh), ahead = 6.2;
            camX = p.rx + fx * ahead;
            camY = p.ry + 1.95 - sp * ahead;
            camZ = p.rz + fz * ahead;
            chaseClamp(T, p.st);
            camera.getPosition().set(camX, camY, camZ);
            camera.getUp().set(0, 1, 0);
            camera.lookAt(p.rx - fx * 9, p.ry + 0.75 + sp * 9, p.rz - fz * 9);
            camera.setFov(62);
            camera.setNear(0.3);
        } else {
            Three.Obj3D g = p.model.group;
            g.updateMatrixWorld(true);
            boolean cp = camMode == 1;
            if (cp) camera.getPosition().set(CP_EYE[0], 1.24, CP_EYE[2]).applyMatrix4(g.getMatrixWorld());
            else camera.getPosition().set(0, 1.17, -0.32).applyMatrix4(g.getMatrixWorld());
            Three.Vec3 look = Three.vec3(0, cp ? 0.95 : 0.95, -30).applyMatrix4(g.getMatrixWorld());
            if (cp) camera.getUp().set(0, 1, 0).applyQuaternion(g.getQuaternion());
            else camera.getUp().set(0, 1, 0);
            camera.lookAt(look);
            camera.setFov(cp ? 70 : 70);
            camera.setNear(cp ? 0.12 : 0.2);
        }
        camera.updateProjectionMatrix();
    }

    /** 鏡頭跟著玩家的車（原 updateCamera）。 */
    /** 測試用（3.4）：截發車格全景時固定的攝影機（位置 x,y,z、看向 x,y,z），null = 照常。 */
    public static double[] testCam;

    public static void update(TrackData T, RaceSession.Car p, int camMode, double dt) {
        double blur = camFx() ? p.st.v : 0; // 地面的動態模糊（高畫質以上）跟「鏡頭速度感」一起開關
        Look.motion(Math.sin(p.rh) * blur, Math.cos(p.rh) * blur);
        if (testCam != null) {
            Three.Camera c = Gfx.camera;
            c.getPosition().set(testCam[0], testCam[1], testCam[2]);
            c.getUp().set(0, 1, 0);
            c.lookAt(testCam[3], testCam[4], testCam[5]);
            c.setFov(50);
            c.updateProjectionMatrix();
            return;
        }
        if (lookBack) {
            backView(T, p, camMode);
            return;
        }
        Three.Camera camera = Gfx.camera;
        double sp = Math.sin(p.rpitch);
        if (camMode == 0) {
            double back = 7, upT = p.ry + 2.25 + sp * back;
            if (chaseCar != p || Math.abs(angDiff(p.rh, chaseYaw)) > 1.2) {
                chaseCar = p;
                chaseYaw = p.rh;
                chaseY = upT;
            } else {
                chaseYaw += angDiff(p.rh, chaseYaw) * (1 - Math.exp(-dt * 10));
                chaseY += -sp * p.st.v * dt; // 上下坡時跟著路面一起升降，不會在上坡沉到車尾後面
                chaseY += (upT - chaseY) * (1 - Math.exp(-dt * 12));
            }
            double fx = Math.sin(chaseYaw), fz = Math.cos(chaseYaw), fov = 62, sx = 0, sy = 0;
            if (camFx() && !poseHold) {
                double v = Math.abs(p.st.v), k = clamp((v - 25) / 65, 0, 1), kl = 1 - Math.exp(-dt * 3.5);
                camLag += (clamp(p.visA * .022, -.75, .45) - camLag) * kl;
                camKerb += ((v > 8 && T.onKerb(p.st.s, p.st.d) ? 1 : 0) - camKerb) * (1 - Math.exp(-dt * 12));
                camT += dt;
                fov += 11 * k * k * (3 - 2 * k);
                back += camLag;
                double a = .010 * k * k + .022 * camKerb;
                sx = a * (Math.sin(camT * 47) + .6 * Math.sin(camT * 71 + 1.3));
                sy = a * (Math.sin(camT * 59 + .7) + .6 * Math.sin(camT * 83));
            }
            camX = p.rx - fx * back + fz * sx;
            camY = chaseY + sy;
            camZ = p.rz - fz * back - fx * sx;
            chaseClamp(T, p.st);
            camera.getPosition().set(camX, camY, camZ);
            camera.getUp().set(0, 1, 0);
            camera.lookAt(p.rx + fx * 6 + fz * sx * .5, p.ry + 0.85 - sp * 6 + sy * .5, p.rz + fz * 6 - fx * sx * .5);
            camera.setFov(fov);
            camera.setNear(0.3);
        } else if (camMode == 1) {
            chaseCar = null;
            Three.Obj3D g = p.model.group;
            g.updateMatrixWorld(true);
            camera.getPosition().set(CP_EYE[0], CP_EYE[1], CP_EYE[2]).applyMatrix4(g.getMatrixWorld());
            Three.Vec3 look = Three.vec3(CP_AHEAD[0], CP_AHEAD[1], CP_AHEAD[2]).applyMatrix4(g.getMatrixWorld());
            camera.getUp().set(0, 1, 0).applyQuaternion(g.getQuaternion());
            camera.lookAt(look);
            camera.setFov(76);
            camera.setNear(0.05);
        } else {
            chaseCar = null;
            Three.Obj3D g = p.model.group;
            g.updateMatrixWorld(true);
            camera.getPosition().set(0, 1.17, -0.32).applyMatrix4(g.getMatrixWorld());
            Three.Vec3 look = Three.vec3(0, 0.95, 30).applyMatrix4(g.getMatrixWorld());
            camera.getUp().set(0, 1, 0);
            camera.lookAt(look);
            camera.setFov(70);
            camera.setNear(0.2);
        }
        camera.updateProjectionMatrix();
    }

    /** 每台車畫在最後兩個物理狀態之間（原 syncModels）。 */
    /** 3.5：電腦車的畫面提示（鎖死、甩尾、被撞）從這裡讀；路緣石的位置用賽道資料判斷。開賽時設定。 */
    public static com.grid2026.ai.World fxWorld;
    public static TrackData fxTrack;

    /**
     * 3.5：電腦車的車身動態（只在畫面上，不影響車的位置與比賽結果）：
     * 煞車時車頭下沉、加速時車尾下沉、過彎往外側傾（彈簧阻尼地跟上），壓路緣石時輕微震動，被撞後晃一下，
     * 鎖死時前輪冒煙（沿用 {@link Effects}）。傳回整台車的偏航偏移（出彎甩尾、被撞晃動）。
     */
    /** 測試用（3.5）：畫面停住時保持車身姿態（截煞車點頭、過彎側傾的圖）。 */
    public static boolean poseHold;

    /** 4.0.0-alpha.8：追尾鏡頭的速度感（視野隨車速變寬、煞車時靠近、高速與路緣的細微震動）；設定可關。 */
    private static boolean camFx() {
        return !com.grid2026.bridge.Js.isFalse(com.grid2026.save.Settings.assist(), "camFx");
    }

    /** 重播（4.0.0-alpha.17）：錄下來的鎖死秒數與甩尾角度（每台車兩個），null = 不是重播。 */
    public static double[] tape;
    /** 重播的望遠鏡頭：細節等級的距離平方乘上這個（1 = 一般視野）。 */
    public static double lodZoom = 1;

    private static double camT, camLag, camKerb;

    private static double body(RaceSession.Car c, CarState s, int k, double dt) {
        Three.Obj3D sp = c.model.sprung;
        if (sp == null || poseHold) return 0;
        double v = Double.isNaN(s.v) ? 0 : s.v;
        if (Double.isNaN(c.visV) || dt <= 1e-4) c.visV = v;
        double a = dt > 1e-4 ? clamp((v - c.visV) / dt, -60, 25) : 0;
        c.visV = v;
        double ka = Math.min(1, dt * 6);
        c.visA += (a - c.visA) * ka;
        double lat = v * (Double.isNaN(s.yaw) ? 0 : clamp(s.yaw, -2, 2));
        c.visLat += (lat - c.visLat) * ka;
        double pT = clamp(-c.visA * 0.00095, -0.014, 0.028), rT = clamp(c.visLat * 0.0008, -0.032, 0.032); // 3.5.1：yaw 是真的偏航角速度，側向加速度 40 m/s² 左右才到 1.8 度
        double kb = Math.min(1, dt * 9);
        c.visPitch += (pT - c.visPitch) * kb;
        c.visRoll += (rT - c.visRoll) * kb;
        double vib = 0, vr = 0;
        TrackData T = fxTrack;
        if (T != null && v > 8) {
            if (T.onKerb(s.s, s.d)) { // 4.0.0-alpha.6：跟畫出來的路緣石同一份資料
                vib = (Math.random() - 0.5) * 0.012;
                vr = (Math.random() - 0.5) * 0.008;
            }
        }
        com.grid2026.ai.World W = c.me || tape != null ? null : fxWorld; // 玩家的車沒有電腦車的鎖死、甩尾、被撞提示
        double hit = W != null ? W.fx(k, 2) : 0, slide = W != null ? W.fx(k, 1) : 0, lock = W != null ? W.fx(k, 0) : 0;
        if (tape != null) {
            hit = 0;
            lock = tape[k * 2];
            slide = tape[k * 2 + 1];
        }
        c.visT += dt;
        double wob = hit > 0 ? Math.sin(c.visT * 26) * 0.05 * Math.min(1, hit) : 0;
        sp.getRotation().set(c.visPitch, wob * 0.3, c.visRoll + vr, "YXZ");
        sp.getPosition().setY(vib);
        if (lock > 0 && v > 10) { // 鎖死：前輪冒煙
            c.visSmoke += dt * 30;
            double fx = Math.sin(c.rh), fz = Math.cos(c.rh);
            while (c.visSmoke >= 1) {
                c.visSmoke -= 1;
                double sd = Math.random() < 0.5 ? -0.8 : 0.8;
                Effects.emitSmoke(c.rx + fx * 1.75 + fz * sd, c.ry + 0.25, c.rz + fz * 1.75 - fx * sd);
            }
        }
        return slide + wob;
    }

    public static void syncModels(List<RaceSession.Car> cars, double alpha, int camMode, double dt) {
        Three.Vec3 cpos = Gfx.camera.getPosition();
        double camx = cpos.getX(), camz = cpos.getZ();
        CarModel.envSky();
        int ci = -1;
        for (RaceSession.Car c : cars) {
            ci++;
            CarState s = c.st;
            if (s == null) continue;
            Three.Obj3D g = c.model.group;
            boolean ok = c.hasPrev && Math.abs(s.x - c.px) + Math.abs(s.z - c.pz) < 15;
            double t = ok ? alpha : 1;
            double pitch = Double.isNaN(s.pitch) ? 0 : s.pitch, roll = Double.isNaN(s.roll) ? 0 : s.roll;
            c.rx = ok ? lerp(c.px, s.x, t) : s.x;
            c.ry = ok ? lerp(c.py, s.y, t) : s.y;
            c.rz = ok ? lerp(c.pz, s.z, t) : s.z;
            c.rh = ok ? c.ph + angDiff(s.h, c.ph) * t : s.h;
            c.rpitch = ok ? lerp(c.ppitch, pitch, t) : pitch;
            c.rroll = ok ? lerp(c.proll, roll, t) : roll;
            if (!c.me && ok && fxWorld != null) { // 3.5.1：被撞開的位移在約 0.1 秒內滑過去
                c.rx -= lerp(c.pshX, fxWorld.fx(ci, 3), t);
                c.rz -= lerp(c.pshZ, fxWorld.fx(ci, 4), t);
            }
            g.getPosition().set(c.rx, c.ry, c.rz);
            // 4.0.0-alpha.8：玩家的車也有車身姿態（煞車點頭、過彎側傾、壓路緣震動）；駕駛艙與車頂視角的鏡頭跟著車，維持原本的穩定畫面
            double slide = 0;
            if (!c.me || camMode == 0) slide = body(c, s, ci, dt);
            else if (c.model.sprung != null) {
                c.visV = Double.NaN;
                c.visA = c.visLat = c.visPitch = c.visRoll = 0;
                c.model.sprung.getRotation().set(0, 0, 0, "YXZ");
                c.model.sprung.getPosition().setY(0);
            }
            g.getRotation().set(c.rpitch, c.rh + slide, c.rroll, "YXZ");
            if (!poseHold) {
                c.model.head.getRotation().setZ(c.visRoll * 1.3); // 頭往彎外側傾
                c.visB += dt;
                double dec = c.me && camMode != 0 ? (s.uBrk > .1 ? 25 * s.uBrk : 0) : -c.visA;
                double lt = c.visB + ci * .37; // 每台車的閃爍錯開
                boolean clip = s.uThr > .9 && s.v > 76.4 && !s.otActive; // 高速全油門時一邊充電（條件同 CarCore）
                boolean rain = Weather.now == Weather.RAIN, lit = CarModel.rearLight(s.v, s.ersP, clip, s.inPit, rain, lt);
                c.model.lightOn(lit);
                c.model.rainGlow(rain && lit, Math.hypot(c.rx - camx, c.rz - camz), c.me);
                c.model.sideLight(s.v < 5.5 && !s.inPit && lt * 1.6 % 1 < .5);
                c.model.wheelTick(dec, Math.abs(s.v), dt);
                if (dt > 1e-4) {
                    Effects.carSparks(c, s, fxTrack, dt);
                    boolean ai = !c.me && fxWorld != null;
                    if (tape == null) TyreMarks.car(c, s, fxTrack, ai ? fxWorld.fx(ci, 0) : 0, ai ? fxWorld.fx(ci, 1) : 0, dt);
                    Weather.car(c, s, dt);
                }
            }
            if (c.me) cockpitView(c.model, camMode == 1);
            else {
                if (c.model.swT.isVisible()) c.model.swT.setVisible(false); // 別人的方向盤看不到
                double dx = c.rx - camx, dz = c.rz - camz;
                double d2 = (dx * dx + dz * dz) * lodZoom;
                // 三級細節：16 m（高畫質的近處最細，10 m）、55 m；換回較細的一級要再近一點，不會在邊界上來回跳
                double nr = Gfx.lv == 2 ? 10 : 16;
                int far = d2 > (c.lodFar >= 2 ? 52 * 52 : 55 * 55) ? 2 : d2 > (c.lodFar >= 1 ? (nr - 1.5) * (nr - 1.5) : nr * nr) ? 1 : 0;
                if (far != c.lodFar) {
                    c.lodFar = far;
                    c.model.setLevel(far);
                }
            }
            c.model.setTyre(com.grid2026.tyre.Tyres.shown(s.tyComp));
            c.model.setAero(s.aero);
            c.wheelRot += s.v * dt / 0.36;
            for (Three.Obj3D w : c.model.wheels) w.getRotation().setX(c.wheelRot);
            // 電腦車：前輪角度跟實際的轉向一致（偏航角速度換算），甩尾時反打
            double sa = c.me ? s.steer * 0.34 / (1 + Math.abs(s.v) / 24) : clamp(s.yaw * Phy.WB / Math.max(s.v, 5) - slide * 2.2, -0.34, 0.34);
            for (Three.Obj3D st : c.model.steer) st.getRotation().setY(sa);
            c.model.sw.getRotation().setZ(-sa * 4.2);
            c.model.steerHands(s, dt);
        }
        PitCrew.tick(cars, fxTrack, dt);
    }
}
