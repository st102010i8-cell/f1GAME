package com.grid2026.car;

import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/**
 * 車子的畫面：把物理狀態（插值後的 {@link Car.Pose}）套到 3D 模型上，並轉動輪胎、轉前輪。
 * 對應原版 js/camera.js 的 syncModels()。
 */
public final class CarView {
    public final ModelInstance instance;
    private final Node[] wheels = new Node[4];
    private final Quaternion q = new Quaternion();
    private final Quaternion qs = new Quaternion();
    private final Vector3 pos = new Vector3();

    public CarView(Model model) {
        instance = new ModelInstance(model);
        for (int k = 0; k < 4; k++) wheels[k] = instance.getNode(CarModelFactory.WHEELS[k]);
    }

    /** 每畫一格呼叫一次。 */
    public void update(Car car, Car.Pose pose) {
        // 旋轉順序 Y（航向）→ X（俯仰）→ Z（側傾），與原版 rotation.set(pitch, h, roll, 'YXZ') 相同
        q.setEulerAnglesRad(pose.h, pose.pitch, pose.roll);
        instance.transform.set(pos.set(pose.x, pose.y, pose.z), q);
        // 前輪轉向角：方向盤 × 0.34 / (1 + 車速/24)（原版 syncModels）
        float sa = car.steer * 0.34f / (1 + Math.abs(car.v) / 24);
        for (int k = 0; k < 4; k++) {
            if (wheels[k] == null) continue;
            qs.setEulerAnglesRad(k < 2 ? sa : 0, car.wheelRot, 0);
            wheels[k].rotation.set(qs);
        }
        instance.calculateTransforms();
    }
}
