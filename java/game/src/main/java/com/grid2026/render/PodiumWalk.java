package com.grid2026.render;

/**
 * 頒獎典禮用的走路（3.7）：先排好每一個落腳點（平地約 0.6 公尺一步、台階一階一步），兩隻腳輪流離地、落在下一個點，
 * 著地的腳完全不動——不會滑、不會浮空、不會穿進台階。身體是兩隻腳位置的平均再平滑。全部是時間的函數，可以直接跳到任何時間。
 */
final class PodiumWalk {
    /** 一個落腳點：哪一隻腳（0 左、1 右）、位置、方向、離地與落地時間。 */
    private static final class Fall {
        int side;
        double x, y, z, yaw, t0, t1;
    }

    private static final double HALF = 0.105;
    private final java.util.List<Fall> l = new java.util.ArrayList<>();
    private double px, py, pz, yaw, t;
    private int next;
    /** 平滑視窗的一半（秒）。 */
    private final double win;

    /** 站在 (x, y, z)、面向 yaw 開始；step = 每一步幾秒。 */
    PodiumWalk(double x, double y, double z, double yaw, double step) {
        px = x;
        py = y;
        pz = z;
        this.yaw = yaw;
        win = step * 0.95;
        plant(0, x, y, z, yaw, -1e6, -1e6);
        plant(1, x, y, z, yaw, -1e6, -1e6);
        t = -1e6;
    }

    private void plant(int side, double x, double y, double z, double yw, double t0, double t1) {
        Fall f = new Fall();
        double s = side == 0 ? HALF : -HALF;
        f.side = side;
        f.x = x + Math.cos(yw) * s;
        f.z = z - Math.sin(yw) * s;
        f.y = y;
        f.yaw = yw;
        f.t0 = t0;
        f.t1 = t1;
        l.add(f);
    }

    /** 在 t0 開始下一段（之前站著不動）。 */
    PodiumWalk at(double t0) {
        t = Math.max(t, t0);
        return this;
    }

    /** 下一隻腳踩到 (x, y, z)（身體中線上的位置）、面向 yw，花 d 秒。 */
    PodiumWalk to(double x, double y, double z, double yw, double d) {
        plant(next, x, y, z, yw, t, t + d);
        t += d;
        next ^= 1;
        px = x;
        py = y;
        pz = z;
        yaw = yw;
        return this;
    }

    /** 平地走到 (x, z)：依距離分成幾步，臉朝走的方向。 */
    PodiumWalk flat(double x, double z, double d) {
        double dx = x - px, dz = z - pz, L = Math.sqrt(dx * dx + dz * dz), yw = L > 0.05 ? Math.atan2(dx, dz) : yaw, x0 = px, z0 = pz;
        int n = Math.max(1, (int) Math.ceil(L / 0.66));
        for (int i = 1; i <= n; i++) to(x0 + dx * i / n, py, z0 + dz * i / n, yw, d);
        return this;
    }

    /** 兩腳並排站在 (x, y, z)、面向 yw（兩步）。 */
    PodiumWalk stand(double x, double y, double z, double yw, double d) {
        return to(x, y, z, yw, d).to(x, y, z, yw, d);
    }

    double done() {
        return t;
    }

    /** 走平地到 (x, z) 要幾步（和 {@link #flat} 相同）。 */
    static int steps(double x0, double z0, double x, double z) {
        return Math.max(1, (int) Math.ceil(Math.sqrt((x - x0) * (x - x0) + (z - z0) * (z - z0)) / 0.66));
    }

    private static double sm(double k) {
        k = k < 0 ? 0 : k > 1 ? 1 : k;
        return k * k * (3 - 2 * k);
    }

    /** side 那隻腳在時間 tt 的位置：out[o..] = x, y（鞋底）, z, yaw, 腳尖下壓。 */
    void foot(int side, double tt, double[] out, int o) {
        Fall a = null, b = null;
        for (Fall f : l) {
            if (f.side != side) continue;
            if (f.t0 <= tt) {
                a = b;
                b = f;
            } else break;
        }
        if (b == null) b = l.get(side);
        if (a == null || tt >= b.t1) {
            out[o] = b.x;
            out[o + 1] = b.y;
            out[o + 2] = b.z;
            out[o + 3] = b.yaw;
            out[o + 4] = 0;
            return;
        }
        // 上台階：先抬高再往前（腳尖不會穿過台階邊緣）；下台階：先往前再放下
        double k = (tt - b.t0) / (b.t1 - b.t0), up = b.y - a.y, h = up > 0.05 ? sm((k - 0.26) / 0.74) : up < -0.05 ? sm(k / 0.8) : sm(k), v = up > 0 ? sm(k * 1.9) : up < 0 ? sm((k - 0.5) * 2) : h;
        double lift = Math.sin(Math.PI * k), dx = b.x - a.x, dz = b.z - a.z, far = Math.min(1, Math.sqrt(dx * dx + dz * dz) / 0.6 + 0.25);
        out[o] = a.x + dx * h;
        out[o + 1] = a.y + up * v + lift * 0.075 * far;
        out[o + 2] = a.z + dz * h;
        out[o + 3] = a.yaw + ang(b.yaw - a.yaw) * h;
        out[o + 4] = 0.55 * lift * (1 - k) * far * (up > 0.05 ? 0.25 : 1);
    }

    private static double ang(double a) {
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    private final double[] f = new double[10];

    /** 身體中心：out = x, y（腳底平均高度）, z, yaw, 走路的程度 0–1。 */
    void body(double tt, double[] out) {
        double x = 0, y = 0, z = 0, w = 0, s = 0, c = 0, m = 0;
        for (int i = -4; i <= 4; i++) {
            double k = 1 - Math.abs(i) * 0.12, q = tt + i * win / 4;
            foot(0, q, f, 0);
            foot(1, q, f, 5);
            x += k * (f[0] + f[5]) / 2;
            y += k * (f[1] + f[6]) / 2;
            z += k * (f[2] + f[7]) / 2;
            s += k * (Math.sin(f[3]) + Math.sin(f[8]));
            c += k * (Math.cos(f[3]) + Math.cos(f[8]));
            w += k;
            for (Fall g : l) if (q > g.t0 && q < g.t1) m += k;
        }
        out[0] = x / w;
        out[1] = y / w;
        out[2] = z / w;
        out[3] = Math.atan2(s, c);
        out[4] = Math.min(1, m / w);
    }
}
