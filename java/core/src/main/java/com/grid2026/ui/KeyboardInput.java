package com.grid2026.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;

/**
 * 鍵盤輸入：方向鍵或 WASD。
 * <ul>
 *   <li>↑ / W：油門　↓ / S：煞車（停住後按住 = 倒車）</li>
 *   <li>← / A、→ / D：轉向</li>
 *   <li>R：把車放回賽道中央（卡住時用）</li>
 * </ul>
 * 每個物理步輪詢一次按鍵狀態（不用事件），按住多久都不會漏。
 */
public final class KeyboardInput {
    public float throttle, brake, left, right;
    private boolean resetHeld;

    public void poll() {
        throttle = (Gdx.input.isKeyPressed(Keys.UP) || Gdx.input.isKeyPressed(Keys.W)) ? 1 : 0;
        brake = (Gdx.input.isKeyPressed(Keys.DOWN) || Gdx.input.isKeyPressed(Keys.S)) ? 1 : 0;
        left = (Gdx.input.isKeyPressed(Keys.LEFT) || Gdx.input.isKeyPressed(Keys.A)) ? 1 : 0;
        right = (Gdx.input.isKeyPressed(Keys.RIGHT) || Gdx.input.isKeyPressed(Keys.D)) ? 1 : 0;
    }

    /** R 鍵剛按下（只回報一次）。 */
    public boolean resetPressed() {
        boolean down = Gdx.input.isKeyPressed(Keys.R);
        boolean edge = down && !resetHeld;
        resetHeld = down;
        return edge;
    }

    /** 有沒有任何駕駛鍵被按著（用來在觸控與鍵盤間自動切換顯示）。 */
    public boolean anyHeld() {
        return throttle + brake + left + right > 0;
    }
}
