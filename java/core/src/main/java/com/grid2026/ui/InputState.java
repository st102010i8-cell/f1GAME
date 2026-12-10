package com.grid2026.ui;

import com.grid2026.car.CarControls;

/**
 * 合併鍵盤與觸控輸入，輸出給車子的 {@link CarControls}。
 *
 * <p>兩種輸入取較大值，所以可以混用（例如平板接鍵盤）。鍵盤一按就把觸控按鈕藏起來，手指再碰螢幕又顯示。</p>
 */
public final class InputState {
    public final KeyboardInput keyboard = new KeyboardInput();
    public final TouchControls touch = new TouchControls();
    private boolean reset;

    /** 每個物理步呼叫一次。 */
    public void poll(CarControls out) {
        keyboard.poll();
        touch.poll();
        if (keyboard.anyHeld()) touch.visible = false;
        out.throttle = Math.max(keyboard.throttle, touch.throttle);
        out.brake = Math.max(keyboard.brake, touch.brake);
        out.left = Math.max(keyboard.left, touch.left);
        out.right = Math.max(keyboard.right, touch.right);
        if (keyboard.resetPressed() | touch.resetPressed()) reset = true;
    }

    /** 是否要求重置（讀一次就清除）。 */
    public boolean consumeReset() {
        boolean r = reset;
        reset = false;
        return r;
    }
}
