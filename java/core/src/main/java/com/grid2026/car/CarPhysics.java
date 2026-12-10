package com.grid2026.car;

import com.grid2026.track.Track;
import com.grid2026.track.TrackPos;
import com.grid2026.util.MathUtil;

/**
 * 簡化版車輛物理：每次呼叫前進一個固定時間步長（1/120 秒）。
 *
 * <p>公式與常數照原版 js/physics.js 的 updatePlayer()，第 1 階段保留的部分：</p>
 * <ul>
 *   <li>方向盤：依車速改變反應速度與最大轉速，放開按鍵時自動回正（鍵盤／觸控按鈕路徑）。</li>
 *   <li>動力：自排（全油門 11650 rpm 升檔）、引擎 400 kW × 轉速出力曲線、ERS 220 kW（「快」模式），受循跡力上限限制。</li>
 *   <li>阻力：空氣阻力 ½ρC<sub>d</sub>Av²、滾動阻力、收油時的引擎煞車、坡度。</li>
 *   <li>煞車：mu × 1.05 × 正向力；停住後按住煞車會倒車（最多 5 m/s）。</li>
 *   <li>轉向：運動學偏航率 v·tan(δ)/軸距，受抓地圓限制，超過時側滑並增加摩擦損失。</li>
 *   <li>下壓力讓高速過彎抓地更大；出界（離路邊 1.4 m 以上）抓地降為 75%。</li>
 *   <li>護牆：車身中心離中心線不可超過「護牆距離 - 1.2 m」，撞到時推回、依撞擊角度減速並把車頭轉向沿牆方向。</li>
 *   <li>車身高度、俯仰、側傾由四個車輪接地點的路面高度決定。</li>
 * </ul>
 * <p>第 1 階段刻意省略（之後階段補上）：手排、直道模式、OT、電池電量、輪胎溫度與磨耗、起步離合器、維修區、車隊性能差異。</p>
 */
public final class CarPhysics {
    private final Track track;
    private final TrackPos tq = new TrackPos();
    private final TrackPos tmp = new TrackPos();
    /** 齒比（標準）。 */
    private static final float RATIO = 1f;

    public CarPhysics(Track track) {
        this.track = track;
    }

    /** 把車放到賽道座標 (s, d)，車頭朝行車方向，靜止。 */
    public void place(Car c, float s, float d) {
        track.at(s, d, tmp);
        c.x = tmp.x;
        c.z = tmp.z;
        c.h = tmp.h;
        c.v = 0;
        c.yaw = 0;
        c.steer = 0;
        c.gear = 1;
        c.wallT = -1;
        c.idx = tmp.i;
        locate(c);
        rideHeight(c, 0);
        c.teleported = true;
        c.savePrev();
    }

    /** 重置：放回目前位置最近的賽道中心。 */
    public void resetToTrack(Car c) {
        c.idx = track.nearestAll(c.x, c.z);
        locate(c);
        place(c, c.s, 0);
    }

    private TrackPos locate(Car c) {
        track.trackPos(c.x, c.z, c.idx, tq);
        c.idx = tq.i;
        c.s = tq.s;
        c.d = tq.d;
        return tq;
    }

    private void shiftDown(Car c) {
        if (c.gear <= 1) return;
        float vk = Math.abs(c.v) * 3.6f;
        if (Phy.rpmFor(vk, c.gear - 1, RATIO) > Phy.REV + 80) return; // 降檔保護
        c.gear--;
        c.shiftCut = 0.04f;
    }

    private void shiftUp(Car c) {
        if (c.gear < 8) {
            c.gear++;
            c.shiftCut = 0.05f;
        }
    }

    /**
     * 前進一個物理步。
     *
     * @param c    車
     * @param in   駕駛輸入
     * @param dt   固定步長（秒）
     * @param simT 模擬時間（秒），撞牆計時用
     */
    public void step(Car c, CarControls in, float dt, float simT) {
        c.savePrev();
        c.teleported = false;
        float thr = MathUtil.clamp(in.throttle, 0, 1), brk = MathUtil.clamp(in.brake, 0, 1);

        // 方向盤：車速越快反應越慢、越穩；放開時自動回正（高速回正更強）
        {
            float hs = MathUtil.clamp((Math.abs(c.v) * 3.6f - 80) / 220, 0, 1);
            float st = in.steerTarget();
            float k = st != 0 ? MathUtil.lerp(6, 3.4f, hs) : MathUtil.lerp(4.5f, 9, hs);
            float maxR = MathUtil.lerp(5.5f, 2.6f, hs);
            c.steer += MathUtil.clamp((st - c.steer) * Math.min(1, dt * k), -maxR * dt, maxR * dt);
        }

        float v = c.v;
        locate(c);
        float slope = c.slope;
        float ad = Math.abs(c.d), hwc = track.lerpS(track.hwa, c.s);
        float surfMu = 1, surfDrag = 0;
        if (ad > hwc + 1.4f) { surfMu = 0.75f; surfDrag = 0.04f; }

        // 空氣力學（第 1 階段沒有直道模式：翼片固定在一般模式）
        float clA = Phy.CLA_Z, cdA = Phy.CDA_Z;
        float k = 0.5f * Phy.RHO * clA / Phy.M;
        float vabs = Math.abs(v), vk = vabs * 3.6f;
        float gN = Math.max(Phy.G * 0.35f, Phy.G + k * v * v + v * v * track.lerpS(track.vk, c.s));
        float mu = Phy.MU * surfMu;

        // 自排：油門越深升檔轉速越高；煞車時 10600 rpm 以下就降檔
        {
            float up = MathUtil.lerp(8600, 11650, MathUtil.clamp((thr - 0.3f) / 0.55f, 0, 1));
            if (Phy.rpmFor(vk, c.gear, RATIO) > up && c.gear < 8 && thr > 0.2f) shiftUp(c);
            else if (c.gear > 1 && Phy.rpmFor(vk, c.gear - 1, RATIO) < (brk > 0.1f ? 10600 : up - 1050)) shiftDown(c);
        }
        c.shiftCut = Math.max(0, c.shiftCut - dt);
        float rpm = Phy.rpmFor(vk, c.gear, RATIO);
        if (c.gear == 1 && vk < 60) rpm = Math.max(rpm, 4000 + thr * 6500 * (1 - vk / 60));
        c.rpm = Math.min(rpm, Phy.REV + 200);
        boolean limiter = rpm >= Phy.REV;
        boolean cut = c.shiftCut > 0 || (limiter && Math.random() < 0.6);

        // 動力：ERS（第 1 階段電量視為無限）+ 引擎，最高到輪胎能傳遞的循跡力
        float cap = Phy.DEPLOY_KW * 1000;
        float ers = 0;
        if (thr > 0.05f && !cut && c.v >= 0) ers = thr * cap * Phy.ersTaper(vk);
        float clip = 0;
        if (thr > 0.9f && vk > 275) clip = 200e3f * MathUtil.clamp((vk - 275) / 40, 0, 1);
        float pIce = cut ? 0 : Math.max(0, Phy.ICE * Phy.powerFrac(rpm) * thr - clip * 0.5f);
        float trac = mu * gN * Phy.M * 0.62f;
        float fDem = v < 0 ? (Phy.ICE * 0.3f * thr) / Math.max(vabs, 3) : (pIce + ers) / Math.max(vabs, 4);
        float fD = Math.min(fDem, trac);
        float engBrake = thr < 0.05f && v > 3 ? Phy.M * Phy.G * 0.07f * (rpm / Phy.REV) : 0;
        float resist = vabs < 0.05f ? 0 : 0.5f * Phy.RHO * cdA * v * v + (Phy.CRR + surfDrag) * Phy.M * Phy.G + engBrake;

        // 煞車；靜止時按住煞車 = 倒車
        float fB = 0;
        boolean reversing = false;
        if (brk > 0) {
            if (v > 0.5f) fB = brk * mu * 1.05f * gN * Phy.M;
            else if (thr < 0.05f) reversing = true;
        }

        // 側向：運動學偏航率，受抓地圓（煞車時橫向抓地變小）限制
        float steerMax = 0.34f / (1 + vabs / 24);
        float delta = c.steer * steerMax;
        float yaw = v * (float) Math.tan(delta) / Phy.WB;
        float brkUse = fB / (mu * 1.05f * gN * Phy.M + 1e-6f);
        float aLatMax = mu * gN * (float) Math.sqrt(Math.max(0.15f, 1 - 0.7f * brkUse * brkUse));
        float latA = Math.abs(yaw * v), slide = 0;
        if (latA > aLatMax && vabs > 1) {
            slide = (latA - aLatMax) / aLatMax;
            yaw = Math.signum(yaw) * aLatMax / vabs;
        }
        float fScrub = Math.min(slide, 1.5f) * Phy.M * 3.2f;
        float acc = (fD - Math.signum(v) * (resist + fB + fScrub)) / Phy.M - Phy.G * slope;
        float vNew = v + acc * dt;
        if (v > 0 && vNew < 0) vNew = 0;
        if (v < 0 && vNew > 0 && thr < 0.05f) vNew = 0;
        if (reversing) vNew = Math.max(vNew - 6 * dt, -5);
        else if (thr < 0.05f && Math.abs(v) < 0.6f && Math.abs(vNew) < 0.6f) vNew = 0; // 坡道駐車
        v = vNew;
        c.yaw += (yaw - c.yaw) * Math.min(1, dt * 10);
        c.h += c.yaw * dt;
        c.x += (float) Math.sin(c.h) * v * dt;
        c.z += (float) Math.cos(c.h) * v * dt;

        // 護牆：寬度與法線在車子前後兩個取樣點之間內插
        TrackPos q = locate(c);
        float nx = q.tz, nz = -q.tx, d2 = q.d;
        int j2 = (q.i + 1) % track.n;
        float W = MathUtil.lerp(d2 > 0 ? track.wl[q.i] : track.wr[q.i], d2 > 0 ? track.wl[j2] : track.wr[j2], q.t) - 1.2f;
        if (Math.abs(d2) > W) {
            float sg = Math.signum(d2), ex = Math.abs(d2) - W;
            c.x -= nx * ex * sg;
            c.z -= nz * ex * sg;
            // 撞牆：依撞擊角度減速（第一下最多 30%，持續貼牆每秒再減 2.5 m/s），車頭轉向沿牆方向
            float th = (float) Math.atan2(q.tx, q.tz);
            float dh = MathUtil.wrapPi(c.h - th);
            if (Math.abs(dh) > MathUtil.PI / 2) dh = dh > 0 ? MathUtil.PI - dh : -MathUtil.PI - dh;
            float imp = Math.abs((float) Math.sin(dh));
            if (c.wallT < 0 || simT - c.wallT > 0.4f) v *= 1 - 0.3f * imp;
            else v -= Math.signum(v) * Math.min(Math.abs(v), 2.5f * dt);
            c.wallT = simT;
            c.h = th + dh * 0.3f;
            c.yaw = 0;
        }
        c.v = v;
        c.slide = slide;
        c.wheelRot += v * dt / Phy.WHEEL_R;
        // 從車子最後的位置重新計算，畫出的車身不會落後（上坡陷進去、下坡浮起來）
        locate(c);
        rideHeight(c, dt);
    }

    /** 車身高度、俯仰、側傾：由四個接地點的路面高度決定（原版 rideHeight）。 */
    public void rideHeight(Car c, float dt) {
        float hb = Phy.WB / 2, fx = (float) Math.sin(c.h), fz = (float) Math.cos(c.h);
        float lx = fz * Phy.WHEEL_X, lz = -fx * Phy.WHEEL_X;
        int g = c.idx;
        float fl = track.groundAt(c.x + fx * hb + lx, c.z + fz * hb + lz, g);
        float fr = track.groundAt(c.x + fx * hb - lx, c.z + fz * hb - lz, g);
        float rl = track.groundAt(c.x - fx * hb + lx, c.z - fz * hb + lz, g);
        float rr = track.groundAt(c.x - fx * hb - lx, c.z - fz * hb - lz, g);
        float yC = track.groundY(c.s, c.d), fy = (fl + fr) / 2, ry = (rl + rr) / 2;
        c.slope = (fy - ry) / Phy.WB;
        float pitchT = -(float) Math.atan(c.slope);
        float rollT = (float) Math.atan(((fl + rl) - (fr + rr)) / (4 * Phy.WHEEL_X));
        float liftT = Math.max(0, (fy + ry) / 2 - yC);
        float kk = dt > 0 ? 1 - (float) Math.exp(-dt * 30) : 1;
        c.pitch += (pitchT - c.pitch) * kk;
        c.roll += (rollT - c.roll) * kk;
        c.lift += (liftT - c.lift) * kk;
        c.y = yC + c.lift;
    }
}
