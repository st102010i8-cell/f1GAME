package com.grid2026.race;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.grid2026.car.Car;
import com.grid2026.util.MathUtil;

/**
 * 第三人稱追車鏡頭（原版 js/camera.js 的 camMode 0）。
 *
 * <ul>
 *   <li>鏡頭在車後 7 m、車身上方 2.25 m，看向車前 6 m、高 0.85 m 的點，FOV 62°。</li>
 *   <li>鏡頭的航向以 1 - e^(-10·dt) 追上車的航向、高度以 1 - e^(-12·dt) 追上：
 *       用「時間」而不是「每格固定比例」平滑，任何畫面更新率下速度都一樣。</li>
 *   <li>位置用的是物理插值後的車身狀態（{@link Car.Pose}），所以 60 Hz、120 Hz 螢幕或掉格時都不會抖動。</li>
 *   <li>車頭與鏡頭方向差超過 1.2 弧度（例如重置、原地迴轉）時直接跳到車後。</li>
 * </ul>
 */
public final class ChaseCamera {
    public final PerspectiveCamera cam;
    private float yawC, yC;
    private boolean init;

    public ChaseCamera(float width, float height) {
        cam = new PerspectiveCamera(62, width, height);
        cam.near = 0.3f;
        cam.far = 9000f;
    }

    public void resize(float width, float height) {
        cam.viewportWidth = width;
        cam.viewportHeight = height;
        cam.update();
    }

    /** 立刻跳到車後（重置時用）。 */
    public void snap() {
        init = false;
    }

    public void update(Car.Pose p, float dt) {
        float back = 7f;
        float sp = (float) Math.sin(p.pitch);
        float upT = p.y + 2.25f + sp * back;
        if (!init || Math.abs(MathUtil.angDiff(p.h, yawC)) > 1.2f) {
            init = true;
            yawC = p.h;
            yC = upT;
        } else {
            yawC += MathUtil.angDiff(p.h, yawC) * MathUtil.expK(10, dt);
            yC += (upT - yC) * MathUtil.expK(12, dt);
        }
        float fx = (float) Math.sin(yawC), fz = (float) Math.cos(yawC);
        cam.position.set(p.x - fx * back, yC, p.z - fz * back);
        cam.up.set(0, 1, 0);
        cam.lookAt(p.x + fx * 6, p.y + 0.85f - sp * 6, p.z + fz * 6);
        cam.up.set(0, 1, 0);
        cam.fieldOfView = 62;
        cam.update();
    }
}
