package com.grid2026.render;

import com.grid2026.bridge.Three;

/**
 * 手怎麼握東西（4.0.0-alpha.71）：一隻手由「手掌貼住的點、手指的方向、掌心的方向」決定，換算成手腕的位置（給手臂 IK）與手的轉動。
 * 手腕轉太多時，多出來的由前臂跟著轉。座標都是世界座標。
 */
final class Grasp {
    /** 手掌貼住東西的點離手腕多遠（沿手指）、離骨頭多遠（往掌心）。 */
    static final double REACH = 0.082, DEEP = 0.026;
    /** 前臂到手腕最多扭轉多少，超過的部分交給前臂。 */
    private static final double TWIST = 0.9;

    final boolean left;
    /** 貼住的點、手腕、手的轉動；curl = 手指握起來的程度。 */
    final double[] at = new double[3], wrist = new double[3], q = new double[4];
    double curl;
    private final double[] x = new double[3], y = new double[3], z = new double[3];

    Grasp(boolean left) {
        this.left = left;
    }

    /** 手掌貼在 (px, py, pz)，手指朝 f、掌心朝 n（不必垂直、不必是單位長度，以掌心為準）。 */
    Grasp palm(double px, double py, double pz, double fx, double fy, double fz, double nx, double ny, double nz, double curl) {
        this.curl = curl;
        Human.set3(at, px, py, pz);
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz), s = left ? -1 / l : 1 / l;
        Human.set3(x, nx * s, ny * s, nz * s);
        double d = fx * x[0] + fy * x[1] + fz * x[2];
        fx -= d * x[0];
        fy -= d * x[1];
        fz -= d * x[2];
        l = -Math.sqrt(fx * fx + fy * fy + fz * fz);
        Human.set3(y, fx / l, fy / l, fz / l);
        Human.set3(z, x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]);
        quat(x, y, z, q);
        double o = left ? DEEP : -DEEP;
        for (int i = 0; i < 3; i++) wrist[i] = at[i] + y[i] * REACH + x[i] * o;
        return this;
    }

    /** 握住一根棒子（瓶身、瓶頸）：棒子的方向 a、半徑 r，掌心大致朝 n；拇指在 a 的那一頭。 */
    Grasp bar(double px, double py, double pz, double[] a, double r, double nx, double ny, double nz, double curl) {
        double d = nx * a[0] + ny * a[1] + nz * a[2];
        nx -= d * a[0];
        ny -= d * a[1];
        nz -= d * a[2];
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz), s = left ? 1 : -1;
        nx /= l;
        ny /= l;
        nz /= l;
        return palm(px - nx * r, py - ny * r, pz - nz * r, s * (a[1] * nz - a[2] * ny), s * (a[2] * nx - a[0] * nz), s * (a[0] * ny - a[1] * nx), nx, ny, nz, curl);
    }

    /** 往另一個握法過去 k（0–1）。 */
    void mix(Grasp b, double k) {
        for (int i = 0; i < 3; i++) {
            at[i] += (b.at[i] - at[i]) * k;
            wrist[i] += (b.wrist[i] - wrist[i]) * k;
        }
        slerp(q, b.q, k, q);
        curl += (b.curl - curl) * k;
    }

    private final double[] w = new double[4], v = new double[4], t = new double[4];

    /** 手臂 IK 之後：把手轉到這個方向（k = 0 維持自然垂著、1 完全照這個方向）。el、hd = 手肘與手腕的關節，世界矩陣要是最新的。 */
    void turn(Three.Obj3D el, Three.Obj3D hd, double k) {
        Three.worldQuat(el, w);
        v[0] = -w[0];
        v[1] = -w[1];
        v[2] = -w[2];
        v[3] = w[3];
        mul(v, q, t); // 手相對前臂的轉動
        v[0] = v[1] = v[2] = 0;
        v[3] = 1;
        slerp(v, t, k, t);
        double a = 2 * Math.atan2(t[1], t[3]);
        if (a > Math.PI) a -= 2 * Math.PI;
        if (a < -Math.PI) a += 2 * Math.PI;
        double e = Math.abs(a) > TWIST ? a - Math.signum(a) * TWIST : 0;
        if (e != 0) {
            double s = Math.sin(e / 2), c = Math.cos(e / 2);
            Three.localQuat(el, w);
            v[0] = 0;
            v[1] = s;
            v[2] = 0;
            v[3] = c;
            double[] r = new double[4];
            mul(w, v, r);
            el.getQuaternion().set(r[0], r[1], r[2], r[3]);
            Three.userData(el, "tw", e);
            v[1] = -s;
            mul(v, t, r);
            System.arraycopy(r, 0, t, 0, 4);
        }
        hd.getQuaternion().set(t[0], t[1], t[2], t[3]);
    }

    /** 三個單位軸 → 四元數。 */
    static void quat(double[] x, double[] y, double[] z, double[] o) {
        double tr = x[0] + y[1] + z[2], s;
        if (tr > 0) {
            s = 0.5 / Math.sqrt(tr + 1);
            o[3] = 0.25 / s;
            o[0] = (y[2] - z[1]) * s;
            o[1] = (z[0] - x[2]) * s;
            o[2] = (x[1] - y[0]) * s;
        } else if (x[0] > y[1] && x[0] > z[2]) {
            s = 2 * Math.sqrt(1 + x[0] - y[1] - z[2]);
            o[3] = (y[2] - z[1]) / s;
            o[0] = 0.25 * s;
            o[1] = (y[0] + x[1]) / s;
            o[2] = (z[0] + x[2]) / s;
        } else if (y[1] > z[2]) {
            s = 2 * Math.sqrt(1 + y[1] - x[0] - z[2]);
            o[3] = (z[0] - x[2]) / s;
            o[0] = (y[0] + x[1]) / s;
            o[1] = 0.25 * s;
            o[2] = (z[1] + y[2]) / s;
        } else {
            s = 2 * Math.sqrt(1 + z[2] - x[0] - y[1]);
            o[3] = (x[1] - y[0]) / s;
            o[0] = (z[0] + x[2]) / s;
            o[1] = (z[1] + y[2]) / s;
            o[2] = 0.25 * s;
        }
    }

    static void mul(double[] a, double[] b, double[] o) {
        double x = a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1], y = a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0];
        double z = a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3], w = a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2];
        o[0] = x;
        o[1] = y;
        o[2] = z;
        o[3] = w;
    }

    static void slerp(double[] a, double[] b, double k, double[] o) {
        double d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3], s = d < 0 ? -1 : 1, th = Math.acos(Math.min(1, Math.abs(d))), u = 1 - k, v = k;
        if (th > 1e-4) {
            u = Math.sin(u * th) / Math.sin(th);
            v = Math.sin(v * th) / Math.sin(th);
        }
        for (int i = 0; i < 4; i++) o[i] = a[i] * u + b[i] * v * s;
        double l = Math.sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2] + o[3] * o[3]);
        for (int i = 0; i < 4; i++) o[i] /= l;
    }
}
