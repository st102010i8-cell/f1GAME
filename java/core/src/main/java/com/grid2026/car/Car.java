package com.grid2026.car;

/**
 * 一台車的狀態（只有資料，沒有邏輯）。
 *
 * <p>物理每一步（固定 1/120 秒）更新目前狀態；更新前把上一步的位置、航向存進 prev*，
 * 畫面用兩者之間的插值（{@link #lerpTo}）來畫，車子在任何畫面更新率下都平順、不抖動（原版 syncModels）。</p>
 */
public final class Car {
    // ---- 目前狀態 ----
    /** 世界座標（x 向右、z 向前、y 向上）。 */
    public float x, y, z;
    /** 航向（弧度，0 = +z 方向，atan2(x, z)）。 */
    public float h;
    /** 車速（m/s，倒車為負）。 */
    public float v;
    /** 實際的偏航角速度（rad/s，平滑過）。 */
    public float yaw;
    /** 方向盤（-1..1，正 = 左）。 */
    public float steer;
    /** 檔位 1..8。 */
    public int gear = 1;
    /** 換檔斷油剩餘時間。 */
    public float shiftCut;
    /** 引擎轉速。 */
    public float rpm = 4000;
    /** 縱向坡度（前後輪高差 / 軸距）、車身俯仰、側傾、浮起量。 */
    public float slope, pitch, roll, lift;
    /** 賽道座標：最近的取樣點、沿賽道距離、橫向偏移。 */
    public int idx;
    public float s, d;
    /** 側滑程度（大於 0 代表超過抓地極限）。 */
    public float slide;
    /** 上次撞牆的時間（模擬時間，秒；-1 = 沒撞過）。 */
    public float wallT = -1;
    /** 輪胎累積轉角（畫面用）。 */
    public float wheelRot;
    /** 是否剛重置（重置時不做插值）。 */
    public boolean teleported = true;

    // ---- 上一步的狀態（插值用） ----
    public float px, py, pz, ph, ppitch, proll;

    /** 物理步開始前呼叫：記住上一步。 */
    public void savePrev() {
        px = x; py = y; pz = z; ph = h; ppitch = pitch; proll = roll;
    }

    /** 插值後的畫面狀態。 */
    public static final class Pose {
        public float x, y, z, h, pitch, roll;
    }

    /** 依 alpha（0..1）在上一步與目前之間插值。超過 15 m 的跳躍（重置）直接用目前狀態。 */
    public void lerpTo(float alpha, Pose out) {
        boolean ok = !teleported && Math.abs(x - px) + Math.abs(z - pz) < 15;
        float t = ok ? alpha : 1f;
        out.x = ok ? px + (x - px) * t : x;
        out.y = ok ? py + (y - py) * t : y;
        out.z = ok ? pz + (z - pz) * t : z;
        out.h = ok ? ph + com.grid2026.util.MathUtil.angDiff(h, ph) * t : h;
        out.pitch = ok ? ppitch + (pitch - ppitch) * t : pitch;
        out.roll = ok ? proll + (roll - proll) * t : roll;
    }
}
