package com.grid2026.race;

import com.grid2026.car.Car;
import com.grid2026.car.CarControls;
import com.grid2026.car.CarPhysics;
import com.grid2026.track.Track;
import com.grid2026.ui.InputState;

/**
 * 比賽世界：固定時間步長的物理迴圈（原版 js/main.js 的 PHYS_DT 迴圈）。
 *
 * <ul>
 *   <li>物理固定每步 1/120 秒（{@link #DT}），與螢幕更新率無關，所以 30、60、120 Hz 開起來手感一樣。</li>
 *   <li>每一格把經過的時間加進累積器，夠一步就跑一步，一格最多 5 步（{@link #MAX_STEPS}）。</li>
 *   <li>剩下不到一步的時間換算成插值比例 alpha（0..1），畫面在上一步與這一步之間插值。</li>
 *   <li>偶爾一格很慢：累積器最多保留 3 步，下一格慢慢補上；卡很久（例如切到別的分頁）就直接丟掉，不會暴衝。</li>
 * </ul>
 */
public final class RaceWorld {
    public static final float DT = 1f / 120f;
    public static final int MAX_STEPS = 5;

    public final Track track;
    public final Car player = new Car();
    public final CarPhysics physics;
    private final CarControls controls = new CarControls();
    private final InputState input;

    private float acc;
    /** 插值比例：畫面在上一步（0）與目前（1）之間的位置。 */
    public float alpha = 1;
    /** 模擬時間（秒）。 */
    public float simT;
    /** 統計：上一格跑了幾步物理。 */
    public int lastSteps;
    /** 重置後通知鏡頭跳到車後。 */
    public boolean justReset;

    public RaceWorld(Track track, InputState input) {
        this.track = track;
        this.input = input;
        this.physics = new CarPhysics(track);
        // 起跑格第 1 格（原版 gridSlot(0)：起跑線後 15 m，往左偏 min(3, 半寬-2) m）
        physics.place(player, track.wrapS(-15), Math.min(3, track.hw - 2));
    }

    /** 每畫一格呼叫一次，frameDt = 這一格經過的真實時間。 */
    public void update(float frameDt) {
        if (frameDt > 0.25f) frameDt = 0.25f;
        acc += frameDt;
        int steps = 0;
        while (acc >= DT && steps < MAX_STEPS) {
            input.poll(controls);
            if (input.consumeReset()) {
                physics.resetToTrack(player);
                justReset = true;
            }
            physics.step(player, controls, DT, simT);
            simT += DT;
            acc -= DT;
            steps++;
        }
        if (acc > DT * 3) acc = DT * 3;
        alpha = acc / DT;
        if (alpha > 1) alpha = 1;
        lastSteps = steps;
    }
}
