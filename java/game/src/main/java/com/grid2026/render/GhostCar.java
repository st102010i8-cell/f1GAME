package com.grid2026.render;

import com.grid2026.bridge.MirrorGl;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarCore;
import com.grid2026.car.CarState;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;

/**
 * 計時賽的幽靈車（3.6）：半透明的藍白色車。整台車合成一個網格，畫兩次——先只寫深度（往後推一點點），再畫顏色，
 * 所以看不到裡面的零件，只多 2 次繪製。沒有碰撞、影子、輪胎煙、聲音，也不出現在後照鏡裡；
 * 位置由 {@link com.grid2026.race.Ghost} 依圈內時間給，高度與俯仰用自己的一份狀態算，不碰玩家的車。
 */
public final class GhostCar {
    private GhostCar() {
    }

    /** 合成好的車身（每場共用，不重做）。 */
    private static Three.Geometry geo;
    private static Three.Obj3D group;
    private static Three.Material matC, matD;
    private static CarState st;
    private static CarCore core;
    private static double fade;
    /** 現在的顏色是朋友的（粉紅色）還是自己的（藍白色）。 */
    private static boolean friend;
    private static final double[] P = new double[3];

    /** 設定的透明度（15–80%，預設 45%）。 */
    public static double opacity() {
        double v = Settings.an("ghostOp");
        return (v >= 15 && v <= 80 ? v : 45) / 100;
    }

    public static boolean enabled() {
        return !com.grid2026.bridge.Js.isFalse(Settings.assist(), "ghost");
    }

    /** 計時賽開始時（黑幕後面）：放進場景，先不顯示。還沒有幽靈車也先準備好，第一圈跑完存下來時才不會卡一下。 */
    public static void prepare(RaceSession S) {
        dispose();
        if (S == null || !S.ghostMode() || !enabled()) return;
        friend = S.chase() != null && S.chase().friend;
        geo = CarModel.shadowGeo(false);
        matD = Three.basic(Params.of().b("transparent", true).b("colorWrite", false).b("depthWrite", true).b("fog", false).b("polygonOffset", true).n("polygonOffsetFactor", 1).n("polygonOffsetUnits", 4).get());
        matC = Three.lambert(Params.of().hex("color", friend ? 0xf060b8 : 0x4a90e0).hex("emissive", friend ? 0xb8207c : 0x1c5fc8).b("transparent", true).n("opacity", 0).b("depthWrite", false).b("fog", false).get());
        group = Three.group();
        Three.Mesh d = Three.mesh(geo, matD), c = Three.mesh(geo, matC);
        d.setRenderOrder(5);
        c.setRenderOrder(6);
        group.add(d);
        group.add(c);
        MirrorGl.layerOnly(group, MirrorGl.SKIP_LAYER);
        group.setVisible(false);
        Gfx.scene.add(group);
        st = new CarState();
        core = new CarCore(S.T);
        fade = 0;
    }

    /** 編譯材質時先顯示（shader 在黑幕後面編好）。 */
    public static void compile(boolean on) {
        if (group != null) group.setVisible(on);
    }

    public static void dispose() {
        if (group == null) return;
        Gfx.scene.remove(group);
        matC.dispose();
        matD.dispose();
        group = null;
        st = null;
        core = null;
    }

    /** 正在追朋友的車（小地圖的顏色用）。 */
    public static boolean friend() {
        return friend;
    }

    public static boolean visible() {
        return group != null && group.isVisible();
    }

    /** 幽靈車現在的位置（小地圖用）；沒有顯示時 null。 */
    public static double[] pos() {
        return visible() ? P : null;
    }

    /** 每格（鏡頭與車的位置更新之後）：alpha = 畫面在最後兩個物理步之間的位置。 */
    public static void tick(RaceSession S, double alpha, double dt) {
        com.grid2026.race.Ghost g = S == null ? null : S.chase();
        if (group == null) {
            if (S != null && S.ghostMode() && enabled() && g != null) prepare(S); // 比賽中才打開設定
            if (group == null) return;
        } else if (g != null && g.friend != friend) prepare(S); // 換了要追的人：換顏色
        double t = S.ghostTime(alpha);
        boolean run = enabled() && g != null && t >= 0 && t <= g.lap;
        fade += ((run ? 1 : 0) - fade) * Math.min(1, dt * 6);
        if (!run && fade < 0.03 || g == null || Double.isNaN(t)) {
            fade = run ? fade : 0;
            group.setVisible(false);
            return;
        }
        g.at(t, P);
        boolean fresh = !group.isVisible();
        double dx = P[0] - st.x, dz = P[1] - st.z;
        st.x = P[0];
        st.z = P[1];
        st.h = P[2];
        if (fresh || dx * dx + dz * dz > 400) st.idx = S.T.nearest(P[0], P[1], S.player.st.idx, S.T.n); // 剛出現或跳動：整條找一次
        core.locate(st);
        core.rideHeight(st, fresh ? 0 : dt);
        group.getPosition().set(st.x, st.y, st.z);
        group.getRotation().set(Double.isNaN(st.pitch) ? 0 : st.pitch, st.h, Double.isNaN(st.roll) ? 0 : st.roll, "YXZ");
        // 離玩家的車或鏡頭很近時更透明，不擋視線
        RaceSession.Car p = S.player;
        Three.Vec3 c = Gfx.camera.getPosition();
        double d1 = Math.hypot(st.x - p.rx, st.z - p.rz), d2 = Math.hypot(st.x - c.getX(), st.z - c.getZ()), k = Math.max(0, Math.min(1, (Math.min(d1, d2) - 3) / 13));
        k = k * k * (3 - 2 * k);
        double o = opacity() * fade * (0.16 + 0.84 * k);
        matC.setOpacity(o);
        group.setVisible(o > 0.01);
    }
}
