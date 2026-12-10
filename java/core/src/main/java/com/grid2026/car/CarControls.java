package com.grid2026.car;

/**
 * 駕駛輸入（已合併鍵盤與觸控）：油門、煞車 0..1，左右轉向 0..1。
 * 由 ui 套件的 InputState 每個物理步填入，CarPhysics 只讀這個物件，不知道輸入來自哪裡。
 */
public final class CarControls {
    public float throttle;
    public float brake;
    public float left;
    public float right;

    /** 轉向目標 -1..1（正 = 左），對應原版 Math.max(input.left,input.tL) - Math.max(input.right,input.tR)。 */
    public float steerTarget() {
        return left - right;
    }

    public void clear() {
        throttle = brake = left = right = 0;
    }
}
